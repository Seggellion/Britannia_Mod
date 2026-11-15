# C05 — Firing and ballistic projectiles

Status: **PASS for C05 review**, 2026-11-14 (America/Vancouver). Firing, ballistics, collision, two-client gameplay, normal restart and local package verification are complete. C06 has not begun.

Target: NeoForge `patch-19`, `C:\projects\britannia\mod\Britannia_Mod\tmp\medallion-patch19-port`. Mod **0.1.9**, Minecraft 1.21.1, NeoForge 21.1.72, GeckoLib 4.6.6, Java 21. The outer checkout remains Patch 18. No Fabric, main, Rails or production change is included.

## Baseline and authorization

The C05 authorization permits firing, projectile physics/collisions/rendering, local review and local commits, with no push/deployment or automatic C06 work. [C05_PREFLIGHT.md](C05_PREFLIGHT.md) records the inspected instructions, full original playbook, ownership/status checks and implementation contract.

C04 initially existed as accepted uncommitted work at `624a49d61769c04a61c037ce319a5abc14205dfc`. All 143 sealed source/resource hashes and its review JAR matched before C05 edits. Commit **`316ffef5db2f99ea2c7baac87672bf9d1f343abd`**, `Implement accepted cannon milestones C01 through C04 on Patch 19`, makes that accepted implementation reachable from the actual Patch 19 branch. The original dirty-build receipts remain historical. C04 packages/receipt and source/evidence archive remain under `build/cannon-c05`; the source archive SHA-256 is `97da6ca7e4c63c6454f38dbeb420ea1b4c81523ed1c82a4320c1f0a84de42f88`.

The original C00 draft was delivered in chat, not a standalone file. It was recovered and read in full, then preserved as [PROJECT_PLAYBOOK.md](PROJECT_PLAYBOOK.md). Three existing C01 source README/reference Markdown files omitted from the earlier source seal were retained unchanged for local baseline completion. No unrelated dirty changes were overwritten.

Implementation and artifact source HEAD: **`9dd98c2455d425f6dce08bebcaf5b526eaadfab7`**, `Implement C05 cannon firing and ballistic projectiles`. The review package was built from that clean `patch-19` commit. The final report/evidence commit adds no runtime changes; its exact delivery HEAD and artifact identity are emitted after commit in [delivery.json](../../build/cannon-c05/delivery.json).

## Player behavior and transaction

Load powder, one existing cotton and one iron cannonball, then aim through the existing controls. Flint and steel fires one ball from the current visible muzzle. Traverse remains **-8..+8 degrees**, elevation **0..30 degrees**, in one-degree steps. Existing ownership, loaded-member/support checks and obstruction protection remain in force.

`CannonFiring` revalidates authority, complete exact load, revision, tool, initial swept path and a complete inventory return plan. A successful shot admits exactly one projectile, consumes the reserved cotton and ball and one powder charge, empties the cannon and advances its revision. The exact remaining keg, or its original empty container on the final charge, returns only when that powder was paid. Creative powder cannot mint a refundable keg. The existing `BakingInventoryPlan` refuses firing when the paid return cannot fit; it never creates public overflow drops.

The existing installation delivery lock blocks reentrant loading, aiming, unloading, recovery and firing during admission. After the entity-join callback, the transaction rechecks inventory, authority, load/revision and the path. Cancelled admission, callback edits, invalid authority, blocked/unavailable paths and duplicate ignition preserve the uncommitted load and tool. Ordinary `hurtAndBreak(1, player, MAINHAND)` applies once after success, retaining established Creative and enchantment behavior. No cooldown, wear or misfire system was added.

The loaded menu/message now explains flint-and-steel ignition. Existing client interaction prediction remains consumed, so failed firing cannot create local vanilla fire or charge tool durability. Muzzle smoke/flame, one smoke particle per two active flight ticks, impact particles and a vanilla firing sound provide bounded feedback. The sound uses `GENERIC_EXPLODE`; no explosion API or explosive world behavior is introduced.

## Projectile architecture and tuning

`CannonballProjectile` extends the installed 1.21.1 `Projectile` base. It reuses entity registration, owner attribution, vanilla tracking/velocity packets, synced entity data, arrow-style client prediction/position correction and render interpolation. It deliberately avoids arrow pickup, piercing, enchantment, embedding and damage behavior. Client rendering is registered only through the existing client-only cannon subscriber; dedicated runtime code has no renderer dependency.

