package com.seggellion.britannia_mod.mill;

import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

public final class MillEvents {
    @SubscribeEvent(priority=EventPriority.HIGH)
    public void deed(PlayerInteractEvent.RightClickBlock event) {
        if(!event.getLevel().isClientSide || !(event.getItemStack().getItem() instanceof MillDeedItem)) return;
        boolean valid=!event.getEntity().isSpectator() && event.getHand()==InteractionHand.MAIN_HAND && event.getFace()==Direction.UP;
        event.setCanceled(true);event.setCancellationResult(valid?InteractionResult.CONSUME:InteractionResult.FAIL);
        if(valid) net.neoforged.neoforge.network.PacketDistributor.sendToServer(new MillPlacePayload(event.getPos()));
    }
    @SubscribeEvent(priority=EventPriority.HIGH)
    public void control(PlayerInteractEvent.RightClickBlock event) {
        if(!(event.getLevel().getBlockState(event.getPos()).getBlock() instanceof MillBlock)) return;
        event.setCanceled(true);event.setCancellationResult(InteractionResult.CONSUME);
        if(event.getHand()==InteractionHand.MAIN_HAND && event.getEntity() instanceof ServerPlayer player)
            event.setCancellationResult(MillService.interact(player,event.getPos(),event.getHitVec().getLocation()));
    }
    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public void breaking(BlockEvent.BreakEvent event) {
        if(!(event.getLevel().getBlockState(event.getPos()).getBlock() instanceof MillBlock)) return;
        event.setCanceled(true);
        if(event.getPlayer() instanceof ServerPlayer player) MillService.tell(player,"axe");
    }
    @SubscribeEvent public void loaded(ChunkEvent.Load event) {
        if(event.getLevel() instanceof ServerLevel level) MillService.chunkLoaded(level,event.getChunk().getPos());
    }
    @SubscribeEvent public void unloaded(ChunkEvent.Unload event) {
        if(event.getLevel() instanceof ServerLevel level) MillService.chunkUnloaded(level,event.getChunk().getPos());
    }
    @SubscribeEvent public void tick(LevelTickEvent.Post event) {
        if(event.getLevel() instanceof ServerLevel level) {MillHoldSessions.tick(level);MillService.recoverTick(level);}
    }
}
