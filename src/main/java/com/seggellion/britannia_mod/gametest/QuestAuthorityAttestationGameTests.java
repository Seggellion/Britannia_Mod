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
    private static final byte[] LOCATION_MANIFEST = ("{\"canonicalization\":\"uc-attest-json/v1\","
            + "\"detector_schema_version\":1,\"domain\":\"uc-attest/location-manifest/v1\",\"entries\":["
            + "{\"dimension\":\"minecraft:overworld\",\"public_id\":\"gametest_location\","
            + "\"radius\":5,\"x\":0,\"y\":64,\"z\":0}]}").getBytes(StandardCharsets.UTF_8);
    private static final byte[] SESSION_RESPONSE = ("{\"session_id\":"
            + "\"11111111-2222-4333-8444-555555555555\",\"epoch\":1}").getBytes(StandardCharsets.UTF_8);

    private QuestAuthorityAttestationGameTests() {}

    record Captured(String method, String path, Map<String, String> headers, byte[] body) {}

    @GameTest(template = TEMPLATE, batch = "quest_authority_attestation", timeoutTicks = 1200)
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
        poll(helper, endpoint, requests, serverKey, 0);
    }

    @GameTest(template = TEMPLATE, batch = "quest_authority_attestation_lifecycle", timeoutTicks = 1200)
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
                heartbeatRequests, heartbeatFieldsValid, 0);
    }

    @GameTest(template = TEMPLATE, batch = "quest_authority_attestation_superseded", timeoutTicks = 1200)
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
        awaitSupersededRecovery(helper, endpoint, requests, sessions, client, dropStopping, 0);
    }

    @GameTest(template = TEMPLATE, batch = "quest_authority_attestation_deferred_superseded", timeoutTicks = 1200)
    public static void supersededSessionClearsDeferredReloadLifecycle(GameTestHelper helper) {
        List<Captured> requests = new CopyOnWriteArrayList<>();
        AtomicInteger sessions = new AtomicInteger();
        AtomicInteger reloadAttempts = new AtomicInteger();
        HttpServer endpoint;
        try {
            endpoint = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        } catch (java.io.IOException failure) {
            throw new GameTestAssertException("deferred supersession endpoint: " + failure.getMessage());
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
                String id = epoch == 1 ? "11111111-2222-4333-8444-555555555555"
                        : "22222222-3333-4444-8555-666666666666";
                response = ("{\"session_id\":\"" + id + "\",\"epoch\":" + epoch + "}")
                        .getBytes(StandardCharsets.UTF_8);
            } else if (captured.method().equals("GET")) {
                response = LOCATION_MANIFEST;
            } else if ("reloading".equals(envelopeStatus(captured))) {
                int attempt = reloadAttempts.incrementAndGet();
                if (attempt == 1) {
                    exchange.close();
                    return;
                }
                if (attempt == 2) {
                    status = 409;
                    response = "{\"error\":\"session_superseded\"}".getBytes(StandardCharsets.UTF_8);
                } else {
                    response = "{\"latest\":true}".getBytes(StandardCharsets.UTF_8);
                }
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
                "Authority Deferred Supersession GameTest Shard");
        QuestAuthorityAttestationClient client = new QuestAuthorityAttestationClient(
                ignored -> Optional.of(credentials),
                com.seggellion.britannia_mod.server.http.ServerHttpExecutor::submit,
                com.seggellion.britannia_mod.server.http.CancellableHttpRequest::new);
        QuestAuthorityAttestationService.startForGameTesting(server, client);
        awaitInitialAttestationForDeferredSupersession(helper, endpoint, requests, sessions, reloadAttempts, 0);
    }

    private static void awaitInitialAttestationForDeferredSupersession(
            GameTestHelper helper, HttpServer endpoint, List<Captured> requests,
            AtomicInteger sessions, AtomicInteger reloadAttempts, int attempts) {
        if (attempts > 400) failLifecycle(helper, endpoint, "initial deferred-supersession attestation missing");
        var server = helper.getLevel().getServer();
        if (!QuestAuthorityAttestationService.admissionsAllowed(server)) {
            helper.runAfterDelay(1, () -> awaitInitialAttestationForDeferredSupersession(
                    helper, endpoint, requests, sessions, reloadAttempts, attempts + 1));
            return;
        }
        CompletableFuture<Boolean> fence = QuestAuthorityAttestationService.beforeDatapackReload(server);
        awaitDeferredFenceSupersession(helper, endpoint, requests, sessions, reloadAttempts, fence, 0);
    }

    private static void awaitDeferredFenceSupersession(
            GameTestHelper helper, HttpServer endpoint, List<Captured> requests,
            AtomicInteger sessions, AtomicInteger reloadAttempts, CompletableFuture<Boolean> fence, int attempts) {
        if (attempts > 400) failLifecycle(helper, endpoint, "reload fence did not defer before supersession");
        if (!fence.isDone()) {
            helper.runAfterDelay(1, () -> awaitDeferredFenceSupersession(
                    helper, endpoint, requests, sessions, reloadAttempts, fence, attempts + 1));
            return;
        }
        check(!Boolean.TRUE.equals(fence.join()), "lost reload fence unexpectedly opened");
        QuestAuthorityAttestationService.tick(helper.getLevel().getServer());
        awaitCleanReplacementEpoch(helper, endpoint, requests, sessions, reloadAttempts, 0);
    }

    private static void awaitCleanReplacementEpoch(
            GameTestHelper helper, HttpServer endpoint, List<Captured> requests,
            AtomicInteger sessions, AtomicInteger reloadAttempts, int attempts) {
        if (attempts > 400) failLifecycle(helper, endpoint, "deferred supersession did not open a clean epoch");
        var server = helper.getLevel().getServer();
        QuestAuthorityAttestationService.tick(server);
        if (sessions.get() < 2 || !QuestAuthorityAttestationService.admissionsAllowed(server)) {
            helper.runAfterDelay(1, () -> awaitCleanReplacementEpoch(
                    helper, endpoint, requests, sessions, reloadAttempts, attempts + 1));
            return;
        }
        check(sessions.get() == 2, "deferred supersession opened more than one replacement epoch");
        check(reloadAttempts.get() == 2, "old reload envelope was not retried exactly once before supersession");
        List<JsonObject> envelopes = requests.stream().map(QuestAuthorityAttestationGameTests::envelopeOrNull)
                .filter(java.util.Objects::nonNull).toList();
        check(envelopes.stream().noneMatch(envelope -> "failed".equals(envelope.get("status").getAsString())),
                "replacement epoch inherited a stale fence failure");
        check(envelopes.stream().filter(envelope -> "reloading".equals(envelope.get("status").getAsString()))
                        .allMatch(envelope -> "11111111-2222-4333-8444-555555555555".equals(
                                envelope.get("session_id").getAsString())),
                "replacement epoch inherited the old deferred reload");
        CompletableFuture<Boolean> replacementFence = QuestAuthorityAttestationService.beforeDatapackReload(server);
        awaitReplacementFence(helper, endpoint, requests, sessions, reloadAttempts, replacementFence, 0);
    }

    private static void awaitReplacementFence(
            GameTestHelper helper, HttpServer endpoint, List<Captured> requests,
            AtomicInteger sessions, AtomicInteger reloadAttempts,
            CompletableFuture<Boolean> replacementFence, int attempts) {
        if (attempts > 400) failLifecycle(helper, endpoint, "replacement epoch reload fence was not acknowledged");
        if (!replacementFence.isDone()) {
            helper.runAfterDelay(1, () -> awaitReplacementFence(
                    helper, endpoint, requests, sessions, reloadAttempts, replacementFence, attempts + 1));
            return;
        }
        check(Boolean.TRUE.equals(replacementFence.join()), "replacement epoch reload fence was rejected");
        check(reloadAttempts.get() == 3, "replacement epoch did not send exactly one fresh reload fence");
        check(requests.stream().map(QuestAuthorityAttestationGameTests::envelopeOrNull)
                        .filter(java.util.Objects::nonNull)
                        .noneMatch(envelope -> "failed".equals(envelope.get("status").getAsString())),
                "replacement fence emitted the old epoch's fence_unacknowledged failure");
        QuestAuthorityAttestationService.datapacksReloaded(helper.getLevel().getServer());
        awaitReplacementReattestation(helper, endpoint, requests, sessions, 0);
    }

    private static void awaitReplacementReattestation(
            GameTestHelper helper, HttpServer endpoint, List<Captured> requests,
            AtomicInteger sessions, int attempts) {
        if (attempts > 400) failLifecycle(helper, endpoint, "replacement epoch did not re-attest after reload");
        long replacementAttestations = requests.stream().map(QuestAuthorityAttestationGameTests::envelopeOrNull)
                .filter(java.util.Objects::nonNull)
                .filter(envelope -> "attested".equals(envelope.get("status").getAsString()))
                .filter(envelope -> "22222222-3333-4444-8555-666666666666".equals(
                        envelope.get("session_id").getAsString())).count();
        if (replacementAttestations < 2 || !QuestAuthorityAttestationService.admissionsAllowed(
                helper.getLevel().getServer())) {
            helper.runAfterDelay(1, () -> awaitReplacementReattestation(
                    helper, endpoint, requests, sessions, attempts + 1));
            return;
        }
        check(sessions.get() == 2, "replacement reload unexpectedly opened another session");
        cleanup(helper, endpoint);
        helper.succeed();
    }

    private static void awaitSupersededRecovery(GameTestHelper helper, HttpServer endpoint, List<Captured> requests,
                                                AtomicInteger sessions, QuestAuthorityAttestationClient client,
                                                AtomicBoolean dropStopping,
                                                int attempts) {
        if (attempts > 400) failLifecycle(helper, endpoint, "superseded session did not recover");
        if (!QuestAuthorityAttestationService.admissionsAllowed(helper.getLevel().getServer())) {
            helper.runAfterDelay(1, () -> awaitSupersededRecovery(
                    helper, endpoint, requests, sessions, client, dropStopping, attempts + 1));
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
        awaitUnfencedReloadRecovery(helper, endpoint, requests, sessions, client, dropStopping, 0);
    }

    private static void awaitUnfencedReloadRecovery(GameTestHelper helper, HttpServer endpoint,
                                                    List<Captured> requests, AtomicInteger sessions,
                                                    QuestAuthorityAttestationClient client,
                                                    AtomicBoolean dropStopping, int attempts) {
        if (attempts > 400) failLifecycle(helper, endpoint, "unfenced reload did not fail and re-attest");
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
                    helper, endpoint, requests, sessions, client, dropStopping, attempts + 1));
            return;
        }
        check(requests.stream().noneMatch(request -> "stopping".equals(envelopeStatus(request))),
                "crash simulation unexpectedly reported a graceful stop");
        QuestAuthorityAttestationService.stop(helper.getLevel().getServer());
        QuestAuthorityAttestationService.startForGameTesting(helper.getLevel().getServer(), client);
        awaitCrashRestart(helper, endpoint, requests, sessions, dropStopping, 0);
    }

    private static void awaitCrashRestart(GameTestHelper helper, HttpServer endpoint, List<Captured> requests,
                                          AtomicInteger sessions, AtomicBoolean dropStopping, int attempts) {
        if (attempts > 400) failLifecycle(helper, endpoint, "crashed process did not open and attest a new session");
        if (sessions.get() < 3 || !QuestAuthorityAttestationService.admissionsAllowed(helper.getLevel().getServer())) {
            helper.runAfterDelay(1, () -> awaitCrashRestart(
                    helper, endpoint, requests, sessions, dropStopping, attempts + 1));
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
        awaitTimedOutStop(helper, endpoint, requests, timedStop, 0);
    }

    private static void awaitTimedOutStop(GameTestHelper helper, HttpServer endpoint, List<Captured> requests,
                                          CompletableFuture<Void> timedStop, int attempts) {
        if (attempts > 400) failLifecycle(helper, endpoint, "unacknowledged graceful stop exceeded its bound");
        if (!timedStop.isDone()) {
            helper.runAfterDelay(1, () -> awaitTimedOutStop(helper, endpoint, requests, timedStop, attempts + 1));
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
                                                          int attempts) {
        var server = helper.getLevel().getServer();
        if (attempts > 400) failLifecycle(helper, endpoint, "initial attestation was not acknowledged");
        if (!QuestAuthorityAttestationService.admissionsAllowed(server)) {
            helper.runAfterDelay(1, () -> awaitInitialLifecycleAttestation(
                    helper, endpoint, requests, acknowledgeReload, credentials,
                    heartbeatRequests, heartbeatFieldsValid, attempts + 1));
            return;
        }
        Captured retained = requests.stream().filter(request -> "attested".equals(envelopeStatus(request)))
                .findFirst().orElseThrow(() -> new GameTestAssertException("initial envelope missing"));
        ServerHeartbeatService.detachedForGameTesting(server, credentials).onTick();
        awaitHeartbeatReplay(helper, endpoint, requests, acknowledgeReload, retained,
                heartbeatRequests, heartbeatFieldsValid, 0);
    }

    private static void awaitHeartbeatReplay(GameTestHelper helper, HttpServer endpoint, List<Captured> requests,
                                             AtomicBoolean acknowledgeReload, Captured retained,
                                             AtomicInteger heartbeatRequests,
                                             AtomicBoolean heartbeatFieldsValid, int attempts) {
        if (attempts > 200) failLifecycle(helper, endpoint, "inconsistent heartbeat did not replay evidence");
        long attestations = requests.stream().filter(request -> "attested".equals(envelopeStatus(request))).count();
        if (attestations < 2) {
            QuestAuthorityAttestationService.tick(helper.getLevel().getServer());
            helper.runAfterDelay(1, () -> awaitHeartbeatReplay(
                    helper, endpoint, requests, acknowledgeReload, retained,
                    heartbeatRequests, heartbeatFieldsValid, attempts + 1));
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
                helper, endpoint, requests, acknowledgeReload, fence, 0));
    }

    private static void awaitRejectedReload(GameTestHelper helper, HttpServer endpoint, List<Captured> requests,
                                            AtomicBoolean acknowledgeReload, CompletableFuture<Boolean> fence,
                                            int attempts) {
        if (attempts > 400) failLifecycle(helper, endpoint, "unacknowledged reload was not deferred after 10 seconds");
        long reloads = requests.stream().filter(request -> "reloading".equals(envelopeStatus(request))).count();
        if (reloads == 0) {
            helper.runAfterDelay(1, () -> awaitRejectedReload(
                    helper, endpoint, requests, acknowledgeReload, fence, attempts + 1));
            return;
        }
        if (!fence.isDone()) {
            helper.runAfterDelay(1, () -> awaitRejectedReload(
                    helper, endpoint, requests, acknowledgeReload, fence, attempts + 1));
            return;
        }
        check(!Boolean.TRUE.equals(fence.join()), "never-acknowledged reload fence unexpectedly opened");
        acknowledgeReload.set(true);
        awaitDeferredReloadRecovery(helper, endpoint, requests, 0);
    }

    private static void awaitDeferredReloadRecovery(GameTestHelper helper, HttpServer endpoint,
                                                    List<Captured> requests, int attempts) {
        if (attempts > 600) failLifecycle(helper, endpoint, "deferred reload did not recover");
        QuestAuthorityAttestationService.tick(helper.getLevel().getServer());
        boolean fenceFailure = requests.stream().map(QuestAuthorityAttestationGameTests::envelopeOrNull)
                .filter(java.util.Objects::nonNull).anyMatch(envelope -> "failed".equals(
                        envelope.get("status").getAsString()) && "fence_unacknowledged".equals(
                        envelope.get("failure_reason").getAsString()));
        if (!fenceFailure || !QuestAuthorityAttestationService.admissionsAllowed(helper.getLevel().getServer())) {
            helper.runAfterDelay(1, () -> awaitDeferredReloadRecovery(
                    helper, endpoint, requests, attempts + 1));
            return;
        }
        check(requests.stream().filter(request -> "reloading".equals(envelopeStatus(request))).count() >= 3,
                "deferred reload did not fence again after reporting its unacknowledged fence");
        CompletableFuture<Boolean> stopping = QuestAuthorityAttestationService.stopping(helper.getLevel().getServer());
        awaitStoppingAcknowledgement(helper, endpoint, requests, stopping, 0);
    }

    private static void awaitPostReloadAttestation(GameTestHelper helper, HttpServer endpoint,
                                                   List<Captured> requests, int attempts) {
        if (attempts > 400) failLifecycle(helper, endpoint, "post-reload evidence was not acknowledged");
        if (!QuestAuthorityAttestationService.admissionsAllowed(helper.getLevel().getServer())) {
            helper.runAfterDelay(1, () -> awaitPostReloadAttestation(helper, endpoint, requests, attempts + 1));
            return;
        }
        check(requests.stream().filter(request -> "attested".equals(envelopeStatus(request))).count() >= 3,
                "post-reload content was not freshly attested");
        CompletableFuture<Boolean> stopping = QuestAuthorityAttestationService.stopping(helper.getLevel().getServer());
        awaitStoppingAcknowledgement(helper, endpoint, requests, stopping, 0);
    }

    private static void awaitStoppingAcknowledgement(GameTestHelper helper, HttpServer endpoint,
                                                     List<Captured> requests, CompletableFuture<Boolean> stopping,
                                                     int attempts) {
        if (attempts > 200) failLifecycle(helper, endpoint, "stopping sequence was not acknowledged");
        if (!stopping.isDone()) {
            helper.runAfterDelay(1, () -> awaitStoppingAcknowledgement(
                    helper, endpoint, requests, stopping, attempts + 1));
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

    private static void poll(GameTestHelper helper, HttpServer endpoint, List<Captured> requests,
                             UUID serverKey, int attempts) {
        if (attempts > 1000) {
            cleanup(helper, endpoint);
            throw new GameTestAssertException("authority attestation did not complete");
        }
        var server = helper.getLevel().getServer();
        if (requests.stream().filter(request -> request.method().equals("POST")).count() < 2
                || QuestAuthorityAttestationService.acceptedManifestDigest(server).isEmpty()) {
            helper.runAfterDelay(1, () -> poll(helper, endpoint, requests, serverKey, attempts + 1));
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
            check(hasUnsupported(recipe, "britannia_mod:plaster_from_limestone")
                            && hasUnsupported(recipe, "britannia_mod:stone_from_cobblestone"),
                    "graded-stone dynamic recipes were asserted as ordinary fixed behavior");

            JsonObject location = sections.getAsJsonObject("location_manifest");
            QuestLocationManifest parsed = QuestLocationManifest.parse(LOCATION_MANIFEST);
            check(location.get("manifest_digest").getAsString().equals(parsed.digest()),
                    "location attestation is not the exact Rails manifest digest");
            check(QuestAuthorityAttestationService.contains(server, "gametest_location", helper.getLevel().dimension(),
                            new Vec3(3, 1000, 4)), "detector v1 did not include its horizontal boundary");
            check(!QuestAuthorityAttestationService.contains(server, "gametest_location",
                            net.minecraft.world.level.Level.NETHER, Vec3.ZERO), "detector v1 crossed dimensions");

            JsonObject dialogue = sections.getAsJsonObject("dialogue");
            JsonObject capabilities = sections.getAsJsonObject("capabilities");
            check(dialogue.get("schema").getAsString().equals(QuestAuthorityCapabilities.DIALOGUE_SCHEMA),
                    "dialogue schema missing");
            check(capabilities.getAsJsonArray("tokens").asList().stream().anyMatch(value -> value.getAsString()
                            .equals(QuestAuthorityCapabilities.DIALOGUE_COMMAND)), "dialogue command missing");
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

    private static boolean validRecipeEntry(JsonObject entry) {
        if (!entry.has("id") || !entry.has("serializer") || !entry.has("support")) return false;
        if (entry.get("support").getAsString().equals("supported")) {
            return entry.has("output") && (entry.has("shape") || entry.has("inputs") || entry.has("roles"));
        }
        return entry.get("support").getAsString().equals("unsupported") && entry.has("unsupported_reason")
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
