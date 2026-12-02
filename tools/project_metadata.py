"""Shared release identity and the owner's runtime filename contract."""

import json
from pathlib import Path
import re

ROOT = Path(__file__).resolve().parents[1]
VERSION = re.compile(r"\d+\.\d+\.\d+(?:-[A-Za-z0-9.-]+)?")
MINECRAFT = re.compile(r"\d+\.\d+(?:\.\d+)?")
PLUGIN_PLATFORMS = frozenset({"bukkit", "plugin", "paper", "spigot", "purpur", "folia"})


def metadata(root=ROOT):
    value = json.loads((Path(root) / "project.json").read_text(encoding="utf-8"))
    required = ("name", "id", "version", "group", "author", "license", "github")
    if not isinstance(value, dict) or any(not isinstance(value.get(k), str) or not value[k].strip() for k in required):
        raise ValueError("Project metadata requires nonempty identity fields")
    if not re.fullmatch(r"[a-z][a-z0-9_]*", value["id"]) or not VERSION.fullmatch(value["version"]):
        raise ValueError("Invalid project identifier or version")
    if not re.fullmatch(r"[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+", value["github"]):
        raise ValueError("Invalid GitHub repository identity")
    return value


def release_project(root=ROOT):
    project = json.loads((root / "release/project.json").read_text(encoding="utf-8"))
    if project["version"] != metadata(root)["version"]:
        raise ValueError("Publication and build metadata name different releases")
    return project


def release_manifest(version):
    return ROOT / "build/release" / version / "latest-artifacts.json"


def release_state(version):
    return ROOT / ".agents/release" / version


def geyser_target(project, minecraft, platform):
    scope = project.get("geyser_targets", {}).get(project["version"])
    if scope is None:
        return None
    java = scope["java_minecraft"]
    if platform in scope["mod_platforms"] and minecraft == java:
        return "geyser-" + platform, False
    if platform in scope["bukkit_platforms"]:
        game, minimum, maximum = (tuple(map(int, value.split(".")))
                                  for value in (minecraft, scope["bukkit_minimum"], java))
        if minimum <= game <= maximum:
            return "geyser-spigot", minecraft != java
    return None


def release_targets(matrix, project):
    geyser_release = project["version"] in project.get("geyser_targets", {})
    return {(target["minecraft"], platform)
            for target in matrix["targets"]
            for platform, state in target["platforms"].items()
            if state["available"] and (not geyser_release or geyser_target(project, target["minecraft"], platform))}


def artifact_name(platform, minecraft, version=None):
    """Return one safe exact-game runtime filename; fixtures use other names."""
    identity = metadata()
    project_version = identity["version"] if version is None else version
    if not isinstance(project_version, str) or not VERSION.fullmatch(project_version):
        raise ValueError("Invalid project version")
    if not isinstance(minecraft, str) or not MINECRAFT.fullmatch(minecraft):
        raise ValueError("Invalid exact Minecraft release")
    family = "bukkit" if platform in PLUGIN_PLATFORMS else platform
    if family not in {"bukkit", "fabric", "forge", "neoforge"}:
        raise ValueError("Unknown server platform: " + str(platform))
    return f"{identity['id']}-{family}-{project_version}+{minecraft}.jar"
