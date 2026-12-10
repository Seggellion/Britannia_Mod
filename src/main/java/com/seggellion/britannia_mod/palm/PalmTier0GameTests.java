package com.seggellion.britannia_mod.palm;

import com.seggellion.britannia_mod.bowlpreparation.BowlEmptyingPressNetwork;
import com.seggellion.britannia_mod.client.RegionCache;
import com.seggellion.britannia_mod.gametest.GameplayHarvestGameTests;
import com.seggellion.britannia_mod.gametest.FertileDirtLifecycleGameTests;
import com.seggellion.britannia_mod.gametest.GameplayHandRecipeGameTests;
import com.seggellion.britannia_mod.gametest.GrapeVineAxeGameTests;
import com.seggellion.britannia_mod.gametest.ManagedResourceTestPlayers;
import com.seggellion.britannia_mod.gametest.PalmGroveTrial;
import com.seggellion.britannia_mod.player.PlayerDataStore;
import com.seggellion.britannia_mod.registry.BlockRegistry;
import com.seggellion.britannia_mod.registry.ItemRegistry;
import com.seggellion.britannia_mod.registry.WeaponRegistry;
import com.seggellion.britannia_mod.resource.extraction.ExtractionToolPredicates;
import com.seggellion.britannia_mod.structure.StructureRecord;
import com.seggellion.britannia_mod.structure.StructureRegionManager;
import com.seggellion.britannia_mod.util.RegionData;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.advancements.critereon.BlockPredicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.AdventureModePredicate;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.bus.api.EventPriority;

import java.util.UUID;
import java.util.List;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

@GameTestHolder("britannia_palm_tier0")
@PrefixGameTestTemplate(false)
@EventBusSubscriber(modid = "britannia_mod")
public final class PalmTier0GameTests {
    private static final String TEMPLATE = "appliance_empty";
    public static final BlockPos RELEASE_SOURCE = new BlockPos(530, -52, 7);
    public static final BlockPos RELEASE_REST = new BlockPos(530, -60, 6);
    private static PalmFruit.Coconut observedRelease;
    private static ServerLevel releaseLevel;
    private static int releaseDisplayId;
    public record ReleaseTick(long time, long nanos, String id, String phase, int display, double y) {}
    private static volatile ReleaseTick releaseTick;
    private static final List<BlockPos> M8_GROWTH_ROOTS = List.of(
            new BlockPos(720, 100, 9), new BlockPos(736, 100, 9), new BlockPos(752, 100, 9));
    private static final Map<BlockPos, String> M8_GROWTH_STATE = new LinkedHashMap<>();
    private static ServerLevel m8GrowthLevel;
    private static long m8LastSample;

