package com.seggellion.britannia_mod.quest.authority;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class QuestAuthorityLifecycleTest {
    @Test
    void productionReloadAndStopAcknowledgementBoundsRemainTenSeconds() {
        assertEquals(10L, QuestAuthorityAttestationService.RELOAD_FENCE_TIMEOUT_SECONDS);
        assertEquals(10L, QuestAuthorityAttestationEvents.STOP_ACK_TIMEOUT_SECONDS);
    }

    @Test
    void replacementEpochClearsEveryReloadLifecycleFlag() {
        var reload = new QuestAuthorityAttestationService.ReloadLifecycle();
        reload.deferred = true;
        reload.fenceFailurePending = true;
        reload.resumeAfterFailure = true;
        reload.permit = true;
        reload.authorized = true;
        reload.captureAfterAcknowledgement = true;

        reload.resetForReplacementSession();

        assertFalse(reload.deferred);
        assertFalse(reload.fenceFailurePending);
        assertFalse(reload.resumeAfterFailure);
        assertFalse(reload.permit);
        assertFalse(reload.authorized);
        assertFalse(reload.captureAfterAcknowledgement);
    }
}
