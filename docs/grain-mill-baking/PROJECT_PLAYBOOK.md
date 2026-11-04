# UltimaCraft — Patch 19 grain mill, malting, and baking project playbook

Original plan: 2026-11-03, America/Vancouver. The original project was integrated at `bd6ec4ac`. This maintained copy includes the owner's 2026-11-04 native-test corrections; correction verification is recorded separately in `NATIVE_FIXES_STATUS.md`.

This is the implementation plan assembled from the supplied discovery report and the owner's subsequent answers. It is not evidence that the feature exists or that any implementation check has passed. The discovery describes a Windows repository unavailable to the author of this playbook; the executing Codex session must revalidate source identities in M0.

## 1. Project location and baseline

| Subject | Discovery evidence / instruction |
|---|---|
| Repository | `C:\projects\britannia\mod\Britannia_Mod\` |
| Target | NeoForge **Patch 19 only**, mod version **0.1.9** |
| Reported Patch 19 worktree | `C:\projects\britannia\mod\Britannia_Mod\tmp\medallion-patch19-port` |
| Reported Patch 19 HEAD | `88631da351010f6d689adb1221c51e0c32305044` |
| Outer checkout | Discovery found **patch-18**, not the implementation target |
| Discovery report | `docs/discovery/PATCH_19_GRAIN_MILL_AND_BAKING_DISCOVERY.md`, relative to the actual Patch 19 worktree |
| Supplied mill source | `C:\projects\britannia\raw fiels\grain_mill` — preserve this exact spelling |
| Reported toolchain | Minecraft 1.21.1; NeoForge 21.1.72; GeckoLib 4.6.6; Java 21; Gradle 8.9 |
| Deployable artifact contract | `build/libs/britannia_mod-0.1.9-all.jar`; preserve version and provenance gates |

Read applicable `AGENTS.md` files and current source before modifying the target. Patch 19 was 60 commits ahead of its cached tracking ref during discovery; that is historical local evidence, not current remote status. Do not replace local work with a remote-tracking snapshot or move another checkout to obtain a clean tree.

No Fabric, launcher, website, Patch 18, external economy service, or beer-brewing implementation belongs to this project. Local milestone work and checks are the implementation scope; publishing, deployment, remote pushes, and merging into another patch require a separate instruction. Do not start unrelated harness tasks or advance existing Quest milestones.

## 2. Confirmed requirements

The following owner decisions supersede conflicting recommendations in discovery, especially its five-cereal scope, guaranteed harvest, proposed 1:1 coarse recipes, ordinary mill-item placement, and shorter bread timings.

### 2.1 Grains and harvesting

| Included grain | Required harvested display name | Identity rule |
|---|---|---|
| Barley | Sheaf of Barley | Preserve existing item/crop/seed IDs |
| Oats | Sheaf of Oats | Preserve existing IDs; flour adjective may remain Oat |
| Rye | Sheaf of Rye | Preserve existing IDs |
| Corn | Sheaf of Corn | Preserve existing IDs and unrelated food/seed behavior |
| Vanilla wheat | Sheaf of Wheat | Include vanilla crop/item paths; preserve `minecraft:wheat` identity |
| Britannia Wheat, custom | Sheaf of Britannia Wheat | Locate and document its actual crop/item identity before changing it |

**Rice is excluded.** Mustard, beans, flax, nightshade, sorghum, and quinoa are not implicitly included because a tool helper or existing bread name mentions them.

Each successful mature harvest of an included grain yields exactly **one sheaf**. **Retain existing farming success/failure chances and their existing failure consequences.** A failed harvest may still produce no grain. Preserve tool, skill, maturity, permission, seed, straw, and crop-cycle rules unless a directly necessary change is documented. Do not introduce a new failure roll into a vanilla harvest path that previously had none. Fortune must not multiply the sheaf product; seed behavior remains separate.

Britannia Wheat is a genuine evidence gap: discovery found a custom-soil wheat definition emitting vanilla wheat, but did not establish a separate custom wheat product. M0 must determine whether this is the owner's Britannia Wheat or whether another definition/item exists. Do not silently collapse the two requested wheat identities, invent a duplicate crop, rename planted crop IDs, or convert all old vanilla wheat into custom wheat. If source evidence cannot resolve that distinction, isolate the wheat-specific identity/migration decision and continue independent work; it is not a reason to discard the other five included grains.

### 2.2 Mill

| Property | Required behavior |
|---|---|
| Size | **2 wide × 3 deep × 3 high**, preserving supplied-model proportions |
| Facing | Four horizontal facings, with identical transforms for parts, hits, collision, lever, fill, and animation |
| Placement/recovery | **Deed**, player placement in an owned house, **axe re-deeding like ovens**; retain current admin exceptions through existing authorization |
| Processing | Hold empty-hand Use on the body: six-tick recognition, then **100 eligible server ticks** per ten-item batch. Release cancels and refunds exact incomplete escrow. |
| Mode | Preserve the physical oak lever. A short empty-hand body tap opens an oak view screen; both controls select the same server-side **FINE / COARSE** mode. Neither starts work. |
| Fill | Empty, quarter, half, three-quarter, full, based on stored unprocessed input |
| Assets | Adapt the supplied source model and four fill planes; use its mechanical animation as the starting point |

| Recipe | Input | Mode | Output |
|---|---:|---|---|
| Flour, separately for every included grain | 10 same-grain sheaves | Fine | 1 Bag of that grain's Flour, **20 flour portions** |
| Cracked grain, separately for every included grain | 10 same-grain sheaves | Coarse | **1 bag** of that grain's cracked grain |
| Brewing grist | **10 Malted Barley items** | Coarse | **1 bag of grist** |

Do not use the discovery's provisional one-input/one-output cracked/grist recipes. Malted Barley is a separate ingredient, not ordinary barley with a display-name match. Do not allow fine-mode malt to become ordinary flour. Mixed-grain recipes are outside the contract.

### 2.3 Flour, water, and dough

| Conversion | Confirmed quantity |
|---|---|
| Full flour bag | 20 bowl-sized flour portions, enough for **20 loaves** |
| Empty bowl used with flour bag | 1 flour portion becomes 1 Bowl of that grain's Flour |
| Full pitcher | **2 full bowls of water** |
| Dough, bowl-water route | 1 flour bowl + 1 water bowl → 1 dough ball + **2 empty bowls** |
| Dough, pitcher route | 1 flour bowl + 1 bowl-equivalent from pitcher → 1 dough ball + **1 empty bowl**, retaining the pitcher |
| Pitcher use | **2 → 1 → 0** water units; the third one-unit mix refuses |
| Dough hands | Flour bowl in **main hand**, water pitcher or water bowl in **off hand** |
| Leavening | **5 minutes / 6,000 server game-time ticks** after mixing |

Dough and soaked barley can rest **anywhere while the server runs**, including containers, unloaded storage, and logged-out players' saved inventories. Movement, set-down/pickup, dimension changes, logout, and restart must not reset the timer. Server shutdown pauses elapsed server game time; there is no stopped-server wall-clock catch-up. A ready item is normalized lazily on return/use, without scanning all inventories globally.

### 2.4 Malting

**One barley sheaf + one full bowl of water → one Malted Barley**, after **five minutes soaking/resting** and **one minute drying in a lit oven**. No beer-brewing system is added.

Use the water bowl itself as the soaking container: its water is consumed by preparation, the bowl remains associated with its one barley portion until extraction/discard, and the finished process returns **one Malted Barley plus that empty bowl**. Do not require an unapproved extra bowl or create a free second container. The whole grist chain is:

| Stage | Exact accounting |
|---|---|
| Prepare ten portions | 10 barley sheaves + 10 water bowls → 10 soaking barley bowls |
| Rest | Each portion waits 6,000 running-server ticks |
| Dry | Each portion receives 1,200 eligible heated ticks in an oven |
| Extract | Total 10 Malted Barley + 10 empty bowls |
| Mill | 10 Malted Barley + coarse 100-tick job → 1 bag of grist |

### 2.5 Oven and bread

- Use existing ovens. They hold **one loaf OR one barley portion at a time**, sharing one cavity capacity. Do not add trays, extra slots, new ovens, or bulk-stack cooking.
- A loaf is a new **3D model**, visible inside the oven. Its color reflects its cooking stage and remains consistent when held or dropped.
- There are **seven numbered cooking stages**, including **two burned stages**, **plus a separate initial raw-dough state**: eight observable appearances.
- Bread becomes ideally golden at **two minutes**, first burns at **three minutes**, and remains removable at any time with cooking state preserved.
- **Light golden, golden, and dark baked** are edible; raw, early stages, and both burned stages are inedible.
- Reinsertion resumes preserved progress; removal, fuel loss, unloading, and restart do not reset cooking.

Use this evenly spaced schedule as the working implementation default, matching the confirmed two- and three-minute anchors:

| State | Appearance | Cumulative heated seconds | Cumulative heated ticks | Edible |
|---:|---|---:|---:|---|
| 0 | Raw/leavened dough | 0 | 0 | No |
| 1 | Setting, pale cream | 30 | 600 | No |
| 2 | Pale loaf | 60 | 1,200 | No |
| 3 | Light golden | 90 | 1,800 | Yes |
| 4 | Golden, ideal | **120** | **2,400** | Yes |
| 5 | Dark baked | 150 | 3,000 | Yes |
| 6 | Burned | **180** | **3,600** | No |
| 7 | Severely burned | 210 | 4,200 | No; terminal, removable |

The intermediate 30-second spacing and final 210-second burn are implementation defaults, not additional owner-supplied timings. They can be tuned through recipe data while retaining the confirmed anchors and stage count.

## 3. Working defaults and compatibility policy

These resolve routine choices for execution. They are explicitly distinguished from owner decisions so later revisions do not rewrite conversation history.

| Area | Working default |
|---|---|
| Mill input | Capacity **40 units**, one grain species or malt type at a time; preserve individual stack components internally |
| Fill | `0` if empty; otherwise `ceil(4 × count / 40)`: 1–10 quarter, 11–20 half, 21–30 three-quarter, 31–40 full; include reserved batch until completion |
| Activation | Six eligible ticks distinguish a short tap from a hold. Work then requires 100 active server ticks; continued holding may repeat only after another complete 100 ticks. No unattended progress or stale session resume. |
| Busy state | Lock mode, input, and output mutations until job finishes; require an empty output destination before starting |
| Packaging | Bags supplied with milling output; no sack ingredient. A final flour scoop consumes the bag; no new empty-sack item |
| Cracked/grist bags | Whole bag units for future consumers; do not assume 20 bread portions or author brewing recipes for them |
| Acquisition | Follow the actual oven-deed acquisition convention where one exists; do not invent a new NPC, economy backend, or price. If ovens are only admin-issued on this baseline, mirror that availability and document it |
| Re-deeding | Reuse axe confirmation and house/admin authorization. Refuse while busy or holding any input, escrow, or output; explain what must be emptied |
| Machine damage | Conservative single-owner teardown and exactly-once recovery; one recoverable mill deed, no duplicate member drops; preserve/refund unpaid input and completed output |
| UI | World interactions, oak lever, contextual action bars, translatable tooltips, sounds, and an ordinary-player `/baking help` command covering milling, malting, and baking |
| Nutrition | Reuse an appropriate existing bread's food values for the three edible stages; no new stat bonuses/penalties. Verify grain-specific baselines and current weight/healing behavior before wiring them |
| Dough/staged food | Initially max stack 1 for independently timed dough, soaking bowls, and staged loaves; full flour bags can stack, partial flour bags cannot |
| Drying completion | Stop at 1,200 heated ticks and retain a removable finished barley portion; no new barley burning/spoilage mechanic |
| Heat | Valid lit oven with positive heat advances cooking/drying at one tick per eligible tick, independent of fire level; no residual heat |
| Unloading | Mill and oven work pause while unloaded; dough/barley resting uses the shared running-server deadline and can finish in unloaded storage |
| Grain quality | Preserve grain identity/provenance; use a count-weighted quality mean without a bonus where aggregation is necessary; do not mint city provenance |
| Existing economy | Preserve old NPC manufacture and commodity IDs; prevent partial bags or staged component-bearing food being traded/contributed as fresh full units through lossy local paths |
| Rice/noncereals | No rename, yield change, or new mill recipe |
| Model scale | Uniform scale with a safety margin and base/pivot correction; retain the confirmed 2×3×3 footprint and original sources |

Milling, resting, and cooking durations use server simulation time at nominal 20 TPS. Low TPS stretches real elapsed time. Never use time-of-day or bed-sleep advancement as the elapsed clock.

## 4. Implementation contracts

### 4.1 Saved state and conservation

Use the actual 1.21.1 item-component APIs and the project's persistent-data conventions; discovery recommends versioned nested structures inside `DataComponents.CUSTOM_DATA`. Preserve unrelated quality, region, and provenance fields. Logical fields below describe a schema to implement, not existing keys or verified APIs.

| Payload | Required state |
|---|---|
| Flour bag | Grain identity; schema; remaining portions 1–20 |
| Pitcher | Numeric water units 0–2; schema; compatibility with legacy boolean |
| Flour bowl | Grain; exactly one flour portion; schema |
| Dough | Grain; immutable rest deadline on the server Overworld clock; schema; eventual loaf exposure |
| Soaking barley bowl | Grain/one paid barley unit; immutable rest deadline; drying exposure; schema; associated bowl |
| Loaf | Grain; saved heated ticks; derived/validated stage; recipe/schema interpretation |
| Mill controller | Installation identity, orientation, complete input/output stacks, escrow, mode, recipe snapshot, job epoch, elapsed work, teardown state |

Every hand interaction must plan all deductions and returned containers, preflight available destinations, revalidate live hands on the server, and commit once. A client prediction, off-hand duplicate dispatch, held press, canceled drop, full inventory, or second player must not grant a second output. Refuse safely before payment if all outputs cannot be delivered.

One scoop from 64 full flour bags yields **63 full bags + one 19-portion bag + one flour bowl**. Never put a 19-portion counter on the entire 64-stack. Full-bag split/depletion, partial-bag transfers and generic placed-item payloads must preserve exact quantities.

Known legacy flour/oat/rye flour without the new schema can read as full 20-portion bags of their verified species. Mark/version touched items so a partly used bag cannot later be treated as unmarked/full. Existing `FilledWithWater=true` maps to two pitcher units only when numeric schema is absent. Numeric one plus legacy true remains one. Unknown schemas, illegal counts, and malformed data retain recovery evidence and refuse mutation; they never grant a fresh bag, refill, or finished food.

Legacy vanilla/custom bread remains compatible. New staged loaves can use a dedicated item identity carrying grain/stage; old ready-made bread must not gain a new rebaking/refund conversion. Commodity keys and planted crop IDs remain stable.

### 4.2 Mill transactions, structure, and assets

Use one rendered controller and matching member blocks across 18 reserved cells. Apply one local transform to every facing. Preflight all cells, support, ownership, world bounds, entities, fluids, replaceability, and existing claims before consuming a deed. A veto leaves the deed and world intact. Reuse existing deed/confirmation/authorization infrastructure through narrow adapters rather than copying an appliance's entire chimney/roof journal into the mill.

At activation capture the valid ten-item batch, resolved output, mode, recipe identity, and duration in saved escrow. At tick 99 there is no new output; at tick 100 consume that escrow and store the captured result exactly once. A recipe reload cannot substitute a different output for a committed job. Unload/restart saves elapsed work; safe cancellation returns the exact unfinished input rather than an unearned product. Breaking any member resolves the same installation, with deferred verified cleanup for unloaded members and no deletion of unrelated replacement blocks.

The raw source contains a main Blockbench model, four separate fill-plane projects, an embedded 64×64 texture, and an approximately 4.20833-second animation. Default dimensions exceed three blocks high. Preserve source files/hashes; work on copies. Merge fill surfaces into separately named, mutually exclusive parts, add a real mode lever, correct scale/pivots/base height, and adapt the mechanical loop to a five-second job. Inspect export compatibility for arbitrary cube rotations/non-box UVs; extension alone does not prove compatibility.

All moving geometry and the new lever must remain inside the confirmed footprint. Maintain normal lighting, honest static collision, correct render bounds, no motion while idle, and correct animation phase for late trackers. Do not use constant fullbright, per-frame packets, or a whole-model redesign to avoid fitting the supplied asset.

### 4.3 Hand preparation and resting

Reuse the shared hand-recipe planner/commit dispatcher. Flour mixing enforces the confirmed hand order and supplies swap guidance. Flour bowls integrate with the existing 60-tick emptying interaction and press latch: completing a scoop must not immediately empty the newly created bowl during the same press. Discarding flour returns its one empty bowl without refunding flour or firing fertile-dirt quest facts.

For malting, combine a barley sheaf with a water bowl into one soaking bowl. The water bowl becomes the soaking container; do not return an empty bowl at that step as well. Set the rest deadline after successful payment. Water-pitcher use directly on barley is not required because it supplies no bowl container; do not manufacture a bowl to support that shortcut.

Use one Overworld game-time deadline policy for dough and barley. At 5,999 ticks the portion is still resting; at 6,000 it is ready. Store full components through hand changes, generic set-down/pickup, inventory/container moves, and logout. Client tooltips may approximate remaining time; server validation decides readiness. Resting dough cannot bake, and unready barley cannot dry.

All well/source/barrel/trough pitcher refills must use the same two-unit semantics. Prevent the existing juice press accepting a water-filled pitcher as empty. Because the reported pitcher block lacks saved water contents, either preserve numeric contents through a verified block/loot roundtrip or, for the narrow initial implementation, refuse placement of a nonempty pitcher with clear guidance. Empty-pitcher placement and juice/wine behavior remain covered by regression checks.

### 4.4 One-item oven content

Discovery found existing structure, fuel, heat, fire rendering, and a real cavity, but **no food inventory, cooking recipes, timer, or extraction transaction**. New cooking is feature work, not a recolor of existing bread logic.

Implement one ordinary cooking-content block/entity inside the existing cavity, owning one complete paid payload of either loaf or barley bowl. Use saved oven-geometry helpers to find valid cavities and current installation/heat; do not hardcode only new placements. The current low vault requires a short honest shape. Preserve cake, pot, oven masonry, fuel, flue, ownership, saved installation journals, and occupied-cavity re-deed refusal.

Leavened dough enters as loaf state zero. Rested barley enters as a bowl with zero or preserved drying exposure. Both query a valid loaded lit oven; heat loss and unloading pause exposure. Removal before completion returns the exact paid food/container state and progress. Removal at a stage boundary normalizes exposure to the transaction tick first. Reinsertion resumes, including a partly dried barley bowl. Rest clocks and heat clocks must not substitute for each other.

Completed barley extraction returns exactly one Malted Barley and one empty bowl. Normal extraction, breaking, support loss, and interrupted delivery must share an exactly-once claim path. Bread terminal burn remains removable forever. No output is periodically reissued just because a completed payload remains in the cavity.

Interact with the food itself for removal: shift-empty-hand use on oven masonry already extinguishes the fire. Validate house/oven rights and physical reach on food interactions as well as mill controls. A full inventory leaves contents in place. An occupied cavity refuses a second bread/barley item even if the second item matches.

Author a short 3D loaf with visible scoring and eight distinguishable appearances. Use per-draw immutable stage textures/materials or a suitable tint; adjacent ovens at different stages must remain independent. The same resolver drives in-oven, held, and dropped visuals. Add barley-bowl soaking/ready/dry visuals and full/half/empty pitcher visuals without assuming an unused existing texture is already wired to runtime state.

## 5. Milestones and review boundaries

All milestones begin **NOT STARTED**. Their checks are **NOT RUN**. Each milestone records changed files, current HEAD, actual commands/results, visual evidence where relevant, and remaining issues. Complete focused validation and a review of conservation/save/permission behavior before continuing to dependent work. Resolve relevant failures within that milestone; never turn a blocked or unexecuted check into PASS.

### M0 — Revalidate target and prepare execution

**Result:** a current Patch 19 baseline and concrete execution map, without feature changes yet.

Read the discovery report, this playbook, `AGENTS.md`, current status/HEAD/worktrees, versions and packaging tasks. Reconcile changes since the discovery SHA without overwriting them. Locate Britannia Wheat, map both wheat harvest paths and flour identities, and document any genuine semantic-split/migration requirement. Verify native model/export tooling and the actual deed acquisition/confirmation hooks. Resolve the reported Java PATH/Gradle-cache access limitation using ordinary authorized tooling; no global environment rewrites or gate bypasses.

**Gate:** target identity recorded; six-grain mapping complete or a precisely isolated wheat blocker; focused baseline results honestly recorded; source/export and native QA prerequisites identified. Keep a requirement-to-milestone ledger and implementation status document under existing documentation conventions. No unrelated branch integration.

### M1 — Grain names and successful-harvest quantities

**Result:** the first production feature change is the requested grain rename/yield contract.

Likely touchpoints: `farming/CropRegistry.java`, `FarmingBlock`/harvest service seams, corn segment forwarding, vanilla wheat harvest integration, existing item registration only if a verified semantic split needs it, language/help, yield-dependent tests and quest facts.

Preserve success probabilities and failure consequences; success emits one selected grain product. Keep rice/noncereals, seeds, straw, existing commodity/crop IDs and unrelated corn behavior intact. Document any vanilla naming/resource override narrowly.

**Gate:** every included harvest path, failure, refusal, maturity, seed/straw, tall-corn duplicate call, Fortune and old-save identity case. Mill work must not mask an incomplete grain contract.

### M2 — Portion data, water migration, and ingredient identities

**Result:** saved quantities and new ingredient/output identities exist with conservative legacy behavior.

Introduce the six-grain identity map, versioned portion/time/exposure validators, flour bag 20-unit contract, pitcher 2/1/0 migration, new flour/cracked bags where needed, Malted Barley, grist bag, flour bowl, dough and soaking-bowl identities. Registry names for new items follow verified project conventions; this document does not claim they already exist. Implement or expose pure planners for stack splitting, container returns and capacity checks. Update all relevant pitcher refill/read paths and narrow empty-pitcher predicates.

**Gate:** legacy versus numeric precedence, malformed schema retention, partial-bag max count, full-stack scoop accounting, zero-water/no-refill behavior, quality preservation and inventory/container/placed-item roundtrips. No player-facing shortcut grants free finished ingredients.

### M3 — Supplied mill assets, deed lifecycle, and controls

**Result:** a correctly placed 2×3×3 machine with all facings, grain fill, visible oak mode lever and safe deed recovery.

Likely touchpoints: new mill block/member/controller classes, deed item and acquisition seam, existing appliance/decorative placement and confirmation adapters, client setup, GeckoLib model/renderer/controller, authored source copies, geometry/animation/PNG exports, blockstates, item visuals and translations.

Adapt the supplied model as section 4.2 requires. Show five fill states against stored input; keep their count independent of animation phase. Make insertion, tap inspection, physical lever and held body controls reachable at normal player height. Completed flour/cracked/grist bags dispense automatically at an oriented, clear front outlet; canceled or blocked delivery retains one paid pending bag for retry. Return unused input through the view screen; there is no manual output extraction. Ordinary attacks produce no structural damage, particles, cracks or swings in any game mode, including controllers and installed legacy chimneys. Re-deeding with a job or contents refuses with useful feedback; empty authorized axe confirmation recovers exactly one deed.

**Gate:** 18-cell transactional placement, all facings, obstructions/support/rights, canceled placement, teardown/reload, collision and swept bounds, native lever/fill/light/culling review, late tracking. This milestone does not certify recipe payouts.

### M4 — Five-second milling and all bag recipes

**Result:** fine/coarse processing pays exact ten-item recipe outputs once.

Add a mode-aware recipe representation using existing serializer conventions, input/output/escrow state, scheduled active work, interruption/restart behavior and busy interactions. Implement six fine flour recipes, six coarse cracked-grain bag recipes, and ten Malted Barley to one coarse grist bag. Grist recipe mechanics can be tested with registered ingredients before M7 supplies survival malting.

**Gate:** input 9/10/11 and capacity 39/40/41, no mixed species or raw-barley substitution for malt, wrong mode, tick 0/99/100, blocked output, recipe reload snapshot, busy lever/input, restart/unload, interrupted teardown and concurrent users. Native animation lasts the five-second job and stops appropriately. Survival grist-chain acceptance remains pending M7.

### M5 — Flour scooping, dough, rest timer, and player guidance

**Result:** one flour bag becomes exactly twenty paid dough balls, with correct water and returned containers.

Likely touchpoints: shared `bowlpreparation` hand planner/dispatcher/output handling, bowl emptying allowlist and press guards, pitcher unit API, flour bowl/dough assets and translations, common-safe help/status code. Add `/baking help` as a read-only ordinary-player command with the exact recipes, main/off-hand guidance, timers, modes and oven instructions.

Implement one scoop at a time, both dough water routes, empty-bag depletion and the immutable shared rest deadline. No yeast or new preparation station. Make ready/resting state and remaining portions visible. Add the reusable one-barley-plus-water-bowl soaking plan and rest behavior for M7, preserving that bowl's ownership.

**Gate:** full stack split, no 21st flour portion, 20 dough from one bag, 20 water bowls or 10 full pitchers supply matching water; two versus one returned bowls; full inventory and repeated main/off events cannot duplicate; 5,999/6,000 rest boundary, chests/logout/unloaded storage/restart/dimension moves; existing fertile-dirt recipes, water filling and three-second emptying still work.

### M6 — Existing-oven cooking foundation and staged 3D bread

**Result:** one paid loaf cooks in the existing cavity, can be removed at every stage, and preserves appearance/progress.

Likely touchpoints: new ordinary cooking-content block/entity and item interaction service, narrow oven cavity/heat/authorization queries, shared saved exposure resolver, stage resources and 3D loaf item/content renderer, food-value/edibility integration and help messages.

Use the timing/edibility table exactly. Share one cavity between content kinds; no stack or second item can enter an occupied oven. Keep existing oven fuel and installation persistence intact. Match native geometry across saved oven versions and both materials. Reinsert a partly cooked loaf without restarting leavening or cooking exposure.

**Gate:** all eight appearances, 2,400-tick ideal golden and 3,600-tick first burn, both burns and terminal behavior, early-stage edibility refusal, partial/substage removal/reinsertion, shared capacity, heat pause, obstructed flue, reload/restart, all facings/materials, dedicated client separation and two-user extraction. Hold/drop and in-oven appearance agree.

### M7 — Barley drying and complete malting-to-grist loop

**Result:** survival players can produce Malted Barley and mill grist without a beer-brewing system.

Extend the shared one-payload cooking content to accept only soaking/resting-complete barley bowls. Dry for 1,200 eligible heated ticks, with clear appearance/status. Return the finished malt plus its one original empty bowl. Partial drying, removal/reinsertion and the shared cavity behave like section 4.4. Stop safely at completion, without inventing barley burning stages.

**Gate:** one sheaf plus one water bowl yields exactly one malt and one empty bowl after the required two timers; no unready drying; removal before/after completion; 1,199/1,200 boundary; save/load/moves; bread and malt mutually exclude one another; ten such finished malt items plus coarse milling yield one grist bag. No whole barley → grist shortcut and no accidental wine/beer recipe changes.

### M8 — Integrated compatibility, native QA, and packaging

**Result:** a reviewable Patch 19 implementation and reproducible evidence package.

Complete both full economic loops, historical save/component fixtures, repeatable rest/heat interruption cases, multi-client authorization/extraction, model alignment and representative multi-machine performance. Confirm dedicated server boot has no client-only class loading. Verify idle machines do no continuous work, no forced chunks/all-installation scans, and stage/fill updates do not become per-frame packets.

Run the required existing broader gates once focused tests pass. Build the real 0.1.9 bundled artifact through version/provenance tasks; never relabel an old jar or bypass dirty provenance to claim a release-qualified build. Record the exact final commit/tree, artifact SHA-256, actual check results, native QA evidence and remaining limitations. Provide player help and an operator migration/verification checklist. This milestone prepares a local delivery; it does not publish or deploy it.

## 6. Source anchors to revalidate

Paths below are relative to the Patch 19 worktree. Java paths use `src/main/java/com/seggellion/britannia_mod/`. Line references belong to discovery and can shift; follow the current call path.

| Area | Existing anchors |
|---|---|
| Harvest | `farming/CropRegistry.java`; `farming/FarmingHarvestService.java`; `FarmingBlock`; `block/CornStalkBlock.java`; quality calculator; item registry; language files |
| Shared hand recipes | `bowlpreparation/HandRecipeInteraction.java`, `HandRecipeRoles.java`, `BowlPreparationService.java`, `FertileDirtMixingService.java`, `BowlPreparationOutput.java` |
| Bowl hold/dispatch | `FilledPreparationBowlItem`, `BowlEmptyingService`, `BowlEmptyingInteractionGuard`, `BowlEmptyingPressState`; relevant event/mixin guards |
| Pitchers | `item/PitcherItem.java`; water-source/well/barrel/trough interaction paths; `block/PitcherBlock.java`; `block/JuicePressBlock.java` |
| Ovens | `appliance/ApplianceInteraction.java`, `ApplianceService`, `ApplianceGeometry`, `ApplianceContentFit`, `ApplianceFuel`, `ApplianceHeat`; oven block entity and content-fit events |
| Multiblock/render precedent | `DecorativeMultiblockBlock`/item; appliance placement transaction; LargeForge model/renderer/entity; client setup |
| Placed item preservation | `grabbyhands/blockentity/GrabbyPlacedItemBlockEntity.java` and eligibility/tag paths |
| Economy dependencies | `economy/MerchantRecipes.java`, catalog/economy service, commodity mappings, supported produce resources; inspect only actual affected local call paths |

The supplied report is the detailed evidence map. Treat its absence findings as bounded to that snapshot: search current source before adding a supposedly missing class/item.

## 7. Verification commands and evidence

These commands come from discovery and are **planned checks, not completed results**. Revalidate task/property names in M0. Run from the verified Patch 19 worktree, with an installed Java 21 selected process-locally. Discovery's inherited Java resolved to an Oracle Java 8 shim; its attempted focused tests then failed before execution on a Gradle cache `.zip.lck` access denial. No fresh test baseline passed in that run.

```powershell
# Discovery's working JDK location; verify it still exists before using it.
$env:JAVA_HOME = 'C:\Program Files\Eclipse Adoptium\jdk-21.0.9.10-hotspot'

