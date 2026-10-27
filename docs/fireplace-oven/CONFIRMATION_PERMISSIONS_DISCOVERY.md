# Fireplace/oven confirmation and permissions discovery

> Historical discovery at `701d3c00409dcc559cccab7f2fdcc5ee95d17cd1`. This report was untracked then and was subsequently archived with implementation commit `a070fae8a61aa15301777580b926f83648c46e02`. Statements about discovery-only edits/uncommitted state describe that earlier task; [the corrective handoff](CONFIRMATION_PERMISSIONS_HANDOFF.md) records the implementation and qualification.

2026-10-27. Discovery only; no feature implementation.

## 1. Findings and inspected checkout

**The missing warning has a source-proven cause:** `ApplianceInteraction.use:29` calls `ApplianceService.redeed` immediately for a main-hand axe. It does not request confirmation. The existing **Grabby axe destruction warning** is registered and has a real server → client screen → server confirmation path. Reuse that presentation and pending-session machinery with a small action-specific extension; do not enroll appliances in the furniture destruction transaction.

**Placement authority conflicts with the requested policy.** Appliances use creative mode as their privilege shortcut. The project has an explicit server permission-level-2 convention, but common interaction helpers combine that permission with creative mode. An operator in Adventure is not an appliance admin today; a non-admin creative player receives privileges. Lower per-cell, roof-break and house placement-event guards also need attention. Changing only the initial creative check will not implement admin placement anywhere.

**The fuel correction landed.** Current source is 2,400 active ticks per tinder, ten full equivalents, 24,000 total active ticks and fuel schema 3. Its implementation commit is an ancestor of the inspected HEAD. The existing 0.1.9 artifact matches its committed package record. No new fuel implementation is indicated.

| Item | Verified value |
| --- | --- |
| Checkout used for all repository work | `C:/projects/britannia/mod/Britannia_Mod/tmp/medallion-patch19-port` |
| Branch | `patch-19` |
| Baseline HEAD | `701d3c00409dcc559cccab7f2fdcc5ee95d17cd1` |
| Initial status | Clean; requested report did not exist |
| Primary checkout, deliberately not edited | `C:/projects/britannia/mod/Britannia_Mod`, `patch-18`, HEAD `92d2da37b059f6170cc6329333ffaaa4c7977f58` |
| Version requirement | `AGENTS.md`; `gradle.properties:38`, `mod_version=0.1.9`; guard in `build.gradle:419–430` |

All source references below are at the baseline HEAD. Path prefixes **`J/`**, **`R/`**, **`T/`** mean **`src/main/java/com/seggellion/britannia_mod/`**, **`src/main/resources/`**, **`src/test/java/com/seggellion/britannia_mod/`**, respectively.

**Evidence categories:** source-confirmed = inspected executable code; historical = existing qualification record, not a new observation; proposed = later implementation. No new Minecraft runtime, native UI, permission experiment or automated test was run in this discovery. No world or process was changed.

Context reviewed included `AGENTS.md`, the project playbook/discovery/kickoff, `docs/fireplace-oven/{PROGRESS,DECISIONS,ACCEPTANCE,POLISH_HANDOFF,FUEL_CORRECTION_HANDOFF}.md`, and corrective/polish/fuel request records. Earlier creative fixtures and version/fuel statements are historical; this request and `docs/PATCH19_VERSION.md` govern the next change.

## 2. Evidence map

