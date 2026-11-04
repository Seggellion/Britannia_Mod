# Flame readability — Patch 19 / 0.1.9

The level5 regression is corrected using separate fireplace and oven profiles. Immediate **discrete wood** remains intact. This supersedes only flame presentation in the [preceding appliance correction](../native-three-fixes/QUALIFICATION.md), retaining its gameplay and recovery. [Request](REQUEST.md), [current gates](STATUS.md), [direct native review](evidence/native/review.json).

## Demonstrated cause

Comparing2ca0db1 with29690ad4 shows that authoritative wood sampling changed, while flame normalization, interpolation, formulas and sprites did not. Immediately represented wood exposed an existing mismatch with small, slowly interpolated flames. Level1 had one occasional sine^24 ember; other tongues were absent. Low/medium tongue presence could collapse almost completely. At compact oven intensity5 the old top was.5125, below the approximately.547 five-unit pile crest; at actual server-level5 midpoint intensity4.5 it was lower. Native before images show the oven reduced to coals. Fireplace5 varies from a visible peak to almost only flecks; not every old fireplace frame is invisible.

No accidental double normalization or inherited wood/bone scale was found. Facing rotation is the shared root transform; flame dimensions are separate. No-cull/depth handling and emissive flame lighting already existed. The animated64x64 sprites have substantial transparency (about26.3% nontransparent coverage) and are unchanged, as are all assets. Fire sprite SHA256 `3a449c7808ab8823fc644904ae289c5a33a90cdd635d361e7843b42b5c67f084`; depth `f2b8e1271abe8d74afbf48dc4c490a970698e9884d0087e3873255871734f233`.

## Separate profiles

The exact old wood footprint is now immutable and independent of flame volume. Sustained front flames emerge visibly among/in front of the logs and above the oven grate. Three tongues stay present throughout the animation, including the first positive live fraction. Fireplace levels grow taller/broader; ovens gain density/coverage with restrained height. These anchors describe continuous **visual intensity**, not gameplay heat; actual server levels and remaining units are recorded separately.

| Kind / intensity | Width | Depth | Height | Base / center Z |
|---|---:|---:|---:|---|
| Fireplace1 | .45 | .50 | .36 | floor+.14 / .87 |
| Fireplace5 | 1.10 | .85 | .85 | same |
| Fireplace10 | 1.85 | 1.25 | 1.18 | same |
| Compact oven1 | .30 | .80 | .20 | floor+.075 /1.15 |
| Compact oven5 | .70 | 1.05 | .32 | same |
| Compact oven10 | 1.10 | 1.30 | .45 | same |

Linear bands provide useful differences at every level; older oven geometry2–4 has its own bounded profiles. Maximum10 fireplace tongues/12 oven tongues,360 flame quads,432 point calculations versus840 repeated calculations previously. One reusable36-point primitive buffer replaces per-vertex Point allocations. No extra particles/batches. Fullbright stays on existing fire/hot effects; logs/masonry retain world light. Firebox envelopes, isolated pose stack, continuous flames, smoke and fire effects are preserved.

## Native comparisons

Minecraft1.21.1 / NeoForge21.1.72 / Java21,1280x800 actual F2 framebuffers, geometry7. Consistent cameras and controlled day6000/night18000 for steady scenes; normal player distance plus close views echo the owner photographs. These reproduce the appliance/material/opening, not the owner's unknown exact camera coordinates. Every level5 comparison below records **server level5**. [Before acquisition](evidence/baseline/acquisition.json), [before close](evidence/baseline-close/acquisition.json), [after acquisition](evidence/native/acquisition.json) retain camera/lighting/fuel/UUID records. No image retouching.

| View | Before | Corrected |
|---|---|---|
| Fireplace5 daylight close | [before](evidence/baseline-close/000-cobblestone_fireplace-north-L05-day-close-steady.png) | [after](evidence/native/124-cobblestone_fireplace-north-L05-day-close-steady.png) |
| Oven5 daylight close | [before](evidence/baseline-close/004-cobblestone_oven-north-L05-day-close-steady.png) | [after](evidence/native/128-cobblestone_oven-north-L05-day-close-steady.png) |
| Fireplace5 night close | [before](evidence/baseline-close/001-cobblestone_fireplace-north-L05-night-close-steady.png) | [after](evidence/native/125-cobblestone_fireplace-north-L05-night-close-steady.png) |
| Oven5 night close | [before](evidence/baseline-close/005-cobblestone_oven-north-L05-night-close-steady.png) | [after](evidence/native/129-cobblestone_oven-north-L05-night-close-steady.png) |

