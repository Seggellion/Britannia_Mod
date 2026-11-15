package com.seggellion.britannia_mod.cannon.pile;

import java.util.*;
import com.seggellion.britannia_mod.cannon.*;
import com.seggellion.britannia_mod.baking.*;
import com.seggellion.britannia_mod.grabbyhands.*;
import com.seggellion.britannia_mod.grabbyhands.destruction.*;
import com.seggellion.britannia_mod.network.ClientNetworkDispatch;
import com.seggellion.britannia_mod.network.payload.grabby.S2COpenGrabbyDestructionPromptPayload;
import net.minecraft.core.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.SupportType;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.common.*;
import net.neoforged.neoforge.common.util.*;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

/** Exact one-cell transactions, sharing the established geography, press, inventory and debt systems. */
public final class CannonPileService {
    private static final class Stage {
        final ServerPlayer actor;final CannonPileBlockEntity host;final CannonPileContents previous,next;final BlockState before,after;final long revision;
        boolean committed;
        Stage(ServerPlayer actor,CannonPileBlockEntity host,CannonPileContents previous,CannonPileContents next,BlockState before,BlockState after){this.actor=actor;this.host=host;this.previous=previous;this.next=next;this.before=before;this.after=after;revision=host.epoch;}
    }
    private static final ThreadLocal<Stage> STAGING=new ThreadLocal<>();
    private CannonPileService(){}
    public static boolean actor(ServerPlayer p){return !(p instanceof FakePlayer)&&p.isAlive()&&!p.isSpectator()&&p.server.getPlayerList().getPlayer(p.getUUID())==p;}
    public static boolean available(ServerLevel l,BlockPos p){return !l.isOutsideBuildHeight(p)&&l.getChunkSource().getChunkNow(p.getX()>>4,p.getZ()>>4)!=null;}
    public static CannonPileBlockEntity at(ServerLevel l,BlockPos p){return available(l,p)&&l.getBlockState(p).is(CannonRegistry.PILE.get())&&l.getBlockEntity(p) instanceof CannonPileBlockEntity be?be:null;}
    public static void tell(ServerPlayer p,String key){p.displayClientMessage(Component.translatable("cannon.britannia_mod.pile_"+key),true);}
    public static boolean physical(ServerPlayer p,BlockHitResult hit){
        if(!actor(p)||!available(p.serverLevel(),hit.getBlockPos())||!p.canInteractWithBlock(hit.getBlockPos(),0))return false;
        var eye=p.getEyePosition();var end=eye.add(p.getLookAngle().scale(p.blockInteractionRange()));
        int x0=((int)Math.floor(Math.min(eye.x,end.x)))>>4,x1=((int)Math.floor(Math.max(eye.x,end.x)))>>4;
        int z0=((int)Math.floor(Math.min(eye.z,end.z)))>>4,z1=((int)Math.floor(Math.max(eye.z,end.z)))>>4;
        if((long)(x1-x0+1)*(z1-z0+1)>64)return false;
        for(int x=x0;x<=x1;x++)for(int z=z0;z<=z1;z++)if(p.serverLevel().getChunkSource().getChunkNow(x,z)==null)return false;
        return p.pick(p.blockInteractionRange(),1,false) instanceof BlockHitResult actual&&actual.getBlockPos().equals(hit.getBlockPos())&&actual.getDirection()==hit.getDirection()&&actual.getLocation().distanceToSqr(hit.getLocation())<.25;
    }

