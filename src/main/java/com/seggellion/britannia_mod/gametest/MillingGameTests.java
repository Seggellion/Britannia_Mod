package com.seggellion.britannia_mod.gametest;

import com.seggellion.britannia_mod.baking.BakingInventoryPlan;
import com.seggellion.britannia_mod.baking.BakingState;
import com.seggellion.britannia_mod.baking.Grain;
import com.seggellion.britannia_mod.mill.*;
import com.seggellion.britannia_mod.registry.ItemRegistry;
import com.seggellion.britannia_mod.structure.StructureRecord;
import com.seggellion.britannia_mod.structure.StructureRegionManager;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("britannia_grain")
@PrefixGameTestTemplate(false)
public final class MillingGameTests {
    private static final String TEMPLATE="service_npc_spawn_test_empty";
    private MillingGameTests() {}
    static ItemStack sheaf(Grain grain,int count) {
        Item item=grain==Grain.WHEAT || grain==Grain.BRITANNIA_WHEAT?Items.WHEAT:
                BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("britannia_mod",grain.id()));
        var stack=new ItemStack(item,count);
        if(grain==Grain.BRITANNIA_WHEAT) {var tag=new CompoundTag();tag.putString("CropId","wheat");stack.set(DataComponents.CUSTOM_DATA,CustomData.of(tag));}
        return stack;
    }
    @GameTest(template=TEMPLATE,batch="grain-milling-data",timeoutTicks=200)
    public static void thirteenLoadedRecipesKeepExactCountsModesSpeciesAndCapturedResults(GameTestHelper h) {
        var level=h.getLevel();var manager=level.getRecipeManager();
        h.assertTrue(manager.getAllRecipesFor(MillRecipes.TYPE.get()).size()==13,"exactly thirteen datapack recipes must load");
        for(var holder:manager.getAllRecipesFor(MillRecipes.TYPE.get())) {
            var recipe=holder.value();
            var ingredient=recipe.input().equals("malted_barley")?new ItemStack(ItemRegistry.MALTED_BARLEY.get(),11)
                    :sheaf(Grain.byId(recipe.input()).orElseThrow(),11);
            var contents=new MillContents();if(recipe.mode()==MillMode.COARSE) contents.toggle();
            h.assertTrue(contents.insert(ingredient)==11,"recipe ingredient identity");
            var paid=contents.previewBatch();var input=new MillRecipeInput(paid,recipe.mode());
            h.assertTrue(recipe.matches(input,level) && recipe.count()==10 && recipe.duration()==100,"ten/100 contract");
            var output=recipe.assemble(input,level.registryAccess());
            h.assertTrue(contents.begin(holder.id(),recipe.mode(),paid,output,1),"escrow start");
            h.assertTrue(MillingRecipe.validSnapshot(contents.job().orElseThrow()),"captured result domain");
            for(int i=0;i<99;i++) contents.advanceEligibleTick();
            h.assertTrue(contents.output().isEmpty(),"early recipe output");contents.advanceEligibleTick();
            h.assertTrue(ItemStack.matches(output,contents.output()) && contents.output().getCount()==1 && contents.storedCount()==1,"one paid bag/remainder");
            if(recipe.mode()==MillMode.FINE) {
                var state=BakingState.read(contents.output()).orElseThrow();
                h.assertTrue(state.portions()==20 && state.grain()==Grain.byId(recipe.input()).orElseThrow(),"full twenty-portion species bag");
            } else h.assertTrue(!contents.output().getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag().contains(BakingState.KEY),"coarse bag became bread portions");
        }
        h.assertTrue(manager.getRecipeFor(MillRecipes.TYPE.get(),new MillRecipeInput(List.of(new ItemStack(ItemRegistry.MALTED_BARLEY.get(),10)),MillMode.FINE),level).isEmpty(),"fine malt must refuse");
        var raw=manager.getRecipeFor(MillRecipes.TYPE.get(),new MillRecipeInput(List.of(sheaf(Grain.BARLEY,10)),MillMode.COARSE),level).orElseThrow();
        h.assertTrue(raw.value().getResultItem(level.registryAccess()).is(ItemRegistry.CRACKED_GRAIN_BAGS.get(Grain.BARLEY).get()),"raw barley substituted for malt");
        h.assertTrue(manager.getRecipeFor(MillRecipes.TYPE.get(),new MillRecipeInput(List.of(sheaf(Grain.WHEAT,5),sheaf(Grain.BARLEY,5)),MillMode.FINE),level).isEmpty(),"mixed grains accepted");
        for(String excluded:List.of("rice","mustard","beans","flax","nightshade","sorghum","quinoa")) {
            var item=BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("britannia_mod",excluded));
            if(item!=Items.AIR) h.assertTrue(manager.getRecipeFor(MillRecipes.TYPE.get(),new MillRecipeInput(List.of(new ItemStack(item,10)),MillMode.FINE),level).isEmpty(),"excluded input "+excluded);
        }
        expectReject(h,()->new MillingRecipe("wheat",MillMode.FINE,1,100,new ItemStack(ItemRegistry.FLOUR.get())),"one-input recipe");
        expectReject(h,()->new MillingRecipe("wheat",MillMode.FINE,10,99,new ItemStack(ItemRegistry.FLOUR.get())),"short duration");
        expectReject(h,()->new MillingRecipe("barley",MillMode.COARSE,10,100,new ItemStack(ItemRegistry.GRIST_BAG.get())),"raw grist result");
        h.succeed();
    }
    private static void expectReject(GameTestHelper h,Runnable action,String label) {
        boolean rejected=false;try {action.run();} catch(IllegalArgumentException expected) {rejected=true;}
        h.assertTrue(rejected,"recipe accepted "+label);
    }

    @GameTest(template=TEMPLATE,batch="grain-milling-live",timeoutTicks=180)
    public static void liveTicksNinetyNineAndOneHundredSurviveRecipeRemovalAndTwoAuthorizedCollectors(GameTestHelper h) {
        var f=new MillPlacementGameTests.Fixture(h);var e=f.install(Direction.NORTH);
        var guest=ManagedResourceTestPlayers.survival(f.level,"MillingOwnerB");guest.setPos(f.owner.getX(),f.owner.getY(),f.owner.getZ());
        var ops=f.level.getServer().getPlayerList().getOps();var previous=ops.get(f.owner.getGameProfile());
        var manager=f.level.getRecipeManager();var originalRecipes=List.copyOf(manager.getRecipes());
        Runnable cleanup=()->{
            manager.replaceRecipes(originalRecipes);
            if(previous==null) ops.remove(f.owner.getGameProfile());else ops.add(previous);
            f.level.getServer().getPlayerList().remove(guest);f.close();
        };
        try {
            f.owner.setItemInHand(InteractionHand.MAIN_HAND,sheaf(Grain.WHEAT,10));
            MillService.interact(f.owner,f.root,Vec3.atCenterOf(f.root));
            h.assertTrue(MillService.activate(f.owner,e,f.root),"native service activation refused");
            var captured=e.contents.job().orElseThrow().result();
            h.assertTrue(e.contents.job().orElseThrow().elapsed()==0 && e.contents.output().isEmpty(),"tick-zero output");
            h.assertTrue(!MillService.activate(f.owner,e,f.root),"repeated activation");
            f.owner.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.WHEAT));MillService.interact(f.owner,f.root,Vec3.atCenterOf(f.root));
            h.assertTrue(f.owner.getMainHandItem().getCount()==1 && !e.contents.toggle() && e.contents.firstInput().isEmpty(),"busy mutation/payment");
            f.owner.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
            h.assertTrue(MillService.redeedRefusal(f.level,f.owner,e,f.root).isPresent(),"busy redeed");
            // Existing authority permits the admin creator and the current house owner independently.
            ops.add(new net.minecraft.server.players.ServerOpListEntry(f.owner.getGameProfile(),2,false));
            StructureRegionManager.registerStructure(new StructureRecord(guest.getUUID(),f.house.getStructureBox(),f.house.getFullBox(),
                    f.house.getHouseUuid(),"small","MILL_TEST",null,0,f.level.dimension()));
            h.runAfterDelay(99,()->{
                try {
                    h.assertTrue(e.contents.job().orElseThrow().elapsed()==99 && e.contents.output().isEmpty(),"real tick99 boundary");
                    var restored=MillContents.load(e.contents.save(f.level.registryAccess()),f.level.registryAccess());
                    h.assertTrue(restored.job().orElseThrow().elapsed()==99 && ItemStack.matches(captured,restored.job().orElseThrow().result()),"saved tick99 snapshot");
                    manager.replaceRecipes(List.of()); // The in-flight job must not consult the new recipe set.
                    h.runAfterDelay(1,()->{
                        try {
                            h.assertTrue(!e.contents.busy() && ItemStack.matches(captured,e.contents.output()),"real tick100 snapshot payout");
                            h.assertTrue(!MillService.activate(f.owner,e,f.root),"occupied output accepted start");
                            guest.setShiftKeyDown(true);MillService.interact(guest,f.root,Vec3.atCenterOf(f.root));
                            f.owner.setShiftKeyDown(true);MillService.interact(f.owner,f.root,Vec3.atCenterOf(f.root));
                            int bags=BakingInventoryPlan.snapshot(guest).stream().filter(s->s.is(ItemRegistry.FLOUR.get())).mapToInt(ItemStack::getCount).sum()+f.count(ItemRegistry.FLOUR.get());
                            h.assertTrue(bags==1 && e.contents.empty(),"two collectors duplicated or lost the one result");
                            h.assertTrue(BakingState.read(guest.getMainHandItem()).orElseThrow().portions()==20,"delivered bag portions");
                            h.succeed();
                        } finally {cleanup.run();}
                    });
                } catch(Throwable failure) {cleanup.run();throw failure;}
            });
        } catch(Throwable failure) {cleanup.run();throw failure;}
    }

    @GameTest(template=TEMPLATE,batch="grain-milling-damage",timeoutTicks=150)
    public static void interruptedJobRefundsExactEscrowAndNoUnearnedCapturedResult(GameTestHelper h) {
        var f=new MillPlacementGameTests.Fixture(h);var e=f.install(Direction.NORTH);
        var paid=sheaf(Grain.WHEAT,10);var data=new CompoundTag();data.putString("PaidProof","unfinished exact source");data.putInt("QualityScore",87);paid.set(DataComponents.CUSTOM_DATA,CustomData.of(data));
        f.owner.setItemInHand(InteractionHand.MAIN_HAND,paid.copy());MillService.interact(f.owner,f.root,Vec3.atCenterOf(f.root));
        h.assertTrue(MillService.activate(f.owner,e,f.root),"job activation");
        for(int i=0;i<30;i++) e.contents.advanceEligibleTick();
        var veto=new MillPlacementGameTests.DropVeto(f.level,new AABB(f.root).inflate(4));NeoForge.EVENT_BUS.register(veto);
        var replacement=MillGeometry.cell(f.root,e.facing,17);f.level.setBlock(replacement,Blocks.DIAMOND_BLOCK.defaultBlockState(),Block.UPDATE_ALL);
        h.runAfterDelay(3,()->{
            try {
                h.assertTrue(e.contents.empty() && e.owed().size()==2,"refund ownership");
                h.assertTrue(e.owed().stream().anyMatch(s->ItemStack.matches(paid,s)) && e.owed().stream().noneMatch(s->s.is(ItemRegistry.FLOUR.get())),"unfinished escrow became flour or lost components");
                var restored=MillStructures.load(MillStructures.get(f.level).save(new CompoundTag(),f.level.registryAccess()),f.level.registryAccess());
                h.assertTrue(!restored.quarantined() && restored.byId(e.id).owed().stream().anyMatch(s->ItemStack.matches(paid,s)),"pending refund save/load");
            } catch(Throwable failure) {NeoForge.EVENT_BUS.unregister(veto);f.close();throw failure;}
            NeoForge.EVENT_BUS.unregister(veto);MillService.chunkLoaded(f.level,new ChunkPos(f.root));
            h.runAfterDelay(3,()->{
                try {
                    h.assertTrue(f.drops().stream().anyMatch(s->ItemStack.matches(paid,s)),"exact paid refund");
                    h.assertTrue(f.drops().stream().filter(s->s.is(MillRegistry.DEED.get())).mapToInt(ItemStack::getCount).sum()==1,"one interrupted-job deed");
                    h.assertTrue(f.drops().stream().noneMatch(s->s.is(ItemRegistry.FLOUR.get())) && f.level.getBlockState(replacement).is(Blocks.DIAMOND_BLOCK),"unearned result or foreign deletion");
                    h.succeed();
                } finally {f.close();}
            });
        });
    }

    @GameTest(template=TEMPLATE,batch="grain-milling-unload",timeoutTicks=150)
    public static void unloadNotificationsPauseUntilLoadAndRepeatedWakeupsCannotAdvanceOneTickTwice(GameTestHelper h) {
        var f=new MillPlacementGameTests.Fixture(h);var e=f.install(Direction.NORTH);
        f.owner.setItemInHand(InteractionHand.MAIN_HAND,sheaf(Grain.WHEAT,10));MillService.interact(f.owner,f.root,Vec3.atCenterOf(f.root));
        h.assertTrue(MillService.activate(f.owner,e,f.root),"activation before unload notification");
        var chunk=new ChunkPos(MillGeometry.cell(f.root,e.facing,17));MillService.chunkUnloaded(f.level,chunk);
        h.runAfterDelay(5,()->{
            try {
                h.assertTrue(e.contents.job().orElseThrow().elapsed()==0 && e.contents.output().isEmpty(),"unloading chunk still advanced");
                h.assertTrue(((MillBlockEntity)f.level.getBlockEntity(f.root)).getUpdateTag(f.level.registryAccess()).getBoolean("Paused"),"paused tracking state");
                MillService.chunkLoaded(f.level,chunk);
                for(int i=0;i<20;i++) for(var member:MillGeometry.cells(f.root,e.facing)) MillService.scheduledTick(f.level,member);
                h.assertTrue(e.contents.job().orElseThrow().elapsed()==1,"duplicate same-tick wakeup advanced work");
                h.runAfterDelay(1,()->{
                    try {h.assertTrue(e.contents.job().orElseThrow().elapsed()==2,"normal loaded tick did not resume");h.succeed();}
                    finally {f.close();}
                });
            } catch(Throwable failure) {f.close();throw failure;}
        });
    }
}
