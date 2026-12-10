package com.seggellion.britannia_mod.palm;

import com.seggellion.britannia_mod.BritanniaMod;
import com.seggellion.britannia_mod.block.FarmingBlock;
import com.seggellion.britannia_mod.block.LadderMultiblockBlock;
import com.seggellion.britannia_mod.block.entity.FarmingBlockEntity;
import com.seggellion.britannia_mod.resource.extraction.ManagedBreakAuthorization;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;

import java.util.Map;
import java.util.WeakHashMap;

@EventBusSubscriber(modid = BritanniaMod.MODID)
public final class PalmEvents {
    private static final double LADDER_MOVEMENT_LIMIT = 0.02D * 0.02D;
    private record LadderSample(ServerLevel level, BlockPos contact, Vec3 position, boolean settled) {}
    private static final Map<ServerPlayer, LadderSample> LADDER_SAMPLES = new WeakHashMap<>();

    private PalmEvents() {}

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void use(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !(event.getLevel() instanceof ServerLevel level)) return;
        var state = level.getBlockState(event.getPos());
        if (state.is(PalmBlocks.ATTACHED_COCONUT.get()) || state.is(PalmBlocks.RESTING_COCONUT.get())) {
            if (event.getHand() == InteractionHand.MAIN_HAND) PalmFruit.harvest(level, player, event.getPos());
            event.setCancellationResult(InteractionResult.CONSUME);
            event.setCanceled(true);
            return;
        }
        if (event.getItemStack().getItem() instanceof PalmPlanting sapling) {
            InteractionResult result = sapling.use(level, player, event.getPos(), event.getFace(), event.getItemStack());
            if (result != InteractionResult.PASS) {
                event.setCancellationResult(result);
                event.setCanceled(true);
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void fell(BlockEvent.BreakEvent event) {
        if (event.getState().is(PalmBlocks.ATTACHED_COCONUT.get()) || event.getState().is(PalmBlocks.RESTING_COCONUT.get())) {
            event.setCanceled(true);
            return;
        }
        if (!(event.getLevel() instanceof ServerLevel level) || !(event.getPlayer() instanceof ServerPlayer player)
                || !PalmBlocks.isBase(event.getState())) return;
        var world = PalmWorld.get(level);
        var root = event.getPos();
        var tree = world.root(root);
        if (com.seggellion.britannia_mod.cannon.tree.CannonTreeAuthorization.isQuery(event)
                || com.seggellion.britannia_mod.cannon.pile.CannonPileAuthorization.isQuery(event)) return;
        event.setCanceled(true);
        if (tree == null) return;
        var tool = player.getMainHandItem();
        if (!(tool.getItem() instanceof AxeItem || tool.is(ItemTags.AXES)) || !player.isAlive() || player.isSpectator()
                || !player.canInteractWithBlock(root, 0.0D) || !event.getState().equals(tree.cells.get(root))) return;
        if (level.getBlockEntity(root.below()) instanceof FarmingBlockEntity plot
                && !FarmingBlock.mayHarvestSoil(level, plot, player)) return;
        for (var pos : tree.cells.keySet()) {
            if (!level.hasChunkAt(pos)) {
                player.displayClientMessage(Component.literal("Wait for the whole palm to load before felling it."), true);
                return;
            }
            if (level.getBlockState(pos).equals(tree.cells.get(pos))
                    && (!level.mayInteract(player, pos) || ManagedBreakAuthorization.refuses(level, pos, player))) return;
        }
        var cut = PalmFelling.prepare(level, world, tree, player);
        if (!PalmGrowth.change(level, world, tree, Map.of(), player.getUUID())) return;
        world.removeAttached(tree.id);
        world.release(tree);
        PalmGrowth.clearPlot(level, root);
        if (!cut.drops().isEmpty()) {
            world.queueGroundCut(cut);
            level.getDataStorage().save();
        }
        if (!player.getAbilities().instabuild) tool.hurtAndBreak(1, player, ServerPlayer.getSlotForHand(InteractionHand.MAIN_HAND));
    }

    @SubscribeEvent
    public static void deliverOverflow(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            sampleLadder(player);
            if (player.tickCount % 20 == 0) PalmWorld.get(player.serverLevel()).deliverPending(player);
        }
    }

    static void sampleLadder(ServerPlayer player) {
        BlockPos contact = ladderContact(player);
        if (contact == null) {
            LADDER_SAMPLES.remove(player);
            return;
        }
        var previous = LADDER_SAMPLES.get(player);
        LADDER_SAMPLES.put(player, new LadderSample(player.serverLevel(), contact, player.position(),
                previous != null && previous.level == player.serverLevel()
                        && previous.contact.equals(contact)
                        && previous.position.distanceToSqr(player.position()) <= LADDER_MOVEMENT_LIMIT));
    }

    static boolean onStationaryLadder(ServerPlayer player) {
        var sample = LADDER_SAMPLES.get(player);
        return sample != null && sample.settled && sample.level == player.serverLevel()
                && sample.contact.equals(ladderContact(player))
                && sample.position.distanceToSqr(player.position()) <= LADDER_MOVEMENT_LIMIT;
    }

    private static BlockPos ladderContact(ServerPlayer player) {
        var level = player.serverLevel();
        BlockPos feet = player.blockPosition();
        if (!player.onGround() && level.getBlockState(feet).is(Blocks.LADDER)) return feet;
        AABB body = player.getBoundingBox();
        boolean supported = player.onGround();
        // Grounded players must actually stand on a rung. A climbing player can
        // hang just outside the block cell against the front of its collision shape.
        double edge = supported ? -.01 : .035;
        AABB contact = new AABB(body.minX - edge, body.minY - .04, body.minZ - edge,
                body.maxX + edge, body.minY + (supported ? .006 : .64), body.maxZ + edge);
        for (var pos : BlockPos.betweenClosed(BlockPos.containing(contact.minX, contact.minY, contact.minZ),
                BlockPos.containing(contact.maxX, contact.maxY, contact.maxZ))) {
            if (!level.hasChunkAt(pos)) continue;
            var state = level.getBlockState(pos);
            if (!(state.getBlock() instanceof LadderMultiblockBlock ladder) || !ladder.hasValidPart(state)) continue;
            var base = ladder.anchorPosition(pos, state);
            if (body.minY < base.getY() + .25) continue;
            var facing = state.getValue(LadderMultiblockBlock.FACING);
            boolean intact = ladder.cells().stream().allMatch(cell -> {
                var part = ladder.worldPosition(base, facing, cell);
                return level.hasChunkAt(part) && level.getBlockState(part).equals(ladder.stateFor(facing, cell));
            });
            if (intact && ladder.authoredShape(state).toAabbs().stream()
                    .anyMatch(box -> box.move(pos.getX(), pos.getY(), pos.getZ()).intersects(contact))) return base;
        }
        return null;
    }

    @SubscribeEvent
    public static void falling(LevelTickEvent.Post event) {
        if (event.getLevel() instanceof ServerLevel level) {
            var world = PalmWorld.get(level);
            PalmFelling.settle(level, world);
            PalmEstablishmentRewards.tick(level, world);
            world.tickFalling(fruit -> PalmFruit.tickFall(level, world, fruit));
            if (level.getGameTime() % 20 == 0) {
                world.refreshArt(level);
                world.reconcileResting(fruit -> PalmFruit.reconcileResting(level, world, fruit));
            }
        }
    }

    @SubscribeEvent
    public static void staleVisual(EntityJoinLevelEvent event) {
        if (event.loadedFromDisk() && event.getEntity() instanceof net.minecraft.world.entity.Display
                && event.getEntity().getPersistentData().getBoolean(PalmFruit.COSMETIC)) event.setCanceled(true);
        if (event.loadedFromDisk() && event.getLevel() instanceof ServerLevel level
                && event.getEntity() instanceof net.minecraft.world.entity.item.ItemEntity item) {
            PalmFelling.recoverItem(level, item);
        }
    }
}
