package com.seggellion.britannia_mod.gametest;

import com.google.gson.*;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.seggellion.britannia_mod.cannon.*;
import com.seggellion.britannia_mod.cannon.pile.*;
import com.seggellion.britannia_mod.baking.*;
import java.nio.file.*;
import java.util.*;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.*;
import net.minecraft.server.level.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.*;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Marked, disposable two-real-client fixture only; never included in either distribution JAR. */
@EventBusSubscriber(modid="britannia_mod")
public final class CannonPileMultiplayerFixture {
    public static final BlockPos ROOT=new BlockPos(15,120,15);
    static final String[] LABELS={"north-one","north-two","north-three","north-four","fifth-refused","whole-pickup","west-one","west-two","west-three","west-four","public-pickup","south-one","south-two","south-three","south-four","foreign-refused","full-pack-refused","confirmed-recovery","east-one","east-two"};
    static final Set<UUID> hello=new HashSet<>(),acks=new HashSet<>();static final JsonArray results=new JsonArray(),admittedDrops=new JsonArray();
    static ServerLevel level;static ServerPlayer dev,guest;static CannonPileGameTests.Fixture fixture;static Path path;static int id=-1,cancelled;static long began,executeAt;static boolean done,blockDrops=true;
    static List<ItemStack> expected=List.of();
    static void check(boolean v,String reason){if(!v)throw new IllegalStateException(reason);}
    static boolean allowed(ServerPlayer p){return Boolean.getBoolean("britannia.cannonPilePreview")&&BakingMultiplayerFixture.allowed(p)&&Files.isRegularFile(p.server.getWorldPath(LevelResource.ROOT).resolve("cannon-c07-fixture.json"));}
    @SubscribeEvent public static void commands(RegisterCommandsEvent e){e.getDispatcher().register(Commands.literal("cannonpilemulti")
        .then(Commands.literal("hello").executes(c->{var p=c.getSource().getPlayerOrException();check(allowed(p),"Marked C07 participant required");hello.add(p.getUUID());return 1;}))
        .then(Commands.literal("ack").then(Commands.argument("stage",IntegerArgumentType.integer(0)).executes(c->{var p=c.getSource().getPlayerOrException();check(allowed(p),"Marked C07 participant required");if(IntegerArgumentType.getInteger(c,"stage")==id)acks.add(p.getUUID());return 1;}))));}
    @SubscribeEvent public static void drops(EntityJoinLevelEvent e){
        if(!Boolean.getBoolean("britannia.cannonPilePreview")||!(e.getEntity() instanceof ItemEntity item)||!CannonLoad.isIronBall(item.getItem())||item.position().distanceToSqr(Vec3.atCenterOf(ROOT))>64)return;
        if(blockDrops){e.setCanceled(true);cancelled++;}else{var row=new JsonObject();row.addProperty("item",item.getItem().save(e.getLevel().registryAccess()).toString());row.addProperty("owner",String.valueOf(item.getTarget()));admittedDrops.add(row);}
    }
    @SubscribeEvent public static void tick(ServerTickEvent.Post e){
        if(done||!Boolean.getBoolean("britannia.cannonPilePreview"))return;
        try{
            var marker=e.getServer().getWorldPath(LevelResource.ROOT).resolve("cannon-c07-fixture.json");
            if(level==null&&e.getServer().isDedicatedServer()&&Boolean.getBoolean("britannia.applianceDedicatedQualification")&&"127.0.0.1".equals(e.getServer().getLocalIp())&&Files.isRegularFile(marker)){
                var m=JsonParser.parseString(Files.readString(marker)).getAsJsonObject();
                if(m.get("restart").getAsBoolean()){
                    check(m.get("scope").getAsString().equals("cannon-c07-two-native-clients"),"Marked C07 restart required");var l=e.getServer().overworld();
                    for(int x=-1;x<=1;x++)for(int z=-1;z<=1;z++)l.getChunk(x,z);
                    var queue=BakingRecovery.get(l);var standing=CannonPileService.at(l,ROOT);check(queue.owedCount()==4&&standing!=null&&standing.valid()&&standing.contents().count()==2&&CannonPileSources.live(standing),"Restart lost/duplicated pending debt or standing pile");
                    check(standing.contents().save(l.registryAccess()).toString().equals(m.get("standing_contents").getAsString())&&standing.id().toString().equals(m.get("standing_id").getAsString())&&standing.getBlockState().getValue(CannonPileBlock.FACING)==Direction.EAST,"Restart changed standing pile metadata/identity/facing");
                    var before=queue.save(new net.minecraft.nbt.CompoundTag(),l.registryAccess());blockDrops=false;queue.deliverLoaded(l);queue.deliverLoaded(l);
                    check(queue.owedCount()==0&&admittedDrops.size()==4,"Restart recovery did not deliver once");
                    var owner=m.get("owner").getAsString();for(var raw:admittedDrops)check(raw.getAsJsonObject().get("owner").getAsString().equals(owner),"Wrong recovery owner");
                    var persisted=new ArrayList<String>();for(var row:before.getList("Debts",net.minecraft.nbt.Tag.TAG_COMPOUND))for(var item:((net.minecraft.nbt.CompoundTag)row).getList("Items",net.minecraft.nbt.Tag.TAG_COMPOUND))persisted.add(item.toString());
                    check(new HashSet<>(persisted).equals(new HashSet<>(admittedDrops.asList().stream().map(v->v.getAsJsonObject().get("item").getAsString()).toList())),"Restart changed individual components");
                    var receipt=new JsonObject();receipt.addProperty("status","PASS");receipt.addProperty("pending_before",4);receipt.addProperty("pending_after",0);receipt.addProperty("normal_restart",true);receipt.addProperty("standing_count",2);receipt.addProperty("standing_identity",standing.id().toString());receipt.addProperty("standing_contents",standing.contents().save(l.registryAccess()).toString());receipt.add("drops",admittedDrops);Files.writeString(marker.resolveSibling("cannon-c07-reload.json"),new GsonBuilder().setPrettyPrinting().create().toJson(receipt)+"\n");
                    done=true;System.out.println("CANNON_C07_RELOAD PASS");e.getServer().halt(false);return;
                }
            }
            if(level==null){dev=e.getServer().getPlayerList().getPlayerByName("Dev");guest=e.getServer().getPlayerList().getPlayerByName("ApplianceGuest");if(dev==null||guest==null||!hello.contains(dev.getUUID())||!hello.contains(guest.getUUID())||!allowed(dev)||!allowed(guest))return;
                check(!dev.hasPermissions(2)&&!guest.hasPermissions(2)&&com.seggellion.britannia_mod.server.auth.ServerAuthRegistry.credentials(e.getServer()).isEmpty(),"Non-op isolated fixture required");
                level=dev.serverLevel();fixture=new CannonPileGameTests.Fixture(level,ROOT,dev,false);path=marker.resolveSibling("cannon-c07-state.json");next();return;
            }
            check(dev.connection.isAcceptingMessages()&&guest.connection.isAcceptingMessages(),"Native participant disconnected");check(level.getGameTime()-began<1200,"C07 stage timeout "+id);
            if(acks.size()==2&&level.getGameTime()>executeAt+20){verify();next();}
        }catch(Exception failure){com.mojang.logging.LogUtils.getLogger().error("C07 native fixture failure "+id,failure);finish(false,failure.toString());}
    }
    static ServerPlayer active(){return id>=6&&id<=9||id==15?guest:dev;}
    static boolean add(){return id<=4||id>=6&&id<=9||id>=11&&id<=14||id>=18;}
    static int expectedCount(){if(id<=3)return id+1;if(id==4)return 4;if(id==5)return 0;if(id<=9)return id-5;if(id==10)return 0;if(id<=14)return id-10;if(id>=18)return id-17;return id<=16?4:0;}
    static Vec3 target(){return Vec3.atLowerCornerOf(ROOT).add(.5,CannonPileService.at(level,ROOT)==null?0:.12,.5);}
    static void hands(ServerPlayer p,ItemStack held){p.closeContainer();p.setItemInHand(InteractionHand.MAIN_HAND,held);p.setItemInHand(InteractionHand.OFF_HAND,ItemStack.EMPTY);p.getInventory().setChanged();p.inventoryMenu.sendAllDataToRemote();}
    static void next()throws Exception{
        if(++id==LABELS.length){finish(true,"");return;}acks.clear();began=level.getGameTime();executeAt=began+40;
        if(id==11)fixture.house=CannonTestWorld.registerHouse(level,dev.getUUID(),UUID.randomUUID(),ROOT);
        dev.getInventory().clearContent();guest.getInventory().clearContent();
        var actor=active();var observer=actor==dev?guest:dev;actor.setGameMode(GameType.ADVENTURE);actor.setNoGravity(true);actor.setShiftKeyDown(!add()&&id!=17);
        Vec3 foot=id>=18?Vec3.atLowerCornerOf(ROOT).add(2.7,0,.5):id>=6&&id<=9?Vec3.atLowerCornerOf(ROOT).add(-2.2,0,.5):id>=11?Vec3.atLowerCornerOf(ROOT).add(.5,0,2.7):Vec3.atLowerCornerOf(ROOT).add(.5,0,-2.2);
        actor.teleportTo(foot.x,foot.y,foot.z);actor.lookAt(EntityAnchorArgument.Anchor.EYES,target());actor.setOldPosAndRot();com.seggellion.britannia_mod.structure.SurvivalZoneHandler.applyTo(actor);
        observer.setGameMode(GameType.SPECTATOR);var eye=Vec3.atLowerCornerOf(ROOT).add(1.55,.95,-1.55);observer.teleportTo(eye.x,eye.y-observer.getEyeHeight(),eye.z);observer.lookAt(EntityAnchorArgument.Anchor.EYES,Vec3.atLowerCornerOf(ROOT).add(.5,.16,.5));observer.setOldPosAndRot();
        hands(actor,add()?CannonPileGameTests.ball("native-"+id):id==17?new ItemStack(com.seggellion.britannia_mod.registry.ItemRegistry.TWO_HANDED_AXE.get()):ItemStack.EMPTY);hands(observer,ItemStack.EMPTY);
        if(id==16){for(int slot=0;slot<36;slot++)if(slot!=actor.getInventory().selected)actor.getInventory().setItem(slot,new ItemStack(Items.STONE,64));actor.inventoryMenu.sendAllDataToRemote();}
        if(id==3||id==9||id==14)expected=List.of();
        publish("RUNNING","");
    }
    static void verify(){
        var be=CannonPileService.at(level,ROOT);int count=be==null?0:be.contents().count();check(count==expectedCount(),"C07 count mismatch "+id+" actual "+count);
        if(be!=null){check(be.valid()&&CannonPileSources.live(be),"Native live source/state lost");if(id==3||id==9||id==14)expected=be.contents().paid();}
        if(add())check(id==4?active().getMainHandItem().getCount()==1:active().getMainHandItem().isEmpty(),"Native addition/fifth accounting");
        if(id==5||id==10){var actual=CannonPileGameTests.balls(dev);check(actual.size()==4,"Native whole pickup count");for(var s:expected)check(actual.stream().filter(t->ItemStack.matches(s,t)).count()==1,"Native per-ball data changed");}
        if(id==15||id==16)check(CannonPileGameTests.balls(active()).isEmpty(),"Refused pickup gave items");
        if(id==17){var queue=BakingRecovery.get(level);queue.deliverLoaded(level);check(queue.owedCount()==4&&cancelled>0&&fixture.drops().isEmpty(),"Cancelled native recovery not retained");}
        var row=new JsonObject();row.addProperty("id",id);row.addProperty("label",LABELS[id]);row.addProperty("status","PASS");row.addProperty("count",count);row.addProperty("paid",be==null?0:be.contents().paid().size());row.addProperty("active_player",active().getGameProfile().getName());row.addProperty("inventory_balls",CannonPileGameTests.balls(active()).size());row.addProperty("owed",BakingRecovery.get(level).owedCount());row.addProperty("cancelled_drop_admissions",cancelled);if(be!=null){row.addProperty("identity",be.id().toString());row.addProperty("facing",be.getBlockState().getValue(CannonPileBlock.FACING).getName());row.addProperty("contents",be.contents().save(level.registryAccess()).toString());}results.add(row);System.out.println("CANNON_C07_MULTI PASS "+LABELS[id]);
    }
    static JsonArray xyz(Vec3 p){var a=new JsonArray();a.add(p.x);a.add(p.y);a.add(p.z);return a;}
    static JsonObject actor(ServerPlayer p){var o=new JsonObject();o.add("position",xyz(p.position()));o.add("target",xyz(p==active()?target():Vec3.atLowerCornerOf(ROOT).add(.5,.16,.5)));o.addProperty("action",p!=active()?"observe":add()?"add":id==17?"axe":"pickup");o.addProperty("main",net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(p.getMainHandItem().getItem()).toString());return o;}
    static void publish(String status,String reason)throws Exception{
        var o=new JsonObject();o.addProperty("status",status);o.addProperty("reason",reason);o.addProperty("id",id);o.addProperty("stage",id>=0&&id<LABELS.length?LABELS[id]:"finished");o.addProperty("executeAt",executeAt);o.addProperty("expected_count",id>=0&&id<LABELS.length?expectedCount():0);o.add("results",results);var players=new JsonObject();if(dev!=null)players.add(dev.getUUID().toString(),actor(dev));if(guest!=null)players.add(guest.getUUID().toString(),actor(guest));o.add("players",players);
        String data=new GsonBuilder().setPrettyPrinting().create().toJson(o)+"\n";var temp=path.resolveSibling("cannon-c07-state.next");Files.writeString(temp,data);try{Files.move(temp,path,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);}catch(java.nio.file.AccessDeniedException busy){Files.writeString(path,data);}
    }
    static void finish(boolean pass,String reason){done=true;try{if(level!=null){publish(pass?"PASS":"FAILED",reason);if(pass){var p=path.resolveSibling("cannon-c07-fixture.json");var marker=JsonParser.parseString(Files.readString(p)).getAsJsonObject();marker.addProperty("restart",true);marker.addProperty("owner",dev.getUUID().toString());var be=CannonPileService.at(level,ROOT);marker.addProperty("standing_id",be.id().toString());marker.addProperty("standing_contents",be.contents().save(level.registryAccess()).toString());Files.writeString(p,new GsonBuilder().setPrettyPrinting().create().toJson(marker)+"\n");}level.getServer().saveEverything(false,true,true);}}catch(Exception e){com.mojang.logging.LogUtils.getLogger().error("C07 native receipt failed",e);}System.out.println("CANNON_C07_MULTI "+(pass?"PASS":"FAILED")+" "+reason);}
}
