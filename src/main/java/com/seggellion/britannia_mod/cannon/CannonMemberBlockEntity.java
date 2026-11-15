package com.seggellion.britannia_mod.cannon;

import java.util.UUID;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.BlockState;

public class CannonMemberBlockEntity extends BlockEntity {
    public UUID installationId;
    public BlockPos root;
    private CompoundTag unknown;
    private CannonAim viewAim=CannonAim.NEUTRAL;
    public CannonMemberBlockEntity(BlockPos pos,BlockState state){this(CannonRegistry.MEMBER.get(),pos,state);}
    protected CannonMemberBlockEntity(BlockEntityType<?> type,BlockPos pos,BlockState state){super(type,pos,state);root=pos;}
    @Override public void setChanged(){if(level instanceof ServerLevel l){var c=l.getChunkSource().getChunkNow(worldPosition.getX()>>4,worldPosition.getZ()>>4);if(c!=null)c.setUnsaved(true);}}
    public void initialize(UUID id,BlockPos anchor){if(installationId!=null||unknown!=null)throw new IllegalStateException("Existing cannon identity");installationId=id;root=anchor.immutable();setChanged();}
    @Override public void onLoad(){super.onLoad();if(level instanceof ServerLevel l)l.scheduleTick(worldPosition,CannonRegistry.CANNON.get(),1);}
    @Override protected void saveAdditional(CompoundTag t,HolderLookup.Provider p){
        super.saveAdditional(t,p);if(unknown!=null){t.put("UnrecognizedCannonIdentity",unknown.copy());return;}
        t.putInt("CannonSchema",1);if(installationId!=null){t.putUUID("Installation",installationId);t.putLong("Root",root.asLong());}
    }
    @Override protected void loadAdditional(CompoundTag t,HolderLookup.Provider p){
        super.loadAdditional(t,p);installationId=null;root=worldPosition;unknown=null;
        if(t.contains("UnrecognizedCannonIdentity",Tag.TAG_COMPOUND)){unknown=t.getCompound("UnrecognizedCannonIdentity").copy();return;}
        if(!t.contains("CannonSchema",Tag.TAG_INT)||t.getInt("CannonSchema")!=1||!t.hasUUID("Installation")||!t.contains("Root",Tag.TAG_LONG)){unknown=t.copy();return;}
        installationId=t.getUUID("Installation");root=BlockPos.of(t.getLong("Root"));
    }
    public CannonAim aim(){
        if(level instanceof ServerLevel l&&installationId!=null){var e=CannonStructures.get(l).byId(installationId);if(e!=null&&e.root.equals(root))return e.aim;}
        return viewAim;
    }
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider p){var t=saveWithoutMetadata(p);t.putInt("ViewSchema",1);t.putInt("Yaw",aim().yaw());t.putInt("Pitch",aim().pitch());return t;}
    @Override public void handleUpdateTag(CompoundTag t,HolderLookup.Provider p){loadAdditional(t,p);viewAim=t.getInt("ViewSchema")==1&&CannonAim.valid(t.getInt("Yaw"),t.getInt("Pitch"))?new CannonAim(t.getInt("Yaw"),t.getInt("Pitch")):CannonAim.NEUTRAL;}
    @Override public net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket getUpdatePacket(){return net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket.create(this);}
    @Override public void onDataPacket(net.minecraft.network.Connection connection,net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket packet,HolderLookup.Provider registries){handleUpdateTag(packet.getTag(),registries);}
}
