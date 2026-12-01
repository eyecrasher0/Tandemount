"""Exercise the release artifact/evidence contract with compiled fixture JARs."""

from contextlib import redirect_stdout
import copy
import io
import json
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest
from unittest.mock import patch
import zipfile

import publication_plan
import publish_modrinth
import release_audit
import test_collect_release
from geyser_evidence import verified_geyser
from native_evidence import normalize
from project_metadata import release_project
from release_audit import audit, child, digest
from resolve_platforms import VERSIONS
from test_source_archive import commit, git


class ReleaseAuditTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.compile_dir = tempfile.TemporaryDirectory()
        directory = Path(cls.compile_dir.name)
        source = directory / "AuditFixture.java"
        source.write_text("public final class AuditFixture { public static int riders() { return 2; } }\n")
        subprocess.run(["javac", "--release", "8", str(source)], check=True, capture_output=True)
        cls.class_bytes = source.with_suffix(".class").read_bytes()

    @classmethod
    def tearDownClass(cls):
        cls.compile_dir.cleanup()

    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.root = Path(self.temp.name)
        self.evidence = self.root / "evidence"
        (self.evidence / "raw").mkdir(parents=True)
        self.license = b"Release audit fixture license contract\n"
        (self.root / "LICENSE").write_bytes(self.license)
        (self.root / "project.json").write_text(json.dumps({
            "name": "Tandemount", "id": "tandemount", "version": "1.0.0", "group": "dev.eyecrasher",
            "author": "EyeCrasher", "license": "GPL-3.0-only", "github": "eyecrasher0/Tandemount",
        }))
        (self.root / "release").mkdir()
        (self.root / "release/project.json").write_text('{"version":"1.0.0"}')
        self.jar = self.root / "tandemount-forge-1.0.0+1.7.10.jar"
        self.write_jar()
        self.matrix = {"targets": [
            {"minecraft": v, "java": 8, "platforms": {"forge": {"available": v == "1.7.10"}}}
            for v in VERSIONS]}
        self.artifact = {"id": "forge-1.7.10", "file": self.jar.name, "sha256": digest(self.jar),
                         "java_min": 8, "minecraft": ["1.7.10"], "platforms": ["forge"],
                         "native_results": []}
        self.manifest = {"schema": 1, "name": "Tandemount", "license": "GPL-3.0-only",
                         "release_version": "1.0.0", "source_commit": "a" * 40, "artifacts": [self.artifact]}
        self.report = {"minecraft": "1.7.10", "platform": "forge", "kind": "native",
                       "artifact_sha256": self.artifact["sha256"], "result": "pass",
                       "server_version": "Fixture server metadata",
                       "checks": dict.fromkeys(test_collect_release.EXPECTED_JAVA_CHECKS, True)}
        self.save_report()
        self.save_matrix()

    def write_jar(self, extra=None):
        with zipfile.ZipFile(self.jar, "w") as jar:
            jar.writestr("AuditFixture.class", self.class_bytes)
            jar.writestr("LICENSE", self.license)
            jar.writestr("mcmod.info", '[{"modid":"tandemount","version":"1.0.0","mcversion":"1.7.10"}]')
            jar.writestr("META-INF/MANIFEST.MF",
                         "Manifest-Version: 1.0\nImplementation-Version: 1.0.0\n"
                         "Tandemount-Minecraft: 1.7.10\nTandemount-Loader: forge\n"
                         "FMLCorePlugin: dev.eyecrasher.tandemount.legacy.core.CorePlugin\n")
            for key, value in (extra or {}).items():
                jar.writestr(key, value)

    def save_report(self):
        raw = self.evidence / "raw" / "fixture.json"
        raw.write_text(json.dumps({"fixture_assertions": self.report["checks"]}))
        raw_hash = digest(raw)
        raw.replace(raw.with_name(raw_hash + ".json"))
        self.report["raw_report_sha256"] = raw_hash
        normal = self.evidence / "forge-1.7.10.json"
        normal.write_text(json.dumps(self.report))
        self.artifact["native_results"] = [{"file": normal.name, "sha256": digest(normal), "raw_sha256": raw_hash}]

    def save_matrix(self):
        path = self.root / "platforms.json"
        path.write_text(json.dumps(self.matrix))
        self.manifest["matrix_sha256"] = digest(path)

    def run_audit(self):
        return audit(self.root, self.matrix, self.manifest, self.evidence)

    def assert_failed(self, message):
        result = self.run_audit()
        self.assertEqual(result["result"], "fail")
        self.assertTrue(any(message in error for error in result["errors"]), result)

    def test_matching_artifact_and_complete_native_contract_pass(self):
        result = self.run_audit()
        self.assertEqual(result["result"], "pass", result)
        self.assertEqual(result["native_verified_targets"], 1)

    def test_modified_artifact_is_rejected(self):
        self.write_jar({"changed.txt": "different build"})
        self.assert_failed("Artifact SHA256 mismatch")

    def test_universal_artifact_can_declare_only_its_exact_available_pairs(self):
        self.artifact.pop("minecraft")
        self.artifact.pop("platforms")
        self.artifact["targets"] = [{"minecraft": "1.7.10", "platform": "forge"}]
        self.assertEqual(self.run_audit()["result"], "pass")

    def test_duplicate_target_in_universal_artifact_is_rejected(self):
        self.artifact["targets"] = [{"minecraft": "1.7.10", "platform": "forge"}] * 2
        self.assert_failed("Duplicate exact target")

    def test_evidence_for_a_previous_build_is_rejected(self):
        self.report["artifact_sha256"] = "0" * 64
        self.save_report()
        self.assert_failed("Native evidence artifact hash mismatch")

    def test_only_bootstrap_evidence_is_insufficient(self):
        self.report["checks"] = {"bootstrap": True}
        self.save_report()
        self.assert_failed("Native checks incomplete")

    def test_model_evidence_cannot_be_presented_as_native(self):
        self.report["kind"] = "model"
        self.save_report()
        self.assert_failed("Native server execution evidence incomplete")

    def test_failed_native_check_is_rejected(self):
        self.report["checks"]["driver-control"] = False
        self.save_report()
        self.assert_failed("driver-control")

    def test_absent_legacy_dismount_event_is_disclosed_separately(self):
        self.report["checks"]["cancelled-dismount"] = "not-applicable"
        self.report["not_applicable"] = {"cancelled-dismount": "Forge 1.7.10 has no EntityMountEvent"}
        self.save_report()
        result = self.run_audit()
        self.assertEqual(result["result"], "pass", result)
        self.assertEqual(result["not_applicable"][0]["check"], "cancelled-dismount")

    def test_unexplained_missing_cancellation_event_is_rejected(self):
        self.report["checks"]["cancelled-dismount"] = "not-applicable"
        self.save_report()
        self.assert_failed("cancelled-dismount")

    def test_unrelated_native_check_cannot_be_exempted(self):
        self.report["checks"]["world-change"] = "not-applicable"
        self.report["not_applicable"] = {"world-change": "Fixture did not exercise this behavior"}
        self.save_report()
        self.assert_failed("world-change")

    def test_missing_available_target_is_rejected(self):
        self.matrix["targets"][1]["platforms"]["forge"]["available"] = True
        self.save_matrix()
        self.assert_failed("do not cover all required targets")

    def test_unavailable_target_claim_is_rejected(self):
        self.artifact["minecraft"].append("1.8.9")
        self.assert_failed("Targets outside the release scope")

    def test_missing_native_result_stays_unverified(self):
        self.artifact["native_results"] = []
        self.assert_failed("Native coverage missing")

    def test_wrong_platform_descriptor_is_rejected(self):
        self.matrix["targets"][0]["platforms"] = {"paper": {"available": True}}
        self.save_matrix()
        self.artifact["platforms"] = ["paper"]
        self.assert_failed("Plugin descriptor missing")

    def test_duplicate_targets_are_rejected(self):
        other = copy.deepcopy(self.artifact)
        other["id"] = "duplicate"
        other["file"] = "second.jar"
        (self.root / "second.jar").write_bytes(self.jar.read_bytes())
        self.manifest["artifacts"].append(other)
        self.assert_failed("Targets declared by several artifacts")

    def test_path_escape_is_rejected(self):
        self.artifact["file"] = "../outside.jar"
        self.assert_failed("Path must remain inside")

    def test_embedded_runtime_files_are_rejected(self):
        self.write_jar({"server.properties": "sensitive-runtime-config"})
        self.artifact["sha256"] = digest(self.jar)
        self.assert_failed("Private/runtime files in JAR")

    def test_license_mismatch_is_rejected(self):
        (self.root / "LICENSE").write_text("different license")
        self.assert_failed("Packaged GPL-3.0 text")

    def geyser_candidate(self):
        version, game = "1.0.1", "1.20.5"
        project_path = self.root / "project.json"
        project = json.loads(project_path.read_bytes())
        project_path.write_text(json.dumps({**project, "version": version}))
        (self.root / "release/project.json").write_text(json.dumps({
            "version": version, "geyser_targets": {version: {
                "bukkit_minimum": game, "java_minecraft": "26.3",
                "bukkit_platforms": ["paper"], "mod_platforms": ["fabric", "neoforge"],
            }},
        }))
        target = next(t for t in self.matrix["targets"] if t["minecraft"] == game)
        target["platforms"]["paper"] = {"available": True}
        self.save_matrix()
        path = self.root / "tandemount-bukkit-1.0.1+1.20.5.jar"
        with zipfile.ZipFile(path, "w") as jar:
            jar.writestr("AuditFixture.class", self.class_bytes)
            jar.writestr("LICENSE", self.license)
            jar.writestr("META-INF/MANIFEST.MF",
                         "Manifest-Version: 1.0\nImplementation-Version: 1.0.1\n"
                         "Tandemount-Minecraft-Target: 1.20.5\nTandemount-Loader: bukkit\n")
            jar.writestr("plugin.yml", "name: Tandemount\nversion: 1.0.1\n"
                         "main: dev.eyecrasher.tandemount.TandemountPlugin\n")
        self.artifact.update(id="plugin-" + game, file=path.name, minecraft=[game], platforms=["paper"],
                             sha256=digest(path))
        self.manifest["release_version"] = version
        fixture = test_collect_release.NativeCollectionTest()
        self.java = fixture.plugin(game)
        sha = self.artifact["sha256"]
        self.java.update(artifact_sha256=sha, official_client_attachment=fixture.proof(game, sha))
        self.report = normalize(self.java, "plugin")

        def event(kind, **fields):
            return {"kind": kind, **fields}

        def session(client):
            transport = {"transport": "tcp", "java_peer": "127.0.0.1"} if client == "java" else {"transport": "in-process"}
            return event("SESSION", client=client, peer="127.0.0.1", **transport)

        def probe(phase, seat, **fields):
            return event("PROBE", phase=phase, horse=10, driver=11, rider=12, seat=seat, **fields)

        def checkpoint(step, x, y, z):
            return event("CHECKPOINT", step=step, horse=10, driver=11, rider=12, seat=13, rider_xyz=[x, y, z])

        run = {"minecraft": game, "platform": "paper", "artifact_sha256": sha, "server": self.java["server"],
               "bridge": {"distribution": "geyser-spigot", "transport": "in-process", "version": "2.12.1", "sha256": "b" * 64},
               "via_version": {"version": "5.9.2", "sha256": "c" * 64},
               "fixture_sha256": "d" * 64, "probe_sha256": "e" * 64, "client_sha256": "f" * 64}
        capture = {"schema": 1, "kind": "localhost-java-and-bedrock-protocol-probe", "run": run, "events": [
            event("START", geyser_version="2.12.1", via_version="5.9.2", java_bind="127.0.0.1", bedrock_bind="127.0.0.1"),
            session("java"),
            session("rider"),
            event("SELF", client="rider", id=101),
            event("HORSE", client="rider", id=102),
            event("MOUNT", client="java", vehicle=10, passengers=[11]),
            probe("ready", -1, rider_name="FixtureRider"),
            event("CLICK", client="rider", id=102),
            event("MOUNT", client="java", vehicle=13, passengers=[12]),
            probe("mounted", 13, rider_xyz=[3, 70.8125, 2.5]),
            event("STAND", client="rider", id=110, xyz=[3, 71.1625, 2.5]),
            event("LINK", client="rider", id=110, rider=101, action="mount"),
            event("MOUNT", client="java", vehicle=10, passengers=[11, 14]),
            event("MOUNT", client="java", vehicle=15, passengers=[13]),
            event("MOUNT", client="java", vehicle=14, passengers=[15]),
            event("MOTION_START", horse=10, driver=11, rider=12, seat=13),
            event("MOVE", client="rider", id=110, xyz=[4.75, 71.1625, 2.5]),
            checkpoint(7, 4.75, 70.8125, 2.5),
            checkpoint(14, 6.5, 70.6875, 2.75),
            event("MOVE", client="rider", id=110, xyz=[6.5, 71.0375, 2.75]),
            event("MOVE", client="rider", id=110, xyz=[8.25, 71.1625, 2.5]),
            checkpoint(21, 8.25, 70.8125, 2.5),
            event("MOVE", client="rider", id=110, xyz=[10, 71.1625, 2.5]),
            probe("moved", 13, rider_xyz=[10, 70.8125, 2.5]),
            session("late"),
            event("PLAYER", client="late", id=201, name="FixtureRider"),
            event("STAND", client="late", id=240, xyz=[10, 71.1625, 2.5]),
            event("LINK", client="late", id=240, rider=201, action="mount"),
            event("MOTION_START", horse=10, driver=11, rider=12, seat=13),
            checkpoint(7, 4.75, 70.8125, 2.5),
            event("MOVE", client="late", id=240, xyz=[4.75, 71.1625, 2.5]),
            event("MOVE", client="late", id=240, xyz=[6.5, 71.0375, 2.75]),
            checkpoint(14, 6.5, 70.6875, 2.75),
            event("MOVE", client="late", id=240, xyz=[8.25, 71.1625, 2.5]),
            checkpoint(21, 8.25, 70.8125, 2.5),
            probe("moved", 13, rider_xyz=[10, 70.8125, 2.5]),
            event("MOVE", client="late", id=240, xyz=[10, 71.1625, 2.5]),
            event("DISMOUNT", client="rider"),
            event("LINK", client="rider", id=110, rider=101, action="remove"),
            event("REMOVE", client="rider", id=110),
            event("LINK", client="late", id=240, rider=201, action="remove"),
            event("REMOVE", client="late", id=240),
            probe("dismounted", -1),
        ]}
        self.geyser = {"schema": 1, "kind": "bedrock-protocol", "result": "pass", "network": "loopback",
                       **copy.deepcopy(run), "checks": {
                           "bedrock-interaction-opens-rear-seat": True,
                           "bedrock-client-receives-seat-and-rider-link": True,
                           "bedrock-seat-follows-passenger-position": True,
                           "bedrock-late-observer-receives-seat-and-rider-link": True,
                           "bedrock-dismount-removes-seat-and-rider-link": True,
                       }}
        return capture

    def save_geyser_candidate(self, capture=None):
        raw = self.evidence / "raw" / "java.json"
        raw.write_text(json.dumps(self.java))
        java_hash = digest(raw)
        raw.replace(raw.with_name(java_hash + ".json"))
        self.report["raw_report_sha256"] = java_hash
        proof = {"file": "paper-1.20.5.json", "raw_sha256": java_hash}
        capture_path = None
        if capture is not None:
            raw = self.evidence / "raw" / "geyser.json"
            raw.write_text(json.dumps(capture))
            sha = digest(raw)
            capture_path = raw.replace(raw.with_name(sha + ".json"))
            proof["geyser_raw_sha256"] = sha
            self.report["geyser"] = {**self.geyser, "packet_capture_sha256": sha}
        report_path = self.evidence / proof["file"]
        report_path.write_text(json.dumps(self.report))
        self.artifact["native_results"] = [{**proof, "sha256": digest(report_path)}]
        return capture_path

    def test_geyser_release_needs_java_and_bedrock_on_its_exact_targets(self):
        capture = self.geyser_candidate()
        self.save_geyser_candidate()
        self.assert_failed("Missing raw Geyser evidence")
        trace = self.save_geyser_candidate(capture)
        result = self.run_audit()
        self.assertEqual(result["result"], "pass", result)
        self.assertEqual(result["expected_targets"], 1)
        trace.write_bytes(b"replacement capture")
        self.assert_failed("Raw Geyser evidence hash mismatch")

    def test_identity_only_java_report_cannot_supply_passing_checks(self):
        capture = self.geyser_candidate()
        self.java = {key: self.java[key] for key in ("minecraft", "platform", "artifact_sha256", "server")}
        self.save_geyser_candidate(capture)
        self.assert_failed("Raw Java report does not establish the audited Java checks")

    def test_pass_summary_cannot_cover_a_failed_capture(self):
        capture = self.geyser_candidate()
        for missing in ("CLICK", "MOVE", "DISMOUNT", "REMOVE"):
            with self.subTest(missing=missing):
                filtered = [event for event in capture["events"] if event["kind"] != missing]
                self.save_geyser_candidate({**capture, "events": filtered})
                self.assert_failed("Geyser capture")
        new_events = copy.deepcopy(capture["events"])
        late_remove = next(i for i, event in enumerate(new_events) if event["kind"] == "REMOVE" and event["client"] == "late")
        new_events[late_remove - 1], new_events[late_remove] = new_events[late_remove], new_events[late_remove - 1]
        self.save_geyser_candidate({**capture, "events": new_events})
        self.assert_failed("missing an ordered REMOVE event")

    def test_bedrock_link_must_survive_until_dismount_and_unlink_before_actor_removal(self):
        capture = self.geyser_candidate()
        events = capture["events"]
        dismount = next(i for i, event in enumerate(events) if event["kind"] == "DISMOUNT")
        for client, seat, passenger in (("rider", 110, 101), ("late", 240, 201)):
            movement = next(i for i, event in enumerate(events) if event["kind"] == "MOVE" and event["client"] == client)
            link = {"kind": "LINK", "client": client, "id": seat, "rider": passenger, "action": "mount"}
            unlink = {**link, "action": "remove"}
            remove_seat = {"kind": "REMOVE", "client": client, "id": seat}
            session = next(event for event in events if event["kind"] == "SESSION" and event["client"] == client)
            for at, unexpected, reason in (
                (movement, unlink, f"lost the {client} client's seat link before dismount"),
                (movement, remove_seat, f"lost the {client} client's seat or rider before unlink"),
                (movement, {**remove_seat, "id": passenger}, f"lost the {client} client's seat or rider before unlink"),
                (movement, {**link, "id": seat + 1}, f"switched the {client} client's rider to another seat"),
                (movement, session, f"changed the {client} client's session before seat cleanup"),
                (dismount + 1, remove_seat, f"lost the {client} client's seat or rider before unlink"),
            ):
                with self.subTest(client=client, unexpected=unexpected, at=at):
                    self.save_geyser_candidate({**capture, "events": events[:at] + [unexpected] + events[at:]})
                    self.assert_failed(reason)

    def test_bedrock_rider_stays_unlinked_through_and_after_cleanup(self):
        capture = self.geyser_candidate()
        events = capture["events"]
        for client, seat, passenger in (("rider", 110, 101), ("late", 240, 201)):
            removed = next(i for i, event in enumerate(events) if event["kind"] == "REMOVE" and event["client"] == client)
            for at, vehicle in ((removed, seat), (len(events), seat), (len(events), seat + 1)):
                with self.subTest(client=client, at=at, vehicle=vehicle):
                    reattach = [{"kind": "LINK", "client": client, "id": vehicle, "rider": passenger, "action": "mount"}]
                    if at == len(events):
                        reattach.insert(0, {"kind": "STAND", "client": client, "id": vehicle, "xyz": [10, 71.1625, 2.5]})
                    self.save_geyser_candidate({**capture, "events": events[:at] + reattach + events[at:]})
                    self.assert_failed(f"reattached the {client} client's rider after unlink")

    def test_bedrock_observer_motion_must_precede_the_first_rider_dismount(self):
        capture = self.geyser_candidate()
        events = capture["events"]
        first_movement = next(i for i, event in enumerate(events) if event["kind"] == "MOVE")
        early = {"kind": "DISMOUNT", "client": "rider"}
        self.save_geyser_candidate({**capture, "events": events[:first_movement] + [early] + events[first_movement:]})
        self.assert_failed("missing an ordered MOTION_START event")

    def test_java_mount_uses_the_final_graph_before_motion(self):
        capture = self.geyser_candidate()
        events = capture["events"]
        root = next(i for i, event in enumerate(events) if event.get("passengers") == [11, 14])
        motion = next(i for i, event in enumerate(events) if event["kind"] == "MOTION_START")
        rejected = {
            "detached seat": events[:root] + events[root + 1:],
            "driver out of first slot": events[:root] + [{**events[root], "passengers": [14, 11]}] + events[root + 1:],
            "stale horse mount": events[:motion] + [{**events[root], "passengers": [11]}] + events[motion:],
            "horse has a parent": events[:motion] + [{**events[root], "vehicle": 16, "passengers": [10]}] + events[motion:],
            "late helper edge": events[:motion - 1] + [events[motion], events[motion - 1]] + events[motion + 1:],
        }
        for scenario, bad in rejected.items():
            with self.subTest(scenario=scenario):
                self.save_geyser_candidate({**capture, "events": bad})
                self.assert_failed("native Java horse-root attachment with the driver first")

    def test_final_jump_or_late_playback_cannot_prove_intermediate_movement(self):
        capture = self.geyser_candidate()
        events = capture["events"]
        moves = [event for event in events if event["kind"] == "MOVE" and event["client"] == "rider"]
        jump = [event for event in events if event not in moves[:-1]]
        finish = next(i for i, event in enumerate(jump) if event.get("phase") == "moved")
        self.save_geyser_candidate({**capture, "events": jump})
        self.assert_failed("following the passenger at each checkpoint")
        self.save_geyser_candidate({**capture, "events": jump[:finish - 1] + moves + jump[finish:]})
        self.assert_failed("following the passenger at each checkpoint")
        different_actor = [{**event, "id": 240} if event in moves[:-1] else event for event in events]
        self.save_geyser_candidate({**capture, "events": different_actor})
        self.assert_failed("following the passenger at each checkpoint")
        for axis in range(3):
            with self.subTest(axis=axis):
                shifted = copy.deepcopy(events)
                next(event for event in shifted if event["kind"] == "MOVE")["xyz"][axis] += 0.25
                self.save_geyser_candidate({**capture, "events": shifted})
                self.assert_failed("following the passenger at each checkpoint")

    def test_late_observer_must_receive_motion_for_its_linked_seat_before_dismount(self):
        capture = self.geyser_candidate()
        events = capture["events"]
        motions = [i for i, event in enumerate(events) if event["kind"] == "MOTION_START"]
        dismount = next(i for i, event in enumerate(events) if event["kind"] == "DISMOUNT")
        self.save_geyser_candidate({**capture, "events": events[:motions[1]] + events[dismount:]})
        self.assert_failed("missing an ordered MOTION_START event")
        late_moves = [i for i, event in enumerate(events) if event["kind"] == "MOVE" and event["client"] == "late"]
        shifted = copy.deepcopy(events)
        shifted[late_moves[1]]["xyz"][1] += 0.25
        rejected = {
            "late observer sees no motion": [event for i, event in enumerate(events) if i not in late_moves],
            "wrong client": [{**event, "client": "rider"} if i in late_moves else event for i, event in enumerate(events)],
            "wrong actor": [{**event, "id": 241} if i in late_moves else event for i, event in enumerate(events)],
            "wrong height": shifted,
            "final position after dismount": events[:dismount - 1] + [events[dismount], events[dismount - 1]] + events[dismount + 1:],
        }
        for scenario, bad in rejected.items():
            with self.subTest(scenario=scenario):
                self.save_geyser_candidate({**capture, "events": bad})
                self.assert_failed("late client's projected seat following the passenger at each checkpoint")

    def test_geyser_capture_must_match_executed_build_and_viaversion(self):
        capture = self.geyser_candidate()
        run = capture["run"]
        self.save_geyser_candidate({**capture, "run": {**run, "server": {**run["server"], "build": "another"}}})
        self.assert_failed("Geyser capture names a different artifact or Java server")
        del run["via_version"]
        self.save_geyser_candidate(capture)
        self.assert_failed("Geyser capture must identify the exact ViaVersion artifact")

    def test_geyser_requires_matching_startup_and_loopback_session(self):
        capture = self.geyser_candidate()
        capture["events"][0]["geyser_version"] = "different"
        self.save_geyser_candidate(capture)
        self.assert_failed("missing an ordered START event")
        capture["events"][0]["geyser_version"] = capture["run"]["bridge"]["version"]
        capture["events"][2]["peer"] = "192.0.2.1"
        self.save_geyser_candidate(capture)
        self.assert_failed("requires loopback connections")

    def test_bukkit_release_requires_direct_transport_for_both_bedrock_sessions(self):
        capture = self.geyser_candidate()
        target = ("geyser-spigot", True)
        tcp = copy.deepcopy(capture)
        tcp["run"]["bridge"]["transport"] = "tcp"
        for event in tcp["events"]:
            if event["kind"] == "SESSION":
                event.update(transport="tcp", java_peer="127.0.0.1")
        with self.assertRaisesRegex(ValueError, "require an in-process protocol capture"):
            verified_geyser(json.dumps(tcp).encode(), self.java, target)
        for client in ("rider", "late"):
            with self.subTest(client=client):
                mixed = copy.deepcopy(capture)
                session = next(event for event in mixed["events"] if event["kind"] == "SESSION" and event["client"] == client)
                session.update(transport="tcp", java_peer="127.0.0.1")
                with self.assertRaisesRegex(ValueError, "missing an ordered SESSION event"):
                    verified_geyser(json.dumps(mixed).encode(), self.java, target)

    def test_mod_geyser_requires_direct_transport_and_the_executed_fixture(self):
        for platform in ("fabric", "neoforge"):
            with self.subTest(platform=platform):
                capture = self.geyser_candidate()
                self.java.update(minecraft="26.3", platform=platform,
                                 server={**self.java["server"], "minecraft": "26.3", "platform": platform})
                capture["run"].update(minecraft="26.3", platform=platform, server=self.java["server"])
                bridge = capture["run"]["bridge"]
                bridge["distribution"] = "geyser-" + platform
                target = (bridge["distribution"], False)
                bridge["transport"] = "tcp"
                with self.assertRaisesRegex(ValueError, "require an in-process protocol capture"):
                    verified_geyser(json.dumps(capture).encode(), self.java, target)
                bridge["transport"] = "in-process"
                with self.assertRaisesRegex(ValueError, "different mod fixture"):
                    verified_geyser(json.dumps(capture).encode(), self.java, target)
                self.java["fixture_sha256"] = capture["run"]["fixture_sha256"]
                self.assertEqual(verified_geyser(json.dumps(capture).encode(), self.java, target)["result"], "pass")

    def test_stage_and_publish_bind_the_archive_and_recheck_the_capture(self):
        capture = self.save_geyser_candidate(self.geyser_candidate())
        (self.root / ".gitignore").write_text("/*.jar\n/*.zip\n/artifacts.json\n/plan.json\n/evidence/\n/dist/\n")
        (self.root / "README.md").write_text("# Test release source\n")
        (self.root / "Addon.java").write_text("class Addon {}\n")
        tracked = {".gitignore", "README.md", "Addon.java", "LICENSE", "platforms.json", "project.json",
                   "release/project.json"}
        git(self.root, "init", "--quiet")
        git(self.root, "add", "--", *sorted(tracked))
        head = commit(self.root)
        self.manifest["source_commit"] = head
        archive = self.root / "Tandemount-1.0.1-source.zip"
        manifest = self.root / "artifacts.json"
        prefix = "Tandemount-1.0.1/"
        complete = git(self.root, "archive", "--format=zip", "--prefix=" + prefix, "HEAD")

        def write_candidate(raw):
            archive.write_bytes(raw)
            self.manifest["source"] = {"file": archive.name, "version": "1.0.1", "sha256": digest(archive),
                                       "source_commit": head, "files": len(tracked)}
            manifest.write_text(json.dumps(self.manifest))

        dist = self.root / "dist" / "1.0.1"
        previous = dist.parent / "1.0.0"
        previous.mkdir(parents=True)
        (previous / "SHA256SUMS").write_text("historical checksums")
        plan_file = self.root / "plan.json"
        args = ["publication_plan.py", "--manifest", str(manifest), "--evidence", str(self.evidence), "--output",
                str(plan_file), "--dist", str(dist)]
        project = release_project(self.root)
        incomplete = io.BytesIO()
        with zipfile.ZipFile(incomplete, "w") as source:
            source.writestr(prefix + "LICENSE", self.license)
        write_candidate(incomplete.getvalue())
        with (patch("release_audit.ROOT", self.root), patch.object(sys, "argv", ["release_audit.py", *args[1:5]]),
              redirect_stdout(io.StringIO()) as output):
            self.assertEqual(release_audit.main(), 1)
            self.assertIn("Source archive inventory differs from the committed tree", json.loads(output.getvalue())["errors"])
        with (patch("publication_plan.ROOT", self.root), patch("publication_plan.release_project", return_value=project),
              patch.object(sys, "argv", args), redirect_stdout(io.StringIO())):
            with self.assertRaisesRegex(ValueError, "Source archive inventory differs from the committed tree"):
                publication_plan.main()
            self.assertFalse(plan_file.exists())
            write_candidate(complete)
            publication_plan.main()
        with (patch("release_audit.ROOT", self.root), patch.object(sys, "argv", ["release_audit.py", *args[1:5]]),
              redirect_stdout(io.StringIO()) as output):
            self.assertEqual(release_audit.main(), 0)
            self.assertEqual(json.loads(output.getvalue())["native_verified_targets"], 1)
        plan = json.loads(plan_file.read_bytes())
        staged = Path(plan["source"]["file"])
        self.assertEqual(staged.read_bytes(), complete)
        with zipfile.ZipFile(staged) as source:
            self.assertEqual({name for name in source.namelist() if not name.endswith("/")},
                             {prefix + path for path in tracked})
            self.assertEqual(source.read(prefix + "Addon.java"), b"class Addon {}\n")
        self.assertEqual(plan["source"]["sha256"], digest(archive))
        self.assertIn(digest(archive) + "  " + archive.name, (dist / "SHA256SUMS").read_text().splitlines())
        self.assertEqual((previous / "SHA256SUMS").read_text(), "historical checksums")
        with patch("publish_modrinth.ROOT", self.root):
            self.assertEqual(publish_modrinth.validate_plan(plan, self.matrix, manifest, project), 1)
            altered = io.BytesIO()
            with zipfile.ZipFile(io.BytesIO(complete)) as original, zipfile.ZipFile(altered, "w") as source:
                for entry in original.infolist():
                    contents = b"class DifferentAddon {}\n" if entry.filename == prefix + "Addon.java" else original.read(entry)
                    source.writestr(entry, contents)
            write_candidate(altered.getvalue())
            staged.write_bytes(altered.getvalue())
            verification = Path(plan["verification"])
            original_report = verification.read_bytes()
            changed = {**plan, "manifest_sha256": digest(manifest), "source": {**plan["source"], "sha256": digest(staged)}}
            verification.write_text(json.dumps({**json.loads(original_report), "manifest_sha256": changed["manifest_sha256"],
                                                "source_archive_sha256": changed["source"]["sha256"]}))
            changed["verification_sha256"] = digest(verification)
            with self.assertRaisesRegex(ValueError, "Source archive contents differ from commit"):
                publish_modrinth.validate_plan(changed, self.matrix, manifest, project)
            write_candidate(complete)
            staged.write_bytes(complete)
            verification.write_bytes(original_report)
            capture.unlink()
            with self.assertRaisesRegex(ValueError, "Release evidence failed re-audit"):
                publish_modrinth.validate_plan(plan, self.matrix, manifest, project)


if __name__ == "__main__":
    unittest.main()
