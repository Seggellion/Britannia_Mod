package com.seggellion.britannia_mod.gametest;

import com.google.gson.*;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.seggellion.britannia_mod.cannon.*;
import com.seggellion.britannia_mod.baking.BakingInventoryPlan;
import com.seggellion.britannia_mod.registry.ItemRegistry;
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
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Explicitly marked disposable loopback fixture; excluded from both distributable JARs. */
@EventBusSubscriber(modid="britannia_mod")
public final class CannonRevisionMultiplayerFixture {
    public static final BlockPos ROOT=new BlockPos(15,120,15);
    record View(String label,int slot,Vec3 eye,CannonAim aim){}
    static final List<Direction> FACINGS=List.of(Direction.NORTH,Direction.EAST,Direction.SOUTH,Direction.WEST);
    static final List<View> BASE_VIEWS=List.of(
        new View("side-0",0,new Vec3(-85,35,4),new CannonAim(0,0)),
        new View("side-15",0,new Vec3(-85,35,4),new CannonAim(0,15)),
        new View("side-30",0,new Vec3(-85,35,4),new CannonAim(0,30)),
        new View("front",0,new Vec3(0,28,-80),CannonAim.NEUTRAL),
        new View("top",0,new Vec3(.1,125,4.1),CannonAim.NEUTRAL),
        new View("isometric-north",0,new Vec3(60,53,-70),CannonAim.NEUTRAL),
        new View("isometric-east",1,new Vec3(60,53,-70),CannonAim.NEUTRAL),
        new View("isometric-south",2,new Vec3(60,53,-70),CannonAim.NEUTRAL),
        new View("isometric-west",3,new Vec3(60,53,-70),CannonAim.NEUTRAL),
        new View("yaw-minus-8",0,new Vec3(60,53,-70),new CannonAim(-8,0)),
        new View("yaw-plus-8",0,new Vec3(60,53,-70),new CannonAim(8,0)),
        new View("combined-minus",0,new Vec3(-85,42,4),new CannonAim(-8,30)),
        new View("combined-plus",0,new Vec3(60,53,-70),new CannonAim(8,30)));
    static List<View> VIEWS=BASE_VIEWS;
    static List<View> c08Views(){
        var views=new ArrayList<>(BASE_VIEWS);
        var cameras=Map.of("side",new Vec3(-85,35,4),"front",new Vec3(0,28,-80),"top",new Vec3(.1,125,4.1),"isometric",new Vec3(60,53,-70));
        for(int slot=0;slot<4;slot++)for(int pitch:new int[]{0,15,30})for(String label:List.of("front","side","top","isometric")){
            // Retain the original 13 views, adding only missing members of the 48-view matrix.
            boolean covered=slot==0&&(label.equals("side")||pitch==0)||slot>0&&pitch==0&&label.equals("isometric");
            if(!covered)views.add(new View("c08-"+FACINGS.get(slot).getName()+"-"+label+"-"+pitch,slot,cameras.get(label),new CannonAim(0,pitch)));
        }
        check(views.size()==52,"C08 full cardinal/elevation gallery is incomplete");return List.copyOf(views);
    }
    static final List<CannonStructures.Installation> gallery=new ArrayList<>();
    static boolean galleryStage(){return id>=0&&id<VIEWS.size();}
    static BlockPos galleryRoot(){return gallery.get(VIEWS.get(id).slot()).root;}
    static Vec3 galleryTarget(){var e=gallery.get(VIEWS.get(id).slot());return CannonModelSpace.world(e.root,e.facing,new Vec3(0,17,1));}
    static void gallerySetup(){
        var view=VIEWS.get(id);var e=gallery.get(view.slot());CannonRevisionGameTests.fixturePose(level,e,view.aim());
        for(var p:List.of(dev,guest)){p.setGameMode(GameType.SPECTATOR);p.setNoGravity(true);hands(p,ItemStack.EMPTY);var camera=view.eye();if(p==guest)camera=new Vec3(-60,53,-70);var eye=CannonModelSpace.world(e.root,e.facing,camera);p.teleportTo(eye.x,eye.y-p.getEyeHeight(),eye.z);p.lookAt(EntityAnchorArgument.Anchor.EYES,galleryTarget());p.setOldPosAndRot();}
    }
    static final CannonAim[] GOALS={new CannonAim(0,0),new CannonAim(0,30),new CannonAim(-8,15),new CannonAim(8,15)};
    static final String[] LABELS={"minimum-terrain","maximum-tree","right-traverse","left-traverse-race"};
    static final Set<UUID> hello=new HashSet<>(),acks=new HashSet<>();
    static final JsonArray results=new JsonArray();static final Map<BlockPos,net.minecraft.world.level.block.state.BlockState> targets=new LinkedHashMap<>();
    static ServerPlayer dev,guest;static ServerLevel level;static CannonStructures.Installation cannon;static CannonTestWorld fixture;
    static CannonballProjectile ball;static List<ItemStack> paid;static JsonArray trajectory;static JsonObject spawn;
    static int id=-1,admitted;static long began,executeAt;static boolean done,followGuest;static Path path;
    static int phase(){return (id-VIEWS.size())%5;}
    static int shot(){return (id-VIEWS.size())/5;}
    static void check(boolean v,String reason){if(!v)throw new IllegalStateException(reason);}
    static boolean allowed(ServerPlayer p){return Boolean.getBoolean("britannia.cannonRevisionPreview")&&BakingMultiplayerFixture.allowed(p)&&Files.isRegularFile(p.server.getWorldPath(LevelResource.ROOT).resolve("cannon-c01-r1-fixture.json"));}
    @SubscribeEvent public static void register(RegisterCommandsEvent e){e.getDispatcher().register(Commands.literal("cannonrevisionmulti")
        .then(Commands.literal("hello").executes(c->{var p=c.getSource().getPlayerOrException();check(allowed(p),"Marked C01-R1 native participant required");hello.add(p.getUUID());return 1;}))
        .then(Commands.literal("ack").then(Commands.argument("id",IntegerArgumentType.integer(0)).executes(c->{var p=c.getSource().getPlayerOrException();check(allowed(p),"Marked participant required");if(IntegerArgumentType.getInteger(c,"id")==id)acks.add(p.getUUID());return 1;})))
        .then(Commands.literal("camera").then(Commands.argument("id",IntegerArgumentType.integer(0)).executes(c->{var p=c.getSource().getPlayerOrException();check(allowed(p)&&p==guest&&phase()==4&&IntegerArgumentType.getInteger(c,"id")==id,"C01-R1 observer camera only");p.setGameMode(GameType.SPECTATOR);return 1;})))
        .then(Commands.literal("wide").then(Commands.argument("id",IntegerArgumentType.integer(0)).executes(c->{var p=c.getSource().getPlayerOrException();check(allowed(p)&&p==guest&&p.isSpectator()&&phase()==4&&IntegerArgumentType.getInteger(c,"id")==id,"C01-R1 observer wide camera only");followGuest=false;p.teleportTo(ROOT.getX()+32,ROOT.getY()+24-p.getEyeHeight(),ROOT.getZ()-30);p.lookAt(EntityAnchorArgument.Anchor.EYES,new Vec3(ROOT.getX()+1,ROOT.getY()+10,ROOT.getZ()-30));p.setOldPosAndRot();return 1;})))
        .then(Commands.literal("follow").then(Commands.argument("id",IntegerArgumentType.integer(0)).executes(c->{var p=c.getSource().getPlayerOrException();check(allowed(p)&&p==guest&&p.isSpectator()&&phase()==4&&IntegerArgumentType.getInteger(c,"id")==id,"C01-R1 observer follow camera only");followGuest=true;return 1;})))
        .then(Commands.literal("impact").then(Commands.argument("id",IntegerArgumentType.integer(0)).executes(c->{var p=c.getSource().getPlayerOrException();check(allowed(p)&&p==guest&&p.isSpectator()&&phase()==4&&IntegerArgumentType.getInteger(c,"id")==id&&ball!=null&&ball.isRemoved(),"C01-R1 resolved-impact camera only");followGuest=false;var eye=ball.center().add(2.5,1.5,2.5);p.teleportTo(eye.x,eye.y-p.getEyeHeight(),eye.z);p.lookAt(EntityAnchorArgument.Anchor.EYES,ball.center());p.setOldPosAndRot();return 1;}))));}
    @SubscribeEvent public static void joined(EntityJoinLevelEvent e){if(level==null||done||e.getLevel()!=level||!(e.getEntity() instanceof CannonballProjectile b)||b.getOwner()!=dev)return;
        check(phase()==4,"Projectile appeared outside native firing stage");admitted++;ball=b;spawn=new JsonObject();spawn.addProperty("uuid",b.getUUID().toString());spawn.add("center",xyz(b.center()));spawn.add("velocity",xyz(b.getDeltaMovement()));spawn.addProperty("yaw",cannon.aim().yaw());spawn.addProperty("pitch",cannon.aim().pitch());
        try{publish("RUNNING","");}catch(Exception failure){throw new IllegalStateException(failure);}}
    @SubscribeEvent public static void tick(ServerTickEvent.Post event){if(done||!Boolean.getBoolean("britannia.cannonRevisionPreview"))return;try{
        if(level==null&&event.getServer().isDedicatedServer()&&Boolean.getBoolean("britannia.applianceDedicatedQualification")&&"127.0.0.1".equals(event.getServer().getLocalIp())){
            var marker=event.getServer().getWorldPath(LevelResource.ROOT).resolve("cannon-c01-r1-fixture.json");
            if(Files.isRegularFile(marker)){
                var m=JsonParser.parseString(Files.readString(marker)).getAsJsonObject();
                if(m.get("restart").getAsBoolean()){
                    check(m.get("scope").getAsString().equals("cannon-c01-r1-two-native-clients"),"Marked C01-R1 restart only");var l=event.getServer().overworld();
                    var e=CannonStructures.get(l).byId(UUID.fromString(m.get("installation").getAsString()));
                    var originalDeed=ItemStack.parse(l.registryAccess(),net.minecraft.nbt.TagParser.parseTag(m.get("paid_deed").getAsString())).orElseThrow();
                    check(e!=null&&e.contents().isEmpty()&&e.aim().equals(GOALS[3])&&ItemStack.matches(e.paidDeed(),originalDeed),"Restart recreated consumed inputs or changed pose/deed");
                    for(var p:CannonStructures.claimCells(e))l.getChunk(p);check(CannonService.matchesAll(l,e)&&CannonService.supportValid(l,e),"Restart lost cannon identities/supports");
                    var receipt=new JsonObject();receipt.addProperty("status","PASS");receipt.addProperty("installation",e.id.toString());receipt.addProperty("load",e.contents().stage().name());receipt.addProperty("yaw",e.aim().yaw());receipt.addProperty("pitch",e.aim().pitch());receipt.addProperty("epoch",e.epoch());receipt.addProperty("paid_deed_unchanged",true);receipt.addProperty("scope","Normal dedicated JVM restart; no external house-service persistence claim");
                    int restored=0;for(var raw:m.getAsJsonArray("gallery")){var row=raw.getAsJsonObject();var g=CannonStructures.get(l).byId(UUID.fromString(row.get("id").getAsString()));check(g!=null&&g.aim().yaw()==row.get("yaw").getAsInt()&&g.aim().pitch()==row.get("pitch").getAsInt()&&g.contents().isEmpty(),"Restart changed gallery pose/load");for(var p:CannonStructures.claimCells(g))l.getChunk(p);check(CannonService.matchesAll(l,g)&&CannonService.supportValid(l,g),"Restart changed gallery members/supports");restored++;}
                    receipt.addProperty("restored_cardinal_cannons",restored);receipt.addProperty("pitch_pivot_y",CannonModelSpace.PITCH_PIVOT.y);receipt.add("muzzle",xyz(CannonModelSpace.muzzle(e.root,e.facing,e.aim().yaw(),e.aim().pitch())));
                    Files.writeString(marker.resolveSibling("cannon-c01-r1-reload.json"),new GsonBuilder().setPrettyPrinting().create().toJson(receipt)+"\n");done=true;System.out.println("CANNON_C01_R1_RELOAD PASS");event.getServer().halt(false);return;
                }
            }
        }
        if(level==null){dev=event.getServer().getPlayerList().getPlayerByName("Dev");guest=event.getServer().getPlayerList().getPlayerByName("ApplianceGuest");if(dev==null||guest==null||!hello.contains(dev.getUUID())||!hello.contains(guest.getUUID())||!allowed(dev)||!allowed(guest))return;
            level=dev.serverLevel();path=event.getServer().getWorldPath(LevelResource.ROOT).resolve("cannon-c01-r1-state.json");prepare();next();return;}
        check(dev.connection.isAcceptingMessages()&&guest.connection.isAcceptingMessages(),"C01-R1 native participant disconnected");check(level.getGameTime()-began<1500,"C01-R1 native stage timeout "+id);
        if(phase()==4&&ball!=null&&!ball.isRemoved()){var sample=new JsonObject();sample.addProperty("tick",ball.flightTicks());sample.add("center",xyz(ball.center()));sample.add("velocity",xyz(ball.getDeltaMovement()));trajectory.add(sample);}
        if(phase()==4&&ball!=null&&followGuest&&!ball.isRemoved()){var eye=ball.center().add(1.6,.8,1.6);guest.teleportTo(eye.x,eye.y-guest.getEyeHeight(),eye.z);guest.lookAt(EntityAnchorArgument.Anchor.EYES,ball.center());guest.setOldPosAndRot();}
        if(phase()==4&&ball!=null&&ball.isRemoved()&&spawn!=null&&!spawn.has("impact_center")){spawn.add("impact_center",xyz(ball.center()));spawn.addProperty("impact",ball.resolution().kind().name());publish("RUNNING","");}
        if(acks.size()==2&&level.getGameTime()>=executeAt+20&&(galleryStage()||phase()!=4||ball!=null&&ball.isRemoved())){verify();next();}
    }catch(Exception failure){com.mojang.logging.LogUtils.getLogger().error("C01-R1 native fixture failure "+id,failure);finish(false,failure.toString());}}
    static void prepare()throws Exception{
        check(!dev.hasPermissions(2)&&!guest.hasPermissions(2),"C01-R1 participants must be non-op");check(com.seggellion.britannia_mod.server.auth.ServerAuthRegistry.credentials(dev.server).isEmpty(),"No service credentials in C01-R1 fixture");
        var marker=JsonParser.parseString(Files.readString(level.getServer().getWorldPath(LevelResource.ROOT).resolve("cannon-c01-r1-fixture.json"))).getAsJsonObject();check(marker.get("scope").getAsString().equals("cannon-c01-r1-two-native-clients")&&!marker.get("restart").getAsBoolean(),"Fresh marked C01-R1 fixture required");
        if(marker.has("c08_full_gallery")&&marker.get("c08_full_gallery").getAsBoolean())VIEWS=c08Views();
        level.setDayTime(1000); // Controlled lighting in this explicitly disposable visual fixture only.
        dev.setGameMode(GameType.ADVENTURE);dev.getInventory().clearContent();guest.getInventory().clearContent();guest.setGameMode(GameType.SPECTATOR);guest.teleportTo(40,140,-20);
        fixture=new CannonTestWorld(level,ROOT,Direction.NORTH,dev,true);
        for(int x=-7;x<=7;x++)for(int z=-7;z<=7;z++)level.setBlock(ROOT.offset(x,-1,z),Blocks.STONE.defaultBlockState(),Block.UPDATE_ALL);
        cannon=fixture.install();
        gallery.add(cannon);
        for(int i=1;i<4;i++){var r=ROOT.offset(i*32,0,0);var f=new CannonTestWorld(level,r,FACINGS.get(i),dev,true);for(int x=-7;x<=7;x++)for(int z=-7;z<=7;z++)level.setBlock(r.offset(x,-1,z),Blocks.STONE.defaultBlockState(),Block.UPDATE_ALL);gallery.add(f.install());}
        // Explicit fixture loading is unrelated to production's loaded-only projectile sweep.
        for(int cx=-2;cx<=3;cx++)for(int cz=-5;cz<=2;cz++)level.getChunk(cx,cz);
        for(int x=-16;x<=16;x++)for(int y=-30;y<=30;y++)put(ROOT.offset(x,y,-65),Blocks.STONE.defaultBlockState());
        for(int x=-5;x<=5;x++)for(int z=-5;z<=5;z++)put(ROOT.offset(x,-1,-45+z),Blocks.DIRT.defaultBlockState());
        for(int x=0;x<=2;x++)for(int z=-1;z<=1;z++)for(int y=0;y<=24;y++)put(ROOT.offset(x,y,-45+z),Blocks.OAK_LOG.defaultBlockState());
        for(int x=-4;x<=6;x++)for(int z=-4;z<=4;z++)for(int y=19;y<=26;y++)if(Math.abs(x-1)+Math.abs(z)+Math.abs(y-23)<10&&!(x>=0&&x<=2&&Math.abs(z)<=1&&y<=24))put(ROOT.offset(x,y,-45+z),Blocks.OAK_LEAVES.defaultBlockState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.PERSISTENT,true));
        paid=List.of(CannonLoadingGameTests.keg(level),new ItemStack(ItemRegistry.COTTON.get()),CannonLoadingGameTests.ball("iron"));
    }
    static void put(BlockPos p,net.minecraft.world.level.block.state.BlockState state){check(level.getBlockState(p).isAir(),"Occupied C01-R1 disposable target "+p);level.setBlock(p,state,Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE);targets.put(p,state);}
    static void hands(ServerPlayer p,ItemStack stack){p.closeContainer();p.setItemInHand(InteractionHand.MAIN_HAND,stack);p.setItemInHand(InteractionHand.OFF_HAND,ItemStack.EMPTY);p.getInventory().setChanged();p.inventoryMenu.sendAllDataToRemote();}
    static Vec3 sideTarget(boolean other){return CannonModelSpace.world(ROOT,Direction.NORTH,new Vec3(other?-13.6:13.6,10,-7));}
    static void side(ServerPlayer p,boolean other){p.setGameMode(GameType.ADVENTURE);p.setNoGravity(true);var eye=CannonModelSpace.world(ROOT,Direction.NORTH,new Vec3(other?-60:60,26,-7));p.teleportTo(eye.x,eye.y-p.getEyeHeight(),eye.z);p.lookAt(EntityAnchorArgument.Anchor.EYES,sideTarget(other));p.setOldPosAndRot();com.seggellion.britannia_mod.structure.SurvivalZoneHandler.applyTo(p);}
    static void next()throws Exception{
        if(++id==VIEWS.size()+20){finish(true,"");return;}acks.clear();began=level.getGameTime();executeAt=began+60;ball=null;admitted=0;spawn=null;trajectory=new JsonArray();followGuest=false;
        if(galleryStage()){gallerySetup();publish("RUNNING","");return;}
        int phase=phase();dev.getInventory().clearContent();side(dev,false);hands(dev,phase<3?paid.get(phase).copy():phase==4?new ItemStack(Items.FLINT_AND_STEEL):ItemStack.EMPTY);
        guest.setGameMode(GameType.SPECTATOR);guest.teleportTo(ROOT.getX()+10,ROOT.getY()+7,ROOT.getZ()-4);guest.lookAt(EntityAnchorArgument.Anchor.EYES,Vec3.atCenterOf(ROOT).add(0,1,0));hands(guest,ItemStack.EMPTY);
        if(id==VIEWS.size()+19){side(guest,true);hands(guest,new ItemStack(Items.FLINT_AND_STEEL));}
        publish("RUNNING","");
    }
    static void verify(){int phase=phase();
        if(galleryStage()){var e=gallery.get(VIEWS.get(id).slot());check(e.aim().equals(VIEWS.get(id).aim())&&CannonService.matchesAll(level,e),"Gallery source pose/member changed");var row=new JsonObject();row.addProperty("id",id);row.addProperty("stage",stage());row.addProperty("status","PASS");row.addProperty("facing",e.facing.getName());row.addProperty("yaw",e.aim().yaw());row.addProperty("pitch",e.aim().pitch());row.add("muzzle",xyz(CannonModelSpace.muzzle(e.root,e.facing,e.aim().yaw(),e.aim().pitch())));results.add(row);System.out.println("CANNON_C01_R1_MULTI PASS "+stage());return;}
        if(phase<3){check(cannon.contents().stage().ordinal()==phase+1&&cannon.contents().charges()==4,"Native ordered loading lost stage/charges");for(int i=0;i<=phase;i++)check(ItemStack.matches(paid.get(i),cannon.contents().reserved().get(i)),"Native exact paid stack changed");check(dev.getMainHandItem().isEmpty(),"Native input not moved to escrow");}
        if(phase==3)check(cannon.aim().equals(GOALS[shot()])&&cannon.contents().stage()==CannonLoad.Stage.LOADED,"Native aim did not match loaded server pose");
        var row=new JsonObject();row.addProperty("id",id);row.addProperty("stage",stage());row.addProperty("status","PASS");
        if(phase==4){
            check(admitted==1&&ball!=null&&ball.committed()&&ball.isRemoved()&&cannon.contents().isEmpty()&&dev.getMainHandItem().getDamageValue()==1,"Native duplicated or uncommitted shot");
            var expected=PowderKegItem.afterOneCharge(paid.getFirst(),level.registryAccess()).orElseThrow();check(BakingInventoryPlan.snapshot(dev).stream().filter(x->ItemStack.matches(expected,x)).count()==1,"Native remainder not exact/once");
            var expectedKind=shot()==1?CannonFlightTrace.Kind.TREE:CannonFlightTrace.Kind.BLOCK;check(ball.resolution()!=null&&ball.resolution().kind()==expectedKind,"Wrong native impact: "+ball.resolution());
            for(var t:targets.entrySet())check(level.getBlockState(t.getKey()).equals(t.getValue()),"C01-R1 projectile changed tree/terrain");
            var goal=GOALS[shot()];check(new Vec3(spawn.getAsJsonArray("center").get(0).getAsDouble(),spawn.getAsJsonArray("center").get(1).getAsDouble(),spawn.getAsJsonArray("center").get(2).getAsDouble()).distanceTo(CannonModelSpace.muzzle(ROOT,Direction.NORTH,goal.yaw(),goal.pitch()))<1e-9,"Native spawn offset from muzzle");
            if(id==VIEWS.size()+19)check(guest.getMainHandItem().getDamageValue()==0,"Unauthorized racing guest lost durability");
            row.add("spawn",spawn);row.add("trajectory",trajectory);row.addProperty("impact",ball.resolution().kind().name());row.add("impact_center",xyz(ball.center()));row.addProperty("flight_ticks",ball.flightTicks());row.addProperty("travelled",ball.travelled());
        }
        results.add(row);System.out.println("CANNON_C01_R1_MULTI PASS "+stage());
    }
    static String stage(){return id<0||id>=VIEWS.size()+20?"finished":galleryStage()?VIEWS.get(id).label():new String[]{"powder","cotton","ball","aim","fire"}[phase()]+"-"+LABELS[shot()];}
    static JsonArray xyz(Vec3 v){var a=new JsonArray();a.add(v.x);a.add(v.y);a.add(v.z);return a;}
    static JsonObject actor(ServerPlayer p,boolean observer){var a=new JsonObject();a.add("position",xyz(p.position()));a.add("target",xyz(galleryStage()?galleryTarget():observer?Vec3.atCenterOf(ROOT).add(0,1,0):sideTarget(p==guest)));a.addProperty("action",galleryStage()?"gallery":observer?"observe":phase()==3?"aim":phase()==4?"fire":"block");a.addProperty("main",net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(p.getMainHandItem().getItem()).toString());return a;}
    static void publish(String status,String reason)throws Exception{
        var s=new JsonObject();s.addProperty("gallery_count",VIEWS.size());s.addProperty("total_stages",VIEWS.size()+20);s.addProperty("status",status);s.addProperty("reason",reason);s.addProperty("id",id);s.addProperty("stage",stage());s.addProperty("executeAt",executeAt);s.add("results",results);if(id>=0&&id<VIEWS.size()+20){var aim=galleryStage()?VIEWS.get(id).aim():GOALS[shot()];s.addProperty("goal_yaw",aim.yaw());s.addProperty("goal_pitch",aim.pitch());}if(galleryStage()){s.add("root",xyz(Vec3.atLowerCornerOf(galleryRoot())));s.addProperty("facing",gallery.get(VIEWS.get(id).slot()).facing.getName());}
        if(cannon!=null)s.addProperty("installation",cannon.id.toString());if(spawn!=null)s.add("spawn",spawn);var players=new JsonObject();if(dev!=null)players.add(dev.getUUID().toString(),actor(dev,false));if(guest!=null)players.add(guest.getUUID().toString(),actor(guest,id!=VIEWS.size()+19));s.add("players",players);
        var temp=path.resolveSibling("cannon-c01-r1-state.next");String payload=new GsonBuilder().setPrettyPrinting().create().toJson(s)+"\n";Files.writeString(temp,payload);
        try{Files.move(temp,path,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);}
        catch(java.nio.file.AccessDeniedException busyReader){Files.writeString(path,payload);}
    }
    static void finish(boolean pass,String reason){
        done=true;try{if(level!=null){publish(pass?"PASS":"FAILED",reason);if(pass){
            var marker=level.getServer().getWorldPath(LevelResource.ROOT).resolve("cannon-c01-r1-fixture.json");var j=JsonParser.parseString(Files.readString(marker)).getAsJsonObject();j.addProperty("restart",true);j.addProperty("installation",cannon.id.toString());j.addProperty("house",cannon.house.toString());j.addProperty("paid_deed",cannon.paidDeed().save(level.registryAccess()).toString());
            var poses=new JsonArray();for(var e:gallery){var row=new JsonObject();row.addProperty("id",e.id.toString());row.addProperty("yaw",e.aim().yaw());row.addProperty("pitch",e.aim().pitch());poses.add(row);}j.add("gallery",poses);
            Files.writeString(marker,new GsonBuilder().setPrettyPrinting().create().toJson(j));}level.getServer().saveEverything(false,true,true);}}
        catch(Exception failure){com.mojang.logging.LogUtils.getLogger().error("C01-R1 native result write failed",failure);}System.out.println("CANNON_C01_R1_MULTI "+(pass?"PASS":"FAILED")+" "+reason);
    }
}
