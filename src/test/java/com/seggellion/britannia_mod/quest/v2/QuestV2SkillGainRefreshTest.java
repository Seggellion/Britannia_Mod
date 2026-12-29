package com.seggellion.britannia_mod.quest.v2;

import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.seggellion.britannia_mod.server.http.RailsApiUrlResolver;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayDeque;
import java.util.EnumMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class QuestV2SkillGainRefreshTest {
    @TempDir Path temp;

    @Test
    void thresholdGainSchedulesOnlyAfterTheRailsSweepDelay() throws Exception {
        Fixture fixture = fixture("threshold", skillRequirements(false));

        assertTrue(fixture.loader.skillGainPersisted(
                fixture.player, "FARMING", 5.0f, fixture.loader.loginEpoch(fixture.player)));
        assertEquals(1, fixture.loader.pendingSkillGainRefreshes(fixture.player));

        fixture.clock.millis += QuestV2Loader.SKILL_GAIN_REFRESH_DELAY_MILLIS - 1;
        fixture.loader.maintain(null, fixture.player);
        assertEquals(1, fixture.http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL));

        fixture.answerRefresh(skillRequirements(true), true);
        fixture.clock.millis++;
        fixture.loader.maintain(null, fixture.player);
        assertEquals(2, fixture.http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL));
        assertEquals(0, fixture.loader.pendingSkillGainRefreshes(fixture.player));
    }

    @Test
    void subThresholdOtherSkillAndCompleteObjectiveScheduleNothing() throws Exception {
        Fixture open = fixture("negative-open", skillRequirements(false));
        UUID epoch = open.loader.loginEpoch(open.player);

        assertFalse(open.loader.skillGainPersisted(open.player, "farming", 4.9f, epoch));
        assertFalse(open.loader.skillGainPersisted(open.player, "mining", 99.0f, epoch));
        assertEquals(0, open.loader.pendingSkillGainRefreshes(open.player));
        open.clock.millis += QuestV2Loader.SKILL_GAIN_REFRESH_DELAY_MILLIS * 2;
        open.loader.maintain(null, open.player);
        assertEquals(1, open.http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL));

        Fixture complete = fixture("negative-complete", skillRequirements(true));
        assertFalse(complete.loader.skillGainPersisted(complete.player, "farming", 5.0f,
                complete.loader.loginEpoch(complete.player)));
        complete.clock.millis += QuestV2Loader.SKILL_GAIN_REFRESH_DELAY_MILLIS * 2;
        complete.loader.maintain(null, complete.player);
        assertEquals(1, complete.http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL));
    }

    @Test
    void staleRequirementsStopAtTheNamedRetryBound() throws Exception {
        Fixture fixture = fixture("bounded", skillRequirements(false));
        assertTrue(fixture.loader.skillGainPersisted(
                fixture.player, "farming", 5.0f, fixture.loader.loginEpoch(fixture.player)));

        for (int attempt = 0; attempt < QuestV2Loader.SKILL_GAIN_REFRESH_MAX_ATTEMPTS; attempt++) {
            fixture.answerRefresh(skillRequirements(false), false);
            fixture.clock.millis += QuestV2Loader.SKILL_GAIN_REFRESH_DELAY_MILLIS;
            fixture.loader.maintain(null, fixture.player);
        }
        assertEquals(0, fixture.loader.pendingSkillGainRefreshes(fixture.player));
        int readsAtBound = fixture.http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL);

        fixture.clock.millis += QuestV2Loader.SKILL_GAIN_REFRESH_DELAY_MILLIS * 10;
        fixture.loader.maintain(null, fixture.player);
        assertEquals(1 + QuestV2Loader.SKILL_GAIN_REFRESH_MAX_ATTEMPTS, readsAtBound);
        assertEquals(readsAtBound, fixture.http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL));
    }

    @Test
    void skillScheduleDoesNotMoveOrRemovePendingOrdinaryRecovery() throws Exception {
        Fixture fixture = fixture("independent-deadlines", skillRequirements(false));
        fixture.http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL, 503, "{}");
        assertFalse(fixture.loader.refresh(null, fixture.player).join());
        long ordinaryRecoveryAt = fixture.clock.millis + 10_000L;
        assertEquals(ordinaryRecoveryAt, fixture.loader.pendingJournalRecoveryAt(fixture.player));

        assertTrue(fixture.loader.skillGainPersisted(
                fixture.player, "farming", 5.0f, fixture.loader.loginEpoch(fixture.player)));
        assertEquals(ordinaryRecoveryAt, fixture.loader.pendingJournalRecoveryAt(fixture.player));

        fixture.answerRefresh(skillRequirements(false), false);
        fixture.clock.millis += QuestV2Loader.SKILL_GAIN_REFRESH_DELAY_MILLIS;
        fixture.loader.maintain(null, fixture.player);

        assertEquals(ordinaryRecoveryAt, fixture.loader.pendingJournalRecoveryAt(fixture.player));
        assertEquals(3, fixture.http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL));
    }

    @Test
    void skillRequirementsFailureDoesNotPostponePendingOrdinaryRecovery() throws Exception {
        Fixture fixture = fixture("requirements-failure-overlap", skillRequirements(false));
        fixture.http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL, 503, "{}");
        assertFalse(fixture.loader.refresh(null, fixture.player).join());
        long ordinaryRecoveryAt = fixture.clock.millis + 10_000L;
        assertEquals(ordinaryRecoveryAt, fixture.loader.pendingJournalRecoveryAt(fixture.player));

        assertTrue(fixture.loader.skillGainPersisted(
                fixture.player, "farming", 5.0f, fixture.loader.loginEpoch(fixture.player)));
        fixture.http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL, journal(false));
        fixture.http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS, 503, "{}");
        fixture.clock.millis += QuestV2Loader.SKILL_GAIN_REFRESH_DELAY_MILLIS;
        fixture.loader.maintain(null, fixture.player);

        assertEquals(ordinaryRecoveryAt, fixture.loader.pendingJournalRecoveryAt(fixture.player));
        assertEquals(3, fixture.http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL));
        assertEquals(2, fixture.http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS));
    }

    @Test
    void exhaustingSkillRetriesLeavesOrdinaryRecoveryToRunAfterEndpointRecovers() throws Exception {
        Fixture fixture = fixture("exhaustion-overlap", skillRequirements(false));
        fixture.http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL, 503, "{}");
        assertFalse(fixture.loader.refresh(null, fixture.player).join());
        long ordinaryRecoveryAt = fixture.clock.millis + 10_000L;
        assertTrue(fixture.loader.skillGainPersisted(
                fixture.player, "farming", 5.0f, fixture.loader.loginEpoch(fixture.player)));

        for (int attempt = 0; attempt < QuestV2Loader.SKILL_GAIN_REFRESH_MAX_ATTEMPTS; attempt++) {
            fixture.http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL, 503, "{}");
            fixture.clock.millis += QuestV2Loader.SKILL_GAIN_REFRESH_DELAY_MILLIS;
            fixture.loader.maintain(null, fixture.player);
        }

        assertEquals(0, fixture.loader.pendingSkillGainRefreshes(fixture.player));
        assertEquals(ordinaryRecoveryAt, fixture.loader.pendingJournalRecoveryAt(fixture.player));

        fixture.answerRefresh(skillRequirements(true), true);
        fixture.clock.millis = ordinaryRecoveryAt;
        fixture.loader.maintain(null, fixture.player);

        assertNull(fixture.loader.pendingJournalRecoveryAt(fixture.player));
        assertTrue(fixture.loader.journal(fixture.player).get(0).currentPosition()
                .objectiveGroups().get(0).objectives().get(0).complete());
        assertEquals(2 + QuestV2Loader.SKILL_GAIN_REFRESH_MAX_ATTEMPTS + 1,
                fixture.http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL));
    }

    @Test
    void successfulSkillAndOrdinaryRefreshesBothRunWhenTheirSchedulesOverlap() throws Exception {
        Fixture fixture = fixture("successful-overlap", skillRequirements(false));
        fixture.http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL, 503, "{}");
        assertFalse(fixture.loader.refresh(null, fixture.player).join());
        long ordinaryRecoveryAt = fixture.clock.millis + 10_000L;
        assertTrue(fixture.loader.skillGainPersisted(
                fixture.player, "farming", 5.0f, fixture.loader.loginEpoch(fixture.player)));

        fixture.answerRefresh(skillRequirements(true), true);
        fixture.clock.millis += QuestV2Loader.SKILL_GAIN_REFRESH_DELAY_MILLIS;
        fixture.loader.maintain(null, fixture.player);
        assertEquals(ordinaryRecoveryAt, fixture.loader.pendingJournalRecoveryAt(fixture.player));
        assertEquals(0, fixture.loader.pendingSkillGainRefreshes(fixture.player));

        fixture.answerRefresh(skillRequirements(true), true);
        fixture.clock.millis = ordinaryRecoveryAt;
        fixture.loader.maintain(null, fixture.player);

        assertNull(fixture.loader.pendingJournalRecoveryAt(fixture.player));
        assertEquals(4, fixture.http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL));
    }

    @Test
    void completeRequirementsCannotRetireAnIncompleteInstalledJournal() throws Exception {
        Fixture fixture = fixture("journal-requirements-race", skillRequirements(false));
        assertTrue(fixture.loader.skillGainPersisted(
                fixture.player, "farming", 5.0f, fixture.loader.loginEpoch(fixture.player)));

        fixture.answerRefresh(skillRequirements(true), false);
        fixture.clock.millis += QuestV2Loader.SKILL_GAIN_REFRESH_DELAY_MILLIS;
        fixture.loader.maintain(null, fixture.player);

        QuestV2Models.Projection installed = fixture.loader.journal(fixture.player).get(0);
        assertEquals(4, installed.revision());
        assertFalse(installed.currentPosition()
                .objectiveGroups().get(0).objectives().get(0).complete());
        QuestV2Models.Requirements newer = fixture.loader.requirements(fixture.player, installed.runPublicId());
        assertEquals(5, newer.revision());
        assertTrue(newer.objectives().get(0).complete());
        assertEquals(1, fixture.loader.pendingSkillGainRefreshes(fixture.player));

        fixture.answerRefresh(skillRequirements(true), true);
        fixture.clock.millis += QuestV2Loader.SKILL_GAIN_REFRESH_DELAY_MILLIS;
        fixture.loader.maintain(null, fixture.player);

        assertTrue(fixture.loader.journal(fixture.player).get(0).currentPosition()
                .objectiveGroups().get(0).objectives().get(0).complete());
        assertEquals(0, fixture.loader.pendingSkillGainRefreshes(fixture.player));
        assertEquals(3, fixture.http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL));
    }

    @Test
    void overlappingGainRestartsDelayAndRetryBudget() throws Exception {
        Fixture fixture = fixture("overlapping", skillRequirements(false));
        UUID epoch = fixture.loader.loginEpoch(fixture.player);
        assertTrue(fixture.loader.skillGainPersisted(fixture.player, "farming", 5.0f, epoch));

        for (int attempt = 1; attempt < QuestV2Loader.SKILL_GAIN_REFRESH_MAX_ATTEMPTS; attempt++) {
            fixture.answerRefresh(skillRequirements(false), false);
            fixture.clock.millis += QuestV2Loader.SKILL_GAIN_REFRESH_DELAY_MILLIS;
            fixture.loader.maintain(null, fixture.player);
        }

        fixture.clock.millis += QuestV2Loader.SKILL_GAIN_REFRESH_DELAY_MILLIS - 1;
        assertTrue(fixture.loader.skillGainPersisted(fixture.player, "farming", 6.0f, epoch));

        int readsBeforeReplacementDelay = fixture.http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL);
        fixture.clock.millis++;
        fixture.loader.maintain(null, fixture.player);
        assertEquals(1, fixture.loader.pendingSkillGainRefreshes(fixture.player));
        assertEquals(readsBeforeReplacementDelay,
                fixture.http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL));

        for (int attempt = 0; attempt < QuestV2Loader.SKILL_GAIN_REFRESH_MAX_ATTEMPTS; attempt++) {
            fixture.answerRefresh(skillRequirements(false), false);
            fixture.clock.millis += QuestV2Loader.SKILL_GAIN_REFRESH_DELAY_MILLIS;
            fixture.loader.maintain(null, fixture.player);
        }

        assertEquals(0, fixture.loader.pendingSkillGainRefreshes(fixture.player));
        assertEquals(QuestV2Loader.SKILL_GAIN_REFRESH_MAX_ATTEMPTS * 2,
                fixture.http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL));
    }

    @Test
    void disappearingRunRetiresRefreshDespiteStaleRequirements() throws Exception {
        Fixture fixture = fixture("disappearing", skillRequirements(false));
        assertTrue(fixture.loader.skillGainPersisted(
                fixture.player, "farming", 5.0f, fixture.loader.loginEpoch(fixture.player)));

        fixture.http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL, QuestV2TestJson.emptyJournal());
        fixture.clock.millis += QuestV2Loader.SKILL_GAIN_REFRESH_DELAY_MILLIS;
        fixture.loader.maintain(null, fixture.player);

        assertEquals(0, fixture.loader.pendingSkillGainRefreshes(fixture.player));
        assertEquals(2, fixture.http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL));
        assertEquals(1, fixture.http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS));

        fixture.clock.millis += QuestV2Loader.SKILL_GAIN_REFRESH_DELAY_MILLIS * 10;
        fixture.loader.maintain(null, fixture.player);
        assertEquals(2, fixture.http.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL));
    }

    @Test
    void absentDisabledAndReplacementSessionsCannotSchedule() throws Exception {
        FakeExchange absentHttp = new FakeExchange();
        MutableClock absentClock = new MutableClock(1_000L);
        UUID absentPlayer = UUID.randomUUID();
        QuestV2Loader absent = new QuestV2Loader(temp.resolve("absent"), new QuestV2Client(absentHttp),
                new Sink(), absentClock, (pending, status, reason) -> {}, Set.of(absentPlayer),
                QuestV2Feature.ServerState.ENABLED);
        assertFalse(absent.skillGainPersisted(absentPlayer, "farming", 5.0f, null));

        FakeExchange disabledHttp = new FakeExchange();
        MutableClock disabledClock = new MutableClock(1_000L);
        UUID disabledPlayer = UUID.randomUUID();
        QuestV2Loader disabled = new QuestV2Loader(temp.resolve("disabled"), new QuestV2Client(disabledHttp),
                new Sink(), disabledClock, (pending, status, reason) -> {}, Set.of(disabledPlayer),
                QuestV2Feature.ServerState.SUSPENDED);
        disabled.login(null, disabledPlayer, true);
        disabled.confirmHello(null, disabledPlayer,
                com.seggellion.britannia_mod.network.payload.QuestV2HelloPayload.PROTOCOL);
        assertFalse(disabled.skillGainPersisted(disabledPlayer, "farming", 5.0f,
                disabled.loginEpoch(disabledPlayer)));

        Fixture replacement = fixture("replacement", skillRequirements(false));
        UUID oldEpoch = replacement.loader.loginEpoch(replacement.player);
        replacement.answerInitial(skillRequirements(false));
        replacement.loader.login(null, replacement.player, true);
        replacement.loader.confirmHello(null, replacement.player,
                com.seggellion.britannia_mod.network.payload.QuestV2HelloPayload.PROTOCOL);
        assertFalse(replacement.loader.skillGainPersisted(replacement.player, "farming", 5.0f, oldEpoch));
    }

    private Fixture fixture(String name, String initialRequirements) throws Exception {
        FakeExchange http = new FakeExchange();
        MutableClock clock = new MutableClock(1_000L);
        UUID player = UUID.randomUUID();
        QuestV2Loader loader = new QuestV2Loader(temp.resolve(name), new QuestV2Client(http), new Sink(), clock,
                (pending, status, reason) -> {}, Set.of(player), QuestV2Feature.ServerState.ENABLED);
        Fixture fixture = new Fixture(player, loader, http, clock);
        fixture.answerInitial(initialRequirements);
        loader.login(null, player, true);
        loader.confirmHello(null, player,
                com.seggellion.britannia_mod.network.payload.QuestV2HelloPayload.PROTOCOL);
        return fixture;
    }

    private static String skillRequirements(boolean complete) {
        JsonObject root = JsonParser.parseString(QuestV2TestJson.requirements(false)).getAsJsonObject();
        root.addProperty("run_revision", complete ? 5 : 4);
        JsonObject objective = root.getAsJsonArray("objectives").get(0).getAsJsonObject();
        objective.addProperty("objective_type", "skill_attainment");
        objective.addProperty("reference_type", "skill");
        objective.addProperty("reference_key", "farming");
        objective.addProperty("quantity", 5);
        objective.addProperty("comparator", "at_least");
        objective.addProperty("progress_policy", "current_possession");
        objective.add("activation_public_id", JsonNull.INSTANCE);
        objective.addProperty("complete", complete);
        objective.remove("recipient_key");
        return root.toString();
    }

    private static String journal(boolean complete) {
        JsonObject root = JsonParser.parseString(QuestV2TestJson.journal(null, !complete)).getAsJsonObject();
        JsonObject projection = root.getAsJsonArray("runs").get(0).getAsJsonObject();
        projection.getAsJsonObject("run").addProperty("revision", complete ? 5 : 4);
        JsonObject objective = projection.getAsJsonObject("current_position").getAsJsonArray("objective_groups")
                .get(0).getAsJsonObject().getAsJsonArray("objectives").get(0).getAsJsonObject();
        objective.addProperty("progress", complete ? 5 : 0);
        objective.addProperty("target", 5);
        objective.addProperty("complete", complete);
        return root.toString();
    }

    private record Fixture(UUID player, QuestV2Loader loader, FakeExchange http, MutableClock clock) {
        void answerInitial(String requirements) {
            http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL, journal(false));
            http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS, requirements);
        }

        void answerRefresh(String requirements, boolean completeJournal) {
            http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL, journal(completeJournal));
            http.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS, requirements);
        }
    }

    private static final class FakeExchange implements QuestV2Client.Exchange {
        private final Map<RailsApiUrlResolver.Endpoint, ArrayDeque<QuestV2Client.Response>> answers =
                new EnumMap<>(RailsApiUrlResolver.Endpoint.class);
        private final Map<RailsApiUrlResolver.Endpoint, Integer> calls =
                new EnumMap<>(RailsApiUrlResolver.Endpoint.class);

        void answer(RailsApiUrlResolver.Endpoint endpoint, String body) {
            answer(endpoint, 200, body);
        }

        void answer(RailsApiUrlResolver.Endpoint endpoint, int status, String body) {
            answers.computeIfAbsent(endpoint, ignored -> new ArrayDeque<>()).add(new QuestV2Client.Response(
                    status, body.getBytes(StandardCharsets.UTF_8), null));
        }

        int calls(RailsApiUrlResolver.Endpoint endpoint) {
            return calls.getOrDefault(endpoint, 0);
        }

        @Override
        public CompletableFuture<QuestV2Client.Response> exchange(net.minecraft.server.MinecraftServer server,
                RailsApiUrlResolver.Endpoint endpoint, Map<String, String> query, byte[] body) {
            calls.merge(endpoint, 1, Integer::sum);
            ArrayDeque<QuestV2Client.Response> queued = answers.get(endpoint);
            if (queued == null || queued.isEmpty()) {
                return CompletableFuture.failedFuture(new AssertionError("unexpected HTTP call " + endpoint));
            }
            return CompletableFuture.completedFuture(queued.removeFirst());
        }
    }

    private static final class Sink implements QuestV2Loader.ClientSink {
        @Override public void journal(UUID playerUuid, byte[] allowlistedProjection) {}
        @Override public boolean terminalNotice(UUID playerUuid, byte[] fiveFieldNotice) { return true; }
        @Override public void message(UUID playerUuid, String message) {}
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
