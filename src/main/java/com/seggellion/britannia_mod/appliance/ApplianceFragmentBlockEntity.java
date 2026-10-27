package com.seggellion.britannia_mod.appliance;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.*;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.*;
import net.neoforged.neoforge.client.model.data.ModelData;

/** Bounded descriptors and recognized roof appearance, never arbitrary serialized mesh data. */
public final class ApplianceFragmentBlockEntity extends BlockEntity {
    public UUID installationId;
    private ApplianceRenderData render=new ApplianceRenderData(List.of(),Direction.NORTH,Blocks.AIR.defaultBlockState(),new CompoundTag());
    public double smokeUnits;
    public long fuelSyncGameTime;
    public ApplianceKind kind=ApplianceKind.FIREPLACE;
    public boolean burning;
    public ApplianceFragmentBlockEntity(BlockPos p,BlockState s){super(ApplianceRegistry.FRAGMENT_ENTITY.get(),p,s);}
    public ApplianceRenderData renderData(){return render;}
    @Override public void onLoad(){super.onLoad();if(level!=null&&level.isClientSide&&getBlockState().getValue(ApplianceFragmentBlock.TERMINAL))ApplianceClientEffects.terminalSeen.accept(level,worldPosition);if(level!=null&&!level.isClientSide&&getBlockState().getValue(ApplianceFragmentBlock.TERMINAL))level.scheduleTick(worldPosition,getBlockState().getBlock(),1);}
    public void initialize(UUID id,CompoundTag descriptor,BlockState underlay,CompoundTag roof){ApplianceRenderData decoded=decode(descriptor,underlay,roof);render=decoded;installationId=id;setChanged();requestModelDataUpdate();}
    public static CompoundTag descriptor(String piece,Direction facing){CompoundTag t=new CompoundTag();ListTag ids=new ListTag();ids.add(StringTag.valueOf(piece));t.put("Pieces",ids);t.putString("Facing",facing.getSerializedName());return t;}
    public static ApplianceRenderData decode(CompoundTag t,BlockState underlay,CompoundTag roof){
        if(!t.getAllKeys().equals(Set.of("Pieces","Facing"))||!t.contains("Pieces",Tag.TAG_LIST)||!t.contains("Facing",Tag.TAG_STRING))throw new IllegalArgumentException("Fragment descriptor fields");
        ListTag rows=t.getList("Pieces",Tag.TAG_STRING);if(rows.isEmpty()||rows.size()>3)throw new IllegalArgumentException("Fragment piece count");
        Direction facing=Direction.byName(t.getString("Facing"));if(facing==null||!facing.getAxis().isHorizontal())throw new IllegalArgumentException("Fragment facing");
        List<String> ids=new ArrayList<>();for(int i=0;i<rows.size();i++){String key=rows.getString(i);ApplianceCorrectedGeometry.piece(key);if(ids.contains(key))throw new IllegalArgumentException("Duplicate piece");ids.add(key);}
        if(!ApplianceRoofAdapter.validPayload(underlay,roof))throw new IllegalArgumentException("Invalid underlay");
        return new ApplianceRenderData(ids,facing,underlay,roof);
    }
    public CompoundTag descriptor(){CompoundTag t=new CompoundTag();ListTag rows=new ListTag();render.pieces().forEach(id->rows.add(StringTag.valueOf(id)));t.put("Pieces",rows);t.putString("Facing",render.facing().getSerializedName());return t;}
    public VoxelShape shape(BlockGetter l,BlockPos p,CollisionContext c){VoxelShape s=ApplianceCorrectedGeometry.shape(render.pieces(),render.facing());return render.underlay().isAir()?s:Shapes.or(s,render.underlay().getCollisionShape(l,p,c)).optimize();}
    public void synchronizeFuel(ApplianceBlockEntity root,ApplianceKind kind,boolean active){this.kind=kind;burning=active;smokeUnits=root==null?0:ApplianceHeat.state(root.fuel).effectiveUnits();fuelSyncGameTime=level==null?0:level.getGameTime();setChanged();if(level!=null)level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),Block.UPDATE_CLIENTS);}
    @Override public void setChanged(){if(level instanceof ServerLevel server){var c=server.getChunkSource().getChunkNow(worldPosition.getX()>>4,worldPosition.getZ()>>4);if(c!=null)c.setUnsaved(true);}}
    @Override public ModelData getModelData(){return ModelData.builder().with(ApplianceRenderData.PROPERTY,render).build();}
    @Override protected void saveAdditional(CompoundTag t,HolderLookup.Provider p){super.saveAdditional(t,p);if(installationId!=null)t.putUUID("Installation",installationId);t.put("Fragment",descriptor());t.put("Underlay",NbtUtils.writeBlockState(render.underlay()));t.put("Roof",render.roofData());t.putDouble("SmokeUnits",smokeUnits);t.putLong("FuelAt",fuelSyncGameTime);t.putString("Kind",kind.name());t.putBoolean("Burning",burning);}
    @Override protected void loadAdditional(CompoundTag t,HolderLookup.Provider p){ApplianceRenderData previousRender=render;super.loadAdditional(t,p);installationId=t.hasUUID("Installation")?t.getUUID("Installation"):null;try{BlockState original=NbtUtils.readBlockState(p.lookupOrThrow(Registries.BLOCK),t.getCompound("Underlay"));render=decode(t.getCompound("Fragment"),original,t.getCompound("Roof"));kind=ApplianceKind.valueOf(t.getString("Kind"));double cached=t.getDouble("SmokeUnits");smokeUnits=Double.isFinite(cached)?Math.max(0,Math.min(ApplianceFuel.MAX_UNITS,cached)):0;fuelSyncGameTime=t.getLong("FuelAt");burning=t.getBoolean("Burning")&&smokeUnits>0;}catch(RuntimeException ex){render=new ApplianceRenderData(List.of(),Direction.NORTH,Blocks.AIR.defaultBlockState(),new CompoundTag());burning=false;installationId=null;}requestModelDataUpdate();if(level!=null&&level.isClientSide&&!previousRender.equals(render))level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),Block.UPDATE_CLIENTS);}
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider p){return saveWithoutMetadata(p);}
    @Override public ClientboundBlockEntityDataPacket getUpdatePacket(){return ClientboundBlockEntityDataPacket.create(this);}
}
