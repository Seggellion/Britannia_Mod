# Appliance polish P0–P3

> **Fuel rule superseded on 2026-10-27.** The current rule is **2,400 active server ticks per tinder, ten full equivalents, 24,000 ticks total, stages 1–10 with one equivalent per stage**. The older five-minute/6,000-tick, four-unit or 64-unit instructions and results below are historical and do not govern current implementation. See [the fuel correction handoff](FUEL_CORRECTION_HANDOFF.md) and the [authoritative correction request](FUEL_CORRECTION_REQUEST_20261027.txt). This also supersedes the fuel prescriptions in the archived corrective/polish requests; their visual requirements remain applicable.


**Complete within the qualified scope.** See [POLISH_HANDOFF.md](POLISH_HANDOFF.md) for current measurements, behavior, checks, native review and limitations. The authoritative request is [POLISH_REQUEST_20261026.txt](POLISH_REQUEST_20261026.txt). Earlier M0–M8/C0–C5 records remain historical.

| Stage | Result |
| --- | --- |
| P0 inspect/pin | Clean `patch-19` baseline `962dca22e6dd0a06e3c2d13f71c375b2d20367a9`, actual `tmp/medallion-patch19-port` checkout; baseline PNGs/metadata, geometry3 dimensions, UV convention and old fuel schema pinned. |
| P1 materials/proportions | Geometry4 implemented in editable sources/generator. Sandstone linear scale 2.5×, cobble 1.35×; coherent world coordinates, nine separate cut arch stones. Mantel depth 0.25→0.5; oven floor thickness 0.125→0.5 and lower clear height 1.5→1.125; both openings remain 2 wide. Final 68 native views and all facing views reviewed, including cake/pot and real slab underside. |
| P2 capacity/behavior | Authoritative 24,000 active ticks including partial/queue; whole 6,000-tick admission; persisted bounded pending refund. Full-range normalized stages and distinct procedural motion. Full normal suite: 4,584 cases, zero failures/errors, 23 skips; 25 required appliance GameTests; separate real-JVM lifecycle write/read proofs pass. |
| P3 integrated/native | Real client controls/stoking and controlled decay pass. Ten native 160-frame recordings cover levels 1/3/5/8/10 in both kinds over ≥256 ticks and ≥12.8 seconds each; all ordered frames reviewed. Corresponding outlet views, close rare-flicker/quiet detail and independent guest root/terminal levels 10/8/5/1 verified. Clients/server saved and closed. |

Production implementation and clean package source: `d11060690c4b91f1fe85b6c32caf74511dd9753d`. The subsequent qualification change only lowers the excluded recorder camera to normal standing height and requires its expected north facing. All 243 tested production class/resource hashes still match the clean JAR; all 179 manifest resources match. Frozen build metadata identifies production bytes, not the later qualification-helper working tree.

Exact raw manifests, selected original PNGs, reviewed contact sheets, server state and exclusions are retained under [evidence/polish-final](evidence/polish-final/index.json). Full raw sequences and timestamp-based VFR videos remain at their indexed local `run/` and `build/` paths.

The initial 58-view prototype is historical: geometry resource `51b3f698…`, not the final resource `0152ab0f…`. Its continuous-looking arch prompted the final recessed-joint/cut-stone refinement. Initial mantel depth 0.475 was refined to the final 0.5. Earlier 101-focused/24-GameTest counts precede the final normal/25-GameTest run and are not added to it.

No push, merge, deployment, release bump, live-world/backend edit or cooking/temperature simulation. Version remains 0.1.8c. Chrome-only browser preference remains in force; this qualification used native Minecraft.
