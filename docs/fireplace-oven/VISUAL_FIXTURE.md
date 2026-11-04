# Disposable native appliance fixture

`gametest/ApplianceVisualFixture.java` registers `/appliancefixture` in development runs. The whole gametest package is excluded from production jars by existing build rules. Every action requires permission level 2, an Overworld player and a world whose name begins `Appliance`. Use a fresh creative/superflat `Appliance Visual Acceptance` world in the isolated client directory. The dedicated exception requires **all three** of `-PapplianceDedicatedQualification=true`, server binding exactly `127.0.0.1`, and the world-root marker `APPLIANCE_DISPOSABLE_TEST_WORLD`. Follow [DEDICATED_QUALIFICATION.md](DEDICATED_QUALIFICATION.md) to prepare a fresh closed-world copy; ordinary dedicated/live worlds remain refused.

This command prepares real world blocks and invokes production interactions. It is not a screenshot generator and does not establish visual quality or a wire/network roundtrip. Capture and inspect actual native screenshots/recordings separately.

## Setup

1. `/appliancefixture prepare`
2. `/appliancefixture install`
3. `/appliancefixture status`

Prepare chooses X/Z aligned to the preparing player's chunk, Y=100. Its announced inclusive disposable box is origin `(0,-1,-6)` through `(32,13,11)`: 33×15×18 positions. It first checks every position is loaded, has no BE, and is air or an explicit natural-terrain block. It refuses unexpected construction rather than erasing it. It refuses a nonempty or quarantined appliance journal. The platform is stone brick at y=99. Repeating prepare preserves the existing scene, content, installations and recovery data; it is **not reset**.

The origin, fixture owner and synthetic owner-house UUID persist in world SavedData. This is an explicitly registered disposable owner-house region, not an external backend house. Its upper edge is root.y+9, so the terminal at root.y+10 exercises the narrow exterior permit. Each command re-registers that same fixture region after a restart. Install uses Adventure/owner build rights, native server deed action and the validated placement intent entry point. It does not mint a test-only root directly.

| Slot | Variant | Root offset from scene origin | Floor at root.y+5 | Roof in shaft column at root.y+8 |
| --- | --- | --- | --- | --- |
| 0 | Cobblestone fireplace | (4,0,2) | Editable full board floor | Slate flat, variation 4, spruce-plank BottomTexture |
| 1 | Sandstone fireplace | (12,0,2) | Top-3/16 plank slab | Tile flat, spruce-plank BottomTexture |
| 2 | Cobblestone oven | (20,0,2) | Editable full board floor | Cedar straight bottom slope, facing north |
| 3 | Sandstone oven | (28,0,2) | Top-3/16 plank slab | Thatch straight bottom slope, facing north |

All four appliances initially face north. Roof/floor panels span local x=-3..3, z=-1..4; sloped roof cells rise north with y=root.y+9-z. The shaft is local x=0,z=1 and begins at y=root.y+4. Typical cap is root.y+10. The neighboring cap/roof cells are real supported geometry and all exact originals are recorded by normal installation. Facing permutations and actual client packet coverage remain separate acceptance cases; this fixture does not claim them.

Current **geometry contract v2** retains the oven's 3×3×4 envelope, root, shelf, shaft and schema1 membership. Its upper mouth/chamber now has two blocks of clear width with half-block outer jambs and a wider arch. In north-facing local block coordinates the clear box spans x=-.5..1.5, y=2..3, z=0..2. The real content cell remains `(0,2,1)` and access remains `(0,2,0)`; those cells stay outside appliance membership. New native oven captures must use v2; earlier narrow-oven captures are historical.

## States and controls

`/appliancefixture state <slot> empty|loaded|lit|extinguished|exhausted`

- `empty` safely re-deeds the installation via native owner axe, verifies exact originals/BottomTexture, then installs again. It refuses occupied or damaged installations rather than hiding recovery problems.
- `loaded` uses one real kindling interaction if needed and extinguishes an existing fire through native sneak/empty-hand use.
- `lit` adds kindling if empty, then uses real flint-and-steel ignition.
- `extinguished` uses native sneak/empty-hand control and preserves fuel.
- `exhausted` ignites through the real control, then deliberately accelerates the pure active fuel model to zero and synchronizes the final state. This is **state setup**, not proof that five wall-clock minutes elapsed. Exact timer boundaries belong to unit/GameTests; a real-time recording can supplement them.

Commands perform interactions in Adventure mode inside the registered owner fixture, then return to Creative flying camera mode to prevent falling while capturing. They clear held stacks for uncluttered pictures. Ordinary manual axes, kindling and flint-and-steel remain available through the creative inventory/give commands for actual player demonstrations.

`/appliancefixture redeed <slot>` uses native owner axe on an owned structural part. It requires successful removal from membership and verifies every original block state plus captured recognized roof data. World metadata records the last successful slot/restored cell count. This is an actual owner-house fixture; matching-deed/refundable-kindling inventory evidence should additionally retain the interaction/inventory test output or UI views.

## Real oven content

`/appliancefixture content 2 cake`, then `... content 2 pot`, then `... content 2 clear` (also slot 3).

