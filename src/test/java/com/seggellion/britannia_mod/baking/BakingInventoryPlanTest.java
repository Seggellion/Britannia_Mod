package com.seggellion.britannia_mod.baking;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BakingInventoryPlanTest {
    @BeforeAll static void bootstrap() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }
    static ArrayList<ItemStack> empty() {
        var slots=new ArrayList<ItemStack>(); for(int i=0;i<37;i++) slots.add(ItemStack.EMPTY); return slots;
    }

    @Test void multipleReturnsUseFreedHandsAndOneRealInventorySlot() {
        var slots=empty(); slots.set(0,new ItemStack(Items.CLAY_BALL)); slots.set(36,new ItemStack(Items.WATER_BUCKET));
        var plan=BakingInventoryPlan.plan(slots,0,ItemStack.EMPTY,ItemStack.EMPTY,
                List.of(new ItemStack(Items.BREAD),new ItemStack(Items.BOWL,2))).orElseThrow();
        assertTrue(plan.matches(slots)); assertTrue(plan.result().get(0).is(Items.BREAD));
        assertEquals(2,plan.result().get(36).getCount());
        assertTrue(slots.get(0).is(Items.CLAY_BALL)); assertTrue(slots.get(36).is(Items.WATER_BUCKET));
    }

    @Test void fullInventoryRefusesAllOutputsWithoutMutatingAnyInput() {
        var slots=empty(); for(int i=0;i<36;i++) slots.set(i,new ItemStack(Items.COBBLESTONE,64));
        slots.set(36,new ItemStack(Items.STICK,64));
        assertTrue(BakingInventoryPlan.plan(slots,0,slots.get(0),slots.get(36),List.of(new ItemStack(Items.BREAD))).isEmpty());
        assertEquals(64,slots.get(0).getCount()); assertEquals(64,slots.get(36).getCount());
    }

    @Test void liveCountsComponentsAndNewDestinationOccupancyInvalidateAPlan() {
        var slots=empty(); slots.set(0,new ItemStack(Items.CLAY_BALL,2));
        var plan=BakingInventoryPlan.plan(slots,0,new ItemStack(Items.CLAY_BALL),ItemStack.EMPTY,List.of(new ItemStack(Items.BREAD))).orElseThrow();
        var changed=empty(); changed.set(0,new ItemStack(Items.CLAY_BALL)); assertFalse(plan.matches(changed));
        changed=empty(); changed.set(0,slots.get(0).copy()); changed.get(0).set(DataComponents.CUSTOM_NAME,Component.literal("changed"));
        assertFalse(plan.matches(changed));
        changed=empty(); changed.set(0,slots.get(0).copy()); changed.set(35,new ItemStack(Items.DIAMOND)); assertFalse(plan.matches(changed));
        var exposed=plan.result(); exposed.get(0).shrink(1);
        assertEquals(1,plan.result().get(0).getCount());
    }
}
