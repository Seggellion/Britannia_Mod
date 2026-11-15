# Cannon C01 result

Status: PASS — C01 source art and development rendering exit checks complete.
Owner stage review remains the gate before C02; this is not release qualification.

## Authority and source identity

The user approved C01 on 2026-11-14: three blueprints suffice, controller/member
architecture, bounded traverse, mod version 0.1.9. Baseline `patch-19` HEAD is
`624a49d61769c04a61c037ce319a5abc14205dfc`. Work is uncommitted and local; source
identity consists of that baseline plus the scoped working-tree files and asset
manifests. The outer patch-18 checkout was not repurposed.

## Delivered art

`content/cannon/cannon.bbmodel`, original `cannon.png`, native and generated
exports, neutral and pose renders, geometry audit, conservative clearance audit,
reference copies/hashes and reproducibility tooling. Runtime uses the actual
Blockbench native export. Source dimensions: 79.8 x 31.82 x 30.98 model units
(length x width x height), 16 units/block. 16 named bones, 505 editable cuboids,
at most 3,030 cube quads, one 256 x 256 atlas.

Separate wheels, fixed trails/axle, supported traversing cradle, trunnion pitch,
future recoil group and moving muzzle/ignition sockets remain editable. No
gameplay animation, cannonball item changes, recipes, deed, placement service,
loading, firing, projectile, damage, tree conversion or pile has been added.

## Completed checks

| Check | Result |
|---|---|
| Blockbench opens original source | PASS: installed GeckoLib plugin, all 505 textured elements observed |
| Actual Blockbench GeckoLib export | PASS: 16 bones/505 cubes, hierarchy, pivots, rotations, UVs match generator within 0.000011 units |
| Actual Blockbench project/texture re-save | PASS: 505 elements, UVs and texture pixels match canonical source; `export/editor-roundtrip.json` |
| Deterministic asset regeneration | PASS: `python -B tools/cannon/build_cannon_art.py --check` |
| UVs/neutral dimensions | PASS through generator assertions and native-export comparison |
| Continuous clearance enclosure | PASS for C01 art study yaw +/-8 / pitch 0..30; no gameplay range selected |
| Part separation | PASS: 12 sampled poses, 166 SAT candidates, no unexpected moving-barrel/support penetration |
| Source-geometry front/side/top/isometric and two pose renders | Reviewed directly; supported barrel, coherent two-wheel carriage and moving cradle |
| Compile/resources + focused JUnit | PASS: four tests, zero failures/errors/skips; final `build-cannon-c01-final-focused.log` |
| New preview resource closure | PASS: zero errors/warnings, `build-cannon-c01-resources.log` |
| Dedicated common-side and BE persistence | PASS: all one required test passed; all four facings, saved tags and late-tracking tags; `build-cannon-c01-gametest-online.log` |
| Native client sockets/four facings/pose pixels | PASS: 11 original framebuffer views reviewed; independently checked drawn muzzle/trunnion matrices against common model space; `evidence/native/` |
| Native restart | PASS: all four anchors preserved their poses; accepted raised/traversed framebuffer and actual camera verified after normal save/restart; `evidence/PIXEL_REVIEW.md` |
| Local package isolation | PASS: both jars exclude development gametest classes, preview blockstate/model and fixture namespace; all jar contains exact runtime asset bytes/common helper and bundled dependencies, version 0.1.9, patch-19, dirty=true |

`evidence/verification.json` records 12 accepted native frames, source hashes,
JUnit receipt, log receipts and exact local package identity. Maximum independent
muzzle/trunnion error was `0.000000782755245` blocks (tolerance 0.01). The all jar
SHA-256 is `2cfa29cc59aa98f10d28a6892fc3f0aa9efa5f4b398027df4fbbb0849bc5fa57`.
The existing package gate passed using its explicit `-PallowDirty` development
exception. This uncommitted local package is **not a release candidate** and was
not deployed. Production registration of the art prototype is absent.

## Attempts and inherited findings

- The first restricted Gradle wrapper run could not access its user-cache lock.
  Normal approved Gradle access was then used; no system Java settings changed.
- Offline compile first lacked the Minecraft 1.21.1 server cache artifact. The
  normal online compile restored it and passed in 8m10s, including four units.
- Initial offline native/dedicated launch attempts did not start Minecraft:
  the existing cache lacked vanilla asset index 17. Normal Gradle restored it;
  later client/dedicated runs passed. Failed-attempt logs are preserved.
- First native probe incorrectly treated a bone origin as the socket. The next
  found GeckoLib 4.6.6's world-space accessor rotates the root translation in
  non-north facings. Both FAILED reports are retained under `evidence/`. Corrected
  probing uses the actual tracked block-local bone matrix plus world root; the
  final native run passed without weakening the 0.01-block tolerance.
