# Patch 19 grain mill and baking discovery

Discovery date: **2026-11-03, America/Vancouver**. Status: **discovery and planning preparation only**. Includes the owner's additional flour and water quantities received during discovery. No implementation milestone has started.

## 1. Executive findings and scope

The verified local Patch 19 baseline is `88631da351010f6d689adb1221c51e0c32305044`, in the existing `tmp/medallion-patch19-port` worktree. The active outer checkout is Patch 18 and was not used as the feature baseline. This report is deliberately saved in the actual Patch 19 worktree, following its `AGENTS.md`; its path relative to that worktree is `docs/discovery/PATCH_19_GRAIN_MILL_AND_BAKING_DISCOVERY.md`.

The grain-to-bread loop is feasible using existing farming transactions, hand recipes, GeckoLib block rendering, ordinary oven content blocks, and saved item components. Several assumptions in the request differ from this baseline:

1. The five custom cereal crops found are **barley, oats, rye, rice, and corn**. There are no harvested sorghum/quinoa items despite bread items with those names. `GrainHarvestTools.isGrainCrop` is a tool classification that also includes mustard, beans, flax and nightshade; using it as the mill's edible-grain allowlist would be incorrect. Wheat is a vanilla item even when cultivated through custom soil.
2. Mature successful harvests currently yield **6 barley/oats/rye**, **2–4 rice**, or **2–5 corn**, with separate seed/byproduct behavior. A farming success roll can produce no crop product and consume the crop cycle. The literal one-sheaf requirement therefore needs more than a language edit.
3. **Malted Barley, cracked grain, grist, flour milling, dough, and beer brewing were not found** in the committed Java/resources of this ref. Wine production is present. The owner's existing-Malted-Barley requirement remains confirmed, but its actual ID, source and consuming brewing recipe cannot be verified here. Do not invent a registry ID or claim wine accepts grist.
4. Existing ovens have protected placement/restoration, fuel, heat queries, synchronized fire, and a genuine world space for content. They have **no cooking recipes, cooking inventory, food timer, or bread extraction transaction**. Extend ordinary content in that space; do not replace the oven or its saved structure.
5. Bowl emptying **is committed and present**: hold use for 60 ticks/three nominal seconds, with the opposite hand empty, to return one custom empty bowl. Flour must integrate with the explicit allowlist, press guards and transaction dispatch.
6. The supplied mill folder exists at the exact spelling requested. It contains a mechanical model, an embedded texture, a looping animation, and four separate fill planes. It is **not ready to drop into a three-high, one-cell column**. At default scale the measured rest geometry is approximately 1.75 wide × 3.66 high × 3.16 deep blocks. A measured adaptation and a real oak mode lever are needed.
7. Confirmed quantities are **10 sheaves → one bag → 20 flour portions → 20 dough balls → 20 loaves**, assuming successful preparation/baking. **One full pitcher = two full water bowls**. A proposed one-bowl water cost per dough means pitcher states **2 → 1 → 0**, not full → empty on the first mix. The present pitcher only stores a boolean; half-full storage is new work.

Enough evidence exists for a decision-aware project playbook. A fully fixed implementation contract still needs the actual malted-barley source/integration, a stage-count choice, the scope of ambiguous noncereal crops, and a ruling on grain harvest failure. Remaining engineering/asset gates and recommended defaults are in section 11. No native Minecraft client, browser, broad test suite, external backend, or model exporter was launched. No feature is claimed implemented, tested end-to-end, or visually qualified.

Scope is Patch 19 NeoForge only. Fabric, launcher, website, other patches, Rails/economy services and unrelated ongoing projects are outside implementation scope. External economy dependencies below are findings, not authorization to edit those systems.

## 2. Baseline, conventions and evidence notation

### 2.1 Repository and working state

| Subject | Verified result |
|---|---|
| Requested repository root | `C:/projects/britannia/mod/Britannia_Mod` |
| Active checkout | `patch-18`, HEAD `92d2da37b059f6170cc6329333ffaaa4c7977f58` |
| Actual local Patch 19 ref | `refs/heads/patch-19`, HEAD `88631da351010f6d689adb1221c51e0c32305044` |
| Patch 19 worktree | `C:/projects/britannia/mod/Britannia_Mod/tmp/medallion-patch19-port` |
| Patch 19 last commit | `2026-10-31T23:31:01-07:00`, quest equipment authenticated reissue correction |
| Cached remote-tracking ref | `origin/patch-19` = `0efa39ea70b2c0071c4c9aaf1a32c79d7ba35b2a` |
| Local/tracking divergence | `git rev-list --left-right --count patch-19...origin/patch-19` = `60 0`. No fetch; this is not a statement about today's remote server. |
| Target initial state | Clean: `## patch-19...origin/patch-19 [ahead 60]`, no modified or untracked paths |
| Target committed/uncommitted boundary | All cited Patch 19 code/resources were committed at the SHA above; no relevant uncommitted implementation was present in this worktree. Other branches/worktrees were not treated as target content. |

Ancestor `AGENTS.md` checks in `C:/`, `C:/projects`, `britannia`, `mod`, and the active root found no physical files. Patch 19 has a root `AGENTS.md` (no nested tracked `AGENTS.md` found): lines 3–11 require Patch 19 **0.1.9**, preserve the version guard, and use the actual Patch 19 checkout. Its lines 13–19 and the user's supplied instructions require **Google Chrome only** for browser testing. No browser checks were performed or in flight. Native Minecraft visual QA is a separate activity.

Existing documentation uses Markdown reports, evidence tables, explicit proposal/approval distinctions and source identity; this report follows that pattern. Older fireplace/oven discovery under the active root describes an earlier SHA and is not authoritative for current oven functionality, versions, instruction files or branch status. Current committed `docs/fireplace-oven/LOW_VAULT_HANDOFF.md:3–16,20–43` records geometry 7 and historical qualification; those results are not rerun or reattributed here.

### 2.2 Versions, dependencies and build conventions

| Evidence | Finding |
|---|---|
| `gradle.properties:7,15,19,21,23,37–38` | GeckoLib **4.6.6**; Minecraft **1.21.1** / range `[1.21.1,1.21.2)`; NeoForge **21.1.72** / exact range `[21.1.72]`; mod **0.1.9** |
| `build.gradle:1–42` | NeoGradle userdev **7.0.165**, Java toolchain **21**, JUnit **5.11.4**, NanoHTTPD **2.2.0**, Mixin processor **0.8.5**, MixinExtras **0.3.5** |
| `gradle/wrapper/gradle-wrapper.properties:1–8`; `gradle/gradle-daemon-jvm.properties:2` | Gradle **8.9**, daemon toolchain **21** |
| `build.gradle:44–61,63–120,185–211` | Existing JUnit task, native client/server/GameTest runs, generated GameTest templates |
| `build.gradle:308–340,419–429,551–660` | Runtime packaging exclusions, Patch 19 version guard, deployable bundled-JAR/provenance gate attached to `check` |
| `.github/workflows/build.yml:15–24,33–43` | CI JDK 21 build and dedicated GameTest run |

The deployable artifact contract remains `build/libs/britannia_mod-0.1.9-all.jar`. Do not bump feature versions, rename an old jar, bypass version/provenance gates, or upgrade dependencies. `.bbmodel` authoring sources are excluded from runtime resources. There is no configured `runData` run in the inspected run block. Runtime models use baked JSON/custom geometry, block entity renderers and GeckoLib; extension choices should follow actual consumers, not authoring file extensions.

### 2.3 Reference key

All following source paths and line numbers are relative to the verified Patch 19 worktree and SHA unless marked **raw** or **temporary**. `J/` expands to `src/main/java/com/seggellion/britannia_mod/`, `A/` to `src/main/resources/assets/britannia_mod/`, and `D/` to `src/main/resources/data/britannia_mod/`. Test paths use the same Java package under `src/test/java`. Ranges identify inspected call paths; single-line JSON authoring files use line 1 plus JSON field/group names. Abbreviations are defined here so the report remains self-contained.

## 3. Requirements versus behavior versus proposals

**C** = confirmed owner requirement; **V** = verified existing behavior; **P** = proposed default; **D** = decision not yet made. Recommendations in later tables remain proposals even when expressed as a concrete contract.

| Area | C: owner requirement | V: baseline | P/D: planning consequence |
|---|---|---|---|
| Grain first | Stable-item rename to “Sheaf of {Grain}”; one product per mature custom grain harvest; investigate seeds separately | Different yields and skill failures; quality/region data on output | First milestone changes display and yield contract without registry renames. Resolve species and failure semantics. |
| Fine | Exactly 10 same-grain sheaves → one “Bag of {Grain} Flour” | Three plain flour items, no milling recipes | Retain existing IDs where applicable; add missing grain flours only. |
| Portions | Exactly **20 loaf-equivalent portions per bag** | No portion state | 20 bowl-sized portions, one dough/loaf each; required total yield, proposed intermediate UX. |
| Coarse/grist | All cracked grain uses coarse; existing Malted Barley must mill into brewing grist | No corresponding items/pipeline found | Coarse grist recommended, ratios pending actual upstream item/consumer. No beer expansion. |
| Mill | Three blocks high, appropriate horizontal facings, five-second process after activation, quarter fills, visible oak-looking coarse/fine lever, use supplied model | Model exceeds three-high at default scale; four fill sources and animation exist; no mode lever semantics | Adapt existing model, measured footprint; in-world lever and action bar, no mandatory screen. |
| Bowls/dough | Empty bowl + bag yields flour bowl; flour main + water pitcher/bowl off hand mixes dough; five-minute rest; existing ovens | Fertile-dirt pair system and emptying exist; pitcher full/empty only | Explicit state-preserving transactions and rest timestamp; no yeast or new station. |
| Water | Full pitcher = **two full bowls**; equal water consumed for equivalent mixes; retain half after first of two bowl-sized mixes | Boolean `FilledWithWater`; no servings | One bowl-equivalent per dough recommended: 2/1/0 pitcher units. This is a portion migration, not a new pitcher ID. |
| Bread | New 3D loaf, visible color progression inside oven, two burned stages; removal anytime preserves cooking level and reinsertion preserves/resumes | Real cavity block support, no cooking | Separate bread content block + saved loaf item state; seven-total vs seven-plus-two is an owner choice. |
| Discovery | Documentation only, preserve raw assets/worktree, stop before implementation | Target clean before work | One new Markdown report only in target; ignored temporary analysis outside tracked source. |

## 4. Grain, naming, recipe and consumer inventory

### 4.1 Complete custom cereal inventory and important boundary cases

All unqualified item IDs in this section use namespace `britannia_mod`. These crops are **definitions on soil block entities**, not five independently registered crop blocks. Base block is `farming_block` (`J/registry/BlockRegistry.java:267–274`), with the planted crop ID/age in `FarmingBlockEntity`; house-farm adaptations share `FarmingBlock` harvest logic. Corn additionally uses `corn_stalk_block` (`BlockRegistry:366–373`; `J/block/CornStalkBlock.java:25–70`). Maturity is definition max age (`J/farming/CropDefinition.java:64–74`).

