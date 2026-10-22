package com.seggellion.britannia_mod.gametest;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import com.seggellion.britannia_mod.BritanniaMod;
import com.seggellion.britannia_mod.network.payload.ClientboundSyncQuestsPayload;
import com.seggellion.britannia_mod.network.payload.QuestActionC2SPayload;
import com.seggellion.britannia_mod.network.payload.QuestActionResultS2CPayload;
import com.seggellion.britannia_mod.quest.ClientQuestEntry;
import com.seggellion.britannia_mod.quest.QuestActionTelemetry;
import com.seggellion.britannia_mod.quest.QuestProxyService;
import com.seggellion.britannia_mod.quest.ServerQuestTable;
import com.seggellion.britannia_mod.quest.delivery.QuestRewardDeliveryClient;
import com.seggellion.britannia_mod.quest.delivery.QuestRewardDeliveryLedger;
import com.seggellion.britannia_mod.quest.delivery.QuestRewardDeliveryProtocol;
import com.seggellion.britannia_mod.quest.delivery.QuestRewardDeliveryService;
import com.seggellion.britannia_mod.server.auth.RequestSignature;
import com.seggellion.britannia_mod.server.auth.ServerAuthRegistry;
import com.seggellion.britannia_mod.server.auth.ServerCredentials;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.registration.ChannelAttributes;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.layout.PatternLayout;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;

/** Regression coverage for a signed v1 quest POST whose committed answer is lost in transit. */
@GameTestHolder(BritanniaMod.MODID)
@PrefixGameTestTemplate(false)
public final class QuestTurnInRetryGameTests {
    private static final String TEMPLATE = "service_npc_spawn_test_empty";
    private static final long QUEST_ID = 77L;
    private static final String QUEST_STATE_ID = "7007";
    private static final String CHOICE_ID = "finish";
    private static final String SECRET = "test-only-secret-sentinel";
    private static final UUID ZERO_UUID = new UUID(0L, 0L);

    private QuestTurnInRetryGameTests() {
    }

    /**
     * Rails committed the first turn-in, but the relay reset the socket after consuming the whole
     * request. The one application retry must therefore be a newly signed request carrying the
     * original business identity, so Rails can return its stored completion and delivery.
     */
    @GameTest(template = TEMPLATE, timeoutTicks = 400,
        batch = "quest_turn_in_retry_lost_committed_response")
    public static void lostCommittedTurnInResponseUsesFreshSignatureAndStoredReplay(GameTestHelper helper) {
        Scenario scenario = null;
        try {
            scenario = new Scenario(helper, true);
            Scenario active = scenario;
            active.choose();
            active.await(() -> active.rails.requests().size() >= 2 && active.actionResults > 0, () -> {
                List<RecordedRequest> requests = active.rails.requests();
                checkCount(2, requests.size(), "the lost turn-in response did not produce exactly two requests");
                RecordedRequest first = requests.get(0);
                RecordedRequest second = requests.get(1);

                check(!first.nonce().equals(second.nonce()),
                    "the second request repeated the first signed nonce " + first.nonce()
                        + "; quest_action_retry_logged="
                        + active.logs.contains("event=quest_action_retry request_uuid=" + active.requestUuid));
                check(!first.signature().equals(second.signature()),
                    "the second request repeated the first signature");
                check(validSignature(first), "the first request signature was invalid");
                check(validSignature(second), "the second request signature was invalid");
                check(first.path().equals(second.path()), "the retry changed the request path");
                check(first.body().equals(second.body()), "the retry changed the request body");

                JsonObject firstBody = JsonParser.parseString(first.body()).getAsJsonObject();
                JsonObject secondBody = JsonParser.parseString(second.body()).getAsJsonObject();
                check(active.requestUuid.equals(firstBody.get("request_uuid").getAsString()),
                    "the first request did not carry the packet request_uuid");
                check(active.requestUuid.equals(secondBody.get("request_uuid").getAsString()),
                    "the retry minted a different request_uuid");
                check(CHOICE_ID.equals(firstBody.get("choice_id").getAsString())
                        && CHOICE_ID.equals(secondBody.get("choice_id").getAsString()),
                    "the retry changed choice_id");

                int failureLog = active.logs.indexOf(
                    "event=quest_rails_call_failed request_uuid=" + active.requestUuid);
                int retryLog = active.logs.indexOf(
                    "event=quest_action_retry request_uuid=" + active.requestUuid
                        + " action=CHOOSE attempt=1 status=503");
                check(failureLog >= 0,
                    "the lost response did not log quest_rails_call_failed: " + active.logs.messages());
                check(retryLog > failureLog,
                    "the application retry was not logged as attempt=1: " + active.logs.messages());
                check(active.countItem("minecraft:gold_ingot") == 1,
                    "the replayed reward was not applied exactly once");
                checkCount(1, active.acknowledgements.size(),
                    "the replayed reward delivery was not acknowledged exactly once");
                check(!ServerQuestTable.hasActiveQuestId(active.player, QUEST_ID),
                    "the completed quest remained in the server journal");
                check(active.latestClientJournalSize == 0,
                    "the completed quest remained in the client journal sync");
                check(active.lastStatus == 200, "the stored completion was not returned to the client");
                active.succeed();
            });
        } catch (Throwable failure) {
            if (scenario != null) scenario.close();
            throw new GameTestAssertException("lost-response scenario setup failed: " + failure);
        }
    }

