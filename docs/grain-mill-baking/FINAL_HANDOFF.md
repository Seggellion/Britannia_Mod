# Grain mill, malting and baking delivery

Current shallow closed-bag correction: [three individual sacks per block, migration and current gate results](flour-bags/shallow-stacks/QUALIFICATION.md). This supersedes earlier full-height closed-sack geometry; historical results below retain their original scope.

This records the original delivery at `bd6ec4ac`. Its click-start, manual-output and paused-job observations are historical. The owner's subsequent seven corrections and current qualification/integration status are recorded in [NATIVE_FIXES_STATUS.md](NATIVE_FIXES_STATUS.md).

All M0-M8 feature gates pass on NeoForge1.21.1/21.1.72, retaining version0.1.9, local Patch19 ancestry and saved identities. The custom-soil wheat marker identifies Britannia Wheat without replacing the vanilla item. Ten sheaves produce one20-portion flour bag and twenty successful loaves. Pitcher water is two bowl equivalents with retained2->1->0 contents. Malting uses the paid original water bowl,6000 rest ticks and1200 heated ticks; the shared one-item oven preserves exact exposure.

| Milestone | Result |
|---|---|
| M0 | Verified local Patch19 source/branches, owner wheat decision, baseline and raw assets |
| M1-M2 | Six grain harvest contracts, identities, portions, water and conservative migration |
| M3-M4 | Supplied-model2x3x3 mill, deed/axe controls,13 exact ten-item recipes,100 loaded ticks and saved escrow |
| M5-M7 | Conserved hand preparation, immutable rest, eight bread stages, shared oven and complete malting/grist |
| M8 | Compatibility, full loops, historical/physical/JVM persistence, actual native clients, bounded work and clean package |

Validation:4665 unit tests in579 suites,zero failures/errors,23 skips in the clean feature run;58 appliance/grain world checks;1390 broad integration checks; two2-test appliance lifecycle JVM phases;48 historical oven geometry/material/facing cases; actual complete twenty-loaf and ten-malt/grist timers; actual physical food/mill unload orders; normal dedicated clock/contents restart;20 real two-client native protocol checks. Expanded resource validation reports0 errors and6 inherited pitcher-handle warnings.

[Acceptance](ACCEPTANCE.md) and [execution record](IMPLEMENTATION_STATUS.md) retain actual scope, commands and failed attempts. [Operator checklist](OPERATOR_CHECKLIST.md), [portion compatibility](PORTION_DATA.md), and [native procedure](NATIVE_QUALIFICATION.md) cover adoption and reproduction. Native review records: [food models](evidence/m8-food-native-final/review.json) and [two native clients](evidence/m8-native-two-client-pass/review.json). The latter contains40 unchanged native frames and26 reviewed keyframes. Half-pitcher surface visibility is occluded from the held angle; numerical tooltips and actual native consumption are qualified. Native runs use development outputs; they are not a packaged-jar retail-launcher run.

Clean feature package identity is retained in [its audit](evidence/m8-clean-feature-package.json). Every one of2963 production class hashes and69 visual-resource hashes matches the qualified native runtime. Seven English action bars were shortened after small-window review; geometry/gameplay/help remained unchanged. Development fixtures are excluded from the deployable jar.

The final integration target is local `patch-19`. Its HEAD-bound `build/libs/britannia_mod-0.1.9-all.jar`, SHA256, clean embedded provenance, unit aggregate, native binding and feature inclusion are recorded in that worktree's generated `build/reports/grain-baking-delivery.json`. The preceding feature artifact is historical; the final delivery uses this new patch19 build. No remote push, publishing or deployment is part of this delivery. Patch18 remains untouched.


## Native-test correction handoff

The current owner controls and seven corrections are recorded in [NATIVE_FIXES_STATUS.md](NATIVE_FIXES_STATUS.md): protected structures, accurate ignition diagnostics, Kindling wording, tap-to-open oak view, six-tick recognition plus100 active milling ticks, exact incomplete refunds and automatic paid bag delivery. Original recipes, twenty-portion flour, two-portion pitchers, identities, model and0.1.9 remain unchanged. Current native evidence is under `evidence/native-fixes`; the earlier delivery above is historical.

The clean feature artifact at `af571ceed28392110f4d6e96382fdf8c48ed0c96` passes normal `clean build verifyDeployableJar artifactIdentity`. It matches all2979 native-qualified production classes and70 checked resources, bundles both runtime dependencies, excludes development fixtures and carries `git.dirty=false`. Its package evidence is in `evidence/native-fixes/feature-package`. Final integrated Patch19 HEAD, merge/ancestry checks, actual final JAR path/SHA256 and provenance are emitted in the verified Patch19 checkout's `build/reports/native-fixes-delivery.json`; this final-HEAD identity is generated outside tracked source to avoid changing the source HEAD by recording its own artifact hash. No remote push or deployment is part of the delivery.


## Flour sacks and Malted Barley Grits follow-up

The current owner request and live qualification ledger are [flour-bags/STATUS.md](flour-bags/STATUS.md). This adds explicit permanent opening, paid world placement/pickup in Adventure outside houses, matching horizontal/closed and upright/hollow 3D sacks, shared held/placed20-portion scooping, exact opaque recovery, and the preserved `grist_bag` identity displayed as Bag of Malted Barley Grits. It also isolates client/server press keys by object identity, preserving press guards in integrated games. Historical results and artifacts above remain historical. Current feature qualification passes4,676 units/582 suites (23 conditional skips),1498 world checks,30 directly reviewed native model frames,27 real two-client stages with54 original frames, and normal dedicated bag/food/water restart. Clean feature package49aa502b matches all2,989 native production classes and7,688 resources, bundles both runtime dependencies and excludes QA. The final integrated local Patch19 commit, merge/ancestry checks and actual final0.1.9 JAR path/SHA256 are recorded in that checkout's generated `build/reports/flour-bags-delivery.json`; use that final artifact. No remote push or deployment is part of this delivery.
