# Independent native roof review

Reviewed 2026-10-26 by the roof adapter/fixture agent using direct local PNG inspection and capture metadata. No source changes, native controls, builds, or new captures were performed during this review.

## Current clean gallery

Source: `run/appliance-visual-acceptance/screenshots/appliance-20261026T210458Z-af8f202c/`. Its manifest records 63/63 captures, `captured-awaiting-visual-review`. The following 18 roof frames were individually inspected:

| Installation and actual roof | Inside filename | Outside filename | Cap filename |
| --- | --- | --- | --- |
| Cobblestone fireplace; decorated slate flat | `009-cobblestone_fireplace-lit-roof-inside.png` | `010-cobblestone_fireplace-lit-roof-outside.png` | `011-cobblestone_fireplace-lit-roof-cap.png` |
| Sandstone fireplace; decorated tile flat | `020-sandstone_fireplace-lit-roof-inside.png` | `021-sandstone_fireplace-lit-roof-outside.png` | `022-sandstone_fireplace-lit-roof-cap.png` |
| Cobblestone oven; tile slope | `031-cobblestone_oven-lit-roof-inside.png` | `032-cobblestone_oven-lit-roof-outside.png` | `033-cobblestone_oven-lit-roof-cap.png` |
| Sandstone oven; slate slope | `042-sandstone_oven-lit-roof-inside.png` | `043-sandstone_oven-lit-roof-outside.png` | `044-sandstone_oven-lit-roof-cap.png` |
| Cobblestone oven; tile slope repeated | `045-cobblestone_oven-tile-lit-roof-inside.png` | `046-cobblestone_oven-tile-lit-roof-outside.png` | `047-cobblestone_oven-tile-lit-roof-cap.png` |
| Sandstone oven; slate slope repeated | `048-sandstone_oven-slate-lit-roof-inside.png` | `049-sandstone_oven-slate-lit-roof-outside.png` | `050-sandstone_oven-slate-lit-roof-cap.png` |

Accepted visible details:

- All six inside frames show continuous matching masonry between the intermediate wooden floor and roof underside, without a visible sky gap at the observed contact. The flat roofs retain their decorated wooden undersides. The slopes retain their timber-framed stepped undersides.
- Flat outside/cap frames 010/011 and 021/022 show the masonry apron extending over the roof, with a narrow dark flashing border. Shaft and apron remain visibly connected.
- All six cap frames show an open central outlet and a rim matching the installation's cobblestone or sandstone material. No missing texture or material mismatch was observed.
- Frames 049/050 show smoke immediately above the foreground sandstone oven outlet. Smoke elsewhere in 032/046/047 belongs to, or is projected above, background installations; it does not independently establish foreground cobblestone emission. No foreground puff is visible in the flat-roof frames. These instantaneous samples neither establish nor disprove emission timing.

Withheld: outside/cap slope frames 032/033, 043/044, 046/047, and 049/050 look across the high-side roof back/rim, which hides the collar contact. They do not qualify low-side or upslope overlap. The current clean gallery's generic oven roof frames are already tile/slate: pixels and `roof_family` in the corresponding fixture JSON agree. They must not be labeled cedar/thatch evidence.

## Supplemental low-side evidence

Previously directly inspected source: `run/appliance-visual-acceptance/screenshots/appliance-repairs-20261026T204729Z-40fe80f1/`.

Accepted visible low/front and near-side apron overlap, matching continuous shafts, and no visible gap in:

- `017-cobblestone_oven-cedar-lit-roof-low-side.png`
- `019-sandstone_oven-thatch-lit-roof-low-side.png`
- `021-cobblestone_oven-tile-lit-roof-low-side.png`
- `023-sandstone_oven-slate-lit-roof-low-side.png`

Matching open caps were observed in that gallery's 018/020/022/024 high-overhead frames; 022 also shows cobblestone outlet smoke, and 023 shows sandstone outlet smoke. Those high-overhead angles still partly hide the upslope contact behind the roof rim. **Upslope seam acceptance remains withheld for all four slope families.** This is a coverage limitation, not an observed gap or a completed visual gate. Static PNG review also cannot establish moving-camera z-fighting, exact restored blockstate/NBT, or smoke transition timing.
