package com.seggellion.britannia_mod.appliance;

import static org.junit.jupiter.api.Assertions.*;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.Shapes;
import org.junit.jupiter.api.Test;

class ApplianceLowVaultTest {
    private static List<AABB> boxes(int version){
        var out=new ArrayList<AABB>();
        for(var r:ApplianceCorrectedGeometry.body(ApplianceKind.OVEN,version))
            for(var b:ApplianceCorrectedGeometry.piece(r.piece()).boxes())out.add(b.move(r.offset()));
        return out;
    }
    @Test void realRoofIsLowAndTaperedAcrossTheEntireDepth(){
        var current=boxes(7);var old=boxes(6);
        for(double z:new double[]{.3,.75,1.25,1.75,1.95}){
            assertFalse(old.stream().anyMatch(b->b.contains(.5,1.9,z)));
            assertTrue(current.stream().anyMatch(b->b.contains(.5,1.9,z)),"Hidden tall cavern behind low mouth");
            double ceiling=current.stream().filter(b->b.minX<=.5&&b.maxX>.5&&b.minZ<=z&&b.maxZ>z&&b.minY>1)
                    .mapToDouble(b->b.minY).min().orElseThrow();
            assertTrue(ceiling>=1.6875-1e-7&&ceiling<=1.75+1e-7,"Conservative 1/16 roof collision exceeds its mesh allowance");
            double sample=1+.75*.75;
            double left=current.stream().filter(b->b.minZ<=z&&b.maxZ>z&&b.minY<=sample&&b.maxY>sample&&b.maxX<=.5).mapToDouble(b->b.maxX).max().orElseThrow();
            double right=current.stream().filter(b->b.minZ<=z&&b.maxZ>z&&b.minY<=sample&&b.maxY>sample&&b.minX>=.5).mapToDouble(b->b.minX).min().orElseThrow();
            assertTrue(right-left<=1.25*.8,"Insufficient inward taper");
        }
        double crown=ApplianceCorrectedGeometry.body(ApplianceKind.OVEN,7).stream()
                .flatMap(r->ApplianceCorrectedGeometry.piece(r.piece()).faces().stream().filter(f->f.texture().equals("polish_arch"))
                .flatMap(f->f.vertices().stream()).map(v->v.y()+r.offset().getY())).mapToDouble(Double::doubleValue).max().orElseThrow();
        assertEquals(2.25,crown,1e-7);assertEquals(.5,crown-1.75,1e-7);
    }
    @Test void interiorRoofHasCurvedShouldersInsteadOfADominatingFlatSpan(){
        int curved=0;
        for(var row:ApplianceCorrectedGeometry.body(ApplianceKind.OVEN,7))
            for(var face:ApplianceCorrectedGeometry.piece(row.piece()).faces()){
                if(!face.texture().equals("polish_inner"))continue;
                double minY=face.vertices().stream().mapToDouble(v->v.y()+row.offset().getY()).min().orElseThrow();
                double maxY=face.vertices().stream().mapToDouble(v->v.y()+row.offset().getY()).max().orElseThrow();
                double xSpan=face.vertices().stream().mapToDouble(v->v.x()).max().orElseThrow()-face.vertices().stream().mapToDouble(v->v.x()).min().orElseThrow();
                double zSpan=face.vertices().stream().mapToDouble(v->v.z()).max().orElseThrow()-face.vertices().stream().mapToDouble(v->v.z()).min().orElseThrow();
                if(minY<1.1875-1e-7||xSpan<1e-7||zSpan<1e-7)continue;
                if(Math.abs(maxY-minY)<1e-7)assertTrue(xSpan<=1.25/4,"Broad flat ceiling");
                else curved++;
                assertTrue(maxY<=1.75+1e-7,"Tall hidden inner roof");
            }
        assertTrue(curved>10,"Missing curved inner roof facets");
    }
    @Test void realShortContentFitsAndOversizedBlocksIntersectInEveryFacing(){
        var cake=Shapes.box(.0625,0,.0625,.9375,.5,.9375);
        var pot=Shapes.box(.3125,0,.3125,.6875,.375,.6875);
        var slab=Shapes.box(0,0,0,1,.5,1);
        for(Direction facing:Direction.Plane.HORIZONTAL){
            var cell=ApplianceGeometry.world(BlockPos.ZERO,facing,new BlockPos(0,1,1));
            assertTrue(ApplianceContentFit.fits(cake,cell,facing,7));
            assertTrue(ApplianceContentFit.fits(pot,cell,facing,7));
            assertTrue(ApplianceContentFit.fits(slab,cell,facing,7),"Fit is not an arbitrary food whitelist");
            assertFalse(ApplianceContentFit.fits(Shapes.block(),cell,facing,7));
            assertTrue(ApplianceContentFit.fits(Shapes.block(),cell,facing,6),"Legacy content contract changed");
        }
    }
    @Test void independentCellsAndAllExistingOuterLowerAndSharedContractsRemain(){
        var a=ApplianceCorrectedGeometry.body(ApplianceKind.OVEN,6);var b=ApplianceCorrectedGeometry.body(ApplianceKind.OVEN,7);
        assertEquals(a.stream().map(ApplianceCorrectedGeometry.PlacedPiece::offset).toList(),b.stream().map(ApplianceCorrectedGeometry.PlacedPiece::offset).toList());
        for(var cell:List.of(new BlockPos(0,1,0),new BlockPos(0,1,1)))assertTrue(b.stream().noneMatch(r->r.offset().equals(cell)));
        assertEquals(boxes(6).stream().filter(v->v.maxY<=1).toList(),boxes(7).stream().filter(v->v.maxY<=1).toList());
        for(Direction d:new Direction[]{null,Direction.NORTH,Direction.EAST,Direction.SOUTH,Direction.WEST}){
            assertEquals(ApplianceCorrectedGeometry.profile(d,6),ApplianceCorrectedGeometry.profile(d,7));
            assertEquals(ApplianceCorrectedGeometry.lowRoof(ApplianceKind.FIREPLACE,d,6),ApplianceCorrectedGeometry.lowRoof(ApplianceKind.FIREPLACE,d,7));
        }
        assertEquals(ApplianceCorrectedGeometry.body(ApplianceKind.FIREPLACE,6),ApplianceCorrectedGeometry.body(ApplianceKind.FIREPLACE,7));
        assertEquals(ApplianceCorrectedGeometry.shaft(false,6),ApplianceCorrectedGeometry.shaft(false,7));
        assertEquals(ApplianceCorrectedGeometry.shaft(true,6),ApplianceCorrectedGeometry.shaft(true,7));
        for(double x:new double[]{-.249,.124,.876,1.249})for(double z:new double[]{.8,1.2,1.8,2.2})
            assertTrue(boxes(7).stream().anyMatch(v->v.contains(x,2.09,z)),"Reopened repaired chimney gap");
    }
}
