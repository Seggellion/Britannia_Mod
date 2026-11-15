# C01-R1 — carriage and barrel height correction

**PASS — C01-R1 local correction and review gates complete.** Geometry, automated tests, native review, both normal restart gates and clean-source packaging pass. Branch **patch-19**, version **0.1.9**, local review only. C08 has not begun.

## Measured defect and correction

All measurements come from actual transformed source cuboids, at **16 model units per block**. Y is height above the model origin. The unchanged wheel bottoms are at Y 0.02 units; height extent therefore differs from absolute top Y by 0.02 units.

| Quantity | Before, model units | After, model units | Before → after, blocks |
| --- | ---: | ---: | ---: |
| Wheel diameter | 19.96 | 19.96 | 1.24750 → 1.24750 |
| Wheel radius | 9.98 | 9.98 | 0.62375 → 0.62375 |
| Axle-center Y | 10.00 | 10.00 | 0.62500 → 0.62500 |
| Wheel top Y | 19.98 | 19.98 | 1.24875 → 1.24875 |
| Neutral barrel centerline Y | 26.00 | 20.00 | 1.62500 → 1.25000 |
| Trunnion pivot Y | 26.00 | 20.00 | 1.62500 → 1.25000 |
| Cheek body bottom / top | 13.50 / 26.30 | 13.50 / 17.50 | 0.84375 / 1.64375 → 0.84375 / 1.09375 |
| Cheek body height | 12.80 | 4.00 | 0.80000 → 0.25000 |
| Wooden bearing shoulder top | 27.00 | 21.00 | 1.68750 → 1.31250 |
| Iron bearing-cap top | 27.65 | 21.65 | 1.728125 → 1.353125 |
| Model top Y | 31.00 | 25.00 | 1.93750 → 1.56250 |
| Complete height extent | 30.98 | 24.98 | 1.93625 → 1.56125 |
| Overall length | 79.80 | 79.80 | 4.98750 → 4.98750 |
| Overall width | 31.82 | 31.82 | 1.98875 → 1.98875 |
| Barrel centerline minus wheel top | **6.02** | **0.02** | **0.37625 → 0.00125** |

The centerline now misses exact wheel-top height by only **0.02 model pixels**, comfortably inside the requested one-pixel tolerance. The barrel uses the clean 20-unit height, preserving the wheels' original 0.02-unit ground gap. No wheel enlargement or footprint change is used. The nominal 5 × 2 × 2-block design envelope remains a containing envelope; forcing a two-block actual height would conflict with the explicit lower-centerline correction and unchanged barrel/wheel diameters.

The standalone [measured side diagram](../../content/cannon/revisions/c01-r1/side-measurements.png) and [SVG](../../content/cannon/revisions/c01-r1/side-measurements.svg) show wheel center, wheel top, barrel centerline, trunnion pivot and their difference. These are source-coordinate engineering projections, not edited screenshots or estimates from pixels. Cyan marks wheel top; red marks the barrel axis.

## Exact asset and alignment changes

The complete barrel shell, reinforcing bands, hollow muzzle/bore, breech/cascabel, trunnions and touchhole move **six pixels downward**. Every barrel-element size, X/Z coordinate, rotation, face UV and identifier is retained. All **134 wheel/axle/trail/lower-chassis elements** are exactly preserved, including their geometry, UVs and materials. The original 256 × 256 atlas and animation JSON are unchanged. No individual cannonball or pile asset is regenerated.

Cheek bodies are reduced from 12.8 to four pixels tall (**68.75% reduction**), leaving localized raised wooden bearing shoulders rather than the previous full-height boxes. Caps move down with the trunnions. Iron side plates/bolts move onto the shortened timber; resized timber/plate faces receive size-appropriate UV spans through the existing C01 factory. The upper saddle becomes a front bridge with an open descending-breech channel. The upper traverse bearing retains its height, radius and sixteen iron pads, arranged as a rear-open horseshoe. This is a necessary support correction: the first sweep detected real barrel/rear-bearing penetration above approximately 19°. The failed audit is retained; the elevation limit and intersection tolerance were not reduced to hide it.

