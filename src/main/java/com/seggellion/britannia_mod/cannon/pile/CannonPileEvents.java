package com.seggellion.britannia_mod.cannon.pile;

import com.seggellion.britannia_mod.cannon.*;
import com.seggellion.britannia_mod.baking.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.*;
import net.minecraft.world.*;
import net.neoforged.bus.api.*;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.*;

public final class CannonPileEvents {
    @SubscribeEvent(priority=EventPriority.HIGHEST) public void use(PlayerInteractEvent.RightClickBlock e){
        if(e.getLevel() instanceof ServerLevel l&&!CannonPileService.available(l,e.getPos()))return;
        var state=e.getLevel().getBlockState(e.getPos());
        if(state.getBlock() instanceof CannonBlock||state.getBlock() instanceof com.seggellion.britannia_mod.mill.MillBlock)return;
        if(e.getEntity() instanceof ServerPlayer p&&BakingOvenTarget.handles(p.serverLevel(),p,e.getHitVec()))return;
        boolean ball=BuiltInRegistries.ITEM.getKey(e.getItemStack().getItem()).toString().equals("britannia_mod:cannon_ball");
        if(!state.is(CannonRegistry.PILE.get())&&!ball)return;
        e.setCanceled(true);e.setCancellationResult(InteractionResult.CONSUME);
        if(e.getHand()!=InteractionHand.MAIN_HAND)return;
        if(!FlourBagService.claimPress(e.getEntity()))return;
        if(e.getEntity() instanceof ServerPlayer p&&!CannonPileService.use(p,e.getHitVec()))e.setCancellationResult(InteractionResult.FAIL);
    }
    @SubscribeEvent(priority=EventPriority.HIGHEST) public void breaking(BlockEvent.BreakEvent e){
        if(CannonPileAuthorization.isQuery(e)||!e.getState().is(CannonRegistry.PILE.get()))return;
        e.setCanceled(true);
        if(e.getLevel() instanceof ServerLevel l&&e.getPlayer() instanceof ServerPlayer p){var be=CannonPileService.at(l,e.getPos());if(be!=null&&!CannonPileService.destroy(p,be))CannonPileService.tell(p,"protected");}
    }
    @SubscribeEvent public void explosion(ExplosionEvent.Detonate e){e.getAffectedBlocks().removeIf(p->e.getLevel() instanceof ServerLevel l&&CannonPileService.available(l,p)&&l.getBlockState(p).is(CannonRegistry.PILE.get()));}
}
