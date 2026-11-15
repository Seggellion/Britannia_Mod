package com.seggellion.britannia_mod.cannon;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.world.phys.*;

/** C01's source transform: ten supported base cells and a 36-cell clearance reservation. */
public final class CannonGeometry {
    public static final int CELLS=36;
    private static final List<BlockPos> LOCAL;
    static {
        var cells=new ArrayList<BlockPos>();cells.add(BlockPos.ZERO);
        for(int y=0;y<3;y++)for(int z=-1;z<5;z++)for(int x=0;x<2;x++) {
            var p=new BlockPos(x,y,z);if(!p.equals(BlockPos.ZERO))cells.add(p);
        }LOCAL=List.copyOf(cells);
    }
    private CannonGeometry() {}
    public static BlockPos local(int part) { return LOCAL.get(part); }
    public static BlockPos cell(BlockPos root,Direction facing,int part) {
        var p=local(part);var r=CannonModelSpace.cardinal(new Vec3(p.getX(),p.getY(),p.getZ()),facing);
        return root.offset((int)r.x,(int)r.y,(int)r.z);
    }
    public static List<BlockPos> cells(BlockPos root,Direction facing) {
        var result=new ArrayList<BlockPos>();for(int i=0;i<CELLS;i++)result.add(cell(root,facing,i));return List.copyOf(result);
    }
    public static List<BlockPos> supports(BlockPos root,Direction facing) {
        var result=new ArrayList<BlockPos>();
        for(int i=0;i<CELLS;i++){var p=local(i);if(p.getY()==0&&p.getZ()>=0)result.add(cell(root,facing,i).below());}
        return List.copyOf(result);
    }
    /** Click the rear-left foundation cell; the muzzle faces away from the player. */
    public static BlockPos rootFromSupport(BlockPos rearSupport,Direction facing) { return rearSupport.above().relative(facing,4); }
    public static BlockPos rearSupport(BlockPos root,Direction facing) { return root.relative(facing.getOpposite(),4).below(); }
    public static Vec3 world(BlockPos root,Direction facing,Vec3 local) {
        return CannonModelSpace.cardinal(local.subtract(.5,0,.5),facing).add(root.getX()+.5,root.getY(),root.getZ()+.5);
    }
    public static AABB worldBounds(BlockPos root,Direction facing,AABB box) {
        var a=world(root,facing,new Vec3(box.minX,box.minY,box.minZ));var b=world(root,facing,new Vec3(box.maxX,box.maxY,box.maxZ));
        return new AABB(Math.min(a.x,b.x),Math.min(a.y,b.y),Math.min(a.z,b.z),Math.max(a.x,b.x),Math.max(a.y,b.y),Math.max(a.z,b.z));
    }
    public static AABB reservation(BlockPos root,Direction facing) { return worldBounds(root,facing,new AABB(0,0,-1,2,3,5)); }
    public static Set<BlockPos> notificationCells(BlockPos root,Direction facing){
        var result=new HashSet<BlockPos>();var base=new ArrayList<>(cells(root,facing));base.addAll(supports(root,facing));
        for(var p:base){result.add(p);for(Direction d:Direction.values())result.add(p.relative(d));}return Set.copyOf(result);
    }
}
