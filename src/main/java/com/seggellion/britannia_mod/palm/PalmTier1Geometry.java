package com.seggellion.britannia_mod.palm;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

final class PalmTier1Geometry {
    private static final int CROWNSHAFT = 5;
    private static final List<Direction> SIDES = List.of(Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST);

    private PalmTier1Geometry() {}

    static PalmGeometry.Shape shape(PalmSpecies species, PalmGeometry.Shape base, RandomSource random) {
        if (species.batch2()) return PalmB2Geometry.shape(species, base, random);
        if (species.batch3()) return PalmB3Geometry.shape(species, base, random);
        if (species.batch4()) return PalmB4Geometry.shape(species, base, random);
        if (species.batch5()) return PalmB5Geometry.shape(species, base, random);
        if (species.batch6()) return PalmB6Geometry.shape(species, base, random);
        int minHeight = switch (species) {
            case ARECA -> 5;
            case BISMARCKIA -> 8;
            case SPINDLE -> 7;
            default -> throw new IllegalArgumentException("No expansion geometry for " + species);
        };
        return new PalmGeometry.Shape(base.facing(), minHeight + random.nextInt(3), 2 + random.nextInt(2),
                false, base.material(), 0, 0, random.nextInt(2));
    }

    static void plan(Map<BlockPos, BlockState> cells, PalmSpecies species, BlockPos root, PalmGeometry.Shape shape, int form) {
        var parts = PalmBlocks.parts(species);
        cells.put(root, parts.base().get().form(shape.facing(), form));
        if (form < 2) return;
        if (species.batch2()) {
            PalmB2Geometry.plan(cells, species, root, shape, form, parts);
        } else if (species.batch3()) {
            PalmB3Geometry.plan(cells, species, root, shape, form, parts);
        } else if (species.batch4()) {
            PalmB4Geometry.plan(cells, species, root, shape, form, parts);
        } else if (species.batch5()) {
            PalmB5Geometry.plan(cells, species, root, shape, form, parts);
        } else if (species.batch6()) {
            PalmB6Geometry.plan(cells, species, root, shape, form, parts);
        } else if (species == PalmSpecies.ARECA) {
            clump(cells, parts, root, shape, form);
        } else {
            solitary(cells, parts, species, root, shape, form);
        }
    }

    private static void clump(Map<BlockPos, BlockState> cells, PalmBlocks.Parts parts, BlockPos root,
                              PalmGeometry.Shape shape, int form) {
        Direction axis = shape.facing();
        Direction side = shape.material() == 0 ? axis.getClockWise() : axis.getCounterClockWise();
        int mainWood = switch (form) {
            case 2 -> 0;
            case 3 -> 1;
            case 4 -> Math.max(2, shape.height() - 4);
            default -> shape.height() - 3;
        };
        List<Cane> canes = new ArrayList<>();
        canes.add(new Cane(root, axis, mainWood, true));
        if (form >= 3) canes.add(new Cane(root.relative(axis, 2), axis, Math.max(0, mainWood - 1), false));
        if (form >= 4) canes.add(new Cane(root.relative(side, 2), side, Math.max(0, mainWood - 2), false));
        if (form == PalmGeometry.ADULT && shape.fanHabit() == 1) {
            canes.add(new Cane(root.relative(axis.getOpposite(), 2), axis.getOpposite(), 1, false));
        }
        for (var cane : canes) {
            if (!cane.primary()) cells.put(cane.base(), parts.stem().get().form(cane.outward(), CROWNSHAFT));
            for (int y = 1; y <= cane.wood(); y++) {
                cells.put(cane.base().above(y), parts.stem().get().form(cane.outward(), shape.material()));
            }
            if (form >= 3) cells.put(cane.base().above(cane.wood() + 1), parts.stem().get().form(cane.outward(), CROWNSHAFT));
        }
        for (var cane : canes) {
            BlockPos center = cane.base().above(cane.wood() + (form >= 3 ? 2 : 1));
            var leaf = parts.leaf().get();
            int crownForm = cane.primary() ? Math.min(2, form - 2) : Math.min(1, cane.wood());
            cells.putIfAbsent(center, leaf.form(cane.outward(), crownForm));
            if (form >= 3) cells.putIfAbsent(center.relative(cane.outward()), leaf.form(cane.outward(), 3));
            if (form >= 4 && (cane.primary() || cane.wood() > 0)) {
                cells.putIfAbsent(center.relative(cane.outward().getClockWise()), leaf.form(cane.outward().getClockWise(), 3));
                cells.putIfAbsent(center.relative(cane.outward().getCounterClockWise()), leaf.form(cane.outward().getCounterClockWise(), 3));
            }
            if (cane.primary() && form == PalmGeometry.ADULT && shape.spread() == 3) {
                cells.putIfAbsent(center.relative(axis, 2), leaf.form(axis, 4));
            }
        }
    }

