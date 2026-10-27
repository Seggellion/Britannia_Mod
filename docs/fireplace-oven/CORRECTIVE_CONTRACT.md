# Corrective contract C0, 26 October 2026

> **Fuel rule superseded on 2026-10-27.** The current rule is **2,400 active server ticks per tinder, ten full equivalents, 24,000 ticks total, stages 1–10 with one equivalent per stage**. The older five-minute/6,000-tick, four-unit or 64-unit instructions and results below are historical and do not govern current implementation. See [the fuel correction handoff](FUEL_CORRECTION_HANDOFF.md) and the [authoritative correction request](FUEL_CORRECTION_REQUEST_20261027.txt). This also supersedes the fuel prescriptions in the archived corrective/polish requests; their visual requirements remain applicable.


Current corrective results: **C0–C5 complete within the recorded qualified scope**. See [C5_HANDOFF.md](C5_HANDOFF.md) and [CORRECTIVE_ACCEPTANCE.md](CORRECTIVE_ACCEPTANCE.md). The checkpoint and one-block-shaft statements below remain historical; new placement uses geometry3. All qualification clients and the disposable dedicated server saved and exited normally. No push/deployment/live-world/version change.

Authority: user request attachment64287922-1aec-4fba-bb59-ba5b00938c79/Pasted text.txt, SHA256 `46a0a33170961af49851e7be31e4c17ddf5960e2d5cdbb90716b00a145a9f1c2`. This supersedes conflicting v1.0 playbook dimensions, material and terminal defaults; the approved playbook SHA256 remains `9b203fe4ca059ea39cef7a865263e0ad1e21739f23f5b2d749515a1ae344d902` unchanged.

Verified baseline: explicit worktree tmp/medallion-patch19-port, branch patch-19, HEAD4a4ec256b8df05373ec1244c0070a3254814264b, initially clean. Main checkout is still Patch18 and is not the implementation destination. No reset. Minecraft1.21.1/NeoForge21.1.72/JDK21/GeckoLib4.6.6 and0.1.8c remain unchanged. Historical4542 tests/18GameTests/95 captures are baseline evidence only. Client wire, late join, exposed upslope and native boundary rows remain open.

## Inspected inputs

Both approved originals were directly viewed: references/fireplace.png (e73417cc...f70782), references/oven.png (96126bda...055eb6), with full hashes in references/manifest.json. Fireplace reference has a substantial projecting stone hearth, fitted angular masonry, recessed open firebox, timber mantel and tapered shoulders. Oven has distinct lower combustion and upper arched content chambers, a substantial separating stone floor and a broad base. Reference images guide materials/form, not binding dimensions.

Directly viewed current native051-cobblestone_oven-content-cake-close.png, SHA256025d486978d25848859f7d1b0c9dd6a1198f5932512a5e70d772b8903937ab0b. Its upper chamber is2 clear blocks wide, lower firebox1; repeated shallow arch courses, coarse rounded stones and tiny concentrated lower flame are current defects. It does not show the outlet or smoke. Existing64px custom_sandstone_brick_0.png was also directly viewed as material/palette input.

Four built-in image_gen calls have generated actual flat albedo sources, using approved originals and native051 every time and existing sandstone additionally for the sandstone pair. Full prompts, inputs, hashes and output hints are retained under content/appliances/corrective/materials. Runtime64/128 candidates are deterministic preparations of retained generated pixels; provisional128 selection retains fitted-stone detail. Native mapping/selection is still required. No shared world texture is overwritten.

## Physical geometry3

