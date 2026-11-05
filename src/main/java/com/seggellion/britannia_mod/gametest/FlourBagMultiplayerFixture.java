package com.seggellion.britannia_mod.gametest;

import com.google.gson.*;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.seggellion.britannia_mod.baking.*;
import com.seggellion.britannia_mod.bowlpreparation.BowlEmptyingPressState;
import com.seggellion.britannia_mod.registry.ItemRegistry;
import com.seggellion.britannia_mod.mill.*;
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

/** Paid transactions from two actual native clients; explicit, marked loopback fixture only. */
@EventBusSubscriber(modid="britannia_mod")
public final class FlourBagMultiplayerFixture {
    static final BlockPos ROOT=new BlockPos(1120,100,1008);
    static final BlockPos MILL=ROOT.east(16);static MillStructures.Installation mill;static StructureRecord millHouse;
    static final Set<UUID> hello=new HashSet<>(),acks=new HashSet<>();static ServerPlayer dev,guest;static ServerLevel level;
    static final JsonArray results=new JsonArray();static final List<String> stages=new ArrayList<>();static int id=-1;static long began,executeAt,settle=-1;static boolean done;
    static final Map<UUID,Vec3> targets=new HashMap<>();
    static void check(boolean value,String reason){if(!value)throw new IllegalStateException(reason);}
    static boolean allowed(ServerPlayer p){return BakingMultiplayerFixture.allowed(p);}
    @SubscribeEvent public static void register(RegisterCommandsEvent e){e.getDispatcher().register(Commands.literal("flourmulti")
        .then(Commands.literal("hello").executes(c->{var p=c.getSource().getPlayerOrException();check(allowed(p),"Marked local participant required");hello.add(p.getUUID());return 1;}))
        .then(Commands.literal("ack").then(Commands.argument("id",IntegerArgumentType.integer(0)).executes(c->{var p=c.getSource().getPlayerOrException();check(allowed(p),"Marked local participant required");if(IntegerArgumentType.getInteger(c,"id")==id)acks.add(p.getUUID());return 1;}))));}
    @SubscribeEvent public static void tick(ServerTickEvent.Post e){if(done)return;try{
        if(level==null){dev=e.getServer().getPlayerList().getPlayerByName("Dev");guest=e.getServer().getPlayerList().getPlayerByName("ApplianceGuest");
            if(dev==null||guest==null||!hello.contains(dev.getUUID())||!hello.contains(guest.getUUID()))return;check(allowed(dev)&&allowed(guest),"Fixture server guards");level=dev.serverLevel();prepare();next();return;}
        check(dev.connection.isAcceptingMessages()&&guest.connection.isAcceptingMessages(),"Native participant disconnected");check(level.getGameTime()-began<3600,"Native flour stage timed out "+stages.get(id));
        if(acks.size()==2){if(settle<0)settle=level.getGameTime()+15;if(level.getGameTime()>=settle){verify();next();}}
    }catch(Exception failure){com.mojang.logging.LogUtils.getLogger().error("Native flour fixture failure at stage "+id,failure);finish(false,failure.toString());}}
    static void prepare(){check(!dev.hasPermissions(2)&&!guest.hasPermissions(2),"Both flour participants must be non-op");
        check(com.seggellion.britannia_mod.util.HouseUtil.enclosingStructure(level,ROOT)==null,"Flour native fixture must be outside houses");
        for(int x=-4;x<=4;x++)for(int z=-4;z<=4;z++){var pos=ROOT.offset(x,-1,z);level.getChunk(pos);check(level.isEmptyBlock(pos),"Occupied native flour floor");level.setBlock(pos,Blocks.STONE.defaultBlockState(),Block.UPDATE_ALL);}
        for(int y=0;y<4;y++)check(level.isEmptyBlock(ROOT.above(y))&&level.getBlockEntity(ROOT.above(y))==null,"Occupied native bag root");
        stages.addAll(List.of("placement-race","open-world","scoop-race","pickup-scoop-race","final-scoop-race","air-open-sixty-four","closed-stack-bottom","closed-stack-middle","closed-stack-top","blocked-open-bottom","blocked-pickup-bottom","pickup-top","open-middle"));
        for(var grain:Grain.values()){stages.add("place-"+grain.id());stages.add("pickup-"+grain.id());}stages.addAll(List.of("survival-malt-native-insert","survival-malt-native-held-grits"));}
    static void aimMill(){dev.teleportTo(MILL.getX()+1,MILL.getY(),MILL.getZ()-2.5);var target=MillGeometry.world(MILL,Direction.NORTH,new Vec3(1,.51,.27));targets.put(dev.getUUID(),target);dev.lookAt(EntityAnchorArgument.Anchor.EYES,target);dev.setOldPosAndRot();SurvivalZoneHandler.applyTo(dev);}
    static void prepareMaltMill(){
        var box=new AABB(Vec3.atLowerCornerOf(MILL.offset(-4,-1,-5)),Vec3.atLowerCornerOf(MILL.offset(7,8,7)));
        millHouse=new StructureRecord(dev.getUUID(),box,box,UUID.randomUUID(),"small","FLOUR_MALT_NATIVE",null,0,level.dimension());StructureRegionManager.registerStructure(millHouse);
        for(int x=-3;x<=3;x++)for(int z=-3;z<=4;z++){var pos=MILL.offset(x,-1,z);level.getChunk(pos);check(level.isEmptyBlock(pos),"Occupied native malt floor");level.setBlock(pos,Blocks.STONE.defaultBlockState(),Block.UPDATE_ALL);}
        hands(dev,new ItemStack(MillRegistry.DEED.get()));aimMill();check(MillService.place(dev,MILL.below(),Direction.NORTH),"Paid native malt mill deed");mill=MillStructures.get(level).at(MILL);check(mill!=null,"Native malt mill missing");mill.contents.selectMode(MillMode.COARSE);
    }
    static void stand(ServerPlayer p,int elevation,Vec3 target){p.setGameMode(GameType.ADVENTURE);p.setNoGravity(true);p.setDeltaMovement(Vec3.ZERO);p.teleportTo(ROOT.getX()+(p==dev?.15:.85),ROOT.getY()+elevation,ROOT.getZ()-2.5);targets.put(p.getUUID(),target);p.lookAt(EntityAnchorArgument.Anchor.EYES,target);p.setOldPosAndRot();}
    static void hands(ServerPlayer p,ItemStack item){p.getInventory().clearContent();p.setItemInHand(InteractionHand.MAIN_HAND,item);p.setItemInHand(InteractionHand.OFF_HAND,ItemStack.EMPTY);BowlEmptyingPressState.release(p);}
    static ItemStack bag(int n,boolean open){return FlourBagWorldGameTests.bag(Grain.WHEAT,n,open);}
    static void removeOwned(){for(int y=3;y>=0;y--){var host=FlourBagService.bagAt(level,ROOT.above(y));if(host!=null){host.detachGrabbyPayload();level.setBlock(ROOT.above(y),Blocks.AIR.defaultBlockState(),Block.UPDATE_ALL);}else check(level.isEmptyBlock(ROOT.above(y)),"Foreign replacement at native root");}}
    static void seed(int n){removeOwned();hands(dev,bag(n,true));stand(dev,0,Vec3.atLowerCornerOf(ROOT).add(.5,0,.5));var hit=(BlockHitResult)dev.pick(dev.blockInteractionRange(),1,false);check(FlourBagService.place(dev,InteractionHand.MAIN_HAND,hit),"Paid race fixture placement");}
    static void next()throws Exception{if(++id==stages.size()){finish(true,"");return;}acks.clear();settle=-1;began=level.getGameTime();executeAt=began+60;String s=stages.get(id),da="wait",ga="wait";boolean shift=false;
        if(s.equals("placement-race")){for(var p:List.of(dev,guest)){var paid=bag(20,false);paid.setCount(64);hands(p,paid);stand(p,0,Vec3.atLowerCornerOf(ROOT).add(.5,0,.5));}da=ga="block";}
        if(s.equals("open-world")){hands(dev,ItemStack.EMPTY);stand(dev,0,Vec3.atCenterOf(ROOT));da="block";}
        if(s.equals("scoop-race")){for(var p:List.of(dev,guest)){hands(p,new ItemStack(ItemRegistry.EMPTY_BOWL.get()));stand(p,0,Vec3.atCenterOf(ROOT));}da=ga="block";}
        if(s.equals("pickup-scoop-race")||s.equals("final-scoop-race")){seed(1);for(var p:List.of(dev,guest)){hands(p,s.equals("pickup-scoop-race")&&p==dev?ItemStack.EMPTY:new ItemStack(ItemRegistry.EMPTY_BOWL.get()));stand(p,0,Vec3.atCenterOf(ROOT));}shift=s.equals("pickup-scoop-race");da=ga="block";}
        if(s.equals("air-open-sixty-four")){var paid=bag(20,false);paid.setCount(64);hands(dev,paid);dev.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(ItemRegistry.EMPTY_BOWL.get(),64));stand(dev,0,Vec3.atLowerCornerOf(ROOT).add(.5,8,-2));dev.setXRot(-80);shift=true;da="air";}
        if(s.startsWith("closed-stack-")){if(s.endsWith("bottom"))removeOwned();int y=s.endsWith("top")?2:s.endsWith("middle")?1:0;hands(dev,bag(20,false));stand(dev,Math.max(0,y-1),Vec3.atLowerCornerOf(ROOT.above(y)).add(.5,0,.5));da="block";}
        if(s.equals("blocked-open-bottom")||s.equals("blocked-pickup-bottom")){hands(dev,ItemStack.EMPTY);stand(dev,0,Vec3.atCenterOf(ROOT));shift=s.contains("pickup");da="block";}
        if(s.equals("pickup-top")){hands(dev,ItemStack.EMPTY);stand(dev,1,Vec3.atCenterOf(ROOT.above(2)));shift=true;da="block";}
        if(s.equals("open-middle")){hands(dev,ItemStack.EMPTY);stand(dev,1,Vec3.atCenterOf(ROOT.above()));da="block";}
        if(s.startsWith("place-")){removeOwned();var grain=Grain.byId(s.substring(6)).orElseThrow();hands(dev,FlourBagWorldGameTests.bag(grain,20,false));stand(dev,0,Vec3.atLowerCornerOf(ROOT).add(.5,0,.5));da="block";}
        if(s.startsWith("pickup-")&&Grain.byId(s.substring(7)).isPresent()){hands(guest,ItemStack.EMPTY);stand(guest,0,Vec3.atCenterOf(ROOT));shift=true;ga="block";}
        if(s.equals("survival-malt-native-insert")){prepareMaltMill();hands(dev,MaltBagDispatchGameTests.finishedMalt().copyWithCount(10));aimMill();da="block";}
        if(s.equals("survival-malt-native-held-grits")){hands(dev,ItemStack.EMPTY);aimMill();da="hold-mill";}
        dev.setShiftKeyDown(shift);guest.setShiftKeyDown(shift);dev.containerMenu.broadcastChanges();guest.containerMenu.broadcastChanges();publish(s,da,ga,shift,"RUNNING","");}
    static int total(Item item){return dev.getInventory().countItem(item)+guest.getInventory().countItem(item);}
    static BakingState state(int y){var host=FlourBagService.bagAt(level,ROOT.above(y));check(host!=null,"Missing native bag at height "+y);return BakingState.read(host.grabbyPayload()).orElseThrow();}
    static int heldPortions(){int n=0;for(var p:List.of(dev,guest))for(var stack:BakingInventoryPlan.snapshot(p))if(FlourBagService.isBag(stack)){var state=BakingState.read(stack);check(state.isPresent(),"Invalid native inventory bag for "+p.getGameProfile().getName()+": "+stack.save(level.registryAccess()));n+=state.get().portions()*stack.getCount();}return n;}
    static void verify(){String s=stages.get(id);
        if(s.equals("placement-race"))check(total(ItemRegistry.FLOUR.get())==127&&!state(0).opened(),"Two clients lost/duplicated placement payment");
        if(s.equals("open-world"))check(state(0).opened()&&state(0).portions()==20,"Native opening consumed flour");
        if(s.equals("scoop-race"))check(state(0).portions()==18&&total(ItemRegistry.FLOUR_BOWL.get())==2&&total(ItemRegistry.EMPTY_BOWL.get())==0,"Two native scoops did not conserve20");
        if(s.equals("pickup-scoop-race"))check(FlourBagService.bagAt(level,ROOT)==null&&heldPortions()+total(ItemRegistry.FLOUR_BOWL.get())==1,"Native pickup versus final scoop duplicated/lost portion");
        if(s.equals("final-scoop-race"))check(FlourBagService.bagAt(level,ROOT)==null&&total(ItemRegistry.FLOUR_BOWL.get())==1&&total(ItemRegistry.EMPTY_BOWL.get())==1,"Two native clients paid final portion twice");
        if(s.equals("air-open-sixty-four"))check(dev.getMainHandItem().getCount()==63&&!BakingState.read(dev.getMainHandItem()).orElseThrow().opened()&&heldPortions()==1280&&dev.getOffhandItem().getCount()==64&&dev.getInventory().countItem(ItemRegistry.FLOUR_BOWL.get())==0,"Native air opening split/portion accounting");
        if(s.startsWith("closed-stack-")||s.startsWith("blocked-")){int height=s.endsWith("middle")?2:s.endsWith("bottom")&&s.startsWith("closed")?1:3;for(int y=0;y<height;y++)check(!state(y).opened()&&state(y).portions()==20,"Native closed stack changed");}
        if(s.equals("pickup-top"))check(FlourBagService.bagAt(level,ROOT.above(2))==null&&total(ItemRegistry.FLOUR.get())==1&&!state(0).opened()&&!state(1).opened(),"Native top-down pickup");
        if(s.equals("open-middle"))check(state(1).opened()&&state(1).portions()==20&&!state(0).opened(),"Native top-down opening");
        if(s.startsWith("place-"))check(state(0).grain().id().equals(s.substring(6))&&!state(0).opened()&&dev.getMainHandItem().isEmpty(),"Native flour type placement");
        if(s.startsWith("pickup-")&&Grain.byId(s.substring(7)).isPresent()){var grain=Grain.byId(s.substring(7)).orElseThrow();check(FlourBagService.bagAt(level,ROOT)==null&&ItemStack.matches(guest.getMainHandItem(),FlourBagWorldGameTests.bag(grain,20,false)),"Native stranger pickup changed exact paid state");}
        if(s.equals("survival-malt-native-insert"))check(mill.contents.storedCount()==10&&dev.getMainHandItem().isEmpty()&&mill.contents.mode()==MillMode.COARSE,"Native survival-completion malt was intercepted before insertion");
        if(s.equals("survival-malt-native-held-grits")){
            var paid=new ArrayList<ItemStack>();for(var p:List.of(dev,guest))for(var stack:BakingInventoryPlan.snapshot(p))if(stack.is(ItemRegistry.GRIST_BAG.get()))paid.add(stack);
            for(var drop:level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,new AABB(MILL).inflate(6),d->d.getItem().is(ItemRegistry.GRIST_BAG.get())))paid.add(drop.getItem());
            check(!mill.contents.busy()&&mill.contents.empty()&&paid.size()==1&&paid.getFirst().getCount()==1&&paid.getFirst().get(net.minecraft.core.component.DataComponents.CUSTOM_DATA).copyTag().getInt("QualityScore")==73&&total(ItemRegistry.MALTED_BARLEY.get())==0,"Native held malt did not auto-dispense exactly one provenance-bearing grits bag");
        }
        for(var p:List.of(dev,guest))check(p.gameMode.getGameModeForPlayer()==GameType.ADVENTURE&&(s.startsWith("survival-malt")||!p.getAbilities().mayBuild)&&!p.hasPermissions(2),"Adventure permissions relaxed");
        var row=new JsonObject();row.addProperty("stage",s);row.addProperty("status","PASS");row.addProperty("gameTime",level.getGameTime());results.add(row);System.out.println("FLOUR_MULTI PASS "+s);}
    static JsonObject actor(ServerPlayer p,String action,boolean shift){var o=new JsonObject();o.addProperty("action",action);o.addProperty("shift",shift);o.addProperty("main",net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(p.getMainHandItem().getItem()).toString());o.addProperty("off",net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(p.getOffhandItem().getItem()).toString());o.addProperty("yaw",p.getYRot());o.addProperty("pitch",p.getXRot());var a=new JsonArray();a.add(p.getX());a.add(p.getY());a.add(p.getZ());o.add("position",a);var target=targets.get(p.getUUID());if(target!=null){var t=new JsonArray();t.add(target.x);t.add(target.y);t.add(target.z);o.add("target",t);}return o;}
    static void publish(String stage,String da,String ga,boolean shift,String status,String reason)throws Exception{var o=new JsonObject();o.addProperty("status",status);o.addProperty("reason",reason);o.addProperty("id",id);o.addProperty("stage",stage);o.addProperty("executeAt",executeAt);o.add("results",results);var players=new JsonObject();players.add(dev.getUUID().toString(),actor(dev,da,shift));players.add(guest.getUUID().toString(),actor(guest,ga,shift));o.add("players",players);var path=level.getServer().getWorldPath(LevelResource.ROOT).resolve("flour-multi-state.json");var temp=path.resolveSibling("flour-multi-state.next");Files.writeString(temp,new GsonBuilder().setPrettyPrinting().create().toJson(o)+"\n");Files.move(temp,path,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}
    static void finish(boolean pass,String reason){done=true;try{if(level!=null){publish("finished","finish","finish",false,pass?"PASS":"FAILED",reason);level.getServer().saveEverything(false,true,true);}}catch(Exception failure){com.mojang.logging.LogUtils.getLogger().error("Flour native report failed",failure);}System.out.println("FLOUR_MULTI "+(pass?"PASS":"FAILED")+" "+reason);}
}
