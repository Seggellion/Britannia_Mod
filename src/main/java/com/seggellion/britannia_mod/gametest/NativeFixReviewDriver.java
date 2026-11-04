package com.seggellion.britannia_mod.gametest;

import com.google.gson.*;
import com.seggellion.britannia_mod.appliance.StructuralMiningProtection;
import com.seggellion.britannia_mod.mill.*;
import java.nio.file.*;
import java.util.*;
import net.minecraft.client.*;
import net.minecraft.client.gui.components.Button;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.*;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Actual native input dispatch, UI clicks, model phase and item rendering; no synthetic screenshots. */
@EventBusSubscriber(modid="britannia_mod",value=Dist.CLIENT)
public final class NativeFixReviewDriver {
    record Step(String command,String kind,String label){}
    static final List<Step> steps=new ArrayList<>();static final JsonArray rows=new JsonArray();
    static {steps.add(new Step("oven","ignite","oven-ignition"));steps.add(new Step("fireplace","ignite","fireplace-ignition"));steps.add(new Step("prepare","observe","four-mills"));
        steps.add(new Step("body0","tap","oak-screen"));steps.add(new Step("status","coarse","screen-coarse"));steps.add(new Step("status","fine","screen-fine"));steps.add(new Step("status","close","screen-closed"));
        steps.add(new Step("lever0","lever-coarse","physical-lever-coarse"));steps.add(new Step("lever0","lever-fine","physical-lever-fine"));
        steps.add(new Step("body0","early","held-incomplete-model"));steps.add(new Step("status","canceled","release-refunded"));steps.add(new Step("body0","focus","actual-window-focus-loss"));steps.add(new Step("body0","complete","held-completion-ejection"));steps.add(new Step("status","delivered","delivered-once"));
        for(int slot=0;slot<4;slot++)for(var mode:List.of("fine","coarse"))for(var game:List.of("creative","survival")){String name="attack"+slot+"-"+mode+"-"+game;steps.add(new Step(name,"attack",name));}
        steps.add(new Step("appliance-attack","attack-appliance","oven-native-attack"));
        steps.add(new Step("body0","controller-loss","controller-loss-cancels"));
    }
    static int step=-1,ticks,ready,usedAt,ejectionAt=-1;static boolean started,used,capturing,done,motionTaken,focusFrozen,focusLost;static Path scene,report,shots;static JsonObject meta,current;
    static void check(boolean v,String m){if(!v)throw new IllegalStateException(m);}
    @SubscribeEvent public static void lostFocus(MillHoldClient.FocusLost event){
        if(!System.getProperty("britannia.nativeCorrectionPhase","").equals("review")||done||!focusFrozen)return;
        var mc=Minecraft.getInstance();focusLost=true;current.addProperty("actualWindowInactiveCallbackObserved",!mc.isWindowActive());
        mc.getSingleplayerServer().executeBlocking(()->mc.getSingleplayerServer().tickRateManager().setFrozen(false));focusFrozen=false;
        try{focusMarker(mc,"RESTORE_MINECRAFT_FOCUS");}catch(Exception failure){finish(mc,false,failure.toString());}
    }
    @SubscribeEvent public static void tick(ClientTickEvent.Post event){
        if(!System.getProperty("britannia.nativeCorrectionPhase","").equals("review")||done)return;
        var mc=Minecraft.getInstance();if(mc.player==null||mc.level==null||mc.gameMode==null||mc.getConnection()==null)return;
        try{
            if(!started){if(mc.screen!=null||!mc.isLocalServer()||mc.getSingleplayerServer()==null||mc.getSingleplayerServer().isPublished()||!mc.getSingleplayerServer().getWorldData().getLevelName().startsWith("Appliance"))return;if(++ready<40)return;started=true;mc.options.pauseOnLostFocus=false;scene=mc.getSingleplayerServer().getWorldPath(LevelResource.ROOT).resolve("native-fix-review-scene.json");report=mc.gameDirectory.toPath().resolve("native-fixes-review.json");shots=mc.gameDirectory.toPath().resolve("screenshots/native-fixes-review");Files.createDirectories(shots);step=Integer.getInteger("britannia.nativeCorrectionStartStep",0)-1;check(step>=-1&&step<steps.size(),"Invalid native resume step");next(mc);}
            if(capturing)return;check(++ticks<(steps.get(step).kind.equals("focus")?12000:1800),"Native review timeout "+steps.get(step));if(!Files.isRegularFile(scene))return;
            try{synchronized(NativeFixReviewFixture.SCENE_IO_LOCK){meta=JsonParser.parseString(Files.readString(scene)).getAsJsonObject();}}catch(java.io.IOException|JsonParseException|IllegalStateException partial){return;}if(!meta.get("action").getAsString().endsWith("__"+step))return;
            var position=meta.getAsJsonArray("position");if(mc.player.position().distanceToSqr(new Vec3(position.get(0).getAsDouble(),position.get(1).getAsDouble(),position.get(2).getAsDouble()))>.04)return;
            var spec=steps.get(step);if(!used){if(ticks<25)return;mc.player.setYRot(meta.get("yaw").getAsFloat());mc.player.setXRot(meta.get("pitch").getAsFloat());mc.hitResult=mc.player.pick(mc.player.blockInteractionRange(),1,false);
                if(spec.kind.equals("controller-loss")||spec.kind.equals("tap")||spec.kind.equals("early")||spec.kind.equals("focus")||spec.kind.equals("complete")||spec.kind.startsWith("lever")){
                    if(!(mc.level.getBlockEntity(NativeFixReviewFixture.mill(0)) instanceof MillBlockEntity root)||root.visibleInstallation()==null)return;
                    check(mc.isWindowActive(),"Minecraft window is not focused; native held-input review requires actual focus");
                }
                current=new JsonObject();current.addProperty("label",spec.label);current.add("before",meta.deepCopy());used=true;usedAt=ticks;
                if(spec.kind.equals("ignite")||spec.kind.equals("controller-loss")||spec.kind.equals("tap")||spec.kind.equals("early")||spec.kind.equals("focus")||spec.kind.equals("complete")||spec.kind.startsWith("lever")){
                    check(mc.hitResult instanceof BlockHitResult hit&&StructuralMiningProtection.protects(mc.level.getBlockState(hit.getBlockPos())),"Native use did not hit a structural member");
                    mc.options.keyUse.setDown(true);invoke(mc,"startUseItem");current.addProperty("nativeUseInvoked",true);
                }
                if(spec.kind.equals("coarse")||spec.kind.equals("fine")){
                    check(mc.screen instanceof MillScreen,"Mill screen missing");String label=spec.kind.equals("coarse")?"Coarse":"Fine";
                    var button=mc.screen.children().stream().filter(x->x instanceof Button b&&b.getMessage().getString().equals(label)).map(x->(Button)x).findFirst().orElseThrow();
                    check(button.active,"Mode button unavailable");mc.screen.mouseClicked(button.getX()+button.getWidth()/2d,button.getY()+11,0);mc.screen.mouseReleased(button.getX()+button.getWidth()/2d,button.getY()+11,0);
                }
                if(spec.kind.equals("close")){check(mc.screen instanceof MillScreen,"Screen missing before close");mc.screen.onClose();}
                if(spec.kind.startsWith("attack"))attack(mc,spec);
                return;
            }
            int age=ticks-usedAt;if(age%(spec.kind.equals("complete")?1:10)==0)mc.getConnection().sendCommand("nativefixreview status__"+step);
            if(!spec.kind.equals("early")&&!spec.kind.equals("focus")&&!spec.kind.equals("complete")&&age>=2)mc.options.keyUse.setDown(false);
            var m=meta.getAsJsonArray("mills").get(0).getAsJsonObject();
            if(spec.kind.equals("controller-loss")){
                if(age==1){
                    var field=MillHoldClient.class.getDeclaredField("active");field.setAccessible(true);check(field.get(null)!=null,"Probe never began a real native gesture");
                    var root=NativeFixReviewFixture.mill(0);var state=mc.level.getBlockState(root);check(mc.hitResult instanceof BlockHitResult hit&&!hit.getBlockPos().equals(root),"Probe must target a still-visible adjacent member");
                    try{mc.level.setBlock(root,net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(),3);MillHoldClient.tick(new ClientTickEvent.Post());check(field.get(null)==null,"Missing controller retained client gesture");}
                    finally{mc.level.setBlock(root,state,3);mc.getSingleplayerServer().executeBlocking(()->{var level=mc.getSingleplayerServer().overworld();if(level.getBlockEntity(root) instanceof MillBlockEntity be)be.synchronize();});}
                    current.addProperty("scope","Controlled native client partial-controller-unload boundary: temporarily remove only the client root while another member remains targeted; call the actual client tick; restore the client state from the unchanged server. Not physical Anvil eviction.");current.addProperty("clientGestureCanceled",true);
                }
                if(age<15)return;check(mc.level.getBlockEntity(NativeFixReviewFixture.mill(0)) instanceof MillBlockEntity be&&be.visibleInstallation()!=null,"Server did not restore the native view");check(!m.get("busy").getAsBoolean(),"Controller loss left a server lease working");
            }
            else if(spec.kind.equals("ignite")){if(age<15)return;boolean lit=false;for(var a:meta.getAsJsonArray("appliances")){var o=a.getAsJsonObject();if(o.get("id").getAsString().equals(meta.get("targetInstallation").getAsString())&&o.get("kind").getAsString().equals(spec.command.equals("oven")?"OVEN":"FIREPLACE")&&o.get("lit").getAsBoolean())lit=true;}check(lit,"Native ignition did not light the actual targeted installation");check(meta.get("kindlingName").getAsString().equals("Kindling"),"Legacy fuel display name");}
            else if(spec.kind.equals("tap")){if(age<12)return;check(mc.screen instanceof MillScreen,"Short tap did not open oak screen");check(!m.get("busy").getAsBoolean()&&m.get("count").getAsInt()==20,"Tap started milling");}
            else if(spec.kind.equals("coarse")||spec.kind.equals("fine")||spec.kind.startsWith("lever")){
                if(age<12)return;var expected=spec.kind.endsWith("coarse")?MillMode.COARSE:MillMode.FINE;
                check(((MillBlockEntity)mc.level.getBlockEntity(NativeFixReviewFixture.mill(0))).visibleMode()==expected,"World lever state did not synchronize");
                if(mc.screen instanceof MillScreen screen)check(screen.getMenu().mode()==expected,"Screen mode did not synchronize");check(!m.get("busy").getAsBoolean(),"Mode control started milling");
            }
            else if(spec.kind.equals("early")){
                if(age>=20&&!motionTaken){motionTaken=true;var phase=new JsonObject();phase.addProperty("label","held-model-midpoint");phase.add("server",meta.deepCopy());phase.addProperty("visualWorkTicks",((MillBlockEntity)mc.level.getBlockEntity(NativeFixReviewFixture.mill(0))).visualWorkTicks());var path=shots.resolve("held-model-midpoint.png");phase.addProperty("png",path.toString());capturing=true;Screenshot.grab(mc.gameDirectory,"native-fixes-review/held-model-midpoint.png",mc.getMainRenderTarget(),message->mc.execute(()->{rows.add(phase);capturing=false;}));return;}
                if(age<40)return;check(m.get("busy").getAsBoolean()&&m.get("elapsed").getAsInt()>0&&m.get("elapsed").getAsInt()<100,"Held partial work missing");check(m.get("bags").getAsInt()==0,"Early earned output");current.addProperty("visualWorkTicks",((MillBlockEntity)mc.level.getBlockEntity(NativeFixReviewFixture.mill(0))).visualWorkTicks());}
            else if(spec.kind.equals("canceled")){if(age<20)return;check(!m.get("busy").getAsBoolean()&&m.get("count").getAsInt()==20&&m.get("bags").getAsInt()==0,"Release did not refund exact incomplete batch");}
            else if(spec.kind.equals("focus")){
                if(age<20)return;
                if(!focusFrozen&&!focusLost){check(m.get("busy").getAsBoolean(),"Focus probe never engaged");mc.getSingleplayerServer().executeBlocking(()->mc.getSingleplayerServer().tickRateManager().setFrozen(true));focusFrozen=true;focusMarker(mc,"WAITING_FOR_FOCUS_LOSS");return;}
                if(!focusLost){if(mc.isWindowActive())return;focusLost=true;current.addProperty("actualWindowInactiveObserved",true);mc.options.keyUse.setDown(false);mc.getSingleplayerServer().executeBlocking(()->mc.getSingleplayerServer().tickRateManager().setFrozen(false));focusFrozen=false;return;}
                if(m.get("busy").getAsBoolean())return;
                check(m.get("count").getAsInt()==20&&m.get("bags").getAsInt()==0,"Focus loss consumed or duplicated an incomplete batch");
                check(current.has("actualWindowInactiveCallbackObserved")&&current.get("actualWindowInactiveCallbackObserved").getAsBoolean(),"The actual focus-loss callback was not observed");
                focusMarker(mc,mc.isWindowActive()?"DONE":"RESTORE_MINECRAFT_FOCUS");if(!mc.isWindowActive())return;
                current.addProperty("scope","Actual OS focus loss with world ticks frozen only while awaiting the UI action; not a five-second timing measurement");
            }
            else if(spec.kind.equals("complete")){if(m.get("bags").getAsInt()<1)return;mc.options.keyUse.setDown(false);mc.player.setXRot(28);if(ejectionAt<0){ejectionAt=ticks;return;}if(ticks-ejectionAt<3)return;check(m.get("count").getAsInt()==10&&m.get("pending").getAsInt()==0,"Completion payment/delivery differs");}
            else if(spec.kind.equals("delivered")){if(age<20)return;check(!m.get("busy").getAsBoolean()&&m.get("bags").getAsInt()+m.get("inventoryBags").getAsInt()==1&&m.get("count").getAsInt()==10,"Released completion duplicated or resumed");}
            else if(age<10)return;
            capture(mc,spec);
        }catch(Exception failure){finish(mc,false,failure.toString());}
    }
    static void invoke(Minecraft mc,String name)throws Exception{var method=Minecraft.class.getDeclaredMethod(name);method.setAccessible(true);method.invoke(mc);}
    static void focusMarker(Minecraft mc,String status)throws Exception{var r=new JsonObject();r.addProperty("status",status);r.addProperty("step",step);Files.writeString(mc.gameDirectory.toPath().resolve("native-focus-request.json"),r.toString()+"\n");}
    static void attack(Minecraft mc,Step spec)throws Exception{
        check(mc.hitResult instanceof BlockHitResult hit&&StructuralMiningProtection.protects(mc.level.getBlockState(hit.getBlockPos())),"Native attack ray missed protected member");
        var clear=net.minecraft.client.particle.ParticleEngine.class.getDeclaredMethod("clearParticles");clear.setAccessible(true);clear.invoke(mc.particleEngine);
        mc.player.swinging=false;invoke(mc,"startAttack");
        check(!mc.player.swinging&&!mc.gameMode.isDestroying()&&Integer.parseInt(mc.particleEngine.countParticles())==0,"Native attack produced swing, progress or particles");
        int count=0;if(spec.kind.equals("attack")){
            int slot=Integer.parseInt(spec.command.substring(6,7));var root=NativeFixReviewFixture.mill(slot);var facing=mc.level.getBlockState(root).getValue(MillBlock.FACING);
            for(var pos:MillGeometry.cells(root,facing)){
                var before=mc.level.getBlockState(pos);check(before.getBlock() instanceof MillBlock,"Client member missing");
                check(!mc.gameMode.startDestroyBlock(pos,Direction.UP)&&!mc.gameMode.continueDestroyBlock(pos,Direction.UP)&&!mc.gameMode.destroyBlock(pos),"Direct prediction boundary removed member");
                mc.particleEngine.crack(pos,Direction.UP);mc.particleEngine.destroy(pos,before);check(mc.level.getBlockState(pos).equals(before),"Temporary client hole");count++;
            }
        }mc.particleEngine.tick();check(Integer.parseInt(mc.particleEngine.countParticles())==0,"Protected structural particle calls leaked");current.addProperty("verifiedMembers",count);current.addProperty("particlesImmediately",mc.particleEngine.countParticles());current.addProperty("swingImmediately",mc.player.swinging);current.addProperty("clientGameMode",mc.gameMode.getPlayerMode().getName());
        if(spec.kind.equals("attack-appliance")){mc.particleEngine.destroy(mc.player.blockPosition().below(),net.minecraft.world.level.block.Blocks.DIRT.defaultBlockState());mc.particleEngine.tick();check(Integer.parseInt(mc.particleEngine.countParticles())>0,"Ordinary terrain particles were globally suppressed");current.addProperty("ordinaryParticleNegativeControl",mc.particleEngine.countParticles());clear.invoke(mc.particleEngine);}
    }
    static void capture(Minecraft mc,Step spec)throws Exception{
        current.add("after",meta.deepCopy());current.addProperty("screen",mc.screen==null?"none":mc.screen.getClass().getName());var path=shots.resolve(String.format("%02d-%s.png",step,spec.label));current.addProperty("png",path.toAbsolutePath().toString());capturing=true;
        Screenshot.grab(mc.gameDirectory,"native-fixes-review/"+path.getFileName(),mc.getMainRenderTarget(),message->mc.execute(()->{try{check(Files.isRegularFile(path),"Native capture failed");rows.add(current);save("RUNNING","");next(mc);}catch(Exception failure){finish(mc,false,failure.toString());}}));
    }
    static void next(Minecraft mc)throws Exception{capturing=false;mc.options.keyUse.setDown(false);if(++step==steps.size()){finish(mc,true,"");return;}ticks=0;used=false;motionTaken=false;ejectionAt=-1;mc.getConnection().sendCommand("nativefixreview "+steps.get(step).command+"__"+step);}
    static void save(String status,String reason)throws Exception{var r=new JsonObject();r.addProperty("status",status);r.addProperty("reason",reason);r.addProperty("startStep",Integer.getInteger("britannia.nativeCorrectionStartStep",0));r.addProperty("scope","Native Minecraft input dispatch, real C2S gestures/menu clicks, native rendered oak screen/animation/bag. Additional member loops call native prediction and particle APIs directly; they are distinguished from the aimed attack. Screenshots are unmodified framebuffer captures. No OS event claim.");r.add("checks",rows);Files.writeString(report,new GsonBuilder().setPrettyPrinting().create().toJson(r)+"\n");}
    static void finish(Minecraft mc,boolean success,String reason){if(done)return;done=true;mc.options.keyUse.setDown(false);if(focusFrozen&&mc.getSingleplayerServer()!=null)mc.getSingleplayerServer().executeBlocking(()->mc.getSingleplayerServer().tickRateManager().setFrozen(false));try{save(success?"ACQUIRED_PENDING_REVIEW":"FAILED",reason);}catch(Exception ignored){}com.mojang.logging.LogUtils.getLogger().info("NATIVE_FIX_REVIEW {} {}",success,reason);mc.stop();}
}
