package com.seggellion.britannia_mod.gametest;

import com.seggellion.britannia_mod.baking.*;
import com.seggellion.britannia_mod.block.entity.JuicePressBlockEntity;
import com.seggellion.britannia_mod.grabbyhands.blockentity.GrabbyPlacedItemBlockEntity;
import com.seggellion.britannia_mod.registry.BlockRegistry;
import com.seggellion.britannia_mod.registry.GrabbyRegistry;
import com.seggellion.britannia_mod.registry.ItemRegistry;
import com.seggellion.britannia_mod.util.WaterSourceInteraction;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("britannia_grain")
@PrefixGameTestTemplate(false)
public final class BakingPortionDataGameTests {
    private static final String TEMPLATE="service_npc_spawn_test_empty";
    private static final BlockPos P=new BlockPos(3,2,3);

    @GameTest(template=TEMPLATE)
    public static void legacyAndNewBagsHaveVerifiedSpeciesAndMalformedDataRefuses(GameTestHelper h) {
        for (Grain grain:Grain.values()) {
            var bag=new ItemStack(ItemRegistry.flourFor(grain));
            h.assertTrue(BakingState.read(bag).orElseThrow().equals(BakingState.bag(grain,20)),"new full bag "+grain);
            var quality=new CompoundTag(); quality.putInt("QualityScore",73); quality.putString("FruitRegionName","Yew");
            bag.set(DataComponents.CUSTOM_DATA,CustomData.of(quality));
            boolean legacy=grain==Grain.WHEAT || grain==Grain.OATS || grain==Grain.RYE;
            h.assertTrue(BakingState.read(bag).isPresent()==legacy,"legacy identity "+grain);
            h.assertTrue(bag.get(DataComponents.CUSTOM_DATA).copyTag().equals(quality),"read rewrote legacy evidence");
            BakingState.bag(grain,19).write(bag);
            h.assertTrue(bag.getMaxStackSize()==1,"partial max count");
            h.assertTrue(com.seggellion.britannia_mod.grabbyhands.GrabbyEligibility.hostablePlainItem(bag),"bag is not eligible for opaque set-down: "+grain);
            var restored=roundTrip(h,bag);
            h.assertTrue(ItemStack.matches(bag,restored) && BakingState.read(restored).orElseThrow().portions()==19,"partial saved state");
            var illegal=bag.copyWithCount(2);
            h.assertTrue(BakingState.read(illegal).isEmpty(),"stacked partial accepted");
            var data=bag.get(DataComponents.CUSTOM_DATA).copyTag(); data.getCompound(BakingState.KEY).putInt("Schema",99);
            bag.set(DataComponents.CUSTOM_DATA,CustomData.of(data));
            h.assertTrue(BakingState.read(bag).isEmpty() && bag.getMaxStackSize()==1,"future data became full");
            h.assertTrue(ItemStack.matches(bag,roundTrip(h,bag)),"malformed evidence not retained");
        }
        h.succeed();
    }

    @GameTest(template=TEMPLATE)
    public static void closedStacksRefuseScoopAndOneOpenedBagPreservesQuality(GameTestHelper h) {
        var slots=empty();var bags=new ItemStack(ItemRegistry.OAT_FLOUR.get(),64);
        var quality=bags.get(DataComponents.CUSTOM_DATA).copyTag();quality.putInt("QualityScore",73);quality.putString("FruitRegionName","Yew");bags.set(DataComponents.CUSTOM_DATA,CustomData.of(quality));
        slots.set(0,bags);slots.set(36,new ItemStack(ItemRegistry.EMPTY_BOWL.get(),64));
        h.assertTrue(FlourScoop.plan(slots,0,ItemRegistry.EMPTY_BOWL.get(),ItemRegistry.FLOUR_BOWL.get()).isEmpty(),"Closed stack silently opened/scooped");
        var opened=bags.copyWithCount(1);BakingState.openedBag(Grain.OATS,20).write(opened);slots.set(0,opened);
        var result=FlourScoop.plan(slots,0,ItemRegistry.EMPTY_BOWL.get(),ItemRegistry.FLOUR_BOWL.get()).orElseThrow().result();
        var partial=result.stream().filter(s->s.getItem() instanceof FlourBagItem).findFirst().orElseThrow();
        var bowl=result.stream().filter(s->s.is(ItemRegistry.FLOUR_BOWL.get())).findFirst().orElseThrow();
        h.assertTrue(BakingState.read(partial).orElseThrow().portions()==19&&BakingState.read(partial).orElseThrow().opened()&&partial.getMaxStackSize()==1,"Opened partial counter");
        for(var output:List.of(partial,bowl))h.assertTrue(output.get(DataComponents.CUSTOM_DATA).copyTag().getInt("QualityScore")==73&&output.get(DataComponents.CUSTOM_DATA).copyTag().getString("FruitRegionName").equals("Yew"),"Quality/provenance lost");
        h.assertTrue(bags.getCount()==64&&!BakingState.read(bags).orElseThrow().opened()&&slots.get(36).getCount()==64,"Planner mutated original stack/payment");h.succeed();
    }

