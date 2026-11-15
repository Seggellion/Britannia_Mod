package com.seggellion.britannia_mod.cannon.pile;

import java.util.*;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.*;

/** Canonical original ball radius: 1.6/16 blocks. Four touching spheres form a tetrahedron. */
public final class CannonPileGeometry {
    public static final double RADIUS=1.6;
    private static final VoxelShape[][] SHAPES=new VoxelShape[4][4];
    static{for(int n=1;n<=4;n++)for(var d:Direction.Plane.HORIZONTAL){VoxelShape shape=Shapes.empty();for(var p:centers(n,d))shape=Shapes.or(shape,Shapes.box((p.x-RADIUS)/16,(p.y-RADIUS)/16,(p.z-RADIUS)/16,(p.x+RADIUS)/16,(p.y+RADIUS)/16,(p.z+RADIUS)/16));SHAPES[n-1][d.get2DDataValue()]=shape.optimize();}}
    private CannonPileGeometry(){}
    public static List<Vec3> centers(int count,Direction facing){
        if(count<1||count>4||facing.getAxis().isVertical())throw new IllegalArgumentException("Pile pose");
        double r=RADIUS,s=2*r;List<Vec3> points=switch(count){
            case 1->List.of(new Vec3(8,r,8));
            case 2->List.of(new Vec3(8-r,r,8),new Vec3(8+r,r,8));
            default->{var p=new ArrayList<>(List.of(new Vec3(8-r,r,8+s/Math.sqrt(12)),new Vec3(8+r,r,8+s/Math.sqrt(12)),new Vec3(8,r,8-s/Math.sqrt(3))));if(count==4)p.add(new Vec3(8,r+s*Math.sqrt(2.0/3),8));yield p;}
        };
        int turns=switch(facing){case NORTH->0;case EAST->1;case SOUTH->2;case WEST->3;default->throw new IllegalArgumentException();};
        var result=new ArrayList<Vec3>();for(var p:points){double x=p.x-8,z=p.z-8;for(int i=0;i<turns;i++){double old=x;x=-z;z=old;}result.add(new Vec3(x+8,p.y,z+8));}return List.copyOf(result);
    }
    public static VoxelShape shape(int count,Direction facing){return SHAPES[count-1][facing.get2DDataValue()];}
}
