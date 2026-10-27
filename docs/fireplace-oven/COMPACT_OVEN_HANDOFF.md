# Compact oven correction — 2026-10-27

The user's packaged gameplay check rejected the geometry4 ovens as oversized. This reopens oven appearance acceptance for the `aac71c94...` package; its startup identity and previous functional results remain valid historical evidence. The reported defect and both user images are retained under `evidence/compact-oven/`.

## Requested proportions

Both cobblestone and sandstone ovens now use geometry5 for new installations. The main oven is **2 blocks wide × 2 blocks deep**, with a **1-block-high baking floor** and **2.25-block dome crown**, compared with a standing player's 1.8-block height. Upper jambs and lower firebox both have **1.25-block openings**. Side masonry takes 37.5% of the total width, compared with geometry4's 33.3%; this narrows the cavity while preserving cake and full-block content clearance. The lower hearth, iron grille, floor slab, arch, back, fuel/wood/ember/flame envelopes all follow the smaller dimensions.

The existing 1.5-square chimney, hollow throat, shaft/outlet, roof adapters, automatic scan, terminal height and smoke remain unchanged. Its neck extends down to meet the smaller dome; the established shaft anchor remains `(0,4,1)`. Fireplace geometry and all textures remain unchanged. The two-block depth measures the oven itself, from local z=.25 to 2.25, with x=-.5 to 1.5. Geometry5 also uses the established world-aligned masonry UV mapping and location-aware quad cache, preserving material scale and course alignment; the new arch retains its dedicated cut-stone UVs.

The new oven preserves a genuine empty world content cell at `(0,1,1)` and entrance at `(0,1,0)`, with the baking support at `(0,0,1)`. Cake, pots and other supported player blocks remain their own world blocks. Placement, geography, occupied re-deed refusal and baking support resolve these locations using the installation's saved geometry version.

## Compatibility

Geometry2/3/4 assets and their ownership/layout contracts remain immutable. Saved ovens retain their original size and raised content/support positions, including during re-deeding. Remove their content, use the axe confirmation to return the deed, then place it again to obtain the compact body. No automatic in-place resize, silent world-cell replacement or restoration-snapshot migration is performed.

Current fireplace installations keep the exact geometry4 physical pieces and layouts, even when a new journal records geometry5. New client and server must both use the corrected package; the mod version remains `0.1.9` under the existing patch-19 policy.

## Automated verification

- Deterministic new source/generator and packaged geometry created; initial generation verifies both clear real content cells, equal openings and identical shared chimney/fireplace layouts.
- Focused physical tests measure actual cell collision and mesh dimensions in all facings, real floor support, narrower openings, roof-profile clearances and old-version content coordinates. Animated fire-shell bounds now include geometry5.
- The first focused attempt recorded 111 unit cases with one test-fixture failure: it measured the whole support cell's lower bound, which also correctly contains the lower firebox floor. The assertion now measures the baking slab at .8125–1 and separately checks the hollow firebox. This was not a production geometry failure.
- A Minecraft compatibility fixture installs actual geometry4 ovens in both materials/four facings, checks exact journal reload and old cavity refusal, re-deeds through the shared confirmation and places compact replacements. Existing real-content, restoration, permission, roof, event-veto and confirmation tests run against new placements.

Full unit run: **4,598 cases, 561 suites, zero failures/errors, 23 existing skips**. All **34 required appliance Minecraft tests passed** in 11.98 seconds. The new compatibility fixture passed both materials and all four facings. Two additional real JVM lifecycle phases passed **2/2 write + 2/2 read**, preserving the new geometry, partial fuel, pending claims and current-owner restoration. The focused second attempt passed all 111 units and 33/34 GameTests; the failed rollback fixture had edited the now-empty entrance rather than an owned part. It now selects an actual changed cell from the native event snapshots, and the full rerun passed. New geometry has 6,695 coplanar pairs checked without positive-area overlays.

Clean normal build, final package identity, native compact-oven appearance/interaction review and local commit identities will be added after verification. No corrected runtime appearance pass is claimed yet. No push, production deployment, release-version change or live-world modification is authorized by this correction.

## Native material correction

The first compact packaged candidate (`e2e5511a...`, source `1a98ced8`) loaded and re-deeded the actual saved geometry4 oven, placed a geometry5 replacement through native deed input, accepted ten native tinder uses and ignition, supported a native cake in its lower real content cell and refused occupied removal using a stone axe. A standing-player side view then exposed a black patch on the outer vault. That candidate is not appearance acceptance.

Investigation found 216 cut-stone faces with collapsed UV area. The corrected generator applies world-aligned stone to extruded vault surfaces and maps only the front arch-ring faces through an inverse of their complete original wedge, preserving continuity across cell clipping. Generator and JUnit checks reject collapsed arch UVs and cut-stone projection on extruded surfaces. An exhaustive comparison of all 294 pieces proves every collision box, physical surface position and layout is unchanged by this material correction; prior 34/34 GameTests and both lifecycle phases still describe those same physical contracts. A new normal unit/build/package run and final native review follow. The first compact client saved and exited normally.

## Final clean package checkpoint

The final normal `gradlew.bat test build artifactIdentity --no-configuration-cache --console=plain` command passed from clean source **`216cce47c33745b0d392b291820bbafd26f93faa`**. It recorded **4,599 tests in 561 suites, zero failures/errors, 23 existing skips**, including the new cut-stone UV regression. `build`, `check`, `verifyDeployableJar` and `artifactIdentity` passed.

The deployable `build/libs/britannia_mod-0.1.9-all.jar` is **37,739,750 bytes**, SHA256 **`98a8914595b2bedfd4c0ab385050e2704af1f5a3f47bb0446a375d5b55a04fb3`**. It embeds that source commit, `patch-19`, `mod.version=0.1.9`, `git.dirty=false`, timestamp `2026-10-27T21:58:39.125238500Z`. All previously bundled assets and the fuel class are byte-identical to the pre-correction package; only the geometry5 asset is added, with no removed entries. GeckoLib/NanoHTTPD remain bundled and GameTest classes remain excluded. See `evidence/compact-oven/package.json`.

The final JAR was installed into the isolated native copy and launched, with SDK development outputs excluded as before. Post-fix visual comparison and sandstone native checks are temporarily paused because Windows locked; the user has been asked to unlock the desktop. No post-fix native appearance pass or human approval is claimed at this checkpoint. Native/package evidence will be completed after unlocking.
