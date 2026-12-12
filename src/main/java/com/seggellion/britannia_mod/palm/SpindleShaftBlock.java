package com.seggellion.britannia_mod.palm;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Adult selection follows the same continuous profile used to generate the visible courses. */
final class SpindleShaftBlock extends PalmVisualBlock {
    private static final int MIN_BARK_COURSES = 5;
    private static final int MAX_BARK_COURSES = 7;
    private static final double[] BARK = {
            0, .225, .05, .214, .15, .172, .25, .189, .43, .238,
            .55, .240, .69, .214, .83, .172, 1, .144
    };
    private static final double[] GREEN = {0, .144, .23, .139, .72, .112, 1, .137};
    private static final VoxelShape[][] OUTLINES = createOutlines();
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

    private static VoxelShape[][] createOutlines() {
        var bank = new VoxelShape[MAX_BARK_COURSES + 1][];
        for (int count = MIN_BARK_COURSES; count <= MAX_BARK_COURSES; count++) {
            bank[count] = new VoxelShape[count + 1];
            for (int course = 0; course <= count; course++) {
                VoxelShape shape = Shapes.empty();
                for (int band = 0; band < 12; band++) {
                    double low = band / 12.0;
                    double high = (band + 1) / 12.0;
                    double t = (low + high) / 2;
                    double radius = course == count ? sample(GREEN, t) : sample(BARK, (course + t) / count);
                    for (int strip = 1; strip <= 6; strip++) {
                        double z = radius * strip / 6;
                        double middle = radius * (strip - .5) / 6;
                        double x = Math.sqrt(radius * radius - middle * middle);
                        shape = Shapes.or(shape, Shapes.box(.5-x, low, .5-z, .5+x, high, .5+z),
                                Shapes.box(.5-z, low, .5-x, .5+z, high, .5+x));
                    }
                }
                bank[count][course] = shape.optimize();
            }
        }
        return bank;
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
        return section == null ? original : OUTLINES[section.barkCourses()][section.course()];
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return original;
    }
}
