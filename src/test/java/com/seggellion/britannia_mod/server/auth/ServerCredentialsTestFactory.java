package com.seggellion.britannia_mod.server.auth;

import java.net.URI;
import java.util.UUID;
import java.util.Set;

/** Test-only construction at the credential package boundary. */
public final class ServerCredentialsTestFactory {
    private ServerCredentialsTestFactory() {}

    public static ServerCredentials create(URI origin, UUID serverKey) {
        return create(origin, serverKey, false, Set.of());
    }

    /** A distinct shard identity and secret, for tests that run two shards side by side. */
    public static ServerCredentials create(URI origin, UUID serverKey, String shardName, String shardSecret) {
        return new ServerCredentials(
            shardName, shardSecret, origin, ServerCredentials.Source.SERVER_FILE, false, false,
            serverKey == null ? null : serverKey.toString(), false, Set.of()
        );
    }

    public static ServerCredentials create(URI origin, UUID serverKey, boolean questV2Enabled,
                                           Set<UUID> questV2Players) {
        return create(origin, serverKey, questV2Enabled, questV2Players, false);
    }

    public static ServerCredentials create(URI origin, UUID serverKey, boolean questV2Enabled,
                                           Set<UUID> questV2Players, boolean questV1Retired) {
        return new ServerCredentials(
            "Britannia", "test-only-secret-sentinel", origin,
            ServerCredentials.Source.SERVER_FILE, false, false,
            serverKey == null ? null : serverKey.toString(), questV2Enabled, questV2Players,
            questV1Retired
        );
    }
}
