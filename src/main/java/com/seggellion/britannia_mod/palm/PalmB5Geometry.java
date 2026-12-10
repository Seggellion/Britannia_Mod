package com.seggellion.britannia_mod.palm;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Map;

final class PalmB5Geometry {
    private static final int CROWNSHAFT = 5;

    private PalmB5Geometry() {}

    static int minimumCourses(PalmSpecies species) {
        return switch (species) {
            case MONTGOMERY, KING_ALEXANDER -> 5;
            case ROYAL -> 6;
            case ADONIDIA -> 2;
            case SOLITAIRE -> 4;
            default -> throw new IllegalArgumentException("No crownshaft profile for " + species);
        };
    }

    static PalmGeometry.Shape shape(PalmSpecies species, PalmGeometry.Shape base, RandomSource random) {
        return new PalmGeometry.Shape(base.facing(), minimumCourses(species) + random.nextInt(2), 2 + random.nextInt(2),
                false, base.material(), 0, 0, 0);
    }

    static void plan(Map<BlockPos, BlockState> cells, PalmSpecies species, BlockPos root,
                     PalmGeometry.Shape shape, int form, PalmBlocks.Parts parts) {
        var facing = shape.facing();
        var stem = parts.stem().get();
        var leaf = parts.leaf().get();
        int wood = courses(species, shape, form);
        for (int y = 1; y <= wood; y++) {
            int section = (y + shape.material()) % 2;
            if (species == PalmSpecies.ROYAL && wood >= 4 && y <= 3 && shape.material() == 1) {
                section = y + 1;
            }
            cells.put(root.above(y), stem.form(facing, section));
        }

        var crown = crown(species, root, shape, form);
        if (form >= 3) cells.put(crown.below(), stem.form(facing, CROWNSHAFT));
        int center = switch (form) {
            case 2 -> 0;
            case 3 -> 1;
            default -> 2;
        };
        cells.put(crown, leaf.form(facing, center));
        if (form >= 4) {
            for (var side : Direction.Plane.HORIZONTAL) {
                boolean full = form == PalmGeometry.ADULT
                        && (shape.spread() == 3 || side.getAxis() == facing.getAxis());
                cells.put(crown.relative(side), leaf.form(side, full ? 3 : 4));
            }
        }
    }

    static void addIntermediate(Map<BlockPos, BlockState> cells, PalmSpecies species, BlockPos root,
                                PalmGeometry.Shape shape, int form) {
        var parts = PalmBlocks.parts(species);
        var facing = shape.facing();
        if (form == 2) {
            cells.put(root, parts.base().get().form(facing, 1));
            return;
        }
        var side = form == 3 ? facing : facing.getClockWise();
        cells.put(crown(species, root, shape, form).relative(side), parts.leaf().get().form(side, 3));
    }

    private static BlockPos crown(PalmSpecies species, BlockPos root, PalmGeometry.Shape shape, int form) {
        return root.above(courses(species, shape, form) + (form == 2 ? 1 : 2));
    }

    private static int courses(PalmSpecies species, PalmGeometry.Shape shape, int form) {
        return switch (form) {
            case 2 -> 0;
            case 3 -> species == PalmSpecies.ROYAL ? 2 : species == PalmSpecies.ADONIDIA ? 0 : 1;
            case 4 -> Math.max(1, shape.height() - 2);
            default -> shape.height();
        };
    }
}
