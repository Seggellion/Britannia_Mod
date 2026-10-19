# Quest Platform v2 NeoForge live-acceptance runbook and evidence template

## Authorization boundary

This is an unexecuted staging plan for `questv2-m16-208` and `questv2-m16-209`. `questv2-m16-133a` executes none of it: do not deploy, contact staging, send live traffic, configure or admit an identity, set either config key, or list a player. Every result cell starts `unrun, blocking`.

The execution target is real Rails-backed NeoForge staging, two players (A and B), and, only for the cross-shard row, two staging shards. Historical L1-L10 procedures come from `context/projects/quest-v2/inputs/QUESTENGINE_LIVE_VALIDATION_RUNBOOK.md` and the L1-L10 table in `context/projects/quest-v2/inputs/QUESTENGINE_REMEDIATION_PLAYBOOK.md` lines 660-671. Rowan stages come from `context/projects/quest-v2/inputs/UltimaCraft_Quest_Engine_Amended_Discovery_Report.md` line 201. Family names come from `context/projects/quest-v2/ULTIMACRAFT_QUEST_PLATFORM_PLAYBOOK.md` line 426.

## Exact artifact

The Harness operator built this exact artifact on the host from `3c703a578dd6a4dada9feeef49e6076e3c6a7b46`, the `patch-19` head after questv2-m16-132a. The later authorized operator must deploy this exact already-built file after verifying its digest; do not rebuild and expect the same digest because the build timestamp makes the jar non-reproducible.

The questv2-m16-133a documentation commit does not change the jar and is **not** its provenance. This artifact is the staging candidate for the owner's questv2-m16-208/-209; it is not an approved production release.

| Field | Required value |
| --- | --- |
| Commit | `3c703a578dd6a4dada9feeef49e6076e3c6a7b46` |
| File | `britannia_mod-0.1.8c-all.jar` |
| Size | `36,348,472` bytes |
| SHA-256 | `57f344bcdae06c91595638dec055fc76a423b1f2df96941822d719fce2c5a964` |
| Pre-deploy digest observed | `________________` |
| Deployed digest observed | `________________` |

Stop if either observed digest differs. Building this artifact did not authorize deployment.

## Later executor prerequisites and configuration

Record rather than infer each value:

| Field | Evidence |
| --- | --- |
| Staging Rails revision / URL label | `________________` |
| NeoForge shard A identity / D-0094 admission | `________________` / `verified: ____` |
| NeoForge shard B identity / D-0094 admission | `________________` / `verified: ____` |
| Player A canonical UUID / D-0094 admission | `________________` / `verified: ____` |
| Player B canonical UUID / D-0094 admission | `________________` / `verified: ____` |
| Shard A `quest_v2_enabled` | `true`, observed `____` |
| Shard A `quest_v2_players` | exact A/B UUID list `________________` |
| Shard B `quest_v2_enabled` | `true`, observed `____` |
| Shard B `quest_v2_players` | exact cross-shard test UUID `________________` |

D-0119's file keys select a NeoForge cohort; they do not grant eligibility. D-0094's Rails identities/admission remain authoritative. The executor must verify both side by side before any v2 acceptance. Use isolated staging data and capture timestamps, Rails request ids, shard logs, screenshots, and inventories before/after.

## Evidence rules

For every v2 step, record the returned `run_revision`, the complete requirements read (group id/composition/required count plus objective id, type, policy, comparator, target/current/complete, references, and recipient), and each reward/refund delivery outcome. Under D-0110 a v2 reward or refund is an ordinary pending-listing row with `quest_id=null`, `quest_state_id=null`, and an opaque `v2:` `transition_key`; identify it by `delivery_uuid`, then record listing, local application/proof, acknowledgement, and inventory delta. A hand-in refund is correlated by the result's `refund_delivery_uuid`.

Use this notation in all evidence cells:

`timestamp; player; shard; run_public_id; request/event/handin UUID; run_revision; requirements digest + full attachment; delivery_uuid/outcome or none; log/screenshot attachment`.

No blank means pass. Use `none observed` when no delivery is expected, and attach the pending-listing query/output that proves it.

