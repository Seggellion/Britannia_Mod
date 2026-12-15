package com.seggellion.britannia_mod.quest.v2;

import com.mojang.logging.LogUtils;
import com.seggellion.britannia_mod.entity.QuestGiverEntity;
import com.seggellion.britannia_mod.network.payload.ClientboundQuestV2Payload;
import com.seggellion.britannia_mod.network.payload.QuestV2HelloPayload;
import com.seggellion.britannia_mod.network.payload.ServerboundQuestV2AcceptPayload;
import com.seggellion.britannia_mod.network.payload.ServerboundQuestV2ChoosePayload;
import com.seggellion.britannia_mod.network.payload.ServerboundQuestV2AbandonPayload;
import com.seggellion.britannia_mod.network.payload.ServerboundQuestV2NoticeAckPayload;
import com.seggellion.britannia_mod.server.auth.ServerAuthRegistry;
import com.seggellion.britannia_mod.server.auth.ServerCredentials;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.network.PacketDistributor;
import org.slf4j.Logger;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Clock;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;

/** Resolves the D-0119 state before creating files or routing a player to either quest version. */
public final class QuestV2Runtime {
    public enum GameplayEvent {
        KILL, PICKUP, DESTROY, LOCATION, FARMING_ACTION, ESCORT_ARRIVAL, HAND_IN, QUEST_GIVER_INTERACTION
    }
    public enum Executor { V2, LEGACY, NONE }
    @FunctionalInterface
    public interface GameplayObserver {
        void observe(ServerPlayer player, GameplayEvent event);
    }
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Map<MinecraftServer, QuestV2Loader> LOADERS = new WeakHashMap<>();
    private static final Set<MinecraftServer> EMPTY_DURABLE_COHORT =
            java.util.Collections.newSetFromMap(new WeakHashMap<>());
    private static final Set<MinecraftServer> FAILED_CLOSED = java.util.Collections.newSetFromMap(new WeakHashMap<>());
    private static final Set<MinecraftServer> STOPPING = java.util.Collections.newSetFromMap(new WeakHashMap<>());
    private static final Map<MinecraftServer, Map<UUID, Boolean>> TEST_CHANNELS = new WeakHashMap<>();
    private static final Map<MinecraftServer, Path> TEST_DURABLE_DIRECTORIES = new WeakHashMap<>();
    private static final Map<MinecraftServer, QuestV2DurablePaths.Operations> TEST_PATH_OPERATIONS =
            new WeakHashMap<>();
    private static volatile GameplayObserver gameplayObserverForTesting;
    private QuestV2Runtime() {}

    public static synchronized QuestV2Loader get(MinecraftServer server) {
        if (server == null) return null;
        QuestV2Loader existing = LOADERS.get(server);
        if (existing != null) return existing;
        if (STOPPING.contains(server)) return null;
        ServerCredentials credentials = ServerAuthRegistry.credentials(server).orElse(null);
        Path durable = durableDirectory(server);
        // Load and validate every durable store before deciding that this server was never enabled.
        // The tentative state controls writability only; it is SUSPENDED for a disabled server, so
        // validation cannot create or rewrite files while discovering its durable cohort.
        QuestV2Feature.ServerState tentative = credentials == null
                ? QuestV2Feature.ServerState.SUSPENDED : QuestV2Feature.state(credentials, Set.of());
        if (tentative == QuestV2Feature.ServerState.NEVER_ENABLED) {
            tentative = QuestV2Feature.ServerState.SUSPENDED;
        }
        try {
            QuestV2Loader created = new QuestV2Loader(durable, new QuestV2Client(), new PacketSink(server),
                    Clock.systemUTC(), QuestV2Loader::logRemovalForRuntime,
                    credentials == null ? Set.of() : credentials.questV2Players(), tentative,
                    credentials != null && credentials.questV1Retired(),
                    TEST_PATH_OPERATIONS.getOrDefault(server, QuestV2DurablePaths.realOperations()));
            Set<UUID> retained = created.durablePlayers();
            if (credentials == null && retained.isEmpty()) {
                EMPTY_DURABLE_COHORT.add(server);
                String unavailable = ServerAuthRegistry.unavailableReason(server);
                if ("credentials_invalid".equals(unavailable) || "integrated_server_disabled".equals(unavailable)) {
                    FAILED_CLOSED.add(server);
                } else {
                    FAILED_CLOSED.remove(server);
                }
                return null;
            }
            QuestV2Feature.ServerState state = credentials == null
                    ? QuestV2Feature.ServerState.SUSPENDED : QuestV2Feature.state(credentials, retained);
            if (state == QuestV2Feature.ServerState.NEVER_ENABLED) {
                EMPTY_DURABLE_COHORT.add(server);
                FAILED_CLOSED.remove(server);
                return null;
            }
            LOADERS.put(server, created);
            EMPTY_DURABLE_COHORT.remove(server);
            FAILED_CLOSED.remove(server);
            return created;
        } catch (IOException | RuntimeException failure) {
            FAILED_CLOSED.add(server);
            LOGGER.error("Quest v2 durable store unavailable; routing fails closed", failure);
            return null;
        }
    }

