# C07 original native framebuffer review

**PASS** — directly opened and inspected all **41 original 1280 × 800 PNGs** from `appliance-dedicated-cannon-c07-v2`: **21 Dev**, **20 ApplianceGuest**. These are unmodified Minecraft framebuffer captures from two actually connected non-operator clients. Images were not composited, repainted, cropped or generated. Acquisition reports keep their original `ACQUIRED_PENDING_PIXEL_REVIEW` status; this document records the subsequent human-readable visual assessment.

The ordinary iron ball mesh is recognizable at its original scale. Counts one/two are distinct; the third forms the triangular base; the fourth is centered above the base. North/west/south sequences and east one/two render with consistent shapes and dark iron surfaces. No missing-model checkerboard or displaced/floating member is visible. The scoped mesh validator separately checks coplanar overlap; a still image alone is not a temporal flicker test. Collision uses enclosing boxes, so this review does not claim pixel-exact spherical picking.

Dev's two inventory captures after successful pickup show **four independent icons**, including the offhand destination, without a stack-count label. The full-pack frame has all ordinary slots except the selected hand occupied and an empty offhand: two available hands cannot hold four separate outputs. The observer confirms the four-ball pile remains. Foreign-house use visibly refuses access. The generic destruction screen names Cannonball Pile, reports four occupied contents and keeps its established Yes/No presentation. After affirmative confirmation both views show empty ground; deliberate spawn cancellation keeps the four paid items owed, so this frame does not claim successful world-drop delivery. The independent restart receipt verifies that delivery.

Early guest frames include vanilla chat-verification/social tutorial toasts at the top right; they do not cover the pile. Existing rune/status overlays remain visible even with the ordinary HUD hidden. Other-player models appear in several observer frames without covering the pile. Perspective can hide the rear base ball in some four-ball views; the paired actor/observer views and three-ball states establish the arrangement. The native JSON/server assertions, rather than pixels alone, establish exact metadata, accounting and permission outcomes.

Every filename below was opened in **both** roles under `evidence-c07/native/dev` and `evidence-c07/native/guest`, except the explicitly different inventory filenames and Dev-only confirmation. The evidence collector verifies original PNG SHA-256 against each acquisition report.

| Stage | Dev original | Guest original | Observed result |
| --- | --- | --- | --- |
| North one | `00-pile-world.png` | `00-pile-world.png` | One supported ball; hand consumed. |
| North two | `01-pile-world.png` | `01-pile-world.png` | Two touching balls. |
| North three | `02-pile-world.png` | `02-pile-world.png` | Three-ball triangular base. |
| North four | `03-pile-world.png` | `03-pile-world.png` | Centered upper ball. |
| Fifth refused | `04-pile-world.png` | `04-pile-world.png` | Four remain; fifth still in hand; clear refusal text. |
| Whole pickup | `05-inventory.png` | `05-pile-world.png` | Four independent inventory/offhand icons; ground empty. |
| West one | `06-pile-world.png` | `06-pile-world.png` | Guest places one on public ground. |
| West two | `07-pile-world.png` | `07-pile-world.png` | Two balls from west-facing placement. |
| West three | `08-pile-world.png` | `08-pile-world.png` | Rotated triangular base. |
| West four | `09-pile-world.png` | `09-pile-world.png` | Centered upper member, paired perspectives. |
| Public pickup | `10-inventory.png` | `10-pile-world.png` | Dev retrieves Guest's public pile; four icons and empty ground. |
| South one | `11-pile-world.png` | `11-pile-world.png` | One ball in the newly owned fixture house. |
| South two | `12-pile-world.png` | `12-pile-world.png` | Two balls. |
| South three | `13-pile-world.png` | `13-pile-world.png` | Rotated base, no elevated third. |
| South four | `14-pile-world.png` | `14-pile-world.png` | Fourth above base. |
| Foreign refused | `15-pile-world.png` | `15-pile-world.png` | Four remain; Guest's protection refusal is legible. |
| Full pack refused | `16-inventory.png` | `16-pile-world.png` | Stone-filled inventory, empty hands, four-ball pile remains. |
| Confirmed recovery | `17-axe-confirmation.png`, `17-pile-world.png` | `17-pile-world.png` | Readable existing Yes/No screen, then empty ground with no admitted drops. |
| East one | `18-pile-world.png` | `18-pile-world.png` | New east-facing source with one ball. |
| East two | `19-pile-world.png` | `19-pile-world.png` | Two-ball standing pile retained for restart. |

First attempt `appliance-dedicated-cannon-c07` is a failed acquisition at pickup, not part of this 41-frame PASS. Its original reports and ten early images are retained separately. The driver correction holds the production Shift key mapping before the use packet, allowing crouching eye position/aim to settle; it does not change gameplay. No browser or retail-JAR launcher was used. Broader integrated release qualification remains C08.
