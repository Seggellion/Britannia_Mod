package com.seggellion.britannia_mod.quest.action;

import net.minecraft.server.MinecraftServer;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.UnaryOperator;

/**
 * Durable V2 observation queue. It deliberately has a different SavedData identity from the
 * retired QuestV1 action outbox, while retaining the same row codec and synchronous-write rules.
 */
public final class QuestV2ObservationOutbox {
    private QuestV2ObservationOutbox() {}

    public static QuestActionOutboxStore store(MinecraftServer server) {
        return QuestActionOutboxStore.getV2(server);
    }

    public static List<QuestActionOutboxEntry> all(MinecraftServer server) {
        return store(server).all();
    }

    public static List<QuestActionOutboxEntry> entriesFor(MinecraftServer server, UUID playerUuid) {
        return store(server).entriesFor(playerUuid);
    }

    public static Optional<QuestActionOutboxEntry> find(MinecraftServer server, UUID eventUuid) {
        return store(server).find(eventUuid);
    }

    public static QuestActionOutboxStore.RecordOutcome enqueue(MinecraftServer server,
                                                               QuestActionOutboxEntry entry) {
        if (entry.v2() == null) throw new IllegalArgumentException("V2 target required");
        QuestActionOutboxStore.RecordOutcome outcome = store(server).record(entry);
        if (outcome == QuestActionOutboxStore.RecordOutcome.CREATED) forceSynchronousFlush(server);
        return outcome;
    }

    public static boolean remove(MinecraftServer server, UUID eventUuid) {
        boolean removed = store(server).remove(eventUuid);
        if (removed) forceSynchronousFlush(server);
        return removed;
    }

    public static Optional<QuestActionOutboxEntry> note(MinecraftServer server, UUID eventUuid,
                                                        UnaryOperator<QuestActionOutboxEntry> change) {
        return store(server).update(eventUuid, change);
    }

    public static void forceSynchronousFlush(MinecraftServer server) {
        server.overworld().getDataStorage().save();
    }
}
