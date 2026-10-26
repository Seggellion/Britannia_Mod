package com.seggellion.britannia_mod.appliance;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import org.slf4j.Logger;
import com.mojang.logging.LogUtils;

/** Per-dimension identity and restoration authority. Runtime fuel lives only in the root BE. */
public final class ApplianceStructures extends SavedData {
    private static final Logger LOG = LogUtils.getLogger();
    public enum Status { PREPARING, COMMITTED, REMOVING, DAMAGED }
    public record Cell(BlockState original, CompoundTag roofData, BlockState placed) {
        public Cell { roofData = roofData.copy(); }
    }
    public static final class Installation {
        public final UUID id, creator, house;
        public final ApplianceVariant variant;
        public final BlockPos root, terminal;
        public final Direction facing;
        public final LinkedHashMap<BlockPos,Cell> cells;
        public Status status;
        public boolean dirty = true;
        public long lastValidation = Long.MIN_VALUE;
        /** Actual explicit BlockState reads in the last validation, excluding state synchronization. */
        public int lastValidationReads;
        public int planningColumnReads;
        public Installation(UUID id, UUID creator, UUID house, ApplianceVariant variant, BlockPos root,
                Direction facing, BlockPos terminal, Map<BlockPos,Cell> cells, Status status) {
            this.id=id;this.creator=creator;this.house=house;this.variant=variant;this.root=root.immutable();
            this.facing=facing;this.terminal=terminal.immutable();this.cells=new LinkedHashMap<>(cells);this.status=status;
        }
    }
    private final Map<UUID,Installation> installations = new LinkedHashMap<>();
    private final Map<BlockPos,UUID> membership = new HashMap<>();
    private final Map<Long,Set<UUID>> skyColumns = new HashMap<>();
    private final Map<BlockPos,Set<UUID>> watched = new HashMap<>();
    private final ListTag rejected = new ListTag();
    private CompoundTag unknownSchema;
    public boolean quarantined() { return unknownSchema!=null||!rejected.isEmpty(); }
    private static long column(BlockPos p) { return ((long)p.getX()<<32) ^ (p.getZ()&0xffffffffL); }
    public static ApplianceStructures get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(new Factory<>(ApplianceStructures::new,ApplianceStructures::load),"britannia_appliances");
    }
    public Collection<Installation> all() { return Collections.unmodifiableCollection(installations.values()); }
    public Installation byId(UUID id) { return installations.get(id); }
    public Installation at(BlockPos pos) { return installations.get(membership.get(pos)); }
    public boolean add(Installation entry) {
        if (installations.containsKey(entry.id) || entry.cells.keySet().stream().anyMatch(membership::containsKey)) return false;
        installations.put(entry.id,entry);entry.cells.keySet().forEach(p->membership.put(p,entry.id));
        skyColumns.computeIfAbsent(column(entry.terminal),k->new HashSet<>()).add(entry.id);
        ApplianceService.envelope(entry).forEach(p->watched.computeIfAbsent(p,k->new HashSet<>()).add(entry.id));
        setDirty();return true;
    }
    public void remove(Installation entry) {
        if (installations.remove(entry.id,entry)) {
            entry.cells.keySet().forEach(p->membership.remove(p,entry.id));
            long key=column(entry.terminal);Set<UUID> ids=skyColumns.get(key);if(ids!=null){ids.remove(entry.id);if(ids.isEmpty())skyColumns.remove(key);}
            ApplianceService.envelope(entry).forEach(p->{Set<UUID> watchedIds=watched.get(p);if(watchedIds!=null){watchedIds.remove(entry.id);if(watchedIds.isEmpty())watched.remove(p);}});
            setDirty();
        }
    }
    public List<Installation> affected(BlockPos pos) {
        Set<UUID> ids=new HashSet<>(watched.getOrDefault(pos,Set.of()));
        for(UUID id:skyColumns.getOrDefault(column(pos),Set.of())){Installation e=installations.get(id);if(e!=null&&pos.getY()>=e.root.getY()+e.variant.kind().height())ids.add(id);}
        return ids.stream().map(installations::get).filter(Objects::nonNull).toList();
    }
    public boolean hasHouse(UUID house) { return house!=null && installations.values().stream().anyMatch(e->house.equals(e.house)); }
    public static ApplianceStructures load(CompoundTag tag, HolderLookup.Provider provider) {
        ApplianceStructures data=new ApplianceStructures();
        if (!tag.contains("Schema",Tag.TAG_INT)||tag.getInt("Schema")!=1
                ||!(tag.get("Installations") instanceof ListTag entries)||(!entries.isEmpty()&&entries.getElementType()!=Tag.TAG_COMPOUND)
                ||tag.contains("Rejected")&&(!(tag.get("Rejected") instanceof ListTag rejectedRows)||(!rejectedRows.isEmpty()&&rejectedRows.getElementType()!=Tag.TAG_COMPOUND))) {
            data.unknownSchema=tag.copy();LOG.error("Unsupported or malformed appliance journal; preserving journal/world blocks without refunds");return data;
        }
        data.rejected.addAll(tag.getList("Rejected",Tag.TAG_COMPOUND).copy());
        if(entries.size()>10000){data.unknownSchema=tag.copy();LOG.error("Oversized appliance journal retained in quarantine");return data;}
        for(int i=0;i<Math.min(entries.size(),10000);i++) {
            try {
                CompoundTag e=entries.getCompound(i);
                if(!e.hasUUID("Id")||!e.hasUUID("Creator")||e.contains("House")&&!e.hasUUID("House")
                        ||!e.contains("Variant",Tag.TAG_STRING)||!e.contains("Facing",Tag.TAG_STRING)||!e.contains("Status",Tag.TAG_STRING)
                        ||!e.contains("Root",Tag.TAG_LONG)||!e.contains("Terminal",Tag.TAG_LONG)
                        ||!(e.get("Cells") instanceof ListTag encodedCells)||(!encodedCells.isEmpty()&&encodedCells.getElementType()!=Tag.TAG_COMPOUND))
                    throw new IllegalArgumentException("malformed entry fields");
                LinkedHashMap<BlockPos,Cell> cells=new LinkedHashMap<>();
                ListTag rows=e.getList("Cells",Tag.TAG_COMPOUND);
                if(rows.isEmpty()||rows.size()>128) throw new IllegalArgumentException("cell count");
                for(int j=0;j<rows.size();j++) {
                    CompoundTag c=rows.getCompound(j);BlockPos pos=BlockPos.of(c.getLong("Pos"));
                    if(!c.contains("Pos",Tag.TAG_LONG)||!c.contains("Original",Tag.TAG_COMPOUND)
                            ||!c.contains("Placed",Tag.TAG_COMPOUND)||!c.contains("Roof",Tag.TAG_COMPOUND))
                        throw new IllegalArgumentException("malformed cell fields");
                    BlockState original=readState(provider,c.getCompound("Original"));
                    BlockState placed=readState(provider,c.getCompound("Placed"));
                    if (!(placed.getBlock() instanceof AppliancePartBlock || placed.getBlock() instanceof ApplianceChimneyBlock)) throw new IllegalArgumentException("unknown installed block");
                    if(!ApplianceRoofAdapter.validPayload(original,c.getCompound("Roof"))) throw new IllegalArgumentException("invalid original roof data");
                    if(cells.put(pos,new Cell(original,c.getCompound("Roof"),placed))!=null) throw new IllegalArgumentException("duplicate cell");
                }
                Direction facing=Direction.byName(e.getString("Facing"));
                if(facing==null || !facing.getAxis().isHorizontal()) throw new IllegalArgumentException("facing");
                Installation entry=new Installation(e.getUUID("Id"),e.getUUID("Creator"),e.hasUUID("House")?e.getUUID("House"):null,
                        ApplianceVariant.valueOf(e.getString("Variant")),BlockPos.of(e.getLong("Root")),facing,BlockPos.of(e.getLong("Terminal")),cells,Status.valueOf(e.getString("Status")));
                if(!validContract(entry)||!data.add(entry)) throw new IllegalArgumentException("geometry/variant/membership conflict");
            } catch(RuntimeException ex) { data.rejected.add(entries.getCompound(i).copy());data.setDirty();LOG.error("Invalid appliance journal entry {} retained for manual recovery; no drops awarded: {}",i,ex.toString()); }
        }
        return data;
    }
    /** A saved record cannot redefine a deed's footprint, material, facing, or restoration scope. */
    private static boolean validContract(Installation e){
        Set<BlockPos> expected=new HashSet<>();
        for(BlockPos local:ApplianceGeometry.cells(e.variant.kind())){
            BlockPos p=ApplianceGeometry.world(e.root,e.facing,local);expected.add(p);
            Cell c=e.cells.get(p);if(c==null||!c.original().isAir()||!c.roofData().isEmpty())return false;
            BlockState placed=c.placed();
            if(!(placed.getBlock() instanceof AppliancePartBlock part)||part.variant!=e.variant
                    ||(placed.getBlock() instanceof ApplianceRootBlock)!=p.equals(e.root)
                    ||placed.getValue(AppliancePartBlock.PART)!=ApplianceGeometry.index(e.variant.kind(),local)
                    ||placed.getValue(AppliancePartBlock.FACING)!=e.facing)return false;
        }
        BlockPos start=ApplianceGeometry.world(e.root,e.facing,new BlockPos(0,e.variant.kind().height(),1));
        if(e.terminal.getX()!=start.getX()||e.terminal.getZ()!=start.getZ()
                ||e.terminal.getY()<start.getY()+1||e.terminal.getY()-start.getY()+1>ChimneyPlanner.MAX_CHIMNEY_CELLS)return false;
        int highest=start.getY()-1;
        for(int y=start.getY();y<=e.terminal.getY();y++){
            BlockPos p=new BlockPos(start.getX(),y,start.getZ());expected.add(p);Cell c=e.cells.get(p);
            if(c==null||!(c.placed().getBlock() instanceof ApplianceChimneyBlock chimney)||chimney.material!=e.variant.material())return false;
            if(!c.original().isAir())highest=y;
        }
        if(e.terminal.getY()!=(highest<start.getY()?start.getY()+1:highest+2))return false;
        for(int y=start.getY();y<=e.terminal.getY();y++){
            Cell c=e.cells.get(new BlockPos(start.getX(),y,start.getZ()));
            ApplianceChimneyBlock.Section section=y==e.terminal.getY()?ApplianceChimneyBlock.Section.CAP
                    :y==highest?(ApplianceRoofAdapter.isSlope(c.original())?ApplianceChimneyBlock.Section.SLOPE:ApplianceChimneyBlock.Section.FLAT)
                    :ApplianceChimneyBlock.Section.SHAFT;
            Direction facing=section==ApplianceChimneyBlock.Section.SLOPE?ApplianceRoofAdapter.roofFacing(c.original()):e.facing;
            if(c.placed().getValue(ApplianceChimneyBlock.SECTION)!=section||c.placed().getValue(ApplianceChimneyBlock.FACING)!=facing)return false;
        }
        return expected.equals(e.cells.keySet());
    }
    private static BlockState readState(HolderLookup.Provider provider,CompoundTag encoded){
        BlockState state=NbtUtils.readBlockState(provider.lookupOrThrow(Registries.BLOCK),encoded);
        if(!NbtUtils.writeBlockState(state).equals(encoded))throw new IllegalArgumentException("unknown/noncanonical block state retained for recovery");
        return state;
    }
    @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
        if(unknownSchema!=null)return unknownSchema.copy();
        tag.putInt("Schema",1);ListTag entries=new ListTag();
        for(Installation e:installations.values()) {
            CompoundTag row=new CompoundTag();row.putUUID("Id",e.id);row.putUUID("Creator",e.creator);
            if(e.house!=null)row.putUUID("House",e.house);
            row.putString("Variant",e.variant.name());row.putString("Facing",e.facing.getSerializedName());
            row.putLong("Root",e.root.asLong());row.putLong("Terminal",e.terminal.asLong());row.putString("Status",e.status.name());
            ListTag cells=new ListTag();
            e.cells.forEach((p,c)-> {CompoundTag r=new CompoundTag();r.putLong("Pos",p.asLong());r.put("Original",NbtUtils.writeBlockState(c.original()));r.put("Placed",NbtUtils.writeBlockState(c.placed()));r.put("Roof",c.roofData().copy());cells.add(r);});
            row.put("Cells",cells);entries.add(row);
        }
        tag.put("Installations",entries);if(!rejected.isEmpty())tag.put("Rejected",rejected.copy());return tag;
    }
}
