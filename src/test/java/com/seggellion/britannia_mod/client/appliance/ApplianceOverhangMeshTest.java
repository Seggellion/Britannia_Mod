package com.seggellion.britannia_mod.client.appliance;

import static org.junit.jupiter.api.Assertions.*;
import com.seggellion.britannia_mod.appliance.ApplianceCorrectedGeometry;
import org.junit.jupiter.api.Test;

class ApplianceOverhangMeshTest {
    @Test void bakedVertexGateAcceptsEveryAuthoredRoofVertexButKeepsLegacyBounds(){
        int overhang=0;
        for(String id:ApplianceCorrectedGeometry.pieceIds()){
            double maximum=ApplianceCorrectedGeometry.maximumLocalY(id);
            for(var face:ApplianceCorrectedGeometry.piece(id).faces())for(var v:face.vertices()){
                assertTrue(ApplianceFragmentBakedModel.localY(v.y(),maximum),"Baked mesh would drop physical vertex: "+id);
                if(v.y()>1+1e-7){
                    assertTrue(id.startsWith("p7_")&&id.matches(".*_0_0_[01]"));
                    assertFalse(ApplianceFragmentBakedModel.localY(v.y(),1),"Probe must reproduce old disappearing-roof gate");
                    overhang++;
                }
            }
            if(!id.startsWith("p7_"))assertEquals(1,maximum);
        }
        assertTrue(overhang>100,"Missing the actual support-hosted roof data");
        assertFalse(ApplianceFragmentBakedModel.localY(Double.NaN,2));
        assertFalse(ApplianceFragmentBakedModel.localY(2.01,2));
        assertFalse(ApplianceFragmentBakedModel.localY(-.01,2));
    }
}
