package com.seggellion.britannia_mod.baking;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class BakingRegistry {
    private static final DeferredRegister<Block> BLOCKS=DeferredRegister.create(Registries.BLOCK,"britannia_mod");
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES=DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE,"britannia_mod");
    private static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS=DeferredRegister.create(Registries.RECIPE_SERIALIZER,"britannia_mod");
    private static final DeferredRegister<RecipeType<?>> TYPES=DeferredRegister.create(Registries.RECIPE_TYPE,"britannia_mod");
    public static final DeferredHolder<Block,BakingContentBlock> CONTENT=BLOCKS.register("oven_baking_content",BakingContentBlock::new);
    public static final DeferredHolder<BlockEntityType<?>,BlockEntityType<BakingContentBlockEntity>> CONTENT_ENTITY=ENTITIES.register("oven_baking_content",()->BlockEntityType.Builder.of(BakingContentBlockEntity::new,CONTENT.get()).build(null));
    public static final DeferredHolder<RecipeSerializer<?>,OvenCookingRecipe.Serializer> RECIPE_SERIALIZER=SERIALIZERS.register("oven_baking",OvenCookingRecipe.Serializer::new);
    public static final DeferredHolder<RecipeType<?>,RecipeType<OvenCookingRecipe>> RECIPE_TYPE=TYPES.register("oven_baking",()->new RecipeType<>() {public String toString(){return "britannia_mod:oven_baking";}});
    public static void register(IEventBus bus) {BLOCKS.register(bus);ENTITIES.register(bus);SERIALIZERS.register(bus);TYPES.register(bus);}
    private BakingRegistry() {}
}
