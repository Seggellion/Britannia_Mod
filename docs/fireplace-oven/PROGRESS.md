# Fireplace/oven progress

## Low tapered vault correction - 2026-10-27

Geometry7 is complete within the focused scope: .75-block low curved chamber, .5-block crown masonry, 2x2 exterior and real short content. All 121 focused units, 34 appliance GameTests and normal clean 0.1.9 package gates pass. All 20 final native originals were inspected, with eight exact geometry6/7 camera pairs; both materials/all facings and repaired joins pass. Four earlier native candidates were rejected and retained. The accepted client saved/exited0; both legacy fireplace compounds remain identical. See [LOW_VAULT_HANDOFF.md](LOW_VAULT_HANDOFF.md) for source/JAR identities and scope limits.

## Oven dome and body join correction � 2026-10-27

Geometry6 thickens the continuous inner vault and seats the existing chimney neck on the curved roof. Exterior height, 2x2 body, floor, 1.25 opening/firebox and old saved versions remain fixed. Refined clean source `0761d015` passes 4,602 units (0 failures/errors, 23 existing skips), 34 appliance GameTests and normal 0.1.9 packaging. Native review rejected the first overly square vault and prompted the curved refinement plus client mesh refresh. All 42 refined native frames were inspected: matched before/after content, low-vault, underside and normal-distance views for both materials plus rotated boundary side samples. Joins are continuous and the shallow roof is visibly thicker. Client saved/exited0; normal right mouse controls restored. Closing evidence-only commit preserves the clean-source JAR identity. See [current handoff](OVEN_DOME_JOIN_HANDOFF.md).

## Compact oven correction — 2026-10-27

The user's packaged gameplay check found oversized oven geometry. Oven appearance acceptance is reopened. Geometry5 targets both materials at 2×2 blocks, baking floor y=1, dome crown y=2.25, matching 1.25-block cavity/firebox openings, unchanged chimney/fireplace layouts and immutable old installations. Completed: 4,599 units (0 failures/errors, 23 existing skips), 34/34 appliance GameTests, 2/2 write + 2/2 read lifecycle, final clean 0.1.9 JAR and representative native appearance/content/restart checks. The native vault UV defect was fixed and both material side views now pass. The exact packaged client is running with normal right-click controls for the pending human recheck. See [correction handoff](COMPACT_OVEN_HANDOFF.md) for exact identities and scope.

## Packaged gameplay handoff — 2026-10-27

The unchanged prior 0.1.9 JAR was launched through the existing packaged-client SDK adapter with project outputs excluded. NeoForge discovery, bundled dependencies, actual copied-world entry and in-game hash/source identity passed. The user subsequently reported the oversized-oven defect above. See [session qualification](PACKAGED_GAMEPLAY_20261027.md) for exact artifact, evidence and backend/launcher limits.

## Confirmation and permissions correction — 2026-10-27

Completed from clean source `a070fae8a61aa15301777580b926f83648c46e02`: 4,595 unit tests/0 failures/0 errors/23 existing skips, 33/33 appliance GameTests, separate lifecycle 2/2 write + 2/2 read, actual dedicated/client warning/dismissal/Confirm/permissions and restart checks. Clean 0.1.9 bundled package is 37,641,200 bytes, SHA256 `aac71c94fc13eed1692f259ac0aa5dbf1f3bca0d16ad23b99b0418028c50f03b`; 87 production classes and 180 runtime resources match native bytes. Qualification processes saved/exited normally. The later record commit changes documentation only.

The shared Grabby axe warning now has an appliance action with read-only request, exact installation/dimension identity, server revalidation and exact-token dismissal. Appliance authority uses current server permission level 2 separately from creative economics: regular current owners need house-contained bodies and scoped exterior chimneys; a current admin creator can operate their own null-house or foreign-house installation. Native and package qualification is recorded in [the current handoff](CONFIRMATION_PERMISSIONS_HANDOFF.md), with the [authoritative request](CONFIRMATION_PERMISSIONS_REQUEST_20261027.txt) and [discovery baseline](CONFIRMATION_PERMISSIONS_DISCOVERY.md). Older milestone results below retain their historical scope and identities.


