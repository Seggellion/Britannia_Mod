package com.seggellion.britannia_mod.gametest;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import com.seggellion.britannia_mod.BritanniaMod;
import com.seggellion.britannia_mod.appliance.ApplianceDeedItem;
import com.seggellion.britannia_mod.appliance.ApplianceFuel;
import com.seggellion.britannia_mod.appliance.ApplianceHeat;
import com.seggellion.britannia_mod.appliance.ApplianceRegistry;
import com.seggellion.britannia_mod.block.entity.AdaptiveRoofBlockEntity;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.slf4j.Logger;

/** Opt-in disposable-world driver. The entire gametest package is excluded from production jars. */
@EventBusSubscriber(modid = BritanniaMod.MODID, value = Dist.CLIENT)
public final class ApplianceCorrectiveDriver {
    private static final Logger LOG = LogUtils.getLogger();
    private static final String MODE = System.getProperty("britannia.applianceCorrectiveMode", "");
    private static final int SETTLE_TICKS = 35;
    private static final int TIMEOUT_TICKS = 1200;
    private static final long TIMEOUT_NANOS = 60_000_000_000L;
    private static final List<String> GESTURES = List.of("deed","kindling","flint","kindling","kindling","kindling","kindling","kindling","kindling","kindling","kindling","kindling","refuse","empty","flint","axe");
    private static Run active;
    private static boolean started;
    private static int readyTicks;

    private ApplianceCorrectiveDriver() {}

    @SubscribeEvent
    public static void register(net.neoforged.neoforge.client.event.RegisterClientCommandsEvent event){
        event.getDispatcher().register(net.minecraft.commands.Commands.literal("appliancewire").executes(c->{
            Minecraft mc=Minecraft.getInstance();
            if(!MODE.equals("wire")||!allowed(mc)||active!=null&&!active.finished)return 0;
            try{started=true;active=new Run(mc);return 1;}
            catch(Exception ex){LOG.error("APPLIANCE_CORRECTIVE_DRIVER manual restart refused",ex);return 0;}
        }));
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (!List.of("corrective", "correctiveall", "wire").contains(MODE)) return;
        Minecraft mc = Minecraft.getInstance();
        if (active == null) {
            if (started || !allowed(mc) || mc.screen != null || mc.isPaused()) { readyTicks = 0; return; }
            if (++readyTicks < 40) return;
            started = true;
            try { active = new Run(mc); }
            catch (Exception ex) { LOG.error("APPLIANCE_CORRECTIVE_DRIVER preparation failed", ex); return; }
        }
        try { active.tick(); }
        catch (Exception ex) { active.finish(false, ex.toString()); }
    }

    private static boolean allowed(Minecraft mc) {
        return mc.level != null && mc.player != null && mc.gameMode != null && mc.getConnection() != null
                && mc.isLocalServer() && mc.getSingleplayerServer() != null
                && !mc.getSingleplayerServer().isPublished()
                && mc.getSingleplayerServer().getWorldData().getLevelName().startsWith("Appliance")
                && mc.level.dimension() == Level.OVERWORLD;
    }

    private enum Phase { INITIAL_STATUS, PREPARE_REMOVAL, ARM, AIM, PICK, AFTER_USE, OBSERVE, INSTALL, CAPTURE,
        SHOT_VIEW, SHOT_CAMERA, SHOT_SAVED, DECAY_VIEW, DECAY_CAMERA, DECAY }

    private record Snapshot(JsonObject value, String hash) {}

