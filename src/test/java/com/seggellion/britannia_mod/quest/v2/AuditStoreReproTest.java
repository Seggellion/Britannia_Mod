package com.seggellion.britannia_mod.quest.v2;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/** AUDIT REPRODUCTIONS. */
class AuditStoreReproTest {
    @TempDir Path temp;

    @Test void auditD1NonCanonicalNoticeLineIsRefusedOrHonoured() throws Exception {
        UUID player = UUID.randomUUID(), run = UUID.randomUUID();
        Path dir = temp.resolve("notices"); Files.createDirectories(dir);
        Files.writeString(dir.resolve("delivered.log"),
                player.toString().toUpperCase(Locale.ROOT) + " " + run + "\n", StandardCharsets.UTF_8);
        QuestV2NoticeStore store;
        try { store = new QuestV2NoticeStore(dir); } catch (Exception refused) { return; }
        assertTrue(store.delivered(player, run), "a loaded delivery proof must be honoured, not silently ignored");
    }

    @Test void auditD2ModeStoreRefusesNonCanonicalUuid() throws Exception {
        Path dir = temp.resolve("modes"); Files.createDirectories(dir);
        Files.writeString(dir.resolve("players.log"), "1-2-3-4-5\n", StandardCharsets.UTF_8);
        assertThrows(Exception.class, () -> QuestV2ModeStore.readPlayers(dir));
    }

    @Test void auditD4EveryDurableUuidMustBeExactCanonicalText() throws Exception {
        UUID player = UUID.randomUUID(), run = UUID.randomUUID();
        Path modes = temp.resolve("canonical-modes"); Files.createDirectories(modes);
        Files.writeString(modes.resolve("players.log"), player + "\n", StandardCharsets.UTF_8);
        assertEquals(java.util.Set.of(player), QuestV2ModeStore.readPlayers(modes));
        Files.writeString(modes.resolve("players.log"), player.toString().toUpperCase(Locale.ROOT) + "\n",
                StandardCharsets.UTF_8);
        assertThrows(Exception.class, () -> QuestV2ModeStore.readPlayers(modes));

        Path notices = temp.resolve("canonical-notices"); Files.createDirectories(notices);
        Path noticeFile = notices.resolve("delivered.log");
        Files.writeString(noticeFile, player + " " + run + "\n", StandardCharsets.UTF_8);
        assertTrue(new QuestV2NoticeStore(notices).delivered(player, run));
        byte[] uppercase = (player.toString().toUpperCase(Locale.ROOT) + " " + run + "\n")
                .getBytes(StandardCharsets.UTF_8);
        Files.write(noticeFile, uppercase);
        assertThrows(Exception.class, () -> new QuestV2NoticeStore(notices));
        assertArrayEquals(uppercase, Files.readAllBytes(noticeFile));

        Path followups = temp.resolve("canonical-followups"); Files.createDirectories(followups);
        Path followupFile = followups.resolve("pending.json");
        String canonical = "[{\"player_uuid\":\"" + player + "\",\"run_public_id\":\"" + run + "\"}]";
        Files.writeString(followupFile, canonical, StandardCharsets.UTF_8);
        assertEquals(List.of(run), new QuestV2FollowupStore(followups).runs(player));
        byte[] shortened = canonical.replace(player.toString(), "1-2-3-4-5").getBytes(StandardCharsets.UTF_8);
        Files.write(followupFile, shortened);
        assertThrows(Exception.class, () -> new QuestV2FollowupStore(followups));
        assertArrayEquals(shortened, Files.readAllBytes(followupFile));
    }

