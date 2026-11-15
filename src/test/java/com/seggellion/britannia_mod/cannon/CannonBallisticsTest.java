package com.seggellion.britannia_mod.cannon;

import net.minecraft.core.*;
import net.minecraft.world.phys.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CannonBallisticsTest {
    @Test void trajectoryIsDeterministicAndElevationChangesRangeAndApex(){
        double[] apex=new double[3],range=new double[3];int i=0;
        for(int elevation:new int[]{0,15,30}){
            var p=new Vec3(0,3,0);var v=CannonModelSpace.forward(Direction.NORTH,0,elevation).scale(3);
            for(int tick=0;tick<200&&p.y>=0;tick++){p=p.add(v);apex[i]=Math.max(apex[i],p.y);v=CannonBallistics.nextVelocity(v,.05,.99);}
            range[i++]=-p.z;
        }
        assertTrue(apex[2]>apex[1]&&apex[1]>apex[0]);assertTrue(range[2]>range[1]&&range[1]>range[0]);
        var v=new Vec3(1,1,-2);assertEquals(CannonBallistics.nextVelocity(v,.05,.99),CannonBallistics.nextVelocity(v,.05,.99));
        for(int n=0;n<100;n++)v=CannonBallistics.nextVelocity(v,.05,.99);assertTrue(v.y<0);
    }
    @Test void directionMatchesMuzzleAxisForEveryFacingAndApprovedExtremes(){
        for(var f:Direction.Plane.HORIZONTAL)for(int yaw:new int[]{-8,0,8})for(int pitch:new int[]{0,15,30}){
            var pivot=CannonModelSpace.world(BlockPos.ZERO,f,CannonModelSpace.pose(CannonModelSpace.PITCH_PIVOT,yaw,pitch));
            var axis=CannonModelSpace.muzzle(BlockPos.ZERO,f,yaw,pitch).subtract(pivot).normalize();var direction=CannonModelSpace.forward(f,yaw,pitch);
            assertEquals(0,axis.distanceTo(direction),1e-12);assertEquals(Math.sin(Math.toRadians(pitch)),direction.y,1e-12);
        }
        assertTrue(CannonModelSpace.forward(Direction.NORTH,8,0).x<0);assertTrue(CannonModelSpace.forward(Direction.NORTH,-8,0).x>0);
    }
    @Test void sweptRadiusDetectsGlancingThinObstacleAndStartingOverlap(){
        var block=new AABB(1,0,0,1.02,1,1);var from=new Vec3(0,1.05,.5);var to=new Vec3(3.5,1.05,.5);
        assertTrue(block.clip(from,to).isEmpty());var hit=CannonFlightTrace.intersection(block.inflate(.1),from,to).orElseThrow();assertEquals(.9,hit.x,1e-12);
        assertEquals(from,CannonFlightTrace.intersection(new AABB(from.subtract(.1,.1,.1),from.add(.1,.1,.1)),from,to).orElseThrow());
    }
    @Test void invalidTuningIsRejectedAndTerminalVelocityFitsVanillaPackets(){
        assertThrows(IllegalArgumentException.class,()->new CannonBallistics.Parameters(Double.NaN,.05,.99,200,256));
        assertThrows(IllegalArgumentException.class,()->new CannonBallistics.Parameters(4,.05,.99,200,256));
        assertThrows(IllegalArgumentException.class,()->new CannonBallistics.Parameters(3,0,.99,200,256));
        assertThrows(IllegalArgumentException.class,()->new CannonBallistics.Parameters(3,.05,1.1,200,256));
        assertThrows(IllegalArgumentException.class,()->new CannonBallistics.Parameters(3,.05,.99,0,256));
        var v=new Vec3(3,1,0);for(int n=0;n<600;n++){v=CannonBallistics.nextVelocity(v,.15,1);assertTrue(v.length()<=3.500000001);}
    }
}
