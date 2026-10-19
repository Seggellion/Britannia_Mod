# Quest Platform v2 NeoForge supported-capability matrix

This is NeoForge's M16 record. Its producer baseline is the Rails `release/public` matrix at commit `474218b8`, path `docs/quest-engine/quest_platform_m16_consumer_matrix.json`, produced by `questv2-m16-126b`. The adjacent `QUEST_PLATFORM_V2_NEOFORGE_CAPABILITY_MATRIX.json` is the machine-readable form checked by `QuestV2CapabilityMatrixTest`.

Allowed NeoForge marks are `supported-v1`, `supported-v2`, `unsupported`, and `blocked`. A blocked row names its repository-evidence gap. A candidate test in source is not passing runtime evidence. Every live cell is deliberately `unrun, blocking`: only `questv2-m16-208` and `questv2-m16-209` may run live acceptance. A supported mark is based on feature-specific unit and GameTest evidence, not that unrun live gate.

## Evidence keys

| Key | Existing test reference |
| --- | --- |
| U1 | `QuestPlatformContractV2Revision2FixturesTest#everyManifestEntryMatchesTheMirroredBytes` |
| U2 | `QuestV2ProtocolTest#requirementsAcceptOnlyActiveWithObjectivesOrTerminalWithoutObjectives` |
| U3 | `QuestV2ProtocolTest#revisionTwoAcceptedRunAndOptionalGroupRemainRenderable` |
| U4 | `QuestV2LoaderTest#appliedAnswerReadsRequirementsThenJournalAndRelaysTerminalNoticeExactlyOnce` |
| U5 | `QuestV2ProtocolTest#terminalNoticeMustMatchItsRequirementsEnvelope` |
| U6 | `QuestV2ProtocolTest#contractIntegerFieldsAcceptTheirBoundariesAndRejectOverflow` |
| U7 | `QuestV2ProtocolTest#requirementsEnforceOnlyTheSettledObjectiveDomainsAndReferenceNullability` |
| U8 | `QuestV2ObservationsTest#releasedRequirementsSubscribeOnlyToOpenActionAndReferenceKey` |
| U9 | `QuestV2HandinLoopbackTest#preparationAndEveryRecoveryColumnSurviveLedgerReloadAndLoopback` |
| U10 | `QuestV2DeliveryDiscoveryTest#respawnReissuesListingAndAppliesReplacementRewardExactlyOnce` |
| U11 | `QuestV2ProtocolTest#deliverRecipientKeyAcceptsCanonicalCaseVariantsAndRetainsLowercase` |
| U12 | `QuestV2LoaderTest#unlockedChoiceIsDurablyQueuedAndLockedChoiceIsNeverSent` |
| U13 | `QuestV2ObservationsTest#onlyCorrelatedTerminalEnvelopesRetireObservations` |
| U14 | `QuestV2HandinLoopbackTest#shortfallPreservesPrepareIdentityAndResultResendsAreByteIdentical` |
| U15 | `QuestV2ProtocolTest#releasedObjectiveCombinationsParseAndAtMostIsRefusedForEveryObjectiveType` |
| U16 | `QuestV2ProtocolTest#allAnyAndSequenceGroupsRemainRenderableWithTheirExactComposition` |
| U17 | `QuestV2ProtocolTest#singleTokenAcyclicRunProgressionKeepsOneRunIdentityAcrossDistinctNodes` |
| U18 | `QuestV2ProtocolTest#failureTerminalOutcomeParsesWithItsMatchingNotice` |
| G1 | `QuestV2ConsumerGameTests#releasedFixturesCoverStaleReplayRevocationTwoPlayersChoicesRequirementsAndTerminalRemoval` (`quest_v2_loopback_matrix`) |
| G2 | `QuestV2ConsumerGameTests#rewardedRunRecoversRemovedBeforeResultThenGainsSkillChoosesAndNotifiesClient` (`quest_v2_rewarded_removal_recovery`) |
| G3 | `QuestV2ConsumerGameTests#actionRetryAndObservedDeliverShortfallThenLostResultUseExistingLedgers` (`quest_v2_gameplay_loopback`) |
| G4 | `QuestV2ConsumerGameTests#selectionIsObservedScopedExpiresAndRecomputesAfterRefresh` (`quest_v2_selection_authority`) |
| G5 | `QuestV2ConsumerGameTests#anySiblingCarrotsSelectableWithoutPreparingWheat` (`quest_v2_selection_carrots`) |
| G6 | `QuestV2ConsumerGameTests#identicalItemsSecondObjectiveSelectableWithoutPreparingFirst` (`quest_v2_selection_identical`) |

