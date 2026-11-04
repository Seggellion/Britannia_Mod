package com.seggellion.britannia_mod.quest.authority;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class QuestAuthorityLifecycleTest {
    @Test
    void productionReloadAndStopAcknowledgementBoundsRemainTenSeconds() {
        assertEquals(10L, QuestAuthorityAttestationService.RELOAD_FENCE_TIMEOUT_SECONDS);
        assertEquals(10L, QuestAuthorityAttestationEvents.STOP_ACK_TIMEOUT_SECONDS);
    }
}
