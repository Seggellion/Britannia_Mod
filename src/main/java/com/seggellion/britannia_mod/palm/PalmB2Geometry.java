package com.seggellion.britannia_mod.palm;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Map;

/** Each socket owns its own cells. Ground-level connectors and crown centers are not wood courses. */
final class PalmB2Geometry {
    private static final int COLLAR = 5;
    private static final int RUNNER = 0;
    private static final int RIGHT_FORK = 1;
    private static final int LEFT_FORK = 2;
    private static final int RUNNER_TIP = 3;
    private static final int BRANCH_TIP = 4;

    private PalmB2Geometry() {}

    static PalmGeometry.Shape shape(PalmSpecies species, PalmGeometry.Shape base, RandomSource random) {
        int size = random.nextInt(2);
        int height = switch (species) {
            case NEEDLE -> 1;
            case SAW_PALMETTO -> 2;
            case MEDITERRANEAN_FAN, LADY -> 3 + size;
            case PAUROTIS -> 5 + random.nextInt(3);
            default -> throw new IllegalArgumentException("No B2 shape for " + species);
        };
        return new PalmGeometry.Shape(base.facing(), height, 2 + size,
                species == PalmSpecies.MEDITERRANEAN_FAN, base.material(), 0, 0, random.nextInt(2));
    }

    static void plan(Map<BlockPos, BlockState> cells, PalmSpecies species, BlockPos root, PalmGeometry.Shape shape,
                     int form, PalmBlocks.Parts parts) {
        var forward = shape.facing();
        var side = shape.material() == 0 ? forward.getClockWise() : forward.getCounterClockWise();
        if (species == PalmSpecies.NEEDLE) {
            crown(cells, parts, root, forward, form >= 4 ? 2 : 0);
            if (form >= 3) lowShoot(cells, parts, root.relative(side), side, 1);
            if (form >= 4) lowShoot(cells, parts, root.relative(forward.getOpposite()), forward.getOpposite(), 1);
            if (form == PalmGeometry.ADULT && shape.spread() == 3) {
                lowShoot(cells, parts, root.relative(side.getOpposite()), side.getOpposite(), 3);
            }
            return;
        }
        if (species == PalmSpecies.SAW_PALMETTO) {
            crown(cells, parts, root, forward, form >= 4 ? 2 : 0);
            int reach = Math.min(shape.spread(), form - 2);
            boolean branching = form == PalmGeometry.ADULT;
            for (int i = 1; i <= reach; i++) {
                var joint = root.relative(forward, i);
                boolean tip = i == reach;
                int section = RUNNER;
                if (tip) {
                    section = RUNNER_TIP;
                } else if (branching && i == reach - 1) {
                    section = side == forward.getClockWise() ? RIGHT_FORK : LEFT_FORK;
                }
                cells.put(joint, parts.stem().get().form(forward, section));
                if (tip) crown(cells, parts, joint, forward, 3);
                else if (i % 2 == 0) crown(cells, parts, joint, side, 1);
            }
            if (branching) {
                var branch = root.relative(forward, reach - 1).relative(side);
                cells.put(branch, parts.stem().get().form(side, BRANCH_TIP));
                crown(cells, parts, branch, side, 4);
            }
            return;
        }

        int leader = shape.height() - 1;
        int wood = switch (form) {
            case 2 -> 0;
            case 3 -> 1;
            case 4 -> Math.max(1, leader - (species == PalmSpecies.PAUROTIS ? 2 : 1));
            default -> leader;
        };
        boolean inclined = species == PalmSpecies.MEDITERRANEAN_FAN;
        cane(cells, parts, root, forward, wood, false, form, true);
        if (form >= 3) cane(cells, parts, root.relative(side), side, Math.max(0, wood - 1), inclined, form, false);
        if (form >= 4) {
            int stagger = species == PalmSpecies.PAUROTIS ? 2 : 1;
            cane(cells, parts, root.relative(forward.getOpposite()), forward.getOpposite(),
                    Math.max(0, wood - stagger), inclined, form, false);
        }
        if (form == PalmGeometry.ADULT && (shape.spread() == 3 || species != PalmSpecies.MEDITERRANEAN_FAN)) {
            cane(cells, parts, root.relative(side.getOpposite()), side.getOpposite(),
                    Math.max(1, wood - (species == PalmSpecies.PAUROTIS ? 3 : 1)), inclined, form, false);
        }
        if (form == PalmGeometry.ADULT && shape.fanHabit() == 1 && !inclined) {
            cane(cells, parts, root.relative(forward).relative(side), forward,
                    species == PalmSpecies.PAUROTIS ? 2 : 1, false, form, false);
        }
    }

    static void intermediate(Map<BlockPos, BlockState> cells, PalmSpecies species) {
        var leaf = PalmBlocks.parts(species).leaf().get();
        // A new blade opens on an existing growing point before the next structural change.
        for (var cell : cells.entrySet()) {
            var state = cell.getValue();
            if (!state.is(leaf)) continue;
            int form = state.getValue(PalmVisualBlock.FORM);
            cell.setValue(state.setValue(PalmVisualBlock.FORM, form == 3 || form == 4 ? 4 : 5));
            break;
        }
    }

    private static void lowShoot(Map<BlockPos, BlockState> cells, PalmBlocks.Parts parts, BlockPos socket,
                                 Direction facing, int form) {
        cells.put(socket, parts.stem().get().form(facing, COLLAR));
        crown(cells, parts, socket, facing, form);
    }

    private static void cane(Map<BlockPos, BlockState> cells, PalmBlocks.Parts parts, BlockPos socket,
                             Direction facing, int wood, boolean inclined, int form, boolean leader) {
        if (!leader) cells.put(socket, parts.stem().get().form(facing, COLLAR));
        for (int y = 1; y <= wood; y++) {
            int stem = inclined ? Math.min(y + 1, 4) : y == wood ? 1 : 0;
            cells.put(socket.above(y), parts.stem().get().form(facing, stem));
        }
        crown(cells, parts, socket.above(wood), facing,
                inclined && wood > 0 ? (wood == 1 ? 3 : 4) : form <= 2 ? 0 : form == 3 ? 1 : 2);
    }

    private static void crown(Map<BlockPos, BlockState> cells, PalmBlocks.Parts parts, BlockPos support,
                              Direction facing, int form) {
        cells.put(support.above(), parts.leaf().get().form(facing, form));
    }
}
