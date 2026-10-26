package com.seggellion.britannia_mod.appliance;

import com.seggellion.britannia_mod.block.TopOnlySlabBlock;
import com.seggellion.britannia_mod.block.entity.AdaptiveRoofBlockEntity;
import com.seggellion.britannia_mod.util.ModTags;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.block.state.properties.StairsShape;

/**
 * The deliberately finite floor/roof penetration contract.
 *
 * <p>This is a state/payload adapter, not permission to remove a block. The placement/lifecycle
 * transaction must authorize the position and prove it still owns the current cell before calling
 * {@link #restore}. Arbitrary block-entity data is never captured or recreated here.
 */
public final class ApplianceRoofAdapter {
    private static final String BOTTOM_TEXTURE = "BottomTexture";
    private static final ResourceLocation AIR_TEXTURE = ResourceLocation.withDefaultNamespace("block/air");
    private static final int RESTORE_FLAGS =
            Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;

    private static final Set<String> FULL_FLOORS = Set.of(
            "britannia_mod:cobblestone_wall","britannia_mod:stone_wall","britannia_mod:dark_stone_wall","britannia_mod:sandstone_wall","britannia_mod:brick_wall",
            "britannia_mod:wooden_plank_floor",
            "britannia_mod:wooden_board_floor",
            // Interior floor, not the permanent perimeter: see the house_foundation tag.
            "britannia_mod:wooden_board_floor_foundation",
            "britannia_mod:walnut_floor",
            "britannia_mod:stone_floor",
            "britannia_mod:stone_floor_polished",
            "britannia_mod:tile_roof_base",
            "britannia_mod:thatch_roof_base",
            "britannia_mod:cedar_roof_base",
            "britannia_mod:slate_roof_base",
            "minecraft:stone",
            "minecraft:cobblestone",
            "minecraft:stone_bricks",
            "minecraft:sandstone",
            "minecraft:smooth_sandstone",
            "minecraft:oak_planks",
            "minecraft:spruce_planks",
            "minecraft:birch_planks",
            "minecraft:jungle_planks",
            "minecraft:acacia_planks",
            "minecraft:dark_oak_planks",
            "minecraft:mangrove_planks",
            "minecraft:cherry_planks",
            "minecraft:bamboo_planks",
            "minecraft:crimson_planks",
            "minecraft:warped_planks");

    private static final Set<String> ADAPTIVE_FLATS = Set.of(
            "britannia_mod:tile_roof_flat",
            "britannia_mod:cedar_roof_flat",
            "britannia_mod:thatch_roof_flat",
            "britannia_mod:slate_roof_flat",
            "britannia_mod:sandstone_roof",
            "britannia_mod:limestone_roof",
            "britannia_mod:slate_roof_1_flat",
            "britannia_mod:slate_roof_2_flat");

    private static final Set<String> STRAIGHT_SLOPES = Set.of(
            "britannia_mod:cedar_roof",
            "britannia_mod:thatch_roof",
            "britannia_mod:tile_roof",
            "britannia_mod:slate_roof");

    private ApplianceRoofAdapter() {}

    /** True only for a supported, dry state with its expected (and complete) payload owner. */
    public static boolean supports(BlockState state, @Nullable BlockEntity entity) {
        if (!supportedState(state)) return false;
        if (isAdaptive(state)) {
            if (!(entity instanceof AdaptiveRoofBlockEntity roof)
                    || !entity.getBlockState().equals(state)
                    || !entity.getType().isValid(state)) return false;
            try {
                return validPayload(state, capture(roof));
            } catch (IllegalArgumentException malformedTexture) {
                return false;
            }
        }
        return entity == null && !state.hasBlockEntity();
    }

    /**
     * Captures only the recognized normalized roof texture. An empty result means no decoration;
     * it is not a generic snapshot of an unknown block entity.
     */
    public static CompoundTag capture(@Nullable BlockEntity entity) {
        CompoundTag payload = new CompoundTag();
        if (entity == null) return payload;
        if (!(entity instanceof AdaptiveRoofBlockEntity roof)) {
            throw new IllegalArgumentException("Unsupported appliance penetration block entity");
        }
        ResourceLocation texture = roof.getBottomTexture();
        if (texture != null) {
            if (AIR_TEXTURE.equals(texture) || texture.toString().length() > 256) {
                throw new IllegalArgumentException("Invalid adaptive roof bottom texture");
            }
            payload.putString(BOTTOM_TEXTURE, texture.toString());
        }
        return payload;
    }

    /** Validate recorded originals before beginning any transaction that will restore them. */
    public static boolean validPayload(BlockState original, CompoundTag payload) {
        if (payload == null) return false;
        if (original.isAir()) return payload.isEmpty() && original.getFluidState().isEmpty();
        if (!supportedState(original)) return false;
        if (!isAdaptive(original)) return payload.isEmpty();
        return validRoofPayload(original.getValue(TopOnlySlabBlock.SUPPORTS_LANTERN), payload);
    }

