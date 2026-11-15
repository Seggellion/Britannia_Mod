package com.seggellion.britannia_mod.cannon;
import net.minecraft.core.*;
import net.minecraft.world.phys.*;
import net.minecraft.world.phys.shapes.*;
import org.junit.jupiter.api.*;
import static org.junit.jupiter.api.Assertions.*;
class CannonPoseCollisionTest {
    @BeforeAll static void bootstrap(){net.minecraft.SharedConstants.tryDetectVersion();net.minecraft.server.Bootstrap.bootStrap();}
    @Test void neutralVoxelOccupancyExactlyMatchesRegeneratedSourceCollision(){
        for(var f:Direction.Plane.HORIZONTAL)for(int i=0;i<36;i++)assertFalse(Shapes.joinIsNotEmpty(CannonCollision.shape(f,i),CannonPoseCollision.shape(f,i,CannonAim.NEUTRAL),BooleanOp.NOT_SAME),f+" part "+i);
    }
    @Test void extremePosesFitEveryFacingAndKeepStaticWheels(){
        for(var f:Direction.Plane.HORIZONTAL)for(var a:new CannonAim[]{new CannonAim(-8,0),new CannonAim(8,0),new CannonAim(-8,30),new CannonAim(8,30)}){
            var reservation=CannonGeometry.reservation(BlockPos.ZERO,f);
            for(var b:CannonPoseCollision.boxes(f,a))assertTrue(b.minX>=reservation.minX&&b.minY>=reservation.minY&&b.minZ>=reservation.minZ&&b.maxX<=reservation.maxX&&b.maxY<=reservation.maxY&&b.maxZ<=reservation.maxZ);
            for(int i=0;i<36;i++)for(var b:CannonPoseCollision.shape(f,i,a).toAabbs())assertTrue(b.minX>=0&&b.minY>=0&&b.minZ>=0&&b.maxX<=1&&b.maxY<=1&&b.maxZ<=1);
            if(a.pitch()==30){boolean upper=false;for(int i=0;i<36;i++)if(CannonGeometry.local(i).getY()==2&&!CannonPoseCollision.shape(f,i,a).isEmpty())upper=true;assertTrue(upper,"Raised barrel must occupy its visible upper layer");}
        }
        var neutral=CannonPoseCollision.boxes(Direction.NORTH,CannonAim.NEUTRAL);var raised=CannonPoseCollision.boxes(Direction.NORTH,new CannonAim(8,30));int same=0,moving=0;
        for(int i=0;i<neutral.size();i++){if(neutral.get(i).equals(raised.get(i)))same++;else moving++;}assertTrue(same>=150);assertTrue(moving>=329);
    }
    @Test void oneDegreeSweepsEncloseIntermediateBarrelSockets(){
        for(var f:Direction.Plane.HORIZONTAL)for(int pitch=0;pitch<30;pitch++){
            var from=new CannonAim(8,pitch);var to=new CannonAim(8,pitch+1);var sweep=CannonPoseCollision.swept(f,from,to);
            // The muzzle centre is in the bore, so test an actual shell point above it.
            var source=new Vec3(0,23.7,-35.8);
            for(double t:new double[]{.1,.3,.5,.7,.9}){var p=CannonModelSpace.world(BlockPos.ZERO,f,CannonModelSpace.pose(source,8,pitch+t));assertTrue(sweep.stream().anyMatch(b->b.inflate(.00001).contains(p)));}
        }
    }
}
