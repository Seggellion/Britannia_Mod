package com.seggellion.britannia_mod.mill;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** One block-centred transform for cells, source geometry, controls and physical bounds. */
public final class MillGeometry {
    public static final int WIDTH=2, DEPTH=3, HEIGHT=3, CELLS=18;
    public static final AABB LEVER=new AABB(1.48,1.68,1.08,1.82,2.35,1.65);
    public static final AABB CRANK=new AABB(.15,0,0,1.55,1.02,.92);
    private MillGeometry() {}

    public static BlockPos local(int part) {
        if(part<0 || part>=CELLS) throw new IllegalArgumentException("Mill part");
        return new BlockPos(part%WIDTH,part/(WIDTH*DEPTH),(part/WIDTH)%DEPTH);
    }

    public static BlockPos cell(BlockPos root,Direction facing,int part) {
        var p=local(part);
        return switch(horizontal(facing)) {
            case NORTH -> root.offset(p);
            case EAST -> root.offset(-p.getZ(),p.getY(),p.getX());
            case SOUTH -> root.offset(-p.getX(),p.getY(),-p.getZ());
            case WEST -> root.offset(p.getZ(),p.getY(),-p.getX());
            default -> throw new IllegalStateException();
        };
    }

    public static List<BlockPos> cells(BlockPos root,Direction facing) {
        var cells=new ArrayList<BlockPos>(CELLS);
        for(int i=0;i<CELLS;i++) cells.add(cell(root,facing,i));
        return List.copyOf(cells);
    }

    public static Vec3 world(BlockPos root,Direction facing,Vec3 local) {
        double x=local.x-.5,z=local.z-.5;
        Vec3 rotated=switch(horizontal(facing)) {
            case NORTH -> new Vec3(x,local.y,z);
            case EAST -> new Vec3(-z,local.y,x);
            case SOUTH -> new Vec3(-x,local.y,-z);
            case WEST -> new Vec3(z,local.y,-x);
            default -> throw new IllegalStateException();
        };
        return rotated.add(root.getX()+.5,root.getY(),root.getZ()+.5);
    }

    public static Vec3 inverse(BlockPos root,Direction facing,Vec3 world) {
        double x=world.x-root.getX()-.5,z=world.z-root.getZ()-.5,y=world.y-root.getY();
        return switch(horizontal(facing)) {
            case NORTH -> new Vec3(x+.5,y,z+.5);
            case EAST -> new Vec3(z+.5,y,-x+.5);
            case SOUTH -> new Vec3(-x+.5,y,-z+.5);
            case WEST -> new Vec3(-z+.5,y,x+.5);
            default -> throw new IllegalStateException();
        };
    }

    public static AABB worldBounds(BlockPos root,Direction facing,AABB local) {
        var a=world(root,facing,new Vec3(local.minX,local.minY,local.minZ));
        var b=world(root,facing,new Vec3(local.maxX,local.maxY,local.maxZ));
        return new AABB(Math.min(a.x,b.x),Math.min(a.y,b.y),Math.min(a.z,b.z),
                Math.max(a.x,b.x),Math.max(a.y,b.y),Math.max(a.z,b.z));
    }

    public static AABB bounds(BlockPos root,Direction facing) {
        return worldBounds(root,facing,new AABB(0,0,0,WIDTH,HEIGHT,DEPTH));
    }

    /** A section can be culled while this installation's adjacent geometry remains in view. */
    public static boolean crossesSection(BlockPos root,Direction facing) {
        var b=bounds(root,facing);
        int x=(root.getX()>>4)*16,y=(root.getY()>>4)*16,z=(root.getZ()>>4)*16;
        return b.minX<x || b.minY<y || b.minZ<z || b.maxX>x+16 || b.maxY>y+16 || b.maxZ>z+16;
    }

    private static Direction horizontal(Direction facing) {
        if(facing==null || !facing.getAxis().isHorizontal()) throw new IllegalArgumentException("Horizontal mill facing required");
        return facing;
    }
}
