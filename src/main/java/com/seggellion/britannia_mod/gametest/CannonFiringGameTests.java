package com.seggellion.britannia_mod.gametest;

import com.seggellion.britannia_mod.cannon.*;
import com.seggellion.britannia_mod.baking.BakingInventoryPlan;
import com.seggellion.britannia_mod.registry.ItemRegistry;
import java.util.*;
import java.util.function.Consumer;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.*;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.gametest.*;
import static com.seggellion.britannia_mod.gametest.CannonTestWorld.check;

@GameTestHolder("britannia_cannon_c05") @PrefixGameTestTemplate(false)
public final class CannonFiringGameTests {
    static CannonTestWorld fixture(GameTestHelper h){return CannonPlacementGameTests.fixture(h,Direction.NORTH,true);}
    static BlockPos target(CannonTestWorld f){return CannonLoadingGameTests.target(f);}
    static List<CannonballProjectile> balls(CannonTestWorld f){var out=new ArrayList<CannonballProjectile>();for(var a:f.level.getAllEntities())if(a instanceof CannonballProjectile b&&!b.isRemoved()&&b.getOwner()==f.owner)out.add(b);return out;}
    static boolean fire(CannonTestWorld f,CannonStructures.Installation e){f.owner.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.FLINT_AND_STEEL));return CannonFiring.fire(f.owner,e,target(f));}
    static void igniteNative(CannonTestWorld f){var flint=f.owner.getMainHandItem();f.owner.gameMode.useItemOn(f.owner,f.level,flint,InteractionHand.MAIN_HAND,new BlockHitResult(Vec3.atCenterOf(target(f)),Direction.UP,target(f),false));}
    public static final class JoinRule {final Consumer<EntityJoinLevelEvent> action;JoinRule(Consumer<EntityJoinLevelEvent> a){action=a;}@SubscribeEvent public void join(EntityJoinLevelEvent e){if(e.getEntity() instanceof CannonballProjectile)action.accept(e);}}
    static void clean(CannonTestWorld f){for(var b:balls(f))b.discard();}
    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void twoCommittedShotsWithIdenticalSettingsHaveIdenticalTrajectories(GameTestHelper h){try(var f=fixture(h)){
        var e=f.install();List<Vec3> first=new ArrayList<>();UUID previous=null;
        for(int shot=0;shot<2;shot++){
            f.owner.getInventory().clearContent();CannonLoadingGameTests.load(f);check(fire(f,e),"Repeated fresh load could not commit");var b=balls(f).getFirst();
            check(!b.getUUID().equals(previous),"A new load reused a projectile identity");previous=b.getUUID();
            for(int i=0;i<10;i++){check(!b.isRemoved(),"Deterministic fixture resolved too soon");if(shot==0)first.add(b.center());else check(first.get(i).distanceTo(b.center())<1e-12,"Identical shot settings diverged with a different entity/random seed");b.tick();}b.discard();
        }clean(f);
    }h.succeed();}
    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void nativeShotCommitsOnceReturnsExactThreeChargeKegAndDamagesFlint(GameTestHelper h){try(var f=fixture(h)){
        var e=f.install();var paid=CannonLoadingGameTests.load(f);var expected=PowderKegItem.afterOneCharge(paid.getFirst(),f.level.registryAccess()).orElseThrow();
        f.owner.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.FLINT_AND_STEEL));igniteNative(f);igniteNative(f);
        check(e.contents().isEmpty()&&balls(f).size()==1&&f.owner.getMainHandItem().getDamageValue()==1,"One load did not produce exactly one committed shot and one durability cost");
        var inventory=BakingInventoryPlan.snapshot(f.owner);check(inventory.stream().filter(x->ItemStack.matches(expected,x)).count()==1,"Paid keg remainder not returned exactly");
        check(inventory.stream().noneMatch(x->x.is(ItemRegistry.COTTON.get())||x.is(paid.get(2).getItem())),"Shot refunded cotton/ball");
        var b=balls(f).getFirst();check(b.committed()&&b.center().distanceTo(CannonModelSpace.muzzle(f.root,f.facing,0,0))<1e-9,"Projectile not at actual muzzle");b.tick();check(!b.isRemoved()&&b.center().z<f.root.getZ()-2,"Ball collided with its own bore/carriage");clean(f);
    }h.succeed();}
    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void emptyPartialAndStrangerIgnitionPreserveLoadAndTool(GameTestHelper h){try(var f=fixture(h)){
        var e=f.install();check(!fire(f,e),"Empty cannon fired");CannonLoadingGameTests.nativeLoad(f,CannonLoadingGameTests.keg(f.level));var before=e.contents().save(f.level.registryAccess());check(!fire(f,e)&&before.equals(e.contents().save(f.level.registryAccess())),"Partial cannon fired");
        CannonLoadingGameTests.nativeLoad(f,new ItemStack(ItemRegistry.COTTON.get()));CannonLoadingGameTests.nativeLoad(f,CannonLoadingGameTests.ball("iron"));var guest=f.guest("c05-stranger");guest.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.FLINT_AND_STEEL));check(!CannonFiring.fire(guest,e,target(f))&&guest.getMainHandItem().getDamageValue()==0&&balls(f).isEmpty()&&e.contents().stage()==CannonLoad.Stage.LOADED,"Unauthorized ignition mutated state");
    }h.succeed();}
    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void blockedInitialPathPreservesAllInputsAndDurability(GameTestHelper h){try(var f=fixture(h)){
        var e=f.install();CannonLoadingGameTests.load(f);var block=f.root.offset(1,1,-2);f.level.setBlock(block,Blocks.STONE.defaultBlockState(),3);try{check(!fire(f,e)&&e.contents().charges()==4&&e.contents().stage()==CannonLoad.Stage.LOADED&&balls(f).isEmpty()&&f.owner.getMainHandItem().getDamageValue()==0,"Obstructed shot escaped/spent load");}finally{f.level.setBlock(block,Blocks.AIR.defaultBlockState(),3);}
    }h.succeed();}
    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void cancelledSpawnPreservesExactLoadAndInventory(GameTestHelper h){try(var f=fixture(h)){
        var e=f.install();CannonLoadingGameTests.load(f);var before=e.contents().save(f.level.registryAccess());var rule=new JoinRule(x->{if(x.getLevel()==f.level)x.setCanceled(true);});NeoForge.EVENT_BUS.register(rule);
        try{check(!fire(f,e)&&before.equals(e.contents().save(f.level.registryAccess()))&&balls(f).isEmpty()&&f.owner.getMainHandItem().getDamageValue()==0,"Cancelled admission spent load/tool");}finally{NeoForge.EVENT_BUS.unregister(rule);}
    }h.succeed();}
    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void reentrantAdmissionCannotFireTwiceAndInventoryEditCancelsCommit(GameTestHelper h){try(var f=fixture(h)){
        var e=f.install();CannonLoadingGameTests.load(f);int[] count={0};var rule=new JoinRule(x->{if(x.getLevel()==f.level){count[0]++;check(!CannonFiring.fire(f.owner,e,target(f)),"Reentrant fire passed lock");}});NeoForge.EVENT_BUS.register(rule);
        try{check(fire(f,e)&&count[0]==1&&balls(f).size()==1,"Admission race produced multiple balls");}finally{NeoForge.EVENT_BUS.unregister(rule);}clean(f);
        f.owner.getInventory().clearContent();CannonLoadingGameTests.load(f);var before=e.contents().save(f.level.registryAccess());var edit=new JoinRule(x->{if(x.getLevel()==f.level)f.owner.getInventory().setItem(8,new ItemStack(Items.DIRT));});NeoForge.EVENT_BUS.register(edit);
        try{check(!fire(f,e)&&balls(f).isEmpty()&&before.equals(e.contents().save(f.level.registryAccess()))&&f.owner.getInventory().getItem(8).is(Items.DIRT),"Admission callback changed payment snapshot without cancelling shot");}finally{NeoForge.EVENT_BUS.unregister(edit);}
    }h.succeed();}
    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void fullPackRefusesFiringUntilExactKegCanReturn(GameTestHelper h){try(var f=fixture(h)){
        var e=f.install();CannonLoadingGameTests.load(f);for(int i=1;i<36;i++)f.owner.getInventory().setItem(i,new ItemStack(Items.STONE,64));f.owner.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(Items.STONE,64));
        check(!fire(f,e)&&e.contents().charges()==4&&balls(f).isEmpty(),"Full pack lost paid keg or fired");f.owner.getInventory().setItem(9,ItemStack.EMPTY);check(fire(f,e)&&e.contents().isEmpty()&&PowderKegItem.charges(f.owner.getInventory().getItem(9))==3,"Available keg destination did not commit");clean(f);
    }h.succeed();}
    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void finalChargeReturnsOriginalEmptyContainerAndCreativePowderMintsNone(GameTestHelper h){try(var f=fixture(h)){
        var e=f.install();var keg=CannonLoadingGameTests.keg(f.level);var original=keg.get(DataComponents.CUSTOM_DATA).copyTag().getCompound("CannonPowder").getCompound("Container");for(int i=0;i<3;i++)keg=PowderKegItem.afterOneCharge(keg,f.level.registryAccess()).orElseThrow();
        CannonLoadingGameTests.nativeLoad(f,keg);CannonLoadingGameTests.nativeLoad(f,new ItemStack(ItemRegistry.COTTON.get()));CannonLoadingGameTests.nativeLoad(f,CannonLoadingGameTests.ball("iron"));check(fire(f,e),"Last charge could not fire");var expected=ItemStack.parse(f.level.registryAccess(),original).orElseThrow();check(BakingInventoryPlan.snapshot(f.owner).stream().filter(x->ItemStack.matches(expected,x)).count()==1,"Exact original empty keg lost");clean(f);
        f.owner.getInventory().clearContent();f.owner.setGameMode(net.minecraft.world.level.GameType.CREATIVE);CannonLoadingGameTests.load(f);f.owner.getInventory().clearContent();f.owner.setGameMode(net.minecraft.world.level.GameType.ADVENTURE);check(fire(f,e)&&BakingInventoryPlan.snapshot(f.owner).stream().filter(x->!x.isEmpty()).count()==1,"Creative powder minted a refundable keg");clean(f);
    }h.succeed();}
    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void firedLoadAndFlightSnapshotSurviveNormalSerialization(GameTestHelper h){try(var f=fixture(h)){
        var e=f.install();CannonLoadingGameTests.load(f);check(fire(f,e),"Persisted shot refused");var b=balls(f).getFirst();b.tick();var tag=b.saveWithoutId(new CompoundTag());var restored=new CannonballProjectile(CannonRegistry.PROJECTILE.get(),f.level);restored.load(tag);
        check(restored.committed()&&restored.flightTicks()==1&&restored.center().distanceTo(b.center())<1e-9&&restored.getDeltaMovement().distanceTo(b.getDeltaMovement())<1e-9,"Flight snapshot changed");
        var saved=CannonStructures.get(f.level).save(new CompoundTag(),f.level.registryAccess());var row=CannonStructures.load(saved,f.level.registryAccess()).byId(e.id);check(row.contents().isEmpty()&&row.epoch()==e.epoch(),"Post-shot journal recreated a load");
        tag.putInt("FlightTicks",-1);restored.load(tag);restored.tick();check(restored.isRemoved(),"Invalid flight state resumed");clean(f);
    }h.succeed();}
    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void highSpeedThinWallImpactIsNearestAndDoesNotBreakBlocks(GameTestHelper h){try(var f=fixture(h)){
        var e=f.install();CannonLoadingGameTests.load(f);check(fire(f,e),"Wall test shot refused");var b=balls(f).getFirst();var p=BlockPos.containing(b.center().add(0,0,-2));f.level.setBlock(p,Blocks.GLASS_PANE.defaultBlockState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.WEST,true).setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.EAST,true),3);f.level.setBlock(p.north(),Blocks.STONE.defaultBlockState(),3);
        try{b.tick();check(b.isRemoved()&&b.resolution().kind()==CannonFlightTrace.Kind.BLOCK&&p.equals(b.resolution().block())&&b.center().z>p.getZ()&&f.level.getBlockState(p).is(Blocks.GLASS_PANE),"High-speed nearest pane tunnelling or destruction");}finally{f.level.setBlock(p,Blocks.AIR.defaultBlockState(),3);f.level.setBlock(p.north(),Blocks.AIR.defaultBlockState(),3);clean(f);}
    }h.succeed();}
    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void treeVegetationAndWaterResolveWithoutHarvestingOrDrops(GameTestHelper h){try(var f=fixture(h)){
        var e=f.install();var from=Vec3.atLowerCornerOf(f.root).add(5.5,2.4,-3.5);var p=BlockPos.containing(from.add(0,0,-2));
        try{for(var state:List.of(Blocks.OAK_LOG.defaultBlockState(),Blocks.OAK_LEAVES.defaultBlockState(),Blocks.SHORT_GRASS.defaultBlockState(),Blocks.WATER.defaultBlockState())){
            f.level.setBlock(p,state,3);var hit=CannonFlightTrace.trace(f.level,null,from,from.add(0,0,-3),x->false);var kind=state.is(Blocks.WATER)?CannonFlightTrace.Kind.WATER:state.is(Blocks.SHORT_GRASS)?CannonFlightTrace.Kind.VEGETATION:CannonFlightTrace.Kind.TREE;
            check(hit.kind()==kind&&p.equals(hit.block())&&f.level.getBlockState(p).equals(state),"Tree/vegetation/fluid detection changed target: "+state+" -> "+hit);
        }}finally{f.level.setBlock(p,Blocks.AIR.defaultBlockState(),3);}
        CannonLoadingGameTests.load(f);check(fire(f,e),"Water lifecycle shot refused");var b=balls(f).getFirst();var water=BlockPos.containing(b.center().add(0,0,-2));f.level.setBlock(water,Blocks.WATER.defaultBlockState(),18);
        try{b.tick();check(b.isRemoved()&&b.resolution().kind()==CannonFlightTrace.Kind.WATER&&f.level.getBlockState(water).is(Blocks.WATER)&&e.contents().isEmpty(),"Water impact did not resolve the committed projectile safely");}finally{f.level.setBlock(water,Blocks.AIR.defaultBlockState(),3);clean(f);}
    }h.succeed();}
    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void unloadedChunkAndWorldHeightStopBeforeReadingOrMoving(GameTestHelper h){try(var f=fixture(h)){
        var e=f.install();var from=new Vec3(9_000_015.8,100,9_000_008);check(f.level.getChunkSource().getChunkNow(((int)from.x+3)>>4,((int)from.z)>>4)==null,"Boundary fixture unexpectedly loaded");
        var hit=CannonFlightTrace.trace(f.level,null,from,from.add(3,0,0),x->false);check(hit.kind()==CannonFlightTrace.Kind.UNLOADED&&f.level.getChunkSource().getChunkNow(((int)from.x+3)>>4,((int)from.z)>>4)==null,"Flight forced unloaded terrain");
        hit=CannonFlightTrace.trace(f.level,null,new Vec3(f.root.getX(),f.level.getMaxBuildHeight()-.2,f.root.getZ()),new Vec3(f.root.getX(),f.level.getMaxBuildHeight()+1,f.root.getZ()),x->false);check(hit.kind()==CannonFlightTrace.Kind.BOUNDARY,"Build height not enforced");
        var edge=new Vec3(f.level.getWorldBorder().getMaxX()-.2,100,0);check(CannonFlightTrace.trace(f.level,null,edge,edge.add(1,0,0),x->false).kind()==CannonFlightTrace.Kind.BOUNDARY,"World border not enforced before chunk access");
    }h.succeed();}
    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void flightLifetimeAndAccumulatedRangeResolveWithoutDrops(GameTestHelper h){try(var f=fixture(h)){
        var e=f.install();var b=new CannonballProjectile(CannonRegistry.PROJECTILE.get(),f.level);b.initialize(f.owner,e,new CannonBallistics.Parameters(3,.05,.99,20,512));b.commit();
        for(int i=0;i<20;i++){b.setDeltaMovement(Vec3.ZERO);b.tick();check(!b.isRemoved(),"Flight expired before its configured active lifetime");}b.tick();check(b.isRemoved()&&b.resolution().kind()==CannonFlightTrace.Kind.LIMIT,"Flight did not expire at its configured lifetime");
        b=new CannonballProjectile(CannonRegistry.PROJECTILE.get(),f.level);b.initialize(f.owner,e,CannonBallistics.DEFAULTS);b.commit();
        for(int i=0;i<100&&!b.isRemoved();i++){b.setPos(f.root.getX()+5.5,102,f.root.getZ()-3.5);b.setDeltaMovement(new Vec3(3,0,0));b.tick();}
        check(b.isRemoved()&&b.resolution().kind()==CannonFlightTrace.Kind.LIMIT&&Math.abs(b.travelled()-256)<1e-9,"Accumulated range did not resolve exactly at its cap");
    }h.succeed();}
    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void livingImpactStopsWithoutDamageAndCannotTunnel(GameTestHelper h){
        var f=fixture(h);var e=f.install();CannonLoadingGameTests.load(f);var mob=new ArmorStand(f.level,f.root.getX()+1,101,f.root.getZ()-2);mob.setNoGravity(true);mob.noPhysics=true;float health=mob.getHealth();var chunk=new net.minecraft.world.level.ChunkPos(mob.blockPosition());f.level.setChunkForced(chunk.x,chunk.z,true);check(f.level.addFreshEntity(mob),"Living actor fixture admission");
        h.runAfterDelay(40,()->{try{check(f.level.getEntities((net.minecraft.world.entity.Entity)null,new AABB(f.root).inflate(8),x->x==mob).contains(mob),"Living actor not active in fixture");
            check(!fire(f,e)&&e.contents().charges()==4,"Living muzzle obstruction spent a shot");mob.teleportTo(f.root.getX()+1,101,f.root.getZ()-5);check(fire(f,e),"Open muzzle refused");var b=balls(f).getFirst();for(int i=0;i<5&&!b.isRemoved();i++)b.tick();check(b.isRemoved()&&b.resolution().kind()==CannonFlightTrace.Kind.ENTITY&&b.resolution().entity()==mob&&mob.getHealth()==health,"Living impact tunnelled or invented damage");h.succeed();
        }finally{clean(f);mob.discard();f.level.setChunkForced(chunk.x,chunk.z,false);f.close();}});
    }
}
