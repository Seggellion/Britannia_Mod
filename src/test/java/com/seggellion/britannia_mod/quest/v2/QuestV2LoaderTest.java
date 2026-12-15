package com.seggellion.britannia_mod.quest.v2;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.seggellion.britannia_mod.server.http.RailsApiUrlResolver;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;
import static org.junit.jupiter.api.Assertions.*;

class QuestV2LoaderTest {
    @TempDir Path temp;

    private static final String STALE_MESSAGE = "The quest changed; its choices have been refreshed.";

    @Test
    void retiredLoaderOwnsEveryPlayerAndNeverFallsBackToLegacyInteraction() throws Exception {
        FakeExchange http = new FakeExchange();
        RecordingSink sink = new RecordingSink();
        QuestV2Loader loader = QuestV2Loader.forGameTesting(temp.resolve("retired-all"),
                new QuestV2Client(http), sink, (pending, status, reason) -> {}, Set.of(),
                QuestV2Feature.ServerState.ENABLED, true);
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();

        assertEquals(QuestV2Feature.Cohort.RETIRED, loader.cohort(first));
        assertEquals(QuestV2Feature.Cohort.RETIRED, loader.cohort(second));
        assertTrue(loader.isV2Player(first));
        assertTrue(loader.isV2Player(second));
        assertTrue(loader.interact(null, first, null, () -> true),
                "a retired-mode giver interaction must be claimed by v2 even before hello");
    }

