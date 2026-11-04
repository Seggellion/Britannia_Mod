package com.seggellion.britannia_mod.mill;

import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Ledger tests use paper as a neutral captured result, not as an approved gameplay recipe. */
class MillBatchProgressTest {
    @BeforeAll static void bootstrap() {SharedConstants.tryDetectVersion();Bootstrap.bootStrap();}
    private static RegistryAccess registries() {return RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);}
    private static final ResourceLocation RECIPE=ResourceLocation.parse("britannia_mod:test_snapshot");
    @Test void nineRefusesAndElevenPaysTenWithNoOutputUntilTheHundredthTickAcrossReload() {
        var mill=new MillContents();mill.insert(new ItemStack(Items.WHEAT,9));
        assertTrue(mill.previewBatch().isEmpty());assertFalse(mill.begin(RECIPE,MillMode.FINE,List.of(),new ItemStack(Items.PAPER),1));
        mill.insert(new ItemStack(Items.WHEAT,2));var paid=mill.previewBatch();
        assertTrue(mill.begin(RECIPE,MillMode.FINE,paid,new ItemStack(Items.PAPER),1));
        assertEquals(11,mill.storedCount());assertEquals(1,mill.input().getFirst().getCount());
        assertEquals(0,mill.job().orElseThrow().elapsed());assertTrue(mill.output().isEmpty());
        for(int i=0;i<99;i++) assertEquals(MillContents.WorkStep.RUNNING,mill.advanceEligibleTick());
        assertEquals(99,mill.job().orElseThrow().elapsed());assertTrue(mill.output().isEmpty());
        var restored=MillContents.load(mill.save(registries()),registries());
        assertEquals(MillContents.WorkStep.COMPLETED,restored.advanceEligibleTick());
        assertFalse(restored.busy());assertEquals(1,restored.storedCount());assertEquals(1,restored.output().getCount());
        for(int i=0;i<20;i++) assertEquals(MillContents.WorkStep.IDLE,restored.advanceEligibleTick());
        assertEquals(1,restored.output().getCount());var result=restored.output();
        assertTrue(restored.claimOutput(result));assertFalse(restored.claimOutput(result));
    }
    @Test void exactComponentBatchIsRevalidatedBeforeEscrowAndBothSnapshotSidesAreCopied() {
        var mill=new MillContents();var a=new ItemStack(Items.WHEAT,4);var b=new ItemStack(Items.WHEAT,7);
        var proof=new CompoundTag();proof.putString("Source","B");b.set(DataComponents.CUSTOM_DATA,CustomData.of(proof));
        mill.insert(a);mill.insert(b);var paid=mill.previewBatch();assertEquals(2,paid.size());assertEquals(6,paid.get(1).getCount());
        var stale=paid.stream().map(ItemStack::copy).toList();stale.getFirst().shrink(1);
        assertFalse(mill.begin(RECIPE,MillMode.FINE,stale,new ItemStack(Items.PAPER),1));
        assertFalse(mill.begin(RECIPE,MillMode.COARSE,paid,new ItemStack(Items.PAPER),1));assertEquals(11,mill.storedCount());
        var output=new ItemStack(Items.PAPER);output.set(DataComponents.CUSTOM_DATA,CustomData.of(proof));
        assertTrue(mill.begin(RECIPE,MillMode.FINE,paid,output,7));paid.getFirst().shrink(4);output.setCount(12);
        assertEquals(10,mill.job().orElseThrow().escrow().stream().mapToInt(ItemStack::getCount).sum());
        assertEquals(1,mill.job().orElseThrow().result().getCount());assertTrue(ItemStack.matches(b.copyWithCount(1),mill.input().getFirst()));
        assertFalse(mill.toggle());assertEquals(0,mill.insert(a));assertTrue(mill.firstInput().isEmpty());
        assertFalse(mill.begin(RECIPE,MillMode.FINE,List.of(),new ItemStack(Items.PAPER),8));
    }
    @Test void capacityIncludesEscrowAndAnOccupiedOutputBlocksAnotherBatchWithoutAutomaticRepeat() {
        var mill=new MillContents();mill.insert(new ItemStack(Items.WHEAT,40));
        assertTrue(mill.begin(RECIPE,MillMode.FINE,mill.previewBatch(),new ItemStack(Items.PAPER),1));
        assertEquals(40,mill.storedCount());assertEquals(4,mill.fillStage());
        for(int i=0;i<100;i++) mill.advanceEligibleTick();
        assertEquals(30,mill.storedCount());assertEquals(3,mill.fillStage());
        assertFalse(mill.begin(RECIPE,MillMode.FINE,mill.previewBatch(),new ItemStack(Items.PAPER),2));
        assertEquals(10,mill.insert(new ItemStack(Items.WHEAT,11)));assertEquals(40,mill.storedCount());
        assertEquals(1,mill.output().getCount());assertFalse(mill.busy());
    }
}
