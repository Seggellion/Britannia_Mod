package com.seggellion.britannia_mod.gametest;

import java.util.*;
import java.util.function.Consumer;
import com.seggellion.britannia_mod.cannon.*;
import com.seggellion.britannia_mod.cannon.tree.*;
import com.seggellion.britannia_mod.appliance.ApplianceRegistry;
import com.seggellion.britannia_mod.registry.ItemRegistry;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.features.TreeFeatures;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.*;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.*;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.gametest.*;
import static com.seggellion.britannia_mod.gametest.CannonTestWorld.check;

@GameTestHolder("britannia_cannon_c06") @PrefixGameTestTemplate(false)
public final class CannonTreeGameTests {
    static final class Fixture implements AutoCloseable {
        final CannonTestWorld f;final CannonStructures.Installation cannon;final BlockPos root;CannonTree tree;
        Fixture(GameTestHelper h,boolean generated){
            f=CannonFiringGameTests.fixture(h);cannon=f.install();root=f.root.offset(0,0,-24);
            f.level.setBlock(root.below(),Blocks.DIRT.defaultBlockState(),50);
            if(generated){
                var feature=f.level.registryAccess().registryOrThrow(Registries.CONFIGURED_FEATURE).getHolderOrThrow(TreeFeatures.OAK).value();
                check(feature.place(f.level,f.level.getChunkSource().getGenerator(),RandomSource.create(624),root),"Vanilla oak generation failed");
                tree=CannonTreeProvenance.at(f.level,root);check(tree!=null,"Successful configured oak was not positively recorded");
            }else{
                var map=new HashMap<BlockPos,net.minecraft.world.level.block.state.BlockState>();
                for(int y=0;y<4;y++){var p=root.above(y);f.level.setBlock(p,Blocks.OAK_LOG.defaultBlockState(),50);map.put(p,f.level.getBlockState(p));}
                for(int x=-1;x<=1;x++)for(int z=-1;z<=1;z++){var p=root.offset(x,4,z);f.level.setBlock(p,Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.DISTANCE,1),50);map.put(p,f.level.getBlockState(p));}
                tree=new CannonTree(UUID.randomUUID(),root,map);
            }
            f.owner.getInventory().clearContent();f.owner.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.FLINT_AND_STEEL));
        }
        CannonballProjectile ball(){var b=new CannonballProjectile(CannonRegistry.PROJECTILE.get(),f.level);b.initialize(f.owner,cannon,CannonBallistics.DEFAULTS);b.commit();return b;}
        CannonTreeImpact.Result hit(){return CannonTreeImpact.hit(ball(),root);}
        void mark(){check(CannonTreeProvenance.record(f.level,tree),"Explicit tree record refused");}
        int kindling(){return f.owner.getInventory().items.stream().filter(s->s.is(ApplianceRegistry.TINDER.get())).mapToInt(ItemStack::getCount).sum()+(f.owner.getOffhandItem().is(ApplianceRegistry.TINDER.get())?f.owner.getOffhandItem().getCount():0);}
        boolean intact(){return tree.members().entrySet().stream().allMatch(e->CannonTree.same(e.getValue(),f.level.getBlockState(e.getKey())));}
        @Override public void close(){CannonTreeProvenance.forget(f.level,tree);for(var p:tree.members().keySet())f.level.setBlock(p,Blocks.AIR.defaultBlockState(),50);f.level.setBlock(root.below(),Blocks.AIR.defaultBlockState(),50);f.close();}
    }
    public static final class BreakRule {
        final Consumer<BlockEvent.BreakEvent> action;BreakRule(Consumer<BlockEvent.BreakEvent> action){this.action=action;}
        @SubscribeEvent(priority=EventPriority.LOWEST) public void breaking(BlockEvent.BreakEvent e){action.accept(e);}
    }
    public static final class ImpactVeto {
        int calls;
        @SubscribeEvent(priority=EventPriority.LOWEST) public void impact(ProjectileImpactEvent e){if(e.getProjectile() instanceof CannonballProjectile){calls++;e.setCanceled(true);}}
    }
    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void actualPaidShotConvertsOneGeneratedOakWithoutOriginalDrops(GameTestHelper h){try(var t=new Fixture(h,true)){
        // The R1 socket is six pixels lower. Aim two degrees up to reach this same 24-block target;
        // trajectory physics and the generated tree fixture remain unchanged.
        CannonRevisionGameTests.fixturePose(t.f.level,t.cannon,new CannonAim(0,2));
        var f=t.f;CannonLoadingGameTests.load(f);check(CannonFiringGameTests.fire(f,t.cannon),"Paid shot refused");var b=CannonFiringGameTests.balls(f).getFirst();
        for(int i=0;i<50&&!b.isRemoved();i++)b.tick();
        check(b.isRemoved()&&b.treeResult()==CannonTreeImpact.Result.CONVERTED,"Generated tree impact refused: "+b.treeResult());
        check(t.tree.members().keySet().stream().allMatch(p->f.level.getBlockState(p).isAir())&&t.kindling()==t.tree.yield(),"Whole tree/yield mismatch");
        check(f.level.getEntitiesOfClass(ItemEntity.class,new AABB(t.root).inflate(10)).isEmpty(),"Vanilla drops duplicated kindling");check(t.cannon.contents().isEmpty(),"Impact restored committed load");
    }h.succeed();}
    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void unknownHistoricalTreeAndLogBuildingRemainUntouched(GameTestHelper h){try(var t=new Fixture(h,false)){check(t.hit()==CannonTreeImpact.Result.UNKNOWN&&t.intact()&&t.kindling()==0,"Unknown wood harvested");}h.succeed();}
    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void explicitHistoricalRecordConvertsAndCannotPayTwice(GameTestHelper h){try(var t=new Fixture(h,false)){t.mark();var b=t.ball();check(CannonTreeImpact.hit(b,t.root)==CannonTreeImpact.Result.CONVERTED&&t.kindling()==6,"Marked tree yield incorrect");check(CannonTreeImpact.hit(b,t.root)==CannonTreeImpact.Result.UNKNOWN&&t.kindling()==6,"Duplicate impact paid twice");}h.succeed();}
    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void fullPackKeepsEntireRecordedTree(GameTestHelper h){try(var t=new Fixture(h,true)){for(int i=0;i<36;i++)t.f.owner.getInventory().setItem(i,new ItemStack(Items.STONE,64));t.f.owner.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(Items.STONE,64));check(t.hit()==CannonTreeImpact.Result.NO_ROOM&&t.intact()&&t.kindling()==0,"Full inventory destroyed source");t.f.owner.getInventory().setItem(9,ItemStack.EMPTY);check(t.hit()==CannonTreeImpact.Result.CONVERTED,"Free destination did not admit yield");}h.succeed();}
    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void creativeLaunchAndLaterModeSwitchCannotHarvest(GameTestHelper h){try(var t=new Fixture(h,true)){
        t.f.owner.setGameMode(GameType.CREATIVE);var creative=t.ball();t.f.owner.setGameMode(GameType.ADVENTURE);check(CannonTreeImpact.hit(creative,t.root)==CannonTreeImpact.Result.INELIGIBLE,"Creative launch became economic");var paid=t.ball();t.f.owner.setGameMode(GameType.CREATIVE);check(CannonTreeImpact.hit(paid,t.root)==CannonTreeImpact.Result.INELIGIBLE&&t.intact()&&t.kindling()==0,"Creative impact harvested");
    }h.succeed();}
    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void disconnectedShooterCannotHarvest(GameTestHelper h){try(var t=new Fixture(h,true)){var b=t.ball();t.f.detachOwner();check(CannonTreeImpact.hit(b,t.root)==CannonTreeImpact.Result.INELIGIBLE&&t.intact(),"Offline actor harvested");}h.succeed();}
    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void strangerHouseProtectsAllMembers(GameTestHelper h){try(var t=new Fixture(h,true)){var house=CannonTestWorld.registerHouse(t.f.level,UUID.randomUUID(),UUID.randomUUID(),t.root);try{check(t.hit()==CannonTreeImpact.Result.PROTECTED&&t.intact()&&t.kindling()==0,"Foreign house tree harvested");}finally{com.seggellion.britannia_mod.structure.StructureRegionManager.unregisterStructure(house);}}h.succeed();}
    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void lateBreakVetoKeepsAllMembersAndPayout(GameTestHelper h){try(var t=new Fixture(h,true)){int[] count={0};var veto=new BreakRule(e->{if(e.getLevel()==t.f.level&&t.tree.members().containsKey(e.getPos())&&++count[0]==t.tree.members().size())e.setCanceled(true);});NeoForge.EVENT_BUS.register(veto);try{check(t.hit()==CannonTreeImpact.Result.PROTECTED&&t.intact()&&t.kindling()==0&&count[0]==t.tree.members().size(),"Late veto mutated tree or lost query");}finally{NeoForge.EVENT_BUS.unregister(veto);}}h.succeed();}
    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void lateProjectileVetoRunsBeforeConversion(GameTestHelper h){try(var t=new Fixture(h,true)){
        CannonRevisionGameTests.fixturePose(t.f.level,t.cannon,new CannonAim(0,2));
        CannonLoadingGameTests.load(t.f);check(CannonFiringGameTests.fire(t.f,t.cannon),"Shot failed");var b=CannonFiringGameTests.balls(t.f).getFirst();var veto=new ImpactVeto();NeoForge.EVENT_BUS.register(veto);try{for(int i=0;i<50&&!b.isRemoved();i++)b.tick();check(veto.calls==1&&b.resolution()!=null&&b.resolution().kind()==CannonFlightTrace.Kind.TREE&&b.isRemoved()&&b.treeResult()==null&&t.intact()&&t.kindling()==0,"Projectile veto arrived after harvest or target was missed");}finally{NeoForge.EVENT_BUS.unregister(veto);}}h.succeed();}
    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void callbackInventoryEditsAbortBeforeMutation(GameTestHelper h){try(var t=new Fixture(h,true)){var edit=new BreakRule(e->{if(e.getLevel()==t.f.level)t.f.owner.getInventory().setItem(8,new ItemStack(Items.DIRT));});NeoForge.EVENT_BUS.register(edit);try{check(t.hit()==CannonTreeImpact.Result.CHANGED&&t.intact()&&t.kindling()==0&&t.f.owner.getInventory().getItem(8).is(Items.DIRT),"Callback inventory edit overwritten");}finally{NeoForge.EVENT_BUS.unregister(edit);}}h.succeed();}
    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void reentrantImpactRefusesAndAxeQueryHasNoAxeLoot(GameTestHelper h){try(var t=new Fixture(h,true)){t.f.owner.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(ItemRegistry.TWO_HANDED_AXE.get()));var b=t.ball();var nested=new ArrayList<CannonTreeImpact.Result>();var rule=new BreakRule(e->{if(e.getLevel()==t.f.level)nested.add(CannonTreeImpact.hit(b,t.root));});NeoForge.EVENT_BUS.register(rule);try{check(CannonTreeImpact.hit(b,t.root)==CannonTreeImpact.Result.CONVERTED&&nested.stream().allMatch(r->r==CannonTreeImpact.Result.BUSY)&&t.kindling()==t.tree.yield(),"Nested impact/axe side effects escaped");check(t.f.level.getEntitiesOfClass(ItemEntity.class,new AABB(t.root).inflate(10)).isEmpty(),"Axe query produced loot");}finally{NeoForge.EVENT_BUS.unregister(rule);}}h.succeed();}
    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void replacementInvalidatesProofEvenWhenOriginalStateReturns(GameTestHelper h){try(var t=new Fixture(h,true)){var state=t.f.level.getBlockState(t.root);t.f.level.setBlock(t.root,Blocks.AIR.defaultBlockState(),50);t.f.level.setBlock(t.root,state,50);check(t.hit()==CannonTreeImpact.Result.UNKNOWN&&t.intact(),"Replaced log retained generation proof");}h.succeed();}
    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void touchingUnknownWoodRefusesWholeTree(GameTestHelper h){try(var t=new Fixture(h,true)){var p=t.root.east();t.f.level.setBlock(p,Blocks.OAK_LOG.defaultBlockState(),50);try{check(t.hit()==CannonTreeImpact.Result.UNAVAILABLE&&t.intact()&&t.kindling()==0,"Attached building harvested");}finally{t.f.level.setBlock(p,Blocks.AIR.defaultBlockState(),50);}}h.succeed();}
    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void savedRecordsAndFlightRetainEligibilityWhileC05FlightFailsClosed(GameTestHelper h){try(var t=new Fixture(h,true)){
        for(var cp:CannonTreeProvenance.chunks(t.tree)){var ch=t.f.level.getChunkSource().getChunkNow(cp.x,cp.z);var saved=CannonTreeData.get(ch).save();ch.setData(CannonTreeData.TYPE.get(),CannonTreeData.load(saved));}
        var tag=t.ball().saveWithoutId(new CompoundTag());var restored=new CannonballProjectile(CannonRegistry.PROJECTILE.get(),t.f.level);restored.load(tag);check(restored.treeEligible(),"C06 flight eligibility lost");
        tag.putInt("CannonFlightSchema",1);tag.remove("TreeEligible");var old=new CannonballProjectile(CannonRegistry.PROJECTILE.get(),t.f.level);old.load(tag);check(old.committed()&&!old.treeEligible()&&CannonTreeImpact.hit(old,t.root)==CannonTreeImpact.Result.INELIGIBLE,"C05 flight gained retroactive harvest permission");check(CannonTreeImpact.hit(restored,t.root)==CannonTreeImpact.Result.CONVERTED,"Restored source/flight could not harvest");
    }h.succeed();}
    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void historicalInspectionDoesNotRecordAndPersistentLeavesRefuse(GameTestHelper h){try(var t=new Fixture(h,false)){check(CannonTreeCommands.inspect(t.f.level,t.root)!=null&&CannonTreeProvenance.at(t.f.level,t.root)==null,"Preview recorded provenance");var p=t.root.above(4);t.f.level.setBlock(p,Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT,true),50);check(CannonTreeCommands.inspect(t.f.level,t.root)==null&&t.hit()==CannonTreeImpact.Result.UNKNOWN,"Player persistent leaves accepted");}h.succeed();}
    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void saplingGrowthRecordsSuccessfulVanillaTree(GameTestHelper h){try(var t=new Fixture(h,false)){
        for(var p:t.tree.members().keySet())t.f.level.setBlock(p,Blocks.AIR.defaultBlockState(),50);
        var sapling=Blocks.OAK_SAPLING.defaultBlockState().setValue(SaplingBlock.STAGE,1);t.f.level.setBlock(t.root,sapling,50);
        ((SaplingBlock)Blocks.OAK_SAPLING).advanceTree(t.f.level,t.root,sapling,RandomSource.create(624));
        var recorded=CannonTreeProvenance.at(t.f.level,t.root);check(recorded!=null,"Actual sapling growth not recorded");t.tree=recorded;check(t.hit()==CannonTreeImpact.Result.CONVERTED,"Grown tree could not convert");
    }h.succeed();}
    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void missingCrossChunkCopyRefusesWithoutRepairingOrLoading(GameTestHelper h){try(var t=new Fixture(h,true)){
        check(CannonTreeProvenance.chunks(t.tree).size()>1,"Cross-chunk fixture did not cross boundary");
        var cp=CannonTreeProvenance.chunks(t.tree).stream().filter(p->p.x!=(t.root.getX()>>4)||p.z!=(t.root.getZ()>>4)).findFirst().orElseThrow();
        var ch=t.f.level.getChunkSource().getChunkNow(cp.x,cp.z);ch.removeData(CannonTreeData.TYPE.get());
        check(t.hit()==CannonTreeImpact.Result.UNAVAILABLE&&t.intact()&&t.kindling()==0&&!ch.hasData(CannonTreeData.TYPE.get()),"Missing copy was guessed/repaired or partial source harvested");
        var far=t.root.offset(1000000,0,1000000);check(t.f.level.getChunkSource().getChunkNow(far.getX()>>4,far.getZ()>>4)==null,"Expected unloaded target");
        check(CannonTreeCommands.inspect(t.f.level,far)==null&&CannonTreeProvenance.at(t.f.level,far)==null&&t.f.level.getChunkSource().getChunkNow(far.getX()>>4,far.getZ()>>4)==null,"Inspection forced an unloaded chunk");
    }h.succeed();}
    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void callbackWorldEditAndExceptionCannotMintOrRemoveOtherMembers(GameTestHelper h){try(var t=new Fixture(h,true)){
        var edit=new BreakRule(e->{if(e.getPos().equals(t.root))t.f.level.setBlock(t.root,Blocks.STONE.defaultBlockState(),50);});NeoForge.EVENT_BUS.register(edit);
        try{check(t.hit()==CannonTreeImpact.Result.CHANGED&&t.kindling()==0,"Changed source paid");for(var e:t.tree.members().entrySet())if(!e.getKey().equals(t.root))check(CannonTree.same(e.getValue(),t.f.level.getBlockState(e.getKey())),"Planner removed another member after edit");}finally{NeoForge.EVENT_BUS.unregister(edit);}
        t.f.level.setBlock(t.root,t.tree.members().get(t.root),50);t.mark();
        var fail=new BreakRule(e->{if(e.getPos().equals(t.root))throw new IllegalStateException("C06 deliberate preflight callback failure");});NeoForge.EVENT_BUS.register(fail);
        try{check(t.hit()==CannonTreeImpact.Result.FAILED&&t.intact()&&t.kindling()==0,"Failed protection callback minted/removed tree");}finally{NeoForge.EVENT_BUS.unregister(fail);}
    }h.succeed();}
    static final class Output implements net.minecraft.commands.CommandSource {
        final List<String> lines=new ArrayList<>();public void sendSystemMessage(net.minecraft.network.chat.Component c){lines.add(c.getString());}
        public boolean acceptsSuccess(){return true;}public boolean acceptsFailure(){return true;}public boolean shouldInformAdmins(){return false;}
    }
    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void historicalMarkRequiresOperatorExactConfirmationAndIsSingleUse(GameTestHelper h)throws Exception{try(var t=new Fixture(h,false)){
        var output=new Output();var source=t.f.owner.createCommandSourceStack().withSource(output);var dispatcher=t.f.level.getServer().getCommands().getDispatcher();
        check(!dispatcher.getRoot().getChild("cannon_tree").canUse(source.withPermission(0)),"Non-operator received marking command");source=source.withPermission(2);
        check(dispatcher.execute("cannon_tree inspect "+t.root.getX()+" "+t.root.getY()+" "+t.root.getZ(),source)==1&&CannonTreeProvenance.at(t.f.level,t.root)==null,"Admin preview recorded tree");
        String confirmation=output.lines.getLast().substring(output.lines.getLast().lastIndexOf(' ')+1);
        check(dispatcher.execute("cannon_tree mark "+confirmation,source)==1&&CannonTreeProvenance.at(t.f.level,t.root)!=null,"Explicit admin confirmation failed");
        check(dispatcher.execute("cannon_tree mark "+confirmation,source)==0,"Confirmation reused");check(t.hit()==CannonTreeImpact.Result.CONVERTED,"Admin attested tree could not harvest");
    }h.succeed();}
    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void staleHistoricalConfirmationAndBlockEntitiesRemainUnrecorded(GameTestHelper h)throws Exception{try(var t=new Fixture(h,false)){
        var output=new Output();var source=t.f.owner.createCommandSourceStack().withSource(output).withPermission(2);var dispatcher=t.f.level.getServer().getCommands().getDispatcher();
        dispatcher.execute("cannon_tree inspect "+t.root.getX()+" "+t.root.getY()+" "+t.root.getZ(),source);String confirmation=output.lines.getLast().substring(output.lines.getLast().lastIndexOf(' ')+1);
        t.f.level.setBlock(t.root,Blocks.STRIPPED_OAK_LOG.defaultBlockState(),50);check(dispatcher.execute("cannon_tree mark "+confirmation,source)==0&&CannonTreeProvenance.at(t.f.level,t.root)==null,"Stale administrator plan recorded changed construction");
        check(t.hit()==CannonTreeImpact.Result.UNKNOWN,"Stripped construction harvested");
        var far=t.root.east(12);t.f.level.setBlock(far,Blocks.CHEST.defaultBlockState(),50);try{check(CannonTreeCommands.inspect(t.f.level,far)==null,"Block entity classified as tree");}finally{t.f.level.setBlock(far,Blocks.AIR.defaultBlockState(),50);}
    }h.succeed();}
    @GameTest(template="appliance_empty",timeoutTicks=100,skyAccess=true)
    public static void convertedKindlingFeedsExistingFireplaceAndOvenWithUnchangedCharcoal(GameTestHelper h){try(var t=new Fixture(h,true)){
        check(t.hit()==CannonTreeImpact.Result.CONVERTED,"Tree conversion failed");
        for(var variant:List.of(com.seggellion.britannia_mod.appliance.ApplianceVariant.COBBLESTONE_FIREPLACE,com.seggellion.britannia_mod.appliance.ApplianceVariant.SANDSTONE_OVEN))try(var a=new ApplianceGameTests.Fixture(h)){
            var e=a.install(variant,Direction.NORTH);var root=com.seggellion.britannia_mod.appliance.ApplianceService.controller(a.level,e);
            var output=com.seggellion.britannia_mod.baking.BakingInventoryPlan.snapshot(t.f.owner);int before=t.kindling();ItemStack actual=ItemStack.EMPTY;
            for(int slot=0;slot<36;slot++)if(t.f.owner.getInventory().getItem(slot).is(ApplianceRegistry.TINDER.get())){actual=t.f.owner.getInventory().getItem(slot).split(1);break;}
            if(actual.isEmpty()&&t.f.owner.getOffhandItem().is(ApplianceRegistry.TINDER.get()))actual=t.f.owner.getOffhandItem().split(1);
            check(!actual.isEmpty()&&t.kindling()==before-1,"Converted output not moved exactly");a.click(a.owner,e.root,actual);
            check(actual.isEmpty()&&root.fuel.remainingActiveTicks()==2400,"Converted kindling was not accepted as one ordinary fuel unit");
            a.click(a.owner,e.root,new ItemStack(Items.FLINT_AND_STEEL));check(root.fuel.burning(),"Existing appliance did not ignite");
            for(int i=0;i<2400;i++)root.charcoal.tickFuel(root.fuel,true);
            check(root.charcoal.pending()==1&&!root.fuel.hasWood(),"One converted unit did not leave exactly one charcoal");
        }
    }h.succeed();}
    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void managedFruitWeightedWoodAndDecoratedTreesAreUnsupported(GameTestHelper h){try(var t=new Fixture(h,false)){
        var b=com.seggellion.britannia_mod.registry.BlockRegistry.WEIGHTED_WOOD_BLOCK.get().defaultBlockState();
        check(!CannonTree.wood(b)&&!CannonTree.leaf(b),"Weighted managed wood accepted");
        var fruit=com.seggellion.britannia_mod.registry.BlockRegistry.ORANGE_TREE_ROOT_BLOCK.get().defaultBlockState();check(!CannonTree.wood(fruit)&&!CannonTree.leaf(fruit)&&fruit.hasBlockEntity(),"Managed fruit root accepted");
        var p=t.root.east();t.f.level.setBlock(p,Blocks.BEE_NEST.defaultBlockState(),50);try{check(CannonTreeCommands.inspect(t.f.level,t.root)==null,"Bee decoration accepted");}finally{t.f.level.setBlock(p,Blocks.AIR.defaultBlockState(),50);}
        check(t.hit()==CannonTreeImpact.Result.UNKNOWN&&t.intact(),"Unsupported historical assembly harvested");
    }h.succeed();}
    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void maximumBoundedTreeDelivers128KindlingWithoutPartialStacks(GameTestHelper h){try(var t=new Fixture(h,false)){
        for(var p:t.tree.members().keySet())t.f.level.setBlock(p,Blocks.AIR.defaultBlockState(),50);
        var map=new HashMap<BlockPos,net.minecraft.world.level.block.state.BlockState>();
        for(int x=0;x<4;x++)for(int y=0;y<4;y++)for(int z=0;z<4;z++)map.put(t.root.offset(x,y,z),Blocks.OAK_LOG.defaultBlockState());
        for(int x=-4;x<4;x++)for(int y=4;y<8;y++)for(int z=-4;z<4;z++)map.put(t.root.offset(x,y,z),Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.DISTANCE,1));
        map.forEach((p,s)->t.f.level.setBlock(p,s,50));t.tree=new CannonTree(UUID.randomUUID(),t.root,map);t.mark();
        long began=System.nanoTime();check(t.hit()==CannonTreeImpact.Result.CONVERTED&&t.kindling()==128,"Maximum tree was partially delivered/refused");
        System.out.println("CANNON_C06_MAX members=320 wood=64 leaves=256 kindling=128 elapsed_ms="+(System.nanoTime()-began)/1_000_000.0);
    }h.succeed();}
    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void worldGenerationWorkerRecordsProtoChunksAndPromotionPreservesProof(GameTestHelper h){
        var level=h.getLevel();var chunks=new HashMap<net.minecraft.world.level.ChunkPos,net.minecraft.world.level.chunk.ProtoChunk>();
        var cache=net.minecraft.util.StaticCache2D.<net.minecraft.server.level.GenerationChunkHolder>create(0,0,1,(x,z)->{
            var pos=new net.minecraft.world.level.ChunkPos(x,z);var proto=new net.minecraft.world.level.chunk.ProtoChunk(pos,net.minecraft.world.level.chunk.UpgradeData.EMPTY,level,level.registryAccess().registryOrThrow(Registries.BIOME),null);chunks.put(pos,proto);
            return new net.minecraft.server.level.GenerationChunkHolder(pos){
                @Override public int getTicketLevel(){return 0;}@Override public int getQueueLevel(){return 0;}
                @Override public net.minecraft.world.level.chunk.ChunkAccess getChunkIfPresentUnchecked(net.minecraft.world.level.chunk.status.ChunkStatus status){return proto;}
            };
        });
        var center=chunks.get(new net.minecraft.world.level.ChunkPos(0,0));
        var region=new net.minecraft.server.level.WorldGenRegion(level,cache,net.minecraft.world.level.chunk.status.ChunkPyramid.GENERATION_PYRAMID.getStepTo(net.minecraft.world.level.chunk.status.ChunkStatus.FEATURES),center);
        var root=new BlockPos(15,100,15);region.setBlock(root.below(),Blocks.DIRT.defaultBlockState(),19);
        var feature=level.registryAccess().registryOrThrow(Registries.CONFIGURED_FEATURE).getHolderOrThrow(TreeFeatures.OAK).value();
        long main=Thread.currentThread().threadId();boolean generated=java.util.concurrent.CompletableFuture.supplyAsync(()->{
            check(Thread.currentThread().threadId()!=main,"Generation probe remained on server thread");
            return feature.place(region,level.getChunkSource().getGenerator(),RandomSource.create(624),root);
        }).join();check(generated,"WorldGenRegion oak failed");var tree=CannonTreeData.get(center).at(root);check(tree!=null&&CannonTreeProvenance.chunks(tree).size()>1,"Worker did not record cross-chunk tree");
        for(var cp:CannonTreeProvenance.chunks(tree)){
            var proto=chunks.get(cp);check(tree.equals(CannonTreeData.get(proto).trees().get(tree.id())),"Worker lost member chunk proof");
            var promoted=new net.minecraft.world.level.chunk.LevelChunk(level,proto,null);check(tree.equals(CannonTreeData.get(promoted).trees().get(tree.id())),"Proto promotion lost persisted tree attachment");
        }
        h.succeed();
    }
}
