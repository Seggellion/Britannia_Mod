package com.seggellion.britannia_mod.gametest;

import com.seggellion.britannia_mod.appliance.*;
import com.seggellion.britannia_mod.baking.*;
import com.seggellion.britannia_mod.bowlpreparation.BowlEmptyingPressState;
import com.seggellion.britannia_mod.mill.*;
import com.seggellion.britannia_mod.registry.ItemRegistry;
import com.seggellion.britannia_mod.structure.*;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.*;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.gametest.*;

/** One paid mill bag, twenty real preparations, actual rest/heat clocks and twenty finished loaves. */
@GameTestHolder("britannia_baking_bread")
@PrefixGameTestTemplate(false)
public final class BakingBreadLoopGameTests {
    @GameTest(template="appliance_empty",timeoutTicks=9000,skyAccess=true,batch="baking-bread-full-timers")
    public static void tenSheavesOneBagTwentyDoughAndTwentyGoldenLoaves(GameTestHelper h) {
        var f=new Loop(h);f.guard(f::prepare);
        // Remote fixture tickets must reach block-ticking status before counting eligible work.
        h.runAfterDelay(5,()->f.guard(()->{
        f.activate();
        h.runAfterDelay(105,()->f.guard(()->check(f.now()==f.millStarted+99 && f.mill.contents.output().isEmpty() && f.mill.contents.job().map(j->j.elapsed()).orElse(-1)==99,
                "bread mill timing: clock="+(f.now()-f.millStarted)+" elapsed="+f.mill.contents.job().map(j->j.elapsed()).orElse(-1)+" output="+f.mill.contents.output()+" forced="+f.level.getForcedChunks().size())));
        h.runAfterDelay(106,()->f.guard(()->{
            f.mix();
            h.runAfterDelay(400,()->f.guard(()->check(f.unloaded && f.oldChest.isRemoved() && f.absent(),"bread storage did not physically unload")));
            h.runAfterDelay(5999,()->f.guard(()->check(f.now()==f.restStarted+5999 && !BakingState.read(f.sample).orElseThrow().ready(f.now()),"bread rest early")));
            h.runAfterDelay(6000,()->f.guard(()->{
                f.bake();
                h.runAfterDelay(2399,()->f.guard(()->f.checkHeat(2399)));
                h.runAfterDelay(2400,()->f.guard(()->{f.finish();f.close();h.succeed();}));
            }));
        }));
        }));
    }
    private static void check(boolean value,String message) {if(!value) throw new GameTestAssertException(message);}
    private static final class Loop implements AutoCloseable {
        final GameTestHelper h;final ServerLevel level;final BlockPos base=new BlockPos(640008,90,640008),storage=new BlockPos(740008,90,740008);
        final List<ApplianceStructures.Installation> ovens=new ArrayList<>();final List<ChunkPos> tickets=new ArrayList<>();
        final List<BakingContentBlockEntity> foods=new ArrayList<>();final UUID owner=UUID.randomUUID();
        HeldMillTestDriver held;StructureRecord house;ServerPlayer player;MillStructures.Installation mill;ChestBlockEntity oldChest;ItemStack sample;long millStarted,restStarted,heatStarted;boolean unloaded,closed;
        Loop(GameTestHelper h) {this.h=h;level=h.getLevel();NeoForge.EVENT_BUS.register(this);}
        long now() {return level.getServer().overworld().getGameTime();}
        void guard(Runnable r) {try {r.run();} catch(RuntimeException e) {close();throw e;}}
        @SubscribeEvent public void unload(ChunkEvent.Unload e) {if(e.getLevel()==level && e.getChunk().getPos().equals(new ChunkPos(storage))) unloaded=true;}
        boolean absent() {return level.getChunkSource().getChunkNow(storage.getX()>>4,storage.getZ()>>4)==null;}
        void connect() {player=ManagedResourceTestPlayers.survival(level,"bread-loop-owner",owner);player.setGameMode(GameType.ADVENTURE);SurvivalZoneHandler.applyTo(player);}
        void prepare() {
            // Only disposable fixture machines have explicit test tickets; storage has none.
            for(int x=(base.getX()-4)>>4;x<=(base.getX()+172)>>4;x++) for(int z=(base.getZ()-5)>>4;z<=(base.getZ()+5)>>4;z++) {
                level.getChunk(x,z);check(!level.getForcedChunks().contains(ChunkPos.asLong(x,z)),"existing ticket");level.setChunkForced(x,z,true);tickets.add(new ChunkPos(x,z));
            }
            connect();player.getInventory().clearContent();var box=new AABB(Vec3.atLowerCornerOf(base.offset(-4,-1,-5)),Vec3.atLowerCornerOf(base.offset(173,9,6)));
            house=new StructureRecord(owner,box,box,UUID.randomUUID(),"small","BREAD_LOOP_TEST",null,0,level.dimension());StructureRegionManager.registerStructure(house);
            for(int i=0;i<20;i++) {
                var p=base.offset(i*8,0,0);for(int x=-2;x<=2;x++) for(int z=-2;z<=2;z++) {check(level.isEmptyBlock(p.offset(x,-1,z)),"occupied support");level.setBlock(p.offset(x,-1,z),Blocks.STONE.defaultBlockState(),Block.UPDATE_ALL);}
                support(p);player.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(ApplianceRegistry.DEEDS.get(i%2==0?ApplianceVariant.COBBLESTONE_OVEN:ApplianceVariant.SANDSTONE_OVEN).get()));
                check(ApplianceService.requestPlacement(player,p.below()),"oven placement "+i);ovens.add(ApplianceStructures.get(level).at(p));
            }
            var p=base.offset(168,0,0);for(int x=0;x<2;x++) for(int z=0;z<3;z++) level.setBlock(p.offset(x,-1,z),Blocks.STONE.defaultBlockState(),Block.UPDATE_ALL);
            support(p);player.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(MillRegistry.DEED.get()));check(MillService.requestPlacement(player,p.below()),"bread mill placement");mill=MillStructures.get(level).at(p);
            player.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.WHEAT,10));MillService.interact(player,p,Vec3.atCenterOf(p));check(player.getMainHandItem().isEmpty(),"bread mill input payment");
            level.getChunk(storage);for(var c:List.of(storage,storage.offset(2,0,0))) {check(level.isEmptyBlock(c),"occupied storage");level.setBlock(c.below(),Blocks.STONE.defaultBlockState(),Block.UPDATE_ALL);level.setBlock(c,Blocks.CHEST.defaultBlockState(),Block.UPDATE_ALL);}
            oldChest=chest(0);chest(0).setItem(21,new ItemStack(ItemRegistry.EMPTY_BOWL.get(),20));
            for(int i=0;i<10;i++) {var water=new ItemStack(ItemRegistry.PITCHER_EMPTY.get());WaterPortions.write(water,2);chest(2).setItem(i,water);}chest(0).setChanged();chest(2).setChanged();
        }
        ChestBlockEntity chest(int dx) {return (ChestBlockEntity)level.getBlockEntity(storage.offset(dx,0,0));}
        void activate() {held=new HeldMillTestDriver(h,player,mill);millStarted=now()+6;}
        void support(BlockPos root) {player.setPos(root.getX()+.5,root.getY(),root.getZ()-2);player.lookAt(EntityAnchorArgument.Anchor.EYES,Vec3.atCenterOf(root.below()).relative(Direction.UP,.5));player.setOldPosAndRot();}
        BlockPos cavity(ApplianceStructures.Installation e) {return ApplianceCorrectedGeometry.cavity(e.root,e.facing,e.geometryVersion);}
        BlockHitResult aim(ApplianceStructures.Installation e,boolean food) {support(e.root);var c=cavity(e);player.lookAt(EntityAnchorArgument.Anchor.EYES,new Vec3(c.getX()+.5,c.getY()+(food?.12:.001),c.getZ()+.5));player.setOldPosAndRot();var ray=player.pick(player.blockInteractionRange(),1,false);check(ray instanceof BlockHitResult,"food ray");return (BlockHitResult)ray;}
        ItemStack take(Item item) {
            if(player.getMainHandItem().is(item)) {var s=player.getMainHandItem();player.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);return s;}
            if(player.getOffhandItem().is(item)) {var s=player.getOffhandItem();player.setItemInHand(InteractionHand.OFF_HAND,ItemStack.EMPTY);return s;}
            for(int i=0;i<36;i++) if(player.getInventory().getItem(i).is(item)) return player.getInventory().removeItemNoUpdate(i);
            return ItemStack.EMPTY;
        }
        void use() {BowlEmptyingPressState.release(player);player.gameMode.useItem(player,level,player.getMainHandItem(),InteractionHand.MAIN_HAND);BowlEmptyingPressState.release(player);}
        void mix() {
            held.close();var drops=level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,new AABB(mill.root).inflate(4),d->d.getItem().is(ItemRegistry.FLOUR.get()));check(drops.size()==1,"one automatically dispensed flour bag missing");var delivered=drops.getFirst();delivered.setPickUpDelay(0);delivered.playerTouch(player);check(delivered.isRemoved(),"delivered bag pickup");
            var bag=take(ItemRegistry.FLOUR.get());check(bag.getCount()==1 && BakingState.read(bag).orElseThrow().portions()==20 && mill.contents.empty(),"full paid bag accounting");
            player.setItemInHand(InteractionHand.MAIN_HAND,bag);check(FlourBagService.openHeld(player,InteractionHand.MAIN_HAND),"Explicitly open paid mill bag");
            bag=take(ItemRegistry.FLOUR.get());check(BakingState.read(bag).orElseThrow().opened()&&BakingState.read(bag).orElseThrow().portions()==20,"Opening consumed flour");chest(0).setItem(20,bag);
            for(int i=0;i<20;i++) {
                player.setItemInHand(InteractionHand.MAIN_HAND,chest(0).removeItemNoUpdate(20));player.setItemInHand(InteractionHand.OFF_HAND,chest(0).removeItem(21,1));use();
                var flour=take(ItemRegistry.FLOUR_BOWL.get());check(flour.getCount()==1,"scoop did not pay one flour bowl");chest(0).setItem(i,flour);bag=take(ItemRegistry.FLOUR.get());chest(0).setItem(20,bag);
                check(i==19?bag.isEmpty():BakingState.read(bag).orElseThrow().portions()==19-i,"bag not depleted20 times");
            }
            check(chest(0).getItem(21).isEmpty() && BakingHandRecipes.plan(player).isEmpty(),"extra scoop/bowl");restStarted=now();
            for(int i=0;i<20;i++) {
                player.setItemInHand(InteractionHand.MAIN_HAND,chest(0).removeItemNoUpdate(i));player.setItemInHand(InteractionHand.OFF_HAND,chest(2).removeItemNoUpdate(i/2));use();
                var dough=take(ItemRegistry.DOUGH.get());check(dough.getCount()==1 && BakingState.read(dough).orElseThrow().restUntil()==restStarted+6000,"paid dough/deadline");chest(0).setItem(i,dough);
                var pitcher=take(ItemRegistry.PITCHER_EMPTY.get());check(WaterPortions.read(pitcher).orElseThrow()==(i%2==0?1:0),"pitcher2→1→0");chest(2).setItem(i/2,pitcher);
                var returned=take(ItemRegistry.EMPTY_BOWL.get());check(returned.getCount()==1,"one original flour bowl return");var pile=chest(0).getItem(21);if(pile.isEmpty()) chest(0).setItem(21,returned);else pile.grow(returned.getCount());
            }
            check(chest(0).getItem(21).getCount()==20 && chest(0).getItem(20).isEmpty() && BakingHandRecipes.plan(player).isEmpty(),"20 portions/returns or21st mix");sample=chest(0).getItem(0).copy();
            chest(0).setChanged();chest(2).setChanged();level.getServer().getPlayerList().remove(player);player=null;level.getServer().saveEverything(false,true,true);
            System.out.println("BAKING_BREAD_LOOP rest_started="+restStarted+" paid_sheaves=10 flour_bags=1 dough=20 bowls=20 empty_pitchers=10");
        }
        void bake() {
            check(now()==restStarted+6000 && unloaded && absent(),"rest/unload clock");level.getChunk(storage);check(chest(0)!=oldChest && ItemStack.matches(chest(0).getItem(0),sample),"new storage BE/opaque payload");connect();check(player.getInventory().isEmpty(),"unexpected owner inventory");
            for(int i=0;i<20;i++) {
                var dough=chest(0).removeItemNoUpdate(i);check(BakingState.read(dough).orElseThrow().ready(now()),"dough unready6000");player.setItemInHand(InteractionHand.MAIN_HAND,dough);var e=ovens.get(i);
                player.gameMode.useItemOn(player,level,player.getMainHandItem(),InteractionHand.MAIN_HAND,aim(e,false));check(player.getMainHandItem().isEmpty() && level.getBlockEntity(cavity(e)) instanceof BakingContentBlockEntity,"paid native dough insertion "+i);foods.add((BakingContentBlockEntity)level.getBlockEntity(cavity(e)));
                var root=ApplianceService.controller(level,e);root.fuel.addTinder();player.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.FLINT_AND_STEEL));player.gameMode.useItemOn(player,level,player.getMainHandItem(),InteractionHand.MAIN_HAND,new BlockHitResult(Vec3.atCenterOf(e.root),e.facing,e.root,false));check(root.fuel.ignited(),"flint ignition with actual paid cooking content");player.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
            }
            chest(0).setChanged();heatStarted=now();System.out.println("BAKING_BREAD_LOOP heat_started="+heatStarted+" paid_loaves=20 actual_rest_ticks=6000");
        }
        void checkHeat(int ticks) {check(now()==heatStarted+ticks,"heat clock");for(var f:foods) {BakingOvenService.settle(f);check(BakingState.read(f.payload()).orElseThrow().heatedTicks()==ticks,"loaf heat "+ticks);}}
        void finish() {
            checkHeat(2400);level.getChunk(storage);for(int i=0;i<20;i++) {var e=ovens.get(i);check(BakingOvenService.extract(player,foods.get(i),aim(e,true)),"golden extraction "+i);var loaf=take(ItemRegistry.STAGED_LOAF.get());check(loaf.getCount()==1 && BakingState.read(loaf).orElseThrow().breadStage()==4 && BakingState.read(loaf).orElseThrow().edible(),"one golden loaf");chest(0).setItem(i,loaf);}
            check(chest(0).getItem(21).getCount()==20 && mill.contents.empty(),"lost original bowls or duplicate mill payout");for(int i=0;i<10;i++) check(WaterPortions.read(chest(2).getItem(i)).orElseThrow()==0,"water gained");
            check(BakingInventoryPlan.snapshot(player).stream().allMatch(ItemStack::isEmpty),"leftover duplicated bread ingredient");chest(0).setChanged();
            System.out.println("BAKING_BREAD_LOOP PASS paid_sheaves=10 bags=1 flour=20 dough=20 golden_loaves=20 returned_bowls=20 retained_empty_pitchers=10 mill_ticks=100 rest_ticks=6000 heat_ticks=2400");
        }
        @Override public void close() {
            if(closed) return;closed=true;if(held!=null)held.close();NeoForge.EVENT_BUS.unregister(this);if(player!=null) {BowlEmptyingPressState.release(player);level.getServer().getPlayerList().remove(player);player=null;}
            for(var e:ovens) {ApplianceStructures.get(level).remove(e);for(var row:e.cells.entrySet()) ApplianceRoofAdapter.restore(level,row.getKey(),row.getValue().original(),row.getValue().roofData());}
            if(mill!=null) {MillStructures.get(level).remove(mill);for(var p:MillGeometry.cells(mill.root,mill.facing)) level.setBlock(p,Blocks.AIR.defaultBlockState(),Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE|Block.UPDATE_SUPPRESS_DROPS);}
            if(house!=null) StructureRegionManager.unregisterStructure(house);for(var c:tickets) level.setChunkForced(c.x,c.z,false);
        }
    }
}
