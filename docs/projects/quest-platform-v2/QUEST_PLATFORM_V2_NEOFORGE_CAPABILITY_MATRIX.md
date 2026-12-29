# Quest Platform v2 NeoForge supported-capability matrix

This is NeoForge's M16 record extended by the M17 prerequisite row. The original producer baseline is the Rails `release/public` matrix at commit `474218b8`, path `docs/quest-engine/quest_platform_m16_consumer_matrix.json`, produced by `questv2-m16-126b`. The `prerequisite:success:1` producer baseline is Rails task `questv2-m17-215` commit `dfae8825bf06418bd64589a5e711fb1cfbabfa5b`, path `test/fixtures/quest_platform_contract/v2-r4/capability_matrix.json`, implementing D-0140. The adjacent `QUEST_PLATFORM_V2_NEOFORGE_CAPABILITY_MATRIX.json` is the machine-readable form checked by `QuestV2CapabilityMatrixTest`.

Allowed NeoForge marks are `supported-v1`, `supported-v2`, `unsupported`, and `blocked`. A blocked row names its repository-evidence gap. A candidate test in source is not passing runtime evidence. Every live cell is deliberately `unrun, blocking`. The original M16 rows retain their historical `questv2-m16-208` and `questv2-m16-209` live-acceptance binding; `prerequisite:success:1` requires an owner-run later live-acceptance task. A supported mark is based on feature-specific unit and GameTest evidence, not that unrun live gate.

The adjacent machine record binds the owner-selected staging acceptance baseline for questv2-m16-208: the operator-built `britannia_mod-0.1.9-all.jar` from `9f708a30f60a01e07343b5a3d562c0fd7a122e15` (`patch-19` after questv2-m17-213b), 38,750,683 bytes, SHA-256 `87e5a475be26b4d3274543a101a4e16ac97187e2bfbf46610a9a66b1cfb33fad`. It was built on the host in a fresh, clean, detached clone, is non-reproducible, and is not an approved production release; this task's documentation and test commits do not change the jar and are not its provenance. The baseline contains `prerequisite:success:1`; which capability rows are run against it is the owner's decision. The earlier `985f2b92e4a506053edb99bdcd52b2f2f063dfc8` artifact remains recorded under its original questv2-m16-140 provenance and questv2-m16-144 binding: `britannia_mod-0.1.9-all.jar`, 37,973,387 bytes, SHA-256 `e298efaafd4898b728c4b57bb316fe74ca6721a37360cc35e3113a6e3e97362a`. That artifact was built on the host in a fresh, clean, detached clone, is non-reproducible, and is not an approved production release. Its scope note remains historical M16 live acceptance only: that artifact predates D-0140 and does not contain `prerequisite:success:1`; it must not be used as execution or live evidence for the new row. The earlier `f7e86f1f3e9ab3405fd36b0847b0013d84ac6485` artifact remains recorded under its original questv2-m16-134 provenance and questv2-m16-135 binding: `britannia_mod-0.1.8c-all.jar`, 36,348,474 bytes, SHA-256 `82ddbd27cf5c541df41f9a3c48af7c07f0a28e0cb5540bd8cc32bfc8cb3591cb`. The earlier `3c703a578dd6a4dada9feeef49e6076e3c6a7b46` artifact remains recorded under its original questv2-m16-132a provenance: `britannia_mod-0.1.8c-all.jar`, 36,348,472 bytes, SHA-256 `57f344bcdae06c91595638dec055fc76a423b1f2df96941822d719fce2c5a964`. None of the earlier artifacts is relabelled or the deploy target.

Rails `release/public` `474218b8` confirms that an absent capability cannot reach NeoForge through a supported publication setup. Policy refuses tokens outside `Policy::ENABLED`; `PublishCommand` refuses enabled tokens absent from the named effective evidence row; Offers walks activated publications only. The released `v2-r2/capability_matrix.json` fixture demonstrates the first boundary with `group:optional:1`, `publication_eligible: false`, HTTP 422, and `unsupported_capability`. X3 plus Slay, Possession, and Escort are therefore publication refusals, while Craft refuses earlier because `craft` is not in `QuestDraftObjective::OBJECTIVE_TYPES`; none is runtime rejection or family-support evidence. U1-U5 in the runbook and JSON name the resulting unreachable runtime scenarios; every one remains `unrun, blocking`. Only X4a/X4b use D-0104 revocation to make a post-publication runtime refusal reachable, and all revocations run after every other procedure on the shard.

