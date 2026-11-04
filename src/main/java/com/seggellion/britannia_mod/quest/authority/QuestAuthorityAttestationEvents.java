package com.seggellion.britannia_mod.quest.authority;

import com.seggellion.britannia_mod.BritanniaMod;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Common-side only: no client payload or client event can create authority evidence. */
@EventBusSubscriber(modid = BritanniaMod.MODID, bus = EventBusSubscriber.Bus.GAME)
public final class QuestAuthorityAttestationEvents {
    private QuestAuthorityAttestationEvents() {}

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        QuestAuthorityAttestationService.start(event.getServer());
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

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        QuestAuthorityAttestationService.stop(event.getServer());
    }
}
