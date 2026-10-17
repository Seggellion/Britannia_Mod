package com.seggellion.britannia_mod.quest.v2;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

class QuestV2QueueStoreValidationTest {
    private static final UUID PLAYER = UUID.fromString("a0000000-0000-4000-8000-000000000001");
    private static final UUID REPLAY = UUID.fromString("b0000000-0000-4000-8000-000000000001");
    private static final UUID RUN = UUID.fromString("30000000-0000-4000-8000-000000000001");
    private static final UUID REQUEST = UUID.fromString("40000000-0000-4000-8000-000000000001");

    @TempDir Path temp;

    @Test
    void acceptanceWithEmptyObjectBodyFailsClosedAndPreservesExactFileBytes() throws Exception {
        assertMalformed(queue(entryJson("ACCEPTANCE", REPLAY, "{}", 0, 0)));
    }

    @TestFactory
    Stream<DynamicTest> malformedCommandBodiesFailClosed() {
        List<MalformedCase> cases = List.of(
                bodyCase("missing field", body -> { body.remove("request_uuid"); return body; }),
                bodyCase("wrong field", body -> { body.remove("run_public_id"); body.addProperty("wrong", RUN.toString()); return body; }),
                bodyCase("non-choose command", body -> { body.getAsJsonObject("command").addProperty("kind", "abandon"); return body; }),
                bodyCase("replay identity mismatch", body -> { body.addProperty("command_replay_identity", UUID.randomUUID().toString()); return body; }),
                bodyCase("negative expected revision", body -> { body.addProperty("expected_revision", -1); return body; }),
                bodyCase("fractional expected revision", body -> { body.addProperty("expected_revision", 1.5); return body; }),
                bodyCase("empty choice key", body -> { body.getAsJsonObject("command").addProperty("choice_key", ""); return body; }),
                bodyCase("oversized choice key", body -> { body.getAsJsonObject("command").addProperty("choice_key", "x".repeat(257)); return body; }),
                bodyCase("extra command field", body -> { body.getAsJsonObject("command").addProperty("extra", true); return body; }),
                bodyCase("string contract version", body -> { body.addProperty("contract_version", "2"); return body; })
        );
        return cases.stream().map(testCase -> DynamicTest.dynamicTest(testCase.name(),
                () -> assertMalformed(queue(testCase.entry()))));
    }

    @TestFactory
    Stream<DynamicTest> malformedEntryMetadataFailsClosed() {
        List<MalformedCase> cases = List.of(
                entryCase("unknown kind", item -> { item.addProperty("kind", "ABANDON"); return item; }),
                entryCase("extra field", item -> { item.addProperty("extra", true); return item; }),
                entryCase("negative attempts", item -> { item.addProperty("attempts", -1); return item; }),
                entryCase("fractional attempts", item -> { item.addProperty("attempts", 0.5); return item; }),
                entryCase("negative next attempt", item -> { item.addProperty("next_attempt_at", -1); return item; }),
                entryCase("fractional next attempt", item -> { item.addProperty("next_attempt_at", 0.5); return item; }),
                entryCase("noncanonical local id", item -> { item.addProperty("local_id", item.get("local_id").getAsString().toUpperCase()); return item; }),
                entryCase("noncanonical player id", item -> { item.addProperty("player_uuid", item.get("player_uuid").getAsString().toUpperCase()); return item; }),
                entryCase("noncanonical replay id", item -> { item.addProperty("replay_identity", item.get("replay_identity").getAsString().toUpperCase()); return item; }),
                entryCase("noncanonical base64", item -> { item.addProperty("body", "e30"); return item; }),
                entryCase("body is not JSON object", item -> { item.addProperty("body", Base64.getEncoder().encodeToString("[]".getBytes(StandardCharsets.UTF_8))); return item; }),
                entryCase("body is not UTF-8", item -> { item.addProperty("body", Base64.getEncoder().encodeToString(new byte[]{(byte) 0xc3, (byte) 0x28})); return item; })
        );
        return cases.stream().map(testCase -> DynamicTest.dynamicTest(testCase.name(),
                () -> assertMalformed(queue(testCase.entry()))));
    }

    @Test
    void duplicateLocalAndReplayIdentitiesFailClosed() throws Exception {
        JsonObject first = entryJson("COMMAND", REPLAY, validCommandJson(REPLAY).toString(), 0, 0);
        UUID secondReplay = UUID.randomUUID();
        JsonObject duplicateLocal = entryJson("COMMAND", secondReplay,
                validCommandJson(secondReplay).toString(), 0, 0);
        duplicateLocal.addProperty("local_id", first.get("local_id").getAsString());
        assertMalformed(queue(first, duplicateLocal));

        JsonObject duplicateReplay = entryJson("COMMAND", REPLAY, validCommandJson(REPLAY).toString(), 0, 0);
        duplicateReplay.addProperty("local_id", UUID.randomUUID().toString());
        assertMalformed(queue(first, duplicateReplay));
    }

