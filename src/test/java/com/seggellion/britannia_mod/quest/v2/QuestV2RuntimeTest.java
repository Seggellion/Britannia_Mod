package com.seggellion.britannia_mod.quest.v2;

import net.minecraft.server.MinecraftServer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class QuestV2RuntimeTest {
    @TempDir Path temp;

    @Test
    void serverStopReleasesRuntimeEntryAndDurableStoresRecover() throws Exception {
        UUID player = UUID.randomUUID();
        UUID run = UUID.randomUUID();
        UUID replayIdentity = UUID.randomUUID();
        Path durable = temp.resolve("britannia-quest-v2");

        QuestV2Loader first = loader(durable);
        byte[] body = commandBody(replayIdentity);
        QuestV2QueueStore.Pending queued = new QuestV2QueueStore.Pending(UUID.randomUUID(), player,
                QuestV2QueueStore.Kind.COMMAND, replayIdentity, body, 0, 0);
        assertTrue(first.queue().enqueue(queued));
        new QuestV2ModeStore(durable.resolve("modes")).activate(player);
        new QuestV2NoticeStore(durable.resolve("notices")).markDelivered(player, run);

        Map<MinecraftServer, QuestV2Loader> loaders = runtimeLoaders();
        synchronized (QuestV2Runtime.class) {
            loaders.clear();
            loaders.put(null, first);
        }
        QuestV2Runtime.remove(null);
        synchronized (QuestV2Runtime.class) {
            assertFalse(loaders.containsKey(null), "the stopped server runtime must be released");
        }

        QuestV2Loader restarted = loader(durable);
        assertEquals(replayIdentity, restarted.queue().all().getFirst().replayIdentity());
        assertArrayEquals(queued.body(), restarted.queue().all().getFirst().body());
        assertTrue(restarted.isV2Player(player));
        assertTrue(new QuestV2NoticeStore(durable.resolve("notices")).delivered(player, run));
    }

    @Test
    void everyLoadedDurableStoreRetainsItsPlayersInTheV2Cohort() throws Exception {
        Path durable = temp.resolve("all-durable-stores");
        UUID queued = UUID.randomUUID(); UUID followedUp = UUID.randomUUID();
        UUID noticed = UUID.randomUUID(); UUID activated = UUID.randomUUID();
        UUID replayIdentity = UUID.randomUUID();
        new QuestV2QueueStore(durable.resolve("queue")).enqueue(new QuestV2QueueStore.Pending(
                UUID.randomUUID(), queued, QuestV2QueueStore.Kind.COMMAND, replayIdentity,
                commandBody(replayIdentity), 0, 0));
        new QuestV2FollowupStore(durable.resolve("followups")).add(followedUp, UUID.randomUUID());
        new QuestV2NoticeStore(durable.resolve("notices")).markDelivered(noticed, UUID.randomUUID());
        new QuestV2ModeStore(durable.resolve("modes")).activate(activated);

        QuestV2Loader loader = new QuestV2Loader(durable, new QuestV2Client(), emptySink(),
                java.time.Clock.systemUTC(), (pending, status, reason) -> {}, Set.of(),
                QuestV2Feature.ServerState.SUSPENDED);
        assertEquals(Set.of(queued, followedUp, noticed, activated), loader.durablePlayers());
        for (UUID player : loader.durablePlayers()) {
            assertEquals(QuestV2Feature.Cohort.RETAINED, loader.cohort(player));
        }
    }

    private static byte[] commandBody(UUID replayIdentity) {
        return ("{\"contract_version\":2,\"run_public_id\":\"30000000-0000-4000-8000-000000000001\"," +
                "\"command_replay_identity\":\"" + replayIdentity + "\",\"request_uuid\":\"" +
                UUID.randomUUID() + "\",\"expected_revision\":0,\"command\":{\"kind\":\"choose\"," +
                "\"choice_key\":\"choice\"}}").getBytes(StandardCharsets.UTF_8);
    }

    private static QuestV2Loader loader(Path durable) throws Exception {
        return new QuestV2Loader(durable, new QuestV2Client(), emptySink());
    }

    private static QuestV2Loader.ClientSink emptySink() {
        return new QuestV2Loader.ClientSink() {
            @Override public void journal(UUID playerUuid, byte[] allowlistedProjection) {}
            @Override public boolean terminalNotice(UUID playerUuid, byte[] fiveFieldNotice) { return false; }
            @Override public void message(UUID playerUuid, String message) {}
        };
    }

    @SuppressWarnings("unchecked")
    private static Map<MinecraftServer, QuestV2Loader> runtimeLoaders() throws Exception {
        Field field = QuestV2Runtime.class.getDeclaredField("LOADERS");
        field.setAccessible(true);
        return (Map<MinecraftServer, QuestV2Loader>) field.get(null);
    }
}
