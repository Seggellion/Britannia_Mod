package com.seggellion.britannia_mod.palm;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.concurrent.ConcurrentHashMap;

/** The adult Royal's visible courses and selection outline share a stem profile. */
final class RoyalShaftBlock extends PalmVisualBlock {
    private static final int MIN_BARK_COURSES = 7;
    private static final int MAX_BARK_COURSES = 8;
    // Normalized height, radius. Both grey profiles meet the same green lower rim.
    private static final double[] BARK = {
            0, .385, .045, .351, .12, .310, .29, .305, .46, .323,
            .60, .325, .73, .310, .86, .291, 1, .278
    };
    private static final double[] SWOLLEN_BARK = {
            0, .402, .045, .365, .12, .315, .29, .321, .46, .345,
            .60, .348, .73, .323, .86, .294, 1, .278
    };
    private static final double[] GREEN = {0, .278, .12, .309, .28, .302, .64, .254, .88, .239, 1, .238};
    private static final ConcurrentHashMap<Section, VoxelShape> OUTLINES = new ConcurrentHashMap<>();
    private final VoxelShape original;

    record Section(int barkCourses, int course, boolean swollen) {
        String asset() {
            return course == barkCourses ? "green" : barkCourses + "_" + (swollen ? "swollen_" : "regular_") + course;
        }

        double radius(double localHeight) {
            return course == barkCourses ? sample(GREEN, localHeight)
                    : sample(swollen ? SWOLLEN_BARK : BARK, (course + localHeight) / barkCourses);
        }
    }

    RoyalShaftBlock(String name, VoxelShape original, boolean base, Properties properties) {
        super(name, original, base, properties.dynamicShape());
        this.original = original;
    }

    static Section section(BlockGetter level, BlockPos pos, BlockState state) {
        var parts = PalmBlocks.ROYAL;
        var base = parts.base().get();
        var stem = parts.stem().get();
        var facing = state.getValue(FACING);
        int course = 0;
        for (; course <= MAX_BARK_COURSES; course++) {
            var below = level.getBlockState(pos.below(course));
            if (below.is(base) && below.getValue(FACING) == facing && below.getValue(FORM) == PalmGeometry.ADULT) break;
            if (!below.is(stem) || below.getValue(FACING) != facing || (course > 0 && below.getValue(FORM) == 5)) return null;
        }
        if (course > MAX_BARK_COURSES) return null;
        var root = pos.below(course);
        var lower = level.getBlockState(root.above());
        boolean swollen = lower.is(stem) && lower.getValue(FORM) == 2;
        for (int depth = Math.max(course, 1); depth <= MAX_BARK_COURSES; depth++) {
            var above = level.getBlockState(root.above(depth));
            if (!above.is(stem) || above.getValue(FACING) != facing) return null;
            if (above.getValue(FORM) == 5) {
                if (depth < MIN_BARK_COURSES) return null;
                return course == depth ? new Section(0, 0, false) : new Section(depth, course, swollen);
            }
        }
        return null;
    }

    private static VoxelShape createOutline(Section section) {
        VoxelShape shape = Shapes.empty();
        for (int band = 0; band < 8; band++) {
            double low = band / 8.0;
            double high = (band + 1) / 8.0;
            double radius = section.radius((low + high) / 2);
            VoxelShape slice = Shapes.empty();
            // Six symmetric strips follow the round shaft at a sub-pixel visual scale.
            for (int strip = 1; strip <= 6; strip++) {
                double z = Math.rint(256 * radius * strip / 6) / 256;
                // Bias toward the outer strip edge to reduce oblique overhang.
                double middle = radius * (strip - .25) / 6;
                double x = Math.rint(256 * Math.sqrt(radius * radius - middle * middle)) / 256;
                slice = Shapes.joinUnoptimized(slice, Shapes.box(.5-x, low, .5-z, .5+x, high, .5+z), BooleanOp.OR);
                slice = Shapes.joinUnoptimized(slice, Shapes.box(.5-z, low, .5-x, .5+z, high, .5+x), BooleanOp.OR);
            }
            shape = Shapes.joinUnoptimized(shape, slice, BooleanOp.OR);
        }
        return shape;
    }

    private static double sample(double[] points, double t) {
        for (int i = 2; i < points.length; i += 2) {
            if (t > points[i]) continue;
            double fraction = (t - points[i - 2]) / (points[i] - points[i - 2]);
            double eased = fraction * fraction * (3 - 2 * fraction);
            return points[i - 1] + (points[i + 1] - points[i - 1]) * eased;
        }
        return points[points.length - 1];
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        var section = section(level, pos, state);
        return section == null ? original : OUTLINES.computeIfAbsent(section, RoyalShaftBlock::createOutline);
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return original;
    }
}
