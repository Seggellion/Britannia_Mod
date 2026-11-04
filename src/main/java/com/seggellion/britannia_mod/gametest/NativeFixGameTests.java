package com.seggellion.britannia_mod.gametest;

import com.seggellion.britannia_mod.appliance.*;
import com.seggellion.britannia_mod.baking.*;
import com.seggellion.britannia_mod.mill.*;
import com.seggellion.britannia_mod.registry.ItemRegistry;
import com.seggellion.britannia_mod.structure.StructureRegionManager;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder("britannia_native_fixes")
@PrefixGameTestTemplate(false)
public final class NativeFixGameTests {
    static final String TEMPLATE="appliance_empty";
    @GameTest(template=TEMPLATE,timeoutTicks=100,batch="native-fix-menu")
    public static void menuReachFollowsTheClickedMemberAndExpiresWhenTheViewerMoves(GameTestHelper h){
        try(var f=new MillPlacementGameTests.Fixture(h)){
            var e=f.install(Direction.NORTH);var anchor=MillGeometry.cell(e.root,e.facing,11);
            var eye=MillGeometry.world(e.root,e.facing,new Vec3(1,1.65,6));f.owner.setPos(eye.x,eye.y-f.owner.getEyeHeight(),eye.z);
            h.assertTrue(f.owner.canInteractWithBlock(anchor,0)&&!f.owner.canInteractWithBlock(e.root,0),"member reach fixture does not distinguish root");
            MillService.openView(f.owner,e,anchor);h.assertTrue(f.owner.containerMenu instanceof MillMenu,"reachable member could not open view");
            var menu=(MillMenu)f.owner.containerMenu;h.assertTrue(menu.stillValid(f.owner)&&menu.clickMenuButton(f.owner,MillMenu.COARSE)&&e.contents.mode()==MillMode.COARSE,"reachable member lost its mode control");
            f.owner.setPos(eye.x+20,eye.y,eye.z);h.assertTrue(!menu.stillValid(f.owner)&&!menu.clickMenuButton(f.owner,MillMenu.FINE)&&e.contents.mode()==MillMode.COARSE,"out-of-reach screen retained control");
            f.owner.closeContainer();h.succeed();
        }
    }
    @GameTest(template=TEMPLATE,timeoutTicks=100,batch="native-fix-delivery")
    public static void spawnCallbackCannotRedeedTheTransientClaimThenCanceledDeliveryRetriesOnce(GameTestHelper h){
        try(var f=new MillPlacementGameTests.Fixture(h)){
            var e=f.install(Direction.NORTH);e.contents.insert(new ItemStack(Items.WHEAT,10));h.assertTrue(MillService.activate(f.owner,e,e.root),"payment setup");for(int i=0;i<100;i++)e.contents.advanceEligibleTick();var earned=e.contents.output();
            f.owner.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.IRON_AXE));boolean[] called={false},denied={false};
            class Callback {@net.neoforged.bus.api.SubscribeEvent public void spawn(net.neoforged.neoforge.event.entity.EntityJoinLevelEvent event){
                if(!called[0]&&event.getLevel()==f.level&&event.getEntity() instanceof ItemEntity drop&&ItemStack.matches(drop.getItem(),earned)){
                    called[0]=true;denied[0]=MillService.redeedRefusal(f.level,f.owner,e,e.root).orElse("").equals("busy")&&!MillService.redeed(f.owner,e,e.root,f.owner.getMainHandItem().copy(),f.level.getBlockState(e.root));event.setCanceled(true);
                }
            }}var callback=new Callback();NeoForge.EVENT_BUS.register(callback);
            try{h.assertTrue(!MillService.dispense(f.level,e)&&called[0]&&denied[0],"transient output claim allowed redeeding");}finally{NeoForge.EVENT_BUS.unregister(callback);}
            h.assertTrue(MillStructures.get(f.level).byId(e.id)==e&&e.paid&&ItemStack.matches(earned,e.contents.output())&&f.drops().isEmpty(),"canceled delivery lost its installation or paid bag");
            h.assertTrue(MillService.dispense(f.level,e)&&f.drops().stream().filter(s->ItemStack.matches(s,earned)).count()==1,"retry did not deliver exactly one earned bag");
            h.assertTrue(MillService.redeed(f.owner,e,e.root,f.owner.getMainHandItem().copy(),f.level.getBlockState(e.root)),"settled delivery prevented authorized redeeding");
            h.assertTrue(f.drops().stream().noneMatch(s->s.is(Items.WHEAT))&&f.owner.getInventory().countItem(MillRegistry.DEED.get())==1,"earned input was refunded or deed count changed");h.succeed();
        }
    }
    @GameTest(template=TEMPLATE,timeoutTicks=150,skyAccess=true,batch="native-fix-pending")
    public static void pendingValidationRecoversNextTickAndDamagedIdentityNeverIgnites(GameTestHelper h){
        var f=new ApplianceGameTests.Fixture(h);var e=f.install(ApplianceVariant.COBBLESTONE_OVEN,Direction.NORTH);var root=ApplianceService.controller(f.level,e);root.fuel.addTinder();
        ApplianceService.Validation pending=null;for(int i=0;i<80;i++){var result=ApplianceService.validateDetailed(f.level,e);if(!result.valid()){pending=result;break;}}
        h.assertTrue(pending!=null&&pending.reason().contains("budget")&&e.lastValidationReads==0,"validation budget did not report a temporary cause");
        h.runAfterDelay(1,()->{try{
            h.assertTrue(ApplianceService.validateDetailed(f.level,e).valid(),"pending validation did not recover on a later tick");
            var pos=e.cells.keySet().stream().filter(p->!p.equals(e.root)).findFirst().orElseThrow();f.level.setBlock(pos,Blocks.AIR.defaultBlockState(),Block.UPDATE_ALL);
            h.assertTrue(e.dirty,"genuine missing member did not invalidate heat before reconciliation");long fuel=root.fuel.remainingActiveTicks();var flint=new ItemStack(Items.FLINT_AND_STEEL);f.click(f.owner,e.root,flint);
            h.assertTrue(!root.fuel.ignited()&&root.fuel.remainingActiveTicks()==fuel&&flint.getDamageValue()==0,"damaged ignition consumed fuel/tool or claimed validity");
            h.runAfterDelay(3,()->{try{h.assertTrue(f.data().byId(e.id)==null,"confirmed damage left permanent remnants");h.succeed();}finally{f.close();}});
        }catch(RuntimeException failure){f.close();throw failure;}});
    }
    @GameTest(template=TEMPLATE,timeoutTicks=100,batch="native-fix-delivery")
    public static void canceledSpawnWithReentrantTeardownHasOneOutputAndOnlyUnusedInputRefund(GameTestHelper h){reentrantDelivery(h,true);}
    @GameTest(template=TEMPLATE,timeoutTicks=100,batch="native-fix-delivery")
    public static void acceptedSpawnWithReentrantTeardownHasOneOutputAndOnlyUnusedInputRefund(GameTestHelper h){reentrantDelivery(h,false);}
    private static void reentrantDelivery(GameTestHelper h,boolean cancel){
        var f=new MillPlacementGameTests.Fixture(h);var e=f.install(Direction.NORTH);e.contents.insert(new ItemStack(Items.WHEAT,20));h.assertTrue(MillService.activate(f.owner,e,e.root),"reentry payment setup");for(int i=0;i<100;i++)e.contents.advanceEligibleTick();var earned=e.contents.output();boolean[] reentered={false},denied={false};
        class Callback {@net.neoforged.bus.api.SubscribeEvent public void spawn(net.neoforged.neoforge.event.entity.EntityJoinLevelEvent event){
            if(!reentered[0]&&event.getLevel()==f.level&&event.getEntity() instanceof ItemEntity drop&&ItemStack.matches(drop.getItem(),earned)){
                reentered[0]=true;denied[0]=!MillService.dispense(f.level,e);MillService.removed(f.level,e.id);if(cancel)event.setCanceled(true);
            }
        }}var callback=new Callback();NeoForge.EVENT_BUS.register(callback);
        try{h.assertTrue(MillService.dispense(f.level,e)!=cancel&&reentered[0]&&denied[0],"reentrant spawn outcome");}
        finally{NeoForge.EVENT_BUS.unregister(callback);}
        MillService.removed(f.level,e.id);MillService.chunkLoaded(f.level,new net.minecraft.world.level.ChunkPos(e.root));
        h.runAfterDelay(3,()->{try{var drops=f.drops();h.assertTrue(MillStructures.get(f.level).byId(e.id)==null,"reentrant teardown did not settle");
            h.assertTrue(drops.stream().filter(s->s.is(ItemRegistry.FLOUR.get())).mapToInt(ItemStack::getCount).sum()==1&&drops.stream().filter(s->s.is(Items.WHEAT)).mapToInt(ItemStack::getCount).sum()==10&&drops.stream().filter(s->s.is(MillRegistry.DEED.get())).mapToInt(ItemStack::getCount).sum()==1,"reentrant teardown lost or duplicated paid output/unused input/deed");
            h.assertTrue(drops.stream().anyMatch(s->ItemStack.matches(s,earned)),"delivered output components changed");h.succeed();
        }finally{f.close();}});
    }
    @GameTest(template=TEMPLATE,timeoutTicks=180,batch="native-fix-simultaneous")
    public static void twoAuthorizedOperatorsAndPacketBurstsCannotAccelerateTheMill(GameTestHelper h){
        var f=new MillPlacementGameTests.Fixture(h);var e=f.install(Direction.NORTH);
        var guest=ManagedResourceTestPlayers.survival(f.level,"held-second-owner");guest.setGameMode(GameType.ADVENTURE);
        var ops=f.level.getServer().getPlayerList().getOps();ops.add(new net.minecraft.server.players.ServerOpListEntry(f.owner.getGameProfile(),2,false));
        var otherHouse=new com.seggellion.britannia_mod.structure.StructureRecord(guest.getUUID(),f.house.getStructureBox(),f.house.getFullBox(),f.house.getHouseUuid(),"small","MILL_TEST",null,0,f.level.dimension());StructureRegionManager.registerStructure(otherHouse);
        e.contents.insert(new ItemStack(Items.WHEAT,20));
        var first=new HeldMillTestDriver(h,f.owner,e);var second=new HeldMillTestDriver(h,guest,e);
        h.onEachTick(()->{if(first.closed)return;for(int i=0;i<30;i++){first.sequence++;first.send(MillHoldPayload.PULSE);second.sequence++;second.send(MillHoldPayload.PULSE);}});
        h.runAfterDelay(30,()->h.assertTrue(e.contents.job().map(MillContents.Job::elapsed).orElse(100)<=24&&f.drops().isEmpty(),"simultaneous or repeated packets advanced extra ticks"));
        h.runAfterDelay(110,()->{try{first.close();second.close();h.assertTrue(f.drops().size()==1&&e.contents.storedCount()==10&&!e.contents.busy(),"two operators duplicated/lost a batch");h.succeed();}
            finally{first.close();second.close();ops.remove(f.owner.getGameProfile());StructureRegionManager.registerStructure(f.house);f.level.getServer().getPlayerList().remove(guest);f.close();}});
    }
    @GameTest(template=TEMPLATE,timeoutTicks=100,batch="native-fix-menu")
    public static void shortTapOpensViewWithoutWorkAndModeChangesUseCurrentAuthority(GameTestHelper h){
        var f=new MillPlacementGameTests.Fixture(h);var e=f.install(Direction.NORTH);e.contents.insert(new ItemStack(Items.WHEAT,10));
        var driver=new HeldMillTestDriver(h,f.owner,e);
        h.runAfterDelay(2,()->{try{driver.release();h.assertTrue(f.owner.containerMenu instanceof MillMenu&&!e.contents.busy(),"short tap did not open view without work");
            var menu=(MillMenu)f.owner.containerMenu;h.assertTrue(menu.clickMenuButton(f.owner,MillMenu.COARSE)&&e.contents.mode()==MillMode.COARSE,"screen mode did not reach authority");
            h.assertTrue(MillService.selectMode(f.owner,e,MillMode.FINE)&&menu.mode()==MillMode.FINE,"world mode not reflected in screen");
            StructureRegionManager.unregisterStructure(f.house);h.assertTrue(!menu.clickMenuButton(f.owner,MillMenu.COARSE)&&e.contents.mode()==MillMode.FINE,"stale screen retained house rights");
            StructureRegionManager.registerStructure(f.house);f.owner.closeContainer();h.succeed();
        }finally{driver.close();StructureRegionManager.registerStructure(f.house);f.close();}});
    }
    @GameTest(template=TEMPLATE,timeoutTicks=450,batch="native-fix-termination")
    public static void screenHandReachAuthorityAndLeaseChangesTerminateWithoutPayout(GameTestHelper h){termination(h,0);}
    private static void termination(GameTestHelper h,int reason){
        if(reason==10){h.succeed();return;}var f=new MillPlacementGameTests.Fixture(h);var e=f.install(Direction.NORTH);
        var paid=new ItemStack(Items.WHEAT,10);e.contents.insert(paid);var driver=new HeldMillTestDriver(h,f.owner,e);
        h.runAfterDelay(20,()->{h.assertTrue(e.contents.busy(),"termination setup never held");switch(reason){
            case 0->f.owner.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.STICK));
            case 1->f.owner.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(Items.STICK));
            case 2->f.owner.getInventory().selected=(f.owner.getInventory().selected+1)%9;
            case 3->f.owner.setPos(f.root.getX()+20,f.root.getY(),f.root.getZ());
            case 4->StructureRegionManager.unregisterStructure(f.house);
            case 5->{driver.closed=true;} // No release packet: the bounded lease must expire.
            case 6->MillService.openView(f.owner,e);
            case 7->f.level.getServer().getPlayerList().remove(f.owner);
            case 8->f.owner.setHealth(0);
            case 9->{var other=f.level.getServer().getLevel(net.minecraft.world.level.Level.NETHER);other.getChunk(0,0);f.owner.teleportTo(other,0.5,80,0.5,java.util.Set.of(),0,0);}
        }});
        h.runAfterDelay(27,()->{try{h.assertTrue(!e.contents.busy()&&ItemStack.matches(paid,e.contents.firstInput())&&e.contents.output().isEmpty()&&f.drops().isEmpty(),"termination lost/duplicated escrow; reason="+reason);}
            finally{driver.closed=false;driver.close();f.owner.closeContainer();StructureRegionManager.registerStructure(f.house);f.close();}
            h.runAfterDelay(1,()->termination(h,reason+1));});
    }
    @GameTest(template=TEMPLATE,timeoutTicks=300,skyAccess=true,batch="native-fix-structures")
    public static void creativeCannotBreakAnyApplianceOrMillMemberInAnyFacing(GameTestHelper h){
        try(var f=new ApplianceGameTests.Fixture(h)){
            for(var variant:ApplianceVariant.values())for(var facing:Direction.Plane.HORIZONTAL){
                var e=f.install(variant,facing);f.owner.setGameMode(GameType.CREATIVE);
                for(var pos:e.cells.keySet())h.assertTrue(!f.owner.gameMode.destroyBlock(pos)&&ApplianceService.matches(f.level,pos,e.cells.get(pos),e),"creative structural mutation "+pos);
                h.assertTrue(e.status==ApplianceStructures.Status.COMMITTED,"attack damaged journal");
                f.owner.setGameMode(GameType.SURVIVAL);f.click(f.owner,e.root,new ItemStack(Items.IRON_AXE));
                h.assertTrue(f.data().byId(e.id)==null,"protected structure blocked authorized axe removal");
            }
        }
        try(var f=new MillPlacementGameTests.Fixture(h)){
            for(var facing:Direction.Plane.HORIZONTAL){var e=f.install(facing);f.owner.setGameMode(GameType.CREATIVE);
                for(var pos:MillGeometry.cells(e.root,e.facing))h.assertTrue(!f.owner.gameMode.destroyBlock(pos)&&MillService.matchesAll(f.level,e),"creative mill removal");
                // Fixture teardown is a direct world mutation, independent of the protected attack path.
                MillStructures.get(f.level).remove(e);for(var pos:MillGeometry.cells(e.root,e.facing))f.level.setBlock(pos,Blocks.AIR.defaultBlockState(),Block.UPDATE_ALL);
                f.owner.setGameMode(GameType.ADVENTURE);
            }
            var ordinary=f.root.offset(3,0,0);f.level.setBlock(ordinary,Blocks.DIRT.defaultBlockState(),Block.UPDATE_ALL);f.owner.setGameMode(GameType.CREATIVE);
            h.assertTrue(f.owner.gameMode.destroyBlock(ordinary)&&f.level.isEmptyBlock(ordinary),"ordinary terrain became protected");
        }h.succeed();
    }
    @GameTest(template=TEMPLATE,timeoutTicks=200,skyAccess=true,batch="native-fix-ignition")
    public static void intactLoadedFluesIgnoreMissingHouseCacheButStillRejectRealObstructions(GameTestHelper h){
        try(var f=new ApplianceGameTests.Fixture(h)){
            for(var variant:List.of(ApplianceVariant.COBBLESTONE_FIREPLACE,ApplianceVariant.COBBLESTONE_OVEN)){
                var e=f.install(variant,Direction.NORTH);var root=ApplianceService.controller(f.level,e);root.fuel.addTinder();var paid=root.fuel.snapshot();
                h.assertTrue(ApplianceService.validateDetailed(f.level,e).valid(),"new intact flue");
                var restored=ApplianceStructures.load(f.data().save(new CompoundTag(),f.level.registryAccess()),f.level.registryAccess()).byId(e.id);
                StructureRegionManager.unregisterStructure(f.house);
                try{h.assertTrue(ApplianceService.validateDetailed(f.level,restored).valid(),"saved intact flue depends on transient index");}
                finally{StructureRegionManager.registerStructure(f.house);}
                if(variant.kind()==ApplianceKind.OVEN){
                    var cavity=ApplianceCorrectedGeometry.cavity(e.root,e.facing,e.geometryVersion);
                    for(var content:List.of(Blocks.CAKE,Blocks.FLOWER_POT)){
                        f.level.setBlock(cavity,content.defaultBlockState(),Block.UPDATE_ALL);
                        h.assertTrue(ApplianceService.validateDetailed(f.level,e).valid(),"ordinary cavity content was treated as flue");
                        f.level.setBlock(cavity,Blocks.AIR.defaultBlockState(),Block.UPDATE_ALL);
                    }
                }
                var blocked=e.terminal.above(4);f.level.setBlock(blocked,Blocks.STONE.defaultBlockState(),Block.UPDATE_ALL);
                var diagnostic=ApplianceService.validateDetailed(f.level,e);
                h.assertTrue(!diagnostic.valid()&&diagnostic.reason().contains("obstructed")&&blocked.equals(diagnostic.position()),"obstructed flue lacks exact cause");
                h.assertTrue(root.fuel.snapshot().equals(paid),"failed validation consumed fuel");
                f.level.setBlock(blocked,Blocks.AIR.defaultBlockState(),Block.UPDATE_ALL);h.assertTrue(ApplianceService.validateDetailed(f.level,e).valid(),"cleared flue stayed stale");
                f.click(f.owner,e.root,new ItemStack(Items.FLINT_AND_STEEL));h.assertTrue(root.fuel.ignited(),"native server ignition failed");
                f.click(f.owner,e.root,new ItemStack(Items.IRON_AXE));
            }
        }h.succeed();
    }
    @GameTest(template=TEMPLATE,timeoutTicks=180,batch="native-fix-held")
    public static void heldBatchNeedsFullIntervalAndDispensesOnlyOnce(GameTestHelper h){
        var f=new MillPlacementGameTests.Fixture(h);var e=f.install(Direction.NORTH);
        f.owner.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.WHEAT,20));MillService.interact(f.owner,e.root,Vec3.atCenterOf(e.root));
        var driver=new HeldMillTestDriver(h,f.owner,e);boolean[] saw99={false};
        h.onEachTick(()->{if(driver.closed)return;try{
            int elapsed=e.contents.job().map(MillContents.Job::elapsed).orElse(-1);
            if(elapsed==99){saw99[0]=true;h.assertTrue(f.drops().isEmpty()&&e.contents.output().isEmpty(),"early bag at99");}
            if(!f.drops().isEmpty()){
                h.assertTrue(saw99[0]&&f.drops().size()==1&&e.contents.storedCount()==10,"one full interval must pay one batch");
                var bag=f.drops().getFirst();h.assertTrue(BakingState.read(bag).orElseThrow().portions()==20,"bag lost twenty portions");
                for(int i=0;i<20;i++)MillService.dispense(f.level,e);
                h.assertTrue(f.drops().size()==1,"completion reentry duplicated output");driver.close();h.succeed();f.close();
            }
        }catch(Throwable failure){driver.close();f.close();throw failure;}});
    }
    @GameTest(template=TEMPLATE,timeoutTicks=140,batch="native-fix-cancel")
    public static void releaseAndLeaseLossReturnExactComponentsAndCannotResume(GameTestHelper h){
        var f=new MillPlacementGameTests.Fixture(h);var e=f.install(Direction.NORTH);
        var paid=new ItemStack(Items.WHEAT,17);var tag=new CompoundTag();tag.putInt("QualityScore",87);tag.putString("Proof","unchanged escrow");paid.set(DataComponents.CUSTOM_DATA,CustomData.of(tag));
        f.owner.setItemInHand(InteractionHand.MAIN_HAND,paid.copy());MillService.interact(f.owner,e.root,Vec3.atCenterOf(e.root));
        var driver=new HeldMillTestDriver(h,f.owner,e);
        h.runAfterDelay(40,()->{try{
            h.assertTrue(e.contents.busy()&&e.contents.job().orElseThrow().elapsed()>0,"held work never engaged");driver.close();
            h.assertTrue(!e.contents.busy()&&e.contents.output().isEmpty()&&e.contents.input().size()==1&&ItemStack.matches(paid,e.contents.firstInput()),"release lost or substituted components");
            for(int i=0;i<30;i++)MillService.scheduledTick(f.level,e.root);
            h.assertTrue(!e.contents.busy()&&f.drops().isEmpty(),"stale scheduling resumed work");
            var restored=MillStructures.load(MillStructures.get(f.level).save(new CompoundTag(),f.level.registryAccess()),f.level.registryAccess());
            h.assertTrue(!restored.quarantined()&&ItemStack.matches(paid,restored.byId(e.id).contents.firstInput()),"cancel save/load");
            h.succeed();
        }finally{driver.close();f.close();}});
    }
    @GameTest(template=TEMPLATE,timeoutTicks=100,batch="native-fix-delivery")
    public static void canceledOutputSpawnAndBlockedOutletsRetainOnePaidBagInEveryFacing(GameTestHelper h){
        try(var f=new MillPlacementGameTests.Fixture(h)){
            for(var facing:Direction.Plane.HORIZONTAL){
                var e=f.install(facing);e.contents.insert(new ItemStack(Items.WHEAT,10));h.assertTrue(MillService.activate(f.owner,e,e.root),"domain payment setup");
                for(int i=0;i<100;i++)e.contents.advanceEligibleTick();var earned=e.contents.output();
                var outlet=MillGeometry.world(e.root,e.facing,new Vec3(1,.35,-.6));h.assertTrue(!MillGeometry.bounds(e.root,e.facing).contains(outlet),"outlet inside structure");
                var blocker=BlockPos.containing(outlet);f.level.setBlock(blocker,Blocks.STONE.defaultBlockState(),Block.UPDATE_ALL);
                h.assertTrue(!MillService.dispense(f.level,e)&&ItemStack.matches(earned,e.contents.output()),"blocked outlet lost bag");f.level.setBlock(blocker,Blocks.AIR.defaultBlockState(),Block.UPDATE_ALL);
                var veto=new MillPlacementGameTests.DropVeto(f.level,new AABB(e.root).inflate(4));NeoForge.EVENT_BUS.register(veto);
                try{for(int i=0;i<5;i++)h.assertTrue(!MillService.dispense(f.level,e),"cancelled spawn accepted");}
                finally{NeoForge.EVENT_BUS.unregister(veto);}
                var loaded=MillStructures.load(MillStructures.get(f.level).save(new CompoundTag(),f.level.registryAccess()),f.level.registryAccess());
                h.assertTrue(!loaded.quarantined()&&ItemStack.matches(earned,loaded.byId(e.id).contents.output())&&e.contents.storedCount()==0,"pending output persistence or double refund");
                h.assertTrue(MillService.dispense(f.level,e)&&e.contents.empty(),"pending output did not retry");
                for(int i=0;i<20;i++)h.assertTrue(!MillService.dispense(f.level,e),"retry duplicated delivered bag");
                var items=f.level.getEntitiesOfClass(ItemEntity.class,new AABB(f.root).inflate(4));h.assertTrue(items.size()==1&&ItemStack.matches(earned,items.getFirst().getItem()),"exact bag delivery");items.forEach(ItemEntity::discard);
                MillStructures.get(f.level).remove(e);for(var pos:MillGeometry.cells(e.root,e.facing))f.level.setBlock(pos,Blocks.AIR.defaultBlockState(),Block.UPDATE_ALL);
            }
        }h.succeed();
    }
}
