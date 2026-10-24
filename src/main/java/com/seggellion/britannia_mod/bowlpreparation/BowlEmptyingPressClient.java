package com.seggellion.britannia_mod.bowlpreparation;

import com.seggellion.britannia_mod.BritanniaMod;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** Marks bowl gestures and reports their physical use-key release. */
@EventBusSubscriber(modid = BritanniaMod.MODID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
public final class BowlEmptyingPressClient {
    private BowlEmptyingPressClient() {
    }

    @SubscribeEvent
    public static void onInteractionKey(InputEvent.InteractionKeyMappingTriggered event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (event.isUseItem()
                && minecraft.player != null
                && (BowlEmptyingService.supports(minecraft.player.getMainHandItem())
                        || BowlEmptyingService.supports(minecraft.player.getOffhandItem()))) {
            BowlEmptyingPressRelease.markUseClickSeen(minecraft.player);
        }
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        BowlEmptyingPressRelease.process(
                minecraft.options.keyUse.isDown(),
                minecraft.player,
                () -> PacketDistributor.sendToServer(
                        BowlEmptyingPressNetwork.ReleasePayload.INSTANCE));
    }
}
