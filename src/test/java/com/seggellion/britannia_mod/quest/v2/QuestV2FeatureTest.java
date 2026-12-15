package com.seggellion.britannia_mod.quest.v2;

import com.seggellion.britannia_mod.server.auth.ServerCredentials;
import com.seggellion.britannia_mod.server.auth.ServerCredentialsTestFactory;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

class QuestV2FeatureTest {
    private static final UUID SERVER = UUID.fromString("10000000-0000-4000-8000-000000000001");
    private static final UUID LISTED = UUID.fromString("10000000-0000-4000-8000-000000000002");
    private static final UUID RETAINED = UUID.fromString("10000000-0000-4000-8000-000000000003");

    @Test
    void serverStateRequiresTheFileFlagAndDistinguishesNeverEnabledFromSuspended() {
        assertEquals(QuestV2Feature.ServerState.NEVER_ENABLED, QuestV2Feature.state(credentials(false, Set.of()), Set.of()));
        assertEquals(QuestV2Feature.ServerState.SUSPENDED, QuestV2Feature.state(credentials(false, Set.of(LISTED)), Set.of()));
        assertEquals(QuestV2Feature.ServerState.SUSPENDED, QuestV2Feature.state(credentials(false, Set.of()), Set.of(RETAINED)));
        assertEquals(QuestV2Feature.ServerState.ENABLED, QuestV2Feature.state(credentials(true, Set.of()), Set.of()));
        ServerCredentials missingKey = ServerCredentialsTestFactory.create(URI.create("http://127.0.0.1:3000"),
                null, true, Set.of(LISTED));
        assertEquals(QuestV2Feature.ServerState.SUSPENDED, QuestV2Feature.state(missingKey, Set.of()));
    }

    @Test
    void cohortsAreListedRetainedAndLegacyWithoutFallback() {
        ServerCredentials configured = credentials(true, Set.of(LISTED));
        assertEquals(QuestV2Feature.Cohort.LISTED, QuestV2Feature.cohort(LISTED, configured, Set.of(RETAINED)));
        assertEquals(QuestV2Feature.Cohort.RETAINED, QuestV2Feature.cohort(RETAINED, configured, Set.of(RETAINED)));
        assertEquals(QuestV2Feature.Cohort.LEGACY, QuestV2Feature.cohort(UUID.randomUUID(), configured, Set.of(RETAINED)));
    }

    @Test
    void retirementEnablesV2ForEveryPlayerWithoutAList() {
        ServerCredentials retired = ServerCredentialsTestFactory.create(
                URI.create("http://127.0.0.1:3000"), SERVER, false, Set.of(), true);
        assertEquals(QuestV2Feature.ServerState.ENABLED, QuestV2Feature.state(retired, Set.of()));
        assertEquals(QuestV2Feature.Cohort.RETIRED,
                QuestV2Feature.cohort(UUID.randomUUID(), retired, Set.of()));

        ServerCredentials missingKey = ServerCredentialsTestFactory.create(
                URI.create("http://127.0.0.1:3000"), null, false, Set.of(), true);
        assertEquals(QuestV2Feature.ServerState.SUSPENDED, QuestV2Feature.state(missingKey, Set.of()));
        assertEquals(QuestV2Feature.Cohort.RETIRED,
                QuestV2Feature.cohort(UUID.randomUUID(), missingKey, Set.of()));
    }

    private static ServerCredentials credentials(boolean enabled, Set<UUID> listed) {
        return ServerCredentialsTestFactory.create(URI.create("http://127.0.0.1:3000"), SERVER, enabled, listed);
    }
}
