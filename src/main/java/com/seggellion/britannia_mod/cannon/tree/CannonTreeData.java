package com.seggellion.britannia_mod.cannon.tree;

import java.util.*;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.*;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.*;
import net.neoforged.neoforge.registries.*;

/** Immutable bounded chunk snapshots, copied by NeoForge on proto-chunk promotion. */
public record CannonTreeData(Map<UUID,CannonTree> trees) {
    public static final int MAX_RECORDS=128;
    public static final CannonTreeData EMPTY=new CannonTreeData(Map.of());
    private static final DeferredRegister<AttachmentType<?>> TYPES=DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES,"britannia_mod");
    public static final DeferredHolder<AttachmentType<?>,AttachmentType<CannonTreeData>> TYPE=TYPES.register("cannon_trees",()->AttachmentType.builder(()->EMPTY).serialize(new IAttachmentSerializer<CompoundTag,CannonTreeData>(){
        public CannonTreeData read(IAttachmentHolder holder,CompoundTag tag,HolderLookup.Provider provider){return load(tag);}
        public CompoundTag write(CannonTreeData data,HolderLookup.Provider provider){return data.save();}
    }).build());
    public CannonTreeData {trees=Map.copyOf(trees);if(trees.size()>MAX_RECORDS)throw new IllegalArgumentException("Tree record budget");}
    public static void register(IEventBus bus){TYPES.register(bus);}
    public static CannonTreeData get(ChunkAccess c){return c.hasData(TYPE.get())?c.getData(TYPE.get()):EMPTY;}
    public CannonTree at(net.minecraft.core.BlockPos p){for(var t:trees.values())if(t.members().containsKey(p))return t;return null;}
    public CannonTreeData without(UUID id){var copy=new HashMap<>(trees);copy.remove(id);return new CannonTreeData(copy);}
    public CompoundTag save(){var t=new CompoundTag();t.putInt("Schema",1);var a=new ListTag();trees.values().forEach(v->a.add(v.save()));t.put("Trees",a);return t;}
    public static CannonTreeData load(CompoundTag t){
        if(t.getInt("Schema")!=1)return EMPTY;var a=t.getList("Trees",Tag.TAG_COMPOUND);if(a.size()>MAX_RECORDS)return EMPTY;
        var copy=new HashMap<UUID,CannonTree>();var cells=new HashSet<net.minecraft.core.BlockPos>();
        try{for(var raw:a){var tree=CannonTree.load((CompoundTag)raw);if(copy.put(tree.id(),tree)!=null||tree.members().keySet().stream().anyMatch(p->!cells.add(p)))return EMPTY;}}catch(RuntimeException invalid){return EMPTY;}
        return new CannonTreeData(copy);
    }
}
