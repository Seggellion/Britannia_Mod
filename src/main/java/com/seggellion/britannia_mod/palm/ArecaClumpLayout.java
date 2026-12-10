package com.seggellion.britannia_mod.palm;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;

import static com.seggellion.britannia_mod.palm.PalmVisualBlock.FACING;
import static com.seggellion.britannia_mod.palm.PalmVisualBlock.FORM;

/** Locates a growing point using the existing Areca claims. */
final class ArecaClumpLayout {
    private static final int MAX_COURSES = 6;
    private static final int SATELLITE_SPACING = 2;
    private static final int SHAFT = 5;

    private ArecaClumpLayout() {}

    record Cane(BlockPos foot, Direction facing, int height, boolean satellite, int growthForm) {
        Lean leanAt(BlockPos stem) {
            int course = stem.getY() - foot.getY();
            return new Lean(facing, course, height);
        }
    }

    record Lean(Direction outward, int course, int height) {
        double offset(double y) {
            return -0.80 + 0.46 * Math.pow((course + y) / height, 1.20);
        }
    }

    @Nullable
    static Cane fromStem(BlockGetter level, BlockPos pos, Direction facing) {
        var crown = pos;
        for (int i = 0; i < MAX_COURSES && isStem(level.getBlockState(crown), facing); i++) {
            crown = crown.above();
        }
        var state = level.getBlockState(crown);
        return isCenter(state) && state.getValue(FACING) == facing ? atCrown(level, crown, facing) : null;
    }

    @Nullable
    static Cane atCrown(BlockGetter level, BlockPos crown, Direction facing) {
        var parts = PalmBlocks.ARECA;
        var foot = crown.below();
        for (int i = 1; i < MAX_COURSES && isStem(level.getBlockState(foot.below()), facing); i++) {
            foot = foot.below();
        }
        var stem = level.getBlockState(foot);
        if (!isStem(stem, facing)) return null;

        var base = level.getBlockState(foot.below());
        if (base.is(parts.base().get()) && base.getValue(FACING) == facing && base.getValue(FORM) >= 3) {
            return new Cane(foot.below(), facing, crown.getY() - foot.getY() + 1, false, base.getValue(FORM));
        }
        if (stem.getValue(FORM) != SHAFT) return null;
        var root = foot.relative(facing.getOpposite(), SATELLITE_SPACING);
        if (level instanceof Level world && !world.hasChunkAt(root)) return null;
        base = level.getBlockState(root);
        return base.is(parts.base().get()) && base.getValue(FORM) >= 3
                ? new Cane(foot, facing, crown.getY() - foot.getY(), true, base.getValue(FORM))
                : null;
    }

    static boolean isCenter(BlockState state) {
        return state.is(PalmBlocks.ARECA.leaf().get()) && state.getValue(FORM) <= 2;
    }

    private static boolean isStem(BlockState state, Direction facing) {
        return state.is(PalmBlocks.ARECA.stem().get()) && state.getValue(FACING) == facing;
    }
}
