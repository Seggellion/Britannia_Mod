package com.seggellion.britannia_mod.registry;

import com.seggellion.britannia_mod.block.HorizontalFacingBlock;
import com.seggellion.britannia_mod.block.ManagedDepositBlock;
import com.seggellion.britannia_mod.block.DecorativePlantBlock;
import com.seggellion.britannia_mod.block.HedgeBushBlock;
import com.seggellion.britannia_mod.block.PoolOfBloodBlock;
import com.seggellion.britannia_mod.block.DecorativeMultiblockBlock;
import com.seggellion.britannia_mod.block.CrateBlock;
import com.seggellion.britannia_mod.block.CrateShapes;
import com.seggellion.britannia_mod.block.CrateStackBlock;
import com.seggellion.britannia_mod.block.WaterWellBlock;
import com.seggellion.britannia_mod.block.LadderMultiblockBlock;
import com.seggellion.britannia_mod.block.LoomBlock;
import com.seggellion.britannia_mod.block.SpinningWheelBlock;
import com.seggellion.britannia_mod.block.DisplayCaseBlock;
import com.seggellion.britannia_mod.block.TrainingDummyBlock;
import com.seggellion.britannia_mod.block.entity.TrainingDummyBlockEntity;
import com.seggellion.britannia_mod.block.entity.MoongateBlockEntity;
import com.seggellion.britannia_mod.block.DecorativePropBlock;
import com.seggellion.britannia_mod.block.DoubleWallBlock;
import com.seggellion.britannia_mod.block.SandstoneBattlementBlock;
import com.seggellion.britannia_mod.block.SandstoneWindowBlock;
import com.seggellion.britannia_mod.block.MirrorableWallBlock;
import com.seggellion.britannia_mod.block.WoodSupportFloorBlock;
import com.seggellion.britannia_mod.block.BannisterBlock;
import com.seggellion.britannia_mod.block.WoodenFenceBlock;
import com.seggellion.britannia_mod.block.PlasterWoodPostBlock;
import com.seggellion.britannia_mod.block.HouseFarmPlotBlock;
import com.seggellion.britannia_mod.block.VillaLampPostBlock;
import com.seggellion.britannia_mod.block.PlasterWallHalfBlock;
import com.seggellion.britannia_mod.block.PlasterWallBlankHalfBlock;
import com.seggellion.britannia_mod.block.CeilingJoistEdgeBlock;
import com.seggellion.britannia_mod.block.CeilingPanelBlock;
import com.seggellion.britannia_mod.block.CustomSandstoneBrickBlock;
import com.seggellion.britannia_mod.block.SandstoneBrickRoadBlock;
import com.seggellion.britannia_mod.block.SandstonePaverBlock;
import com.seggellion.britannia_mod.block.IronFenceBlock;
import com.seggellion.britannia_mod.block.TallThinBlock;
import com.seggellion.britannia_mod.block.TallDecorativeBlock;
import com.seggellion.britannia_mod.block.TallDecorative3Block;
import com.seggellion.britannia_mod.block.StalactiteBlock;
import com.seggellion.britannia_mod.block.HorizontalTallBlock;
import com.seggellion.britannia_mod.block.RotatingStoneWallBlock;
import com.seggellion.britannia_mod.block.GravestoneBlock;
import com.seggellion.britannia_mod.block.DoubleBedBlock;
import com.seggellion.britannia_mod.block.MoongateBlock;
import com.seggellion.britannia_mod.block.BrickFoundationBlock;
import com.seggellion.britannia_mod.block.FlagstoneBlock;
import com.seggellion.britannia_mod.structure.HouseSignBlock;
import com.seggellion.britannia_mod.structure.StoreSignBlock;
import com.seggellion.britannia_mod.block.BlankSignHolder;
import com.seggellion.britannia_mod.block.BaseOreBlock;
import com.seggellion.britannia_mod.block.BritanniaChestBlock;
import com.seggellion.britannia_mod.block.BritanniaLockableChestBlock;
import com.seggellion.britannia_mod.block.MoongateTopBlock;
import com.seggellion.britannia_mod.block.CarpetTeleporterBlock;
import com.seggellion.britannia_mod.block.CarpetDummyBlock;
import com.seggellion.britannia_mod.block.SmallForgeBlock;
import com.seggellion.britannia_mod.block.StatueBlock;
import com.seggellion.britannia_mod.block.WaterTroughBlock;
import com.seggellion.britannia_mod.block.ArmoireBlock;
import com.seggellion.britannia_mod.block.WaterBarrelBlock;
import com.seggellion.britannia_mod.block.FloorDecorationBlock;
import com.seggellion.britannia_mod.block.StatueCoupleBlock;
import com.seggellion.britannia_mod.block.LargeForgeBlock;
import com.seggellion.britannia_mod.block.BlueTentBlock;
import com.seggellion.britannia_mod.block.PurpleTentBlock;
import com.seggellion.britannia_mod.block.CobbleStoneWallBlock;
import com.seggellion.britannia_mod.block.OakWallBlock;
import com.seggellion.britannia_mod.block.FloorBlock;
import com.seggellion.britannia_mod.block.WoodenBoardFloorBlock;
import com.seggellion.britannia_mod.block.FloorSlabBlock;
import com.seggellion.britannia_mod.block.DungeonWallBlock;
import com.seggellion.britannia_mod.block.CaveBlock;
import com.seggellion.britannia_mod.block.GhostLightBlock;
import com.seggellion.britannia_mod.block.LogWallBlock;
import com.seggellion.britannia_mod.block.BirchWallBlock;
import com.seggellion.britannia_mod.block.PlasterWoodWallBlock;
import com.seggellion.britannia_mod.block.PlasterStoneWallBlock;
import com.seggellion.britannia_mod.block.DarkStoneWallBlock;
import com.seggellion.britannia_mod.block.StoneWallBlock;
import com.seggellion.britannia_mod.block.BrickWallBlock;
import com.seggellion.britannia_mod.block.PitcherBlock;
import com.seggellion.britannia_mod.block.SmallForgeBlockEntity;
import com.seggellion.britannia_mod.block.LargeForgeBlockEntity;
import com.seggellion.britannia_mod.block.BlueTentBlockEntity;
import com.seggellion.britannia_mod.block.PurpleTentBlockEntity;
import com.seggellion.britannia_mod.block.ChairBlock;
import com.seggellion.britannia_mod.block.RotatableFurnitureBlock;
import com.seggellion.britannia_mod.block.WoodSpawnBlock;
import com.seggellion.britannia_mod.block.MetalSpawnBlock;
import com.seggellion.britannia_mod.block.StoneSpawnBlock;
import com.seggellion.britannia_mod.block.HorseSpawnBlock;
import com.seggellion.britannia_mod.block.BlacksmithSpawnBlock;
import com.seggellion.britannia_mod.block.ExtendedLightChandelierBlock;
import com.seggellion.britannia_mod.block.CandelabraBlock;
import com.seggellion.britannia_mod.block.HalfBlock;
import com.seggellion.britannia_mod.block.QuarterBlock;
import com.seggellion.britannia_mod.block.ThreeQuarterBlock;
import com.seggellion.britannia_mod.block.HouseLotBlock;
import com.seggellion.britannia_mod.block.TopOnlySlabBlock;
import com.seggellion.britannia_mod.block.VariantTopOnlySlabBlock;
import com.seggellion.britannia_mod.block.WindowCollisionBlock;
import com.seggellion.britannia_mod.block.MultiCellWindowBlock;
import com.seggellion.britannia_mod.block.WindowFootprint;
import com.seggellion.britannia_mod.block.StoneFloorBlock;
import com.seggellion.britannia_mod.block.CustomStoneStairsBlock;
import com.seggellion.britannia_mod.block.BrickFoundationStairsBlock;
import com.seggellion.britannia_mod.block.entity.HouseLotBlockEntity;
import com.seggellion.britannia_mod.block.entity.WoodSpawnBlockEntity;
import com.seggellion.britannia_mod.block.entity.MetalSpawnBlockEntity;
import com.seggellion.britannia_mod.block.entity.StoneSpawnBlockEntity;
import com.seggellion.britannia_mod.block.entity.HorseSpawnBlockEntity;
import com.seggellion.britannia_mod.block.entity.AdaptiveRoofBlockEntity;
import com.seggellion.britannia_mod.block.entity.BlacksmithSpawnBlockEntity;
import com.seggellion.britannia_mod.block.entity.BritanniaChestBlockEntity;
import com.seggellion.britannia_mod.block.entity.CrateBlockEntity;
import com.seggellion.britannia_mod.block.entity.CrateStackBlockEntity;
import com.seggellion.britannia_mod.block.entity.ArmoireBlockEntity;
import com.seggellion.britannia_mod.block.BritanniaSpawnBlock;
import com.seggellion.britannia_mod.block.ChessBoardBlock;
import com.seggellion.britannia_mod.block.entity.BritanniaSpawnBlockEntity;
import com.seggellion.britannia_mod.block.TraderSpawnBlock;
import com.seggellion.britannia_mod.block.MerchantSpawnBlock;
import com.seggellion.britannia_mod.block.entity.TraderSpawnBlockEntity;
import com.seggellion.britannia_mod.block.QuestGiverSpawnBlock;
import com.seggellion.britannia_mod.block.ServiceNpcSpawnBlock;
import com.seggellion.britannia_mod.block.entity.QuestGiverSpawnBlockEntity;
import com.seggellion.britannia_mod.block.QuestDestinationBlock;
import com.seggellion.britannia_mod.block.DecorativeItems3x3Block;

import com.seggellion.britannia_mod.block.HangingItemBlock;
import com.seggellion.britannia_mod.block.DungeonMoongateBlock;
import com.seggellion.britannia_mod.block.DungeonMoongateTopBlock;
import com.seggellion.britannia_mod.block.entity.DungeonMoongateBlockEntity;
import com.seggellion.britannia_mod.block.TopOakWallBlock;
import com.seggellion.britannia_mod.block.MetalDoorBlock;
import com.seggellion.britannia_mod.block.TripleMetalDoorBlock;
import com.seggellion.britannia_mod.block.LockableDoorBlock;
import com.seggellion.britannia_mod.block.AutoClosingDoorBlock;
import com.seggellion.britannia_mod.block.ThinWall;
import com.seggellion.britannia_mod.block.ThreeHeightLightBlock;
import com.seggellion.britannia_mod.block.CaveFloorBlock;
import com.seggellion.britannia_mod.registry.SignBlockRegistry;
import com.seggellion.britannia_mod.block.GrapeVineBlock;
import com.seggellion.britannia_mod.block.JuicePressBlock;
import com.seggellion.britannia_mod.block.WineBarrelBlock;
import com.seggellion.britannia_mod.block.WineBottleBlock;
import com.seggellion.britannia_mod.block.TrashBarrelBlock;
import com.seggellion.britannia_mod.block.CommunityFarmBlock;
import com.seggellion.britannia_mod.block.CommunityHoedFarmBlock;
import com.seggellion.britannia_mod.block.FarmingBlock;
import com.seggellion.britannia_mod.block.FlowerBlock;
import com.seggellion.britannia_mod.block.ManagedVegetationControllerBlock;
import com.seggellion.britannia_mod.block.ManagedFlowerBlock;
import com.seggellion.britannia_mod.block.SulphurousAshBlock;
import com.seggellion.britannia_mod.block.BlackLippedOysterBlock;
import com.seggellion.britannia_mod.block.DungBlock;
import com.seggellion.britannia_mod.block.BloodMossBlock;
import com.seggellion.britannia_mod.block.CornStalkBlock;
import com.seggellion.britannia_mod.block.GrapeArborBlock;
import com.seggellion.britannia_mod.block.TrellisBlock;
import com.seggellion.britannia_mod.block.OrangeTreeRootBlock;
import com.seggellion.britannia_mod.block.OrangeTreeBranchBlock;
import com.seggellion.britannia_mod.block.OrangeTreeLeafBlock;
import com.seggellion.britannia_mod.block.OrangeTreeTrunkBlock;
import com.seggellion.britannia_mod.block.OrangeFruitBlock;
import com.seggellion.britannia_mod.block.WeightedWoodBlock;


import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.ChainBlock;
import com.seggellion.britannia_mod.block.ArchitectSpawnBlock;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.minecraft.world.level.block.entity.BlockEntityType;

import java.util.Map;
import java.util.HashMap;

public class BlockRegistry {
    public static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(
            net.minecraft.core.registries.Registries.BLOCK, "britannia_mod");

    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITY_TYPES = DeferredRegister.create(
            net.minecraft.core.registries.Registries.BLOCK_ENTITY_TYPE, "britannia_mod");

// Farming: Grapes
public static final DeferredHolder<Block, GrapeVineBlock> GRAPE_VINE_BLOCK = BLOCKS.register(
    "grape_vine_block",
    () -> new GrapeVineBlock(GrapeVineBlock.getProperties())
);

    // Processing: Juice Press
    public static final DeferredHolder<Block, JuicePressBlock> JUICE_PRESS = BLOCKS.register(
            "juice_press",
            () -> new JuicePressBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.WOOD)
                    .strength(2.0f)
                    .sound(SoundType.WOOD)
                    .noOcclusion())
    );

    // Storage: Wine Barrel
    public static final DeferredHolder<Block, WineBarrelBlock> WINE_BARREL = BLOCKS.register(
            "wine_barrel",
            () -> new WineBarrelBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.WOOD)
                    .strength(2.5f)
                    .sound(SoundType.WOOD)
                    .noOcclusion())
    );

private static BlockBehaviour.Properties bottleProps() {
    return BlockBehaviour.Properties.of()
            .mapColor(net.minecraft.world.level.material.MapColor.COLOR_GREEN)
            .strength(0.5f)
            .sound(net.minecraft.world.level.block.SoundType.GLASS)
            .noOcclusion();
}

public static final DeferredHolder<Block, WineBottleBlock> WINE_BOTTLE_GREEN_BLOCK = BLOCKS.register("wine_bottle_green",
        () -> new WineBottleBlock(bottleProps()));

public static final DeferredHolder<Block, WineBottleBlock> WINE_BOTTLE_BROWN_BLOCK = BLOCKS.register("wine_bottle_brown",
        () -> new WineBottleBlock(bottleProps()));

public static final DeferredHolder<Block, WineBottleBlock> WINE_BOTTLE_BLUE_BLOCK = BLOCKS.register("wine_bottle_blue",
        () -> new WineBottleBlock(bottleProps()));

public static final DeferredHolder<Block, WineBottleBlock> WINE_BOTTLE_CLEAR_BLOCK = BLOCKS.register("wine_bottle_clear",
        () -> new WineBottleBlock(bottleProps()));

// Custom Soil
public static final DeferredHolder<Block, CommunityFarmBlock> COMMUNITY_FARM_BLOCK = BLOCKS.register(
            "community_farm_block",
            () -> new CommunityFarmBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.DIRT)
                    .strength(0.6F)
                    .sound(SoundType.GRAVEL)
                    .isViewBlocking((state, level, pos) -> true)
                    .isSuffocating((state, level, pos) -> true))
    );

public static final DeferredHolder<Block, CommunityHoedFarmBlock> COMMUNITY_HOED_FARM_BLOCK = BLOCKS.register(
            "community_hoed_farm_block",
            () -> new CommunityHoedFarmBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.DIRT)
                    .strength(0.6F)
                    .sound(SoundType.GRAVEL)
                    .isViewBlocking((state, level, pos) -> true)
                    .isSuffocating((state, level, pos) -> true))
    );

public static final DeferredHolder<Block, FarmingBlock> FARMING_BLOCK = BLOCKS.register(
            "farming_block",
            () -> new FarmingBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.DIRT)
                    .strength(0.6F)
                    .sound(SoundType.GRAVEL)
                    .isViewBlocking((state, level, pos) -> true)
                    .isSuffocating((state, level, pos) -> true))
    );

public static final DeferredHolder<Block, FlowerBlock> FLOWER_BLOCK = BLOCKS.register(
            "flower_block",
            () -> new FlowerBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.DIRT)
                    .strength(0.6F)
                    .sound(SoundType.GRAVEL)
                    .isViewBlocking((state, level, pos) -> true)
                    .isSuffocating((state, level, pos) -> true))
    );

public static final DeferredHolder<Block, ManagedVegetationControllerBlock> MANAGED_VEGETATION_CONTROLLER = BLOCKS.register(
            "managed_vegetation_controller",
            () -> new ManagedVegetationControllerBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.NONE)
                    .noCollission()
                    .noOcclusion()
                    .instabreak()
                    .replaceable()
                    .sound(SoundType.GRASS)
                    .isViewBlocking((state, level, pos) -> false)
                    .isSuffocating((state, level, pos) -> false))
    );

public static final DeferredHolder<Block, ManagedFlowerBlock> MANAGED_FLOWER = BLOCKS.register(
        "managed_flower",
        () -> new ManagedFlowerBlock(BlockBehaviour.Properties.of()
                .mapColor(MapColor.PLANT)
                .noCollission()
                .noOcclusion()
                .instabreak()
                .sound(SoundType.GRASS)
                .pushReaction(PushReaction.DESTROY))
);

public static final DeferredHolder<Block, com.seggellion.britannia_mod.block.SaltpeterBlock> SALTPETER_PATCH = BLOCKS.register(
        "saltpeter_patch", () -> new com.seggellion.britannia_mod.block.SaltpeterBlock(BlockBehaviour.Properties.of()
                .strength(0.1F).sound(SoundType.SAND).noCollission().noOcclusion()));

public static final DeferredHolder<Block, SulphurousAshBlock> SULPHUROUS_ASH_PATCH = BLOCKS.register(
        "sulphurous_ash_patch",
        () -> new SulphurousAshBlock(BlockBehaviour.Properties.of()
                .mapColor(MapColor.COLOR_YELLOW)
                .strength(0.1F)
                .sound(SoundType.SAND)
                .noCollission()
                .noOcclusion()
                .pushReaction(PushReaction.DESTROY))
);

