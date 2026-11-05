package com.seggellion.britannia_mod.baking;

import java.util.Optional;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/** The same paid one-portion transition for held and world bags; callers own atomic delivery. */
public final class FlourPortion {
    public record Scoop(ItemStack remainingBag, ItemStack flourBowl) {}
    private FlourPortion() {}
    public static Optional<Scoop> scoop(ItemStack source, Item flourBowl) {
        var state = BakingState.read(source);
        if (source.getCount() != 1 || state.isEmpty() || state.get().kind() != BakingState.Kind.BAG
                || !state.get().opened()) return Optional.empty();
        var paid = state.get();
        var bowl = new ItemStack(flourBowl);
        bowl.set(DataComponents.CUSTOM_DATA, source.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY));
        BakingState.flourBowl(paid.grain()).write(bowl);
        var remaining = paid.portions() == 1 ? ItemStack.EMPTY : source.copy();
        if (!remaining.isEmpty()) BakingState.openedBag(paid.grain(), paid.portions() - 1).write(remaining);
        return Optional.of(new Scoop(remaining, bowl));
    }
}
