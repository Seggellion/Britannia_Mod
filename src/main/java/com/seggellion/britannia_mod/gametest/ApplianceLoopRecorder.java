package com.seggellion.britannia_mod.gametest;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.logging.LogUtils;
import com.seggellion.britannia_mod.BritanniaMod;
import com.seggellion.britannia_mod.appliance.ApplianceBlockEntity;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import org.slf4j.Logger;
import org.lwjgl.system.MemoryUtil;

/** Native framebuffer sequence only. Encoding and aesthetic/loop review remain separate work. */
@EventBusSubscriber(modid = BritanniaMod.MODID, value = Dist.CLIENT)
public final class ApplianceLoopRecorder {
    private static final Logger LOG = LogUtils.getLogger();
    private static final int FRAMES = 160;
    private static final long MIN_SPAN_TICKS = 256;
    private static final long MIN_SPAN_NANOS = 12_800_000_000L;
    private static final long DEADLINE_NANOS = 20_000_000_000L;
    private static final byte[] PNG = {(byte)137,80,78,71,13,10,26,10};
    private static Recording active;
    static Path lastDirectory;
    static boolean lastSucceeded;

    static void begin(Minecraft mc,int slot) throws Exception {
        require(active==null,"Another loop is already active");
        lastSucceeded=false;active=new Recording(mc,slot);lastDirectory=active.directory;
    }
    static boolean recording(){return active!=null;}

    private ApplianceLoopRecorder() {}

