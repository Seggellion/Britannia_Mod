package com.seggellion.britannia_mod.server.health;

import com.seggellion.britannia_mod.server.auth.ServerCredentials;
import com.seggellion.britannia_mod.server.auth.ServerCredentialsTestFactory;
import com.seggellion.britannia_mod.server.http.CancellableHttpRequest;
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
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Real loopback HTTP round trips: exact path, headers, body bytes and an independently recomputed HMAC. */
class ServerHeartbeatClientTest {
    private static final byte[] BODY = "{\"player_count\":0,\"max_players\":20}".getBytes(StandardCharsets.UTF_8);

    private HttpServer server;
    private final List<Captured> captured = new CopyOnWriteArrayList<>();

    record Captured(String method, String path, Map<String, String> headers, byte[] body) {}

    @AfterEach
    void stopServer() {
        if (server != null) server.stop(0);
    }

    @Test
    void sendsOneSignedPostWithTheExactBodyAndAllCredentialHeaders() throws Exception {
        UUID serverKey = UUID.randomUUID();
        respondWith(200, "{\"status\":\"accepted\",\"received_at\":\"2026-10-24T18:00:00.000Z\"}", Map.of());
        long before = System.currentTimeMillis() / 1000;

        ServerHeartbeatClient.Result result = client(credentials(serverKey)).send(null, BODY).get(5, TimeUnit.SECONDS);

        assertEquals(new ServerHeartbeatClient.Accepted(false), result);
        assertEquals(1, captured.size());
        Captured request = captured.getFirst();
        assertEquals("POST", request.method());
        assertEquals("/api/server_heartbeat", request.path());
        assertArrayEquals(BODY, request.body());
        assertEquals("Britannia", request.headers().get("shard-name"));
        assertEquals("test-only-secret-sentinel", request.headers().get("shard-secret"));
        assertEquals(serverKey.toString(), request.headers().get("minecraft-server-key"));
        assertEquals("application/json", request.headers().get("content-type"));
        assertEquals("application/json", request.headers().get("accept"));

        long timestamp = Long.parseLong(request.headers().get("x-signature-timestamp"));
        assertTrue(Math.abs(timestamp - before) <= 5, "timestamp is current Unix seconds");
        String nonce = request.headers().get("x-signature-nonce");
        assertTrue(nonce.matches("[A-Za-z0-9-]{8,128}"));
        String canonical = String.join("\n", "POST", "/api/server_heartbeat", Long.toString(timestamp), nonce,
            HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(BODY)));
        assertEquals(hmac("test-only-secret-sentinel", canonical), request.headers().get("x-signature"));
        assertFalse(new String(request.body(), StandardCharsets.UTF_8).contains("test-only-secret-sentinel"));
    }

    @Test
    void everyAttemptIsSignedAfreshSoNoNonceIsEverReused() throws Exception {
        respondWith(200, "{\"status\":\"accepted\"}", Map.of());
        ServerHeartbeatClient client = client(credentials(UUID.randomUUID()));

        client.send(null, BODY).get(5, TimeUnit.SECONDS);
        client.send(null, BODY).get(5, TimeUnit.SECONDS);

        assertEquals(2, captured.size());
        assertNotEquals(captured.get(0).headers().get("x-signature-nonce"), captured.get(1).headers().get("x-signature-nonce"));
    }

    @Test
    void twoShardsUseTheirOwnNamesSecretsAndKeys() throws Exception {
        respondWith(200, "{\"status\":\"accepted\"}", Map.of());
        UUID britanniaKey = UUID.randomUUID();
        UUID atrevionKey = UUID.randomUUID();
        URI origin = origin();

        client(ServerCredentialsTestFactory.create(origin, britanniaKey, "Britannia", "britannia-test-secret"))
            .send(null, BODY).get(5, TimeUnit.SECONDS);
        client(ServerCredentialsTestFactory.create(origin, atrevionKey, "Atrevion", "atrevion-test-secret"))
            .send(null, BODY).get(5, TimeUnit.SECONDS);

        Captured first = captured.get(0);
        Captured second = captured.get(1);
        assertEquals(List.of("Britannia", "britannia-test-secret", britanniaKey.toString()),
            List.of(first.headers().get("shard-name"), first.headers().get("shard-secret"), first.headers().get("minecraft-server-key")));
        assertEquals(List.of("Atrevion", "atrevion-test-secret", atrevionKey.toString()),
            List.of(second.headers().get("shard-name"), second.headers().get("shard-secret"), second.headers().get("minecraft-server-key")));
        assertEquals(hmac("atrevion-test-secret", canonicalOf(second)), second.headers().get("x-signature"));
    }

    @Test
    void supersededIsASuccessThatNeedsNoRetry() throws Exception {
        respondWith(200, "{\"status\":\"superseded\"}", Map.of());

        assertEquals(new ServerHeartbeatClient.Accepted(true),
            client(credentials(UUID.randomUUID())).send(null, BODY).get(5, TimeUnit.SECONDS));
    }

    @Test
    void acceptedResponseStrictlyParsesAttestationConsistencyAndLatestSequence() {
        assertEquals(new ServerHeartbeatClient.Accepted(false, true, 7L),
            classify(200, "{\"status\":\"accepted\",\"attestation_consistent\":true,\"attestation_latest_sequence\":7}"));
        assertEquals(new ServerHeartbeatClient.Accepted(false, false, 7L),
            classify(200, "{\"status\":\"accepted\",\"attestation_consistent\":false,\"attestation_latest_sequence\":7}"));
        assertEquals(new ServerHeartbeatClient.Accepted(false, false, null),
            classify(200, "{\"status\":\"accepted\",\"attestation_consistent\":false,\"attestation_latest_sequence\":null}"));
        assertEquals(new ServerHeartbeatClient.Accepted(false, false, null),
            classify(200, "{\"status\":\"accepted\"}"));
        assertEquals(new ServerHeartbeatClient.Accepted(false, false, null),
            classify(200, "{\"status\":\"accepted\",\"attestation_consistent\":\"true\",\"attestation_latest_sequence\":\"7\"}"));
        assertEquals(new ServerHeartbeatClient.Accepted(false, false, null),
            classify(200, "{\"status\":\"accepted\",\"attestation_consistent\":true}"));
    }

    @Test
    void aRateLimitCarriesAValidRetryAfter() throws Exception {
        respondWith(429, "{\"error\":\"rate_limited\"}", Map.of("Retry-After", "240"));

        assertEquals(new ServerHeartbeatClient.RateLimited(OptionalLong.of(240)),
            client(credentials(UUID.randomUUID())).send(null, BODY).get(5, TimeUnit.SECONDS));
    }

    @Test
    void statusCodesMapToTypedResults() {
        assertEquals(new ServerHeartbeatClient.Accepted(false), classify(200, "{\"status\":\"accepted\"}"));
        assertEquals(new ServerHeartbeatClient.Accepted(false), classify(200, "not json"));
        assertEquals(ServerHeartbeatClient.Kind.AUTHENTICATION, rejected(401, "{\"error\":\"invalid_signature\"}").kind());
        assertEquals(ServerHeartbeatClient.Kind.SERVER_KEY, rejected(403, "{\"error\":\"server_not_authorized\"}").kind());
        assertEquals(ServerHeartbeatClient.Kind.INVALID_PAYLOAD, rejected(400, "{\"error\":\"invalid_json\"}").kind());
        assertEquals(ServerHeartbeatClient.Kind.INVALID_PAYLOAD, rejected(413, "").kind());
        assertEquals(ServerHeartbeatClient.Kind.ENDPOINT_UNAVAILABLE, rejected(404, "").kind());
        assertEquals("invalid_fields:max_players,version",
            rejected(422, "{\"error\":\"invalid_heartbeat\",\"fields\":[\"max_players\",\"version\"]}").safeCode());
        assertEquals("invalid_fields:payload", rejected(422, "{\"fields\":[\"payload\",\"<script>\"]}").safeCode());
        assertEquals("invalid_heartbeat", rejected(422, "[]").safeCode());
        assertInstanceOf(ServerHeartbeatClient.Replayed.class, classify(409, ""));
        assertEquals(new ServerHeartbeatClient.Transient("server_error_503"), classify(503, ""));
        assertEquals(new ServerHeartbeatClient.Transient("server_error_500"), classify(500, "<html>"));
        assertEquals(new ServerHeartbeatClient.Transient("unexpected_status_302"), classify(302, ""));
    }

    @Test
    void retryAfterAcceptsOnlyBoundedDeltaSeconds() {
        assertEquals(OptionalLong.of(120), ServerHeartbeatClient.parseRetryAfter("120"));
        assertEquals(OptionalLong.of(3600), ServerHeartbeatClient.parseRetryAfter("999999"));
        assertEquals(OptionalLong.empty(), ServerHeartbeatClient.parseRetryAfter("0"));
        assertEquals(OptionalLong.empty(), ServerHeartbeatClient.parseRetryAfter("-5"));
        assertEquals(OptionalLong.empty(), ServerHeartbeatClient.parseRetryAfter("Fri, 24 Oct 2026 18:00:00 GMT"));
        assertEquals(OptionalLong.empty(), ServerHeartbeatClient.parseRetryAfter(null));
    }

    @Test
    void missingConfigurationNeverOpensAConnection() throws Exception {
        List<URI> opened = new ArrayList<>();
        ServerHeartbeatClient noCredentials = new ServerHeartbeatClient(ignored -> Optional.empty(),
            (s, task) -> CompletableFuture.supplyAsync(task), (uri, max) -> { opened.add(uri); return new CancellableHttpRequest(uri, max); });
        ServerHeartbeatClient noKey = new ServerHeartbeatClient(ignored -> Optional.of(credentials(null, URI.create("http://127.0.0.1:9"))),
            (s, task) -> CompletableFuture.supplyAsync(task), (uri, max) -> { opened.add(uri); return new CancellableHttpRequest(uri, max); });

        assertEquals(new ServerHeartbeatClient.Transient("credentials_unavailable"), noCredentials.send(null, BODY).get(1, TimeUnit.SECONDS));
        assertInstanceOf(ServerHeartbeatClient.Rejected.class, noKey.send(null, BODY).get(1, TimeUnit.SECONDS));
        assertTrue(opened.isEmpty());
    }

    @Test
    void executorSaturationAndTimeoutsBecomeTransientFailuresAndCancelTheRequest() throws Exception {
        CancellableHttpRequest[] created = new CancellableHttpRequest[1];
        ServerHeartbeatClient.RequestFactory factory = (uri, max) -> created[0] = new CancellableHttpRequest(uri, max);
        ServerCredentials credentials = credentials(UUID.randomUUID(), URI.create("http://127.0.0.1:9"));

        ServerHeartbeatClient saturated = new ServerHeartbeatClient(ignored -> Optional.of(credentials),
            (s, task) -> { throw new RejectedExecutionException("full"); }, factory);
        assertEquals(new ServerHeartbeatClient.Transient("executor_saturated"), saturated.send(null, BODY).get(1, TimeUnit.SECONDS));
        assertTrue(created[0].isCancelled());

        ServerHeartbeatClient timedOut = new ServerHeartbeatClient(ignored -> Optional.of(credentials),
            (s, task) -> CompletableFuture.failedFuture(new TimeoutException()), factory);
        assertEquals(new ServerHeartbeatClient.Transient("overall_timeout"), timedOut.send(null, BODY).get(1, TimeUnit.SECONDS));
        assertTrue(created[0].isCancelled());
    }

    @Test
    void anUnreachableRailsIsATransientTransportFailure() throws Exception {
        ServerHeartbeatClient.Result result = new ServerHeartbeatClient(
            ignored -> Optional.of(credentials(UUID.randomUUID(), URI.create("http://127.0.0.1:9"))),
            (s, task) -> CompletableFuture.supplyAsync(task), CancellableHttpRequest::new
        ).send(null, BODY).get(20, TimeUnit.SECONDS);

        assertInstanceOf(ServerHeartbeatClient.Transient.class, result);
    }

    // ---- helpers ---------------------------------------------------------------------------------

    private static ServerHeartbeatClient.Result classify(int status, String body) {
        return ServerHeartbeatClient.classify(status, body.getBytes(StandardCharsets.UTF_8), null);
    }

    private static ServerHeartbeatClient.Rejected rejected(int status, String body) {
        return assertInstanceOf(ServerHeartbeatClient.Rejected.class, classify(status, body));
    }

    private ServerHeartbeatClient client(ServerCredentials credentials) {
        return new ServerHeartbeatClient(ignored -> Optional.of(credentials),
            (s, task) -> CompletableFuture.supplyAsync(task), CancellableHttpRequest::new);
    }

    private ServerCredentials credentials(UUID serverKey) throws IOException {
        return credentials(serverKey, origin());
    }

    private static ServerCredentials credentials(UUID serverKey, URI origin) {
        return ServerCredentialsTestFactory.create(origin, serverKey);
    }

    private URI origin() throws IOException {
        if (server == null) respondWith(200, "{\"status\":\"accepted\"}", Map.of());
        return URI.create("http://127.0.0.1:" + server.getAddress().getPort());
    }

    private void respondWith(int status, String body, Map<String, String> headers) throws IOException {
        if (server != null) server.stop(0);
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> handle(exchange, status, body, headers));
        server.start();
    }

    private void handle(HttpExchange exchange, int status, String body, Map<String, String> headers) throws IOException {
        Map<String, String> received = new java.util.HashMap<>();
        exchange.getRequestHeaders().forEach((name, values) -> received.put(name.toLowerCase(), values.getFirst()));
        captured.add(new Captured(exchange.getRequestMethod(), exchange.getRequestURI().getRawPath(), received,
            exchange.getRequestBody().readAllBytes()));
        byte[] response = body.getBytes(StandardCharsets.UTF_8);
        headers.forEach((name, value) -> exchange.getResponseHeaders().set(name, value));
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, response.length == 0 ? -1 : response.length);
        if (response.length > 0) exchange.getResponseBody().write(response);
        exchange.close();
    }

    private static String canonicalOf(Captured request) throws Exception {
        return String.join("\n", "POST", request.path(), request.headers().get("x-signature-timestamp"),
            request.headers().get("x-signature-nonce"),
            HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(request.body())));
    }

    private static String hmac(String secret, String canonical) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return HexFormat.of().formatHex(mac.doFinal(canonical.getBytes(StandardCharsets.UTF_8)));
    }
}
