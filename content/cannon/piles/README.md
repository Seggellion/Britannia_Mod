# Cannonball pile assets

Four ordinary baked block models reuse the accepted C02 cannonball voxel solids and C01 iron atlas. No cannonball item mesh or original atlas is edited. `cannonball_pile` has COUNT 1–4 and four horizontal facings. No new inventory item is registered.

The ball radius is 1.6 model units (0.1 blocks). Three touching base centers form an equilateral triangle; the fourth is centered above, touching all three. The one-ball and two-ball states are centered independently. All geometry fits within its single supported cell. Runtime picking/collision uses the union of the individual enclosing boxes at these same centers.

`python tools/cannon/build_c07_resources.py` deterministically exports models, sixteen blockstate variants, this directory's manifest and additive English messages. The generator takes a Boolean union of the original ball solids and emits only external faces, avoiding overlapping internal surfaces. It uses the existing Python environment's NumPy; no game dependency is added. `--check` verifies the current exports without writing them.

The manifest records original source identity, centers, element counts and all output hashes. Native framebuffer evidence and actual visual review belong under `docs/cannon/`; generator checks alone do not establish appearance.
