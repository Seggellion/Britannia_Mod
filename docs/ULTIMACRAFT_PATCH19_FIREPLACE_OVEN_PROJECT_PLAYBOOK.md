# UltimaCraft Patch 19 — Fireplaces, Ovens, Kindling, and Automatic Chimneys

> **Fuel rule superseded on 2026-10-27.** The current rule is **2,400 active server ticks per kindling, ten full equivalents, 24,000 ticks total, stages 1–10 with one equivalent per stage**. The older five-minute/6,000-tick, four-unit or 64-unit instructions and results below are historical and do not govern current implementation. See [the fuel correction handoff](fireplace-oven/FUEL_CORRECTION_HANDOFF.md) and the [authoritative correction request](fireplace-oven/FUEL_CORRECTION_REQUEST_20261027.txt). This also supersedes the fuel prescriptions in the archived corrective/polish requests; their visual requirements remain applicable.


Version: 1.0 · 26 October 2026 · Status: implementation playbook

Authoritative destination: `docs/ULTIMACRAFT_PATCH19_FIREPLACE_OVEN_PROJECT_PLAYBOOK.md` in the verified **`patch-19`** checkout. Companion: `docs/ULTIMACRAFT_PATCH19_FIREPLACE_OVEN_CODEX_KICKOFF.md`.

## 1. Outcome and authority

Build four usable deed-placed appliances: cobblestone fireplace, sandstone fireplace, cobblestone oven, and sandstone oven. Each automatically installs a matching one-block-wide chimney through supported floors and roofs, finishing outdoors with a roof-overlapping transition and smoke at its outlet. Kindling appears as wood in the firebox; flint and steel ignites it; each kindling provides five minutes of fire. An owner right-clicking the installation with an axe safely re-deeds it and restores displaced construction blocks.

Codex owns all production code, geometry, UV mapping, textures, animation, integration, and validation. Cooking is deferred. The oven must already accommodate separately placed visible content blocks, including future pizza or bread blocks.

Authority order: subsequent explicit user instructions; confirmed requirements below; this playbook's implementation defaults; discovery recommendations. Repository instructions still apply unless superseded by explicit user instructions. Do not treat historical defaults as new user requirements.

The source is the supplied 26 October discovery report, titled “UltimaCraft Patch 19: fireplace, oven, and automatic chimney discovery,” plus the user's later decisions. That report inspected Patch 19 at `0efa39ea70b2c0071c4c9aaf1a32c79d7ba35b2a`. This is a historical evidence pin, **not a request to reset to it**. All findings need checking against the working Patch 19 HEAD where they affect implementation. No implementation, passing build, or finished visual is claimed by this document.

### Superseded assumptions

- The original **1.5 × 1 × 2 fireplace dimensions are withdrawn**. Codex may change any appliance dimensions. Screenshots describe overall shape and architectural elements; do not derive binding dimensions or pixel-perfect proportions from them.
- The discovery's proposed 1 × 1 × 1 oven is not binding.
- The feature includes both cobblestone and sandstone, with existing sandstone textures reused.
- Generic furnace fuels and decorative infinite fire are not the selected behavior. The required fuel is kindling and the required ignition tool is flint and steel.
- Cooking mechanics, recipes, food production, and a cooking menu are out of scope. A usable oven cavity and extensible visible-content architecture are in scope now.

## 2. Confirmed requirements and acceptance IDs

| ID | Requirement | Completion evidence |
| --- | --- | --- |
| R01 | Implement on `patch-19`; preserve unrelated work | Branch/HEAD/worktree ledger and final diff |
| R02 | Four distinct kind/material variants, matching deeds and chimneys | Registry/item/resource checks; all four placed in a client scene |
| R03 | Supplied screenshots guide shape/elements; Codex chooses dimensions | Reference interpretation and dimensioned geometry specification |
| R04 | Chimney shaft has a one-block-wide masonry footprint | Model/collision/placement checks; matching material through entire route |
| R05 | Automatic vertical routing through supported floors/roof to outdoors; short exposed chimney, ten clear positions above outlet, explicit sky clearance | Tall-hall/two-story/overhang/headroom tests and exterior view |
| R06 | Roof transition overlaps roof realistically; original cells restored on owner re-deeding | Flat/slope interior/exterior captures and exact state/payload roundtrip |
| R07 | Owner right-clicks appliance with an axe to re-deed | Actual interaction path, one matching deed, no unauthorized teardown |
| R08 | Kindling item is created through a wood + axe action | Server-authoritative crafting interaction and item/durability conservation |
| R09 | Added kindling appears as wood; without kindling the firebox is empty | Empty/loaded/lit/exhausted captures for fireplace and oven |
| R10 | Flint and steel ignites only a fueled, valid installation | Interaction and invalid-state tests; appropriate tool durability |
| R11 | One kindling sustains five minutes; adding kindling extends active fire | Exact timer-boundary and feeding/reload tests |
| R12 | Smoke emits from the identified exterior chimney outlet while ignited | Toggling, late join, multiple-installation and invalidation evidence |
| R13 | High-fidelity fire with at least **32 distinct animation frames** | Source/frame validation, rendered loop recording, close and normal-distance review |
| R14 | Oven permits other blocks inside; displayed content can differ by placed block | Real cavity placement/removal and visibility of two different blocks |
| R15 | Codex supplies complete production models/textures/animation | Editable sources, runtime assets, reproducibility and real client captures |
| R16 | Cooking comes later | No cooking behavior; documented extension seam and stable cavity contract |

