package com.seggellion.britannia_mod.palm;

import com.seggellion.britannia_mod.block.FarmingBlock;
import com.seggellion.britannia_mod.block.entity.FarmingBlockEntity;
import com.seggellion.britannia_mod.client.RegionCache;
import com.seggellion.britannia_mod.gametest.ManagedResourceTestPlayers;
import com.seggellion.britannia_mod.registry.BlockRegistry;
import com.seggellion.britannia_mod.registry.ItemRegistry;
import com.seggellion.britannia_mod.resource.extraction.ExtractionToolPredicates;
import com.seggellion.britannia_mod.structure.StructureRecord;
import com.seggellion.britannia_mod.structure.StructureRegionManager;
import com.seggellion.britannia_mod.util.RegionData;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@GameTestHolder("britannia_palm_tier1")
@PrefixGameTestTemplate(false)
public final class PalmTier1GameTests {
    private static final String TEMPLATE = "appliance_empty";
    private static final List<PalmSpecies> BATCH = List.of(PalmSpecies.ARECA, PalmSpecies.BISMARCKIA, PalmSpecies.SPINDLE);

    private PalmTier1GameTests() {}

    @GameTest(template = TEMPLATE, timeoutTicks = 120, skyAccess = true, batch = "palm-b1")
    public static void ordinaryAdventureGrowthSaveFellingAndReplant(GameTestHelper h) {
        exerciseLifecycle(h, BATCH, "PalmB1Planter", 104);
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 120, skyAccess = true, batch = "palm-b2")
    public static void b2AdventureSitesGrowthSaveFellingAndReplant(GameTestHelper h) {
        var batch = Arrays.stream(PalmSpecies.values()).filter(PalmSpecies::batch2).toList();
        h.assertTrue(batch.size() == 5, "B2 must contain exactly five fan palms");
        exerciseLifecycle(h, batch, "PalmB2Planter", 120);
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 160, skyAccess = true, batch = "palm-b3")
    public static void b3AdventureSitesGrowthSaveFellingAndReplant(GameTestHelper h) {
        var batch = Arrays.stream(PalmSpecies.values()).filter(PalmSpecies::batch3).toList();
        h.assertTrue(batch.size() == 6, "B3 must contain exactly the six solitary fan palms");
        exerciseLifecycle(h, batch, "PalmB3Planter", 182);
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 120, skyAccess = true, batch = "palm-b3")
    public static void b3ProtectedCrownAndAdjacentOwnership(GameTestHelper h) {
        exerciseClumpRights(h, PalmSpecies.CALIFORNIA_FAN, 200, 3);
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 160, skyAccess = true, batch = "palm-b4")
    public static void b4AdventureSitesGrowthSaveFellingAndReplant(GameTestHelper h) {
        var batch = Arrays.stream(PalmSpecies.values()).filter(PalmSpecies::batch4).toList();
        h.assertTrue(batch.size() == 5, "B4 must contain five feather palms");
        exerciseLifecycle(h, batch, "PalmB4Planter", 218);
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 120, skyAccess = true, batch = "palm-b4")
    public static void b4ProtectedCrownAndAdjacentOwnership(GameTestHelper h) {
        exerciseClumpRights(h, PalmSpecies.CANARY_ISLAND_DATE, 240, 3);
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 160, skyAccess = true, batch = "palm-b5")
    public static void b5AdventureSitesGrowthSaveFellingAndReplant(GameTestHelper h) {
        var batch = Arrays.stream(PalmSpecies.values()).filter(PalmSpecies::batch5).toList();
        h.assertTrue(batch.size() == 5, "B5 must contain five crownshaft palms");
        exerciseLifecycle(h, batch, "PalmB5Planter", 150);
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 120, skyAccess = true, batch = "palm-b5")
    public static void b5ProtectedCrownAndAdjacentOwnership(GameTestHelper h) {
        exerciseClumpRights(h, PalmSpecies.ROYAL, 256, 3);
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 160, skyAccess = true, batch = "palm-b6")
    public static void b6AdventureSitesGrowthSaveFellingAndReplant(GameTestHelper h) {
        var batch = Arrays.stream(PalmSpecies.values()).filter(PalmSpecies::batch6).toList();
        h.assertTrue(batch.size() == 4, "B6 must contain three palms and one cycad");
        exerciseLifecycle(h, batch, "PalmB6Planter", 150);
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 120, skyAccess = true, batch = "palm-b6")
    public static void b6FishtailProtectedCrownAndAdjacentOwnership(GameTestHelper h) {
        exerciseClumpRights(h, PalmSpecies.FISHTAIL, 278, 5);
    }

