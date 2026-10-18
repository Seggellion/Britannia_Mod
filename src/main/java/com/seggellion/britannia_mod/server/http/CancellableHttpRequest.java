package com.seggellion.britannia_mod.server.http;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalInt;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/** A single-use bounded HTTP request whose active connection can be cancelled safely. */
public final class CancellableHttpRequest {
    public static final int MAX_ERROR_BYTES = 64 * 1024;

    private final URI uri;
    private final int maxBodyBytes;
    private final ConnectionFactory connectionFactory;
    private final AtomicReference<HttpURLConnection> activeConnection = new AtomicReference<>();
    private final AtomicBoolean cancelled = new AtomicBoolean();
    private final AtomicBoolean started = new AtomicBoolean();

    public CancellableHttpRequest(URI uri, int maxBodyBytes) {
        this(uri, maxBodyBytes, target -> (HttpURLConnection) target.toURL().openConnection());
    }

    CancellableHttpRequest(URI uri, int maxBodyBytes, ConnectionFactory connectionFactory) {
        this.uri = Objects.requireNonNull(uri, "uri");
        if (maxBodyBytes <= 0) throw new IllegalArgumentException("maxBodyBytes must be positive");
        this.maxBodyBytes = maxBodyBytes;
        this.connectionFactory = Objects.requireNonNull(connectionFactory, "connectionFactory");
    }

    public Response execute(ConnectionConfigurer configurer) throws RequestException {
        return execute(configurer, null);
    }

    public Response execute(ConnectionConfigurer configurer, byte[] requestBody) throws RequestException {
        Objects.requireNonNull(configurer, "configurer");
        byte[] outboundBody = requestBody == null ? null : requestBody.clone();
        if (!started.compareAndSet(false, true)) {
            throw new IllegalStateException("HTTP request can only be executed once");
        }
        if (cancelled.get()) throw failure(FailureCode.CANCELLED, null);

        HttpURLConnection connection = null;
        InputStream stream = null;
        Integer receivedStatus = null;
        try {
            connection = connectionFactory.open(uri);
            if (!activeConnection.compareAndSet(null, connection)) {
                throw new IllegalStateException("HTTP request is already active or was already executed");
            }
            if (cancelled.get()) throw failure(FailureCode.CANCELLED, null);

            BoundedHttp.configure(connection);
            connection.setInstanceFollowRedirects(false);
            configurer.configure(connection);
            if (outboundBody != null) {
                connection.setDoOutput(true);
                connection.setFixedLengthStreamingMode(outboundBody.length);
            }
            try {
                connection.connect();
                if (outboundBody != null) {
                    try (OutputStream output = connection.getOutputStream()) {
                        output.write(outboundBody);
                    }
                }
            } catch (SocketTimeoutException timeout) {
                throw failure(FailureCode.CONNECT_TIMEOUT, timeout);
            }
            if (cancelled.get()) throw failure(FailureCode.CANCELLED, null);

            try {
                int status = connection.getResponseCode();
                receivedStatus = status;
                stream = status >= 200 && status < 300
                    ? connection.getInputStream() : connection.getErrorStream();
                int limit = status >= 200 && status < 300 ? maxBodyBytes : MAX_ERROR_BYTES;
                byte[] body = BoundedHttp.readBytes(stream, limit);
                if (cancelled.get()) throw failure(FailureCode.CANCELLED, null, receivedStatus);
                return new Response(status, body, connection.getHeaderFields());
            } catch (SocketTimeoutException timeout) {
                throw failure(FailureCode.READ_TIMEOUT, timeout, receivedStatus);
            } catch (BoundedHttp.ResponseTooLargeException tooLarge) {
                throw failure(FailureCode.RESPONSE_TOO_LARGE, tooLarge, receivedStatus);
            }
        } catch (CancellationException cancelledRequest) {
            throw failure(FailureCode.CANCELLED, cancelledRequest, receivedStatus);
        } catch (RequestException classified) {
            throw classified;
        } catch (IOException transportFailure) {
            if (cancelled.get()) throw failure(FailureCode.CANCELLED, transportFailure, receivedStatus);
            throw failure(FailureCode.TRANSPORT_ERROR, transportFailure, receivedStatus);
        } finally {
            if (stream != null) {
                try {
                    stream.close();
                } catch (IOException ignored) {
                    // The connection is disconnected below regardless.
                }
            }
            if (connection != null) {
                activeConnection.compareAndSet(connection, null);
                connection.disconnect();
            }
        }
    }

    public void cancel() {
        cancelled.set(true);
        HttpURLConnection connection = activeConnection.getAndSet(null);
        if (connection != null) connection.disconnect();
    }

    public boolean isCancelled() {
        return cancelled.get();
    }

    private static RequestException failure(FailureCode code, Throwable cause) {
        return failure(code, cause, null);
    }

    private static RequestException failure(FailureCode code, Throwable cause, Integer receivedStatus) {
        return new RequestException(code, cause, receivedStatus);
    }

    public record Response(int status, byte[] body, Map<String, List<String>> headers) {
        public Response {
            body = body == null ? new byte[0] : body.clone();
            Map<String, List<String>> copied = new LinkedHashMap<>();
            if (headers != null) {
                headers.forEach((name, values) -> {
                    if (name != null && values != null) copied.put(name, List.copyOf(values));
                });
            }
            headers = Map.copyOf(copied);
        }

        public Response(int status, byte[] body) {
            this(status, body, Map.of());
        }

        @Override
        public byte[] body() {
            return body.clone();
        }

        @Override
        public Map<String, List<String>> headers() {
            return headers;
        }

        public String firstHeader(String name) {
            if (name == null) return null;
            for (Map.Entry<String, List<String>> entry : headers.entrySet()) {
                if (entry.getKey().equalsIgnoreCase(name) && !entry.getValue().isEmpty()) {
                    return entry.getValue().getFirst();
                }
            }
            return null;
        }
    }

    public enum FailureCode {
        CONNECT_TIMEOUT("connect_timeout"),
        READ_TIMEOUT("read_timeout"),
        RESPONSE_TOO_LARGE("response_too_large"),
        CANCELLED("cancelled"),
        TRANSPORT_ERROR("transport_error");

        private final String safeCode;

        FailureCode(String safeCode) {
            this.safeCode = safeCode;
        }

        public String safeCode() {
            return safeCode;
        }
    }

    public static final class RequestException extends IOException {
        private final FailureCode code;
        private final OptionalInt receivedStatus;

        private RequestException(FailureCode code, Throwable cause, Integer receivedStatus) {
            super(code.safeCode(), cause);
            this.code = code;
            this.receivedStatus = receivedStatus == null ? OptionalInt.empty() : OptionalInt.of(receivedStatus);
        }

        public FailureCode code() {
            return code;
        }

        public OptionalInt receivedStatus() {
            return receivedStatus;
        }
    }

    @FunctionalInterface
    public interface ConnectionConfigurer {
        void configure(HttpURLConnection connection) throws IOException;
    }

    @FunctionalInterface
    interface ConnectionFactory {
        HttpURLConnection open(URI uri) throws IOException;
    }
}
