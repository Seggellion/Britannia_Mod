# C07 — cannonball piles

**PASS** — C07 implemented and verified on **patch-19**, version **0.1.9**, following the approved [C07 decisions](C07_DECISIONS.md). A clean local review package is ready. C08 requires a separate instruction.

## Player behavior

Main-hand right-click with the existing iron cannonball places one on clear ground above a full supporting face. Further presses add one at a time, **1 → 2 → 3 → 4**; a fifth is refused without consumption. Three balls form a triangular base; the fourth sits centered above. The item remains stack limit **one**, using the existing recipe, catalogue entry, material components, mesh and iron atlas. Non-iron legacy balls, overstacked inputs and overridden stack limits are refused unchanged.

Shift-right-click with **both hands empty** retrieves the entire actual paid count into ordinary inventory/offhand destinations. Four paid balls require four destinations and return as four individual ordinary ammunition items. If all do not fit, the pile stays intact. There is no automatic cannon loading. Creative additions consume nothing and earn no refundable credit; mixed paid/free piles return only their paid entries.

Access follows existing **Grabby Hands**, including its administrative policy: open ground or owned houses, subject to world/claim protection. Authorized users can add or retrieve public piles. Inside a house, the current owner controls the pile, including after a sale. This does not inherit the cannon deed's owned-house/plot-only placement restriction.

Authorized break, confirmed axe removal, support loss or unexpected removal transfers paid balls to the existing persistent recovery queue. Drops target the current house owner at removal, otherwise the original placer. Cancelled admission stays owed and retries in loaded chunks. Successful ItemEntities use normal despawn rules. Direct explosion destruction and piston movement are blocked. If an explosion removes the supporting block, support-loss recovery applies.

## Implementation and conservation

One COUNT/FACING block and block entity hold at most four defensively copied individual stacks and independent paid bits. No new inventory item or recipe is registered. Sixteen ordinary baked model variants use the existing ball solids. Their Boolean union removes internal overlapping faces. Picking/collision uses the same centers and each ball's enclosing box; geometry remains inside one cell. [The asset manifest](../../content/cannon/piles/manifest.json) records original mesh identity, centers and output hashes.

Existing Grabby geographic policy, HouseBuildRights, world border/build limits, ServerLevel.mayInteract and cannon/appliance/mill claims stay authoritative. The complete external EntityPlaceEvent/BreakEvent chains may veto changes. Narrow exact-event adapters bypass only incompatible ordinary harvest/tool side effects for the pile's own authorized transaction. A real online player, loaded target, actual reach/ray, clear supported space and current rights are required. Forged distant interactions do not force chunk loading.

The existing press/release latch, main-hand gate and GrabbyMutationGuard reject held, dual-hand and reentrant requests. Placement snapshots inventory and live source, stages the world, then rechecks input, position/look, Creative status, source revision, support, clearance and authority after callbacks. Staged saves/removal expose only previously paid contents. A foreign callback replacement is never overwritten. The shared BakingInventoryPlan commits all destinations and marks payment complete before fallible menu notification; a later notification exception cannot restore a paid source.

A bounded positive live-source map persists in the same chunk as each pile. Pickup/removal retires its identity. Restoring a consumed block-entity snapshot does not restore payout authority; missing provenance fails closed. Visible COUNT never manufactures missing balls. Invalid saved originals are retained as opaque recovery evidence rather than interpreted as default ammunition. This map stores live positions, not an ever-growing history of consumed identities.

The shared GrabbyDestructionSessions service supplies one-use tokens, expiry, tool/lifecycle checks and replay rejection. A pile target adds dimension, instance identity and revision. Existing wire ordinals and the generic confirmation screen remain compatible. Recovery narrowly extends BakingRecovery's accepted payloads to three/four single canonical iron balls, retaining its previous sack/general-input rules.

This covers normal server operation and normal save/restart. Player inventories, chunk files and SavedData are separate Minecraft persistence stores; abrupt process/power loss during independent writes is outside this conservation guarantee. Opaque corrupt evidence requires administrative inspection. External house-service persistence is outside the isolated fixture.

## Verification

The full unit suite passed **4,768**, with **23 existing skips**, **4,791 total** across **604 classes**, zero failures/errors. The final server run passed **96 required cases**: **25 C07** and all **71 C02–C06** regressions. The scoped active cannon resource check reports **zero errors and warnings**; 14,219 unrelated findings are suppressed. All seven accepted C01 art outputs remain unchanged.

C07 server cases cover all counts/facings, fifth refusal, exact individual components, full inventory, partial pickup, ordinary ammo reuse, Creative/mixed credits, main/off-hand/held-press replay, current house authority, external placement/break vetoes, callback inventory edits, reentrant requests, staged serialization/removal, authority changes during callbacks, world/build/loaded bounds, support loss, cancelled drop retry, saved block/chunk identity, restored consumed snapshots, corrupt COUNT/schema, stale/replayed axe confirmation, ordinary break without harvest loot and notification exceptions after inventory commit.

The final two-client native run passed **all 20 stages** in `appliance-dedicated-cannon-c07-v2`. Dev and ApplianceGuest were actually connected non-operators, without external service credentials. Native packets checked every count, fifth refusal, two exact four-item whole pickups, public access, foreign-house refusal, full-pack refusal, the existing affirmative axe confirmation, cancelled recovery admission and all four placed facings. Same-press duplicate main-hand/offhand uses did not duplicate payment or items. [C07_PIXEL_REVIEW.md](C07_PIXEL_REVIEW.md) records direct inspection of all **41 original 1280 × 800 frames**. Acquisition reports preserve their original pending-review status; the separate review is PASS.

