# Implementation decisions

## Geometry7 terrain rendering and lighting - 2026-10-27

Only explicit geometry7 supporting pieces admit local roof vertices up to y=2, using shared physical/baked bounds. Old versions retain y<=1. Cut-stone front faces span support-hosted and ordinary cells; host-cell AO and flat light created a rectangular seam. They now use flat diffuse shading with a native light minimum from the actual recessed face's physical cell. Cache identity includes sampled light. No emissive constant, per-frame stone renderer, texture replacement or dependency was added. The final native images and live quad values confirm the correction; rejected candidates remain preserved.

## Geometry7 short-content contract - 2026-10-27

The .75-block low elliptical vault takes priority over a full-height cube. Content/access stay ordinary unowned cells; their physical roof overhang belongs to the structural cells below. Native placement validates prospective outline/collision against the shell; oversized states are canceled without consumption. No food whitelist or cooking inventory. Geometry2-6 stays immutable; owners remove contents and confirm re-deed/replacement. Exterior, floor, lower firebox, fixed join, fuel and fireplace layouts stay fixed. See [low vault handoff](LOW_VAULT_HANDOFF.md).

## Confirmation and permissions correction — 2026-10-27

The shared Grabby axe warning now has an appliance action with read-only request, exact installation/dimension identity, server revalidation and exact-token dismissal. Appliance authority uses current server permission level 2 separately from creative economics: regular current owners need house-contained bodies and scoped exterior chimneys; a current admin creator can operate their own null-house or foreign-house installation. Native and package qualification is recorded in [the current handoff](CONFIRMATION_PERMISSIONS_HANDOFF.md), with the [authoritative request](CONFIRMATION_PERMISSIONS_REQUEST_20261027.txt) and [discovery baseline](CONFIRMATION_PERMISSIONS_DISCOVERY.md). Older milestone results below retain their historical scope and identities.


> **Fuel rule superseded on 2026-10-27.** The current rule is **2,400 active server ticks per kindling, ten full equivalents, 24,000 ticks total, stages 1–10 with one equivalent per stage**. The older five-minute/6,000-tick, four-unit or 64-unit instructions and results below are historical and do not govern current implementation. See [the fuel correction handoff](FUEL_CORRECTION_HANDOFF.md) and the [authoritative correction request](FUEL_CORRECTION_REQUEST_20261027.txt). This also supersedes the fuel prescriptions in the archived corrective/polish requests; their visual requirements remain applicable.


Current qualified polish: **P0–P3 complete within the recorded scope**. See [POLISH_HANDOFF.md](POLISH_HANDOFF.md), [POLISH_PROGRESS.md](POLISH_PROGRESS.md) and the [retained native evidence index](evidence/polish-final/index.json). Geometry4, the24,000-tick cap, distinct native fire motion and separate-client root/terminal agreement are qualified there. M0–M8/C0–C5 results below remain historical.

Historical corrective results (before P0–P3): **C0–C5 complete within the recorded qualified scope**. See [C5_HANDOFF.md](C5_HANDOFF.md) and [CORRECTIVE_ACCEPTANCE.md](CORRECTIVE_ACCEPTANCE.md). The checkpoint and one-block-shaft statements below remain historical; new placement uses geometry3. All qualification clients and the disposable dedicated server saved and exited normally. No push/deployment/live-world/version change.

The approved playbook adopts the previously unresolved fresh-air/fuel/removal/location defaults. Follow it over the historical discovery report.

## Dimension/cavity contract v1

Local +X is facing.clockwise (right); +Z is facing.opposite (into appliance); rotation is around anchor cell center. Root is local (0,0,0), above clicked support. Body width 3 blocks, local X cells -1..1. Fireplace depth 2, height 4; oven depth 3, height 4. Shaft begins at (0,4,1) and remains vertical. Hearth/root foundation is y=0. Fireplace reference elements: broad open recess, timber mantel, sloped shoulders. Oven: upper arched content chamber, supported shelf, separate lower firebox/grille.

