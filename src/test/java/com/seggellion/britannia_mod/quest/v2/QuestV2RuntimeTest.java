package com.seggellion.britannia_mod.quest.v2;

import net.minecraft.server.MinecraftServer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.lang.reflect.Field;
import java.nio.file.Path;
import java.util.Map;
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
        QuestV2QueueStore.Pending queued = new QuestV2QueueStore.Pending(UUID.randomUUID(), player,
                QuestV2QueueStore.Kind.COMMAND, replayIdentity, new byte[]{1, 2, 3}, 0, 0);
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

    private static QuestV2Loader loader(Path durable) throws Exception {
        return new QuestV2Loader(durable, new QuestV2Client(), new QuestV2Loader.ClientSink() {
            @Override public void journal(UUID playerUuid, byte[] allowlistedProjection) {}
            @Override public boolean terminalNotice(UUID playerUuid, byte[] fiveFieldNotice) { return false; }
            @Override public void message(UUID playerUuid, String message) {}
        });
    }

    @SuppressWarnings("unchecked")
    private static Map<MinecraftServer, QuestV2Loader> runtimeLoaders() throws Exception {
        Field field = QuestV2Runtime.class.getDeclaredField("LOADERS");
        field.setAccessible(true);
        return (Map<MinecraftServer, QuestV2Loader>) field.get(null);
    }
}
