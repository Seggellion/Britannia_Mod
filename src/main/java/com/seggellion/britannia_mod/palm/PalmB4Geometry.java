package com.seggellion.britannia_mod.palm;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Map;

/** The main axis claims one woody block at each completed height. Offshoots are juvenile foliage. */
final class PalmB4Geometry {
    static final int SHORT_CROWN_STEM = 5;

    private PalmB4Geometry() {}

    static PalmGeometry.Shape shape(PalmSpecies species, PalmGeometry.Shape base, RandomSource random) {
        int minCourses = switch (species) {
            case CANARY_ISLAND_DATE, SYLVESTER_DATE, MEDJOOL -> 6;
            case ROEBELENII -> 2;
            case PINDO -> 4;
            default -> throw new IllegalArgumentException("No B4 shape for " + species);
        };
        int courses = minCourses + random.nextInt(2);
        int spread = 2 + random.nextInt(2);
        boolean curved = species == PalmSpecies.ROEBELENII && courses == 3 && random.nextBoolean();
        int habit = species == PalmSpecies.MEDJOOL ? 1 + random.nextInt(2) : random.nextInt(2);
        return new PalmGeometry.Shape(base.facing(), courses, spread, curved, base.material(), 0, 0, habit);
    }

    static void plan(Map<BlockPos, BlockState> cells, PalmSpecies species, BlockPos root,
                     PalmGeometry.Shape shape, int form, PalmBlocks.Parts parts) {
        var facing = shape.facing();
        var stem = parts.stem().get();
        var leaf = parts.leaf().get();
        int courses = courses(species, shape, form);
        boolean shortAdult = species == PalmSpecies.ROEBELENII && form == PalmGeometry.ADULT;
        for (int y = 1; y <= courses; y++) {
            int section = shortAdult && y == courses ? SHORT_CROWN_STEM
                    : shape.lean() && courses == 3 ? 1 + y
                    : y == courses && species != PalmSpecies.ROEBELENII ? 4 : (y + shape.material()) % 2;
            cells.put(root.above(y), stem.form(facing, section));
        }

        BlockPos crown = root.above(courses + 1);
        cells.put(crown, leaf.form(facing, form == 2 ? 0 : form == 3 ? 1 : shape.spread() == 3 ? 5 : 2));
        if (form >= 4) {
            for (Direction bearing : Direction.Plane.HORIZONTAL) {
                boolean full = form == PalmGeometry.ADULT && (bearing.getAxis() == facing.getAxis() || shape.spread() == 3);
                int section = full ? 3 : 4;
                cells.put(crown.relative(bearing), leaf.form(bearing, section));
            }
        }
        if (species == PalmSpecies.MEDJOOL) {
            if (form >= 3) addOffshoot(cells, root, facing, parts);
            if (form == PalmGeometry.ADULT && shape.fanHabit() == 2) {
                var side = shape.material() == 0 ? facing.getClockWise() : facing.getCounterClockWise();
                addOffshoot(cells, root, side, parts);
            }
        }
    }

    private static void addOffshoot(Map<BlockPos, BlockState> cells, BlockPos root, Direction side,
                                    PalmBlocks.Parts parts) {
        BlockPos base = root.relative(side);
        cells.put(base, parts.stem().get().form(side, 5));
        cells.put(base.above(), parts.leaf().get().form(side, 0));
    }

    static void addIntermediate(Map<BlockPos, BlockState> cells, PalmSpecies species, BlockPos root,
                                PalmGeometry.Shape shape, int form) {
        var leaf = PalmBlocks.parts(species).leaf().get();
        var crown = root.above(courses(species, shape, form) + 1);
        if (form == 2) {
            var facing = shape.facing();
            cells.put(root, PalmBlocks.parts(species).base().get().form(facing, 1));
        } else if (form == 3) {
            var facing = shape.facing();
            cells.put(crown.relative(facing), leaf.form(facing, 4));
        } else {
            var facing = shape.facing();
            cells.put(crown.relative(facing), leaf.form(facing, 3));
        }
    }

    private static int courses(PalmSpecies species, PalmGeometry.Shape shape, int form) {
        return switch (form) {
            case 2 -> 0;
            case 3 -> species == PalmSpecies.SYLVESTER_DATE || species == PalmSpecies.MEDJOOL ? 2 : 1;
            case 4 -> Math.max(1, shape.height() - (species == PalmSpecies.CANARY_ISLAND_DATE ? 3 : 2));
            default -> switch (species) {
                case ROEBELENII -> adultRoebeleniiCourses(shape);
                case PINDO -> shape.height() - 2;
                default -> shape.height();
            };
        };
    }

    static int adultRoebeleniiCourses(PalmGeometry.Shape shape) {
        return shape.height() - 1;
    }

    static boolean hasLegacyAdultCrown(PalmWorld.Planting tree) {
        if (tree.form != PalmGeometry.ADULT || (tree.species != PalmSpecies.ROEBELENII && tree.species != PalmSpecies.PINDO)) {
            return false;
        }
        var oldHub = tree.cells.get(tree.root.above(tree.shape.height() + 1));
        return oldHub != null && oldHub.is(PalmBlocks.parts(tree.species).leaf().get());
    }
}
