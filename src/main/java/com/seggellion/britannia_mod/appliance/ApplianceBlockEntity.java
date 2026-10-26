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
    public boolean invalidFuel;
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
            reconciled=true;e.dirty=true;
            if(invalidFuel){e.status=ApplianceStructures.Status.DAMAGED;ApplianceStructures.get(server).setDirty();}
            if(!ApplianceService.validateWithBudget(server,e))fuel.extinguish();
            ApplianceService.refresh(server,e,fuel.ignited());
        }
        boolean burning=fuel.ignited();boolean wood=fuel.hasWood();
        boolean valid=e.status==ApplianceStructures.Status.COMMITTED&&!e.dirty;
        if(burning && (e.dirty||server.getGameTime()-e.lastValidation>=100)) {
            valid=ApplianceService.validateWithBudget(server,e);
            if(!valid)fuel.extinguish();
        }
        if(fuel.tick(valid))setChanged();
        if(burning!=fuel.ignited()||wood!=fuel.hasWood()) {setChanged();ApplianceService.refresh(server,e,fuel.ignited());}
    }
    public void synchronize() {
        setChanged();if(level!=null)level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),Block.UPDATE_CLIENTS);
    }
    @Override protected void saveAdditional(CompoundTag t,HolderLookup.Provider p) {
        super.saveAdditional(t,p);if(installationId!=null)t.putUUID("Installation",installationId);
        t.putInt("Queued",fuel.queuedTinder());t.putInt("CurrentTicks",fuel.currentFuelTicks());t.putBoolean("Ignited",fuel.ignited());
        if(recoveryFuel!=null)t.put("FuelRecovery",recoveryFuel.copy());
    }
    @Override protected void loadAdditional(CompoundTag t,HolderLookup.Provider p) {
        super.loadAdditional(t,p);installationId=t.hasUUID("Installation")?t.getUUID("Installation"):null;
        invalidFuel=t.contains("FuelRecovery");
        recoveryFuel=invalidFuel?(t.contains("FuelRecovery",Tag.TAG_COMPOUND)?t.getCompound("FuelRecovery").copy():t.copy()):null;
        try{
            if(!t.contains("Queued",Tag.TAG_INT)||!t.contains("CurrentTicks",Tag.TAG_INT)||!t.contains("Ignited",Tag.TAG_BYTE)
                    ||t.contains("Installation")&&!t.hasUUID("Installation"))throw new IllegalArgumentException("Malformed appliance runtime fields");
            fuel=ApplianceFuel.restore(t.getInt("Queued"),t.getInt("CurrentTicks"),t.getBoolean("Ignited"));
        }
        catch(IllegalArgumentException ex){fuel=new ApplianceFuel();invalidFuel=true;recoveryFuel=t.copy();}
        reconciled=false;
    }
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider p) {return saveWithoutMetadata(p);}
    @Override public ClientboundBlockEntityDataPacket getUpdatePacket() {return ClientboundBlockEntityDataPacket.create(this);}
}