    private static final class Run {
        final Minecraft mc;
        final ClientLevel level;
        final String world;
        final UUID owner;
        final Path fixtureFile;
        final Path output;
        final boolean oldShift;
        final boolean oldPauseOnLostFocus;
        final JsonObject report = new JsonObject();
        final JsonArray events = new JsonArray();
        final Map<BlockPos, String> originals = new LinkedHashMap<>();
        Phase phase = Phase.INITIAL_STATUS;
        int phaseTicks;
        long phaseStarted;
        long previousServerTime;
        int gestureIndex;
        int tinderAdded;
        boolean expectedBurning;
        String installation;
        JsonObject armed;
        BlockPos root;
        Direction facing;
        JsonObject useEvent;
        boolean finished;
        boolean handedOff;
        final boolean oldHideGui;
        final Path shots;
        int shotPose,decayIndex=-1;
        boolean shotSaved;
        String shotError;
        String shotLabel;
        JsonObject shotEvent;
        static final int[] DECAY_TARGETS={18000,10800,6000,1200,0};

        Run(Minecraft mc) throws Exception {
            this.mc = mc;
            level = mc.level;
            owner = mc.player.getUUID();
            world = mc.getSingleplayerServer().getWorldData().getLevelName();
            fixtureFile = mc.getSingleplayerServer().getWorldPath(LevelResource.ROOT).resolve("appliance-fixture.json");
            output = mc.gameDirectory.toPath().toAbsolutePath().normalize()
                    .resolve((MODE.equals("wire") ? "appliance-wire-" : "appliance-corrective-driver-") + UUID.randomUUID() + ".json");
            oldShift = mc.options.keyShift.isDown();
            oldPauseOnLostFocus = mc.options.pauseOnLostFocus;
            oldHideGui=mc.options.hideGui;
            shots=mc.gameDirectory.toPath().resolve("screenshots").resolve(output.getFileName().toString().replace(".json",""));
            if(MODE.equals("wire"))Files.createDirectories(shots);
            report.addProperty("schema", 1);
            report.addProperty("mode", MODE);
            report.addProperty("status", "running");
            report.addProperty("started_utc", Instant.now().toString());
            report.addProperty("world", world);
            report.addProperty("dimension", "minecraft:overworld");
            report.addProperty("player_uuid", owner.toString());
            report.addProperty("runtime_code_location", String.valueOf(ApplianceCorrectiveDriver.class.getProtectionDomain().getCodeSource().getLocation()));
            report.addProperty("interaction_api", "LocalPlayer.pick + MultiPlayerGameMode.useItemOn(MAIN_HAND); ClientPacketListener.sendCommand for fixture preparation/status only");
            report.addProperty("qualification_scope", "Live local client/native packet path, not OS mouse automation or a remote/dedicated observer qualification");
            report.addProperty("action_timeout_seconds", 60);
            report.addProperty("settle_client_ticks", SETTLE_TICKS);
            Properties build = new Properties();
            try (InputStream in = ApplianceCorrectiveDriver.class.getResourceAsStream("/britannia_mod_build.properties")) {
                require(in != null, "Missing runtime build properties"); build.load(in);
            }
            JsonObject identity = new JsonObject();
            build.stringPropertyNames().forEach(k -> identity.addProperty(k, build.getProperty(k)));
            report.add("runtime_build_properties", identity);
            report.add("events", events);
            Files.writeString(output, json(report), StandardOpenOption.CREATE_NEW);
            try {
                change(Phase.INITIAL_STATUS);
                command("appliancefixture status", "initial-status");
                mc.options.pauseOnLostFocus = false;
                mc.options.keyShift.setDown(false);
            } catch (Exception ex) {
                finish(false, "Preparation refused: " + ex);
                throw ex;
            }
        }