    /** True only when this player may still execute or replay QuestV1 work. */
    public static boolean legacyGameplayAllowed(ServerPlayer player) {
        return player != null && legacyRequestAllowed(player.getServer(), player.getUUID());
    }

    /** Single-executor decision shared by the gameplay observers and their GameTest matrix. */
    public static Executor executor(ServerPlayer player, GameplayEvent event) {
        if (player == null || event == null || player.getServer() == null) return Executor.NONE;
        MinecraftServer server = player.getServer();
        UUID playerUuid = player.getUUID();
        if (legacyRequestAllowed(server, playerUuid)) return Executor.LEGACY;
        QuestV2Loader loader = find(server);
        if (loader != null && loader.cohort(playerUuid) != QuestV2Feature.Cohort.LEGACY) {
            return Executor.V2;
        }
        ServerCredentials credentials = ServerAuthRegistry.credentials(server).orElse(null);
        return credentials != null && (credentials.questV1Retired()
                || credentials.questV2Players().contains(playerUuid)) ? Executor.V2 : Executor.NONE;
    }

    public static boolean legacyOwns(ServerPlayer player, GameplayEvent event) {
        return executor(player, event) == Executor.LEGACY;
    }

    /**
     * Dispatch boundary used by every shared gameplay observer. A V2 event crosses this boundary
     * exactly once. The observer families that have no correlated V2 write in the released
     * contract refresh the authoritative V2 projection here; farming, hand-in and giver events
     * continue into their existing event-specific V2 handlers. Legacy code may run only when this
     * method returns {@link Executor#LEGACY}.
     */
    public static Executor dispatch(ServerPlayer player, GameplayEvent event) {
        Executor owner = executor(player, event);
        if (owner == Executor.V2) {
            LOGGER.debug("event=quest_v2_gameplay_dispatched player_uuid={} gameplay_event={}",
                    player.getStringUUID(), event);
            if (refreshesV2Progress(event)) {
                QuestV2Loader loader = get(player.getServer());
                if (loader != null) {
                    loader.refresh(player.getServer(), player.getUUID()).whenComplete((refreshed, failure) -> {
                        if (failure != null) {
                            LOGGER.warn("event=quest_v2_gameplay_refresh_failed player_uuid={} gameplay_event={}",
                                    player.getStringUUID(), event, failure);
                        } else {
                            LOGGER.debug("event=quest_v2_gameplay_refresh_completed player_uuid={} "
                                            + "gameplay_event={} refreshed={}",
                                    player.getStringUUID(), event, refreshed);
                        }
                    });
                }
            }
            GameplayObserver observer = gameplayObserverForTesting;
            if (observer != null) observer.observe(player, event);
        }
        return owner;
    }

    private static boolean refreshesV2Progress(GameplayEvent event) {
        return switch (event) {
            case KILL, PICKUP, DESTROY, LOCATION, ESCORT_ARRIVAL -> true;
            case FARMING_ACTION, HAND_IN, QUEST_GIVER_INTERACTION -> false;
        };
    }