| Question | Source / symbol / lines |
| --- | --- |
| Registration and precedence | `J/BritanniaMod.java:146,184,282–290`; `J/appliance/ApplianceEvents.java:23–29,42–52,54–85`; `J/grabbyhands/GrabbyInteractionHandler.java:47–59,95–108` |
| Immediate removal | `J/appliance/ApplianceInteraction.java:20–39`, especially **29** |
| Four variants and forwarding | `J/appliance/ApplianceVariant.java:6–9`; `ApplianceRegistry.java:18–26`; `ApplianceRootBlock.java:11`; `AppliancePartBlock.java:52–60`; `ApplianceFragmentBlock.java:41–43`; `ApplianceChimneyBlock.java:62–67` (last five under `J/appliance/`) |
| Placement intent and actual veto | `J/appliance/ApplianceDeedItem.java:11–18`; `J/network/NetworkHandler.java:204–212`; `J/appliance/ApplianceService.java:47–68,131–181`; `J/appliance/AppliancePlacementTransaction.java:68–104` |
| Authority / exterior extension | `J/appliance/ApplianceService.java:210–245`; `J/appliance/ApplianceExpandedPlan.java:16–34,37–84,87–94` |
| Teardown and payout | `J/appliance/ApplianceService.java:330–380,383–427` |
| Identity / nullable house | `J/appliance/ApplianceStructures.java:26–46,63–86,100,137–145,201–206` |
| Existing warning service | `J/grabbyhands/destruction/GrabbyDestructionService.java:47–104`; `GrabbyDestructionSession.java:21–60`; `GrabbyDestructionSessions.java:24–75`; `GrabbyDestructionLifecycle.java:22–49` (last three in same directory) |
| Screen and wire | `J/client/screen/GrabbyDestructionScreen.java:29–115`; `J/network/ClientNetworkDispatch.java:18–22`; `J/network/ClientNetworkHandler.java:148–154`; `J/network/NetworkHandler.java:244–268`; `J/network/payload/grabby/S2COpenGrabbyDestructionPromptPayload.java:17–44`; `J/network/payload/grabby/C2SConfirmGrabbyDestructionPayload.java:21–41` |
| Furniture mutation / eligibility | `J/grabbyhands/GrabbyDestructionTransaction.java:44–135`; `GrabbyEligibility.java:26–33`; `GrabbyRootResolver.java:20–38`; `GrabbyActor.java:140–156` (same directory) |
| Server admin convention | `J/grabbyhands/GrabbyPolicy.java:39,128–144`; `J/structure/interaction/DecoratorAuthorization.java:9–18`; `J/commands/BannerDyeAdminCommands.java:51,72`; `J/commands/GrabbyDiagnosticsCommand.java:46`; `J/commands/FarmingDebugCommand.java:53` |
| House owner / region / guards | `J/util/HouseUtil.java:76–102`; `J/structure/StructureRegionManager.java:28–38,43–63,93–100`; `HouseBuildRights.java:100–112,147–170`; `StructureProtectionHandler.java:148–166`; `SurvivalZoneHandler.java:87–135,205` (last three under `J/structure/`) |
| Sync / unavailable data | `J/structure/StructureRegionRehydrator.java:70–95,127–150`; `J/network/WorldBootstrapAPI.java:159–174,646–653`; `J/server/auth/ServerAuthRegistry.java:15–38,53–65` |
| Spawn integration | `J/appliance/ApplianceService.java:217`; `J/grabbyhands/diagnostics/GrabbySpawnProtection.java:18–22,94–109`; `T/grabbyhands/GrabbySpawnProtectionTest.java:38–145` |
| Other candidate flows | `J/client/gui/HouseManagementScreen.java:105–116`; `J/structure/HouseActionHandler.java:49–69`; `J/block/DecorativeMultiblockBlock.java:218–230,326`; `J/client/screen/DyePreviewScreen.java:53–65,146–157` |
| Fuel | `J/appliance/ApplianceFuel.java:5–14,59–80,99–105,182–195`; `docs/fireplace-oven/FUEL_CORRECTION_HANDOFF.md:9–15,21–39`; `docs/PATCH19_VERSION.md`; `docs/PATCH19_VERSION_PACKAGE.json` |

## 3. Existing warnings compared

### Best match: Grabby axe destruction

Initialization explicitly registers `GrabbyInteractionHandler`, `GrabbyDestructionLifecycle`, and the network handler. This is used gameplay code, not an unattached screen.

1. `GrabbyInteractionHandler.onRightClickBlock` handles `PlayerInteractEvent.RightClickBlock` at **HIGHEST**, main hand, logical server, `ServerPlayer`. It defers to decorator tools and recognizes axe use independently of sneak pickup. `handleAxe` only handles `GrabbyEligibility.axeDestroyableType`. Prompt/handled refusal cancels with SUCCESS/FAIL; an unhandled refusal, such as a locked container, falls through to its own system. No `receiveCanceled=true` is specified.
2. `GrabbyDestructionTransaction.refusalFor` checks actual axe, enrolled block, **Grabby-managed provenance**, reach, current geographic/admin policy, transport/viewer restrictions and secured-container refusal. Request stores the clicked position/state; it does not explicitly canonicalize an appliance identity. Execution later uses `GrabbyRootResolver`, which understands decorative multiblocks, not appliance journals.
3. Server issues a random session UUID. `ClientNetworkDispatch` targets that player with `S2COpenGrabbyDestructionPromptPayload`: session UUID, object name (UTF length bound 128) and occupied slot count. No authority/owner fields are accepted from the client.
4. `NetworkHandler` registers the clientbound payload with a physical-client handler and dedicated-side no-op. `ClientNetworkHandler` enqueues opening `GrabbyDestructionScreen` on the client thread. The serverbound confirmation handler enqueues server work and requires `ServerPlayer`.
5. The screen uses the existing paper/dialogue layout without an NPC portrait. `R/assets/britannia_mod/lang/en_us.json:1589–1593` supplies **“Destroy Object”**, **“Destroy the %s? This cannot be undone.”**, the occupied-slots spill warning, **“Yes, destroy it”**, **“No, leave it”**. A local `answered` flag prevents two button responses. Yes sends only the session UUID. No sends nothing and closes; Escape/close likewise sends no affirmative packet. `isPauseScreen()` is false.
6. Server consumes the session before state/tool validation, compares block state and main-hand item/components, then runs the normal transaction with fresh reach, provenance, permission and object checks. It resolves the root, claims `(level identity, root)`, checks again inside the claim, removes the object and damages the axe only after removal. Container contents can spill. It does **not** return an appliance deed or restore a roof journal.

Pending actions are one per player, replaced by a later request, TTL **30,000 wall-clock milliseconds**. Sessions copy the expected tool and immutable position; item/components equality does not bind stack count or a unique physical axe identity. Consume checks player and session UUID and is single-use even if execution refuses. Server-thread dispatch serializes the live path; the map's get/remove sequence is not a general cross-thread atomic consume guarantee.

