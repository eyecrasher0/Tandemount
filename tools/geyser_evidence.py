"""Derive release checks from a retained Geyser protocol capture."""

from collections import defaultdict
import hashlib
import ipaddress
import json
import math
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


def loopback(address):
    return isinstance(address, str) and ipaddress.ip_address(address).is_loopback


def xyz(event, field):
    values = event.get(field)
    if (not isinstance(values, list) or len(values) != 3
            or any(type(value) not in (float, int) or not -4e7 < value < 4e7 for value in values)):
        raise ValueError("Geyser capture needs three finite coordinates for " + field)
    return values


def seat_at(event, rider):
    expected = (rider[0], rider[1] + 0.35, rider[2])
    return all(abs(actual - target) <= 1/16 for actual, target in zip(xyz(event, "xyz"), expected))


def java_attachment(events, horse, driver, rider, seat):
    mounts = {}
    for event in events:
        if event.get("kind") != "MOUNT" or event.get("client") != "java":
            continue
        vehicle, passengers = event.get("vehicle"), event.get("passengers")
        if (type(vehicle) is not int or vehicle <= 0 or not isinstance(passengers, list)
                or any(type(passenger) is not int or passenger <= 0 for passenger in passengers)):
            return False
        mounts[vehicle] = passengers
    parents = defaultdict(list)
    for vehicle, passengers in mounts.items():
        for passenger in passengers:
            parents[passenger].append(vehicle)
    root = mounts.get(horse, [])
    if len(root) != 2 or root[0] != driver or root[1] == seat or horse in parents or parents[driver] != [horse]:
        return False
    seen = {horse, driver, rider}
    parent, node = horse, root[1]
    while node not in seen and parents[node] == [parent]:
        children = mounts.get(node, [])
        if node == seat:
            return children == [rider] and parents[rider] == [seat]
        if len(children) != 1:
            return False
        seen.add(node)
        parent, node = node, children[0]
    return False


def verify_movement(events, client, actor, initial, checkpoints, motion, end):
    bounds = [index for index, _ in checkpoints[1:]] + [end]
    previous_move = previous_checkpoint = motion
    previous_position = initial
    for (checkpoint, position), stop in zip(checkpoints, bounds):
        move = next((index for index in range(max(previous_move, previous_checkpoint) + 1, stop)
                     if events[index].get("kind") == "MOVE" and events[index].get("client") == client
                     and events[index].get("id") == actor and seat_at(events[index], position)), None)
        if move is None or math.dist(previous_position, position) <= 1:
            raise ValueError(f"Geyser capture must show the {client} client's projected seat "
                             "following the passenger at each checkpoint")
        previous_move, previous_checkpoint, previous_position = move, checkpoint, position


