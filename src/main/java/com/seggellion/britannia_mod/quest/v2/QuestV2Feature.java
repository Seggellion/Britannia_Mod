package com.seggellion.britannia_mod.quest.v2;

import com.seggellion.britannia_mod.server.auth.ServerAuthRegistry;
import net.minecraft.server.MinecraftServer;

/** The v2 transport exists only when canonical server credentials contain its required server id. */
public final class QuestV2Feature {
    private QuestV2Feature() {}

    public static boolean enabled(MinecraftServer server) {
        return server != null && ServerAuthRegistry.credentials(server)
                .flatMap(credentials -> credentials.minecraftServerKey())
                .isPresent();
    }
}
