package com.seggellion.britannia_mod.quest.v2;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.seggellion.britannia_mod.quest.action.QuestActionEventProtocol;
import com.seggellion.britannia_mod.server.http.RailsApiUrlResolver.Endpoint;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.MinecraftServer;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The production encoder, parsers and kill queue against answers captured from the real Rails endpoint
 * ({@code quest_v2_wire/kill_answers.json}; the Rails commit it names is an unintegrated draft).
 */
class QuestV2KillWireAnswersTest {
    private enum Effect { RETIRED, SUSPENDED, RETRIED }
    private record Expected(Effect effect, String outcome) {}
    private record Captured(String name, String path, String request, int status, String response) {
        byte[] body() { return response.getBytes(StandardCharsets.UTF_8); }
    }

    private static final String MISSING_DEATH = "observation: 400 invalid_request, missing death_uuid";
    private static final String MALFORMED_DEATH = "observation: 400 invalid_identity, malformed death_uuid";
    private static final String OPEN = "requirements: open slay activation";
    private static final String CLOSED = "requirements: slay activation closed, claim not yet made";
    private static final String TERMINAL = "requirements: terminal run";
    private static final String BAD_SIGNATURE = "observation: 401, bad signature";
    private static final String UNSUPPORTED = "observation: 422 unsupported_capability, tokens as shipped";
    private static final String ZOMBIE = "minecraft:zombie", MONGBAT = "britannia_mod:mongbat";

    private static final Map<String, Expected> OBSERVATIONS = new LinkedHashMap<>();
    static {
        OBSERVATIONS.put("observation: applied", new Expected(Effect.RETIRED, "applied"));
        OBSERVATIONS.put("observation: irrelevant, wrong species", new Expected(Effect.RETIRED, "irrelevant"));
        OBSERVATIONS.put("observation: irrelevant, already counted death under a new event UUID",
                new Expected(Effect.RETIRED, "irrelevant"));
        OBSERVATIONS.put("observation: stale, activation is not the open one", new Expected(Effect.RETIRED, "stale"));
        OBSERVATIONS.put("observation: exact replay with a new request UUID", new Expected(Effect.RETIRED, "applied"));
        OBSERVATIONS.put(MISSING_DEATH, new Expected(Effect.RETIRED, "invalid_request"));
        OBSERVATIONS.put(MALFORMED_DEATH, new Expected(Effect.RETIRED, "invalid_identity"));
        OBSERVATIONS.put("observation: 404 not_found, unknown run", new Expected(Effect.RETIRED, "not_found"));
        OBSERVATIONS.put("observation: 404 not_found, unknown objective on a known run",
                new Expected(Effect.RETIRED, "not_found"));
        OBSERVATIONS.put("observation: 409 conflict, recorded event UUID with a changed body on a known run",
                new Expected(Effect.RETIRED, "conflict"));
        OBSERVATIONS.put("observation: 409 conflict, recorded event UUID naming an unknown run",
                new Expected(Effect.RETIRED, "conflict"));
        OBSERVATIONS.put(UNSUPPORTED, new Expected(Effect.SUSPENDED, "unsupported_capability"));
        OBSERVATIONS.put("observation: 422 evidence_rejected, credited player is not the run owner",
                new Expected(Effect.RETIRED, "evidence_rejected"));
        OBSERVATIONS.put(BAD_SIGNATURE, new Expected(Effect.RETRIED, "invalid_signature"));
    }

    @TempDir Path temp;

    @BeforeAll static void bootstrap() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

    @Test
    void everyCapturedAnswerIsCoveredHere() throws Exception {
        Set<String> covered = new java.util.HashSet<>(OBSERVATIONS.keySet());
        covered.addAll(Set.of(OPEN, CLOSED, TERMINAL));
        assertEquals(covered, captured().keySet());
        assertEquals(17, covered.size());
    }

    @TestFactory
    Stream<DynamicTest> eachCapturedRequestIsWhatThisModEncodes() {
        return OBSERVATIONS.keySet().stream().map(name -> DynamicTest.dynamicTest(name, () -> {
            String request = captured().get(name).request();
            JsonObject wire = JsonParser.parseString(request).getAsJsonObject();
            assertEquals(wire.get("occurred_at").getAsString(), QuestActionEventProtocol.formatOccurredAt(
                    Instant.parse(wire.get("occurred_at").getAsString()).toEpochMilli()), "the producer's time form");
            QuestV2KillOutbox.Kill kill = producible(request);
            if (!name.equals(MISSING_DEATH) && !name.equals(MALFORMED_DEATH)) {
                assertEquals(request, kill.encode(), "byte for byte, key order included");
                return;
            }
            // This mod cannot produce these two: apart from the one broken field they are its encoding.
            assertThrows(IllegalArgumentException.class, () -> QuestV2KillOutbox.Kill.decode(request));
            JsonObject encoded = JsonParser.parseString(kill.encode()).getAsJsonObject();
            JsonObject observation = encoded.getAsJsonObject("observation");
            if (name.equals(MISSING_DEATH)) observation.remove("death_uuid");
            else observation.addProperty("death_uuid", "not-a-uuid");
            assertEquals(request, encoded.toString());
        }));
    }