public static final DeferredHolder<Block, BlackLippedOysterBlock> BLACK_LIPPED_OYSTER = BLOCKS.register(
        "black_lipped_oyster",
        () -> new BlackLippedOysterBlock(BlockBehaviour.Properties.of()
                .mapColor(MapColor.COLOR_PURPLE)
                .strength(0.4F)
                .sound(SoundType.CALCITE)
                .noCollission()
                .noOcclusion()
                .pushReaction(PushReaction.DESTROY))
);

public static final DeferredHolder<Block, DungBlock> DUNG = BLOCKS.register(
        "dung",
        () -> new DungBlock(BlockBehaviour.Properties.of()
                .mapColor(MapColor.COLOR_BROWN)
                .strength(0.1F)
                .sound(SoundType.MUD)
                .noCollission()
                .noOcclusion()
                .pushReaction(PushReaction.DESTROY))
);

public static final DeferredHolder<Block, BloodMossBlock> BLOOD_MOSS = BLOCKS.register(
        "blood_moss",
        () -> new BloodMossBlock(BlockBehaviour.Properties.of()
                .mapColor(MapColor.COLOR_RED)
                .replaceable()
                .noCollission()
                .instabreak()
                .sound(SoundType.MOSS_CARPET)
                .noOcclusion()
                .pushReaction(PushReaction.DESTROY))
);

public static final DeferredHolder<Block, GrapeArborBlock> GRAPE_ARBOR_BLOCK = BLOCKS.register(
            "grape_arbor_block",
            () -> new GrapeArborBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.PLANT)
                    .strength(0.2F)
                    .sound(SoundType.CROP)
                    .noOcclusion()
                    .noLootTable())
    );

    public static final DeferredHolder<Block, CornStalkBlock> CORN_STALK_BLOCK = BLOCKS.register(
            "corn_stalk_block",
            () -> new CornStalkBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.PLANT)
                    .strength(0.2F)
                    .sound(SoundType.CROP)
                    .noCollission()
                    .noOcclusion())
    );

public static final DeferredHolder<Block, TrellisBlock> TRELLIS_BLOCK = BLOCKS.register(
            "trellis_block",
            () -> new TrellisBlock(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(2.0f).noOcclusion())
    );

public static final DeferredHolder<Block, WeightedWoodBlock> WEIGHTED_WOOD_BLOCK = BLOCKS.register(
            "weighted_wood_block",
            () -> new WeightedWoodBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_LOG)
                    .strength(2.0F)
                    .sound(SoundType.WOOD))
    );

public static final DeferredHolder<Block, OrangeTreeRootBlock> ORANGE_TREE_ROOT_BLOCK = BLOCKS.register(
            "orange_tree_root",
            () -> new OrangeTreeRootBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.WOOD)
                    .strength(1.2F)
                    .sound(SoundType.WOOD)
                    .randomTicks())
    );

public static final DeferredHolder<Block, OrangeTreeTrunkBlock> ORANGE_TREE_TRUNK_BLOCK = BLOCKS.register(
            "orange_tree_trunk",
            () -> new OrangeTreeTrunkBlock("orange", fruitTreeTrunkProperties())
    );

public static final DeferredHolder<Block, OrangeTreeBranchBlock> ORANGE_TREE_BRANCH_BLOCK = BLOCKS.register(
            "orange_tree_branch",
            () -> new OrangeTreeBranchBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.WOOD)
                    .strength(0.8F)
                    .sound(SoundType.WOOD)
                    .noOcclusion())
    );

public static final DeferredHolder<Block, OrangeTreeLeafBlock> ORANGE_TREE_LEAF_BLOCK = BLOCKS.register(
            "orange_tree_leaf",
            () -> new OrangeTreeLeafBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.PLANT)
                    .strength(0.2F)
                    .sound(SoundType.GRASS)
                    .noOcclusion())
    );

public static final DeferredHolder<Block, OrangeFruitBlock> ORANGE_FRUIT_BLOCK = BLOCKS.register(
            "orange_fruit",
            () -> new OrangeFruitBlock("orange", BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_ORANGE)
                    .strength(0.2F)
                    .sound(SoundType.GRASS)
                    .noCollission()
                    .noOcclusion())
    );

private static BlockBehaviour.Properties fruitTreeRootProperties() {
    return BlockBehaviour.Properties.of()
            .mapColor(MapColor.WOOD)
            .strength(1.2F)
            .sound(SoundType.WOOD)
            .randomTicks();
}

private static BlockBehaviour.Properties fruitTreeBranchProperties() {
    return BlockBehaviour.Properties.of()
            .mapColor(MapColor.WOOD)
            .strength(0.8F)
            .sound(SoundType.WOOD)
            .noOcclusion();
}

private static BlockBehaviour.Properties fruitTreeTrunkProperties() {
    return BlockBehaviour.Properties.of()
            .mapColor(MapColor.WOOD)
            .strength(1.0F)
            .sound(SoundType.WOOD)
            .noOcclusion();
}

private static BlockBehaviour.Properties fruitTreeLeafProperties() {
    return BlockBehaviour.Properties.of()
            .mapColor(MapColor.PLANT)
            .strength(0.2F)
            .sound(SoundType.GRASS)
            .noOcclusion();
}

private static BlockBehaviour.Properties fruitBlockProperties(MapColor color) {
    return BlockBehaviour.Properties.of()
            .mapColor(color)
            .strength(0.2F)
            .sound(SoundType.GRASS)
            .noCollission()
            .noOcclusion();
}

public static final DeferredHolder<Block, OrangeTreeRootBlock> LEMON_TREE_ROOT_BLOCK = BLOCKS.register(
        "lemon_tree_root", () -> new OrangeTreeRootBlock("lemon", fruitTreeRootProperties()));
public static final DeferredHolder<Block, OrangeTreeTrunkBlock> LEMON_TREE_TRUNK_BLOCK = BLOCKS.register(
        "lemon_tree_trunk", () -> new OrangeTreeTrunkBlock("lemon", fruitTreeTrunkProperties()));
public static final DeferredHolder<Block, OrangeTreeBranchBlock> LEMON_TREE_BRANCH_BLOCK = BLOCKS.register(
        "lemon_tree_branch", () -> new OrangeTreeBranchBlock("lemon", fruitTreeBranchProperties()));
public static final DeferredHolder<Block, OrangeTreeLeafBlock> LEMON_TREE_LEAF_BLOCK = BLOCKS.register(
        "lemon_tree_leaf", () -> new OrangeTreeLeafBlock("lemon", fruitTreeLeafProperties()));
public static final DeferredHolder<Block, OrangeFruitBlock> LEMON_FRUIT_BLOCK = BLOCKS.register(
        "lemon_fruit", () -> new OrangeFruitBlock("lemon", fruitBlockProperties(MapColor.COLOR_YELLOW)));

public static final DeferredHolder<Block, OrangeTreeRootBlock> LIME_TREE_ROOT_BLOCK = BLOCKS.register(
        "lime_tree_root", () -> new OrangeTreeRootBlock("lime", fruitTreeRootProperties()));
public static final DeferredHolder<Block, OrangeTreeTrunkBlock> LIME_TREE_TRUNK_BLOCK = BLOCKS.register(
        "lime_tree_trunk", () -> new OrangeTreeTrunkBlock("lime", fruitTreeTrunkProperties()));
public static final DeferredHolder<Block, OrangeTreeBranchBlock> LIME_TREE_BRANCH_BLOCK = BLOCKS.register(
        "lime_tree_branch", () -> new OrangeTreeBranchBlock("lime", fruitTreeBranchProperties()));
public static final DeferredHolder<Block, OrangeTreeLeafBlock> LIME_TREE_LEAF_BLOCK = BLOCKS.register(
        "lime_tree_leaf", () -> new OrangeTreeLeafBlock("lime", fruitTreeLeafProperties()));
public static final DeferredHolder<Block, OrangeFruitBlock> LIME_FRUIT_BLOCK = BLOCKS.register(
        "lime_fruit", () -> new OrangeFruitBlock("lime", fruitBlockProperties(MapColor.COLOR_LIGHT_GREEN)));

public static final DeferredHolder<Block, OrangeTreeRootBlock> PEAR_TREE_ROOT_BLOCK = BLOCKS.register(
        "pear_tree_root", () -> new OrangeTreeRootBlock("pear", fruitTreeRootProperties()));
public static final DeferredHolder<Block, OrangeTreeTrunkBlock> PEAR_TREE_TRUNK_BLOCK = BLOCKS.register(
        "pear_tree_trunk", () -> new OrangeTreeTrunkBlock("pear", fruitTreeTrunkProperties()));
public static final DeferredHolder<Block, OrangeTreeBranchBlock> PEAR_TREE_BRANCH_BLOCK = BLOCKS.register(
        "pear_tree_branch", () -> new OrangeTreeBranchBlock("pear", fruitTreeBranchProperties()));
public static final DeferredHolder<Block, OrangeTreeLeafBlock> PEAR_TREE_LEAF_BLOCK = BLOCKS.register(
        "pear_tree_leaf", () -> new OrangeTreeLeafBlock("pear", fruitTreeLeafProperties()));
public static final DeferredHolder<Block, OrangeFruitBlock> PEAR_FRUIT_BLOCK = BLOCKS.register(
        "pear_fruit", () -> new OrangeFruitBlock("pear", fruitBlockProperties(MapColor.COLOR_LIGHT_GREEN)));

public static final DeferredHolder<Block, OrangeTreeRootBlock> PEACH_TREE_ROOT_BLOCK = BLOCKS.register(
        "peach_tree_root", () -> new OrangeTreeRootBlock("peach", fruitTreeRootProperties()));
public static final DeferredHolder<Block, OrangeTreeTrunkBlock> PEACH_TREE_TRUNK_BLOCK = BLOCKS.register(
        "peach_tree_trunk", () -> new OrangeTreeTrunkBlock("peach", fruitTreeTrunkProperties()));
public static final DeferredHolder<Block, OrangeTreeBranchBlock> PEACH_TREE_BRANCH_BLOCK = BLOCKS.register(
        "peach_tree_branch", () -> new OrangeTreeBranchBlock("peach", fruitTreeBranchProperties()));
public static final DeferredHolder<Block, OrangeTreeLeafBlock> PEACH_TREE_LEAF_BLOCK = BLOCKS.register(
        "peach_tree_leaf", () -> new OrangeTreeLeafBlock("peach", fruitTreeLeafProperties()));
public static final DeferredHolder<Block, OrangeFruitBlock> PEACH_FRUIT_BLOCK = BLOCKS.register(
        "peach_fruit", () -> new OrangeFruitBlock("peach", fruitBlockProperties(MapColor.TERRACOTTA_ORANGE)));

public static final DeferredHolder<Block, OrangeTreeRootBlock> APPLE_TREE_ROOT_BLOCK = BLOCKS.register(
        "apple_tree_root", () -> new OrangeTreeRootBlock("apple", fruitTreeRootProperties()));
public static final DeferredHolder<Block, OrangeTreeTrunkBlock> APPLE_TREE_TRUNK_BLOCK = BLOCKS.register(
        "apple_tree_trunk", () -> new OrangeTreeTrunkBlock("apple", fruitTreeTrunkProperties()));
public static final DeferredHolder<Block, OrangeTreeBranchBlock> APPLE_TREE_BRANCH_BLOCK = BLOCKS.register(
        "apple_tree_branch", () -> new OrangeTreeBranchBlock("apple", fruitTreeBranchProperties()));
public static final DeferredHolder<Block, OrangeTreeLeafBlock> APPLE_TREE_LEAF_BLOCK = BLOCKS.register(
        "apple_tree_leaf", () -> new OrangeTreeLeafBlock("apple", fruitTreeLeafProperties()));
public static final DeferredHolder<Block, OrangeFruitBlock> APPLE_FRUIT_BLOCK = BLOCKS.register(
        "apple_fruit", () -> new OrangeFruitBlock("apple", fruitBlockProperties(MapColor.COLOR_RED)));

public static final DeferredHolder<Block, OrangeTreeRootBlock> CHERRY_TREE_ROOT_BLOCK = BLOCKS.register(
        "cherry_tree_root", () -> new OrangeTreeRootBlock("cherries", fruitTreeRootProperties()));
public static final DeferredHolder<Block, OrangeTreeTrunkBlock> CHERRY_TREE_TRUNK_BLOCK = BLOCKS.register(
        "cherry_tree_trunk", () -> new OrangeTreeTrunkBlock("cherries", fruitTreeTrunkProperties()));
public static final DeferredHolder<Block, OrangeTreeBranchBlock> CHERRY_TREE_BRANCH_BLOCK = BLOCKS.register(
        "cherry_tree_branch", () -> new OrangeTreeBranchBlock("cherries", fruitTreeBranchProperties()));
public static final DeferredHolder<Block, OrangeTreeLeafBlock> CHERRY_TREE_LEAF_BLOCK = BLOCKS.register(
        "cherry_tree_leaf", () -> new OrangeTreeLeafBlock("cherries", fruitTreeLeafProperties()));
public static final DeferredHolder<Block, OrangeFruitBlock> CHERRY_FRUIT_BLOCK = BLOCKS.register(
        "cherry_fruit", () -> new OrangeFruitBlock("cherries", fruitBlockProperties(MapColor.COLOR_RED)));

public static final DeferredHolder<Block, OrangeTreeRootBlock> OLIVE_TREE_ROOT_BLOCK = BLOCKS.register(
        "olive_tree_root", () -> new OrangeTreeRootBlock("olive", fruitTreeRootProperties()));
public static final DeferredHolder<Block, OrangeTreeTrunkBlock> OLIVE_TREE_TRUNK_BLOCK = BLOCKS.register(
        "olive_tree_trunk", () -> new OrangeTreeTrunkBlock("olive", fruitTreeTrunkProperties()));
public static final DeferredHolder<Block, OrangeTreeBranchBlock> OLIVE_TREE_BRANCH_BLOCK = BLOCKS.register(
        "olive_tree_branch", () -> new OrangeTreeBranchBlock("olive", fruitTreeBranchProperties()));
public static final DeferredHolder<Block, OrangeTreeLeafBlock> OLIVE_TREE_LEAF_BLOCK = BLOCKS.register(
        "olive_tree_leaf", () -> new OrangeTreeLeafBlock("olive", fruitTreeLeafProperties()));
public static final DeferredHolder<Block, OrangeFruitBlock> OLIVE_FRUIT_BLOCK = BLOCKS.register(
        "olive_fruit", () -> new OrangeFruitBlock("olive", fruitBlockProperties(MapColor.COLOR_GREEN)));

public static final DeferredHolder<Block, OrangeTreeRootBlock> PLUM_TREE_ROOT_BLOCK = BLOCKS.register(
        "plum_tree_root", () -> new OrangeTreeRootBlock("plum", fruitTreeRootProperties()));
public static final DeferredHolder<Block, OrangeTreeTrunkBlock> PLUM_TREE_TRUNK_BLOCK = BLOCKS.register(
        "plum_tree_trunk", () -> new OrangeTreeTrunkBlock("plum", fruitTreeTrunkProperties()));
public static final DeferredHolder<Block, OrangeTreeBranchBlock> PLUM_TREE_BRANCH_BLOCK = BLOCKS.register(
        "plum_tree_branch", () -> new OrangeTreeBranchBlock("plum", fruitTreeBranchProperties()));
public static final DeferredHolder<Block, OrangeTreeLeafBlock> PLUM_TREE_LEAF_BLOCK = BLOCKS.register(
        "plum_tree_leaf", () -> new OrangeTreeLeafBlock("plum", fruitTreeLeafProperties()));
public static final DeferredHolder<Block, OrangeFruitBlock> PLUM_FRUIT_BLOCK = BLOCKS.register(
        "plum_fruit", () -> new OrangeFruitBlock("plum", fruitBlockProperties(MapColor.COLOR_PURPLE)));


    // --- Pitchers (Blocks) ---

    public static final DeferredHolder<Block, PitcherBlock> PITCHER_EMPTY_BLOCK = BLOCKS.register(
            "pitcher_empty",
            () -> new PitcherBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.TERRACOTTA_ORANGE)
                    .strength(1.0f)
                    .noOcclusion())
    );

    // Red Grape Juice
    public static final DeferredHolder<Block, PitcherBlock> PITCHER_RED_GRAPE_JUICE_BLOCK = BLOCKS.register(
            "pitcher_red_grape_juice",
            () -> new PitcherBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_RED).strength(1.0f).noOcclusion())
    );

    // White Grape Juice
    public static final DeferredHolder<Block, PitcherBlock> PITCHER_WHITE_GRAPE_JUICE_BLOCK = BLOCKS.register(
            "pitcher_white_grape_juice",
            () -> new PitcherBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_YELLOW).strength(1.0f).noOcclusion())
    );
    

// Spawn Blocks

    public static final DeferredHolder<Block, TraderSpawnBlock> TRADER_SPAWN_BLOCK =
            BLOCKS.register("trader_spawn_block", TraderSpawnBlock::new);

    public static final DeferredHolder<Block, MerchantSpawnBlock> MERCHANT_SPAWN_BLOCK =
            BLOCKS.register("merchant_spawn_block", MerchantSpawnBlock::new);

    public static final DeferredHolder<Block, QuestGiverSpawnBlock> QUEST_GIVER_SPAWN_BLOCK =
            BLOCKS.register("quest_giver_spawn_block", QuestGiverSpawnBlock::new);

    public static final DeferredHolder<Block, ServiceNpcSpawnBlock> SERVICE_NPC_SPAWN_BLOCK =
            BLOCKS.register("service_npc_spawn_block", ServiceNpcSpawnBlock::new);

public static final DeferredHolder<Block, QuestDestinationBlock> QUEST_DESTINATION_BLOCK =
            BLOCKS.register("quest_destination_block", QuestDestinationBlock::new);

    public static final DeferredHolder<Block, BritanniaSpawnBlock> BRITANNIA_SPAWN_BLOCK =
            BLOCKS.register("britannia_spawn_block", BritanniaSpawnBlock::new);

