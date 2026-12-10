package com.seggellion.britannia_mod.palm;

import com.seggellion.britannia_mod.block.FarmingBlock;
import com.seggellion.britannia_mod.block.entity.FarmingBlockEntity;
import com.seggellion.britannia_mod.quest.delivery.QuestRewardDeliveryInventoryInsertion;
import com.seggellion.britannia_mod.resource.extraction.ManagedBreakAuthorization;
import com.seggellion.britannia_mod.util.HouseUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Display;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

final class PalmFruit {
    static final String COSMETIC = "UltimaCraftCoconutFall";
    static final int RIPE_TICKS = 7 * 60 * 20;
    static final int SHED_WINDOW = 60 * 20;

    enum Phase { DEVELOPING, RIPE, FALLING, RESTING }

    static final class Coconut {
        final UUID id;
        final UUID parent;
        final UUID planter;
        final BlockPos root;
        BlockPos source;
        BlockPos position;
        BlockPos destination;
        Direction shedSide;
        boolean shedUpper;
        Phase phase = Phase.DEVELOPING;
        int ticks;
        Display.BlockDisplay visual;

        Coconut(UUID id, UUID parent, UUID planter, BlockPos root, BlockPos source) {
            this.id = id;
            this.parent = parent;
            this.planter = planter;
            this.root = root;
            this.source = source;
            this.position = source;
        }

        boolean attached() {
            return phase == Phase.DEVELOPING || phase == Phase.RIPE;
        }
    }

    private PalmFruit() {}

    static void tickTree(ServerLevel level, PalmWorld world, PalmWorld.Planting tree) {
        boolean eligible = PalmSites.stall(level, tree).isEmpty();
        BlockPos center = PalmGeometry.trunkTip(tree.root, tree.shape, PalmGeometry.ADULT);
        for (Direction side : Direction.Plane.HORIZONTAL) {
            BlockPos pos = center.relative(side);
            if (!level.hasChunkAt(pos)) continue;
            var legacy = world.fruitAt(pos.below());
            if (legacy != null && legacy.attached() && legacy.parent.equals(tree.id)
                    && !moveToCrown(level, world, tree, legacy, pos, side)) pos = legacy.position;
            if (!eligible) continue;
            Coconut fruit = world.fruitAt(pos);
            if (fruit == null) {
                if (level.isEmptyBlock(pos) && world.owner(pos) == null && PalmSites.canGrowAt(level, pos, tree.planter)) {
                    var coconut = new Coconut(UUID.randomUUID(), tree.id, tree.planter, tree.root, pos);
                    var state = attachedState(side, 0, true);
                    if (project(level, world, coconut, pos, state)) {
                        world.addFruit(coconut);
                        world.setClaim(tree, pos, state);
                    }
                }
            } else if (fruit.attached() && fruit.parent.equals(tree.id)) {
                if (!represents(level, pos, fruit)) {
                    if (level.isEmptyBlock(pos) && PalmSites.canGrowAt(level, pos, tree.planter)) {
                        var state = attachedState(side, fruit.phase == Phase.RIPE ? 1 : 0, pos.getY() == center.getY());
                        if (project(level, world, fruit, pos, state)) world.setClaim(tree, pos, state);
                    }
                    continue;
                }
                fruit.ticks += PalmGrowth.SAMPLE_TICKS;
                world.setDirty();
                var state = level.getBlockState(pos);
                if (fruit.phase == Phase.DEVELOPING && fruit.ticks >= RIPE_TICKS && state.is(PalmBlocks.ATTACHED_COCONUT.get())) {
                    var ripe = state.setValue(PalmVisualBlock.FORM, 1);
                    if (write(level, world, pos, ripe)) {
                        world.setClaim(tree, pos, ripe);
                        fruit.phase = Phase.RIPE;
                        fruit.ticks = 0;
                    }
                } else if (fruit.phase == Phase.RIPE && fruit.ticks >= SHED_WINDOW) {
                    shed(level, world, fruit);
                }
            }
        }
    }

    static BlockState attachedState(Direction side, int form, boolean upper) {
        return PalmBlocks.ATTACHED_COCONUT.get().form(side, form).setValue(CoconutBlock.UPPER, upper);
    }

    private static boolean moveToCrown(ServerLevel level, PalmWorld world, PalmWorld.Planting tree,
                                       Coconut fruit, BlockPos target, Direction side) {
        BlockPos old = fruit.position;
        if (!level.hasChunkAt(old) || !PalmSites.canGrowAt(level, old, tree.planter)
                || !PalmSites.canGrowAt(level, target, tree.planter)) return false;
        if (world.fruitAt(target) != null || world.owner(old) != null && world.owner(old) != tree) return false;
        boolean hasOld = represents(level, old, fruit);
        if (!hasOld && !level.isEmptyBlock(old)) return false;
        var state = attachedState(side, fruit.phase == Phase.RIPE ? 1 : 0, true);
        boolean projected = represents(level, target, fruit) && level.getBlockState(target).equals(state);
        if (!projected && (!level.isEmptyBlock(target) || world.owner(target) != null
                || !project(level, world, fruit, target, state))) return false;
        if (hasOld && !write(level, world, old, Blocks.AIR.defaultBlockState())) {
            if (!projected) write(level, world, target, Blocks.AIR.defaultBlockState());
            return false;
        }
        if (world.owner(old) == tree) world.removeClaim(old);
        world.moveAttached(fruit, target);
        world.setClaim(tree, target, state);
        return true;
    }

