# Implementation decisions

The approved playbook adopts the previously unresolved fresh-air/fuel/removal/location defaults. Follow it over the historical discovery report.

## Dimension/cavity contract v1

Local +X is facing.clockwise (right); +Z is facing.opposite (into appliance); rotation is around anchor cell center. Root is local (0,0,0), above clicked support. Body width 3 blocks, local X cells -1..1. Fireplace depth 2, height 4; oven depth 3, height 4. Shaft begins at (0,4,1) and remains vertical. Hearth/root foundation is y=0. Fireplace reference elements: broad open recess, timber mantel, sloped shoulders. Oven: upper arched content chamber, supported shelf, separate lower firebox/grille.

Oven content cell (0,2,1) and access cell (0,2,0) are genuine world cells excluded from installation membership. Content support is the structural cell (0,1,1), whose top surface is y=2. Other body cells have only authored collision, not full invisible cubes. At final design/render review the dimensions may refine coherently; no previous 1.5x1x2 or 1x1x1 assumption applies.

Part encoding: index = y*(3*depth) + z*3 + (x+1), range 0..35. Root index=1. Geometry tooling generates per-cell boxes used by both models and Java collision. Four variant IDs: cobblestone_fireplace, sandstone_fireplace, cobblestone_oven, sandstone_oven. Public deed IDs append _deed. Non-root body block IDs append _part. Chimney block IDs: cobblestone_chimney, sandstone_chimney. Body properties part (0..35), facing, visual (empty/loaded/lit). Chimney properties facing, section (shaft/cap/flat/slope), smoking. Oven fuel display cell is (0,1,0); fireplace fuel display cell is (0,1,0). Fire geometry must remain outside oven content/access cells.

Native baked JSON plus atlas fire, real per-cell meshes; no GeckoLib expansion or cooking. Existing sandstone path chosen by asset source manifest. Root BE only, lightweight parts; per-dimension SavedData membership/restoration; explicit C2S intent transaction outside native item-use snapshot wrapper.

## Visual refinement and wood policy

Asset preview caught floating fireplace logs if all wood were rendered in y=1. Fireplace wood now sits on its quarter-block hearth in root part1; flame meshes span appropriate y0/y1 fragments with matching UVs. Oven wood remains lower firebox y1, below the real chamber shelf. This refines visual placement without changing membership/cavity/part encoding.

Tinder tag includes minecraft:logs_that_burn and the registered weighted_wood_item. Weighted wood accepts recognized ordinary/fruit/bamboo wood types, rejects unknown/crimson/warped types; one item creates one tinder regardless of stored weight (no new economy conversion). Vanilla Nether stems are excluded by logs_that_burn. Air-only main-axe/off-wood gesture leaves world logs/stripping alone.

Collar/cap envelopes authorize neighboring columns; collars include y±1 cells because real overlapping skirts can cross a mesh-cell boundary. Full-cube shaft remains one block wide. Root remains sole combustion ticker; a 100-tick terminal safety callback verifies attribution and clears stale smoke if controller/journal is unavailable, with no segment ticker/column scan.