- Coordinate transform remains root front-center base, local+X=facing.clockwise, local+Z=facing.opposite, rotated about the root cell center. Existing actual content(0,2,1), access(0,2,0), support-topY2 remain independent normal world content.
- Oven body stays3w x3d x4h. Both upper and lower clear opening widths are2 blocks, X=-.5..1.5. Upper guaranteed AABB remains(-.5,2,0)..(1.5,3,2); lower clear combustion volume is X=-.5..1.5,Y=.375..1.875,Z=0..2.5, except real narrow grille bars at the front. Side jambs remain.375/.5-block masonry, separating floor Y1.875..2 has a full support face. Wood/fire are confined below it.
- Replace the twelve one-model-unit arch terraces with a small continuous faceted elliptical vault (inner half-width1, rise.65 above springY3; outer half-width1.5,rise.9). Actual polygon faces/UVs will be clipped per occupied cell; collision uses a bounded conservative voxel approximation outside the retained guaranteed cavity. Omit buried/copied faces rather than painting dark strips away. Native comparison is the gate.
- Fireplace keeps its3w x2d x4h main body. Add a real front stone hearth: X=-1..2,Z=-.5..0,Y=0...25, with restrained1/16-block edge bevel. Support is checked beneath every projected fragment; no floor replacement. The expanded upper neck matches the centered1.5-wide shaft and can extend toZ2.25, adding owned quarter-depth fragments across Y2..4 or retaining approved full masonry where completely occluded. Only these rear-extension cells may composite approved dry roof/floor contacts; unrelated plaster walls are refused.
- New square shaft outer X/Z=-.25..1.25 relative to its anchor(0,4,1), width/depth1.5. The open throat is centered, with wall thickness.375 and inner interval.125...875. Terminal walls all end atY1, with no overhanging flange/lid/crown/rear panel. Smoke origin is(.5,1.02,.5). Retain the body hood bevel and roof-overlap transition.
- Every exposed AIR overhang is an actual occupied cell fragment, clipped to that cell for mesh/selection/collision. New fragments have non-ticking data only where needed to describe composite pieces; the root remains the only server combustion ticker. No huge root chimney mesh, invisible full-cube edge blockers or global collision mixin.
- An approved full-collision masonry neighbor can remain completely unchanged: its solid volume already occludes/supplies collision for the intersecting quarter-fragment. Retained contacts are separately authorized, recorded, watched and claimed against overlap, but are not teardown membership. Partial floors/roofs needing additional occupied volume use an owned composite retaining their original visible shape/recognized BottomTexture plus the clipped masonry; every changed cell is authorized and journaled. No blanket3x3 wall deletion.
- Unknown inventories, unrecognized BEs, fluids, protected/perimeter blocks, foreign claims and unrelated multiblocks fail preflight even in retained contact space. Later changed contacts/parts fail reconciliation and preserve the unrelated edit; no speculative payout.
- Inspect the full9-column horizontal footprint for outdoor clearance/highest obstruction; retain64 central vertical chimney levels and512 inspected vertical levels, with an explicit bounded actual read count. Cap/outlet is highest supported obstruction+2 with ten clear levels above. Profile alignment follows the actual roof plane, not merely the higher neighboring obstruction. Expanded validation budgets/cell bounds must be measured and documented, not left at old128-cell assumptions.

## Compatibility

Journal rows without Geometry are geometry2: their exact existing one-block shaft/body footprint remains authoritative. Geometry3 is explicit on new placements. No expansion or neighbor replacement occurs on chunk load. Owner re-deeding/replacement upgrades to geometry3. Preserve a separate geometry2 model/collision path, including its known oven clear chamber. New fire level derives from existing fuel for either version; never grant fuel or force level5. Legacy terminal ornament is safely reduced to an open straight one-block annulus (a shrink, no footprint expansion); hood/roof transition and recorded claims stay intact. Strict unknown-version/invalid descriptor quarantine and original-state/payload restoration remain.

## Fire, heat and smoke

Authoritative queued tinder/current remaining ticks/ignited retain6000 active ticks/unit and64 total units. Effective units=queued+current/6000; target=min(10,effective) only when actually ignited; level=ceil(target), active min1 until exact exhaustion, otherwise0. Reserve above ten holds10 longer. Read-only heatOutput01=target/10 is a future seam, not temperature/cooking.

Client fire predicts only visual fractional decay from synchronized fuel/time and smooths by at most.04 intensity units/client tick. Cold/invalid/exhausted clears immediately. Kind-specific safe envelopes, graded wood/char/coals, old fireplace volume as5/10, stronger10 and ember1 will be rendered at the root with explicit body bounds; no masonry fullbright or static empty logs. Existing64 distinct original frames remain the baseline, with phase/depth improvements subject to native loops.

Compact root/terminal updates occur on stoking/ignition/extinction and discrete band changes, not particle ticks. Terminal-local client emission is independent of root visibility, with a bounded loaded-terminal index and particle budget/distance/settings behavior. Initial fireplace particles/sec levels1..10: .4,.9,1.6,2.6,4,5.2,6.4,7.6,8.8,10; ovens x.75. This table is provisional until native1/5/10 observation. No server particle broadcasts.

