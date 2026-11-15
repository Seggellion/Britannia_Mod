# C03 — Deed placement and ownership

Status: **PASS for C03 review**, 2026-11-14 (America/Vancouver). The approved placement/ownership milestone is implemented and verified. C04 has not begun.

Target: `C:\projects\britannia\mod\Britannia_Mod\tmp\medallion-patch19-port`, branch `patch-19`, HEAD `624a49d61769c04a61c037ce319a5abc14205dfc`. Existing accepted C01/C02 changes remain local in this same dirty worktree. Mod **0.1.9**, Minecraft 1.21.1, NeoForge 21.1.72, GeckoLib 4.6.6, Java 21. The outer checkout remains Patch 18.

The approved placement/ownership/recovery rules and player workflow are recorded in [C03_DECISIONS.md](C03_DECISIONS.md). No unresolved C03 product choices remain.

## Implementation

`CannonGeometry` transforms the accepted source into 36 reserved cells plus ten foundation cells for each cardinal facing. `CannonCollision` is generated from the neutral source cubes and clips a conservative physical proxy to each member. `CannonRegistry` registers the controller/member block entities and a single reserved block with 144 facing/part states. `CannonClient` renders the original accepted C01 model/texture at the same root transform, resetting cached yaw/pitch to neutral.

The existing `cannon_deed` catalogue ID now uses a `BlacksmithEquipmentItem` subclass. Its crafting cost, skills, components, icon, and identity stay the same. `CannonPlacePayload` carries a support position; the server rechecks the actual top-face ray, reach, held deed, player mode, geography, reservations, supports, world limits, available chunks and entities. A narrow adapter runs the existing `AppliancePlacementTransaction`: tentative members, exact aggregate protection event, neighbor callbacks, final revalidation, then one paid commit. Failed construction rolls back only installation-owned cells. Foreign callback edits survive and cannot generate a paid receipt.

`CannonStructures` indexes member/support claims and stores the exact paid deed in per-level SavedData. `CannonAuthorization` delegates normal house geography to the existing appliance rules and resolves the current owner on each action. Administrative/Creative geographic placement exceptions are cannon-specific. Creative installations hold no paid receipt.

`CannonConfirmation` reuses shared one-use Grabby sessions and existing affirmative/cancel packets. `GrabbyDestructionScreen` displays translated cannon text through the existing dialogue layout. The existing `BakingInventoryPlan` plans delivery before removal and revalidates inventory before committing the saved receipt. Damaged claims retain payment until authorized explicit recovery; `/cannon recover` exposes nearby claim IDs when no physical member remains. Cleanup never deletes a foreign replacement.

`CannonEvents` protects members, aiming clearance and supports against mining, unrelated placement, explosions and nearby piston moves. The existing `grabby_deed_placed` tag explicitly excludes the cannon from generic furniture pickup/destruction. Chunk listeners only mark load availability. Bounded periodic validation examines at most eight installation records per level tick, with fixed-size per-installation work and no forced chunk reads. Unknown/malformed saved records are preserved and quarantined.

## Verification

The focused unit/regression run passed **444 tests in 58 classes, zero skipped**. The dedicated runs passed **20 required cases**: twelve C03 placement/recovery cases and all eight existing C02 economy/resource cases. The final run additionally probes a forged loaded support hint whose actual ray crosses an unloaded chunk. Vanilla's ray picker is preceded by a loaded-only traversal, bounded by Minecraft 1.21.1's verified maximum 64-block interaction-range attribute. The twenty cases also passed with the existing UltimaCraft two-handed axe, without relaxing equipment restrictions.

The final native run acquired **eight unmodified 1280 × 800 frames across two JVMs**, all manually reviewed. Normal Adventure owners placed four paid cannons through the actual client intent path, with operator privileges disabled. All four production renderer muzzle/trunnion transforms matched the accepted neutral model-space positions within 0.01 block. Cancelling the real axe dialog retained the intact cannon and invalidated the token; confirming returned exactly one paid deed.

A fresh JVM restored the three remaining installation UUIDs, all member identities, and the exact paid deed components. After an explicit QA foreign-block replacement, `/cannon recover <UUID>` opened the real shared confirmation, returned one additional deed, preserved the replacement, and removed the paid claim. The recovered first deed remained in inventory across restart. The final model and confirmation screenshots have no missing textures, clipped geometry/text, or unsupported glyphs.

The driver uses an explicitly marked, unpublished clone of the same existing appliance fixture. House fixture registrations are restored from recorded house IDs on restart; this is not a test of external house-service persistence. The native client uses development classes/resources matching the local package, rather than a retail-JAR launch or C08 release qualification.

