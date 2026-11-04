package com.seggellion.britannia_mod.gametest;

import com.google.gson.*;
import com.seggellion.britannia_mod.baking.*;
import com.seggellion.britannia_mod.mill.MillBlockEntity;
import com.seggellion.britannia_mod.bowlpreparation.BowlEmptyingPressRelease;
import java.nio.file.*;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.*;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Two actual windowed clients, real game-mode C2S uses, native UI answers and original framebuffers. */
@EventBusSubscriber(modid="britannia_mod",value=Dist.CLIENT)
public final class BakingMultiplayerDriver {
    private static int id=-1,ticks,helloTicks,usedAt=-1;private static boolean used,acked,capturing,done;private static JsonObject state,actor;
    private static final JsonArray events=new JsonArray();private static JsonObject pose=new JsonObject();private static Path scene,report,shots;private static UUID owner;private static String error;
    static void check(boolean v,String m){if(!v)throw new IllegalStateException(m);}
    @SubscribeEvent public static void draw(software.bernie.geckolib.event.GeoRenderEvent.Block.Post e){if(!System.getProperty("britannia.grainBakingNativePhase","").equals("dedicated_multi")||done||actor==null||!(e.getBlockEntity() instanceof MillBlockEntity mill))return;if(!mill.getBlockPos().equals(pos(actor.get("mill").getAsString())))return;pose=new JsonObject();pose.addProperty("visualWorkTicks",mill.visualWorkTicks());pose.addProperty("busy",mill.visibleBusy());for(String name:new String[]{"bone","bone2","bone3","bone4"})e.getRenderer().getGeoModel().getBone(name).ifPresent(b->{var a=new JsonArray();a.add(b.getRotX());a.add(b.getRotY());a.add(b.getRotZ());pose.add(name,a);});}
    @SubscribeEvent public static void tick(ClientTickEvent.Post e){if(!System.getProperty("britannia.grainBakingNativePhase","").equals("dedicated_multi")||done)return;var mc=Minecraft.getInstance();if(mc.player==null||mc.level==null||mc.getConnection()==null||mc.gameMode==null)return;try{check(!mc.isLocalServer()&&mc.getCurrentServer()!=null&&mc.getCurrentServer().ip.equals("127.0.0.1:25577"),"Native multi is restricted to the literal local test server");if(scene==null){scene=Path.of(System.getProperty("britannia.grainBakingMultiplayerScene"));owner=mc.player.getUUID();String name="baking-multi-"+mc.player.getGameProfile().getName()+"-"+UUID.randomUUID();report=mc.gameDirectory.toPath().resolve(name+".json");shots=mc.gameDirectory.toPath().resolve("screenshots").resolve(name);Files.createDirectories(shots);mc.options.pauseOnLostFocus=false;mc.options.hideGui=false;mc.options.keyUse.setDown(false);}
        if(++helloTicks%40==1)mc.getConnection().sendCommand("bakingmulti hello");if(!Files.isRegularFile(scene))return;JsonObject fresh;try{fresh=JsonParser.parseString(Files.readString(scene)).getAsJsonObject();}catch(java.io.IOException|JsonParseException|IllegalStateException partial){return;}if(!fresh.getAsJsonObject("players").has(owner.toString()))return;
        if(!fresh.get("status").getAsString().equals("RUNNING")){state=fresh;finish(mc,fresh.get("status").getAsString(),fresh.get("reason").getAsString());return;}
        if(id!=fresh.get("id").getAsInt()){id=fresh.get("id").getAsInt();state=fresh;actor=fresh.getAsJsonObject("players").getAsJsonObject(owner.toString());ticks=0;usedAt=-1;used=acked=capturing=false;if(!state.get("stage").getAsString().equals("held-late-tracker"))mc.options.keyUse.setDown(false);if(state.get("stage").getAsString().equals("hold-complete")&&mc.screen instanceof com.seggellion.britannia_mod.mill.MillScreen)mc.screen.onClose();mc.options.keyShift.setDown(actor.get("shift").getAsBoolean());mc.gui.getChat().clearMessages(true);pose=new JsonObject();}
        check(++ticks<1500,"native action timed out");if(error!=null)throw new IllegalStateException(error);if(acked||capturing)return;
        if(ticks%40==0&&!used){var diagnostic=new JsonObject();diagnostic.addProperty("kind","WAITING_FOR_NATIVE_PRECONDITIONS");diagnostic.addProperty("stage",state.get("stage").getAsString());diagnostic.addProperty("clientGameTime",mc.level.getGameTime());diagnostic.addProperty("executeAt",state.get("executeAt").getAsLong());diagnostic.addProperty("eye",mc.player.getEyePosition().toString());diagnostic.add("expectedEye",actor.getAsJsonArray("eye").deepCopy());events.add(diagnostic);save("RUNNING","");}if(ticks<8)return;var eye=actor.getAsJsonArray("position");if(mc.player.position().distanceToSqr(new Vec3(eye.get(0).getAsDouble(),eye.get(1).getAsDouble(),eye.get(2).getAsDouble()))>.04)return;
        if(actor.has("target")){var target=actor.getAsJsonArray("target");var delta=new Vec3(target.get(0).getAsDouble(),target.get(1).getAsDouble(),target.get(2).getAsDouble()).subtract(mc.player.getEyePosition());mc.player.setYRot((float)(Math.toDegrees(Math.atan2(delta.z,delta.x))-90));mc.player.setXRot((float)-Math.toDegrees(Math.atan2(delta.y,Math.hypot(delta.x,delta.z))));}else{mc.player.setYRot(actor.get("yaw").getAsFloat());mc.player.setXRot(actor.get("pitch").getAsFloat());}
        if(mc.level.getGameTime()<state.get("executeAt").getAsLong()||ticks<12)return;
        String action=actor.get("action").getAsString();String stage=state.get("stage").getAsString();
        if(!used){
            if(action.startsWith("hold-mill")||action.equals("tap-mill")||(stage.startsWith("lever-")&&action.equals("block"))){
                if(!mc.isWindowActive()||!(mc.level.getBlockEntity(pos(actor.get("mill").getAsString())) instanceof MillBlockEntity root)||root.visibleInstallation()==null)return;
            }
            check(item(mc.player.getMainHandItem()).equals(actor.get("main").getAsString())&&item(mc.player.getOffhandItem()).equals(actor.get("off").getAsString()),"client hands differ from paid fixture");used=true;usedAt=ticks;var row=new JsonObject();row.addProperty("stage",stage);row.addProperty("action",action);row.addProperty("gameTime",mc.level.getGameTime());row.addProperty("id",id);row.addProperty("mainBefore",item(mc.player.getMainHandItem()));row.addProperty("offBefore",item(mc.player.getOffhandItem()));
            if(action.equals("block")||action.startsWith("axe-")){var ray=mc.player.pick(mc.player.blockInteractionRange(),1,false);check(ray instanceof BlockHitResult&&ray.getType()==HitResult.Type.BLOCK,"actual native block ray missed");row.addProperty("picked",((BlockHitResult)ray).getBlockPos().toShortString());row.addProperty("clientResult",mc.gameMode.useItemOn(mc.player,InteractionHand.MAIN_HAND,(BlockHitResult)ray).name());}
            if(action.startsWith("hold-mill")||action.equals("tap-mill")){
                mc.options.keyUse.setDown(true);
                if(!action.equals("hold-mill-continue")){mc.hitResult=mc.player.pick(mc.player.blockInteractionRange(),1,false);var nativeUse=Minecraft.class.getDeclaredMethod("startUseItem");nativeUse.setAccessible(true);nativeUse.invoke(mc);}
                row.addProperty("nativeMillGesture",action);
            }
            if(action.equals("release-mill"))mc.options.keyUse.setDown(false);
            if(action.equals("air")||action.equals("hold")){mc.options.keyUse.setDown(true);BowlEmptyingPressRelease.onUseClick(mc.player);row.addProperty("clientResult",mc.gameMode.useItem(mc.player,InteractionHand.MAIN_HAND).name());if(action.equals("air"))mc.gameMode.useItem(mc.player,InteractionHand.OFF_HAND);}
            if(action.equals("help")){mc.getConnection().sendCommand("baking help");}
            events.add(row);save("RUNNING","");return;
        }
        if(actor.get("action").getAsString().equals("hold-mill-complete")&&(ticks-usedAt)%20==0){
            var row=new JsonObject();row.addProperty("kind","HELD_NATIVE_DIAGNOSTIC");row.addProperty("age",ticks-usedAt);row.addProperty("windowActive",mc.isWindowActive());row.addProperty("keyDown",mc.options.keyUse.isDown());row.addProperty("screen",mc.screen==null?"none":mc.screen.getClass().getName());row.addProperty("menu",mc.player.containerMenu.getClass().getName());row.addProperty("ray",String.valueOf(mc.hitResult));
            if(mc.level.getBlockEntity(pos(actor.get("mill").getAsString())) instanceof MillBlockEntity root){row.addProperty("busy",root.visibleBusy());row.addProperty("fill",root.visibleFill());row.addProperty("work",root.visualWorkTicks());}events.add(row);save("RUNNING","");
        }
        int elapsed=ticks-usedAt;
        if(action.equals("air")&&elapsed==2)mc.options.keyUse.setDown(false);
        if(action.equals("hold")&&elapsed<70)return;
        if(action.equals("hold")){mc.options.keyUse.setDown(false);if(mc.player.isUsingItem())mc.gameMode.releaseUsingItem(mc.player);}
        if(action.startsWith("axe-")){
            if(!(mc.screen instanceof com.seggellion.britannia_mod.client.screen.GrabbyDestructionScreen))return;
            if(elapsed<8)return;capture(mc,stage+"-prompt",()->{try{var buttons=mc.screen.children().stream().filter(x->x instanceof Button).map(x->(Button)x).toList();check(buttons.size()==2,"native confirmation choices changed");buttons.get(action.equals("axe-confirm")?0:1).onPress();ack(mc);}catch(Exception x){error=x.toString();}});return;
        }
        if(action.equals("tap-mill")){if(elapsed>=2)mc.options.keyUse.setDown(false);if(elapsed<12)return;check(mc.screen instanceof com.seggellion.britannia_mod.mill.MillScreen,"native short tap screen missing");}
        if(action.equals("hold-mill-start")&&elapsed<12)return;
        if(action.equals("hold-mill-complete")){if(elapsed<12)return;var root=(MillBlockEntity)mc.level.getBlockEntity(pos(actor.get("mill").getAsString()));if(root.visibleBusy()||root.visibleFill()!=0)return;mc.options.keyUse.setDown(false);}
        if(elapsed<5)return;
        if(stage.equals("held-late-tracker")){check(mc.level.getBlockEntity(pos(actor.get("mill").getAsString())) instanceof MillBlockEntity,"late/paused tracker has no native root");var m=(MillBlockEntity)mc.level.getBlockEntity(pos(actor.get("mill").getAsString()));check(m.visibleBusy()&&m.visualWorkTicks()>0,"late/paused tracking reset work phase");}
        if(action.equals("help")&&elapsed==5){mc.setScreen(new ChatScreen(""));return;}
        if(action.equals("help")&&elapsed<8)return;
        capture(mc,stage,()->{if(action.equals("help"))mc.setScreen(null);ack(mc);});
    }catch(Exception x){finish(mc,"FAILED",x.toString());}}
    @SubscribeEvent public static void lostFocus(com.seggellion.britannia_mod.mill.MillHoldClient.FocusLost e){
        if(!System.getProperty("britannia.grainBakingNativePhase","").equals("dedicated_multi")||done)return;
        var row=new JsonObject();row.addProperty("kind","ACTUAL_MILL_FOCUS_LOSS");row.addProperty("stage",state==null?"none":state.get("stage").getAsString());events.add(row);
    }
    static String item(net.minecraft.world.item.ItemStack s){return net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(s.getItem()).toString();}
    static BlockPos pos(String s){var a=s.split(",\\s*");return new BlockPos(Integer.parseInt(a[0].trim()),Integer.parseInt(a[1].trim()),Integer.parseInt(a[2].trim()));}
    static void capture(Minecraft mc,String label,Runnable after){capturing=true;var path=shots.resolve(String.format("%02d-%s.png",id,label));var row=new JsonObject();row.addProperty("stage",label);row.addProperty("kind","NATIVE_FRAMEBUFFER");row.addProperty("gameTime",mc.level.getGameTime());row.addProperty("png",path.toAbsolutePath().toString());row.addProperty("width",mc.getMainRenderTarget().width);row.addProperty("height",mc.getMainRenderTarget().height);row.add("millDrawPose",pose.deepCopy());row.addProperty("mainAfter",item(mc.player.getMainHandItem()));row.addProperty("offAfter",item(mc.player.getOffhandItem()));row.addProperty("waterAfter",WaterPortions.read(mc.player.getOffhandItem()).orElse(-1));Screenshot.grab(mc.gameDirectory,shots.getFileName()+"/"+path.getFileName(),mc.getMainRenderTarget(),msg->mc.execute(()->{try{check(Files.isRegularFile(path),"native screenshot failed "+msg.getString());row.addProperty("sha256",java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(path))));events.add(row);save("RUNNING","");capturing=false;after.run();}catch(Exception x){error=x.toString();}}));}
    static void ack(Minecraft mc){if(actor==null||!Set.of("hold-mill-start","hold-mill-continue").contains(actor.get("action").getAsString()))mc.options.keyUse.setDown(false);mc.options.keyShift.setDown(false);acked=true;mc.getConnection().sendCommand("bakingmulti ack "+id);}
    static void save(String status,String reason)throws Exception{var r=new JsonObject();r.addProperty("status",status);r.addProperty("reason",reason);r.addProperty("owner",owner.toString());r.addProperty("scope","Actual windowed Minecraft client connected to loopback dedicated server. C2S game-mode uses and native screen button answers; original framebuffers. Controlled paid test ingredients. No OS input.");r.add("events",events);if(state!=null)r.add("serverState",state.deepCopy());Files.writeString(report,new GsonBuilder().setPrettyPrinting().create().toJson(r)+"\n");}
    static void finish(Minecraft mc,String status,String reason){if(done)return;done=true;mc.options.keyUse.setDown(false);mc.options.keyShift.setDown(false);try{save(status,reason);}catch(Exception x){com.mojang.logging.LogUtils.getLogger().error("Native multi save failed",x);}com.mojang.logging.LogUtils.getLogger().info("BAKING_MULTI_NATIVE {} {}",status,reason);mc.stop();}
}