| Actual server level / daylight | Fireplace | Oven |
|---|---|---|
| 1 | [small readable](evidence/native/002-cobblestone_fireplace-north-L01-day-steady-steady.png) | [compact](evidence/native/046-cobblestone_oven-north-L01-day-steady-steady.png) |
| 3 | [increasing](evidence/native/006-cobblestone_fireplace-north-L03-day-steady-steady.png) | [more coverage](evidence/native/050-cobblestone_oven-north-L03-day-steady-steady.png) |
| 5 | [medium](evidence/native/010-cobblestone_fireplace-north-L05-day-steady-steady.png) | [cooking fire](evidence/native/054-cobblestone_oven-north-L05-day-steady-steady.png) |
| 7 | [stronger](evidence/native/014-cobblestone_fireplace-north-L07-day-steady-steady.png) | [denser](evidence/native/058-cobblestone_oven-north-L07-day-steady-steady.png) |
| 10 | [taller/broader](evidence/native/020-cobblestone_fireplace-north-L10-day-steady-steady.png) | [dense/contained](evidence/native/064-cobblestone_oven-north-L10-day-steady-steady.png) |

Level1 animations: [fireplace before](evidence/baseline-animation/cobblestone_fireplace-level1-before.mp4), [after](evidence/native-animation/cobblestone_fireplace-level1-after.mp4); [oven before](evidence/baseline-animation/cobblestone_oven-level1-before.mp4), [after](evidence/native-animation/cobblestone_oven-level1-after.mp4). Each video encodes32 unchanged native captures at measured game-tick intervals, without cropping, scaling or frame interpolation. Original hashes/state records remain authoritative; H.264 is a derived preview. Five sampled corrected phases per kind were directly viewed; pure-profile units cover the full128-tick cycle and multiple seeds.

Main224-frame acquisition covers all0–10 levels for all4 variants day/night; E/S/W at1/5/10; close5; real C2S kindling use4→5; capacity10 refusal; late-observation1/5/10; two low sequences. [Review](evidence/native/review.json) names70 directly viewed main originals, separately from full acquisition;98 representative main PNGs archived. All ten levels directly inspected for both kinds; both materials at low/mid/high and all four facings at5. No opaque oven slab or observed masonry clipping. First-authoritative-render wood assertion and cache partial0/.5/1 pass for all4 variants. Capacity10 keeps kindling; BER pose isolation passes. Late observation resets visual cache after client state arrives; it is not a second network client.

[Separate JVM reload](evidence/native-reload/acquisition.json) preserves all4 UUIDs and wood5, extinguishing to level0 under existing unload policy; all4 cold frames directly viewed. [Actual flint relight](evidence/native-relight/acquisition.json) shows readable first flames on all4 loaded piles at server5/client5 with observed interpolated intensity.1, retaining wood5 and consuming one flint durability before continuously growing to medium. Requested-level0 filenames denote cold setup, not lit state. Sample [first fireplace flames](evidence/native-relight/000-cobblestone_fireplace-north-L00-day-relight-first-lit-loaded-pile.png), [first oven flames](evidence/native-relight/002-cobblestone_oven-north-L00-day-relight-first-lit-loaded-pile.png).

## Checks and practical limits

Focused17 visual/state units pass. Dedicated relevant appliance/native-fixes/three-fixes/baking/performance checks **65/65 PASS**, including fuel-duration/capacity, ignition, baking, ownership/content/recovery and existing bounded-validation coverage. Scoped appliance resources **0 errors/0 warnings**;14221 unrelated findings suppressed. See evidence logs/receipts. Full clean unit/build/package results are recorded after execution in STATUS and `evidence/feature-package.json`. Final merged-HEAD receipt belongs in target ignored `build/reports/flame-readability-delivery.json`, avoiding self-referential commit metadata.

The frozen native [production manifest](evidence/qualified-production-classes.json) contains2983 deployable classes; only5 renderer/shape family files differ from1ce9bdd. Packaging must match every class, preserve resources/dependencies, exclude QA classes/templates, and embed clean actual commit/branch/0.1.9 identity. All gameplay, saved-state schema, collision, heat, kindling, burn/cook/rest timings, refunds, extraction and axe recovery production bytes remain unchanged.

Native scope is a development client, not a packaged-JAR retail launch, multi-network-client or FPS benchmark. Controlled setup resets authoritative fuel/cache for comparable steady scenes; elapsed-fuel behavior is covered by existing dedicated tests. Inherited offline shard/skill/bootstrap errors remain in successful logs. One QA-only compile initially failed with the wrong FIRE_LEVEL property owner and was corrected before acquisition; both logs retained. Owner originals and newer manual test world are preserved. Chrome-only preference retained; no browser testing needed. No push/publishing/deployment.

Clean feature package qualification completed: **4671 tests /580 suites,0 failures/errors,23 conditional skips**, clean build/verifyDeployableJar/artifactIdentity PASS. [Feature identity and exhaustive byte/resource audit](evidence/feature-package.json), [unit results](evidence/feature-unit-results.json), [build log](evidence/feature-package-build.txt.gz). Source commit `c3f7e3491f8f6cc2cc8125b224828db9078225a8`; the final integrated HEAD/JAR identity is recorded separately in the target delivery receipt described above.
