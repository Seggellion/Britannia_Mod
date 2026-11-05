package com.seggellion.britannia_mod.gametest;

import com.seggellion.britannia_mod.baking.*;
import com.seggellion.britannia_mod.bowlpreparation.BowlEmptyingPressState;
import com.seggellion.britannia_mod.grabbyhands.blockentity.GrabbyPlacedItemBlockEntity;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.*;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.gametest.*;

/** Real registered world, full payloads and ordinary Adventure game-mode dispatch. */
@GameTestHolder("britannia_flour_stacks")
@PrefixGameTestTemplate(false)
public final class FlourStackWorldGameTests {
    static ItemStack bag(Grain g){return FlourBagWorldGameTests.bag(g,20,false);}
    static void height(GameTestHelper h,FlourBagWorldGameTests.F f,int n){
        var state=f.level.getBlockState(f.root);
        h.assertTrue(f.host().flourBags().size()==n,"Actual paid bag count differs");
        for(var shape:List.of(state.getShape(f.level,f.root),state.getCollisionShape(f.level,f.root)))
            h.assertTrue(Math.abs(shape.max(Direction.Axis.Y)-n/3.0)<1e-10,"Selection/collision has an invisible full-height box");
    }
    @GameTest(template="appliance_empty",batch="shallow-heights",timeoutTicks=100)
    public static void adventureOneTwoThreeAndFourthAbovePreserveMixedPayloadsAndTopDownPickup(GameTestHelper h){
        try(var f=new FlourBagWorldGameTests.F(h)){
            var paid=List.of(bag(Grain.WHEAT),bag(Grain.RYE),bag(Grain.BRITANNIA_WHEAT),bag(Grain.CORN));
            for(int i=0;i<3;i++){
                if(i==1){
                    f.p.setItemInHand(InteractionHand.MAIN_HAND,paid.get(i).copy());
                    var target=Vec3.atLowerCornerOf(f.root).add(.5,.1,.5);var ray=f.aim(target);
                    h.assertTrue(ray.getBlockPos().equals(f.root)&&ray.getDirection()!=Direction.UP,"Explicit shallow side-face fixture required");
                    f.click(target);
                }else f.place(f.root,paid.get(i));
                height(h,f,i+1);
                h.assertTrue(FlourBagService.sameBags(paid.subList(0,i+1),f.host().flourBags()),"Stack blended complete per-grain components");
                h.assertTrue(f.p.getMainHandItem().isEmpty(),"Stack layer was not paid");
            }
            f.place(f.root.above(),paid.get(3));
            h.assertTrue(FlourBagService.sameBags(List.of(paid.get(3)),FlourBagService.bagAt(f.level,f.root.above()).flourBags()),"Fourth sack did not start above");
            f.empty();f.p.setShiftKeyDown(false);f.click(Vec3.atLowerCornerOf(f.root.above()).add(.5,1.0/6,.5));
            h.assertTrue(FlourBagService.sameBags(List.of(paid.get(3)),FlourBagService.bagAt(f.level,f.root.above()).flourBags()),"Upper single opened without separation from closed stack");
            f.empty();f.useBag(true);height(h,f,3);
            f.empty();f.p.setShiftKeyDown(true);f.click(Vec3.atLowerCornerOf(f.root.above()).add(.5,1.0/6,.5));
            h.assertTrue(ItemStack.matches(paid.get(3),f.p.getMainHandItem()),"Fourth pickup changed state");
            for(int i=2;i>=0;i--){
                f.empty();f.useBag(true);h.assertTrue(ItemStack.matches(paid.get(i),f.p.getMainHandItem()),"Pickup did not return exact top bag");
                if(i>0)height(h,f,i);else h.assertTrue(f.host()==null,"Last pickup retained a sack");
            }
            h.succeed();
        }
    }
    @GameTest(template="appliance_empty",batch="shallow-open",timeoutTicks=100)
    public static void multiBagOpeningAndOpenBagAdditionRefuseThenSeparatedSingleOpensAndScoops(GameTestHelper h){
        try(var f=new FlourBagWorldGameTests.F(h)){
            var first=bag(Grain.WHEAT);var second=bag(Grain.RYE);f.place(f.root,first);f.place(f.root,second);
            var before=f.host().flourBags();f.empty();f.useBag(false);
            h.assertTrue(FlourBagService.sameBags(before,f.host().flourBags()),"Multi-bag opening transformed paid sacks");
            var open=FlourBagWorldGameTests.bag(Grain.CORN,7,true);f.p.setItemInHand(InteractionHand.MAIN_HAND,open.copy());
            f.click(Vec3.atLowerCornerOf(f.root).add(.5,2.0/3,.5));
            h.assertTrue(FlourBagService.sameBags(before,f.host().flourBags())&&ItemStack.matches(open,f.p.getMainHandItem()),"Opened bag entered closed stack");
            f.empty();f.useBag(true);h.assertTrue(ItemStack.matches(second,f.p.getMainHandItem()),"Separation changed sack");
            f.empty();f.useBag(false);h.assertTrue(BakingState.read(f.host().grabbyPayload()).orElseThrow().opened(),"Single bag failed to open");
            f.p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(com.seggellion.britannia_mod.registry.ItemRegistry.EMPTY_BOWL.get()));f.useBag(false);
            h.assertTrue(BakingState.read(f.host().grabbyPayload()).orElseThrow().portions()==19,"Opening/scooping refilled or lost portions");
            h.assertTrue(!FlourBagService.supported(f.level,f.root.above()),"Opened sack became support");h.succeed();
        }
    }
    @GameTest(template="appliance_empty",batch="shallow-save",timeoutTicks=100)
    public static void exactOrderedPayloadsAndLegacyFullPartialOpenedMigrateAcrossActualHostSerialization(GameTestHelper h){
        try(var f=new FlourBagWorldGameTests.F(h)){
            var paid=List.of(bag(Grain.BARLEY),bag(Grain.OATS),bag(Grain.CORN));
            for(var item:paid)f.place(f.root,item);
            for(int i=0;i<3;i++){
                var tag=f.host().saveWithFullMetadata(f.level.registryAccess());
                var restored=(GrabbyPlacedItemBlockEntity)BlockEntity.loadStatic(f.root,f.host().getBlockState(),tag,f.level.registryAccess());
                h.assertTrue(FlourBagService.sameBags(paid,restored.flourBags()),"Saved list reordered, blended or rebuilt components");
                f.host().setFlourBags(restored.flourBags());
                var client=new GrabbyPlacedItemBlockEntity(f.root,f.host().getBlockState());client.handleUpdateTag(f.host().getUpdateTag(f.level.registryAccess()),f.level.registryAccess());
                h.assertTrue(FlourBagService.sameBags(paid,client.flourBags()),"Client update omitted a layer");
            }
            for(var old:List.of(bag(Grain.WHEAT),FlourBagWorldGameTests.bag(Grain.RYE,20,true),FlourBagWorldGameTests.bag(Grain.BARLEY,7,true))){
                var tag=f.host().saveWithFullMetadata(f.level.registryAccess());tag.remove("AdditionalFlourBags");tag.put("Payload",old.save(f.level.registryAccess()));
                var migrated=(GrabbyPlacedItemBlockEntity)BlockEntity.loadStatic(f.root,f.host().getBlockState(),tag,f.level.registryAccess());
                h.assertTrue(migrated.flourBags().size()==1&&ItemStack.matches(old,migrated.grabbyPayload()),"Legacy payload became three or refilled/resealed");
                f.host().setFlourBags(migrated.flourBags());h.assertTrue(!FlourBagService.supported(f.level,f.root.above()),"Old single gained three-bag support");
            }
            h.succeed();
        }
    }
    @GameTest(template="appliance_empty",batch="shallow-veto",timeoutTicks=100)
    public static void appendVetoAndReentrantRemovalRetainOnlyPreviouslyPaidSacks(GameTestHelper h){
        try(var f=new FlourBagWorldGameTests.F(h)){
            var first=bag(Grain.WHEAT);var unpaid=bag(Grain.RYE);f.place(f.root,first);int owed=BakingRecovery.get(f.level).owedCount();
            class Veto {boolean remove;
                @SubscribeEvent public void place(BlockEvent.EntityPlaceEvent e){if(e.getEntity()==f.p&&e.getPos().equals(f.root)){
                    e.setCanceled(true);if(remove)f.level.setBlock(f.root,Blocks.DIAMOND_BLOCK.defaultBlockState(),Block.UPDATE_ALL);
                }}
            }
            var veto=new Veto();NeoForge.EVENT_BUS.register(veto);
            try{
                f.p.setItemInHand(InteractionHand.MAIN_HAND,unpaid.copy());f.click(Vec3.atLowerCornerOf(f.root).add(.5,1.0/3,.5));
                h.assertTrue(FlourBagService.sameBags(List.of(first),f.host().flourBags())&&ItemStack.matches(unpaid,f.p.getMainHandItem()),"Veto partially paid or erased stack");
                veto.remove=true;f.click(Vec3.atLowerCornerOf(f.root).add(.5,1.0/3,.5));
            }finally{NeoForge.EVENT_BUS.unregister(veto);}
            BakingRecovery.get(f.level).deliverLoaded(f.level);
            h.assertTrue(ItemStack.matches(unpaid,f.p.getMainHandItem())&&f.level.getBlockState(f.root).is(Blocks.DIAMOND_BLOCK),"Reentrant replacement lost held bag or block");
            h.assertTrue(BakingRecovery.get(f.level).owedCount()==owed&&f.drops().size()==1&&ItemStack.matches(first,f.drops().getFirst().getItem()),"Reentrant append lost prior paid bag or minted unpaid bag");h.succeed();
        }
    }
    @GameTest(template="appliance_empty",batch="shallow-race",timeoutTicks=100)
    public static void concurrentActorsAndReplayedPacketsCannotTakeOneTopSackTwice(GameTestHelper h){
        try(var f=new FlourBagWorldGameTests.F(h)){
            var paid=List.of(bag(Grain.WHEAT),bag(Grain.RYE),bag(Grain.CORN));for(var item:paid)f.place(f.root,item);
            var other=ManagedResourceTestPlayers.survival(f.level,"FlourRacer");other.setGameMode(net.minecraft.world.level.GameType.ADVENTURE);other.setPos(f.p.position());other.getInventory().clearContent();other.setShiftKeyDown(true);
            try{
                f.empty();f.p.setShiftKeyDown(true);var firstHit=f.aim(Vec3.atLowerCornerOf(f.root).add(.5,.9,.5));
                other.setYRot(f.p.getYRot());other.setXRot(f.p.getXRot());other.setOldPosAndRot();
                f.release();BowlEmptyingPressState.release(other);
                f.p.gameMode.useItemOn(f.p,f.level,f.p.getMainHandItem(),InteractionHand.MAIN_HAND,firstHit);
                other.gameMode.useItemOn(other,f.level,other.getMainHandItem(),InteractionHand.MAIN_HAND,firstHit);
                f.p.gameMode.useItemOn(f.p,f.level,f.p.getMainHandItem(),InteractionHand.MAIN_HAND,firstHit);
                h.assertTrue(ItemStack.matches(paid.get(2),f.p.getMainHandItem())&&other.getInventory().isEmpty(),"One top bag delivered to two players");
                height(h,f,2);h.assertTrue(FlourBagService.sameBags(paid.subList(0,2),f.host().flourBags()),"Stale ray/replayed packet removed another layer");h.succeed();
            }finally{BowlEmptyingPressState.release(other);f.level.getServer().getPlayerList().remove(other);}
        }
    }
}
