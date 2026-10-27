package com.seggellion.britannia_mod.appliance;

import static org.junit.jupiter.api.Assertions.*;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.world.phys.AABB;
import org.junit.jupiter.api.Test;

class ApplianceOvenDomeJoinTest {
    private static List<AABB> boxes(int version) {
        var out=new ArrayList<AABB>();
        for(var row:ApplianceCorrectedGeometry.body(ApplianceKind.OVEN,version))
            for(var box:ApplianceCorrectedGeometry.piece(row.piece()).boxes())out.add(box.move(row.offset()));
        return out;
    }
    private static boolean occupied(List<AABB> boxes,double x,double y,double z) {
        return boxes.stream().anyMatch(b->b.contains(x,y,z));
    }
    @Test void thickVaultSpansTheWholeDepthAndKeepsRealBlockClearance() {
        var old=boxes(5);var revised=boxes(6);
        double inner=Double.NEGATIVE_INFINITY,outer=inner;
        for(var row:ApplianceCorrectedGeometry.body(ApplianceKind.OVEN,6))
            for(var face:ApplianceCorrectedGeometry.piece(row.piece()).faces())
                for(var v:face.vertices()) {
                    if(face.texture().equals("polish_inner")&&Math.abs(v.x()+row.offset().getX()-.5)<1e-7&&v.y()+row.offset().getY()<2.125)
                        inner=Math.max(inner,v.y()+row.offset().getY());
                    if(face.texture().equals("polish_arch"))outer=Math.max(outer,v.y()+row.offset().getY());
                }
        assertEquals(2.015625,inner,1e-7);assertEquals(2.25,outer,1e-7);
        assertEquals(.234375,outer-inner,1e-7);
        for(double z:new double[]{.3,.6,1,1.5,1.95}) {
            assertFalse(occupied(old,.5,2.03125,z));
            assertTrue(occupied(revised,.5,2.03125,z),"Only the front border was thickened");
        }
        var clear=new AABB(0,1,.25,1,2,2);
        for(Direction facing:Direction.Plane.HORIZONTAL)for(var b:revised)
            assertFalse(ApplianceCorrectedGeometry.rotate(b,facing).intersects(ApplianceCorrectedGeometry.rotate(clear,facing)));
        var rows=ApplianceCorrectedGeometry.body(ApplianceKind.OVEN,6);
        for(var empty:List.of(new BlockPos(0,1,0),new BlockPos(0,1,1)))
            assertTrue(rows.stream().noneMatch(r->r.offset().equals(empty)));
    }
    @Test void chimneyIsSeatedWhereTheFormerFlatBottomFloatedInEveryFacing() {
        var old=boxes(5);var revised=boxes(6);
        assertFalse(occupied(old,-.249,2.09,.8),"Regression sample missed the original slit");
        for(Direction facing:Direction.Plane.HORIZONTAL) {
            var rotated=revised.stream().map(b->ApplianceCorrectedGeometry.rotate(b,facing)).toList();
            for(double x:new double[]{-.249,-.125,.124,.876,1.125,1.249})
                for(double z:new double[]{.8,1.2,1.8,2.2})for(double y:new double[]{2.06,2.125,2.2,2.3}) {
                    var probe=ApplianceCorrectedGeometry.rotate(new AABB(x,y,z,x+.0001,y+.0001,z+.0001),facing);
                    assertTrue(occupied(rotated,probe.getCenter().x,probe.getCenter().y,probe.getCenter().z),"Disconnected neck at "+facing);
                }
        }
    }
    @Test void footprintFireboxAndEverySharedRouteRemainIdenticalToGeometryFive() {
        var oldRows=ApplianceCorrectedGeometry.body(ApplianceKind.OVEN,5);
        var newRows=ApplianceCorrectedGeometry.body(ApplianceKind.OVEN,6);
        assertEquals(oldRows.stream().map(ApplianceCorrectedGeometry.PlacedPiece::offset).toList(),
                     newRows.stream().map(ApplianceCorrectedGeometry.PlacedPiece::offset).toList());
        for(var old:oldRows)if(old.offset().getY()==0) {
            var next=newRows.stream().filter(r->r.offset().equals(old.offset())).findFirst().orElseThrow();
            assertEquals(ApplianceCorrectedGeometry.piece(old.piece()),ApplianceCorrectedGeometry.piece(next.piece()));
        }
        for(Direction slope:new Direction[]{null,Direction.NORTH,Direction.EAST,Direction.SOUTH,Direction.WEST}) {
            assertEquals(ApplianceCorrectedGeometry.profile(slope,5),ApplianceCorrectedGeometry.profile(slope,6));
            assertEquals(ApplianceCorrectedGeometry.lowRoof(ApplianceKind.FIREPLACE,slope,5),ApplianceCorrectedGeometry.lowRoof(ApplianceKind.FIREPLACE,slope,6));
        }
        assertEquals(ApplianceCorrectedGeometry.body(ApplianceKind.FIREPLACE,5),ApplianceCorrectedGeometry.body(ApplianceKind.FIREPLACE,6));
        assertEquals(ApplianceCorrectedGeometry.shaft(false,5),ApplianceCorrectedGeometry.shaft(false,6));
        assertEquals(ApplianceCorrectedGeometry.shaft(true,5),ApplianceCorrectedGeometry.shaft(true,6));
        assertEquals(com.seggellion.britannia_mod.client.appliance.ApplianceFireShape.volume(ApplianceKind.OVEN,5,10),
                     com.seggellion.britannia_mod.client.appliance.ApplianceFireShape.volume(ApplianceKind.OVEN,6,10));
    }
}
