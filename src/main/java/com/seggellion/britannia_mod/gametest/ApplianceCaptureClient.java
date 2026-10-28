package com.seggellion.britannia_mod.gametest;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import com.seggellion.britannia_mod.BritanniaMod;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.UUID;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import org.slf4j.Logger;

/**
 * Dev-only native framebuffer evidence driver. Never generates a concept/software render.
 * World mutations use the existing fixture's ordinary connection command path.
 * The production jar excludes this entire gametest package.
 */
@EventBusSubscriber(modid = BritanniaMod.MODID, value = Dist.CLIENT)
public final class ApplianceCaptureClient {
    private static final Logger LOG = LogUtils.getLogger();
    private static final int SETTLE_TICKS = 35;
    private static final int ACTION_TIMEOUT_TICKS = 360;
    private static final byte[] PNG_HEADER = {(byte) 137, 80, 78, 71, 13, 10, 26, 10};
    private static Suite active;

    private ApplianceCaptureClient() {}

    @SubscribeEvent
    public static void register(RegisterClientCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("appliancecapture")
                .then(Commands.literal("suite").executes(c -> start(false)))
                .then(Commands.literal("repairs").executes(c -> start(true)))
                .then(Commands.literal("facings").executes(c -> start(true, true)))
                .then(Commands.literal("corrective").executes(c -> start(true,false,1)))
                .then(Commands.literal("correctiveall").executes(c -> start(true,false,2)))
                .then(Commands.literal("walls").executes(c -> start(true,false,3)))
                .then(Commands.literal("joins").executes(c -> start(true,false,4)))
                .then(Commands.literal("domejoin").executes(c->start(true,false,5)))
                .then(Commands.literal("lowvault").executes(c->start(true,false,6)))
                .then(Commands.literal("lowvaultafter").executes(c->start(true,false,7)))
                .then(Commands.literal("archprobe").executes(c->start(true,false,8)))
                .then(Commands.literal("stop").executes(c -> {
                    if (active != null) active.abort("Stopped explicitly by operator");
                    else message("No appliance capture suite is active.");
                    return 1;
                }))
                .then(Commands.literal("status").executes(c -> {
                    message(active == null ? "No appliance capture suite is active."
                            : "Capture " + (active.stepIndex + 1) + "/" + active.steps.size() + ": " + active.folder);
                    return 1;
                })));
    }

    private static int start(boolean repairs) {
        return start(repairs, false);
    }

    private static int start(boolean repairs, boolean facings) {
        return start(repairs,facings,0);
    }
    private static int start(boolean repairs,boolean facings,int corrective){
        if (active != null) { message("A capture suite is already active; stop it before starting another."); return 0; }
        Suite suite = null;
        try {
            Minecraft mc = Minecraft.getInstance();
            require(allowedWorld(mc), "Use an unpublished singleplayer Overworld named Applianceâ€¦");
            suite = new Suite(mc, repairs, facings,corrective);
            suite.prepare();
            active = suite;
            message("Native appliance capture started: " + suite.steps.size() + " views; keep the world unpaused. " + suite.folder);
            return 1;
        } catch (Exception ex) {
            if (suite != null) suite.abort("Capture preparation refused: " + ex.getMessage());
            message("Capture refused: " + ex.getMessage());
            LOG.error("Appliance capture start refused", ex);
            return 0;
        }
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        Suite suite = active;
        if (suite == null) return;
        try { suite.tick(); }
        catch (Exception ex) { suite.abort("Capture stopped safely: " + ex); }
    }

    private static boolean allowedWorld(Minecraft mc) {
        return mc.player != null && mc.level != null && mc.getConnection() != null
                && mc.isLocalServer() && mc.getSingleplayerServer() != null
                && !mc.getSingleplayerServer().isPublished()
                && mc.getSingleplayerServer().getWorldData().getLevelName().startsWith("Appliance")
                && mc.level.dimension() == Level.OVERWORLD;
    }

    private static void message(String text) {
        LOG.info("APPLIANCE_CAPTURE {}", text);
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) mc.player.sendSystemMessage(Component.literal(text));
    }

    private record Snapshot(JsonObject json, byte[] raw) {}
    private record Action(String command, String expectedFixtureAction, Vec3 position, Float yaw, Float pitch,
                          Long expectedDayTime) {}
    private record Step(String label, int slot, String expectedState, String view, String content,
                        boolean installed, List<Action> actions) {}

    private static final class Suite {
        private final Minecraft mc;
        private final boolean repairs;
        private final boolean facings;
        private final int corrective;
        private final String id = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").withZone(ZoneOffset.UTC)
                .format(Instant.now()) + "-" + UUID.randomUUID().toString().substring(0, 8);
        private final String folder;
        private final List<Step> steps = new ArrayList<>();
        private final JsonArray captures = new JsonArray();
        private final JsonObject provenance = new JsonObject();
        private final boolean previousHideGui;
        private final boolean previousPauseOnLostFocus;
        private final CameraType previousCamera;
        private Path directory;
        private Path fixtureFile;
        private String world;
        private UUID owner;
        private final BlockPos[] roots = new BlockPos[4];
        private int stepIndex;
        private int actionIndex;
        private int age;
        private int waited;
        private long commandPreviousServerTime;
        private boolean actionSent;
        private boolean screenshotPending;
        private boolean finished;

        Suite(Minecraft mc, boolean repairs, boolean facings,int corrective) {
            this.mc = mc;
            this.repairs = repairs;
            this.facings = facings;
            this.corrective=corrective;
            folder = "appliance-" + (corrective>0?"corrective"+corrective+"-":facings ? "facings-" : repairs ? "repairs-" : "") + id;
            previousHideGui = mc.options.hideGui;
            previousPauseOnLostFocus = mc.options.pauseOnLostFocus;
            previousCamera = mc.options.getCameraType();
        }

        void prepare() throws Exception {
            world = mc.getSingleplayerServer().getWorldData().getLevelName();
            owner = mc.player.getUUID();
            fixtureFile = mc.getSingleplayerServer().getWorldPath(LevelResource.ROOT).resolve("appliance-fixture.json");
            Snapshot initial = readSnapshot();
            verifyFixtureIdentity(initial.json);
            for (int slot = 0; slot < 4; slot++) {
                JsonObject row = row(initial.json, slot);
                require(row.get("installed").getAsBoolean(), "Run /appliancefixture install before capture; missing slot " + slot);
                require("COMMITTED".equals(row.get("status").getAsString()) && (repairs || !row.get("dirty").getAsBoolean()),
                        "Slot " + slot + " is damaged, dirty or unreconciled");
                if (slot >= 2) {
                    String content = row.get("cavity_content").getAsString();
                    require(content.contains("minecraft:air") || (repairs && (content.contains("minecraft:cake")
                                    || content.contains("minecraft:flower_pot"))),
                            "Remove unrelated oven content normally before capture; repairs only clear fixture cake/pot");
                }
                roots[slot] = parsePos(row.get("root").getAsString());
            }
            Path screenshots = mc.gameDirectory.toPath().resolve("screenshots").toAbsolutePath().normalize();
            directory = screenshots.resolve(folder).normalize();
            require(directory.startsWith(screenshots) && !Files.exists(directory), "Capture output must be a fresh screenshot child");
            Files.createDirectories(directory);
            provenance.addProperty("world", world);
            provenance.addProperty("dimension", "minecraft:overworld");
            provenance.addProperty("fixture_owner", owner.toString());
            provenance.addProperty("started_utc", Instant.now().toString());
            provenance.addProperty("runtime_mode", "Native development client; no clean packaged-jar qualification is implied");
            provenance.addProperty("runtime_code_location", String.valueOf(ApplianceCaptureClient.class.getProtectionDomain().getCodeSource().getLocation()));
            provenance.add("runtime_build_properties", buildProperties());
            provenance.add("graphics_at_start", graphics());
            provenance.add("source_asset_provenance", assetProvenance());
            provenance.addProperty("initial_fixture_sha256", sha(initial.raw));
            provenance.addProperty("fixture_boundary_scene", initial.json.has("boundary_scene") && initial.json.get("boundary_scene").getAsBoolean());
            provenance.addProperty("fixture_stride", initial.json.has("stride") ? initial.json.get("stride").getAsInt() : 8);
            JsonArray boundaryCoordinates = new JsonArray();
            for (int slot = 0; slot < roots.length; slot++) {
                BlockPos root = roots[slot];
                JsonObject coordinates = new JsonObject();
                coordinates.addProperty("slot", slot); coordinates.addProperty("root", root.toShortString());
                coordinates.addProperty("root_x_mod16", Math.floorMod(root.getX(), 16));
                coordinates.addProperty("root_z_mod16", Math.floorMod(root.getZ(), 16));
                coordinates.addProperty("root_section_y", root.getY() >> 4);
                coordinates.addProperty("shaft_start_y", root.getY() + 4);
                coordinates.addProperty("shaft_start_section_y", (root.getY() + 4) >> 4);
                coordinates.addProperty("initial_terminal", row(initial.json, slot).get("terminal").getAsString());
                boundaryCoordinates.add(coordinates);
            }
            provenance.add("fixture_boundary_coordinates", boundaryCoordinates);
            provenance.addProperty("boundary_scope", "Declared fixture mode and measured coordinates only; native boundary visibility/frustum acceptance requires inspecting the actual captured images.");
            provenance.addProperty("capture_mode", corrective == 8 ? "single-front-arch-diagnostic" : corrective == 7 ? "focused-low-vault-after" : corrective == 6 ? "focused-low-vault" : corrective == 5 ? "focused-oven-dome-join" : corrective == 3 ? "boundary-wall-matrix" : corrective == 4 ? "exposed-roof-joins" : corrective > 0 ? "corrective-variants" : facings ? "all-placement-facings" : repairs ? "targeted-repairs" : "full-suite");
            provenance.addProperty("screenshot_api", "Minecraft1.21.1 Screenshot.grab(gameDirectory,relativeName,mainRenderTarget,callback)");
            provenance.addProperty("native_settle_ticks_per_command", SETTLE_TICKS);
            if(corrective>=5)provenance.addProperty("extra_frame_settle_ticks",100);
            provenance.addProperty("orientation_scope", corrective==7 ? "Geometry7 after views in both materials, with unchanged matched cameras for separately retained geometry6 baseline images; extra standing-eye pot view and north/east/south boundary obliques. Fixture server actions are not client deed-packet qualification." : corrective==6 ? "Both materials: matched geometry6/7 west-facing low-vault profiles, real short content and underside join, plus north/east/south boundary obliques. Fixture server interactions are not client deed-packet qualification." : corrective==5 ? "Both oven materials: matched north-facing geometry5/6 cameras, then east/south/west boundary side views; server fixture setup is not client deed-packet qualification." : facings || corrective == 3 ? "All four placement facings per variant; each is reinstalled through the fixture native intent and recorded in frame metadata."
                    : "Prepared fixture is north-facing. Side/back camera views do not establish other placement facings.");
            provenance.addProperty("interaction_scope", "Fixture actions traverse server native interaction APIs; this suite sends fixture/TP commands, not a client deed-use packet.");
            provenance.addProperty("review_status", "Captured pixels require visual inspection; capture success alone is not visual acceptance.");
            if(corrective==8){planLowVault(false);steps.subList(1,steps.size()).clear();provenance.addProperty("orientation_scope","One west-facing cobblestone front diagnostic only.");}
            else if(corrective==7)planLowVault(false);
            else if(corrective==6)planLowVault(true);
            else if(corrective==5)planDomeJoin();
            else if(corrective==3)planWalls();
            else if(corrective==4)planJoins();
            else if(corrective>0)planCorrective();
            else if (facings) planFacings();
            else if (repairs) planRepairs();
            else plan();
            writeManifest("running", "");
            mc.options.hideGui = true;
            // Screenshot.grab reads Minecraft's framebuffer, so other apps are never captured.
            // Continue native rendering when this disposable test window is merely occluded.
            mc.options.pauseOnLostFocus = false;
            mc.options.setCameraType(CameraType.FIRST_PERSON);
        }

        private void plan() {
            for (int slot = 0; slot < 4; slot++) {
                add("empty-front", slot, "empty", "front", null, true,
                        new Action("time set day", null, null, null, null, 1000L),
                        fixture("state " + slot + " empty"), fixture("view " + slot + " front"));
                for (String view : List.of("side", "back", "oblique"))
                    add("empty-" + view, slot, "empty", view, null, true, fixture("view " + slot + " " + view));
                close("empty-close", slot, "empty", null, List.of());
                close("loaded-close", slot, "loaded", null, List.of(fixture("state " + slot + " loaded")));
                close("lit-close", slot, "lit", null, List.of(fixture("state " + slot + " lit")));
                close("exhausted-close", slot, "empty", null, List.of(fixture("state " + slot + " exhausted")));
                add("lit-roof-inside", slot, "lit", "inside", null, true,
                        fixture("state " + slot + " lit"), fixture("view " + slot + " inside"));
                for (String view : List.of("outside", "cap"))
                    add("lit-roof-" + view, slot, "lit", view, null, true, fixture("view " + slot + " " + view));
            }
            for(int slot=2;slot<4;slot++){
                String family=slot==2?"tile":"slate";
                add(family+"-lit-roof-inside",slot,"lit","inside",null,true,
                        fixture("roof "+slot+" "+family),fixture("state "+slot+" lit"),fixture("view "+slot+" inside"));
                for(String view:List.of("outside","cap"))add(family+"-lit-roof-"+view,slot,"lit",view,null,true,fixture("view "+slot+" "+view));
            }
            for (int slot = 2; slot < 4; slot++) for (String content : List.of("cake", "pot", "clear"))
                close("content-" + content + "-close", slot, "lit", content,
                        List.of(fixture("content " + slot + " " + content)));
            add("owner-axe-restored-inside", 0, null, "inside", null, false,
                    fixture("redeed 0"), fixture("view 0 inside"));
            add("owner-axe-restored-outside", 0, null, "outside", null, false, fixture("view 0 outside"));
            for (int slot = 0; slot < 4; slot++) {
                List<Action> night = new ArrayList<>();
                if (slot == 0) {
                    night.add(fixture("install"));
                    night.add(new Action("time set midnight", null, null, null, null, 18000L));
                }
                night.add(fixture("state " + slot + " lit"));
                close("dark-lit-close", slot, "lit", null, night);
            }
            close("reinstalled-lit-ready-for-video", 0, "lit", null,
                    List.of(new Action("time set day", null, null, null, null, 1000L), fixture("state 0 lit")));
        }
        private void planCorrective(){
            int[] selected=corrective==1?new int[]{0,2}:new int[]{0,1,2,3};
            boolean first=true;
            for(int slot:selected){
                List<Action> setup=new ArrayList<>();
                if(first){setup.add(fixture("content 2 clear"));setup.add(fixture("content 3 clear"));setup.add(new Action("time set day",null,null,null,null,1000L));setup.add(new Action("weather clear 600s",null,null,null,null,null));first=false;}
                setup.add(fixture("facing "+slot+" north"));setup.add(fixture("state "+slot+" empty"));
                close("corrective-empty-floor-hearth",slot,"empty",slot>=2?"clear":null,setup);
                close("corrective-cold-wood",slot,"loaded",null,List.of(fixture("state "+slot+" loaded")));
                for(int level:new int[]{1,5,10}){
                    close("corrective-level"+level+"-front",slot,"level"+level,null,List.of(fixture("state "+slot+" level"+level)));
                    oblique("corrective-level"+level+"-oblique",slot,List.of(fixture("status")));
                    add("corrective-level"+level+"-outlet-smoke",slot,"level"+level,"cap",null,true,fixture("view "+slot+" cap"));
                }
                if(slot>=2)for(String content:List.of("cake","pot","clear"))close("corrective-content-"+content,slot,"level10",content,List.of(fixture("content "+slot+" "+content)));
                add("polish-side-proportion",slot,"level10","side",slot>=2?"clear":null,true,fixture("view "+slot+" side"));
                BlockPos root=roots[slot];
                if(slot<2){
                    custom("polish-mantel-depth",slot,"mantel-depth",null,
                            new Vec3(root.getX()+3.4,root.getY()+1.7,root.getZ()-2.8),
                            new Vec3(root.getX()+.5,root.getY()+1.9,root.getZ()),List.of());
                }else{
                    custom("polish-floor-underside",slot,"floor-underside","clear",
                            new Vec3(root.getX()+2.8,root.getY()-.6,root.getZ()-2.6),
                            new Vec3(root.getX()+.5,root.getY()+1.5,root.getZ()+.8),List.of());
                    custom("polish-floor-top",slot,"floor-top","clear",
                            new Vec3(root.getX()+2.7,root.getY()+2.1,root.getZ()-2.6),
                            new Vec3(root.getX()+.5,root.getY()+2,root.getZ()+1.2),List.of());
                }
                close("corrective-extinguished",slot,"loaded",null,List.of(fixture("state "+slot+" extinguished")));
                add("corrective-owner-restoration",slot,null,"inside",null,false,fixture("redeed "+slot),fixture("view "+slot+" inside"));
            }
        }

        private void domeView(String label,int slot,String content,Vec3 localFeet,Vec3 localTarget,List<Action> setup){
            BlockPos r=roots[slot];var actions=new ArrayList<>(setup);
            actions.add(cameraAction(localFeet.add(r.getX(),r.getY(),r.getZ()),localTarget.add(r.getX(),r.getY(),r.getZ())));
            actions.add(fixture("status"));
            steps.add(new Step(label,slot,"empty",label,content,true,List.copyOf(actions)));
        }
        private void lowView(String label,int slot,String content,Vec3 feet,Vec3 target,List<Action> setup){
            // Baseline scene is saved west-facing; identical transformed cameras for both versions.
            var r=roots[slot];var actions=new ArrayList<>(setup);
            Vec3 a=new Vec3(feet.z,feet.y,1-feet.x).add(r.getX(),r.getY(),r.getZ());
            Vec3 b=new Vec3(target.z,target.y,1-target.x).add(r.getX(),r.getY(),r.getZ());
            actions.add(cameraAction(a,b));actions.add(fixture("status"));
            steps.add(new Step(label,slot,"empty",label,content,true,List.copyOf(actions)));
        }
        private void planLowVault(boolean includeBefore){
            for(String phase:includeBefore?List.of("before","after"):List.of("after"))for(int slot:new int[]{2,3}){
                var setup=new ArrayList<Action>();setup.add(new Action("time set day",null,null,null,null,1000L));
                setup.add(new Action("weather clear 600s",null,null,null,null,null));
                if(phase.equals("before"))setup.add(fixture("decay "+slot+" 1"));
                setup.add(fixture("content "+slot+" clear"));
                if(phase.equals("after"))setup.add(fixture("domefacing "+slot+" west"));
                setup.add(fixture("view "+slot+" front"));
                lowView(phase+"-front-empty",slot,"clear",new Vec3(.5,-.25,-2.5),new Vec3(.5,1.4,1),setup);
                if(phase.equals("after"))lowView(phase+"-front-cake",slot,"cake",new Vec3(.5,-.25,-2.5),new Vec3(.5,1.4,1),List.of(fixture("content "+slot+" cake")));
                lowView(phase+"-oblique-pot",slot,"pot",new Vec3(1.7,-.2,-1.1),new Vec3(.5,1.4,1.25),List.of(fixture("content "+slot+" pot")));
                if(!includeBefore)lowView(phase+"-standing-pot",slot,"pot",new Vec3(.5,0,-2.5),new Vec3(.5,1.4,1),List.of());
                lowView(phase+"-inner-shoulders",slot,"clear",new Vec3(.5,-.65,-1.1),new Vec3(.5,1.65,1.4),List.of(fixture("content "+slot+" clear")));
                lowView(phase+"-underside-join",slot,"clear",new Vec3(2.1,0,-.55),new Vec3(.7,2.1,1.1),List.of());
                if(phase.equals("after"))lowView(phase+"-side-normal",slot,"clear",new Vec3(4.2,.1,1.5),new Vec3(.5,1.7,1.5),List.of());
            }
            for(int slot:new int[]{2,3})for(String facing:List.of("north","east","south"))
                add("low-vault-boundary-"+facing,slot,"empty","oblique","clear",true,
                        fixture("domefacing "+slot+" "+facing),fixture("view "+slot+" oblique"));
        }

        private void planDomeJoin(){
            // The copied scene begins with immutable geometry5 ovens. Capture them first,
            // then owner-restore/reinstall geometry6 using the same exact camera coordinates.
            for(String phase:List.of("before","after"))for(int slot:new int[]{2,3}){
                var setup=new ArrayList<Action>();setup.add(new Action("time set day",null,null,null,null,1000L));
                setup.add(new Action("weather clear 600s",null,null,null,null,null));
                setup.add(fixture("content "+slot+" clear"));
                if(phase.equals("after"))setup.add(fixture("domefacing "+slot+" north"));
                setup.add(fixture("view "+slot+" front"));
                domeView(phase+"-front-empty",slot,"clear",new Vec3(.5,0,-2.5),new Vec3(.5,1.55,1),setup);
                for(String content:List.of("cake","pot","wool"))
                    domeView(phase+"-front-"+content,slot,content,new Vec3(.5,0,-2.5),new Vec3(.5,1.55,1),List.of(fixture("content "+slot+" "+content)));
                domeView(phase+"-low-internal-vault",slot,"clear",new Vec3(.5,0,-1.1),new Vec3(.5,2.02,1.25),List.of(fixture("content "+slot+" clear")));
                domeView(phase+"-oblique-underside",slot,"clear",new Vec3(2.1,0,-.55),new Vec3(.7,2.1,1.1),List.of());
                domeView(phase+"-rear-underside",slot,"clear",new Vec3(2.1,0,3.5),new Vec3(.7,2.1,1.6),List.of());
                domeView(phase+"-side-normal",slot,"clear",new Vec3(4.2,.1,1.5),new Vec3(.5,1.7,1.5),List.of());
                domeView(phase+"-rear-normal",slot,"clear",new Vec3(.5,.1,6),new Vec3(.5,1.7,1.5),List.of());
            }
            // Both oven roots already lie at chunk edges in the copied scene. Inspect
            // each rotated installation natively as well as its all-facing unit meshes.
            for(int slot:new int[]{2,3})for(String facing:List.of("east","south","west"))
                add("facing-"+facing+"-dome-join-boundary",slot,"empty","side","clear",true,
                        fixture("domefacing "+slot+" "+facing),fixture("view "+slot+" side"));
        }

        private void planWalls() {
            for (int slot = 0; slot < 4; slot++) {
                for (String facing : List.of("north", "east", "south", "west")) {
                    List<Action> setup = new ArrayList<>();
                    if (slot == 0 && facing.equals("north")) {
                        setup.add(new Action("time set day", null, null, null, null, 1000L));
                        setup.add(new Action("weather clear 600s", null, null, null, null, null));
                        setup.add(fixture("content 2 clear"));
                        setup.add(fixture("content 3 clear"));
                    }
                    setup.add(fixture("facing " + slot + " " + facing));
                    setup.add(fixture("state " + slot + " level5"));
                    setup.add(fixture("view " + slot + " oblique"));
                    add("boundary-" + facing + "-freestanding", slot, "level5", "oblique", null, true, setup.toArray(Action[]::new));
                    add("boundary-" + facing + "-wall-contact", slot, "level5", "outside", null, true,
                            fixture("redeed " + slot), fixture("wall " + slot + " on"), fixture("install"),
                            fixture("state " + slot + " level5"), fixture("view " + slot + " outside"));
                    add("boundary-" + facing + "-wall-inside", slot, "level5", "inside", null, true,
                            fixture("view " + slot + " inside"));
                    add("boundary-" + facing + "-wall-restored", slot, null, "inside", null, false,
                            fixture("redeed " + slot), fixture("view " + slot + " inside"));
                    add("boundary-" + facing + "-originals-restored", slot, null, "outside", null, false,
                            fixture("wall " + slot + " off"), fixture("view " + slot + " outside"));
                    // The next facing and the following slot start with normal installations.
                    // Include this as an acknowledged final action before its own fresh frame.
                    add("boundary-" + facing + "-replaced", slot, "empty", "outside", null, true,
                            fixture("install"), fixture("state " + slot + " empty"), fixture("view " + slot + " outside"));
                }
            }
        }

        private void planJoins() {
            for (String family : List.of("cedar", "thatch", "tile", "slate")) {
                int slot = family.equals("cedar") || family.equals("tile") ? 2 : 3;
                add(family + "-lit-roof-exposed-upslope", slot, "level5", "upslope", null, true,
                        new Action("time set day", null, null, null, null, 1000L),
                        new Action("weather clear 600s", null, null, null, null, null),
                        fixture("content " + slot + " clear"), fixture("facing " + slot + " north"),
                        fixture("roof " + slot + " " + family), fixture("state " + slot + " level5"), fixture("view " + slot + " upslope"));
                add(family + "-lit-roof-inside", slot, "level5", "inside", null, true, fixture("view " + slot + " inside"));
                add(family + "-lit-roof-outside", slot, "level5", "outside", null, true, fixture("view " + slot + " outside"));
            }
        }

        private void planRepairs() {
            for (int slot = 0; slot < 4; slot++) {
                List<Action> actions = new ArrayList<>();
                if (slot == 0) {
                    actions.add(new Action("weather clear 600s", null, null, null, null, null));
                    actions.add(new Action("time set day", null, null, null, null, 1000L));
                    // Preparation accepts only these known fixture contents. Removal still uses
                    // the fixture's ordinary owner block-break action, never a world reset.
                    actions.add(fixture("content 2 clear"));
                    actions.add(fixture("content 3 clear"));
                }
                actions.add(fixture("state " + slot + " lit"));
                actions.add(fixture("view " + slot + " side"));
                add("repair-lit-side", slot, "lit", "side", null, true, actions.toArray(Action[]::new));
            }
            for (int slot = 0; slot < 4; slot++) {
                oblique("repair-lit-close-oblique", slot, List.of(fixture("state " + slot + " lit")));
            }
            // Geometry v2 widens the oven chamber. Re-capture every wood/fire state for it.
            for(int slot=2;slot<4;slot++){
                close("wide-oven-empty",slot,"empty",null,List.of(fixture("state "+slot+" empty")));
                close("wide-oven-loaded",slot,"loaded",null,List.of(fixture("state "+slot+" loaded")));
                close("wide-oven-lit",slot,"lit",null,List.of(fixture("state "+slot+" lit")));
                close("wide-oven-exhausted",slot,"empty",null,List.of(fixture("state "+slot+" exhausted")));
            }
            for (String family : List.of("cedar", "thatch", "tile", "slate")) {
                int slot = family.equals("cedar") || family.equals("tile") ? 2 : 3;
                BlockPos root = roots[slot];
                Vec3 target = new Vec3(root.getX() + .5, root.getY() + 8.8, root.getZ() + 1.5);
                custom(family + "-lit-roof-low-side", slot, "roof-low-side", null,
                        new Vec3(root.getX() + 4.3, root.getY() + 9.1, root.getZ() + 7), target,
                        List.of(fixture("roof " + slot + " " + family), fixture("state " + slot + " lit")));
                custom(family + "-lit-roof-high-overhead", slot, "roof-high-overhead", null,
                        new Vec3(root.getX() + 4.8, root.getY() + 14, root.getZ() + .5),
                        new Vec3(root.getX() + .5, root.getY() + 9.1, root.getZ() + .94),
                        List.of(fixture("state " + slot + " lit")));
            }
            for (int slot = 2; slot < 4; slot++) {
                for (String content : List.of("cake", "pot", "clear")) {
                    close("repair-content-" + content + "-close", slot, "lit", content,
                            List.of(fixture("state " + slot + " lit"), fixture("content " + slot + " " + content)));
                }
            }
            add("repair-owner-axe-restored-inside", 0, null, "inside", null, false,
                    fixture("redeed 0"), fixture("view 0 inside"));
            add("repair-owner-axe-restored-outside", 0, null, "outside", null, false,
                    fixture("view 0 outside"));
            for (int slot = 0; slot < 4; slot++) {
                List<Action> night = new ArrayList<>();
                if (slot == 0) {
                    night.add(fixture("install"));
                    night.add(new Action("time set midnight", null, null, null, null, 18000L));
                }
                night.add(fixture("state " + slot + " lit"));
                close("dark-repair-lit-close", slot, "lit", null, night);
            }
            oblique("repair-lit-oblique-ready-for-video", 0,
                    List.of(new Action("time set day", null, null, null, null, 1000L), fixture("state 0 lit")));
        }

        private void oblique(String label, int slot, List<Action> before) {
            BlockPos root = roots[slot];
            custom(label, slot, "close-oblique", null,
                    new Vec3(root.getX() + 3.8, root.getY() + .9, root.getZ() - 4),
                    new Vec3(root.getX() + .5, root.getY() + 1.9, root.getZ() + 1), before);
        }

        private void planFacings() {
            for (int slot = 0; slot < 4; slot++) {
                for (String facing : List.of("north", "east", "south", "west")) {
                    List<Action> actions = new ArrayList<>();
                    if (slot == 0 && facing.equals("north")) {
                        actions.add(new Action("weather clear 600s", null, null, null, null, null));
                        actions.add(new Action("time set day", null, null, null, null, 1000L));
                        actions.add(fixture("content 2 clear"));
                        actions.add(fixture("content 3 clear"));
                    }
                    actions.add(fixture("facing " + slot + " " + facing));
                    actions.add(fixture("state " + slot + " lit"));
                    actions.add(fixture("view " + slot + " front"));
                    actions.add(facingCamera(slot, facing, false));
                    actions.add(fixture("status"));
                    add("facing-" + facing + "-front", slot, "lit", "front", null, true, actions.toArray(Action[]::new));
                    add("facing-" + facing + "-oblique", slot, "lit", "oblique", null, true,
                            fixture("view " + slot + " oblique"), facingCamera(slot, facing, true), fixture("status"));
                }
            }
        }

        private Action facingCamera(int slot, String name, boolean oblique) {
            Direction facing = Direction.byName(name);
            Direction right = facing.getClockWise(), back = facing.getOpposite();
            BlockPos root = roots[slot];
            Vec3 center = new Vec3(root.getX() + .5, root.getY(), root.getZ() + .5);
            Vec3 feet = center.relative(right, oblique ? 3.3 : 0).relative(back, -4.7).add(0, .9, 0);
            Vec3 target = center.relative(back, .5).add(0, slot >= 2 ? 2.15 : 1.95, 0);
            return cameraAction(feet, target);
        }

        private void custom(String label, int slot, String view, String content,
                Vec3 feet, Vec3 target, List<Action> before) {
            List<Action> actions = new ArrayList<>(before);
            actions.add(cameraAction(feet, target));
            actions.add(fixture("status"));
            steps.add(new Step(label, slot, "lit", view, content, true, List.copyOf(actions)));
        }

        private Action cameraAction(Vec3 feet, Vec3 target) {
            Vec3 delta = target.subtract(feet.add(0, mc.player.getEyeHeight(), 0));
            float yaw = (float) (Math.toDegrees(Math.atan2(delta.z, delta.x)) - 90);
            float pitch = (float) -Math.toDegrees(Math.atan2(delta.y,
                    Math.sqrt(delta.x * delta.x + delta.z * delta.z)));
            String tp = String.format(Locale.ROOT, "tp @s %.5f %.5f %.5f %.5f %.5f",
                    feet.x, feet.y, feet.z, yaw, pitch);
            return new Action(tp, null, feet, yaw, pitch, null);
        }

        private void add(String label, int slot, String state, String view, String content, boolean installed, Action... actions) {
            steps.add(new Step(label, slot, state, view, content, installed, List.of(actions)));
        }

        private void close(String label, int slot, String state, String content, List<Action> before) {
            List<Action> actions = new ArrayList<>(before);
            if (before.isEmpty()) actions.add(fixture("view " + slot + " front"));
            BlockPos root = roots[slot];
            // Front-center access: an oblique camera can hide the upper chamber behind a jamb.
            Vec3 feet = new Vec3(root.getX() + .5, root.getY() + .9, root.getZ() - 4.2);
            Vec3 target = new Vec3(root.getX() + .5, root.getY() + (slot >= 2 ? 2.15 : 1.95), root.getZ() + 1.0);
            Vec3 eyes = feet.add(0, mc.player.getEyeHeight(), 0);
            Vec3 delta = target.subtract(eyes);
            float yaw = (float) (Math.toDegrees(Math.atan2(delta.z, delta.x)) - 90);
            float pitch = (float) -Math.toDegrees(Math.atan2(delta.y, Math.sqrt(delta.x * delta.x + delta.z * delta.z)));
            String tp = String.format(Locale.ROOT, "tp @s %.5f %.5f %.5f %.5f %.5f", feet.x, feet.y, feet.z, yaw, pitch);
            actions.add(new Action(tp, null, feet, yaw, pitch, null));
            actions.add(fixture("status"));
            steps.add(new Step(label, slot, state, "close-front", content, true, List.copyOf(actions)));
        }

        private Action fixture(String arguments) {
            String[] parts = arguments.split(" ");
            String expected = parts.length == 1 ? arguments + " -1" : arguments;
            return new Action("appliancefixture " + arguments, expected, null, null, null, null);
        }

        void tick() throws Exception {
            if (finished) return;
            age++;
            require(allowedWorld(mc) && world.equals(mc.getSingleplayerServer().getWorldData().getLevelName())
                            && owner.equals(mc.player.getUUID()), "Disconnected, changed player/world, or left the allowed Overworld");
            // The command is entered through ChatScreen; allow that screen to close normally.
            if (age <= 5) return;
            require(mc.screen == null && !mc.isPaused(), "A screen or pause interrupted native rendering");
            if (screenshotPending) {
                require(++waited <= ACTION_TIMEOUT_TICKS, "Native screenshot callback timed out");
                return;
            }
            if (stepIndex == steps.size()) { complete(); return; }
            Step step = steps.get(stepIndex);
            if (actionIndex < step.actions.size()) {
                Action action = step.actions.get(actionIndex);
                if (!actionSent) {
                    Snapshot previous = readSnapshot();
                    verifyFixtureIdentity(previous.json);
                    commandPreviousServerTime = previous.json.get("game_time").getAsLong();
                    mc.getConnection().sendCommand(action.command);
                    LOG.info("APPLIANCE_CAPTURE_ACTION step={} action={}", stepIndex, action.command);
                    actionSent = true;
                    waited = 0;
                    return;
                }
                waited++;
                if (waited < SETTLE_TICKS) return;
                boolean accepted = false;
                try {
                    if (action.command.equals("weather clear 600s")) {
                        accepted = !mc.level.isRaining() && !mc.level.isThundering()
                                && mc.level.getRainLevel(1.0F) < .01F;
                    } else if (action.expectedDayTime != null) {
                        // A native time command has no fixture metadata acknowledgment. Confirm the
                        // replicated world clock directly, with a bounded allowance for elapsed ticks.
                        long now = Math.floorMod(mc.level.getDayTime(), 24000L);
                        accepted = now >= action.expectedDayTime && now <= action.expectedDayTime + ACTION_TIMEOUT_TICKS + 100;
                    } else if (action.position != null) {
                        accepted = mc.player.position().distanceTo(action.position) < .08
                                && angleDifference(mc.player.getYRot(), action.yaw) < 1
                                && Math.abs(mc.player.getXRot() - action.pitch) < 1;
                    } else {
                        Snapshot now = readSnapshot();
                        verifyFixtureIdentity(now.json);
                        accepted = now.json.get("last_action").getAsString().trim().equals(action.expectedFixtureAction.trim())
                                && now.json.get("game_time").getAsLong() > commandPreviousServerTime;
                    }
                } catch (IOException | com.google.gson.JsonParseException retry) {
                    // The server writes the file; retry a concurrent partial read.
                }
                require(accepted || waited <= ACTION_TIMEOUT_TICKS,
                        "Fixture command was not confirmed (possibly refused): " + action.command);
                if (accepted) { actionIndex++; actionSent = false; waited = 0; }
                return;
            }
            if(corrective>=5&&++domeFrameSettle<100)return;
            domeFrameSettle=0;
            Snapshot snapshot = readSnapshot();
            verifyState(step, snapshot.json);
            capture(step, snapshot);
        }

        private int domeFrameSettle;

        private void verifyFixtureIdentity(JsonObject metadata) {
            require(metadata.get("fixture_schema").getAsInt() == 1, "Unknown fixture metadata schema");
            require(world.equals(metadata.get("world").getAsString())
                            && "minecraft:overworld".equals(metadata.get("dimension").getAsString())
                            && owner.toString().equals(metadata.get("fixture_owner").getAsString()),
                    "Fixture metadata is from a different world/player/dimension");
        }

        private void verifyState(Step step, JsonObject metadata) {
            verifyFixtureIdentity(metadata);
            long dayTime = Math.floorMod(mc.level.getDayTime(), 24000L);
            require(step.label.startsWith("dark-") ? dayTime >= 17000 && dayTime <= 21000 : dayTime < 12000 || dayTime > 23000,
                    "Client world clock no longer matches the intended day/dark capture");
            if (repairs) require(!mc.level.isRaining() && mc.level.getRainLevel(1.0F) < .01F,
                    "Native repair capture lost its confirmed clear weather");
            JsonObject row = row(metadata, step.slot);
            if (corrective == 3) {
                require(metadata.get("boundary_scene").getAsBoolean(), "Wall matrix needs the explicit boundary scene");
                String facing = step.label.split("-")[1];
                require(facing.equals(row.get("facing").getAsString()), "Wall matrix facing differs");
                if (step.label.endsWith("wall-contact") || step.label.endsWith("wall-inside") || step.label.endsWith("wall-restored")) {
                    require("on".equals(row.get("wall_mode").getAsString())
                            && row.get("wall_exact_authored_cells").getAsInt() == 20, "Authored wall changed");
                    if (step.installed) require(row.get("wall_retained_contacts").getAsInt() > 0
                            && row.get("wall_owned_contacts").getAsInt() == 0, "Wall was replaced rather than retained");
                } else require("off".equals(row.get("wall_mode").getAsString()), "Unexpected active wall in free/restored view");
            }
            if (step.label.startsWith("facing-")) {
                String facing = step.label.split("-")[1];
                require(facing.equals(row.get("facing").getAsString()), "Placement facing was not confirmed before capture");
            }
            for (String family : List.of("cedar", "thatch", "tile", "slate")) {
                if (step.label.startsWith(family + "-lit-roof")) {
                    require(family.equals(row.get("roof_family").getAsString()),
                            "Expected " + family + " roof was not installed for its capture");
                }
            }
            require(row.get("installed").getAsBoolean() == step.installed, "Unexpected installation state before capture");
            if (!step.installed) {
                require(metadata.get("last_successful_redeed_slot").getAsInt() == step.slot
                                && metadata.get("last_restored_cell_count").getAsInt() > 0,
                        "Fixture did not verify the requested owner-axe restoration");
                return;
            }
            require("COMMITTED".equals(row.get("status").getAsString()) && !row.get("dirty").getAsBoolean()
                            && row.get("controller_present").getAsBoolean(), "Unreconciled controller/route before capture");
            if(corrective>0)require(row.get("geometry_version").getAsInt()>=3,"Corrective frame was not normally replaced with geometry3");
            if(corrective>=6)require(row.get("geometry_version").getAsInt()==(step.label.startsWith("before-")?6:7),"Low vault comparison loaded the wrong geometry");
            if(corrective==5)require(row.get("geometry_version").getAsInt()==(step.label.startsWith("before-")?5:6),"Dome comparison loaded the wrong saved geometry");
            boolean ignited = row.get("ignited").getAsBoolean();
            int units = row.get("queued_tinder").getAsInt() + (row.get("current_fuel_ticks").getAsInt() > 0 ? 1 : 0);
            if ("empty".equals(step.expectedState)) require(!ignited && units == 0, "Empty/exhausted capture still has fuel/fire");
            if ("loaded".equals(step.expectedState)) require(!ignited && units > 0, "Loaded capture lacks unignited wood");
            if ("lit".equals(step.expectedState)) require(ignited && units > 0, "Lit capture is not actually fueled/ignited");
            if(step.expectedState!=null&&step.expectedState.startsWith("level"))require(ignited&&row.get("fire_level").getAsInt()==Integer.parseInt(step.expectedState.substring(5)),"Fuel-derived level does not match capture");
            if (step.content != null) {
                String expected = switch (step.content) { case "cake" -> "minecraft:cake"; case "pot" -> "minecraft:flower_pot"; case "wool" -> "minecraft:red_wool"; default -> "minecraft:air"; };
                require(row.get("cavity_content").getAsString().contains(expected), "Unexpected real world cavity content");
            }
        }

        private void capture(Step step, Snapshot fixture) throws Exception {
            String variant = row(fixture.json, step.slot).get("variant").getAsString();
            require(List.of("cobblestone_fireplace", "sandstone_fireplace", "cobblestone_oven", "sandstone_oven").contains(variant),
                    "Unknown fixture variant; refusing to use it as a screenshot filename");
            String stem = String.format(Locale.ROOT, "%03d-%s-%s", stepIndex + 1, variant, step.label);
            Path png = directory.resolve(stem + ".png");
            require(!Files.exists(png), "Refusing to overwrite a capture");
            JsonObject metadata = new JsonObject();
            metadata.addProperty("capture_schema", 1);
            metadata.addProperty("capture_source", "Native Minecraft Screenshot.grab main framebuffer; no generated/software image");
            metadata.addProperty("review_status", "captured; visual review pending");
            metadata.addProperty("step_index", stepIndex + 1);
            metadata.addProperty("step_label", step.label);
            metadata.addProperty("slot", step.slot);
            metadata.addProperty("capture_view", step.view);
            metadata.addProperty("expected_fuel_state", step.expectedState);
            metadata.addProperty("captured_utc", Instant.now().toString());
            metadata.addProperty("client_tick_in_suite", age);
            metadata.addProperty("client_game_time", mc.level.getGameTime());
            metadata.addProperty("client_day_time", mc.level.getDayTime());
            metadata.addProperty("client_is_raining", mc.level.isRaining());
            metadata.addProperty("client_rain_level", mc.level.getRainLevel(1.0F));
            metadata.addProperty("lighting_scope", step.label.startsWith("dark-") ? "native midnight world lighting" : "native daylight world lighting");
            metadata.addProperty("accelerated_state_setup", step.label.contains("exhausted"));
            metadata.addProperty("timing_scope", "Exhausted state uses fixture acceleration, not a five-minute wall-clock observation");
            metadata.addProperty("fixture_raw_sha256", sha(fixture.raw));
            metadata.add("fixture_metadata", fixture.json.deepCopy());
            metadata.add("client_camera", camera());
            if(corrective>=6)metadata.add("native_arch_quads",archProbe(step.slot));
            metadata.add("graphics", graphics());
            metadata.add("provenance", provenance.deepCopy());
            JsonArray commands = new JsonArray(); step.actions.forEach(a -> commands.add(a.command)); metadata.add("commands", commands);
            screenshotPending = true;
            waited = 0;
            Screenshot.grab(mc.gameDirectory, folder + "/" + stem + ".png", mc.getMainRenderTarget(), result ->
                    mc.execute(() -> saved(step, stem, png, fixture, metadata, result)));
        }

        private JsonArray archProbe(int slot){
            JsonArray out=new JsonArray();
            var root=roots[slot];
            var facing=mc.level.getBlockState(root).getValue(com.seggellion.britannia_mod.appliance.AppliancePartBlock.FACING);
            for(var row:com.seggellion.britannia_mod.appliance.ApplianceCorrectedGeometry.body(com.seggellion.britannia_mod.appliance.ApplianceKind.OVEN,7)){
                if(row.offset().getZ()!=0||row.offset().getY()>2)continue;
                var pos=com.seggellion.britannia_mod.appliance.ApplianceGeometry.world(root,facing,row.offset());
                var be=mc.level.getBlockEntity(pos);if(be==null)continue;
                var state=mc.level.getBlockState(pos);var model=mc.getBlockRenderer().getBlockModel(state);
                var data=model.getModelData(mc.level,pos,state,be.getModelData());
                JsonObject item=new JsonObject();item.addProperty("host",pos.toShortString());item.addProperty("piece",row.piece());
                item.addProperty("host_light",net.minecraft.client.renderer.LevelRenderer.getLightColor(mc.level,pos));
                item.addProperty("above_light",net.minecraft.client.renderer.LevelRenderer.getLightColor(mc.level,pos.above()));
                item.addProperty("above_front_light",net.minecraft.client.renderer.LevelRenderer.getLightColor(mc.level,pos.above().relative(facing)));
                JsonArray quads=new JsonArray();
                for(var q:model.getQuads(state,null,net.minecraft.util.RandomSource.create(42),data,net.minecraft.client.renderer.RenderType.solid())){
                    if(q.getDirection()!=facing||!q.getSprite().contents().name().getPath().contains("baking_floor"))continue;
                    JsonObject quad=new JsonObject();quad.addProperty("ao",q.hasAmbientOcclusion());quad.addProperty("shade",q.isShade());
                    JsonArray vertices=new JsonArray();var a=q.getVertices();
                    for(int i=0;i<4;i++){
                        JsonArray v=new JsonArray();for(int j=0;j<3;j++)v.add(Float.intBitsToFloat(a[i*8+j]));
                        v.add(a[i*8+3]);v.add(Float.intBitsToFloat(a[i*8+4]));v.add(Float.intBitsToFloat(a[i*8+5]));v.add(a[i*8+6]);v.add(a[i*8+7]);vertices.add(v);
                    }
                    quad.add("vertices_xyz_color_uv_light_normal",vertices);quads.add(quad);
                }
                item.add("front_baking_texture_quads",quads);out.add(item);
            }
            return out;
        }

        private void saved(Step step, String stem, Path png, Snapshot fixture, JsonObject metadata, Component result) {
            if (finished || active != this) return;
            try {
                require(Files.isRegularFile(png) && Files.size(png) > 8, "Screenshot canceled/failed or redirected: " + result.getString());
                byte[] bytes = Files.readAllBytes(png);
                for (int i = 0; i < PNG_HEADER.length; i++) require(bytes[i] == PNG_HEADER[i], "Screenshot is not a PNG");
                metadata.addProperty("png_sha256", sha(bytes));
                metadata.addProperty("png_bytes", bytes.length);
                metadata.addProperty("native_screenshot_callback", result.getString());
                Files.write(directory.resolve(stem + ".fixture.json"), fixture.raw, StandardOpenOption.CREATE_NEW);
                Files.writeString(directory.resolve(stem + ".json"), json(metadata), StandardOpenOption.CREATE_NEW);
                JsonObject index = new JsonObject();
                index.addProperty("png", png.getFileName().toString()); index.addProperty("metadata", stem + ".json");
                index.addProperty("fixture_raw", stem + ".fixture.json"); index.addProperty("sha256", sha(bytes));
                index.addProperty("step", step.label); captures.add(index);
                LOG.info("APPLIANCE_CAPTURE_SAVED {}", png.toAbsolutePath());
                stepIndex++; actionIndex = 0; actionSent = false; screenshotPending = false; waited = 0;
                writeManifest("running", "");
            } catch (Exception ex) { abort("Native screenshot/evidence save failed: " + ex); }
        }

        private Snapshot readSnapshot() throws IOException {
            require(Files.isRegularFile(fixtureFile) && Files.size(fixtureFile) < 256 * 1024,
                    "Missing/oversized appliance-fixture.json; prepare the scene first");
            byte[] raw = Files.readAllBytes(fixtureFile);
            return new Snapshot(JsonParser.parseString(new String(raw, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject(), raw);
        }

        private void complete() throws IOException {
            restoreOptions();
            writeManifest("captured-awaiting-visual-review", "");
            finished = true;
            active = null;
            message("Native capture suite complete: " + captures.size() + " PNGs at " + directory
                    + (corrective==1||corrective==2?". Selected slots end in verified owner restoration; no loop recording is implied.":". Inspect the recorded final fixture state and all native images; no loop recording is implied."));
        }

        void abort(String reason) {
            if (finished) return;
            finished = true;
            restoreOptions();
            try { if (directory != null) writeManifest("aborted", reason); }
            catch (IOException ex) { LOG.error("Could not record capture abort", ex); }
            if (active == this) active = null;
            message(reason + "; prior raw captures retained" + (directory == null ? "" : " at " + directory));
        }

        private void restoreOptions() {
            mc.options.hideGui = previousHideGui;
            mc.options.pauseOnLostFocus = previousPauseOnLostFocus;
            mc.options.setCameraType(previousCamera);
        }

        private void writeManifest(String status, String failure) throws IOException {
            JsonObject report = new JsonObject();
            report.addProperty("capture_suite_schema", 1); report.addProperty("status", status);
            report.addProperty("failure", failure); report.addProperty("planned_capture_count", steps.size());
            report.addProperty("completed_capture_count", captures.size()); report.add("captures", captures.deepCopy());
            report.add("provenance", provenance.deepCopy());
            report.addProperty("video_scope", "Separate parent-recorded native video must show at least2 complete64-tick cycles");
            report.addProperty("visual_acceptance", "Native capture is evidence acquisition; no automatic aesthetic pass or all-facings/client-wire claim");
            Files.writeString(directory.resolve("manifest.json"), json(report));
        }

        private JsonObject camera() {
            JsonObject camera = new JsonObject();
            camera.addProperty("x", mc.player.getX()); camera.addProperty("y", mc.player.getY()); camera.addProperty("z", mc.player.getZ());
            camera.addProperty("eye_y", mc.player.getEyeY()); camera.addProperty("yaw", mc.player.getYRot()); camera.addProperty("pitch", mc.player.getXRot());
            camera.addProperty("camera_type", mc.options.getCameraType().name());
            return camera;
        }

        private JsonObject graphics() {
            JsonObject g = new JsonObject();
            g.addProperty("framebuffer_width", mc.getMainRenderTarget().width); g.addProperty("framebuffer_height", mc.getMainRenderTarget().height);
            g.addProperty("window_width", mc.getWindow().getWidth()); g.addProperty("window_height", mc.getWindow().getHeight());
            g.addProperty("gui_scale", mc.getWindow().getGuiScale()); g.addProperty("hide_gui", mc.options.hideGui);
            g.addProperty("pause_on_lost_focus", mc.options.pauseOnLostFocus);g.addProperty("window_active",mc.isWindowActive());
            g.addProperty("graphics_mode", mc.options.graphicsMode().get().toString()); g.addProperty("particles", mc.options.particles().get().toString());
            g.addProperty("render_distance", mc.options.renderDistance().get()); g.addProperty("simulation_distance", mc.options.simulationDistance().get());
            g.addProperty("fov", mc.options.fov().get()); g.addProperty("gamma", mc.options.gamma().get()); g.addProperty("ambient_occlusion", mc.options.ambientOcclusion().get());
            JsonArray selected = new JsonArray(); mc.getResourcePackRepository().getSelectedIds().forEach(selected::add); g.add("selected_resource_pack_ids", selected);
            JsonArray configured = new JsonArray(); mc.options.resourcePacks.forEach(configured::add); g.add("configured_user_resource_packs", configured);
            JsonArray mods = new JsonArray(); ModList.get().getMods().forEach(m -> mods.add(m.getModId())); g.add("loaded_mod_ids", mods);
            g.addProperty("shader_active_state", "Not inferred; loaded mods/options recorded for review");
            return g;
        }

        private JsonObject assetProvenance() throws Exception {
            Path ancestor = mc.gameDirectory.toPath().toAbsolutePath();
            Path source = null;
            for (int i = 0; i < 7 && ancestor != null; i++, ancestor = ancestor.getParent()) {
                Path candidate = ancestor.resolve("content/appliances/generated-manifest.json");
                if (Files.isRegularFile(candidate)) { source = candidate; break; }
            }
            require(source != null, "Cannot locate source generated asset manifest above the native game directory");
            byte[] raw = Files.readAllBytes(source);
            JsonObject manifest = JsonParser.parseString(new String(raw, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
            Path correctiveManifest=source.getParent().resolve("corrective/generated-manifest.json");
            require(Files.isRegularFile(correctiveManifest),"Missing corrective runtime resource manifest");
            byte[] corrected=Files.readAllBytes(correctiveManifest);
            JsonParser.parseString(new String(corrected,java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject().entrySet().forEach(e->manifest.add(e.getKey(),e.getValue()));
            Path polishManifest=source.getParent().resolve("polish/generated-manifest.json");
            require(Files.isRegularFile(polishManifest),"Missing polish runtime resource manifest");
            byte[] polished=Files.readAllBytes(polishManifest);
            JsonParser.parseString(new String(polished,java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject().entrySet().forEach(e->manifest.add(e.getKey(),e.getValue()));
            for(String family:List.of("compact","dome-join","low-vault")){
                Path extra=source.getParent().resolve(family+"/generated-manifest.json");
                require(Files.isRegularFile(extra),"Missing "+family+" runtime resource manifest");
                JsonParser.parseString(Files.readString(extra)).getAsJsonObject().entrySet().forEach(e->manifest.add(e.getKey(),e.getValue()));
            }
            String prefix = "src/main/resources/assets/britannia_mod/";
            int checked = 0;
            JsonArray mismatch = new JsonArray();
            for (var entry : manifest.entrySet()) {
                if (!entry.getKey().startsWith(prefix)) continue;
                String path = entry.getKey().substring(prefix.length());
                var resource = mc.getResourceManager().getResource(ResourceLocation.fromNamespaceAndPath("britannia_mod", path));
                if (resource.isEmpty()) mismatch.add(path + ":missing");
                else try (InputStream in = resource.get().open()) {
                    if (!sha(in.readAllBytes()).equals(entry.getValue().getAsString())) mismatch.add(path);
                }
                checked++;
            }
            require(mismatch.size() == 0, "Native resolved resources differ from current source manifest: " + mismatch);
            JsonObject result = new JsonObject(); result.addProperty("source_manifest_path", source.toString());
            result.addProperty("source_manifest_sha256", sha(raw)); result.addProperty("resolved_native_resources_checked", checked);
            result.addProperty("corrective_manifest_path",correctiveManifest.toString());result.addProperty("corrective_manifest_sha256",sha(corrected));
            result.addProperty("polish_manifest_path",polishManifest.toString());result.addProperty("polish_manifest_sha256",sha(polished));
            result.add("resolved_resource_mismatches", mismatch); result.addProperty("qualification", "Current resource bytes match; this does not identify a clean packaged release jar");
            return result;
        }

        private JsonObject buildProperties() throws IOException {
            Properties properties = new Properties();
            try (InputStream in = ApplianceCaptureClient.class.getResourceAsStream("/britannia_mod_build.properties")) {
                require(in != null, "Missing runtime build provenance"); properties.load(in);
            }
            require(properties.containsKey("git.head") && properties.containsKey("git.dirty"), "Incomplete runtime build provenance");
            JsonObject result = new JsonObject(); properties.stringPropertyNames().forEach(k -> result.addProperty(k, properties.getProperty(k)));
            return result;
        }
    }

    private static JsonObject row(JsonObject fixture, int slot) {
        for (var value : fixture.getAsJsonArray("slots")) if (value.getAsJsonObject().get("slot").getAsInt() == slot) return value.getAsJsonObject();
        throw new IllegalStateException("Fixture has no slot " + slot);
    }

    private static BlockPos parsePos(String text) {
        String[] parts = text.split(",");
        require(parts.length == 3, "Unknown position representation: " + text);
        return new BlockPos(Integer.parseInt(parts[0].trim()), Integer.parseInt(parts[1].trim()), Integer.parseInt(parts[2].trim()));
    }

    private static double angleDifference(float a, float b) {
        return Math.abs((((a - b) % 360 + 540) % 360) - 180);
    }

    private static String sha(byte[] bytes) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)); }
        catch (java.security.NoSuchAlgorithmException impossible) { throw new IllegalStateException(impossible); }
    }

    private static String json(JsonObject value) { return new GsonBuilder().setPrettyPrinting().create().toJson(value) + "\n"; }
    private static void require(boolean condition, String message) { if (!condition) throw new IllegalStateException(message); }
}
