# C06 preflight — tree-to-kindling impacts

2026-11-14 (America/Vancouver). **Historical preflight. The user subsequently approved all three recommendations; implementation is underway.** The user accepted C05 and authorized C06 on `patch-19`, preserving **0.1.9**, reusing kindling/protection systems, and flagging unresolved classification/yields first.

## Verified starting point

Actual worktree: `C:\projects\britannia\mod\Britannia_Mod\tmp\medallion-patch19-port`. Branch `patch-19`, HEAD **`b4199057d15403c571756f15add03b8b30f12749`**, initially clean. C05 implementation/artifact commit **`9dd98c2455d425f6dce08bebcaf5b526eaadfab7`** is reachable through that HEAD. Cached upstream difference is 105 ahead / 0 behind; no fetch or branch switch. Other worktrees, including the outer Patch 18 checkout, are outside this task.

Read the repository AGENTS.md, C05_RESULT.md, C00_HANDOFF.md and the recovered PROJECT_PLAYBOOK.md. No nested AGENTS.md was found. Live properties remain Minecraft **1.21.1**, NeoForge **21.1.72**, GeckoLib **4.6.6**, mod **0.1.9**. Existing version/package checks and Chrome-only browser preference remain in force.

All 23 C05 sealed source hashes, accepted C01 art outputs and both C05 packages matched their evidence. The bundled baseline is **38,627,479 bytes**, SHA-256 **`4487076a304e6f8e936f528ff19c6500c57a1caad54afd6abc26279bc0d4eab9`**. `build/cannon-c06/c05-package` preserves bundled/thin packages, verification receipt and delivery receipt. `build/cannon-c06/c05-source.zip` preserves **1,080** relevant source/art/evidence files, SHA-256 **`9dcccb91463fe875ce4461b3d3e60ef5005df1d678039b243b153e4994bfa8db`**. `build/cannon-c06/start.json` records this initial state; its pending-decision field is historical.

C05's 4,722 passed unit cases, 23 existing unrelated skips, 47 server cases, two connected clients, 20 reviewed frames and normal dedicated restart are historical regression evidence. C06 will need its own verification. No new builds, runtime tests or native worlds have been run during this preflight.

## Decisions presented to the user

These are recommendations awaiting answers, not selected gameplay rules.

1. **Tree identity and initial coverage.** Support vanilla trees with positive generation/growth records; require explicit administrator marking for older unrecorded trees; defer custom fruit and modded trees. Unknown old wood remains untouched. The alternative is conservative legacy shape heuristics, with the explicit limitation that shape cannot reliably distinguish every old log building from a tree.
2. **Conversion scope.** One identified tree per impact, at most **64 wood + 256 leaf blocks**, within **8 blocks horizontally / 24 vertically** of its root. Refuse the entire conversion for ambiguous, oversized, protected or unloaded components. The alternative is a smaller area around the impact.
3. **Yield and delivery.** **1 existing appliance kindling per wood block + floor(leaves / 4)**, suppressing vanilla drops. Deliver the complete yield to the shooter only when it all fits; otherwise leave the tree intact. Creative shots leave trees intact and produce no kindling. The alternative presented is one kindling per wood and leaf block, with the same delivery/protection rules unless the user specifies otherwise.

The proposed default yields at most 128 kindling (two normal stacks) at the proposed maximum tree size. This ratio is a new balance proposal. The established air-chop conversion already produces one appliance kindling per eligible held wood item; it does not define leaf yields. No oven/fireplace fuel duration change is proposed.

A refusal at impact does not refund an already committed C05 shot. Normal C05 ammunition accounting remains unchanged. No projectile combat/PvP policy is added by C06. C07/C08 do not begin automatically.

## Reuse and integration findings

