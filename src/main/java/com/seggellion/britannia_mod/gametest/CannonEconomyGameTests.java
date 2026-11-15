package com.seggellion.britannia_mod.gametest;

import com.seggellion.britannia_mod.appliance.*;
import com.seggellion.britannia_mod.cannon.*;
import com.seggellion.britannia_mod.item.BlacksmithItemData;
import com.seggellion.britannia_mod.registry.*;
import com.seggellion.britannia_mod.skill.BlacksmithCrafting;
import com.seggellion.britannia_mod.skill.SkillManager;
import com.seggellion.britannia_mod.skill.crafting.CraftableRegistry;
import com.seggellion.britannia_mod.wildresource.*;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.block.*;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder("britannia_cannon_c02") @PrefixGameTestTemplate(false)
public final class CannonEconomyGameTests {
    static void check(boolean ok,String why) { if(!ok)throw new GameTestAssertException(why); }
    static Item item(String id) { return BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("britannia_mod",id)); }
    static ServerPlayer smith(GameTestHelper h,String name,float skill,Item metal,int count) {
        check(com.seggellion.britannia_mod.server.auth.ServerAuthRegistry.credentials(h.getLevel().getServer()).isEmpty(),"C02 fixtures require no external-service credentials");
        h.setBlock(new BlockPos(1,0,1),Blocks.STONE);h.setBlock(new BlockPos(1,1,1),Blocks.ANVIL);
        var p=ManagedResourceTestPlayers.survival(h.getLevel(),name);var pos=h.absolutePos(new BlockPos(2,1,1));
        p.teleportTo(pos.getX()+.5,pos.getY(),pos.getZ()+.5);p.getInventory().clearContent();
        p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(ItemRegistry.BLACKSMITH_HAMMER.get()));
        p.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(metal,count));
        SkillManager.applyConfirmedValue(p,"blacksmithy",skill);p.getRandom().setSeed(1L);return p;
    }
    static int count(ServerPlayer p,Item item) { int n=0;for(int i=0;i<p.getInventory().getContainerSize();i++)if(p.getInventory().getItem(i).is(item))n+=p.getInventory().getItem(i).getCount();return n; }

    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void stackOneBallChargesTwelveNotSixtyAndRejectsSameTickReplay(GameTestHelper h) {
        var p=smith(h,"c02-ball",100,Items.IRON_INGOT,64);var def=CraftableRegistry.get("cannon_ball");
        BlacksmithCrafting.processCraftRequest(p,def);
        check(p.getOffhandItem().getCount()==52,"Expected exactly 12 paid iron");
        check(count(p,item("cannon_ball"))==1,"Expected exactly one ball");
        var ball=p.getInventory().items.stream().filter(s->s.is(item("cannon_ball"))).findFirst().orElseThrow();
        check(ball.getMaxStackSize()==1&&"iron".equals(BlacksmithItemData.materialId(ball))&&"cannon_ball".equals(BlacksmithItemData.recipeId(ball)),"Ball identity/components changed");
        BlacksmithCrafting.processCraftRequest(p,def);
        check(p.getOffhandItem().getCount()==52&&count(p,item("cannon_ball"))==1,"Same-tick replay spent or minted items");h.succeed();
    }
    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void wrongMetalAndBelowSkillRejectWithoutSpending(GameTestHelper h) {
        var copper=smith(h,"c02-copper",100,ItemRegistry.COPPER_INGOT.get(),64);
        BlacksmithCrafting.processCraftRequest(copper,CraftableRegistry.get("cannon_ball"));
        check(copper.getOffhandItem().getCount()==64&&count(copper,item("cannon_ball"))==0,"Non-iron cannonball accepted");
        var novice=smith(h,"c02-novice",9.9f,Items.IRON_INGOT,64);
        BlacksmithCrafting.processCraftRequest(novice,CraftableRegistry.get("cannon_ball"));
        check(novice.getOffhandItem().getCount()==64,"Below skill spent resources");
        var exact=smith(h,"c02-boundary",10,Items.IRON_INGOT,64);
        BlacksmithCrafting.processCraftRequest(exact,CraftableRegistry.get("cannon_ball"));
        check(exact.getOffhandItem().getCount()==52,"Inclusive skill boundary not accepted");h.succeed();
    }
    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void missingMaterialsAndFullInventoryPreserveInputs(GameTestHelper h) {
        var p=smith(h,"c02-short",100,Items.IRON_INGOT,11);
        BlacksmithCrafting.processCraftRequest(p,CraftableRegistry.get("cannon_ball"));check(p.getOffhandItem().getCount()==11,"Short input consumed");
        var full=smith(h,"c02-full",100,Items.IRON_INGOT,64);
        for(int i=1;i<36;i++)full.getInventory().setItem(i,new ItemStack(Items.STONE,64));
        BlacksmithCrafting.processCraftRequest(full,CraftableRegistry.get("cannon_ball"));
        check(full.getOffhandItem().getCount()==64&&count(full,item("cannon_ball"))==0,"Full inventory spent resources");h.succeed();
    }
    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void deedUsesExistingSkillsAndPaidBoardIronInputs(GameTestHelper h) {
        var denied=smith(h,"c02-deed-no",100,Items.IRON_INGOT,64);denied.getInventory().setItem(1,new ItemStack(Items.OAK_PLANKS,32));
        SkillManager.applyConfirmedValue(denied,"carpentry",64.9f);
        BlacksmithCrafting.processCraftRequest(denied,CraftableRegistry.get("cannon_deed"));
        check(denied.getOffhandItem().getCount()==64&&count(denied,Items.OAK_PLANKS)==32,"Carpentry rejection spent inputs");
        var p=smith(h,"c02-deed-yes",100,Items.IRON_INGOT,64);p.getInventory().setItem(1,new ItemStack(Items.OAK_PLANKS,32));
        SkillManager.applyConfirmedValue(p,"carpentry",100);p.getRandom().setSeed(1L);
        BlacksmithCrafting.processCraftRequest(p,CraftableRegistry.get("cannon_deed"));
        check(p.getOffhandItem().isEmpty()&&count(p,Items.OAK_PLANKS)==0&&count(p,item("cannon_deed"))==1,"Deed accounting failed");h.succeed();
    }
    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void vanillaGridConsumesOneEachAndPreservesExactKegThroughFourCharges(GameTestHelper h) {
        var p=smith(h,"c02-powder",100,Items.IRON_INGOT,64);
        var empty=new ItemStack(item("metal_keg"));empty.set(DataComponents.CUSTOM_NAME,Component.literal("Paid test keg"));
        var menu=new CraftingMenu(1,p.getInventory(),net.minecraft.world.inventory.ContainerLevelAccess.create(h.getLevel(),p.blockPosition()));p.containerMenu=menu;
        menu.getSlot(1).set(new ItemStack(ItemRegistry.SALTPETER.get(),2));menu.getSlot(2).set(new ItemStack(Items.CHARCOAL,2));
        menu.getSlot(4).set(new ItemStack(ItemRegistry.SULPHUROUS_ASH.get(),2));menu.getSlot(5).set(empty.copy());
        var output=menu.getSlot(0).remove(1);check(PowderKegItem.charges(output)==4,"Registered recipe did not yield filled keg");
        menu.getSlot(0).onTake(p,output);
        check(menu.getSlot(1).getItem().getCount()==1&&menu.getSlot(2).getItem().getCount()==1&&menu.getSlot(4).getItem().getCount()==1&&menu.getSlot(5).getItem().isEmpty(),"Grid did not consume exactly one of each");
        var current=ItemStack.parse(h.getLevel().registryAccess(),output.save(h.getLevel().registryAccess())).orElseThrow();
        for(int remaining=3;remaining>=0;remaining--) {
            var before=current.copy();var next=PowderKegItem.afterOneCharge(current,h.getLevel().registryAccess()).orElseThrow();
            check(ItemStack.matches(current,before),"Charge plan mutated input");current=next;
            if(remaining>0)check(PowderKegItem.charges(current)==remaining,"Wrong charge remainder");
        }
        check(ItemStack.matches(current,empty),"Last charge lost/duplicated paid container components");
        check(PowderKegItem.afterOneCharge(current,h.getLevel().registryAccess()).isEmpty(),"Empty keg emitted another charge");h.succeed();
    }
    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void powderRejectsCoalExtrasAndMalformedChargeData(GameTestHelper h) {
        var recipe=new PowderKegRecipe(CraftingBookCategory.MISC);
        var wrong=CraftingInput.of(2,2,List.of(new ItemStack(ItemRegistry.SALTPETER.get()),new ItemStack(Items.COAL),new ItemStack(ItemRegistry.SULPHUROUS_ASH.get()),new ItemStack(item("metal_keg"))));
        check(!recipe.matches(wrong,h.getLevel())&&recipe.assemble(wrong,h.getLevel().registryAccess()).isEmpty(),"Coal substituted for charcoal");
        var extras=CraftingInput.of(3,2,List.of(new ItemStack(ItemRegistry.SALTPETER.get()),new ItemStack(Items.CHARCOAL),new ItemStack(Items.DIRT),new ItemStack(ItemRegistry.SULPHUROUS_ASH.get()),new ItemStack(item("metal_keg")),ItemStack.EMPTY));
        check(!recipe.matches(extras,h.getLevel()),"Extra ingredient ignored");
        var bad=new ItemStack(ItemRegistry.POWDER_KEG.get());var data=new CompoundTag();var state=new CompoundTag();state.putInt("Charges",99);state.put("Container",new ItemStack(item("metal_keg")).save(h.getLevel().registryAccess()));data.put("CannonPowder",state);bad.set(DataComponents.CUSTOM_DATA,CustomData.of(data));
        check(PowderKegItem.afterOneCharge(bad,h.getLevel().registryAccess()).isEmpty(),"Malformed keg accepted");h.succeed();
    }
    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void saltpeterRequiresCaveWallAndUsesTrackedHarvest(GameTestHelper h) {
        var level=h.getLevel();var p=h.absolutePos(new BlockPos(5,3,5));
        for(int dx=-1;dx<=1;dx++)for(int dz=-1;dz<=1;dz++)level.getChunk((p.getX()>>4)+dx,(p.getZ()>>4)+dz);
        var entry=WildResources.registry().find(CannonWildResources.SALTPETER).orElseThrow();
        level.setBlock(p.south(),Blocks.STONE.defaultBlockState(),3);
        check(!entry.isValidPlacement(level,p),"Ordinary wall without cave blocks accepted");
        level.setBlock(p.south(2),BlockRegistry.CAVE.get().defaultBlockState(),3);
        check(entry.isValidPlacement(level,p)&&entry.placementStrategy().place(level,p),"Cave-wall node refused");
        var data=WildResourceSavedData.get(level);check(data.registerNode(new WildResourceNode(entry.id(),p,level.getGameTime())),"Node tracking failed");
        var player=ManagedResourceTestPlayers.survival(level,"c02-salt");player.teleportTo(p.getX()+.5,p.getY(),p.getZ()-1);
        check(entry.harvestStrategy().harvest(level,p,player,ItemStack.EMPTY),"Tracked harvest refused");
        check(data.nodeAt(p).isEmpty()&&level.getBlockState(p).isAir(),"Harvest did not remove node exactly once");
        check(!entry.harvestStrategy().harvest(level,p,player,ItemStack.EMPTY),"Second harvest succeeded");h.succeed();
    }
    @GameTest(template="appliance_empty",timeoutTicks=100,skyAccess=true)
    public static void charcoalPersistsAndOwnerCollectsOnceFromEitherAppliance(GameTestHelper h) {
        try(var f=new ApplianceGameTests.Fixture(h)) {
            var e=f.install(ApplianceVariant.COBBLESTONE_FIREPLACE,Direction.NORTH);
            var root=ApplianceService.controller(f.level,e);root.fuel=ApplianceFuel.restore(0,1,true);
            root.charcoal.tickFuel(root.fuel,true);root.synchronize();
            var saved=root.saveWithFullMetadata(f.level.registryAccess());
            var restored=(ApplianceBlockEntity)net.minecraft.world.level.block.entity.BlockEntity.loadStatic(f.root,root.getBlockState(),saved,f.level.registryAccess());
            check(restored!=null&&!restored.invalidFuel&&restored.charcoal.pending()==1,"Charcoal not preserved on BE reload");
            var legacy=saved.copy();legacy.remove("PendingCharcoal");restored=(ApplianceBlockEntity)net.minecraft.world.level.block.entity.BlockEntity.loadStatic(f.root,root.getBlockState(),legacy,f.level.registryAccess());
            check(restored!=null&&!restored.invalidFuel&&restored.charcoal.pending()==0,"Old saves gained charcoal");
            check(!ApplianceService.claimCharcoal(f.level,f.stranger(),e,root)&&root.charcoal.pending()==1,"Stranger stole charcoal");
            check(ApplianceService.claimCharcoal(f.level,f.owner,e,root)&&root.charcoal.pending()==0,"Owner could not collect");
            check(!ApplianceService.claimCharcoal(f.level,f.owner,e,root)&&count(f.owner,Items.CHARCOAL)==1,"Duplicate charcoal payout");
            root.charcoal=new ApplianceCharcoal(2);root.synchronize();
            var journal=ApplianceRecovery.get(f.level).save(new CompoundTag(),f.level.registryAccess());
            var roundtrip=ApplianceRecovery.load(journal,f.level.registryAccess()).save(new CompoundTag(),f.level.registryAccess());
            boolean credit=false;
            for(var raw:roundtrip.getList("Credits",net.minecraft.nbt.Tag.TAG_COMPOUND)) {
                var row=(CompoundTag)raw;if(row.getUUID("Id").equals(e.id))credit=row.getInt("Charcoal")==2;
            }
            check(credit,"Recovery journal lost earned charcoal credit");
            check(ApplianceService.redeed(f.level,f.owner,e),"Paid teardown refused");
            check(count(f.owner,Items.CHARCOAL)==3&&f.data().byId(e.id)==null,"Teardown lost or duplicated residue");
        }h.succeed();
    }
}
