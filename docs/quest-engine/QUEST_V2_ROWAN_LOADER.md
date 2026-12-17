# QuestV2 Rowan loader behavior

Patch 19's recreated Rowan line uses the existing QuestV2 execution paths after QuestV1 is
retired. A reconciled Rowan entity must carry its authoritative World NPC public UUID. Interacting
with that entity requests giver-specific QuestV2 offers with that UUID; the loader does not fall
back to Rowan's legacy `origin_npc` string and does not send a QuestV1 request.

The five authored stages remain, in order, `rowan_farming_1` through `rowan_farming_5`. The v2
client projection intentionally omits authoring keys, so local-only Rowan behavior recognizes the
exact authored title form `From Soil to Supper (n of 5): ...`. A successful Rowan acceptance is
tracked durably by its returned run UUID until a strictly validated v2 journal installs that run
and the local accept hook completes. The queued acceptance stores the interacted Rowan's dimension
and block position, then promotes that location to a durable hook-pending store before retiring the
acceptance. This is independent of login epochs and loader lifetime: a disconnect, process restart,
or login-journal race cannot reclassify the newly accepted run as an ordinary refresh. Dung
scheduling remains centred on the accepted giver's original dimension and position even if its
entity or chunk is unavailable when a retry completes. Later journal refreshes repeat only the
throttled material guidance. A reconnect to an already-active run with no pending accept hook does
not replay the accept-time expedite.

Farming progress has no Rowan-specific transport. These server-observed action keys use the
existing durable QuestV2 observation outbox:

- `wild_resource_harvest`
- `dirt_gather`
- `water_container_fill`
- `fertile_dirt_mix`
- `plot_hoe`
- `plot_fertilize`
- `crop_plant`
- `crop_water`
- `crop_harvest`

Hand-ins continue through the v2 prepare/result/reconcile protocol, and completion rewards continue
through v2 pending-delivery discovery and its idempotent delivery ledger.

## Equipment reissue in legacy-retired mode

Per-stage equipment reissue is deliberately unavailable for the recreated line in this patch. The
only reissue endpoint and loader policy currently bind a legacy quest state and are therefore
disabled by QuestV1 retirement. The QuestV2 contract exposes neither a reissue capability nor a
durable reissue identity. Calling the old endpoint would violate retirement; granting a replacement
locally would bypass Rails authority and reward-delivery idempotency. The authored v2 stage rewards
still issue the tools on the normal first completion path. A future reissue feature requires an
explicit QuestV2 contract before the loader can restore this convenience safely.