        void tick() throws Exception {
            if (finished) return;
            require(allowed(mc) && mc.level == level && owner.equals(mc.player.getUUID())
                    && world.equals(mc.getSingleplayerServer().getWorldData().getLevelName()),
                    "World/player/dimension changed; driver stopped");
            require(mc.screen == null && !mc.isPaused(), "Screen/pause interrupted client qualification");
            phaseTicks++;
            require(phaseTicks <= TIMEOUT_TICKS && System.nanoTime()-phaseStarted <= TIMEOUT_NANOS,
                    "Timed out in " + phase + " for " + (gestureIndex < GESTURES.size() ? GESTURES.get(gestureIndex) : MODE));
            switch (phase) {
                case INITIAL_STATUS -> {
                    Snapshot snapshot = acknowledged("status -1", SETTLE_TICKS);
                    if (snapshot == null) return;
                    report.add("initial_fixture", snapshot.value.deepCopy());
                    JsonObject row = row(snapshot.value);
                    root = parsePos(row.get("root").getAsString());
                    facing = Direction.byName(row.get("facing").getAsString());
                    require(facing != null && facing.getAxis().isHorizontal(), "Unknown fixture facing");
                    if (!MODE.equals("wire")) {
                        change(Phase.INSTALL); command("appliancefixture install", "capture-install");
                    } else if (row.get("installed").getAsBoolean()) {
                        change(Phase.PREPARE_REMOVAL); command("appliancefixture redeed 0", "preparation-only-owner-removal");
                    } else prepareWire(snapshot);
                }
                case PREPARE_REMOVAL -> {
                    Snapshot snapshot = acknowledged("redeed 0", SETTLE_TICKS);
                    if (snapshot == null) return;
                    require(!row(snapshot.value).get("installed").getAsBoolean(), "Preparatory owner removal did not remove slot0");
                    prepareWire(snapshot);
                }
                case ARM -> {
                    Snapshot snapshot = acknowledged("arm 0 " + armedGesture(), SETTLE_TICKS);
                    if (snapshot == null) return;
                    require(snapshot.value.has("armed_gesture")
                            && armedGesture().equals(snapshot.value.get("armed_gesture").getAsString()), "Fixture did not publish the armed gesture");
                    armed = snapshot.value.deepCopy();
                    verifyHand();
                    require(mc.gameMode.getPlayerMode() == GameType.ADVENTURE, "Wire fixture must use ordinary Adventure mode");
                    mc.options.keyShift.setDown(gesture().equals("empty"));
                    change(Phase.AIM);
                }
                case AIM -> {
                    if (phaseTicks < 3) return;
                    Vec3 target = armedHit();
                    Vec3 eye = mc.player.getEyePosition(1);
                    double x = target.x-eye.x, y = target.y-eye.y, z = target.z-eye.z;
                    mc.player.setYRot((float)(Math.toDegrees(Math.atan2(z, x))-90));
                    mc.player.setXRot((float)-Math.toDegrees(Math.atan2(y, Math.hypot(x,z))));
                    // Two subsequent LocalPlayer ticks send the real rotation/shift transitions.
                    change(Phase.PICK);
                }
                case PICK -> {
                    if (phaseTicks < 3) return;
                    verifyHand();
                    require(mc.player.isShiftKeyDown() == gesture().equals("empty"), "Client shift-key transition was not applied");
                    HitResult picked = mc.player.pick(mc.player.blockInteractionRange(), 1, false);
                    require(picked instanceof BlockHitResult && picked.getType() == HitResult.Type.BLOCK, "Actual client ray did not hit a block");
                    BlockHitResult hit = (BlockHitResult)picked;
                    BlockPos expected = parsePos(armed.get("armed_pos").getAsString());
                    Direction face = Direction.byName(armed.get("armed_face").getAsString());
                    require(expected.equals(hit.getBlockPos()) && face == hit.getDirection()
                            && hit.getLocation().distanceTo(armedHit()) < .2, "Actual client ray differs from the armed block/face/hit");
                    useEvent = event("native-client-use");
                    useEvent.addProperty("gesture", gesture());
                    useEvent.addProperty("gesture_index", gestureIndex);
                    useEvent.add("client_hand_before", hand());
                    useEvent.addProperty("actual_pick_pos", hit.getBlockPos().toShortString());
                    useEvent.addProperty("actual_pick_face", hit.getDirection().getName());
                    useEvent.addProperty("actual_pick_location", hit.getLocation().toString());
                    useEvent.addProperty("shift_down", mc.player.isShiftKeyDown());
                    // This compact fuel pass reuses the separately qualified motion evidence.
                    InteractionResult result = mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, hit);
                    useEvent.addProperty("client_result", result.toString());
                    useEvent.addProperty("result_scope", "Client return only; server outcome still pending status acknowledgment");
                    events.add(useEvent);
                    save();
                    change(Phase.AFTER_USE);
                }
                case AFTER_USE -> {
                    if (phaseTicks >= 1) mc.options.keyShift.setDown(false);
                    if(ApplianceTransitionRecorder.recording())return;
                    if(useEvent.has("transition_manifest"))require(ApplianceTransitionRecorder.lastSucceeded,"Native action transition recording failed");
                    if (phaseTicks < SETTLE_TICKS) return;
                    change(Phase.OBSERVE); command("appliancefixture status", "observe-native-use");
                }
                case OBSERVE -> {
                    Snapshot snapshot = acknowledged("status -1", SETTLE_TICKS);
                    if (snapshot == null) return;
                    verifyOutcome(snapshot);
                    useEvent.add("server_observation", snapshot.value.deepCopy());
                    useEvent.addProperty("fixture_sha256", snapshot.hash);
                    useEvent.add("client_hand_after", hand());
                    useEvent.addProperty("verified", true);
                    useEvent.addProperty("verified_utc", Instant.now().toString());
                    save();
                    if(MODE.equals("wire")&&(gestureIndex==2||gestureIndex==6||gestureIndex==11||gestureIndex==12)){shotEvent=useEvent;startShots("use-"+gestureIndex+"-"+gesture());}
                    else advanceGesture();
                }
                case SHOT_VIEW -> {
                    Snapshot snapshot=acknowledged("view 0 "+(shotPose==0?"front":"cap"),SETTLE_TICKS);
                    if(snapshot==null)return;
                    if(shotPose==0){
                        require(facing==Direction.NORTH,"Fixed polish capture currently requires the north-facing disposable scene");
                        double y=root.getY()+.9;
                        double pitch=-Math.toDegrees(Math.atan2(root.getY()+1.7-(y+mc.player.getEyeHeight()),5.2));
                        command(String.format(java.util.Locale.ROOT,"tp @s %.5f %.5f %.5f 0 %.5f",root.getX()+.5,y,root.getZ()-4.2,pitch),"fixed-stoking-camera");
                    }
                    change(Phase.SHOT_CAMERA);
                }
                case SHOT_CAMERA -> {
                    if(phaseTicks<SETTLE_TICKS)return;
                    mc.options.hideGui=true;shotSaved=false;shotError=null;
                    String filename=shotLabel+"-"+(shotPose==0?"front":"smoke")+".png";
                    Path png=shots.resolve(filename);require(!Files.exists(png),"Refusing to overwrite native stoking evidence");
                    JsonObject frame=event("native-framebuffer");frame.addProperty("path",png.toAbsolutePath().toString());
                    frame.addProperty("camera",mc.gameRenderer.getMainCamera().getPosition().toString());
                    frame.addProperty("yaw",mc.player.getYRot());frame.addProperty("pitch",mc.player.getXRot());
                    frame.addProperty("framebuffer_width",mc.getMainRenderTarget().width);frame.addProperty("framebuffer_height",mc.getMainRenderTarget().height);
                    String relative=shots.getFileName()+"/"+filename;
                    change(Phase.SHOT_SAVED);
                    Screenshot.grab(mc.gameDirectory,relative,mc.getMainRenderTarget(),result->mc.execute(()->{
                        try{require(Files.isRegularFile(png),"Native screenshot callback failed: "+result.getString());frame.addProperty("sha256",hash(Files.readAllBytes(png)));
                            if(!shotEvent.has("native_frames"))shotEvent.add("native_frames",new JsonArray());
                            shotEvent.getAsJsonArray("native_frames").add(frame);shotSaved=true;save();
                        }catch(Exception ex){shotError=ex.toString();}
                    }));
                }
                case SHOT_SAVED -> {
                    require(shotError==null,"Screenshot failed: "+shotError);if(!shotSaved)return;
                    if(++shotPose<2){change(Phase.SHOT_VIEW);command("appliancefixture view 0 cap","matching-smoke-camera");return;}
                    mc.options.hideGui=oldHideGui;
                    // Exact timer boundaries are controlled tests, separate from ordinary client uses.
                    advanceGesture();
                }
                case DECAY -> {
                    if(ApplianceTransitionRecorder.recording())return;
                    require(ApplianceTransitionRecorder.lastSucceeded,"Native controlled decay recording failed");
                    Snapshot snapshot=acknowledged("decay 0 "+shotLabel,SETTLE_TICKS);if(snapshot==null)return;
                    JsonObject row=row(snapshot.value);long remaining=row.get("remaining_active_ticks").getAsLong();
                    int expected=remaining==0?0:(int)Math.ceil(remaining/2400.0);
                    require(row.get("fire_level").getAsInt()==expected&&remaining<=DECAY_TARGETS[decayIndex],"Controlled production decay disagrees with normalized stage");
                    shotEvent.add("server_after",snapshot.value.deepCopy());shotEvent.addProperty("remaining_after",remaining);
                    startShots("decay-"+decayIndex+"-stage"+expected);
                }
                case DECAY_VIEW -> {
                    if(acknowledged("view 0 front",SETTLE_TICKS)==null)return;
                    double y=root.getY()+.9;
                    double pitch=-Math.toDegrees(Math.atan2(root.getY()+1.7-(y+mc.player.getEyeHeight()),5.2));
                    command(String.format(java.util.Locale.ROOT,"tp @s %.5f %.5f %.5f 0 %.5f",root.getX()+.5,y,root.getZ()-4.2,pitch),"fixed-decay-camera");change(Phase.DECAY_CAMERA);
                }
                case DECAY_CAMERA -> {
                    if(phaseTicks<SETTLE_TICKS)return;
                    var entity=mc.level.getBlockEntity(root);
                    require(entity instanceof com.seggellion.britannia_mod.appliance.ApplianceBlockEntity,"Decay controller missing");
                    long remaining=Math.round(((com.seggellion.britannia_mod.appliance.ApplianceBlockEntity)entity).predictedFuelUnits(0)*ApplianceFuel.TICKS_PER_TINDER);
                    int consume=(int)Math.max(1,remaining-DECAY_TARGETS[decayIndex]);
                    shotEvent=event("controlled-production-decay");shotEvent.addProperty("scope","Accelerated actual fuel.tick consumption; no wall-clock duration claim");
                    shotEvent.addProperty("requested_ticks",consume);shotEvent.addProperty("target_remaining",DECAY_TARGETS[decayIndex]);events.add(shotEvent);
                    ApplianceTransitionRecorder.begin(mc,shots.resolve("transition-decay-"+decayIndex),shotEvent);
                    shotLabel=Integer.toString(consume);change(Phase.DECAY);command("appliancefixture decay 0 "+consume,"controlled-production-decay");
                }
                case INSTALL -> {
                    Snapshot snapshot = acknowledged("install -1", 80);
                    if (snapshot == null) return;
                    for (var value : snapshot.value.getAsJsonArray("slots")) {
                        JsonObject row = value.getAsJsonObject();
                        require(row.get("installed").getAsBoolean(),
                                "Corrective capture requires four available installations; the suite upgrades selected legacy slots through normal owner removal/replacement");
                    }
                    report.add("capture_start_fixture", snapshot.value.deepCopy());
                    change(Phase.CAPTURE);
                    // The capture suite must save/own the original options itself; do not
                    // restore the driver's options over the suite after its synchronous start.
                    mc.options.pauseOnLostFocus = oldPauseOnLostFocus;
                    mc.options.keyShift.setDown(oldShift);
                    command("appliancecapture " + MODE, "launch-client-capture");
                    handedOff = true;
                }
                case CAPTURE -> finish(true, "Capture command dispatched through client command handler; gallery completion/visual review are separate");
            }
        }

