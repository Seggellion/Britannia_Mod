# Shallow closed flour stacks — Patch19 /0.1.9

The correction is based on clean local patch-19 `6a5df99e1298baac8d636aba4b10d9c084d45a2a` in verified `tmp/medallion-patch19-port`. Isolated feature: `codex/patch19-shallow-flour-stacks` in the reused clean `tmp/flour-bags-malted-grits` worktree. Patch18 remains `92d2da37b059f6170cc6329333ffaaa4c7977f58` with13 preexisting untracked entries. Local Patch19 merge is authorized after the gates. No remote operation or deployment.

**Feature qualified.** Final local merge and the real merged-HEAD artifact are verified separately in target `build/reports/flour-shallow-delivery.json`. The preceding artifact and failed attempts remain historical evidence.

## Geometry and world interactions

Closed horizontal brown cloth sacks are exactly16/3 (5⅓) voxels high,19.02 long and12 deep, including modest checked horizontal overhang. The weighted flat base, bulging belly, narrower shoulders, matching top contact, gathered closed mouth and restrained folds are newly authored at this height. Closed UVs preserve consistent texel density. The brown atlas, editable opened model and all20 opened meshes are unchanged from the prior integrated tree. There are no labels, flour spills or reference-image billboards. [Editable sources](../../../../content/flour-bags/README.md), [independent mesh bounds and27 export hashes](evidence/assets.json).

| Closed sacks | Occupied positions | Combined height |
|---|---|---|
|1|One|5⅓ voxels /⅓ block|
|2|One|10⅔ voxels /⅔ block|
|3|One|16 voxels /1 block|
|4|Two; three below and one above|21⅓ voxels /1⅓ blocks|

Using a closed bag on any face of a partial closed stack adds one paid bag to that position. A full three-bag target starts the fourth in the position above. The renderer draws each complete saved item at1/3-block offsets; selection/collision are cached unions of those same solids. A partial stack has no invisible full-block collision. Only three valid closed bags support another closed position above.

Sneak-empty-hand pickup returns exactly one top saved bag. Lower layers remain, synchronize and save. If a bag position rests above, lower pickup/opening refuses until that upper position is cleared. Multiple bags refuse opening with explicit separation feedback. A lone fourth bag above a closed stack must also be picked up and placed separately before opening. A standalone closed bag opens normally. Opened bags remain upright, inventory-unstackable and excluded from closed stacks and bag support. Both scoop paths and exact20-portion depletion remain; no empty sack or twenty-first portion is created. Held64-to63-plus-open20 opening, water portions, flour IDs/quality and malting/baking conversions are unchanged.

## Saved payloads and recovery

No persistent block/entity ID or block-state property is added. The existing generic host retains `Payload` as the bottom complete ItemStack; optional `AdditionalFlourBags` stores the next one or two complete opaque ItemStacks in bottom-to-top order. Types and components are never blended or rebuilt. A legacy tag without the extra list is exactly one original bag, including opened20 or partial bags and opaque legacy multi-count evidence. It is never interpreted as three or refilled/resealed. On load a support check is scheduled; unsupported old upper positions recover their actual paid contents instead of gaining invented support.

Append and pickup use the existing per-position mutation guard and complete inventory plans. Append stages an exact flour-only placement event, rechecks the inventory, host, support and authored collision, and rolls back a veto. Reentrant external removal recovers previously paid layers while excluding the unpaid staged bag. The existing saved recovery queue accepts three individual flour sacks, retaining the two-item bound for other recovery contents. Canceled drops stay owed; detach and repeated delivery preserve one claim per paid payload.

## Native qualification

**PASS:** all14 native checks and all6 unchanged1280×800 originals directly reviewed. [Comparable one/two/three/four side views](evidence/native/README.md), [review/hashes](evidence/native/review.json), [acquisition with exact saved payloads](evidence/native/acquisition.json). A real16-voxel chiseled stone-brick block and the same horizontal camera establish height. The three-bag top aligns with it; the fourth begins above. The shallow pillow silhouettes have visible folds/contact and no obvious interpenetration or floating gaps. Native opening and an actual scoop to19 retain the upright form. This side review does not claim a new above-rim view; the existing opened sources/atlas and twenty fill meshes are byte-identical to the earlier full visual qualification.