The adjacent JSON matrix's `runbook_procedures` array is the machine-readable capability declaration for every C01-C05, H1-H3, X1-X7 (X4 as X4a and X4b), and family row below. Every `supported-v2` or `rejection-only` row binds supported objective combinations, or is explicitly `objective_free` with a reason, and lists the full implied capability set; every listed token is `supported-v2`. Its bold `Exercises:` label exactly matches JSON `procedure_exercises`: observation requires an action binding, hand-in requires a deliver binding, and skill-gain requires a skill-attainment binding. Every `rejection-only` row declares `rejection_kind`. A `revoked` target is one named token in that row's own required capability set; X3's `absent` target is outside the shard's enabled set. `no-procedure`, `historical-v1`, and `reference` rows require no tokens of their own. X7 requires `terminal:failure:1`; X5 includes `group:sequence:1`. All procedures remain unexecuted staging plans.

## Historical L1-L10

Run these in order with the detailed historical procedure. These rows preserve the historical v1/live regression surface alongside the new v2 rows; they are not evidence that a refused v2 observation kind became supported.

| Row | Scenario and action | Pass evidence | Result |
| --- | --- | --- | --- |
| L1 | **Historical v1 only; this row claims no v2 support.** A accepts three simultaneous quests with location, pickup, and destroy objectives and leaves all active. | All three journal rows; each objective fires only itself; every `quest_objective_detected` has the correct `quest_state_id`. | unrun, blocking |
| L2 | **Historical v1 only; this row claims no v2 support.** A accepts a location quest, approaches without entering, relogs, then enters. | Detection happens after relog, with before/after journal and log timestamps. | unrun, blocking |
| L3 | **Historical v1 only; this row claims no v2 support.** A completes objective 1, takes the giver dialogue step, then completes objective 2. | Both fire exactly once; dialogue neither clears nor duplicates them. | unrun, blocking |
| L4 | **Historical v1 only; this row claims no v2 support.** Repeat relog coverage for pickup and destroy. | Each fires after relog and the terminal transition reports `completed` where applicable. | unrun, blocking |
| L5 | **Historical v1 only; this row claims no v2 support.** A and B hold the same quest and enter the same zone together. | Two player-scoped detections, distinct UUIDs, neither blocks the other. | unrun, blocking |
| L6 | **Historical v1 only; this row claims no v2 support.** A completes while B remains mid-objective; B completes later. | B's journal remains unchanged until B acts; each reward is delivered once to its player. | unrun, blocking |
| L7 | **Historical v1 only; this row claims no v2 support.** A enters a location zone and remains at least 60 seconds. | Exactly one detection line for the trigger. | unrun, blocking |
| L8 | **Historical v1 only; this row claims no v2 support.** Interrupt the response after Rails commits a turn-in, then retry. | Same identity replays; same granted items / `delivery_uuid`; inventory changes once. | unrun, blocking |
| L9 | **Historical v1 only; this row claims no v2 support.** Start the MC shard with Rails down, join, restore Rails, then act. | Refresh requested then completed; action proceeds; no persistent `server_journal_not_loaded` refusal. | unrun, blocking |
| L10 | **Historical v1 only; this row claims no v2 support.** Activate an escort, restart the shard, rejoin. | Assignment tags survive and following resumes. | unrun, blocking |

## Historical v1 Rowan 1-5

Run the complete existing v1 **From Soil to Supper** chain for A, and run one concurrent stage with B to retain player isolation evidence. These historical rows claim no v2 support. At every stage attach the pre/post journal, inventory, stable choice key where present, and every delivery UUID/outcome.

| Row | Stage | Required evidence | Result |
| --- | --- | --- | --- |
| R1 | **Historical v1 only; this row claims no v2 support.** Dung Duty | Acceptance, action/progress evidence, stage transition, rewards, journal metadata. | unrun, blocking |
| R2 | **Historical v1 only; this row claims no v2 support.** A Spade of Dirt | Stable choice key/action, item state, transition and deliveries. | unrun, blocking |
| R3 | **Historical v1 only; this row claims no v2 support.** Water from the Well | Action trigger, keep-item behavior, requirements and transition. | unrun, blocking |
| R4 | **Historical v1 only; this row claims no v2 support.** Fertile Ground | Eligible item hand-in, inherited flags, exact removal/refund/reward delivery evidence. | unrun, blocking |
| R5 | **Historical v1 only; this row claims no v2 support.** Plant and Harvest | Plant/harvest actions, terminal success and terminal notice, final rewards and journal removal. | unrun, blocking |

