package com.seggellion.britannia_mod.quest.handin;

import net.minecraft.server.MinecraftServer;

import java.util.Optional;
import java.util.UUID;
import java.util.function.UnaryOperator;

/**
 * Durable V2 hand-in ledger. It retains the hand-in row codec and write ordering while using a
 * SavedData identity that is independent from the retired QuestV1 ledger.
 */
public final class QuestV2HandinLedger {
    private QuestV2HandinLedger() {}

    public static QuestHandinLedgerStore store(MinecraftServer server) {
        return QuestHandinLedgerStore.getV2(server);
    }

    public static QuestHandinLedgerStore.RecordOutcome record(MinecraftServer server,
                                                               QuestHandinLedgerEntry entry) {
        if (entry.v2() == null) throw new IllegalArgumentException("V2 binding required");
        QuestHandinLedgerStore.RecordOutcome outcome = store(server).record(entry);
        if (outcome == QuestHandinLedgerStore.RecordOutcome.CREATED) forceSynchronousFlush(server);
        return outcome;
    }

    public static Optional<QuestHandinLedgerEntry> transition(MinecraftServer server, UUID handinUuid,
                                                               UnaryOperator<QuestHandinLedgerEntry> change) {
        Optional<QuestHandinLedgerEntry> changed = store(server).update(handinUuid, change);
        changed.ifPresent(entry -> forceSynchronousFlush(server));
        return changed;
    }

    public static Optional<QuestHandinLedgerEntry> note(MinecraftServer server, UUID handinUuid,
                                                         UnaryOperator<QuestHandinLedgerEntry> change) {
        return store(server).update(handinUuid, change);
    }

    public static Optional<QuestHandinLedgerEntry> find(MinecraftServer server, UUID handinUuid) {
        return store(server).find(handinUuid);
    }

    public static void forceSynchronousFlush(MinecraftServer server) {
        server.overworld().getDataStorage().save();
    }
}