The actual Minecraft1.21.1 /NeoForge21.1.72 development client uses ordinary look packets, vanilla `Minecraft.startUseItem` and real C2S Adventure placement, opening, pickup and scooping. Both client and server payloads must match. Native outline/collider top rays and actual `noCollision` probes confirm all three heights and empty space above them. Both multi-bag and upper-single opening refusals, supporting-position pickup refusal, mixed exact top pickups and opened-stack exclusion pass. The client saves and exits normally.

Every2,989 production class and7,688 shipped resource is frozen in [the runtime manifest](evidence/qualified-runtime.json), to be checked exhaustively against the real final JAR. [Compared with the previous artifact](evidence/production-delta.json), exactly7 production classes and2 resources change; no production class is added/removed. The two changed resources are the closed mesh and English interaction messages. Development fixtures are excluded from packaging. This is not a retail-launcher run.

## Executed gates and remaining steps

| Gate | Actual current result |
|---|---|
|Initial focused units|18/18 in4 suites; zero failures/errors/skips; before final recovery/guard compilation|
|Scoped sack resources|0 errors /0 warnings;14,221 unrelated findings suppressed|
|Editable exports and unchanged opened assets|27 declared hashes match;22 opened/source/atlas files unchanged|
|Focused registered world v3|PASS23/23, including18 retained and5 new cases;3m5; precedes the final upper-single opening guard|
|Final native v3|PASS14 checks /6 directly reviewed originals; normal exit;3m46|
|Final expanded world v4|PASS89/89, zero failures; final guard and both complete food loops;7m20|
|Normal dedicated two-JVM restart|PASS both write/read probes, exact seven states plus packed mixed stack/player/drop, subsequent pickup/replacement/scoop, paused food/rest/water|
|Full units / clean feature package|PASS4,676 tests /582 suites, zero failures/errors,23 conditional skips; build/verifyDeployableJar/artifactIdentity3m20; all2,989 native classes and7,688 resources match|
|Authorized local integration / final HEAD package|Final generated target `build/reports/flour-shallow-delivery.json` records actual merge, ancestry, final clean build and SHA256|

The focused world checks cover mixed components,1/2/3/4 heights, side/top placement, one-top pickup, multi-open refusal, opened exclusions, actual host/update serialization, old singleton/partial migration, four-bag support cascade, canceled recovery, append veto/reentrant removal, equal-ID logical actors and concurrent/replayed use. The normal restart fixture additionally checks seven exact world/chest states including a legacy closed singleton and legacy partial, a packed mixed four-bag tower, actual playerdata and an actual saved ItemEntity, then pickup/replacement and one paid scoop after reboot.

Earlier attempts remain evidence: world v1 lacked the new generated test structure; v2 had six side-face/old-fixture failures, corrected by bag-targeted append and explicit count assertions. Native v1 acquired all four height images but its pickup input/eye-height fixture failed. Native v2 did not qualify first placement. The final driver lets live crouch/aim and ordinary look packets settle before vanilla use, with dispatch ray diagnostics; all14 checks then pass. No failed attempt is represented as passing.

[Final world report](evidence/world-v4.json) and [normal dedicated restart review](evidence/dedicated-restart/review.json) retain the actual results. The temporary drop-only entity tracking ticket was removed and queried absent. All QA clients/servers are normally stopped. Full units and clean source packaging now pass at the clean feature source below. The authorized integration and rebuilt final artifact are sealed in the target delivery receipt.

Clean feature source: `af4661c3bd5a58b2bbc14f417fe45d7fb4ab4dbe`. [Package audit](evidence/feature-package.json), [full units and all conditional skips](evidence/feature-units.json), [complete build log](evidence/feature-build.txt.gz). Historical feature JAR:38,356,649 bytes, SHA256 `141a99acd18319c97f746da9414e081efac325649928b1155ba3ff0ebd29d177`; this is superseded by the real final merged-HEAD artifact. This qualification-record commit changes only documentation/evidence, not production bytes or assets.
