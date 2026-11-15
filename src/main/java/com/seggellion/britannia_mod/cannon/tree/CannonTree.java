package com.seggellion.britannia_mod.cannon.tree;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** Positive membership, never inferred from the absence of a player-placement marker. */
public record CannonTree(UUID id, BlockPos root, Map<BlockPos, BlockState> members) {
    public static final int MAX_WOOD=64, MAX_LEAVES=256, RADIUS=8, HEIGHT=24;
    private static final Map<Block,Block> SPECIES=Map.of(
            Blocks.OAK_LOG,Blocks.OAK_LEAVES,Blocks.SPRUCE_LOG,Blocks.SPRUCE_LEAVES,
            Blocks.BIRCH_LOG,Blocks.BIRCH_LEAVES,Blocks.JUNGLE_LOG,Blocks.JUNGLE_LEAVES,
            Blocks.ACACIA_LOG,Blocks.ACACIA_LEAVES,Blocks.DARK_OAK_LOG,Blocks.DARK_OAK_LEAVES,
            Blocks.CHERRY_LOG,Blocks.CHERRY_LEAVES);
    public CannonTree {
        Objects.requireNonNull(id); root=root.immutable(); members=Map.copyOf(members);
        long wood=members.values().stream().filter(CannonTree::wood).count();
        long leaves=members.values().stream().filter(CannonTree::leaf).count();
        if(wood<1||wood>MAX_WOOD||leaves<1||leaves>MAX_LEAVES||wood+leaves!=members.size()
                ||!wood(members.get(root)))throw new IllegalArgumentException("Unsupported tree size/root");
        Block foliage=SPECIES.get(members.get(root).getBlock());
        for(var e:members.entrySet()) {
            var p=e.getKey();var s=e.getValue();
            if(Math.pow(p.getX()-root.getX(),2)+Math.pow(p.getZ()-root.getZ(),2)>RADIUS*RADIUS
                    ||p.getY()<root.getY()||p.getY()-root.getY()>HEIGHT
                    ||(wood(s)?s.getBlock()!=members.get(root).getBlock():s.getBlock()!=foliage)
                    ||s.hasBlockEntity()||!s.getFluidState().isEmpty())throw new IllegalArgumentException("Unsupported tree member");
        }
        var seen=new HashSet<BlockPos>();var todo=new ArrayDeque<BlockPos>();seen.add(root);todo.add(root);
        while(!todo.isEmpty())for(var p:neighbors(todo.remove()))if(members.containsKey(p)&&seen.add(p))todo.add(p);
        if(seen.size()!=members.size())throw new IllegalArgumentException("Disconnected tree");
    }
    public int woodCount(){return (int)members.values().stream().filter(CannonTree::wood).count();}
    public int leafCount(){return members.size()-woodCount();}
    public int yield(){return woodCount()+leafCount()/4;}
    public static boolean wood(BlockState s){return s!=null&&SPECIES.containsKey(s.getBlock());}
    public static boolean leaf(BlockState s){return s!=null&&SPECIES.containsValue(s.getBlock())&&!s.getValue(LeavesBlock.PERSISTENT);}
    /** Vanilla distance relaxation changes no membership. All other changes invalidate proof. */
    public static boolean same(BlockState a,BlockState b){
        if(a==null||b==null)return false;
        return leaf(a)&&leaf(b)?a.setValue(LeavesBlock.DISTANCE,7).equals(b.setValue(LeavesBlock.DISTANCE,7)):a.equals(b);
    }
    public static List<BlockPos> neighbors(BlockPos p){
        var out=new ArrayList<BlockPos>(26);
        for(int x=-1;x<=1;x++)for(int y=-1;y<=1;y++)for(int z=-1;z<=1;z++)if(x!=0||y!=0||z!=0)out.add(p.offset(x,y,z));
        return out;
    }
    public CompoundTag save(){
        var t=new CompoundTag();t.putUUID("Id",id);t.putLong("Root",root.asLong());var list=new ListTag();
        members.entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(e->{var m=new CompoundTag();m.putLong("Pos",e.getKey().asLong());m.put("State",NbtUtils.writeBlockState(e.getValue()));list.add(m);});
        t.put("Members",list);return t;
    }
    public static CannonTree load(CompoundTag t){
        if(!t.hasUUID("Id"))throw new IllegalArgumentException("Missing tree id");
        var list=t.getList("Members",Tag.TAG_COMPOUND);if(list.size()>MAX_WOOD+MAX_LEAVES)throw new IllegalArgumentException("Tree budget");
        var map=new HashMap<BlockPos,BlockState>();for(var raw:list){var m=(CompoundTag)raw;
            if(map.put(BlockPos.of(m.getLong("Pos")),NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(),m.getCompound("State")))!=null)throw new IllegalArgumentException("Duplicate tree member");}
        return new CannonTree(t.getUUID("Id"),BlockPos.of(t.getLong("Root")),map);
    }
}
