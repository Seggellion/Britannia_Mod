package com.seggellion.britannia_mod.gametest;

import com.google.gson.*;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.seggellion.britannia_mod.appliance.*;
import com.seggellion.britannia_mod.baking.*;
import com.seggellion.britannia_mod.mill.*;
import com.seggellion.britannia_mod.registry.ItemRegistry;
import com.seggellion.britannia_mod.structure.*;
import java.nio.file.*;
import java.util.*;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.*;
import net.minecraft.server.level.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.*;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Opt-in loopback-only two real native client protocol; entirely excluded from deployable jars. */
@EventBusSubscriber(modid="britannia_mod")
public final class BakingMultiplayerFixture {
    private static Run active;private static final Set<UUID> hello=new HashSet<>();
    static void check(boolean v,String m){if(!v)throw new IllegalStateException(m);}
    static boolean allowed(ServerPlayer p){var s=p.server;return Boolean.getBoolean("britannia.applianceDedicatedQualification")&&s.isDedicatedServer()&&"127.0.0.1".equals(s.getLocalIp())&&s.getWorldData().getLevelName().startsWith("Appliance")&&Files.isRegularFile(s.getWorldPath(LevelResource.ROOT).resolve("APPLIANCE_DISPOSABLE_TEST_WORLD"))&&(p.getGameProfile().getName().equals("Dev")||p.getGameProfile().getName().equals("ApplianceGuest"));}
    @SubscribeEvent public static void register(RegisterCommandsEvent e){e.getDispatcher().register(Commands.literal("bakingmulti").then(Commands.literal("hello").executes(c->{var p=c.getSource().getPlayerOrException();check(allowed(p),"Not a marked local test participant");hello.add(p.getUUID());return 1;})).then(Commands.literal("ack").then(Commands.argument("id",IntegerArgumentType.integer(0)).executes(c->{var p=c.getSource().getPlayerOrException();check(allowed(p),"Not a local participant");if(active!=null&&active.id==IntegerArgumentType.getInteger(c,"id"))active.acks.add(p.getUUID());return 1;}))));}
    @SubscribeEvent public static void tick(ServerTickEvent.Post e){var s=e.getServer();if(active==null){var d=s.getPlayerList().getPlayerByName("Dev");var g=s.getPlayerList().getPlayerByName("ApplianceGuest");if(d==null||g==null||!hello.contains(d.getUUID())||!hello.contains(g.getUUID())||!allowed(d)||!allowed(g))return;try{active=new Run(d,g);active.prepare();active.next();}catch(Exception x){if(active!=null)active.finish(false,x.toString());else com.mojang.logging.LogUtils.getLogger().error("MULTI setup failed",x);}return;}if(active.done)return;try{active.tick();}catch(Exception x){active.finish(false,x.toString());}}
    private static final class Run {
        final ServerPlayer dev,guest;final ServerLevel level;final Path statePath;final UUID run=UUID.randomUUID(),houseId=UUID.randomUUID();
        final BlockPos ovenRoot=new BlockPos(1008,100,1008),millRoot=ovenRoot.offset(16,0,0);final Set<UUID> acks=new HashSet<>();final JsonArray results=new JsonArray();
        final String[] stages={"unauthorized-oven","oven-race","mill-insert","lever-coarse","lever-fine","hold-start","held-late-tracker","release-early","tap-inspect","hold-complete","automatic-bag-pickup","axe-cancel","axe-confirm","deed-place","scoop","pitcher-first","pitcher-second","pitcher-empty-refusal","hold-empty","ordinary-help"};
        StructureRecord house;ApplianceStructures.Installation oven;MillStructures.Installation mill;BakingContentBlockEntity initialFood;int id=-1,pausedElapsed;long began,executeAt,allAckAt=-1;boolean done;
        Run(ServerPlayer d,ServerPlayer g){dev=d;guest=g;level=d.serverLevel();statePath=d.server.getWorldPath(LevelResource.ROOT).resolve("baking-multi-state.json");}
        void prepare(){check(!guest.hasPermissions(2),"Guest must remain non-op");for(var p:List.of(dev,guest)){p.setGameMode(GameType.ADVENTURE);p.getInventory().clearContent();}
            var box=new AABB(ovenRoot).expandTowards(23,10,5).inflate(5);house=new StructureRecord(dev.getUUID(),box,box,houseId,"large","BAKING_TWO_NATIVE_CLIENTS",null,0,level.dimension());StructureRegionManager.registerStructure(house);
            for(var root:List.of(ovenRoot,millRoot)){for(int x=-3;x<=3;x++)for(int z=-3;z<=4;z++){level.getChunk(root.offset(x,0,z));check(level.isEmptyBlock(root.offset(x,-1,z)),"occupied multi fixture floor");level.setBlock(root.offset(x,-1,z),Blocks.STONE.defaultBlockState(),Block.UPDATE_ALL);}for(int x=-2;x<=2;x++)for(int z=-2;z<=3;z++)for(int y=0;y<8;y++)check(level.isEmptyBlock(root.offset(x,y,z)),"occupied multi fixture body");}
            stand(dev,ovenRoot,new Vec3(.5,1.62,-2));aim(dev,Vec3.atCenterOf(ovenRoot.below()).relative(Direction.UP,.5));dev.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(ApplianceRegistry.DEEDS.get(ApplianceVariant.COBBLESTONE_OVEN).get()));check(ApplianceService.requestPlacement(dev,ovenRoot.below()),"multi oven deed");oven=ApplianceStructures.get(level).at(ovenRoot);
            var loaf=new ItemStack(ItemRegistry.STAGED_LOAF.get());new BakingState(BakingState.Kind.LOAF,Grain.WHEAT,1,0,2400).write(loaf);dev.setItemInHand(InteractionHand.MAIN_HAND,loaf);aimOven(dev,false);check(BakingOvenService.insert(dev,cavity(),(BlockHitResult)dev.pick(dev.blockInteractionRange(),1,false)),"multi paid loaf");initialFood=(BakingContentBlockEntity)level.getBlockEntity(cavity());
            stand(dev,millRoot,new Vec3(1,1.65,-2.5));dev.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(MillRegistry.DEED.get()));check(MillService.place(dev,millRoot.below(),Direction.NORTH),"multi mill deed");mill=MillStructures.get(level).at(millRoot);dev.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);dev.containerMenu.broadcastChanges();
        }
        BlockPos cavity(){return ApplianceCorrectedGeometry.cavity(oven.root,oven.facing,oven.geometryVersion);}
        void transfer(UUID owner){StructureRegionManager.unregisterStructure(house);house=new StructureRecord(owner,house.getStructureBox(),house.getFullBox(),houseId,"large","BAKING_TWO_NATIVE_CLIENTS",null,0,level.dimension());StructureRegionManager.registerStructure(house);SurvivalZoneHandler.applyTo(dev);SurvivalZoneHandler.applyTo(guest);}
        void stand(ServerPlayer p,BlockPos root,Vec3 eye){p.setGameMode(GameType.ADVENTURE);p.teleportTo(root.getX()+eye.x,root.getY()+eye.y-p.getEyeHeight(),root.getZ()+eye.z);p.setOldPosAndRot();SurvivalZoneHandler.applyTo(p);}
        void aim(ServerPlayer p,Vec3 target){p.lookAt(EntityAnchorArgument.Anchor.EYES,target);p.setOldPosAndRot();}
        void aimOven(ServerPlayer p,boolean food){stand(p,ovenRoot,new Vec3(p==guest?.95:.05,1.62,-2));var c=cavity();aim(p,new Vec3(c.getX()+.5,c.getY()+(food?.12:.001),c.getZ()+.5));}
        void aimMill(ServerPlayer p,boolean lever){stand(p,millRoot,lever?new Vec3(3.4,1.65,.5):new Vec3(p==guest?1.4:.6,1.65,-2.5));aim(p,MillGeometry.world(mill.root,mill.facing,lever?MillGeometry.LEVER.getCenter():new Vec3(1,.51,.27)));}
        void stashMain(){var held=dev.getMainHandItem();if(held.isEmpty())return;for(int i=1;i<36;i++)if(dev.getInventory().getItem(i).isEmpty()){dev.getInventory().setItem(i,held);dev.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);return;}throw new IllegalStateException("fixture pack full");}
        ItemStack flour(){var f=new ItemStack(ItemRegistry.FLOUR_BOWL.get());BakingState.flourBowl(Grain.WHEAT).write(f);return f;}
        void next() throws Exception {if(++id==stages.length){finish(true,"");return;}acks.clear();allAckAt=-1;began=level.getGameTime();executeAt=began+60;String stage=stages[id];String da="wait",ga="wait";boolean shift=false;
            if(stage.equals("unauthorized-oven")){aimOven(guest,true);check(!ApplianceService.canOperate(level,guest,oven),"guest unexpectedly authorized before transfer");ga="block";}
            if(stage.equals("oven-race")){transfer(guest.getUUID());aimOven(dev,true);aimOven(guest,true);check(ApplianceService.canOperate(level,dev,oven)&&ApplianceService.canOperate(level,guest,oven)&&ApplianceService.authorizedEnvelope(level,guest,oven),"both oven racers must be authorized");da=ga="block";}
            if(stage.equals("mill-insert")){stand(guest,millRoot,new Vec3(200,1.65,200));guest.setGameMode(GameType.SPECTATOR);stashMain();dev.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.WHEAT,10));aimMill(dev,false);da="block";}
            if(stage.startsWith("lever-")){aimMill(dev,true);da="block";}
            if(stage.equals("hold-start")){aimMill(dev,false);da="hold-mill-start";}
            if(stage.equals("held-late-tracker")){stand(guest,millRoot,new Vec3(4.7,3.4,-3.2));guest.setGameMode(GameType.SPECTATOR);aim(guest,MillGeometry.world(mill.root,mill.facing,new Vec3(1,1.55,1.5)));da="hold-mill-continue";ga="capture";executeAt=began+12;}
            if(stage.equals("release-early")){aimMill(dev,false);da="release-mill";ga="capture";executeAt=began+12;}
            if(stage.equals("tap-inspect")){aimMill(dev,false);da="tap-mill";ga="capture";executeAt=began+12;}
            if(stage.equals("hold-complete")){dev.closeContainer();aimMill(dev,false);da="hold-mill-complete";ga="capture";executeAt=began+30;}
            if(stage.equals("automatic-bag-pickup")){for(var p:List.of(dev,guest)){stashIfOvenWinner(p);stand(p,millRoot,new Vec3(p==guest?1.75:.25,1.65,-.65));aim(p,MillGeometry.world(mill.root,mill.facing,new Vec3(1,.51,.27)));}check(MillService.canOperate(level,dev,mill,millRoot)&&MillService.canOperate(level,guest,mill,millRoot),"both native pickup participants must retain authority");da=ga="capture";}
            if(stage.startsWith("axe-")){stashMain();dev.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.STONE_AXE));aimMill(dev,false);da=stage;}
            if(stage.equals("deed-place")){stashMain();if(dev.getOffhandItem().is(MillRegistry.DEED.get())){dev.setItemInHand(InteractionHand.MAIN_HAND,dev.getOffhandItem());dev.setItemInHand(InteractionHand.OFF_HAND,ItemStack.EMPTY);}else{int slot=-1;for(int i=0;i<36;i++)if(dev.getInventory().getItem(i).is(MillRegistry.DEED.get())){slot=i;break;}check(slot>=0,"missing returned mill deed");dev.setItemInHand(InteractionHand.MAIN_HAND,dev.getInventory().removeItemNoUpdate(slot));}stand(dev,millRoot,new Vec3(.5,1.62,-2));aim(dev,Vec3.atCenterOf(millRoot.below()).relative(Direction.UP,.5));da="block";}
            if(stage.equals("scoop")){stashMain();var bag=new ItemStack(ItemRegistry.FLOUR.get());BakingState.bag(Grain.WHEAT,20).write(bag);dev.setItemInHand(InteractionHand.MAIN_HAND,bag);dev.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(ItemRegistry.EMPTY_BOWL.get()));air();da="air";}
            if(stage.equals("pitcher-first")){stashMain();check(dev.getOffhandItem().is(ItemRegistry.FLOUR_BOWL.get()),"original scoop missing");dev.setItemInHand(InteractionHand.MAIN_HAND,dev.getOffhandItem());dev.setItemInHand(InteractionHand.OFF_HAND,ItemStack.EMPTY);var p=new ItemStack(ItemRegistry.PITCHER_EMPTY.get());WaterPortions.write(p,2);dev.setItemInHand(InteractionHand.OFF_HAND,p);air();da="air";}
            if(stage.equals("pitcher-second")||stage.equals("pitcher-empty-refusal")){stashMain();dev.setItemInHand(InteractionHand.MAIN_HAND,flour());air();da="air";}
            if(stage.equals("hold-empty")){stashMain();dev.setItemInHand(InteractionHand.MAIN_HAND,flour());var water=dev.getOffhandItem();check(WaterPortions.read(water).orElseThrow()==0,"unexpected water before native hold");dev.getInventory().add(water);dev.setItemInHand(InteractionHand.OFF_HAND,ItemStack.EMPTY);air();da="hold";}
            if(stage.equals("ordinary-help")){ga="help";}
            dev.containerMenu.broadcastChanges();guest.containerMenu.broadcastChanges();publish(stage,da,ga,shift,"RUNNING","");
        }
        void stashIfOvenWinner(ServerPlayer p){if(p.getMainHandItem().isEmpty())return;for(int i=1;i<36;i++)if(p.getInventory().getItem(i).isEmpty()){p.getInventory().setItem(i,p.getMainHandItem());p.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);return;}throw new IllegalStateException("winner pack full");}
        void air(){stand(dev,ovenRoot,new Vec3(.5,1.62,-3));aim(dev,dev.getEyePosition().add(0,4,-5));}
        int total(net.minecraft.world.item.Item item){return dev.getInventory().countItem(item)+guest.getInventory().countItem(item);}
        void tick() throws Exception {check(dev.connection.isAcceptingMessages()&&guest.connection.isAcceptingMessages(),"A real client disconnected");check(level.getGameTime()-began<1400,"native phase timed out: "+stages[id]);if(acks.contains(dev.getUUID())&&acks.contains(guest.getUUID())){if(allAckAt<0)allAckAt=level.getGameTime();int settle=Set.of("hold-start","held-late-tracker","release-early","tap-inspect").contains(stages[id])?1:15;if(level.getGameTime()>=allAckAt+settle){verify();next();}}}
        void verify(){var stage=stages[id];
            if(stage.equals("unauthorized-oven"))check(initialFood.hasPaidPayload()&&guest.getInventory().countItem(ItemRegistry.STAGED_LOAF.get())==0,"unauthorized native extraction paid");
            if(stage.equals("oven-race"))check(!initialFood.hasPaidPayload()&&level.isEmptyBlock(cavity())&&total(ItemRegistry.STAGED_LOAF.get())==1,"two native clients duplicated or lost oven output");
            if(stage.equals("mill-insert"))check(mill.contents.storedCount()==10&&dev.getMainHandItem().isEmpty(),"native mill insert");
            if(stage.equals("lever-coarse"))check(mill.contents.mode()==MillMode.COARSE,"native lever did not become coarse");
            if(stage.equals("lever-fine"))check(mill.contents.mode()==MillMode.FINE,"native lever did not return fine");
            if(stage.equals("hold-start")||stage.equals("held-late-tracker"))check(mill.contents.busy()&&mill.contents.job().orElseThrow().elapsed()>0,"native held/late tracking job missing");
            if(stage.equals("release-early"))check(!mill.contents.busy()&&mill.contents.storedCount()==10&&mill.contents.output().isEmpty()&&total(ItemRegistry.FLOUR.get())==0,"early native release failed exact refund");
            if(stage.equals("tap-inspect"))check(dev.containerMenu instanceof com.seggellion.britannia_mod.mill.MillMenu&&!mill.contents.busy()&&mill.contents.storedCount()==10,"native tap did not open view without work");
            if(stage.equals("hold-complete"))check(!mill.contents.busy()&&mill.contents.empty()&&total(ItemRegistry.FLOUR.get())+level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,new AABB(millRoot).inflate(4)).stream().filter(d->d.getItem().is(ItemRegistry.FLOUR.get())).mapToInt(d->d.getItem().getCount()).sum()==1,"held completion did not automatically deliver once");
            if(stage.equals("automatic-bag-pickup"))check(mill.contents.output().isEmpty()&&total(ItemRegistry.FLOUR.get())==1,"native automatic pickup: remaining_output="+mill.contents.output().getCount()+" collected_bags="+total(ItemRegistry.FLOUR.get()));
            if(stage.equals("axe-cancel"))check(MillStructures.get(level).at(millRoot)==mill&&total(MillRegistry.DEED.get())==0,"canceled native re-deed mutated machine");
            if(stage.equals("axe-confirm"))check(MillStructures.get(level).at(millRoot)==null&&total(MillRegistry.DEED.get())==1,"confirmed native axe did not return exactly one paid deed");
            if(stage.equals("deed-place")){mill=MillStructures.get(level).at(millRoot);check(mill!=null&&MillService.matchesAll(level,mill)&&total(MillRegistry.DEED.get())==0,"native deed placement did not pay all18 cells");}
            if(stage.equals("scoop"))check(BakingState.read(dev.getMainHandItem()).orElseThrow().portions()==19&&dev.getInventory().countItem(ItemRegistry.FLOUR_BOWL.get())==1&&dev.getOffhandItem().is(ItemRegistry.FLOUR_BOWL.get()),"one native scoop not conserved");
            if(stage.equals("pitcher-first")||stage.equals("pitcher-second")){int n=stage.equals("pitcher-first")?1:2;check(dev.getInventory().countItem(ItemRegistry.DOUGH.get())==n&&WaterPortions.read(dev.getOffhandItem()).orElseThrow()==2-n&&dev.getInventory().countItem(ItemRegistry.EMPTY_BOWL.get())==n,"native pitcher unit/container accounting "+n);}
            if(stage.equals("pitcher-empty-refusal"))check(dev.getMainHandItem().is(ItemRegistry.FLOUR_BOWL.get())&&dev.getInventory().countItem(ItemRegistry.DOUGH.get())==2&&WaterPortions.read(dev.getOffhandItem()).orElseThrow()==0,"empty native pitcher paid third dough");
            if(stage.equals("hold-empty"))check(dev.getMainHandItem().is(ItemRegistry.EMPTY_BOWL.get())&&dev.getInventory().countItem(ItemRegistry.DOUGH.get())==2,"native60tick discard did not return one bowl");
            var row=new JsonObject();row.addProperty("stage",stage);row.addProperty("status","PASS");row.addProperty("gameTime",level.getGameTime());row.addProperty("dev",dev.getUUID().toString());row.addProperty("guest",guest.getUUID().toString());row.addProperty("millElapsed",mill.contents.job().map(MillContents.Job::elapsed).orElse(-1));row.addProperty("dough",total(ItemRegistry.DOUGH.get()));row.addProperty("pitcherUnits",WaterPortions.read(dev.getOffhandItem()).orElse(-1));results.add(row);System.out.println("BAKING_MULTI PASS "+stage+" gameTime="+level.getGameTime());
        }
        void publish(String stage,String da,String ga,boolean shift,String status,String reason) throws Exception {var state=new JsonObject();state.addProperty("schema",1);state.addProperty("run",run.toString());state.addProperty("id",id);state.addProperty("stage",stage);state.addProperty("executeAt",executeAt);state.addProperty("status",status);state.addProperty("reason",reason);state.addProperty("scope","Actual two native loopback clients; controlled paid fixture resources. Held pulses use the production client gesture protocol; early release refunds; a fresh full hold auto-dispenses and two native players race the one world bag. Physical eviction is qualified separately.");state.addProperty("millBusy",mill.contents.busy());state.addProperty("millStored",mill.contents.storedCount());state.addProperty("millPending",mill.contents.output().getCount());state.addProperty("millElapsed",mill.contents.job().map(MillContents.Job::elapsed).orElse(-1));state.addProperty("operatorLeased",MillHoldSessions.operating(level,mill.id));state.add("results",results);var players=new JsonObject();players.add(dev.getUUID().toString(),actor(dev,da,shift));players.add(guest.getUUID().toString(),actor(guest,ga,shift));state.add("players",players);Files.writeString(statePath,new GsonBuilder().setPrettyPrinting().create().toJson(state)+"\n");}
        JsonObject actor(ServerPlayer p,String action,boolean shift){var j=new JsonObject();j.addProperty("action",action);j.addProperty("shift",shift);j.addProperty("main",net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(p.getMainHandItem().getItem()).toString());j.addProperty("off",net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(p.getOffhandItem().getItem()).toString());j.addProperty("yaw",p.getYRot());j.addProperty("pitch",p.getXRot());var eye=new JsonArray();eye.add(p.getEyePosition().x);eye.add(p.getEyePosition().y);eye.add(p.getEyePosition().z);j.add("eye",eye);var position=new JsonArray();position.add(p.getX());position.add(p.getY());position.add(p.getZ());j.add("position",position);var ray=p.pick(p.blockInteractionRange(),1,false);if(ray instanceof BlockHitResult hit&&ray.getType()==HitResult.Type.BLOCK){var target=new JsonArray();target.add(hit.getLocation().x);target.add(hit.getLocation().y);target.add(hit.getLocation().z);j.add("target",target);}j.addProperty("mill",millRoot.toShortString());return j;}
        void finish(boolean pass,String reason){done=true;try{publish("finished","finish","finish",false,pass?"PASS":"FAILED",reason);level.getServer().saveEverything(false,true,true);}catch(Exception x){com.mojang.logging.LogUtils.getLogger().error("MULTI report failed",x);}System.out.println("BAKING_MULTI "+(pass?"PASS":"FAILED")+" "+reason);}
    }
}
