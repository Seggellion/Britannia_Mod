package com.seggellion.britannia_mod.quest.v2;

import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.seggellion.britannia_mod.network.payload.ClientboundQuestV2Payload;
import com.seggellion.britannia_mod.server.http.RailsApiUrlResolver;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Base64;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class QuestV2FixtureRedactionTest {
    private static final Set<String> CLIENT_KEYS = Set.of(
            "contract_version", "runs", "run", "current_position", "public_id", "revision", "status",
            "outcome", "quest_definition_public_id", "quest_version_public_id", "quest_publication_public_id",
            "node_public_id", "objective_groups", "choices", "composition", "required_count", "objectives",
            "progress", "target", "complete", "key", "locked", "quest_title", "quest_summary", "label",
            "token", "offers");
    private static final Set<String> FORBIDDEN_KEYS = Set.of(
            "objective_type", "reference_type", "reference_key", "quantity", "comparator", "progress_policy",
            "activation_public_id", "recipient_key", "handin_uuid", "required_items", "removed_items",
            "missing_items", "requirement_index", "refund_delivery_uuid", "cancelled_reason", "evidence");

    @TempDir Path temp;

    @Test
    void everyReleasedRequirementsCaseCrossesOnlyTheAllowlistedBoundary() throws Exception {
        JsonObject fixture = fixture("requirements.json");
        for (String name : List.of("open", "terminal")) {
            JsonObject response = fixture.getAsJsonObject(name);
            RecordingSink sink = drive(name, 200, response.toString());
            assertPacketsSafe(sink.packets());
            Set<String> sensitive = new HashSet<>();
            for (JsonElement objective : response.getAsJsonArray("objectives")) {
                collectObjectiveSecrets(objective.getAsJsonObject(), sensitive);
            }
            assertSensitiveValuesAbsent(sink.packets(), sensitive);
        }
    }

    @Test
    void everyReleasedHandinCaseIsRejectedAtTheBoundaryWithoutLeakingEvidence() throws Exception {
        JsonObject cases = fixture("handin_envelopes.json").getAsJsonObject("cases");
        for (Map.Entry<String, JsonElement> entry : cases.entrySet()) {
            JsonObject testCase = entry.getValue().getAsJsonObject();
            JsonObject response = testCase.getAsJsonObject("response");
            RecordingSink sink = drive("handin-" + entry.getKey(), testCase.get("status").getAsInt(), response.toString());
            assertPacketsSafe(sink.packets());
            String packets = String.join("\n", sink.packets());
            for (String key : FORBIDDEN_KEYS) assertFalse(packets.contains("\"" + key + "\""), entry.getKey() + ":" + key);
            Set<String> evidence = new HashSet<>();
            collectItemAndHandinEvidence(testCase, evidence);
            assertSensitiveValuesAbsent(sink.packets(), evidence);
        }
    }

    @Test
    void modeIsControlOnlyAndOffersContainExactlyTheD0118Allowlist() throws Exception {
        ClientboundQuestV2Payload mode = ClientboundQuestV2Payload.mode(
                ClientboundQuestV2Payload.ModeState.SUSPENDED);
        UUID token = UUID.fromString("ffffffff-ffff-4fff-8fff-ffffffffffff");
        assertEquals(1, mode.data().length);
        String control = metadata(mode);
        for (String key : CLIENT_KEYS) assertFalse(control.contains(key), "control frame leaked Rails key " + key);

        QuestV2Loader.Offer offer = new QuestV2Loader.Offer(
                UUID.fromString("10000000-0000-4000-8000-000000000001"),
                UUID.fromString("20000000-0000-4000-8000-000000000001"),
                UUID.fromString("30000000-0000-4000-8000-000000000001"),
                "The Ferryman's Debt", "Settle the ferryman's account.");
        JsonObject envelope = JsonParser.parseString(new String(
                QuestV2Protocol.clientOffers(token, List.of(offer)), StandardCharsets.UTF_8)).getAsJsonObject();
        assertEquals(Set.of("contract_version", "token", "offers"), envelope.keySet());
        assertEquals(Set.of("quest_definition_public_id", "quest_version_public_id",
                "quest_publication_public_id", "quest_title", "quest_summary"),
                envelope.getAsJsonArray("offers").get(0).getAsJsonObject().keySet());
        assertAllowedKeys(envelope);
        for (String key : FORBIDDEN_KEYS) assertFalse(envelope.toString().contains("\"" + key + "\""), key);
    }

    private static String metadata(ClientboundQuestV2Payload payload) {
        return payload.kind() + ":" + payload.transferId() + ":" + payload.chunkIndex() + ":"
                + payload.chunkCount() + ":" + Base64.getEncoder().encodeToString(payload.data());
    }

    private RecordingSink drive(String name, int requirementsStatus, String requirementsBody) throws Exception {
        FixtureExchange exchange = new FixtureExchange();
        exchange.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL, 200, QuestV2TestJson.journal(null, false));
        exchange.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS, requirementsStatus, requirementsBody);
        RecordingSink sink = new RecordingSink();
        QuestV2Loader loader = new QuestV2Loader(temp.resolve(name), new QuestV2Client(exchange), sink);
        loader.refresh(null, UUID.randomUUID()).join();
        return sink;
    }

    private static void assertPacketsSafe(List<String> packets) {
        for (String packet : packets) {
            JsonElement parsed = JsonParser.parseString(packet);
            assertAllowedKeys(parsed);
            for (String key : FORBIDDEN_KEYS) assertFalse(packet.contains("\"" + key + "\""), key);
        }
    }

    private static void assertAllowedKeys(JsonElement element) {
        if (element.isJsonObject()) {
            for (Map.Entry<String, JsonElement> entry : element.getAsJsonObject().entrySet()) {
                assertTrue(CLIENT_KEYS.contains(entry.getKey()), "client-bound key " + entry.getKey());
                assertAllowedKeys(entry.getValue());
            }
        } else if (element.isJsonArray()) {
            for (JsonElement child : element.getAsJsonArray()) assertAllowedKeys(child);
        }
    }

    private static void assertSensitiveValuesAbsent(List<String> packets, Set<String> sensitive) {
        String wire = String.join("\n", packets);
        for (String value : sensitive) {
            if (!value.isBlank()) assertFalse(wire.contains(value), "client packet leaked " + value);
        }
    }

    private static void collectItemAndHandinEvidence(JsonElement element, Set<String> values) {
        if (element.isJsonObject()) {
            JsonObject object = element.getAsJsonObject();
            for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
                boolean evidenceField = Set.of("handin_uuid", "recipient_key", "activation_public_id", "id",
                        "refund_delivery_uuid", "cancelled_reason").contains(entry.getKey());
                if (evidenceField) collectStrings(entry.getValue(), values);
                collectItemAndHandinEvidence(entry.getValue(), values);
            }
        } else if (element.isJsonArray()) {
            for (JsonElement child : element.getAsJsonArray()) collectItemAndHandinEvidence(child, values);
        }
    }

    private static void collectObjectiveSecrets(JsonObject objective, Set<String> values) {
        for (Map.Entry<String, JsonElement> entry : objective.entrySet()) {
            // D-0118 path 19 intentionally carries the objective public id. Everything
            // else in a requirements objective remains server-only evidence.
            if (!entry.getKey().equals("public_id")) collectStrings(entry.getValue(), values);
        }
    }
    private static void collectStrings(JsonElement element, Set<String> values) {
        if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isString()) values.add(element.getAsString());
        else if (element.isJsonObject()) for (Map.Entry<String, JsonElement> child : element.getAsJsonObject().entrySet()) collectStrings(child.getValue(), values);
        else if (element.isJsonArray()) for (JsonElement child : element.getAsJsonArray()) collectStrings(child, values);
    }

    private static JsonObject fixture(String name) throws Exception {
        var url = QuestV2FixtureRedactionTest.class.getClassLoader()
                .getResource("quest_platform_contract/v2-r2/" + name);
        assertNotNull(url);
        return JsonParser.parseString(Files.readString(Path.of(url.toURI()), StandardCharsets.UTF_8)).getAsJsonObject();
    }

    private static final class FixtureExchange implements QuestV2Client.Exchange {
        private final Map<RailsApiUrlResolver.Endpoint, ArrayDeque<QuestV2Client.Response>> answers =
                new EnumMap<>(RailsApiUrlResolver.Endpoint.class);
        void answer(RailsApiUrlResolver.Endpoint endpoint, int status, String body) {
            answers.computeIfAbsent(endpoint, ignored -> new ArrayDeque<>()).add(
                    new QuestV2Client.Response(status, body.getBytes(StandardCharsets.UTF_8), null));
        }
        @Override public CompletableFuture<QuestV2Client.Response> exchange(net.minecraft.server.MinecraftServer server,
                RailsApiUrlResolver.Endpoint endpoint, Map<String, String> query, byte[] body) {
            return CompletableFuture.completedFuture(answers.get(endpoint).removeFirst());
        }
    }

    private static final class RecordingSink implements QuestV2Loader.ClientSink {
        private final List<String> journals = new ArrayList<>();
        private final List<String> notices = new ArrayList<>();
        @Override public void journal(UUID playerUuid, byte[] projection) { journals.add(new String(projection, StandardCharsets.UTF_8)); }
        @Override public boolean terminalNotice(UUID playerUuid, byte[] notice) {
            notices.add(new String(notice, StandardCharsets.UTF_8)); return true;
        }
        @Override public void message(UUID playerUuid, String message) {}
        List<String> packets() {
            List<String> packets = new ArrayList<>(journals); packets.addAll(notices); return packets;
        }
    }
}
