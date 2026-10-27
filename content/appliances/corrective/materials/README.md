# Corrective appliance material authoring

Final runtime material selection and native empty/occupied review are complete; see `docs/fireplace-oven/C5_HANDOFF.md` and `CORRECTIVE_ACCEPTANCE.md`. The generation-time pending statements below and authoring.json remain unchanged as stage provenance.

Four original 1254x1254 material images were generated with the built-in image_gen tool, one call per distinct asset. These are actual reference-guided texture sources, not appliance concept renders or recolors of the old world textures. Originals are preserved unchanged in source/. Runtime integration and native approval remain pending.

| Source | Intended material and scale |
| --- | --- |
| source/fieldstone.png | Angular fitted warm-gray fieldstone with chipped planar grain and restrained joints; approximately 6-8 stone lengths across one world-block tile. |
| source/sandstone.png | Distinct buff dressed/coursed sandstone preserving the existing sandy honey/cream material identity. Generation produced approximately 3-4 stone lengths across; candidates repeat the source 2x2 within each block for approximately 6-8 lengths across. |
| source/baking_stone.png | Dedicated quiet warm-gray refractory cooking slab, without cobbles or a dark mortar grid. |
| source/baking_sandstone.png | Dedicated quiet buff refractory slab compatible with sandstone, without conspicuous joints. |

Each call used both approved references, content/appliances/references/fireplace.png and oven.png, plus the clean-source native 051-cobblestone_oven-content-cake-close.png from appliance-20261026T210458Z-af8f202c. That screenshot is a layout/stone-scale counterexample, not the desired finish. Both sandstone calls additionally used src/main/resources/assets/britannia_mod/textures/block/structure/sandstone/custom_sandstone_brick_0.png as palette/material input. The native screenshot and existing sandstone input are archived in inputs/; the original references remain in the existing retained references directory.

Full prompts, exact tool output hints, original generated-image paths and per-call input lists are in authoring.json and prompts/. Input, prompt, source and derived hashes are recorded in derived/conversion.json and derived/conversion-manifest.json. The built-in tool did not expose a model identifier or seed; neither is invented. No CLI/API fallback was used. The SHA-256 of the native input is 025d486978d25848859f7d1b0c9dd6a1198f5932512a5e70d772b8903937ab0b; the sandstone input is b28e5fa86ddb45dfc324d1176f123ade122dd22203ece80f4b890e55a76a5818.

## Reproducible preparation

Run from the worktree root:

    python tools/appliances/prepare_corrective_materials.py
    python tools/appliances/prepare_corrective_materials.py --verify

The utility uses Pillow and NumPy. It retains generated originals, performs a periodic-plus-smooth boundary decomposition to remove the source's smooth edge discontinuity, rounds/clamps RGB, samples with Lanczos and normalizes the sampling boundary once more. It writes opaque RGBA 64px and 128px candidates. Sandstone repeats twice per block axis; all other materials use one source repeat per block axis. This is a documented seam/scale conversion of generated art, not a substitute for the generation step. The raw sampled candidates are also retained for comparison. It does not paint over arch lines or alter geometry.

Verification regenerates all 26 derived files into a bounded workspace temporary directory and compares byte hashes; final result: different_files=[], compared_files=26. Source generation itself is not reproducible from a seed because no seed was exposed; source-to-runtime preparation is reproducible from the retained bytes.

## Static review and integration limits

derived/previews/ contains one source/64/128/repeat comparison sheet and one enlarged repeat sheet per material. All eight sheets were inspected. The smaller fitted fieldstone scale, distinct buff sandstone and quieter baking surfaces are visible; 128px retains more useful mineral detail than 64px in these sheets. Repeat joins no longer read as a broad boundary stripe. Numerical edge-wrap and interior-adjacency differences are in conversion.json and are diagnostic, not a native pass.

Native testing must still choose resolution at the actual world scale, compare matched cameras, and review empty/occupied floors, soot and material joins. The floor texture must be assigned to the actual content support surface independently of the exterior wall. Existing arch line artifacts require geometry/UV/face investigation and cannot be qualified by these textures. Shared world textures, production generator, geometry, collision and Java were not changed by this authoring step. There is no mapped Minecraft preview, native material acceptance or full corrective-project completion claim yet.
