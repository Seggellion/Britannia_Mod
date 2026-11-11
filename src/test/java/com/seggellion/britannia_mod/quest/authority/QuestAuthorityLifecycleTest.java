package com.seggellion.britannia_mod.quest.authority;

import net.neoforged.bus.api.BusBuilder;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class QuestAuthorityLifecycleTest {
    @Test
    void productionReloadAndStopAcknowledgementBoundsRemainTenSeconds() {
        assertEquals(10L, QuestAuthorityAttestationService.RELOAD_FENCE_TIMEOUT_SECONDS);
        assertEquals(10L, QuestAuthorityAttestationEvents.STOP_ACK_TIMEOUT_SECONDS);
    }

    @Test
    void onlyTheExactRailsUnpublishedResponseOmitsTheManifest() {
        byte[] exact = "{\"error\":\"location_manifest_unpublished\"}".getBytes(StandardCharsets.US_ASCII);
        assertTrue(QuestAuthorityAttestationService.isLocationManifestUnpublished(
                new QuestAuthorityAttestationClient.Response(404, exact, null)));
        assertFalse(QuestAuthorityAttestationService.isLocationManifestUnpublished(
                new QuestAuthorityAttestationClient.Response(404,
                        "{\"error\":\"other\"}".getBytes(StandardCharsets.US_ASCII), null)));
        assertFalse(QuestAuthorityAttestationService.isLocationManifestUnpublished(
                new QuestAuthorityAttestationClient.Response(404,
                        "{\"error\":\"location_manifest_unpublished\"}\n".getBytes(StandardCharsets.US_ASCII), null)));
        assertFalse(QuestAuthorityAttestationService.isLocationManifestUnpublished(
                new QuestAuthorityAttestationClient.Response(500, exact, null)));
        assertFalse(QuestAuthorityAttestationService.isLocationManifestUnpublished(
                new QuestAuthorityAttestationClient.Response(404, exact, "transport_error")));
    }

    @Test
    void stoppingAttestationIsSubscribedAheadOfTheTransportAndCredentialTeardown() throws Exception {
        SubscribeEvent subscription = QuestAuthorityAttestationEvents.class
                .getMethod("onServerStopping", ServerStoppingEvent.class).getAnnotation(SubscribeEvent.class);
        assertEquals(EventPriority.HIGHEST, subscription.priority());
        // BritanniaMod stops the heartbeat, shuts the shared HTTP executor down and clears the credentials in a
        // listener registered at the default NORMAL priority.
        Path source = Path.of("").toAbsolutePath();
        while (source != null && !Files.exists(source.resolve("src/main/java/com/seggellion/britannia_mod/BritanniaMod.java"))) {
            source = source.getParent();
        }
        assertTrue(source != null, "project root with BritanniaMod.java not found above the test working directory");
        String mod = Files.readString(source.resolve("src/main/java/com/seggellion/britannia_mod/BritanniaMod.java"));
        assertTrue(mod.contains("NeoForge.EVENT_BUS.addListener(this::onServerStopping);"));
    }

    @Test
    void theBusRunsTheHighestPriorityStoppingListenerBeforeANormalOne() throws Exception {
        EventPriority attestation = QuestAuthorityAttestationEvents.class
                .getMethod("onServerStopping", ServerStoppingEvent.class).getAnnotation(SubscribeEvent.class).priority();
        IEventBus bus = BusBuilder.builder().build();
        List<String> order = new ArrayList<>();
        bus.addListener(EventPriority.NORMAL, false, ServerStoppingEvent.class, event -> order.add("teardown"));
        bus.addListener(attestation, false, ServerStoppingEvent.class, event -> order.add("attestation"));
        bus.post(new ServerStoppingEvent(null));
        assertEquals(List.of("attestation", "teardown"), order);
    }

    @Test
    void aReplacementEpochCarriesOnlyTheOwedReload() {
        var timedOut = new QuestAuthorityAttestationService.ReloadLifecycle();
        timedOut.deferred = true;
        timedOut.fenceFailurePending = true;
        timedOut.resumeAfterFailure = true;
        timedOut.permit = true;
        timedOut.authorized = true;
        timedOut.captureAfterAcknowledgement = true;
        assertTrue(timedOut.carryIntoReplacementSession(false), "a deferred reload is owed to the new epoch");
        assertTrue(timedOut.deferred, "it stays deferred so the new fence's acknowledgement resumes it once");
        assertFalse(timedOut.fenceFailurePending, "the old fence timeout is never reported in the new epoch");
        assertFalse(timedOut.resumeAfterFailure);
        assertFalse(timedOut.permit);
        assertFalse(timedOut.authorized);
        assertFalse(timedOut.captureAfterAcknowledgement);

        var waiting = new QuestAuthorityAttestationService.ReloadLifecycle();
        assertTrue(waiting.carryIntoReplacementSession(true), "a caller still waiting is answered by the new fence");
        assertFalse(waiting.deferred, "a waiting caller performs its own reload; nothing is resumed for it");

        var idle = new QuestAuthorityAttestationService.ReloadLifecycle();
        idle.captureAfterAcknowledgement = true;
        assertFalse(idle.carryIntoReplacementSession(false), "no reload is invented when none was requested");
        assertFalse(idle.captureAfterAcknowledgement);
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