    @GameTest(template=TEMPLATE)
    public static void exactlyTwentyScoopsAndFullInventoryOrStaleDestinationsRefuse(GameTestHelper h) {
        var slots=empty(); slots.set(0,new ItemStack(ItemRegistry.FLOUR.get())); BakingState.openedBag(Grain.WHEAT,20).write(slots.get(0)); slots.set(36,new ItemStack(ItemRegistry.EMPTY_BOWL.get(),20));
        int portions=0;
        for (int i=0;i<20;i++) {
            var plan=FlourScoop.plan(slots,0,ItemRegistry.EMPTY_BOWL.get(),ItemRegistry.FLOUR_BOWL.get()).orElseThrow();
            slots=new ArrayList<>(plan.result());
            for(int slot=0;slot<slots.size();slot++) if(slots.get(slot).is(ItemRegistry.FLOUR_BOWL.get())) {
                portions+=slots.get(slot).getCount(); slots.set(slot,ItemStack.EMPTY);
            }
        }
        h.assertTrue(portions==20 && slots.stream().allMatch(ItemStack::isEmpty),"bag/bowl depletion");
        h.assertTrue(FlourScoop.plan(slots,0,ItemRegistry.EMPTY_BOWL.get(),ItemRegistry.FLOUR_BOWL.get()).isEmpty(),"21st portion granted");
        slots=empty(); for(int i=0;i<36;i++) slots.set(i,new ItemStack(Items.COBBLESTONE,64));
        slots.set(0,new ItemStack(ItemRegistry.FLOUR.get())); BakingState.openedBag(Grain.WHEAT,20).write(slots.get(0)); slots.set(36,new ItemStack(ItemRegistry.EMPTY_BOWL.get(),64));
        h.assertTrue(FlourScoop.plan(slots,0,ItemRegistry.EMPTY_BOWL.get(),ItemRegistry.FLOUR_BOWL.get()).isEmpty(),"full inventory dropped/refunded portions");
        slots.set(1,ItemStack.EMPTY); slots.set(2,ItemStack.EMPTY);
        var ready=FlourScoop.plan(slots,0,ItemRegistry.EMPTY_BOWL.get(),ItemRegistry.FLOUR_BOWL.get()).orElseThrow();
        slots.set(1,new ItemStack(Items.DIAMOND)); h.assertTrue(!ready.matches(slots),"new destination occupancy ignored");
        h.succeed();
    }

    @GameTest(template=TEMPLATE)
    public static void partialBagsAndDeadlinesRoundTripThroughPlacedPayloadAndContainer(GameTestHelper h) {
        var level=h.getLevel();
        h.setBlock(P,GrabbyRegistry.PLACED_ITEM.get());
        var host=(GrabbyPlacedItemBlockEntity)h.getBlockEntity(P);
        var partial=new ItemStack(ItemRegistry.BRITANNIA_WHEAT_FLOUR.get()); BakingState.bag(Grain.BRITANNIA_WHEAT,7).write(partial);
        var dough=new ItemStack(ItemRegistry.DOUGH.get()); BakingState.resting(BakingState.Kind.DOUGH,Grain.BRITANNIA_WHEAT,level.getServer().overworld().getGameTime()).write(dough);
        var barley=new ItemStack(ItemRegistry.SOAKING_BARLEY_BOWL.get()); BakingState.resting(BakingState.Kind.BARLEY_BOWL,Grain.BARLEY,level.getServer().overworld().getGameTime()).write(barley);
        var pitcher=new ItemStack(ItemRegistry.PITCHER_EMPTY.get()); WaterPortions.write(pitcher,1);
        for(var payload:List.of(partial,dough,barley,pitcher)) {
            if(!payload.is(ItemRegistry.PITCHER_EMPTY.get())) h.assertTrue(
                    com.seggellion.britannia_mod.grabbyhands.GrabbyEligibility.hostablePlainItem(payload),"portion set-down enrollment missing");
            host.setGrabbyPayload(payload);
            var saved=host.saveWithoutMetadata(level.registryAccess());
            var restored=new GrabbyPlacedItemBlockEntity(h.absolutePos(P),level.getBlockState(h.absolutePos(P)));
            restored.loadWithComponents(saved,level.registryAccess());
            h.assertTrue(ItemStack.matches(payload,restored.grabbyPayload()),"placed payload lost portion state");
            var inventory=net.minecraft.core.NonNullList.withSize(9,ItemStack.EMPTY); inventory.set(4,payload.copy());
            var container=new CompoundTag(); net.minecraft.world.ContainerHelper.saveAllItems(container,inventory,level.registryAccess());
            var reloaded=net.minecraft.core.NonNullList.withSize(9,ItemStack.EMPTY); net.minecraft.world.ContainerHelper.loadAllItems(container,reloaded,level.registryAccess());
            h.assertTrue(ItemStack.matches(payload,reloaded.get(4)),"container serialization lost portion state");
        }
        h.succeed();
    }

