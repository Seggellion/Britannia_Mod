package com.seggellion.britannia_mod.quest.authority;

import com.seggellion.britannia_mod.server.auth.ServerCredentials;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.ByteArrayInputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.zip.GZIPInputStream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class QuestAuthorityAttestationClientTest {
    @Test
    void sessionEpochMustBeAnInteger() {
        byte[] fractional = ("{\"session_id\":\"11111111-2222-4333-8444-555555555555\","
                + "\"epoch\":1.5}").getBytes(StandardCharsets.US_ASCII);
        assertThrows(IllegalArgumentException.class, () -> QuestAuthorityAttestationClient.parseSession(
                new QuestAuthorityAttestationClient.Response(200, fractional, null)));
    }

    @Test
    void opensRailsSessionThenSubmitsSignedGzipEnvelope() throws Exception {
        AtomicReference<Request> session = new AtomicReference<>(), envelope = new AtomicReference<>();
        HttpServer http = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        http.createContext("/api/v2/server_attestations/sessions", exchange ->
                handle(exchange, session, "{\"session_id\":\"11111111-2222-4333-8444-555555555555\",\"epoch\":1}"));
        http.createContext("/api/v2/server_attestations", exchange -> handle(exchange, envelope, "{\"latest\":true}"));
        http.start();
        try {
            UUID serverKey = UUID.fromString("aaaaaaaa-bbbb-4ccc-8ddd-eeeeeeeeeeee");
            URI origin = URI.create("http://127.0.0.1:" + http.getAddress().getPort());
            ServerCredentials credentials = ServerCredentials.forGameTesting(origin, serverKey, "Authority Test");
            QuestAuthorityAttestationClient client = new QuestAuthorityAttestationClient(
                    ignored -> Optional.of(credentials),
                    (ignored, request) -> CompletableFuture.completedFuture(request.get()),
                    com.seggellion.britannia_mod.server.http.CancellableHttpRequest::new);

            var opened = client.openSession(null, "0123456789abcdef0123456789abcdef").join();
            assertEquals(UUID.fromString("11111111-2222-4333-8444-555555555555"),
                    QuestAuthorityAttestationClient.parseSession(opened).sessionId());
            byte[] canonical = "{\"schema\":\"uc-attest/envelope/v1\"}".getBytes(StandardCharsets.US_ASCII);
            assertTrue(client.submit(null, canonical).join().successful());

            assertEquals("/api/v2/server_attestations/sessions", session.get().path());
            assertEquals("/api/v2/server_attestations", envelope.get().path());
            assertEquals("gzip", envelope.get().contentEncoding());
            assertArrayEquals(canonical, new GZIPInputStream(new ByteArrayInputStream(envelope.get().body())).readAllBytes());
            for (Request request : new Request[]{session.get(), envelope.get()}) {
                assertEquals("POST", request.method());
                assertEquals(serverKey.toString(), request.serverKey());
                assertEquals(expectedSignature(request, request.body()), request.signature());
            }
        } finally {
            http.stop(0);
        }
    }

    @Test
    void fetchesCanonicalManifestLargerThanTheFormerSharedResponseCap() throws Exception {
        byte[] manifestBytes = largeCanonicalManifest(10_000);
        assertTrue(manifestBytes.length > QuestAuthorityAttestationClient.MAX_RESPONSE_BYTES,
                "the fixture must cross the former shared 2 MiB cap");
        AtomicReference<Request> manifestRequest = new AtomicReference<>();
        AtomicInteger configuredLimit = new AtomicInteger();
        HttpServer http = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        http.createContext("/api/v2/quest_authority/location_manifest",
                exchange -> handle(exchange, manifestRequest, manifestBytes));
        http.start();
        try {
            UUID serverKey = UUID.fromString("aaaaaaaa-bbbb-4ccc-8ddd-eeeeeeeeeeee");
            URI origin = URI.create("http://127.0.0.1:" + http.getAddress().getPort());
            ServerCredentials credentials = ServerCredentials.forGameTesting(origin, serverKey, "Authority Test");
            QuestAuthorityAttestationClient client = new QuestAuthorityAttestationClient(
                    ignored -> Optional.of(credentials),
                    (ignored, request) -> CompletableFuture.completedFuture(request.get()),
                    (uri, maximum) -> {
                        configuredLimit.set(maximum);
                        return new com.seggellion.britannia_mod.server.http.CancellableHttpRequest(uri, maximum);
                    });

            QuestAuthorityAttestationClient.Response response = client.fetchLocationManifest(null).join();

            assertTrue(response.successful());
            assertArrayEquals(manifestBytes, response.body());
            assertEquals(10_000, QuestLocationManifest.parse(response.body()).locations().size());
            assertEquals(QuestAuthorityAttestationClient.MAX_LOCATION_MANIFEST_RESPONSE_BYTES,
                    configuredLimit.get());
            assertEquals("GET", manifestRequest.get().method());
            assertEquals("/api/v2/quest_authority/location_manifest", manifestRequest.get().path());
            assertEquals(serverKey.toString(), manifestRequest.get().serverKey());
            assertEquals(expectedSignature(manifestRequest.get(), new byte[0]), manifestRequest.get().signature());
        } finally {
            http.stop(0);
        }
    }

    private static void handle(HttpExchange exchange, AtomicReference<Request> captured, String response)
            throws java.io.IOException {
        handle(exchange, captured, response.getBytes(StandardCharsets.UTF_8));
    }

    private static void handle(HttpExchange exchange, AtomicReference<Request> captured, byte[] response)
            throws java.io.IOException {
        byte[] body = exchange.getRequestBody().readAllBytes();
        captured.set(new Request(exchange.getRequestMethod(), exchange.getRequestURI().toString(), body,
                exchange.getRequestHeaders().getFirst("Minecraft-Server-Key"),
                exchange.getRequestHeaders().getFirst("X-Signature-Timestamp"),
                exchange.getRequestHeaders().getFirst("X-Signature-Nonce"),
                exchange.getRequestHeaders().getFirst("X-Signature"),
                exchange.getRequestHeaders().getFirst("Content-Encoding")));
        exchange.sendResponseHeaders(200, response.length);
        exchange.getResponseBody().write(response);
        exchange.close();
    }

    private static byte[] largeCanonicalManifest(int definitionCount) {
        StringBuilder json = new StringBuilder(256 * definitionCount);
        json.append("{\"definitions\":[");
        for (int index = 0; index < definitionCount; index++) {
            if (index > 0) json.append(',');
            json.append("{\"digest\":\"").append("0".repeat(64))
                    .append("\",\"entry\":{\"center\":{\"x\":0,\"y\":0,\"z\":0},")
                    .append("\"dimension_key\":\"minecraft:overworld\",\"key\":\"location\",\"radius\":1},")
                    .append("\"public_id\":\"")
                    .append(String.format("00000000-0000-4000-8000-%012x", index))
                    .append("\",\"revision\":1}");
        }
        json.append("],\"detector_schema_version\":1,\"schema\":\"uc-attest/location-manifest/v1\"}");
        return json.toString().getBytes(StandardCharsets.US_ASCII);
    }

    private static String expectedSignature(Request request, byte[] body) throws Exception {
        String bodyDigest = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(body));
        String canonical = String.join("\n", request.method(), request.path(), request.timestamp(),
                request.nonce(), bodyDigest);
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec("test-only-secret-sentinel".getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return HexFormat.of().formatHex(mac.doFinal(canonical.getBytes(StandardCharsets.UTF_8)));
    }

    private record Request(String method, String path, byte[] body, String serverKey,
                           String timestamp, String nonce, String signature, String contentEncoding) {}
}
