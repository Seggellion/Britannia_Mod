package com.seggellion.britannia_mod.gametest;

import com.seggellion.britannia_mod.baking.*;
import com.seggellion.britannia_mod.bowlpreparation.*;
import com.seggellion.britannia_mod.grabbyhands.blockentity.GrabbyPlacedItemBlockEntity;
import com.seggellion.britannia_mod.registry.ItemRegistry;
import java.util.*;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.phys.*;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder("britannia_flour_bags")
@PrefixGameTestTemplate(false)
public final class FlourBagWorldGameTests {
    @GameTest(template="appliance_empty",batch="flour-logical-press",timeoutTicks=100)
    public static void equalEntityIdsDoNotSharePressClaimsOrReleaseEachOthersGestures(GameTestHelper h){
        try(var f=new F(h)){
            var twin=new ServerPlayer(f.level.getServer(),f.level,new com.mojang.authlib.GameProfile(UUID.randomUUID(),"LogicalTwin"),net.minecraft.server.level.ClientInformation.createDefault());
            twin.setId(f.p.getId());h.assertTrue(f.p!=twin&&f.p.equals(twin),"Must reproduce Minecraft equal-ID logical player keys");
            try{
                BowlEmptyingPressState.release(f.p);BowlEmptyingPressState.release(twin);
                h.assertTrue(BowlEmptyingPressState.claimPreparationPress(f.p)&&!BowlEmptyingPressState.holdStartedThisPress(twin),"Client claim leaked into equal-ID server actor");
                h.assertTrue(BowlEmptyingPressState.claimPreparationPress(twin)&&!BowlEmptyingPressState.claimPreparationPress(f.p),"One press per actual player identity");
                BowlEmptyingPressState.reject(f.p);h.assertTrue(!BowlEmptyingPressState.isRejected(twin),"Client rejection leaked across logical actors");
                BowlEmptyingPressState.release(f.p);h.assertTrue(BowlEmptyingPressState.holdStartedThisPress(twin),"Client release cleared the server gesture");h.succeed();
            }finally{BowlEmptyingPressState.release(f.p);BowlEmptyingPressState.release(twin);}
        }
    }
    static ItemStack bag(Grain grain,int portions,boolean opened){
        var stack=new ItemStack(ItemRegistry.flourFor(grain));
        (opened?BakingState.openedBag(grain,portions):BakingState.bag(grain,portions)).write(stack);
        var data=stack.get(DataComponents.CUSTOM_DATA).copyTag();data.putInt("QualityScore",73);data.putString("FruitRegionName","Minoc");
        var extra=new CompoundTag();extra.putString("Evidence","retained");data.put("IndependentProvenance",extra);
        stack.set(DataComponents.CUSTOM_DATA,CustomData.of(data));stack.set(DataComponents.REPAIR_COST,7);
        stack.set(DataComponents.CUSTOM_NAME,Component.literal("Miller's "+grain.id()+" flour"));return stack;
    }
    static final class F implements AutoCloseable {
        final GameTestHelper h;final ServerLevel level;final ServerPlayer p;final BlockPos root;
        F(GameTestHelper h){
            this.h=h;level=h.getLevel();root=h.absolutePos(new BlockPos(3,3,3));
            p=ManagedResourceTestPlayers.survival(level,"FlourBagTest");p.setGameMode(GameType.ADVENTURE);p.getInventory().clearContent();
            for(int x=-3;x<=3;x++)for(int z=-3;z<=3;z++)level.setBlock(root.offset(x,-1,z),Blocks.STONE.defaultBlockState(),Block.UPDATE_ALL);
            p.setPos(root.getX()+.5,root.getY(),root.getZ()-2.5);
        }
        void release(){BowlEmptyingPressNetwork.handleRelease(BowlEmptyingPressNetwork.ReleasePayload.INSTANCE,p);}
        BlockHitResult aim(Vec3 target){p.lookAt(EntityAnchorArgument.Anchor.EYES,target);p.setOldPosAndRot();var hit=p.pick(p.blockInteractionRange(),1,false);h.assertTrue(hit instanceof BlockHitResult,"Physical block ray required");return (BlockHitResult)hit;}
        void click(Vec3 target){release();var hit=aim(target);p.gameMode.useItemOn(p,level,p.getMainHandItem(),InteractionHand.MAIN_HAND,hit);}
        void place(BlockPos pos,ItemStack stack){
            var existing=FlourBagService.bagAt(level,pos);int count=existing==null?0:existing.flourBags().size();
            double top=existing==null?0:level.getBlockState(pos).getShape(level,pos).max(Direction.Axis.Y);
            p.setShiftKeyDown(false);p.setItemInHand(InteractionHand.MAIN_HAND,stack.copy());click(Vec3.atLowerCornerOf(pos).add(.5,top,.5));
            var placed=FlourBagService.bagAt(level,pos);h.assertTrue(placed!=null&&placed.flourBags().size()==count+1,"Adventure top-face bag placement refused");
        }
        void empty(){p.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);p.setItemInHand(InteractionHand.OFF_HAND,ItemStack.EMPTY);}
        GrabbyPlacedItemBlockEntity host(){return FlourBagService.bagAt(level,root);}
        void useBag(boolean sneak){p.setShiftKeyDown(sneak);double height=level.getBlockState(root).getShape(level,root).max(Direction.Axis.Y);click(Vec3.atLowerCornerOf(root).add(.5,height/2,.5));}
        List<ItemEntity> drops(){return level.getEntitiesOfClass(ItemEntity.class,new AABB(root).inflate(5));}
        @Override public void close(){
            for(int x=-3;x<=3;x++)for(int z=-3;z<=3;z++)for(int y=4;y>=-1;y--){var pos=root.offset(x,y,z);if(level.getBlockEntity(pos) instanceof GrabbyPlacedItemBlockEntity host)host.detachGrabbyPayload();level.setBlock(pos,Blocks.AIR.defaultBlockState(),Block.UPDATE_ALL);}
            drops().forEach(ItemEntity::discard);BowlEmptyingPressState.release(p);level.getServer().getPlayerList().remove(p);
        }
    }
    @GameTest(template="appliance_empty",batch="flour-adventure-types",timeoutTicks=100)
    public static void allSixFloursPlaceAndPickUpOutsideHousesWithoutPermissionsOrComponentLoss(GameTestHelper h){
        try(var f=new F(h)){
            h.assertTrue(com.seggellion.britannia_mod.util.HouseUtil.enclosingStructure(f.level,f.root)==null,"Fixture must be outside houses");
            for(var grain:Grain.values()){
                var original=bag(grain,20,false);f.place(f.root,original);h.assertTrue(f.p.getMainHandItem().isEmpty(),"One bag not paid");
                h.assertTrue(ItemStack.matches(original,f.host().grabbyPayload()),"Placement changed complete item state");
                f.empty();f.useBag(true);h.assertTrue(f.host()==null&&ItemStack.matches(original,f.p.getMainHandItem()),"Pickup lost/rebuilt paid state");
                h.assertTrue(f.p.gameMode.getGameModeForPlayer()==GameType.ADVENTURE&&!f.p.getAbilities().mayBuild,"Global Adventure permissions changed");
            }h.succeed();
        }
    }
    @GameTest(template="appliance_empty",batch="flour-open-stack",timeoutTicks=100)
    public static void openingOneFromSixtyFourPreservesSixtyThreeAndRefusesWithoutDeliverySpace(GameTestHelper h){
        try(var f=new F(h)){
            var original=bag(Grain.RYE,20,false);original.setCount(64);f.p.setItemInHand(InteractionHand.MAIN_HAND,original.copy());
            h.assertTrue(FlourBagService.openHeld(f.p,InteractionHand.MAIN_HAND),"Opening split failed");
            h.assertTrue(f.p.getMainHandItem().getCount()==63&&!BakingState.read(f.p.getMainHandItem()).orElseThrow().opened(),"Whole stack opened or consumed flour");
            var opened=f.p.getOffhandItem();h.assertTrue(opened.getCount()==1&&BakingState.read(opened).orElseThrow().opened()&&BakingState.read(opened).orElseThrow().portions()==20&&opened.getMaxStackSize()==1,"Opened full bag is not one unstackable20");
            for(int i=0;i<36;i++)f.p.getInventory().setItem(i,new ItemStack(Items.COBBLESTONE,64));f.p.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(Items.STICK,64));f.p.setItemInHand(InteractionHand.MAIN_HAND,original.copy());
            var before=BakingInventoryPlan.snapshot(f.p);h.assertTrue(!FlourBagService.openHeld(f.p,InteractionHand.MAIN_HAND)&&same(before,BakingInventoryPlan.snapshot(f.p)),"Full inventory partially opened/deducted stack");h.succeed();
        }
    }
    @GameTest(template="appliance_empty",batch="flour-air-press",timeoutTicks=100,skyAccess=true)
    public static void actualAirGestureOpensOnceWithoutScoopingAndBlockUseRemainsPlacement(GameTestHelper h){
        try(var f=new F(h)){
            var source=bag(Grain.WHEAT,20,false);source.setCount(64);f.p.setItemInHand(InteractionHand.MAIN_HAND,source);f.p.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(ItemRegistry.EMPTY_BOWL.get(),64));
            f.p.setShiftKeyDown(true);f.p.setXRot(-80);f.p.setOldPosAndRot();f.release();
            h.assertTrue(f.p.pick(f.p.blockInteractionRange(),1,false).getType()==HitResult.Type.MISS,"Air fixture is targeting a block");
            f.p.gameMode.useItem(f.p,f.level,source,InteractionHand.MAIN_HAND);
            h.assertTrue(f.p.getMainHandItem().getCount()==63&&f.p.getOffhandItem().getCount()==64&&f.p.getInventory().countItem(ItemRegistry.FLOUR_BOWL.get())==0,"Opening air use also scooped");
            var once=BakingInventoryPlan.snapshot(f.p);f.p.gameMode.useItem(f.p,f.level,f.p.getMainHandItem(),InteractionHand.MAIN_HAND);
            h.assertTrue(same(once,BakingInventoryPlan.snapshot(f.p)),"One physical press opened two bags");
            f.release();f.p.getInventory().clearContent();f.p.setPos(f.root.getX()+.5,f.root.getY(),f.root.getZ()-2.5);f.place(f.root,bag(Grain.WHEAT,20,false));
            h.assertTrue(!BakingState.read(f.host().grabbyPayload()).orElseThrow().opened(),"Block placement was intercepted by opening");h.succeed();
        }
    }
    @GameTest(template="appliance_empty",batch="flour-open-world",timeoutTicks=100)
    public static void closedBowlUseRefusesThenExplicitOpeningAndPickupKeepTheExactCounter(GameTestHelper h){
        try(var f=new F(h)){
            var original=bag(Grain.OATS,20,false);f.place(f.root,original);
            f.p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(ItemRegistry.EMPTY_BOWL.get()));f.useBag(false);
            h.assertTrue(ItemStack.matches(original,f.host().grabbyPayload())&&f.p.getMainHandItem().is(ItemRegistry.EMPTY_BOWL.get()),"Closed scoop silently opened/paid");
            f.empty();f.useBag(false);h.assertTrue(BakingState.read(f.host().grabbyPayload()).orElseThrow().opened()&&BakingState.read(f.host().grabbyPayload()).orElseThrow().portions()==20,"Opening consumed flour");
            f.p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(ItemRegistry.EMPTY_BOWL.get()));f.useBag(false);
            var remaining=f.host().grabbyPayload().copy();h.assertTrue(BakingState.read(remaining).orElseThrow().portions()==19,"World scoop count");
            var bowl=f.p.getMainHandItem();h.assertTrue(bowl.is(ItemRegistry.FLOUR_BOWL.get())&&BakingState.read(bowl).orElseThrow().grain()==Grain.OATS&&bowl.get(DataComponents.CUSTOM_DATA).copyTag().getInt("QualityScore")==73,"Flour bowl identity/provenance");
            f.empty();f.useBag(true);h.assertTrue(ItemStack.matches(remaining,f.p.getMainHandItem()),"Pickup refilled/resealed partial");f.place(f.root,remaining);
            h.assertTrue(ItemStack.matches(remaining,f.host().grabbyPayload())&&BakingState.read(f.host().grabbyPayload()).orElseThrow().opened(),"Replacement refilled/resealed partial");h.succeed();
        }
    }
    @GameTest(template="appliance_empty",batch="flour-held-twenty",timeoutTicks=100)
    public static void bothHeldArrangementsPayExactlyTwentyAndNeverTwentyOneForEveryFlour(GameTestHelper h){
        for(var grain:Grain.values())for(boolean main:new boolean[]{true,false}){
            var paid=bag(grain,20,true);int bowls=0;
            for(int n=20;n>0;n--){
                var slots=slots();slots.set(main?0:36,paid);slots.set(main?36:0,new ItemStack(ItemRegistry.EMPTY_BOWL.get()));
                var result=FlourScoop.plan(slots,0,ItemRegistry.EMPTY_BOWL.get(),ItemRegistry.FLOUR_BOWL.get()).orElseThrow().result();
                paid=result.stream().filter(FlourBagService::isBag).findFirst().orElse(ItemStack.EMPTY).copy();
                var bowl=result.stream().filter(s->s.is(ItemRegistry.FLOUR_BOWL.get())).findFirst().orElseThrow();
                h.assertTrue(BakingState.read(bowl).orElseThrow().grain()==grain&&bowl.get(DataComponents.CUSTOM_DATA).copyTag().getInt("QualityScore")==73,"Held scoop grain/quality");bowls++;
                if(n>1)h.assertTrue(BakingState.read(paid).orElseThrow().portions()==n-1&&BakingState.read(paid).orElseThrow().opened(),"Held remaining counter/open flag");
            }
            h.assertTrue(bowls==20&&paid.isEmpty(),"Twentieth scoop must consume the bag");
            var empty=slots();empty.set(0,new ItemStack(ItemRegistry.EMPTY_BOWL.get()));
            h.assertTrue(FlourScoop.plan(empty,0,ItemRegistry.EMPTY_BOWL.get(),ItemRegistry.FLOUR_BOWL.get()).isEmpty(),"Twenty-first scoop granted");
        }h.succeed();
    }
    @GameTest(template="appliance_empty",batch="flour-world-twenty",timeoutTicks=100)
    public static void placedScoopsDepleteExactlyOnceAndAFullPackDoesNotLoseAFlourPortion(GameTestHelper h){
        try(var f=new F(h)){
            f.place(f.root,bag(Grain.CORN,20,true));
            for(int i=0;i<36;i++)f.p.getInventory().setItem(i,new ItemStack(Items.COBBLESTONE,64));f.p.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(Items.STICK,64));
            f.p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(ItemRegistry.EMPTY_BOWL.get(),64));var before=BakingInventoryPlan.snapshot(f.p);f.useBag(false);
            h.assertTrue(same(before,BakingInventoryPlan.snapshot(f.p))&&BakingState.read(f.host().grabbyPayload()).orElseThrow().portions()==20,"Full pack paid/lost placed scoop");
            f.p.getInventory().clearContent();int flour=0;
            for(int n=20;n>0;n--){f.p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(ItemRegistry.EMPTY_BOWL.get()));f.useBag(false);h.assertTrue(f.p.getMainHandItem().is(ItemRegistry.FLOUR_BOWL.get()),"Paid bowl not delivered");flour++;if(n>1)h.assertTrue(BakingState.read(f.host().grabbyPayload()).orElseThrow().portions()==n-1,"Placed count mismatch");}
            h.assertTrue(flour==20&&f.host()==null&&f.level.getBlockState(f.root).isAir(),"Twentieth world scoop retained/refilled bag");
            f.p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(ItemRegistry.EMPTY_BOWL.get()));f.release();h.assertTrue(!FlourBagService.usePlaced(f.p,InteractionHand.MAIN_HAND,new BlockHitResult(Vec3.atCenterOf(f.root),Direction.NORTH,f.root,false)),"Twenty-first world scoop");h.succeed();
        }
    }
    @GameTest(template="appliance_empty",batch="flour-stack-integrity",timeoutTicks=100)
    public static void closedStacksRequireTopDownRemovalAndAdjacentFaceCannotStackAboveOpenBag(GameTestHelper h){
        try(var f=new F(h)){
            var first=bag(Grain.WHEAT,20,false);f.place(f.root,first);f.place(f.root,bag(Grain.OATS,20,false));f.place(f.root,bag(Grain.CORN,20,false));f.place(f.root.above(),bag(Grain.RYE,20,false));
            var top=FlourBagService.bagAt(f.level,f.root.above()).grabbyPayload().copy();f.empty();f.useBag(false);f.useBag(true);
            h.assertTrue(ItemStack.matches(first,f.host().grabbyPayload())&&ItemStack.matches(top,FlourBagService.bagAt(f.level,f.root.above()).grabbyPayload()),"Refused supporting-bag operation mutated stack");
            f.empty();f.p.setShiftKeyDown(true);f.click(Vec3.atLowerCornerOf(f.root.above()).add(.5,1.0/6,.5));h.assertTrue(FlourBagService.bagAt(f.level,f.root.above())==null,"Top bag could not be picked up");
            f.empty();f.useBag(true);f.empty();f.useBag(true);
            f.empty();f.useBag(false);h.assertTrue(BakingState.read(f.host().grabbyPayload()).orElseThrow().opened(),"Bottom did not open after top removal");
            var neighbor=f.root.above().north();f.level.setBlock(neighbor,Blocks.STONE.defaultBlockState(),Block.UPDATE_ALL);
            f.p.setPos(f.root.getX()+.5,f.root.getY(),f.root.getZ()+3);f.p.setItemInHand(InteractionHand.MAIN_HAND,first.copy());f.p.setShiftKeyDown(false);
            f.click(Vec3.atLowerCornerOf(neighbor).add(.5,.5,1));h.assertTrue(f.p.getMainHandItem().getCount()==1&&FlourBagService.bagAt(f.level,f.root.above())==null&&f.level.getBlockState(neighbor).is(Blocks.STONE),"Adjacent-face placement bypassed open support");h.succeed();
        }
    }
    @GameTest(template="appliance_empty",batch="flour-persist-components",timeoutTicks=100)
    public static void everyOpenPortionAndLegacyMigrationSurviveItemHostChestAndDroppedSerialization(GameTestHelper h){
        try(var f=new F(h)){
            f.place(f.root,bag(Grain.BRITANNIA_WHEAT,20,true));
            for(int n=1;n<=20;n++){
                var source=bag(Grain.BRITANNIA_WHEAT,n,true);f.host().setGrabbyPayload(source);
                var item=ItemStack.parse(f.level.registryAccess(),source.save(f.level.registryAccess())).orElseThrow();h.assertTrue(ItemStack.matches(source,item),"Item roundtrip");
                var chest=new ChestBlockEntity(f.root.east(2),Blocks.CHEST.defaultBlockState());chest.setItem(0,source.copy());
                var chestTag=chest.saveWithFullMetadata(f.level.registryAccess());var chestReload=BlockEntity.loadStatic(f.root.east(2),chest.getBlockState(),chestTag,f.level.registryAccess());
                h.assertTrue(chestReload instanceof ChestBlockEntity container && ItemStack.matches(source,container.getItem(0)),"Actual chest NBT changed paid flour");
                var tag=f.host().saveWithFullMetadata(f.level.registryAccess());var restored=BlockEntity.loadStatic(f.root,f.host().getBlockState(),tag,f.level.registryAccess());
                h.assertTrue(restored instanceof GrabbyPlacedItemBlockEntity host&&ItemStack.matches(source,host.grabbyPayload()),"Actual host NBT lost payload");
                var entity=new ItemEntity(f.level,0,0,0,source);var saved=new CompoundTag();entity.save(saved);var reload=new ItemEntity(f.level,0,0,0,ItemStack.EMPTY);reload.load(saved);h.assertTrue(ItemStack.matches(source,reload.getItem()),"Dropped item serialization");
            }
            var old=bag(Grain.BARLEY,7,true);var data=old.get(DataComponents.CUSTOM_DATA).copyTag();data.getCompound(BakingState.KEY).remove("Opened");old.set(DataComponents.CUSTOM_DATA,CustomData.of(data));
            h.assertTrue(BakingState.read(old).orElseThrow().opened()&&BakingState.read(old).orElseThrow().portions()==7,"Old partial migration");
            f.host().setGrabbyPayload(old);f.empty();f.useBag(true);h.assertTrue(ItemStack.matches(old,f.p.getMainHandItem()),"Legacy pickup normalized/lost original evidence");
            var bad=old.copy();data=bad.get(DataComponents.CUSTOM_DATA).copyTag();data.getCompound(BakingState.KEY).putInt("Schema",99);bad.set(DataComponents.CUSTOM_DATA,CustomData.of(data));
            h.assertTrue(BakingState.read(bad).isEmpty()&&FlourPortion.scoop(bad,ItemRegistry.FLOUR_BOWL.get()).isEmpty(),"Unknown schema minted flour");
            h.assertTrue(BakingTradePolicy.wholeUnit(bag(Grain.WHEAT,20,false))&&!BakingTradePolicy.wholeUnit(bag(Grain.WHEAT,20,true)),"ID-only trade would reseal an opened20 bag");h.succeed();
        }
    }
    @GameTest(template="appliance_empty",batch="flour-place-veto",timeoutTicks=100)
    public static void canceledReentrantPlacementDoesNotMintAnUnpaidRecoveryBagOrDeleteReplacement(GameTestHelper h){
        try(var f=new F(h)){
            var source=bag(Grain.RYE,20,false);int owed=BakingRecovery.get(f.level).owedCount();
            class Veto {@SubscribeEvent public void place(BlockEvent.EntityPlaceEvent e){if(e.getEntity()==f.p&&e.getPos().equals(f.root)){e.setCanceled(true);f.level.setBlock(f.root,Blocks.DIAMOND_BLOCK.defaultBlockState(),Block.UPDATE_ALL);}}}
            var veto=new Veto();NeoForge.EVENT_BUS.register(veto);f.p.setItemInHand(InteractionHand.MAIN_HAND,source.copy());
            try{f.click(Vec3.atLowerCornerOf(f.root).add(.5,0,.5));}finally{NeoForge.EVENT_BUS.unregister(veto);}
            h.assertTrue(ItemStack.matches(source,f.p.getMainHandItem())&&f.level.getBlockState(f.root).is(Blocks.DIAMOND_BLOCK)&&BakingRecovery.get(f.level).owedCount()==owed&&f.drops().isEmpty(),"Unpaid staged bag escaped or replacement was deleted");h.succeed();
        }
    }
    @GameTest(template="appliance_empty",batch="flour-support-recovery",timeoutTicks=100)
    public static void externalSupportLossRetainsCanceledDropsThenRecoversEachPaidBagExactlyOnce(GameTestHelper h){
        var f=new F(h);var paid=bag(Grain.OATS,13,true);f.place(f.root,paid);int initial=BakingRecovery.get(f.level).owedCount();
        class Veto {@SubscribeEvent public void spawn(EntityJoinLevelEvent e){if(e.getLevel()==f.level&&e.getEntity() instanceof ItemEntity item&&FlourBagService.isBag(item.getItem()))e.setCanceled(true);}}
        var veto=new Veto();NeoForge.EVENT_BUS.register(veto);f.level.setBlock(f.root.below(),Blocks.AIR.defaultBlockState(),Block.UPDATE_ALL);
        h.runAfterDelay(3,()->{try{
            h.assertTrue(f.host()==null&&BakingRecovery.get(f.level).owedCount()==initial+1,"Support loss lost/de-duplicated the paid bag");
            BakingRecovery.get(f.level).deliverLoaded(f.level);h.assertTrue(BakingRecovery.get(f.level).owedCount()==initial+1,"Canceled spawn lost recovery debt");
            NeoForge.EVENT_BUS.unregister(veto);BakingRecovery.get(f.level).deliverLoaded(f.level);BakingRecovery.get(f.level).deliverLoaded(f.level);
            h.assertTrue(f.drops().stream().filter(d->ItemStack.matches(d.getItem(),paid)).count()==1&&BakingRecovery.get(f.level).owedCount()==initial,"Recovery not exactly once");h.succeed();
        }finally{NeoForge.EVENT_BUS.unregister(veto);f.close();}});
    }
    @GameTest(template="appliance_empty",batch="flour-cascade-recovery",timeoutTicks=100)
    public static void losingTheFloorRecoversAFourBagStackWithoutDuplicateOrRebuiltPayloads(GameTestHelper h){
        var f=new F(h);var paid=List.of(bag(Grain.WHEAT,20,false),bag(Grain.RYE,20,false),bag(Grain.CORN,20,false),bag(Grain.OATS,20,false));
        for(int y=0;y<4;y++)f.place(y<3?f.root:f.root.above(),paid.get(y));
        f.level.setBlock(f.root.below(),Blocks.AIR.defaultBlockState(),Block.UPDATE_ALL);
        h.runAfterDelay(7,()->{try{
            for(int y=0;y<3;y++)h.assertTrue(FlourBagService.bagAt(f.level,f.root.above(y))==null,"Unsupported tower retained a bag");
            BakingRecovery.get(f.level).deliverLoaded(f.level);BakingRecovery.get(f.level).deliverLoaded(f.level);
            for(var original:paid)h.assertTrue(f.drops().stream().filter(d->ItemStack.matches(original,d.getItem())).count()==1,"Cascade lost or duplicated an exact paid bag");
            h.assertTrue(f.drops().size()==4,"Unexpected cascade drop count");h.succeed();
        }finally{f.close();}});
    }
    @GameTest(template="appliance_empty",batch="flour-opaque-world",timeoutTicks=100)
    public static void legacyMultiCountWorldPayloadRefusesOpeningAndReturnsItsExactOpaqueStack(GameTestHelper h){
        try(var f=new F(h)){
            var source=bag(Grain.WHEAT,20,false);f.place(f.root,source);source.setCount(64);f.host().setGrabbyPayload(source.copy());
            f.empty();f.useBag(false);h.assertTrue(ItemStack.matches(source,f.host().grabbyPayload()),"Invalid world count opened or lost opaque contents");
            f.empty();f.useBag(true);h.assertTrue(f.host()==null&&ItemStack.matches(source,f.p.getMainHandItem()),"Opaque legacy recovery rebuilt or lost stack");h.succeed();
        }
    }
    @GameTest(template="appliance_empty",batch="flour-press-replay",timeoutTicks=100)
    public static void repeatedWorldUseDuringOnePressCannotTakeTwoPortions(GameTestHelper h){
        try(var f=new F(h)){
            f.place(f.root,bag(Grain.WHEAT,20,true));f.p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(ItemRegistry.EMPTY_BOWL.get()));f.useBag(false);
            h.assertTrue(BakingState.read(f.host().grabbyPayload()).orElseThrow().portions()==19,"First paid scoop failed");
            f.p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(ItemRegistry.EMPTY_BOWL.get()));var ray=f.aim(Vec3.atCenterOf(f.root));
            f.p.gameMode.useItemOn(f.p,f.level,f.p.getMainHandItem(),InteractionHand.MAIN_HAND,ray);
            h.assertTrue(BakingState.read(f.host().grabbyPayload()).orElseThrow().portions()==19&&f.p.getMainHandItem().is(ItemRegistry.EMPTY_BOWL.get()),"Replayed held press paid a second scoop");h.succeed();
        }
    }
    static boolean same(List<ItemStack> a,List<ItemStack> b){if(a.size()!=b.size())return false;for(int i=0;i<a.size();i++)if(!ItemStack.matches(a.get(i),b.get(i)))return false;return true;}
    static ArrayList<ItemStack> slots(){var result=new ArrayList<ItemStack>();for(int i=0;i<37;i++)result.add(ItemStack.EMPTY);return result;}
}
