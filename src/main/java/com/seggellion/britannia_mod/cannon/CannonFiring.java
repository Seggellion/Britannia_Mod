package com.seggellion.britannia_mod.cannon;

import java.util.List;
import com.seggellion.britannia_mod.baking.BakingInventoryPlan;
import net.minecraft.core.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.*;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.*;

/** One server-thread commit: admitted projectile, escrow debit and exact paid keg return. */
public final class CannonFiring {
    public static boolean fire(ServerPlayer p,CannonStructures.Installation e,BlockPos target){
        var l=p.serverLevel();
        if(!CannonService.canOperate(l,p,e,target)||e.delivering||e.epoch==Long.MAX_VALUE||!p.getMainHandItem().is(Items.FLINT_AND_STEEL))return false;
        if(e.contents.stage()!=CannonLoad.Stage.LOADED){CannonService.tell(p,"incomplete");return false;}
        var before=e.contents;long epoch=e.epoch;var remainder=PowderKegItem.afterOneCharge(before.reserved().getFirst(),p.registryAccess());
        if(remainder.isEmpty())return false;
        var outputs=before.powderPaid()?List.of(remainder.get()):List.<ItemStack>of();
        var plan=BakingInventoryPlan.plan(BakingInventoryPlan.snapshot(p),p.getInventory().selected,p.getMainHandItem(),p.getOffhandItem(),outputs);
        if(plan.isEmpty()){CannonService.tell(p,"shot_room");return false;}
        var ball=new CannonballProjectile(CannonRegistry.PROJECTILE.get(),l);ball.initialize(p,e,CannonBallistics.configured());
        if(!ball.traceInitial(l).clear()){CannonService.tell(p,"shot_blocked");return false;}
        e.delivering=true;boolean done=false;
        try{
            done=plan.get().apply(p,()->{
                if(e.contents!=before||e.epoch!=epoch||!CannonService.canOperate(l,p,e,target))return false;
                // EntityJoinLevelEvent may cancel or reenter. The lock blocks cannon actions;
                // any callback inventory/authority/world edit is validated after admission.
                if(!l.addFreshEntity(ball)||ball.isRemoved()||l.getEntity(ball.getUUID())!=ball)return false;
                if(e.contents!=before||e.epoch!=epoch||!CannonService.canOperate(l,p,e,target)||!plan.get().matches(BakingInventoryPlan.snapshot(p))||!ball.traceInitial(l).clear())return false;
                e.contents=CannonLoad.empty();e.epoch++;CannonStructures.get(l).setDirty();ball.commit();return true;
            });
            if(!done){CannonService.tell(p,"shot_failed");return false;}
            p.getMainHandItem().hurtAndBreak(1,p,EquipmentSlot.MAINHAND);p.containerMenu.broadcastChanges();CannonActions.synchronize(l,e,false);
            var m=CannonModelSpace.muzzle(e.root,e.facing,e.aim.yaw(),e.aim.pitch());
            l.playSound(null,m.x,m.y,m.z,SoundEvents.GENERIC_EXPLODE,SoundSource.BLOCKS,2,.7f);
            l.sendParticles(ParticleTypes.SMOKE,m.x,m.y,m.z,16,.12,.12,.12,.05);
            l.sendParticles(ParticleTypes.FLAME,m.x,m.y,m.z,5,.08,.08,.08,.025);
            CannonService.tell(p,"fired");return true;
        }finally{if(!done)ball.discard();e.delivering=false;}
    }
    private CannonFiring(){}
}