    @Test void auditD4DurableJsonNeverUsesLenientSyntaxAndFilesStayUnchanged() throws Exception {
        Path queue = temp.resolve("strict-queue"); Files.createDirectories(queue);
        byte[] queueBytes = "/*comment*/[]".getBytes(StandardCharsets.UTF_8);
        Files.write(queue.resolve("pending.json"), queueBytes);
        assertThrows(Exception.class, () -> new QuestV2QueueStore(queue));
        assertArrayEquals(queueBytes, Files.readAllBytes(queue.resolve("pending.json")));

        Path followups = temp.resolve("strict-followups"); Files.createDirectories(followups);
        byte[] followupBytes = "[{'player_uuid':'1-2-3-4-5','run_public_id':'1-2-3-4-5'}]"
                .getBytes(StandardCharsets.UTF_8);
        Files.write(followups.resolve("pending.json"), followupBytes);
        assertThrows(Exception.class, () -> new QuestV2FollowupStore(followups));
        assertArrayEquals(followupBytes, Files.readAllBytes(followups.resolve("pending.json")));
    }

    @Test void auditD4DurableQueueBodyAlsoUsesTheStrictReader() throws Exception {
        UUID player = UUID.randomUUID(), replay = UUID.randomUUID();
        String body = "{\"contract_version\":2,\"run_public_id\":\"" + UUID.randomUUID()
                + "\",\"command_replay_identity\":\"" + replay
                + "\",\"request_uuid\":\"" + UUID.randomUUID()
                + "\",\"expected_revision\":0,\"command\":{/*comment*/\"kind\":\"choose\",\"choice_key\":\"x\"}}";
        JsonObject entry = new JsonObject();
        entry.addProperty("local_id", UUID.randomUUID().toString());
        entry.addProperty("player_uuid", player.toString());
        entry.addProperty("kind", "COMMAND");
        entry.addProperty("replay_identity", replay.toString());
        entry.addProperty("body", Base64.getEncoder().encodeToString(body.getBytes(StandardCharsets.UTF_8)));
        entry.addProperty("attempts", 0); entry.addProperty("next_attempt_at", 0);
        JsonArray root = new JsonArray(); root.add(entry);
        Path queue = temp.resolve("strict-queue-body"); Files.createDirectories(queue);
        byte[] original = root.toString().getBytes(StandardCharsets.UTF_8);
        Files.write(queue.resolve("pending.json"), original);
        assertThrows(Exception.class, () -> new QuestV2QueueStore(queue));
        assertArrayEquals(original, Files.readAllBytes(queue.resolve("pending.json")));
    }

    @Test void round16ModeSaveUsesAtomicReplacementAndLeavesLiveSnapshotUntouchedOnFailure() throws Exception {
        Path directory = temp.resolve("round16-modes");
        Files.createDirectories(directory);
        UUID existing = UUID.randomUUID(), added = UUID.randomUUID();
        Path live = directory.resolve("players.log");
        byte[] original = (existing + "\n").getBytes(StandardCharsets.UTF_8);
        Files.write(live, original);
        Files.createDirectory(directory.resolve("players.log.tmp"));
        QuestV2ModeStore store = new QuestV2ModeStore(directory);

        assertThrows(java.io.IOException.class, () -> store.activate(added));
        assertArrayEquals(original, Files.readAllBytes(live));
        assertFalse(store.contains(added));
        assertEquals(java.util.Set.of(existing), new QuestV2ModeStore(directory).players());
    }

    @Test void round16NoticeSaveUsesAtomicReplacementAndLeavesLiveSnapshotUntouchedOnFailure() throws Exception {
        Path directory = temp.resolve("round16-notices");
        Files.createDirectories(directory);
        UUID player = UUID.randomUUID(), existing = UUID.randomUUID(), added = UUID.randomUUID();
        Path live = directory.resolve("delivered.log");
        byte[] original = (player + " " + existing + "\n").getBytes(StandardCharsets.UTF_8);
        Files.write(live, original);
        Files.createDirectory(directory.resolve("delivered.log.tmp"));
        QuestV2NoticeStore store = new QuestV2NoticeStore(directory);

        assertThrows(java.io.IOException.class, () -> store.markDelivered(player, added));
        assertArrayEquals(original, Files.readAllBytes(live));
        assertFalse(store.delivered(player, added));
        assertTrue(new QuestV2NoticeStore(directory).delivered(player, existing));
    }

