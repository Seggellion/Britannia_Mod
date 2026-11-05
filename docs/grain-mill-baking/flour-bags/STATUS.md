# Flour bags and Malted Barley Grits — Patch 19 / 0.1.9

Current closed-sack geometry and stacking: [shallow three-layer correction](shallow-stacks/QUALIFICATION.md). That contract supersedes the full-height closed models qualified below; those earlier results remain historical.

Based on verified clean local patch-19 af9205b3de7925457602fe0cd9ba1313b21578d5. Isolated feature codex/patch19-flour-bags-malted-grits. Patch18 remains92d2da37b059f6170cc6329333ffaaa4c7977f58 and its preexisting untracked files are preserved. Local merge authorized after gates; no push/deployment.

## Current qualification

Feature source49aa502b is clean-package qualified:4,676 units/582 suites,zero failures/errors,23 conditional skips;1498/1498 world cases;30 directly reviewed native model frames;27 two-client native stages and54 original frames;normal dedicated bag and food/water JVM restart;0 new scoped resource errors/warnings. All2,989 production class bytes and7,688 shipped resources match the frozen native runtime. The final target merge/artifact result is recorded in generated `build/reports/flour-bags-delivery.json` in the verified Patch19 checkout, avoiding a source-HEAD/hash self-reference. The ledger below retains earlier pending states and failed attempts as history.

## Owner scope

[Request](REQUEST.md). Later visual direction overrides the request's label proposal: dark brown folded cloth, pale cream flour, no modern labels/logos; existing item names/tooltips identify all six flours. Two original reference images are preserved in evidence. They are silhouette/color guides, never billboard faces.

## Investigation and decisions

Expected red regression reproduced through actual ServerPlayerGameMode.useItemOn with the survival completion/extraction factory's Malted Barley (quality73/Minoc). It has the right ID/components and a valid coarse recipe, but the mill stores0 and only9 of10 remain in hand: generic set-down handles the click first. Six critical dispatch/recipe/output classes match the prior JAR byte-for-byte. The preserved failed run is evidence of the defect, not a passing check. The correction defers real mill targets to machine controls before generic set-down, preserving IDs, recipes, physical lever, hold timing and automatic output.

Flour bags reuse the complete existing generic placed-item payload and persistent block/entity IDs. A narrow flour-specific event/house-placement adapter handles Adventure placement and pickup without changing game mode or appliance permissions. Generic loose items retain their previous behavior. Explicit optional Boolean Opened extends schema1; old partial bags read opened, old full bags read closed; present malformed/unknown data refuses interpretation. Opened full20 bags stay opened and unstackable. Both scoop paths use one paid transition; the last portion removes the bag without returning a sack.

Canonical editable asset sources are content/flour-bags/geometry.json and palette.json; tools/generate_flour_bag_assets.py exports portable Blockbench projects, a pixel atlas, held/dropped models,20 authoritative fill appearances and matching cached collision shapes. Closed horizontal sacks have real16-pixel stack height and matching flattened top/base, with a modest visible overhang checked against adjacent objects. No invisible full-cube support or floating stack offset. Upright open sacks have hollow walls, folded rims and deep flour surfaces, and never support another bag.

## Gates

Baseline dispatch: EXPECTED FAILURE, archived. New source/assets: in progress. Focused units/world tests, full real malting/milling and twenty-portion loops, save/restart and concurrent interactions, native front/side/above/stack/after-scoop review, broader regressions, clean feature package, authorized local merge and final HEAD-bound0.1.9 JAR: NOT YET QUALIFIED.

The prior manual client was saved and closed normally; original/current test worlds are preserved. No active Minecraft runtime's class/resource outputs are modified. Use one runtime at a time (shared local HTTP port).


## Current execution ledger

- Focused state/mill/bowl units:74 tests in18 suites, no failures/errors/skips.
- Registered-world gate v4:14/14 pass (four real malt dispatch/batch/timing cases and ten bag cases). Earlier compile and air-gesture failures are retained. The passing v4 air fixture was elevated; a new ordinary-ground check and actual native air gesture remain required.
- Full units v1:4,676 tests in582 suites, no failures/errors,24 conditional skips. Evidence/full-units-v1.json records this run, not a clean release package.
- Final scoped sack/item resource validator:0 errors,0 warnings;14,221 unrelated findings suppressed by scope. Initial305 warnings were corrected with an exterior union mesh, complete display transforms, overhang-safe AO and a fitting inventory scale. No new warnings are waived.
- Native preview v1 stopped at its relative-path directory guard. V2/V3 acquired eight images then failed the first actual scoop. V3 images exposed box-like sides; the current source has fuller stepped cloth walls and an exterior mesh. Failed reports/logs remain evidence. These attempts do not qualify scooping or stacks.
- Native preview v4 now uses the normal client game-mode C2S method for its scoop, as the existing project native protocol does. It adds both side views, one-portion depth and all facing variants. Acquisition and direct pixel review remain pending. The earlier input-mapping invocation's failure is not attributed to a proven Adventure gate.
- Separate normal dedicated JVM write/read and two actual network client protocols are authored but not yet executed. They verify paid playerdata/chest/world/drop payloads, closed stacks, stranger Adventure pickup, concurrent placement/final scoop/pickup, and ground air opening.
- Broader integration, full real malting/bread timers, final native/restart/network gates, clean package and authorized local merge remain pending. No current release artifact is claimed.


