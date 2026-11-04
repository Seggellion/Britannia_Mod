package com.seggellion.britannia_mod.mill;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.saveddata.SavedData;

/** Per-dimension installation authority, including refunds whose item-entity delivery was vetoed. */
public final class MillStructures extends SavedData {
    public enum Status { PREPARING, COMMITTED, REMOVING, DAMAGED }
    public static final class Installation {
        public final UUID id,creator,house;
        public final BlockPos root;
        public final Direction facing;
        public MillContents contents;
        public Status status;
        public boolean paid;
        public boolean stagingHere;
        public long epoch;
        long lastWorkTick=Long.MIN_VALUE;
        boolean invalidJob;
        boolean delivering;
        final Set<Long> unloadingChunks=new HashSet<>();
        final Set<BlockPos> cleanup=new LinkedHashSet<>();
        final List<ItemStack> owed=new ArrayList<>();

        public Installation(UUID id,UUID creator,UUID house,BlockPos root,Direction facing) {
            if(id==null || creator==null || root==null || facing==null || !facing.getAxis().isHorizontal()) throw new IllegalArgumentException("Mill installation");
            this.id=id;this.creator=creator;this.house=house;this.root=root.immutable();this.facing=facing;
            contents=new MillContents();status=Status.PREPARING;
        }
        public List<ItemStack> owed() { return owed.stream().map(ItemStack::copy).toList(); }
        public Set<BlockPos> cleanup() { return Set.copyOf(cleanup); }
    }

    private final Map<UUID,Installation> entries=new LinkedHashMap<>();
    private final Map<BlockPos,UUID> membership=new HashMap<>();
    private final Map<Long,Set<UUID>> chunks=new HashMap<>();
    private final ListTag rejected=new ListTag();
    private CompoundTag unknown;

