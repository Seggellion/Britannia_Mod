Historical C0–C5 handoff: the later P0–P3 polish supersedes its geometry/fuel/fire defaults. Current results and package identity are in [POLISH_HANDOFF.md](POLISH_HANDOFF.md). Original C5 measurements, test counts and artifact hashes below are preserved.

> **Fuel rule superseded on 2026-10-27.** The current rule is **2,400 active server ticks per tinder, ten full equivalents, 24,000 ticks total, stages 1–10 with one equivalent per stage**. The older five-minute/6,000-tick, four-unit or 64-unit instructions and results below are historical and do not govern current implementation. See [the fuel correction handoff](FUEL_CORRECTION_HANDOFF.md) and the [authoritative correction request](FUEL_CORRECTION_REQUEST_20261027.txt). This also supersedes the fuel prescriptions in the archived corrective/polish requests; their visual requirements remain applicable.


# Corrective fireplace/oven handoff

Implementation/runtime source: `46206daa9be82de6b7e14d9596821c66de7df6d5` on `patch-19`; production geometry/fire/material changes last changed at `5916270e15b2081e9b77b64982648abd8999bebf`. Later qualification and handoff documentation are separate from that immutable runtime identity. Mod version remains `0.1.8c`. Everything is local; nothing was pushed, published, deployed, merged or applied to a live world. Cooking and temperature remain deferred.

C0–C5 are complete within the recorded qualified scope. Local commits: `61ed0279` contracts; `aed1d849` corrected geometry/heat/generated materials; `b203a1dd` ember/high-fire refinement; `61c520d5` controls/emission qualification; `23ff2f5d` Adventure client deed intent; `5916270e` refined coals and wall/boundary fixtures; `46206daa` native-loop allocation repair and scoped evidence. This handoff is a separate documentation/evidence commit. Exact automation/native distinctions remain in the acceptance matrix.

## Seven corrections

| Request | Delivered behavior |
| --- | --- |
| A: equal oven openings | Both materials retain a 3×3×4 body. Upper and lower clear widths are **2 blocks**, local X −0.5…1.5. Guaranteed upper content volume is (−0.5,2,0)…(1.5,3,2). The lower chamber is Y 0.375…1.875 and Z 0…2.5, apart from its real front grille. It has partial collision rather than an invisible full cube. Actual cake and flower-pot blocks place on the independent thin floor at Y 1.875…2. |
| B: generated materials and floor | Four actual reference-guided image-generation calls used both approved original images and current native image 051; sandstone calls additionally used the existing sandstone palette. Appliance-specific runtime textures use the retained generated pixels. Sandstone is distinct warm fitted masonry. The quiet baking floor has its own texture/UVs. Shared world textures are unchanged. A continuous faceted arch replaces repeated terraces; geometry checks find no positive coplanar overlap. |
| C: projecting hearth | Both fireplaces retain their 3×2×4 main body. Their real hearth is **3 wide × 0.5 forward × 0.25 thick**, X −1…2, Z −0.5…0, with a 1/16-block edge bevel. Support, authorization, occupied fragments, selection/collision and restoration include it in all facings. |
| D: fire levels | Server fuel remains authoritative: 6,000 active ticks per unit, capacity 64. Effective fuel is queued units plus current ticks/6,000; target is clamped to 10 and active discrete level is its ceiling. Fuel above ten extends the level-10 reserve. Cold loaded wood remains visible; exact exhaustion clears combustion. Graded wood, char, irregular flattened coals and volumetric flame tongues use separate safe envelopes for each appliance. Compact fuel/time synchronization drives bounded client smoothing. `fireLevel()` and `heatOutput01()` expose future heat state without cooking. |
| E: stronger smoke | Only the exact synchronized terminal emits. Density, size, rise and spread increase with fuel level, with oven rate ×0.75. Client index ≤4,096, attempts ≤64/tick, settings/distance reduction, no per-tick server particle broadcasts or root lookup. Already emitted vanilla particles dissipate after new emission stops. Native progression, neighboring chimneys and all three particle settings were measured. |
| F: open straight outlet | Above the retained hood and roof transition, the shaft continues straight into a hollow terminal. All terminal walls end at the same height. No top shelf, cap, crown or projecting flange remains. |
| G: physical expanded shaft | New shaft outer X/Z is **−0.25…1.25 relative to its anchor**, a **1.5×1.5** square. Wall thickness is 0.375 and throat interval 0.125…0.875. Local +X is facing.clockwise and +Z is facing.opposite, rotated around the root-cell center; shaft anchor is local (0,4,1). Each exposed overhang is an actual clipped neighboring-cell fragment. Approved solid masonry contacts remain unchanged; supported partial roof/floor contacts use exact journaled composites. Unknown inventories, foreign/protected claims and unrelated structures refuse placement. |

