package com.seggellion.britannia_mod.baking;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** A full bag stack is split before assigning the partial counter to its single paid bag. */
public final class FlourScoop {
    private FlourScoop() {}

    public static Optional<BakingInventoryPlan> plan(List<ItemStack> slots, int selected, Item emptyBowl, Item flourBowl) {
        if (slots.size() != 37 || selected < 0 || selected >= 9) return Optional.empty();
        ItemStack main = slots.get(selected), off = slots.get(BakingInventoryPlan.OFF_HAND);
        boolean bagInMain = main.getItem() instanceof FlourBagItem && off.is(emptyBowl);
        boolean bagInOff = off.getItem() instanceof FlourBagItem && main.is(emptyBowl);
        if (bagInMain == bagInOff) return Optional.empty();
        var bag = (bagInMain ? main : off).copy();
        var bowls = (bagInMain ? off : main).copy();
        var state = BakingState.read(bag);
        if (state.isEmpty()) return Optional.empty();
        var paid = state.orElseThrow();
        var outputs = new ArrayList<ItemStack>();
        var portion = new ItemStack(flourBowl);
        // Preserve quality/provenance independently of the new portion's schema.
        portion.set(net.minecraft.core.component.DataComponents.CUSTOM_DATA,
                bag.getOrDefault(net.minecraft.core.component.DataComponents.CUSTOM_DATA, net.minecraft.world.item.component.CustomData.EMPTY));
        BakingState.flourBowl(paid.grain()).write(portion);
        if (bag.getCount() > 1) {
            var partial = bag.copyWithCount(1);
            BakingState.bag(paid.grain(), BakingState.BAG_PORTIONS-1).write(partial);
            bag.shrink(1); outputs.add(partial);
        } else if (paid.portions() == 1) bag = ItemStack.EMPTY;
        else BakingState.bag(paid.grain(), paid.portions()-1).write(bag);
        bowls.shrink(1); outputs.add(portion);
        return BakingInventoryPlan.plan(slots, selected, bagInMain ? bag : bowls, bagInMain ? bowls : bag, outputs);
    }
}
