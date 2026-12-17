package com.seggellion.britannia_mod.quest.v2;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import com.google.gson.JsonObject;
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
        byte[] body = commandBody(identity, 0, "durable");
        assertTrue(first.enqueue(entry(player, identity, body, 0)));

        QuestV2QueueStore restarted = new QuestV2QueueStore(temp);
        assertEquals(identity, restarted.all().getFirst().replayIdentity());
        assertArrayEquals(body, restarted.all().getFirst().body());
        for (int index = 1; index < QuestV2QueueStore.MAX_PENDING_PER_PLAYER; index++) {
            UUID replay = UUID.randomUUID();
            assertTrue(restarted.enqueue(entry(player, replay, commandBody(replay, index, "choice-" + index), index)));
        }
        UUID replay = UUID.randomUUID();
        assertFalse(restarted.enqueue(entry(player, replay, commandBody(replay, 99, "refused"), 99)));
        assertEquals(64, restarted.all().size());
    }

    @Test
    void retryKeepsReplayIdentityAndRetirementIsDurable() throws Exception {
        QuestV2QueueStore store = new QuestV2QueueStore(temp);
        UUID replay = UUID.randomUUID();
        QuestV2QueueStore.Pending entry = entry(UUID.randomUUID(), replay, commandBody(replay, 0, "retry"), 0);
        store.enqueue(entry);
        store.retryLater(entry.localId(), 1_000);
        assertEquals(entry.replayIdentity(), store.all().getFirst().replayIdentity());
        assertArrayEquals(entry.body(), store.all().getFirst().body());
        assertTrue(store.retire(entry.localId()));
        assertTrue(new QuestV2QueueStore(temp).all().isEmpty());
    }

    @Test
    void rowanGiverDimensionAndPositionSurviveRetryAndRestart() throws Exception {
        QuestV2QueueStore store = new QuestV2QueueStore(temp);
        UUID player = UUID.randomUUID();
        UUID replay = UUID.randomUUID();
        UUID definition = UUID.randomUUID();
        QuestV2QueueStore.RowanGiver giver =
                new QuestV2QueueStore.RowanGiver("minecraft:the_nether", -413, 71, 902);
        QuestV2QueueStore.Pending acceptance = new QuestV2QueueStore.Pending(UUID.randomUUID(), player,
                QuestV2QueueStore.Kind.ACCEPTANCE, replay, acceptanceBody(player, replay, definition), 0, 0, giver);

        assertTrue(store.enqueue(acceptance));
        store.retryLater(acceptance.localId(), 1_000);

        QuestV2QueueStore.Pending reloaded = new QuestV2QueueStore(temp).all().getFirst();
        assertEquals(giver, reloaded.rowanGiver());
        assertEquals(replay, reloaded.replayIdentity());
        assertArrayEquals(acceptance.body(), reloaded.body());
        assertTrue(new QuestV2QueueStore(temp).hasPendingRowanAcceptance(player, definition));
        assertFalse(new QuestV2QueueStore(temp).hasPendingRowanAcceptance(player, UUID.randomUUID()));
        assertFalse(new QuestV2QueueStore(temp).hasPendingRowanAcceptance(UUID.randomUUID(), definition));
    }

    @Test
    void retryScheduleStartsImmediatelyThenBacksOffAndCapsAtFiveMinutes() throws Exception {
        QuestV2QueueStore store = new QuestV2QueueStore(temp);
        UUID replay = UUID.randomUUID();
        QuestV2QueueStore.Pending entry = entry(UUID.randomUUID(), replay, commandBody(replay, 0, "schedule"), 0);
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

    @Test
    void retryCounterSaturatesAtTheLargestAcceptedIntegerAndRemainsReloadable() throws Exception {
        QuestV2QueueStore store = new QuestV2QueueStore(temp);
        UUID player = UUID.randomUUID();
        UUID replay = UUID.randomUUID();
        QuestV2QueueStore.Pending maximum = new QuestV2QueueStore.Pending(UUID.randomUUID(), player,
                QuestV2QueueStore.Kind.COMMAND, replay, commandBody(replay, 0, "maximum"),
                Integer.MAX_VALUE, 0);
        assertTrue(store.enqueue(maximum));

        store.retryLater(maximum.localId(), 1_000_000);

        QuestV2QueueStore.Pending saturated = store.all().getFirst();
        assertEquals(Integer.MAX_VALUE, saturated.attempts());
        assertEquals(1_300_000, saturated.nextAttemptEpochMillis());
        assertEquals(Integer.MAX_VALUE, new QuestV2QueueStore(temp).all().getFirst().attempts());
    }

    @Test
    void retryCounterReachesTheLargestIntegerWithoutOverflow() throws Exception {
        QuestV2QueueStore store = new QuestV2QueueStore(temp);
        UUID replay = UUID.randomUUID();
        QuestV2QueueStore.Pending penultimate = new QuestV2QueueStore.Pending(UUID.randomUUID(),
                UUID.randomUUID(), QuestV2QueueStore.Kind.COMMAND, replay,
                commandBody(replay, 0, "penultimate"), Integer.MAX_VALUE - 1, 0);
        assertTrue(store.enqueue(penultimate));
        store.retryLater(penultimate.localId(), 2_000_000);
        assertEquals(Integer.MAX_VALUE, store.all().getFirst().attempts());
        assertEquals(2_300_000, store.all().getFirst().nextAttemptEpochMillis());
    }

    private static QuestV2QueueStore.Pending entry(UUID player, UUID identity, byte[] body, long due) {
        return new QuestV2QueueStore.Pending(UUID.randomUUID(), player, QuestV2QueueStore.Kind.COMMAND,
                identity, body, 0, due);
    }

    private static byte[] commandBody(UUID replay, long revision, String choice) {
        JsonObject body = new JsonObject();
        body.addProperty("contract_version", 2);
        body.addProperty("run_public_id", UUID.randomUUID().toString());
        body.addProperty("command_replay_identity", replay.toString());
        body.addProperty("request_uuid", UUID.randomUUID().toString());
        body.addProperty("expected_revision", revision);
        JsonObject command = new JsonObject();
        command.addProperty("kind", "choose");
        command.addProperty("choice_key", choice);
        body.add("command", command);
        return body.toString().getBytes(StandardCharsets.UTF_8);
    }

    private static byte[] acceptanceBody(UUID player, UUID replay, UUID definition) {
        JsonObject body = new JsonObject();
        body.addProperty("contract_version", 2);
        body.addProperty("player_uuid", player.toString());
        body.addProperty("quest_definition_public_id", definition.toString());
        body.addProperty("acceptance_replay_identity", replay.toString());
        return body.toString().getBytes(StandardCharsets.UTF_8);
    }
}
