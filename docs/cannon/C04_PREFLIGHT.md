# C04 — Loading and aiming preflight

2026-11-14 (America/Vancouver). The user accepted C03 and authorized C04 on `patch-19`, retaining **0.1.9**, with unresolved loading, unloading and aim-limit choices flagged before implementation.

The user subsequently approved all three recommendations below. [C04_DECISIONS.md](C04_DECISIONS.md) records the accepted rules; the pending-choice text here preserves the initial preflight.

## Verified starting point

Actual target: `C:\projects\britannia\mod\Britannia_Mod\tmp\medallion-patch19-port`, branch `patch-19`, HEAD `624a49d61769c04a61c037ce319a5abc14205dfc`. Minecraft 1.21.1, NeoForge 21.1.72, GeckoLib 4.6.6. All 122 files in the accepted C03 implementation/resource seal still matched before C04 preparation; its bundled JAR matched SHA-256 `914f479638ecd6d6922daf4efc9caf784c00d840dc07d0c0a7ff125d50984517`.

The prior bundled/thin packages and verification receipt are preserved under `build/cannon-c04/c03-package`. The 122 sealed files, repository instructions and C03 decision/result/pixel-review documents are additionally archived in `build/cannon-c04/c03-source.zip`; its SHA-256 is `5ab4b12945ec4001c873adce7c1490f28fa777e26c28c1910de755c4be01e2df`. `build/cannon-c04/start.json` records that baseline. Accepted C01–C03 changes remain uncommitted; the outer Patch 18 checkout is not the implementation target. No fetch, commit, push, version change or deployment occurred.

## Product choices awaiting answers

These recommendations have been sent to the user and are **not approved by this document**:

1. Ordered powder → one existing cotton → one iron cannonball. Preserve exact paid item components; reject legacy non-iron cannonballs without deletion or normalization. Temporarily move the exact powder keg into the cannon, reserving one charge until a shot commits; return the remaining keg or original empty container at that point. This avoids creating loose powder or duplicating a keg when unloading.
2. Confirmed owner empty-hand shift-use returns all reserved unspent inputs only if they all fit. Require empty state before axe dismantling. Persist loading through chunk unload and JVM restart; the current house owner inherits it. Damaged claims retain exact paid inputs as well as the paid deed. Creative inputs produce no refundable credit.
3. Traverse ±8° around the placed facing, elevation 0–30°, one-degree steps, retaining C03's existing reservation. Update render pose and collision together; refuse obstructed movement. The existing art domain is evidence for this recommendation, not prior approval of gameplay angles.

## Reuse and implementation constraints

| Concern | Existing implementation to reuse |
| --- | --- |
| Atomic inventory planning and exact delivery | `baking/BakingInventoryPlan`, including offhand destinations and no public-drop fallback |
| Physical owner interaction and loaded-only authorization | `cannon/CannonEvents`, `CannonService.canOperate`, `CannonAuthorization` and the guarded placement ray |
| Input identity | `registry/ItemRegistry.COTTON`, stable `cannon_ball` ID, `item/BlacksmithItemData` and C02 powder-keg components |
| Charge/container preservation | Pure `cannon/PowderKegItem.afterOneCharge`; validate the saved container, not just the displayed charge count |
| Server-owned machine menu | `mill/MillMenu`: view/control data, no client-managed paid slots, fresh owner/reach/dimension checks and vanilla inventory-button packets |
| Menu registration and opening | `registry/MenuRegistry`, `ClientModSetup`, and `MillService.openView`'s root/installation/anchor data |
| Visible state synchronization | `mill/MillBlockEntity`'s reduced update tag and `ClientboundBlockEntityDataPacket`, with complete paid contents remaining server-owned |
| Confirmations | Shared Grabby one-use sessions, cancellation and affirmative packets; keep unload intent distinct from dismantling |
| Durable authority and damage claims | Extend `cannon/CannonStructures`, migrating existing schema-1 C03 rows as empty/neutral and preserving unknown data rather than guessing credits |
| Geometry | Accepted C01 `aim_yaw` / `barrel_pitch_pivot` / socket hierarchy and `CannonModelSpace`; preserve original art bytes |

The yaw subtree includes the upper cradle; the pitch subtree includes the barrel and recoil/socket chain. C03's merged neutral collision cuboids have lost those motion roles, so rotating the existing entire proxy would incorrectly rotate the fixed carriage. C04 collision must derive static, yawing and pitching geometry from the accepted source hierarchy and clip each pose to the member cells. Cache and world work must remain bounded. Aiming must validate swept movement, entity clearance and loaded members without forcing chunks.

The C01 continuous clearance bound encloses its tested domain in C03's 36 body cells, with ten nominal foundation supports. It does not establish final gameplay limits, continuous mechanical separation, projectile self-clearance, or permission to alter terrain. C03 member identity, exact paid deed recovery, Creative placement exception and current-owner inheritance remain in force.

No projectile or tree-impact policy is resolved by this preparation. A firing intent must not destroy reserved ammunition before a later projectile transaction can commit successfully. C04's executable firing boundary must be explicit in its result; do not substitute consumption or a fake shot for C05 ballistics.

## Verification to prepare after product decisions

Meaningful checks include ordered/invalid/repeated loading; exact paid stack preservation and partial-keg containers; unload overflow, stale confirmation and owner transfer; loaded damage recovery; schema-1 migration; all-four-facing moving collision and socket agreement; obstructed/swept aim rejection; stale/forged menu intents; actual chunk eviction/member-first reload; and a native client playthrough across a real JVM restart. Preserve the accepted C03 receipt and packages, all failed attempts, final unmodified framebuffers and source/package identities. Native fixtures use the registered UltimaCraft two-handed axe, since the existing equipment policy removes vanilla iron axes on tick. Chrome remains the sole browser allowed if browser testing becomes relevant.

No C04 gameplay behavior was implemented while these choices were pending.
