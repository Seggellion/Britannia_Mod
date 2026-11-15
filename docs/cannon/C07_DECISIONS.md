# C07 approved decisions

The user approved all three recommended C07 rule sets before implementation. Work is confined to the actual `patch-19` worktree, version **0.1.9**.

- Match Grabby Hands access: open ground and owned houses, respecting world/claim protection and its existing administrator rules. Anyone authorized at the location can add or retrieve; the current house owner controls piles inside.
- Main-hand right-click with the existing iron cannonball places/adds one, up to **four**. Reject a fifth without consuming it. Preserve each ball's exact components; the item stack limit stays **one**. Three balls form a triangular base, with the fourth centered above.
- Shift-right-click with both hands empty retrieves the entire actual paid count only if it all fits. A full paid pile gives four individual ordinary cannonballs. Refusal preserves the pile. No automatic cannon loading.
- Authorized break/confirmed axe removal, support loss and unexpected removal retain exact paid balls in the existing persistent recovery queue. Delivery uses owner-targeted world drops; cancelled admission retries. Recipient is the current house owner at removal, otherwise the original placer. Successfully spawned drops use normal despawn rules.
- Block pistons and explosions. Creative additions consume nothing and earn no refundable credit, including mixed paid/free piles. Exact stored paid contents, never the visible count alone, authorize payout.

Implementation uses one supported air cell above a full upper support face. A dedicated COUNT/FACING block provides four ordinary baked model states; existing cannonball geometry/texture is reused. Its block entity carries opaque individual stacks and paid provenance. Existing Grabby mutation/gesture/permission/confirmation systems, flour-placement clearance and BakingInventoryPlan/Recovery are reused through narrow pile adapters. Other systems retain their policies.
