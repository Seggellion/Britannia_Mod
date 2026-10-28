package com.seggellion.britannia_mod.client.appliance;

import static org.junit.jupiter.api.Assertions.*;
import com.seggellion.britannia_mod.appliance.ApplianceCorrectedGeometry;
import com.seggellion.britannia_mod.appliance.ApplianceKind;
import com.seggellion.britannia_mod.appliance.ApplianceGeometry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class ApplianceOverhangMeshTest {
    @BeforeAll static void bootstrap(){SharedConstants.tryDetectVersion();Bootstrap.bootStrap();}
    @Test void actualFrontArchLightSamplesFollowPhysicalHeightAcrossRehomedAndOrdinaryCells(){
        BlockPos root=new BlockPos(47,111,15);int overhanging=0,ordinary=0;
        for(Direction facing:Direction.Plane.HORIZONTAL)for(var row:ApplianceCorrectedGeometry.body(ApplianceKind.OVEN,7)){
            var host=ApplianceGeometry.world(root,facing,row.offset());
            for(var face:ApplianceCorrectedGeometry.piece(row.piece()).faces())if(face.texture().equals("polish_arch")){
                double y=face.vertices().stream().mapToDouble(ApplianceCorrectedGeometry.Vertex::y).average().orElseThrow();
                var sample=ApplianceFragmentBakedModel.archLightSample(host,facing,y);
                assertEquals((int)Math.floor(host.getY()+y),sample.getY());
                assertEquals(host.relative(facing).getX(),sample.getX());
                assertEquals(host.relative(facing).getZ(),sample.getZ());
                if(y>=1){overhanging++;assertNotEquals(host.getY(),sample.getY(),"Old host light must differ from the visible roof row");}
                else ordinary++;
                for(var v:face.vertices())assertEquals(.25,v.z(),1e-7,"Front-only lighting assumption must match every actual face");
            }
        }
        assertEquals(64,overhanging);assertEquals(176,ordinary);
    }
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
