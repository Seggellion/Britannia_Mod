# Oven vault and chimney join correction — 2026-10-27

Baseline: clean `patch-19` at `ba6aa941`, in the existing Patch 19 checkout. The authoritative [request and screenshots](evidence/oven-dome-join/REQUEST_20261027.txt) reopen the geometry5 appearance acceptance. The user clarified that the approved **2-block exterior and 1.25-block clear opening** govern; the request's historical two-block clear-width wording does not enlarge the oven.

## Cause and geometry

The old vault left 1.125 blocks between the floor and inner crown, with only .125 blocks of crown masonry. A flat-bottomed chimney neck began at y=2.125 while the curved roof beneath its outer edge was approximately y=1.993: a real .132-block daylight slit. The HUD-hidden original native view confirms that black selection outlines were not the cause. Meshes and conservative 1/16 collision came from the same source, but that conservative raster concealed part of the rendered slit in collision measurements.

Geometry6 lowers and broadens the full-depth inner vault. Its inner crown is y=2.046875, clear height **1.046875**, and crown masonry **.203125**. The exterior crown remains **2.25** blocks high; baking floor remains **y=1**, body remains **2×2**, opening/firebox width remains **1.25**, and clear depth remains **1.75**. Clear height decreases 6.94% and crown thickness increases 62.5%. A first 20% reduction would leave only .9 blocks, so the initial target was refined to preserve the required full ordinary-block content space and slight mesh clearance. No thermal behavior is implied.

The inner roof continues from the front ring through the entire cavity depth, with rounded faceted shoulders. The outer silhouette is preserved. The existing 1.5-square chimney neck now follows the exact outer roof facets, with a hidden 1/256-block union overlap. Union surface extraction removes internal/coplanar faces before per-cell clipping. No flange, shelf, cap, stack shift or roof-block change was added. The existing world-aligned material/course mapping also covers the new pieces.

Editable source: `content/appliances/dome-join/geometry-v6.json`; generator: `tools/appliances/generate_oven_dome_join_assets.py`; runtime asset: `assets/britannia_mod/appliance/geometry_v6.json`. The geometry5 generator's shared build routine accepts a version/source path, and verifies byte-identical geometry5 output. Runtime selection loads versions3–6 and p6 pieces; serialized version6 is recognized. Mesh, collision, outline, ownership and bounds still derive from clipped physical pieces. Existing render bounds already enclose the change.

## Compatibility and verification

Versions2–5 remain byte-identical and load with their original voids, collisions, content and saved membership. No automatic resize or infill occurs on load. Remove content normally, request and confirm owner re-deeding, then replace the deed to obtain geometry6. The new exterior occupied-cell footprint, shaft route, roof adapters, fireplace geometry and restoration contracts are unchanged. Fuel remains 2,400 active ticks per tinder, ten equivalents/stages and 24,000 total; lower fire and smoke are unchanged.

Focused checks passed: **115 unit tests**, including all-facing full-block clearance, full-depth roof thickness, join collision, identical lower pieces/footprint/shared layouts, arch UVs and geometry6 fire-shell bounds. All **34 required appliance GameTests passed**, including both oven materials/all facings with real cake, pot, full wool block and carpet placement/removal, conflict refusal against the solid roof, legacy geometry4/5 journal roundtrip and owner-confirmed restoration/replacement. The initial unit attempt had two misplaced probes in the old conservative collision margin; corrected probes passed. Source/mesh generator checks pass with 448 solid join samples and 6,353 coplanar pairs without positive-area overlays.

Exact measurements and unchanged-asset hashes are retained in [measurements.json](evidence/oven-dome-join/measurements.json). Normal clean-source package identity and native comparison results remain pending at this implementation checkpoint. The focused native capture mode records real Minecraft framebuffers, per-frame geometry/facing/content state and camera coordinates; capture success alone does not establish visual acceptance. Its disposable server fixture exercises the production session consume/revalidation/restoration transaction without claiming client warning or deed-packet coverage. Production confirmation behavior is unchanged and covered by the appliance GameTests.

No push, deployment, live-world modification, version bump, cooking change or next feature is part of this correction.


## Native refinement checkpoint

The first geometry6 candidate (`e91299ff`, JAR `9f932251...`, inner exponent16) was rejected after native low-angle inspection: its crown read as a flat, square opening. Its package and selected raw frames remain in `evidence/oven-dome-join/native/first-candidate/`; acquisition of 42 frames is not appearance acceptance. The refined exponent5 vault retains a visibly curved shallow arch and full-block clearance, with the dimensions above. Only disposable fixtures ever used the first unpublished geometry6 candidate; no saved version2�5 asset changed.

Native comparison also caught a stale compiled chunk immediately after same-state geometry replacement. Block entities refreshed ModelData but did not explicitly dirty the client render section after receiving a changed mesh descriptor. Root/fragment load now schedules a client render update only when geometry/pieces/underlay change, retaining ordinary fuel-update behavior. The capture fixture additionally waits 100 native ticks after command acknowledgments and removes only item drops newly created by its own synchronous actions, identified against a prior UUID set. The refined native comparison and repeated checks remain pending at this checkpoint.
