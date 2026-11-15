package com.seggellion.britannia_mod.gametest;

import com.google.gson.*;
import com.seggellion.britannia_mod.cannon.*;
import com.seggellion.britannia_mod.cannon.client.CannonScreen;
import com.seggellion.britannia_mod.client.screen.GrabbyDestructionScreen;
import com.seggellion.britannia_mod.grabbyhands.destruction.GrabbyDestructionSessions;
import com.seggellion.britannia_mod.registry.ItemRegistry;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import net.minecraft.client.*;
import net.minecraft.client.gui.components.Button;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.*;
import net.minecraft.nbt.TagParser;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.*;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLLoader;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import software.bernie.geckolib.event.GeoRenderEvent;
import static com.seggellion.britannia_mod.gametest.CannonTestWorld.check;

/** Marked, unpublished native wire/menu/collision/pose QA. Never included in distributable jars. */
@EventBusSubscriber(modid="britannia_mod",value=Dist.CLIENT)
public final class CannonLoadingNativeDriver {
    private static final List<Direction> F=List.of(Direction.NORTH,Direction.EAST,Direction.SOUTH,Direction.WEST);
    private static final List<CannonAim> POSES=List.of(new CannonAim(-8,30),new CannonAim(8,30),new CannonAim(-8,15),new CannonAim(8,0));
    private static final List<CannonTestWorld> FIXTURES=new ArrayList<>();
    private static final JsonArray FRAMES=new JsonArray();
    private static final org.slf4j.Logger LOG=com.mojang.logging.LogUtils.getLogger();
    private static boolean started,finished,reload,capturing,advance,cameraSet;
    private static int ready,stage,age,cameraAge;
    private static Path report,markerPath;
    private static JsonObject marker,drawn=new JsonObject();
    private static List<ItemStack> inputs;
    private static ItemStack paidDeed;
    private static Vec3 eye,target;
    static BlockPos root(int i){return new BlockPos(15+32*i,120,15);}
    static ServerPlayer player(Minecraft mc){return mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());}
    static CannonStructures.Installation entry(Minecraft mc,int i){return CannonStructures.get(player(mc).serverLevel()).at(root(i));}
    static <T>T server(Minecraft mc,Supplier<T> f){var v=new AtomicReference<T>();mc.getSingleplayerServer().executeBlocking(()->v.set(f.get()));return v.get();}
    static void inventory(Minecraft mc,ItemStack stack){server(mc,()->{var p=player(mc);p.closeContainer();p.setItemInHand(InteractionHand.MAIN_HAND,stack);p.getInventory().setChanged();p.inventoryMenu.sendAllDataToRemote();return true;});}
    static void next(Minecraft mc){stage++;setup(mc);}
    @SubscribeEvent public static void tick(ClientTickEvent.Post ignored){
        if(FMLLoader.isProduction()||!Boolean.getBoolean("britannia.cannonLoadingPreview")||finished)return;
        var mc=Minecraft.getInstance();if(mc.player==null||mc.level==null||mc.getSingleplayerServer()==null)return;
        try{
            if(!started){
                if(mc.screen!=null||++ready<60)return;check(mc.isLocalServer()&&!mc.getSingleplayerServer().isPublished(),"Unpublished fixture required");
                markerPath=mc.getSingleplayerServer().getWorldPath(LevelResource.ROOT).resolve("cannon-c04-fixture.json");marker=JsonParser.parseString(Files.readString(markerPath)).getAsJsonObject();
                check(marker.get("scope").getAsString().equals("cannon-c04-loading-aiming")&&mc.getSingleplayerServer().getWorldData().getLevelName().equals("Appliance Cannon C04"),"Marked C04 world required");reload=marker.get("reload").getAsBoolean();
                report=mc.gameDirectory.toPath().resolve(reload?"cannon-c04-reload.json":"cannon-c04-native.json");check(!Files.exists(report),"Preserve previous reports");started=true;mc.options.pauseOnLostFocus=false;mc.options.fov().set(60);
                Files.createDirectories(mc.gameDirectory.toPath().resolve("screenshots/cannon-c04"));server(mc,()->{prepare(mc);return true;});setup(mc);save("RUNNING","");return;
            }
            if(capturing)return;
            if(advance){advance=false;
                if(!reload&&stage==5)mc.screen.onClose();
                if(!reload&&stage==6||reload&&stage==1)((Button)mc.screen.children().getFirst()).onPress();
                next(mc);return;
            }
            check(++age<1800,"C04 native stage timed out: "+stage);
            if(!cameraSet){mc.player.lookAt(EntityAnchorArgument.Anchor.EYES,target);mc.player.setOldPosAndRot();}
            if(reload){
                if(stage==0){cameraTick(mc,0);if(cameraAge>=100&&cameraReady(mc)&&drawn.size()>0)capture(mc,"restart-loaded-aim");return;}
                if(stage==1){if(age==100)mc.getConnection().sendCommand("cannon recover "+server(mc,()->entry(mc,0).id.toString()));if(age<140)return;check(mc.screen instanceof GrabbyDestructionScreen,"Protected loaded recovery prompt missing");capture(mc,"recover-paid-load");return;}
                if(stage==2&&age>=100){server(mc,()->{var p=player(mc);check(entry(mc,0)==null,"Claim survived successful recovery");for(var s:inputs)check(count(p,s)==1,"Recovery did not return exact input once");check(count(p,paidDeed)==1,"Paid deed not returned");check(p.serverLevel().getBlockState(root(0).east()).is(Blocks.GOLD_BLOCK),"Foreign replacement removed");return true;});finish(mc,true,"");}return;
            }
            if(stage==0||stage==4){
                if(age==100)click(mc);
                if(age<120)return;check(mc.screen instanceof CannonScreen&&mc.player.containerMenu instanceof CannonMenu,"Real cannon menu did not open");
                if(stage==4&&age>=120&&age<136&&age%2==0)((Button)mc.screen.children().get(age<126?0:2)).onPress();
                if(age<180)return;
                if(stage==4)server(mc,()->{check(entry(mc,0).aim().equals(new CannonAim(3,5))&&entry(mc,0).contents().stage()==CannonLoad.Stage.LOADED,"Native menu aim or load view did not match server");return true;});
                capture(mc,stage==0?"empty-controls":"loaded-aim-controls");return;
            }
            if(stage>=1&&stage<=3||stage>=7&&stage<=9){
                int slot=stage<=3?stage-1:stage-7;
                if(stage==7&&age==30){server(mc,()->{check(entry(mc,0).contents().isEmpty(),"Affirmative unload did not clear cannon");for(var s:inputs)check(count(player(mc),s)==1,"Unload did not return exact inputs once");return true;});selectReturned(mc,inputs.getFirst());}
                if(age==100)click(mc);if(age<130)return;
                server(mc,()->{var e=entry(mc,0);check(e.contents().stage().ordinal()==slot+1&&e.contents().charges()==4,"Native ingredient insertion failed or spent a charge");for(int i=0;i<=slot;i++)check(ItemStack.matches(inputs.get(i),e.contents().reserved().get(i)),"Native load changed exact input");check(player(mc).getMainHandItem().isEmpty(),"Paid input not moved to cannon");return true;});next(mc);return;
            }
            if(stage==5||stage==6){
                if(stage==6&&age==30)server(mc,()->{check(entry(mc,0).contents().stage()==CannonLoad.Stage.LOADED&&GrabbyDestructionSessions.pending(player(mc).getUUID()).isEmpty(),"Unload cancellation changed paid load or retained token");return true;});
                if(age==100)click(mc);if(age==110)mc.options.keyShift.setDown(false);if(age<140)return;check(mc.screen instanceof GrabbyDestructionScreen,"Native unload confirmation missing");capture(mc,stage==5?"cancel-unload":"confirm-unload");return;
            }
            if(stage>=10&&stage<=13){
                int slot=stage-10;
                if(!cameraSet){
                    if(age==100)click(mc);if(age<120)return;check(mc.screen instanceof CannonScreen&&mc.player.containerMenu instanceof CannonMenu,"Pose menu missing");
                    var menu=(CannonMenu)mc.player.containerMenu;var goal=POSES.get(slot);
                    if(age%2==0&&(menu.yaw()!=goal.yaw()||menu.pitch()!=goal.pitch())){
                        int button=menu.yaw()!=goal.yaw()?(menu.yaw()<goal.yaw()?0:1):(menu.pitch()<goal.pitch()?2:3);((Button)mc.screen.children().get(button)).onPress();return;
                    }
                    if(menu.yaw()!=goal.yaw()||menu.pitch()!=goal.pitch())return;
                    if(!server(mc,()->entry(mc,slot).aim().equals(goal)))return;mc.screen.onClose();camera(mc,slot);
                }
                cameraTick(mc,slot);if(cameraAge<100||!cameraReady(mc)||drawn.size()==0)return;
                checkDrawn(slot,POSES.get(slot));capture(mc,"aim-"+F.get(slot).getName());return;
            }
            if(stage==14){if(age==100)click(mc);if(age<110)return;server(mc,()->{checkLoaded(mc);check(player(mc).getMainHandItem().is(Items.FLINT_AND_STEEL)&&player(mc).getMainHandItem().getDamageValue()==0,"Readiness intent spent flint durability");return true;});capture(mc,"ready-without-shot");return;}
            if(stage==15){if(age<60)return;server(mc,()->{checkLoaded(mc);return true;});writeMarker(mc);finish(mc,true,"");}
        }catch(Throwable e){LOG.error("CANNON_C04_NATIVE failure",e);finish(mc,false,e.toString());}
    }
    static int count(ServerPlayer p,ItemStack exact){return com.seggellion.britannia_mod.baking.BakingInventoryPlan.snapshot(p).stream().filter(s->ItemStack.isSameItemSameComponents(s,exact)).mapToInt(ItemStack::getCount).sum();}
    static void checkLoaded(Minecraft mc){var e=entry(mc,0);check(e.contents().stage()==CannonLoad.Stage.LOADED&&e.contents().charges()==4,"Reserved load changed");for(int i=0;i<3;i++)check(ItemStack.matches(inputs.get(i),e.contents().reserved().get(i)),"Reserved components changed");}
    static void prepare(Minecraft mc){
        var p=player(mc);var l=p.serverLevel();check(com.seggellion.britannia_mod.server.auth.ServerAuthRegistry.credentials(mc.getSingleplayerServer()).isEmpty(),"No external credentials allowed");check(!com.seggellion.britannia_mod.appliance.ApplianceAuthorization.isAdmin(p),"Normal owner must not be operator");
        p.getInventory().selected=0;l.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false,mc.getSingleplayerServer());l.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false,mc.getSingleplayerServer());l.setDayTime(6000);
        if(!reload){p.getInventory().clearContent();p.setGameMode(GameType.ADVENTURE);
            for(int i=0;i<4;i++){var f=new CannonTestWorld(l,root(i),F.get(i),p,true);FIXTURES.add(f);for(int x=-6;x<=7;x++)for(int z=-6;z<=7;z++)l.setBlock(root(i).offset(x,-1,z),Blocks.SMOOTH_STONE.defaultBlockState(),3);f.install();}
            inputs=List.of(CannonLoadingGameTests.keg(l),new ItemStack(ItemRegistry.COTTON.get()),CannonLoadingGameTests.ball("iron"));
            paidDeed=entry(mc,0).paidDeed();
        }else{
            for(var raw:marker.getAsJsonArray("installations")){var row=raw.getAsJsonObject();int i=row.get("slot").getAsInt();for(int x=-1;x<=1;x++)for(int z=-1;z<=1;z++)l.getChunk((root(i).getX()>>4)+x,(root(i).getZ()>>4)+z);
                var e=entry(mc,i);check(e!=null&&e.id.toString().equals(row.get("id").getAsString())&&CannonService.matchesAll(l,e)&&e.aim().equals(POSES.get(i)),"Restart changed installation or pose");CannonTestWorld.registerHouse(l,p.getUUID(),UUID.fromString(row.get("house").getAsString()),root(i));
            }
            var restored=new ArrayList<ItemStack>();try{for(var raw:marker.getAsJsonArray("inputs"))restored.add(ItemStack.parse(l.registryAccess(),TagParser.parseTag(raw.getAsString())).orElseThrow());paidDeed=ItemStack.parse(l.registryAccess(),TagParser.parseTag(marker.get("paid_deed").getAsString())).orElseThrow();}catch(Exception ex){throw new IllegalStateException(ex);}inputs=List.copyOf(restored);checkLoaded(mc);
        }
    }
    static void setup(Minecraft mc){
        age=0;cameraAge=0;cameraSet=false;drawn=new JsonObject();mc.options.hideGui=false;mc.options.keyShift.setDown(false);if(mc.screen!=null)mc.screen.onClose();mc.player.getInventory().selected=0;
        if(reload){if(stage==0){side(mc,0);camera(mc,0);}else if(stage==1){side(mc,0);inventory(mc,new ItemStack(ItemRegistry.TWO_HANDED_AXE.get()));server(mc,()->{var p=player(mc);p.teleportTo(root(0).getX()+.5,120,root(0).getZ()-2);p.serverLevel().setBlock(root(0).east(),Blocks.GOLD_BLOCK.defaultBlockState(),3);CannonService.tick(p.serverLevel());check(entry(mc,0).status==CannonStructures.Status.RECOVERY,"Loaded damage claim lost");return true;});}return;}
        int slot=stage>=10&&stage<=13?stage-10:0;side(mc,slot);
        if(stage>=1&&stage<=3)inventory(mc,inputs.get(stage-1).copy());
        else if(stage>=8&&stage<=9)selectReturned(mc,inputs.get(stage-7));
        else if(stage==14)inventory(mc,new ItemStack(Items.FLINT_AND_STEEL));
        else if(stage!=15&&stage!=7)inventory(mc,ItemStack.EMPTY);
        if(stage==5||stage==6)mc.options.keyShift.setDown(true);
    }
    static void selectReturned(Minecraft mc,ItemStack desired){server(mc,()->{var p=player(mc);p.closeContainer();var held=p.getMainHandItem();boolean found=ItemStack.matches(held,desired);
        if(!found&&ItemStack.matches(p.getOffhandItem(),desired)){var s=p.getOffhandItem();p.setItemInHand(InteractionHand.OFF_HAND,held);p.setItemInHand(InteractionHand.MAIN_HAND,s);found=true;}
        for(int i=0;i<36&&!found;i++)if(ItemStack.matches(p.getInventory().getItem(i),desired)){var s=p.getInventory().getItem(i);p.getInventory().setItem(i,held);p.setItemInHand(InteractionHand.MAIN_HAND,s);found=true;}
        check(found,"Returned input cannot be selected");p.inventoryMenu.sendAllDataToRemote();return true;});}
    static void side(Minecraft mc,int i){target=CannonModelSpace.world(root(i),F.get(i),new Vec3(13.6,10,-7));var eye=CannonModelSpace.world(root(i),F.get(i),new Vec3(60,26,-7));server(mc,()->{var p=player(mc);p.closeContainer();p.getInventory().selected=0;p.setGameMode(GameType.ADVENTURE);p.teleportTo(eye.x,eye.y-p.getEyeHeight(),eye.z);p.lookAt(EntityAnchorArgument.Anchor.EYES,target);p.setOldPosAndRot();com.seggellion.britannia_mod.structure.SurvivalZoneHandler.applyTo(p);return true;});}
    static void click(Minecraft mc){var hit=mc.player.pick(mc.player.blockInteractionRange(),1,false);check(hit instanceof BlockHitResult b&&mc.level.getBlockState(b.getBlockPos()).is(CannonRegistry.CANNON.get()),"Native ray missed physical cannon: "+hit);mc.gameMode.useItemOn(mc.player,InteractionHand.MAIN_HAND,(BlockHitResult)hit);}
    static void camera(Minecraft mc,int i){cameraSet=true;mc.options.hideGui=true;target=CannonModelSpace.world(root(i),F.get(i),new Vec3(0,17,1));eye=CannonModelSpace.world(root(i),F.get(i),new Vec3(60,53,-70));server(mc,()->{var p=player(mc);p.closeContainer();p.setGameMode(GameType.SPECTATOR);p.teleportTo(eye.x,eye.y-p.getEyeHeight(),eye.z);p.lookAt(EntityAnchorArgument.Anchor.EYES,target);p.setOldPosAndRot();return true;});}
    static void cameraTick(Minecraft mc,int i){cameraAge++;mc.player.lookAt(EntityAnchorArgument.Anchor.EYES,target);mc.player.setOldPosAndRot();}
    static boolean cameraReady(Minecraft mc){var c=mc.gameRenderer.getMainCamera();return c.getPosition().distanceTo(eye)<.05&&new Vec3(c.getLookVector()).dot(target.subtract(eye).normalize())>.999;}
    static void checkDrawn(int i,CannonAim aim){var a=drawn.getAsJsonArray("muzzle");var actual=new Vec3(a.get(0).getAsDouble(),a.get(1).getAsDouble(),a.get(2).getAsDouble());check(actual.distanceTo(CannonModelSpace.muzzle(root(i),F.get(i),aim.yaw(),aim.pitch()))<.01,"Rendered muzzle does not match server aim");}
    @SubscribeEvent public static void draw(GeoRenderEvent.Block.Post event){
        if(!started||finished||!(event.getBlockEntity() instanceof CannonBlockEntity c))return;int i=reload?0:stage-10;if(i<0||i>3||!c.getBlockPos().equals(root(i)))return;
        var pose=new JsonObject();for(String name:new String[]{"muzzle_socket","barrel_pitch_pivot"})event.getRenderer().getGeoModel().getBone(name).ifPresent(b->{var s=name.equals("muzzle_socket")?CannonModelSpace.MUZZLE:CannonModelSpace.PITCH_PIVOT;var v=b.getLocalSpaceMatrix().transformPosition(new org.joml.Vector3f((float)s.x/16,(float)s.y/16,(float)s.z/16));v.add(c.getBlockPos().getX(),c.getBlockPos().getY(),c.getBlockPos().getZ());var xyz=new JsonArray();xyz.add(v.x);xyz.add(v.y);xyz.add(v.z);pose.add(name.equals("muzzle_socket")?"muzzle":"trunnion",xyz);});drawn=pose;
    }
    static void writeMarker(Minecraft mc)throws Exception{
        var rows=server(mc,()->{var out=new JsonArray();for(int i=0;i<4;i++){var e=entry(mc,i);var r=new JsonObject();r.addProperty("slot",i);r.addProperty("id",e.id.toString());r.addProperty("house",e.house.toString());out.add(r);}return out;});
        var saved=server(mc,()->{var a=new JsonArray();for(var s:inputs)a.add(s.save(player(mc).registryAccess()).toString());return a;});marker.add("installations",rows);marker.add("inputs",saved);marker.addProperty("paid_deed",server(mc,()->paidDeed.save(player(mc).registryAccess()).toString()));marker.addProperty("reload",true);Files.writeString(markerPath,new GsonBuilder().setPrettyPrinting().create().toJson(marker));
    }
    static void capture(Minecraft mc,String label){capturing=true;var row=new JsonObject();String file="cannon-c04/"+label+".png";row.addProperty("label",label);row.addProperty("png","screenshots/"+file);row.add("actual_drawn_sockets",drawn.deepCopy());row.addProperty("powder_charges",server(mc,()->entry(mc,0)==null?0:entry(mc,0).contents().charges()));
        Screenshot.grab(mc.gameDirectory,file,mc.getMainRenderTarget(),ignored->mc.execute(()->{try{row.addProperty("sha256",HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(mc.gameDirectory.toPath().resolve("screenshots/"+file)))));FRAMES.add(row);save("RUNNING","");capturing=false;advance=true;}catch(Exception ex){finish(mc,false,ex.toString());}}));}
    static void save(String status,String why){if(report==null)return;try{var r=new JsonObject();r.addProperty("status",status);r.addProperty("reason",why);r.addProperty("reload",reload);r.add("frames",FRAMES);Files.writeString(report,new GsonBuilder().setPrettyPrinting().create().toJson(r)+"\n");}catch(Exception ex){LOG.error("Cannot write C04 receipt",ex);}}
    static void finish(Minecraft mc,boolean ok,String why){if(finished)return;finished=true;mc.options.keyShift.setDown(false);save(ok?"ACQUIRED_PENDING_PIXEL_REVIEW":"FAILED",why);LOG.info("CANNON_C04_NATIVE {} {}",ok,why);mc.stop();}
}
