package com.seggellion.britannia_mod.gametest;
import com.google.gson.*;
import com.seggellion.britannia_mod.appliance.*;
import com.seggellion.britannia_mod.baking.*;
import com.seggellion.britannia_mod.registry.ItemRegistry;
import com.seggellion.britannia_mod.structure.*;
import java.nio.file.*;
import java.util.*;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.*;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
/** Real orderly dedicated JVM stop/start of a canceled persisted recovery outbox and paid food. */
@EventBusSubscriber(modid="britannia_mod")
public final class ApplianceRecoveryRestartFixture {
 static final BlockPos ROOT=new BlockPos(640008,90,640015);static ServerLevel pending;static long due;static String phase;static boolean awaitingEviction,warming;static ServerPlayer writePlayer;static StructureRecord writeHouse;static final Set<ChunkPos> evicted=new HashSet<>();static ApplianceStructures.Installation writeEntry;static BakingContentBlockEntity writeFood;
 static void check(boolean b,String m){if(!b)throw new IllegalStateException(m);}
 static Proof proof(ServerLevel l){return l.getDataStorage().computeIfAbsent(new SavedData.Factory<>(Proof::new,Proof::load),"appliance_recovery_restart_proof");}
 @SubscribeEvent public static void register(RegisterCommandsEvent event){event.getDispatcher().register(Commands.literal("appliancerecoverystart").requires(s->s.hasPermission(4)).then(Commands.literal("write").executes(c->begin(c.getSource().getServer().overworld(),"write"))).then(Commands.literal("read").executes(c->begin(c.getSource().getServer().overworld(),"read"))));}
 static int begin(ServerLevel l,String action){try{
  check(Boolean.getBoolean("britannia.applianceDedicatedQualification")&&l.getServer().isDedicatedServer()&&"127.0.0.1".equals(l.getServer().getLocalIp())&&l.getServer().getWorldData().getLevelName().startsWith("Appliance")&&Files.isRegularFile(l.getServer().getWorldPath(LevelResource.ROOT).resolve("APPLIANCE_DISPOSABLE_TEST_WORLD")),"Marked loopback dedicated copy required");check(pending==null,"Phase already pending");phase=action;
  if(action.equals("write"))write(l);else {
   var proof=proof(l);check(proof.data.hasUUID("Installation"),"No saved recovery expectation");var e=ApplianceStructures.get(l).byId(proof.data.getUUID("Installation"));check(e!=null&&e.status==ApplianceStructures.Status.REMOVING,"Restart lost pending installation");check(ApplianceRecovery.get(l).owedCount()==proof.data.getInt("Owed")&&BakingRecovery.get(l).owedCount()==proof.data.getInt("FoodOwed"),"Restart lost/duplicated obligations before loading");
   l.getChunk(ROOT);l.getChunk(ROOT.south());l.setChunkForced(ROOT.getX()>>4,ROOT.getZ()>>4,true);l.setChunkForced(ROOT.getX()>>4,(ROOT.getZ()+1)>>4,true);
   pending=l;due=l.getGameTime()+110;
  }return 1;
 }catch(Throwable failure){report(l,action,false,failure.toString());return 0;}}
 static void write(ServerLevel l){
  var proof=proof(l);check(proof.data.isEmpty(),"Write already used");var id=UUID.randomUUID();var houseId=UUID.randomUUID();var box=new AABB(ROOT).inflate(6);var house=new StructureRecord(id,box,box,houseId,"small","APPLIANCE_RECOVERY_RESTART",null,0,l.dimension());StructureRegionManager.registerStructure(house);
  var p=ManagedResourceTestPlayers.survival(l,"appliance-recovery-restart-owner",id);p.setGameMode(GameType.ADVENTURE);p.setPos(ROOT.getX()+.5,ROOT.getY(),ROOT.getZ()-2);p.setOldPosAndRot();SurvivalZoneHandler.applyTo(p);
  for(int x=-2;x<=2;x++)for(int z=-2;z<=2;z++){check(l.isEmptyBlock(ROOT.offset(x,-1,z)),"Occupied floor");l.setBlock(ROOT.offset(x,-1,z),Blocks.STONE.defaultBlockState(),Block.UPDATE_ALL);}
  p.lookAt(EntityAnchorArgument.Anchor.EYES,Vec3.atCenterOf(ROOT.below()).relative(Direction.UP,.5));p.setOldPosAndRot();p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(ApplianceRegistry.DEEDS.get(ApplianceVariant.SANDSTONE_OVEN).get()));check(ApplianceService.requestPlacement(p,ROOT.below()),"Paid restart deed refused");
  var e=ApplianceStructures.get(l).at(ROOT);var root=ApplianceService.controller(l,e);root.fuel.addTinder();root.fuel.addTinder();root.synchronize();
  var paid=ApplianceThreeFixTests.loaf(4072);var cavity=ApplianceCorrectedGeometry.cavity(ROOT,e.facing,e.geometryVersion);l.setBlock(cavity,BakingRegistry.CONTENT.get().defaultBlockState().setValue(BakingContentBlock.FACING,e.facing),Block.UPDATE_ALL);check(((BakingContentBlockEntity)l.getBlockEntity(cavity)).initialize(e.id,id,paid),"Paid restart content fixture");
  for(int i=0;i<36;i++)p.getInventory().setItem(i,new ItemStack(Items.COBBLESTONE,64));p.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(Items.COBBLESTONE,64));
  var veto=new Object(){@SubscribeEvent public void spawn(EntityJoinLevelEvent event){if(event.getLevel()==l&&event.getEntity() instanceof ItemEntity&&event.getEntity().position().distanceToSqr(Vec3.atCenterOf(ROOT))<100){event.setCanceled(true);ApplianceRecovery.get(l).tick(l);BakingRecovery.get(l).deliverLoaded(l);}}};NeoForge.EVENT_BUS.register(veto);
  proof.data.putUUID("Installation",e.id);proof.data.put("Payload",paid.save(l.registryAccess()));proof.data.putLong("WriteClock",l.getGameTime());proof.setDirty();
  writeEntry=e;writeFood=(BakingContentBlockEntity)l.getBlockEntity(cavity);writePlayer=p;writeHouse=house;warming=true;pending=l;due=l.getGameTime()+100;
  l.setChunkForced(ROOT.getX()>>4,ROOT.getZ()>>4,true);l.setChunkForced(cavity.getX()>>4,cavity.getZ()>>4,true);
  NeoForge.EVENT_BUS.register(new Object(){@SubscribeEvent public void unload(net.neoforged.neoforge.event.level.ChunkEvent.Unload event){if(event.getLevel()==l&&(event.getChunk().getPos().equals(new ChunkPos(ROOT))||event.getChunk().getPos().equals(new ChunkPos(ROOT.south()))))evicted.add(event.getChunk().getPos());}});
 }
 @SubscribeEvent public static void tick(ServerTickEvent.Post event){
  if(pending==null)return;var l=pending;
  if(warming){if(l.getGameTime()<due)return;warming=false;awaitingEviction=true;due=l.getGameTime()+600;
   l.setChunkForced(ROOT.getX()>>4,ROOT.getZ()>>4,false);l.setChunkForced(ROOT.getX()>>4,(ROOT.getZ()+1)>>4,false);
   StructureRegionManager.unregisterStructure(writeHouse);l.getServer().getPlayerList().remove(writePlayer);l.getServer().saveEverything(false,true,true);return;
  }
  if(awaitingEviction){
   try{
    var rootChunk=new ChunkPos(ROOT);var backChunk=new ChunkPos(ROOT.south());
    boolean absent=l.getChunkSource().getChunkNow(rootChunk.x,rootChunk.z)==null&&l.getChunkSource().getChunkNow(backChunk.x,backChunk.z)==null;
    if(!absent||!writeFood.isRemoved()||!evicted.contains(rootChunk)||!evicted.contains(backChunk)){check(l.getGameTime()<due,"Waiting for actual dedicated root/back BE eviction timed out");return;}
    l.getChunk(ROOT);check(l.getChunkSource().getChunkNow(backChunk.x,backChunk.z)==null,"Root-only dedicated load forced back chunk");
    var missing=writeEntry.cells.keySet().stream().filter(p->new ChunkPos(p).equals(rootChunk)).findFirst().orElseThrow();
    l.setBlock(missing,Blocks.AIR.defaultBlockState(),Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE|Block.UPDATE_SUPPRESS_DROPS);
    ApplianceRecovery.schedule(l,writeEntry.id);ApplianceRecovery.get(l).tick(l);
    check(writeEntry.status==ApplianceStructures.Status.REMOVING&&l.getChunkSource().getChunkNow(backChunk.x,backChunk.z)==null,"Deferred recovery forced back or failed to start");
    var proof=proof(l);int owed=ApplianceRecovery.get(l).owedCount(),food=BakingRecovery.get(l).owedCount();check(owed==3&&food==0,"Deferred write lost entitlement or loaded paid food");proof.data.putInt("Owed",owed);proof.data.putInt("FoodOwed",food);proof.data.putBoolean("BackPhysicallyUnloaded",true);proof.setDirty();
    awaitingEviction=false;pending=null;l.getServer().saveEverything(false,true,true);report(l,"write",true,"");
   }catch(Throwable failure){pending=null;awaitingEviction=false;report(l,"write",false,failure.toString());}return;
  }
  if(l.getGameTime()<due)return;pending=null;try{
  var proof=proof(l);var id=proof.data.getUUID("Installation");check(ApplianceStructures.get(l).byId(id)==null&&ApplianceRecovery.get(l).owedCount()==0&&BakingRecovery.get(l).owedCount()==0,"Restart reconciliation did not finish");
  var items=l.getEntitiesOfClass(ItemEntity.class,new AABB(ROOT).inflate(10));check(items.stream().filter(i->i.getItem().is(ApplianceRegistry.DEEDS.get(ApplianceVariant.SANDSTONE_OVEN).get())).mapToInt(i->i.getItem().getCount()).sum()==1,"Restart deed duplicate/loss");check(items.stream().filter(i->i.getItem().is(ApplianceRegistry.TINDER.get())).mapToInt(i->i.getItem().getCount()).sum()==2,"Restart fuel duplicate/loss");var expected=ItemStack.parse(l.registryAccess(),proof.data.getCompound("Payload")).orElseThrow();check(items.stream().filter(i->ItemStack.matches(i.getItem(),expected)).count()==1,"Restart changed opaque paid loaf");
  report(l,"read",true,"");l.getServer().saveEverything(false,true,true);
 }catch(Throwable failure){report(l,"read",false,failure.toString());}}
 static void report(ServerLevel l,String action,boolean success,String reason){try{var r=new JsonObject();r.addProperty("status",success?"PASS":"FAILED");r.addProperty("phase",action);r.addProperty("reason",reason);r.addProperty("gameTime",l.getGameTime());r.addProperty("scope","Normal dedicated JVM restart, physically unloaded deferred members + canceled outbox + paid4072 loaf, 1 deed + 2 queued kindling, loaded verified restoration; no offline cooking or crash-atomicity claim");r.addProperty("proof",proof(l).data.toString());Files.writeString(l.getServer().getWorldPath(LevelResource.ROOT).resolve("appliance-recovery-restart-"+action+".json"),new GsonBuilder().setPrettyPrinting().create().toJson(r));System.out.println("APPLIANCE_RECOVERY_RESTART "+action+" "+success+" "+reason);}catch(Exception ex){throw new IllegalStateException(ex);}}
 static final class Proof extends SavedData {CompoundTag data=new CompoundTag();static Proof load(CompoundTag t,HolderLookup.Provider p){var out=new Proof();out.data=t.getCompound("Data").copy();return out;}@Override public CompoundTag save(CompoundTag t,HolderLookup.Provider p){t.put("Data",data.copy());return t;}}
}
