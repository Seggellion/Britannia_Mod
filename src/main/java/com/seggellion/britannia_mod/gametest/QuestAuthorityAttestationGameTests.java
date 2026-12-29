package com.seggellion.britannia_mod.gametest;

import com.google.gson.JsonObject;
import com.seggellion.britannia_mod.BritanniaMod;
import com.seggellion.britannia_mod.quest.authority.QuestAuthorityAttestationClient;
import com.seggellion.britannia_mod.quest.authority.QuestAuthorityAttestationEvents;
import com.seggellion.britannia_mod.quest.authority.QuestAuthorityAttestationService;
import com.seggellion.britannia_mod.quest.authority.QuestAuthorityCapabilities;
import com.seggellion.britannia_mod.quest.authority.QuestAuthorityEvidence;
import com.seggellion.britannia_mod.quest.authority.QuestAuthorityFingerprint;
import com.seggellion.britannia_mod.quest.authority.QuestAuthorityJson;
import com.seggellion.britannia_mod.quest.authority.QuestAuthoritySnapshot;
import com.seggellion.britannia_mod.quest.authority.QuestLocationManifest;
import com.seggellion.britannia_mod.server.auth.ServerCredentials;
import com.seggellion.britannia_mod.server.health.ServerHeartbeatService;
import com.sun.net.httpserver.HttpServer;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.net.InetSocketAddress;
import java.net.URI;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.zip.GZIPInputStream;

/** In-world proof that post-datapack server state traverses the authenticated attestation path. */
@GameTestHolder(BritanniaMod.MODID)
@PrefixGameTestTemplate(false)
public final class QuestAuthorityAttestationGameTests {
    private static final String TEMPLATE = "service_npc_spawn_test_empty";
    /** Async lifecycle work is bounded below by elapsed time; this is only the framework's stuck-test backstop. */
    private static final int WALL_CLOCK_SAFETY_TICKS = 1_000_000;
    // The initial capture hashes the entire unpacked development mod and selected packs.
    // A cold Windows checkout can take over a minute to open those files.
    private static final Duration INITIAL_CAPTURE_WAIT = Duration.ofMinutes(3);
    private static final Duration ASYNC_WAIT = Duration.ofSeconds(20);
    private static final Duration RELOAD_WAIT = Duration.ofSeconds(60);
    private static final String LOCATION_PUBLIC_ID = "11111111-1111-4111-8111-111111111111";
    private static final byte[] LOCATION_MANIFEST = ("{\"definitions\":[{\"digest\":\""
            + "a".repeat(64) + "\",\"entry\":{\"center\":{\"x\":0,\"y\":64,\"z\":0},"
            + "\"dimension_key\":\"minecraft:overworld\",\"key\":\"gametest_location\",\"radius\":5},"
            + "\"public_id\":\"" + LOCATION_PUBLIC_ID + "\",\"revision\":1}],"
            + "\"detector_schema_version\":1,\"schema\":\"uc-attest/location-manifest/v1\"}")
            .getBytes(StandardCharsets.UTF_8);
    private static final byte[] SESSION_RESPONSE = ("{\"session_id\":"
            + "\"11111111-2222-4333-8444-555555555555\",\"epoch\":1}").getBytes(StandardCharsets.UTF_8);

    private QuestAuthorityAttestationGameTests() {}

    record Captured(String method, String path, Map<String, String> headers, byte[] body) {}

    @GameTest(template = TEMPLATE, batch = "quest_authority_attestation",
            timeoutTicks = WALL_CLOCK_SAFETY_TICKS)
    public static void serverBuildsAllAuthorityEvidenceAfterDatapacksLoad(GameTestHelper helper) {
        List<Captured> requests = new CopyOnWriteArrayList<>();
        HttpServer endpoint;
        try {
            endpoint = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        } catch (java.io.IOException failure) {
            throw new GameTestAssertException("authority loopback endpoint: " + failure.getMessage());
        }
        endpoint.createContext("/", exchange -> {
            Map<String, String> headers = new java.util.HashMap<>();
            exchange.getRequestHeaders().forEach((name, values) -> headers.put(name.toLowerCase(), values.getFirst()));
            byte[] body = exchange.getRequestBody().readAllBytes();
            requests.add(new Captured(exchange.getRequestMethod(), exchange.getRequestURI().getRawPath(), headers, body));
            byte[] response;
            if (exchange.getRequestURI().getRawPath().endsWith("/sessions")) response = SESSION_RESPONSE;
            else if (exchange.getRequestMethod().equals("GET")) response = LOCATION_MANIFEST;
            else response = "{\"latest\":true}".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, response.length);
            exchange.getResponseBody().write(response);
            exchange.close();
        });
        endpoint.start();

