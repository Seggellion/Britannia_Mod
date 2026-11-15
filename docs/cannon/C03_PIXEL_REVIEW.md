# C03 native pixel review

**PASS**, 2026-11-14 (America/Vancouver). Codex inspected all eight original, unmodified 1280 × 800 framebuffers from the final `cannon-c03-native-v4` run and its fresh JVM restart. Acquisition reports retain their original `ACQUIRED_PENDING_PIXEL_REVIEW` status; this document records the separate completed review. Hashes and copies are sealed in [evidence-c03/verification.json](evidence-c03/verification.json) and [native](evidence-c03/native).

| Frame | Visual result |
| --- | --- |
| [placed-north](evidence-c03/native/placed-north.png) | Accepted neutral silhouette, textured iron barrel, supported trunnions, timber carriage and grounded wheels; complete in frame. |
| [placed-east](evidence-c03/native/placed-east.png) | Same geometry and texture quality in the second world orientation; background gallery objects remain separate. |
| [placed-south](evidence-c03/native/placed-south.png) | Complete barrel/carriage, correct wheel contact, no missing texture or clipped member. |
| [placed-west](evidence-c03/native/placed-west.png) | Consistent model, lighting and support; full cannon visible. |
| [cancel-dismantle](evidence-c03/native/cancel-dismantle.png) | Existing parchment dialogue layout; readable complete ASCII body and both buttons, without missing glyphs or clipping. |
| [confirm-dismantle](evidence-c03/native/confirm-dismantle.png) | Same clean shared confirmation layout before affirmative native packet. |
| [restart-east](evidence-c03/native/restart-east.png) | Production cannon still correctly rendered after a new JVM; no old removed cannon appears on the neighboring empty platform. |
| [recover-damaged](evidence-c03/native/recover-damaged.png) | Recovery command opens the same legible confirmation after the cannon's members were removed; no missing glyphs or overlapping text. |

The earlier third acquisition correctly passed functional assertions, but its two dialogue images showed an unsupported curly apostrophe. Those files and report remain preserved under `run/cannon-c03-native-v3`; plain ASCII wording and the final fourth acquisition supersede them. No screenshot was retouched to remove the defect.

The source art, texture, rig and neutral transform remain the accepted C01 assets. Independent recorded render matrices cover all four facings and the restarted east cannon; numeric acceptance uses a 0.01-block tolerance. The model photos use a common local camera angle, while recorded world-space socket coordinates establish cardinal rotation.

Scope: marked unpublished appliance-world clone, production cannon renderer and real client/server interactions. This is neutral C03 placement/recovery evidence. It makes no claim about C04 aiming, loading or firing; external housing-service persistence; retail-JAR client qualification; or C08 release acceptance.
