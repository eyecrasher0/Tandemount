# Release evidence

The root `project.json` defines the project identity. `tools/collect_release.py`
produces the release manifest from current compiled artifacts and native matrix
records.
After a complete audit, `build/release/<version>/latest-artifacts.json` points
to the manifest alongside its reports under `build/release/<version>/candidates/`.
Collection refuses changed source, changed raw reports, mismatched artifact
hashes, and missing named behavioral checks; it does not convert an overall
fixture result into blanket compatibility.

Each artifact entry identifies an exact file, SHA256, required Java version,
Minecraft versions, platforms, and paths to native result records. A native
record is bound to the artifact SHA256 and one exact game/platform pair. Its
checks must execute the server's real behavior; mock-only or model-only tests
are insufficient. Actual rendered appearance is recorded separately.

For a universal JAR use an explicit `targets` list of `minecraft`/`platform`
objects. This describes only the available pairs and avoids implying that a
particular platform existed on every Minecraft release. A rectangular mod
artifact may instead use `minecraft` and `platforms` lists.

For releases that include legacy Forge, the collector defaults to
`.agents/legacy-native-results.json`, the path written by the legacy runner.
Collect and audit the candidate before creating a publication plan.

```sh
python3 tools/collect_release.py
python3 tools/release_audit.py
```

The audit verifies the archive against its exact Git commit and checks the
artifact metadata, evidence hashes, and coverage. The native runners supply
the behavioral evidence examined by the audit.

If a target-specific build change leaves another target's rebuilt JAR byte for
byte identical, the matrix may retain that exact artifact's earlier native
execution. This requires an independently matching runner fingerprint, unchanged
raw-report hash, and identical separate fixture when present. The matrix records
the previous source fingerprint and the identical-rebuild reuse explicitly.
A changed JAR, runner, fixture, or report requires new native execution.

The collector also emits `verification.json`, a portable public report with
exact artifact hashes, native check names and outcomes, server identities,
capability exceptions, and raw-report hashes. It excludes workstation paths,
test player data, worlds, and downloaded game binaries. Run
`python3 tools/publication_plan.py` with a clean source tree to stage the audited
JARs, corresponding source archive, report, and checksums in `dist/<version>/`.
The plan defaults to `.agents/release/<version>/plan.json`. Keep the candidate
and its raw evidence through publication for re-audit.

