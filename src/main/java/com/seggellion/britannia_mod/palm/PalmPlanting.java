package com.seggellion.britannia_mod.palm;

import com.seggellion.britannia_mod.block.FarmingBlock;
import com.seggellion.britannia_mod.block.HouseFarmPlotBlock;
import com.seggellion.britannia_mod.block.entity.FarmingBlockEntity;
import com.seggellion.britannia_mod.block.entity.HouseFarmPlotBlockEntity;
import com.seggellion.britannia_mod.farming.FarmingPlantingTransaction;
import com.seggellion.britannia_mod.structure.HouseBuildRights;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.event.EventHooks;

import java.util.UUID;

final class PalmPlanting extends Item {
    private final PalmSpecies species;

    PalmPlanting(PalmSpecies species, Properties properties) {
        super(properties);
        this.species = species;
    }

    InteractionResult use(ServerLevel level, ServerPlayer player, BlockPos soil, Direction face, ItemStack held) {
        if (face != Direction.UP || !PalmSites.substrate(level.getBlockState(soil))) {
            return InteractionResult.PASS;
        }
        boolean planted = FarmingPlantingTransaction.locked(level, soil,
                () -> plant(level, soil, player, held), false);
        if (!planted) player.displayClientMessage(Component.literal("This palm needs clear, authorized planting space."), true);
        return planted ? InteractionResult.CONSUME : InteractionResult.FAIL;
    }

    private boolean plant(ServerLevel level, BlockPos soil, ServerPlayer player, ItemStack held) {
        BlockPos root = soil.above();
        if (!player.isAlive() || player.isSpectator() || held.isEmpty() || !level.hasChunkAt(root)
                || !player.canInteractWithBlock(soil, 0.0D) || !level.mayInteract(player, soil)
                || !level.mayInteract(player, root) || !level.isEmptyBlock(root)
                || !HouseBuildRights.evaluatePlace(level, soil, player).permitted()
                || !HouseBuildRights.evaluatePlace(level, root, player).permitted()) return false;
        var originalSoil = level.getBlockState(soil);
        boolean managed = originalSoil.getBlock() instanceof FarmingBlock;
        if (managed) {
            if (!(level.getBlockEntity(soil) instanceof FarmingBlockEntity plot)
                    || originalSoil.getValue(FarmingBlock.HAS_SEEDS) || plot.hasCrop()
                    || !FarmingBlock.mayPlantHere(level, plot, player)) return false;
            if (originalSoil.getBlock() instanceof HouseFarmPlotBlock
                    && (!(plot instanceof HouseFarmPlotBlockEntity housePlot) || !housePlot.isCleared()
                        || !HouseFarmPlotBlock.mayManagePlot(level, soil, player))) return false;
        } else if ((player.gameMode.getGameModeForPlayer() != GameType.ADVENTURE || held.has(DataComponents.CAN_PLACE_ON))
                && !player.mayUseItemAt(root, Direction.UP, held)) {
            // The palm interaction already checks the substrate, placement event and both land rights.
            return false;
        }
        var world = PalmWorld.get(level);
        if (world.changing || world.root(root) != null || world.owner(root) != null) return false;
        long seed = level.getRandom().nextLong();
        var tree = new PalmWorld.Planting(UUID.randomUUID(), player.getUUID(), root, species, seed, PalmGeometry.Shape.forPlanting(species, seed));
        var state = PalmGeometry.plan(species, root, tree.shape, 0).get(root);
        var snapshot = BlockSnapshot.create(level.dimension(), level, root);
        var occupied = managed ? originalSoil.setValue(FarmingBlock.HAS_SEEDS, true) : originalSoil;
        boolean applied = false;
        world.changing = true;
        try {
            if (managed && !level.setBlock(soil, occupied, Block.UPDATE_ALL)) return false;
            if (!level.setBlock(root, state, Block.UPDATE_ALL) || EventHooks.onBlockPlace(player, snapshot, Direction.UP)
                    || !level.getBlockState(root).equals(state) || !level.getBlockState(soil).equals(occupied)
                    || held.isEmpty() || (player.getMainHandItem() != held && player.getOffhandItem() != held)) return false;
            tree.cells.put(root, state);
            world.add(tree);
            if (!player.getAbilities().instabuild) held.shrink(1);
            applied = true;
            return true;
        } finally {
            if (!applied && level.getBlockState(root).equals(state)) snapshot.restore();
            if (!applied && managed && level.getBlockState(soil).equals(occupied)) {
                level.setBlock(soil, originalSoil, Block.UPDATE_ALL);
            }
            world.changing = false;
        }
    }
}
