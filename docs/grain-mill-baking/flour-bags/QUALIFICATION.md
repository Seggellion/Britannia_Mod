# Flour sacks and Malted Barley Grits — Patch 19 / 0.1.9

Current closed-sack geometry and stacking: [shallow three-layer correction](shallow-stacks/QUALIFICATION.md). That contract supersedes the full-height closed models qualified below; those earlier results remain historical.

**Feature qualification complete.** [Execution ledger](STATUS.md), [owner request](REQUEST.md), [native review](evidence/native/review.json). All functional/native/world/restart/network and clean feature packaging gates pass. The final local integration and merged-HEAD artifact are verified separately in the target worktree's generated `build/reports/flour-bags-delivery.json`. Earlier project deliveries remain historical.

## Demonstrated defects and correction

The survival malting completion factory produces the correct `malted_barley` ItemStack and preserves quality/provenance. Its coarse ten-item recipe already exists. Actual `ServerPlayerGameMode.useItemOn` instead reached generic Grabby set-down at HIGHEST priority:10 held malt became9 held,0 stored in the mill. Six dispatch/recipe/output classes matched the prior af9205b3 JAR. Generic set-down now defers actual mill targets to their own controls. The persistent `grist_bag` ID remains; its name/guidance is **Bag of Malted Barley Grits**. Fine malt and raw-barley substitution remain refused by the established recipes.

Native integrated-client testing exposed another actual refusal. `Entity.equals` compares numeric entity IDs; integrated client/server player objects share that ID. The bowl press caches used `WeakHashMap`, so the client's claim reserved the server's press. The caches now use weak object-identity keys. Native v6 restores the original `Minecraft.startUseItem` path and records both client/server events, one flour bowl and19 remaining. Permissions/reach are valid and no teleport acknowledgement is pending. One physical press remains reserved until release; equal-ID logical actors no longer claim/release each other's gestures.

## Paid states and controls

| Gesture | Result |
|---|---|
| Held flour bag, use on a valid block | Place one paid bag in its current state |
| Placed closed bag, normal empty-hand use | Open permanently; keep20 portions |
| Placed opened bag, normal empty-hand use | Inspect remaining portions |
| Placed bag, sneak-empty-hand use | Return the exact complete ItemStack |
| Held closed bag, sneak-use while aiming into air | Open one;64 becomes63 closed plus one opened20 if it can be delivered |
| Empty bowl on an opened placed bag | One flour bowl; one paid portion removed |
| Existing hand recipe with an opened bag and empty bowl | Same authoritative one-portion transition |

These bag gestures work in Adventure outside houses without deeds, axes or admin rights. Loaded support, occupied space, border, real overhang/collision, reach and appliance claims still apply. The house exception authorizes only the exact staged flour-host object/event; ordinary construction and appliance protection retain their existing checks.

Closed full bags retain inventory stacking and support a bag above. Opened bags, including full20, are inventory-unstackable, upright and never support another bag. Remove upper sacks before opening/picking up a supporting sack. Adjacent-face placement cannot bypass the support rule. Full inventories and replays refuse without partial payment. External loss claims the paid opaque payload once into saved recovery, retaining canceled drops for retry. A legacy multi-count world payload refuses opening and can be recovered without rebuilding its data.

| Conversion | Quantity |
|---|---|
| Fine milling |10 same-grain sheaves →1 closed flour bag |
| Flour bag |20 paid bowl portions |
| Preparation and successful baking |20 portions →20 dough balls →20 loaves |
| Water pitcher |2 full bowl equivalents; one mix leaves1, the next0 |
| Coarse Malted Barley |10 Malted Barley +100 active milling ticks →1 Bag of Malted Barley Grits |

The existing six-tick hold recognition, physical lever/screen, active-only animation, automatic bag dispensing, resting/baking timers and container returns remain. No beer brewing is added.

## Persistence and assets

Optional schema1 `Opened` is independent of `Portions`. Old partial bags infer opened and keep their exact counter; old full bags without it infer closed. Present state remains authoritative. Unknown schema, malformed fields, closed partials and stacked open payloads refuse interpretation. Reading/pickup/replacement never reseals/refills or normalizes evidence. IDs and complete saved ItemStack components remain intact. Opened bags are excluded from ID/count-only trades that would lose this state.

