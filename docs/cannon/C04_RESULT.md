# C04 — Loading and aiming

Status: **PASS for C04 review**, 2026-11-14 (America/Vancouver). Approved loading and aiming are implemented and verified. C05 has not begun.

Target: `C:\projects\britannia\mod\Britannia_Mod\tmp\medallion-patch19-port`, branch `patch-19`, HEAD `624a49d61769c04a61c037ce319a5abc14205dfc`. Mod **0.1.9**, Minecraft 1.21.1, NeoForge 21.1.72, GeckoLib 4.6.6, Java 21. Accepted C01–C03 work remains local in this dirty worktree. The outer checkout remains Patch 18.

The user approved all loading, unloading/recovery and aim recommendations in [C04_DECISIONS.md](C04_DECISIONS.md). No unresolved C04 product decisions remain. The original C03 receipt and package are preserved; `build/cannon-c04/c03-source.zip` seals the accepted source baseline with SHA-256 `5ab4b12945ec4001c873adce7c1490f28fa777e26c28c1910de755c4be01e2df`.

## Player behavior

Load with normal main-hand right-clicks: a valid powder keg, one existing cotton, then one iron cannonball. The whole exact keg is reserved, without spending a charge. Wrong-order inputs, malformed containers and explicit legacy non-iron balls remain untouched. Each paid stack preserves its components; Creative inputs have no refundable credit, including mixed-mode loads.

Empty-hand right-click opens the cannon controls. Traverse is -8..+8 degrees around the placed facing and elevation is 0..30 degrees, in one-degree steps. The barrel and collision use the same authoritative pose. Obstructed movement is refused. Each installation permits at most one expensive aim attempt per tick, including a blocked attempt.

Shift-right-click with both hands empty opens the existing shared confirmation. Confirmed unloading returns every paid reserved input only if all outputs fit; failure leaves the load intact and creates no public drops. An intact loaded cannon must be unloaded before axe dismantling. Damage recovery protects paid inputs alongside the exact paid deed. Loads and aim survive chunk unload and normal save/restart, and follow the current house owner under the accepted C03 ownership rules.

Flint-and-steel use reports an incomplete load or **"Cannon loaded. Firing is not available."** It spends no powder, cotton, cannonball or tool durability. C05 must create and commit a real projectile before consuming inputs and returning the remaining keg or its exact empty container. C04 does not implement firing, projectiles, tree conversion or decorative piles.

## Implementation

`CannonLoad` stores immutable exact stack copies and separate paid flags. `CannonStructures` owns these inputs, the bounded pose and a monotonic revision in schema 2 SavedData. Schema-1 C03 records migrate to empty/neutral state; malformed or future records preserve their raw data under quarantine. Member block entities publish identity and pose only, while the menu publishes angles, stage and charge count.

`CannonActions` reuses `BakingInventoryPlan` for insertion and complete return. Source callbacks revalidate authority, inventory, load identity and mode before committing. `CannonConfirmation` reuses Grabby one-use, player-bound, expiring sessions and the existing affirmative/cancel packets, with a distinct appended unload action and revision-bound intent. Existing action ordinals and old session constructors remain compatible. Changed hands, authority, installation, load/aim revision, expiry, cancellation or replay cannot authorize unloading.

The control screen follows the existing mill menu registration, data-slot and vanilla inventory-button protocol. Paid inputs never become client-controlled slots. The generic Grabby interaction handler defers cannon interactions, and client prediction is consumed so a rejected flint interaction cannot invent a local fire block or durability loss.

`CannonPoseCollision` derives 505 source-cube proxies: 150 static carriage cubes, 26 turning-cradle cubes and 329 barrel cubes. Outward 1/16-block quantization clips shapes into the existing 36 reserved cells. A bounded 64-frame pose/facing cache avoids unbounded growth. Each one-degree movement checks an endpoint enclosure enlarged by its arc sag, conservatively covering the continuous move. The existing reservation and ten supports remain unchanged; loaded member/support validation prevents foreign geometry from being treated as valid structure. Entity obstruction uses a bounded reservation query. The accepted model-space math drives both these proxies and rendered bone angles.

C01 source art, rig, texture and exported model bytes remain unchanged. C02 economy/catalogue, powder recipe and item models match the archived C03 package. No dependency, version, crafting ingredient, crop or resource-acquisition change was introduced by C04.

## Verification

The focused unit/regression suite passed **449 tests in 61 classes, zero failures and zero skipped**. It includes the existing appliance, mill, Grabby, inventory-plan and crafting regressions, pose bounds, neutral collision equivalence across all facings/cells, conservative moving geometry, and unload session compatibility/replay checks.

