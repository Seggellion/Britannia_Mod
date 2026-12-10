package com.seggellion.britannia_mod.palm;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.seggellion.britannia_mod.palm.CoconutFrondBlock.Section.*;

public final class PalmGeometry {
    public static final int ADULT = 5;
    private static final List<Direction> FACINGS =
            List.of(Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST);

    private PalmGeometry() {}

    public record Shape(Direction facing, int height, int spread, boolean lean, int material,
                        int bendStart, int reach, int fanHabit) {
        public Shape(Direction facing, int height, int spread, boolean lean, int material) {
            this(facing, height, spread, lean, material, 0, 0, 0);
        }

        public static Shape fromSeed(long seed) {
            RandomSource random = RandomSource.create(seed);
            return new Shape(FACINGS.get(random.nextInt(FACINGS.size())), 7 + random.nextInt(4),
                    1 + random.nextInt(3), random.nextBoolean(), random.nextInt(2));
        }

        public static Shape forPlanting(PalmSpecies species, long seed) {
            var base = fromSeed(seed);
            var habit = RandomSource.create(seed ^ 0x62B2866B9523DAB9L);
            if (species.tier1()) return PalmTier1Geometry.shape(species, base, habit);
            if (species == PalmSpecies.DWARF_PALMETTO) {
                return new Shape(base.facing, base.height, base.spread, base.lean, base.material,
                        0, 0, 1 + habit.nextInt(3));
            }
            int roll = habit.nextInt(100);
            int reach = roll < 52 ? 0 : roll < 92 ? 1 + habit.nextInt(2) : 3 + habit.nextInt(2);
            int height = reach >= 3 ? Math.max(9, base.height) : base.height;
            int start = reach == 0 ? 0 : 2 + habit.nextInt(height - 4 - reach);
            return new Shape(base.facing, height, base.spread, false, base.material, start, reach, 0);
        }

        int displacementAt(int course) {
            if (reach == 0 || course < bendStart) return 0;
            if (reach == 1) return 1;
            int last = height - 4;
            return 1 + (Math.min(course, last) - bendStart) * (reach - 1) / (last - bendStart);
        }
    }

    public static Map<BlockPos, BlockState> plan(PalmSpecies species, BlockPos root, Shape shape, int form) {
        var cells = new LinkedHashMap<BlockPos, BlockState>();
        if (species == PalmSpecies.COCONUT) {
            makeCoconut(cells, root, shape, form);
        } else if (species == PalmSpecies.DWARF_PALMETTO) {
            makePalmetto(cells, root, shape, form);
        } else {
            PalmTier1Geometry.plan(cells, species, root, shape, form);
        }
        return cells;
    }

    static void addIntermediate(Map<BlockPos, BlockState> cells, PalmSpecies species, BlockPos root, Shape shape, int form) {
        if (species.tier1()) {
            PalmTier1Geometry.addIntermediate(cells, species, root, shape, form);
            return;
        }
        Direction side = shape.facing().getCounterClockWise();
        if (species == PalmSpecies.DWARF_PALMETTO) {
            cells.putIfAbsent(root.relative(side), PalmBlocks.PALMETTO_FAN.get().leaf(side, 2 + shape.material(), shape.fanHabit()));
        } else if (shape.reach() > 0) {
            BlockPos stem = trunkTip(root, shape, form);
            BlockPos outer = stem.relative(side, 2);
            if (!cells.containsKey(outer)) {
                var frond = PalmBlocks.COCONUT_FROND.get();
                cells.put(stem.above().relative(side), frond.section(side, 2 + shape.material(), INNER));
                cells.put(outer, frond.section(side, 2 + shape.material(), OUTER));
            }
        } else {
            int height = form == 2 ? 1 : form == 3 ? 2 : Math.max(3, shape.height() - 5);
            cells.putIfAbsent(root.above(height).relative(side), PalmBlocks.COCONUT_FROND.get()
                    .section(side, 2 + shape.material(), SHORT));
        }
    }