        void prepareWire(Snapshot snapshot) throws Exception {
            require(!row(snapshot.value).get("installed").getAsBoolean(), "Deed test must start without an installation");
            // 5 x 6 x 12 cells plus their supporting layer: fixed fixture bounds, no inventory serialization.
            for (int y=-1; y<12; y++) for (int z=-2; z<4; z++) for (int x=-2; x<3; x++) {
                BlockPos pos = root.relative(facing.getClockWise(), x).relative(facing.getOpposite(), z).above(y);
                originals.put(pos, fingerprint(pos));
            }
            report.addProperty("restoration_sample_cells", originals.size());
            report.addProperty("restoration_scope", "390 fixed fixture cells: exact client blockstate strings, BE class identity, and recognized adaptive-roof BottomTexture only");
            report.addProperty("initial_client_construction_sha256", hash(json(fingerprints()).getBytes(StandardCharsets.UTF_8)));
            report.add("pre_deed_fixture", snapshot.value.deepCopy());
            arm();
        }

        void arm() throws Exception {
            change(Phase.ARM);
            command("appliancefixture arm 0 " + armedGesture(), "arm-native-use");
        }

        void advanceGesture()throws Exception{
            if(++gestureIndex==GESTURES.size()){finish(true,"Sixteen actual client uses: one/five/ten kindling stages, eleventh refusal, extinguish/relight and exact construction restoration; compact native frames/smoke");return;}
            arm();
        }
        void startShots(String label)throws Exception{
            mc.options.hideGui=true;
            shotLabel=label;shotPose=0;change(Phase.SHOT_VIEW);command("appliancefixture view 0 front","native-stoking-evidence-camera");
        }
        void beginDecay()throws Exception{
            decayIndex++;mc.options.hideGui=true;change(Phase.DECAY_VIEW);command("appliancefixture view 0 front","prepare-fixed-decay-camera");
        }

