package com.seggellion.britannia_mod.gametest;

import com.seggellion.britannia_mod.baking.*;
import com.seggellion.britannia_mod.mill.*;
import com.seggellion.britannia_mod.registry.ItemRegistry;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder("britannia_flour_bags")
@PrefixGameTestTemplate(false)
public final class MaltBagDispatchGameTests {
    @GameTest(template="appliance_empty",batch="malt-nine",timeoutTicks=100)
    public static void nineSurvivalMaltStayUnprocessedAfterHoldAndFineModeHasNoRecipe(GameTestHelper h){
        var f=new MillPlacementGameTests.Fixture(h);var e=f.install(Direction.NORTH);e.contents.selectMode(MillMode.COARSE);
        var source=finishedMalt();source.setCount(9);f.owner.setItemInHand(InteractionHand.MAIN_HAND,source);
        var hit=new BlockHitResult(Vec3.atLowerCornerOf(f.root).add(.5,.5,0),Direction.NORTH,f.root,false);
        f.owner.gameMode.useItemOn(f.owner,f.level,source,InteractionHand.MAIN_HAND,hit);
        h.assertTrue(e.contents.storedCount()==9,"Nine-item dispatch did not insert paid malt");var held=new HeldMillTestDriver(h,f.owner,e);
        h.runAfterDelay(25,()->{try{
            h.assertTrue(e.contents.storedCount()==9&&!e.contents.busy()&&f.drops().isEmpty(),"Insufficient malt produced/consumed a bag");
            h.assertTrue(f.level.getRecipeManager().getRecipeFor(MillRecipes.TYPE.get(),new MillRecipeInput(java.util.List.of(finishedMalt().copyWithCount(10)),MillMode.FINE),f.level).isEmpty(),"Fine malt became flour");
            h.succeed();
        }finally{held.close();f.close();}});
    }
    @GameTest(template="appliance_empty",batch="malt-ten",timeoutTicks=200)
    public static void tenSurvivalMaltRequireOneHundredHeldTicksAndDispenseOneGritsBag(GameTestHelper h){paidBatch(h,10);}
    @GameTest(template="appliance_empty",batch="malt-eleven",timeoutTicks=200)
    public static void elevenSurvivalMaltLeaveOneAndDispenseOnlyOneGritsBag(GameTestHelper h){paidBatch(h,11);}
    private static void paidBatch(GameTestHelper h,int count){
        var f=new MillPlacementGameTests.Fixture(h);var e=f.install(Direction.NORTH);e.contents.selectMode(MillMode.COARSE);
        var source=finishedMalt();source.setCount(count);f.owner.setItemInHand(InteractionHand.MAIN_HAND,source);
        f.owner.gameMode.useItemOn(f.owner,f.level,source,InteractionHand.MAIN_HAND,new BlockHitResult(Vec3.atLowerCornerOf(f.root).add(.5,.5,0),Direction.NORTH,f.root,false));
        h.assertTrue(e.contents.storedCount()==count&&f.owner.getMainHandItem().isEmpty(),"Survival malt payment dispatch");
        var held=new HeldMillTestDriver(h,f.owner,e);boolean[] saw99={false},done={false};
        h.onEachTick(()->{if(done[0])return;try{
            if(e.contents.job().map(j->j.elapsed()==99).orElse(false)){saw99[0]=true;h.assertTrue(f.drops().isEmpty()&&e.contents.output().isEmpty(),"Grits before100 eligible ticks");}
            var bags=f.drops().stream().filter(s->s.is(ItemRegistry.GRIST_BAG.get())).toList();
            if(!bags.isEmpty()){
                h.assertTrue(saw99[0]&&bags.size()==1&&bags.getFirst().getCount()==1&&e.contents.storedCount()==count-10&&!e.contents.busy()&&e.contents.output().isEmpty(),"Malt10/11 automatic one-bag accounting");
                h.assertTrue(bags.getFirst().get(DataComponents.CUSTOM_DATA).copyTag().getInt("QualityScore")==73,"Survival quality lost in grits");done[0]=true;held.close();f.close();h.succeed();
            }
        }catch(Throwable failure){done[0]=true;held.close();f.close();throw failure;}});
    }
    /** The exact completion/extraction factory, including a survival bowl's provenance. */
    static ItemStack finishedMalt() {
        var bowl=new ItemStack(ItemRegistry.SOAKING_BARLEY_BOWL.get());
        BakingState.resting(BakingState.Kind.BARLEY_BOWL,Grain.BARLEY,100).withHeat(1200).write(bowl);
        var data=bowl.get(DataComponents.CUSTOM_DATA).copyTag();data.putInt("QualityScore",73);
        data.putString("FruitRegionName","Minoc");bowl.set(DataComponents.CUSTOM_DATA,CustomData.of(data));
        var outputs=BakingOvenService.outputs(bowl);
        if(outputs.size()!=2 || !outputs.get(0).is(ItemRegistry.MALTED_BARLEY.get()) || !outputs.get(1).is(ItemRegistry.EMPTY_BOWL.get()))throw new AssertionError("Survival malting outputs");
        return outputs.getFirst();
    }
    @GameTest(template="appliance_empty",batch="malt-dispatch",timeoutTicks=100)
    public static void survivalMaltClickReachesMillInsteadOfGenericSetDown(GameTestHelper h) {
        try(var f=new MillPlacementGameTests.Fixture(h)) {
            var e=f.install(Direction.NORTH);e.contents.selectMode(MillMode.COARSE);
            var malt=finishedMalt();malt.setCount(10);f.owner.setItemInHand(InteractionHand.MAIN_HAND,malt);
            h.assertTrue(MillContents.kind(malt).orElseThrow().equals("malted_barley"),"Survival identity classification");
            h.assertTrue(f.level.getRecipeManager().getRecipeFor(MillRecipes.TYPE.get(),new MillRecipeInput(java.util.List.of(malt),MillMode.COARSE),f.level).isPresent(),"Survival component recipe match");
            var hit=new BlockHitResult(Vec3.atLowerCornerOf(f.root).add(.5,.5,0),Direction.NORTH,f.root,false);
            var identity=net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(malt.getItem());var provenance=malt.get(DataComponents.CUSTOM_DATA);
            var result=f.owner.gameMode.useItemOn(f.owner,f.level,malt,InteractionHand.MAIN_HAND,hit);
            System.out.println("MALT_DISPATCH actual_id="+identity+" stored="+e.contents.storedCount()+" held="+f.owner.getMainHandItem().getCount()+" result="+result+" survival_provenance="+provenance);
            h.assertTrue(e.contents.storedCount()==10 && f.owner.getMainHandItem().isEmpty(),"Generic placement intercepted the real malt click before mill input");
            h.succeed();
        }
    }
}
