package com.seggellion.britannia_mod.palm;

import com.seggellion.britannia_mod.BritanniaMod;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Block;
import net.minecraft.core.Holder;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.registries.DeferredItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.function.Supplier;
import java.util.ArrayList;
import java.util.List;

public final class PalmBlocks {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(BritanniaMod.MODID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(BritanniaMod.MODID);
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, BritanniaMod.MODID);
    private static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.ENTITY_TYPE, BritanniaMod.MODID);
    static final Supplier<EntityType<Display.BlockDisplay>> COCONUT_FALL = ENTITIES.register("coconut_fall",
            () -> EntityType.Builder.of(Display.BlockDisplay::new, MobCategory.MISC).sized(0, 0)
                    .clientTrackingRange(10).updateInterval(1).noSave().build("britannia_mod:coconut_fall"));

    public static final Supplier<PalmVisualBlock> COCONUT_BASE = BLOCKS.register("coconut_palm_base",
            () -> part("Coconut Palm Base", Block.box(4, 0, 4, 12, 12, 12), true, true));
    public static final Supplier<CoconutTrunkBlock> COCONUT_TRUNK = BLOCKS.register("coconut_palm_trunk",
            () -> new CoconutTrunkBlock(partProperties(true)));
    public static final Supplier<CoconutFrondBlock> COCONUT_FROND = BLOCKS.register("coconut_palm_frond",
            () -> new CoconutFrondBlock(Block.box(1, 2, 1, 15, 11, 15), partProperties(false)));
    public static final Supplier<PalmVisualBlock> PALMETTO_BASE = BLOCKS.register("dwarf_palmetto_base",
            () -> part("Dwarf Palmetto Base", Block.box(3, 0, 3, 13, 7, 13), true, true));
    public static final Supplier<DwarfFanBlock> PALMETTO_FAN = BLOCKS.register("dwarf_palmetto_fan",
            () -> new DwarfFanBlock(partProperties(false)));
    public static final DeferredItem<Item> COCONUT_SAPLING = ITEMS.register("coconut_palm_sapling",
            () -> new PalmPlanting(PalmSpecies.COCONUT, item("coconut_palm_sapling", "Coconut Palm Sapling")));
    public static final DeferredItem<Item> PALMETTO_SAPLING = ITEMS.register("dwarf_palmetto_sapling",
            () -> new PalmPlanting(PalmSpecies.DWARF_PALMETTO, item("dwarf_palmetto_sapling", "Dwarf Palmetto Sapling")));
    static final Parts ARECA = tier1(PalmSpecies.ARECA, "Areca Palm", 2.5);
    static final Parts BISMARCKIA = tier1(PalmSpecies.BISMARCKIA, "Bismarckia Palm", 5.5);
    static final Parts SPINDLE = tier1(PalmSpecies.SPINDLE, "Spindle Palm", 4.5);
    static final Parts NEEDLE = tier1(PalmSpecies.NEEDLE, "Needle Palm", 2);
    static final Parts SAW_PALMETTO = tier1(PalmSpecies.SAW_PALMETTO, "Saw Palmetto", 2.7);
    static final Parts MEDITERRANEAN_FAN = tier1(PalmSpecies.MEDITERRANEAN_FAN, "Mediterranean Fan Palm", 3);
    static final Parts LADY = tier1(PalmSpecies.LADY, "Lady Palm", 1.55);
    static final Parts PAUROTIS = tier1(PalmSpecies.PAUROTIS, "Paurotis Palm", 2);
    static final Parts FLORIDA_THATCH = tier1(PalmSpecies.FLORIDA_THATCH, "Florida Thatch Palm", 1.8);
    static final Parts CHINESE_FAN = tier1(PalmSpecies.CHINESE_FAN, "Chinese Fan Palm", 3.1);
    static final Parts WINDMILL = tier1(PalmSpecies.WINDMILL, "Windmill Palm", 2.9);
    static final Parts SABAL = tier1(PalmSpecies.SABAL, "Sabal Palm", 3.7);
    static final Parts MEXICAN_FAN = tier1(PalmSpecies.MEXICAN_FAN, "Mexican Fan Palm", 2.25);
    static final Parts CALIFORNIA_FAN = tier1(PalmSpecies.CALIFORNIA_FAN, "California Fan Palm", 5.2);
    static final Parts CANARY_ISLAND_DATE = tier1(PalmSpecies.CANARY_ISLAND_DATE, "Canary Island Date Palm", 6.1);
    static final Parts SYLVESTER_DATE = tier1(PalmSpecies.SYLVESTER_DATE, "Sylvester Date Palm", 3.9);
    static final Parts MEDJOOL = tier1(PalmSpecies.MEDJOOL, "Medjool Palm", 4.2);
    static final Parts ROEBELENII = tier1(PalmSpecies.ROEBELENII, "Roebelenii Palm", 2.1);
    static final Parts PINDO = tier1(PalmSpecies.PINDO, "Pindo Palm", 5.15);
    static final Parts MONTGOMERY = tier1(PalmSpecies.MONTGOMERY, "Montgomery Palm", 3.25);
    static final Parts KING_ALEXANDER = tier1(PalmSpecies.KING_ALEXANDER, "King Alexander Palm", 3.95);
    static final Parts ROYAL = tier1(PalmSpecies.ROYAL, "Royal Palm", 5.5);
    static final Parts ADONIDIA = tier1(PalmSpecies.ADONIDIA, "Adonidia Palm", 3.5);
    static final Parts SOLITAIRE = tier1(PalmSpecies.SOLITAIRE, "Solitaire Palm", 2.8);
    static final Parts FOXTAIL = tier1(PalmSpecies.FOXTAIL, "Foxtail Palm", 3.25);
    static final Parts QUEEN = tier1(PalmSpecies.QUEEN, "Queen Palm", 2.65);
    static final Parts FISHTAIL = tier1(PalmSpecies.FISHTAIL, "Fishtail Palm", 1.9);
    static final Parts QUEEN_SAGO = tier1(PalmSpecies.QUEEN_SAGO, "Queen Sago Palm", 4.6);
    public static final DeferredItem<Item> ARECA_SAPLING = ARECA.sapling();
    public static final DeferredItem<Item> BISMARCKIA_SAPLING = BISMARCKIA.sapling();
    public static final DeferredItem<Item> SPINDLE_SAPLING = SPINDLE.sapling();
    public static final DeferredItem<Item> NEEDLE_SAPLING = NEEDLE.sapling();
    public static final DeferredItem<Item> SAW_PALMETTO_SAPLING = SAW_PALMETTO.sapling();
    public static final DeferredItem<Item> MEDITERRANEAN_FAN_SAPLING = MEDITERRANEAN_FAN.sapling();
    public static final DeferredItem<Item> LADY_SAPLING = LADY.sapling();
    public static final DeferredItem<Item> PAUROTIS_SAPLING = PAUROTIS.sapling();
    public static final DeferredItem<Item> FLORIDA_THATCH_SAPLING = FLORIDA_THATCH.sapling();
    public static final DeferredItem<Item> CHINESE_FAN_SAPLING = CHINESE_FAN.sapling();
    public static final DeferredItem<Item> WINDMILL_SAPLING = WINDMILL.sapling();
    public static final DeferredItem<Item> SABAL_SAPLING = SABAL.sapling();
    public static final DeferredItem<Item> MEXICAN_FAN_SAPLING = MEXICAN_FAN.sapling();
    public static final DeferredItem<Item> CALIFORNIA_FAN_SAPLING = CALIFORNIA_FAN.sapling();
    public static final DeferredItem<Item> CANARY_ISLAND_DATE_SAPLING = CANARY_ISLAND_DATE.sapling();
    public static final DeferredItem<Item> SYLVESTER_DATE_SAPLING = SYLVESTER_DATE.sapling();
    public static final DeferredItem<Item> MEDJOOL_OFFSHOOT = MEDJOOL.sapling();
    public static final DeferredItem<Item> ROEBELENII_SAPLING = ROEBELENII.sapling();
    public static final DeferredItem<Item> PINDO_SAPLING = PINDO.sapling();
    public static final DeferredItem<Item> MONTGOMERY_SAPLING = MONTGOMERY.sapling();
    public static final DeferredItem<Item> KING_ALEXANDER_SAPLING = KING_ALEXANDER.sapling();
    public static final DeferredItem<Item> ROYAL_SAPLING = ROYAL.sapling();
    public static final DeferredItem<Item> ADONIDIA_SAPLING = ADONIDIA.sapling();
    public static final DeferredItem<Item> SOLITAIRE_SAPLING = SOLITAIRE.sapling();
    public static final DeferredItem<Item> FOXTAIL_SAPLING = FOXTAIL.sapling();
    public static final DeferredItem<Item> QUEEN_SAPLING = QUEEN.sapling();
    public static final DeferredItem<Item> FISHTAIL_SAPLING = FISHTAIL.sapling();
    public static final DeferredItem<Item> QUEEN_SAGO_SAPLING = QUEEN_SAGO.sapling();
    public static final Supplier<PalmVisualBlock> ATTACHED_COCONUT = BLOCKS.register("coconut_attached",
            () -> fruit("Attached Coconut", Block.box(4, 6, 4, 12, 15, 12)));
    public static final Supplier<PalmVisualBlock> RESTING_COCONUT = BLOCKS.register("coconut_resting",
            () -> fruit("Resting Coconut", Block.box(4, 0, 4, 12, 7, 12)));
    static final Supplier<BlockEntityType<CoconutBlockEntity>> FRUIT_IDENTITY = BLOCK_ENTITIES.register("coconut_identity",
            () -> BlockEntityType.Builder.of(CoconutBlockEntity::new, ATTACHED_COCONUT.get(), RESTING_COCONUT.get()).build(null));
    public static final DeferredItem<Item> WHOLE_COCONUT = ITEMS.register("whole_coconut",
            () -> new Item(item("whole_coconut", "Whole Coconut")));
    public static final DeferredItem<Item> PALM_WOOD_LOG = ITEMS.register("palm_wood_log",
            () -> new Item(item("palm_wood_log", "Palm Wood Log")));
    public static final DeferredItem<Item> DEHUSKED_COCONUT = ITEMS.register("dehusked_coconut",
            () -> new Item(item("dehusked_coconut", "De-husked Coconut")));
    public static final DeferredItem<Item> SPLIT_COCONUT = ITEMS.register("split_coconut",
            () -> new Item(item("split_coconut", "Split Coconut")
                    .food(new FoodProperties.Builder().nutrition(3).saturationModifier(.3F).build())));

    private PalmBlocks() {}

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        BLOCK_ENTITIES.register(bus);
        ENTITIES.register(bus);
    }

    public static boolean isBase(BlockState state) {
        return state.getBlock() instanceof PalmVisualBlock palm && palm.isBase();
    }

    static Item sapling(PalmSpecies species) {
        return switch (species) {
            case COCONUT -> COCONUT_SAPLING.get();
            case DWARF_PALMETTO -> PALMETTO_SAPLING.get();
            default -> parts(species).sapling().get();
        };
    }

    record Parts(Supplier<PalmVisualBlock> base, Supplier<PalmVisualBlock> stem,
                 Supplier<PalmVisualBlock> leaf, DeferredItem<Item> sapling) {}

    static Parts parts(PalmSpecies species) {
        return switch (species) {
            case ARECA -> ARECA;
            case BISMARCKIA -> BISMARCKIA;
            case SPINDLE -> SPINDLE;
            case NEEDLE -> NEEDLE;
            case SAW_PALMETTO -> SAW_PALMETTO;
            case MEDITERRANEAN_FAN -> MEDITERRANEAN_FAN;
            case LADY -> LADY;
            case PAUROTIS -> PAUROTIS;
            case FLORIDA_THATCH -> FLORIDA_THATCH;
            case CHINESE_FAN -> CHINESE_FAN;
            case WINDMILL -> WINDMILL;
            case SABAL -> SABAL;
            case MEXICAN_FAN -> MEXICAN_FAN;
            case CALIFORNIA_FAN -> CALIFORNIA_FAN;
            case CANARY_ISLAND_DATE -> CANARY_ISLAND_DATE;
            case SYLVESTER_DATE -> SYLVESTER_DATE;
            case MEDJOOL -> MEDJOOL;
            case ROEBELENII -> ROEBELENII;
            case PINDO -> PINDO;
            case MONTGOMERY -> MONTGOMERY;
            case KING_ALEXANDER -> KING_ALEXANDER;
            case ROYAL -> ROYAL;
            case ADONIDIA -> ADONIDIA;
            case SOLITAIRE -> SOLITAIRE;
            case FOXTAIL -> FOXTAIL;
            case QUEEN -> QUEEN;
            case FISHTAIL -> FISHTAIL;
            case QUEEN_SAGO -> QUEEN_SAGO;
            default -> throw new IllegalArgumentException("No expansion parts for " + species);
        };
    }

    public static List<Holder<Block>> axeTargets() {
        var bases = new ArrayList<Holder<Block>>();
        bases.add(COCONUT_BASE.get().builtInRegistryHolder());
        bases.add(PALMETTO_BASE.get().builtInRegistryHolder());
        for (var species : PalmSpecies.values()) {
            if (species.tier1()) bases.add(parts(species).base().get().builtInRegistryHolder());
        }
        return List.copyOf(bases);
    }

    static boolean isWoody(BlockState state, PalmSpecies species) {
        if (species == PalmSpecies.COCONUT) return state.is(COCONUT_TRUNK.get());
        // Roebelenii's short adult top is a full woody course. Other palms
        // reserve form 5 for a crownshaft, collar or decorative shoot.
        return species.tier1() && species != PalmSpecies.SAW_PALMETTO
                && state.is(parts(species).stem().get())
                && (species == PalmSpecies.ROEBELENII || state.getValue(PalmVisualBlock.FORM) != 5);
    }

    private static Parts tier1(PalmSpecies species, String name, double radius) {
        String id = species.getSerializedName();
        String propagationId = id + (species == PalmSpecies.MEDJOOL ? "_offshoot" : "_sapling");
        String propagationName = name + (species == PalmSpecies.MEDJOOL ? " Offshoot" : " Sapling");
        return new Parts(
                BLOCKS.register(id + "_base", () -> {
                    var shape = Block.box(3, 0, 3, 13, 12, 13);
                    if (species == PalmSpecies.BISMARCKIA) return new BismarckiaShaftBlock(name + " Base", shape, true, partProperties(true));
                    if (species == PalmSpecies.SPINDLE) return new SpindleShaftBlock(name + " Base", shape, true, partProperties(true));
                    if (species == PalmSpecies.ROYAL) return new RoyalShaftBlock(name + " Base", shape, true, partProperties(true));
                    return species == PalmSpecies.FOXTAIL
                            ? new FoxtailShaftBlock(name + " Base", shape, true, partProperties(true))
                            : part(name + " Base", shape, true, true);
                }),
                BLOCKS.register(id + "_stem", () -> {
                    if (species == PalmSpecies.ARECA) return new ArecaStemBlock(partProperties(true));
                    if (species == PalmSpecies.QUEEN_SAGO) return new QueenSagoStemBlock(name + " Stem", partProperties(true));
                    var shape = Block.box(8 - radius, 0, 8 - radius, 8 + radius, 16, 8 + radius);
                    if (species == PalmSpecies.BISMARCKIA) return new BismarckiaShaftBlock(name + " Stem", shape, false, partProperties(true));
                    if (species == PalmSpecies.SPINDLE) return new SpindleShaftBlock(name + " Stem", shape, false, partProperties(true));
                    if (species == PalmSpecies.ROYAL) return new RoyalShaftBlock(name + " Stem", shape, false, partProperties(true));
                    return species == PalmSpecies.FOXTAIL
                            ? new FoxtailShaftBlock(name + " Stem", shape, false, partProperties(true))
                            : part(name + " Stem", shape, true, false);
                }),
                BLOCKS.register(id + "_leaf", () -> species == PalmSpecies.CHINESE_FAN
                        ? new ChineseFanLeafBlock(partProperties(false))
                        : part(name + " Frond", Block.box(1, 0, 1, 15, 15, 15), false, false)),
                ITEMS.register(propagationId, () -> new PalmPlanting(species, item(propagationId, propagationName))));
    }

    private static Item.Properties item(String id, String name) {
        return new Item.Properties().component(DataComponents.ITEM_NAME,
                Component.translatableWithFallback("item." + BritanniaMod.MODID + "." + id, name));
    }

    private static PalmVisualBlock fruit(String name, VoxelShape shape) {
        return new CoconutBlock(name, shape, BlockBehaviour.Properties.of().strength(.2F).sound(SoundType.GRASS)
                .noCollission().noOcclusion().noLootTable().pushReaction(net.minecraft.world.level.material.PushReaction.BLOCK));
    }

    private static PalmVisualBlock part(String name, VoxelShape shape, boolean solid, boolean base) {
        return new PalmVisualBlock(name, shape, base, partProperties(solid));
    }

    private static BlockBehaviour.Properties partProperties(boolean solid) {
        var properties = BlockBehaviour.Properties.of()
                .strength(solid ? 0.8F : 0.2F)
                .sound(solid ? SoundType.WOOD : SoundType.GRASS)
                .noOcclusion()
                .noLootTable()
                .pushReaction(net.minecraft.world.level.material.PushReaction.BLOCK);
        if (!solid) properties.noCollission();
        return properties;
    }
}
