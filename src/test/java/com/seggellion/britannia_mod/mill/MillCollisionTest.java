package com.seggellion.britannia_mod.mill;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.phys.AABB;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MillCollisionTest {
    @BeforeAll static void bootstrap() {SharedConstants.tryDetectVersion();Bootstrap.bootStrap();}
    @Test void suppliedSweepsStayInsideTheReservedFootprintAndRotateWithEveryMember() {
        double volume=-1;
        for(var facing:Direction.Plane.HORIZONTAL) {
            var envelope=MillGeometry.bounds(BlockPos.ZERO,facing);double sum=0;
            for(int part=0;part<18;part++) {
                var cell=MillGeometry.cell(BlockPos.ZERO,facing,part);
                for(var box:MillCollision.shape(facing,part).toAabbs()) {
                    assertTrue(box.minX>=-1e-8 && box.minY>=-1e-8 && box.minZ>=-1e-8
                            && box.maxX<=1+1e-8 && box.maxY<=1+1e-8 && box.maxZ<=1+1e-8);
                    var world=box.move(cell.getX(),cell.getY(),cell.getZ());
                    assertEquals(world,world.intersect(envelope));sum+=box.getXsize()*box.getYsize()*box.getZsize();
                }
            }
            assertTrue(sum>0 && sum<10,"Collision should follow the model, not fill all 18 cells");
            if(volume>=0) assertEquals(volume,sum,1e-6);volume=sum;
        }
        for(AABB box:MillCollision.sourceBoxes()) assertEquals(box,box.intersect(new AABB(0,0,0,2,3,3)));
    }
}