## Supported-v2 objective combinations

There is exactly one staging procedure for each `supported-v2` combination in the NeoForge matrix. Use a separately published staging quest for each supported row so comparator behavior is unambiguous. In every supported row: accept a v2 offer, read requirements after acceptance and after every state-changing response, perform only the named progress operation, perform a choice if the fixture exposes one, continue forward from the entry node to terminal success, and show the terminal notice. Fill every `r__`, requirement, and delivery blank; attach raw sanitized responses.

| Row | Combination | Step-by-step procedure | Per-step evidence record | Result |
| --- | --- | --- | --- | --- |
| C01 | action / event_count / at_least | **Exercises: acceptance, observation, choice, terminal-success, delivery.** Accept at revision 0; emit distinct action observations until target is met (and one safe extra only if the published quest expects at-least overshoot); choose if offered; reach success and display the terminal notice. | Accept: `r__ req=____ deliveries=____`; each observation: `event_uuid=____ r__ req=____ deliveries=____`; choice: `request_uuid=____ r__ req=____ deliveries=____/N/A`; terminal: `r__ req=terminal/____ deliveries=[delivery_uuid,outcome]____ notice=____`. | unrun, blocking |
| C02 | action / event_count / exactly | **Exercises: acceptance, observation, choice, terminal-success, delivery.** Accept a quest whose open node has one ungrouped action objective with target N >= 2. Perform N distinct matching player actions through the ordinary watcher and durable outbox, reading requirements after each applied observation. At N-1 the objective is incomplete; at N it is complete. Perform one further matching action before choosing: either no observation is submitted for the closed activation, or a stale answer changes nothing. Require unchanged count, completion, run_revision and rewards. Choose into success and record the notice and reward once. | Accept: `run_public_id=____ r__ req=____`; actions 1..N: `event_uuid=____ outbox=____ r__ req=____ deliveries=____` (distinct server-minted event UUIDs); extra action: `calls=____ count=____ complete=____ r__ deliveries=____`; choice/terminal: `command_identity=____ r__ req=____ notice=____ delivery_uuid/proof=____`. | unrun, blocking |
| C03 | deliver / consumption / at_least | **Exercises: acceptance, hand-in, choice, terminal-success, delivery.** Accept a quest with one ungrouped recipient-bound deliver objective, target N >= 2, and carry N+k matching items, k >= 1. Interact with the observed recipient NPC to offer, then confirm at the same NPC within 30 seconds. Capture prepare requiring exactly N; verify HANDIN_REMOVALS and saved result evidence are persisted before result submission, exactly N items are removed once and k remain. Interrupt the first result request before Rails commits it, leaving the hand-in pending (for example, return HTTP 500 without forwarding the request to Rails). Restore result delivery and allow recovery to reconcile; capture the pending outcome and the subsequent byte-identical saved-result retry. Inventory remains k with no further removal. Require consumed settlement and refreshed requirements complete. Choose into success and record notice and reward once. | Accept: `r__ req=____ inventory=N+k=____`; offer: `message=____ inventory=unchanged calls=0`; prepare/removal: `handin_uuid=____ request_uuid=____ prepared=N=____ HANDIN_REMOVALS=____ saved_bytes=____ inventory=k=____`; recovery: `first_result_not_committed=____ reconcile_outcome=pending`; result/retry: `identical_bytes=____ outcome=consumed r__ req=____ inventory=____`; choice/terminal: `command_identity=____ r__ notice=____ deliveries/proofs=____`. | unrun, blocking |
| C04 | deliver / consumption / exactly | **Exercises: acceptance, hand-in, choice, terminal-success, delivery.** Accept; read the exact item/count/recipient; execute the one-eligible-objective hand-in flow below (and H3 separately for the several-eligible control); remove exactly the required count once; choose if offered; reach success and display terminal notice. | Accept: `r__ req=____ deliveries=____`; first offer: `message=____ inventory=unchanged ledger=none Rails_calls=0`; prepare/removal/result: `handin_uuid=____ request_uuid=____ proof=____ r__ req=____ deliveries=____`; choice: `request_uuid=____ r__ req=____ deliveries=____/N/A`; terminal: `r__ req=terminal/____ deliveries=[delivery_uuid,outcome]____ notice=____`. | unrun, blocking |
| C05 | skill_attainment / current_possession / at_least | **Exercises: acceptance, skill-gain, choice, terminal-success, delivery.** Accept below threshold; report a skill gain through the existing skill endpoint (send no v2 observation); read requirements showing Rails skill-state satisfaction; choose if offered; reach success and display terminal notice. | Accept: `r__ req=____ deliveries=____`; skill gain: `skill/value=____ r__ req=____ observations=0 deliveries=____`; choice: `request_uuid=____ r__ req=____ deliveries=____/N/A`; terminal: `r__ req=terminal/____ deliveries=[delivery_uuid,outcome]____ notice=____`. | unrun, blocking |

