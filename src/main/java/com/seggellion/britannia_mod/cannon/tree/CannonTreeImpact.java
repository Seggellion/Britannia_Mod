package com.seggellion.britannia_mod.cannon.tree;

import java.util.*;
import com.seggellion.britannia_mod.appliance.ApplianceRegistry;
import com.seggellion.britannia_mod.baking.BakingInventoryPlan;
import com.seggellion.britannia_mod.cannon.CannonballProjectile;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.level.BlockEvent;

/** One bounded server transaction. No destroyBlock, vanilla drops, loose outputs or axe lifecycle. */
public final class CannonTreeImpact {
    private CannonTreeImpact(){}
    public enum Result { CONVERTED, INELIGIBLE, UNKNOWN, UNAVAILABLE, PROTECTED, NO_ROOM, CHANGED, BUSY, FAILED }
    private static final Set<ServerLevel> ACTIVE=Collections.newSetFromMap(new IdentityHashMap<>());
    public static boolean actor(ServerLevel level,ServerPlayer p){
        return p!=null&&!(p instanceof FakePlayer)&&p.isAlive()&&!p.isSpectator()&&!p.isCreative()
                &&p.serverLevel()==level&&level.getServer().getPlayerList().getPlayer(p.getUUID())==p;
    }
    public static Result hit(CannonballProjectile projectile,BlockPos hit){
        if(!(projectile.level() instanceof ServerLevel level)||!projectile.treeEligible()
                ||!(projectile.getOwner() instanceof ServerPlayer p)||!actor(level,p))return Result.INELIGIBLE;
        var tree=CannonTreeProvenance.at(level,hit);if(tree==null)return Result.UNKNOWN;
        if(!ACTIVE.add(level))return Result.BUSY;
        try{return convert(level,p,tree);}finally{ACTIVE.remove(level);}
    }
    /** Also used by administrator preview. Every halo read is preceded by a loaded-chunk check. */
    public static boolean isolated(ServerLevel level,CannonTree tree){
        for(var p:tree.members().keySet())for(var q:CannonTree.neighbors(p)){
            if(tree.members().containsKey(q))continue;
            if(level.isOutsideBuildHeight(q)||!level.getWorldBorder().isWithinBounds(q)
                    ||level.getChunkSource().getChunkNow(q.getX()>>4,q.getZ()>>4)==null)return false;
            var state=level.getBlockState(q);
            // Soil/support below the root plane remains; attached foliage, structures, fluids and decorations refuse.
            if(q.getY()<tree.root().getY()) {
                if(state.hasBlockEntity()||!state.getFluidState().isEmpty()||state.is(net.minecraft.tags.BlockTags.LOGS)
                        ||state.is(net.minecraft.tags.BlockTags.LEAVES)||(!state.isAir()&&!state.isCollisionShapeFullBlock(level,q)))return false;
                continue;
            }
            if(!state.isAir())return false;
        }
        return true;
    }
    private static boolean permitted(ServerLevel level,ServerPlayer p,CannonTree tree){
        if(!actor(level,p))return false;
        for(var pos:tree.members().keySet())if(!CannonTreeAuthorization.cell(level,p,pos))return false;
        return true;
    }
    private static Result convert(ServerLevel level,ServerPlayer p,CannonTree tree){
        if(!CannonTreeProvenance.intact(level,tree)||!isolated(level,tree))return Result.UNAVAILABLE;
        if(!permitted(level,p,tree))return Result.PROTECTED;
        var slots=BakingInventoryPlan.snapshot(p);int selected=p.getInventory().selected;
        var plan=BakingInventoryPlan.plan(slots,selected,p.getMainHandItem(),p.getOffhandItem(),List.of(new ItemStack(ApplianceRegistry.TINDER.get(),tree.yield())));
        if(plan.isEmpty())return Result.NO_ROOM;
        var before=new LinkedHashMap<BlockPos,BlockState>();
        tree.members().keySet().stream().sorted().forEach(pos->before.put(pos,level.getBlockState(pos)));
        try{
            for(var e:before.entrySet()){
                var event=new BlockEvent.BreakEvent(level,e.getKey(),e.getValue(),p);
                if(!CannonTreeAuthorization.around(event,()->!NeoForge.EVENT_BUS.post(event).isCanceled()))return Result.PROTECTED;
            }
        }catch(RuntimeException vetoFailure){return Result.FAILED;}
        // All callbacks have returned. A late veto, ownership/mode/inventory edit or nested impact cannot commit.
        if(!permitted(level,p,tree)||!CannonTreeProvenance.intact(level,tree)||!isolated(level,tree)
                ||p.getInventory().selected!=selected||!plan.get().matches(BakingInventoryPlan.snapshot(p))
                ||before.entrySet().stream().anyMatch(e->!level.getBlockState(e.getKey()).equals(e.getValue())))return Result.CHANGED;
        var removed=new ArrayList<BlockPos>();boolean paid=false;
        try{
            for(var e:before.entrySet()){
                if(!level.getBlockState(e.getKey()).equals(e.getValue()))return Result.CHANGED;
                // Suppress neighbor-driven secondary removals and loot. Client updates still go through the normal level API.
                boolean changed=level.setBlock(e.getKey(),Blocks.AIR.defaultBlockState(),Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE|Block.UPDATE_SUPPRESS_DROPS);
                if(level.getBlockState(e.getKey()).isAir())removed.add(e.getKey());
                if(!changed||!level.getBlockState(e.getKey()).isAir())return Result.FAILED;
            }
            if(!actor(level,p)||!permitted(level,p,tree)||removed.stream().anyMatch(pos->!level.getBlockState(pos).isAir())
                    ||!plan.get().apply(p))return Result.CHANGED;
            paid=true;CannonTreeProvenance.forget(level,tree);return Result.CONVERTED;
        }catch(RuntimeException mutationFailure){
            // Menu synchronization occurs after the inventory write. A notification failure must
            // never restore the source behind an already delivered complete payout.
            if(removed.size()==before.size()&&matches(plan.get().result(),BakingInventoryPlan.snapshot(p))){
                paid=true;CannonTreeProvenance.forget(level,tree);return Result.CONVERTED;
            }
            return Result.FAILED;
        }
        finally{
            if(!paid){
                // Only restore our own empty cells; never overwrite foreign callback edits. Proof remains invalidated.
                for(var pos:removed)if(level.getBlockState(pos).isAir())level.setBlock(pos,before.get(pos),Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE|Block.UPDATE_SUPPRESS_DROPS);
            }
        }
    }
    private static boolean matches(List<ItemStack> expected,List<ItemStack> actual){
        if(expected.size()!=actual.size())return false;for(int i=0;i<expected.size();i++)if(!ItemStack.matches(expected.get(i),actual.get(i)))return false;return true;
    }
}