Original editable sources: `content/flour-bags/geometry.json`, `palette.json`, two portable embedded-texture `.bbmodel` files and the64x64 pixel atlas. `tools/generate_flour_bag_assets.py` exports21 real vanilla meshes, six item forms and identical cached world volumes. Its exterior-union export removes interior/coincident faces. References guide silhouette/color; their pixels are never billboard textures. Dark brown cloth has modest creases/highlights, pale cream flour, and no logos/labels. Existing item names/tooltips identify flour types.

Closed sacks are horizontally elongated with true16-pixel top/base contact, a closed gathered end and checked overhang. Open sacks have bulging sides, a hollow folded rim and20 authoritative flour heights. Native v6 records30 unchanged framebuffers: front, both sides, rear and above at closed20/open20/open19/open1, a three-sack closed stack and other facings. Five opened19 views each follow a real native input/C2S scoop. All30 were directly reviewed in labeled original-pixel crop sheets, with full-frame key views additionally inspected. [The review](evidence/native/review.json) records findings and unchanged original hashes. World lighting is normal packed lighting; there is no packaged-retail-launcher or multiplayer claim from this singleplayer review.

## Actual checks so far

| Gate | Actual result |
|---|---|
| Expected-red malt dispatch | Reproduced; preserved failure |
| Focused units |74 tests /18 suites,0 failures/errors/skips |
| Earlier full units before identity-key correction |4,676 tests /582 suites,0 failures/errors,24 conditional skips; historical run |
| Clean feature full units |4,676 tests /582 suites,0 failures/errors,23 conditional skips |
| Focused world v5 |14/14, including ordinary-ground opening and actual chest NBT |
| Expanded broad world v1 |1,497/1,498; unsupported refund observation platform diagnosed and retained as a failed attempt |
| Fresh broad world v2 |1,498/1,498; both physical recovery load orders and complete food loops pass |
| Real bread loop | PASS:10 sheaves →1 bag →20 flour →20 dough →20 golden loaves;20 bowls and10 empty pitchers retained |
| Real malt loop | PASS:10 barley/water bowls,6,000 rest ticks,1,200 drying ticks, actual malt insertion,100 active mill ticks,1 grits bag,10 returned bowls |
| Native models and integrated scooping |30 frames acquired and reviewed; PASS for the stated scope |
| Final scoped bag resources |0 errors,0 warnings;14,221 unrelated findings suppressed |
| Editable source/export hashes |27 declared exports match; source/runtime atlas identical |
| Production delta |17 changed classes,6 added,0 removed; all five existing flame classes unchanged |
| Normal dedicated JVM restart | PASS: bag/player/chest/drop payloads and post-restart pickup/replacement/scoop; existing food/rest/water restart passes |
| Two native clients | PASS27/27 stages, both client reports PASS;54 original frames, including native malt insertion/held milling/automatic grits |
| Clean feature package | PASS at49aa502b: clean0.1.9, exact2,989 native classes/7,688 resources, dependencies bundled, QA excluded |
| Authorized local merge / final HEAD artifact | Final result, ancestry, version, SHA256 and units in generated target `build/reports/flour-bags-delivery.json` |

The frozen native manifest binds all2,989 production classes and7,688 shipped resources. JSON uses canonical content, text uses LF and images/binary use exact bytes. The package audit requires this binding,0.1.9, clean embedded current HEAD/branch, both bundled dependencies and no development fixtures. The real final JAR will be built from integrated local `patch-19`; its self-referential artifact hash is recorded outside tracked source in the final generated delivery receipt. Patch18 is never an integration target; no remote push or deployment is requested.


The normal restart drop probe requires its entity section to be tracked/ticking, beyond loading its block chunk. The initial read could not see the hidden entity. Independent region NBT retained the exact UUID and opened19 payload; a temporary fixture-only ticket made that same live entity visible, then the complete read passed. The ticket was removed and queried absent. See `evidence/dedicated-restart/review.json` and `evidence/restart-entity-on-disk.json`. No production forcing was added.


Clean feature source: `49aa502b29d85dbb9ccc0769a8df6f5b8bf01909`. [Feature package audit](evidence/feature-package.json), [clean units](evidence/feature-clean-units.json) and [complete clean build log](evidence/feature-clean-build.txt.gz) retain the actual result. The deployable feature JAR is38,352,284 bytes and carries clean source provenance. It is historical after final integration; the final delivery uses the real rebuilt `patch-19` HEAD artifact. Documentation/evidence commits after this source change no production bytes or resources.