Oven content cell (0,2,1) and access cell (0,2,0) are genuine world cells excluded from installation membership. Content support is the structural cell (0,1,1), whose top surface is y=2. Other body cells have only authored collision, not full invisible cubes. At final design/render review the dimensions may refine coherently; no previous 1.5x1x2 or 1x1x1 assumption applies.

Part encoding: index = y*(3*depth) + z*3 + (x+1), range 0..35. Root index=1. Geometry tooling generates per-cell boxes used by both models and Java collision. Four variant IDs: cobblestone_fireplace, sandstone_fireplace, cobblestone_oven, sandstone_oven. Public deed IDs append _deed. Non-root body block IDs append _part. Chimney block IDs: cobblestone_chimney, sandstone_chimney. Body properties part (0..35), facing, visual (empty/loaded/lit). Chimney properties facing, section (shaft/cap/flat/slope), smoking. Oven fuel display cell is (0,1,0); fireplace fuel display cell is (0,1,0). Fire geometry must remain outside oven content/access cells.

Native baked JSON plus atlas fire, real per-cell meshes; no GeckoLib expansion or cooking. Existing sandstone path chosen by asset source manifest. Root BE only, lightweight parts; per-dimension SavedData membership/restoration; explicit C2S intent transaction outside native item-use snapshot wrapper.

## Visual refinement and wood policy

Asset preview caught floating fireplace logs if all wood were rendered in y=1. Fireplace wood now sits on its quarter-block hearth in root part1; flame meshes span appropriate y0/y1 fragments with matching UVs. Oven wood remains lower firebox y1, below the real chamber shelf. This refines visual placement without changing membership/cavity/part encoding.

Kindling tag includes minecraft:logs_that_burn and the registered weighted_wood_item. Weighted wood accepts recognized ordinary/fruit/bamboo wood types, rejects unknown/crimson/warped types; one item creates one kindling regardless of stored weight (no new economy conversion). Vanilla Nether stems are excluded by logs_that_burn. Air-only main-axe/off-wood gesture leaves world logs/stripping alone.

Collar/cap envelopes authorize neighboring columns; collars include y±1 cells because real overlapping skirts can cross a mesh-cell boundary. Full-cube shaft remains one block wide. Root remains sole combustion ticker; a 100-tick terminal safety callback verifies attribution and clears stale smoke if controller/journal is unavailable, with no segment ticker/column scan.

## Pause and recovery semantics

Unloaded/dirty/invalid flues stop actual ignition and preserve queued kindling plus partial current ticks. Flint and steel resumes the partial unit after a successful loaded-route revalidation; no offline catch-up or free replacement unit. Unloaded restoration cells refuse teardown without being classified as damaged. Unexpected replacements classify damage and never issue a deed; journal and rejected/corrupt payload data remain retained. Unknown schemas quarantine new placement/operation and house re-deeding; orphan root visuals and terminal callbacks fail closed without deleting blocks.

Placement initializes the root identity immediately after its own staged write, before later cells. The pure executor sequences each write, three verification boundaries, one aggregate veto and neighbor callbacks; only the live adapter commits/consumes. Rollback inspects attempted cells and can restore an exact pending root whose BE/UUID creation failed, while preserving another controller UUID or unrelated state.

Schema1 decoding is strict about NBT field types and the full geometry/variant/material contract. Malformed top-level containers retain the whole document; malformed rows remain rejected raw entries. A saved record cannot turn cobblestone into a sandstone deed or reserve a cavity cell. Missing/malformed controller identity or fuel stops effects and operation without speculative refunds.

Teardown verifies every attempted restoration and every reinstated cell before returning to COMMITTED. Economic payout is a whole batch: use inventory only when the entire batch fits, otherwise stage controlled owner-position drops; canceled spawning discards the partial batch and triggers conservative installation rollback. Journal removal follows successful delivery. Creative receives no extra deed/kindling payout. Housing policy supplies no implicit operator ownership exception, so only current owner or explicit creative fixture behavior operates appliances.

