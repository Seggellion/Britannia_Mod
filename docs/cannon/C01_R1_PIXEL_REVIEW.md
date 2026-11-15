# C01-R1 native pixel review

**PASS** — required cannon geometry views, visible firing, and primary C07 regression coverage. All **87 final original 1280 × 800 PNGs** were inspected: 46 cannon and 41 pile frames. This is local development-client review, with artifact equivalence checked separately.

Cannon acquisition: `appliance-dedicated-cannon-c01-r1-v3`; unchanged C07 acquisition: `appliance-dedicated-cannon-c07-c01-r1`. Original acquisition reports retain `ACQUIRED_PENDING_PIXEL_REVIEW`; this separate review records the visual decision. PNGs were not retouched, brightened, cropped or replaced. Earlier cannon attempts remain separate and are not claimed as fully approved captures.

The neutral side and same-angle north isometric are compared directly with the unchanged C01 before images and the three supplied blueprints. The barrel now sits at wheel-top height with short cheek bodies and localized bearing shoulders. Wheels, axle and trails retain their previous proportions; the long iron barrel, bands, hollow muzzle, trunnions and original materials remain recognizable. The independent measured PNG/SVG establishes the 0.02-pixel axis/top difference; perspective screenshots are not used as rulers.

The full side views at 15° and 30°, both traverse limits, combined extremes, front, top and all four primary cardinal isometrics are clear. The breech descends between the trails without terrain penetration. The native muzzle/pivot matrices agree within 0.000003051758 blocks. All four close-projectile images show the real iron sphere centered about 2.4 blocks from the spectator camera; the post-render alignment gate remains 0.995 and measures approximately 1.0.

Capture limitations: some supplemental guest cardinal images are dark; corresponding primary Dev views provide clear material and geometry coverage. The 30° operator firing close-up reaches the upper image edge, while the full 30° gallery and observer flight frames cover that pose. Stone-wall impact close-ups are dark; saved server target-state invariants establish their unchanged contents. Repeated-fire rejection text follows the intentional second ignition request after the first shot commits. These acquisition limitations do not alter the required views or the measured geometry.

C07 supplemental guest frame `04-pile-world.png` shows empty ground and is not used to establish fifth-ball refusal. Dev frame 04 visibly retains the four-ball pile and the fifth item, and server stage 04 verifies the refusal. Other guest four-ball frames corroborate the mesh. Early guest toast overlays leave the pile visible. C07 code/assets remain byte-identical; its complete native stage and restart receipts pass.

## Cannon — Dev (21 original frames)