    @Test void round16StoresIgnoreStaleTemporarySnapshotsAndStillFailClosedOnMalformedLiveData() throws Exception {
        UUID player = UUID.randomUUID(), run = UUID.randomUUID();
        Path modes = temp.resolve("round16-stale-modes"); Files.createDirectories(modes);
        Files.writeString(modes.resolve("players.log"), player + "\n", StandardCharsets.UTF_8);
        Files.writeString(modes.resolve("players.log.tmp"), "not-state", StandardCharsets.UTF_8);
        assertEquals(java.util.Set.of(player), new QuestV2ModeStore(modes).players());

        Path notices = temp.resolve("round16-stale-notices"); Files.createDirectories(notices);
        Files.writeString(notices.resolve("delivered.log"), player + " " + run + "\n", StandardCharsets.UTF_8);
        Files.writeString(notices.resolve("delivered.log.tmp"), "not-state", StandardCharsets.UTF_8);
        assertTrue(new QuestV2NoticeStore(notices).delivered(player, run));

        byte[] malformed = "malformed\n".getBytes(StandardCharsets.UTF_8);
        Files.write(notices.resolve("delivered.log"), malformed);
        assertThrows(Exception.class, () -> new QuestV2NoticeStore(notices));
        assertArrayEquals(malformed, Files.readAllBytes(notices.resolve("delivered.log")));
    }

    @Test void round16AtomicReplacementCompletesOneByteWritesBeforeForceAndMove() throws Exception {
        Path live = temp.resolve("atomic-one-byte.log");
        byte[] replacement = "complete replacement\n".getBytes(StandardCharsets.UTF_8);
        Files.writeString(live, "original\n", StandardCharsets.UTF_8);
        QuestV2AtomicFile.Operations system = QuestV2AtomicFile.systemOperations();
        java.util.concurrent.atomic.AtomicInteger writes = new java.util.concurrent.atomic.AtomicInteger();
        java.util.concurrent.atomic.AtomicBoolean forced = new java.util.concurrent.atomic.AtomicBoolean();
        java.util.concurrent.atomic.AtomicBoolean moved = new java.util.concurrent.atomic.AtomicBoolean();
        QuestV2AtomicFile.Operations oneByteOperations = new QuestV2AtomicFile.Operations() {
            @Override public QuestV2AtomicFile.DurableChannel open(Path temporary) throws java.io.IOException {
                QuestV2AtomicFile.DurableChannel delegate = system.open(temporary);
                return new QuestV2AtomicFile.DurableChannel() {
                    @Override public int write(ByteBuffer bytes) throws java.io.IOException {
                        int originalLimit = bytes.limit();
                        bytes.limit(Math.min(bytes.position() + 1, originalLimit));
                        try {
                            writes.incrementAndGet();
                            return delegate.write(bytes);
                        } finally {
                            bytes.limit(originalLimit);
                        }
                    }
                    @Override public void force() throws java.io.IOException {
                        delegate.force();
                        forced.set(true);
                    }
                    @Override public void close() throws java.io.IOException { delegate.close(); }
                };
            }
            @Override public void move(Path temporary, Path destination, boolean atomic) throws java.io.IOException {
                system.move(temporary, destination, atomic);
                moved.set(true);
            }
        };

        QuestV2AtomicFile.replace(live, replacement, oneByteOperations);

        assertEquals(replacement.length, writes.get());
        assertTrue(forced.get());
        assertTrue(moved.get());
        assertArrayEquals(replacement, Files.readAllBytes(live));
    }

    @Test void round16AtomicReplacementRefusesPartialZeroProgressForceAndMoveFailures() throws Exception {
        for (String failure : List.of("partial", "zero", "force", "move")) {
            Path live = temp.resolve("atomic-" + failure + ".log");
            byte[] original = "original\n".getBytes(StandardCharsets.UTF_8);
            byte[] replacement = "replacement\n".getBytes(StandardCharsets.UTF_8);
            Files.write(live, original);

            assertThrows(java.io.IOException.class,
                    () -> QuestV2AtomicFile.replace(live, replacement, failingOperations(failure)), failure);
            assertArrayEquals(original, Files.readAllBytes(live), failure);

            QuestV2AtomicFile.replace(live, replacement);
            assertArrayEquals(replacement, Files.readAllBytes(live), failure + " retry");
        }
    }

