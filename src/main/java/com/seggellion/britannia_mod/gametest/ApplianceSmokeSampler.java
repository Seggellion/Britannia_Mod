package com.seggellion.britannia_mod.gametest;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import com.seggellion.britannia_mod.BritanniaMod;
import com.seggellion.britannia_mod.appliance.ApplianceFragmentBlock;
import com.seggellion.britannia_mod.appliance.ApplianceFragmentBlockEntity;
import com.seggellion.britannia_mod.appliance.ApplianceKind;
import com.seggellion.britannia_mod.client.appliance.ApplianceSmoke;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import org.slf4j.Logger;

/** Read-only native counter sample; no emitter invocation, fixture command, root lookup or chunk scan. */
@EventBusSubscriber(modid = BritanniaMod.MODID, value = Dist.CLIENT)
public final class ApplianceSmokeSampler {
    private static final Logger LOG = LogUtils.getLogger();
    private static final int SAMPLE_TICKS = 200;
    private static Sample active;

    private ApplianceSmokeSampler() {}

    @SubscribeEvent
    public static void commands(RegisterClientCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("appliancesmokesample")
                .executes(context -> start(null))
                .then(Commands.literal("all").executes(context -> start(ParticleStatus.ALL)))
                .then(Commands.literal("decreased").executes(context -> start(ParticleStatus.DECREASED)))
                .then(Commands.literal("minimal").executes(context -> start(ParticleStatus.MINIMAL))));
    }

    private static int start(ParticleStatus requested) {
        if (active != null) { message("A smoke sample is already active: " + active.output); return 0; }
        Minecraft mc = Minecraft.getInstance();
        ParticleStatus previous = mc.options.particles().get();
        try {
            require(allowed(mc), "Use an unpublished local singleplayer Applianceâ€¦ Overworld");
            if (requested != null) mc.options.particles().set(requested);
            active = new Sample(mc);
            active.restoreSetting = requested == null ? null : previous;
            message("Smoke sample started: 200 client ticks; temporary particle setting restored afterward; " + active.output);
            return 1;
        } catch (Exception ex) {
            if (requested != null && mc.options.particles().get() == requested) mc.options.particles().set(previous);
            message("Smoke sample refused: " + ex.getMessage());
            LOG.error("APPLIANCE_SMOKE_SAMPLE preparation refused", ex);
            return 0;
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void tick(ClientTickEvent.Post event) {
        Sample sample = active;
        if (sample == null) return;
        try { sample.tick(); }
        catch (Exception ex) { sample.finish(false, ex.toString()); }
    }

    private static boolean allowed(Minecraft mc) {
        return mc.player != null && mc.level != null && mc.isLocalServer() && mc.getSingleplayerServer() != null
                && !mc.getSingleplayerServer().isPublished()
                && mc.getSingleplayerServer().getWorldData().getLevelName().startsWith("Appliance")
                && mc.level.dimension() == Level.OVERWORLD;
    }

    private static final class Sample {
        final Minecraft mc;
        final ClientLevel level;
        final UUID owner;
        final String world;
        final ParticleStatus setting;
        ParticleStatus restoreSetting;
        final Path output;
        final List<Terminal> terminals = new ArrayList<>(4);
        final JsonObject report = new JsonObject();
        final JsonArray samples = new JsonArray();
        final Set<String> violations = new HashSet<>();
        int startupTicks;
        int ticks;
        long startedNanos;
        long startGameTime;
        long lastGameTime;
        long callbackNanos;
        long emissionSum;
        int emissionMax;
        int indexMax;
        int checksMax;
        int activeMin = 4;
        int activeMax;
        int fpsMin = Integer.MAX_VALUE;
        int fpsMax;
        long fpsSum;
        int fpsPositive;
        double reciprocalFpsSum;
        int particlesMin = Integer.MAX_VALUE;
        int particlesMax;
        long particlesSum;
        int particleSamples;
        boolean finished;

        Sample(Minecraft mc) throws Exception {
            require(allowed(mc), "Use an unpublished local singleplayer Applianceâ€¦ Overworld");
            this.mc = mc; level = mc.level; owner = mc.player.getUUID();
            world = mc.getSingleplayerServer().getWorldData().getLevelName();
            setting = mc.options.particles().get();
            Path fixture = mc.getSingleplayerServer().getWorldPath(LevelResource.ROOT).resolve("appliance-fixture.json");
            require(Files.isRegularFile(fixture) && Files.size(fixture) < 256*1024, "Missing/oversized prepared fixture metadata");
            byte[] raw = Files.readAllBytes(fixture);
            JsonObject metadata = JsonParser.parseString(new String(raw, StandardCharsets.UTF_8)).getAsJsonObject();
            require(metadata.get("fixture_schema").getAsInt() == 1
                    && world.equals(metadata.get("world").getAsString())
                    && "minecraft:overworld".equals(metadata.get("dimension").getAsString())
                    && owner.toString().equals(metadata.get("fixture_owner").getAsString()), "Fixture world/player/schema mismatch");
            JsonArray slots = metadata.getAsJsonArray("slots");
            require(slots != null && slots.size() == 4, "Expected exactly four fixture slots");
            Set<BlockPos> positions = new HashSet<>();
            Set<Integer> slotNumbers = new HashSet<>();
            for (var element : slots) {
                JsonObject row = element.getAsJsonObject();
                int slot = row.get("slot").getAsInt();
                require(slot >= 0 && slot < 4 && slotNumbers.add(slot), "Duplicate/unknown fixture slot");
                if (!row.get("installed").getAsBoolean()) continue;
                require(row.get("geometry_version").getAsInt() >= 3, "Sampler requires geometry3 terminal-local payloads");
                BlockPos pos = parsePos(row.get("terminal").getAsString());
                require(positions.add(pos), "Fixture terminal positions overlap");
                ApplianceKind kind = row.get("variant").getAsString().endsWith("_oven") ? ApplianceKind.OVEN : ApplianceKind.FIREPLACE;
                terminals.add(new Terminal(slot, pos, UUID.fromString(row.get("installation_uuid").getAsString()), kind));
            }
            int burning = 0;
            for (Terminal terminal : terminals) if (terminal.inspect(level, false)) burning++;
            require(burning >= 2, "Need at least two loaded exact burning fixture terminals before sampling");
            output = mc.gameDirectory.toPath().toAbsolutePath().normalize().resolve("appliance-smoke-sample-"+UUID.randomUUID()+".json");
            report.addProperty("schema", 1);
            report.addProperty("status", "running");
            report.addProperty("created_utc", Instant.now().toString());
            report.addProperty("world", world); report.addProperty("dimension", "minecraft:overworld");
            report.addProperty("player_uuid", owner.toString()); report.addProperty("fixture_file", fixture.toAbsolutePath().toString());
            report.addProperty("initial_fixture_sha256", hash(raw)); report.add("initial_fixture", metadata.deepCopy());
            report.addProperty("runtime_code_location", String.valueOf(ApplianceSmokeSampler.class.getProtectionDomain().getCodeSource().getLocation()));
            Properties build = new Properties();
            try (InputStream in = ApplianceSmokeSampler.class.getResourceAsStream("/britannia_mod_build.properties")) {
                require(in != null, "Missing runtime build properties"); build.load(in);
            }
            JsonObject properties = new JsonObject(); build.stringPropertyNames().forEach(k -> properties.addProperty(k, build.getProperty(k)));
            report.add("runtime_build_properties", properties);
            report.addProperty("sample_target_client_ticks", SAMPLE_TICKS);
            report.addProperty("hard_emissions_per_client_tick", ApplianceSmoke.MAX_EMISSIONS_PER_TICK);
            report.addProperty("hard_index_and_checks", ApplianceSmoke.MAX_TERMINALS);
            report.addProperty("counter_scope", "Production indexedTerminals/lastTickChecks/lastTickEmissions snapshots after normal smoke tick; emission count includes provider creation attempts");
            report.addProperty("particle_count_scope", "ParticleEngine.countParticles counts all native particles, not only appliance smoke");
            report.addProperty("timing_scope", "Global reported render FPS and sample wall time; no isolated emitter CPU/frame-time or aesthetic acceptance claim");
            report.addProperty("native_visual_acceptance", false);
            report.add("settings", settings()); report.add("camera_start", camera()); report.add("samples", samples);
            Files.writeString(output, json(report), StandardOpenOption.CREATE_NEW);
        }

        void tick() throws Exception {
            if (finished) return;
            require(allowed(mc) && mc.level == level && owner.equals(mc.player.getUUID())
                    && world.equals(mc.getSingleplayerServer().getWorldData().getLevelName()), "World/player/dimension changed");
            if (++startupTicks <= 5 && mc.screen != null) return; // Let the invoking chat close normally.
            require(mc.screen == null && !mc.isPaused(), "Screen/pause interrupted smoke sampling");
            require(mc.options.particles().get() == setting, "Particle option changed during sample; run a separate comparison");
            long begin = System.nanoTime();
            if (ticks == 0) { startedNanos = begin; startGameTime = level.getGameTime(); report.addProperty("sample_started_utc", Instant.now().toString()); }
            require(begin-startedNanos <= 60_000_000_000L, "200-tick sample exceeded 60 wall seconds");
            int index = ApplianceSmoke.indexedTerminals();
            int checks = ApplianceSmoke.lastTickChecks();
            int emissions = ApplianceSmoke.lastTickEmissions();
            if (index < 0 || index > ApplianceSmoke.MAX_TERMINALS || checks < 0 || checks > ApplianceSmoke.MAX_TERMINALS
                    || emissions < 0 || emissions > ApplianceSmoke.MAX_EMISSIONS_PER_TICK) violations.add("Production counter exceeded declared bound");
            int burning = 0;
            for (Terminal terminal : terminals) if (terminal.inspect(level, true)) burning++;
            if (burning < 2) violations.add("Fewer than two loaded exact burning terminals in one or more sampled ticks");
            if (index < burning || checks < burning) violations.add("Production index/check count is smaller than the known burning fixture subset");
            indexMax = Math.max(indexMax, index); checksMax = Math.max(checksMax, checks);
            emissionMax = Math.max(emissionMax, emissions); emissionSum += emissions;
            activeMin = Math.min(activeMin, burning); activeMax = Math.max(activeMax, burning);
            int fps = mc.getFps(); fpsMin = Math.min(fpsMin, fps); fpsMax = Math.max(fpsMax, fps); fpsSum += fps;
            if (fps > 0) { fpsPositive++; reciprocalFpsSum += 1000.0/fps; }
            String particleText = mc.particleEngine.countParticles();
            try { int count = Integer.parseInt(particleText); particlesMin = Math.min(particlesMin, count); particlesMax = Math.max(particlesMax, count); particlesSum += count; particleSamples++; }
            catch (NumberFormatException ignored) { /* Preserve the raw engine string in every row. */ }
            lastGameTime = level.getGameTime();
            JsonObject row = new JsonObject(); row.addProperty("client_tick", ++ticks); row.addProperty("client_game_time", lastGameTime);
            row.addProperty("indexed", index); row.addProperty("checks", checks); row.addProperty("emission_attempts", emissions);
            row.addProperty("exact_burning_terminals", burning); row.addProperty("reported_fps", fps); row.addProperty("all_particle_count", particleText);
            samples.add(row);
            callbackNanos += System.nanoTime()-begin;
            if (ticks == SAMPLE_TICKS) finish(violations.isEmpty(), violations.isEmpty() ? "Completed bounded read-only sample" : "Sample completed with invariant failures");
        }

        JsonObject settings() {
            JsonObject result = new JsonObject(); result.addProperty("particles", setting.name());
            result.addProperty("render_distance_chunks", mc.options.renderDistance().get());
            result.addProperty("framerate_limit", mc.options.framerateLimit().get());
            result.addProperty("graphics_mode", mc.options.graphicsMode().get().toString());
            result.addProperty("window_width", mc.getWindow().getWidth()); result.addProperty("window_height", mc.getWindow().getHeight());
            JsonArray packs = new JsonArray(); mc.getResourcePackRepository().getSelectedIds().forEach(packs::add);
            result.add("selected_resource_pack_ids", packs); return result;
        }

        JsonObject camera() {
            Vec3 pos = mc.gameRenderer.getMainCamera().getPosition(); JsonObject result = new JsonObject();
            result.addProperty("x", pos.x); result.addProperty("y", pos.y); result.addProperty("z", pos.z);
            result.addProperty("yaw", mc.gameRenderer.getMainCamera().getYRot());
            result.addProperty("pitch", mc.gameRenderer.getMainCamera().getXRot()); return result;
        }

        void finish(boolean passed, String reason) {
            if (finished) return;
            finished = true;
            report.addProperty("status", passed ? "measured-bounds-satisfied" : "failed");
            report.addProperty("finished_utc", Instant.now().toString()); report.addProperty("reason", reason);
            report.addProperty("sampled_client_ticks", ticks);
            report.addProperty("sample_wall_seconds", startedNanos == 0 ? 0 : (System.nanoTime()-startedNanos)/1e9);
            report.addProperty("client_game_time_start", startGameTime); report.addProperty("client_game_time_end", lastGameTime);
            report.addProperty("client_game_time_delta", lastGameTime-startGameTime);
            report.addProperty("emission_attempts_sum", emissionSum); report.addProperty("emission_attempts_max_per_tick", emissionMax);
            report.addProperty("indexed_terminals_max", indexMax); report.addProperty("terminal_checks_max_per_tick", checksMax);
            report.addProperty("exact_burning_terminals_min", ticks == 0 ? 0 : activeMin); report.addProperty("exact_burning_terminals_max", activeMax);
            report.addProperty("reported_fps_min", ticks == 0 ? 0 : fpsMin); report.addProperty("reported_fps_max", fpsMax);
            report.addProperty("reported_fps_mean", ticks == 0 ? 0 : fpsSum/(double)ticks);
            report.addProperty("mean_1000_over_positive_reported_fps_ms", fpsPositive == 0 ? 0 : reciprocalFpsSum/fpsPositive);
            report.addProperty("all_particle_count_min", particleSamples == 0 ? 0 : particlesMin);
            report.addProperty("all_particle_count_max", particlesMax);
            report.addProperty("all_particle_count_mean", particleSamples == 0 ? 0 : particlesSum/(double)particleSamples);
            report.addProperty("sampler_callback_wall_nanos_sum", callbackNanos);
            report.addProperty("sampler_callback_scope", "Includes only this sampler's checks/JSON allocation; not emitter CPU or render CPU");
            JsonArray failures = new JsonArray(); violations.stream().sorted().forEach(failures::add); report.add("invariant_failures", failures);
            JsonArray observed = new JsonArray(); terminals.forEach(t -> observed.add(t.summary())); report.add("observed_terminals", observed);
            if (mc.level == level && mc.player != null) report.add("camera_end", camera());
            if (restoreSetting != null && mc.options.particles().get() == setting) {
                mc.options.particles().set(restoreSetting);
                report.addProperty("restored_particle_setting", restoreSetting.name());
            }
            try { Files.writeString(output, json(report), StandardOpenOption.TRUNCATE_EXISTING); }
            catch (Exception ex) { LOG.error("APPLIANCE_SMOKE_SAMPLE unable to write {}", output, ex); }
            message("Smoke sample " + (passed ? "measured" : "failed") + ": " + reason + "; " + output);
            active = null;
        }
    }

    private static final class Terminal {
        final int slot;
        final BlockPos pos;
        final UUID installation;
        final ApplianceKind kind;
        int burningTicks;
        int invalidTicks;
        int levelMin = 10;
        int levelMax;
        double unitsMin = 4;
        double unitsMax;
        long syncTime;
        UUID observedInstallation;
        ApplianceKind observedKind;
        boolean observedBurning;
        String lastState = "unobserved";
        String lastProblem = "";

        Terminal(int slot, BlockPos pos, UUID installation, ApplianceKind kind) {
            this.slot = slot; this.pos = pos; this.installation = installation; this.kind = kind;
        }

        boolean inspect(ClientLevel world, boolean count) {
            LevelChunk chunk = world.getChunkSource().getChunk(pos.getX() >> 4, pos.getZ() >> 4, ChunkStatus.FULL, false);
            String problem = "";
            int level = 0;
            double units = 0;
            observedInstallation = null; observedKind = null; observedBurning = false;
            if (chunk == null) problem = "unloaded";
            else {
                var state = chunk.getBlockState(pos); lastState = state.toString();
                if (!(state.getBlock() instanceof ApplianceFragmentBlock) || !state.getValue(ApplianceFragmentBlock.TERMINAL)) problem = "replaced/nonterminal";
                else if (!(chunk.getBlockEntity(pos) instanceof ApplianceFragmentBlockEntity data)) problem = "missing terminal BE";
                else {
                    level = state.getValue(ApplianceFragmentBlock.LEVEL); units = data.smokeUnits; syncTime = data.fuelSyncGameTime;
                    observedInstallation = data.installationId; observedKind = data.kind; observedBurning = data.burning;
                    if (!installation.equals(data.installationId) || kind != data.kind) problem = "terminal UUID/kind mismatch";
                    else if (!data.burning || level < 1 || level > 10) problem = "not burning";
                    else if (!Double.isFinite(units) || units <= 0 || units > 4 || syncTime < 0 || syncTime > world.getGameTime()+20) problem = "invalid fuel/time snapshot";
                    else if (units-Math.max(0, world.getGameTime()-syncTime)/(double)com.seggellion.britannia_mod.appliance.ApplianceFuel.TICKS_PER_TINDER <= 0) problem = "predicted exhaustion";
                }
            }
            lastProblem = problem;
            if (count) {
                if (problem.isEmpty()) { burningTicks++; levelMin = Math.min(levelMin, level); levelMax = Math.max(levelMax, level); unitsMin = Math.min(unitsMin, units); unitsMax = Math.max(unitsMax, units); }
                else invalidTicks++;
            }
            return problem.isEmpty();
        }

        JsonObject summary() {
            JsonObject result = new JsonObject(); result.addProperty("slot", slot); result.addProperty("pos", pos.toShortString());
            result.addProperty("expected_installation_uuid", installation.toString()); result.addProperty("expected_kind", kind.name());
            result.addProperty("last_observed_installation_uuid", observedInstallation == null ? "none" : observedInstallation.toString());
            result.addProperty("last_observed_kind", observedKind == null ? "none" : observedKind.name());
            result.addProperty("last_observed_burning", observedBurning);
            result.addProperty("exact_burning_ticks", burningTicks); result.addProperty("nonburning_or_invalid_ticks", invalidTicks);
            result.addProperty("observed_level_min", burningTicks == 0 ? 0 : levelMin); result.addProperty("observed_level_max", levelMax);
            result.addProperty("synchronized_units_min", burningTicks == 0 ? 0 : unitsMin); result.addProperty("synchronized_units_max", unitsMax);
            result.addProperty("last_fuel_sync_game_time", syncTime); result.addProperty("last_blockstate", lastState); result.addProperty("last_problem", lastProblem); return result;
        }
    }

    private static BlockPos parsePos(String value) {
        String[] coordinates = value.split(","); require(coordinates.length == 3, "Malformed terminal position");
        return new BlockPos(Integer.parseInt(coordinates[0].trim()), Integer.parseInt(coordinates[1].trim()), Integer.parseInt(coordinates[2].trim()));
    }
    private static String hash(byte[] bytes) throws Exception { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)); }
    private static String json(JsonObject value) { return new GsonBuilder().setPrettyPrinting().create().toJson(value)+"\n"; }
    private static void require(boolean condition, String message) { if (!condition) throw new IllegalStateException(message); }
    private static void message(String text) {
        LOG.info("APPLIANCE_SMOKE_SAMPLE {}", text);
        Minecraft mc = Minecraft.getInstance(); if (mc.player != null) mc.player.sendSystemMessage(Component.literal(text));
    }
}
