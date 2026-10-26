package com.seggellion.britannia_mod.gametest;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import com.seggellion.britannia_mod.appliance.ApplianceBlockEntity;
import com.seggellion.britannia_mod.appliance.ApplianceChimneyBlock;
import com.seggellion.britannia_mod.appliance.ApplianceGeometry;
import com.seggellion.britannia_mod.appliance.ApplianceRegistry;
import com.seggellion.britannia_mod.appliance.ApplianceRoofAdapter;
import com.seggellion.britannia_mod.appliance.ApplianceService;
import com.seggellion.britannia_mod.appliance.ApplianceStructures;
import com.seggellion.britannia_mod.appliance.ApplianceVariant;
import com.seggellion.britannia_mod.registry.BlockRegistry;
import com.seggellion.britannia_mod.structure.StructureRecord;
import com.seggellion.britannia_mod.structure.StructureRegionManager;
import com.seggellion.britannia_mod.structure.SurvivalZoneHandler;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundChunkBatchFinishedPacket;
import net.minecraft.network.protocol.game.ClientboundSectionBlocksUpdatePacket;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.slf4j.Logger;

/**
 * Opt-in, dev-only illustrative scene. Timings describe the achieved run, not project capacity.
 * The standard production jar excludes the entire gametest package. No renderer/particle or
 * client-network performance claim can be made by this dedicated-server test.
 */
@GameTestHolder("britannia_appliance_performance")
@PrefixGameTestTemplate(false)
public final class AppliancePerformanceGameTests {
    private static final Logger LOG = LogUtils.getLogger();
    private static final int INSTALLATIONS = 100;
    private static final int LIT_TARGET = 25;
    private static final int ACTIVE_TICKS = 300;
    private static final int FLAGS = Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS;
    private static final Direction[] FACINGS = {
            Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};

    private AppliancePerformanceGameTests() {}

    @GameTest(template = "appliance_empty", timeoutTicks = 1200, skyAccess = true,
            batch = "appliance-performance")
    public static void illustrativeHundredLoadedTwentyFiveLitScene(GameTestHelper helper) {
        Scene scene = new Scene(helper);
        scene.guarded(scene::prepare);
        helper.onEachTick(() -> scene.guarded(scene::step));
        helper.runAtTickTime(1100, () -> scene.guarded(() -> {
            throw new GameTestAssertException("Appliance performance scene did not finish its bounded phases");
        }));
    }

    private enum Phase {
        SETUP, WARMUP, BASELINE, LIGHTING, LIGHTING_SETTLE, ACTIVE, REVALIDATE,
        ROOT_MICRO, EXTINGUISH, EXTINGUISH_SETTLE, CLOSED
    }

    private static final class Scene {
        private final GameTestHelper helper;
        private final ServerLevel level;
        private final UUID runId = UUID.randomUUID();
        private final List<BlockPos> roots = new ArrayList<>();
        private final List<ApplianceStructures.Installation> entries = new ArrayList<>();
        private final Map<BlockPos, BlockState> setupOriginals = new LinkedHashMap<>();
        private final Map<BlockPos, BlockState> setupExpected = new LinkedHashMap<>();
        private final Map<UUID, Integer> startingFuel = new LinkedHashMap<>();
        private final Map<UUID, Long> lastObservedValidation = new LinkedHashMap<>();
        private final List<Long> placementNs = new ArrayList<>();
        private final List<Long> ignitionNs = new ArrayList<>();
        private final List<Long> idleLevelNs = new ArrayList<>();
        private final List<Long> activeLevelNs = new ArrayList<>();
        private final List<Long> revalidationNs = new ArrayList<>();
        private final List<Integer> revalidationReads = new ArrayList<>();
        private final List<Long> idleRootCallNs = new ArrayList<>();
        private final List<Long> litRootCallNs = new ArrayList<>();
        private final List<Long> extinguishNs = new ArrayList<>();
        private final List<Long> naturalValidationIntervals = new ArrayList<>();
        private final TickWindows windows = new TickWindows(this);
        private final Set<BlockPos> ownedPositions = new HashSet<>();
        private final Set<BlockPos> ownedTerminals = new HashSet<>();
        private final Set<ChunkPos> ownedChunks = new HashSet<>();
        private ServerPlayer owner;
        private ServerPlayer observer;
        private RecordingConnection observerConnection;
        private EmbeddedChannel observerChannel;
        private StructureRecord house;
        private Phase phase = Phase.SETUP;
        private int phaseTicks;
        private int cursor;
        private int chunkCount;
        private int initialInstallationCount;
        private int journalInitialBytes;
        private int journalSceneBytes;
        private int minimumActiveLit = Integer.MAX_VALUE;
        private int maximumActiveLit;
        private int minimumActiveLoaded = Integer.MAX_VALUE;
        private int minimumActiveSmoking = Integer.MAX_VALUE;
        private int directExtraActiveTicks;
        private int cleanupPreservedEdits;
        private int cleanupRemainingOwnEntries;
        private long beginGameTime;
        private long rootMicroPassNs;
        private long activeBeginGameTime;
        private long observedActiveTicks;
        private int trackedSceneChunks;
        private boolean closed;

