package com.seggellion.britannia_mod.appliance;

import java.util.EnumMap;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ApplianceRegistry {
    public static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(Registries.BLOCK,"britannia_mod");
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(Registries.ITEM,"britannia_mod");
    public static final DeferredRegister<BlockEntityType<?>> ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE,"britannia_mod");
    public static final EnumMap<ApplianceVariant,DeferredHolder<Block,ApplianceRootBlock>> ROOTS = new EnumMap<>(ApplianceVariant.class);
    public static final EnumMap<ApplianceVariant,DeferredHolder<Block,AppliancePartBlock>> PARTS = new EnumMap<>(ApplianceVariant.class);
    public static final EnumMap<ApplianceVariant,DeferredHolder<Item,ApplianceDeedItem>> DEEDS = new EnumMap<>(ApplianceVariant.class);
    public static final EnumMap<ApplianceMaterial,DeferredHolder<Block,ApplianceChimneyBlock>> CHIMNEYS = new EnumMap<>(ApplianceMaterial.class);
    public static final EnumMap<ApplianceMaterial,DeferredHolder<Block,ApplianceFragmentBlock>> FRAGMENTS = new EnumMap<>(ApplianceMaterial.class);
    public static final EnumMap<ApplianceMaterial,DeferredHolder<Block,ApplianceFragmentBlock>> BAKING_FLOORS = new EnumMap<>(ApplianceMaterial.class);
    static {
        for (ApplianceVariant v : ApplianceVariant.values()) {
            ROOTS.put(v,BLOCKS.register(v.id(),()->new ApplianceRootBlock(v)));
            PARTS.put(v,BLOCKS.register(v.id()+"_part",()->new AppliancePartBlock(v)));
            DEEDS.put(v,ITEMS.register(v.id()+"_deed",()->new ApplianceDeedItem(v)));
        }
        for (ApplianceMaterial m : ApplianceMaterial.values()) {
            CHIMNEYS.put(m,BLOCKS.register(m.name().toLowerCase(java.util.Locale.ROOT)+"_chimney",()->new ApplianceChimneyBlock(m)));
            FRAGMENTS.put(m,BLOCKS.register(m.name().toLowerCase(java.util.Locale.ROOT)+"_appliance_fragment",()->new ApplianceFragmentBlock(m)));
            BAKING_FLOORS.put(m,BLOCKS.register(m.name().toLowerCase(java.util.Locale.ROOT)+"_appliance_baking_floor",()->new ApplianceFragmentBlock(m,true)));
        }
    }
    public static final DeferredHolder<Item,Item> TINDER = ITEMS.register("appliance_tinder",()->new Item(new Item.Properties()));
    public static final DeferredHolder<BlockEntityType<?>,BlockEntityType<ApplianceBlockEntity>> CONTROLLER = ENTITIES.register("appliance",()->BlockEntityType.Builder.of(ApplianceBlockEntity::new,ROOTS.values().stream().map(DeferredHolder::get).toArray(Block[]::new)).build(null));
    public static final DeferredHolder<BlockEntityType<?>,BlockEntityType<ApplianceFragmentBlockEntity>> FRAGMENT_ENTITY = ENTITIES.register("appliance_fragment",()->BlockEntityType.Builder.of(ApplianceFragmentBlockEntity::new,java.util.stream.Stream.concat(FRAGMENTS.values().stream(),BAKING_FLOORS.values().stream()).map(DeferredHolder::get).toArray(Block[]::new)).build(null));
    public static void register(IEventBus bus) { BLOCKS.register(bus);ITEMS.register(bus);ENTITIES.register(bus); }
    private ApplianceRegistry() {}
}
