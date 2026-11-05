package com.seggellion.britannia_mod.quest.authority;

import com.seggellion.britannia_mod.BritanniaMod;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.concurrent.CompletableFuture;

/** Common-side only: no client payload or client event can create authority evidence. */
@EventBusSubscriber(modid = BritanniaMod.MODID, bus = EventBusSubscriber.Bus.GAME)
public final class QuestAuthorityAttestationEvents {
    static final long STOP_ACK_TIMEOUT_SECONDS = 10L;
    private QuestAuthorityAttestationEvents() {}

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        QuestAuthorityAttestationService.start(event.getServer());
    }

    @SubscribeEvent
    public static void onAddReloadListener(AddReloadListenerEvent event) {
        event.addListener((barrier, resources, preparationsProfiler, reloadProfiler,
                           backgroundExecutor, gameExecutor) -> {
            net.minecraft.server.MinecraftServer server =
                    net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
            if (server == null) return barrier.wait(null);
            return QuestAuthorityAttestationService.beforeDatapackReload(server).thenCompose(acknowledged -> {
                if (!acknowledged) {
                    return CompletableFuture.failedFuture(new IllegalStateException(
                            "reload deferred: attestation fence not acknowledged"));
                }
                return barrier.wait(null);
            });
        });
    }

    @SubscribeEvent
    public static void onDatapackSync(OnDatapackSyncEvent event) {
        // A null player denotes the server-wide sync after /reload. Player-login syncs are not reloads.
        if (event.getPlayer() == null) {
            QuestAuthorityAttestationService.datapacksReloaded(event.getPlayerList().getServer());
        }
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        QuestAuthorityAttestationService.tick(event.getServer());
    }

    /**
     * HIGHEST, so the r3 section 9.3 stopping envelope is submitted, and its bounded acknowledgement awaited, before
     * BritanniaMod's NORMAL-priority teardown stops the heartbeat, shuts the shared HTTP executor down and clears
     * the server credentials. At equal priority the order was undefined, and a teardown that ran first left
     * nothing to send the envelope with.
     */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onServerStopping(ServerStoppingEvent event) {
        stopWithBoundedAcknowledgement(event.getServer());
    }

    /** Shared production path and GameTest seam for the approved ten-second graceful-stop bound. */
    public static void stopWithBoundedAcknowledgement(net.minecraft.server.MinecraftServer server) {
        stopWithBoundedAcknowledgement(server, STOP_ACK_TIMEOUT_SECONDS, java.util.concurrent.TimeUnit.SECONDS);
    }

    /** Timing seam keeps accelerated GameTests from spending ten real seconds on the same behavior. */
    public static void stopWithBoundedAcknowledgement(net.minecraft.server.MinecraftServer server, long timeout,
                                                      java.util.concurrent.TimeUnit unit) {
        try {
            QuestAuthorityAttestationService.stopping(server).get(timeout, unit);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        } catch (java.util.concurrent.ExecutionException | java.util.concurrent.TimeoutException ignored) {
            // Contract v1 permits shutdown to continue after the bounded acknowledgement wait.
        } finally {
            QuestAuthorityAttestationService.stop(server);
        }
    }
}
