# Appliance production assets

These assets implement the dimension/cavity contract in the approved Patch 19 playbook. The two original supplied images and their SHA-256/roles are in `references/manifest.json`. They guide architectural elements, not binding dimensions. No generated concept image was used as a runtime asset.

## Editable source and regeneration

`geometry.json` is the editable source of dimensioned stone, mantel, grille, shaft, collar and cap cuboids. Coordinates are Minecraft model units, 16 units per block. `tools/appliances/generate_assets.py` extracts the union's exposed surfaces before splitting the body at world-cell boundaries. It generates native JSON block meshes and `ApplianceGeometry.java` collision from the same source. Internal coplanar faces are removed. Runtime shapes cache rotations instead of rebuilding cuboid unions for every query.

Run from the Patch 19 repository:

```powershell
python tools/appliances/generate_assets.py
python tools/appliances/generate_assets.py --verify
python tools/appliances/preview_assets.py
```

`--verify` regenerates all outputs into a dedicated temporary child of `build/appliance-asset-verification/`, compares exact bytes, and deletes only that verified temporary child. It does not modify production files. `generated-manifest.json` indexes SHA-256 for the 162 generated production/spec outputs, and `asset-validation.json` records the frame/UV/geometry checks. Preview artifacts are separate and are **not native Minecraft acceptance evidence**.

## Dimensions and transformation

The fireplace is 3 wide x 4 high x 2 deep. Its quarter-block hearth, open recessed surround, timber mantel and stepped tapered masonry hood lead to the one-block shaft. The oven is 3 wide x 4 high x 3 deep, with a separate lower firebox/grille and an upper supported open chamber with a stepped arch. No food is baked into either model.

Local +X is the player's right when facing the front of the appliance; +Z runs into the appliance. The root is local `(0,0,0)`, centered in the front base row. X cells range -1..1. The shaft begins at `(0,4,1)` and is vertically straight thereafter. A one-block shaft and cap are included in the software preview only to show transitions; actual generated route length belongs to server planning.

| Front | Body envelope X/Z relative to root lower corner | Shaft cell X/Z | Oven content cell X/Z |
| --- | --- | --- | --- |
| North | x=-1..2; z=0..depth | (0,1) | (0,1) |
| East | x=1-depth..1; z=-1..2 | (-1,0) | (-1,0) |
| South | x=-1..2; z=1-depth..1 | (0,-1) | (0,-1) |
| West | x=0..depth; z=-1..2 | (1,0) | (1,0) |

Both body envelopes are y=0..4; content is y=2. The oven's content `(0,2,1)` and front access `(0,2,0)` are **real unowned world cells** with no mesh, hidden air part, collision or controller. The supporting cell `(0,1,1)` has a full top surface at y=2. A normal placed block supplies its own model, state and usual rendering. Body membership contains 24 fireplace cells or 34 oven cells, including the root; the oven omits indices 19 and 22. Index is `y*(3*depth)+z*3+x+1`. `collision.json` provides per-cell box bounds in model units.

### Geometry and collision contract 2

The oven's upper clear volume is **2 blocks wide, 1 block high, and 2 blocks deep**: local AABB `(-0.5,2,0)` to `(1.5,3,2)`, or model units `(-8,32,0)` to `(24,48,32)`. Upper jambs occupy x=-16..-8 and x=24..32 at y=32..48, so each jamb is half a block thick. The upper rear wall spans x=-8..24 at z=40..48. The bench still supports the actual content cell at y=2. Lower firebox pillars, grille, wood and flame positions below y=2 are unchanged.

The front arch springs at y=3 with a 2-block clear span. Twelve shallow masonry courses taper to a closed crown at y=59/16 (3.6875 blocks); the outer crown ends at y=62/16 (3.875 blocks). The arch continues through the chamber to its rear wall at z=2.5, with the overlying hood cut around that vault instead of sealing the curve with a flat slab. Thus the aperture extends 1.6875 blocks above its bench at its center, while the entire two-block-deep chamber retains the guaranteed one-block clear height. The rear hood continues into the unchanged y=4 shaft junction. Render meshes and collision cuboids come from this same widened source geometry.

This is an asset/collision contract revision, **not a journal format migration**. The editable and collision JSON retain format schema 1 and declare `geometry_contract: 2` with `journal_schema_compatibility: 1`. Existing journal schema 1 installations keep exactly the same 34 oven body cell keys, omitted access/content cells, part indices, dimensions, root, shaft and original-state restoration records. Clearance expands by withdrawing upper jamb masonry inside the existing side cells. The immutable central content cell remains `(0,2,1)` and its access remains `(0,2,0)`; no invisible air blocks or additional membership cells are introduced.