    @Test
    void sixtyFifthStoredEntryForOnePlayerFailsClosed() throws Exception {
        JsonArray entries = new JsonArray();
        for (int index = 0; index <= QuestV2QueueStore.MAX_PENDING_PER_PLAYER; index++) {
            UUID replay = UUID.randomUUID();
            entries.add(entryJson("COMMAND", replay, validCommandJson(replay).toString(), 0, index));
        }
        assertMalformed(entries);
    }

    @Test
    void validEntryFollowedByMalformedEntryInstallsNothingAndPreservesBytes() throws Exception {
        JsonObject valid = entryJson("COMMAND", REPLAY, validCommandJson(REPLAY).toString(), 0, 0);
        JsonObject malformed = entryJson("ACCEPTANCE", UUID.randomUUID(), "{}", 0, 0);
        assertMalformed(queue(valid, malformed));
    }

    @Test
    void heldIsAnOptionalStrictBooleanAndHeldEntriesStillConsumeCapacity() throws Exception {
        JsonArray heldEntries = new JsonArray();
        for (int index = 0; index < QuestV2QueueStore.MAX_PENDING_PER_PLAYER; index++) {
            UUID replay = UUID.randomUUID();
            JsonObject held = entryJson("COMMAND", replay, validCommandJson(replay).toString(), 0, index);
            held.addProperty("held", true);
            heldEntries.add(held);
        }
        Files.writeString(temp.resolve("pending.json"), heldEntries.toString(), StandardCharsets.UTF_8);
        QuestV2QueueStore loaded = new QuestV2QueueStore(temp);
        assertEquals(QuestV2QueueStore.MAX_PENDING_PER_PLAYER, loaded.all().size());
        assertFalse(loaded.canEnqueue(PLAYER));

        for (JsonObject invalid : List.of(
                heldEntryWith("true"), heldEntryWith(1), heldEntryWithNull())) {
            assertMalformed(queue(invalid));
        }

        JsonObject legacy = entryJson("COMMAND", REPLAY, validCommandJson(REPLAY).toString(), 0, 0);
        Files.writeString(temp.resolve("pending.json"), queue(legacy).toString(), StandardCharsets.UTF_8);
        assertEquals(1, new QuestV2QueueStore(temp).all().size(), "missing held must default to false");
    }

    private static JsonObject heldEntryWith(Object value) {
        UUID replay = UUID.randomUUID();
        JsonObject entry = entryJson("COMMAND", replay, validCommandJson(replay).toString(), 0, 0);
        if (value instanceof String text) entry.addProperty("held", text);
        else if (value instanceof Number number) entry.addProperty("held", number);
        else entry.add("held", com.google.gson.JsonNull.INSTANCE);
        return entry;
    }

    private static JsonObject heldEntryWithNull() {
        return heldEntryWith(null);
    }

    private MalformedCase bodyCase(String name, UnaryOperator<JsonObject> mutation) {
        JsonObject body = mutation.apply(validCommandJson(REPLAY));
        return new MalformedCase(name, entryJson("COMMAND", REPLAY, body.toString(), 0, 0));
    }

    private MalformedCase entryCase(String name, UnaryOperator<JsonObject> mutation) {
        JsonObject item = entryJson("COMMAND", REPLAY, validCommandJson(REPLAY).toString(), 0, 0);
        return new MalformedCase(name, mutation.apply(item));
    }

    private void assertMalformed(JsonArray entries) throws Exception {
        Path file = temp.resolve("pending.json");
        byte[] original = (" \r\n" + entries + "\n").getBytes(StandardCharsets.UTF_8);
        Files.write(file, original);
        assertThrows(IOException.class, () -> new QuestV2QueueStore(temp));
        assertArrayEquals(original, Files.readAllBytes(file), "failed load must preserve pending.json byte-for-byte");
    }

    private static JsonArray queue(JsonObject... entries) {
        JsonArray root = new JsonArray();
        for (JsonObject entry : entries) root.add(entry);
        return root;
    }

    private static JsonObject entryJson(String kind, UUID replay, String body, Number attempts, Number nextAttempt) {
        JsonObject item = new JsonObject();
        item.addProperty("local_id", UUID.randomUUID().toString());
        item.addProperty("player_uuid", PLAYER.toString());
        item.addProperty("kind", kind);
        item.addProperty("replay_identity", replay.toString());
        item.addProperty("body", Base64.getEncoder().encodeToString(body.getBytes(StandardCharsets.UTF_8)));
        item.addProperty("attempts", attempts);
        item.addProperty("next_attempt_at", nextAttempt);
        return item;
    }

    private static JsonObject validCommandJson(UUID replay) {
        JsonObject body = new JsonObject();
        body.addProperty("contract_version", 2);
        body.addProperty("run_public_id", RUN.toString());
        body.addProperty("command_replay_identity", replay.toString());
        body.addProperty("request_uuid", REQUEST.toString());
        body.addProperty("expected_revision", 0);
        JsonObject command = new JsonObject();
        command.addProperty("kind", "choose");
        command.addProperty("choice_key", "choice");
        body.add("command", command);
        return body;
    }

    private record MalformedCase(String name, JsonObject entry) {}
}
