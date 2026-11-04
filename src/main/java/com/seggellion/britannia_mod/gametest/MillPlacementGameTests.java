package com.seggellion.britannia_mod.gametest;

import com.seggellion.britannia_mod.baking.BakingInventoryPlan;
import com.seggellion.britannia_mod.grabbyhands.destruction.GrabbyDestructionService;
import com.seggellion.britannia_mod.grabbyhands.destruction.GrabbyDestructionSessions;
import com.seggellion.britannia_mod.mill.*;
import com.seggellion.britannia_mod.structure.StructureRecord;
import com.seggellion.britannia_mod.structure.StructureRegionManager;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.registration.ChannelAttributes;
import net.neoforged.neoforge.network.registration.NetworkChannel;
import net.neoforged.neoforge.network.registration.NetworkPayloadSetup;

@GameTestHolder("britannia_grain")
@PrefixGameTestTemplate(false)
public final class MillPlacementGameTests {
    private static final String TEMPLATE="service_npc_spawn_test_empty";

    @GameTest(template=TEMPLATE,batch="grain-mill-placement",timeoutTicks=200)
    public static void allFacingsUseEighteenMembersAndOneSingleUseAxeRecovery(GameTestHelper h) {
        try(var f=new Fixture(h)) {
            for(var facing:Direction.Plane.HORIZONTAL) {
                var e=f.install(facing);
                h.assertTrue(MillService.matchesAll(f.level,e),"18 members not stamped/rotated");
                int renderers=0;
                for(var cell:MillGeometry.cells(f.root,facing)) {
                    h.assertTrue(MillStructures.get(f.level).at(cell)==e,"different journal identity");
                    if(f.level.getBlockEntity(cell) instanceof MillBlockEntity) renderers++;
                    var member=(MillMemberBlockEntity)f.level.getBlockEntity(cell);
                    var saved=member.saveWithoutMetadata(f.level.registryAccess());
                    MillMemberBlockEntity restored=member instanceof MillBlockEntity?new MillBlockEntity(cell,member.getBlockState())
                            :new MillMemberBlockEntity(cell,member.getBlockState());
                    restored.loadWithComponents(saved,f.level.registryAccess());
                    h.assertTrue(e.id.equals(restored.installationId) && e.root.equals(restored.root),"member save/load lost identity");
                }
                h.assertTrue(renderers==1 && f.owner.getMainHandItem().isEmpty(),"one renderer / paid deed");
                var journal=MillStructures.load(MillStructures.get(f.level).save(new net.minecraft.nbt.CompoundTag(),f.level.registryAccess()),f.level.registryAccess());
                h.assertTrue(!journal.quarantined() && journal.byId(e.id)!=null,"installation saved journal");
                // A copied UUID outside the reserved footprint must never tear down the real installation.
                var fake=f.root.offset(4,0,0);f.level.setBlock(fake,MillRegistry.MILL.get().defaultBlockState(),Block.UPDATE_ALL);
                ((MillMemberBlockEntity)f.level.getBlockEntity(fake)).initialize(e.id,e.root);
                MillService.scheduledTick(f.level,fake);f.level.setBlock(fake,Blocks.AIR.defaultBlockState(),Block.UPDATE_ALL);
                h.assertTrue(e.status==MillStructures.Status.COMMITTED && e.owed().isEmpty(),"copied foreign member claimed recovery");
                f.owner.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.IRON_AXE));
                h.assertTrue(MillConfirmation.request(f.level,f.owner,f.root),"axe prompt refused");
                var session=GrabbyDestructionSessions.pending(f.owner.getUUID()).orElseThrow();
                h.assertTrue(session.mill()!=null && session.appliance()==null,"wrong action target");
                GrabbyDestructionService.confirm(f.owner,session.sessionId());
                GrabbyDestructionService.confirm(f.owner,session.sessionId());
                h.assertTrue(MillStructures.get(f.level).byId(e.id)==null,"redeed retained installation");
                h.assertTrue(f.count(MillRegistry.DEED.get())==1,"confirmation replay duplicated/lost deed");
                for(var cell:MillGeometry.cells(f.root,facing)) h.assertTrue(f.level.getBlockState(cell).isAir(),"orphan member");
                f.owner.getInventory().clearContent();
            }
        }
        h.succeed();
    }

    @GameTest(template=TEMPLATE,batch="grain-mill-placement",timeoutTicks=200)
    public static void footprintAndAggregateVetoPreserveWorldAndDeedAndForeignOwnerCannotOperate(GameTestHelper h) {
        try(var f=new Fixture(h)) {
            var missingFloor=f.root.offset(1,-1,2);f.level.setBlock(missingFloor,Blocks.AIR.defaultBlockState(),Block.UPDATE_ALL);
            f.deed();h.assertTrue(!MillService.place(f.owner,f.root.below(),Direction.NORTH) && f.owner.getMainHandItem().getCount()==1,"unsupported base accepted");
            f.level.setBlock(missingFloor,Blocks.STONE.defaultBlockState(),Block.UPDATE_ALL);
            var blocked=f.root.offset(1,2,2);f.level.setBlock(blocked,Blocks.DIAMOND_BLOCK.defaultBlockState(),Block.UPDATE_ALL);
            f.deed();h.assertTrue(!MillService.place(f.owner,f.root.below(),Direction.NORTH),"obstruction accepted");
            h.assertTrue(f.owner.getMainHandItem().getCount()==1 && f.level.getBlockState(blocked).is(Blocks.DIAMOND_BLOCK),"obstruction changed");
            f.level.setBlock(blocked,Blocks.AIR.defaultBlockState(),Block.UPDATE_ALL);
            var veto=new PlacementVeto(f.level,f.root);NeoForge.EVENT_BUS.register(veto);
            try {h.assertTrue(!MillService.place(f.owner,f.root.below(),Direction.NORTH),"veto ignored");}
            finally {NeoForge.EVENT_BUS.unregister(veto);}
            h.assertTrue(veto.calls==1 && f.owner.getMainHandItem().getCount()==1 && MillStructures.get(f.level).at(f.root)==null,"veto conservation");
            for(var cell:MillGeometry.cells(f.root,Direction.NORTH)) h.assertTrue(f.level.getBlockState(cell).isAir(),"veto ghost member");
            var e=f.install(Direction.NORTH);
            var guest=ManagedResourceTestPlayers.survival(f.level,"MillGuest");
            try {
                guest.setPos(f.owner.getX(),f.owner.getY(),f.owner.getZ());guest.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.WHEAT,10));
                MillService.interact(guest,f.root,net.minecraft.world.phys.Vec3.atCenterOf(f.root));
                h.assertTrue(e.contents.empty() && guest.getMainHandItem().getCount()==10,"foreign input changed");
                guest.setGameMode(GameType.CREATIVE);guest.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.IRON_AXE));
                h.assertTrue(!MillConfirmation.request(f.level,guest,f.root),"creative bypassed house");
            } finally {f.level.getServer().getPlayerList().remove(guest);}
            f.owner.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.WHEAT,64));
            MillService.interact(f.owner,f.root,net.minecraft.world.phys.Vec3.atCenterOf(f.root));
            h.assertTrue(e.contents.storedCount()==40 && f.owner.getMainHandItem().getCount()==24,"capacity payment");
            var view=((MillBlockEntity)f.level.getBlockEntity(f.root)).getUpdateTag(f.level.registryAccess());
            h.assertTrue(view.getInt("Count")==40 && !view.contains("Contents") && !view.contains("Creator") && !view.contains("House"),"tracking packet leaked paid stacks or authority");
            var tracked=new MillBlockEntity(f.root,f.level.getBlockState(f.root));tracked.initialize(e.id,e.root);
            tracked.handleUpdateTag(view,f.level.registryAccess());
            h.assertTrue(tracked.visibleFill()==4 && tracked.visibleMode()==MillMode.FINE,"initial chunk tracking view");
            var temporarilyClaimed=e.contents.firstInput();h.assertTrue(e.contents.claimFirstInput(temporarilyClaimed),"test buffer claim");
            e.contents.toggle();MillService.synchronize(f.level,e);
            var packet=((MillBlockEntity)f.level.getBlockEntity(f.root)).getUpdatePacket();
            tracked.onDataPacket(null,packet,f.level.registryAccess());
            h.assertTrue(tracked.visibleFill()==0 && tracked.visibleMode()==MillMode.COARSE,"incremental packet did not update fill/mode");
            h.assertTrue(e.id.equals(tracked.installationId) && e.root.equals(tracked.root),"view packet overwrote persisted identity");
            e.contents.insert(temporarilyClaimed);e.contents.toggle();MillService.synchronize(f.level,e);
            h.assertTrue(MillService.redeedRefusal(f.level,f.owner,e,f.root).isPresent(),"loaded redeed accepted");
            f.owner.getInventory().clearContent();
            for(int i=0;i<36;i++) f.owner.getInventory().setItem(i,new ItemStack(Items.STONE,64));
            f.owner.getInventory().offhand.set(0,new ItemStack(Items.STONE,64));f.owner.getInventory().selected=0;
            var snap=BakingInventoryPlan.snapshot(f.owner);
            h.assertTrue(BakingInventoryPlan.plan(snap,0,f.owner.getMainHandItem(),f.owner.getOffhandItem(),List.of(e.contents.firstInput())).isEmpty(),"full inventory extraction accepted");
            h.assertTrue(e.contents.storedCount()==40,"refusal changed buffer");
        }
        h.succeed();
    }

    @GameTest(template=TEMPLATE,batch="grain-mill-damage",timeoutTicks=200)
    public static void damageRetainsVetoedRefundAndNeverDeletesForeignReplacementOrPaysTwice(GameTestHelper h) {
        var f=new Fixture(h);var e=f.install(Direction.NORTH);
        f.owner.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.WHEAT,17));
        MillService.interact(f.owner,f.root,net.minecraft.world.phys.Vec3.atCenterOf(f.root));
        var veto=new DropVeto(f.level,new AABB(f.root).inflate(4));NeoForge.EVENT_BUS.register(veto);
        var replacement=MillGeometry.cell(f.root,Direction.NORTH,17);
        f.level.setBlock(replacement,Blocks.DIAMOND_BLOCK.defaultBlockState(),Block.UPDATE_ALL);
        h.runAfterDelay(3,()->{
            try {
                h.assertTrue(e.status==MillStructures.Status.DAMAGED && e.contents.empty(),"contents had two owners");
                h.assertTrue(e.owed().stream().mapToInt(ItemStack::getCount).sum()==18 && veto.calls>0,"veto lost refund evidence");
                h.assertTrue(f.level.getBlockState(replacement).is(Blocks.DIAMOND_BLOCK),"foreign replacement deleted");
                h.assertTrue(f.drops().isEmpty(),"vetoed drops leaked");
            } catch(Throwable failure) {NeoForge.EVENT_BUS.unregister(veto);f.close();throw failure;}
            NeoForge.EVENT_BUS.unregister(veto);
            MillService.removed(f.level,e.id);MillService.chunkLoaded(f.level,new net.minecraft.world.level.ChunkPos(f.root));
            h.runAfterDelay(3,()->{
                try {
                    h.assertTrue(MillStructures.get(f.level).byId(e.id)==null,"recovery not settled");
                    h.assertTrue(f.drops().stream().filter(s->s.is(Items.WHEAT)).mapToInt(ItemStack::getCount).sum()==17,"input refund count");
                    h.assertTrue(f.drops().stream().filter(s->s.is(MillRegistry.DEED.get())).mapToInt(ItemStack::getCount).sum()==1,"deed refund count");
                    MillService.removed(f.level,e.id);
                    h.assertTrue(f.drops().stream().mapToInt(ItemStack::getCount).sum()==18,"second member repaid");
                    h.succeed();
                } finally {f.close();}
            });
        });
    }

    public static final class PlacementVeto {
        final ServerLevel level;final BlockPos root;int calls;
        PlacementVeto(ServerLevel level,BlockPos root) {this.level=level;this.root=root;}
        @SubscribeEvent(priority=EventPriority.LOWEST) public void place(BlockEvent.EntityPlaceEvent event) {
            if(event.getLevel()==level && event instanceof BlockEvent.EntityMultiPlaceEvent multi
                    && multi.getReplacedBlockSnapshots().stream().anyMatch(s->s.getPos().equals(root))) {calls++;event.setCanceled(true);}
        }
    }
    public static final class DropVeto {
        final ServerLevel level;final AABB bounds;int calls;
        DropVeto(ServerLevel level,AABB bounds) {this.level=level;this.bounds=bounds;}
        @SubscribeEvent public void join(EntityJoinLevelEvent event) {
            if(event.getLevel()==level && event.getEntity() instanceof ItemEntity drop && bounds.contains(drop.position())) {calls++;event.setCanceled(true);}
        }
    }
    static final class Fixture implements AutoCloseable {
        final ServerLevel level;final ServerPlayer owner;final BlockPos root;final StructureRecord house;
        Fixture(GameTestHelper h) {
            level=h.getLevel();root=h.absolutePos(new BlockPos(3,2,3));
            owner=ManagedResourceTestPlayers.survival(level,"MillOwner");owner.setGameMode(GameType.ADVENTURE);
            var channel=MillPromptPayload.TYPE_ID;
            var open=net.neoforged.neoforge.network.payload.AdvancedOpenScreenPayload.TYPE.id();
            var data=net.neoforged.neoforge.network.payload.AdvancedContainerSetDataPayload.TYPE.id();
            ChannelAttributes.setPayloadSetup(owner.connection.getConnection(),new NetworkPayloadSetup(
                    Map.of(ConnectionProtocol.PLAY,Map.of(channel,new NetworkChannel(channel,"1"),open,new NetworkChannel(open,"1"),data,new NetworkChannel(data,"1")))));
            owner.setPos(root.getX()+.5,root.getY(),root.getZ()-2.5);
            var box=new AABB(root).inflate(4);house=new StructureRecord(owner.getUUID(),box,box,UUID.randomUUID(),"small","MILL_TEST",null,0,level.dimension());
            StructureRegionManager.registerStructure(house);
            for(int x=-2;x<=2;x++) for(int z=-2;z<=2;z++) level.setBlock(root.offset(x,-1,z),Blocks.STONE.defaultBlockState(),Block.UPDATE_ALL);
        }
        void deed() {owner.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(MillRegistry.DEED.get()));}
        MillStructures.Installation install(Direction facing) {
            deed();if(!MillService.place(owner,root.below(),facing)) throw new AssertionError("Mill placement refused: "+facing);
            return MillStructures.get(level).at(root);
        }
        int count(net.minecraft.world.item.Item item) {return BakingInventoryPlan.snapshot(owner).stream().filter(s->s.is(item)).mapToInt(ItemStack::getCount).sum();}
        List<ItemStack> drops() {return level.getEntitiesOfClass(ItemEntity.class,new AABB(root).inflate(4)).stream().map(ItemEntity::getItem).toList();}
        @Override public void close() {
            for(var e:List.copyOf(MillStructures.get(level).all())) if(e.root.equals(root)) MillStructures.get(level).remove(e);
            for(int x=-2;x<=2;x++) for(int z=-2;z<=2;z++) for(int y=-1;y<=3;y++) level.setBlock(root.offset(x,y,z),Blocks.AIR.defaultBlockState(),Block.UPDATE_ALL);
            level.getEntitiesOfClass(ItemEntity.class,new AABB(root).inflate(4)).forEach(ItemEntity::discard);
            StructureRegionManager.unregisterStructure(house);GrabbyDestructionSessions.invalidate(owner.getUUID());level.getServer().getPlayerList().remove(owner);
        }
    }
}
