package com.seggellion.britannia_mod.palm;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** The visible adult courses and the outline follow the same radial profile. */
final class BismarckiaShaftBlock extends PalmVisualBlock {
    private final VoxelShape original;

    // Atlas course followed by pairs of local height and radius. Adjacent meshes share their end rings.
    enum Course {
        FOOT(0, 0, .424, .14, .409, .42, .380, .73, .362, 1, .356),
        LOWER(1, 0, .356, .46, .354, 1, .355),
        THIRD(2, 0, .355, 1, .355),
        FOURTH(3, 0, .355, 1, .355),
        FIFTH(4, 0, .355, 1, .355),
        SIXTH(5, 0, .355, 1, .355),
        SEVENTH(6, 0, .355, 1, .355),
        EIGHTH(7, 0, .355, 1, .355),
        NINTH(8, 0, .355, 1, .355);

        private final VoxelShape outline;

        private static final class Straight {
            static final VoxelShape OUTLINE = disc(.355, 0, 1);
        }

        Course(int atlasCourse, double... profile) {
            outline = atlasCourse < 2 ? selection(profile) : Straight.OUTLINE;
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
            for (int i = 1; i <= 12; i++) {
                double z = radius * i / 12;
                double sample = radius * (i - .5) / 12;
                // Intersect the horizontal strip with the actual facet of the 16-sided mesh.
                double sector = Math.floor(Math.asin(sample / radius) * 8 / Math.PI);
                double normal = (sector + .5) * Math.PI / 8;
                double x = (radius * Math.cos(Math.PI / 16) - sample * Math.sin(normal)) / Math.cos(normal);
                result = Shapes.joinUnoptimized(result, Shapes.box(.5 - x, bottom, .5 - z, .5 + x, top, .5 + z), BooleanOp.OR);
                result = Shapes.joinUnoptimized(result, Shapes.box(.5 - z, bottom, .5 - x, .5 + z, top, .5 + x), BooleanOp.OR);
            }
            return result;
        }
    }

    BismarckiaShaftBlock(String name, VoxelShape original, boolean base, Properties properties) {
        super(name, original, base, properties.dynamicShape());
        this.original = original;
    }

    static Course course(BlockGetter level, BlockPos pos, BlockState state) {
        var parts = PalmBlocks.BISMARCKIA;
        var facing = state.getValue(FACING);
        for (var course : Course.values()) {
            var below = level.getBlockState(pos.below(course.ordinal()));
            if (!below.is(parts.base().get()) && !below.is(parts.stem().get())) return null;
            if (below.getValue(FACING) != facing) return null;
            if (below.is(parts.base().get())) {
                return below.getValue(FORM) == PalmGeometry.ADULT ? course : null;
            }
            if (below.getValue(FORM) > 1) return null;
        }
        return null;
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