## Unrun GameTest candidates

Task `questv2-m16-134` adds the following source candidates. None has compiled or executed through the required gates in this session. The harness rejects Git ownership under the sandbox account; direct Gradle commands cannot download the wrapper distribution because network access is denied. All five rows retain their blocked marks and all live cells remain `unrun, blocking`. No staging procedure is claimed for these candidates. Their batches and negative controls must execute, and the final-commit gate must report `All 1405 required tests passed`, before these five candidates can support promotion.

| Blocked row | Candidate (not passing evidence) | Required batch |
| --- | --- | --- |
| C02 | `QuestV2MatrixCoverageGameTests#exactlyActionClosesAtQuantityAndCannotOvershoot` | `quest_v2_matrix_c02_exactly` |
| C03 | `QuestV2MatrixCoverageGameTests#atLeastDeliverConsumesOnlyQuantityAndRetriesSavedResult` | `quest_v2_matrix_c03_at_least` |
| Chain | `QuestV2MatrixCoverageGameTests#chainEntersTwoNonterminalNodesAndRewardsSuccessOnce` | `quest_v2_matrix_chain` |
| terminal:failure:1 | `QuestV2MatrixCoverageGameTests#failureChooseRelaysVerbatimNoticeOnceWithoutQuestReward` | `quest_v2_matrix_failure` |
| group:sequence:1 | `QuestV2MatrixCoverageGameTests#sequenceOpensChildrenInOrderAndUnlocksOnlyAfterLast` | `quest_v2_matrix_sequence` |

## D-0077 enabled tokens

| Token | Rails mark | NeoForge mark | Unit | GameTest | Live |
| --- | --- | --- | --- | --- | --- |
| `schema:1` | supported-v2 | supported-v2 | U1 | G1 | unrun, blocking |
| `contract:2` | supported-v2 | supported-v2 | U2 | G1 | unrun, blocking |
| `graph:single_token:1` | supported-v2 | supported-v2 | U17 | G2 | unrun, blocking |
| `graph:acyclic:1` | supported-v2 | supported-v2 | U17 | G2 | unrun, blocking |
| `terminal:success:1` | supported-v2 | supported-v2 | U4 | G2 | unrun, blocking |
| `terminal:failure:1` | supported-v2 | blocked | U18 | unrun, blocking | unrun, blocking |
| `group:all:1` | supported-v2 | supported-v2 | U16 | G6 | unrun, blocking |
| `group:any:1` | supported-v2 | supported-v2 | U16 | G5 | unrun, blocking |
| `group:sequence:1` | supported-v2 | blocked | U16 | unrun, blocking | unrun, blocking |
| `quantity:target_set:1` | supported-v2 | supported-v2 | U6 | G3 | unrun, blocking |
| `comparator:at_least:1` | supported-v2 | supported-v2 | U15 | G3 | unrun, blocking |
| `comparator:exactly:1` | supported-v2 | supported-v2 | U15 | G2 | unrun, blocking |
| `comparator:at_most:1` | supported-v2 | unsupported | U15 | unrun, blocking | unrun, blocking |
| `progress:event_count:1` | supported-v2 | supported-v2 | U8 | G3 | unrun, blocking |
| `progress:current_possession:1` | supported-v2 | supported-v2 | U15 | G2 | unrun, blocking |
| `progress:consumption:1` | supported-v2 | supported-v2 | U9 | G3 | unrun, blocking |
| `objective:action:1` | supported-v2 | supported-v2 | U8 | G3 | unrun, blocking |
| `objective:skill_attainment:1` | supported-v2 | supported-v2 | U15 | G2 | unrun, blocking |
| `reference:action:1` | supported-v2 | supported-v2 | U8 | G3 | unrun, blocking |
| `reference:skill:1` | supported-v2 | supported-v2 | U15 | G2 | unrun, blocking |
| `reward:item:1` | supported-v2 | supported-v2 | U10 | G2 | unrun, blocking |
| `objective:deliver:1` | supported-v2 | supported-v2 | U9 | G3 | unrun, blocking |
| `reference:item:1` | supported-v2 | supported-v2 | U9 | G3 | unrun, blocking |
| `reference:npc:1` | supported-v2 | supported-v2 | U11 | G4 | unrun, blocking |