Logout, dimension change and death invalidate the player's session; server stopping clears all. **No dimension field or installation UUID/generation exists in the record.** Same-state replacement can pass its block-state check. Expiry is lazy validation, not a sweeper: expired unanswered records may remain in the map until replaced/consumed/invalidated. Cancel does not immediately revoke the pending server token; a later explicit confirm packet can still answer it until expiry. Preserve the established no-op cancel UX; add a small cancel/revoke message only if immediate revocation is required. Do not claim it already exists.

Presentation is reusable, but title/body/buttons, display payload and confirm dispatcher currently describe **Grabby destruction**. The service hard-codes Grabby eligibility, provenance and mutation semantics. Appliances need a small typed action/target adapter and translated re-deed copy in this existing flow. Adding them to `grabby_axe_destroyable.json` would still require Grabby provenance and risk the wrong transaction/economics. Appliances are absent from that axe tag; `grabby_deed_placed.json` lists beds/chandeliers, not appliances.

### Other plausible precedents

| Flow | Actual action | Suitability |
| --- | --- | --- |
| House re-deed | Management button directly sends `HouseManagementActionPayload.REDEED`; Cancel closes. `NetworkHandler.java:333` dispatches to `HouseActionHandler.handleRedeed`, which finds an owned house and refuses appliance-bearing/quarantined journals before removal. | Destructive management choice, not the axe warning. Preserve its appliance guard. |
| Decorative multiblock native break | `onDestroyedByPlayer` resolves anchor and dismantles; environment/on-remove paths also dismantle without this modal. Tagged player-managed furniture can separately enter Grabby through right-click axe. | Root/removal comparison; native breaking is not a confirmation service. |
| Dye preview | Real preview/confirm/cancel packets and explicit Escape/close cancellation, for a different inventory operation. | Supports intent-only packet convention. Reuse the actual axe warning rather than importing a second workflow. |
| Quest/dialogue choices | Shared dialogue presentation, with different quest actions. | Style reuse is already present in Grabby; no new global framework needed. |

## 4. Current appliance re-deeding

`BritanniaMod.java:146` registers `ApplianceEvents`. Its **HIGH** `RightClickBlock.controls` covers root/part, legacy chimney and modern fragments on both logical sides. Axe, tinder, flint and sneak-empty controls are canceled before returning the shared interaction result, preventing item fallback on refusal. Subscribers omit `receiveCanceled=true` and respect earlier cancellation. Grabby's **HIGHEST** axe handler runs first but leaves these unenrolled blocks alone.

`ApplianceInteraction.use` returns PASS_TO_DEFAULT_BLOCK_INTERACTION for non-controls, consumes offhand callbacks with SUCCESS without mutation, returns client SUCCESS, and requires server player/reach for the action. `ApplianceStructures.at(clickedPos)` resolves member → installation; `canOperate` checks root identity, journal state and authority. **Line 29 calls `redeed` immediately.** No appliance confirmation request/session is issued. Warning payload registration exists; no missing-screen-registration or rendering hypothesis is needed to explain this bypass.

Cobblestone/sandstone fireplaces/ovens use the same service. Root inherits `AppliancePartBlock`; body, projecting hearth/mantel, baking floor and modern fragments forward through `ApplianceFragmentBlock`; legacy shaft/cap/roof parts through `ApplianceChimneyBlock`. The event covers these types too. Every genuine member resolves the installation, including a reachable terminal. Retained full wall contacts and genuine oven chamber/access blocks are **not** appliance membership; proximity alone must not give them appliance controls.

Outside GameTests, the production `redeed` caller search found only `ApplianceInteraction`. Changing only the subscriber leaves the block `useItemOn` forwarding path calling the shared direct teardown: change the shared axe branch. Sneak+axe uses it too; offhand is ignored and there is no separate creative axe branch. Shift+empty extinguishes/claims eligible pending tinder, not teardown. Native block damage, explosions and recovery invalidation are distinct paths and do not require this player axe warning.

Current `redeed:330–380`:

- Recheck non-reentrancy and `canOperate`; require loaded members, exact installation/retained state, empty oven chamber **and entrance**, authorized/decodable restoration and valid fuel.
- Snapshot **current** fuel, then enter mutation: mark **REMOVING**, dirty SavedData, extinguish and refresh. Restore changed cells in reverse order, root last; verify exact block state/approved roof payload and authority again.
- Without infinite materials, pay matching variant deed plus **queued whole tinder + persisted pending migration claim**. An already-used partial, burning or paused, is never fresh-tinder refund. Infinite-materials removal pays only the legitimate pending claim, not deed/active queue.
- Batch delivery uses complete inventory delivery or controlled staged drops; failure cancels partial staged payout and invokes conditional rollback. Remove journal only after successful delivery. Rollback preserves unrelated replacements, restores fuel but extinguishes it, and retains COMMITTED or DAMAGED recovery state. No hard-crash exactly-once economic guarantee is established. Successful appliance re-deed currently does not damage the axe; do not import Grabby's durability cost.

**Do not call `redeed` to preview eligibility.** Its missing-chunk refusal already dirties/extinguishes, and a mismatch calls `damage`. Extract a read-only check for prompting; those are teardown/recovery effects, unlike ordinary independent fire ticking. Request/screen must never enter REMOVING, restore cells, claim tinder, produce items or mutate the restoration journal.