## 3. Adopted implementation defaults

These fill unspecified details so implementation can proceed without another questionnaire. Record justified refinements in the decision log; do not change confirmed requirements silently.

### 3.1 Placement, dimensions, and references

Use distinct public deeds for all four variants, material-aware shared geometry, horizontal facings, and server-derived anchor/orientation. Place by using a deed on a supporting top face, with the front facing the player. Integrate existing Adventure/house rules with an exact-cell exterior chimney permit. Initial normal placement is owner-house only; development creative access follows explicit existing policy. No global house-region expansion or blanket permission bypass.

Collect screenshots supplied with the kickoff into a reference manifest. Distinguish fireplace from oven and original from revised references. Describe major elements such as firebox, hood/shoulders, mantel, hearth, oven openings and chimney transition when present in the supplied images; do not invent an unseen image. Prefer the latest explicitly designated reference. If references are absent, continue environment/planner work and identify the missing references before closing the visual-design milestone; a provisional silhouette is not final reference conformity.

Codex chooses dimensioned body envelopes after analyzing references and cavity needs. Keep appliances practical at player scale. A substantial chimney collar/cap may overhang the one-block shaft; authorize and check its complete envelope. Publish the final footprint, cavity cells, interaction surfaces, shaft origin, collision, and per-facing coordinate tables before dependent geometry expands. Do not reuse the discovery's six-cell fireplace footprint after dimensions change.

### 3.2 Kindling creation and fire controls

Default creation gesture: hold an axe in the main hand and an eligible wood item in the offhand, then right-click **air**. Convert one wood item into one kindling item and apply one axe durability use under normal survival rules. Start with a project tag `tinder_wood` including dry log/wood items from the appropriate existing logs tag; inspect mod wood registration and document inclusions. Do not consume an entire stack, modify a world log, or intercept ordinary stripping, appliance re-deeding, or block use. If repository input handling requires a different narrowly scoped gesture, document the equivalent wood + axe action and prove it avoids those conflicts. No crafting GUI is required.

| Action | Server result |
| --- | --- |
| Right-click appliance with kindling | Add one unit if capacity and authority permit; show wood immediately; if burning, extend duration without an interruption |
| Right-click with flint and steel | Ignite fueled, valid installation; no fuel means refusal and no tool damage; successful ignition uses normal durability semantics |
| Sneak-right-click empty-handed | Extinguish, preserving available fuel time; explicit default control |
| Owner right-click with axe | Run whole-installation re-deeding transaction, even while burning; successful teardown stops all effects |
| Ordinary interaction elsewhere/in oven cavity | Preserve normal block/item behavior; never intercept a cavity target merely because it is inside the oven |

Handle both hands once, validate held stacks and reach on the server, and prioritize the explicit axe/kindling/flint actions over generic decoration interactions. Initial operation/refueling is owner-only; creative/operator behavior follows existing permissions, not an implicit general exception. No player damage, fire spread, or surrounding block ignition.

Default fuel accounting: `queuedTinder` plus `currentFuelTicks`; one unit is **6,000 active server ticks**, nominally 300 seconds at 20 TPS. This deliberately uses Minecraft simulation time, not an offline wall-clock timer. Pause when unloaded or invalid/extinguished; no offline catch-up. A heavily lagging server may take longer than five wall-clock minutes; report this practical limit. Maximum capacity is 64 units including a current unit, with bounded integer arithmetic. Reject extra feed without consuming it when full.

Before first ignition, kindling is queued and visibly rendered as wood. Ignition moves one unit into a 6,000-tick active budget. At zero, continue seamlessly from queued kindling if present; otherwise enter empty/unlit state and remove wood/flames/smoke. Feeding while burning adds another full unit. Reigniting a paused partial unit resumes its remaining ticks rather than consuming a second unit or resetting it to five minutes. Extinguishing/reload must never replenish fuel.

