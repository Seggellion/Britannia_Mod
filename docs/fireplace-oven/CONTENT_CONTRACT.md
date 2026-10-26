# Oven content contract v2

Geometry contract:2. Both oven materials share a 3-wide,3-deep,4-high body. Root is the front center base cell, local(0,0,0). Local+X is facing.clockwise; local+Z is facing.opposite. All local cells transform with ApplianceGeometry.world(root,facing,local).

The content world cell is local(0,2,1). Its front access cell is local(0,2,0). Neither is a controller, appliance part, reserved-air block, SavedData member or fixed model. The full top of local(0,1,1), at bodyY2, supports normal permitted block placement.

Following the user's 26 October width correction, the upper chamber and mouth have **two blocks of clear width**. The guaranteed clear passage is local X=-0.5..1.5, Y=2..3, Z=0..2, with half-block outer jambs and a wider arch. A normal cake occupies the central content cell with visible space on both sides. Adjacent partial masonry cells retain their actual outer walls; the canonical content/access cells remain ordinary world air. Content models extending beyond the guaranteed clear passage may naturally clip masonry.

Compatibility: journal schema1, body membership, part indices, canonical content/access/support cells, outer footprint and shaft position are unchanged. Existing development installations load with the expanded geometry and retain their exact restoration records. This change only enlarges visual/collision clearance; it does not relocate user content or invent additional content storage. Future changes to membership or transforms require explicit migration.

| Facing | Content offset from root | Front access offset |
| --- | --- | --- |
| North | (0,2,1) | (0,2,0) |
| East | (-1,2,0) | (0,2,0) |
| South | (0,2,-1) | (0,2,0) |
| West | (1,2,0) | (0,2,0) |

Read-only extension boundary: find the installation's root/kind/facing, derive ApplianceGeometry.cavity(root,facing), check the chunk is loaded, then query that normal world's BlockState and optionally BlockEntity. No second representation is stored in the appliance. Content uses its own model, state, renderer, drops and normal ownership/placement rules. Future pizza and bread blocks must supply different block assets/logic as ordinary content, without inheriting AppliancePartBlock or changing the oven into a fixed loaf display.

Fuel/combustion is separate from content. There are no cooking recipes, cooking timer, cooking inventory/menu, content transformations or new food items in this implementation. A future cooking service can explicitly select recipes against the loaded content, with separate authority/item conservation and migration tests. It must not deserialize arbitrary content inventories into the oven controller or automatically overwrite user content.

Owner axe teardown preflights both content/access cells and refuses if either has a non-air block, fluid or unexpected block entity. The user removes normal content first. Contents are not erased, packed into the deed, ejected or converted. Ordinary interaction with a content block remains its own interaction; appliance controls bind only to actual structural member blocks.

Native content acceptance uses cake and flower pot (different ordinary models), with normal placement/removal while lit. Future content appearance is not inferred from those examples. The narrow v1 oven captures are historical and do not qualify the widened v2 chamber.