    /** A non-turn-in transport failure is surfaced once and is never transparently resent. */
    @GameTest(template = TEMPLATE, timeoutTicks = 400,
        batch = "quest_turn_in_retry_non_choose_no_resend")
    public static void nonTurnInTransportFailureIsNotTransparentlyResent(GameTestHelper helper) {
        Scenario scenario = null;
        try {
            scenario = new Scenario(helper, false);
            Scenario active = scenario;
            active.start();
            active.await(() -> active.actionResults > 0, () -> {
                checkCount(1, active.rails.requests().size(),
                    "a non-CHOOSE signed POST was transparently resent");
                check(active.lastStatus == 503,
                    "the transport failure did not surface as HTTP 503");
                JsonObject response = JsonParser.parseString(active.lastResponse).getAsJsonObject();
                check("quest_service_unavailable".equals(response.get("error").getAsString()),
                    "the transport failure did not surface as quest_service_unavailable");
                check(!active.logs.contains("event=quest_action_retry request_uuid=" + active.requestUuid),
                    "a non-CHOOSE action reached the turn-in retry policy");
                active.succeed();
            });
        } catch (Throwable failure) {
            if (scenario != null) scenario.close();
            throw new GameTestAssertException("non-turn-in scenario setup failed: " + failure);
        }
    }

    private static final class Scenario implements AutoCloseable {
        private final GameTestHelper helper;
        private final MinecraftServer server;
        private final LoopbackRails rails;
        private final Optional<ServerCredentials> priorCredentials;
        private final EmbeddedChannel channel;
        private final ServerPlayer player;
        private final UUID deliveryUuid = UUID.randomUUID();
        private final String requestUuid = UUID.randomUUID().toString();
        private final List<QuestRewardDeliveryProtocol.AcknowledgementRequest> acknowledgements =
            new CopyOnWriteArrayList<>();
        private final RecordingAppender logs = new RecordingAppender();
        private int actionResults;
        private int lastStatus = -1;
        private String lastResponse = "";
        private int latestClientJournalSize = -1;
        private boolean closed;

        Scenario(GameTestHelper helper, boolean answerReplay) throws IOException {
            this.helper = helper;
            this.server = helper.getLevel().getServer();
            this.rails = new LoopbackRails(answerReplay, deliveryUuid);
            this.priorCredentials = ServerAuthRegistry.credentials(server);
            ServerAuthRegistry.installForGameTesting(server,
                ServerCredentials.forGameTesting(rails.origin(), UUID.randomUUID(), "turn_in_retry_test"));

            CommonListenerCookie cookie = CommonListenerCookie.createInitial(
                new GameProfile(UUID.randomUUID(), "retry-" + UUID.randomUUID().toString().substring(0, 8)), false);
            this.player = new ServerPlayer(
                server, helper.getLevel(), cookie.gameProfile(), cookie.clientInformation());
            Connection connection = new Connection(PacketFlow.SERVERBOUND);
            this.channel = new EmbeddedChannel(connection);
            ChannelAttributes.getOrCreateAdHocChannels(connection).add(ClientboundSyncQuestsPayload.TYPE.id());
            ChannelAttributes.getOrCreateAdHocChannels(connection).add(QuestActionResultS2CPayload.TYPE.id());
            server.getPlayerList().placeNewPlayer(connection, player, cookie);
            player.getInventory().clearContent();
            ServerQuestTable.replaceFromBootstrap(player, List.of(new ClientQuestEntry(
                QUEST_STATE_ID, Long.toString(QUEST_ID), "retry_quest", "Retry Giver",
                "Retry quest", "", "", "accepted")));
            QuestActionTelemetry.clear(player.getUUID());
            drainChannel();

            QuestRewardDeliveryService.resetPlayerSaver();
            QuestRewardDeliveryService.installAcknowledger((ignoredServer, request) -> {
                acknowledgements.add(request);
                return CompletableFuture.completedFuture(new QuestRewardDeliveryClient.Acknowledged(
                    new QuestRewardDeliveryProtocol.AcknowledgementResponse(
                        1, request.deliveryUuid(), "acknowledged", request.outcome().wireName(), false)));
            });
            logs.attach();
        }

