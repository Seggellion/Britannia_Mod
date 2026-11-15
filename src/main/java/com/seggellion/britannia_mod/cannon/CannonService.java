package com.seggellion.britannia_mod.cannon;

import com.seggellion.britannia_mod.appliance.*;
import com.seggellion.britannia_mod.baking.BakingInventoryPlan;
import com.seggellion.britannia_mod.mill.MillStructures;
import com.seggellion.britannia_mod.util.HouseUtil;
import java.util.*;
import java.util.function.Supplier;
import net.minecraft.core.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.event.EventHooks;
import static com.seggellion.britannia_mod.cannon.CannonStructures.*;

/** Narrow adapter over existing placement execution, house authority and inventory planning. */
public final class CannonService {
    private static final ThreadLocal<Integer> MUTATING=ThreadLocal.withInitial(()->0);
    private static final Map<ServerLevel,Integer> CURSOR=new WeakHashMap<>();
    private static final int STAGE_FLAGS=Block.UPDATE_KNOWN_SHAPE|Block.UPDATE_SUPPRESS_DROPS;
    private CannonService() {}
    public static boolean mutating(){return MUTATING.get()>0;}
    private static <T>T mutation(Supplier<T> f){MUTATING.set(MUTATING.get()+1);try{return f.get();}finally{MUTATING.set(MUTATING.get()-1);}}
    public static void tell(ServerPlayer p,String key,Object... args){p.displayClientMessage(Component.translatable("cannon.britannia_mod."+key,args),true);}
    public static boolean requestPlacement(ServerPlayer p,BlockPos support){
        // Vanilla pick reads blocks along the ray. Guard that traversal before calling it,
        // including forged hints that do not lie on the actual ray.
        if(!p.isAlive()||p.isSpectator()||!(p.getMainHandItem().getItem() instanceof CannonDeedItem)
                ||!ApplianceService.available(p.serverLevel(),support)||!loadedRay(p)||!(p.pick(p.blockInteractionRange(),1,false) instanceof BlockHitResult hit)
                ||!hit.getBlockPos().equals(support)||hit.getDirection()!=Direction.UP){tell(p,"target");return false;}
        return place(p,support,p.getDirection());
    }
    private static boolean loadedRay(ServerPlayer p){
        double range=p.blockInteractionRange();if(!Double.isFinite(range)||range<0||range>64)return false;
        var from=p.getEyePosition(1);var to=from.add(p.getViewVector(1).scale(range));
        return net.minecraft.world.level.BlockGetter.traverseBlocks(from,to,p,
                (actor,pos)->ApplianceService.available(actor.serverLevel(),pos)?null:Boolean.FALSE,actor->Boolean.TRUE);
    }
    public static boolean place(ServerPlayer p,BlockPos support,Direction facing){
        var l=p.serverLevel();var held=p.getMainHandItem();
        if(mutating()||!p.isAlive()||p.isSpectator()||!(held.getItem() instanceof CannonDeedItem)||held.getCount()!=1
                ||facing==null||!facing.getAxis().isHorizontal()||!p.canInteractWithBlock(support,.5)){tell(p,"target");return false;}
        var root=CannonGeometry.rootFromSupport(support,facing);var house=HouseUtil.enclosingStructure(l,root);var data=CannonStructures.get(l);
        if(data.quarantined()){tell(p,"quarantine");return false;}
        if(!CannonAuthorization.privilegedPlacement(p)&&(house==null||!p.getUUID().equals(house.getOwnerUuid()))){tell(p,"owner");return false;}
        var e=new Installation(UUID.randomUUID(),p.getUUID(),house==null?null:house.getHouseUuid(),root,facing);
        var refusal=preflight(l,p,e);if(refusal!=null){tell(p,refusal);return false;}
        var cells=CannonGeometry.cells(root,facing);var snapshots=new ArrayList<BlockSnapshot>();
        for(var pos:cells)snapshots.add(BlockSnapshot.create(l.dimension(),l,pos,Block.UPDATE_ALL));
        var expected=held.copy();boolean free=CannonAuthorization.creative(p);
        return mutation(()->{
            if(!data.add(e)){tell(p,"space");return false;}
            e.staging=true;var attempted=new HashSet<BlockPos>();
            var result=AppliancePlacementTransaction.execute(CannonGeometry.CELLS,0,new AppliancePlacementTransaction.Boundary(){
                public boolean stage(int part){
                    var pos=cells.get(part);attempted.add(pos);
                    if(!ApplianceService.available(l,pos)||!l.getBlockState(pos).isAir()||!l.setBlock(pos,state(e,part),STAGE_FLAGS))return false;
                    if(!(l.getBlockEntity(pos) instanceof CannonMemberBlockEntity be))return false;
                    be.initialize(e.id,e.root);return true;
                }
                public boolean initializeRoot(){return l.getBlockEntity(root) instanceof CannonBlockEntity;}
                public boolean verifyAll(){return data.byId(e.id)==e&&matchesAll(l,e)&&authorizedPlacement(l,p,e)&&supportValid(l,e)
                        &&entityClear(l,e)&&p.getMainHandItem()==held&&ItemStack.matches(held,expected)&&CannonAuthorization.creative(p)==free;}
                public boolean vetoed(){return CannonPlacementAuthorization.around(l,p,e,()->EventHooks.onMultiBlockPlace(p,snapshots,Direction.UP));}
                public boolean notifyNeighbors(){for(var pos:cells){if(!neighborReady(l,pos))return false;l.updateNeighborsAt(pos,CannonRegistry.CANNON.get());}return true;}
                public boolean rollback(){
                    boolean complete=true;
                    for(int i=CannonGeometry.CELLS-1;i>=0;i--){var pos=cells.get(i);if(!attempted.contains(pos))continue;
                        if(!ApplianceService.available(l,pos)){complete=false;continue;}
                        var be=l.getBlockEntity(pos);boolean unstamped=l.getBlockState(pos).equals(state(e,i))&&(be==null||be instanceof CannonMemberBlockEntity m&&m.installationId==null);
                        if(matches(l,e,i)||unstamped){if(neighborReady(l,pos))complete&=l.setBlock(pos,Blocks.AIR.defaultBlockState(),Block.UPDATE_ALL);else complete=false;}
                        else if(!l.getBlockState(pos).isAir()||be!=null)complete=false;
                    }return complete;
                }
            });
            e.staging=false;
            if(!result.success()){
                if(result.failureException()!=null||result.rollbackException()!=null)
                    com.mojang.logging.LogUtils.getLogger().warn("Cannon placement {} failed at {} (rollback complete: {})",e.id,result.failureStage(),result.rollbackComplete(),result.failureException()!=null?result.failureException():result.rollbackException());
                if(result.rollbackComplete())data.remove(e);
                else{e.status=Status.RECOVERY;e.pending.addAll(cells);data.setDirty();}
                tell(p,"refused");return false;
            }
            if(!free){e.deed=expected.copyWithCount(1);held.shrink(1);}
            e.status=Status.ACTIVE;data.setDirty();
            for(var pos:cells)l.sendBlockUpdated(pos,Blocks.AIR.defaultBlockState(),l.getBlockState(pos),Block.UPDATE_ALL);
            p.getInventory().setChanged();p.containerMenu.broadcastChanges();tell(p,"installed");return true;
        });
    }
    private static String preflight(ServerLevel l,ServerPlayer p,Installation e){
        // Availability is checked for every position before any block/BE read.
        for(var pos:CannonGeometry.notificationCells(e.root,e.facing))if(!ApplianceService.available(l,pos))return "loaded";
        if(!authorizedPlacement(l,p,e))return "owner";
        for(var pos:CannonStructures.claimCells(e))if(CannonStructures.get(l).at(pos)!=null||ApplianceStructures.get(l).claims(pos)||MillStructures.get(l).at(pos)!=null)return "space";
        for(var pos:CannonGeometry.cells(e.root,e.facing))if(!l.getBlockState(pos).isAir()||!l.getFluidState(pos).isEmpty()||l.getBlockEntity(pos)!=null)return "space";
        if(!supportValid(l,e))return "floor";
        if(!entityClear(l,e))return "entity";return null;
    }
    public static boolean authorizedPlacement(ServerLevel l,ServerPlayer p,Installation e){
        if(!p.isAlive()||p.isSpectator()||p.serverLevel()!=l)return false;
        var house=HouseUtil.enclosingStructure(l,e.root);
        if(!Objects.equals(e.house,house==null?null:house.getHouseUuid()))return false;
        for(var pos:CannonStructures.claimCells(e))if(!CannonAuthorization.placementCell(l,p,pos,house))return false;
        return true;
    }
    private static boolean entityClear(ServerLevel l,Installation e){return l.getEntities((net.minecraft.world.entity.Entity)null,CannonGeometry.reservation(e.root,e.facing),actor->!actor.isSpectator()&&!actor.isRemoved()).isEmpty();}
    private static boolean neighborReady(ServerLevel l,BlockPos pos){for(Direction d:Direction.values())if(!ApplianceService.available(l,pos.relative(d)))return false;return true;}
    public static boolean loaded(ServerLevel l,Installation e){
        return e.unloading.isEmpty()&&CannonStructures.claimCells(e).stream().allMatch(p->ApplianceService.available(l,p));
    }
    public static boolean supportValid(ServerLevel l,Installation e){
        for(var p:CannonGeometry.supports(e.root,e.facing))if(!ApplianceService.available(l,p)||l.getBlockEntity(p)!=null||!l.getBlockState(p).isFaceSturdy(l,p,Direction.UP))return false;return true;
    }
    public static BlockState state(Installation e,int part){return CannonRegistry.CANNON.get().defaultBlockState().setValue(CannonBlock.FACING,e.facing).setValue(CannonBlock.PART,part);}
    public static boolean matches(ServerLevel l,Installation e,int part){
        var pos=CannonGeometry.cell(e.root,e.facing,part);
        return ApplianceService.available(l,pos)&&l.getBlockState(pos).equals(state(e,part))
                &&l.getBlockEntity(pos) instanceof CannonMemberBlockEntity be&&e.id.equals(be.installationId)&&e.root.equals(be.root)
                &&(part!=0||be instanceof CannonBlockEntity);
    }
    public static boolean matchesAll(ServerLevel l,Installation e){for(int i=0;i<CannonGeometry.CELLS;i++)if(!matches(l,e,i))return false;return true;}
    private static boolean owned(ServerLevel l,Installation e,BlockPos pos){
        return l.getBlockState(pos).is(CannonRegistry.CANNON.get())&&l.getBlockEntity(pos) instanceof CannonMemberBlockEntity be
                &&e.id.equals(be.installationId)&&e.root.equals(be.root);
    }
    public static boolean canOperate(ServerLevel l,ServerPlayer p,Installation e,BlockPos target){
        return e!=null&&e.status==Status.ACTIVE&&!CannonStructures.get(l).quarantined()&&CannonStructures.get(l).byId(e.id)==e
                &&CannonStructures.get(l).at(target)==e&&p.canInteractWithBlock(target,0)&&loaded(l,e)&&matchesAll(l,e)&&supportValid(l,e)&&CannonAuthorization.envelope(l,p,e);
    }
    public static InteractionResult interact(ServerPlayer p,BlockPos pos){
        var e=CannonStructures.get(p.serverLevel()).at(pos);
        if(p.getMainHandItem().getItem() instanceof AxeItem)return CannonConfirmation.request(p,e,pos)?InteractionResult.CONSUME:InteractionResult.FAIL;
        if(!canOperate(p.serverLevel(),p,e,pos)){tell(p,e!=null&&e.status==Status.RECOVERY?"recovery":"unavailable");return InteractionResult.FAIL;}
        return CannonActions.interact(p,e,pos);
    }
    public static boolean recoverable(ServerLevel l,ServerPlayer p,Installation e,BlockPos target){
        if(e==null||!p.isAlive()||CannonStructures.get(l).quarantined()||CannonStructures.get(l).byId(e.id)!=e||e.staging||e.delivering
                ||!p.canInteractWithBlock(target,0)||!(p.getMainHandItem().getItem() instanceof AxeItem)||!CannonAuthorization.envelope(l,p,e))return false;
        if(e.status==Status.ACTIVE)return e.contents.isEmpty()&&canOperate(l,p,e,target);
        return e.status==Status.RECOVERY&&loaded(l,e);
    }
    public static boolean dismantle(ServerPlayer p,Installation e,BlockPos target,ItemStack tool,BlockState expected){
        var l=p.serverLevel();
        if(mutating()||!recoverable(l,p,e,target)||!ItemStack.matches(p.getMainHandItem(),tool)||!l.getBlockState(target).equals(expected))return false;
        var paid=e.deed.copy();var contents=e.contents;var outputs=new ArrayList<>(contents.paidInputs());outputs.add(paid);
        var plan=BakingInventoryPlan.plan(BakingInventoryPlan.snapshot(p),p.getInventory().selected,p.getMainHandItem(),p.getOffhandItem(),outputs);
        if(plan.isEmpty()){tell(p,"inventory");return false;}
        return mutation(()->{
            if(!recoverable(l,p,e,target))return false;
            if(e.status==Status.ACTIVE){e.status=Status.RECOVERY;e.pending.addAll(CannonGeometry.cells(e.root,e.facing));CannonStructures.get(l).setDirty();}
            cleanup(l,e);
            if(!e.pending.isEmpty()){tell(p,"waiting");return false;}
            e.delivering=true;
            try{
                boolean done=plan.get().apply(p,()->{
                    if(!CannonAuthorization.envelope(l,p,e)||CannonStructures.get(l).byId(e.id)!=e||!ItemStack.matches(e.deed,paid)||e.contents!=contents)return false;
                    e.deed=ItemStack.EMPTY;e.contents=CannonLoad.empty();CannonStructures.get(l).remove(e);return true;
                });
                tell(p,done?"returned":"inventory");return done;
            }finally{e.delivering=false;}
        });
    }
    public static void damageAt(ServerLevel l,BlockPos pos){
        if(mutating())return;var e=CannonStructures.get(l).at(pos);
        if(e!=null&&e.status==Status.ACTIVE&&!CannonStructures.get(l).quarantined()){
            e.status=Status.RECOVERY;e.pending.addAll(CannonGeometry.cells(e.root,e.facing));CannonStructures.get(l).setDirty();
            var house=HouseUtil.enclosingStructure(l,e.root);var owner=l.getServer().getPlayerList().getPlayer(house!=null&&e.house!=null&&e.house.equals(house.getHouseUuid())?house.getOwnerUuid():e.creator);
            if(owner!=null)tell(owner,"damaged",e.id.toString(),e.root.toShortString());
        }
    }
    public static void validateAt(ServerLevel l,BlockPos pos){var e=CannonStructures.get(l).at(pos);if(e!=null)validate(l,e);}
    private static void validate(ServerLevel l,Installation e){
        if(mutating()||e.staging||e.delivering||CannonStructures.get(l).quarantined())return;
        if(e.status==Status.PREPARING){e.status=Status.RECOVERY;e.pending.addAll(CannonGeometry.cells(e.root,e.facing));CannonStructures.get(l).setDirty();}
        if(e.status==Status.ACTIVE&&loaded(l,e)&&(!matchesAll(l,e)||!supportValid(l,e)))damageAt(l,e.root);
        if(e.status==Status.RECOVERY)mutation(()->{cleanup(l,e);if(e.pending.isEmpty()&&e.deed.isEmpty()&&e.contents.paidInputs().isEmpty())CannonStructures.get(l).remove(e);return true;});
    }
    private static void cleanup(ServerLevel l,Installation e){
        for(var pos:List.copyOf(e.pending)){
            if(e.unloading.contains(net.minecraft.world.level.ChunkPos.asLong(pos))||!ApplianceService.available(l,pos))continue;
            if(owned(l,e,pos)&&(!neighborReady(l,pos)||!l.setBlock(pos,Blocks.AIR.defaultBlockState(),Block.UPDATE_ALL)))continue;
            // Foreign replacements are retained; only UUID-stamped members are ours to remove.
            e.pending.remove(pos);CannonStructures.get(l).setDirty();
        }
    }
    public static void tick(ServerLevel l){
        var data=CannonStructures.get(l);if(data.quarantined())return;var rows=new ArrayList<>(data.all());if(rows.isEmpty())return;
        int start=CURSOR.getOrDefault(l,0)%rows.size(),n=Math.min(8,rows.size());
        for(int i=0;i<n;i++)validate(l,rows.get((start+i)%rows.size()));CURSOR.put(l,(start+n)%rows.size());
    }
    public static void chunk(ServerLevel l,net.minecraft.world.level.ChunkPos p,boolean loading){
        for(var e:CannonStructures.get(l).inChunk(p)){if(loading)e.unloading.remove(p.toLong());else e.unloading.add(p.toLong());}
    }
}
