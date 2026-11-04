package com.seggellion.britannia_mod.mill;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class MillRecipes {
    private static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS=DeferredRegister.create(Registries.RECIPE_SERIALIZER,"britannia_mod");
    private static final DeferredRegister<RecipeType<?>> TYPES=DeferredRegister.create(Registries.RECIPE_TYPE,"britannia_mod");
    public static final DeferredHolder<RecipeSerializer<?>,MillingRecipe.Serializer> SERIALIZER=SERIALIZERS.register("milling",MillingRecipe.Serializer::new);
    public static final DeferredHolder<RecipeType<?>,RecipeType<MillingRecipe>> TYPE=TYPES.register("milling",()->new RecipeType<>() {
        @Override public String toString() {return "britannia_mod:milling";}
    });
    public static void register(IEventBus bus) {SERIALIZERS.register(bus);TYPES.register(bus);}
    private MillRecipes() {}
}
