package com.seggellion.britannia_mod.cannon.tree;

import java.util.*;
import java.util.function.BooleanSupplier;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.*;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.feature.*;

/** Generation-thread capture; no SavedData, players, forced chunks or retrospective inference. */
public final class CannonTreeProvenance {
    private CannonTreeProvenance(){}
    private static final class Capture {
        final WorldGenLevel level;final Map<BlockPos,BlockState> before=new HashMap<>();boolean overflow;CannonTree tree;
        Capture(WorldGenLevel level){this.level=level;}
    }
    private static final ThreadLocal<Capture> CAPTURE=new ThreadLocal<>();
    public static boolean generate(ConfiguredFeature<?,?> feature,WorldGenLevel level,BooleanSupplier original){
        if(!(feature.feature() instanceof TreeFeature))return original.getAsBoolean();
        var key=level.registryAccess().registryOrThrow(Registries.CONFIGURED_FEATURE).getKey(feature);
        if(key==null||!key.getNamespace().equals("minecraft"))return original.getAsBoolean();
        var previous=CAPTURE.get();var capture=new Capture(level);CAPTURE.set(capture);
        try{boolean success=original.getAsBoolean();if(success&&capture.tree!=null&&!capture.overflow)record(level,capture.tree);return success;}
        finally{if(previous==null)CAPTURE.remove();else CAPTURE.set(previous);}
    }
    /** Called after successful TreeFeature.place, with its actual placement sets. */
    public static void completed(WorldGenLevel level,BlockPos origin,Set<BlockPos> roots,Set<BlockPos> wood,Set<BlockPos> leaves,Set<BlockPos> decorations){
        var c=CAPTURE.get();if(c==null||c.level!=level||c.overflow||!roots.isEmpty()||!decorations.isEmpty()
                ||wood.size()>CannonTree.MAX_WOOD||leaves.size()>CannonTree.MAX_LEAVES)return;
        var members=new HashMap<BlockPos,BlockState>();
        for(var p:wood){var state=level.getBlockState(p);
            if(CannonTree.wood(state))members.put(p.immutable(),state);
            else if(p.getY()>=origin.getY()||!Feature.isDirt(state))return;
        }
        for(var p:leaves)if(members.put(p.immutable(),level.getBlockState(p))!=null)return;
        // A placer must have actually replaced non-wood/non-leaf terrain at every member.
        for(var p:members.keySet()){
            var old=c.before.get(p);if(old==null||old.is(net.minecraft.tags.BlockTags.LOGS)||old.is(net.minecraft.tags.BlockTags.LEAVES)||old.hasBlockEntity())return;
        }
        try{c.tree=new CannonTree(UUID.randomUUID(),origin,members);}catch(IllegalArgumentException unsupported){/* Leave generated terrain alone. */}
    }
    /** Both proto- and full chunks call this before writes, including Creative edits and pistons. */
    public static void changing(ChunkAccess chunk,BlockPos pos,BlockState next){
        var c=CAPTURE.get();
        if(c==null&&(!chunk.hasData(CannonTreeData.TYPE.get())||CannonTreeData.get(chunk).trees().isEmpty()))return;
        var old=chunk.getBlockState(pos);
        if(c!=null&&(CannonTree.wood(next)||CannonTree.leaf(next))&&!c.before.containsKey(pos)){
            if(c.before.size()>=1024)c.overflow=true;else c.before.put(pos.immutable(),old);
        }
        if(CannonTree.same(old,next))return;
        synchronized(chunk){var data=CannonTreeData.get(chunk);var tree=data.at(pos);if(tree!=null)chunk.setData(CannonTreeData.TYPE.get(),data.without(tree.id()));}
    }
    private static ChunkAccess chunk(WorldGenLevel level,int x,int z){
        if(level instanceof ServerLevel server)return server.getChunkSource().getChunkNow(x,z);
        return level.getChunk(x,z,ChunkStatus.EMPTY,false);
    }
    public static List<ChunkPos> chunks(CannonTree tree){return tree.members().keySet().stream().map(ChunkPos::new).distinct().sorted(Comparator.comparingLong(ChunkPos::toLong)).toList();}
    /** Full records in each member chunk: a missing/invalidated copy makes the entire proof unusable. */
    public static boolean record(WorldGenLevel level,CannonTree tree){
        var chunks=new ArrayList<ChunkAccess>();for(var p:chunks(tree)){var ch=chunk(level,p.x,p.z);if(ch==null)return false;chunks.add(ch);}
        return locked(chunks,0,()->{
            boolean conflict=false;
            for(var ch:chunks){var data=CannonTreeData.get(ch);var copy=new HashMap<>(data.trees());
                for(var other:data.trees().values())if(!other.id().equals(tree.id())&&other.members().keySet().stream().anyMatch(tree.members()::containsKey)){copy.remove(other.id());conflict=true;}
                if(copy.size()>=CannonTreeData.MAX_RECORDS&&!copy.containsKey(tree.id()))conflict=true;
                if(!copy.equals(data.trees()))ch.setData(CannonTreeData.TYPE.get(),new CannonTreeData(copy));
            }
            if(conflict)return false;
            for(var e:tree.members().entrySet())if(!CannonTree.same(e.getValue(),level.getBlockState(e.getKey())))return false;
            for(var ch:chunks){var copy=new HashMap<>(CannonTreeData.get(ch).trees());copy.put(tree.id(),tree);ch.setData(CannonTreeData.TYPE.get(),new CannonTreeData(copy));}
            return true;
        });
    }
    private static boolean locked(List<ChunkAccess> chunks,int index,BooleanSupplier action){if(index==chunks.size())return action.getAsBoolean();synchronized(chunks.get(index)){return locked(chunks,index+1,action);}}
    public static CannonTree at(ServerLevel level,BlockPos pos){var ch=level.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4);return ch==null?null:CannonTreeData.get(ch).at(pos);}
    public static boolean intact(ServerLevel level,CannonTree tree){
        for(var cp:chunks(tree)){var ch=level.getChunkSource().getChunkNow(cp.x,cp.z);if(ch==null||!tree.equals(CannonTreeData.get(ch).trees().get(tree.id())))return false;}
        for(var e:tree.members().entrySet())if(!CannonTree.same(e.getValue(),level.getBlockState(e.getKey())))return false;
        return true;
    }
    public static void forget(ServerLevel level,CannonTree tree){for(var cp:chunks(tree)){var ch=level.getChunkSource().getChunkNow(cp.x,cp.z);if(ch!=null)synchronized(ch){ch.setData(CannonTreeData.TYPE.get(),CannonTreeData.get(ch).without(tree.id()));}}}
}
