package com.seggellion.britannia_mod.palm;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.seggellion.britannia_mod.BritanniaMod;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

import java.util.List;
import java.util.UUID;

/** Disposable client review fixture. Excluded from the retail archives. */
@EventBusSubscriber(modid = BritanniaMod.MODID)
public final class PalmTier1Review {
    private static final List<PalmSpecies> LINEUP = List.of(PalmSpecies.COCONUT, PalmSpecies.SPINDLE,
            PalmSpecies.ARECA, PalmSpecies.BISMARCKIA, PalmSpecies.DWARF_PALMETTO);
    private static final List<PalmSpecies> BATCH = List.of(PalmSpecies.ARECA, PalmSpecies.BISMARCKIA, PalmSpecies.SPINDLE);

    private PalmTier1Review() {}

    @SubscribeEvent
    public static void commands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("palmb1review").requires(s -> s.hasPermission(2) && !s.getServer().isDedicatedServer())
                .executes(ctx -> gallery(ctx.getSource().getPlayerOrException())));
        event.getDispatcher().register(Commands.literal("palmb1advance").requires(s -> s.hasPermission(2) && !s.getServer().isDedicatedServer())
                .then(Commands.argument("root", BlockPosArgument.blockPos()).then(Commands.argument("form", IntegerArgumentType.integer(1, 5))
                        .executes(ctx -> advance(ctx.getSource().getPlayerOrException(), BlockPosArgument.getLoadedBlockPos(ctx, "root"),
                                IntegerArgumentType.getInteger(ctx, "form"))))));
    }

    private static int gallery(ServerPlayer viewer) {
        var level = viewer.serverLevel();
        var world = PalmWorld.get(level);
        for (int x = 1984; x <= 2080; x += 16) {
            for (int z = 272; z <= 368; z += 16) level.getChunk(new BlockPos(x, 99, z));
        }
        for (var pos : BlockPos.betweenClosed(new BlockPos(1988, 99, 279), new BlockPos(2075, 99, 368))) {
            if (level.isEmptyBlock(pos)) level.setBlock(pos, Blocks.GRASS_BLOCK.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        var source = viewer.createCommandSourceStack().withSuppressedOutput().withPermission(4);
        var commands = level.getServer().getCommands();
        commands.performPrefixedCommand(source, "fillbiome 1988 92 311 2075 120 368 minecraft:jungle");
        commands.performPrefixedCommand(source, "gamerule doDaylightCycle false");
        commands.performPrefixedCommand(source, "time set 3000");
        for (int index = 0; index < LINEUP.size(); index++) {
            var root = new BlockPos(1998 + index * 10, 100, 319);
            project(level, world, viewer, LINEUP.get(index), root, 127L + index * 17, 5);
        }
        for (int index = 0; index < BATCH.size(); index++) {
            for (int stage = 0; stage < 3; stage++) {
                var root = new BlockPos(2005 + 10 * stage, 100, 334 + 9 * index);
                project(level, world, viewer, BATCH.get(index), root, 117L + 13 * index, 1 + 2 * stage);
            }
        }
        var first = project(level, world, viewer, PalmSpecies.ARECA, new BlockPos(2050, 100, 345), 127, 5);
        var neighbor = new BlockPos(2056, 100, 345);
        long seed = 71;
        while (PalmGeometry.plan(PalmSpecies.ARECA, neighbor, PalmGeometry.Shape.forPlanting(PalmSpecies.ARECA, seed), 5)
                .keySet().stream().anyMatch(first.cells::containsKey)) seed++;
        project(level, world, viewer, PalmSpecies.ARECA, neighbor, seed, 5);
        for (int index = 0; index < BATCH.size(); index++) {
            level.setBlock(new BlockPos(2041 + 9 * index, 99, 361), Blocks.WATER.defaultBlockState(), Block.UPDATE_ALL);
            level.setBlock(new BlockPos(2039 + 9 * index, 99, 361), Blocks.DIRT.defaultBlockState(), Block.UPDATE_ALL);
        }
        viewer.teleportTo(2018.5, 107, 284.5);
        viewer.setYRot(0);
        viewer.setXRot(5);
        viewer.sendSystemMessage(Component.literal("B1 review grove ready at X 2018, Y 100, Z 319"));
        return 1;
    }

    private static PalmWorld.Planting project(ServerLevel level, PalmWorld world, ServerPlayer viewer,
                                              PalmSpecies species, BlockPos root, long seed, int form) {
        var current = world.root(root);
        if (current != null) return current;
        var tree = new PalmWorld.Planting(UUID.randomUUID(), viewer.getUUID(), root, species, seed,
                PalmGeometry.Shape.forPlanting(species, seed));
        var plan = PalmGeometry.plan(species, root, tree.shape, form);
        if (!PalmGrowth.change(level, world, tree, plan)) throw new IllegalStateException("review grove is blocked at " + root);
        tree.form = form;
        tree.eligibleTicks = species.ticksForForm(form);
        world.add(tree);
        if (form < 5) {
            // Review plants stay staged without moisture. Ordinary plantings use the separate watered pad.
            level.setBlock(root.below(), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        }
        return tree;
    }

    private static int advance(ServerPlayer player, BlockPos root, int target) {
        var level = player.serverLevel();
        var tree = PalmWorld.get(level).root(root);
        if (tree == null || !tree.species.tier1() || !tree.planter.equals(player.getUUID())) return 0;
        while (tree.form < target) {
            int previous = tree.form;
            tree.eligibleTicks = tree.species.ticksForForm(previous + 1) - PalmGrowth.SAMPLE_TICKS;
            PalmGrowth.tick(level, root);
            if (tree.form == previous) {
                player.sendSystemMessage(Component.literal(tree.stall));
                return 0;
            }
        }
        player.sendSystemMessage(Component.literal("Accelerated form " + tree.form + " for " + tree.id));
        return 1;
    }
}
