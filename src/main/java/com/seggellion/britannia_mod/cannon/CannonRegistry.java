package com.seggellion.britannia_mod.cannon;

import net.minecraft.core.registries.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.*;

public final class CannonRegistry {
    private static final DeferredRegister<Block> BLOCKS=DeferredRegister.create(Registries.BLOCK,"britannia_mod");
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES=DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE,"britannia_mod");
    public static final DeferredHolder<Block,CannonBlock> CANNON=BLOCKS.register("cannon",CannonBlock::new);
    public static final DeferredHolder<BlockEntityType<?>,BlockEntityType<CannonBlockEntity>> CONTROLLER=ENTITIES.register("cannon",()->BlockEntityType.Builder.of(CannonBlockEntity::new,CANNON.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>,BlockEntityType<CannonMemberBlockEntity>> MEMBER=ENTITIES.register("cannon_member",()->BlockEntityType.Builder.of(CannonMemberBlockEntity::new,CANNON.get()).build(null));
    public static Item deed(){return BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("britannia_mod","cannon_deed"));}
    public static void register(IEventBus bus){BLOCKS.register(bus);ENTITIES.register(bus);}
    private CannonRegistry() {}
}
