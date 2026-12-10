package com.seggellion.britannia_mod.palm;

import com.seggellion.britannia_mod.block.FarmingBlock;
import com.seggellion.britannia_mod.block.HouseFarmPlotBlock;
import com.seggellion.britannia_mod.block.entity.FarmingBlockEntity;
import com.seggellion.britannia_mod.block.entity.HouseFarmPlotBlockEntity;
import com.seggellion.britannia_mod.gametest.CommunityPlotWindowGameTests;
import com.seggellion.britannia_mod.gametest.HouseOwnerBuildRightsGameTests;
import com.seggellion.britannia_mod.gametest.ManagedResourceTestPlayers;
import com.seggellion.britannia_mod.registry.BlockRegistry;
import com.seggellion.britannia_mod.registry.ItemRegistry;
import com.seggellion.britannia_mod.resource.extraction.ExtractionToolPredicates;
import com.seggellion.britannia_mod.structure.HouseBuildRights;
import com.seggellion.britannia_mod.structure.StructureRecord;
import com.seggellion.britannia_mod.structure.StructureRegionManager;
import com.seggellion.britannia_mod.structure.SurvivalZoneHandler;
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
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@GameTestHolder("britannia_palm_tier0")
@PrefixGameTestTemplate(false)
public final class PalmTier0GameTestsM8 {
    private static final String TEMPLATE = "appliance_empty";

    private PalmTier0GameTestsM8() {}

    @GameTest(template = TEMPLATE, timeoutTicks = 200)
    public static void expiredCommunityWindowsRespectExistingSeedRights(GameTestHelper h) {
        CommunityPlotWindowGameTests.anExpiredSeedWindowRefusesToTakeTheSeed(h);
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 100)
    public static void lentHouseRightsCannotReachNextDoor(GameTestHelper h) {
        HouseOwnerBuildRightsGameTests.ownerplacementdoesnotcrossintoanotherhouse(h);
    }