```powershell
python tools/cannon/build_c03_collision.py --check
python tools/cannon/build_c03_resources.py --check
python tools/validate_resources.py --scope blockstates/cannon.json models/block/cannon_anchor.json
.\gradlew.bat test --tests '*cannon.*' --tests '*appliance.*' --tests '*mill.*' --tests '*grabbyhands.*' --tests '*BakingInventoryPlanTest' --tests '*CraftableRegistryTest' runGameTestServer '-PgameTestNamespaces=britannia_cannon_c03,britannia_cannon_c02' -PgameTestRunDirectory=run/cannon-c03-gametest-v3 --no-daemon --no-configuration-cache --console=plain
python tools/cannon/prepare_c03_fixture.py --run-name cannon-c03-native-v4
.\gradlew.bat runClient -PcannonPlacementPreview=true -PalligatorClientRunDirectory=run/cannon-c03-native-v4 '-PapplianceQuickPlayWorld=Appliance Cannon C03' -x compileJava -x processResources --no-daemon --no-configuration-cache --console=plain
.\gradlew.bat jar jarJar verifyDeployableJar -PallowDirty -x compileJava --no-daemon --no-configuration-cache --console=plain
python tools/cannon/collect_c03_evidence.py --run-name cannon-c03-native-v4
```

Commands use the installed Java 21 process-locally. Fresh run names preserve failed attempts. Native verification uses Minecraft's client, without browser automation; no browser-support claims are made.

The generated collision audit is [c03-collision-audit.json](../../content/cannon/c03-collision-audit.json). [verification.json](evidence-c03/verification.json) seals source/resource hashes, JUnit XML, dedicated/native log receipts, original framebuffer hashes, and the local package identity. [C03_PIXEL_REVIEW.md](C03_PIXEL_REVIEW.md) records the separate visual review. All C01 manifest outputs and the recorded C02 source hashes are unchanged except `build.gradle`; prior recipe/model/translation values are also checked against the preserved C02 JAR. The original C02 package and receipt remain under `build/cannon-c03/c02-package` and are hash-verified.

The final bundled artifact is `build/libs/britannia_mod-0.1.9-all.jar`, **38,558,029 bytes**, SHA-256 `914f479638ecd6d6922daf4efc9caf784c00d840dc07d0c0a7ff125d50984517`. `verifyDeployableJar` verified version 0.1.9, Patch 19 source metadata, and the existing GeckoLib 4.6.6/NanoHTTPD dependencies. Both bundled and thin packages exclude QA classes, art anchors, and C01/C02/C03 fixture namespaces. Runtime cannon classes and final resources match the build outputs byte for byte. This is a local dirty development package, not a release candidate; nothing was deployed.

## Attempts

The first compile found an ambiguous Minecraft entity-query overload; the explicit entity type resolved it. The first dedicated attempt exposed test-fixture errors: deed counters omitted the existing inventory planner's valid offhand destination; the GameTest server's default operator level is zero; and its wait sequence retries `GameTestAssertException`, not a generic exception. Corrected fixtures preserved the original assertions and produced twenty passes. Failed logs and the original server world remain preserved. One combined Gradle invocation placed test options after the server task; the corrected command attaches them to `test`.

The first two native attempts acquired all four correctly aligned production cannon views but could not reach an axe dialog. Explicit hand checks and the saved inventory identified the fixture's vanilla iron axe: existing `RestrictedEquipmentControl` removes that item on tick. Replacing only the QA tool with registered `two_handed_axe` produced real cancellation and confirmed return, preserving the production restrictions. The third acquisition passed all functional assertions, but pixel review caught a missing glyph for a curly apostrophe. Plain ASCII wording and a fresh fourth acquisition supersede those screenshots. Original reports and worlds remain preserved. A successful Gradle exit alone is never treated as native acceptance.

## Risks and next gate

Collision is a neutral-pose approximation, using outward-quantized enclosing boxes of rotated source cubes. C04 must update collision together with displayed aim and obtain any remaining load/aim product decisions. The reserved C01 art-test domain does not approve final gameplay angles. No loading, firing, projectile, tree conversion, or decorative pile behavior is introduced here.

The normal-operation transaction prevents duplicate payout and preserves damaged claims; it does not claim power-loss atomicity across Minecraft's separate player, chunk and SavedData files. A malformed journal needs administrator investigation; code preserves its evidence rather than minting guessed deeds.

Rollback must remove only C03 additions and C03 integration hunks, preserving accepted C01/C02 work. Back up worlds before running code without these new block/entity/SavedData IDs. No production world was used. No commit, merge, push, deployment or version change is authorized by this milestone. C04 remains gated on C03 review.