    public static MillStructures get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(new Factory<>(MillStructures::new,MillStructures::load),"britannia_grain_mills");
    }
    public boolean quarantined() { return unknown!=null || !rejected.isEmpty(); }
    public Installation byId(UUID id) { return entries.get(id); }
    public Installation at(BlockPos pos) { return entries.get(membership.get(pos)); }
    public Collection<Installation> all() { return Collections.unmodifiableCollection(entries.values()); }
    public List<Installation> inChunk(ChunkPos chunk) {
        return chunks.getOrDefault(chunk.toLong(),Set.of()).stream().map(entries::get).toList();
    }
    public boolean add(Installation entry) {
        return !quarantined() && index(entry);
    }
    private boolean index(Installation entry) {
        var cells=MillGeometry.cells(entry.root,entry.facing);
        if(entries.containsKey(entry.id) || cells.stream().anyMatch(membership::containsKey)) return false;
        entries.put(entry.id,entry);
        for(var cell:cells) {
            membership.put(cell,entry.id);
        }
        for(long chunk:watchedChunks(entry)) chunks.computeIfAbsent(chunk,key->new HashSet<>()).add(entry.id);
        setDirty();return true;
    }
    public void remove(Installation entry) {
        if(!entries.remove(entry.id,entry)) return;
        for(var cell:MillGeometry.cells(entry.root,entry.facing)) {
            membership.remove(cell,entry.id);
        }
        for(long key:watchedChunks(entry)) {
            var ids=chunks.get(key);if(ids!=null) {ids.remove(entry.id);if(ids.isEmpty()) chunks.remove(key);}
        }
        setDirty();
    }
    /** Outlet chunks wake pending delivery without reserving or protecting an ordinary outlet block. */
    private static Set<Long> watchedChunks(Installation e) {
        var watched=new HashSet<Long>();for(var p:MillGeometry.cells(e.root,e.facing))watched.add(ChunkPos.asLong(p));
        watched.add(ChunkPos.asLong(BlockPos.containing(MillGeometry.world(e.root,e.facing,new net.minecraft.world.phys.Vec3(1,.35,-.6)))));return watched;
    }

    @Override public CompoundTag save(CompoundTag tag,HolderLookup.Provider registries) {
        if(unknown!=null) return unknown.copy();
        tag.putInt("Schema",1);tag.put("Rejected",rejected.copy());
        var rows=new ListTag();
        for(var entry:entries.values()) {
            var row=new CompoundTag();row.putUUID("Id",entry.id);row.putUUID("Creator",entry.creator);
            if(entry.house!=null) row.putUUID("House",entry.house);
            row.putLong("Root",entry.root.asLong());row.putString("Facing",entry.facing.getName());
            row.putString("Status",entry.status.name());row.putBoolean("Paid",entry.paid);row.putLong("Epoch",entry.epoch);
            row.put("Contents",entry.contents.save(registries));
            row.putLongArray("Cleanup",entry.cleanup.stream().mapToLong(BlockPos::asLong).toArray());
            row.put("Owed",MillContents.saveStacks(entry.owed,registries));rows.add(row);
        }
        tag.put("Installations",rows);return tag;
    }

    public static MillStructures load(CompoundTag tag,HolderLookup.Provider registries) {
        var data=new MillStructures();
        if(!tag.contains("Schema",Tag.TAG_INT) || tag.getInt("Schema")!=1 || !compoundList(tag,"Installations")
                || !compoundList(tag,"Rejected") || tag.getList("Installations",Tag.TAG_COMPOUND).size()>10000) {
            data.unknown=tag.copy();return data;
        }
        data.rejected.addAll(tag.getList("Rejected",Tag.TAG_COMPOUND).copy());
        for(var element:tag.getList("Installations",Tag.TAG_COMPOUND)) {
            var row=(CompoundTag)element;
            try {
                if(!row.hasUUID("Id") || !row.hasUUID("Creator") || row.contains("House") && !row.hasUUID("House")
                        || !row.contains("Root",Tag.TAG_LONG) || !row.contains("Facing",Tag.TAG_STRING)
                        || !row.contains("Status",Tag.TAG_STRING) || !row.contains("Paid",Tag.TAG_BYTE)
                        || !row.contains("Epoch",Tag.TAG_LONG) || !row.contains("Contents",Tag.TAG_COMPOUND)
                        || !row.contains("Cleanup",Tag.TAG_LONG_ARRAY)) throw new IllegalArgumentException("Installation fields");
                var entry=new Installation(row.getUUID("Id"),row.getUUID("Creator"),row.hasUUID("House")?row.getUUID("House"):null,
                        BlockPos.of(row.getLong("Root")),Direction.byName(row.getString("Facing")));
                entry.status=Status.valueOf(row.getString("Status"));
                byte paid=row.getByte("Paid");if(paid!=0 && paid!=1) throw new IllegalArgumentException("Paid flag");
                entry.paid=paid==1;entry.epoch=row.getLong("Epoch");
                if(entry.epoch<0 || (entry.status==Status.COMMITTED)!=entry.paid) throw new IllegalArgumentException("Installation payment/epoch");
                entry.contents=MillContents.load(row.getCompound("Contents"),registries);
                if(entry.contents.job().isPresent() && entry.contents.job().get().epoch()!=entry.epoch) throw new IllegalArgumentException("Job/installation epoch mismatch");
                // A saved job cannot prove a living, actively holding operator. Return its exact payment.
                if(entry.contents.job().isPresent()) {
                    if(!MillingRecipe.validSnapshot(entry.contents.job().orElseThrow())) throw new IllegalArgumentException("Invalid legacy work snapshot");
                    entry.contents.cancelAttempt();
                }
                if(entry.status!=Status.COMMITTED && !entry.contents.empty()) throw new IllegalArgumentException("Contents outside committed installation");
                var cells=MillGeometry.cells(entry.root,entry.facing);
                long[] cleanup=row.getLongArray("Cleanup");if(cleanup.length>18) throw new IllegalArgumentException("Cleanup size");
                for(long cell:cleanup) if(!cells.contains(BlockPos.of(cell)) || !entry.cleanup.add(BlockPos.of(cell))) throw new IllegalArgumentException("Cleanup cell");
                entry.owed.addAll(MillContents.loadStacks(row,"Owed",registries,MillContents.CAPACITY+2));
                if((entry.status==Status.COMMITTED || entry.status==Status.PREPARING) && (!entry.cleanup.isEmpty() || !entry.owed.isEmpty())
                        || !entry.owed.isEmpty() && !entry.contents.empty()) throw new IllegalArgumentException("Duplicated recovery ownership");
                if(!data.index(entry)) throw new IllegalArgumentException("Overlapping installation identity");
            } catch(RuntimeException invalid) { data.rejected.add(row.copy()); }
        }
        return data;
    }

    private static boolean compoundList(CompoundTag parent,String key) {
        return parent.get(key) instanceof ListTag list && (list.isEmpty() || list.getElementType()==Tag.TAG_COMPOUND);
    }
}
