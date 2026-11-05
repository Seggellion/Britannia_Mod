package com.seggellion.britannia_mod.gametest;

import com.google.gson.*;
import com.seggellion.britannia_mod.bowlpreparation.BowlEmptyingPressRelease;
import java.nio.file.*;
import java.util.*;
import net.minecraft.client.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.*;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Real two-client C2S uses and original framebuffer evidence, no OS input or retail-jar claim. */
@EventBusSubscriber(modid="britannia_mod",value=Dist.CLIENT)
public final class FlourBagMultiplayerDriver {
    static int id=-1,ticks,hello,usedAt;static boolean used,acked,capturing,done;static Path scene,report,shots;static JsonObject state,actor;static final JsonArray events=new JsonArray();
    static void check(boolean value,String reason){if(!value)throw new IllegalStateException(reason);}
    @SubscribeEvent public static void tick(ClientTickEvent.Post e){if(!System.getProperty("britannia.flourBagNativePhase","").equals("multi")||done)return;
        var mc=Minecraft.getInstance();if(mc.player==null||mc.level==null||mc.gameMode==null||mc.getConnection()==null)return;
        try{
            check(!mc.isLocalServer()&&mc.getCurrentServer()!=null&&mc.getCurrentServer().ip.equals("127.0.0.1:25577"),"Literal loopback dedicated test server required");
            if(scene==null){scene=Path.of(System.getProperty("britannia.flourBagMultiplayerScene"));report=mc.gameDirectory.toPath().resolve("flour-multi-native.json");shots=mc.gameDirectory.toPath().resolve("screenshots/flour-multi");Files.createDirectories(shots);mc.options.pauseOnLostFocus=false;mc.options.hideGui=false;mc.getWindow().setTitle("UltimaCraft Patch19 Flour QA - "+mc.player.getGameProfile().getName());}
            if(++hello%40==1)mc.getConnection().sendCommand("flourmulti hello");if(!Files.isRegularFile(scene))return;
            JsonObject fresh;try{fresh=JsonParser.parseString(Files.readString(scene)).getAsJsonObject();}catch(java.io.IOException|JsonParseException|IllegalStateException partial){return;}
            if(!fresh.getAsJsonObject("players").has(mc.player.getUUID().toString()))return;
            if(!fresh.get("status").getAsString().equals("RUNNING")){state=fresh;finish(mc,fresh.get("status").getAsString(),fresh.get("reason").getAsString());return;}
            if(id!=fresh.get("id").getAsInt()){id=fresh.get("id").getAsInt();state=fresh;actor=fresh.getAsJsonObject("players").getAsJsonObject(mc.player.getUUID().toString());ticks=0;used=acked=capturing=false;mc.options.keyUse.setDown(false);mc.options.keyShift.setDown(actor.get("shift").getAsBoolean());mc.getWindow().setTitle("UltimaCraft Patch19 Flour QA - "+mc.player.getGameProfile().getName());}
            check(++ticks<3700,"Native flour client stage timeout "+state.get("stage"));if(acked||capturing)return;
            var a=actor.getAsJsonArray("position");if(ticks<12||mc.player.position().distanceToSqr(new Vec3(a.get(0).getAsDouble(),a.get(1).getAsDouble(),a.get(2).getAsDouble()))>.04)return;
            if(actor.has("target")){var t=actor.getAsJsonArray("target");var delta=new Vec3(t.get(0).getAsDouble(),t.get(1).getAsDouble(),t.get(2).getAsDouble()).subtract(mc.player.getEyePosition());mc.player.setYRot((float)(Math.toDegrees(Math.atan2(delta.z,delta.x))-90));mc.player.setXRot((float)-Math.toDegrees(Math.atan2(delta.y,Math.hypot(delta.x,delta.z))));}else{mc.player.setYRot(actor.get("yaw").getAsFloat());mc.player.setXRot(actor.get("pitch").getAsFloat());}mc.player.setYHeadRot(mc.player.getYRot());
            if(mc.level.getGameTime()<state.get("executeAt").getAsLong())return;
            if(!used){
                check(BuiltInRegistries.ITEM.getKey(mc.player.getMainHandItem().getItem()).toString().equals(actor.get("main").getAsString())&&BuiltInRegistries.ITEM.getKey(mc.player.getOffhandItem().getItem()).toString().equals(actor.get("off").getAsString()),"Native hands not synchronized");
                String action=actor.get("action").getAsString();if(action.equals("hold-mill")&&!mc.isWindowActive()){if(ticks%40==0){Files.writeString(mc.gameDirectory.toPath().resolve("flour-native-focus.json"),"Dev Minecraft window focus is required for the real held-mill gesture.\n");com.mojang.logging.LogUtils.getLogger().info("FLOUR_NATIVE_FOCUS_REQUIRED Dev");}return;}
                used=true;usedAt=ticks;var row=new JsonObject();row.addProperty("stage",state.get("stage").getAsString());row.addProperty("action",action);row.addProperty("clientGameTime",mc.level.getGameTime());
                if(action.equals("block")){var hit=mc.player.pick(mc.player.blockInteractionRange(),1,false);check(hit instanceof BlockHitResult&&hit.getType()==HitResult.Type.BLOCK,"Actual native block ray missed");row.addProperty("ray",ApplianceRecoveryNativeDriver.ray(hit));BowlEmptyingPressRelease.onUseClick(mc.player);row.addProperty("clientResult",mc.gameMode.useItemOn(mc.player,InteractionHand.MAIN_HAND,(BlockHitResult)hit).name());}
                if(action.equals("air")){check(mc.player.pick(mc.player.blockInteractionRange(),1,false).getType()==HitResult.Type.MISS,"Air opening points at a block");mc.options.keyUse.setDown(true);BowlEmptyingPressRelease.onUseClick(mc.player);row.addProperty("clientResult",mc.gameMode.useItem(mc.player,InteractionHand.MAIN_HAND).name());}
                if(action.equals("hold-mill")){mc.options.keyUse.setDown(true);mc.hitResult=mc.player.pick(mc.player.blockInteractionRange(),1,false);check(mc.hitResult.getType()==HitResult.Type.BLOCK,"Native held malt mill ray missed");var method=Minecraft.class.getDeclaredMethod("startUseItem");method.setAccessible(true);method.invoke(mc);row.addProperty("nativeHeldGesture",true);}
                events.add(row);save("RUNNING","");return;
            }
            if(actor.get("action").getAsString().equals("hold-mill")){
                check(mc.isWindowActive(),"Native mill lost actual focus during its measured hold");if(ticks-usedAt<112)return;
                var root=mc.level.getBlockEntity(FlourBagMultiplayerFixture.MILL);check(root instanceof com.seggellion.britannia_mod.mill.MillBlockEntity,"Native malt root not tracked");var mill=(com.seggellion.britannia_mod.mill.MillBlockEntity)root;if(mill.visibleBusy()||mill.visibleFill()!=0)return;mc.options.keyUse.setDown(false);
            }else if(ticks-usedAt==2)mc.options.keyUse.setDown(false);if(ticks-usedAt<12)return;capture(mc);
        }catch(Exception failure){finish(mc,"FAILED",failure.toString());}}
    static void capture(Minecraft mc){capturing=true;String name=String.format("%02d-%s.png",id,state.get("stage").getAsString());var row=new JsonObject();row.addProperty("stage",state.get("stage").getAsString());row.addProperty("kind","NATIVE_FRAMEBUFFER");row.addProperty("png","screenshots/flour-multi/"+name);row.addProperty("clientGameTime",mc.level.getGameTime());row.addProperty("mainAfter",mc.player.getMainHandItem().toString());row.addProperty("offAfter",mc.player.getOffhandItem().toString());
        Screenshot.grab(mc.gameDirectory,"flour-multi/"+name,mc.getMainRenderTarget(),message->mc.execute(()->{try{check(Files.isRegularFile(shots.resolve(name)),"Native framebuffer not written");row.addProperty("sha256",HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(shots.resolve(name)))));events.add(row);save("RUNNING","");capturing=false;acked=true;mc.options.keyUse.setDown(false);mc.options.keyShift.setDown(false);mc.getConnection().sendCommand("flourmulti ack "+id);}catch(Exception failure){finish(mc,"FAILED",failure.toString());}}));}
    static void save(String status,String reason)throws Exception{var o=new JsonObject();o.addProperty("status",status);o.addProperty("reason",reason);o.addProperty("owner",Minecraft.getInstance().player.getUUID().toString());o.addProperty("scope","Actual native loopback client, normal game-mode C2S interactions, controlled paid fixture items, original framebuffer; no OS input or retail launcher claim");o.add("events",events);if(state!=null)o.add("serverState",state.deepCopy());Files.writeString(report,new GsonBuilder().setPrettyPrinting().create().toJson(o)+"\n");}
    static void finish(Minecraft mc,String status,String reason){if(done)return;done=true;mc.options.keyUse.setDown(false);mc.options.keyShift.setDown(false);try{save(status,reason);}catch(Exception failure){com.mojang.logging.LogUtils.getLogger().error("Flour native report failed",failure);}com.mojang.logging.LogUtils.getLogger().info("FLOUR_MULTI_NATIVE {} {}",status,reason);mc.stop();}
}
