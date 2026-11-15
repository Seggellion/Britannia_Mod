# C06 native pixel review

**PASS** — all 24 original **1280 × 800** Minecraft framebuffer PNGs from `appliance-dedicated-cannon-c06-v2` were opened individually and inspected. Files were not cropped, retouched or composited. Their original SHA-256 values are retained in each client report and the final verification receipt.

Acquisition status `ACQUIRED_PENDING_PIXEL_REVIEW` is deliberately preserved in the original client reports. This document records the subsequent pixel review; automated acquisition alone is not visual acceptance.

The positive before/after pair shows complete trunk/canopy removal with its soil retained, and the shooter's inventory visibly contains **19** Kindling. All three negative after-images retain the complete tree; negative inventories contain no kindling. The full-pack inventory shows the exact returned powder keg tooltip **3 / 4** charges and the selected flint. The four server results, full member snapshots, exact counts, entity UUID samples from both clients and zero ItemEntity checks supply the authoritative behavioral evidence alongside these pixels.

The four `ball-close` names are inherited capture labels. Frames 04 and 14 occur during the camera transition and are wide views with limited ball detail; they are not claimed as close-up projectile evidence. Frames 09 and especially 19 visibly show the round projectile. Similarly, Dev 04 captures geometry after its brief muzzle flash; the other firing frames show effects. C06's scope is tree conversion, and this does not replace C01/C05's accepted model/flight qualification. No missing-texture fallback or new cannon rendering fault was observed.

| Client | Original frame | Observation |
| --- | --- | --- |
| dev | [03-aim-controls.png](evidence-c06/native/dev/03-aim-controls.png) | Loaded; traverse 0, elevation 4; reserved keg 4 charges; controls legible. |
| dev | [04-muzzle-effects.png](evidence-c06/native/dev/04-muzzle-effects.png) | Supported cannon geometry and flint visible; this frame is after the brief flash. |
| dev | [04-inventory-after-impact.png](evidence-c06/native/dev/04-inventory-after-impact.png) | 19 Kindling visibly delivered in hotbar; returned keg in offhand; no wood/sapling clutter. |
| dev | [08-aim-controls.png](evidence-c06/native/dev/08-aim-controls.png) | Unknown-wood shot loaded at the same 0/4 aim and 4 charges. |
| dev | [09-muzzle-effects.png](evidence-c06/native/dev/09-muzzle-effects.png) | Muzzle flash/smoke and supported cannon visible. |
| dev | [09-inventory-after-impact.png](evidence-c06/native/dev/09-inventory-after-impact.png) | Returned keg and worn flint; ordinary slots empty, no kindling. |
| dev | [13-aim-controls.png](evidence-c06/native/dev/13-aim-controls.png) | Protected-tree shot loaded at 0/4; 4 reserved charges. |
| dev | [14-muzzle-effects.png](evidence-c06/native/dev/14-muzzle-effects.png) | Smoke/flash at muzzle; unchanged barrel/carriage/wheel rendering. |
| dev | [14-inventory-after-impact.png](evidence-c06/native/dev/14-inventory-after-impact.png) | Keg and flint retained; no kindling for protected tree. |
| dev | [18-aim-controls.png](evidence-c06/native/dev/18-aim-controls.png) | Full-pack scenario loaded at 0/4; aim UI remains legible. |
| dev | [19-muzzle-effects.png](evidence-c06/native/dev/19-muzzle-effects.png) | Actual flint still selected; filled hotbar/offhand; guest name visible across cannon; flash visible. |
| dev | [19-inventory-after-impact.png](evidence-c06/native/dev/19-inventory-after-impact.png) | All normal destinations occupied; keg tooltip shows 3 / 4 charges; flint retained; no kindling. |
| guest | [03-tree-before-impact.png](evidence-c06/native/guest/03-tree-before-impact.png) | Complete oak trunk/canopy above the retained soil block. |
| guest | [04-ball-close.png](evidence-c06/native/guest/04-ball-close.png) | Early wide camera transition; no reliable close-up ball detail in this frame. |
| guest | [04-tree-after-impact.png](evidence-c06/native/guest/04-tree-after-impact.png) | Complete trunk and canopy gone; original soil block and fixture roofs remain. |
| guest | [08-tree-before-impact.png](evidence-c06/native/guest/08-tree-before-impact.png) | Complete unknown oak before impact. |
| guest | [09-ball-close.png](evidence-c06/native/guest/09-ball-close.png) | Dark round ball visible ahead of cannon; wide flight view. |
| guest | [09-tree-after-impact.png](evidence-c06/native/guest/09-tree-after-impact.png) | Unknown oak trunk/canopy intact after impact. |
| guest | [13-tree-before-impact.png](evidence-c06/native/guest/13-tree-before-impact.png) | Complete protected oak before impact. |
| guest | [14-ball-close.png](evidence-c06/native/guest/14-ball-close.png) | Early wide camera transition; cannon and shooter visible, ball detail limited. |
| guest | [14-tree-after-impact.png](evidence-c06/native/guest/14-tree-after-impact.png) | Protected oak trunk/canopy remain intact. |
| guest | [18-tree-before-impact.png](evidence-c06/native/guest/18-tree-before-impact.png) | Complete recorded oak before full-pack shot. |
| guest | [19-ball-close.png](evidence-c06/native/guest/19-ball-close.png) | Clear round projectile between visible muzzle/effects and tree. |
| guest | [19-tree-after-impact.png](evidence-c06/native/guest/19-tree-after-impact.png) | Full-pack oak remains complete; no partial stump/canopy conversion. |

The first native attempt remains a separate failed fixture run; its images are not substituted for these 24 accepted frames. No browser testing was used.
