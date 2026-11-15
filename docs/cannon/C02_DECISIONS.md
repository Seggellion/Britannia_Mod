# C02 approved economy and source decisions

2026-11-14, existing patch-19 worktree, baseline
`624a49d61769c04a61c037ce319a5abc14205dfc`. Version remains 0.1.9;
Minecraft 1.21.1 / NeoForge 21.1.72 / GeckoLib 4.6.6 unchanged. Starting dirty
files are the accepted, uncommitted C01 work. No other actor's edits were found.
Outer patch-18 is not the implementation target. No fetch, commit, push or deploy.

The user accepted C01 and authorized C02 using existing crafting systems. Then:

- Keep cannonballs at stack limit **1**, 12 iron ingots each, Blacksmithy 10.
  Reject all other metals server-side and in the existing screen. Cap accepted
  batches before spending: 64 ingots must pay 12 and produce one ball on success,
  never pay 60 and clamp five balls down to one. Existing skill failure/quality,
  hammer/anvil, inventory-room, session and repeat-request rules remain in force.
- Saltpeter forms on cave walls close to cave blocks. Use the existing tracked
  wild-resource scheduler. Concrete interpretation: attach to a horizontal cave
  or natural stone wall, with `cave` / `cave_floor` within four blocks. Only loaded
  sections are sampled; no wall replacement or chunk forcing. Two nodes/chunk,
  3–6 minute attempts and 20–40 minute replenishment follow the established ash
  tuning. Existing harvest protection/Adventure/Creative policy is reused.
- Charcoal is leftover from ovens/fireplaces. User explicitly accepted **one
  vanilla charcoal per fully burned kindling unit**, collected by existing
  shift-use empty-hand controls. Loading, extinguishing and relighting yield none.
  Maximum 64 saved leftovers; at capacity pause before the final fuel tick, then
  allow collection/relight. Preserve 2,400 ticks/unit and 24,000-tick capacity.
  Save, manual teardown, rollback and recovery journal include the earned residue.
  This adds the leftover route for vanilla charcoal; existing charcoal recipes
  are retained. The request did not authorize removing other acquisition paths.
- Reuse the registered `sulphurous_ash` item and `SulphurousAshBlock` near lava.
  Existing lava proximity, spawn tracking, cap, replenishment and harvest policies
  remain. Extend candidate selection to loaded lava-bearing sections as well as
  the surface, so underground lava is eligible too.
- User explicitly accepted **one saltpeter + one charcoal + one sulphurous ash +
  reusable keg → one four-charge powder keg**, returning the empty keg on its last
  charge. These are game recipe units. Use the existing `metal_keg` catalogue
  item/recipe (25 selectable-metal ingots, Blacksmithy 85). Expose it beside cannon
  ammunition in the existing smithing UI. A vanilla crafting-grid custom assembly
  preserves that exact container's components; there is no new crafting station.
  C02 supplies persisted contents and a pure charge/remainder plan. C04 owns actual
  player loading and the server transaction that commits a charge.
- User delegated deed balance to best judgment. Chosen recipe: **64 iron +
  32 oak boards, Blacksmithy 65 + Carpentry 65 → one cannon deed**, nonbatch,
  nonrecyclable. Reuse existing catalogue ingredients/skills/transaction/UI. The
  culverin already establishes the two 65 skill gates, but its 900-ingot placeholder
  cannot fit the current offhand workflow; it is unchanged. C03 owns deed placement.
- Reuse `ItemRegistry.COTTON`, existing seeds/crop and acquisition. No wad item,
  cotton conversion recipe or farming rebalance. Per-shot cotton quantity and
  interrupted-load/unload policy remain C04 decisions; not silently selected here.

C01 source geometry/texture/native exports remain byte-identical. Its local jars
and verification receipt were preserved under `build/cannon-c02/c01-package/`.
C02 replaces only the inspected cannon-ball/metal-keg placeholder item models,
adds editable item sources and uses the original iron atlas. Other legacy aliases
remain unchanged. No projectile, firing, tree damage or pile behavior is added.

Before later stages: settle cotton quantity, load/unload behavior, ownership and
deed recovery, exact aim limits, projectile/PvP/water policies and tree/pile rules.
Loading rules must also address pre-existing non-iron cannonballs without silently
deleting or normalizing their saved material components.
No general structure destruction is authorized.
