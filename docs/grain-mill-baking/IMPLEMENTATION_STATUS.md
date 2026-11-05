# Patch 19 grain mill, malting and baking â€” execution record

Current shallow closed-bag correction: [three individual sacks per block, migration and current gate results](flour-bags/shallow-stacks/QUALIFICATION.md). This supersedes earlier full-height closed-sack geometry; historical results below retain their original scope.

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
| M1 | Names and successful yield=1, failures/seeds/straw preserved; A01–A02 | COMPLETE; 9 units and 5 world tests pass |
| M2 | 20-portion bags, pitcher 2/1/0, ingredient/data identities; A02,A07–A08 | COMPLETE data layer; 43 units and 10 world tests pass |
| M3 | Supplied model + oak lever + 18-cell deed/axe lifecycle; A03–A04 | COMPLETE; supplied-model export, backend lifecycle and native fill/facing/light/culling/work/late/pause/lever/deed/axe checks pass |
| M4 | Ten-input fine/coarse/grist, 100 ticks and escrow; A05–A06 | COMPLETE; all recipes/timing/escrow, physical and JVM persistence, native work and actual two-client one-bag race pass |
| M5 | Scoop, dough, 6,000-tick shared rest, soaking and help; A07–A10,A16 | COMPLETE; exact portions/water/press/rest plus real6000 storage/logout/restart and native hand/60-tick emptying pass |
| M6 | One-content oven, eight bread appearances, 600/1,200/1,800/2,400/3,000/3,600/4,200 exposure; A11–A12 | COMPLETE; staged bread/one-content oven,48 historical cases, full twenty-loaf loop, physical eviction/JVM restart, native appearance and two-client extraction pass |
| M7 | 1 barley+1 water bowl, 6,000 rest+1,200 dry, 1 malt+1 returned bowl; A13 | COMPLETE; full paid ten-portion actual rest/dry/grist chain, exact original bowls, partial/restart/capacity checks pass |
| M8 | Full loops, regression, native, dedicated, performance/package; A14–A17 | COMPLETE feature gates; clean0.1.9 package and native binding pass; final local integration/HEAD-bound delivery follows |

Initial M0 status: all acceptance A01–A17 remain NOT RUN until specific executed evidence is recorded. In particular there is no feature JAR, native visual evidence, final merge or completion claim.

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

## M3 source asset and native export progress

Owner confirmed desktop idle again. Native Blockbench now recognizes the working copy as **GeckoLib Animated Model**, without the raw format warning. Direct review rejected an initial floating lever and then an occluded attachment; retained PNGs identify both. The final outboard oak mount intersects the timber rim and its separate handle is visible. `evidence/m3-blockbench-attached-lever.png` is the accepted static source view, not Minecraft evidence.

The installed GeckoLib plugin exported `content/grain_mill/native-export/grain_mill.geo.json` and `grain_mill.animation.json`, then a separate native `.bbmodel` project was saved in that folder. Exact hashes and counts are in its `manifest.json`: all **92 cubes**, four independently named fill bones, mount/lever bones, five-second animation; original 64x64 atlas SHA256 retained. Raw originals rehashed unchanged. Runtime resource copies are byte-for-byte native exports. `tools/audit_grain_mill_bounds.py` bounds the adapted motion and lever using analytic single-axis extrema, linear translation endpoints and a conservative union of six cube Euler orders: model-unit min [4.66,0.1471,3.52725], max [27.34,47.64073,44.47275] within [0,0,0]..[32,48,48]. Export/runtime transforms and native animation remain separate gates.

Pinned GeckoLib4.6.6 bytecode was inspected locally: cube origins and pivots reverse the Bedrock exporter X sign, and GeoBlockRenderer supplies the expected (0.5,0,0.5) centre translation. `MillGeometry` now defines one centred transform for cells, controls and render bounds; its focused tests are written but not yet executed. No mill controller/deed lifecycle or payout is implemented yet. M3 is not complete.

### M3 saved-state implementation and focused validation in progress

`MillContents`, `MillMode` and `MillStructures` now own the capacity-40 component-preserving input, output, immutable job snapshot fields, identity/house/facing, and one recovery owner with deferred cell cleanup. Unknown/malformed journals and rows retain evidence and refuse new placement. Chunk/member indexes avoid all-installation scans. The delivery planner has a source-claim hook after player-slot revalidation and before inventory writes. These are foundations; placement/teardown/render controls are not connected yet.

Running focused command: `gradlew.bat test --tests com.seggellion.britannia_mod.mill.* --tests com.seggellion.britannia_mod.baking.BakingInventoryPlanTest --no-configuration-cache --console=plain`. Expected 15 checks, actual result pending; production compilation passed without errors. Static collision generation is prepared separately from 83 audited timber/stone/mechanical-sweep boxes, excluding visual fill/falling-grain surfaces. Do not execute Java-generation or resource integration during the active build. Inspection of native export found each zero-height fill plane has both up/down coplanar UV faces; `tools/integrate_grain_mill_exports.py` is prepared to keep the supplied upward grain UV alone for the no-cull runtime material. It is not yet executed; current runtime files still equal the native exports. Native Minecraft checks remain unexecuted.

### M3 first focused result

