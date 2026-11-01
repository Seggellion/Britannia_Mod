package com.seggellion.britannia_mod.quest.equipment;

import com.seggellion.britannia_mod.server.auth.ServerCredentials;
import com.seggellion.britannia_mod.server.auth.ServerCredentialsTestFactory;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Real loopback HTTP proof for the authenticated equipment-reissue request. */
class QuestEquipmentReissueServiceHttpTest {
    private static final UUID PLAYER = UUID.fromString("069a79f4-44e9-4726-a5be-fca90e38aaf5");
    private static final UUID REQUEST = UUID.fromString("b8cc2fb8-cc9e-4d11-8675-9d48f462dd61");
    private static final String SECRET = "reissue-test-secret";

    private final CopyOnWriteArrayList<Captured> captured = new CopyOnWriteArrayList<>();
    private HttpServer server;

    record Captured(String method, String path, Map<String, String> headers, byte[] body) {}

    @AfterEach
    void stopServer() {
        if (server != null) server.stop(0);
    }

    @Test
    void sendsConfiguredServerKeyWithShardCredentialsAndBodySignature() throws Exception {
        startServer();
        UUID serverKey = UUID.fromString("16ddd811-950f-438a-ae51-73f9cb28e595");
        ServerCredentials credentials = ServerCredentialsTestFactory.create(
                origin(), serverKey, "Reissue Test Shard", SECRET);

        QuestEquipmentReissueService.Answer answer = QuestEquipmentReissueService.postForTesting(
                PLAYER, "rowan_farming_3", "britannia_mod:farming_hoe", false, REQUEST, credentials);

        assertFalse(answer.granted());
        assertEquals("limit_reached", answer.error());
        assertEquals(1, captured.size());
        Captured request = captured.getFirst();
        assertEquals("POST", request.method());
        assertEquals("/api/v2/quest_equipment_reissues", request.path());
        assertEquals("Reissue Test Shard", request.headers().get("shard-name"));
        assertEquals(SECRET, request.headers().get("shard-secret"));
        assertEquals(serverKey.toString(), request.headers().get("minecraft-server-key"));
        assertNotNull(request.headers().get("x-signature-timestamp"));
        assertNotNull(request.headers().get("x-signature-nonce"));
        assertEquals(expectedSignature(request), request.headers().get("x-signature"));
        String body = new String(request.body(), StandardCharsets.UTF_8);
        assertTrue(body.contains(PLAYER.toString()));
        assertFalse(body.contains(SECRET));
        assertFalse(body.contains(serverKey.toString()));
    }

    @Test
    void missingServerKeyFailsClosedBeforeAnyRequestReachesTheEndpoint() throws Exception {
        startServer();
        ServerCredentials credentials = ServerCredentialsTestFactory.create(
                origin(), null, "Reissue Test Shard", SECRET);

        QuestEquipmentReissueService.Answer answer = QuestEquipmentReissueService.postForTesting(
                PLAYER, "rowan_farming_3", "britannia_mod:farming_hoe", false, REQUEST, credentials);

        assertFalse(answer.granted());
        assertEquals(credentials.minecraftServerKeyUnavailableCode(), answer.error());
        assertTrue(captured.isEmpty());
    }

    private void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", this::handle);
        server.start();
    }

    private URI origin() {
        return URI.create("http://127.0.0.1:" + server.getAddress().getPort());
    }

    private void handle(HttpExchange exchange) throws IOException {
        Map<String, String> headers = new java.util.HashMap<>();
        exchange.getRequestHeaders().forEach(
                (name, values) -> headers.put(name.toLowerCase(), values.getFirst()));
        captured.add(new Captured(exchange.getRequestMethod(), exchange.getRequestURI().getRawPath(),
                headers, exchange.getRequestBody().readAllBytes()));
        byte[] response = "{\"error\":\"limit_reached\"}".getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(409, response.length);
        exchange.getResponseBody().write(response);
        exchange.close();
    }

    private static String expectedSignature(Captured request) throws Exception {
        String canonical = String.join("\n", request.method(), request.path(),
                request.headers().get("x-signature-timestamp"),
                request.headers().get("x-signature-nonce"),
                HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(request.body())));
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return HexFormat.of().formatHex(mac.doFinal(canonical.getBytes(StandardCharsets.UTF_8)));
    }
}