    @GameTest(template = TEMPLATE)
    public static void ordinaryAdventurePlantingRespectsPrivateCommunityAndHouseRights(GameTestHelper h) {
        var level = h.getLevel();
        var owner = adventure(level, "M8PlotOwner");
        var visitor = adventure(level, "M8PlotVisitor");
        var world = PalmWorld.get(level);
        var center = h.absolutePos(new BlockPos(3, 3, 3)).above(155);
        var open = center;
        var privatePlot = center.east(4);
        var publicPlot = center.south(4);
        var housePlot = center.west(4);

        level.setBlock(open, Blocks.SAND.defaultBlockState(), Block.UPDATE_ALL);
        var natural = useSeed(visitor, open, PalmSpecies.COCONUT);
        h.assertTrue(natural.isEmpty() && world.root(open.above()).planter.equals(visitor.getUUID()),
                "plain Adventure coconut sapling must plant on authorized sand");

        level.setBlock(privatePlot, BlockRegistry.FARMING_BLOCK.get().defaultBlockState(), Block.UPDATE_ALL);
        ((FarmingBlockEntity) level.getBlockEntity(privatePlot)).setOwner(owner.getUUID());
        denyPlant(h, visitor, privatePlot, PalmSpecies.COCONUT);
        h.assertTrue(useSeed(owner, privatePlot, PalmSpecies.COCONUT).isEmpty()
                        && level.getBlockState(privatePlot).getValue(FarmingBlock.HAS_SEEDS),
                "private soil must accept its owner and record occupation");

        level.setBlock(publicPlot, BlockRegistry.FARMING_BLOCK.get().defaultBlockState(), Block.UPDATE_ALL);
        ((FarmingBlockEntity) level.getBlockEntity(publicPlot)).startCommunitySeedWindow(level.getGameTime() + 80);
        h.assertTrue(useSeed(visitor, publicPlot, PalmSpecies.DWARF_PALMETTO).isEmpty(),
                "open community window must permit an ordinary visitor");
        denyPlant(h, owner, publicPlot, PalmSpecies.COCONUT);
        h.assertTrue(world.root(publicPlot.above()).planter.equals(visitor.getUUID()),
                "the first planted species and identity must keep the occupied public plot");

        level.setBlock(housePlot, BlockRegistry.HOUSE_FARM_PLOT.get().defaultBlockState(), Block.UPDATE_ALL);
        var house = protect(level, new AABB(housePlot).minmax(new AABB(housePlot.above().north(3))), owner.getUUID());
        try {
            var plot = (HouseFarmPlotBlockEntity) level.getBlockEntity(housePlot);
            plot.initializeDefaultPoppy(level);
            denyPlant(h, owner, housePlot, PalmSpecies.DWARF_PALMETTO);
            var hoe = new ItemStack(ItemRegistry.FARMING_HOE.get());
            owner.setItemInHand(InteractionHand.MAIN_HAND, hoe);
            aim(owner, housePlot.above().north(2), Vec3.atBottomCenterOf(housePlot.above()));
            SurvivalZoneHandler.applyTo(owner);
            owner.gameMode.useItemOn(owner, level, hoe, InteractionHand.MAIN_HAND, soilHit(housePlot));
            h.assertTrue(plot.isCleared() && hoe.getDamageValue() == 1,
                    "the owner must clear the house plot's default flower with the farming hoe");
            // Even when a neighboring zone lent this player the vanilla flag, the target owns permission.
            visitor.getAbilities().mayBuild = true;
            denyPlant(h, visitor, housePlot, PalmSpecies.DWARF_PALMETTO);
            h.assertTrue(!level.getBlockState(housePlot).getValue(FarmingBlock.HAS_SEEDS) && !plot.hasCrop()
                            && level.isEmptyBlock(housePlot.above()), "cleared house plot must have empty soil and root");
            h.assertTrue(HouseFarmPlotBlock.mayManagePlot(level, housePlot, owner)
                            && FarmingBlock.mayPlantHere(level, plot, owner), "house owner must pass both plot permission checks");
            h.assertTrue(HouseBuildRights.evaluatePlace(level, housePlot, owner).grantedByHouse()
                            && HouseBuildRights.evaluatePlace(level, housePlot.above(), owner).grantedByHouse(),
                    "both fixture cells must be inside the house owner's registered region");
            h.assertTrue(useSeed(owner, housePlot, PalmSpecies.DWARF_PALMETTO).isEmpty(),
                    "house plot owner must be able to use its normal planting path");
        } finally {
            StructureRegionManager.unregisterStructure(house);
        }
        h.succeed();
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 130)
    public static void completedCurveFellingCannotTouchForeignClaimsOrUnownedBlocks(GameTestHelper h) {
        var level = h.getLevel();
        var world = PalmWorld.get(level);
        var actor = adventure(level, "M8CurveActor");
        var root = h.absolutePos(new BlockPos(3, 3, 3)).above(165);
        var shape = new PalmGeometry.Shape(Direction.EAST, 10, 3, false, 0, 2, 4, 0);
        var adjacent = new PalmGeometry.Shape(Direction.WEST, 10, 3, false, 1, 0, 0, 0);
        var primary = adult(level, world, root, actor.getUUID(), shape);
        Map<BlockPos, BlockState> neighboring = Map.of();
        BlockPos neighborRoot = root;
        for (int spacing = 5; spacing <= 12; spacing++) {
            var nextRoot = root.east(spacing);
            var plan = PalmGeometry.plan(PalmSpecies.COCONUT, nextRoot, adjacent, PalmGeometry.ADULT);
            boolean overlap = plan.keySet().stream().anyMatch(primary.cells::containsKey);
            boolean touching = plan.entrySet().stream().filter(cell -> cell.getValue().is(PalmBlocks.COCONUT_FROND.get()))
                    .anyMatch(cell -> Direction.Plane.HORIZONTAL.stream().anyMatch(side ->
                            primary.cells.getOrDefault(cell.getKey().relative(side), Blocks.AIR.defaultBlockState())
                                    .is(PalmBlocks.COCONUT_FROND.get())));
            if (!overlap && touching) {
                neighborRoot = nextRoot;
                neighboring = plan;
                break;
            }
        }
        h.assertTrue(!neighboring.isEmpty(), "fixture must place two touching crowns with disjoint claims");
        var neighbor = adult(level, world, neighborRoot, UUID.randomUUID(), adjacent);
        var matchingPos = root.west(2).above();
        var matching = primary.cells.values().stream().filter(state -> state.is(PalmBlocks.COCONUT_TRUNK.get())).findFirst().orElseThrow();
        level.setBlock(matchingPos, matching, Block.UPDATE_ALL);
        var ladder = BlockRegistry.LADDER.get();
        BlockPos ladderBase = root.west(3);
        level.setBlock(ladderBase.below(), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        ladder.duringMutation(() -> {
            for (var part : ladder.cells()) {
                level.setBlock(ladder.worldPosition(ladderBase, Direction.EAST, part), ladder.stateFor(Direction.EAST, part), Block.UPDATE_ALL);
            }
            return true;
        });

        var ripe = ripe(level, world, primary, PalmGeometry.trunkTip(root, shape, PalmGeometry.ADULT).east(), Direction.EAST);
        BlockPos claimed = ripe.position;
        var protectedCell = protect(level, new AABB(claimed), neighbor.planter);
        var axe = new ItemStack(ItemRegistry.TWO_HANDED_AXE.get());
        axe.set(DataComponents.CAN_BREAK, ExtractionToolPredicates.predicateFor(axe));
        actor.setItemInHand(InteractionHand.MAIN_HAND, axe);
        aim(actor, root.north(2), Vec3.atCenterOf(root));
        try {
            actor.gameMode.destroyBlock(root);
            h.assertTrue(world.root(root) == primary && world.fruitAt(claimed) == ripe
                            && axe.getDamageValue() == 0 && ground(level, root).isEmpty(),
                    "protected limb must deny complete cut, payout and wear");
        } finally {
            StructureRegionManager.unregisterStructure(protectedCell);
        }

        actor.gameMode.destroyBlock(root);
        PalmFelling.settle(level, world);
        h.assertTrue(world.root(root) == null && axe.getDamageValue() == 1, "permitted cut should fell once and wear the axe once");
        h.assertTrue(world.root(neighbor.root) == neighbor && neighbor.cells.entrySet().stream()
                        .allMatch(cell -> level.getBlockState(cell.getKey()).equals(cell.getValue())),
                "touching crown changed during the authorized cut");
        h.assertTrue(level.getBlockState(matchingPos).equals(matching) && ladder.cells().stream().allMatch(part ->
                        level.getBlockState(ladder.worldPosition(ladderBase, Direction.EAST, part)).equals(ladder.stateFor(Direction.EAST, part))),
                "unowned matching trunk or adjacent ladder changed during the cut");
        h.succeed();
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 130)
    public static void naturalLandingMatrixAndChangedDestinationRemainPhysical(GameTestHelper h) {
        var level = h.getLevel();
        var world = PalmWorld.get(level);
        var corner = h.absolutePos(new BlockPos(0, 3, 0)).above(10);
        List<BlockState> surfaces = List.of(Blocks.SAND.defaultBlockState(),
                Blocks.OAK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP),
                Blocks.OAK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM),
                Blocks.OAK_FENCE.defaultBlockState(), Blocks.WATER.defaultBlockState(), Blocks.STONE.defaultBlockState());
        for (int i = 0; i < surfaces.size(); i++) {
            var bed = corner.offset((i % 3) * 5, 0, (i / 3) * 5);
            var support = surfaces.get(i);
            var fruit = shaft(h, bed, support);
            BlockPos destination = fruit.destination;
            boolean center = i != 2 && i != 3 && i != 4;
            h.assertTrue(center == (destination.getX() == bed.getX() && destination.getZ() == bed.getZ()),
                    "unexpected support decision for " + support + " at " + destination);
            finishFall(level, world, fruit);
            h.assertTrue(fruit.phase == PalmFruit.Phase.RESTING && PalmFruit.represents(level, destination, fruit)
                            && level.getBlockState(bed).equals(support), "landing altered support or lost identity");
        }