        void choose() {
            QuestProxyService.handle(player, new QuestActionC2SPayload(
                101L, QuestActionC2SPayload.Action.CHOOSE, QUEST_ID, CHOICE_ID, -1,
                ZERO_UUID, requestUuid));
        }

        void start() {
            QuestProxyService.handle(player, new QuestActionC2SPayload(
                102L, QuestActionC2SPayload.Action.START, QUEST_ID, "", -1,
                ZERO_UUID, requestUuid));
        }

        int countItem(String itemId) {
            int count = 0;
            for (ItemStack stack : player.getInventory().items) {
                if (!stack.isEmpty() && itemId.equals(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString())) {
                    count += stack.getCount();
                }
            }
            return count;
        }

        void await(BooleanSupplier ready, Runnable assertion) {
            await(ready, assertion, 300);
        }

        private void await(BooleanSupplier ready, Runnable assertion, int remaining) {
            helper.runAfterDelay(1, () -> {
                try {
                    rails.throwIfFailed();
                    capturePackets();
                    if (ready.getAsBoolean()) {
                        assertion.run();
                    } else if (remaining == 0) {
                        throw new GameTestAssertException("scenario timed out: requests="
                            + rails.requests().size() + " results=" + actionResults
                            + " logs=" + logs.messages());
                    } else {
                        await(ready, assertion, remaining - 1);
                    }
                } catch (Throwable failure) {
                    close();
                    helper.fail("quest retry scenario failed: " + failure.getMessage());
                }
            });
        }

        private void capturePackets() {
            channel.runPendingTasks();
            channel.flushOutbound();
            channel.runPendingTasks();
            Object message;
            while ((message = channel.outboundMessages().poll()) != null) capturePacket(message);
        }

        private void capturePacket(Object message) {
            if (message instanceof ClientboundBundlePacket bundle) {
                for (Packet<?> packet : bundle.subPackets()) capturePacket(packet);
            } else if (message instanceof ClientboundCustomPayloadPacket custom) {
                if (custom.payload() instanceof ClientboundSyncQuestsPayload sync) {
                    latestClientJournalSize = sync.quests().size();
                } else if (custom.payload() instanceof QuestActionResultS2CPayload result) {
                    actionResults++;
                    lastStatus = result.statusCode();
                    lastResponse = result.responseJson();
                }
            }
        }

        private void drainChannel() {
            channel.flushOutbound();
            while (channel.outboundMessages().poll() != null) {
                // discard join traffic
            }
        }

        void succeed() {
            close();
            helper.succeed();
        }

        @Override
        public void close() {
            if (closed) return;
            closed = true;
            logs.close();
            rails.close();
            QuestRewardDeliveryService.resetAcknowledger();
            QuestRewardDeliveryService.resetPlayerSaver();
            QuestRewardDeliveryLedger.store(server).removeForTesting(deliveryUuid);
            QuestRewardDeliveryService.forgetScheduleForTesting(deliveryUuid);
            QuestActionTelemetry.clear(player.getUUID());
            ServerQuestTable.forget(player.getUUID());
            server.getPlayerList().remove(player);
            if (priorCredentials.isPresent()) {
                ServerAuthRegistry.installForGameTesting(server, priorCredentials.get());
            } else {
                ServerAuthRegistry.clear(server);
            }
        }
    }