At level 10, fireplace flame bounds are 1.8 wide ×1.3 deep ×1.25 high, base Y 0.295, contained in the chamber below Y 1.625. Oven bounds are 1.8×2.08×1.32, base Y 0.42, contained below the separating floor at Y 1.875. Level-5 dimensions remain the previous visual benchmark: fireplace 0.75×0.65×1.1, oven 0.85×0.90×0.72. Cold/invalid/exhausted emits no flame or glow.

## Materials and reproducibility

Full prompts, inputs, generation metadata and retained source pixels: `content/appliances/corrective/materials/{README.md,authoring.json,prompts,inputs,source}`. All four calls reference both originals and native 051. Deterministic material preparation verifies 26 outputs unchanged; the selected runtime resolution is 128 pixels, with deliberate sandstone repetition to match physical stone scale. Native empty-floor and occupied images were both inspected.

| Input or geometry | SHA256 |
| --- | --- |
| Current native 051 | `025d486978d25848859f7d1b0c9dd6a1198f5932512a5e70d772b8903937ab0b` |
| Corrected geometry authoring source | `94b95605ae12fc2971a7bb9cbc2fec8fa459ab3bc08d837cda958728be36ecb9` |
| Packaged geometry | `15ef2cffc1f154694804465e8d7409e2cc9c1f287efc56bc60b2d0e06c5f432a` |
| Legacy generated resource manifest | `10f16fba52399a2f5a3bb19f4ef5d95d145e313f4cee34f3859818b2e76578a7` |
| Corrective generated resource manifest | `ade6389b8eafef448d127e70eb8f0ae61819d79ab9c3631f080582f0cf1fe534` |

Exact approved-reference and sandstone-input hashes are retained in material `derived/conversion.json`; per-call inputs/prompts are in `authoring.json`. These records retain their generation-time pending status; later native acceptance is recorded here. Source images are retained in the repository. Geometry has 735 known pieces, 6,629 quads and 4,914 collision boxes, at most 55 per piece. All 10,137 coplanar pairs were checked with zero positive overlap; clipped cells and UV ranges are validated.

## Fire and smoke tuning

Client visual intensity changes by at most 0.04 units per tick; cold or exhausted clears immediately. Light levels for fire levels 0…10 are 0,3,5,7,9,11,12,13,14,15,15. Ambient sound is bounded by the same state. These are visual/gameplay outputs, not a temperature simulation.

| Fire level | Fireplace particles/sec | Oven particles/sec | Particle scale | Rise | Spread | Variation |
| --- | --- | --- | --- | --- | --- | --- |
| 1 | 0.4 | 0.3 | 0.55 | 0.018 | 0.035 | 0.10 |
| 2 | 0.9 | 0.675 | 0.64 | 0.021 | 0.045 | 0.12 |
| 3 | 1.6 | 1.2 | 0.73 | 0.024 | 0.055 | 0.14 |
| 4 | 2.6 | 1.95 | 0.84 | 0.028 | 0.065 | 0.16 |
| 5 | 4.0 | 3.0 | 0.95 | 0.032 | 0.075 | 0.18 |
| 6 | 5.2 | 3.9 | 1.04 | 0.036 | 0.085 | 0.19 |
| 7 | 6.4 | 4.8 | 1.13 | 0.040 | 0.095 | 0.20 |
| 8 | 7.6 | 5.7 | 1.22 | 0.044 | 0.105 | 0.22 |
| 9 | 8.8 | 6.6 | 1.31 | 0.048 | 0.120 | 0.24 |
| 10 | 10.0 | 7.5 | 1.40 | 0.052 | 0.140 | 0.25 |

