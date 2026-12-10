package com.seggellion.britannia_mod.palm;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Uses the same cane centerline for the outline and collision as the client mesh. */
final class ArecaStemBlock extends PalmVisualBlock {
    private static final double RADIUS = 2.5 / 16;
    private static final int SLICES = 4;
    private static final Map<ArecaClumpLayout.Lean, VoxelShape> SHAPES = new ConcurrentHashMap<>();

    ArecaStemBlock(Properties properties) {
        super("Areca Palm Stem", box(5.5, 0, 5.5, 10.5, 16, 10.5), false, properties.dynamicShape());
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        var cane = ArecaClumpLayout.fromStem(level, pos, state.getValue(FACING));
        if (cane == null || !cane.satellite()) return super.getShape(state, level, pos, context);
        return SHAPES.computeIfAbsent(cane.leanAt(pos), ArecaStemBlock::bentOutline);
    }

    private static VoxelShape bentOutline(ArecaClumpLayout.Lean lean) {
        var shape = Shapes.empty();
        for (int slice = 0; slice < SLICES; slice++) {
            double bottom = (double) slice / SLICES;
            double top = (double) (slice + 1) / SLICES;
            double offset = lean.offset((bottom + top) / 2);
            double x = .5 + offset * lean.outward().getStepX();
            double z = .5 + offset * lean.outward().getStepZ();
            shape = Shapes.or(shape, Shapes.box(x - RADIUS, bottom, z - RADIUS, x + RADIUS, top, z + RADIUS));
        }
        return shape;
    }
}