public static final DeferredHolder<Block, TrashBarrelBlock> TRASH_BARREL_BLOCK =
        BLOCKS.register("trash_barrel", () -> new TrashBarrelBlock(
                BlockBehaviour.Properties.of()
                        .strength(2.5f)
                        .noOcclusion()
        ));

// Custom fraction blocks
    public static final DeferredHolder<Block, Block> CAVE_FLOOR_BLOCK = BLOCKS.register(
        "cave_floor",
        () -> new CaveFloorBlock(BlockBehaviour.Properties.of()
            .mapColor(MapColor.DIRT)
            .strength(0.8f)
            .noOcclusion())
    );

        public static final DeferredHolder<Block, Block> QUARTER_DIRT_BLOCK = BLOCKS.register(
        "quarter_dirt_block", 
        () -> new QuarterBlock(BlockBehaviour.Properties.of().mapColor(MapColor.DIRT).strength(0.5f))
        );

        public static final DeferredHolder<Block, HouseSignBlock> HOUSE_SIGN_BLOCK =
            BLOCKS.register("house_sign", HouseSignBlock::new);

    
       public static final DeferredHolder<Block, Block> HALF_DIRT_BLOCK = BLOCKS.register(
        "half_dirt_block", 
        () -> new HalfBlock(BlockBehaviour.Properties.of().mapColor(MapColor.DIRT).strength(0.5f))
        );
        
        public static final DeferredHolder<Block, Block> THREE_QUARTER_DIRT_BLOCK = BLOCKS.register(
        "three_quarter_dirt_block", 
        () -> new ThreeQuarterBlock(BlockBehaviour.Properties.of().mapColor(MapColor.DIRT).strength(0.5f))
        );

        public static final DeferredHolder<Block, Block> QUARTER_GRASS_BLOCK = BLOCKS.register(
        "quarter_grass_block", 
        () -> new QuarterBlock(BlockBehaviour.Properties.of().mapColor(MapColor.DIRT).strength(0.5f))
        );

       public static final DeferredHolder<Block, Block> HALF_GRASS_BLOCK = BLOCKS.register(
        "half_grass_block", 
        () -> new HalfBlock(BlockBehaviour.Properties.of().mapColor(MapColor.DIRT).strength(0.5f))
        );
        
        public static final DeferredHolder<Block, Block> THREE_QUARTER_GRASS_BLOCK = BLOCKS.register(
        "three_quarter_grass_block", 
        () -> new ThreeQuarterBlock(BlockBehaviour.Properties.of().mapColor(MapColor.DIRT).strength(0.5f))
        );

        public static final DeferredHolder<Block, Block> QUARTER_DEEPSLATE_COBBLESTONE_BLOCK = BLOCKS.register(
        "quarter_deepslate_cobblestone_block", 
        () -> new QuarterBlock(BlockBehaviour.Properties.of().mapColor(MapColor.DEEPSLATE).strength(3.0f, 6.0f))
        );

        public static final DeferredHolder<Block, Block> HALF_DEEPSLATE_COBBLESTONE_BLOCK = BLOCKS.register(
        "half_deepslate_cobblestone_block", 
        () -> new HalfBlock(BlockBehaviour.Properties.of().mapColor(MapColor.DEEPSLATE).strength(3.0f, 6.0f))
        );

        
        public static final DeferredHolder<Block, Block> THREE_QUARTER_DEEPSLATE_COBBLESTONE_BLOCK = BLOCKS.register(
        "three_quarter_deepslate_cobblestone_block", 
        () -> new ThreeQuarterBlock(BlockBehaviour.Properties.of().mapColor(MapColor.DEEPSLATE).strength(3.0f, 6.0f))
        );


// end of fraction blocks

// fish registry

//public static final DeferredHolder<Block, Block> FIRE_FISH = BLOCKS.register("fire_fish", () ->
 //   new HorizontalFacingBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.RED_SAND).noOcclusion()));

//public static final DeferredHolder<Block, Block> KOKANEE_SALMON = BLOCKS.register("kokanee_salmon", () ->
  //  new HorizontalFacingBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.RED_SAND).noOcclusion()));


// spawn blocks


    public static final DeferredHolder<Block, Block> WOOD_SPAWN_BLOCK = BLOCKS.register(
            "wood_spawn_block",
            WoodSpawnBlock::new 
    );

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<WoodSpawnBlockEntity>> WOOD_SPAWN_BLOCK_ENTITY_TYPE = BLOCK_ENTITY_TYPES.register(
            "wood_spawn_block_entity",
            () -> BlockEntityType.Builder.of(WoodSpawnBlockEntity::new, WOOD_SPAWN_BLOCK.get()).build(null));


    public static final DeferredHolder<Block, Block> STONE_SPAWN_BLOCK = BLOCKS.register(
            "stone_spawn_block",
            StoneSpawnBlock::new 
    );

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<StoneSpawnBlockEntity>> STONE_SPAWN_BLOCK_ENTITY_TYPE = BLOCK_ENTITY_TYPES.register(
            "stone_spawn_block_entity",
            () -> BlockEntityType.Builder.of(StoneSpawnBlockEntity::new, STONE_SPAWN_BLOCK.get()).build(null));


    public static final DeferredHolder<Block, Block> METAL_SPAWN_BLOCK = BLOCKS.register(
            "metal_spawn_block",
            MetalSpawnBlock::new 
    );

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<MetalSpawnBlockEntity>> METAL_SPAWN_BLOCK_ENTITY_TYPE = BLOCK_ENTITY_TYPES.register(
            "metal_spawn_block_entity",
            () -> BlockEntityType.Builder.of(MetalSpawnBlockEntity::new, METAL_SPAWN_BLOCK.get()).build(null));



    public static final DeferredHolder<Block, Block> HORSE_SPAWN_BLOCK = BLOCKS.register(
            "horse_spawn_block",
            HorseSpawnBlock::new 
    );

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<HorseSpawnBlockEntity>> HORSE_SPAWN_BLOCK_ENTITY_TYPE = BLOCK_ENTITY_TYPES.register(
            "horse_spawn_block_entity",
            () -> BlockEntityType.Builder.of(HorseSpawnBlockEntity::new, HORSE_SPAWN_BLOCK.get()).build(null));

    public static final DeferredHolder<Block, Block> BLACKSMITH_SPAWN_BLOCK = BLOCKS.register(
            "blacksmith_spawn_block",
            BlacksmithSpawnBlock::new 
    );

    public static final DeferredHolder<Block, ArchitectSpawnBlock> ARCHITECT_SPAWN_BLOCK =
    BLOCKS.register("architect_spawn_block", ArchitectSpawnBlock::new);


    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<BlacksmithSpawnBlockEntity>> BLACKSMITH_SPAWN_BLOCK_ENTITY_TYPE = BLOCK_ENTITY_TYPES.register(
            "blacksmith_spawn_block_entity",
            () -> BlockEntityType.Builder.of(BlacksmithSpawnBlockEntity::new, BLACKSMITH_SPAWN_BLOCK.get()).build(null));

    // ✅ Register Large Forge Block
    public static final DeferredHolder<Block, Block> LARGE_FORGE_BLOCK = BLOCKS.register(
            "large_forge_block", LargeForgeBlock::new);

    // ✅ Register Large Forge Block Entity Type
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<LargeForgeBlockEntity>> LARGE_FORGE_BLOCK_ENTITY_TYPE =
        BLOCK_ENTITY_TYPES.register("large_forge_block_entity",
            () -> BlockEntityType.Builder.of(LargeForgeBlockEntity::new, LARGE_FORGE_BLOCK.get()).build(null));


    public static final DeferredHolder<Block, Block> SMALL_FORGE_BLOCK = BLOCKS.register(
            "small_forge_block", SmallForgeBlock::new);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SmallForgeBlockEntity>> SMALL_FORGE_BLOCK_ENTITY_TYPE =
        BLOCK_ENTITY_TYPES.register("small_forge_block_entity",
            () -> BlockEntityType.Builder.of(SmallForgeBlockEntity::new, SMALL_FORGE_BLOCK.get()).build(null));


//statues

public static final DeferredHolder<Block, Block> STATUE_STAND = BLOCKS.register("statue_stand", () ->
    new Block(BlockBehaviour.Properties.ofFullCopy(Blocks.STONE))
);


public static final DeferredHolder<Block, Block> STATUE_PILLAR = BLOCKS.register("statue_pillar", 
    () -> new StatueBlock(BlockBehaviour.Properties.of()
        .noOcclusion()
        .strength(1.0f))
);


public static final DeferredHolder<Block, Block> STATUE_WOMAN = BLOCKS.register("statue_woman", 
    () -> new StatueBlock(BlockBehaviour.Properties.of()
        .noOcclusion()
        .strength(1.0f))
);

public static final DeferredHolder<Block, Block> STATUE_COUPLE = BLOCKS.register("statue_couple", 
    () -> new StatueCoupleBlock(BlockBehaviour.Properties.of()
        .noOcclusion()
        .strength(1.0f))
);

public static final DeferredHolder<Block, Block> STATUE_MAN = BLOCKS.register("statue_man", 
    () -> new StatueBlock(BlockBehaviour.Properties.of()
        .noOcclusion()
        .strength(1.0f))
);

    // Armoire Blocks

public static final DeferredHolder<Block, Block> ARMOIRE_BROWN = BLOCKS.register("armoire_brown", () ->
            new ArmoireBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.WOOD)
                    .strength(2.5f)
                    .sound(SoundType.WOOD)
                    .noOcclusion() // chest-like
            )
    );

    public static final DeferredHolder<Block, Block> ARMOIRE_RED = BLOCKS.register("armoire_red", () ->
            new ArmoireBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.WOOD)
                    .strength(2.5f)
                    .sound(SoundType.WOOD)
                    .noOcclusion() // chest-like
            )
    );

    public static final DeferredHolder<Block, Block> CHEST_OF_DRAWERS_BROWN = BLOCKS.register("chest_of_drawers_brown", () ->
            new ArmoireBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.WOOD)
                    .strength(2.5f)
                    .sound(SoundType.WOOD)
                    .noOcclusion() // chest-like
            )
    );

    public static final DeferredHolder<Block, Block> CHEST_OF_DRAWERS_RED = BLOCKS.register("chest_of_drawers_red", () ->
            new ArmoireBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.WOOD)
                    .strength(2.5f)
                    .sound(SoundType.WOOD)
                    .noOcclusion() // chest-like
            )
    );

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ArmoireBlockEntity>> ARMOIRE_BLOCK_ENTITY_TYPE =
            BLOCK_ENTITY_TYPES.register("armoire", () ->
                    BlockEntityType.Builder.of(ArmoireBlockEntity::new,
                            ARMOIRE_BROWN.get(), ARMOIRE_RED.get(), CHEST_OF_DRAWERS_BROWN.get(),CHEST_OF_DRAWERS_RED.get()
                    ).build(null)
            );


   // Chest blocks
    public static final DeferredHolder<Block, Block> CHEST_WOODEN = BLOCKS.register("chest_wooden", () ->
            new BritanniaChestBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.WOOD)
                    .strength(2.5f)
                    .sound(SoundType.WOOD)
                    .noOcclusion() // chest-like
            )
    );

    public static final DeferredHolder<Block, Block> CHEST_METAL = BLOCKS.register("chest_metal", () ->
            new BritanniaChestBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_GRAY)
                    .strength(5.0f)
                    .sound(SoundType.METAL)
                    .noOcclusion()
            )
    );

    public static final DeferredHolder<Block, Block> CHEST_METAL_BRONZE = BLOCKS.register("chest_metal_bronze", () ->
            new BritanniaChestBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.TERRACOTTA_ORANGE)
                    .strength(4.0f)
                    .sound(SoundType.COPPER) // close enough; or custom BlockSoundGroup
                    .noOcclusion()
            )
    );

    public static final DeferredHolder<Block, Block> BRITANNIA_LOCKABLE_CHEST = BLOCKS.register("britannia_lockable_chest", () ->
            new BritanniaLockableChestBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.WOOD)
                    .strength(2.5f)
                    .sound(SoundType.WOOD)
                    .noOcclusion()
            )
    );

  // One block entity type shared by all three
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<BritanniaChestBlockEntity>> BRITANNIA_CHEST_BLOCK_ENTITY_TYPE =
            BLOCK_ENTITY_TYPES.register("britannia_chest", () ->
                    BlockEntityType.Builder.of(BritanniaChestBlockEntity::new,
                            CHEST_WOODEN.get(), CHEST_METAL.get(), CHEST_METAL_BRONZE.get(), BRITANNIA_LOCKABLE_CHEST.get()
                    ).build(null)
            );

// Graveyard

public static final DeferredHolder<Block, Block> GRAVESTONE_TYPE_1 = BLOCKS.register("gravestone_type_1", GravestoneBlock::new);
public static final DeferredHolder<Block, Block> GRAVESTONE_TYPE_2 = BLOCKS.register("gravestone_type_2", GravestoneBlock::new);
public static final DeferredHolder<Block, Block> GRAVESTONE_TYPE_3 = BLOCKS.register("gravestone_type_3", GravestoneBlock::new);
public static final DeferredHolder<Block, Block> GRAVESTONE_TYPE_4 = BLOCKS.register("gravestone_type_4", GravestoneBlock::new);
public static final DeferredHolder<Block, Block> GRAVESTONE_TYPE_5 = BLOCKS.register("gravestone_type_5", GravestoneBlock::new);
public static final DeferredHolder<Block, Block> GRAVESTONE_TYPE_6 = BLOCKS.register("gravestone_type_6", GravestoneBlock::new);
public static final DeferredHolder<Block, Block> GRAVESTONE_TYPE_7 = BLOCKS.register("gravestone_type_7", GravestoneBlock::new);
public static final DeferredHolder<Block, Block> GRAVESTONE_TYPE_8 = BLOCKS.register("gravestone_type_8", GravestoneBlock::new);
public static final DeferredHolder<Block, Block> GRAVESTONE_TYPE_9 = BLOCKS.register("gravestone_type_9", GravestoneBlock::new);
public static final DeferredHolder<Block, Block> GRAVESTONE_TYPE_10 = BLOCKS.register("gravestone_type_10", GravestoneBlock::new);
public static final DeferredHolder<Block, Block> GRAVESTONE_TYPE_11 = BLOCKS.register("gravestone_type_11", GravestoneBlock::new);
public static final DeferredHolder<Block, Block> GRAVESTONE_TYPE_12 = BLOCKS.register("gravestone_type_12", GravestoneBlock::new);
public static final DeferredHolder<Block, Block> GRAVESTONE_TYPE_13 = BLOCKS.register("gravestone_type_13", GravestoneBlock::new);
public static final DeferredHolder<Block, Block> GRAVESTONE_TYPE_14 = BLOCKS.register("gravestone_type_14", GravestoneBlock::new);
public static final DeferredHolder<Block, Block> GRAVESTONE_TYPE_15 = BLOCKS.register("gravestone_type_15", GravestoneBlock::new);
public static final DeferredHolder<Block, Block> GRAVESTONE_TYPE_16 = BLOCKS.register("gravestone_type_16", GravestoneBlock::new);

public static final DeferredHolder<Block, Block> BROKEN_WOODEN_GRAVE_CROSS = BLOCKS.register("broken_wooden_grave_cross", () ->
    new HorizontalFacingBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_PLANKS).noOcclusion()));
public static final DeferredHolder<Block, Block> DAMAGED_WOODEN_GRAVE_CROSS = BLOCKS.register("damaged_wooden_grave_cross", () ->
    new HorizontalFacingBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_PLANKS).noOcclusion()));
public static final DeferredHolder<Block, Block> WOODEN_GRAVE_CROSS = BLOCKS.register("wooden_grave_cross", () ->
    new HorizontalFacingBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_PLANKS).noOcclusion()));

public static final DeferredHolder<Block, Block> WOODEN_COFFIN = BLOCKS.register("wooden_coffin", () ->
    new HorizontalFacingBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_PLANKS).noOcclusion()));
public static final DeferredHolder<Block, Block> WOODEN_OPEN_COFFIN = BLOCKS.register("wooden_open_coffin", () ->
    new HorizontalFacingBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_PLANKS).noOcclusion()));
public static final DeferredHolder<Block, Block> WOODEN_COFFIN_LID = BLOCKS.register("wooden_coffin_lid", () ->
    new HorizontalFacingBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_PLANKS).noOcclusion()));
public static final DeferredHolder<Block, Block> WOODEN_COFFIN_SKELETON = BLOCKS.register("wooden_coffin_skeleton", () ->
    new HorizontalFacingBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_PLANKS).noOcclusion()));

public static final DeferredHolder<Block, Block> IRON_CEMETERY_GATE_ARCH = BLOCKS.register("iron_cemetery_gate_arch", () ->
    new HorizontalFacingBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BLOCK).noOcclusion()));


public static final DeferredHolder<Block, Block> IRON_FENCE = BLOCKS.register("iron_fence", () ->
    new IronFenceBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BARS).noOcclusion()));

  public static final DeferredHolder<Block, ThinWall> CORRAL_CORNER_FENCE =
    BLOCKS.register("corral_corner_fence", 
        () -> new ThinWall(BlockBehaviour.Properties.of()
            .mapColor(MapColor.WOOD)
            .strength(2.0f)
            .sound(SoundType.WOOD)
            .noOcclusion(),
            ThinWall.ConnectionRule.FIXED_FACING
        )
    );


public static final DeferredHolder<Block, Block> ANCHOR = BLOCKS.register("anchor", () ->
    new HorizontalFacingBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BARS).noOcclusion()));

public static final DeferredHolder<Block, Block> CORRAL_FENCE = BLOCKS.register("corral_fence", () ->
    new HorizontalTallBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_PLANKS)));

public static final DeferredHolder<Block, Block> CORRAL_PILLAR = BLOCKS.register("corral_pillar", () ->
    new HorizontalTallBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_PLANKS)));

public static final DeferredHolder<Block, Block> WALNUT_FLOOR = BLOCKS.register("walnut_floor", () ->
    new HorizontalFacingBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_PLANKS).noOcclusion()));

public static final DeferredHolder<Block, Block> DEAD_GRAVE_FLOWER_VASE = BLOCKS.register("dead_grave_flower_vase", () ->
    new HorizontalFacingBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.STONE).noOcclusion()));
