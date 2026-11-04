package com.seggellion.britannia_mod.gametest;

import com.seggellion.britannia_mod.appliance.*;
import com.seggellion.britannia_mod.baking.*;
import com.seggellion.britannia_mod.registry.ItemRegistry;
import java.util.List;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("britannia_baking")
@PrefixGameTestTemplate(false)
public final class BakingOvenGameTests {
    private static final String TEMPLATE="appliance_empty";
    private BakingOvenGameTests() {}
    @GameTest(template=TEMPLATE,skyAccess=true,timeoutTicks=200)
    public static void onePaidLoafFitsBothMaterialsFourFacingsAndNativeExtractionIsSingleOwner(GameTestHelper h) {
        try(var f=new ApplianceGameTests.Fixture(h)) {
            for(var variant:List.of(ApplianceVariant.COBBLESTONE_OVEN,ApplianceVariant.SANDSTONE_OVEN)) for(var facing:Direction.Plane.HORIZONTAL) {
                var e=f.install(variant,facing);var cavity=ApplianceCorrectedGeometry.cavity(e.root,e.facing,e.geometryVersion);
                h.assertTrue(f.data().at(cavity)==null && f.data().ovenAtCavity(cavity)==e,"cavity hidden membership/index");
                f.owner.getInventory().clearContent();var loaf=loaf(37);f.owner.setItemInHand(InteractionHand.MAIN_HAND,loaf);
                var hit=aim(f,f.owner,e,false);var result=f.owner.gameMode.useItemOn(f.owner,f.level,loaf,InteractionHand.MAIN_HAND,hit);
                h.assertTrue(f.owner.getMainHandItem().isEmpty() && f.level.getBlockEntity(cavity) instanceof BakingContentBlockEntity,"native insertion failed "+variant+"/"+facing+" result="+result+" target="+hit.getBlockPos()+" face="+hit.getDirection()+" cavity="+cavity+" occupant="+f.level.getBlockState(cavity));
                var food=(BakingContentBlockEntity)f.level.getBlockEntity(cavity);h.assertTrue(BakingState.read(food.payload()).orElseThrow().heatedTicks()==37,"insert reset heat");
                var second=loaf(0);f.owner.setItemInHand(InteractionHand.MAIN_HAND,second);
                f.owner.gameMode.useItemOn(f.owner,f.level,second,InteractionHand.MAIN_HAND,aim(f,f.owner,e,true));
                h.assertTrue(f.owner.getMainHandItem().is(ItemRegistry.STAGED_LOAF.get()) && BakingState.read(food.payload()).orElseThrow().heatedTicks()==37,"occupied cavity paid twice");
                f.owner.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
                var stranger=f.stranger();h.assertTrue(!BakingOvenService.extract(stranger,food,aim(f,stranger,e,true)),"stranger took food");
                var out=aim(f,f.owner,e,true);h.assertTrue(BakingOvenService.extract(f.owner,food,out),"owner extraction failed");
                h.assertTrue(BakingState.read(f.owner.getMainHandItem()).orElseThrow().heatedTicks()==37 && f.level.isEmptyBlock(cavity),"removal reset or left paid content");
                h.assertTrue(!BakingOvenService.extract(f.owner,food,out),"old BE paid twice");
                f.owner.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.IRON_AXE));f.click(f.owner,e.root,f.owner.getMainHandItem());
                h.assertTrue(f.data().byId(e.id)==null,"empty oven cannot re-deed");
            }
        }
        h.succeed();
    }
    @GameTest(template=TEMPLATE,skyAccess=true,timeoutTicks=180)
    public static void exactHeatedBoundariesPauseAndSubstageRemovalPreserveAllEightAppearances(GameTestHelper h) {
        try(var f=new ApplianceGameTests.Fixture(h)) {
            var e=f.install(ApplianceVariant.COBBLESTONE_OVEN,Direction.NORTH);var root=ApplianceService.controller(f.level,e);
            for(int boundary:new int[]{600,1200,1800,2400,3000,3600,4200}) {
                f.owner.setItemInHand(InteractionHand.MAIN_HAND,loaf(boundary-1));
                h.assertTrue(BakingOvenService.insert(f.owner,ApplianceCorrectedGeometry.cavity(e.root,e.facing,e.geometryVersion),aim(f,f.owner,e,false)),"boundary insertion");
                var food=(BakingContentBlockEntity)f.level.getBlockEntity(ApplianceCorrectedGeometry.cavity(e.root,e.facing,e.geometryVersion));
                var before=food.payload();BakingOvenService.work(food);h.assertTrue(ItemStack.matches(before,food.payload()),"cold exposure advanced");
                root.fuel.addTinder();root.fuel.ignite();h.assertTrue(ApplianceService.validateWithBudget(f.level,e),"valid heat fixture");ApplianceService.refresh(f.level,e,true);
                // Actual production one-tick method, with a controlled previous-tick marker; no elapsed-duration claim.
                tickEligible(food,f.level.getGameTime());BakingOvenService.work(food);
                var cooked=BakingState.read(food.payload()).orElseThrow();h.assertTrue(cooked.heatedTicks()==boundary && cooked.breadStage()==boundary/600,"heated boundary "+boundary);
                h.assertTrue(cooked.edible()==(boundary>=1800 && boundary<=3000),"edibility boundary");
                var snapshot=food.payload();BakingOvenService.work(food);h.assertTrue(ItemStack.matches(snapshot,food.payload()),"same gameTime heated twice");
                root.fuel.extinguish();ApplianceService.refresh(f.level,e,false);tickEligible(food,f.level.getGameTime());BakingOvenService.work(food);
                h.assertTrue(ItemStack.matches(snapshot,food.payload()),"unlit residual heat");
                f.owner.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);h.assertTrue(BakingOvenService.extract(f.owner,food,aim(f,f.owner,e,true)),"boundary extraction");
                h.assertTrue(BakingState.read(f.owner.getMainHandItem()).orElseThrow().heatedTicks()==boundary,"extraction heat differs");
            }
        }
        h.succeed();
    }
    @GameTest(template=TEMPLATE,skyAccess=true,timeoutTicks=150)
    public static void placementVetoStaleHandAndFullExtractionRefuseBeforePayment(GameTestHelper h) {
        try(var f=new ApplianceGameTests.Fixture(h)) {
            var e=f.install(ApplianceVariant.SANDSTONE_OVEN,Direction.NORTH);var cavity=ApplianceCorrectedGeometry.cavity(e.root,e.facing,e.geometryVersion);
            class Veto {@SubscribeEvent public void place(BlockEvent.EntityPlaceEvent event) {if(event.getLevel()==f.level && event.getPos().equals(cavity)) event.setCanceled(true);}}
            var veto=new Veto();NeoForge.EVENT_BUS.register(veto);
            try {f.owner.setItemInHand(InteractionHand.MAIN_HAND,loaf(100));h.assertTrue(!BakingOvenService.insert(f.owner,cavity,aim(f,f.owner,e,false)) && f.owner.getMainHandItem().getCount()==1 && f.level.isEmptyBlock(cavity),"veto paid food");}
            finally {NeoForge.EVENT_BUS.unregister(veto);}
            f.owner.setItemInHand(InteractionHand.MAIN_HAND,loaf(100));h.assertTrue(BakingOvenService.insert(f.owner,cavity,aim(f,f.owner,e,false)),"post-veto insertion");
            var food=(BakingContentBlockEntity)f.level.getBlockEntity(cavity);
            // One-slot food can use the empty main hand even with a full pack; no unrelated slot changes.
            for(int i=0;i<36;i++) f.owner.getInventory().setItem(i,new ItemStack(Items.COBBLESTONE,64));f.owner.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
            h.assertTrue(BakingOvenService.extract(f.owner,food,aim(f,f.owner,e,true)) && f.owner.getMainHandItem().is(ItemRegistry.STAGED_LOAF.get()),"empty hand was not a real destination");
            h.assertTrue(f.owner.getInventory().getItem(1).is(Items.COBBLESTONE),"extraction overwrote unrelated item");
        }
        h.succeed();
    }
    @GameTest(template=TEMPLATE,skyAccess=true,timeoutTicks=200)
    public static void contentSerializationUnknownSchemaAndCanceledBreakRefundRetainExactPaidPortion(GameTestHelper h) {
        try(var f=new ApplianceGameTests.Fixture(h)) {
            var e=f.install(ApplianceVariant.COBBLESTONE_OVEN,Direction.NORTH);var cavity=ApplianceCorrectedGeometry.cavity(e.root,e.facing,e.geometryVersion);
            f.owner.setItemInHand(InteractionHand.MAIN_HAND,loaf(2399));h.assertTrue(BakingOvenService.insert(f.owner,cavity,aim(f,f.owner,e,false)),"save insertion");
            var food=(BakingContentBlockEntity)f.level.getBlockEntity(cavity);var saved=food.saveWithoutMetadata(f.level.registryAccess());
            var restored=new BakingContentBlockEntity(cavity,food.getBlockState());restored.loadWithComponents(saved,f.level.registryAccess());
            h.assertTrue(restored.hasPaidPayload() && ItemStack.matches(food.payload(),restored.payload()),"saved progress lost");
            var bad=saved.copy();bad.putInt("Schema",99);var unknown=new BakingContentBlockEntity(cavity,food.getBlockState());unknown.loadWithComponents(bad,f.level.registryAccess());
            h.assertTrue(!unknown.hasPaidPayload() && unknown.saveWithoutMetadata(f.level.registryAccess()).getCompound("Recovery").equals(bad),"unknown schema repaired/erased");
            var copied=new BakingContentBlockEntity(cavity.above(),food.getBlockState());copied.loadWithComponents(saved,f.level.registryAccess());h.assertTrue(!copied.hasPaidPayload(),"copied origin paid");
            int before=BakingRecovery.get(f.level).owedCount();
            class VetoDrop {int calls;@SubscribeEvent public void join(EntityJoinLevelEvent event) {if(event.getLevel()==f.level && event.getEntity() instanceof net.minecraft.world.entity.item.ItemEntity) {calls++;event.setCanceled(true);}}}
            var veto=new VetoDrop();NeoForge.EVENT_BUS.register(veto);
            try {f.level.setBlock(cavity,Blocks.AIR.defaultBlockState(),Block.UPDATE_ALL);h.assertTrue(veto.calls==1 && !food.hasPaidPayload() && BakingRecovery.get(f.level).owedCount()==before+1,"canceled detached refund lost/duplicated");
                BakingOvenService.refund(food);h.assertTrue(BakingRecovery.get(f.level).owedCount()==before+1,"repeated removal paid twice");}
            finally {NeoForge.EVENT_BUS.unregister(veto);}
        }
        h.succeed();
    }
    private static ItemStack loaf(int heat) {var loaf=new ItemStack(ItemRegistry.STAGED_LOAF.get());new BakingState(BakingState.Kind.LOAF,Grain.WHEAT,1,0,heat).write(loaf);return loaf;}
    private static void tickEligible(BakingContentBlockEntity food,long now) {
        try {var field=BakingContentBlockEntity.class.getDeclaredField("lastHeatTick");field.setAccessible(true);field.setLong(food,now-1);}
        catch(ReflectiveOperationException failure) {throw new IllegalStateException(failure);}
    }
    static BlockHitResult aim(ApplianceGameTests.Fixture f,ServerPlayer player,ApplianceStructures.Installation e,boolean content) {
        var cavity=ApplianceCorrectedGeometry.cavity(e.root,e.facing,e.geometryVersion);f.stand(player,e.facing,e.geometryVersion<=4?1:0);
        player.lookAt(EntityAnchorArgument.Anchor.EYES,new Vec3(cavity.getX()+.5,cavity.getY()+(content?.12:.001),cavity.getZ()+.5));player.setOldPosAndRot();
        var ray=player.pick(player.blockInteractionRange(),1,false);
        if(!(ray instanceof BlockHitResult hit)) throw new IllegalStateException("Oven physical ray missed");return hit;
    }
}