The corrected source remains **16 bones / 505 editable cubes / at most 3,030 cube quads**. Blockbench opened the versioned editable source with the original atlas and exported the actual GeckoLib model. The native export matches all generated bone hierarchies, pivots, rotations, sizes and face UVs within **0.000011 model units**. That actual export supplies runtime geometry. The canonical [cannon.bbmodel](../../content/cannon/cannon.bbmodel) and identical [cannon-r1.bbmodel](../../content/cannon/revisions/c01-r1/cannon-r1.bbmodel) are generated consistently; the separate filename prevents an existing unsaved C01 editor tab from being mistaken for the new source.

| Transform | Before, model units | Corrected, model units |
| --- | --- | --- |
| Pitch / trunnion pivot | `[0,26,-7]` | `[0,20,-7]` |
| Yaw pivot | `[0,12,-7]` | `[0,12,-7]` |
| Muzzle / spawn / flash socket | `[0,26,-35.8]` | `[0,20,-35.8]` |
| Ignition bone | `[0,30.8,17]` | `[0,24.8,17]` |

Pitch/recoil/barrel/socket bone origins and the common `CannonModelSpace` pitch/muzzle constants move together. Facing transforms, model block origin, launch direction calculation, projectile radius/physics, loading/unloading, ownership, protection, flint costs and all balance rules remain unchanged. Both neutral and motion collision sources are regenerated from the corrected cuboids using the existing outward 1/16-block quantization and one-degree sweep enclosure. The 36-cell clearance reservation and ten foundation supports are unchanged.

The final structural audit checks **2,013 half-degree combinations** covering yaw −8..+8° and elevation 0..30°, with **zero unexpected barrel/support intersections** at the original 0.025-unit SAT tolerance. The minimum sampled barrel-ground gap is **1.789488 model units / 0.111843 blocks**. An independent continuous-angle enclosure gives a conservative lower bound of **1.2 units / 0.075 blocks** and remains inside the existing placement reservation. These are model-space structural checks; runtime world/entity obstruction gates are tested separately.

## Historical evidence and blueprint assessment

The three original blueprints and modeling Markdown were inspected directly. Their front/side relationship agrees with the explicit new centerline requirement. The earlier accepted C01 model had oversized shoulders; its source measurements establish the defect independently of screenshots. The user identified the defect screenshot as an earlier Codex capture in this conversation. The original C01 native [side view](evidence/native/01-side.png) and [north isometric](evidence/native/03-isometric-north.png) are retained as the before evidence. Corrected native views use the same source-coordinate side/isometric camera positions and 60° FOV for direct comparison.

The original C01 seven-output manifest and all C01–C07 reports/evidence remain untouched. Exact old source/export/runtime/audit bytes live under [c01-baseline](../../content/cannon/revisions/c01-baseline/baseline.json), with byte-preserving attributes and original-path hashes. The active revision has its own [manifest](../../content/cannon/revisions/c01-r1/manifest.json), [measurements](../../content/cannon/revisions/c01-r1/measurements.json), [clearance audit](../../content/cannon/revisions/c01-r1/clearance-audit.json) and source previews. Historical C07 collector/art-hash claims belong to its accepted baseline, not to the corrected current cannon geometry.

| Original native view | Corrected native view, identical primary camera/FOV |
| --- | --- |
| [C01 neutral side](evidence/native/01-side.png) | [R1 neutral side](evidence-c01-r1/cannon-c01-r1/dev/00-gallery-side-0.png) |
| [C01 north isometric](evidence/native/03-isometric-north.png) | [R1 north isometric](evidence-c01-r1/cannon-c01-r1/dev/05-gallery-isometric-north.png) |

