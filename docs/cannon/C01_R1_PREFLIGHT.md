# C01-R1 preflight and measured correction

Target actual `tmp/medallion-patch19-port`, **patch-19**, clean accepted starting HEAD `ef1f3bb0d237d84fa752c446a4afb5a4749ea281`, version **0.1.9**. Read repository AGENTS.md and C01/C04–C07 reports. The outer Patch 18 checkout is not part of the task. No C08, push or deployment.

All **42 C07 source seals**, **667 C07 evidence seals**, seven C01 art hashes and both accepted JARs matched before geometry edits. Original packages are copied under `build/cannon-c01-r1/c07-package`. The **2,372-file** C07 source archive SHA-256 is `604bd6bff2440f7a766f9cbfe3fb22629e413d464fa13dbc8ca767e17f628991`. `build/cannon-c01-r1/start.json` records the full baseline. Original C01 art/native exports/audits are copied byte-for-byte under `content/cannon/revisions/c01-baseline`, with their original-path hashes. Historical manifests and reports will not be rewritten to claim the revision was always present.

Read all three supplied blueprints and modeling Markdown at `C:/projects/cannon`, and inspected their actual image pixels. The corrected front view and side view both show barrel centerline approximately level with wheel top. The latest explicit C01-R1 height requirement takes precedence over C01's earlier accepted high-carriage interpretation and the modeling Markdown's original stage-only scope. The user identified the defect screenshot as an earlier Codex-generated capture in this conversation; matching original C01 side/isometric native captures are present in `docs/cannon/evidence/native` and are used as the unchanged before views. No original UO art is extracted.

## Original actual coordinates

Measurements use transformed vertices of the source cuboids, not screenshot estimates. Y is above the model origin; 16 model units equal one block. The wheels' small ground gap is preserved. Height extent differs from top Y by that 0.02-unit gap.

| Quantity | Original model units | Original blocks |
| --- | ---: | ---: |
| Wheel diameter | 19.96 | 1.24750 |
| Wheel radius | 9.98 | 0.62375 |
| Wheel axle center Y | 10.00 | 0.62500 |
| Wheel uppermost Y | 19.98 | 1.24875 |
| Neutral barrel centerline / trunnion Y | 26.00 | 1.62500 |
| Cheek body bottom / top Y | 13.50 / 26.30 | 0.84375 / 1.64375 |
| Cheek body height | 12.80 | 0.80000 |
| Wooden shoulder top Y | 27.00 | 1.68750 |
| Bearing cap top Y | 27.65 | 1.728125 |
| Complete model top Y | 31.00 | 1.93750 |
| Complete height extent | 30.98 | 1.93625 |
| Overall length | 79.80 | 4.98750 |
| Overall width | 31.82 | 1.98875 |
| Barrel centerline minus wheel top | **6.02** | **0.37625** |

## Authorized implementation

Translate the complete barrel/trunnions/vent/sockets down six model pixels, preserving every size, X/Z coordinate, face UV and detail. Pitch/muzzle Y becomes **20**, leaving **0.02 pixels / 0.00125 blocks** above wheel top. Keep yaw pivot `[0,12,-7]`, facing transform, root, footprint, 36-cell reservation, supports and all game rules. Preserve all wheels, axle, lower bed, crossmembers and trails exactly.

Reduce cheek bodies to Y 13.5–17.5 (four pixels tall, a **68.75% reduction**), retain a localized raised shoulder at each bearing, lower caps, and resize/reposition reinforcement/bolts through the existing material/UV factory. Shorten the upper saddle bridge to leave a descending-breech channel. The first full sweep exposed real interference with the rear arc of the upper traverse bearing from approximately 19°; the next revision makes this upper bearing horseshoe-shaped while retaining its height, radius, sixteen iron pads, and unchanged lower chassis. This necessary carriage correction is documented rather than weakening intersection tests or reducing elevation.

The new revision keeps 16 bones / 505 cubes. Regenerate editable source, actual Blockbench GeckoLib export, neutral/pose collision sources and a separately versioned manifest. Dedicated/complete unit gates, all 96 existing C02–C07 server cases, new geometry/aim/firing regressions, native four-facing views, independently measured drawn muzzle/pivot transforms, actual fired projectiles, C07 behavior and normal restart are required. Preserve failed attempts and all original evidence. Blockbench inspection/export uses the computer-use skill; local file generation and test commands use the existing development tooling.