        var bed = corner.south(12);
        var fruit = shaft(h, bed, Blocks.SAND.defaultBlockState());
        PalmFruit.tickFall(level, world, fruit);
        var old = fruit.destination;
        level.setBlock(old, Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        var boundary = protect(level, new AABB(old.above()), UUID.randomUUID());
        try {
            finishFall(level, world, fruit);
            h.assertTrue(!fruit.position.equals(old) && !fruit.position.equals(old.above())
                            && level.getBlockState(old).is(Blocks.STONE) && PalmFruit.represents(level, fruit.position, fruit),
                    "fall must move to legal ground while preserving the new block and protected cell");
        } finally {
            StructureRegionManager.unregisterStructure(boundary);
        }
        h.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void detachedLimitFollowsRootAfterFellingAndRoundTrip(GameTestHelper h) {
        var level = h.getLevel();
        var world = PalmWorld.get(level);
        var bed = h.absolutePos(new BlockPos(2,3,2)).above(10);
        var first = shaft(h, bed, Blocks.SAND.defaultBlockState());
        finishFall(level, world, first);
        var tree = world.root(first.root);
        var secondPos = first.source.east();
        level.setBlock(bed.east(), Blocks.SAND.defaultBlockState(), Block.UPDATE_ALL);
        var second = ripe(level, world, tree, secondPos, Direction.EAST);
        h.assertTrue(PalmFruit.shed(level, world, second), "second detached fruit should fit the footprint allowance");
        finishFall(level, world, second);
        var third = ripe(level, world, tree, secondPos.east(), Direction.EAST);
        h.assertTrue(!PalmFruit.shed(level, world, third) && third.phase == PalmFruit.Phase.RIPE,
                "third fruit should stay attached when the unattended footprint is full");
        world.removeAttached(tree.id);
        world.release(tree);
        var copy = PalmWorld.load(world.save(new CompoundTag(), level.registryAccess()), level.registryAccess());
        var next = new PalmFruit.Coconut(UUID.randomUUID(), UUID.randomUUID(), tree.planter, tree.root, secondPos);
        h.assertTrue(copy.root(tree.root) == null && copy.fruitAt(first.position).id.equals(first.id)
                        && copy.fruitAt(second.position).id.equals(second.id) && !copy.mayShed(next),
                "felling and restart cannot drop the accounting for detached fruit at the same footprint");

        var chunk = new PalmWorld();
        var chunkStart = new BlockPos(bed.getX() & ~15, bed.getY(), bed.getZ() & ~15);
        PalmFruit.Coconut firstDetached = null;
        for (int pair = 0; pair < 4; pair++) {
            var otherRoot = chunkStart.south(pair + 1);
            var parent = UUID.randomUUID();
            for (int slot = 0; slot < 2; slot++) {
                var item = new PalmFruit.Coconut(UUID.randomUUID(), parent, tree.planter, otherRoot,
                        otherRoot.east(slot + 2));
                item.phase = PalmFruit.Phase.RESTING;
                h.assertTrue(chunk.mayShed(item), "the first eight detached fruit in the chunk must fit");
                chunk.addFruit(item);
                if (firstDetached == null) firstDetached = item;
            }
        }
        var fifthRoot = chunkStart.south(5);
        var ninth = new PalmFruit.Coconut(UUID.randomUUID(), UUID.randomUUID(), tree.planter, fifthRoot, fifthRoot.east());
        h.assertTrue(!chunk.mayShed(ninth), "a fifth root cannot push the chunk above eight detached coconuts");
        chunk.removeFruit(firstDetached);
        h.assertTrue(chunk.mayShed(ninth), "freeing one detached fruit must reopen a slot in the chunk");
        h.succeed();
    }

    private static PalmFruit.Coconut shaft(GameTestHelper h, BlockPos bed, BlockState support) {
        var level = h.getLevel();
        var world = PalmWorld.get(level);
        level.getChunk(bed);
        for (var pos : BlockPos.betweenClosed(bed.offset(-1, 0, -1), bed.offset(1, 0, 1))) {
            level.getChunk(pos);
            level.setBlock(pos, Blocks.SAND.defaultBlockState(), Block.UPDATE_ALL);
        }
        level.setBlock(bed, support, Block.UPDATE_ALL);
        var root = bed.west(2);
        var tree = new PalmWorld.Planting(UUID.randomUUID(), UUID.randomUUID(), root, PalmSpecies.COCONUT,
                0L, new PalmGeometry.Shape(Direction.NORTH, 8, 2, false, 0));
        world.add(tree);
        var fruit = ripe(level, world, tree, bed.above(7), Direction.NORTH);
        h.assertTrue(PalmFruit.shed(level, world, fruit), "safe alternate landing must exist for " + support);
        return fruit;
    }

    private static void finishFall(ServerLevel level, PalmWorld world, PalmFruit.Coconut fruit) {
        for (int i = 0; i < 46 && fruit.phase == PalmFruit.Phase.FALLING; i++) PalmFruit.tickFall(level, world, fruit);
    }

    private static PalmFruit.Coconut ripe(ServerLevel level, PalmWorld world, PalmWorld.Planting tree, BlockPos pos, Direction side) {
        var fruit = new PalmFruit.Coconut(UUID.randomUUID(), tree.id, tree.planter, tree.root, pos);
        fruit.phase = PalmFruit.Phase.RIPE;
        var state = PalmFruit.attachedState(side, 1, true);
        if (!PalmFruit.project(level, world, fruit, pos, state)) throw new IllegalStateException("Cannot seed ripe fixture at " + pos);
        world.addFruit(fruit);
        world.setClaim(tree, pos, state);
        return fruit;
    }

    private static PalmWorld.Planting adult(ServerLevel level, PalmWorld world, BlockPos root, UUID planter, PalmGeometry.Shape shape) {
        var tree = new PalmWorld.Planting(UUID.randomUUID(), planter, root, PalmSpecies.COCONUT, 6315, shape);
        var plan = PalmGeometry.plan(tree.species, root, shape, PalmGeometry.ADULT);
        plan.keySet().forEach(level::getChunk);
        if (!PalmGrowth.change(level, world, tree, plan)) throw new IllegalStateException("Cannot seed adult fixture at " + root);
        tree.form = PalmGeometry.ADULT;
        world.add(tree);
        return tree;
    }

    private static StructureRecord protect(ServerLevel level, AABB region, UUID owner) {
        var record = new StructureRecord(owner, region, region, UUID.randomUUID(), "fixture", "Palm", null, 0, level.dimension());
        StructureRegionManager.registerStructure(record);
        return record;
    }

    private static ServerPlayer adventure(ServerLevel level, String name) {
        var player = ManagedResourceTestPlayers.survival(level, name);
        player.setGameMode(GameType.ADVENTURE);
        return player;
    }

    private static ItemStack useSeed(ServerPlayer player, BlockPos soil, PalmSpecies species) {
        var item = new ItemStack(PalmBlocks.sapling(species));
        player.setItemInHand(InteractionHand.MAIN_HAND, item);
        aim(player, soil.above().north(2), Vec3.atBottomCenterOf(soil.above()));
        player.gameMode.useItemOn(player, player.serverLevel(), item, InteractionHand.MAIN_HAND, soilHit(soil));
        return item;
    }

    private static BlockHitResult soilHit(BlockPos soil) {
        return new BlockHitResult(Vec3.atBottomCenterOf(soil.above()), Direction.UP, soil, false);
    }

    private static void denyPlant(GameTestHelper h, ServerPlayer player, BlockPos soil, PalmSpecies species) {
        var level = h.getLevel();
        var state = level.getBlockState(soil);
        var root = level.getBlockState(soil.above());
        h.assertTrue(useSeed(player, soil, species).getCount() == 1
                        && level.getBlockState(soil).equals(state) && level.getBlockState(soil.above()).equals(root),
                "denied planting changed inventory, soil or root at " + soil);
    }

    private static void aim(ServerPlayer player, BlockPos feet, Vec3 target) {
        player.setPos(feet.getX() + .5, feet.getY(), feet.getZ() + .5);
        player.lookAt(EntityAnchorArgument.Anchor.EYES, target);
        player.setOldPosAndRot();
    }

    private static List<ItemEntity> ground(ServerLevel level, BlockPos root) {
        return level.getEntitiesOfClass(ItemEntity.class, new AABB(root).inflate(4));
    }
}
