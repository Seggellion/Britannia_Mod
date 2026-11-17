package com.seggellion.britannia_mod.quest.v2;

import com.seggellion.britannia_mod.server.auth.RailsRequestAuthenticator;
import com.seggellion.britannia_mod.server.auth.ServerAuthRegistry;
import com.seggellion.britannia_mod.server.auth.ServerCredentials;
import com.seggellion.britannia_mod.server.http.CancellableHttpRequest;
import com.seggellion.britannia_mod.server.http.RailsApiUrlResolver;
import com.seggellion.britannia_mod.server.http.ServerHttpExecutor;
import net.minecraft.server.MinecraftServer;

import java.net.URI;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeoutException;

/** Signed server-only transport for the five v2 endpoints owned by this task. */
public final class QuestV2Client {
    public record Response(int status, byte[] body, String failure) {
        public Response { body = body == null ? new byte[0] : body.clone(); }
        @Override public byte[] body() { return body.clone(); }
        public boolean transportFailure() { return failure != null && !"response_too_large".equals(failure); }
        public boolean retryable() { return transportFailure() || status == 429 || (status >= 500 && status <= 599); }
        public boolean terminal() { return !retryable(); }
    }

    @FunctionalInterface
    public interface Exchange {
        CompletableFuture<Response> exchange(MinecraftServer server, RailsApiUrlResolver.Endpoint endpoint,
                                              Map<String, String> query, byte[] body);
    }

    private final Exchange exchange;

    public QuestV2Client() { this(new SignedExchange()); }
    public QuestV2Client(Exchange exchange) { this.exchange = Objects.requireNonNull(exchange); }

    public CompletableFuture<Response> offers(MinecraftServer server, UUID giverPublicId) {
        return exchange.exchange(server, RailsApiUrlResolver.Endpoint.QUEST_V2_OFFERS,
                Map.of("contract_version", "2", "giver_public_id", giverPublicId.toString()), null);
    }

    CompletableFuture<Response> accept(MinecraftServer server, byte[] durableBody) {
        return exchange.exchange(server, RailsApiUrlResolver.Endpoint.QUEST_V2_ACCEPTANCES, Map.of(), durableBody);
    }

    public CompletableFuture<Response> observation(MinecraftServer server, byte[] durableBody) {
        return exchange.exchange(server, RailsApiUrlResolver.Endpoint.QUEST_V2_OBSERVATIONS, Map.of(), durableBody);
    }

    public CompletableFuture<Response> handin(MinecraftServer server, RailsApiUrlResolver.Endpoint endpoint, byte[] body) {
        if (!java.util.Set.of(RailsApiUrlResolver.Endpoint.QUEST_V2_HANDINS,
                RailsApiUrlResolver.Endpoint.QUEST_V2_HANDIN_RESULT,
                RailsApiUrlResolver.Endpoint.QUEST_V2_HANDIN_RECONCILE).contains(endpoint)) {
            throw new IllegalArgumentException("not a hand-in route");
        }
        return exchange.exchange(server, endpoint, Map.of(), body);
    }

    public CompletableFuture<Response> command(MinecraftServer server, byte[] durableBody) {
        return exchange.exchange(server, RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS, Map.of(), durableBody);
    }

    public CompletableFuture<Response> journal(MinecraftServer server, UUID playerUuid, String cursor) {
        Map<String, String> query = new LinkedHashMap<>();
        query.put("contract_version", "2"); query.put("player_uuid", playerUuid.toString()); query.put("limit", "25");
        if (cursor != null) query.put("cursor", cursor);
        return exchange.exchange(server, RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL, query, null);
    }

    public CompletableFuture<Response> requirements(MinecraftServer server, UUID playerUuid, UUID runPublicId) {
        return exchange.exchange(server, RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS,
                Map.of("contract_version", "2", "player_uuid", playerUuid.toString(),
                        "run_public_id", runPublicId.toString()), null);
    }

    private static final class SignedExchange implements Exchange {
        @Override
        public CompletableFuture<Response> exchange(MinecraftServer server, RailsApiUrlResolver.Endpoint endpoint,
                                                     Map<String, String> query, byte[] body) {
            Optional<ServerCredentials> configured = ServerAuthRegistry.credentials(server);
            if (configured.isEmpty()) return CompletableFuture.completedFuture(failure("credentials_unavailable"));
            ServerCredentials credentials = configured.get();
            Optional<UUID> serverKey = credentials.minecraftServerKey();
            if (serverKey.isEmpty()) return CompletableFuture.completedFuture(failure(credentials.minecraftServerKeyUnavailableCode()));
            URI uri = query.isEmpty() ? credentials.apiUrls().resolve(endpoint)
                    : credentials.apiUrls().resolveQuery(endpoint, query);
            CancellableHttpRequest active = new CancellableHttpRequest(uri, QuestV2Protocol.MAX_BODY_BYTES);
            try {
                return ServerHttpExecutor.submit(server, () -> execute(active, credentials, serverKey.get(), body))
                        .handle((response, error) -> error == null ? response : asyncFailure(active, error));
            } catch (RejectedExecutionException saturated) {
                return CompletableFuture.completedFuture(failure("executor_saturated"));
            }
        }

        private static Response execute(CancellableHttpRequest request, ServerCredentials credentials,
                                        UUID serverKey, byte[] body) {
            byte[] signatureBody = body == null ? new byte[0] : body;
            try {
                CancellableHttpRequest.Response response = request.execute(connection -> {
                    connection.setRequestMethod(body == null ? "GET" : "POST");
                    connection.setRequestProperty("Accept", "application/json");
                    if (body != null) connection.setRequestProperty("Content-Type", "application/json");
                    connection.setRequestProperty("Minecraft-Server-Key", serverKey.toString());
                    if (!RailsRequestAuthenticator.apply(connection, credentials, signatureBody)) {
                        throw new IllegalStateException("credentials_unavailable");
                    }
                }, body);
                return new Response(response.status(), response.body(), null);
            } catch (CancellableHttpRequest.RequestException exception) {
                if (exception.code() == CancellableHttpRequest.FailureCode.RESPONSE_TOO_LARGE
                        && exception.receivedStatus().isPresent()) {
                    return new Response(exception.receivedStatus().getAsInt(), new byte[0],
                            exception.code().safeCode());
                }
                return failure(exception.code().safeCode());
            } catch (RuntimeException malformed) {
                return failure("transport_error");
            }
        }

        private static Response asyncFailure(CancellableHttpRequest active, Throwable error) {
            active.cancel();
            Throwable cause = error instanceof CompletionException && error.getCause() != null ? error.getCause() : error;
            return failure(cause instanceof TimeoutException ? "overall_timeout" :
                    cause instanceof RejectedExecutionException ? "executor_saturated" : "transport_error");
        }
        private static Response failure(String code) { return new Response(0, new byte[0], code); }
    }
}
