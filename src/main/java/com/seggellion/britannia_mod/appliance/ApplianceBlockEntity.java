package com.seggellion.britannia_mod.appliance;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** The only server ticker in an installation; no offline catch-up. */
public final class ApplianceBlockEntity extends BlockEntity {
    public UUID installationId;
    public ApplianceFuel fuel=new ApplianceFuel();
    public ApplianceCharcoal charcoal=new ApplianceCharcoal();
    public boolean invalidFuel;
    public int geometryVersion=2;
    public long fuelSyncGameTime;
    public String geometryPiece;
    private int lastFireLevel=-1;
    private CompoundTag recoveryFuel;
    private boolean reconciled;
    public ApplianceBlockEntity(BlockPos p,BlockState s) { super(ApplianceRegistry.CONTROLLER.get(),p,s); }
    /** No comparator/inventory signal: mark our loaded chunk without vanilla's neighbor probes. */
    @Override public void setChanged(){
        if(level instanceof ServerLevel server){
            var chunk=server.getChunkSource().getChunkNow(worldPosition.getX()>>4,worldPosition.getZ()>>4);
            if(chunk!=null)chunk.setUnsaved(true);
        }
    }
    public void serverTick() {
        if(!(level instanceof ServerLevel server)) return;
        if(installationId==null){
            if(fuel.ignited()){fuel.extinguish();setChanged();}
            if(!reconciled){
                reconciled=true;ApplianceService.damage(server,worldPosition);
                ApplianceService.orphanVisuals(server,worldPosition,getBlockState(),fuel.hasWood());
            }
            return;
        }
        ApplianceStructures.Installation e=ApplianceStructures.get(server).byId(installationId);
        if(e==null||!e.root.equals(worldPosition)) {
            if(fuel.ignited()){fuel.extinguish();setChanged();}
            if(!reconciled){reconciled=true;ApplianceService.orphanVisuals(server,worldPosition,getBlockState(),fuel.hasWood());}
            return;
        }
        if(!reconciled) {
            geometryVersion=e.geometryVersion;
            geometryPiece=e.geometryVersion>=3?e.cells.get(e.root).fragment().getList("Pieces",Tag.TAG_STRING).getString(0):null;
            reconciled=true;e.dirty=true;
            if(invalidFuel){e.status=ApplianceStructures.Status.DAMAGED;ApplianceStructures.get(server).setDirty();}
            if(!ApplianceService.validateWithBudget(server,e))fuel.extinguish();
            ApplianceService.refresh(server,e,fuel.ignited());
        }
        if(Math.floorMod(server.getGameTime()+installationId.hashCode(),100)==0)ApplianceRecovery.schedule(server,e.id);
        boolean burning=fuel.ignited();boolean wood=fuel.hasWood();
        boolean valid=e.status==ApplianceStructures.Status.COMMITTED&&!e.dirty;
        if(burning && (e.dirty||server.getGameTime()-e.lastValidation>=100)) {
            valid=ApplianceService.validateWithBudget(server,e);
            if(!valid)fuel.extinguish();
        }
        if(charcoal.tickFuel(fuel,valid))setChanged();
        ApplianceRecovery.get(server).capture(server,e);
        int fire=ApplianceHeat.fireLevel(fuel);
        if(burning!=fuel.ignited()||wood!=fuel.hasWood()||lastFireLevel!=fire) {lastFireLevel=fire;setChanged();ApplianceService.refresh(server,e,fuel.ignited());synchronize();}
    }
    public int woodUnits(){return invalidFuel?0:Math.min(10,fuel.queuedTinder()+(fuel.currentFuelTicks()>0?1:0));}
    public int fireLevel(){return ApplianceHeat.fireLevel(fuel);}
    public double heatOutput01(){return ApplianceHeat.heatOutput01(fuel);}
    public long remainingActiveTicks(){return fuel.remainingActiveTicks();}
    public int pendingTinderClaim(){return fuel.pendingTinder();}
    public boolean effectsBurning(){return !invalidFuel&&fuel.ignited()&&getBlockState().getValue(AppliancePartBlock.VISUAL)==ApplianceVisual.LIT;}
    public double predictedFuelUnits(float partialTick){double units=ApplianceHeat.state(fuel).effectiveUnits();if(effectsBurning()&&level!=null)units-=Math.max(0,level.getGameTime()+partialTick-fuelSyncGameTime)/ApplianceFuel.TICKS_PER_TINDER;return Math.max(0,units);}
    public net.minecraft.world.phys.AABB getRenderBoundingBox(){
        var bounds=ApplianceCorrectedGeometry.rotate(new net.minecraft.world.phys.AABB(-1,0,-.5,2,4,3),getBlockState().getValue(AppliancePartBlock.FACING));return bounds.move(worldPosition);
    }
    @Override public net.neoforged.neoforge.client.model.data.ModelData getModelData(){
        if(geometryVersion<3||!(getBlockState().getBlock() instanceof ApplianceRootBlock r))return net.neoforged.neoforge.client.model.data.ModelData.EMPTY;
        return net.neoforged.neoforge.client.model.data.ModelData.builder().with(ApplianceRenderData.PROPERTY,new ApplianceRenderData(java.util.List.of(geometryPiece==null?ApplianceCorrectedGeometry.rootPiece(r.variant.kind(),geometryVersion):geometryPiece),getBlockState().getValue(AppliancePartBlock.FACING),net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(),new CompoundTag())).build();
    }
    public void synchronize() {
        setChanged();if(level instanceof ServerLevel server && installationId!=null) {
            var e=ApplianceStructures.get(server).byId(installationId);if(e!=null)ApplianceRecovery.get(server).capture(server,e);
        }
        if(level!=null)level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),Block.UPDATE_CLIENTS);
    }
    @Override protected void saveAdditional(CompoundTag t,HolderLookup.Provider p) {
        super.saveAdditional(t,p);if(installationId!=null)t.putUUID("Installation",installationId);
        t.putInt("Geometry",geometryVersion);
        if(geometryPiece!=null)t.putString("Piece",geometryPiece);
        t.putInt("Queued",fuel.queuedTinder());t.putInt("CurrentTicks",fuel.currentFuelTicks());t.putBoolean("Ignited",fuel.ignited());
        t.putInt("FuelSchema",ApplianceFuel.SCHEMA);t.putInt("PendingTinder",fuel.pendingTinder());
        t.putInt("PendingCharcoal",charcoal.pending());
        if(recoveryFuel!=null)t.put("FuelRecovery",recoveryFuel.copy());
    }
    @Override protected void loadAdditional(CompoundTag t,HolderLookup.Provider p) {
        int previousGeometry=geometryVersion;String previousPiece=geometryPiece;
        super.loadAdditional(t,p);installationId=t.hasUUID("Installation")?t.getUUID("Installation"):null;
        geometryVersion=t.contains("Geometry",Tag.TAG_INT)?t.getInt("Geometry"):2;fuelSyncGameTime=t.getLong("FuelAt");
        geometryPiece=t.contains("Piece",Tag.TAG_STRING)&&ApplianceCorrectedGeometry.pieceIds().contains(t.getString("Piece"))?t.getString("Piece"):null;
        invalidFuel=t.contains("FuelRecovery");
        recoveryFuel=invalidFuel?(t.contains("FuelRecovery",Tag.TAG_COMPOUND)?t.getCompound("FuelRecovery").copy():t.copy()):null;
        try{
            if(!t.contains("Queued",Tag.TAG_INT)||!t.contains("CurrentTicks",Tag.TAG_INT)||!t.contains("Ignited",Tag.TAG_BYTE)
                    ||t.contains("Installation")&&!t.hasUUID("Installation"))throw new IllegalArgumentException("Malformed appliance runtime fields");
            if(t.contains("PendingCharcoal")&&!t.contains("PendingCharcoal",Tag.TAG_INT))throw new IllegalArgumentException("Malformed charcoal claim");
            charcoal=new ApplianceCharcoal(t.getInt("PendingCharcoal"));
            if (!t.contains("FuelSchema")) {
                if(t.contains("PendingTinder"))throw new IllegalArgumentException("Unversioned pending claim");
                fuel=ApplianceFuel.migrateLegacy(t.getInt("Queued"),t.getInt("CurrentTicks"),t.getBoolean("Ignited"));
            } else {
                if(!t.contains("FuelSchema",Tag.TAG_INT)||!t.contains("PendingTinder",Tag.TAG_INT))throw new IllegalArgumentException("Unknown/malformed fuel schema");
                if(t.getInt("FuelSchema")==2)
                    fuel=ApplianceFuel.migratePolish(t.getInt("Queued"),t.getInt("CurrentTicks"),t.getBoolean("Ignited"),t.getInt("PendingTinder"));
                else if(t.getInt("FuelSchema")==ApplianceFuel.SCHEMA)
                    fuel=ApplianceFuel.restore(new ApplianceFuel.Snapshot(t.getInt("Queued"),t.getInt("CurrentTicks"),t.getBoolean("Ignited"),t.getInt("PendingTinder")));
                else throw new IllegalArgumentException("Unknown fuel schema");
            }
        }
        catch(IllegalArgumentException ex){fuel=new ApplianceFuel();invalidFuel=true;recoveryFuel=t.copy();}
        reconciled=false;
        requestModelDataUpdate();
        if(level!=null&&level.isClientSide&&(previousGeometry!=geometryVersion||!java.util.Objects.equals(previousPiece,geometryPiece)))
            level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),Block.UPDATE_CLIENTS);
    }
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider p) {CompoundTag t=saveWithoutMetadata(p);t.putLong("FuelAt",level==null?0:level.getGameTime());return t;}
    @Override public ClientboundBlockEntityDataPacket getUpdatePacket() {return ClientboundBlockEntityDataPacket.create(this);}
}
