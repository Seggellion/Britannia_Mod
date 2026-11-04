package com.seggellion.britannia_mod.quest.authority;

import com.seggellion.britannia_mod.server.auth.ServerCredentials;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class QuestAuthorityAttestationClientTest {
    @Test
    void submitUsesServerKeyAndEndpointLocalHmacOverExactCanonicalBytes() throws Exception {
        AtomicReference<Request> captured = new AtomicReference<>();
        HttpServer http = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        http.createContext("/api/v2/quest_authority/attestations", exchange -> handle(exchange, captured));
        http.start();
        try {
            UUID serverKey = UUID.fromString("11111111-2222-4333-8444-555555555555");
            URI origin = URI.create("http://127.0.0.1:" + http.getAddress().getPort());
            ServerCredentials credentials = ServerCredentials.forGameTesting(origin, serverKey, "Authority Test");
            QuestAuthorityAttestationClient client = new QuestAuthorityAttestationClient(
                    ignored -> Optional.of(credentials),
                    (ignored, request) -> CompletableFuture.completedFuture(request.get()),
                    com.seggellion.britannia_mod.server.http.CancellableHttpRequest::new);
            byte[] body = "{\"canonicalization\":\"uc-attest-json/v1\"}".getBytes(StandardCharsets.UTF_8);

            QuestAuthorityAttestationClient.Response response = client.submit(null, body).join();
            assertTrue(response.successful());
            Request request = captured.get();
            assertEquals("POST", request.method());
            assertEquals("/api/v2/quest_authority/attestations", request.path());
            assertArrayEquals(body, request.body());
            assertEquals(serverKey.toString(), request.serverKey());
            assertEquals("Authority Test", request.shard());
            assertEquals(expectedSignature(request, body), request.signature());
        } finally {
            http.stop(0);
        }
    }

    private static void handle(HttpExchange exchange, AtomicReference<Request> captured) throws java.io.IOException {
        byte[] body = exchange.getRequestBody().readAllBytes();
        captured.set(new Request(exchange.getRequestMethod(), exchange.getRequestURI().toString(), body,
                exchange.getRequestHeaders().getFirst("Minecraft-Server-Key"),
                exchange.getRequestHeaders().getFirst("Shard-Name"),
                exchange.getRequestHeaders().getFirst("X-Signature-Timestamp"),
                exchange.getRequestHeaders().getFirst("X-Signature-Nonce"),
                exchange.getRequestHeaders().getFirst("X-Signature")));
        byte[] answer = "{}".getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(200, answer.length);
        exchange.getResponseBody().write(answer);
        exchange.close();
    }

    private static String expectedSignature(Request request, byte[] body) throws Exception {
        String bodyDigest = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(body));
        String canonical = String.join("\n", request.method(), request.path(), request.timestamp(),
                request.nonce(), bodyDigest);
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec("test-only-secret-sentinel".getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return HexFormat.of().formatHex(mac.doFinal(canonical.getBytes(StandardCharsets.UTF_8)));
    }

    private record Request(String method, String path, byte[] body, String serverKey, String shard,
                           String timestamp, String nonce, String signature) {}
}
