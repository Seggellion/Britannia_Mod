package com.seggellion.britannia_mod.baking;

import com.seggellion.britannia_mod.bowlpreparation.BowlEmptyingPressState;
import com.seggellion.britannia_mod.grabbyhands.*;
import com.seggellion.britannia_mod.grabbyhands.block.GrabbyPlacedItemBlock;
import com.seggellion.britannia_mod.grabbyhands.blockentity.GrabbyPlacedItemBlockEntity;
import com.seggellion.britannia_mod.registry.*;
import java.util.List;
import java.util.ArrayList;
import java.util.UUID;
import net.minecraft.core.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.phys.*;
import net.minecraft.world.phys.shapes.*;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.event.level.BlockEvent;

/** Paid flour-bag transactions only. No house, deed, game-mode or appliance permission changes. */
public final class FlourBagService {
    private static final class Stage {
        final ServerPlayer actor; final GrabbyPlacedItemBlockEntity host; final List<ItemStack> expected,previous;
        boolean committed;
        Stage(ServerPlayer actor,GrabbyPlacedItemBlockEntity host,List<ItemStack> expected,List<ItemStack> previous){this.actor=actor;this.host=host;this.expected=expected;this.previous=previous;}
    }
    private static final ThreadLocal<Stage> STAGING=new ThreadLocal<>();
    private FlourBagService(){}
    public static void tell(net.minecraft.world.entity.player.Player player,String key,Object... args){player.displayClientMessage(Component.translatable("message.britannia_mod.flour_bag_"+key,args),true);}
    public static boolean isBag(ItemStack item){return !item.isEmpty() && item.getItem() instanceof FlourBagItem;}
    public static GrabbyPlacedItemBlockEntity bagAt(BlockGetter level,BlockPos pos){
        return level.getBlockEntity(pos) instanceof GrabbyPlacedItemBlockEntity host && isBag(host.grabbyPayload())?host:null;
    }
    public static boolean available(LevelReader level,BlockPos pos){return !level.isOutsideBuildHeight(pos) && level.hasChunkAt(pos);}
    public static boolean sameBags(List<ItemStack> a,List<ItemStack> b){
        if(a.size()!=b.size())return false;
        for(int i=0;i<a.size();i++)if(!ItemStack.matches(a.get(i),b.get(i)))return false;
        return true;
    }
    public static boolean closedStack(GrabbyPlacedItemBlockEntity host){
        var bags=host.flourBags();
        return !bags.isEmpty() && bags.size()<=3 && bags.stream().allMatch(item->isBag(item) && item.getCount()==1
                && BakingState.read(item).filter(s->!s.opened() && s.portions()==20).isPresent());
    }
    public static boolean supported(LevelReader level,BlockPos pos){
        var below=pos.below();if(!available(level,below))return false;
        var bag=bagAt(level,below);
        if(bag!=null){
            var current=bagAt(level,pos);
            return closedStack(bag) && bag.flourBags().size()==3 && (current==null || closedStack(current));
        }
        return Block.canSupportCenter(level,below,Direction.UP);
    }
    private static boolean physical(ServerPlayer actor,BlockHitResult hit){
        return actor.isAlive() && !actor.isSpectator() && actor.canInteractWithBlock(hit.getBlockPos(),0)
                && actor.pick(actor.blockInteractionRange(),1,false) instanceof BlockHitResult actual
                && actual.getBlockPos().equals(hit.getBlockPos()) && actual.getDirection()==hit.getDirection()
                && actual.getLocation().distanceToSqr(hit.getLocation())<.25;
    }
    /** A deliberately exact one-object event adapter; unrelated house protection still runs. */
    public static boolean permits(BlockEvent.EntityPlaceEvent event,ServerPlayer actor){
        var s=STAGING.get();
        return s!=null && !s.committed && s.actor==actor && event.getEntity()==actor
                && event.getLevel()==actor.serverLevel() && event.getPos().equals(s.host.getBlockPos())
                && !(event instanceof BlockEvent.EntityMultiPlaceEvent)
                && actor.serverLevel().getBlockEntity(event.getPos())==s.host
                && sameBags(s.host.flourBags(),s.expected) && s.expected.stream().allMatch(item->BakingState.read(item).isPresent());
    }
    public static boolean place(ServerPlayer actor,InteractionHand hand,BlockHitResult hit){
        var level=actor.serverLevel();var held=actor.getItemInHand(hand);var state=BakingState.read(held);
        if(STAGING.get()!=null || !physical(actor,hit) || !isBag(held) || state.isEmpty()){tell(actor,"invalid");return false;}
        var target=bagAt(level,hit.getBlockPos());
        if(target!=null){
            if(state.get().opened() || !closedStack(target)){tell(actor,"open_support");return false;}
            if(target.flourBags().size()<3)return append(actor,hand,hit,target);
        }
        var pos=target!=null?hit.getBlockPos().above():hit.getBlockPos().relative(hit.getDirection());
        if(!available(level,pos) || !level.getWorldBorder().isWithinBounds(pos)
                || !level.getBlockState(pos).isAir() || level.getBlockEntity(pos)!=null || !level.getFluidState(pos).isEmpty()) {tell(actor,"space");return false;}
        if(!supported(level,pos)){tell(actor,bagAt(level,pos.below())!=null?"open_support":"support");return false;}
        if(state.get().opened() && bagAt(level,pos.below())!=null){tell(actor,"open_support");return false;}
        if(com.seggellion.britannia_mod.appliance.ApplianceStructures.get(level).claims(pos)
                || com.seggellion.britannia_mod.appliance.ApplianceStructures.get(level).ovenAtCavity(pos)!=null
                || com.seggellion.britannia_mod.appliance.ApplianceStructures.get(level).ovenAtAccess(pos)!=null
                || com.seggellion.britannia_mod.mill.MillStructures.get(level).at(pos)!=null){tell(actor,"space");return false;}
        Direction facing=actor.getDirection().getOpposite();
        if(!clear(level,pos,FlourBagGeometry.shape(state.get(),facing))){tell(actor,"space");return false;}
        var paid=held.copyWithCount(1);var remainder=held.copy();remainder.shrink(1);
        var main=hand==InteractionHand.MAIN_HAND?remainder:actor.getMainHandItem();
        var off=hand==InteractionHand.OFF_HAND?remainder:actor.getOffhandItem();
        var plan=BakingInventoryPlan.plan(BakingInventoryPlan.snapshot(actor),actor.getInventory().selected,main,off,List.of());
        if(plan.isEmpty())return false;
        try(var claim=GrabbyMutationGuard.claim(level,pos)){
            if(!claim.held())return false;
            var old=level.getBlockState(pos);var snapshot=BlockSnapshot.create(level.dimension(),level,pos,Block.UPDATE_ALL);
            var placed=GrabbyRegistry.PLACED_ITEM.get().defaultBlockState().setValue(GrabbyPlacedItemBlock.FACING,facing);
            if(!level.setBlock(pos,placed,Block.UPDATE_KNOWN_SHAPE|Block.UPDATE_SUPPRESS_DROPS))return false;
            if(!(level.getBlockEntity(pos) instanceof GrabbyPlacedItemBlockEntity host)){
                if(level.getBlockState(pos).equals(placed) && level.getBlockEntity(pos)==null)level.setBlock(pos,old,Block.UPDATE_ALL);
                return false;
            }
            var stage=new Stage(actor,host,List.of(paid),List.of());STAGING.set(stage);
            try{
                host.setGrabbyPayload(paid);
                var veto=new BlockEvent.EntityPlaceEvent(snapshot,level.getBlockState(hit.getBlockPos()),actor);NeoForge.EVENT_BUS.post(veto);
                boolean accepted=!veto.isCanceled() && plan.get().apply(actor,()->level.getBlockEntity(pos)==host
                        && ItemStack.matches(host.grabbyPayload(),paid) && supported(level,pos)
                        && clear(level,pos,FlourBagGeometry.shape(state.get(),facing)));
                if(!accepted){
                    tell(actor,"refused");return false;
                }
                stage.committed=true;host.setGrabbyState(GrabbyInstanceState.playerPlaced(actor.getUUID(),level.getGameTime()));
                level.sendBlockUpdated(pos,old,placed,Block.UPDATE_ALL);level.updateNeighborsAt(pos,placed.getBlock());
                tell(actor,"placed");return true;
            }finally{
                try {
                    if(!stage.committed && level.getBlockEntity(pos)==host
                            && (host.grabbyPayload().isEmpty() || ItemStack.matches(host.grabbyPayload(),paid))){
                        host.detachGrabbyPayload();level.setBlock(pos,old,Block.UPDATE_ALL);
                    }
                }finally{STAGING.remove();}
            }
        }
    }
    private static boolean append(ServerPlayer actor,InteractionHand hand,BlockHitResult hit,GrabbyPlacedItemBlockEntity host){
        var level=actor.serverLevel();var pos=host.getBlockPos();
        try(var claim=GrabbyMutationGuard.claim(level,pos)){
            if(!claim.held() || level.getBlockEntity(pos)!=host || !closedStack(host)
                    || host.flourBags().size()>=3 || bagAt(level,pos.above())!=null || !supported(level,pos))return false;
            var before=host.flourBags();var next=new ArrayList<>(before);next.add(actor.getItemInHand(hand).copyWithCount(1));
            var facing=host.getBlockState().getValue(GrabbyPlacedItemBlock.FACING);
            if(!clear(level,pos,FlourBagGeometry.stackShape(next,facing))){tell(actor,"space");return false;}
            var remainder=actor.getItemInHand(hand).copy();remainder.shrink(1);
            var plan=BakingInventoryPlan.plan(BakingInventoryPlan.snapshot(actor),actor.getInventory().selected,
                    hand==InteractionHand.MAIN_HAND?remainder:actor.getMainHandItem(),
                    hand==InteractionHand.OFF_HAND?remainder:actor.getOffhandItem(),List.of());
            if(plan.isEmpty())return false;
            var snapshot=BlockSnapshot.create(level.dimension(),level,pos,Block.UPDATE_ALL);
            var stage=new Stage(actor,host,List.copyOf(next),before);STAGING.set(stage);
            try{
                host.setFlourBags(next);
                var veto=new BlockEvent.EntityPlaceEvent(snapshot,host.getBlockState(),actor);NeoForge.EVENT_BUS.post(veto);
                if(veto.isCanceled() || !plan.get().apply(actor,()->level.getBlockEntity(pos)==host
                        && sameBags(host.flourBags(),next) && supported(level,pos)
                        && bagAt(level,pos.above())==null && clear(level,pos,FlourBagGeometry.stackShape(next,facing)))){
                    tell(actor,"refused");return false;
                }
                stage.committed=true;level.updateNeighborsAt(pos,host.getBlockState().getBlock());tell(actor,"placed");return true;
            }finally{
                try{if(!stage.committed && level.getBlockEntity(pos)==host && sameBags(host.flourBags(),next))host.setFlourBags(before);}
                finally{STAGING.remove();}
            }
        }
    }
    /** Check the real authored shape, including overhang, without loading a neighbor chunk. */
    private static boolean clear(ServerLevel level,BlockPos pos,VoxelShape local){
        var shape=local.move(pos.getX(),pos.getY(),pos.getZ());var bounds=shape.bounds();
        var border=level.getWorldBorder();
        if(bounds.minX<border.getMinX() || bounds.maxX>border.getMaxX() || bounds.minZ<border.getMinZ()
                || bounds.maxZ>border.getMaxZ() || bounds.minY<level.getMinBuildHeight() || bounds.maxY>level.getMaxBuildHeight())return false;
        if(!level.isUnobstructed(null,shape))return false;
        for(var other:BlockPos.betweenClosed(BlockPos.containing(bounds.minX-1,bounds.minY-.01,bounds.minZ-1),BlockPos.containing(bounds.maxX+1,bounds.maxY+.01,bounds.maxZ+1))){
            if(other.equals(pos) || level.isOutsideBuildHeight(other))continue;if(!available(level,other))return false;
            var collision=level.getBlockState(other).getCollisionShape(level,other).move(other.getX(),other.getY(),other.getZ());
            if(Shapes.joinIsNotEmpty(shape,collision,BooleanOp.AND))return false;
        }
        return true;
    }
    public static boolean openHeld(ServerPlayer actor,InteractionHand hand){
        var source=actor.getItemInHand(hand);var state=BakingState.read(source);
        if(!isBag(source) || state.isEmpty()){tell(actor,"invalid");return false;}
        if(state.get().opened()){tell(actor,"inspect",state.get().portions());return false;}
        var opened=source.copyWithCount(1);BakingState.openedBag(state.get().grain(),20).write(opened);
        var remaining=source.copy();remaining.shrink(1);
        ItemStack after=source.getCount()==1?opened:remaining;
        var plan=BakingInventoryPlan.plan(BakingInventoryPlan.snapshot(actor),actor.getInventory().selected,
                hand==InteractionHand.MAIN_HAND?after:actor.getMainHandItem(),hand==InteractionHand.OFF_HAND?after:actor.getOffhandItem(),
                source.getCount()==1?List.of():List.of(opened));
        if(plan.isEmpty() || !plan.get().apply(actor)){tell(actor,"inventory");return false;}
        tell(actor,"opened");return true;
    }
    public static boolean usePlaced(ServerPlayer actor,InteractionHand hand,BlockHitResult hit){
        var level=actor.serverLevel();var host=bagAt(level,hit.getBlockPos());
        if(host==null || STAGING.get()!=null || !physical(actor,hit))return false;
        try(var claim=GrabbyMutationGuard.claim(level,host.getBlockPos())){
            if(!claim.held())return false;
            var bags=host.flourBags();var source=bags.getLast();var state=BakingState.read(source);var held=actor.getItemInHand(hand);
            if(held.isEmpty() && hand==InteractionHand.MAIN_HAND && actor.isShiftKeyDown()){
                if(bagAt(level,host.getBlockPos().above())!=null){tell(actor,"above");return false;}
                var plan=BakingInventoryPlan.plan(BakingInventoryPlan.snapshot(actor),actor.getInventory().selected,actor.getMainHandItem(),actor.getOffhandItem(),List.of(source));
                if(plan.isEmpty() || !plan.get().apply(actor,()->{
                    if(level.getBlockEntity(host.getBlockPos())!=host || !sameBags(host.flourBags(),bags))return false;
                    if(bags.size()==1)host.detachGrabbyPayload();else host.setFlourBags(bags.subList(0,bags.size()-1));return true;
                })){tell(actor,"inventory");return false;}
                if(bags.size()==1)level.setBlock(host.getBlockPos(),Blocks.AIR.defaultBlockState(),Block.UPDATE_ALL);
                else level.updateNeighborsAt(host.getBlockPos(),host.getBlockState().getBlock());
                tell(actor,"picked_up");return true;
            }
            if(bags.size()!=1){tell(actor,"separate");return false;}
            if(state.isEmpty() || source.getCount()!=1){tell(actor,"invalid");return false;}
            if(held.isEmpty() && hand==InteractionHand.MAIN_HAND){
                if(state.get().opened()){tell(actor,"inspect",state.get().portions());return true;}
                if(bagAt(level,host.getBlockPos().above())!=null){tell(actor,"above");return false;}
                if(bagAt(level,host.getBlockPos().below())!=null){tell(actor,"separate");return false;}
                var opened=source.copy();BakingState.openedBag(state.get().grain(),20).write(opened);
                if(!clear(level,host.getBlockPos(),FlourBagGeometry.shape(BakingState.read(opened).orElseThrow(),host.getBlockState().getValue(GrabbyPlacedItemBlock.FACING)))){tell(actor,"space");return false;}
                host.setGrabbyPayload(opened);
                level.updateNeighborsAt(host.getBlockPos(),host.getBlockState().getBlock());tell(actor,"opened");return true;
            }
            if(held.is(ItemRegistry.EMPTY_BOWL.get())){
                if(!state.get().opened()){tell(actor,"closed");return false;}
                var scoop=FlourPortion.scoop(source,ItemRegistry.FLOUR_BOWL.get());if(scoop.isEmpty())return false;
                var bowls=held.copy();bowls.shrink(1);
                var plan=BakingInventoryPlan.plan(BakingInventoryPlan.snapshot(actor),actor.getInventory().selected,
                        hand==InteractionHand.MAIN_HAND?bowls:actor.getMainHandItem(),hand==InteractionHand.OFF_HAND?bowls:actor.getOffhandItem(),List.of(scoop.get().flourBowl()));
                if(plan.isEmpty() || !plan.get().apply(actor,()->{
                    if(level.getBlockEntity(host.getBlockPos())!=host || !ItemStack.matches(host.grabbyPayload(),source))return false;
                    if(scoop.get().remainingBag().isEmpty())host.detachGrabbyPayload();else host.setGrabbyPayload(scoop.get().remainingBag());return true;
                })){tell(actor,"inventory");return false;}
                if(scoop.get().remainingBag().isEmpty())level.setBlock(host.getBlockPos(),Blocks.AIR.defaultBlockState(),Block.UPDATE_ALL);
                tell(actor,"scooped",state.get().portions()-1);return true;
            }
            tell(actor,"controls");return false;
        }
    }
    /** External removal claims the opaque paid stack once; canceled drops remain in saved recovery. */
    public static void recover(GrabbyPlacedItemBlockEntity host){
        if(!(host.getLevel() instanceof ServerLevel level) || host.grabbyPayload().isEmpty())return;
        var stage=STAGING.get();var paid=stage!=null && stage.host==host && !stage.committed?stage.previous:host.flourBags();
        var owner=host.grabbyState().placerUuid().orElse(new UUID(0,0));
        if(!paid.isEmpty() && !BakingRecovery.get(level).enqueue(UUID.randomUUID(),host.getBlockPos(),owner,paid))throw new IllegalStateException("Could not retain detached flour bags");
        host.detachGrabbyPayload();
    }
    public static void supportChanged(ServerLevel level,BlockPos pos){
        var host=bagAt(level,pos);if(host==null || supported(level,pos))return;
        recover(host);level.setBlock(pos,Blocks.AIR.defaultBlockState(),Block.UPDATE_ALL);
    }
    public static boolean claimPress(net.minecraft.world.entity.player.Player player){
        boolean claimed=BowlEmptyingPressState.claimPreparationPress(player);BowlEmptyingPressState.reject(player);return claimed;
    }
}
