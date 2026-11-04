# Patch 19 grain mill, malting and baking â€” execution record

Controlling plan: [PROJECT_PLAYBOOK.md](PROJECT_PLAYBOOK.md), supplied by the owner on 2026-11-03. The direct chat instruction additionally authorizes the final local merge into `patch-19` **after required gates pass**. No remote push/deployment is authorized. Discovery proposals superseded by that plan are historical, not current requirements.

## Source and working-state boundary

- Actual feature checkout: `C:/projects/britannia/mod/Britannia_Mod/tmp/grain-mill-baking-source`.
- Feature branch: `codex/patch19-grain-mill-baking`, created from **local** `patch-19` at `88631da351010f6d689adb1221c51e0c32305044`.
- Existing Patch 19 checkout: `tmp/medallion-patch19-port`, same HEAD, initially only untracked `docs/discovery/PATCH_19_GRAIN_MILL_AND_BAKING_DISCOVERY.md`. Its original report is preserved; a byte-for-byte copy is included in this feature branch.
- Cached `origin/patch-19`: `0efa39ea70b2c0071c4c9aaf1a32c79d7ba35b2a`; local Patch 19 is 60 commits ahead. No fetch/reset/replacement.
- Outer checkout remains `patch-18` at `92d2da37b059f6170cc6329333ffaaa4c7977f58`; its existing untracked documents (including an owner-provided playbook copy) are not part of feature commits.
- Applicable target `AGENTS.md` read: preserve version **0.1.9**, deployable bundled JAR identity/provenance and Chrome-only browser testing. No nested tracked instruction files found.
- Versions revalidated: Minecraft 1.21.1, NeoForge 21.1.72, GeckoLib 4.6.6, Java toolchain 21, Gradle 8.9. No dependency or global environment changes.

## M0 identity and prerequisite findings

### Wheat â€” isolated unresolved identity

`farming/CropRegistry.java:109` defines crop ID `wheat`, seeds `minecraft:wheat_seeds`, harvest `minecraft:wheat`. Item/block registry searches and current Java/resources contain **no distinct Britannia Wheat registration**. `economy/CommodityMappings.java:64` maps the vanilla wheat registry ID to the existing wheat commodity. This is evidence of one shared source identity, not evidence that two requested wheat products are interchangeable.

Owner clarification received during M0: **“The custom-soil wheat is Britannia Wheat; define a compatible way to distinguish its harvests.”** The verified custom-harvest path already writes `CropId=wheat` through `CropQualityCalculator.applyQuality`. Use that persistent provenance to distinguish Britannia Wheat while retaining `minecraft:wheat`. Plain unmarked wheat stays vanilla; do not classify by a mutable display name. Existing marked custom-soil wheat can be recognized without rewriting saves. No new registry ID, crop/seed rename, or global inventory migration is needed. Record both requested recipe identities against the one physical item ID plus the saved discriminator.

Vanilla wheat loot was read directly from pinned 1.21.1 `client.jar`, path `data/minecraft/loot_table/blocks/wheat.json`. The mature product pool emits exactly one `minecraft:wheat`; Fortune's `apply_bonus` is attached **only to the separate seed pool**. No new RNG or loot-table replacement is needed. Vanilla explosion decay remains unchanged. Cached jar SHA256: `499f6897d1837516680f3114072d8106e11c9adcd933fe5cf051b551089b0c99`.

### Deeds and model tooling

Oven deeds register through `appliance/ApplianceRegistry.java` and appear in the existing creative tab (`CreativeTabRegistry.java:42`). No oven-deed baker/vendor acquisition was found in the scoped economy source/resources. Mirror admin/creative availability, without inventing a vendor or price.

Existing axe confirmation uses `ApplianceConfirmation` â†’ `GrabbyDestructionSessions` â†’ `GrabbyDestructionService.confirm`. Its target currently identifies an appliance journal entry; a mill needs a narrow target adapter rather than pretending to own a chimney installation. Placement uses client intent payloads, server validation, owner geography and rollback. Do not directly mutate SavedData inside an item-use snapshot.