    /** True only when this player may still send a QuestV1 request. */
    public static boolean legacyRequestAllowed(MinecraftServer server, UUID playerUuid) {
        if (server == null || playerUuid == null) return false;
        QuestV2Loader loader = find(server);
        ServerCredentials credentials = ServerAuthRegistry.credentials(server).orElse(null);
        synchronized (QuestV2Runtime.class) {
            if (credentials != null && credentials.questV1Retired()) return false;
            if (FAILED_CLOSED.contains(server)) return false;
            if (loader != null) return loader.cohort(playerUuid) == QuestV2Feature.Cohort.LEGACY;
            if (EMPTY_DURABLE_COHORT.contains(server)) {
                return credentials == null || !credentials.questV2Players().contains(playerUuid);
            }
        }
        loader = get(server);
        synchronized (QuestV2Runtime.class) {
            credentials = ServerAuthRegistry.credentials(server).orElse(null);
            if (credentials != null && credentials.questV1Retired()) return false;
            if (FAILED_CLOSED.contains(server)) return false;
            if (loader != null) return loader.cohort(playerUuid) == QuestV2Feature.Cohort.LEGACY;
            return credentials == null || !credentials.questV2Players().contains(playerUuid);
        }
    }

    /** Refuses a legacy action for every known v2 cohort and for an unreadable durable runtime. */
    public static boolean refuseLegacyAction(ServerPlayer player) {
        MinecraftServer server = player.getServer();
        boolean refused = !legacyRequestAllowed(server, player.getUUID());
        if (refused) player.sendSystemMessage(Component.literal("This character uses the new quest system."));
        return refused;
    }

    public static boolean routeInteract(ServerPlayer player, UUID giverUuid) {
        MinecraftServer server = player.getServer();
        Executor owner = dispatch(player, GameplayEvent.QUEST_GIVER_INTERACTION);
        if (owner == Executor.LEGACY) return false;
        QuestV2Loader loader = get(server);
        if (loader == null) {
            ServerCredentials credentials = ServerAuthRegistry.credentials(server).orElse(null);
            if (FAILED_CLOSED.contains(server)
                    || credentials != null && (credentials.questV1Retired()
                    || credentials.questV2Players().contains(player.getUUID()))) {
                player.sendSystemMessage(Component.literal("Quests are unavailable right now."));
                return true;
            }
            return false;
        }
        Entity entity = player.serverLevel().getEntity(giverUuid);
        UUID giverPublicId = entity instanceof QuestGiverEntity giver ? giver.getWorldNpcPublicId() : null;
        return loader.interact(server, player.getUUID(), giverPublicId,
                () -> giverPublicId != null && validGiver(player, giverUuid, giverPublicId));
    }

    private static boolean validGiver(ServerPlayer player, UUID giverUuid, UUID giverPublicId) {
        Entity entity = player.serverLevel().getEntity(giverUuid);
        return entity instanceof QuestGiverEntity giver && entity.isAlive()
                && entity.getUUID().equals(giverUuid) && player.distanceToSqr(entity) <= 64.0D
                && giverPublicId.equals(giver.getWorldNpcPublicId());
    }

    public static void login(ServerPlayer player) {
        QuestV2Loader loader = get(player.getServer());
        if (loader == null || loader.cohort(player.getUUID()) == QuestV2Feature.Cohort.LEGACY) return;
        Boolean testChannels;
        synchronized (QuestV2Runtime.class) {
            testChannels = TEST_CHANNELS.getOrDefault(player.getServer(), Map.of()).get(player.getUUID());
        }
        boolean channels = testChannels != null ? testChannels : player.connection != null
                && player.connection.hasChannel(ClientboundQuestV2Payload.TYPE)
                && player.connection.hasChannel(ServerboundQuestV2ChoosePayload.TYPE)
                && player.connection.hasChannel(ServerboundQuestV2AbandonPayload.TYPE)
                && player.connection.hasChannel(ServerboundQuestV2NoticeAckPayload.TYPE)
                && player.connection.hasChannel(ServerboundQuestV2AcceptPayload.TYPE)
                && player.connection.hasChannel(QuestV2HelloPayload.TYPE);
        loader.login(player.getServer(), player.getUUID(), channels);
    }

    public static void logout(ServerPlayer player) {
        QuestV2Loader loader = find(player.getServer());
        if (loader != null) loader.logout(player.getUUID());
    }

    /** Returns only an already-created runtime; event paths use this once shutdown has begun. */
    public static synchronized QuestV2Loader find(MinecraftServer server) {
        return server == null ? null : LOADERS.get(server);
    }

    public static synchronized void stopping(MinecraftServer server) {
        if (server != null) STOPPING.add(server);
    }

