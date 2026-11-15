package com.seggellion.britannia_mod.gametest;

import com.seggellion.britannia_mod.cannon.*;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.*;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.gametest.*;
import static com.seggellion.britannia_mod.gametest.CannonTestWorld.check;

@GameTestHolder("britannia_cannon_c01_r1") @PrefixGameTestTemplate(false)
public final class CannonRevisionGameTests {
    /** Initial visual/test pose only; excluded QA code does not broaden the production state API. */
    static void fixturePose(net.minecraft.server.level.ServerLevel level,CannonStructures.Installation e,CannonAim pose){
        try{var aim=CannonStructures.Installation.class.getDeclaredField("aim");aim.setAccessible(true);aim.set(e,pose);var epoch=CannonStructures.Installation.class.getDeclaredField("epoch");epoch.setAccessible(true);epoch.setLong(e,epoch.getLong(e)+1);CannonStructures.get(level).setDirty();CannonActions.synchronize(level,e,true);}
        catch(ReflectiveOperationException failure){throw new IllegalStateException("C01-R1 fixture pose setup failed",failure);}
    }
    static String aimFailure(CannonTestWorld f,CannonStructures.Installation e,CannonAim expected){
        var target=CannonLoadingGameTests.target(f);var reservation=CannonGeometry.reservation(f.root,e.facing);
        var sweep=CannonPoseCollision.swept(e.facing,e.aim(),expected);var hits=new ArrayList<String>();int outside=0;
        for(var b:sweep){var world=b.move(f.root.getX(),f.root.getY(),f.root.getZ());if(world.minX<reservation.minX-1e-8||world.minY<reservation.minY-1e-8||world.minZ<reservation.minZ-1e-8||world.maxX>reservation.maxX+1e-8||world.maxY>reservation.maxY+1e-8||world.maxZ>reservation.maxZ+1e-8)outside++;for(var actor:f.level.getEntities((net.minecraft.world.entity.Entity)null,reservation,a->!a.isSpectator()&&!a.isRemoved()))if(actor.getBoundingBox().intersects(world))hits.add(actor.getName().getString()+"@"+actor.position());}
        long last;try{var field=CannonStructures.Installation.class.getDeclaredField("lastAimTick");field.setAccessible(true);last=field.getLong(e);}catch(ReflectiveOperationException failure){throw new IllegalStateException(failure);}
        return "status="+e.status+" operate="+CannonService.canOperate(f.level,f.owner,e,target)+" loaded="+CannonService.loaded(f.level,e)+" matches="+CannonService.matchesAll(f.level,e)+" support="+CannonService.supportValid(f.level,e)+" authority="+CannonAuthorization.envelope(f.level,f.owner,e)+" reach="+f.owner.canInteractWithBlock(target,0)+" tick="+f.level.getGameTime()+" last="+last+" outside="+outside+" actorHits="+hits;
    }
    static void route(GameTestHelper h,Direction facing){
        var f=CannonPlacementGameTests.fixture(h,facing,true);var forced=new ArrayList<ChunkPos>();
        // Embedded players do not retain native-client chunk tickets across ticks. Keep only this
        // disposable fixture resident during the real sustained aim route, then release our tickets.
        for(int x=-1;x<=1;x++)for(int z=-1;z<=1;z++){var cp=new ChunkPos((f.root.getX()>>4)+x,(f.root.getZ()>>4)+z);if(!f.level.getForcedChunks().contains(cp.toLong())){f.level.setChunkForced(cp.x,cp.z,true);forced.add(cp);}}
        Runnable close=()->{try{f.close();}finally{for(var cp:forced)f.level.setChunkForced(cp.x,cp.z,false);}};
        var e=f.install();f.owner.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
        var deltas=new ArrayList<int[]>();for(int i=0;i<8;i++)deltas.add(new int[]{-1,0});for(int i=0;i<30;i++)deltas.add(new int[]{0,1});for(int i=0;i<16;i++)deltas.add(new int[]{1,0});for(int i=0;i<30;i++)deltas.add(new int[]{0,-1});for(int i=0;i<8;i++)deltas.add(new int[]{-1,0});int[] index={0};
        var sequence=h.startSequence();for(var d:deltas)sequence.thenExecuteAfter(1,()->{
            try{f.stand(f.owner);f.owner.setDeltaMovement(Vec3.ZERO);index[0]++;var expected=e.aim().step(d[0],d[1]);if(!CannonActions.aim(f.owner,e,CannonLoadingGameTests.target(f),d[0],d[1]))check(false,"Revised authorized one-degree aim refused "+facing+" "+expected+" "+aimFailure(f,e,expected));check(e.aim().equals(expected)&&CannonService.matchesAll(f.level,e),"Aim/member synchronization changed");
                var box=CannonGeometry.reservation(BlockPos.ZERO,facing);for(var part:CannonPoseCollision.boxes(facing,e.aim()))check(part.minY>=0&&part.maxY<=box.maxY&&part.minX>=box.minX&&part.maxX<=box.maxX&&part.minZ>=box.minZ&&part.maxZ<=box.maxZ,"Pose escaped existing clearance");
            }catch(Throwable failure){close.run();throw failure;}
        });sequence.thenExecute(()->{try{check(index[0]==92&&e.aim().equals(CannonAim.NEUTRAL),"Approved aim perimeter incomplete");}finally{close.run();}}).thenSucceed();
    }
    @GameTest(template="appliance_empty",timeoutTicks=600)public static void northFullApprovedAimPerimeterPreservesSupportAndSync(GameTestHelper h){route(h,Direction.NORTH);}
    @GameTest(template="appliance_empty",timeoutTicks=600)public static void eastFullApprovedAimPerimeterPreservesSupportAndSync(GameTestHelper h){route(h,Direction.EAST);}
    @GameTest(template="appliance_empty",timeoutTicks=600)public static void southFullApprovedAimPerimeterPreservesSupportAndSync(GameTestHelper h){route(h,Direction.SOUTH);}
    @GameTest(template="appliance_empty",timeoutTicks=600)public static void westFullApprovedAimPerimeterPreservesSupportAndSync(GameTestHelper h){route(h,Direction.WEST);}
    @GameTest(template="appliance_empty",timeoutTicks=200)
    public static void actualPaidShotsAtBothElevationsAndCombinedExtremesEmergeFromLoweredMuzzle(GameTestHelper h){
        for(var facing:Direction.Plane.HORIZONTAL)try(var f=CannonPlacementGameTests.fixture(h,facing,true)){
            var e=f.install();for(var aim:new CannonAim[]{CannonAim.NEUTRAL,new CannonAim(0,30),new CannonAim(-8,30),new CannonAim(8,30)}){
                fixturePose(f.level,e,aim);f.owner.getInventory().clearContent();CannonLoadingGameTests.load(f);check(CannonFiringGameTests.fire(f,e),"Revised shot failed "+facing+" "+aim);
                var b=CannonFiringGameTests.balls(f).getFirst();var muzzle=CannonModelSpace.muzzle(f.root,facing,aim.yaw(),aim.pitch());var velocity=b.getDeltaMovement();check(b.center().distanceTo(muzzle)<1e-9&&Math.abs(muzzle.y-f.root.getY()-(20+28.8*Math.sin(Math.toRadians(aim.pitch())))/16)<1e-9,"Shot used old barrel height");
                check(velocity.normalize().distanceTo(CannonModelSpace.forward(facing,aim.yaw(),aim.pitch()))<1e-9,"Shot axis differs from visible barrel");b.tick();check(!b.isRemoved()&&b.center().distanceTo(muzzle.add(velocity))<1e-9,"Projectile hit its own carriage or moved from wrong origin");b.discard();
            }
        }h.succeed();
    }
    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void lowObstacleBlocksNewMuzzlePathThatOldHighSocketWouldMiss(GameTestHelper h){try(var f=CannonPlacementGameTests.fixture(h,Direction.NORTH,true)){
        var e=f.install();CannonLoadingGameTests.load(f);var before=e.contents().save(f.level.registryAccess());var pos=f.root.offset(1,1,-2);f.level.setBlock(pos,Blocks.STONE_SLAB.defaultBlockState(),3);
        try{var actual=CannonModelSpace.muzzle(f.root,Direction.NORTH,0,0);var old=actual.add(0,6.0/16,-.5);check(CannonFlightTrace.trace(f.level,null,old,old.add(0,0,-2.5),x->false).clear(),"Discriminating old-height path fixture is obstructed");check(!CannonFiringGameTests.fire(f,e)&&before.equals(e.contents().save(f.level.registryAccess()))&&f.owner.getMainHandItem().getDamageValue()==0&&CannonFiringGameTests.balls(f).isEmpty(),"Lowered muzzle ignored low slab or spent refused load");}
        finally{f.level.setBlock(pos,Blocks.AIR.defaultBlockState(),3);}
    }h.succeed();}
}