## 5. Authority and placement audit

### Server authority actually present

`GrabbyPolicy.ADMIN_PERMISSION_LEVEL = 2` is an explicit project constant. `effectivePermissionLevel(ServerPlayer)` queries **`serverPlayer.hasPermissions(2)`**; admin command registrations also require level 2. This is source evidence, not a guessed threshold. However, `GrabbyPolicy.isAdministrator` and `DecoratorAuthorization` accept **creative OR server permission 2**. They are not pure admin predicates compatible with this request and must not be reused unchanged.

Bounded searches for role/rank/node/admin synchronization and op granting found no separate player admin-rank cache, permission-node provider or role-to-operator synchronization in the audited paths. `WorldBootstrapAPI.WorldBootstrapData`/`ShardUserData` carry shard-user statistics/inventory, not an admin-role field. `ServerAuthRegistry` holds **server/shard HTTP credentials**, not player privileges. A client display boolean is not authority. This establishes the available repository contract, not the live server's ops list or an external Rails account role.

**Recommendation:** a narrow server-only predicate based on the existing level-2 constant and `ServerPlayer.hasPermissions`, excluding creative/mayBuild. Re-evaluate it at placement and confirmation/removal, not a client/admin snapshot. Leave unrelated Grabby/decorator behavior unchanged in this corrective task. If “admin” means an external role that does not confer server permission, its authoritative mapping is an unresolved integration requirement; this repository does not supply it.

### Ownership, stale data and abilities

`HouseUtil.enclosingStructure` resolves block-center containment in the **full box**, dimension + chunk, through `StructureRegionManager`; unavailable means null. Ownership is one exact owner UUID. `HouseBuildRights` has no co-owner/visitor allowance. Keys, general build permission and lent ability are not current ownership. Appliance placement already compares actor to root-house owner for noncreative players.

`SurvivalZoneHandler` keeps ordinary users in Adventure and lends only `mayBuild` while their position is in their own house. It does not grant creative, flight or infinite materials. Standing in a house and reaching wilderness must still fail appliance root ownership. Client build-right flags are not server authority.

Region rehydration fetches house records asynchronously and applies them on the server thread. Failure leaves regions unresolved; null house denies regular appliance placement/operation. Registered records are the live local authority, with no per-use remote freshness query. An old record can remain authoritative until registration/removal updates it. Confirm must revalidate current records, but discovery does not establish immediate Rails ownership invalidation. `GrabbyPolicy` has an outdated dimensionless-regions comment; its executable lookup and the manager are dimension-aware.

### Deed → plan → commit

1. `ApplianceEvents.clientDeed` intercepts client main-hand UP use at HIGH and sends `AppliancePlacePayload(support)`, including Adventure clients whose normal item gate skips `useOn`. `ApplianceDeedItem.useOn` is a client-intent fallback returning CONSUME. No appliance ghost-preview enforcement was found; the general house preview checks house deeds. Permissions must be enforced below.
2. `NetworkHandler.java:204–212` enqueues `requestPlacement`. Server re-rays current support/UP/reach and derives current held variant/facing. `place` checks spectator, item, reach and supported dimension before root-house lookup.
3. High-level geography is currently **creative OR current root-house owner**. `ApplianceExpandedPlan` constructs geometry version 4 and checks layout/retained cells, cavity/access, supported floor/roof/wall data, collision/entities, resident FULL chunks and installation overlap. Nine-column scan is bounded to 512 levels, shaft to 64, layout to 1,024 cells, with terminal/ten-clear-air limits. Admin does not make inventory/block-entity replacement safe.
4. `ApplianceService.allowed` first checks bounds/world border/resident FULL chunk and `level.mayInteract`. Creative still cannot cross XZ columns of a different house from the root's passed house; with no house it cannot cross any claimed column. Regular actors require exact root-house ownership, cannot cross foreign XZ claims **at any Y**, and may use their house's XZ columns from full-box minimum Y upward.
5. Planner also calls `HouseBuildRights.evaluateBreak` on non-air roof/wall contacts. That refuses foreign houses even for creative/operators, and independently protects infrastructure/foundation. Recognized roof/wall replacement restrictions remain a further safety boundary.
6. Placement claims the envelope, snapshots originals and tentatively adds PREPARING. `AppliancePlacementTransaction` stages cells, initializes root identity immediately, verifies, invokes exactly one **`EventHooks.onMultiBlockPlace`**, verifies, notifies neighbors and verifies finally. Only then does the caller mark COMMITTED and consume the deed. Complete rollback removes pending journal; incomplete rollback retains DAMAGED recovery. PREPARING can dirty SavedData, but is not committed/economic success.
7. `StructureProtectionHandler.onBlockPlace` at HIGH skips creative; otherwise it checks `event.getPos()` for exact ownership and denies a lent build lease reaching outside. It has no appliance-scoped admin/route authorization. `EntityMultiPlaceEvent` reaches this base-event subscriber; this listener does not iterate every snapshot. Appliance all-position validation remains necessary.