## Hand-in restart, retry, and reconcile

Selection is server-held, bound to the login epoch, and expires after 30 seconds. Merely viewing/cycling never removes inventory.

### One eligible deliver objective (C04)

1. At the required NPC with exactly one eligible deliver objective, record the inventory and ledger/Rails hand-in call counts, then interact once. The server must say `Interact again to hand over the quest items.` Inventory must remain unchanged, no `QuestHandinLedger` row may exist, and no hand-in Rails call may have been made.
2. For the confirmation case, interact again with the same NPC within 30 seconds. Prepare, local removal, and result must then follow. Record `handin_uuid`, request UUID, removal proof, every returned `run_revision`, the full requirements attachments, and every delivery UUID/outcome; prove the exact required inventory count was removed once.
3. As a separate expiry control, return to the one-eligible starting state, interact once, wait more than 30 seconds, and interact with the same NPC again. The second interaction must only re-offer `Interact again to hand over the quest items.`; inventory remains unchanged, no ledger row is created, and no hand-in Rails call is made.

H3 remains the distinct several-eligible-objectives flow: ordinary interactions cycle `Hand-in N of M`, and sneak-interact confirms the selected objective.

| Row | Procedure | Required evidence | Result |
| --- | --- | --- | --- |
| H1 retry | **Exercises: hand-in, delivery.** Use a C04 hand-in. Prepare the exact-count deliver/consumption hand-in, persist removal/proof, lose or block the result response, then allow retry. | Same `handin_uuid`, request UUID and byte-identical saved evidence/body; one inventory removal; one terminal consumption or refund; requirements and `run_revision` at each response; refund `delivery_uuid` if any. | unrun, blocking |
| H2 restart | **Exercises: hand-in, delivery.** Use a C04 hand-in. Stop the shard after removal is durably recorded but before its result arrives. Restart and log in. | Before stop: removal marker + saved evidence bytes. After restart: reconcile returns `pending`; resend is byte-identical; no second removal; Rails records a single consumption; final requirements/revision and each delivery UUID/outcome. | unrun, blocking |
| H3 several eligible | **Exercises: hand-in.** Publish several eligible C04 exact-deliver objectives whose selected consumption does not complete a node. Interact repeatedly to observe `Hand-in N of M`; prove inventory unchanged; sneak-interact to confirm the selected one. | Selection labels/order, epoch binding, 30-second expiry check, and only the selected objective prepared, removed, and consumed while the other eligible objectives stay open. No node completion and no reward delivery are expected; record the delivery actually observed, and fail the row on any unexpected delivery (including a refund). Record requirements/revision after settlement. | unrun, blocking |

## Other required scenarios