The publishers link each artifact to its corresponding source and verification
assets. They match existing 1.0.0 batches by JAR hash, Minecraft version, and
platforms. For a new release they use the staged archive and report, verifying
coverage of every artifact's exact native targets.
[Verified download table](../README.md#choose-your-server-build)

Plugin mount evidence must include a real vanilla-client right-click packet,
sustained mounting after repeated interactions, and mounted movement. Calling a
Bukkit interaction event directly does not cover the network handler's choice
of event. Settings evidence must also inspect the actual chat's color/style and
click actions and execute a reported adjustment command. Numeric configuration
assertions alone do not establish a usable settings menu.

Falling-block seat evidence must also execute the official vanilla client
entity's tick method using the received spawn state. Server-side survival and
an invisible renderer alone cannot prove client survival: vanilla removes an
AIR falling block before its client/server side check. The client-lifetime
probe remains distinct from human review of rendered appearance.

Forge 1.7.10, 1.8.9, and 1.12.2 use the approved early follower. Their report
checks the native passenger position relative to the moving horse, both
observers' mount relationships, and original-client lifetime and picking for
each observer.

The legacy `driver-control` scope records simulated driver steering on the
1.7.10 and 1.8.9 servers. On 1.12.2 it checks first-rider steering eligibility
and the server's acceptance of vehicle-move packets from the seated driver.
Jump charge and rendered client prediction require separate evidence.

The Paper 26.3 attachment revision requires both server and received-client
horse-root relationships, first-rider control, a late observer's complete
attachment graph, and absence of periodic position-follow packets for the
attached helpers. A smooth independent follower does not establish this contract.
Configuration checks must separately execute fresh defaults, missing-key
fallback, reset to the owner's values, and preservation of existing saved
settings.

An unavailable cancellable dismount API is disclosed as `not-applicable`, with
a reason, only for Forge 1.7.10 and Fabric Loader-only installations. Ordinary
dismount still requires native evidence. No lifecycle check can use this
exception. Actual rendered appearance remains a separate verification item.

## Geyser release evidence

For 1.0.1, `release/project.json` selects the local Geyser targets from the
platform matrix. Run `tools/matrix_verify.py` with `--release-targets`
and `--accept-eula` in both `--mode plugins` and `--mode modern` to produce the
Java reports. Use the same Tandemount JAR and server build for the Bedrock
packet capture, in a disposable loopback world under `TANDEMOUNT_CACHE`.
[Local Geyser setup](../docs/INSTALL.md#bedrock-edition-through-geyser)

For Bukkit, run `tools/plugin-build.py` with `--fixture --minecraft <exact Geyser target>`
or `--fixture --all` and use the separate `tandemount-geyser-<version>-fixture.jar`.
Send `tmgeyser setup <driver> <rider>` and subsequent commands through
the server console. On Fabric and NeoForge, install the separate modern fixture
JAR, set `-Dtandemount.geysertest=true`, and supply each command in
`tandemount-geyser-scenario.txt` in the disposable server directory. Prepare a
stone floor from `0 69 0` to `13 69 6` in the mod fixture world before setup.

Wait for setup to report `seat=-1` with the Java driver mounted. The Bedrock rider
interacts with the horse over the network. Use `state` to identify the assigned
seat and confirm the rider joined. Capture the seat and rider link, use `move`
to advance the horse, and compare received seat positions against the rear
rider's recorded position. Join a late Bedrock observer after the movement
checkpoint and verify it receives the same seat and link. Run `move` a second
time after the observer receives the link and capture that observer's position
packets. After the rider sends ordinary dismount input, use `state` again to
record the native dismount and keep capturing both Bedrock clients through
seat cleanup.

Write the packet probe's capture JSON to
`.agents/release/<version>/geyser/<platform>-<minecraft>.json` or pass its directory
to `tools/collect_release.py --geyser`. Use schema `1`, kind
`localhost-java-and-bedrock-protocol-probe`, a `run` object, and an `events`
array. Record inputs when launching the run. Capture `minecraft`, `platform`,
`artifact_sha256`, and the complete executed `server` identity matching the
Java report. Set `run.bridge` to the loaded Geyser JAR's `distribution`
(`geyser-spigot`, `geyser-fabric`, or `geyser-neoforge`), `transport`
(`in-process`), `version`, and `sha256`. Include the loaded
ViaVersion JAR's `version` and `sha256` in `run.via_version` when installed.
Hash the files used by the fixture, probe, and Bedrock packet client as
`run.fixture_sha256`, `run.probe_sha256`, and `run.client_sha256`.
Fabric and NeoForge require the same fixture JAR as the Java run.

Normalize observed log lines and packets into the ordered `events` array.
Each record has a `kind` and the fields below. Use role names `java`,
`rider`, and `late` for the three connections. Addresses are IP literals
without ports and positions are arrays of three block coordinates.

| Kind | Observed fields |
| --- | --- |
| `START` | `geyser_version`, `via_version` (null when absent), `java_bind`, `bedrock_bind` |
| `SESSION` | `client`, `transport` (`in-process` for `rider` and `late`, `tcp` for `java`), `peer`, and `java_peer` for the Java TCP session |
| `PROBE` | `phase` (`ready`, `mounted`, `moved`, or `dismounted`) and native `horse`, `driver`, `rider`, and `seat` IDs. Include `rider_name` in the ready probe and `rider_xyz` in the mounted and moved probes. |
| `MOTION_START` | Native `horse`, `driver`, `rider`, and `seat` IDs logged before the first step of each `move` command |
| `CHECKPOINT` | The same native IDs, integer `step` (7, 14, or 21), and `rider_xyz` logged after the owner tick has positioned the rider |
| `MOUNT` | `client: "java"`, native `vehicle` and `passengers` IDs from received packets |
| `SELF`, `HORSE`, `CLICK` | `client: "rider"`, Bedrock `id` for self, received horse, or outgoing target respectively |
| `PLAYER` | `client: "late"`, received player `id` and `name` |
| `STAND`, `MOVE` | Bedrock `client`, received actor `id` and `xyz` |
| `LINK` | Bedrock `client`, vehicle `id`, passenger `rider` ID, and `action` (`mount` or `remove`) |
| `DISMOUNT`, `REMOVE` | Outgoing rider dismount and received actor removal. Record `client` for both and the removed actor `id` for `REMOVE`. |

Wait for the Java driver mount, the ready probe, and the Bedrock horse actor
before clicking. Record all Java mount packets between the click and
`MOTION_START`, plus the mounted probe and Bedrock link. The final Java
graph in this window must connect the horse to the rider through the native
helpers and seat, with the driver in the horse's first passenger slot. Rows
for different vehicles can arrive in any order.

For each `move` command, keep the intermediate checkpoints and the final
`moved` probe after step 28. Match those points in order to position
packets for the actor linked on that connection. The first series uses the
rider's packets and ends before the late session. The second starts after
the late observer receives its link, uses that observer's packets, and ends
before dismount. Each matching packet must fall between the preceding and
following native checkpoints, with `MOTION_START` as the first boundary.
The test allows 1/16 block of position error on each axis. The Interaction
actor is 0.35 blocks above the native rider's feet for Geyser's seat offset.

On each Bedrock connection, keep the same seat link active from mount through
movement until the dismount input. Capture the unlink with both actors present,
then the seat actor's removal in the same session. The rider must stay unlinked
on both connections for the rest of the capture.

The collector retains both the raw Java reports and the Geyser captures by
SHA-256 in the candidate's private `native/raw` directory. The audit derives
Java and Bedrock checks from those files. Both publishers re-audit the candidate
and compare it to the staged `verification.json` with its results and hashes. Keep
captures, worlds, and the private runner in ignored test storage. Physical
Bedrock client rendering requires separate visual evidence.
