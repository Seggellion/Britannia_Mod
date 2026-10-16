package com.seggellion.britannia_mod.quest.v2;

import com.seggellion.britannia_mod.BritanniaMod;
import com.seggellion.britannia_mod.network.payload.ClientboundQuestV2Payload;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;

/** Prevents one server's v2 mode and outcome from replacing the next server's v1 journal. */
@EventBusSubscriber(modid = BritanniaMod.MODID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
public final class QuestV2ClientConnectionEvents {
    private QuestV2ClientConnectionEvents() {}

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        ClientboundQuestV2Payload.resetIncompleteTransfers();
        QuestV2ClientOffers.clear();
        QuestV2ClientSession.reset();
        QuestV2ClientJournal.unknown();
    }
}
