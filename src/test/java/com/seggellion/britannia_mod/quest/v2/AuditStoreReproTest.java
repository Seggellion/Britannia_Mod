package com.seggellion.britannia_mod.quest.v2;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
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
}