The old outer native event problem has **already been addressed**: production C2S placement runs beyond `Item.useOn`'s snapshot scope and explicitly submits the aggregate veto before commit. Preserve that ordering. `ApplianceEvents.placed` at LOWEST expands aggregate snapshots for invalidation but respects cancellation. The mutation ThreadLocal is a depth counter, not an actor/plan-bound authorization token.

### Body versus exterior chimney

Current geometry (`J/appliance/ApplianceCorrectedGeometry.java:15–54`, `R/assets/britannia_mod/appliance/geometry_v4.json`) is clipped into real cells. Body X offsets include -1..1. Fireplace half-block projecting hearth owns negative-Z front cells; mantel/upper projections also occupy extra cells. The physical 1.5-square shaft has bounds **-0.25..1.25** on each horizontal axis and therefore nine cell columns, with retained approved full-wall contacts or exact composites. Profile/collar/outlet envelopes include neighboring cells, not only the centerline. JSON metadata is at **290541–290619**; `ApplianceExpandedPlan.layout:16–34` supplies executable membership.

The existing “permit” is `ApplianceService.allowed`'s exact-cell vertical rule, not a separate durable object or wider region. Changed and retained envelope positions participate. **It has no upper full-box Y test and applies to body cells too.** `LayoutCell.body` affects occupancy/support, not different ownership containment. Thus current code does not establish strict body-inside-house versus chimney-above-house authorization.

For the fix, regular-player body/hearth/mantel and content/access envelope must fit the current owned full-box policy; only classified chimney/transition/outlet cells receive above-house extension, within owned XZ and outside foreign claims. Retained contacts need the matching category. Preserve rotation/negative offsets, authorized floor/roof crossings and legacy geometry contracts. Do not enlarge house boxes, lend broader abilities or shrink the shaft to simplify permissions.

### Current versus required matrix

These are source-confirmed decisions, not new runtime observations.

| Actor/location | Current result / decisive guard | Required recommendation |
| --- | --- | --- |
| Regular owner, valid full route | Allowed if every planner/event check passes. Above-height allowance also covers body. | Allow; separate body containment and scoped chimney extension. |
| Visitor, non-owner or claimed co-owner | Root owner UUID fails; foreign per-cell claims also deny. | Deny regardless of keys/general rights. |
| Regular wilderness/public town/no house | Null root house fails, including lent mayBuild. | Deny. |
| Creative without admin permission | Bypasses initial ownership/operation. Wilderness can succeed; foreign root-house air space can pass, but foreign non-air roof checks or another claim can deny. | Regular authority; retain game-mode economics separately. |
| Permission-2 admin in Adventure, own house | Ordinary owner path; valid route can succeed. | Admin geography independent of creative/mayBuild. |
| Same admin, no house/open world | Initial `!creative && house == null` denies. | Allow geography; preserve technical/transactional guards. |
| Same admin, foreign house/vertical claim | Root and/or allowed/evaluateBreak/event guards deny. Creative only partially bypasses. | Consistent geographic override for this appliance transaction, not a global protection disable. |
| Admin at protected spawn | `allowed` retains `ServerLevel.mayInteract`; project diagnostic uses actual server operator list, not creative. | Real operator uses native exemption; verify on DedicatedServer. Do not force mayInteract true. |
| Third-party protection | Aggregate event can veto/roll back; installed external policy not inspected. | Keep veto. A plugin refusing an otherwise authorized admin is an actual integration conflict, not permission to skip events. |
| Missing/stale owner or admin data | Regular null house fails closed; stale registered records remain trusted. Creative bypass is unrelated to role availability. | Missing regular ownership → refuse. Live server permission decides admin; no client/cache fallback. |
| Non-Overworld / ceiling dimension | All actors fail `place:59` before house checks. | Existing supported scope is conventional Overworld sky; do not claim other dimensions without deliberate scope change. |

### World provenance and removal authority

Journal already has required **installation UUID + creator UUID**, optional house UUID, dimension-local SavedData, root, variant/facing, exact originals/retained cells and geometry version. Load/save accepts absent House (`ApplianceStructures.java:100,137,205–206`). A random installation UUID is incarnation identity; geometryVersion is layout format, not a generation substitute. No fake house/owner or journal redesign is needed for a world installation.

Today creator is audit data, not authority. `canOperate`/`sameAuthority` allow any creative actor; otherwise house UUID must match the current root house and actor must be its current owner. A persisted no-house entry therefore works only via creative bypass, not an Adventure admin creator. House transfer gives authority to the current house owner, not original installer.

Proposed rule: retain current-house-owner authority for house entries; additionally allow **creator UUID equals actor AND current server admin permission** for the admin's own installation, including `house == null`. Retain real enclosing house UUID when present to preserve house-removal guards; keep null in open world. A no-house entry is not public and does not automatically become a later claimant's property. Missing authority must not grant creator an admin bypass. A demoted world creator needs explicitly authorized recovery/admin intervention, not ordinary-user access.

Grabby allows admins/creative to mutate other managed furniture in foreign houses; current appliances allow any creative actor. Neither justifies silently adding universal admin appliance removal. Keep broader removal separate. The creator-admin exception permits removing one's own foreign-house installation without granting access to every installation.

## 6. Smallest coherent later change

