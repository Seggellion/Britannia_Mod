package com.seggellion.britannia_mod.cannon;

import com.seggellion.britannia_mod.baking.BakingInventoryPlan;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.server.level.*;
import net.minecraft.network.chat.Component;
import net.minecraft.world.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.AABB;

/** All player state changes re-read the shared installation, authority and exact inventory. */
public final class CannonActions {
    private CannonActions(){}
    public static InteractionResult interact(ServerPlayer p,CannonStructures.Installation e,BlockPos target){
        var held=p.getMainHandItem();
        if(held.isEmpty()){
            if(p.isShiftKeyDown())return CannonConfirmation.requestUnload(p,e,target)?InteractionResult.CONSUME:InteractionResult.FAIL;
            open(p,e,target);return InteractionResult.CONSUME;
        }
        if(held.is(Items.FLINT_AND_STEEL)){
            // C05 will own projectile creation and the single shot transaction. Never fake a shot.
            CannonService.tell(p,e.contents.stage()==CannonLoad.Stage.LOADED?"shot_pending":"incomplete");return InteractionResult.CONSUME;
        }
        return load(p,e,target)?InteractionResult.CONSUME:InteractionResult.FAIL;
    }
    public static boolean load(ServerPlayer p,CannonStructures.Installation e,BlockPos target){
        if(!CannonService.canOperate(p.serverLevel(),p,e,target)||e.epoch==Long.MAX_VALUE||e.delivering)return false;
        var before=e.contents;var held=p.getMainHandItem();boolean paid=!CannonAuthorization.creative(p);
        var next=before.insert(held,paid,p.registryAccess());
        if(next.isEmpty()){CannonService.tell(p,"need_"+before.stage().name().toLowerCase(Locale.ROOT));return false;}
        var mainAfter=held.copy();if(paid)mainAfter.shrink(1);
        var plan=BakingInventoryPlan.plan(BakingInventoryPlan.snapshot(p),p.getInventory().selected,mainAfter,p.getOffhandItem(),List.of());
        if(plan.isEmpty()||!plan.get().apply(p,()->{
            if(!CannonService.canOperate(p.serverLevel(),p,e,target)||e.contents!=before||CannonAuthorization.creative(p)==paid)return false;
            e.contents=next.get();e.epoch++;CannonStructures.get(p.serverLevel()).setDirty();return true;
        }))return false;
        synchronize(p.serverLevel(),e,false);CannonService.tell(p,"stage_"+e.contents.stage().name().toLowerCase(Locale.ROOT));return true;
    }
    public static boolean canUnload(ServerPlayer p,CannonStructures.Installation e,BlockPos target){
        return e!=null&&!e.contents.isEmpty()&&e.epoch<Long.MAX_VALUE&&!e.delivering&&p.getMainHandItem().isEmpty()&&p.getOffhandItem().isEmpty()
                &&CannonService.canOperate(p.serverLevel(),p,e,target);
    }
    public static boolean unload(ServerPlayer p,CannonStructures.Installation e,BlockPos target,long expectedEpoch,net.minecraft.world.level.block.state.BlockState expectedState){
        if(!canUnload(p,e,target)||e.epoch!=expectedEpoch||!p.serverLevel().getBlockState(target).equals(expectedState))return false;
        var contents=e.contents;var plan=BakingInventoryPlan.plan(BakingInventoryPlan.snapshot(p),p.getInventory().selected,p.getMainHandItem(),p.getOffhandItem(),contents.paidInputs());
        if(plan.isEmpty()){CannonService.tell(p,"unload_room");return false;}
        boolean done=plan.get().apply(p,()->{
            if(!canUnload(p,e,target)||e.epoch!=expectedEpoch||e.contents!=contents)return false;
            e.contents=CannonLoad.empty();e.epoch++;CannonStructures.get(p.serverLevel()).setDirty();return true;
        });
        if(done){synchronize(p.serverLevel(),e,false);CannonService.tell(p,"unloaded");}return done;
    }
    public static boolean aim(ServerPlayer p,CannonStructures.Installation e,BlockPos target,int yawDelta,int pitchDelta){
        var l=p.serverLevel();if(!CannonService.canOperate(l,p,e,target)||e.epoch==Long.MAX_VALUE||e.lastAimTick==l.getGameTime()||e.delivering)return false;
        CannonAim next;try{next=e.aim.step(yawDelta,pitchDelta);}catch(IllegalArgumentException invalid){CannonService.tell(p,"aim_limit");return false;}
        e.lastAimTick=l.getGameTime();
        var sweep=CannonPoseCollision.swept(e.facing,e.aim,next);var reservation=CannonGeometry.reservation(e.root,e.facing);
        var actors=l.getEntities((net.minecraft.world.entity.Entity)null,reservation,a->!a.isSpectator()&&!a.isRemoved());
        if(actors.size()>64){CannonService.tell(p,"aim_blocked");return false;}
        for(var b:sweep){var world=b.move(e.root.getX(),e.root.getY(),e.root.getZ());
            if(!contains(reservation,world)||actors.stream().anyMatch(a->a.getBoundingBox().intersects(world))){CannonService.tell(p,"aim_blocked");return false;}
        }
        e.aim=next;e.epoch++;e.lastAimTick=l.getGameTime();CannonStructures.get(l).setDirty();synchronize(l,e,true);return true;
    }
    private static boolean contains(AABB outer,AABB b){return b.minX>=outer.minX-1e-8&&b.minY>=outer.minY-1e-8&&b.minZ>=outer.minZ-1e-8&&b.maxX<=outer.maxX+1e-8&&b.maxY<=outer.maxY+1e-8&&b.maxZ<=outer.maxZ+1e-8;}
    public static void synchronize(ServerLevel l,CannonStructures.Installation e,boolean pose){
        for(var pos:pose?CannonGeometry.cells(e.root,e.facing):List.of(e.root))if(com.seggellion.britannia_mod.appliance.ApplianceService.available(l,pos)){
            var s=l.getBlockState(pos);l.sendBlockUpdated(pos,s,s,Block.UPDATE_CLIENTS);
        }
    }
    public static void open(ServerPlayer p,CannonStructures.Installation e,BlockPos target){
        if(!CannonService.canOperate(p.serverLevel(),p,e,target)||!p.getMainHandItem().isEmpty())return;
        p.openMenu(new SimpleMenuProvider((id,inventory,viewer)->new CannonMenu(id,inventory,e.root,e.id,target),Component.translatable("cannon.britannia_mod.menu_title")),
            b->{b.writeBlockPos(e.root);b.writeUUID(e.id);b.writeBlockPos(target);});
    }
}