        Scene(GameTestHelper helper) {
            this.helper = helper;
            level = helper.getLevel();
        }

        void guarded(Runnable work) {
            if (closed) return;
            try {
                work.run();
            } catch (RuntimeException | Error failure) {
                JsonObject report = report("failed", failure.toString());
                close();
                report.addProperty("cleanup_preserved_edits", cleanupPreservedEdits);
                report.addProperty("cleanup_remaining_own_entries", cleanupRemainingOwnEntries);
                emit(report);
                throw failure;
            }
        }

        void prepare() {
            beginGameTime = level.getGameTime();
            ApplianceStructures data = data();
            check(!data.quarantined(), "Performance fixture refuses a quarantined appliance journal");
            initialInstallationCount = data.all().size();
            journalInitialBytes = encodedJournalBytes();
            BlockPos near = helper.absolutePos(new BlockPos(1024, 0, 1024));
            int y = level.getMaxBuildHeight() - 80;
            check(y > level.getMinBuildHeight() + 8, "Dimension is too short for this illustrative scene");
            // Keep owned cells inside five by five chunks. Even GameTestServer's native minimum
            // view distance of two can then track the whole grid from its central chunk.
            int firstX = (near.getX() >> 4) * 16 + 2;
            int firstZ = (near.getZ() >> 4) * 16 + 2;
            for (int i = 0; i < INSTALLATIONS; i++) {
                roots.add(new BlockPos(firstX + (i % 10) * 8, y, firstZ + (i / 10) * 8));
            }
            int minChunkX = (roots.getFirst().getX() - 4) >> 4;
            int minChunkZ = (roots.getFirst().getZ() - 4) >> 4;
            int maxChunkX = (roots.getLast().getX() + 4) >> 4;
            int maxChunkZ = (roots.getLast().getZ() + 4) >> 4;
            // Explicit remote loads are SETUP ONLY. The service under measurement never forces a load.
            for (int cx = minChunkX; cx <= maxChunkX; cx++) for (int cz = minChunkZ; cz <= maxChunkZ; cz++) {
                level.setChunkForced(cx, cz, true);
                level.getChunk(cx, cz);
                chunkCount++;
            }
            // Reject occupied setup cells instead of clearing a remote region or altering somebody's data.
            for (BlockPos root : roots) {
                for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {
                    for (int dy = -1; dy <= 10; dy++) {
                        BlockPos pos = root.offset(x, dy, z);
                        check(ApplianceService.available(level, pos) && level.getBlockState(pos).isAir()
                                        && level.getBlockEntity(pos) == null && data.at(pos) == null,
                                "Remote performance fixture needs untouched air at " + pos);
                    }
                }
            }
            owner = ManagedResourceTestPlayers.survival(level, "appliance-perf");
            owner.setGameMode(GameType.ADVENTURE);
            BlockPos first = roots.getFirst(), last = roots.getLast();
            AABB bounds = new AABB(first.getX() - 4, y - 1, first.getZ() - 4,
                    last.getX() + 5, y + 7, last.getZ() + 5);
            house = new StructureRecord(owner.getUUID(), bounds, bounds, UUID.randomUUID(),
                    "large", "APPLIANCE_PERFORMANCE", null, 0, level.dimension());
            StructureRegionManager.registerStructure(house);
            for (int i = 0; i < INSTALLATIONS; i++) {
                BlockPos root = roots.get(i);
                for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {
                    setSetup(root.offset(x, -1, z), Blocks.STONE.defaultBlockState());
                }
                BlockPos shaft = ApplianceGeometry.world(root, facing(i), new BlockPos(0, 4, 1));
                setSetup(shaft.above(2), BlockRegistry.SLATE_ROOF_FLAT.get().defaultBlockState());
            }
            createObserver(first, last);
            NeoForge.EVENT_BUS.register(windows);
            LOG.info("APPLIANCE_PERFORMANCE setup run={} targetLoaded={} targetLit={} chunks={} rootY={} "
                            + "note=remote-chunks-loaded-only-during-setup;no-client-performance-claim",
                    runId, INSTALLATIONS, LIT_TARGET, chunkCount, y);
        }