1. **Extend the existing warning with an action/target discriminator.** Keep Grabby destruction's adapter/transaction. Add appliance re-deed display data and server dispatch with a small target adapter. Reuse screen/layout, localization, TTL, consume-once and lifecycle. Use one pending prompt per player across both actions. No new global confirmation framework.
2. **Change the shared appliance axe branch**, not just one subscriber. Resolve `data.at(actual hit)`, check loaded membership/root and read-only eligibility/current authority, issue session and shared warning. Offhand remains inert; direct block forwarding and native event reach the same request.
3. **Bind target server-side:** player UUID, dimension key, installation UUID, canonical root, clicked owned member for reach, copied main-hand axe item/components, expiry and action type. Confirm packet remains opaque UUID only. Changing fire-level block state must not be appliance generation identity: ordinary fuel progression must not invalidate the prompt. No reservation/fuel freeze while reading.
4. **Consume once, resolve fresh, validate on server thread.** Reject wrong dimension/expiry, missing UUID/root identity, new installation at old coordinates, missing members/contacts, changed tool, spectator, movement beyond original-member reach, changed owner/admin permission, changed restoration/retained state, occupied cavity/access or invalid roof data. Recheck current journal membership, not a stale Java object. Existing mutation guard must serialize teardown; a second user sees missing/replaced UUID after the first, and reentrant callbacks cannot pay twice.
5. **Only then call existing teardown.** Snapshot fuel at execution so queued/pending refunds reflect intervening ticking/stoking. Preserve restoration/rollback, no partial refund and no axe damage. Request/cancel must not invoke damage/recovery. Confirm-time invalid-state recovery/refusal must be explicit; Cancel/Escape never triggers it.
6. **Unify appliance geographic authority** using pure server admin and exact current house owner. Carry placement authorization/category through root/planner/retained/cavity checks, `sameAuthority` and restoration. Admin bypasses house geography, never loaded/border/payload/collision/inventory/height safety. Exempt only `evaluateBreak`'s geographic ownership refusal for a validated admin transaction; retain independent infrastructure/foundation and replacement restrictions.
7. **Integrate the house event guard narrowly.** Prefer a short-lived actor/level/installation/envelope-bound context around the existing aggregate event, validated against current server permission/plan. `StructureProtectionHandler` may honor it only for ownership/lent-lease policy; unrelated events keep current rules, and other listeners can veto. Do not use generic `mutating()`, global creative/mayBuild, or global un-cancellation as authority. Preserve PREPARING → veto/verify → COMMITTED/deed consumption.
8. **Use accurate translated copy:** “Re-deed Appliance,” material/kind and whole-installation restoration. Core wording: “Remove this %s and restore the construction it replaced? Empty the oven chamber and entrance first.” Add mode-appropriate consequences: normal mode gets deed and queued/pending tinder; used partial is not returned; infinite-materials mode gets only any persisted migration claim. Do not reuse furniture's spill/irreversible-destruction promise, quote frozen refund counts or promise restoration despite validation refusal. Retain shared Yes/No style/input and non-pausing behavior, with action-appropriate labels and physical-side client isolation.

Likely production touchpoints: `ApplianceInteraction`, a read-only appliance confirmation adapter/service, `ApplianceService`, `ApplianceExpandedPlan`, `GrabbyDestruction{Service,Session,Sessions,Lifecycle}`, `GrabbyDestructionScreen`, existing warning payloads/client dispatch/registration, localization and narrow `StructureProtectionHandler` integration. Nullable-house persistence needs tests, not an automatic schema change. Keep fuel/heat/smoke/render resources and 0.1.9 guard intact.

Review compatibility: HIGH/HIGHEST cancellation ownership; client/main/offhand parity; sneak axe; ordinary log stripping; air-only axe + eligible offhand wood tinder creation with delivery before consumption; flint refusal not falling through to vanilla fire; real cavity/content use; legacy and modern members; house-removal guard; dedicated class loading; warning protocol. If codecs change, document peer compatibility rather than mis-decoding an old client.

## 7. Verification: executed versus planned

### Actually executed

All repository commands used the verified Patch 19 workdir. Read-only discovery included:

| Command/probe | Outcome |
| --- | --- |
| `git status --short`, `git branch --show-current`, `git rev-parse HEAD`, `git worktree list --porcelain`, `git log -5 --oneline` | Clean initial state; branch/HEAD/worktree as above. Primary is Patch 18. No checkout/reset. |
| `Test-Path docs/fireplace-oven/CONFIRMATION_PERMISSIONS_DISCOVERY.md` | False before writing; no report overwritten. |
| Bounded `rg --files`, `rg -n`, line-numbered `Get-Content` on evidence-map paths, registrations, callers, tags, role/permission terms and docs | Direct removal caller and registered warning established. No separate player admin-role sync/node provider found in audited paths. Initial Windows path/glob misses were corrected using file discovery/exact paths; missing matches are not runtime proof. |
| `git merge-base --is-ancestor 4c652b995219394173dc793fbd551099006eb3cb HEAD` | Exit 0: fuel implementation is in history. Constants/migration inspected from current source. |
| `Get-Item build/libs/britannia_mod-0.1.9-all.jar`, `Get-FileHash ... -Algorithm SHA256`; metadata read through .NET `ZipFile.OpenRead` | Existing artifact: **37,625,839 bytes**, SHA256 **`e0324cc0fee9d282bd6942c140dda438f2e58b96714a795fbcbd6bf1003984ce`**. Embedded `mod.version=0.1.9`, `git.head=cc794c0d918d61d210b938dd1843a99c638474a3`, `git.branch=patch-19`, `git.dirty=false`; NeoForge version 0.1.9. Matches committed package record; no build produced. |
| Final `git status --short`, tracked/staged diff checks, `git rev-parse HEAD`; report whitespace/reference checks | Only this new report is untracked; no tracked/staged changes; HEAD unchanged. Referenced explicit J/R/T paths exist and checked numeric references are within file lengths. Eight report sections, balanced code fences, no trailing whitespace. Git reports the repository's normal LF→CRLF conversion notice. |

