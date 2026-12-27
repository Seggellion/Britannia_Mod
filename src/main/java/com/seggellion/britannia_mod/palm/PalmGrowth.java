package com.seggellion.britannia_mod.palm;

import com.seggellion.britannia_mod.block.FarmingBlock;
import com.seggellion.britannia_mod.block.entity.FarmingBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

final class PalmGrowth {
    static final int SAMPLE_TICKS = 20;

    private PalmGrowth() {}

    static void tick(ServerLevel level, BlockPos pos) {
        var world = PalmWorld.get(level);
        var tree = world.root(pos);
        if (tree == null || !level.getBlockState(pos).equals(tree.cells.get(pos))) return;
        if (tree.form == PalmGeometry.ADULT) {
            if (tree.species == PalmSpecies.COCONUT) {
                PalmFruit.tickTree(level, world, tree);
                level.scheduleTick(pos, level.getBlockState(pos).getBlock(), SAMPLE_TICKS);
            }
            return;
        }
        try {
            String reason = PalmSites.stall(level, tree);
            if (!reason.isEmpty()) {
                stall(level, tree, reason);
                return;
            }
            int nextForm = tree.form + 1;
            int target = tree.species.ticksForForm(nextForm);
            tree.eligibleTicks = Math.min(target, tree.eligibleTicks + SAMPLE_TICKS);
            world.setDirty();
            int halfway = (target + tree.species.ticksForForm(tree.form)) / 2;
            boolean advance = tree.eligibleTicks == target;
            boolean detail = tree.form >= 2 && !tree.intermediate && tree.eligibleTicks >= halfway;
            if (advance || detail) {
                var next = PalmGeometry.plan(tree.species, pos, tree.shape, advance ? nextForm : tree.form);
                if (!advance) PalmGeometry.addIntermediate(next, tree.species, pos, tree.shape, tree.form);
                if (!change(level, world, tree, next)) {
                    stall(level, tree, "Clear space around the palm so it can grow.");
                    return;
                }
                if (advance) {
                    tree.form = nextForm;
                    if (nextForm == 2) world.recordEstablishment(tree);
                    if (tree.species == PalmSpecies.DWARF_PALMETTO && nextForm == PalmGeometry.ADULT)
                        DwarfCrownPayload.send(level, tree.root, true);
                }
                tree.intermediate = !advance;
            }
            tree.stall = "";
        } finally {
            if (tree.form < PalmGeometry.ADULT || tree.species == PalmSpecies.COCONUT) {
                level.scheduleTick(pos, level.getBlockState(pos).getBlock(), SAMPLE_TICKS);
            }
        }
    }

    static boolean refreshArt(ServerLevel level, PalmWorld world, PalmWorld.Planting tree) {
        if (!level.hasChunkAt(tree.root)) return false;
        var current = PalmGeometry.plan(tree.species, tree.root, tree.shape, tree.form);
        if (tree.intermediate) PalmGeometry.addIntermediate(current, tree.species, tree.root, tree.shape, tree.form);
        if (PalmB4Geometry.hasLegacyAdultCrown(tree)) {
            // An edited legacy planting keeps its old footprint. Moving an intact crown
            // uses the same clearance, protection and claim update as normal growth.
            for (var claim : tree.cells.entrySet()) {
                var pos = claim.getKey();
                if (!level.hasChunkAt(pos)) return false;
                if (!level.getBlockState(pos).equals(claim.getValue())) return true;
            }
            return change(level, world, tree, current);
        }
        boolean complete = true;
        for (var claim : tree.cells.entrySet()) {
            var pos = claim.getKey();
            var previous = claim.getValue();
            var next = current.get(pos);
            if (!usesPreviousArt(previous) || next == null || next.equals(previous) || !next.is(previous.getBlock())) continue;
            if (!level.hasChunkAt(pos)) {
                complete = false;
                continue;
            }
            var placed = level.getBlockState(pos);
            if (placed.equals(previous)) {
                if (!PalmSites.canGrowAt(level, pos, tree.planter)) {
                    complete = false;
                    continue;
                }
                level.setBlock(pos, next, Block.UPDATE_ALL);
            }
            if (level.getBlockState(pos).equals(next)) world.setClaim(tree, pos, next);
        }
        return complete;
    }