| Original frame | Inspection |
| --- | --- |
| [00-gallery-side-0.png](evidence-c01-r1/cannon-c01-r1/dev/00-gallery-side-0.png) | Neutral side: wheel-top axis, short supported carriage, unchanged wheel/axle/trail. |
| [01-gallery-side-15.png](evidence-c01-r1/cannon-c01-r1/dev/01-gallery-side-15.png) | 15° full side: supported pivot and clear descending breech. |
| [02-gallery-side-30.png](evidence-c01-r1/cannon-c01-r1/dev/02-gallery-side-30.png) | 30° full side: complete barrel and open breech channel, no ground penetration. |
| [03-gallery-front.png](evidence-c01-r1/cannon-c01-r1/dev/03-gallery-front.png) | Front: two symmetric wheels, centered hollow bore, connected support. |
| [04-gallery-top.png](evidence-c01-r1/cannon-c01-r1/dev/04-gallery-top.png) | Top: parallel trails and bilateral carriage symmetry. |
| [05-gallery-isometric-north.png](evidence-c01-r1/cannon-c01-r1/dev/05-gallery-isometric-north.png) | Same-angle north isometric: lowered silhouette and preserved materials/details. |
| [06-gallery-isometric-east.png](evidence-c01-r1/cannon-c01-r1/dev/06-gallery-isometric-east.png) | East isometric: complete supported model and unchanged proportions. |
| [07-gallery-isometric-south.png](evidence-c01-r1/cannon-c01-r1/dev/07-gallery-isometric-south.png) | South isometric: complete supported model and unchanged proportions. |
| [08-gallery-isometric-west.png](evidence-c01-r1/cannon-c01-r1/dev/08-gallery-isometric-west.png) | West isometric: complete supported model and unchanged proportions. |
| [09-gallery-yaw-minus-8.png](evidence-c01-r1/cannon-c01-r1/dev/09-gallery-yaw-minus-8.png) | −8° traverse: barrel/support remain connected. |
| [10-gallery-yaw-plus-8.png](evidence-c01-r1/cannon-c01-r1/dev/10-gallery-yaw-plus-8.png) | +8° traverse: barrel/support remain connected. |
| [11-gallery-combined-minus.png](evidence-c01-r1/cannon-c01-r1/dev/11-gallery-combined-minus.png) | −8° / 30°: full side clearance and supported assembly. |
| [12-gallery-combined-plus.png](evidence-c01-r1/cannon-c01-r1/dev/12-gallery-combined-plus.png) | +8° / 30°: supported assembly, bore and raised barrel clear. |
| [16-aim-controls.png](evidence-c01-r1/cannon-c01-r1/dev/16-aim-controls.png) | Native menu: 0° / 0°, loaded, four reserved charges, lower limit shown. |
| [17-muzzle-effects.png](evidence-c01-r1/cannon-c01-r1/dev/17-muzzle-effects.png) | Neutral muzzle flame/smoke at corrected height; expected duplicate-use rejection text. |
| [21-aim-controls.png](evidence-c01-r1/cannon-c01-r1/dev/21-aim-controls.png) | Native menu: 0° / 30°, loaded, upper limit shown. |
| [22-muzzle-effects.png](evidence-c01-r1/cannon-c01-r1/dev/22-muzzle-effects.png) | 30° firing effects; upper edge crops the operator close-up. Full pose covered by gallery 02. |
| [26-aim-controls.png](evidence-c01-r1/cannon-c01-r1/dev/26-aim-controls.png) | Native menu: −8° / 15°, loaded, traverse limit shown. |
| [27-muzzle-effects.png](evidence-c01-r1/cannon-c01-r1/dev/27-muzzle-effects.png) | −8° / 15° muzzle effects, connected support and barrel. |
| [31-aim-controls.png](evidence-c01-r1/cannon-c01-r1/dev/31-aim-controls.png) | Native menu: +8° / 15°, loaded, traverse limit shown. |
| [32-muzzle-effects.png](evidence-c01-r1/cannon-c01-r1/dev/32-muzzle-effects.png) | +8° / 15° muzzle effects and unchanged wheel/carriage. |

## Cannon — ApplianceGuest (25 original frames)

Gallery labels name the shared server pose. This client supplies an opposite isometric view; Dev supplies the required frontal/side/top camera.

