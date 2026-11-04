package com.seggellion.britannia_mod.gametest;

import com.seggellion.britannia_mod.appliance.*;
import com.seggellion.britannia_mod.baking.*;
import com.seggellion.britannia_mod.registry.ItemRegistry;
import com.seggellion.britannia_mod.structure.*;
import java.util.UUID;
import java.nio.file.Files;
import java.util.function.Consumer;
import net.minecraft.commands.Commands;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.gametest.*;

/** Normal dedicated-server write/read: GameTestServer itself resets gameTime, so cannot qualify rest. */
@EventBusSubscriber(modid="britannia_mod")
public final class BakingOvenRestartFixture {
    private static long bootClock=-1,bootTick=-1,due;private static Runnable pending;private static ServerLevel pendingLevel;
    @SubscribeEvent public static void started(ServerStartedEvent event) {bootClock=event.getServer().overworld().getGameTime();bootTick=event.getServer().getTickCount();}
    @SubscribeEvent public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("bakingrestart").requires(s->s.hasPermission(4))
            .then(Commands.literal("write").executes(c->begin(c.getSource(),"write")))
            .then(Commands.literal("read").executes(c->begin(c.getSource(),"read"))));
    }
    private static int begin(CommandSourceStack source,String phase) {
        var server=source.getServer();var level=server.overworld();
        try {
            check(Boolean.getBoolean("britannia.applianceDedicatedQualification") && server.isDedicatedServer()
                && "127.0.0.1".equals(server.getLocalIp()) && server.getWorldData().getLevelName().startsWith("Appliance")
                && Files.isRegularFile(server.getWorldPath(LevelResource.ROOT).resolve("APPLIANCE_DISPOSABLE_TEST_WORLD")),"Use only the explicitly marked loopback dedicated qualification copy");
            check(pending==null,"A restart fixture phase is already pending");
            run(level,phase,()->report(level,phase,"PASS",""),task->after(level,1,task));return 1;
        } catch(RuntimeException failure) {report(level,phase,"FAILED",failure.toString());return 0;}
    }
    private static void after(ServerLevel level,int ticks,Runnable task) {pending=task;pendingLevel=level;due=level.getGameTime()+ticks;}
    @SubscribeEvent public static void tick(ServerTickEvent.Post event) {
        if(pending==null || event.getServer().overworld()!=pendingLevel || pendingLevel.getGameTime()<due) return;
        var task=pending;pending=null;try {task.run();} catch(RuntimeException failure) {report(pendingLevel,"read","FAILED",failure.toString());}
    }
    private static void report(ServerLevel level,String phase,String status,String reason) {
        try {
            var data=new com.google.gson.JsonObject();data.addProperty("status",status);data.addProperty("phase",phase);data.addProperty("reason",reason);
            data.addProperty("scope","Normal dedicated server, not GameTestServer; compare bootClock to previous orderly shutdown level.dat Time");
            data.addProperty("bootClock",bootClock);data.addProperty("bootServerTick",bootTick);data.addProperty("gameTime",level.getGameTime());data.addProperty("serverTick",level.getServer().getTickCount());
            var proof=level.getDataStorage().computeIfAbsent(new SavedData.Factory<>(Proof::new,Proof::load),"baking_oven_real_restart");data.addProperty("expectedPaidDataSnbt",proof.data.toString());
            try(var stream=BakingOvenRestartFixture.class.getResourceAsStream("BakingOvenRestartFixture.class")) {data.addProperty("fixtureClassSha256",java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(stream.readAllBytes())));}
            Files.writeString(level.getServer().getWorldPath(LevelResource.ROOT).resolve("baking-restart-"+phase+".json"),new com.google.gson.GsonBuilder().setPrettyPrinting().create().toJson(data)+"\n");
            System.out.println("BAKING_RESTART_FIXTURE "+phase+" "+status+" "+reason);
        } catch(Exception failure) {com.mojang.logging.LogUtils.getLogger().error("Could not record dedicated baking restart fixture",failure);}
    }
    private static final BlockPos BASE=new BlockPos(620008,90,620008),STORAGE=BASE.offset(20,0,0);
    private static void check(boolean v,String m) {if(!v) throw new GameTestAssertException(m);}
    private static void run(ServerLevel level,String phase,Runnable success,Consumer<Runnable> nextTick) {
        check(phase.equals("write") || phase.equals("read"),"Use explicit write/read phases");
        var proof=level.getDataStorage().computeIfAbsent(new SavedData.Factory<>(Proof::new,Proof::load),"baking_oven_real_restart");
        boolean write=phase.equals("write");check(write?proof.data.isEmpty():!proof.data.isEmpty(),"Wrong phase or already used world");
        long now=level.getServer().overworld().getGameTime();check(now>=6000,"Use a closed world copy with at least6000 gameTime ticks");
        UUID owner=write?UUID.randomUUID():proof.data.getUUID("Owner"),houseId=write?UUID.randomUUID():proof.data.getUUID("House");
        var box=new AABB(Vec3.atLowerCornerOf(BASE.offset(-4,-1,-5)),Vec3.atLowerCornerOf(BASE.offset(25,9,6)));
        var house=new StructureRecord(owner,box,box,houseId,"small","BAKING_RESTART_TEST",null,0,level.dimension());StructureRegionManager.registerStructure(house);
        var player=ManagedResourceTestPlayers.survival(level,"baking-restart-owner",owner);player.setGameMode(GameType.ADVENTURE);SurvivalZoneHandler.applyTo(player);
        var entries=new ApplianceStructures.Installation[2];var foods=new BakingContentBlockEntity[2];
        try {
            if(write) {player.getInventory().clearContent();proof.data.putUUID("Owner",owner);proof.data.putUUID("House",houseId);proof.data.putLong("GameTime",now);}
            for(int i=0;i<2;i++) {
                var root=BASE.offset(i*8,0,0);for(int x=(root.getX()-3)>>4;x<=(root.getX()+3)>>4;x++) for(int z=(root.getZ()-3)>>4;z<=(root.getZ()+3)>>4;z++) level.getChunk(x,z);
                if(write) {
                    check(ApplianceStructures.get(level).at(root)==null,"Occupied restart fixture");for(int x=-2;x<=2;x++) for(int z=-2;z<=2;z++) {check(level.isEmptyBlock(root.offset(x,-1,z)),"occupied floor");level.setBlock(root.offset(x,-1,z),Blocks.STONE.defaultBlockState(),Block.UPDATE_ALL);}
                    stand(player,root);player.lookAt(EntityAnchorArgument.Anchor.EYES,Vec3.atCenterOf(root.below()).relative(Direction.UP,.5));player.setOldPosAndRot();
                    player.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(ApplianceRegistry.DEEDS.get(i==0?ApplianceVariant.COBBLESTONE_OVEN:ApplianceVariant.SANDSTONE_OVEN).get()));
                    check(ApplianceService.requestPlacement(player,root.below()),"restart oven deed placement");
                }
                var e=ApplianceStructures.get(level).at(root);check(e!=null && e.creator.equals(owner) && e.house.equals(houseId),"saved oven identity/house changed");entries[i]=e;
                if(write) {
                    var portion=new ItemStack(i==0?ItemRegistry.STAGED_LOAF.get():ItemRegistry.SOAKING_BARLEY_BOWL.get());
                    new BakingState(i==0?BakingState.Kind.LOAF:BakingState.Kind.BARLEY_BOWL,i==0?Grain.RYE:Grain.BARLEY,1,i==0?0:6000,i==0?2399:1199).write(portion);
                    player.setItemInHand(InteractionHand.MAIN_HAND,portion);check(BakingOvenService.insert(player,cavity(e),aim(player,e,false)),"restart portion payment");
                }
                check(level.getBlockEntity(cavity(e)) instanceof BakingContentBlockEntity,"saved food missing");var food=(BakingContentBlockEntity)level.getBlockEntity(cavity(e));foods[i]=food;
                var saved=food.saveWithoutMetadata(level.registryAccess());
                if(write) {proof.data.putUUID("Oven"+i,e.id);proof.data.put("Food"+i,saved);}
                else check(proof.data.getUUID("Oven"+i).equals(e.id) && proof.data.getCompound("Food"+i).equals(saved),"restart changed exact food UUID/origin/payload/heat");
                check(BakingState.read(food.payload()).orElseThrow().heatedTicks()==(i==0?2399:1199),"stopped-time cooking advanced");
            }
            level.getChunk(STORAGE);
            if(write) {
                check(level.isEmptyBlock(STORAGE),"occupied restart chest");level.setBlock(STORAGE.below(),Blocks.STONE.defaultBlockState(),Block.UPDATE_ALL);level.setBlock(STORAGE,Blocks.CHEST.defaultBlockState(),Block.UPDATE_ALL);
                var chest=(ChestBlockEntity)level.getBlockEntity(STORAGE);
                var dough=new ItemStack(ItemRegistry.DOUGH.get());BakingState.resting(BakingState.Kind.DOUGH,Grain.CORN,now).write(dough);chest.setItem(0,dough);
                var bag=new ItemStack(ItemRegistry.CORN_FLOUR.get());BakingState.bag(Grain.CORN,19).write(bag);chest.setItem(1,bag);
                var pitcher=new ItemStack(ItemRegistry.PITCHER_EMPTY.get());WaterPortions.write(pitcher,1);chest.setItem(2,pitcher);
                var barley=new ItemStack(ItemRegistry.SOAKING_BARLEY_BOWL.get());BakingState.resting(BakingState.Kind.BARLEY_BOWL,Grain.BARLEY,now).write(barley);chest.setItem(3,barley);
                for(int i=0;i<4;i++) proof.data.put("Stored"+i,chest.getItem(i).save(level.registryAccess()));chest.setChanged();proof.setDirty();
                disconnect(level,player,house);level.getServer().saveEverything(false,true,true);
                System.out.println("BAKING_OVEN_REAL_JVM phase=write gameTime="+now+" heat=2399/1199 partial_flour=19 water=1 restUntil="+(now+6000));success.run();
            } else {
                check(level.getBlockEntity(STORAGE) instanceof ChestBlockEntity,"saved chest missing");var chest=(ChestBlockEntity)level.getBlockEntity(STORAGE);
                for(int i=0;i<4;i++) check(proof.data.getCompound("Stored"+i).equals(chest.getItem(i).save(level.registryAccess())),"opaque stored item changed on restart "+i);
                long delta=now-proof.data.getLong("GameTime");check(delta>=0 && Math.abs((now-bootClock)-(level.getServer().getTickCount()-bootTick))<=1,"normal dedicated boot/game clock mismatch");
                check(!BakingState.read(chest.getItem(0)).orElseThrow().ready(now) && !BakingState.read(chest.getItem(3)).orElseThrow().ready(now)
                    && BakingState.read(chest.getItem(1)).orElseThrow().portions()==19 && WaterPortions.read(chest.getItem(2)).orElseThrow()==1,"shutdown accelerated rest or reset portions");
                player.getInventory().clearContent();
                // Normal remote chunks/controllers need to enter ticking and reconcile while cold.
                // This fixture warm-up consumes no paid heat and never edits a production clock.
                after(level,5,()->{
                try {
                for(int i=0;i<2;i++) check(BakingState.read(foods[i].payload()).orElseThrow().heatedTicks()==(i==0?2399:1199),"cold load warm-up advanced food");
                for(var e:entries) {var root=ApplianceService.controller(level,e);root.fuel.addTinder();check(root.fuel.ignite() && ApplianceService.validateWithBudget(level,e),"restart heat setup");ApplianceService.refresh(level,e,true);}
                long heatStarted=level.getGameTime();
                nextTick.accept(()->{
                    try {
                        for(int i=0;i<2;i++) {BakingOvenService.settle(foods[i]);check(level.getGameTime()==heatStarted+1 && BakingState.read(foods[i].payload()).orElseThrow().heatedTicks()==(i==0?2400:1200),"one resumed tick after restart: slot="+i+" heat="+BakingState.read(foods[i].payload()).orElseThrow().heatedTicks()+" dirty="+entries[i].dirty+" root="+ApplianceService.controller(level,entries[i]).getBlockState());
                            check(BakingOvenService.extract(player,foods[i],aim(player,entries[i],true)),"restart extraction");check(!BakingOvenService.extract(player,foods[i],aim(player,entries[i],false)),"duplicate stale extraction");
                            if(i==0) {check(BakingState.read(player.getMainHandItem()).orElseThrow().breadStage()==4,"restart loaf stage");player.getInventory().setItem(1,player.getMainHandItem());player.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);}}
                        check(player.getInventory().countItem(ItemRegistry.STAGED_LOAF.get())==1 && player.getInventory().countItem(ItemRegistry.MALTED_BARLEY.get())==1 && player.getInventory().countItem(ItemRegistry.EMPTY_BOWL.get())==1,"restart single payout/container accounting");
                        System.out.println("BAKING_OVEN_REAL_JVM PASS phase=read saved_clock_delta="+delta+" exact_food_and_installation_UUIDs=true resumed_heat=2400/1200 loaf=1 malt=1 original_bowl=1 partial_flour=19 water=1 rest_deadlines_unchanged=true");
                        disconnect(level,player,house);level.getServer().saveEverything(false,true,true);success.run();
                    } catch(RuntimeException failure) {disconnect(level,player,house);throw failure;}
                });
                } catch(RuntimeException failure) {disconnect(level,player,house);throw failure;}
                });
            }
        } catch(RuntimeException failure) {disconnect(level,player,house);throw failure;}
    }
    private static void disconnect(ServerLevel l,ServerPlayer p,StructureRecord house) {StructureRegionManager.unregisterStructure(house);l.getServer().getPlayerList().remove(p);}
    private static BlockPos cavity(ApplianceStructures.Installation e) {return ApplianceCorrectedGeometry.cavity(e.root,e.facing,e.geometryVersion);}
    private static void stand(ServerPlayer p,BlockPos root) {p.setPos(root.getX()+.5,root.getY(),root.getZ()-2);}
    private static BlockHitResult aim(ServerPlayer p,ApplianceStructures.Installation e,boolean food) {stand(p,e.root);var c=cavity(e);p.lookAt(EntityAnchorArgument.Anchor.EYES,new Vec3(c.getX()+.5,c.getY()+(food?.12:.001),c.getZ()+.5));p.setOldPosAndRot();var ray=p.pick(p.blockInteractionRange(),1,false);check(ray instanceof BlockHitResult,"restart physical ray");return (BlockHitResult)ray;}
    private static final class Proof extends SavedData {
        CompoundTag data=new CompoundTag();
        static Proof load(CompoundTag tag,HolderLookup.Provider registries) {check(tag.getInt("Schema")==1 && tag.contains("Data",Tag.TAG_COMPOUND),"Malformed restart expectations");var p=new Proof();p.data=tag.getCompound("Data").copy();return p;}
        @Override public CompoundTag save(CompoundTag tag,HolderLookup.Provider registries) {tag.putInt("Schema",1);tag.put("Data",data.copy());return tag;}
    }
}