public static final DeferredHolder<Block, Block> DEAD_GRAVE_FLOWERS = BLOCKS.register("dead_grave_flowers", () ->
    new HorizontalFacingBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.DEAD_BUSH).noOcclusion()));
public static final DeferredHolder<Block, Block> GRAVE_FLOWERS = BLOCKS.register("grave_flowers", () ->
    new HorizontalFacingBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.POPPY).noOcclusion()));
public static final DeferredHolder<Block, Block> WILTED_GRAVE_FLOWER_VASE = BLOCKS.register("wilted_grave_flower_vase", () ->
    new HorizontalFacingBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.STONE).noOcclusion()));
public static final DeferredHolder<Block, Block> WILTED_GRAVE_FLOWERS = BLOCKS.register("wilted_grave_flowers", () ->
    new HorizontalFacingBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.DEAD_BUSH).noOcclusion()));

public static final DeferredHolder<Block, Block> LYING_SKELETON = BLOCKS.register("lying_skeleton", () ->
    new HorizontalFacingBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BARS).noOcclusion()));
public static final DeferredHolder<Block, Block> SITTING_SKELETON = BLOCKS.register("sitting_skeleton", () ->
    new HorizontalFacingBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BARS).noOcclusion()));
public static final DeferredHolder<Block, Block> SKELETON_ARM = BLOCKS.register("skeleton_arm", () ->
    new HorizontalFacingBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BARS).noOcclusion()));
public static final DeferredHolder<Block, Block> SKELETON_LEG = BLOCKS.register("skeleton_leg", () ->
    new HorizontalFacingBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BARS).noOcclusion()));
public static final DeferredHolder<Block, Block> SKELETON_TORSO = BLOCKS.register("skeleton_torso", () ->
    new HorizontalFacingBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BARS).noOcclusion()));


public static final DeferredHolder<Block, TallDecorative3Block> FLOWSTONE_1 =
    BLOCKS.register("flowstone_1", () ->
        new TallDecorative3Block(
            BlockBehaviour.Properties.ofFullCopy(Blocks.STONE)
                .noOcclusion()
                .strength(1.5f)
                .isViewBlocking((s, r, p) -> false)
        ));

public static final DeferredHolder<Block, TallDecorativeBlock> FLOWSTONE_2 =
    BLOCKS.register("flowstone_2", () ->
        new TallDecorativeBlock(
            BlockBehaviour.Properties.ofFullCopy(Blocks.STONE)
                .noOcclusion()
                .strength(1.5f)
                .isViewBlocking((s, r, p) -> false)
        ));

        
public static final DeferredHolder<Block, TallDecorativeBlock> FLOWSTONE_3 =
    BLOCKS.register("flowstone_3", () ->
        new TallDecorativeBlock(
            BlockBehaviour.Properties.ofFullCopy(Blocks.STONE)
                .noOcclusion()
                .strength(1.5f)
                .isViewBlocking((s, r, p) -> false)
        ));


        public static final DeferredHolder<Block, TallDecorative3Block> FLOWSTONE_4 =
    BLOCKS.register("flowstone_4", () ->
        new TallDecorative3Block(
            BlockBehaviour.Properties.ofFullCopy(Blocks.STONE)
                .noOcclusion()
                .strength(1.5f)
                .isViewBlocking((s, r, p) -> false)
        ));


    public static final Map<Integer, DeferredHolder<Block, TallDecorativeBlock>> STALAGMITES = new HashMap<>();

    static {
        for (int i = 1; i <= 7; i++) {
            int index = i;
            STALAGMITES.put(index,
                BLOCKS.register("stalagmite_" + index, () ->
                    new TallDecorativeBlock(
                        BlockBehaviour.Properties.ofFullCopy(Blocks.STONE)
                            .noOcclusion()
                            .strength(1.5f)
                            .isViewBlocking((s, r, p) -> false)
                    )
                )
            );
        }
    }

    public static final Map<Integer, DeferredHolder<Block, StalactiteBlock>> STALACTITES = new HashMap<>();

    static {
        for (int i = 1; i <= 7; i++) {
            int index = i;
            STALACTITES.put(index,
                BLOCKS.register("stalactite_" + index, () ->
                    new StalactiteBlock(
                        BlockBehaviour.Properties.ofFullCopy(Blocks.STONE)
                            .noOcclusion()
                            .strength(1.5f)
                            .isViewBlocking((s, r, p) -> false)
                    )
                )
            );
        }
    }



public static final DeferredHolder<Block, Block> TABLE_SETTING = BLOCKS.register("table_setting", () ->
    new HorizontalFacingBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.STONE).noOcclusion()));


public static final DeferredHolder<Block, Block> SPITTOON =
    BLOCKS.register("spittoon", () ->
        new Block(BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BLOCK)
            .noOcclusion()
        )
    );

public static final DeferredHolder<Block, Block> DECORATIVE_SHIELD_1 = BLOCKS.register("decorative_shield_1", () ->
    new HorizontalFacingBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.STONE).noOcclusion()));

public static final DeferredHolder<Block, Block> DECORATIVE_SHIELD_2 = BLOCKS.register("decorative_shield_2", () ->
    new HorizontalFacingBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.STONE).noOcclusion()));

public static final DeferredHolder<Block, Block> DECORATIVE_SHIELD_1BW = BLOCKS.register("decorative_shield_1bw", () ->
    new HorizontalFacingBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.STONE).noOcclusion()));

public static final DeferredHolder<Block, Block> DECORATIVE_SHIELD_2BW = BLOCKS.register("decorative_shield_2bw", () ->
    new HorizontalFacingBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.STONE).noOcclusion()));


public static final DeferredHolder<Block, Block> SERPENT_SHIELD = BLOCKS.register("serpent_shield", () ->
    new HorizontalFacingBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.STONE).noOcclusion()));

public static final DeferredHolder<Block, Block> DECORATIVE_WEAPONS_1 = BLOCKS.register("decorative_weapons_1", 
    () -> new DecorativeItems3x3Block(BlockBehaviour.Properties.of()
        .strength(1.5F)
        .sound(SoundType.WOOD)
        .noOcclusion()));


public static final DeferredHolder<Block, Block> ANKH = BLOCKS.register("ankh", () ->
    new HorizontalFacingBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.STONE).noOcclusion()));

public static final DeferredHolder<Block, Block> PENTAGRAM =
        BLOCKS.register("pentagram",
            () -> new FloorDecorationBlock(
                    BlockBehaviour.Properties.of()
                            .strength(2.0F)
                            .mapColor(MapColor.COLOR_RED)
                            .noOcclusion()
                            .sound(SoundType.STONE)));


public static final DeferredHolder<Block, WaterTroughBlock> WATER_TROUGH_BLOCK =
    BLOCKS.register("water_trough",
        () -> new WaterTroughBlock(BlockBehaviour.Properties.of()
            .strength(2.0f)
            .noOcclusion()
            .sound(SoundType.WOOD)));

public static final DeferredHolder<Block, WaterBarrelBlock> WATER_BARREL_BLOCK =
    BLOCKS.register("water_barrel",
        () -> new WaterBarrelBlock(BlockBehaviour.Properties.of()
            .strength(2.0f)
            .noOcclusion()
            .sound(SoundType.WOOD)));

  public static final DeferredHolder<Block, ThinWall> CURTAIN_TOP =
    BLOCKS.register("curtain_top", 
        () -> new ThinWall(BlockBehaviour.Properties.of()
            .mapColor(MapColor.STONE)
            .strength(2.0f)
            .sound(SoundType.STONE)
            .noOcclusion(),
            ThinWall.ConnectionRule.FIXED_FACING
        )
    );

  public static final DeferredHolder<Block, ThinWall> CURTAIN_FOUNDATION =
    BLOCKS.register("curtain_foundation", 
        () -> new ThinWall(BlockBehaviour.Properties.of()
            .mapColor(MapColor.STONE)
            .strength(2.0f)
            .sound(SoundType.STONE)
            .noOcclusion(),
            ThinWall.ConnectionRule.FIXED_FACING
        )
    );

public static final DeferredHolder<Block, ThinWall> CURTAIN_BOTTOM =
    BLOCKS.register("curtain_bottom", 
        () -> new ThinWall(BlockBehaviour.Properties.of()
            .mapColor(MapColor.STONE)
            .strength(2.0f)
            .sound(SoundType.STONE)
            .noOcclusion(),
            ThinWall.ConnectionRule.FIXED_FACING
        )
    );

// House deeds

public static final DeferredHolder<Block, Block> HOUSE_LOT_BLOCK = BLOCKS.register(
    "house_lot_block", HouseLotBlock::new);

public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<HouseLotBlockEntity>> HOUSE_LOT_BLOCK_ENTITY_TYPE =
    BLOCK_ENTITY_TYPES.register("house_lot_block_entity",
        () -> BlockEntityType.Builder.of(HouseLotBlockEntity::new, HOUSE_LOT_BLOCK.get()).build(null));


public static final DeferredHolder<Block, Block> BLUE_TENT = BLOCKS.register("blue_tent", 
    () -> new BlueTentBlock(BlockBehaviour.Properties.of()
        .noOcclusion()
        .strength(1.0f))
);


public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<BlueTentBlockEntity>> BLUE_TENT_BLOCK_ENTITY_TYPE =
    BLOCK_ENTITY_TYPES.register("blue_tent_block_entity",
        () -> BlockEntityType.Builder.of(BlueTentBlockEntity::new, BLUE_TENT.get()).build(null));


public static final DeferredHolder<Block, Block> PURPLE_TENT = BLOCKS.register("purple_tent", 
    () -> new PurpleTentBlock(BlockBehaviour.Properties.of()
        .noOcclusion()
        .strength(1.0f))
);

public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<PurpleTentBlockEntity>> PURPLE_TENT_BLOCK_ENTITY_TYPE =
    BLOCK_ENTITY_TYPES.register("purple_tent_block_entity",
        () -> BlockEntityType.Builder.of(PurpleTentBlockEntity::new, PURPLE_TENT.get()).build(null));



//end of house deeds

// teleporters

public static final DeferredHolder<Block, Block> DUNGEON_MOONGATE_BLOCK = BLOCKS.register(
        "dungeon_moongate_block", DungeonMoongateBlock::new);

public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<DungeonMoongateBlockEntity>> DUNGEON_MOONGATE_BLOCK_ENTITY_TYPE = BLOCK_ENTITY_TYPES.register(
        "dungeon_moongate_block_entity",
        () -> BlockEntityType.Builder.of(DungeonMoongateBlockEntity::new, DUNGEON_MOONGATE_BLOCK.get()).build(null));

public static final DeferredHolder<Block, Block> DUNGEON_MOONGATE_TOP = BLOCKS.register(
    "dungeon_moongate_top", DungeonMoongateTopBlock::new);


public static final DeferredHolder<Block, Block> MOONGATE_BLOCK = BLOCKS.register(
            "moongate_block", MoongateBlock::new);

public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<MoongateBlockEntity>> MOONGATE_BLOCK_ENTITY_TYPE =
        BLOCK_ENTITY_TYPES.register("moongate_block_entity",
                () -> BlockEntityType.Builder.of(MoongateBlockEntity::new, MOONGATE_BLOCK.get()).build(null));

    public static final DeferredHolder<Block, Block> MOONGATE_TOP = BLOCKS.register(
            "moongate_top", MoongateTopBlock::new);


public static final DeferredHolder<Block, Block> CARPET_TELEPORTER_BLOCK = BLOCKS.register(
    "carpet_teleporter_block", CarpetTeleporterBlock::new);

public static final DeferredHolder<Block, Block> CARPET_DUMMY_BLOCK = BLOCKS.register(
    "carpet_dummy_block", CarpetDummyBlock::new);

// light sources

public static final DeferredHolder<Block, Block> GHOST_LIGHT = BLOCKS.register(
    "ghost_light",
    () -> new GhostLightBlock(BlockBehaviour.Properties.of()
        .replaceable()
        .noCollission()
        .noOcclusion()
        .air() 
        .lightLevel(state -> 15)
        .noLootTable()
        .pushReaction(PushReaction.DESTROY))
);

public static final DeferredHolder<Block, Block> WALL_SCONCE = BLOCKS.register(
    "wall_sconce",
    () -> new CandelabraBlock(BlockBehaviour.Properties.of()
        .sound(SoundType.METAL)
        .mapColor(MapColor.METAL)
        .strength(0.3f)
        .noOcclusion()
        .lightLevel(state -> 11))
);

public static final DeferredHolder<Block, Block> CANDLE = BLOCKS.register(
    "candle",
    () -> new CandelabraBlock(BlockBehaviour.Properties.of()
                    .sound(SoundType.METAL)
        .mapColor(MapColor.METAL)
        .strength(0.3f)
        .noOcclusion()
        .lightLevel(state -> 12))
);


public static final DeferredHolder<Block, Block> WOODEN_CHANDELIER = BLOCKS.register(
    "wooden_chandelier",
    () -> new ExtendedLightChandelierBlock(BlockBehaviour.Properties.of()
        .mapColor(MapColor.METAL)
        .strength(0.3f)
        .noOcclusion()
        .lightLevel(state -> 15), 
        3) // Light nodes spawn 2 blocks outward on all faces
);

public static final DeferredHolder<Block, Block> LARGE_WOODEN_CHANDELIER = BLOCKS.register(
    "large_wooden_chandelier",
    () -> new ExtendedLightChandelierBlock(BlockBehaviour.Properties.of()
        .mapColor(MapColor.METAL)
        .strength(0.3f)
        .noOcclusion()
        .lightLevel(state -> 15), 
        4) // Light nodes spawn 4 blocks outward on all faces
);

public static final DeferredHolder<Block, Block> SMALL_WOODEN_CHANDELIER = BLOCKS.register(
    "small_wooden_chandelier",
    () -> new ExtendedLightChandelierBlock(BlockBehaviour.Properties.of()
        .mapColor(MapColor.METAL)
        .strength(0.3f)
        .noOcclusion()
        .lightLevel(state -> 15), 
        2) // Light nodes spawn 2 blocks outward on all faces
);

public static final DeferredHolder<Block, Block> LARGE_IRON_CHANDELIER = BLOCKS.register(
    "large_iron_chandelier",
    () -> new ExtendedLightChandelierBlock(BlockBehaviour.Properties.of()
        .mapColor(MapColor.METAL)
        .strength(0.3f)
        .noOcclusion()
        .lightLevel(state -> 15), 
        4) // Light nodes spawn 4 blocks outward on all faces
);

public static final DeferredHolder<Block, Block> SMALL_IRON_CHANDELIER = BLOCKS.register(
    "small_iron_chandelier",
    () -> new ExtendedLightChandelierBlock(BlockBehaviour.Properties.of()
        .mapColor(MapColor.METAL)
        .strength(0.3f)
        .noOcclusion()
        .lightLevel(state -> 15), 
        2) // Light nodes spawn 2 blocks outward on all faces
);

public static final DeferredHolder<Block, Block> CANDELABRA_SMALL = BLOCKS.register(
    "candelabra_small",
    () -> new CandelabraBlock(BlockBehaviour.Properties.of()
                    .sound(SoundType.METAL)
        .mapColor(MapColor.METAL)
        .strength(0.3f)
        .noOcclusion()
        .lightLevel(state -> 15))
);

public static final DeferredHolder<Block, Block> CANDELABRA_TALL = BLOCKS.register(
    "candelabra_tall",
    () -> new CandelabraBlock(BlockBehaviour.Properties.of()
        .mapColor(MapColor.METAL)
        .strength(0.3f)
        .noOcclusion()
        .lightLevel(state -> 15))
);


public static final DeferredHolder<Block, Block> ROPE = BLOCKS.register("rope",
    () -> new ChainBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.CHAIN)));


public static final DeferredHolder<Block, Block> WOODEN_POST = BLOCKS.register("wooden_post", () ->
    new HorizontalFacingBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_PLANKS).noOcclusion()));

public static final DeferredHolder<Block, Block> WOODEN_LAMP_POST = BLOCKS.register("wooden_lamp_post",
        () -> new ThreeHeightLightBlock(BlockBehaviour.Properties.of()
                .strength(0.5F)
                .sound(SoundType.GLASS)
                .lightLevel(s -> 15)
                .noOcclusion()));


public static final DeferredHolder<Block, Block> LAMP_POST_REGULAR = BLOCKS.register(
    "lamp_post_regular",
    () -> new CandelabraBlock(BlockBehaviour.Properties.of()
                    .sound(SoundType.METAL)
        .mapColor(MapColor.METAL)
        .strength(0.3f)
        .noOcclusion()
        .lightLevel(state -> 15))
);

public static final DeferredHolder<Block, Block> LAMP_POST_FANCY = BLOCKS.register(
    "lamp_post_fancy",
    () -> new CandelabraBlock(BlockBehaviour.Properties.of()
                    .sound(SoundType.METAL)
        .mapColor(MapColor.METAL)
        .strength(0.3f)
        .noOcclusion()
        .lightLevel(state -> 15))
);

public static final DeferredHolder<Block, HangingItemBlock> HANGING_LANTERN =
    BLOCKS.register("hanging_lantern",
        () -> new HangingItemBlock(BlockBehaviour.Properties.of()
            .mapColor(MapColor.METAL)
            .strength(0.3f)
            .noOcclusion()
            .lightLevel(state -> 15)
        ));


public static final DeferredHolder<Block, Block> TORCH_WALL = BLOCKS.register(
    "torch_wall",
    () -> new CandelabraBlock(BlockBehaviour.Properties.of()
                    .sound(SoundType.METAL)
        .mapColor(MapColor.METAL)
        .strength(0.3f)
        .noOcclusion()
        .lightLevel(state -> 15))
);

public static final DeferredHolder<Block, Block> TORCH_STANDING = BLOCKS.register(
    "torch_standing",
    () -> new CandelabraBlock(BlockBehaviour.Properties.of()
                    .sound(SoundType.METAL)
        .mapColor(MapColor.METAL)
        .strength(0.3f)
        .noOcclusion()
        .lightLevel(state -> 15))
);

