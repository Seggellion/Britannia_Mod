# C03 — Deed placement and ownership

User-approved rules, 2026-11-14 (America/Vancouver). Patch 19 remains **0.1.9**.

- Normal players place only inside their current owned house/plot, using the existing deed geography and overlap rules. All reserved body cells and ten supports must qualify. Operators and Creative players have the approved cannon-specific geographic exception. Physical space, available chunks, world limits, and external aggregate placement vetoes still apply.
- House-bound cannons follow the current owner of the same house identity. A sale invalidates the former owner's control and outstanding confirmation. Creative placement privileges do not grant recovery of another owner's cannon. Operators retain administrative override.
- Outside housing, an exceptional placement belongs to its creator. A later foreign house claim does not silently transfer an unbound cannon; authority fails closed until an administrator resolves it.
- Survival/Adventure placement consumes exactly one existing `cannon_deed` only after successful staged installation. The saved claim retains that exact stack's components. Creative placement consumes nothing and creates no refundable deed. Survival administrators still pay.
- Confirmed axe dismantling of an intact, empty cannon returns the paid deed directly through the existing inventory planner. A full inventory refuses before dismantling. No refund is thrown into the world.
- Unexpected member damage or a missing member changes the saved installation into a protected recovery claim. Cleanup removes only members stamped with that installation UUID and root, preserving foreign replacements. Recovery requires the authorized owner's explicit axe confirmation and sufficient inventory space.
- Unloaded chunks defer validation and recovery. They never imply damage and are never loaded by cannon checks. Abandoned tentative installations are unpaid cleanup claims; their blocks cannot manufacture a paid receipt.

## Player interaction

Hold the existing cannon deed, stand behind the intended carriage, and click the top of its rear-left foundation block. The muzzle points in the player's horizontal facing direction, away from the player. Ten flat, solid, non-container foundation blocks support the nominal 2 × 5 base. The reserved body is 2 × 6 × 3, including forward and upper aiming clearance. Every body cell must be air without fluid or a block entity, and the reserved volume must be free of entities.

Right-click a member or foundation with an axe to open the existing confirmation dialog. Other interactions inspect the cannon during C03; loading and aiming belong to C04. Cancel, expired/replaced tokens, changed tools, changed target state, changed authority, and replayed confirmations cannot reclaim it.

If damage leaves no clickable member, `/cannon recover` lists authorized recovery claims within 16 blocks. With an axe and within ordinary interaction reach of the listed root, `/cannon recover <installation UUID>` opens the same confirmation. Listing a claim is not payment. The saved receipt is removed only with a successful inventory delivery.

## Geometry and persistence limits

The accepted C01 source and textures are unchanged. C03's physical shape is a conservative enclosure of the neutral source cuboids, outward quantized to 1/16 block and merged into 196 disjoint boxes before per-cell clipping. Empty reserved upper/forward cells have no solid collision. This preserves space around the carriage instead of making the whole envelope solid. Rotated source cuboids use enclosing AABBs, so this is an approximation, not exact mesh collision.

The 36-cell reservation encloses the continuous C01 art test domain. That domain does not define final gameplay aiming limits. C04 must update physical shapes with the displayed pose and verify its approved limits against the reservation; C05 must handle projectile clearance from the muzzle consistently.

Placement uses `AppliancePlacementTransaction`, existing house authority and aggregate protection events. Deed delivery uses `BakingInventoryPlan`; confirmation uses the shared one-use Grabby destruction sessions, cancellation and confirmation packets. Only a server-revalidated support position is sent for placement. Member identities and the saved receipt are authoritative; clients cannot choose an installation, owner, paid deed, or pose.

Normal save/reload and partial chunk loading are supported. This milestone does not claim a cross-file, power-loss-atomic transaction between player data, chunk data, and SavedData. Unknown schemas and malformed/overlapping records are preserved and quarantined rather than converted into guessed refunds.

## Scope

C03 adds no loading, ammunition consumption, aim controls, ignition, projectile, tree damage, or decorative pile. Existing C02 crafting/resource rules remain in place. No branch changes outside the existing Patch 19 worktree, dependency changes, version changes, commits, pushes, or deployment are part of this milestone.