    private static void solitary(Map<BlockPos, BlockState> cells, PalmBlocks.Parts parts, PalmSpecies species,
                                 BlockPos root, PalmGeometry.Shape shape, int form) {
        boolean spindle = species == PalmSpecies.SPINDLE;
        int wood = switch (form) {
            case 2 -> 0;
            case 3 -> spindle ? 2 : 1;
            case 4 -> Math.max(3, shape.height() - 5);
            default -> shape.height() - (spindle ? 3 : 2);
        };
        for (int y = 1; y <= wood; y++) {
            int profile = spindle ? spindleSection(y, wood, form) : (y == 1 && form <= 3 ? 2 : shape.material());
            cells.put(root.above(y), parts.stem().get().form(shape.facing(), profile));
        }
        boolean shaft = spindle && form >= 3;
        if (shaft) cells.put(root.above(wood + 1), parts.stem().get().form(shape.facing(), CROWNSHAFT));
        BlockPos top = root.above(wood + (shaft ? 2 : 1));
        var leaf = parts.leaf().get();
        cells.put(top, leaf.form(shape.facing(), Math.min(2, form - 2)));
        if (form == 2) return;
        for (Direction direction : SIDES) {
            cells.put(top.relative(direction), leaf.form(direction, 3));
            if (form == PalmGeometry.ADULT && (shape.spread() == 3 || direction.getAxis() == shape.facing().getAxis())) {
                cells.put(top.relative(direction, 2), leaf.form(direction, 4));
            }
            if (!spindle && form >= 4) cells.put(top.below().relative(direction), leaf.form(direction, 5));
        }
    }

    private static int spindleSection(int course, int courses, int form) {
        if (form <= 3) return 0;
        if (form == 4) {
            if (course == courses - 1) return 1;
            return course == courses ? 4 : 0;
        }
        int fromBelly = course - (courses - 3);
        return fromBelly < 0 ? 0 : fromBelly + 1;
    }

    static void addIntermediate(Map<BlockPos, BlockState> cells, PalmSpecies species, BlockPos root,
                                PalmGeometry.Shape shape, int form) {
        if (species.batch6()) {
            PalmB6Geometry.addIntermediate(cells, species, root, shape, form);
            return;
        }
        if (species.batch5()) {
            PalmB5Geometry.addIntermediate(cells, species, root, shape, form);
            return;
        }
        if (species.batch4()) {
            PalmB4Geometry.addIntermediate(cells, species, root, shape, form);
            return;
        }
        if (species.batch3()) {
            PalmB3Geometry.addIntermediate(cells, species, root, shape, form);
            return;
        }
        if (species.batch2()) {
            PalmB2Geometry.intermediate(cells, species);
            return;
        }
        var leaf = PalmBlocks.parts(species).leaf().get();
        var side = shape.facing().getOpposite();
        BlockPos crown = cells.entrySet().stream()
                .filter(entry -> entry.getKey().getX() == root.getX() && entry.getKey().getZ() == root.getZ()
                        && entry.getValue().is(leaf)).map(Map.Entry::getKey)
                .findFirst().orElseThrow();
        var accent = crown.relative(side);
        if (cells.containsKey(accent)) accent = accent.above();
        cells.putIfAbsent(accent, leaf.form(side, 5));
    }

    private record Cane(BlockPos base, Direction outward, int wood, boolean primary) {}
}