**PASS: 15 tests, four suites, zero failures/errors/skips**, BUILD SUCCESSFUL in 8m41s. `evidence/m3-state-unit-results.json`, `evidence/m3-state-unit.txt.gz`. This accepts the tested transform/buffer/escrow/journal data foundation and the unchanged inventory-plan checks; no placement, teardown, runtime controller or Minecraft rendering gate is implied. Runtime source generation/integration can now proceed after the completed build.

### M3 live lifecycle work / runtime integration

After the foundation build finished, collision source generation and runtime export integration executed. The runtime derivative keeps only the upward supplied UV face on each of the four zero-height grain surfaces, preventing coincident front/back faces under no-cull rendering. All other native geometry values and animation bytes remain unchanged; the source atlas is unchanged. See `content/grain_mill/runtime-manifest.json`. The earlier exact-copy runtime statement describes the pre-adapter snapshot.

Eighteen UUID-stamped members, one rendered root, deed-intent validation, aggregate placement/veto/rollback, native world controls, component-preserving buffer delivery and deferred damage recovery are now connected. Placement and use reuse the existing house/admin policy through narrow helpers; the original oven authority now delegates to that identical policy. An interrupted cleanup never removes a foreign replacement UUID. Canceled item-entity recovery stays journal-owned for retry. New mill warnings reuse the existing one-per-player confirmation TTL/confirm/cancel lifecycle through a separate optional display channel; the old warning wire enum is never sent the new mill action.

Conservation choice: a mill deed is consumed and returned once in every game mode. This is specific to the new mill and does not change Creative oven placement. Like M2 hand preparation, it prevents mode switching from generating paid project contents. Acquisition mirrors the current admin/Creative oven-deed availability; no new price or NPC was introduced.

Running focused placement/collision/shared-confirmation/authorization unit command, followed by registered-world placement/veto/damage checks when it compiles. These gates, and native Minecraft light/culling/fill/control review, are still pending. The crank does not yet start processing; recipe activation is M4.

### M3 first live compile and correction

The first live-source compile stopped before tests: an invalid override annotation on the custom render-bounds helper, and the appliance claimed-position helper still had package visibility. Corrected the annotation and exposed the existing fresh-copy query without changing its behavior. The first failure log is retained as `evidence/m3-first-compile-failure.txt.gz`. A narrow native scene command was subsequently added under the existing excluded gametest package, guarded by the Appliance disposable-world convention; no new Gradle harness task. It was created after the first compiler source list was captured and is included in the next compile. Rerun pending.

Production compilation of the corrected first candidate passed (100 existing warnings). The native scene class is present in its compiled output. Scoped mill resources pass with zero errors/warnings; 14,217 unrelated existing findings suppressed, `evidence/m3-resources.txt.gz`. While resources/tests of that captured candidate continue, review prepared stricter recovery-row validation and a membership guard for copied/out-of-footprint member UUIDs. These post-compilation production edits are not certified by the active candidate run; they require a subsequent compile and focused rerun before M3 acceptance.

### M3 first live candidate unit result

PASS: 38 focused units, seven suites, zero failures/errors/skips. `evidence/m3-first-live-unit-results.json`. Selection includes all mill units, existing axe confirmation units and appliance geography units. The combined command is starting the registered-world tests. Stricter recovery-row / copied-member guard and extra reload/copy assertions are prepared for the subsequent compile; they are not accepted by this first compiled snapshot. Byte-bound source/export/evidence paths now have explicit Git attributes so Windows autocrlf cannot invalidate native hashes at integration.

### M3 first live candidate world result

PASS: all 13 required registered-world tests, zero failures; BUILD SUCCESSFUL in 12m36s. The ten previous grain/portion checks remain passing; three new mill checks cover four facings, one root/18 identities, single-use axe payout, aggregate veto/obstruction, stranger/Creative refusal, capacity payment, full-destination refusal, canceled recovery delivery, foreign replacement survival and repeated-member recovery. `evidence/m3-first-live-result.json` pins compiled mill class hashes; lossless log `evidence/m3-first-live-checks.txt.gz`. This does not accept the newer hardening or native visual gates.

A frozen-source rerun now includes stricter noncommitted payment/content validation, out-of-footprint copied-UUID guards, authoritative lever/crank ray checks, saved BE/journal identities, sturdy-floor refusal and redacted tracking assertions. Its command continues into the isolated native development client only after units and the 13 world tests pass. Native world and evidence remain pending.

Renderer review against the pinned 1.21.1/NeoForge sources found that normal block-entity iteration starts from visible root sections. A finite renderer AABB is then frustum-checked, but cannot by itself include a culled root section. The native candidate boundary review must therefore include this case; the follow-up will use NeoForge's normal off-section registration only for roots spanning section boundaries, retaining the finite installation AABB and the normal finite render distance. No infinite bounds or always-visible model are appropriate. This review finding is not a native pass.

### M3 hardened server result / native launch

PASS: 39 focused units in seven suites, zero failures/errors/skips, and all 13 required world tests. Additional assertions validate sturdy support, every saved member UUID/root, installation-journal roundtrip, ignored out-of-footprint copied UUIDs, tracking-data redaction, and stricter teardown ownership. Evidence: `m3-hardened-unit-results.json`, `m3-hardened-result.json`, `m3-hardened-server-checks.txt.gz`. The combined Gradle command proceeded to `runClient`; its overall completion remains pending native save/exit.

