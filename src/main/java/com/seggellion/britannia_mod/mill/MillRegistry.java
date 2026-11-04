package com.seggellion.britannia_mod.mill;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class MillRegistry {
    private static final DeferredRegister<Block> BLOCKS=DeferredRegister.create(Registries.BLOCK,"britannia_mod");
    private static final DeferredRegister<Item> ITEMS=DeferredRegister.create(Registries.ITEM,"britannia_mod");
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES=DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE,"britannia_mod");
    public static final DeferredHolder<Block,MillBlock> MILL=BLOCKS.register("grain_mill",MillBlock::new);
    public static final DeferredHolder<Item,MillDeedItem> DEED=ITEMS.register("grain_mill_deed",MillDeedItem::new);
    public static final DeferredHolder<BlockEntityType<?>,BlockEntityType<MillBlockEntity>> CONTROLLER=
            ENTITIES.register("grain_mill",()->BlockEntityType.Builder.of(MillBlockEntity::new,MILL.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>,BlockEntityType<MillMemberBlockEntity>> MEMBER=
            ENTITIES.register("grain_mill_member",()->BlockEntityType.Builder.of(MillMemberBlockEntity::new,MILL.get()).build(null));
    public static void register(IEventBus bus) { BLOCKS.register(bus);ITEMS.register(bus);ENTITIES.register(bus);MillRecipes.register(bus); }
    private MillRegistry() {}
}