        String gesture() { return GESTURES.get(gestureIndex); }
        String armedGesture() { return gesture().equals("refuse") ? "kindling" : gesture(); }

        void verifyHand() {
            ItemStack held = mc.player.getMainHandItem();
            boolean matches = switch (gesture()) {
                case "deed" -> held.getItem() instanceof ApplianceDeedItem;
                case "kindling", "refuse" -> held.is(ApplianceRegistry.TINDER.get());
                case "flint" -> held.is(Items.FLINT_AND_STEEL);
                case "axe" -> held.getItem() instanceof AxeItem;
                default -> held.isEmpty();
            };
            require(matches && mc.player.getOffhandItem().isEmpty(), "Armed client hand/offhand differs from gesture");
            if (!gesture().equals("empty")) require(held.getCount() == 1, "Wire arm must equip exactly one item");
        }

        void verifyOutcome(Snapshot snapshot) throws Exception {
            JsonObject row = row(snapshot.value);
            if (gesture().equals("axe")) {
                require(!row.get("installed").getAsBoolean(), "Native owner axe did not remove the entry");
                JsonArray differences = new JsonArray();
                for (var entry : originals.entrySet()) if (!entry.getValue().equals(fingerprint(entry.getKey()))) differences.add(entry.getKey().toShortString());
                report.add("restoration_differences", differences);
                require(differences.isEmpty(), "Native axe left changed client construction cells: " + differences);
                return;
            }
            require(row.get("installed").getAsBoolean() && row.get("geometry_version").getAsInt() >= 3
                    && "COMMITTED".equals(row.get("status").getAsString()) && !row.get("dirty").getAsBoolean()
                    && row.get("controller_present").getAsBoolean(), "Native use has no reconciled geometry3 controller");
            String id = row.get("installation_uuid").getAsString();
            if (gestureIndex == 0) installation = id;
            require(id.equals(installation), "Installation identity changed between native controls");
            int queued = row.get("queued_tinder").getAsInt();
            int ticks = row.get("current_fuel_ticks").getAsInt();
            int level = row.get("fire_level").getAsInt();
            boolean burning = row.get("ignited").getAsBoolean();
            if (gesture().equals("deed")) require(!burning && queued == 0 && ticks == 0 && level == 0
                    && mc.player.getMainHandItem().isEmpty(), "Native deed did not create an empty appliance and consume its item");
            else if (gesture().equals("refuse")) {
                require(burning && level==10 && queued==9 && mc.player.getMainHandItem().is(ApplianceRegistry.TINDER.get())
                        &&mc.player.getMainHandItem().getCount()==1,"Eleventh native kindling was consumed or changed queue");
            }
            else if (gesture().equals("kindling")) {
                tinderAdded++;
                require(burning==expectedBurning&&queued==tinderAdded-(ticks>0?1:0)&&level==(expectedBurning?(int)Math.ceil(ApplianceHeat.intensityForUnits(queued+ticks/(double)ApplianceFuel.TICKS_PER_TINDER)):0)
                    &&mc.player.getMainHandItem().isEmpty(),"Native stoke did not consume one kindling and raise the actual fuel-derived level");
            }
            else {
                double units = queued+ticks/(double)ApplianceFuel.TICKS_PER_TINDER;
                require(units > tinderAdded-1 && units <= tinderAdded && ticks > 0, "Native controls lost/granted unexpected fuel");
                if (gesture().equals("flint")) { require(burning && level == (int)Math.ceil(ApplianceHeat.intensityForUnits(queued+ticks/(double)ApplianceFuel.TICKS_PER_TINDER))
                        && mc.player.getMainHandItem().is(Items.FLINT_AND_STEEL)
                        && mc.player.getMainHandItem().getDamageValue() == useEvent.getAsJsonObject("client_hand_before").get("damage").getAsInt()+1,
                        "Native flint did not ignite the fuel-derived level and spend exactly one durability");expectedBurning=true;}
                else {require(!burning && level == 0, "Native shifted empty hand did not extinguish while retaining wood");expectedBurning=false;}
            }
        }

