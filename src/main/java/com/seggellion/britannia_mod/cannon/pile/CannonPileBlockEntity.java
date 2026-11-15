package com.seggellion.britannia_mod.cannon.pile;

import java.util.UUID;
import com.seggellion.britannia_mod.cannon.CannonRegistry;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Server-only opaque inventory. Client geometry is the ordinary COUNT/FACING blockstate. */
public final class CannonPileBlockEntity extends BlockEntity {
    UUID id=UUID.randomUUID(),placer=new UUID(0,0);long epoch;
    CannonPileContents contents=CannonPileContents.empty();CompoundTag invalid;
    public CannonPileBlockEntity(BlockPos pos,BlockState state){super(CannonRegistry.PILE_ENTITY.get(),pos,state);}
    public UUID id(){return id;}public UUID placer(){return placer;}public long epoch(){return epoch;}
    public CannonPileContents contents(){return contents;}
    public boolean valid(){return invalid==null&&contents.count()>0&&getBlockState().getValue(CannonPileBlock.COUNT)==contents.count();}
    void contents(CannonPileContents next,long revision){contents=next;epoch=revision;setChanged();}
    void detach(){contents=CannonPileContents.empty();invalid=null;setChanged();}
    @Override public void onLoad(){super.onLoad();if(level instanceof ServerLevel server)server.scheduleTick(worldPosition,getBlockState().getBlock(),1);}
    @Override protected void saveAdditional(CompoundTag t,HolderLookup.Provider registries){
        super.saveAdditional(t,registries);
        if(invalid!=null){t.putInt("PileSchema",-1);t.put("InvalidPile",invalid.copy());return;}
        t.putInt("PileSchema",1);t.putUUID("PileId",id);t.putUUID("Placer",placer);t.putLong("Epoch",epoch);t.put("Contents",CannonPileService.recoverable(this).save(registries));
    }
    @Override protected void loadAdditional(CompoundTag t,HolderLookup.Provider registries){
        super.loadAdditional(t,registries);invalid=null;contents=CannonPileContents.empty();
        try{
            if(t.getInt("PileSchema")!=1||!t.hasUUID("PileId")||!t.hasUUID("Placer")||!t.contains("Epoch",Tag.TAG_LONG)||t.getLong("Epoch")<0)throw new IllegalArgumentException("Pile identity");
            id=t.getUUID("PileId");placer=t.getUUID("Placer");epoch=t.getLong("Epoch");contents=CannonPileContents.load(t.getCompound("Contents"),registries);if(contents.count()==0)throw new IllegalArgumentException("Empty saved pile");
        }catch(RuntimeException malformed){invalid=t.contains("InvalidPile",Tag.TAG_COMPOUND)?t.getCompound("InvalidPile").copy():t.copy();contents=CannonPileContents.empty();}
    }
}
