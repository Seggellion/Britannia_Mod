# C07 preflight — cannonball piles

Actual worktree: `C:\projects\britannia\mod\Britannia_Mod\tmp\medallion-patch19-port`. Verified `patch-19`, clean starting HEAD **`b09210b17eb15a87d95ec4e28b13795c0a58049e`**, cached upstream 107 ahead / 0 behind, no fetch. The outer Patch 18 checkout is outside this task. Root AGENTS.md is the only discovered instruction file; preserve mod **0.1.9**, Minecraft **1.21.1**, NeoForge **21.1.72**, existing GeckoLib **4.6.6**, and Chrome-only browser preference.

Read the original discovery specification, recovered milestone playbook and C06 result. Confirmed CAN-12/13 already require counts 1–4, three-below/one-above geometry and actual-count return. C02's one-item cannonball stack limit and C04's iron/legacy component rules remain in force. Placement access, deliberate pickup and abnormal recovery were presented as three questions; the user approved all recommended answers in [C07_DECISIONS.md](C07_DECISIONS.md).

Before implementation, all **26 C06 source seals**, **638 evidence seals**, **seven C01 art outputs**, and both review packages matched. Baseline artifact source is `4d6c4904228568455de937ff92b7c8a745f8a909`; bundled SHA-256 **`3e4b5b9383d8636c6141dd119e4847aaac00fce2cb54c3b768461ac3cdc4a7e0`**. `build/cannon-c07/c06-package` preserves both JARs, verification and delivery receipts. The **1,744-file** `c06-source.zip` SHA-256 is **`709a6165d42d418784b8082ac2ee2125c51b2c74f8818cb2947f35442d0ed8f2`**. Initial state is recorded in `build/cannon-c07/start.json`.

## Reuse findings

| Concern | Existing path and C07 integration |
| --- | --- |
| Canonical ball | Stable `cannon_ball` BlacksmithEquipmentItem; extract C04's iron-material predicate for shared use. No item/recipe/price/skill/stack-limit changes. |
| Placement | GrabbyPolicy/GrabbyActor, GrabbyMutationGuard and FlourBagService's staged placement plus exact EntityPlaceEvent permit. Reuse collision/loaded-world checks rather than adding a permissive global path. |
| Gestures | GrabbyGesture and the existing physical press/release state prevent main/off-hand and held-key duplicate actions. Cannon/mill/appliance interactions retain priority. |
| Inventory | BakingInventoryPlan preserves individual components and validates every ordinary destination. Four stack-limit-one balls require four destinations; no pickup overflow drops. |
| Recovery | BakingRecovery already persists owed item stacks and retries cancelled owner-targeted drops in loaded chunks. Its three-sack special case cannot currently accept three/four individual balls; extend only for one-item canonical iron balls. Preserve opaque invalid pile data instead of inventing default output. |
| Confirmation | Existing one-per-player GrabbyDestructionSessions and prompt/confirm payloads supply TTL, replay, tool and lifecycle invalidation. Add a pile identity/revision target; keep existing wire ordinals and generic warning payload unchanged. |
| Authority | Existing Grabby geographic/admin policy, HouseBuildRights, ServerLevel.mayInteract and cannon/mill/appliance claims. Recheck at commit and run external placement/break vetoes before mutation/payment. |
| Art | Reuse the accepted original cannonball item mesh and iron atlas; add only four placed model states and matching bounded shapes. Preserve all accepted C01/C02 outputs. |

Verification will cover counts 1–4/fifth refusal, all facings, exact mixed components, full inventory, Creative paid/free transitions, ordinary ammo reuse, support loss, cancelled recovery spawns, duplicate/reentrant packets, stale confirmations, current house ownership, foreign claims, world/build/loaded bounds, external vetoes and callback edits, invalid saved payloads, normal restart and two real connected native clients. Retain all 71 C02–C06 server regressions and the full unit baseline; scope resource checks to active cannon assets. Package cleanly as 0.1.9 after native processes close, preserve failed attempts, and stop at C07 for review.