The actual isolated Java21 Minecraft 1.21.1 / NeoForge21.1.72 client opened and reached native mod/resource loading. No GLFW failure. The unrelated retail Minecraft 1.20.1 window remains separate. Native mill/world review is not yet accepted.

### M3 first native candidate rejected and correction prepared

Actual native Minecraft opened the fresh `Appliance Grain Baking` superflat world and placed four mills through production deed transactions. The supplied model/atlas and attached lever are visible. Native commands changed the server to COARSE, but its lever retained the FINE pose. Rejected, with original F2 framebuffers in `evidence/m3-native-first` and full log `m3-first-native-run.txt.gz`. The world saved and client exited normally0; combined Gradle BUILD SUCCESSFUL in17m46s certifies the server gates, not native appearance.

Pinned NeoForge `IBlockEntityExtension.onDataPacket` calls full `loadWithComponents`, whereas chunk tracking uses `handleUpdateTag`. Added the mill's explicit incremental packet override so both paths apply only its redacted view. A registered-world regression now exercises real initial/update packet methods, fill/mode changes and retained full identity. Added conditional cross-section renderer registration with the same finite installation bounds/default64-block render distance, and a focused boundary unit. The native scene camera now interprets its coordinates as eyes and records intended scene state plus actual class/resource hashes. These corrections require a new frozen-source compile, focused gates and native rerun.

### M3 packet/culling correction server gate and desktop lock

PASS: 40 focused units in seven suites, zero failures/errors/skips, and all 13 required world tests. The real incremental packet regression now passes; finite section classification also passes. See `evidence/m3-view-fix-result.json` and `m3-view-fix-server-checks.txt.gz`. Corrected client quick-play reopened the same saved native world. Windows then showed its lock screen and activation failed; no further UI input was attempted. An asynchronous unlock request is pending. The corrected native visual review remains unexecuted, so M3/A04 are not accepted as complete.

The running native client's compiled classes/resources stay frozen. M3 work is being checkpointed on the feature branch. Independent processing/preparation work may continue in a separate local worktree based on this checkpoint while the desktop is locked, preserving the native runtime and its hash binding. This is not final integration or a release-qualified artifact.

## M4 independent processing work while native desktop is locked

To preserve the running M3 native client's actual compiled files and resource hashes, continuation uses `tmp/grain-baking-processing`, branch `codex/patch19-grain-baking-processing`, based on the tested feature checkpoint `b20bb36d61b8dfe974d84474fdebbec5fc437c6f`. It is the same Patch 19 project, with inherited local Patch 19 commits and unchanged version 0.1.9. No other patch branch moved. It will be integrated back into the main feature branch before the final project gates. M3's corrected native idle/fill/culling review still requires the pending desktop unlock; paid processing also supplies M3's remaining work-animation gate.

Thirteen mode-aware datapack recipes now enforce exactly ten approved inputs, one canonical bag, and 100 eligible ticks: six full twenty-portion flours, six whole cracked bags, and ten Malted Barley to one coarse grist bag. Raw barley is never grist; fine malt and excluded grains refuse. Activation resolves and captures an immutable paid batch/result/recipe/mode/epoch. The contents ledger splits exactly ten while retaining individual components and unprocessed remainders; tick99 is unpaid, tick100 settles once, occupied output prevents another start, and work never repeats automatically.

Server scheduled work verifies only the installation's eighteen cells, pauses on unload notifications or missing FULL chunks, resumes from load events, and deduplicates all member/root wakeups by actual server gameTime. Its saved epoch must match the job. Invalid captured interpretations retain escrow and refuse a guessed product. Progress packets occur every five eligible ticks plus changes/completion; idle has no recurring schedule. Rendering may interpolate those observations, while processing never reads wall time.

Milling uses the floored count-weighted existing grain quality without a bonus. Common source metadata is retained; differing regions are not replaced by a made-up city. Passive counted source records retain each complete source stack/component set, respecting source stack limits, so aggregation does not erase differing provenance. Identical whole bags remain stackable. Neither cracked nor grist bags acquire flour-portion semantics.

New checks are written for the 9/10/11 and capacity/escrow ledger, 99/100 save boundary, weighted quality/provenance, all thirteen registered recipes, real hundred-tick scheduling, recipe-set removal during a job, two independently authorized collectors, unfinished-job canceled refunds, and unload-notification/same-tick wakeups. These are pending execution; actual physical chunk unloading/restart and native animation remain additional gates.

### M4 first processing result and remaining persistence checks

PASS: 47 units, nine suites, zero failures/errors/skips; all 17 required world tests pass; BUILD SUCCESSFUL in8m24s. Actual recipe data loaded all13 rows. The real scheduled job remained unpaid at99 and paid the captured bag at100 even after replacing the live recipe set with empty. Both independent authority paths collected only one result. Interrupted jobs retained exact tagged escrow through vetoed delivery and saved-journal roundtrip. Evidence: `evidence/m4-first-unit-results.json`, `m4-first-processing-checks.txt.gz`. The new epoch assertion is present in the actual unit XML and passed; the initial evidence scope note is corrected below.

