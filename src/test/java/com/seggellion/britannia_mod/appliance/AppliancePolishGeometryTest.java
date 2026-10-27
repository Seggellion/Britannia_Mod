package com.seggellion.britannia_mod.appliance;
import static org.junit.jupiter.api.Assertions.*;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.world.phys.AABB;
import org.junit.jupiter.api.Test;

class AppliancePolishGeometryTest {
    @Test void mantelDoublesDepthForwardWithNewOwnedCellsAndLegacyMembershipUnchanged(){
        var old=ApplianceCorrectedGeometry.body(ApplianceKind.FIREPLACE,3);
        var now=ApplianceCorrectedGeometry.body(ApplianceKind.FIREPLACE,4);
        for(Direction facing:Direction.Plane.HORIZONTAL){
            var front=now.stream().filter(p->p.offset().getY()==1&&p.offset().getZ()==-1).toList();
            assertEquals(3,front.size());assertFalse(old.stream().anyMatch(p->p.offset().getY()==1&&p.offset().getZ()==-1));
            for(var p:front){var shape=ApplianceCorrectedGeometry.shape(List.of(p.piece()),facing);assertFalse(shape.isEmpty());
                assertEquals(.1875,shape.bounds().getYsize(),1e-7);
                assertEquals(.25,facing.getAxis()==Direction.Axis.Z?shape.bounds().getZsize():shape.bounds().getXsize(),1e-7);}
        }
        assertEquals(33,old.size());assertEquals(36,now.size());
        assertFalse(old.stream().anyMatch(p->p.piece().startsWith("p4_")));
        assertTrue(now.stream().allMatch(p->p.piece().startsWith("p4_")));
    }
    @Test void entireOvenSupportIsHalfBlockThickWithStableTopAndClearLowerWidth(){
        for(Direction facing:Direction.Plane.HORIZONTAL){
            var layout=ApplianceCorrectedGeometry.body(ApplianceKind.OVEN,4);
            var support=layout.stream().filter(p->p.offset().equals(new BlockPos(0,1,1))).findFirst().orElseThrow();
            AABB b=ApplianceCorrectedGeometry.shape(List.of(support.piece()),facing).bounds();
            assertEquals(.5,b.minY,1e-7);assertEquals(1,b.maxY,1e-7);assertEquals(.5,b.getYsize(),1e-7);
            var old=ApplianceCorrectedGeometry.body(ApplianceKind.OVEN,3).stream().filter(p->p.offset().equals(new BlockPos(0,1,1))).findFirst().orElseThrow();
            assertEquals(.125,ApplianceCorrectedGeometry.shape(List.of(old.piece()),facing).bounds().getYsize(),1e-7);
            for(var p:layout)for(AABB box:ApplianceCorrectedGeometry.piece(p.piece()).boxes()){
                AABB placed=box.move(p.offset());
                assertFalse(placed.intersects(new AABB(-.5,.375,.1875,1.5,1.5,2.5)),"Lower interior blocked");
                assertFalse(placed.intersects(new AABB(-.5,2,0,1.5,3,2)),"Upper content shrank");
            }
            assertFalse(layout.stream().anyMatch(p->p.offset().equals(new BlockPos(0,2,1))));
        }
    }
}