| Row | Scenario | Procedure and pass evidence | Result |
| --- | --- | --- | --- |
| X1 | Reissue | **Exercises: reissue, delivery.** Make eligible tutorial equipment genuinely absent, request reissue, repeat with item carried and after the Rails two-grant limit. Record answer plus pending-listing `delivery_uuid`, application/proof and inventory. First eligible grant arrives once; carried/limit cases refuse without a grant. | unrun, blocking |
| X2 | Same player, two shards | **Exercises: acceptance, observation, choice, terminal-success, delivery.** Use the C01 supported fixture. With the one D-0094-admitted player configured on shards A and B, accept and emit distinct action observations on A, then read current state, emit observations, and choose if offered on B through terminal success. Record shard identities, revisions, requirements, durable request identities and deliveries. No stale overwrite, duplicate progress, reward, or terminal notice. | unrun, blocking |
| X3 | Capability rejection | **Exercises: acceptance.** **Rejection-only; no support procedure is claimed for the absent token.** Offer/accept a quest requiring a token absent from the shard's enabled set (the `operator-selected absent token`). Record `unsupported_capability`, zero partial application, offer withdrawal/refresh, and unchanged revision/inventory. | unrun, blocking |
| X4a | Revoked token, observation (C01) | **Exercises: acceptance, observation.** **Rejection-only; no support procedure is claimed for the revoked token.** Target `objective:action:1`. (1) With the token enabled, accept the C01 quest published as in C01; record at least one accepted action observation, its `run_revision`, and requirements, pinning the run to the shard's evidence row. (2) A Rails administrator revokes `objective:action:1` on that `shard_quest_capabilities` evidence row through the D-0104 admin action with a reason; refresh shard capabilities. (3) Emit a new, distinct action observation on the open run; require `unsupported_capability` (422) with no partial application and unchanged revision, requirements, progress, inventory, and deliveries. (4) Read requirements (allowed, run still open), then abandon (allowed). (5) Attempt to offer and accept a C01 quest pinned to the same evidence row; it is unsupported and creates no run. Revocation is permanent, reaches every publication and run pinned to that evidence row, and re-enabling requires new evidence and a new publication (D-0104). Run X4a after every other procedure using this token on that evidence row. | Record every numbered step using the standard evidence notation, including the accepted/refused request identities, pre/post requirements and inventories, and `delivery_uuid`/outcome or `none observed`. | unrun, blocking |
| X4b | Revoked token, hand-in (C04) | **Exercises: acceptance, hand-in, delivery.** **Rejection-only; no support procedure is claimed for the revoked token.** Target `objective:deliver:1`. (1) With the token enabled, accept the C04 quest. (2) Start its C04 hand-in, let removal be durably recorded, and stop the shard before the result is sent, using H2's stop-before-result technique. (3) While the shard is stopped, a Rails administrator revokes `objective:deliver:1` on that evidence row through the D-0104 admin action with a reason. (4) Restart and log in so the shard refreshes its capabilities; reconcile is an allowed read and returns `pending`, then release the held operation by allowing the byte-identical saved result to resend. Under D-0116 a result is never refused for revocation: the hand-in is cancelled (`finalization_refused`) and settles `cancelled_refunded` with the recorded `refund_delivery_uuid`; the refund applies once and there is no progress. (5) Attempt a new hand-in at the NPC; preparation is refused `unsupported_capability`, inventory is unchanged, and there is no ledger row or removal. (6) Read requirements (allowed, run still open), then abandon (allowed). Revocation is permanent, reaches every publication and run pinned to that evidence row, and re-enabling requires new evidence and a new publication (D-0104). Run X4b after every other procedure using this token on that evidence row. | Record every numbered step using the standard evidence notation, including durable removal, restart/refreshed capabilities, the `pending` reconcile answer, byte-identical result resend, `refund_delivery_uuid`, refund proof and inventory delta, refusal with no ledger/removal, requirements, and abandon. | unrun, blocking |
| X5 | Journal groups | **Exercises: acceptance, observation, choice, terminal-success, delivery.** Accept separate C01-based v2 quests with ungrouped objectives, `all` groups, `any` groups, and `sequence` groups; progress them with action observations and attach every requirements read and journal projection. Composition, objective ordering, choices and revisions remain exact through progress, relog, and terminal success. For sequence, publish two distinct action objectives at positions 1 and 2. Capture the exact child order and `sequence` composition in the client projection. While child 1 is open, attempt child 2's action and require no observation/progress; child 1's action is observed. After child 1 completes, read requirements opening child 2's activation, then observe and complete child 2. The group completes only with child 2, and the choice remains locked until then; record a refused early choose with no Rails call and the unlocked final choice. Count groups are outside the D-0077 enabled set and have no staging procedure. | unrun, blocking |
| X6 | Historical v1 Rowan random reward replay | **Historical v1 only; this row claims no v2 support.** Replay the existing persisted Rowan random reward after losing the first response. Record the same delivery identity and item selection; inventory/proof apply once. M16 v2 effects are fixed `reward_items`, not random rewards. | unrun, blocking |
| X7 | Failure terminal | **Exercises: acceptance, observation, choice, terminal-failure.** Accept a quest with one action/event_count/at_least objective in an `all` group and a choice leading to a failure terminal. Complete it with action observations, then choose. Record the durable command identity, applied answer and revision; read requirements reporting `run_status=terminal` and `run_outcome=failure` with the five-path terminal_notice envelope (`contract_version`, `run.public_id`, `run.status`, `run.revision`, `run.outcome`), whose outcome is failure. Capture the raw notice and client packet: the loader relays it verbatim exactly once, including after a repeated requirements read. Require client journal removal and displayed failure outcome. Under D-0115 no quest-scoped reward applies: attach before/after inventory, pending listings and proof records showing none. Record every request, requirements attachment, notice bytes and client screenshot. | unrun, blocking |