The raw model directory exists at exact `C:/projects/britannia/raw fiels/grain_mill`; originals remain read-only inputs. Blockbench is installed under `C:/Users/dusti/AppData/Local/Programs/Blockbench`. Installed application presence does not prove a compatible GeckoLib exporter/plugin or successful export. Native Minecraft and model-export QA remain unexecuted prerequisites, not accepted visual evidence.

### Baseline attempts

1. Git worktree creation initially hit sandbox Git-metadata permissions, then succeeded using the authorized elevated tool invocation; no existing branch moved.
2. Selected Java 21 process-locally. Elevated Gradle now accesses the existing wrapper/cache. First focused baseline attempt with `--offline` failed before compilation because the fresh worktree lacked local Minecraft `metadata.json`.
3. Retried the same pinned focused selection without `--offline` to initialize ordinary worktree caches. **PASS: 57 tests, 8 suites, zero failures/errors/skips**, BUILD SUCCESSFUL in 6m39s. See `evidence/m0-baseline-tests.json`. No package/native gate is implied. Unchanged production classes/resources were materialized before M1 edits; new feature tests were added after baseline completion.

## Milestone and acceptance ledger

| Milestone | Required result / acceptance IDs | Current status |
|---|---|---|
| M0 | Verified target, wheat mapping/gap, baseline, tool/deed map | COMPLETE; wheat resolved by owner, 57 baseline tests pass, native/export prerequisites identified |
| M1 | Names and successful yield=1, failures/seeds/straw preserved; A01â€“A02 | NOT STARTED |
| M2 | 20-portion bags, pitcher 2/1/0, ingredient/data identities; A02,A07â€“A08 | NOT STARTED |
| M3 | Supplied model + oak lever + 18-cell deed/axe lifecycle; A03â€“A04 | NOT STARTED |
| M4 | Ten-input fine/coarse/grist, 100 ticks and escrow; A05â€“A06 | NOT STARTED |
| M5 | Scoop, dough, 6,000-tick shared rest, soaking and help; A07â€“A10,A16 | NOT STARTED |
| M6 | One-content oven, eight bread appearances, 600/1,200/1,800/2,400/3,000/3,600/4,200 exposure; A11â€“A12 | NOT STARTED |
| M7 | 1 barley+1 water bowl, 6,000 rest+1,200 dry, 1 malt+1 returned bowl; A13 | NOT STARTED |
| M8 | Full loops, regression, native, dedicated, performance/package; A14â€“A17 | NOT STARTED |

All acceptance A01â€“A17 remain NOT RUN until specific executed evidence is recorded. In particular there is no feature JAR, native visual evidence, final merge or completion claim.

## M1 working changes and validation in progress

Selected soil definitions (`barley`, `oats`, `rye`, `corn`, `wheat`) now use successful yield 1..1. `FarmingHarvestService` and the harvesting transaction are unchanged: failures, skill/tool/plot gates, seeds, straw, quality, crop cycle and practice retain their existing path. Vanilla mature wheat's existing one-product loot is retained, including seed-only Fortune; no vanilla loot replacement or new failure roll. English item names are sheaves; common-side item-name projection distinguishes provenance-bearing Britannia Wheat without mutating old stacks or overriding anvil custom names. `Grain` defines the six approved identities separately from tool categories.

New focused unit tests cover selected/excluded definitions, seed rates and the two wheat identities. Registered-world tests cover real soil success/failure with Fortune, repeated segment calls and vanilla mature/immature loot. Tests are **not yet accepted**.

Validation commands actually attempted after these changes:

- `gradlew.bat test --tests com.seggellion.britannia_mod.baking.GrainContractTest --tests com.seggellion.britannia_mod.farming.FarmingHarvestServiceTest --tests com.seggellion.britannia_mod.farming.CropRegistryBootstrapTest --offline --no-daemon --no-configuration-cache --console=plain`: stopped before compilation in NeoGradle's pinned server-executable cache task.
- Same command without `--offline`: running; production Java compilation has no errors (100 existing deprecation/annotation warnings). Resource copying is slow; a targeted `jcmd` dump confirmed the execution worker inside Gradle `ProcessResources.copy` / `FileInputStream.open`, not a test deadlock. No bypass/exclusion of checks.

