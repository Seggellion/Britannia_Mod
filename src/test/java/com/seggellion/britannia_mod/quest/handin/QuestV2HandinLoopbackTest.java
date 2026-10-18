package com.seggellion.britannia_mod.quest.handin;

import com.google.gson.*;
import com.seggellion.britannia_mod.quest.v2.QuestV2Client;
import com.seggellion.britannia_mod.server.http.RailsApiUrlResolver;
import com.sun.net.httpserver.HttpServer;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;
import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

/** Released D-0116 answers cross a real HTTP boundary after ledger serialization. */
class QuestV2HandinLoopbackTest {
    @Test void refusalsRequireClosedFieldsCorrelatedRunRevisionAndMatchingStatus() throws Exception {
        var row = prepared();
        for (var pair : Map.of("conflict", 409, "evidence_rejected", 422, "not_found", 404).entrySet()) {
            JsonObject valid = fixture("result_" + pair.getKey());
            valid.addProperty("request_uuid", row.requestUuid().toString());
            if (valid.has("run_public_id")) valid.addProperty("run_public_id", row.v2().run().toString());
            assertDoesNotThrow(() -> QuestV2HandinProtocol.answer(pair.getValue(), bytes(valid), row, false));
            for (int status : List.of(200, 204, 400, 404, 409, 422)) {
                if (status != pair.getValue()) assertThrows(RuntimeException.class,
                        () -> QuestV2HandinProtocol.answer(status, bytes(valid), row, false));
            }
            for (String mutation : List.of("request", "run", "revision", "missing_revision", "extra")) {
                var invalid = valid.deepCopy();
                invalid.addProperty("run_public_id", row.v2().run().toString()); invalid.addProperty("run_revision", 0);
                switch (mutation) {
                    case "request" -> invalid.addProperty("request_uuid", UUID.randomUUID().toString());
                    case "run" -> invalid.addProperty("run_public_id", UUID.randomUUID().toString());
                    case "revision" -> invalid.addProperty("run_revision", "0");
                    case "missing_revision" -> invalid.remove("run_revision");
                    case "extra" -> invalid.addProperty("unexpected", true);
                }
                assertThrows(RuntimeException.class, () -> QuestV2HandinProtocol.answer(pair.getValue(), bytes(invalid), row, false), mutation);
            }
        }
    }
    @Test void reconcileRejectsEveryMalformedShapeAndCorrelationBeforeRecovery() throws Exception {
        var row = prepared();
        for (String mutation : List.of("required", "refund", "reason", "extra", "reason_value", "handin", "items", "count", "order", "index", "handin_array", "refund_array")) {
            var answer = reconcileFixture(QuestV2HandinRecovery.Outcome.CANCELLED_REFUNDED, row);
            var entry = answer.getAsJsonArray("handins").get(0).getAsJsonObject();
            switch (mutation) {
                case "required" -> { entry.addProperty("outcome", "consumed"); entry.remove("refund_delivery_uuid"); entry.remove("cancelled_reason"); entry.remove("required_items"); }
                case "refund" -> entry.remove("refund_delivery_uuid");
                case "reason" -> entry.remove("cancelled_reason");
                case "extra" -> entry.addProperty("extra", true);
                case "reason_value" -> entry.addProperty("cancelled_reason", "invented");
                case "handin" -> entry.addProperty("handin_uuid", UUID.randomUUID().toString());
                case "items" -> entry.getAsJsonArray("required_items").get(0).getAsJsonObject().addProperty("count", 99);
                case "count" -> answer.getAsJsonArray("handins").add(entry.deepCopy());
                case "order" -> { var wrong = entry.deepCopy(); wrong.addProperty("handin_uuid", UUID.randomUUID().toString()); var entries = new JsonArray(); entries.add(wrong); entries.add(entry); answer.add("handins", entries); }
                case "index" -> entry.getAsJsonArray("removed_items").get(0).getAsJsonObject().addProperty("requirement_index", 1);
                case "handin_array", "refund_array" -> { String key = mutation.equals("handin_array") ? "handin_uuid" : "refund_delivery_uuid"; var array = new JsonArray(); array.add(entry.get(key)); entry.add(key, array); }
            }
            assertThrows(RuntimeException.class, () -> QuestV2HandinProtocol.answer(200, bytes(answer), row, true), mutation);
        }
    }