## Family representatives

Run one published representative for every matrix-supported family. Also attempt the four D-0117-deferred families only as capability-rejection cases; a refusal is not family support.

| Family | Matrix mark | Representative / expected evidence | Result |
| --- | --- | --- | --- |
| Deliver | supported-v2 | C04, recipient-bound exact-count hand-in through consumption to terminal success. | unrun, blocking |
| Skill | supported-v2 | C05, ordinary skill gain, zero observations, terminal success. | unrun, blocking |
| Dialogue | supported-v2 | **Exercises: acceptance, observation, choice, terminal-success, delivery.** Accept a C01 quest with a current-node choice and progress it with action observations. Unlocked choice applies once; locked/unavailable choice refuses; requirements, deliveries, and terminal notice are recorded through terminal success. | unrun, blocking |
| Chain | supported-v2 | **Exercises: acceptance, observation, choice, terminal-success, delivery.** Accept one run with non-terminal nodes A and B, each with a different action/event_count/at_least objective in an `all` group, then a success terminal. Attempt choose while A is incomplete and require local refusal with zero Rails calls. Complete A with action observations and choose into B; repeat the incomplete-choice refusal at B. Require the same run_public_id throughout, current_position.node_public_id A then B then terminal, and one revision increment per applied choose with a distinct durable command identity for each. At B, attempt an A-matching action: its closed activation causes no progress; B-matching actions progress B. Complete B and choose success. Record B node-scoped item reward and its permanent proof, quest-scoped reward only at success, and repeated reads/recovery proving each applies once. Require one terminal notice, client success outcome and journal removal. Attach every pre/post revision, requirements, projection, outbox/command identity, inventory, delivery UUID and proof. | unrun, blocking |
| Slay | unsupported | No staging procedure is claimed. Use only X3's generic capability-rejection check; do not use legacy `record_kill` as v2 evidence. | unrun, blocking |
| Possession | unsupported | No staging procedure is claimed. Use only X3's generic capability-rejection check for the required item-possession token. | unrun, blocking |
| Craft | unsupported | No staging procedure is claimed. Use only X3's generic capability-rejection check for the required craft/non-admitted observation token. | unrun, blocking |
| Escort | unsupported | No staging procedure is claimed. Use only X3's generic capability-rejection check for the required escort token; L10 remains historical v1 coverage only. | unrun, blocking |

## Completion record

The later executor may mark this packet complete only when every supported staging row has attachments, both players' isolation is demonstrated, C01-C05 contain per-step revisions/requirements/deliveries, Chain proves both non-terminal nodes, X7 proves failure without a quest reward, X5 proves ordered sequence activation, H2 contains byte comparison and single-consumption proof, artifact digests match exactly, and every observed failure has an owner disposition. Until then the NeoForge matrix live cells remain `unrun, blocking`.