The renderer reuses the approved C02 3D iron sphere and C01 atlas, at the original **0.2-block diameter**. Entity position is the bottom of its physical bounding box; the rendered and swept center is position plus **0.1 block** vertically. `CannonModelSpace.muzzle/forward` computes launch position/direction from the unchanged rig, facing, traverse and elevation. No model, texture, rig or source blueprint was regenerated.

| Parameter | Review default | Bounded setting |
| --- | --- | --- |
| Initial speed | 3 blocks/tick (60 blocks/second) | 0.25..3.5 |
| Gravity after movement | 0.05 blocks/tick² | 0.005..0.15 |
| Air drag after movement | 0.99 multiplier/tick | 0.9..1 |
| Lifetime | 200 active ticks (10 seconds) | 20..600 |
| Accumulated range | 256 blocks | 16..512 |
| Physical radius | 0.1 block | Fixed to approved model |
| Initial/terminal speed cap | 3.5 blocks/tick | Fixed network/performance ceiling |

Settings use the existing SERVER `ModConfigSpec` convention in `<world>/serverconfig/britannia-cannon.toml`. They are documented review values: speed allows visible heavy-ball flight over useful distance; gravity/drag follow installed arrow reference values. Each shot snapshots its parameters and syncs gravity/drag. There is no random spread. The fixed velocity cap stays below vanilla motion-packet component limits. Active flight age, range progress, owner, installation and parameter snapshot persist with the entity. Invalid saved flight state resolves safely rather than inventing items.

`CannonFlightTrace` checks a radius-expanded enclosure over the whole tick segment, including neighboring cells for overhanging shapes, and chooses the nearest block/fluid/entity hit. It considers collision shapes, outline fallback for non-solid geometry/vegetation, log/leaf tags and fluid surfaces. Every required chunk and world boundary is checked before terrain reads. Work is bounded to 512 scanned cells and 128 entity candidates per segment; no production chunk ticket is introduced.

The actual accepted muzzle socket is slightly within its decorative lip. Only matching installation UUID/root-stamped own members are exempted for the first **0.5 block** of forward bore exit. The first sweep is split at that boundary; subsequent movement receives no own-cannon exemption. External blocks, entities and fluids remain collidable during bore exit. Fixed validated launch direction and unchanged aim limits prevent a carriage/backward launch.

## Impact policy and limits

Solid terrain, structures, logs, leaves, vegetation, living/pickable entities, water and other fluids stop and remove the ball. Water resolves at its surface. The standard NeoForge projectile-impact event is emitted for block/entity hits; cancellation suppresses impact feedback while still stopping safely. Vanilla block projectile callbacks are not called, preventing incidental block mutation such as ignition or activation.

**Entity damage, PvP, friendly fire and combat balance remain unresolved. C05 detects entity impact and applies zero damage and zero knockback.** No explosion, general block breaking, terrain destruction, tree transformation, kindling conversion, recoverable ammunition or public ammunition drops are implemented. C06 owns tree classification/conversion after its own decisions and approval.

At unavailable terrain, world/build boundaries, invalid motion, configured age or range limits, flight resolves without forcing terrain. Lifetime counts active entity ticks; ordinary unloaded-entity persistence can pause it. Collision uses a conservative axis-aligned enclosure of the ball radius, rather than exact sphere/triangle intersection. Normal save/restart is covered; no power-loss atomicity across Minecraft's separate player, chunk and SavedData files is claimed.

## Verification

The focused C04 regression suite plus four ballistic unit cases passed **453 tests, 62 classes, zero skipped**. The final complete NeoForge unit run executed **4,745 cases in 601 classes: 4,722 passed, 23 skipped, zero failures/errors**. The skips are unchanged assumption guards for owner-excluded banner/farming documentation/assets and opt-in live Rails tests; no cannon case was excluded. Rails mutation is outside this milestone.

The dedicated server passed **47 required cases**: fourteen C05 cases plus all thirteen C04, twelve C03 and eight C02 cases. Coverage includes successful native server ignition, empty/partial/unauthorized rejection, exact paid/free/final-container accounting, repeated/reentrant ignition, cancelled admission, callback inventory edits, full pack, serialized post-shot/flight state, muzzle origin, own-bore exit, high-speed thin panes with nearest-obstacle ordering, tree/vegetation detection, actual water impact lifecycle, living impact without damage, real unloaded chunks, world/build borders and exact lifetime/range caps. Two separately paid/committed shots with different entity identities follow exactly the same trajectory under identical settings. Existing placement, owner transfer, recovery, real chunk eviction, inventory, recipe and resource regressions remain included.

