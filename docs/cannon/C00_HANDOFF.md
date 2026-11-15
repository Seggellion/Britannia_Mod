# Cannon C00 handoff into C01

The complete five-part C00 discovery report was delivered in chat before C01.
This records the facts that materially constrain implementation, not a new
approval for later milestones. Baseline patch-19 SHA:
`624a49d61769c04a61c037ce319a5abc14205dfc`; clean initial target, 102 ahead/0
behind cached origin/patch-19, no fetch. Actual worktree:
`C:\projects\britannia\mod\Britannia_Mod\tmp\medallion-patch19-port`.
Outer checkout remains patch-18 and is not the implementation target.

The owner subsequently approved three-blueprint sufficiency, controller-block
architecture, bounded traverse, and C01 only. Retain 0.1.9, Minecraft 1.21.1,
NeoForge 21.1.72 and GeckoLib 4.6.6. Preserve branch/version/package gates.

## Existing systems and conflicts for subsequent stages

- Reuse `MillService`, `MillStructures`, `MillGeometry`, `MillConfirmation`,
  `AppliancePlacementTransaction`, `ApplianceAuthorization`, exact placement-event
  permits, and `BakingInventoryPlan` through narrow adapters. The mill's 18-cell
  constants and the appliance chimney journal are not cannon implementations.
- `britannia_mod:cannon_ball` is already a blacksmith catalogue output: 12
  selectable-metal ingots, Blacksmithy 10, one output, batch enabled. Registration
  gives it stack size one, while successful crafting clamps batch output to stack
  capacity after charging for every batch. C02 must fix the cannon-specific loss.
- The smithing screen's five workflows omit the Cannons category. Expose the
  existing recipe through that system; do not create parallel smithing.
- Existing culverin/carronade/grapeshot and metal-keg outputs are placeholders,
  not the approved functional cannon. Preserve IDs. No saltpeter/powder-keg
  implementation was found. Powder ratios, charge/keg consumption, container
  returns, acquisition, and the deed manufacturing route remain decisions.
- Cotton and cotton seeds/crop already exist. Reuse the cotton identity; exact
  shot quantity and a separate wad remain undecided.
- Appliances consume `ApplianceRegistry.TINDER` (`appliance_tinder`), displayed
  as Kindling. The older `ItemRegistry.KINDLING` is a different item. Tree impacts
  must produce the fuel appliances already accept, without changing their rules.
- Current fuel is 2,400 active ticks/unit, ten units/24,000 ticks maximum. Earlier
  6,000-tick playbook text is historical. Do not change fuel for cannon work.
- Existing managed-break authorization and house rights must precede world
  mutation. Axe harvesting does not safely classify natural trees and has
  unrelated yields/farming lifecycle. Mining provenance is not proof that old
  logs are natural. Unknown buildings/tree connections must be preserved.
- Preserve actual crafted ball components in future 1..4 piles, not just their
  count, unless normalization is separately approved. Recommend COUNT plus a
  bounded list of paid ItemStacks. No fifth addition or multiple payout owners.
- Final aim limits, load order/unloading, outdoors/ownership, tree yields/radius,
  entity/PvP/water/recovery policy, stack pickup/overflow and optional polish are
  not decided by approving C01. No TNT/general building destruction is approved.

## Gates

C01 is source art, original texture, native export and render prototype only.
C02 economy; C03 placement/ownership/collision; C04 loading/aiming/ignition; C05
projectiles; C06 trees; C07 piles; C08 integrated release qualification each need
their own reviewed predecessor gate and required product decisions. The user may
approve reordering after C02. No automatic commit, merge, push or deployment.