    /**
     * Restore an authorized, installation-owned cell without drops. A false result is an incomplete
     * restoration, never permission for the caller to issue a clean teardown refund.
     */
    public static boolean restore(
            ServerLevel level, BlockPos pos, BlockState original, CompoundTag payload) {
        if (!level.isInWorldBounds(pos)
                || !level.getWorldBorder().isWithinBounds(pos)
                || level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4) == null
                || !validPayload(original, payload)) return false;

        boolean set = level.setBlock(pos, original, RESTORE_FLAGS);
        if (!set && !level.getBlockState(pos).equals(original)) return false;

        BlockEntity restored = level.getBlockEntity(pos);
        if (isAdaptive(original)) {
            if (!(restored instanceof AdaptiveRoofBlockEntity roof)) return false;
            ResourceLocation texture = payload.contains(BOTTOM_TEXTURE, Tag.TAG_STRING)
                    ? ResourceLocation.tryParse(payload.getString(BOTTOM_TEXTURE)) : null;
            roof.setBottomTexture(texture);
            roof.setChanged();
            // The saved state is authoritative, including variation/type/support. A setter or
            // neighbor callback that changed it makes this restoration fail verification.
            return level.getBlockState(pos).equals(original)
                    && supports(original, level.getBlockEntity(pos))
                    && capture(level.getBlockEntity(pos)).equals(payload);
        }
        return restored == null && level.getBlockState(pos).equals(original);
    }

    /** Only the approved dry straight bottom-half roof states have slope collars. */
    public static boolean isSlope(BlockState state) {
        return isSlopeState(id(state), state);
    }

    private static boolean isSlopeState(String id, BlockState state) {
        return STRAIGHT_SLOPES.contains(id)
                && dry(state)
                && state.hasProperty(StairBlock.FACING)
                && state.hasProperty(StairBlock.HALF)
                && state.hasProperty(StairBlock.SHAPE)
                && state.getValue(StairBlock.HALF) == Half.BOTTOM
                && state.getValue(StairBlock.SHAPE) == StairsShape.STRAIGHT;
    }

    /** Facing of the original roof slope, independent of the appliance's own facing. */
    public static Direction roofFacing(BlockState state) {
        return isSlope(state) ? state.getValue(StairBlock.FACING) : Direction.NORTH;
    }

    static boolean supportedState(BlockState state) {
        return supportedState(id(state), state, state.is(ModTags.Blocks.HOUSE_FOUNDATION));
    }

    /** Narrow policy seam: tests can supply a real state's registered-name context without
     * registering fake production IDs into the global Minecraft registry. */
    static boolean supportedState(String id, BlockState state, boolean protectedFoundation) {
        if (!dry(state) || protectedFoundation) return false;
        if (FULL_FLOORS.contains(id)) return !state.hasBlockEntity();
        if ("britannia_mod:wooden_plank_floor_slab".equals(id)) {
            return !state.hasBlockEntity();
        }
        if (ADAPTIVE_FLATS.contains(id)) {
            return state.hasProperty(SlabBlock.TYPE)
                    && state.getValue(SlabBlock.TYPE) == SlabType.TOP
                    && state.hasProperty(TopOnlySlabBlock.SUPPORTS_LANTERN);
        }
        return isSlopeState(id, state) && !state.hasBlockEntity();
    }

    private static boolean isAdaptive(BlockState state) {
        return ADAPTIVE_FLATS.contains(id(state));
    }

    private static boolean dry(BlockState state) {
        return state.getFluidState().isEmpty()
                && (!state.hasProperty(BlockStateProperties.WATERLOGGED)
                        || !state.getValue(BlockStateProperties.WATERLOGGED));
    }

    private static String id(BlockState state) {
        return BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
    }

    /** Package seam for strict journal-payload tests without a live registered mod world. */
    static boolean validRoofPayload(boolean supportsLantern, CompoundTag payload) {
        if (payload == null || payload.getAllKeys().stream().anyMatch(key -> !BOTTOM_TEXTURE.equals(key))) {
            return false;
        }
        boolean present = payload.contains(BOTTOM_TEXTURE);
        if (!present) return !supportsLantern;
        if (!payload.contains(BOTTOM_TEXTURE, Tag.TAG_STRING) || !supportsLantern) return false;
        String serialized = payload.getString(BOTTOM_TEXTURE);
        ResourceLocation texture = !serialized.isEmpty() && serialized.length() <= 256
                ? ResourceLocation.tryParse(serialized) : null;
        return texture != null && !texture.getPath().isEmpty() && !AIR_TEXTURE.equals(texture);
    }
}
