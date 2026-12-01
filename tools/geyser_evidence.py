"""Validate the report emitted by a local Geyser Bedrock packet probe."""

import re


REQUIRED_CHECKS = (
    "bedrock-interaction-opens-rear-seat",
    "bedrock-client-receives-seat-and-rider-link",
    "bedrock-seat-follows-passenger-position",
    "bedrock-late-observer-receives-seat-and-rider-link",
    "bedrock-dismount-removes-seat-and-rider-link",
)


def valid_hash(value):
    return isinstance(value, str) and re.fullmatch(r"[0-9a-f]{64}", value) is not None


def versioned_artifact(record):
    return (isinstance(record, dict) and valid_hash(record.get("sha256"))
            and isinstance(record.get("version"), str) and bool(record["version"].strip()))


def verified_geyser(report, native, target):
    identity = ("minecraft", "platform", "artifact_sha256", "server")
    if (not isinstance(report, dict) or report.get("schema") != 1
            or report.get("kind") != "bedrock-protocol" or report.get("result") != "pass"
            or any(report.get(key) != native[key] for key in identity)
            or not isinstance(report.get("server"), dict)):
        raise ValueError("Missing passing Geyser proof for the exact artifact and Java server")
    distribution, via_required = target
    bridge = report.get("bridge")
    if (not versioned_artifact(bridge) or bridge.get("distribution") != distribution
            or bridge.get("transport") not in ("tcp", "in-process") or report.get("network") != "loopback"):
        raise ValueError("Geyser proof must identify the exact local bridge")
    via = report.get("via_version")
    if (via_required or via is not None) and not versioned_artifact(via):
        raise ValueError("Geyser proof must identify the exact ViaVersion artifact below the native Java protocol")
    hashes = ("fixture_sha256", "probe_sha256", "client_sha256", "packet_capture_sha256")
    if any(not valid_hash(report.get(key)) for key in hashes):
        raise ValueError("Geyser proof must bind its fixture, probe, client, and packet capture by SHA-256")
    checks = report.get("checks")
    if not isinstance(checks, dict) or any(checks.get(check) is not True for check in REQUIRED_CHECKS):
        raise ValueError("Geyser packet checks must pass for client input, mount, position, late observation, and dismount")
    result = {key: report[key] for key in ("schema", "kind", "result", "network", *identity, *hashes)}
    result["bridge"] = {key: bridge[key] for key in ("distribution", "transport", "version", "sha256")}
    if via is not None:
        result["via_version"] = {key: via[key] for key in ("version", "sha256")}
    result["checks"] = {key: checks[key] for key in REQUIRED_CHECKS}
    return result
