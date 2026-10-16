package com.seggellion.britannia_mod.quest.v2;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class QuestV2QueueStoreTest {
    @TempDir Path temp;

    @Test
    void identityAndExactBodySurviveRestartAndQueueRefusesSixtyFifthIntent() throws Exception {
        QuestV2QueueStore first = new QuestV2QueueStore(temp);
        UUID player = UUID.randomUUID();
        UUID identity = UUID.randomUUID();
        byte[] body = "{\"identity\":\"durable\"}".getBytes(StandardCharsets.UTF_8);
        assertTrue(first.enqueue(entry(player, identity, body, 0)));

        QuestV2QueueStore restarted = new QuestV2QueueStore(temp);
        assertEquals(identity, restarted.all().getFirst().replayIdentity());
        assertArrayEquals(body, restarted.all().getFirst().body());
        for (int index = 1; index < QuestV2QueueStore.MAX_PENDING_PER_PLAYER; index++) {
            assertTrue(restarted.enqueue(entry(player, UUID.randomUUID(), new byte[]{(byte) index}, index)));
        }
        assertFalse(restarted.enqueue(entry(player, UUID.randomUUID(), new byte[]{99}, 99)));
        assertEquals(64, restarted.all().size());
    }

    @Test
    void retryKeepsReplayIdentityAndRetirementIsDurable() throws Exception {
        QuestV2QueueStore store = new QuestV2QueueStore(temp);
        QuestV2QueueStore.Pending entry = entry(UUID.randomUUID(), UUID.randomUUID(), new byte[]{1,2,3}, 0);
        store.enqueue(entry);
        store.retryLater(entry.localId(), 1_000);
        assertEquals(entry.replayIdentity(), store.all().getFirst().replayIdentity());
        assertArrayEquals(entry.body(), store.all().getFirst().body());
        assertTrue(store.retire(entry.localId()));
        assertTrue(new QuestV2QueueStore(temp).all().isEmpty());
    }

    @Test
    void retryScheduleStartsImmediatelyThenBacksOffAndCapsAtFiveMinutes() throws Exception {
        QuestV2QueueStore store = new QuestV2QueueStore(temp);
        QuestV2QueueStore.Pending entry = entry(UUID.randomUUID(), UUID.randomUUID(), new byte[]{1}, 0);
        assertTrue(store.enqueue(entry));
        long now = 1_000_000;
        long[] delays = {0, 10_000, 30_000, 60_000, 120_000, 300_000, 300_000};

        for (int index = 0; index < delays.length; index++) {
            store.retryLater(entry.localId(), now);
            QuestV2QueueStore.Pending retried = store.all().getFirst();
            assertEquals(index + 1, retried.attempts());
            assertEquals(now + delays[index], retried.nextAttemptEpochMillis(), "retry " + (index + 1));
        }
    }

    private static QuestV2QueueStore.Pending entry(UUID player, UUID identity, byte[] body, long due) {
        return new QuestV2QueueStore.Pending(UUID.randomUUID(), player, QuestV2QueueStore.Kind.COMMAND,
                identity, body, 0, due);
    }
}