## Corrective gates

| Gate | Current state |
| --- | --- |
| C0 baseline/contracts | Verified baseline/references; this contract adopted; source inspection continues for implementation seams |
| C1 representative native slice | Generated material sources ready; geometry/runtime mapping/native1/5/10 not yet run |
| C2 expanded physical/protection/legacy | Planned, no corrected placement pass claimed |
| C3 fire-level/smoke | Pure heat math24/24 isolated checks including existing fuel; runtime/native tuning not yet run |
| C4 all variants/regressions | Not run for corrections |
| C5 acceptance/handoff | Open; old/native open rows are not copied as passes |

Builds/classpath writes and native clients remain serialized; use disposable worlds only, bounded capture attempts, local commits, no harness by default, no push/deploy/backend/live-world/version change.

## Integrated pre-native checkpoint

Focused integrated JUnit94/94 and registered Minecraft GameTests22/22 pass in build-appliance-corrective-gametest.log. Initial failures were retained in three separate logs: dynamic BE collision cache, Minecraft cake legacy-solid flag, roof-plane selection and the genuinely too-tight old villa slope bay. A dedicated baking-floor block carries the cake-support flag only at local(0,1,1), with the same real thin collision; no generic quarter fragment becomes a full cube. The actual shipped villa flat bay accepts/restores; the old slope bay safely refuses because the expanded hood reaches plaster_wall_blank_half at local(8,6,11), outside the finite adapter policy. Legacy recorded installations remain loadable without expansion.

Source low_roof unions at rootY4 merge body plus roof transition before cell splitting, avoiding overlapping faces; the guaranteed upper oven cavity stays clear.735 known pieces/6629 quads/4914 collision boxes, max55 boxes per piece. The controller renders actual stored root-piece identity; fragments are dynamic shapes with non-ticking BEs. Authoritative state and recognized underlay are strictly journaled. Terminal synchronization checks exact UUID/descriptor; malformed retained lists/fields quarantine and preserve raw records.

Placement scans at most512 vertical levels times9 columns (4608 column reads), keeps64 vertical shaft levels and1024 total changed+retained cells. Validation is bounded at8192 estimated reads/job and65536/global tick, with actual reads recorded. Current smoke table remains provisional until native observation. Index bounds4096 terminals,64 particle-creation attempts/client tick. New emissions stop immediately on cold/invalid state; already emitted vanilla particles dissipate naturally.

C1–C5 native and further integrated qualification remain open. No generated contact sheet or automated pass substitutes for native observations.

## Final corrective qualification, runtime 46206daa

Both materials/kinds have mapped generated masonry, quiet baking floors and equal two-block oven openings; fireplaces have real half-block projecting hearths. New shafts are physical1.5-square with negative quarter-block bounds, retained approved wall contacts and exact composites. Legacy membership stays unchanged until owner removal/replacement.

All96 native facing/wall/boundary views and12 exposed roof/interior/exterior joins were reviewed. All320 native loop frames were inspected in order: actual fireplace band4 spans329ticks and oven10 spans347ticks, with64 distinct source frames in each resolved strip. All/Decreased/Minimal samples passed bounded production counters. The same live dedicated fireplace has native1→5→10 stoking images; the independent15-action client packet sequence passes.

Actual owner removal restored all four legacy installations, followed by validated geometry3 replacement and a real DedicatedServer stop/new-JVM restart. Four UUIDs/memberships, nine queued tinder each and paused5917/5935/5932/5908ticks were preserved exactly. A separate fresh guest identity joined after owner departure and observed all four sustained exterior plumes; server root/terminal identities match. This is spectator observation, not guest-use qualification.

Full normal build at5916270e:4,577tests,0failures/errors,23skips. Qualified package at46206daa:37,414,366bytes, SHA256998b04c03bfe98e5df7eccc13e44aedc2093f42b4bd62b31df32fa1d09bebd3f; production sources/resources unchanged. Evidence summaries are in evidence/corrective-final/. The final handoff distinguishes automated/native claims and retains the tight-villa refusal, partly occluded west interior views, sampled boundary coverage, whole-scene performance scope and ordered-frame rather than continuous-playback review. Cooking remains deferred.