The C04 firing-unavailable case was retained as an explicit **blocked-path preservation** test now that successful firing is authorized. It still verifies exact reserved inputs and zero tool damage when a shot cannot commit. The complete suite exposed one stale C02 inventory-roster assertion: 948 expected versus 950 actual. Updating it to exactly 950 and explicitly checking `saltpeter` and `powder_keg` preserves and strengthens the inventory/removal gate; no removed-content assertion was relaxed.

The selected native run is `appliance-dedicated-cannon-c05-v3`. Two actual connected clients completed twenty stages and four shots, using real item-use packets and native menu buttons. The normal Adventure owner fires twice per load as a duplicate-intent probe. On the final shot the non-owner also ignites concurrently, then switches to the explicitly guarded observer camera. Each load produces exactly one committed projectile; both clients record its same UUID and eventual removal. The owner receives exactly the three-charge paid keg remainder and one durability cost; the racing non-owner loses no durability.

| Native shot | Traverse / elevation | Active flight ticks before contact | Travelled path | Impact |
| --- | --- | --- | --- | --- |
| Minimum | 0 / 0 degrees | 23 | 63.4781 blocks | Stone |
| Maximum | 0 / 30 degrees | 16 | 42.1310 blocks | Tree leaves |
| Right | -8 / 15 degrees | 25 | 65.1003 blocks | Stone |
| Left, concurrent ignition | +8 / 15 degrees | 25 | 65.1003 blocks | Stone |

These distances describe the constructed targets, not maximum-range tuning. Every target block is checked unchanged. The constructed tree is a log/leaf collision fixture; no C06 natural-tree classification is claimed. All **twenty original 1280 × 800 frames** were reviewed in [C05_PIXEL_REVIEW.md](C05_PIXEL_REVIEW.md). Nineteen provide the intended visual subject; the redundant racing close frame captures the camera transition, while its later wide frame and recorded observations verify that shot. Stone-contact close-ups retain naturally heavy shading. Source images are unretouched and all framing/lighting limits are recorded explicitly.

Independent source-math checks bind each measured velocity to the approved barrel axis and each spawn/drawn muzzle to the accepted model. Maximum drawn-muzzle error is **0.000004301 block**; recorded server steps match the independent recurrence with **zero measured positional error**. Both native clients track the same projectile per shot. The fresh dedicated JVM then restores the same installation UUID, exact paid deed, all members/supports and final +8/15 pose, with **EMPTY** load and revision 87. Normal save/restart does not recreate consumed inputs. This does not qualify external house-service persistence.

Native verification uses development classes/resources checked against the local JAR, not a retail-JAR client launch or C08 release qualification. The original closed source appliance fixture remains unchanged. The scoped cannon blockstate/block-anchor/ball-model resource check passed with zero errors and zero warnings; 14,219 out-of-scope findings were suppressed, not resolved.

## Local review package

[britannia_mod-0.1.9-all.jar](../../build/libs/britannia_mod-0.1.9-all.jar), **38,627,479 bytes**, SHA-256 **`4487076a304e6f8e936f528ff19c6500c57a1caad54afd6abc26279bc0d4eab9`**.

`jar`, `jarJar` and `verifyDeployableJar` passed without a dirty-build override. Embedded identity is version **0.1.9**, branch **patch-19**, source **9dd98c2455d425f6dce08bebcaf5b526eaadfab7**, `dirty=false`. Existing GeckoLib 4.6.6 and NanoHTTPD 2.2.0 dependencies are bundled; no dependency was added. Both bundled and thin packages exclude QA classes, art-preview anchors and C01–C05 fixture namespaces. Runtime cannon class bytes and final resources match the verified build outputs. C01 art, C02 economy/item assets, and C04 aim limits, collision, geometry, authority and protection code are unchanged.

[verification.json](evidence-c05/verification.json) seals all changed source/resource hashes, full and focused JUnit XML, server/native/restart/package log receipts, original framebuffer hashes, archived C04 identity and package checks. [attempts.json](evidence-c05/attempts.json) preserves failed-attempt receipts. This is a local development/review artifact; C08 release qualification remains separate. No push or deployment occurred.

## Files and reproducibility

Runtime additions: `cannon/CannonBallistics`, `CannonFiring`, `CannonFlightTrace`, `CannonballProjectile`, `client/CannonballRenderer`. Narrow integrations: `BritanniaMod`, `CannonRegistry`, `CannonActions`, `CannonLoad`, `CannonClient`, `CannonScreen`, seven language values and the existing Gradle run/QA exclusions. No dependency or version change.

