package com.seggellion.britannia_mod.gametest;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.seggellion.britannia_mod.mill.MillBlockEntity;
import com.seggellion.britannia_mod.mill.MillMode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.AABB;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/** Opt-in native framebuffer qualification, following ApplianceCorrectiveDriver's disposable-world flow. */
@EventBusSubscriber(modid="britannia_mod",value=Dist.CLIENT)
public final class GrainBakingNativeDriver {
    private static final String PHASE=System.getProperty("britannia.grainBakingNativePhase","");
    private static final org.slf4j.Logger LOG=com.mojang.logging.LogUtils.getLogger();
    private static Run active;private static int ready;private static boolean started;
    private GrainBakingNativeDriver() {}
    private record Step(String command,String label,int slot,boolean capture,boolean fixture) {}
    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        if(!PHASE.equals("mill_visual")) return;
        var mc=Minecraft.getInstance();
        if(active==null) {
            if(started || !allowed(mc) || mc.screen!=null || mc.isPaused()) {ready=0;return;}
            if(++ready<40) return;
            started=true;
            try {active=new Run(mc);} catch(Exception failure) {LOG.error("GRAIN_NATIVE preparation failed",failure);mc.stop();return;}
        }
        try {active.tick();} catch(Exception failure) {active.finish(false,failure.toString());}
    }
    private static boolean allowed(Minecraft mc) {
        return mc.level!=null && mc.player!=null && mc.getConnection()!=null && mc.gameMode!=null
                && mc.isLocalServer() && mc.getSingleplayerServer()!=null && !mc.getSingleplayerServer().isPublished()
                && mc.getSingleplayerServer().getWorldData().getLevelName().startsWith("Appliance") && mc.level.dimension()==Level.OVERWORLD;
    }
    @SubscribeEvent public static void frame(RenderLevelStageEvent event) {
        if(active==null || active.finished || event.getStage()!=RenderLevelStageEvent.Stage.AFTER_LEVEL) return;
        var root=position(active.slot());var section=new AABB((root.getX()>>4)*16,(root.getY()>>4)*16,(root.getZ()>>4)*16,
                ((root.getX()>>4)+1)*16,((root.getY()>>4)+1)*16,((root.getZ()>>4)+1)*16);
        active.rootSectionVisible=event.getFrustum().isVisible(section);
        if(active.mc.level.getBlockEntity(root) instanceof MillBlockEntity mill)
            active.installationVisible=event.getFrustum().isVisible(mill.getRenderBoundingBox());
        active.lastFrame=System.nanoTime();
    }
    private static BlockPos position(int slot) {return new BlockPos(15+32*slot,79,15);}
    private static void require(boolean value,String message) {if(!value) throw new IllegalStateException(message);}
    @SubscribeEvent public static void millDraw(software.bernie.geckolib.event.GeoRenderEvent.Block.Post event) {
        if(active==null || active.finished || !(event.getBlockEntity() instanceof MillBlockEntity mill)
                || !mill.getBlockPos().equals(position(active.slot()))) return;
        var pose=new JsonObject();pose.addProperty("visualWorkTicks",mill.visualWorkTicks());
        for(String name:new String[]{"bone","bone2","bone3","bone4"}) event.getRenderer().getGeoModel().getBone(name).ifPresent(b->{
            var xyz=new JsonArray();xyz.add(b.getRotX());xyz.add(b.getRotY());xyz.add(b.getRotZ());xyz.add(b.getPosX());xyz.add(b.getPosY());xyz.add(b.getPosZ());pose.add(name,xyz);
        });
        active.drawPose=pose;
    }
    private static final class Run {
        final Minecraft mc;final Path scene,reportPath,shots;final UUID owner;
        final JsonObject report=new JsonObject();final JsonArray events=new JsonArray();final List<Step> steps=new ArrayList<>();
        final boolean oldPause,oldHide;int index=-1,ticks;long began,lastFrame,commandTime=-1;boolean finished,saved,capturing;
        boolean rootSectionVisible,installationVisible,working,seenBusy;int workTicks,workShot;long firstBusyTime=-1;String captureError;JsonObject metadata,drawPose=new JsonObject();
        Run(Minecraft mc) throws Exception {
            this.mc=mc;owner=mc.player.getUUID();oldPause=mc.options.pauseOnLostFocus;oldHide=mc.options.hideGui;
            mc.options.pauseOnLostFocus=false;mc.options.hideGui=true;mc.options.keyShift.setDown(false);
            scene=mc.getSingleplayerServer().getWorldPath(LevelResource.ROOT).resolve("grain-mill-fixture.json");
            String name="grain-native-"+UUID.randomUUID();reportPath=mc.gameDirectory.toPath().resolve(name+".json");
            shots=mc.gameDirectory.toPath().resolve("screenshots").resolve(name);Files.createDirectories(shots);
            report.addProperty("schema",1);report.addProperty("phase",PHASE);report.addProperty("status","RUNNING");
            report.addProperty("startedUtc",Instant.now().toString());report.addProperty("world",mc.getSingleplayerServer().getWorldData().getLevelName());
            report.addProperty("owner",owner.toString());report.addProperty("scope","Actual local native Minecraft framebuffer and live tracked BE views; fixture commands only, not OS mouse or dedicated-client qualification");
            report.add("frames",events);
            steps.add(new Step("grainfixture prepare","north-overview",0,true,true));
            steps.add(new Step("grainfixture view 0 lever","lever-fine",0,true,true));
            steps.add(new Step("grainfixture mode 0","lever-coarse",0,true,true));
            steps.add(new Step("grainfixture mode 0","restore-fine",0,false,true));
            steps.add(new Step("grainfixture view 0 inside","fill-camera",0,false,true));
            for(int n:new int[]{0,1,11,21,31,40}) steps.add(new Step("grainfixture fill 0 "+n,"fill-"+n,0,true,true));
            for(int slot=1;slot<4;slot++) steps.add(new Step("grainfixture view "+slot+" oblique","facing-"+slot,slot,true,true));
            steps.add(new Step("grainfixture view 0 boundary","section-boundary",0,true,true));
            steps.add(new Step("grainfixture view 0 edge","root-section-culled",0,true,true));
            steps.add(new Step("time set midnight","set-night",0,false,false));
            steps.add(new Step("grainfixture view 0 oblique","night-unlit",0,true,true));
            steps.add(new Step("setblock 18 79 16 minecraft:torch","add-torch",0,false,false));
            steps.add(new Step("grainfixture view 0 oblique","night-torch",0,true,true));
            steps.add(new Step("setblock 18 79 16 minecraft:air","remove-torch",0,false,false));
            steps.add(new Step("time set day","restore-day",0,false,false));
            steps.add(new Step("grainfixture arm 0 crank","native-crank",0,false,true));
            next();
        }
        int slot() {return index<0||index>=steps.size()?0:steps.get(index).slot;}
        void next() throws Exception {
            index++;if(index==steps.size()) {finish(true,"");return;}
            ticks=0;began=System.nanoTime();capturing=false;saved=false;captureError=null;
            if(Files.isRegularFile(scene)) {
                var prior=JsonParser.parseString(Files.readString(scene)).getAsJsonObject();commandTime=prior.get("overworldGameTime").getAsLong();
            }
            mc.getConnection().sendCommand(steps.get(index).command);save();
        }
        void tick() throws Exception {
            if(finished) return;
            require(allowed(mc) && mc.player.getUUID().equals(owner),"Native fixture world/player changed");
            require(++ticks<1800 && System.nanoTime()-began<90_000_000_000L,"Native step timed out: "+steps.get(index).command);
            if(captureError!=null) throw new IllegalStateException(captureError);
            if(working) {workTick();return;}
            if(capturing) {if(saved) next();return;}
            var step=steps.get(index);
            if(step.fixture) {
                if(!Files.isRegularFile(scene)) return;
                metadata=JsonParser.parseString(Files.readString(scene)).getAsJsonObject();
                String wanted=step.command.substring("grainfixture ".length());
                String actual=metadata.get("action").getAsString().trim();
                if(step.command.equals("grainfixture prepare")) wanted="prepare 0";
                if(!actual.equals(wanted) || metadata.get("overworldGameTime").getAsLong()<=commandTime) return;
                require(metadata.get("owner").getAsString().equals(owner.toString()),"Scene metadata belongs to another owner");
                var state=metadata.getAsJsonArray("mills").get(slot()).getAsJsonObject();
                if(!(mc.level.getBlockEntity(position(slot())) instanceof MillBlockEntity mill)) return;
                if(mill.visibleMode()!=MillMode.valueOf(state.get("mode").getAsString()) || mill.visibleFill()!=state.get("fill").getAsInt()) return;
                var eye=metadata.getAsJsonArray("eye");
                if(step.command.startsWith("grainfixture view") || step.command.equals("grainfixture prepare")) {
                    if(mc.player.getEyePosition().distanceToSqr(new net.minecraft.world.phys.Vec3(eye.get(0).getAsDouble(),eye.get(1).getAsDouble(),eye.get(2).getAsDouble()))>.0001) return;
                }
            }
            if(ticks<40 || lastFrame<began) return;
            if(step.label.equals("native-crank")) {
                require(mc.player.getMainHandItem().isEmpty() && mc.player.getOffhandItem().isEmpty(),"Native crank needs empty hands");
                var picked=mc.player.pick(mc.player.blockInteractionRange(),1,false);
                require(picked instanceof net.minecraft.world.phys.BlockHitResult,"Native crank ray missed");
                var hit=(net.minecraft.world.phys.BlockHitResult)picked;
                require(com.seggellion.britannia_mod.mill.MillGeometry.CRANK.contains(com.seggellion.britannia_mod.mill.MillGeometry.inverse(position(0),net.minecraft.core.Direction.NORTH,hit.getLocation())),"Actual client crank ray is outside crank: "+hit);
                var gesture=new JsonObject();gesture.addProperty("label","actual-native-crank-use");gesture.addProperty("ray",hit.toString());
                gesture.addProperty("result",mc.gameMode.useItemOn(mc.player,net.minecraft.world.InteractionHand.MAIN_HAND,hit).name());events.add(gesture);
                working=true;began=System.nanoTime();mc.getConnection().sendCommand("grainfixture observe 0");return;
            }
            if(!step.capture) {next();return;}
            if(step.label.equals("root-section-culled")) require(!rootSectionVisible && installationVisible,"Edge camera did not isolate the root section from the finite installation");
            capture(step);
        }
        void workTick() throws Exception {
            if(capturing) {if(!saved) return;capturing=false;saved=false;}
            if(++workTicks%5==0) mc.getConnection().sendCommand("grainfixture observe 0");
            if(!Files.isRegularFile(scene)) return;
            metadata=JsonParser.parseString(Files.readString(scene)).getAsJsonObject();
            if(!metadata.get("action").getAsString().trim().equals("observe 0")) return;
            var state=metadata.getAsJsonArray("mills").get(0).getAsJsonObject();
            if(!(mc.level.getBlockEntity(position(0)) instanceof MillBlockEntity mill)) return;
            boolean busy=state.get("busy").getAsBoolean();int elapsed=state.get("elapsed").getAsInt();
            if(busy) {
                seenBusy=true;if(firstBusyTime<0) firstBusyTime=metadata.get("overworldGameTime").getAsLong()-elapsed;
                if(!mill.visibleBusy()) return; // Server file acknowledgement may precede the next client packet dispatch.
                if(workShot<4 && elapsed>=new int[]{10,35,60,85}[workShot]) {
                    capture(new Step("actual native crank; observe at "+elapsed,"work-"+elapsed,0,true,true));workShot++;
                }
            } else if(seenBusy) {
                require(state.get("outputCount").getAsInt()==1 && state.get("count").getAsInt()==30,"Native100-tick payout/accounting differs");
                if(mill.visibleBusy()) return;
                if(workShot==4) {capture(new Step("actual native crank settled","work-completed",0,true,true));workShot++;return;}
                // Leave the camera unchanged for an additional forty client ticks: idle must stay still.
                if(workShot==5) {workShot++;workTicks=0;return;}
                if(workTicks<40) return;
                if(workShot==6) {capture(new Step("post-completion idle","work-idle-stopped",0,true,true));workShot++;return;}
                report.addProperty("nativeWorkStartGameTime",firstBusyTime);
                var angles=new java.util.HashSet<String>();
                for(var frame:events) {var row=frame.getAsJsonObject();if(row.get("label").getAsString().matches("work-\\d+")) angles.add(row.getAsJsonObject("drawPose").get("bone2").toString());}
                require(angles.size()>=3,"Native work frames did not show distinct drawn mechanical poses");
                finish(true,"Native visual sweep plus actual LocalPlayer.pick/MultiPlayerGameMode.useItemOn crank; late tracking remains separate");
            } else require(workTicks<100,"Native crank did not start a paid job");
        }
        void capture(Step step) throws Exception {
            capturing=true;String filename=String.format("%02d-%s.png",index,step.label);var png=shots.resolve(filename);
            var frame=new JsonObject();frame.addProperty("label",step.label);frame.addProperty("command",step.command);
            frame.addProperty("qualification","PENDING_PIXEL_REVIEW");frame.add("scene",metadata.deepCopy());
            frame.add("drawPose",drawPose.deepCopy());
            frame.addProperty("width",mc.getMainRenderTarget().width);frame.addProperty("height",mc.getMainRenderTarget().height);
            frame.addProperty("rootSectionVisible",rootSectionVisible);frame.addProperty("installationVisible",installationVisible);
            frame.addProperty("skyLight",mc.level.getBrightness(LightLayer.SKY,position(slot())));
            frame.addProperty("blockLight",mc.level.getBrightness(LightLayer.BLOCK,position(slot())));
            frame.addProperty("dayTime",mc.level.getDayTime());frame.addProperty("png",png.toAbsolutePath().toString());
            Screenshot.grab(mc.gameDirectory,shots.getFileName()+"/"+filename,mc.getMainRenderTarget(),message->mc.execute(()->{
                try {
                    require(Files.isRegularFile(png),"Native framebuffer capture failed: "+message.getString());
                    frame.addProperty("sha256",HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(png))));
                    events.add(frame);save();saved=true;
                } catch(Exception failure) {captureError=failure.toString();}
            }));
        }
        void save() throws Exception {Files.writeString(reportPath,new GsonBuilder().setPrettyPrinting().create().toJson(report)+"\n");}
        void finish(boolean success,String reason) {
            if(finished) return;finished=true;
            report.addProperty("status",success?"ACQUIRED_PENDING_PIXEL_REVIEW":"FAILED");report.addProperty("reason",reason);
            report.addProperty("finishedUtc",Instant.now().toString());mc.options.pauseOnLostFocus=oldPause;mc.options.hideGui=oldHide;mc.options.keyShift.setDown(false);
            try {save();} catch(Exception failure) {LOG.error("GRAIN_NATIVE cannot save report",failure);}
            LOG.info("GRAIN_NATIVE status={} frames={} report={} reason={}",report.get("status"),events.size(),reportPath,reason);
            mc.stop(); // Normal Minecraft shutdown saves this disposable world; no process termination.
        }
    }
}