    @SubscribeEvent
    public static void commands(RegisterClientCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("applianceloop")
                .then(Commands.argument("slot", IntegerArgumentType.integer(0,3)).executes(c -> {
                    if (active != null) { message("A native loop recording is already active."); return 0; }
                    try {
                        begin(Minecraft.getInstance(), IntegerArgumentType.getInteger(c,"slot"));
                        message("Native loop recording armed; keep this camera fixed and run no other capture: " + active.directory);
                        return 1;
                    } catch (Exception ex) { message("Native loop recording refused: " + ex); LOG.error("APPLIANCE_LOOP start refused",ex); return 0; }
                })));
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        Recording recording = active;
        if (recording == null) return;
        try { recording.tick(); } catch (Exception ex) { recording.finish(false, ex.toString()); }
    }

    @SubscribeEvent
    public static void rendered(RenderFrameEvent.Post event) {
        Recording recording = active;
        if (recording == null || !recording.requested) return;
        try { recording.capture(event.getPartialTick().getGameTimeDeltaPartialTick(false)); }
        catch (Exception ex) { recording.finish(false, ex.toString()); }
    }

    private static boolean allowed(Minecraft mc) {
        return mc.player != null && mc.level != null && mc.getConnection() != null
                && mc.isLocalServer() && mc.getSingleplayerServer() != null
                && !mc.getSingleplayerServer().isPublished()
                && mc.getSingleplayerServer().getWorldData().getLevelName().startsWith("Appliance")
                && mc.level.dimension() == Level.OVERWORLD;
    }

    private record View(Vec3 pos, float yaw, float pitch, String type) {
        static View now(Minecraft mc) { var camera=mc.gameRenderer.getMainCamera(); return new View(camera.getPosition(),camera.getYRot(),camera.getXRot(),mc.options.getCameraType().name()); }
        boolean same(View other) { return pos.distanceToSqr(other.pos)<1e-8 && angle(yaw,other.yaw)<.001 && Math.abs(pitch-other.pitch)<.001 && type.equals(other.type); }
        JsonObject json() { JsonObject row=new JsonObject(); row.addProperty("x",pos.x);row.addProperty("y",pos.y);row.addProperty("z",pos.z);row.addProperty("yaw",yaw);row.addProperty("pitch",pitch);row.addProperty("camera_type",type);return row; }
    }

    private static final class Recording {
        final Minecraft mc;
        final ClientLevel level;
        final String world;
        final UUID owner;
        final UUID installation;
        final BlockPos root;
        final int slot;
        final int band;
        final int width, height;
        final int fov;
        final Path screenshots;
        final Path directory;
        final String folder;
        final boolean oldHideGui;
        final boolean oldPauseOnLostFocus;
        final Map<Path,Long> otherManifests;
        final JsonObject manifest=new JsonObject();
        final JsonArray frames=new JsonArray();
        final Set<Long> capturedTicks=new HashSet<>();
        final Set<String> pngHashes=new HashSet<>();
        final List<String> packs;
        View view;
        int startupTicks;
        int busyTicks;
        int repeatedRenderTicks;
        long deadlineStarted;
        long firstCaptureNanos;
        long firstGameTick=-1;
        long lastGameTick=-1;
        long lastCaptureNanos;
        long requestGameTime;
        long requestNanos;
        String requestUtc;
        boolean requested;
        boolean pending;
        boolean finished;

        Recording(Minecraft mc,int slot) throws Exception {
            require(allowed(mc),"Use an unpublished local singleplayer Applianceâ€¦ Overworld");
            this.mc=mc;this.slot=slot;level=mc.level;owner=mc.player.getUUID();
            world=mc.getSingleplayerServer().getWorldData().getLevelName();
            Path fixture=mc.getSingleplayerServer().getWorldPath(LevelResource.ROOT).resolve("appliance-fixture.json");
            require(Files.isRegularFile(fixture)&&Files.size(fixture)<256*1024,"Missing/oversized prepared fixture metadata");
            byte[] raw=Files.readAllBytes(fixture);JsonObject metadata=JsonParser.parseString(new String(raw,StandardCharsets.UTF_8)).getAsJsonObject();
            require(metadata.get("fixture_schema").getAsInt()==1&&world.equals(metadata.get("world").getAsString())
                    &&"minecraft:overworld".equals(metadata.get("dimension").getAsString())&&owner.toString().equals(metadata.get("fixture_owner").getAsString()),"Fixture identity mismatch");
            JsonObject row=null;for(var entry:metadata.getAsJsonArray("slots"))if(entry.getAsJsonObject().get("slot").getAsInt()==slot)row=entry.getAsJsonObject();
            require(row!=null&&row.get("installed").getAsBoolean()&&row.get("geometry_version").getAsInt()>=3
                    &&"COMMITTED".equals(row.get("status").getAsString())&&!row.get("dirty").getAsBoolean(),"Slot is not a reconciled geometry3 installation");
            root=parsePos(row.get("root").getAsString());installation=UUID.fromString(row.get("installation_uuid").getAsString());
            ApplianceBlockEntity data=controller();band=data.fireLevel();require(band>0&&data.effectsBurning(),"Client root is not actually burning");
            width=mc.getMainRenderTarget().width;height=mc.getMainRenderTarget().height;
            fov=mc.options.fov().get();
            packs=List.copyOf(mc.getResourcePackRepository().getSelectedIds());
            screenshots=mc.gameDirectory.toPath().toAbsolutePath().normalize().resolve("screenshots");
            folder="appliance-loop-"+UUID.randomUUID();directory=screenshots.resolve(folder).normalize();
            require(directory.startsWith(screenshots)&&!Files.exists(directory),"Output must be a fresh screenshot child");
            oldHideGui=mc.options.hideGui;oldPauseOnLostFocus=mc.options.pauseOnLostFocus;
            otherManifests=manifests(screenshots,null);
            manifest.addProperty("schema",1);manifest.addProperty("status","armed");manifest.addProperty("created_utc",Instant.now().toString());
            manifest.addProperty("capture_source","Native Minecraft Screenshot.grab main framebuffer after RenderFrameEvent.Post; no generated/software render");
            manifest.addProperty("world",world);manifest.addProperty("dimension","minecraft:overworld");manifest.addProperty("player_uuid",owner.toString());
            manifest.addProperty("slot",slot);manifest.addProperty("installation_uuid",installation.toString());manifest.addProperty("root",root.toShortString());manifest.addProperty("stable_fire_band",band);
            manifest.addProperty("fixture_sha256",hash(raw));manifest.add("initial_fixture",metadata.deepCopy());
            manifest.addProperty("runtime_code_location",String.valueOf(ApplianceLoopRecorder.class.getProtectionDomain().getCodeSource().getLocation()));
            manifest.add("build_properties",buildProperties());manifest.add("resources",resources(mc));manifest.add("graphics",graphics());
            manifest.addProperty("target_png_frames",FRAMES);manifest.addProperty("minimum_game_tick_span",MIN_SPAN_TICKS);manifest.addProperty("minimum_wall_seconds",12.8);manifest.addProperty("deadline_seconds",20);
            manifest.addProperty("cadence_scope","At most one requested PNG per client tick and one outstanding screenshot callback; slow captures skip opportunities without a backlog. Actual frame timestamps define cadence; no constant FPS claim.");
            manifest.addProperty("phase_scope","128-tick procedural behavioral period plus64 source frames at one atlas tick/frame; measured world tick span is recorded, not an inferred atlas phase. Two-loop/temporal aesthetic acceptance requires native frame/video review.");
            manifest.addProperty("concurrency_scope","Operator must keep appliancecapture/other recorders stopped; own concurrent commands refuse. Changed external running manifests suppress option restoration.");
            manifest.addProperty("native_visual_acceptance",false);manifest.add("frames",frames);
            Files.createDirectories(directory);Files.write(directory.resolve("initial-fixture.json"),raw,StandardOpenOption.CREATE_NEW);
            save();mc.options.hideGui=true;mc.options.pauseOnLostFocus=false;
        }

        void tick() throws Exception {
            verify();
            if (++startupTicks<=5) return; // Invoking chat closes; no frame is captured from it.
            require(mc.screen==null&&!mc.isPaused(),"Screen/pause interrupted loop recording");
            long now=System.nanoTime();if(deadlineStarted==0)deadlineStarted=now;
            require(now-deadlineStarted<=DEADLINE_NANOS,"Native loop recording exceeded 20 seconds");
            if(view==null){view=View.now(mc);manifest.add("fixed_camera",view.json());}
            require(view.same(View.now(mc)),"Camera moved during recording");
            if(pending||requested){busyTicks++;return;}
            if(level.getGameTime()<=lastGameTick){repeatedRenderTicks++;return;}
            // Distribute every frame across both periods. A fast burst followed by a delayed
            // final frame would span two loops without actually recording the second one.
            if(firstGameTick>=0){
                long targetTicks=(frames.size()*MIN_SPAN_TICKS+FRAMES-2)/(FRAMES-1);
                long targetNanos=frames.size()*MIN_SPAN_NANOS/(FRAMES-1);
                if(level.getGameTime()-firstGameTick<targetTicks||now-firstCaptureNanos<targetNanos)return;
            }
            requested=true;requestGameTime=level.getGameTime();requestNanos=now;requestUtc=Instant.now().toString();
        }

        void capture(float partialTick) throws Exception {
            verify();require(mc.screen==null&&!mc.isPaused(),"Screen/pause reached framebuffer capture");
            require(view!=null&&view.same(View.now(mc)),"Camera changed before framebuffer capture");
            long gameTick=level.getGameTime(),now=System.nanoTime();
            requested=false;
            if(capturedTicks.contains(gameTick)){repeatedRenderTicks++;return;}
            require(now-deadlineStarted<=DEADLINE_NANOS,"Frame capture exceeded deadline");
            if(firstGameTick<0){firstGameTick=gameTick;firstCaptureNanos=now;}
            String filename=String.format(Locale.ROOT,"frame-%04d.png",frames.size()+1);
            Path png=directory.resolve(filename);require(!Files.exists(png),"Refusing to overwrite a frame");
            JsonObject frame=new JsonObject();frame.addProperty("png",filename);frame.addProperty("index",frames.size()+1);
            frame.addProperty("requested_utc",requestUtc);frame.addProperty("capture_utc",Instant.now().toString());
            frame.addProperty("request_client_game_time",requestGameTime);frame.addProperty("rendered_client_game_time",gameTick);
            frame.addProperty("rendered_partial_tick",partialTick);frame.addProperty("capture_monotonic_nanos_from_start",now-deadlineStarted);
            frame.addProperty("request_to_capture_nanos",now-requestNanos);frame.addProperty("reported_render_fps",mc.getFps());
            frame.add("camera",View.now(mc).json());pending=true;
            Screenshot.grab(mc.gameDirectory,folder+"/"+filename,mc.getMainRenderTarget(),result->mc.execute(()->saved(png,frame,result,gameTick,now)));
        }

        void saved(Path png,JsonObject frame,Component result,long gameTick,long captureNanos) {
            if(finished||active!=this)return;
            try{
                verify();require(Files.isRegularFile(png)&&Files.size(png)>24&&Files.size(png)<64L*1024*1024,"Screenshot canceled/failed/redirected: "+result.getString());
                byte[] bytes=Files.readAllBytes(png);for(int i=0;i<PNG.length;i++)require(bytes[i]==PNG[i],"Non-PNG screenshot");
                ByteBuffer dimensions=ByteBuffer.wrap(bytes,16,8);require(dimensions.getInt()==width&&dimensions.getInt()==height,"Framebuffer PNG dimensions changed");
                String digest=hash(bytes);pngHashes.add(digest);capturedTicks.add(gameTick);lastGameTick=gameTick;lastCaptureNanos=captureNanos;
                frame.addProperty("png_sha256",digest);frame.addProperty("png_bytes",bytes.length);frame.addProperty("callback_utc",Instant.now().toString());
                frame.addProperty("callback_monotonic_nanos_from_start",System.nanoTime()-deadlineStarted);frame.addProperty("native_screenshot_callback",result.getString());
                frames.add(frame);pending=false;save();LOG.info("APPLIANCE_LOOP_FRAME {}",png);
                if(frames.size()==FRAMES){
                    require(capturedTicks.size()==FRAMES&&lastGameTick-firstGameTick>=MIN_SPAN_TICKS&&lastCaptureNanos-firstCaptureNanos>=MIN_SPAN_NANOS,"Captured sequence did not satisfy frame/tick/wall spans");
                    require(System.nanoTime()-deadlineStarted<=DEADLINE_NANOS,"Final callback exceeded20-second deadline");
                    finish(true,"160 timestamped native PNGs captured; video/contact-sheet and loop aesthetics remain unreviewed");
                }
            }catch(Exception ex){finish(false,"Native framebuffer save/verification failed: "+ex);}
        }

        ApplianceBlockEntity controller(){
            require(level.getChunkSource().getChunk(root.getX()>>4,root.getZ()>>4,ChunkStatus.FULL,false)!=null,"Client root chunk unloaded");
            require(level.getBlockEntity(root) instanceof ApplianceBlockEntity,"Client root controller missing");
            ApplianceBlockEntity data=(ApplianceBlockEntity)level.getBlockEntity(root);
            require(installation.equals(data.installationId)&&data.geometryVersion>=3&&!data.invalidFuel,"Client installation identity/version changed");return data;
        }

        void verify(){
            require(!finished&&allowed(mc)&&mc.level==level&&owner.equals(mc.player.getUUID())&&world.equals(mc.getSingleplayerServer().getWorldData().getLevelName()),"World/player/dimension changed");
            ApplianceBlockEntity data=controller();double units=data.predictedFuelUnits(0);
            require(data.effectsBurning()&&data.fireLevel()==band&&Double.isFinite(units)&&units>0&&Math.max(1,(int)Math.ceil(com.seggellion.britannia_mod.appliance.ApplianceHeat.intensityForUnits(units)))==band,"Burning state/band changed");
            require(mc.getMainRenderTarget().width==width&&mc.getMainRenderTarget().height==height,"Framebuffer size changed");
            require(mc.options.fov().get()==fov,"Field of view changed");
            require(mc.options.hideGui&&!mc.options.pauseOnLostFocus,"Recorder-owned display options changed");
            require(packs.equals(List.copyOf(mc.getResourcePackRepository().getSelectedIds())),"Resource packs changed");
        }

        JsonObject graphics(){
            JsonObject row=new JsonObject();row.addProperty("framebuffer_width",width);row.addProperty("framebuffer_height",height);
            row.addProperty("graphics",mc.options.graphicsMode().get().toString());row.addProperty("particles",mc.options.particles().get().toString());row.addProperty("render_distance_chunks",mc.options.renderDistance().get());
            row.addProperty("fov",mc.options.fov().get());row.addProperty("gamma",mc.options.gamma().get());row.addProperty("hide_gui_before",oldHideGui);row.addProperty("pause_on_lost_focus_before",oldPauseOnLostFocus);
            JsonArray selected=new JsonArray();packs.forEach(selected::add);row.add("resource_packs",selected);return row;
        }

        void save() throws Exception {Files.writeString(directory.resolve("manifest.json"),json(manifest),StandardOpenOption.CREATE,StandardOpenOption.TRUNCATE_EXISTING);}

        void finish(boolean complete,String reason){
            if(finished)return;finished=true;requested=false;
            manifest.addProperty("status",complete?"captured-awaiting-native-loop-review":"failed");manifest.addProperty("reason",reason);manifest.addProperty("finished_utc",Instant.now().toString());
            manifest.addProperty("completed_frames",frames.size());manifest.addProperty("distinct_captured_game_ticks",capturedTicks.size());manifest.addProperty("distinct_png_sha256",pngHashes.size());
            manifest.addProperty("first_rendered_game_tick",firstGameTick);manifest.addProperty("last_rendered_game_tick",lastGameTick);manifest.addProperty("rendered_game_tick_span",firstGameTick<0?0:lastGameTick-firstGameTick);
            manifest.addProperty("captured_wall_span_seconds",firstCaptureNanos==0?0:Math.max(0,lastCaptureNanos-firstCaptureNanos)/1e9);
            manifest.addProperty("total_recording_wall_seconds",deadlineStarted==0?0:(System.nanoTime()-deadlineStarted)/1e9);manifest.addProperty("skipped_busy_client_ticks",busyTicks);manifest.addProperty("skipped_duplicate_game_ticks",repeatedRenderTicks);
            manifest.addProperty("pending_write_at_finish",pending);
            boolean another=false;
            try{
                for(var entry:manifests(screenshots,directory).entrySet())if(!entry.getValue().equals(otherManifests.get(entry.getKey()))){
                    JsonObject changed=JsonParser.parseString(Files.readString(entry.getKey())).getAsJsonObject();
                    if(changed.has("status")&&changed.get("status").getAsString().equals("running"))another=true;
                }
            }catch(Exception ex){another=true;manifest.addProperty("option_restore_check_failure",ex.toString());}
            manifest.addProperty("other_active_capture_detected",another);
            if(another){complete=false;reason="Other capture activity/unknown option ownership detected; "+reason;manifest.addProperty("status","failed");manifest.addProperty("reason",reason);}
            if(!another){if(mc.options.hideGui)mc.options.hideGui=oldHideGui;if(!mc.options.pauseOnLostFocus)mc.options.pauseOnLostFocus=oldPauseOnLostFocus;}
            manifest.addProperty("options_restored_if_owned",!another);
            lastSucceeded=complete;
            try{save();}catch(Exception ex){LOG.error("APPLIANCE_LOOP unable to save manifest {}",directory,ex);}
            message("Native loop "+(complete?"captured":"failed")+": "+reason+"; "+directory);active=null;
        }
    }

    private static JsonObject resources(Minecraft mc) throws Exception {
        Path ancestor=mc.gameDirectory.toPath().toAbsolutePath().normalize(),source=null;
        for(int i=0;i<8&&ancestor!=null;i++,ancestor=ancestor.getParent())if(Files.isRegularFile(ancestor.resolve("content/appliances/generated-manifest.json"))){source=ancestor;break;}
        require(source!=null,"Cannot locate source resource manifests");
        JsonObject merged=new JsonObject(),result=new JsonObject();JsonArray manifests=new JsonArray();
        for(String name:List.of("content/appliances/generated-manifest.json","content/appliances/corrective/generated-manifest.json","content/appliances/polish/generated-manifest.json")){
            Path path=source.resolve(name);require(Files.isRegularFile(path)&&Files.size(path)<2*1024*1024,"Missing/oversized source manifest");byte[] bytes=Files.readAllBytes(path);
            JsonObject row=new JsonObject();row.addProperty("path",path.toString());row.addProperty("sha256",hash(bytes));manifests.add(row);
            JsonParser.parseString(new String(bytes,StandardCharsets.UTF_8)).getAsJsonObject().entrySet().forEach(e->merged.add(e.getKey(),e.getValue()));
        }
        String prefix="src/main/resources/assets/britannia_mod/";int checked=0;
        for(var entry:merged.entrySet())if(entry.getKey().startsWith(prefix)){
            String path=entry.getKey().substring(prefix.length());var resource=mc.getResourceManager().getResource(ResourceLocation.fromNamespaceAndPath("britannia_mod",path));
            require(resource.isPresent(),"Missing native resource "+path);try(InputStream in=resource.get().open()){require(hash(in.readAllBytes()).equals(entry.getValue().getAsString()),"Native resource differs from source manifest: "+path);}checked++;
        }
        JsonArray strips=new JsonArray();
        for(String name:List.of("fire","fire_depth")){
            String path="textures/block/appliance/"+name+".png";var resource=mc.getResourceManager().getResource(ResourceLocation.fromNamespaceAndPath("britannia_mod",path));
            require(resource.isPresent(),"Missing fire strip");byte[] bytes;try(InputStream in=resource.get().open()){bytes=in.readAllBytes();}
            JsonObject strip=new JsonObject();strip.addProperty("resource",path);strip.addProperty("png_sha256",hash(bytes));
            JsonArray hashes=new JsonArray();Set<String> distinct=new HashSet<>();
            // NativeImage.read(byte[]) copies the entire encoded strip onto LWJGL's
            // small thread-local stack. These retained strips exceed that stack.
            ByteBuffer encoded = MemoryUtil.memAlloc(bytes.length);
            try {
              encoded.put(bytes).flip();
              try(NativeImage image=NativeImage.read(encoded)){
                require(image.getWidth()==64&&image.getHeight()==4096,"Expected original64x64x64 fire strip");
                for(int frame=0;frame<64;frame++){
                    MessageDigest digest=MessageDigest.getInstance("SHA-256");
                    for(int y=0;y<64;y++)for(int x=0;x<64;x++){int pixel=image.getPixelRGBA(x,frame*64+y);digest.update((byte)pixel);digest.update((byte)(pixel>>8));digest.update((byte)(pixel>>16));digest.update((byte)(pixel>>24));}
                    String hash=HexFormat.of().formatHex(digest.digest());hashes.add(hash);distinct.add(hash);
                }
              }
            } finally { MemoryUtil.memFree(encoded); }
            require(distinct.size()==64,"Fire source strip does not contain64 distinct frames");
            strip.addProperty("frame_hash_format","SHA256 of row-major top-to-bottom RGBA bytes; NativeImage packed pixel low byte first");strip.addProperty("distinct_source_frames",distinct.size());strip.add("frame_rgba_sha256",hashes);strips.add(strip);
        }
        result.add("source_manifests",manifests);result.addProperty("resolved_native_resources_checked",checked);result.addProperty("resolved_resource_mismatches",0);result.add("original_fire_strips",strips);return result;
    }

    private static JsonObject buildProperties() throws Exception {
        Properties properties=new Properties();try(InputStream in=ApplianceLoopRecorder.class.getResourceAsStream("/britannia_mod_build.properties")){require(in!=null,"Missing runtime build identity");properties.load(in);}
        require(properties.containsKey("git.head")&&properties.containsKey("git.dirty"),"Incomplete build identity");JsonObject result=new JsonObject();properties.stringPropertyNames().forEach(k->result.addProperty(k,properties.getProperty(k)));return result;
    }
    private static Map<Path,Long> manifests(Path screenshots,Path excluded) throws Exception {
        Map<Path,Long> result=new HashMap<>();if(!Files.isDirectory(screenshots))return result;
        try(var paths=Files.list(screenshots)){var iterator=paths.iterator();int count=0;while(iterator.hasNext()){
            Path child=iterator.next();require(++count<=1024,"Screenshot inventory too large for bounded capture guard");
            if(child.equals(excluded)||!child.getFileName().toString().startsWith("appliance-"))continue;
            Path file=child.resolve("manifest.json");if(Files.isRegularFile(file)&&Files.size(file)<2*1024*1024)result.put(file,Files.getLastModifiedTime(file).toMillis());
        }}return result;
    }
    private static BlockPos parsePos(String value){String[] parts=value.split(",");require(parts.length==3,"Malformed root position");return new BlockPos(Integer.parseInt(parts[0].trim()),Integer.parseInt(parts[1].trim()),Integer.parseInt(parts[2].trim()));}
    private static double angle(float a,float b){return Math.abs(((a-b)%360+540)%360-180);}
    private static String hash(byte[] bytes)throws Exception{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));}
    private static String json(JsonObject value){return new GsonBuilder().setPrettyPrinting().create().toJson(value)+"\n";}
    private static void require(boolean condition,String message){if(!condition)throw new IllegalStateException(message);}
    private static void message(String text){LOG.info("APPLIANCE_LOOP {}",text);Minecraft mc=Minecraft.getInstance();if(mc.player!=null)mc.player.sendSystemMessage(Component.literal(text));}
}
