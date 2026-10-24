package com.seggellion.britannia_mod.gametest;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.seggellion.britannia_mod.BritanniaMod;
import com.seggellion.britannia_mod.server.auth.ServerCredentials;
import com.seggellion.britannia_mod.server.health.ServerHeartbeatClient;
import com.seggellion.britannia_mod.server.health.ServerHeartbeatService;
import com.sun.net.httpserver.HttpServer;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Proves what plain JUnit cannot: the heartbeat is wired to the real server lifecycle.
 *
 * <ol>
 *   <li>{@code ServerStartedEvent} really invoked {@link ServerHeartbeatService#start}, and the
 *       production gate left it inert because a {@code GameTestServer} is not a dedicated server.</li>
 *   <li>Once started through the explicit GameTest seam (its own credentials, the real
 *       {@link ServerHeartbeatClient} stack and the shared {@code ServerHttpExecutor}), real
 *       {@code ServerTickEvent.Post} ticks send one signed report to a loopback endpoint.</li>
 *   <li>{@code stop} detaches it, and further real ticks send nothing.</li>
 * </ol>
 *
 * The shared {@code ServerAuthRegistry} is never touched, so sibling GameTests are unaffected. All
 * of this stays in one ordered method because the registry is keyed by the one session server.
 */
@GameTestHolder(BritanniaMod.MODID)
@PrefixGameTestTemplate(false)
public final class ServerHeartbeatGameTests {
    private static final String TEMPLATE = "service_npc_spawn_test_empty";
    private static final String SECRET = "test-only-secret-sentinel";

    private ServerHeartbeatGameTests() {
    }

    record Captured(String path, Map<String, String> headers, byte[] body) {}

    @GameTest(template = TEMPLATE, timeoutTicks = 400)
    public static void realLifecycleGatesTicksAndStopsTheHeartbeat(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();

        check("not_a_dedicated_server".equals(ServerHeartbeatService.inertReasonForTest(server))
                && !ServerHeartbeatService.isActive(server),
            "ServerStartedEvent should have run the production gate and left a GameTestServer inert; reason="
                + ServerHeartbeatService.inertReasonForTest(server));

        List<Captured> captured = new CopyOnWriteArrayList<>();
        HttpServer endpoint;
        try {
            endpoint = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        } catch (java.io.IOException failure) {
            throw new GameTestAssertException("could not open a loopback endpoint: " + failure.getMessage());
        }
        endpoint.createContext("/", exchange -> {
            Map<String, String> headers = new java.util.HashMap<>();
            exchange.getRequestHeaders().forEach((name, values) -> headers.put(name.toLowerCase(), values.getFirst()));
            captured.add(new Captured(exchange.getRequestURI().getRawPath(), headers, exchange.getRequestBody().readAllBytes()));
            byte[] response = "{\"status\":\"accepted\",\"next_heartbeat_within_seconds\":60,\"stale_after_seconds\":180}"
                .getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, response.length);
            exchange.getResponseBody().write(response);
            exchange.close();
        });
        endpoint.start();

        UUID serverKey = UUID.randomUUID();
        ServerCredentials credentials = ServerCredentials.forGameTesting(
            URI.create("http://127.0.0.1:" + endpoint.getAddress().getPort()), serverKey, "Heartbeat GameTest Shard");
        ServerHeartbeatService.startForGameTesting(server, credentials);
        check(ServerHeartbeatService.isActive(server), "the GameTest seam did not register the service");

        int[] sentBeforeStop = new int[1];
        helper.startSequence()
            .thenWaitUntil(() -> {
                check(!captured.isEmpty(), "no heartbeat reached the loopback endpoint yet");
                ServerHeartbeatService active = ServerHeartbeatService.activeForTest(server);
                check(active != null && active.lastResultForTest() instanceof ServerHeartbeatClient.Accepted,
                    "the service has not recorded the accepted answer yet");
            })
            .thenExecute(() -> {
                Captured request = captured.getFirst();
                check("/api/server_heartbeat".equals(request.path()), "wrong path " + request.path());
                check("Heartbeat GameTest Shard".equals(request.headers().get("shard-name")), "wrong Shard-Name");
                check(serverKey.toString().equals(request.headers().get("minecraft-server-key")), "wrong Minecraft-Server-Key");
                check(validSignature(request), "the X-Signature does not match an independently computed HMAC");
                String text = new String(request.body(), StandardCharsets.UTF_8);
                check(!text.contains(SECRET), "the body leaked the shard secret");
                JsonObject body = JsonParser.parseString(text).getAsJsonObject();
                check(body.has("player_count") && body.get("player_count").getAsInt() >= 0, "player_count missing: " + text);
                check(body.has("max_players"), "max_players missing: " + text);
                check(body.has("uptime_seconds"), "uptime_seconds missing: " + text);
                check(body.has("minecraft_version") && body.has("neoforge_version"), "runtime versions missing: " + text);

                ServerHeartbeatService active = ServerHeartbeatService.activeForTest(server);
                sentBeforeStop[0] = captured.size();
                ServerHeartbeatService.stop(server);
                check(!ServerHeartbeatService.isActive(server), "stop() left the service registered");
                check(active != null && active.isStopped(), "the stopped instance does not report itself as stopped");
            })
            .thenIdle(40)
            .thenExecute(() -> {
                endpoint.stop(0);
                check(captured.size() == sentBeforeStop[0], "a report was sent after stop()");
            })
            .thenSucceed();
    }

    private static boolean validSignature(Captured request) {
        try {
            String canonical = String.join("\n", "POST", request.path(), request.headers().get("x-signature-timestamp"),
                request.headers().get("x-signature-nonce"),
                HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(request.body())));
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(canonical.getBytes(StandardCharsets.UTF_8)))
                .equals(request.headers().get("x-signature"));
        } catch (Exception failure) {
            return false;
        }
    }

    /** {@link GameTestAssertException} only: anything else inside succeedWhen crashes the GameTest server. */
    private static void check(boolean condition, String message) {
        if (!condition) throw new GameTestAssertException(message);
    }
}