**Historical only:** fuel handoff records 4,586 unit cases, zero failures/errors, 23 skips, focused appliance/lifecycle and real client/dedicated checks. Version record reports all 64 production appliance classes and 179 resources identical to the preceding qualified package; only two metadata entries changed for 0.1.9. These were **not rerun or newly qualified as gameplay here**. Older native removal is evidence for earlier restoration, not the new confirmation UX.

No Gradle test/build, harness, native launch, direct screen opening, server start/stop, deployment or live-world probe ran. Only this report is written. No processes/world fixtures were created, so none require cleanup. An initial oversized report-writing shell invocation failed before process creation (Windows error 206); the report was then written with file patches, without other files or processes.

### Focused later verification plan — not run

Existing tests and reusable fixtures:

- `T/grabbyhands/destruction/GrabbyDestructionConfirmationTest.java:31–207`: single use; foreign/unknown/expired/replaced sessions; copied tool/components; lifecycle. Extend for action separation, explicit dimension and appliance UUID identity. Existing block-state equality is not generation identity.
- `T/grabbyhands/{GrabbyDestructionTransactionTest,GrabbyPayloadCodecTest,GrabbyAuthorizationRegressionTest,GrabbyPolicyTest,GrabbySpawnProtectionTest}.java`: preserve furniture economics/policy, codec and actual spawn conventions. Add focused authority/category tests contrasting server permission 2, creative, house owner and admin creator.
- `T/appliance/{AppliancePlacementTransactionTest,ApplianceStructuresTest,ApplianceCorrectedGeometryTest,AppliancePolishGeometryTest,ApplianceFuelTest}.java`: veto/rollback order, existing nullable House roundtrip, classified enlarged envelope, unchanged fuel economics. Retain outer-veto/unrelated-edit regression.
- `J/gametest/ApplianceGameTests.java`: registered Adventure owner/stranger fixture **890–919**; `click:973` delegates to actual `gameMode.useItemOn` via `clickFace:749–762`. Methods below supply existing behavioral coverage. Update immediate-axe expectations to request then explicit confirm; retain service-level restoration tests separately.
- `J/gametest/ApplianceLifecycleGameTests.java:34–66`: real write/read in two JVMs against one disposable run directory. Add no-house admin creation, UUID/creator persistence, paused partial, current-role operation and confirmed removal. `ApplianceChunkGameTests` supplies chunk/refusal/pause cases.
- `J/gametest/GrabbyServerPacketPathGameTests.java:146–173`: actual use-item packet-routing pattern, with existing interaction/multiplayer fixtures. This does not itself prove appliance warning wire/UI behavior; add that path rather than constructing a screen directly.

| Existing appliance method | Line |
| --- | --- |
| `aggregateOuterVetoRestoresBlocksPayloadDeedAndIndex` | 138 |
| `nativeFuelIgnitionAndAxeConserveQueuedTinderOnce` | 173 |
| `realOvenCavityKeepsDistinctPlayerPlacedBlocksAndRefusesOccupiedTeardown` | 240 |
| `strangersCannotPlaceRefuelOrRedeedOwnedInstallation` | 279 |
| `higherRoofCrossesIndoorAirAndForeignVerticalClaimDeniesPlacement` | 318 |
| `nativeAirTinderActionConservesHandsAndDoesNotReplaceAxeStripping` | 378 |
| `journalAndFuelRoundtripPreserveDataAndLaterEditPreventsAnyRefund` | 426 |
| `canceledFullInventoryPayoutRollsBackThenReturnsOwnedDropsOnce` | 546 |
| `everyBodyRouteAndCollarColumnRejectsForeignClaimsWithoutDeedLoss` | 580 |
| `outerCallbackMissingControllerRollsBackAndUnrelatedReplacementIsRetained` | 612 |
| `projectingHearthOwnsRealHalfBlockAndRequiresSupportInEveryFacing` | 631 |
| `enlargedShaftRetainsApprovedWallAndRestoresCompositeFloorEveryFacing` | 650 |
| `creativeRemovalPaysOnlyPersistedLegacyClaimOnce` | 828 |
| `tenColdUnitsBothHandsAndVersionedPartials` | 857 |

Proposed focused commands, after implementation:

