package com.seggellion.britannia_mod.gametest;

import com.mojang.logging.LogUtils;
import com.seggellion.britannia_mod.BritanniaMod;
import com.seggellion.britannia_mod.palm.CoconutFrondBlock;
import com.seggellion.britannia_mod.palm.CoconutTrunkBlock;
import com.seggellion.britannia_mod.palm.DwarfFanBlock;
import com.seggellion.britannia_mod.palm.PalmBlocks;
import com.seggellion.britannia_mod.palm.PalmGeometry;
import com.seggellion.britannia_mod.palm.PalmSpecies;
import com.seggellion.britannia_mod.palm.PalmWorld;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@EventBusSubscriber(modid = BritanniaMod.MODID)
public final class PalmGroveTrial {
    private enum Pass { CLASSIC, COVERAGE, LAYERED, REFINED, BOTANICAL }
    private static final int FLOOR = -60;

    private PalmGroveTrial() {}

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void observeDig(PlayerInteractEvent.LeftClickBlock event) {
        if (event.getEntity() instanceof ServerPlayer player && isTrialWorld(player)
                && event.getAction() != PlayerInteractEvent.LeftClickBlock.Action.CLIENT_HOLD
                && PalmBlocks.isBase(player.level().getBlockState(event.getPos()))) {
            LogUtils.getLogger().info("Palm trial axe {} at {} cancelled={}",
                    event.getAction(), event.getPos().toShortString(), event.isCanceled());
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void observeBreak(BlockEvent.BreakEvent event) {
        if (event.getPlayer() instanceof ServerPlayer player && isTrialWorld(player) && PalmBlocks.isBase(event.getState())) {
            LogUtils.getLogger().info("Palm trial completed break at {} cancelled={} base remains={}",
                    event.getPos().toShortString(), event.isCanceled(), PalmBlocks.isBase(player.level().getBlockState(event.getPos())));
        }
    }

    private static boolean isTrialWorld(ServerPlayer player) {
        var server = player.serverLevel().getServer();
        return server.isSingleplayer() && server.getWorldData().getLevelName().startsWith("Tier 0 Palm");
    }

    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        var command = Commands.literal("palmgrove").requires(source -> source.hasPermission(2));
        for (String scene : List.of("focus", "grove", "specimens")) {
            var sceneCommand = Commands.literal(scene);
            for (var pass : Pass.values()) {
                sceneCommand.then(Commands.literal(pass.name().toLowerCase(java.util.Locale.ROOT))
                        .executes(ctx -> place(ctx.getSource().getPlayerOrException(), scene, pass)));
            }
            command.then(sceneCommand);
        }
        event.getDispatcher().register(command);
    }

    private static int place(ServerPlayer player, String scene, Pass pass) {
        var level = player.serverLevel();
        if (!player.isCreative() || !isTrialWorld(player)) return 0;
        var variants = java.util.Arrays.stream(Pass.values()).map(candidate -> plan(scene, candidate)).toList();
        var target = variants.get(pass.ordinal());
        var footprint = new HashSet<BlockPos>();
        variants.forEach(variant -> footprint.addAll(variant.keySet()));
        for (var position : footprint) {
            if (!level.hasChunkAt(position) || PalmWorld.hasClaim(level, position)) {
                player.sendSystemMessage(Component.literal("Walk to the specimen area so the scene is loaded."));
                return 0;
            }
            var existing = level.getBlockState(position);
            if (!existing.isAir() && variants.stream().noneMatch(variant -> existing.equals(variant.get(position)))) {
                player.sendSystemMessage(Component.literal("Comparison area contains an unexpected block at " + position.toShortString()));
                return 0;
            }
        }
        for (var position : footprint) {
            level.setBlock(position, target.getOrDefault(position, Blocks.AIR.defaultBlockState()), Block.UPDATE_CLIENTS);
        }
        player.sendSystemMessage(Component.literal("Palm grove " + scene + " " + pass + " placed " + target.size() + " cells"));
        return 1;
    }

    private static Map<BlockPos, BlockState> plan(String scene, Pass pass) {
        var result = new LinkedHashMap<BlockPos, BlockState>();
        if (scene.equals("focus")) {
            // The established review pair. Only the crown art changes in this scene.
            add(result, PalmSpecies.COCONUT, at(112, 7),
                    new PalmGeometry.Shape(Direction.NORTH, 7, 1, false, 0), PalmGeometry.ADULT, pass);
            add(result, PalmSpecies.COCONUT, at(122, 7),
                    new PalmGeometry.Shape(Direction.EAST, 10, 3, true, 1), PalmGeometry.ADULT, pass);
        } else if (scene.equals("grove")) {
            var seeds = RandomSource.create(741903L);
            for (int i = 0; i < 12; i++) {
                var root = at(405 + i%4*9 + i/4, 6 + i/4*9 + i%2);
                long seed = seeds.nextLong();
                var shape = pass.ordinal() >= Pass.LAYERED.ordinal() ? PalmGeometry.Shape.forPlanting(PalmSpecies.COCONUT, seed)
                        : PalmGeometry.Shape.fromSeed(seed);
                add(result, PalmSpecies.COCONUT, root, shape, PalmGeometry.ADULT, pass);
            }
            for (int i = 0; i < 10; i++) {
                var root = at(403 + i%5*4 + i/5*2, 33 + i/5*4 + i%2);
                long seed = seeds.nextLong();
                var shape = pass.ordinal() >= Pass.LAYERED.ordinal() ? PalmGeometry.Shape.forPlanting(PalmSpecies.DWARF_PALMETTO, seed)
                        : PalmGeometry.Shape.fromSeed(seed);
                add(result, PalmSpecies.DWARF_PALMETTO, root, shape, PalmGeometry.ADULT, pass);
            }
        } else {
            long sweep = reviewSeed(4);
            for (int i = 0; i < 3; i++) {
                long seed = i == 2 ? sweep : reviewSeed(i*2);
                add(result, PalmSpecies.COCONUT, at(457+i*12, 6),
                        PalmGeometry.Shape.forPlanting(PalmSpecies.COCONUT, seed), PalmGeometry.ADULT, pass);
            }
            for (int stage = 2; stage <= PalmGeometry.ADULT; stage++) {
                add(result, PalmSpecies.COCONUT, at(451+(stage-2)*11, 30),
                        PalmGeometry.Shape.forPlanting(PalmSpecies.COCONUT, sweep), stage, pass);
            }
        }
        return result;
    }

    public static long reviewSeed(int reach) {
        for (long seed = 1; seed < 100_000; seed++) {
            var shape = PalmGeometry.Shape.forPlanting(PalmSpecies.COCONUT, seed);
            if (shape.reach() == reach && shape.height() == 10 && shape.facing() == Direction.EAST) return seed;
        }
        throw new IllegalStateException("Missing palm demonstration seed");
    }

    private static BlockPos at(int x, int z) {
        return new BlockPos(x, FLOOR, z);
    }

    private static void add(Map<BlockPos, BlockState> target, PalmSpecies species, BlockPos root,
                            PalmGeometry.Shape shape, int stage, Pass pass) {
        PalmGeometry.plan(species, root, shape, stage).forEach((pos, state) -> {
            if (state.is(PalmBlocks.COCONUT_FROND.get())) {
                var art = pass == Pass.BOTANICAL ? CoconutFrondBlock.CrownArt.REFINED : CoconutFrondBlock.CrownArt.valueOf(pass.name());
                var visual = state.setValue(CoconutFrondBlock.ART, art);
                if (pass.ordinal() < Pass.REFINED.ordinal()) visual = visual.setValue(CoconutFrondBlock.HABIT, 0);
                target.put(pos, visual);
            } else if (pass.ordinal() < Pass.REFINED.ordinal() && state.is(PalmBlocks.COCONUT_TRUNK.get())) {
                target.put(pos, state.setValue(CoconutTrunkBlock.PROFILE, 0));
            } else if (state.is(PalmBlocks.PALMETTO_FAN.get())) {
                target.put(pos, state.setValue(DwarfFanBlock.FOLDED,
                        pass == Pass.BOTANICAL ? 2 : pass == Pass.REFINED ? 1 : 0));
            } else {
                target.put(pos, state);
            }
        });
    }
}