These commands use native placement on the real support beneath the unowned cavity cell, and native block destruction when replacing a prior fixture cake/pot. Cake and flower pot use their own normal models. They verify the content cell has no appliance membership. An unrelated user block is never automatically removed: the command refuses and requests normal removal. An occupied cavity makes owner re-deeding fail safely; capture that message before clearing. No cooking, inventory or baked-food visual is implemented.

## Shipped slope-family swaps

`/appliancefixture roof <slot 2|3> cedar|thatch|tile|slate`

This changes the selected oven's verified fixture roof panel. It verifies the current family and every panel state, uses normal owner teardown when installed, verifies exact restoration, replaces only the matching panel, then installs the appliance again and selects its outside camera. Occupied/damaged/unloaded installations or unrelated panel edits refuse the swap. An interrupted replacement restores only exact fixture-written states and preserves unrelated changes. This is teardown/reinstallation state setup; use `state <slot> lit` afterwards for a burning roof view. Saved fixture metadata records the selected family.

## Cameras and captures

`/appliancefixture facing <slot> north|east|south|west` normally owner-axe re-deeds, verifies restoration, then installs the selected orientation through the native validated intent. It persists the selected orientation; legacy scenes default north. Roof panels keep their actual north-facing slope geometry, so the planner discovers the shifted shaft in the real existing roof. Occupied/damaged/unavailable installations refuse before replacement. Cameras and interaction positions rotate with actual orientation. `/appliancecapture facings` records32 front/oblique views across all16 kind/material/facing combinations, using closer cameras to avoid neighboring bodies. This command is development-only and requires the same unpublished singleplayer fixture guard.

The capture source uses an explicit `weather clear 600s` duration. The disposable qualification scene may also freeze `doWeatherCycle` for consistent visual comparison. `-PapplianceQuickPlayWorld="Appliance Visual Acceptance"` opens only a named Appliance save without path separators. `-PapplianceQuickPlayLocalServer=127.0.0.1:25577` uses Minecraft's native quick-play argument for only the disposable loopback server and cannot be combined with the world argument. Neither property changes the normal client launch unless supplied.

`/appliancefixture view <slot> front|side|back|oblique|inside|outside|cap`

- Front/back/oblique frame the complete appliance and short stack. The corrected side camera stands at root-relative `(4.4,1.1,1.5)` and targets `(0.5,2,1.5)`, between the fixture appliances rather than inside the adjacent body.
- Inside views the intermediate floor and roof underside join.
- Outside views high/low roof sides and overlapping collar.
- Cap is a close exterior outlet/smoke camera.

Use native F2 after the client settles; hide chat/HUD with F1 where useful. Capture empty → loaded → lit → exhausted, all four variants, close recess/fire, indoor/outdoor roof joins, current oven cake/pot, and exact restoration. Record at least two full fire cycles (target 6.4+ seconds at normal 20TPS). `/time set day` and `/time set midnight` provide lighting variants; default resource packs are the base case. This fixture does not alter shader/resource-pack settings.

## Native framebuffer capture commands

`/appliancecapture suite` runs the current 63-view full plan. `/appliancecapture repairs` runs the targeted **37-view** replacement plan: four corrected sides, four close obliques, eight v2 oven empty/loaded/lit/exhausted views, eight low/high roof views across cedar/thatch/tile/slate, six lit cake/pot/clear views, two restored roof views, four midnight fire views and one final lit oblique ready for separate video recording. Roof replacements cover both low-side and high-overhead perspectives so the slope cannot hide the collar. Content close-ups use a front-center camera to keep the jamb from obscuring the chamber.

Run `prepare`, `install` and `status` first. Capture automation requires the preparing owner in an **unpublished singleplayer** Appliance Overworld; the marked dedicated exception applies to the server fixture commands, while dedicated/late-join pixels need native client observation and manual capture. All four installations must be committed. The full suite requires clean entries and empty ovens. Repairs may start with dirty committed entries and known fixture cake/pot, then removes that content through normal owner actions; unrelated content and damaged entries are refused.

Keep the world unpaused. The driver sends fixture/time/weather/teleport commands through the actual client connection, waits for fixture acknowledgements and settled client state, and captures Minecraft's framebuffer through `Screenshot.grab`. It hides the HUD, selects first person and disables focus-loss pausing for the run; prior camera/HUD/pause options are restored on completion or abort. `/appliancecapture status` reports the active step; `/appliancecapture stop` aborts and retains prior captures.

Outputs go into a fresh `screenshots/appliance-…` or `screenshots/appliance-repairs-…` directory in the isolated client run. Each PNG has a SHA256, its raw fixture snapshot and JSON metadata with camera, fuel/content expectations, graphics settings, resource packs, runtime/source provenance and executed commands. `manifest.json` records planned/completed counts and running/aborted/captured-awaiting-review status. Captures require visual inspection; automated completion does not accept a visual gate, prove other placement facings, or exercise a client deed-use packet. The final lit view supports a separate native recording of at least two complete 64-tick fire cycles.

Each successful command writes **`appliance-fixture.json` in the disposable world save directory**. It contains source build HEAD/branch when metadata exists, world/dimension, preparing owner/house UUID, scene origin, all variant roots/roof/floor families, installation UUID/terminal/status/fuel, last successful teardown and actual player camera position/angles. Copy this metadata beside accepted screenshots/video and retain graphics settings separately. SavedData preserves origin/redeed metadata across restarts. No image or video is marked accepted by running the fixture command.
