# UltimaCraft Patch 19 integration

The local integration packages version 0.1.9. The approved visual and gameplay baseline is `f65280b0f6c3b11b568326ddb638bc7a2de5227a`, SHA-256 `1d85c4887f30d56397405f31530504f2f37712cc1c40d4542e133021c7962934`. The completed canonical feature line ends at `63b6b35c` and the GitHub base is `0efa39ea`. The local merge `4e56c7a2` combines these lines. Published feature commits retain the source author, message and parent structure, with an Original-commit trailer. Original local evidence remains archived separately.

| Feature | Original source | Integrated sources and verification |
| --- | --- | --- |
| Starfarer's Medallion | `origin/medallion`, `4a0feb03`, `df170a4f` | Item registration, wearable layer and item resources. Medallion contract and server tests. |
| Fireplaces and ovens | `deb9ed75`, `aed1d849`, `1e025065`, `1ce9bdd1`, `af9205b3` | Four masonry variants, deeds, ownership, heat, fuel, re-deeding, content recovery, vault and chimney geometry. Appliance and baking tests. |
| Grain processing and food | `bd6ec4ac`, `29690ad4`, `6a5df99e`, `0a67657e` | Milling, malting, baking, flour bags, malt grits and shallow stacks. Grain, baking and flour tests. |
| Emptying filled preparation bowls | `3ea0275e`, `f7aacbf4` | Server-side hold, delivery and cancellation handling. Bowl and hand recipe tests. |
| Cannon | `316ffef5`, `9dd98c24`, `4d6c4904`, `7356f3a5`, `111208ea`, `7b84af16` | Cannon and pile registries, carriage correction, powder, ammunition, loading, aiming, firing, ballistics, tree impacts, recovery and economy. C01-R1 through C08 checks. |
| Palms | `534dd0c8` through `91231004` | Thirty registrations, persistent planting and exact block claims, staged growth, felling, pickup and replanting. Coconut attachments, harvest, splitting and consumption. Palm and mixed-ownership tests. |
| Establishment rewards | `534dd0c8` | The original planter receives one Fame and one Karma per eligible new establishment. Historical recorder entries stay outside the queue. Reward policy fixtures exercise retries and offline planter identity. |
| Palm outlines and regressions | `0e05917f`, `15b347bd` | Bismarckia, Foxtail, Royal and Spindle use exact outline unions. The appliance, palm fixture and overdue scheduler corrections are part of the combined suite. |
| Chest and barrel replenishment | `25cf7d20` | Loaded-chunk checks prevent background replenishment from forcing remote chunks. Connected travel, physical replenishment, unload and return checks. |
| Asset recovery | `41df7b91` through `f65280b0` | Model, texture, atlas, blockstate and validator repairs. Existing art, 21 new textures and 12 recovered appearances. Native client and resource validation. |
| Quest and service integration | `0efa39ea`, `b3fc96cb`, `63b6b35c` | Existing server heartbeat, signed service configuration and completed Quest V2 integration including journal, skill, Rowan, kill and escort handling. Contract and persistence tests. |

## Palm roster

All 30 entries are implemented and locally approved. Four retain their existing appearance. The remaining 26 carry the selected refinements. The roster is closed.

| Species | Planting item | Disposition |
| --- | --- | --- |
| Adonidia Palm | `britannia_mod:adonidia_palm_sapling` | Retained |
| Areca Palm | `britannia_mod:areca_palm_sapling` | Selected |
| Bismarckia Palm | `britannia_mod:bismarckia_palm_sapling` | Selected |
| California Fan Palm | `britannia_mod:california_fan_palm_sapling` | Selected |
| Canary Island Date Palm | `britannia_mod:canary_island_date_palm_sapling` | Selected |
| Chinese Fan Palm | `britannia_mod:chinese_fan_palm_sapling` | Selected |
| Coconut Palm | `britannia_mod:coconut_palm_sapling` | Selected |
| Dwarf Palmetto | `britannia_mod:dwarf_palmetto_sapling` | Selected |
| Fishtail Palm | `britannia_mod:fishtail_palm_sapling` | Selected |
| Florida Thatch Palm | `britannia_mod:florida_thatch_palm_sapling` | Selected |
| Foxtail Palm | `britannia_mod:foxtail_palm_sapling` | Selected |
| King Alexander Palm | `britannia_mod:king_alexander_palm_sapling` | Selected |
| Lady Palm | `britannia_mod:lady_palm_sapling` | Selected |
| Mediterranean Fan Palm | `britannia_mod:mediterranean_fan_palm_sapling` | Selected |
| Medjool Palm | `britannia_mod:medjool_palm_offshoot` | Selected |
| Mexican Fan Palm | `britannia_mod:mexican_fan_palm_sapling` | Retained |
| Montgomery Palm | `britannia_mod:montgomery_palm_sapling` | Retained |
| Needle Palm | `britannia_mod:needle_palm_sapling` | Selected |
| Paurotis Palm | `britannia_mod:paurotis_palm_sapling` | Selected |
| Pindo Palm | `britannia_mod:pindo_palm_sapling` | Selected |
| Queen Palm | `britannia_mod:queen_palm_sapling` | Selected |
| Queen Sago Palm | `britannia_mod:queen_sago_palm_sapling` | Selected |
| Roebelenii Palm | `britannia_mod:roebelenii_palm_sapling` | Selected |
| Royal Palm | `britannia_mod:royal_palm_sapling` | Selected |
| Sabal Palm | `britannia_mod:sabal_palm_sapling` | Selected |
| Saw Palmetto | `britannia_mod:saw_palmetto_sapling` | Selected |
| Solitaire Palm | `britannia_mod:solitaire_palm_sapling` | Retained |
| Spindle Palm | `britannia_mod:spindle_palm_sapling` | Selected |
| Sylvester Date Palm | `britannia_mod:sylvester_date_palm_sapling` | Selected |
| Windmill Palm | `britannia_mod:windmill_palm_sapling` | Selected |

## Packaging and art disposition

The production models and textures are tracked under `src/main/resources`. A clean build needs the repository's Gradle wrapper, Java 21 and the normal NeoForge dependencies. Use `./gradlew clean build verifyDeployableJar artifactIdentity` from the root. The bundled artifact is `build/libs/britannia_mod-0.1.9-all.jar`. Run `python tools/validate_resources.py` and `python -m unittest discover -s tools -p test_validate_resources.py` for the resource checks. The fixture sources under `src/gametest/palm` use disposable historical saves and the private loopback reward endpoint.

The 230 shared-sign items have a [separate illustration backlog](SHARED_SIGN_ARTWORK.md). The 18 new inventory icons and three merchant emblems remain available for owner review. The original labels and the horse emblem use existing project artwork. The asset validator accepts paired faces with opposite winding and signed UTF-8. Same-facing overlaps, display sizing and ambient-occlusion warnings remain visible.

The local draft series after the completed quest integration stays on the recovery branch. Deployment, release publication and expansion have separate milestones.
