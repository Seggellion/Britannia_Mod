package com.seggellion.britannia_mod.cannon;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.saveddata.SavedData;

/** Sole authority for members, floor reservations and the exact paid deed. Never infer refunds from blocks. */
public final class CannonStructures extends SavedData {
    public enum Status { PREPARING, ACTIVE, RECOVERY }
    public static final class Installation {
        public final UUID id,creator,house;
        public final BlockPos root;
        public final Direction facing;
        public Status status=Status.PREPARING;
        ItemStack deed=ItemStack.EMPTY;
        CannonLoad contents=CannonLoad.empty();
        CannonAim aim=CannonAim.NEUTRAL;
        long epoch,lastAimTick=Long.MIN_VALUE;
        boolean staging,delivering;
        final Set<BlockPos> pending=new LinkedHashSet<>();
        final Set<Long> unloading=new HashSet<>();
        public Installation(UUID id,UUID creator,UUID house,BlockPos root,Direction facing) {
            if(id==null||creator==null||root==null||facing==null||!facing.getAxis().isHorizontal())throw new IllegalArgumentException("Cannon identity");
            this.id=id;this.creator=creator;this.house=house;this.root=root.immutable();this.facing=facing;
        }
        public ItemStack paidDeed(){return deed.copy();}
        public CannonLoad contents(){return contents;}
        public CannonAim aim(){return aim;}
        public long epoch(){return epoch;}
        public Set<BlockPos> pendingCleanup(){return Set.copyOf(pending);}
    }
    private final Map<UUID,Installation> entries=new LinkedHashMap<>();
    private final Map<BlockPos,UUID> claims=new HashMap<>();
    private final Map<Long,Set<UUID>> chunks=new HashMap<>();
    private final ListTag rejected=new ListTag();
    private CompoundTag unknown;
    public static CannonStructures get(ServerLevel l){return l.getDataStorage().computeIfAbsent(new Factory<>(CannonStructures::new,CannonStructures::load),"britannia_cannons");}
    public boolean quarantined(){return unknown!=null||!rejected.isEmpty();}
    public Installation byId(UUID id){return entries.get(id);}
    public Installation at(BlockPos p){return entries.get(claims.get(p));}
    public Collection<Installation> all(){return Collections.unmodifiableCollection(entries.values());}
    public List<Installation> inChunk(ChunkPos p){return chunks.getOrDefault(p.toLong(),Set.of()).stream().map(entries::get).toList();}
    public static Set<BlockPos> claimCells(Installation e){var all=new LinkedHashSet<>(CannonGeometry.cells(e.root,e.facing));all.addAll(CannonGeometry.supports(e.root,e.facing));return all;}
    public boolean add(Installation e){return !quarantined()&&index(e);}
    private boolean index(Installation e){
        var cells=claimCells(e);if(entries.containsKey(e.id)||cells.stream().anyMatch(claims::containsKey))return false;
        entries.put(e.id,e);for(var p:cells){claims.put(p,e.id);chunks.computeIfAbsent(ChunkPos.asLong(p),key->new HashSet<>()).add(e.id);}setDirty();return true;
    }
    public void remove(Installation e){
        if(!entries.remove(e.id,e))return;
        for(var p:claimCells(e)){claims.remove(p,e.id);var ids=chunks.get(ChunkPos.asLong(p));if(ids!=null){ids.remove(e.id);if(ids.isEmpty())chunks.remove(ChunkPos.asLong(p));}}setDirty();
    }
    @Override public CompoundTag save(CompoundTag tag,HolderLookup.Provider provider){
        if(unknown!=null)return unknown.copy();tag.putInt("Schema",2);tag.put("Rejected",rejected.copy());var rows=new ListTag();
        for(var e:entries.values()){
            var row=new CompoundTag();row.putUUID("Id",e.id);row.putUUID("Creator",e.creator);if(e.house!=null)row.putUUID("House",e.house);
            row.putLong("Root",e.root.asLong());row.putString("Facing",e.facing.getName());row.putString("Status",e.status.name());
            row.put("PaidDeed",e.deed.isEmpty()?new CompoundTag():e.deed.save(provider));
            row.put("Load",e.contents.save(provider));row.putInt("Yaw",e.aim.yaw());row.putInt("Pitch",e.aim.pitch());row.putLong("Epoch",e.epoch);
            row.putLongArray("Pending",e.pending.stream().mapToLong(BlockPos::asLong).toArray());rows.add(row);
        }tag.put("Installations",rows);return tag;
    }
    public static CannonStructures load(CompoundTag tag,HolderLookup.Provider provider){
        var data=new CannonStructures();
        int schema=tag.getInt("Schema");
        if(!tag.contains("Schema",Tag.TAG_INT)||(schema!=1&&schema!=2)||!list(tag,"Installations")||!list(tag,"Rejected")||tag.getList("Installations",Tag.TAG_COMPOUND).size()>10000){data.unknown=tag.copy();return data;}
        data.rejected.addAll(tag.getList("Rejected",Tag.TAG_COMPOUND).copy());
        for(var raw:tag.getList("Installations",Tag.TAG_COMPOUND))try{
            var row=(CompoundTag)raw;
            if(!row.hasUUID("Id")||!row.hasUUID("Creator")||row.contains("House")&&!row.hasUUID("House")
                    ||!row.contains("Root",Tag.TAG_LONG)||!row.contains("Facing",Tag.TAG_STRING)||!row.contains("Status",Tag.TAG_STRING)
                    ||!row.contains("PaidDeed",Tag.TAG_COMPOUND)||!row.contains("Pending",Tag.TAG_LONG_ARRAY))throw new IllegalArgumentException("Cannon fields");
            var e=new Installation(row.getUUID("Id"),row.getUUID("Creator"),row.hasUUID("House")?row.getUUID("House"):null,BlockPos.of(row.getLong("Root")),Direction.byName(row.getString("Facing")));
            e.status=Status.valueOf(row.getString("Status"));var paid=row.getCompound("PaidDeed");
            e.deed=paid.isEmpty()?ItemStack.EMPTY:ItemStack.parse(provider,paid).orElseThrow();
            if(schema==2){
                if(!row.contains("Load",Tag.TAG_COMPOUND)||!row.contains("Yaw",Tag.TAG_INT)||!row.contains("Pitch",Tag.TAG_INT)||!row.contains("Epoch",Tag.TAG_LONG))throw new IllegalArgumentException("Cannon state fields");
                e.contents=CannonLoad.load(row.getCompound("Load"),provider);e.aim=new CannonAim(row.getInt("Yaw"),row.getInt("Pitch"));e.epoch=row.getLong("Epoch");
                if(e.epoch<0||e.status==Status.PREPARING&&(!e.contents.isEmpty()||!e.aim.equals(CannonAim.NEUTRAL)))throw new IllegalArgumentException("Cannon state epoch");
            }
            if(!e.deed.isEmpty()&&(e.deed.getCount()!=1||!BuiltInRegistries.ITEM.getKey(e.deed.getItem()).toString().equals("britannia_mod:cannon_deed")))throw new IllegalArgumentException("Cannon deed receipt");
            var cells=CannonGeometry.cells(e.root,e.facing);var pending=row.getLongArray("Pending");
            if(pending.length>CannonGeometry.CELLS)throw new IllegalArgumentException("Cleanup size");
            for(long p:pending)if(!cells.contains(BlockPos.of(p))||!e.pending.add(BlockPos.of(p)))throw new IllegalArgumentException("Cleanup cell");
            if(e.status!=Status.RECOVERY&&!e.pending.isEmpty()||e.status==Status.PREPARING&&!e.deed.isEmpty())throw new IllegalArgumentException("Cannon transaction state");
            if(!data.index(e))throw new IllegalArgumentException("Overlapping cannon claims");
        }catch(RuntimeException invalid){data.rejected.add(raw.copy());}
        return data;
    }
    private static boolean list(CompoundTag tag,String key){return tag.get(key) instanceof ListTag l&&(l.isEmpty()||l.getElementType()==Tag.TAG_COMPOUND);}
}
