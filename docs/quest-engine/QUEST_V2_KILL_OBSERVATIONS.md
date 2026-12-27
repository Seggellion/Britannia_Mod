# QuestV2 kill observations (release 1)

The loader side of contract revision v2-r7 `kill:1` (contract sections 10.3 and 10.4). Rails owns
progress; the loader only reports server-observed deaths. No capability token is added or advertised.

## Capture

`QuestV2KillHandler` listens to `LivingDeathEvent` at the lowest priority and never receives a
cancelled death. It credits the `ServerPlayer` named by the lethal `DamageSource`, or the player who
owns its projectile. Assists, vanilla kill credit, nearby players, pet owners, fake players and other
mobs earn nothing. It runs only when QuestV2 owns the player's kills, so in legacy-retired mode no
QuestV1 call is made.

The death is matched against the requirements already installed in memory. Nothing is fetched after a
death, so a kill made before the accepted run's requirements arrived is not credited. The activation
captured then is stored with the fact and never replaced.

Exactly one open slay activation may match. If a player has two open activations for the same species,
neither is credited: fan-out is deferred, and choosing one would be a guess.

The detector is suspended when the pinned `authority_selector` names another loader or the pinned
entity is not registered on this build, and while Rails refuses the activation as unsupported (below).
The player is told once per login. An accepted run keeps its pin: if only the snapshot digest differs,
because other entities changed, the kill still counts and the difference is logged once.

## Durable outbox

`<world>/data/britannia-quest-v2/kills/pending.json` holds the exact request body of each unsettled
kill. It is written and forced to disk before the first send, and every retry sends the same bytes.
One request per player is in flight at a time. The writes run on the server thread, one small file
rewrite per recorded or settled kill, so a very slow disk is felt as tick time.

| Answer | Effect |
| --- | --- |
| `applied`, `irrelevant`, `stale` | Refresh is queued durably, then the row is removed |
| 400, 404, 409, 422 `evidence_rejected`, as a valid refusal | Same; logged; no credit |
| 422 `unsupported_capability` | Row kept; activation suspended (below) |
| 401, 403, 429, 5xx, no response | Kept; retried after 10 s, 30 s, 60 s, 2 min, then every 5 min, and at login |
| Anything outside the contract, such as a proxy's HTML page | Same schedule; held after 8 such answers with no contract answer between them |

A refusal always echoes `request_uuid` and, for a request that names a run, `run_public_id`. Rails omits
`run_revision` when it could not identify the run (contract 3.4); such a refusal is valid and retires the
row. A 401 is either `{"error":"unauthorized"}` or the shared signature check's `invalid_signature`
envelope; both keep the row.

`src/test/resources/quest_v2_wire/kill_answers.json` holds answers captured from the Rails endpoint of a
draft that is not integrated yet (its commit is in the file). Capture them again when that task integrates.

### Suspended activations

The refusal recorded nothing, so nothing is removed. The refused row becomes the activation's only
probe: it is resent at login and every 5 minutes. The activation's other rows wait, and new kills for it
are not recorded. When a probe settles, the others follow in order; if the next one is refused, it
becomes the probe. This state is in the file and survives a restart. Each refusal also queues a
requirements read. The waiting rows are removed, with a `quest_v2_kill_dropped` log line each, only
when a valid read shows the activation is no longer open.

### Held rows

A held row is never resent or removed automatically, and it counts toward the player's 64 rows. To
release it, once Rails answers properly:

1. Stop the server and back up `pending.json`.
2. In that row, set `"state"` to `"queued"` and `"malformed_answers"` to `0`. Do not change `"body"`.
3. Start the server. The row is resent when the player logs in.

A held suspended probe uses `"state":"suspended_held"`; it remains the activation's probe and keeps
the detector and other rows suspended. Release that probe by setting its state to `"suspended"` and
its malformed-answer count to `0`, so only a valid contract answer can release the activation.

Resending is safe: Rails replays its receipt if it had already recorded the event. The log lines are
`quest_v2_kill_held` and, for each earlier answer, `quest_v2_kill_retry`.

### Limits and damage

If the row cannot be saved, or 64 rows are already pending for the player, the kill is not sent and
the player is told. Older rows are never dropped to make room. A row that cannot be read is logged as
`quest_v2_kill_row_quarantined`, never sent, and written back unchanged for an operator to repair. If
the file is not a JSON list, or exceeds 4096 rows or 8 MiB, it is left untouched
(`quest_v2_kill_outbox_read_only`): kills are refused with a message, and the rest of QuestV2 works.

## Identity

`death_uuid` is derived from the victim's entity UUID, so repeated callbacks, restarts and a crash
that restores the mob keep one identity. `event_uuid` is new for each recorded row. An NPC that is
respawned with a stored entity UUID therefore counts once, however often it dies. Player victims are
never reported, because a player keeps one UUID across deaths.
