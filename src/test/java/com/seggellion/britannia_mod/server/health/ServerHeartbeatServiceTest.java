package com.seggellion.britannia_mod.server.health;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.seggellion.britannia_mod.quest.authority.QuestAuthorityAttestationService;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Scheduling, single-flight, backoff and lifecycle, driven by a controlled monotonic clock and
 * manually completed futures. Nothing here sleeps or waits for real time.
 */
class ServerHeartbeatServiceTest {
    private static final long SECOND = TimeUnit.SECONDS.toNanos(1);
    private static final ServerHeartbeatPayload.RuntimeIdentity IDENTITY =
        new ServerHeartbeatPayload.RuntimeIdentity("0.1.8c", "0123456789ab", "1.21.1", "21.1.72");

    private final AtomicLong clock = new AtomicLong(1_000 * SECOND);
    private final AtomicLong jitter = new AtomicLong(0);
    private final AtomicInteger players = new AtomicInteger(0);
    private final List<byte[]> sent = new ArrayList<>();
    private final List<CompletableFuture<ServerHeartbeatClient.Result>> pending = new ArrayList<>();

    private ServerHeartbeatService service() {
        return new ServerHeartbeatService("Britannia", body -> {
            sent.add(body);
            CompletableFuture<ServerHeartbeatClient.Result> future = new CompletableFuture<>();
            pending.add(future);
            return future;
        }, clock::get, jitter::get, uptime -> new ServerHeartbeatPayload.Sample(players.get(), 20, uptime), IDENTITY);
    }

    @Test
    void theFirstTickAfterStartReportsImmediately() {
        ServerHeartbeatService service = service();

        service.onTick();

        assertEquals(1, sent.size());
        JsonObject body = json(sent.getFirst());
        assertEquals(0, body.get("player_count").getAsInt(), "zero players is a reported value");
        assertEquals(20, body.get("max_players").getAsInt());
        assertEquals(0, body.get("uptime_seconds").getAsLong());
    }

    @Test
    void productionBridgeFeedsTheRequestAndInconsistencyReplaysRetainedEnvelopeOnce() {
        byte[] retainedEnvelope = "retained-envelope-bytes".getBytes(StandardCharsets.US_ASCII);
        List<byte[]> replays = new ArrayList<>();
        var heartbeat = new QuestAuthorityAttestationService.Heartbeat(
            "11111111-2222-4333-8444-555555555555", 12L, "attested", "b".repeat(64));
        ServerHeartbeatService.AttestationBridge bridge = new ServerHeartbeatService.AttestationBridge() {
            @Override public Optional<QuestAuthorityAttestationService.Heartbeat> heartbeat() {
                return Optional.of(heartbeat);
            }

            @Override public void accepted(boolean consistent, Long latestSequence) {
                if (!consistent && Long.valueOf(12L).equals(latestSequence)) {
                    replays.add(retainedEnvelope.clone());
                }
            }
        };
        ServerHeartbeatService service = new ServerHeartbeatService("Britannia", body -> {
            sent.add(body);
            return CompletableFuture.completedFuture(new ServerHeartbeatClient.Accepted(false, false, 12L));
        }, clock::get, jitter::get, uptime -> new ServerHeartbeatPayload.Sample(0, 20, uptime), IDENTITY, bridge);

        service.onTick();

        JsonObject body = json(sent.getFirst());
        assertEquals(heartbeat.sessionId(), body.get("attestation_session_id").getAsString());
        assertEquals(heartbeat.sequence(), body.get("attestation_sequence").getAsLong());
        assertEquals(heartbeat.status(), body.get("attestation_status").getAsString());
        assertEquals(heartbeat.contentDigest(), body.get("attestation_content_digest").getAsString());
        assertEquals(1, replays.size());
        assertTrue(java.util.Arrays.equals(retainedEnvelope, replays.getFirst()));
    }

    @Test
    void cadenceFollowsElapsedTimeNotTickCount() {
        ServerHeartbeatService service = service();
        service.onTick();
        accept(0);

        // Thousands of ticks with no elapsed time send nothing...
        for (int tick = 0; tick < 5_000; tick++) service.onTick();
        assertEquals(1, sent.size());

        // ...59.999 s later still nothing, at exactly 60 s one report, however few ticks ran.
        advance(60 * SECOND - 1);
        service.onTick();
        assertEquals(1, sent.size());
        advance(1);
        service.onTick();
        assertEquals(2, sent.size());

        // A server at 1 TPS (one tick per elapsed second) still reports every 60 s.
        accept(1);
        for (int second = 0; second < 60; second++) {
            advance(SECOND);
            service.onTick();
        }
        assertEquals(3, sent.size());
    }