    public static synchronized void installForGameTesting(MinecraftServer server, QuestV2Loader loader) {
        LOADERS.put(server, loader); EMPTY_DURABLE_COHORT.remove(server);
        FAILED_CLOSED.remove(server); STOPPING.remove(server);
    }

    public static void installGameplayObserverForTesting(GameplayObserver observer) {
        gameplayObserverForTesting = observer;
    }

    public static void resetGameplayObserverForTesting() {
        gameplayObserverForTesting = null;
    }

    public static synchronized void setChannelSupportForGameTesting(MinecraftServer server, UUID player,
                                                                    boolean supported) {
        TEST_CHANNELS.computeIfAbsent(server, ignored -> new java.util.HashMap<>()).put(player, supported);
    }

    public static synchronized void setDurableDirectoryForGameTesting(MinecraftServer server, Path directory) {
        LOADERS.remove(server); EMPTY_DURABLE_COHORT.remove(server);
        FAILED_CLOSED.remove(server); STOPPING.remove(server); TEST_CHANNELS.remove(server);
        TEST_DURABLE_DIRECTORIES.put(server, directory);
    }

    static synchronized void setDurablePathOperationsForTesting(
            MinecraftServer server, QuestV2DurablePaths.Operations operations) {
        LOADERS.remove(server);
        EMPTY_DURABLE_COHORT.remove(server);
        if (operations == null) TEST_PATH_OPERATIONS.remove(server);
        else TEST_PATH_OPERATIONS.put(server, operations);
    }

    public static synchronized void remove(MinecraftServer server) {
        LOADERS.remove(server); EMPTY_DURABLE_COHORT.remove(server);
        FAILED_CLOSED.remove(server); STOPPING.remove(server); TEST_CHANNELS.remove(server);
        TEST_DURABLE_DIRECTORIES.remove(server);
        TEST_PATH_OPERATIONS.remove(server);
    }

    private static synchronized Path durableDirectory(MinecraftServer server) {
        Path testing = TEST_DURABLE_DIRECTORIES.get(server);
        return testing != null ? testing
                : server.getWorldPath(LevelResource.ROOT).resolve("data").resolve("britannia-quest-v2");
    }

    private record PacketSink(MinecraftServer server) implements QuestV2Loader.ClientSink {
        @Override public void hello(UUID playerUuid, int protocol) {
            ServerPlayer player = connected(playerUuid);
            if (player != null) PacketDistributor.sendToPlayer(player, new QuestV2HelloPayload(protocol));
        }
        @Override public void mode(UUID playerUuid, boolean suspended) {
            ServerPlayer player = connected(playerUuid);
            if (player != null) PacketDistributor.sendToPlayer(player, ClientboundQuestV2Payload.mode(suspended
                    ? ClientboundQuestV2Payload.ModeState.SUSPENDED : ClientboundQuestV2Payload.ModeState.V2));
        }
        @Override public void v2Mode(UUID playerUuid) { mode(playerUuid, false); }
        @Override public void offers(UUID playerUuid, UUID token, java.util.List<QuestV2Loader.Offer> offers) {
            send(playerUuid, ClientboundQuestV2Payload.Kind.OFFERS,
                    QuestV2Protocol.clientOffers(token, offers));
        }
        @Override public void journal(UUID playerUuid, byte[] json) {
            send(playerUuid, ClientboundQuestV2Payload.Kind.JOURNAL, json);
        }
        @Override public boolean terminalNotice(UUID playerUuid, byte[] json) {
            send(playerUuid, ClientboundQuestV2Payload.Kind.TERMINAL_NOTICE, json); return false;
        }
        @Override public void message(UUID playerUuid, String message) {
            ServerPlayer player = connected(playerUuid);
            if (player != null) player.sendSystemMessage(Component.literal(message));
        }
        private void send(UUID playerUuid, ClientboundQuestV2Payload.Kind kind, byte[] json) {
            ServerPlayer player = connected(playerUuid);
            if (player == null) return;
            for (ClientboundQuestV2Payload frame : ClientboundQuestV2Payload.fragments(kind, json)) {
                PacketDistributor.sendToPlayer(player, frame);
            }
        }
        private ServerPlayer connected(UUID playerUuid) {
            ServerPlayer player = server.getPlayerList().getPlayer(playerUuid);
            return player == null || player.connection == null || player.hasDisconnected() ? null : player;
        }
    }
}