| Species/crop ID | Harvest item: current name → required/proposed display; stable registry ID | Mature successful product / separate outputs now | Existing equivalents and proven consumers | Evidence |
|---|---|---|---|---|
| Barley / `barley` | Barley → **Sheaf of Barley**; `barley` | 6; one straw; 30% one `barley_seeds` | No barley flour, cracked barley, malt or grist found. Baker produces `barley_bread` from whole-barley city stock; commodity mapping grain/whole/barley | `J/farming/CropRegistry.java:111`; `ItemRegistry:878–879,1036`; `A/lang/en_us.json:325`; `MerchantRecipes:31`; `CommodityMappings:65` |
| Oats / `oats` | Oats → **Sheaf of Oats**; `oats` | 6; one straw; 30% one `oat_seeds` | `oat_flour` (Oat Flour), `oat_bread`; baker uses oat flour; whole/milled commodity mappings | `CropRegistry:112`; `ItemRegistry:880–881,903–904,1037`; `en_us:326,330`; `MerchantRecipes:30`; `CommodityMappings:66,69` |
| Rye / `rye` | Rye → **Sheaf of Rye**; `rye` | 6; one straw; 30% one `rye_seeds` | `rye_flour` (Rye Flour), `rye_bread`; baker uses rye flour; whole/milled mappings | `CropRegistry:110`; `ItemRegistry:882–883,905–906,1035`; `en_us:327,331`; `MerchantRecipes:32`; `CommodityMappings:67,70` |
| Rice / `rice` | Rice → **Sheaf of Rice**; `rice` | 2–4; no grain-blade straw; 30% one `rice_seeds`; maturity age 4 | `rice_bread` exists; no rice flour/cracked rice or rice milling/oven recipe found. Rice is in plain-item placement tag | `CropRegistry:115`; `ItemRegistry:719–720,801–802,1040`; `en_us:1329`; `D/tags/item/grabby_placeable_items.json:16` |
| Corn / `corn` | Corn → **Sheaf of Corn** if included, recommended cereal scope; `corn` | 2–5; scissors; no grain-blade straw; 25% one `corn_seeds`; mature age 7; one root with up to three selectable upper parts | Existing edible, healing, seed-extractable weighted produce, costermonger output and city produce identity; no corn flour/cracked corn or corn bread item found | `CropRegistry:100,453–476`; `ItemRegistry:775–776,1027`; `en_us:315`; `J/item/SeedExtractableHealingCropItem.java:13–37`; `MerchantRecipes:65`; `src/main/resources/economy/supported_produce.json:118–125` |
| Vanilla wheat / `wheat` | `minecraft:wheat`, Wheat; **not a custom harvested item** | Custom-soil success: 6 wheat + straw; 35% seed; vanilla crop behavior is another path | Generic `flour` (“Flour”), custom `bread`, and normal Minecraft wheat/bread exist. No custom wheat→flour recipe found | `CropRegistry:109`; `ItemRegistry:717–718,901–902`; `CommodityMappings:68`; `MerchantRecipes:29` |

The complete crop registration was inspected, including corn and rice rather than assuming that blade harvesting identifies all cereals. Additional helper matches must be kept visible:

| Helper member | Actual product/current yield | Why it must not silently enter the flour allowlist |
|---|---|---|
| `mustard` | `mustard_seeds`, 6 + straw + 30% extra seed | The harvested product and planting seed are the **same ID**. A global display rename would also rename planting seeds. Oil/spice crop, not evidence of flour support. |
| `beans` | `beans`, 6 + straw + 25% seed | Legume and existing food/produce behavior; registration notes say “grain legume.” Owner may include it, but cereal scope cannot silently decide. |
| `flax` | `flax`, 2–4 + straw + 25% seed | Registered industrial fiber crop. |
| `nightshade` | `nightshade`, 1–2 + straw + 15% seed | Registered rare magical/reagent crop; inappropriate as an inferred edible grain. |
| Sorghum/quinoa | No harvested crop/item definitions found | `sorghum_bread` and `quinoa_bread` at `ItemRegistry:727–730` do not prove grain crops exist. |

Evidence: `J/farming/GrainHarvestTools.java:10–18`; `CropRegistry:113–115,120,136,463–476`; full crop registration search. Recommendation: treat the five cereals as the complete discovered custom cereal scope; explicitly settle whether the owner intended the tool helper's broader meaning. Do not rename or change mustard/beans/flax/nightshade on inference. Do not override vanilla Wheat's translation globally. Recommend vanilla wheat milling as a separate opt-in extension; the generic `flour` can remain compatible without requiring vanilla support in release one.

### 4.2 Actual harvest call path, Fortune and automation

`FarmingBlock.useItemOn:182–188` routes mature soil to `tryHarvestCrop:686–730`. Tall corn segments route through `CornStalkBlock:47–59` → `FarmingBlock.harvestTallCropFromSegment:791–809` → the same root transaction. Preconditions include maturity, required tool, support/full visible growth, loaded footprint, current live stack, owner/plot rights and fertility. `FarmingHarvestService.execute:56–80` requires a real server player, a live loaded root and world interaction permission, and serializes reentrant operations per root.

On success `FarmingBlock.commitCropHarvest:741–788` draws min/max yield, applies quality and region, adds straw for `GRAIN_BLADE`, separately rolls seed return, commits lifecycle/fertility, damages applicable tools and spawns outputs. Quest harvest facts include **harvestedYield**, species and crop-cycle identity (`782–784`). Setting language alone leaves the current 6/2–4/2–5 quantities unchanged. Grain quality uses `CUSTOM_DATA` keys `QualityScore`, legacy `Quality`, `CommodityQuality`, `QualityLabel` (`J/farming/CropQualityCalculator.java:166–219`); grain stacks from different harvests may not merge.

The inspected custom harvest path has **no Fortune read or `apply_bonus` loot function**; quality does not multiply yield. No species-specific cereal crop loot tables/conversions were found in `D/loot_table`, recipes or tags. Crop products are emitted by Java, not by a mature-crop loot JSON. Breaking a soil crop clears/resets it (`FarmingBlock:928–954`); breaking a corn segment resets its root (`CornStalkBlock:63–70`). A fake/dispenser automation caller without a server player cannot enter this transaction. This is static evidence, not a runtime guarantee for every third-party harvester. Validate explosions, piston removal, fake-player tools, duplicate upper segments and any installed automation explicitly; do not broadly add automated harvest support.

**Direct requirement conflict:** `FarmingHarvestService.roll:33–46` uses a 75–95% success chance for eligible nonadmin players. On failure `commitCropHarvest` emits no product, yet advances the crop/fertility lifecycle. Therefore “one sheaf per mature harvest” can mean either one on each *successful* harvest, or guaranteed one on every valid eligible mature-harvest transaction. Recommend the latter to satisfy the literal owner contract, retaining maturity/tool/permission/skill eligibility gates and changing only the selected grains' failure policy. This is a gameplay choice to settle, not permission to remove farming RNG globally. Each grain milestone gate must test both refusal and failure semantics explicitly.

Seeds and straw should remain separate from the one-sheaf count. Recommend preserving their existing rates/tool rules unless the owner chooses otherwise. A straw drop is not a second sheaf. Corn's `CropSeedExtractor` consumes one harvested corn in survival to produce one seed on shift/off-hand use (`J/item/CropSeedExtractor.java:18–46`; `SeedExtractableHealingCropItem:24–28`). Renaming corn preserves this behavior/ID but makes a sheaf still edible and seed-extractable; changing that would be a separate compatibility/balance choice, not part of a cosmetic rename.

### 4.3 Flour, tags, old conversions and source-backed consumers

`flour`, `oat_flour` and `rye_flour` are ordinary Items (`ItemRegistry:901–906`), currently named Flour/Oat Flour/Rye Flour (`en_us:329–331`). Their item JSONs are generated flat sprites using **vanilla sugar**, e.g. `A/models/item/flour.json:1`, `oat_flour.json:1`; no bag geometry/portion counter exists. Recommend retaining IDs and naming them Bag of Wheat Flour, Bag of Oat Flour, Bag of Rye Flour, respectively; generic flour's wheat meaning is a recommendation because the registry does not encode its species. Add barley/rice/corn bags if those species are approved. “Sheaf of Oats” and “Bag of Oat Flour” use the existing noun/adjective naming convention.

`D/tags/item/grabby_placeable_items.json:7–16` includes the three flours and barley/oats/rye/rice. It allows them to become generic world items, not mill inputs. `J/grabbyhands/GrabbyEligibility.java:42–51` checks plain non-BlockItem + that tag. `J/grabbyhands/blockentity/GrabbyPlacedItemBlockEntity.java:47–59,90–132` copies and serializes the **complete ItemStack** for its payload and syncs it, providing a relevant preservation path for partial bags. Test partial-bag set-down/pickup; don't strip it to a registry ID. Grain blades are tagged tools (`D/tags/item/grain_harvest_blades.json:1`; legacy duplicate `tags/items` also exists), not grain item membership. No milling ingredient tags exist yet.

There are **no located player crafting/smelting JSON conversions for these flours, cracked grains, grist or dough**. Only three material recipes are present in the inspected mod recipe directory. No JEI/REI/EMI/Patchouli registration/dependency was found using bounded word searches in Java/build metadata. Existing custom guide/feedback systems still require updates; absence of a recipe viewer is not absence of instructions.

The source-backed bypass is **merchant manufacture**, not a player crafting recipe: `J/economy/MerchantRecipes.java:19–33,105–110` defines baker outputs Bread/Oat Bread/Barley Bread/Rye Bread, using one city-stock unit of generic/oat/rye milled grain or whole barley for each output. `MerchantCatalogBuilder:22–107` resolves commodity stock, ingredient amount, price and stock limits. `MerchantEconomyService:192–231,291–324` reports consumed city commodities and grants weighted/provenance-bearing products. This path bypasses player milling, rest and ovens. `CommodityMappings:65–70` preserves internal whole/milled grain keys and labels independent of item hover names. Corn also has a costermonger/produce dependency; `supported_produce.json:3,118–125,874–878` explicitly distinguishes cereal grains from its fruit/vegetable pricing contract. No specific cereal quest objective was found in the inspected quest Java; shared harvest action facts do depend on species/yield. Rowan bowl quest hooks are direct dependencies, below.

Recommendation: preserve merchant conversions and internal commodity IDs initially; document the bypass and decide whether economy balance later requires alignment. Do not remove vendor recipes or change backend units as a side effect of language edits. Player-owned partial bags must not sell as a full bag or reset via any generic trade path; either price proportional contents or reject partial bags, with rejection the narrower default. Existing generic vanilla bread crafting is outside the custom-cereal mill contract; don't silently remove it.

### 4.4 Naming and save compatibility contract

Milestone one changes selected `item.britannia_mod.*` language values, crop yield definitions/notes and directly dependent display/help assertions. Keep crop IDs, seed IDs, item IDs, block IDs, stored crop IDs, quality/provenance, commodity keys and quest species IDs stable. Crop names such as “Barley” can remain species labels on a growing plot; harvested items become sheaves. Review `CreativeTabRegistry:725–737` and food displays, which hold the same registered items, and any hardcoded merchant product labels only when they actually display an affected product. Rename translations do not rewrite saved inventories, recipes or registry references.

