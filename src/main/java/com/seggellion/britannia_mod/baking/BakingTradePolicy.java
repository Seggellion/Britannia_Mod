package com.seggellion.britannia_mod.baking;

import com.seggellion.britannia_mod.item.PitcherItem;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/** ID/count-only exchanges cannot faithfully represent a partial or independently staged portion. */
public final class BakingTradePolicy {
    private BakingTradePolicy() {}
    public static boolean wholeUnit(ItemStack stack) {
        if(stack==null || stack.isEmpty()) return false;
        if(stack.getItem() instanceof FlourBagItem) return BakingState.read(stack)
                .map(s->s.kind()==BakingState.Kind.BAG && s.portions()==20 && !s.opened()).orElse(false);
        if(stack.getItem() instanceof BakingPortionIdentity || stack.getItem() instanceof FlourBowlItem) return false;
        if(stack.getItem() instanceof PitcherItem) return WaterPortions.read(stack).orElse(-1)==0;
        return !stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag().contains(BakingState.KEY);
    }
}
