package com.seggellion.britannia_mod.baking;

import static org.junit.jupiter.api.Assertions.*;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.shapes.*;
import org.junit.jupiter.api.*;

class FlourBagGeometryTest {
    @BeforeAll static void bootstrap(){SharedConstants.tryDetectVersion();Bootstrap.bootStrap();}
    @Test void closedSacksContactExactlyAtTheNextBlockWithoutIntersecting(){
        for(var facing:new Direction[]{Direction.NORTH,Direction.EAST,Direction.SOUTH,Direction.WEST}){
            var shape=FlourBagGeometry.shape(BakingState.bag(Grain.WHEAT,20),facing);
            assertEquals(0,shape.min(Direction.Axis.Y));assertEquals(1,shape.max(Direction.Axis.Y));
            assertFalse(Shapes.joinIsNotEmpty(shape,shape.move(0,1,0),BooleanOp.AND));
            assertTrue(shape.toAabbs().stream().anyMatch(b->b.maxY==1&&b.minX<=.5&&b.maxX>=.5&&b.minZ<=.5&&b.maxZ>=.5));
            assertTrue(shape.toAabbs().stream().anyMatch(b->b.minY==0&&b.minX<=.5&&b.maxX>=.5&&b.minZ<=.5&&b.maxZ>=.5));
            assertTrue(Shapes.joinIsNotEmpty(Shapes.block(),shape,BooleanOp.ONLY_FIRST),"Must not disguise a sack as a full cube");
        }
    }
    @Test void openBagHasAHollowMouthAndAnAuthoritativeDecreasingFlourSurface(){
        double last=0;
        for(int n=1;n<=20;n++){
            var shape=FlourBagGeometry.shape(BakingState.openedBag(Grain.WHEAT,n),Direction.NORTH);
            double center=shape.toAabbs().stream().filter(b->b.minX<.5&&b.maxX>.5&&b.minZ<.5&&b.maxZ>.5).mapToDouble(b->b.maxY).max().orElseThrow();
            assertEquals((1.6+(12.5-1.6)*n/20)/16,center,1e-7);assertTrue(center>last);last=center;
            assertTrue(center<shape.max(Direction.Axis.Y));assertTrue(shape.max(Direction.Axis.Y)<1);
        }
    }
}
