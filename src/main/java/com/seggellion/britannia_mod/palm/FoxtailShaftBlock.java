package com.seggellion.britannia_mod.palm;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** The visible adult courses and the outline follow the same radial profile. */
final class FoxtailShaftBlock extends PalmVisualBlock {
    private final VoxelShape original;

    // Atlas course followed by pairs of local height and radius. Adjacent meshes share their end rings.
    enum Course {
        FOOT(0, 0, .240, .12, .226, .36, .208, .68, .193, 1, .181),
        LOWER(1, 0, .181, .50, .177, 1, .181),
        WAIST(2, 0, .181, .55, .189, 1, .191),
        SWELL(3, 0, .191, .44, .194, 1, .187),
        UPPER(4, 0, .187, .53, .178, 1, .171),
        LONG_MIDDLE(4, 0, .187, .50, .187, 1, .184),
        LONG_UPPER(5, 0, .184, .55, .178, 1, .171),
        CROWNSHAFT(0, 0, .171, .10, .166, .56, .149, .86, .146, 1, .154);

        private final VoxelShape outline;

        Course(int atlasCourse, double... profile) {
            outline = selection(profile);
        }

        private static VoxelShape selection(double[] profile) {
            // Keep the exact strip union without re-boxing every partial shape during chunk lighting.
            VoxelShape result = Shapes.empty();
            for (int i = 0; i < profile.length - 2; i += 2) {
                double bottom = profile[i];
                double top = profile[i + 2];
                int bands = Math.max(1, (int) Math.ceil((top - bottom) * 10));
                for (int band = 0; band < bands; band++) {
                    double start = bottom + (top - bottom) * band / bands;
                    double end = bottom + (top - bottom) * (band + 1) / bands;
                    double radius = profile[i + 1] + (profile[i + 3] - profile[i + 1]) * (band + .5) / bands;
                    result = Shapes.joinUnoptimized(result, disc(radius, start, end), BooleanOp.OR);
                }
            }
            return result;
        }

        // Overlapping strips approximate the 16-sided disc with eightfold symmetry.
        private static VoxelShape disc(double radius, double bottom, double top) {
            // Keep the exact strip union without re-boxing every partial shape during chunk lighting.
            VoxelShape result = Shapes.empty();
            for (int i = 1; i <= 8; i++) {
                double z = radius * i / 8;
                double sample = radius * (i - .5) / 8;
                double x = Math.sqrt(radius * radius - sample * sample);
                result = Shapes.joinUnoptimized(result, Shapes.box(.5 - x, bottom, .5 - z, .5 + x, top, .5 + z), BooleanOp.OR);
                result = Shapes.joinUnoptimized(result, Shapes.box(.5 - z, bottom, .5 - x, .5 + z, top, .5 + x), BooleanOp.OR);
            }
            return result;
        }
    }

    FoxtailShaftBlock(String name, VoxelShape original, boolean base, Properties properties) {
        super(name, original, base, properties.dynamicShape());
        this.original = original;
    }

    static Course course(BlockGetter level, BlockPos pos, BlockState state) {
        var base = PalmBlocks.FOXTAIL.base().get();
        if (state.is(base)) return state.getValue(FORM) == PalmGeometry.ADULT ? Course.FOOT : null;

        var stem = PalmBlocks.FOXTAIL.stem().get();
        var facing = state.getValue(FACING);
        int depth = 1;
        for (; depth <= 6; depth++) {
            var below = level.getBlockState(pos.below(depth));
            if (below.is(base) && below.getValue(FACING) == facing && below.getValue(FORM) == PalmGeometry.ADULT) break;
            if (!below.is(stem) || below.getValue(FACING) != facing || below.getValue(FORM) > 1) return null;
        }
        if (depth > 6) return null;
        if (state.getValue(FORM) == 5) return depth >= 5 ? Course.CROWNSHAFT : null;
        if (state.getValue(FORM) > 1) return null;
        return switch (depth) {
            case 1 -> Course.LOWER;
            case 2 -> Course.WAIST;
            case 3 -> Course.SWELL;
            case 4 -> {
                var above = level.getBlockState(pos.above());
                yield above.is(stem) && above.getValue(FACING) == facing && above.getValue(FORM) == 5
                        ? Course.UPPER : Course.LONG_MIDDLE;
            }
            case 5 -> Course.LONG_UPPER;
            default -> null;
        };
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        var course = course(level, pos, state);
        return course == null ? original : course.outline;
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return original;
    }
}
