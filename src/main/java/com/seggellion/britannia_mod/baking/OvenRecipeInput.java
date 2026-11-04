package com.seggellion.britannia_mod.baking;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeInput;

public record OvenRecipeInput(ItemStack stack,long overworldTime) implements RecipeInput {
    public OvenRecipeInput {stack=stack.copy();}
    @Override public ItemStack stack() {return stack.copy();}
    @Override public int size() {return 1;}
    @Override public ItemStack getItem(int index) {if(index!=0) throw new IndexOutOfBoundsException(index);return stack();}
}
