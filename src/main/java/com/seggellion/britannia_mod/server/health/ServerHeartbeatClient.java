package com.seggellion.britannia_mod.server.health;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.seggellion.britannia_mod.server.auth.RailsRequestAuthenticator;
import com.seggellion.britannia_mod.server.auth.ServerAuthRegistry;
import com.seggellion.britannia_mod.server.auth.ServerCredentials;
import com.seggellion.britannia_mod.server.http.CancellableHttpRequest;
import com.seggellion.britannia_mod.server.http.RailsApiUrlResolver;
import com.seggellion.britannia_mod.server.http.ServerHttpExecutor;
import net.minecraft.server.MinecraftServer;

import javax.annotation.Nullable;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeoutException;
import java.util.function.Supplier;

/**
 * Signed, bounded transport for {@code POST /api/server_heartbeat} (heartbeat contract v1.1), on
 * the repository's established server HTTP stack: credentials from {@link ServerAuthRegistry}, the
 * body-signing {@link RailsRequestAuthenticator} overload, {@code Minecraft-Server-Key} from the same
 * credentials, {@link CancellableHttpRequest} (5 s connect, 10 s read, no redirects, bounded body)
 * on the shared {@link ServerHttpExecutor} (15 s overall).
 *
 * <p>One call is one attempt: a fresh timestamp, nonce and signature over exactly the bytes given.
 * This class never retries. The service decides when the next fresh attempt happens.
 */
public final class ServerHeartbeatClient {
    static final int MAX_RESPONSE_BYTES = 4 * 1024;
    static final long MAX_RETRY_AFTER_SECONDS = 3_600L;

    public sealed interface Result permits Accepted, Rejected, RateLimited, Replayed, Transient {}

    /** 200: stored ({@code superseded=false}) or ignored as older than a stored report. */
    public record Accepted(boolean superseded, boolean attestationConsistent,
                           @Nullable Long attestationLatestSequence) implements Result {
        public Accepted(boolean superseded) {
            this(superseded, false, null);
        }
    }

    /** 401/403/400/413/422/404: the configuration or payload is wrong; repeating it soon cannot help. */
    public record Rejected(Kind kind, String safeCode) implements Result {}

    public enum Kind { AUTHENTICATION, SERVER_KEY, INVALID_PAYLOAD, ENDPOINT_UNAVAILABLE }

    /** 429, with a valid {@code Retry-After} in seconds when Rails supplied one. */
    public record RateLimited(OptionalLong retryAfterSeconds) implements Result {}

    /** 409: Rails saw this nonce already. Never resent; the next attempt is signed afresh. */
    public record Replayed() implements Result {}

    /** 5xx, timeouts, transport errors, executor saturation, missing credentials. */
    public record Transient(String safeCode) implements Result {}

    private final CredentialsProvider credentialsProvider;
    private final TransportSubmitter transport;
    private final RequestFactory requestFactory;

    public ServerHeartbeatClient() {
        this(ServerAuthRegistry::credentials, ServerHttpExecutor::submit, CancellableHttpRequest::new);
    }

    /** Test seams, mirroring the repository's established server HTTP clients. */
    public ServerHeartbeatClient(CredentialsProvider credentialsProvider, TransportSubmitter transport,
                                 RequestFactory requestFactory) {
        this.credentialsProvider = Objects.requireNonNull(credentialsProvider, "credentialsProvider");
        this.transport = Objects.requireNonNull(transport, "transport");
        this.requestFactory = Objects.requireNonNull(requestFactory, "requestFactory");
    }

    public CompletableFuture<Result> send(MinecraftServer server, byte[] body) {
        Objects.requireNonNull(body, "body");
        Optional<ServerCredentials> configured = credentialsProvider.credentials(server);
        if (configured.isEmpty()) return CompletableFuture.completedFuture(new Transient("credentials_unavailable"));
        ServerCredentials credentials = configured.get();
        Optional<UUID> serverKey = credentials.minecraftServerKey();
        if (serverKey.isEmpty()) {
            return CompletableFuture.completedFuture(new Rejected(Kind.SERVER_KEY, credentials.minecraftServerKeyUnavailableCode()));
        }

        URI uri = credentials.apiUrls().resolve(RailsApiUrlResolver.Endpoint.SERVER_HEARTBEAT);
        CancellableHttpRequest active = requestFactory.create(uri, MAX_RESPONSE_BYTES);
        try {
            return transport.submit(server, () -> execute(active, credentials, serverKey.get(), body))
                .handle((value, failure) -> failure == null ? value : transportFailure(active, failure));
        } catch (RejectedExecutionException rejected) {
            active.cancel();
            return CompletableFuture.completedFuture(new Transient("executor_saturated"));
        }
    }

    private static Result execute(CancellableHttpRequest active, ServerCredentials credentials,
                                  UUID serverKey, byte[] body) {
        try {
            CancellableHttpRequest.Response response = active.execute(connection -> {
                connection.setRequestMethod("POST");
                connection.setRequestProperty("Accept", "application/json");
                connection.setRequestProperty("Content-Type", "application/json");
                connection.setRequestProperty("Minecraft-Server-Key", serverKey.toString());
                if (!RailsRequestAuthenticator.apply(connection, credentials, body)) {
                    throw new IllegalStateException("credentials_unavailable");
                }
            }, body);
            return classify(response.status(), response.body(), response.firstHeader("Retry-After"));
        } catch (CancellableHttpRequest.RequestException requestFailure) {
            return new Transient(requestFailure.code().safeCode());
        } catch (RuntimeException unexpected) {
            // Never let a surprising response or connection state escape into the game loop.
            return new Transient("unexpected_client_error");
        }
    }

