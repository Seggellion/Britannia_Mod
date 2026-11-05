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
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Actual running game-time rest and heat; no clock mutation or accelerated production tick loop. */
@GameTestHolder("britannia_baking")
@PrefixGameTestTemplate(false)
public final class BakingLongLoopGameTests {
    private BakingLongLoopGameTests() {}
    @GameTest(template="appliance_empty",timeoutTicks=7700,batch="baking-full-timers",skyAccess=true)
    public static void tenPaidBarleyBowlsRestUnloadedDryFor1200TicksAndMillOneGrist(GameTestHelper h) {
        var f=new Loop(h);
        f.guarded(()->f.prepare());
        h.runAfterDelay(400,()->f.guarded(()->check(f.unloaded && f.oldChest.isRemoved() && f.absentStorage(),"storage did not physically unload")));
        h.runAfterDelay(5999,()->f.guarded(()->{
            check(f.level.getServer().overworld().getGameTime()==f.restStarted+5999,"rest clock drift");
            check(f.absentStorage() && !BakingState.read(f.savedDough).orElseThrow().ready(f.now()) && !BakingState.read(f.savedBarley).orElseThrow().ready(f.now()),"rest ready before6000");
        }));
        h.runAfterDelay(6000,()->f.guarded(()->{
            f.dry();
            h.runAfterDelay(1199,()->f.guarded(f::partial));
            h.runAfterDelay(1200,()->f.guarded(()->{
                f.extractAndMill();
                h.runAfterDelay(105,()->f.guarded(()->check(f.mill.contents.output().isEmpty() && f.mill.contents.job().orElseThrow().elapsed()==99,"grist early at99")));
                h.runAfterDelay(106,()->f.guarded(()->{f.finish();f.close();h.succeed();}));
            }));
        }));
    }
    private static void check(boolean value,String message) {if(!value) throw new GameTestAssertException(message);}
    private static final class Loop implements AutoCloseable {
        final GameTestHelper h;final ServerLevel level;final BlockPos base=new BlockPos(430008,90,430008),storage=new BlockPos(530008,90,530008);
        final List<ApplianceStructures.Installation> ovens=new ArrayList<>();final List<ChunkPos> tickets=new ArrayList<>();
        final UUID ownerId=UUID.randomUUID();final List<BakingContentBlockEntity> foods=new ArrayList<>();
        HeldMillTestDriver held;ServerPlayer player;StructureRecord house;ChestBlockEntity oldChest;ItemStack savedDough,savedBarley;long restStarted,heatStarted;
        boolean unloaded,closed;MillStructures.Installation mill;
        Loop(GameTestHelper h) {this.h=h;level=h.getLevel();NeoForge.EVENT_BUS.register(this);}
        long now() {return level.getServer().overworld().getGameTime();}
        void guarded(Runnable operation) {try {operation.run();} catch(RuntimeException failure) {close();throw failure;}}
        @SubscribeEvent public void unloaded(ChunkEvent.Unload event) {if(event.getLevel()==level && event.getChunk().getPos().equals(new ChunkPos(storage))) unloaded=true;}
        boolean absentStorage() {return level.getChunkSource().getChunkNow(storage.getX()>>4,storage.getZ()>>4)==null;}
        void connect() {
            player=ManagedResourceTestPlayers.survival(level,"baking-long-owner",ownerId);player.setGameMode(GameType.ADVENTURE);
            var box=new AABB(Vec3.atLowerCornerOf(base.offset(-4,-1,-5)),Vec3.atLowerCornerOf(base.offset(97,9,6)));
            house=new StructureRecord(ownerId,box,box,UUID.nameUUIDFromBytes(("baking-loop-"+ownerId).getBytes(java.nio.charset.StandardCharsets.UTF_8)),"small","BAKING_LONG_TEST",null,0,level.dimension());
            StructureRegionManager.registerStructure(house);SurvivalZoneHandler.applyTo(player);
        }
        void prepare() {
            // Explicit disposable-fixture tickets keep only the ten ovens loaded, never the storage.
            // Production baking/milling never calls setChunkForced or adds any chunk ticket.
            for(int x=(base.getX()-4)>>4;x<=(base.getX()+96)>>4;x++) for(int z=(base.getZ()-5)>>4;z<=(base.getZ()+5)>>4;z++) {
                level.getChunk(x,z);check(!level.getForcedChunks().contains(ChunkPos.asLong(x,z)),"fixture would replace owner chunk ticket");
                level.setChunkForced(x,z,true);tickets.add(new ChunkPos(x,z));
            }
            connect();player.getInventory().clearContent();
            for(int slot=0;slot<10;slot++) {
                var root=base.offset(8*slot,0,0);
                for(int x=-2;x<=2;x++) for(int z=-2;z<=2;z++) {var p=root.offset(x,-1,z);check(level.isEmptyBlock(p),"occupied fixture support");level.setBlock(p,Blocks.STONE.defaultBlockState(),Block.UPDATE_ALL);}
                stand(root);player.lookAt(EntityAnchorArgument.Anchor.EYES,Vec3.atCenterOf(root.below()).relative(Direction.UP,.5));player.setOldPosAndRot();
                player.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(ApplianceRegistry.DEEDS.get(slot%2==0?ApplianceVariant.COBBLESTONE_OVEN:ApplianceVariant.SANDSTONE_OVEN).get()));
                check(ApplianceService.requestPlacement(player,root.below()),"paid oven fixture placement "+slot);ovens.add(ApplianceStructures.get(level).at(root));
            }
            level.getChunk(storage);check(level.isEmptyBlock(storage) && level.getBlockEntity(storage)==null,"storage already occupied");
            level.setBlock(storage.below(),Blocks.STONE.defaultBlockState(),Block.UPDATE_ALL);level.setBlock(storage,Blocks.CHEST.defaultBlockState(),Block.UPDATE_ALL);
            oldChest=(ChestBlockEntity)level.getBlockEntity(storage);restStarted=now();
            player.getInventory().clearContent();player.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(ItemRegistry.BARLEY.get(),10));
            player.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(ItemRegistry.BOWL_OF_WATER.get(),10));
            for(int i=0;i<10;i++) prepareHands();
            int moved=0;
            for(int i=0;i<36;i++) if(player.getInventory().getItem(i).is(ItemRegistry.SOAKING_BARLEY_BOWL.get())) oldChest.setItem(moved++,player.getInventory().removeItemNoUpdate(i));
            check(moved==10 && player.getOffhandItem().isEmpty() && player.getInventory().countItem(ItemRegistry.EMPTY_BOWL.get())==0,"ten soaking payments/bowl accounting");
            savedBarley=oldChest.getItem(0).copy();
            player.setItemInHand(InteractionHand.MAIN_HAND,oldChest.removeItemNoUpdate(0));
            check(!BakingOvenService.insert(player,cavity(ovens.getFirst()),aim(ovens.getFirst(),false)) && player.getMainHandItem().is(ItemRegistry.SOAKING_BARLEY_BOWL.get()),"unready barley dried");
            oldChest.setItem(0,player.getMainHandItem());player.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(ItemRegistry.FLOUR.get()));
            check(FlourBagService.openHeld(player,InteractionHand.MAIN_HAND),"Explicit flour opening before preparation");
            player.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(ItemRegistry.EMPTY_BOWL.get()));prepareHands();
            oldChest.setItem(11,player.getMainHandItem());player.setItemInHand(InteractionHand.MAIN_HAND,player.getOffhandItem());
            var pitcher=new ItemStack(ItemRegistry.PITCHER_EMPTY.get());WaterPortions.write(pitcher,2);player.setItemInHand(InteractionHand.OFF_HAND,pitcher);prepareHands();
            savedDough=player.getMainHandItem().copy();oldChest.setItem(10,player.getMainHandItem());player.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
            oldChest.setItem(12,player.getOffhandItem());player.setItemInHand(InteractionHand.OFF_HAND,ItemStack.EMPTY);
            for(int i=0;i<36;i++) if(player.getInventory().getItem(i).is(ItemRegistry.EMPTY_BOWL.get())) oldChest.setItem(13,player.getInventory().removeItemNoUpdate(i));
            check(BakingState.read(oldChest.getItem(11)).orElseThrow().portions()==19 && WaterPortions.read(oldChest.getItem(12)).orElseThrow()==1,"stored partial flour/pitcher");
            oldChest.setChanged();BowlEmptyingPressState.release(player);level.getServer().getPlayerList().remove(player);player=null;level.getServer().saveEverything(false,true,true);
            System.out.println("BAKING_LONG_LOOP rest_started="+restStarted+" bowls=10 dough=1 flour_remaining=19 pitcher_remaining=1");
        }
        void prepareHands() {
            BowlEmptyingPressState.release(player);player.gameMode.useItem(player,level,player.getMainHandItem(),InteractionHand.MAIN_HAND);BowlEmptyingPressState.release(player);
        }
        BlockPos cavity(ApplianceStructures.Installation e) {return ApplianceCorrectedGeometry.cavity(e.root,e.facing,e.geometryVersion);}
        void stand(BlockPos root) {player.setPos(root.getX()+.5,root.getY(),root.getZ()-2);}
        BlockHitResult aim(ApplianceStructures.Installation e,boolean content) {
            stand(e.root);var p=cavity(e);player.lookAt(EntityAnchorArgument.Anchor.EYES,new Vec3(p.getX()+.5,p.getY()+(content?.12:.001),p.getZ()+.5));player.setOldPosAndRot();
            var hit=player.pick(player.blockInteractionRange(),1,false);check(hit instanceof BlockHitResult,"oven ray missed");return (BlockHitResult)hit;
        }
        void dry() {
            check(now()==restStarted+6000 && absentStorage() && unloaded,"running rest deadline/storage changed");
            level.getChunk(storage);var chest=(ChestBlockEntity)level.getBlockEntity(storage);check(chest!=oldChest,"old storage was never reloaded");
            check(ItemStack.matches(savedDough,chest.getItem(10)) && BakingState.read(chest.getItem(10)).orElseThrow().ready(now()) && WaterPortions.read(chest.getItem(12)).orElseThrow()==1
                    && BakingState.read(chest.getItem(11)).orElseThrow().portions()==19,"rest/storage changed paid components");
            connect();player.getInventory().clearContent();
            for(int slot=0;slot<10;slot++) {
                var bowl=chest.removeItemNoUpdate(slot);check(BakingState.read(bowl).orElseThrow().ready(now()),"barley not ready at6000");
                player.setItemInHand(InteractionHand.MAIN_HAND,bowl);var e=ovens.get(slot);
                check(BakingOvenService.insert(player,cavity(e),aim(e,false)),"ready barley insertion "+slot);
                foods.add((BakingContentBlockEntity)level.getBlockEntity(cavity(e)));
                var root=ApplianceService.controller(level,e);root.fuel.addTinder();player.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.FLINT_AND_STEEL));player.gameMode.useItemOn(player,level,player.getMainHandItem(),InteractionHand.MAIN_HAND,new BlockHitResult(Vec3.atCenterOf(e.root),e.facing,e.root,false));check(root.fuel.ignited(),"flint ignition with actual paid cooking content");player.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
            }
            heatStarted=now();chest.setChanged();System.out.println("BAKING_LONG_LOOP heat_started="+heatStarted+" ready_bowls=10 actual_unloaded_storage=true");
        }
        void partial() {
            check(now()==heatStarted+1199,"dry clock drift");
            for(var food:foods) {BakingOvenService.settle(food);check(BakingState.read(food.payload()).orElseThrow().heatedTicks()==1199,"drying not1199");}
            player.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
            check(BakingOvenService.extract(player,foods.getFirst(),aim(ovens.getFirst(),true)),"partial drying extraction");
            check(player.getMainHandItem().is(ItemRegistry.SOAKING_BARLEY_BOWL.get()) && BakingState.read(player.getMainHandItem()).orElseThrow().heatedTicks()==1199
                    && player.getInventory().countItem(ItemRegistry.MALTED_BARLEY.get())==0,"partial extraction paid malt");
            check(BakingOvenService.insert(player,cavity(ovens.getFirst()),aim(ovens.getFirst(),false)),"partial reinsertion");foods.set(0,(BakingContentBlockEntity)level.getBlockEntity(cavity(ovens.getFirst())));
        }
        void extractAndMill() {
            check(now()==heatStarted+1200,"dry clock drift at1200");
            for(var food:foods) {BakingOvenService.settle(food);check(BakingState.read(food.payload()).orElseThrow().heatedTicks()==1200,"drying not1200");}
            for(int i=0;i<36;i++) player.getInventory().setItem(i,new ItemStack(Items.COBBLESTONE,64));player.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);player.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(Items.COBBLESTONE,64));
            check(!BakingOvenService.extract(player,foods.getFirst(),aim(ovens.getFirst(),true)) && foods.getFirst().hasPaidPayload(),"full pack lost original bowl or malt");
            for(int i=0;i<36;i++) if(player.getInventory().getItem(i).is(Items.COBBLESTONE)) player.getInventory().setItem(i,ItemStack.EMPTY);player.setItemInHand(InteractionHand.OFF_HAND,ItemStack.EMPTY);
            for(int slot=0;slot<10;slot++) {
                check(BakingOvenService.extract(player,foods.get(slot),aim(ovens.get(slot),true)),"finished extraction "+slot);storeMain();
            }
            check(player.getInventory().countItem(ItemRegistry.MALTED_BARLEY.get())==10 && player.getInventory().countItem(ItemRegistry.EMPTY_BOWL.get())==10,"ten malt/ten original bowl accounting");
            var root=base.offset(88,0,0);for(int x=0;x<2;x++) for(int z=0;z<3;z++) level.setBlock(root.offset(x,-1,z),Blocks.STONE.defaultBlockState(),Block.UPDATE_ALL);
            stand(root);player.lookAt(EntityAnchorArgument.Anchor.EYES,Vec3.atCenterOf(root.below()).relative(Direction.UP,.5));player.setOldPosAndRot();player.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(MillRegistry.DEED.get()));
            check(MillService.requestPlacement(player,root.below()),"grist mill deed placement");mill=MillStructures.get(level).at(root);mill.contents.toggle();
            int index=-1;for(int i=0;i<36;i++) if(player.getInventory().getItem(i).is(ItemRegistry.MALTED_BARLEY.get())) {index=i;break;}
            check(index>=0,"no paid malt stack");player.setItemInHand(InteractionHand.MAIN_HAND,player.getInventory().removeItemNoUpdate(index));
            player.lookAt(EntityAnchorArgument.Anchor.EYES,MillGeometry.world(root,mill.facing,new Vec3(1,.51,.27)));player.setOldPosAndRot();
            var inputHit=player.pick(player.blockInteractionRange(),1,false);check(inputHit instanceof BlockHitResult && inputHit.getType()==net.minecraft.world.phys.HitResult.Type.BLOCK,"Paid malt must physically hit the mill");
            BowlEmptyingPressState.release(player);player.gameMode.useItemOn(player,level,player.getMainHandItem(),InteractionHand.MAIN_HAND,(BlockHitResult)inputHit);
            check(player.getMainHandItem().isEmpty() && mill.contents.storedCount()==10,"Actual event dispatch of paid malt");held=new HeldMillTestDriver(h,player,mill);
            System.out.println("BAKING_LONG_LOOP malt_extracted=10 original_bowls=10 grist_started="+now());
        }
        void storeMain() {
            var paid=player.getMainHandItem();check(paid.is(ItemRegistry.MALTED_BARLEY.get()),"finished extraction missing malt");
            int target=-1;
            for(int i=1;i<36;i++) {var slot=player.getInventory().getItem(i);if(slot.isEmpty() || ItemStack.isSameItemSameComponents(slot,paid) && slot.getCount()+paid.getCount()<=slot.getMaxStackSize()) {target=i;break;}}
            check(target>=0,"test malt transfer capacity");var destination=player.getInventory().getItem(target);
            if(destination.isEmpty()) player.getInventory().setItem(target,paid);else destination.grow(paid.getCount());player.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
        }
        void finish() {
            held.close();var drops=level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,new AABB(mill.root).inflate(4),d->d.getItem().is(ItemRegistry.GRIST_BAG.get()));check(drops.size()==1,"not one automatically dispensed grist bag");var delivered=drops.getFirst();delivered.setPickUpDelay(0);delivered.playerTouch(player);check(delivered.isRemoved(),"grist pickup");
            check(player.getInventory().countItem(ItemRegistry.GRIST_BAG.get())==1 && player.getInventory().countItem(ItemRegistry.MALTED_BARLEY.get())==0
                    && player.getInventory().countItem(ItemRegistry.EMPTY_BOWL.get())==10 && mill.contents.empty(),"complete grist loop duplicated/lost payment");
            System.out.println("BAKING_LONG_LOOP PASS rest_ticks=6000 heat_ticks=1200 mill_ticks=100 paid_barley=10 paid_water_bowls=10 grist=1 returned_bowls=10");
        }
        @Override public void close() {
            if(closed) return;closed=true;if(held!=null)held.close();NeoForge.EVENT_BUS.unregister(this);
            if(player!=null) {BowlEmptyingPressState.release(player);level.getServer().getPlayerList().remove(player);player=null;}
            for(var e:ovens) {ApplianceStructures.get(level).remove(e);for(var row:e.cells.entrySet()) ApplianceRoofAdapter.restore(level,row.getKey(),row.getValue().original(),row.getValue().roofData());}
            if(mill!=null) {MillStructures.get(level).remove(mill);for(var p:MillGeometry.cells(mill.root,mill.facing)) level.setBlock(p,Blocks.AIR.defaultBlockState(),Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE|Block.UPDATE_SUPPRESS_DROPS);}
            if(house!=null) StructureRegionManager.unregisterStructure(house);
            for(var chunk:tickets) level.setChunkForced(chunk.x,chunk.z,false);
        }
    }
}
