package com.seggellion.britannia_mod.mill;

import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MillContentsTest {
    @BeforeAll static void bootstrap() { SharedConstants.tryDetectVersion();Bootstrap.bootStrap(); }
    private static RegistryAccess registries() { return RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY); }

    @Test void fortyUnitCapacityPreservesIndividualComponentsAndDoesNotChargeTheCaller() {
        var mill=new MillContents();var wheat=new ItemStack(Items.WHEAT,39);
        var quality=new CompoundTag();quality.putInt("QualityScore",72);wheat.set(DataComponents.CUSTOM_DATA,CustomData.of(quality));
        assertEquals(39,mill.insert(wheat));assertEquals(39,wheat.getCount());assertEquals(4,mill.fillStage());
        assertEquals(1,mill.insert(new ItemStack(Items.WHEAT,2)));assertEquals(40,mill.storedCount());
        assertEquals(0,mill.insert(new ItemStack(Items.WHEAT)));assertEquals(2,mill.input().size());
        var copy=mill.input();copy.getFirst().shrink(39);assertEquals(40,mill.storedCount());
        assertEquals(72,mill.input().getFirst().get(DataComponents.CUSTOM_DATA).copyTag().getInt("QualityScore"));
    }

    @Test void theTwoWheatsCannotMixAndExtractionChecksExactLiveComponents() {
        var mill=new MillContents();var wheat=new ItemStack(Items.WHEAT,10);assertEquals(10,mill.insert(wheat));
        var custom=wheat.copy();var data=new CompoundTag();data.putString("CropId","wheat");custom.set(DataComponents.CUSTOM_DATA,CustomData.of(data));
        assertEquals(0,mill.insert(custom));assertEquals(0,mill.insert(new ItemStack(Items.WHEAT_SEEDS)));
        assertFalse(mill.claimFirstInput(custom));assertEquals(10,mill.storedCount());
        assertTrue(mill.claimFirstInput(wheat));assertTrue(mill.empty());assertFalse(mill.claimFirstInput(wheat));
    }

    @Test void everyFillBoundaryIsDerivedFromPaidInputAndEmptyModeSurvivesCodec() {
        for(int count:new int[]{0,1,9,10,11,20,21,30,31,39,40}) {
            var mill=new MillContents();if(count>0) mill.insert(new ItemStack(Items.WHEAT,count));
            assertEquals(count==0?0:(count+9)/10,mill.fillStage());assertTrue(mill.toggle());
            var restored=MillContents.load(mill.save(registries()),registries());
            assertEquals(count,restored.storedCount());assertEquals(MillMode.COARSE,restored.mode());
        }
    }

    @Test void savedEscrowLocksMutationsAndKeepsCapturedOutputAndExposure() {
        var tag=new MillContents().save(registries());
        var job=new CompoundTag();job.putString("Recipe","britannia_mod:example");job.putString("Mode","FINE");
        job.putInt("Duration",100);job.putInt("Elapsed",99);job.putLong("Epoch",3);
        var escrow=new ListTag();escrow.add(new ItemStack(Items.WHEAT,10).save(registries()));job.put("Escrow",escrow);
        var result=new ItemStack(Items.PAPER);var marker=new CompoundTag();marker.putString("Snapshot","captured");result.set(DataComponents.CUSTOM_DATA,CustomData.of(marker));
        job.put("Result",result.save(registries()));tag.put("Job",job);
        var restored=MillContents.load(tag,registries());
        assertTrue(restored.busy());assertEquals(10,restored.storedCount());assertEquals(1,restored.fillStage());
        assertFalse(restored.toggle());assertEquals(0,restored.insert(new ItemStack(Items.WHEAT)));
        assertTrue(restored.firstInput().isEmpty());assertTrue(restored.output().isEmpty());
        assertEquals(99,restored.job().orElseThrow().elapsed());
        assertTrue(ItemStack.matches(result,restored.job().orElseThrow().result()));
        var leaked=restored.job().orElseThrow().escrow();leaked.getFirst().shrink(10);
        assertEquals(10,restored.job().orElseThrow().escrow().getFirst().getCount());
        assertEquals(tag,restored.save(registries()));
    }

    @Test void unknownSchemasIllegalCountsAndMixedBuffersRetainTheOriginalForQuarantine() {
        var mill=new MillContents();mill.insert(new ItemStack(Items.WHEAT,40));var original=mill.save(registries());
        var oversized=original.copy();oversized.getList("Input",10).add(new ItemStack(Items.WHEAT).save(registries()));
        assertThrows(RuntimeException.class,()->MillContents.load(oversized,registries()));
        var future=original.copy();future.putInt("Schema",99);assertThrows(RuntimeException.class,()->MillContents.load(future,registries()));
        var mixed=original.copy();var wheat=new ItemStack(Items.WHEAT);var data=new CompoundTag();data.putString("CropId","wheat");wheat.set(DataComponents.CUSTOM_DATA,CustomData.of(data));
        mixed.getList("Input",10).set(0,wheat.save(registries()));mixed.getList("Input",10).add(new ItemStack(Items.WHEAT).save(registries()));
        assertThrows(RuntimeException.class,()->MillContents.load(mixed,registries()));
        assertEquals(40,mill.storedCount());assertEquals(original,mill.save(registries()));
        assertThrows(IllegalArgumentException.class,()->new MillContents.Job(ResourceLocation.parse("britannia_mod:invalid"),MillMode.FINE,List.of(new ItemStack(Items.WHEAT,9)),new ItemStack(Items.PAPER),100,0,1));
    }
    @Test void cancellationRestoresExactOrderedComponentsAtEveryIncompleteBoundary() {
        for(int elapsed:new int[]{0,1,37,99}) {
            var mill=new MillContents();var first=new ItemStack(Items.WHEAT,7);var proof=new CompoundTag();proof.putInt("QualityScore",87);first.set(DataComponents.CUSTOM_DATA,CustomData.of(proof));
            var second=new ItemStack(Items.WHEAT,19);mill.insert(first);mill.insert(second);var original=mill.save(registries());
            assertTrue(mill.begin(ResourceLocation.parse("britannia_mod:test"),MillMode.FINE,mill.previewBatch(),new ItemStack(Items.PAPER),1));
            for(int i=0;i<elapsed;i++)mill.advanceEligibleTick();assertTrue(mill.cancelAttempt());assertFalse(mill.cancelAttempt());
            assertEquals(original,mill.save(registries()));assertTrue(mill.output().isEmpty());
        }
    }
    @Test void earnedOutputCannotAlsoRefundItsIngredientsOrBeRestoredTwice() {
        var mill=new MillContents();mill.insert(new ItemStack(Items.WHEAT,10));
        assertTrue(mill.begin(ResourceLocation.parse("britannia_mod:test"),MillMode.FINE,mill.previewBatch(),new ItemStack(Items.PAPER),1));
        for(int i=0;i<100;i++)mill.advanceEligibleTick();var earned=mill.output();assertFalse(mill.cancelAttempt());assertEquals(0,mill.storedCount());
        assertTrue(mill.claimOutput(earned));assertFalse(mill.claimOutput(earned));assertTrue(mill.restoreOutput(earned));assertFalse(mill.restoreOutput(earned));
        var loaded=MillContents.load(mill.save(registries()),registries());assertTrue(ItemStack.matches(earned,loaded.output()));assertEquals(0,loaded.storedCount());
    }

}