    static boolean harvest(ServerLevel level, ServerPlayer player, BlockPos pos) {
        var world = PalmWorld.get(level);
        var fruit = world.fruitAt(pos);
        if (fruit == null || !represents(level, pos, fruit) || !player.isAlive() || player.isSpectator()
                || !player.canInteractWithBlock(pos, 0.0D)
                || !(player.pick(player.blockInteractionRange(), 1.0F, false) instanceof BlockHitResult hit)
                || hit.getType() != HitResult.Type.BLOCK || !hit.getBlockPos().equals(pos)
                || !level.mayInteract(player, pos) || !ManagedBreakAuthorization.evaluate(level, pos, player).allowed()) return false;
        var state = level.getBlockState(pos);
        if (fruit.phase == Phase.RIPE && PalmEvents.onStationaryLadder(player) && level.mayInteract(player, fruit.root)
                && ManagedBreakAuthorization.evaluate(level, fruit.root, player).allowed()
                && state.is(PalmBlocks.ATTACHED_COCONUT.get()) && state.getValue(PalmVisualBlock.FORM) == 1
                && (!(level.getBlockEntity(fruit.root.below()) instanceof FarmingBlockEntity plot)
                        || FarmingBlock.mayHarvestSoil(level, plot, player))) {
            return collect(level, world, fruit, player);
        }
        return fruit.phase == Phase.RESTING && state.is(PalmBlocks.RESTING_COCONUT.get())
                && collect(level, world, fruit, player);
    }

    private static boolean collect(ServerLevel level, PalmWorld world, Coconut fruit, ServerPlayer player) {
        ItemStack item = new ItemStack(PalmBlocks.WHOLE_COCONUT.get());
        if (!QuestRewardDeliveryInventoryInsertion.fits(player.getInventory(), List.of(item))) {
            player.displayClientMessage(Component.literal("You need room for a coconut."), true);
            return false;
        }
        if (!write(level, world, fruit.position, Blocks.AIR.defaultBlockState())) return false;
        if (fruit.attached()) world.removeClaim(fruit.position);
        world.removeFruit(fruit);
        world.deliver(player, fruit.id, item);
        return true;
    }

    static List<Coconut> attached(PalmWorld world, PalmWorld.Planting tree) {
        return tree.cells.keySet().stream().map(world::fruitAt)
                .filter(fruit -> fruit != null && fruit.parent.equals(tree.id) && fruit.attached()).toList();
    }

    static boolean shed(ServerLevel level, PalmWorld world, Coconut fruit) {
        if (fruit.phase != Phase.RIPE || !world.mayShed(fruit)
                || !represents(level, fruit.source, fruit)
                || !level.getBlockState(fruit.source).is(PalmBlocks.ATTACHED_COCONUT.get())) return false;
        var attached = level.getBlockState(fruit.source);
        var landing = landingNear(level, fruit);
        if (landing == null || !write(level, world, fruit.source, Blocks.AIR.defaultBlockState())) return false;
        fruit.shedSide = attached.getValue(PalmVisualBlock.FACING);
        fruit.shedUpper = attached.getValue(CoconutBlock.UPPER);
        world.removeClaim(fruit.source);
        world.beginFall(fruit, landing);
        render(level, fruit, 0, true);
        return true;
    }

    static void tickFall(ServerLevel level, PalmWorld world, Coconut fruit) {
        if (!level.hasChunkAt(fruit.source) || !level.shouldTickBlocksAt(fruit.source)) {
            clearVisual(fruit);
            return;
        }
        if (world.fruitAt(fruit.source) == null && represents(level, fruit.source, fruit)) {
            write(level, world, fruit.source, Blocks.AIR.defaultBlockState());
            world.removeClaim(fruit.source);
        }
        if (fruit.destination != null && !level.hasChunkAt(fruit.destination)) {
            clearVisual(fruit);
            return;
        }
        if (fruit.destination != null && represents(level, fruit.destination, fruit)
                && level.getBlockState(fruit.destination).is(PalmBlocks.RESTING_COCONUT.get())) {
            clearVisual(fruit);
            world.restFruit(fruit);
            return;
        }
        if (fruit.destination == null || !safe(level, fruit, fruit.destination)) {
            fruit.destination = landingNear(level, fruit);
            if (fruit.destination == null) {
                clearVisual(fruit);
                return;
            }
        }
        int duration = 10 + Math.max(1, fruit.source.getY() - fruit.destination.getY()) * 2;
        if (fruit.ticks < duration) {
            fruit.ticks++;
            world.setDirty();
            render(level, fruit, fruit.ticks / (double) duration, false);
        } else if (project(level, world, fruit, fruit.destination, restingState(fruit))) {
            if (fruit.visual != null) {
                PacketDistributor.sendToPlayersTrackingChunk(level, new ChunkPos(fruit.destination),
                        new CoconutHandoffPayload(fruit.destination, fruit.visual.getId(),
                                restingState(fruit).getValue(PalmVisualBlock.FACING), true, false));
            }
            clearVisual(fruit);
            world.restFruit(fruit);
        }
    }