    @GameTest(template=TEMPLATE)
    public static void everyPitcherSourceRefillsTwoAndNonemptyPitchersCannotBecomeJuiceOrBlocks(GameTestHelper h) {
        var level=h.getLevel(); var pos=h.absolutePos(P);
        var player=ManagedResourceTestPlayers.survival(level,"PitcherPortionContract"); player.setPos(pos.getX()+.5,pos.getY()+1,pos.getZ()-2);
        try {
            var pitcher=new ItemStack(ItemRegistry.PITCHER_EMPTY.get());
            player.setItemInHand(InteractionHand.MAIN_HAND,pitcher);
            for(var source:List.of(Blocks.WATER,BlockRegistry.WATER_WELL.get(),BlockRegistry.WATER_BARREL_BLOCK.get(),BlockRegistry.WATER_TROUGH_BLOCK.get())) {
                WaterPortions.write(pitcher,1); h.setBlock(P,source);
                var hit=new BlockHitResult(Vec3.atCenterOf(pos),Direction.NORTH,pos,false);
                if(source==Blocks.WATER || source==BlockRegistry.WATER_WELL.get()) WaterSourceInteraction.fillFromSource(level,pos,player,InteractionHand.MAIN_HAND,pitcher);
                else player.gameMode.useItemOn(player,level,pitcher,InteractionHand.MAIN_HAND,hit);
                h.assertTrue(WaterPortions.read(pitcher).orElseThrow()==2,"source did not refill exactly two: "+source);
                var full=pitcher.copy(); WaterSourceInteraction.fillFromSource(level,pos,player,InteractionHand.MAIN_HAND,pitcher);
                h.assertTrue(ItemStack.matches(full,pitcher),"full refill rewrote contents");
            }
            h.setBlock(P,BlockRegistry.JUICE_PRESS.get());
            var press=(JuicePressBlockEntity)h.getBlockEntity(P); press.addGrapes("concord_red",50,"Test",50);
            for(int units:new int[]{1,2}) {
                WaterPortions.write(pitcher,units); var before=pitcher.copy();
                var hit=new BlockHitResult(Vec3.atCenterOf(pos),Direction.NORTH,pos,false);
                player.gameMode.useItemOn(player,level,pitcher,InteractionHand.MAIN_HAND,hit);
                h.assertTrue(press.isFull() && ItemStack.matches(before,pitcher),"juice consumed a water pitcher");
                h.setBlock(P.above(),Blocks.AIR);
                ItemRegistry.PITCHER_EMPTY.get().place(new BlockPlaceContext(new UseOnContext(player,InteractionHand.MAIN_HAND,
                        new BlockHitResult(Vec3.atCenterOf(pos),Direction.UP,pos,false))));
                h.assertTrue(level.isEmptyBlock(pos.above()) && ItemStack.matches(before,pitcher),"placement discarded water");
            }
            WaterPortions.write(pitcher,0);
            player.gameMode.useItemOn(player,level,pitcher,InteractionHand.MAIN_HAND,new BlockHitResult(Vec3.atCenterOf(pos),Direction.NORTH,pos,false));
            h.assertTrue(press.isEmpty(),"empty pitcher did not extract juice");
            h.assertTrue(player.getInventory().countItem(ItemRegistry.PITCHER_RED_GRAPE_JUICE.get())==1,"red Concord juice identity/count");
        } finally {level.getServer().getPlayerList().remove(player);}
        h.succeed();
    }

    private static ArrayList<ItemStack> empty() {
        var slots=new ArrayList<ItemStack>(); for(int i=0;i<37;i++) slots.add(ItemStack.EMPTY); return slots;
    }
    private static ItemStack roundTrip(GameTestHelper h,ItemStack stack) {
        return ItemStack.parse(h.getLevel().registryAccess(),stack.save(h.getLevel().registryAccess())).orElseThrow();
    }
}