The new side and isometric views visibly remove the tall full-height cheek boxes. Local bearing shoulders still support the trunnions, the wheels/axle retain their original proportions, and the barrel's long iron silhouette, bands and hollow muzzle remain intact. The front view retains two symmetric wheels and a centered supported bore; the top view retains parallel trails and bilateral symmetry. At 15° and 30° the descending breech passes through the open channel between the unchanged trails, with no terrain penetration. Both traverse extremes and combined 30° extremes retain that support relationship.

| Revision asset | SHA-256 |
| --- | --- |
| Canonical editable source and identical versioned copy | `3fd9d44e5964933e0b540d74f13d397142a6329fe4cc0ea965cac05f0b532e1e` |
| Actual Blockbench native/runtime geometry | `9a4726fbf7743b7ff9e662cd513bf789fd2e239f8acc40b54c13824c5d111b0d` |
| Role-aware motion collision source | `cb207d511616b81758d04a9803c37dcca939926b7676f41a4baedfa3f85394a1` |
| Preserved original atlas | `75ff2762473a7dcebcdb896d6de10b131f0cf3823363b923c0a7858c04ed9a93` |

[C01_R1_PREFLIGHT.md](C01_R1_PREFLIGHT.md) records the clean accepted start at `ef1f3bb0d237d84fa752c446a4afb5a4749ea281`, both preserved C07 JARs and the 2,372-file rollback archive. All 41 protected C07 source/assets remain byte-identical. This includes pile meshes, ball inventory behavior, placement/permissions and paid recovery accounting. Only the development build configuration is excluded from that C07 seal because it adds the isolated R1 verification switch/namespace.

## Verification and delivery

The full unit suite passed **4,775**, with **23 unchanged skips**, **4,798 total** across **605 classes**, zero failures/errors. This adds seven independent revision contracts: measured alignment, unchanged wheels/lower chassis, unchanged barrel shape/UVs, actual native pivots, all 527 integer aim combinations in four facings, authentic archived C01 bytes and all 41 protected C07 sources/assets.

The complete dedicated GameTest run passed **all 102 required cases**: the original **96 C02–C07** and six R1 cases. Four R1 cases exercise **92 actual one-degree aiming steps per facing**, covering the complete approved perimeter and combined extremes. Another fires **16 actual paid shots** across all facings at neutral, maximum elevation and both combined extremes, checking the lowered origin, direction and first tick without self-collision. The low-slab test distinguishes the corrected muzzle from the old high socket and preserves all reserved inputs/flint on refusal.

All **24 C06 tree cases** passed again after strengthening the projectile-veto assertion. The existing 24-block oak fixture now uses 2° elevation to reach the same target from the six-pixel-lower launch origin, with unchanged ballistics. Both conversion and veto tests use that setup. The veto must actually run once on a TREE impact; missing the target cannot satisfy it.

The active resource validator reports **zero errors and warnings**, with 14,219 unrelated findings suppressed as before. All **67 other compiled cannon classes** are byte-identical to the accepted C07 package. Only `CannonModelSpace.class` and regenerated `CannonCollision.class` differ. No production authority, inventory, recovery, projectile, renderer, physics or pile code changed.

The final native run in `appliance-dedicated-cannon-c01-r1-v3` passed **all 33 stages**: thirteen gallery poses and twenty native ordered-load/menu-aim/fire stages. Dev and ApplianceGuest were connected non-operators, without external-service credentials. All four real paid shots committed exactly once, returned the exact three-charge keg, charged flint once and preserved targets; the unauthorized racing guest spent nothing. Both clients observed the same four server projectile UUIDs. Actual GeckoLib muzzle/pivot matrices were checked independently of the common transform, across four facings and combined limits. All **52 gallery socket comparisons** agreed within **0.000003051758 blocks**. Rendered forward axes agreed as well.

All **46 final original 1280 × 800 cannon frames** were inspected. Four centered close-projectile captures use the actual rendered entity, at approximately **2.4 blocks** from the spectator camera with view-direction dot product approximately **1.0**. The neutral muzzle-effects frame and projectile/arc frames jointly demonstrate firing from the lowered visible muzzle. Supplementary guest cardinal frames include dark lighting; corresponding required Dev cardinal views are clear. The 30° operator close-up reaches the image's upper edge, while the required full 30° side gallery and maximum-elevation projectile view provide unobstructed coverage. Repeated-fire rejection text is expected after the deliberate second use; the first shot already committed. No image brightness, shape or pixels were edited.

