package com.seggellion.britannia_mod.baking;

import net.minecraft.SharedConstants;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class WaterPortionsTest {
    @BeforeAll static void bootstrap() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

    @Test void emptyAndLegacyFullAreZeroAndTwo() {
        var tag=new CompoundTag(); assertEquals(0,WaterPortions.read(tag).orElseThrow());
        tag.putBoolean("FilledWithWater",true); assertEquals(2,WaterPortions.read(tag).orElseThrow());
        tag.putBoolean("FilledWithWater",false); assertEquals(0,WaterPortions.read(tag).orElseThrow());
    }

    @Test void numericHalfWinsOverLegacyTrueAndRetainsOtherData() {
        var pitcher=new ItemStack(Items.GLASS_BOTTLE);
        var data=new CompoundTag(); data.putString("OwnerNote","retained"); data.putBoolean("FilledWithWater",true);
        pitcher.set(DataComponents.CUSTOM_DATA,CustomData.of(data));
        assertTrue(WaterPortions.consumeOne(pitcher));
        assertEquals(1,WaterPortions.read(pitcher).orElseThrow());
        assertTrue(pitcher.get(DataComponents.CUSTOM_DATA).copyTag().getBoolean("FilledWithWater"));
        assertEquals("retained",pitcher.get(DataComponents.CUSTOM_DATA).copyTag().getString("OwnerNote"));
        assertTrue(WaterPortions.consumeOne(pitcher)); assertEquals(0,WaterPortions.read(pitcher).orElseThrow());
        var depleted=pitcher.copy(); assertFalse(WaterPortions.consumeOne(pitcher)); assertTrue(ItemStack.matches(depleted,pitcher));
    }

    @Test void refillAddsOnlyMissingUnitsAndFullIsAnExactNoop() {
        var pitcher=new ItemStack(Items.GLASS_BOTTLE);
        assertTrue(WaterPortions.refill(pitcher)); assertEquals(2,WaterPortions.read(pitcher).orElseThrow());
        var full=pitcher.copy(); assertFalse(WaterPortions.refill(pitcher)); assertTrue(ItemStack.matches(full,pitcher));
        WaterPortions.consumeOne(pitcher); assertTrue(WaterPortions.refill(pitcher));
        assertEquals(2,WaterPortions.read(pitcher).orElseThrow());
    }

    @Test void malformedNumericDataNeverFallsBackToTheLegacyFullFlag() {
        for (int invalid : new int[]{-1,3,Integer.MAX_VALUE}) {
            var pitcher=new ItemStack(Items.GLASS_BOTTLE); WaterPortions.write(pitcher,1);
            var data=pitcher.get(DataComponents.CUSTOM_DATA).copyTag(); data.getCompound(WaterPortions.KEY).putInt("Units",invalid);
            pitcher.set(DataComponents.CUSTOM_DATA,CustomData.of(data));
            var original=pitcher.copy();
            assertTrue(WaterPortions.read(pitcher).isEmpty());
            assertFalse(WaterPortions.refill(pitcher)); assertFalse(WaterPortions.consumeOne(pitcher));
            assertTrue(ItemStack.matches(original,pitcher));
        }
        var data=new CompoundTag(); data.putBoolean("FilledWithWater",true); data.putString(WaterPortions.KEY,"bad");
        assertTrue(WaterPortions.read(data).isEmpty());
        var future=new CompoundTag(); future.putInt("Schema",2); future.putInt("Units",1); data.put(WaterPortions.KEY,future);
        assertTrue(WaterPortions.read(data).isEmpty());
        future.putInt("Schema",1); future.putString("Units","1"); assertTrue(WaterPortions.read(data).isEmpty());
    }

    @Test void malformedLegacyAndStackedPitchersRefuseWithoutRewritingEvidence() {
        var data=new CompoundTag(); data.putString("FilledWithWater","true"); assertTrue(WaterPortions.read(data).isEmpty());
        data.putByte("FilledWithWater",(byte)2); assertTrue(WaterPortions.read(data).isEmpty());
        var stacked=new ItemStack(Items.GLASS_BOTTLE,2);
        assertFalse(WaterPortions.refill(stacked)); assertFalse(WaterPortions.consumeOne(stacked));
        assertFalse(stacked.has(DataComponents.CUSTOM_DATA));
    }
}
