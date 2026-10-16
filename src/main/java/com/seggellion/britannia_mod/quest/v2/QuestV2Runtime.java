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
import java.nio.charset.StandardCharsets;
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
        @Override public void journal(UUID playerUuid, byte[] json) {
            send(playerUuid, ClientboundQuestV2Payload.Kind.JOURNAL, json);
        }
        @Override public boolean terminalNotice(UUID playerUuid, byte[] json) {
            return send(playerUuid, ClientboundQuestV2Payload.Kind.TERMINAL_NOTICE, json);
        }
        @Override public void message(UUID playerUuid, String message) {
            ServerPlayer player = server.getPlayerList().getPlayer(playerUuid);
            if (player != null) player.sendSystemMessage(Component.literal(message));
        }
        private boolean send(UUID playerUuid, ClientboundQuestV2Payload.Kind kind, byte[] json) {
            ServerPlayer player = server.getPlayerList().getPlayer(playerUuid);
            if (player == null || player.connection == null || player.hasDisconnected()) return false;
            PacketDistributor.sendToPlayer(player,
                    new ClientboundQuestV2Payload(kind, new String(json, StandardCharsets.UTF_8)));
            return true;
        }
    }
}