        void step() {
            // The embedded observer has no client to acknowledge real emitted chunk batches.
            // Acknowledging those batches permits the ordinary native chunk sender to proceed.
            if (observerConnection != null) observerConnection.acknowledgeEmittedBatches();
            switch (phase) {
                case SETUP -> {
                    install(cursor++);
                    if (cursor == INSTALLATIONS) enter(Phase.WARMUP);
                }
                case WARMUP -> {
                    if (++phaseTicks == 40) {
                        check(loaded() == INSTALLATIONS && lit() == 0, "Unlit scene did not reach 100 loaded controllers");
                        journalSceneBytes = encodedJournalBytes();
                        assertObserverTracksScene();
                        enter(Phase.BASELINE);
                    }
                }
                case BASELINE -> {
                    if (++phaseTicks == 80) {
                        check(loaded() == INSTALLATIONS && lit() == 0, "Baseline lost loaded/unlit state");
                        enter(Phase.LIGHTING);
                    }
                }
                case LIGHTING -> {
                    ignite(cursor++);
                    if (cursor == LIT_TARGET) {
                        check(lit() == LIT_TARGET, "Staggered ignition did not reach 25 lit roots");
                        enter(Phase.LIGHTING_SETTLE);
                    }
                }
                case LIGHTING_SETTLE -> {
                    // Allow the final native chunk broadcast to cross its queued flush boundary.
                    if (++phaseTicks == 2) {
                        assertObserverTracksScene();
                        check(observerConnection.blockPositions(Phase.LIGHTING, Phase.LIGHTING_SETTLE) > 0,
                                "Observer did not receive native ignition block-state updates");
                        check(observerConnection.terminalVisits(true, Phase.LIGHTING, Phase.LIGHTING_SETTLE) > 0,
                                "Observer did not receive an actual smoking terminal state after ignition");
                        for (var e : entries.subList(0, LIT_TARGET)) {
                            startingFuel.put(e.id, controller(e).fuel.currentFuelTicks());
                            lastObservedValidation.put(e.id, e.lastValidation);
                        }
                        activeBeginGameTime = level.getGameTime();
                        enter(Phase.ACTIVE);
                    }
                }
                case ACTIVE -> {
                    assertObserverTracksScene();
                    minimumActiveLit = Math.min(minimumActiveLit, lit());
                    maximumActiveLit = Math.max(maximumActiveLit, lit());
                    minimumActiveLoaded = Math.min(minimumActiveLoaded, loaded());
                    minimumActiveSmoking = Math.min(minimumActiveSmoking, smoking());
                    for (var e : entries.subList(0, LIT_TARGET)) {
                        long previous = lastObservedValidation.get(e.id);
                        if (e.lastValidation != previous) {
                            naturalValidationIntervals.add(e.lastValidation - previous);
                            lastObservedValidation.put(e.id, e.lastValidation);
                        }
                    }
                    if (++phaseTicks == ACTIVE_TICKS) {
                        observedActiveTicks = level.getGameTime() - activeBeginGameTime;
                        check(observedActiveTicks == ACTIVE_TICKS,
                                "Packet observation did not cover 300 actual server game ticks");
                        check(observerConnection.allUpdates(Phase.ACTIVE) == 0,
                                "Steady active scene emitted an owned block or block-entity update");
                        check(minimumActiveLoaded == INSTALLATIONS && minimumActiveLit == LIT_TARGET
                                        && minimumActiveSmoking == LIT_TARGET,
                                "Active scene fell below its 100-loaded/25-lit illustrative target");
                        for (var e : entries.subList(0, LIT_TARGET)) {
                            int consumed = startingFuel.get(e.id) - controller(e).fuel.currentFuelTicks();
                            check(consumed >= ACTIVE_TICKS - 5 && consumed <= ACTIVE_TICKS + 5,
                                    "A loaded root was not naturally server-ticking; consumed=" + consumed);
                        }
                        check(naturalValidationIntervals.size() >= LIT_TARGET * 2,
                                "Active window did not observe the real periodic validation path");
                        enter(Phase.REVALIDATE);
                    }
                }
                case REVALIDATE -> {
                    var e = entries.get(cursor++);
                    long begin = System.nanoTime();
                    boolean valid = ApplianceService.validateWithBudget(level, e);
                    revalidationNs.add(System.nanoTime() - begin);
                    revalidationReads.add(e.lastValidationReads);
                    check(valid, "Staggered valid-route revalidation was refused");
                    if (cursor == LIT_TARGET) enter(Phase.ROOT_MICRO);
                }
                case ROOT_MICRO -> {
                    // A separately labeled one-pass micro-measurement, not hidden extra native ticks.
                    long begin = System.nanoTime();
                    for (var e : entries) {
                        ApplianceBlockEntity root = controller(e);
                        boolean burning = root.fuel.ignited();
                        long call = System.nanoTime();
                        root.serverTick();
                        (burning ? litRootCallNs : idleRootCallNs).add(System.nanoTime() - call);
                        if (burning) directExtraActiveTicks++;
                    }
                    rootMicroPassNs = System.nanoTime() - begin;
                    check(lit() == LIT_TARGET, "Direct root-call sample unexpectedly changed fire state");
                    enter(Phase.EXTINGUISH);
                }
                case EXTINGUISH -> {
                    extinguish(cursor++);
                    if (cursor == LIT_TARGET) enter(Phase.EXTINGUISH_SETTLE);
                }
                case EXTINGUISH_SETTLE -> {
                    if (++phaseTicks == 2) {
                        assertObserverTracksScene();
                        check(observerConnection.blockPositions(Phase.EXTINGUISH, Phase.EXTINGUISH_SETTLE) > 0,
                                "Observer did not receive native extinguish block-state updates");
                        check(observerConnection.terminalVisits(false, Phase.EXTINGUISH, Phase.EXTINGUISH_SETTLE) > 0,
                                "Observer did not receive an actual non-smoking terminal state after extinguish");
                        finish();
                    }
                }
                case CLOSED -> { }
            }
        }

