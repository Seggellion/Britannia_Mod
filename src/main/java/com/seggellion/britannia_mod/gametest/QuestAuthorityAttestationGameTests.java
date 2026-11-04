package com.seggellion.britannia_mod.gametest;

import com.google.gson.JsonObject;
import com.seggellion.britannia_mod.BritanniaMod;
import com.seggellion.britannia_mod.quest.authority.QuestAuthorityAttestationClient;
import com.seggellion.britannia_mod.quest.authority.QuestAuthorityAttestationService;
import com.seggellion.britannia_mod.quest.authority.QuestAuthorityCapabilities;
import com.seggellion.britannia_mod.quest.authority.QuestAuthorityEvidence;
import com.seggellion.britannia_mod.quest.authority.QuestAuthorityJson;
import com.seggellion.britannia_mod.quest.authority.QuestAuthoritySnapshot;
import com.seggellion.britannia_mod.quest.authority.QuestLocationManifest;
import com.seggellion.britannia_mod.server.auth.ServerCredentials;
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
            if (captured.path().endsWith("/sessions")) response = SESSION_RESPONSE;
            else if (captured.method().equals("GET")) response = LOCATION_MANIFEST;
            else if ("reloading".equals(envelopeStatus(captured)) && !acknowledgeReload.get()) {
                response = "{\"latest\":false}".getBytes(StandardCharsets.UTF_8);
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
        awaitInitialLifecycleAttestation(helper, endpoint, requests, acknowledgeReload, 0);
    }

    private static void awaitInitialLifecycleAttestation(GameTestHelper helper, HttpServer endpoint,
                                                          List<Captured> requests,
                                                          AtomicBoolean acknowledgeReload, int attempts) {
        var server = helper.getLevel().getServer();
        if (attempts > 400) failLifecycle(helper, endpoint, "initial attestation was not acknowledged");
        if (!QuestAuthorityAttestationService.admissionsAllowed(server)) {
            helper.runAfterDelay(1, () -> awaitInitialLifecycleAttestation(
                    helper, endpoint, requests, acknowledgeReload, attempts + 1));
            return;
        }
        Captured retained = requests.stream().filter(request -> "attested".equals(envelopeStatus(request)))
                .findFirst().orElseThrow(() -> new GameTestAssertException("initial envelope missing"));
        QuestAuthorityAttestationService.Heartbeat heartbeat = QuestAuthorityAttestationService.heartbeat(server)
                .orElseThrow(() -> new GameTestAssertException("acknowledged heartbeat fields missing"));
        QuestAuthorityAttestationService.heartbeatResponse(server, false, heartbeat.sequence());
        QuestAuthorityAttestationService.tick(server);
        awaitHeartbeatReplay(helper, endpoint, requests, acknowledgeReload, retained, attempts, 0);
    }

    private static void awaitHeartbeatReplay(GameTestHelper helper, HttpServer endpoint, List<Captured> requests,
                                             AtomicBoolean acknowledgeReload, Captured retained,
                                             int priorAttempts, int attempts) {
        if (attempts > 200) failLifecycle(helper, endpoint, "inconsistent heartbeat did not replay evidence");
        long attestations = requests.stream().filter(request -> "attested".equals(envelopeStatus(request))).count();
        if (attestations < 2) {
            QuestAuthorityAttestationService.tick(helper.getLevel().getServer());
            helper.runAfterDelay(1, () -> awaitHeartbeatReplay(
                    helper, endpoint, requests, acknowledgeReload, retained, priorAttempts, attempts + 1));
            return;
        }
        Captured replay = requests.stream().filter(request -> "attested".equals(envelopeStatus(request)))
                .skip(1).findFirst().orElseThrow();
        check(java.util.Arrays.equals(retained.body(), replay.body()),
                "heartbeat recovery did not replay the exact retained gzip bytes");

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
        if (attempts > 200) failLifecycle(helper, endpoint, "unacknowledged reload was not submitted");
        long reloads = requests.stream().filter(request -> "reloading".equals(envelopeStatus(request))).count();
        if (reloads == 0) {
            helper.runAfterDelay(1, () -> awaitRejectedReload(
                    helper, endpoint, requests, acknowledgeReload, fence, attempts + 1));
            return;
        }
        check(!fence.isDone(), "reload fence opened after Rails rejected the sequence");
        acknowledgeReload.set(true);
        awaitReloadAcknowledgement(helper, endpoint, requests, fence, 0);
    }

    private static void awaitReloadAcknowledgement(GameTestHelper helper, HttpServer endpoint,
                                                   List<Captured> requests, CompletableFuture<Boolean> fence,
                                                   int attempts) {
        if (attempts > 400) failLifecycle(helper, endpoint, "lost reload response was not retried");
        QuestAuthorityAttestationService.tick(helper.getLevel().getServer());
        if (!fence.isDone()) {
            helper.runAfterDelay(1, () -> awaitReloadAcknowledgement(helper, endpoint, requests, fence, attempts + 1));
            return;
        }
        check(Boolean.TRUE.equals(fence.join()), "acknowledged reload fence remained closed");
        check(requests.stream().filter(request -> "reloading".equals(envelopeStatus(request))).count() >= 2,
                "reload sequence was not retried after the lost acknowledgement");
        QuestAuthorityAttestationService.datapacksReloaded(helper.getLevel().getServer());
        awaitPostReloadAttestation(helper, endpoint, requests, 0);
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

    private static String envelopeStatus(Captured request) {
        if (!request.method().equals("POST") || !request.path().equals("/api/v2/server_attestations")) return null;
        try {
            byte[] canonical = new GZIPInputStream(new ByteArrayInputStream(request.body())).readAllBytes();
            return QuestAuthorityEvidence.parseForTest(canonical).get("status").getAsString();
        } catch (java.io.IOException | RuntimeException malformed) {
            throw new GameTestAssertException("invalid gzip envelope: " + malformed.getMessage());
        }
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
            check(envelope.has("content_digest"), "content digest missing");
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
