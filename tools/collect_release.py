#!/usr/bin/env python3
"""Collect current native reports into an audited, hash-bound release manifest."""

import argparse
import hashlib
import json
from pathlib import Path
import shutil
import subprocess
import tempfile
from uuid import uuid4

from matrix_verify import sources
from geyser_evidence import verified_geyser
from legacy_evidence import LEGACY_CARRIERS, LEGACY_REPORT, legacy_fixture_digest
from native_evidence import normalize
from release_audit import ROOT, PLUGIN_PLATFORMS, audit, child, digest, portable_report
from project_metadata import geyser_target, release_manifest, release_project, release_state, release_targets
from source_archive import export


def load_matrix_record(directory, key, mode):
    record = json.loads((directory / (key + ".json")).read_text())
    if record.get("result") != "pass" or record.get("source_fingerprint") != sources(mode):
        raise ValueError(key + ": native matrix result is failed or from different source")
    native_path = ROOT / record["native_report"]
    if digest(native_path) != record["native_report_sha256"]:
        raise ValueError(key + ": raw native report changed after matrix verification")
    raw = json.loads(native_path.read_text())
    if raw.get("server") != record.get("server"):
        raise ValueError(key + ": executed server identity differs from the matrix record")
    artifact = ROOT / record["artifact"]
    if digest(artifact) != record["artifact_sha256"]:
        raise ValueError(key + ": matrix artifact changed")
    return raw, native_path, artifact


def main():
    version = release_project()["version"]
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--modern", type=Path, default=ROOT / ".agents/matrix-modern")
    parser.add_argument("--plugins", type=Path, default=ROOT / ".agents/matrix-plugins")
    parser.add_argument("--legacy", type=Path, default=ROOT / LEGACY_REPORT)
    parser.add_argument("--geyser", type=Path, default=release_state(version) / "geyser",
                        help="Directory of raw loopback Bedrock packet probe reports")
    parser.add_argument("--output", type=Path, default=release_manifest(version))
    args = parser.parse_args()
    if subprocess.check_output(["git", "status", "--porcelain"], cwd=ROOT, text=True):
        raise SystemExit("Commit release source before collecting evidence")
    source_commit = subprocess.check_output(["git", "rev-parse", "HEAD"], cwd=ROOT, text=True).strip()
    candidates = args.output.parent.resolve() / "candidates"
    candidates.relative_to(ROOT)
    candidates.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(prefix="collect-", dir=candidates) as directory:
        return collect(args, Path(directory), candidates, source_commit)