        var server = helper.getLevel().getServer();
        UUID serverKey = UUID.randomUUID();
        ServerCredentials credentials = ServerCredentials.forGameTesting(
                URI.create("http://127.0.0.1:" + endpoint.getAddress().getPort()), serverKey,
                "Authority GameTest Shard");
        QuestAuthorityAttestationClient client = new QuestAuthorityAttestationClient(
                ignored -> Optional.of(credentials),
                com.seggellion.britannia_mod.server.http.ServerHttpExecutor::submit,
                com.seggellion.britannia_mod.server.http.CancellableHttpRequest::new);
        QuestAuthorityAttestationService.startForGameTesting(server, client);
        poll(helper, endpoint, requests, serverKey, deadlineAfter(INITIAL_CAPTURE_WAIT));
    }

    @GameTest(template = TEMPLATE, batch = "quest_authority_attestation_unpublished",
            timeoutTicks = WALL_CLOCK_SAFETY_TICKS)
    public static void serverAttestsWithoutLocationWhenRailsHasNoPublishedManifest(GameTestHelper helper) {
        List<Captured> requests = new CopyOnWriteArrayList<>();
        HttpServer endpoint;
        try {
            endpoint = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        } catch (java.io.IOException failure) {
            throw new GameTestAssertException("authority unpublished endpoint: " + failure.getMessage());
        }
        endpoint.createContext("/", exchange -> {
            Map<String, String> headers = new java.util.HashMap<>();
            exchange.getRequestHeaders().forEach((name, values) -> headers.put(name.toLowerCase(), values.getFirst()));
            byte[] body = exchange.getRequestBody().readAllBytes();
            Captured captured = new Captured(exchange.getRequestMethod(), exchange.getRequestURI().getRawPath(),
                    headers, body);
            requests.add(captured);
            int status = 200;
            byte[] response;
            if (captured.path().endsWith("/sessions")) {
                response = SESSION_RESPONSE;
            } else if (captured.method().equals("GET")) {
                status = 404;
                response = "{\"error\":\"location_manifest_unpublished\"}".getBytes(StandardCharsets.US_ASCII);
            } else {
                response = "{\"latest\":true}".getBytes(StandardCharsets.US_ASCII);
            }
            exchange.sendResponseHeaders(status, response.length);
            exchange.getResponseBody().write(response);
            exchange.close();
        });
        endpoint.start();

        var server = helper.getLevel().getServer();
        UUID serverKey = UUID.randomUUID();
        ServerCredentials credentials = ServerCredentials.forGameTesting(
                URI.create("http://127.0.0.1:" + endpoint.getAddress().getPort()), serverKey,
                "Authority Unpublished GameTest Shard");
        QuestAuthorityAttestationClient client = new QuestAuthorityAttestationClient(
                ignored -> Optional.of(credentials),
                com.seggellion.britannia_mod.server.http.ServerHttpExecutor::submit,
                com.seggellion.britannia_mod.server.http.CancellableHttpRequest::new);
        QuestAuthorityAttestationService.startForGameTesting(server, client);
        pollUnpublished(helper, endpoint, requests, serverKey, deadlineAfter(INITIAL_CAPTURE_WAIT));
    }

    @GameTest(template = TEMPLATE, batch = "quest_authority_attestation_lifecycle",
            timeoutTicks = WALL_CLOCK_SAFETY_TICKS)
    public static void lifecycleFencesReloadRecoversLostResponseAndAcknowledgesStop(GameTestHelper helper) {
        List<Captured> requests = new CopyOnWriteArrayList<>();
        AtomicBoolean acknowledgeReload = new AtomicBoolean();
        AtomicBoolean inconsistentHeartbeat = new AtomicBoolean(true);
        AtomicBoolean heartbeatFieldsValid = new AtomicBoolean();
        AtomicInteger heartbeatRequests = new AtomicInteger();
        HttpServer endpoint;
        try {
            endpoint = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        } catch (java.io.IOException failure) {
            throw new GameTestAssertException("authority lifecycle endpoint: " + failure.getMessage());
        }
        endpoint.createContext("/", exchange -> {
            Map<String, String> headers = new java.util.HashMap<>();
            exchange.getRequestHeaders().forEach((name, values) -> headers.put(name.toLowerCase(), values.getFirst()));
            byte[] body = exchange.getRequestBody().readAllBytes();
            Captured captured = new Captured(exchange.getRequestMethod(), exchange.getRequestURI().getRawPath(),
                    headers, body);
            requests.add(captured);
            byte[] response;
            if (captured.path().equals("/api/server_heartbeat")) {
                heartbeatRequests.incrementAndGet();
                JsonObject report = QuestAuthorityJson.parseObject(body);
                // D-0152 item 2, as Rails applies it: an attested session's heartbeat is consistent only when
                // it also carries the Minecraft version and build that session's fingerprint binds.
                boolean metadataMatches = heartbeatMetadataMatchesLatestEnvelope(report, requests);
                heartbeatFieldsValid.set(report.has("attestation_session_id")
                        && report.has("attestation_sequence") && report.has("attestation_status")
                        && report.has("attestation_content_digest") && metadataMatches);
                long latestSequence = report.has("attestation_sequence")
                        ? report.get("attestation_sequence").getAsLong() : 0L;
                boolean consistent = metadataMatches && !inconsistentHeartbeat.compareAndSet(true, false);
                response = ("{\"status\":\"accepted\",\"attestation_consistent\":" + consistent
                        + ",\"attestation_latest_sequence\":" + latestSequence + "}")
                        .getBytes(StandardCharsets.UTF_8);
            } else if (captured.path().endsWith("/sessions")) response = SESSION_RESPONSE;
            else if (captured.method().equals("GET")) response = LOCATION_MANIFEST;
            else if ("reloading".equals(envelopeStatus(captured)) && !acknowledgeReload.get()) {
                exchange.close(); // Rails committed, but the acknowledgement is genuinely lost.
                return;
            } else response = "{\"latest\":true}".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, response.length);
            exchange.getResponseBody().write(response);
            exchange.close();
        });
        endpoint.start();

        var server = helper.getLevel().getServer();
        ServerCredentials credentials = ServerCredentials.forGameTesting(
                URI.create("http://127.0.0.1:" + endpoint.getAddress().getPort()), UUID.randomUUID(),
                "Authority Lifecycle GameTest Shard");
        QuestAuthorityAttestationClient client = new QuestAuthorityAttestationClient(
                ignored -> Optional.of(credentials),
                com.seggellion.britannia_mod.server.http.ServerHttpExecutor::submit,
                com.seggellion.britannia_mod.server.http.CancellableHttpRequest::new);
        QuestAuthorityAttestationService.startForGameTesting(server, client);
        awaitInitialLifecycleAttestation(helper, endpoint, requests, acknowledgeReload, credentials,
                heartbeatRequests, heartbeatFieldsValid, deadlineAfter(ASYNC_WAIT));
    }

    @GameTest(template = TEMPLATE, batch = "quest_authority_attestation_superseded",
            timeoutTicks = WALL_CLOCK_SAFETY_TICKS)
    public static void supersededSessionOpensANewEpochAndReattests(GameTestHelper helper) {
        List<Captured> requests = new CopyOnWriteArrayList<>();
        AtomicInteger sessions = new AtomicInteger();
        AtomicBoolean superseded = new AtomicBoolean();
        AtomicBoolean dropStopping = new AtomicBoolean();
        HttpServer endpoint;
        try {
            endpoint = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        } catch (java.io.IOException failure) {
            throw new GameTestAssertException("authority supersession endpoint: " + failure.getMessage());
        }
        endpoint.createContext("/", exchange -> {
            Map<String, String> headers = new java.util.HashMap<>();
            exchange.getRequestHeaders().forEach((name, values) -> headers.put(name.toLowerCase(), values.getFirst()));
            Captured captured = new Captured(exchange.getRequestMethod(), exchange.getRequestURI().getRawPath(),
                    headers, exchange.getRequestBody().readAllBytes());
            requests.add(captured);
            int status = 200;
            byte[] response;
            if (captured.path().endsWith("/sessions")) {
                int epoch = sessions.incrementAndGet();
                String id = switch (epoch) {
                    case 1 -> "11111111-2222-4333-8444-555555555555";
                    case 2 -> "22222222-3333-4444-8555-666666666666";
                    default -> "33333333-4444-4555-8666-777777777777";
                };
                response = ("{\"session_id\":\"" + id + "\",\"epoch\":" + epoch + "}")
                        .getBytes(StandardCharsets.UTF_8);
            } else if (captured.method().equals("GET")) {
                response = LOCATION_MANIFEST;
            } else if ("stopping".equals(envelopeStatus(captured)) && dropStopping.get()) {
                exchange.close();
                return;
            } else if (superseded.compareAndSet(false, true)) {
                status = 409;
                response = "{\"error\":\"session_superseded\"}".getBytes(StandardCharsets.UTF_8);
            } else {
                response = "{\"latest\":true}".getBytes(StandardCharsets.UTF_8);
            }
            exchange.sendResponseHeaders(status, response.length);
            exchange.getResponseBody().write(response);
            exchange.close();
        });
        endpoint.start();
        var server = helper.getLevel().getServer();
        ServerCredentials credentials = ServerCredentials.forGameTesting(
                URI.create("http://127.0.0.1:" + endpoint.getAddress().getPort()), UUID.randomUUID(),
                "Authority Supersession GameTest Shard");
        QuestAuthorityAttestationClient client = new QuestAuthorityAttestationClient(
                ignored -> Optional.of(credentials),
                com.seggellion.britannia_mod.server.http.ServerHttpExecutor::submit,
                com.seggellion.britannia_mod.server.http.CancellableHttpRequest::new);
        QuestAuthorityAttestationService.startForGameTesting(server, client);
        awaitSupersededRecovery(helper, endpoint, requests, sessions, client, dropStopping,
                deadlineAfter(ASYNC_WAIT));
    }

    private static final String OLD_EPOCH = "11111111-2222-4333-8444-555555555555";
    private static final String NEW_EPOCH = "22222222-3333-4444-8555-666666666666";

    /**
     * Review P2 798338db99ae (D-0169): the caller asks for ONE reload. Its fence response is lost, so the wait times out
     * and the reload is deferred (r3 section 9.2 policy P1). The fence's retry then meets session_superseded. The
     * replacement epoch must fence that same reload first, resume it by itself exactly once, and only then attest, with
     * no fence failure carried over. The replacement fence's first response is also lost and a heartbeat then forces a
     * duplicate acknowledgement, and neither may resume the reload again. The test never calls beforeDatapackReload a
     * second time.
     */
    @GameTest(template = TEMPLATE, batch = "quest_authority_attestation_deferred_superseded",
            timeoutTicks = WALL_CLOCK_SAFETY_TICKS)
    public static void supersededSessionResumesTheTimedOutReloadExactlyOnce(GameTestHelper helper) {
        List<Captured> requests = new CopyOnWriteArrayList<>();
        AtomicInteger sessions = new AtomicInteger();
        AtomicInteger oldFences = new AtomicInteger();
        AtomicInteger newFences = new AtomicInteger();
        HttpServer endpoint = supersessionEndpoint(requests, sessions, (session, attempt) -> {
            if (session == 1) return attempt == 1 ? DROP : SUPERSEDED;   // lost, then the epoch is dead
            return attempt == 1 ? DROP : ACK;                            // lost once in the new epoch too
        }, oldFences, newFences);
        var server = helper.getLevel().getServer();
        QuestAuthorityAttestationService.startForGameTesting(server, supersessionClient(endpoint));
        awaitCondition(helper, endpoint, "initial attestation missing", ASYNC_WAIT,
                () -> QuestAuthorityAttestationService.admissionsAllowed(server), () -> {
            CompletableFuture<Boolean> fence = QuestAuthorityAttestationService.beforeDatapackReload(server);
            awaitCondition(helper, endpoint, "the lost fence never timed out", ASYNC_WAIT, fence::isDone, () -> {
                check(!Boolean.TRUE.equals(fence.join()), "an unacknowledged fence opened");
                awaitCondition(helper, endpoint, "the replacement fence was never acknowledged", ASYNC_WAIT,
                        () -> QuestAuthorityAttestationService.reloadCountsForTest(server).resumedReloads() >= 1, () -> {
                    // A late heartbeat reports Rails one envelope ahead of nothing new: an immediate retry of the
                    // latest envelope, i.e. a duplicate acknowledgement of the replacement fence.
                    QuestAuthorityAttestationService.heartbeatResponse(server, false, 1L);
                    awaitCondition(helper, endpoint, "the resumed reload did not re-attest the new epoch", RELOAD_WAIT,
                            () -> QuestAuthorityAttestationService.admissionsAllowed(server)
                                    && epochEnvelopes(requests, NEW_EPOCH, "attested") > 0, () ->
                            awaitCondition(helper, endpoint, "the heartbeat did not force a duplicate acknowledgement "
                                            + "of the replacement epoch's latest envelope", ASYNC_WAIT,
                                    () -> replacementDuplicates(requests) >= 1, () -> {
                                var counts = QuestAuthorityAttestationService.reloadCountsForTest(server);
                                check(counts.fenceRequests() == 1, "the caller's reload was requested more than once: "
                                        + counts);
                                check(counts.resumedReloads() == 1, "the owed reload was not resumed exactly once: "
                                        + counts);
                                check(counts.fencedReloadsApplied() == 1, "the reload was not applied exactly once "
                                        + "under an acknowledged fence: " + counts);
                                assertReplacementEpoch(requests, sessions, oldFences, newFences, 2);
                                check(replacementDuplicates(requests) >= 1, "the heartbeat did not force a duplicate "
                                        + "acknowledgement of the replacement epoch's latest envelope");
                                cleanup(helper, endpoint);
                                helper.succeed();
                            }));
                });
            });
        });
    }

    /**
     * The same supersession while the caller is still inside its fence wait: the replacement epoch's acknowledged
     * fence answers that wait with true, so the caller performs its own reload once and the service resumes none.
     */
    @GameTest(template = TEMPLATE, batch = "quest_authority_attestation_waiting_superseded",
            timeoutTicks = WALL_CLOCK_SAFETY_TICKS)
    public static void supersededSessionAnswersAWaitingReloadUnderTheNewEpoch(GameTestHelper helper) {
        List<Captured> requests = new CopyOnWriteArrayList<>();
        AtomicInteger sessions = new AtomicInteger();
        AtomicInteger oldFences = new AtomicInteger();
        AtomicInteger newFences = new AtomicInteger();
        HttpServer endpoint = supersessionEndpoint(requests, sessions,
                (session, attempt) -> session == 1 ? SUPERSEDED : ACK, oldFences, newFences);
        var server = helper.getLevel().getServer();
        QuestAuthorityAttestationService.startForGameTesting(server, supersessionClient(endpoint), 10_000L);
        awaitCondition(helper, endpoint, "initial attestation missing", ASYNC_WAIT,
                () -> QuestAuthorityAttestationService.admissionsAllowed(server), () -> {
            CompletableFuture<Boolean> fence = QuestAuthorityAttestationService.beforeDatapackReload(server);
            awaitCondition(helper, endpoint, "the waiting fence was never answered", ASYNC_WAIT, fence::isDone, () -> {
                check(Boolean.TRUE.equals(fence.join()), "the replacement epoch did not open the waiting caller's fence");
                check(sessions.get() == 2, "the waiting fence was answered before the replacement epoch existed");
                // The caller now performs its reload, as the reload listener does after the barrier.
                QuestAuthorityAttestationService.datapacksReloaded(server);
                awaitCondition(helper, endpoint, "the waiting caller's reload did not re-attest", RELOAD_WAIT,
                        () -> QuestAuthorityAttestationService.admissionsAllowed(server)
                                && epochEnvelopes(requests, NEW_EPOCH, "attested") > 0, () -> {
                            var counts = QuestAuthorityAttestationService.reloadCountsForTest(server);
                            check(counts.fenceRequests() == 1, "the caller's reload was requested more than once: "
                                    + counts);
                            check(counts.resumedReloads() == 0, "a reload was resumed for a caller that performed "
                                    + "its own: " + counts);
                            check(counts.fencedReloadsApplied() == 1, "the reload was not applied exactly once: "
                                    + counts);
                            assertReplacementEpoch(requests, sessions, oldFences, newFences, 1);
                            cleanup(helper, endpoint);
                            helper.succeed();
                        });
            });
        });
    }

    /**
     * The caller is still waiting when the epoch is superseded, and its wait then times out under the replacement
     * epoch, before the replacement fence is acknowledged. That timeout is the dead epoch's fence wait: it defers the
     * reload, which the replacement fence then resumes once, and it is never reported as fence_unacknowledged.
     */
    @GameTest(template = TEMPLATE, batch = "quest_authority_attestation_late_timeout_superseded",
            timeoutTicks = WALL_CLOCK_SAFETY_TICKS)
    public static void aFenceWaitThatTimesOutAfterSupersessionIsResumedOnceWithoutAFailure(GameTestHelper helper) {
        List<Captured> requests = new CopyOnWriteArrayList<>();
        AtomicInteger sessions = new AtomicInteger();
        AtomicInteger oldFences = new AtomicInteger();
        AtomicInteger newFences = new AtomicInteger();
        HttpServer endpoint = supersessionEndpoint(requests, sessions,
                (session, attempt) -> session == 1 ? SUPERSEDED : attempt <= 3 ? DROP : ACK, oldFences, newFences);
        var server = helper.getLevel().getServer();
        QuestAuthorityAttestationService.startForGameTesting(server, supersessionClient(endpoint), 1_500L);
        awaitCondition(helper, endpoint, "initial attestation missing", ASYNC_WAIT,
                () -> QuestAuthorityAttestationService.admissionsAllowed(server), () -> {
            CompletableFuture<Boolean> fence = QuestAuthorityAttestationService.beforeDatapackReload(server);
            awaitCondition(helper, endpoint, "the fence wait never ended", ASYNC_WAIT, fence::isDone, () -> {
                check(!Boolean.TRUE.equals(fence.join()), "an unacknowledged fence opened");
                check(sessions.get() == 2 && newFences.get() < 4,
                        "the wait did not time out under the replacement epoch before its fence was acknowledged");
                awaitCondition(helper, endpoint, "the deferred reload did not re-attest the new epoch", RELOAD_WAIT,
                        () -> QuestAuthorityAttestationService.admissionsAllowed(server)
                                && epochEnvelopes(requests, NEW_EPOCH, "attested") > 0, () -> {
                            var counts = QuestAuthorityAttestationService.reloadCountsForTest(server);
                            check(counts.fenceRequests() == 1 && counts.resumedReloads() == 1
                                    && counts.fencedReloadsApplied() == 1, "expected one request, one resumed and "
                                    + "one applied reload: " + counts);
                            assertReplacementEpoch(requests, sessions, oldFences, newFences, 4);
                            cleanup(helper, endpoint);
                            helper.succeed();
                        });
            });
        });
    }

    private static final int DROP = 0;
    private static final int SUPERSEDED = 1;
    private static final int ACK = 2;

    private interface FenceReply {
        int reply(int session, int attempt);
    }

    private static HttpServer supersessionEndpoint(List<Captured> requests, AtomicInteger sessions, FenceReply fences,
                                                   AtomicInteger oldFences, AtomicInteger newFences) {
        HttpServer endpoint;
        try {
            endpoint = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        } catch (java.io.IOException failure) {
            throw new GameTestAssertException("supersession endpoint: " + failure.getMessage());
        }
        endpoint.createContext("/", exchange -> {
            Map<String, String> headers = new java.util.HashMap<>();
            exchange.getRequestHeaders().forEach((name, values) -> headers.put(name.toLowerCase(), values.getFirst()));
            Captured captured = new Captured(exchange.getRequestMethod(), exchange.getRequestURI().getRawPath(),
                    headers, exchange.getRequestBody().readAllBytes());
            requests.add(captured);
            int status = 200;
            byte[] response = "{\"latest\":true}".getBytes(StandardCharsets.UTF_8);
            if (captured.path().endsWith("/sessions")) {
                int epoch = sessions.incrementAndGet();
                response = ("{\"session_id\":\"" + (epoch == 1 ? OLD_EPOCH : NEW_EPOCH) + "\",\"epoch\":" + epoch + "}")
                        .getBytes(StandardCharsets.UTF_8);
            } else if (captured.method().equals("GET")) {
                response = LOCATION_MANIFEST;
            } else if ("reloading".equals(envelopeStatus(captured))) {
                boolean old = OLD_EPOCH.equals(envelope(captured).get("session_id").getAsString());
                int attempt = (old ? oldFences : newFences).incrementAndGet();
                int reply = fences.reply(old ? 1 : 2, attempt);
                if (reply == DROP) {
                    exchange.close(); // Rails committed, but the acknowledgement is lost.
                    return;
                }
                if (reply == SUPERSEDED) {
                    status = 409;
                    response = "{\"error\":\"session_superseded\"}".getBytes(StandardCharsets.UTF_8);
                }
            }
            exchange.sendResponseHeaders(status, response.length);
            exchange.getResponseBody().write(response);
            exchange.close();
        });
        endpoint.start();
        return endpoint;
    }

    private static QuestAuthorityAttestationClient supersessionClient(HttpServer endpoint) {
        ServerCredentials credentials = ServerCredentials.forGameTesting(
                URI.create("http://127.0.0.1:" + endpoint.getAddress().getPort()), UUID.randomUUID(),
                "Authority Supersession Reload GameTest Shard");
        return new QuestAuthorityAttestationClient(ignored -> Optional.of(credentials),
                com.seggellion.britannia_mod.server.http.ServerHttpExecutor::submit,
                com.seggellion.britannia_mod.server.http.CancellableHttpRequest::new);
    }

    private static void awaitCondition(GameTestHelper helper, HttpServer endpoint, String failure, Duration timeout,
                                       java.util.function.BooleanSupplier ready, Runnable then) {
        awaitCondition(helper, endpoint, failure, deadlineAfter(timeout), ready, then);
    }

    private static void awaitCondition(GameTestHelper helper, HttpServer endpoint, String failure, long deadlineNanos,
                                       java.util.function.BooleanSupplier ready, Runnable then) {
        QuestAuthorityAttestationService.tick(helper.getLevel().getServer());
        if (ready.getAsBoolean()) {
            then.run();
            return;
        }
        if (deadlinePassed(deadlineNanos)) failLifecycle(helper, endpoint, failure);
        helper.runAfterDelay(1, () -> awaitCondition(helper, endpoint, failure, deadlineNanos, ready, then));
    }

    /** Replacement-epoch envelope submissions beyond one per (status, sequence): retried or re-acknowledged bytes. */
    private static long replacementDuplicates(List<Captured> requests) {
        List<JsonObject> replacement = requests.stream().map(QuestAuthorityAttestationGameTests::envelopeOrNull)
                .filter(java.util.Objects::nonNull)
                .filter(envelope -> NEW_EPOCH.equals(envelope.get("session_id").getAsString())).toList();
        long distinct = replacement.stream().map(envelope -> envelope.get("status").getAsString() + "/"
                + envelope.get("sequence").getAsLong()).distinct().count();
        // The lost first fence submission is one expected retry; anything beyond it is the forced duplicate.
        return replacement.size() - distinct - 1;
    }

    private static long epochEnvelopes(List<Captured> requests, String session, String status) {
        return requests.stream().map(QuestAuthorityAttestationGameTests::envelopeOrNull)
                .filter(java.util.Objects::nonNull)
                .filter(envelope -> session.equals(envelope.get("session_id").getAsString()))
                .filter(envelope -> status.equals(envelope.get("status").getAsString())).count();
    }

    /** One replacement epoch whose first envelope is the reloading fence, then attested; no fence failure anywhere. */
    private static void assertReplacementEpoch(List<Captured> requests, AtomicInteger sessions,
                                               AtomicInteger oldFences, AtomicInteger newFences, int newFenceMinimum) {
        check(sessions.get() == 2, "expected exactly one replacement epoch, saw " + sessions.get() + " sessions");
        List<JsonObject> envelopes = requests.stream().map(QuestAuthorityAttestationGameTests::envelopeOrNull)
                .filter(java.util.Objects::nonNull).toList();
        check(envelopes.stream().noneMatch(envelope -> "failed".equals(envelope.get("status").getAsString())),
                "a fence failure was reported (the dead epoch's timeout leaked into the new epoch)");
        List<JsonObject> replacement = envelopes.stream()
                .filter(envelope -> NEW_EPOCH.equals(envelope.get("session_id").getAsString())).toList();
        check(!replacement.isEmpty() && "reloading".equals(replacement.getFirst().get("status").getAsString())
                        && replacement.getFirst().get("sequence").getAsLong() == 1L,
                "the replacement epoch did not fence the owed reload first");
        check(replacement.stream().filter(envelope -> "reloading".equals(envelope.get("status").getAsString()))
                        .allMatch(envelope -> envelope.get("sequence").getAsLong() == 1L),
                "the replacement epoch fenced more than one reload");
        check(newFences.get() >= newFenceMinimum, "the replacement fence was not exercised as planned: "
                + newFences.get() + " submissions");
        check(oldFences.get() >= 1, "the original epoch never fenced the caller's reload");
        long firstAttested = replacement.stream().filter(envelope -> "attested".equals(envelope.get("status").getAsString()))
                .mapToLong(envelope -> envelope.get("sequence").getAsLong()).min().orElse(0L);
        check(firstAttested == 2L, "the replacement epoch did not attest immediately after its fence, sequence "
                + firstAttested);
    }

    private static void awaitSupersededRecovery(GameTestHelper helper, HttpServer endpoint, List<Captured> requests,
                                                AtomicInteger sessions, QuestAuthorityAttestationClient client,
                                                AtomicBoolean dropStopping,
                                                 long deadlineNanos) {
        if (deadlinePassed(deadlineNanos)) failLifecycle(helper, endpoint, "superseded session did not recover");
        if (!QuestAuthorityAttestationService.admissionsAllowed(helper.getLevel().getServer())) {
            helper.runAfterDelay(1, () -> awaitSupersededRecovery(
                    helper, endpoint, requests, sessions, client, dropStopping, deadlineNanos));
            return;
        }
        check(sessions.get() == 2, "superseded session did not open exactly one replacement epoch");
        List<JsonObject> envelopes = requests.stream().filter(request -> envelopeStatus(request) != null)
                .map(QuestAuthorityAttestationGameTests::envelope).toList();
        check(envelopes.size() == 2, "superseded envelope was not replaced exactly once");
        check(envelopes.get(0).get("session_id").getAsString()
                        .equals("11111111-2222-4333-8444-555555555555"),
                "first envelope did not use the original epoch");
        check(envelopes.get(1).get("session_id").getAsString()
                        .equals("22222222-3333-4444-8555-666666666666"),
                "replacement envelope did not use the new epoch");
        QuestAuthorityAttestationService.datapacksReloaded(helper.getLevel().getServer());
        awaitUnfencedReloadRecovery(helper, endpoint, requests, sessions, client, dropStopping,
                deadlineAfter(RELOAD_WAIT));
    }

    private static void awaitUnfencedReloadRecovery(GameTestHelper helper, HttpServer endpoint,
                                                    List<Captured> requests, AtomicInteger sessions,
                                                    QuestAuthorityAttestationClient client,
                                                    AtomicBoolean dropStopping, long deadlineNanos) {
        if (deadlinePassed(deadlineNanos)) {
            failLifecycle(helper, endpoint, "unfenced reload did not fail and re-attest");
        }
        List<JsonObject> envelopes = requests.stream().map(QuestAuthorityAttestationGameTests::envelopeOrNull)
                .filter(java.util.Objects::nonNull).toList();
        boolean unfenced = envelopes.stream().anyMatch(envelope -> "failed".equals(
                envelope.get("status").getAsString()) && "unfenced_reload".equals(
                envelope.get("failure_reason").getAsString()));
        long attested = envelopes.stream().filter(envelope -> "attested".equals(
                envelope.get("status").getAsString())).count();
        if (!unfenced || attested < 3 || !QuestAuthorityAttestationService.admissionsAllowed(
                helper.getLevel().getServer())) {
            helper.runAfterDelay(1, () -> awaitUnfencedReloadRecovery(
                    helper, endpoint, requests, sessions, client, dropStopping, deadlineNanos));
            return;
        }
        check(requests.stream().noneMatch(request -> "stopping".equals(envelopeStatus(request))),
                "crash simulation unexpectedly reported a graceful stop");
        QuestAuthorityAttestationService.stop(helper.getLevel().getServer());
        QuestAuthorityAttestationService.startForGameTesting(helper.getLevel().getServer(), client);
        awaitCrashRestart(helper, endpoint, requests, sessions, dropStopping, deadlineAfter(ASYNC_WAIT));
    }

    private static void awaitCrashRestart(GameTestHelper helper, HttpServer endpoint, List<Captured> requests,
                                          AtomicInteger sessions, AtomicBoolean dropStopping, long deadlineNanos) {
        if (deadlinePassed(deadlineNanos)) {
            failLifecycle(helper, endpoint, "crashed process did not open and attest a new session");
        }
        if (sessions.get() < 3 || !QuestAuthorityAttestationService.admissionsAllowed(helper.getLevel().getServer())) {
            helper.runAfterDelay(1, () -> awaitCrashRestart(
                    helper, endpoint, requests, sessions, dropStopping, deadlineNanos));
            return;
        }
        JsonObject latest = requests.stream().map(QuestAuthorityAttestationGameTests::envelopeOrNull)
                .filter(java.util.Objects::nonNull).reduce((left, right) -> right).orElseThrow();
        check(latest.get("session_id").getAsString().equals("33333333-4444-4555-8666-777777777777"),
                "restart did not attest under the newly opened session");
        dropStopping.set(true);
        var server = helper.getLevel().getServer();
        CompletableFuture<Void> timedStop = CompletableFuture.runAsync(() ->
                QuestAuthorityAttestationEvents.stopWithBoundedAcknowledgement(
                        server, 100, java.util.concurrent.TimeUnit.MILLISECONDS));
        awaitTimedOutStop(helper, endpoint, requests, timedStop, deadlineAfter(ASYNC_WAIT));
    }

    private static void awaitTimedOutStop(GameTestHelper helper, HttpServer endpoint, List<Captured> requests,
                                          CompletableFuture<Void> timedStop, long deadlineNanos) {
        if (deadlinePassed(deadlineNanos)) {
            failLifecycle(helper, endpoint, "unacknowledged graceful stop exceeded its bound");
        }
        if (!timedStop.isDone()) {
            helper.runAfterDelay(1, () -> awaitTimedOutStop(helper, endpoint, requests, timedStop, deadlineNanos));
            return;
        }
        timedStop.join();
        check(requests.stream().anyMatch(request -> "stopping".equals(envelopeStatus(request))),
                "bounded stop did not send its stopping envelope");
        check(!QuestAuthorityAttestationService.statePresentForTest(helper.getLevel().getServer()),
                "bounded stop timeout did not discard local attestation state");
        cleanup(helper, endpoint);
        helper.succeed();
    }

    private static void awaitInitialLifecycleAttestation(GameTestHelper helper, HttpServer endpoint,
                                                          List<Captured> requests,
                                                          AtomicBoolean acknowledgeReload,
                                                          ServerCredentials credentials,
                                                          AtomicInteger heartbeatRequests,
                                                          AtomicBoolean heartbeatFieldsValid,
                                                          long deadlineNanos) {
        var server = helper.getLevel().getServer();
        if (deadlinePassed(deadlineNanos)) failLifecycle(helper, endpoint, "initial attestation was not acknowledged");
        if (!QuestAuthorityAttestationService.admissionsAllowed(server)) {
            helper.runAfterDelay(1, () -> awaitInitialLifecycleAttestation(
                    helper, endpoint, requests, acknowledgeReload, credentials,
                    heartbeatRequests, heartbeatFieldsValid, deadlineNanos));
            return;
        }
        Captured retained = requests.stream().filter(request -> "attested".equals(envelopeStatus(request)))
                .findFirst().orElseThrow(() -> new GameTestAssertException("initial envelope missing"));
        ServerHeartbeatService.detachedForGameTesting(server, credentials).onTick();
        awaitHeartbeatReplay(helper, endpoint, requests, acknowledgeReload, retained,
                heartbeatRequests, heartbeatFieldsValid, deadlineAfter(ASYNC_WAIT));
    }

    private static void awaitHeartbeatReplay(GameTestHelper helper, HttpServer endpoint, List<Captured> requests,
                                             AtomicBoolean acknowledgeReload, Captured retained,
                                             AtomicInteger heartbeatRequests,
                                             AtomicBoolean heartbeatFieldsValid, long deadlineNanos) {
        if (deadlinePassed(deadlineNanos)) {
            failLifecycle(helper, endpoint, "inconsistent heartbeat did not replay evidence");
        }
        long attestations = requests.stream().filter(request -> "attested".equals(envelopeStatus(request))).count();
        if (attestations < 2) {
            QuestAuthorityAttestationService.tick(helper.getLevel().getServer());
            helper.runAfterDelay(1, () -> awaitHeartbeatReplay(
                    helper, endpoint, requests, acknowledgeReload, retained,
                    heartbeatRequests, heartbeatFieldsValid, deadlineNanos));
            return;
        }
        Captured replay = requests.stream().filter(request -> "attested".equals(envelopeStatus(request)))
                .skip(1).findFirst().orElseThrow();
        check(java.util.Arrays.equals(retained.body(), replay.body()),
                "heartbeat recovery did not replay the exact retained gzip bytes");
        check(heartbeatRequests.get() == 1, "production heartbeat path did not trigger exactly one recovery");
        check(heartbeatFieldsValid.get(), "production heartbeat omitted acknowledged attestation fields, or did not "
                + "carry the Minecraft version and build its attested fingerprint binds");

        CompletableFuture<Boolean> fence = QuestAuthorityAttestationService.beforeDatapackReload(
                helper.getLevel().getServer());
        check(!QuestAuthorityAttestationService.admissionsAllowed(helper.getLevel().getServer()),
                "new-run admission remained open during reload fencing");
        helper.runAfterDelay(1, () -> awaitRejectedReload(
                helper, endpoint, requests, acknowledgeReload, fence, deadlineAfter(ASYNC_WAIT)));
    }

    private static void awaitRejectedReload(GameTestHelper helper, HttpServer endpoint, List<Captured> requests,
                                            AtomicBoolean acknowledgeReload, CompletableFuture<Boolean> fence,
                                            long deadlineNanos) {
        if (deadlinePassed(deadlineNanos)) {
            failLifecycle(helper, endpoint, "unacknowledged reload was not deferred after its bounded wait");
        }
        long reloads = requests.stream().filter(request -> "reloading".equals(envelopeStatus(request))).count();
        if (reloads == 0) {
            helper.runAfterDelay(1, () -> awaitRejectedReload(
                    helper, endpoint, requests, acknowledgeReload, fence, deadlineNanos));
            return;
        }
        if (!fence.isDone()) {
            helper.runAfterDelay(1, () -> awaitRejectedReload(
                    helper, endpoint, requests, acknowledgeReload, fence, deadlineNanos));
            return;
        }
        check(!Boolean.TRUE.equals(fence.join()), "never-acknowledged reload fence unexpectedly opened");
        acknowledgeReload.set(true);
        awaitDeferredReloadRecovery(helper, endpoint, requests, deadlineAfter(ASYNC_WAIT));
    }

    private static void awaitDeferredReloadRecovery(GameTestHelper helper, HttpServer endpoint,
                                                    List<Captured> requests, long deadlineNanos) {
        if (deadlinePassed(deadlineNanos)) failLifecycle(helper, endpoint, "deferred reload did not recover");
        QuestAuthorityAttestationService.tick(helper.getLevel().getServer());
        boolean fenceFailure = requests.stream().map(QuestAuthorityAttestationGameTests::envelopeOrNull)
                .filter(java.util.Objects::nonNull).anyMatch(envelope -> "failed".equals(
                        envelope.get("status").getAsString()) && "fence_unacknowledged".equals(
                        envelope.get("failure_reason").getAsString()));
        if (!fenceFailure || !QuestAuthorityAttestationService.admissionsAllowed(helper.getLevel().getServer())) {
            helper.runAfterDelay(1, () -> awaitDeferredReloadRecovery(
                    helper, endpoint, requests, deadlineNanos));
            return;
        }
        check(requests.stream().filter(request -> "reloading".equals(envelopeStatus(request))).count() >= 3,
                "deferred reload did not fence again after reporting its unacknowledged fence");
        CompletableFuture<Boolean> stopping = QuestAuthorityAttestationService.stopping(helper.getLevel().getServer());
        awaitStoppingAcknowledgement(helper, endpoint, requests, stopping, deadlineAfter(ASYNC_WAIT));
    }

    private static void awaitPostReloadAttestation(GameTestHelper helper, HttpServer endpoint,
                                                   List<Captured> requests, long deadlineNanos) {
        if (deadlinePassed(deadlineNanos)) failLifecycle(helper, endpoint, "post-reload evidence was not acknowledged");
        if (!QuestAuthorityAttestationService.admissionsAllowed(helper.getLevel().getServer())) {
            helper.runAfterDelay(1, () -> awaitPostReloadAttestation(helper, endpoint, requests, deadlineNanos));
            return;
        }
        check(requests.stream().filter(request -> "attested".equals(envelopeStatus(request))).count() >= 3,
                "post-reload content was not freshly attested");
        CompletableFuture<Boolean> stopping = QuestAuthorityAttestationService.stopping(helper.getLevel().getServer());
        awaitStoppingAcknowledgement(helper, endpoint, requests, stopping, deadlineAfter(ASYNC_WAIT));
    }

    private static void awaitStoppingAcknowledgement(GameTestHelper helper, HttpServer endpoint,
                                                     List<Captured> requests, CompletableFuture<Boolean> stopping,
                                                     long deadlineNanos) {
        if (deadlinePassed(deadlineNanos)) failLifecycle(helper, endpoint, "stopping sequence was not acknowledged");
        if (!stopping.isDone()) {
            helper.runAfterDelay(1, () -> awaitStoppingAcknowledgement(
                    helper, endpoint, requests, stopping, deadlineNanos));
            return;
        }
        check(Boolean.TRUE.equals(stopping.join()), "stopping acknowledgement was rejected");
        check(requests.stream().anyMatch(request -> "stopping".equals(envelopeStatus(request))),
                "stopping envelope missing");
        check(!QuestAuthorityAttestationService.admissionsAllowed(helper.getLevel().getServer()),
                "new-run admission remained open while stopping");
        cleanup(helper, endpoint);
        helper.succeed();
    }

    /** The heartbeat's minecraft_version and build against the latest envelope's fingerprint, when attested. */
    private static boolean heartbeatMetadataMatchesLatestEnvelope(JsonObject report, List<Captured> requests) {
        JsonObject latest = null;
        for (Captured request : requests) {
            JsonObject envelope = envelopeOrNull(request);
            if (envelope != null) latest = envelope;
        }
        if (latest == null || !"attested".equals(latest.get("status").getAsString())) return true;
        JsonObject fingerprint = latest.getAsJsonObject("fingerprint");
        return report.has("minecraft_version") && report.has("build")
                && fingerprint.get("minecraft_version").getAsString().equals(report.get("minecraft_version").getAsString())
                && fingerprint.getAsJsonObject("uc_mod").get("build").getAsString()
                        .equals(report.get("build").getAsString());
    }

    @GameTest(template = TEMPLATE, batch = "quest_authority_attestation", timeoutTicks = 200)
    public static void heartbeatCarriesTheMinecraftVersionAndBuildItsFingerprintBinds(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        JsonObject fingerprint = QuestAuthorityFingerprint.capture(server).document();
        JsonObject report = QuestAuthorityJson.parseObject(
                com.seggellion.britannia_mod.server.health.ServerHeartbeatPayload.encode(
                        com.seggellion.britannia_mod.server.health.ServerHeartbeatService.runtimeIdentity(),
                        new com.seggellion.britannia_mod.server.health.ServerHeartbeatPayload.Sample(0, 20, 5)));
        JsonObject ucMod = fingerprint.getAsJsonObject("uc_mod");
        check(report.has("minecraft_version") && fingerprint.get("minecraft_version").getAsString()
                .equals(report.get("minecraft_version").getAsString()),
                "heartbeat minecraft_version differs from the fingerprint's minecraft_version");
        check(report.has("build") && ucMod.get("build").getAsString().equals(report.get("build").getAsString()),
                "heartbeat build differs from the fingerprint's uc_mod.build");
        check(report.has("version") && ucMod.get("version").getAsString().equals(report.get("version").getAsString()),
                "heartbeat contract v1 version must stay the Britannia mod version");
        helper.succeed();
    }

    private static String envelopeStatus(Captured request) {
        if (!request.method().equals("POST") || !request.path().equals("/api/v2/server_attestations")) return null;
        try {
            byte[] canonical = new GZIPInputStream(new ByteArrayInputStream(request.body())).readAllBytes();
            return QuestAuthorityEvidence.parseForTest(canonical).get("status").getAsString();
        } catch (java.io.IOException | RuntimeException malformed) {
            throw new GameTestAssertException("invalid gzip envelope: " + malformed.getMessage());
        }
    }

    private static JsonObject envelope(Captured request) {
        try {
            return QuestAuthorityEvidence.parseForTest(
                    new GZIPInputStream(new ByteArrayInputStream(request.body())).readAllBytes());
        } catch (java.io.IOException | RuntimeException malformed) {
            throw new GameTestAssertException("invalid gzip envelope: " + malformed.getMessage());
        }
    }

    private static JsonObject envelopeOrNull(Captured request) {
        return envelopeStatus(request) == null ? null : envelope(request);
    }

    private static void failLifecycle(GameTestHelper helper, HttpServer endpoint, String message) {
        cleanup(helper, endpoint);
        throw new GameTestAssertException(message);
    }

    private static long deadlineAfter(Duration timeout) {
        return System.nanoTime() + timeout.toNanos();
    }

    private static boolean deadlinePassed(long deadlineNanos) {
        return System.nanoTime() - deadlineNanos >= 0L;
    }

    private static void pollUnpublished(GameTestHelper helper, HttpServer endpoint, List<Captured> requests,
                                        UUID serverKey, long deadlineNanos) {
        if (deadlinePassed(deadlineNanos)) {
            cleanup(helper, endpoint);
            throw new GameTestAssertException("authority attestation without a manifest did not complete");
        }
        var server = helper.getLevel().getServer();
        boolean envelopeSubmitted = requests.stream().anyMatch(request ->
                request.path().equals("/api/v2/server_attestations") && envelopeStatus(request) != null);
        if (!envelopeSubmitted || !QuestAuthorityAttestationService.admissionsAllowed(server)) {
            helper.runAfterDelay(1, () -> pollUnpublished(helper, endpoint, requests, serverKey, deadlineNanos));
            return;
        }
        try {
            check(requests.size() == 3, "expected session POST, unpublished manifest GET and evidence POST");
            Captured session = requests.get(0);
            Captured get = requests.get(1);
            Captured post = requests.get(2);
            check(session.method().equals("POST")
                            && session.path().equals("/api/v2/server_attestations/sessions"),
                    "unpublished path did not open the session first");
            check(get.method().equals("GET")
                            && get.path().equals("/api/v2/quest_authority/location_manifest"),
                    "unpublished path did not read the approved location route");
            check(post.method().equals("POST") && post.path().equals("/api/v2/server_attestations"),
                    "unpublished path did not submit its envelope");
            for (Captured request : requests) {
                check(serverKey.toString().equals(request.headers().get("minecraft-server-key")),
                        "unpublished path omitted the server key");
                check(request.headers().get("x-signature") != null,
                        "unpublished path omitted the mandatory HMAC signature");
            }

            JsonObject envelope = envelope(post);
            check(envelope.get("status").getAsString().equals("attested"),
                    "unpublished path did not attest");
            check(envelope.get("sequence").getAsLong() == 1L
                            && QuestAuthorityAttestationService.sequenceForTest(server) == 1L,
                    "unpublished path changed the initial attestation sequence");
            JsonObject sections = envelope.getAsJsonObject("sections");
            JsonObject sectionDigests = envelope.getAsJsonObject("section_digests");
            check(sections.keySet().equals(java.util.Set.of(
                            "entity_snapshot", "recipe_snapshot", "dialogue", "capabilities")),
                    "unpublished envelope did not retain exactly the required non-location sections");
            check(sectionDigests.keySet().equals(sections.keySet()),
                    "unpublished envelope section digests did not match its sections");
            check(!sections.has("location_manifest") && !sectionDigests.has("location_manifest"),
                    "unpublished envelope included a location manifest section");
            JsonObject capabilities = sections.getAsJsonObject("capabilities");
            check(capabilities.getAsJsonArray("tokens").asList().stream().noneMatch(value -> value.getAsString()
                            .equals(QuestAuthorityCapabilities.LOCATION)),
                    "unpublished session advertised location authority");
            check(capabilities.getAsJsonArray("tokens").asList().stream().anyMatch(value -> value.getAsString()
                            .equals(QuestAuthorityCapabilities.ENTITY))
                            && capabilities.getAsJsonArray("tokens").asList().stream().anyMatch(value -> value.getAsString()
                            .equals(QuestAuthorityCapabilities.RECIPE))
                            && capabilities.getAsJsonArray("tokens").asList().stream().anyMatch(value -> value.getAsString()
                            .equals(QuestAuthorityCapabilities.DIALOGUE)),
                    "unpublished session dropped a non-location authority capability");
            check(QuestAuthorityAttestationService.acceptedManifestDigest(server).isEmpty(),
                    "unpublished session accepted a manifest digest");
            check(!QuestAuthorityAttestationService.contains(server, LOCATION_PUBLIC_ID,
                            helper.getLevel().dimension(), Vec3.ZERO),
                    "unpublished session admitted a location-dependent match");
        } catch (GameTestAssertException failure) {
            throw failure;
        } catch (Throwable failure) {
            throw new GameTestAssertException("authority unpublished attestation: " + failure.getMessage());
        } finally {
            cleanup(helper, endpoint);
        }
        helper.succeed();
    }

    private static void poll(GameTestHelper helper, HttpServer endpoint, List<Captured> requests,
                             UUID serverKey, long deadlineNanos) {
        if (deadlinePassed(deadlineNanos)) {
            cleanup(helper, endpoint);
            throw new GameTestAssertException("authority attestation did not complete");
        }
        var server = helper.getLevel().getServer();
        if (requests.stream().filter(request -> request.method().equals("POST")).count() < 2
                || QuestAuthorityAttestationService.acceptedManifestDigest(server).isEmpty()) {
            helper.runAfterDelay(1, () -> poll(helper, endpoint, requests, serverKey, deadlineNanos));
            return;
        }
        try {
            check(requests.size() == 3, "expected session POST, manifest GET and evidence POST");
            Captured session = requests.stream().filter(request -> request.path().endsWith("/sessions")).findFirst()
                    .orElseThrow(() -> new GameTestAssertException("session request missing"));
            Captured get = requests.stream().filter(request -> request.method().equals("GET")).findFirst()
                    .orElseThrow(() -> new GameTestAssertException("manifest request missing"));
            Captured post = requests.stream().filter(request -> request.path().equals("/api/v2/server_attestations"))
                    .findFirst().orElseThrow(() -> new GameTestAssertException("envelope request missing"));
            check(session.method().equals("POST")
                            && session.path().equals("/api/v2/server_attestations/sessions"),
                    "session did not use the approved route");
            check(get.method().equals("GET") && get.path().equals("/api/v2/quest_authority/location_manifest"),
                    "location manifest did not use the approved route");
            check(post.method().equals("POST") && post.path().equals("/api/v2/server_attestations"),
                    "evidence did not use the approved route");
            check("gzip".equals(post.headers().get("content-encoding")), "evidence was not gzip compressed");
            for (Captured request : requests) {
                check(serverKey.toString().equals(request.headers().get("minecraft-server-key")), "missing server key");
                check(request.headers().get("x-signature") != null, "missing mandatory HMAC signature");
            }

            byte[] canonicalEnvelope = new GZIPInputStream(new ByteArrayInputStream(post.body())).readAllBytes();
            JsonObject envelope = QuestAuthorityEvidence.parseForTest(canonicalEnvelope);
            check(envelope.get("status").getAsString().equals("attested"), "wrong envelope status");
            check(envelope.get("session_id").getAsString().equals("11111111-2222-4333-8444-555555555555"),
                    "envelope did not use the Rails-issued session");
            JsonObject sections = envelope.getAsJsonObject("sections");
            JsonObject entity = sections.getAsJsonObject("entity_snapshot");
            String pig = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(EntityType.PIG).toString();
            check(entity.getAsJsonArray("entries").asList().stream().anyMatch(value -> value.getAsString().equals(pig)),
                    "live entity registry was not captured");
            check(envelope.getAsJsonObject("section_digests").get("entity_snapshot").getAsString()
                    .equals(QuestAuthorityJson.digest(QuestAuthoritySnapshot.ENTITY_DOMAIN, entity)),
                    "entity digest differs from canonical content");

            JsonObject recipe = sections.getAsJsonObject("recipe_snapshot");
            check(recipe.getAsJsonArray("entries").size() == server.getRecipeManager().getRecipes().size(),
                    "recipe snapshot omitted a RecipeManager entry");
            check(recipe.getAsJsonArray("entries").asList().stream()
                            .map(value -> value.getAsJsonObject()).allMatch(QuestAuthorityAttestationGameTests::validRecipeEntry),
                    "a live recipe violated the closed recipe contract");
            check(!validRecipeEntry(com.google.gson.JsonParser.parseString("{\"id\":\"minecraft:probe\","
                            + "\"serializer\":\"minecraft:crafting_shaped\",\"support\":\"unsupported\","
                            + "\"unsupported_reason\":\"output_components\",\"shape\":{}}").getAsJsonObject())
                            && !validRecipeEntry(com.google.gson.JsonParser.parseString("{\"id\":\"minecraft:probe\","
                            + "\"serializer\":\"minecraft:crafting_shapeless\",\"support\":\"supported\","
                            + "\"output\":{},\"inputs\":[],\"shape\":{}}").getAsJsonObject()),
                    "the recipe validator accepted a field outside the closed contract");
            check(hasUnsupported(recipe, "britannia_mod:plaster_from_limestone")
                            && hasUnsupported(recipe, "britannia_mod:stone_from_cobblestone"),
                    "graded-stone dynamic recipes were asserted as ordinary fixed behavior");

            JsonObject location = sections.getAsJsonObject("location_manifest");
            QuestLocationManifest parsed = QuestLocationManifest.parse(LOCATION_MANIFEST);
            check(location.keySet().equals(java.util.Set.of(
                            "schema", "manifest_digest", "detector_schema_version"))
                            && location.get("schema").getAsString().equals(QuestLocationManifest.DOMAIN)
                            && location.get("detector_schema_version").getAsInt()
                            == QuestLocationManifest.DETECTOR_SCHEMA_VERSION,
                    "location attestation section did not match contract v1 r3");
            check(location.get("manifest_digest").getAsString().equals(parsed.digest()),
                    "location attestation is not the exact Rails manifest digest");
            check(QuestAuthorityAttestationService.contains(server, LOCATION_PUBLIC_ID, helper.getLevel().dimension(),
                            new Vec3(3, 1000, 4)), "detector v1 did not include its horizontal boundary");
            check(!QuestAuthorityAttestationService.contains(server, LOCATION_PUBLIC_ID,
                            net.minecraft.world.level.Level.NETHER, Vec3.ZERO), "detector v1 crossed dimensions");

            JsonObject dialogue = sections.getAsJsonObject("dialogue");
            JsonObject capabilities = sections.getAsJsonObject("capabilities");
            check(dialogue.get("schema").getAsString().equals(QuestAuthorityCapabilities.DIALOGUE_SCHEMA),
                    "dialogue schema missing");
            check(capabilities.getAsJsonArray("tokens").asList().stream().anyMatch(value -> value.getAsString()
                            .equals(QuestAuthorityCapabilities.DIALOGUE_COMMAND)), "dialogue command missing");
            check(capabilities.getAsJsonArray("tokens").asList().stream().anyMatch(value -> value.getAsString()
                            .equals(QuestAuthorityCapabilities.PREREQUISITE_SUCCESS)),
                    "prerequisite success capability missing from the attested server envelope");
            check(capabilities.getAsJsonArray("tokens").asList().stream().anyMatch(value -> value.getAsString()
                            .equals(QuestAuthorityCapabilities.LOCATION)),
                    "published session omitted its location authority capability");
            JsonObject fingerprint = envelope.getAsJsonObject("fingerprint");
            check(fingerprint.getAsJsonArray("datapacks").asList().stream().map(value -> value.getAsJsonObject())
                    .allMatch(pack -> pack.has("file_count") && pack.has("files_sha256")),
                    "datapack fingerprint omitted effective file bytes");
            check(!envelope.has("content_digest"), "receiver-computed content digest leaked into the wire envelope");
            String contentDigest = QuestAuthorityEvidence.contentDigest(fingerprint,
                    envelope.getAsJsonObject("section_digests"));
            check(QuestAuthorityAttestationService.heartbeat(server)
                            .map(value -> contentDigest.equals(value.contentDigest())).orElse(false),
                    "heartbeat content digest differs from the Rails receiver recomputation");
            check(!QuestAuthorityJson.canonicalString(capabilities).contains("observation"),
                    "authority evidence admitted an observation kind");
        } catch (GameTestAssertException failure) {
            throw failure;
        } catch (Throwable failure) {
            throw new GameTestAssertException("authority attestation: " + failure.getMessage());
        } finally {
            cleanup(helper, endpoint);
        }
        helper.succeed();
    }

    private static boolean hasUnsupported(JsonObject recipe, String id) {
        return recipe.getAsJsonArray("entries").asList().stream().map(value -> value.getAsJsonObject())
                .anyMatch(entry -> entry.get("id").getAsString().equals(id)
                        && entry.get("support").getAsString().equals("unsupported"));
    }

    /** The closed key sets of contract v1 r3 section 4.3, as Rails' QuestAuthority::Envelope enforces them. */
    private static final java.util.Map<String, String> RECIPE_BEHAVIOR_FIELD = java.util.Map.of(
            "minecraft:crafting_shaped", "shape", "minecraft:crafting_shapeless", "inputs",
            "minecraft:smelting", "inputs", "minecraft:blasting", "inputs", "minecraft:smoking", "inputs",
            "minecraft:campfire_cooking", "inputs", "minecraft:stonecutting", "inputs",
            "minecraft:smithing_transform", "roles");

    private static boolean validRecipeEntry(JsonObject entry) {
        if (!entry.has("id") || !entry.has("serializer") || !entry.has("support")) return false;
        String support = entry.get("support").getAsString();
        if (support.equals("supported")) {
            String behavior = RECIPE_BEHAVIOR_FIELD.get(entry.get("serializer").getAsString());
            return behavior != null
                    && entry.keySet().equals(java.util.Set.of("id", "serializer", "support", "output", behavior));
        }
        return support.equals("unsupported")
                && entry.keySet().equals(java.util.Set.of("id", "serializer", "support", "unsupported_reason"))
                && java.util.Set.of("special_serializer", "unknown_serializer", "custom_ingredient",
                        "output_components", "empty_output", "empty_ingredient")
                .contains(entry.get("unsupported_reason").getAsString());
    }

    private static void cleanup(GameTestHelper helper, HttpServer endpoint) {
        QuestAuthorityAttestationService.stop(helper.getLevel().getServer());
        endpoint.stop(0);
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new GameTestAssertException(message);
    }
}