Native 1/5/10 observations retained this table. Settings multipliers are All 1, Decreased 0.5, Minimal 0.15; distance limits are 128/96/48 blocks, with a further half-rate at distance. Three native 200-tick samples at the same exterior camera had two burning terminals and two cold terminals, four checks/tick maximum. All/Decreased/Minimal recorded 81/40/6 creation attempts, maxima 2/2/1 per tick, mean reported render FPS 59.30/59.37/59.40 at a 60 FPS limit. Global native particle maxima were 49/42/41. These are whole-scene counters, not isolated emitter CPU or a universal hardware performance claim. Each temporary particle option restored to All. Raw samples and `build/appliance-corrective-native-review/smoke-summary.json` retain exact levels and synchronization identities.

## Verification and native evidence

The full normal build on production source `5916270e` passed **4,577 tests, zero failures/errors, 23 skips, 556 suites**, plus deployable-package validation. The 94 focused checks and 22 required GameTests passed. Separate corrected lifecycle JVMs passed four-variant fuel, current-owner, exact restoration and repeated-payout checks; the write invocation also passed 84 common focused tests. The actual emitter recording-consumer probe passed 44 cases. These isolated checks do not claim native rendering.

The actual 100-loaded/25-lit performance GameTest passed: 7,850 owned cells; journal increase 1,744,386 bytes; placement p95 33.8506 ms; revalidation p95 0.1158 ms/max 718 actual reads; whole-level active p95 14.5073 ms over 300 ticks. The embedded connection saw zero owned block/BE updates during steady fire, with positive ignition/extinction updates. It is a bounded short-column test, not a client graphics benchmark. Planning is capped at 4,608 column reads, 64 shaft levels and 1,024 changed+retained cells; validation caps are 8,192 estimated reads/job and 65,536/global tick.

| Evidence | Actual observed scope |
| --- | --- |
| `appliance-corrective2-20261027T002054Z-28a101ed` | 58 native 1920×1080 views, both kinds/materials, empty/cold/1/5/10, open outlets, cake/pot/empty floors, off/restoration. All five sheets reviewed; key sandstone/content views individually inspected. Coal regularity discovered here was subsequently corrected. |
| `appliance-wire-485ecf2b-14f2-4465-a7c4-9a86e8cda12e.json` | All 15 real LocalPlayer.pick/MultiPlayerGameMode.useItemOn client packet actions passed in Adventure: deed, tinder, flint, nine live stokes through 10, shifted-empty extinction, reignition, supported project axe. Server acknowledgements verify item/durability conservation. Zero differences over the 390-cell restoration sample. Native client packet path, not an OS-mouse or dedicated-guest interaction claim. |
| `appliance-corrective3-20261027T004240Z-ec07f709` | 96 native views, all variants × all facings: free/wall exterior/interior/removal/original-wall restoration/replacement. All eight sheets reviewed. Twenty wall cells per fixture remain unchanged; retained contacts are positive and owned wall contacts zero. Roots at horizontal chunk corners and shafts across Y=112 provide sampled boundary coverage. |
| `appliance-corrective4-20261027T005420Z-a1e7b5dc` | 12 native exposed-upslope/interior/exterior views for cedar, thatch, tile and slate. All reviewed, all four exposed seams individually inspected. No visible sky gaps in these joins. |
| `appliance-loop-7d986040-2ba9-4f16-a383-f9e4b1510631` | 160 native PNGs, fireplace band **4**, 329 world ticks /16.4047 seconds, 795×422. Fuel had decayed from the earlier level-5 setup; it is explicitly reported as 4. |
| `appliance-loop-72e61b59-f076-4173-be71-a60b186be530` | 160 native PNGs, oven band **10**, 347 world ticks /17.3464 seconds, 795×422. Upper floor and cavity stay clear. |
| Dedicated four-variant restart | Original four legacy footprints loaded without expansion; 2,100 surrounding states preserved, accounting for 32 canonical zero-valued property defaults. Owner removal restored all 31/31/41/41 original cells. Replacements use geometry3. Actual DedicatedServer stop/new-JVM restart retained all four UUIDs/memberships, nine queued tinder each and exact paused ticks **5917/5935/5932/5908**. |

Native gallery/loop folders above are under `run/appliance-boundary-native/screenshots`; wire and smoke JSONs are under `run/appliance-boundary-native`. Each loop resolves all 178 manifest resource paths without mismatch and verifies 64 distinct RGBA frames in each original fire strip. All 320 timestamped PNG hashes verify. All ordered frames were inspected through eight labeled firebox sheets and two temporal overviews: no visible reset seam, halo, floating pile or fire/stone/floor crossing was observed in these front views. This is ordered-frame temporal review, not continuous real-time playback. Derived MP4s in `build/appliance-corrective-native-review/loops` use variable capture timestamps, with no generated/interpolated frames.

