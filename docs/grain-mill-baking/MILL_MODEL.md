# Supplied mill integration

The five raw source files are preserved byte-for-byte under `content/grain_mill/source`; `source-manifest.json` records their original absolute source location and hashes. The installed Blockbench GeckoLib exporter cannot open the raw `animated_entity_model` format directly. The working-copy generator converts that format, applies uniform 0.81 scale and a base/pivot correction, brings in the four supplied grain surfaces, adds an attached oak mode lever, and retimes the supplied mechanical loop to five seconds. It does not alter the originals.

`content/grain_mill/native-export` contains actual native Blockbench geometry/animation exports and its separate saved project. Its manifest records the successful export and unchanged 64×64 source atlas. Earlier rejected lever views are retained as explicitly named evidence. The final static source view is `evidence/m3-blockbench-attached-lever.png`.

`tools/integrate_grain_mill_exports.py` verifies those native hashes before producing runtime resources. Its only geometry derivative keeps the upward supplied UV face on each zero-height fill plane; the native exporter supplied coplanar up/down faces, which conflict under a no-cull material. All other geometry values, animation bytes and texture pixels remain unchanged. `runtime-manifest.json` binds these resources. Re-run an actual Blockbench export and update its manifest when the authored geometry changes; do not relabel a script-created export as native evidence.

The audited source bounds, including every animated extremum and both lever positions, fit model units [0,0,0]..[32,48,48]. The 83 collision boxes follow static solids and mechanical sweeps; grain fill and falling grain are visual surfaces. The generated cached per-member shapes are clipped to the eighteen reserved cells and use `MillGeometry`'s same block-centred rotation. A finite rotated installation AABB supplies the renderer's frustum bounds. Ordinary packed sky/block light is retained.

The root's redacted tracking state supplies mode, count, busy/paused state, epoch and elapsed job phase. Complete paid stacks and ownership stay on the server. Rendering may interpolate a bounded interval from a received work snapshot, including its observed server pace; wall time cannot advance processing, rest, payment or saved exposure. Idle machines have no recurring work tick. Four independently named fill bones are explicitly hidden/shown on every model draw to avoid state leaking between installations.

## Native Minecraft checks still pending

Blockbench source/export and analytic bounds do not establish game appearance or animation correctness. Use a fresh development world named `Appliance Grain Baking` and the excluded `/grainfixture` scene:

- `/grainfixture prepare`: refuses an existing nonempty scene, creates four facings crossing horizontal and vertical chunk boundaries, with ordinary deed-placement transactions and deterministic fixture house IDs.
- `/grainfixture view <0..3> <front|side|back|oblique|lever|inside|boundary>`: moves only the scene owner's disposable-world camera.
- `/grainfixture fill <0..3> <0..40>`: synthetic fixture input, refuses busy/output states; review 0, 1, 10, 11, 20, 21, 30, 31 and 40.
- `/grainfixture mode <0..3>`: toggles the scene lever for visual comparison; native gameplay gesture qualification must also use the actual lever hit.

Review all facings for floor alignment, silhouette, source UVs, both lever states, empty/four fills, dark versus lit appearance, frustum culling at chunk/section boundaries, and idle stability. Working/paused/late-tracker phase requires M4 activation and separate live evidence. The fixture also honors the repository's explicitly marked loopback dedicated qualification convention; it cannot run on an ordinary external server and is excluded from production artifacts.
