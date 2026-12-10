package com.seggellion.britannia_mod.palm;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

final class PalmB6Geometry {
    private PalmB6Geometry() {}

    static PalmGeometry.Shape shape(PalmSpecies species, PalmGeometry.Shape base, RandomSource random) {
        int minimum = switch (species) {
            case FOXTAIL, FISHTAIL -> 4;
            case QUEEN -> 6;
            case QUEEN_SAGO -> 1;
            default -> throw new IllegalArgumentException("No B6 geometry for " + species);
        };
        return new PalmGeometry.Shape(base.facing(), minimum + random.nextInt(2), 2 + random.nextInt(2),
                false, base.material(), 0, 0, species == PalmSpecies.FISHTAIL ? 2 + random.nextInt(3) : 0);
    }

    static void plan(Map<BlockPos, BlockState> cells, PalmSpecies species, BlockPos root,
                     PalmGeometry.Shape shape, int form, PalmBlocks.Parts parts) {
        var stem = parts.stem().get();
        var leaf = parts.leaf().get();
        var facing = shape.facing();
        var axes = axes(species, root, shape, form);
        boolean hasShaft = species == PalmSpecies.FOXTAIL && form >= 3;

        for (var axis : axes) {
            if (!axis.base.equals(root)) cells.put(axis.base, stem.form(axis.facing, 5));
            for (int y = 1; y <= axis.wood; y++) {
                int course = (y + shape.material()) % 2;
                if (form == 3 && (species == PalmSpecies.FOXTAIL || species == PalmSpecies.FISHTAIL)) course = 2;
                if (species == PalmSpecies.QUEEN_SAGO && y == axis.wood) course = 3;
                cells.put(axis.base.above(y), stem.form(axis.facing, course));
            }
            if (hasShaft) cells.put(axis.base.above(axis.wood + 1), stem.form(axis.facing, 5));
            int core = form == 2 ? 0 : form == 3 || axis.wood == 0 && !axis.base.equals(root) ? 1 : 2;
            cells.put(crown(axis, hasShaft), leaf.form(axis.facing, core));
        }
        if (form < 4) return;

        // Stems and growing points take precedence over optional foliage in a crowded clump.
        for (var axis : axes) {
            var crown = crown(axis, hasShaft);
            if (species == PalmSpecies.FISHTAIL && !axis.base.equals(root)) {
                if (axis.wood > 0) {
                    cells.putIfAbsent(crown.relative(axis.facing), leaf.form(axis.facing, 4));
                    cells.putIfAbsent(crown.relative(axis.facing.getClockWise()), leaf.form(axis.facing.getClockWise(), 4));
                }
            } else {
                for (var side : Direction.Plane.HORIZONTAL) {
                    boolean wide = form == PalmGeometry.ADULT && (shape.spread() == 3 || side.getAxis() == facing.getAxis());
                    cells.putIfAbsent(crown.relative(side), leaf.form(side, wide ? 3 : 4));
                }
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
        boolean shaft = species == PalmSpecies.FOXTAIL;
        var crown = crown(axes(species, root, shape, form).getFirst(), shaft);
        var side = facing.getCounterClockWise();
        var leaf = parts.leaf().get();
        var accent = crown.relative(side);
        if (form == 3) cells.putIfAbsent(accent, leaf.form(side, 5));
        else if (leaf.form(side, 4).equals(cells.get(accent))) cells.put(accent, leaf.form(side, 3));
    }

    private static BlockPos crown(Axis axis, boolean shaft) {
        return axis.base.above(axis.wood + (shaft ? 2 : 1));
    }

    private static List<Axis> axes(PalmSpecies species, BlockPos root, PalmGeometry.Shape shape, int form) {
        int wood = switch (form) {
            case 2 -> 0;
            case 3 -> species == PalmSpecies.QUEEN_SAGO ? 0 : species == PalmSpecies.QUEEN ? 2 : 1;
            case 4 -> species == PalmSpecies.QUEEN_SAGO ? shape.height() - 1 : Math.max(1, shape.height() - 2);
            default -> shape.height();
        };
        var facing = shape.facing();
        var primary = new Axis(root, facing, wood);
        if (species != PalmSpecies.FISHTAIL || form < 3) return List.of(primary);

        var result = new ArrayList<Axis>();
        result.add(primary);
        var flank = shape.material() == 0 ? facing.getClockWise() : facing.getCounterClockWise();
        result.add(new Axis(root.relative(flank), flank, Math.max(0, wood - 2)));
        if (form >= 4 && shape.fanHabit() >= 3) {
            result.add(new Axis(root.relative(facing.getOpposite()), facing.getOpposite(), Math.max(0, wood - 3)));
        }
        if (form == PalmGeometry.ADULT && shape.fanHabit() == 4) {
            result.add(new Axis(root.relative(flank.getOpposite()), flank.getOpposite(), 1));
        }
        return result;
    }

    private record Axis(BlockPos base, Direction facing, int wood) {}
}