The dedicated continuous stoking sequence uses the same installation and fixed camera/daylight: native `run/appliance-owner-corrective/screenshots/2026-10-26_19.13.51.png`, `...19.14.24.png`, `...19.15.01.png`, with exact same-UUID metadata `build/appliance-corrective-dedicated-stoke-{1,5,10}.json`. Fixture controls add normal tinder through the production service; they do not write an arbitrary intensity. The separate fifteen-use test establishes the actual client packet path. `2026-10-26_19.07.16.png` records truthful legacy narrow shafts before removal.

The dedicated late-join/exterior check passed. After the owner disconnected, a separate fresh client profile joined as `ApplianceGuest`, UUID `d96ac714-6815-35ac-a0c9-7b6e6fdf47e2`, and viewed the four sustained plumes in spectator mode at (16.5,111,−18.5), yaw0/pitch4. Native PNGs `run/appliance-guest-corrective/screenshots/2026-10-26_19.19.48.png` and `2026-10-26_19.21.27.png` were individually inspected. All four server root/terminal UUID pairs matched; all were burning with synchronized units9 at the audit. This establishes a real late-joining exterior observer, not guest operation/rights. Raw state, distinct identity and PNG hashes are in `build/appliance-corrective-guest-summary.json` and its retained final evidence copy.

Before/after cake comparison: `build/appliance-corrective-native-review/before-after-cake.png` and its JSON preserve the same root-relative pose, yaw/pitch, FOV70 and gamma0.5. Both are daylight views; world times differ2368/4751 and old/new fuel differs lit/level10, so exact identical lighting or fire intensity is not claimed.

## Player controls

Use an appliance deed on supported flooring in the current owner's house; placement follows facing and validates the whole route. To make tinder, hold eligible burnable wood offhand and a usable axe in the main hand, then right-click air. One wood gives one tinder and costs one axe durability; log stripping remains unchanged. Use tinder on the appliance to load/stoke, then flint and steel to ignite or resume. Shift-right-click with an empty main hand to extinguish. Remove upper-chamber content before owner axe re-deeding. The native client test uses the project two-handed axe because the existing equipment policy removes vanilla iron axes from player inventories.

## Package and compatibility

Current qualified deployable JAR: `build/libs/britannia_mod-0.1.8c-all.jar`, **37,414,366 bytes**, SHA256 **`998b04c03bfe98e5df7eccc13e44aedc2093f42b4bd62b31df32fa1d09bebd3f`**, embedded source `46206daa9be82de6b7e14d9596821c66de7df6d5`, clean at build time. `build-appliance-corrective-recorder-fix.log` passes classes/jarJar/verifyDeployableJar; resource validation reports zero errors/warnings. All 178 unique manifest resources match; qualification tools, editor files, docs and source artwork are excluded. Full normal tests were run at `5916270e`; the difference to the packaged source is documentation and excluded qualification tools, with unchanged production sources/resources. Full tests are not falsely attributed to a later doc-only commit.

Legacy rows without Geometry remain geometry2 under their recorded one-block shaft and membership. Loading never expands them. Normal current-owner axe re-deeding followed by replacement adopts geometry3 after complete footprint validation. Fuel reload is lossless; re-deeding preserves the existing rule: the current partial unit is spent, only queued whole tinder is refundable. No speculative extra fuel or level-5 migration grant occurs.

The wider design needs its actual space. The old tight villa sloped bay safely refuses because its hood reaches an unsupported plaster half-wall; the supported flat bay accepts/restores. Approved wall overlap is not a protection bypass. Some west-facing inside gallery views are partly roof-occluded; other angles and exact wall-state checks establish the narrower claims. Arbitrary-distance/every-frustum coverage and universal graphics performance are not claimed. Continuous playback review is not claimed. Failed capture attempts remain retained: the native PNG-strip decode stack overflow was fixed in excluded tooling with explicit native allocation/free; an initial full-resolution retry captured only 91 frames before quota and is not a completed loop; a dusk roof attempt captured no frames before the daylight rerun.

Historical M0–M8 evidence remains historical. `CORRECTIVE_ACCEPTANCE.md` is the current row-by-row corrective assessment, and `C4_NATIVE_REVIEW.md` records discovery and subsequent fixes.