public static final DeferredHolder<Block, Block> BRAZIER_SMALL = BLOCKS.register(
    "brazier_small",
    () -> new CandelabraBlock(BlockBehaviour.Properties.of()
                    .sound(SoundType.METAL)
        .mapColor(MapColor.METAL)
        .strength(0.3f)
        .noOcclusion()
        .lightLevel(state -> 15))
);

// furniture


        public static final DeferredHolder<Block, Block> YEW_TABLE = BLOCKS.register(
        "yew_table",
        () -> new RotatableFurnitureBlock(BlockBehaviour.Properties.of()
                    .sound(SoundType.WOOD)
                .mapColor(MapColor.WOOD)
                .strength(0.3f)
                .noOcclusion())
        );

        public static final DeferredHolder<Block, Block> SMALL_TABLE = BLOCKS.register(
        "small_table",
        () -> new RotatableFurnitureBlock(BlockBehaviour.Properties.of()
                    .sound(SoundType.WOOD)
                .mapColor(MapColor.WOOD)
                .strength(0.3f)
                .noOcclusion())
        );

                public static final DeferredHolder<Block, Block> COUNTER = BLOCKS.register(
        "counter",
        () -> new RotatableFurnitureBlock(BlockBehaviour.Properties.of()
                    .sound(SoundType.WOOD)
                .mapColor(MapColor.WOOD)
                .strength(0.3f)
                .noOcclusion())
        );

// Roof blocks

public static final DeferredHolder<Block, Block> TILE_ROOF_BASE = BLOCKS.register("tile_roof_base", () ->
    new Block(BlockBehaviour.Properties.ofFullCopy(Blocks.STONE))
);


public static final DeferredHolder<Block, Block> THATCH_ROOF_BASE = BLOCKS.register("thatch_roof_base", () ->
    new Block(BlockBehaviour.Properties.ofFullCopy(Blocks.HAY_BLOCK))
);

public static final DeferredHolder<Block, StairBlock> THATCH_ROOF = BLOCKS.register("thatch_roof", () ->
    new StairBlock(THATCH_ROOF_BASE.get().defaultBlockState(),
        BlockBehaviour.Properties.ofFullCopy(Blocks.BRICK_STAIRS))
);

public static final DeferredHolder<Block, Block> SLATE_ROOF_BASE = BLOCKS.register("slate_roof_base", () ->
    new Block(BlockBehaviour.Properties.ofFullCopy(Blocks.STONE))
);

public static final DeferredHolder<Block, StairBlock> SLATE_ROOF = BLOCKS.register("slate_roof", () ->
    new StairBlock(SLATE_ROOF_BASE.get().defaultBlockState(),
        BlockBehaviour.Properties.ofFullCopy(Blocks.BRICK_STAIRS))
);

public static final DeferredHolder<Block, Block> CEDAR_ROOF_BASE = BLOCKS.register("cedar_roof_base", () ->
    new Block(BlockBehaviour.Properties.ofFullCopy(Blocks.STONE))
);

public static final DeferredHolder<Block, StairBlock> CEDAR_ROOF = BLOCKS.register("cedar_roof", () ->
    new StairBlock(CEDAR_ROOF_BASE.get().defaultBlockState(),
        BlockBehaviour.Properties.ofFullCopy(Blocks.BRICK_STAIRS))
);


public static final DeferredHolder<Block, StairBlock> TILE_ROOF = BLOCKS.register("tile_roof", () ->
    new StairBlock(TILE_ROOF_BASE.get().defaultBlockState(),
        BlockBehaviour.Properties.ofFullCopy(Blocks.BRICK_STAIRS))
);


public static final DeferredHolder<Block, TopOnlySlabBlock> TILE_ROOF_FLAT = BLOCKS.register("tile_roof_flat", () ->
    new TopOnlySlabBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.STONE_SLAB))
);


public static final DeferredHolder<Block, VariantTopOnlySlabBlock> SLATE_ROOF_FLAT = BLOCKS.register("slate_roof_flat", () ->
    new VariantTopOnlySlabBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.STONE_SLAB))
);

public static final DeferredHolder<Block, VariantTopOnlySlabBlock> SANDSTONE_ROOF = BLOCKS.register("sandstone_roof", () ->
    new VariantTopOnlySlabBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.STONE_SLAB))
);

public static final DeferredHolder<Block, VariantTopOnlySlabBlock> LIMESTONE_ROOF = BLOCKS.register("limestone_roof", () ->
    new VariantTopOnlySlabBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.STONE_SLAB))
);

public static final DeferredHolder<Block, TopOnlySlabBlock> SLATE_ROOF_1_FLAT = BLOCKS.register("slate_roof_1_flat", () ->
    new TopOnlySlabBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.STONE_SLAB))
);

public static final DeferredHolder<Block, TopOnlySlabBlock> SLATE_ROOF_2_FLAT = BLOCKS.register("slate_roof_2_flat", () ->
    new TopOnlySlabBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.STONE_SLAB))
);


public static final DeferredHolder<Block, TopOnlySlabBlock> THATCH_ROOF_FLAT = BLOCKS.register("thatch_roof_flat", () ->
    new TopOnlySlabBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.STONE_SLAB))
);

public static final DeferredHolder<Block, TopOnlySlabBlock> CEDAR_ROOF_FLAT = BLOCKS.register("cedar_roof_flat", () ->
    new TopOnlySlabBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.STONE_SLAB))
);

// structure blocks

// Bottom Oak Wall
//public static final DeferredHolder<Block, OffsetQuarterPaneBlock> OAK_WALL_BOTTOM =
//        BLOCKS.register("oak_wall_bottom", OffsetQuarterPaneBlock::new);

public static final DeferredHolder<Block, Block> BRICK_FOUNDATION_OAK = BLOCKS.register(
    "brick_foundation_oak",
    () -> new Block(Block.Properties.of().strength(2.0f).requiresCorrectToolForDrops())
);

public static final DeferredHolder<Block, Block> BRICK_FOUNDATION_SPRUCE = BLOCKS.register(
    "brick_foundation_spruce",
    () -> new Block(Block.Properties.of().strength(2.0f).requiresCorrectToolForDrops())
);

public static final DeferredHolder<Block, Block> BRICK_FOUNDATION_SANDSTONE = BLOCKS.register(
    "brick_foundation_sandstone",
    () -> new Block(Block.Properties.of().strength(2.0f).requiresCorrectToolForDrops())
);

public static final DeferredHolder<Block, Block> BRICK_FOUNDATION_DARK_SANDSTONE = BLOCKS.register(
    "brick_foundation_dark_sandstone",
    () -> new Block(Block.Properties.of().strength(2.0f).requiresCorrectToolForDrops())
);

// Flagstone tops over the normal brick foundation sides. Same behaviour as its oak/spruce
// siblings; only the material family in the model parents differs.
public static final DeferredHolder<Block, Block> BRICK_FOUNDATION_FLAGSTONE = BLOCKS.register(
    "brick_foundation_flagstone",
    () -> new Block(Block.Properties.of().strength(2.0f).requiresCorrectToolForDrops())
);

// The same light brick sides, cut as stairs. A permanent housing-boundary block: no player may
// remove it in any game mode, so it carries neither a tool tier nor a loot table. The rule and
// the reason for it both live in BrickFoundationStairsBlock.
public static final DeferredHolder<Block, Block> BRICK_FOUNDATION_STAIRS = BLOCKS.register(
    "brick_foundation_stairs", BrickFoundationStairsBlock::new
);

// A plain flagstone building block. Random variant on placement, decorator-tool cycling after.
public static final DeferredHolder<Block, FlagstoneBlock> FLAGSTONE = BLOCKS.register(
    "flagstone",
    () -> new FlagstoneBlock(BlockBehaviour.Properties.of()
        .mapColor(MapColor.STONE)
        .strength(2.0f)
        .sound(SoundType.STONE)
        .requiresCorrectToolForDrops())
);



public static final DeferredHolder<Block, Block> STONE_FOUNDATION = BLOCKS.register(
    "stone_foundation",
    () -> new Block(BlockBehaviour.Properties.of()
        .mapColor(MapColor.STONE)
        .strength(2.0f, 6.0f)
        .sound(SoundType.STONE))
);

public static final DeferredHolder<Block, Block> STONE_FINIAL = BLOCKS.register("stone_finial", () ->
    new HorizontalFacingBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.STONE).noOcclusion()));

public static final DeferredHolder<Block, Block> DARK_STONE_FINIAL = BLOCKS.register("dark_stone_finial", () ->
    new HorizontalFacingBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.STONE).noOcclusion()));

public static final DeferredHolder<Block, Block> DARK_STONE_BUTTRESS = BLOCKS.register("dark_stone_buttress", () ->
    new HorizontalFacingBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.STONE).noOcclusion()));


public static final DeferredHolder<Block, Block> DARK_STONE_WALL_BOTTOM_CURVE_LEFT = BLOCKS.register("dark_stone_wall_bottom_curve_left", () ->
    new HorizontalFacingBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.STONE).noOcclusion()));

public static final DeferredHolder<Block, Block> DARK_STONE_WALL_BOTTOM_CURVE_RIGHT = BLOCKS.register("dark_stone_wall_bottom_curve_right", () ->
    new HorizontalFacingBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.STONE).noOcclusion()));

public static final DeferredHolder<Block, ThinWall> WINDOW_1X1 =
    BLOCKS.register("window_1x1", 
        () -> new ThinWall(BlockBehaviour.Properties.of()
            .mapColor(MapColor.WOOD)
            .strength(1.0f)
            .sound(SoundType.WOOD)
            .noOcclusion(),
            ThinWall.ConnectionRule.FIXED_FACING
        )
    );

public static final DeferredHolder<Block, MultiCellWindowBlock> WINDOW_1X2 =
    BLOCKS.register("window_1x2", 
        () -> new MultiCellWindowBlock(BlockBehaviour.Properties.of()
            .mapColor(MapColor.WOOD)
            .strength(1.0f)
            .sound(SoundType.WOOD)
            .noOcclusion(),
            WindowFootprint.aligned(0, 0, 0, 1)
        )
    );

    public static final DeferredHolder<Block, MultiCellWindowBlock> WINDOW_COBBLESTONE_1X2 =
    BLOCKS.register("window_cobblestone_1x2", 
        () -> new MultiCellWindowBlock(BlockBehaviour.Properties.of()
            .mapColor(MapColor.WOOD)
            .strength(1.0f)
            .sound(SoundType.WOOD)
            .noOcclusion(),
            WindowFootprint.aligned(0, 0, 0, 1)
        )
    );

public static final DeferredHolder<Block, MultiCellWindowBlock> WINDOW_1X3 =
    BLOCKS.register("window_1x3", 
        () -> new MultiCellWindowBlock(BlockBehaviour.Properties.of()
            .mapColor(MapColor.WOOD)
            .strength(1.0f)
            .sound(SoundType.WOOD)
            .noOcclusion(),
            WindowFootprint.aligned(0, 0, -1, 1)
        )
    );

public static final DeferredHolder<Block, MultiCellWindowBlock> WINDOW_2X2 =
    BLOCKS.register("window_2x2", 
        () -> new MultiCellWindowBlock(BlockBehaviour.Properties.of()
            .mapColor(MapColor.WOOD)
            .strength(1.0f)
            .sound(SoundType.WOOD)
            .noOcclusion(),
            WindowFootprint.aligned(-1, 0, 0, 1)
        )
    );

public static final DeferredHolder<Block, MultiCellWindowBlock> WINDOW_2X3 =
    BLOCKS.register("window_2x3", 
        () -> new MultiCellWindowBlock(BlockBehaviour.Properties.of()
            .mapColor(MapColor.WOOD)
            .strength(1.0f)
            .sound(SoundType.WOOD)
            .noOcclusion(),
            WindowFootprint.aligned(-1, 1, 0, 1)
        )
    );

    public static final DeferredHolder<Block, Block> WINDOW_COLLISION = BLOCKS.register(
        "window_collision", WindowCollisionBlock::new);
                
    public static final DeferredHolder<Block, ThinWall> WINDOW_CROSS_1X1 = BLOCKS.register("window_cross_1x1", 
        () -> new ThinWall(BlockBehaviour.Properties.of()
            .mapColor(MapColor.WOOD)
            .strength(1.0f)
            .sound(SoundType.WOOD)
            .noOcclusion(),
            ThinWall.ConnectionRule.FIXED_FACING
        )
    );


    public static final DeferredHolder<Block, MultiCellWindowBlock> WINDOW_CROSS_1X2 =
    BLOCKS.register("window_cross_1x2", 
        () -> new MultiCellWindowBlock(BlockBehaviour.Properties.of()
            .mapColor(MapColor.WOOD)
            .strength(1.0f)
            .sound(SoundType.WOOD)
            .noOcclusion(),
            WindowFootprint.aligned(0, 0, 0, 1)
        )
    );


    public static final DeferredHolder<Block, MultiCellWindowBlock> WINDOW_CROSS_1X3 =
    BLOCKS.register("window_cross_1x3", 
        () -> new MultiCellWindowBlock(BlockBehaviour.Properties.of()
            .mapColor(MapColor.WOOD)
            .strength(1.0f)
            .sound(SoundType.WOOD)
            .noOcclusion(),
            WindowFootprint.aligned(0, 0, -1, 1)
        )
    );
    
    public static final DeferredHolder<Block, MultiCellWindowBlock> WINDOW_CROSS_2X2 =
    BLOCKS.register("window_cross_2x2", 
        () -> new MultiCellWindowBlock(BlockBehaviour.Properties.of()
            .mapColor(MapColor.WOOD)
            .strength(1.0f)
            .sound(SoundType.WOOD)
            .noOcclusion(),
            WindowFootprint.halfDropped(-1, 0)
        )
    );

    
    public static final DeferredHolder<Block, MultiCellWindowBlock> WINDOW_CROSS_2X3 =
    BLOCKS.register("window_cross_2x3", 
        () -> new MultiCellWindowBlock(BlockBehaviour.Properties.of()
            .mapColor(MapColor.WOOD)
            .strength(1.0f)
            .sound(SoundType.WOOD)
            .noOcclusion(),
            WindowFootprint.halfDropped(-1, 1)
        )
    );

    public static final DeferredHolder<Block, ThinWall> WINDOW_BIRCH_1X1 =
    BLOCKS.register("window_birch_1x1", 
        () -> new ThinWall(BlockBehaviour.Properties.of()
            .mapColor(MapColor.WOOD)
            .strength(1.0f)
            .sound(SoundType.WOOD)
            .noOcclusion(),
            ThinWall.ConnectionRule.FIXED_FACING
        )
    );

  public static final DeferredHolder<Block, CaveBlock> CAVE =
        BLOCKS.register("cave", () ->
            new CaveBlock(
                BlockBehaviour.Properties.ofFullCopy(Blocks.STONE)
                    .strength(2.5f)
                    .requiresCorrectToolForDrops()
            ));

public static final DeferredHolder<Block, FloorBlock> WOODEN_PLANK_FLOOR =
    BLOCKS.register("wooden_plank_floor", () ->
        new FloorBlock(
            BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_PLANKS)
                .strength(2.0f)
                .sound(SoundType.WOOD)
        ));

public static final DeferredHolder<Block, FloorSlabBlock> WOODEN_PLANK_FLOOR_SLAB =
    BLOCKS.register("wooden_plank_floor_slab", () ->
        new FloorSlabBlock(
            BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_PLANKS)
                .strength(2.0f)
                .sound(SoundType.WOOD)
                .noOcclusion()
        ));

public static final DeferredHolder<Block, WoodenBoardFloorBlock> WOODEN_BOARD_FLOOR =
    BLOCKS.register("wooden_board_floor", () ->
        new WoodenBoardFloorBlock(
            BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_PLANKS)
                .strength(2.0f)
                .sound(SoundType.WOOD)
        ));

// The structural interior floor a house ships with, as opposed to the flooring above it or
// the perimeter around it. Properties are the floor's, because it is the same boards; only
// the identity differs, and that identity is what lets a house tell the layer its owner may
// cut a basement through from the perimeter it may not.
public static final DeferredHolder<Block, WoodenBoardFloorBlock> WOODEN_BOARD_FLOOR_FOUNDATION =
    BLOCKS.register("wooden_board_floor_foundation", () ->
        new WoodenBoardFloorBlock(
            BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_PLANKS)
                .strength(2.0f)
                .sound(SoundType.WOOD)
        ));

  public static final DeferredHolder<Block, DungeonWallBlock> DUNGEON_WALL =
        BLOCKS.register("dungeon_wall", () ->
            new DungeonWallBlock(
                BlockBehaviour.Properties.ofFullCopy(Blocks.STONE)
                    .strength(2.5f)
                    .requiresCorrectToolForDrops()
            ));

  public static final DeferredHolder<Block, OakWallBlock> OAK_WALL =
        BLOCKS.register("oak_wall", () ->
            new OakWallBlock(
                BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_PLANKS)
                    .strength(2.5f)
                    .requiresCorrectToolForDrops()
            ));

public static final DeferredHolder<Block, ThinWall> OAK_WALL_BOTTOM =
    BLOCKS.register("oak_wall_bottom", 
        () -> new ThinWall(BlockBehaviour.Properties.of()
            .mapColor(MapColor.WOOD)
            .strength(1.0f)
            .sound(SoundType.WOOD)
            .noOcclusion()
        )
    );

    public static final DeferredHolder<Block, ThinWall> OAK_WALL_TOP =
    BLOCKS.register("oak_wall_top", 
        () -> new ThinWall(BlockBehaviour.Properties.of()
            .mapColor(MapColor.WOOD)
            .strength(1.0f)
            .sound(SoundType.WOOD)
            .noOcclusion()
        )
    );

  public static final DeferredHolder<Block, BrickWallBlock> BRICK_WALL =
        BLOCKS.register("brick_wall", () ->
            new BrickWallBlock(
                BlockBehaviour.Properties.ofFullCopy(Blocks.STONE)
                    .strength(2.5f)
                    .requiresCorrectToolForDrops()
    ));

    public static final DeferredHolder<Block, ThinWall> BRICK_WALL_BOTTOM =
    BLOCKS.register("brick_wall_bottom", 
        () -> new ThinWall(BlockBehaviour.Properties.of()
            .mapColor(MapColor.WOOD)
            .strength(1.0f)
            .sound(SoundType.WOOD)
            .noOcclusion()
        )
    );

    public static final DeferredHolder<Block, ThinWall> BRICK_WALL_TOP =
    BLOCKS.register("brick_wall_top", 
        () -> new ThinWall(BlockBehaviour.Properties.of()
            .mapColor(MapColor.WOOD)
            .strength(1.0f)
            .sound(SoundType.WOOD)
            .noOcclusion()
        )
    );