    public static boolean supported(ServerLevel l,BlockPos pos){var below=pos.below();return available(l,below)&&l.getBlockState(below).isFaceSturdy(l,below,Direction.UP,SupportType.FULL);}
    private static boolean clear(ServerLevel l,BlockPos pos,BlockState state){
        for(var q:BlockPos.betweenClosed(pos.offset(-1,-1,-1),pos.offset(1,1,1)))if(!l.isOutsideBuildHeight(q)&&!available(l,q))return false;
        return FlourBagService.clear(l,pos,CannonPileGeometry.shape(state.getValue(CannonPileBlock.COUNT),state.getValue(CannonPileBlock.FACING)));
    }
    /** Staged inputs are still owned by the hand until inventory commit, including saves/removal callbacks. */
    static CannonPileContents recoverable(CannonPileBlockEntity be){var s=STAGING.get();return s!=null&&s.host==be&&!s.committed?s.previous:be.contents;}
    public static boolean permitsPlace(BlockEvent.EntityPlaceEvent event,ServerPlayer p){
        var s=STAGING.get();return s!=null&&!s.committed&&s.actor==p&&!(event instanceof BlockEvent.EntityMultiPlaceEvent)&&event.getEntity()==p&&event.getLevel()==p.serverLevel()
                &&event.getPos().equals(s.host.getBlockPos())&&at(p.serverLevel(),event.getPos())==s.host&&p.serverLevel().getBlockState(event.getPos()).equals(s.after)
                &&s.host.contents.matches(s.next)&&CannonPileAuthorization.allowed(p,event.getPos());
    }
    public static boolean use(ServerPlayer p,BlockHitResult hit){
        if(!physical(p,hit)||STAGING.get()!=null)return false;var l=p.serverLevel();var existing=at(l,hit.getBlockPos());
        if(CannonLoad.isIronBall(p.getMainHandItem()))return place(p,hit,existing);
        if(existing==null)return false;
        if(GrabbyGesture.isPickupGesture(p.isShiftKeyDown(),p.getMainHandItem(),p.getOffhandItem()))return pickup(p,hit,existing);
        if(GrabbyAxes.isAxe(p.getMainHandItem()))return requestAxe(p,hit,existing);
        tell(p,"controls");return false;
    }
    private static boolean place(ServerPlayer p,BlockHitResult hit,CannonPileBlockEntity existing){
        var l=p.serverLevel();var held=p.getMainHandItem();
        if(held.getCount()!=1||held.getMaxStackSize()!=1){tell(p,"invalid");return false;}
        if(existing!=null&&(!existing.valid()||!CannonPileSources.live(existing))){tell(p,"invalid");return false;}
        if(existing!=null&&existing.contents.count()==4){tell(p,"full");return false;}
        if(existing==null&&hit.getDirection()!=Direction.UP){tell(p,"support");return false;}
        var pos=existing==null?hit.getBlockPos().above():existing.getBlockPos();
        if(!available(l,pos)||!CannonPileAuthorization.allowed(p,pos)){tell(p,"protected");return false;}
        if(existing==null&&(!l.getBlockState(pos).isAir()||l.getBlockEntity(pos)!=null||!l.getFluidState(pos).isEmpty())){tell(p,"space");return false;}
        if(!supported(l,pos)){tell(p,"support");return false;}
        try(var guard=GrabbyMutationGuard.claim(l,pos)){
            if(!guard.held())return false;
            if(existing!=null&&(at(l,pos)!=existing||!existing.valid()||!CannonPileSources.live(existing)))return false;
            boolean free=p.hasInfiniteMaterials();
            var previous=existing==null?CannonPileContents.empty():existing.contents;
            var next=previous.append(held,!free).orElseThrow();var old=l.getBlockState(pos);
            var placed=CannonRegistry.PILE.get().defaultBlockState().setValue(CannonPileBlock.COUNT,next.count()).setValue(CannonPileBlock.FACING,existing==null?p.getDirection().getOpposite():old.getValue(CannonPileBlock.FACING));
            if(!clear(l,pos,placed)){tell(p,"space");return false;}
            var main=free?held.copy():ItemStack.EMPTY;
            var plan=BakingInventoryPlan.plan(BakingInventoryPlan.snapshot(p),p.getInventory().selected,main,p.getOffhandItem(),List.of()).orElseThrow();
            var view=p.position();var look=p.getLookAngle();
            var snapshot=BlockSnapshot.create(l.dimension(),l,pos,Block.UPDATE_ALL);
            if(existing==null&&!l.setBlock(pos,placed,Block.UPDATE_KNOWN_SHAPE|Block.UPDATE_SUPPRESS_DROPS))return false;
            var be=at(l,pos);if(be==null)return false;if(existing==null)be.placer=p.getUUID();
            var stage=new Stage(p,be,previous,next,old,placed);STAGING.set(stage);
            try{
                be.contents(next,stage.revision+1);if(existing!=null&&!l.setBlock(pos,placed,Block.UPDATE_KNOWN_SHAPE|Block.UPDATE_SUPPRESS_DROPS))return false;
                var event=new BlockEvent.EntityPlaceEvent(snapshot,l.getBlockState(hit.getBlockPos()),p);NeoForge.EVENT_BUS.post(event);
                if(event.isCanceled()||!plan.apply(p,()->actor(p)&&p.hasInfiniteMaterials()==free&&p.position().equals(view)&&p.getLookAngle().equals(look)&&p.canInteractWithBlock(hit.getBlockPos(),0)&&CannonPileAuthorization.allowed(p,pos)&&at(l,pos)==be&&be.contents.matches(next)&&be.epoch==stage.revision+1
                        &&l.getBlockState(pos).equals(placed)&&supported(l,pos)&&clear(l,pos,placed)&&(existing!=null?CannonPileSources.live(be):CannonPileSources.activate(l,pos,be.id)),()->stage.committed=true)){tell(p,"refused");return false;}
            }catch(RuntimeException failure){if(!stage.committed)return false;}
            finally{
                try{if(!stage.committed&&at(l,pos)==be&&be.contents.matches(next)){
                    if(existing==null)CannonPileSources.retire(be);
                    be.contents(previous,stage.revision);
                    l.setBlock(pos,old,Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE|Block.UPDATE_SUPPRESS_DROPS);
                }}finally{STAGING.remove();}
            }
            l.sendBlockUpdated(pos,old,placed,Block.UPDATE_ALL);l.updateNeighborsAt(pos,placed.getBlock());tell(p,"placed");return true;
        }
    }
    private static boolean breakVeto(ServerPlayer p,CannonPileBlockEntity be){
        if(!be.valid()||!CannonPileSources.live(be)||!CannonPileAuthorization.allowed(p,be.getBlockPos()))return false;
        var event=new BlockEvent.BreakEvent(p.serverLevel(),be.getBlockPos(),be.getBlockState(),p);
        return CannonPileAuthorization.around(event,()->!NeoForge.EVENT_BUS.post(event).isCanceled());
    }
    private static boolean same(ServerPlayer p,CannonPileBlockEntity be,UUID id,long epoch,CannonPileContents contents,BlockState state){
        return actor(p)&&at(p.serverLevel(),be.getBlockPos())==be&&be.id.equals(id)&&be.epoch==epoch&&be.contents.matches(contents)&&be.getBlockState().equals(state)&&be.valid()&&CannonPileSources.live(be)&&CannonPileAuthorization.allowed(p,be.getBlockPos());
    }
    private static boolean pickup(ServerPlayer p,BlockHitResult hit,CannonPileBlockEntity be){
        var l=p.serverLevel();var pos=be.getBlockPos();
        try(var guard=GrabbyMutationGuard.claim(l,pos)){
            if(!guard.held()||!be.valid()||!CannonPileSources.live(be))return false;var contents=be.contents;var state=be.getBlockState();var id=be.id;long epoch=be.epoch;
            var plan=BakingInventoryPlan.plan(BakingInventoryPlan.snapshot(p),p.getInventory().selected,p.getMainHandItem(),p.getOffhandItem(),contents.paid());
            if(plan.isEmpty()){tell(p,"room");return false;}
            if(!breakVeto(p,be)){tell(p,"protected");return false;}
            boolean[] claimed={false},committed={false};
            try{
                if(!plan.get().apply(p,()->{
                    if(!physical(p,hit)||!GrabbyGesture.isPickupGesture(p.isShiftKeyDown(),p.getMainHandItem(),p.getOffhandItem())||!same(p,be,id,epoch,contents,state))return false;
                    if(!CannonPileSources.retire(be))return false;be.detach();claimed[0]=true;return true;
                },()->committed[0]=true))return false;
            }catch(RuntimeException notificationFailure){if(!committed[0])return false;}
            finally{if(claimed[0]&&!committed[0]&&at(l,pos)==be){CannonPileSources.activate(l,pos,id);be.contents(contents,epoch);}}
            if(at(l,pos)==be)l.setBlock(pos,Blocks.AIR.defaultBlockState(),Block.UPDATE_ALL);
            tell(p,"picked_up");return true;
        }
    }
    private static boolean requestAxe(ServerPlayer p,BlockHitResult hit,CannonPileBlockEntity be){
        if(!physical(p,hit)||!be.valid()||!CannonPileSources.live(be)||!CannonPileAuthorization.allowed(p,be.getBlockPos())){tell(p,"protected");return false;}
        if(!NetworkRegistry.hasChannel(p.connection,S2COpenGrabbyDestructionPromptPayload.TYPE_ID))return false;
        var target=new GrabbyDestructionSession.PileTarget(p.level().dimension(),be.id,be.getBlockPos(),be.epoch);
        var session=GrabbyDestructionSessions.issuePile(p.getUUID(),be.getBlockPos(),be.getBlockState(),p.getMainHandItem(),target,System.currentTimeMillis());
        ClientNetworkDispatch.openGrabbyDestructionPrompt(p,session.sessionId(),CannonRegistry.PILE.get().getName().getString(),be.contents.paid().size());return true;
    }
    public static boolean confirm(ServerPlayer p,GrabbyDestructionSession session){
        var target=session.pile();if(target==null||!session.belongsTo(p.getUUID())||!p.level().dimension().equals(target.dimension())||!session.toolUnchanged(p.getMainHandItem())||!GrabbyAxes.isAxe(p.getMainHandItem()))return false;
        var be=at(p.serverLevel(),target.root());if(be==null||!target.id().equals(be.id)||target.revision()!=be.epoch||!session.stateUnchanged(be.getBlockState()))return false;
        return destroy(p,be);
    }
    public static boolean destroy(ServerPlayer p,CannonPileBlockEntity be){
        if(STAGING.get()!=null||!actor(p)||!p.canInteractWithBlock(be.getBlockPos(),0))return false;
        var l=p.serverLevel();var pos=be.getBlockPos();
        try(var guard=GrabbyMutationGuard.claim(l,pos)){
            if(!guard.held()||!be.valid()||!CannonPileSources.live(be))return false;var contents=be.contents;var state=be.getBlockState();var id=be.id;long epoch=be.epoch;var tool=p.getMainHandItem().copy();
            if(!breakVeto(p,be)||!same(p,be,id,epoch,contents,state)||!ItemStack.matches(tool,p.getMainHandItem()))return false;
            recover(be);if(at(l,pos)==be)l.setBlock(pos,Blocks.AIR.defaultBlockState(),Block.UPDATE_ALL);
            if(!p.isCreative()&&!tool.isEmpty())GrabbyActor.of(p).damageTool();return true;
        }
    }
    public static void recover(CannonPileBlockEntity be){
        if(!(be.getLevel() instanceof ServerLevel l))return;var pos=be.getBlockPos();var house=com.seggellion.britannia_mod.util.HouseUtil.enclosingStructure(l,pos);
        UUID owner=house!=null&&house.getOwnerUuid()!=null?house.getOwnerUuid():be.placer;
        var stage=STAGING.get();if(stage!=null&&stage.host==be&&!stage.committed&&stage.previous.count()==0){CannonPileSources.retire(be);be.detach();return;}
        if(be.invalid!=null||!CannonPileSources.live(be)){if(be.invalid!=null||be.contents.count()>0)BakingRecovery.get(l).retainPileEvidence(be.id,pos,owner,be.invalid!=null?be.invalid:be.contents.save(l.registryAccess()));CannonPileSources.retire(be);be.detach();return;}
        var paid=recoverable(be).paid();if(!paid.isEmpty()&&!BakingRecovery.get(l).retainPile(be.id,pos,owner,paid))throw new IllegalStateException("Pile recovery identity conflict");CannonPileSources.retire(be);be.detach();
    }
    public static void supportChanged(ServerLevel l,BlockPos pos){
        var be=at(l,pos);if(be==null||!be.valid())return;if(!CannonPileSources.live(be)){recover(be);l.setBlock(pos,Blocks.AIR.defaultBlockState(),Block.UPDATE_ALL);return;}if(!available(l,pos.below())){l.scheduleTick(pos,CannonRegistry.PILE.get(),20);return;}if(supported(l,pos))return;
        try(var guard=GrabbyMutationGuard.claim(l,pos)){if(!guard.held()){l.scheduleTick(pos,CannonRegistry.PILE.get(),1);return;}recover(be);l.setBlock(pos,Blocks.AIR.defaultBlockState(),Block.UPDATE_ALL);}
    }
}
