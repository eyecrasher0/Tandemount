#!/usr/bin/env python3
"""Export the exact committed source tree and verify every archived file."""

import argparse
import hashlib
import io
from pathlib import Path
import re
import stat
import subprocess
import zipfile

ROOT = Path(__file__).resolve().parents[1]
FORBIDDEN = frozenset({".agents", ".sober", ".env", "server.properties", "eula.txt"})


def archive_prefix(version):
    if not version or any(c not in "0123456789abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ.-_" for c in version):
        raise ValueError("Unsafe version label")
    return f"Tandemount-{version}/"


def verify_tree(root, raw, commit, prefix):
    if not isinstance(commit, str) or not re.fullmatch(r"[0-9a-f]{40}", commit):
        raise ValueError("Source archive requires an exact Git commit")
    tree = subprocess.check_output(["git", "-C", str(root), "ls-tree", "-r", "-z", commit + "^{commit}"])
    files = {}
    directories = {prefix}
    for row in tree.split(b"\0"):
        if not row:
            continue
        metadata, name_bytes = row.split(b"\t", 1)
        mode, kind, object_id = metadata.split()
        name = name_bytes.decode("utf-8")
        if any(part in FORBIDDEN for part in Path(name).parts):
            raise ValueError("Private/runtime file is tracked: " + name)
        if kind != b"blob" or mode == b"120000":
            raise ValueError("Source export requires regular files: " + name)
        files[prefix + name] = object_id.decode("ascii")
        directories.update(prefix + parent.as_posix() + "/" for parent in Path(name).parents if parent != Path("."))
    if prefix + "LICENSE" not in files or prefix + "README.md" not in files:
        raise ValueError("Source archive requires LICENSE and README.md")
    try:
        with zipfile.ZipFile(io.BytesIO(raw)) as archive:
            entries = archive.infolist()
            names = {entry.filename for entry in entries if not entry.is_dir()}
            if (len(entries) != len(set(archive.namelist())) or names != files.keys()
                    or any(entry.filename not in directories for entry in entries if entry.is_dir())):
                raise ValueError("Source archive inventory differs from the committed tree")
            for entry in entries:
                file_type = stat.S_IFMT(entry.external_attr >> 16)
                if file_type not in (0, stat.S_IFDIR if entry.is_dir() else stat.S_IFREG):
                    raise ValueError("Source archive entry is not a regular file or directory: " + entry.filename)
                if entry.is_dir():
                    continue
                expected = subprocess.check_output(["git", "-C", str(root), "cat-file", "blob", files[entry.filename]])
                if archive.read(entry) != expected:
                    raise ValueError("Source archive contents differ from commit: " + entry.filename)
    except zipfile.BadZipFile as error:
        raise ValueError("Invalid source archive: " + str(error)) from error
    return len(files)


def verified_archive(root, path, source, commit, version):
    if source.get("source_commit") != commit or source.get("version") != version:
        raise ValueError("Source archive must match the selected commit and release version")
    raw = path.read_bytes()
    if hashlib.sha256(raw).hexdigest() != source.get("sha256"):
        raise ValueError("Release source archive SHA-256 mismatch")
    count = verify_tree(root, raw, commit, archive_prefix(version))
    if "files" in source and source["files"] != count:
        raise ValueError("Source archive file count differs from the committed tree")
    return raw


def export(root, ref, output, version):
    prefix = archive_prefix(version)
    commit = subprocess.check_output(["git", "-C", str(root), "rev-parse", ref + "^{commit}"], text=True).strip()
    raw = subprocess.check_output(["git", "-C", str(root), "archive", "--format=zip", "--prefix=" + prefix, commit])
    count = verify_tree(root, raw, commit, prefix)
    output.parent.mkdir(parents=True, exist_ok=True)
    temporary = output.with_suffix(output.suffix + ".tmp")
    temporary.write_bytes(raw)
    temporary.replace(output)
    return {"source_commit": commit, "files": count, "sha256": hashlib.sha256(raw).hexdigest(),
            "file": str(output), "version": version}


def main():
    import json
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--ref", default="HEAD")
    parser.add_argument("--version", required=True)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    print(json.dumps(export(ROOT, args.ref, args.output, args.version), indent=2))


if __name__ == "__main__":
    main()
