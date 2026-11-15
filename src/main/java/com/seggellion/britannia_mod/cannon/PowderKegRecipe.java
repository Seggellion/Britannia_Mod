package com.seggellion.britannia_mod.cannon;

import com.seggellion.britannia_mod.registry.ItemRegistry;
import com.seggellion.britannia_mod.economy.crafting.ModRecipes;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.Level;

/** Vanilla crafting-grid lifecycle; custom assembly only preserves the keg's components. */
public final class PowderKegRecipe extends CustomRecipe {
    public PowderKegRecipe(CraftingBookCategory category) { super(category); }
    private boolean valid(CraftingInput input) {
        int salt=0,coal=0,ash=0,keg=0;
        for(int i=0;i<input.size();i++) {
            var s=input.getItem(i);if(s.isEmpty())continue;
            if(s.is(ItemRegistry.SALTPETER.get()))salt++;
            else if(s.is(Items.CHARCOAL))coal++;
            else if(s.is(ItemRegistry.SULPHUROUS_ASH.get()))ash++;
            else if(PowderKegItem.isEmptyKeg(s))keg++;
            else return false;
        }
        return salt==1&&coal==1&&ash==1&&keg==1;
    }
    @Override public boolean matches(CraftingInput input,Level level) { return valid(input); }
    @Override public ItemStack assemble(CraftingInput input,HolderLookup.Provider registries) {
        if(!valid(input))return ItemStack.EMPTY;
        for(int i=0;i<input.size();i++)if(PowderKegItem.isEmptyKeg(input.getItem(i)))return PowderKegItem.fill(input.getItem(i),registries);
        return ItemStack.EMPTY;
    }
    @Override public boolean canCraftInDimensions(int width,int height) { return width*height>=4; }
    @Override public RecipeSerializer<?> getSerializer() { return ModRecipes.POWDER_KEG_FILLING.get(); }
}