    @TestFactory
    Stream<DynamicTest> eachCapturedAnswerHasItsEffectOnTheQueuedKill() {
        return OBSERVATIONS.entrySet().stream().map(row -> DynamicTest.dynamicTest(row.getKey(), () -> {
            Captured captured = captured().get(row.getKey());
            Expected expected = row.getValue();
            QuestV2KillOutbox.Kill kill = producible(captured.request());
            assertEquals(expected.outcome(), QuestV2Protocol.killAnswer(kill, captured.status(), captured.body()));

            Queue queue = new Queue(temp.resolve(UUID.randomUUID().toString()));
            queue.answer = captured;
            assertTrue(queue.outbox.enqueue(kill));
            queue.drain(kill);
            assertEquals(List.of(kill.encode()), queue.sent);
            List<QuestV2KillOutbox.Pending> saved = queue.saved(kill);
            if (expected.effect() == Effect.RETIRED) {
                assertTrue(saved.isEmpty(), "the row must be gone from disk after one answer");
                assertEquals(List.of(kill.runPublicId()), queue.followups);
                assertTrue(queue.messages.isEmpty());
                return;
            }
            QuestV2KillOutbox.Pending kept = saved.getFirst();
            assertEquals(kill.encode(), kept.body());
            assertEquals(0, kept.malformedAnswers(), "a real answer is never a malformed one");
            assertEquals(expected.effect() == Effect.SUSPENDED ? QuestV2KillOutbox.State.SUSPENDED
                    : QuestV2KillOutbox.State.QUEUED, kept.state());
            queue.clock.millis += 300_000L;
            queue.drain(kill);
            assertEquals(List.of(kill.encode(), kill.encode()), queue.sent, "the retry or probe is the same bytes");
        }));
    }

    @Test
    void aServerWhoseSignatureIsRefusedNeverGivesUpItsKills() throws Exception {
        Captured refused = captured().get(BAD_SIGNATURE);
        QuestV2KillOutbox.Kill kill = producible(refused.request());
        Queue queue = new Queue(temp);
        queue.answer = refused;
        assertTrue(queue.outbox.enqueue(kill));
        for (int i = 0; i < QuestV2KillOutbox.MAX_MALFORMED_ANSWERS + 2; i++) {
            queue.drain(kill);
            queue.clock.millis += 300_000L;
        }
        assertEquals(QuestV2KillOutbox.MAX_MALFORMED_ANSWERS + 2, queue.sent.size());
        assertEquals(QuestV2KillOutbox.State.QUEUED, queue.saved(kill).getFirst().state());
        assertTrue(queue.messages.isEmpty());

        for (String other : List.of(refused.response().replace("false", "true"),
                refused.response().replace("invalid_signature", "maintenance"),
                refused.response().replace("}", ",\"extra\":1}"))) {
            assertThrows(IllegalArgumentException.class, () -> QuestV2Protocol.killAnswer(kill, 401,
                    other.getBytes(StandardCharsets.UTF_8)), other);
        }
        assertThrows(IllegalArgumentException.class, () -> QuestV2Protocol.killAnswer(kill, 403, refused.body()));
    }