    /** Package-visible so the status mapping is tested without a connection. */
    static Result classify(int status, byte[] body, String retryAfter) {
        return switch (status) {
            case 200 -> accepted(body);
            case 401 -> new Rejected(Kind.AUTHENTICATION, "authentication_rejected");
            case 403 -> new Rejected(Kind.SERVER_KEY, "server_not_authorized");
            case 400 -> new Rejected(Kind.INVALID_PAYLOAD, "invalid_json");
            case 413 -> new Rejected(Kind.INVALID_PAYLOAD, "payload_too_large");
            case 422 -> new Rejected(Kind.INVALID_PAYLOAD, invalidFieldsCode(body));
            case 404 -> new Rejected(Kind.ENDPOINT_UNAVAILABLE, "endpoint_not_found");
            case 409 -> new Replayed();
            case 429 -> new RateLimited(parseRetryAfter(retryAfter));
            default -> new Transient(status >= 500 && status <= 599 ? "server_error_" + status : "unexpected_status_" + status);
        };
    }

    static OptionalLong parseRetryAfter(String header) {
        if (header == null) return OptionalLong.empty();
        String value = header.strip();
        if (!value.matches("[0-9]{1,6}")) return OptionalLong.empty(); // HTTP-dates are not honoured
        long seconds = Long.parseLong(value);
        return seconds <= 0 ? OptionalLong.empty() : OptionalLong.of(Math.min(seconds, MAX_RETRY_AFTER_SECONDS));
    }

    private static Accepted accepted(byte[] body) {
        JsonObject object = object(body);
        boolean superseded = object != null && "superseded".equals(stringField(object, "status"));
        if (object == null) return new Accepted(superseded, false, null);

        JsonElement consistentValue = object.get("attestation_consistent");
        boolean consistentFieldValid = consistentValue != null && consistentValue.isJsonPrimitive()
                && consistentValue.getAsJsonPrimitive().isBoolean();
        boolean reportedConsistent = consistentFieldValid && consistentValue.getAsBoolean();

        JsonElement sequenceValue = object.get("attestation_latest_sequence");
        boolean sequenceFieldValid = sequenceValue != null;
        Long latestSequence = null;
        if (sequenceFieldValid && !sequenceValue.isJsonNull()) {
            if (!sequenceValue.isJsonPrimitive() || !sequenceValue.getAsJsonPrimitive().isNumber()
                    || !sequenceValue.getAsString().matches("-?(0|[1-9][0-9]*)")) {
                sequenceFieldValid = false;
            } else {
                try {
                    latestSequence = Long.parseLong(sequenceValue.getAsString());
                } catch (NumberFormatException outOfRange) {
                    sequenceFieldValid = false;
                }
            }
        }
        return new Accepted(superseded, reportedConsistent && sequenceFieldValid, latestSequence);
    }

    /** {@code invalid_fields:max_players,version}, built only from safe field-name characters. */
    private static String invalidFieldsCode(byte[] body) {
        List<String> fields = new ArrayList<>();
        JsonObject object = object(body);
        if (object != null && object.get("fields") instanceof JsonArray array) {
            for (JsonElement element : array) {
                if (fields.size() >= 8) break;
                if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isString()) {
                    String name = element.getAsString();
                    if (name.matches("[a-z_]{1,32}")) fields.add(name);
                }
            }
        }
        return fields.isEmpty() ? "invalid_heartbeat" : "invalid_fields:" + String.join(",", fields);
    }

    private static String stringField(byte[] body, String name) {
        JsonObject object = object(body);
        return object == null ? "" : stringField(object, name);
    }

    private static String stringField(JsonObject object, String name) {
        JsonElement value = object.get(name);
        return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isString() ? value.getAsString() : "";
    }

    private static JsonObject object(byte[] body) {
        if (body == null || body.length == 0) return null;
        try {
            JsonElement parsed = JsonParser.parseString(new String(body, StandardCharsets.UTF_8));
            return parsed.isJsonObject() ? parsed.getAsJsonObject() : null;
        } catch (RuntimeException malformed) {
            return null;
        }
    }

    private static Transient transportFailure(CancellableHttpRequest active, Throwable failure) {
        active.cancel();
        Throwable cause = failure instanceof CompletionException && failure.getCause() != null
            ? failure.getCause() : failure;
        if (cause instanceof TimeoutException) return new Transient("overall_timeout");
        if (cause instanceof RejectedExecutionException) return new Transient("executor_saturated");
        return new Transient("transport_error");
    }

    @FunctionalInterface
    public interface CredentialsProvider {
        Optional<ServerCredentials> credentials(MinecraftServer server);
    }

    @FunctionalInterface
    public interface TransportSubmitter {
        CompletableFuture<Result> submit(MinecraftServer server, Supplier<Result> task);
    }

    @FunctionalInterface
    public interface RequestFactory {
        CancellableHttpRequest create(URI endpoint, int maxResponseBytes);
    }
}
