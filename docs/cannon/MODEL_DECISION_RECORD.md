# C01 cannon model and export decision

2026-11-14. Target: existing `patch-19` worktree, baseline
`624a49d61769c04a61c037ce319a5abc14205dfc`, Minecraft 1.21.1,
NeoForge 21.1.72, GeckoLib 4.6.6, mod 0.1.9. Initial status was clean.
The owner approved the three supplied blueprints as sufficient reference, the
controller/member-block architecture, bounded traverse, and C01 implementation.
No original UO screenshot is required. C02 onward remains unapproved.

## Selected representation

Use an editable GeckoLib Blockbench project, exported Bedrock 1.12 geometry,
an original 256 x 256 pixel UV atlas, and a GeoBlockRenderer, following the mill.
No new library. Keep source, generated export, native Blockbench export, runtime
assets, and evidence distinct. Never overwrite C:\projects\cannon inputs.

The 16-facet barrel has a genuine open, deep bore, stepped taper, flared muzzle,
reinforcing bands, rounded breech and cascabel. Exactly two separate spoked wheels
share one axle. Long splayed timber trails preserve the side/top silhouette.
Both substantial cheeks and their trunnion caps rotate together on a compact
timber saddle/iron traverse bearing; the barrel pitches about the same visible
trunnion axis. This is the minimal support adaptation for the approved traverse,
not a rotating barrel detached from fixed cheek bearings. No modern gun mount.

## Model space and hierarchy

16 units per block. Editable source: +X right, +Y up, -Z muzzle-forward.
Origin is ground level on the longitudinal centerline, Z=0; neither wheel axis
nor trunnion axis is the origin. Pitch pivot `(0,26,-7)`, traverse pivot
`(0,12,-7)`, muzzle socket `(0,26,-35.8)`. Wheel pivots `(+/-13.6,10,-7)`.
GeckoLib's Bedrock export mirrors source X and negates X/Y cube rotations.
Native-export comparison and a real client are mandatory before certifying this.

Hierarchy: `cannon_root -> carriage` (trails, axle, wheels), and
`cannon_root -> aim_yaw -> upper_cradle` plus
`aim_yaw -> barrel_pitch_pivot -> barrel_recoil -> barrel / ignition_point /
muzzle_socket -> projectile_spawn / muzzle_flash`.
Recoil/wheel groups and sockets are prepared, not gameplay animations.

The block renderer translates the model origin to local block `(1,0,2.25)`
before applying the cardinal transform about the root block center. Neutral
geometry therefore occupies the nominal two-wide/five-long grid footprint.
The root is the front-left nominal cell facing NORTH; muzzle-forward is NORTH.
The same cardinal matrix and source-unit transform must govern future sockets.

The real client verified that convention in all four facings. GeckoLib 4.6.6's
tracked world-space accessor post-translates the root and therefore rotates that
translation; it is unsuitable for this independent world socket probe. Transform
the source socket with its tracked block-local bone matrix, then add the unrotated
world block position. This matches the common helper within 0.01 blocks, including
yaw and elevation; the original failed probe reports are retained as evidence.

## Bounds and clearance

Neutral bounds and exact dimensions are generated in
`content/cannon/geometry-audit.json`. Do not silently rescale. The neutral model
fits 80 length x 32 width x 32 height units. Sampling yaw +/-8 degrees and pitch
0..30 degrees is an **art validation domain**, not approved gameplay limits.
Elevation exceeds two blocks and needs an additional clearance layer; the muzzle
can also project slightly beyond the neutral forward boundary. C03 must reserve
the measured continuous moving envelope, reject new obstructions on aim/fire,
and define exact support/collision/ownership rules. A sampled bound alone is not
a proof of continuous collision safety.

`tools/cannon/audit_cannon_clearance.py` additionally encloses every angle in
that domain using sine/cosine intervals over all cube vertices: source bounds
`[-15.91,0.02,-37.926564] .. [15.91,44.43,44]`. This conservative bound reaches
2.776875 blocks high and about 0.121 blocks ahead of the nominal front cell.
Twelve oriented-box separation studies found no barrel/support penetration
above 0.025 model units, excluding the intentional trunnion/bearing contacts.
The continuous interval bound is a clearance enclosure, not a proof of continuous
part-to-part separation or permission to modify terrain in that envelope.

## Textures, ownership, and output scope

Original procedural walnut/oak grain, endgrain, charcoal iron, muted band wear,
dark hardware and bore regions; power-of-two atlas, per-face UVs, no downloaded
texture or extracted UO art. Geometry/textures follow the project's All Rights
Reserved license. Reference provenance stays separately recorded.

The native renderer prototype and fixture live under the existing jar-excluded
`gametest` package and are enabled only by `-PcannonArtPreview=true` in development.
They are art-only: no item/deed, player placement, paid inventory, load/fire
interactions, projectile, damage, harvesting, or recipes. Their temporary world
anchor/outline is not C03's physical member collision or ownership implementation.