An active unit counts as present kindling/wood until exhausted; queued units can alter a small bounded pile tier. The empty state has no permanent logs or glowing embers. Stone soot may remain as a material detail. Do not leave a fixed decorative log mesh behind when fuel reaches zero.

### 3.3 Chimney route and support scope

Use a vertical, one-by-one-block shaft. Begin above the chosen body transition. Cross permitted floor/roof cells and intermediate air; find the highest supported obstruction in the shaft column and verify the remainder to world top. Adopt cap cell at the last obstruction's Y + 2, giving a short exposed termination. Require ten clear air block positions above the cap/outlet and a separately verified unobstructed sky column, all within build limits. Derive the outlet coordinate from cap geometry. An outdoor installation, if enabled by existing permissions, gets at least two chimney cells including its cap. Never stop in a tall room simply because ten consecutive indoor air blocks were found.

Start with Overworld support, maximum 64 generated chimney cells including cap, and a maximum 512 inspected column positions for sky verification. Reject unknown/unloaded/unsupported routes before consumption; do not truncate. Leaves, glass, liquids, waterlogged states and unapproved mod blocks are not fresh air. No bends, offsets, shared flues, automatic rebuilding after roof edits, or force-loading.

Initial support must cover ordinary full floors and top-3/16 wooden floor slabs where editable, stateful adaptive flat roofs, and approved straight bottom-half cedar/thatch/tile/slate roof slopes. Verify actual Patch 19 IDs. Preserve flat-roof variation and recognized `BottomTexture` data through dedicated adapters. Reject stair corners, inverted/waterlogged states, structural foundations, protected support beams, arbitrary BEs/inventories and unknown roofs until individually supported. At least one actual two-story-villa route and both a flat and shipped sloped roof must pass. Do not claim every position in every shipped house is compatible.

Use full-cell masonry replacement plus an overlapping state/family-aware collar. Keep exact original block states and specifically supported roof payloads. A collar is not a substitute for a real penetration; do not just render a shaft through an unchanged solid roof.

### 3.4 Owner re-deeding and lifecycle

An owner right-clicking any appliance-owned body/shaft/cap part with an axe resolves the exact structure UUID and requests one teardown. Reach is checked at the hit part. No requirement to reach a roof from inside the house. Unauthorized attempts leave world, fuel, tool and deed accounting unchanged.

Preflight all affected positions, chunk availability, restoration originals, permissions and cavity contents before changing anything. Refuse with useful feedback if another block occupies the oven cavity; the owner must remove it first. Never erase, package or eject arbitrary content/inventories automatically. Refuse clean re-deeding when required parts/originals cannot be reconciled; provide a recovery record rather than falsely reporting success. Do not force-load missing chunks.

On normal successful removal: extinguish, remove only this installation's parts, restore every displaced supported roof/floor cell and its recognized payload, finalize the journal, and return exactly one corresponding kind/material deed. Return queued unignited kindling once; a current ignited unit is spent and is not refunded as a new unit. Do not put fuel into the returned deed as well. Deliver via inventory or one controlled owner-position drop if full. Creative grants no duplicate economic payout. De-reeding is dismantling, not mining; default no axe damage for this control.

Never overwrite a later unrelated edit while restoring. If a later edit has replaced a chimney part, preserve it, mark the installation damaged, extinguish and retain a recovery entry for displaced materials that cannot safely be restored. This exceptional recovery state is not a successful owner re-deeding. Explosions, command changes and damage never award deeds or speculative material refunds. Prevent ordinary part loot and Grabby/piston/root-only relocation. Use one idempotent lifecycle service for all paths.

Refuse house re-deeding while its installations remain. Resolve current house ownership for permissions, not only creator UUID; a house transfer updates appliance operation/removal rights through a bounded hook or lazy reconciliation. Unknown/unrehydrated housing authority fails closed. Document the no-house/creative fixture policy separately.

### 3.5 Oven cavity and later content

The oven must contain at least one genuine, accessible world-block cavity cell with usable support beneath it. Scale the oven to achieve this. That cell is **not an invisible multiblock part, reserved-air block, or controller position**. Place structural pieces and flame geometry around it, with an explicit content volume and clearance contract. Do not consume the future content space with a full-cube controller collision box.

