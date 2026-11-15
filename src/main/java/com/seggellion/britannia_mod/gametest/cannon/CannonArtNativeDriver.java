package com.seggellion.britannia_mod.gametest.cannon;

import com.google.gson.*;
import com.seggellion.britannia_mod.cannon.CannonModelSpace;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import software.bernie.geckolib.event.GeoRenderEvent;

/** Opt-in marked offline art gallery, following the existing native appliance fixture pattern. */
@EventBusSubscriber(modid="britannia_mod",value=Dist.CLIENT)
public final class CannonArtNativeDriver {
    record Scene(String label,int slot,Vec3 camera,double yaw,double pitch) {}
    private static final List<Direction> FACINGS=List.of(Direction.NORTH,Direction.EAST,Direction.SOUTH,Direction.WEST);
    private static final List<Scene> SCENES=new ArrayList<>();
    private static final JsonArray FRAMES=new JsonArray();
    private static final org.slf4j.Logger LOG=com.mojang.logging.LogUtils.getLogger();
    private static boolean started,finished,capturing,advance,reload;
    private static int ready,index,age;
    private static Path report;
    private static JsonObject drawn=new JsonObject();
    private static long drawnAt;
    private CannonArtNativeDriver() {}
    static BlockPos root(int slot) {return new BlockPos(15+32*slot,120,15);}
    static void require(boolean ok,String reason) {if(!ok)throw new IllegalStateException(reason);}
    static <T>T server(Minecraft mc,Supplier<T> action) {
        var result=new AtomicReference<T>();mc.getSingleplayerServer().executeBlocking(()->result.set(action.get()));return result.get();
    }
    static ServerPlayer player(Minecraft mc) {return mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());}

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        if(!CannonArtPreview.enabled()||finished)return;
        var mc=Minecraft.getInstance();
        if(mc.player==null||mc.level==null||mc.screen!=null||mc.getSingleplayerServer()==null)return;
        try {
            if(!started) {
                if(++ready<40)return;
                require(mc.isLocalServer()&&!mc.getSingleplayerServer().isPublished(),"Offline unpublished art world required");
                Path world=mc.getSingleplayerServer().getWorldPath(LevelResource.ROOT);
                var marker=JsonParser.parseString(Files.readString(world.resolve("cannon-art-fixture.json"))).getAsJsonObject();
                require(mc.getSingleplayerServer().getWorldData().getLevelName().equals("Appliance Cannon C01"),"C01 named world required");
                require(marker.get("scope").getAsString().equals("cannon-c01-art-only"),"C01 marker required");
                reload=marker.has("reload")&&marker.get("reload").getAsBoolean();
                report=mc.gameDirectory.toPath().resolve(reload?"cannon-art-reload.json":"cannon-art-native.json");
                require(!Files.exists(report),"Preserve previous art report before rerun");
                started=true;mc.options.pauseOnLostFocus=false;mc.options.hideGui=true;mc.options.fov().set(60);
                Files.createDirectories(mc.gameDirectory.toPath().resolve("screenshots/cannon-c01"));
                server(mc,()->{prepare(mc);return true;});
                scenes();setup(mc);save("RUNNING","");return;
            }
            if(capturing)return;
            if(advance) {advance=false;if(++index>=SCENES.size()){finish(mc,true,"");return;}setup(mc);return;}
            require(++age<1200,"Art scene timed out: "+SCENES.get(index).label);
            Scene scene=SCENES.get(index);
            // Join/respawn look packets can override the initial server look-at.
            // Keep the disposable gallery camera aligned locally and let it settle.
            Vec3 target=CannonModelSpace.world(root(scene.slot),FACINGS.get(scene.slot),new Vec3(0,17,1));
            mc.player.lookAt(EntityAnchorArgument.Anchor.EYES,target);mc.player.setOldPosAndRot();
            if(age<100)return;
            var camera=mc.gameRenderer.getMainCamera();
            Vec3 eye=CannonModelSpace.world(root(scene.slot),FACINGS.get(scene.slot),scene.camera);
            Vec3 look=new Vec3(camera.getLookVector());
            if(camera.getPosition().distanceTo(eye)>.05||look.dot(target.subtract(eye).normalize())<.999)return;
            if(!(mc.level.getBlockEntity(root(scene.slot)) instanceof CannonArtPreview.Controller c)
                    ||c.yaw()!=scene.yaw||c.elevation()!=scene.pitch||drawn.size()==0||System.nanoTime()-drawnAt>2_000_000_000L)return;
            var expected=CannonModelSpace.muzzle(root(scene.slot),FACINGS.get(scene.slot),scene.yaw,scene.pitch);
            var xyz=drawn.getAsJsonArray("muzzle");Vec3 actual=new Vec3(xyz.get(0).getAsDouble(),xyz.get(1).getAsDouble(),xyz.get(2).getAsDouble());
            require(actual.distanceTo(expected)<.01,"Drawn muzzle differs from common transform: "+actual+" expected "+expected);
            capture(mc,c);
        } catch(Throwable failure) {LOG.error("CANNON_C01 native failure",failure);finish(mc,false,failure.toString());}
    }

    static void prepare(Minecraft mc) {
        ServerPlayer p=player(mc);var level=p.serverLevel();p.setGameMode(GameType.SPECTATOR);
        level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false,mc.getSingleplayerServer());
        level.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false,mc.getSingleplayerServer());level.setDayTime(6000);
        for(int i=0;i<4;i++) {
            var r=root(i);level.getChunk(r);
            if(reload) {
                require(level.getBlockEntity(r) instanceof CannonArtPreview.Controller,"Reload art anchor missing");
                var c=(CannonArtPreview.Controller)level.getBlockEntity(r);
                require(c.yaw()==(i==0?8:0)&&c.elevation()==(i==0?30:0),"Persisted native pose differs");
                continue;
            }
            for(int x=-5;x<=6;x++)for(int z=-5;z<=6;z++)for(int y=-1;y<=4;y++) {
                var pos=r.offset(x,y,z);
                require(level.getBlockState(pos).isAir()&&level.getBlockEntity(pos)==null,"Fresh fixture sky required: "+pos);
            }
        }
        if(reload)return;
        for(int i=0;i<4;i++) {
            var r=root(i);
            for(int x=-5;x<=6;x++)for(int z=-5;z<=6;z++)level.setBlock(r.offset(x,-1,z),Blocks.SMOOTH_STONE.defaultBlockState(),Block.UPDATE_ALL);
            level.setBlock(r,CannonArtPreview.block.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,FACINGS.get(i)),Block.UPDATE_ALL);
        }
    }
    static void scenes() {
        if(reload) {SCENES.add(new Scene("reload-pose",0,new Vec3(60,53,-70),8,30));return;}
        SCENES.add(new Scene("front",0,new Vec3(0,28,-80),0,0));
        SCENES.add(new Scene("side",0,new Vec3(-85,35,4),0,0));
        SCENES.add(new Scene("top",0,new Vec3(.1,125,4.1),0,0));
        for(int i=0;i<4;i++)SCENES.add(new Scene("isometric-"+FACINGS.get(i).getName(),i,new Vec3(60,53,-70),0,0));
        SCENES.add(new Scene("yaw-minus-8",0,new Vec3(60,53,-70),-8,0));
        SCENES.add(new Scene("yaw-plus-8",0,new Vec3(60,53,-70),8,0));
        SCENES.add(new Scene("elevated-side",0,new Vec3(-85,42,4),8,30));
        SCENES.add(new Scene("elevated-isometric",0,new Vec3(60,53,-70),8,30));
    }
    static void setup(Minecraft mc) {
        age=0;drawn=new JsonObject();Scene s=SCENES.get(index);
        server(mc,()->{
            var p=player(mc);var c=(CannonArtPreview.Controller)p.serverLevel().getBlockEntity(root(s.slot));c.setArtPose(s.yaw,s.pitch);
            Vec3 eye=CannonModelSpace.world(root(s.slot),FACINGS.get(s.slot),s.camera);
            Vec3 target=CannonModelSpace.world(root(s.slot),FACINGS.get(s.slot),new Vec3(0,17,1));
            p.teleportTo(eye.x,eye.y-p.getEyeHeight(),eye.z);p.lookAt(EntityAnchorArgument.Anchor.EYES,target);p.setOldPosAndRot();return true;
        });
    }
    @SubscribeEvent public static void draw(GeoRenderEvent.Block.Post event) {
        if(!started||finished||!(event.getBlockEntity() instanceof CannonArtPreview.Controller c)
                ||!c.getBlockPos().equals(root(SCENES.get(index).slot)))return;
        var pose=new JsonObject();
        for(String name:new String[]{"muzzle_socket","barrel_pitch_pivot"})event.getRenderer().getGeoModel().getBone(name).ifPresent(b->{
            // GeckoLib tracks the transformed model origin, not this bone's pivot.
            var socket=name.equals("muzzle_socket")?CannonModelSpace.MUZZLE:CannonModelSpace.PITCH_PIVOT;
            // 4.6.6's world-space accessor post-translates the root (rotating it).
            // The actual block-local render matrix plus the unrotated root is the world pose.
            var p=b.getLocalSpaceMatrix().transformPosition(new org.joml.Vector3f((float)(socket.x/16),(float)(socket.y/16),(float)(socket.z/16)));
            p.add(c.getBlockPos().getX(),c.getBlockPos().getY(),c.getBlockPos().getZ());
            var xyz=new JsonArray();xyz.add(p.x);xyz.add(p.y);xyz.add(p.z);
            pose.add(name.equals("muzzle_socket")?"muzzle":"trunnion",xyz);
        });
        drawn=pose;drawnAt=System.nanoTime();
    }
    static void capture(Minecraft mc,CannonArtPreview.Controller c) throws Exception {
        capturing=true;Scene scene=SCENES.get(index);String filename=(reload?"reload-":"")+String.format("%02d-%s.png",index,scene.label);
        var row=new JsonObject();row.addProperty("label",scene.label);row.addProperty("facing",FACINGS.get(scene.slot).getName());
        row.addProperty("yaw",c.yaw());row.addProperty("elevation",c.elevation());row.add("actual_drawn_sockets",drawn.deepCopy());
        var camera=mc.gameRenderer.getMainCamera();var cameraJson=new JsonObject();
        for(var entry:Map.of("eye",camera.getPosition(),"look",new Vec3(camera.getLookVector())).entrySet()) {
            var xyz=new JsonArray();xyz.add(entry.getValue().x);xyz.add(entry.getValue().y);xyz.add(entry.getValue().z);cameraJson.add(entry.getKey(),xyz);
        }
        row.add("actual_camera",cameraJson);row.addProperty("settled_ticks",age);
        row.addProperty("width",mc.getMainRenderTarget().width);row.addProperty("height",mc.getMainRenderTarget().height);
        row.addProperty("png","screenshots/cannon-c01/"+filename);row.addProperty("scope","Controlled C01 art anchor; no gameplay placement/collision claim");
        Screenshot.grab(mc.gameDirectory,"cannon-c01/"+filename,mc.getMainRenderTarget(),message->mc.execute(()->{
            try {
                var path=mc.gameDirectory.toPath().resolve("screenshots/cannon-c01/"+filename);require(Files.isRegularFile(path),"Framebuffer missing");
                row.addProperty("sha256",HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(path))));
                FRAMES.add(row);save("RUNNING","");capturing=false;advance=true;
            } catch(Exception failure) {finish(mc,false,failure.toString());}
        }));
    }
    static void save(String status,String reason) {
        if(report==null)return;
        try {var data=new JsonObject();data.addProperty("status",status);data.addProperty("reason",reason);data.addProperty("reload",reload);
            data.addProperty("scope","Real development-client GeoBlockRenderer/framebuffers; marked offline disposable fixture, no gameplay or retail package qualification");
            data.add("frames",FRAMES);Files.writeString(report,new GsonBuilder().setPrettyPrinting().create().toJson(data)+"\n");
        } catch(Exception failure) {LOG.error("Cannot write cannon art report",failure);}
    }
    static void finish(Minecraft mc,boolean success,String why) {
        if(finished)return;finished=true;save(success?"ACQUIRED_PENDING_PIXEL_REVIEW":"FAILED",why);
        LOG.info("CANNON_C01_NATIVE {} {}",success,why);mc.stop();
    }
}
