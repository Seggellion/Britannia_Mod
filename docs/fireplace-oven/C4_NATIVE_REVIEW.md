# Corrective native review, 2026-10-26

Current corrective results: **C0–C5 complete within the recorded qualified scope**. See [C5_HANDOFF.md](C5_HANDOFF.md) and [CORRECTIVE_ACCEPTANCE.md](CORRECTIVE_ACCEPTANCE.md). The checkpoint and one-block-shaft statements below remain historical; new placement uses geometry3. All qualification clients and the disposable dedicated server saved and exited normally. No push/deployment/live-world/version change.

The 58-image gallery `run/appliance-boundary-native/screenshots/appliance-corrective2-20261027T002054Z-28a101ed` completed at 1920×1080 on runtime `23ff2f5d`. All images were inspected through five labeled contact sheets; the sandstone empty hearth, live levels 1/5/10, empty oven floor, cake and pot images were also inspected individually at full resolution. Reduced sheets are in `build/appliance-corrective-native-review/boundary-variants`.

Both materials render with distinct appliance-specific masonry. The sandstone retains its warm fitted-brick character. Each oven has a visibly independent, quiet baking floor; real cake and flower-pot blocks fit while the lower fire remains below the floor. Both fireplace hearths project in front of the jambs. All four outlets are open and straight, and their observed smoke increases from intermittent level 1 to sustained level 10. No missing textures or obvious cell-edge holes were observed in these north-facing views. This establishes these cameras only, not all-facing wall or exposed upslope acceptance.

The discovery gallery showed excessively regular coal nuggets that resembled small cylinders. A subsequent renderer refinement uses broader, flattened, irregular facets and interrupted hot patches. The actual emitter probe passes all 44 cases after that refinement; its native appearance and loop recordings still require a new runtime. The immutable 58-image gallery deliberately retains the discovery appearance.

The fixture roots are `(15,108,15)`, `(31,108,15)`, `(47,108,15)` and `(63,108,15)`. Body and shaft fragments cross horizontal chunk corners and the Y=112 section boundary. All-facing views and the dedicated wall matrix remain separate checks. Cleared-content images can contain normal dropped pot entities; the initial empty-floor frames are the clean floor evidence.

## Actual client controls

`run/appliance-boundary-native/appliance-wire-947c1ca2-f6eb-4373-bded-c2c6ec321fdb.json` verified 14 native client uses: deed, tinder, ignition, nine live stokes, shifted-empty-hand extinction and reignition. Server acknowledgements confirmed levels 1 through 10 and exact item/durability consumption. It failed before the fifteenth use because the fixture armed an iron axe, which existing `RestrictedEquipmentControl` removes every player tick. The fixture now equips the normal project two-handed axe. Full sequence/removal remains pending rerun; this failed run is not reported as a full pass.

The older-scene deed consumption assertion was isolated successfully: the fresh scene consumed its single deed and produced an empty client hand. Old dropped-item pickups had refilled the selected slot in the earlier scene.

## Corrected automated lifecycle and performance

- `build-appliance-corrective-lifecycle-write.log` and `build-appliance-corrective-lifecycle-read.log`: both separate JVMs passed their required GameTest. All four geometry-3 variants retained 4,321 paused current-unit ticks plus two queued tinder; a different current owner resumed fuel, consumed 37 exact ticks and restored original states/recognized roof payloads without repeated payouts.
- The write invocation also ran 84 common appliance JUnit tests, with zero failures, errors or skips. The previously reported 94-test set includes additional client/pure checks and must not be confused with this narrower invocation.
- `build-appliance-corrective-performance.log`: required 100-loaded/25-lit scene passed. JSON: `run/appliance-corrective-performance/world/appliance-performance-a608a20f-a0fd-423d-8c62-a6debf12f856.json`. It measured 7,850 owned cells, a 1,744,386-byte journal increase, placement p95 33.8506 ms, explicit revalidation p95 0.1158 ms/max 718 actual block-state reads, and whole-level active p95 14.5073 ms over 300 ticks. An embedded connection observed zero owned state/BE updates during the steady active phase; ignition/extinction produced positive updates. This elevated short-column scene excludes generation/setup and establishes neither client graphics capacity nor isolated appliance CPU/bandwidth.
- Material preparation verified all 26 outputs unchanged. Corrected geometry generation verified unchanged outputs and equal two-block upper/lower widths. The refined actual renderer emitter probe passed 44 bounded, active-only glow and UV cases using recording consumers, not a native renderer.