    @Test
    void noTicksMeansNoReports_soAStalledGameThreadGoesStale() {
        ServerHeartbeatService service = service();
        service.onTick();
        accept(0);

        advance(10 * 60 * SECOND); // ten minutes pass with the game thread stalled: no onTick at all

        assertEquals(1, sent.size());
        service.onTick(); // the loop recovers: exactly one fresh report, not a backlog of ten
        assertEquals(2, sent.size());
    }

    @Test
    void atMostOneRequestIsInFlightAndNothingIsQueued() {
        ServerHeartbeatService service = service();
        service.onTick();

        advance(10 * 60 * SECOND);
        for (int tick = 0; tick < 100; tick++) service.onTick();

        assertEquals(1, sent.size(), "a slow request blocks new attempts instead of queueing samples");
        assertTrue(service.isInFlight());
    }

    @Test
    void eachAttemptCapturesFreshStateAtItsOwnTick() {
        ServerHeartbeatService service = service();
        players.set(3);
        service.onTick();
        players.set(7); // changes while the first request is in flight are not sent late
        accept(0);

        advance(60 * SECOND);
        players.set(9);
        service.onTick();

        assertEquals(3, json(sent.get(0)).get("player_count").getAsInt());
        assertEquals(9, json(sent.get(1)).get("player_count").getAsInt());
        assertEquals(60, json(sent.get(1)).get("uptime_seconds").getAsLong(), "monotonic uptime since start");
    }

    @Test
    void delaysAre60sAfterSuccessTransientOrReplay() {
        assertEquals(60 * SECOND, delayAfter(new ServerHeartbeatClient.Accepted(false)));
        assertEquals(60 * SECOND, delayAfter(new ServerHeartbeatClient.Accepted(true)));
        assertEquals(60 * SECOND, delayAfter(new ServerHeartbeatClient.Transient("connect_timeout")));
        assertEquals(60 * SECOND, delayAfter(new ServerHeartbeatClient.Transient("server_error_503")));
        assertEquals(60 * SECOND, delayAfter(new ServerHeartbeatClient.Replayed()));
    }

    @Test
    void delaysAre120sMinimumAfterRateLimitAndHonourALongerRetryAfter() {
        assertEquals(120 * SECOND, delayAfter(new ServerHeartbeatClient.RateLimited(OptionalLong.empty())));
        assertEquals(120 * SECOND, delayAfter(new ServerHeartbeatClient.RateLimited(OptionalLong.of(30))));
        assertEquals(400 * SECOND, delayAfter(new ServerHeartbeatClient.RateLimited(OptionalLong.of(400))));
    }

    @Test
    void delaysAre300sAfterAuthenticationServerKeyOrPayloadRejection() {
        for (ServerHeartbeatClient.Kind kind : ServerHeartbeatClient.Kind.values()) {
            assertEquals(300 * SECOND, delayAfter(new ServerHeartbeatClient.Rejected(kind, "x")), kind.name());
        }
    }

    @Test
    void aSuccessAfterBackoffRestoresTheNormalCadence() {
        ServerHeartbeatService service = service();
        service.onTick();
        pending.getLast().complete(new ServerHeartbeatClient.Rejected(ServerHeartbeatClient.Kind.AUTHENTICATION, "authentication_rejected"));

        advance(299 * SECOND);
        service.onTick();
        assertEquals(1, sent.size());
        advance(SECOND);
        service.onTick();
        assertEquals(2, sent.size());

        accept(1);
        advance(60 * SECOND);
        service.onTick();
        assertEquals(3, sent.size());
    }

    @Test
    void jitterIsBoundedToThreeSecondsAndNeverShortensTheInterval() {
        ServerHeartbeatService service = service();
        jitter.set(Long.MAX_VALUE); // a misbehaving source is clamped
        service.onTick();
        accept(0);
        assertEquals(63 * SECOND, service.nanosUntilNextAttemptForTest());

        jitter.set(-5 * SECOND);
        advance(63 * SECOND);
        service.onTick();
        accept(1);
        assertEquals(60 * SECOND, service.nanosUntilNextAttemptForTest());
    }

