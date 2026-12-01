#!/usr/bin/env python3
"""Create a reviewable, hash-bound release plan after complete native verification."""

import argparse
from collections import defaultdict
import hashlib
import json
from pathlib import Path
import shutil
import subprocess

from project_metadata import release_manifest, release_project, release_state
from release_audit import ROOT, PLUGIN_PLATFORMS, artifact_targets, audit, child, digest, portable_report


def entries_for(manifest):
    entries = []
    used = set()
    for artifact in manifest["artifacts"]:
        targets = artifact_targets(artifact)
        by_version = defaultdict(set)
        for minecraft, platform in targets:
            by_version[minecraft].add(platform)
        # Platform tags describe exactly the chosen game version. A single
        # flattened list would imply Folia on old releases where it never ran.
        if len(by_version) != 1:
            raise ValueError("Publish exact-game artifacts to preserve platform metadata: " + artifact["id"])
        minecraft, platforms = next(iter(by_version.items()))
        family = "plugin" if platforms <= PLUGIN_PLATFORMS else next(iter(platforms)) if len(platforms) == 1 else None
        if family is None:
            raise ValueError("An artifact mixes unrelated mod loader families")
        key = family + "-" + minecraft
        if key in used:
            raise ValueError("Duplicate publication entry: " + key)
        used.add(key)
        entries.append({"id": key, "artifact_id": artifact["id"], "minecraft": [minecraft],
                        "platforms": sorted(platforms), "family": family,
                        "file": artifact["file"], "sha256": artifact["sha256"], "java_min": artifact["java_min"]})
    return sorted(entries, key=lambda e: e["id"])


def main():
    project = release_project()
    version = project["version"]
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--manifest", type=Path, default=release_manifest(version))
    parser.add_argument("--evidence", type=Path)
    parser.add_argument("--output", type=Path, default=release_state(version) / "plan.json")
    parser.add_argument("--dist", type=Path, default=ROOT / "dist" / version)
    parser.add_argument("--curseforge-mods", type=int)
    parser.add_argument("--curseforge-plugins", type=int)
    args = parser.parse_args()
    matrix = json.loads((ROOT / "platforms.json").read_text())
    manifest_file = args.manifest.resolve()
    manifest = json.loads(manifest_file.read_text())
    evidence = args.evidence or manifest_file.parent / "native"
    result = audit(ROOT, matrix, manifest, evidence)
    if result["result"] != "pass":
        raise SystemExit(json.dumps(result, indent=2))
    status = subprocess.check_output(["git", "-C", str(ROOT), "status", "--porcelain"], text=True)
    if status:
        raise SystemExit("Commit all release source changes before creating a publication plan")
    commit = subprocess.check_output(["git", "-C", str(ROOT), "rev-parse", "HEAD"], text=True).strip()
    manifest_sha256 = digest(manifest_file)
    source = manifest["source"]
    archive = child(manifest_file.parent, source["file"])
    if (manifest["source_commit"] != commit or source["source_commit"] != commit or source["version"] != version
            or digest(archive) != source["sha256"]):
        raise ValueError("Source archive must match the audited manifest and current commit")
    reports = [json.loads(child(evidence, proof["file"]).read_bytes())
               for artifact in manifest["artifacts"] for proof in artifact["native_results"]]
    verification = portable_report(manifest_file, manifest, reports, result)
    verification_bytes = (json.dumps(verification, indent=2) + "\n").encode()
    verification_sha256 = hashlib.sha256(verification_bytes).hexdigest()
    published_verification = args.dist / "verification.json"
    if published_verification.exists() and published_verification.read_bytes() != verification_bytes:
        previous = json.loads(published_verification.read_bytes())
        if previous.get("release_version") != version:
            raise ValueError("Dist directory already contains evidence for another release")
    entries = entries_for(manifest)
    args.dist.mkdir(parents=True, exist_ok=True)
    binaries = args.dist / "binaries"
    binaries.mkdir(exist_ok=True)
    for entry in entries:
        source = child(ROOT, entry["file"])
        destination = binaries / source.name
        if destination.exists() and digest(destination) != entry["sha256"]:
            raise ValueError("Conflicting staged artifact: " + destination.name)
        shutil.copy2(source, destination)
        entry["file"] = str(destination.resolve())
        entry["sha1"] = digest(destination, "sha1")
        entry["sha512"] = digest(destination, "sha512")
        entry["version_number"] = version + "+" + entry["family"] + "-mc" + entry["minecraft"][0]
    tag = "tandemount-" + version
    staged_source = args.dist / archive.name
    if staged_source.resolve() != archive:
        shutil.copy2(archive, staged_source)
    source = {**source, "file": str(staged_source.resolve())}
    published_verification.write_bytes(verification_bytes)
    sums = [f"{entry['sha256']}  binaries/{Path(entry['file']).name}" for entry in entries]
    sums.append(source["sha256"] + "  " + Path(source["file"]).name)
    sums.append(verification_sha256 + "  " + published_verification.name)
    sums_path = args.dist / "SHA256SUMS"
    sums_path.write_text("\n".join(sums) + "\n")
    plan = {"schema": 1, "project": project, "source": source, "entries": entries,
            "manifest_sha256": manifest_sha256, "matrix_sha256": digest(ROOT / "platforms.json"),
            "audit": result, "tag": tag,
            "checksums": str(sums_path.resolve()), "checksums_sha256": digest(sums_path),
            "verification": str(published_verification.resolve()), "verification_sha256": verification_sha256,
            "curseforge": {"mods": args.curseforge_mods, "plugins": args.curseforge_plugins}}
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(plan, indent=2) + "\n")
    print(json.dumps({"plan": str(args.output), "artifacts": len(entries), "targets": result["expected_targets"],
                      "source_commit": source["source_commit"], "plan_sha256": digest(args.output)}, indent=2))


if __name__ == "__main__":
    main()
