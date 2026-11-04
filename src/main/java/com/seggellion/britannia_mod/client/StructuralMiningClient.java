package com.seggellion.britannia_mod.client;

import com.seggellion.britannia_mod.appliance.StructuralMiningProtection;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.InputEvent;

@EventBusSubscriber(modid="britannia_mod",value=Dist.CLIENT)
public final class StructuralMiningClient {
    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void attack(InputEvent.InteractionKeyMappingTriggered event) {
        var mc=Minecraft.getInstance();
        if(event.isAttack() && mc.level!=null && mc.hitResult instanceof BlockHitResult hit
                && StructuralMiningProtection.protects(mc.level.getBlockState(hit.getBlockPos()))) {
            // NeoForge's cancelled-attack branch still emits particles when shouldSwingHand is true.
            event.setSwingHand(false);event.setCanceled(true);
            if(mc.gameMode!=null) mc.gameMode.stopDestroyBlock();
        }
    }
}
