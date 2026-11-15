package com.seggellion.britannia_mod.gametest;

import com.seggellion.britannia_mod.cannon.*;
import com.seggellion.britannia_mod.cannon.pile.*;
import com.seggellion.britannia_mod.baking.*;
import com.seggellion.britannia_mod.grabbyhands.destruction.*;
import com.seggellion.britannia_mod.structure.*;
import java.util.*;
import java.util.function.Consumer;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.*;
import net.neoforged.bus.api.*;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.gametest.*;
import static com.seggellion.britannia_mod.gametest.CannonTestWorld.check;

@GameTestHolder("britannia_cannon_c07") @PrefixGameTestTemplate(false)
public final class CannonPileGameTests {
    private static int serial;
    static final class Fixture implements AutoCloseable {
        final ServerLevel level;final BlockPos root;final ServerPlayer owner;StructureRecord house;
        final List<ServerPlayer> guests=new ArrayList<>();
        Fixture(GameTestHelper h){this(h.getLevel(),new BlockPos(580015+(++serial)*64,100,580015),ManagedResourceTestPlayers.survival(h.getLevel(),"c07-owner"),true);
            var warning=com.seggellion.britannia_mod.network.payload.grabby.S2COpenGrabbyDestructionPromptPayload.TYPE_ID;
            net.neoforged.neoforge.network.registration.ChannelAttributes.setPayloadSetup(owner.connection.getConnection(),new net.neoforged.neoforge.network.registration.NetworkPayloadSetup(Map.of(net.minecraft.network.ConnectionProtocol.PLAY,Map.of(warning,new net.neoforged.neoforge.network.registration.NetworkChannel(warning,"2")))));
        }
        Fixture(ServerLevel l,BlockPos root,ServerPlayer p,boolean owned){
            level=l;this.root=root;owner=p;
            for(int x=-1;x<=1;x++)for(int z=-1;z<=1;z++)l.getChunk((root.getX()>>4)+x,(root.getZ()>>4)+z);
            for(var pos:BlockPos.betweenClosed(root.offset(-3,-1,-3),root.offset(3,-1,3)))l.setBlock(pos,Blocks.STONE.defaultBlockState(),3);
            check(l.getBlockState(root).isAir(),"Fresh sky required");if(owned)house=CannonTestWorld.registerHouse(l,p.getUUID(),UUID.randomUUID(),root);
            p.setGameMode(GameType.ADVENTURE);p.getInventory().clearContent();
            stand(p,false);
        }
        CannonPileBlockEntity be(){return CannonPileService.at(level,root);}
        int count(){return be()==null?0:level.getBlockState(root).getValue(CannonPileBlock.COUNT);}
        void stand(ServerPlayer p,boolean placed){
            p.teleportTo(root.getX()+.5,root.getY(),root.getZ()-2.2);p.setNoGravity(true);
            p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES,new Vec3(root.getX()+.5,root.getY()+(placed?.12:0),root.getZ()+.5));p.setOldPosAndRot();SurvivalZoneHandler.applyTo(p);
        }
        BlockHitResult hit(ServerPlayer p){var r=p.pick(p.blockInteractionRange(),1,false);check(r instanceof BlockHitResult,"Native ray missed pile/support");return (BlockHitResult)r;}
        void click(ServerPlayer p,boolean release){if(release)com.seggellion.britannia_mod.bowlpreparation.BowlEmptyingPressState.release(p);var hit=hit(p);p.gameMode.useItemOn(p,level,p.getMainHandItem(),InteractionHand.MAIN_HAND,hit);}
        void add(ItemStack item){stand(owner,be()!=null);owner.setShiftKeyDown(false);owner.setItemInHand(InteractionHand.MAIN_HAND,item);click(owner,true);}
        void load(int n){for(int i=0;i<n;i++)add(ball("ball-"+i));check(count()==n,"Native placement count "+count()+" != "+n);}
        void pickup(ServerPlayer p){stand(p,true);p.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);p.setItemInHand(InteractionHand.OFF_HAND,ItemStack.EMPTY);p.setShiftKeyDown(true);click(p,true);p.setShiftKeyDown(false);}
        ServerPlayer guest(){var p=ManagedResourceTestPlayers.survival(level,"c07-guest");p.getInventory().clearContent();stand(p,true);guests.add(p);return p;}
        void transfer(ServerPlayer p){var id=house.getHouseUuid();StructureRegionManager.unregisterStructure(house);house=CannonTestWorld.registerHouse(level,p.getUUID(),id,root);}
        List<ItemEntity> drops(){return level.getEntitiesOfClass(ItemEntity.class,new AABB(root).inflate(8));}
        @Override public void close(){
            if(house!=null){StructureRegionManager.unregisterStructure(house);house=null;}
            if(be()!=null){owner.getInventory().clearContent();pickup(owner);if(be()!=null)level.setBlock(root,Blocks.AIR.defaultBlockState(),3);}
            BakingRecovery.get(level).deliverLoaded(level);for(var item:drops())item.discard();
            for(var pos:BlockPos.betweenClosed(root.offset(-3,-1,-3),root.offset(3,-1,3)))level.setBlock(pos,Blocks.AIR.defaultBlockState(),3);
            for(var p:guests)level.getServer().getPlayerList().remove(p);level.getServer().getPlayerList().remove(owner);
        }
    }
    static ItemStack ball(String name){var s=CannonLoadingGameTests.ball("iron");s.set(DataComponents.CUSTOM_NAME,Component.literal("C07 "+name));return s;}
    static List<ItemStack> balls(ServerPlayer p){return BakingInventoryPlan.snapshot(p).stream().filter(CannonLoad::isIronBall).toList();}
    public static final class PlaceRule {final Consumer<BlockEvent.EntityPlaceEvent> action;PlaceRule(Consumer<BlockEvent.EntityPlaceEvent> a){action=a;}@SubscribeEvent(priority=EventPriority.LOWEST)public void place(BlockEvent.EntityPlaceEvent e){action.accept(e);}}
    public static final class BreakRule {final Consumer<BlockEvent.BreakEvent> action;BreakRule(Consumer<BlockEvent.BreakEvent> a){action=a;}@SubscribeEvent(priority=EventPriority.LOWEST)public void breaking(BlockEvent.BreakEvent e){action.accept(e);}}
    public static final class DropRule {final Consumer<EntityJoinLevelEvent> action;DropRule(Consumer<EntityJoinLevelEvent> a){action=a;}@SubscribeEvent public void join(EntityJoinLevelEvent e){if(e.getEntity() instanceof ItemEntity item&&CannonLoad.isIronBall(item.getItem()))action.accept(e);}}
    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void fourNativePlacementsFifthRefusalAndExactWholePickup(GameTestHelper h){try(var f=new Fixture(h)){
        var expected=new ArrayList<ItemStack>();for(int n=1;n<=4;n++){var s=ball("unique-"+n);expected.add(s.copy());f.add(s);check(f.count()==n&&f.owner.getMainHandItem().isEmpty()&&CannonPileSources.live(f.be()),"Paid native placement failed at "+n);}
        var fifth=ball("fifth");f.add(fifth);check(f.count()==4&&fifth.getCount()==1,"Fifth was consumed or appended");f.pickup(f.owner);check(f.be()==null&&balls(f.owner).size()==4,"Full pile not retrieved");for(var item:expected)check(balls(f.owner).stream().filter(s->ItemStack.matches(s,item)).count()==1,"Per-ball components lost/duplicated");check(f.drops().isEmpty(),"Pickup also dropped balls");
    }h.succeed();}
    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void partialCountsEachReturnOnlyActualStoredItems(GameTestHelper h){for(int n=1;n<=3;n++)try(var f=new Fixture(h)){f.load(n);f.pickup(f.owner);check(f.be()==null&&balls(f.owner).size()==n,"Partial count invented/lost items");}h.succeed();}
    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void allCardinalFacingsUseSameCountAndInventoryContract(GameTestHelper h){for(var d:Direction.Plane.HORIZONTAL)try(var f=new Fixture(h)){f.stand(f.owner,false);f.owner.setYRot(d.getOpposite().toYRot());f.owner.setXRot(45);var hit=new BlockHitResult(new Vec3(f.root.getX()+.5,f.root.getY(),f.root.getZ()+.5),Direction.UP,f.root.below(),false);f.owner.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES,hit.getLocation());
        // Facing is captured from the actual player yaw; relocate around the support for each direction.
        var point=Vec3.atCenterOf(f.root).relative(d.getOpposite(),2.2);f.owner.teleportTo(point.x,f.root.getY(),point.z);f.owner.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES,Vec3.atLowerCornerOf(f.root).add(.5,0,.5));f.owner.setItemInHand(InteractionHand.MAIN_HAND,ball(d.getName()));f.click(f.owner,true);check(f.count()==1&&f.be().getBlockState().getValue(CannonPileBlock.FACING)==f.owner.getDirection().getOpposite(),"Facing placement mismatch");
    }h.succeed();}
    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void fullInventoryPreservesWholePileUntilFourDestinationsExist(GameTestHelper h){try(var f=new Fixture(h)){f.load(4);for(int i=0;i<36;i++)f.owner.getInventory().setItem(i,new ItemStack(Items.STONE,64));f.pickup(f.owner);check(f.count()==4&&balls(f.owner).isEmpty(),"Only two empty hands caused partial payout");f.owner.getInventory().setItem(9,ItemStack.EMPTY);f.owner.getInventory().setItem(10,ItemStack.EMPTY);f.pickup(f.owner);check(f.be()==null&&balls(f.owner).size()==4,"Four destinations did not admit pickup");}h.succeed();}
    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void ordinaryEmptyHandAndOccupiedOffhandDoNotPickUp(GameTestHelper h){try(var f=new Fixture(h)){f.load(2);f.stand(f.owner,true);f.owner.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);f.click(f.owner,true);check(f.count()==2,"Plain use picked up pile");f.owner.setShiftKeyDown(true);f.owner.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(Items.TORCH));f.click(f.owner,true);check(f.count()==2,"Occupied offhand allowed pickup");f.owner.setShiftKeyDown(false);}h.succeed();}
    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void heldPressAndOffhandReplayCannotAppendOrReversePlacement(GameTestHelper h){try(var f=new Fixture(h)){f.add(ball("one"));f.stand(f.owner,true);f.owner.setItemInHand(InteractionHand.MAIN_HAND,ball("second"));var hit=f.hit(f.owner);f.owner.gameMode.useItemOn(f.owner,f.level,f.owner.getMainHandItem(),InteractionHand.MAIN_HAND,hit);f.owner.gameMode.useItemOn(f.owner,f.level,f.owner.getMainHandItem(),InteractionHand.OFF_HAND,hit);check(f.count()==1&&!f.owner.getMainHandItem().isEmpty(),"Same press/offhand appended");f.click(f.owner,true);check(f.count()==2,"Released press did not append");}h.succeed();}
    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void creativeAndMixedPilesRefundOnlyPaidEntries(GameTestHelper h){try(var f=new Fixture(h)){f.owner.setGameMode(GameType.CREATIVE);f.add(ball("free-a"));check(f.owner.getMainHandItem().getCount()==1,"Creative consumed item");f.owner.setGameMode(GameType.ADVENTURE);f.add(ball("paid-a"));f.owner.setGameMode(GameType.CREATIVE);f.add(ball("free-b"));f.owner.setGameMode(GameType.ADVENTURE);f.add(ball("paid-b"));f.pickup(f.owner);check(balls(f.owner).size()==2&&balls(f.owner).stream().allMatch(s->s.getHoverName().getString().contains("paid")),"Free credits refunded");}try(var f=new Fixture(h)){f.owner.setGameMode(GameType.CREATIVE);f.load(4);f.owner.setGameMode(GameType.ADVENTURE);f.owner.getInventory().clearContent();f.pickup(f.owner);check(f.be()==null&&balls(f.owner).isEmpty(),"Creative pile minted items");}h.succeed();}
    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void publicOpenGroundPileUsesExistingGeographicAccess(GameTestHelper h){try(var f=new Fixture(h)){StructureRegionManager.unregisterStructure(f.house);f.house=null;f.load(2);var guest=f.guest();f.pickup(guest);check(f.be()==null&&balls(guest).size()==2,"Public pile incorrectly bound to creator");}h.succeed();}
    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void foreignHouseRefusesAndCurrentOwnerInheritsPile(GameTestHelper h){try(var f=new Fixture(h)){f.load(2);var guest=f.guest();f.pickup(guest);check(f.count()==2&&balls(guest).isEmpty(),"Stranger took pile");guest.setItemInHand(InteractionHand.MAIN_HAND,ball("foreign"));f.stand(guest,true);f.click(guest,true);check(f.count()==2&&guest.getMainHandItem().getCount()==1,"Stranger appended");f.transfer(guest);f.pickup(f.owner);check(f.count()==2,"Former owner retained rights");f.pickup(guest);check(f.be()==null&&balls(guest).size()==2,"Current owner did not inherit");}h.succeed();}
    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void nonIronAndOverstackedLegacyInputsRemainUntouched(GameTestHelper h){try(var f=new Fixture(h)){var gold=CannonLoadingGameTests.ball("gold");f.add(gold);check(f.be()==null&&gold.getCount()==1,"Legacy non-iron accepted/consumed");var over=ball("over");over.setCount(4);f.add(over);check(f.be()==null&&over.getCount()==4,"Illegal legacy count normalized/lost");var override=ball("stack-override");override.set(DataComponents.MAX_STACK_SIZE,64);f.add(override);check(f.be()==null&&ItemStack.matches(override,f.owner.getMainHandItem()),"Legacy stack override accepted/normalized");}h.succeed();}
    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void latePlacementVetoAndInventoryCallbackEditRollbackExactly(GameTestHelper h){try(var f=new Fixture(h)){var veto=new PlaceRule(e->{if(e.getPos().equals(f.root))e.setCanceled(true);});NeoForge.EVENT_BUS.register(veto);try{f.add(ball("first"));check(f.be()==null&&balls(f.owner).size()==1&&BakingRecovery.get(f.level).owedCount()==0,"Veto spent or queued staged input");}finally{NeoForge.EVENT_BUS.unregister(veto);}
        f.load(1);var before=f.be().contents().save(f.level.registryAccess());var edit=new PlaceRule(e->{if(e.getPos().equals(f.root))f.owner.getInventory().setItem(8,new ItemStack(Items.DIRT));});NeoForge.EVENT_BUS.register(edit);try{f.add(ball("new"));check(f.count()==1&&before.equals(f.be().contents().save(f.level.registryAccess()))&&f.owner.getInventory().getItem(8).is(Items.DIRT)&&f.owner.getMainHandItem().getCount()==1,"Callback inventory overwritten or pile paid");}finally{NeoForge.EVENT_BUS.unregister(edit);}
    }h.succeed();}
    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void cancelledBreakQueriesPreservePickupAndConfirmedRemoval(GameTestHelper h){try(var f=new Fixture(h)){f.load(3);var veto=new BreakRule(e->{if(e.getPos().equals(f.root))e.setCanceled(true);});NeoForge.EVENT_BUS.register(veto);try{f.pickup(f.owner);check(f.count()==3&&balls(f.owner).isEmpty(),"Pickup bypassed external veto");check(!CannonPileService.destroy(f.owner,f.be())&&f.count()==3,"Removal bypassed external veto");}finally{NeoForge.EVENT_BUS.unregister(veto);}}h.succeed();}
    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void cancelledDropAdmissionStaysOwedAndRetriesExactFourStacks(GameTestHelper h){try(var f=new Fixture(h)){f.load(4);var expected=f.be().contents().paid();var veto=new DropRule(e->e.setCanceled(true));NeoForge.EVENT_BUS.register(veto);try{f.level.setBlock(f.root,Blocks.AIR.defaultBlockState(),3);BakingRecovery.get(f.level).deliverLoaded(f.level);check(f.drops().isEmpty()&&BakingRecovery.get(f.level).owedCount()==4,"Cancelled drop lost/duplicated debt");var saved=BakingRecovery.get(f.level).save(new CompoundTag(),f.level.registryAccess());check(saved.getList("Debts",Tag.TAG_COMPOUND).size()==1,"One pile created multiple debts");}finally{NeoForge.EVENT_BUS.unregister(veto);}BakingRecovery.get(f.level).deliverLoaded(f.level);BakingRecovery.get(f.level).deliverLoaded(f.level);check(f.drops().size()==4&&BakingRecovery.get(f.level).owedCount()==0,"Retry not exactly four");for(var stack:expected)check(f.drops().stream().filter(e->ItemStack.matches(stack,e.getItem())&&f.owner.getUUID().equals(e.getTarget())).count()==1,"Recovered components/recipient wrong");}h.succeed();}
    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void supportLossRecoversOnceAndExplosionPistonPoliciesAreInert(GameTestHelper h){try(var f=new Fixture(h)){f.load(3);check(f.be().getBlockState().getPistonPushReaction()==net.minecraft.world.level.material.PushReaction.BLOCK,"Piston can transport pile");f.level.setBlock(f.root.below(),Blocks.AIR.defaultBlockState(),3);CannonPileService.supportChanged(f.level,f.root);CannonPileService.supportChanged(f.level,f.root);check(f.be()==null&&BakingRecovery.get(f.level).owedCount()==3,"Support loss incorrect debt");BakingRecovery.get(f.level).deliverLoaded(f.level);check(f.drops().size()==3,"Support loss paid twice");}h.succeed();}
    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void metadataAndLiveIdentitySurviveBlockEntityAndChunkSerialization(GameTestHelper h){try(var f=new Fixture(h)){f.load(4);var before=f.be().contents().save(f.level.registryAccess());var id=f.be().id();var saved=f.be().saveWithFullMetadata(f.level.registryAccess());var chunk=f.level.getChunkAt(f.root);var attachments=chunk.writeAttachmentsToNBT(f.level.registryAccess());chunk.readAttachmentsFromNBT(f.level.registryAccess(),attachments);var loaded=(CannonPileBlockEntity)BlockEntity.loadStatic(f.root,f.level.getBlockState(f.root),saved,f.level.registryAccess());f.level.setBlockEntity(loaded);check(loaded.id().equals(id)&&CannonPileSources.live(loaded)&&before.equals(loaded.contents().save(f.level.registryAccess())),"Reload changed identity/items");f.pickup(f.owner);check(balls(f.owner).size()==4&&f.be()==null,"Reloaded pile could not pay");}h.succeed();}
    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void consumedSnapshotCannotResurrectPaidItems(GameTestHelper h){try(var f=new Fixture(h)){f.load(4);var state=f.be().getBlockState();var saved=f.be().saveWithFullMetadata(f.level.registryAccess());f.pickup(f.owner);check(balls(f.owner).size()==4,"Initial payout failed");f.owner.getInventory().clearContent();f.level.setBlock(f.root,state,3);var copy=(CannonPileBlockEntity)BlockEntity.loadStatic(f.root,state,saved,f.level.registryAccess());f.level.setBlockEntity(copy);check(!CannonPileSources.live(copy),"Retired source resurrected");f.pickup(f.owner);check(balls(f.owner).isEmpty()&&f.count()==4,"Old snapshot repaid");CannonPileService.supportChanged(f.level,f.root);check(f.be()==null&&BakingRecovery.get(f.level).owedCount()==0,"Consumed snapshot generated recovery debt");}h.succeed();}
    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void corruptedCountDoesNotManufactureBallsAndOpaqueEvidencePersists(GameTestHelper h){try(var f=new Fixture(h)){f.load(2);f.level.setBlock(f.root,f.be().getBlockState().setValue(CannonPileBlock.COUNT,4),3);f.pickup(f.owner);check(f.count()==4&&balls(f.owner).isEmpty(),"State COUNT minted defaults");f.level.setBlock(f.root,Blocks.AIR.defaultBlockState(),3);check(BakingRecovery.get(f.level).owedCount()==2,"Actual paid payload not retained");BakingRecovery.get(f.level).deliverLoaded(f.level);for(var e:f.drops())e.discard();
        f.load(1);var bad=f.be().saveWithFullMetadata(f.level.registryAccess());bad.getCompound("Contents").putInt("Schema",99);var loaded=(CannonPileBlockEntity)BlockEntity.loadStatic(f.root,f.be().getBlockState(),bad,f.level.registryAccess());f.level.setBlockEntity(loaded);f.level.setBlock(f.root,Blocks.AIR.defaultBlockState(),3);var journal=BakingRecovery.get(f.level).save(new CompoundTag(),f.level.registryAccess());check(BakingRecovery.get(f.level).owedCount()==0&&journal.getList("Rejected",Tag.TAG_COMPOUND).stream().anyMatch(t->((CompoundTag)t).contains("PileEvidence")),"Corrupt original was lost/interpreted as balls");
    }h.succeed();}
    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void axeConfirmationIsOneUseAndAppendMakesOldQuestionStale(GameTestHelper h){try(var f=new Fixture(h)){f.load(2);f.owner.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(com.seggellion.britannia_mod.registry.ItemRegistry.TWO_HANDED_AXE.get()));f.stand(f.owner,true);f.click(f.owner,true);var old=GrabbyDestructionSessions.pending(f.owner.getUUID()).orElseThrow();f.add(ball("changed"));f.owner.setItemInHand(InteractionHand.MAIN_HAND,old.expectedTool());GrabbyDestructionService.confirm(f.owner,old.sessionId());check(f.count()==3&&BakingRecovery.get(f.level).owedCount()==0,"Stale question removed new pile");f.stand(f.owner,true);f.click(f.owner,true);var current=GrabbyDestructionSessions.pending(f.owner.getUUID()).orElseThrow();GrabbyDestructionService.confirm(f.owner,current.sessionId());GrabbyDestructionService.confirm(f.owner,current.sessionId());check(f.be()==null&&BakingRecovery.get(f.level).owedCount()==3,"Confirmation not once-only");}h.succeed();}
    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void ordinaryAuthorizedBreakUsesPaidQueueWithoutAxeHarvestLoot(GameTestHelper h){try(var f=new Fixture(h)){f.load(4);f.owner.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(com.seggellion.britannia_mod.registry.ItemRegistry.TWO_HANDED_AXE.get()));f.stand(f.owner,true);var event=new BlockEvent.BreakEvent(f.level,f.root,f.level.getBlockState(f.root),f.owner);NeoForge.EVENT_BUS.post(event);check(event.isCanceled()&&f.be()==null&&BakingRecovery.get(f.level).owedCount()==4&&f.drops().isEmpty(),"Native break did not use exact queue or gave axe loot");}h.succeed();}
    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void recoveredBallsRemainOrdinaryLoadableAmmunition(GameTestHelper h){try(var f=new Fixture(h)){f.load(1);f.pickup(f.owner);var load=CannonLoad.empty().insert(CannonLoadingGameTests.keg(f.level),true,f.level.registryAccess()).orElseThrow().insert(new ItemStack(com.seggellion.britannia_mod.registry.ItemRegistry.COTTON.get()),true,f.level.registryAccess()).orElseThrow();check(load.insert(balls(f.owner).getFirst(),true,f.level.registryAccess()).orElseThrow().stage()==CannonLoad.Stage.LOADED,"Pile output is not ordinary ammunition");}h.succeed();}
    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void reentrantPlacementAndStagedSavesCannotCreateExtraCredits(GameTestHelper h){try(var f=new Fixture(h)){f.load(1);var previous=f.be().contents().save(f.level.registryAccess());int[] callbacks={0};var listener=new PlaceRule(e->{if(e.getPos().equals(f.root)){callbacks[0]++;check(!CannonPileService.use(f.owner,f.hit(f.owner)),"Reentrant source use accepted");check(f.be().saveWithFullMetadata(f.level.registryAccess()).getCompound("Contents").equals(previous),"Unpaid staged input serialized as paid");}});NeoForge.EVENT_BUS.register(listener);try{f.add(ball("reentrant"));check(callbacks[0]==1&&f.count()==2&&f.owner.getMainHandItem().isEmpty(),"Reentrant placement duplicated or lost input");}finally{NeoForge.EVENT_BUS.unregister(listener);}}h.succeed();}
    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void callbackRemovalRecoversPreviousPaidPayloadAndNeverUnpaidAppend(GameTestHelper h){try(var f=new Fixture(h)){f.load(1);var previous=f.be().contents().paid().getFirst();var listener=new PlaceRule(e->{if(e.getPos().equals(f.root))f.level.setBlock(f.root,Blocks.AIR.defaultBlockState(),3);});NeoForge.EVENT_BUS.register(listener);try{f.add(ball("unpaid"));check(f.be()==null&&f.owner.getMainHandItem().getCount()==1&&BakingRecovery.get(f.level).owedCount()==1,"Removed staged append lost or refunded unpaid input");}finally{NeoForge.EVENT_BUS.unregister(listener);}BakingRecovery.get(f.level).deliverLoaded(f.level);check(f.drops().size()==1&&ItemStack.matches(previous,f.drops().getFirst().getItem()),"Previous paid payload changed");}h.succeed();}
    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void ownerChangeDuringPlacementCallbackRefusesNewInput(GameTestHelper h){try(var f=new Fixture(h)){f.load(1);var buyer=f.guest();var listener=new PlaceRule(e->{if(e.getPos().equals(f.root))f.transfer(buyer);});NeoForge.EVENT_BUS.register(listener);try{f.add(ball("sale"));check(f.count()==1&&f.owner.getMainHandItem().getCount()==1,"Commit used stale house authority");}finally{NeoForge.EVENT_BUS.unregister(listener);}f.pickup(buyer);check(f.be()==null&&balls(buyer).size()==1,"Buyer could not retrieve existing payment");}h.succeed();}
    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void borderBuildHeightAndUnloadedTargetsFailWithoutLoadingChunks(GameTestHelper h){try(var f=new Fixture(h)){var border=f.level.getWorldBorder();double x=border.getCenterX(),z=border.getCenterZ(),size=border.getSize();try{border.setCenter(f.root.getX()+1000,f.root.getZ()+1000);border.setSize(16);f.add(ball("outside"));check(f.be()==null&&f.owner.getMainHandItem().getCount()==1,"Border bypass");}finally{border.setCenter(x,z);border.setSize(size);}var far=new BlockPos(29000000,100,29000000);check(!CannonPileService.available(f.level,far),"Expected unloaded target");check(!CannonPileService.use(f.owner,new BlockHitResult(Vec3.atCenterOf(far),Direction.UP,far,false)),"Forged far target accepted");check(f.level.getChunkSource().getChunkNow(far.getX()>>4,far.getZ()>>4)==null,"Forged interaction loaded target");check(!CannonPileService.available(f.level,f.root.atY(f.level.getMaxBuildHeight())),"Outside build height accepted");}h.succeed();}
    static final class ThrowingMenu extends net.minecraft.world.inventory.AbstractContainerMenu {
        ThrowingMenu(){super(null,91);}
        @Override public ItemStack quickMoveStack(net.minecraft.world.entity.player.Player p,int i){return ItemStack.EMPTY;}
        @Override public boolean stillValid(net.minecraft.world.entity.player.Player p){return true;}
        @Override public void broadcastChanges(){throw new IllegalStateException("C07 deliberate notification failure");}
    }
    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void notificationFailureAfterInventoryCommitCannotRestorePaidSource(GameTestHelper h){try(var f=new Fixture(h)){var old=f.owner.containerMenu;try{f.owner.containerMenu=new ThrowingMenu();f.load(4);check(f.owner.getMainHandItem().isEmpty(),"Notification failure restored consumed input");f.pickup(f.owner);check(f.be()==null&&balls(f.owner).size()==4&&BakingRecovery.get(f.level).owedCount()==0,"Notification failure restored source behind paid inventory");}finally{f.owner.containerMenu=old;}}h.succeed();}
}
