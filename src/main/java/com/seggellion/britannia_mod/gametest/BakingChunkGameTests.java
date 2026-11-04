package com.seggellion.britannia_mod.gametest;

import com.seggellion.britannia_mod.appliance.*;
import com.seggellion.britannia_mod.baking.*;
import com.seggellion.britannia_mod.registry.ItemRegistry;
import com.seggellion.britannia_mod.structure.*;
import java.util.*;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.phys.*;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.gametest.*;

/** Genuine Anvil food/root eviction, both physical partial-load orders, no clock edits. */
@GameTestHolder("britannia_baking_chunks")
@PrefixGameTestTemplate(false)
public final class BakingChunkGameTests {
    @GameTest(template="appliance_empty",timeoutTicks=1800,skyAccess=true,batch="baking-real-chunks")
    public static void cookingPayloadAndHeatSurvivePhysicalEvictionAndBothLoadOrders(GameTestHelper h) {run(h,0);}
    private static void run(GameTestHelper h,int order) {
        if(order==2) {h.succeed();return;}
        var f=new Fixture(h,order);
        try {f.prepare();} catch(RuntimeException failure) {f.close();throw failure;}
        h.startSequence().thenExecuteAfter(100,f::light)
            .thenExecuteAfter(37,()->{check(f.heat()>=36 && f.heat()<=37,"initial scheduled heat="+f.heat());f.unforce();f.disconnect();f.level.getServer().saveEverything(false,true,true);})
            .thenWaitUntil(()->check(f.absent(f.rootChunk)&&f.absent(f.foodChunk)&&f.unloaded.contains(f.rootChunk)&&f.unloaded.contains(f.foodChunk)&&f.oldRoot.isRemoved()&&f.oldFood.isRemoved(),"waiting for real food/root eviction "+order+" events="+f.unloaded))
            .thenExecute(()->f.reload(order==1))
            .thenExecuteAfter(100,()->{check(f.current.saveWithoutMetadata(f.level.registryAccess()).equals(f.frozen),"cold reload mutated food");f.light();f.resumed=f.level.getGameTime();})
            .thenExecuteAfter(1,()->{try {f.finish();} finally {f.close();}})
            .thenExecuteAfter(5,()->run(h,order+1));
    }
    private static void check(boolean v,String m) {if(!v) throw new GameTestAssertException(m);}
    private static final class Fixture {
        final ServerLevel level;final BlockPos root,cavity;final ChunkPos rootChunk,foodChunk;
        final UUID houseId=UUID.randomUUID();final Set<ChunkPos> unloaded=new HashSet<>();
        ServerPlayer owner;StructureRecord house;ApplianceStructures.Installation entry;
        ApplianceBlockEntity oldRoot;BakingContentBlockEntity oldFood,current;CompoundTag frozen;int frozenHeat;long resumed;
        Fixture(GameTestHelper h,int order) {level=h.getLevel();root=new BlockPos(5000+order*4096,90,5007);cavity=root.offset(0,1,1);rootChunk=new ChunkPos(root);foodChunk=new ChunkPos(cavity);NeoForge.EVENT_BUS.register(this);}
        @SubscribeEvent public void unload(ChunkEvent.Unload e) {if(e.getLevel()==level&&(e.getChunk().getPos().equals(rootChunk)||e.getChunk().getPos().equals(foodChunk))) unloaded.add(e.getChunk().getPos());}
        boolean absent(ChunkPos c) {return level.getChunkSource().getChunkNow(c.x,c.z)==null;}
        void connect() {
            owner=ManagedResourceTestPlayers.survival(level,"baking-chunk-owner");owner.setGameMode(GameType.ADVENTURE);
            owner.setPos(root.getX()+.5,root.getY(),root.getZ()-2);owner.setOldPosAndRot();
            var box=new AABB(root).inflate(5);house=new StructureRecord(owner.getUUID(),box,box,houseId,"small","BAKING_CHUNK_TEST",null,0,level.dimension());StructureRegionManager.registerStructure(house);SurvivalZoneHandler.applyTo(owner);
        }
        void prepare() {
            check((root.getZ()&15)==15&&!rootChunk.equals(foodChunk),"fixture needs actual boundary");level.getChunk(root);level.getChunk(cavity);
            for(int x=-2;x<=2;x++) for(int z=-2;z<=2;z++) {check(level.isEmptyBlock(root.offset(x,-1,z)),"occupied fixture floor");level.setBlock(root.offset(x,-1,z),Blocks.STONE.defaultBlockState(),Block.UPDATE_ALL);}
            connect();owner.lookAt(EntityAnchorArgument.Anchor.EYES,Vec3.atCenterOf(root.below()).relative(Direction.UP,.5));owner.setOldPosAndRot();
            owner.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(ApplianceRegistry.DEEDS.get(ApplianceVariant.COBBLESTONE_OVEN).get()));check(ApplianceService.requestPlacement(owner,root.below()),"paid oven deed refused");
            entry=ApplianceStructures.get(level).at(root);check(entry!=null&&entry.cells.keySet().stream().allMatch(p->{var c=new ChunkPos(p);return c.equals(rootChunk)||c.equals(foodChunk);}),"unexpected fixture third chunk");
            check(ApplianceCorrectedGeometry.cavity(root,entry.facing,entry.geometryVersion).equals(cavity),"wrong cavity");
            var loaf=new ItemStack(ItemRegistry.STAGED_LOAF.get());new BakingState(BakingState.Kind.LOAF,Grain.OATS,1,0,0).write(loaf);owner.setItemInHand(InteractionHand.MAIN_HAND,loaf);
            owner.gameMode.useItemOn(owner,level,loaf,InteractionHand.MAIN_HAND,aim(false));check(owner.getMainHandItem().isEmpty()&&level.getBlockEntity(cavity) instanceof BakingContentBlockEntity,"paid native food insertion");
            oldFood=(BakingContentBlockEntity)level.getBlockEntity(cavity);oldRoot=ApplianceService.controller(level,entry);oldRoot.fuel.addTinder();level.setChunkForced(rootChunk.x,rootChunk.z,true);level.setChunkForced(foodChunk.x,foodChunk.z,true);System.out.println("BAKING_CHUNK prepared root="+root+" journal_root="+entry.root+" clock="+level.getGameTime());
        }
        int heat() {return BakingState.read(oldFood.payload()).orElseThrow().heatedTicks();}
        void light() {var r=ApplianceService.controller(level,entry);check(r!=null,"heat controller absent root="+root+" journal="+entry.root+" clock="+level.getGameTime()+" rootChunkAbsent="+absent(rootChunk)+" foodChunkAbsent="+absent(foodChunk)+" phase="+(current==null?"initial":"reloaded"));var before=r.fuel.snapshot();boolean lit=r.fuel.ignite(),valid=ApplianceService.validateWithBudget(level,entry);check(lit&&valid,"heat resume refused at="+level.getGameTime()+" food="+heat()+" before="+before+" lit="+lit+" valid="+valid+" house="+com.seggellion.britannia_mod.util.HouseUtil.enclosingStructure(level,root)+" reads="+entry.lastValidationReads);ApplianceService.refresh(level,entry,true);}
        void reload(boolean foodFirst) {
            frozen=oldFood.saveWithoutMetadata(level.registryAccess());frozenHeat=heat();check(frozenHeat>=36&&frozenHeat<4200,"eviction did not preserve partial heat");
            var budget=oldRoot.fuel.snapshot();var id=entry.id;var creator=entry.creator;
            var first=foodFirst?cavity:root;var second=foodFirst?root:cavity;var missing=foodFirst?rootChunk:foodChunk;
            level.getChunk(first);check(absent(missing),"first load forced missing chunk");
            if(foodFirst) {var f=(BakingContentBlockEntity)level.getBlockEntity(cavity);BakingOvenService.work(f);check(f.saveWithoutMetadata(level.registryAccess()).equals(frozen),"partial food load advanced payload");}
            else BakingOvenService.wake(level,entry);
            check(absent(missing),"partial production probe forced missing chunk");level.getChunk(second);
            var r=ApplianceService.controller(level,entry);current=(BakingContentBlockEntity)level.getBlockEntity(cavity);
            check(r!=oldRoot&&current!=oldFood&&id.equals(r.installationId)&&id.equals(entry.id)&&creator.equals(entry.creator)&&houseId.equals(entry.house),"saved root/food/creator/house identity changed");
            check(current.saveWithoutMetadata(level.registryAccess()).equals(frozen),"reloaded exact paid food differs");
            check(r.fuel.currentFuelTicks()==budget.currentFuelTicks()&&r.fuel.queuedTinder()==budget.queuedTinder(),"reload changed paid fuel budget");r.fuel.extinguish();ApplianceService.refresh(level,entry,false);
            // Both partial-load probes above were unforced. Explicitly retain only this fixture's two
            // now-complete chunks for the subsequent100 cold ticks and one resumed tick.
            level.setChunkForced(rootChunk.x,rootChunk.z,true);level.setChunkForced(foodChunk.x,foodChunk.z,true);connect();
        }
        void finish() {
            owner.setPos(root.getX()+.5,root.getY(),root.getZ()-2);owner.setOldPosAndRot();BakingOvenService.settle(current);check(level.getGameTime()==resumed+1&&BakingState.read(current.payload()).orElseThrow().heatedTicks()==frozenHeat+1,"resume did not add exactly one eligible tick");
            owner.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);var hit=aim(true);owner.gameMode.useItemOn(owner,level,ItemStack.EMPTY,InteractionHand.MAIN_HAND,hit);
            check(BakingState.read(owner.getMainHandItem()).orElseThrow().heatedTicks()==frozenHeat+1&&!current.hasPaidPayload()&&level.isEmptyBlock(cavity),"resumed exact extraction failed");
            check(!BakingOvenService.extract(owner,current,hit),"stale block entity duplicated payout");
            System.out.println("BAKING_PHYSICAL_CHUNKS PASS frozen_heat="+frozenHeat+" resumed="+(frozenHeat+1)+" exact_uuid_payload=true");
        }
        BlockHitResult aim(boolean food) {owner.lookAt(EntityAnchorArgument.Anchor.EYES,new Vec3(cavity.getX()+.5,cavity.getY()+(food?.12:.001),cavity.getZ()+.5));owner.setOldPosAndRot();var ray=owner.pick(owner.blockInteractionRange(),1,false);check(ray instanceof BlockHitResult,"physical food ray");return (BlockHitResult)ray;}
        void unforce() {level.setChunkForced(rootChunk.x,rootChunk.z,false);level.setChunkForced(foodChunk.x,foodChunk.z,false);}
        void disconnect() {if(owner!=null) {level.getServer().getPlayerList().remove(owner);owner=null;}if(house!=null) {StructureRegionManager.unregisterStructure(house);house=null;}}
        void close() {disconnect();NeoForge.EVENT_BUS.unregister(this);level.setChunkForced(rootChunk.x,rootChunk.z,false);level.setChunkForced(foodChunk.x,foodChunk.z,false);if(entry!=null) {ApplianceStructures.get(level).remove(entry);level.getChunk(root);level.getChunk(cavity);for(var p:entry.cells.keySet()) level.setBlock(p,Blocks.AIR.defaultBlockState(),Block.UPDATE_ALL);level.setBlock(cavity,Blocks.AIR.defaultBlockState(),Block.UPDATE_ALL);}for(int x=-2;x<=2;x++) for(int z=-2;z<=2;z++) level.setBlock(root.offset(x,-1,z),Blocks.AIR.defaultBlockState(),Block.UPDATE_ALL);}
    }
}
