package com.seggellion.britannia_mod.gametest;

import com.google.gson.*;
import com.seggellion.britannia_mod.cannon.*;
import com.seggellion.britannia_mod.cannon.client.CannonScreen;
import java.nio.file.*;
import java.util.*;
import net.minecraft.client.*;
import net.minecraft.client.gui.components.Button;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.*;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLLoader;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import software.bernie.geckolib.event.GeoRenderEvent;

/** Two actual native clients, native menu/use packets and unmodified framebuffer acquisition. */
@EventBusSubscriber(modid="britannia_mod",value=Dist.CLIENT)
public final class CannonRevisionMultiplayerDriver {
    static Path scene,report;static JsonObject state,actor,drawn=new JsonObject();static final JsonArray events=new JsonArray();
    static int id=-1,ticks,hello,usedAt,seen,settled;static boolean used,acked,capturing,done,closeFrame,wideFrame,wideRequested,followRequested,impactFrame,impactRequested;
    static UUID projectile;static JsonObject shot;static JsonArray samples;
    static String pendingLabel;static Runnable pendingAfter;
    static int galleryCount(){return state!=null&&state.has("gallery_count")?state.get("gallery_count").getAsInt():13;}
    static int phase(){return (id-galleryCount())%5;}
    static int shot(){return (id-galleryCount())/5;}
    static void check(boolean v,String message){if(!v)throw new IllegalStateException(message);}
    static Vec3 vector(JsonArray a){return new Vec3(a.get(0).getAsDouble(),a.get(1).getAsDouble(),a.get(2).getAsDouble());}
    static boolean guest(Minecraft mc){return mc.player.getGameProfile().getName().equals("ApplianceGuest");}
    @SubscribeEvent public static void tick(ClientTickEvent.Post event){
        if(FMLLoader.isProduction()||!Boolean.getBoolean("britannia.cannonRevisionPreview")||done)return;var mc=Minecraft.getInstance();if(mc.player==null||mc.level==null||mc.getConnection()==null||mc.gameMode==null)return;
        try{
            check(!mc.isLocalServer()&&mc.getCurrentServer()!=null&&mc.getCurrentServer().ip.equals("127.0.0.1:25577"),"Marked loopback dedicated connection required");
            if(scene==null){scene=Path.of(System.getProperty("britannia.cannonRevisionScene"));report=mc.gameDirectory.toPath().resolve("cannon-c01-r1-native.json");check(!Files.exists(report),"Preserve original native report");Files.createDirectories(mc.gameDirectory.toPath().resolve("screenshots/cannon-c01-r1"));mc.options.pauseOnLostFocus=false;mc.options.fov().set(60);mc.getWindow().setTitle("UltimaCraft C01-R1 - "+mc.player.getGameProfile().getName());}
            if(++hello%40==1)mc.getConnection().sendCommand("cannonrevisionmulti hello");if(!Files.isRegularFile(scene))return;
            JsonObject fresh;try{fresh=JsonParser.parseString(Files.readString(scene)).getAsJsonObject();}catch(java.io.IOException|JsonParseException|IllegalStateException partial){return;}
            if(!fresh.getAsJsonObject("players").has(mc.player.getUUID().toString()))return;
            if(!fresh.get("status").getAsString().equals("RUNNING")){state=fresh;finish(mc,fresh.get("status").getAsString().equals("PASS"),fresh.get("reason").getAsString());return;}
            if(id!=fresh.get("id").getAsInt()){
                id=fresh.get("id").getAsInt();state=fresh;actor=fresh.getAsJsonObject("players").getAsJsonObject(mc.player.getUUID().toString());ticks=seen=settled=0;used=acked=capturing=closeFrame=wideFrame=wideRequested=followRequested=impactFrame=impactRequested=false;projectile=null;shot=null;samples=new JsonArray();drawn=new JsonObject();mc.options.hideGui=false;
                if(mc.screen!=null)mc.screen.onClose();
            }else state=fresh;
            check(++ticks<1700,"Native C01-R1 client stage timeout "+state.get("stage"));if(acked||capturing)return;
            var target=vector(actor.getAsJsonArray("target"));
            if(phase()!=4||projectile==null){mc.player.lookAt(EntityAnchorArgument.Anchor.EYES,target);mc.player.setOldPosAndRot();}
            if(ticks<15||mc.level.getGameTime()<state.get("executeAt").getAsLong())return;
            String action=actor.get("action").getAsString();
            if(action.equals("gallery")){
                mc.options.hideGui=true;var root=BlockPos.containing(vector(state.getAsJsonArray("root")));var facing=net.minecraft.core.Direction.byName(state.get("facing").getAsString());
                if(mc.player.position().distanceToSqr(vector(actor.getAsJsonArray("position")))>.0025||mc.gameRenderer.getMainCamera().getPosition().distanceTo(mc.player.getEyePosition())>.05)return;
                if(!(mc.level.getBlockEntity(root) instanceof CannonBlockEntity be)||be.aim().yaw()!=state.get("goal_yaw").getAsInt()||be.aim().pitch()!=state.get("goal_pitch").getAsInt()||drawn.size()==0)return;
                if(++settled<30)return;verifyDrawn(root,facing,be.aim());capture(mc,"gallery-"+state.get("stage").getAsString(),()->ack(mc));return;
            }
            if(!used){
                if(mc.player.position().distanceToSqr(vector(actor.getAsJsonArray("position")))>.04)return;
                check(BuiltInRegistries.ITEM.getKey(mc.player.getMainHandItem().getItem()).toString().equals(actor.get("main").getAsString()),"Native C01-R1 hands not synchronized");
                used=true;usedAt=ticks;
                if(!action.equals("observe")){var hit=mc.player.pick(mc.player.blockInteractionRange(),1,false);check(hit instanceof BlockHitResult b&&mc.level.getBlockState(b.getBlockPos()).is(CannonRegistry.CANNON.get()),"Actual cannon ray missed: "+hit);
                    mc.gameMode.useItemOn(mc.player,InteractionHand.MAIN_HAND,(BlockHitResult)hit);
                    if(action.equals("fire")){mc.gameMode.useItemOn(mc.player,InteractionHand.MAIN_HAND,(BlockHitResult)hit);if(guest(mc))mc.getConnection().sendCommand("cannonrevisionmulti camera "+id);}
                }
                return;
            }
            if(phase()==3){
                int yaw=state.get("goal_yaw").getAsInt(),pitch=state.get("goal_pitch").getAsInt();
                if(!guest(mc)){
                    if(ticks-usedAt<10)return;check(mc.screen instanceof CannonScreen&&mc.player.containerMenu instanceof CannonMenu,"Native aiming menu missing");var menu=(CannonMenu)mc.player.containerMenu;
                    if(menu.yaw()!=yaw||menu.pitch()!=pitch){settled=0;if(ticks%3==0){int button=menu.yaw()!=yaw?(yaw>menu.yaw()?0:1):(pitch>menu.pitch()?2:3);((Button)mc.screen.children().get(button)).onPress();}return;}
                    check(menu.stage()==3&&menu.charges()==4,"Client loaded status disagrees with server");
                }else{var be=mc.level.getBlockEntity(CannonRevisionMultiplayerFixture.ROOT);if(!(be instanceof CannonBlockEntity c)||!c.aim().equals(new CannonAim(yaw,pitch)))return;}
                if(++settled<15)return;
                if(!guest(mc)&&!closeFrame){capture(mc,"aim-controls",()->{closeFrame=true;mc.screen.onClose();ack(mc);});return;}
                ack(mc);return;
            }
            if(phase()!=4){if(ticks-usedAt>=15)ack(mc);return;}
            CannonballProjectile ball=null;for(var a:mc.level.entitiesForRendering())if(a instanceof CannonballProjectile b&&!b.isRemoved()){check(ball==null,"Multiple native projectile entities observed for one load");ball=b;}
            if(ball!=null){
                if(projectile==null)verifyDrawn(CannonRevisionMultiplayerFixture.ROOT,net.minecraft.core.Direction.NORTH,new CannonAim(state.get("goal_yaw").getAsInt(),state.get("goal_pitch").getAsInt()));
                if(projectile==null){projectile=ball.getUUID();shot=new JsonObject();shot.addProperty("stage",state.get("stage").getAsString());shot.addProperty("uuid",projectile.toString());shot.add("drawn_muzzle",drawn.deepCopy());events.add(shot);if(guest(mc))mc.getConnection().sendCommand("cannonrevisionmulti follow "+id);}
                check(projectile.equals(ball.getUUID()),"Client observed a second projectile UUID");seen++;
                var sample=new JsonObject();sample.addProperty("clientTick",mc.level.getGameTime());sample.add("center",CannonRevisionMultiplayerFixture.xyz(ball.center()));sample.add("velocity",CannonRevisionMultiplayerFixture.xyz(ball.getDeltaMovement()));samples.add(sample);shot.add("samples",samples);
                if(guest(mc)){
                    if(!mc.player.isSpectator())return;mc.options.hideGui=true;
                    if(closeFrame&&seen>=6&&!wideRequested){wideRequested=true;mc.getConnection().sendCommand("cannonrevisionmulti wide "+id);}
                    if(seen>=14&&!followRequested){followRequested=true;mc.getConnection().sendCommand("cannonrevisionmulti follow "+id);}
                    var look=seen<6||seen>=14?ball.center():new Vec3(CannonRevisionMultiplayerFixture.ROOT.getX()+1,CannonRevisionMultiplayerFixture.ROOT.getY()+10,CannonRevisionMultiplayerFixture.ROOT.getZ()-30);
                    mc.player.lookAt(EntityAnchorArgument.Anchor.EYES,look);mc.player.setOldPosAndRot();
                }
                if(seen>=3&&!closeFrame){capture(mc,guest(mc)?"ball-close":"muzzle-effects",()->closeFrame=true);return;}
                if(guest(mc)&&seen>=10&&!wideFrame){capture(mc,"ballistic-arc",()->{wideFrame=true;followRequested=true;mc.getConnection().sendCommand("cannonrevisionmulti follow "+id);});return;}
                save("RUNNING","");return;
            }
            if(projectile!=null){check(closeFrame&&(!guest(mc)||wideFrame),"Projectile resolved before mandatory flight frames");
                if(guest(mc)&&!impactFrame){
                    if(!state.has("spawn")||!state.getAsJsonObject("spawn").has("impact_center"))return;
                    var impact=vector(state.getAsJsonObject("spawn").getAsJsonArray("impact_center"));var eye=impact.add(2.5,1.5,2.5);
                    if(!impactRequested){impactRequested=true;mc.getConnection().sendCommand("cannonrevisionmulti impact "+id);return;}
                    mc.player.lookAt(EntityAnchorArgument.Anchor.EYES,impact);mc.player.setOldPosAndRot();
                    if(mc.player.getEyePosition().distanceTo(eye)>.05||mc.gameRenderer.getMainCamera().getPosition().distanceTo(eye)>.05)return;
                    capture(mc,"impact-intact-target",()->impactFrame=true);return;
                }
                shot.addProperty("removed_from_client",true);save("RUNNING","");ack(mc);}
        }catch(Exception failure){finish(mc,false,failure.toString());}
    }
    @SubscribeEvent public static void draw(GeoRenderEvent.Block.Post event){
        if(scene==null||done||state==null||!(event.getBlockEntity() instanceof CannonBlockEntity c))return;
        var root=id<galleryCount()&&state.has("root")?BlockPos.containing(vector(state.getAsJsonArray("root"))):CannonRevisionMultiplayerFixture.ROOT;if(!c.getBlockPos().equals(root))return;
        var pose=new JsonObject();for(String name:new String[]{"muzzle_socket","barrel_pitch_pivot"})event.getRenderer().getGeoModel().getBone(name).ifPresent(b->{var source=name.equals("muzzle_socket")?CannonModelSpace.MUZZLE:CannonModelSpace.PITCH_PIVOT;var v=b.getLocalSpaceMatrix().transformPosition(new org.joml.Vector3f((float)source.x/16,(float)source.y/16,(float)source.z/16));v.add(root.getX(),root.getY(),root.getZ());pose.add(name.equals("muzzle_socket")?"muzzle":"trunnion",CannonRevisionMultiplayerFixture.xyz(new Vec3(v.x,v.y,v.z)));
            if(name.equals("muzzle_socket")){var end=source.add(0,0,-16);var q=b.getLocalSpaceMatrix().transformPosition(new org.joml.Vector3f((float)end.x/16,(float)end.y/16,(float)end.z/16));q.add(root.getX(),root.getY(),root.getZ());pose.add("forward",CannonRevisionMultiplayerFixture.xyz(new Vec3(q.x-v.x,q.y-v.y,q.z-v.z).normalize()));}});
        pose.addProperty("yaw",c.aim().yaw());pose.addProperty("pitch",c.aim().pitch());drawn=pose;
    }
    static void verifyDrawn(net.minecraft.core.BlockPos root,net.minecraft.core.Direction facing,CannonAim aim){
        for(var entry:Map.of("muzzle",CannonModelSpace.muzzle(root,facing,aim.yaw(),aim.pitch()),"trunnion",CannonModelSpace.world(root,facing,CannonModelSpace.pose(CannonModelSpace.PITCH_PIVOT,aim.yaw(),aim.pitch())),"forward",CannonModelSpace.forward(facing,aim.yaw(),aim.pitch())).entrySet())check(drawn.has(entry.getKey())&&vector(drawn.getAsJsonArray(entry.getKey())).distanceTo(entry.getValue())<.01,"Native visible "+entry.getKey()+" differs from common transform");
    }
    static void ack(Minecraft mc){acked=true;save("RUNNING","");mc.getConnection().sendCommand("cannonrevisionmulti ack "+id);}
    static void capture(Minecraft mc,String label,Runnable after){
        capturing=true;pendingLabel=label;pendingAfter=after;
    }
    @SubscribeEvent public static void beforeFrame(net.neoforged.neoforge.client.event.RenderFrameEvent.Pre event){
        if(done||!"ball-close".equals(pendingLabel))return;var mc=Minecraft.getInstance();
        // Camera-only spectator control: interpolate the real entity exactly as the renderer does.
        // Server flight, paid inputs, authority and the projectile itself remain untouched.
        for(var entity:mc.level.entitiesForRendering())if(entity instanceof CannonballProjectile ball&&ball.getUUID().equals(projectile)&&!ball.isRemoved()){
            var center=ball.getPosition(event.getPartialTick().getGameTimeDeltaPartialTick(false)).add(0,CannonBallistics.RADIUS,0);var eye=center.add(1.6,.8,1.6);
            mc.player.setPos(eye.x,eye.y-mc.player.getEyeHeight(),eye.z);mc.player.lookAt(EntityAnchorArgument.Anchor.EYES,center);mc.player.setOldPosAndRot();return;
        }
    }
    @SubscribeEvent public static void rendered(net.neoforged.neoforge.client.event.RenderFrameEvent.Post event){
        if(done||pendingLabel==null)return;var mc=Minecraft.getInstance();
        try{String label=pendingLabel;var eye=mc.gameRenderer.getMainCamera().getPosition();var look=new Vec3(mc.gameRenderer.getMainCamera().getLookVector());Vec3 ballCenter=null;
            if(label.equals("ball-close")){
                CannonballProjectile ball=null;for(var entity:mc.level.entitiesForRendering())if(entity instanceof CannonballProjectile b&&b.getUUID().equals(projectile)&&!b.isRemoved())ball=b;
                check(ball!=null,"Projectile resolved before settled close capture");ballCenter=ball.getPosition(event.getPartialTick().getGameTimeDeltaPartialTick(false)).add(0,CannonBallistics.RADIUS,0);
                if(eye.distanceTo(ballCenter)>8||look.dot(ballCenter.subtract(eye).normalize())<.995){mc.player.lookAt(EntityAnchorArgument.Anchor.EYES,ballCenter);mc.player.setOldPosAndRot();return;}
            }
            if(label.equals("ballistic-arc")&&eye.distanceTo(new Vec3(CannonRevisionMultiplayerFixture.ROOT.getX()+32,CannonRevisionMultiplayerFixture.ROOT.getY()+24,CannonRevisionMultiplayerFixture.ROOT.getZ()-30))>.05)return;
            pendingLabel=null;var after=pendingAfter;pendingAfter=null;
        capturing=true;String name=String.format("%02d-%s.png",id,label);var row=new JsonObject();row.addProperty("stage",state.get("stage").getAsString());row.addProperty("kind","NATIVE_FRAMEBUFFER");row.addProperty("label",label);row.addProperty("png","screenshots/cannon-c01-r1/"+name);row.addProperty("clientTick",mc.level.getGameTime());row.add("drawn",drawn.deepCopy());row.add("camera_eye",CannonRevisionMultiplayerFixture.xyz(mc.gameRenderer.getMainCamera().getPosition()));row.add("camera_look",CannonRevisionMultiplayerFixture.xyz(new Vec3(mc.gameRenderer.getMainCamera().getLookVector())));if(id<galleryCount()){row.add("root",state.getAsJsonArray("root").deepCopy());row.addProperty("facing",state.get("facing").getAsString());}if(projectile!=null)row.addProperty("uuid",projectile.toString());
        row.addProperty("capture_source","RenderFrameEvent.Post main framebuffer");if(ballCenter!=null){row.add("rendered_projectile_center",CannonRevisionMultiplayerFixture.xyz(ballCenter));row.addProperty("camera_projectile_distance",eye.distanceTo(ballCenter));row.addProperty("camera_projectile_dot",look.dot(ballCenter.subtract(eye).normalize()));}
        Screenshot.grab(mc.gameDirectory,"cannon-c01-r1/"+name,mc.getMainRenderTarget(),ignored->mc.execute(()->{try{var file=mc.gameDirectory.toPath().resolve(row.get("png").getAsString());row.addProperty("sha256",HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(file))));events.add(row);capturing=false;after.run();save("RUNNING","");}catch(Exception failure){finish(mc,false,failure.toString());}}));
        }catch(Exception failure){finish(mc,false,failure.toString());}
    }
    static void save(String status,String why){if(report==null)return;try{var r=new JsonObject();r.addProperty("status",status);r.addProperty("reason",why);r.addProperty("client",Minecraft.getInstance().player.getGameProfile().getName());r.add("events",events);if(state!=null)r.add("serverState",state.deepCopy());Files.writeString(report,new GsonBuilder().setPrettyPrinting().create().toJson(r)+"\n");}catch(Exception failure){com.mojang.logging.LogUtils.getLogger().error("C01-R1 native report write failed",failure);}}
    static void finish(Minecraft mc,boolean pass,String why){if(done)return;done=true;save(pass?"ACQUIRED_PENDING_PIXEL_REVIEW":"FAILED",why);com.mojang.logging.LogUtils.getLogger().info("CANNON_C01_R1_NATIVE {} {}",pass,why);mc.stop();}
}