def verify_events(events, bridge, via):
    if not isinstance(events, list) or any(not isinstance(event, dict) for event in events):
        raise ValueError("Geyser capture needs ordered protocol events")

    def find(kind, after=-1, before=None, **fields):
        stop = len(events) if before is None else before
        for index in range(after + 1, stop):
            event = events[index]
            if event.get("kind") == kind and all(event.get(key) == value for key, value in fields.items()):
                return index, event
        raise ValueError("Geyser capture is missing an ordered " + kind + " event")

    def session(client, after, transport):
        index, event = find("SESSION", after=after, client=client, transport=transport)
        if not loopback(event.get("peer")) or transport == "tcp" and not loopback(event.get("java_peer")):
            raise ValueError("Geyser capture requires loopback connections")
        return index

    start, startup = find("START", geyser_version=bridge["version"], via_version=via["version"] if via else None)
    if not loopback(startup.get("java_bind")) or not loopback(startup.get("bedrock_bind")):
        raise ValueError("Geyser capture requires loopback listeners")
    native_client = session("java", start, "tcp")
    bedrock_client = session("rider", start, bridge["transport"])
    self_index, own = find("SELF", after=bedrock_client, client="rider")
    horse_index, horse = find("HORSE", after=self_index, client="rider")
    ready, initial = find("PROBE", after=max(native_client, self_index), phase="ready", seat=-1)
    ids = {key: initial.get(key) for key in ("horse", "driver", "rider")}
    if any(type(value) is not int or value <= 0 for value in ids.values()) or len(set(ids.values())) != 3:
        raise ValueError("Geyser capture needs distinct native horse, driver, and rider IDs")
    rider_name = initial.get("rider_name")
    if not isinstance(rider_name, str) or not rider_name.strip():
        raise ValueError("Geyser capture must identify the fixture rider")
    driver_mount, _ = find("MOUNT", after=native_client, client="java", vehicle=ids["horse"], passengers=[ids["driver"]])
    click, _ = find("CLICK", after=max(ready, horse_index, driver_mount), client="rider", id=horse["id"])
    mounted, native_seat = find("PROBE", after=click, phase="mounted", **ids)
    seat = native_seat.get("seat")
    if type(seat) is not int or seat <= 0 or seat in ids.values():
        raise ValueError("Geyser capture needs a distinct native rear seat after the click")

    def movement_checkpoints(start, stop=None):
        points = []
        checkpoint = start
        for step in (7, 14, 21):
            checkpoint, sample = find("CHECKPOINT", after=checkpoint, before=stop, step=step, seat=seat, **ids)
            points.append((checkpoint, xyz(sample, "rider_xyz")))
        moved, sample = find("PROBE", after=checkpoint, before=stop, phase="moved", seat=seat, **ids)
        return points + [(moved, xyz(sample, "rider_xyz"))]

    mount, link = find("LINK", after=click, client="rider", action="mount", rider=own["id"])
    actor = link["id"]
    _, stand = find("STAND", after=click, before=mount, client="rider", id=actor)
    if any(type(value) is not int or value <= 0 for value in (actor, horse["id"], own["id"])) or len({actor, horse["id"], own["id"]}) != 3:
        raise ValueError("Geyser capture needs distinct Bedrock horse, rider, and seat IDs")
    before = xyz(native_seat, "rider_xyz")
    if not seat_at(stand, before):
        raise ValueError("Geyser capture must show the projected seat at the initial rider position")
    motion, _ = find("MOTION_START", after=max(mounted, mount), seat=seat, **ids)
    if not java_attachment(events[click + 1:motion], seat=seat, **ids):
        raise ValueError("Geyser capture must show the native Java horse-root attachment with the driver first")
    checkpoints = movement_checkpoints(motion)
    moved, after = checkpoints[-1]
    late_client = session("late", moved, bridge["transport"])
    verify_movement(events, "rider", actor, before, checkpoints, motion, late_client)
    late_player, visible_rider = find("PLAYER", after=late_client, client="late", name=rider_name)
    late_mount, late_link = find("LINK", after=late_player, client="late", action="mount", rider=visible_rider["id"])
    late_actor = late_link["id"]
    _, late_stand = find("STAND", after=late_client, before=late_mount, client="late", id=late_actor)
    if any(type(value) is not int or value <= 0 for value in (late_actor, visible_rider["id"])) or (
            late_actor == visible_rider["id"] or not seat_at(late_stand, after)):
        raise ValueError("Geyser capture must show the late observer the same mounted position")
    dismount, _ = find("DISMOUNT", after=mount, client="rider")
    late_motion, _ = find("MOTION_START", after=late_mount, before=dismount, seat=seat, **ids)
    late_checkpoints = movement_checkpoints(late_motion, dismount)
    verify_movement(events, "late", late_actor, after, late_checkpoints, late_motion, dismount)
    find("PROBE", after=dismount, phase="dismounted", seat=-1, **ids)
    for client, linked, vehicle, rider in (
        ("rider", mount, actor, own["id"]),
        ("late", late_mount, late_actor, visible_rider["id"]),
    ):
        unlink, _ = find("LINK", after=linked, client=client, action="remove", id=vehicle, rider=rider)
        if unlink < dismount:
            raise ValueError(f"Geyser capture lost the {client} client's seat link before dismount")
        removed, _ = find("REMOVE", after=unlink, client=client, id=vehicle)
        for index, event in enumerate(events[linked + 1:], linked + 1):
            if event.get("client") != client:
                continue
            kind = event.get("kind")
            if kind == "SESSION" and index < removed:
                raise ValueError(f"Geyser capture changed the {client} client's session before seat cleanup")
            if kind == "REMOVE" and index < unlink and event.get("id") in (vehicle, rider):
                raise ValueError(f"Geyser capture lost the {client} client's seat or rider before unlink")
            if kind == "LINK" and event.get("action") == "mount" and event.get("rider") == rider:
                if index > unlink:
                    raise ValueError(f"Geyser capture reattached the {client} client's rider after unlink")
                if event.get("id") != vehicle:
                    raise ValueError(f"Geyser capture switched the {client} client's rider to another seat before unlink")


def verified_geyser(capture_bytes, native, target):
    capture = json.loads(capture_bytes)
    if (not isinstance(capture, dict) or capture.get("schema") != 1
            or capture.get("kind") != "localhost-java-and-bedrock-protocol-probe"):
        raise ValueError("Missing structured Geyser protocol capture")
    expected = {key: native[key] for key in ("minecraft", "platform", "server")}
    expected["artifact_sha256"] = native.get("artifact_sha256", native.get("sha256"))
    run = capture.get("run")
    if not isinstance(run, dict) or any(run.get(key) != expected[key] for key in expected):
        raise ValueError("Geyser capture names a different artifact or Java server")
    distribution, via_required = target
    bridge = run.get("bridge")
    if not versioned_artifact(bridge) or bridge.get("distribution") != distribution:
        raise ValueError("Geyser capture must identify the exact local bridge")
    if bridge.get("transport") != "in-process":
        raise ValueError("Geyser release targets require an in-process protocol capture")
    via = run.get("via_version")
    if (via_required or via is not None) and not versioned_artifact(via):
        raise ValueError("Geyser capture must identify the exact ViaVersion artifact below the native Java protocol")
    hashes = ("fixture_sha256", "probe_sha256", "client_sha256")
    if any(not valid_hash(run.get(key)) for key in hashes):
        raise ValueError("Geyser capture must identify the executed fixture, probe, and client")
    if distribution != "geyser-spigot" and run["fixture_sha256"] != native.get("fixture_sha256"):
        raise ValueError("Geyser capture used a different mod fixture from the Java run")
    verify_events(capture.get("events"), bridge, via)
    result = {"schema": 1, "kind": "bedrock-protocol", "result": "pass", "network": "loopback", **expected,
              **{key: run[key] for key in hashes}, "packet_capture_sha256": hashlib.sha256(capture_bytes).hexdigest(),
              "bridge": {key: bridge[key] for key in ("distribution", "transport", "version", "sha256")},
              "checks": dict.fromkeys(REQUIRED_CHECKS, True)}
    if via is not None:
        result["via_version"] = {key: via[key] for key in ("version", "sha256")}
    return result