The later-added physical Anvil eviction fixture and no-neighbor-probe dirty-save fix were not in that production compile. The member/root dirty path now follows the existing appliance pattern: mark only its own already loaded chunk, avoiding vanilla comparator probes through unrelated conductors. A focused conductor-edge world assertion accompanies it. Two physical load orders and an explicit separate-JVM write/read fixture are prepared. The existing template generator supplies its extra namespace and JAR exclusion; no new harness task or version/provenance bypass.

The frozen original native integrated server holds the existing DeedHttpServer default port8080. The separate disposable M4 GameTest process logged a caught bind conflict for that unrelated HTTP listener, then completed all required gameplay checks. These checks do not certify HTTP acquisition; mill deed availability continues to mirror the current admin-issued oven convention. No service configuration was changed.

### M4 physical chunk and dirty-save result

PASS: all19 required world tests, including real Anvil eviction/new root instances, both partial-load orders, preserved exact unfinished snapshot, resumed once, and no force-load through either missing members or an unrelated conductor. Focused unit selection also passes (exact47 count in `m4-persistence-result.json`). BUILD SUCCESSFUL in3m24s. Evidence: `m4-persistence-result.json`, `m4-persistence-checks.txt.gz`. Separate-JVM write/read and native work/late-tracker review remain pending.

### M4 separate-process saved-world result

PASS: the actual write Java process saved three installations at tick99, tick42, and completed; a separate read Java process loaded their complete Anvil/SavedData snapshots, identities, paid input, quality and provenance. Tick99 completed once, tick42 advanced once without payout, and the completed bag was collected once. Each phase passed its one required world test and shut down normally (write2m22s, read2m28s). Evidence: `evidence/m4-jvm-lifecycle-result.json` and both compressed raw logs. This certifies mill process persistence, not native animation or two real clients.

The next native attempt uses an opt-in extension of the repository's existing `ApplianceCorrectiveDriver` approach: ordinary Minecraft commands in an isolated disposable world, tracked client BE assertions, and Minecraft's own framebuffer PNG capture. It sends no Windows desktop input while locked. Images must still be directly reviewed; acquisition or command success alone is not visual acceptance. The source world is a copy of the already closed M4 GameTest world, with only its copied display name, commands flag and game mode changed; the copy manifest is retained under the isolated client run directory.

### Native framebuffer acquisition and partial review

The isolated native run passed acquisition of16 original1920×1080 framebuffer PNGs and exited normally (BUILD SUCCESSFUL4m3s). All16 images were directly reviewed. Four facings, attached live fine/coarse oak lever changes, night/torch lighting, and finite off-section rendering pass this scoped review. The actual native frustum excludes the root section while the installation remains visible in the edge frame. This demonstrates the incremental packet correction in the actual client. Half/three-quarter/full planes visibly rise and40 remains full. Empty versus quarter is inconclusive because the near hopper wall hides the low plane from this camera; an overhead view is required. Work motion, stopping/pausing, late tracking and native control gestures are not yet certified. Original PNGs, class/resource hashes, scene identities, raw compressed log and explicit partial review are under `evidence/m4-native-auto-first/`. M3 is still pending the remaining checks.

## M5 preparation implementation and focused validation in progress

The shared main-phase hand dispatcher now plans flour scooping, flour-main/water-off dough, and one barley plus one water bowl soaking. It reuses the37-slot copied/revalidated transaction, refuses before payment if any output has no destination, consumes identical water units from either vessel, and creates immutable Overworld deadlines only on a paid commit. The existing physical-press reservation/release path covers new preparations, preventing repeated main/off events from paying twice or discarding a new flour bowl in the same press. New soaking bowls retain the registered identity/schema and now share the60-tick preparation-bowl lifecycle; valid flour and soaking discards return their one bowl without fertile-dirt quest events. Malformed portions refuse mutation. No pitcher-to-barley shortcut creates a bowl.

An ordinary read-only `/baking help` command supplies the exact quantities, hand order, modes, rest/heat timers, oven capacity, stages and container returns. Some described oven paths remain dependent M6/M7 work; no complete player loop is claimed yet. New world checks cover both twenty-dough routes for each grain, half/empty pitcher boundaries, refused full/stale/reversed/malformed hands, press replay and the original soaking container, plus serialized player/container/dimension deadline retention. Focused preparation and existing bowl regressions are running. Native-only fixture changes improve the overhead fill camera and add actual LocalPlayer ray/MultiPlayerGameMode crank use with observed work frames; those native additions are not yet run.

### M5 first preparation result

PASS43 units in9 suites and all23 required world tests; BUILD SUCCESSFUL3m31s. This includes240 paid dough preparations (20 ×6 grains ×2 water routes), exact water/container accounting and no21st scoop, physical-press reservation through the shared dispatcher, safe capacity/stale/invalid/reversed refusal, soaking discard, and full player/container serialization with immutable rest boundaries. Evidence: `evidence/m5-preparation-result.json`, `m5-preparation-checks.txt.gz`. Actual6000-tick stopped-process/unloaded storage behavior, native hand gestures and twenty baked loaves remain additional acceptance work. M6/M7 implementation can proceed from these validated preparation/identity seams; M3/M4 native animation/late-tracker gates remain open.

### Native work attempt rejects a static busy pose

