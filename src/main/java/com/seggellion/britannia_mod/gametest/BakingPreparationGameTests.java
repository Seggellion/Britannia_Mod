package com.seggellion.britannia_mod.gametest;

import com.seggellion.britannia_mod.baking.*;
import com.seggellion.britannia_mod.bowlpreparation.*;
import com.seggellion.britannia_mod.registry.ItemRegistry;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("britannia_grain")
@PrefixGameTestTemplate(false)
public final class BakingPreparationGameTests {
    private static final String TEMPLATE="service_npc_spawn_test_empty";
    private BakingPreparationGameTests() {}
    @GameTest(template=TEMPLATE)
    public static void everyGrainBagPaysExactlyTwentyDoughWithEquivalentWaterAndContainers(GameTestHelper h) {
        long now=h.getLevel().getServer().overworld().getGameTime();
        for(var grain:Grain.values()) for(boolean pitcherRoute:new boolean[]{false,true}) {
            var bag=new ItemStack(ItemRegistry.flourFor(grain));BakingState.openedBag(grain,20).write(bag);var data=bag.get(DataComponents.CUSTOM_DATA).copyTag();
            data.putInt("QualityScore",71);data.putString("FruitRegionName","Yew");bag.set(DataComponents.CUSTOM_DATA,CustomData.of(data));
            ItemStack pitcher=ItemStack.EMPTY;int waterVessels=0,doughCount=0,returnedBowls=0;
            for(int i=0;i<20;i++) {
                var scoop=slots();scoop.set(0,bag);scoop.set(36,new ItemStack(ItemRegistry.EMPTY_BOWL.get()));
                var scooped=BakingHandRecipes.plan(scoop,0,now).orElseThrow().result();
                bag=scooped.stream().filter(s->s.getItem() instanceof FlourBagItem).findFirst().orElse(ItemStack.EMPTY).copy();
                var flour=scooped.stream().filter(s->s.is(ItemRegistry.FLOUR_BOWL.get())).findFirst().orElseThrow();
                var mix=slots();mix.set(0,flour);
                if(pitcherRoute) {
                    if(pitcher.isEmpty() || WaterPortions.read(pitcher).orElseThrow()==0) {
                        pitcher=new ItemStack(ItemRegistry.PITCHER_EMPTY.get());WaterPortions.write(pitcher,2);waterVessels++;
                    }
                    mix.set(36,pitcher);
                } else {mix.set(36,new ItemStack(ItemRegistry.BOWL_OF_WATER.get()));waterVessels++;}
                var mixed=BakingHandRecipes.plan(mix,0,now).orElseThrow().result();
                h.assertTrue(mixed.stream().filter(s->s.is(ItemRegistry.DOUGH.get())).mapToInt(ItemStack::getCount).sum()==1,"one dough per paid mix");
                var dough=mixed.stream().filter(s->s.is(ItemRegistry.DOUGH.get())).findFirst().orElseThrow();
                var saved=ItemStack.parse(h.getLevel().registryAccess(),dough.save(h.getLevel().registryAccess())).orElseThrow();
                var state=BakingState.read(saved).orElseThrow();
                h.assertTrue(state.grain()==grain && state.restUntil()==now+6000 && !state.ready(now+5999) && state.ready(now+6000),"grain/rest boundary");
                h.assertTrue(saved.get(DataComponents.CUSTOM_DATA).copyTag().getInt("QualityScore")==71,"quality lost through preparation");
                doughCount++;returnedBowls+=mixed.stream().filter(s->s.is(ItemRegistry.EMPTY_BOWL.get())).mapToInt(ItemStack::getCount).sum();
                if(pitcherRoute) {pitcher=mixed.stream().filter(s->s.is(ItemRegistry.PITCHER_EMPTY.get())).findFirst().orElseThrow().copy();
                    h.assertTrue(WaterPortions.read(pitcher).orElseThrow()==(i%2==0?1:0),"pitcher not2→1→0");}
                if(i<19) h.assertTrue(BakingState.read(bag).orElseThrow().portions()==19-i && bag.getMaxStackSize()==1,"partial counter");
            }
            h.assertTrue(doughCount==20 && bag.isEmpty() && waterVessels==(pitcherRoute?10:20) && returnedBowls==(pitcherRoute?20:40),"twenty-portion conservation");
            var noBag=slots();noBag.set(36,new ItemStack(ItemRegistry.EMPTY_BOWL.get()));
            h.assertTrue(BakingHandRecipes.plan(noBag,0,now).isEmpty(),"twenty-first scoop");
        }
        h.succeed();
    }
    @GameTest(template=TEMPLATE)
    public static void sharedDispatcherReservesOnePressAndReturnsExactlyTheOriginalSoakingBowl(GameTestHelper h) {
        var level=h.getLevel();var p=ManagedResourceTestPlayers.survival(level,"BakingPress");
        try {
            p.getInventory().clearContent();var opened=new ItemStack(ItemRegistry.FLOUR.get());BakingState.openedBag(Grain.WHEAT,20).write(opened);p.setItemInHand(InteractionHand.MAIN_HAND,opened);
            p.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(ItemRegistry.EMPTY_BOWL.get(),64));
            HandRecipeInteraction.use(level,p,InteractionHand.OFF_HAND);
            h.assertTrue(BakingState.read(p.getMainHandItem()).orElseThrow().portions()==20,"offhand paid");
            HandRecipeInteraction.use(level,p,InteractionHand.MAIN_HAND);
            var after=BakingInventoryPlan.snapshot(p);
            HandRecipeInteraction.use(level,p,InteractionHand.MAIN_HAND);HandRecipeInteraction.use(level,p,InteractionHand.OFF_HAND);
            h.assertTrue(same(after,BakingInventoryPlan.snapshot(p)) && BowlEmptyingPressState.holdStartedThisPress(p),"same press scooped twice");
            BowlEmptyingPressState.release(p);p.getInventory().clearContent();
            p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(ItemRegistry.BARLEY.get()));
            p.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(ItemRegistry.BOWL_OF_WATER.get()));
            HandRecipeInteraction.use(level,p,InteractionHand.MAIN_HAND);
            var bowl=p.getMainHandItem();
            h.assertTrue(bowl.is(ItemRegistry.SOAKING_BARLEY_BOWL.get()) && p.getOffhandItem().isEmpty()
                    && p.getInventory().countItem(ItemRegistry.EMPTY_BOWL.get())==0,"soak returned a free bowl");
            h.assertTrue(BowlEmptyingService.supports(bowl) && bowl.getUseDuration(p)==60,"soaking hold integration");
            BowlEmptyingPressState.release(p);
            h.assertTrue(BowlEmptyingService.finish(p,InteractionHand.MAIN_HAND,bowl).is(ItemRegistry.EMPTY_BOWL.get())
                    && p.getInventory().countItem(ItemRegistry.MALTED_BARLEY.get())==0,"discard minted malt or lost bowl");
        } finally {BowlEmptyingPressState.release(p);level.getServer().getPlayerList().remove(p);}
        h.succeed();
    }
    @GameTest(template=TEMPLATE)
    public static void fullInventoryStaleSlotsReverseHandsEmptyAndMalformedWaterRefuseBeforePayment(GameTestHelper h) {
        long now=h.getLevel().getServer().overworld().getGameTime();var all=slots();
        for(int i=0;i<37;i++) all.set(i,new ItemStack(Items.COBBLESTONE,64));
        var flour=new ItemStack(ItemRegistry.FLOUR_BOWL.get());BakingState.flourBowl(Grain.WHEAT).write(flour);
        all.set(0,flour);all.set(36,new ItemStack(ItemRegistry.BOWL_OF_WATER.get(),64));
        h.assertTrue(BakingHandRecipes.plan(all,0,now).isEmpty() && all.get(0)==flour && all.get(36).getCount()==64,"full pack paid or dropped");
        var pitcher=new ItemStack(ItemRegistry.PITCHER_EMPTY.get());WaterPortions.write(pitcher,0);
        var pair=slots();pair.set(0,flour);pair.set(36,pitcher);
        h.assertTrue(BakingHandRecipes.plan(pair,0,now).isEmpty(),"third mix granted");
        var tag=pitcher.get(DataComponents.CUSTOM_DATA).copyTag();tag.getCompound(WaterPortions.KEY).putInt("Units",99);
        pitcher.set(DataComponents.CUSTOM_DATA,CustomData.of(tag));
        h.assertTrue(BakingHandRecipes.plan(pair,0,now).isEmpty() && pitcher.get(DataComponents.CUSTOM_DATA).copyTag().equals(tag),"malformed pitcher repaired");
        WaterPortions.write(pitcher,2);pair.set(0,pitcher);pair.set(36,flour);
        h.assertTrue(BakingHandRecipes.attempt(pitcher,flour)==BakingHandRecipes.Attempt.SWAP && BakingHandRecipes.plan(pair,0,now).isEmpty(),"reverse dough accepted");
        pair.set(0,flour);pair.set(36,pitcher);var plan=BakingHandRecipes.plan(pair,0,now).orElseThrow();
        pair.set(1,new ItemStack(Items.DIAMOND));h.assertTrue(!plan.matches(pair),"stale destination allowed");
        var barley=slots();barley.set(0,new ItemStack(ItemRegistry.BARLEY.get()));barley.set(36,pitcher);
        h.assertTrue(BakingHandRecipes.plan(barley,0,now).isEmpty(),"pitcher manufactured soaking bowl");
        h.succeed();
    }
    @GameTest(template=TEMPLATE)
    public static void overworldDeadlineIsImmutableAcrossOtherDimensionContainerAndPlayerSave(GameTestHelper h) {
        var level=h.getLevel();var player=ManagedResourceTestPlayers.survival(level,"BakingRestSave");
        try {
            player.getInventory().clearContent();var dough=new ItemStack(ItemRegistry.DOUGH.get());
            long now=level.getServer().overworld().getGameTime();BakingState.resting(BakingState.Kind.DOUGH,Grain.RYE,now).write(dough);
            player.getInventory().setItem(7,dough);var savedPlayer=new CompoundTag();player.saveWithoutId(savedPlayer);
            var restored=new net.minecraft.server.level.ServerPlayer(level.getServer(),level,player.getGameProfile(),player.clientInformation());
            restored.load(savedPlayer);var recovered=restored.getInventory().getItem(7);
            h.assertTrue(ItemStack.matches(dough,recovered) && BakingState.read(recovered).orElseThrow().restUntil()==now+6000,"player save reset deadline");
            var other=level.getServer().getLevel(net.minecraft.world.level.Level.NETHER);
            h.assertTrue(other!=null,"nether fixture unavailable");
            var container=net.minecraft.core.NonNullList.withSize(9,ItemStack.EMPTY);container.set(3,recovered.copy());
            var tag=new CompoundTag();net.minecraft.world.ContainerHelper.saveAllItems(tag,container,other.registryAccess());
            var loaded=net.minecraft.core.NonNullList.withSize(9,ItemStack.EMPTY);net.minecraft.world.ContainerHelper.loadAllItems(tag,loaded,other.registryAccess());
            var state=BakingState.read(loaded.get(3)).orElseThrow();
            h.assertTrue(state.equals(BakingState.read(dough).orElseThrow()) && !state.ready(now+5999) && state.ready(now+6000),"dimension/container altered clock");
            h.assertTrue(level.getServer().getCommands().getDispatcher().parse("baking help",player.createCommandSourceStack().withPermission(0)).getReader().getRemainingLength()==0,"ordinary help unavailable");
        } finally {level.getServer().getPlayerList().remove(player);}
        h.succeed();
    }
    private static ArrayList<ItemStack> slots() {var slots=new ArrayList<ItemStack>();for(int i=0;i<37;i++) slots.add(ItemStack.EMPTY);return slots;}
    private static boolean same(List<ItemStack> a,List<ItemStack> b) {for(int i=0;i<a.size();i++) if(!ItemStack.matches(a.get(i),b.get(i))) return false;return true;}
}
