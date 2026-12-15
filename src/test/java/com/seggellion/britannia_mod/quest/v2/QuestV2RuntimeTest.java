package com.seggellion.britannia_mod.quest.v2;

import com.seggellion.britannia_mod.quest.events.QuestEventHandlers;
import com.seggellion.britannia_mod.server.auth.ServerAuthRegistry;
import com.seggellion.britannia_mod.server.auth.ServerCredentials;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dedicated.DedicatedServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import sun.misc.Unsafe;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.AccessDeniedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.Map;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class QuestV2RuntimeTest {
    @TempDir Path temp;

    @Test
    void retiredRuntimeAdmitsUnlistedPlayersAndRefusesEveryLegacyRequest() throws Exception {
        MinecraftServer server = fakeServer();
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        ServerAuthRegistry.installForGameTesting(server, ServerCredentials.forGameTesting(
                java.net.URI.create("http://127.0.0.1:1"), UUID.randomUUID(), "Retired", false,
                Set.of(), true));
        QuestV2Runtime.setDurableDirectoryForGameTesting(server, temp.resolve("retired-runtime"));
        try {
            QuestV2Loader loader = QuestV2Runtime.get(server);
            assertNotNull(loader);
            assertEquals(QuestV2Feature.Cohort.RETIRED, loader.cohort(first));
            assertEquals(QuestV2Feature.Cohort.RETIRED, loader.cohort(second));
            assertFalse(QuestV2Runtime.legacyRequestAllowed(server, first));
            assertFalse(QuestV2Runtime.legacyRequestAllowed(server, second));
        } finally {
            QuestV2Runtime.remove(server);
            ServerAuthRegistry.clear(server);
        }
    }

    @Test
    void realStoppingLogoutStoppedOrderNeverRecreatesAndFinallyReleasesRuntime() throws Exception {
        UUID player = UUID.randomUUID();
        UUID run = UUID.randomUUID();
        UUID replayIdentity = UUID.randomUUID();
        Path durable = temp.resolve("britannia-quest-v2");

        QuestV2Loader first = loader(durable);
        byte[] body = commandBody(replayIdentity);
        QuestV2QueueStore.Pending queued = new QuestV2QueueStore.Pending(UUID.randomUUID(), player,
                QuestV2QueueStore.Kind.COMMAND, replayIdentity, body, 0, 0);
        assertTrue(first.queue().enqueue(queued));
        new QuestV2ModeStore(durable.resolve("modes")).activate(player);
        new QuestV2NoticeStore(durable.resolve("notices")).markDelivered(player, run);
        QuestV2Loader runtime = new QuestV2Loader(durable, new QuestV2Client(), emptySink(),
                java.time.Clock.systemUTC(), (pending, status, reason) -> {}, Set.of(player),
                QuestV2Feature.ServerState.ENABLED);

        MinecraftServer server = fakeServer();
        ServerPlayer serverPlayer = fakePlayer(server, player);
        Map<MinecraftServer, QuestV2Loader> loaders = runtimeLoaders();
        QuestV2Runtime.setDurableDirectoryForGameTesting(server, durable);
        QuestV2Runtime.installForGameTesting(server, runtime);
        QuestV2Runtime.setChannelSupportForGameTesting(server, player, true);

        QuestEventHandlers.onQuestV2Login(new PlayerEvent.PlayerLoggedInEvent(serverPlayer));
        assertTrue(runtime.hasLoginSession(player), "normal login on a running server is unchanged");
        QuestEventHandlers.onQuestV2Logout(new PlayerEvent.PlayerLoggedOutEvent(serverPlayer));
        assertFalse(runtime.hasLoginSession(player), "normal logout clears the running session");
        assertSame(runtime, loaders.get(server), "normal logout on a running server keeps the runtime");

        QuestEventHandlers.onQuestV2ServerStopping(new ServerStoppingEvent(server));
        assertSame(runtime, loaders.get(server), "stopping marks the runtime but final cleanup waits for stopped");
        assertTrue(runtimeSet("STOPPING").contains(server));

        QuestEventHandlers.onQuestV2Logout(new PlayerEvent.PlayerLoggedOutEvent(serverPlayer));
        assertSame(runtime, loaders.get(server), "shutdown logout must not recreate or replace the runtime");

        Method stopped = QuestEventHandlers.class.getMethod("onQuestV2ServerStopped", ServerStoppedEvent.class);
        stopped.invoke(null, new ServerStoppedEvent(server));
        synchronized (QuestV2Runtime.class) {
            assertFalse(loaders.containsKey(server), "the WeakHashMap must hold no stopped-server entry");
            assertFalse(runtimeSet("FAILED_CLOSED").contains(server));
            assertFalse(runtimeSet("STOPPING").contains(server));
            assertFalse(runtimeMap("TEST_CHANNELS").containsKey(server));
            assertFalse(runtimeMap("TEST_DURABLE_DIRECTORIES").containsKey(server));
        }

        QuestV2Loader restarted = loader(durable);
        assertEquals(replayIdentity, restarted.queue().all().getFirst().replayIdentity());
        assertArrayEquals(queued.body(), restarted.queue().all().getFirst().body());
        assertTrue(restarted.isV2Player(player));
        assertTrue(new QuestV2NoticeStore(durable.resolve("notices")).delivered(player, run));
    }

    @Test
    void everyLoadedDurableStoreRetainsItsPlayersInTheV2Cohort() throws Exception {
        Path durable = temp.resolve("all-durable-stores");
        UUID queued = UUID.randomUUID(); UUID followedUp = UUID.randomUUID();
        UUID noticed = UUID.randomUUID(); UUID activated = UUID.randomUUID();
        UUID replayIdentity = UUID.randomUUID();
        new QuestV2QueueStore(durable.resolve("queue")).enqueue(new QuestV2QueueStore.Pending(
                UUID.randomUUID(), queued, QuestV2QueueStore.Kind.COMMAND, replayIdentity,
                commandBody(replayIdentity), 0, 0));
        new QuestV2FollowupStore(durable.resolve("followups")).add(followedUp, UUID.randomUUID());
        new QuestV2NoticeStore(durable.resolve("notices")).markDelivered(noticed, UUID.randomUUID());
        new QuestV2ModeStore(durable.resolve("modes")).activate(activated);

        QuestV2Loader loader = new QuestV2Loader(durable, new QuestV2Client(), emptySink(),
                java.time.Clock.systemUTC(), (pending, status, reason) -> {}, Set.of(),
                QuestV2Feature.ServerState.SUSPENDED);
        assertEquals(Set.of(queued, followedUp, noticed, activated), loader.durablePlayers());
        for (UUID player : loader.durablePlayers()) {
            assertEquals(QuestV2Feature.Cohort.RETAINED, loader.cohort(player));
        }
    }

    @Test
    void genuinelyAbsentRuntimeStaysNeverEnabledAndCreatesNothing() throws Exception {
        MinecraftServer server = fakeServer();
        Path durable = temp.resolve("never-enabled");
        ServerAuthRegistry.clear(server);
        QuestV2Runtime.setDurableDirectoryForGameTesting(server, durable);
        try {
            assertNull(QuestV2Runtime.get(server));
            assertFalse(runtimeSet("FAILED_CLOSED").contains(server));
            assertFalse(Files.exists(durable));
        } finally {
            QuestV2Runtime.remove(server);
            ServerAuthRegistry.clear(server);
        }
    }

    @Test
    void whitespaceOnlyModeStoreFailsClosedAndSameServerRecoversAfterBothSupportedRepairs() throws Exception {
        MinecraftServer server = fakeServer();
        Path durable = temp.resolve("whitespace-runtime");
        Path modes = durable.resolve("modes");
        Files.createDirectories(modes);
        Path players = modes.resolve("players.log");
        byte[] malformed = "   \n  \n".getBytes(StandardCharsets.UTF_8);
        Files.write(players, malformed);
        UUID playerUuid = UUID.randomUUID();
        FakeServerPlayer player = (FakeServerPlayer) fakePlayer(server, playerUuid);
        ServerAuthRegistry.clear(server);
        QuestV2Runtime.setDurableDirectoryForGameTesting(server, durable);
        try {
            assertNull(QuestV2Runtime.get(server));
            assertTrue(runtimeSet("FAILED_CLOSED").contains(server));
            assertTrue(QuestV2Runtime.refuseLegacyAction(player));
            assertTrue(QuestV2Runtime.routeInteract(player, UUID.randomUUID()));
            assertTrue(player.fakeMessages.contains("Quests are unavailable right now."));
            assertArrayEquals(malformed, Files.readAllBytes(players));

            Files.delete(players);
            assertNull(QuestV2Runtime.get(server), "deletion restores the genuine NEVER_ENABLED case");
            assertFalse(runtimeSet("FAILED_CLOSED").contains(server));
            assertFalse(QuestV2Runtime.refuseLegacyAction(player));
            assertFalse(QuestV2Runtime.routeInteract(player, UUID.randomUUID()));
            assertFalse(Files.exists(players), "the absent read must not recreate the mode store");

            Files.writeString(players, playerUuid + "\n", StandardCharsets.UTF_8);
            QuestV2Loader recovered = QuestV2Runtime.get(server);
            assertNotNull(recovered);
            assertFalse(runtimeSet("FAILED_CLOSED").contains(server));
            assertEquals(QuestV2Feature.Cohort.RETAINED, recovered.cohort(playerUuid));
        } finally {
            QuestV2Runtime.remove(server);
            ServerAuthRegistry.clear(server);
        }
    }

    @Test
    void injectedAttributeAndReadFailuresRefuseListedAndRetainedThenRecoverOnSameServer() throws Exception {
        for (String failureKind : Set.of("attributes", "read")) {
            MinecraftServer server = fakeServer();
            Path durable = temp.resolve("runtime-" + failureKind);
            UUID listed = UUID.randomUUID();
            UUID retained = UUID.randomUUID();
            new QuestV2ModeStore(durable.resolve("modes")).activate(retained);
            byte[] exactModeBytes = Files.readAllBytes(durable.resolve("modes/players.log"));
            ServerAuthRegistry.installForGameTesting(server, ServerCredentials.forGameTesting(
                    java.net.URI.create("http://127.0.0.1:1"), UUID.randomUUID(), "Test", true,
                    Set.of(listed)));
            QuestV2Runtime.setDurableDirectoryForGameTesting(server, durable);
            QuestV2Runtime.setDurablePathOperationsForTesting(server, failingOperations(failureKind));
            ServerPlayer listedPlayer = fakePlayer(server, listed);
            ServerPlayer retainedPlayer = fakePlayer(server, retained);
            try {
                assertNull(QuestV2Runtime.get(server));
                assertTrue(runtimeSet("FAILED_CLOSED").contains(server));
                assertTrue(QuestV2Runtime.refuseLegacyAction(listedPlayer));
                assertTrue(QuestV2Runtime.refuseLegacyAction(retainedPlayer));
                assertTrue(QuestV2Runtime.routeInteract(listedPlayer, UUID.randomUUID()));
                assertTrue(QuestV2Runtime.routeInteract(retainedPlayer, UUID.randomUUID()));
                assertArrayEquals(exactModeBytes, Files.readAllBytes(durable.resolve("modes/players.log")));

                QuestV2Runtime.setDurablePathOperationsForTesting(server, null);
                assertTrue(runtimeSet("FAILED_CLOSED").contains(server),
                        "repairing the seam must not clear the marker before a successful reload");
                QuestV2Loader recovered = QuestV2Runtime.get(server);
                assertNotNull(recovered);
                assertFalse(runtimeSet("FAILED_CLOSED").contains(server));
                assertEquals(QuestV2Feature.Cohort.LISTED, recovered.cohort(listed));
                assertEquals(QuestV2Feature.Cohort.RETAINED, recovered.cohort(retained));
            } finally {
                QuestV2Runtime.remove(server);
                ServerAuthRegistry.clear(server);
            }
        }
    }

    @Test
    void obstructedRootRefusesBothCohortsAndRecoversAfterRepairWithoutChangingObstructionBytes() throws Exception {
        MinecraftServer server = fakeServer();
        Path durable = temp.resolve("obstructed-runtime");
        byte[] sentinel = "root-obstruction".getBytes(StandardCharsets.UTF_8);
        Files.write(durable, sentinel);
        UUID listed = UUID.randomUUID();
        UUID retained = UUID.randomUUID();
        ServerAuthRegistry.installForGameTesting(server, ServerCredentials.forGameTesting(
                java.net.URI.create("http://127.0.0.1:1"), UUID.randomUUID(), "Test", true,
                Set.of(listed)));
        QuestV2Runtime.setDurableDirectoryForGameTesting(server, durable);
        ServerPlayer listedPlayer = fakePlayer(server, listed);
        ServerPlayer retainedPlayer = fakePlayer(server, retained);
        try {
            assertNull(QuestV2Runtime.get(server));
            assertTrue(QuestV2Runtime.refuseLegacyAction(listedPlayer));
            assertTrue(QuestV2Runtime.refuseLegacyAction(retainedPlayer));
            assertTrue(QuestV2Runtime.routeInteract(listedPlayer, UUID.randomUUID()));
            assertTrue(QuestV2Runtime.routeInteract(retainedPlayer, UUID.randomUUID()));
            assertArrayEquals(sentinel, Files.readAllBytes(durable));

            Files.delete(durable);
            new QuestV2ModeStore(durable.resolve("modes")).activate(retained);
            QuestV2Loader recovered = QuestV2Runtime.get(server);
            assertNotNull(recovered);
            assertFalse(runtimeSet("FAILED_CLOSED").contains(server));
            assertEquals(QuestV2Feature.Cohort.LISTED, recovered.cohort(listed));
            assertEquals(QuestV2Feature.Cohort.RETAINED, recovered.cohort(retained));
        } finally {
            QuestV2Runtime.remove(server);
            ServerAuthRegistry.clear(server);
        }
    }

    private static QuestV2DurablePaths.Operations failingOperations(String failureKind) {
        return new QuestV2DurablePaths.Operations() {
            @Override public BasicFileAttributes readAttributes(Path path) throws IOException {
                if (failureKind.equals("attributes")) throw new AccessDeniedException(path.toString());
                return Files.readAttributes(path, BasicFileAttributes.class);
            }
            @Override public java.util.List<String> readAllLines(Path path, Charset charset) throws IOException {
                throw new IOException("injected line read failure");
            }
            @Override public byte[] readAllBytes(Path path) throws IOException {
                throw new IOException("injected byte read failure");
            }
        };
    }

    private static byte[] commandBody(UUID replayIdentity) {
        return ("{\"contract_version\":2,\"run_public_id\":\"30000000-0000-4000-8000-000000000001\"," +
                "\"command_replay_identity\":\"" + replayIdentity + "\",\"request_uuid\":\"" +
                UUID.randomUUID() + "\",\"expected_revision\":0,\"command\":{\"kind\":\"choose\"," +
                "\"choice_key\":\"choice\"}}").getBytes(StandardCharsets.UTF_8);
    }

    private static QuestV2Loader loader(Path durable) throws Exception {
        return new QuestV2Loader(durable, new QuestV2Client(), emptySink());
    }

    private static QuestV2Loader.ClientSink emptySink() {
        return new QuestV2Loader.ClientSink() {
            @Override public void journal(UUID playerUuid, byte[] allowlistedProjection) {}
            @Override public boolean terminalNotice(UUID playerUuid, byte[] fiveFieldNotice) { return false; }
            @Override public void message(UUID playerUuid, String message) {}
        };
    }

    @SuppressWarnings("unchecked")
    private static Map<MinecraftServer, QuestV2Loader> runtimeLoaders() throws Exception {
        return runtimeMap("LOADERS");
    }

    @SuppressWarnings("unchecked")
    private static <V> Map<MinecraftServer, V> runtimeMap(String name) throws Exception {
        Field field = QuestV2Runtime.class.getDeclaredField(name);
        field.setAccessible(true);
        return (Map<MinecraftServer, V>) field.get(null);
    }

    @SuppressWarnings("unchecked")
    private static Set<MinecraftServer> runtimeSet(String name) throws Exception {
        Field field = QuestV2Runtime.class.getDeclaredField(name);
        field.setAccessible(true);
        return (Set<MinecraftServer>) field.get(null);
    }

    private static MinecraftServer fakeServer() throws Exception {
        return (MinecraftServer) unsafe().allocateInstance(DedicatedServer.class);
    }

    private static ServerPlayer fakePlayer(MinecraftServer server, UUID playerUuid) throws Exception {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        Unsafe unsafe = unsafe();
        FakeServerPlayer player = (FakeServerPlayer) unsafe.allocateInstance(FakeServerPlayer.class);
        putObject(unsafe, FakeServerPlayer.class.getDeclaredField("fakeServer"), player, server);
        putObject(unsafe, FakeServerPlayer.class.getDeclaredField("fakeUuid"), player, playerUuid);
        putObject(unsafe, FakeServerPlayer.class.getDeclaredField("fakeMessages"), player, new ArrayList<String>());
        return player;
    }

    private static final class FakeServerPlayer extends ServerPlayer {
        private MinecraftServer fakeServer;
        private UUID fakeUuid;
        private List<String> fakeMessages;

        private FakeServerPlayer() { super(null, null, null, null); }

        @Override public MinecraftServer getServer() { return fakeServer; }
        @Override public UUID getUUID() { return fakeUuid; }
        @Override public void sendSystemMessage(Component message) { fakeMessages.add(message.getString()); }
    }

    private static void putObject(Unsafe unsafe, Field field, Object target, Object value) {
        unsafe.putObject(target, unsafe.objectFieldOffset(field), value);
    }

    private static Unsafe unsafe() throws Exception {
        Field field = Unsafe.class.getDeclaredField("theUnsafe");
        field.setAccessible(true);
        return (Unsafe) field.get(null);
    }
}