    /** A tiny HTTP/1.1 endpoint with control over the TCP close that HttpServer does not expose. */
    private static final class LoopbackRails implements AutoCloseable {
        private final ServerSocket listener;
        private final Thread thread;
        private final boolean answerReplay;
        private final UUID deliveryUuid;
        private final List<RecordedRequest> requests = new CopyOnWriteArrayList<>();
        private final Set<String> seenNonces = java.util.concurrent.ConcurrentHashMap.newKeySet();
        private final AtomicReference<Throwable> failure = new AtomicReference<>();
        private volatile boolean closed;

        LoopbackRails(boolean answerReplay, UUID deliveryUuid) throws IOException {
            this.answerReplay = answerReplay;
            this.deliveryUuid = deliveryUuid;
            this.listener = new ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"));
            this.thread = new Thread(this::serve, "quest-turn-in-retry-loopback");
            thread.setDaemon(true);
            thread.start();
        }

        URI origin() {
            return URI.create("http://127.0.0.1:" + listener.getLocalPort());
        }

        List<RecordedRequest> requests() {
            return List.copyOf(requests);
        }

        void throwIfFailed() {
            Throwable problem = failure.get();
            if (problem != null) throw new GameTestAssertException("loopback endpoint failed: " + problem);
        }

        private void serve() {
            try {
                while (!closed) {
                    Socket socket = listener.accept();
                    handle(socket);
                }
            } catch (SocketException stopped) {
                if (!closed) failure.compareAndSet(null, stopped);
            } catch (Throwable problem) {
                failure.compareAndSet(null, problem);
            }
        }

        private void handle(Socket socket) throws IOException {
            BufferedInputStream input = new BufferedInputStream(socket.getInputStream());
            String requestLine = readLine(input);
            if (requestLine == null || requestLine.isBlank()) throw new IOException("missing request line");
            String[] requestParts = requestLine.split(" ", 3);
            if (requestParts.length != 3) throw new IOException("malformed request line: " + requestLine);

            Map<String, String> headers = new LinkedHashMap<>();
            String line;
            while ((line = readLine(input)) != null && !line.isEmpty()) {
                int colon = line.indexOf(':');
                if (colon <= 0) throw new IOException("malformed header: " + line);
                headers.put(line.substring(0, colon).trim().toLowerCase(Locale.ROOT),
                    line.substring(colon + 1).trim());
            }
            int length = Integer.parseInt(headers.getOrDefault("content-length", "0"));
            byte[] body = input.readNBytes(length);
            if (body.length != length) throw new IOException("short request body");
            if (!"POST".equals(requestParts[0]) || !expectedQuestPath().equals(requestParts[1])) {
                respond(socket, 200, "{\"success\":true}");
                return;
            }
            RecordedRequest request = new RecordedRequest(requestParts[1],
                headers.getOrDefault(RequestSignature.NONCE_HEADER.toLowerCase(Locale.ROOT), ""),
                headers.getOrDefault(RequestSignature.TIMESTAMP_HEADER.toLowerCase(Locale.ROOT), ""),
                headers.getOrDefault(RequestSignature.SIGNATURE_HEADER.toLowerCase(Locale.ROOT), ""),
                new String(body, StandardCharsets.UTF_8));
            requests.add(request);

            if (!seenNonces.add(request.nonce())) {
                respond(socket, 409, "{\"success\":false,\"error\":\"nonce_replay\"}");
                return;
            }
            if (requests.size() == 1) {
                socket.setSoLinger(true, 0);
                socket.close();
                return;
            }
            if (answerReplay) {
                respond(socket, 200, completionAnswer(deliveryUuid));
            } else {
                respond(socket, 500, "{\"success\":false,\"error\":\"unexpected_second_request\"}");
            }
        }

        private String expectedQuestPath() {
            String action = answerReplay ? "choose" : "start";
            return "/api/quests/" + QUEST_ID + "/" + action;
        }

        private static String readLine(BufferedInputStream input) throws IOException {
            ByteArrayOutputStream line = new ByteArrayOutputStream();
            int previous = -1;
            int current;
            while ((current = input.read()) != -1) {
                if (previous == '\r' && current == '\n') {
                    byte[] bytes = line.toByteArray();
                    return new String(bytes, 0, Math.max(0, bytes.length - 1), StandardCharsets.ISO_8859_1);
                }
                line.write(current);
                previous = current;
                if (line.size() > 16_384) throw new IOException("HTTP line too long");
            }
            return line.size() == 0 ? null : line.toString(StandardCharsets.ISO_8859_1);
        }