No M2–M8 feature work or final integration has started while this M1 gate is pending.

### M1 focused unit result

**PASS: 9 tests, 3 suites, zero failures/errors/skips**, normal-mode build successful in 15m07s. Exact suites: `baking.GrainContractTest` (3), `farming.CropRegistryBootstrapTest` (4), `farming.FarmingHarvestServiceTest` (2). Evidence: `evidence/m1-unit-results.json`, `evidence/m1-unit.txt.gz`. This is not yet full M1 acceptance.

Registered-world check running separately: `gradlew.bat runGameTestServer -PgameTestNamespaces=britannia_grain -PgameTestRunDirectory=run/grain-baking-m1 --no-daemon --no-configuration-cache --console=plain`. It uses a new disposable directory with EULA acceptance, not an existing gameplay save. The two new GameTests exercise real soil transactions/Fortune/repeated segment calls and vanilla wheat loot. No zero-test run will count as success.

Additional M0 prerequisite check: the installed Blockbench plugin directory contains `geckolib.js` and its description. Presence is verified; adapted source/export/render correctness remains an M3 gate. No model or native-game visual review has yet occurred.

### Native source inspection (M0 prerequisite follow-up)

The owner offered an idle desktop after intermittent stale-control errors. On retry, native Blockbench opened the exact raw main model. It explicitly reported **Invalid Format: `animated_entity_model` is not available** despite the installed GeckoLib plugin. After dismissing that informational notice, the source geometry and embedded timber/mechanical texture were visible. This establishes a required working-copy format conversion; it does not validate a GeckoLib export, full adapted bounds/animation, or in-game mill appearance. No model-save/export/edit command was issued. SHA256 comparison after the inspection confirms all five raw models unchanged. The original model is left open in Blockbench; no unrelated app was controlled.

### M1 first registered-world attempt: fixture error, corrected

The dedicated GameTest server loaded mod 0.1.9 and reached test startup, then failed **before either test** because NeoForge automatically prefixes the holder namespace: qualified template became invalid `britannia_grain:britannia_mod:service_npc_spawn_test_empty`. Retained as `evidence/m1-gametest-template-failure.txt.gz`. Corrected to a bare template name, with a `britannia_grain` alias generated by the existing template task from the same encoded empty fixture. The alias is excluded from all JARs. No version/provenance gate changed, no new harness task, and no feature behavior changed. Rerun pending.

### M1 initial registered-world result

**PASS: both required tests, zero failures**, normal build successful in 11m30s. The corrected fixture loaded and real successful/failed soil harvests and vanilla Fortune loot checks ran. Evidence: `evidence/m1-gametest-two-checks.txt.gz`. The isolated server has no owner authentication token; existing asynchronous skill-post attempts log missing-token warnings, not successful external writes. Expanded five-test selection now additionally reuses existing soil refusal/tool costs, ownership/Creative and tall-crop race/reload contracts; new assertions verify straw, bounded seeds and saved wheat discriminator/name components. This expanded selection remains unaccepted until executed.

### M1 completed gate

**PASS: 5 required registered-world tests, zero failures**, BUILD SUCCESSFUL in 15m34s. Exact command and compiled M1 class hashes: `evidence/m1-harvest-result.json`; log: `evidence/m1-gametest-expanded.txt.gz`. The five tests include the two new grain checks and three narrow invocations of existing soil-refusal/cost, ownership/Creative, and tall-crop race/reload contracts. Assertions cover straw, bounded seed output, selected yield/failure with Fortune, saved custom-wheat components and its translatable name. Nine focused units also pass. Review confirms the harvest transaction/probability and all nonselected crop definitions remain unchanged. A01 is accepted; A02 grain discriminator compatibility is accepted. Native source inspection image: `evidence/m0-source-blockbench.png`; this is source-only evidence, not an adapted/in-game mill gate.