> **Fuel rule superseded on 2026-10-27.** The current rule is **2,400 active server ticks per tinder, ten full equivalents, 24,000 ticks total, stages 1–10 with one equivalent per stage**. The older five-minute/6,000-tick, four-unit or 64-unit instructions and results below are historical and do not govern current implementation. See [the fuel correction handoff](FUEL_CORRECTION_HANDOFF.md) and the [authoritative correction request](FUEL_CORRECTION_REQUEST_20261027.txt). This also supersedes the fuel prescriptions in the archived corrective/polish requests; their visual requirements remain applicable.

**Fuel correction complete:** implementation `4c652b99`; clean package and compiled fuel execution pass;4586 unit cases,27 combined GameTests plus separate-JVM read,16 native client uses, actual mouse refusal and four independent guest root/outlet pairs. See [current handoff](FUEL_CORRECTION_HANDOFF.md) for exact identities and limits.


Current qualified polish: **P0–P3 complete within the recorded scope**. See [POLISH_HANDOFF.md](POLISH_HANDOFF.md), [POLISH_PROGRESS.md](POLISH_PROGRESS.md) and the [retained native evidence index](evidence/polish-final/index.json). Geometry4, the24,000-tick cap, distinct native fire motion and separate-client root/terminal agreement are qualified there. M0–M8/C0–C5 results below remain historical.

Historical corrective results (before P0–P3): **C0–C5 complete within the recorded qualified scope**. See [C5_HANDOFF.md](C5_HANDOFF.md) and [CORRECTIVE_ACCEPTANCE.md](CORRECTIVE_ACCEPTANCE.md). The checkpoint and one-block-shaft statements below remain historical; new placement uses geometry3. All qualification clients and the disposable dedicated server saved and exited normally. No push/deployment/live-world/version change.

Authoritative playbook: `docs/ULTIMACRAFT_PATCH19_FIREPLACE_OVEN_PROJECT_PLAYBOOK.md`, v1.0, 2026-10-26, SHA256 `9b203fe4ca059ea39cef7a865263e0ad1e21739f23f5b2d749515a1ae344d902`.
Starting branch/HEAD: `patch-19` / `0efa39ea70b2c0071c4c9aaf1a32c79d7ba35b2a`. Initial worktree clean; approved project docs copied from active Patch 18 context without overwrites. Work uses explicit Patch 19 paths; app attachment is unavailable because checkout is not app-managed.

| Milestone | State | Evidence |
| --- | --- | --- |
| M0 | Passed | Approved docs/references/context verified; JDK21/Gradle task listing and baseline compile/resources PASS; baseline native menu observed. See EVIDENCE. |
| M1 | Passed with review limits | Geometry v2, both native materials/kinds/four states and8s64-frame native loop recorded; sampled-frame and periodic source review, no continuous playback/shimmer claim. |
| M2 | Visual gate open | Flat variation/BottomTexture, full/thin floors, foreign-column refusals, shipped-villa flat/thatch bays and four slope low/inside views passed. Exposed upslope seam still unverified after native capture failure. |
| M3 | Client gate open | All16 native server variant/facing intents, every-write faults/callbacks/outer veto passed; all32 actual-facing images accepted. Real client-use wire attempt remains unverified. |
| M4 | Observer gate open | Native server controls/conservation/timers/lit content and native fire/cap smoke reviewed;25 independent terminals measured. Late-joining exterior guest/neighbor observation remains unverified. |
| M5 | Passed | Both actual eviction/load orders/no forced opposite chunk; corruption/canceled payout/exact restoration/current owner; two-JVM restart plus actual DedicatedServer restart preserving four UUIDs/journals/paused5992,2894,1211,1477 ticks. |
| M6 | Implemented; M2 gate open |162 deterministic outputs/64 frames/resource closure passed; native v2 cake/pot/fuel/material and all facing body views accepted. Final roof visual gate follows M2. |
| M7 | Client/observer gate open |59 focused JUnit/18 required GameTests; clean normal4542 tests0fail23skip/packaging;100-loaded25-lit performance; actual DedicatedServer start/save/restart passed. Native client wire/late-join still unverified. |
| M8 | Partly qualified; blocked native rows |37 targeted plus clean63-view and32-facing galleries reviewed;8s native video saved. Missing exposed upslope seam, native chunk/mesh-boundary view, real client-use and late-join observations; exact blockers in EVIDENCE/ACCEPTANCE. |

