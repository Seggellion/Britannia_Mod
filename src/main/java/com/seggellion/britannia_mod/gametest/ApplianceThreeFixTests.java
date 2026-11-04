package com.seggellion.britannia_mod.gametest;

import com.seggellion.britannia_mod.appliance.*;
import com.seggellion.britannia_mod.baking.*;
import com.seggellion.britannia_mod.registry.*;
import com.seggellion.britannia_mod.grabbyhands.*;
import com.seggellion.britannia_mod.grabbyhands.blockentity.GrabbyPlacedItemBlockEntity;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.gametest.framework.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.*;
import net.minecraft.world.phys.*;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder("britannia_appliance_three_fixes") @PrefixGameTestTemplate(false)
public final class ApplianceThreeFixTests {
    static ItemStack loaf(int heat){var s=new ItemStack(ItemRegistry.STAGED_LOAF.get());new BakingState(BakingState.Kind.LOAF,Grain.RYE,1,0,heat).write(s);return s;}
    static BlockHitResult mouth(ApplianceGameTests.Fixture f,ServerPlayer p,ApplianceStructures.Installation e) {
        var access=ApplianceCorrectedGeometry.access(e.root,e.facing,e.geometryVersion);f.stand(p,e.facing,1);
        p.lookAt(EntityAnchorArgument.Anchor.EYES,new Vec3(access.getX()+.5,access.getY()-.01,access.getZ()+.5));p.setOldPosAndRot();
        return (BlockHitResult)p.pick(p.blockInteractionRange(),1,false);
    }
    static void click(ApplianceGameTests.Fixture f,ApplianceStructures.Installation e){var hit=mouth(f,f.owner,e);f.owner.gameMode.useItemOn(f.owner,f.level,f.owner.getMainHandItem(),InteractionHand.MAIN_HAND,hit);}
    static void clear(ApplianceGameTests.Fixture f,ApplianceStructures.Installation e){f.data().remove(e);ApplianceRecovery.get(f.level).forget(e.id);for(var row:e.cells.entrySet())ApplianceRoofAdapter.restore(f.level,row.getKey(),row.getValue().original(),row.getValue().roofData());}
    static int count(ServerPlayer p,net.minecraft.world.item.Item item){return BakingInventoryPlan.snapshot(p).stream().filter(s->s.is(item)).mapToInt(ItemStack::getCount).sum();}
    @GameTest(template="appliance_empty",skyAccess=true,timeoutTicks=200)
    public static void entranceAndCavitySupportAllMaterialsFacingsLitStatesAndEightBreadStages(GameTestHelper h) {
        try(var f=new ApplianceGameTests.Fixture(h)){
            for(var v:List.of(ApplianceVariant.COBBLESTONE_OVEN,ApplianceVariant.SANDSTONE_OVEN))for(var facing:Direction.Plane.HORIZONTAL){
                var e=f.install(v,facing);var root=ApplianceService.controller(f.level,e);var cavity=ApplianceCorrectedGeometry.cavity(e.root,facing,e.geometryVersion);
                for(boolean lit:List.of(false,true)){
                    if(lit){root.fuel.addTinder();root.fuel.ignite();ApplianceService.validateWithBudget(f.level,e);}else root.fuel.extinguish();ApplianceService.refresh(f.level,e,lit);var structure=f.level.getBlockState(e.root);
                    for(int stage=0;stage<8;stage++) {
                        f.owner.getInventory().clearContent();var paid=loaf(stage*600);f.owner.setItemInHand(InteractionHand.MAIN_HAND,paid);click(f,e);
                        h.assertTrue(f.level.getBlockEntity(cavity) instanceof BakingContentBlockEntity,"entrance click did not insert "+v+"/"+facing+"/"+stage);
                        var food=(BakingContentBlockEntity)f.level.getBlockEntity(cavity);h.assertTrue(food.getBlockState().getValue(BakingContentBlock.FACING)==facing&&f.level.getBlockState(e.root).equals(structure),"insertion rotated oven/content");
                        f.owner.setItemInHand(InteractionHand.MAIN_HAND,loaf(0));click(f,e);h.assertTrue(f.owner.getMainHandItem().getCount()==1&&ItemStack.matches(food.payload(),paid),"occupied entrance consumed food");
                        var saved=food.saveWithoutMetadata(f.level.registryAccess());food.loadWithComponents(saved,f.level.registryAccess());food.onLoad();
                        f.owner.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);click(f,e);
                        h.assertTrue(ItemStack.matches(paid,f.owner.getMainHandItem())&&f.level.isEmptyBlock(cavity)&&f.level.getBlockState(e.root).equals(structure),"mouth extraction/reset/rotation "+stage);
                        h.assertTrue(!BakingOvenService.extract(f.owner,food,mouth(f,f.owner,e)),"stale extraction duplicated");
                    }
                }
                clear(f,e);
            }
        }h.succeed();
    }
    @GameTest(template="appliance_empty",skyAccess=true,timeoutTicks=100)
    public static void oldGenericEntrancePayloadRecoversOpaquelyWithoutCreativeOrShift(GameTestHelper h) {
        try(var f=new ApplianceGameTests.Fixture(h)){
            var e=f.install(ApplianceVariant.SANDSTONE_OVEN,Direction.WEST);var pos=ApplianceCorrectedGeometry.access(e.root,e.facing,e.geometryVersion);
            var paid=loaf(4072);paid.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,net.minecraft.network.chat.Component.literal("Original trapped loaf"));
            f.level.setBlock(pos,GrabbyRegistry.PLACED_ITEM.get().defaultBlockState(),Block.UPDATE_ALL);
            var host=(GrabbyPlacedItemBlockEntity)f.level.getBlockEntity(pos);host.setGrabbyState(GrabbyInstanceState.playerPlaced(f.owner.getUUID(),f.level.getGameTime()));host.setGrabbyPayload(paid);
            var saved=host.saveWithoutMetadata(f.level.registryAccess());host.loadWithComponents(saved,f.level.registryAccess());
            f.owner.getInventory().clearContent();f.owner.setGameMode(GameType.ADVENTURE);click(f,e);
            h.assertTrue(ItemStack.matches(paid,f.owner.getMainHandItem())&&f.level.isEmptyBlock(pos),"legacy payload changed or ordinary owner refused");
            f.owner.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);click(f,e);h.assertTrue(count(f.owner,ItemRegistry.STAGED_LOAF.get())==0,"host paid twice");
        }h.succeed();
    }
    @GameTest(template="appliance_empty",skyAccess=true,timeoutTicks=100)
    public static void barleyTwoOutputsRefuseFullDestinationsThenPreserveContainerAndProgress(GameTestHelper h) {
        try(var f=new ApplianceGameTests.Fixture(h)){
            var e=f.install(ApplianceVariant.COBBLESTONE_OVEN,Direction.EAST);var cavity=ApplianceCorrectedGeometry.cavity(e.root,e.facing,e.geometryVersion);
            for(int heat:new int[]{0,713,1200}){
                f.owner.getInventory().clearContent();var paid=new ItemStack(ItemRegistry.SOAKING_BARLEY_BOWL.get());new BakingState(BakingState.Kind.BARLEY_BOWL,Grain.BARLEY,1,6000,heat).write(paid);
                // A previously paid saved bowl isolates recovery from the separate real resting-loop gate.
                f.level.setBlock(cavity,BakingRegistry.CONTENT.get().defaultBlockState().setValue(BakingContentBlock.FACING,e.facing),Block.UPDATE_ALL);
                var food=(BakingContentBlockEntity)f.level.getBlockEntity(cavity);h.assertTrue(food.initialize(e.id,f.owner.getUUID(),paid),"paid saved barley fixture");
                if(heat==1200){for(int i=0;i<36;i++)f.owner.getInventory().setItem(i,new ItemStack(Items.COBBLESTONE,64));f.owner.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(Items.COBBLESTONE,64));f.owner.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);click(f,e);h.assertTrue(food.hasPaidPayload()&&ItemStack.matches(food.payload(),paid),"blocked two-output extraction lost source");}
                f.owner.getInventory().clearContent();click(f,e);
                if(heat<1200)h.assertTrue(ItemStack.matches(paid,f.owner.getMainHandItem()),"barley grain/rest/heat changed");else h.assertTrue(count(f.owner,ItemRegistry.MALTED_BARLEY.get())==1&&count(f.owner,ItemRegistry.EMPTY_BOWL.get())==1,"malt/container output differs");
            }
        }h.succeed();
    }
    @GameTest(template="appliance_empty",skyAccess=true,timeoutTicks=100)
    public static void adminOfAnotherCreatorRecoversMissingControllerAndForeignInventorySurvives(GameTestHelper h) {
        try(var f=new ApplianceGameTests.Fixture(h)){
            var e=f.install(ApplianceVariant.SANDSTONE_OVEN,Direction.NORTH);var root=ApplianceService.controller(f.level,e);for(int i=0;i<4;i++)root.fuel.addTinder();root.synchronize();
            var admin=f.stranger();var ops=f.level.getServer().getPlayerList().getOps();ops.add(new net.minecraft.server.players.ServerOpListEntry(admin.getGameProfile(),2,false));
            try {
                h.assertTrue(ApplianceService.canOperate(f.level,admin,e),"actual other admin cannot operate");
                var member=e.cells.keySet().stream().filter(p->!p.equals(e.root)).findFirst().orElseThrow();
                f.level.setBlock(e.root,Blocks.AIR.defaultBlockState(),Block.UPDATE_ALL);f.level.setBlock(member,Blocks.CHEST.defaultBlockState(),Block.UPDATE_ALL);((net.minecraft.world.Container)f.level.getBlockEntity(member)).setItem(0,new ItemStack(Items.DIAMOND,3));
                h.assertTrue(ApplianceService.redeedRefusal(f.level,admin,e).isEmpty(),"missing controller blocks admin confirmation");
                var survivor=e.cells.keySet().stream().filter(p->!p.equals(e.root)&&!p.equals(member)).min(java.util.Comparator.comparingInt(p->p.distManhattan(e.root))).orElseThrow();f.click(admin,survivor,new ItemStack(Items.IRON_AXE));
                h.assertTrue(f.data().byId(e.id)==null&&count(admin,ApplianceRegistry.DEEDS.get(e.variant).get())==1&&count(admin,ApplianceRegistry.TINDER.get())==4,"recorded entitlement lost");
                h.assertTrue(((net.minecraft.world.Container)f.level.getBlockEntity(member)).getItem(0).getCount()==3,"foreign inventory overwritten");
                h.assertTrue(!ApplianceService.redeed(f.level,admin,e),"stale admin recovery paid twice");
            }finally{ops.remove(admin.getGameProfile());}
        }h.succeed();
    }
    @GameTest(template="appliance_empty",skyAccess=true,timeoutTicks=100)
    public static void confirmedDamageAutomaticallyRestoresWholeInstallationOnce(GameTestHelper h) {
        var f=new ApplianceGameTests.Fixture(h);var e=f.install(ApplianceVariant.COBBLESTONE_FIREPLACE,Direction.SOUTH);var root=ApplianceService.controller(f.level,e);root.fuel.addTinder();root.fuel.addTinder();root.synchronize();
        var missing=e.cells.keySet().stream().filter(p->!p.equals(e.root)).findFirst().orElseThrow();f.level.setBlock(missing,Blocks.AIR.defaultBlockState(),Block.UPDATE_ALL);
        h.runAfterDelay(4,()->{try{h.assertTrue(f.data().byId(e.id)==null,"actual damage left permanent partial structure");for(var row:e.cells.entrySet())h.assertTrue(f.level.getBlockState(row.getKey()).equals(row.getValue().original()),"owned remnant not restored");h.assertTrue(count(f.owner,ApplianceRegistry.DEEDS.get(e.variant).get())==1&&count(f.owner,ApplianceRegistry.TINDER.get())==2,"automatic entitlement differs");ApplianceRecovery.schedule(f.level,e.id);ApplianceRecovery.get(f.level).tick(f.level);h.assertTrue(count(f.owner,ApplianceRegistry.DEEDS.get(e.variant).get())==1,"automatic duplicate");h.succeed();}finally{f.close();}});
    }
    @GameTest(template="appliance_empty",skyAccess=true,timeoutTicks=100)
    public static void canceledReentrantRecoveryDropAndSaveLoadKeepOneClaim(GameTestHelper h) {
        try(var f=new ApplianceGameTests.Fixture(h)){
            var e=f.install(ApplianceVariant.COBBLESTONE_FIREPLACE,Direction.NORTH);var admin=f.stranger();var ops=f.level.getServer().getPlayerList().getOps();ops.add(new net.minecraft.server.players.ServerOpListEntry(admin.getGameProfile(),2,false));for(int i=0;i<36;i++)admin.getInventory().setItem(i,new ItemStack(Items.COBBLESTONE,64));admin.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(Items.COBBLESTONE,64));
            var recovery=ApplianceRecovery.get(f.level);
            class Veto {int calls;@SubscribeEvent public void spawn(EntityJoinLevelEvent event){if(event.getLevel()==f.level&&event.getEntity() instanceof net.minecraft.world.entity.item.ItemEntity){calls++;h.assertTrue(!recovery.begin(f.level,e,admin),"reentrant recovery accepted");event.setCanceled(true);}}}
            var veto=new Veto();NeoForge.EVENT_BUS.register(veto);
            try{h.assertTrue(recovery.begin(f.level,e,admin),"start recovery");h.assertTrue(veto.calls==1&&recovery.owedCount()>=1&&f.data().byId(e.id)!=null,"denied drop lost obligation");var saved=recovery.save(new net.minecraft.nbt.CompoundTag(),f.level.registryAccess());var loaded=ApplianceRecovery.load(saved,f.level.registryAccess());h.assertTrue(loaded.owedCount()==recovery.owedCount()&&loaded.pendingCount()==recovery.pendingCount(),"pending obligation lost on reload");}
            finally{NeoForge.EVENT_BUS.unregister(veto);ops.remove(admin.getGameProfile());}
        }h.succeed();
    }
    @GameTest(template="appliance_empty",skyAccess=true,timeoutTicks=100)
    public static void contentRemovalAndPendingValidationNeverCountAsStructuralDamage(GameTestHelper h) {
        var f=new ApplianceGameTests.Fixture(h);var e=f.install(ApplianceVariant.SANDSTONE_OVEN,Direction.NORTH);e.dirty=true;
        f.owner.getInventory().clearContent();f.owner.setItemInHand(InteractionHand.MAIN_HAND,loaf(37));click(f,e);f.owner.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);click(f,e);ApplianceRecovery.schedule(f.level,e.id);
        h.runAfterDelay(4,()->{try{h.assertTrue(f.data().byId(e.id)==e&&e.status==ApplianceStructures.Status.COMMITTED,"content/dirty triggered teardown");h.succeed();}finally{f.close();}});
    }
    @GameTest(template="appliance_empty",skyAccess=true,timeoutTicks=100)
    public static void oldDamagedJournalWithoutReceiptsNeverInventsDeedOrFuel(GameTestHelper h) {
        try(var f=new ApplianceGameTests.Fixture(h)) {
            var e=f.install(ApplianceVariant.COBBLESTONE_FIREPLACE,Direction.NORTH);
            f.level.setBlock(e.root,Blocks.AIR.defaultBlockState(),Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE);e.status=ApplianceStructures.Status.DAMAGED;ApplianceRecovery.get(f.level).forget(e.id);
            var admin=f.stranger();var ops=f.level.getServer().getPlayerList().getOps();ops.add(new net.minecraft.server.players.ServerOpListEntry(admin.getGameProfile(),2,false));
            try {h.assertTrue(ApplianceRecovery.get(f.level).begin(f.level,e,admin),"Known journal recovery refused");h.assertTrue(f.data().byId(e.id)==null&&count(admin,ApplianceRegistry.DEEDS.get(e.variant).get())==0&&count(admin,ApplianceRegistry.TINDER.get())==0,"Missing authority invented refund");}finally{ops.remove(admin.getGameProfile());}
        }h.succeed();
    }
    @GameTest(template="appliance_empty",skyAccess=true,timeoutTicks=100)
    public static void twoAuthorizedNativeMouthUsesRaceForExactlyOnePaidPayload(GameTestHelper h) {
        try(var f=new ApplianceGameTests.Fixture(h)) {
            var e=f.install(ApplianceVariant.SANDSTONE_OVEN,Direction.NORTH);f.owner.getInventory().clearContent();var paid=loaf(4072);f.owner.setItemInHand(InteractionHand.MAIN_HAND,paid);click(f,e);
            var admin=f.stranger();var ops=f.level.getServer().getPlayerList().getOps();ops.add(new net.minecraft.server.players.ServerOpListEntry(admin.getGameProfile(),2,false));
            try {f.owner.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);var a=mouth(f,f.owner,e);var b=mouth(f,admin,e);f.owner.gameMode.useItemOn(f.owner,f.level,ItemStack.EMPTY,InteractionHand.MAIN_HAND,a);admin.gameMode.useItemOn(admin,f.level,ItemStack.EMPTY,InteractionHand.MAIN_HAND,b);h.assertTrue(count(f.owner,ItemRegistry.STAGED_LOAF.get())+count(admin,ItemRegistry.STAGED_LOAF.get())==1&&ItemStack.matches(paid,f.owner.getMainHandItem()),"Competing authorized native use lost/duplicated payload");}finally{ops.remove(admin.getGameProfile());}
        }h.succeed();
    }

    @GameTest(template="appliance_empty",skyAccess=true,timeoutTicks=100)
    public static void ordinaryLowerFrontClickRecoversWithoutTheFoodHitbox(GameTestHelper h) {
        try(var f=new ApplianceGameTests.Fixture(h)) {
            var e=f.install(ApplianceVariant.COBBLESTONE_OVEN,Direction.NORTH);f.owner.getInventory().clearContent();var paid=loaf(4072);f.owner.setItemInHand(InteractionHand.MAIN_HAND,paid);click(f,e);
            f.owner.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);f.stand(f.owner,e.facing,0);BlockHitResult hit=null;
            outer:for(var pos:e.cells.keySet())for(var box:f.level.getBlockState(pos).getShape(f.level,pos).toAabbs()) {
                f.owner.lookAt(EntityAnchorArgument.Anchor.EYES,box.getCenter().add(pos.getX(),pos.getY(),pos.getZ()));f.owner.setOldPosAndRot();var candidate=(BlockHitResult)f.owner.pick(f.owner.blockInteractionRange(),1,false);
                double forward=candidate.getLocation().subtract(Vec3.atCenterOf(e.root)).dot(Vec3.atLowerCornerOf(e.facing.getNormal()));
                if(e.cells.containsKey(candidate.getBlockPos())&&candidate.getLocation().y<e.root.getY()+.65&&candidate.getLocation().y>=e.root.getY()&&forward>=.25){hit=candidate;break outer;}
            }
            h.assertTrue(hit!=null,"No physical lower front body ray in fixture");f.owner.gameMode.useItemOn(f.owner,f.level,ItemStack.EMPTY,InteractionHand.MAIN_HAND,hit);h.assertTrue(ItemStack.matches(paid,f.owner.getMainHandItem()),"Lower front click did not recover exact payload");
        }h.succeed();
    }

}
