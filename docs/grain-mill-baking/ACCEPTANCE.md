# Patch 19 grain mill and baking acceptance

Current execution checkpoint: M0–M2 complete; M3 native review and M4 native processing review in progress. M4 backend and separate-process persistence gates pass. No final feature package, integration merge, native Minecraft pass or M0–M8 completion is claimed. The detailed chronological ledger and exact commands are in `IMPLEMENTATION_STATUS.md`; the owner-controlled requirements are in `PROJECT_PLAYBOOK.md`.

| Check | Actual evidence at this checkpoint | Remaining work |
|---|---|---|
| A01 six grains / one successful sheaf | M1: 9 units and 5 required world tests pass; repeated with M2 and first M3 world selection | Broad final regression |
| A02 stable identities / legacy compatibility | Custom-soil `CropId=wheat` distinguishes Britannia Wheat within `minecraft:wheat`; M2 component/legacy world checks pass | New oven content and final historical-save loops |
| A03 18-cell deed and axe lifecycle | M3 corrected candidate: 40 units and 13 world tests pass, including all facings, veto, authorization, replay, canceled refunds, saved identities and copied-member refusal | Native gestures |
| A04 supplied model, fill, lever, motion | Blockbench export/bounds/collision pass; first native view shows model/atlas and attached lever but rejects live view updates; packet and finite-section corrections pass server checks | Corrected native fill/light/culling review awaits desktop unlock; M4 job/paused/late-tracker animation |
| A05 exact ten-input recipes | M4: all13 registered recipes and live paid processing pass; 47 units and 19 required world tests | Native activation/work and final full survival loops |
| A06 99/100 work and escrow | M4: actual scheduled99/100, immutable recipe reload, busy lock, two-authority collectors, refunds, physical partial chunk-load orders and separate Java write/read phases pass | Actual two-client race and native work/late-tracker |
| A07 20 flour portions / 20 loaves | M2 split 64 full bags, twenty-scoop depletion and opaque save/load checks pass | Survival gesture, twenty dough and twenty completed loaves |
| A08 pitcher 2→1→0 and bowl returns | M2 legacy precedence, numeric units, all refill paths, juice refusal and nonempty placement refusal pass | Both paid dough-water routes and exact returned bowls |
| A09 shared preparation / hold guard | Existing preparation baseline passes; flour bowl class and planning exist | Connect flour/soaking to shared dispatcher and 60-tick emptying guard |
| A10 rest 5,999/6,000 and storage | Validated immutable deadline data schema exists | Shared Overworld clock, live creation, unloaded/logout/restart/dimension checks |
| A11 eight bread appearances / edibility | Required schedule retained in controlling plan | 3D loaf, exposure, stages, food and native agreement |
| A12 shared one-item oven cavity | Existing oven geometry and stable identities retained | One paid content block/entity, heat/ownership/extraction and old cake/pot regressions |
| A13 complete malting/grist | Separate malt/grist/soaking identities and validated timer fields exist | Paid soak, rest, 1,199/1,200 drying, original bowl return and ten-malt grist loop |
| A14 full loops / actual multiplayer | Headless player transactions exercise existing/new refusal paths | Both full loops and actual two-client races/restart |
| A15 dedicated / lighting / bounded work | GameTest dedicated process loads and uses new common mill types; idle has no recurring tick | Native renderer/culling, real dedicated clients, processing/oven work and packet measurements |
| A16 ordinary help and feedback | New portions/pitcher tooltips; translated mill control/refusal messages | `/baking help`, full live-path instructions and native review |
| A17 integration/package | M0 baseline, M1/M2 focused gates, first M3 units/world and scoped resources pass | Required broader gates, clean provenance package, final authorized local `patch-19` merge and final-HEAD artifact |

The confirmed conversion remains **10 sheaves → one 20-portion flour bag → 20 flour bowls → 20 dough balls → 20 loaves**, assuming successful preparation and baking. A full pitcher supplies exactly two bowl equivalents; the two routes return two bowls or one bowl plus the retained 2→1→0 pitcher respectively. Each soaked barley bowl owns its original paid water bowl until one malt and one empty bowl are extracted. These are requirements, not claims that the unimplemented loops currently run.