    static boolean usesPreviousArt(BlockState state) {
        if (state.is(PalmBlocks.COCONUT_TRUNK.get())) return state.getValue(CoconutTrunkBlock.PROFILE) == 0;
        if (state.is(PalmBlocks.PALMETTO_FAN.get())) return state.getValue(DwarfFanBlock.FOLDED) < 2;
        if (state.is(PalmBlocks.COCONUT_FROND.get())) {
            return state.getValue(CoconutFrondBlock.ART) != CoconutFrondBlock.CrownArt.REFINED;
        }
        if (state.getBlock() instanceof ChineseFanLeafBlock) {
            int form = state.getValue(PalmVisualBlock.FORM);
            return form >= 2 && form <= 4 && !state.getValue(ChineseFanLeafBlock.DRAPED);
        }
        var saw = PalmBlocks.parts(PalmSpecies.SAW_PALMETTO);
        if (state.is(saw.stem().get())) return state.getValue(PalmVisualBlock.FORM) == 5;
        if (state.is(saw.leaf().get())) {
            int form = state.getValue(PalmVisualBlock.FORM);
            return form == 1 || form == 2;
        }
        return state.is(PalmBlocks.parts(PalmSpecies.NEEDLE).leaf().get()) && state.getValue(PalmVisualBlock.FORM) == 2;
    }

    static boolean change(ServerLevel level, PalmWorld world, PalmWorld.Planting tree, Map<BlockPos, BlockState> next) {
        return change(level, world, tree, next, tree.planter);
    }

    static boolean change(ServerLevel level, PalmWorld world, PalmWorld.Planting tree, Map<BlockPos, BlockState> next, UUID actor) {
        if (world.changing) return false;
        var before = new LinkedHashMap<BlockPos, BlockState>();
        var writes = new LinkedHashMap<BlockPos, BlockState>();
        for (var claim : tree.cells.entrySet()) {
            var pos = claim.getKey();
            if (!level.hasChunkAt(pos)) return false;
            if (!level.getBlockState(pos).equals(claim.getValue())) continue;
            if (!PalmSites.canGrowAt(level, pos, actor)) return false;
            before.put(pos, claim.getValue());
            writes.put(pos, next.getOrDefault(pos, Blocks.AIR.defaultBlockState()));
        }
        for (var entry : next.entrySet()) {
            var pos = entry.getKey();
            if (before.containsKey(pos)) continue;
            if (!level.hasChunkAt(pos) || level.isOutsideBuildHeight(pos) || !level.isEmptyBlock(pos)
                    || world.owner(pos) != null || !PalmSites.canGrowAt(level, pos, actor)) return false;
            before.put(pos, Blocks.AIR.defaultBlockState());
            writes.put(pos, entry.getValue());
        }
        world.changing = true;
        var applied = new LinkedHashMap<BlockPos, BlockState>();
        boolean committed = false;
        try {
            for (var edit : writes.entrySet()) {
                var pos = edit.getKey();
                if (!level.getBlockState(pos).equals(before.get(pos))) return false;
                if (before.get(pos).equals(edit.getValue())) continue;
                if (!level.setBlock(pos, edit.getValue(), Block.UPDATE_ALL)) return false;
                applied.put(pos, edit.getValue());
                if (!level.getBlockState(pos).equals(edit.getValue())) return false;
            }
            world.replaceClaims(tree, next);
            committed = true;
            if (next.isEmpty() && tree.species == PalmSpecies.DWARF_PALMETTO && tree.form == PalmGeometry.ADULT)
                DwarfCrownPayload.send(level, tree.root, false);
            return true;
        } finally {
            if (!committed) {
                applied.forEach((pos, written) -> {
                    if (level.getBlockState(pos).equals(written)) level.setBlock(pos, before.get(pos), Block.UPDATE_ALL);
                });
            }
            world.changing = false;
        }
    }

    static void removed(ServerLevel level, BlockPos pos) {
        var world = PalmWorld.get(level);
        if (world.changing) return;
        var fruit = world.fruitAt(pos);
        if (fruit != null) world.removeFruit(fruit);
        var tree = world.root(pos);
        if (tree == null) {
            world.removeClaim(pos);
            return;
        }
        world.removeClaim(pos);
        if (change(level, world, tree, Map.of())) {
            world.removeAttached(tree.id);
            world.release(tree);
            clearPlot(level, pos);
        }
    }

    static void clearPlot(ServerLevel level, BlockPos root) {
        BlockPos soilPos = root.below();
        var state = level.getBlockState(soilPos);
        if (level.getBlockEntity(soilPos) instanceof FarmingBlockEntity farm
                && state.getBlock() instanceof FarmingBlock && !farm.hasCrop() && state.getValue(FarmingBlock.HAS_SEEDS)) {
            level.setBlock(soilPos, state.setValue(FarmingBlock.HAS_SEEDS, false), Block.UPDATE_ALL);
            farm.restartEmptySeedWindow(level.getGameTime());
        }
    }

    private static void stall(ServerLevel level, PalmWorld.Planting tree, String reason) {
        if (tree.stall.equals(reason)) return;
        tree.stall = reason;
        var planter = level.getServer().getPlayerList().getPlayer(tree.planter);
        if (planter != null && planter.level() == level && planter.blockPosition().distSqr(tree.root) <= 256) {
            planter.displayClientMessage(Component.literal(reason), true);
        }
    }
}