    @Test
    void capturedRequirementReadsArmAndDisarmTheDetector() throws Exception {
        UUID player = UUID.fromString(captured().get(OPEN).path().replaceAll(".*player_uuid=([^&]+).*", "$1"));
        QuestV2Models.Requirements open = requirements(OPEN), closed = requirements(CLOSED), terminal = requirements(TERMINAL);
        assertEquals("active", open.status());
        assertEquals(MONGBAT, open.objectives().getFirst().killRequirement().entityTypeId());
        assertEquals("neoforge", open.objectives().getFirst().killRequirement().authoritySelector().loader());
        assertTrue(closed.objectives().getFirst().complete());
        assertNull(closed.objectives().getFirst().killRequirement());
        assertTrue(terminal.objectives().isEmpty());
        assertEquals("success", terminal.terminalNotice().outcome());

        // A vanilla bootstrap has no mongbat, so the armed detector stops at its registration check...
        Queue queue = new Queue(temp.resolve("mongbat"));
        assertEquals(QuestV2Kills.Capture.SUSPENDED, queue.kills.capture(null, player, List.of(open), UUID.randomUUID(), MONGBAT));
        // ...and the same captured read for a registered species records the kill it asks for.
        QuestV2Models.Requirements zombies = QuestV2Protocol.parseRequirements(captured().get(OPEN).response()
                .replace(MONGBAT, ZOMBIE).getBytes(StandardCharsets.UTF_8));
        queue = new Queue(temp.resolve("zombie"));
        assertEquals(QuestV2Kills.Capture.RECORDED, queue.kills.capture(null, player, List.of(zombies), UUID.randomUUID(), ZOMBIE));
        JsonObject sent = JsonParser.parseString(queue.sent.getFirst()).getAsJsonObject();
        JsonObject real = JsonParser.parseString(captured().get("observation: applied").request()).getAsJsonObject();
        assertEquals(List.copyOf(real.keySet()), List.copyOf(sent.keySet()));
        for (String key : List.of("contract_version", "run_public_id", "objective_public_id")) {
            assertEquals(real.get(key), sent.get(key), key);
        }
        for (String key : List.of("kind", "activation_public_id", "credited_player_uuid")) {
            assertEquals(real.getAsJsonObject("observation").get(key), sent.getAsJsonObject("observation").get(key), key);
        }

        for (QuestV2Models.Requirements disarmed : List.of(closed, terminal)) {
            assertEquals(QuestV2Kills.Capture.NOT_TRACKED,
                    queue.kills.capture(null, player, List.of(disarmed), UUID.randomUUID(), MONGBAT));
        }
    }

    @Test
    void capturedRefusalSuspendsUntilACapturedReadShowsTheActivationClosed() throws Exception {
        Captured refused = captured().get(UNSUPPORTED);
        QuestV2KillOutbox.Kill kill = producible(refused.request());
        for (String closing : List.of(CLOSED, TERMINAL)) {
            Queue queue = new Queue(temp.resolve(closing.replaceAll("[^a-z]", "")));
            queue.answer = refused;
            assertTrue(queue.outbox.enqueue(kill));
            queue.drain(kill);
            queue.kills.requirementsRead(kill.creditedPlayerUuid(), requirements(OPEN));
            assertEquals(1, queue.saved(kill).size(), "the activation is still open");
            queue.kills.requirementsRead(kill.creditedPlayerUuid(), requirements(closing));
            assertTrue(queue.saved(kill).isEmpty(), closing);
        }
    }

    @Test
    void aContractAnswerRestartsTheMalformedCount() throws Exception {
        QuestV2KillOutbox.Kill kill = producible(captured().get(UNSUPPORTED).request());
        Captured proxy = new Captured("proxy", "", "", 404, "<html>no route</html>");
        for (String real : List.of(BAD_SIGNATURE, UNSUPPORTED)) {
            Queue queue = new Queue(temp.resolve(real.replaceAll("[^a-z]", "")));
            assertTrue(queue.outbox.enqueue(kill));
            for (int round = 0; round < 2; round++) {
                queue.answer = proxy;
                for (int i = 1; i < QuestV2KillOutbox.MAX_MALFORMED_ANSWERS; i++) queue.retry(kill);
                assertEquals(QuestV2KillOutbox.MAX_MALFORMED_ANSWERS - 1, queue.saved(kill).getFirst().malformedAnswers());
                queue.answer = captured().get(real);
                queue.retry(kill);
                assertEquals(0, queue.saved(kill).getFirst().malformedAnswers(), real + " must restart the count on disk");
            }
            assertFalse(queue.messages.contains(QuestV2Kills.HELD));

            queue.answer = proxy;
            for (int i = 1; i < QuestV2KillOutbox.MAX_MALFORMED_ANSWERS; i++) queue.retry(kill);
            queue.answer = new Captured("outage", "", "", 503, "");
            queue.retry(kill);
            assertNotEquals(QuestV2KillOutbox.State.HELD, queue.saved(kill).getFirst().state());
            queue.answer = proxy;
            queue.retry(kill);
            QuestV2KillOutbox.State held = real.equals(UNSUPPORTED)
                    ? QuestV2KillOutbox.State.SUSPENDED_HELD : QuestV2KillOutbox.State.HELD;
            assertEquals(held, queue.saved(kill).getFirst().state(),
                    "an outage is not a contract answer, so it does not restart the count");
            assertEquals(List.of(QuestV2Kills.HELD), queue.messages.stream()
                    .filter(QuestV2Kills.HELD::equals).toList());
        }
    }