| Original frame | Inspection |
| --- | --- |
| [00-gallery-side-0.png](evidence-c01-r1/cannon-c01-r1/guest/00-gallery-side-0.png) | Supplementary opposite isometric: matching pose, supported barrel and original wheel/material proportions. |
| [01-gallery-side-15.png](evidence-c01-r1/cannon-c01-r1/guest/01-gallery-side-15.png) | Supplementary opposite isometric: matching pose, supported barrel and original wheel/material proportions. |
| [02-gallery-side-30.png](evidence-c01-r1/cannon-c01-r1/guest/02-gallery-side-30.png) | Supplementary opposite isometric: matching pose, supported barrel and original wheel/material proportions. |
| [03-gallery-front.png](evidence-c01-r1/cannon-c01-r1/guest/03-gallery-front.png) | Supplementary opposite isometric: matching pose, supported barrel and original wheel/material proportions. |
| [04-gallery-top.png](evidence-c01-r1/cannon-c01-r1/guest/04-gallery-top.png) | Supplementary opposite isometric: matching pose, supported barrel and original wheel/material proportions. |
| [05-gallery-isometric-north.png](evidence-c01-r1/cannon-c01-r1/guest/05-gallery-isometric-north.png) | Supplementary opposite isometric: matching pose, supported barrel and original wheel/material proportions. |
| [06-gallery-isometric-east.png](evidence-c01-r1/cannon-c01-r1/guest/06-gallery-isometric-east.png) | Supplementary cardinal view has dark/partial lighting; primary Dev view supplies clear coverage. Pose/socket agreement passes. |
| [07-gallery-isometric-south.png](evidence-c01-r1/cannon-c01-r1/guest/07-gallery-isometric-south.png) | Supplementary cardinal view has dark/partial lighting; primary Dev view supplies clear coverage. Pose/socket agreement passes. |
| [08-gallery-isometric-west.png](evidence-c01-r1/cannon-c01-r1/guest/08-gallery-isometric-west.png) | Supplementary cardinal view has dark/partial lighting; primary Dev view supplies clear coverage. Pose/socket agreement passes. |
| [09-gallery-yaw-minus-8.png](evidence-c01-r1/cannon-c01-r1/guest/09-gallery-yaw-minus-8.png) | Supplementary opposite isometric: matching pose, supported barrel and original wheel/material proportions. |
| [10-gallery-yaw-plus-8.png](evidence-c01-r1/cannon-c01-r1/guest/10-gallery-yaw-plus-8.png) | Supplementary opposite isometric: matching pose, supported barrel and original wheel/material proportions. |
| [11-gallery-combined-minus.png](evidence-c01-r1/cannon-c01-r1/guest/11-gallery-combined-minus.png) | Supplementary opposite isometric: matching pose, supported barrel and original wheel/material proportions. |
| [12-gallery-combined-plus.png](evidence-c01-r1/cannon-c01-r1/guest/12-gallery-combined-plus.png) | Supplementary opposite isometric: matching pose, supported barrel and original wheel/material proportions. |
| [17-ball-close.png](evidence-c01-r1/cannon-c01-r1/guest/17-ball-close.png) | Real iron sphere centered and clearly visible; strict post-render camera distance/alignment passes. |
| [17-ballistic-arc.png](evidence-c01-r1/cannon-c01-r1/guest/17-ballistic-arc.png) | Wide native flight view: projectile/smoke path agrees with recorded shot; source cannon and targets visible. |
| [17-impact-intact-target.png](evidence-c01-r1/cannon-c01-r1/guest/17-impact-intact-target.png) | Dark stone-wall impact close-up retained; target-state invariants provide integrity proof. |
| [22-ball-close.png](evidence-c01-r1/cannon-c01-r1/guest/22-ball-close.png) | Real iron sphere centered and clearly visible; strict post-render camera distance/alignment passes. |
| [22-ballistic-arc.png](evidence-c01-r1/cannon-c01-r1/guest/22-ballistic-arc.png) | Wide native flight view: projectile/smoke path agrees with recorded shot; source cannon and targets visible. |
| [22-impact-intact-target.png](evidence-c01-r1/cannon-c01-r1/guest/22-impact-intact-target.png) | Intact oak logs/leaves at maximum-elevation impact. |
| [27-ball-close.png](evidence-c01-r1/cannon-c01-r1/guest/27-ball-close.png) | Real iron sphere centered and clearly visible; strict post-render camera distance/alignment passes. |
| [27-ballistic-arc.png](evidence-c01-r1/cannon-c01-r1/guest/27-ballistic-arc.png) | Wide native flight view: projectile/smoke path agrees with recorded shot; source cannon and targets visible. |
| [27-impact-intact-target.png](evidence-c01-r1/cannon-c01-r1/guest/27-impact-intact-target.png) | Dark stone-wall impact close-up retained; target-state invariants provide integrity proof. |
| [32-ball-close.png](evidence-c01-r1/cannon-c01-r1/guest/32-ball-close.png) | Real iron sphere centered and clearly visible; strict post-render camera distance/alignment passes. |
| [32-ballistic-arc.png](evidence-c01-r1/cannon-c01-r1/guest/32-ballistic-arc.png) | Wide native flight view: projectile/smoke path agrees with recorded shot; source cannon and targets visible. |
| [32-impact-intact-target.png](evidence-c01-r1/cannon-c01-r1/guest/32-impact-intact-target.png) | Dark stone-wall impact close-up retained; target-state invariants provide integrity proof. |