    private static byte[] bytes(JsonObject object) { return object.toString().getBytes(StandardCharsets.UTF_8); }

    @Test void preparationAndEveryRecoveryColumnSurviveLedgerReloadAndLoopback() throws Exception {
        try (Rails rails = new Rails()) {
            for (var outcome : QuestV2HandinRecovery.Outcome.values()) {
                for (boolean removed : List.of(false, true)) {
                    var row = prepared();
                    if (removed) row = row.withRemovalIntent(row.v2().required(), 2).withRemovedLocally(3).withConfirming(4);
                    var restored = reload(row);
                    assertEquals(row, restored);
                    rails.reply = reconcileFixture(outcome, restored);
                    var response = rails.client.reconcileV2(null, restored).get(5, TimeUnit.SECONDS);
                    var body = QuestV2HandinProtocol.answer(response.status(), response.body(), restored, true);
                    var remote = body.getAsJsonArray("handins").get(0).getAsJsonObject();
                    var proof = remote.has("removed_items") ? QuestV2HandinProtocol.items(remote, "removed_items", true)
                            : List.<QuestHandinRemoval>of();
                    var action = QuestV2HandinRecovery.reconcile(outcome, restored.proof(), proof);
                    var expected = switch (outcome) {
                        case CONSUMED -> QuestV2HandinRecovery.Action.CONSUMED;
                        case CANCELLED_REFUNDED -> QuestV2HandinRecovery.Action.REFUNDED;
                        case PENDING -> removed ? QuestV2HandinRecovery.Action.RESEND_SAVED_RESULT : QuestV2HandinRecovery.Action.PREPARED;
                        case CANCELLED -> removed ? QuestV2HandinRecovery.Action.RESEND_SAVED_RESULT : QuestV2HandinRecovery.Action.ABANDONED;
                        case UNKNOWN -> removed ? QuestV2HandinRecovery.Action.STRANDED : QuestV2HandinRecovery.Action.ABANDONED;
                    };
                    assertEquals(expected, action, outcome + " removed=" + removed);
                    if (action == QuestV2HandinRecovery.Action.CONSUMED || action == QuestV2HandinRecovery.Action.REFUNDED) {
                        assertEquals(QuestHandinLocalState.valueOf(action.name()),
                                reload(restored.withSettled(QuestHandinLocalState.valueOf(action.name()), 5)).localState());
                    }
                    assertEquals("/api/v2/quests/handins/reconcile", rails.path);
                    assertEquals(restored.playerUuid().toString(), rails.request.get("player_uuid").getAsString());
                }
            }
        }
    }

    @Test void shortfallPreservesPrepareIdentityAndResultResendsAreByteIdentical() throws Exception {
        try (Rails rails = new Rails()) {
            var row = prepared();
            rails.reply = fixture("prepare_applied");
            rails.client.prepareV2(null, row).get(5, TimeUnit.SECONDS);
            byte[] originalPrepare = rails.bytes.clone();
            row = reload(row.withPrepared());
            rails.client.prepareV2(null, row).get(5, TimeUnit.SECONDS);
            assertArrayEquals(originalPrepare, rails.bytes);
            assertEquals("/api/v2/quests/handins", rails.path);
            row = row.withRemovalIntent(row.v2().required(), 2).withRemovedLocally(3);
            rails.reply = fixture("result_consumed");
            rails.client.resultV2(null, row).get(5, TimeUnit.SECONDS);
            byte[] originalResult = rails.bytes.clone();
            rails.client.resultV2(null, reload(row.withConfirming(4).withAttemptFailure("answer_lost")))
                    .get(5, TimeUnit.SECONDS);
            assertArrayEquals(originalResult, rails.bytes);
            assertEquals("/api/v2/quests/handins/result", rails.path);
            assertEquals(row.handinUuid().toString(), rails.request.get("handin_uuid").getAsString());
        }
    }