World v5:14/14 pass, now including ordinary-ground air opening and actual chest serialization. This run used the previously compiled guard; it does not qualify the identity-key correction.

Native v6:30/30 original framebuffers acquired. The original Minecraft.startUseItem path now produces real client and server events, one paid flour bowl and19 remaining; all five scooped views pass this actual input. Native diagnostic fields report reachable=true, mayInteract=true, awaitingTeleport=null. The defect was not an Adventure permission denial: Entity.equals keys client/server players by the same numeric ID. WeakHashMap caused the client's claim to reserve the server's press. The press and release caches now use weak identity keys; the independent equal-ID-world test and broader guard regressions are queued. Runtime classes/resources are frozen during the subsequent world run. Direct pixel review is ongoing; dedicated restart/multiplayer and packaging/integration remain pending.


Broad v1 finishes1497/1498: all18 new bag/malt cases, the1390 main compatibility cases and both real food loops pass; one existing physical appliance recovery assertion fails its deed count. The unchanged-production focused recovery cohort then passes11/11, both actual load orders. Its diagnostic records legitimate fuel atY81.6067 beside aY90 root, outside the old five-cell floor and close to leaving its10-block search box. Ordinary random refund velocity can carry items off the outlet-edge platform. The recovery fixture now adds supported observation floor within exactly the same two chunks, with explicit chunk assertions and no new tickets; gameplay/recovery production code is unchanged. A fresh full broad run with diagnostics remains required, not waived.

Final native resource scope v6:0 errors/0 warnings. All27 declared editable/export hashes match; runtime/source atlas bytes are identical. The complete native binding is2,989 production classes and7,688 shipped resources. Baseline comparison finds17 changed classes,6 new,0 removed and all five existing flame classes unchanged.


Fresh broad v2:PASS1498/1498, BUILD SUCCESSFUL21m36. Both physical recovery orders retain exactly one original food/deed/fuel within the supported two-chunk observation fixture. Both complete bread/malt loops pass again. All18 new bag/malt cases, the1390 main compatibility cases and all other selected appliance/grain/baking/physical-load regressions pass. Earlier full-run and diagnostic results remain preserved; no recovery production code was changed to resolve the unsupported fixture observation.


Normal dedicated restart:write/read PASS for bags and the existing food/rest/partial-flour/half-pitcher fixture. Six exact placed/chest states, a three-level closed stack, real playerdata and an actual saved dropped entity are preserved; post-restart19-portion pickup/replacement and the next scoop to18 pass. Initial hidden-entity read failures are retained in the read-server log; on-disk NBT independently retained the same UUID and opened19 data. A temporary test-only entity-chunk ticket made the same live entity visible; it was removed and queried absent. No production forcing changed.

The first two-client setup refused Dev's pre-existing operator entry before changing the scene. Failed client/server reports are archived under multiplayer-attempt-1. Accidental Escape stopped Computer Use; the test server was normally stopped. On explicit user resume, the marked disposable ops list was cleared offline and fresh v2 clients/server were launched. The stale attempt-1 control report was renamed before the clients joined. Native multiplayer, clean package and local merge remain pending.


Resumed native protocol:attempt2 passed placement/open/scoop before a harness prefix collision treated pickup-scoop-race as a grain pickup. Saved guest data retained one valid opened1 bag. The QA setup now limits grain pickup rules to actual Grain IDs. Attempt3 then passed six stages, including pickup/scoop conservation, the one-winner final scoop and the64-to63-plus-open20 split; a non-atomic control-file read returned JSON null and stopped a client. Attempt4 uses atomic control writes, tolerates partial reads and aims at stable world targets across crouch/standing changes. These are QA-only corrections; all2,989 production class bytes and7,688 qualified resources remain unchanged. No multiplayer completion is claimed until all27 stages and both client reports pass.


Native multiplayer v4:PASS27/27, both client reports PASS,54 original framebuffer hashes verified. All requested Adventure/opening/stack/race/grain cases and actual native survival-completion malt insertion, focused held milling and one automatic quality73 grits bag pass. Selected original frames directly reviewed; findings in evidence/native-multiplayer/review.json. Both clients and server normally stopped. No production changes followed the2,989-class/7,688-resource binding; final clean units/package and authorized local integration remain pending.


Clean feature build at49aa502b:PASS `clean build verifyDeployableJar artifactIdentity`,12m44. Full units4,676/582,zero failures/errors,23 conditional skips. Independent binary audit PASS for0.1.9/current clean feature HEAD, both dependency JARs, every2,989 qualified class and7,688 qualified resources, and development-fixture exclusion. Final target recheck/local no-ff merge and final HEAD-bound build are the remaining integration steps; their actual final record belongs in the generated delivery receipt, not a guessed source hash.