    public static ReleaseTick observedReleaseTick() {
        return releaseTick;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void observeRelease(LevelTickEvent.Post event) {
        if (event.getLevel() != releaseLevel || observedRelease == null) return;
        var fruit = observedRelease;
        if (fruit.visual != null) releaseDisplayId = fruit.visual.getId();
        releaseTick = new ReleaseTick(releaseLevel.getGameTime(), System.nanoTime(), fruit.id.toString(),
                fruit.phase.name(), releaseDisplayId, fruit.visual == null ? Double.NaN : fruit.visual.getY());
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void observeM8Growth(LevelTickEvent.Post event) {
        if (event.getLevel() != m8GrowthLevel || m8GrowthLevel == null) return;
        var level = m8GrowthLevel;
        var world = PalmWorld.get(level);
        boolean sample = level.getGameTime() - m8LastSample >= 1200;
        if (sample) m8LastSample = level.getGameTime();
        for (var root : M8_GROWTH_ROOTS) {
            var tree = world.root(root);
            if (tree == null) continue;
            var ripe = tree.form == PalmGeometry.ADULT
                    ? PalmFruit.attached(world, tree).stream().filter(fruit -> fruit.phase == PalmFruit.Phase.RIPE)
                            .map(fruit -> fruit.id + "@" + fruit.position.toShortString()).sorted().toList()
                    : List.<String>of();
            String state = tree.id + "/" + tree.form + "/" + ripe;
            if (sample || !state.equals(M8_GROWTH_STATE.get(root))) {
                M8_GROWTH_STATE.put(root, state);
                com.mojang.logging.LogUtils.getLogger().info(
                        "M8 GROWTH tick={} root={} species={} form={} eligible={} identity={} planter={} seed={} shape={} ripe={} stall={} tickMs={}",
                        level.getGameTime(), root.toShortString(), tree.species, tree.form, tree.eligibleTicks,
                        tree.id, tree.planter, tree.seed, tree.shape, ripe, PalmSites.stall(level, tree),
                        level.getServer().getAverageTickTimeNanos() / 1e6);
            }
        }
    }

    private PalmTier0GameTests() {}

    @SubscribeEvent
    public static void registerNativeFallTrial(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("palmm8watch").requires(source -> source.hasPermission(2))
                .executes(ctx -> {
                    var player = ctx.getSource().getPlayerOrException();
                    if (!localTrial(player)) return 0;
                    m8GrowthLevel = player.serverLevel();
                    m8LastSample = m8GrowthLevel.getGameTime();
                    M8_GROWTH_STATE.clear();
                    ctx.getSource().sendSuccess(() -> net.minecraft.network.chat.Component.literal("M8 growth observations enabled"), false);
                    return 1;
                }));
        event.getDispatcher().register(Commands.literal("palmfalltrial").requires(source -> source.hasPermission(2))
                .executes(context -> nativeFallTrial(context.getSource().getPlayerOrException())));
        event.getDispatcher().register(Commands.literal("palmladdertrial").requires(source -> source.hasPermission(2))
                .executes(context -> nativeLadderTrial(context.getSource().getPlayerOrException())));
        event.getDispatcher().register(Commands.literal("palmsweeptrial").requires(source -> source.hasPermission(2))
                .executes(ctx -> sweepTrial(ctx.getSource().getPlayerOrException())));
        event.getDispatcher().register(Commands.literal("palmsweepfall").requires(source -> source.hasPermission(2))
                .executes(ctx -> sweepFall(ctx.getSource().getPlayerOrException(), SWEEP_ROOT)));
        event.getDispatcher().register(Commands.literal("palmreleaseprepare").requires(source -> source.hasPermission(2))
                .executes(ctx -> prepareRelease(ctx.getSource().getPlayerOrException())));
        event.getDispatcher().register(Commands.literal("palmcustomtrial").requires(source -> source.hasPermission(2))
                .executes(ctx -> customTrial(ctx.getSource().getPlayerOrException())));
        event.getDispatcher().register(Commands.literal("palmcustomshed").requires(source -> source.hasPermission(2))
                .executes(ctx -> sweepFall(ctx.getSource().getPlayerOrException(), CUSTOM_ROOT)));
        event.getDispatcher().register(Commands.literal("palmdwarfpair").requires(source -> source.hasPermission(2))
                .executes(ctx -> dwarfPair(ctx.getSource().getPlayerOrException())));
        event.getDispatcher().register(Commands.literal("palmfillinventory").requires(source -> source.hasPermission(2))
                .executes(ctx -> fillInventory(ctx.getSource().getPlayerOrException())));
        event.getDispatcher().register(Commands.literal("palmuprightfruit").requires(source -> source.hasPermission(2))
                .executes(ctx -> uprightFruit(ctx.getSource().getPlayerOrException())));
    }

    private static final BlockPos SWEEP_ROOT = new BlockPos(525, -60, 7);
    private static final BlockPos CUSTOM_ROOT = new BlockPos(600, -60, 7);

    private static boolean localTrial(ServerPlayer player) {
        return player.serverLevel().getServer().isSingleplayer()
                && player.serverLevel().getServer().getWorldData().getLevelName().startsWith("Tier 0 Palm");
    }

    private static int prepareRelease(ServerPlayer player) {
        if (!localTrial(player) || player.gameMode.getGameModeForPlayer() != GameType.ADVENTURE
                || player.position().distanceToSqr(new Vec3(534.5, -56, 1.5)) > .0001) return 0;
        var level = player.serverLevel();
        var world = PalmWorld.get(level);
        var tree = world.root(SWEEP_ROOT);
        if (tree == null || !tree.planter.equals(player.getUUID())) return 0;
        var old = world.fruitAt(RELEASE_REST);
        if (old != null) {
            if (old.phase != PalmFruit.Phase.RESTING || !old.parent.equals(tree.id)
                    || !PalmFruit.represents(level, RELEASE_REST, old)) return 0;
            world.changing = true;
            try {
                if (!level.setBlock(RELEASE_REST, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL)) return 0;
            } finally {
                world.changing = false;
            }
            world.removeFruit(old);
        }
        var fruit = world.fruitAt(RELEASE_SOURCE);
        if (fruit == null) fruit = ripe(level, world, tree, RELEASE_SOURCE);
        else {
            if (!fruit.attached() || !fruit.parent.equals(tree.id) || !PalmFruit.represents(level, RELEASE_SOURCE, fruit)) {
                return 0;
            }
            var state = PalmFruit.attachedState(Direction.EAST, 1, true);
            if (!level.getBlockState(RELEASE_SOURCE).equals(state)
                    && !PalmFruit.project(level, world, fruit, RELEASE_SOURCE, state)) return 0;
            world.setClaim(tree, RELEASE_SOURCE, state);
        }
        fruit.phase = PalmFruit.Phase.RIPE;
        fruit.ticks = 0;
        world.setDirty();
        releaseDisplayId = -1;
        observedRelease = fruit;
        releaseLevel = level;
        releaseTick = null;
        return 1;
    }

    private static int fillInventory(ServerPlayer player) {
        if (!localTrial(player)) return 0;
        for (int i = 0; i < player.getInventory().items.size(); i++) {
            if (player.getInventory().items.get(i).isEmpty()) player.getInventory().items.set(i, new ItemStack(Items.STONE, 64));
        }
        player.containerMenu.broadcastChanges();
        return 1;
    }

    private static int uprightFruit(ServerPlayer player) {
        if (!localTrial(player) || !player.isCreative()) return 0;
        var level = player.serverLevel();
        var tree = matureFixture(player, new BlockPos(565, -60, 7), PalmSpecies.COCONUT, PalmGroveTrial.reviewSeed(0));
        if (tree == null) return 0;
        var socketCenter = PalmGeometry.trunkTip(tree.root, tree.shape, tree.form);
        for (Direction side : Direction.Plane.HORIZONTAL) ripe(level, PalmWorld.get(level), tree, socketCenter.relative(side));
        return 1;
    }

    private static PalmWorld.Planting matureFixture(ServerPlayer player, BlockPos root, PalmSpecies species, long seed) {
        var level = player.serverLevel();
        var world = PalmWorld.get(level);
        if (world.root(root) != null) return null;
        var shape = PalmGeometry.Shape.forPlanting(species, seed);
        var tree = new PalmWorld.Planting(UUID.randomUUID(), player.getUUID(), root, species, seed, shape);
        if (!PalmGrowth.change(level, world, tree, PalmGeometry.plan(species, root, shape, PalmGeometry.ADULT))) return null;
        tree.form = PalmGeometry.ADULT;
        tree.eligibleTicks = species.ticksForForm(tree.form);
        world.add(tree);
        return tree;
    }

    private static int sweepTrial(ServerPlayer player) {
        if (!localTrial(player) || !player.isCreative()) return 0;
        var tree = matureFixture(player, SWEEP_ROOT, PalmSpecies.COCONUT, PalmGroveTrial.reviewSeed(4));
        if (tree == null) return 0;
        var level = player.serverLevel();
        var world = PalmWorld.get(level);
        var center = PalmGeometry.trunkTip(tree.root, tree.shape, tree.form);
        for (Direction side : Direction.Plane.HORIZONTAL) ripe(level, world, tree, center.relative(side));
        var source = center.north();
        var foot = source.north(2).below();
        for (var rung : BlockPos.betweenClosed(new BlockPos(foot.getX(), tree.root.getY(), foot.getZ()), foot.above())) {
            level.setBlock(rung.north(), Blocks.OAK_PLANKS.defaultBlockState(), Block.UPDATE_ALL);
            level.setBlock(rung, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.SOUTH), Block.UPDATE_ALL);
        }
        var marker = tree.root.west(2);
        level.setBlock(marker, Blocks.WHITE_WOOL.defaultBlockState(), Block.UPDATE_ALL);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ItemRegistry.TWO_HANDED_AXE.get()));
        player.setGameMode(GameType.ADVENTURE);
        player.teleportTo(foot.getX()+.5, foot.getY()+.2, foot.getZ()+.48);
        player.lookAt(EntityAnchorArgument.Anchor.EYES, CoconutBlock.attachedCenter(source, Direction.NORTH, true));
        player.sendSystemMessage(net.minecraft.network.chat.Component.literal("Sweep seed " + tree.seed
                + ", root " + tree.root.toShortString() + ", ladder " + foot.toShortString()
                + ", fruit " + source.toShortString()));
        return 1;
    }

    private static int customTrial(ServerPlayer player) {
        if (!localTrial(player) || !player.isCreative()) return 0;
        var tree = matureFixture(player, CUSTOM_ROOT, PalmSpecies.COCONUT, PalmGroveTrial.reviewSeed(4));
        if (tree == null) return 0;
        var level = player.serverLevel();
        var world = PalmWorld.get(level);
        var center = PalmGeometry.trunkTip(tree.root, tree.shape, tree.form);
        for (Direction side : Direction.Plane.HORIZONTAL) ripe(level, world, tree, center.relative(side));
        var floor = center.north(3).below(4);
        for (var pos : BlockPos.betweenClosed(floor.north(2).west(), floor.east())) {
            level.setBlock(pos, Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        }
        level.setBlock(new BlockPos(center.getX()+3, -57, 3), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        player.getInventory().selected = 0;
        player.getInventory().setItem(0, new ItemStack(ItemRegistry.LADDER_ITEM.get()));
        player.getInventory().setItem(1, new ItemStack(ItemRegistry.TWO_HANDED_AXE.get()));
        player.getInventory().setItem(2, new ItemStack(WeaponRegistry.VIKING_SWORD.get()));
        player.setGameMode(GameType.ADVENTURE);
        player.teleportTo(floor.getX()+.5, floor.getY()+1, floor.getZ()-1.65);
        player.lookAt(EntityAnchorArgument.Anchor.EYES, Vec3.atBottomCenterOf(floor.above()));
        player.sendSystemMessage(net.minecraft.network.chat.Component.literal("Place the actual ladder on stone at "
                + floor.toShortString() + ". Crown " + center.toShortString()));
        return 1;
    }

    private static int sweepFall(ServerPlayer player, BlockPos root) {
        if (!localTrial(player)) return 0;
        var level = player.serverLevel();
        var world = PalmWorld.get(level);
        var tree = world.root(root);
        if (tree == null || !tree.planter.equals(player.getUUID())) return 0;
        var center = PalmGeometry.trunkTip(tree.root, tree.shape, tree.form);
        var fruit = world.fruitAt(center.east());
        if (fruit == null || fruit.phase != PalmFruit.Phase.RIPE) return 0;
        var regions = new ArrayList<>(RegionCache.all());
        regions.addFirst(region(tree.root.below(), "Tropical"));
        RegionCache.update(regions);
        level.setBlock(tree.root.below().south(), Blocks.WATER.defaultBlockState(), Block.UPDATE_ALL);
        if (!PalmSites.stall(level, tree).isEmpty()) return 0;
        fruit.ticks = PalmFruit.SHED_WINDOW - PalmGrowth.SAMPLE_TICKS;
        world.setDirty();
        level.scheduleTick(tree.root, level.getBlockState(tree.root).getBlock(), PalmGrowth.SAMPLE_TICKS);
        player.sendSystemMessage(net.minecraft.network.chat.Component.literal("Natural shed armed on the east fruit"));
        return 1;
    }

    private static int dwarfPair(ServerPlayer player) {
        if (!localTrial(player) || !player.isCreative()) return 0;
        BlockPos root = player.blockPosition().south(7);
        var a = matureFixture(player, root, PalmSpecies.DWARF_PALMETTO, 91L);
        var b = matureFixture(player, root.east(4), PalmSpecies.DWARF_PALMETTO, 117L);
        return a != null && b != null ? 1 : 0;
    }

    private static int nativeFallTrial(ServerPlayer player) {
        var level = player.serverLevel();
        if (!player.isCreative() || !level.getServer().isSingleplayer()
                || !level.getServer().getWorldData().getLevelName().startsWith("Tier 0 Palm")) return 0;
        var root = player.blockPosition().south(7);
        var world = PalmWorld.get(level);
        var shape = new PalmGeometry.Shape(Direction.NORTH, 8, 2, false, 0);
        var tree = new PalmWorld.Planting(UUID.randomUUID(), player.getUUID(), root, PalmSpecies.COCONUT, 0L, shape);
        var source = root.above(shape.height() - 3).north();
        if (!level.hasChunkAt(source) || !level.isEmptyBlock(source) || world.root(root) != null
                || !PalmGrowth.change(level, world, tree, PalmGeometry.plan(tree.species, root, tree.shape, PalmGeometry.ADULT))) return 0;
        tree.form = PalmGeometry.ADULT;
        tree.eligibleTicks = tree.species.ticksForForm(tree.form);
        world.add(tree);
        return PalmFruit.shed(level, world, ripe(level, world, tree, source)) ? 1 : 0;
    }

    private static int nativeLadderTrial(ServerPlayer player) {
        var level = player.serverLevel();
        if (!player.isCreative() || !level.getServer().isSingleplayer()
                || !level.getServer().getWorldData().getLevelName().startsWith("Tier 0 Palm")) return 0;
        var root = player.blockPosition().south(7);
        var shape = new PalmGeometry.Shape(Direction.NORTH, 8, 2, false, 0);
        var source = root.above(shape.height() - 3).north();
        var foot = source.north(2).below();
        var bottomLadder = new BlockPos(foot.getX(), root.getY(), foot.getZ());
        var tree = new PalmWorld.Planting(UUID.randomUUID(), player.getUUID(), root, PalmSpecies.COCONUT, 0L, shape);
        var world = PalmWorld.get(level);
        if (!level.hasChunkAt(source) || !level.isEmptyBlock(source) || world.root(root) != null) return 0;
        for (var rung : BlockPos.betweenClosed(bottomLadder, foot.above())) {
            if (!level.isEmptyBlock(rung) || !level.isEmptyBlock(rung.north())) return 0;
        }
        if (!PalmGrowth.change(level, world, tree, PalmGeometry.plan(tree.species, root, shape, PalmGeometry.ADULT))) return 0;
        tree.form = PalmGeometry.ADULT;
        tree.eligibleTicks = tree.species.ticksForForm(tree.form);
        world.add(tree);
        ripe(level, world, tree, source);
        for (var rung : BlockPos.betweenClosed(bottomLadder, foot.above())) {
            level.setBlock(rung.north(), Blocks.OAK_PLANKS.defaultBlockState(), Block.UPDATE_ALL);
            level.setBlock(rung, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.SOUTH), Block.UPDATE_ALL);
        }
        player.setGameMode(GameType.SURVIVAL);
        player.teleportTo(foot.getX()+.5, foot.getY()+.3, foot.getZ()+.48);
        player.lookAt(EntityAnchorArgument.Anchor.EYES, Vec3.atCenterOf(source).add(0,.12,0));
        return 1;
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 200)
    public static void legacyFruitTreeRoutes(GameTestHelper h) {
        GameplayHarvestGameTests.allFruitSpeciesScissorsAxeFruitAndAxeTreeUseOnePaidOutcome(h);
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 200)
    public static void legacyFruitTreesStillExhaustFertileSoil(GameTestHelper h) {
        FertileDirtLifecycleGameTests.eachRipeFruitClickSpendsOneUseAndFifthCleansUpTheTree(h);
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 200)
    public static void legacyHandRecipes(GameTestHelper h) {
        GameplayHandRecipeGameTests.everyBowlRecipeHandAndCountMergesFinalOutputAndConservesRemainders(h);
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 200)
    public static void legacyGrapeFellingDoesNotTriggerTreeKarma(GameTestHelper h) {
        GrapeVineAxeGameTests.severingAVineDropsNothingAndMintsNoWood(h);
    }

    @GameTest(template = TEMPLATE)
    public static void regionAndSubstrateGateEligibleGrowth(GameTestHelper h) {
        var level = h.getLevel();
        var root = h.absolutePos(new BlockPos(3, 3, 3));
        var soil = root.below();
        var player = ManagedResourceTestPlayers.survival(level, "PalmSite");
        var world = PalmWorld.get(level);
        var tree = plant(level, world, player, root, PalmSpecies.COCONUT);
        var old = RegionCache.all();
        try {
            level.setBlock(soil, Blocks.SAND.defaultBlockState(), Block.UPDATE_ALL);
            level.setBlock(soil.east(), Blocks.WATER.defaultBlockState(), Block.UPDATE_ALL);
            RegionCache.update(List.of(region(soil, "Ice")));
            PalmGrowth.tick(level, root);
            h.assertTrue(tree.eligibleTicks == 0, "ice region must pause the coconut clock");
            RegionCache.update(List.of(region(soil, "Tropical")));
            for (int seconds = 0; seconds < 30; seconds++) PalmGrowth.tick(level, root);
            h.assertTrue(tree.form == 1 && tree.eligibleTicks == 600, "warm hydrated sand must reach the spear at 600 eligible ticks");
            level.setBlock(soil, Blocks.DIRT.defaultBlockState(), Block.UPDATE_ALL);
            h.assertTrue(PalmSites.stall(level, tree).isEmpty(), "irrigated tropical loam should grow");
            var dwarf = new PalmWorld.Planting(UUID.randomUUID(), player.getUUID(), root, PalmSpecies.DWARF_PALMETTO, 4L, tree.shape);
            RegionCache.update(List.of(region(soil, "Temperate")));
            h.assertTrue(PalmSites.stall(level, dwarf).isEmpty(), "moist temperate loam should grow Dwarf Palmetto");
            level.setBlock(soil, Blocks.SAND.defaultBlockState(), Block.UPDATE_ALL);
            h.assertTrue(!PalmSites.stall(level, dwarf).isEmpty(), "exposed sand should stall Dwarf Palmetto");
            h.succeed();
        } finally {
            RegionCache.update(old);
        }
    }

    private static RegionData region(BlockPos soil, String climate) {
        return new RegionData("Palm fixture", climate, soil.getX(), soil.getX(), soil.getY(), soil.getY(),
                soil.getZ(), soil.getZ(), List.of());
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 150)
    public static void curvedGrowthPreservesClaimsAcrossChunks(GameTestHelper h) {
        var level = h.getLevel();
        var world = PalmWorld.get(level);
        var fixture = h.absolutePos(new BlockPos(2, 3, 2)).above(12);
        var root = fixture.east(15 - Math.floorMod(fixture.getX(), 16));
        level.getChunk(root);
        level.getChunk(root.east(8));
        var player = ManagedResourceTestPlayers.survival(level, "PalmCurve");
        long seed = PalmGroveTrial.reviewSeed(4);
        var shape = PalmGeometry.Shape.forPlanting(PalmSpecies.COCONUT, seed);
        var tree = new PalmWorld.Planting(UUID.randomUUID(), player.getUUID(), root, PalmSpecies.COCONUT, seed, shape);
        world.add(tree);
        var young = PalmGeometry.plan(tree.species, root, shape, 3);
        var adult = PalmGeometry.plan(tree.species, root, shape, PalmGeometry.ADULT);
        h.assertTrue(PalmGrowth.change(level, world, tree, young), "place initial lean");
        tree.form = 3;
        var tip = PalmGeometry.trunkTip(root, shape, PalmGeometry.ADULT);
        h.assertTrue(tip.equals(root.east(4).above(8)), "adult path must reach four over and eight up");
        h.assertTrue((tip.getX() >> 4) != (root.getX() >> 4), "fixture must cross a chunk boundary");
        var blocked = tip.below();
        level.setBlock(blocked, Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        h.assertTrue(!PalmGrowth.change(level, world, tree, adult) && tree.cells.equals(young),
                "obstruction cannot displace established claims");
        level.removeBlock(blocked, false);
        var box = new AABB(blocked);
        var house = new StructureRecord(UUID.randomUUID(), box, box, UUID.randomUUID(), "fixture",
                "Palm", null, 0, level.dimension());
        StructureRegionManager.registerStructure(house);
        try {
            h.assertTrue(!PalmGrowth.change(level, world, tree, adult) && tree.cells.equals(young),
                    "sideways growth must respect a protected claim");
        } finally {
            StructureRegionManager.unregisterStructure(house);
        }
        var unavailable = new LinkedHashMap<>(adult);
        BlockPos unloaded = root.east(16 * 40);
        h.assertTrue(!level.hasChunkAt(unloaded), "unloaded control unexpectedly active");
        unavailable.put(unloaded, adult.get(tip));
        h.assertTrue(!PalmGrowth.change(level, world, tree, unavailable) && tree.cells.equals(young),
                "unloaded cells cannot produce a partial growth transition");
        long start = System.nanoTime();
        h.assertTrue(PalmGrowth.change(level, world, tree, adult), "cross-chunk growth should resume once clear");
        long nanos = System.nanoTime() - start;
        tree.form = PalmGeometry.ADULT;
        h.assertTrue(young.entrySet().stream().filter(e -> e.getValue().is(PalmBlocks.COCONUT_TRUNK.get()))
                .allMatch(e -> e.getValue().equals(adult.get(e.getKey()))), "established stem is immutable");
        h.assertTrue(adult.keySet().stream().allMatch(p -> world.owner(p) == tree), "all occupied cells need the same owner");

        var oldRoot = root.south(14);
        level.getChunk(oldRoot);
        level.getChunk(oldRoot.east(8));
        var oldShape = new PalmGeometry.Shape(Direction.EAST, 10, 2, true, 0);
        var legacy = new PalmWorld.Planting(UUID.randomUUID(), player.getUUID(), oldRoot,
                PalmSpecies.COCONUT, seed, oldShape);
        var oldPlan = PalmGeometry.plan(legacy.species, oldRoot, oldShape, PalmGeometry.ADULT);
        var oldYoung = PalmGeometry.plan(legacy.species, oldRoot, oldShape, 3);
        h.assertTrue(PalmGrowth.change(level, world, legacy, oldYoung), "place initial legacy form");
        long oldStart = System.nanoTime();
        h.assertTrue(PalmGrowth.change(level, world, legacy, oldPlan), "place legacy straight footprint");
        long oldNanos = System.nanoTime()-oldStart;
        legacy.form = PalmGeometry.ADULT;
        world.add(legacy);
        var save = world.save(new CompoundTag(), level.registryAccess());
        for (var tag : save.getList("Trees", Tag.TAG_COMPOUND)) {
            var row = (CompoundTag) tag;
            if (row.getUUID("Identity").equals(legacy.id)) {
                for (String field : List.of("BendStart", "Reach", "FanHabit")) row.remove(field);
            }
        }
        var restored = PalmWorld.load(save, level.registryAccess());
        h.assertTrue(restored.root(root).shape.equals(shape) && restored.root(root).cells.equals(adult),
                "saved curve and exact ownership must survive decode");
        h.assertTrue(restored.root(oldRoot).shape.equals(oldShape) && restored.root(oldRoot).cells.equals(oldPlan)
                && restored.owner(oldRoot.above(8)) == restored.root(oldRoot), "pre-curve save must keep legacy stem and ownership");

        var oldRegions = RegionCache.all();
        try {
            RegionCache.update(List.of(region(root.below(), "Tropical")));
            level.setBlock(root.below(), Blocks.DIRT.defaultBlockState(), Block.UPDATE_ALL);
            level.setBlock(root.below().south(), Blocks.WATER.defaultBlockState(), Block.UPDATE_ALL);
            BlockPos socket = tip.east();
            var legacyRipe = ripe(level, world, tree, socket.below());
            legacyRipe.ticks = 71;
            var before = PalmWorld.load(world.save(new CompoundTag(), level.registryAccess()), level.registryAccess());
            h.assertTrue(before.fruitAt(socket.below()).id.equals(legacyRipe.id), "old socket must decode before upgrading");
            level.setBlock(socket, Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
            PalmFruit.tickTree(level, world, tree);
            h.assertTrue(world.fruitAt(socket.below()) == legacyRipe && level.getBlockState(socket).is(Blocks.STONE),
                    "blocked crown migration must preserve the ripe fruit and the obstructing block");
            level.setBlock(socket, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            PalmFruit.tickTree(level, world, tree);
            var fruit = world.fruitAt(socket);
            h.assertTrue(fruit == legacyRipe && fruit.phase == PalmFruit.Phase.RIPE && fruit.ticks >= 71
                    && world.fruitAt(socket.below()) == null && level.getBlockState(socket).getValue(CoconutBlock.UPPER)
                    && world.fruitAt(root.above(shape.height()-3).north()) == null,
                    "fruit relocation must follow the shifted crown and preserve the same ripe identity and age");
            var after = PalmWorld.load(world.save(new CompoundTag(), level.registryAccess()), level.registryAccess());
            h.assertTrue(PalmFruit.attached(after, after.root(root)).size() == 4
                            && after.fruitAt(socket).id.equals(legacyRipe.id),
                    "all four moved fruit and their identity must survive another save and load");
            BlockPos distantLadder = socket.east(6).below();
            level.setBlock(distantLadder.east(), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
            level.setBlock(distantLadder, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.WEST), Block.UPDATE_ALL);
            aim(player, distantLadder, Vec3.atCenterOf(socket));
            player.setOnGround(false);
            PalmEvents.sampleLadder(player);
            PalmEvents.sampleLadder(player);
            h.assertTrue(PalmEvents.onStationaryLadder(player) && !player.canInteractWithBlock(socket, 0.0D),
                    "reach control must be stationary on a ladder outside normal reach");
            h.assertTrue(!PalmFruit.harvest(level, player, socket) && world.fruitAt(socket) == fruit,
                    "distant ladder must not claim ripe fruit from the displaced crown");
        } finally {
            RegionCache.update(oldRegions);
        }
        var axe = new ItemStack(ItemRegistry.TWO_HANDED_AXE.get());
        axe.set(DataComponents.CAN_BREAK, ExtractionToolPredicates.predicateFor(axe));
        player.setGameMode(GameType.ADVENTURE);
        player.setItemInHand(InteractionHand.MAIN_HAND, axe);
        aim(player, root.north(2), Vec3.atCenterOf(root));
        player.gameMode.destroyBlock(root);
        h.assertTrue(world.root(root) == null && level.isEmptyBlock(root) && world.root(oldRoot) == legacy,
                "Adventure axe must fell the curved palm and preserve an independent neighbor");
        System.out.printf("Palm stage 3 to 5 synchronous observation legacy %d to %d cells %.3f ms, curved %d to %d cells %.3f ms%n",
                oldYoung.size(), oldPlan.size(), oldNanos / 1e6, young.size(), adult.size(), nanos / 1e6);
        h.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void seededGroveDistribution(GameTestHelper h) {
        var random = net.minecraft.util.RandomSource.create(741903L);
        int[] counts = new int[5];
        int[] habits = new int[4];
        for (int i = 0; i < 10_000; i++) {
            long seed = random.nextLong();
            var shape = PalmGeometry.Shape.forPlanting(PalmSpecies.COCONUT, seed);
            h.assertTrue(shape.equals(PalmGeometry.Shape.forPlanting(PalmSpecies.COCONUT, seed)), "seed replay drift");
            h.assertTrue(shape.height() >= 7 && shape.height() <= 10, "height budget drift");
            counts[shape.reach()]++;
            habits[PalmGeometry.Shape.forPlanting(PalmSpecies.DWARF_PALMETTO, seed).fanHabit()]++;
        }
        h.assertTrue(counts[0] > 5000 && counts[0] < 5500 && counts[3]+counts[4] > 650
                && counts[3]+counts[4] < 950 && habits[0] == 0, "art weight drift");
        System.out.println("Palm 10000 seed reach " + java.util.Arrays.toString(counts)
                + " dwarf habits " + java.util.Arrays.toString(habits)
                + " selected " + PalmGroveTrial.reviewSeed(0) + "/" + PalmGroveTrial.reviewSeed(2)
                + "/" + PalmGroveTrial.reviewSeed(4));
        h.succeed();
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 160)
    public static void fellingUsesActualWoodCoursesAndRecoversGroundPayout(GameTestHelper h) {
        var level = h.getLevel();
        var world = PalmWorld.get(level);
        var player = ManagedResourceTestPlayers.survival(level, "PalmWood");
        var root = h.absolutePos(new BlockPos(3, 3, 3)).above(13);
        level.setBlock(root.below(), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        var upright = new PalmGeometry.Shape(Direction.EAST, 8, 2, false, 0);
        var swept = new PalmGeometry.Shape(Direction.EAST, 8, 2, false, 0, 2, 2, 0);
        var dwarf = PalmGeometry.Shape.forPlanting(PalmSpecies.DWARF_PALMETTO, 117);
        var species = PalmSpecies.COCONUT;
        var tree = new PalmWorld.Planting(UUID.randomUUID(), player.getUUID(), root, species, 42, upright);
        var base = PalmGeometry.plan(species, root, upright, 0);
        var oneCourse = new LinkedHashMap<>(base);
        oneCourse.put(root.above(), PalmBlocks.COCONUT_TRUNK.get().form(Direction.EAST, 0));
        var plans = List.of(base, oneCourse, PalmGeometry.plan(species, root, upright, 3),
                PalmGeometry.plan(PalmSpecies.DWARF_PALMETTO, root, dwarf, PalmGeometry.ADULT),
                PalmGeometry.plan(species, root, upright, PalmGeometry.ADULT), PalmGeometry.plan(species, root, swept, PalmGeometry.ADULT));
        int[] woodCounts = {0, 1, 2, 0, 6, 6};
        world.add(tree);
        for (int i = 0; i < plans.size(); i++) {
            h.assertTrue(PalmGrowth.change(level, world, tree, plans.get(i)), "test control footprint " + i);
            h.assertTrue(PalmFelling.woodCourses(level, tree) == woodCounts[i], "wood course count for fixture " + i);
        }
        tree.form = PalmGeometry.ADULT;
        var axe = new ItemStack(ItemRegistry.TWO_HANDED_AXE.get());
        axe.set(DataComponents.CAN_BREAK, ExtractionToolPredicates.predicateFor(axe));
        player.setGameMode(GameType.ADVENTURE);
        for (int i = 0; i < player.getInventory().items.size(); i++) player.getInventory().items.set(i, new ItemStack(Items.STONE, 64));
        player.setItemInHand(InteractionHand.MAIN_HAND, axe);
        aim(player, root.north(2), Vec3.atCenterOf(root));
        var denied = new net.neoforged.neoforge.event.level.BlockEvent.BreakEvent(level, root, level.getBlockState(root), player);
        denied.setCanceled(true);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(denied);
        h.assertTrue(world.root(root) == tree && groundItems(level, root).isEmpty(), "an already canceled cut cannot pay");

        var completedState = level.getBlockState(root);
        player.gameMode.destroyBlock(root);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(
                new net.neoforged.neoforge.event.level.BlockEvent.BreakEvent(level, root, completedState, player));
        h.assertTrue(world.root(root) == null && groundItems(level, root).isEmpty()
                        && PalmWorld.durableGroundCuts(level).contains(tree.id), "removal must durably record one payout before projection");
        var restored = PalmWorld.load(world.save(new CompoundTag(), level.registryAccess()), level.registryAccess());
        var cut = restored.groundCuts().stream().filter(entry -> entry.id().equals(tree.id)).findFirst().orElseThrow();
        var first = PalmFelling.project(level, cut);
        h.assertTrue(first.size() == 2 && PalmFelling.project(level, cut).equals(first)
                        && restored.root(root) == null && !restored.promisedToInventory(tree.id), "reload projection must reuse staged UUIDs");
        h.runAfterDelay(4, () -> {
            var drops = groundItems(level, root);
            h.assertTrue(drops.size() == 2 && drops.stream().noneMatch(ItemEntity::isNoGravity)
                            && drops.stream().filter(item -> item.getItem().is(PalmBlocks.PALM_WOOD_LOG.get()))
                            .mapToInt(item -> item.getItem().getCount()).sum() == 6,
                    "swept six-course trunk must produce six physical logs plus its sapling stack");
            pickItems(player, drops);
            h.assertTrue(drops.stream().noneMatch(ItemEntity::isRemoved) && !world.hasGroundCut(tree.id),
                    "full inventory must leave the resolved payout on the ground");
            player.getInventory().items.set(1, ItemStack.EMPTY);
            player.getInventory().items.set(2, ItemStack.EMPTY);
            pickItems(player, drops);
            h.assertTrue(drops.stream().allMatch(ItemEntity::isRemoved)
                            && player.getInventory().countItem(PalmBlocks.PALM_WOOD_LOG.get()) == 6,
                    "later collection must pay exactly the original six logs");
            h.succeed();
        });
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 150)
    public static void fourCoconutsAcrossAllHarvestRoutes(GameTestHelper h) {
        conserveFourCoconuts(h, false);
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 150)
    public static void fourCoconutsUsingActualUltimaCraftLadder(GameTestHelper h) {
        conserveFourCoconuts(h, true);
    }

    private static void conserveFourCoconuts(GameTestHelper h, boolean custom) {
        var level = h.getLevel();
        var picker = ManagedResourceTestPlayers.survival(level, custom ? "CustomPalmPicker" : "PalmPicker");
        var second = ManagedResourceTestPlayers.survival(level, custom ? "CustomPalmOther" : "PalmSecond");
        var root = h.absolutePos(new BlockPos(3, 3, 3));
        var world = PalmWorld.get(level);
        var tree = plant(level, world, picker, root, PalmSpecies.COCONUT);
        var one = ripe(level, world, tree, root.west().above(4), custom);
        var two = ripe(level, world, tree, root.east().above(4), custom);
        var three = ripe(level, world, tree, root.north().above(4));
        var four = ripe(level, world, tree, root.south().above(4));

        BlockPos ladder = one.position.west(2).below();
        Vec3 target = CoconutBlock.attachedCenter(one.position, Direction.WEST, custom);
        if (custom) {
            var foundation = ladder.below(2);
            level.setBlock(foundation, Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
            for (int i = 0; i < 3; i++) {
                var cell = foundation.above(i + 1);
                if (level.getBlockState(cell).is(Blocks.BARRIER)) level.setBlock(cell, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            }
            var item = new ItemStack(ItemRegistry.LADDER_ITEM.get());
            item.set(DataComponents.CAN_PLACE_ON, new AdventureModePredicate(
                    List.of(new BlockPredicate(Optional.empty(), Optional.empty(), Optional.empty())), true));
            picker.setGameMode(GameType.ADVENTURE);
            picker.setItemInHand(InteractionHand.MAIN_HAND, item);
            aim(picker, ladder.east(), Vec3.atCenterOf(foundation));
            picker.setYRot(90);
            var hit = new BlockHitResult(Vec3.atBottomCenterOf(foundation.above()), Direction.UP, foundation, false);
            picker.gameMode.useItemOn(picker, level, item, InteractionHand.MAIN_HAND, hit);
            var block = BlockRegistry.LADDER.get();
            for (int i = 0; i < 3; i++) {
                h.assertTrue(level.getBlockState(foundation.above(i + 1))
                                .equals(block.stateFor(Direction.EAST, block.cells().get(i))),
                        "Adventure placement must consume one item and place all three east-facing parts");
            }
            h.assertTrue(item.isEmpty(), "placement must consume one custom ladder");
        } else {
            level.setBlock(ladder.west(), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
            level.setBlock(ladder, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.EAST), Block.UPDATE_ALL);
        }
        aim(picker, custom ? ladder.east() : ladder, target);
        picker.setOnGround(true);
        PalmEvents.sampleLadder(picker);
        PalmEvents.sampleLadder(picker);
        h.assertTrue(!PalmFruit.harvest(level, picker, one.position), "grounded player could pick");
        standForPick(picker, ladder, target, custom);
        PalmEvents.sampleLadder(picker);
        picker.setPos(picker.getX(), picker.getY() + 0.12D, picker.getZ());
        h.assertTrue(!PalmFruit.harvest(level, picker, one.position), "moving player could pick");
        standForPick(picker, ladder, target, custom);
        PalmEvents.sampleLadder(picker);
        PalmEvents.sampleLadder(picker);
        h.assertTrue(PalmEvents.onStationaryLadder(picker), "stationary player must be on the placed ladder");
        for (int i = 0; i < picker.getInventory().items.size(); i++) {
            picker.getInventory().items.set(i, new ItemStack(Items.STONE, 64));
        }
        click(picker, one.position);
        h.assertTrue(world.fruitAt(one.position) == one, "full inventory must leave the ripe fruit attached");
        picker.getInventory().clearContent();
        picker.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_AXE));
        click(picker, one.position);
        h.assertTrue(count(picker) == 1 && world.fruitAt(one.position) == null, "ladder click must claim one coconut");
        standForPick(second, ladder, target, custom);
        PalmEvents.sampleLadder(second);
        PalmEvents.sampleLadder(second);
        h.assertTrue(!PalmFruit.harvest(level, second, one.position) && count(second) == 0, "duplicate pick paid twice");

        BlockPos rest = two.source.below(4);
        // The reused GameTest template adds a barrier roof between the ripe fruit and the bed.
        for (int drop = 1; drop <= 3; drop++) {
            BlockPos cell = two.source.below(drop);
            if (level.getBlockState(cell).is(Blocks.BARRIER)) level.setBlock(cell, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        }
        level.setBlock(rest.below(2), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(rest.below(), Blocks.SAND.defaultBlockState(), Block.UPDATE_ALL);
        h.assertTrue(PalmFruit.shed(level, world, two), "coconut did not shed above sand");
        if (custom) {
            Vec3 origin = CoconutBlock.attachedCenter(two.source, Direction.EAST, true);
            h.assertTrue(two.visual.saveWithoutId(new CompoundTag()).getCompound("block_state")
                            .equals(net.minecraft.nbt.NbtUtils.writeBlockState(PalmFruit.restingState(two)))
                            && two.visual.position().add(CoconutBlock.RESTING_CENTER).distanceToSqr(origin) < 1.0e-10,
                    "the first display must use the resting body at the exact attached origin");
            PalmFruit.tickFall(level, world, two);
            Vec3 firstMotion = two.visual.position().add(CoconutBlock.RESTING_CENTER);
            h.assertTrue(firstMotion.y < origin.y && firstMotion.x == origin.x && firstMotion.z == origin.z,
                    "first downward motion must stay at the exact lateral attachment");
        }
        var load = PalmWorld.load(world.save(new CompoundTag(), level.registryAccess()), level.registryAccess());
        h.assertTrue(load.fruitAt(two.source) == null && load.fallingFruit(two.id), "in-flight identity failed round trip");

        var unrelated = PalmBlocks.COCONUT_TRUNK.get().defaultBlockState();
        level.setBlock(root.west(2), unrelated, Block.UPDATE_ALL);
        picker.setGameMode(GameType.SURVIVAL);
        aim(picker, root.north(2), Vec3.atCenterOf(root));
        picker.gameMode.destroyBlock(root);
        h.assertTrue(world.root(root) == null && level.isEmptyBlock(root), "completed vanilla axe break must fell the base");
        h.assertTrue(level.getBlockState(root.west(2)).equals(unrelated), "felling removed an unowned matching block");
        h.assertTrue(count(picker) == 1 && two.phase == PalmFruit.Phase.FALLING, "felling must preserve the fall and leave inventory alone");

        h.runAfterDelay(45, () -> {
            var drops = groundItems(level, root);
            h.assertTrue(drops.stream().filter(item -> item.getItem().is(PalmBlocks.WHOLE_COCONUT.get()))
                            .mapToInt(item -> item.getItem().getCount()).sum() == 2 && count(picker) == 1,
                    "exactly two ripe coconuts must wait on the ground");
            pickItems(picker, drops);
            h.assertTrue(count(picker) == 3, "collecting felling drops should bring the count to three");
            h.assertTrue(two.phase == PalmFruit.Phase.RESTING && two.position.equals(rest), "detached fruit did not settle on sand");
            h.assertTrue(two.visual == null && level.getBlockState(rest).equals(PalmFruit.restingState(two))
                            && PalmFruit.represents(level, rest, two),
                    "landing must retire the server display and preserve the identical fruit in the harvestable ground block");
            var copy = PalmWorld.load(world.save(new CompoundTag(), level.registryAccess()), level.registryAccess());
            h.assertTrue(copy.fruitAt(rest) != null && copy.fruitAt(rest).id.equals(two.id), "resting identity failed round trip");
            aim(picker, rest.south(2), Vec3.atBottomCenterOf(rest).add(0, .22D, 0));
            click(picker, rest);
            h.assertTrue(count(picker) == 4 && count(second) == 0, "expected exactly four whole coconuts");
            h.assertTrue(PlayerDataStore.hasDeliveryProof(picker, one.id) && PlayerDataStore.hasDeliveryProof(picker, two.id)
                    && !PlayerDataStore.hasDeliveryProof(picker, three.id) && !PlayerDataStore.hasDeliveryProof(picker, four.id),
                    "only the ladder and resting-block routes may create inventory receipts");
            var collected = PalmWorld.load(world.save(new CompoundTag(), level.registryAccess()), level.registryAccess());
            h.assertTrue(collected.fruitAt(one.source) == null && collected.fruitAt(rest) == null && !collected.fallingFruit(two.id)
                            && PlayerDataStore.deliveryProofIsOnDisk(picker, one.id) && PlayerDataStore.deliveryProofIsOnDisk(picker, two.id),
                    "collected fruit must be absent from the saved world with both payouts durably recorded");
            h.assertTrue(picker.getInventory().countItem(PalmBlocks.COCONUT_SAPLING.get()) >= 1, "missing separate sapling");
            picker.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(WeaponRegistry.VIKING_SWORD.get()));
            var inventory = picker.getInventory();
            int coconutSlot = inventory.findSlotMatchingItem(new ItemStack(PalmBlocks.WHOLE_COCONUT.get()));
            picker.setItemInHand(InteractionHand.OFF_HAND, inventory.removeItem(coconutSlot, 1));
            aim(picker, rest.south(2), Vec3.atCenterOf(rest.below()));
            air(picker, InteractionHand.MAIN_HAND);
            h.assertTrue(count(picker) == 4, "a targeted block must leave the husk intact");
            lookAtSky(picker);
            usePacket(picker, InteractionHand.MAIN_HAND, 1);
            usePacket(picker, InteractionHand.MAIN_HAND, 1);
            air(picker, InteractionHand.OFF_HAND);
            h.assertTrue(count(picker) == 3 && picker.getOffhandItem().is(PalmBlocks.DEHUSKED_COCONUT.get())
                    && inventory.countItem(PalmBlocks.SPLIT_COCONUT.get()) == 0, "first press must stop at one brown nut");
            releaseUse(picker);
            air(picker, InteractionHand.MAIN_HAND);
            h.assertTrue(count(picker) == 3 && picker.getOffhandItem().isEmpty()
                    && inventory.countItem(PalmBlocks.SPLIT_COCONUT.get()) == 1, "second press must produce one split coconut");
            picker.getFoodData().setFoodLevel(10);
            int fleshSlot = inventory.findSlotMatchingItem(new ItemStack(PalmBlocks.SPLIT_COCONUT.get()));
            var flesh = inventory.removeItem(fleshSlot, 1);
            flesh.finishUsingItem(level, picker);
            h.assertTrue(flesh.isEmpty() && picker.getFoodData().getFoodLevel() == 13, "split coconut must feed the player");
            h.succeed();
        });
    }

    @GameTest(template = TEMPLATE)
    public static void coconutUsePreservesStacksAndSurvivesSave(GameTestHelper h) {
        var level = h.getLevel();
        var player = ManagedResourceTestPlayers.survival(level, "PalmKitchen");
        var inventory = player.getInventory();
        lookAtSky(player);
        var sword = new ItemStack(WeaponRegistry.VIKING_SWORD.get());
        var whole = PalmBlocks.WHOLE_COCONUT.get();
        var brown = PalmBlocks.DEHUSKED_COCONUT.get();
        var split = PalmBlocks.SPLIT_COCONUT.get();
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STICK));
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(whole, 2));
        air(player, InteractionHand.MAIN_HAND);
        h.assertTrue(player.getOffhandItem().getCount() == 2, "non-sword de-husked a coconut");
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(whole));
        player.setItemInHand(InteractionHand.OFF_HAND, sword);
        air(player, InteractionHand.MAIN_HAND);
        air(player, InteractionHand.OFF_HAND);
        h.assertTrue(player.getMainHandItem().is(whole) && player.getOffhandItem().is(sword.getItem()), "reversed hands changed an item");

        for (int i = 0; i < inventory.items.size(); i++) inventory.items.set(i, new ItemStack(Items.STONE, 64));
        player.setItemInHand(InteractionHand.MAIN_HAND, sword);
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(whole, 2));
        air(player, InteractionHand.OFF_HAND);
        air(player, InteractionHand.MAIN_HAND);
        h.assertTrue(player.getOffhandItem().is(whole) && player.getOffhandItem().getCount() == 2
                && sword.getDamageValue() == 0, "full inventory spent a whole input or damaged the sword");
        releaseUse(player);
        int free = (inventory.selected + 1) % inventory.items.size();
        inventory.items.set(free, ItemStack.EMPTY);
        air(player, InteractionHand.OFF_HAND);
        h.assertTrue(player.getOffhandItem().is(whole) && player.getOffhandItem().getCount() == 2,
                "offhand callback spent the whole coconut before the main hand");
        air(player, InteractionHand.MAIN_HAND);
        air(player, InteractionHand.MAIN_HAND);
        h.assertTrue(player.getOffhandItem().is(whole) && player.getOffhandItem().getCount() == 1
                && inventory.countItem(brown) == 1, "stacked de-husking should preserve the remainder and insert one shell");

        var saved = inventory.removeItem(free, 1).save(level.registryAccess());
        var loaded = ItemStack.parse(level.registryAccess(), saved).orElseThrow();
        h.assertTrue(loaded.is(brown) && loaded.getCount() == 1 && loaded.get(DataComponents.FOOD) == null,
                "saved intermediate changed item identity or became edible");
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STICK));
        player.setItemInHand(InteractionHand.OFF_HAND, loaded);
        player.getFoodData().setFoodLevel(10);
        air(player, InteractionHand.OFF_HAND);
        h.assertTrue(!player.isUsingItem() && player.getFoodData().getFoodLevel() == 10, "intact shell was edible");

        player.setItemInHand(InteractionHand.MAIN_HAND, sword);
        player.setItemInHand(InteractionHand.OFF_HAND, loaded.copyWithCount(2));
        inventory.items.set(free, new ItemStack(Items.STONE, 64));
        releaseUse(player);
        air(player, InteractionHand.MAIN_HAND);
        h.assertTrue(player.getOffhandItem().is(brown) && player.getOffhandItem().getCount() == 2
                && sword.getDamageValue() == 0, "full inventory spent a shell or damaged the sword");
        releaseUse(player);
        inventory.items.set(free, ItemStack.EMPTY);
        air(player, InteractionHand.MAIN_HAND);
        air(player, InteractionHand.OFF_HAND);
        air(player, InteractionHand.MAIN_HAND);
        h.assertTrue(player.getOffhandItem().is(brown) && player.getOffhandItem().getCount() == 1
                && inventory.countItem(split) == 1, "stacked splitting should preserve the remainder and create one edible item");
        releaseUse(player);
        player.setItemInHand(InteractionHand.MAIN_HAND, inventory.removeItem(free, 1));
        player.getFoodData().setFoodLevel(20);
        air(player, InteractionHand.MAIN_HAND);
        h.assertTrue(!player.isUsingItem(), "split coconut started eating at full hunger");
        player.getFoodData().setFoodLevel(10);
        air(player, InteractionHand.MAIN_HAND);
        h.assertTrue(player.isUsingItem(), "split coconut failed to start ordinary food use when hungry");
        h.succeed();
    }

    private static void air(ServerPlayer player, InteractionHand hand) {
        player.gameMode.useItem(player, player.level(), player.getItemInHand(hand), hand);
    }

    private static void usePacket(ServerPlayer player, InteractionHand hand, int sequence) {
        player.connection.handleUseItem(new ServerboundUseItemPacket(hand, sequence, player.getYRot(), player.getXRot()));
    }

    private static void lookAtSky(ServerPlayer player) {
        var skyView = player.serverLevel().getSharedSpawnPos().above(12);
        aim(player, skyView, Vec3.atBottomCenterOf(skyView).add(0, 8, 0));
    }

    private static void releaseUse(ServerPlayer player) {
        BowlEmptyingPressNetwork.handleRelease(BowlEmptyingPressNetwork.ReleasePayload.INSTANCE, player);
    }

    @GameTest(template = TEMPLATE)
    public static void palmettoClearanceSaveAndReplantRecorder(GameTestHelper h) {
        var level = h.getLevel();
        var player = ManagedResourceTestPlayers.survival(level, "PalmPlanter");
        var root = h.absolutePos(new BlockPos(3, 3, 3));
        var world = PalmWorld.get(level);
        var tree = plant(level, world, player, root, PalmSpecies.DWARF_PALMETTO);
        var next = PalmGeometry.plan(tree.species, root, tree.shape, PalmGeometry.ADULT);
        BlockPos blocked = next.keySet().stream().filter(pos -> !pos.equals(root)).findFirst().orElseThrow();
        level.setBlock(blocked, Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        h.assertTrue(!PalmGrowth.change(level, world, tree, next) && tree.cells.size() == 1
                && level.getBlockState(blocked).is(Blocks.STONE), "clearance must preserve the prior form");
        level.setBlock(blocked, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        h.assertTrue(PalmGrowth.change(level, world, tree, next), "palmetto should widen after clearing the obstacle");
        tree.form = PalmGeometry.ADULT;
        world.recordEstablishment(tree);
        world.recordEstablishment(tree);
        var saved = world.save(new CompoundTag(), level.registryAccess());
        var copy = PalmWorld.load(saved, level.registryAccess()).root(root);
        h.assertTrue(copy != null && copy.shape.equals(tree.shape) && copy.cells.equals(tree.cells), "saved geometry changed");
        long awards = saved.getList("Establishments", Tag.TAG_COMPOUND).stream()
                .map(CompoundTag.class::cast).filter(row -> row.getUUID("Identity").equals(tree.id)
                        && row.getUUID("Planter").equals(player.getUUID()) && row.getBoolean("Fame") && row.getBoolean("Karma")).count();
        h.assertTrue(awards == 1, "replanting reward was not idempotent");
        aim(player, root.north(2), Vec3.atCenterOf(root));
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ItemRegistry.TWO_HANDED_AXE.get()));
        player.gameMode.destroyBlock(root);
        PalmFelling.settle(level, world);
        h.assertTrue(player.getInventory().countItem(PalmBlocks.PALMETTO_SAPLING.get()) == 0,
                "felling must leave the same-species seed on the ground");
        pickItems(player, groundItems(level, root));
        h.assertTrue(level.isEmptyBlock(root) && world.root(root) == null
                && player.getInventory().countItem(PalmBlocks.PALMETTO_SAPLING.get()) >= 1 && count(player) == 0,
                "two-handed axe should fell a palmetto for its own saplings");
        var inventory = player.getInventory();
        int seedSlot = inventory.findSlotMatchingItem(new ItemStack(PalmBlocks.PALMETTO_SAPLING.get()));
        var replanted = plant(level, world, player, root, inventory.removeItem(seedSlot, 1));
        h.assertTrue(replanted.species == PalmSpecies.DWARF_PALMETTO && replanted.planter.equals(player.getUUID())
                && !replanted.id.equals(tree.id), "replant must retain species and receive its own planting identity");
        h.succeed();
    }

    private static PalmWorld.Planting plant(ServerLevel level, PalmWorld world, ServerPlayer player, BlockPos root, PalmSpecies species) {
        return plant(level, world, player, root, new ItemStack(PalmBlocks.sapling(species)));
    }

    private static PalmWorld.Planting plant(ServerLevel level, PalmWorld world, ServerPlayer player, BlockPos root, ItemStack seed) {
        level.setBlock(root.below(), Blocks.DIRT.defaultBlockState(), Block.UPDATE_ALL);
        player.setItemInHand(InteractionHand.MAIN_HAND, seed);
        aim(player, root.north(2), Vec3.atCenterOf(root.below()));
        var hit = new BlockHitResult(Vec3.atBottomCenterOf(root), Direction.UP, root.below(), false);
        player.gameMode.useItemOn(player, level, seed, InteractionHand.MAIN_HAND, hit);
        var tree = world.root(root);
        if (tree == null || !seed.isEmpty()) throw new IllegalStateException("sapling placement failed");
        return tree;
    }

    private static PalmFruit.Coconut ripe(ServerLevel level, PalmWorld world, PalmWorld.Planting tree, BlockPos pos) {
        return ripe(level, world, tree, pos, PalmGeometry.trunkTip(tree.root, tree.shape, tree.form).getY() == pos.getY());
    }

    private static PalmFruit.Coconut ripe(ServerLevel level, PalmWorld world, PalmWorld.Planting tree, BlockPos pos, boolean upper) {
        var fruit = new PalmFruit.Coconut(UUID.randomUUID(), tree.id, tree.planter, tree.root, pos);
        fruit.phase = PalmFruit.Phase.RIPE;
        BlockPos center = PalmGeometry.trunkTip(tree.root, tree.shape, tree.form);
        Direction side = pos.getX() != center.getX() ? (pos.getX() > center.getX() ? Direction.EAST : Direction.WEST)
                : pos.getZ() > center.getZ() ? Direction.SOUTH : Direction.NORTH;
        var state = PalmFruit.attachedState(side, 1, upper);
        if (!PalmFruit.project(level, world, fruit, pos, state)) throw new IllegalStateException("fixture fruit projection failed");
        world.addFruit(fruit);
        world.setClaim(tree, pos, state);
        return fruit;
    }

    private static void aim(ServerPlayer player, BlockPos feet, Vec3 target) {
        player.setPos(feet.getX() + .5D, feet.getY(), feet.getZ() + .5D);
        look(player, target);
    }

    private static void standForPick(ServerPlayer player, BlockPos ladder, Vec3 target, boolean custom) {
        if (custom) {
            player.setPos(ladder.getX() + .69, ladder.getY() + .375, ladder.getZ() + .5);
            player.setOnGround(true);
            look(player, target);
        } else {
            aim(player, ladder, target);
            player.setOnGround(false);
        }
    }

    private static void look(ServerPlayer player, Vec3 target) {
        player.lookAt(EntityAnchorArgument.Anchor.EYES, target);
        player.setOldPosAndRot();
    }

    private static void click(ServerPlayer player, BlockPos target) {
        var ray = player.pick(player.blockInteractionRange(), 1.0F, false);
        if (!(ray instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK || !hit.getBlockPos().equals(target)) {
            throw new IllegalStateException("Fixture ray missed " + target + " with " + ray);
        }
        player.gameMode.useItemOn(player, player.serverLevel(), player.getMainHandItem(), InteractionHand.MAIN_HAND, hit);
    }

    private static int count(ServerPlayer player) {
        return player.getInventory().countItem(PalmBlocks.WHOLE_COCONUT.get());
    }

    private static List<ItemEntity> groundItems(ServerLevel level, BlockPos root) {
        return level.getEntitiesOfClass(ItemEntity.class, new AABB(root).inflate(4));
    }

    private static void pickItems(ServerPlayer player, List<ItemEntity> items) {
        for (var item : items) {
            item.setPickUpDelay(0);
            item.playerTouch(player);
        }
    }
}
