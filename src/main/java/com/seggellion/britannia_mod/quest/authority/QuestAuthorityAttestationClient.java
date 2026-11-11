package com.seggellion.britannia_mod.quest.authority;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.seggellion.britannia_mod.server.auth.RailsRequestAuthenticator;
import com.seggellion.britannia_mod.server.auth.ServerAuthRegistry;
import com.seggellion.britannia_mod.server.auth.ServerCredentials;
import com.seggellion.britannia_mod.server.http.CancellableHttpRequest;
import com.seggellion.britannia_mod.server.http.RailsApiUrlResolver;
import com.seggellion.britannia_mod.server.http.ServerHttpExecutor;
import net.minecraft.server.MinecraftServer;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeoutException;
import java.util.function.Supplier;
import java.util.zip.GZIPOutputStream;

/** Mandatory-HMAC, Minecraft-Server-Key transport for the approved revision-3 endpoints. */
public final class QuestAuthorityAttestationClient {
    static final int MAX_RESPONSE_BYTES = 2 * 1024 * 1024;
    // The approved contract and Rails publisher impose no manifest byte/count limit. This is the
    // largest safe value for BoundedHttp's limit + 1 read and therefore adds no smaller product cap.
    static final int MAX_LOCATION_MANIFEST_RESPONSE_BYTES = Integer.MAX_VALUE - 1;

    public record Response(int status, byte[] body, String failure) {
        public Response { body = body == null ? new byte[0] : body.clone(); }
        @Override public byte[] body() { return body.clone(); }
        public boolean successful() { return failure == null && status >= 200 && status < 300; }
    }

    public record Session(UUID sessionId, long epoch) {
        public Session { Objects.requireNonNull(sessionId); }
    }

    @FunctionalInterface public interface CredentialsProvider {
        Optional<ServerCredentials> credentials(MinecraftServer server);
    }
    @FunctionalInterface public interface Submitter {
        CompletableFuture<Response> submit(MinecraftServer server, Supplier<Response> exchange);
    }
    @FunctionalInterface public interface RequestFactory {
        CancellableHttpRequest create(URI uri, int maximumResponseBytes);
    }

    private final CredentialsProvider credentialsProvider;
    private final Submitter submitter;
    private final RequestFactory requestFactory;

    public QuestAuthorityAttestationClient() {
        this(ServerAuthRegistry::credentials, ServerHttpExecutor::submit, CancellableHttpRequest::new);
    }

    public QuestAuthorityAttestationClient(CredentialsProvider credentialsProvider, Submitter submitter,
                                           RequestFactory requestFactory) {
        this.credentialsProvider = Objects.requireNonNull(credentialsProvider);
        this.submitter = Objects.requireNonNull(submitter);
        this.requestFactory = Objects.requireNonNull(requestFactory);
    }

    public CompletableFuture<Response> openSession(MinecraftServer server, String bootId) {
        if (bootId == null || !bootId.matches("[0-9a-f]{32}")) {
            throw new IllegalArgumentException("invalid boot_id");
        }
        JsonObject body = new JsonObject();
        body.addProperty("schema", "uc-attest/session-open/v1");
        body.addProperty("boot_id", bootId);
        return exchange(server, RailsApiUrlResolver.Endpoint.SERVER_ATTESTATION_SESSIONS,
                QuestAuthorityJson.canonicalBytes(body), false, "POST", MAX_RESPONSE_BYTES);
    }

    public static Session parseSession(Response response) {
        if (!response.successful()) throw new IllegalArgumentException("session open was not acknowledged");
        try {
            JsonObject body = JsonParser.parseString(new String(response.body(), StandardCharsets.UTF_8)).getAsJsonObject();
            if (!body.keySet().equals(java.util.Set.of("session_id", "epoch"))) {
                throw new IllegalArgumentException("session response field set");
            }
            String id = body.get("session_id").getAsString();
            if (!id.matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")) {
                throw new IllegalArgumentException("session id is not lowercase UUID");
            }
            if (!body.get("epoch").isJsonPrimitive() || !body.getAsJsonPrimitive("epoch").isNumber()) {
                throw new IllegalArgumentException("invalid epoch");
            }
            String epochToken = body.get("epoch").getAsString();
            if (!epochToken.matches("[1-9][0-9]*")) throw new IllegalArgumentException("invalid epoch");
            long epoch = Long.parseLong(epochToken);
            if (epoch < 1 || epoch > QuestAuthorityJson.MAX_INTEGER) throw new IllegalArgumentException("invalid epoch");
            return new Session(UUID.fromString(id), epoch);
        } catch (RuntimeException malformed) {
            throw new IllegalArgumentException("invalid session response", malformed);
        }
    }