# Existing focused regressions. Use --offline only if required dependencies are cached.
.\gradlew.bat test --tests 'com.seggellion.britannia_mod.bowlpreparation.*' --tests 'com.seggellion.britannia_mod.farming.FarmingHarvestServiceTest' --tests 'com.seggellion.britannia_mod.appliance.ApplianceFuelTest' --tests 'com.seggellion.britannia_mod.appliance.ApplianceHeatTest' --offline --no-daemon --no-configuration-cache --console=plain

.\gradlew.bat test --tests 'com.seggellion.britannia_mod.structure.multiblock.MilestoneFiveUtilityTest' --no-configuration-cache --console=plain

# Existing appliance GameTests and two-process persistence fixture.
.\gradlew.bat runGameTestServer -PgameTestNamespaces=britannia_appliances -PgameTestRunDirectory=run/grain-baking-appliances --no-configuration-cache --console=plain
.\gradlew.bat runGameTestServer -PgameTestNamespaces=britannia_appliance_lifecycle -PapplianceLifecyclePhase=write -PgameTestRunDirectory=run/grain-baking-lifecycle --no-configuration-cache --console=plain
.\gradlew.bat runGameTestServer -PgameTestNamespaces=britannia_appliance_lifecycle -PapplianceLifecyclePhase=read -PgameTestRunDirectory=run/grain-baking-lifecycle --no-configuration-cache --console=plain