Verification additions: `CannonBallisticsTest`, `CannonFiringGameTests`, `CannonFiringMultiplayerFixture/Driver`, scoped resource/fixture/evidence tools, and this report/preflight/recovered playbook. Existing C04 blocked-ignition regression and exact item-roster integration expectation were updated as described above. The final evidence seal lists every changed source/resource path and hash.

```powershell
python tools/cannon/build_c05_resources.py --check
python tools/cannon/build_c04_geometry.py --check
python tools/validate_resources.py --scope blockstates/cannon.json models/block/cannon_anchor.json models/item/cannon_ball.json
.\gradlew.bat test runGameTestServer '-PgameTestNamespaces=britannia_cannon_c05,britannia_cannon_c04,britannia_cannon_c03,britannia_cannon_c02' -PgameTestRunDirectory=run/cannon-c05-gametest-final --no-daemon --no-configuration-cache --console=plain
.\gradlew.bat runGameTestServer '-PgameTestNamespaces=britannia_cannon_c05,britannia_cannon_c04,britannia_cannon_c03,britannia_cannon_c02' -PgameTestRunDirectory=run/cannon-c05-gametest-complete -x processResources --no-daemon --no-configuration-cache --console=plain
python tools/cannon/prepare_c05_fixture.py --run-name appliance-dedicated-cannon-c05-v3
.\gradlew.bat runServer -PcannonFiringPreview=true -PapplianceDedicatedQualification=true -PedgeFenceServerRunDirectory=run/appliance-dedicated-cannon-c05-v3 -x compileJava -x processResources --no-daemon --no-configuration-cache --console=plain
.\gradlew.bat runClient -PcannonFiringPreview=true -PcannonFiringRunDirectory=run/appliance-dedicated-cannon-c05-v3 -PalligatorClientRunDirectory=run/appliance-dedicated-cannon-c05-v3-dev -PapplianceClientUsername=Dev '-PapplianceQuickPlayLocalServer=127.0.0.1:25577' -x compileJava -x processResources --no-daemon --no-configuration-cache --console=plain
.\gradlew.bat jar jarJar verifyDeployableJar -x compileJava --no-daemon --no-configuration-cache --console=plain
python tools/cannon/collect_c05_evidence.py --run-name appliance-dedicated-cannon-c05-v3
```

Commands use installed Java 21 process-locally. Start the second client with a separate `...-guest` directory and username `ApplianceGuest`, after the first has read its launch arguments. Stop the successful run using the existing marked loopback RCON helper, then run the same dedicated command again; the restart marker selects the empty-load/deed/pose verification and closes the JVM automatically. Never rebuild class/resource outputs under live clients/server. Native fixture preparation is exclusive and refuses an existing run; use fresh names for new attempts. Package after clients/server close and before collecting final evidence. The server and both native drivers require marked local disposable scope and are excluded from both distributable packages. No browser testing is involved.

## Attempts, rollback and next gate

The first vegetation test used a block-edge ray that missed the offset grass outline. Moving the ray through the target center retained exact kind/type/state assertions and produced 45 passes. The next run added lifetime/range, the standard impact hook and the full unit gate. The first full unit attempt preserved the stale 948-versus-950 roster failure; the corrected complete gate passed 46 server cases. The final 47-case run adds separately committed identical shots, nearest-obstacle ordering and the actual water lifecycle. Later edits affect excluded QA camera/handoff code only; production firing/physics and full unit inputs remain unchanged.

A native client command initially omitted PowerShell quoting around the IPv4/port property and was rejected by the existing loopback guard before launch. The first acquisition passed four shots with sixteen frames. A second attempt to add contact images exposed a Windows rename/read sharing race in the QA scene file. The final QA publisher falls back to a guarded non-atomic handoff when a reader prevents renaming; readers reject partial JSON and retry. An authoritative impact camera gives exact target framing. The selected third acquisition passes all twenty stages. Failed reports/logs/worlds, the superseded successful first acquisition and the unmodified original captures remain preserved. A successful Gradle process exit alone is not native acceptance.

Rollback must preserve accepted C01–C04 registrations, paid journal contents and source/evidence. The archived baseline and local baseline commit identify those files. Do not blanket-reset accepted work or remove saved IDs without a deliberate migration/recovery plan. No production world was used. No push or deployment occurred. Version remains **0.1.9**.

Recommended C06 kickoff, after C05 review: first settle natural-tree classification, vanilla/modded/managed-tree coverage, direct-hit bounds, log/leaf kindling yields and protected-house/player-wood exclusions. Then implement only a bounded, loaded-only, permission-checked tree-to-existing-kindling plan, preserving ambiguous buildings, callbacks and exact drops. Keep entity/PvP damage separately gated. Do not begin C07/C08 automatically.
