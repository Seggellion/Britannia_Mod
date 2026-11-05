package com.seggellion.britannia_mod.gametest;
import com.seggellion.britannia_mod.appliance.*;
import com.seggellion.britannia_mod.baking.*;
import com.seggellion.britannia_mod.registry.ItemRegistry;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.*;
@GameTestHolder("britannia_appliance_three_fixes") @PrefixGameTestTemplate(false)
public final class ApplianceRecoveryChunkGameTests {
 static void check(boolean b,String s){if(!b)throw new GameTestAssertException(s);}
 @GameTest(template="appliance_empty",timeoutTicks=1800,skyAccess=true,batch="appliance-recovery-real-chunks")
 public static void unloadIsNotDamageButConfirmedDamageReconcilesBothPhysicalLoadOrders(GameTestHelper h){run(h,0);}
 static void run(GameTestHelper h,int order){
  if(order==2){h.succeed();return;}var f=new BakingChunkGameTests.Fixture(h,order+20);f.prepare();
  // Refund entities have ordinary random horizontal motion. The old five-cell platform
  // ended at the outlet, so legitimate items could fall below the fixed search box before
  // the45-tick observation. Keep them supported without adding a third chunk or ticket.
  for(int x=-6;x<=6;x++)for(int z=-6;z<=6;z++){
   if(Math.abs(x)<=2&&Math.abs(z)<=2)continue;var pos=f.root.offset(x,-1,z);var chunk=new ChunkPos(pos);
   check(chunk.equals(f.rootChunk)||chunk.equals(f.foodChunk),"Recovery support escaped its two actual chunks");
   check(f.level.isEmptyBlock(pos),"Occupied recovery observation support");f.level.setBlock(pos,Blocks.STONE.defaultBlockState(),Block.UPDATE_ALL);
  }
  var entry=f.entry;var owner=entry.creator;var level=f.level;var rootFirst=order==0;var first=rootFirst?f.root:f.cavity;var missing=rootFirst?f.foodChunk:f.rootChunk;
  h.startSequence().thenExecuteAfter(100,()->{check(ApplianceStructures.get(level).byId(entry.id)==entry,"intact setup disappeared");f.unforce();f.disconnect();level.getServer().saveEverything(false,true,true);})
   .thenWaitUntil(()->check(f.absent(f.rootChunk)&&f.absent(f.foodChunk)&&f.unloaded.contains(f.rootChunk)&&f.unloaded.contains(f.foodChunk)&&f.oldRoot.isRemoved()&&f.oldFood.isRemoved(),"waiting for actual recovery chunk eviction"))
   .thenExecute(()->{level.getChunk(first);check(f.absent(missing),"first load forced other chunk");ApplianceRecovery.schedule(level,entry.id);})
   .thenExecuteAfter(3,()->{check(f.absent(missing)&&ApplianceStructures.get(level).byId(entry.id)==entry&&entry.status==ApplianceStructures.Status.COMMITTED,"partial-load changed state: missingAbsent="+f.absent(missing)+" status="+entry.status+" stillIndexed="+(ApplianceStructures.get(level).byId(entry.id)==entry)+" order="+order);
    var damage=entry.cells.keySet().stream().filter(p->new ChunkPos(p).equals(new ChunkPos(first))).findFirst().orElseThrow();level.setBlock(damage,Blocks.AIR.defaultBlockState(),Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE|Block.UPDATE_SUPPRESS_DROPS);check(f.absent(missing),"Controlled external damage loaded neighbor before reconciliation");})
   .thenExecuteAfter(3,()->{check(f.absent(missing)&&entry.status==ApplianceStructures.Status.REMOVING,"damage reconciliation status="+entry.status+" missingAbsent="+f.absent(missing)+" order="+order);var saved=ApplianceRecovery.get(level).save(new net.minecraft.nbt.CompoundTag(),level.registryAccess());var loaded=ApplianceRecovery.load(saved,level.registryAccess());check(loaded.pendingCount()>=1,"pending cells lost in codec");level.getServer().saveEverything(false,true,true);level.getChunk(rootFirst?f.cavity:f.root);level.setChunkForced(f.rootChunk.x,f.rootChunk.z,true);level.setChunkForced(f.foodChunk.x,f.foodChunk.z,true);})
   .thenExecuteAfter(45,()->{try{
    check(ApplianceStructures.get(level).byId(entry.id)==null,"loaded remnant abandoned");for(var row:entry.cells.entrySet())check(level.getBlockState(row.getKey()).equals(row.getValue().original()),"owned member not restored "+row.getKey());
    var items=level.getEntitiesOfClass(ItemEntity.class,new AABB(f.root).inflate(10));
    System.out.println("APPLIANCE_RECOVERY_CHUNK_DIAGNOSTIC order="+order+" tick="+level.getGameTime()+" items="+items.stream().map(i->i.getItem()+"@"+i.position()).toList()+" wider="+level.getEntitiesOfClass(ItemEntity.class,new AABB(f.root).inflate(128)).stream().map(i->i.getItem()+"@"+i.position()).toList()+" pending="+ApplianceRecovery.get(level).pendingCount()+" foodDebts="+BakingRecovery.get(level).owedCount());
    check(items.stream().filter(i->i.getItem().is(ApplianceRegistry.DEEDS.get(entry.variant).get())).mapToInt(i->i.getItem().getCount()).sum()==1,"deed lost/duplicated");check(items.stream().filter(i->i.getItem().is(ApplianceRegistry.TINDER.get())).mapToInt(i->i.getItem().getCount()).sum()==1,"whole fuel lost/duplicated");
    check(items.stream().filter(i->i.getItem().is(ItemRegistry.STAGED_LOAF.get())&&BakingState.read(i.getItem()).orElseThrow().heatedTicks()==0).count()==1,"paid food lost/duplicated");items.forEach(ItemEntity::discard);
    System.out.println("APPLIANCE_RECOVERY_PHYSICAL_CHUNKS PASS order="+order+" exact_food_deed_fuel=true no_added_forcing=true");
   }finally{f.close();}}).thenExecuteAfter(5,()->run(h,order+1));
 }
}
