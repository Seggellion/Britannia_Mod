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
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

/** In-world proof that post-datapack server state traverses the authenticated attestation path. */
@GameTestHolder(BritanniaMod.MODID)
@PrefixGameTestTemplate(false)
public final class QuestAuthorityAttestationGameTests {
    private static final String TEMPLATE = "service_npc_spawn_test_empty";
    private static final byte[] LOCATION_MANIFEST = ("{\"canonicalization\":\"uc-attest-json/v1\","
            + "\"detector_schema_version\":1,\"domain\":\"uc-attest/location-manifest/v1\",\"entries\":["
            + "{\"dimension\":\"minecraft:overworld\",\"public_id\":\"gametest_location\","
            + "\"radius\":5,\"x\":0,\"y\":64,\"z\":0}]}").getBytes(StandardCharsets.UTF_8);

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
            byte[] response = exchange.getRequestMethod().equals("GET") ? LOCATION_MANIFEST : "{}".getBytes(StandardCharsets.UTF_8);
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

    private static void poll(GameTestHelper helper, HttpServer endpoint, List<Captured> requests,
                             UUID serverKey, int attempts) {
        if (attempts > 1000) {
            cleanup(helper, endpoint);
            throw new GameTestAssertException("authority attestation did not complete");
        }
        var server = helper.getLevel().getServer();
        if (requests.stream().noneMatch(request -> request.method().equals("POST"))
                || QuestAuthorityAttestationService.acceptedManifestDigest(server).isEmpty()) {
            helper.runAfterDelay(1, () -> poll(helper, endpoint, requests, serverKey, attempts + 1));
            return;
        }
        try {
            check(requests.size() == 2, "expected one manifest GET and one evidence POST");
            Captured get = requests.get(0), post = requests.get(1);
            check(get.method().equals("GET") && get.path().equals("/api/v2/quest_authority/location_manifest"),
                    "location manifest did not use the approved route");
            check(post.method().equals("POST") && post.path().equals("/api/v2/quest_authority/attestations"),
                    "evidence did not use the approved route");
            for (Captured request : requests) {
                check(serverKey.toString().equals(request.headers().get("minecraft-server-key")), "missing server key");
                check(request.headers().get("x-signature") != null, "missing mandatory HMAC signature");
            }

            JsonObject envelope = QuestAuthorityEvidence.parseForTest(post.body());
            check(envelope.get("status").getAsString().equals("attested"), "wrong envelope status");
            JsonObject entity = envelope.getAsJsonObject("entity_snapshot").getAsJsonObject("document");
            String pig = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(EntityType.PIG).toString();
            check(entity.getAsJsonArray("entries").asList().stream().anyMatch(value -> value.getAsString().equals(pig)),
                    "live entity registry was not captured");
            check(envelope.getAsJsonObject("entity_snapshot").get("digest").getAsString()
                    .equals(QuestAuthorityJson.sha256(entity)), "entity digest differs from canonical content");

            JsonObject recipe = envelope.getAsJsonObject("recipe_snapshot").getAsJsonObject("document");
            check(recipe.getAsJsonArray("entries").size() == server.getRecipeManager().getRecipes().size(),
                    "recipe snapshot omitted a RecipeManager entry");
            check(recipe.getAsJsonArray("entries").asList().stream()
                            .map(value -> value.getAsJsonObject()).allMatch(QuestAuthorityAttestationGameTests::validRecipeEntry),
                    "a live recipe lacked either a behavior fingerprint or a bounded unsupported reason");
            check(hasUnsupported(recipe, "britannia_mod:plaster_from_limestone")
                            && hasUnsupported(recipe, "britannia_mod:stone_from_cobblestone"),
                    "graded-stone dynamic recipes were asserted as ordinary fixed behavior");

            JsonObject location = envelope.getAsJsonObject("location_manifest");
            QuestLocationManifest parsed = QuestLocationManifest.parse(LOCATION_MANIFEST);
            check(location.get("manifest_digest").getAsString().equals(parsed.digest()),
                    "location attestation is not the exact Rails manifest digest");
            check(QuestAuthorityAttestationService.contains(server, "gametest_location", helper.getLevel().dimension(),
                            new Vec3(3, 1000, 4)), "detector v1 did not include its horizontal boundary");
            check(!QuestAuthorityAttestationService.contains(server, "gametest_location",
                            net.minecraft.world.level.Level.NETHER, Vec3.ZERO), "detector v1 crossed dimensions");

            JsonObject capabilities = envelope.getAsJsonObject("capabilities").getAsJsonObject("document");
            check(capabilities.getAsJsonObject("dialogue").get("schema").getAsString()
                            .equals(QuestAuthorityCapabilities.DIALOGUE_SCHEMA), "dialogue schema missing");
            check(capabilities.getAsJsonObject("dialogue").get("command").getAsString()
                            .equals(QuestAuthorityCapabilities.DIALOGUE_COMMAND), "dialogue command missing");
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
                .anyMatch(entry -> entry.get("id").getAsString().equals(id) && entry.has("unsupported"));
    }

    private static boolean validRecipeEntry(JsonObject entry) {
        boolean fingerprint = entry.has("behavior_fingerprint")
                && entry.get("behavior_fingerprint").getAsString().matches("[0-9a-f]{64}");
        boolean unsupported = entry.has("unsupported") && switch (entry.get("unsupported").getAsString()) {
            case "unregistered_recipe_kind", "no_declared_ingredients", "unsupported_ingredient",
                    "undeclared_resolver_version", "dynamic_output", "no_declared_output", "invalid_output" -> true;
            default -> false;
        };
        return fingerprint != unsupported;
    }

    private static void cleanup(GameTestHelper helper, HttpServer endpoint) {
        QuestAuthorityAttestationService.stop(helper.getLevel().getServer());
        endpoint.stop(0);
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new GameTestAssertException(message);
    }
}
