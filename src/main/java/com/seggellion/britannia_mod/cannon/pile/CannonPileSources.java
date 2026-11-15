package com.seggellion.britannia_mod.cannon.pile;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.*;
import net.neoforged.neoforge.registries.*;

/** Positive live source identities in the same chunk as the pile. Removed/undo-restored BEs cannot pay twice. */
public record CannonPileSources(Map<Long,UUID> active) {
    private static final CannonPileSources EMPTY=new CannonPileSources(Map.of());
    private static final DeferredRegister<AttachmentType<?>> TYPES=DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES,"britannia_mod");
    public static final DeferredHolder<AttachmentType<?>,AttachmentType<CannonPileSources>> TYPE=TYPES.register("cannon_pile_sources",()->AttachmentType.builder(()->EMPTY).serialize(new IAttachmentSerializer<CompoundTag,CannonPileSources>(){
        public CannonPileSources read(IAttachmentHolder holder,CompoundTag t,HolderLookup.Provider provider){
            if(t.getInt("Schema")!=1)return EMPTY;var list=t.getList("Active",Tag.TAG_COMPOUND);if(list.size()>98304)return EMPTY;
            var entries=new HashMap<Long,UUID>();for(var raw:list){var row=(CompoundTag)raw;if(!row.hasUUID("Id")||entries.put(row.getLong("Pos"),row.getUUID("Id"))!=null)return EMPTY;}return new CannonPileSources(entries);
        }
        public CompoundTag write(CannonPileSources value,HolderLookup.Provider provider){var t=new CompoundTag();t.putInt("Schema",1);var list=new ListTag();value.active.forEach((pos,id)->{var row=new CompoundTag();row.putLong("Pos",pos);row.putUUID("Id",id);list.add(row);});t.put("Active",list);return t;}
    }).build());
    public CannonPileSources{active=Map.copyOf(active);}
    public static void register(IEventBus bus){TYPES.register(bus);}
    private static CannonPileSources get(net.minecraft.world.level.chunk.LevelChunk chunk){return chunk.hasData(TYPE.get())?chunk.getData(TYPE.get()):EMPTY;}
    public static boolean live(CannonPileBlockEntity be){
        if(!(be.getLevel() instanceof ServerLevel l))return false;var p=be.getBlockPos();var chunk=l.getChunkSource().getChunkNow(p.getX()>>4,p.getZ()>>4);
        return chunk!=null&&be.id.equals(get(chunk).active.get(p.asLong()));
    }
    static boolean activate(ServerLevel l,BlockPos p,UUID id){var chunk=l.getChunkSource().getChunkNow(p.getX()>>4,p.getZ()>>4);if(chunk==null)return false;
        var copy=new HashMap<>(get(chunk).active);if(copy.containsKey(p.asLong())||copy.size()>=98304)return false;copy.put(p.asLong(),id);chunk.setData(TYPE.get(),new CannonPileSources(copy));return true;
    }
    static boolean retire(CannonPileBlockEntity be){if(!live(be))return false;var p=be.getBlockPos();var l=(ServerLevel)be.getLevel();var chunk=l.getChunkSource().getChunkNow(p.getX()>>4,p.getZ()>>4);var copy=new HashMap<>(get(chunk).active);copy.remove(p.asLong());chunk.setData(TYPE.get(),new CannonPileSources(copy));return true;}
}
