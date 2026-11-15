# C06 — recorded trees to kindling

**RUNTIME VERIFIED; PACKAGE PENDING.** Implemented on `patch-19`, version **0.1.9**. The user approved the rules in [C06_DECISIONS.md](C06_DECISIONS.md). Runtime, native and restart verification are complete; the clean local package and evidence seal are next.

## Behavior

A committed iron cannonball can convert one positively recorded, complete supported tree after all projectile-impact listeners have returned without cancellation. Output is the existing **`britannia_mod:appliance_tinder`** Kindling: **wood + floor(leaves / 4)**. Complete delivery must fit the shooter's ordinary inventory/offhand. No vanilla wood, saplings, apples or item drops are generated. C05's already committed ammunition and flint accounting remain unchanged on every refused impact.

The tree is limited to **64 wood + 256 leaves**, a horizontal radius of **8**, and **24 above the root**. Initial material pairs are oak, spruce, birch, jungle, acacia, dark oak and cherry. Root placers, unsupported foliage, actual decorations, touching canopies/construction, block entities, fluids, persistent player leaves, mixed species, disconnected membership and oversized trees refuse conversion. These are conservative initial bounds, not a claim that every vanilla tree variant qualifies. Managed fruit, weighted wood and modded trees are deferred.

Successful registered `minecraft` configured `TreeFeature` placement records actual wood/foliage sets and their first prior states. This covers generation and sapling growth; a pre-growth attempt alone proves nothing. Pre-existing logs/leaves cannot be incorporated as newly generated members. The capture uses a thread-local try/finally scope; immutable attachment snapshots are written only to the participating existing generation chunks. No off-thread player or SavedData mutation is introduced. Soil writes are retained and do not earn wood yield.

Each member chunk persists the same tree identity and bounded full membership; every copy must agree before harvesting. A changed member invalidates its local copy and therefore the complete proof, including Creative edits and piston writes. Ordinary leaf-distance relaxation is the sole allowed state relaxation. A shape restored after replacing a log does not restore provenance. Missing chunks/copies or ambiguous membership never trigger loading, guessing or repair. Per-chunk storage is capped at 128 records; capture is capped at 1,024 candidate writes. Conversion has at most 320 member checks/events/writes and bounded 26-neighbor isolation checks, repeated before commit.

Historical unrecorded wood remains intact. Operators can use `/cannon_tree inspect <x> <y> <z>` at the root, inspect the stated complete counts and yield, then `/cannon_tree mark <confirmation>` within 60 seconds. The one-use token is bound to that player, dimension and exact snapshot. Inspecting does not record provenance. Marking is an explicit administrative attestation that the wood is a tree; shape alone never automatically licenses harvesting. It grants no protection bypass.

## Authority and transaction

Launch and impact both require a real, living, online non-Creative/non-Spectator shooter in the same level. Schema 2 saves launch eligibility. C05 schema 1 flights continue flying with harvesting disabled. Creative shots, later Creative impacts, offline shooters, fake players and unknown wood preserve trees and yield nothing.

