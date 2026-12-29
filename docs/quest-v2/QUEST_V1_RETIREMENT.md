# QuestV1 retirement

Set this server-only value in `config/britannia_mod-server.properties`, then restart the server:

```properties
quest_v1_retired=true
```

The default is `false`, which preserves the existing mixed-mode behaviour. When the value is
`true`, every player is admitted to QuestV2 without a `quest_v2_players` entry. Quest-giver
interactions route to QuestV2, and the loader refuses every QuestV1 observer, endpoint, durable
replay, legacy reward-delivery reconciliation, item-hand-in reconciliation, journal load, and cleanup
pass. A valid `minecraft_server_key` is still required; without it QuestV2 is suspended and the
server does not fall back to QuestV1.

Retirement deliberately does not migrate, replay, truncate, or delete the legacy SavedData stores
or player NBT. They remain on disk as rollback evidence. Native V2 farming observations use the
separate `britannia_quest_v2_observation_outbox` SavedData identity, so their retry scheduler does
not open or walk `britannia_quest_action_outbox` in retirement mode. Native V2 hand-ins likewise
use `britannia_quest_v2_item_handins`; compatible login recovery, periodic recovery, and live V2
hand-ins do not open or modify the legacy `britannia_quest_item_handins` ledger. Retirement also
keeps V2 rewards and hand-in refunds live through the V2 pending/result delivery contract. Only
delivery rows whose payload `quest_id` and `quest_state_id` are both null enter the separate
`britannia_quest_v2_reward_deliveries` ledger; the parser represents those nulls internally as
`0` and an empty identifier. Their `transition_key` values are opaque: unfamiliar suffixes and
future reward kinds remain eligible without transition-key parsing or validation. The legacy
`britannia_quest_reward_deliveries` store is neither opened nor replayed. Enabling retirement
itself creates and deletes no item; later V2 gameplay may grant its normal rewards or return a
cancelled hand-in through that V2 delivery path.
Temporary-stamped items are the objective items whose `britannia_mod:quest_item` stamp contains a
`quest_trigger_key`: today that includes the magic ring named by a pickup or destroy objective, and
also any delivery Rails explicitly marked `temporary: true` (using `temporary_item` when Rails did
not provide an objective key). Those stacks, along with legacy-stamped permanent rewards and every
unstamped inventory item, stay byte-for-byte as they were when retirement is enabled.

Loaded QuestV1 escort NPCs are the sole retired world side effect. The loader discards each tagged
escort once it is observed, logs the entity and assignment, and sends no reward, penalty, quest
request, or Rails request. The discard does not run legacy quest cleanup and does not change the
player's items.