## Unchanged C07 repeat — dev (21 original frames)

| Original frame | Inspection |
| --- | --- |
| [00-pile-world.png](evidence-c01-r1/cannon-c07/dev/00-pile-world.png) | Canonical iron-ball pile visible at the expected stage count; geometry/material retained. |
| [01-pile-world.png](evidence-c01-r1/cannon-c07/dev/01-pile-world.png) | Canonical iron-ball pile visible at the expected stage count; geometry/material retained. |
| [02-pile-world.png](evidence-c01-r1/cannon-c07/dev/02-pile-world.png) | Canonical iron-ball pile visible at the expected stage count; geometry/material retained. |
| [03-pile-world.png](evidence-c01-r1/cannon-c07/dev/03-pile-world.png) | Canonical iron-ball pile visible at the expected stage count; geometry/material retained. |
| [04-pile-world.png](evidence-c01-r1/cannon-c07/dev/04-pile-world.png) | Four-ball pile unchanged; fifth ball remains held and refusal message is visible. |
| [05-inventory.png](evidence-c01-r1/cannon-c07/dev/05-inventory.png) | Four separate ball icons, including offhand; no stack count or partial pickup. |
| [06-pile-world.png](evidence-c01-r1/cannon-c07/dev/06-pile-world.png) | Canonical iron-ball pile visible at the expected stage count; geometry/material retained. |
| [07-pile-world.png](evidence-c01-r1/cannon-c07/dev/07-pile-world.png) | Canonical iron-ball pile visible at the expected stage count; geometry/material retained. |
| [08-pile-world.png](evidence-c01-r1/cannon-c07/dev/08-pile-world.png) | Canonical iron-ball pile visible at the expected stage count; geometry/material retained. |
| [09-pile-world.png](evidence-c01-r1/cannon-c07/dev/09-pile-world.png) | Canonical iron-ball pile visible at the expected stage count; geometry/material retained. |
| [10-inventory.png](evidence-c01-r1/cannon-c07/dev/10-inventory.png) | Four separate ball icons, including offhand; no stack count or partial pickup. |
| [11-pile-world.png](evidence-c01-r1/cannon-c07/dev/11-pile-world.png) | Canonical iron-ball pile visible at the expected stage count; geometry/material retained. |
| [12-pile-world.png](evidence-c01-r1/cannon-c07/dev/12-pile-world.png) | Canonical iron-ball pile visible at the expected stage count; geometry/material retained. |
| [13-pile-world.png](evidence-c01-r1/cannon-c07/dev/13-pile-world.png) | Canonical iron-ball pile visible at the expected stage count; geometry/material retained. |
| [14-pile-world.png](evidence-c01-r1/cannon-c07/dev/14-pile-world.png) | Canonical iron-ball pile visible at the expected stage count; geometry/material retained. |
| [15-pile-world.png](evidence-c01-r1/cannon-c07/dev/15-pile-world.png) | Canonical iron-ball pile visible at the expected stage count; geometry/material retained. |
| [16-inventory.png](evidence-c01-r1/cannon-c07/dev/16-inventory.png) | Stone-filled pack has insufficient room for four separate balls; pickup refused. |
| [17-axe-confirmation.png](evidence-c01-r1/cannon-c07/dev/17-axe-confirmation.png) | Existing affirmative axe confirmation shows four occupied slots and warns about recovery drops. |
| [17-pile-world.png](evidence-c01-r1/cannon-c07/dev/17-pile-world.png) | Confirmed pile removed; paid balls remain queued because drop admission is deliberately cancelled. |
| [18-pile-world.png](evidence-c01-r1/cannon-c07/dev/18-pile-world.png) | Canonical iron-ball pile visible at the expected stage count; geometry/material retained. |
| [19-pile-world.png](evidence-c01-r1/cannon-c07/dev/19-pile-world.png) | Canonical iron-ball pile visible at the expected stage count; geometry/material retained. |

