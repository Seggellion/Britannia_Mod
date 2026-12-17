package com.seggellion.britannia_mod.quest.v2;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class QuestV2RowanAcceptanceStoreTest {
    @TempDir Path temp;

    @Test
    void acceptedRunRemainsPendingAcrossRestartUntilItsHookCompletes() throws Exception {
        UUID player = UUID.randomUUID();
        UUID run = UUID.randomUUID();
        QuestV2QueueStore.RowanGiver giver =
                new QuestV2QueueStore.RowanGiver("minecraft:overworld", 233, 64, -19);
        QuestV2RowanAcceptanceStore first = new QuestV2RowanAcceptanceStore(
                temp, true, QuestV2DurablePaths.realOperations());

        first.add(player, run, giver);

        QuestV2RowanAcceptanceStore restarted = new QuestV2RowanAcceptanceStore(
                temp, true, QuestV2DurablePaths.realOperations());
        assertEquals(giver, restarted.find(player, run).giver());
        restarted.complete(player, run);
        assertNull(new QuestV2RowanAcceptanceStore(
                temp, true, QuestV2DurablePaths.realOperations()).find(player, run));
    }
}
