package com.seggellion.britannia_mod.gametest;

import com.seggellion.britannia_mod.baking.BakingInventoryPlan;
import com.seggellion.britannia_mod.baking.Grain;
import com.seggellion.britannia_mod.mill.*;
import com.seggellion.britannia_mod.registry.ItemRegistry;
import com.seggellion.britannia_mod.structure.StructureRecord;
import com.seggellion.britannia_mod.structure.StructureRegionManager;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Explicit write/read JVMs use actual Anvil and SavedData files; never packaged in a release. */
@GameTestHolder("britannia_grain_lifecycle")
@PrefixGameTestTemplate(false)
public final class GrainBakingLifecycleGameTests {
    private static BlockPos root(int slot) {return new BlockPos(610015+32*slot,100,610008);}
    private static void check(boolean condition,String message) {if(!condition) throw new GameTestAssertException(message);}
    @GameTest(template="service_npc_spawn_test_empty",timeoutTicks=300)
    public static void actualJvmRestartPreservesUnfinishedEscrowCompletedOutputAndInstallationIdentities(GameTestHelper h) {
        String phase=System.getProperty("britannia.grainBakingLifecyclePhase","");
        check(phase.equals("write")||phase.equals("read"),"Run grain lifecycle write then read against the same disposable directory");
        var level=h.getLevel();var data=MillStructures.get(level);
        var expected=level.getDataStorage().computeIfAbsent(new SavedData.Factory<>(Expected::new,Expected::load),"grain_baking_lifecycle_expectations");
        check(!data.quarantined(),"lifecycle journal is quarantined");
        if(phase.equals("write")) check(expected.rows.isEmpty(),"Write refuses an existing lifecycle fixture; use a fresh directory");
        else check(expected.rows.size()==3,"Missing prior JVM expectation records");
        for(int slot=0;slot<3;slot++) {
            var pos=root(slot);
            for(int dx=-1;dx<=1;dx++) for(int dz=-1;dz<=1;dz++) level.getChunk((pos.getX()>>4)+dx,(pos.getZ()>>4)+dz);
            var owner=ManagedResourceTestPlayers.survival(level,"grain-restart-"+slot);owner.setGameMode(GameType.ADVENTURE);
            owner.setPos(pos.getX()+.5,pos.getY(),pos.getZ()-2.5);
            var entry=data.at(pos);
            if(phase.equals("write")) check(entry==null,"Write refuses an existing mill");
            else check(entry!=null && entry.status==MillStructures.Status.COMMITTED,"Restart lost a committed mill");
            UUID houseId=entry==null?UUID.randomUUID():entry.house;var box=new AABB(pos).inflate(4);
            var house=new StructureRecord(owner.getUUID(),box,box,houseId,"small","GRAIN_RESTART_TEST",null,0,level.dimension());
            StructureRegionManager.registerStructure(house);
            try {
                if(phase.equals("write")) {
                    for(var cell:MillGeometry.cells(pos,Direction.NORTH)) check(level.getBlockState(cell).isAir(),"Lifecycle cells must be empty");
                    for(int x=0;x<2;x++) for(int z=0;z<3;z++) level.setBlock(pos.offset(x,-1,z),Blocks.STONE.defaultBlockState(),Block.UPDATE_ALL);
                    owner.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(MillRegistry.DEED.get()));
                    check(MillService.place(owner,pos.below(),Direction.NORTH),"Lifecycle deed placement refused");entry=data.at(pos);
                    var ingredient=slot==1?new ItemStack(ItemRegistry.MALTED_BARLEY.get(),11):MillingGameTests.sheaf(slot==2?Grain.BRITANNIA_WHEAT:Grain.WHEAT,slot==2?10:11);
                    var proof=ingredient.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();proof.putString("RestartProof","slot-"+slot);proof.putInt("QualityScore",64+slot);
                    ingredient.set(DataComponents.CUSTOM_DATA,CustomData.of(proof));
                    owner.setItemInHand(InteractionHand.MAIN_HAND,ingredient);MillService.interact(owner,pos,Vec3.atCenterOf(pos));
                    if(slot==1) check(entry.contents.toggle(),"coarse malt mode");
                    check(MillService.activate(owner,entry,pos),"Lifecycle job activation refused");
                    int steps=new int[]{99,42,100}[slot];for(int i=0;i<steps;i++) entry.contents.advanceEligibleTick();
                    var row=new CompoundTag();row.putLong("Root",pos.asLong());row.putUUID("Id",entry.id);row.putUUID("Creator",entry.creator);
                    row.putUUID("House",entry.house);row.putLong("Epoch",entry.epoch);row.put("Contents",entry.contents.save(level.registryAccess()));
                    expected.rows.add(row);expected.setDirty();data.setDirty();
                } else {
                    var row=expected.rows.getCompound(slot);
                    check(row.getLong("Root")==pos.asLong() && row.getUUID("Id").equals(entry.id)
                            && row.getUUID("Creator").equals(entry.creator) && row.getUUID("House").equals(entry.house)
                            && row.getLong("Epoch")==entry.epoch,"Restart replaced installation/creator/house/epoch identity");
                    var expectedContents=MillContents.load(row.getCompound("Contents"),level.registryAccess());expectedContents.cancelAttempt();
                    check(expectedContents.save(level.registryAccess()).equals(entry.contents.save(level.registryAccess())),"Restart failed exact cancellation or pending-output preservation");
                    check(MillService.matchesAll(level,entry) && entry.id.equals(((MillBlockEntity)level.getBlockEntity(pos)).installationId),"Restart lost member/root UUIDs");
                    if(slot<2) {
                        MillService.scheduledTick(level,pos);MillService.scheduledTick(level,pos);
                        check(!entry.contents.busy() && entry.contents.storedCount()==11 && entry.contents.output().isEmpty(),"Restart resumed stale player work or lost original eleven inputs");
                    } else {
                        var product=entry.contents.output();check(!product.isEmpty(),"Earned pending output missing");
                        check(MillService.dispense(level,entry),"Restart did not automatically deliver earned output");
                        for(int i=0;i<10;i++)MillService.scheduledTick(level,pos);
                        var drops=level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,new AABB(pos).inflate(4));
                        check(drops.size()==1 && ItemStack.matches(product,drops.getFirst().getItem()) && entry.contents.empty(),"Restart output duplicated/lost");
                    }
                    data.setDirty();
                }
            } finally {StructureRegionManager.unregisterStructure(house);level.getServer().getPlayerList().remove(owner);}
        }
        // Disconnect before a player-watch tick can add simulation tickets to the remote fixtures.
        level.getServer().saveEverything(false,true,true);
        System.out.println("GRAIN_BAKING_REAL_JVM_LIFECYCLE phase="+phase+" installations=3 legacy_attempts=99/42_cancelled completed_output=once schema=1");
        h.succeed();
    }
    private static final class Expected extends SavedData {
        final ListTag rows=new ListTag();
        static Expected load(CompoundTag tag,HolderLookup.Provider registries) {
            if(tag.getInt("Schema")!=1 || !(tag.get("Rows") instanceof ListTag list)
                    || !list.isEmpty() && list.getElementType()!=Tag.TAG_COMPOUND || list.size()!=3)
                throw new IllegalArgumentException("Malformed disposable lifecycle expectations");
            var expected=new Expected();expected.rows.addAll(list.copy());return expected;
        }
        @Override public CompoundTag save(CompoundTag tag,HolderLookup.Provider registries) {tag.putInt("Schema",1);tag.put("Rows",rows.copy());return tag;}
    }
}