        private void enter(Phase next) {
            phase = next;
            phaseTicks = 0;
            cursor = 0;
        }

        private void createObserver(BlockPos first, BlockPos last) {
            ClientInformation defaults = ClientInformation.createDefault();
            ClientInformation information = new ClientInformation(defaults.language(), 4,
                    defaults.chatVisibility(), defaults.chatColors(), defaults.modelCustomisation(),
                    defaults.mainHand(), defaults.textFilteringEnabled(), defaults.allowsListing());
            CommonListenerCookie cookie = new CommonListenerCookie(
                    new GameProfile(UUID.randomUUID(), "appliance-watch"), 0, information, false);
            observer = new ServerPlayer(level.getServer(), level, cookie.gameProfile(), information);
            observerConnection = new RecordingConnection(this);
            observerChannel = new EmbeddedChannel(observerConnection);
            level.getServer().getPlayerList().placeNewPlayer(observerConnection, observer, cookie);
            observer.setGameMode(GameType.ADVENTURE);
            observer.setNoGravity(true);
            observer.setPos((first.getX() + last.getX()) / 2.0 + .5,
                    first.getY() + 3, (first.getZ() + last.getZ()) / 2.0 + .5);
            observer.setOldPosAndRot();
            level.getChunkSource().move(observer);
        }

        private void assertObserverTracksScene() {
            check(observer != null && observerConnection.isConnected(), "Embedded observer disconnected");
            int tracked = 0;
            for (ChunkPos chunk : ownedChunks) {
                check(observer.getChunkTrackingView().contains(chunk)
                                && !observer.connection.chunkSender.isPending(chunk.toLong())
                                && level.getChunkSource().chunkMap.getPlayers(chunk, false).contains(observer),
                        "Observer is not actually tracking an owned scene chunk: " + chunk);
                tracked++;
            }
            trackedSceneChunks = tracked;
        }

        private void setSetup(BlockPos pos, BlockState state) {
            check(level.getBlockState(pos).isAir() && level.getBlockEntity(pos) == null,
                    "Setup refused a non-air original at " + pos);
            setupOriginals.put(pos.immutable(), level.getBlockState(pos));
            setupExpected.put(pos.immutable(), state);
            level.setBlock(pos, state, FLAGS);
        }

        private Direction facing(int index) { return FACINGS[(index / 4) % FACINGS.length]; }

        private void stand(BlockPos root, Direction facing) {
            Vec3 front = Vec3.atCenterOf(root).relative(facing, 2.5);
            owner.setPos(front.x, root.getY(), front.z);
            SurvivalZoneHandler.applyTo(owner);
        }

