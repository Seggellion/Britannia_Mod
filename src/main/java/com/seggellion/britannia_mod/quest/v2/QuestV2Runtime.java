package com.seggellion.britannia_mod.quest.v2;

import com.mojang.logging.LogUtils;
import com.seggellion.britannia_mod.network.payload.ClientboundQuestV2Payload;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.network.PacketDistributor;
import org.slf4j.Logger;

import java.io.IOException;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

/** Per-server lifecycle holder; it is inert unless canonical credentials contain the v2 server identity. */
public final class QuestV2Runtime {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Map<MinecraftServer, QuestV2Loader> LOADERS = new WeakHashMap<>();
    private QuestV2Runtime() {}

    public static synchronized QuestV2Loader get(MinecraftServer server) {
        if (!QuestV2Feature.enabled(server)) return null;
        QuestV2Loader existing = LOADERS.get(server);
        if (existing != null) return existing;
        try {
            QuestV2Loader created = new QuestV2Loader(
                    server.getWorldPath(LevelResource.ROOT).resolve("data").resolve("britannia-quest-v2"),
                    new QuestV2Client(), new PacketSink(server));
            LOADERS.put(server, created); return created;
        } catch (IOException failure) {
            LOGGER.error("Quest v2 disabled: durable store unavailable", failure); return null;
        }
    }

    public static synchronized void remove(MinecraftServer server) { LOADERS.remove(server); }

    private record PacketSink(MinecraftServer server) implements QuestV2Loader.ClientSink {
        @Override public void v2Mode(UUID playerUuid) {
            ServerPlayer player = connected(playerUuid);
            if (player != null) PacketDistributor.sendToPlayer(player, ClientboundQuestV2Payload.mode());
        }
        @Override public void journal(UUID playerUuid, byte[] json) {
            send(playerUuid, ClientboundQuestV2Payload.Kind.JOURNAL, json);
        }
        @Override public boolean terminalNotice(UUID playerUuid, byte[] json) {
            send(playerUuid, ClientboundQuestV2Payload.Kind.TERMINAL_NOTICE, json);
            return false;
        }
        @Override public void message(UUID playerUuid, String message) {
            ServerPlayer player = server.getPlayerList().getPlayer(playerUuid);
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