        JsonObject fingerprints() {
            JsonObject result = new JsonObject(); originals.forEach((p, value) -> result.addProperty(p.toShortString(), value)); return result;
        }

        String fingerprint(BlockPos pos) {
            // ClientLevel.hasChunk returns true even for absent chunks; query the cache
            // without requesting creation instead, before reading states or recognized BEs.
            require(level.getChunkSource().getChunk(pos.getX() >> 4, pos.getZ() >> 4,
                    ChunkStatus.FULL, false) != null, "Unloaded client construction sample");
            var block = level.getBlockState(pos);
            var entity = level.getBlockEntity(pos);
            return block + "|BE=" + (entity == null ? "none" : entity.getClass().getName())
                    + (entity instanceof AdaptiveRoofBlockEntity roof ? "|BottomTexture=" + roof.getBottomTexture() : "");
        }

        Vec3 armedHit() {
            JsonArray hit = armed.getAsJsonArray("armed_hit");
            require(hit != null && hit.size() == 3, "Missing armed hit coordinates");
            Vec3 result = new Vec3(hit.get(0).getAsDouble(), hit.get(1).getAsDouble(), hit.get(2).getAsDouble());
            require(Double.isFinite(result.x) && Double.isFinite(result.y) && Double.isFinite(result.z), "Invalid armed hit");
            return result;
        }

