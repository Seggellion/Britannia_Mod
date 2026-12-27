package com.seggellion.britannia_mod.quest.action;

import com.seggellion.britannia_mod.quest.v2.*;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;
import java.nio.charset.StandardCharsets;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class QuestV2ObservationsTest {
    @Test void releasedRequirementsSubscribeOnlyToOpenActionAndReferenceKey() throws Exception {
        try (var stream = getClass().getResourceAsStream("/quest_platform_contract/v2-r2/requirements.json")) {
            var fixture = com.google.gson.JsonParser.parseString(new String(Objects.requireNonNull(stream).readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
            var requirements = QuestV2Protocol.parseRequirements(fixture.get("open").toString().getBytes(StandardCharsets.UTF_8));
            assertEquals(1, requirements.objectives().stream().filter(r -> QuestV2Observations.subscribes(r, QuestAction.CROP_HARVEST)).count());
            assertEquals(0, requirements.objectives().stream().filter(r -> QuestV2Observations.subscribes(r, QuestAction.CROP_PLANT)).count());
            var open = requirements.objectives().getFirst();
            var closed = new QuestV2Models.Requirement(open.publicId(), open.objectiveType(), open.referenceType(), open.referenceKey(),
                    open.quantity(), open.comparator(), open.progressPolicy(), null, false, null);
            assertFalse(QuestV2Observations.subscribes(closed, QuestAction.CROP_HARVEST));
        }
    }

    @Test void persistentOutboxKeepsIdentityActivationAndBytesAcrossRetryAndNeverEvictsV2Rows() {
        var store = new QuestActionOutboxStore(); UUID player = UUID.randomUUID();
        var first = row(player); store.record(first);
        for (int i = 1; i < 64; i++) assertEquals(QuestActionOutboxStore.RecordOutcome.CREATED, store.record(row(player)));
        assertEquals(QuestActionOutboxStore.RecordOutcome.FULL, store.record(row(player)));
        var legacy = new QuestActionOutboxEntry(row(player).event(), 0, 1, 0, "");
        assertEquals(QuestActionOutboxStore.RecordOutcome.FULL, store.record(legacy));
        var reloaded = QuestActionOutboxStore.load(store.save(new CompoundTag(), null), null);
        assertEquals(first, reloaded.find(first.eventUuid()).orElseThrow());
        var retry = reloaded.find(first.eventUuid()).orElseThrow().withFailure("timeout", 100).dueNow();
        assertArrayEquals(QuestV2Observations.encode(first), QuestV2Observations.encode(retry));
        assertEquals(first.v2().activation(), retry.v2().activation());
        assertTrue(reloaded.entriesFor(UUID.randomUUID()).isEmpty());
        assertEquals(64, reloaded.entriesFor(player).size());
    }

    @Test void onlyCorrelatedTerminalEnvelopesRetireObservations() {
        var row = row(UUID.randomUUID());
        for (int status : List.of(204, 404, 409)) {
            assertThrows(RuntimeException.class, () -> QuestV2Observations.validateAnswer(row, status, "<html>route missing</html>".getBytes(StandardCharsets.UTF_8)));
            assertThrows(RuntimeException.class, () -> QuestV2Observations.validateAnswer(row, status, "{}".getBytes(StandardCharsets.UTF_8)));
        }
        for (var pair : Map.of(400, "invalid_request", 404, "not_found", 409, "conflict", 422, "unsupported_capability").entrySet()) {
            var answer = new com.google.gson.JsonObject();
            answer.addProperty("contract_version", 2); answer.addProperty("request_uuid", row.v2().request().toString());
            answer.addProperty("run_public_id", row.v2().run().toString()); answer.addProperty("run_revision", 1);
            answer.addProperty("result", "refused"); answer.addProperty("reason", pair.getValue());
            assertDoesNotThrow(() -> QuestV2Observations.validateAnswer(row, pair.getKey(), answer.toString().getBytes(StandardCharsets.UTF_8)));
            assertThrows(RuntimeException.class, () -> QuestV2Observations.validateAnswer(row, 204, answer.toString().getBytes(StandardCharsets.UTF_8)));
            answer.addProperty("request_uuid", UUID.randomUUID().toString());
            assertThrows(RuntimeException.class, () -> QuestV2Observations.validateAnswer(row, pair.getKey(), answer.toString().getBytes(StandardCharsets.UTF_8)));
        }
        for (var pair : Map.of(401, "unauthorized", 403, "server_not_authorized").entrySet()) {
            var answer = new com.google.gson.JsonObject(); answer.addProperty("error", pair.getValue());
            assertDoesNotThrow(() -> QuestV2Observations.validateAnswer(row, pair.getKey(), answer.toString().getBytes(StandardCharsets.UTF_8)));
            answer.addProperty("extra", true);
            assertThrows(RuntimeException.class, () -> QuestV2Observations.validateAnswer(row, pair.getKey(), answer.toString().getBytes(StandardCharsets.UTF_8)));
        }
    }

    /** Contract 3.4: Rails omits run_revision when it could not identify the run, but still echoes the run. */
    @Test void refusalsWithoutARevisionRetireActionsAndOtherPartialEnvelopesDoNot() {
        var row = row(UUID.randomUUID());
        for (var pair : Map.of(400, "invalid_request", 404, "not_found", 409, "conflict", 422, "unsupported_capability").entrySet()) {
            var answer = new com.google.gson.JsonObject();
            answer.addProperty("contract_version", 2); answer.addProperty("request_uuid", row.v2().request().toString());
            answer.addProperty("result", "refused"); answer.addProperty("reason", pair.getValue());
            assertThrows(RuntimeException.class, () -> validate(row, pair.getKey(), answer), "no run to correlate");
            answer.addProperty("run_revision", 1);
            assertThrows(RuntimeException.class, () -> validate(row, pair.getKey(), answer), "a revision without its run");
            answer.addProperty("run_public_id", row.v2().run().toString());
            assertDoesNotThrow(() -> validate(row, pair.getKey(), answer));
            answer.addProperty("run_revision", -1);
            assertThrows(RuntimeException.class, () -> validate(row, pair.getKey(), answer), "a negative revision");
            answer.remove("run_revision");
            assertDoesNotThrow(() -> validate(row, pair.getKey(), answer), pair.getValue());
            answer.addProperty("run_public_id", UUID.randomUUID().toString());
            assertThrows(RuntimeException.class, () -> validate(row, pair.getKey(), answer), "another run");
            answer.addProperty("run_public_id", row.v2().run().toString());
            answer.remove("request_uuid");
            assertThrows(RuntimeException.class, () -> validate(row, pair.getKey(), answer), "no request to correlate");
        }
    }

    /** The definite refusals captured from the real Rails endpoint, for an action row with the same identities. */
    @Test void capturedRailsRefusalsRetireActions() throws Exception {
        int checked = 0, withoutRevision = 0;
        try (var stream = getClass().getResourceAsStream("/quest_v2_wire/kill_answers.json")) {
            var file = com.google.gson.JsonParser.parseString(new String(Objects.requireNonNull(stream).readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
            for (var value : file.getAsJsonArray("answers")) {
                int status = value.getAsJsonObject().get("status").getAsInt();
                if (!Set.of(400, 404, 409).contains(status)) continue;
                var request = com.google.gson.JsonParser.parseString(value.getAsJsonObject().get("request_body").getAsString()).getAsJsonObject();
                var response = com.google.gson.JsonParser.parseString(value.getAsJsonObject().get("response_body").getAsString()).getAsJsonObject();
                var row = new QuestActionOutboxEntry(row(UUID.randomUUID()).event(), 0, 1, 0, "", new QuestActionOutboxEntry.V2Target(
                        UUID.fromString(request.get("run_public_id").getAsString()), UUID.randomUUID(), UUID.randomUUID(),
                        UUID.fromString(request.get("request_uuid").getAsString())));
                assertDoesNotThrow(() -> validate(row, status, response), value.getAsJsonObject().get("name").getAsString());
                checked++;
                if (!response.has("run_revision")) withoutRevision++;
            }
        }
        assertEquals(6, checked);
        assertEquals(4, withoutRevision);
    }

    private static void validate(QuestActionOutboxEntry row, int status, com.google.gson.JsonObject answer) {
        QuestV2Observations.validateAnswer(row, status, answer.toString().getBytes(StandardCharsets.UTF_8));
    }

    /** The receipt shapes action observations accepted before kills existed, and must keep accepting. */
    @Test void actionReceiptEdgeCasesAreUnchangedByKillObservations() {
        var row = row(UUID.randomUUID());
        for (String revision : List.of("0", "999999999999999999")) {
            assertDoesNotThrow(() -> QuestV2Observations.validateAnswer(row, 200, receipt(row, revision, null)), revision);
        }
        for (String revision : List.of("1000000000000000000", "1.0", "1e2", "-1", "\"4\"", "null")) {
            assertThrows(RuntimeException.class,
                    () -> QuestV2Observations.validateAnswer(row, 200, receipt(row, revision, null)), revision);
        }
        for (String original : List.of("80000000-0000-4000-8000-00000000000A", "1-1-1-1-1")) {
            assertDoesNotThrow(() -> QuestV2Observations.validateAnswer(row, 200, receipt(row, "4", original)), original);
        }
        assertThrows(RuntimeException.class,
                () -> QuestV2Observations.validateAnswer(row, 200, receipt(row, "4", "not-a-uuid")));
    }

    private static byte[] receipt(QuestActionOutboxEntry row, String revision, String original) {
        return ("{\"contract_version\":2,\"run_public_id\":\"" + row.v2().run() + "\",\"event_uuid\":\""
                + row.eventUuid() + "\",\"request_uuid\":\"" + row.v2().request() + "\",\"result\":\"applied\","
                + "\"run_revision\":" + revision + ",\"replayed\":" + (original != null)
                + (original == null ? "" : ",\"original_request_uuid\":\"" + original + "\"") + "}")
                .getBytes(StandardCharsets.UTF_8);
    }

    private static QuestActionOutboxEntry row(UUID player) {
        var event = new QuestActionEvent(UUID.randomUUID(), player, QuestAction.DIRT_GATHER,
                "2026-10-18T00:00:00Z", "minecraft:overworld", 0, 0, 0,
                QuestActionSubject.builder().text("item_id", "minecraft:dirt").build(), null);
        return new QuestActionOutboxEntry(event, 0, 1, 0, "", new QuestActionOutboxEntry.V2Target(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID()));
    }
}
