package com.seggellion.britannia_mod.baking;

import java.util.List;
import java.util.Optional;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Only an explicitly opened single bag can supply a portion; opening is a separate transaction. */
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
        var scoop = FlourPortion.scoop(bag, flourBowl);
        if (scoop.isEmpty()) return Optional.empty();
        bag = scoop.get().remainingBag(); bowls.shrink(1);
        return BakingInventoryPlan.plan(slots, selected, bagInMain ? bag : bowls, bagInMain ? bowls : bag,
                List.of(scoop.get().flourBowl()));
    }
}
