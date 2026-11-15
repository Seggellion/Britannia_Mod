package com.seggellion.britannia_mod.gametest;

import com.google.gson.*;
import com.seggellion.britannia_mod.cannon.*;
import com.seggellion.britannia_mod.cannon.client.CannonScreen;
import java.nio.file.*;
import java.util.*;
import net.minecraft.client.*;
import net.minecraft.client.gui.components.Button;
import net.minecraft.commands.arguments.EntityAnchorArgument;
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
public final class CannonFiringMultiplayerDriver {
    static Path scene,report;static JsonObject state,actor,drawn=new JsonObject();static final JsonArray events=new JsonArray();
    static int id=-1,ticks,hello,usedAt,seen,settled;static boolean used,acked,capturing,done,closeFrame,wideFrame,wideRequested,followRequested,impactFrame,impactRequested;
    static UUID projectile;static JsonObject shot;static JsonArray samples;
    static void check(boolean v,String message){if(!v)throw new IllegalStateException(message);}
    static Vec3 vector(JsonArray a){return new Vec3(a.get(0).getAsDouble(),a.get(1).getAsDouble(),a.get(2).getAsDouble());}
    static boolean guest(Minecraft mc){return mc.player.getGameProfile().getName().equals("ApplianceGuest");}
    @SubscribeEvent public static void tick(ClientTickEvent.Post event){
        if(FMLLoader.isProduction()||!Boolean.getBoolean("britannia.cannonFiringPreview")||done)return;var mc=Minecraft.getInstance();if(mc.player==null||mc.level==null||mc.getConnection()==null||mc.gameMode==null)return;
        try{
            check(!mc.isLocalServer()&&mc.getCurrentServer()!=null&&mc.getCurrentServer().ip.equals("127.0.0.1:25577"),"Marked loopback dedicated connection required");
            if(scene==null){scene=Path.of(System.getProperty("britannia.cannonFiringScene"));report=mc.gameDirectory.toPath().resolve("cannon-c05-native.json");check(!Files.exists(report),"Preserve original native report");Files.createDirectories(mc.gameDirectory.toPath().resolve("screenshots/cannon-c05"));mc.options.pauseOnLostFocus=false;mc.options.fov().set(60);mc.getWindow().setTitle("UltimaCraft C05 - "+mc.player.getGameProfile().getName());}
            if(++hello%40==1)mc.getConnection().sendCommand("cannonmulti hello");if(!Files.isRegularFile(scene))return;
            JsonObject fresh;try{fresh=JsonParser.parseString(Files.readString(scene)).getAsJsonObject();}catch(java.io.IOException|JsonParseException|IllegalStateException partial){return;}
            if(!fresh.getAsJsonObject("players").has(mc.player.getUUID().toString()))return;
            if(!fresh.get("status").getAsString().equals("RUNNING")){state=fresh;finish(mc,fresh.get("status").getAsString().equals("PASS"),fresh.get("reason").getAsString());return;}
            if(id!=fresh.get("id").getAsInt()){
                id=fresh.get("id").getAsInt();state=fresh;actor=fresh.getAsJsonObject("players").getAsJsonObject(mc.player.getUUID().toString());ticks=seen=settled=0;used=acked=capturing=closeFrame=wideFrame=wideRequested=followRequested=impactFrame=impactRequested=false;projectile=null;shot=null;samples=new JsonArray();drawn=new JsonObject();mc.options.hideGui=false;
                if(mc.screen!=null)mc.screen.onClose();
            }else state=fresh;
            check(++ticks<1700,"Native C05 client stage timeout "+state.get("stage"));if(acked||capturing)return;
            var target=vector(actor.getAsJsonArray("target"));
            if(id%5!=4||projectile==null){mc.player.lookAt(EntityAnchorArgument.Anchor.EYES,target);mc.player.setOldPosAndRot();}
            if(ticks<15||mc.level.getGameTime()<state.get("executeAt").getAsLong())return;
            String action=actor.get("action").getAsString();
            if(!used){
                if(mc.player.position().distanceToSqr(vector(actor.getAsJsonArray("position")))>.04)return;
                check(BuiltInRegistries.ITEM.getKey(mc.player.getMainHandItem().getItem()).toString().equals(actor.get("main").getAsString()),"Native C05 hands not synchronized");
                used=true;usedAt=ticks;
                if(!action.equals("observe")){var hit=mc.player.pick(mc.player.blockInteractionRange(),1,false);check(hit instanceof BlockHitResult b&&mc.level.getBlockState(b.getBlockPos()).is(CannonRegistry.CANNON.get()),"Actual cannon ray missed: "+hit);
                    mc.gameMode.useItemOn(mc.player,InteractionHand.MAIN_HAND,(BlockHitResult)hit);
                    if(action.equals("fire")){mc.gameMode.useItemOn(mc.player,InteractionHand.MAIN_HAND,(BlockHitResult)hit);if(guest(mc))mc.getConnection().sendCommand("cannonmulti camera "+id);}
                }
                return;
            }
            if(id%5==3){
                int yaw=state.get("goal_yaw").getAsInt(),pitch=state.get("goal_pitch").getAsInt();
                if(!guest(mc)){
                    if(ticks-usedAt<10)return;check(mc.screen instanceof CannonScreen&&mc.player.containerMenu instanceof CannonMenu,"Native aiming menu missing");var menu=(CannonMenu)mc.player.containerMenu;
                    if(menu.yaw()!=yaw||menu.pitch()!=pitch){settled=0;if(ticks%3==0){int button=menu.yaw()!=yaw?(yaw>menu.yaw()?0:1):(pitch>menu.pitch()?2:3);((Button)mc.screen.children().get(button)).onPress();}return;}
                    check(menu.stage()==3&&menu.charges()==4,"Client loaded status disagrees with server");
                }else{var be=mc.level.getBlockEntity(CannonFiringMultiplayerFixture.ROOT);if(!(be instanceof CannonBlockEntity c)||!c.aim().equals(new CannonAim(yaw,pitch)))return;}
                if(++settled<15)return;
                if(!guest(mc)&&!closeFrame){capture(mc,"aim-controls",()->{closeFrame=true;mc.screen.onClose();ack(mc);});return;}
                ack(mc);return;
            }
            if(id%5!=4){if(ticks-usedAt>=15)ack(mc);return;}
            CannonballProjectile ball=null;for(var a:mc.level.entitiesForRendering())if(a instanceof CannonballProjectile b&&!b.isRemoved()){check(ball==null,"Multiple native projectile entities observed for one load");ball=b;}
            if(ball!=null){
                if(projectile==null){projectile=ball.getUUID();shot=new JsonObject();shot.addProperty("stage",state.get("stage").getAsString());shot.addProperty("uuid",projectile.toString());shot.add("drawn_muzzle",drawn.deepCopy());events.add(shot);if(guest(mc))mc.getConnection().sendCommand("cannonmulti follow "+id);}
                check(projectile.equals(ball.getUUID()),"Client observed a second projectile UUID");seen++;
                var sample=new JsonObject();sample.addProperty("clientTick",mc.level.getGameTime());sample.add("center",CannonFiringMultiplayerFixture.xyz(ball.center()));sample.add("velocity",CannonFiringMultiplayerFixture.xyz(ball.getDeltaMovement()));samples.add(sample);shot.add("samples",samples);
                if(guest(mc)){
                    if(!mc.player.isSpectator())return;mc.options.hideGui=true;
                    if(seen>=6&&!wideRequested){wideRequested=true;mc.getConnection().sendCommand("cannonmulti wide "+id);}
                    if(seen>=14&&!followRequested){followRequested=true;mc.getConnection().sendCommand("cannonmulti follow "+id);}
                    var look=seen<6||seen>=14?ball.center():new Vec3(CannonFiringMultiplayerFixture.ROOT.getX()+1,CannonFiringMultiplayerFixture.ROOT.getY()+10,CannonFiringMultiplayerFixture.ROOT.getZ()-30);
                    mc.player.lookAt(EntityAnchorArgument.Anchor.EYES,look);mc.player.setOldPosAndRot();
                }
                if(seen>=3&&!closeFrame){capture(mc,guest(mc)?"ball-close":"muzzle-effects",()->closeFrame=true);return;}
                if(guest(mc)&&seen>=10&&!wideFrame){capture(mc,"ballistic-arc",()->{wideFrame=true;followRequested=true;mc.getConnection().sendCommand("cannonmulti follow "+id);});return;}
                save("RUNNING","");return;
            }
            if(projectile!=null){check(closeFrame&&(!guest(mc)||wideFrame),"Projectile resolved before mandatory flight frames");
                if(guest(mc)&&!impactFrame){
                    if(!state.has("spawn")||!state.getAsJsonObject("spawn").has("impact_center"))return;
                    var impact=vector(state.getAsJsonObject("spawn").getAsJsonArray("impact_center"));var eye=impact.add(2.5,1.5,2.5);
                    if(!impactRequested){impactRequested=true;mc.getConnection().sendCommand("cannonmulti impact "+id);return;}
                    mc.player.lookAt(EntityAnchorArgument.Anchor.EYES,impact);mc.player.setOldPosAndRot();
                    if(mc.player.getEyePosition().distanceTo(eye)>.05||mc.gameRenderer.getMainCamera().getPosition().distanceTo(eye)>.05)return;
                    capture(mc,"impact-intact-target",()->impactFrame=true);return;
                }
                shot.addProperty("removed_from_client",true);save("RUNNING","");ack(mc);}
        }catch(Exception failure){finish(mc,false,failure.toString());}
    }
    @SubscribeEvent public static void draw(GeoRenderEvent.Block.Post event){
        if(scene==null||done||!(event.getBlockEntity() instanceof CannonBlockEntity c)||!c.getBlockPos().equals(CannonFiringMultiplayerFixture.ROOT))return;
        event.getRenderer().getGeoModel().getBone("muzzle_socket").ifPresent(b->{var s=CannonModelSpace.MUZZLE;var v=b.getLocalSpaceMatrix().transformPosition(new org.joml.Vector3f((float)s.x/16,(float)s.y/16,(float)s.z/16));v.add(c.getBlockPos().getX(),c.getBlockPos().getY(),c.getBlockPos().getZ());var a=new JsonArray();a.add(v.x);a.add(v.y);a.add(v.z);drawn=new JsonObject();drawn.add("muzzle",a);drawn.addProperty("yaw",c.aim().yaw());drawn.addProperty("pitch",c.aim().pitch());});
    }
    static void ack(Minecraft mc){acked=true;save("RUNNING","");mc.getConnection().sendCommand("cannonmulti ack "+id);}
    static void capture(Minecraft mc,String label,Runnable after){
        capturing=true;String name=String.format("%02d-%s.png",id,label);var row=new JsonObject();row.addProperty("stage",state.get("stage").getAsString());row.addProperty("kind","NATIVE_FRAMEBUFFER");row.addProperty("label",label);row.addProperty("png","screenshots/cannon-c05/"+name);row.addProperty("clientTick",mc.level.getGameTime());if(projectile!=null)row.addProperty("uuid",projectile.toString());
        Screenshot.grab(mc.gameDirectory,"cannon-c05/"+name,mc.getMainRenderTarget(),ignored->mc.execute(()->{try{var file=mc.gameDirectory.toPath().resolve(row.get("png").getAsString());row.addProperty("sha256",HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(file))));events.add(row);capturing=false;after.run();save("RUNNING","");}catch(Exception failure){finish(mc,false,failure.toString());}}));
    }
    static void save(String status,String why){if(report==null)return;try{var r=new JsonObject();r.addProperty("status",status);r.addProperty("reason",why);r.addProperty("client",Minecraft.getInstance().player.getGameProfile().getName());r.add("events",events);if(state!=null)r.add("serverState",state.deepCopy());Files.writeString(report,new GsonBuilder().setPrettyPrinting().create().toJson(r)+"\n");}catch(Exception failure){com.mojang.logging.LogUtils.getLogger().error("C05 native report write failed",failure);}}
    static void finish(Minecraft mc,boolean pass,String why){if(done)return;done=true;save(pass?"ACQUIRED_PENDING_PIXEL_REVIEW":"FAILED",why);com.mojang.logging.LogUtils.getLogger().info("CANNON_C05_NATIVE {} {}",pass,why);mc.stop();}
}
