# Quest Platform v2 NeoForge live-acceptance runbook and evidence template

## Authorization boundary

This is an unexecuted staging plan for `questv2-m16-208` and `questv2-m16-209`. `questv2-m16-133a` executes none of it: do not deploy, contact staging, send live traffic, configure or admit an identity, set either config key, or list a player. Every result cell starts `unrun, blocking`.

The execution target is real Rails-backed NeoForge staging, two players (A and B), and, only for the cross-shard row, two staging shards. Historical L1-L10 procedures come from `context/projects/quest-v2/inputs/QUESTENGINE_LIVE_VALIDATION_RUNBOOK.md` and the L1-L10 table in `context/projects/quest-v2/inputs/QUESTENGINE_REMEDIATION_PLAYBOOK.md` lines 660-671. Rowan stages come from `context/projects/quest-v2/inputs/UltimaCraft_Quest_Engine_Amended_Discovery_Report.md` line 201. Family names come from `context/projects/quest-v2/ULTIMACRAFT_QUEST_PLATFORM_PLAYBOOK.md` line 426.

## Exact artifact

The later authorized operator must deploy this exact already-built file after verifying its digest; do not rebuild and expect the same digest because the build timestamp makes the jar non-reproducible.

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

## Historical L1-L10

Run these in order with the detailed historical procedure. These rows preserve the historical v1/live regression surface alongside the new v2 rows; they are not evidence that a refused v2 observation kind became supported.

| Row | Scenario and action | Pass evidence | Result |
| --- | --- | --- | --- |
| L1 | A accepts three simultaneous quests with location, pickup, and destroy objectives and leaves all active. | All three journal rows; each objective fires only itself; every `quest_objective_detected` has the correct `quest_state_id`. | unrun, blocking |
| L2 | A accepts a location quest, approaches without entering, relogs, then enters. | Detection happens after relog, with before/after journal and log timestamps. | unrun, blocking |
| L3 | A completes objective 1, takes the giver dialogue step, then completes objective 2. | Both fire exactly once; dialogue neither clears nor duplicates them. | unrun, blocking |
| L4 | Repeat relog coverage for pickup and destroy. | Each fires after relog and the terminal transition reports `completed` where applicable. | unrun, blocking |
| L5 | A and B hold the same quest and enter the same zone together. | Two player-scoped detections, distinct UUIDs, neither blocks the other. | unrun, blocking |
| L6 | A completes while B remains mid-objective; B completes later. | B's journal remains unchanged until B acts; each reward is delivered once to its player. | unrun, blocking |
| L7 | A enters a location zone and remains at least 60 seconds. | Exactly one detection line for the trigger. | unrun, blocking |
| L8 | Interrupt the response after Rails commits a turn-in, then retry. | Same identity replays; same granted items / `delivery_uuid`; inventory changes once. | unrun, blocking |
| L9 | Start the MC shard with Rails down, join, restore Rails, then act. | Refresh requested then completed; action proceeds; no persistent `server_journal_not_loaded` refusal. | unrun, blocking |
| L10 | Activate an escort, restart the shard, rejoin. | Assignment tags survive and following resumes. | unrun, blocking |

## Rowan 1-5

Run the complete **From Soil to Supper** chain for A, and run one concurrent stage with B to retain player isolation evidence. At every stage attach the pre/post journal, inventory, requirements response if v2, stable choice key where present, and every delivery UUID/outcome.

| Row | Stage | Required evidence | Result |
| --- | --- | --- | --- |
| R1 | Dung Duty | Acceptance, action/progress evidence, stage transition, rewards, journal metadata. | unrun, blocking |
| R2 | A Spade of Dirt | Stable choice key/action, item state, transition and deliveries. | unrun, blocking |
| R3 | Water from the Well | Action trigger, keep-item behavior, requirements and transition. | unrun, blocking |
| R4 | Fertile Ground | Eligible item hand-in, inherited flags, exact removal/refund/reward delivery evidence. | unrun, blocking |
| R5 | Plant and Harvest | Plant/harvest actions, terminal success and terminal notice, final rewards and journal removal. | unrun, blocking |

