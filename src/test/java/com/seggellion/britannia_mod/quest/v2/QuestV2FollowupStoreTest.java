package com.seggellion.britannia_mod.quest.v2;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class QuestV2FollowupStoreTest {
    @TempDir Path temp;

    @Test
    void failedAddDoesNotCommitMemoryAndCanBeRetriedDurably() throws Exception {
        QuestV2FollowupStore store = new QuestV2FollowupStore(temp);
        UUID player = UUID.randomUUID(), run = UUID.randomUUID();
        Path blocker = temp.resolve("pending.json.tmp");
        Files.createDirectory(blocker);

        assertThrows(IOException.class, () -> store.add(player, run));
        assertEquals(List.of(), store.runs(player));

        Files.delete(blocker);
        store.add(player, run);
        assertEquals(List.of(run), new QuestV2FollowupStore(temp).runs(player));
    }

    @Test
    void failedCompletionLeavesMemoryAndDiskPendingUntilRetrySucceeds() throws Exception {
        QuestV2FollowupStore store = new QuestV2FollowupStore(temp);
        UUID player = UUID.randomUUID(), run = UUID.randomUUID();
        store.add(player, run);
        Path blocker = temp.resolve("pending.json.tmp");
        Files.createDirectory(blocker);

        assertThrows(IOException.class, () -> store.complete(player, run));
        assertEquals(List.of(run), store.runs(player));
        assertEquals(List.of(run), new QuestV2FollowupStore(temp).runs(player));

        Files.delete(blocker);
        store.complete(player, run);
        assertEquals(List.of(), new QuestV2FollowupStore(temp).runs(player));
    }
}
