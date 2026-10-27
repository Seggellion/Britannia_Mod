package com.seggellion.britannia_mod.gametest;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.seggellion.britannia_mod.BritanniaMod;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderFrameEvent;

/** Bounded native frames spanning the actual wire driver's use/decay and visible response.
 * This is qualification code, excluded from production packages with the whole gametest tree.
 */
@EventBusSubscriber(modid=BritanniaMod.MODID,value=Dist.CLIENT)
public final class ApplianceTransitionRecorder {
    private static Run active;
    static boolean lastSucceeded;
    private ApplianceTransitionRecorder(){}
    static boolean recording(){return active!=null;}
    static void begin(Minecraft mc,Path directory,JsonObject event)throws Exception{
        check(active==null&&mc.isLocalServer()&&mc.getSingleplayerServer()!=null
                &&!mc.getSingleplayerServer().isPublished()&&mc.getSingleplayerServer().getWorldData().getLevelName().startsWith("Appliance"),"Transition recorder requires an idle disposable local fixture");
        lastSucceeded=false;active=new Run(mc,directory,event);
    }
    @SubscribeEvent public static void render(RenderFrameEvent.Post event){
        if(active==null)return;
        try{active.frame();}catch(Exception ex){active.finish(false,ex.toString());}
    }
    private static final class Run {
        final Minecraft mc;final Path directory;final UUID owner;final JsonObject report=new JsonObject();
        final JsonArray frames=new JsonArray();final boolean oldHideGui;final long start=System.nanoTime();
        final net.minecraft.client.multiplayer.ClientLevel level;
        long first=-1,last=-1;boolean pending,finished;
        Run(Minecraft mc,Path directory,JsonObject event)throws Exception{
            this.mc=mc;this.directory=directory;owner=mc.player.getUUID();level=mc.level;oldHideGui=mc.options.hideGui;
            check(!Files.exists(directory),"Transition output exists");Files.createDirectories(directory);
            report.addProperty("status","running");report.addProperty("started_utc",Instant.now().toString());
            report.addProperty("source","Native Screenshot.grab after RenderFrameEvent.Post, actual player packet or production decay; no software render");
            report.addProperty("target_frames",48);report.addProperty("minimum_game_ticks",96);report.addProperty("deadline_seconds",20);
            report.add("frames",frames);event.addProperty("transition_manifest",directory.resolve("manifest.json").toAbsolutePath().toString());
            mc.options.hideGui=true;save();
        }
        void frame()throws Exception{
            check(mc.level==level&&mc.player!=null&&owner.equals(mc.player.getUUID())&&mc.screen==null&&!mc.isPaused(),"Transition recording interrupted");
            check(System.nanoTime()-start<20_000_000_000L,"Transition recorder exceeded20seconds");
            long tick=level.getGameTime();if(pending||tick<=last||last>=0&&tick-last<2)return;
            if(frames.size()==47&&tick-first<96)return;
            if(first<0)first=tick;last=tick;pending=true;
            String name=String.format(java.util.Locale.ROOT,"frame-%04d.png",frames.size()+1);Path png=directory.resolve(name);
            var frame=new JsonObject();frame.addProperty("png",name);frame.addProperty("game_tick",tick);
            frame.addProperty("monotonic_nanos",System.nanoTime()-start);frame.addProperty("utc",Instant.now().toString());
            frame.addProperty("camera",mc.gameRenderer.getMainCamera().getPosition().toString());
            frame.addProperty("yaw",mc.player.getYRot());frame.addProperty("pitch",mc.player.getXRot());
            String relative=mc.gameDirectory.toPath().resolve("screenshots").toAbsolutePath().normalize().relativize(png.toAbsolutePath().normalize()).toString();
            Screenshot.grab(mc.gameDirectory,relative,mc.getMainRenderTarget(),result->mc.execute(()->{
                if(finished)return;
                try{check(Files.isRegularFile(png),"Screenshot callback failed: "+result.getString());
                    frame.addProperty("sha256",HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(png))));
                    frames.add(frame);pending=false;save();
                    if(frames.size()==48)finish(true,"48 native frames span actual action and visual response; review remains separate");
                }catch(Exception ex){finish(false,ex.toString());}
            }));
        }
        void save()throws Exception{Files.writeString(directory.resolve("manifest.json"),new GsonBuilder().setPrettyPrinting().create().toJson(report)+"\n");}
        void finish(boolean passed,String reason){if(finished)return;finished=true;lastSucceeded=passed;
            report.addProperty("status",passed?"captured-awaiting-review":"failed");report.addProperty("reason",reason);
            report.addProperty("game_tick_span",first<0?0:last-first);report.addProperty("wall_seconds",(System.nanoTime()-start)/1e9);
            if(mc.options.hideGui)mc.options.hideGui=oldHideGui;
            try{save();}catch(Exception ignored){}active=null;
        }
    }
    private static void check(boolean valid,String message){if(!valid)throw new IllegalStateException(message);}
}
