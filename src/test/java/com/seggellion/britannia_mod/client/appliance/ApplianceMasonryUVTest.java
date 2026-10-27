package com.seggellion.britannia_mod.client.appliance;
import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class ApplianceMasonryUVTest {
    @Test void scaleIsIsotropicPhysicalMappingAndContinuesAcrossCellsAndMeshSections(){
        double[][] face={{0,0,0},{1,0,0},{1,1,0},{0,1,0}};
        for(double scale:new double[]{1.35,2.5})for(int x:new int[]{-17,-1,0,1,15,16,27})for(int y:new int[]{-1,0,15,16,31}){
            int period=ApplianceMasonryUV.period(scale);
            var quads=ApplianceMasonryUV.map(face,new double[]{0,0,-1},Math.floorMod(x,period),Math.floorMod(y,period),0,scale);
            assertFalse(quads.isEmpty());double area=0;
            for(double[][] q:quads){
                for(double[] v:q){assertTrue(v[3]>=0&&v[3]<=16&&v[4]>=0&&v[4]<=16);
                    double expectedU=(Math.floorMod(x,period)+v[0])/scale;
                    double expectedV=-(Math.floorMod(y,period)+v[1])/scale;
                    assertEquals(0,Math.IEEEremainder(expectedU-v[3]/16,1),1e-8);
                    assertEquals(0,Math.IEEEremainder(expectedV-v[4]/16,1),1e-8);}
                for(int i=1;i<3;i++)area+=Math.abs((q[i][0]-q[0][0])*(q[i+1][1]-q[0][1])-(q[i][1]-q[0][1])*(q[i+1][0]-q[0][0]))/2;
            }
            assertEquals(1,area,1e-8,"UV atlas splitting lost/duplicated physical face area");
        }
        assertEquals(27,ApplianceMasonryUV.period(1.35));assertEquals(5,ApplianceMasonryUV.period(2.5));
    }
}
