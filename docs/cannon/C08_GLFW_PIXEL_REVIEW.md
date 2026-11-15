# C08 GLFW follow-up: native pixel review

All **11 unique original 1280×800 game PNGs** in the follow-up were opened and
reviewed directly. They are native F2 captures, without resizing, retouching or
synthetic substitutions. Before-restart copies retain the same original bytes.
The complete file list and SHA-256 values are in
[retail-verification.json](evidence-c08-glfw/retail-verification.json).

| Client / local capture time, 2026-11-15 | Observed result |
| --- | --- |
| Owner 11:12:47 | Actual blacksmithing cannonball panel: iron, 12 ingots, Blacksmithy 10; active ammunition icon renders. Two unrelated historical category thumbnails remain missing, as previously recorded in C08; no new asset change. |
| Owner 11:15:13 | Before restart: Loaded, three reserved charges, traverse 1, elevation 1. Controls and accepted limits render clearly. |
| Owner 11:15:53 | Daylight side view of the paid cannon. Corrected low carriage/barrel silhouette remains supported; wheels meet the floor, with no new clipping or floating geometry. |
| Owner 11:21:40 | Fresh client/server JVMs: same Loaded state, three charges and 1/1 aim. |
| Owner 11:23:52 | Native fired ball at the muzzle; barrel, trunnions, carriage and returned keg render. |
| Owner 11:24:31 | First flight tick: a separate spherical projectile visibly ahead of the muzzle, with normal firing particles. Original distant cannon remains present. |
| Owner 11:27:30 | Actual single-ball pile on the ground after paid deed recovery. |
| Owner 11:28:23 | Final normal inventory: original ball, recovered deed, remaining powder and existing equipment render correctly. |
| Guest 11:12:14 | Independent ordinary player sees the owner at the anvil and preserved original cannon. |
| Guest 11:16:58 | Independent front/isometric view of the new paid cannon before restart, showing the accepted carriage/barrel support. |
| Guest 11:25:22 | Opposite-side first-tick view: same projectile between the fired cannon and owner; coherent muzzle particles and unchanged geometry. |

The follow-up rechecks actual packaged rendering and synchronization. The full
48-pose C01-R1/C08 geometry gallery and its original pixel acceptance remain in
[C08_PIXEL_REVIEW.md](C08_PIXEL_REVIEW.md); they were not rerun or rewritten here.
Exact load, components, charge use and projectile identity are established by the
independent server receipts, rather than inferred from pixels alone.