The revised isolated native run acquired22 original framebuffer images plus one actual client-use event, then exited normally (BUILD SUCCESSFUL3m21s). Twelve new fill/work frames were directly reviewed and archived in `evidence/m5-native-motion-rejected/`. The overhead camera now distinguishes all five fills;40 stays full. LocalPlayer's actual crank ray and MultiPlayerGameMode use began one paid ten-unit job, which settled one bag and retained30 input. However, busy views at elapsed10,37,64,86 show the same mechanical pose. This is an explicit native failure, not a motion pass. Inspection of the installed GeckoLib4.6.6 AnimationController bytecode shows that its adjustTick call consumes internal reset/transition flags; the custom absolute-phase override skipped that lifecycle. The correction calls the base method for the lifecycle and substitutes saved work phase only in RUNNING state. A fresh disposable-world native rerun and per-draw actual bone-pose evidence are in progress. Server work/payment timing is unchanged.

### Corrected native work motion result

PASS for the scoped native work-motion/stop check:24 focused mill units pass; the fresh native run exits normally (BUILD SUCCESSFUL4m3s). Six new original work PNGs were directly reviewed. At observed10,38,60,88 the crank/wheels/drive visibly change pose and the supplied falling grain appears. The specific root's actual GeoRenderEvent.Block.Post bone2 angles progress1.1158,2.8554,4.2839,6.0453 radians. Completion and a delayed idle frame both return to the stationary25-degree pose; the job retained one full flour bag plus30 unprocessed inputs. Originals, loaded class/resource hashes, scene IDs, per-draw poses, raw log and scoped review are in `evidence/m5-native-motion-corrected/`. Paused/late-tracker native phase, native deed/axe and preparation, real two-client checks and the later oven/full-loop gates remain open. This is not M3/M4 blanket completion.

## M6 one-item oven foundation in progress

New ordinary content occupies the saved geometry's real oven cavity, separately indexed without becoming a hidden multiblock member. One BE owns one complete paid loaf/barley portion, original oven identity, payer, origin and content UUID. Insertion resolves a registered recipe, checks the physical support ray and existing house/oven authority, preflights the whole inventory, posts the normal placement veto, revalidates and commits once. Removal targets the food itself and uses the same capacity-aware source claim. Progress is one eligible loaded heated tick, deduplicated by gameTime; removal normalizes that tick. Cold/terminal content stops scheduling and existing oven ignition/load/refresh wakes it. No existing oven fuel, saved geometry, masonry, planted crop or ready-made bread identity is replaced.

The bread schedule uses eight appearances0–7, golden2400, first burn3600, terminal4200 and only3–5 edible. The new staged identity reuses existing bread nutrition5/.6 and grain weight multiplier3, with use/finish refusal for inedible or invalid states. Original short scored3D loaf meshes, eight palettes, barley bowl appearances and numeric pitcher levels are generated reproducibly. One item-model resolver serves held/drop/cavity views with normal packed lighting. New surfaces still require native review.

Forced removal detaches the paid payload into a saved owed-items queue before delivery; each accepted item is removed once, and canceled delivery remains owed. Unknown/malformed content retains evidence and refuses a guessed payout. Content loaded at a different origin refuses. Full ItemStack serialization retains heat, grain and provenance; no stopped-time heat catch-up occurs.

First focused run:120 units in17 suites pass;3 of4 required oven world tests pass,1 fails at native ServerPlayerGameMode insertion. Source review identifies an interaction-priority collision with HIGHEST generic opaque set-down before HIGH cooking insertion. A narrow Grabby deferral applies only to baking identities aimed at an indexed oven cavity; generic set-down remains available elsewhere. The corrected run also exercises an actual immediate canceled item-join attempt, and stabilizes recovery-envelope roundtrips. First raw log/result: `evidence/m6-first-oven-checks.txt.gz`, `m6-first-result.json`. Initial scoped resources:0errors15warnings; omitted left/head transforms are corrected for the rerun, while four inherited pitcher rotation/overlap warnings remain for native review. No M6 pass or native food appearance is claimed.

### M6 focused foundation result

The first deferral fixed native insertion, and the next world run exposed the same priority issue when a second portion targeted the already occupied food itself. The final narrow deferral includes that content block, so both initial and occupied interactions reach the oven's authority/capacity transaction. PASS all4 required oven world tests, BUILD SUCCESSFUL2m25s. The120 focused units had passed in the preceding run; the last delta affects only the world-tested Grabby food-target dispatch. Controlled eligible-tick boundaries, substage retention, all current material/facing insertion/extraction cases, refused second/stranger/stale claims, unknown/copied-origin save handling and an actual canceled item-join debt pass. Evidence: `evidence/m6-oven-foundation-result.json`, `m6-oven-foundation-pass.txt.gz`; the earlier occupied-target failure is retained separately. Native food assets, actual elapsed timers, historical geometry, physical cooking unload/restart and final multiplayer/integration gates remain pending. The shared foundation now permits M7's complete paid malting-chain checks.

## M7 full paid timed malting loop

PASS all5 required baking world tests, BUILD SUCCESSFUL3m49s. The long test uses actual running Overworld gameTime, without clock mutation or a loop calling production heat ticks. Ten barley sheaves plus ten water bowls paid through shared ServerPlayerGameMode hand dispatch into ten soaking bowls. An actual remote chest unload/new BE instance and player logout occur while they rest; at5999 they are unready, at6000 ready. A paid sample dough,19-portion flour bag and half-full pitcher retain their full components in the same unloaded chest. The player reconnects with the same UUID/house identity.

