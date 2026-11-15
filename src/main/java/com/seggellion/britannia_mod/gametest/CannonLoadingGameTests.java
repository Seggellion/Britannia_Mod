package com.seggellion.britannia_mod.gametest;
import com.seggellion.britannia_mod.cannon.*;
import com.seggellion.britannia_mod.baking.BakingInventoryPlan;
import com.seggellion.britannia_mod.grabbyhands.destruction.*;
import com.seggellion.britannia_mod.item.*;
import com.seggellion.britannia_mod.registry.ItemRegistry;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.gametest.*;
import static com.seggellion.britannia_mod.gametest.CannonTestWorld.check;

@GameTestHolder("britannia_cannon_c04") @PrefixGameTestTemplate(false)
public final class CannonLoadingGameTests {
    public static ItemStack keg(ServerLevel l){var empty=new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("britannia_mod:metal_keg")));empty.set(DataComponents.CUSTOM_NAME,Component.literal("C04 paid container"));return PowderKegItem.fill(empty,l.registryAccess());}
    public static ItemStack ball(String metal){var s=new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("britannia_mod:cannon_ball")));BlacksmithItemData.apply(s,metal.equals("iron")?UOMetalToolMaterial.IRON:UOMetalToolMaterial.COPPER,2,"c04","C04","cannon_ball");s.set(DataComponents.CUSTOM_NAME,Component.literal("C04 exact ball"));return s;}
    static CannonTestWorld fixture(GameTestHelper h){return CannonPlacementGameTests.fixture(h,Direction.NORTH,true);}
    public static BlockPos target(CannonTestWorld f){return f.support.above();}
    static void nativeLoad(CannonTestWorld f,ItemStack input){f.owner.setItemInHand(InteractionHand.MAIN_HAND,input);f.owner.gameMode.useItemOn(f.owner,f.level,input,InteractionHand.MAIN_HAND,new BlockHitResult(Vec3.atCenterOf(target(f)),Direction.UP,target(f),false));}
    public static List<ItemStack> load(CannonTestWorld f){var inputs=List.of(keg(f.level),new ItemStack(ItemRegistry.COTTON.get()),ball("iron"));for(var s:inputs)nativeLoad(f,s.copy());return inputs;}
    static GrabbyDestructionSession unload(CannonTestWorld f,CannonStructures.Installation e,ServerPlayer p){p.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);p.setItemInHand(InteractionHand.OFF_HAND,ItemStack.EMPTY);p.setShiftKeyDown(true);check(CannonConfirmation.requestUnload(p,e,target(f)),"No unload question");p.setShiftKeyDown(false);return GrabbyDestructionSessions.pending(p.getUUID()).orElseThrow();}
    static void confirm(ServerPlayer p,GrabbyDestructionSession s){GrabbyDestructionService.confirm(p,s.sessionId());}
    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void nativeOrderedLoadReservesExactThreeInputsWithoutSpendingCharge(GameTestHelper h){try(var f=fixture(h)){
        var e=f.install();nativeLoad(f,new ItemStack(ItemRegistry.COTTON.get(),2));check(e.contents().isEmpty()&&f.owner.getMainHandItem().getCount()==2,"Out-of-order cotton spent");
        var inputs=load(f);check(e.contents().stage()==CannonLoad.Stage.LOADED&&e.contents().charges()==4&&e.contents().paidInputs().size()==3,"Missing ordered paid load");
        for(int i=0;i<3;i++)check(ItemStack.matches(inputs.get(i),e.contents().reserved().get(i)),"Reserved input components changed");
        nativeLoad(f,ball("iron"));check(f.owner.getMainHandItem().getCount()==1&&e.contents().paidInputs().size()==3,"Repeated ball spent or duplicated");
        f.axe(f.owner);check(!CannonConfirmation.request(f.owner,e,target(f)),"Loaded cannon offered axe dismantle");
    }h.succeed();}
    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void nonIronLegacyBallAndMalformedKegRejectWithoutNormalization(GameTestHelper h){try(var f=fixture(h)){
        var e=f.install();nativeLoad(f,new ItemStack(ItemRegistry.POWDER_KEG.get()));check(e.contents().isEmpty()&&!f.owner.getMainHandItem().isEmpty(),"Malformed keg accepted");
        nativeLoad(f,keg(f.level));nativeLoad(f,new ItemStack(ItemRegistry.COTTON.get()));var legacy=ball("copper");var before=legacy.copy();nativeLoad(f,legacy);
        check(e.contents().stage()==CannonLoad.Stage.WADDED&&ItemStack.matches(before,f.owner.getMainHandItem()),"Legacy non-iron ball consumed/normalized");
    }h.succeed();}
    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void confirmedUnloadReturnsExactInputsOnceAndPreservesFourChargeKeg(GameTestHelper h){try(var f=fixture(h)){
        var e=f.install();var paid=load(f);var s=unload(f,e,f.owner);check(GrabbyDestructionSessions.cancelAppliance(f.owner.getUUID(),s.sessionId()),"Cancel refused");confirm(f.owner,s);check(e.contents().stage()==CannonLoad.Stage.LOADED,"Cancelled unload mutated source");
        s=unload(f,e,f.owner);confirm(f.owner,s);confirm(f.owner,s);check(e.contents().isEmpty(),"Unload did not clear source");
        var output=BakingInventoryPlan.snapshot(f.owner);for(var x:paid)check(output.stream().filter(y->ItemStack.matches(x,y)).count()==1,"Exact input not returned once");
    }h.succeed();}
    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void fullInventoryKeepsAllThreeReservedStacksAndStaleRevisionRejects(GameTestHelper h){try(var f=fixture(h)){
        var e=f.install();load(f);for(int i=1;i<36;i++)f.owner.getInventory().setItem(i,new ItemStack(Items.STONE,64));var s=unload(f,e,f.owner);confirm(f.owner,s);check(e.contents().stage()==CannonLoad.Stage.LOADED,"Partial unload into two free hands");
        for(int i=1;i<36;i++)f.owner.getInventory().setItem(i,ItemStack.EMPTY);s=unload(f,e,f.owner);check(CannonActions.aim(f.owner,e,target(f),1,0),"Authorized aim refused");confirm(f.owner,s);check(e.contents().stage()==CannonLoad.Stage.LOADED,"Stale revision unloaded new state");
    }h.succeed();}
    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void creativeProvenanceSurvivesGameModeChangeAndCannotMintRefunds(GameTestHelper h){try(var f=fixture(h)){
        var e=f.install();f.owner.setGameMode(GameType.CREATIVE);load(f);check(e.contents().paidInputs().isEmpty(),"Creative input became refundable");f.owner.setGameMode(GameType.ADVENTURE);var s=unload(f,e,f.owner);confirm(f.owner,s);check(e.contents().isEmpty()&&BakingInventoryPlan.snapshot(f.owner).stream().allMatch(ItemStack::isEmpty),"Creative unload minted inputs");
    }h.succeed();}
    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void currentBuyerInheritsLoadAndFormerOwnerTokenCannotUnload(GameTestHelper h){try(var f=fixture(h)){
        var e=f.install();load(f);var s=unload(f,e,f.owner);var buyer=f.guest("c04-buyer");f.transfer(buyer);confirm(f.owner,s);check(e.contents().stage()==CannonLoad.Stage.LOADED,"Old owner unloaded after sale");f.owner.teleportTo(f.root.getX()+12,100,f.root.getZ()+12);s=unload(f,e,buyer);confirm(buyer,s);check(e.contents().isEmpty()&&BakingInventoryPlan.snapshot(buyer).stream().filter(x->!x.isEmpty()).count()==3,"Buyer did not inherit exact paid load");
    }h.succeed();}
    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void mixedCreativeAndPaidIngredientsRefundOnlyTheActuallyPaidCotton(GameTestHelper h){try(var f=fixture(h)){
        var e=f.install();f.owner.setGameMode(GameType.CREATIVE);nativeLoad(f,keg(f.level));f.owner.setGameMode(GameType.ADVENTURE);nativeLoad(f,new ItemStack(ItemRegistry.COTTON.get()));f.owner.setGameMode(GameType.CREATIVE);nativeLoad(f,ball("iron"));f.owner.setGameMode(GameType.ADVENTURE);
        check(e.contents().paidInputs().size()==1&&e.contents().paidInputs().getFirst().is(ItemRegistry.COTTON.get()),"Mixed paid provenance lost");var s=unload(f,e,f.owner);confirm(f.owner,s);var out=BakingInventoryPlan.snapshot(f.owner);check(out.stream().filter(x->!x.isEmpty()).count()==1&&out.stream().filter(x->x.is(ItemRegistry.COTTON.get())).mapToInt(ItemStack::getCount).sum()==1,"Mixed unload refunded free inputs");
    }h.succeed();}
    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void freeCreativeCannonStillProtectsLaterPaidInputsAfterDamage(GameTestHelper h){try(var f=fixture(h)){
        f.owner.setGameMode(GameType.CREATIVE);var e=f.install();check(e.paidDeed().isEmpty(),"Creative cannon holds paid deed");f.owner.setGameMode(GameType.ADVENTURE);var paid=load(f);f.level.setBlock(f.root.east(),Blocks.GOLD_BLOCK.defaultBlockState(),3);CannonService.tick(f.level);
        check(CannonStructures.get(f.level).byId(e.id)==e&&e.contents().paidInputs().size()==3,"Unpaid deed caused paid load to be discarded");f.axe(f.owner);f.owner.teleportTo(f.root.getX()+.5,100,f.root.getZ()-2);check(CannonConfirmation.request(f.owner,e,f.root),"Paid load claim unavailable");confirm(f.owner,GrabbyDestructionSessions.pending(f.owner.getUUID()).orElseThrow());var out=BakingInventoryPlan.snapshot(f.owner);for(var x:paid)check(out.stream().filter(y->ItemStack.matches(x,y)).count()==1,"Paid input missing");check(out.stream().noneMatch(x->x.is(CannonRegistry.deed())),"Free cannon minted a deed");
    }h.succeed();}
    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void damageRecoveryReturnsDeedAndExactPaidLoadWithoutPublicDrops(GameTestHelper h){try(var f=fixture(h)){
        var e=f.install();var paid=load(f);var foreign=f.root.east();f.level.setBlock(foreign,Blocks.GOLD_BLOCK.defaultBlockState(),3);CannonService.tick(f.level);check(e.status==CannonStructures.Status.RECOVERY&&e.contents().paidInputs().size()==3,"Damage lost load");
        f.axe(f.owner);f.owner.teleportTo(f.root.getX()+.5,100,f.root.getZ()-2);check(CannonConfirmation.request(f.owner,e,f.root),"Damaged loaded claim could not recover");var s=GrabbyDestructionSessions.pending(f.owner.getUUID()).orElseThrow();confirm(f.owner,s);confirm(f.owner,s);
        var out=BakingInventoryPlan.snapshot(f.owner);for(var x:paid)check(out.stream().filter(y->ItemStack.matches(x,y)).count()==1,"Damaged input duplicated/lost");check(out.stream().filter(x->ItemStack.matches(x,f.paid)).count()==1&&f.level.getBlockState(foreign).is(Blocks.GOLD_BLOCK),"Recovery deleted replacement or lost deed");
    }h.succeed();}
    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void oldRowsMigrateEmptyAndBadNewLoadsAreQuarantined(GameTestHelper h){try(var f=fixture(h)){
        var e=f.install();var tag=CannonStructures.get(f.level).save(new CompoundTag(),f.level.registryAccess());var row=tag.getList("Installations",Tag.TAG_COMPOUND).stream().map(x->(CompoundTag)x).filter(x->x.getUUID("Id").equals(e.id)).findFirst().orElseThrow();
        var old=tag.copy();old.putInt("Schema",1);for(var raw:old.getList("Installations",Tag.TAG_COMPOUND)){var r=(CompoundTag)raw;r.remove("Load");r.remove("Yaw");r.remove("Pitch");r.remove("Epoch");}
        var migrated=CannonStructures.load(old,f.level.registryAccess());check(!migrated.quarantined()&&migrated.byId(e.id).contents().isEmpty()&&migrated.byId(e.id).aim().equals(CannonAim.NEUTRAL),"C03 migration manufactured state");
        row.getCompound("Load").putInt("Paid",7);var bad=CannonStructures.load(tag,f.level.registryAccess());check(bad.quarantined(),"Invalid paid flags accepted");
    }h.succeed();}
    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void aimRejectsObstructionAndStaleForeignMenuWithoutChangingPose(GameTestHelper h){
        var f=fixture(h);var e=f.install();var mob=new net.minecraft.world.entity.decoration.ArmorStand(f.level,f.root.getX()+1,101,f.root.getZ()+1);mob.setNoGravity(true);mob.noPhysics=true;
        var actorChunk=new ChunkPos(mob.blockPosition());f.level.setChunkForced(actorChunk.x,actorChunk.z,true);
        try{
            check(CannonPoseCollision.swept(Direction.NORTH,CannonAim.NEUTRAL,new CannonAim(0,1)).stream().anyMatch(b->b.move(f.root.getX(),f.root.getY(),f.root.getZ()).intersects(mob.getBoundingBox())),"Obstruction fixture missed the actual swept geometry");
            check(f.level.addFreshEntity(mob),"Obstruction fixture entity was not admitted");
            h.runAfterDelay(40,()->{try{
                check(f.level.getEntities((net.minecraft.world.entity.Entity)null,CannonGeometry.reservation(f.root,f.facing),x->x==mob).contains(mob),"Obstruction fixture is not visible to loaded entity queries");
                check(!CannonActions.aim(f.owner,e,target(f),0,1)&&e.aim().equals(CannonAim.NEUTRAL),"Aiming moved through entity");mob.discard();
                var guest=f.guest("c04-menu");var menu=new CannonMenu(1,guest.getInventory(),f.root,e.id,target(f));guest.containerMenu=menu;check(!menu.clickMenuButton(guest,CannonMenu.UP)&&!menu.clickMenuButton(guest,999),"Stranger/forged menu gained authority");h.succeed();
            }finally{mob.discard();f.level.setChunkForced(actorChunk.x,actorChunk.z,false);f.close();}});
        }catch(Throwable failure){mob.discard();f.level.setChunkForced(actorChunk.x,actorChunk.z,false);f.close();throw failure;}
    }
    @GameTest(template="appliance_empty",timeoutTicks=100)
    public static void flintUseNeverConsumesReservedInputsOrDurabilityWhenProjectilePathIsBlocked(GameTestHelper h){try(var f=fixture(h)){
        var e=f.install();load(f);var before=e.contents().save(f.level.registryAccess());var block=f.root.offset(1,1,-2);f.level.setBlock(block,Blocks.STONE.defaultBlockState(),3);try{var flint=new ItemStack(Items.FLINT_AND_STEEL);nativeLoad(f,flint);check(before.equals(e.contents().save(f.level.registryAccess()))&&flint.getDamageValue()==0,"Rejected projectile destroyed reserved resources");}finally{f.level.setBlock(block,Blocks.AIR.defaultBlockState(),3);}
    }h.succeed();}
    @GameTest(template="appliance_empty",timeoutTicks=1600,batch="cannon-c04-real-chunks")
    public static void loadedPoseSurvivesActualEvictionAndPartialReloadWithoutForcingRoot(GameTestHelper h){
        var f=fixture(h);var e=f.install();var inputs=load(f);check(CannonActions.aim(f.owner,e,target(f),0,1),"Initial pose refused");var old=f.level.getBlockEntity(f.root);var rootChunk=new ChunkPos(f.root);var member=f.root.east();var otherChunk=new ChunkPos(member);f.detachOwner();f.level.getServer().saveEverything(false,true,true);
        h.startSequence().thenWaitUntil(()->check(f.level.getChunkSource().getChunkNow(rootChunk.x,rootChunk.z)==null&&f.level.getChunkSource().getChunkNow(otherChunk.x,otherChunk.z)==null&&old.isRemoved(),"Waiting for real loaded cannon eviction"))
            .thenExecute(()->{try{f.level.getChunk(member);for(int i=0;i<20;i++)CannonService.validateAt(f.level,member);check(f.level.getChunkSource().getChunkNow(rootChunk.x,rootChunk.z)==null&&e.status==CannonStructures.Status.ACTIVE,"Partial wake forced root or damaged load");
                for(var p:CannonStructures.claimCells(e))f.level.getChunk(p);check(CannonService.matchesAll(f.level,e)&&f.level.getBlockEntity(f.root)!=old&&e.aim().equals(new CannonAim(0,1)),"Reload lost pose/identities");
                var restored=CannonStructures.load(CannonStructures.get(f.level).save(new CompoundTag(),f.level.registryAccess()),f.level.registryAccess()).byId(e.id);for(int i=0;i<3;i++)check(ItemStack.matches(inputs.get(i),restored.contents().reserved().get(i)),"Reload changed paid input");
            }finally{f.close();}}).thenSucceed();
    }
}