public static final DeferredHolder<Block, Block> STONE_FLOOR =
    BLOCKS.register("stone_floor",
        StoneFloorBlock::new
    );

public static final DeferredHolder<Block, Block> STONE_FLOOR_POLISHED =
    BLOCKS.register("stone_floor_polished",
        () -> new Block(BlockBehaviour.Properties.of()
            .mapColor(MapColor.STONE)
            .strength(1.5F, 6.0F)
            .requiresCorrectToolForDrops()));

    public static final DeferredHolder<Block, Block> CUSTOM_STONE_STAIRS = BLOCKS.register(
        "custom_stone_stairs", CustomStoneStairsBlock::new
    );

    public static final DeferredHolder<Block, Block> DARK_STONE_STAIRS = BLOCKS.register(
        "dark_stone_stairs", CustomStoneStairsBlock::new
    );


    public static final DeferredHolder<Block, Block> WALNUT_STAIRS = BLOCKS.register(
        "walnut_stairs", CustomStoneStairsBlock::new
    );

    public static final DeferredHolder<Block, Block> DUNGEON_STAIRS = BLOCKS.register(
        "dungeon_stairs", CustomStoneStairsBlock::new
    );

  public static final DeferredHolder<Block, ThinWall> STONE_ARCH =
    BLOCKS.register("stone_arch", 
        () -> new ThinWall(BlockBehaviour.Properties.of()
            .mapColor(MapColor.STONE)
            .strength(2.0f)
            .sound(SoundType.STONE)
            .noOcclusion(),
            ThinWall.ConnectionRule.FIXED_FACING
        )
    );

  public static final DeferredHolder<Block, ThinWall> DARK_STONE_ARCH =
    BLOCKS.register("dark_stone_arch", 
        () -> new ThinWall(BlockBehaviour.Properties.of()
            .mapColor(MapColor.STONE)
            .strength(2.0f)
            .sound(SoundType.STONE)
            .noOcclusion(),
            ThinWall.ConnectionRule.FIXED_FACING
        )
    );

  public static final DeferredHolder<Block, ThinWall> STONE_WALL_HALF =
    BLOCKS.register("stone_wall_half", 
        () -> new ThinWall(BlockBehaviour.Properties.of()
            .mapColor(MapColor.STONE)
            .strength(2.0f)
            .sound(SoundType.STONE)
            .noOcclusion(),
            ThinWall.ConnectionRule.FIXED_FACING
        )
    );

  public static final DeferredHolder<Block, TallThinBlock> DARK_STONE_WINDOW =
    BLOCKS.register("dark_stone_window", 
        () -> new TallThinBlock(BlockBehaviour.Properties.of()
            .mapColor(MapColor.STONE)
            .strength(2.0f)
            .sound(SoundType.STONE)
            .noOcclusion()
        )
    );


  public static final DeferredHolder<Block, ThinWall> DARK_STONE_WALL_HALF =
    BLOCKS.register("dark_stone_wall_half", 
        () -> new ThinWall(BlockBehaviour.Properties.of()
            .mapColor(MapColor.STONE)
            .strength(2.0f)
            .sound(SoundType.STONE)
            .noOcclusion()
        )
    );

  public static final DeferredHolder<Block, StoneWallBlock> STONE_WALL =
        BLOCKS.register("stone_wall", () ->
            new StoneWallBlock(
                BlockBehaviour.Properties.ofFullCopy(Blocks.STONE)
                    .strength(2.5f)
                    .requiresCorrectToolForDrops()
    ));

public static final DeferredHolder<Block, Block> STONE_WALL_BOTTOM_BLOCK =
    BLOCKS.register("stone_wall_bottom_block",
        () -> new Block(BlockBehaviour.Properties.of()
            .mapColor(MapColor.STONE)
            .strength(1.5F, 6.0F)
            .requiresCorrectToolForDrops()));

public static final DeferredHolder<Block, ThinWall> STONE_WALL_BOTTOM =
    BLOCKS.register("stone_wall_bottom", 
        () -> new ThinWall(BlockBehaviour.Properties.of()
            .mapColor(MapColor.STONE)
            .strength(2.0f)
            .sound(SoundType.STONE)
            .noOcclusion()
        )
    );

    public static final DeferredHolder<Block, ThinWall> CORRAL_WALL =
    BLOCKS.register("corral_wall", 
        () -> new ThinWall(BlockBehaviour.Properties.of()
            .mapColor(MapColor.STONE)
            .strength(2.0f)
            .sound(SoundType.STONE)
            .noOcclusion(),
            ThinWall.ConnectionRule.FIXED_FACING
        )
    );

    public static final DeferredHolder<Block, ThinWall> CORRAL_WALL_POLE =
    BLOCKS.register("corral_wall_pole", 
        () -> new ThinWall(BlockBehaviour.Properties.of()
            .mapColor(MapColor.STONE)
            .strength(2.0f)
            .sound(SoundType.STONE)
            .noOcclusion(),
            ThinWall.ConnectionRule.FIXED_FACING
        )
    );

  public static final DeferredHolder<Block, DarkStoneWallBlock> DARK_STONE_WALL =
        BLOCKS.register("dark_stone_wall", () ->
            new DarkStoneWallBlock(
                BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_PLANKS)
                    .strength(2.5f)
                    .requiresCorrectToolForDrops()
            ));


public static final DeferredHolder<Block, ThinWall> DARK_STONE_WALL_BOTTOM =
    BLOCKS.register("dark_stone_wall_bottom", 
        () -> new ThinWall(BlockBehaviour.Properties.of()
            .mapColor(MapColor.STONE)
            .strength(2.0f)
            .sound(SoundType.STONE)
            .noOcclusion()
        )
    );


public static final DeferredHolder<Block, Block> STONE_WALL_WINDOW = BLOCKS.register("stone_wall_window", () -> new RotatingStoneWallBlock(BlockBehaviour.Properties.of().strength(2.0f)));

public static final DeferredHolder<Block, Block> STONE_WALL_TOP_BLOCK =
    BLOCKS.register("stone_wall_top_block",
        () -> new Block(BlockBehaviour.Properties.of()
            .mapColor(MapColor.STONE)
            .strength(1.5F, 6.0F)
            .requiresCorrectToolForDrops()));

    public static final DeferredHolder<Block, ThinWall> STONE_WALL_TOP =
    BLOCKS.register("stone_wall_top", 
        () -> new ThinWall(BlockBehaviour.Properties.of()
            .mapColor(MapColor.STONE)
            .strength(2.0f)
            .sound(SoundType.STONE)
            .noOcclusion()
        )
    );

public static final DeferredHolder<Block, Block> PIER =
    BLOCKS.register("pier", () ->
        new Block(BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_PLANKS)
            .noOcclusion()
        )
    );

  public static final DeferredHolder<Block, CobbleStoneWallBlock> COBBLESTONE_WALL =
        BLOCKS.register("cobblestone_wall", () ->
            new CobbleStoneWallBlock(
                BlockBehaviour.Properties.ofFullCopy(Blocks.COBBLESTONE)
                    .strength(2.5f)
                    .requiresCorrectToolForDrops()
            ));


    public static final DeferredHolder<Block, ThinWall> COBBLESTONE_FOUNDATION =
    BLOCKS.register("cobblestone_foundation", 
        () -> new ThinWall(BlockBehaviour.Properties.of()
            .mapColor(MapColor.STONE)
            .strength(2.0f)
            .sound(SoundType.STONE)
            .noOcclusion()
        )
    );

public static final DeferredHolder<Block, ThinWall> COBBLESTONE_WALL_BOTTOM =
    BLOCKS.register("cobblestone_wall_bottom", 
        () -> new ThinWall(BlockBehaviour.Properties.of()
            .mapColor(MapColor.STONE)
            .strength(2.0f)
            .sound(SoundType.STONE)
            .noOcclusion()
        )
    );

    public static final DeferredHolder<Block, ThinWall> COBBLESTONE_WALL_TOP =
    BLOCKS.register("cobblestone_wall_top", 
        () -> new ThinWall(BlockBehaviour.Properties.of()
            .mapColor(MapColor.STONE)
            .strength(2.0f)
            .sound(SoundType.STONE)
            .noOcclusion()
        )
    );

    public static final DeferredHolder<Block, ThinWall> BIRCH_WALL =
    BLOCKS.register("birch_wall", 
        () -> new ThinWall(BlockBehaviour.Properties.of()
            .mapColor(MapColor.WOOD)
            .strength(1.0f)
            .sound(SoundType.WOOD)
            .noOcclusion()
        )
    );

    
  public static final DeferredHolder<Block, BirchWallBlock> BIRCH_WALL_BLOCK =
        BLOCKS.register("birch_wall_block", () ->
            new BirchWallBlock(
                BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_PLANKS)
                    .strength(2.5f)
                    .requiresCorrectToolForDrops()
            ));

    
    public static final DeferredHolder<Block, ThinWall> LOG_WALL =
    BLOCKS.register("log_wall", 
        () -> new ThinWall(BlockBehaviour.Properties.of()
            .mapColor(MapColor.WOOD)
            .strength(1.0f)
            .sound(SoundType.WOOD)
            .noOcclusion()
        )
    );

  public static final DeferredHolder<Block, LogWallBlock> LOG_WALL_BLOCK =
        BLOCKS.register("log_wall_block", () ->
            new LogWallBlock(
                BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_PLANKS)
                    .strength(2.5f)
                    .requiresCorrectToolForDrops()
            ));



  public static final DeferredHolder<Block, PlasterStoneWallBlock> PLASTER_STONE_WALL =
        BLOCKS.register("plaster_stone_wall", () ->
            new PlasterStoneWallBlock(
                BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_PLANKS)
                    .strength(2.5f)
                    .requiresCorrectToolForDrops()
            ));

public static final DeferredHolder<Block, ThinWall> PLASTER_STONE_FOUNDATION =
    BLOCKS.register("plaster_stone_foundation", 
        () -> new ThinWall(BlockBehaviour.Properties.of()
            .mapColor(MapColor.STONE)
            .strength(2.0f)
            .sound(SoundType.STONE)
            .noOcclusion()
        )
    );

public static final DeferredHolder<Block, ThinWall> PLASTER_STONE_WALL_BOTTOM =
    BLOCKS.register("plaster_stone_wall_bottom", 
        () -> new ThinWall(BlockBehaviour.Properties.of()
            .mapColor(MapColor.STONE)
            .strength(2.0f)
            .sound(SoundType.STONE)
            .noOcclusion()
        )
    );

    public static final DeferredHolder<Block, ThinWall> PLASTER_STONE_WALL_TOP =
    BLOCKS.register("plaster_stone_wall_top", 
        () -> new ThinWall(BlockBehaviour.Properties.of()
            .mapColor(MapColor.STONE)
            .strength(2.0f)
            .sound(SoundType.STONE)
            .noOcclusion()
        )
    );

public static final DeferredHolder<Block, WoodSupportFloorBlock> WOOD_SUPPORT_FLOOR = BLOCKS.register("wood_support_floor", () ->
    new WoodSupportFloorBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BARS).noOcclusion()));

  public static final DeferredHolder<Block, PlasterWoodWallBlock> PLASTER_WOOD_WALL =
        BLOCKS.register("plaster_wood_wall", () ->
            new PlasterWoodWallBlock(
                BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_PLANKS)
                    .strength(2.5f)
                    .requiresCorrectToolForDrops()
            ));


public static final DeferredHolder<Block, ThinWall> PLASTER_WOOD_FOUNDATION =
    BLOCKS.register("plaster_wood_foundation", 
        () -> new ThinWall(BlockBehaviour.Properties.of()
            .mapColor(MapColor.STONE)
            .strength(2.0f)
            .sound(SoundType.STONE)
            .noOcclusion()
        )
    );

public static final DeferredHolder<Block, ThinWall> PLASTER_WOOD_WALL_BOTTOM =
    BLOCKS.register("plaster_wood_wall_bottom", 
        () -> new ThinWall(BlockBehaviour.Properties.of()
            .mapColor(MapColor.STONE)
            .strength(2.0f)
            .sound(SoundType.STONE)
            .noOcclusion()
        )
    );

    public static final DeferredHolder<Block, ThinWall> PLASTER_WOOD_WALL_TOP =
    BLOCKS.register("plaster_wood_wall_top", 
        () -> new ThinWall(BlockBehaviour.Properties.of()
            .mapColor(MapColor.STONE)
            .strength(2.0f)
            .sound(SoundType.STONE)
            .noOcclusion()
        )
    );

// Furniture


        public static final DeferredHolder<Block, Block> MAGINCIA_STYLE_THRONE = BLOCKS.register(
            "magincia_style_throne",
            () -> new ChairBlock(0.1,
                    BlockBehaviour.Properties.of()
                    .sound(SoundType.WOOD)
                    .mapColor(MapColor.WOOD)
                    .strength(0.3f)
                    .noOcclusion()
            )
        );


        public static final DeferredHolder<Block, Block> WOODEN_THRONE = BLOCKS.register(
            "wooden_throne",
            () -> new ChairBlock(0.1,
                    BlockBehaviour.Properties.of()
                    .sound(SoundType.WOOD)
                    .mapColor(MapColor.WOOD)
                    .strength(0.3f)
                    .noOcclusion()
            )
        );

        public static final DeferredHolder<Block, Block> CHAIR_TRINSIC = BLOCKS.register(
            "chair_trinsic",
            () -> new ChairBlock(0.1,
                    BlockBehaviour.Properties.of()
                    .sound(SoundType.WOOD)
                    .mapColor(MapColor.WOOD)
                    .strength(0.3f)
                    .noOcclusion()
            )
        );

        public static final DeferredHolder<Block, Block> CHAIR_VESPER = BLOCKS.register(
            "chair_vesper",
            () -> new ChairBlock(0.1,
                    BlockBehaviour.Properties.of()
                    .sound(SoundType.WOOD)
                    .mapColor(MapColor.WOOD)
                    .strength(0.3f)
                    .noOcclusion()
            )
        );

        public static final DeferredHolder<Block, Block> WOODEN_CHAIR = BLOCKS.register(
            "wooden_chair",
            () -> new ChairBlock(0.1,
                    BlockBehaviour.Properties.of()
                    .sound(SoundType.WOOD)
                    .mapColor(MapColor.WOOD)
                    .strength(0.3f)
                    .noOcclusion()
            )
        );

        public static final DeferredHolder<Block, Block> STRAW_CHAIR = BLOCKS.register(
            "straw_chair",
            () -> new ChairBlock(0.1,
                    BlockBehaviour.Properties.of()
                    .sound(SoundType.WOOD)
                    .mapColor(MapColor.WOOD)
                    .strength(0.3f)
                    .noOcclusion()
            )
        );

        public static final DeferredHolder<Block, Block> STOOL = BLOCKS.register(
            "stool",
            () -> new ChairBlock(0.1,
                    BlockBehaviour.Properties.of()
                    .sound(SoundType.WOOD)
                    .mapColor(MapColor.WOOD)
                    .strength(0.3f)
                    .noOcclusion()
            )
        );

        public static final DeferredHolder<Block, Block> FOOTSTOOL = BLOCKS.register(
            "footstool",
            () -> new ChairBlock(0.1,
                    BlockBehaviour.Properties.of()
                    .sound(SoundType.WOOD)
                    .mapColor(MapColor.WOOD)
                    .strength(0.3f)
                    .noOcclusion()
            )
        );

        public static final DeferredHolder<Block, Block> BENCH = BLOCKS.register(
            "bench",
            () -> new ChairBlock(0.1,
                    BlockBehaviour.Properties.of()
                    .sound(SoundType.WOOD)
                    .mapColor(MapColor.WOOD)
                    .strength(0.3f)
                    .noOcclusion()
            )
        );


        public static final DeferredHolder<Block, Block> LORD_BRITISH_THRONE = BLOCKS.register(
            "lord_british_throne",
            () -> new ChairBlock(0.45,
                    BlockBehaviour.Properties.of()
                    .mapColor(MapColor.WOOD)
                    .strength(0.3f)
                    .noOcclusion()
            )
        );


        public static final DeferredHolder<Block, Block> DOUBLE_BED =
            BLOCKS.register("double_bed",
                    () -> new DoubleBedBlock(BlockBehaviour.Properties.of()
                            .mapColor(MapColor.COLOR_LIGHT_BLUE) // pick any colour you like
                            .strength(0.2F)
                            .noOcclusion()));