## Oven width correction, 26 October

The user explicitly resumed after an unintended Escape notification and requested a wider cake chamber. Geometry contract v2 doubles the upper clear mouth/chamber width from one to two blocks with half-block outer jambs and a wider arch. The 3x3x4 oven envelope, real center content/access cells, shelf, shaft and membership indices remain fixed; schema1 originals therefore load without relocating or losing content. Wider native captures supersede the narrow-oven images.

Native cake placement also exposed an invalidation error: the watched sky column began at root height and included the genuine oven content cell. Column invalidation now begins at the shaft start (root plus body height); real structural cells remain watched separately. Lit-content tests cover cake, flower pot and normal full/flat blocks. This correction preserves independent content placement and combustion.

## Corrective project C0–C5 (2026-10-26)
The user's corrective request is preserved byte-for-byte in CORRECTIVE_REQUEST_20261026.txt. CORRECTIVE_CONTRACT.md defines geometry3, generated material provenance, fuel levels and legacy compatibility. Earlier results below are historical baseline evidence. New C1–C5 native/integration checks remain open until recorded explicitly; old wire, late-join, exposed upslope and native boundary gaps remain open.

## Final corrective qualification, runtime 46206daa

Both materials/kinds have mapped generated masonry, quiet baking floors and equal two-block oven openings; fireplaces have real half-block projecting hearths. New shafts are physical1.5-square with negative quarter-block bounds, retained approved wall contacts and exact composites. Legacy membership stays unchanged until owner removal/replacement.

All96 native facing/wall/boundary views and12 exposed roof/interior/exterior joins were reviewed. All320 native loop frames were inspected in order: actual fireplace band4 spans329ticks and oven10 spans347ticks, with64 distinct source frames in each resolved strip. All/Decreased/Minimal samples passed bounded production counters. The same live dedicated fireplace has native1→5→10 stoking images; the independent15-action client packet sequence passes.

Actual owner removal restored all four legacy installations, followed by validated geometry3 replacement and a real DedicatedServer stop/new-JVM restart. Four UUIDs/memberships, nine queued kindling each and paused5917/5935/5932/5908ticks were preserved exactly. A separate fresh guest identity joined after owner departure and observed all four sustained exterior plumes; server root/terminal identities match. This is spectator observation, not guest-use qualification.

Full normal build at5916270e:4,577tests,0failures/errors,23skips. Qualified package at46206daa:37,414,366bytes, SHA256998b04c03bfe98e5df7eccc13e44aedc2093f42b4bd62b31df32fa1d09bebd3f; production sources/resources unchanged. Evidence summaries are in evidence/corrective-final/. The final handoff distinguishes automated/native claims and retains the tight-villa refusal, partly occluded west interior views, sampled boundary coverage, whole-scene performance scope and ordered-frame rather than continuous-playback review. Cooking remains deferred.


## Oven dome and join, geometry6 � 2026-10-27

The user retains the two-block external width and existing 1.25-block clear opening. Preserve exterior crown y=2.25 and floor y=1, while lowering the inner crown from 2.125 to 2.046875 and increasing crown masonry from .125 to .203125 across the full depth. The full central ordinary-block content volume remains clear; a 20% reduction would violate that requirement. Replace the floating flat neck underside with a facet-following lower boundary and 1/256 hidden overlap, without adding a flange or shifting the 1.5-square chimney. Save as geometry6; versions2-5 remain immutable, with owner content removal and confirmed re-deed/replacement for the new geometry. See OVEN_DOME_JOIN_HANDOFF.md for verification and native limits.

Native geometry6 acceptance: 42 original frames directly inspected after rejecting/refining the first candidate. Preserve matched geometry5/6 originals and per-frame review; capture success alone is not aesthetic acceptance. Native development production-byte linkage remains separate from packaged launcher qualification. See the completed dome/join handoff.
