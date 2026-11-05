# Editable flour sacks

The owner images are silhouette/color references. No reference pixels are used on these models. All six flour identities share dark brown cloth, dark folds and pale cream flour; names/tooltips identify their grain, with no logos or labels.

Edit `geometry.json` for solid boxes in Minecraft pixel units and `palette.json` for pixel colors. Run `python tools/generate_flour_bag_assets.py` with the project Python/Pillow environment. It exports the original64x64 atlas, portable embedded-texture Blockbench sources,21 real vanilla item meshes, six item override forms and the matching cached world collision union. The exporter removes interior/coincident faces; each mesh consists of actual exterior 3D quads, never a reference-image billboard. Blockbench files expose the exported exterior surfaces; the JSON solids remain the simplest source for volume edits.

Closed geometry is19.02 pixels long,16/3 (5⅓) high and12 deep, with true matching flattened top/base footprints. Up to three separately saved closed bags share one world block position at1/3-block offsets; the fourth begins above. Its small overhang is checked physically at placement. Open geometry is hollow and upright, with an uneven folded rim and a paid flour surface for1-20 portions. Open bags never support another bag, including at20 portions. The renderer uses normal packed world light. `exports.json` declares exact PNG hashes and LF-normalized text hashes; run-time packaging additionally binds every production class and shipped resource to the native review.

Native evidence and actual gate status live in `docs/grain-mill-baking/flour-bags`. Earlier failed previews are retained separately. Never regenerate compiled resources while a client/server is using that build tree.