Ordinary permitted block placement/removal must work in the cavity. A placed block uses its own model, state and block entity rendering; a pizza block can look like pizza and a bread block like bread. Do not bake a loaf into the oven model or map every content type to a bread texture. Some full blocks naturally obscure the fire; content collision is real and should not be bypassed with a wall overlay.

Separate appliance kind/material, combustion, cavity geometry, and future cooking/content logic. Document a versioned cavity coordinate/transform and an optional read-only content query boundary. Do not invent a cooking inventory, timer, recipe type, generic BE serialization or automatic food transformations now. If a future item-display adapter is useful, document the seam rather than implementing an unused extensibility framework. Prove real placement with two differently shaped or textured existing blocks; this is no claim that pizza/bread items already exist.

## 4. Architecture and integration constraints

Use real occupied body and shaft cells, split baked meshes where needed, one root controller for combustion, and a local per-dimension SavedData structure index. Separate membership `(dimension, position) -> installation UUID` from house ownership. Record material, kind, facing, root, terminal, generated cells, displaced originals, approved adapter payloads, lifecycle state, schema/version and recovery data. Root runtime state references the UUID rather than duplicating restoration authority.

Do not extend decorative/shrine fixed-size offset encodings into an unbounded flue. Non-root parts should not each tick or carry a BE by default. Model empty/loaded/lit and wood-pile tier with a small finite state space; avoid fuel-per-tick mesh rebuilds and exponential blockstate/material duplication.

### Placement transaction and protection

Plan the full route/envelope, validate every affected cell including replacements and exterior/collar overlaps, claim cells, revalidate, tentatively apply, honor NeoForge vetoes, commit identity/fuel/item consumption, then announce success. Match actual 21.1.72 event order. Discovery found that native `Item.useOn` can return before the outer placement event veto, and its automatic block rollback does not restore unrelated SavedData/index effects. Merely wrapping `setBlock` calls in a try/catch does not solve this.

Use a validated appliance intent packet with a tested server-owned tentative-write/veto/commit boundary, or demonstrate an equivalent tested native post-veto design. Never accept arbitrary positions/rotations/item counts from the client. Reuse network enqueue/codec conventions, apply all-cell housing checks separately from a single aggregate event position, and never fire duplicate placement events or mining rewards for replaced roofs. Keep unrelated callback edits intact on rollback. Test cancellation outside the local mutation loop.

Persistent PREPARING/COMMITTED/REMOVING states support idempotent reconciliation, not a promise of database atomicity across chunks, SavedData and player inventory. Ambiguous hard-crash economic outcomes require retained diagnostics; do not invent a refund. Ordinary failed placement must leave originals/deed/count/effects unchanged, and normal successful re-deeding must restore exactly once.

### Combustion, smoke, and invalidation

Use server-derived actual burning. Root LIT/wood state and terminal SMOKING state agree with fuel and validated flue. Flame models and local ambience follow synchronized state. Smoke is emitted client-side at the cap's actual outlet using vanilla campfire particles initially; use light windless rise/jitter compatible with the opening. No per-tick server particle broadcast and no nearest-fire search. Late joins get current states, exterior viewers see smoke without needing the root in view, neighboring installations cannot drive each other's outlet.

Invalidate on relevant placement/break/explosion/part/house/chunk events, with an indexed affected-column lookup. Immediately disable signaled dirty installations. Revalidate on ignition and load; add a staggered bounded active fallback for command/mod changes missed by normal events. Start with a 100-tick fallback target and global budget of 4,096 block reads/tick, then measure and adjust. Report worst-case detection latency and overload handling. No full-height scan each tick or per-segment ticking. UNKNOWN/unloaded state never means a broken structure should be refunded/deleted.

## 5. Complete asset and visual contract

Prefer native baked JSON stone/body/shaft meshes plus atlas-animated fire. GeckoLib is already present historically but does not need adding or expanding for a flame texture. Verify actual versions and rendering path. `.png.mcmeta` animates atlas sprites; do not assume it animates any directly bound entity texture.

| Deliverable | Required content |
| --- | --- |
| Dimensioned source | Shared geometry specifications or editable Blockbench source; per-kind body/hood/openings/hearth/cavity, world-cell splits, UV charts, collision and coordinate transforms |
| Two material sets | Reuse actual existing sandstone texture path(s), record palette/UV scale; use appropriate existing cobble or author coherent cobble only where needed; matching shafts, collars and caps |
| Fireplace | Distinct surround/recess/hearth/upper transition shaped from supplied references; empty firebox, visible wood when loaded, layered flames when lit |
| Oven | Reference-guided distinct body/openings; true supported content cavity; fuel zone separated from content volume; no baked food or cooking claim |
| Chimney kit | Repeating one-block shaft, full/thin-floor joins, state-aware flat/straight-slope collars, terminal cap and machine-readable smoke origin |
| Four deeds and kindling | Distinguishable material/kind icons and names, kindling icon, inventory presentation and localization |
| Original fire | At least 32 genuinely different authored frames, transparent backgrounds, seamless temporal loop, multiple noncoplanar flame surfaces; logs/embers tied to actual fuel state |
| Reproducible production assets | Runtime files committed with editable geometry/texture sources or deterministic generation tooling, provenance and verification command |

