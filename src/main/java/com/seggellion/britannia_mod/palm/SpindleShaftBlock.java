package com.seggellion.britannia_mod.palm;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.concurrent.ConcurrentHashMap;

/** Adult selection follows the same continuous profile used to generate the visible courses. */
final class SpindleShaftBlock extends PalmVisualBlock {
    private static final int MIN_BARK_COURSES = 5;
    private static final int MAX_BARK_COURSES = 7;
    private static final double[] BARK = {
            0, .225, .05, .214, .15, .172, .25, .189, .43, .238,
            .55, .240, .69, .214, .83, .172, 1, .144
    };
    private static final double[] GREEN = {0, .144, .23, .139, .72, .112, 1, .137};
    private static final ConcurrentHashMap<Section, VoxelShape> OUTLINES = new ConcurrentHashMap<>();
    private final VoxelShape original;

    record Section(int barkCourses, int course) {
        String asset() {
            return course == barkCourses ? "green" : barkCourses + "_" + course;
        }
    }

    SpindleShaftBlock(String name, VoxelShape original, boolean base, Properties properties) {
        super(name, original, base, properties.dynamicShape());
        this.original = original;
    }

    static Section section(BlockGetter level, BlockPos pos, BlockState state) {
        var parts = PalmBlocks.SPINDLE;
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
        for (int depth = Math.max(course, 1); depth <= MAX_BARK_COURSES; depth++) {
            var above = level.getBlockState(root.above(depth));
            if (!above.is(stem) || above.getValue(FACING) != facing) return null;
            if (above.getValue(FORM) == 5) {
                return depth >= MIN_BARK_COURSES ? new Section(depth, course) : null;
            }
        }
        return null;
    }

    private static VoxelShape createOutline(Section section) {
        VoxelShape shape = Shapes.empty();
        for (int band = 0; band < 8; band++) {
            double low = band / 8.0;
            double high = (band + 1) / 8.0;
            double t = (low + high) / 2;
            double radius = section.course() == section.barkCourses() ? sample(GREEN, t)
                    : sample(BARK, (section.course() + t) / section.barkCourses());
            VoxelShape slice = Shapes.empty();
            for (int strip = 1; strip <= 4; strip++) {
                double z = Math.rint(256 * radius * strip / 4) / 256;
                double middle = radius * (strip - .5) / 4;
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
        return section == null ? original : OUTLINES.computeIfAbsent(section, SpindleShaftBlock::createOutline);
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return original;
    }
}
