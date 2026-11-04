package com.seggellion.britannia_mod.gametest;
import com.seggellion.britannia_mod.appliance.*;
import com.seggellion.britannia_mod.baking.*;
import com.seggellion.britannia_mod.registry.ItemRegistry;
import com.seggellion.britannia_mod.grabbyhands.blockentity.GrabbyPlacedItemBlockEntity;
import com.seggellion.britannia_mod.client.appliance.ApplianceFireVisualState;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.*;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.gametest.*;
@GameTestHolder("britannia_appliance_three_baseline") @PrefixGameTestTemplate(false)
public final class ApplianceThreeBaselineTests {
 @GameTest(template="appliance_empty",skyAccess=true,timeoutTicks=100)
 public static void entrancePlacementUsesGenericQuarterTurnAndNormalExtractionMissesIt(GameTestHelper h){
  try(var f=new ApplianceGameTests.Fixture(h)){
   var e=f.install(ApplianceVariant.SANDSTONE_OVEN,Direction.NORTH);var access=ApplianceCorrectedGeometry.access(e.root,e.facing,e.geometryVersion);
   var before=f.level.getBlockState(e.root);var loaf=new ItemStack(ItemRegistry.STAGED_LOAF.get());new BakingState(BakingState.Kind.LOAF,Grain.WHEAT,1,0,4072).write(loaf);
   f.owner.setGameMode(GameType.CREATIVE);f.owner.setPos(e.root.getX()+.5,e.root.getY()+1,e.root.getZ()-2.5);
   f.owner.lookAt(EntityAnchorArgument.Anchor.EYES,new Vec3(access.getX()+.5,access.getY()-.01,access.getZ()+.5));f.owner.setOldPosAndRot();
   var hit=(BlockHitResult)f.owner.pick(f.owner.blockInteractionRange(),1,false);h.assertTrue(hit.getBlockPos().relative(hit.getDirection()).equals(access),"Baseline ray did not reach entrance support: "+hit);
   f.owner.setItemInHand(InteractionHand.MAIN_HAND,loaf);f.owner.gameMode.useItemOn(f.owner,f.level,loaf,InteractionHand.MAIN_HAND,hit);
   h.assertTrue(f.level.getBlockEntity(access) instanceof GrabbyPlacedItemBlockEntity,"Baseline did not create generic host at entrance");
   var host=(GrabbyPlacedItemBlockEntity)f.level.getBlockEntity(access);var saved=host.grabbyPayload().copy();h.assertTrue(BakingState.read(saved).orElseThrow().heatedTicks()==4072&&f.level.getBlockState(e.root).equals(before),"Oven changed or payload lost");
   f.owner.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);f.owner.gameMode.useItemOn(f.owner,f.level,ItemStack.EMPTY,InteractionHand.MAIN_HAND,hit);
   h.assertTrue(ItemStack.matches(saved,host.grabbyPayload())&&f.owner.getMainHandItem().isEmpty(),"Baseline normal mouth click unexpectedly recovered");h.succeed();
  }
 }
 @GameTest(template="appliance_empty",skyAccess=true,timeoutTicks=100)
 public static void otherAdminAndDamagedInstallationAreRefusedAndRemnantsPersist(GameTestHelper h){
  var f=new ApplianceGameTests.Fixture(h);var e=f.install(ApplianceVariant.COBBLESTONE_FIREPLACE,Direction.NORTH);var admin=f.stranger();var ops=f.level.getServer().getPlayerList().getOps();ops.add(new net.minecraft.server.players.ServerOpListEntry(admin.getGameProfile(),2,false));admin.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.IRON_AXE));
  h.assertTrue(ApplianceAuthorization.isAdmin(admin)&&ApplianceService.redeedRefusal(f.level,admin,e).isPresent(),"Baseline other-admin restriction absent");
  var missing=e.cells.keySet().stream().filter(p->!p.equals(e.root)).findFirst().orElseThrow();f.level.setBlock(missing,Blocks.AIR.defaultBlockState(),Block.UPDATE_ALL);
  h.runAfterDelay(3,()->{try{h.assertTrue(e.status==ApplianceStructures.Status.DAMAGED&&ApplianceService.redeedRefusal(f.level,admin,e).isPresent()&&f.level.getBlockState(e.root).getBlock() instanceof ApplianceRootBlock,"Baseline partial damaged structure recovered automatically");h.succeed();}finally{ops.remove(admin.getGameProfile());f.close();}});
 }
 @GameTest(template="appliance_empty",timeoutTicks=30)
 public static void woodAmountDeliberatelyGrowsInsteadOfSnapping(GameTestHelper h){
  var visual=new ApplianceFireVisualState(10,2,false);visual.update(11,3,false);h.assertTrue(Math.abs(visual.woodUnits(1)-2.04)<1e-8&&visual.woodUnits(0)<3,"Baseline wood smoothing absent");h.succeed();
 }
}
