package com.seggellion.britannia_mod.appliance;

import static org.junit.jupiter.api.Assertions.*;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.world.phys.AABB;
import org.junit.jupiter.api.Test;

class ApplianceCompactOvenTest {
    private static final int COMPACT=5;
    private static List<AABB> boxes(List<ApplianceCorrectedGeometry.PlacedPiece> rows){
        var result=new ArrayList<AABB>();
        for(var row:rows)for(var box:ApplianceCorrectedGeometry.piece(row.piece()).boxes())result.add(box.move(row.offset()));
        return result;
    }
    @Test void realMasonryIsTwoBlocksSquareWithMidTorsoFloorAndHeadHeightDome(){
        var rows=ApplianceCorrectedGeometry.body(ApplianceKind.OVEN,COMPACT);
        var boxes=boxes(rows);
        // Exclude only the unchanged cross-section chimney continuation above the dome.
        var body=boxes.stream().filter(b->b.minY<2.25).toList();
        assertEquals(-.5,body.stream().mapToDouble(b->b.minX).min().orElseThrow());
        assertEquals(1.5,body.stream().mapToDouble(b->b.maxX).max().orElseThrow());
        assertEquals(.25,body.stream().mapToDouble(b->b.minZ).min().orElseThrow());
        assertEquals(2.25,body.stream().mapToDouble(b->b.maxZ).max().orElseThrow());
        double crown=rows.stream().flatMap(r->ApplianceCorrectedGeometry.piece(r.piece()).faces().stream()
                .filter(f->f.texture().equals("polish_arch")).flatMap(f->f.vertices().stream())
                .map(v->v.y()+r.offset().getY())).mapToDouble(Double::doubleValue).max().orElseThrow();
        assertEquals(2.25,crown,1e-7);
        for(Direction facing:Direction.Plane.HORIZONTAL){
            var support=rows.stream().filter(r->r.offset().equals(new BlockPos(0,0,1))).findFirst().orElseThrow();
            var shape=ApplianceCorrectedGeometry.shape(List.of(support.piece()),facing);
            assertEquals(1,shape.bounds().maxY);
            assertTrue(shape.toAabbs().stream().anyMatch(b->b.minY==.8125&&b.maxY==1));
            assertFalse(shape.toAabbs().stream().anyMatch(b->b.contains(.5,.5,.5)),"Firebox below the floor became solid");
            for(BlockPos empty:List.of(new BlockPos(0,1,0),new BlockPos(0,1,1)))
                assertFalse(rows.stream().anyMatch(r->r.offset().equals(empty)));
            var clear=ApplianceCorrectedGeometry.rotate(new AABB(0,1,.25,1,2,2),facing);
            for(var box:boxes)assertFalse(ApplianceCorrectedGeometry.rotate(box,facing).intersects(clear));
        }
    }
    @Test void fireboxAndBakingCavityHaveMatchingNarrowerOpeningsAndThickerWallRatio(){
        var boxes=boxes(ApplianceCorrectedGeometry.body(ApplianceKind.OVEN,COMPACT));
        for(double y:new double[]{.5,1.25}){
            double left=-10,right=10;
            for(var box:boxes)if(box.minY<=y&&box.maxY>y&&box.minZ<=1.5&&box.maxZ>1.5){
                if(box.maxX<=.5)left=Math.max(left,box.maxX);
                if(box.minX>=.5)right=Math.min(right,box.minX);
            }
            assertEquals(-.125,left);assertEquals(1.125,right);assertEquals(1.25,right-left);
            assertTrue((2-(right-left))/2 > (3-2)/3, "Relative masonry thickness did not increase");
        }
    }
    @Test void everyFacingAndLowRoofKeepRealContentCellsAndAllChimneyAndFireplaceLayouts(){
        BlockPos root=new BlockPos(10,70,10);
        for(Direction facing:Direction.Plane.HORIZONTAL){
            assertEquals(ApplianceGeometry.world(root,facing,new BlockPos(0,1,1)),ApplianceCorrectedGeometry.cavity(root,facing,5));
            assertEquals(ApplianceGeometry.cavity(root,facing),ApplianceCorrectedGeometry.cavity(root,facing,4));
            assertEquals(ApplianceGeometry.access(root,facing),ApplianceCorrectedGeometry.access(root,facing,3));
            for(Direction slope:new Direction[]{null,Direction.NORTH,Direction.EAST,Direction.SOUTH,Direction.WEST}){
                assertEquals(ApplianceCorrectedGeometry.profile(slope,4),ApplianceCorrectedGeometry.profile(slope,5));
                assertEquals(ApplianceCorrectedGeometry.lowRoof(ApplianceKind.FIREPLACE,slope,4),ApplianceCorrectedGeometry.lowRoof(ApplianceKind.FIREPLACE,slope,5));
                for(var box:boxes(ApplianceCorrectedGeometry.lowRoof(ApplianceKind.OVEN,slope,5)))
                    assertFalse(box.intersects(new AABB(0,1,.25,1,2,2)));
            }
        }
        assertEquals(ApplianceCorrectedGeometry.shaft(false,4),ApplianceCorrectedGeometry.shaft(false,5));
        assertEquals(ApplianceCorrectedGeometry.shaft(true,4),ApplianceCorrectedGeometry.shaft(true,5));
        assertEquals(ApplianceCorrectedGeometry.body(ApplianceKind.FIREPLACE,4),ApplianceCorrectedGeometry.body(ApplianceKind.FIREPLACE,5));
    }
    @Test void cutStoneUvsHaveAreaAndApplyOnlyToTheFrontArchRing(){
        int checked=0;
        for(String id:ApplianceCorrectedGeometry.pieceIds())if(id.startsWith("p5_")||id.startsWith("p6_")||id.startsWith("p7_"))
            for(var face:ApplianceCorrectedGeometry.piece(id).faces())if(face.texture().equals("polish_arch")){
                var vs=face.vertices();double area=0;
                for(int i=0;i<4;i++){
                    var a=vs.get(i);var b=vs.get((i+1)%4);
                    assertEquals(vs.getFirst().z(),a.z(),1e-7,"Extruded roof face used flat arch UVs");
                    area+=a.u()*b.v()-b.u()*a.v();
                }
                assertTrue(Math.abs(area)>2e-8,"Positive-area masonry sampled a single atlas edge: "+id);
                checked++;
            }
        assertTrue(checked>0);
    }
}