## Unchanged C07 repeat — guest (20 original frames)

| Original frame | Inspection |
| --- | --- |
| [00-pile-world.png](evidence-c01-r1/cannon-c07/guest/00-pile-world.png) | Canonical iron-ball pile visible at the expected stage count; geometry/material retained. |
| [01-pile-world.png](evidence-c01-r1/cannon-c07/guest/01-pile-world.png) | Canonical iron-ball pile visible at the expected stage count; geometry/material retained. |
| [02-pile-world.png](evidence-c01-r1/cannon-c07/guest/02-pile-world.png) | Canonical iron-ball pile visible at the expected stage count; geometry/material retained. |
| [03-pile-world.png](evidence-c01-r1/cannon-c07/guest/03-pile-world.png) | Canonical iron-ball pile visible at the expected stage count; geometry/material retained. |
| [04-pile-world.png](evidence-c01-r1/cannon-c07/guest/04-pile-world.png) | Supplementary snapshot limitation: empty ground. Use Dev 04 and server stage 04 for fifth refusal. |
| [05-pile-world.png](evidence-c01-r1/cannon-c07/guest/05-pile-world.png) | Empty former pile position after whole pickup or confirmed removal. |
| [06-pile-world.png](evidence-c01-r1/cannon-c07/guest/06-pile-world.png) | Canonical iron-ball pile visible at the expected stage count; geometry/material retained. |
| [07-pile-world.png](evidence-c01-r1/cannon-c07/guest/07-pile-world.png) | Canonical iron-ball pile visible at the expected stage count; geometry/material retained. |
| [08-pile-world.png](evidence-c01-r1/cannon-c07/guest/08-pile-world.png) | Canonical iron-ball pile visible at the expected stage count; geometry/material retained. |
| [09-pile-world.png](evidence-c01-r1/cannon-c07/guest/09-pile-world.png) | Canonical iron-ball pile visible at the expected stage count; geometry/material retained. |
| [10-pile-world.png](evidence-c01-r1/cannon-c07/guest/10-pile-world.png) | Empty former pile position after whole pickup or confirmed removal. |
| [11-pile-world.png](evidence-c01-r1/cannon-c07/guest/11-pile-world.png) | Canonical iron-ball pile visible at the expected stage count; geometry/material retained. |
| [12-pile-world.png](evidence-c01-r1/cannon-c07/guest/12-pile-world.png) | Canonical iron-ball pile visible at the expected stage count; geometry/material retained. |
| [13-pile-world.png](evidence-c01-r1/cannon-c07/guest/13-pile-world.png) | Canonical iron-ball pile visible at the expected stage count; geometry/material retained. |
| [14-pile-world.png](evidence-c01-r1/cannon-c07/guest/14-pile-world.png) | Canonical iron-ball pile visible at the expected stage count; geometry/material retained. |
| [15-pile-world.png](evidence-c01-r1/cannon-c07/guest/15-pile-world.png) | Foreign-house denial message; four-ball pile remains intact. |
| [16-pile-world.png](evidence-c01-r1/cannon-c07/guest/16-pile-world.png) | Four-ball pile remains while owner has insufficient inventory room. |
| [17-pile-world.png](evidence-c01-r1/cannon-c07/guest/17-pile-world.png) | Empty former pile position after whole pickup or confirmed removal. |
| [18-pile-world.png](evidence-c01-r1/cannon-c07/guest/18-pile-world.png) | Canonical iron-ball pile visible at the expected stage count; geometry/material retained. |
| [19-pile-world.png](evidence-c01-r1/cannon-c07/guest/19-pile-world.png) | Canonical iron-ball pile visible at the expected stage count; geometry/material retained. |

Both fresh dedicated restarts passed. Four cannon installations retained their saved poses/supports/empty loads and exact deed. The standing two-ball pile retained identity/components; four queued paid balls delivered exactly once, and a second delivery attempt produced no duplicates. Source-world files remain unchanged.