A **normal fresh dedicated JVM restart passed**. All four cardinal installations retained member identities/supports, final saved poses and empty loads. The exact paid deed was unchanged. The new pivot Y remained 20 and the saved aimed cannon's muzzle used the corrected transform. This is normal save/restart evidence, without an external house-service persistence claim.

The unchanged C07 two-client repeat passed **all 20 stages** in `appliance-dedicated-cannon-c07-c01-r1`: counts one through four, fifth refusal, two whole four-item pickups, public access, foreign-house refusal, insufficient-room refusal, affirmative axe confirmation, cancelled recovery admission and all four facings. A **normal fresh dedicated JVM restart passed**: the standing two-ball pile retained exact identity/components; four queued owner-targeted paid balls delivered once, pending debt fell from four to zero, and a second delivery produced no duplicates. Its 41 original frames were inspected alongside the 46 cannon frames. [C01_R1_PIXEL_REVIEW.md](C01_R1_PIXEL_REVIEW.md) records all **87** and their acquisition limitations. The supplemental C07 guest fifth-refusal snapshot is empty; the clear Dev image and server stage verify the retained four-ball pile and unspent fifth ball. All C07 source/assets are unchanged.

All Minecraft native review JVMs closed normally; no shared classes/resources were rebuilt while they were live. The final collector reconstructed every recorded server trajectory with **zero positional error**, checked the actual native socket/axis evidence and unchanged skip identities, verified historical source/package/evidence seals and matched both packages to tested compiled outputs.

The new gallery sets initial poses in excluded, explicitly marked QA code; actual menu aiming, paid loading and firing use the established native packets. Initial fixture access errors were corrected without broadening production state APIs. Diagnostics established that the embedded-player sustained-aim fixtures lost remote chunk residency after one tick. Temporary tickets now hold only those disposable fixture chunks for the route and are released afterward; production loaded-only checks remain unchanged. The original C03 real-eviction case still passes. The low-slab comparison ray starts clear of the cannon's own quantized shell. No production guard or intersection tolerance was relaxed.

The first two-client attempt passed all 33 functional stages, but pixel inspection found early observer close frames before its follow camera settled and dusk lighting. Its original reports and 46 frames remain separate. The next attempt passed the daylight gallery but failed the strict close-frame camera gate at the first shot; its 28 frames/reports remain separate too. The final observer-only spectator camera follows the real interpolated projectile before rendering; post-render capture still requires distance at most eight blocks and view-direction dot product at least 0.995. Neither trajectory nor projectile is altered. The final native run is evaluated separately. A first diagram attempt found no installed Matplotlib; the final measured PNG/SVG uses existing Pillow and original code, adding no dependency.

## Local review package and Git identity

`jar`, `jarJar` and `verifyDeployableJar` passed from clean implementation commit **`111208ea69cfcbc7701c7b453c98939e6b8d0492`**, on **patch-19**, with embedded version **0.1.9**, `dirty=false`, and no dirty-build override.

| Local package | Bytes | SHA-256 |
| --- | ---: | --- |
| [britannia_mod-0.1.9-all.jar](../../build/libs/britannia_mod-0.1.9-all.jar) | 38,734,169 | `d24e848b3f3130a06fc051e226b9c690523f3a355b01ef08a4e1fce75158c588` |
| [britannia_mod-0.1.9-thin.jar](../../build/libs/britannia_mod-0.1.9-thin.jar) | 38,162,531 | `3f77c7880d301df7b4c6e1de6b4ccd4a34766f506a8003dca8ebd5f91dcb109a` |