## Supported-v2 objective combinations

There is exactly one staging procedure for each `supported-v2` combination in the NeoForge matrix. C02 and C03 remain listed only as blocked evidence-gap rows and intentionally have no staging procedure. Use a separately published staging quest for each supported row so comparator behavior is unambiguous. In every supported row: accept a v2 offer, read requirements after acceptance and after every state-changing response, perform only the named progress operation, perform a choice if the fixture exposes one, continue to terminal success, and show the terminal notice. Fill every `r__`, requirement, and delivery blank; attach raw sanitized responses.

| Row | Combination | Step-by-step procedure | Per-step evidence record | Result |
| --- | --- | --- | --- | --- |
| C01 | action / event_count / at_least | Accept at revision 0; emit distinct action observations until target is met (and one safe extra only if the published quest expects at-least overshoot); choose if offered; reach success and display the terminal notice. | Accept: `r__ req=____ deliveries=____`; each observation: `event_uuid=____ r__ req=____ deliveries=____`; choice: `request_uuid=____ r__ req=____ deliveries=____/N/A`; terminal: `r__ req=terminal/____ deliveries=[delivery_uuid,outcome]____ notice=____`. | unrun, blocking |
| C02 | action / event_count / exactly | **Blocked — no staging procedure is claimed.** No existing GameTest exercises this exact combination; adding one requires the out-of-lane GameTest path and an owner scope decision. | Unit evidence: `QuestV2ProtocolTest#releasedObjectiveCombinationsParseAndAtMostIsRefusedForEveryObjectiveType`; GameTest: `unrun, blocking`. | blocked — unrun, blocking |
| C03 | deliver / consumption / at_least | **Blocked — no staging procedure is claimed.** No existing GameTest exercises this exact combination; adding one requires the out-of-lane GameTest path and an owner scope decision. | Unit evidence: `QuestV2ProtocolTest#releasedObjectiveCombinationsParseAndAtMostIsRefusedForEveryObjectiveType`; GameTest: `unrun, blocking`. | blocked — unrun, blocking |
| C04 | deliver / consumption / exactly | Accept; read the exact item/count/recipient; use the same single-versus-multiple hand-in interaction flow; remove exactly the required count once; choose if offered; reach success and display terminal notice. | Accept: `r__ req=____ deliveries=____`; prepare/view: `handin_uuid=____ r__ req=____ deliveries=none`; removal/result: `proof=____ r__ req=____ deliveries=____`; choice: `request_uuid=____ r__ req=____ deliveries=____/N/A`; terminal: `r__ req=terminal/____ deliveries=[delivery_uuid,outcome]____ notice=____`. | unrun, blocking |
| C05 | skill_attainment / current_possession / at_least | Accept below threshold; report a skill gain through the existing skill endpoint (send no v2 observation); read requirements showing Rails skill-state satisfaction; choose if offered; reach success and display terminal notice. | Accept: `r__ req=____ deliveries=____`; skill gain: `skill/value=____ r__ req=____ observations=0 deliveries=____`; choice: `request_uuid=____ r__ req=____ deliveries=____/N/A`; terminal: `r__ req=terminal/____ deliveries=[delivery_uuid,outcome]____ notice=____`. | unrun, blocking |

## Hand-in restart, retry, and reconcile

Selection is server-held, bound to the login epoch, and expires after 30 seconds. Merely viewing/cycling never removes inventory.