The token matrix describes parser/runtime capability. It does not make every Cartesian objective combination publishable. D-0115 and D-0117 restrict the M16 combinations below. In particular, `skill_attainment/current_possession/at_least` needs no observation: Rails evaluates its own skill state after the existing skill endpoint receives the gain.

Rails 126b marks all 24 tokens `supported-v2`; the Rails column retains every producer mark even where NeoForge differs. NeoForge marks `comparator:at_most:1` `unsupported`: `QuestV2Protocol.parseRequirements` refuses `at_most` for action, deliver, and skill attainment (lines 60-67), and every Rails combination using it is `refused-at-publication`. U15 proves all three refusals. Rails also marks `group:sequence:1` `supported-v2`; NeoForge blocks that token because its new sequence GameTest has not run in a recorded gate. Rails marks `terminal:failure:1` `supported-v2` while NeoForge keeps it blocked because its new failure-terminal GameTest has not run in a recorded gate; no supported runbook procedure requires one.

U17 keeps one `run_public_id` while a later revision presents a distinct `current_position.node_public_id`. G2 runs one run with one current position; after action, deliver and skill completion, `handleQuestV2Choose` moves that run forward from its current node into its terminal success node. Its loopback serves a `node_reward` delivery and, at terminal, the `quest_reward` delivery, and the test asserts that each applies once with permanent proof. This supports the single-token forward move used by C01, C04, and C05; it does not support a Chain representative.

## Playbook families

The family names come from `context/projects/quest-v2/ULTIMACRAFT_QUEST_PLATFORM_PLAYBOOK.md` line 426. Unsupported means there is no M16 v2 observation/test for a representative, not that the historical v1 content is removed.

| Family | Producer source | NeoForge mark | Unit | GameTest | Reason / live |
| --- | --- | --- | --- | --- | --- |
| Slay | No Rails 126b row; playbook family list, context/projects/quest-v2/ULTIMACRAFT_QUEST_PLATFORM_PLAYBOOK.md line 426 | unsupported | — | — | D-0117 defers kill observations to `questv2-m17-205`; unrun, blocking |
| Possession | No Rails 126b row; playbook family list, context/projects/quest-v2/ULTIMACRAFT_QUEST_PLATFORM_PLAYBOOK.md line 426 | unsupported | — | — | D-0117 defers item-possession observations to `questv2-m17-205`; unrun, blocking |
| Deliver | No Rails 126b row; playbook family list, context/projects/quest-v2/ULTIMACRAFT_QUEST_PLATFORM_PLAYBOOK.md line 426 | supported-v2 | U9 | G3 | unrun, blocking |
| Craft | No Rails 126b row; playbook family list, context/projects/quest-v2/ULTIMACRAFT_QUEST_PLATFORM_PLAYBOOK.md line 426 | unsupported | — | — | No M16 craft observation or representative test; unrun, blocking |
| Skill | No Rails 126b row; playbook family list, context/projects/quest-v2/ULTIMACRAFT_QUEST_PLATFORM_PLAYBOOK.md line 426 | supported-v2 | U15 | G2 | Rails skill state, no observation (D-0117); unrun, blocking |
| Escort | No Rails 126b row; playbook family list, context/projects/quest-v2/ULTIMACRAFT_QUEST_PLATFORM_PLAYBOOK.md line 426 | unsupported | — | — | D-0117 defers both escort facts to `questv2-m17-205`; unrun, blocking |
| Dialogue | No Rails 126b row; playbook family list, context/projects/quest-v2/ULTIMACRAFT_QUEST_PLATFORM_PLAYBOOK.md line 426 | supported-v2 | U12 | G1 | Current-node `current_position.choices`, choose and lock rules; authored labels are deferred to `questv2-m17-110a`; unrun, blocking |
| Chain | No Rails 126b row; playbook family list, context/projects/quest-v2/ULTIMACRAFT_QUEST_PLATFORM_PLAYBOOK.md line 426 | blocked | U17 | unrun, blocking | Chain means a run passing through at least two non-terminal nodes (chained stages) before terminal. The new Chain GameTest is unrun; no passing recorded gate proves it; unrun, blocking |

