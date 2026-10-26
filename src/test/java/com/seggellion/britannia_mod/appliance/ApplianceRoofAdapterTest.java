package com.seggellion.britannia_mod.appliance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.seggellion.britannia_mod.block.FloorSlabBlock;
import com.seggellion.britannia_mod.block.VariantTopOnlySlabBlock;
import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.block.state.properties.StairsShape;
import net.neoforged.neoforge.registries.GameData;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class ApplianceRoofAdapterTest {
    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        GameData.unfreezeData();
    }

    @Test
    void ordinaryFloorsAreFiniteAndContainersFluidsAndUnknownStatesAreRejected() {
        assertTrue(ApplianceRoofAdapter.supports(Blocks.OAK_PLANKS.defaultBlockState(), null));
        assertTrue(ApplianceRoofAdapter.supports(Blocks.STONE.defaultBlockState(), null));
        assertFalse(ApplianceRoofAdapter.supports(Blocks.WATER.defaultBlockState(), null));
        assertFalse(ApplianceRoofAdapter.supports(Blocks.GLASS.defaultBlockState(), null));
        assertFalse(ApplianceRoofAdapter.supports(Blocks.CHEST.defaultBlockState(), null));
        assertFalse(ApplianceRoofAdapter.supports(Blocks.BEDROCK.defaultBlockState(), null));
        assertFalse(ApplianceRoofAdapter.supports(Blocks.AIR.defaultBlockState(), null));
        assertFalse(ApplianceRoofAdapter.supports(Blocks.OAK_SLAB.defaultBlockState(), null));
        assertThrows(IllegalArgumentException.class, () -> ApplianceRoofAdapter.capture(
                new ChestBlockEntity(BlockPos.ZERO, Blocks.CHEST.defaultBlockState())));
    }

    @Test
    void editableInteriorFoundationFloorIsDifferentFromProtectedPerimeterAndSupportBeam() {
        BlockState boards = Blocks.OAK_PLANKS.defaultBlockState();
        assertTrue(ApplianceRoofAdapter.supportedState(
                "britannia_mod:wooden_board_floor_foundation", boards, false));
        assertFalse(ApplianceRoofAdapter.supportedState(
                "britannia_mod:wooden_board_floor_foundation", boards, true));
        assertFalse(ApplianceRoofAdapter.supportedState(
                "britannia_mod:cobblestone_foundation", boards, false));
        assertFalse(ApplianceRoofAdapter.supportedState(
                "britannia_mod:wood_support_floor", boards, false));
        BlockState thin = new FloorSlabBlock(BlockBehaviour.Properties.of()).defaultBlockState();
        assertTrue(ApplianceRoofAdapter.supportedState(
                "britannia_mod:wooden_plank_floor_slab", thin, false));
        assertFalse(ApplianceRoofAdapter.supportedState(
                "another_mod:floor_slab", thin, false));
    }

    @Test
    void onlyDryStraightBottomSlopesQualifyForEachActualRoofFamily() {
        for (String id : List.of("cedar_roof", "thatch_roof", "tile_roof", "slate_roof")) {
            for (Direction facing : Direction.Plane.HORIZONTAL) {
                BlockState state = Blocks.BRICK_STAIRS.defaultBlockState()
                        .setValue(StairBlock.FACING, facing)
                        .setValue(StairBlock.HALF, Half.BOTTOM)
                        .setValue(StairBlock.SHAPE, StairsShape.STRAIGHT)
                        .setValue(StairBlock.WATERLOGGED, false);
                assertTrue(ApplianceRoofAdapter.supportedState("britannia_mod:" + id, state, false));
                assertFalse(ApplianceRoofAdapter.supportedState("britannia_mod:" + id,
                        state.setValue(StairBlock.HALF, Half.TOP), false));
                assertFalse(ApplianceRoofAdapter.supportedState("britannia_mod:" + id,
                        state.setValue(StairBlock.WATERLOGGED, true), false));
                for (StairsShape shape : StairsShape.values()) {
                    assertEquals(shape == StairsShape.STRAIGHT,
                            ApplianceRoofAdapter.supportedState("britannia_mod:" + id,
                                    state.setValue(StairBlock.SHAPE, shape), false));
                }
            }
        }
    }

    @Test
    void adaptiveRoofStatesRetainEveryVariationAndRejectLegacyGeometryAndWater() {
        VariantTopOnlySlabBlock roof = new VariantTopOnlySlabBlock(BlockBehaviour.Properties.of());
        for (int variation = 0; variation < 6; variation++) {
            BlockState state = roof.defaultBlockState()
                    .setValue(VariantTopOnlySlabBlock.VARIATION, variation);
            assertTrue(ApplianceRoofAdapter.supportedState("britannia_mod:slate_roof_flat", state, false));
            assertFalse(ApplianceRoofAdapter.supportedState("britannia_mod:slate_roof_flat",
                    state.setValue(SlabBlock.TYPE, SlabType.BOTTOM), false));
            assertFalse(ApplianceRoofAdapter.supportedState("britannia_mod:slate_roof_flat",
                    state.setValue(SlabBlock.TYPE, SlabType.DOUBLE), false));
            assertFalse(ApplianceRoofAdapter.supportedState("britannia_mod:slate_roof_flat",
                    state.setValue(SlabBlock.WATERLOGGED, true), false));
        }
    }

    @Test
    void strictPayloadDistinguishesUndecoratedRoofFromLostOrForgedDecoration() {
        CompoundTag absent = new CompoundTag();
        CompoundTag decorated = new CompoundTag();
        decorated.putString("BottomTexture", "britannia_mod:block/structure/wood_ceiling");
        assertTrue(ApplianceRoofAdapter.validRoofPayload(false, absent));
        assertFalse(ApplianceRoofAdapter.validRoofPayload(true, absent), "lost texture must not look clean");
        assertTrue(ApplianceRoofAdapter.validRoofPayload(true, decorated));
        assertFalse(ApplianceRoofAdapter.validRoofPayload(false, decorated));
        for (String bad : List.of("", "not a resource id", "minecraft:block/air", "minecraft:")) {
            CompoundTag malformed = new CompoundTag();
            malformed.putString("BottomTexture", bad);
            assertFalse(ApplianceRoofAdapter.validRoofPayload(true, malformed), bad);
        }
        CompoundTag wrongType = new CompoundTag();
        wrongType.putInt("BottomTexture", 4);
        assertFalse(ApplianceRoofAdapter.validRoofPayload(true, wrongType));
        CompoundTag inventory = decorated.copy();
        inventory.put("Items", new CompoundTag());
        assertFalse(ApplianceRoofAdapter.validRoofPayload(true, inventory));
    }

    @Test
    void ordinaryOriginalsCannotSmuggleBlockEntityDataAndAirRollbackIsExplicit() {
        CompoundTag empty = ApplianceRoofAdapter.capture(null);
        assertTrue(empty.isEmpty());
        assertTrue(ApplianceRoofAdapter.validPayload(Blocks.AIR.defaultBlockState(), empty));
        assertTrue(ApplianceRoofAdapter.validPayload(Blocks.STONE.defaultBlockState(), empty));
        assertFalse(ApplianceRoofAdapter.validPayload(Blocks.CHEST.defaultBlockState(), empty));
        CompoundTag payload = new CompoundTag();
        payload.putString("BottomTexture", "minecraft:block/stone");
        assertFalse(ApplianceRoofAdapter.validPayload(Blocks.STONE.defaultBlockState(), payload));
        assertFalse(ApplianceRoofAdapter.validPayload(Blocks.AIR.defaultBlockState(), payload));
        assertFalse(ApplianceRoofAdapter.validPayload(Blocks.STONE.defaultBlockState(), null));
    }
}