Every member reuses `ManagedBreakAuthorization`/`HouseBuildRights`, `ServerLevel.mayInteract` (including the dedicated server's spawn policy), world/build bounds and cannon/appliance/mill claims. The complete normal `BreakEvent` listener chain can veto each position. A scoped exact-event query adapter makes the existing owned resource handlers stand aside and bypasses only hand/tool/borrowed-build-right rules inappropriate to a distant cannon impact. House decisions and external vetoes stay authoritative. Ordinary axe/mining/karma/resource behavior receives no general exemption, and the player's hands are never swapped or impersonated.

The existing `BakingInventoryPlan` calculates all destinations first. All protection callbacks finish before any block changes. Inventory, selected slot, shooter, current rights, provenance, isolation and exact live states are rechecked afterward. A per-level active transaction guard rejects nested impacts. World changes use normal level writes with neighbor-driven secondary removal and drops suppressed. Payout happens only after complete removal and another inventory validation; a failed mutation restores this transaction's empty cells and leaves proof invalidated. Foreign callback edits are never overwritten. A complete payout already written before a menu notification failure cannot restore its source. Successful records are consumed once.

This is normal server-operation conservation and normal save/restart support. Minecraft does not provide an atomic hard-crash commit across player inventories and chunk files; abrupt process/power loss during independently persisted writes is not claimed safe. No work remains queued across ticks. A failed world write requires renewed administrative attestation after inspection if the original tree is restored.

## Verification and delivery

The complete unit suite passed **4,748 cases**, with **23 existing skips**, **4,771 total** across **602 classes**, zero failures. The existing assumption guards are unchanged. The complete final server run passed **71 required cases**: **24 C06** plus all **47 C02–C05** regressions. The earlier 70-case run also passed; the final run adds successful cross-chunk `WorldGenRegion` generation on a worker thread and persisted attachment transfer during proto-chunk promotion.

C06 server cases cover actual paid impacts and no original drops; generation and sapling growth; historical marking, operator gate, stale/one-use confirmation; exact rounded and maximum yields; full pack; Creative launches/mode changes; offline shooters; house authority; late projectile/break vetoes; callback inventory/world edits and exceptions; nested impacts while holding an axe; replacement invalidation; touching unknown wood; missing chunk copies and loaded-only historical inspection; saved flight/record compatibility; managed fruit/weighted wood/decorations; and actual output feeding both existing fireplace and oven, burning for 2,400 ticks and leaving exactly one charcoal per unit. The maximum 320-member transaction took **16.7 ms** in the first server fixture and **27.9 ms** in the final one; these are local observations, not a worst-case performance guarantee.

The final two-client native run **passed all 20 stages / 4 committed shots** in `appliance-dedicated-cannon-c06-v2`. Dev and ApplianceGuest were actual connected non-operators. Each saw the same four projectile UUIDs; Dev recorded 5/4/4/3 samples and the observer 2/2/2/2. Generated oak had **5 wood + 56 leaves**, producing exactly **19 Kindling**. Unknown wood, foreign-house protection and full-pack impacts preserved every tree member and delivered zero kindling. Each shot spent exactly one charge and one flint durability, returning the exact 3-charge keg once. Both players retained 20 health. The last stage also rejected the unauthorized guest ignition race. No vanilla ItemEntity drops appeared.

All **24 original 1280 × 800 frames** were opened and inspected; [C06_PIXEL_REVIEW.md](C06_PIXEL_REVIEW.md) separates acquisition from actual review and records the early-camera capture limits. The four complete before/after pairs and inventory frames show the new behavior. Client acquisition reports retain their original `ACQUIRED_PENDING_PIXEL_REVIEW` status.

A **normal fresh dedicated JVM restart passed**: all **61** standing full-pack-tree members and matching chunk records survived, the cannon remained empty at **0° traverse / 4° elevation**, epoch **20**, its exact paid deed remained unchanged, and all body/support identities matched. The fixture server closed itself normally. This does not claim persistence of the unavailable external house service.

Clean package and final evidence seal are pending. The first native attempt passed generated/unknown/protected impacts, then timed out in its full-pack setup because filling slots 1–35 overwrote the copied player's selected slot 5 with stone. The corrected QA setup preserves the actual selected ignition slot. Both clients disposed themselves, the server closed normally, and a fresh `appliance-dedicated-cannon-c06-v2` clone is used for the repeat. No gameplay change was made for that correction; the original failed reports, frames and logs remain preserved.

The accepted C05 baseline is `b4199057d15403c571756f15add03b8b30f12749`, artifact source `9dd98c2455d425f6dce08bebcaf5b526eaadfab7`. The original bundled package is archived under `build/cannon-c06/c05-package`, SHA-256 `4487076a304e6f8e936f528ff19c6500c57a1caad54afd6abc26279bc0d4eab9`. The 1,080-file source archive SHA-256 is `9dcccb91463fe875ce4461b3d3e60ef5005df1d678039b243b153e4994bfa8db`. Historical preflight and failed-attempt logs are retained.

The active cannon resource check uses `--scope blockstates/cannon.json models/block/cannon_anchor.json models/item/cannon_ball.json`: zero errors/warnings. A preliminary broader `--scope cannon` also reports four unchanged legacy BOM model errors and is retained separately; those historical light/heavy item models were not edited. All seven accepted C01 art output hashes remain unchanged.

Native QA uses development classes/resources checked against the eventual local JAR; it is not a retail-JAR client launch or C08 release qualification. No browser is involved. No push/deployment occurs. C07/C08 do not begin automatically. For rollback, first let active flights resolve and close the server; preserve backups and the additive tree attachments rather than removing live registrations or assuming a C05 binary understands C06 flight schema 2.

## Reproduction

Use Java 21 process-locally. Commands run in the actual `tmp/medallion-patch19-port` Patch 19 worktree.

```powershell
.\gradlew.bat test --no-daemon --no-configuration-cache --console=plain
.\gradlew.bat runGameTestServer '-PgameTestNamespaces=britannia_cannon_c06,britannia_cannon_c05,britannia_cannon_c04,britannia_cannon_c03,britannia_cannon_c02' -PgameTestRunDirectory=run/cannon-c06-gametest-final -x processResources --no-daemon --no-configuration-cache --console=plain
python tools/validate_resources.py --scope blockstates/cannon.json models/block/cannon_anchor.json models/item/cannon_ball.json
python tools/cannon/prepare_c06_fixture.py --run-name appliance-dedicated-cannon-c06-v2
.\gradlew.bat runServer -PcannonTreePreview=true -PapplianceDedicatedQualification=true -PedgeFenceServerRunDirectory=run/appliance-dedicated-cannon-c06-v2 -x compileJava -x processResources --no-daemon --no-configuration-cache --console=plain
.\gradlew.bat runClient -PcannonTreePreview=true -PcannonTreeRunDirectory=run/appliance-dedicated-cannon-c06-v2 -PalligatorClientRunDirectory=run/appliance-dedicated-cannon-c06-v2-dev -PapplianceClientUsername=Dev '-PapplianceQuickPlayLocalServer=127.0.0.1:25577' -x compileJava -x processResources --no-daemon --no-configuration-cache --console=plain
.\gradlew.bat jar jarJar verifyDeployableJar -x compileJava --no-daemon --no-configuration-cache --console=plain
python tools/cannon/collect_c06_evidence.py --run-name appliance-dedicated-cannon-c06-v2
```

Skip compilation/resource tasks only after their outputs are prepared. Never rebuild outputs under live clients/server. Launch the second client in a separate `...-guest` directory as `ApplianceGuest` after the first has read its shared launch arguments. Native fixture preparation refuses an existing run; preserve attempts and choose a fresh name. Stop the successful marked loopback server with the existing qualification helper, then repeat its dedicated command to verify persisted standing tree/cannon state. Both distributables exclude native QA classes and fixture namespaces.