The dedicated server passed **33 required cases**: thirteen C04 loading/aiming cases, twelve C03 placement/recovery cases and eight C02 economy/resource cases. C04 covers actual server item-use routing, exact ordered inputs, invalid inputs, unload cancellation/confirmation/replay, full inventory, stale revision, house transfer, paid/free provenance, damage recovery, schema migration/quarantine, authority/menu validation, entity obstruction, flint preservation and real chunk eviction/member-first reload without forced root reads.

Two native JVMs acquired **eleven original 1280 × 800 frames**, all manually reviewed in [C04_PIXEL_REVIEW.md](C04_PIXEL_REVIEW.md). A normal Adventure owner loaded through actual item-use packets, aimed through native GUI buttons, cancelled and confirmed the shared unload prompt, and reloaded the actual returned stacks. Four cardinal poses and a restarted pose matched independently computed muzzle/trunnion positions within 0.01 block. Flint use retained all three exact stacks, four keg charges and zero tool damage.

The fresh JVM restored all four installation IDs/member identities/poses and the exact reserved inputs. After a deliberate fixture-only foreign replacement, `/cannon recover <UUID>` and the real confirmation returned exactly the three paid inputs and original paid deed, preserved the foreign block and removed the claim. Fixture house IDs are restored explicitly; external house-service persistence is not claimed. Native runs use matching development classes/resources rather than a retail-JAR client launch. The original appliance fixture's `level.dat` remains byte-identical. Maximum recorded muzzle/trunnion error was **0.000004574 block**. The scoped cannon blockstate/model resource check passed with zero errors and zero warnings; 14,219 unrelated findings were suppressed, not represented as resolved.

```powershell
python tools/cannon/build_c04_geometry.py --check
python tools/cannon/build_c04_resources.py --check
python tools/validate_resources.py --scope blockstates/cannon.json models/block/cannon_anchor.json
.\gradlew.bat test --tests '*cannon.*' --tests '*appliance.*' --tests '*mill.*' --tests '*grabbyhands.*' --tests '*BakingInventoryPlanTest' --tests '*CraftableRegistryTest' runGameTestServer '-PgameTestNamespaces=britannia_cannon_c04,britannia_cannon_c03,britannia_cannon_c02' -PgameTestRunDirectory=run/cannon-c04-gametest --no-daemon --no-configuration-cache --console=plain
python tools/cannon/prepare_c04_fixture.py
.\gradlew.bat runClient -PcannonLoadingPreview=true -PalligatorClientRunDirectory=run/cannon-c04-native '-PapplianceQuickPlayWorld=Appliance Cannon C04' -x compileJava -x processResources --no-daemon --no-configuration-cache --console=plain
.\gradlew.bat jar jarJar verifyDeployableJar -PallowDirty -x compileJava --no-daemon --no-configuration-cache --console=plain
python tools/cannon/collect_c04_evidence.py
```

Commands use the installed Java 21 process-locally. The native command runs twice, with the driver switching to restart/recovery assertions from its saved fixture marker. Final dedicated tests were run after correcting the obstruction fixture; original failed attempts are preserved. [verification.json](evidence-c04/verification.json) seals source/resource hashes, JUnit XML, log receipts, framebuffer hashes, archived C03 identity and local package checks.

The bundled review artifact is [britannia_mod-0.1.9-all.jar](../../build/libs/britannia_mod-0.1.9-all.jar), **38,605,968 bytes**, SHA-256 `b412d05a19ffa204ed035212cb4ccb20b7d396a88d56221e3e21a9d4d56b9044`. `verifyDeployableJar` passed with the explicit local dirty-build option and verified Patch 19/0.1.9 metadata and the existing GeckoLib/NanoHTTPD dependencies. Both bundled and thin packages exclude QA classes, art anchors and fixture namespaces, including C04. Runtime cannon classes and final collision/language resources match the compiled/source bytes. This is a local development package, not a release candidate; nothing was deployed.

## Attempts and limitations

The first two dedicated attempts exposed an inactive-chunk entity fixture: an admitted armor stand was not yet visible to the world's entity query. The second attempt explicitly asserted that positive visibility precondition. The final fixture keeps only its disposable actor chunk active, waits for visibility, checks the unchanged production obstruction guard, and releases the ticket in `finally`. All 33 required cases passed. No production forced-chunk loading was added. Failed receipts remain in [attempts.json](evidence-c04/attempts.json); both preceding unit runs passed all 449 tests. The first earlier focused suite passed 448 before the final unload-session regression was added.

Normal-operation inventory transactions and journal ownership prevent duplicate payout; they do not claim power-loss atomicity across Minecraft's separate player, chunk and SavedData files. Malformed journal data remains quarantined for investigation. Aim collision uses conservative quantized cube enclosures, rather than an exact triangle mesh.

Rollback must preserve accepted C01–C03 work. The archived source and package identify that baseline; a blanket worktree reset would destroy accepted local changes. Back up worlds before removing new runtime IDs or SavedData support. No production world was used. No commit, merge, push, deployment or version change was performed. C05 has not begun.