No missing-mapping migration for grains was found or is needed for display-only renames. If an approved semantic split (notably mustard's same seed/product ID, or a future nonedible corn sheaf) requires a new ID, a playbook must specify mapping of old stacks/crop harvest output, recipes/tags/quests/vendors, container and placed-item payloads, rollback and a saved-world fixture before changing it. This discovery does not authorize such a split.

## 5. Bowl and water reuse map

### 5.1 Hand dispatch and existing conservation

| Path and source references | Verified behavior | Reuse/constraint for flour |
|---|---|---|
| `J/BritanniaMod.java:205`; `J/event/HandRecipeInteractionHandler.java:7–16` | Air-use event delegates to shared hand recipe, consumes/cancels on a match; block targets retain established precedence | Add new recipe plans to one dispatcher, not independent event and item mutations. |
| `J/bowlpreparation/HandRecipeInteraction.java:17–45` | Plans dry/fertile/dye; exactly one match; **MAIN dispatch commits**, redundant OFF returns consumed; client predicts success only; server commits; sound and menu broadcast | Single authoritative transaction per use, reject ambiguity. Main phase ownership does not mean driver bowl must currently be in main. |
| `HandRecipeRoles.java:9–26` | Copies both stacks, tracks actual driver slot, accepts matching pair in either arrangement | Existing fertile mixing is reversible, despite older diagnosis comments about wrong hands. New dough owner requirement explicitly specifies flour MAIN / water OFF; enforce that order and give swap feedback. |
| `BowlPreparationService.java:18–41,111–151` | Empty custom bowl + custom dirt → dirt bowl; dirt bowl + dung → fertile-dirt bowl; revalidate exact live counts/components, shrink one of each in every game mode, return one filled bowl, then quest fact | Reuse pure plan/live commit style. Do not reuse its “shrink both” logic for a partially retained bag or pitcher. |
| `FertileDirtMixingService.java:19–43,114–155` | Fertile-dirt bowl + water bowl → one fertilized dirt **plus two empty custom bowls**; exact paid outputs before quest reporting | Model two-bowl dough transaction on its explicit two-container conservation. Flour/dough must not emit fertile-dirt quest facts. |
| `BowlPreparationOutput.java:19–46` | Merge matching components, prefer freed hand/empty inventory, then announce/drop overflow; avoids Creative's force-clear insertion | Good ordering precedent. It does not prove cancellation-safe drops; for new multi-result recipes preflight inventory/hand capacity and refuse with inputs intact if delivery cannot be guaranteed. |
| `BowlPreparationItem.java:24–48`; `BowlWaterFillingService.java:23–55,71–98` | Water-source fill has precedence; one empty bowl consumed even Creative, one water bowl returned; client prediction; exact live validation; source-specific quest fact | Preserve existing source behavior and main/off precedence. No arbitrary vanilla bowl or pewter bowl support is implied. |

Current bowls register under `empty_bowl`, `bowl_of_dirt`, `bowl_of_fertile_dirt`, `bowl_of_water` (`ItemRegistry:340–347`). Contents are primarily **distinct item identities**, not a generic fluid component. These Items have ordinary stacking; transactions consume one item, preserve remainder and use component equality. Flour bowls should also be distinct registered items (grain in saved data or per-grain IDs; recommend one ID + grain data), one flour portion per bowl. Existing wooden/pewter food bowls are different identities and are not accepted automatically.

### 5.2 Verified emptying and gesture conflict

`FilledPreparationBowlItem:25–35,58–146,164–199` implements a **60-tick** vanilla use lifecycle with `UseAnim.DRINK`, periodic splash/dirt particles, and exact stack-instance/count/hand/selected-slot snapshots. It refuses modifiers and occupied opposite hands, cancels replacement/movement and completes only server-side. `BowlEmptyingService:15–26,35–61` explicitly allowlists dirt/fertile/water, consumes exactly one contents-bearing bowl, returns one empty bowl, gives completion sound and synchronization, and posts no quest progress.

`BowlEmptyingInteractionGuard:18–110` reserves an active/started hold before item/block/entity dispatch; `BowlEmptyingPressState:12–76` latches the physical press. CommonHooks and client/server game-mode mixins record interaction results and enforce pre-dispatch reservation; release packets clear the latch. Thus adding a flour enum alone is insufficient: add its identity and particles/tooltip/guard classification intentionally, preserve “one emptying per held press,” and prevent a fresh flour bowl from being emptied by the same press that filled it. Ordinary mixing must win when the valid two-hand recipe is present; it is an immediate use transaction, not a three-second emptying hold.

The feature is present at committed `985f2b92...` and subsequent commits in the current baseline (`git log`), and both unit/GameTest sources are present. That establishes implemented source status, not fresh runtime acceptance. `A/lang/en_us.json:1691–1695` gives the current bowl names and hold instruction. `BowlMixingMessages:28–73` uses translatable action-bar refusal messages naming hands/items. `HandRecipeInteraction:42` uses `COMPOSTER_FILL_SUCCESS`; current emptying uses bucket/composter sounds. `QuestScreenText:6–12` is a constants-only localization inventory despite its client package. Use equivalent common-safe constants for new content.

No existing public baking/mill help command was found. `/farming debug` exists but requires permission 2 (`J/commands/FarmingDebugCommand.java:51–55`); it is not ordinary-player instructions. Recommend tooltips plus contextual action bars as the complete first-release help interface. An optional future `/baking help` would display the grain→bag→bowl→dough→rest→oven steps without mutating state or requiring admin rights; it is **proposed**, not an existing command or required new command.

### 5.3 Pitcher audit and direct regression risks

`J/item/PitcherItem.java:10–29` is a **BlockItem**, registry `pitcher_empty`, stack limit 1 (`ItemRegistry:1087–1089`); water is only boolean `FilledWithWater` in `CUSTOM_DATA`. `fillWithWater` copies existing custom data and sets true; `isFilled` reads it. There is no numeric serving count, water-consumption method, water tooltip or dynamic filled-item model selection in this class. `A/models/item/pitcher_empty.json:1–3` points to the empty block model. A water model/texture exists (`models/block/pitcher_water.json`, `textures/block/pitcher_water.png`), but file existence alone does not connect it to this water boolean.

Fill call paths are `WaterSourceInteraction:33–37,40–98` (well/source policy, shared client/server behavior), `J/block/WaterWellBlock.java:38–46`, `WaterBarrelBlock:53–61`, and `WaterTroughBlock:88–98`. Barrel/trough directly call the pitcher fill method server-side. Refills must all set numeric water to 2; a half-full pitcher must top up by one, and a full pitcher must not produce duplicate “filled” quest success. Do not grant new source permissions while adding portions.

Two directly relevant existing pitfalls were verified:

- `PitcherBlock:16–39` has facing/shape only; no block entity/content serialization is present. Placing the water-bearing BlockItem does not establish a water-preserving world representation. Recommend refusing ordinary placement while numeric water >0, with a clear message, until contents are used; empty pitcher placement remains. This is a narrow prevention of lost servings, not a new pitcher block-entity project. If filled placement is required, it becomes an explicit asset/BE/loot roundtrip extension before acceptance.
- `J/block/JuicePressBlock.java:117–138` accepts the **pitcher_empty ID regardless of water data**, shrinks it and creates juice. A full/half water pitcher could lose water there. Add a water-units==0 predicate to that existing extraction acceptance seam; preserve empty-pitcher juice extraction. Juice item pouring returns a fresh empty pitcher (`PitcherJuiceItem:55–59`), and wine extraction uses the same empty ID; juice is not a dough water source. Do not expand fermentation recipes.

These two conservation seams belong to the flour/water milestone because the new guaranteed half-serving makes them directly material. They are not a reason to clean up unrelated wine behavior.

## 6. Existing oven reuse map

### 6.1 Structure, content and current controls

New oven placements use geometry **7** (`J/appliance/ApplianceCorrectedGeometry.java:15,20–24,45–48`), in cobblestone or sandstone. Root controller, masonry fragments and chimney installation journal are independent of the ordinary content. Current cavity is local `(0,1,1)`, front access `(0,1,0)`, support directly below; geometry 2–4 use elevated content y2. Always use saved-version helpers, not hardcoded new coordinates. `ApplianceGeometry.world` defines local right/back offsets from horizontal facing. The body is about 2×2 blocks, baking floor y1, outer crown y2.25; current chamber crown is only **0.75 above the baking floor**, so old full-cube clearance assumptions are invalid (`docs/fireplace-oven/LOW_VAULT_HANDOFF.md:20–43`).

`ApplianceEvents.contentFit:78–97` rejects prospective content whose outline/collision intersects the rotated geometry 7 masonry, using `ApplianceContentFit.fits:12–20`. Cake/pot remain ordinary player blocks, each with its own renderer/interaction/drop behavior; there is no stored oven slot or food whitelist. `ApplianceService.redeedRefusal:338–345` refuses any occupied cavity/access. Existing re-deeding uses axe confirmation and restoration, not immediate structural breaking/refund.

`ApplianceInteraction.use:20–45` binds **member blocks**, recognizes main-hand tinder, flint-and-steel and axes, checks reach and owner/current-admin creator, and delegates axes to confirmation. Tinder adds fuel; ignition validates the flue and spends flint durability; shift empty-main use extinguishes and claims legacy excess (`47–58`). It does not insert/extract food. Do not assign bread extraction to shift-use on masonry, which already means extinguish.

`ApplianceService.canOperate/sameAuthority:242–252` validates committed current journal/controller identity and live owner/current admin; `authorizedEnvelope:230–239` and `ApplianceAuthorization:21–39` handle full physical geography. Regular Creative mode is not admin authority. Content remains subject to normal block/house protection too. A bread content interaction should check both ordinary rights and a currently associated valid oven, without allowing strangers to extract through a part-forwarding shortcut.

### 6.2 Fuel, heat, persistence, sync and lifecycle

`ApplianceFuel:5–13,98–145` permits **2,400 active ticks per tinder**, maximum **24,000 ticks / 10 units**; current partial fuel is distinct from refundable queued units, schema 3 and legacy claims are preserved. `ApplianceHeat.state/heatOutput01:51–75` exposes normalized active heat, zero when unlit; it explicitly does not implement cooking. No residual warmth simulation exists.

`ApplianceRootBlock:18–25` supplies the installation's only server ticker; `ApplianceBlockEntity.serverTick:33–65` reconciles identity, validates with a bounded service budget and periodic 100-tick refresh while burning, then burns only valid loaded fuel. Unloaded/invalid flues extinguish/preserve remaining fuel rather than force-loading. `saveAdditional/loadAdditional:83–117` persists identity, geometry and fuel, migrates known fuel schemas, quarantines malformed/unknown data. `synchronize/getUpdateTag/getUpdatePacket:80–82,119–120` sends updates and late-tracker snapshots with fuel time. This is already a useful pattern for mill/bread saved state and client-only prediction; it contains no bread state.

Rendering is baked masonry through `J/client/appliance/ApplianceFragmentBakedModel.java` and the custom geometry loader; `ApplianceFireRenderer`/smoke use authoritative fuel snapshots for visual interpolation. Root render bounds explicitly cover the installation (`ApplianceBlockEntity:73–78`). There is **no in-oven bread renderer to recolor**. An ordinary loaf content block can render its own mesh/stage and synchronize its own BE. Do not rebuild oven masonry, mutate a shared texture, or borrow fire fullbright for bread.

### 6.3 Smallest cooking extension and current limitations

Recommended new ordinary bread content block, occupying the existing cavity and containing **one complete saved loaf stack**, with its own BE. Placement from leavened dough/returned bread uses the actual cavity, shape fit, facing, authorization and atomic input transaction. Its server update queries the enclosing loaded installation/root heat using saved geometry and current identity; it never changes the oven's body journal, fuel schema, roof originals or member cells. Use a bounded lookup of possible nearby oven roots or a verified cached installation ID/root plus cavity equality, not a scan of every installation/world each tick.

Allow bread in older oven geometry through the same helper or explicitly gate a version with a visible explanation; recommended support all existing valid oven geometries without resize. Bread extraction operates on the content, so existing occupied-redeed refusal continues naturally. On oven damage/removal the loaf persists as ordinary content and pauses; no speculative oven refund or bread payout. Normal content break/support loss returns its saved stack exactly once under the chosen rights/drop policy. Existing cake, pot and unrelated food must remain untouched and must not start generic smelting just because placed inside.

There is no existing cooking defect to patch because cooking is absent. Direct prerequisites are a cooking transaction, loaf item data, honest short-content bounds, server-only progression, controlled extraction/drop handling, and native visual review. Historical appliance qualification includes limits and pending owner checks in older handoffs; those are not new discovery failures. Current code does not establish whether any deployed jar matches this SHA, and no deployment was inspected.

Existing tests worth preserving:

- Unit `src/test/java/.../appliance/ApplianceFuelTest.java`, `ApplianceHeatTest.java`, authorization, placement transaction, structures and compact/low-vault/dome-join geometry suites; `.../client/appliance/ApplianceFireVisualTest.java` and mesh/UV suites.
- `J/gametest/ApplianceGameTests.java:73–142,244–335,367–396,444–564,875–958,1108–1200`: all facings/materials, actual content, strangers, obstruction, journal/fuel corruption, canceled payout, capacity, confirmation, simultaneous actors and legacy oven cavity/replacement.
- `ApplianceChunkGameTests:60–110`: real unload/both reload orders and avoiding unrelated conductor probes; `ApplianceLifecycleGameTests:34–42` with two-phase restart fixture. These test fuel/structure, not bread.

## 7. Raw mill asset audit and integration recommendation

### 7.1 Source files and provenance

Exact checked directory: **`C:/projects/britannia/raw fiels/grain_mill`**. All five supplied files are JSON Blockbench projects, meta `format_version=4.10`, `model_format=animated_entity_model`, `box_uv=false`, model identifier `flour_mill`, declared 64×64 resolution and `visible_box=[3,3.5,1.25]`. There are **no standalone `.geo.json`, animation JSON, PNG exports, license/readme or previews in that directory**. Model names containing `.geo` are not exported geometry. All are minified single-line JSON; references below use filename:1 plus fields/group names.

| File (raw, line 1) | Bytes | Geometry / SHA-256 |
|---|---:|---|
| `flour_mill.geo - Converted_1.bbmodel` | 58,000 | 86 cubes; `9073d86dd628a3f3ff7f6cecbeb46101cf2e55e7b6fbb2dc82f82652de06dd85` |
| `Grain 25.bbmodel` | 9,958 | One planar cube; `02f520dbf849d6df4647cccd50d9cd17f598a410f3e8a9dcf2780ee8b1d09139` |
| `Grain 50.bbmodel` | 9,958 | One planar cube; `ee42388539bbbd2fb96461885c926a066feea9490dc3d4e099dcc459c557899b` |
| `Grain 75.bbmodel` | 9,958 | One planar cube; `fcc27583021ba11685b6f2482ef3bf8a1878f42c4496c6c64d75e580c88b0fcd` |
| `Grain Full.bbmodel` | 9,960 | One planar cube; `002857ce8d166f0f9762d5256a92dd8f6b9e5214d098033be0656806a2993a32` |

Each embeds the **same 64×64 RGBA PNG**, SHA-256 `012c2c23a2558bb26fdf2d7ffa2f7be465158bce4d9b376a695d1dd2787a4720`. Texture entry is `flour_mill.png`; stored paths point to a former author's Bedrock development resource pack under `C:/Users/natha/.../Flour Mill/` and animations to that user's Downloads. Those are provenance clues, not proof of author identity, permission/license, current file availability or NeoForge compatibility. No explicit asset license/credit was recorded in the supplied model metadata. Preserve raw bytes and obtain provenance/permission clarification before redistribution if the owner cannot establish it.

UVs are explicit per-face coordinates, using texture 0 with non-box UV and fractional coordinates. The inspected decoded texture shows timber tones, grain-like pixels and grey mechanical regions; it has no PBR material layers beyond color. Texture full/half appearance or oak identification cannot be proved from its name. Some cube rotations are multi-axis and arbitrary-angle, e.g. `[180,-42.5,180]`, which prevents a blind ordinary vanilla block-model export. GeckoLib adaptation is justified by geometry/animation, not merely file extension.

### 7.2 Geometry, pivots, motion and fill

| Main model group | Pivot (source units) | Direct cubes | Observed role/evidence |
|---|---|---:|---|
| `bb_main` | `(0,0,0)` | 13 | Timber frame plus child group |
| `bone3` child | `(0,17.5,-7)` | 10 | Rotates Y 0→−360 in the animation; wheel/stone geometry |
| `bone4` | `(-.875,37.35,.375)` | 1 | Falling/translating material piece; **not** the four persistent fill surfaces |
| `bone2` | `(-.175,8.75,-15.75)` | 23 | Rotates Z25→385; lower wheel/crank assembly |
| `bb_main2` | `(0,0,0)` | 32 | Frame/hopper/other static geometry plus child |
| `bone` child | `(0,34.75,-7)` | 4 | Rotates Y0→360 |

The remaining three main-model cubes are root-level outliner entries. Element names are mostly generic (`bb_main2`, `bb_main`, `cube`, `bb_main3`…`bb_main8`), not mechanical semantics. No group is named lever/coarse/fine, and no separate lever poses/hit target exist. The diagnostic rest view shows a protruding crank; that is **not evidence of a grain-setting lever**. Retain it as activation/mechanical geometry, add a distinct oak mode lever and identify it in source/export bones.

Main animation `animation.flour_mill.new` loops, length **4.20833 seconds**, snapping 24; rotation endpoint is 4.16667. `bone4` translates from 0 through z−1.9, then y−3.8/z−4.2, then y−10.7/z−4.2 at 3.41667. This is not the required five-second gameplay duration. Fill projects carry duplicate `new`/`new2` animations on mostly empty bones; merging/exporting them unchanged could produce useless duplicate clips/UUID collisions.

Raw element bounds before rotations are X`[-14,14]`, Y`[0,57.33423]`, Z`[-36.55,14]`. A temporary diagnostic using cube XYZ rotations about their own pivots measures **rest** X`[-14,14]`, Y`[-1.25,57.33423]`, Z`[-36.55,14]`. A102-sample mechanical cycle with group pivots measures about Ymin−1.29986 with the same other extrema. These are analytical measurements under a stated transform convention, **not a Blockbench/GeckoLib export validation or native swept-bound proof**. At 16 units/block the rest envelope is 1.75×3.6615×3.1594; even the raw unrotated height is 3.5834.

Fill-source planes have X`[-7.15,7.15]`, source heights 48.14362/50.14362/52.14362/54.14362, rotation`[-11,0,0]`; pivots' Y are 41.125/43.125/45.125/47.125, Z−7.875. The first two Z minima differ (−2.00188/−2.20188), higher planes use−3.00188; all reach 8.99812. They are not four vertical boxes of identical footprint. They reference the grain texture patch up UV`[57,57,64,64]`. Integrate as four stationary mutually exclusive named fill bones; empty hides all. Verify inside hopper, both sides, under animation and in all facings; zero-thickness export/culling may need a double-sided surface or tiny authored thickness.

**Visual inspection actually performed:** decoded texture was viewed; a temporary two-angle flat-color diagnostic mesh was generated and viewed using source cube rotations. It shows timber frame, upper hopper, intermediate mechanism and lower crank. It is not UV-mapped and does not evaluate bone playback, game lighting, exporter coordinate conventions or hit alignment. No Blockbench application/exporter or native runtime was used. Temporary audit/render files are under outer-root ignored `tmp/grain-mill-discovery-20261103/`; no raw model was edited. Initial optional matplotlib diagnostic failed because matplotlib is unavailable; the completed diagnostic uses existing NumPy/Pillow. Its intermediate pivot-lookup error was corrected before the reported measurements.

### 7.3 Concrete integration path and footprint

Recommend **one GeckoLib-rendered controller + member blocks**, with ordinary per-cell collision and interaction forwarding. Actual precedent: `J/block/entity/LargeForgeBlockEntity.java:32,106–134` implements `GeoBlockEntity`, cache and animation controller; `block/model/LargeForgeModel.java:7–20` links geo/texture/animation resources; `block/renderer/LargeForgeRenderer.java:9–19` is registered client-only at `ClientModSetup:510`. Copy the resource/registration pattern, **not its unconditional idle animation or whole-model fullbright**. A mill needs active-only controllers, normal lighting, facing rotation and an expanded render bounding box.

Proposed measured adaptation: uniformly scale the source, group pivots and animation translations to fit source Y approximately`[-1.30,57.33423]` into **less than 48 units**, lift the negative base into the bottom block, and translate X/Z from their minima. Uniform scale is about **0.8186** before safety margin, giving envelope about **22.92×48×41.38 units**, i.e. **1.433 wide ×3 high ×2.587 deep**. This supports a **2-wide ×3-deep ×3-high reservation (18 cells)** with a front-left base controller. This is a concrete recommendation derived from the supplied source, not a claim the final exporter already fits it. A centered anchor would require three width cells instead; recommend front-left plus a clear placement outline to avoid needless reservation. The new lever and all swept mechanical geometry must fit the chosen 18-cell envelope; otherwise revise the footprint from measured exports before freezing placement assets.

Use one canonical local transform: local +X = facing.clockwise, +Z = facing.opposite, +Y up, root at front-left base. Map source negative-Z crank side to local front, preserving hopper/fill alignment. Apply the same transform to mesh, source pivots, lever local hit box, fill, collision and part coordinates. Reusing decorative multiblock offsets requires checking its convention (`DecorativeMultiblockBlock:146–157`) rather than assuming identical orientation to appliances. N/S footprints are 2×3; E/W3×2. No diagonal facings.

Separate later asset work:

1. **Authoring source:** copy raw projects into a new reviewed content directory, preserve originals/hashes; merge only four fill planes into named bones; name mechanical parts; add oak-grain textured lever, pivot, two clear poses and coarse/fine markers; apply uniform scale/pivot/ground correction.
2. **Texture:** extract existing PNG losslessly, confirm ownership; add/author lever oak details and readable mode markers while preserving mill appearance; add flour bag, flour bowl, dough and new 3D bread assets. No replacement mill design is needed.
3. **Exports:** use Blockbench with a compatible GeckoLib export path, verify non-box UV/arbitrary rotations, geo bone names, animation identifiers and textures. No exporter/tool installation was verified in this discovery. Export runtime geo/animation/PNG files; don't ship `.bbmodel` as runtime geometry.
4. **Java/resources:** dedicated mill root/member block, BE, interaction/transaction service, client renderer/model/controller, registry bindings, blockstates/item models, sound/localization, recipe type/serializer and authored data. Shapes are per-cell clipped conservative solids from actual scaled geometry; avoid animated per-frame collision.

For a coherent five-second animation, recommend retime the existing mechanical cycle to a seamless 5 s/100 tick cycle with neutral/equivalent first/last poses; repair the falling-piece reset independently. Server elapsed 100 ticks governs payout; animation length never does. Start from activation, stop at completion/interruption, show no motion idle. Synchronize job epoch, elapsed, mode and input count at start/resume/end and in initial tracking tags so late arrivals see correct phase/fill/lever. Clients can interpolate visual phase only; no per-frame packets. Hide the animated falling material when no job rather than consuming persistent hopper fill as an animation effect.

## 8. Proposed implementation contracts (not implementation authorization)

### 8.1 Mill placement, interaction and state

The 18-cell reservation spans all three vertical layers; only root owns inventory/job data. Validate all cells and supports for build height, world border, loaded full chunks, replaceability, fluids, BEs, entities, existing structure claims and actor rights before mutation. Recommend air-only cells, sturdy upward support under all six base cells, no replacement of player constructions, and failure with placement item intact. Support non-full house floors only through a verified shape/rights adapter; do not assume a top thin slab is a full-height block. Protection must check every reserved cell, not just clicked root. Reuse transaction/rollback and geography principles from `DecorativeMultiblockItem:73–138` and `AppliancePlacementTransaction`, rather than copying a decorative block unmodified.

`DecorativeMultiblockBlock:42–84,264–307` has horizontal facing, up to 27 cells and single-structure teardown, which is suitable inspiration for 18 cells. It has no economic machine inventory/active job, so its direct teardown is insufficient. Recommend a mill-specific structure transaction, root identity and member offset. Breaking any member resolves the same root, cancels job safely, pays exactly one machine plus contents once, and removes only matching members. If members are unloaded, defer verified cleanup without force-loading; persist a teardown/claim marker on a surviving loaded authority and reconcile on load. Do not delete unrelated replacement blocks. Explosion/support loss and canceled item spawns require the same conservation policy as player break; reject/defer payout if it cannot be committed safely.

Housing/Adventure rights should apply through existing geography and scoped placement conventions. Recommend normal placeable mill item with narrow house-owner/current-admin authorization where required; **a deed is not an owner requirement**. Existing appliance axe confirmation/re-deed is an appliance restoration contract and should not automatically be imposed. Recommend ordinary authorized dismantling with one machine drop, not restoring roofs or enrolling the mill in generic Grabby movement. If a deed/vendor acquisition is later desired, it is a separate owner choice and must preserve job/inventory state. Do not add a new economy/back-end dependency merely to place the mill.

| Local target / gesture | Proposed action and feedback |
|---|---|
| Hopper + approved sheaf/malt | Insert one item; shift-use inserts as much as fits. Action bar identifies species, count/capacity and batch need. |
| Distinct oak mode lever, empty hand | Toggle **COARSE ↔ FINE** while idle; lever visibly changes, click sound + translated mode. Lever does not start milling. |
| Crank/activation target, empty hand | Start valid recipe immediately; grinding motion/sound for 100 ticks; no hold required. Invalid batch explains missing input/mode/output space. |
| Output target, empty hand | Extract completed result to preflighted hand/inventory. Full inventory leaves output stored; no loss. |
| Hopper, shift + empty hand while idle | Remove input, with capacity check. Busy interaction says milling/remaining time. |
| Mill inspection | Contextual status of mode, grain, fill, batch and output; no mandatory inventory screen. Distinct hit regions must remain usable from reasonable player height. |

Interactions on any member transform hit positions back into root-local coordinates; server rechecks reach, target identity, root, actual hand state and rights. If the high hopper is awkward, allow insertion through a reachable body target while retaining hopper highlight/feedback. Native target usability is an acceptance gate. A screen may be added later for accessibility/storage clarity, but does not substitute for the visible medieval oak lever; none is needed for this small first-release contract.

Storage proposal: capacity**40 input units**, up to four 10-item slots of a single grain species (separate component stacks allowed), and one output slot up to that output's legal stack limit. Different species, seeds, cooked foods and ordinary raw barley as a substitute for Malted Barley are refused. An input FIFO consumes the oldest valid ten sheaves across slots. Recipe matching is registry/tag + grain identity, not hover text or quality equality. Preserve exact component-bearing stacks in storage/escrow; output quality aggregation is a balance decision (recommend count-weighted mean without a bonus and mixed-origin label when necessary). New output must not impersonate an existing city's provenance.

### 8.2 Milling conversion and fill tables

| Input and mode | Input batch | Output | Authority/status |
|---|---:|---|---|
| Each approved custom cereal sheaf, **FINE** | **10**, one species | **1 Bag of that grain's Flour**, **20 portions** | Batch and bag/loaf quantity **confirmed**; exact missing output IDs to author. Existing oat/rye flour IDs can be retained. |
| Vanilla Wheat, FINE | Proposed 10 if included | Existing generic `flour`, proposed Bag of Wheat Flour,20 portions | Vanilla inclusion and generic-flour species assignment **unapproved**. |
| Each approved sheaf, **COARSE** | Proposed 1 | Proposed 1 cracked-grain item of same grain | Coarse **confirmed**; batch/yield **proposal**, no existing equivalent found. No bag/extra container proposed. |
| Actual Malted Barley, recommended **COARSE** | **Unknown**; provisional 1 | Provisional 1 brewing grist | Usability **confirmed**; mode/ratio/ID/packaging require actual upstream/consumer evidence. Do not present 1:1 as inferred balance. |

No empty sack ingredient is specified. Recommend flour bag packaging built into the flour output, disappearing on final scoop; no new mandatory sack item. Cracked grain/grist packaging is unspecified; recommend plain stack items until actual brewing consumer dictates units. Keep grist isolated from raw sheaf recipes, so fine mode cannot accidentally produce flour from malt. Recipe data should explicitly encode mode, batch, output components and 100 tick duration; reload must not alter a committed in-flight recipe snapshot.

Fill is **contents**, not progress. With proposed capacity 40, let `n` be total unprocessed input including reserved in-flight input. Use `stage=0 if n=0 else ceil(4*n/40)`, clamped 0..4:

| Items | Visible surface |
|---:|---|
| 0 | Empty, hide all planes |
| 1–10 | Quarter |
| 11–20 | Half |
| 21–30 | Three-quarter |
| 31–40 | Full |

At the instant ten committed sheaves become output, `n` falls by 10. The visual stays at the same fill stage throughout milling until consumption completes. For arbitrary capacity C the same ceiling formula works even if C is not divisible by 4: thresholds are `floor(k*C/4)` for upper bounds, skipping impossible bands if C<4. If capacity 10 were chosen, bands would be 1–2/3–5/6–7/8–10; do not claim exact quarter counts. Capacity 40 gives integer ten-unit quarter bands and four flour batches, which is why it is recommended. Mode changes do not alter n or simulate grain fill.

### 8.3 Atomic jobs, persistence and interruptions

| State/event | Proposed authoritative rule |
|---|---|
| IDLE → MILLING | On server thread, validate whole structure/rights/input/mode/output capacity; freeze recipe ID + resolved immutable ingredients/output, mode, unique job epoch, duration 100, elapsed 0; move exact batch into saved escrow. No output exists yet. |
| While MILLING | Lock input insertion/removal and lever; permit extraction of **previously completed** output only if it cannot violate the reserved output plan. Simpler default: output empty on start, all extraction unavailable until finish. No recipe substitution. |
| Tick 99 →100 | Validate root/job and output reservation, atomically consume escrow and place exactly the captured output in internal storage; clear job once; mark chunk dirty and sync. If output reservation is unexpectedly unavailable, retain escrow in a completion-pending state; never consume and silently drop. |
| Chunk unload/server stop | Save input, escrow, output, elapsed, recipe snapshot, mode, structure identity/schema. Pause work; no offline catch-up or force-load. Resume remaining ticks only after structure reconciliation. |
| Break/dismantle during work | Return unconsumed escrow/input and completed output once along with the mill; no flour/grist payout for the unfinished batch. Teardown claim prevents repeated member payouts. |
| Simultaneous users/replayed use | Server serializes mutations at root with live revision/hand/rights validation; second activation sees busy, second extraction sees changed output. Reentrant events cannot commit twice. |
| Unknown/malformed schema | Retain recovery data and refuse economic operations; do not zero inventory, reinitialize output, or mint refunds. |

Five seconds = **100 server simulation ticks at 20 TPS**. Recommend scheduled block ticks **only while active**, persisted elapsed work, and on-load rescheduling after validation, with a last-processed-game-tick guard. Idle mills need no perpetual ticker; active work is bounded per root. Server stall/lowTPS stretches real elapsed time; no wall-clock scheduler. Packet animation time is presentation only. Job snapshots and inventory live in one controller save so normal reload/restart cannot consume twice; ordinary Minecraft save semantics do not promise transactional recovery from arbitrary disk corruption or cross-file power-loss. No bank-style external durability ledger is warranted for this local first-release machine.

### 8.4 Flour portions, pitcher units and exact container transitions

Confirmed accounting unit: **one bowl-sized flour portion** and **one bowl-equivalent of water**. Recommend each dough uses one of each. The owner confirmed 20 loaves/bag and 2 water bowls/pitcher; no yeast, salt, extra ingredients or new mixing station are required.

| Interaction, live hands before | Live results after one successful server transaction | Conservation |
|---|---|---|
| MAIN 1 empty custom bowl; OFF bag with `f>1` portions | MAIN 1 flour bowl of same grain; bag has `f−1` | Bowl retained as flour bowl; exactly one flour portion removed |
| Same with `f=1` | MAIN 1 flour bowl; final bag consumed |20th portion delivered, no 21st; proposed packaging has no returned empty sack |
| MAIN 1 flour bowl; OFF 1 water bowl | One raw dough ball + **two empty custom bowls** | One flour, one bowl-water spent; both bowl containers returned |
| MAIN 1 flour bowl; OFF full water pitcher (`w=2`) | One raw dough ball + **one empty custom bowl**; **same pitcher now `w=1`** | Half the water retained; pitcher not consumed/replaced |
| MAIN 1 flour bowl; OFF half water pitcher (`w=1`) | One raw dough ball + one empty custom bowl; **same pitcher now `w=0`** | Empty pitcher remains; third mix refused |
| Empty pitcher / juice pitcher / wrong bowl / wrong hands | No deduction/output; specific feedback | No hidden conversion or fallback to drinking/placing |

Filled bowl stacks consume one bowl at a time; return/dough stacks are preflighted into freed hands/inventory, preserving untouched remainder. If all results cannot fit, **refuse before mutation**, naming the space needed. This avoids relying on an unverified/cancelable entity drop after shrinking both inputs. Apply the same exact conservation in Creative for hand preparation, matching existing bowl service conventions. One dispatcher selects one plan; client only predicts animation/result; server copies both expected stacks, revalidates counts/components and serving revisions, computes all replacements, then commits them together and broadcasts inventory changes. Reject stale/repeated requests. Do not call both a flour `Item.use` mutator and an off-hand pitcher mutator for the same gesture.

Proposed item data uses versioned nested keys inside **`DataComponents.CUSTOM_DATA`**, following the repository's quality/pitcher patterns, copying unrelated fields rather than replacing the whole tag. No registry rename or Forge-era raw-stack-NBT API is needed. Specify a common codec/validator with these logical fields:

| Item | Logical saved fields / defaults | Depletion, display, stacking and transfers |
|---|---|---|
| Flour bag | `GrainFood={Schema:1, Grain:<allowed>, FlourPortions:1..20}`; known legacy unmarked `flour/oat_flour/rye_flour` read as **full 20** of their mapped grain | Tooltip “Flour:19/20 portions (19 loaves)”; hover name identifies bag/grain. Full bags with identical data may stack as before; partial bags **count 1** with per-stack max 1. Last portion consumes that bag, no saved zero bag. Save/load, inventory/container moves, drops and Grabby payload must retain 19 etc. |
| Water pitcher | `GrainWater={Schema:1, BowlUnits:0..2}`; absent numeric data + legacy `FilledWithWater=true` ⇒ **2**; absent/false ⇒0 | Tooltip/name and item visual distinguish Full 2/2, Half 1/2, Empty 0/2. Existing stack 1 retained. Update compatibility boolean to `units>0`; new numeric field wins, so half never inflates to full on reload. Empty keeps same `pitcher_empty` ID and unrelated components; no fresh pitcher clone. |
| Flour bowl | `GrainFood` schema + grain; contains exactly 1 portion; no partial flour bowl | Named Bowl of {Grain} Flour, valid identical-grain/component bowls may stack. Empty/discard uses explicit flour allowlist and returns 1 empty bowl; no flour refund. Grain transfers unchanged to dough. |

**Full stacked bag rule:** never set a19 portion component on a stack of 64 full bags. Split exactly **one** full bag in the transaction plan; leave 63 full bags unchanged, deliver one 19 portion partial bag plus the flour bowl. Merge destination stacks only when item and every component match. Decrementing a count is not decrementing flour portions. For a malformed partial count>1, refuse/retain recovery data rather than silently interpreting one shared portion counter as a free refill; repair must conserve total portions. Legacy stacks remain full bags without forced eager splitting. Partial bags are not valid full-bag vendor payments/refunds.

**Pitcher migration/refill:** numeric 0/1/2 is canonical; legacy boolean is read only when the numeric schema is absent. Missing data does not refill a previously versioned pitcher. Validate integer range and schema; unknown/malformed values fail closed with preserved data, not default 20/2. All existing well/source/barrel/trough refill paths write 2 through the same method; for 1→2 they add one unit, for 0→2 two; for 2→2 no consumption/success event. Keep juice recipes restricted to truly empty pitchers and disallow placing nonempty water pitchers under the proposed minimal policy. Optional later pouring between bowl/pitcher is not required to prove equivalence, so avoid a new transfer UI in release one.

Visual resources can reuse/adapt the present `pitcher_water` geometry/texture with item predicate/renderer states 0/1/2 after verifying linkage; full/half liquid surfaces must show the same authoritative count as tooltips. Flour bag full/partial visual changes are optional beyond an accurate persistent remaining-count tooltip; a bag model/icon replacing the sugar sprite is recommended for clarity. Contents may not be inferred from a client-only model override or cached tooltip. Loading a19 portion bag or 1 unit pitcher in an inventory, dropped entity, container or bank transfer must preserve exact components; no special backend feature is assumed.

### 8.5 Dough representation, five-minute timer and rest policy

Recommend **one dough-ball item, max stack 1**, with grain, schema, creation/rest deadline and later baking state in saved components; raw/leavened are states of that identity. This avoids changing old bread IDs and prevents progress averaging via stack merge. One portion → one dough → one loaf is the proposed portion mechanism fulfilling the confirmed 20 loaves. A raw dough ball can exist before baking stage 0; leavening and baking are separate clocks.

Rest location was not specified. Recommend **rest in item form anywhere**: player inventory, ordinary container, dropped stack, or a generic host preserving the full stack. No special placed proofing block/surface in release one. A dropped item's ordinary despawn/destruction can lose that item; the leavening timer does not suspend vanilla item lifetime. No ingredient/yeast/station is added.

Use a **server Overworld game-time deadline**: mix records `createdAt`, `readyAt=createdAt+6000`, domain/format and grain once. Five minutes = **6,000 server ticks at 20 TPS**, not 300,000 wall-clock milliseconds. Normalize/check readiness server-side on use, inventory update or placement; no global scan of all stacks required. A synchronized tooltip can show approximate remaining seconds; server remains authority on placement/food readiness.

| Lifecycle event | Proposed rest policy |
|---|---|
| Mix succeeds | Set immutable creation/deadline once, after payment; no timer if transaction refuses |
| Inventory move, chest, drop, transfer, dimension move | Preserve deadline; use the same server Overworld clock everywhere |
| Split/merge attempt | New dough max 1 refuses merging/splitting; copying components cannot reset readiness. Deliberate illegal stack counts are invalid, not extra dough. |
| Player logout / item in unloaded chunk | Server clock still advances while server runs, so it can become ready in storage/offline player inventory; lazy normalization on return |
| Server stopped / restart | Server game time is persisted; no progress while stopped; restart reads original deadline and continues without resetting |
| LowTPS/pause | Real elapsed time stretches/pauses with server simulation; bed sleep/time-of-day changes must not be confused with elapsed `gameTime` |
| Missing/future/invalid data | An unmarked new dough item starts a fresh validated rest on legitimate creation, not “already leavened.” Unknown schemas are retained/refused; future-created/tampered timestamps cannot grant early readiness. |

This is an explicit **server-simulation-time proposal**, not an owner-approved offline policy. The simpler inventory-tick-only alternative would freeze in chests/logouts and require more ticking/conversion hooks; it is not recommended. The proposed deadline deliberately progresses in unloaded storage while the server runs, unlike the mill and oven's loaded-active work clocks. State names/tooltips distinguish Resting Dough, Leavened Dough, remaining time, and “Ready for the oven.” Leavened state must survive moves; re-resting a ready item must not create more dough.

## 9. Staged oven baking and bread assets

### 9.1 Resolve the numerical ambiguity explicitly

Both interpretations honor two burned appearances but have different scope:

| Interpretation | Numbered stages after an initial state | Recommendation |
|---|---|---|
| A | **7 total cooking-result stages, including 2 burned**: five nonburned + two burned | **Recommended**: compact clear progression with seven authored state appearances |
| B | **7 nonburned cooking stages +2 burned =9** | Valid if “seven cooking stages” excludes burning; needs two additional nonburned appearance/time gates |

Unbaked leavened dough is **state 0**, separately visible on insertion before the first transition. Under recommended A there are seven numbered cooked stages **plus that initial raw state**, eight observable appearances in all. If the owner intended seven appearances *including raw*, explicitly re-index to six transitions and treat raw as stage 1; do not silently use state 0 to evade that interpretation. The playbook must state its counting convention before asset acceptance. Recommend A with a distinct initial dough state as below, subject to owner choice.

### 9.2 Proposed stage table and timing

These durations/colors/names are **proposals**, not approved balance or measured oven recipes. Use simple eligible heated ticks initially: a currently committed valid lit oven with heat>0 advances one tick, independent of fire level; no afterheat. Heat-proportional speed/threshold would be a later balance choice and would obscure the first timing contract. The existing heat query supplies a reliable on/off source without changing fuel accounting.

| State | Appearance in new 3D model | Enter at cumulative eligible heated ticks / nominal time | Next transition |
|---:|---|---|---|
| 0 Unbaked/leavened | Pale cream dough, shallow scoring, readable silhouette |0 | After 200 ticks →1 |
| 1 Setting | Slightly opaque pale cream |200 /10 s |400 |
| 2 Pale loaf | Firm pale beige skin |400 /20 s |600 |
| 3 Light golden | Clear yellow-gold crust |600 /30 s |800 |
| 4 Golden / ready | Medium golden brown, readable scoring |800 /40 s |1000 |
| 5 Dark baked | Dark chestnut crust, still visibly bread |1000 /50 s |1200 |
| 6 Burned | Charred brown/black patches, distinct first burned state |1200 /60 s |1400 |
| 7 Severely burned | Almost black crust with lighter cracks; unmistakably worse |1400 /70 s |Terminal; no disappearance/ash payout |

For B, proposed 1–7 nonburned become Setting, Pale, Blonde, Light Golden, Golden, Brown, Dark Baked at 200 tick intervals, then Burned 1600 and Severely Burned 1800. Approval must choose one table, not ship both by accident. New initial state and each numbered stage get a model/color acceptance case. Stage names support instructions without claiming precise real baking temperatures.

Nutrition/edibility is **unapproved balance**. Recommend unbaked/early stages 0–2 and burned 6–7 inedible,3–5 edible with stage 4 the preferred result; exact values require owner approval. Do not invent food values or copy baseline bread's weight/healing behavior automatically. Existing `WeightedCookedFoodItem` and `ItemRegistry:717–730` define legacy bread foods; preserve those items and saves. A separate new `baked_loaf` item with grain/state data is the narrowest staged-loop addition; legacy ready-made bread remains unchanged and is not accepted as raw/rebakeable loaf without an explicit migration rule.

### 9.3 Authoritative progress, extraction and reinsertion

Recommend saved logical loaf data `{Schema:1, Grain, HeatedTicks, CookingStage}` where `CookingStage` is validated/derived from the approved threshold table; `HeatedTicks` is authoritative and saturates at the terminal boundary. Recipe/table schema version fixes meaning across future edits. Preserve substage ticks, not just color/index. The ordinary bread content BE stores **the complete one-count loaf/dough stack**; on every increment/update it marks the chunk dirty, and syncs stage changes/initial tracking rather than every tick. The returned item carries the same data. Explicit idle pause information can help status UX but does not replace accumulated exposure.

| Event | Proposed rule |
|---|---|
| Place leavened dough in valid cavity | Atomic one-item transfer into content BE with progress 0; reject still-resting dough, occupied space, wrong oven/version association, obstruction or unauthorized placement |
| Heat/fuel loss, extinguish, invalid/unloaded flue | No increment; no reset; use server controller validity/heat, not client smoke. No stored residual heat model. |
| Several loaves requested | First release **one loaf per oven cavity**. Multiple ovens progress independently. No stack of 20 cooks for the price/time ofone; do not invent a tray station. |
| Remove anytime | Empty-hand interaction with loaf itself transfers exact stack to preflighted hand/inventory; allowed stage 0 through terminal. Full inventory leaves bread present. |
| Exact stage boundary | On server interaction, normalize progress to the transaction's tick first, then copy state. Define ordering once so a removal at tick 800 gets stage 4 rather than race-dependent 3/4. No client chooses stage. |
| Reinsert | Same item/grain/exposure, no leavening reset, resumes eligible heat from saved ticks. Any progress>0 is still the loaf's identity, not fresh raw dough. |
| Transfer/drop/reload/restart | Components retain grain, schema and all exposure; removed item pauses cooking. Dropped/held model shows same state. Server restart/chunk unload gives no oven offline catch-up. |
| Final burn | Remain removable severe-burned loaf forever; stop work, no repeated output/event, no deletion or free ingredient recovery |
| Concurrent players / break and extract | Single server content revision/claim. Detach payload before block removal/drop, verify delivery; second actor sees empty/changed state. Do not let both loot table and BE drop the loaf. |

Use max stack 1 for new dough and staged bread, including identical stages, for the first release. This makes differently cooked items unable to stack and avoids equal-stage-but-different-progress merges. A future stacking scheme must require **all components including exact ticks** equal; stage-only stacking must never average/reset progress or create portions. Unknown/corrupt data is retained/refused, not converted to a free finished loaf.

### 9.4 New 3D bread asset contract

Author a low scored loaf mesh for the ordinary content block and its held/dropped item form, not a flat sprite. Proposed dimensions about 10/16 wide ×16/16 deep ×4/16 high, centered in the real cavity; verify these bounds against the **geometry 7 union in every facing and older saved geometries**. Selection/collision must honestly match the loaf so the existing shape-fit veto remains valid. Grain variants may share geometry and a small texture palette, but all cooking stages and both burns must be visibly distinct.

Use immutable stage texture variants or per-draw tint/material selected from saved stage, with sufficient crust/scoring contrast under actual firebox/day/night lighting. Do not modify a shared PNG/atlas color globally: adjacent ovens at different stages must render independently. The same stage resolver/model appearance must drive content rendering and item rendering/predicates, including dropped items, to prevent “burned inside/golden when picked up.” Maintain normal packed light; fire effects can illuminate through the existing renderer but loaf stage is not inferred from brightness. Precompute geometry/stage resources; avoid per-frame mesh rebuilding or per-pixel recoloring.

Asset QA must include pale→golden→dark→two-burned comparisons at identical cameras, native motion over stage boundaries, all facings/materials, held/dropped and removal/reinsertion continuity. This discovery produced no bread asset and no accepted native appearance.

## 10. Validation plan, risks and milestone preparation

### 10.1 Existing commands and prerequisites

Run future commands from the **actual Patch 19 worktree**, with Java 21 and access to the existing Gradle distribution/cache. Dependencies must be cached for `--offline`; otherwise approved normal dependency access is required. Use disposable world/client directories, no live world saves or credentials. Do not start new harness tasks/projects. All commands below are **proposed future checks**, except the explicitly failed focused attempt in section 12.

```powershell
$env:JAVA_HOME = 'C:\Program Files\Eclipse Adoptium\jdk-21.0.9.10-hotspot'

# Existing focused baseline unit selections (also applicable after extensions):
.\gradlew.bat test --tests 'com.seggellion.britannia_mod.bowlpreparation.*' --tests 'com.seggellion.britannia_mod.farming.FarmingHarvestServiceTest' --tests 'com.seggellion.britannia_mod.appliance.ApplianceFuelTest' --tests 'com.seggellion.britannia_mod.appliance.ApplianceHeatTest' --offline --no-daemon --no-configuration-cache --console=plain

# Existing pitcher utility test; extend its assertions later, do not claim current half-water coverage:
.\gradlew.bat test --tests 'com.seggellion.britannia_mod.structure.multiblock.MilestoneFiveUtilityTest' --no-configuration-cache --console=plain

# Existing oven namespace, isolated directory; excludes main-namespace bowl/harvest tests:
.\gradlew.bat runGameTestServer -PgameTestNamespaces=britannia_appliances -PgameTestRunDirectory=run/grain-baking-appliances --no-configuration-cache --console=plain

# Existing persisted installation fixture: two separate runs, same disposable directory:
.\gradlew.bat runGameTestServer -PgameTestNamespaces=britannia_appliance_lifecycle -PapplianceLifecyclePhase=write -PgameTestRunDirectory=run/grain-baking-lifecycle --no-configuration-cache --console=plain
.\gradlew.bat runGameTestServer -PgameTestNamespaces=britannia_appliance_lifecycle -PapplianceLifecyclePhase=read -PgameTestRunDirectory=run/grain-baking-lifecycle --no-configuration-cache --console=plain

# Main mod namespace includes bowl/harvest GameTests AND many unrelated tests: integration gate, not a focused discovery run.
.\gradlew.bat runGameTestServer -PgameTestNamespaces=britannia_mod -PgameTestRunDirectory=run/grain-baking-integration --no-configuration-cache --console=plain

# Native visual QA later, not run in discovery:
.\gradlew.bat runClient -PalligatorClientRunDirectory=run/grain-baking-client --no-configuration-cache --console=plain

# Repository resource validator; scope filters path substrings for the authored resources:
python tools/validate_resources.py --scope cobblestone_oven sandstone_oven

# Final build/package identity gates, later on a reviewable Patch 19 state:
.\gradlew.bat build verifyDeployableJar artifactIdentity --no-configuration-cache --console=plain
```

`build.gradle:109–113,185–211` and `ApplianceLifecycleGameTests` supply namespaces/templates/lifecycle properties. Fresh GameTest directories may require normal EULA/setup and cached native resources. A successful exit must be matched to test reports and required test counts; an empty namespace run is not a pass. New feature unit/GameTest classes and exact future filters belong in the implementation playbook after they exist; none were added here. The existing main namespace is broad, so do not describe its invocation as a focused grain suite.

Native fixture workflow is in `docs/fireplace-oven/VISUAL_FIXTURE.md:3–24`: development-only `/appliancefixture prepare`, `install`, `status`, fresh permission 2 Overworld named `Appliance...`; snapshots and `/appliancecapture` do not themselves qualify appearance or test native player placement packets. Existing fixture has no grain/bread coverage. Later manual native setup or narrowly extended existing fixture is needed; no fixture work is started by this report. Dedicated qualification requires the exact documented loopback/marker safeguards in `DEDICATED_QUALIFICATION.md`; server/client separation and two-user extraction need actual multiplayer, not only singleplayer screenshots. If a browser is used for any supplementary check, **Google Chrome only**. No other browser/support claims.

Resource validator coverage is baked block resources, not sufficient for arbitrary GeckoLib bones/animations or stage state conservation. `--scope` values are path substrings and should match the intended resource family; the above oven example is an existing resource check, not a future mill pass. Packaging rejects dirty release provenance unless explicitly allowed for local builds; do not use `-PallowDirty` to call a release qualified. Report-only dirt must be handled by the normal later review workflow, not a commit/reset in discovery.

### 10.2 Risk-based acceptance matrix

All rows below are **future gates, NOT RUN/PASSED**. P0 denotes loss/duplication/save/permission blockers, P1 core feature correctness/visual requirements, P2 usability/performance/balance limits. Where owner choices remain, acceptance uses the finally approved table, not assumptions.

| ID / risk | Scenario and expected evidence | Method / dependencies |
|---|---|---|
| G01 P0 | Every approved mature custom grain emits exactly 1 sheaf, no product multiplier under Fortune; all nonmature/refused/failed paths match approved policy | Focused transaction tests + registered-world each species, skill bounds and Creative/admin |
| G02 P0 | All affected items keep registry IDs, metadata and old saved inventories/crop IDs; existing seed extract/recipes/vendors/quest facts resolve | Old-save fixture and registry/resource tests; verify no accidental seed rename |
| G03 P1 | All 5 cereals considered; helper noncereals and vanilla wheat explicitly included/excluded; all language/creative/help displays coherent | Inventory diff, locale key check and native tooltips |
| G04 P0 | Tall corn upper/root simultaneous harvest yields once, fake/dispenser/explosion/break no duplicate crop payout; seeds/straw counted separately | GameTests across soil/community/house plots and upper segments |
| M01 P0 |18 cell proposed footprint,3 high, every facing/chunk edge, world border/height, occupancy/entity/fluid/support/foreign house veto atomic; no item loss | Placement plan/rollback tests + native four-facing outline/hits |
| M02 P0 | Breaking any layer/member cancels job/pays input/output/machine exactly once; unrelated replacement retained; unloaded members reconcile | GameTests, denied-drop path, unload and restart fixtures |
| M03 P1 | Fine 10→1 bag;9 refuses;10 works;11 leaves 1; coarse never flour; fine never cracked; actual malt routes to grist only approved mode/ratio | Recipe tests and registered inventory transactions; malt evidence first |
| M04 P1 | Fill n=0,1,10,11,20,21,30,31,40; full input refusal; same thresholds while busy; different species rejected | Pure threshold/slot tests and native all 5 surfaces |
| M05 P0 | Tick 0/99/100 exact start/finish; unload/reload/restart at 1/99/100; no offline payout; full output/busy lever/input/extraction cannot substitute/dupe | Scheduled-time GameTests + persisted restart |
| M06 P1 | Visible oak lever two modes, no hold-to-start; all-facing geometry/collision/interaction/fill/animation align; loop starts/stops, late join sees correct phase | Native recordings, server→two-client and late join snapshots |
| F01 P0 | **10 sheaves→1 bag 20 portions→20 bowls→20 dough→20 loaves**;21 stscoop/mix refused; bag depletion returns no unapproved sack | Exact accounting test across whole loop, reload midbag |
| F02 P0 | Fullbag stack 64 scoop leaves 63 full+one 19 portion bag+one flour bowl; partial bag max 1; component-different bags never merge/refill | Inventory simulation + full inventory/Creative/canceled output cases |
| W01 P0 | Same dough flour +1 water bowl returns 2 bowls; pitcher 2→1 returns 1 bowl+same pitcher;1→0 second;thirdrefused | Live main/offhand dispatch, exact components and container counts |
| W02 P0 | Legacy boolean true loads 2; numeric 1+true stays 1; zero cannot refill on restart; corrupted schema/range refuses intact | Codec/load tests; saved inventory/container/drop roundtrip |
| W03 P0 | Well/source/barrel/trough refill 0/1 to 2, full no-op; nonempty pitcher placement/juice extraction blocked; empty behaviors preserved | Existing utility GameTests + focused new cases, no brewing expansion |
| B01 P0 | One gesture/packet pair commits once; reversed dough hands, empty/juice pitcher, other bowls refuse; no same-press emptying of fresh flour bowl | Bowl guard/hand tests plus actual packet GameTests |
| B02 P0 | Existing dry/fertile recipes, watering/filling and 60 tick emptying still work; flour emptying returns 1 bowl/no quest action; interrupted hold leaves contents | Existing bowl suites and mixed gesture regression |
| D01 P0 | Rest 0/5999/6000; moves/drop/chest/logout/dimensions preserve deadline; restart no reset; unloaded storage advances only with running-server clock | Fake clock/unit + actual inventory and persisted-world tests |
| D02 P0 | Max 1 dough cannot split/merge reset time; malformed/future data no premature completion; no extra yields via copying state | Component validation and container transfer tests |
| O01 P1 | Initial raw plus every approved numbered stage and **both burns** visible inside both oven materials/all facings | Exact heat-step tests; paired native screenshots/recording |
| O02 P0 | Remove at every stage/boundary and partial substage; item retains grain/stage/ticks; held/drop visuals agree; reinsert resumes exact prior exposure | Content transactions, save/load and native visual continuity |
| O03 P0 | Heat 0/unlit/obstructed/unloaded flue pauses; refuel/reignite resumes; no afterheat or restart catch-up; terminal severe burn remains removable | Existing fuel regression + bread integration and restart |
| O04 P0 | One loaf/cavity; several ovens independent; double-user extraction/break/payout no duplication; inventory-full leaves content; no re-deed with bread | Dedicated two-client cases and event-veto tests |
| O05 P0 | Old geometry 2–6 and 7 cavities work without resizing/membership migration; cake/pot/other content untouched; honest bread bounds pass fit | Existing compatibility/GameTests plus new content shape gate |
| O06 P2 | Edibility/nutrition uses approved values; no early/raw/burned healing exploit; old weighted bread vendors remain compatible | Food behavior tests after balance decision |
| S01 P0 | Dedicated server loads without client classes/renderers; unauthorized users cannot operate/place/extract; bad payload cannot set output/time | Server boot and packet validation; preserve existing event protection |
| P01 P2 | Idle mill no scheduled work; active bounded; no chunk forcing/all-installation scans; stage/fill packets only on state changes; client culling covers whole mill | Counters/profile in representative multi-machine scene, late trackers, chunk-edge views |
| R01 P1 | Full/half/empty pitcher and remaining bag count clear; instructions cover hands,20 servings,2 water units, rest, oven readiness/removal | Native tooltip/action-bar review with ordinary player permissions |

### 10.3 Principal risks and mitigations

| Risk | Why it matters / focused mitigation |
|---|---|
| Wrong baseline / unverified deployed state | Local patch-19 is 60 commits ahead of cached tracking. Bind playbook to SHA and recheck before kickoff; don't merge/fetch/switch during discovery. |
| Ambiguous grain set / harvest failures | Tool classification is broader than cereals and mature attempts can fail. Freeze selected species and exact failure interpretation before first implementation gate. |
| Missing malt pipeline | Owner requirement cannot be validated from this baseline. Locate true item/ref/consumer rather than introduce a guessed duplicate. |
| Save/component loss | Legacy flour stacks, partial bag counts, boolean pitcher migration, generic host payload, juice press and pitcher placement can reset/discard portions. One codec and conservation tests on all relevant paths. |
| Container duplication | Shrinking whole pitcher/bag or mutating an entire bag stack duplicates/losses contents. Simulate one-unit extraction, capacity-check replacements and commit once server-side. |
| Asset bounds/export | Current source exceeds 3 high and crank extends 3 deep; arbitrary rotations/fill planes need proper exporter. Preserve source; measure transformed exports and swept bounds before freezing 18 cells. |
| Licensing/provenance | Embedded former-author paths don't license redistribution. Record ownership/permission evidence before shipping copied exports. |
| Oven architecture mismatch | Real cavity is not inventory and low-vault clearance is not full cube. Use ordinary short content; preserve geometry versions, roof originals, rights and occupied-redeed behavior. |
| Stage-only renderer state | Color can revert/dupe on extraction or restart without item data. Saved exposure is authority in item and BE; use identical stage resolver. |
| Clock disagreement | Mill/oven loaded ticks vs dough absolute game-time policy differ intentionally; document each and prove shutdown/logout behavior. |
| Performance / multiplayer | Generic inventory scans or per-tick model packets multiply with machines. Active-only scheduled work, local association, state-change sync and full tracking tags. |
| Gameplay/economy |20 loaves/bag plus old city-stock manufacture affect balance; corn remains edible/seed-extractable under stable-ID rename. Record dependencies; don't modify unrelated economy on assumption. |
| Baseline validation gap | Focused Gradle attempt stopped before tests because cache lock denied. No fresh runtime/test qualification; rerun under normal writable tooling access later. |

### 10.4 Dependency-ordered milestone outline

This is a later-playbook outline, not execution authorization. Every boundary is independently reviewable; don't combine unrelated cleanup into gates.

| Milestone | Intended result and likely touchpoints | Dependencies / assets | Acceptance gate / risks / review boundary |
|---|---|---|---|
| **1. Grain display and one-sheaf harvest** | Stable IDs, selected sheaf language values,1 product contract in `CropRegistry`/selected harvest policy, notes/help and yield-dependent tests; preserve `FarmingBlock`, quest species and quality data | Owner grain/failure decisions; no mill assets required | G01–G04, old-save compatibility, complete selected-grain table. Review boundary: crops/names behave correctly with no mill introduced. |
| **2. Mill source adaptation, structure and controls** | Reviewed copy/export of existing mill,3 high measured footprint, four fill surfaces+empty, oak lever/crank targets, root/member blocks, placement/teardown, renderer/animation, registry/localization | M1; provenance; exporter/scale/facing/18 cell gate. Sources, texture, geo/animation exports, shapes and item appearance | M01–M02,M04,M06,P01,S01. Native all-facing bounds/lever and late tracking. Review boundary: empty/loaded machine lifecycle and visuals, no economic recipe payout yet. |
| **3. Milling recipes and atomic 100 tick jobs** | Recipe type/serializer/data, fine 10→1 bag**20 portions**, coarse outputs, verified malt→grist adapter, input/output/escrow persistence and locking | M2; actual malt source/consumer; owner coarse/grist ratios. Bag/cracked/grist icons/models | M03–M06,F01 input/output portion assertion; interruption/capacity/simultaneous actors. Boundary: milling/conservation complete; no dough/oven work. Block only grist subgate if its evidence remains missing, never claim full milling acceptance. |
| **4. Flour bowls, water portions and dough rest** | Versioned bag 20 counter, stacked-full vs partial handling; pitcher 2/1/0 migration+display/refill and narrow placement/juice safeguards; flour bowl, shared hand planner/emptying integration, unstackable dough 6000 tick deadline and help | M3; timer policy and water-per-dough approval. Bag/bowl/dough sprites/models, half/full pitcher visuals, translatable instructions | F01–F02,W01–W03,B01–B02,D01–D02,R01. One bag yields 20 dough;10 full pitchers or 20 water bowls supply matching water. Boundary: preparation/rest/save loop complete without altering ovens. |
| **5. Staged bread in existing ovens and 3D assets** | New ordinary loaf block/BE+staged item, shared saved exposure resolver, loaded heat progression, safe removal/reinsertion; preserve existing oven structures/fuel and legacy bread | M4; total-stage/timing/edibility choices; new 3D loaf geometry + initial/stage/burn materials and item linkage | O01–O06, native every stage/burn/removal, old oven geometry and cake/pot behavior, dedicated extraction. Boundary: one-loaf-per-cavity baking with persistent states; no new oven/station. |
| **6. Integration and compatibility verification** | Full 10 sheaf→20 loaf loop and grist consumer compatibility, packet/late join, repeated restart fixtures, resource/build/package provenance, user instructions | All prior gates; owner-resolved balance/stages; accepted assets | Complete matrix, exact accounting for 20 bowls/dough/loaves and pitcher halves, prior bowl/farming/oven/wine/merchant regressions, server/client performance. Boundary: reviewed implementation evidence and remaining limitations, no automatic release/deploy. |

Asset preparation can be scheduled within the corresponding milestone, but grain rename/harvest remains the first implementation result. Separate ownership of authoring sources, exports and Java resource consumers in the playbook so model edits are not confused with tested runtime integration.

## 11. Decision register and next-planning blockers

The 20 loaves/bag and 2 bowls/pitcher quantities are **settled requirements**. There is no remaining question about how many loaves a bag supports, whether half a pitcher survives its first bowl-sized mix, or whether a fresh full pitcher must serve two such mixes.

| ID | Genuine owner decision / evidence gap | Recommended default / when needed |
|---|---|---|
| D1 | Does “custom grain” include only 5 cereals, or any of mustard/beans/flax/nightshade because of tool terminology? Vanilla wheat support? |5 cereals only; exclude helper noncereals; vanilla support optional and no vanilla rename. Resolve before M1. Corn's retained food/seed behavior explicitly documented. |
| D2 | Literal one-sheaf guarantee vs existing farming success/failure roll |1 per valid eligible mature transaction, retain skill/tool/protection eligibility; no global RNG change. If owner means successful only, state that exception explicitly. Resolve before M1 acceptance. |
| D3 | **Actual existing Malted Barley ID/ref and brewing grist consumer are missing** on this baseline |Provide/locate correct committed source or authorized relevant work before freezing grist integration; recommend coarse and provisional 1:1 only pending evidence. Concrete M3 grist blocker, not reason to expand beer brewing. |
| D4 | Coarse/cracked ratios, grist yield/packaging |Cracked 1 sheaf→1 plain cracked item; grist retain actual consumer's unit. Gameplay quantity decisions; ten-sheaf fine and 20 loaves remain fixed. |
| D5 | One bowl-water per dough, disposable flour packaging, legacy generic flour's species |Recommend 1 bowl of water + 1 flour portion → 1 dough → 1 loaf; last bag disappears/no sack; `flour`=wheat-compatible. Confirm before M4 balance/compatibility freeze. No decision may reduce 20 loaves/bag. |
| D6 | Seven total including burns, or seven cooking plus two burned; does initial raw count? Stage durations/edibility |Recommend A: numbered 1–7 including 2 burned, raw 0 separate;200 heated ticks/transition; inedible early/burned, values undecided. Resolve before M5 assets/timing gates. |
| D7 | Dough rest locations/offline policy; mill/oven pause policy |Item-form rest anywhere using 6000 server game-time deadline, including logout/unloaded storage while server runs; stopped server pauses. Mill 100 loaded ticks and baking eligible loaded ticks pause while unloaded. Resolve before M4 timer acceptance. |
| D8 | Existing merchant manufacture bypass and corn sheaf edible/seed-extract behavior |Preserve existing recipes/IDs/behavior and record balance effects; no backend edits in this project. Any change requires explicit compatibility scope. |
| E1 | Asset provenance/export/18 cell measured fit not yet qualified |Owner establishes asset rights; later source/export proof including lever and full swept bounds. Concrete M2 asset gate, not need for a replacement mill. |
| E2 | Current test execution lacks writable Gradle cache access |Rerun focused existing tests with normal authorized tooling access; no feature or baseline pass claimed. This limits confidence, not writing a decision-aware outline. |

Routine engineering choices that **do not need another owner gameplay decision**: stable registry IDs for display renames; one server transaction; using saved versioned item components; full tracking tags; active-only work scheduling; partial bag max 1/full bag split; pitcher numeric 2/1/0 over a legacy boolean; declining malformed data; ordinary content blocks in existing oven space; no generic Grabby movement for the economic mill; all-cell rights checks and normal light. Proposed capacity 40, footprint 2×3×3, one loaf/cavity and no separate screen are concrete engineering/product defaults to expose in the playbook; owner can steer them, but discovery is not blocked waiting for routine implementation preferences.

The next step can be a full playbook carrying explicit decision gates. It must not present missing Malted Barley integration, stage counts, absolute harvest success or timing/balance proposals as approved facts. No independent discovery was held back to ask these questions.

## 12. Commands/checks actually run and change audit

### 12.1 Actual investigation and check results

| Command/check actually run | Result / limitation |
|---|---|
| `Get-Content -LiteralPath 'C:\Users\dusti\.codex\attachments\4b706a1c-a472-49ed-bde8-908c766a4376\Pasted text.txt' -Raw`; ancestor `Test-Path`/`Get-Content AGENTS.md`; target `git ls-tree -r --name-only patch-19` for instructions | Read full owner request/conventions; later user quantity additions incorporated. Root target instruction discovered and applied. |
| `git status --short --branch`; `git branch -a`; `git log -1 --format=fuller`; `git worktree list`; `git rev-parse patch-19 origin/patch-19`; `git rev-list --left-right --count patch-19...origin/patch-19`; target `git status --short --branch`, `git log -8 --oneline` | Verified active vs target identity/cleanliness and 60/0 divergence. No network operation or checkout mutation. |
| `Get-ChildItem -LiteralPath 'C:\projects\britannia\raw fiels\grain_mill' -Force`; Python JSON/SHA-256/PNG inspection | Exact folder exists;5 sources parsed, hashes/dimensions/groups/animations read; embedded texture decoded/viewed. No source writes. |
| Targeted `rg --files`, `rg -n/-l` for crop registry/harvest, item IDs, flour/malt/grist/cracked/dough/bread, recipes/tags/economy/quests, bowl dispatch/emptying/mixins, pitcher fill consumers, oven content/heat/persistence, renderers, tests/build/docs | Source inventory/call paths above. Searches used committed clean worktree. Negative findings are bounded to inspected Java/resources/build metadata, not an assertion about all other repos/branches or server datapacks. |
| Numbered Python reads and `Get-Content` of the source references cited above | Established live logic rather than relying on filenames or historical reports. Some early guessed filenames/PowerShell wildcard arguments did not exist; corrected to actual `FarmingBlock`, `bowlpreparation`, file globs and concrete paths before drawing conclusions. `src/generated/resources` is configured but absent in this worktree. |
| Broad Python recursive JSON inventory attempt | Interrupted without usable output because it was slow; replaced by bounded `rg` searches in actual data/resources. Not counted as completed exhaustive JSON validation. |
| `python tmp/grain-mill-discovery-20261103/audit_model.py` (outer root) | Initial matplotlib-based attempt failed (module unavailable); replaced with installed NumPy/Pillow. Initial root-pivot lookup bug corrected. Final 102 sample audit and diagnostic PNG completed; reported bounds use corrected main pivots. Diagnostic image/texture viewed, no native/exporter qualification. |
| `Get-Command java,python`; installed JDK directory listing; `java -version` on inherited PATH | PATH resolved Oracle Java 8 shim, no JAVA_HOME; invocation produced no output and was interrupted before Gradle. No tests ran from that first invocation. |
| Process-local `JAVA_HOME='C:\Program Files\Eclipse Adoptium\jdk-21.0.9.10-hotspot'`; explicit Java `-version` | Succeeded: Temurin OpenJDK**21.0.9+10**. No global environment edit. |
| `.\gradlew.bat test --tests 'com.seggellion.britannia_mod.bowlpreparation.*' --tests 'com.seggellion.britannia_mod.farming.FarmingHarvestServiceTest' --tests 'com.seggellion.britannia_mod.appliance.ApplianceFuelTest' --tests 'com.seggellion.britannia_mod.appliance.ApplianceHeatTest' --offline --no-daemon --no-configuration-cache --console=plain` in target with JDK 21 | **Failed before Gradle/test execution**, exit 1: `FileNotFoundException ... C:\Users\dusti\.gradle\wrapper\dists\gradle-8.9-bin\90cnw93cvbtalezasaz0blq0a\gradle-8.9-bin.zip.lck (Access is denied)`. Filesystem permission boundary, not a failed test assertion. No escalation or dependency download attempted. |
| `Test-Path docs/discovery/PATCH_19_GRAIN_MILL_AND_BAKING_DISCOVERY.md` in target | False before writing, so no existing report overwritten. |
| `git diff --stat`, target/root status, final tracked-diff and raw-hash comparisons | Discovery-only audit recorded below; final report is sole new nonignored target path. |

No GameTests, broad unit suite, build/package, native client, browser tests, resource-validator execution, model exporter, external brewing/economy calls, deployment or publishing were run. No new implementation tests/harness tasks were written. Proposed commands/acceptance cases are not completed results. Access denial is reported as a local execution limitation; it was not an automatic approval-review rejection and no user approval was solicited.

### 12.2 Before and after working-tree status

Active outer root **before**:

```text
## patch-18...origin/patch-18
?? ULTIMACRAFT_PATCH18_0.1.8d_ALLIGATOR_CODEX_KICKOFF.md
?? ULTIMACRAFT_PATCH18_0.1.8d_ALLIGATOR_HOTFIX_PLAYBOOK.md
?? ULTIMACRAFT_PATCH18_0.1.8d_EDGE_FENCE_HOTFIX_PLAYBOOK.md
?? ULTIMACRAFT_PATCH18_0.1.8d_PLASTER_CORNER_HOTFIX_PLAYBOOK.md
?? ULTIMACRAFT_STARFARER_MEDALLION_PHASE2_CODEX_KICKOFF.md
?? ULTIMACRAFT_STARFARER_MEDALLION_PHASE2_PATCH18_PLAYBOOK.md
?? docs/ULTIMACRAFT_PATCH19_APPLIANCE_VISUAL_FIRELEVEL_CORRECTION_PROMPT.md
?? docs/ULTIMACRAFT_PATCH19_FIREPLACE_OVEN_CODEX_KICKOFF.md
?? docs/ULTIMACRAFT_PATCH19_FIREPLACE_OVEN_DISCOVERY_REPORT.md
?? docs/ULTIMACRAFT_PATCH19_FIREPLACE_OVEN_PROJECT_PLAYBOOK.md
?? docs/ULTIMACRAFT_PATCH19_REALISTIC_LOW_VAULT_OVEN_PROMPT.md
?? docs/hotfixes/edge-fence-0.1.8d/
```

Target Patch 19 **before**:

```text
## patch-19...origin/patch-19 [ahead 60]
```

Target Patch 19 **after** (ordinary status groups the new directory):

```text
## patch-19...origin/patch-19 [ahead 60]
?? docs/discovery/
```

Expanded status identifies only `docs/discovery/PATCH_19_GRAIN_MILL_AND_BAKING_DISCOVERY.md`. Active outer-root status is unchanged. `git diff`/`git diff --cached` contain no tracked modifications in either checkout; both HEADs unchanged. Final SHA-256 comparison confirms all 5 rawmodels unchanged. Temporary audit script, JSON and diagnostic PNGs live only in outer-root **ignored** `tmp/grain-mill-discovery-20261103/`, outside tracked source, not production assets or additional deliverable documents.

No reset, clean, stash, rebase, commit, push, merge, publish, deployment, dependency upgrade, production-code/resource/model edit or branch switch occurred. **Only this discovery report was added to the Patch 19 repository worktree. Stop here; the outline is not authorization to execute it.**