    private static void exerciseLifecycle(GameTestHelper h, List<PalmSpecies> batch, String player, int y) {
        var level = h.getLevel();
        var world = PalmWorld.get(level);
        var planter = adventure(level, player);
        var first = h.absolutePos(new BlockPos(3, 3, 3)).atY(y);
        var sites = new ArrayList<BlockPos>();
        var oldRegions = RegionCache.all();
        try {
            for (int index = 0; index < batch.size(); index++) {
                var species = batch.get(index);
                var root = first.offset(index % 3 * 13, 0, index / 3 * 13);
                sites.add(root);
                natural(level, root);
                RegionCache.update(List.of(region(root, "Ice")));
                if (species == PalmSpecies.ROEBELENII) {
                    // Exercise the compact adult whose last growth step replaces a cell in place.
                    long state = 0;
                    while (PalmGeometry.Shape.forPlanting(species,
                            net.minecraft.util.RandomSource.create(state).nextLong()).height() != 2) state++;
                    level.getRandom().setSeed(state);
                }
                h.assertTrue(plant(planter, root, species, new ItemStack(PalmBlocks.sapling(species))).isEmpty(),
                        "plain Adventure use must plant " + species);
                var tree = world.root(root);
                if (species == PalmSpecies.ROEBELENII) {
                    h.assertTrue(tree != null && tree.shape.height() == 2, "the regression must exercise the compact adult");
                }
                h.assertTrue(tree != null && tree.planter.equals(planter.getUUID()), "planting must keep its real planter");
                PalmGrowth.tick(level, root);
                h.assertTrue(tree.eligibleTicks == 0 && tree.form == 0, "wrong region must pause " + species);
                String suitable = switch (species) {
                    case NEEDLE, SAW_PALMETTO, MEDITERRANEAN_FAN, LADY -> "Temperate";
                    case PAUROTIS -> "Wetland";
                    case WINDMILL, CHINESE_FAN, QUEEN -> "Temperate";
                    case SABAL -> "Wetland";
                    case MEXICAN_FAN, CALIFORNIA_FAN, MEDJOOL -> "Arid";
                    default -> "Tropical";
                };
                RegionCache.update(List.of(region(root, suitable)));
                var adult = PalmGeometry.plan(species, root, tree.shape, PalmGeometry.ADULT);
                adult.keySet().forEach(level::getChunk);
                if (species == PalmSpecies.MEXICAN_FAN || species == PalmSpecies.CALIFORNIA_FAN || species == PalmSpecies.MEDJOOL) {
                    var water = root.below().east(2);
                    level.setBlock(water, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                    h.assertTrue(level.getFluidState(water).isEmpty(), "the oasis test must remove its source water");
                    PalmGrowth.tick(level, root);
                    h.assertTrue(tree.eligibleTicks == 0 && tree.stall.contains("nearby water"),
                            "arid climate alone must not support an oasis palm");
                    level.setBlock(water, Blocks.WATER.defaultBlockState(), Block.UPDATE_ALL);
                }
                for (int form = 1; form <= PalmGeometry.ADULT; form++) {
                    if ((species.batch3() || species.batch4() || species.batch5() || species.batch6()) && form == PalmGeometry.ADULT) {
                        var prior = Map.copyOf(tree.cells);
                        var additional = adult.keySet().stream().filter(cell -> !prior.containsKey(cell)).findFirst();
                        var blocker = additional.orElseGet(() -> adult.keySet().stream()
                                .filter(cell -> (cell.getX() != root.getX() || cell.getZ() != root.getZ())
                                        && !adult.get(cell).equals(prior.get(cell)))
                                .findFirst().orElseThrow(() -> new IllegalStateException("No changed adult cell for " + species)));
                        var original = level.getBlockState(blocker);
                        if (additional.isEmpty()) {
                            System.out.println("M8QA IN-PLACE CLEARANCE " + species + " " + tree.shape
                                    + " old=" + original + " adult=" + adult.get(blocker));
                        }
                        level.setBlock(blocker, Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
                        var whileObstructed = new java.util.LinkedHashMap<>(prior);
                        if (additional.isEmpty()) {
                            whileObstructed.remove(blocker);
                            h.assertTrue(world.owner(blocker) == null, "a player-replaced leaf releases its claim");
                        }
                        h.assertTrue(tree.cells.equals(whileObstructed), "placing the obstruction must leave other claims intact");
                        advance(level, tree, form);
                        if (additional.isEmpty()) {
                            System.out.printf("M8QA IN-PLACE RESULT %s form=%d otherClaimsPreserved=%s stone=%s stall=%s%n",
                                    species, tree.form, tree.cells.equals(whileObstructed),
                                    level.getBlockState(blocker).is(Blocks.STONE), tree.stall);
                        }
                        h.assertTrue(tree.form == 4 && tree.cells.equals(whileObstructed) && tree.stall.contains("Clear space")
                                        && level.getBlockState(blocker).is(Blocks.STONE),
                                "one obstructed crown cell must preserve the previous stage of " + species);
                        level.removeBlock(blocker, false);
                    }
                    advance(level, tree, form);
                    h.assertTrue(tree.form == form, "eligible milestone stalled for " + species + " at form " + form + " (" + tree.stall + ")");
                    h.assertTrue(tree.cells.entrySet().stream().allMatch(cell -> level.getBlockState(cell.getKey()).equals(cell.getValue())),
                            "the saved stage must match every placed block");
                }
                var saved = world.save(new CompoundTag(), level.registryAccess());
                var loaded = PalmWorld.load(saved, level.registryAccess()).root(root);
                h.assertTrue(loaded != null && loaded.id.equals(tree.id) && loaded.shape.equals(tree.shape)
                                && loaded.cells.equals(tree.cells) && loaded.eligibleTicks == species.ticksForForm(5),
                        "save must retain the species, profile, real shape and claims");
                var rewards = saved.getList("Establishments", 10).stream()
                        .map(CompoundTag.class::cast).filter(row -> row.getUUID("Identity").equals(tree.id)).toList();
                h.assertTrue(rewards.size() == 1 && rewards.getFirst().getUUID("Planter").equals(planter.getUUID())
                                && rewards.getFirst().getBoolean("Fame") && rewards.getFirst().getBoolean("Karma"),
                        "establishment must record one local event for the original planter");

                int wood = PalmFelling.woodCourses(level, tree);
                if (species.batch2()) {
                    if (species == PalmSpecies.NEEDLE || species == PalmSpecies.SAW_PALMETTO) {
                        h.assertTrue(wood == 0, "low crowns and horizontal runners earn no wood");
                    } else {
                        int exposedCourses = 0;
                        for (var cell : tree.cells.entrySet()) {
                            if (cell.getKey().getY() > root.getY() && cell.getValue().is(PalmBlocks.parts(species).stem().get())) {
                                exposedCourses++;
                            }
                        }
                        h.assertTrue(wood == exposedCourses && wood > 0, "one log per exposed cane level");
                    }
                } else if (species == PalmSpecies.FISHTAIL) {
                    int height = tree.shape.height();
                    int courses = height + Math.max(0, height - 2);
                    if (tree.shape.fanHabit() >= 3) courses += Math.max(0, height - 3);
                    if (tree.shape.fanHabit() == 4) courses++;
                    h.assertTrue(wood == courses, "Fishtail must count completed courses per stem, excluding shared basal joins");
                } else if (species == PalmSpecies.ROEBELENII) {
                    h.assertTrue(wood == PalmB4Geometry.adultRoebeleniiCourses(tree.shape),
                            "adult Roebelenii must count its shortened woody stack");
                } else if (species == PalmSpecies.PINDO) {
                    h.assertTrue(wood == tree.shape.height() - 2,
                            "adult Pindo must count its two fewer woody courses");
                } else if (species.batch3() || species.batch4() || species.batch5() || species.batch6()) {
                    h.assertTrue(wood == tree.shape.height(), "only vertical woody courses should count for " + species);
                } else if (species == PalmSpecies.ARECA) {
                    long canes = tree.cells.entrySet().stream().filter(cell -> cell.getKey().getY() == root.getY()
                            && cell.getValue().is(PalmBlocks.parts(species).stem().get())).count() + 1;
                    h.assertTrue(canes == 3 + tree.shape.fanHabit() && wood > tree.shape.height() - 3,
                            "clump must count distinct exposed woody courses on several canes");
                } else {
                    h.assertTrue(wood == tree.shape.height() - (species == PalmSpecies.SPINDLE ? 3 : 2),
                            "a single stem must exclude the crown and crownshaft");
                }
                if (species == PalmSpecies.SPINDLE) {
                    h.assertTrue(tree.cells.entrySet().stream().anyMatch(cell -> PalmBlocks.isWoody(cell.getValue(), species)
                            && cell.getValue().getValue(PalmVisualBlock.FORM) == 2), "adult spindle must show its middle widening section");
                }
                var axe = equipAxe(planter);
                aim(planter, root.north(2), Vec3.atCenterOf(root));
                planter.gameMode.destroyBlock(root);
                h.assertTrue(level.areEntitiesLoaded(net.minecraft.world.level.ChunkPos.asLong(root)),
                        "the ground drop fixture must be within entity ticking range for " + species);
                PalmFelling.settle(level, world);
                h.assertTrue(world.root(root) == null && axe.getDamageValue() == 1, "ordinary completed Adventure cut must fell once");
                var nearby = level.getEntitiesOfClass(ItemEntity.class, new AABB(root).inflate(2));
                // Only this cut's deterministic entity IDs belong to its payout.
                var payoutIds = java.util.stream.IntStream.range(0, 2)
                        .mapToObj(slot -> UUID.nameUUIDFromBytes((tree.id + "/palm-ground/" + slot)
                                .getBytes(java.nio.charset.StandardCharsets.UTF_8))).toList();
                var drops = nearby.stream().filter(drop -> payoutIds.contains(drop.getUUID())).toList();
                if (nearby.size() != drops.size()) {
                    System.out.println("M8QA DROP SCOPE " + species + " nearby=" + nearby.size()
                            + " belongingToCut=" + drops.size() + " " + root);
                }
                h.assertTrue(drops.stream().filter(drop -> drop.getItem().is(PalmBlocks.PALM_WOOD_LOG.get()))
                                .mapToInt(drop -> drop.getItem().getCount()).sum() == wood, "wood must appear as physical ground items for " + species + ", expected " + wood);
                var drop = drops.stream().filter(e -> e.getItem().is(PalmBlocks.sapling(species))).findFirst().orElseThrow();
                var replant = drop.getItem().copy();
                int returned = replant.getCount();
                if (species.batch2()) {
                    h.assertTrue(returned >= 1 && returned <= 3, "adult B2 sapling yield must be one to three");
                    h.assertTrue(drops.stream().filter(e -> e.getItem().getItem() instanceof PalmPlanting)
                            .allMatch(e -> e.getItem().is(PalmBlocks.sapling(species))), "all saplings must match the felled species");
                    System.out.printf("PALMB2 TEST %s shape=%s wood=%d saplings=%d%n", species, tree.shape, wood, returned);
                } else if (species.batch3() || species.batch4() || species.batch5() || species.batch6()) {
                    h.assertTrue(returned >= 1 && returned <= 2, "adult propagules must stay in the seed-propagated tier");
                    h.assertTrue(drops.stream().filter(e -> e.getItem().getItem() instanceof PalmPlanting)
                            .allMatch(e -> e.getItem().is(PalmBlocks.sapling(species))), "all propagules must match the felled species");
                    System.out.printf("PALM%s TEST %s shape=%s wood=%d propagules=%d localEstablishments=%d%n",
                            species.batch6() ? "B6" : species.batch5() ? "B5" : species.batch4() ? "B4" : "B3", species, tree.shape, wood, returned, rewards.size());
                }
                drop.discard();
                h.assertTrue(plant(planter, root, species, replant).getCount() == returned - 1
                                && world.root(root).species == species && !world.root(root).id.equals(tree.id), "drop must replant its own species");
            }
        } finally {
            RegionCache.update(oldRegions);
            for (var site : sites) clearSite(level, world, site);
        }
        if (batch.contains(PalmSpecies.SPINDLE)) {
            // Keep the test chunk alive until the final lighting work is complete.
            var shaft = first.east(26);
            var light = level.getChunkSource().getLightEngine();
            var pending = light.waitForPendingTasks(shaft.getX() >> 4, shaft.getZ() >> 4);
            light.tryScheduleUpdate();
            h.succeedWhen(() -> {
                h.assertTrue(pending.isDone(), "waiting for fixture lighting");
                pending.join();
                System.out.println("Fixture lighting drained after the Spindle replant assertions");
            });
            return;
        }
        h.succeed();
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 120, skyAccess = true, batch = "palm-b1")
    public static void clumpRightsBlockExpansionAndKeepOtherClaims(GameTestHelper h) {
        // Tier 0 cases share this level and can place a tall Crown across an adjacent case.
        exerciseClumpRights(h, PalmSpecies.ARECA, 165, 10);
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 120, skyAccess = true, batch = "palm-b2")
    public static void b2ProtectedGrowthBlocksAndNeighborOwnership(GameTestHelper h) {
        exerciseClumpRights(h, PalmSpecies.MEDITERRANEAN_FAN, 136, 3);
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 120, skyAccess = true, batch = "palm-b2")
    public static void b2SawRunnerClearanceAndSelectiveFelling(GameTestHelper h) {
        var level = h.getLevel();
        var world = PalmWorld.get(level);
        var owner = adventure(level, "SawRunnerOwner");
        var otherOwner = adventure(level, "SawRunnerNeighbor");
        var root = h.absolutePos(new BlockPos(3, 3, 3)).atY(296);
        var species = PalmSpecies.SAW_PALMETTO;
        long seed = 178;
        var shape = PalmGeometry.Shape.forPlanting(species, seed);
        var tree = new PalmWorld.Planting(UUID.randomUUID(), owner.getUUID(), root, species, seed, shape);
        var young = PalmGeometry.plan(species, root, shape, 3);
        var mature = PalmGeometry.plan(species, root, shape, 5);
        natural(level, root);
        mature.keySet().forEach(level::getChunk);
        h.assertTrue(PalmGrowth.change(level, world, tree, young), "young runner must place");
        tree.form = 3;
        world.add(tree);

        var futureTip = root.relative(shape.facing(), shape.spread()).above();
        h.assertTrue(mature.containsKey(futureTip) && !young.containsKey(futureTip), "fixture must obstruct the new living end");
        level.setBlock(futureTip, Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        h.assertTrue(!PalmGrowth.change(level, world, tree, mature) && tree.cells.equals(young),
                "blocked tip must preserve the young runner and all claims");
        level.removeBlock(futureTip, false);
        var boundary = new AABB(futureTip);
        var protection = new StructureRecord(otherOwner.getUUID(), boundary, boundary, UUID.randomUUID(),
                "fixture", "B2 saw growing end", null, 0, level.dimension());
        StructureRegionManager.registerStructure(protection);
        try {
            h.assertTrue(!PalmGrowth.change(level, world, tree, mature) && tree.cells.equals(young),
                    "runner cannot expand into a protected growing end");
        } finally {
            StructureRegionManager.unregisterStructure(protection);
        }
        h.assertTrue(PalmGrowth.change(level, world, tree, mature), "cleared tip must grow in the saved direction");
        tree.form = 5;
        h.assertTrue(PalmFelling.woodCourses(level, tree) == 0, "horizontal segments and their rising sheath yield zero logs");

        var nearRoot = root.relative(shape.facing().getOpposite(), 3);
        var nearSpecies = PalmSpecies.NEEDLE;
        var neighbor = new PalmWorld.Planting(UUID.randomUUID(), otherOwner.getUUID(), nearRoot, nearSpecies,
                2058, PalmGeometry.Shape.forPlanting(nearSpecies, 2058));
        var neighborCells = PalmGeometry.plan(nearSpecies, nearRoot, neighbor.shape, 5);
        neighborCells.keySet().forEach(level::getChunk);
        natural(level, nearRoot);
        h.assertTrue(PalmGrowth.change(level, world, neighbor, neighborCells), "the adjacent Needle clump must place");
        neighbor.form = 5;
        world.add(neighbor);
        var axe = equipAxe(owner);
        aim(owner, root.north(2), Vec3.atCenterOf(root));
        owner.gameMode.destroyBlock(root);
        var cut = world.groundCuts().stream().filter(entry -> entry.id().equals(tree.id)).findFirst().orElseThrow();
        h.assertTrue(cut.drops().size() == 1 && cut.drops().getFirst().is(PalmBlocks.sapling(species)),
                "one completed cut must queue only same-species saplings");
        h.assertTrue(axe.getDamageValue() == 1 && world.root(root) == null && world.root(nearRoot) == neighbor
                        && neighborCells.entrySet().stream().allMatch(cell -> level.getBlockState(cell.getKey()).equals(cell.getValue())),
                "felling the runner must preserve the adjacent Needle planting and all of its claimed cells");
        clearSite(level, world, nearRoot);
        clearSite(level, world, root);
        h.succeed();
    }

    private static void exerciseClumpRights(GameTestHelper h, PalmSpecies species, int y, int separation) {
        var level = h.getLevel();
        var world = PalmWorld.get(level);
        var owner = adventure(level, "B1ClumpOwner");
        var visitor = adventure(level, "B1ClumpVisitor");
        var anchor = h.absolutePos(new BlockPos(3, 3, 4)).atY(y);
        var root = anchor.east(15 - Math.floorMod(anchor.getX(), 16));
        level.setBlock(root.below(), BlockRegistry.FARMING_BLOCK.get().defaultBlockState(), Block.UPDATE_ALL);
        var plot = (FarmingBlockEntity) level.getBlockEntity(root.below());
        plot.setOwner(owner.getUUID());
        var oldRegions = RegionCache.all();
        try {
            var denied = plant(visitor, root, species, new ItemStack(PalmBlocks.sapling(species), 2));
            h.assertTrue(denied.getCount() == 2 && level.isEmptyBlock(root), "foreign private plot must leave world and inventory unchanged");
            h.assertTrue(plant(owner, root, species, new ItemStack(PalmBlocks.sapling(species))).isEmpty()
                    && level.getBlockState(root.below()).getValue(FarmingBlock.HAS_SEEDS), "ordinary owner use must occupy the managed plot");
            var tree = world.root(root);
            var young = PalmGeometry.plan(species, root, tree.shape, 2);
            h.assertTrue(PalmGrowth.change(level, world, tree, young), "stage one clump");
            tree.form = 2;
            var adult = PalmGeometry.plan(species, root, tree.shape, 5);
            adult.keySet().forEach(level::getChunk);
            var limb = adult.keySet().stream().filter(pos -> !young.containsKey(pos) && pos.getY() > root.getY()).findFirst().orElseThrow();
            var box = new AABB(limb);
            var protection = new StructureRecord(visitor.getUUID(), box, box, UUID.randomUUID(), "fixture", "B1", null, 0, level.dimension());
            StructureRegionManager.registerStructure(protection);
            try {
                h.assertTrue(!PalmGrowth.change(level, world, tree, adult) && tree.cells.equals(young),
                        "protected future cane must block the entire expansion");
            } finally {
                StructureRegionManager.unregisterStructure(protection);
            }
            level.setBlock(limb, Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
            h.assertTrue(!PalmGrowth.change(level, world, tree, adult) && tree.cells.equals(young), "occupied expansion must preserve the old claims");
            level.removeBlock(limb, false);
            h.assertTrue(PalmGrowth.change(level, world, tree, adult), "same shape must resume when clearance returns");
            tree.form = 5;
            var other = root.east(separation);
            natural(level, other);
            h.assertTrue(plant(visitor, other, species, new ItemStack(PalmBlocks.sapling(species))).isEmpty(), "neighbor fixture must plant");
            var neighbor = world.root(other);
            var neighborCells = PalmGeometry.plan(species, other, neighbor.shape, 5);
            neighborCells.keySet().forEach(level::getChunk);
            h.assertTrue(PalmGrowth.change(level, world, neighbor, neighborCells), "next clump must place");
            neighbor.form = 5;
            var cutBox = new AABB(limb);
            var boundary = new StructureRecord(visitor.getUUID(), cutBox, cutBox, UUID.randomUUID(), "fixture", "B1", null, 0, level.dimension());
            var axe = equipAxe(owner);
            aim(owner, root.north(2), Vec3.atCenterOf(root));
            StructureRegionManager.registerStructure(boundary);
            try {
                owner.gameMode.destroyBlock(root);
                h.assertTrue(world.root(root) == tree && axe.getDamageValue() == 0 && world.groundCuts().stream().noneMatch(cut -> cut.id().equals(tree.id)),
                        "one protected cell must refuse all cuts, drops and wear");
            } finally {
                StructureRegionManager.unregisterStructure(boundary);
            }
            var replaced = adult.entrySet().stream().filter(cell -> PalmBlocks.isWoody(cell.getValue(), species)).findFirst().orElseThrow();
            level.setBlock(replaced.getKey(), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
            owner.gameMode.destroyBlock(root);
            h.assertTrue(world.root(root) == null && world.root(other) == neighbor
                            && level.getBlockState(replaced.getKey()).is(Blocks.STONE)
                            && neighborCells.entrySet().stream().allMatch(cell -> level.getBlockState(cell.getKey()).equals(cell.getValue())),
                    "selective felling must leave the nearby intact clump and a player replacement");
            level.removeBlock(replaced.getKey(), false);
            clearSite(level, world, other);
            level.removeBlock(root.below(), false);
        } finally {
            RegionCache.update(oldRegions);
        }
        h.succeed();
    }

    private static void advance(ServerLevel level, PalmWorld.Planting tree, int form) {
        tree.eligibleTicks = tree.species.ticksForForm(form) - PalmGrowth.SAMPLE_TICKS;
        PalmGrowth.tick(level, tree.root);
    }

    private static RegionData region(BlockPos root, String climate) {
        var soil = root.below();
        return new RegionData("B1 local fixture", climate, soil.getX(), soil.getX(), soil.getY(), soil.getY(),
                soil.getZ(), soil.getZ(), List.of());
    }

    // GameTest reuses horizontal slots across batches. Its structure cleanup does
    // not reach these elevated sites, which can obstruct a later full-height flue.
    private static void clearSite(ServerLevel level, PalmWorld world, BlockPos root) {
        var tree = world.root(root);
        if (tree != null) {
            if (!PalmGrowth.change(level, world, tree, Map.of())) {
                throw new IllegalStateException("Unable to clear fixture planting " + root);
            }
            world.release(tree);
        }
        var water = root.below().east(2);
        // removeBlock restores the fluid state. Replace the source before opening the rim.
        level.setBlock(water, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        if (!level.getFluidState(water).isEmpty()) {
            throw new IllegalStateException("Fixture left a water source at " + water);
        }
        level.removeBlock(water.below(), false);
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            level.removeBlock(water.relative(direction), false);
        }
        level.removeBlock(root.below(), false);
    }

    private static void natural(ServerLevel level, BlockPos root) {
        level.getChunk(root);
        level.setBlock(root.below(), Blocks.DIRT.defaultBlockState(), Block.UPDATE_ALL);
        var water = root.below().east(2);
        var rim = Blocks.STONE.defaultBlockState();
        // The B1 cases share a level and GameTest allocates their positions.
        // Keep the higher clump fixture's water from falling into a lower test crown.
        level.setBlock(water.below(), rim, Block.UPDATE_ALL);
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            level.setBlock(water.relative(direction), rim, Block.UPDATE_ALL);
        }
        level.setBlock(water, Blocks.WATER.defaultBlockState(), Block.UPDATE_ALL);
    }

    private static ServerPlayer adventure(ServerLevel level, String name) {
        var player = ManagedResourceTestPlayers.survival(level, name);
        player.setGameMode(GameType.ADVENTURE);
        return player;
    }

    private static ItemStack equipAxe(ServerPlayer player) {
        var axe = new ItemStack(ItemRegistry.TWO_HANDED_AXE.get());
        axe.set(DataComponents.CAN_BREAK, ExtractionToolPredicates.predicateFor(axe));
        player.setItemInHand(InteractionHand.MAIN_HAND, axe);
        return axe;
    }

    private static ItemStack plant(ServerPlayer player, BlockPos root, PalmSpecies species, ItemStack seeds) {
        player.setItemInHand(InteractionHand.MAIN_HAND, seeds);
        var target = Vec3.atBottomCenterOf(root);
        aim(player, root.north(2), target);
        var hit = new BlockHitResult(target, Direction.UP, root.below(), false);
        player.gameMode.useItemOn(player, player.serverLevel(), seeds, InteractionHand.MAIN_HAND, hit);
        return seeds;
    }

    private static void aim(ServerPlayer player, BlockPos feet, Vec3 target) {
        player.setPos(feet.getX() + .5, feet.getY(), feet.getZ() + .5);
        player.lookAt(EntityAnchorArgument.Anchor.EYES, target);
        player.setOldPosAndRot();
    }
}