Ten individually paid ovens of both materials dry one portion each for actual1200 eligible loaded heated ticks. At1199 an extracted portion is still the original unfinished bowl; reinsertion resumes it. At1200 all ten are finished. A full-pack extraction refuses before either malt or bowl is lost; successful extraction yields ten Malted Barley plus exactly ten original empty bowls. A real scheduled coarse mill job is unpaid at99 and pays/collects one grist bag at100, consuming all ten malt items once. Rest68→6068, heat6068→7268, mill7268→7368. The headless GameTest runs faster than wall time; this proves game-tick quantities, not five minutes on a wall clock. Explicit disposable fixture tickets hold the ten ovens only; storage physically unloads and production code adds no tickets.

Evidence: `evidence/m7-full-timer-loop/` includes the raw compressed log, exact decompressed original Anvil storage chunk and chest SNBT for retained dough/flour/pitcher components. The initial test-only AABB constructor compilation error is corrected; it ran no world tests. Native food/stage/water review, separate-process rest/cooking persistence, historical ovens, actual two-client/full bread loops, performance, broad regression and final packaging remain M8 work. No final integration is claimed.

## M8 compatibility and native food qualification in progress

PASS215 economy/hand-in units in28 suites and all24 required grain world checks. A narrow whole-unit policy now protects commodity sale, generic trader collection and quest-hand-in planning/live removal from losing partial flour, staged portions or nonempty/invalid pitcher components. Full valid twenty-portion bags, empty pitchers, old ready-made bread and existing NPC manufacture remain on their previous IDs/paths. Evidence: `evidence/m8-compat-result.json`, `m8-compat-checks.txt.gz`.

The first food-native run acquired31 original1920×1080 framebuffers and actual client insertion/extraction, then exited normally. Direct pixel review rejected invisible loaf meshes in hand/drop/cavity. A generated/handheld model ancestor invoked Minecraft's flat-item generator despite explicit mesh elements. The generator now uses a block-model ancestor. The failed originals/raw log/hashes remain in `evidence/m8-food-native-invisible-rejected/`.

The corrected native run passes the scoped cavity review: all eight loaf appearances in both oven materials, honest fit on the floor, independent adjacent stage3/stage6 colors, and client-packet insertion/extraction. All31 images were directly reviewed; BUILD SUCCESSFUL3m47s. Raw/golden/burned held colors agree and the dropped mesh is visible. Held food clips at the lower screen edge, later dropped samples overlap the earlier synthetic scene entities, and half pitcher water is occluded from the held angle. Those views are being refined; no blanket native pass is claimed. Evidence: `evidence/m8-food-native-cavity-pass/`. The generator raises only the new food's first-person pose; fixture samples are separated and command output suppressed. No Windows desktop input is used by the opt-in Minecraft API/framebuffer driver.

A new twenty-loaf check starts with ten paid wheat sheaves, one100-tick mill bag, twenty actual shared-dispatch scoops/mixes using ten full pitchers, then actual6000 rest ticks and2400 heated ticks in twenty individually paid one-item ovens. Its first run stopped before tests because its separate holder namespace lacked the template; it now explicitly uses the existing baking template namespace. The failure log is retained. Full unit regression plus the corrected world run are in progress. Separate-JVM food/rest/container persistence fixtures are implemented and await write/read execution in a verified closed M7 world copy. No gate is recorded as passed before its execution.

### Broad regression corrections under verification

First full unit run:4665 tests in579 suites, five failures, zero errors,24 pre-existing skips. Gradle stopped at `test`, so the following world task did not execute. Three failures were obsolete wheat yield/registry-count expectations and the source audit's inability to recognize the new enum-indexed pure cracked-bag factory. Those assertions are updated to the explicit owner grain contract and actual fifteen new IDs in the scoped ItemRegistry count.

The other two failures exposed the new sparse `assets/minecraft/lang/en_us.json` shadowing the full vanilla file in classloader-based language consumers. The override is removed. Both ordinary and provenance-marked wheat labels now project through the existing common ItemStack name hook and mod-owned translation keys, preserving anvil names. Banner/keybinding production code and its tests are unchanged. The grain world test now checks ordinary wheat's translation key and anvil-name preservation as well as the saved custom wheat marker.

A subsequent isolated bread namespace attempt returned BUILD SUCCESSFUL despite logging `No test functions were given!`: NeoForge selects this annotation's template namespace for registration. That zero-test attempt is explicitly rejected and archived in `m8-bread-zero-test-rejected.txt.gz`. The bread check now uses the existing baking holder/template and will run with the other baking checks. Separate lifecycle content uses its existing grain-lifecycle template. No zero-test run qualifies.

Historical review also found that the existing physical content-fit helper only handled expanded geometry3–7. Its new legacy2 branch checks the original immutable `ApplianceGeometry` shapes; no saved oven is resized. A registered-world test covers actual historical shapes/placement transactions, both materials and all four facings over versions2–7, paid native food insertion/extraction, retained substage/UUID/member sets and journal roundtrips. These changes await execution in the current combined run.

### M8 continued: full bread, normal dedicated persistence and refined native review

