package com.seggellion.britannia_mod.bowlpreparation;

import com.seggellion.britannia_mod.BritanniaMod;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** Clears a rejected press on the physical use-key release. */
@EventBusSubscriber(modid = BritanniaMod.MODID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
public final class BowlEmptyingPressClient {
    private BowlEmptyingPressClient() {
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        boolean useIsDown = minecraft.options.keyUse.isDown();
        boolean rejectedPress = minecraft.player != null
                && BowlEmptyingPressState.isRejected(minecraft.player);
        if (shouldReleaseRejectedPress(useIsDown, rejectedPress)) {
            BowlEmptyingPressState.release(minecraft.player);
            PacketDistributor.sendToServer(BowlEmptyingPressNetwork.ReleasePayload.INSTANCE);
        }
    }

    static boolean shouldReleaseRejectedPress(boolean useIsDown, boolean rejectedPress) {
        return !useIsDown && rejectedPress;
    }
}
