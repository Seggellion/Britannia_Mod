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
public final class CannonTreeMultiplayerFixture {
    public static final BlockPos ROOT=new BlockPos(15,120,15);
    static final CannonAim[] GOALS={new CannonAim(0,4),new CannonAim(0,4),new CannonAim(0,4),new CannonAim(0,4)};
    static final String[] LABELS={"generated-oak","unknown-wood","protected-oak","full-pack-oak"};
    static final Set<UUID> hello=new HashSet<>(),acks=new HashSet<>();
    static final JsonArray results=new JsonArray();
    static com.seggellion.britannia_mod.cannon.tree.CannonTree tree;
    static com.seggellion.britannia_mod.structure.StructureRecord treeHouse;
    static final BlockPos TREE=ROOT.offset(1,0,-24);
    static ServerPlayer dev,guest;static ServerLevel level;static CannonStructures.Installation cannon;static CannonTestWorld fixture;
    static CannonballProjectile ball;static List<ItemStack> paid;static JsonArray trajectory;static JsonObject spawn;
    static int id=-1,admitted;static long began,executeAt;static boolean done,followGuest;static Path path;
    static void check(boolean v,String reason){if(!v)throw new IllegalStateException(reason);}
    static boolean allowed(ServerPlayer p){return Boolean.getBoolean("britannia.cannonTreePreview")&&BakingMultiplayerFixture.allowed(p)&&Files.isRegularFile(p.server.getWorldPath(LevelResource.ROOT).resolve("cannon-c06-fixture.json"));}
    @SubscribeEvent public static void register(RegisterCommandsEvent e){e.getDispatcher().register(Commands.literal("cannontreemulti")
        .then(Commands.literal("hello").executes(c->{var p=c.getSource().getPlayerOrException();check(allowed(p),"Marked C06 native participant required");hello.add(p.getUUID());return 1;}))
        .then(Commands.literal("ack").then(Commands.argument("id",IntegerArgumentType.integer(0)).executes(c->{var p=c.getSource().getPlayerOrException();check(allowed(p),"Marked participant required");if(IntegerArgumentType.getInteger(c,"id")==id)acks.add(p.getUUID());return 1;})))
        .then(Commands.literal("camera").then(Commands.argument("id",IntegerArgumentType.integer(0)).executes(c->{var p=c.getSource().getPlayerOrException();check(allowed(p)&&p==guest&&id%5==4&&IntegerArgumentType.getInteger(c,"id")==id,"C06 observer camera only");p.setGameMode(GameType.SPECTATOR);return 1;})))
        .then(Commands.literal("follow").then(Commands.argument("id",IntegerArgumentType.integer(0)).executes(c->{var p=c.getSource().getPlayerOrException();check(allowed(p)&&p==guest&&p.isSpectator()&&id%5==4&&IntegerArgumentType.getInteger(c,"id")==id,"C06 observer follow camera only");followGuest=true;return 1;})))
        .then(Commands.literal("impact").then(Commands.argument("id",IntegerArgumentType.integer(0)).executes(c->{var p=c.getSource().getPlayerOrException();check(allowed(p)&&p==guest&&p.isSpectator()&&id%5==4&&IntegerArgumentType.getInteger(c,"id")==id&&ball!=null&&ball.isRemoved(),"C06 resolved-impact camera only");followGuest=false;var eye=Vec3.atCenterOf(TREE).add(9,6,9);p.teleportTo(eye.x,eye.y-p.getEyeHeight(),eye.z);p.lookAt(EntityAnchorArgument.Anchor.EYES,Vec3.atCenterOf(TREE).add(0,2,0));p.setOldPosAndRot();return 1;}))));}
    @SubscribeEvent public static void joined(EntityJoinLevelEvent e){if(level==null||done||e.getLevel()!=level||!(e.getEntity() instanceof CannonballProjectile b)||b.getOwner()!=dev)return;
        check(id%5==4,"Projectile appeared outside native firing stage");admitted++;ball=b;spawn=new JsonObject();spawn.addProperty("uuid",b.getUUID().toString());spawn.add("center",xyz(b.center()));spawn.add("velocity",xyz(b.getDeltaMovement()));spawn.addProperty("yaw",cannon.aim().yaw());spawn.addProperty("pitch",cannon.aim().pitch());
        try{publish("RUNNING","");}catch(Exception failure){throw new IllegalStateException(failure);}}
    @SubscribeEvent public static void tick(ServerTickEvent.Post event){if(done||!Boolean.getBoolean("britannia.cannonTreePreview"))return;try{
        if(level==null&&event.getServer().isDedicatedServer()&&Boolean.getBoolean("britannia.applianceDedicatedQualification")&&"127.0.0.1".equals(event.getServer().getLocalIp())){
            var marker=event.getServer().getWorldPath(LevelResource.ROOT).resolve("cannon-c06-fixture.json");
            if(Files.isRegularFile(marker)){
                var m=JsonParser.parseString(Files.readString(marker)).getAsJsonObject();
                if(m.get("restart").getAsBoolean()){
                    check(m.get("scope").getAsString().equals("cannon-c06-two-native-clients"),"Marked C06 restart only");var l=event.getServer().overworld();
                    var e=CannonStructures.get(l).byId(UUID.fromString(m.get("installation").getAsString()));
                    var originalDeed=ItemStack.parse(l.registryAccess(),net.minecraft.nbt.TagParser.parseTag(m.get("paid_deed").getAsString())).orElseThrow();
                    check(e!=null&&e.contents().isEmpty()&&e.aim().equals(GOALS[3])&&ItemStack.matches(e.paidDeed(),originalDeed),"Restart recreated consumed inputs or changed pose/deed");
                    for(var p:CannonStructures.claimCells(e))l.getChunk(p);check(CannonService.matchesAll(l,e)&&CannonService.supportValid(l,e),"Restart lost cannon identities/supports");
                    var savedTree=com.seggellion.britannia_mod.cannon.tree.CannonTree.load(net.minecraft.nbt.TagParser.parseTag(m.get("standing_tree").getAsString()));for(var cp:com.seggellion.britannia_mod.cannon.tree.CannonTreeProvenance.chunks(savedTree))l.getChunk(cp.x,cp.z);check(com.seggellion.britannia_mod.cannon.tree.CannonTreeProvenance.intact(l,savedTree),"Restart lost standing full-pack tree proof");
                    var receipt=new JsonObject();receipt.addProperty("standing_tree_members",savedTree.members().size());receipt.addProperty("status","PASS");receipt.addProperty("installation",e.id.toString());receipt.addProperty("load",e.contents().stage().name());receipt.addProperty("yaw",e.aim().yaw());receipt.addProperty("pitch",e.aim().pitch());receipt.addProperty("epoch",e.epoch());receipt.addProperty("paid_deed_unchanged",true);receipt.addProperty("scope","Normal dedicated JVM restart; no external house-service persistence claim");
                    Files.writeString(marker.resolveSibling("cannon-c06-reload.json"),new GsonBuilder().setPrettyPrinting().create().toJson(receipt)+"\n");done=true;System.out.println("CANNON_C06_RELOAD PASS");event.getServer().halt(false);return;
                }
            }
        }
        if(level==null){dev=event.getServer().getPlayerList().getPlayerByName("Dev");guest=event.getServer().getPlayerList().getPlayerByName("ApplianceGuest");if(dev==null||guest==null||!hello.contains(dev.getUUID())||!hello.contains(guest.getUUID())||!allowed(dev)||!allowed(guest))return;
            level=dev.serverLevel();path=event.getServer().getWorldPath(LevelResource.ROOT).resolve("cannon-c06-state.json");prepare();next();return;}
        check(dev.connection.isAcceptingMessages()&&guest.connection.isAcceptingMessages(),"C06 native participant disconnected");check(level.getGameTime()-began<1500,"C06 native stage timeout "+id);
        if(id%5==4&&ball!=null&&!ball.isRemoved()){var sample=new JsonObject();sample.addProperty("tick",ball.flightTicks());sample.add("center",xyz(ball.center()));sample.add("velocity",xyz(ball.getDeltaMovement()));trajectory.add(sample);}
        if(id%5==4&&ball!=null&&followGuest&&!ball.isRemoved()){var eye=ball.center().add(1.6,.8,1.6);guest.teleportTo(eye.x,eye.y-guest.getEyeHeight(),eye.z);guest.lookAt(EntityAnchorArgument.Anchor.EYES,ball.center());guest.setOldPosAndRot();}
        if(id%5==4&&ball!=null&&ball.isRemoved()&&spawn!=null&&!spawn.has("impact_center")){spawn.add("impact_center",xyz(ball.center()));spawn.addProperty("impact",ball.resolution().kind().name());publish("RUNNING","");}
        if(acks.size()==2&&level.getGameTime()>=executeAt+20&&(id%5!=4||ball!=null&&ball.isRemoved())){verify();next();}
    }catch(Exception failure){com.mojang.logging.LogUtils.getLogger().error("C06 native fixture failure "+id,failure);finish(false,failure.toString());}}
    static void prepare()throws Exception{
        check(!dev.hasPermissions(2)&&!guest.hasPermissions(2),"C06 participants must be non-op");check(com.seggellion.britannia_mod.server.auth.ServerAuthRegistry.credentials(dev.server).isEmpty(),"No service credentials in C06 fixture");
        var marker=JsonParser.parseString(Files.readString(level.getServer().getWorldPath(LevelResource.ROOT).resolve("cannon-c06-fixture.json"))).getAsJsonObject();check(marker.get("scope").getAsString().equals("cannon-c06-two-native-clients")&&!marker.get("restart").getAsBoolean(),"Fresh marked C06 fixture required");
        dev.setGameMode(GameType.ADVENTURE);dev.getInventory().clearContent();guest.getInventory().clearContent();guest.setGameMode(GameType.SPECTATOR);guest.teleportTo(40,140,-20);
        fixture=new CannonTestWorld(level,ROOT,Direction.NORTH,dev,true);
        for(int x=-7;x<=7;x++)for(int z=-7;z<=7;z++)level.setBlock(ROOT.offset(x,-1,z),Blocks.STONE.defaultBlockState(),Block.UPDATE_ALL);
        cannon=fixture.install();
        // Explicit fixture loading is unrelated to production's loaded-only projectile sweep.
        for(int cx=-2;cx<=3;cx++)for(int cz=-5;cz<=2;cz++)level.getChunk(cx,cz);
        paid=List.of(CannonLoadingGameTests.keg(level),new ItemStack(ItemRegistry.COTTON.get()),CannonLoadingGameTests.ball("iron"));
    }
    static void prepareTree(){
        if(treeHouse!=null){com.seggellion.britannia_mod.structure.StructureRegionManager.unregisterStructure(treeHouse);treeHouse=null;}
        if(tree!=null){com.seggellion.britannia_mod.cannon.tree.CannonTreeProvenance.forget(level,tree);for(var p:tree.members().keySet())level.setBlock(p,Blocks.AIR.defaultBlockState(),50);}
        level.setBlock(TREE.below(),Blocks.DIRT.defaultBlockState(),50);
        var feature=level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.CONFIGURED_FEATURE).getHolderOrThrow(net.minecraft.data.worldgen.features.TreeFeatures.OAK).value();
        check(feature.place(level,level.getChunkSource().getGenerator(),net.minecraft.util.RandomSource.create(624),TREE),"Native vanilla oak failed");
        tree=com.seggellion.britannia_mod.cannon.tree.CannonTreeProvenance.at(level,TREE);check(tree!=null,"Native generated oak missing provenance");
        if(id==5)com.seggellion.britannia_mod.cannon.tree.CannonTreeProvenance.forget(level,tree);
        if(id==10)treeHouse=CannonTestWorld.registerHouse(level,guest.getUUID(),UUID.randomUUID(),TREE);
    }
    static void hands(ServerPlayer p,ItemStack stack){p.closeContainer();p.setItemInHand(InteractionHand.MAIN_HAND,stack);p.setItemInHand(InteractionHand.OFF_HAND,ItemStack.EMPTY);p.getInventory().setChanged();p.inventoryMenu.sendAllDataToRemote();}
    static Vec3 sideTarget(boolean other){return CannonModelSpace.world(ROOT,Direction.NORTH,new Vec3(other?-13.6:13.6,10,-7));}
    static void side(ServerPlayer p,boolean other){p.setGameMode(GameType.ADVENTURE);p.setNoGravity(true);var eye=CannonModelSpace.world(ROOT,Direction.NORTH,new Vec3(other?-60:60,26,-7));p.teleportTo(eye.x,eye.y-p.getEyeHeight(),eye.z);p.lookAt(EntityAnchorArgument.Anchor.EYES,sideTarget(other));p.setOldPosAndRot();com.seggellion.britannia_mod.structure.SurvivalZoneHandler.applyTo(p);}
    static void next()throws Exception{
        if(++id==20){finish(true,"");return;}acks.clear();began=level.getGameTime();executeAt=began+60;ball=null;admitted=0;spawn=null;trajectory=new JsonArray();followGuest=false;
        int phase=id%5;if(phase==0)prepareTree();dev.getInventory().clearContent();side(dev,false);hands(dev,phase<3?paid.get(phase).copy():phase==4?new ItemStack(Items.FLINT_AND_STEEL):ItemStack.EMPTY);
        guest.setGameMode(GameType.SPECTATOR);guest.teleportTo(ROOT.getX()+10,ROOT.getY()+7,ROOT.getZ()-4);guest.lookAt(EntityAnchorArgument.Anchor.EYES,Vec3.atCenterOf(ROOT).add(0,1,0));hands(guest,ItemStack.EMPTY);
        if(phase==3){var eye=Vec3.atCenterOf(TREE).add(9,6,9);guest.teleportTo(eye.x,eye.y-guest.getEyeHeight(),eye.z);guest.lookAt(EntityAnchorArgument.Anchor.EYES,Vec3.atCenterOf(TREE).add(0,2,0));guest.setOldPosAndRot();}
        if(id==19){side(guest,true);hands(guest,new ItemStack(Items.FLINT_AND_STEEL));}
        if(id==19){for(int i=0;i<36;i++)if(i!=dev.getInventory().selected)dev.getInventory().setItem(i,i==9?ItemStack.EMPTY:new ItemStack(Items.STONE,64));dev.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(Items.STONE,64));dev.inventoryMenu.sendAllDataToRemote();}
        publish("RUNNING","");
    }
    static void verify(){int phase=id%5;
        if(phase<3){check(cannon.contents().stage().ordinal()==phase+1&&cannon.contents().charges()==4,"Native ordered loading lost stage/charges");for(int i=0;i<=phase;i++)check(ItemStack.matches(paid.get(i),cannon.contents().reserved().get(i)),"Native exact paid stack changed");check(dev.getMainHandItem().isEmpty(),"Native input not moved to escrow");}
        if(phase==3)check(cannon.aim().equals(GOALS[id/5])&&cannon.contents().stage()==CannonLoad.Stage.LOADED,"Native aim did not match loaded server pose");
        var row=new JsonObject();row.addProperty("id",id);row.addProperty("stage",stage());row.addProperty("status","PASS");
        if(phase==4){
            check(admitted==1&&ball!=null&&ball.committed()&&ball.isRemoved()&&cannon.contents().isEmpty()&&dev.getMainHandItem().getDamageValue()==1,"Native duplicated or uncommitted shot");
            var expected=PowderKegItem.afterOneCharge(paid.getFirst(),level.registryAccess()).orElseThrow();check(BakingInventoryPlan.snapshot(dev).stream().filter(x->ItemStack.matches(expected,x)).count()==1,"Native remainder not exact/once");
            var expectedTree=switch(id/5){case 0->com.seggellion.britannia_mod.cannon.tree.CannonTreeImpact.Result.CONVERTED;case 1->com.seggellion.britannia_mod.cannon.tree.CannonTreeImpact.Result.UNKNOWN;case 2->com.seggellion.britannia_mod.cannon.tree.CannonTreeImpact.Result.PROTECTED;default->com.seggellion.britannia_mod.cannon.tree.CannonTreeImpact.Result.NO_ROOM;};
            check(ball.resolution()!=null&&ball.resolution().kind()==CannonFlightTrace.Kind.TREE&&ball.treeResult()==expectedTree,"Wrong native tree impact: "+ball.treeResult());
            int yield=BakingInventoryPlan.snapshot(dev).stream().filter(x->x.is(com.seggellion.britannia_mod.appliance.ApplianceRegistry.TINDER.get())).mapToInt(ItemStack::getCount).sum();
            check(yield==(id==4?tree.yield():0),"Wrong complete native kindling delivery");
            for(var t:tree.members().entrySet())check(id==4?level.getBlockState(t.getKey()).isAir():com.seggellion.britannia_mod.cannon.tree.CannonTree.same(t.getValue(),level.getBlockState(t.getKey())),"Partial native tree mutation");
            check(level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,new AABB(TREE).inflate(12)).isEmpty(),"Native vanilla drops escaped");
            row.addProperty("tree_result",ball.treeResult().name());row.addProperty("wood",tree.woodCount());row.addProperty("leaves",tree.leafCount());row.addProperty("expected_kindling",id==4?tree.yield():0);row.addProperty("delivered_kindling",yield);row.addProperty("shooter_health",dev.getHealth());row.addProperty("observer_health",guest.getHealth());
            var goal=GOALS[id/5];check(new Vec3(spawn.getAsJsonArray("center").get(0).getAsDouble(),spawn.getAsJsonArray("center").get(1).getAsDouble(),spawn.getAsJsonArray("center").get(2).getAsDouble()).distanceTo(CannonModelSpace.muzzle(ROOT,Direction.NORTH,goal.yaw(),goal.pitch()))<1e-9,"Native spawn offset from muzzle");
            if(id==19)check(guest.getMainHandItem().getDamageValue()==0,"Unauthorized racing guest lost durability");
            row.add("spawn",spawn);row.add("trajectory",trajectory);row.addProperty("impact",ball.resolution().kind().name());row.add("impact_center",xyz(ball.center()));row.addProperty("flight_ticks",ball.flightTicks());row.addProperty("travelled",ball.travelled());
            if(id==4){var fuel=new com.seggellion.britannia_mod.appliance.ApplianceFuel();check(fuel.addTinder(),"Existing kindling fuel refused");row.addProperty("existing_fuel_ticks",fuel.remainingActiveTicks());}
        }
        results.add(row);System.out.println("CANNON_C06_MULTI PASS "+stage());
    }
    static String stage(){return id<0||id>=20?"finished":new String[]{"powder","cotton","ball","aim","fire"}[id%5]+"-"+LABELS[id/5];}
    static JsonArray xyz(Vec3 v){var a=new JsonArray();a.add(v.x);a.add(v.y);a.add(v.z);return a;}
    static JsonObject actor(ServerPlayer p,boolean observer){var a=new JsonObject();a.add("position",xyz(p.position()));a.add("target",xyz(observer?Vec3.atCenterOf(TREE).add(0,2,0):sideTarget(p==guest)));a.addProperty("action",observer?"observe":id%5==3?"aim":id%5==4?"fire":"block");a.addProperty("main",net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(p.getMainHandItem().getItem()).toString());return a;}
    static void publish(String status,String reason)throws Exception{
        var s=new JsonObject();s.addProperty("status",status);s.addProperty("reason",reason);s.addProperty("id",id);s.addProperty("stage",stage());s.addProperty("executeAt",executeAt);s.add("results",results);if(id>=0&&id<20){s.addProperty("goal_yaw",GOALS[id/5].yaw());s.addProperty("goal_pitch",GOALS[id/5].pitch());}
        if(cannon!=null)s.addProperty("installation",cannon.id.toString());if(spawn!=null)s.add("spawn",spawn);var players=new JsonObject();if(dev!=null)players.add(dev.getUUID().toString(),actor(dev,false));if(guest!=null)players.add(guest.getUUID().toString(),actor(guest,id!=19));s.add("players",players);
        var temp=path.resolveSibling("cannon-c06-state.next");String payload=new GsonBuilder().setPrettyPrinting().create().toJson(s)+"\n";Files.writeString(temp,payload);
        try{Files.move(temp,path,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);}
        catch(java.nio.file.AccessDeniedException busyReader){Files.writeString(path,payload);}
    }
    static void finish(boolean pass,String reason){done=true;try{if(level!=null){publish(pass?"PASS":"FAILED",reason);if(pass){var marker=level.getServer().getWorldPath(LevelResource.ROOT).resolve("cannon-c06-fixture.json");var j=JsonParser.parseString(Files.readString(marker)).getAsJsonObject();j.addProperty("restart",true);j.addProperty("installation",cannon.id.toString());j.addProperty("house",cannon.house.toString());j.addProperty("paid_deed",cannon.paidDeed().save(level.registryAccess()).toString());j.addProperty("standing_tree",tree.save().toString());Files.writeString(marker,new GsonBuilder().setPrettyPrinting().create().toJson(j));}level.getServer().saveEverything(false,true,true);}}catch(Exception failure){com.mojang.logging.LogUtils.getLogger().error("C06 native result write failed",failure);}System.out.println("CANNON_C06_MULTI "+(pass?"PASS":"FAILED")+" "+reason);}
}
