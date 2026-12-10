package com.seggellion.britannia_mod.palm;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static com.seggellion.britannia_mod.player.PlayerDataStore.hasDeliveryProof;

final class PalmFelling {
    static final String STAGED_CUT = "UltimaCraftPalmGroundCut";
    record Cut(UUID id, BlockPos base, List<ItemStack> drops) {}

    private PalmFelling() {}

    static int woodCourses(ServerLevel level, PalmWorld.Planting tree) {
        // The selectable collar represents the germinating base. Only distinct, still
        // occupied trunk courses above it count, including one course for a paired bend.
        var woody = tree.cells.entrySet().stream().filter(cell -> cell.getKey().getY() > tree.root.getY()
                        && PalmBlocks.isWoody(cell.getValue(), tree.species)
                        && level.getBlockState(cell.getKey()).equals(cell.getValue()))
                .map(java.util.Map.Entry::getKey);
        return tree.species == PalmSpecies.ARECA || tree.species == PalmSpecies.FISHTAIL || tree.species.batch2() ? (int) woody.count()
                : (int) woody.map(BlockPos::getY).distinct().count();
    }

    static Cut prepare(ServerLevel level, PalmWorld world, PalmWorld.Planting tree, ServerPlayer cutter) {
        var drops = new ArrayList<ItemStack>();
        if (!world.promisedToInventory(tree.id) && !hasDeliveryProof(cutter, tree.id)) {
            int count = 1;
            if (tree.form == PalmGeometry.ADULT) count = tree.species.adultSaplings(level.random);
            drops.add(new ItemStack(PalmBlocks.sapling(tree.species), count));
            int wood = woodCourses(level, tree);
            if (wood > 0) drops.add(new ItemStack(PalmBlocks.PALM_WOOD_LOG.get(), wood));
        }
        for (var fruit : PalmFruit.attached(world, tree)) {
            var state = level.getBlockState(fruit.position);
            if (fruit.phase == PalmFruit.Phase.RIPE && PalmFruit.represents(level, fruit.position, fruit)
                    && state.is(PalmBlocks.ATTACHED_COCONUT.get()) && state.getValue(PalmVisualBlock.FORM) == 1
                    && !world.promisedToInventory(fruit.id) && !hasDeliveryProof(cutter, fruit.id)) {
                drops.add(new ItemStack(PalmBlocks.WHOLE_COCONUT.get()));
            }
        }
        return new Cut(tree.id, tree.root, List.copyOf(drops));
    }

    static void settle(ServerLevel level, PalmWorld world) {
        var waiting = world.groundCuts();
        if (waiting.isEmpty()) return;
        var available = waiting.stream().filter(cut -> level.areEntitiesLoaded(ChunkPos.asLong(cut.base()))).toList();
        if (available.isEmpty()) return;
        level.getDataStorage().save();
        var persisted = PalmWorld.durableGroundCuts(level);
        if (persisted == null) return;

        var ready = new ArrayList<Cut>();
        var items = new ArrayList<ItemEntity>();
        for (var cut : available) {
            if (!persisted.contains(cut.id())) continue;
            var staged = project(level, cut);
            if (staged.size() != cut.drops().size()) continue;
            ready.add(cut);
            items.addAll(staged);
        }
        if (ready.isEmpty()) return;

        // Save staged entities and block edits while the outbox still exists. A reload in
        // this window reuses their UUIDs. Neither pickup nor movement can race the commit.
        level.save(null, true, false);
        ready.forEach(world::settleGroundCut);
        level.getDataStorage().save();
        var remaining = PalmWorld.durableGroundCuts(level);
        if (remaining == null || ready.stream().anyMatch(cut -> remaining.contains(cut.id()))) {
            ready.forEach(world::queueGroundCut);
            return;
        }
        items.forEach(PalmFelling::release);
    }

    static List<ItemEntity> project(ServerLevel level, Cut cut) {
        var staged = new ArrayList<ItemEntity>();
        for (int slot = 0; slot < cut.drops().size(); slot++) {
            UUID id = UUID.nameUUIDFromBytes((cut.id() + "/palm-ground/" + slot).getBytes(StandardCharsets.UTF_8));
            var stack = cut.drops().get(slot);
            var present = level.getEntity(id);
            if (present instanceof ItemEntity item && belongsTo(item, cut.id())
                    && ItemStack.matches(stack, item.getItem())) {
                staged.add(item);
            } else if (present == null) {
                double x = cut.base().getX() + .5 + (slot % 3 - 1) * .22;
                double z = cut.base().getZ() + .5 + (slot / 3) * .22;
                var drop = new ItemEntity(level, x, cut.base().getY() + 1.2, z, stack.copy(), 0, 0, 0);
                drop.setUUID(id);
                drop.setNoGravity(true);
                drop.setInvulnerable(true);
                drop.setNeverPickUp();
                drop.getPersistentData().putUUID(STAGED_CUT, cut.id());
                if (level.addFreshEntity(drop)) staged.add(drop);
            }
        }
        return staged;
    }

    private static boolean belongsTo(ItemEntity item, UUID id) {
        var data = item.getPersistentData();
        return data.hasUUID(STAGED_CUT) && data.getUUID(STAGED_CUT).equals(id);
    }

    static void recoverItem(ServerLevel level, ItemEntity item) {
        var data = item.getPersistentData();
        if (data.hasUUID(STAGED_CUT) && !PalmWorld.get(level).hasGroundCut(data.getUUID(STAGED_CUT))) release(item);
    }

    private static void release(ItemEntity item) {
        item.getPersistentData().remove(STAGED_CUT);
        item.setInvulnerable(false);
        item.setNoGravity(false);
        item.setDefaultPickUpDelay();
        item.setDeltaMovement((item.getRandom().nextDouble() - .5) * .10, .14,
                (item.getRandom().nextDouble() - .5) * .10);
    }
}
