# Native visual review, 26 October 2026

This index records direct inspection of native Minecraft framebuffer PNGs and sampled frames from a native recording. Software previews do not count as acceptance evidence. Acceptance applies to the visible subjects and angles, with the limits below.

## Evidence and provenance

- Original gallery D1: run/appliance-visual-acceptance/screenshots/appliance-20261026T201132Z-e45aa3a6/. Its run stopped at 50/63; it is not a completed full-suite claim.
- Wide-oven repair gallery R1: run/appliance-visual-acceptance/screenshots/appliance-repairs-20261026T204729Z-40fe80f1/. Its manifest records 37/37 captures. Each PNG has camera/state/provenance JSON and an exact raw fixture-metadata copy. Capture completion alone is not visual acceptance.
- R1 runtime: Minecraft 1.21.1 development client, mod 0.1.8c, build timestamp 2026-10-26T20:40:06.190187Z, branch patch-19, HEAD abfa6f48bcc420f350c7394cf8293404dbd2a81e, git.dirty=true. No clean final packaged-jar identity is established here.
- R1 source asset manifest SHA-256: 9814729c4cef62512fbc78ab0cc31cce8c7a331b3f94825ccb2b1255b647b045; native resolved resources matched. D1 narrow oven images are superseded by R1. Fireplace and flat-kit geometry were unchanged by the oven width revision.
- Observed settings: 1920x1080 framebuffer, Fancy graphics, all particles, FOV 70, gamma 0.5, ambient occlusion enabled, render/simulation distance 12, vanilla and mod_resources packs, no configured user resource packs. R1 content captures report no rain and rain level 0.0. These are north-facing installations; camera movement does not qualify other placement facings.

## Original fireplace and flat-kit views

D1 filename numbers resolve through its manifest.json.

| D1 PNGs directly inspected | Verdict |
| --- | --- |
| Cobblestone fireplace 001, 003-008; sandstone fireplace 012, 014-019 | Accepted front/back/oblique and empty/loaded/lit/exhausted close views. Recess, hearth, jambs, mantel, stepped hood and shaft render with matching material. Empty/exhausted remove fuel geometry; loaded shows grounded wood; lit shows cutout flame tongues without an opaque rectangle. |
| Cobblestone 009-011; sandstone 020-022 | Accepted visible inside shaft junctions, flat slate/tile collars, open cap throats and centered smoke above caps. No sky opening around those collars was visible in these angles. |
| 002 and 013, empty-side files | Rejected as side evidence: cameras were inside the adjacent appliance and produced dark texture close-ups. R1 replaces those camera attempts. |

## Wide-oven repair review

Rows below refer to R1 filenames. Straight-slope images 017-024 are left to the separate roof reviewer; this document does not independently accept all 37 images.

| R1 PNGs directly inspected | Verdict and limits |
| --- | --- |
| 001-004, repair-lit-side files | Accepted visible side material and stepped profiles. Neighboring-body obstruction is fixed. These tight views crop the base and shaft/cap, so they do not establish complete silhouettes. A thin dark recess under the oven's rear upper ledge is visible; no sky breakthrough was observed there. |
| 005-008, repair-lit-close-oblique files | Accepted fireplace hearth/log/fire depth and oven bench, broad continuous arch, chamber and separate lower grille fire. Flame transparency has no opaque surrounding quad. |
| 009-012, cobblestone_oven-wide-oven-empty/loaded/lit/exhausted.png; 013-016, sandstone counterparts | Accepted all eight state views. Widened chamber and arch remain open. Empty/exhausted have no wood/fire, loaded has wood only, and lit adds flame in the lower firebox. |
| 025/026, cobblestone repair-content-cake/pot-close; 028/029, sandstone counterparts | Accepted cake/pot fit and rendering on the bench with lateral room below the arch, while lower fire remains visible. Metadata confirms actual minecraft:cake[bites=0] / minecraft:flower_pot, ignition true, COMMITTED and not dirty. |
| 027/030, repair-content-clear-close files | Accepted placed-block removal: metadata reports actual air and continued ignition. A dropped pot item remains at chamber-right. These are not clean empty-scene shots; 009/012/013/016 show unobstructed empty chambers. |
| 031/032, cobblestone fireplace repair-owner-axe-restored-inside/outside | Accepted visible continuous original wooden floor/underside and slate roof after shaft/collar/cap removal, with no remaining hole or shaft at slot 0. Metadata records successful slot-0 teardown and 31 restored cells; images alone do not prove every saved state/data field. |
| 033-036, dark-repair-lit-close files | Accepted readable lit flames and material under native midnight lighting for all four variants. Client day times are 18144, 18256, 18369 and 18484; rain is false. Oven views retain the noted dropped pot items. |
| 037, cobblestone_fireplace-repair-lit-oblique-ready-for-video.png | Accepted daylight lit oblique framing after restoration/reinstallation. Client day time is 1144. This is the recording setup. |

Fine bright edges/dots on shallow hood and vault courses are visible at some oblique angles. They are not missing-texture magenta or an observed sky hole, but still images cannot determine whether those edges shimmer during motion.

## Native recording and loop limits

R1 contains fireplace-native-loop-8s.mp4 plus fireplace-native-loop-contact-sheet.png and fireplace-native-loop-detail-sheet.png. The MP4 SHA-256 was independently checked: f4af7935d971a30c29e2cd7d4a074ae933cdda9f19860bc6c3fe12fdedf72e8c. Operator-supplied recording metadata identifies approximately eight seconds, 1920x1080, 30 fps and 239 frames.

Both contact sheets were visually inspected. Sampled frames show changing flame height, tongues and sparks from a fixed oblique camera; logs and stone remain stable in the sampled views. Flame edges are hard and pixel-shaped, consistent with cutout rendering, without an opaque rectangular background or obvious sampled halo.

The source asset has 64 distinct frames at one tick/frame, a nominal 3.2-second cycle. content/appliances/asset-validation.json records mean last-to-first pixel difference 3.87744140625 against maximum adjacent difference 5.80621337890625. This numerical source check does not establish native temporal smoothness.

The duration is sufficient for more than two nominal cycles. This reviewer inspected contact sheets, not continuous full-video playback: no continuous two-cycle, exact wrap-boundary, frame-pacing, temporal-shimmer or all-angle animation pass is claimed. The recording covers the cobblestone fireplace at one fixed daylight oblique angle, not oven animation or every material/view.

## Interaction scope

Fixture actions use real server interaction paths and world blocks; camera/weather/time use ordinary native commands. This gallery does not itself establish a client deed-use packet, native inventory interaction, performance capacity, multiplayer behavior or a clean final release jar. Those checks require their own evidence.