- The first restart persisted and rendered the correct bone transforms, but its
  framebuffer was sky-only. Manual pixel review rejected it. The rejected image
  and report are preserved in `evidence/reload-sky-attempt/`. The development-only
  driver now settles for 100 ticks, maintains the gallery look-at and verifies
  the actual camera eye/direction before capture. The original 11-view gallery
  was visually accepted before that camera-only change; common code and model
  assets did not change.
- Visual/axial review found a 0.1-unit neck-to-cascabel gap. The neck was extended
  0.2 units, then re-exported in Blockbench. A new axial-continuity assertion,
  native geometry comparison, UV check and full final compile/resources passed.
  The dedicated common code was unchanged after its passing run.
- Broad `--scope cannon` resource validation includes five pre-existing BOM
  errors in `cannon_ball`, `heavy_cannonball`, `light_cannonball`,
  `heavy_ship_cannon`, `light_ship_cannon` placeholder item JSONs. Those files
  were not changed. Narrow C01 preview scope passes. GeckoLib source/runtime
  geometry and texture coverage are checked by the cannon-specific tools.
- Existing compilation emits deprecation/unchecked warnings in unrelated files.
- Native startup also retains unrelated legacy asset-path/model/animation errors
  and unavailable fixture API fetches. C01 does not claim a clean global asset
  audit or integrated release acceptance. Its exact new resources, native model
  and dedicated prototype checks passed.

## Reproduction commands

Use JDK 21 process-locally (`JAVA_HOME`), actual patch-19 worktree, existing
Gradle cache and normal access when required by cache locks/downloads.

```powershell
python -B tools/cannon/build_cannon_art.py --check
python -B tools/cannon/audit_cannon_clearance.py
python -B tools/cannon/render_cannon_art.py
python -B tools/validate_resources.py --scope cannon_art_preview
.\gradlew.bat compileJava processResources test --tests 'com.seggellion.britannia_mod.cannon.CannonModelSpaceTest' --no-daemon --no-configuration-cache --console=plain
.\gradlew.bat runGameTestServer -PcannonArtPreview=true -PgameTestNamespaces=britannia_cannon_art -PgameTestRunDirectory=run/cannon-c01-gametest -x compileJava -x processResources --no-daemon --no-configuration-cache --console=plain
.\gradlew.bat runClient -PcannonArtPreview=true -PalligatorClientRunDirectory=run/cannon-c01-native-v3 '-PapplianceQuickPlayWorld=Appliance Cannon C01' -x compileJava -x processResources --no-daemon --no-configuration-cache --console=plain
.\gradlew.bat compileJava --no-daemon --no-configuration-cache --console=plain # final QA camera-only correction
.\gradlew.bat jar jarJar verifyDeployableJar -PallowDirty -x compileJava --no-daemon --no-configuration-cache --console=plain
python -B tools/cannon/collect_c01_evidence.py
```

The native run requires the separately marked disposable copy prepared by
`tools/cannon/prepare_c01_fixture.py`. That tool refuses to overwrite an existing
run. This receipt used `--run-name cannon-c01-native-v3`; reproducing acquisition
requires a new unused name and matching run-directory property. After the first
client exits and saves normally, set only that disposable world's marker `reload`
to true and launch the same command again for the restart receipt. Preserve failed
reports/screenshots before rerunning. Do not rebuild classes
or resources under a running native client/server. The art code and fixtures
are in the existing jar-excluded gametest package; normal production registration
does not acquire an unfinished cannon. Assets and the common transform helper
are the C01 integration output.

## File scope and rollback

The sole previously tracked source edit is `build.gradle`: opt-in development
properties, the fixture namespace and jar exclusions. New files are confined to
`content/cannon/`, `docs/cannon/`, `tools/cannon/`, cannon common/test Java, the
jar-excluded cannon gametest package, and the five cannon/preview resource files.
No dependencies, version, existing registry or gameplay service changed.

Rollback is limited to those additions and the scoped build directives, after
checking for subsequent edits. Original inputs and the original appliance world
remain intact. Prior local jars were preserved in `build/cannon-c01/previous-package/`.
Native run directories and build logs are local generated evidence, not production
worlds. Nothing was committed, merged, pushed or deployed.

## Remaining gates

Owner stage review is required before C02. C03 must reserve
continuous moving clearance including the third vertical layer and forward
overhang, and implement real per-member picking/collision and ownership. C01's
art-only anchor and broad outline are not production placement/collision.
Actual damage, material consumption, yaw/elevation limits, tree policy and
pile behavior remain governed by the unresolved C00 decisions.
