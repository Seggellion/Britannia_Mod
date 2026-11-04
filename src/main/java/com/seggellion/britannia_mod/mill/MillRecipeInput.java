package com.seggellion.britannia_mod.mill;

import java.util.List;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeInput;

/** Component-preserving read-only input for the world machine, never a crafting-grid shortcut. */
public record MillRecipeInput(List<ItemStack> stacks,MillMode mode) implements RecipeInput {
    public MillRecipeInput {
        if(stacks==null || mode==null) throw new IllegalArgumentException("Mill recipe input");
        stacks=stacks.stream().map(ItemStack::copy).toList();
    }
    @Override public List<ItemStack> stacks() {return stacks.stream().map(ItemStack::copy).toList();}
    @Override public ItemStack getItem(int slot) {return stacks.get(slot).copy();}
    @Override public int size() {return stacks.size();}
    public int count() {return stacks.stream().mapToInt(ItemStack::getCount).sum();}
    public boolean allOf(String kind) {
        return !stacks.isEmpty() && stacks.stream().allMatch(s->!s.isEmpty() && s.getCount()<=s.getMaxStackSize()
                && MillContents.kind(s).orElse("").equals(kind));
    }
}
