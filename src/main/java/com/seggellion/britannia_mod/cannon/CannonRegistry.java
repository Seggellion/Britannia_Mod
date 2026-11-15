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
    private static final DeferredRegister<net.minecraft.world.entity.EntityType<?>> PROJECTILES=DeferredRegister.create(Registries.ENTITY_TYPE,"britannia_mod");
    public static final DeferredHolder<net.minecraft.world.entity.EntityType<?>,net.minecraft.world.entity.EntityType<CannonballProjectile>> PROJECTILE=PROJECTILES.register("cannonball_projectile",()->net.minecraft.world.entity.EntityType.Builder.<CannonballProjectile>of(CannonballProjectile::new,net.minecraft.world.entity.MobCategory.MISC).sized(.2f,.2f).clientTrackingRange(16).updateInterval(1).build("britannia_mod:cannonball_projectile"));
    public static final DeferredHolder<Block,CannonBlock> CANNON=BLOCKS.register("cannon",CannonBlock::new);
    public static final DeferredHolder<BlockEntityType<?>,BlockEntityType<CannonBlockEntity>> CONTROLLER=ENTITIES.register("cannon",()->BlockEntityType.Builder.of(CannonBlockEntity::new,CANNON.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>,BlockEntityType<CannonMemberBlockEntity>> MEMBER=ENTITIES.register("cannon_member",()->BlockEntityType.Builder.of(CannonMemberBlockEntity::new,CANNON.get()).build(null));
    public static final DeferredHolder<Block,com.seggellion.britannia_mod.cannon.pile.CannonPileBlock> PILE=BLOCKS.register("cannonball_pile",com.seggellion.britannia_mod.cannon.pile.CannonPileBlock::new);
    public static final DeferredHolder<BlockEntityType<?>,BlockEntityType<com.seggellion.britannia_mod.cannon.pile.CannonPileBlockEntity>> PILE_ENTITY=ENTITIES.register("cannonball_pile",()->BlockEntityType.Builder.of(com.seggellion.britannia_mod.cannon.pile.CannonPileBlockEntity::new,PILE.get()).build(null));
    public static Item deed(){return BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("britannia_mod","cannon_deed"));}
    public static void register(IEventBus bus){com.seggellion.britannia_mod.cannon.pile.CannonPileSources.register(bus);com.seggellion.britannia_mod.cannon.tree.CannonTreeData.register(bus);BLOCKS.register(bus);ENTITIES.register(bus);PROJECTILES.register(bus);}
    private CannonRegistry() {}
}