Fire target: **64 distinct 64×64 frames**, one tick each (3.2-second cycle), RGBA strip `64×4096` plus correct metadata. Minimum acceptance remains 32 distinct frames; a 32-frame variant at two ticks/frame also gives 3.2 seconds. Do not satisfy the minimum by repeating a four-frame fire or interpolating duplicates without substantive motion. Tune resolution/frame cadence through render review; native texture frames are not GIFs. Generate periodic evolving tongues, warmer cores and ember detail, an intentional silhouette and clean alpha without black halos. Stone should remain naturally shaded while flames are readable in a dark recess; avoid whole-object fullbright stone.

High fidelity means believable volume and movement at close range and readability from ordinary gameplay distances, within Minecraft's visual style. Validate loop transition across at least two cycles, oblique/depth appearance, no crossed-plane paper look dominating the opening, no UV stretch, no static logs when empty, and no flame texture leaking onto masonry. Additional independently phased layers are permitted if they improve the visual and remain bounded. Do not trade away the 32-frame minimum for performance without new user direction.

UVs must preserve physical texel density across split meshes; matching stone courses continue through repeated shaft cells. Collar skirts overlap actual roof high/low surfaces with intentional offsets, not arbitrary coplanar faces. Check inside/outside/underside and chunk edges. Source `.bbmodel` files should follow existing exclusion rules rather than ship accidentally in the runtime jar.

Codex can use deterministic Python/Pillow/JSON tooling or available editors. Image generation is optional input, not a requirement or substitute for real geometry/UV/frame assets. Screenshots and generated concept renders never count as final in-game evidence.

## 6. Milestones

Keep one concise progress ledger at `docs/fireplace-oven/PROGRESS.md`, decisions at `docs/fireplace-oven/DECISIONS.md`, and evidence index at `docs/fireplace-oven/EVIDENCE.md`. Record command, revision, outcome and limitation; avoid repetitive paperwork. No milestone closes on planned tests or historical passes. Continue autonomously across milestones when their dependencies pass.

### M0 — Verify Patch 19, references, and executable workflow

**Work:** Locate the approved playbook by exact path, read it in full, record its version/hash, and read applicable instructions. Use `git worktree list`, branch/status/HEAD and local refs to select the real `patch-19` checkout. Historical active root was `C:/projects/britannia/mod/Britannia_Mod` on Patch 18; historical Patch 19 worktree was `tmp/medallion-patch19-port`. Paths may have changed. Preserve all work; do not switch a dirty checkout or reset to the discovery SHA. Carry these docs into the actual Patch 19 `docs/` if supplied in the wrong checkout without overwriting newer versions.

Check versions, existing sandstone/cobble resources, kindling-like items, axe and ignition interactions, protection and current roof schemas. Confirm no concurrent conflicting work. Verify JDK 21 and usable Gradle cache. The discovery's cache-lock access failure was environmental and no compilation/GameTests/client passed there. Establish a disposable native client/server/fixture workflow; no live world or harness.

**Exit:** Correct branch and docs identity; resource/path map; scoped baseline and known pre-existing failures recorded; confirmed graphical workflow or precise blocker; screenshots inventoried. Missing screenshots block final reference-specific art acceptance, not independent code work. No missing playbook may be replaced with improvised milestones.

### M1 — Dimensioned design and representative visual slice

**Work:** Interpret supplied references, choose practical dimensions freely, and define per-facing body/cavity/shaft/collar coordinates. Author representative fireplace and oven geometry in both materials; real empty cavity and fueled/unfueled mesh states; complete original fire strip meeting minimum frames. Reuse actual sandstone. Build a disposable rendering fixture with a one-block shaft and outlet cap.

**Exit:** Dimension/UV/collision specification; clear distinction between fireplace and oven; both materials rendered; empty versus wood-loaded versus lit states observed; actual fire loop capture; demonstrably accessible one-cell-or-larger oven cavity. Do not ask the user to create missing models/textures. Codex reviews and iterates against references.

### M2 — Roof penetration and exterior permission feasibility gate