D-0305 corrects the Slay boundary using the 2026-12-08 rerun on Rails `release/public` `c1be0c1e`: `QuestPublishing::PublishCommand` refuses the `slay` representative with `unresolved_authority` while resolving its entity reference `minecraft:zombie` (`reference_type: entity`, `semantic_field: reference_key`), before any capability check; no version or publication was created. Evidence: `ultimacraft-artifacts/staging-evidence/questv2-m16-208/2026-12-08/X3-REFUSALS/run-output.log`. Possession and Escort still refuse with `unsupported_capability`, and Craft still fails authoring with `objective_type` code `inclusion`. The Slay refusal is not runtime or family-support evidence.

For H1, a byte-identical retry meets the row. Recovery by reconcile also meets H1: two identical reconcile answers, no resend, one inventory removal, and one terminal consumption, as observed in H1 on 2026-10-28 and accepted by D-0305. These corrections describe accepted boundaries and recovery criteria; the template result cells remain `unrun, blocking`.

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

## Recorded matrix GameTest evidence

Task `questv2-m16-134` recorded passing harness gates at `3cbcf77552c77b7343bae513c6a3ec00e3b79fa6`: unit `neoforge-unit-20261019T142538Z.log` (4,439 tests) and GameTest `neoforge-gametest-20261019T143303Z.log` (`All 1405 required tests passed`). All five batches below appear in that GameTest gate. These records establish the five promotions; the harness must rerun both gates at the final remediation commit. Every live cell remains `unrun, blocking`; staging procedures are plans for `questv2-m16-208` and `questv2-m16-209`.

| Key / row | GameTest reference | Recorded batch |
| --- | --- | --- |
| G7 / C02 | `QuestV2MatrixCoverageGameTests#exactlyActionClosesAtQuantityAndCannotOvershoot` | `quest_v2_matrix_c02_exactly` |
| G8 / C03 | `QuestV2MatrixCoverageGameTests#atLeastDeliverConsumesOnlyQuantityAndRetriesSavedResult` | `quest_v2_matrix_c03_at_least` |
| G9 / Chain | `QuestV2MatrixCoverageGameTests#chainEntersTwoNonterminalNodesAndRewardsSuccessOnce` | `quest_v2_matrix_chain` |
| G10 / terminal:failure:1 | `QuestV2MatrixCoverageGameTests#failureChooseRelaysVerbatimNoticeOnceWithoutQuestReward` | `quest_v2_matrix_failure` |
| G11 / group:sequence:1 | `QuestV2MatrixCoverageGameTests#sequenceOpensChildrenInOrderAndUnlocksOnlyAfterLast` | `quest_v2_matrix_sequence` |

Counts (supported-v2 / blocked / unsupported):

| Matrix | Supported-v2 | Blocked | Unsupported |
| --- | --- | --- | --- |
| Tokens | 28 | 0 | 1 |
| Families | 4 | 0 | 4 |
| Combinations | 5 | 0 | 22 |

## D-0077 enabled tokens

| Token | Rails mark | NeoForge mark | Unit | GameTest | Live |
| --- | --- | --- | --- | --- | --- |
| `schema:1` | supported-v2 | supported-v2 | U1 | G1 | unrun, blocking |
| `contract:2` | supported-v2 | supported-v2 | U2 | G1 | unrun, blocking |
| `graph:single_token:1` | supported-v2 | supported-v2 | U17 | G2 | unrun, blocking |
| `graph:acyclic:1` | supported-v2 | supported-v2 | U17 | G2 | unrun, blocking |
| `terminal:success:1` | supported-v2 | supported-v2 | U4 | G2 | unrun, blocking |
| `terminal:failure:1` | supported-v2 | supported-v2 | U18 | G10 | unrun, blocking |
| `group:all:1` | supported-v2 | supported-v2 | U16 | G6 | unrun, blocking |
| `group:any:1` | supported-v2 | supported-v2 | U16 | G5 | unrun, blocking |
| `group:sequence:1` | supported-v2 | supported-v2 | U16 | G11 | unrun, blocking |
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
| `prerequisite:success:1` | supported-v2 | supported-v2 | `QuestAuthorityCapabilitiesTest#prerequisiteSuccessIsDeclaredByTheSupportingServerBuild` | `QuestV2ConsumerGameTests#prerequisiteCapabilityOmitsRefusesAndAcceptsWithoutClientClaims` | unrun, blocking |

`prerequisite:success:1` is emitted by `QuestAuthorityCapabilities` inside the revision-3 server attestation; it is not a client request field. The cited GameTest exercises all three consumer boundaries: an unmet prerequisite is omitted from offers and cannot be recreated by a client token/index intent, a raced acceptance receives revision 6's `409 prerequisite_unmet` refusal and shows the prerequisite message, and the released fixture offer is accepted after the prerequisite is satisfied. `QuestAuthorityAttestationGameTests#serverBuildsAllAuthorityEvidenceAfterDatapacksLoad` separately checks that the token is present in the submitted attested envelope. Live evidence remains owner-only and `unrun, blocking`.

