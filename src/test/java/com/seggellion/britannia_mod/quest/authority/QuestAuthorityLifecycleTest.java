package com.seggellion.britannia_mod.quest.authority;

import net.neoforged.bus.api.BusBuilder;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import org.junit.jupiter.api.Test;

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
