# Local dedicated and late-join qualification

`tools/appliances/qualification_server.py` prepares a **fresh disposable copy** of the explicitly selected native Appliance world. It does not launch Minecraft/Gradle or make a network connection during preparation. The source world must have a complete saved fixture and a fully closed client/server. `--source-closed` records that explicit acknowledgement; a readable `session.lock` does not establish closure. The helper additionally takes a nonblocking session-file lock while copying and rejects source changes.

Run these commands from the selected Patch 19 worktree. They are a procedure, not a record of a completed qualification:

```powershell
python tools/appliances/qualification_server.py prepare `
  --source-world "run/appliance-visual-acceptance/saves/Appliance Visual Acceptance" `
  --run-dir "run/appliance-dedicated-acceptance-20261026" --source-closed
```

The run directory must be a new direct child of this worktree's `run` directory with an `appliance-dedicated` prefix. Existing destinations are refused, including incomplete preparations; select a new name for a retry. All paths must stay in this worktree, with no symlinks, junctions or reparse points. Only world files and world-data directories are copied. Client folders, world `serverconfig`, logs, account/configuration files and the old session lock are excluded. Source files are never replaced or renamed.

The exact destination world is **`Appliance Dedicated Acceptance`**. Preparation writes its disposable marker last, a run manifest, a local-test `eula=true`, and loopback-only properties: game port `127.0.0.1:25577`, RCON port `127.0.0.1:25578`, offline identities, peaceful difficulty and zero spawn protection. The development server run already supplies `--nogui`. The random RCON password stays in this disposable run's `server.properties`; the helper never prints it. Do not publish that file or the run directory. Nothing contacts a backend or changes a deployment.

`ops.json` grants Dev level4 using the actual `fixture_owner` UUID from `appliance-fixture.json`. The helper verifies this is the Java offline Dev identity; it never rewrites fixture ownership. The only other whitelisted identity is non-op `ApplianceGuest`, offline UUID `d96ac714-6815-35ac-a0c9-7b6e6fdf47e2`. New players start in Adventure. No client settings or credentials are copied.

After preparation, launch the existing development server separately, with builds/client sessions serialized as required by the workspace:

```powershell
.\gradlew.bat runServer `
  "-PedgeFenceServerRunDirectory=run/appliance-dedicated-acceptance-20261026" `
  -PapplianceDedicatedQualification=true
```

This property enables the fixture only on a dedicated server bound to `127.0.0.1` with the marker and an Appliance world name. Join `127.0.0.1:25577` as Dev using the same compiled build. The fixture still requires its preparing owner. After login, re-register and inspect its saved scene using the actual player command path:

```powershell
python tools/appliances/qualification_server.py rcon `
  --run-dir "run/appliance-dedicated-acceptance-20261026" `
  --command "execute as Dev at @s run appliancefixture status"
```

Then use ordinary owner controls or `execute as Dev at @s run appliancefixture state 0 lit` for explicit state setup. Join a second native client as `ApplianceGuest` **after** ignition; use `-PapplianceClientUsername=ApplianceGuest` with its own isolated client run directory. Retain actual guest captures of current wood/fire and exterior cap smoke, and evidence that its controls cannot change an owner-only appliance. RCON can teleport the guest to recorded fixture camera coordinates, but it does not prove what a client rendered. Do not run owner mutation helpers as the guest or claim an RCON response is late-join visual evidence.

Windows quick-play launch should quote the whole argument: `'-PapplianceQuickPlayLocalServer=127.0.0.1:25577'`. Actual qualification reached the dedicated server with this argument and clean compiled outputs reused via `-x compileJava -x processResources`. Concurrent native clients subsequently hit GLFW failures; keep graphical qualification sequential until that environment problem is resolved. Never rebuild/delete development classes while a client or server is using them.

Recorded result: standalone dedicated startup/owner fixture controls/save/restart passed all four installation UUIDs and exact paused budgets5992/2894/1211/1477. Real client Use/wire and late-join rendering remain unverified after native input/capture failures; see ACCEPTANCE/EVIDENCE. A temporary F7 Use binding in the isolated owner client was only a test input workaround and did not establish a passing interaction. The fresh Guest directory contains graphics options only and was never launched; it is not evidence of a guest connection.

For restart evidence, retain a status/fuel snapshot, stop orderly, restart the same disposable run, join again and compare preserved queue/partial ticks, part identities, effects and exact restoration. Unloaded/invalid fuel pauses; no wall-clock catch-up is expected. Only native client observations qualify rendering and smoke. Keep source metadata, resulting fixture metadata, captures, server logs and build identity with the acceptance report.

```powershell
python tools/appliances/qualification_server.py rcon `
  --run-dir "run/appliance-dedicated-acceptance-20261026" --command "stop"
```

Before connecting, RCON checks this workspace's run manifest, matching world marker, loopback properties, ports, exact level name and qualification MOTD prefix. It connects only to literal `127.0.0.1`, validates response IDs/framing, assembles bounded multipart responses with a protocol completion fence, redacts the password and enforces time/packet/byte limits. `stop` accepts its single acknowledgement because shutdown can immediately close RCON. No command is sent if the disposable checks fail.

Pure helper checks use an in-memory RCON peer and never prepare a world or open a network socket:

```powershell
python -m unittest discover -s tools/appliances/tests -p test_qualification_server.py
```