    static void reconcileResting(ServerLevel level, PalmWorld world, Coconut fruit) {
        if (!level.hasChunkAt(fruit.position) || represents(level, fruit.position, fruit)) return;
        if (safe(level, fruit, fruit.position)) {
            project(level, world, fruit, fruit.position, restingState(fruit));
        }
    }

    static boolean represents(ServerLevel level, BlockPos pos, Coconut fruit) {
        return level.getBlockEntity(pos) instanceof CoconutBlockEntity identity && identity.represents(fruit.id);
    }

    static boolean project(ServerLevel level, PalmWorld world, Coconut fruit, BlockPos pos, BlockState state) {
        if (!write(level, world, pos, state)) return false;
        if (!(level.getBlockEntity(pos) instanceof CoconutBlockEntity identity)) return false;
        identity.identify(fruit.id);
        return true;
    }

    private static BlockPos landingNear(ServerLevel level, Coconut fruit) {
        var columns = new ArrayList<BlockPos>();
        columns.add(fruit.source);
        for (Direction side : Direction.Plane.HORIZONTAL) columns.add(fruit.source.relative(side));
        for (var column : columns) {
            for (int distance = 1; distance <= 12; distance++) {
                BlockPos pos = column.below(distance);
                if (!level.hasChunkAt(pos) || level.isOutsideBuildHeight(pos.below())) break;
                if (!level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()) break;
                if (safe(level, fruit, pos)) return pos;
            }
        }
        return null;
    }

    private static boolean safe(ServerLevel level, Coconut fruit, BlockPos pos) {
        if (!level.hasChunkAt(pos) || level.isOutsideBuildHeight(pos.below()) || !level.isEmptyBlock(pos)
                || !level.getFluidState(pos).isEmpty() || !PalmSites.canGrowAt(level, pos, fruit.planter)
                || !PalmSites.canGrowAt(level, pos.below(), fruit.planter)) return false;
        if (!Objects.equals(HouseUtil.enclosingStructure(level, fruit.source), HouseUtil.enclosingStructure(level, pos))) return false;
        BlockPos support = pos.below();
        return Block.isFaceFull(level.getBlockState(support).getCollisionShape(level, support), Direction.UP);
    }

    private static boolean write(ServerLevel level, PalmWorld world, BlockPos pos, BlockState state) {
        if (world.changing) return false;
        world.changing = true;
        try {
            return level.setBlock(pos, state, Block.UPDATE_ALL) && level.getBlockState(pos).equals(state);
        } finally {
            world.changing = false;
        }
    }

    private static void render(ServerLevel level, Coconut fruit, double fraction, boolean release) {
        var start = fruit.shedSide == null ? Vec3.atCenterOf(fruit.source)
                : CoconutBlock.attachedCenter(fruit.source, fruit.shedSide, fruit.shedUpper);
        var destination = Vec3.atLowerCornerOf(fruit.destination).add(CoconutBlock.RESTING_CENTER);
        // Keep the center on the stalk axis initially, then settle toward the destination cell's center.
        double drift = Mth.clamp((fraction - .20) / .80, 0, 1);
        drift = drift * drift * (3 - 2 * drift);
        double x = Mth.lerp(drift, start.x, destination.x) - CoconutBlock.RESTING_CENTER.x;
        double y = Mth.lerp(fraction * fraction, start.y, destination.y) - CoconutBlock.RESTING_CENTER.y;
        double z = Mth.lerp(drift, start.z, destination.z) - CoconutBlock.RESTING_CENTER.z;
        if (fruit.visual == null || fruit.visual.isRemoved()) {
            Display.BlockDisplay display = PalmBlocks.COCONUT_FALL.get().create(level);
            if (display == null) return;
            var view = new CompoundTag();
            view.put("block_state", NbtUtils.writeBlockState(restingState(fruit)));
            display.load(view);
            display.getPersistentData().putBoolean(COSMETIC, true);
            display.setPos(x, y, z);
            if (release) {
                PacketDistributor.sendToPlayersTrackingChunk(level, new ChunkPos(fruit.source),
                        new CoconutHandoffPayload(fruit.source, display.getId(), fruit.shedSide, false, fruit.shedUpper));
            }
            if (!level.addFreshEntity(display)) return;
            fruit.visual = display;
        }
        fruit.visual.setPos(x, y, z);
    }

    static BlockState restingState(Coconut fruit) {
        return PalmBlocks.RESTING_COCONUT.get().form(fruit.shedSide == null ? Direction.NORTH : fruit.shedSide, 1);
    }

    private static void clearVisual(Coconut fruit) {
        if (fruit.visual != null) {
            fruit.visual.discard();
            fruit.visual = null;
        }
    }
}