    private static void makeCoconut(Map<BlockPos, BlockState> cells, BlockPos root, Shape shape, int form) {
        int baseForm = form < 2 ? form : form == 2 ? 1 : 2 + shape.material();
        cells.put(root, PalmBlocks.COCONUT_BASE.get().form(shape.facing(), baseForm));
        if (form < 2) return;
        int trunk = trunkCourses(shape, form);
        var trunkBlock = PalmBlocks.COCONUT_TRUNK.get();
        for (int y = 1; y <= trunk; y++) {
            int prior = shape.displacementAt(y - 1);
            int next = shape.displacementAt(y);
            BlockPos stem = root.above(y).relative(shape.facing(), next);
            int profile = stemProfile(shape, y);
            if (next > prior) {
                cells.put(root.above(y).relative(shape.facing(), prior),
                        trunkBlock.bend(shape.facing(), shape.material(), CoconutTrunkBlock.Segment.ENTER)
                                .setValue(CoconutTrunkBlock.PROFILE, profile));
                cells.put(stem, trunkBlock.bend(shape.facing(), shape.material(), CoconutTrunkBlock.Segment.EXIT)
                        .setValue(CoconutTrunkBlock.PROFILE, profile));
            } else {
                int material = shape.lean() && y >= 3 ? 2 + shape.material() : shape.material();
                cells.put(stem, trunkBlock.form(shape.facing(), material).setValue(CoconutTrunkBlock.PROFILE, profile));
            }
        }

        BlockPos crown = trunkTip(root, shape, form);
        var frond = PalmBlocks.COCONUT_FROND.get();
        int habit = (shape.spread() + shape.material()) % 3;
        cells.put(crown.above(), frond.section(shape.facing(), 4 + shape.material(), form < 4 ? YOUNG : CROWN)
                .setValue(CoconutFrondBlock.HABIT, habit));
        for (Direction facing : FACINGS) {
            boolean longFrond = form >= 4 && (facing == shape.facing() || shape.spread() > 1);
            boolean extended = form == ADULT && shape.spread() == 3 && facing.getAxis() == shape.facing().getAxis();
            cells.put(crown.relative(facing).above(), frond.section(facing, 2 + shape.material(), longFrond ? INNER : SHORT));
            if (longFrond) cells.put(crown.relative(facing, 2), frond.section(facing, 2 + shape.material(), extended ? EXTENDED : OUTER));
            if (extended) cells.put(crown.relative(facing, 3), frond.section(facing, 2 + shape.material(), TIP));
        }
    }

    private static int stemProfile(Shape shape, int course) {
        int before = shape.displacementAt(course - 1) - shape.displacementAt(course - 2);
        int here = shape.displacementAt(course) - shape.displacementAt(course - 1);
        int after = shape.displacementAt(course + 1) - shape.displacementAt(course);
        int taper = Math.min(course - 1, 6);
        return 1 + taper * 8 + before * 4 + here * 2 + after;
    }

    public static BlockPos trunkTip(BlockPos root, Shape shape, int form) {
        int courses = trunkCourses(shape, form);
        return root.above(courses).relative(shape.facing(), shape.displacementAt(courses));
    }

    private static int trunkCourses(Shape shape, int form) {
        return switch (form) {
            case 0, 1, 2 -> 0;
            case 3 -> 2;
            case 4 -> Math.max(3, shape.height() - 5);
            default -> shape.height() - 2;
        };
    }

    private static void makePalmetto(Map<BlockPos, BlockState> cells, BlockPos root, Shape shape, int form) {
        cells.put(root, PalmBlocks.PALMETTO_BASE.get().form(shape.facing(), form < 2 ? form : 2 + shape.material()));
        if (form < 2) return;
        var fan = PalmBlocks.PALMETTO_FAN.get();
        int habit = shape.fanHabit();
        cells.put(root.relative(shape.facing()), fan.leaf(shape.facing(), (habit == 2 ? 2 : 0) + shape.material(), habit));
        if (form >= 3) {
            Direction side = habit == 2 ? shape.facing().getCounterClockWise() : shape.facing().getClockWise();
            cells.put(root.relative(side), fan.leaf(side, (habit == 1 ? 0 : 2) + shape.material(), habit));
            cells.put(root.above(), fan.leaf(habit == 3 ? side : shape.facing(), 4 + shape.material(), habit));
        }
        if (form >= 4) {
            Direction opposite = shape.facing().getOpposite();
            cells.put(root.relative(opposite), fan.leaf(opposite, shape.material(), habit));
        }
        if (form == ADULT && shape.spread() > 1) {
            Direction side = habit == 2 ? shape.facing().getClockWise() : shape.facing().getCounterClockWise();
            cells.put(root.relative(side), fan.leaf(side, 2 + shape.material(), habit));
            if (shape.spread() == 3 && habit != 2) {
                cells.put(root.relative(shape.facing(), 2), fan.leaf(shape.facing(), shape.material(), habit));
            }
        }
    }
}