No implementation milestone has passed on source inspection alone. No publishing, deployment, release-version or live-world change authorized.

Native desktop lock paused capture; user explicitly confirmed unlock and capture resumed. Builds and graphical clients are serialized after an early development-classpath race.

Latest steering: user explicitly resumed after unintended Escape and requested a wider cake chamber. Geometry v2 gives two clear blocks inside the unchanged3x3x4 oven; both materials visibly fit cake/pot while lit. Clean implementation commit deb9ed75 passed normal build and all95 final native state/facing captures. Dedicated restart passed independently. Repeated native GLFW/capture failures prevent the remaining client/observer/upslope/boundary rows; full M0-M8 completion is not claimed. Qualification processes were closed; no push/deploy/version/live-world/backend change.

## Corrective project C0–C5 (2026-10-26)
The user's corrective request is preserved byte-for-byte in CORRECTIVE_REQUEST_20261026.txt. CORRECTIVE_CONTRACT.md defines geometry3, generated material provenance, fuel levels and legacy compatibility. Earlier results below are historical baseline evidence. New C1–C5 native/integration checks remain open until recorded explicitly; old wire, late-join, exposed upslope and native boundary gaps remain open.


Corrective pre-native checkpoint: integrated94focusedJUnit/0failures,22requiredGameTests/22pass; build-appliance-corrective-gametest.log. Both deterministic asset generators and26material preparations verify with no differences. See CORRECTIVE_CONTRACT.md for resolved defects and the safe tight-villa-bay refusal. C1native appearance, client wire, late joins, boundaries, loop recordings and final C4/C5 remain unverified.

Corrective continuation checkpoint, runtime `5916270e`: C1 representative native slice reviewed, followed by the 58-frame all-material gallery on `23ff2f5d`. All fifteen actual client packet-path uses now pass, including stoking through levels 1–10 and exact 390-cell client restoration. Corrected four-variant two-JVM persistence and 100-loaded/25-lit performance checks pass. Full normal build: 4,577 tests, zero failures/errors, 23 skips; package/resource checks pass. Actual dedicated legacy load preserves four recorded footprints and 2,100 sampled surrounding block states. C4 all-facing wall/boundary capture is in progress; exposed roof joins, final native loops/settings/guest observer and legacy removal remain open. See C4_NATIVE_REVIEW.md and CORRECTIVE_ACCEPTANCE.md for scoped details; earlier open statements above describe their historical checkpoints.

## Final corrective qualification, runtime 46206daa

Both materials/kinds have mapped generated masonry, quiet baking floors and equal two-block oven openings; fireplaces have real half-block projecting hearths. New shafts are physical1.5-square with negative quarter-block bounds, retained approved wall contacts and exact composites. Legacy membership stays unchanged until owner removal/replacement.

All96 native facing/wall/boundary views and12 exposed roof/interior/exterior joins were reviewed. All320 native loop frames were inspected in order: actual fireplace band4 spans329ticks and oven10 spans347ticks, with64 distinct source frames in each resolved strip. All/Decreased/Minimal samples passed bounded production counters. The same live dedicated fireplace has native1→5→10 stoking images; the independent15-action client packet sequence passes.

Actual owner removal restored all four legacy installations, followed by validated geometry3 replacement and a real DedicatedServer stop/new-JVM restart. Four UUIDs/memberships, nine queued tinder each and paused5917/5935/5932/5908ticks were preserved exactly. A separate fresh guest identity joined after owner departure and observed all four sustained exterior plumes; server root/terminal identities match. This is spectator observation, not guest-use qualification.

Full normal build at5916270e:4,577tests,0failures/errors,23skips. Qualified package at46206daa:37,414,366bytes, SHA256998b04c03bfe98e5df7eccc13e44aedc2093f42b4bd62b31df32fa1d09bebd3f; production sources/resources unchanged. Evidence summaries are in evidence/corrective-final/. The final handoff distinguishes automated/native claims and retains the tight-villa refusal, partly occluded west interior views, sampled boundary coverage, whole-scene performance scope and ordered-frame rather than continuous-playback review. Cooking remains deferred.