A **normal fresh dedicated JVM restart passed**. The standing east-facing two-ball pile retained exact components, identity and its chunk's live-source proof. The earlier removed four-ball pile remained owed through cancelled spawn admission, then delivered exactly four owner-targeted ItemEntities with unchanged individual components. A second delivery call produced none. The queue fell from four owed to zero, while the new standing pile remained distinct. Both clients and both dedicated JVM runs closed normally.

Earlier attempts remain in `build/cannon-c07`: five initial asset tests used a relative path instead of the test harness project root; one initial server assertion inspected a detached input object rather than the live hand; and an initial mesh check reported touching internal faces before Boolean union. These attempts are not claimed as passing. The first native attempt passed counts/fifth refusal then timed out at pickup because the driver toggled Shift only at use, without allowing crouch pose/aim to settle. The corrected driver holds the established production key mapping before use, matching other native fixtures. No gameplay change was made for that correction; its failed reports and ten early captures remain separate. The subsequent 96-case server run passed before an additional legacy stack-size guard was added; the final full-suite/96-case run includes that guard.

`jar`, `jarJar` and `verifyDeployableJar` passed from clean implementation commit **`7356f3a56d9eab93e5f37c6e0d88c219ad5dce06`**, branch **patch-19**, embedded version **0.1.9**, `dirty=false`, without a dirty-build override. The bundled [britannia_mod-0.1.9-all.jar](../../build/libs/britannia_mod-0.1.9-all.jar) is **38,733,943 bytes**, SHA-256 **`fd3ab0e0fcf09114e33841f03fedf80c10011d0d416f67b72e8bdbfe4a06cf82`**. The thin package is **38,162,305 bytes**, SHA-256 **`e4f8ec5075331bd284011521fefb5fa0f40eb92500ccd036e86b4dba0d6f7d35`**. Existing GeckoLib 4.6.6 and NanoHTTPD 2.2.0 remain bundled; no game dependency was added.

[verification.json](evidence-c07/verification.json) is **PASS**. It records actual source hashes, unchanged C06 sources, all 604 JUnit XML files, unchanged skip identities, server/native/restart receipts, all original frame hashes, preserved baseline identity and package metadata. Both JARs' changed runtime class bytes, all cannon class bytes and active pile resources match verified development outputs; both exclude QA classes and fixture namespaces. [attempts.json](evidence-c07/attempts.json) preserves failures separately. [evidence-manifest.json](evidence-c07/evidence-manifest.json) seals copied evidence with SHA-256; byte-preserving attributes and an index-byte check prevent newline normalization from invalidating those hashes. Final report/evidence form a documentation-only closeout. The artifact retains the implementation identity above; `build/cannon-c07/delivery.json` records both heads without a self-hash cycle.

All accepted C06 evidence/source archives and both original packages remain preserved. [C07_PREFLIGHT.md](C07_PREFLIGHT.md) records their verified identities, including the 1,744-file C06 source archive. The outer Patch 18 checkout stays at `92d2da37b059f6170cc6329333ffaaa4c7977f58`, with its original 13 untracked entries and no tracked changes. All C07 native processes closed normally. No push or deployment occurred. Work stops at C07 for review.

## Reproduction

Use Java 21 process-locally in the actual `tmp/medallion-patch19-port` worktree. Keep declared/effective mod version 0.1.9. Prepare classes/resources before native runs and do not rebuild them under live processes.

```powershell
python tools/cannon/build_c07_resources.py --check
python tools/validate_resources.py --scope blockstates/cannon.json models/block/cannon_anchor.json models/item/cannon_ball.json cannonball_pile
.\gradlew.bat test runGameTestServer '-PgameTestNamespaces=britannia_cannon_c07,britannia_cannon_c06,britannia_cannon_c05,britannia_cannon_c04,britannia_cannon_c03,britannia_cannon_c02' -PgameTestRunDirectory=run/cannon-c07-gametest-release --no-daemon --no-configuration-cache --console=plain
python tools/cannon/prepare_c07_fixture.py --run-name appliance-dedicated-cannon-c07-v2
.\gradlew.bat runServer -PcannonPilePreview=true -PapplianceDedicatedQualification=true -PedgeFenceServerRunDirectory=run/appliance-dedicated-cannon-c07-v2 -x compileJava -x processResources --no-daemon --no-configuration-cache --console=plain
.\gradlew.bat runClient -PcannonPilePreview=true -PcannonPileRunDirectory=run/appliance-dedicated-cannon-c07-v2 -PalligatorClientRunDirectory=run/appliance-dedicated-cannon-c07-v2-dev -PapplianceClientUsername=Dev '-PapplianceQuickPlayLocalServer=127.0.0.1:25577' -x compileJava -x processResources --no-daemon --no-configuration-cache --console=plain
.\gradlew.bat jar jarJar verifyDeployableJar -x compileJava --no-daemon --no-configuration-cache --console=plain
python tools/cannon/collect_c07_evidence.py
```

Launch the second client in a separate `...-guest` directory as ApplianceGuest after Dev has consumed the shared launch arguments. The helper refuses existing fixture directories; retain earlier attempts and use a fresh name for a repeat. After native success, stop the marked server through the existing qualification helper and repeat its dedicated command for a fresh-JVM restart probe. Both packages exclude QA classes/fixture namespaces. Native QA uses development outputs checked against the eventual JAR; retail-JAR release qualification remains C08. No browser is involved.

Before rollback, recover all paid piles and let recovery debts deliver, then close the server and retain a world backup. Removing live registrations is not a migration. No push or deployment is authorized by this local milestone.