Remaining native work: supported-axe wire completion, refined coal/loop recordings, all-facing wall/free boundary views, exposed roof joins, multiple-chimney particle settings/cost, dedicated late join/exterior observer, legacy removal and final package reconciliation.

## Continuation results on 5916270e

The supported-axe wire rerun `appliance-wire-485ecf2b-14f2-4465-a7c4-9a86e8cda12e.json` passes all fifteen client uses and reports zero restoration differences across its 390-cell sample.

`appliance-corrective3-20261027T004240Z-ec07f709` completed all 96 native 1920×1080 images. All eight contact sheets were inspected. Every variant/facing includes freestanding, retained-wall outside/inside, owner removal, original fixture restoration and replacement views. Metadata checks confirm twenty authored wall cells unchanged, positive retained contact counts and zero owned wall contacts. No cell/section holes or missing materials were observed. Some west-facing inside views are partly occluded by the existing sloped roof; the other views and retained-cell checks establish their narrower claims. This is sampled corner/section visibility, not arbitrary-distance or every-frustum-transition coverage.

`appliance-corrective4-20261027T005420Z-a1e7b5dc` completed twelve native roof views, all inspected in a contact sheet; all four exposed upslope views and the slate inside/outside were also inspected individually. Cedar, thatch, tile and slate show the masonry meeting the stepped roof profile without visible sky holes in the exposed joins. The initial attempt `...005219Z-76f6042c` stopped before capture because the world clock had reached dusk. Daylight was reset before the successful attempt; the fixture now resets day/weather for each roof family.

The first final-loop attempt crashed before creating frames: `crash-2026-10-26_18.07.42-client.txt` identifies `NativeImage.read(byte[])` exhausting LWJGL's small native stack while decoding the retained animated PNG strip. The recorder now uses an explicitly allocated/freed native byte buffer. This is a qualification-tool correction; the production renderer and saved galleries are unchanged. Native loop evidence remains open until the retry completes. The particle sampler gains explicit all/decreased/minimal fixture runs with restoration of the prior particle option after each sample.

## Final corrective qualification, runtime 46206daa

Both materials/kinds have mapped generated masonry, quiet baking floors and equal two-block oven openings; fireplaces have real half-block projecting hearths. New shafts are physical1.5-square with negative quarter-block bounds, retained approved wall contacts and exact composites. Legacy membership stays unchanged until owner removal/replacement.

All96 native facing/wall/boundary views and12 exposed roof/interior/exterior joins were reviewed. All320 native loop frames were inspected in order: actual fireplace band4 spans329ticks and oven10 spans347ticks, with64 distinct source frames in each resolved strip. All/Decreased/Minimal samples passed bounded production counters. The same live dedicated fireplace has native1→5→10 stoking images; the independent15-action client packet sequence passes.

Actual owner removal restored all four legacy installations, followed by validated geometry3 replacement and a real DedicatedServer stop/new-JVM restart. Four UUIDs/memberships, nine queued tinder each and paused5917/5935/5932/5908ticks were preserved exactly. A separate fresh guest identity joined after owner departure and observed all four sustained exterior plumes; server root/terminal identities match. This is spectator observation, not guest-use qualification.

Full normal build at5916270e:4,577tests,0failures/errors,23skips. Qualified package at46206daa:37,414,366bytes, SHA256998b04c03bfe98e5df7eccc13e44aedc2093f42b4bd62b31df32fa1d09bebd3f; production sources/resources unchanged. Evidence summaries are in evidence/corrective-final/. The final handoff distinguishes automated/native claims and retains the tight-villa refusal, partly occluded west interior views, sampled boundary coverage, whole-scene performance scope and ordered-frame rather than continuous-playback review. Cooking remains deferred.
