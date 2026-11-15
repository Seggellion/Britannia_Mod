package com.seggellion.britannia_mod.cannon;
import net.minecraft.core.*;
import net.minecraft.world.phys.*;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class CannonGeometryTest {
    @org.junit.jupiter.api.BeforeAll static void bootstrap(){net.minecraft.SharedConstants.tryDetectVersion();net.minecraft.server.Bootstrap.bootStrap();}
    @Test void everyFacingReserves36UniqueCellsAndTenSeparateSupports(){
        var root=new BlockPos(15,100,-16);
        for(var f:Direction.Plane.HORIZONTAL){
            var cells=CannonGeometry.cells(root,f);var supports=CannonGeometry.supports(root,f);
            assertEquals(36,new HashSet<>(cells).size());assertEquals(root,cells.getFirst());assertEquals(10,new HashSet<>(supports).size());
            assertTrue(Collections.disjoint(cells,supports));assertEquals(root,CannonGeometry.rootFromSupport(CannonGeometry.rearSupport(root,f),f));
            assertTrue(CannonGeometry.notificationCells(root,f).containsAll(cells));
        }
    }
    @Test void reservedBoundsEncloseContinuousC01ArtDomainForEveryFacing(){
        var source=new AABB(-15.91,.02,-37.926564,15.91,44.43,44);
        for(var f:Direction.Plane.HORIZONTAL){var box=CannonGeometry.reservation(BlockPos.ZERO,f);
            for(double x:new double[]{source.minX,source.maxX})for(double y:new double[]{source.minY,source.maxY})for(double z:new double[]{source.minZ,source.maxZ}){
                var point=CannonModelSpace.world(BlockPos.ZERO,f,new Vec3(x,y,z));
                assertTrue(point.x>=box.minX-1e-8&&point.x<=box.maxX+1e-8&&point.y>=box.minY-1e-8&&point.y<=box.maxY+1e-8&&point.z>=box.minZ-1e-8&&point.z<=box.maxZ+1e-8);
            }
        }
    }
    @Test void physicalShapesStayInsideTheirOwnCellsAndClearanceIsNotSolid(){
        for(var f:Direction.Plane.HORIZONTAL){int empty=0,filled=0;
            for(int part=0;part<36;part++){var shape=CannonCollision.shape(f,part);if(shape.isEmpty())empty++;else filled++;
                for(var b:shape.toAabbs())assertTrue(b.minX>=0&&b.minY>=0&&b.minZ>=0&&b.maxX<=1&&b.maxY<=1&&b.maxZ<=1);
                if(CannonGeometry.local(part).getY()==2)assertTrue(shape.isEmpty(),"Neutral cannon must not collide with reserved aiming air");
            }assertTrue(empty>=12);assertTrue(filled>0);
        }
    }
}
