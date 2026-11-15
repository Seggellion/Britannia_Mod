package com.seggellion.britannia_mod.cannon;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.UuidArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.*;
import net.minecraft.world.*;
import net.neoforged.bus.api.*;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.*;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

public final class CannonEvents {
    @SubscribeEvent(priority=EventPriority.HIGH) public void deed(PlayerInteractEvent.RightClickBlock event){
        if(!(event.getItemStack().getItem() instanceof CannonDeedItem))return;
        boolean valid=!event.getEntity().isSpectator()&&event.getHand()==InteractionHand.MAIN_HAND&&event.getFace()==net.minecraft.core.Direction.UP;
        event.setCanceled(true);event.setCancellationResult(valid?InteractionResult.CONSUME:InteractionResult.FAIL);
        if(valid&&event.getLevel().isClientSide)net.neoforged.neoforge.network.PacketDistributor.sendToServer(new CannonPlacePayload(event.getPos()));
    }
    @SubscribeEvent(priority=EventPriority.HIGH) public void control(PlayerInteractEvent.RightClickBlock event){
        if(event.getLevel().isClientSide){
            // Keep vanilla item prediction (notably flint-and-steel fire/durability) out of machine use.
            // MultiPlayerGameMode still sends the ordinary use packet to the authoritative handler.
            if(event.getLevel().getBlockState(event.getPos()).is(CannonRegistry.CANNON.get())){event.setCanceled(true);event.setCancellationResult(InteractionResult.CONSUME);}return;
        }
        if(!(event.getLevel() instanceof ServerLevel l))return;
        var e=CannonStructures.get(l).at(event.getPos());if(e==null)return;
        // Floor clicks belong to the cannon only for its deliberate dismantle/recovery gesture.
        if(!l.getBlockState(event.getPos()).is(CannonRegistry.CANNON.get())&&!(event.getItemStack().getItem() instanceof net.minecraft.world.item.AxeItem))return;
        event.setCanceled(true);event.setCancellationResult(InteractionResult.CONSUME);
        if(event.getHand()==InteractionHand.MAIN_HAND&&event.getEntity() instanceof ServerPlayer p)event.setCancellationResult(CannonService.interact(p,event.getPos()));
    }
    @SubscribeEvent(priority=EventPriority.HIGHEST) public void breaking(BlockEvent.BreakEvent event){
        if(event.getLevel() instanceof ServerLevel l&&(CannonStructures.get(l).at(event.getPos())!=null||l.getBlockState(event.getPos()).is(CannonRegistry.CANNON.get()))){event.setCanceled(true);if(event.getPlayer() instanceof ServerPlayer p)CannonService.tell(p,"axe");}
    }
    @SubscribeEvent(priority=EventPriority.HIGHEST) public void placing(BlockEvent.EntityPlaceEvent event){
        if(!(event.getLevel() instanceof ServerLevel l))return;
        if(event.getEntity() instanceof ServerPlayer p&&CannonPlacementAuthorization.permits(event,p))return;
        if(event instanceof BlockEvent.EntityMultiPlaceEvent multi){for(var s:multi.getReplacedBlockSnapshots())if(CannonStructures.get(l).at(s.getPos())!=null){event.setCanceled(true);return;}}
        else if(CannonStructures.get(l).at(event.getPos())!=null)event.setCanceled(true);
    }
    @SubscribeEvent public void explosion(ExplosionEvent.Detonate event){if(event.getLevel() instanceof ServerLevel l)event.getAffectedBlocks().removeIf(p->CannonStructures.get(l).at(p)!=null);}
    @SubscribeEvent public void piston(PistonEvent.Pre event){
        if(!(event.getLevel() instanceof ServerLevel l))return;
        var data=CannonStructures.get(l);var p=event.getPos();boolean near=false;
        for(int x=(p.getX()-14)>>4;x<=(p.getX()+14)>>4;x++)for(int z=(p.getZ()-14)>>4;z<=(p.getZ()+14)>>4;z++)
            if(!data.inChunk(new net.minecraft.world.level.ChunkPos(x,z)).isEmpty())near=true;
        if(!near)return;
        for(int x=(p.getX()-14)>>4;x<=(p.getX()+14)>>4;x++)for(int z=(p.getZ()-14)>>4;z<=(p.getZ()+14)>>4;z++)
            if(l.getChunkSource().getChunkNow(x,z)==null){event.setCanceled(true);return;}
        var helper=event.getStructureHelper();helper.resolve();
        var movement=event.getPistonMoveType().isExtend?event.getDirection():event.getDirection().getOpposite();
        if(data.at(event.getFaceOffsetPos())!=null||helper.getToPush().stream().anyMatch(q->data.at(q)!=null||data.at(q.relative(movement))!=null)
                ||helper.getToDestroy().stream().anyMatch(q->data.at(q)!=null))event.setCanceled(true);
    }
    @SubscribeEvent public void loaded(ChunkEvent.Load e){if(e.getLevel() instanceof ServerLevel l)CannonService.chunk(l,e.getChunk().getPos(),true);}
    @SubscribeEvent public void unloaded(ChunkEvent.Unload e){if(e.getLevel() instanceof ServerLevel l)CannonService.chunk(l,e.getChunk().getPos(),false);}
    @SubscribeEvent public void tick(LevelTickEvent.Post e){if(e.getLevel() instanceof ServerLevel l)CannonService.tick(l);}
    @SubscribeEvent public void commands(RegisterCommandsEvent event){
        event.getDispatcher().register(Commands.literal("cannon").then(Commands.literal("recover")
                .executes(c->{var p=c.getSource().getPlayerOrException();int found=0;
                    for(var e:CannonStructures.get(p.serverLevel()).all())if(e.status==CannonStructures.Status.RECOVERY&&CannonAuthorization.owns(p.serverLevel(),p,e)&&p.blockPosition().distSqr(e.root)<=256){p.sendSystemMessage(net.minecraft.network.chat.Component.translatable("cannon.britannia_mod.claim",e.id.toString(),e.root.toShortString()));found++;}
                    if(found==0)CannonService.tell(p,"no_claim");return found;})
                .then(Commands.argument("installation",UuidArgument.uuid()).executes(c->{var p=c.getSource().getPlayerOrException();var e=CannonStructures.get(p.serverLevel()).byId(UuidArgument.getUuid(c,"installation"));
                    if(e==null||e.status!=CannonStructures.Status.RECOVERY){CannonService.tell(p,"no_claim");return 0;}
                    return CannonConfirmation.request(p,e,e.root)?1:0;}))));
    }
}
