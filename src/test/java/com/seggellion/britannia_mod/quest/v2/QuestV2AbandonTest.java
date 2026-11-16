package com.seggellion.britannia_mod.quest.v2;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.seggellion.britannia_mod.client.gui.QuestJournalScreen;
import com.seggellion.britannia_mod.client.gui.QuestV1QuitConfirmation;
import com.seggellion.britannia_mod.client.gui.QuestScreenText;
import com.seggellion.britannia_mod.client.gui.QuestV2AbandonConfirmation;
import com.seggellion.britannia_mod.client.gui.QuestV2JournalPresentation;
import com.seggellion.britannia_mod.client.gui.ScreenRect;
import com.seggellion.britannia_mod.network.payload.ServerboundQuestV2AbandonPayload;
import com.seggellion.britannia_mod.network.payload.ServerboundQuitQuestPayload;
import com.seggellion.britannia_mod.quest.ClientQuestEntry;
import com.seggellion.britannia_mod.server.http.RailsApiUrlResolver;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.MinecraftServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.*;

/** D-0115: confirmation, durable identity, retry, terminal answers, and the untouched v1 route. */
class QuestV2AbandonTest {
    @TempDir Path temp;

    @AfterEach
    void resetClientJournal() { QuestV2ClientJournal.unknown(); }

    @Test
    void journalAbandonRequiresASecondConfirmedActionAndInvalidatesOnRevisionChange() {
        QuestV2ClientJournal.install(QuestV2Protocol.clientJournal(List.of(QuestV2TestJson.projection(false))));
        QuestV2JournalPresentation.Abandon action = QuestV2JournalPresentation.abandonments().getFirst();
        QuestV2AbandonConfirmation confirmation = new QuestV2AbandonConfirmation();

        assertNull(confirmation.confirm(List.of(action)), "nothing can be sent before Abandon is armed");
        confirmation.arm(action);
        assertTrue(confirmation.active());
        confirmation.cancel();
        assertFalse(confirmation.active());

        confirmation.arm(action);
        assertEquals(action, confirmation.confirm(List.of(action)));
        assertFalse(confirmation.active());

        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            ServerboundQuestV2AbandonPayload payload =
                    new ServerboundQuestV2AbandonPayload(action.runPublicId(), action.revision());
            ServerboundQuestV2AbandonPayload.STREAM_CODEC.encode(buffer, payload);
            assertEquals(payload, ServerboundQuestV2AbandonPayload.STREAM_CODEC.decode(buffer),
                    "the confirmed revision must cross the client-server boundary");
        } finally {
            buffer.release();
        }

