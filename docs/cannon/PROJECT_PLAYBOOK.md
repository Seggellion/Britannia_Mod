Historical C00 draft, recovered verbatim from the discovery chat on 2026-11-14. The original was delivered in chat rather than as a repository file, as recorded in C00_HANDOFF.md. Stage-specific approved decisions and the current C05 authorization supersede its proposals; its unrun command examples are historical.

**CANNON_PROJECT_PLAYBOOK_DRAFT**

Proposed documentation follows the existing project-folder convention: `docs/cannon/`. Editable assets would live under `content/cannon/`; Java would use a scoped `cannon` package. These are proposed paths only—nothing was created.

| Stage | Scope and dependencies | Acceptance / GO gate | Complexity |
|---|---|---|---|
| **C00** | This evidence report, architecture and decisions | Review findings; resolve missing reference and architecture prerequisites | Medium |
| **C01** | Editable model, original textures, export manifest, transform specification and client-only renderer prototype | Opens in Blockbench; supported barrel, aligned axle/trunnions, preserved proportions; measured moving bounds; four-facing native views; dedicated-side isolation | High |
| **C02** | Existing cannonball registry/catalogue/UI, powder materials/keg, cotton mapping and approved deed route | Exact batch output/payment, iron restriction, recipes and container returns; old IDs remain valid; no unrelated smithing changes | High |
| **C03** | `cannon` placement/service/journal/member geometry; narrow protection and confirmation adapters | Four facings; blocked/uneven/border/unloaded/entity/foreign-claim failures preserve deed/world; rollback, restart and single recovery | High |
| **C04** | Paid load state, menu/aim controls, synchronization and ignition | Partial loads survive reload; two-user/duplicate/dual-hand interactions conserve inputs; pose/vector agree; invalid firing preserves contents and tool | High |
| **C05** | Entity registration, projectile renderer, physics and approved damage | Swept nearest impacts; no tunneling or wall-spawn exploit; owner attribution, chunk/world limits and water/lifetime behavior verified | High |
| **C06** | Tree classifier, impact planner, permission adapters and bounded conversion | Natural-tree positives; houses/player wood/protected trees remain intact; exact kindling yields, no original double drops; bounded work and unload cancellation | Very high |
| **C07** | Ball item placement, COUNT models/shapes, saved stack payload and payout lifecycle | 1→2→3→4; fifth refused; every partial/full pickup/break/support-loss path returns at most actual saved contents; metadata/reload preserved | Medium–high |
| **C08** | Integration, native client, dedicated multiplayer/restart, resources and package evidence | Complete requirement ledger, blueprint comparison, relevant regressions, performance measurements and verified 0.1.9 artifact identity | High |

C07 may move immediately after C02 if the preceding gates and its decisions are approved. Each stage ends with evidence and explicit approval before the next stage begins.

Planned existing regression commands—not executed:

```powershell
.\gradlew.bat test --tests 'com.seggellion.britannia_mod.skill.crafting.CraftableRegistryTest' --tests 'com.seggellion.britannia_mod.appliance.*' --tests 'com.seggellion.britannia_mod.mill.*' --tests 'com.seggellion.britannia_mod.baking.BakingInventoryPlanTest' --no-configuration-cache --console=plain

.\gradlew.bat runGameTestServer -PgameTestNamespaces=britannia_appliances,britannia_grain,britannia_flour_bags -PgameTestRunDirectory=run/cannon-regressions --no-configuration-cache --console=plain

.\gradlew.bat runGameTestServer -PgameTestNamespaces=britannia_mod -PgameTestRunDirectory=run/cannon-integration --no-configuration-cache --console=plain

python tools/validate_resources.py --scope cannon

.\gradlew.bat build verifyDeployableJar artifactIdentity --no-configuration-cache --console=plain
```

Future cannon-specific filters/namespaces must be recorded after real tests exist; a zero-test run cannot pass a gate. Existing useful fixtures include `MillPlacementGameTests`, `MillChunkGameTests`, `ApplianceGameTests`, `ManagedBreakAuthorizationGameTests`, `BlacksmithyMetalGateGameTests`, and `FlourBagWorldGameTests`.

Native acceptance must examine actual geometry and controls, including elevated muzzle alignment, wheel/carriage support, cross-chunk rendering, pile arrangement and two simultaneous operators. Browser testing, if needed, remains Chrome-only.

Rollback is stage-scoped: preserve existing IDs and source assets, isolate new behavior, and retain recoverable paid contents. Once saved cannon installations exist, rollback requires a deliberate unload/recovery or migration procedure; simply removing their registrations is unsafe.