    @Test void playersAndProtocolBindingsStaySeparateAndUnknownVersionsAreQuarantined() {
        var first = prepared(); var second = prepared();
        var store = new QuestHandinLedgerStore(); store.record(first); store.record(second);
        var loaded = QuestHandinLedgerStore.load(store.save(new CompoundTag(), null), null);
        assertEquals(List.of(first), loaded.entriesFor(first.playerUuid()));
        assertEquals(List.of(second), loaded.entriesFor(second.playerUuid()));
        var invalid = first.toNbt(); invalid.putInt("ContractVersion", 3);
        assertThrows(IllegalArgumentException.class, () -> QuestHandinLedgerEntry.fromNbt(invalid));
        assertNull(reload(QuestHandinLedgerEntry.prepared(UUID.randomUUID(), UUID.randomUUID(), "1", "2", "claim",
                UUID.randomUUID(), 1)).v2());
    }

    static QuestHandinLedgerEntry prepared() {
        return QuestHandinLedgerEntry.preparedV2(UUID.randomUUID(), new QuestHandinLedgerEntry.V2Binding(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                List.of(QuestHandinRemoval.literal(0, "minecraft:wheat", 3))), 1);
    }
    static QuestHandinLedgerEntry reload(QuestHandinLedgerEntry row) {
        var store = new QuestHandinLedgerStore(); store.record(row);
        return QuestHandinLedgerStore.load(store.save(new CompoundTag(), null), null).find(row.handinUuid()).orElseThrow();
    }
    static JsonObject fixture(String name) throws Exception {
        try (var stream = QuestV2HandinLoopbackTest.class.getResourceAsStream("/quest_platform_contract/v2-r2/handin_envelopes.json")) {
            var cases = JsonParser.parseString(new String(Objects.requireNonNull(stream).readAllBytes(), StandardCharsets.UTF_8))
                    .getAsJsonObject().getAsJsonObject("cases");
            return cases.getAsJsonObject(name).getAsJsonObject("response").deepCopy();
        }
    }
    static JsonObject reconcileFixture(QuestV2HandinRecovery.Outcome outcome, QuestHandinLedgerEntry row) throws Exception {
        JsonObject answer = fixture("reconcile");
        JsonObject selected = null;
        for (var value : answer.getAsJsonArray("handins")) {
            if (value.getAsJsonObject().get("outcome").getAsString().equals(outcome.name().toLowerCase(Locale.ROOT)))
                selected = value.getAsJsonObject().deepCopy();
        }
        Objects.requireNonNull(selected).addProperty("handin_uuid", row.handinUuid().toString());
        JsonArray rows = new JsonArray(); rows.add(selected); answer.add("handins", rows);
        answer.addProperty("request_uuid", row.requestUuid().toString());
        return answer;
    }
    static final class Rails implements AutoCloseable {
        final HttpServer server; final QuestItemHandinClient client = new QuestItemHandinClient();
        volatile JsonObject reply, request; volatile byte[] bytes; volatile String path;
        Rails() throws Exception {
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/", exchange -> {
                bytes = exchange.getRequestBody().readAllBytes(); path = exchange.getRequestURI().getPath();
                request = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
                byte[] response = reply.toString().getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(200, response.length); exchange.getResponseBody().write(response); exchange.close();
            }); server.start();
            var urls = RailsApiUrlResolver.fromConfiguredBase("http://127.0.0.1:" + server.getAddress().getPort());
            var http = HttpClient.newHttpClient();
            QuestItemHandinClient.installV2ClientForTesting(new QuestV2Client((minecraft, endpoint, query, body) ->
                    http.sendAsync(HttpRequest.newBuilder(urls.resolve(endpoint)).POST(HttpRequest.BodyPublishers.ofByteArray(body)).build(),
                            HttpResponse.BodyHandlers.ofByteArray()).thenApply(r -> new QuestV2Client.Response(r.statusCode(), r.body(), null))));
        }
        public void close() { QuestItemHandinClient.installV2ClientForTesting(null); server.stop(0); }
    }
}
