package com.seggellion.britannia_mod.palm;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.LinkedHashMap;
import java.util.ArrayList;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.List;
import java.util.function.Consumer;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import com.seggellion.britannia_mod.quest.delivery.QuestRewardDeliveryInventoryInsertion;
import com.seggellion.britannia_mod.player.PlayerDataStore;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.storage.LevelResource;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;

public final class PalmWorld extends SavedData {
    private static final String DATA_NAME = "britannia_palms";
    static final class Planting {
        final UUID id;
        final UUID planter;
        final BlockPos root;
        final PalmSpecies species;
        final long seed;
        final PalmGeometry.Shape shape;
        final Map<BlockPos, BlockState> cells = new LinkedHashMap<>();
        int form;
        int eligibleTicks;
        boolean intermediate;
        String stall = "";

        Planting(UUID id, UUID planter, BlockPos root, PalmSpecies species, long seed, PalmGeometry.Shape shape) {
            this.id = id;
            this.planter = planter;
            this.root = root.immutable();
            this.species = species;
            this.seed = seed;
            this.shape = shape;
        }
    }

    private final Map<BlockPos, Planting> roots = new LinkedHashMap<>();
    private final Map<BlockPos, Planting> owners = new LinkedHashMap<>();
    private final Map<UUID, UUID> establishmentRecorder = new LinkedHashMap<>();
    private final LinkedHashMap<UUID, UUID> pendingEstablishments = new LinkedHashMap<>();
    record Establishment(UUID planting, UUID planter) {}
    private boolean establishmentInFlight;
    private long nextEstablishmentAttempt;
    private record Delivery(UUID id, ItemStack output) {}
    private final Map<UUID, List<Delivery>> pendingDeliveries = new LinkedHashMap<>();
    private final Map<UUID, PalmFelling.Cut> groundCuts = new LinkedHashMap<>();
    private final Map<UUID, PalmFruit.Coconut> fruits = new LinkedHashMap<>();
    private final Map<BlockPos, PalmFruit.Coconut> fruitPositions = new HashMap<>();
    private final ArrayDeque<UUID> falling = new ArrayDeque<>();
    private final ArrayDeque<UUID> resting = new ArrayDeque<>();
    private final ArrayDeque<Planting> artReview = new ArrayDeque<>();
    boolean changing;

