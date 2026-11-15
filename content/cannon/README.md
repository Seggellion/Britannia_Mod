# Cannon editable art — C01

**Active geometry revision: C01-R1.** The canonical `cannon.bbmodel` and active native/runtime exports now use the approved lowered barrel and carriage. Use `python tools/cannon/build_c01_r1_assets.py --check`; the original generator's command delegates to the active revision. Open the identical versioned `revisions/c01-r1/cannon-r1.bbmodel` to avoid an already-open editor tab caching the old canonical path. The actual Blockbench export is `revisions/c01-r1/cannon-native.geo.json` and is checked against the generated source before use. Rebuild collision with `build_c03_collision.py` / `build_c04_geometry.py`.

The original seven-output `art-manifest.json`, reports and previews below remain historical C01 evidence. Their exact original bytes are preserved at their original relative paths under `revisions/c01-baseline`; `baseline.json` records the mapping and hashes. Do not reinterpret the historical manifest as a hash claim about the corrected active geometry. New output hashes and measurements are in `revisions/c01-r1/manifest.json` / `measurements.json`. Textures, individual cannonball art and all C07 assets/behavior remain unchanged. See `docs/cannon/C01_R1_PREFLIGHT.md` and the corrective result for scope and verification.

Open `cannon.bbmodel` in Blockbench with the existing GeckoLib model plugin.
The original 256 x 256 atlas is embedded and also saved as `cannon.png`.
All 505 elements remain individually editable in 16 named bone groups.

The three owner-approved blueprints are sufficient reference. Their unchanged
copies and hashes are under `references/`; UO game art was not extracted.
Geometry and textures are original project assets (All Rights Reserved).

## Files

- `cannon.bbmodel`: deterministic editable source, not flattened.
- `cannon.png`: original per-face UV atlas, 256 x 256, no external textures.
- `export/cannon.geo.json`: deterministic export candidate.
- `export/cannon-native.geo.json`: actual export through installed Blockbench's
  **File -> Export -> Export GeckoLib Model**, retained unchanged.
- `export/cannon-final.bbmodel` and `export/cannon.png`: actual editor re-save;
  `export/editor-roundtrip.json` verifies all 505 elements, UVs and texture pixels.
- `export/history/cannon-native-initial.geo.json`: historical first export. The
  final export closes a 0.1-unit cascabel-neck gap and passes axial continuity.
- `art-manifest.json`: output SHA-256 values and native-export comparison result.
- `geometry-audit.json`: neutral and sampled pose bounds, pivots, socket and budget.
- `previews/`: textured orthographic/oblique renders from the actual source cubes.
- Runtime: `assets/britannia_mod/geo/cannon.geo.json`,
  `textures/block/cannon.png`, `animations/cannon.animation.json` under
  `src/main/resources/`. Runtime geometry uses the verified native export.

## Dimensions and axes

Source units: 16 per block, +X right, +Y up, -Z toward muzzle. Neutral dimensions
are 79.8 long x 31.82 wide x 30.98 high units (4.9875 x 1.98875 x 1.93625 blocks).
Ground origin `(0,0,0)`, muzzle `(0,26,-35.8)`, trunnion pivot `(0,26,-7)`,
traverse bearing `(0,12,-7)`, wheel pivots `(+/-13.6,10,-7)`.
The runtime block-origin offset is `(1,0,2.25)` blocks before cardinal rotation
about the root block center, so the neutral model fits a 2 x 5 cell grid.

`cannon_root` owns fixed `carriage` (trails/axle/wheels) and moving `aim_yaw`.
The latter owns `upper_cradle` and `barrel_pitch_pivot`. The pitch pivot owns
`barrel_recoil`, which owns `barrel`, `ignition_point`, and `muzzle_socket`.
`projectile_spawn` and `muzzle_flash` follow the muzzle socket. Wheels are separate
groups. No recoil, wheel movement, firing, or gameplay aim is implemented.

The art poses +/-8 degrees yaw and 0..30 degrees elevation are validation poses,
not final gameplay ranges. At elevation the model exceeds two blocks high and
slightly exceeds its neutral front boundary; see the audit. C03 must validate
continuous swept clearance and per-cell collision rather than assume 20 cells
alone cover every moving part. The preview anchor has no physical collision.

## Reproduce and verify

From the actual patch-19 worktree:

```powershell
python -B tools/cannon/build_cannon_art.py --check
python -B tools/cannon/render_cannon_art.py
python -B tools/cannon/audit_cannon_clearance.py
```

The generator refuses a stale native export when source geometry no longer
matches. After a deliberate geometry edit, export the updated source to a new
reviewable native file, compare it, then update the runtime and manifests through
the generator. Do not claim native export validation based only on JSON parsing.
The native exporter rounds to five decimal places; comparison tolerance is
0.000011 model units. Names, hierarchy, cube counts, rotations, UVs and pivots
are checked. Exporter visibility bounds may differ from the finite Java frustum.

The art preview is implemented only in the jar-excluded development `gametest`
package. `-PcannonArtPreview=true` enables it. The guarded native driver refuses
unmarked/published worlds and runs only in the disposable `Appliance Cannon C01`
copy made by `tools/cannon/prepare_c01_fixture.py`. It creates no cannon item,
deed, crafting recipe, projectile, inventory transaction or production placement.
Recorded pixels and checks belong to `docs/cannon/C01_RESULT.md`.
