package com.seggellion.britannia_mod.client.appliance;

import com.seggellion.britannia_mod.BritanniaMod;
import com.seggellion.britannia_mod.appliance.ApplianceChimneyBlock;
import com.seggellion.britannia_mod.appliance.ApplianceClientEffects;
import com.seggellion.britannia_mod.appliance.ApplianceFragmentBlock;
import com.seggellion.britannia_mod.appliance.ApplianceFragmentBlockEntity;
import com.seggellion.britannia_mod.appliance.ApplianceFuel;
import com.seggellion.britannia_mod.appliance.ApplianceHeat;
import com.seggellion.britannia_mod.appliance.ApplianceKind;
import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;

/** Terminal-local client effects; no root lookup, forced chunks, segment ticker or server particles. */
@EventBusSubscriber(modid = BritanniaMod.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.GAME)
public final class ApplianceSmoke {
    public static final int MAX_TERMINALS = 4096;
    public static final int MAX_EMISSIONS_PER_TICK = 64;
    private static final int MAX_SCAN_SECTIONS = 128;
    private static final Long2ObjectLinkedOpenHashMap<Terminal> TERMINALS = new Long2ObjectLinkedOpenHashMap<>();
    @Nullable private static ClientLevel indexedLevel;
    private static int lastEmissions;
    private static int lastChecks;

    private ApplianceSmoke() {}