**Depends:** M0 and stable M1 geometry.

**Work:** Prove a real one-cell masonry penetration in flat adaptive roof and one shipped straight slope, plus an intermediate full/thin floor. Build scoped exterior house authorization without changing general region height. Preserve and restore roof state/variation/recognized payload through a small transaction seam. Validate collar envelopes indoors/outdoors and on both slope sides, including neighboring roof normalization and chunk edges. Include generic placement veto after tentative mutation.

**Exit:** Native indoor/outdoor captures with no gaps/false roof preservation; exact original roundtrip; owner may place the permitted exterior stack while stranger/foreign claim remains denied; veto leaves no part/index/deed loss. If full-cell penetration is not visually credible, fix the adapter/geometry before broad production expansion. The approved one-block shaft width stays fixed.

### M3 — Complete bounded planner, deeds, and placement transaction

**Depends:** M2 architecture gate. Pure planner tests can begin earlier against M1 contracts.

**Work:** Register all four deeds, appliance/part types and material metadata. Implement server-authoritative anchor/facing, real support/occupied/cavity/overlap geometry, sky route, ten-air check, maximums, every-cell policy, claims and staged commit. Implement actual held-item/hand/reach validation and creative accounting. Keep empty oven cavity outside membership. Handle reentrancy, concurrent requests, unsupported roofs, callback mutations and event vetoes.

**Exit:** Actual registered deed-path GameTests for all kind/material variants and facings; tall hall, two-story roof, upper overhang, limits and protection cases; injected failure at each mutation and outer veto boundary leaves no deed loss or ghost membership. No test-only service bypass counts as the whole player path.

### M4 — Kindling creation, wood visibility, combustion, and outlet smoke

**Depends:** M3; M1 frame/model assets.

**Work:** Add kindling item and the scoped wood + axe creation action. Implement queue/current fuel state, capacity, flame/wood transitions, flint-and-steel ignition, explicit extinguish and exact 6,000-tick units. Refueling never resets partial time or requires a relight while already burning. Synchronize root and exact terminal, ambient light/sound, late joins and invalidation. Verify common-side code starts on dedicated server.

**Exit:** Real input interactions conserve wood/kindling/tool durability; axe creation does not interfere with log stripping or re-deeding; no-kindling firebox visibly empty; loaded wood visible before ignition; ignition produces moving fire and chimney-only outlet smoke; exact timer boundaries and multi-unit extension passed; adjacent unlit appliance never smokes. Native capture supplements automated state tests.

### M5 — Persistence, owner axe re-deeding, restoration, and recovery

**Depends:** M3–M4.

**Work:** Persist versioned membership/originals/journal and runtime fuel. Implement current-house-owner resolution, all-part axe routing, teardown preflight, exact restoration and matching deed/kindling payout. Handle contents-in-cavity refusal, full inventory, chunk unload/reload, dirty flue, missing/corrupt data and recovery tombstones. Prevent Grabby/piston/ordinary loot duplication; integrate house re-deed/transfer behavior. Treat unobserved destructive edits as damage, not normal removal.

**Exit:** Owner axe use restores original floors/roof state and recognized payloads and returns exactly one correct deed; stranger fails; repeat/double-hand actions cannot duplicate; cavity contents remain untouched; safe rollback/restart evidence; fuel neither resets nor burns offline; root/cap/wing changes stop effects and preserve unrelated edits. No promise of exactly-once hard-crash economics without evidence; ambiguous cases retain diagnostics.

### M6 — Production material/roof assets and oven content contract

**Depends:** Stable M1–M2 contracts; may run alongside M3–M5 after gates.

**Work:** Finish all four appliance asset sets and approved roof-family/state adapters; icons, kindling, wood tiers, LIT/empty models, sandstone UV continuity, caps and trims. Verify generation determinism, blockstate/resource closure and packaging. Finalize documented cavity transforms/content query seam. Place and remove two distinct ordinary blocks in the oven via normal player paths; ensure their own models render without appliance substitution.

**Exit:** No placeholder art, static substitute, baked food or missing-texture model; complete supported roof/material coverage; true accessible content volume; cooking remains absent; future food blocks need their own assets/logic rather than an oven rewrite. Regeneration-to-temporary-directory and resource reference checks pass.

### M7 — Integrated dedicated, multiplayer, lifecycle, and performance checks

**Depends:** M3–M6.

**Work:** Run focused JUnit and feature GameTests plus relevant house/roof/decorative regressions; dedicated save/restart and native client scenes. Exercise all combinations and permissions, blocked routes, terrain edits, no-content-loss teardown, late join and exterior observer. Measure placement reads/time, steady-state root cost, active revalidation reads/latency, network updates and particles. Start with an illustrative 100 loaded/25 lit scene; report achieved measurements, not invented capacity.