    @Test void round16NoticeStorePartialAndForceFailuresRecoverAndReloadEveryProof() throws Exception {
        for (String failure : List.of("partial", "force")) {
            Path directory = temp.resolve("notice-recovery-" + failure); Files.createDirectories(directory);
            UUID player = UUID.randomUUID(), earlier = UUID.randomUUID(), added = UUID.randomUUID();
            Path live = directory.resolve("delivered.log");
            byte[] original = (player + " " + earlier + "\n").getBytes(StandardCharsets.UTF_8);
            Files.write(live, original);
            QuestV2NoticeStore store = new QuestV2NoticeStore(directory, true, failOnceOperations(failure));

            assertThrows(java.io.IOException.class, () -> store.markDelivered(player, added), failure);
            assertArrayEquals(original, Files.readAllBytes(live), failure);
            assertFalse(store.delivered(player, added), failure);

            store.markDelivered(player, added);
            assertTrue(store.delivered(player, added), failure + " retry");
            QuestV2NoticeStore restarted = new QuestV2NoticeStore(directory);
            assertTrue(restarted.delivered(player, earlier), failure + " earlier reload");
            assertTrue(restarted.delivered(player, added), failure + " added reload");
        }
    }

    private static QuestV2AtomicFile.Operations failingOperations(String failure) {
        return new QuestV2AtomicFile.Operations() {
            @Override public QuestV2AtomicFile.DurableChannel open(Path temporary) {
                return new QuestV2AtomicFile.DurableChannel() {
                    private int writes;
                    @Override public int write(ByteBuffer bytes) throws java.io.IOException {
                        if (failure.equals("zero")) return 0;
                        if (failure.equals("partial") && writes++ > 0) throw new java.io.IOException("partial write");
                        int count = failure.equals("partial") ? Math.min(3, bytes.remaining()) : bytes.remaining();
                        bytes.position(bytes.position() + count);
                        return count;
                    }
                    @Override public void force() throws java.io.IOException {
                        if (failure.equals("force")) throw new java.io.IOException("force failed");
                    }
                    @Override public void close() {}
                };
            }
            @Override public void move(Path temporary, Path live, boolean atomic) throws java.io.IOException {
                throw new java.io.IOException(failure.equals("move") ? "move failed" : "unexpected move");
            }
        };
    }

    private static QuestV2AtomicFile.Operations failOnceOperations(String failure) {
        java.util.concurrent.atomic.AtomicBoolean fail = new java.util.concurrent.atomic.AtomicBoolean(true);
        QuestV2AtomicFile.Operations system = QuestV2AtomicFile.systemOperations();
        return new QuestV2AtomicFile.Operations() {
            @Override public QuestV2AtomicFile.DurableChannel open(Path temporary) throws java.io.IOException {
                if (!fail.getAndSet(false)) return system.open(temporary);
                return new QuestV2AtomicFile.DurableChannel() {
                    private int writes;
                    @Override public int write(ByteBuffer bytes) throws java.io.IOException {
                        if (failure.equals("partial") && writes++ > 0) throw new java.io.IOException("partial write");
                        int count = failure.equals("partial") ? Math.min(3, bytes.remaining()) : bytes.remaining();
                        bytes.position(bytes.position() + count); return count;
                    }
                    @Override public void force() throws java.io.IOException {
                        if (failure.equals("force")) throw new java.io.IOException("force failed");
                    }
                    @Override public void close() {}
                };
            }
            @Override public void move(Path temporary, Path live, boolean atomic) throws java.io.IOException {
                system.move(temporary, live, atomic);
            }
        };
    }
}