# Broader integration, after focused feature gates exist and pass.
.\gradlew.bat runGameTestServer -PgameTestNamespaces=britannia_mod -PgameTestRunDirectory=run/grain-baking-integration --no-configuration-cache --console=plain

# Native visual run; use disposable development data.
.\gradlew.bat runClient -PalligatorClientRunDirectory=run/grain-baking-client --no-configuration-cache --console=plain

# Existing oven resource check; extend/check scopes for actual new resource names.
python tools/validate_resources.py --scope cobblestone_oven sandstone_oven

# Final package/provenance checks on the reviewed implementation state.
.\gradlew.bat build verifyDeployableJar artifactIdentity --no-configuration-cache --console=plain
```

Add focused feature tests at real transaction, component, clock and registered-world boundaries. Select their actual class names/namespaces after creating them and record those exact commands in milestone evidence. Do not invent an already passing grain namespace or interpret a zero-test run as success. Resource checks alone cannot validate GeckoLib animation, item accounting or native appearance.

Use disposable world/client directories and the existing native fixture/dedicated qualification instructions where applicable. The old appliance visual fixture has no automatic bread/grain coverage; extend it narrowly or perform documented manual native checks. Chrome-only browser requirements apply if a browser is used; browser screenshots cannot substitute for native Minecraft animation and collision evidence.

## 8. Final acceptance ledger

Every row is initially **NOT RUN**. Attach actual test/evidence references and change status only after execution.

| ID | Required evidence |
|---|---|
| A01 | Six requested grain identities resolved; rice/noncereals untouched; successful harvest 1; existing failures retained; seed/straw and vanilla paths correct |
| A02 | Old grains/crops/flours/pitchers/ovens retain valid identities and components; explicit handling for any verified custom-wheat semantic split |
| A03 | 18-cell deed placement and authorized axe confirmation in four facings; failed placement/re-deed leaves world/items intact |
| A04 | Supplied model adapted, all five fills and oak lever states align with reachable hits/collision; active-only five-second motion and late join correct |
| A05 | Six fine ten-sheaf flour recipes; six coarse ten-sheaf cracked bags; ten-malt coarse grist bag; wrong mode/mixed/short batches refuse |
| A06 | Held mill 99/100-tick boundaries, tap/menu/lever synchronization, session loss, busy locking, exact cancellation refunds, nonresuming unload/restart, simultaneous operators and once-only automatic/pending delivery conserve exact items |
| A07 | Full bag supplies 20 bowls/dough/loaves, no 21st portion; full-stack and partial-stack accounting survives transfer/placed-item/reload |
| A08 | Pitcher 2→1→0, both dough water sources, exact bowl returns, legacy boolean migration and all refill paths; no partial-water loss through juice/placement |
| A09 | Shared hand dispatcher and 60-tick emptying guards still handle old recipes; no duplicated use or same-press loss of a new bowl |
| A10 | Dough and barley rest 5,999/6,000 ticks; storage/logout/unloaded inventories advance while server runs; stopped server/moves/restart cannot reset or accelerate |
| A11 | Eight bread appearances; golden 2,400 and first burn 3,600 heated ticks; only stages 3–5 edible; retained exact cooking exposure and appearance on removal/reinsertion |
| A12 | One shared bread/barley cavity; full/unauthorized/occupied interactions refuse; geometry/material variants and old cake/pot content preserved |
| A13 | One paid barley sheaf and one water bowl → one malt plus one empty bowl; 1,199/1,200 drying boundary, interruption, terminal completion and coarse grist loop correct |
| A14 | Both full economic loops repeated across save/reload and actual two-client races; no double payout on break/extract/canceled delivery |
| A15 | Dedicated server loads; client-only rendering isolated; normal lighting, stage tint independence, culling, active-only scheduling and bounded packet/work costs |
| A16 | Ordinary-player help, action bars, quantities/timers, main/off-hand guidance and failure messages match implemented behavior |
| A17 | Required existing regression/integration/package checks actually pass; real 0.1.9 bundled artifact identity/hash and native evidence recorded |

## 9. Ready-to-use Codex kickoff

Use the following in the Windows Codex project after making this file available there. This section is a handoff instruction, not an assertion that implementation has already begun.

```text
Implement the UltimaCraft Patch 19 grain mill, malting, and baking project using the attached PATCH_19_GRAIN_MILL_BAKING_PROJECT_PLAYBOOK.md as the controlling plan, together with the existing docs/discovery/PATCH_19_GRAIN_MILL_AND_BAKING_DISCOVERY.md.

