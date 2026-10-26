package com.seggellion.britannia_mod.appliance;

import static org.junit.jupiter.api.Assertions.*;
import java.util.HashSet;
import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.BooleanOp;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Geometry contract tests independent of the mesh emitter or its implementation loops. */
class ApplianceGeometryTest {
    private static final List<Direction> FACINGS=List.of(Direction.NORTH,Direction.EAST,Direction.SOUTH,Direction.WEST);
    @BeforeAll static void bootstrap(){SharedConstants.tryDetectVersion();Bootstrap.bootStrap();}
    @Test void realContentAndEntranceStayOutsideAllBodyMembershipAndCollision(){
        for(Direction facing:FACINGS){
            BlockPos root=new BlockPos(15,79,15);
            var occupied=new HashSet<BlockPos>();
            for(BlockPos local:ApplianceGeometry.cells(ApplianceKind.OVEN))occupied.add(ApplianceGeometry.world(root,facing,local));
            assertFalse(occupied.contains(ApplianceGeometry.cavity(root,facing)));
            assertFalse(occupied.contains(ApplianceGeometry.access(root,facing)));
            assertTrue(ApplianceGeometry.shape(ApplianceKind.OVEN,ApplianceGeometry.index(ApplianceKind.OVEN,new BlockPos(0,2,1)),facing).isEmpty());
            assertTrue(ApplianceGeometry.shape(ApplianceKind.OVEN,ApplianceGeometry.index(ApplianceKind.OVEN,new BlockPos(0,2,0)),facing).isEmpty());
        }
    }
    @Test void cavityHasAFullSupportSurfaceForOrdinaryBlockPlacement(){
        for(Direction facing:FACINGS){
            var shelf=ApplianceGeometry.shape(ApplianceKind.OVEN,ApplianceGeometry.index(ApplianceKind.OVEN,new BlockPos(0,1,1)),facing);
            assertFalse(Shapes.joinIsNotEmpty(Shapes.block(),shelf.getFaceShape(Direction.UP),BooleanOp.ONLY_FIRST));
        }
    }
    @Test void ovenMouthAndChamberProvideTwoBlocksOfClearWidthForCake(){
        for(Direction facing:FACINGS){
            var opening=switch(facing){
                case NORTH->Shapes.box(-.5,2,0,1.5,3,2);
                case EAST->Shapes.box(-1,2,-.5,1,3,1.5);
                case SOUTH->Shapes.box(-.5,2,-1,1.5,3,1);
                case WEST->Shapes.box(0,2,-.5,2,3,1.5);
                default->throw new AssertionError(facing);
            };
            for(BlockPos local:ApplianceGeometry.cells(ApplianceKind.OVEN)){
                BlockPos pos=ApplianceGeometry.world(BlockPos.ZERO,facing,local);
                var stone=ApplianceGeometry.shape(ApplianceKind.OVEN,ApplianceGeometry.index(ApplianceKind.OVEN,local),facing)
                        .move(pos.getX(),pos.getY(),pos.getZ());
                assertFalse(Shapes.joinIsNotEmpty(opening,stone,BooleanOp.AND),
                        "The two-block-wide cake chamber/mouth intersects masonry at "+local+" facing "+facing);
            }
        }
    }
    @Test void clippingAndRotationPreserveDimensionsAndUniqueRealCells(){
        for(ApplianceKind kind:ApplianceKind.values())for(Direction facing:FACINGS){
            var cells=ApplianceGeometry.cells(kind);var world=new HashSet<BlockPos>();AABB bounds=null;
            for(BlockPos local:cells){
                int part=ApplianceGeometry.index(kind,local);assertEquals(local,ApplianceGeometry.localCell(kind,part));
                BlockPos pos=ApplianceGeometry.world(BlockPos.ZERO,facing,local);assertTrue(world.add(pos));
                for(AABB b:ApplianceGeometry.shape(kind,part,facing).toAabbs()){
                    assertTrue(b.minX>=0&&b.minY>=0&&b.minZ>=0&&b.maxX<=1&&b.maxY<=1&&b.maxZ<=1,"body collision must be owned by its actual world cell");
                    AABB box=b.move(pos);bounds=bounds==null?box:bounds.minmax(box);
                }
            }
            assertNotNull(bounds);assertEquals(4,bounds.getYsize(),1e-6);
            assertEquals(facing.getAxis()==Direction.Axis.Z?3:kind.depth(),bounds.getXsize(),1e-6);
            assertEquals(facing.getAxis()==Direction.Axis.Z?kind.depth():3,bounds.getZsize(),1e-6);
        }
    }
    @Test void chimneyIsOneBlockAndCapKeepsItsOutletOpen(){
        for(Direction facing:FACINGS){
            assertEquals(new AABB(0,0,0,1,1,1),ApplianceGeometry.chimneyShape("shaft",facing).bounds());
            var cap=ApplianceGeometry.chimneyShape("cap",facing);
            assertFalse(Shapes.joinIsNotEmpty(Shapes.box(.4,.85,.4,.6,1,.6),cap,BooleanOp.AND),"central terminal opening must not be blocked");
            var collar=ApplianceGeometry.chimneyShape("slope",facing).bounds();
            assertTrue(collar.minX>=-.125&&collar.minZ>=-.125&&collar.maxX<=1.125&&collar.maxZ<=1.125);
            assertTrue(collar.minY>=-1&&collar.maxY<=2,"collar must fit its reserved vertical envelope");
        }
    }
}