```powershell
.\gradlew.bat test --tests '*GrabbyDestructionConfirmationTest' --tests '*GrabbyDestructionTransactionTest' --tests '*GrabbyPayloadCodecTest' --tests '*AppliancePlacementTransactionTest' --tests '*ApplianceStructuresTest' --no-configuration-cache --console=plain
.\gradlew.bat runGameTestServer -PgameTestNamespaces=britannia_appliances -PgameTestRunDirectory=build/confirmation-fix-gametest --no-configuration-cache --console=plain
```

These are proposed commands, not successful results. Use a fresh disposable run path. `build.gradle:108–112` supports namespace/run-directory/lifecycle-phase properties. Lifecycle write/read needs a **separate fresh path reused only by its two phases**, not the ordinary GameTest path. Include actual new unit class names once added. Do not invoke broad default namespaces or the harness for these focused questions.

| Required later evidence | Minimum meaningful checks |
| --- | --- |
| Actual gameplay request | Four variants; parameterized root/body/hearth/mantel/baking-floor/shaft/profile/outlet genuine hits, relevant facings and legacy parts. Actual player axe use must issue the established prompt with no changes to blocks/journal/items before confirmation. Include offhand and sneak. |
| Cancel / Escape / close | Native warning and each dismissal; no teardown/refund/axe damage. Allow ordinary fire progression and account for elapsed ticks; non-pausing screen. |
| Confirm / economics | UI Yes through registered C2S handler; exactly one removal, exact originals/roof payload, correct deed and queued/pending only, no partial refund. Include refused payout rollback and infinite-materials exception. |
| Stale/concurrent | Duplicate/foreign/expired/out-of-order token; same-state/new-UUID replacement; two users; ownership/role changes; movement/dimension/logout/death; swapped/different-component axe; unavailable chunk; retained edit; cavity filled after opening. No wrong target/duplicate payout. Ordinary fire-level change alone must not invalidate identity. |
| Geography and modes | Adventure owner succeeds; visitor/non-owner/co-owner/wilderness plus lent ability fail; non-admin creative not promoted. Real permission-2 admin in Adventure and creative succeeds in own house, valid open world and foreign claims, including negative-offset contacts/collar columns. |
| Technical/event boundary | Admin still fails unsupported/occupied/inventory replacement, missing chunks, invalid height/border/roof/route and aggregate veto; deed unchanged and no COMMITTED entry. Body containment with above-house chimney still works. |
| Reload / role | Two-JVM world installation without House; creator persists, operation/removal requires current admin; current house-owner transfer and world-creator demotion tested. |
| Compatibility | Existing furniture warning; stripping; air tinder; flint/refusal; actual oven content placement; smoke/heat/fuel unchanged. |
| Dedicated and native client | Dedicated startup proves client isolation. Real request → S2C visible warning → C2S Confirm, not direct GUI construction. Disposable-world screenshots/logs show warning, Cancel, Confirm and representative permission feedback; verify actual op-list spawn exemption and installed protection behavior. |

A headless pass can prove server state/wire handling, not visible dialog/input behavior. Native UI, real role/house synchronization and external protections are **unverified in this task**. Ancillary browser testing, if needed, must use Chrome only; Minecraft checks are native.

## 8. Consequential decisions and implementation handoff

| Open detail | Recommendation / implementation impact |
| --- | --- |
| Server permission admin versus external account rank | Use the evidenced server permission-2 query/constant, excluding creative. No separate role mapping was found. A corrective prompt can use this existing server contract; an external-rank interpretation needs its authoritative integration before claiming support. |
| “Anywhere” across dimensions | Current acceptance supports conventional Overworld sky and code denies all other dimensions. Implement house-free/foreign-claim geography within that scope and state it explicitly. If literal cross-dimension placement is intended, deliberately revise the dimension guard and qualify valid sky dimensions; ceiling/invalid exhaust routes remain refused. Do not quietly claim cross-dimension support. |
| Admin removal beyond own installations | Add creator + current-admin authority for their own world/house entries; retain current-house-owner rule. Universal removal is a separate policy, not implied by geographic placement. Does not block requested creator removal. |
| Immediate cancel-token revocation | Established No/Escape/close sends no confirm and causes no mutation, but token remains valid until expiry/lifecycle/replacement. Preserve unless immediate revocation is required; then add a local dye-style cancel message. No global framework. |
| Remote freshness / external veto | Preserve native veto and use current server records; fail closed on missing regular ownership. Live rank/plugin/house-update behavior was not observed. Treat actual disagreement as integration work, not grounds to skip arbitrary protections. |

**Evidence is sufficient to write the implementation prompt**, with those scope assumptions made explicit. It should name this baseline, retain `mod_version=0.1.9`, and request:

- Shared Grabby warning extension with appliance action adapter, exact dimension/installation binding, read-only request and server revalidation before the existing teardown.
- Pure server-admin geography consistently enforced through every lower guard and the aggregate placement event; strict owned-house body versus scoped exterior chimney authorization.
- Null-house creator-admin operation/persistence/removal, without public access or automatic universal admin removal.
- Preservation of fuel schema 3 / 2,400 / ten / 24,000, real oven content, restoration/rollback and existing furniture warning behavior, with the focused tests and native evidence above.

This report is intentionally uncommitted. No production source/assets, build outputs or live worlds were changed. No native confirmation or admin placement success is claimed by discovery alone.