## Attested authority capabilities

These rows use `supported-v2` in both status columns because Rails accepts each revision-3 authority kind and NeoForge now emits it with feature-specific unit and GameTest evidence. Live acceptance remains owner-only and therefore `unrun, blocking`.

| Token | Rails mark | NeoForge mark | Unit | GameTest | Live |
| --- | --- | --- | --- | --- | --- |
| `authority:entity_snapshot:1` | supported-v2 | supported-v2 | `QuestAuthoritySnapshotTest#entitySnapshotIsCanonicalAndComplete` | `QuestAuthorityAttestationGameTests#serverBuildsAllAuthorityEvidenceAfterDatapacksLoad` | unrun, blocking |
| `authority:recipe_snapshot:1` | supported-v2 | supported-v2 | `QuestAuthoritySnapshotTest#recipeSnapshotUsesTheClosedContractShape` | `QuestAuthorityAttestationGameTests#serverBuildsAllAuthorityEvidenceAfterDatapacksLoad` | unrun, blocking |
| `authority:location_manifest:1` | supported-v2 | supported-v2 | `QuestLocationManifestTest#schemaOneUsesInclusiveHorizontalSameDimensionMembership` | `QuestAuthorityAttestationGameTests#serverBuildsAllAuthorityEvidenceAfterDatapacksLoad` | unrun, blocking |
| `authority:dialogue_commands:1` | supported-v2 | supported-v2 | `QuestAuthorityCapabilitiesTest#dialogueDeclaresSchemaAndCommandWithoutAManifest` | `QuestAuthorityAttestationGameTests#serverBuildsAllAuthorityEvidenceAfterDatapacksLoad` | unrun, blocking |

The token matrix describes parser/runtime capability. It does not make every Cartesian objective combination publishable. D-0115 and D-0117 restrict the M16 combinations below. In particular, `skill_attainment/current_possession/at_least` needs no observation: Rails evaluates its own skill state after the existing skill endpoint receives the gain.

Rails 126b marks its original 24 tokens `supported-v2`; the Rails column retains those producer marks even where NeoForge differs. The new `prerequisite:success:1` Rails mark comes instead from the M17-215/D-0140 revision-4 producer baseline identified above. NeoForge marks `comparator:at_most:1` `unsupported`: `QuestV2Protocol.parseRequirements` refuses `at_most` for action, deliver, and skill attainment (lines 60-67), and every Rails combination using it is `refused-at-publication`. U15 proves all three refusals. G10 proves failure-terminal notice relay and client removal without a quest reward; G11 proves ordered sequence activations and choice unlocking only after the last child. Both tokens are now supported-v2.

U17 keeps one `run_public_id` while a later revision presents a distinct `current_position.node_public_id`. G2 runs one run with one current position; after action, deliver and skill completion, `handleQuestV2Choose` moves that run forward from its current node into its terminal success node. Its loopback serves a `node_reward` delivery and, at terminal, the `quest_reward` delivery, and the test asserts that each applies once with permanent proof. This supports the single-token forward move used by C01, C04, and C05. G9 separately proves the Chain representative across two non-terminal nodes, distinct durable choices, closed prior activation, permanent node/quest reward proofs and one terminal notice.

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
| Chain | No Rails 126b row; playbook family list, context/projects/quest-v2/ULTIMACRAFT_QUEST_PLATFORM_PLAYBOOK.md line 426 | supported-v2 | U17 | G9 | One run through two non-terminal nodes before success, with node and quest rewards applied once; unrun, blocking |

## Objective combinations

`Rails mark` is copied exactly from the 126b matrix. `refused-at-publication` is therefore retained verbatim even though it is not one of NeoForge's four allowed marks; the corresponding NeoForge mark is `unsupported`. This makes producer/consumer differences explicit without mislabelling refusal as support. C01-C05 are the live-template identifiers in `QUEST_PLATFORM_V2_NEOFORGE_LIVE_ACCEPTANCE.md`.

| Objective | Policy | Comparator | Rails mark | NeoForge mark | Unit | GameTest | Live |
| --- | --- | --- | --- | --- | --- | --- | --- |
| action | event_count | at_least | supported-v2 | supported-v2 | U15 | G3 | C01 — unrun, blocking |
| action | event_count | exactly | supported-v2 | supported-v2 | U15 | G7 | C02 — unrun, blocking |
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
| deliver | consumption | at_least | supported-v2 | supported-v2 | U15 | G8 | C03 — unrun, blocking |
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
