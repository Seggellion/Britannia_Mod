package com.seggellion.britannia_mod.baking;

import com.seggellion.britannia_mod.registry.ItemRegistry;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.HitResult;
import net.neoforged.bus.api.*;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

@EventBusSubscriber(modid="britannia_mod")
public final class FlourBagEvents {
    private FlourBagEvents(){}
    public static boolean ownsBlockUse(PlayerInteractEvent.RightClickBlock event){
        if(event.getLevel().getBlockState(event.getPos()).getBlock() instanceof com.seggellion.britannia_mod.mill.MillBlock)return false;
        if(FlourBagService.isBag(event.getItemStack()))return true;
        if(FlourBagService.bagAt(event.getLevel(),event.getPos())==null)return false;
        var p=event.getEntity();
        // Let the off hand's bag/bowl have its own placement/scoop, instead of inspecting first.
        return event.getHand()!=InteractionHand.MAIN_HAND || !p.getMainHandItem().isEmpty()
                || !FlourBagService.isBag(p.getOffhandItem()) && !p.getOffhandItem().is(ItemRegistry.EMPTY_BOWL.get());
    }
    @SubscribeEvent(priority=EventPriority.HIGH)
    public static void block(PlayerInteractEvent.RightClickBlock event){
        if(!ownsBlockUse(event))return;
        event.setCanceled(true);event.setCancellationResult(InteractionResult.CONSUME);
        if(!FlourBagService.claimPress(event.getEntity()))return;
        if(event.getEntity() instanceof ServerPlayer actor){
            boolean done=FlourBagService.isBag(event.getItemStack())?FlourBagService.place(actor,event.getHand(),event.getHitVec())
                    :FlourBagService.usePlaced(actor,event.getHand(),event.getHitVec());
            event.setCancellationResult(done?InteractionResult.CONSUME:InteractionResult.FAIL);
        }
    }
    private static InteractionHand closedHand(Player player){
        for(var hand:InteractionHand.values())if(FlourBagService.isBag(player.getItemInHand(hand))
                && BakingState.read(player.getItemInHand(hand)).filter(s->!s.opened()).isPresent())return hand;
        return null;
    }
    @SubscribeEvent(priority=EventPriority.HIGH)
    public static void air(PlayerInteractEvent.RightClickItem event){
        var p=event.getEntity();var hand=closedHand(p);
        if((event.getHand()==InteractionHand.OFF_HAND && !p.getMainHandItem().isEmpty()) || !p.isShiftKeyDown() || hand==null
                || p.pick(p.blockInteractionRange(),1,false).getType()!=HitResult.Type.MISS)return;
        event.setCanceled(true);event.setCancellationResult(InteractionResult.CONSUME);
        if(!FlourBagService.claimPress(p))return;
        if(p instanceof ServerPlayer actor && !FlourBagService.openHeld(actor,hand))event.setCancellationResult(InteractionResult.FAIL);
    }
}