| Concern | Existing implementation and C06 consequence |
| --- | --- |
| Correct output | `appliance/ApplianceRegistry.TINDER`, ID `britannia_mod:appliance_tinder`, is the Kindling accepted by `ApplianceInteraction` and current fuel handling. `ItemRegistry.KINDLING` is a separate older item and must not be substituted. |
| Existing wood-to-kindling route | `ApplianceEvents.tinder` gives one TINDER for one eligible held wood item. `tinder_wood.json` includes burnable logs and the existing weighted-wood item; Nether weighted wood is refused. Reuse the output identity, without changing that recipe or fuel. |
| Impact lifecycle | `cannon/CannonballProjectile.resolve` emits `EventHooks.onProjectileImpact` before discarding. C06 must run only after all impact listeners have returned and the impact is not cancelled. Mutating from an early projectile event listener could precede a later veto. |
| Player/house authority | `resource/extraction/ManagedBreakAuthorization.evaluate` reuses `HouseBuildRights` and rejects non-player/fake-player resource work. Recheck actual shooter, target level, alive/mode state and every affected position at commit. Also respect normal world/spawn protection and existing installation claims. |
| Event query boundary | `StructureProtectionHandler.onBlockBreak` has ordinary melee/tool/borrowed-build-right restrictions. A synthetic break while the shooter holds flint and steel can be refused for the wrong reason or activate unrelated resource handlers. Use a narrowly scoped cannon-impact authorization adapter, patterned after the exact `CannonPlacementAuthorization` context; preserve house/world/protection vetoes and avoid axe harvesting side effects. Do not switch hands or impersonate an axe. |
| Inventory | `baking/BakingInventoryPlan` provides all-or-nothing destinations and snapshot revalidation. Its source callback is for journal claims, not uncontrolled world edits; tree mutation and payout need an explicit transaction boundary and failure accounting. No public overflow drop is proposed. |
| Existing axe path | `event/WoodChopEventHandler.handleAxeHarvest` produces weighted wood, saplings/fruit and farming lifecycle effects. It is not a cannon conversion routine. Reuse shared authority rather than invoke it. |
| Managed fruit trees | `OrangeTreeRootBlockEntity`, `OrangeTreeUtils`, `FruitTreeRegistry` and `FruitTreeHarvestService` own roots, growth, soil, cleanup and harvest semantics. Generic log/leaf scanning must not bypass these systems; initial deferral was proposed. |
| Historical provenance gap | `MiningProvenanceHandler` tracks only catalogued mineables placed through its specific player path and intentionally omits Creative siting. Absence is not proof that historical wood is natural. Do not repurpose this ledger or treat unmarked logs as confirmed trees. |

## Classification feasibility and implementation constraints

The installed `BlockGrowFeatureEvent` announces an attempted feature growth and may be cancelled or replaced. It does not certify successful generation or list the final tree. The installed `TreeFeature.place` has actual root/wood/foliage/decoration sets and a final success result. If recorded-tree classification is chosen, proof must come from successful placement of supported tree material, not merely from the pre-growth event, a log tag, or a nearby leaf.

World generation can run outside the server tick thread. A recording adapter must preserve that boundary and avoid off-thread SavedData or player/world mutation. Chunk-scoped persisted records are a candidate, with bounded capture, overlap/change invalidation, loaded-only access and no bulk scan or automatic reclassification of historical terrain. This remains a design candidate until the classification answer is supplied. [NeoForge 1.21.1 attachments](https://docs.neoforged.net/docs/1.21.1/datastorage/attachments/) support persisted chunk data; [versioned event documentation](https://docs.neoforged.net/docs/1.21.1/concepts/events/) supplements the installed API inspection.

Recorded generation is still not a blanket permission to destroy. Unsupported tree variants/decorations, managed roots, block entities, player edits, mixed/overlapping components, foreign installations and unresolved membership must fail closed. Legacy administrator marking, if selected, needs a bounded explicit member plan and stale-state checks; it must not become a general protection bypass. Exact supported variants and recording storage should follow the chosen policy.

Preserve C05 firing, ballistics, renderer, zero-damage policy and the C04 -8..+8 / 0..30 degree limits. Evaluate the complete conversion before mutations, bound per-impact/per-tick work, recheck states/rights/inventory after callbacks, prevent duplicate payout, and suppress original drops/unauthorized secondary destruction. Failed or interrupted work needs deliberate rollback/recovery semantics. Unknown/unloaded chunks must never be forced or guessed. No new item, recipe, model or dependency is needed for the proposed output.

## Verification plan after decisions

Add meaningful cases for supported generated trees; unrecorded legacy trees; administrator marking and stale plans if selected; player log buildings, stripped wood and persistent leaves; custom fruit roots/weighted wood/block entities; overlapping/oversized trees; unloaded boundaries; house/spawn/world/installations and external vetoes; changed states or authority; concurrent/duplicate impacts; exact log/leaf yield; no vanilla double drops; full inventory; Creative/mode-change/offline shooter behavior; restart and failed conversion/payout.

Verify that returned kindling is accepted by the existing ovens/fireplaces and that unrelated harvesting, fuel and charcoal behavior stay intact. Rerun the complete relevant C05 regression gates and add dedicated/native positive and protected-negative C06 examples in fresh marked fixture clones. Preserve all historical C05 evidence and failed C06 attempts. Review original native frames separately from acquisition status. Package only after native processes close, retain 0.1.9, and stop at the C06 review gate without pushing or deploying.

Current changes: this preflight and ignored baseline archives only. No C06 Java, registration, recipe, runtime resource, gameplay, test or package changes; no commit, push or deployment in this preparation turn.
