package com.seggellion.britannia_mod.gametest;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.seggellion.britannia_mod.BritanniaMod;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;

/** Opt-in sequencing of the bounded native recorder in an existing disposable fixture.
 * Stage setup is explicitly accelerated production fuel consumption, not gameplay-transition proof.
 * The gametest package is excluded from every production jar.
 */
@EventBusSubscriber(modid=BritanniaMod.MODID,value=Dist.CLIENT)
public final class AppliancePolishLoops {
    private static Run active;
    private static final int[] BANDS={1,3,5,8,10};
    private AppliancePolishLoops(){}
    @SubscribeEvent public static void commands(RegisterClientCommandsEvent event){
        event.getDispatcher().register(Commands.literal("appliancepolishloops").executes(c->{
            if(active!=null||ApplianceLoopRecorder.recording())return 0;
            try{active=new Run(Minecraft.getInstance());return 1;}
            catch(Exception ex){message("Polish loops refused: "+ex);return 0;}
        }));
    }
    @SubscribeEvent public static void tick(ClientTickEvent.Post event){
        if(active==null)return;
        try{active.tick();}catch(Exception ex){active.finish(false,ex.toString());}
    }
    private static boolean allowed(Minecraft mc){return mc.player!=null&&mc.level!=null&&mc.getConnection()!=null
        &&mc.isLocalServer()&&mc.getSingleplayerServer()!=null&&!mc.getSingleplayerServer().isPublished()
        &&mc.getSingleplayerServer().getWorldData().getLevelName().startsWith("Appliance");}
    private static final class Run {
        final Minecraft mc;final UUID owner;final String world;final Path fixture,output;
        final JsonObject report=new JsonObject();final JsonArray recordings=new JsonArray();
        int index,phase,ticks;long phaseStart=System.nanoTime(),before;
        Run(Minecraft mc)throws Exception{
            check(allowed(mc),"An unpublished local Appliance fixture is required");this.mc=mc;
            owner=mc.player.getUUID();world=mc.getSingleplayerServer().getWorldData().getLevelName();
            fixture=mc.getSingleplayerServer().getWorldPath(LevelResource.ROOT).resolve("appliance-fixture.json");
            output=mc.gameDirectory.toPath().resolve("appliance-polish-loops-"+UUID.randomUUID()+".json");
            report.addProperty("status","running");report.addProperty("started_utc",Instant.now().toString());
            report.addProperty("scope","Ten native two-period sequences; fixture stage setups supplement actual client stoking/controlled decay evidence");
            report.add("recordings",recordings);save();
        }
        int slot(){return index<5?0:2;}
        int band(){return BANDS[index%5];}
        JsonObject metadata()throws Exception{
            check(Files.isRegularFile(fixture)&&Files.size(fixture)<256*1024,"Missing fixture");
            var data=JsonParser.parseString(Files.readString(fixture)).getAsJsonObject();
            check(world.equals(data.get("world").getAsString())&&owner.toString().equals(data.get("fixture_owner").getAsString()),"Fixture identity changed");return data;
        }
        void tick()throws Exception{
            check(allowed(mc)&&owner.equals(mc.player.getUUID())&&world.equals(mc.getSingleplayerServer().getWorldData().getLevelName()),"World changed");
            if(++ticks<6)return;
            check(mc.screen==null&&!mc.isPaused(),"Screen or pause interrupted polish loops");
            check(System.nanoTime()-phaseStart<65_000_000_000L,"Polish loop phase timed out");
            if(phase==0){before=metadata().get("game_time").getAsLong();mc.getConnection().sendCommand("appliancefixture state "+slot()+" level"+band());next(1);}
            else if(phase==1){
                var data=metadata();if(ticks<35||data.get("game_time").getAsLong()<=before||!data.get("last_action").getAsString().trim().equals("state "+slot()+" level"+band()))return;
                JsonObject row=null;for(var value:data.getAsJsonArray("slots"))if(value.getAsJsonObject().get("slot").getAsInt()==slot())row=value.getAsJsonObject();
                check(row!=null&&row.get("geometry_version").getAsInt()==4&&row.get("fire_level").getAsInt()==band(),"Stage setup differs");
                check("north".equals(row.get("facing").getAsString()),"Motion camera requires a north-facing fixture");
                // Normal standing eye height keeps mantel/floor from hiding flame tips.
                String[] p=row.get("root").getAsString().split(",");double x=Integer.parseInt(p[0].trim())+.5,y=Integer.parseInt(p[1].trim()),z=Integer.parseInt(p[2].trim())-4.2;
                double targetY=Integer.parseInt(p[1].trim())+.9;
                double pitch=-Math.toDegrees(Math.atan2(targetY-(y+mc.player.getEyeHeight()),5.2));
                mc.getConnection().sendCommand(String.format(Locale.ROOT,"tp @s %.5f %.5f %.5f 0 %.5f",x,y,z,pitch));next(2);
            // Wait beyond the worst-case250-tick visual ramp, including a retry from high fire.
            }else if(phase==2){if(ticks<270)return;ApplianceLoopRecorder.begin(mc,slot());next(3);}
            else if(phase==3){
                if(ApplianceLoopRecorder.recording())return;
                check(ApplianceLoopRecorder.lastSucceeded,"Native loop failed; inspect its manifest");
                var row=new JsonObject();row.addProperty("slot",slot());row.addProperty("band",band());row.addProperty("directory",ApplianceLoopRecorder.lastDirectory.toAbsolutePath().toString());recordings.add(row);save();
                if(++index==10){finish(true,"Ten native sequences acquired; ordered frame/crop review remains separate");return;}next(0);
            }
        }
        void next(int value){phase=value;ticks=0;phaseStart=System.nanoTime();}
        void save()throws Exception{Files.writeString(output,new GsonBuilder().setPrettyPrinting().create().toJson(report)+"\n");}
        void finish(boolean success,String reason){report.addProperty("status",success?"captured-awaiting-review":"failed");report.addProperty("reason",reason);report.addProperty("finished_utc",Instant.now().toString());try{save();}catch(Exception ignored){}message(reason+"; "+output);active=null;}
    }
    private static void check(boolean condition,String reason){if(!condition)throw new IllegalStateException(reason);}
    private static void message(String text){var mc=Minecraft.getInstance();if(mc.player!=null)mc.player.sendSystemMessage(Component.literal(text));}
}