**Exit:** Requirement-mapped results, no unexplained regression; no per-segment ticker/full-column-per-tick scan; bounded queue and clear failure UX; fire/smoke/wood consistent after restart. A single straight flue is one horizontal chunk column: test wings/collar across horizontal chunk boundaries and mesh section boundaries without inventing vertical chunk-residency problems.

### M8 — Final visual qualification and handoff

**Depends:** M7 and all production visuals.

**Work:** Capture all four appliances front/side/back/oblique, empty/loaded/lit/exhausted, day/dark interior, normal and close distances. Record at least two complete fire cycles. Show flat and sloped penetrations from inside/outside, roof overlap, cap smoke, all facings and chunk-edge views. Demonstrate add kindling → ignite → feed → extinguish/expire, real oven-content placement, and owner axe → restored roof/floor + matching deed.

**Exit:** Evidence manifest includes current source/jar identity, camera locations, states, graphics/resource-pack settings and captures. Complete requirement-to-evidence matrix, remaining support limitations and extension notes. Use default resource packs for base acceptance; shaders are supplementary. A successful build, GameTest or static preview cannot close visual rows. If graphical launch remains unavailable, mark visual completion blocked and finish independent work without claiming the feature is fully qualified.

## 7. Validation matrix and direct workflow

| Area | Minimum meaningful checks |
| --- | --- |
| Variants/resources | Four deeds/kind-material variants; sandstone path reuse; no cross-material cap/collar; runtime resources/translation/loot closure |
| Placement | Every facing; selected dimensions; real cavity exclusion; support/entity/border/loaded checks; root inside/outside ownership; each route/envelope position denied in turn |
| Route | Tall hall, two floors, higher overhang, glass/leaves/fluid, unsupported BE, ten-clear window near world top, 64-cell/512-read limit, flat and straight-slope family/state cases |
| Transaction | Every staged failure, controller/index failure, callback replacement, native outer veto, duplicate requests; exact originals/held stack/effects unchanged |
| Kindling action | Valid wood+axe, wrong hands/items, empty stack, damaged/breaking axe, full inventory, Adventure/creative, ordinary stripping unaffected |
| Fire | No kindling refuses; queued wood before light; successful/failed ignition durability; 5,999/6,000-tick boundary; feeding on final tick; two units 12,000 ticks; pause/reignite/reload; capacity and no lost excess kindling |
| Effects | Exact outlet identity; last unit removes wood/flames/light/smoke; independent nearby terminals; late join/exterior-only viewing; invalidation latency measured |
| Removal | Owner versus stranger, any owned part, both hands/repeated actions, lit/unlit, exact material deed, queued kindling once, full inventory, occupied cavity refusal, all-original restoration and altered-cell preservation |
| Lifecycle | Save/restart, unloaded wing, PREPARING/REMOVING recovery, corrupt/unknown payload, house re-deed/transfer, explosion/command/Grabby/piston paths, no speculative refund |
| Content | Genuine player-placed cavity block, own model/BE if supported normally, replace with visibly different block, normal removal, no cooking or hidden content inventory |
| Art | At least 32 distinct frames; alpha/UV/loop validation; both materials, empty/loaded/lit states, no stretched/coplanar geometry; actual rendered evidence |

Verify current tasks first. Source-discovered commands include:

```powershell
.\gradlew.bat compileJava processResources --no-configuration-cache --console=plain
.\gradlew.bat test --tests 'com.seggellion.britannia_mod.structure.placement.ShrinePlacementPlannerTest' --tests 'com.seggellion.britannia_mod.structure.placement.ShrinePlacementExecutorTest' --no-configuration-cache --console=plain
.\gradlew.bat test --tests 'com.seggellion.britannia_mod.block.entity.AdaptiveRoofBlockEntityDataTest' --tests 'com.seggellion.britannia_mod.client.model.AdaptiveRoofModelRenderingTest' --no-configuration-cache --console=plain
```

Add real feature test class filters only after creating them; do not report proposed names as executed commands. Inspect `runGameTestServer`, `runServer`, `runClient` configuration and isolated directory properties: historical names include `gameTestRunDirectory`, `gameTestNamespaces`, `alligatorClientRunDirectory`, and `edgeFenceServerRunDirectory`. Namespace filtering must match actual registration. Do not invent `runData`; discovery found no such run configured. Use JDK 21 explicitly if system Java resolves to an older shim.