def collect(args, staging, candidates, source_commit):
    matrix_path = ROOT / "platforms.json"
    matrix = json.loads(matrix_path.read_text())
    project = release_project()
    required = release_targets(matrix, project)
    legacy = None
    evidence = staging / "native"
    (evidence / "raw").mkdir(parents=True)
    artifacts, reports, errors = {}, [], []
    binaries = staging / "binaries"
    binaries.mkdir()
    for target in matrix["targets"]:
        mc = target["minecraft"]
        for platform in target["platforms"]:
            if (mc, platform) not in required:
                continue
            key = platform + "-" + mc
            try:
                if platform in PLUGIN_PLATFORMS:
                    raw, native_path, artifact = load_matrix_record(args.plugins, key, "plugins")
                    family, identifier = "plugin", "plugin-" + mc
                elif platform == "forge" and mc in LEGACY_CARRIERS:
                    if legacy is None:
                        test_sha = legacy_fixture_digest(ROOT)
                        legacy = {r["minecraft"]: r for r in json.loads(args.legacy.read_text())["targets"]}
                    raw, native_path = legacy[mc], args.legacy
                    artifact = Path(raw["artifact"])
                    if raw.get("test_sources_sha256") != test_sha:
                        raise ValueError("Legacy fixture source changed since native execution")
                    build = json.loads(artifact.with_suffix(".json").read_text())
                    java_sources = sorted((ROOT / "forge/legacy/src/main/java").rglob("*.java")) + sorted((ROOT / f"forge/{mc}/src/main/java").rglob("*.java"))
                    current = hashlib.sha256((ROOT / "project.json").read_bytes()
                                             + b"".join(p.read_bytes() for p in java_sources)).hexdigest()
                    if current != build["source_sha256"] or digest(artifact) != build["sha256"]:
                        raise ValueError("Legacy build source or artifact changed")
                    family, identifier = "legacy", key
                else:
                    raw, native_path, artifact = load_matrix_record(args.modern, key, "modern")
                    family, identifier = "modern", key
                report = normalize(raw, family)
                if (report["minecraft"], report["platform"]) != (mc, platform):
                    raise ValueError("Native report names a different target")
                if digest(artifact) != report["artifact_sha256"]:
                    raise ValueError("Native artifact hash differs from current artifact")
                report["raw_report_sha256"] = digest(native_path)
                if report["result"] != "pass":
                    raise ValueError("Native checks incomplete: " + repr(report["incomplete_checks"]))
                requirement = geyser_target(project, mc, platform)
                if requirement:
                    capture = child(args.geyser, key + ".json").read_bytes()
                    geyser = verified_geyser(capture, raw, requirement)
                    (evidence / "raw" / (geyser["packet_capture_sha256"] + ".json")).write_bytes(capture)
                    report["geyser"] = geyser
                destination = binaries / artifact.name
                if destination.exists() and digest(destination) != report["artifact_sha256"]:
                    raise ValueError("Conflicting staged artifact: " + destination.name)
                if not destination.exists():
                    shutil.copy2(artifact, destination)
                entry = artifacts.setdefault(identifier, {"id": identifier, "file": str(destination.relative_to(ROOT)),
                    "sha256": report["artifact_sha256"], "java_min": 8 if family in {"plugin", "legacy"} else target["java"],
                    "targets": [], "native_results": []})
                if entry["sha256"] != report["artifact_sha256"]:
                    raise ValueError("One release artifact has different hashes on its target platforms")
                proof_path = evidence / (key + ".json")
                proof_path.write_text(json.dumps(report, indent=2) + "\n")
                raw_copy = evidence / "raw" / (report["raw_report_sha256"] + ".json")
                if not raw_copy.exists():
                    shutil.copy2(native_path, raw_copy)
                entry["targets"].append({"minecraft": mc, "platform": platform})
                proof = {"file": proof_path.name, "sha256": digest(proof_path), "raw_sha256": report["raw_report_sha256"]}
                if requirement:
                    proof["geyser_raw_sha256"] = report["geyser"]["packet_capture_sha256"]
                entry["native_results"].append(proof)
            except (OSError, ValueError, KeyError, TypeError) as error:
                errors.append(key + ": " + str(error))
    manifest = {"schema": 1, "name": "Tandemount", "license": "GPL-3.0-only", "source_commit": source_commit,
                "release_version": project["version"], "matrix_sha256": digest(matrix_path),
                "artifacts": sorted(artifacts.values(), key=lambda a: a["id"])}
    result = audit(ROOT, matrix, manifest, evidence, reports)
    if errors:
        result["collection_errors"] = errors
        result["result"] = "fail"
    if result["result"] != "pass":
        print(json.dumps(result, indent=2))
        return 1
    archive = staging / ("Tandemount-" + project["version"] + "-source.zip")
    source = export(ROOT, source_commit, archive, project["version"])
    manifest["source"] = {**source, "file": archive.name}
    for artifact in manifest["artifacts"]:
        artifact["file"] = Path(artifact["file"]).name
    candidate = candidates / hashlib.sha256(json.dumps(manifest, sort_keys=True).encode()).hexdigest()
    for artifact in manifest["artifacts"]:
        artifact["file"] = str((candidate / "binaries" / artifact["file"]).relative_to(ROOT))
    manifest_path = staging / "artifacts.json"
    manifest_path.write_text(json.dumps(manifest, indent=2) + "\n")
    (staging / "audit.json").write_text(json.dumps(result, indent=2) + "\n")
    verification = portable_report(manifest_path, manifest, reports, result)
    (staging / "verification.json").write_text(json.dumps(verification, indent=2) + "\n")
    if candidate.exists():
        for expected in staging.rglob("*"):
            if expected.is_file() and digest(expected) != digest(candidate / expected.relative_to(staging)):
                raise ValueError("Existing candidate differs from its collected contents")
    else:
        staging.rename(candidate)
    published = candidate / "artifacts.json"
    if not args.output.exists() or args.output.is_symlink():
        pointer = args.output.with_name("." + args.output.name + "-" + uuid4().hex)
        pointer.symlink_to(published.relative_to(candidates.parent))
        pointer.replace(args.output)
    print(json.dumps({**result, "manifest": str(published)}, indent=2))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