Generator validation checks the full clear AABB against source stone and serialized collision, and verifies exact original body membership. Updated previews are software design aids; the wider oven still requires fresh native Minecraft review before visual acceptance.

The fireplace wood rests on its y=.25 hearth in the root mesh. Its fire is split across the y=0/y=1 body cells with matching cropped UVs, avoiding floating logs or section-boundary ownership of a single oversized flame. Oven fuel remains in its lower y=1 chamber on a real raised hearth; oven flames end below its shelf. Empty state includes no permanent log/ember mesh. Loaded adds wood; lit adds four noncoplanar flame layers. Fuel visuals do not alter collision.

## Materials and UV layout

Two original project textures are reused without changes:

| Material | Runtime sprite | Size | Source SHA-256 |
| --- | --- | --- | --- |
| Cobblestone | `britannia_mod:block/structure/cobblestone_wall_bottom` | 32x32 RGBA | `5e7601970969c00dcc00b6db7139d8ba6b44ae56434615ba7f4781c0e3ec5743` |
| Sandstone | `britannia_mod:block/structure/sandstone/custom_sandstone_brick_0` | 64x64 indexed PNG | `b28e5fa86ddb45dfc324d1176f123ade122dd22203ece80f4b890e55a76a5818` |

UV domain is 0..16. Stone faces are projected in physical model coordinates and split at tile boundaries; a quarter-block strip samples a quarter of the tile, preserving original texel density. The existing materials deliberately retain their project-specific 32/64 pixel densities rather than stretching one stone over an entire body or narrowing a complete tile onto a jamb. Matching shaft courses repeat at one-block intervals. Matching soot sprites are deterministic darkened/desaturated derivatives, used on recessed inward stone faces rather than the outside of the chimney.

Original 32x32 bark/endgrain/iron sprites are separate UV tiles: bark fills the full face UV, endgrain is assigned to log ends. Original transparent 32x32 deed icons combine parchment, kind silhouette, material coloration and a seal; the tinder icon is a bound pile of wood splints. `materials.json` is the machine-readable material/animation/outlet manifest.

## Original animated fire

`fire.png` and `fire_depth.png` are RGBA 64x4096 strips of 64 **distinct** 64x64 frames, one tick/frame, 64 ticks/3.2 nominal seconds per cycle. The second sprite is a phase-shifted depth layer. Analytic periodic evolving tongues, warm cores and sparks use fixed seeds and integer temporal frequencies. No four-frame repetition, external image service or GIF-to-runtime substitution is involved. Alpha borders are clean, and transparent texels have zero RGB to avoid halos. Metadata explicitly declares frame dimensions and disables interpolation.

Observed generator checks: 64 distinct frames; mean last to first pixel delta 3.8774 versus maximum adjacent delta 5.8062. This catches gross discontinuity and duplicate-frame substitutes, but does not prove the native result looks good. `previews/fire-two-cycle-preview.gif` and the 64-frame contact sheet support asset review only. Parent qualification must observe at least two actual native animation cycles, lit/unlit/exhausted states and oblique flame volume. Stone is not made fullbright; flame elements disable directional shade and use cutout atlas rendering.

## Penetration kit and native review limits

The repeating shaft has a real 1x1-block outer masonry envelope. Flat collar skirts extend 2 model units outside it and straddle the top surface at y=14.5..17.5, overlapping full floors and top-3/16 floors/flat roofs whose top is y=16. Those penetrations share this surface geometry while their original state/data restoration differs. The cap is a separate open ring with dark throat and no slab sealing the smoke origin. The outlet marker is local `(0.5,1.0625,0.5)` above the terminal cell.

The north-facing straight-slope collar is high at north and low at south, with a downward overlap skirt. It rotates with the roof-facing property, not automatically with appliance front. Bounds extend at most -2..18 in XZ; slope overlap can extend y=-3.5..19.5. All overlap cells must be authorized and checked by planning. Existing cedar is unrotated at `facing=east` and rotated y=270 at north. Cedar/thatch/tile visible meshes differ; tile/slate share source geometry. A generic StairBlock collision shape does not prove any visible join. Native flat/straight-slope family views, both sides/underside, neighbor normalization and chunk edges remain required and may justify profile refinement. No corner, inverted, waterlogged or arbitrary roof support is claimed by this asset source.

The software gallery is explicitly labeled and omits world lighting, block culling, real particle behavior, native blockstate integration and actual placement controls. It must not close M1/M2/M8. Runtime smoke uses vanilla particles supplied by the parent integration; no custom particle provider or custom smoke image is required. Native models/UVs/textures/icons/fire are delivered here; no artist/user contribution is outstanding.
