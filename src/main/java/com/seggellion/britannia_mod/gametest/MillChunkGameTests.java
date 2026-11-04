package com.seggellion.britannia_mod.gametest;

import com.seggellion.britannia_mod.mill.*;
import com.seggellion.britannia_mod.structure.StructureRecord;
import com.seggellion.britannia_mod.structure.StructureRegionManager;
import com.seggellion.britannia_mod.structure.SurvivalZoneHandler;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Real Anvil eviction and both partial-load orders, following the existing appliance chunk fixture. */
@GameTestHolder("britannia_grain")
@PrefixGameTestTemplate(false)
public final class MillChunkGameTests {
    @GameTest(template="service_npc_spawn_test_empty",timeoutTicks=1400,batch="grain-mill-real-chunks")
    public static void actualChunkEvictionAndBothLoadOrdersPreserveOneUnfinishedPaidBatch(GameTestHelper h) {runCase(h,0);}
    private static void runCase(GameTestHelper h,int order) {
        if(order==2) {h.succeed();return;}
        var f=new Fixture(h,order);
        try {f.prepare();f.disconnect();f.level.getServer().saveEverything(false,true,true);}
        catch(RuntimeException failure) {f.close();throw failure;}
        h.startSequence().thenWaitUntil(()->check(f.absent(f.rootChunk) && f.absent(f.wingChunk)
                && f.unloaded.contains(f.rootChunk) && f.unloaded.contains(f.wingChunk) && f.oldRoot.isRemoved(),
                "waiting for actual mill eviction; order="+order+" events="+f.unloaded))
            .thenExecute(()->{try {f.reload(order==1);} finally {f.close();}})
            .thenExecuteAfter(5,()->runCase(h,order+1));
    }
    private static void check(boolean value,String message) {if(!value) throw new GameTestAssertException(message);}
    private static final class Fixture {
        final ServerLevel level;final BlockPos root,wing;final ChunkPos rootChunk,wingChunk;
        final UUID houseId=UUID.randomUUID();final Set<ChunkPos> unloaded=new HashSet<>();
        ServerPlayer owner;StructureRecord house;MillStructures.Installation entry;MillBlockEntity oldRoot;
        Fixture(GameTestHelper h,int order) {
            level=h.getLevel();root=new BlockPos(470015+order*4096,80,470008);wing=root.east();
            rootChunk=new ChunkPos(root);wingChunk=new ChunkPos(wing);NeoForge.EVENT_BUS.register(this);
        }
        @SubscribeEvent public void actualUnload(ChunkEvent.Unload event) {
            if(event.getLevel()!=level) return;var chunk=event.getChunk().getPos();
            if(chunk.equals(rootChunk)||chunk.equals(wingChunk)) unloaded.add(chunk);
        }
        boolean absent(ChunkPos chunk) {return level.getChunkSource().getChunkNow(chunk.x,chunk.z)==null;}
        void connect(BlockPos loadedSide) {
            // A fresh profile avoids a saved login location loading the deliberately absent side.
            // The new actor is explicitly the current owner of the same saved house identity.
            owner=ManagedResourceTestPlayers.survival(level,"mill-chunk-owner");
            owner.setGameMode(GameType.ADVENTURE);owner.setPos(loadedSide.getX()+.5,root.getY(),root.getZ()-2.5);
            owner.setOldPosAndRot();var box=new AABB(root).inflate(4);
            house=new StructureRecord(owner.getUUID(),box,box,houseId,"small","MILL_CHUNK_TEST",null,0,level.dimension());
            StructureRegionManager.registerStructure(house);SurvivalZoneHandler.applyTo(owner);
        }
        void prepare() {
            check(!rootChunk.equals(wingChunk) && (root.getX()&15)==15,"mill fixture needs local15/16 boundary");
            level.getChunk(root);level.getChunk(wing); // Explicit fixture loads, never production behavior.
            for(var pos:MillGeometry.cells(root,Direction.NORTH)) check(level.getBlockState(pos).isAir() && level.getBlockEntity(pos)==null,"remote fixture cell is occupied");
            for(int x=0;x<2;x++) for(int z=0;z<3;z++) level.setBlock(root.offset(x,-1,z),Blocks.STONE.defaultBlockState(),Block.UPDATE_ALL);
            connect(root);owner.lookAt(EntityAnchorArgument.Anchor.EYES,Vec3.atCenterOf(root.below()).relative(Direction.UP,.5));owner.setOldPosAndRot();
            owner.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(MillRegistry.DEED.get()));
            check(MillService.requestPlacement(owner,root.below()),"validated chunk-boundary mill deed refused");
            entry=MillStructures.get(level).at(root);check(entry!=null && entry.status==MillStructures.Status.COMMITTED,"installation missing");
            owner.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.WHEAT,10));
            MillService.interact(owner,root,Vec3.atCenterOf(root));check(MillService.activate(owner,entry,root),"chunk job activation refused");
            for(int i=0;i<37;i++) entry.contents.advanceEligibleTick();MillStructures.get(level).setDirty();
            oldRoot=(MillBlockEntity)level.getBlockEntity(root);
        }
        void reload(boolean wingFirst) {
            check(entry.status==MillStructures.Status.COMMITTED && entry.contents.busy(),"unload lost or prematurely paid the job");
            var frozen=entry.contents.save(level.registryAccess());int elapsed=entry.contents.job().orElseThrow().elapsed();
            check(elapsed>=37 && elapsed<100 && entry.contents.output().isEmpty(),"unload reset or completed partial work");
            UUID identity=entry.id,creator=entry.creator;
            var first=wingFirst?wing:root;var second=wingFirst?root:wing;var missing=wingFirst?rootChunk:wingChunk;
            level.getChunk(first);check(absent(missing),"first fixture load implicitly loaded the other side");connect(first);
            for(int i=0;i<20;i++) MillService.scheduledTick(level,first);
            check(absent(missing),"partial mill probe forced the missing chunk");
            check(frozen.equals(entry.contents.save(level.registryAccess())),"partial load advanced or changed the paid snapshot");
            level.getChunk(second);check(MillService.matchesAll(level,entry),"loaded eighteen members lost identities");
            var current=(MillBlockEntity)level.getBlockEntity(root);
            check(current!=oldRoot && identity.equals(current.installationId) && creator.equals(entry.creator)
                    && houseId.equals(entry.house),"root/creator/house identity changed on reload");
            check(frozen.equals(entry.contents.save(level.registryAccess())),"full load reset elapsed work or escrow");
            MillService.scheduledTick(level,root);MillService.scheduledTick(level,root);
            check(entry.contents.job().orElseThrow().elapsed()==elapsed+1 && entry.contents.storedCount()==10 && entry.contents.output().isEmpty(),"loaded work failed to resume exactly once");
            var restored=MillStructures.load(MillStructures.get(level).save(new CompoundTag(),level.registryAccess()),level.registryAccess());
            check(!restored.quarantined() && restored.byId(identity).contents.job().orElseThrow().elapsed()==elapsed+1,"resumed saved journal");
        }
        void disconnect() {
            if(owner!=null) {level.getServer().getPlayerList().remove(owner);owner=null;}
        }
        void close() {
            disconnect();NeoForge.EVENT_BUS.unregister(this);
            if(entry!=null) MillStructures.get(level).remove(entry);
            // Cleanup belongs only to this disposable fixture's explicitly loaded two chunks.
            level.getChunk(root);level.getChunk(wing);
            for(var pos:MillGeometry.cells(root,Direction.NORTH)) level.setBlock(pos,Blocks.AIR.defaultBlockState(),Block.UPDATE_ALL);
            for(int x=0;x<2;x++) for(int z=0;z<3;z++) level.setBlock(root.offset(x,-1,z),Blocks.AIR.defaultBlockState(),Block.UPDATE_ALL);
            if(house!=null) StructureRegionManager.unregisterStructure(house);
        }
    }
}