    @EventBusSubscriber(modid = BritanniaMod.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
    public static final class Setup {
        private Setup() {}
        @SubscribeEvent
        public static void setup(FMLClientSetupEvent event) {
            event.enqueueWork(() -> ApplianceClientEffects.terminalSeen = ApplianceSmoke::register);
        }
    }

    /** Called by client BE onLoad/terminal animateTick through the common no-op bridge. */
    public static void register(Level level, BlockPos pos) {
        if (!(level instanceof ClientLevel client)) return;
        Minecraft minecraft = Minecraft.getInstance();
        if (!minecraft.isSameThread()) {
            BlockPos immutable = pos.immutable();
            minecraft.execute(() -> register(client, immutable));
            return;
        }
        if (!useLevel(client) || TERMINALS.containsKey(pos.asLong()) || TERMINALS.size() >= MAX_TERMINALS) return;
        LevelChunk chunk = loadedChunk(client, pos.getX() >> 4, pos.getZ() >> 4);
        if (chunk != null && terminalState(chunk.getBlockState(pos))) add(pos);
    }

    @SubscribeEvent
    public static void chunkLoaded(ChunkEvent.Load event) {
        if (!(event.getLevel() instanceof ClientLevel level) || !(event.getChunk() instanceof LevelChunk chunk)) return;
        // Defer interactions until the client's already-received chunk is available; never request FULL.
        Minecraft.getInstance().execute(() -> discover(level, chunk));
    }

    private static void discover(ClientLevel level, LevelChunk chunk) {
        if (!useLevel(level) || loadedChunk(level, chunk.getPos().x, chunk.getPos().z) != chunk) return;
        LevelChunkSection[] sections = chunk.getSections();
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int sectionIndex = 0; sectionIndex < Math.min(sections.length, MAX_SCAN_SECTIONS); sectionIndex++) {
            LevelChunkSection section = sections[sectionIndex];
            if (!section.maybeHas(ApplianceSmoke::terminalState)) continue;
            int bottom = chunk.getSectionYFromSectionIndex(sectionIndex) << 4;
            for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
                if (TERMINALS.size() >= MAX_TERMINALS) return;
                if (terminalState(section.getBlockState(x, y, z))) {
                    cursor.set(chunk.getPos().getMinBlockX() + x, bottom + y, chunk.getPos().getMinBlockZ() + z);
                    add(cursor);
                }
            }
        }
    }

    @SubscribeEvent
    public static void chunkUnloaded(ChunkEvent.Unload event) {
        if (event.getLevel() != indexedLevel) return;
        long chunk = event.getChunk().getPos().toLong();
        var iterator = TERMINALS.values().iterator();
        while (iterator.hasNext()) if (iterator.next().chunk == chunk) iterator.remove();
    }

    @SubscribeEvent
    public static void logout(ClientPlayerNetworkEvent.LoggingOut event) { clear(); }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        lastEmissions = 0;
        lastChecks = 0;
        if (level == null) { clear(); return; }
        if (!useLevel(level) || minecraft.isPaused() || minecraft.getCameraEntity() == null) return;
        // Rotate the bounded traversal before making its iterator. A saturated scene cannot
        // permanently give the same early entries all 64 emission opportunities.
        for (int i = 0, count = Math.min(MAX_EMISSIONS_PER_TICK, TERMINALS.size()); i < count; i++) {
            TERMINALS.getAndMoveToLast(TERMINALS.firstLongKey());
        }
        Vec3 camera = minecraft.gameRenderer.getMainCamera().getPosition();
        ParticleStatus setting = minecraft.options.particles().get();
        double distance = setting == ParticleStatus.MINIMAL ? 48 : setting == ParticleStatus.DECREASED ? 96 : 128;
        double settingRate = setting == ParticleStatus.MINIMAL ? .15 : setting == ParticleStatus.DECREASED ? .5 : 1;
        var iterator = TERMINALS.values().iterator();
        while (iterator.hasNext()) {
            Terminal terminal = iterator.next();
            lastChecks++;
            LevelChunk chunk = loadedChunk(level, terminal.pos.getX() >> 4, terminal.pos.getZ() >> 4);
            if (chunk == null) { iterator.remove(); continue; }
            BlockState state = chunk.getBlockState(terminal.pos);
            if (!terminalState(state)) { iterator.remove(); continue; }
            update(terminal, state, chunk, level.getGameTime());
            if (!terminal.active) { terminal.credit = 0; continue; }
            double dx = terminal.pos.getX()+.5-camera.x;
            double dy = terminal.pos.getY()+1.02-camera.y;
            double dz = terminal.pos.getZ()+.5-camera.z;
            double squaredDistance = dx*dx+dy*dy+dz*dz;
            if (squaredDistance > distance*distance) { terminal.credit = 0; continue; }
            int lower = Math.max(1, Math.min(10, (int)Math.floor(terminal.visual)));
            int upper = Math.min(10, lower+1);
            double fraction = Math.max(0, Math.min(1, terminal.visual-lower));
            ApplianceHeat.SmokeProfile a = ApplianceHeat.smoke(lower, terminal.kind);
            ApplianceHeat.SmokeProfile b = ApplianceHeat.smoke(upper, terminal.kind);
            double rate = lerp(a.particlesPerSecond(), b.particlesPerSecond(), fraction);
            // A soft far-distance reduction and settings apply before accumulation. No
            // deferred backlog/burst is accumulated outside the range or global budget.
            double farScale = squaredDistance > distance*distance*.25 ? .5 : 1;
            terminal.credit = Math.min(1.5, terminal.credit + rate/20*settingRate*farScale
                    * (.85+level.random.nextDouble()*.3));
            if (terminal.credit < 1 || lastEmissions >= MAX_EMISSIONS_PER_TICK) continue;
            terminal.credit -= 1;
            double spread = lerp(a.horizontalSpread(), b.horizontalSpread(), fraction);
            double variation = lerp(a.velocityVariation(), b.velocityVariation(), fraction);
            double rise = lerp(a.riseVelocity(), b.riseVelocity(), fraction)
                    * (1+(level.random.nextDouble()*2-1)*variation);
            Particle smoke = minecraft.particleEngine.createParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE,
                    terminal.pos.getX()+.5+(level.random.nextDouble()*2-1)*spread,
                    terminal.pos.getY()+1.02,
                    terminal.pos.getZ()+.5+(level.random.nextDouble()*2-1)*spread,
                    (level.random.nextDouble()*2-1)*.002*variation, rise,
                    (level.random.nextDouble()*2-1)*.002*variation);
            // Count creation attempts too: provider failure cannot defeat the fixed work budget.
            lastEmissions++;
            if (smoke != null) smoke.scale((float)lerp(a.particleScale(), b.particleScale(), fraction));
        }
    }

    private static void update(Terminal terminal, BlockState state, LevelChunk chunk, long now) {
        double target = 0;
        boolean active = false;
        if (state.getBlock() instanceof ApplianceFragmentBlock) {
            if (chunk.getBlockEntity(terminal.pos) instanceof ApplianceFragmentBlockEntity data
                    && data.installationId != null && Double.isFinite(data.smokeUnits)
                    && data.smokeUnits > 0 && data.smokeUnits <= ApplianceFuel.MAX_UNITS && data.fuelSyncGameTime >= 0
                    && data.kind != null) {
                if (!terminal.modern || !data.installationId.equals(terminal.installation)) terminal.reset();
                terminal.modern = true;
                terminal.installation = data.installationId;
                terminal.kind = data.kind;
                long elapsed = data.fuelSyncGameTime > now ? 0 : Math.min(ApplianceFuel.MAX_ACTIVE_TICKS, now-data.fuelSyncGameTime);
                double predicted = Math.max(0, data.smokeUnits-elapsed/(double)ApplianceFuel.TICKS_PER_TINDER);
                active = data.burning && state.getValue(ApplianceFragmentBlock.LEVEL) > 0 && predicted > 0;
                target = ApplianceHeat.intensityForUnits(predicted);
            }
        } else {
            if (terminal.modern) terminal.reset();
            terminal.modern = false;
            // Geometry2 has no terminal kind/remaining-unit payload. Keep its authoritative
            // LEVEL/SMOKING local and use the conservative oven-rate table, without a root scan.
            terminal.kind = ApplianceKind.OVEN;
            target = state.getValue(ApplianceChimneyBlock.LEVEL);
            active = state.getValue(ApplianceChimneyBlock.SMOKING) && target > 0;
        }
        if (!terminal.initialized) {
            // An already-burning late-join snapshot starts at its actual visible level.
            terminal.visual = active ? target : 0;
            terminal.initialized = true;
        } else terminal.visual = ApplianceHeat.smoothVisual(terminal.visual, target, active);
        terminal.active = active;
    }

    private static boolean terminalState(BlockState state) {
        return state.getBlock() instanceof ApplianceFragmentBlock && state.getValue(ApplianceFragmentBlock.TERMINAL)
                || state.getBlock() instanceof ApplianceChimneyBlock
                && state.getValue(ApplianceChimneyBlock.SECTION) == ApplianceChimneyBlock.Section.CAP;
    }

    @Nullable
    private static LevelChunk loadedChunk(ClientLevel level, int x, int z) {
        return level.getChunkSource().getChunk(x, z, ChunkStatus.FULL, false);
    }

    private static boolean useLevel(ClientLevel level) {
        if (Minecraft.getInstance().level != level) return false;
        if (indexedLevel != level) { clear(); indexedLevel = level; }
        return true;
    }

    private static void add(BlockPos pos) {
        if (TERMINALS.size() < MAX_TERMINALS && !TERMINALS.containsKey(pos.asLong()))
            TERMINALS.put(pos.asLong(), new Terminal(pos.immutable()));
    }

    private static void clear() {
        TERMINALS.clear(); indexedLevel = null; lastEmissions = 0; lastChecks = 0;
    }

    private static double lerp(double a, double b, double fraction) { return a+(b-a)*fraction; }

    /** Allocation-free counters for a deliberate qualification/performance sample. */
    public static int indexedTerminals() { return TERMINALS.size(); }
    public static int lastTickEmissions() { return lastEmissions; }
    public static int lastTickChecks() { return lastChecks; }

    private static final class Terminal {
        final BlockPos pos;
        final long chunk;
        @Nullable UUID installation;
        ApplianceKind kind = ApplianceKind.FIREPLACE;
        boolean modern;
        boolean initialized;
        boolean active;
        double visual;
        double credit;
        Terminal(BlockPos pos) {
            this.pos = pos;
            this.chunk = ChunkPos.asLong(pos.getX() >> 4, pos.getZ() >> 4);
        }
        void reset() { initialized = false; active = false; visual = 0; credit = 0; installation = null; }
    }
}