        private void install(int index) {
            BlockPos root = roots.get(index);
            Direction facing = facing(index);
            ApplianceVariant variant = ApplianceVariant.values()[index % ApplianceVariant.values().length];
            stand(root, facing);
            owner.lookAt(EntityAnchorArgument.Anchor.EYES,
                    Vec3.atCenterOf(root.below()).relative(Direction.UP, .5));
            owner.setOldPosAndRot();
            owner.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ApplianceRegistry.DEEDS.get(variant).get()));
            long begin = System.nanoTime();
            InteractionResult nativeResult = owner.gameMode.useItemOn(owner, level, owner.getMainHandItem(),
                    InteractionHand.MAIN_HAND, new BlockHitResult(
                            Vec3.atCenterOf(root.below()).relative(Direction.UP, .5), Direction.UP, root.below(), false));
            check(nativeResult.consumesAction(), "Native deed action did not accept the placement gesture");
            boolean placed = ApplianceService.requestPlacement(owner, root.below());
            placementNs.add(System.nanoTime() - begin);
            check(placed, "Validated performance placement refused index " + index);
            var e = data().at(root);
            check(e != null && e.status == ApplianceStructures.Status.COMMITTED,
                    "Placement did not commit its indexed root");
            entries.add(e);
            ownedTerminals.add(e.terminal.immutable());
            e.cells.keySet().forEach(pos -> {
                ownedPositions.add(pos.immutable());
                ownedChunks.add(new ChunkPos(pos));
            });
        }

        private void click(ApplianceStructures.Installation e, ItemStack held) {
            stand(e.root, e.facing);
            owner.setItemInHand(InteractionHand.MAIN_HAND, held);
            Vec3 hit = Vec3.atLowerCornerOf(e.root).add(.5, .125, .5).relative(e.facing, .5);
            owner.gameMode.useItemOn(owner, level, held, InteractionHand.MAIN_HAND,
                    new BlockHitResult(hit, e.facing, e.root, false));
        }

        private void ignite(int index) {
            var e = entries.get(index);
            click(e, new ItemStack(ApplianceRegistry.TINDER.get()));
            long begin = System.nanoTime();
            click(e, new ItemStack(Items.FLINT_AND_STEEL));
            ignitionNs.add(System.nanoTime() - begin);
            check(controller(e).fuel.ignited()
                            && level.getBlockState(e.terminal).getValue(ApplianceChimneyBlock.SMOKING),
                    "Native ignition did not light the identified terminal for index " + index);
        }

        private void extinguish(int index) {
            var e = entries.get(index);
            owner.setShiftKeyDown(true);
            try {
                long begin = System.nanoTime();
                click(e, ItemStack.EMPTY);
                extinguishNs.add(System.nanoTime() - begin);
            } finally {
                owner.setShiftKeyDown(false);
            }
            check(!controller(e).fuel.ignited() && controller(e).fuel.hasWood()
                            && !level.getBlockState(e.terminal).getValue(ApplianceChimneyBlock.SMOKING),
                    "Native extinguish did not preserve partial fuel and clear its terminal");
        }

        private ApplianceStructures data() { return ApplianceStructures.get(level); }

        private ApplianceBlockEntity controller(ApplianceStructures.Installation e) {
            ApplianceBlockEntity root = ApplianceService.controller(level, e);
            check(root != null, "Missing loaded controller at " + e.root);
            return root;
        }

        private int loaded() {
            int count = 0;
            for (var e : entries) if (ApplianceService.controller(level, e) != null) count++;
            return count;
        }

        private int lit() {
            int count = 0;
            for (var e : entries) {
                ApplianceBlockEntity root = ApplianceService.controller(level, e);
                if (root != null && root.fuel.ignited()) count++;
            }
            return count;
        }

        private int smoking() {
            int count = 0;
            for (var e : entries) {
                if (!ApplianceService.available(level, e.terminal)) continue;
                BlockState state = level.getBlockState(e.terminal);
                if (state.getBlock() instanceof ApplianceChimneyBlock
                        && state.getValue(ApplianceChimneyBlock.SMOKING)) count++;
            }
            return count;
        }

        private int encodedJournalBytes() {
            try {
                ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                NbtIo.write(data().save(new CompoundTag(), level.registryAccess()), new DataOutputStream(bytes));
                return bytes.size();
            } catch (IOException ex) {
                throw new IllegalStateException("Cannot encode the performance journal sample", ex);
            }
        }

        private void finish() {
            check(loaded() == INSTALLATIONS && lit() == 0 && smoking() == 0,
                    "End transition did not retain 100 loaded/extinguished controllers");
            check(data().all().size() == initialInstallationCount + INSTALLATIONS,
                    "Scene changed unrelated installation membership");
            check(idleLevelNs.size() >= 60 && activeLevelNs.size() >= 250,
                    "Whole-level timing windows were not actually sampled");
            JsonObject report = report("passed", "");
            close();
            report.addProperty("cleanup_preserved_edits", cleanupPreservedEdits);
            report.addProperty("cleanup_remaining_own_entries", cleanupRemainingOwnEntries);
            emit(report);
            check(cleanupRemainingOwnEntries == 0 && cleanupPreservedEdits == 0,
                    "Performance fixture cleanup could not safely restore its exact originals");
            helper.succeed();
        }

        private JsonObject report(String status, String failure) {
            JsonObject report = new JsonObject();
            report.addProperty("run_id", runId.toString());
            report.addProperty("status", status);
            report.addProperty("failure", failure);
            report.addProperty("phase", phase.name());
            report.addProperty("scene_root_y", roots.isEmpty() ? -1 : roots.getFirst().getY());
            report.addProperty("scene_chunks_forced_during_setup", chunkCount);
            report.addProperty("target_loaded", INSTALLATIONS);
            report.addProperty("achieved_installed", entries.size());
            report.addProperty("currently_loaded_before_cleanup", loaded());
            report.addProperty("target_lit", LIT_TARGET);
            report.addProperty("minimum_active_loaded", minimumActiveLoaded == Integer.MAX_VALUE ? 0 : minimumActiveLoaded);
            report.addProperty("minimum_active_lit", minimumActiveLit == Integer.MAX_VALUE ? 0 : minimumActiveLit);
            report.addProperty("maximum_active_lit", maximumActiveLit);
            report.addProperty("minimum_active_smoking_terminals", minimumActiveSmoking == Integer.MAX_VALUE ? 0 : minimumActiveSmoking);
            report.addProperty("currently_lit_before_cleanup", lit());
            report.addProperty("currently_smoking_terminals_before_cleanup", smoking());
            report.addProperty("natural_active_observation_ticks", ACTIVE_TICKS);
            report.addProperty("natural_revalidation_timestamp_changes", naturalValidationIntervals.size());
            report.addProperty("largest_observed_validation_interval_ticks",
                    naturalValidationIntervals.stream().mapToLong(Long::longValue).max().orElse(0));
            report.addProperty("direct_extra_active_fuel_ticks", directExtraActiveTicks);
            report.addProperty("single_hundred_root_direct_pass_ns", rootMicroPassNs);
            report.addProperty("journal_initial_uncompressed_bytes", journalInitialBytes);
            report.addProperty("journal_scene_uncompressed_bytes", journalSceneBytes);
            report.addProperty("journal_scene_size_delta_bytes", journalSceneBytes - journalInitialBytes);
            report.addProperty("journal_initial_unrelated_entries", initialInstallationCount);
            report.addProperty("total_owned_part_cells", entries.stream().mapToInt(e -> e.cells.size()).sum());
            report.addProperty("total_actual_planning_column_positions", entries.stream().mapToInt(e -> e.planningColumnReads).sum());
            report.addProperty("explicit_validation_actual_blockstate_reads_total", revalidationReads.stream().mapToInt(Integer::intValue).sum());
            report.addProperty("explicit_validation_actual_blockstate_reads_max", revalidationReads.stream().mapToInt(Integer::intValue).max().orElse(0));
            report.addProperty("elapsed_server_game_ticks", level.getGameTime() - beginGameTime);
            report.addProperty("server_average_tick_ms_at_report",
                    level.getServer().getAverageTickTimeNanos() / 1_000_000.0);
            report.add("native_deed_and_validated_intent_placement", summary(placementNs));
            report.add("native_ignition_including_positioning_and_sync", summary(ignitionNs));
            report.add("whole_level_100_unlit_window", summary(idleLevelNs));
            report.add("whole_level_100_loaded_25_lit_window", summary(activeLevelNs));
            report.add("explicit_valid_route_revalidation_calls", summary(revalidationNs));
            report.add("direct_unlit_root_server_tick_calls", summary(idleRootCallNs));
            report.add("direct_lit_root_server_tick_calls", summary(litRootCallNs));
            report.add("native_extinguish_including_positioning_and_sync", summary(extinguishNs));
            report.addProperty("observer_actual_active_game_ticks", observedActiveTicks);
            report.addProperty("observer_owned_positions", ownedPositions.size());
            report.addProperty("observer_actually_tracked_scene_chunks", trackedSceneChunks);
            report.addProperty("observer_requested_view_distance", 4);
            if (observer != null) report.addProperty("observer_native_tracking_view", observer.getChunkTrackingView().toString());
            if (observerConnection != null) report.add("outbound_owned_scene_updates_by_phase", observerConnection.report());
            report.addProperty("network_observation_scope", "One stationary ordinary player with an embedded recording Connection. "
                    + "Counts native outbound packet objects and matching position visits, not serialized bytes or bandwidth. "
                    + "Only actual emitted chunk batches are acknowledged by the mock transport. Every owned scene chunk "
                    + "must be in the native tracked-player list and no longer pending. Ignition/extinguish must produce "
                    + "positive block-state updates; the separate 300-game-tick active phase must produce zero owned "
                    + "single/section block updates and block-entity data packets. Two native settle ticks follow transitions. "
                    + "Chunk/light/entity/particle/custom payload packets are outside these counters.");
            report.addProperty("limits", "Illustrative short-column elevated scene; setup/chunk-generation excluded from placement samples. "
                    + "Whole-level windows include all world, mock-player and test work, not isolated appliance CPU. "
                    + "One separate direct100-root pass adds one active fuel tick to25 roots; its timings are micro-samples. "
                    + "No native graphics, particles, exterior observer, real client packet bandwidth, maximum-height route or capacity claim.");
            return report;
        }

        private void emit(JsonObject report) {
            LOG.info("APPLIANCE_PERFORMANCE_JSON {}", report);
            try {
                Path file = level.getServer().getWorldPath(LevelResource.ROOT)
                        .resolve("appliance-performance-" + runId + ".json");
                Files.writeString(file, new GsonBuilder().setPrettyPrinting().create().toJson(report) + "\n",
                        StandardOpenOption.CREATE_NEW);
                LOG.info("APPLIANCE_PERFORMANCE_EVIDENCE {}", file.toAbsolutePath());
            } catch (IOException ex) {
                LOG.error("Performance JSON remains in log; evidence file could not be written: {}", ex.toString());
            }
        }

        private void close() {
            if (closed) return;
            closed = true;
            phase = Phase.CLOSED;
            NeoForge.EVENT_BUS.unregister(windows);
            // Only this fixture's known roots AND creator identity may be removed from the journal.
            if (owner != null) for (BlockPos pos : roots) {
                var e = data().at(pos);
                if (e == null || !e.root.equals(pos) || !e.creator.equals(owner.getUUID())) continue;
                data().remove(e);
                for (var row : e.cells.entrySet()) {
                    if (!ApplianceService.available(level, row.getKey())) {
                        cleanupPreservedEdits++;
                        continue;
                    }
                    if (ApplianceService.matches(level, row.getKey(), row.getValue(), e)) {
                        if (!ApplianceRoofAdapter.restore(level, row.getKey(), row.getValue().original(), row.getValue().roofData()))
                            cleanupPreservedEdits++;
                    } else if (!level.getBlockState(row.getKey()).equals(row.getValue().original())) {
                        cleanupPreservedEdits++;
                    }
                }
            }
            // Then restore only setup states still matching exactly; preserve any unrelated edit.
            for (var row : setupOriginals.entrySet()) {
                if (!ApplianceService.available(level, row.getKey())) {
                    cleanupPreservedEdits++;
                    continue;
                }
                BlockState now = level.getBlockState(row.getKey());
                if (now.equals(setupExpected.get(row.getKey()))) level.setBlock(row.getKey(), row.getValue(), FLAGS);
                else if (!now.equals(row.getValue())) cleanupPreservedEdits++;
            }
            for (BlockPos pos : roots) {
                var e = data().at(pos);
                if (e != null && owner != null && e.creator.equals(owner.getUUID())) cleanupRemainingOwnEntries++;
            }
            if (house != null) StructureRegionManager.unregisterStructure(house);
            if (owner != null) {
                new SurvivalZoneHandler().onLogout(new PlayerEvent.PlayerLoggedOutEvent(owner));
                level.getServer().getPlayerList().remove(owner);
            }
            if (observer != null) {
                new SurvivalZoneHandler().onLogout(new PlayerEvent.PlayerLoggedOutEvent(observer));
                level.getServer().getPlayerList().remove(observer);
            }
            if (observerChannel != null) observerChannel.finishAndReleaseAll();
            // Do not release global forced-chunk tickets from inside a running batch. They are not
            // reference counted; GameTestRunner owns batch-end release (same rule as deposit tests).
            if (cleanupPreservedEdits > 0) LOG.warn("Appliance performance cleanup preserved {} changed cells", cleanupPreservedEdits);
        }
    }

    /**
     * Records the native listener's outbound objects before passing them to the embedded transport.
     * In 1.21.1 both shorter Connection.send overloads delegate to this three-argument overload;
     * overriding it once avoids counting a packet twice. No synthetic update packet is injected.
     */
    private static final class RecordingConnection extends Connection {
        private final Scene scene;
        private final Map<Phase, PacketCounts> counts = new EnumMap<>(Phase.class);
        private int emittedBatchesAwaitingMockAck;
        private long acknowledgedChunkBatches;

        RecordingConnection(Scene scene) {
            super(PacketFlow.SERVERBOUND);
            this.scene = scene;
        }

        @Override
        public void send(Packet<?> packet, PacketSendListener listener, boolean flush) {
            if (isConnected()) {
                if (packet instanceof ClientboundChunkBatchFinishedPacket) emittedBatchesAwaitingMockAck++;
                if (packet instanceof ClientboundBlockUpdatePacket update) {
                    if (scene.ownedPositions.contains(update.getPos())) {
                        PacketCounts phase = current();
                        phase.singleBlockPackets++;
                        phase.blockPositionVisits++;
                        phase.uniqueBlockPositions.add(update.getPos().immutable());
                        terminalState(phase, update.getPos(), update.getBlockState());
                    }
                } else if (packet instanceof ClientboundSectionBlocksUpdatePacket update) {
                    int[] matching = {0};
                    Set<BlockPos> positions = new HashSet<>();
                    update.runUpdates((pos, state) -> {
                        if (scene.ownedPositions.contains(pos)) {
                            matching[0]++;
                            positions.add(pos.immutable());
                            terminalState(current(), pos, state);
                        }
                    });
                    if (matching[0] > 0) {
                        PacketCounts phase = current();
                        phase.sectionBlockPackets++;
                        phase.blockPositionVisits += matching[0];
                        phase.uniqueBlockPositions.addAll(positions);
                    }
                } else if (packet instanceof ClientboundBlockEntityDataPacket update) {
                    if (scene.ownedPositions.contains(update.getPos())) {
                        PacketCounts phase = current();
                        phase.blockEntityPackets++;
                        phase.blockEntityPositionVisits++;
                        phase.uniqueBlockEntityPositions.add(update.getPos().immutable());
                    }
                }
            }
            super.send(packet, listener, flush);
        }

        private PacketCounts current() { return counts.computeIfAbsent(scene.phase, key -> new PacketCounts()); }

        private void terminalState(PacketCounts phase, BlockPos pos, BlockState state) {
            if (!scene.ownedTerminals.contains(pos) || !(state.getBlock() instanceof ApplianceChimneyBlock)) return;
            if (state.getValue(ApplianceChimneyBlock.SMOKING)) phase.smokingTerminalVisits++;
            else phase.nonSmokingTerminalVisits++;
        }

        void acknowledgeEmittedBatches() {
            while (emittedBatchesAwaitingMockAck > 0) {
                scene.observer.connection.chunkSender.onChunkBatchReceivedByClient(64);
                emittedBatchesAwaitingMockAck--;
                acknowledgedChunkBatches++;
            }
            // All packet objects have already traversed the actual Connection send method. Avoid
            // retaining the embedded channel's outbound queue for this entire illustrative run.
            Object sent;
            while ((sent = scene.observerChannel.readOutbound()) != null)
                io.netty.util.ReferenceCountUtil.release(sent);
        }

        long blockPositions(Phase... phases) {
            long total = 0;
            for (Phase phase : phases) total += counts.getOrDefault(phase, new PacketCounts()).blockPositionVisits;
            return total;
        }

        long allUpdates(Phase phase) {
            PacketCounts row = counts.getOrDefault(phase, new PacketCounts());
            return row.singleBlockPackets + row.sectionBlockPackets + row.blockEntityPackets;
        }

        long terminalVisits(boolean smoking, Phase... phases) {
            long total = 0;
            for (Phase phase : phases) {
                PacketCounts row = counts.getOrDefault(phase, new PacketCounts());
                total += smoking ? row.smokingTerminalVisits : row.nonSmokingTerminalVisits;
            }
            return total;
        }

        JsonObject report() {
            JsonObject result = new JsonObject();
            result.addProperty("mock_acknowledged_actual_chunk_batches", acknowledgedChunkBatches);
            for (Phase phase : Phase.values()) {
                PacketCounts row = counts.getOrDefault(phase, new PacketCounts());
                JsonObject data = new JsonObject();
                data.addProperty("single_block_update_packets", row.singleBlockPackets);
                data.addProperty("section_blocks_update_packets", row.sectionBlockPackets);
                data.addProperty("block_entity_data_packets", row.blockEntityPackets);
                data.addProperty("matching_block_position_visits", row.blockPositionVisits);
                data.addProperty("matching_block_entity_position_visits", row.blockEntityPositionVisits);
                data.addProperty("unique_block_positions", row.uniqueBlockPositions.size());
                data.addProperty("unique_block_entity_positions", row.uniqueBlockEntityPositions.size());
                data.addProperty("smoking_terminal_state_position_visits", row.smokingTerminalVisits);
                data.addProperty("non_smoking_terminal_state_position_visits", row.nonSmokingTerminalVisits);
                result.add(phase.name().toLowerCase(java.util.Locale.ROOT), data);
            }
            return result;
        }
    }

    private static final class PacketCounts {
        long singleBlockPackets;
        long sectionBlockPackets;
        long blockEntityPackets;
        long blockPositionVisits;
        long blockEntityPositionVisits;
        long smokingTerminalVisits;
        long nonSmokingTerminalVisits;
        final Set<BlockPos> uniqueBlockPositions = new HashSet<>();
        final Set<BlockPos> uniqueBlockEntityPositions = new HashSet<>();
    }

    /** Whole-level CPU windows from actual native ticks; never mislabel these as appliance-only CPU. */
    private static final class TickWindows {
        private final Scene scene;
        private long begin;
        private Phase phase;

        TickWindows(Scene scene) { this.scene = scene; }

        @SubscribeEvent
        public void before(LevelTickEvent.Pre event) {
            if (event.getLevel() == scene.level && !scene.closed) {
                begin = System.nanoTime();
                phase = scene.phase;
            }
        }

        @SubscribeEvent
        public void after(LevelTickEvent.Post event) {
            if (event.getLevel() != scene.level || scene.closed || begin == 0) return;
            long elapsed = System.nanoTime() - begin;
            if (phase == Phase.BASELINE) scene.idleLevelNs.add(elapsed);
            if (phase == Phase.ACTIVE) scene.activeLevelNs.add(elapsed);
            begin = 0;
        }
    }

    private static JsonObject summary(List<Long> samples) {
        JsonObject out = new JsonObject();
        out.addProperty("samples", samples.size());
        if (samples.isEmpty()) return out;
        List<Long> ordered = new ArrayList<>(samples);
        Collections.sort(ordered);
        out.addProperty("mean_ms", samples.stream().mapToDouble(Long::doubleValue).average().orElse(0) / 1_000_000.0);
        out.addProperty("p50_ms", ordered.get((ordered.size() - 1) / 2) / 1_000_000.0);
        out.addProperty("p95_ms", ordered.get(Math.min(ordered.size() - 1, (int) Math.ceil(ordered.size() * .95) - 1)) / 1_000_000.0);
        out.addProperty("max_ms", ordered.getLast() / 1_000_000.0);
        return out;
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new GameTestAssertException(message);
    }
}
