package com.seggellion.britannia_mod.quest.v2;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import com.seggellion.britannia_mod.server.auth.ServerAuthRegistry;
import com.seggellion.britannia_mod.server.auth.ServerCredentials;
import com.seggellion.britannia_mod.server.http.RailsApiUrlResolver;
import com.seggellion.britannia_mod.server.http.ServerHttpExecutor;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dedicated.DedicatedServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import sun.misc.Unsafe;

import java.io.IOException;
import java.lang.reflect.Field;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class QuestV2OversizedResponseTest {
    @TempDir Path temp;
    private MinecraftServer authenticatedServer;
    private HttpServer httpServer;

    @AfterEach
    void closeServer() {
        if (authenticatedServer != null) {
            ServerAuthRegistry.clear(authenticatedServer);
            ServerHttpExecutor.shutdown(authenticatedServer);
        }
        if (httpServer != null) httpServer.stop(0);
    }

    @Test
    void productionMappingKeepsStatusAndUsesStatusRetryPolicyForOversizedBodies() throws Exception {
        AtomicReference<Reply> reply = startLoopback();
        QuestV2Client client = new QuestV2Client();

        for (int size : List.of(65_535, QuestV2Protocol.MAX_BODY_BYTES)) {
            reply.set(new Reply(200, new byte[size]));
            QuestV2Client.Response response = client.command(authenticatedServer, "{}".getBytes(StandardCharsets.UTF_8)).join();
            assertEquals(200, response.status());
            assertEquals(size, response.body().length);
            assertEquals(null, response.failure());
        }

        for (int status : List.of(200, 400, 429, 503, 599)) {
            reply.set(new Reply(status, new byte[QuestV2Protocol.MAX_BODY_BYTES + 1]));
            QuestV2Client.Response response = client.command(authenticatedServer, "{}".getBytes(StandardCharsets.UTF_8)).join();
            assertEquals(status, response.status(), "received status " + status);
            assertEquals("response_too_large", response.failure(), "diagnostic " + status);
            assertFalse(response.transportFailure(), "oversize is deterministic after status " + status);
            assertEquals(status == 429 || status >= 500 && status <= 599, response.retryable(),
                    "retry classification " + status);
        }
    }

    @Test
    void oversizedCommandAndAcceptanceAreHeldWithoutIdentityOrByteChangesAcrossTicksAndReload() throws Exception {
        AtomicReference<Reply> reply = startLoopback();
        reply.set(new Reply(200, new byte[QuestV2Protocol.MAX_BODY_BYTES + 1]));
        QuestV2Client production = new QuestV2Client();
        QuestV2Client.Response command = production.command(authenticatedServer,
                "{}".getBytes(StandardCharsets.UTF_8)).join();
        QuestV2Client.Response acceptance = production.accept(authenticatedServer,
                "{}".getBytes(StandardCharsets.UTF_8)).join();

        assertHeldAcrossTicksAndReload(QuestV2QueueStore.Kind.COMMAND, command,
                temp.resolve("oversized-command"));
        assertHeldAcrossTicksAndReload(QuestV2QueueStore.Kind.ACCEPTANCE, acceptance,
                temp.resolve("oversized-acceptance"));
    }

    @Test
    void everyNonOversizeFailureCodeRemainsRetryable() {
        for (String code : List.of("connect_timeout", "read_timeout", "cancelled", "transport_error",
                "overall_timeout", "executor_saturated", "credentials_unavailable")) {
            QuestV2Client.Response response = new QuestV2Client.Response(0, new byte[0], code);
            assertTrue(response.transportFailure(), code);
            assertTrue(response.retryable(), code);
        }
    }

    @Test
    void oversizedRetryableStatusesUseSettledBackoffWithoutChangingIdentityOrBytes() throws Exception {
        AtomicReference<Reply> reply = startLoopback();
        QuestV2Client production = new QuestV2Client();
        for (int status : List.of(429, 503, 599)) {
            reply.set(new Reply(status, new byte[QuestV2Protocol.MAX_BODY_BYTES + 1]));
            QuestV2Client.Response mapped = production.command(authenticatedServer,
                    "{}".getBytes(StandardCharsets.UTF_8)).join();
            FakeExchange exchange = new FakeExchange();
            exchange.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL,
                    response(200, QuestV2TestJson.journal(null, false)));
            exchange.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS,
                    response(200, QuestV2TestJson.requirements(false)));
            for (int attempt = 0; attempt < 7; attempt++) {
                exchange.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS, mapped);
            }
            MutableClock clock = new MutableClock(1_000);
            UUID player = UUID.randomUUID();
            QuestV2Loader loader = new QuestV2Loader(temp.resolve("retry-" + status),
                    new QuestV2Client(exchange), new RecordingSink(), clock);
            assertTrue(loader.refresh(null, player).join());
            assertTrue(loader.choose(null, player, QuestV2TestJson.RUN, QuestV2TestJson.CHOICE));
            QuestV2QueueStore.Pending first = loader.queue().all().getFirst();
            UUID identity = first.replayIdentity();
            byte[] bytes = first.body();
            long[] delays = {0, 10_000, 30_000, 60_000, 120_000, 300_000, 300_000};

            for (int attempt = 0; attempt < delays.length; attempt++) {
                if (attempt > 0) {
                    clock.millis = loader.queue().all().getFirst().nextAttemptEpochMillis();
                    loader.maintain(null, player);
                }
                QuestV2QueueStore.Pending pending = loader.queue().all().getFirst();
                assertEquals(attempt + 1, pending.attempts(), status + " attempt " + attempt);
                assertEquals(clock.millis + delays[attempt], pending.nextAttemptEpochMillis(),
                        status + " delay " + attempt);
                assertEquals(identity, pending.replayIdentity());
                assertArrayEquals(bytes, pending.body());
                assertFalse(pending.held());
            }
            assertEquals(7, exchange.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS));
        }
    }

    private void assertHeldAcrossTicksAndReload(QuestV2QueueStore.Kind kind,
                                                QuestV2Client.Response mapped,
                                                Path durable) throws Exception {
        FakeExchange exchange = new FakeExchange();
        RecordingSink sink = new RecordingSink();
        MutableClock clock = new MutableClock(1_000);
        UUID player = UUID.randomUUID();
        RailsApiUrlResolver.Endpoint endpoint;
        if (kind == QuestV2QueueStore.Kind.COMMAND) {
            endpoint = RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS;
            exchange.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL,
                    response(200, QuestV2TestJson.journal(null, false)));
            exchange.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS,
                    response(200, QuestV2TestJson.requirements(false)));
            exchange.answer(endpoint, mapped);
        } else {
            endpoint = RailsApiUrlResolver.Endpoint.QUEST_V2_ACCEPTANCES;
            exchange.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_OFFERS,
                    response(200, QuestV2TestJson.offers()));
            exchange.answer(endpoint, mapped);
        }
        QuestV2Loader loader = new QuestV2Loader(durable, new QuestV2Client(exchange), sink, clock);
        if (kind == QuestV2QueueStore.Kind.COMMAND) {
            assertTrue(loader.refresh(null, player).join());
            assertTrue(loader.choose(null, player, QuestV2TestJson.RUN, QuestV2TestJson.CHOICE));
        } else {
            assertEquals(1, loader.offers(null, player, UUID.randomUUID()).join().size());
            assertTrue(loader.accept(null, player,
                    UUID.fromString("20000000-0000-4000-8000-000000000001")));
        }

        QuestV2QueueStore.Pending held = loader.queue().all().getFirst();
        byte[] exactBytes = held.body();
        UUID exactIdentity = held.replayIdentity();
        assertTrue(held.held(), kind.toString());
        assertEquals(0, held.attempts());
        assertEquals(1, exchange.calls(endpoint));

        for (int tick = 0; tick < 10; tick++) {
            clock.millis += 300_001;
            loader.maintain(null, player);
        }
        assertEquals(1, exchange.calls(endpoint));

        FakeExchange afterReload = new FakeExchange();
        QuestV2Loader reloaded = new QuestV2Loader(durable, new QuestV2Client(afterReload),
                new RecordingSink(), clock);
        reloaded.retryDue(null, player);
        QuestV2QueueStore.Pending durableEntry = reloaded.queue().all().getFirst();
        assertTrue(durableEntry.held());
        assertEquals(exactIdentity, durableEntry.replayIdentity());
        assertArrayEquals(exactBytes, durableEntry.body());
        assertEquals(0, afterReload.calls(endpoint));
    }

    private AtomicReference<Reply> startLoopback() throws Exception {
        AtomicReference<Reply> reply = new AtomicReference<>();
        httpServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        httpServer.createContext("/", exchange -> send(exchange, reply.get()));
        httpServer.start();
        authenticatedServer = fakeServer();
        ServerAuthRegistry.installForGameTesting(authenticatedServer, ServerCredentials.forGameTesting(
                java.net.URI.create("http://127.0.0.1:" + httpServer.getAddress().getPort()),
                UUID.randomUUID()));
        return reply;
    }

    private static void send(HttpExchange exchange, Reply reply) throws IOException {
        try (exchange) {
            exchange.getRequestBody().readAllBytes();
            exchange.sendResponseHeaders(reply.status(), reply.body().length);
            exchange.getResponseBody().write(reply.body());
        }
    }

    private static MinecraftServer fakeServer() throws Exception {
        return (MinecraftServer) unsafe().allocateInstance(DedicatedServer.class);
    }

    private static Unsafe unsafe() throws Exception {
        Field field = Unsafe.class.getDeclaredField("theUnsafe");
        field.setAccessible(true);
        return (Unsafe) field.get(null);
    }

    private static QuestV2Client.Response response(int status, String body) {
        return new QuestV2Client.Response(status, body.getBytes(StandardCharsets.UTF_8), null);
    }

    private record Reply(int status, byte[] body) {}

    private static final class FakeExchange implements QuestV2Client.Exchange {
        private final Map<RailsApiUrlResolver.Endpoint, ArrayDeque<QuestV2Client.Response>> answers =
                new EnumMap<>(RailsApiUrlResolver.Endpoint.class);
        private final Map<RailsApiUrlResolver.Endpoint, Integer> calls =
                new EnumMap<>(RailsApiUrlResolver.Endpoint.class);

        void answer(RailsApiUrlResolver.Endpoint endpoint, QuestV2Client.Response response) {
            answers.computeIfAbsent(endpoint, ignored -> new ArrayDeque<>()).add(response);
        }

        int calls(RailsApiUrlResolver.Endpoint endpoint) {
            return calls.getOrDefault(endpoint, 0);
        }

        @Override
        public CompletableFuture<QuestV2Client.Response> exchange(MinecraftServer server,
                RailsApiUrlResolver.Endpoint endpoint, Map<String, String> query, byte[] body) {
            calls.merge(endpoint, 1, Integer::sum);
            ArrayDeque<QuestV2Client.Response> queued = answers.get(endpoint);
            if (queued == null || queued.isEmpty()) {
                return CompletableFuture.failedFuture(new AssertionError("unexpected request " + endpoint));
            }
            return CompletableFuture.completedFuture(queued.removeFirst());
        }
    }

    private static final class RecordingSink implements QuestV2Loader.ClientSink {
        final List<String> messages = new ArrayList<>();
        @Override public void journal(UUID playerUuid, byte[] allowlistedProjection) {}
        @Override public boolean terminalNotice(UUID playerUuid, byte[] fiveFieldNotice) { return false; }
        @Override public void message(UUID playerUuid, String message) { messages.add(message); }
    }

    private static final class MutableClock extends Clock {
        private long millis;
        private MutableClock(long millis) { this.millis = millis; }
        @Override public ZoneId getZone() { return ZoneId.of("UTC"); }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return Instant.ofEpochMilli(millis); }
        @Override public long millis() { return millis; }
    }
}