    static PalmWorld get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(new Factory<>(PalmWorld::new, PalmWorld::load), DATA_NAME);
    }

    public static boolean hasClaim(ServerLevel level, BlockPos position) {
        return get(level).owner(position) != null;
    }

    Planting root(BlockPos pos) {
        return roots.get(pos);
    }

    void forEachMatureDwarf(ChunkPos chunk, Consumer<BlockPos> send) {
        for (var tree : roots.values()) {
            if (tree.species == PalmSpecies.DWARF_PALMETTO && tree.form == PalmGeometry.ADULT
                    && chunk.equals(new ChunkPos(tree.root))) send.accept(tree.root);
        }
    }

    Planting owner(BlockPos pos) {
        return owners.get(pos);
    }

    void add(Planting tree) {
        roots.put(tree.root, tree);
        tree.cells.keySet().forEach(pos -> owners.put(pos, tree));
        setDirty();
    }

    void replaceClaims(Planting tree, Map<BlockPos, BlockState> cells) {
        tree.cells.keySet().forEach(pos -> owners.remove(pos, tree));
        tree.cells.clear();
        tree.cells.putAll(cells);
        tree.cells.keySet().forEach(pos -> owners.put(pos, tree));
        setDirty();
    }

    void release(Planting tree) {
        roots.remove(tree.root, tree);
        tree.cells.keySet().forEach(pos -> owners.remove(pos, tree));
        setDirty();
    }

    void removeClaim(BlockPos pos) {
        var previous = owners.remove(pos);
        if (previous != null) {
            previous.cells.remove(pos);
            setDirty();
        }
    }

    void recordEstablishment(Planting tree) {
        if (establishmentRecorder.putIfAbsent(tree.id, tree.planter) != null) return;
        pendingEstablishments.put(tree.id, tree.planter);
        setDirty();
    }

    Establishment beginEstablishmentDelivery(long gameTime) {
        if (establishmentInFlight || pendingEstablishments.isEmpty() || gameTime < nextEstablishmentAttempt) return null;
        establishmentInFlight = true;
        var entry = pendingEstablishments.firstEntry();
        return new Establishment(entry.getKey(), entry.getValue());
    }

    void finishEstablishmentDelivery(Establishment award, long gameTime, boolean acknowledged) {
        establishmentInFlight = false;
        nextEstablishmentAttempt = gameTime + (acknowledged ? 20 : 100);
        if (acknowledged) {
            if (pendingEstablishments.remove(award.planting(), award.planter())) setDirty();
        } else if (pendingEstablishments.remove(award.planting(), award.planter())) {
            pendingEstablishments.put(award.planting(), award.planter());
        }
    }

    boolean promisedToInventory(UUID id) {
        return pendingDeliveries.values().stream().flatMap(List::stream).anyMatch(delivery -> delivery.id.equals(id));
    }

    void queueGroundCut(PalmFelling.Cut cut) {
        if (groundCuts.putIfAbsent(cut.id(), cut) == null) setDirty();
    }

    List<PalmFelling.Cut> groundCuts() {
        return List.copyOf(groundCuts.values());
    }

    boolean hasGroundCut(UUID id) {
        return groundCuts.containsKey(id);
    }

    void refreshArt(ServerLevel level) {
        int budget = Math.min(8, artReview.size());
        for (int i = 0; i < budget; i++) {
            var tree = artReview.removeFirst();
            if (roots.get(tree.root) == tree && !PalmGrowth.refreshArt(level, this, tree)) artReview.addLast(tree);
        }
    }

    void settleGroundCut(PalmFelling.Cut cut) {
        if (groundCuts.remove(cut.id(), cut)) setDirty();
    }

    void queue(ServerPlayer player, UUID id, ItemStack stack) {
        if (!stack.isEmpty() && !PlayerDataStore.hasDeliveryProof(player, id)) {
            var pending = pendingDeliveries.computeIfAbsent(player.getUUID(), ignored -> new ArrayList<>());
            if (pending.stream().noneMatch(delivery -> delivery.id.equals(id))) pending.add(new Delivery(id, stack.copy()));
            setDirty();
        }
    }

    void deliver(ServerPlayer player, UUID id, ItemStack stack) {
        queue(player, id, stack);
        deliverPending(player);
    }

    void deliverPending(ServerPlayer player) {
        var pending = pendingDeliveries.get(player.getUUID());
        if (pending == null) return;
        Set<UUID> durable = null;
        boolean applied = false;
        for (var delivery : pending) {
            if (PlayerDataStore.hasDeliveryProof(player, delivery.id)
                    || !QuestRewardDeliveryInventoryInsertion.fits(player.getInventory(), List.of(delivery.output))) continue;
            if (durable == null) {
                setDirty();
                player.serverLevel().getDataStorage().save();
                durable = durableIntents(player);
            }
            if (!durable.contains(delivery.id)) continue;
            if (QuestRewardDeliveryInventoryInsertion.insertAll(player.getInventory(), List.of(delivery.output))) {
                PlayerDataStore.recordDeliveryProof(player, delivery.id);
                applied = true;
            }
        }
        if (applied) {
            player.containerMenu.broadcastChanges();
            player.getServer().getPlayerList().saveAll();
        }
        if (pending.removeIf(delivery -> PlayerDataStore.deliveryProofIsOnDisk(player, delivery.id))) {
            setDirty();
        }
        if (pending.isEmpty()) pendingDeliveries.remove(player.getUUID());
    }

    private static Set<UUID> durableIntents(ServerPlayer player) {
        var saved = readSaved(player.serverLevel());
        if (saved == null) return Set.of();
        var result = new HashSet<UUID>();
        for (Tag entry : saved.getList("PendingItems", Tag.TAG_COMPOUND)) {
            var delivery = (CompoundTag) entry;
            if (delivery.hasUUID("Player") && delivery.hasUUID("Delivery")
                    && delivery.getUUID("Player").equals(player.getUUID())) result.add(delivery.getUUID("Delivery"));
        }
        return result;
    }

    static Set<UUID> durableGroundCuts(ServerLevel level) {
        var saved = readSaved(level);
        if (saved == null) return null;
        var result = new HashSet<UUID>();
        for (Tag entry : saved.getList("GroundCuts", Tag.TAG_COMPOUND)) {
            var row = (CompoundTag) entry;
            if (row.hasUUID("Id")) result.add(row.getUUID("Id"));
        }
        return result;
    }

    static Path savedPath(ServerLevel level) {
        var root = level.getServer().getWorldPath(LevelResource.ROOT);
        return DimensionType.getStorageFolder(level.dimension(), root).resolve("data").resolve(DATA_NAME + ".dat");
    }

    static boolean establishmentOnDisk(Path path, Establishment award) {
        var saved = readSaved(path);
        if (saved == null) return false;
        for (Tag entry : saved.getList("PendingEstablishmentAwards", Tag.TAG_COMPOUND)) {
            var row = (CompoundTag) entry;
            if (row.hasUUID("Identity") && row.hasUUID("Planter")
                    && row.getUUID("Identity").equals(award.planting())
                    && row.getUUID("Planter").equals(award.planter())) return true;
        }
        return false;
    }

    private static CompoundTag readSaved(ServerLevel level) {
        return readSaved(savedPath(level));
    }

    private static CompoundTag readSaved(Path path) {
        if (!Files.isRegularFile(path)) return null;
        try {
            return NbtIo.readCompressed(path, NbtAccounter.unlimitedHeap()).getCompound("data");
        } catch (IOException | RuntimeException unreadable) {
            return null;
        }
    }

    void setClaim(Planting tree, BlockPos pos, BlockState state) {
        tree.cells.put(pos, state);
        owners.put(pos, tree);
        setDirty();
    }

    PalmFruit.Coconut fruitAt(BlockPos pos) {
        return fruitPositions.get(pos);
    }

    boolean fallingFruit(UUID id) {
        var fruit = fruits.get(id);
        return fruit != null && fruit.phase == PalmFruit.Phase.FALLING;
    }

    void addFruit(PalmFruit.Coconut fruit) {
        fruits.put(fruit.id, fruit);
        if (fruit.phase == PalmFruit.Phase.FALLING) falling.addLast(fruit.id);
        else fruitPositions.put(fruit.position, fruit);
        if (fruit.phase == PalmFruit.Phase.RESTING) resting.addLast(fruit.id);
        setDirty();
    }

    void removeFruit(PalmFruit.Coconut fruit) {
        fruits.remove(fruit.id, fruit);
        fruitPositions.remove(fruit.position, fruit);
        setDirty();
    }

    void moveAttached(PalmFruit.Coconut fruit, BlockPos destination) {
        fruitPositions.remove(fruit.position, fruit);
        fruit.source = destination;
        fruit.position = destination;
        fruitPositions.put(destination, fruit);
        setDirty();
    }

    void removeAttached(UUID root) {
        fruits.values().stream().filter(fruit -> fruit.parent.equals(root) && fruit.attached()).toList()
                .forEach(this::removeFruit);
    }

    boolean mayShed(PalmFruit.Coconut candidate) {
        int local = 0;
        int footprint = 0;
        for (PalmFruit.Coconut fruit : fruits.values()) {
            if (fruit.attached()) continue;
            if (fruit.root.equals(candidate.root)) {
                if (fruit.phase == PalmFruit.Phase.FALLING) return false;
                if (++footprint >= 2) return false;
            }
            if (ChunkPos.asLong(fruit.root) == ChunkPos.asLong(candidate.root) && ++local >= 8) return false;
        }
        return true;
    }

    void beginFall(PalmFruit.Coconut fruit, BlockPos destination) {
        fruitPositions.remove(fruit.position, fruit);
        fruit.phase = PalmFruit.Phase.FALLING;
        fruit.destination = destination;
        fruit.ticks = 0;
        falling.addLast(fruit.id);
        setDirty();
    }

    void restFruit(PalmFruit.Coconut fruit) {
        fruit.position = fruit.destination;
        fruit.phase = PalmFruit.Phase.RESTING;
        fruitPositions.put(fruit.position, fruit);
        resting.addLast(fruit.id);
        setDirty();
    }

    void tickFalling(Consumer<PalmFruit.Coconut> tick) {
        tickFruit(falling, PalmFruit.Phase.FALLING, 32, tick);
    }

    void reconcileResting(Consumer<PalmFruit.Coconut> tick) {
        tickFruit(resting, PalmFruit.Phase.RESTING, 24, tick);
    }

    private void tickFruit(ArrayDeque<UUID> queue, PalmFruit.Phase phase, int limit, Consumer<PalmFruit.Coconut> tick) {
        int budget = Math.min(queue.size(), limit);
        for (int i = 0; i < budget; i++) {
            UUID id = queue.removeFirst();
            var fruit = fruits.get(id);
            if (fruit == null || fruit.phase != phase) continue;
            tick.accept(fruit);
            if (fruit.phase == phase) queue.addLast(id);
        }
    }

    static PalmWorld load(CompoundTag tag, HolderLookup.Provider provider) {
        var world = new PalmWorld();
        var blocks = provider.lookupOrThrow(Registries.BLOCK);
        for (Tag entry : tag.getList("Trees", Tag.TAG_COMPOUND)) {
            CompoundTag row = (CompoundTag) entry;
            if (!row.hasUUID("Identity") || !row.hasUUID("Planter")) continue;
            var facing = Direction.byName(row.getString("Facing"));
            if (facing == null || !facing.getAxis().isHorizontal()) continue;
            var species = PalmSpecies.valueOf(row.getString("Species"));
            if (row.getInt("Profile") != species.profileVersion()) continue;
            var shape = new PalmGeometry.Shape(facing, row.getInt("Height"), row.getInt("Spread"),
                    row.getBoolean("Lean"), row.getInt("Material"), row.getInt("BendStart"),
                    row.getInt("Reach"), row.getInt("FanHabit"));
            var tree = new Planting(row.getUUID("Identity"), row.getUUID("Planter"),
                    BlockPos.of(row.getLong("Root")), species, row.getLong("Seed"), shape);
            tree.form = row.getInt("Form");
            tree.intermediate = row.getBoolean("Intermediate");
            tree.eligibleTicks = row.getInt("EligibleTicks");
            for (Tag claim : row.getList("Cells", Tag.TAG_COMPOUND)) {
                CompoundTag cell = (CompoundTag) claim;
                tree.cells.put(BlockPos.of(cell.getLong("Pos")), NbtUtils.readBlockState(blocks, cell.getCompound("State")));
            }
            if (tree.cells.containsKey(tree.root) && tree.cells.keySet().stream().noneMatch(world.owners::containsKey)) {
                world.add(tree);
                if (PalmB4Geometry.hasLegacyAdultCrown(tree)
                        || tree.cells.values().stream().anyMatch(PalmGrowth::usesPreviousArt)) world.artReview.addLast(tree);
            }
        }
        for (Tag entry : tag.getList("Establishments", Tag.TAG_COMPOUND)) {
            CompoundTag row = (CompoundTag) entry;
            if (row.hasUUID("Identity") && row.hasUUID("Planter")) {
                world.establishmentRecorder.put(row.getUUID("Identity"), row.getUUID("Planter"));
            }
        }
        for (Tag entry : tag.getList("PendingEstablishmentAwards", Tag.TAG_COMPOUND)) {
            var row = (CompoundTag) entry;
            if (!row.hasUUID("Identity") || !row.hasUUID("Planter")) continue;
            var id = row.getUUID("Identity");
            var planter = row.getUUID("Planter");
            if (planter.equals(world.establishmentRecorder.get(id))) world.pendingEstablishments.put(id, planter);
        }
        for (Tag entry : tag.getList("PendingItems", Tag.TAG_COMPOUND)) {
            CompoundTag row = (CompoundTag) entry;
            var stack = ItemStack.parseOptional(provider, row.getCompound("Stack"));
            if (row.hasUUID("Player") && row.hasUUID("Delivery") && !stack.isEmpty()) {
                world.pendingDeliveries.computeIfAbsent(row.getUUID("Player"), ignored -> new ArrayList<>())
                        .add(new Delivery(row.getUUID("Delivery"), stack));
            }
        }
        for (Tag entry : tag.getList("GroundCuts", Tag.TAG_COMPOUND)) {
            var row = (CompoundTag) entry;
            if (!row.hasUUID("Id") || !row.contains("Base", Tag.TAG_LONG)) continue;
            var drops = row.getList("Drops", Tag.TAG_COMPOUND).stream()
                    .map(stack -> ItemStack.parseOptional(provider, (CompoundTag) stack)).toList();
            if (!drops.isEmpty() && drops.stream().noneMatch(ItemStack::isEmpty)) {
                world.queueGroundCut(new PalmFelling.Cut(row.getUUID("Id"), BlockPos.of(row.getLong("Base")), drops));
            }
        }
        for (Tag entry : tag.getList("Coconuts", Tag.TAG_COMPOUND)) {
            CompoundTag row = (CompoundTag) entry;
            if (!row.hasUUID("Identity") || !row.hasUUID("Parent") || !row.hasUUID("Planter")) continue;
            var fruit = new PalmFruit.Coconut(row.getUUID("Identity"), row.getUUID("Parent"), row.getUUID("Planter"),
                    BlockPos.of(row.getLong("Root")), BlockPos.of(row.getLong("Source")));
            fruit.phase = PalmFruit.Phase.valueOf(row.getString("Phase"));
            fruit.position = BlockPos.of(row.getLong("Position"));
            fruit.ticks = row.getInt("Ticks");
            if (row.contains("ShedSide", Tag.TAG_STRING)) fruit.shedSide = Direction.byName(row.getString("ShedSide"));
            fruit.shedUpper = row.getBoolean("ShedUpper");
            if (row.contains("Destination", Tag.TAG_LONG)) fruit.destination = BlockPos.of(row.getLong("Destination"));
            if ((!fruit.attached() || world.root(fruit.root) != null) && !world.fruits.containsKey(fruit.id)
                    && (fruit.phase == PalmFruit.Phase.FALLING || world.fruitAt(fruit.position) == null)) world.addFruit(fruit);
        }
        return world;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
        var rows = new ListTag();
        for (Planting tree : roots.values()) {
            var row = new CompoundTag();
            row.putUUID("Identity", tree.id);
            row.putUUID("Planter", tree.planter);
            row.putInt("Profile", tree.species.profileVersion());
            row.putLong("Root", tree.root.asLong());
            row.putString("Species", tree.species.name());
            row.putLong("Seed", tree.seed);
            row.putInt("Form", tree.form);
            row.putInt("EligibleTicks", tree.eligibleTicks);
            row.putBoolean("Intermediate", tree.intermediate);
            row.putString("Facing", tree.shape.facing().getName());
            row.putInt("Height", tree.shape.height());
            row.putInt("Spread", tree.shape.spread());
            row.putBoolean("Lean", tree.shape.lean());
            row.putInt("Material", tree.shape.material());
            row.putInt("BendStart", tree.shape.bendStart());
            row.putInt("Reach", tree.shape.reach());
            row.putInt("FanHabit", tree.shape.fanHabit());
            var cells = new ListTag();
            tree.cells.forEach((pos, state) -> {
                var cell = new CompoundTag();
                cell.putLong("Pos", pos.asLong());
                cell.put("State", NbtUtils.writeBlockState(state));
                cells.add(cell);
            });
            row.put("Cells", cells);
            rows.add(row);
        }
        tag.put("Trees", rows);
        var rewards = new ListTag();
        establishmentRecorder.forEach((id, planter) -> {
            var row = new CompoundTag();
            row.putUUID("Identity", id);
            row.putUUID("Planter", planter);
            row.putBoolean("Fame", true);
            row.putBoolean("Karma", true);
            rewards.add(row);
        });
        tag.put("Establishments", rewards);
        var establishmentAwards = new ListTag();
        pendingEstablishments.forEach((id, planter) -> {
            var row = new CompoundTag();
            row.putUUID("Identity", id);
            row.putUUID("Planter", planter);
            establishmentAwards.add(row);
        });
        tag.put("PendingEstablishmentAwards", establishmentAwards);
        var pending = new ListTag();
        pendingDeliveries.forEach((player, stacks) -> stacks.forEach(delivery -> {
            var row = new CompoundTag();
            row.putUUID("Player", player);
            row.putUUID("Delivery", delivery.id);
            row.put("Stack", delivery.output.save(provider));
            pending.add(row);
        }));
        tag.put("PendingItems", pending);
        var cuts = new ListTag();
        for (var cut : groundCuts.values()) {
            var row = new CompoundTag();
            row.putUUID("Id", cut.id());
            row.putLong("Base", cut.base().asLong());
            var drops = new ListTag();
            cut.drops().forEach(stack -> drops.add(stack.save(provider)));
            row.put("Drops", drops);
            cuts.add(row);
        }
        tag.put("GroundCuts", cuts);
        var coconuts = new ListTag();
        fruits.values().forEach(fruit -> {
            var row = new CompoundTag();
            row.putUUID("Identity", fruit.id);
            row.putUUID("Parent", fruit.parent);
            row.putUUID("Planter", fruit.planter);
            row.putLong("Root", fruit.root.asLong());
            row.putLong("Source", fruit.source.asLong());
            row.putLong("Position", fruit.position.asLong());
            row.putString("Phase", fruit.phase.name());
            row.putInt("Ticks", fruit.ticks);
            if (fruit.shedSide != null) row.putString("ShedSide", fruit.shedSide.getName());
            if (fruit.shedUpper) row.putBoolean("ShedUpper", true);
            if (fruit.destination != null) row.putLong("Destination", fruit.destination.asLong());
            coconuts.add(row);
        });
        tag.put("Coconuts", coconuts);
        return tag;
    }
}
