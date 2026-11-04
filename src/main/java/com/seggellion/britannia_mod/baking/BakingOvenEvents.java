package com.seggellion.britannia_mod.baking;

import com.seggellion.britannia_mod.appliance.ApplianceService;
import com.seggellion.britannia_mod.appliance.ApplianceStructures;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

@EventBusSubscriber(modid="britannia_mod")
public final class BakingOvenEvents {
    private BakingOvenEvents() {}
    @SubscribeEvent(priority=EventPriority.HIGH)
    public static void interact(PlayerInteractEvent.RightClickBlock event) {
        var level=event.getLevel();var player=event.getEntity();var pos=event.getPos();
        boolean content=level.getBlockState(pos).is(BakingRegistry.CONTENT.get());
        boolean ingredient=player.getMainHandItem().getItem() instanceof BakingPortionIdentity;
        if(!content && !ingredient) return;
        if(!content) {
            if(!(level instanceof ServerLevel server)) return; // Client predicts only actual content; paid insertion stays server-owned.
            if(ApplianceStructures.get(server).ovenAtCavity(pos.relative(event.getFace()))==null) return;
        }
        event.setCanceled(true);
        if(event.getHand()!=InteractionHand.MAIN_HAND || level.isClientSide) {event.setCancellationResult(InteractionResult.SUCCESS);return;}
        if(!(level instanceof ServerLevel server) || !(player instanceof ServerPlayer actor)) {event.setCancellationResult(InteractionResult.FAIL);return;}
        var hit=new BlockHitResult(event.getHitVec().getLocation(),event.getFace(),pos,event.getHitVec().isInside());
        boolean done=content && level.getBlockEntity(pos) instanceof BakingContentBlockEntity food
                ?BakingOvenService.extract(actor,food,hit):BakingOvenService.insert(actor,pos.relative(event.getFace()),hit);
        event.setCancellationResult(done?InteractionResult.CONSUME:InteractionResult.FAIL);
    }
    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void breaking(BlockEvent.BreakEvent event) {
        if(!(event.getLevel() instanceof ServerLevel level) || !event.getState().is(BakingRegistry.CONTENT.get())) return;
        var e=ApplianceStructures.get(level).ovenAtCavity(event.getPos());
        if(!(event.getPlayer() instanceof ServerPlayer player) || e==null || !ApplianceService.canOperate(level,player,e)
                || !ApplianceService.authorizedEnvelope(level,player,e)) event.setCanceled(true);
    }
    @SubscribeEvent public static void recovery(LevelTickEvent.Post event) {
        if(event.getLevel() instanceof ServerLevel server) BakingRecovery.get(server).tick(server);
    }
}
