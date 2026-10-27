package com.seggellion.britannia_mod.client.appliance;
import static org.junit.jupiter.api.Assertions.*;
import com.seggellion.britannia_mod.appliance.ApplianceKind;
import org.junit.jupiter.api.Test;

class AppliancePolishBehaviorTest {
    @Test void behaviorHasDifferentIgnitionLocationsPausesAndNormalizedMotionNotOnlyScale(){
        double[] means=new double[5];int[] stages={1,3,5,8,10};
        for(int band=0;band<stages.length;band++)for(int t=0;t<128;t++)for(int tongue=0;tongue<7;tongue++)
            means[band]+=ApplianceFireShape.tonguePresence(stages[band],tongue,t,.71)/128;
        assertTrue(means[0]<.2);assertTrue(means[1]<1.5);assertTrue(means[2]>means[1]+1);
        assertTrue(means[3]>means[2]+1);assertTrue(means[4]>means[3]);
        for(int t=0;t<128;t++)for(int tongue:new int[]{1,2,4,5})assertEquals(0,ApplianceFireShape.tonguePresence(3,tongue,t,.71));
        for(int t=0;t<128;t++)for(int tongue=0;tongue<7;tongue++)assertTrue(ApplianceFireShape.tonguePresence(10,tongue,t,.71)>=.84);
    }
    @Test void allBandsLoopAt128TicksAndMorphContinuouslyAcrossTheirBoundaries(){
        for(double level:new double[]{1,3,4,5,7,8,9,10})for(int tongue=0;tongue<7;tongue++){
            var v=ApplianceFireShape.volume(ApplianceKind.FIREPLACE,4,level);
            var a=ApplianceFireShape.tonguePoint(v,tongue,4,2,19.37,.73);
            var b=ApplianceFireShape.tonguePoint(v,tongue,4,2,147.37,.73);
            assertEquals(a.x(),b.x(),1e-10);assertEquals(a.y(),b.y(),1e-10);assertEquals(a.z(),b.z(),1e-10);
            assertEquals(ApplianceFireShape.emberPulse(level,19.37,.73),ApplianceFireShape.emberPulse(level,147.37,.73),1e-10);
        }
        for(double edge:new double[]{1,3,5,6,8,10})for(int tongue=0;tongue<7;tongue++)
            assertEquals(ApplianceFireShape.tonguePresence(edge-1e-6,tongue,100001.5,.5),ApplianceFireShape.tonguePresence(edge+1e-6,tongue,100001.5,.5),1e-5);
    }
    @Test void newOvenHighFireRemainsSmallerAndBelowTheThickenedFloor(){
        var oven=ApplianceFireShape.volume(ApplianceKind.OVEN,4,10);
        assertEquals(1.0,oven.height());assertTrue(oven.baseY()+oven.height()<1.5);
        assertTrue(oven.height()<ApplianceFireShape.volume(ApplianceKind.FIREPLACE,4,10).height());
    }
}