Scope `tools/validate_resources.py` to the new appliances and relevant dependencies, with state coverage where supported. Do not run rewriting normalizers indiscriminately. The discovery's reference brazier/wheel validation failed with eight existing errors and six warnings; its geometry is not a clean template. Distinguish pre-existing faults from introduced failures and fix only what this feature needs. Verify copied native-client resources/hashes; `tools/prepare_client.py` has a historical narrow validation scope. A stale copied resource must not qualify a new build.

For final packaging, inspect existing provenance/dirty-release rules. Do not use `-Pdev` to pretend a jar is deployable; historically it omits GeckoLib bundling. Use normal project build/check gates after feature-focused checks; no release version bump is requested. Never change the mod version to 0.1.9 solely because this is Patch 19.

## 8. Source integration map to revalidate

All Java paths below are relative to `src/main/java/com/seggellion/britannia_mod/`; resource paths to `src/main/resources/`. Names are discovery evidence, not instructions to overwrite existing implementations.

- Registration: `registry/BlockRegistry.java`, `ItemRegistry.java`, `BlockEntityRegistry.java`, `CreativeTabRegistry.java`; `BritanniaMod.java`, `ClientModSetup.java`.
- Placement patterns: `structure/placement/ShrinePlacementPlanner.java`, `ShrinePlacementExecutor.java`, `ShrinePlacementService.java`, `ShrineRollbackOwnership.java`; `item/DecorativeMultiblockItem.java`, `block/DecorativeMultiblockBlock.java`. Do not copy their fixed footprints or house packet assumptions.
- Authority/lifecycle: `structure/HouseBuildRights.java`, `StructureProtectionHandler.java`, `SurvivalZoneHandler.java`, `HouseObjectRemoval.java`; `util/HouseUtil.java`, `StructureUtils.java`; relevant house transfer/re-deed actions and Grabby provenance paths.
- Roof data/geometry: `block/structure/TopOnlySlabBlock.java`, `AdaptiveRoofBlockEntity.java`, `block/VariantTopOnlySlabBlock.java`; `client/model/AdaptiveRoofBakedModel.java`, `AdaptiveRoofClientModels.java`; actual model resources and placed structure NBT, including villa floors/thatch.
- State/index examples: `wildresource/WildResourceSavedData.java`, `structure/lifecycle/ShrineIntegrityHandler.java`; native update tags, explicit clears and queue lifetime.
- Events/network: `network/NetworkHandler.java`, `HousePlacementPayload.java`; actual cached NeoForge 21.1.72 `CommonHooks`, `EventHooks`, `BlockEvent` source if required to verify veto order.
- Tests/tooling: `gametest/NewAssetsDecorativeMultiblockGameTests.java`, `StoneRoofCompatibilityGameTests.java`; JUnit roof/planner tests; `build.gradle`, `tools/validate_resources.py`, `tools/prepare_client.py`, deterministic roof texture tools.

Likely new domains: appliance geometry/planning/policy, kind/material, fuel state, index/journal, roof adapters and lifecycle; an appliance deed item, kindling interaction handler, blocks/root BE, optional validated intent payload, generated blockstates/models/textures, targeted tests and disposable fixtures. Choose names consistent with the current repository. No new Rails dependency is required for appliance runtime state.

## 9. Delivery discipline and final report

Work directly in the verified `patch-19` context as requested. Do not silently substitute Patch 18, `main`, a historical SHA or a differently named implementation branch. If another process is actively using Patch 19, inspect and coordinate without resetting/stealing its work; independent read-only/design work can continue. Use ordinary local commits when appropriate under repository rules, stage only project files, and never discard unrelated edits.

Do not push, merge, publish/deploy, alter a live world, update backend vendor data or invent a release assignment. Four creative-access deeds and kindling plus verified owner-house interactions are required now; survival vendor/craft pricing remains a later economy decision, not grounds to hold up the local feature.

Parallelize production asset families and pure planner/tests after agreeing the same geometry/material/cavity contract. Keep mutation/protection/lifecycle integration owned coherently; do not let parallel implementations diverge on registry IDs or restoration ownership. Re-run only checks affected by new changes/failures after a passing gate.

Final report: branch and HEAD; completed milestones and commits; player controls and kindling recipe gesture; final dimensions/reference interpretation; screenshots/recording/evidence paths; exact checks run/results; support and timing limits; unresolved recovery/visual blockers; cooking extension contract. Clearly separate implemented, tested, visually verified and unverified claims. No completion claim is valid while mandatory assets, restoration, kindling behavior, 32-frame animation, smoke or actual oven cavity placement remain unfinished.
