# Native and dedicated qualification procedure

Use only disposable development worlds and Java21. `ACCEPTANCE.md` and the evidence directory record actual results; the commands here are a procedure. The native drivers and commands are in the existing `gametest` package and excluded from both deliverable jars. They use normal Minecraft game-mode client calls, real network connections, native screen buttons and original `Screenshot.grab` framebuffers. They do not use OS input. Controlled fixture stages and ingredients are identified in the reports and do not establish survival recipe timing.

The `mill_visual` and `baking_visual` phases require an unpublished singleplayer world named `Appliance...`, launched with `-PalligatorClientRunDirectory=...`, `-PapplianceQuickPlayWorld=...` and `-PgrainBakingNativePhase=...`. Food visual setup reuses the existing appliance fixture; arbitrary owner worlds refuse. Reports remain `ACQUIRED_PENDING_PIXEL_REVIEW` until a separate direct review records the accepted scope. Never infer visual acceptance from a successful process exit.

For two actual clients, first close the source client/server normally. Prepare a new world copy with the existing bounded helper:

```powershell
python tools/appliances/qualification_server.py prepare --source-world 'run/grain-baking-food-native-final/saves/Appliance Baking Food Native Final' --run-dir run/appliance-dedicated-grain-baking-review --source-closed
```

Start `runServer` with `-PedgeFenceServerRunDirectory=run/appliance-dedicated-grain-baking-review -PapplianceDedicatedQualification=true`. The helper limits game/RCON to literal127.0.0.1, retains the original Dev owner identity and whitelists non-op ApplianceGuest. Do not publish server.properties or its RCON password. The scene is inside normal world-wrap bounds; wrapping remains enabled.

After building once, leave all compiled classes/resources frozen until every client/server using that tree exits. Start two separate `runClient` processes, each with `-x compileJava -x processResources`, their own `-PalligatorClientRunDirectory=...`, `-PapplianceClientUsername=Dev` or `ApplianceGuest`, `-PgrainBakingNativePhase=dedicated_multi`, `-PgrainBakingMultiplayerRunDirectory=run/appliance-dedicated-grain-baking-review`, and the fully quoted `'-PapplianceQuickPlayLocalServer=127.0.0.1:25577'`. This phase uses two960x600 windows. Keep pause-on-lost-focus disabled in these isolated options. Both clients must connect concurrently.

Each driver introduces its actual player through the guarded test protocol. Setup waits for both known native identities, verifies the disposable marker and prepares paid appliances. The non-op guest first attempts an unauthorized extraction; the fixture then transfers its test house owner while retaining the same house UUID. Both race participants must pass live authority checks. Actions run at a common future server time and travel through real client game-mode/network paths. Server counts, both client reports, original screenshots and the native mill bone poses are separate evidence. Native axe cancellation/confirmation uses the actual received dialogue and its buttons. Native hand preparation marks the same production physical-press/release path and sends actual C2S uses; the60-tick discard holds the native Use binding.

The two pause captures invoke production unload/load notifications while rendered cells remain loaded. This qualifies the client paused view only. Actual Anvil eviction, both unforced partial-load probes and exact saved paid identities/exposure belong to the separate `britannia_baking_chunks` check. Its explicit setup/final warmup chunk tickets are fixture resources, removed before genuine eviction; processing itself must add no tickets.

The representative `britannia_grain_performance` namespace measures ten mills and ten occupied ovens:100 idle ticks and300 active ticks, whole-level CPU windows and actual outbound BE updates to an embedded observer whose chunk tracking/batch acknowledgements are checked. It does not measure native client FPS or claim machine-only CPU/capacity. Required existing appliance, lifecycle and broad namespaces remain separate gates.

Read actual reports and original pixels before recording a pass. Retain failed attempts and their reasons. On completion, stop the local server normally with the bounded helper's `rcon --run-dir ... --command stop`; clients stop normally after their reports are saved. Do not rebuild under a running client or server.
