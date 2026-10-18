package com.seggellion.britannia_mod.quest.v2;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class QuestV2ModeStoreTest {
    @TempDir Path temp;

    @Test
    void blankAndWhitespaceOnlyModeRecordsFailClosedWithoutChangingBytes() throws Exception {
        List<byte[]> malformedRecords = List.of(
                " ".getBytes(StandardCharsets.UTF_8),
                "\t".getBytes(StandardCharsets.UTF_8),
                "\n".getBytes(StandardCharsets.UTF_8),
                "   \n  \n".getBytes(StandardCharsets.UTF_8));

        for (int index = 0; index < malformedRecords.size(); index++) {
            Path directory = temp.resolve("whitespace-" + index);
            Files.createDirectories(directory);
            Path file = directory.resolve("players.log");
            byte[] original = malformedRecords.get(index);
            Files.write(file, original);

            assertThrows(IOException.class, () -> QuestV2ModeStore.readPlayers(directory),
                    "case " + index);
            assertArrayEquals(original, Files.readAllBytes(file), "case " + index);
        }
    }

    @Test
    void blankAndWhitespaceRecordsAmongCanonicalPlayersFailClosedWithoutChangingBytes() throws Exception {
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        List<byte[]> malformedRecords = List.of(
                (first + "\n\n" + second + "\n").getBytes(StandardCharsets.UTF_8),
                (first + "\n   \n").getBytes(StandardCharsets.UTF_8));

        for (int index = 0; index < malformedRecords.size(); index++) {
            Path directory = temp.resolve("mixed-" + index);
            Files.createDirectories(directory);
            Path file = directory.resolve("players.log");
            byte[] original = malformedRecords.get(index);
            Files.write(file, original);

            assertThrows(IOException.class, () -> QuestV2ModeStore.readPlayers(directory),
                    "case " + index);
            assertArrayEquals(original, Files.readAllBytes(file), "case " + index);
        }
    }

    @Test
    void absentZeroByteAndWriterSnapshotsRemainValid() throws Exception {
        Path absent = temp.resolve("absent");
        assertEquals(Set.of(), QuestV2ModeStore.readPlayers(absent));
        assertFalse(Files.exists(absent), "an absent read must create nothing");

        Path empty = temp.resolve("empty");
        Files.createDirectories(empty);
        Files.write(empty.resolve("players.log"), new byte[0]);
        assertEquals(Set.of(), QuestV2ModeStore.readPlayers(empty));
        assertEquals(0L, Files.size(empty.resolve("players.log")));

        Path written = temp.resolve("written");
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        QuestV2ModeStore store = new QuestV2ModeStore(written);
        store.activate(first);
        assertEquals(Set.of(first), QuestV2ModeStore.readPlayers(written));
        assertTrue(Files.readString(written.resolve("players.log"), StandardCharsets.UTF_8).endsWith("\n"));

        store.activate(second);
        assertEquals(Set.of(first, second), QuestV2ModeStore.readPlayers(written));
        String snapshot = Files.readString(written.resolve("players.log"), StandardCharsets.UTF_8);
        assertTrue(snapshot.endsWith("\n"));
        assertEquals(2, snapshot.lines().count());
    }

    @Test
    void noticeStoreStillRejectsBlankAndWhitespaceRecordsWithoutChangingBytes() throws Exception {
        for (byte[] original : List.of("\n".getBytes(StandardCharsets.UTF_8),
                "   \n".getBytes(StandardCharsets.UTF_8))) {
            Path directory = temp.resolve("notice-" + Integer.toHexString(java.util.Arrays.hashCode(original)));
            Files.createDirectories(directory);
            Path file = directory.resolve("delivered.log");
            Files.write(file, original);

            assertThrows(Exception.class, () -> new QuestV2NoticeStore(directory));
            assertArrayEquals(original, Files.readAllBytes(file));
        }
    }
}
