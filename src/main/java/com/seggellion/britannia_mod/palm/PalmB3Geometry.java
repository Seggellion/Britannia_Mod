package com.seggellion.britannia_mod.palm;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Map;

/** Solitary fans use one wood course per block and visible, independently claimed crown sections. */
final class PalmB3Geometry {
    private PalmB3Geometry() {}

    static PalmGeometry.Shape shape(PalmSpecies species, PalmGeometry.Shape base, RandomSource random) {
        int start = switch (species) {
            case FLORIDA_THATCH, WINDMILL -> 4;
            case CHINESE_FAN -> 5;
            case SABAL -> 6;
            case MEXICAN_FAN, CALIFORNIA_FAN -> 7;
            default -> throw new IllegalArgumentException("No B3 shape for " + species);
        };
        int width = 2 + random.nextInt(2);
        int height = start + random.nextInt(start == 7 || species == PalmSpecies.FLORIDA_THATCH ? 2 : 3);
        return new PalmGeometry.Shape(base.facing(), height, width, false, base.material(), 0, 0, random.nextInt(2));
    }

    static void plan(Map<BlockPos, BlockState> cells, PalmSpecies species, BlockPos root,
                     PalmGeometry.Shape shape, int form, PalmBlocks.Parts parts) {
        var facing = shape.facing();
        var stem = parts.stem().get();
        var leaf = parts.leaf().get();
        int courses = courses(species, shape, form);
        for (int y = 1; y <= courses; y++) {
            int fromTop = courses - y;
            int section = switch (species) {
                case SABAL -> fromTop < (shape.fanHabit() == 0 ? 2 : 4) ? 2 : shape.material();
                case CALIFORNIA_FAN -> fromTop < 1 + shape.fanHabit() && form >= 4 ? 3 : shape.material();
                case MEXICAN_FAN -> fromTop == 0 && form >= 4 ? 4 : y == 1 ? 2 : shape.material();
                default -> fromTop == 0 ? 4 : shape.material();
            };
            cells.put(root.above(y), stem.form(facing, section));
        }
        var top = root.above(courses + 1);
        boolean draped = species == PalmSpecies.CHINESE_FAN && form == PalmGeometry.ADULT;
        int center = form == 2 ? 0 : form == 3 ? 1 : form == 4 ? 2 : shape.spread() == 3 ? 5 : 2;
        cells.put(top, fan(leaf, facing, center, draped));
        if (form >= 4) {
            cells.put(top.relative(facing), fan(leaf, facing, 3, draped));
            var side = facing.getClockWise();
            cells.put(top.relative(side), fan(leaf, side, 4, draped));
            if (form == PalmGeometry.ADULT) {
                var back = facing.getOpposite();
                var otherSide = side.getOpposite();
                cells.put(top.relative(back), fan(leaf, back, 3, draped));
                cells.put(top.relative(otherSide), fan(leaf, otherSide, shape.spread() == 3 ? 4 : 3, draped));
            }
        }
    }

    private static BlockState fan(PalmVisualBlock leaf, Direction facing, int section, boolean draped) {
        var state = leaf.form(facing, section);
        return draped && section != 5 ? state.setValue(ChineseFanLeafBlock.DRAPED, true) : state;
    }

    static void addIntermediate(Map<BlockPos, BlockState> cells, PalmSpecies species, BlockPos root,
                                PalmGeometry.Shape shape, int form) {
        var leaf = PalmBlocks.parts(species).leaf().get();
        var top = root.above(courses(species, shape, form) + 1);
        // Open another set of blades before the next structural transition.
        cells.put(top, leaf.form(shape.facing(), form == 4 ? 5 : form - 1));
    }

    private static int courses(PalmSpecies species, PalmGeometry.Shape shape, int form) {
        return switch (form) {
            case 2 -> 0;
            case 3 -> species == PalmSpecies.FLORIDA_THATCH || species == PalmSpecies.MEXICAN_FAN ? 2 : 1;
            case 4 -> Math.max(2, shape.height() - (species == PalmSpecies.MEXICAN_FAN ? 2 : 3));
            default -> shape.height();
        };
    }
}