Repository: C:\projects\britannia\mod\Britannia_Mod\
Reported Patch 19 worktree: C:\projects\britannia\mod\Britannia_Mod\tmp\medallion-patch19-port
Raw mill model: C:\projects\britannia\raw fiels\grain_mill

Read applicable AGENTS.md and both documents, verify the actual Patch 19 worktree/current HEAD, and begin M0. The outer checkout was Patch 18 during discovery; do not implement there. Preserve 0.1.9, existing work, saved identities, and the actual version/provenance gates.

Owner answers in the playbook override discovery proposals. In particular: six named grain scopes including vanilla and Britannia Wheat, rice excluded; retain harvest failure chance; all milling recipes consume ten inputs; flour bags support twenty loaves; pitcher equals two water bowls; malting is one barley plus one water bowl, five-minute rest and one-minute oven dry; bread is seven numbered stages plus raw, golden at two minutes and first burned at three; one oven item at a time; 2x3x3 mill with deed/owned-house placement and axe re-deeding.

Resolve Britannia Wheat's actual source identity in M0; do not silently equate it with vanilla wheat or invent missing implementation evidence. Use the playbook's explicit working defaults for routine choices. Work through M0–M8 in dependency order, record focused validation and reviewable milestone results, and continue without asking for approval after every routine step. Pause only a genuinely blocked dependency while progressing independent authorized work. Do not claim a gate passed unless its checks actually ran.

Complete the scoped implementation and local verification/package evidence. Keep Fabric, other patches, launcher, website, external services, and beer brewing outside scope. Do not publish, deploy, push remotely, or merge into another patch. End with the actual changed commit/tree, milestone/gate statuses, artifact identity if built, native visual evidence, and any remaining concrete blockers.
```