        void command(String command, String purpose) throws Exception {
            Snapshot before = snapshot();
            previousServerTime = before.value.get("game_time").getAsLong();
            JsonObject event = event("connection-command");
            event.addProperty("command", command); event.addProperty("purpose", purpose);
            events.add(event); save();
            mc.getConnection().sendCommand(command);
        }

        Snapshot acknowledged(String action, int wait) throws Exception {
            if (phaseTicks < wait) return null;
            Snapshot current;
            try { current = snapshot(); }
            catch (IOException | JsonParseException concurrentWrite) { return null; }
            return current.value.get("last_action").getAsString().trim().equals(action)
                    && current.value.get("game_time").getAsLong() > previousServerTime ? current : null;
        }

        Snapshot snapshot() throws Exception {
            require(Files.isRegularFile(fixtureFile) && Files.size(fixtureFile) < 256*1024, "Missing/oversized prepared fixture metadata");
            byte[] raw = Files.readAllBytes(fixtureFile);
            JsonObject value = JsonParser.parseString(new String(raw, StandardCharsets.UTF_8)).getAsJsonObject();
            require(value.get("fixture_schema").getAsInt() == 1 && world.equals(value.get("world").getAsString())
                    && "minecraft:overworld".equals(value.get("dimension").getAsString())
                    && owner.toString().equals(value.get("fixture_owner").getAsString()), "Fixture identity mismatch");
            return new Snapshot(value, hash(raw));
        }