        private static void respond(Socket socket, int status, String body) throws IOException {
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            String reason = status == 200 ? "OK" : status == 409 ? "Conflict" : "Internal Server Error";
            String headers = "HTTP/1.1 " + status + " " + reason + "\r\n"
                + "Content-Type: application/json\r\n"
                + "Content-Length: " + bytes.length + "\r\n"
                + "Connection: close\r\n\r\n";
            try (socket; OutputStream output = socket.getOutputStream()) {
                output.write(headers.getBytes(StandardCharsets.ISO_8859_1));
                output.write(bytes);
                output.flush();
            }
        }

        @Override
        public void close() {
            closed = true;
            try {
                listener.close();
            } catch (IOException ignored) {
                // already closed
            }
            thread.interrupt();
        }
    }

    private static final class RecordingAppender extends AbstractAppender implements AutoCloseable {
        private final List<String> messages = new CopyOnWriteArrayList<>();
        private org.apache.logging.log4j.core.Logger logger;

        RecordingAppender() {
            super("quest-turn-in-retry-" + UUID.randomUUID(), null,
                PatternLayout.createDefaultLayout(), false, null);
        }

        void attach() {
            start();
            logger = (org.apache.logging.log4j.core.Logger) LogManager.getLogger(QuestProxyService.class);
            logger.addAppender(this);
        }

        @Override
        public void append(LogEvent event) {
            messages.add(event.getMessage().getFormattedMessage());
        }

        boolean contains(String fragment) {
            return messages.stream().anyMatch(message -> message.contains(fragment));
        }

        int indexOf(String fragment) {
            for (int index = 0; index < messages.size(); index++) {
                if (messages.get(index).contains(fragment)) return index;
            }
            return -1;
        }

        List<String> messages() {
            return List.copyOf(messages);
        }

        @Override
        public void close() {
            if (logger != null) logger.removeAppender(this);
            stop();
        }
    }

    private record RecordedRequest(String path, String nonce, String timestamp,
                                   String signature, String body) {
    }

    private static boolean validSignature(RecordedRequest request) {
        if (request.nonce().isBlank() || request.timestamp().isBlank() || request.signature().isBlank()) {
            return false;
        }
        try {
            String bodyHash = HexFormat.of().formatHex(
                MessageDigest.getInstance("SHA-256").digest(request.body().getBytes(StandardCharsets.UTF_8)));
            String canonical = String.join("\n", "POST", request.path(), request.timestamp(),
                request.nonce(), bodyHash);
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            String expected = HexFormat.of().formatHex(mac.doFinal(canonical.getBytes(StandardCharsets.UTF_8)));
            return MessageDigest.isEqual(expected.getBytes(StandardCharsets.US_ASCII),
                request.signature().getBytes(StandardCharsets.US_ASCII));
        } catch (Exception failure) {
            throw new GameTestAssertException("could not validate request signature: " + failure);
        }
    }

    private static String completionAnswer(UUID deliveryUuid) {
        return "{\"success\":true,\"quest_id\":" + QUEST_ID
            + ",\"quest_state_id\":\"" + QUEST_STATE_ID + "\",\"replayed\":true,"
            + "\"granted_items\":[{\"id\":\"minecraft:gold_ingot\",\"count\":1}],"
            + "\"reward_delivery\":{\"protocol_version\":1,\"delivery_uuid\":\"" + deliveryUuid
            + "\",\"quest_id\":" + QUEST_ID + ",\"quest_state_id\":\"" + QUEST_STATE_ID
            + "\",\"transition_key\":\"retry_finish\",\"items\":[{\"id\":\"minecraft:gold_ingot\","
            + "\"count\":1,\"temporary\":false}],\"state\":\"pending\","
            + "\"created_at\":\"2026-10-22T12:00:00Z\"},"
            + "\"accepted_quest\":{\"id\":\"" + QUEST_STATE_ID + "\",\"quest_state_id\":\""
            + QUEST_STATE_ID + "\",\"quest_id\":\"" + QUEST_ID + "\",\"quest_key\":\"retry_quest\","
            + "\"name\":\"Retry quest\",\"quest_giver_name\":\"Retry Giver\","
            + "\"status\":\"completed\",\"triggers\":{}},\"client_actions\":[]}";
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new GameTestAssertException(message);
    }

    private static void checkCount(int expected, int actual, String message) {
        check(expected == actual, message + " (expected " + expected + ", saw " + actual + ")");
    }
}
