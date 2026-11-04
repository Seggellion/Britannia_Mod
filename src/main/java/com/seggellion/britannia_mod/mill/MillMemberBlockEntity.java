package com.seggellion.britannia_mod.mill;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/** Members retain their installation UUID so cleanup cannot remove an unrelated replacement. */
public class MillMemberBlockEntity extends BlockEntity {
    public UUID installationId;
    public BlockPos root;
    private CompoundTag unknownIdentity;

    public MillMemberBlockEntity(BlockPos pos,BlockState state) { this(MillRegistry.MEMBER.get(),pos,state); }
    protected MillMemberBlockEntity(BlockEntityType<?> type,BlockPos pos,BlockState state) {
        super(type,pos,state);root=pos.immutable();
    }
    /** No comparator signal: vanilla's conductor probe can force a neighboring unloaded chunk. */
    @Override public void setChanged() {
        if(level instanceof ServerLevel server) {
            var chunk=server.getChunkSource().getChunkNow(worldPosition.getX()>>4,worldPosition.getZ()>>4);
            if(chunk!=null) chunk.setUnsaved(true);
        }
    }
    public void initialize(UUID id,BlockPos anchor) {
        if(installationId!=null || unknownIdentity!=null) throw new IllegalStateException("Member already owns an identity");
        installationId=id;root=anchor.immutable();setChanged();
    }
    @Override public void onLoad() {
        super.onLoad();
        if(level instanceof ServerLevel server && getBlockState().getBlock() instanceof MillBlock)
            server.scheduleTick(worldPosition,MillRegistry.MILL.get(),1);
    }
    @Override protected void saveAdditional(CompoundTag tag,HolderLookup.Provider registries) {
        super.saveAdditional(tag,registries);
        if(unknownIdentity!=null) {tag.put("UnrecognizedMillIdentity",unknownIdentity.copy());return;}
        tag.putInt("MillSchema",1);
        if(installationId!=null) {tag.putUUID("InstallationId",installationId);tag.putLong("Root",root.asLong());}
    }
    @Override protected void loadAdditional(CompoundTag tag,HolderLookup.Provider registries) {
        super.loadAdditional(tag,registries);installationId=null;root=worldPosition;unknownIdentity=null;
        if(tag.contains("UnrecognizedMillIdentity",Tag.TAG_COMPOUND)) {unknownIdentity=tag.getCompound("UnrecognizedMillIdentity").copy();return;}
        if(!tag.contains("MillSchema",Tag.TAG_INT) || tag.getInt("MillSchema")!=1
                || !tag.hasUUID("InstallationId") || !tag.contains("Root",Tag.TAG_LONG)) {
            unknownIdentity=tag.copy();return;
        }
        installationId=tag.getUUID("InstallationId");root=BlockPos.of(tag.getLong("Root"));
    }
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider registries) { return new CompoundTag(); }
    @Override public void handleUpdateTag(CompoundTag tag,HolderLookup.Provider registries) {}
}
