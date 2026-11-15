package com.seggellion.britannia_mod.gametest;

import com.seggellion.britannia_mod.cannon.*;
import com.seggellion.britannia_mod.grabbyhands.destruction.*;
import com.seggellion.britannia_mod.structure.StructureRegionManager;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.phys.*;
import net.neoforged.bus.api.*;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.gametest.*;
import static com.seggellion.britannia_mod.gametest.CannonTestWorld.check;

@GameTestHolder("britannia_cannon_c03") @PrefixGameTestTemplate(false)
public final class CannonPlacementGameTests {
    private static int serial;
    static CannonTestWorld fixture(GameTestHelper h,Direction f,boolean owned){
        check(com.seggellion.britannia_mod.server.auth.ServerAuthRegistry.credentials(h.getLevel().getServer()).isEmpty(),"No external-service credentials permitted");
        var p=ManagedResourceTestPlayers.survival(h.getLevel(),"c03-owner");p.setGameMode(GameType.ADVENTURE);p.getInventory().clearContent();CannonTestWorld.negotiate(p);
        return new CannonTestWorld(h.getLevel(),new BlockPos(520015+(++serial)*64,100,520015),f,p,owned);
    }
    static int deeds(ServerPlayer p){return com.seggellion.britannia_mod.baking.BakingInventoryPlan.snapshot(p).stream().filter(s->s.is(CannonRegistry.deed())).mapToInt(ItemStack::getCount).sum();}
    static GrabbyDestructionSession prompt(CannonTestWorld f,ServerPlayer p,CannonStructures.Installation e){
        f.axe(p);check(CannonConfirmation.request(p,e,f.support),"No authorized axe question");return GrabbyDestructionSessions.pending(p.getUUID()).orElseThrow();
    }
    static void confirm(ServerPlayer p,GrabbyDestructionSession s){GrabbyDestructionService.confirm(p,s.sessionId());}
    static void intact(CannonTestWorld f,CannonStructures.Installation e){check(e.status==CannonStructures.Status.ACTIVE&&CannonService.matchesAll(f.level,e),"Intact cannon changed");}
    @GameTest(template="appliance_empty",timeoutTicks=150)
    public static void paidDeedAllFourFacingsAndConfirmedExactReturnOnce(GameTestHelper h){
        for(var facing:Direction.Plane.HORIZONTAL)try(var f=fixture(h,facing,true)){
            var e=f.install();check(f.owner.getMainHandItem().isEmpty()&&ItemStack.matches(f.paid,e.paidDeed()),"Incorrect paid receipt");
            var saved=CannonStructures.get(f.level).save(new CompoundTag(),f.level.registryAccess());
            var restored=CannonStructures.load(saved,f.level.registryAccess());check(!restored.quarantined()&&ItemStack.matches(f.paid,restored.byId(e.id).paidDeed()),"Receipt components did not persist");
            var s=prompt(f,f.owner,e);confirm(f.owner,s);check(CannonStructures.get(f.level).byId(e.id)==null&&deeds(f.owner)==1,"No exact single deed return");
            check(com.seggellion.britannia_mod.baking.BakingInventoryPlan.snapshot(f.owner).stream().anyMatch(x->ItemStack.matches(x,f.paid)),"Refund changed components");confirm(f.owner,s);check(deeds(f.owner)==1,"Replay paid twice");
            for(var cell:CannonGeometry.cells(e.root,e.facing))check(f.level.getBlockState(cell).isAir(),"Dismantle left a member");
        }h.succeed();
    }
    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void ordinaryUnclaimedDeniedCreativeFreeAndSurvivalAdminPaid(GameTestHelper h){
        try(var f=fixture(h,Direction.NORTH,false)){
            check(!CannonService.requestPlacement(f.owner,f.support)&&ItemStack.matches(f.paid,f.owner.getMainHandItem()),"Ordinary player placed outside a plot");
            f.owner.setGameMode(GameType.CREATIVE);var e=f.install();check(e.paidDeed().isEmpty()&&ItemStack.matches(f.paid,f.owner.getMainHandItem()),"Creative spent a deed or created a receipt");
            var s=prompt(f,f.owner,e);confirm(f.owner,s);check(deeds(f.owner)==0,"Creative dismantle minted a deed");
        }
        try(var f=fixture(h,Direction.EAST,false)){
            f.level.getServer().getPlayerList().getOps().add(new net.minecraft.server.players.ServerOpListEntry(f.owner.getGameProfile(),2,false));
            try{check(com.seggellion.britannia_mod.appliance.ApplianceAuthorization.isAdmin(f.owner),"Fixture is not administrator");var e=f.install();check(ItemStack.matches(f.paid,e.paidDeed())&&deeds(f.owner)==0,"Survival administrator did not pay");}
            finally{f.level.getServer().getPlayerList().getOps().remove(f.owner.getGameProfile());}
        }h.succeed();
    }
    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void currentHouseOwnerInheritsAndOldConfirmationBecomesInvalid(GameTestHelper h){
        try(var f=fixture(h,Direction.SOUTH,true)){
            var e=f.install();var old=prompt(f,f.owner,e);var buyer=f.guest("c03-buyer");buyer.setGameMode(GameType.ADVENTURE);f.transfer(buyer);
            confirm(f.owner,old);intact(f,e);check(deeds(f.owner)==0&&!CannonConfirmation.request(f.owner,e,f.support),"Former owner reclaimed after sale");
            f.owner.setGameMode(GameType.CREATIVE);check(!CannonAuthorization.owns(f.level,f.owner,e),"Creative stole buyer's cannon");
            f.owner.teleportTo(f.root.getX()+12,100,f.root.getZ()+12);var s=prompt(f,buyer,e);confirm(buyer,s);check(deeds(buyer)==1&&deeds(f.owner)==0,"Buyer did not inherit exact recovery");
        }h.succeed();
    }
    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void fullClearanceFluidsFloorEntitiesAndHouseBoundaryRejectWithoutPayment(GameTestHelper h){
        try(var f=fixture(h,Direction.NORTH,true)){
            for(var pos:List.of(f.root.north(),f.root.above(2),f.root.south(4).east())){
                f.level.setBlock(pos,Blocks.STONE.defaultBlockState(),3);check(!CannonService.requestPlacement(f.owner,f.support),"Reserved cell overlap accepted");f.level.setBlock(pos,Blocks.AIR.defaultBlockState(),3);
            }
            f.level.setBlock(f.root.above(2),Blocks.WATER.defaultBlockState(),Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE);check(!CannonService.requestPlacement(f.owner,f.support),"Fluid accepted");f.level.setBlock(f.root.above(2),Blocks.AIR.defaultBlockState(),Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE);
            var floor=CannonGeometry.supports(f.root,f.facing).getFirst();f.level.setBlock(floor,Blocks.CHEST.defaultBlockState(),3);check(!CannonService.requestPlacement(f.owner,f.support),"Container floor accepted");f.level.setBlock(floor,Blocks.STONE.defaultBlockState(),3);
            var entity=new ItemEntity(f.level,f.root.getX()+.5,101,f.root.getZ()+.5,new ItemStack(Items.STONE));f.level.addFreshEntity(entity);check(!CannonService.requestPlacement(f.owner,f.support),"Entity overlap accepted");entity.discard();
            StructureRegionManager.unregisterStructure(f.house);check(!CannonService.requestPlacement(f.owner,f.support),"Missing plot accepted");
            check(ItemStack.matches(f.paid,f.owner.getMainHandItem())&&CannonStructures.get(f.level).at(f.root)==null,"Failed preflight consumed deed or reserved space");
        }h.succeed();
    }
    public static final class Veto {
        final CannonTestWorld f;final boolean replace,transfer;int calls;
        Veto(CannonTestWorld f,boolean replace,boolean transfer){this.f=f;this.replace=replace;this.transfer=transfer;}
        @SubscribeEvent(priority=EventPriority.LOWEST) public void place(BlockEvent.EntityPlaceEvent ev){
            if(ev.getLevel()!=f.level||!(ev instanceof BlockEvent.EntityMultiPlaceEvent m)||m.getReplacedBlockSnapshots().stream().noneMatch(s->s.getPos().equals(f.root)))return;
            calls++;check(m.getReplacedBlockSnapshots().size()==36,"Aggregate event omitted members");
            if(replace)f.level.setBlock(f.root.east(),Blocks.DIAMOND_BLOCK.defaultBlockState(),3);
            if(transfer){StructureRegionManager.unregisterStructure(f.house);f.house=CannonTestWorld.registerHouse(f.level,UUID.randomUUID(),f.house.getHouseUuid(),f.root);}
            else ev.setCanceled(true);
        }
    }
    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void aggregateVetoAndChangedOwnerRollbackWithoutSpending(GameTestHelper h){
        for(boolean transfer:new boolean[]{false,true})try(var f=fixture(h,Direction.NORTH,true)){
            var v=new Veto(f,false,transfer);NeoForge.EVENT_BUS.register(v);
            try{check(!CannonService.requestPlacement(f.owner,f.support)&&v.calls==1,"Outer veto/fresh ownership ignored");}
            finally{NeoForge.EVENT_BUS.unregister(v);}
            check(ItemStack.matches(f.paid,f.owner.getMainHandItem())&&CannonStructures.get(f.level).at(f.root)==null,"Failed transaction spent or retained claims");
            for(var pos:CannonGeometry.cells(f.root,f.facing))check(f.level.getBlockState(pos).isAir(),"Partial placement leaked");
        }h.succeed();
    }
    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void callbackForeignReplacementIsRetainedAndNeverCreatesPaidClaim(GameTestHelper h){
        try(var f=fixture(h,Direction.NORTH,true)){
            var v=new Veto(f,true,false);NeoForge.EVENT_BUS.register(v);try{check(!CannonService.requestPlacement(f.owner,f.support),"Veto accepted");}finally{NeoForge.EVENT_BUS.unregister(v);}
            CannonService.tick(f.level);check(f.level.getBlockState(f.root.east()).is(Blocks.DIAMOND_BLOCK),"Rollback deleted a foreign block");
            check(ItemStack.matches(f.paid,f.owner.getMainHandItem())&&CannonStructures.get(f.level).at(f.root)==null,"Unpaid transaction generated refund credit");
        }h.succeed();
    }
    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void strangerChangedToolCancelAndFullInventoryCannotDismantle(GameTestHelper h){
        try(var f=fixture(h,Direction.WEST,true)){
            var e=f.install();var stranger=f.guest("c03-stranger");f.axe(stranger);check(!CannonConfirmation.request(stranger,e,f.support),"Stranger got prompt");
            var s=prompt(f,f.owner,e);confirm(stranger,s);intact(f,e);f.owner.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.DIAMOND_AXE));confirm(f.owner,s);intact(f,e);
            s=prompt(f,f.owner,e);check(GrabbyDestructionSessions.cancelAppliance(f.owner.getUUID(),s.sessionId()),"Cancel refused");confirm(f.owner,s);intact(f,e);
            for(int i=1;i<36;i++)f.owner.getInventory().setItem(i,new ItemStack(Items.STONE,64));f.owner.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(Items.STONE,64));
            s=prompt(f,f.owner,e);confirm(f.owner,s);intact(f,e);check(deeds(f.owner)==0,"Full inventory duplicated deed");
        }h.succeed();
    }
    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void damageLeavesProtectedSavedClaimThenOwnerRecoversOnceKeepingForeignBlock(GameTestHelper h){
        try(var f=fixture(h,Direction.NORTH,true)){
            var e=f.install();var foreign=f.root.east();f.level.setBlock(foreign,Blocks.GOLD_BLOCK.defaultBlockState(),3);CannonService.tick(f.level);
            check(e.status==CannonStructures.Status.RECOVERY&&e.pendingCleanup().isEmpty()&&ItemStack.matches(f.paid,e.paidDeed()),"Damage lost protected exact receipt");
            check(f.level.getEntitiesOfClass(ItemEntity.class,CannonGeometry.reservation(f.root,f.facing).inflate(2)).isEmpty(),"Damage emitted public drops");
            var restored=CannonStructures.load(CannonStructures.get(f.level).save(new CompoundTag(),f.level.registryAccess()),f.level.registryAccess());
            check(restored.byId(e.id).status==CannonStructures.Status.RECOVERY&&ItemStack.matches(f.paid,restored.byId(e.id).paidDeed()),"Recovery journal round trip failed");
            f.axe(f.owner);f.owner.teleportTo(f.root.getX()+.5,100,f.root.getZ()-2);check(CannonConfirmation.request(f.owner,e,e.root),"Root claim command path cannot recover absent cannon");
            var s=GrabbyDestructionSessions.pending(f.owner.getUUID()).orElseThrow();confirm(f.owner,s);confirm(f.owner,s);
            check(deeds(f.owner)==1&&CannonStructures.get(f.level).byId(e.id)==null&&f.level.getBlockState(foreign).is(Blocks.GOLD_BLOCK),"Recovery duplicated or removed foreign block");
        }h.succeed();
    }
    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void memberAndSupportBreaksAreProtectedAndUnloadNotificationIsNotDamage(GameTestHelper h){
        try(var f=fixture(h,Direction.EAST,true)){
            var e=f.install();var events=new CannonEvents();for(var pos:List.of(f.root,f.support,f.root.above(2))){var ev=new BlockEvent.BreakEvent(f.level,pos,f.level.getBlockState(pos),f.owner);events.breaking(ev);check(ev.isCanceled(),"Protected reserved cell could be mined");}
            var chunk=new ChunkPos(f.root);CannonService.chunk(f.level,chunk,false);CannonService.validateAt(f.level,f.root);check(e.status==CannonStructures.Status.ACTIVE&&ItemStack.matches(f.paid,e.paidDeed()),"Unload was damage");CannonService.chunk(f.level,chunk,true);intact(f,e);
        }h.succeed();
    }
    @GameTest(template="appliance_empty",timeoutTicks=1400,batch="cannon-c03-real-chunks")
    public static void actualEvictionAndMemberFirstReloadNeverForceRootOrCreateRecovery(GameTestHelper h){
        var f=fixture(h,Direction.NORTH,true);var e=f.install();var old=(CannonBlockEntity)f.level.getBlockEntity(f.root);var rootChunk=new ChunkPos(f.root);var member=f.root.east();var memberChunk=new ChunkPos(member);
        check(!rootChunk.equals(memberChunk),"Requires x15/16 boundary");f.detachOwner();f.level.getServer().saveEverything(false,true,true);
        h.startSequence().thenWaitUntil(()->{check(f.level.getChunkSource().getChunkNow(rootChunk.x,rootChunk.z)==null&&f.level.getChunkSource().getChunkNow(memberChunk.x,memberChunk.z)==null&&old.isRemoved(),"Waiting for actual Anvil chunk eviction");})
            .thenExecute(()->{try{
                check(e.status==CannonStructures.Status.ACTIVE,"Eviction damaged cannon");f.level.getChunk(member);check(f.level.getChunkSource().getChunkNow(rootChunk.x,rootChunk.z)==null,"Member load forced root");
                for(int i=0;i<20;i++)CannonService.validateAt(f.level,member);
                check(f.level.getChunkSource().getChunkNow(rootChunk.x,rootChunk.z)==null&&e.status==CannonStructures.Status.ACTIVE,"Partial validation forced root or damaged cannon");
                // A loaded support hint must not allow vanilla's ray picker to load a different,
                // missing chunk. Put a connected actor in the loaded rear chunk, looking across it.
                f.level.getChunk(f.support);var probe=f.guest("c03-ray");probe.setPos(f.root.getX()+.5,101,f.root.getZ()+2);probe.setYRot(180);probe.setXRot(0);probe.setOldPosAndRot();probe.setItemInHand(InteractionHand.MAIN_HAND,f.paid.copy());
                check(f.level.getChunkSource().getChunkNow(rootChunk.x,rootChunk.z)==null,"Ray fixture itself loaded root");
                check(!CannonService.requestPlacement(probe,f.support)&&ItemStack.matches(f.paid,probe.getMainHandItem())&&f.level.getChunkSource().getChunkNow(rootChunk.x,rootChunk.z)==null,"Forged loaded hint forced the missing ray chunk or spent a deed");
                for(var pos:CannonStructures.claimCells(e))f.level.getChunk(pos);
                check(CannonService.matchesAll(f.level,e)&&f.level.getBlockEntity(f.root)!=old&&ItemStack.matches(f.paid,e.paidDeed()),"Reload lost physical identities or exact deed");
            }finally{f.close();}}).thenSucceed();
    }
    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void worldBorderAndBuildHeightRejectWithoutAnyMembersOrPayment(GameTestHelper h){
        try(var f=fixture(h,Direction.NORTH,true)){
            var b=f.level.getWorldBorder();double x=b.getCenterX(),z=b.getCenterZ(),size=b.getSize();
            try{b.setCenter(f.root.getX()+.5,f.root.getZ()+.5);b.setSize(4);check(!CannonService.requestPlacement(f.owner,f.support),"World border accepted footprint");}
            finally{b.setCenter(x,z);b.setSize(size);}
            check(ItemStack.matches(f.paid,f.owner.getMainHandItem())&&CannonStructures.get(f.level).at(f.root)==null,"Border rejection changed economics");
        }
        var p=ManagedResourceTestPlayers.survival(h.getLevel(),"c03-height");p.setGameMode(GameType.ADVENTURE);
        try(var f=new CannonTestWorld(h.getLevel(),new BlockPos(530015,h.getLevel().getMaxBuildHeight()-2,530015),Direction.NORTH,p,true)){
            check(!CannonService.requestPlacement(p,f.support)&&ItemStack.matches(f.paid,p.getMainHandItem())&&CannonStructures.get(f.level).at(f.root)==null,"Build height clipped or charged for cannon");
        }h.succeed();
    }
    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void externalPlacementExplosionAndPistonAdaptersProtectOnlyClaimedCells(GameTestHelper h){
        try(var f=fixture(h,Direction.NORTH,true)){
            var e=f.install();var handler=new CannonEvents();var outside=f.root.west(8);
            var snapshot=net.neoforged.neoforge.common.util.BlockSnapshot.create(f.level.dimension(),f.level,f.root,Block.UPDATE_ALL);
            var place=new BlockEvent.EntityPlaceEvent(snapshot,Blocks.AIR.defaultBlockState(),f.owner);handler.placing(place);check(place.isCanceled(),"Unrelated placement received cannon's scoped permit");
            var explosion=new Explosion(f.level,null,0,100,0,4,false,Explosion.BlockInteraction.DESTROY,new ArrayList<>(List.of(f.root,f.support,f.root.above(2),outside)));
            var ev=new net.neoforged.neoforge.event.level.ExplosionEvent.Detonate(f.level,explosion,new ArrayList<>());handler.explosion(ev);check(ev.getAffectedBlocks().equals(List.of(outside)),"Explosion protection escaped the claim or omitted a reserved cell");
            var piston=f.support.west();f.level.setBlock(piston,Blocks.PISTON.defaultBlockState().setValue(net.minecraft.world.level.block.piston.PistonBaseBlock.FACING,Direction.EAST),3);
            var pe=new net.neoforged.neoforge.event.level.PistonEvent.Pre(f.level,piston,Direction.EAST,net.neoforged.neoforge.event.level.PistonEvent.PistonMoveType.EXTEND);handler.piston(pe);check(pe.isCanceled(),"Piston could enter/move a claimed support");intact(f,e);
        }h.succeed();
    }
}
