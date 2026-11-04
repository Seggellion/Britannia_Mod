package com.seggellion.britannia_mod.gametest;

import com.google.gson.*;
import com.seggellion.britannia_mod.baking.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Opt-in product-native driver and framebuffer captures, never OS input or a release assertion. */
@EventBusSubscriber(modid="britannia_mod",value=Dist.CLIENT)
public final class BakingNativeDriver {
    private static Run active;private static int ready;private static boolean started;
    private BakingNativeDriver() {}
    private record Step(String command,String label,boolean capture,boolean held,boolean use) {}
    private static void require(boolean value,String message) {if(!value) throw new IllegalStateException(message);}
    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        if(!System.getProperty("britannia.grainBakingNativePhase","").equals("baking_visual")) return;
        var mc=Minecraft.getInstance();
        if(active==null) {
            if(started || mc.level==null || mc.player==null || mc.getConnection()==null || mc.gameMode==null || mc.screen!=null
                    || mc.isPaused() || !mc.isLocalServer() || mc.getSingleplayerServer()==null || mc.getSingleplayerServer().isPublished()
                    || !mc.getSingleplayerServer().getWorldData().getLevelName().startsWith("Appliance")) {ready=0;return;}
            if(++ready<40) return;started=true;
            try {active=new Run(mc);} catch(Exception failure) {com.mojang.logging.LogUtils.getLogger().error("BAKING_NATIVE setup failed",failure);mc.stop();return;}
        }
        try {active.tick();} catch(Exception failure) {active.finish(false,failure.toString());}
    }
    private static final class Run {
        final Minecraft mc;final UUID owner;final Path scene,reportPath,shots;final boolean oldHide,oldPause;
        final JsonObject report=new JsonObject();final JsonArray frames=new JsonArray();final List<Step> steps=new ArrayList<>();
        int index=-1,ticks;long began,previousTime=-1;boolean captured,saved,finished,used,clearedChat;String captureError;JsonObject metadata;
        Run(Minecraft mc) throws Exception {
            this.mc=mc;owner=mc.player.getUUID();oldHide=mc.options.hideGui;oldPause=mc.options.pauseOnLostFocus;mc.options.pauseOnLostFocus=false;
            String name="baking-native-"+UUID.randomUUID();scene=mc.getSingleplayerServer().getWorldPath(LevelResource.ROOT).resolve("baking-fixture.json");
            reportPath=mc.gameDirectory.toPath().resolve(name+".json");shots=mc.gameDirectory.toPath().resolve("screenshots").resolve(name);Files.createDirectories(shots);
            report.addProperty("schema",1);report.addProperty("status","RUNNING");report.addProperty("owner",owner.toString());report.add("frames",frames);
            report.addProperty("scope","Original native Minecraft framebuffer. Controlled stage/held/drop setup, plus two actual LocalPlayer/MultiPlayerGameMode uses. No OS input; not multiplayer or elapsed cook-time evidence.");
            steps.add(new Step("prepare","scene-ready",false,false,false));
            for(int stage=0;stage<8;stage++) for(int slot=2;slot<4;slot++) steps.add(new Step("stage "+slot+" "+stage,"oven-"+slot+"-stage-"+stage,true,false,false));
            steps.add(new Step("stage 2 3","pair-light",false,false,false));steps.add(new Step("stage 3 6","pair-burned",false,false,false));steps.add(new Step("view 2 pair","adjacent-independent-stages",true,false,false));
            for(int stage:new int[]{0,4,6}) {steps.add(new Step("held loaf"+stage,"held-loaf-"+stage,true,true,false));steps.add(new Step("drop "+stage,"drop-loaf-"+stage,true,false,false));}
            for(String kind:new String[]{"barley0","barley1","barley2","pitcher0","pitcher1","pitcher2"}) steps.add(new Step("held "+kind,"held-"+kind,true,true,false));
            steps.add(new Step("arm dough","actual-native-dough-use",false,false,true));steps.add(new Step("observe","actual-native-insertion",true,false,false));
            steps.add(new Step("arm extract","actual-native-extraction-use",false,false,true));steps.add(new Step("observe","actual-native-extraction",true,true,false));
            next();
        }
        void next() throws Exception {
            if(++index==steps.size()) {finish(true,"");return;}
            ticks=0;began=System.nanoTime();captured=false;saved=false;used=false;clearedChat=false;captureError=null;
            if(Files.isRegularFile(scene)) previousTime=JsonParser.parseString(Files.readString(scene)).getAsJsonObject().get("gameTime").getAsLong();
            mc.options.hideGui=!steps.get(index).held;mc.options.keyShift.setDown(false);mc.gui.getChat().clearMessages(true);
            mc.getConnection().sendCommand("bakingfixture "+steps.get(index).command);save();
        }
        void tick() throws Exception {
            if(finished) return;require(mc.player!=null && mc.player.getUUID().equals(owner) && mc.isLocalServer(),"Native player/world changed");
            require(++ticks<1800 && System.nanoTime()-began<90_000_000_000L,"Native step timed out: "+steps.get(index).command);
            if(captureError!=null) throw new IllegalStateException(captureError);
            if(captured) {if(saved) next();return;}
            if(!Files.isRegularFile(scene)) return;
            metadata=JsonParser.parseString(Files.readString(scene)).getAsJsonObject();var step=steps.get(index);
            String wanted=step.command.startsWith("stage ") || step.command.startsWith("view ")?step.command:
                    step.command.equals("prepare")?"prepare 2":step.command.equals("observe")?"observe 2":step.command.replaceFirst(" "," 2 ");
            if(!metadata.get("action").getAsString().equals(wanted) || metadata.get("gameTime").getAsLong()<=previousTime) return;
            require(metadata.get("owner").getAsString().equals(owner.toString()),"Scene owner changed");
            var eye=metadata.getAsJsonArray("eye");if(mc.player.getEyePosition().distanceToSqr(new net.minecraft.world.phys.Vec3(eye.get(0).getAsDouble(),eye.get(1).getAsDouble(),eye.get(2).getAsDouble()))>.0001) return;
            for(var raw:metadata.getAsJsonArray("ovens")) {
                var row=raw.getAsJsonObject();var xyz=row.get("cavity").getAsString().split(",\\s*");var pos=new BlockPos(Integer.parseInt(xyz[0].trim()),Integer.parseInt(xyz[1].trim()),Integer.parseInt(xyz[2].trim()));
                var entity=mc.level.getBlockEntity(pos);
                if(row.get("occupied").getAsBoolean()) {
                    if(!(entity instanceof BakingContentBlockEntity food) || BakingState.read(food.payload()).map(BakingState::breadStage).orElse(-1)!=row.get("stage").getAsInt()) return;
                } else if(entity instanceof BakingContentBlockEntity) return;
            }
            String main=net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(mc.player.getMainHandItem().getItem()).toString();
            if(!main.equals(metadata.get("mainItem").getAsString())) return;
            if(ticks<40) return;
            if(step.use) {
                var ray=mc.player.pick(mc.player.blockInteractionRange(),1,false);require(ray instanceof BlockHitResult,"Native food gesture ray missed");
                var row=new JsonObject();row.addProperty("label",step.label);row.addProperty("kind","ACTUAL_CLIENT_USE");row.addProperty("result",mc.gameMode.useItemOn(mc.player,InteractionHand.MAIN_HAND,(BlockHitResult)ray).name());frames.add(row);used=true;next();return;
            }
            if(!step.capture) {next();return;}
            if(step.label.equals("actual-native-insertion")) require(metadata.getAsJsonArray("ovens").get(0).getAsJsonObject().get("occupied").getAsBoolean() && mc.player.getMainHandItem().isEmpty(),"Native dough insertion did not pay");
            if(step.label.equals("actual-native-extraction")) require(!metadata.getAsJsonArray("ovens").get(0).getAsJsonObject().get("occupied").getAsBoolean()
                    && mc.player.getMainHandItem().is(com.seggellion.britannia_mod.registry.ItemRegistry.STAGED_LOAF.get()),"Native extraction did not preserve paid loaf");
            if(!clearedChat) {clearedChat=true;mc.gui.getChat().clearMessages(true);return;} // Capture the next rendered framebuffer, after chat clears.
            capture(step);
        }
        void capture(Step step) {
            captured=true;var path=shots.resolve(String.format("%02d-%s.png",index,step.label));var frame=new JsonObject();frame.addProperty("label",step.label);frame.addProperty("qualification","PENDING_DIRECT_PIXEL_REVIEW");frame.add("scene",metadata.deepCopy());
            frame.addProperty("png",path.toAbsolutePath().toString());frame.addProperty("width",mc.getMainRenderTarget().width);frame.addProperty("height",mc.getMainRenderTarget().height);
            Screenshot.grab(mc.gameDirectory,shots.getFileName()+"/"+path.getFileName(),mc.getMainRenderTarget(),message->mc.execute(()->{
                try {require(Files.isRegularFile(path),"Framebuffer capture failed: "+message.getString());frame.addProperty("sha256",java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(path))));frames.add(frame);save();saved=true;}
                catch(Exception failure) {captureError=failure.toString();}
            }));
        }
        void save() throws Exception {Files.writeString(reportPath,new GsonBuilder().setPrettyPrinting().create().toJson(report)+"\n");}
        void finish(boolean success,String reason) {
            if(finished) return;finished=true;report.addProperty("status",success?"ACQUIRED_PENDING_PIXEL_REVIEW":"FAILED");report.addProperty("reason",reason);
            mc.options.hideGui=oldHide;mc.options.pauseOnLostFocus=oldPause;mc.options.keyShift.setDown(false);
            try {save();} catch(Exception failure) {com.mojang.logging.LogUtils.getLogger().error("BAKING_NATIVE report save failed",failure);}
            com.mojang.logging.LogUtils.getLogger().info("BAKING_NATIVE status={} rows={} report={} reason={}",report.get("status"),frames.size(),reportPath,reason);mc.stop();
        }
    }
}