## Objective combinations

`Rails mark` is copied exactly from the 126b matrix. `refused-at-publication` is therefore retained verbatim even though it is not one of NeoForge's four allowed marks; the corresponding NeoForge mark is `unsupported`. This makes producer/consumer differences explicit without mislabelling refusal as support. C01-C05 are the live-template identifiers in `QUEST_PLATFORM_V2_NEOFORGE_LIVE_ACCEPTANCE.md`.

| Objective | Policy | Comparator | Rails mark | NeoForge mark | Unit | GameTest | Live |
| --- | --- | --- | --- | --- | --- | --- | --- |
| action | event_count | at_least | supported-v2 | supported-v2 | U15 | G3 | C01 — unrun, blocking |
| action | event_count | exactly | supported-v2 | blocked | U15 | unrun, blocking | C02 — unrun, blocking; exact-combination GameTest candidate is unrun |
| action | event_count | at_most | refused-at-publication | unsupported | — | — | unrun, blocking |
| action | current_possession | at_least | refused-at-publication | unsupported | — | — | unrun, blocking |
| action | current_possession | exactly | refused-at-publication | unsupported | — | — | unrun, blocking |
| action | current_possession | at_most | refused-at-publication | unsupported | — | — | unrun, blocking |
| action | consumption | at_least | refused-at-publication | unsupported | — | — | unrun, blocking |
| action | consumption | exactly | refused-at-publication | unsupported | — | — | unrun, blocking |
| action | consumption | at_most | refused-at-publication | unsupported | — | — | unrun, blocking |
| deliver | event_count | at_least | refused-at-publication | unsupported | — | — | unrun, blocking |
| deliver | event_count | exactly | refused-at-publication | unsupported | — | — | unrun, blocking |
| deliver | event_count | at_most | refused-at-publication | unsupported | — | — | unrun, blocking |
| deliver | current_possession | at_least | refused-at-publication | unsupported | — | — | unrun, blocking |
| deliver | current_possession | exactly | refused-at-publication | unsupported | — | — | unrun, blocking |
| deliver | current_possession | at_most | refused-at-publication | unsupported | — | — | unrun, blocking |
| deliver | consumption | at_least | supported-v2 | blocked | U15 | unrun, blocking | C03 — unrun, blocking; exact-combination GameTest candidate is unrun |
| deliver | consumption | exactly | supported-v2 | supported-v2 | U15 | G2 | C04 — unrun, blocking |
| deliver | consumption | at_most | refused-at-publication | unsupported | — | — | unrun, blocking |
| skill_attainment | event_count | at_least | refused-at-publication | unsupported | — | — | unrun, blocking |
| skill_attainment | event_count | exactly | refused-at-publication | unsupported | — | — | unrun, blocking |
| skill_attainment | event_count | at_most | refused-at-publication | unsupported | — | — | unrun, blocking |
| skill_attainment | current_possession | at_least | supported-v2 | supported-v2 | U15 | G2 | C05 — unrun, blocking |
| skill_attainment | current_possession | exactly | refused-at-publication | unsupported | — | — | unrun, blocking |
| skill_attainment | current_possession | at_most | refused-at-publication | unsupported | — | — | unrun, blocking |
| skill_attainment | consumption | at_least | refused-at-publication | unsupported | — | — | unrun, blocking |
| skill_attainment | consumption | exactly | refused-at-publication | unsupported | — | — | unrun, blocking |
| skill_attainment | consumption | at_most | refused-at-publication | unsupported | — | — | unrun, blocking |
