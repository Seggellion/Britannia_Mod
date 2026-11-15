package com.seggellion.britannia_mod.cannon;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CannonModelSpaceTest {
    private static void near(Vec3 expected,Vec3 actual) { assertEquals(0,expected.distanceTo(actual),1e-9); }
    @Test void cardinalMuzzlesAndDirectionsAgreeAtTheVisibleFront() {
        BlockPos root=new BlockPos(13,80,15);
        near(new Vec3(14,81.625,15.0125),CannonModelSpace.muzzle(root,Direction.NORTH,0,0));
        for(Direction facing:Direction.Plane.HORIZONTAL) {
            Vec3 start=CannonModelSpace.world(root,facing,CannonModelSpace.PITCH_PIVOT);
            Vec3 muzzle=CannonModelSpace.muzzle(root,facing,0,0);
            near(Vec3.atLowerCornerOf(facing.getNormal()),muzzle.subtract(start).normalize());
            near(Vec3.atLowerCornerOf(facing.getNormal()),CannonModelSpace.forward(facing,0,0));
        }
    }
    @Test void positiveElevationRaisesTheActualMuzzleAboutTheTrunnions() {
        double e=30,yaw=8;
        Vec3 result=CannonModelSpace.pose(CannonModelSpace.MUZZLE,yaw,e);
        assertEquals(26+28.8*.5,result.y,1e-9);
        assertEquals(28.8,result.distanceTo(CannonModelSpace.PITCH_PIVOT),1e-9);
        near(CannonModelSpace.PITCH_PIVOT,CannonModelSpace.pose(CannonModelSpace.PITCH_PIVOT,yaw,e));
        for(Direction facing:Direction.Plane.HORIZONTAL) {
            Vec3 start=CannonModelSpace.world(BlockPos.ZERO,facing,CannonModelSpace.PITCH_PIVOT);
            Vec3 muzzle=CannonModelSpace.muzzle(BlockPos.ZERO,facing,yaw,e);
            near(muzzle.subtract(start).normalize(),CannonModelSpace.forward(facing,yaw,e));
        }
    }
    @Test void neutralModelFitsExactlyTheIntendedCardinalGridEnvelope() {
        for(Direction facing:Direction.Plane.HORIZONTAL) {
            Vec3 a=CannonModelSpace.world(BlockPos.ZERO,facing,new Vec3(-15.91,.02,-35.8));
            Vec3 b=CannonModelSpace.world(BlockPos.ZERO,facing,new Vec3(15.91,31,44));
            assertEquals(31.82/16,Math.min(Math.abs(a.x-b.x),Math.abs(a.z-b.z)),1e-9);
            assertEquals(79.8/16,Math.max(Math.abs(a.x-b.x),Math.abs(a.z-b.z)),1e-9);
        }
    }
    @Test void invalidPoseAndVerticalFacingAreRejected() {
        assertThrows(IllegalArgumentException.class,()->CannonModelSpace.forward(Direction.UP,0,0));
        assertThrows(IllegalArgumentException.class,()->CannonModelSpace.pose(Vec3.ZERO,Double.NaN,0));
        assertThrows(IllegalArgumentException.class,()->CannonModelSpace.forward(Direction.NORTH,0,Double.POSITIVE_INFINITY));
    }
}
