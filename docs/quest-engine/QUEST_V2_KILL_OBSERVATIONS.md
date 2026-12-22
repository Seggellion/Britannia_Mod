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

Exactly one open slay activation may match. If several do, none is credited: fan-out is deferred.

The detector is suspended, with one log line and one player message, when the pinned
`authority_selector` names another loader or its digest differs from this build's entity snapshot,
or after Rails answers `unsupported_capability` (until the player's next login).

## Durable outbox

`<world>/data/britannia-quest-v2/kills/pending.json` holds the exact request body of each unsettled
kill. It is written and forced to disk before the first send, and every retry sends the same bytes.

| Answer | Effect |
| --- | --- |
| `applied`, `irrelevant`, `stale` | Refresh is queued durably, then the row is removed |
| 400, 404, 409, 422 with a valid refusal | Same; logged; no credit |
| 401, 403, 429, 5xx, no response | Kept; retried after 10 s, 30 s, 60 s, 2 min, then 5 min, and at login |
| Any other or malformed answer | Kept and held for review; not resent |

If the row cannot be saved, or 64 rows are already pending for the player, the kill is not sent and
the player is told. Older rows are never dropped. A malformed file fails QuestV2 closed, like the
other stores in that directory.

`death_uuid` is derived from the victim's entity UUID, so repeated callbacks, restarts and a crash
that restores the mob keep one identity. `event_uuid` is new for each recorded row.