// Ores

        /*
         * The managed destroy-time ladder.
         *
         * Every one of these blocks used to register the same 3.0, so a Mining-10 coal seam cost
         * exactly as much holding as a Mining-99 valorite vein -- a shared default nobody chose
         * rather than a balance decision. The figures below are ordered by the Mining rank the
         * catalogue already states (mining/mineables.json `required_mining`), which is the
         * authority for material rank; nothing is duplicated here except the timing itself, and
         * MiningHardnessLadderTest re-derives the ordering from that catalogue so the two cannot
         * drift apart.
         *
         *   rock/mineral tier            metal tier (rank -> destroy time)
         *   coal              req 10  2.0   silver       req 55  3.0
         *   metamorphic_rock  req 30  2.2   tin          req 65  3.4
         *   glacial_rock      req 35  2.4   shadow_iron  req 70  3.8
         *   igneous_rock      req 40  2.6   copper       req 75  4.2
         *   volcanic_rock     req 45  2.8   gold         req 85  4.6
         *                                   agapite      req 90  5.0
         *                                   verite       req 95  5.4
         *                                   valorite     req 99  5.8
         *
         * Deliberately gentle: with the project pickaxe this is roughly 0.9s at the bottom and
         * 2.5s at the summit, so the progression is felt without turning late-game ore into an
         * endurance mechanic. Skill gating and dig duration stay separate dimensions -- the ladder
         * borrows the rank ORDER from `required_mining`, never its numbers.
         *
         * Blast resistance stays 3.0 for all of them; see BaseOreBlock.
         */

        /**
         * Managed coal. Deliberately not {@code minecraft:coal_ore}: that block generates in every
         * legacy chunk and is placed by structures, so keying the economy on it would let old
         * terrain decide how much coal exists. This one is placed only by the deposit platform.
         */
        public static final DeferredHolder<Block, Block> COAL_ORE = BLOCKS.register(
                "coal_ore", () -> new BaseOreBlock(2.0F));

        public static final DeferredHolder<Block, Block> COPPER_ORE = BLOCKS.register(
                "copper_ore", () -> new BaseOreBlock(4.2F));
                
        public static final DeferredHolder<Block, Block> TIN_ORE = BLOCKS.register(
                "tin_ore", () -> new BaseOreBlock(3.4F));

        public static final DeferredHolder<Block, Block> SILVER_ORE = BLOCKS.register(
                "silver_ore", () -> new BaseOreBlock(3.0F));

        public static final DeferredHolder<Block, Block> GOLD_ORE = BLOCKS.register(
                "gold_ore", () -> new BaseOreBlock(4.6F));

        public static final DeferredHolder<Block, Block> SHADOW_IRON_ORE = BLOCKS.register(
                "shadow_iron_ore", () -> new BaseOreBlock(3.8F));

        public static final DeferredHolder<Block, Block> AGAPITE_ORE = BLOCKS.register(
                "agapite_ore", () -> new BaseOreBlock(5.0F));

        public static final DeferredHolder<Block, Block> VERITE_ORE = BLOCKS.register(
                "verite_ore", () -> new BaseOreBlock(5.4F));

        public static final DeferredHolder<Block, Block> VALORITE_ORE = BLOCKS.register(
                "valorite_ore", () -> new BaseOreBlock(5.8F));

        public static final DeferredHolder<Block, Block> HIGH_PURITY_SILVER_ORE = BLOCKS.register(
                "high_purity_silver_ore", () -> new BaseOreBlock(3.0F));

        public static final DeferredHolder<Block, Block> IGNEOUS_ROCK = BLOCKS.register(
                "igneous_rock", () -> new BaseOreBlock(2.6F));

        public static final DeferredHolder<Block, Block> METAMORPHIC_ROCK = BLOCKS.register(
                "metamorphic_rock", () -> new BaseOreBlock(2.2F));

        public static final DeferredHolder<Block, Block> VOLCANIC_ROCK = BLOCKS.register(
                "volcanic_rock", () -> new BaseOreBlock(2.8F));

        public static final DeferredHolder<Block, Block> GLACIAL_ROCK = BLOCKS.register(
                "glacial_rock", () -> new BaseOreBlock(2.4F));

        /**
         * The managed clay bed. Soft sediment worked with a shovel, not a pickaxe, so it is
         * deliberately absent from the Mining catalogue; {@code ManagedDeposits} owns the rule.
         *
         * <p>Registered beside the ores because it is the same kind of thing: a resource block
         * an administrator places, with no item form and no loot table, whose only legitimate
         * removal is the extraction flow.
         */
        public static final DeferredHolder<Block, ManagedDepositBlock> CLAY_DEPOSIT = BLOCKS.register(
                "clay_deposit",
                () -> new ManagedDepositBlock(BlockBehaviour.Properties.of()
                        .mapColor(MapColor.CLAY)
                        .strength(0.6F)
                        .sound(SoundType.GRAVEL)));

        /**
         * The managed silica bed: a whiter, purer sand than the beach it sits beside.
         *
         * <p>Shovel work like the clay bed, and a deposit for the same reason — registering
         * {@code minecraft:sand} would make every beach in the world a glass mine.
         */
        public static final DeferredHolder<Block, ManagedDepositBlock> SILICA_SAND_DEPOSIT = BLOCKS.register(
                "silica_sand_deposit",
                () -> new ManagedDepositBlock(BlockBehaviour.Properties.of()
                        .mapColor(MapColor.TERRACOTTA_WHITE)
                        .strength(0.5F)
                        .sound(SoundType.SAND)));

        /**
         * The managed sandstone quarry face.
         *
         * <p>Pickaxe work, and therefore NOT a {@code ManagedDeposits} entry: it goes through the
         * Mining catalogue with the ores, which is the system that already knows how to hand a
         * pickaxe a graded stone. The catalogue keys on block type, which is safe here for the
         * same reason it is safe for {@code silver_ore} — this block exists only where somebody
         * put one. {@code minecraft:sandstone} stays out of it and stays worthless.
         */
        public static final DeferredHolder<Block, Block> SANDSTONE_DEPOSIT = BLOCKS.register(
                "sandstone_deposit",
                () -> new Block(BlockBehaviour.Properties.of()
                        .mapColor(MapColor.SAND)
                        // Destroy time 1.6, blast resistance unchanged at 3.0. It shipped at 3.0
                        // for both, which put a Mining-5 quarry face on the same dig as a
                        // Mining-99 valorite vein -- the shared-default artefact, not a decision.
                        // 1.6 sits just above vanilla stone, which is what a soft early-game
                        // sandstone face should cost.
                        .strength(1.6F, 3.0F)
                        // Milestone 1: a quarry face is a place, not a material. It travels with
                        // its restoration record or not at all, exactly like BaseOreBlock.
                        .pushReaction(net.minecraft.world.level.material.PushReaction.BLOCK)
                        .sound(SoundType.STONE)));

        public static final DeferredHolder<Block, Block> METAL_DOOR = BLOCKS.register(
        "metal_door", MetalDoorBlock::new);

public static final DeferredHolder<Block, Block> LOCKABLE_METAL_DOOR = BLOCKS.register(
    "lockable_metal_door",
    () -> new LockableDoorBlock(
        BritanniaBlockSetTypes.METAL_DOOR,
        BlockBehaviour.Properties.of()
            .mapColor(MapColor.METAL)
            .strength(5.0F)
            .noOcclusion()
            .sound(SoundType.METAL)
    )
);

public static final DeferredHolder<Block, Block> WOODEN_GATE = BLOCKS.register(
    "wooden_gate",
    () -> new AutoClosingDoorBlock(
            BritanniaBlockSetTypes.WOODEN_GATE,
            BlockBehaviour.Properties.of()
                .mapColor(MapColor.WOOD)
                .strength(3.0F)
                .noOcclusion()
                .sound(SoundType.WOOD))
);

public static final DeferredHolder<Block, Block> IRON_FENCE_GATE = BLOCKS.register("iron_fence_gate", 
    () -> new TripleMetalDoorBlock());



public static final DeferredHolder<Block, Block> WOOD_DOOR = BLOCKS.register(
    "wood_door",
    () -> new AutoClosingDoorBlock(
            BritanniaBlockSetTypes.WOOD_DOOR,
            BlockBehaviour.Properties.of()
                .mapColor(MapColor.WOOD)
                .strength(3.0F)
                .noOcclusion()
                .sound(SoundType.WOOD))
);

public static final DeferredHolder<Block, Block> LOCKABLE_WOOD_DOOR = BLOCKS.register(
    "lockable_wood_door",
    () -> new LockableDoorBlock(
            BritanniaBlockSetTypes.WOOD_DOOR,
            BlockBehaviour.Properties.of()
                .mapColor(MapColor.WOOD)
                .strength(3.0F)
                .noOcclusion()
                .sound(SoundType.WOOD))
);

public static final DeferredHolder<Block, BlankSignHolder> BLANK_SIGN_HOLDER = BLOCKS.register(
            "blank_sign_holder",
            () -> new BlankSignHolder(BlockBehaviour.Properties.of()
                    .strength(2.0f, 3.0f)
                    .sound(SoundType.METAL)
                    .noOcclusion())
            );