    // --- support --------------------------------------------------------------------------------

    /** The kill this mod would have encoded; a death identity it cannot produce is replaced by a valid one. */
    private static QuestV2KillOutbox.Kill producible(String request) {
        JsonObject root = JsonParser.parseString(request).getAsJsonObject();
        JsonObject observation = root.getAsJsonObject("observation");
        JsonElement death = observation.get("death_uuid");
        UUID victim = id(observation, "victim_uuid");
        return new QuestV2KillOutbox.Kill(id(root, "event_uuid"), id(root, "request_uuid"), id(root, "run_public_id"),
                id(root, "objective_public_id"), root.get("occurred_at").getAsString(),
                id(observation, "activation_public_id"), victim, observation.get("entity_type_id").getAsString(),
                id(observation, "credited_player_uuid"), death == null || death.getAsString().equals("not-a-uuid")
                ? QuestV2Kills.deathIdentity(victim) : id(observation, "death_uuid"));
    }

    private static UUID id(JsonObject object, String key) { return UUID.fromString(object.get(key).getAsString()); }

    private static QuestV2Models.Requirements requirements(String name) throws IOException {
        Captured captured = captured().get(name);
        assertEquals(200, captured.status());
        return QuestV2Protocol.parseRequirements(captured.body());
    }

    private static Map<String, Captured> captured() throws IOException {
        try (var stream = QuestV2KillWireAnswersTest.class.getResourceAsStream("/quest_v2_wire/kill_answers.json")) {
            JsonObject file = JsonParser.parseString(new String(Objects.requireNonNull(stream).readAllBytes(),
                    StandardCharsets.UTF_8)).getAsJsonObject();
            Map<String, Captured> result = new LinkedHashMap<>();
            for (JsonElement value : file.getAsJsonArray("answers")) {
                JsonObject row = value.getAsJsonObject();
                String name = row.get("name").getAsString();
                assertNull(result.put(name, new Captured(name, row.get("path").getAsString(),
                        row.get("request_body").isJsonNull() ? null : row.get("request_body").getAsString(),
                        row.get("status").getAsInt(), row.get("response_body").getAsString())), name);
            }
            return result;
        }
    }

    /** The production queue and settlement code over a real file, answered by {@link #answer}. */
    private static final class Queue implements QuestV2Client.Exchange, QuestV2Kills.Host {
        final MutableClock clock = new MutableClock();
        final List<String> sent = new ArrayList<>(), messages = new ArrayList<>();
        final List<UUID> followups = new ArrayList<>();
        final Path directory;
        final QuestV2KillOutbox outbox;
        final QuestV2Kills kills;
        Captured answer;

        Queue(Path directory) throws IOException {
            Files.createDirectories(directory);
            this.directory = directory;
            outbox = open();
            kills = new QuestV2Kills(outbox, new QuestV2Client(this), clock, this);
        }
        private QuestV2KillOutbox open() throws IOException {
            return new QuestV2KillOutbox(directory.resolve("kills"), true, QuestV2DurablePaths.realOperations());
        }
        List<QuestV2KillOutbox.Pending> saved(QuestV2KillOutbox.Kill kill) throws IOException {
            return open().forPlayer(kill.creditedPlayerUuid());
        }
        void drain(QuestV2KillOutbox.Kill kill) { kills.drain(null, kill.creditedPlayerUuid()); }
        void retry(QuestV2KillOutbox.Kill kill) { drain(kill); clock.millis += 300_000L; }

        @Override public CompletableFuture<QuestV2Client.Response> exchange(MinecraftServer server, Endpoint endpoint,
                                                                            Map<String, String> query, byte[] body) {
            assertEquals(Endpoint.QUEST_V2_OBSERVATIONS, endpoint);
            sent.add(new String(body, StandardCharsets.UTF_8));
            return answer == null ? new CompletableFuture<>() : CompletableFuture.completedFuture(
                    new QuestV2Client.Response(answer.status(), answer.body(), null));
        }
        @Override public void answered(MinecraftServer server, UUID playerUuid, UUID runPublicId) { followups.add(runPublicId); }
        @Override public void message(UUID playerUuid, String message) { messages.add(message); }
        @Override public Executor executor(MinecraftServer server) { return Runnable::run; }
    }

    private static final class MutableClock extends Clock {
        private long millis = 1_800_000_000_000L;
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return Instant.ofEpochMilli(millis); }
    }
}