M2 data/planners were prepared independently while the expanded M1 regression was running; they were not part of that compiled harvest run and are not accepted by it. M2+ production paths remain uncommitted.

## M2 implementation and gate in progress

Versioned `BakingState` and `WaterPortions` validate saved kinds, grains, quantities, deadlines and exposure. The three old flour IDs are retained with conservative full-bag legacy interpretation. New flour/cracked bags, malt, grist, flour bowl, dough and soaking bowl IDs are registered. Partial bags and timed portions have maximum count one. `FlourScoop` and `BakingInventoryPlan` split paid bags, preserve quality/provenance and preflight/revalidate complete destinations without drops. These planners are not yet connected to survival hand preparation (M5). Existing source/well/barrel/trough refill paths share two-unit water; full refills do nothing, malformed data refuses, juice requires zero water and nonempty placement refuses. See `PORTION_DATA.md`.

Original inventory sprites and item models are generated by `tools/generate_baking_item_assets.py`; contact sheet `evidence/m2-item-assets.png` was directly reviewed. **PASS** scoped existing resource validator: `python tools/validate_resources.py --scope flour cracked_ grist_bag malted_barley soaking_barley_bowl dough`, zero scoped errors/warnings (14,217 existing out-of-scope findings suppressed), `evidence/m2-resources.txt.gz`. No native-game appearance gate is implied.

Running: `gradlew.bat test --tests com.seggellion.britannia_mod.baking.* --tests com.seggellion.britannia_mod.bowlpreparation.* runGameTestServer -PgameTestNamespaces=britannia_grain -PgameTestRunDirectory=run/grain-baking-m2 --no-configuration-cache --console=plain`. Expected selection is 43 focused units and ten registered-world checks (five M1, five M2); counts must be verified from actual results. No M2 result accepted yet.

### M2 unit result / independent model preparation

**PASS: 43 focused units, nine suites, zero failures/errors/skips**, `evidence/m2-unit-results.json`. The combined command continues into the ten-test dedicated-world selection; full M2 acceptance remains pending. Source assets were separately copied byte-for-byte into `content/grain_mill/source` with `source-manifest.json`. A compatibility-only format copy and `tools/prepare_grain_mill_model.py` prepare a separate 0.81-uniform-scale working project, four source fill surfaces, two oak-lever cubes and the retimed five-second source-derived animation. No runtime mill resource/controller exists yet. Native export compatibility, swept bounds and M3 review remain pending. Blockbench again reported competing desktop input during attempted open; no model edit/save/export occurred through the UI.

### M2 first world attempt and correction

Combined command completed in 12m41s: **43 unit checks pass; 9/10 world tests pass; one world failure** at the final empty-pitcher juice assertion. The fixture inserted unknown `test_grape`, whose existing `GrapeVarietyManager.getVariety` intentionally falls back to green Concord, while the assertion expected red juice. Corrected the fixture to built-in `concord_red`, separating empty-press and exact red-juice count assertions. No winery production behavior changed for this correction. Original result retained as `evidence/m2-first-world-attempt.txt.gz`. Added new flour/portion/whole-bag identities to the existing generic set-down tag and positive eligibility assertions before the already-tested opaque serialization. A registered-world rerun is required; no M2 completion is claimed.

### M2 completed gate

**PASS: all 10 required registered-world tests, zero failures**, BUILD SUCCESSFUL in 9m16s after the fixture correction. Exact summary: `evidence/m2-result.json`; lossless log: `evidence/m2-world-rerun.txt.gz`. All 43 focused units and scoped resource validation also pass. New bag/portion set-down eligibility is positively checked along with exact opaque payload/container serialization. Malformed/legacy precedence and full inventory/stale destination refusal retain saved evidence. M2 data-layer portions of A02/A07/A08 are accepted; survival mixing, real gesture delivery, long-running rest/storage and native visuals remain their later milestone gates. M1 was rerun with the ten-test selection and remains passing.