| Row | Procedure | Required evidence | Result |
| --- | --- | --- | --- |
| H1 retry | Prepare an eligible hand-in, persist removal/proof, lose or block the result response, then allow retry. | Same `handin_uuid`, request UUID and byte-identical saved evidence/body; one inventory removal; one terminal consumption or refund; requirements and `run_revision` at each response; refund `delivery_uuid` if any. | unrun, blocking |
| H2 restart | Stop the shard after removal is durably recorded but before its result arrives. Restart and log in. | Before stop: removal marker + saved evidence bytes. After restart: reconcile returns `pending`; resend is byte-identical; no second removal; Rails records a single consumption; final requirements/revision and each delivery UUID/outcome. | unrun, blocking |
| H3 several eligible | Interact repeatedly to observe `Hand-in N of M`; prove inventory unchanged; sneak-interact to confirm the selected one. | Selection labels/order, epoch binding, 30-second expiry check, only selected objective prepared/removed, requirements/revision/delivery evidence. | unrun, blocking |

## Other required scenarios

| Row | Scenario | Procedure and pass evidence | Result |
| --- | --- | --- | --- |
| X1 | Reissue | Make eligible tutorial equipment genuinely absent, request reissue, repeat with item carried and after the Rails two-grant limit. Record answer plus pending-listing `delivery_uuid`, application/proof and inventory. First eligible grant arrives once; carried/limit cases refuse without a grant. | unrun, blocking |
| X2 | Same player, two shards | With the one D-0094-admitted player configured on shards A and B, accept/progress on A and read/act on B using current state. Record shard identities, revisions, requirements, durable request identities and deliveries. No stale overwrite, duplicate progress, reward, or terminal notice. | unrun, blocking |
| X3 | Capability rejection | Offer/accept a quest requiring a token absent from the shard's enabled set. Record `unsupported_capability`, zero partial application, offer withdrawal/refresh, and unchanged revision/inventory. | unrun, blocking |
| X4 | Revoked token | Start with a valid enabled token, revoke it on Rails, refresh capabilities, then exercise offers, acceptance, observations and hand-in as applicable. Reads remain allowed; writes follow D-0104/D-0110 refusal/refund rules; after-removal result settles `cancelled_refunded` with the recorded `refund_delivery_uuid`. | unrun, blocking |
| X5 | Journal groups | Accept a quest containing all/any/sequence groups; attach every requirements read and journal projection. Composition, required counts, objective ordering, choices and revisions remain exact through progress and relog. | unrun, blocking |
| X6 | Random reward replay | Complete a staging quest whose reward choice is recorded by Rails, lose the first response, and replay. Record the same `delivery_uuid` and item selection; inventory/proof apply once. | unrun, blocking |

## Family representatives

Run one published representative for every matrix-supported family. Also attempt the four D-0117-deferred families only as capability-rejection cases; a refusal is not family support.

| Family | Matrix mark | Representative / expected evidence | Result |
| --- | --- | --- | --- |
| Deliver | supported-v2 | C04, recipient-bound exact-count hand-in through consumption to terminal success. | unrun, blocking |
| Skill | supported-v2 | C05, ordinary skill gain, zero observations, terminal success. | unrun, blocking |
| Dialogue | supported-v2 | Unlocked choice applies once; locked/unavailable choice refuses; requirements and terminal notice recorded. | unrun, blocking |
| Chain | blocked | No staging procedure is claimed. Unit-only evidence preserves one run identity across distinct nodes, but no GameTest specifically exercises single-token acyclic multi-node progression; adding one requires the out-of-lane GameTest path and an owner scope decision. | blocked — unrun, blocking |
| Slay | unsupported | Required kill capability is rejected; do not use legacy `record_kill` as v2 evidence. | unrun, blocking |
| Possession | unsupported | Required item-possession capability is rejected. | unrun, blocking |
| Craft | unsupported | Required craft/non-admitted observation is rejected. | unrun, blocking |
| Escort | unsupported | Required escort facts are rejected; L10 remains historical v1 coverage only. | unrun, blocking |

## Completion record

The later executor may mark this packet complete only when every supported staging row has attachments, both players' isolation is demonstrated, C01, C04, and C05 contain per-step revisions/requirements/deliveries, the blocked C02/C03 evidence gaps have an owner disposition, H2 contains byte comparison and single-consumption proof, artifact digests match exactly, and every observed failure has an owner disposition. Until then the NeoForge matrix live cells remain `unrun, blocking`.
