package com.seggellion.britannia_mod.client.appliance;

import static org.junit.jupiter.api.Assertions.*;
import com.seggellion.britannia_mod.appliance.ApplianceKind;
import org.junit.jupiter.api.Test;

class ApplianceFlameReadabilityTest {
    @Test void everyLiveFractionRetainsThreeFrontTonguesThroughoutTheFullAnimationCycle(){
        for(var kind:ApplianceKind.values())for(double level:new double[]{1.0/2400,.04,.5,1,3,5,7,10}){
            var v=ApplianceFireShape.volume(kind,7,level);
            for(double seed:new double[]{0,.71,2.4,6.1})for(double t=0;t<128;t+=.5)for(int tongue=0;tongue<3;tongue++)
                assertTrue(ApplianceFireShape.tonguePresence(v,tongue,t,seed)>=.82);
        }
        for(var kind:ApplianceKind.values()){
            var cold=ApplianceFireShape.volume(kind,7,0);
            assertEquals(0,cold.height());
            for(int tongue=0;tongue<ApplianceFireShape.TONGUES;tongue++)assertEquals(0,ApplianceFireShape.tonguePresence(cold,tongue,20,.7));
        }
    }
    @Test void mediumCompactOvenHasVisibleFrontGeometryOutsideTheFiveUnitWoodPile(){
        var v=ApplianceFireShape.volume(ApplianceKind.OVEN,7,4.5);
        var wood=ApplianceFireShape.woodVolume(ApplianceKind.OVEN,7);
        double frontCrossSplit=wood.centerZ()-wood.depth()*.82*.76/2-(.045+.050*Math.sqrt(.5));
        for(int t=0;t<128;t++){
            double nearest=Double.POSITIVE_INFINITY;
            for(int tongue=0;tongue<3;tongue++)for(int ring=0;ring<3;ring++)for(int side=0;side<ApplianceFireShape.SIDES;side++)
                nearest=Math.min(nearest,ApplianceFireShape.tonguePoint(v,tongue,ring,side,t,.71).z());
            assertTrue(nearest<frontCrossSplit,"Medium flame geometry remains buried behind the front cross splits");
        }
    }
    @Test void allTenLevelsGainUsefulSizeAndOvenHighFireAddsDensityWithRestrainedHeight(){
        for(var kind:ApplianceKind.values()){
            double previousWidth=0,previousHeight=0;
            for(int level=1;level<=10;level++){
                var v=ApplianceFireShape.volume(kind,7,level-.5);
                assertTrue(v.width()>previousWidth+.03);assertTrue(v.height()>previousHeight+.01);
                previousWidth=v.width();previousHeight=v.height();
            }
        }
        var oven5=ApplianceFireShape.volume(ApplianceKind.OVEN,7,5);var oven10=ApplianceFireShape.volume(ApplianceKind.OVEN,7,10);
        var fire5=ApplianceFireShape.volume(ApplianceKind.FIREPLACE,7,5);var fire10=ApplianceFireShape.volume(ApplianceKind.FIREPLACE,7,10);
        double mid=0,high=0;
        for(int t=0;t<128;t++)for(int tongue=0;tongue<ApplianceFireShape.TONGUES;tongue++){
            mid+=ApplianceFireShape.tonguePresence(oven5,tongue,t,.7);high+=ApplianceFireShape.tonguePresence(oven10,tongue,t,.7);
        }
        assertTrue(high>mid*1.5);assertTrue(oven10.height()<oven5.height()*1.5);
        assertTrue(fire10.height()>fire5.height()*1.3);assertTrue(fire10.width()>fire5.width()*1.5);
        assertTrue(oven10.height()<fire5.height());
    }
    @Test void flameTuningCannotChangeTheExistingWoodFootprintOrItsDiscreteCache(){
        var fireplace=ApplianceFireShape.woodVolume(ApplianceKind.FIREPLACE,7);var oven=ApplianceFireShape.woodVolume(ApplianceKind.OVEN,7);
        assertEquals(1.8,fireplace.width());assertEquals(1.3,fireplace.depth());assertEquals(.87,fireplace.centerZ());
        assertEquals(1.1,oven.width());assertEquals(1.3,oven.depth());assertEquals(1.2,oven.centerZ());
        for(int level=1;level<=10;level++){
            ApplianceFireShape.volume(ApplianceKind.FIREPLACE,7,level);ApplianceFireShape.volume(ApplianceKind.OVEN,7,level);
            assertSame(fireplace,ApplianceFireShape.woodVolume(ApplianceKind.FIREPLACE,7));assertSame(oven,ApplianceFireShape.woodVolume(ApplianceKind.OVEN,7));
            var visual=new ApplianceFireVisualState(10,level-.5,true,level);
            visual.update(10,level-.5,true,Math.min(10,level+1));
            for(float partial:new float[]{0,.5f,1})assertEquals(Math.min(10,level+1),visual.woodUnits(partial));
        }
    }
}
