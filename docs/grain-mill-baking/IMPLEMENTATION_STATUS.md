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
