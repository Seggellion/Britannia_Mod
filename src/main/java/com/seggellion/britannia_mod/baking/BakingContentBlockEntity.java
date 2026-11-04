package com.seggellion.britannia_mod.baking;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Exactly one full paid stack. No elapsed wall time, second slot or automatic result emission. */
public final class BakingContentBlockEntity extends BlockEntity {
    private ItemStack payload=ItemStack.EMPTY;
    UUID id,oven,owner;BlockPos origin;boolean invalid;CompoundTag recovery;
    long lastHeatTick=Long.MIN_VALUE;
    public BakingContentBlockEntity(BlockPos pos,BlockState state) {super(BakingRegistry.CONTENT_ENTITY.get(),pos,state);}
    public ItemStack payload() {return payload.copy();}
    public boolean hasPaidPayload() {return !invalid && id!=null && oven!=null && owner!=null && worldPosition.equals(origin) && !payload.isEmpty();}
    public boolean initialize(UUID ovenId,UUID payer,ItemStack paid) {
        if(id!=null || !payload.isEmpty() || invalid || !valid(paid)) return false;
        id=UUID.randomUUID();oven=ovenId;owner=payer;origin=worldPosition.immutable();payload=paid.copy();
        lastHeatTick=level.getGameTime();synchronize();return true;
    }
    static boolean valid(ItemStack stack) {
        return stack.getCount()==1 && BakingState.read(stack).map(s->s.kind()==BakingState.Kind.LOAF || s.kind()==BakingState.Kind.BARLEY_BOWL).orElse(false);
    }
    boolean claim(ItemStack expected) {
        if(!hasPaidPayload() || !ItemStack.matches(payload,expected)) return false;
        payload=ItemStack.EMPTY;synchronize();return true;
    }
    void heatOne() {
        var state=BakingState.read(payload).orElseThrow();int max=state.kind()==BakingState.Kind.LOAF?4200:1200;
        if(state.heatedTicks()<max) {state.withHeat(state.heatedTicks()+1).write(payload);setChanged();
            if(state.heatedTicks()%20==19 || state.heatedTicks()+1==max) synchronize();}
    }
    @Override public void setChanged() {
        if(level instanceof ServerLevel server) {var chunk=server.getChunkSource().getChunkNow(worldPosition.getX()>>4,worldPosition.getZ()>>4);if(chunk!=null) chunk.setUnsaved(true);}
    }
    void synchronize() {setChanged();if(level!=null) level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),Block.UPDATE_CLIENTS);}
    @Override public void onLoad() {super.onLoad();if(level instanceof ServerLevel server) {lastHeatTick=level.getGameTime();var e=com.seggellion.britannia_mod.appliance.ApplianceStructures.get(server).ovenAtCavity(worldPosition);
        if(e!=null && e.id.equals(oven) && getBlockState().getValue(BakingContentBlock.FACING)!=e.facing)server.setBlock(worldPosition,getBlockState().setValue(BakingContentBlock.FACING,e.facing),Block.UPDATE_CLIENTS);
        server.scheduleTick(worldPosition,getBlockState().getBlock(),1);}}
    @Override protected void saveAdditional(CompoundTag tag,HolderLookup.Provider registries) {
        super.saveAdditional(tag,registries);
        if(recovery!=null) {tag.put("Recovery",recovery.copy());return;}
        tag.putInt("Schema",1);if(id!=null) tag.putUUID("Id",id);if(oven!=null) tag.putUUID("Oven",oven);if(owner!=null) tag.putUUID("Owner",owner);
        if(origin!=null) tag.putLong("Origin",origin.asLong());if(!payload.isEmpty()) tag.put("Payload",payload.save(registries));
    }
    @Override protected void loadAdditional(CompoundTag tag,HolderLookup.Provider registries) {
        super.loadAdditional(tag,registries);payload=ItemStack.EMPTY;id=null;oven=null;owner=null;origin=null;invalid=false;recovery=null;lastHeatTick=Long.MIN_VALUE;
        if(tag.contains("Recovery",Tag.TAG_COMPOUND)) {invalid=true;recovery=tag.getCompound("Recovery").copy();return;}
        if(!tag.contains("Schema",Tag.TAG_INT) || tag.getInt("Schema")!=1 || !tag.hasUUID("Id") || !tag.hasUUID("Oven")
                || !tag.hasUUID("Owner") || !tag.contains("Origin",Tag.TAG_LONG) || !tag.contains("Payload",Tag.TAG_COMPOUND)) {
            invalid=true;recovery=tag.copy();return;
        }
        var parsed=ItemStack.parse(registries,tag.getCompound("Payload"));
        if(parsed.isEmpty() || !valid(parsed.get()) || !worldPosition.equals(BlockPos.of(tag.getLong("Origin")))) {invalid=true;recovery=tag.copy();return;}
        id=tag.getUUID("Id");oven=tag.getUUID("Oven");owner=tag.getUUID("Owner");origin=BlockPos.of(tag.getLong("Origin"));payload=parsed.get();
    }
    // Client view deliberately carries the complete one-item appearance/provenance, without payment authority.
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        var tag=new CompoundTag();tag.putInt("ViewSchema",1);if(!payload.isEmpty()) tag.put("Payload",payload.save(registries));return tag;
    }
    @Override public void handleUpdateTag(CompoundTag tag,HolderLookup.Provider registries) {
        payload=tag.getInt("ViewSchema")==1 && tag.contains("Payload",Tag.TAG_COMPOUND)?ItemStack.parse(registries,tag.getCompound("Payload")).filter(BakingContentBlockEntity::valid).orElse(ItemStack.EMPTY):ItemStack.EMPTY;
    }
    @Override public void onDataPacket(Connection connection,ClientboundBlockEntityDataPacket packet,HolderLookup.Provider registries) {handleUpdateTag(packet.getTag(),registries);}
    @Override public ClientboundBlockEntityDataPacket getUpdatePacket() {return ClientboundBlockEntityDataPacket.create(this);}
}
