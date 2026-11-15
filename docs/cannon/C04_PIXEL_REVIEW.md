# C04 native pixel review

**PASS**, 2026-11-14 (America/Vancouver). Codex inspected all eleven original, unmodified 1280 × 800 framebuffers from `cannon-c04-native`, across its first client JVM and a fresh JVM restart. Acquisition reports retain `ACQUIRED_PENDING_PIXEL_REVIEW`; this document records the separate completed visual review. Original hashes and copies are sealed in [verification.json](evidence-c04/verification.json) and [native](evidence-c04/native).

| Frame | Visual result |
| --- | --- |
| [empty-controls](evidence-c04/native/empty-controls.png) | Complete oak/brass control screen; angle, load and powder status and all hints fit. Lower elevation button is disabled at zero. |
| [loaded-aim-controls](evidence-c04/native/loaded-aim-controls.png) | Actual menu shows loaded state, four reserved powder charges, three degrees traverse and five degrees elevation after native button packets. No clipped text or controls. |
| [cancel-unload](evidence-c04/native/cancel-unload.png) | Existing parchment confirmation layout, readable complete ASCII text and both buttons. |
| [confirm-unload](evidence-c04/native/confirm-unload.png) | Same clean confirmation layout before the actual affirmative packet returns the exact paid inputs. |
| [aim-north](evidence-c04/native/aim-north.png) | Full production cannon at -8 degrees traverse and 30 degrees elevation; textured barrel, trunnions, carriage and wheels remain coherent. |
| [aim-east](evidence-c04/native/aim-east.png) | Full cannon at +8/30 in the second cardinal orientation, without missing texture or clipped model. |
| [aim-south](evidence-c04/native/aim-south.png) | Full cannon at -8/15, with consistent cradle and barrel articulation. |
| [aim-west](evidence-c04/native/aim-west.png) | Full cannon at +8/0; grounded wheels and unchanged carriage silhouette. |
| [ready-without-shot](evidence-c04/native/ready-without-shot.png) | Close wheel-side interaction view with flint and steel and readable actionbar: "Cannon loaded. Firing is not available." The close camera intentionally does not frame the whole barrel. |
| [restart-loaded-aim](evidence-c04/native/restart-loaded-aim.png) | Complete elevated cannon after a new JVM; retained pose is visible and texture/model remain intact. |
| [recover-paid-load](evidence-c04/native/recover-paid-load.png) | Real damage-recovery command opens the shared parchment dialog; paid-deed/reserved-input wording and both buttons fit without missing glyphs. |

Independent recorded render matrices cover muzzle and trunnion positions for four cardinal poses and the restarted north cannon, with a 0.01-block acceptance tolerance. Unload/reload, cancellation, firing-unavailable behavior, restart identity and exact paid recovery assertions are recorded by the native driver; pixel inspection alone does not prove them.

Scope: marked unpublished clone of the existing appliance fixture, normal Adventure owner, production renderer and actual client/server interaction/menu/confirmation packets. Fixture house registrations are restored from their recorded IDs on restart; external housing-service persistence is not qualified. These runs use development classes/resources checked against the local package, not a retail-JAR launch or release qualification. No browser testing was involved.