The complete real-timer twenty-loaf chain passes (`m8-twenty-loaf-loop`): ten paid sheaves, one100-tick mill batch, twenty scoops/dough,6000 rest ticks through physical storage unload and logout,2400 eligible heat ticks,20 golden loaves,20 bowls and10 retained empty pitchers. Independent saved Anvil decoding confirms these final counts. The historical oven matrix passes all48 geometry2..7/material/facing insert/extract cases. The complete unit task passes4665 tests in579 suites (24 skipped); see corrected result.

Two normal loopback dedicated JVMs pass saved food and portions (`m8-normal-dedicated-restart-v2`): exact2399/1199 payloads and installation/food/owner/origin UUIDs,19 flour portions,one pitcher unit and immutable rest deadlines survive orderly stop/start. The second boot restores the prior shutdown clock10026 exactly. Cold five-tick fixture warmup then one eligible heat tick yields one golden loaf,one malt andone original bowl, with stale extraction refused. A GameTestServer attempt was rejected because that harness resets gameTime; its logs and the initial too-early warmup attempt remain archived.

Final food-native run completes31 original1920x1080 captures and two actual client use events. Direct review accepts eight cavity stages in both materials, independent adjacent stages, raised held and isolated dropped samples,barley states and real insertion/extraction. Half-pitcher surface is occluded from the held angle and is explicitly unqualified by these views. See `m8-food-native-final/review.json` and unchanged acquisition report.

A local retained-claim lookup replaces the mill placement all-appliance scan; affected regressions are running. M8 remains open for physical cooking load orders,actual concurrent clients/native gestures,representative performance,broader integration and clean final packaging. No final merge is claimed.

### M8 representative processing scene

The registered `britannia_grain_performance` twenty-machine scene passes:10 paid mills,10 paid occupied ovens,100 idle and300 active ticks, and a genuinely tracked embedded observer with22 acknowledged actual chunk batches. No idle mill/content BE updates; active mill210 and food150 updates. Whole-level mean/p95: idle10.318/13.224ms, active7.303/11.620ms, with noisy max411/363ms. This is illustrative achieved server work, not machine-only CPU, client FPS or capacity. Twelve forced chunks are explicit disposable-fixture setup; processing adds none. The separate cooking physical-load-order test still fails its fixture cold warmup after exact reload checks; both failed attempts are archived. It will be rerun with explicit final-warmup fixture retention, after unforced partial-load probes. Native clients and the required broad integration suite are running from frozen outputs.

### M8 broad integration and existing appliance persistence

Required `britannia_mod` integration passes all1390 required registered-world tests (`m8-broad-result.json`). The unchanged existing appliance lifecycle write/read selection passes2 required tests in each separate JVM, checking four real Anvil/journal records, legacy fuel schemas,queues,pending claims,relight37ticks,chunk boundary and exact roof payload. Logs and summaries are archived.

Two actual concurrent windowed native clients connected successfully to the marked loopback server. Their first protocol attempt is rejected: normal world-wrap enforcement moved both actors from the far-away fixture to the map boundary before any native use. No client gesture/race passed in that attempt. Original reports/logs are preserved under `m8-two-client-world-wrap-rejected`. The retry moves only the disposable scene within the actual normal world bounds; it does not disable world wrapping.

### M8 physical paid-food eviction passes

The isolated `britannia_baking_chunks` selection passes its required registered test, executing both actual root-first and cavity-first Anvil reload orders. Each case observes both real unload events, absent chunks and removed old BEs; production probes do not load the missing side. Exact paid UUID/origin/oven/payload and fuel budget survive. Both cases freeze at37 eligible heat ticks and resume to38 once, with native server game-mode extraction and stale payout refusal. Explicit fixture tickets only retain setup/final cold warmup; they are released before the required real eviction. The earlier five-tick assumption was insufficient for newly prepared chunks to enter block-ticking status, so cold setup/warmup is100 ticks. No production clock or cooking rule changed.

A fresh normal dedicated run now starts its DeedHttpServer on8080 successfully, after the old isolated M3 client session was canceled; the user retail client was untouched. Its two native windowed clients are starting the in-bounds scene. Final actual-client qualification and clean packaging/integration remain pending.

### M8 native protocol corrections and scoped progress

Actual two-client oven authorization/race, mill insertion/lever/crank, late tracking and pause/resume pass before the remaining harness corrections. The late viewer arrives around work26; both clients capture work30 twice with identical bone2 rotation2.3371406 and return to idle0.43633232 on completion. Original partial attempts remain archived. Observer-only far/oblique poses now use Spectator; actual authorization/collection poses use supported Adventure positions. Collectors stand separately. A crouched eye-height precondition was replaced with foot-position validation; subsequent missed collection rays identified the remaining harness standing-angle assumption. The driver now recomputes actual client rotation from the current eye to the recorded physical target, following the existing corrective driver. No processing/payment rule changed. Returned re-deed output may occupy the off hand, so fixture re-placement preserves and moves that actual paid deed rather than minting one. The full corrected native sequence must still pass before M8 completion.

### M8 native two-client qualification passes

