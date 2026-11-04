package com.seggellion.britannia_mod.mill;

import java.util.Objects;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import software.bernie.geckolib.animatable.GeoBlockEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager.ControllerRegistrar;
import software.bernie.geckolib.util.GeckoLibUtil;

/** The sole renderer. Complete paid stacks/work remain in the server installation journal. */
public final class MillBlockEntity extends MillMemberBlockEntity implements GeoBlockEntity {
    private final AnimatableInstanceCache cache=GeckoLibUtil.createInstanceCache(this);
    private boolean workPaused;
    private MillMode viewMode=MillMode.FINE;
    private int viewCount,viewElapsed;
    private boolean viewBusy,viewPaused;
    private UUID viewInstallation;
    private long viewEpoch,receivedAtNanos;
    private double renderTicksPerSecond=20;

    public MillBlockEntity(BlockPos pos,BlockState state) {super(MillRegistry.CONTROLLER.get(),pos,state);}
    public MillMode visibleMode() { return viewMode; }
    public int visibleFill() { return viewCount==0?0:(viewCount+9)/10; }
    public boolean visibleBusy() { return viewBusy; }
    public UUID visibleInstallation() { return viewInstallation; }
    public boolean workPaused() { return workPaused; }
    public void setWorkPaused(boolean paused) {workPaused=paused;}

    /** Wall time interpolates graphics only. No work, payment or saved timer reads this value. */
    public double visualWorkTicks() {
        if(!viewBusy) return 0;
        if(viewPaused || level==null || !level.isClientSide) return viewElapsed;
        double interpolation=Math.max(0,(System.nanoTime()-receivedAtNanos)/1_000_000_000d)*renderTicksPerSecond;
        return Math.min(99.99999,viewElapsed+Math.min(5,interpolation));
    }

    public void synchronize() {
        setChanged();
        if(level instanceof ServerLevel) level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),net.minecraft.world.level.block.Block.UPDATE_CLIENTS);
    }
    @Override protected void saveAdditional(CompoundTag tag,HolderLookup.Provider registries) {
        super.saveAdditional(tag,registries);tag.putBoolean("WorkPaused",workPaused);
    }
    @Override protected void loadAdditional(CompoundTag tag,HolderLookup.Provider registries) {
        super.loadAdditional(tag,registries);workPaused=tag.getBoolean("WorkPaused");
    }

    @Override public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        var tag=new CompoundTag();tag.putInt("ViewSchema",1);
        if(!(level instanceof ServerLevel server) || installationId==null) return tag;
        var entry=MillStructures.get(server).byId(installationId);
        if(entry==null) return tag;
        tag.putUUID("Installation",entry.id);tag.putString("Mode",entry.contents.mode().name());
        tag.putInt("Count",entry.contents.storedCount());tag.putBoolean("Busy",entry.contents.busy());
        boolean paused=workPaused || entry.contents.busy() && (!entry.unloadingChunks.isEmpty()
                || MillGeometry.cells(entry.root,entry.facing).stream().anyMatch(p->!com.seggellion.britannia_mod.appliance.ApplianceService.available(server,p)));
        tag.putBoolean("Paused",paused);tag.putLong("Epoch",entry.epoch);
        tag.putInt("Elapsed",entry.contents.job().map(MillContents.Job::elapsed).orElse(0));
        return tag;
    }
    @Override public void handleUpdateTag(CompoundTag tag,HolderLookup.Provider registries) {
        long now=System.nanoTime();
        var id=tag.hasUUID("Installation")?tag.getUUID("Installation"):null;
        int elapsed=Math.max(0,Math.min(100,tag.getInt("Elapsed")));
        boolean busy=tag.getBoolean("Busy"),paused=tag.getBoolean("Paused");long epoch=tag.getLong("Epoch");
        if(tag.getInt("ViewSchema")!=1) {viewBusy=false;viewCount=0;return;}
        if(busy && viewBusy && !paused && !viewPaused && Objects.equals(id,viewInstallation) && epoch==viewEpoch
                && elapsed>viewElapsed && receivedAtNanos>0 && now>receivedAtNanos) {
            // Estimate the observed server pace, including low TPS, between bounded progress packets.
            renderTicksPerSecond=Math.max(.1,Math.min(1000,(elapsed-viewElapsed)*1_000_000_000d/(now-receivedAtNanos)));
        } else if(!busy || epoch!=viewEpoch || !Objects.equals(id,viewInstallation) || paused!=viewPaused) renderTicksPerSecond=20;
        try {viewMode=MillMode.valueOf(tag.getString("Mode"));} catch(IllegalArgumentException ignored) {viewMode=MillMode.FINE;}
        viewInstallation=id;viewCount=Math.max(0,Math.min(40,tag.getInt("Count")));
        viewBusy=busy;viewPaused=paused;viewElapsed=elapsed;viewEpoch=epoch;receivedAtNanos=now;
    }
    @Override public void onDataPacket(Connection connection,ClientboundBlockEntityDataPacket packet,HolderLookup.Provider registries) {
        // Incremental packets carry the redacted view, not the disk identity/paid-state payload.
        handleUpdateTag(packet.getTag(),registries);
    }
    @Override public ClientboundBlockEntityDataPacket getUpdatePacket() {return ClientboundBlockEntityDataPacket.create(this);}
    public AABB getRenderBoundingBox() {
        return MillGeometry.bounds(worldPosition,getBlockState().getValue(MillBlock.FACING)).inflate(.02);
    }
    @Override public void registerControllers(ControllerRegistrar controllers) { controllers.add(new MillWorkController(this)); }
    @Override public AnimatableInstanceCache getAnimatableInstanceCache() {return cache;}
}