    @Test
    void auditA1RetryResentAfterReconnectIsToldToTheResendingEpoch() throws Exception {
        FakeExchange http = new FakeExchange(); RecordingSink sink = new RecordingSink();
        UUID player = UUID.randomUUID(); MutableClock clock = new MutableClock(1_000L);
        initial(http);
        QuestV2Loader loader = productionLoader(http, sink, clock, temp.resolve("audit-a1"), player, (p, s, r) -> {});
        http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS, 503, "");
        assertTrue(loader.choose(null, player, QuestV2TestJson.RUN, QuestV2TestJson.CHOICE));
        assertEquals(1, loader.queue().all().size(), "a 503 keeps the command queued");
        loader.logout(player);
        clock.millis += 300_001L;
        loader.login(null, player, true);
        http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS, 409,
                body -> QuestV2TestJson.refusal("stale_revision", 1, body));
        for (int i = 0; i < 3; i++) initial(http);
        sink.messages.clear();
        loader.confirmHello(null, player, com.seggellion.britannia_mod.network.payload.QuestV2HelloPayload.PROTOCOL);
        assertEquals(2, http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS), "the retry was resent in epoch 2");
        assertTrue(loader.queue().all().isEmpty(), "the terminal refusal retires the command durably");
        assertTrue(sink.messages.contains(STALE_MESSAGE),
                "the epoch that resent the command must be told; messages=" + sink.messages);
    }

    @Test
    void auditA2RetrySentWhileHelloIsPendingIsToldOnceThatEpochIsCompatible() throws Exception {
        FakeExchange http = new FakeExchange(); RecordingSink sink = new RecordingSink();
        UUID player = UUID.randomUUID(); MutableClock clock = new MutableClock(1_000L);
        Path durable = temp.resolve("audit-a2");
        initial(http);
        QuestV2Loader before = productionLoader(http, sink, clock, durable, player, (p, s, r) -> {});
        http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS, 503, "");
        assertTrue(before.choose(null, player, QuestV2TestJson.RUN, QuestV2TestJson.CHOICE));
        FakeExchange restartedHttp = new FakeExchange(); RecordingSink restartedSink = new RecordingSink();
        QuestV2Loader restarted = new QuestV2Loader(durable, new QuestV2Client(restartedHttp), restartedSink, clock,
                (p, s, r) -> {}, Set.of(player), QuestV2Feature.ServerState.ENABLED);
        restarted.login(null, player, true);
        CompletableFuture<QuestV2Client.Response> answer = restartedHttp.hold(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS);
        restarted.maintain(null, player);
        assertEquals(1, restartedHttp.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS),
                "D-0119: an ENABLED server retries queued writes before the hello completes");
        for (int i = 0; i < 3; i++) initial(restartedHttp);
        restarted.confirmHello(null, player, com.seggellion.britannia_mod.network.payload.QuestV2HelloPayload.PROTOCOL);
        restartedSink.messages.clear();
        byte[] request = restartedHttp.bodies.getLast();
        answer.complete(new QuestV2Client.Response(409,
                QuestV2TestJson.refusal("stale_revision", 1, request).getBytes(StandardCharsets.UTF_8), null));
        assertTrue(restarted.queue().all().isEmpty(), "the terminal refusal retires the command durably");
        assertTrue(restartedSink.messages.contains(STALE_MESSAGE),
                "the same, now compatible, epoch sent it and must be told; messages=" + restartedSink.messages);
    }

    @Test
    void auditA3AnOldEpochSendIsNeverReboundToTheNextEpoch() throws Exception {
        FakeExchange http = new FakeExchange(); RecordingSink sink = new RecordingSink();
        UUID player = UUID.randomUUID(); MutableClock clock = new MutableClock(1_000L);
        Path durable = temp.resolve("audit-a3");
        initial(http);
        QuestV2Loader before = productionLoader(http, sink, clock, durable, player, (p, s, r) -> {});
        http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS, 503, "");
        assertTrue(before.choose(null, player, QuestV2TestJson.RUN, QuestV2TestJson.CHOICE));
        FakeExchange restartedHttp = new FakeExchange(); RecordingSink restartedSink = new RecordingSink();
        QuestV2Loader restarted = new QuestV2Loader(durable, new QuestV2Client(restartedHttp), restartedSink, clock,
                (p, s, r) -> {}, Set.of(player), QuestV2Feature.ServerState.ENABLED);
        restarted.login(null, player, true);
        CompletableFuture<QuestV2Client.Response> answer = restartedHttp.hold(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS);
        restarted.maintain(null, player);
        restarted.logout(player);
        restarted.login(null, player, true);
        for (int i = 0; i < 3; i++) initial(restartedHttp);
        restarted.confirmHello(null, player, com.seggellion.britannia_mod.network.payload.QuestV2HelloPayload.PROTOCOL);
        assertEquals(1, restartedHttp.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS), "still in flight, not resent");
        restartedSink.messages.clear();
        byte[] request = restartedHttp.bodies.getLast();
        answer.complete(new QuestV2Client.Response(409,
                QuestV2TestJson.refusal("stale_revision", 1, request).getBytes(StandardCharsets.UTF_8), null));
        assertTrue(restarted.queue().all().isEmpty(), "the durable outcome still applies");
        assertFalse(restartedSink.messages.contains(STALE_MESSAGE),
                "an answer to an epoch-1 send must not reach epoch 2; messages=" + restartedSink.messages);
    }

    @Test
    void auditB1MalformedUtf8JournalKeepsThePreviousJournal() throws Exception {
        FakeExchange http = new FakeExchange(); RecordingSink sink = new RecordingSink();
        UUID player = UUID.randomUUID(); MutableClock clock = new MutableClock(1_000L);
        initial(http);
        QuestV2Loader loader = productionLoader(http, sink, clock, temp.resolve("audit-b1"), player, (p, s, r) -> {});
        List<QuestV2Models.Projection> previous = loader.journal(player);
        assertNotNull(previous);
        String text = QuestV2TestJson.journal(null, false);
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        bytes[text.indexOf(QuestV2TestJson.CHOICE)] = (byte) 0xFF;
        CompletableFuture<QuestV2Client.Response> page = http.hold(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL);
        http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS, 200, QuestV2TestJson.requirements(false));
        loader.refresh(null, player);
        page.complete(new QuestV2Client.Response(200, bytes, null));
        assertEquals(previous, loader.journal(player), "a malformed UTF-8 page must not replace the journal; now="
                + loader.journal(player));
    }

    @Test
    void auditC1SuccessfulAnswerWithFailedRetireRunsNoFollowupBeforeTheCommit() throws Exception {
        FakeExchange http = new FakeExchange(); RecordingSink sink = new RecordingSink();
        UUID player = UUID.randomUUID(); MutableClock clock = new MutableClock(1_000L);
        Path durable = temp.resolve("audit-c1");
        initial(http);
        CompletableFuture<QuestV2Client.Response> answer = http.hold(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS);
        QuestV2Loader loader = productionLoader(http, sink, clock, durable, player, (p, s, r) -> {});
        assertTrue(loader.choose(null, player, QuestV2TestJson.RUN, QuestV2TestJson.CHOICE));
        Path blocker = durable.resolve("queue/pending.json.tmp"); Files.createDirectory(blocker);
        int readsBefore = http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS);
        int journalsBefore = sink.journals.size();
        for (int i = 0; i < 4; i++) initial(http);
        answer.complete(new QuestV2Client.Response(200,
                QuestV2TestJson.applied(http.bodies.getLast()).getBytes(StandardCharsets.UTF_8), null));
        loader.maintain(null, player);
        assertEquals(1, loader.queue().all().size(), "retire failed, so the command is still queued");
        assertEquals(readsBefore, http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS),
                "no requirements follow-up before the local commit");
        assertEquals(journalsBefore, sink.journals.size(), "no journal refresh before the local commit");
        Files.delete(blocker);
        loader.maintain(null, player);
        assertTrue(loader.queue().all().isEmpty());
        assertEquals(readsBefore + 2, http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS),
                "the committed command runs one direct read and the refresh's required read");
        assertEquals(journalsBefore + 1, sink.journals.size(),
                "the committed command refreshes exactly once");
    }

    @Test
    void auditD5SuccessfulAcceptanceWithFailedRetireDefersAllEffectsUntilCommit() throws Exception {
        FakeExchange http = new FakeExchange(); RecordingSink sink = new RecordingSink();
        UUID player = UUID.randomUUID(); Path durable = temp.resolve("audit-d5-acceptance");
        QuestV2Loader loader = productionOfferSession(http, sink, player, durable);
        CompletableFuture<QuestV2Client.Response> answer = http.hold(RailsApiUrlResolver.Endpoint.QUEST_V2_ACCEPTANCES);
        assertTrue(loader.accept(null, player, sink.offerTokens.getLast(), 0));
        Path blocker = durable.resolve("queue/pending.json.tmp"); Files.createDirectory(blocker);
        int readsBefore = http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS);
        int journalsBefore = sink.journals.size();
        int modesBefore = sink.modePlayers.size();
        for (int i = 0; i < 4; i++) initial(http);
        answer.complete(new QuestV2Client.Response(200,
                QuestV2TestJson.accepted(http.bodies.getLast()).getBytes(StandardCharsets.UTF_8), null));
        for (int tick = 0; tick < 10; tick++) loader.maintain(null, player);
        assertEquals(1, loader.queue().all().size());
        assertEquals(readsBefore, http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS));
        assertEquals(journalsBefore, sink.journals.size());
        assertEquals(modesBefore, sink.modePlayers.size(), "MODE is a post-commit session effect");
        Files.delete(blocker);
        loader.maintain(null, player);
        assertTrue(loader.queue().all().isEmpty());
        assertEquals(readsBefore + 2, http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS));
        assertEquals(journalsBefore + 1, sink.journals.size());
        assertEquals(modesBefore + 2, sink.modePlayers.size(),
                "the committed MODE effect and its journal refresh both announce v2 mode");
    }

    @Test
    void auditS1bEveryRetriedCommandOutcomeUsesTheEpochThatResentIt() throws Exception {
        RetryScenario unavailable = retriedCommand("choice", 422,
                body -> QuestV2TestJson.refusal("choice_unavailable", 5, body));
        assertTrue(unavailable.sink.messages.contains("That choice is no longer available."));
        assertTrue(unavailable.loader.queue().all().isEmpty());

        RetryScenario unauthorized = retriedCommand("unauthorized", 401,
                ignored -> "{\"error\":\"unauthorized\"}");
        assertTrue(unauthorized.sink.messages.stream().anyMatch(value -> value.contains("not authorized")));
        assertTrue(unauthorized.loader.queue().all().isEmpty());

        RetryScenario applied = retriedCommand("applied", 200, QuestV2TestJson::applied);
        assertTrue(applied.loader.queue().all().isEmpty());
        assertTrue(applied.http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS)
                > applied.requirementsBefore, "the resending epoch runs the success follow-up");
        assertTrue(applied.sink.journals.size() > applied.journalsBefore,
                "the resending epoch refreshes after success");

        RetryScenario malformed = retriedCommand("malformed", 200, ignored -> "{}");
        assertEquals(1, malformed.loader.queue().all().size());
        assertTrue(malformed.loader.queue().all().getFirst().held());
        assertTrue(malformed.sink.messages.contains(
                "A quest request could not be confirmed and is waiting for review."));
    }

    @Test
    void auditS1cRetriedAcceptanceSuccessAndCapabilityRefusalUseTheResendingEpoch() throws Exception {
        FakeExchange successHttp = new FakeExchange(); RecordingSink successSink = new RecordingSink();
        UUID successPlayer = UUID.randomUUID(); MutableClock successClock = new MutableClock(1_000L);
        Path successDurable = temp.resolve("audit-s1c-success");
        initial(successHttp);
        QuestV2Loader success = productionLoader(successHttp, successSink, successClock, successDurable,
                successPlayer, (p, s, r) -> {});
        successHttp.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_OFFERS, 200, QuestV2TestJson.offers());
        assertTrue(success.interact(null, successPlayer, UUID.randomUUID(), () -> true));
        successHttp.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_ACCEPTANCES, 503, "");
        assertTrue(success.accept(null, successPlayer, successSink.offerTokens.getLast(), 0));
        success.logout(successPlayer); successClock.millis += 300_001L; success.login(null, successPlayer, true);
        successHttp.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_ACCEPTANCES, 200, QuestV2TestJson::accepted);
        for (int i = 0; i < 4; i++) initial(successHttp);
        successSink.messages.clear();
        success.confirmHello(null, successPlayer,
                com.seggellion.britannia_mod.network.payload.QuestV2HelloPayload.PROTOCOL);
        assertTrue(successSink.messages.contains("Quest accepted."));
        assertTrue(successSink.modePlayers.contains(successPlayer));

        FakeExchange refusalHttp = new FakeExchange(); RecordingSink refusalSink = new RecordingSink();
        UUID refusalPlayer = UUID.randomUUID(); MutableClock refusalClock = new MutableClock(1_000L);
        Path refusalDurable = temp.resolve("audit-s1c-refusal");
        initial(refusalHttp);
        QuestV2Loader refusal = productionLoader(refusalHttp, refusalSink, refusalClock, refusalDurable,
                refusalPlayer, (p, s, r) -> {});
        refusalHttp.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_OFFERS, 200, QuestV2TestJson.offers());
        assertTrue(refusal.interact(null, refusalPlayer, UUID.randomUUID(), () -> true));
        refusalHttp.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_ACCEPTANCES, 503, "");
        assertTrue(refusal.accept(null, refusalPlayer, refusalSink.offerTokens.getLast(), 0));
        refusal.logout(refusalPlayer); refusalClock.millis += 300_001L; refusal.login(null, refusalPlayer, true);
        CompletableFuture<QuestV2Client.Response> held = refusalHttp.hold(
                RailsApiUrlResolver.Endpoint.QUEST_V2_ACCEPTANCES);
        for (int i = 0; i < 3; i++) initial(refusalHttp);
        refusal.confirmHello(null, refusalPlayer,
                com.seggellion.britannia_mod.network.payload.QuestV2HelloPayload.PROTOCOL);
        refusalHttp.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_OFFERS, 200, QuestV2TestJson.offers());
        assertTrue(refusal.interact(null, refusalPlayer, UUID.randomUUID(), () -> true));
        UUID replacementToken = refusalSink.offerTokens.getLast();
        held.complete(new QuestV2Client.Response(422,
                "{\"contract_version\":2,\"result\":\"refused\",\"reason\":\"unsupported_capability\"}"
                        .getBytes(StandardCharsets.UTF_8), null));
        assertFalse(refusal.accept(null, refusalPlayer, replacementToken, 0),
                "the capability refusal withdraws the offer session in the resending epoch");
    }

    private RetryScenario retriedCommand(String suffix, int status, Function<byte[], String> response) throws Exception {
        FakeExchange http = new FakeExchange(); RecordingSink sink = new RecordingSink();
        UUID player = UUID.randomUUID(); MutableClock clock = new MutableClock(1_000L);
        initial(http);
        QuestV2Loader loader = productionLoader(http, sink, clock, temp.resolve("audit-s1b-" + suffix),
                player, (p, s, r) -> {});
        http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS, 503, "");
        assertTrue(loader.choose(null, player, QuestV2TestJson.RUN, QuestV2TestJson.CHOICE));
        loader.logout(player); clock.millis += 300_001L; loader.login(null, player, true);
        http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS, status, response);
        for (int i = 0; i < 5; i++) initial(http);
        sink.messages.clear();
        int requirementsBefore = http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS);
        int journalsBefore = sink.journals.size();
        loader.confirmHello(null, player,
                com.seggellion.britannia_mod.network.payload.QuestV2HelloPayload.PROTOCOL);
        return new RetryScenario(loader, http, sink, requirementsBefore, journalsBefore);
    }

    private record RetryScenario(QuestV2Loader loader, FakeExchange http, RecordingSink sink,
                                 int requirementsBefore, int journalsBefore) {}

    @Test
    void productionEntryWaitsForHelloThenOpensAndConsumesAGiverBoundOfferSession() throws Exception {
        FakeExchange http = new FakeExchange(); RecordingSink sink = new RecordingSink(); UUID player = UUID.randomUUID();
        MutableClock clock = new MutableClock(1_000L);
        QuestV2Loader loader = new QuestV2Loader(temp, new QuestV2Client(http), sink, clock,
                (pending, status, reason) -> {}, Set.of(player), QuestV2Feature.ServerState.ENABLED);

        loader.login(null, player, true);
        assertEquals(List.of(player), sink.helloPlayers);
        assertTrue(loader.interact(null, player, UUID.randomUUID(), () -> true));
        assertEquals(0, http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_OFFERS));

        initial(http);
        loader.confirmHello(null, player, com.seggellion.britannia_mod.network.payload.QuestV2HelloPayload.PROTOCOL);
        assertEquals(List.of(false), sink.suspendedModes);
        http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_OFFERS, 200, QuestV2TestJson.offers());
        UUID giver = UUID.randomUUID();
        assertTrue(loader.interact(null, player, giver, () -> true));
        assertEquals(Map.of("contract_version", "2", "giver_public_id", giver.toString()),
                http.queries.getLast());
        assertEquals(1, sink.offerCounts.getLast());

        CompletableFuture<QuestV2Client.Response> accepted = http.hold(RailsApiUrlResolver.Endpoint.QUEST_V2_ACCEPTANCES);
        assertTrue(loader.accept(null, player, sink.offerTokens.getLast(), 0));
        assertFalse(loader.accept(null, player, sink.offerTokens.getLast(), 0), "the session is single use");
        assertEquals(1, http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_ACCEPTANCES));
        assertEquals(1, loader.queue().all().size());
        accepted.complete(new QuestV2Client.Response(503, new byte[0], null));
    }

    @Test
    void onlyTheCurrentGiversOfferedDefinitionCanBeAccepted() throws Exception {
        FakeExchange http = new FakeExchange(); RecordingSink sink = new RecordingSink(); UUID player = UUID.randomUUID();
        QuestV2Loader loader = new QuestV2Loader(temp, new QuestV2Client(http), sink, Clock.systemUTC(),
                (pending, status, reason) -> {}, Set.of(player), QuestV2Feature.ServerState.ENABLED);
        initial(http);
        loader.login(null, player, true);
        loader.confirmHello(null, player,
                com.seggellion.britannia_mod.network.payload.QuestV2HelloPayload.PROTOCOL);

        UUID firstGiver = UUID.randomUUID();
        UUID secondGiver = UUID.randomUUID();
        UUID firstDefinition = UUID.fromString("20000000-0000-4000-8000-000000000001");
        UUID secondDefinition = UUID.fromString("20000000-0000-4000-8000-000000000099");
        http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_OFFERS, 200, QuestV2TestJson.offers());
        assertTrue(loader.interact(null, player, firstGiver, () -> true));
        UUID firstToken = sink.offerTokens.getLast();
        assertEquals(Map.of("contract_version", "2", "giver_public_id", firstGiver.toString()),
                http.queries.getLast());

        http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_OFFERS, 200,
                QuestV2TestJson.offers().replace(firstDefinition.toString(), secondDefinition.toString()));
        assertTrue(loader.interact(null, player, secondGiver, () -> true));
        UUID secondToken = sink.offerTokens.getLast();
        assertEquals(Map.of("contract_version", "2", "giver_public_id", secondGiver.toString()),
                http.queries.getLast());

        assertFalse(loader.accept(null, player, firstToken, 0),
                "an offer from the replaced giver session must be refused locally");
        assertEquals(0, http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_ACCEPTANCES));
        CompletableFuture<QuestV2Client.Response> held = http.hold(RailsApiUrlResolver.Endpoint.QUEST_V2_ACCEPTANCES);
        assertTrue(loader.accept(null, player, secondToken, 0));
        assertEquals(1, http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_ACCEPTANCES));
        JsonObject request = JsonParser.parseString(new String(http.bodies.getLast(), StandardCharsets.UTF_8))
                .getAsJsonObject();
        assertEquals(secondDefinition.toString(), request.get("quest_definition_public_id").getAsString());
        held.complete(new QuestV2Client.Response(503, new byte[0], null));
    }

    @Test
    void giverWithoutPublicIdWithdrawsTheSessionClearsTheClientAndRejectsALateResponse() throws Exception {
        UUID player = UUID.randomUUID(); UUID giver = UUID.randomUUID();
        FakeExchange http = new FakeExchange(); RecordingSink sink = new RecordingSink();
        QuestV2Loader loader = new QuestV2Loader(temp.resolve("missing-giver-session"),
                new QuestV2Client(http), sink, Clock.systemUTC(),
                (pending, status, reason) -> {}, Set.of(player), QuestV2Feature.ServerState.ENABLED);
        initial(http);
        loader.login(null, player, true);
        loader.confirmHello(null, player,
                com.seggellion.britannia_mod.network.payload.QuestV2HelloPayload.PROTOCOL);
        http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_OFFERS, 200, QuestV2TestJson.offers());
        assertTrue(loader.interact(null, player, giver, () -> true));
        UUID oldToken = sink.offerTokens.getLast();

        assertTrue(loader.interact(null, player, null, () -> true));
        assertEquals(List.of(1, 0), sink.offerCounts,
                "the missing public id must replace the visible offers with an empty set");
        assertFalse(loader.accept(null, player, oldToken, 0));
        assertEquals(0, http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_ACCEPTANCES));
        assertFalse(offerSessionExists(loader, player));

        UUID latePlayer = UUID.randomUUID();
        FakeExchange lateHttp = new FakeExchange(); RecordingSink lateSink = new RecordingSink();
        QuestV2Loader lateLoader = new QuestV2Loader(temp.resolve("missing-giver-late-response"),
                new QuestV2Client(lateHttp), lateSink, Clock.systemUTC(),
                (pending, status, reason) -> {}, Set.of(latePlayer), QuestV2Feature.ServerState.ENABLED);
        initial(lateHttp);
        lateLoader.login(null, latePlayer, true);
        lateLoader.confirmHello(null, latePlayer,
                com.seggellion.britannia_mod.network.payload.QuestV2HelloPayload.PROTOCOL);
        CompletableFuture<QuestV2Client.Response> late =
                lateHttp.hold(RailsApiUrlResolver.Endpoint.QUEST_V2_OFFERS);
        assertTrue(lateLoader.interact(null, latePlayer, giver, () -> true));
        assertTrue(lateLoader.interact(null, latePlayer, null, () -> true));
        late.complete(new QuestV2Client.Response(200,
                QuestV2TestJson.offers().getBytes(StandardCharsets.UTF_8), null));

        assertEquals(List.of(0), lateSink.offerCounts,
                "the invalidation frame must be the only offer frame installed");
        assertFalse(offerSessionExists(lateLoader, latePlayer));
        assertFalse(lateLoader.accept(null, latePlayer, lateSink.offerTokens.getFirst(), 0));
        assertEquals(0, lateHttp.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_ACCEPTANCES));
    }

    @Test
    void releasedRevisionSixOfferCasesDriveLoaderRequestAndResponseHandling() throws Exception {
        JsonArray cases;
        try (var stream = QuestV2LoaderTest.class.getResourceAsStream(
                "/quest_platform_contract/v2-r6/offers.json")) {
            assertNotNull(stream);
            cases = JsonParser.parseString(new String(stream.readAllBytes(), StandardCharsets.UTF_8))
                    .getAsJsonObject().getAsJsonArray("cases");
        }
        assertEquals(List.of("known_giver", "unbound_giver", "malformed_giver", "no_giver"),
                cases.asList().stream().map(value -> value.getAsJsonObject().get("name").getAsString()).toList());

        for (var value : cases) {
            JsonObject testCase = value.getAsJsonObject();
            String name = testCase.get("name").getAsString();
            String fixtureQuery = testCase.getAsJsonObject("request").get("query").getAsString();
            UUID giver = fixtureQuery.contains("giver_public_id=")
                    ? firstGiverPublicId(fixtureQuery) : UUID.randomUUID();
            int status = testCase.get("http_status").getAsInt();
            JsonObject response = testCase.getAsJsonObject("response");
            FakeExchange http = new FakeExchange(); RecordingSink sink = new RecordingSink();
            http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_OFFERS, status, response.toString());
            QuestV2Loader loader = new QuestV2Loader(temp.resolve("v2-r6-" + name),
                    new QuestV2Client(http), sink);

            List<QuestV2Loader.Offer> installed = loader.offers(null, UUID.randomUUID(), giver).join();
            int expectedCount = status == 200 ? response.getAsJsonArray("offers").size() : 0;
            assertEquals(expectedCount, installed.size(), name);
            assertEquals(Map.of("contract_version", "2", "giver_public_id", giver.toString()),
                    http.queries.getLast(), name);
            if (name.equals("malformed_giver")) {
                assertEquals(2, fixtureQuery.split("giver_public_id=", -1).length - 1,
                        "the released malformed case has two giver values, while the UUID client emits one");
            } else if (name.equals("no_giver")) {
                assertFalse(fixtureQuery.contains("giver_public_id="),
                        "the released compatibility case has no giver, while production reads always name one");
            }
        }
    }

    @Test
    void listedProductionSessionInstallsACompleteEmptyJournalWithoutGrantingDurableMode() throws Exception {
        FakeExchange http = new FakeExchange(); RecordingSink sink = new RecordingSink(); UUID player = UUID.randomUUID();
        QuestV2Loader loader = new QuestV2Loader(temp, new QuestV2Client(http), sink, Clock.systemUTC(),
                (pending, status, reason) -> {}, Set.of(player), QuestV2Feature.ServerState.ENABLED);
        http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL, 200, QuestV2TestJson.emptyJournal());
        loader.login(null, player, true);
        loader.confirmHello(null, player, com.seggellion.britannia_mod.network.payload.QuestV2HelloPayload.PROTOCOL);
        assertEquals(List.of(), loader.journal(player));
        assertEquals(1, sink.journals.size());
        assertFalse(loader.isV2Player(player), "the file list selects but never grants durable admission");
    }

    @Test
    void productionOfferSessionIsClearedBeforeAReadAndCannotBeRestoredByAnOlderResponse() throws Exception {
        FakeExchange http = new FakeExchange(); RecordingSink sink = new RecordingSink(); UUID player = UUID.randomUUID();
        QuestV2Loader loader = new QuestV2Loader(temp, new QuestV2Client(http), sink, Clock.systemUTC(),
                (pending, status, reason) -> {}, Set.of(player), QuestV2Feature.ServerState.ENABLED);
        initial(http);
        loader.login(null, player, true);
        loader.confirmHello(null, player, com.seggellion.britannia_mod.network.payload.QuestV2HelloPayload.PROTOCOL);

        http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_OFFERS, 200, QuestV2TestJson.offers());
        assertTrue(loader.interact(null, player, UUID.randomUUID(), () -> true));
        UUID priorToken = sink.offerTokens.getLast();

        CompletableFuture<QuestV2Client.Response> older = http.hold(RailsApiUrlResolver.Endpoint.QUEST_V2_OFFERS);
        http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_OFFERS, 422,
                QuestV2TestJson.refusal("unsupported_capability", 0));
        assertTrue(loader.interact(null, player, UUID.randomUUID(), () -> true));
        assertFalse(loader.accept(null, player, priorToken, 0), "starting the read withdraws the prior session");
        assertTrue(loader.interact(null, player, UUID.randomUUID(), () -> true));
        older.complete(new QuestV2Client.Response(200,
                QuestV2TestJson.offers().getBytes(StandardCharsets.UTF_8), null));

        assertEquals(1, sink.offerTokens.size(), "neither the revocation nor stale response installs a session");
        assertFalse(loader.accept(null, player, priorToken, 0));
        assertEquals(0, http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_ACCEPTANCES));
    }

    @Test
    void prerequisiteOfferOmissionAndGenericNotFoundRefusalStayServerAuthoritative() throws Exception {
        UUID player = UUID.randomUUID();
        UUID definition = UUID.fromString("20000000-0000-4000-8000-000000000001");

        FakeExchange omittedHttp = new FakeExchange();
        RecordingSink omittedSink = new RecordingSink();
        omittedHttp.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_OFFERS, 200,
                "{\"contract_version\":2,\"offers\":[]}");
        QuestV2Loader omitted = new QuestV2Loader(temp.resolve("prerequisite-omitted"),
                new QuestV2Client(omittedHttp), omittedSink);
        assertTrue(omitted.offers(null, player, UUID.randomUUID()).join().isEmpty(),
                "an unmet prerequisite is omitted by the authoritative offers response");
        assertFalse(omitted.accept(null, player, definition),
                "a definition absent from authoritative offers must not be accepted");
        assertEquals(0, omittedHttp.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_ACCEPTANCES));

        FakeExchange refusedHttp = new FakeExchange();
        RecordingSink refusedSink = new RecordingSink();
        refusedHttp.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_OFFERS, 200, QuestV2TestJson.offers());
        refusedHttp.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_ACCEPTANCES, 404,
                "{\"contract_version\":2,\"result\":\"refused\",\"reason\":\"not_found\"}");
        QuestV2Loader refused = new QuestV2Loader(temp.resolve("generic-not-found-race"),
                new QuestV2Client(refusedHttp), refusedSink);
        assertEquals(1, refused.offers(null, player, UUID.randomUUID()).join().size());
        assertTrue(refused.accept(null, player, definition));
        assertTrue(refused.queue().all().isEmpty(), "the terminal generic refusal must retire durably");
        assertTrue(refusedSink.messages.contains(
                "That quest is not available. You may need to complete prerequisite quests, "
                        + "or the offer may have changed. Try again."),
                "not_found must cover prerequisites without claiming the undisclosed refusal cause");
        JsonObject request = JsonParser.parseString(
                new String(refusedHttp.bodies.getLast(), StandardCharsets.UTF_8)).getAsJsonObject();
        assertEquals(Set.of("contract_version", "player_uuid", "quest_definition_public_id",
                "acceptance_replay_identity"), request.keySet(),
                "the server-authenticated acceptance request must contain no client capability claim");
    }

    @Test
    void suspendedProductionSessionSendsOnlyModeAndNeverTouchesRailsOrDisk() throws Exception {
        FakeExchange http = new FakeExchange(); RecordingSink sink = new RecordingSink(); UUID player = UUID.randomUUID();
        Path durable = temp.resolve("absent");
        QuestV2Loader loader = new QuestV2Loader(durable, new QuestV2Client(http), sink,
                Clock.systemUTC(), (pending, status, reason) -> {}, Set.of(player),
                QuestV2Feature.ServerState.SUSPENDED);
        loader.login(null, player, true);
        loader.confirmHello(null, player, com.seggellion.britannia_mod.network.payload.QuestV2HelloPayload.PROTOCOL);
        assertEquals(List.of(true), sink.suspendedModes);
        assertTrue(loader.interact(null, player, UUID.randomUUID(), () -> true));
        assertFalse(loader.choose(null, player, QuestV2TestJson.RUN, QuestV2TestJson.CHOICE));
        assertFalse(Files.exists(durable));
        assertTrue(http.calls.isEmpty());
    }

    @Test
    void incompatibleAndTimedOutEpochsFailSafe() throws Exception {
        FakeExchange http = new FakeExchange(); RecordingSink sink = new RecordingSink(); UUID player = UUID.randomUUID();
        MutableClock clock = new MutableClock(0L);
        QuestV2Loader loader = new QuestV2Loader(temp, new QuestV2Client(http), sink, clock,
                (pending, status, reason) -> {}, Set.of(player), QuestV2Feature.ServerState.ENABLED);
        loader.login(null, player, false);
        assertTrue(loader.interact(null, player, UUID.randomUUID(), () -> true));
        assertTrue(http.calls.isEmpty());
        loader.login(null, player, true);
        clock.millis = 10_001L;
        loader.checkHelloTimeout(player);
        loader.confirmHello(null, player, com.seggellion.britannia_mod.network.payload.QuestV2HelloPayload.PROTOCOL);
        assertTrue(sink.suspendedModes.isEmpty());
        assertTrue(http.calls.isEmpty());
    }

    @Test
    void newerRevocationWinsWhenAnOlderOfferResponseArrivesLast() throws Exception {
        FakeExchange http = new FakeExchange(); RecordingSink sink = new RecordingSink(); UUID player = UUID.randomUUID();
        UUID definition = UUID.fromString("20000000-0000-4000-8000-000000000001");
        CompletableFuture<QuestV2Client.Response> older = http.hold(RailsApiUrlResolver.Endpoint.QUEST_V2_OFFERS);
        http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_OFFERS, 422,
                QuestV2TestJson.refusal("unsupported_capability", 0));
        QuestV2Loader loader = loader(http, sink);
        CompletableFuture<List<QuestV2Loader.Offer>> oldRead = loader.offers(null, player, UUID.randomUUID());
        assertTrue(loader.offers(null, player, UUID.randomUUID()).join().isEmpty());
        older.complete(new QuestV2Client.Response(200,
                QuestV2TestJson.offers().getBytes(StandardCharsets.UTF_8), null));
        assertTrue(oldRead.join().isEmpty());
        assertFalse(loader.accept(null, player, definition));
        assertEquals(0, http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_ACCEPTANCES));
    }

    @Test
    void onlyTheNewerOfTwoOverlappingSuccessfulOfferReadsInstalls() throws Exception {
        FakeExchange http = new FakeExchange(); RecordingSink sink = new RecordingSink(); UUID player = UUID.randomUUID();
        CompletableFuture<QuestV2Client.Response> older = http.hold(RailsApiUrlResolver.Endpoint.QUEST_V2_OFFERS);
        String newerJson = QuestV2TestJson.offers().replace(
                "20000000-0000-4000-8000-000000000001", "20000000-0000-4000-8000-000000000099");
        http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_OFFERS, 200, newerJson);
        QuestV2Loader loader = loader(http, sink);
        CompletableFuture<List<QuestV2Loader.Offer>> oldRead = loader.offers(null, player, UUID.randomUUID());
        List<QuestV2Loader.Offer> newer = loader.offers(null, player, UUID.randomUUID()).join();
        older.complete(new QuestV2Client.Response(200,
                QuestV2TestJson.offers().getBytes(StandardCharsets.UTF_8), null));
        assertTrue(oldRead.join().isEmpty());
        assertEquals(UUID.fromString("20000000-0000-4000-8000-000000000099"),
                newer.getFirst().questDefinitionPublicId());
        assertFalse(loader.accept(null, player,
                UUID.fromString("20000000-0000-4000-8000-000000000001")));
    }

    @Test
    void anOfferResponseAboveTheWireCountLimitInstallsNothing() throws Exception {
        FakeExchange http = new FakeExchange(); RecordingSink sink = new RecordingSink(); UUID player = UUID.randomUUID();
        JsonObject root = JsonParser.parseString(QuestV2TestJson.offers()).getAsJsonObject();
        var offer = root.getAsJsonArray("offers").get(0).deepCopy();
        JsonArray excessive = new JsonArray();
        for (int index = 0; index < 26; index++) excessive.add(offer.deepCopy());
        root.add("offers", excessive);
        http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_OFFERS, 200, root.toString());
        QuestV2Loader loader = loader(http, sink);
        assertTrue(loader.offers(null, player, UUID.randomUUID()).join().isEmpty());
        assertFalse(loader.accept(null, player,
                UUID.fromString("20000000-0000-4000-8000-000000000001")));
    }

    @Test
    void offerResponseRequiresTheExactEnvelopeBeforeOpeningAProductionSession() throws Exception {
        FakeExchange http = new FakeExchange(); RecordingSink sink = new RecordingSink(); UUID player = UUID.randomUUID();
        QuestV2Loader loader = new QuestV2Loader(temp, new QuestV2Client(http), sink, Clock.systemUTC(),
                (pending, status, reason) -> {}, Set.of(player), QuestV2Feature.ServerState.ENABLED);
        initial(http);
        loader.login(null, player, true);
        loader.confirmHello(null, player,
                com.seggellion.britannia_mod.network.payload.QuestV2HelloPayload.PROTOCOL);
        JsonObject response = JsonParser.parseString(QuestV2TestJson.offers()).getAsJsonObject();
        response.addProperty("unknown", "content");
        http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_OFFERS, 200, response.toString());

        assertTrue(loader.interact(null, player, UUID.randomUUID(), () -> true));
        assertTrue(sink.offerTokens.isEmpty(), "an invalid envelope must not open an offer session");
        assertTrue(sink.offerCounts.isEmpty(), "an invalid envelope must not send an OFFERS frame");
        assertTrue(sink.messages.stream().anyMatch(message -> message.contains("offers are unavailable")));
        assertFalse(loader.accept(null, player, UUID.randomUUID(), 0));
        assertEquals(0, http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_ACCEPTANCES));
    }

    @Test
    void offerResponseUuidsAllowOnlyCanonicalGroupingWithCaseRepair() throws Exception {
        List<String> malformed = List.of("1-1-1-1-1", "aaaaaaaa00004ccc8dddeeeeeeeeeeee",
                "{aaaaaaaa-bbbb-4ccc-8ddd-eeeeeeeeeeee}", "aaaaaaaaa-bbbb-4ccc-8ddd-eeeeeeeeeeee");
        for (int index = 0; index < malformed.size(); index++) {
            FakeExchange http = new FakeExchange(); RecordingSink sink = new RecordingSink();
            JsonObject response = JsonParser.parseString(QuestV2TestJson.offers()).getAsJsonObject();
            response.getAsJsonArray("offers").get(0).getAsJsonObject()
                    .addProperty("quest_definition_public_id", malformed.get(index));
            http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_OFFERS, 200, response.toString());
            QuestV2Loader loader = new QuestV2Loader(temp.resolve("offer-uuid-" + index),
                    new QuestV2Client(http), sink);
            assertTrue(loader.offers(null, UUID.randomUUID(), UUID.randomUUID()).join().isEmpty(), malformed.get(index));
        }

        FakeExchange uppercaseHttp = new FakeExchange(); RecordingSink uppercaseSink = new RecordingSink();
        JsonObject uppercase = JsonParser.parseString(QuestV2TestJson.offers()).getAsJsonObject();
        uppercase.getAsJsonArray("offers").get(0).getAsJsonObject()
                .addProperty("quest_definition_public_id", "AAAAAAAA-BBBB-4CCC-8DDD-EEEEEEEEEEEE");
        uppercaseHttp.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_OFFERS, 200, uppercase.toString());
        QuestV2Loader uppercaseLoader = new QuestV2Loader(temp.resolve("offer-uuid-uppercase"),
                new QuestV2Client(uppercaseHttp), uppercaseSink);
        assertEquals(UUID.fromString("aaaaaaaa-bbbb-4ccc-8ddd-eeeeeeeeeeee"),
                uppercaseLoader.offers(null, UUID.randomUUID(), UUID.randomUUID()).join().getFirst().questDefinitionPublicId());
    }

    @Test
    void heldOfferResponseCannotCrossLogoutBoundary() throws Exception {
        FakeExchange http = new FakeExchange(); RecordingSink sink = new RecordingSink(); UUID player = UUID.randomUUID();
        CompletableFuture<QuestV2Client.Response> held = http.hold(RailsApiUrlResolver.Endpoint.QUEST_V2_OFFERS);
        QuestV2Loader loader = loader(http, sink);
        CompletableFuture<List<QuestV2Loader.Offer>> oldRead = loader.offers(null, player, UUID.randomUUID());
        loader.logout(player);
        held.complete(new QuestV2Client.Response(200,
                QuestV2TestJson.offers().getBytes(StandardCharsets.UTF_8), null));
        assertTrue(oldRead.join().isEmpty());
        assertFalse(loader.accept(null, player,
                UUID.fromString("20000000-0000-4000-8000-000000000001")));
    }

    @Test
    void heldProductionOfferResponseCannotCrossDisconnectAndReconnect() throws Exception {
        FakeExchange http = new FakeExchange(); RecordingSink sink = new RecordingSink(); UUID player = UUID.randomUUID();
        QuestV2Loader loader = new QuestV2Loader(temp, new QuestV2Client(http), sink, Clock.systemUTC(),
                (pending, status, reason) -> {}, Set.of(player), QuestV2Feature.ServerState.ENABLED);
        initial(http);
        loader.login(null, player, true);
        loader.confirmHello(null, player, com.seggellion.britannia_mod.network.payload.QuestV2HelloPayload.PROTOCOL);
        CompletableFuture<QuestV2Client.Response> held = http.hold(RailsApiUrlResolver.Endpoint.QUEST_V2_OFFERS);
        assertTrue(loader.interact(null, player, UUID.randomUUID(), () -> true));

        loader.logout(player);
        initial(http);
        loader.login(null, player, true);
        loader.confirmHello(null, player, com.seggellion.britannia_mod.network.payload.QuestV2HelloPayload.PROTOCOL);
        http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_OFFERS, 200, QuestV2TestJson.offers());
        assertTrue(loader.interact(null, player, UUID.randomUUID(), () -> true));
        UUID currentToken = sink.offerTokens.getLast();

        held.complete(new QuestV2Client.Response(200,
                QuestV2TestJson.offers().getBytes(StandardCharsets.UTF_8), null));
        assertEquals(1, sink.offerTokens.size(), "the prior epoch cannot publish after reconnect");
        CompletableFuture<QuestV2Client.Response> accepted = http.hold(RailsApiUrlResolver.Endpoint.QUEST_V2_ACCEPTANCES);
        assertTrue(loader.accept(null, player, currentToken, 0));
        accepted.complete(new QuestV2Client.Response(503, new byte[0], null));
    }

    @Test
    void staleCapabilityRefusalRetiresItsWriteWithoutWithdrawingReplacementSessionOffers() throws Exception {
        FakeExchange http = new FakeExchange(); RecordingSink sink = new RecordingSink(); UUID player = UUID.randomUUID();
        List<String> removals = new ArrayList<>();
        QuestV2Loader loader = new QuestV2Loader(temp, new QuestV2Client(http), sink, Clock.systemUTC(),
                (pending, status, reason) -> removals.add(status + ":" + reason), Set.of(player),
                QuestV2Feature.ServerState.ENABLED);
        initial(http);
        loader.login(null, player, true);
        loader.confirmHello(null, player, com.seggellion.britannia_mod.network.payload.QuestV2HelloPayload.PROTOCOL);

        CompletableFuture<QuestV2Client.Response> oldRefusal =
                http.hold(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS);
        assertTrue(loader.choose(null, player, QuestV2TestJson.RUN, QuestV2TestJson.CHOICE));
        byte[] oldRequest = http.bodies.getLast().clone();

        loader.logout(player);
        initial(http);
        loader.login(null, player, true);
        loader.confirmHello(null, player, com.seggellion.britannia_mod.network.payload.QuestV2HelloPayload.PROTOCOL);
        http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_OFFERS, 200, QuestV2TestJson.offers());
        assertTrue(loader.interact(null, player, UUID.randomUUID(), () -> true));
        UUID replacementToken = sink.offerTokens.getLast();

        oldRefusal.complete(new QuestV2Client.Response(422,
                QuestV2TestJson.refusal("unsupported_capability", 4, oldRequest)
                        .getBytes(StandardCharsets.UTF_8), null));

        assertTrue(loader.queue().all().isEmpty(), "the old terminal answer still retires its durable write");
        assertEquals(List.of("422:unsupported_capability"), removals);
        CompletableFuture<QuestV2Client.Response> accepted =
                http.hold(RailsApiUrlResolver.Endpoint.QUEST_V2_ACCEPTANCES);
        assertTrue(loader.accept(null, player, replacementToken, 0),
                "the old refusal must not revoke the replacement epoch's offer token or session");
        accepted.complete(new QuestV2Client.Response(503, new byte[0], null));
    }

    @Test
    void revokedCapabilityOfferIsNotExposedAndCannotBeAccepted() throws Exception {
        FakeExchange http = new FakeExchange(); RecordingSink sink = new RecordingSink(); UUID player = UUID.randomUUID();
        UUID definition = UUID.fromString("20000000-0000-4000-8000-000000000001");
        http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_OFFERS, 200, QuestV2TestJson.offers());
        http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_OFFERS, 422,
                QuestV2TestJson.refusal("unsupported_capability", 0));
        QuestV2Loader loader = loader(http, sink);
        assertEquals(1, loader.offers(null, player, UUID.randomUUID()).join().size());
        assertTrue(loader.offers(null, player, UUID.randomUUID()).join().isEmpty());
        assertFalse(loader.accept(null, player, definition));
        assertEquals(0, http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_ACCEPTANCES));
    }

    @Test
    void offeredQuestAcceptanceIsPersistedBeforeSend() throws Exception {
        FakeExchange http = new FakeExchange(); RecordingSink sink = new RecordingSink(); UUID player = UUID.randomUUID();
        UUID definition = UUID.fromString("20000000-0000-4000-8000-000000000001");
        http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_OFFERS, 200, QuestV2TestJson.offers());
        CompletableFuture<QuestV2Client.Response> held = http.hold(RailsApiUrlResolver.Endpoint.QUEST_V2_ACCEPTANCES);
        QuestV2Loader loader = loader(http, sink); assertEquals(1, loader.offers(null, player, UUID.randomUUID()).join().size());
        assertTrue(loader.accept(null, player, definition));
        assertEquals(1, loader.queue().all().size());
        UUID durableIdentity = loader.queue().all().getFirst().replayIdentity();
        JsonObject sent = JsonParser.parseString(new String(http.bodies.getLast(), StandardCharsets.UTF_8)).getAsJsonObject();
        assertEquals(durableIdentity.toString(), sent.get("acceptance_replay_identity").getAsString());
        held.complete(new QuestV2Client.Response(503, new byte[0], null));
    }

    @Test
    void failedQueuePersistenceNeverMakesTheAcceptanceSendable() throws Exception {
        FakeExchange http = new FakeExchange(); RecordingSink sink = new RecordingSink(); UUID player = UUID.randomUUID();
        UUID definition = UUID.fromString("20000000-0000-4000-8000-000000000001");
        http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_OFFERS, 200, QuestV2TestJson.offers());
        QuestV2Loader loader = loader(http, sink);
        assertEquals(1, loader.offers(null, player, UUID.randomUUID()).join().size());
        Files.createDirectory(temp.resolve("queue").resolve("pending.json.tmp"));

        assertThrows(java.io.IOException.class, () -> loader.accept(null, player, definition));
        assertTrue(loader.queue().all().isEmpty());
        assertFalse(loader.hasPendingRequests(player));
        assertEquals(0, http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_ACCEPTANCES));

        loader.maintain(null, player);
        assertEquals(0, http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_ACCEPTANCES),
                "a later maintenance pass must not send an identity whose save failed");
    }

    @Test
    void fullQueueKeepsOfferTokenValidForASuccessfulRetry() throws Exception {
        FakeExchange http = new FakeExchange(); RecordingSink sink = new RecordingSink(); UUID player = UUID.randomUUID();
        QuestV2Loader loader = productionOfferSession(http, sink, player, temp.resolve("queue-full-retry"));
        UUID token = sink.offerTokens.getLast();
        for (int index = 0; index < QuestV2QueueStore.MAX_PENDING_PER_PLAYER; index++) {
            UUID identity = UUID.randomUUID();
            assertTrue(loader.queue().enqueue(new QuestV2QueueStore.Pending(UUID.randomUUID(), player,
                    QuestV2QueueStore.Kind.COMMAND, identity, new byte[]{(byte) index}, 0, 0L)));
        }

        assertFalse(loader.accept(null, player, token, 0));
        assertEquals(0, http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_ACCEPTANCES));
        assertTrue(sink.messages.stream().anyMatch(message -> message.contains("queue is full")));
        QuestV2QueueStore.Pending retained = retainedAcceptance(loader, player);

        assertTrue(loader.queue().retire(loader.queue().all().getFirst().localId()));
        CompletableFuture<QuestV2Client.Response> accepted = http.hold(RailsApiUrlResolver.Endpoint.QUEST_V2_ACCEPTANCES);
        assertTrue(loader.accept(null, player, token, 0), "the same offer token must survive queue refusal");
        assertEquals(1, http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_ACCEPTANCES));
        QuestV2QueueStore.Pending persisted = loader.queue().all().getLast();
        assertEquals(retained.localId(), persisted.localId());
        assertEquals(retained.replayIdentity(), persisted.replayIdentity());
        assertArrayEquals(retained.body(), http.bodies.getLast());
        accepted.complete(new QuestV2Client.Response(503, new byte[0], null));
    }

    @Test
    void persistenceFailureKeepsOfferTokenValidForASuccessfulRetry() throws Exception {
        FakeExchange http = new FakeExchange(); RecordingSink sink = new RecordingSink(); UUID player = UUID.randomUUID();
        Path durable = temp.resolve("persistence-retry");
        QuestV2Loader loader = productionOfferSession(http, sink, player, durable);
        UUID token = sink.offerTokens.getLast();
        Path blockingTemporary = durable.resolve("queue").resolve("pending.json.tmp");
        Files.createDirectory(blockingTemporary);

        assertThrows(IOException.class, () -> loader.accept(null, player, token, 0));
        assertEquals(0, http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_ACCEPTANCES));
        assertTrue(sink.messages.stream().anyMatch(message -> message.contains("could not be saved")));
        QuestV2QueueStore.Pending retained = retainedAcceptance(loader, player);

        Files.delete(blockingTemporary);
        CompletableFuture<QuestV2Client.Response> accepted = http.hold(RailsApiUrlResolver.Endpoint.QUEST_V2_ACCEPTANCES);
        assertTrue(loader.accept(null, player, token, 0), "the same offer token must survive persistence failure");
        assertEquals(1, http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_ACCEPTANCES));
        assertEquals(retained.localId(), loader.queue().all().getFirst().localId());
        assertEquals(retained.replayIdentity(), loader.queue().all().getFirst().replayIdentity());
        assertArrayEquals(retained.body(), http.bodies.getLast());
        accepted.complete(new QuestV2Client.Response(503, new byte[0], null));
    }

    @Test
    void round16DifferentOfferNeverReusesTheFailedSelectionsIdentity() throws Exception {
        FakeExchange http = new FakeExchange(); RecordingSink sink = new RecordingSink();
        UUID player = UUID.randomUUID(); Path durable = temp.resolve("different-selection");
        List<UUID> dropped = new ArrayList<>();
        initial(http);
        QuestV2Loader loader = new QuestV2Loader(durable, new QuestV2Client(http), sink, new MutableClock(1_000L),
                (p, s, r) -> {}, Set.of(player), QuestV2Feature.ServerState.ENABLED,
                (ignored, pending, cause) -> dropped.add(pending.replayIdentity()));
        loader.login(null, player, true);
        loader.confirmHello(null, player,
                com.seggellion.britannia_mod.network.payload.QuestV2HelloPayload.PROTOCOL);
        JsonObject envelope = JsonParser.parseString(QuestV2TestJson.offers()).getAsJsonObject();
        JsonObject second = envelope.getAsJsonArray("offers").get(0).getAsJsonObject().deepCopy();
        second.addProperty("quest_definition_public_id", "20000000-0000-4000-8000-000000000002");
        second.addProperty("quest_version_public_id", "30000000-0000-4000-8000-000000000002");
        second.addProperty("quest_publication_public_id", "50000000-0000-4000-8000-000000000002");
        envelope.getAsJsonArray("offers").add(second);
        http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_OFFERS, 200, envelope.toString());
        assertTrue(loader.interact(null, player, UUID.randomUUID(), () -> true));
        UUID token = sink.offerTokens.getLast();
        for (int index = 0; index < QuestV2QueueStore.MAX_PENDING_PER_PLAYER; index++) {
            UUID identity = UUID.randomUUID();
            assertTrue(loader.queue().enqueue(new QuestV2QueueStore.Pending(UUID.randomUUID(), player,
                    QuestV2QueueStore.Kind.COMMAND, identity, new byte[]{(byte) index}, 0, 0L)));
        }

        assertFalse(loader.accept(null, player, token, 0));
        QuestV2QueueStore.Pending first = retainedAcceptance(loader, player, 0);
        assertFalse(loader.accept(null, player, token, 1));
        QuestV2QueueStore.Pending replacement = retainedAcceptance(loader, player, 1);

        assertNotEquals(first.localId(), replacement.localId());
        assertNotEquals(first.replayIdentity(), replacement.replayIdentity());
        assertFalse(java.util.Arrays.equals(first.body(), replacement.body()));
        assertEquals(0, http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_ACCEPTANCES));
        assertEquals(List.of(first.replayIdentity()), dropped, "the unsent first identity must be logged as dropped");
    }

    @Test
    void round16InvalidOfferIndexKeepsTheValidSessionAndRetainedIdentity() throws Exception {
        FakeExchange http = new FakeExchange(); RecordingSink sink = new RecordingSink(); UUID player = UUID.randomUUID();
        QuestV2Loader loader = productionOfferSession(http, sink, player, temp.resolve("invalid-index"));
        UUID token = sink.offerTokens.getLast();
        for (int index = 0; index < QuestV2QueueStore.MAX_PENDING_PER_PLAYER; index++) {
            UUID identity = UUID.randomUUID();
            assertTrue(loader.queue().enqueue(new QuestV2QueueStore.Pending(UUID.randomUUID(), player,
                    QuestV2QueueStore.Kind.COMMAND, identity, new byte[]{(byte) index}, 0, 0L)));
        }
        assertFalse(loader.accept(null, player, token, 0));
        QuestV2QueueStore.Pending retained = retainedAcceptance(loader, player);

        assertFalse(loader.accept(null, player, token, 99));
        assertEquals(retained.replayIdentity(), retainedAcceptance(loader, player).replayIdentity());

        assertTrue(loader.queue().retire(loader.queue().all().getFirst().localId()));
        CompletableFuture<QuestV2Client.Response> accepted = http.hold(RailsApiUrlResolver.Endpoint.QUEST_V2_ACCEPTANCES);
        assertTrue(loader.accept(null, player, token, 0));
        assertEquals(retained.replayIdentity(), loader.queue().all().getLast().replayIdentity());
        accepted.complete(new QuestV2Client.Response(503, new byte[0], null));
    }

    @Test
    void round16EmptyReplacementInteractionCannotLeaveAnOlderSessionUsable() throws Exception {
        FakeExchange http = new FakeExchange(); RecordingSink sink = new RecordingSink(); UUID player = UUID.randomUUID();
        QuestV2Loader loader = productionOfferSession(http, sink, player, temp.resolve("empty-replacement"));
        UUID oldToken = sink.offerTokens.getLast();
        http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_OFFERS, 200,
                "{\"contract_version\":2,\"offers\":[]}");
        assertTrue(loader.interact(null, player, UUID.randomUUID(), () -> true));

        assertEquals(0, sink.offerCounts.getLast());
        assertNotEquals(oldToken, sink.offerTokens.getLast());
        assertFalse(loader.accept(null, player, oldToken, 0));
        assertEquals(0, http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_ACCEPTANCES));
    }

    @Test
    void round16OlderAcceptanceCannotCloseAReplacementClientSession() throws Exception {
        FakeExchange http = new FakeExchange(); RecordingSink sink = new RecordingSink(); UUID player = UUID.randomUUID();
        QuestV2Loader loader = productionOfferSession(http, sink, player, temp.resolve("stale-close"));
        Object oldSession = offerSession(loader, player);
        http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_OFFERS, 200, QuestV2TestJson.offers());
        assertTrue(loader.interact(null, player, UUID.randomUUID(), () -> true));
        UUID replacement = sink.offerTokens.getLast();
        int frames = sink.offerCounts.size();

        assertFalse(consumeOfferSession(loader, player, oldSession));
        assertEquals(frames, sink.offerCounts.size(), "a stale acceptance must emit no close frame");
        assertEquals(replacement, sink.offerTokens.getLast());
        assertTrue(offerSessionExists(loader, player));
    }

    @Test
    void round16FailedSessionsAreDroppedWhenExpiredGiverInvalidOrLoggedOut() throws Exception {
        for (String invalidation : List.of("expired", "giver", "logout")) {
            FakeExchange http = new FakeExchange(); RecordingSink sink = new RecordingSink(); UUID player = UUID.randomUUID();
            MutableClock clock = new MutableClock(1_000L);
            java.util.concurrent.atomic.AtomicBoolean giverValid = new java.util.concurrent.atomic.AtomicBoolean(true);
            Path durable = temp.resolve("failed-session-" + invalidation);
            List<UUID> dropped = new ArrayList<>();
            initial(http);
            QuestV2Loader loader = new QuestV2Loader(durable, new QuestV2Client(http), sink, clock,
                    (p, s, r) -> {}, Set.of(player), QuestV2Feature.ServerState.ENABLED,
                    (ignored, pending, cause) -> dropped.add(pending.replayIdentity()));
            loader.login(null, player, true);
            loader.confirmHello(null, player,
                    com.seggellion.britannia_mod.network.payload.QuestV2HelloPayload.PROTOCOL);
            http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_OFFERS, 200, QuestV2TestJson.offers());
            assertTrue(loader.interact(null, player, UUID.randomUUID(), giverValid::get));
            UUID token = sink.offerTokens.getLast();
            Path blocker = durable.resolve("queue/pending.json.tmp"); Files.createDirectory(blocker);
            assertThrows(IOException.class, () -> loader.accept(null, player, token, 0));
            QuestV2QueueStore.Pending retained = retainedAcceptance(loader, player);
            Files.delete(blocker);
            int offerFrames = sink.offerCounts.size();

            if (invalidation.equals("expired")) clock.millis += 300_001L;
            else if (invalidation.equals("giver")) giverValid.set(false);
            else loader.logout(player);

            assertFalse(loader.accept(null, player, token, 0), invalidation);
            assertEquals(0, http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_ACCEPTANCES), invalidation);
            assertFalse(offerSessionExists(loader, player), invalidation);
            assertEquals(offerFrames, sink.offerCounts.size(), invalidation + " must never be offered again");
            assertTrue(loader.queue().all().stream().noneMatch(p -> p.replayIdentity().equals(retained.replayIdentity())));
            assertEquals(List.of(retained.replayIdentity()), dropped, invalidation + " drop log");
        }
    }

    @Test
    void round16RefreshStartedBeforeAnUncommittedAnswerInstallsNothing() throws Exception {
        FakeExchange http = new FakeExchange(); RecordingSink sink = new RecordingSink(); UUID player = UUID.randomUUID();
        MutableClock clock = new MutableClock(1_000L); Path durable = temp.resolve("refresh-race");
        initial(http);
        QuestV2Loader loader = productionLoader(http, sink, clock, durable, player, (p, s, r) -> {});
        CompletableFuture<QuestV2Client.Response> journal = http.hold(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL);
        CompletableFuture<Boolean> refresh = loader.refresh(null, player);
        CompletableFuture<QuestV2Client.Response> answer = http.hold(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS);
        assertTrue(loader.choose(null, player, QuestV2TestJson.RUN, QuestV2TestJson.CHOICE));
        QuestV2QueueStore.Pending pending = loader.queue().all().getFirst();
        Path blocker = durable.resolve("queue/pending.json.tmp"); Files.createDirectory(blocker);
        answer.complete(new QuestV2Client.Response(200,
                QuestV2TestJson.applied(pending.body()).getBytes(StandardCharsets.UTF_8), null));
        int installs = sink.journals.size();

        journal.complete(new QuestV2Client.Response(200,
                QuestV2TestJson.journal(null, false).getBytes(StandardCharsets.UTF_8), null));

        assertFalse(refresh.join());
        assertEquals(installs, sink.journals.size());
        assertEquals(1, http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS),
                "only the initial login requirement read is allowed");
    }

    @Test
    void round16SecondCommittedRecoveryCannotRefreshPastTheFirstUncommittedRun() throws Exception {
        FakeExchange http = new FakeExchange(); RecordingSink sink = new RecordingSink(); UUID player = UUID.randomUUID();
        MutableClock clock = new MutableClock(1_000L); Path durable = temp.resolve("two-recoveries");
        initial(http);
        QuestV2Loader loader = productionLoader(http, sink, clock, durable, player, (p, s, r) -> {});
        CompletableFuture<QuestV2Client.Response> commandAnswer = http.hold(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS);
        assertTrue(loader.choose(null, player, QuestV2TestJson.RUN, QuestV2TestJson.CHOICE));
        QuestV2QueueStore.Pending command = loader.queue().all().getFirst();
        http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_OFFERS, 200, QuestV2TestJson.offers());
        assertTrue(loader.interact(null, player, UUID.randomUUID(), () -> true));
        CompletableFuture<QuestV2Client.Response> acceptanceAnswer = http.hold(RailsApiUrlResolver.Endpoint.QUEST_V2_ACCEPTANCES);
        assertTrue(loader.accept(null, player, sink.offerTokens.getLast(), 0));
        QuestV2QueueStore.Pending acceptance = loader.queue().all().stream()
                .filter(p -> p.kind() == QuestV2QueueStore.Kind.ACCEPTANCE).findFirst().orElseThrow();
        Path blocker = durable.resolve("queue/pending.json.tmp"); Files.createDirectory(blocker);
        commandAnswer.complete(new QuestV2Client.Response(200,
                QuestV2TestJson.applied(command.body()).getBytes(StandardCharsets.UTF_8), null));
        UUID secondRun = UUID.fromString("40000000-0000-4000-8000-000000000099");
        JsonObject accepted = JsonParser.parseString(QuestV2TestJson.accepted(acceptance.body())).getAsJsonObject();
        accepted.addProperty("run_public_id", secondRun.toString());
        acceptanceAnswer.complete(new QuestV2Client.Response(200,
                accepted.toString().getBytes(StandardCharsets.UTF_8), null));
        int journalCalls = http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL);
        int journalInstalls = sink.journals.size();
        Files.delete(blocker);
        http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS, 200,
                QuestV2TestJson.requirements(false).replace(QuestV2TestJson.RUN.toString(), secondRun.toString()));

        retryLocalRecovery(loader, QuestV2QueueStore.Kind.ACCEPTANCE);

        assertEquals(journalCalls, http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL));
        assertEquals(journalInstalls, sink.journals.size());
        assertEquals(List.of(command.localId()), loader.queue().all().stream().map(QuestV2QueueStore.Pending::localId).toList());
    }

    @Test
    void round16AcknowledgementAndCoalescedReadStayBlockedByUncommittedRecovery() throws Exception {
        FakeExchange http = new FakeExchange(); RecordingSink sink = new RecordingSink(); UUID player = UUID.randomUUID();
        MutableClock clock = new MutableClock(1_000L); Path durable = temp.resolve("ack-coalesced");
        initial(http);
        QuestV2Loader loader = productionLoader(http, sink, clock, durable, player, (p, s, r) -> {});
        int requirementsBefore = http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS);
        CompletableFuture<QuestV2Client.Response> heldRead = http.hold(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS);
        CompletableFuture<Boolean> firstRead = invokeRequirementsRead(loader, player, QuestV2TestJson.RUN);
        assertFalse(invokeRequirementsRead(loader, player, QuestV2TestJson.RUN).join(), "second read must coalesce");
        CompletableFuture<QuestV2Client.Response> answer = http.hold(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS);
        assertTrue(loader.choose(null, player, QuestV2TestJson.RUN, QuestV2TestJson.CHOICE));
        QuestV2QueueStore.Pending pending = loader.queue().all().getFirst();
        Path blocker = durable.resolve("queue/pending.json.tmp"); Files.createDirectory(blocker);
        answer.complete(new QuestV2Client.Response(200,
                QuestV2TestJson.applied(pending.body()).getBytes(StandardCharsets.UTF_8), null));
        heldRead.complete(new QuestV2Client.Response(200,
                QuestV2TestJson.requirements(false).getBytes(StandardCharsets.UTF_8), null));
        assertFalse(firstRead.join());
        assertEquals(requirementsBefore + 1, http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS),
                "the coalesced re-read must not reach Rails");

        QuestV2Models.Requirements terminal = QuestV2Protocol.parseRequirements(
                QuestV2TestJson.requirements(true).getBytes(StandardCharsets.UTF_8));
        installRequirements(loader, player, terminal);
        loader.acknowledgeTerminalNotice(null, player, terminal.runPublicId(), terminal.revision(), terminal.outcome());
        assertFalse(Files.exists(durable.resolve("notices/delivered.log")));
        assertTrue(followupRuns(loader, player).contains(QuestV2TestJson.RUN));
    }

    @Test
    void round16ModePartialWriteAndForceFailuresRecoverLocallyAndReloadValidState() throws Exception {
        for (String failure : List.of("partial", "force")) {
            FakeExchange http = new FakeExchange(); RecordingSink sink = new RecordingSink(); UUID player = UUID.randomUUID();
            MutableClock clock = new MutableClock(1_000L); Path durable = temp.resolve("mode-" + failure);
            http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL, 200, QuestV2TestJson.emptyJournal());
            QuestV2Loader loader = new QuestV2Loader(durable, new QuestV2Client(http), sink, clock,
                    (p, s, r) -> {}, Set.of(player), QuestV2Feature.ServerState.ENABLED,
                    failOnceOperations(failure), null);
            loader.login(null, player, true);
            loader.confirmHello(null, player,
                    com.seggellion.britannia_mod.network.payload.QuestV2HelloPayload.PROTOCOL);
            http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_OFFERS, 200, QuestV2TestJson.offers());
            assertTrue(loader.interact(null, player, UUID.randomUUID(), () -> true));
            CompletableFuture<QuestV2Client.Response> answer = http.hold(RailsApiUrlResolver.Endpoint.QUEST_V2_ACCEPTANCES);
            assertTrue(loader.accept(null, player, sink.offerTokens.getLast(), 0));
            QuestV2QueueStore.Pending pending = loader.queue().all().getFirst();
            answer.complete(new QuestV2Client.Response(200,
                    QuestV2TestJson.accepted(pending.body()).getBytes(StandardCharsets.UTF_8), null));
            assertFalse(loader.isV2Player(player), failure);
            assertEquals(1, loader.queue().all().size(), failure);

            http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS, 200, QuestV2TestJson.requirements(false));
            initial(http);
            loader.maintain(null, player);
            assertTrue(loader.isV2Player(player), failure);
            assertTrue(loader.queue().all().isEmpty(), failure);
            assertTrue(new QuestV2Loader(durable, new QuestV2Client(new FakeExchange()), new RecordingSink())
                    .isV2Player(player), failure + " restart");
        }
    }

    @Test
    void round16SuccessfulCommandRecoveryBlocksReconnectRefreshUntilRetirementCommits() throws Exception {
        FakeExchange http = new FakeExchange(); RecordingSink sink = new RecordingSink();
        UUID player = UUID.randomUUID(); MutableClock clock = new MutableClock(1_000L);
        Path durable = temp.resolve("round16-command-reconnect");
        initial(http);
        QuestV2Loader loader = productionLoader(http, sink, clock, durable, player, (p, s, r) -> {});
        CompletableFuture<QuestV2Client.Response> answer = http.hold(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS);
        assertTrue(loader.choose(null, player, QuestV2TestJson.RUN, QuestV2TestJson.CHOICE));
        QuestV2QueueStore.Pending original = loader.queue().all().getFirst();
        Path blocker = durable.resolve("queue/pending.json.tmp"); Files.createDirectory(blocker);
        answer.complete(new QuestV2Client.Response(200,
                QuestV2TestJson.applied(original.body()).getBytes(StandardCharsets.UTF_8), null));
        int requirementsBefore = http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS);
        int journalsBefore = http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL);
        sink.journals.clear(); sink.notices.clear();

        loader.logout(player);
        loader.login(null, player, true);
        loader.confirmHello(null, player,
                com.seggellion.britannia_mod.network.payload.QuestV2HelloPayload.PROTOCOL);
        for (int tick = 0; tick < 10; tick++) loader.maintain(null, player);

        assertEquals(requirementsBefore, http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS));
        assertEquals(journalsBefore, http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL));
        assertTrue(sink.journals.isEmpty());
        assertTrue(sink.notices.isEmpty());
        assertTrue(loader.hasPendingRequests(player));

        Files.delete(blocker);
        http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS, 200, QuestV2TestJson.requirements(false));
        initial(http);
        loader.maintain(null, player);
        assertFalse(loader.hasPendingRequests(player));
        assertFalse(sink.journals.isEmpty());
    }

    @Test
    void round16SuccessfulAcceptanceRecoveryBlocksReconnectRefreshUntilRetirementCommits() throws Exception {
        FakeExchange http = new FakeExchange(); RecordingSink sink = new RecordingSink();
        UUID player = UUID.randomUUID(); MutableClock clock = new MutableClock(1_000L);
        Path durable = temp.resolve("round16-acceptance-reconnect");
        initial(http);
        QuestV2Loader loader = productionLoader(http, sink, clock, durable, player, (p, s, r) -> {});
        http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_OFFERS, 200, QuestV2TestJson.offers());
        assertTrue(loader.interact(null, player, UUID.randomUUID(), () -> true));
        CompletableFuture<QuestV2Client.Response> answer = http.hold(RailsApiUrlResolver.Endpoint.QUEST_V2_ACCEPTANCES);
        assertTrue(loader.accept(null, player, sink.offerTokens.getLast(), 0));
        QuestV2QueueStore.Pending original = loader.queue().all().getFirst();
        Path blocker = durable.resolve("queue/pending.json.tmp"); Files.createDirectory(blocker);
        answer.complete(new QuestV2Client.Response(200,
                QuestV2TestJson.accepted(original.body()).getBytes(StandardCharsets.UTF_8), null));
        assertTrue(loader.isV2Player(player), "mode activation is an earlier committed local save");
        int requirementsBefore = http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS);
        int journalsBefore = http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL);
        sink.journals.clear(); sink.notices.clear();

        loader.logout(player);
        loader.login(null, player, true);
        loader.confirmHello(null, player,
                com.seggellion.britannia_mod.network.payload.QuestV2HelloPayload.PROTOCOL);
        for (int tick = 0; tick < 10; tick++) loader.maintain(null, player);

        assertEquals(requirementsBefore, http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS));
        assertEquals(journalsBefore, http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL));
        assertTrue(sink.journals.isEmpty());
        assertTrue(sink.notices.isEmpty());
        assertTrue(loader.hasPendingRequests(player));

        Files.delete(blocker);
        http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS, 200, QuestV2TestJson.requirements(false));
        initial(http);
        loader.maintain(null, player);
        assertFalse(loader.hasPendingRequests(player));
        assertFalse(sink.journals.isEmpty());
    }

    @Test
    void correlatedAcceptanceActivatesOnlyThatPlayerAndReadsRequirementsThenJournal() throws Exception {
        FakeExchange http = new FakeExchange(); RecordingSink sink = new RecordingSink(); UUID player = UUID.randomUUID();
        UUID definition = UUID.fromString("20000000-0000-4000-8000-000000000001");
        http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_OFFERS, 200, QuestV2TestJson.offers());
        http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_ACCEPTANCES, 200, QuestV2TestJson::accepted);
        http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS, 200, QuestV2TestJson.requirements(false));
        initial(http);
        QuestV2Loader loader = loader(http, sink);
        assertEquals(1, loader.offers(null, player, UUID.randomUUID()).join().size());
        assertTrue(loader.accept(null, player, definition));
        assertTrue(loader.isV2Player(player));
        assertTrue(loader.queue().all().isEmpty());
        assertEquals(2, http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS));
        assertEquals(1, http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL));
    }

    @Test
    void completePagesReplaceJournalButPartialFailureLeavesPreviousSnapshot() throws Exception {
        FakeExchange http = new FakeExchange(); RecordingSink sink = new RecordingSink();
        UUID player = UUID.randomUUID();
        http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL, 200, QuestV2TestJson.journal(null, false));
        http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS, 200, QuestV2TestJson.requirements(false));
        QuestV2Loader loader = loader(http, sink);
        assertTrue(loader.refresh(null, player).join());
        List<QuestV2Models.Projection> installed = loader.journal(player);

        http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL, 200, QuestV2TestJson.journal("page-2", false));
        http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL, 503, "{}");
        assertFalse(loader.refresh(null, player).join());
        assertEquals(installed, loader.journal(player));
        assertEquals(1, sink.journals.size(), "a partial page set must never be sent to the client");
    }

    @Test
    void oversizedJournalPageLeavesThePreviousSnapshotInstalled() throws Exception {
        FakeExchange http = new FakeExchange(); RecordingSink sink = new RecordingSink(); UUID player = UUID.randomUUID();
        initial(http);
        QuestV2Loader loader = loader(http, sink);
        assertTrue(loader.refresh(null, player).join());
        List<QuestV2Models.Projection> installed = loader.journal(player);

        JsonObject oversized = JsonParser.parseString(QuestV2TestJson.journal(null, false)).getAsJsonObject();
        JsonArray runs = oversized.getAsJsonArray("runs");
        JsonObject prototype = runs.get(0).getAsJsonObject().deepCopy();
        while (runs.size() <= QuestV2Models.MAX_RUNS_PER_PAGE) runs.add(prototype.deepCopy());
        http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL, 200, oversized.toString());

        assertFalse(loader.refresh(null, player).join());
        assertEquals(installed, loader.journal(player));
        assertEquals(1, sink.journals.size(), "a rejected page must not partially replace the client journal");
    }

    @Test
    void repeatedAndCyclicJournalCursorsAreRejectedWithoutReplacingTheSnapshot() throws Exception {
        for (List<String> cursors : List.of(
                List.of("cursor-a", "cursor-a"),
                List.of("cursor-a", "cursor-b", "cursor-c", "cursor-a"))) {
            Path durable = temp.resolve("cursor-" + cursors.size());
            FakeExchange http = new FakeExchange(); RecordingSink sink = new RecordingSink();
            UUID player = UUID.randomUUID(); initial(http);
            QuestV2Loader loader = new QuestV2Loader(durable, new QuestV2Client(http), sink);
            assertTrue(loader.refresh(null, player).join());
            List<QuestV2Models.Projection> previous = loader.journal(player);
            int previousFrames = sink.journals.size();

            for (String cursor : cursors) {
                http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL, 200, journalPage(cursor, 1));
            }
            http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL, 200, journalPage(null, 1));
            for (int index = 0; index <= cursors.size(); index++) {
                http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS, 200,
                        QuestV2TestJson.requirements(false));
            }

            assertFalse(loader.refresh(null, player).join());
            assertEquals(cursors.size(), http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL) - 1,
                    "the repeated cursor must be rejected before another request");
            assertEquals(previous, loader.journal(player));
            assertEquals(previousFrames, sink.journals.size());
        }
    }

    @Test
    void journalReadStopsAtSixtyFourNonFinalPagesAndRefetchesLater() throws Exception {
        FakeExchange http = new FakeExchange(); RecordingSink sink = new RecordingSink();
        UUID player = UUID.randomUUID(); MutableClock clock = new MutableClock(1_000);
        for (int page = 0; page < 64; page++) {
            http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL, 200,
                    journalPage("cursor-" + page, 1));
        }
        http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL, 200, journalPage(null, 1));
        for (int page = 0; page < 65; page++) {
            http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS, 200,
                    QuestV2TestJson.requirements(false));
        }
        QuestV2Loader loader = new QuestV2Loader(temp.resolve("page-limit"), new QuestV2Client(http), sink, clock);
        assertFalse(loader.refresh(null, player).join());
        assertEquals(64, http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL));
        assertNull(loader.journal(player));
        assertTrue(sink.journals.isEmpty());

        http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL, 200, journalPage(null, 1));
        http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS, 200,
                QuestV2TestJson.requirements(false));
        clock.millis += 10_001;
        loader.maintain(null, player);
        assertNotNull(loader.journal(player));
        assertEquals(65, http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL));
    }

    @Test
    void emptyNonFinalJournalPageIsRejectedButThreeFullPagesInstall() throws Exception {
        FakeExchange emptyHttp = new FakeExchange(); RecordingSink emptySink = new RecordingSink();
        UUID player = UUID.randomUUID();
        emptyHttp.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL, 200, journalPage("more", 0));
        emptyHttp.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL, 200, journalPage(null, 1));
        QuestV2Loader empty = new QuestV2Loader(temp.resolve("empty-non-final"),
                new QuestV2Client(emptyHttp), emptySink);
        assertFalse(empty.refresh(null, player).join());
        assertEquals(1, emptyHttp.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL));
        assertNull(empty.journal(player));

        FakeExchange validHttp = new FakeExchange(); RecordingSink validSink = new RecordingSink();
        validHttp.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL, 200, journalPage("second", 50));
        validHttp.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL, 200, journalPage("third", 50));
        validHttp.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL, 200, journalPage(null, 20));
        for (int run = 0; run < 120; run++) {
            validHttp.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS, 200,
                    QuestV2TestJson.requirements(false));
        }
        QuestV2Loader valid = new QuestV2Loader(temp.resolve("three-pages"),
                new QuestV2Client(validHttp), validSink);
        assertTrue(valid.refresh(null, player).join());
        assertEquals(120, valid.journal(player).size());
        assertEquals(3, validHttp.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL));
        assertEquals(1, validSink.journals.size());
    }

    @Test
    void journalExceedingClientFramingIsRejectedBeforeEitherInstall() throws Exception {
        FakeExchange http = new FakeExchange(); RecordingSink sink = new RecordingSink(); UUID player = UUID.randomUUID();
        int pages = 50, runsPerPage = QuestV2Models.MAX_RUNS_PER_PAGE;
        for (int page = 0; page < pages; page++) {
            http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL, 200,
                    journalPage(page + 1 == pages ? null : "oversized-" + page, runsPerPage));
        }
        for (int run = 0; run < pages * runsPerPage; run++) {
            http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS, 200,
                    QuestV2TestJson.requirements(false));
        }
        QuestV2Loader loader = new QuestV2Loader(temp.resolve("framing-limit"), new QuestV2Client(http), sink);
        assertFalse(loader.refresh(null, player).join());
        assertNull(loader.journal(player));
        assertTrue(sink.journals.isEmpty());
    }

    @Test
    void unknownJournalIdlesThenRefetchesAfterFailure() throws Exception {
        FakeExchange http = new FakeExchange(); RecordingSink sink = new RecordingSink(); UUID player = UUID.randomUUID();
        MutableClock clock = new MutableClock(1_000);
        http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL, 503, "{}");
        initial(http);
        QuestV2Loader loader = new QuestV2Loader(temp, new QuestV2Client(http), sink, clock);
        assertFalse(loader.refresh(null, player).join());
        assertNull(loader.journal(player));
        loader.maintain(null, player);
        assertEquals(1, http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL));
        clock.millis = 11_001;
        loader.maintain(null, player);
        assertNotNull(loader.journal(player));
        assertEquals(2, http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL));
    }

    @Test
    void unlockedChoiceIsDurablyQueuedAndLockedChoiceIsNeverSent() throws Exception {
        FakeExchange http = new FakeExchange(); RecordingSink sink = new RecordingSink(); UUID player = UUID.randomUUID();
        http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL, 200, QuestV2TestJson.journal(null, false));
        http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS, 200, QuestV2TestJson.requirements(false));
        CompletableFuture<QuestV2Client.Response> held = http.hold(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS);
        QuestV2Loader loader = loader(http, sink); loader.refresh(null, player).join();
        assertTrue(loader.choose(null, player, QuestV2TestJson.RUN, QuestV2TestJson.CHOICE));
        assertEquals(1, loader.queue().all().size(), "enqueue must complete before the HTTP answer exists");
        JsonObject sent = JsonParser.parseString(new String(http.bodies.getLast(), StandardCharsets.UTF_8)).getAsJsonObject();
        assertEquals(4, sent.get("expected_revision").getAsInt());
        assertEquals("choose", sent.getAsJsonObject("command").get("kind").getAsString());
        assertEquals(QuestV2TestJson.CHOICE, sent.getAsJsonObject("command").get("choice_key").getAsString());
        held.complete(new QuestV2Client.Response(503, new byte[0], null));

        FakeExchange lockedHttp = new FakeExchange(); RecordingSink lockedSink = new RecordingSink();
        lockedHttp.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL, 200, QuestV2TestJson.journal(null, true));
        lockedHttp.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS, 200, QuestV2TestJson.requirements(false));
        QuestV2Loader locked = new QuestV2Loader(temp.resolve("locked"), new QuestV2Client(lockedHttp), lockedSink);
        locked.refresh(null, player).join();
        assertFalse(locked.choose(null, player, QuestV2TestJson.RUN, QuestV2TestJson.CHOICE));
        assertEquals(0, lockedHttp.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS));
        assertTrue(locked.queue().all().isEmpty());
    }

    @Test
    void restartResendsTheExactQueuedCommandAndReplayIdentity() throws Exception {
        FakeExchange firstHttp = new FakeExchange(); RecordingSink sink = new RecordingSink(); UUID player = UUID.randomUUID();
        initial(firstHttp);
        firstHttp.hold(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS);
        QuestV2Loader first = loader(firstHttp, sink); first.refresh(null, player).join();
        assertTrue(first.choose(null, player, QuestV2TestJson.RUN, QuestV2TestJson.CHOICE));
        QuestV2QueueStore.Pending durable = first.queue().all().getFirst();

        FakeExchange restartedHttp = new FakeExchange();
        restartedHttp.hold(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS);
        QuestV2Loader restarted = loader(restartedHttp, new RecordingSink());
        restarted.retryDue(null, player);
        assertEquals(1, restartedHttp.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS));
        assertArrayEquals(durable.body(), restartedHttp.bodies.getFirst());
        JsonObject sent = JsonParser.parseString(new String(restartedHttp.bodies.getFirst(), StandardCharsets.UTF_8)).getAsJsonObject();
        assertEquals(durable.replayIdentity().toString(), sent.get("command_replay_identity").getAsString());
    }

    @Test
    void restartKeepsQueuedAcceptanceEligibleForLoginAndTickMaintenance() throws Exception {
        FakeExchange firstHttp = new FakeExchange(); UUID player = UUID.randomUUID();
        UUID definition = UUID.fromString("20000000-0000-4000-8000-000000000001");
        firstHttp.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_OFFERS, 200, QuestV2TestJson.offers());
        firstHttp.hold(RailsApiUrlResolver.Endpoint.QUEST_V2_ACCEPTANCES);
        QuestV2Loader first = loader(firstHttp, new RecordingSink());
        first.offers(null, player, UUID.randomUUID()).join();
        assertTrue(first.accept(null, player, definition));
        QuestV2QueueStore.Pending durable = first.queue().all().getFirst();

        FakeExchange restartedHttp = new FakeExchange();
        restartedHttp.hold(RailsApiUrlResolver.Endpoint.QUEST_V2_ACCEPTANCES);
        QuestV2Loader restarted = loader(restartedHttp, new RecordingSink());
        assertFalse(restarted.isV2Player(player), "an unanswered acceptance must not negotiate v2 mode");
        assertTrue(restarted.hasPendingRequests(player), "event maintenance must include the durable acceptance");
        restarted.retryDue(null, player);
        assertArrayEquals(durable.body(), restartedHttp.bodies.getFirst());
        assertEquals(durable.replayIdentity(), restarted.queue().all().getFirst().replayIdentity());
    }

    @Test
    void sixtyFifthIntentIsRefusedVisiblyBeforeAcceptance() throws Exception {
        FakeExchange http = new FakeExchange(); RecordingSink sink = new RecordingSink(); UUID player = UUID.randomUUID();
        initial(http);
        QuestV2Loader loader = loader(http, sink); loader.refresh(null, player).join();
        for (int index = 0; index < QuestV2QueueStore.MAX_PENDING_PER_PLAYER; index++) {
            UUID identity = UUID.randomUUID();
            assertTrue(loader.queue().enqueue(new QuestV2QueueStore.Pending(UUID.randomUUID(), player,
                    QuestV2QueueStore.Kind.COMMAND, identity, new byte[]{(byte) index}, 0, Long.MAX_VALUE)));
        }
        assertFalse(loader.choose(null, player, QuestV2TestJson.RUN, QuestV2TestJson.CHOICE));
        assertEquals(0, http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS));
        assertTrue(sink.messages.stream().anyMatch(value -> value.contains("queue is full")));
    }

    @Test
    void choiceUnavailableIsTerminalRetiredTellsPlayerAndRefreshesWithoutChangingStateItself() throws Exception {
        FakeExchange http = new FakeExchange(); RecordingSink sink = new RecordingSink(); UUID player = UUID.randomUUID();
        initial(http);
        JsonObject fixture = fixture("command_refusals.json").getAsJsonArray("cases").get(0)
                .getAsJsonObject().getAsJsonObject("response");
        http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS, 422, body -> {
            JsonObject request = JsonParser.parseString(new String(body, StandardCharsets.UTF_8)).getAsJsonObject();
            JsonObject response = fixture.deepCopy();
            response.addProperty("request_uuid", request.get("request_uuid").getAsString());
            return response.toString();
        });
        http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL, 503, "{}");
        List<String> removals = new ArrayList<>();
        QuestV2Loader loader = new QuestV2Loader(temp, new QuestV2Client(http), sink,
                (pending, status, reason) -> removals.add(status + ":" + reason));
        loader.refresh(null, player).join();
        List<QuestV2Models.Projection> before = loader.journal(player);
        assertTrue(loader.choose(null, player, QuestV2TestJson.RUN, QuestV2TestJson.CHOICE));
        assertTrue(loader.queue().all().isEmpty(), "semantic refusal retires the queued command");
        assertEquals(1, http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS), "no automatic resend under any identity");
        assertEquals(2, http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL), "the refusal starts a journal refresh");
        assertTrue(sink.messages.stream().anyMatch(value -> value.contains("no longer available")));
        assertEquals(before, loader.journal(player), "the refusal itself must not mutate the local journal");
        assertEquals(List.of("422:choice_unavailable"), removals, "the queue removal log hook must observe retirement");
    }

    @Test
    void malformedUncorrelatedAndUnexpectedWriteAnswersAreHeldAcrossTicksAndRestart() throws Exception {
        record Uncertain(int status, Function<byte[], String> body) {}
        List<Uncertain> cases = List.of(
                new Uncertain(200, ignored -> ""),
                new Uncertain(200, body -> {
                    JsonObject response = JsonParser.parseString(QuestV2TestJson.applied(body)).getAsJsonObject();
                    response.addProperty("request_uuid", UUID.randomUUID().toString());
                    return response.toString();
                }),
                new Uncertain(400, ignored -> "{}"), new Uncertain(401, ignored -> "{}"),
                new Uncertain(403, ignored -> "{}"), new Uncertain(422, ignored -> "{}"),
                new Uncertain(302, ignored -> "{}"), new Uncertain(418, ignored -> "{}"));

        for (int index = 0; index < cases.size(); index++) {
            Uncertain uncertain = cases.get(index);
            Path durable = temp.resolve("held-" + index);
            FakeExchange http = new FakeExchange(); RecordingSink sink = new RecordingSink();
            UUID player = UUID.randomUUID(); MutableClock clock = new MutableClock(1_000);
            initial(http);
            http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS, uncertain.status(), uncertain.body());
            QuestV2Loader loader = new QuestV2Loader(durable, new QuestV2Client(http), sink, clock);
            assertTrue(loader.refresh(null, player).join());
            assertTrue(loader.choose(null, player, QuestV2TestJson.RUN, QuestV2TestJson.CHOICE));
            QuestV2QueueStore.Pending held = loader.queue().all().getFirst();
            byte[] exactBody = held.body(); UUID exactIdentity = held.replayIdentity();
            JsonObject stored = JsonParser.parseString(Files.readString(
                    durable.resolve("queue/pending.json"), StandardCharsets.UTF_8))
                    .getAsJsonArray().get(0).getAsJsonObject();
            assertTrue(stored.get("held").getAsBoolean(), "uncertain status must be durably held: " + uncertain.status());
            assertEquals(0, held.attempts(), "holding is not a retry attempt");
            assertArrayEquals(exactBody, held.body()); assertEquals(exactIdentity, held.replayIdentity());
            assertTrue(sink.messages.contains("A quest request could not be confirmed and is waiting for review."));

            for (int tick = 0; tick < 10; tick++) {
                clock.millis += 300_001;
                loader.maintain(null, player);
            }
            assertEquals(1, http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS));

            FakeExchange restartedHttp = new FakeExchange();
            QuestV2Loader restarted = new QuestV2Loader(durable, new QuestV2Client(restartedHttp),
                    new RecordingSink(), clock);
            restarted.retryDue(null, player);
            assertEquals(0, restartedHttp.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS));
            assertArrayEquals(exactBody, restarted.queue().all().getFirst().body());
            assertEquals(exactIdentity, restarted.queue().all().getFirst().replayIdentity());
        }
    }

    @Test
    void statuses499And600AreDurablyHeldWithoutResendAcrossMaintenanceAndReload() throws Exception {
        for (int status : List.of(499, 600)) {
            FakeExchange http = new FakeExchange(); RecordingSink sink = new RecordingSink();
            UUID player = UUID.randomUUID(); MutableClock clock = new MutableClock(1_000L);
            Path durable = temp.resolve("held-" + status);
            initial(http);
            http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS, status, "{}");
            QuestV2Loader loader = new QuestV2Loader(durable, new QuestV2Client(http), sink, clock);
            assertTrue(loader.refresh(null, player).join());
            assertTrue(loader.choose(null, player, QuestV2TestJson.RUN, QuestV2TestJson.CHOICE));

            QuestV2QueueStore.Pending held = loader.queue().all().getFirst();
            byte[] exactBody = http.bodies.getLast().clone();
            UUID exactIdentity = held.replayIdentity();
            assertTrue(held.held(), Integer.toString(status));
            assertArrayEquals(exactBody, held.body());
            assertEquals(1, java.util.Collections.frequency(sink.messages,
                    "A quest request could not be confirmed and is waiting for review."));

            maintainPastEveryBackoff(loader, clock, player);
            assertEquals(1, http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS));

            FakeExchange restartedHttp = new FakeExchange();
            QuestV2Loader restarted = new QuestV2Loader(durable, new QuestV2Client(restartedHttp),
                    new RecordingSink(), clock);
            restarted.retryDue(null, player);
            QuestV2QueueStore.Pending reloaded = restarted.queue().all().getFirst();
            assertTrue(reloaded.held());
            assertArrayEquals(exactBody, reloaded.body());
            assertEquals(exactIdentity, reloaded.replayIdentity());
            assertEquals(0, restartedHttp.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS));
        }
    }

    @Test
    void responseRetryableHasExactTransport429And5xxBoundaries() {
        assertFalse(new QuestV2Client.Response(428, new byte[0], null).retryable());
        assertTrue(new QuestV2Client.Response(429, new byte[0], null).retryable());
        assertFalse(new QuestV2Client.Response(430, new byte[0], null).retryable());
        assertFalse(new QuestV2Client.Response(499, new byte[0], null).retryable());
        assertTrue(new QuestV2Client.Response(500, new byte[0], null).retryable());
        assertTrue(new QuestV2Client.Response(599, new byte[0], null).retryable());
        assertFalse(new QuestV2Client.Response(600, new byte[0], null).retryable());
        assertTrue(new QuestV2Client.Response(0, new byte[0], "transport_error").retryable());
    }

    @Test
    void malformedAcceptanceIsHeldWithoutChangingItsIdentityOrRequestBytes() throws Exception {
        record MalformedAcceptance(int status, String body) {}
        List<MalformedAcceptance> cases = List.of(
                new MalformedAcceptance(200, "{}"),
                new MalformedAcceptance(422,
                        "{\"contract_version\":2,\"result\":\"refused\",\"reason\":\"prerequisite_unmet\"}"),
                new MalformedAcceptance(409,
                        "{\"contract_version\":2,\"result\":\"refused\",\"reason\":\"undefined_acceptance_reason\"}"));

        for (int index = 0; index < cases.size(); index++) {
            MalformedAcceptance malformed = cases.get(index);
            FakeExchange http = new FakeExchange(); RecordingSink sink = new RecordingSink();
            UUID player = UUID.randomUUID(); Path durable = temp.resolve("held-acceptance-" + index);
            http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_OFFERS, 200, QuestV2TestJson.offers());
            http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_ACCEPTANCES, malformed.status(), malformed.body());
            QuestV2Loader loader = new QuestV2Loader(durable, new QuestV2Client(http), sink);
            assertEquals(1, loader.offers(null, player, UUID.randomUUID()).join().size());
            assertTrue(loader.accept(null, player,
                    UUID.fromString("20000000-0000-4000-8000-000000000001")));
            QuestV2QueueStore.Pending held = loader.queue().all().getFirst();
            assertTrue(held.held()); assertEquals(0, held.attempts());
            assertArrayEquals(http.bodies.getLast(), held.body());
            JsonObject request = JsonParser.parseString(
                    new String(held.body(), StandardCharsets.UTF_8)).getAsJsonObject();
            assertEquals(held.replayIdentity().toString(),
                    request.get("acceptance_replay_identity").getAsString());
            assertTrue(sink.messages.contains(
                    "A quest request could not be confirmed and is waiting for review."));
            loader.maintain(null, player);
            assertEquals(1, http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_ACCEPTANCES));
        }
    }

    @Test
    void transport429AndStatuses500And599RetryWithTheSameIdentityAndBody() throws Exception {
        for (String failure : List.of("transport", "429", "500", "599")) {
            FakeExchange http = new FakeExchange(); RecordingSink sink = new RecordingSink();
            UUID player = UUID.randomUUID(); Path durable = temp.resolve("retry-" + failure);
            initial(http); initial(http);
            if (failure.equals("transport")) {
                http.failTransport(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS);
            } else {
                http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS,
                        Integer.parseInt(failure), "garbage");
            }
            http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS, 200, QuestV2TestJson::applied);
            QuestV2Loader loader = new QuestV2Loader(durable, new QuestV2Client(http), sink);
            assertTrue(loader.refresh(null, player).join());
            assertTrue(loader.choose(null, player, QuestV2TestJson.RUN, QuestV2TestJson.CHOICE));
            QuestV2QueueStore.Pending retried = loader.queue().all().getFirst();
            assertEquals(1, retried.attempts());
            byte[] exactBody = retried.body(); UUID exactIdentity = retried.replayIdentity();

            loader.maintain(null, player);

            assertTrue(loader.queue().all().isEmpty());
            assertEquals(2, http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS));
            assertArrayEquals(http.bodies.get(http.bodies.size() - 2), http.bodies.getLast());
            JsonObject resent = JsonParser.parseString(
                    new String(http.bodies.getLast(), StandardCharsets.UTF_8)).getAsJsonObject();
            assertArrayEquals(exactBody, http.bodies.getLast());
            assertEquals(exactIdentity.toString(), resent.get("command_replay_identity").getAsString());
        }
    }


    @Test
    void deeplyNestedCommandAnswerIsDurablyHeldWithoutResend() throws Exception {
        FakeExchange http = new FakeExchange(); RecordingSink sink = new RecordingSink();
        UUID player = UUID.randomUUID(); MutableClock clock = new MutableClock(1_000L);
        Path durable = temp.resolve("held-deep-response");
        initial(http);
        http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS, 200, nestedJson(10_000));
        QuestV2Loader loader = new QuestV2Loader(durable, new QuestV2Client(http), sink, clock);
        assertTrue(loader.refresh(null, player).join());
        assertTrue(loader.choose(null, player, QuestV2TestJson.RUN, QuestV2TestJson.CHOICE));

        QuestV2QueueStore.Pending held = loader.queue().all().getFirst();
        byte[] exactBody = held.body();
        UUID exactIdentity = held.replayIdentity();
        assertTrue(held.held());
        maintainPastEveryBackoff(loader, clock, player);
        assertEquals(1, http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS));

        QuestV2Loader restarted = new QuestV2Loader(durable, new QuestV2Client(new FakeExchange()),
                new RecordingSink(), clock);
        QuestV2QueueStore.Pending reloaded = restarted.queue().all().getFirst();
        assertTrue(reloaded.held());
        assertArrayEquals(exactBody, reloaded.body());
        assertEquals(exactIdentity, reloaded.replayIdentity());
    }

    @Test
    void failedHoldPersistenceFailsClosedWithoutAnyLaterDispatch() throws Exception {
        FakeExchange http = new FakeExchange(); RecordingSink sink = new RecordingSink();
        UUID player = UUID.randomUUID(); Path durable = temp.resolve("failed-hold");
        initial(http);
        CompletableFuture<QuestV2Client.Response> answer = http.hold(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS);
        QuestV2Loader loader = new QuestV2Loader(durable, new QuestV2Client(http), sink);
        assertTrue(loader.refresh(null, player).join());
        assertTrue(loader.choose(null, player, QuestV2TestJson.RUN, QuestV2TestJson.CHOICE));
        Files.createDirectory(durable.resolve("queue/pending.json.tmp"));

        answer.complete(new QuestV2Client.Response(200, new byte[0], null));
        for (int tick = 0; tick < 10; tick++) loader.maintain(null, player);

        assertEquals(1, http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS));
        assertEquals(1, loader.queue().all().size());
        JsonObject stored = JsonParser.parseString(Files.readString(
                durable.resolve("queue/pending.json"), StandardCharsets.UTF_8))
                .getAsJsonArray().get(0).getAsJsonObject();
        assertFalse(stored.has("held"), "a failed atomic save must not claim the hold is established");
    }

    @Test
    void failedRetryScheduleSaveRetriesOnlyTheLocalSaveUntilItRecovers() throws Exception {
        FakeExchange http = new FakeExchange(); RecordingSink sink = new RecordingSink();
        UUID player = UUID.randomUUID(); MutableClock clock = new MutableClock(1_000L);
        Path durable = temp.resolve("failed-retry-schedule"); List<String> removals = new ArrayList<>();
        initial(http);
        CompletableFuture<QuestV2Client.Response> answer = http.hold(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS);
        QuestV2Loader loader = productionLoader(http, sink, clock, durable, player,
                (pending, status, reason) -> removals.add(status + ":" + reason));
        assertTrue(loader.choose(null, player, QuestV2TestJson.RUN, QuestV2TestJson.CHOICE));
        QuestV2QueueStore.Pending original = loader.queue().all().getFirst();
        Path blocker = durable.resolve("queue/pending.json.tmp"); Files.createDirectory(blocker);

        answer.complete(new QuestV2Client.Response(503, new byte[0], null));
        maintainPastEveryBackoff(loader, clock, player);

        assertEquals(1, http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS));
        assertPendingUnchanged(original, loader.queue().all().getFirst());
        assertTrue(dispatchBlocked(loader, original.localId()));

        Files.delete(blocker);
        http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS, 200, QuestV2TestJson::applied);
        initial(http);
        loader.maintain(null, player);

        assertEquals(2, http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS),
                "only the recovered durable retry schedule may permit a later Rails retry");
        assertArrayEquals(original.body(), http.bodies.getLast());
        assertTrue(loader.queue().all().isEmpty());
        assertEquals(List.of("200:"), removals);
        assertFalse(dispatchBlocked(loader, original.localId()));
    }

    @Test
    void failedModeActivationRetriesOnlyTerminalLocalEffectsUntilCommitted() throws Exception {
        FakeExchange http = new FakeExchange(); RecordingSink sink = new RecordingSink();
        UUID player = UUID.randomUUID(); MutableClock clock = new MutableClock(1_000L);
        Path durable = temp.resolve("failed-mode-activation"); List<String> removals = new ArrayList<>();
        http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL, 200, QuestV2TestJson.emptyJournal());
        http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_OFFERS, 200, QuestV2TestJson.offers());
        CompletableFuture<QuestV2Client.Response> answer = http.hold(RailsApiUrlResolver.Endpoint.QUEST_V2_ACCEPTANCES);
        QuestV2Loader loader = productionLoader(http, sink, clock, durable, player,
                (pending, status, reason) -> removals.add(status + ":" + reason));
        assertTrue(loader.interact(null, player, UUID.randomUUID(), () -> true));
        assertTrue(loader.accept(null, player, sink.offerTokens.getLast(), 0));
        QuestV2QueueStore.Pending original = loader.queue().all().getFirst();
        Path blocker = durable.resolve("modes/players.log"); Files.createDirectory(blocker);

        answer.complete(new QuestV2Client.Response(200,
                QuestV2TestJson.accepted(original.body()).getBytes(StandardCharsets.UTF_8), null));
        maintainPastEveryBackoff(loader, clock, player);

        assertEquals(1, http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_ACCEPTANCES));
        assertPendingUnchanged(original, loader.queue().all().getFirst());
        assertFalse(loader.isV2Player(player));
        assertTrue(dispatchBlocked(loader, original.localId()));

        Files.delete(blocker); initial(http); loader.maintain(null, player);

        assertTrue(loader.isV2Player(player));
        assertTrue(loader.queue().all().isEmpty());
        assertEquals(List.of("200:"), removals);
        assertFalse(dispatchBlocked(loader, original.localId()));
        assertEquals(1, http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_ACCEPTANCES));
        assertEquals(2, sink.modePlayers.size(), "the answer's session effect applies once, after local commit");
    }

    @Test
    void failedFollowupSaveRetriesOnlyTerminalLocalEffectsUntilCommitted() throws Exception {
        FakeExchange http = new FakeExchange(); RecordingSink sink = new RecordingSink();
        UUID player = UUID.randomUUID(); MutableClock clock = new MutableClock(1_000L);
        Path durable = temp.resolve("failed-followup"); List<String> removals = new ArrayList<>();
        initial(http);
        CompletableFuture<QuestV2Client.Response> answer = http.hold(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS);
        QuestV2Loader loader = productionLoader(http, sink, clock, durable, player,
                (pending, status, reason) -> removals.add(status + ":" + reason));
        assertTrue(loader.choose(null, player, QuestV2TestJson.RUN, QuestV2TestJson.CHOICE));
        QuestV2QueueStore.Pending original = loader.queue().all().getFirst();
        Path blocker = durable.resolve("followups/pending.json.tmp"); Files.createDirectory(blocker);

        answer.complete(new QuestV2Client.Response(200,
                QuestV2TestJson.applied(original.body()).getBytes(StandardCharsets.UTF_8), null));
        maintainPastEveryBackoff(loader, clock, player);

        assertEquals(1, http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS));
        assertPendingUnchanged(original, loader.queue().all().getFirst());
        assertTrue(dispatchBlocked(loader, original.localId()));

        Files.delete(blocker); initial(http); loader.maintain(null, player);

        assertTrue(loader.queue().all().isEmpty());
        assertEquals(List.of("200:"), removals);
        assertFalse(dispatchBlocked(loader, original.localId()));
        assertEquals(1, http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS));
    }

    @Test
    void failedRetirementSurvivesReadsLoginAndReconnectUntilLocalRecovery() throws Exception {
        FakeExchange http = new FakeExchange(); RecordingSink sink = new RecordingSink();
        UUID player = UUID.randomUUID(); MutableClock clock = new MutableClock(1_000L);
        Path durable = temp.resolve("failed-retirement"); List<String> removals = new ArrayList<>();
        QuestV2Loader loader = new QuestV2Loader(durable, new QuestV2Client(http), sink, clock,
                (pending, status, reason) -> removals.add(status + ":" + reason), Set.of(player),
                QuestV2Feature.ServerState.ENABLED);
        initial(http); loader.login(null, player, true);
        loader.confirmHello(null, player,
                com.seggellion.britannia_mod.network.payload.QuestV2HelloPayload.PROTOCOL);
        CompletableFuture<QuestV2Client.Response> answer = http.hold(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS);
        assertTrue(loader.choose(null, player, QuestV2TestJson.RUN, QuestV2TestJson.CHOICE));
        QuestV2QueueStore.Pending original = loader.queue().all().getFirst();
        Path blocker = durable.resolve("queue/pending.json.tmp"); Files.createDirectory(blocker);

        answer.complete(new QuestV2Client.Response(422,
                QuestV2TestJson.refusal("unsupported_capability", 4, original.body())
                        .getBytes(StandardCharsets.UTF_8), null));
        assertTrue(dispatchBlocked(loader, original.localId()));

        http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_OFFERS, 200, QuestV2TestJson.offers());
        assertEquals(1, loader.offers(null, player, UUID.randomUUID()).join().size(), "a successful offers read does not unblock");
        initial(http); assertTrue(loader.refresh(null, player).join(), "journal and requirements reads may succeed");
        loader.logout(player);
        initial(http); loader.login(null, player, true);
        loader.confirmHello(null, player,
                com.seggellion.britannia_mod.network.payload.QuestV2HelloPayload.PROTOCOL);
        maintainPastEveryBackoff(loader, clock, player);

        assertEquals(1, http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS));
        assertPendingUnchanged(original, loader.queue().all().getFirst());
        assertTrue(dispatchBlocked(loader, original.localId()));

        Files.delete(blocker); loader.maintain(null, player);

        assertTrue(loader.queue().all().isEmpty());
        assertEquals(List.of("422:unsupported_capability"), removals);
        assertFalse(dispatchBlocked(loader, original.localId()));
        assertEquals(1, http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS));
    }

    @Test
    void failedHoldSaveRetriesOnlyTheLocalHoldUntilItIsDurable() throws Exception {
        FakeExchange http = new FakeExchange(); RecordingSink sink = new RecordingSink();
        UUID player = UUID.randomUUID(); MutableClock clock = new MutableClock(1_000L);
        Path durable = temp.resolve("failed-hold-recovery");
        initial(http);
        CompletableFuture<QuestV2Client.Response> answer = http.hold(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS);
        QuestV2Loader loader = new QuestV2Loader(durable, new QuestV2Client(http), sink, clock);
        assertTrue(loader.refresh(null, player).join());
        assertTrue(loader.choose(null, player, QuestV2TestJson.RUN, QuestV2TestJson.CHOICE));
        QuestV2QueueStore.Pending original = loader.queue().all().getFirst();
        Path blocker = durable.resolve("queue/pending.json.tmp"); Files.createDirectory(blocker);

        answer.complete(new QuestV2Client.Response(200, new byte[0], null));
        maintainPastEveryBackoff(loader, clock, player);

        assertEquals(1, http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS));
        assertPendingUnchanged(original, loader.queue().all().getFirst());
        assertTrue(dispatchBlocked(loader, original.localId()));

        Files.delete(blocker); loader.maintain(null, player);

        QuestV2QueueStore.Pending held = loader.queue().all().getFirst();
        assertTrue(held.held()); assertPendingIdentityAndBody(original, held);
        assertFalse(dispatchBlocked(loader, original.localId()));
        assertEquals(1, http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS));
        assertTrue(sink.messages.contains("A quest request could not be confirmed and is waiting for review."));
    }

    @Test
    void permittedWriteRetriesKeepTheSettledImmediateThenBackoffSchedule() throws Exception {
        for (String failure : List.of("transport", "429", "500", "599")) {
            FakeExchange http = new FakeExchange(); RecordingSink sink = new RecordingSink();
            UUID player = UUID.randomUUID(); MutableClock clock = new MutableClock(1_000L);
            initial(http);
            for (int attempt = 0; attempt < 8; attempt++) {
                if (failure.equals("transport")) http.failTransport(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS);
                else http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS,
                        Integer.parseInt(failure), "garbage");
            }
            QuestV2Loader loader = new QuestV2Loader(temp.resolve("schedule-" + failure),
                    new QuestV2Client(http), sink, clock);
            assertTrue(loader.refresh(null, player).join());
            assertTrue(loader.choose(null, player, QuestV2TestJson.RUN, QuestV2TestJson.CHOICE));
            byte[] body = loader.queue().all().getFirst().body();
            UUID identity = loader.queue().all().getFirst().replayIdentity();
            long[] gaps = {0L, 10_000L, 30_000L, 60_000L, 120_000L, 300_000L, 300_000L};

            for (int retry = 0; retry < gaps.length; retry++) {
                QuestV2QueueStore.Pending scheduled = loader.queue().all().getFirst();
                long due = clock.millis + gaps[retry];
                assertEquals(due, scheduled.nextAttemptEpochMillis(), failure + " retry " + retry);
                if (gaps[retry] > 0) {
                    clock.millis = due - 1; loader.maintain(null, player);
                    assertEquals(retry + 1, http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS));
                }
                clock.millis = due; loader.maintain(null, player);
                assertEquals(retry + 2, http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS));
                assertPendingIdentityAndBody(
                        new QuestV2QueueStore.Pending(scheduled.localId(), player, scheduled.kind(), identity,
                                body, scheduled.attempts(), scheduled.nextAttemptEpochMillis()),
                        loader.queue().all().getFirst());
            }
        }
    }

    @Test
    void cancelledCommandAfterStatusKeepsRetryScheduleIdentityAndBytesWithoutHoldingOrRetiring() throws Exception {
        FakeExchange http = new FakeExchange(); RecordingSink sink = new RecordingSink();
        UUID player = UUID.randomUUID(); MutableClock clock = new MutableClock(1_000L);
        initial(http);
        for (int attempt = 0; attempt < 8; attempt++) {
            http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS,
                    new QuestV2Client.Response(0, new byte[0], "cancelled"));
        }
        QuestV2Loader loader = new QuestV2Loader(temp.resolve("cancelled-after-status"),
                new QuestV2Client(http), sink, clock);
        assertTrue(loader.refresh(null, player).join());
        assertTrue(loader.choose(null, player, QuestV2TestJson.RUN, QuestV2TestJson.CHOICE));
        QuestV2QueueStore.Pending original = loader.queue().all().getFirst();
        UUID identity = original.replayIdentity();
        byte[] body = original.body();
        long[] gaps = {0L, 10_000L, 30_000L, 60_000L, 120_000L, 300_000L, 300_000L};

        for (int retry = 0; retry < gaps.length; retry++) {
            QuestV2QueueStore.Pending scheduled = loader.queue().all().getFirst();
            assertFalse(scheduled.held());
            assertEquals(clock.millis + gaps[retry], scheduled.nextAttemptEpochMillis());
            assertEquals(identity, scheduled.replayIdentity());
            assertArrayEquals(body, scheduled.body());
            clock.millis = scheduled.nextAttemptEpochMillis();
            loader.maintain(null, player);
            assertEquals(retry + 2, http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS));
        }

        QuestV2QueueStore.Pending stillQueued = loader.queue().all().getFirst();
        assertFalse(stillQueued.held());
        assertEquals(identity, stillQueued.replayIdentity());
        assertArrayEquals(body, stillQueued.body());
        assertTrue(sink.messages.isEmpty(), "no response body or status answer may be delivered");
    }

    @Test
    void authenticationRefusalsAreTerminalForAcceptancesAndCommands() throws Exception {
        for (int status : List.of(401, 403)) {
            String reason = status == 401 ? "unauthorized" : "server_not_authorized";
            String response = "{\"error\":\"" + reason + "\"}";
            for (QuestV2QueueStore.Kind kind : QuestV2QueueStore.Kind.values()) {
                Path durable = temp.resolve(status + "-" + kind.name().toLowerCase());
                FakeExchange http = new FakeExchange(); RecordingSink sink = new RecordingSink();
                UUID player = UUID.randomUUID();
                List<QuestV2QueueStore.Pending> removals = new ArrayList<>();
                QuestV2Loader loader = new QuestV2Loader(durable, new QuestV2Client(http), sink,
                        (pending, removedStatus, removedReason) -> {
                            assertEquals(status, removedStatus);
                            assertEquals(reason, removedReason);
                            removals.add(pending);
                        });

                RailsApiUrlResolver.Endpoint endpoint;
                if (kind == QuestV2QueueStore.Kind.ACCEPTANCE) {
                    endpoint = RailsApiUrlResolver.Endpoint.QUEST_V2_ACCEPTANCES;
                    http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_OFFERS, 200, QuestV2TestJson.offers());
                    assertEquals(1, loader.offers(null, player, UUID.randomUUID()).join().size());
                    http.answer(endpoint, status, response);
                    assertTrue(loader.accept(null, player,
                            UUID.fromString("20000000-0000-4000-8000-000000000001")));
                } else {
                    endpoint = RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS;
                    initial(http);
                    assertTrue(loader.refresh(null, player).join());
                    http.answer(endpoint, status, response);
                    assertTrue(loader.choose(null, player, QuestV2TestJson.RUN, QuestV2TestJson.CHOICE));
                }

                assertTrue(loader.queue().all().isEmpty(), kind + " " + status + " must be retired");
                assertEquals(1, removals.size(), "terminal removal must be logged");
                assertArrayEquals(http.bodies.getLast(), removals.getFirst().body(),
                        "the removal evidence retains the exact durable request");
                JsonObject durableBody = JsonParser.parseString(
                        new String(removals.getFirst().body(), StandardCharsets.UTF_8)).getAsJsonObject();
                String identityField = kind == QuestV2QueueStore.Kind.ACCEPTANCE
                        ? "acceptance_replay_identity" : "command_replay_identity";
                assertEquals(removals.getFirst().replayIdentity().toString(),
                        durableBody.get(identityField).getAsString());
                assertTrue(sink.messages.stream().anyMatch(message -> message.contains(reason)),
                        "the current player must be told about " + reason);

                loader.maintain(null, player);
                assertEquals(1, http.calls(endpoint),
                        "a later maintenance tick must not resend terminal " + status + " " + kind);
            }
        }
    }

    @Test
    void everyTerminalCommandRefusalMessagesOnlyItsOriginatingEpochAndNeverResends() throws Exception {
        record Refusal(int status, String reason) {}
        List<Refusal> refusals = List.of(
                new Refusal(400, "invalid_request"), new Refusal(400, "unsupported_version"),
                new Refusal(400, "invalid_identity"), new Refusal(400, "revision_ahead"),
                new Refusal(404, "not_found"), new Refusal(409, "conflict"),
                new Refusal(409, "stale_revision"), new Refusal(422, "choice_unavailable"),
                new Refusal(422, "unsupported_capability"), new Refusal(401, "unauthorized"),
                new Refusal(403, "server_not_authorized"));

        for (Refusal refusal : refusals) {
            for (boolean staleEpoch : List.of(false, true)) {
                Path durable = temp.resolve("command-refusal-" + refusal.status() + "-" + refusal.reason()
                        + (staleEpoch ? "-stale" : "-current"));
                FakeExchange http = new FakeExchange(); RecordingSink sink = new RecordingSink();
                UUID player = UUID.randomUUID(); List<String> removals = new ArrayList<>();
                QuestV2Loader loader = new QuestV2Loader(durable, new QuestV2Client(http), sink,
                        Clock.systemUTC(), (pending, status, reason) -> removals.add(status + ":" + reason),
                        Set.of(player), QuestV2Feature.ServerState.ENABLED);
                initial(http);
                loader.login(null, player, true);
                loader.confirmHello(null, player,
                        com.seggellion.britannia_mod.network.payload.QuestV2HelloPayload.PROTOCOL);

                CompletableFuture<QuestV2Client.Response> held =
                        http.hold(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS);
                assertTrue(loader.choose(null, player, QuestV2TestJson.RUN, QuestV2TestJson.CHOICE));
                byte[] request = http.bodies.getLast().clone();
                if (staleEpoch) loader.logout(player);
                if (!staleEpoch && Set.of("stale_revision", "choice_unavailable").contains(refusal.reason())) {
                    initial(http);
                }
                String response = refusal.status() == 401 || refusal.status() == 403
                        ? "{\"error\":\"" + refusal.reason() + "\"}"
                        : QuestV2TestJson.refusal(refusal.reason(), 4, request);
                held.complete(new QuestV2Client.Response(refusal.status(),
                        response.getBytes(StandardCharsets.UTF_8), null));

                assertTrue(loader.queue().all().isEmpty(), refusal.reason() + " must retire");
                assertEquals(List.of(refusal.status() + ":" + refusal.reason()), removals);
                assertEquals(staleEpoch ? 0 : 1, sink.messages.size(),
                        refusal.reason() + " message must stay within its originating epoch");
                loader.maintain(null, player);
                assertEquals(1, http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS),
                        refusal.reason() + " must not resend");
            }
        }
    }

    @Test
    void malformedRequirementsPreserveSnapshotAndDurableFollowup() throws Exception {
        for (boolean acceptedStatus : List.of(true, false)) {
            Path durable = temp.resolve(acceptedStatus ? "accepted-requirements" : "terminal-objectives");
            FakeExchange http = new FakeExchange(); RecordingSink sink = new RecordingSink(); UUID player = UUID.randomUUID();
            initial(http);
            QuestV2Loader loader = new QuestV2Loader(durable, new QuestV2Client(http), sink);
            assertTrue(loader.refresh(null, player).join());
            QuestV2Models.Requirements retained = loader.requirements(player, QuestV2TestJson.RUN);
            assertNotNull(retained);

            http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS, 200, QuestV2TestJson::applied);
            CompletableFuture<QuestV2Client.Response> held =
                    http.hold(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS);
            assertTrue(loader.choose(null, player, QuestV2TestJson.RUN, QuestV2TestJson.CHOICE));
            assertTrue(loader.hasPendingRequests(player), "the successful write creates a durable follow-up");

            JsonObject malformed = JsonParser.parseString(QuestV2TestJson.requirements(!acceptedStatus)).getAsJsonObject();
            if (acceptedStatus) {
                malformed.addProperty("run_status", "accepted");
            } else {
                JsonObject active = JsonParser.parseString(QuestV2TestJson.requirements(false)).getAsJsonObject();
                malformed.getAsJsonArray("objectives").add(
                        active.getAsJsonArray("objectives").get(0).deepCopy());
            }
            held.complete(new QuestV2Client.Response(200,
                    malformed.toString().getBytes(StandardCharsets.UTF_8), null));

            assertEquals(retained, loader.requirements(player, QuestV2TestJson.RUN),
                    "a malformed response must not replace the retained requirements snapshot");
            assertTrue(loader.hasPendingRequests(player),
                    "a malformed response must not complete the durable follow-up");
            assertTrue(sink.notices.isEmpty());
        }
    }

    @Test
    void malformedRecipientKeyPreservesRequirementsAndFollowupUntilAValidRetryInstalls() throws Exception {
        Path durable = temp.resolve("malformed-recipient-key");
        FakeExchange http = new FakeExchange(); RecordingSink sink = new RecordingSink(); UUID player = UUID.randomUUID();
        MutableClock clock = new MutableClock(1_000);
        initial(http);
        QuestV2Loader loader = new QuestV2Loader(durable, new QuestV2Client(http), sink, clock);
        assertTrue(loader.refresh(null, player).join());
        QuestV2Models.Requirements retained = loader.requirements(player, QuestV2TestJson.RUN);
        assertNotNull(retained);

        http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS, 200, QuestV2TestJson::applied);
        CompletableFuture<QuestV2Client.Response> held =
                http.hold(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS);
        assertTrue(loader.choose(null, player, QuestV2TestJson.RUN, QuestV2TestJson.CHOICE));
        assertTrue(loader.hasPendingRequests(player));
        Path followups = durable.resolve("followups/pending.json");
        byte[] retainedFollowup = Files.readAllBytes(followups);

        JsonObject malformed = JsonParser.parseString(QuestV2TestJson.requirements(false)).getAsJsonObject();
        malformed.getAsJsonArray("objectives").get(0).getAsJsonObject()
                .addProperty("recipient_key", "64000000-0000-4000-8000-00000000001");
        held.complete(new QuestV2Client.Response(200,
                malformed.toString().getBytes(StandardCharsets.UTF_8), null));

        assertEquals(retained, loader.requirements(player, QuestV2TestJson.RUN),
                "a malformed recipient identity must not replace the retained requirements");
        assertTrue(loader.hasPendingRequests(player),
                "a malformed recipient identity must not complete the requirements follow-up");
        assertArrayEquals(retainedFollowup, Files.readAllBytes(followups),
                "the durable follow-up must remain byte-for-byte unchanged");

        JsonObject valid = JsonParser.parseString(QuestV2TestJson.requirements(false)).getAsJsonObject();
        valid.addProperty("run_revision", 5);
        valid.getAsJsonArray("objectives").get(0).getAsJsonObject()
                .addProperty("recipient_key", "65000000-0000-4000-8000-000000000001");
        http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS, 200, valid.toString());
        http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL, 200, QuestV2TestJson.journal(null, false));
        http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS, 200, valid.toString());
        clock.millis = 11_000;
        loader.maintain(null, player);

        QuestV2Models.Requirements installed = loader.requirements(player, QuestV2TestJson.RUN);
        assertEquals(5, installed.revision());
        assertEquals("65000000-0000-4000-8000-000000000001",
                installed.objectives().getFirst().recipientKey());
        assertFalse(loader.hasPendingRequests(player), "the later valid read completes the follow-up normally");
    }

    @Test
    void requirementsFailureRetainsRunIdAndRetriesBeforeJournalCanDropTerminalRun() throws Exception {
        FakeExchange http = new FakeExchange(); RecordingSink sink = new RecordingSink(); UUID player = UUID.randomUUID();
        MutableClock clock = new MutableClock(1_000);
        initial(http);
        http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS, 200, QuestV2TestJson::applied);
        http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS, 503, "{}");
        QuestV2Loader loader = new QuestV2Loader(temp.resolve("requirements-retry"),
                new QuestV2Client(http), sink, clock);
        loader.refresh(null, player).join();
        loader.choose(null, player, QuestV2TestJson.RUN, QuestV2TestJson.CHOICE);
        assertEquals(1, http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL),
                "a failed terminal check must not refresh away the run id");
        assertEquals(1, loader.journal(player).size());

        http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS, 200, QuestV2TestJson.requirements(true));
        http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL, 200, QuestV2TestJson.emptyJournal());
        clock.millis = 11_001;
        loader.maintain(null, player);
        assertEquals(1, sink.notices.size());
        assertTrue(loader.journal(player).isEmpty());
        assertEquals(3, http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS));
    }

    @Test
    void failedNoticeDeliveryIsNotMarkedAndIsRetriedExactlyOnce() throws Exception {
        FakeExchange http = new FakeExchange(); RecordingSink sink = new RecordingSink(); UUID player = UUID.randomUUID();
        MutableClock clock = new MutableClock(1_000);
        initial(http);
        http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS, 200, QuestV2TestJson::applied);
        http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS, 200, QuestV2TestJson.requirements(true));
        sink.deliverNotices = false;
        QuestV2Loader loader = new QuestV2Loader(temp.resolve("notice-retry"), new QuestV2Client(http), sink, clock);
        loader.refresh(null, player).join();
        loader.choose(null, player, QuestV2TestJson.RUN, QuestV2TestJson.CHOICE);
        assertTrue(sink.notices.isEmpty());
        assertEquals(1, loader.journal(player).size());

        sink.deliverNotices = true;
        http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS, 200, QuestV2TestJson.requirements(true));
        http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL, 200, QuestV2TestJson.emptyJournal());
        clock.millis = 11_001;
        loader.maintain(null, player);
        assertEquals(1, sink.notices.size());

        http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL, 200, QuestV2TestJson.journal(null, false));
        http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS, 200, QuestV2TestJson.requirements(true));
        assertTrue(loader.refresh(null, player).join());
        assertEquals(1, sink.notices.size(), "durable proof suppresses only a successfully delivered notice");
        JsonObject corrected = JsonParser.parseString(sink.journals.getLast()).getAsJsonObject();
        assertTrue(corrected.getAsJsonArray("runs").isEmpty(),
                "a reconnect refresh must not restore a terminal run whose notice was already delivered");
    }

    @Test
    void refreshRequestedWhileJournalReadIsInFlightRunsAfterTheActiveRead() throws Exception {
        FakeExchange http = new FakeExchange(); RecordingSink sink = new RecordingSink(); UUID player = UUID.randomUUID();
        CompletableFuture<QuestV2Client.Response> held = http.hold(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL);
        initial(http);
        QuestV2Loader loader = loader(http, sink);

        CompletableFuture<Boolean> first = loader.refresh(null, player);
        assertFalse(loader.refresh(null, player).join(), "the overlapping caller is coalesced");
        held.complete(new QuestV2Client.Response(503, new byte[0], null));

        assertFalse(first.join());
        assertEquals(2, http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL));
        assertNotNull(loader.journal(player), "the coalesced refresh intent must run after the failure");
    }

    @Test
    void postAnswerRequirementsReadAndRefreshSurviveInFlightReads() throws Exception {
        FakeExchange http = new FakeExchange(); RecordingSink sink = new RecordingSink(); UUID player = UUID.randomUUID();
        initial(http);
        QuestV2Loader loader = loader(http, sink);
        assertTrue(loader.refresh(null, player).join());

        http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL, 200, QuestV2TestJson.journal(null, false));
        CompletableFuture<QuestV2Client.Response> held = http.hold(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS);
        CompletableFuture<Boolean> activeRefresh = loader.refresh(null, player);
        http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS, 200, QuestV2TestJson::applied);
        http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS, 200, QuestV2TestJson.requirements(false));
        initial(http);

        assertTrue(loader.choose(null, player, QuestV2TestJson.RUN, QuestV2TestJson.CHOICE));
        held.complete(new QuestV2Client.Response(200,
                QuestV2TestJson.requirements(false).getBytes(StandardCharsets.UTF_8), null));

        assertTrue(activeRefresh.join());
        assertEquals(4, http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS),
                "the post-answer read must run after the in-flight refresh read");
        assertEquals(3, http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL),
                "the post-answer journal refresh must run after the in-flight refresh");
    }

    @Test
    void emptyJournalDoesNotNegotiateV2ModeForALegacyPlayer() throws Exception {
        FakeExchange http = new FakeExchange(); RecordingSink sink = new RecordingSink(); UUID player = UUID.randomUUID();
        http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL, 200, QuestV2TestJson.emptyJournal());
        QuestV2Loader loader = loader(http, sink);
        assertTrue(loader.refresh(null, player).join());
        assertFalse(loader.isV2Player(player));
        assertNull(loader.journal(player));
        assertTrue(sink.journals.isEmpty());
    }

    @Test
    void another422IsNotHandledAsChoiceUnavailable() throws Exception {
        FakeExchange http = new FakeExchange(); RecordingSink sink = new RecordingSink(); UUID player = UUID.randomUUID();
        initial(http);
        http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS, 422,
                body -> QuestV2TestJson.refusal("unsupported_capability", 4, body));
        QuestV2Loader loader = loader(http, sink); loader.refresh(null, player).join();
        loader.choose(null, player, QuestV2TestJson.RUN, QuestV2TestJson.CHOICE);
        assertTrue(loader.queue().all().isEmpty());
        assertEquals(1, http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL));
        assertTrue(sink.messages.stream().noneMatch(value -> value.contains("no longer available")));
    }

    @Test
    void unsupportedCapabilityRevocationDropsRetainedAcceptanceAndNeverOffersItAgain() throws Exception {
        FakeExchange http = new FakeExchange(); RecordingSink sink = new RecordingSink(); UUID player = UUID.randomUUID();
        List<UUID> dropped = new ArrayList<>();
        QuestV2Loader loader = new QuestV2Loader(temp, new QuestV2Client(http), sink, Clock.systemUTC(),
                (pending, status, reason) -> {}, Set.of(player), QuestV2Feature.ServerState.ENABLED,
                (ignored, pending, cause) -> dropped.add(pending.replayIdentity()));
        initial(http);
        loader.login(null, player, true);
        loader.confirmHello(null, player, com.seggellion.britannia_mod.network.payload.QuestV2HelloPayload.PROTOCOL);
        http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_OFFERS, 200, QuestV2TestJson.offers());
        assertTrue(loader.interact(null, player, UUID.randomUUID(), () -> true));
        UUID token = sink.offerTokens.getLast();
        for (int index = 0; index < QuestV2QueueStore.MAX_PENDING_PER_PLAYER; index++) {
            UUID identity = UUID.randomUUID();
            assertTrue(loader.queue().enqueue(new QuestV2QueueStore.Pending(UUID.randomUUID(), player,
                    QuestV2QueueStore.Kind.COMMAND, identity, new byte[]{(byte) index}, 0, 0L)));
        }
        assertFalse(loader.accept(null, player, token, 0));
        QuestV2QueueStore.Pending retained = retainedAcceptance(loader, player);
        int offerFrames = sink.offerCounts.size();
        assertTrue(loader.queue().retire(loader.queue().all().getFirst().localId()));

        http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS, 422,
                body -> QuestV2TestJson.refusal("unsupported_capability", 4, body));
        assertTrue(loader.choose(null, player, QuestV2TestJson.RUN, QuestV2TestJson.CHOICE));

        assertFalse(loader.accept(null, player, token, 0));
        assertEquals(0, http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_ACCEPTANCES));
        assertEquals(List.of(retained.replayIdentity()), dropped);
        assertEquals(offerFrames, sink.offerCounts.size());
    }

    @Test
    void staleRevisionRetiresOldIntentAndRereadsWhileReplay200RefreshesNormally() throws Exception {
        FakeExchange staleHttp = new FakeExchange(); RecordingSink staleSink = new RecordingSink(); UUID player = UUID.randomUUID();
        initial(staleHttp);
        staleHttp.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS, 409,
                body -> QuestV2TestJson.refusal("stale_revision", 5, body));
        initial(staleHttp);
        QuestV2Loader stale = loader(staleHttp, staleSink); stale.refresh(null, player).join();
        stale.choose(null, player, QuestV2TestJson.RUN, QuestV2TestJson.CHOICE);
        assertTrue(stale.queue().all().isEmpty());
        assertEquals(2, staleHttp.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL));
        assertTrue(staleSink.messages.stream().anyMatch(value -> value.contains("refreshed")));

        FakeExchange replayHttp = new FakeExchange(); RecordingSink replaySink = new RecordingSink();
        initial(replayHttp);
        replayHttp.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS, 200, QuestV2TestJson::replayed);
        replayHttp.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS, 200, QuestV2TestJson.requirements(false));
        initial(replayHttp);
        QuestV2Loader replay = new QuestV2Loader(temp.resolve("replay"), new QuestV2Client(replayHttp), replaySink);
        replay.refresh(null, player).join(); replay.choose(null, player, QuestV2TestJson.RUN, QuestV2TestJson.CHOICE);
        assertTrue(replay.queue().all().isEmpty());
        assertEquals(1, replayHttp.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS));
        assertEquals(2, replayHttp.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL));
    }

    @Test
    void appliedAnswerReadsRequirementsThenJournalAndRelaysTerminalNoticeExactlyOnce() throws Exception {
        FakeExchange http = new FakeExchange(); RecordingSink sink = new RecordingSink(); UUID player = UUID.randomUUID();
        initial(http);
        http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS, 200, QuestV2TestJson::applied);
        http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS, 200,
                QuestV2TestJson.nonCanonicalTerminalRequirements(false));
        http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL, 200, QuestV2TestJson.emptyJournal());
        QuestV2Loader loader = loader(http, sink); loader.refresh(null, player).join();
        loader.choose(null, player, QuestV2TestJson.RUN, QuestV2TestJson.CHOICE);
        assertEquals(1, sink.notices.size());
        assertEquals(QuestV2TestJson.nonCanonicalTerminalNotice(), sink.notices.getFirst(),
                "the loader must relay the validated Rails bytes without reserializing them");
        assertTrue(loader.journal(player).isEmpty());
        String notice = sink.notices.getFirst();
        assertFalse(notice.contains("reference_key"));
        assertEquals(2, http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS));
    }

    @Test
    void restartAfterTerminalAnswerStillReadsRequirementsAndRelaysTheOutcome() throws Exception {
        Path durable = temp.resolve("terminal-answer-restart");
        UUID player = UUID.randomUUID();
        FakeExchange firstHttp = new FakeExchange();
        RecordingSink firstSink = new RecordingSink();
        initial(firstHttp);
        QuestV2Loader first = new QuestV2Loader(durable, new QuestV2Client(firstHttp), firstSink);
        assertTrue(first.refresh(null, player).join());
        firstHttp.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS, 200, QuestV2TestJson::applied);
        firstHttp.hold(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS);
        assertTrue(first.choose(null, player, QuestV2TestJson.RUN, QuestV2TestJson.CHOICE));
        assertTrue(first.queue().all().isEmpty(), "terminal answer retires the write queue entry");

        FakeExchange restartedHttp = new FakeExchange();
        restartedHttp.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS, 200,
                QuestV2TestJson.requirements(true));
        restartedHttp.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL, 200,
                QuestV2TestJson.emptyJournal());
        RecordingSink restartedSink = new RecordingSink();
        QuestV2Loader restarted = new QuestV2Loader(durable, new QuestV2Client(restartedHttp), restartedSink);
        restarted.maintain(null, player);

        assertEquals(1, restartedHttp.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS));
        assertEquals(1, restartedSink.notices.size());
        assertTrue(restarted.journal(player).isEmpty());
    }

    @Test
    void failedPostAnswerRequirementsReadRemainsDurableAcrossRestart() throws Exception {
        Path durable = temp.resolve("failed-requirements-restart");
        UUID player = UUID.randomUUID();
        FakeExchange firstHttp = new FakeExchange();
        initial(firstHttp);
        QuestV2Loader first = new QuestV2Loader(durable, new QuestV2Client(firstHttp), new RecordingSink());
        assertTrue(first.refresh(null, player).join());
        firstHttp.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS, 200, QuestV2TestJson::applied);
        firstHttp.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS, 503, "{}");
        assertTrue(first.choose(null, player, QuestV2TestJson.RUN, QuestV2TestJson.CHOICE));
        assertTrue(first.queue().all().isEmpty());

        FakeExchange restartedHttp = new FakeExchange();
        restartedHttp.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS, 200,
                QuestV2TestJson.requirements(true));
        restartedHttp.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL, 200,
                QuestV2TestJson.emptyJournal());
        RecordingSink restartedSink = new RecordingSink();
        QuestV2Loader restarted = new QuestV2Loader(durable, new QuestV2Client(restartedHttp), restartedSink);
        restarted.maintain(null, player);

        assertEquals(1, restartedHttp.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS));
        assertEquals(1, restartedSink.notices.size());
    }

    @Test
    void loginMarksKnownV2ModeBeforeAFailedRefresh() throws Exception {
        Path durable = temp.resolve("mode-marker");
        UUID player = UUID.randomUUID();
        FakeExchange firstHttp = new FakeExchange();
        initial(firstHttp);
        QuestV2Loader first = new QuestV2Loader(durable, new QuestV2Client(firstHttp), new RecordingSink());
        assertTrue(first.refresh(null, player).join());

        FakeExchange restartedHttp = new FakeExchange();
        restartedHttp.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL, 503, "{}");
        RecordingSink restartedSink = new RecordingSink();
        QuestV2Loader restarted = new QuestV2Loader(durable, new QuestV2Client(restartedHttp), restartedSink);
        restarted.login(null, player);

        assertEquals(List.of(player), restartedSink.modePlayers);
        assertNull(restarted.journal(player));
    }

    @Test
    void twoPlayersKeepIndependentJournalsAndRequests() throws Exception {
        FakeExchange http = new FakeExchange(); RecordingSink sink = new RecordingSink();
        UUID first = UUID.randomUUID(), second = UUID.randomUUID();
        initial(http); initial(http);
        QuestV2Loader loader = loader(http, sink);
        assertTrue(loader.refresh(null, first).join()); assertTrue(loader.refresh(null, second).join());
        assertNotSame(loader.journal(first), loader.journal(second));
        assertEquals(List.of(first, second), sink.journalPlayers);
    }

    @Test
    void reconnectRefusesThePreviousEpochChoiceUntilTheCurrentRefreshInstalls() throws Exception {
        FakeExchange http = new FakeExchange(); RecordingSink sink = new RecordingSink();
        MutableClock clock = new MutableClock(10_000L); UUID player = UUID.randomUUID();
        initial(http);
        QuestV2Loader loader = productionLoader(http, sink, clock, temp.resolve("journal-epoch-choice"),
                player, (pending, status, reason) -> {});
        assertEquals(4, loader.journal(player).getFirst().revision(), "J6 normal login installed its journal");
        assertTrue(loader.isV2Player(player));
        assertEquals(QuestV2Feature.Cohort.LISTED, loader.cohort(player));

        CompletableFuture<QuestV2Client.Response> currentJournal =
                http.hold(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL);
        loader.logout(player);
        loader.login(null, player, true);
        loader.confirmHello(null, player,
                com.seggellion.britannia_mod.network.payload.QuestV2HelloPayload.PROTOCOL);
        int bodiesBefore = http.bodies.size();
        int commandsBefore = http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS);

        assertNull(loader.journal(player), "the old epoch's journal is not exposed by the getter");
        assertFalse(loader.choose(null, player, QuestV2TestJson.RUN, QuestV2TestJson.CHOICE));
        assertEquals("That choice is locked or no longer available.", sink.messages.getLast());
        assertTrue(loader.queue().all().isEmpty());
        assertEquals(commandsBefore, http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS));
        assertEquals(bodiesBefore, http.bodies.size(), "refusal minted no request body or replay identity");
        assertTrue(loader.isV2Player(player));
        assertEquals(QuestV2Feature.Cohort.LISTED, loader.cohort(player));

        http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS, 200,
                QuestV2TestJson.requirements(false));
        currentJournal.complete(response(200, journalAtRevision(4, false)));
        http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS, 422,
                body -> QuestV2TestJson.refusal("unsupported_capability", 4, body));

        assertNotNull(loader.journal(player));
        assertTrue(loader.choose(null, player, QuestV2TestJson.RUN, QuestV2TestJson.CHOICE));
        assertEquals(commandsBefore + 1, http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS));
        assertTrue(loader.queue().all().isEmpty());
    }

    @Test
    void staleRefreshReleasedBeforeTheCurrentRefreshInstallsCannotAuthorizeAChoice() throws Exception {
        FakeExchange http = new FakeExchange(); RecordingSink sink = new RecordingSink();
        MutableClock clock = new MutableClock(20_000L); UUID player = UUID.randomUUID();
        initial(http);
        QuestV2Loader loader = productionLoader(http, sink, clock, temp.resolve("journal-old-first"),
                player, (pending, status, reason) -> {});
        CompletableFuture<QuestV2Client.Response> oldResponse =
                http.hold(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL);
        CompletableFuture<Boolean> oldRefresh = loader.refresh(null, player);

        loader.logout(player);
        CompletableFuture<QuestV2Client.Response> currentResponse =
                http.hold(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL);
        loader.login(null, player, true);
        loader.confirmHello(null, player,
                com.seggellion.britannia_mod.network.payload.QuestV2HelloPayload.PROTOCOL);
        oldResponse.complete(response(200, journalAtRevision(5, false)));

        assertFalse(oldRefresh.join());
        assertNull(loader.journal(player));
        assertFalse(loader.choose(null, player, QuestV2TestJson.RUN, QuestV2TestJson.CHOICE));
        assertTrue(loader.queue().all().isEmpty());
        assertEquals(0, http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS));

        http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS, 200,
                QuestV2TestJson.requirements(false));
        currentResponse.complete(response(200, journalAtRevision(6, false)));
        assertEquals(6, loader.journal(player).getFirst().revision());
    }

    @Test
    void staleRefreshReleasedAfterTheCurrentRefreshInstallsCannotReplaceIt() throws Exception {
        FakeExchange http = new FakeExchange(); RecordingSink sink = new RecordingSink();
        MutableClock clock = new MutableClock(30_000L); UUID player = UUID.randomUUID();
        initial(http);
        QuestV2Loader loader = productionLoader(http, sink, clock, temp.resolve("journal-current-first"),
                player, (pending, status, reason) -> {});
        CompletableFuture<QuestV2Client.Response> oldResponse =
                http.hold(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL);
        CompletableFuture<Boolean> oldRefresh = loader.refresh(null, player);

        loader.logout(player);
        http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL, 200,
                journalAtRevision(6, false));
        http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS, 200,
                QuestV2TestJson.requirements(false));
        loader.login(null, player, true);
        loader.confirmHello(null, player,
                com.seggellion.britannia_mod.network.payload.QuestV2HelloPayload.PROTOCOL);

        assertEquals(3, http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL),
                "the new epoch refresh is not blocked behind the stale read");
        assertEquals(6, loader.journal(player).getFirst().revision());
        oldResponse.complete(response(200, journalAtRevision(5, false)));
        assertFalse(oldRefresh.join());
        assertEquals(6, loader.journal(player).getFirst().revision());
    }

    @Test
    void failedCurrentEpochRefreshLeavesNoAuthorizingJournal() throws Exception {
        FakeExchange http = new FakeExchange(); RecordingSink sink = new RecordingSink();
        MutableClock clock = new MutableClock(40_000L); UUID player = UUID.randomUUID();
        initial(http);
        QuestV2Loader loader = productionLoader(http, sink, clock, temp.resolve("journal-failed-current"),
                player, (pending, status, reason) -> {});

        loader.logout(player);
        http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL, 500, "{}");
        loader.login(null, player, true);
        loader.confirmHello(null, player,
                com.seggellion.britannia_mod.network.payload.QuestV2HelloPayload.PROTOCOL);
        http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS, 422,
                body -> QuestV2TestJson.refusal("unsupported_capability", 4, body));
        int commandsBefore = http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS);

        assertNull(loader.journal(player));
        assertFalse(loader.choose(null, player, QuestV2TestJson.RUN, QuestV2TestJson.CHOICE));
        assertEquals(commandsBefore, http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS));
        assertTrue(loader.queue().all().isEmpty());
        assertTrue(loader.isV2Player(player));
        assertEquals(QuestV2Feature.Cohort.LISTED, loader.cohort(player));
    }

    @Test
    void failedNewJournalDoesNotDisturbAnOlderDurableCommandRetry() throws Exception {
        FakeExchange http = new FakeExchange(); RecordingSink sink = new RecordingSink();
        MutableClock clock = new MutableClock(50_000L); UUID player = UUID.randomUUID();
        initial(http);
        QuestV2Loader loader = productionLoader(http, sink, clock, temp.resolve("journal-failure-retry"),
                player, (pending, status, reason) -> {});
        CompletableFuture<QuestV2Client.Response> firstAttempt =
                http.hold(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS);
        assertTrue(loader.choose(null, player, QuestV2TestJson.RUN, QuestV2TestJson.CHOICE));
        assertEquals(1, loader.queue().all().size());
        byte[] originalBody = http.bodies.getLast().clone();
        UUID originalIdentity = loader.queue().all().getFirst().replayIdentity();

        loader.logout(player);
        http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL, 500, "{}");
        loader.login(null, player, true);
        loader.confirmHello(null, player,
                com.seggellion.britannia_mod.network.payload.QuestV2HelloPayload.PROTOCOL);
        firstAttempt.complete(response(503, "{}"));
        http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS, 422,
                body -> QuestV2TestJson.refusal("unsupported_capability", 4, body));
        int commandsBeforeRefusal = http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS);
        assertFalse(loader.choose(null, player, QuestV2TestJson.RUN, QuestV2TestJson.CHOICE));
        assertEquals(commandsBeforeRefusal, http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS));
        assertEquals(originalIdentity, loader.queue().all().getFirst().replayIdentity());

        http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL, 500, "{}");
        clock.millis += 300_001L;
        loader.maintain(null, player);
        assertEquals(2, http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS));
        assertArrayEquals(originalBody, http.bodies.getLast());
        assertTrue(loader.queue().all().isEmpty());
        assertNull(loader.journal(player));
        assertTrue(loader.isV2Player(player));
        assertEquals(QuestV2Feature.Cohort.LISTED, loader.cohort(player));
    }

    private static void maintainPastEveryBackoff(QuestV2Loader loader, MutableClock clock, UUID player) {
        for (int tick = 0; tick < 10; tick++) {
            clock.millis += 300_001L;
            loader.maintain(null, player);
        }
    }

    private static String nestedJson(int depth) {
        return "[".repeat(depth) + "0" + "]".repeat(depth);
    }

    private static void assertPendingUnchanged(QuestV2QueueStore.Pending expected,
                                               QuestV2QueueStore.Pending actual) {
        assertEquals(expected.localId(), actual.localId());
        assertEquals(expected.attempts(), actual.attempts());
        assertEquals(expected.nextAttemptEpochMillis(), actual.nextAttemptEpochMillis());
        assertEquals(expected.held(), actual.held());
        assertPendingIdentityAndBody(expected, actual);
    }

    private static void assertPendingIdentityAndBody(QuestV2QueueStore.Pending expected,
                                                     QuestV2QueueStore.Pending actual) {
        assertEquals(expected.replayIdentity(), actual.replayIdentity());
        assertArrayEquals(expected.body(), actual.body());
    }

    @SuppressWarnings("unchecked")
    private static boolean dispatchBlocked(QuestV2Loader loader, UUID localId) throws Exception {
        java.lang.reflect.Field field = QuestV2Loader.class.getDeclaredField("dispatchBlocked");
        field.setAccessible(true);
        return ((Set<UUID>) field.get(loader)).contains(localId);
    }

    @SuppressWarnings("unchecked")
    private static boolean offerSessionExists(QuestV2Loader loader, UUID player) throws Exception {
        var field = QuestV2Loader.class.getDeclaredField("offerSessions");
        field.setAccessible(true);
        return ((Map<UUID, ?>) field.get(loader)).containsKey(player);
    }

    private static Object offerSession(QuestV2Loader loader, UUID player) throws Exception {
        var field = QuestV2Loader.class.getDeclaredField("offerSessions");
        field.setAccessible(true);
        return ((Map<?, ?>) field.get(loader)).get(player);
    }

    private static boolean consumeOfferSession(QuestV2Loader loader, UUID player, Object session) throws Exception {
        var method = QuestV2Loader.class.getDeclaredMethod("consumeOfferSession", UUID.class, session.getClass());
        method.setAccessible(true);
        return (boolean) method.invoke(loader, player, session);
    }

    private static QuestV2AtomicFile.Operations failOnceOperations(String failure) {
        java.util.concurrent.atomic.AtomicBoolean fail = new java.util.concurrent.atomic.AtomicBoolean(true);
        QuestV2AtomicFile.Operations system = QuestV2AtomicFile.systemOperations();
        return new QuestV2AtomicFile.Operations() {
            @Override public QuestV2AtomicFile.DurableChannel open(Path temporary) throws IOException {
                if (!fail.getAndSet(false)) return system.open(temporary);
                return new QuestV2AtomicFile.DurableChannel() {
                    private int writes;
                    @Override public int write(java.nio.ByteBuffer bytes) throws IOException {
                        if (failure.equals("partial") && writes++ > 0) throw new IOException("partial write");
                        int count = failure.equals("partial") ? Math.min(3, bytes.remaining()) : bytes.remaining();
                        bytes.position(bytes.position() + count);
                        return count;
                    }
                    @Override public void force() throws IOException {
                        if (failure.equals("force")) throw new IOException("force failed");
                    }
                    @Override public void close() {}
                };
            }
            @Override public void move(Path temporary, Path file, boolean atomic) throws IOException {
                system.move(temporary, file, atomic);
            }
        };
    }

    @SuppressWarnings("unchecked")
    private static CompletableFuture<Boolean> invokeRequirementsRead(QuestV2Loader loader, UUID player,
                                                                      UUID run) throws Exception {
        var method = QuestV2Loader.class.getDeclaredMethod("readRequirements",
                net.minecraft.server.MinecraftServer.class, UUID.class, UUID.class);
        method.setAccessible(true);
        return (CompletableFuture<Boolean>) method.invoke(loader, null, player, run);
    }

    private static void retryLocalRecovery(QuestV2Loader loader, QuestV2QueueStore.Kind kind) throws Exception {
        var field = QuestV2Loader.class.getDeclaredField("localRecoveries");
        field.setAccessible(true);
        Object recovery = ((Map<?, ?>) field.get(loader)).values().stream().filter(value -> {
            try {
                var pending = value.getClass().getDeclaredMethod("pending"); pending.setAccessible(true);
                return ((QuestV2QueueStore.Pending) pending.invoke(value)).kind() == kind;
            } catch (ReflectiveOperationException failure) { throw new RuntimeException(failure); }
        }).findFirst().orElseThrow();
        var method = QuestV2Loader.class.getDeclaredMethod("retryLocalSave",
                net.minecraft.server.MinecraftServer.class, recovery.getClass());
        method.setAccessible(true);
        method.invoke(loader, null, recovery);
    }

    @SuppressWarnings("unchecked")
    private static void installRequirements(QuestV2Loader loader, UUID player,
                                            QuestV2Models.Requirements value) throws Exception {
        var field = QuestV2Loader.class.getDeclaredField("requirements");
        field.setAccessible(true);
        ((Map<UUID, Map<UUID, QuestV2Models.Requirements>>) field.get(loader))
                .computeIfAbsent(player, ignored -> new java.util.HashMap<>()).put(value.runPublicId(), value);
    }

    private static List<UUID> followupRuns(QuestV2Loader loader, UUID player) throws Exception {
        var field = QuestV2Loader.class.getDeclaredField("followups");
        field.setAccessible(true);
        return ((QuestV2FollowupStore) field.get(loader)).runs(player);
    }

    private static QuestV2QueueStore.Pending retainedAcceptance(QuestV2Loader loader, UUID player) throws Exception {
        return retainedAcceptance(loader, player, 0);
    }

    private static QuestV2QueueStore.Pending retainedAcceptance(QuestV2Loader loader, UUID player,
                                                                 int offerIndex) throws Exception {
        var sessionsField = QuestV2Loader.class.getDeclaredField("offerSessions");
        sessionsField.setAccessible(true);
        Object session = ((Map<?, ?>) sessionsField.get(loader)).get(player);
        assertNotNull(session, "the offer session must survive the failed enqueue");
        var retainedField = session.getClass().getDeclaredField("retainedAcceptances");
        retainedField.setAccessible(true);
        Map<?, ?> retained = (Map<?, ?>) retainedField.get(session);
        assertEquals(1, retained.size());
        return (QuestV2QueueStore.Pending) retained.get(offerIndex);
    }

    private static QuestV2Loader productionLoader(FakeExchange http, RecordingSink sink,
                                                   MutableClock clock, Path durable, UUID player,
                                                   QuestV2Loader.QueueRemovalLogger removalLogger) throws Exception {
        QuestV2Loader loader = new QuestV2Loader(durable, new QuestV2Client(http), sink, clock,
                removalLogger, Set.of(player), QuestV2Feature.ServerState.ENABLED);
        loader.login(null, player, true);
        loader.confirmHello(null, player,
                com.seggellion.britannia_mod.network.payload.QuestV2HelloPayload.PROTOCOL);
        return loader;
    }

    private QuestV2Loader loader(FakeExchange exchange, RecordingSink sink) throws Exception {
        return new QuestV2Loader(temp, new QuestV2Client(exchange), sink);
    }
    private static QuestV2Loader productionOfferSession(FakeExchange http, RecordingSink sink, UUID player,
                                                        Path durable) throws Exception {
        QuestV2Loader loader = new QuestV2Loader(durable, new QuestV2Client(http), sink, Clock.systemUTC(),
                (pending, status, reason) -> {}, Set.of(player), QuestV2Feature.ServerState.ENABLED);
        initial(http);
        loader.login(null, player, true);
        loader.confirmHello(null, player,
                com.seggellion.britannia_mod.network.payload.QuestV2HelloPayload.PROTOCOL);
        http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_OFFERS, 200, QuestV2TestJson.offers());
        assertTrue(loader.interact(null, player, UUID.randomUUID(), () -> true));
        assertEquals(1, sink.offerTokens.size());
        return loader;
    }
    private static void initial(FakeExchange http) {
        http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL, 200, QuestV2TestJson.journal(null, false));
        http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS, 200, QuestV2TestJson.requirements(false));
    }

    private static QuestV2Client.Response response(int status, String body) {
        return new QuestV2Client.Response(status, body.getBytes(StandardCharsets.UTF_8), null);
    }

    private static String journalAtRevision(int revision, boolean locked) {
        JsonObject journal = JsonParser.parseString(QuestV2TestJson.journal(null, locked)).getAsJsonObject();
        journal.getAsJsonArray("runs").get(0).getAsJsonObject()
                .getAsJsonObject("run").addProperty("revision", revision);
        return journal.toString();
    }

    private static String journalPage(String cursor, int runCount) {
        JsonObject page = JsonParser.parseString(QuestV2TestJson.journal(cursor, false)).getAsJsonObject();
        JsonObject prototype = page.getAsJsonArray("runs").get(0).getAsJsonObject();
        JsonArray runs = new JsonArray();
        for (int index = 0; index < runCount; index++) runs.add(prototype.deepCopy());
        page.add("runs", runs);
        return page.toString();
    }

    private static JsonObject fixture(String name) throws Exception {
        var url = QuestV2LoaderTest.class.getClassLoader()
                .getResource("quest_platform_contract/v2-r2/" + name);
        assertNotNull(url);
        return JsonParser.parseString(Files.readString(Path.of(url.toURI()), StandardCharsets.UTF_8)).getAsJsonObject();
    }

    private static UUID firstGiverPublicId(String query) {
        String value = query.substring(query.indexOf("giver_public_id=") + "giver_public_id=".length());
        int separator = value.indexOf('&');
        return UUID.fromString(separator < 0 ? value : value.substring(0, separator));
    }

    private static final class FakeExchange implements QuestV2Client.Exchange {
        private final Map<RailsApiUrlResolver.Endpoint, ArrayDeque<Function<byte[], CompletableFuture<QuestV2Client.Response>>>> answers =
                new EnumMap<>(RailsApiUrlResolver.Endpoint.class);
        private final Map<RailsApiUrlResolver.Endpoint, Integer> calls = new EnumMap<>(RailsApiUrlResolver.Endpoint.class);
        final List<byte[]> bodies = new ArrayList<>();
        final List<Map<String, String>> queries = new ArrayList<>();
        void answer(RailsApiUrlResolver.Endpoint endpoint, int status, String body) {
            answer(endpoint, status, ignored -> body);
        }
        void answer(RailsApiUrlResolver.Endpoint endpoint, QuestV2Client.Response response) {
            answers.computeIfAbsent(endpoint, ignored -> new ArrayDeque<>()).add(request ->
                    CompletableFuture.completedFuture(response));
        }
        void answer(RailsApiUrlResolver.Endpoint endpoint, int status, Function<byte[], String> body) {
            answers.computeIfAbsent(endpoint, ignored -> new ArrayDeque<>()).add(request -> CompletableFuture.completedFuture(
                    new QuestV2Client.Response(status, body.apply(request).getBytes(StandardCharsets.UTF_8), null)));
        }
        CompletableFuture<QuestV2Client.Response> hold(RailsApiUrlResolver.Endpoint endpoint) {
            CompletableFuture<QuestV2Client.Response> held = new CompletableFuture<>();
            answers.computeIfAbsent(endpoint, ignored -> new ArrayDeque<>()).add(request -> held); return held;
        }
        void failTransport(RailsApiUrlResolver.Endpoint endpoint) {
            answers.computeIfAbsent(endpoint, ignored -> new ArrayDeque<>()).add(request ->
                    CompletableFuture.failedFuture(new IOException("transport failure")));
        }
        int calls(RailsApiUrlResolver.Endpoint endpoint) { return calls.getOrDefault(endpoint, 0); }
        @Override public CompletableFuture<QuestV2Client.Response> exchange(net.minecraft.server.MinecraftServer server,
                RailsApiUrlResolver.Endpoint endpoint, Map<String, String> query, byte[] body) {
            calls.merge(endpoint, 1, Integer::sum); if (body != null) bodies.add(body.clone());
            queries.add(Map.copyOf(query));
            ArrayDeque<Function<byte[], CompletableFuture<QuestV2Client.Response>>> queue = answers.get(endpoint);
            if (queue == null || queue.isEmpty()) fail("unexpected HTTP call " + endpoint);
            return queue.removeFirst().apply(body);
        }
    }

    private static final class RecordingSink implements QuestV2Loader.ClientSink {
        final List<String> journals = new ArrayList<>(), notices = new ArrayList<>(), messages = new ArrayList<>();
        final List<UUID> journalPlayers = new ArrayList<>(), modePlayers = new ArrayList<>();
        final List<UUID> helloPlayers = new ArrayList<>(), offerTokens = new ArrayList<>();
        final List<Integer> offerCounts = new ArrayList<>();
        final List<Boolean> suspendedModes = new ArrayList<>();
        boolean deliverNotices = true;
        @Override public void v2Mode(UUID playerUuid) { modePlayers.add(playerUuid); }
        @Override public void mode(UUID playerUuid, boolean suspended) { suspendedModes.add(suspended); if (!suspended) v2Mode(playerUuid); }
        @Override public void hello(UUID playerUuid, int protocol) { helloPlayers.add(playerUuid); }
        @Override public void offers(UUID playerUuid, UUID token, int count) { offerTokens.add(token); offerCounts.add(count); }
        @Override public void journal(UUID playerUuid, byte[] projection) { journalPlayers.add(playerUuid); journals.add(new String(projection, StandardCharsets.UTF_8)); }
        @Override public boolean terminalNotice(UUID playerUuid, byte[] notice) {
            if (!deliverNotices) return false;
            notices.add(new String(notice, StandardCharsets.UTF_8)); return true;
        }
        @Override public void message(UUID playerUuid, String message) { messages.add(message); }
    }

    private static final class MutableClock extends Clock {
        private long millis;
        private MutableClock(long millis) { this.millis = millis; }
        @Override public ZoneId getZone() { return ZoneId.of("UTC"); }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return Instant.ofEpochMilli(millis); }
        @Override public long millis() { return millis; }
    }
}