The fresh normal dedicated v5 run and both actual windowed native clients pass all20 stages, with40 unchanged original framebuffers. Direct review accepts26 keyframes: unauthorized guest refusal, both one-payout races, native lever/crank, late tracking, two identical paused poses on both clients, idle completion, actual confirmation UI cancel/confirm, paid deed re-placement, scoop, pitcher1/0/third refusal, native60-tick emptying and ordinary non-op help. Both clients exit0; the server stops normally and saves all dimensions. See `evidence/m8-native-two-client-pass` for original reports/logs, QA class/source identity and explicit visual scope. Earlier incomplete harness attempts remain preserved. No production processing/payment rule changed during these harness corrections.

Seven long English action bars observed clipping in960x600 windows are shortened to65 characters or fewer. Exact before/after copy is recorded separately; models, gameplay and help text are unchanged. Native binding manifests retain2963 production class hashes and69 relevant visual-resource hashes for comparison with the final packaged artifact. Half-pitcher water-surface visibility remains unqualified from the held angle; actual native1/0 components and exact server consumption pass.

Required feature/native/world gates now pass. The next gate is clean0.1.9 packaging on a committed feature tree, then rechecking/integrating local patch-19 and building from its final HEAD. The outer patch-18 and all unrelated work remain untouched.

### M8 clean feature package passes

At clean feature source `e1140b7a6721309714795e86596aaee40e685319`, normal `clean build verifyDeployableJar artifactIdentity` passes. Fresh unit aggregate:4665 tests,579 suites,zero failures/errors,23 skips; the earlier24-skip results remain historical. Bundled0.1.9 jar:38194587 bytes, SHA256 `94d89430b4258ceace4524502f8b83923245e4abd07d98f4137af5a5ffd0f7b2`, embedded branch `codex/patch19-grain-baking-processing`, `git.dirty=false`. GeckoLib4.6.6/nanohttpd2.2.0 remain bundled. Independent audit matches2963 native-qualified production classes and69 visual resources and confirms no development fixtures/test namespaces in the artifact.

M0-M8 feature gates are complete. This closing commit changes only documentation/evidence. Final integration must recheck current local patch-19, preserve its untracked discovery report, include the complete feature ancestry, and build a new provenance-bound jar from final patch-19 HEAD. The original discovery text is unchanged after newline decoding; its exact original LF bytes are backed up under outer ignored `tmp/grain-baking-integration-backup/owner-discovery-47efe475edb61ce1255e2464f5873066e37e089350027f3d2a86716f985f27fc.md` before the tracked copy is integrated.


## Native-test corrections, 2026-11-04

The owner subsequently replaced click-start/manual-output controls with held milling, an oak view and automatic bags, and requested structural/ignition/Kindling corrections. Work is isolated from base `bd6ec4ac` on `codex/patch19-grain-baking-native-fixes`. [NATIVE_FIXES_STATUS.md](NATIVE_FIXES_STATUS.md) records baseline reproductions, corrected source paths, failed QA attempts, current native/server gates and the remaining clean packaging/integration steps. Original M0-M8 assets and historical evidence above remain unchanged. Current functional gates:4667 units/579 suites (0 failures/errors,24 conditional skips before packaging),1390 full-world checks,81 appliance/grain/correction checks,3 lifecycle tests in each write/read JVM,20 native two-client stages, actual focus-loss and scoped controller-loss native probes, and normal dedicated paid-food/rest/partial-portion restart all pass. Version remains0.1.9; no remote push or Patch18 integration is authorized.


## Owner follow-up: three appliance corrections

The subsequent owner request identifies trapped entrance-host bread, damaged appliance/admin recovery, and growing firewood geometry. The current correction record is [the appliance qualification and handoff](../fireplace-oven/native-three-fixes/QUALIFICATION.md), with [normal interaction and saved-world recovery instructions](../fireplace-oven/native-three-fixes/RECOVERY.md). Work is isolated on `codex/patch19-appliance-content-recovery` from the verified current local Patch19 `29690ad46b57f77fb020f74e0e4eda4562ef74ac`. Original M0–M8 quantities, saved identities, assets, timings and version0.1.9 remain intact; the newer direct request supersedes permanent damaged remnants and the old creator-only appliance admin exception. Focused native and normal dedicated restart checks pass; final broader gates, packaging and authorized local integration are recorded in that maintained follow-up. Earlier results above remain historical. No Patch18 merge or remote push is authorized.


## Current flour-bag / Malted Barley Grits follow-up

[Current qualification and actual execution](flour-bags/QUALIFICATION.md) follow the owner request from verified local Patch19 af9205b3. Feature source49aa502b passes the clean0.1.9 package gates:4,676 units in582 suites,zero failures/errors,23 conditional skips;1498/1498 world cases;both full bread/malt timers;30 directly reviewed native model frames;27 real two-client stages with54 original frames;and normal dedicated player/chest/world/drop/food/water restart. All2,989 production class bytes and7,688 shipped resources match the native runtime. All requested opening, Adventure placement/pickup, stacking, exact portions, migration, source assets and Malted Barley Grits corrections are implemented and qualified. Original M0-M8 quantities, timings, saved IDs and0.1.9 are preserved. The actual final local no-ff merge, feature inclusion and merged-HEAD JAR/SHA256 are recorded in generated `build/reports/flour-bags-delivery.json` in the verified Patch19 checkout. Earlier attempts remain historical; no Patch18 merge, remote push or deployment is authorized.