        confirmation.arm(action);
        QuestV2JournalPresentation.Abandon newer =
                new QuestV2JournalPresentation.Abandon(action.runPublicId(), action.revision() + 1, action.questTitle());
        assertNull(confirmation.confirm(List.of(newer)), "a refresh must require a fresh player confirmation");
    }

    @Test
    void confirmedCommandUsesJournalRevisionAndRestartReusesPersistedIdentityAndExactBody() throws Exception {
        UUID player = UUID.randomUUID();
        Path durable = temp.resolve("restart");
        Exchange firstHttp = new Exchange(); Sink firstSink = new Sink();
        QuestV2Loader first = loader(durable, firstHttp, firstSink);
        installJournal(first, firstHttp, player);
        firstHttp.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS, 503, ignored -> "");

        assertTrue(first.abandon(null, player, QuestV2TestJson.RUN, 4));
        QuestV2QueueStore.Pending saved = first.queue().all().getFirst();
        JsonObject command = json(saved.body());
        assertEquals(4, command.get("expected_revision").getAsLong());
        assertEquals(Map.of("kind", "abandon"), Map.of("kind",
                command.getAsJsonObject("command").get("kind").getAsString()));
        assertEquals(saved.replayIdentity().toString(), command.get("command_replay_identity").getAsString());

        Exchange restartedHttp = new Exchange(); Sink restartedSink = new Sink();
        QuestV2Loader restarted = loader(durable, restartedHttp, restartedSink);
        restartedHttp.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS, 200, QuestV2TestJson::replayed);
        restartedHttp.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS, 200,
                ignored -> terminalRequirements());
        restartedHttp.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL, 200,
                ignored -> QuestV2TestJson.emptyJournal());
        restarted.retryDue(null, player);

        assertTrue(restarted.queue().all().isEmpty());
        assertEquals(1, restartedHttp.bodies(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS).size());
        assertArrayEquals(saved.body(), restartedHttp.bodies(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS).getFirst());
        assertEquals(saved.replayIdentity(), UUID.fromString(json(restartedHttp.bodies(
                RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS).getFirst())
                .get("command_replay_identity").getAsString()));
        assertEquals(1, restartedSink.notices.size(), "the terminal abandoned notice is relayed once");
        assertTrue(restartedSink.notices.getFirst().contains("\"outcome\":\"abandoned\""));
    }

    @Test
    void packetForAnOlderConfirmedRevisionIsRejectedAndJournalIsReread() throws Exception {
        Scenario scenario = scenario("confirmed-revision-race");
        int journalsBefore = scenario.http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL);
        refreshedActiveJournal(scenario);

        assertFalse(scenario.loader.abandon(null, scenario.player, QuestV2TestJson.RUN, 3));

        assertTrue(scenario.loader.queue().all().isEmpty());
        assertEquals(0, scenario.http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS));
        assertEquals(journalsBefore + 1,
                scenario.http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL));
        assertTrue(scenario.sink.messages.stream().anyMatch(message -> message.contains("confirm Abandon again")));
    }

    @Test
    void unlockedChoiceAndFollowingAbandonButtonsHaveNonOverlappingActionRows() throws Exception {
        QuestV2ClientJournal.install(QuestV2Protocol.clientJournal(List.of(QuestV2TestJson.projection(false))));
        List<ScreenRect> actions = new ArrayList<>();
        int y = 10;
        for (QuestV2JournalPresentation.Line line : QuestV2JournalPresentation.entries()) {
            if (line.hasAction()) actions.add(new ScreenRect(100, y, 150, 20));
            y += QuestV2JournalPresentation.rowHeight(line, 11, 20, 2);
        }

        assertTrue(actions.size() >= 2, "the revision-4 journal shape must exercise Choice then Abandon");
        for (int index = 1; index < actions.size(); index++) {
            assertFalse(actions.get(index - 1).overlaps(actions.get(index)),
                    "adjacent v2 action hit boxes overlap");
        }
        String screen = journalScreenSource();
        String sharedAdvance = "y += v2RowHeight(line);";
        assertNotEquals(screen.indexOf(sharedAdvance), screen.lastIndexOf(sharedAdvance),
                "widget hit testing and journal rendering must both use the covered row geometry");
    }

    @Test
    void appliedAnswerReadsRequirementsAndRelaysAbandonedNoticeOnce() throws Exception {
        Scenario scenario = scenario("applied");
        scenario.http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS, 200, QuestV2TestJson::applied);
        scenario.http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS, 200,
                ignored -> terminalRequirements());
        scenario.http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL, 200,
                ignored -> QuestV2TestJson.emptyJournal());

        assertTrue(scenario.loader.abandon(null, scenario.player, QuestV2TestJson.RUN, 4));

        assertTrue(scenario.loader.queue().all().isEmpty());
        assertEquals(1, scenario.sink.notices.size());
        scenario.loader.maintain(null, scenario.player);
        assertEquals(1, scenario.sink.notices.size(), "a delivered terminal notice is never repeated");
    }

    @Test
    void staleRevisionRetiresRefreshesAndAsksForASecondConfirmationWithoutResending() throws Exception {
        Scenario scenario = scenario("stale");
        int journalsBefore = scenario.http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL);
        scenario.http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS, 409,
                body -> QuestV2TestJson.refusal("stale_revision", 5, body));
        refreshedActiveJournal(scenario);

        assertTrue(scenario.loader.abandon(null, scenario.player, QuestV2TestJson.RUN, 4));
        scenario.loader.maintain(null, scenario.player);

        assertTrue(scenario.loader.queue().all().isEmpty());
        assertEquals(1, scenario.http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS));
        assertEquals(journalsBefore + 1, scenario.http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL));
        assertTrue(scenario.sink.messages.stream().anyMatch(message -> message.contains("confirm Abandon again")));
    }

    @Test
    void terminalConflictRetiresTellsPlayerAndRereadsJournal() throws Exception {
        Scenario scenario = scenario("conflict");
        int journalsBefore = scenario.http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL);
        scenario.http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS, 409,
                body -> QuestV2TestJson.refusal("conflict", 4, body));
        scenario.http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL, 200,
                ignored -> QuestV2TestJson.emptyJournal());

        assertTrue(scenario.loader.abandon(null, scenario.player, QuestV2TestJson.RUN, 4));

        assertTrue(scenario.loader.queue().all().isEmpty());
        assertEquals(journalsBefore + 1, scenario.http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL));
        assertTrue(scenario.sink.messages.stream().anyMatch(message -> message.contains("already ended")));
    }

    @Test
    void everyOtherSemanticRefusalRetiresLogsTellsAndNeverRetries() throws Exception {
        List<Refusal> refusals = List.of(
                new Refusal(400, "invalid_request"), new Refusal(400, "unsupported_version"),
                new Refusal(400, "invalid_identity"), new Refusal(400, "revision_ahead"),
                new Refusal(404, "not_found"), new Refusal(422, "choice_unavailable"),
                new Refusal(422, "unsupported_capability"));
        for (Refusal refusal : refusals) {
            Scenario scenario = scenario("refusal-" + refusal.reason);
            int journalsBefore = scenario.http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL);
            scenario.http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS, refusal.status,
                    body -> QuestV2TestJson.refusal(refusal.reason, 4, body));

            assertTrue(scenario.loader.abandon(null, scenario.player, QuestV2TestJson.RUN, 4), refusal.reason);
            for (int tick = 0; tick < 3; tick++) scenario.loader.maintain(null, scenario.player);

            assertTrue(scenario.loader.queue().all().isEmpty(), refusal.reason);
            assertEquals(1, scenario.http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS), refusal.reason);
            assertEquals(journalsBefore, scenario.http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL),
                    refusal.reason);
            assertEquals(List.of(refusal.reason), scenario.removals, refusal.reason);
            assertFalse(scenario.sink.messages.isEmpty(), "player was not told: " + refusal.reason);
        }
    }

    @Test
    void transportFailureAnd429And5xxRetryTheSameIdentity() throws Exception {
        for (int status : List.of(0, 429, 500, 503, 599)) {
            Scenario scenario = scenario("retry-" + status);
            if (status == 0) scenario.http.failure(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS);
            else scenario.http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS, status, ignored -> "{}");
            scenario.http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS, 200, QuestV2TestJson::applied);
            scenario.http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS, 200,
                    ignored -> terminalRequirements());
            scenario.http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL, 200,
                    ignored -> QuestV2TestJson.emptyJournal());

            assertTrue(scenario.loader.abandon(null, scenario.player, QuestV2TestJson.RUN, 4));
            scenario.loader.retryDue(null, scenario.player);

            List<byte[]> bodies = scenario.http.bodies(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS);
            assertEquals(2, bodies.size(), "status " + status);
            assertArrayEquals(bodies.get(0), bodies.get(1), "status " + status);
            assertTrue(scenario.loader.queue().all().isEmpty(), "status " + status);
        }
    }

    @Test
    void legacyJournalStillUsesTheV1QuitPayloadAndPresentationPath() throws Exception {
        assertFalse(QuestJournalScreen.usesV2Presentation(QuestV2ClientJournal.Mode.LEGACY));
        assertTrue(QuestScreenText.ALL_KEYS.contains(QuestScreenText.JOURNAL_QUIT));
        ClientQuestEntry quest = new ClientQuestEntry(
                "legacy-state", "", "legacy", "", "Legacy quest", "", "", "active");
        QuestV1QuitConfirmation confirmation = new QuestV1QuitConfirmation();
        List<ServerboundQuitQuestPayload> sent = new ArrayList<>();

        assertFalse(confirmation.confirm(List.of(quest), sent::add),
                "Quit must not send before the journal action is armed");
        confirmation.arm(0);
        assertTrue(confirmation.active());
        confirmation.cancel();
        assertFalse(confirmation.confirm(List.of(quest), sent::add),
                "cancelling the confirmation must keep the v1 quest");
        confirmation.arm(0);
        assertTrue(confirmation.confirm(List.of(quest), sent::add));
        assertEquals(List.of(new ServerboundQuitQuestPayload("legacy-state")), sent,
                "the screen's confirmed route must send the unchanged v1 Quit payload");
        assertFalse(confirmation.active());

        String screen = journalScreenSource();
        assertTrue(screen.contains("b -> armQuit(index)"), "the v1 Quit button no longer arms confirmation");
        assertTrue(screen.contains("v1QuitConfirmation.arm(entryIndex)"),
                "the v1 journal no longer records the armed quest");
        assertTrue(screen.contains("addConfirmationWidgets()"),
                "the v1 journal no longer presents its confirmation");
        assertTrue(screen.contains("v1QuitConfirmation.confirm(quests, NetworkHandler::sendToServer)"),
                "the v1 confirmation no longer uses the tested payload send route");
    }

    private static String journalScreenSource() throws Exception {
        Path project = Path.of(System.getProperty("britannia.projectDir", "."));
        return Files.readString(project.resolve(
                "src/main/java/com/seggellion/britannia_mod/client/gui/QuestJournalScreen.java"));
    }

    private Scenario scenario(String name) throws Exception {
        UUID player = UUID.randomUUID();
        Exchange http = new Exchange(); Sink sink = new Sink(); List<String> removals = new ArrayList<>();
        QuestV2Loader loader = new QuestV2Loader(temp.resolve(name), new QuestV2Client(http), sink,
                (pending, status, reason) -> removals.add(reason));
        installJournal(loader, http, player);
        return new Scenario(player, http, sink, loader, removals);
    }

    private static QuestV2Loader loader(Path path, Exchange http, Sink sink) throws Exception {
        return new QuestV2Loader(path, new QuestV2Client(http), sink,
                Clock.fixed(Instant.ofEpochMilli(1_000), ZoneOffset.UTC));
    }

    private static void installJournal(QuestV2Loader loader, Exchange http, UUID player) {
        http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL, 200,
                ignored -> QuestV2TestJson.journal(null, false));
        http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS, 200,
                ignored -> QuestV2TestJson.requirements(false));
        loader.refresh(null, player).join();
        assertNotNull(loader.journal(player));
    }

    private static void refreshedActiveJournal(Scenario scenario) {
        scenario.http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL, 200,
                ignored -> QuestV2TestJson.journal(null, false));
        scenario.http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS, 200,
                ignored -> QuestV2TestJson.requirements(false));
    }

    private static String terminalRequirements() {
        JsonObject root = JsonParser.parseString(QuestV2TestJson.requirements(true)).getAsJsonObject();
        root.addProperty("run_revision", 5);
        root.addProperty("run_outcome", "abandoned");
        JsonObject run = root.getAsJsonObject("terminal_notice").getAsJsonObject("run");
        run.addProperty("revision", 5);
        run.addProperty("outcome", "abandoned");
        return root.toString();
    }

    private static JsonObject json(byte[] bytes) {
        return JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
    }

    private record Refusal(int status, String reason) {}
    private record Scenario(UUID player, Exchange http, Sink sink, QuestV2Loader loader,
                            List<String> removals) {}

    private static final class Sink implements QuestV2Loader.ClientSink {
        final List<String> messages = new ArrayList<>();
        final List<String> notices = new ArrayList<>();
        @Override public void journal(UUID playerUuid, byte[] allowlistedProjection) {}
        @Override public boolean terminalNotice(UUID playerUuid, byte[] notice) {
            notices.add(new String(notice, StandardCharsets.UTF_8));
            return true;
        }
        @Override public void message(UUID playerUuid, String message) { messages.add(message); }
    }

    private static final class Exchange implements QuestV2Client.Exchange {
        private record Reply(int status, Function<byte[], String> body, String failure) {}
        private final Map<RailsApiUrlResolver.Endpoint, ArrayDeque<Reply>> replies =
                new EnumMap<>(RailsApiUrlResolver.Endpoint.class);
        private final Map<RailsApiUrlResolver.Endpoint, List<byte[]>> bodies =
                new EnumMap<>(RailsApiUrlResolver.Endpoint.class);
        private final Map<RailsApiUrlResolver.Endpoint, Integer> calls =
                new EnumMap<>(RailsApiUrlResolver.Endpoint.class);

        void answer(RailsApiUrlResolver.Endpoint endpoint, int status, Function<byte[], String> body) {
            replies.computeIfAbsent(endpoint, ignored -> new ArrayDeque<>()).add(new Reply(status, body, null));
        }
        void failure(RailsApiUrlResolver.Endpoint endpoint) {
            replies.computeIfAbsent(endpoint, ignored -> new ArrayDeque<>())
                    .add(new Reply(0, ignored -> "", "transport_error"));
        }
        int calls(RailsApiUrlResolver.Endpoint endpoint) { return calls.getOrDefault(endpoint, 0); }
        List<byte[]> bodies(RailsApiUrlResolver.Endpoint endpoint) {
            return bodies.getOrDefault(endpoint, List.of()).stream().map(byte[]::clone).toList();
        }
        @Override public CompletableFuture<QuestV2Client.Response> exchange(MinecraftServer server,
                RailsApiUrlResolver.Endpoint endpoint, Map<String, String> query, byte[] body) {
            calls.merge(endpoint, 1, Integer::sum);
            bodies.computeIfAbsent(endpoint, ignored -> new ArrayList<>())
                    .add(body == null ? new byte[0] : body.clone());
            Reply reply = replies.getOrDefault(endpoint, new ArrayDeque<>()).pollFirst();
            if (reply == null) return CompletableFuture.failedFuture(new AssertionError("unexpected " + endpoint));
            return CompletableFuture.completedFuture(new QuestV2Client.Response(reply.status,
                    reply.body.apply(body == null ? new byte[0] : body).getBytes(StandardCharsets.UTF_8), reply.failure));
        }
    }
}