    public CompletableFuture<Response> fetchLocationManifest(MinecraftServer server) {
        return exchange(server, RailsApiUrlResolver.Endpoint.QUEST_AUTHORITY_LOCATION_MANIFEST,
                null, false, "GET", MAX_LOCATION_MANIFEST_RESPONSE_BYTES);
    }

    /** Compresses once per call; Java's gzip header is deterministic, so identical retries stay byte-identical. */
    public CompletableFuture<Response> submit(MinecraftServer server, byte[] canonicalEnvelope) {
        Objects.requireNonNull(canonicalEnvelope, "canonicalEnvelope");
        return submitCompressed(server, gzip(canonicalEnvelope));
    }

    CompletableFuture<Response> submitCompressed(MinecraftServer server, byte[] compressedEnvelope) {
        Objects.requireNonNull(compressedEnvelope, "compressedEnvelope");
        return exchange(server, RailsApiUrlResolver.Endpoint.SERVER_ATTESTATIONS,
                compressedEnvelope.clone(), true, "POST", MAX_RESPONSE_BYTES);
    }

    static byte[] gzip(byte[] canonicalEnvelope) {
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            try (GZIPOutputStream gzip = new GZIPOutputStream(bytes)) {
                gzip.write(canonicalEnvelope);
            }
            return bytes.toByteArray();
        } catch (IOException impossible) {
            throw new IllegalStateException("in-memory gzip failed", impossible);
        }
    }

    private CompletableFuture<Response> exchange(MinecraftServer server, RailsApiUrlResolver.Endpoint endpoint,
                                                  byte[] requestBody, boolean gzip, String method,
                                                  int maximumResponseBytes) {
        Optional<ServerCredentials> configured = credentialsProvider.credentials(server);
        if (configured.isEmpty()) return CompletableFuture.completedFuture(failure("credentials_unavailable"));
        ServerCredentials credentials = configured.get();
        Optional<UUID> key = credentials.minecraftServerKey();
        if (key.isEmpty()) {
            return CompletableFuture.completedFuture(failure(credentials.minecraftServerKeyUnavailableCode()));
        }
        CancellableHttpRequest request = requestFactory.create(
                credentials.apiUrls().resolve(endpoint), maximumResponseBytes);
        try {
            return submitter.submit(server, () -> execute(request, credentials, key.get(), requestBody, gzip, method))
                    .handle((response, error) -> error == null ? response : asyncFailure(request, error));
        } catch (RejectedExecutionException saturated) {
            request.cancel();
            return CompletableFuture.completedFuture(failure("executor_saturated"));
        }
    }

    private static Response execute(CancellableHttpRequest request, ServerCredentials credentials,
                                    UUID serverKey, byte[] requestBody, boolean gzip, String method) {
        byte[] signatureBody = requestBody == null ? new byte[0] : requestBody;
        try {
            CancellableHttpRequest.Response response = request.execute(connection -> {
                connection.setRequestMethod(method);
                connection.setRequestProperty("Accept", "application/json");
                if (requestBody != null) connection.setRequestProperty("Content-Type", "application/json");
                if (gzip) connection.setRequestProperty("Content-Encoding", "gzip");
                connection.setRequestProperty("Minecraft-Server-Key", serverKey.toString());
                if (!RailsRequestAuthenticator.apply(connection, credentials, signatureBody)) {
                    throw new IllegalStateException("credentials_unavailable");
                }
            }, requestBody);
            return new Response(response.status(), response.body(), null);
        } catch (CancellableHttpRequest.RequestException failure) {
            return failure(failure.code().safeCode());
        } catch (RuntimeException failure) {
            return failure("transport_error");
        }
    }

    private static Response asyncFailure(CancellableHttpRequest request, Throwable error) {
        request.cancel();
        Throwable cause = error instanceof CompletionException && error.getCause() != null ? error.getCause() : error;
        return failure(cause instanceof TimeoutException ? "overall_timeout"
                : cause instanceof RejectedExecutionException ? "executor_saturated" : "transport_error");
    }

    private static Response failure(String code) { return new Response(0, new byte[0], code); }
}