        JsonObject hand() {
            ItemStack hand = mc.player.getMainHandItem(); JsonObject result = new JsonObject();
            result.addProperty("item", BuiltInRegistries.ITEM.getKey(hand.getItem()).toString());
            result.addProperty("count", hand.getCount()); result.addProperty("damage", hand.getDamageValue()); return result;
        }

        JsonObject event(String type) {
            JsonObject result = new JsonObject(); result.addProperty("event", type);
            result.addProperty("utc", Instant.now().toString()); result.addProperty("client_game_time", level.getGameTime());
            return result;
        }

        void change(Phase next) { phase = next; phaseTicks = 0; phaseStarted = System.nanoTime(); }

        void save() throws IOException { Files.writeString(output, json(report), StandardOpenOption.TRUNCATE_EXISTING); }

        void finish(boolean passed, String reason) {
            if (finished) return;
            finished = true;
            if (!handedOff) {
                mc.options.keyShift.setDown(oldShift);
                mc.options.pauseOnLostFocus = oldPauseOnLostFocus;
                mc.options.hideGui=oldHideGui;
            }
            report.addProperty("status", passed ? (MODE.equals("wire") ? "passed" : "capture-dispatched") : "failed");
            report.addProperty("finished_utc", Instant.now().toString());
            report.addProperty("reason", reason); report.addProperty("last_phase", phase.name());
            try { save(); } catch (IOException ex) { LOG.error("APPLIANCE_CORRECTIVE_DRIVER cannot save {}", output, ex); }
            LOG.info("APPLIANCE_CORRECTIVE_DRIVER {} {} {}", passed ? "PASS" : "FAIL", reason, output);
            active = null;
        }
    }

    private static JsonObject row(JsonObject fixture) {
        for (var value : fixture.getAsJsonArray("slots")) if (value.getAsJsonObject().get("slot").getAsInt() == 0) return value.getAsJsonObject();
        throw new IllegalStateException("Fixture has no slot0");
    }

    private static BlockPos parsePos(String value) {
        String[] coordinates = value.split(","); require(coordinates.length == 3, "Malformed fixture position");
        return new BlockPos(Integer.parseInt(coordinates[0].trim()), Integer.parseInt(coordinates[1].trim()), Integer.parseInt(coordinates[2].trim()));
    }

    private static String hash(byte[] bytes) throws Exception { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)); }
    private static String json(JsonObject value) { return new GsonBuilder().setPrettyPrinting().create().toJson(value)+"\n"; }
    private static void require(boolean condition, String message) { if (!condition) throw new IllegalStateException(message); }
}
