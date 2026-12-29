package com.seggellion.britannia_mod.quest.delivery;

import net.minecraft.server.MinecraftServer;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.UnaryOperator;

/** Durable V2 delivery ledger with an identity independent from the retired QuestV1 ledger. */
public final class QuestV2RewardDeliveryLedger {
    private QuestV2RewardDeliveryLedger() {}

    public static QuestRewardDeliveryLedgerStore store(MinecraftServer server) {
        return QuestRewardDeliveryLedgerStore.getV2(server);
    }

    public static Optional<QuestRewardDeliveryLedgerEntry> find(MinecraftServer server, UUID deliveryUuid) {
        return store(server).find(deliveryUuid);
    }

    public static List<QuestRewardDeliveryLedgerEntry> openEntriesFor(MinecraftServer server, UUID playerUuid) {
        return store(server).openEntriesFor(playerUuid);
    }

    public static QuestRewardDeliveryLedgerStore.RecordOutcome record(
            MinecraftServer server, QuestRewardDeliveryLedgerEntry entry) {
        QuestRewardDeliveryLedgerStore.RecordOutcome outcome = store(server).record(entry);
        if (outcome == QuestRewardDeliveryLedgerStore.RecordOutcome.CREATED) forceSynchronousFlush(server);
        return outcome;
    }

    public static Optional<QuestRewardDeliveryLedgerEntry> transition(
            MinecraftServer server, UUID deliveryUuid, UnaryOperator<QuestRewardDeliveryLedgerEntry> change) {
        Optional<QuestRewardDeliveryLedgerEntry> changed = store(server).update(deliveryUuid, change);
        changed.ifPresent(entry -> forceSynchronousFlush(server));
        return changed;
    }

    public static Optional<QuestRewardDeliveryLedgerEntry> note(
            MinecraftServer server, UUID deliveryUuid, UnaryOperator<QuestRewardDeliveryLedgerEntry> change) {
        return store(server).update(deliveryUuid, change);
    }

    public static void forceSynchronousFlush(MinecraftServer server) {
        server.overworld().getDataStorage().save();
    }
}
