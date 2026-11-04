package com.seggellion.britannia_mod.mill;

import java.util.HashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MillGeometryTest {
    @Test void everyFacingReservesEighteenUniqueCellsWithTheSamePhysicalEnvelope() {
        var root=new BlockPos(15,70,-16);
        for(var facing:Direction.Plane.HORIZONTAL) {
            var cells=MillGeometry.cells(root,facing);
            assertEquals(18,new HashSet<>(cells).size()); assertEquals(root,cells.getFirst());
            var bounds=MillGeometry.bounds(root,facing);
            for(int part=0;part<18;part++) {
                var cell=cells.get(part); var local=MillGeometry.local(part);
                assertTrue(bounds.contains(Vec3.atCenterOf(cell)));
                var expected=MillGeometry.world(root,facing,new Vec3(local.getX()+.5,local.getY()+.5,local.getZ()+.5));
                assertEquals(Vec3.atCenterOf(cell),expected,"model/cell transform mismatch");
            }
            assertEquals(3,bounds.getYsize()); assertEquals(6,bounds.getXsize()*bounds.getZsize());
        }
    }

    @Test void ControlsAndCornersInvertAcrossChunkAndNegativeCoordinateBoundaries() {
        for(var root:new BlockPos[]{new BlockPos(15,64,15),new BlockPos(-16,-50,-16)})
            for(var facing:Direction.Plane.HORIZONTAL)
                for(var point:new Vec3[]{new Vec3(0,0,0),new Vec3(2,3,3),MillGeometry.LEVER.getCenter(),MillGeometry.CRANK.getCenter()}) {
                    var decoded=MillGeometry.inverse(root,facing,MillGeometry.world(root,facing,point));
                    assertEquals(point.x,decoded.x,1e-10);assertEquals(point.y,decoded.y,1e-10);assertEquals(point.z,decoded.z,1e-10);
                }
    }

    @Test void facingRotatesTheFootprintAroundTheRootBlockCentre() {
        var zero=BlockPos.ZERO;
        assertEquals(new AABB(0,0,0,2,3,3),MillGeometry.bounds(zero,Direction.NORTH));
        assertEquals(new AABB(-2,0,0,1,3,2),MillGeometry.bounds(zero,Direction.EAST));
        assertEquals(new AABB(-1,0,-2,1,3,1),MillGeometry.bounds(zero,Direction.SOUTH));
        assertEquals(new AABB(0,0,-1,3,3,1),MillGeometry.bounds(zero,Direction.WEST));
        assertThrows(IllegalArgumentException.class,()->MillGeometry.cells(zero,Direction.UP));
    }

    @Test void onlyRootsWhoseFiniteInstallationCrossesASectionNeedOffSectionRegistration() {
        for(var facing:Direction.Plane.HORIZONTAL) {
            assertFalse(MillGeometry.crossesSection(new BlockPos(7,70,7),facing));
            assertTrue(MillGeometry.crossesSection(new BlockPos(15,79,15),facing));
            assertTrue(MillGeometry.crossesSection(new BlockPos(-16,63,-16),facing));
        }
        assertFalse(MillGeometry.crossesSection(new BlockPos(14,77,13),Direction.NORTH),"touching an edge does not cross it");
        assertTrue(MillGeometry.crossesSection(new BlockPos(14,77,13),Direction.WEST));
        assertFalse(MillGeometry.crossesSection(BlockPos.ZERO,Direction.NORTH));
        assertTrue(MillGeometry.crossesSection(BlockPos.ZERO,Direction.EAST));
    }
}
