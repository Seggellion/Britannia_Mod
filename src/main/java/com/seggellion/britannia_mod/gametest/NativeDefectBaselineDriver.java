package com.seggellion.britannia_mod.gametest;

import com.google.gson.*;
import java.nio.file.*;
import net.minecraft.client.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.*;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Actual native baseline interactions/captures, no OS input; excluded from all deliverable jars. */
@EventBusSubscriber(modid="britannia_mod",value=Dist.CLIENT)
public final class NativeDefectBaselineDriver {
    static int step=-1,ticks,ready;static boolean started,used,capturing,done;static Path scene,report,shots;static JsonObject meta;static final JsonArray rows=new JsonArray();
    static final String[] actions={"flint","observe","mill-prepare","mill-body","mill-crank","mill-observe","mill-attack","attack-oven"};
    static void check(boolean v,String m){if(!v)throw new IllegalStateException(m);}
    @SubscribeEvent public static void tick(ClientTickEvent.Post event){if(!System.getProperty("britannia.nativeCorrectionPhase","").equals("baseline")||done)return;var mc=Minecraft.getInstance();if(mc.player==null||mc.level==null||mc.getConnection()==null||mc.gameMode==null)return;try{
        if(!started){if(mc.screen!=null||!mc.isLocalServer()||mc.getSingleplayerServer()==null||mc.getSingleplayerServer().isPublished()||!mc.getSingleplayerServer().getWorldData().getLevelName().startsWith("Appliance"))return;if(++ready<40)return;started=true;mc.options.pauseOnLostFocus=false;scene=mc.getSingleplayerServer().getWorldPath(LevelResource.ROOT).resolve("native-fixes-scene.json");report=mc.gameDirectory.toPath().resolve("native-fixes-baseline.json");shots=mc.gameDirectory.toPath().resolve("screenshots/native-fixes-baseline");Files.createDirectories(shots);next(mc);}
        if(capturing)return;check(++ticks<1600,"Baseline step timeout "+actions[step]);if(!Files.isRegularFile(scene))return;meta=JsonParser.parseString(Files.readString(scene)).getAsJsonObject();if(!meta.get("action").getAsString().equals(actions[step]))return;var p=meta.getAsJsonArray("position");if(mc.player.position().distanceToSqr(new Vec3(p.get(0).getAsDouble(),p.get(1).getAsDouble(),p.get(2).getAsDouble()))>.04)return;mc.player.setYRot(meta.get("yaw").getAsFloat());mc.player.setXRot(meta.get("pitch").getAsFloat());if(ticks<25)return;
        if(!used){used=true;var r=new JsonObject();r.addProperty("action",actions[step]);r.add("server",meta.deepCopy());r.addProperty("particlesBefore",mc.particleEngine.countParticles());
            if(actions[step].equals("flint")||actions[step].equals("mill-body")||actions[step].equals("mill-crank")){var ray=mc.player.pick(mc.player.blockInteractionRange(),1,false);check(ray instanceof BlockHitResult&&ray.getType()==HitResult.Type.BLOCK,"Baseline native ray missed");r.addProperty("useResult",mc.gameMode.useItemOn(mc.player,InteractionHand.MAIN_HAND,(BlockHitResult)ray).name());}
            if(actions[step].contains("attack")){var ray=mc.player.pick(mc.player.blockInteractionRange(),1,false);check(ray instanceof BlockHitResult&&ray.getType()==HitResult.Type.BLOCK,"Baseline attack ray missed");var hit=(BlockHitResult)ray;r.addProperty("attackPos",hit.getBlockPos().toShortString());r.addProperty("attackResult",mc.gameMode.startDestroyBlock(hit.getBlockPos(),hit.getDirection()));r.addProperty("clientAirImmediately",mc.level.isEmptyBlock(hit.getBlockPos()));}
            rows.add(r);return;}
        if(ticks<(actions[step].equals("mill-crank")?140:32))return;var r=new JsonObject();r.addProperty("action",actions[step]+"-after");r.addProperty("screen",mc.screen==null?"none":mc.screen.getClass().getName());r.addProperty("particlesAfter",mc.particleEngine.countParticles());r.add("serverSnapshot",meta.deepCopy());var path=shots.resolve(String.format("%02d-%s.png",step,actions[step]));r.addProperty("png",path.toAbsolutePath().toString());capturing=true;Screenshot.grab(mc.gameDirectory,"native-fixes-baseline/"+path.getFileName(),mc.getMainRenderTarget(),message->mc.execute(()->{try{check(Files.isRegularFile(path),"Native capture failed");rows.add(r);save("RUNNING","");next(mc);}catch(Exception x){finish(mc,false,x.toString());}}));
    }catch(Exception x){finish(mc,false,x.toString());}}
    static void next(Minecraft mc){try{capturing=false;if(++step==actions.length){finish(mc,true,"");return;}ticks=0;used=false;mc.options.keyUse.setDown(false);mc.gui.getChat().clearMessages(true);mc.getConnection().sendCommand("nativefix "+actions[step]);}catch(Exception x){finish(mc,false,x.toString());}}
    static void save(String status,String why)throws Exception{var r=new JsonObject();r.addProperty("status",status);r.addProperty("reason",why);r.addProperty("scope","Historical reproduction only; original bd6ec4ac production code plus excluded QA fixture/driver. Actual native Creative break prediction/particles, flint refusal, missing screen and unattended/manual-output milling.");r.add("observations",rows);Files.writeString(report,new GsonBuilder().setPrettyPrinting().create().toJson(r)+"\n");}
    static void finish(Minecraft mc,boolean success,String why){if(done)return;done=true;try{save(success?"ACQUIRED_PENDING_REVIEW":"FAILED",why);}catch(Exception ignored){}com.mojang.logging.LogUtils.getLogger().info("NATIVE_FIX_BASELINE {} {}",success,why);mc.stop();}
}