public static final DeferredHolder<Block, ChessBoardBlock> CHESS_BOARD =
        BLOCKS.register("chess_board", ChessBoardBlock::new);

    // Villa DoubleWallBlock Series
    public static final DeferredHolder<Block, DoubleWallBlock> PLASTER_ORNATE_WALL_UPPER = BLOCKS.register("plaster_ornate_wall_upper", () -> new DoubleWallBlock(BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(2.0f).sound(SoundType.STONE).noOcclusion()));
    public static final DeferredHolder<Block, DoubleWallBlock> PLASTER_ORNATE_WALL_1 = BLOCKS.register("plaster_ornate_wall_1", () -> new DoubleWallBlock(BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(2.0f).sound(SoundType.STONE).noOcclusion()));
    public static final DeferredHolder<Block, DoubleWallBlock> PLASTER_ORNATE_WALL_2 = BLOCKS.register("plaster_ornate_wall_2", () -> new DoubleWallBlock(BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(2.0f).sound(SoundType.STONE).noOcclusion()));
    public static final DeferredHolder<Block, DoubleWallBlock> PLASTER_SMALL_WINDOW = BLOCKS.register("plaster_small_window", () -> new DoubleWallBlock(BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(2.0f).sound(SoundType.STONE).noOcclusion()));
    public static final DeferredHolder<Block, MirrorableWallBlock> ORNATE_WALL_LARGE_WINDOW = BLOCKS.register("ornate_wall_large_window", () -> new MirrorableWallBlock(BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(2.0f).sound(SoundType.STONE).noOcclusion()));
    // The window families whose straight models have asymmetric furniture to move, so the ones
    // where the interior decorator's window-side toggle has something to show. plaster_small_window
    // and plaster_and_stone_window are still placeholder art; switch them to MirrorableWallBlock
    // once they have real models.
    public static final DeferredHolder<Block, MirrorableWallBlock> PLASTER_WALL_LARGE_WINDOW = BLOCKS.register("plaster_wall_large_window", () -> new MirrorableWallBlock(BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(2.0f).sound(SoundType.STONE).noOcclusion()));
    public static final DeferredHolder<Block, DoubleWallBlock> PLASTER_WALL_SUPPORT_DIAGONAL_EAST = BLOCKS.register("plaster_wall_support_diagonal_east", () -> new DoubleWallBlock(BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(2.0f).sound(SoundType.STONE).noOcclusion()));
    public static final DeferredHolder<Block, DoubleWallBlock> PLASTER_WALL_SUPPORT_DIAGONAL_SOUTH = BLOCKS.register("plaster_wall_support_diagonal_south", () -> new DoubleWallBlock(BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(2.0f).sound(SoundType.STONE).noOcclusion()));
    public static final DeferredHolder<Block, DoubleWallBlock> PLASTER_WALL_SUPPORT_OPEN = BLOCKS.register("plaster_wall_support_open", () -> new DoubleWallBlock(BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(2.0f).sound(SoundType.STONE).noOcclusion()));
    public static final DeferredHolder<Block, DoubleWallBlock> PLASTER_WALL_BLANK = BLOCKS.register("plaster_wall_blank", () -> new DoubleWallBlock(BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(2.0f).sound(SoundType.STONE).noOcclusion()));
    public static final DeferredHolder<Block, MirrorableWallBlock> PLASTER_WALL_AND_SUPPORT_BLANK = BLOCKS.register("plaster_wall_and_support_blank", () -> new MirrorableWallBlock(BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(2.0f).sound(SoundType.STONE).noOcclusion()));
    public static final DeferredHolder<Block, DoubleWallBlock> PLASTER_ARCHWAY = BLOCKS.register("plaster_archway", () -> new DoubleWallBlock(BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(2.0f).sound(SoundType.STONE).noOcclusion()));
    public static final DeferredHolder<Block, DoubleWallBlock> PLASTER_AND_STONE_WINDOW = BLOCKS.register("plaster_and_stone_window", () -> new DoubleWallBlock(BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(2.0f).sound(SoundType.STONE).noOcclusion()));
    public static final DeferredHolder<Block, DoubleWallBlock> ORNATE_SANDSTONE_WALL = BLOCKS.register("ornate_sandstone_wall", () -> new DoubleWallBlock(BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(2.0f).sound(SoundType.STONE).noOcclusion()));
    public static final DeferredHolder<Block, DoubleWallBlock> REGULAR_SANDSTONE_WALL = BLOCKS.register("regular_sandstone_wall", () -> new DoubleWallBlock(BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(2.0f).sound(SoundType.STONE).noOcclusion()));
    public static final DeferredHolder<Block, DoubleWallBlock> SANDSTONE_BLOCK_WALL = BLOCKS.register("sandstone_block_wall", () -> new DoubleWallBlock(BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(2.0f).sound(SoundType.STONE).noOcclusion()));
    public static final DeferredHolder<Block, SandstoneWindowBlock> ORNATE_SANDSTONE_WINDOW = BLOCKS.register("ornate_sandstone_window", () -> SandstoneWindowBlock.ornate(BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(2.0f).sound(SoundType.STONE).noOcclusion()));
    public static final DeferredHolder<Block, SandstoneWindowBlock> SANDSTONE_WINDOW = BLOCKS.register("sandstone_window", () -> SandstoneWindowBlock.sandstone(BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(2.0f).sound(SoundType.STONE).noOcclusion()));
    public static final DeferredHolder<Block, DoubleWallBlock> SANDSTONE_POST = BLOCKS.register("sandstone_post", () -> new DoubleWallBlock(BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(2.0f).sound(SoundType.STONE).noOcclusion()));
    public static final DeferredHolder<Block, DoubleWallBlock> ORNATE_SANDSTONE_POST = BLOCKS.register("ornate_sandstone_post", () -> new DoubleWallBlock(BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(2.0f).sound(SoundType.STONE).noOcclusion()));
    public static final DeferredHolder<Block, SandstoneBattlementBlock> SANDSTONE_BATTLEMENT = BLOCKS.register("sandstone_battlement", () -> new SandstoneBattlementBlock(BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(2.0f).sound(SoundType.STONE).noOcclusion()));
    public static final DeferredHolder<Block, DoubleWallBlock> SANDSTONE_COLUMN = BLOCKS.register("sandstone_column", () -> new DoubleWallBlock(BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(2.0f).sound(SoundType.STONE).noOcclusion()));
    public static final DeferredHolder<Block, BannisterBlock> BANNISTER = BLOCKS.register("bannister", () -> new BannisterBlock(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(2.0f).sound(SoundType.WOOD).noOcclusion()));
    public static final DeferredHolder<Block, WoodenFenceBlock> WOODEN_FENCE = BLOCKS.register("wooden_fence", () -> new WoodenFenceBlock(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(2.0f).sound(SoundType.WOOD).noOcclusion()));

    /** 3x3 timber post, 32 voxels tall, in one corner of the block. */
    public static final DeferredHolder<Block, PlasterWoodPostBlock> PLASTER_WOOD_POST = BLOCKS.register("plaster_wood_post", () -> new PlasterWoodPostBlock(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(2.0f).sound(SoundType.WOOD).noOcclusion()));

    // Half-height plaster walls: 16 tall, 5 deep, on the block edge. Same connection logic as the
    // full-height family, so they turn corners the same way.
    public static final DeferredHolder<Block, PlasterWallBlankHalfBlock> PLASTER_WALL_BLANK_HALF = BLOCKS.register("plaster_wall_blank_half", () -> new PlasterWallBlankHalfBlock(BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(2.0f).sound(SoundType.STONE).noOcclusion()));
    public static final DeferredHolder<Block, PlasterWallHalfBlock> PLASTER_WALL_AND_SUPPORT_BLANK_HALF = BLOCKS.register("plaster_wall_and_support_blank_half", () -> new PlasterWallHalfBlock(BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(2.0f).sound(SoundType.STONE).noOcclusion()));
    public static final DeferredHolder<Block, PlasterWallHalfBlock> PLASTER_WALL_SUPPORT_DIAGONAL_EAST_HALF = BLOCKS.register("plaster_wall_support_diagonal_east_half", () -> new PlasterWallHalfBlock(BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(2.0f).sound(SoundType.STONE).noOcclusion()));
    public static final DeferredHolder<Block, PlasterWallHalfBlock> PLASTER_WALL_SUPPORT_DIAGONAL_SOUTH_HALF = BLOCKS.register("plaster_wall_support_diagonal_south_half", () -> new PlasterWallHalfBlock(BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(2.0f).sound(SoundType.STONE).noOcclusion()));

    /** Ceiling panels: the underside counterparts of the floor deck and joist edge. */
    public static final DeferredHolder<Block, CeilingPanelBlock> CEILING_PLANKS = BLOCKS.register("ceiling_planks", () -> new CeilingPanelBlock(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(2.0f).sound(SoundType.WOOD).noOcclusion()));
    public static final DeferredHolder<Block, CeilingJoistEdgeBlock> CEILING_JOIST_EDGE = BLOCKS.register("ceiling_joist_edge", () -> new CeilingJoistEdgeBlock(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(2.0f).sound(SoundType.WOOD).noOcclusion()));

    /** Raised planting bed: brick kerb outside, soil recessed inside. */
    public static final DeferredHolder<Block, HouseFarmPlotBlock> HOUSE_FARM_PLOT = BLOCKS.register("house_farm_plot", () -> new HouseFarmPlotBlock(BlockBehaviour.Properties.of().mapColor(MapColor.DIRT).strength(1.5f).sound(SoundType.GRAVEL)));

    /** Three-block-tall lamp post. Follows the CandelabraBlock pattern: light 15 plus its block entity. */
    public static final DeferredHolder<Block, VillaLampPostBlock> VILLA_LAMP_POST = BLOCKS.register("villa_lamp_post", () -> new VillaLampPostBlock(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(0.5f).sound(SoundType.WOOD).noOcclusion().lightLevel(state -> 15)));

    public static final DeferredHolder<Block, CustomSandstoneBrickBlock> CUSTOM_SANDSTONE_BRICK = BLOCKS.register("custom_sandstone_brick", () -> new CustomSandstoneBrickBlock(BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(2.0f).sound(SoundType.STONE)));
    public static final DeferredHolder<Block, StairBlock> CUSTOM_SANDSTONE_BRICK_STAIRS_0 = registerSandstoneBrickStairs("custom_sandstone_brick_stairs_0");
    public static final DeferredHolder<Block, StairBlock> CUSTOM_SANDSTONE_BRICK_STAIRS_1 = registerSandstoneBrickStairs("custom_sandstone_brick_stairs_1");
    public static final DeferredHolder<Block, StairBlock> CUSTOM_SANDSTONE_BRICK_STAIRS_2 = registerSandstoneBrickStairs("custom_sandstone_brick_stairs_2");
    public static final DeferredHolder<Block, StairBlock> CUSTOM_SANDSTONE_BRICK_STAIRS_3 = registerSandstoneBrickStairs("custom_sandstone_brick_stairs_3");

    private static DeferredHolder<Block, StairBlock> registerSandstoneBrickStairs(String name) {
        return BLOCKS.register(name, () -> new StairBlock(
                CUSTOM_SANDSTONE_BRICK.value().defaultBlockState(),
                BlockBehaviour.Properties.ofFullCopy(Blocks.SANDSTONE_STAIRS)));
    }

    public static final DeferredHolder<Block, SandstoneBrickRoadBlock> LIGHT_SANDSTONE_BRICK_ROAD = BLOCKS.register("light_sandstone_brick_road", () -> new SandstoneBrickRoadBlock(BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(2.0f).sound(SoundType.STONE)));
    public static final DeferredHolder<Block, SandstoneBrickRoadBlock> MEDIUM_SANDSTONE_BRICK_ROAD = BLOCKS.register("medium_sandstone_brick_road", () -> new SandstoneBrickRoadBlock(BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(2.0f).sound(SoundType.STONE)));

    public static final DeferredHolder<Block, SandstoneBrickRoadBlock> DARK_SANDSTONE_BRICK_ROAD = BLOCKS.register("dark_sandstone_brick_road", () -> new SandstoneBrickRoadBlock(BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(2.0f).sound(SoundType.STONE)));

    public static final DeferredHolder<Block, SandstonePaverBlock> LIGHT_SANDSTONE_PAVER = BLOCKS.register("light_sandstone_paver", () -> new SandstonePaverBlock(BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(2.0f).sound(SoundType.STONE)));
    public static final DeferredHolder<Block, SandstonePaverBlock> DARK_SANDSTONE_PAVER = BLOCKS.register("dark_sandstone_paver", () -> new SandstonePaverBlock(BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(2.0f).sound(SoundType.STONE)));

    // New-assets Milestone 2. Purchased-pack geometry is temporary placeholder art.
    public static final DeferredHolder<Block, DecorativePropBlock> GLOBE = BLOCKS.register("globe", () ->
            new DecorativePropBlock(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(1.0f).sound(SoundType.WOOD).noOcclusion(), Block.box(1, 0, 1, 15, 16, 15), true));
    public static final DeferredHolder<Block, DecorativePlantBlock> FERN = BLOCKS.register("fern", () ->
            new DecorativePlantBlock(BlockBehaviour.Properties.of().mapColor(MapColor.PLANT).instabreak().sound(SoundType.GRASS).noCollission().noOcclusion().replaceable(), Block.box(3, 0, 3, 13, 10, 13)));
    public static final DeferredHolder<Block, HedgeBushBlock> HEDGE_BUSH = BLOCKS.register("hedge_bush", () ->
            new HedgeBushBlock(BlockBehaviour.Properties.of().mapColor(MapColor.PLANT).instabreak()
                    .sound(SoundType.GRASS).noOcclusion(),
                    Block.box(2, 0, 2, 14, 16, 14)));
    public static final DeferredHolder<Block, PoolOfBloodBlock> POOL_OF_BLOOD = BLOCKS.register("pool_of_blood", () ->
            new PoolOfBloodBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_RED).instabreak()
                    .sound(SoundType.MUD).noCollission().noOcclusion()));
    public static final DeferredHolder<Block, DecorativePropBlock> FOLDED_CLOTH = BLOCKS.register("folded_cloth", () ->
            new DecorativePropBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_PURPLE).strength(0.3f).sound(SoundType.WOOL).noOcclusion(), Block.box(1, 0, 2, 15, 12, 14), true));
    public static final DeferredHolder<Block, DecorativePropBlock> BOLT_OF_CLOTH = BLOCKS.register("bolt_of_cloth", () ->
            new DecorativePropBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_MAGENTA).strength(0.3f).sound(SoundType.WOOL).noOcclusion(), Block.box(2, 0, 4, 14, 7, 12), true));
    public static final DeferredHolder<Block, DecorativePropBlock> PEWTER_MUG = BLOCKS.register("pewter_mug", () ->
            new DecorativePropBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(0.8f).sound(SoundType.METAL).noOcclusion(), Block.box(5, 0, 5, 11, 8, 11), true));
    public static final DeferredHolder<Block, DecorativePropBlock> KETTLE = BLOCKS.register("kettle", () ->
            new DecorativePropBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(0.8f).sound(SoundType.METAL).noOcclusion(), Block.box(3, 0, 3, 13, 11, 13), true));
    public static final DeferredHolder<Block, DecorativePropBlock> PLATES_AND_SILVERWARE = BLOCKS.register("plates_and_silverware", () ->
            new DecorativePropBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(0.4f).sound(SoundType.METAL).noOcclusion(), Block.box(2, 0, 2, 14, 2, 14), true));

    private static DecorativeMultiblockBlock merchantCart() {
        return new DecorativeMultiblockBlock(
                BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(2.0F)
                        .sound(SoundType.WOOD).noOcclusion().pushReaction(PushReaction.BLOCK),
                -1, 1, -1, 1, -1, 1,
                (x, y, z) -> y < 1
                        ? Block.box(1, 0, 1, 15, 16, 15)
                        : Block.box(1, 0, 1, 15, 8, 15));
    }

    public static final DeferredHolder<Block, DecorativeMultiblockBlock> MERCHANT_CART_RED =
            BLOCKS.register("merchant_cart_red", BlockRegistry::merchantCart);
    public static final DeferredHolder<Block, DecorativeMultiblockBlock> MERCHANT_CART_PURPLE =
            BLOCKS.register("merchant_cart_purple", BlockRegistry::merchantCart);
    public static final DeferredHolder<Block, DecorativeMultiblockBlock> MERCHANT_CART_BLUE =
            BLOCKS.register("merchant_cart_blue", BlockRegistry::merchantCart);
    public static final DeferredHolder<Block, DecorativeMultiblockBlock> MERCHANT_CART_BLACK =
            BLOCKS.register("merchant_cart_black", BlockRegistry::merchantCart);
    public static final DeferredHolder<Block, DecorativeMultiblockBlock> MERCHANT_CART_GREEN =
            BLOCKS.register("merchant_cart_green", BlockRegistry::merchantCart);
    public static final DeferredHolder<Block, DecorativeMultiblockBlock> MERCHANT_CART_YELLOW =
            BLOCKS.register("merchant_cart_yellow", BlockRegistry::merchantCart);
    public static final DeferredHolder<Block, DecorativeMultiblockBlock> MERCHANT_CART_WHITE =
            BLOCKS.register("merchant_cart_white", BlockRegistry::merchantCart);

    private static DecorativeMultiblockBlock marketStall() {
        return new DecorativeMultiblockBlock(
                BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(2.0F)
                        .sound(SoundType.WOOD).noOcclusion().pushReaction(PushReaction.BLOCK),
                -1, 1, 0, 2, 0, 0,
                BlockRegistry::marketStallCellShape);
    }

    /** Collision follows the two side frames, rear cloth/counter, and high canopy. */
    private static VoxelShape marketStallCellShape(int x, int y, int z) {
        VoxelShape shape = Shapes.empty();
        if (x != 0) {
            double minX = x < 0 ? 0.0D : 12.0D;
            double maxX = x < 0 ? 4.0D : 16.0D;
            shape = Shapes.or(shape,
                    Block.box(minX, 0, 0, maxX, 16, 4),
                    Block.box(minX, 0, 14, maxX, 16, 16));
        }

        double curtainMinY = y == 0 ? 1.0D : 0.0D;
        double curtainMaxY = y == 2 ? 12.0D : 16.0D;
        shape = Shapes.or(shape, Block.box(0, curtainMinY, 15.5D, 16, curtainMaxY, 16));
        if (y == 1) {
            shape = Shapes.or(shape, Block.box(0, 8, 14, 16, 11, 16));
        } else if (y == 2) {
            shape = Shapes.or(shape,
                    Block.box(0, 6, 0, 16, 12, 2),
                    Block.box(0, 11.5D, 0, 16, 12, 16));
        }
        return shape;
    }

    public static final DeferredHolder<Block, DecorativeMultiblockBlock> MARKET_STALL_RED =
            BLOCKS.register("market_stall_red", BlockRegistry::marketStall);
    public static final DeferredHolder<Block, DecorativeMultiblockBlock> MARKET_STALL_BLUE =
            BLOCKS.register("market_stall_blue", BlockRegistry::marketStall);
    public static final DeferredHolder<Block, DecorativeMultiblockBlock> MARKET_STALL_GREEN =
            BLOCKS.register("market_stall_green", BlockRegistry::marketStall);
    public static final DeferredHolder<Block, DecorativeMultiblockBlock> MARKET_STALL_PURPLE =
            BLOCKS.register("market_stall_purple", BlockRegistry::marketStall);

    public static final DeferredHolder<Block, DecorativeMultiblockBlock> FOUNTAIN = BLOCKS.register("fountain", () ->
            new DecorativeMultiblockBlock(
                    BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(2.0F)
                            .sound(SoundType.STONE).noOcclusion().pushReaction(PushReaction.BLOCK),
                    -1, 1, -1, 1, -1, 1,
                    (x, y, z) -> y == -1
                            ? fountainBaseShape(x, z)
                            : x == 0 && z == 0
                                    ? (y == 0
                                            ? Shapes.or(
                                                    Block.box(0, 0, 0, 16, 14, 16),
                                                    Block.box(5, 0, 5, 11, 16, 11))
                                            : Block.box(5, 0, 5, 11, 13, 11))
                                    : Shapes.empty()));

    private static VoxelShape fountainBaseShape(int x, int z) {
        double minX = x == -1 ? 3.0D : 0.0D;
        double maxX = x == 1 ? 13.0D : 16.0D;
        double minZ = z == -1 ? 3.0D : 0.0D;
        double maxZ = z == 1 ? 13.0D : 16.0D;
        return Block.box(minX, 0, minZ, maxX, 13, maxZ);
    }

    public static final DeferredHolder<Block, DecorativeMultiblockBlock> SCARECROW = BLOCKS.register("scarecrow", () ->
            new DecorativeMultiblockBlock(
                    BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(1.0F)
                            .sound(SoundType.WOOD).noOcclusion().pushReaction(PushReaction.BLOCK),
                    0, 1, 0, 1, 0, 0,
                    (x, y, z) -> y == 0
                            ? (x == 0 ? Block.box(7, 0, 6, 10, 16, 10) : Shapes.empty())
                            : Block.box(0, 0, 6, 16, 9, 10)));

    public static final DeferredHolder<Block, DecorativeMultiblockBlock> DRESS_FORM = BLOCKS.register("dress_form", () ->
            new DecorativeMultiblockBlock(
                    BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(1.0F)
                            .sound(SoundType.WOOD).noOcclusion().pushReaction(PushReaction.BLOCK),
                    0, 0, 0, 1, 0, 0,
                    (x, y, z) -> y == 0
                            ? Block.box(3, 0, 3, 13, 16, 13)
                            : Block.box(4, 0, 5, 12, 16, 11)));

    public static final DeferredHolder<Block, LoomBlock> LOOM = BLOCKS.register("loom", () ->
            new LoomBlock(
                    BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(2.0F)
                            .sound(SoundType.WOOD).noOcclusion().pushReaction(PushReaction.BLOCK),
                    0, 1, -1, 1, 0, 0,
                    (x, y, z) -> y == 1
                            ? Block.box(1, 0, 4, 15, 8, 12)
                            : Block.box(2, 0, 4, 14, 16, 12)));

    public static final DeferredHolder<Block, SpinningWheelBlock> SPINNING_WHEEL = BLOCKS.register(
            "spinning_wheel", () -> new SpinningWheelBlock(
                    BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_MAGENTA).strength(1.5F)
                            .sound(SoundType.WOOD).noOcclusion(),
                    Shapes.or(
                            Block.box(1, 0, 5, 15, 3, 11),
                            Block.box(3, 3, 6, 5, 16, 10),
                            Block.box(11, 3, 6, 13, 16, 10),
                            Block.box(5, 5, 6, 11, 15, 10))));

    public static final DeferredHolder<Block, DisplayCaseBlock> DISPLAY_CASE = BLOCKS.register(
            "display_case", () -> new DisplayCaseBlock(
                    BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_MAGENTA).strength(1.5F)
                            .sound(SoundType.WOOD).noOcclusion().dynamicShape()
                            .pushReaction(PushReaction.BLOCK)));

    public static final DeferredHolder<Block, CrateBlock> SMALL_CRATE = BLOCKS.register("small_crate", () ->
            new CrateBlock(
                    BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(2.0F)
                            .sound(SoundType.WOOD).noOcclusion().pushReaction(PushReaction.BLOCK),
                    9, "container.britannia_mod.small_crate",
                    0, 0, 0, 0, 0, 0,
                    (x, y, z) -> CrateShapes.SMALL));

    public static final DeferredHolder<Block, CrateBlock> MEDIUM_CRATE = BLOCKS.register("medium_crate", () ->
            new CrateBlock(
                    BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_MAGENTA).strength(2.0F)
                            .sound(SoundType.WOOD).noOcclusion().pushReaction(PushReaction.BLOCK),
                    27, "container.britannia_mod.medium_crate",
                    0, 0, 0, 0, 0, 0,
                    (x, y, z) -> CrateShapes.MEDIUM));

    public static final DeferredHolder<Block, CrateBlock> LARGE_CRATE = BLOCKS.register("large_crate", () ->
            new CrateBlock(
                    BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(2.5F)
                            .sound(SoundType.WOOD).noOcclusion().pushReaction(PushReaction.BLOCK),
                    54, "container.britannia_mod.large_crate",
                    0, 1, 0, 1, 0, 1,
                    CrateShapes::largeCell));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CrateBlockEntity>> CRATE_BLOCK_ENTITY_TYPE =
            BLOCK_ENTITY_TYPES.register("crate", () -> BlockEntityType.Builder.of(
                    CrateBlockEntity::new,
                    SMALL_CRATE.get(), MEDIUM_CRATE.get(), LARGE_CRATE.get()).build(null));

    /**
     * The compact crate column: several crates a player sees separately, sharing one position.
     *
     * <p>Deliberately has no item, no recipe and no creative-tab entry. Players go on holding
     * {@code small_crate} and {@code medium_crate}; this is only what a position becomes once two of
     * them occupy it, and nothing but promotion produces one.
     */
    public static final DeferredHolder<Block, CrateStackBlock> CRATE_STACK = BLOCKS.register(
            "crate_stack", () -> new CrateStackBlock(
                    BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(2.0F)
                            .sound(SoundType.WOOD).noOcclusion().pushReaction(PushReaction.BLOCK)));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CrateStackBlockEntity>>
            CRATE_STACK_BLOCK_ENTITY_TYPE = BLOCK_ENTITY_TYPES.register("crate_stack",
                    () -> BlockEntityType.Builder.of(
                            CrateStackBlockEntity::new, CRATE_STACK.get()).build(null));

    public static final DeferredHolder<Block, WaterWellBlock> WATER_WELL = BLOCKS.register("water_well", () ->
            new WaterWellBlock(
                    BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(2.5F)
                            .sound(SoundType.STONE).noOcclusion().pushReaction(PushReaction.BLOCK),
                    0, 0, 0, 1, 0, 1,
                    (x, y, z) -> y == 0
                            ? Block.box(1, 0, 1, 15, 12, 15)
                            : Shapes.or(
                                    Block.box(1, 0, 1, 3, 16, 15),
                                    Block.box(13, 0, 1, 15, 16, 15),
                                    Block.box(0, 13, 0, 16, 16, 16))));

    public static final DeferredHolder<Block, LadderMultiblockBlock> LADDER = BLOCKS.register("ladder", () ->
            new LadderMultiblockBlock(
                    BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(1.5F)
                            .sound(SoundType.LADDER).noOcclusion().pushReaction(PushReaction.BLOCK),
                    0, 0, 0, 2, 0, 0,
                    (x, y, z) -> Shapes.or(
                            Block.box(1, 0, 2, 3, 16, 14),
                            Block.box(13, 0, 2, 15, 16, 14),
                            Block.box(1, 4, 2, 15, 6, 14),
                            Block.box(1, 12, 2, 15, 14, 14),
                            y == 2 ? Block.box(0, 14, 8, 16, 16, 16) : Shapes.empty())));

    public static final DeferredHolder<Block, TrainingDummyBlock> TRAINING_DUMMY = BLOCKS.register(
            "training_dummy", () -> new TrainingDummyBlock(
                    BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(2.0F)
                            .sound(SoundType.WOOD).noOcclusion().pushReaction(PushReaction.BLOCK)));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<TrainingDummyBlockEntity>>
            TRAINING_DUMMY_BLOCK_ENTITY_TYPE = BLOCK_ENTITY_TYPES.register(
                    "training_dummy", () -> BlockEntityType.Builder.of(
                            TrainingDummyBlockEntity::new, TRAINING_DUMMY.get()).build(null));

    public static void register(IEventBus modEventBus) {
        BLOCKS.register(modEventBus);
        BLOCK_ENTITY_TYPES.register(modEventBus);
        SignBlockRegistry.register(modEventBus);
        com.seggellion.britannia_mod.palm.PalmBlocks.register(modEventBus);

    }
}