    @Test
    void anExecutorRejectionOrThrowingSenderReleasesTheGuardAndCountsAsAMissedReport() {
        AtomicInteger calls = new AtomicInteger();
        ServerHeartbeatService service = new ServerHeartbeatService("Britannia", body -> {
            if (calls.incrementAndGet() == 1) {
                return CompletableFuture.completedFuture(new ServerHeartbeatClient.Transient("executor_saturated"));
            }
            throw new IllegalStateException("boom");
        }, clock::get, jitter::get, uptime -> new ServerHeartbeatPayload.Sample(0, 20, uptime), IDENTITY);

        service.onTick();
        assertFalse(service.isInFlight());
        assertEquals(new ServerHeartbeatClient.Transient("executor_saturated"), service.lastResultForTest());

        advance(60 * SECOND);
        service.onTick();
        assertFalse(service.isInFlight());
        assertEquals(new ServerHeartbeatClient.Transient("send_failed"), service.lastResultForTest());
    }

    @Test
    void aFailedFutureIsTreatedAsATransientMiss() {
        ServerHeartbeatService service = service();
        service.onTick();
        pending.getLast().completeExceptionally(new RuntimeException("network"));

        assertFalse(service.isInFlight());
        assertEquals(new ServerHeartbeatClient.Transient("transport_error"), service.lastResultForTest());
    }

    @Test
    void stopIgnoresLateAnswersAndNeverSendsAgain() {
        ServerHeartbeatService service = service();
        service.onTick();
        CompletableFuture<ServerHeartbeatClient.Result> inFlight = pending.getLast();

        service.close();
        inFlight.complete(new ServerHeartbeatClient.Accepted(false));
        advance(10 * 60 * SECOND);
        service.onTick();

        assertTrue(service.isStopped());
        assertEquals(1, sent.size(), "no shutdown report and no report after stop");
        assertEquals(null, service.lastResultForTest(), "the late answer did not mutate the stopped instance");
        assertTrue(inFlight.isDone());
    }

    @Test
    void twoServersKeepIndependentScheduleAndState() {
        ServerHeartbeatService first = service();
        List<byte[]> otherSent = new ArrayList<>();
        ServerHeartbeatService second = new ServerHeartbeatService("Atrevion", body -> {
            otherSent.add(body);
            return CompletableFuture.completedFuture(new ServerHeartbeatClient.RateLimited(OptionalLong.empty()));
        }, clock::get, jitter::get, uptime -> new ServerHeartbeatPayload.Sample(5, 10, uptime), IDENTITY);

        first.onTick();
        second.onTick();
        accept(0);

        advance(60 * SECOND);
        first.onTick();
        second.onTick();

        assertEquals(2, sent.size());
        assertEquals(1, otherSent.size(), "the rate-limited server waits 120 s without affecting the other");
        assertEquals(5, json(otherSent.getFirst()).get("player_count").getAsInt());
    }

    @Test
    void failureClassesAreSafeCodes() {
        assertEquals("authentication_rejected", ServerHeartbeatService.failureClass(
            new ServerHeartbeatClient.Rejected(ServerHeartbeatClient.Kind.AUTHENTICATION, "authentication_rejected")));
        assertEquals("rate_limited", ServerHeartbeatService.failureClass(new ServerHeartbeatClient.RateLimited(OptionalLong.empty())));
        assertEquals("signature_replayed", ServerHeartbeatService.failureClass(new ServerHeartbeatClient.Replayed()));
        assertNotNull(ServerHeartbeatService.failureClass(new ServerHeartbeatClient.Transient("read_timeout")));
    }

    // ---- helpers ---------------------------------------------------------------------------------

    private static long delayAfter(ServerHeartbeatClient.Result result) {
        return ServerHeartbeatService.delayAfter(result);
    }

    private void advance(long nanos) {
        clock.addAndGet(nanos);
    }

    private void accept(int index) {
        pending.get(index).complete(new ServerHeartbeatClient.Accepted(false));
    }

    private static JsonObject json(byte[] body) {
        return JsonParser.parseString(new String(body, StandardCharsets.UTF_8)).getAsJsonObject();
    }
}
