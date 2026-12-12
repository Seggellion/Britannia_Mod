package com.seggellion.britannia_mod.palm;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Aligns the adult outline to the stipe while retaining the original walking collision. */
final class QueenSagoStemBlock extends PalmVisualBlock {
    private static final double SHAFT_HALF_WIDTH = .180;
    private static final VoxelShape ORIGINAL = band(.2875, 0, 1);
    private static final VoxelShape SHAFT = band(SHAFT_HALF_WIDTH, 0, 1);
    private static final VoxelShape COLLAR = Shapes.or(
            band(SHAFT_HALF_WIDTH, 0, .55),
            band(.198, .55, .70),
            band(.222, .70, .85),
            band(.241, .85, 1));

    QueenSagoStemBlock(String name, Properties properties) {
        super(name, ORIGINAL, false, properties.dynamicShape());
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        var facing = state.getValue(FACING);
        var below = level.getBlockState(pos.below());
        int form = state.getValue(FORM);
        if (form == 3) {
            // Both mature heights use this collar state. The shorter juvenile can share it.
            return adultBase(below, facing)
                    || (middle(below, facing) && adultBase(level.getBlockState(pos.below(2)), facing))
                    ? COLLAR : ORIGINAL;
        }
        if (form <= 1 && adultBase(below, facing)) {
            var above = level.getBlockState(pos.above());
            if (above.is(this) && above.getValue(FACING) == facing && above.getValue(FORM) == 3) return SHAFT;
        }
        return ORIGINAL;
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return ORIGINAL;
    }

    private static VoxelShape band(double halfWidth, double bottom, double top) {
        return Shapes.box(.5 - halfWidth, bottom, .5 - halfWidth, .5 + halfWidth, top, .5 + halfWidth);
    }

    private boolean middle(BlockState state, Direction facing) {
        return state.is(this) && state.getValue(FACING) == facing && state.getValue(FORM) <= 1;
    }

    private static boolean adultBase(BlockState state, Direction facing) {
        return state.is(PalmBlocks.QUEEN_SAGO.base().get()) && state.getValue(FACING) == facing
                && state.getValue(FORM) == PalmGeometry.ADULT;
    }
}
