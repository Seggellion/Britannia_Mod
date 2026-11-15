# C08 qualification baseline

Work is confined to the registered `patch-19` worktree at
`C:/projects/britannia/mod/Britannia_Mod/tmp/medallion-patch19-port`.
Initial clean HEAD: `ee0709a09b817ec5b5750e00d605a7e1652ae453`.
The accepted `ee0709a0` is an ancestor. The outer Patch 18 checkout is excluded.
The complete project playbook and C01–C07/C01-R1 reports were read before mutation.
Declared and effective build version, verified from `version = mod_version`,
`gradle.properties`, the existing clean build receipt and embedded TOML: **0.1.9**.

Before overwriting build outputs, `build/cannon-c08/preflight.json` recorded
3,090 historical documentation/asset file digests and both accepted package hashes.
The original packages were copied to `build/cannon-c08/r1-package/`.
Historical reports and evidence remain historical, with their original hashes.

## User clarification

C08 originally requested Survival mode. Production `SurvivalZoneHandler.applyTo`
deliberately converts every ordinary player to Adventure each server tick. The user
explicitly approved **“Qualify normal Adventure gameplay”** after this conflict was
reported. Qualification therefore requires ordinary, unprivileged Adventure players
with existing housing build leases, without changing global game-mode policy.

## Fixed boundaries

- C02 economy: 12 iron/ball, Blacksmithy 10, stack 1; keg costs 25 selectable-metal
  ingots/Blacksmithy 85; powder costs one each saltpeter, charcoal, sulphurous ash
  plus the exact reusable keg for four charges. Deed costs 64 iron + 32 oak boards,
  Blacksmithy 65 + Carpentry 65. One cotton and ball per shot.
- C03–C04: owned houses/plots; existing admin/Creative placement exception;
  current house owner controls/reclaims; paid deed only on confirmed empty
  dismantling, protected damage recovery. Reserve whole keg until firing;
  exact paid inputs unload together only if all fit. Creative creates no credit.
- Aim ±8°/0–30°, one degree per authorized step, obstruction and tick guards.
- C05: existing nonexplosive swept ballistic flight; zero entity damage/knockback.
- C06: recorded bounded vanilla trees only. Modded/fruit trees remain excluded.
  One kindling/wood plus floor(leaves/4), no original drops, full inventory admission.
- C07: unchanged piles 1–4; fifth denied; partial-count piles are retrieved whole.
  Exact paid components, queued owner drops, no automatic cannon loading.
- No new global policies, dependencies, version, push, deployment or next milestone.

## Required evidence ledger

| Gate | Required new C08 evidence |
| --- | --- |
| Automated baseline | Full JUnit run versus 4,775 passed/23 existing skips, 605 classes; all 102 required cannon server cases |
| Related systems | Applicable smithing, farming/cotton, kindling/appliance, placement/claim, recovery and persistence namespaces |
| Gameplay | Acquisition/crafting costs; all placement/loading/aim/fire/refusal/recovery states and exact conservation |
| Fresh geometry | Actual game front/side/top/isometric at 0/15/30°, cardinal orientations, independent blueprint measurement and muzzle alignment |
| Physics/tree safety | High speed, entity policy, borders/unloaded chunks, recorded supported species, exclusions/protection/yields/bounds |
| Piles | 1–4/fifth, whole partial/full pickup, full inventory, Creative/mixed, concurrency, claims, recovery/replay |
| Native multiplayer | Two independent connected clients, synchronization/concurrency/permissions and normal fresh-JVM loaded/recovery persistence |
| Performance | Bounded simultaneous cannons/projectiles; tick/scans/entities/memory/network/tree/chunk observations; existing limits only |
| Retail | Clean packaged-JAR client/server and connection, essential gameplay, no QA classpath/flags/fixtures; exact bytes/SHA/version/dependencies |
| Closeout | Historical byte preservation, sealed evidence manifest, local commits, honest gate classification and separately authorized release GO/NO-GO |

The final report must distinguish freshly observed results, carried historical
evidence, incomplete gates and failures. No geometric-only visual acceptance or
development-classpath-only retail acceptance is permitted.