Both packages contain matching tested cannon class bytes and corrected runtime geometry/collision data. All previously packaged assets/data remain identical to C07 except those two corrected cannon resources. All 67 other cannon classes remain identical. Both packages exclude QA classes and fixture namespaces. Existing GeckoLib 4.6.6 and NanoHTTPD 2.2.0 remain bundled; no game dependency was added. Native evidence uses development outputs proven equivalent to these packages; it is not retail-JAR C08 qualification.

[verification.json](evidence-c01-r1/verification.json) is **PASS** and records exact source hashes, package identities, all 605 JUnit XML reports, unchanged skip identities, all 87 final frame hashes, prior attempt originals, server/native/restart receipts and preserved C07 baseline identities. [attempts.json](evidence-c01-r1/attempts.json) preserves failures separately. The [evidence manifest](evidence-c01-r1/evidence-manifest.json), byte-preserving attributes and working/index byte checks bind the copied evidence and all 38 active/archived asset files without newline normalization.

The artifact source is the implementation commit above. The final closeout changes documentation/evidence only; [delivery.json](../../build/cannon-c01-r1/delivery.json) records both the artifact source and exact final delivery HEAD after committing, together with the verified **clean working tree**, package hashes and evidence-manifest hash. This avoids a self-referential commit hash in a tracked report. The outer Patch 18 checkout remains at `92d2da37b059f6170cc6329333ffaaa4c7977f58`, with its original 13 untracked entries and no tracked edits. No push or deployment occurred.

## Reproduction

Use Java 21 process-locally in the actual Patch 19 worktree and retain `mod_version=0.1.9`. Choose fresh marked run names; fixture preparation refuses existing directories. Keep classes/resources fixed while native JVMs run.

```powershell
python tools/cannon/build_c01_r1_assets.py --check
python tools/cannon/build_c04_geometry.py --check
python tools/cannon/audit_c01_r1_geometry.py
.\gradlew.bat test runGameTestServer '-PgameTestNamespaces=britannia_cannon_c01_r1,britannia_cannon_c07,britannia_cannon_c06,britannia_cannon_c05,britannia_cannon_c04,britannia_cannon_c03,britannia_cannon_c02' -PgameTestRunDirectory=run/cannon-c01-r1-gametest-review --no-daemon --no-configuration-cache --console=plain
python tools/cannon/prepare_c01_r1_fixture.py --run-name appliance-dedicated-cannon-c01-r1-review
.\gradlew.bat runServer -PcannonRevisionPreview=true -PapplianceDedicatedQualification=true -PedgeFenceServerRunDirectory=run/appliance-dedicated-cannon-c01-r1-review -x compileJava -x processResources --no-daemon --no-configuration-cache --console=plain
.\gradlew.bat runClient -PcannonRevisionPreview=true -PcannonRevisionRunDirectory=run/appliance-dedicated-cannon-c01-r1-review -PalligatorClientRunDirectory=run/appliance-dedicated-cannon-c01-r1-review-dev -PapplianceClientUsername=Dev '-PapplianceQuickPlayLocalServer=127.0.0.1:25577' -x compileJava -x processResources --no-daemon --no-configuration-cache --console=plain
```

Launch ApplianceGuest in its own `...-guest` directory only after Dev has consumed the shared launch arguments. After native success, stop the marked server normally through the existing qualification helper and repeat its server command for the fresh-JVM probe. Run the unchanged C07 helper/flags in a separate marked fixture, with the shared loopback port free. After every native JVM closes, build from a clean source commit with `jar jarJar verifyDeployableJar -x compileJava`. The collector runs at that artifact-source HEAD before documentation-only closeout; it also requires the preserved earlier local attempts and baseline files. No browser is involved.

The required views conform to the latest explicit blueprint correction. No remaining R1 geometry, aiming or firing defect was observed. The supplemental lighting/framing/snapshot limitations above are retained honestly; clear primary required views and independent numeric/server checks supply the relevant acceptance evidence. Normal-save restart testing does not extend the earlier persistence guarantees to abrupt process/power loss. Retail-JAR release qualification remains C08.

Stop after C01-R1. No C08, push or deployment is included.
