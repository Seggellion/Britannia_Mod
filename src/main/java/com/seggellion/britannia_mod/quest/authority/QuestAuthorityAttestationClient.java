package com.seggellion.britannia_mod.quest.authority;

import com.seggellion.britannia_mod.server.auth.RailsRequestAuthenticator;
import com.seggellion.britannia_mod.server.auth.ServerAuthRegistry;
import com.seggellion.britannia_mod.server.auth.ServerCredentials;
import com.seggellion.britannia_mod.server.http.CancellableHttpRequest;
import com.seggellion.britannia_mod.server.http.RailsApiUrlResolver;
import com.seggellion.britannia_mod.server.http.ServerHttpExecutor;
import net.minecraft.server.MinecraftServer;

import java.net.URI;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeoutException;
import java.util.function.Supplier;

/** Mandatory-HMAC, Minecraft-Server-Key authenticated transport for contract-v1 authority evidence. */
public final class QuestAuthorityAttestationClient {
    static final int MAX_RESPONSE_BYTES = 2 * 1024 * 1024;

    public record Response(int status, byte[] body, String failure) {
        public Response { body = body == null ? new byte[0] : body.clone(); }
        @Override public byte[] body() { return body.clone(); }
        public boolean successful() { return failure == null && status >= 200 && status < 300; }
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

    public CompletableFuture<Response> fetchLocationManifest(MinecraftServer server) {
        return exchange(server, RailsApiUrlResolver.Endpoint.QUEST_AUTHORITY_LOCATION_MANIFEST, null);
    }

    public CompletableFuture<Response> submit(MinecraftServer server, byte[] canonicalEnvelope) {
        Objects.requireNonNull(canonicalEnvelope, "canonicalEnvelope");
        return exchange(server, RailsApiUrlResolver.Endpoint.QUEST_AUTHORITY_ATTESTATIONS,
                canonicalEnvelope.clone());
    }

    private CompletableFuture<Response> exchange(MinecraftServer server, RailsApiUrlResolver.Endpoint endpoint,
                                                  byte[] requestBody) {
        Optional<ServerCredentials> configured = credentialsProvider.credentials(server);
        if (configured.isEmpty()) return CompletableFuture.completedFuture(failure("credentials_unavailable"));
        ServerCredentials credentials = configured.get();
        Optional<UUID> key = credentials.minecraftServerKey();
        if (key.isEmpty()) {
            return CompletableFuture.completedFuture(failure(credentials.minecraftServerKeyUnavailableCode()));
        }
        CancellableHttpRequest request = requestFactory.create(credentials.apiUrls().resolve(endpoint), MAX_RESPONSE_BYTES);
        try {
            return submitter.submit(server, () -> execute(request, credentials, key.get(), requestBody))
                    .handle((response, error) -> error == null ? response : asyncFailure(request, error));
        } catch (RejectedExecutionException saturated) {
            request.cancel();
            return CompletableFuture.completedFuture(failure("executor_saturated"));
        }
    }

    private static Response execute(CancellableHttpRequest request, ServerCredentials credentials,
                                    UUID serverKey, byte[] requestBody) {
        byte[] signatureBody = requestBody == null ? new byte[0] : requestBody;
        try {
            CancellableHttpRequest.Response response = request.execute(connection -> {
                connection.setRequestMethod(requestBody == null ? "GET" : "POST");
                connection.setRequestProperty("Accept", "application/json");
                if (requestBody != null) connection.setRequestProperty("Content-Type", "application/json");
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
