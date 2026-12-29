package com.seggellion.britannia_mod.quest.v2;

import com.seggellion.britannia_mod.server.auth.ServerAuthRegistry;
import com.seggellion.britannia_mod.server.auth.ServerCredentials;
import net.minecraft.server.MinecraftServer;

import java.util.Set;
import java.util.UUID;

/** The v2 transport exists only when canonical server credentials contain its required server id. */
public final class QuestV2Feature {
    public enum ServerState { NEVER_ENABLED, ENABLED, SUSPENDED }
    public enum Cohort { RETIRED, LISTED, RETAINED, LEGACY }
    private QuestV2Feature() {}

    public static boolean enabled(MinecraftServer server) {
        return state(server, Set.of()) == ServerState.ENABLED;
    }

    public static ServerState state(MinecraftServer server, Set<UUID> retained) {
        return server == null ? ServerState.NEVER_ENABLED : ServerAuthRegistry.credentials(server)
                .map(credentials -> state(credentials, retained)).orElse(ServerState.NEVER_ENABLED);
    }

    public static ServerState state(ServerCredentials credentials, Set<UUID> retained) {
        boolean anyCohort = !credentials.questV2Players().isEmpty() || !retained.isEmpty();
        if (!credentials.questV2Enabled() && !credentials.questV1Retired()) {
            return anyCohort ? ServerState.SUSPENDED : ServerState.NEVER_ENABLED;
        }
        return credentials.minecraftServerKey().isPresent() ? ServerState.ENABLED : ServerState.SUSPENDED;
    }

    public static Cohort cohort(UUID player, ServerCredentials credentials, Set<UUID> retained) {
        if (credentials.questV1Retired()) return Cohort.RETIRED;
        if (credentials.questV2Players().contains(player)) return Cohort.LISTED;
        return retained.contains(player) ? Cohort.RETAINED : Cohort.LEGACY;
    }

    public static boolean legacyRetired(MinecraftServer server) {
        return server != null && ServerAuthRegistry.credentials(server)
                .map(ServerCredentials::questV1Retired).orElse(false);
    }
}
