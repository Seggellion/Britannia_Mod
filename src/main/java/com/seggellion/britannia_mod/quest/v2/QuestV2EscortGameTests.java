package com.seggellion.britannia_mod.quest.v2;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.seggellion.britannia_mod.BritanniaMod;
import com.seggellion.britannia_mod.entity.QuestGiverEntity;
import com.seggellion.britannia_mod.registry.EntityRegistry;
import com.seggellion.britannia_mod.server.http.RailsApiUrlResolver.Endpoint;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.BooleanSupplier;

/** In-world release-1 escort races and reconciliation fences. */
@GameTestHolder(BritanniaMod.MODID)
@PrefixGameTestTemplate(false)
public final class QuestV2EscortGameTests {
    private static final String TEMPLATE = "service_npc_spawn_test_empty";
    private QuestV2EscortGameTests() {}

    @GameTest(template = TEMPLATE, batch = "quest_v2_escort_crash_windows", timeoutTicks = 300)
    public static void claimSpawnAndTerminalCrashWindowsKeepCausalFacts(GameTestHelper helper) {
        run(helper, scenario -> {
            ServerPlayer player = scenario.player(new BlockPos(1, 1, 1));
            UUID route = UUID.randomUUID();
            scenario.giver(route, new BlockPos(3, 1, 1));
            Assignment request = scenario.request(player, route, new BlockPos(8, 1, 1));
            check(scenario.observations.isEmpty(), "negative control: this test inherited an observation");
            scenario.install(request);
            scenario.await(() -> scenario.loader.pendingEscortFacts(player.getUUID()) == 0,
                    "the admitted spawn fact", () -> {
                        QuestGiverEntity first = scenario.escort(request.binding());
                        check(first != null && scenario.store().assignment(request.binding()).phase()
                                        == QuestV2EscortStore.Phase.BOUND,
                                "the initial entity was not physically bound");
                        first.discard(); // crash rollback: the durable BOUND row survives, entity NBT does not.
                        scenario.restartLoader();
                        check(scenario.escort(request.binding()) == null,
                                "negative control: the discarded entity survived restart simulation");
                        scenario.manager().maintain(scenario.server);
                        QuestGiverEntity recovered = scenario.escort(request.binding());
                        check(recovered != null && recovered != first
                                        && request.binding().equals(recovered.getQuestV2EscortBinding().bindingUuid()),
                                "the restarted loader did not recover the BOUND entity");
                        scenario.manager().died(scenario.server, recovered);
                        scenario.await(() -> scenario.loader.pendingEscortFacts(player.getUUID()) == 0,
                                "the recovered terminal fact", () -> {
                                    check(recovered.isRemoved(), "the recovered terminal entity was not cleaned");
                                    check(scenario.store().assignment(request.binding()) == null
                                                    && scenario.store().tombstoneCount() == 1,
                                            "cleanup did not leave its durable stale-NBT fence");
                                    check(scenario.observationKinds().equals(
                                                    List.of("escort_spawned", "escort_died")),
                                            "the restarted lifecycle lost causal observation order");
                                    scenario.succeed();
                                });
                    });
        });
    }

    @GameTest(template = TEMPLATE, batch = "quest_v2_escort_stale_nbt_restart", timeoutTicks = 400)
    public static void staleEntityNbtCannotResurrectAfterCleanupRestart(GameTestHelper helper) {
        run(helper, scenario -> {
            ServerPlayer player = scenario.player(new BlockPos(1, 1, 1));
            UUID route = UUID.randomUUID();
            scenario.giver(route, new BlockPos(3, 1, 1));
            Assignment request = scenario.request(player, route, new BlockPos(8, 1, 1));
            check(scenario.observations.isEmpty(), "negative control: this test inherited an observation");
            scenario.install(request);
            scenario.await(() -> scenario.loader.pendingEscortFacts(player.getUUID()) == 0,
                    "the spawn fact", () -> {
                        QuestGiverEntity escort = scenario.escort(request.binding());
                        CompoundTag staleNbt = escort.saveWithoutId(new CompoundTag());
                        scenario.manager().died(scenario.server, escort);
                        scenario.await(() -> scenario.loader.pendingEscortFacts(player.getUUID()) == 0,
                                "the death fact", () -> {
                                    check(scenario.store().assignment(request.binding()) == null
                                                    && scenario.store().tombstoneCount() == 1,
                                            "negative control: cleanup had no tombstone");
                                    scenario.restartLoader();
                                    QuestGiverEntity stale = scenario.restore(staleNbt);
                                    scenario.add(stale);
                                    scenario.manager().joined(scenario.server, stale);
                                    check(stale.isRemoved(), "stale entity NBT was re-admitted after restart");
                                    check(scenario.store().assignment(request.binding()) == null
                                                    && scenario.store().tombstoneCount() == 1,
                                            "stale NBT resurrected or consumed the cleanup fence");
                                    scenario.succeed();
                                });
                    });
        });
    }

    @GameTest(template = TEMPLATE, batch = "quest_v2_escort_admission_veto", timeoutTicks = 400)
    public static void cancelledEntityAdmissionCannotPublishSpawn(GameTestHelper helper) {
        run(helper, scenario -> {
            ServerPlayer player = scenario.player(new BlockPos(1, 1, 1));
            UUID route = UUID.randomUUID();
            scenario.giver(route, new BlockPos(3, 1, 1));
            Assignment request = scenario.request(player, route, new BlockPos(8, 1, 1));
            class Veto {
                @SubscribeEvent(priority = EventPriority.LOWEST)
                public void join(EntityJoinLevelEvent event) {
                    if (event.getLevel() == helper.getLevel()
                            && event.getEntity() instanceof QuestGiverEntity entity
                            && entity.getQuestV2EscortBinding() != null) event.setCanceled(true);
                }
            }
            Veto veto = new Veto();
            NeoForge.EVENT_BUS.register(veto);
            try {
                check(scenario.observations.isEmpty(), "negative control: this test inherited an observation");
                scenario.install(request);
                QuestV2EscortStore.Assignment claim = scenario.store().assignment(request.binding());
                check(claim != null && claim.phase() == QuestV2EscortStore.Phase.CLAIMED
                                && scenario.loader.pendingEscortFacts(player.getUUID()) == 0,
                        "a cancelled admission bound or published its spawn");
                check(scenario.escort(request.binding()) == null,
                        "a cancelled entity admission left a physical escort");
                scenario.restartLoader();
                check(scenario.store().assignment(request.binding()).phase()
                                == QuestV2EscortStore.Phase.CLAIMED,
                        "the pre-admission claim did not survive loader restart");
            } finally {
                NeoForge.EVENT_BUS.unregister(veto);
            }
            scenario.manager().maintain(scenario.server);
            check(scenario.escort(request.binding()) != null
                            && scenario.store().assignment(request.binding()).phase()
                            == QuestV2EscortStore.Phase.BOUND,
                    "the durable claim did not recover after the veto was removed");
            check(scenario.observationKinds().equals(List.of("escort_spawned")),
                    "the successful admission did not publish exactly one spawn");
            scenario.await(() -> scenario.loader.pendingEscortFacts(player.getUUID()) == 0,
                    "the recovered spawn fact", scenario::succeed);
        });
    }

    @GameTest(template = TEMPLATE, batch = "quest_v2_escort_giver_contention", timeoutTicks = 400)
    public static void ambiguousGiverMappingRefusesUntilExactlyOneWorldNpcRemains(GameTestHelper helper) {
        run(helper, scenario -> {
            ServerPlayer player = scenario.player(new BlockPos(1, 1, 1));
            UUID route = UUID.randomUUID();
            QuestGiverEntity first = scenario.giver(route, new BlockPos(3, 1, 1));
            QuestGiverEntity duplicate = scenario.giver(route, new BlockPos(4, 1, 1));
            Assignment request = scenario.request(player, route, new BlockPos(8, 1, 1));

            check(scenario.observations.isEmpty(), "negative control: this test inherited an observation");
            scenario.install(request);
            check(scenario.store().assignment(request.binding()) == null && scenario.observations.isEmpty(),
                    "an ambiguous route was claimed or reported");
            duplicate.discard();
            scenario.install(request);
            check(scenario.store().assignment(request.binding()) != null,
                    "the uniquely mapped giver was not claimed");
            check(scenario.observationKinds().equals(List.of("escort_spawned")),
                    "the uniquely mapped giver did not produce one spawn fact");
            check(first.isAlive(), "the pinned giver itself was consumed");
            scenario.await(() -> scenario.loader.pendingEscortFacts(player.getUUID()) == 0,
                    "the spawned fact", scenario::succeed);
        });
    }

    @GameTest(template = TEMPLATE, batch = "quest_v2_escort_two_players", timeoutTicks = 400)
    public static void twoPlayersOnOneRouteReceiveDistinctBoundFollowers(GameTestHelper helper) {
        run(helper, scenario -> {
            ServerPlayer first = scenario.player(new BlockPos(1, 1, 1));
            ServerPlayer second = scenario.player(new BlockPos(1, 1, 2));
            UUID route = UUID.randomUUID();
            scenario.giver(route, new BlockPos(3, 1, 1));
            Assignment firstRequest = scenario.request(first, route, new BlockPos(8, 1, 1));
            Assignment secondRequest = scenario.request(second, route, new BlockPos(8, 1, 1));

            check(scenario.observations.isEmpty(), "negative control: this test inherited an observation");
            scenario.install(firstRequest); scenario.install(secondRequest);
            QuestGiverEntity firstEscort = scenario.escort(firstRequest.binding());
            QuestGiverEntity secondEscort = scenario.escort(secondRequest.binding());
            check(firstEscort != null && secondEscort != null && firstEscort != secondEscort,
                    "the route did not create two distinct escorts");
            check(scenario.manager().follows(firstEscort) && scenario.manager().follows(secondEscort),
                    "a claimed escort did not enter the follow path");
            check(firstEscort.getQuestV2EscortBinding().ownerPlayerUuid().equals(first.getUUID())
                            && secondEscort.getQuestV2EscortBinding().ownerPlayerUuid().equals(second.getUUID()),
                    "a follower was bound to the wrong player");
            check(scenario.observationKinds().equals(List.of("escort_spawned", "escort_spawned")),
                    "the two spawns were not reported once each");
            scenario.await(() -> scenario.loader.pendingEscortFacts(first.getUUID()) == 0
                            && scenario.loader.pendingEscortFacts(second.getUUID()) == 0,
                    "both spawn facts", scenario::succeed);
        });
    }

    @GameTest(template = TEMPLATE, batch = "quest_v2_escort_wrong_destination", timeoutTicks = 400)
    public static void onlyThePinnedDestinationWithBothParticipantsArrives(GameTestHelper helper) {
        run(helper, scenario -> {
            ServerPlayer player = scenario.player(new BlockPos(1, 1, 1));
            UUID route = UUID.randomUUID();
            scenario.giver(route, new BlockPos(3, 1, 1));
            BlockPos destination = helper.absolutePos(new BlockPos(8, 1, 1));
            Assignment request = scenario.requestAbsolute(player, route, destination);
            check(scenario.observations.isEmpty(), "negative control: this test inherited an observation");
            scenario.install(request);
            scenario.await(() -> scenario.loader.pendingEscortFacts(player.getUUID()) == 0,
                    "the spawn fact", () -> {
                        QuestGiverEntity escort = scenario.escort(request.binding());
                        int before = scenario.observations.size();
                        scenario.move(escort, destination); // Player is still away.
                        scenario.manager().tick(scenario.server, escort);
                        check(scenario.observations.size() == before,
                                "the escort arrived without its player");
                        BlockPos wrong = destination.offset(20, 0, 0);
                        scenario.move(player, wrong); scenario.move(escort, wrong);
                        scenario.manager().tick(scenario.server, escort);
                        check(scenario.observations.size() == before,
                                "an unbound destination produced arrival");
                        scenario.move(player, destination); scenario.move(escort, destination);
                        scenario.manager().tick(scenario.server, escort);
                        check(scenario.observations.size() == before + 1
                                        && "escort_arrived".equals(scenario.lastKind()),
                                "the pinned destination did not produce one arrival");
                        scenario.await(() -> scenario.loader.pendingEscortFacts(player.getUUID()) == 0,
                                "the arrival fact", scenario::succeed);
                    });
        });
    }

    @GameTest(template = TEMPLATE, batch = "quest_v2_escort_terminal_race", timeoutTicks = 500)
    public static void deathAndArrivalInOneTickUseTheFirstDurableTerminal(GameTestHelper helper) {
        run(helper, scenario -> {
            UUID route = UUID.randomUUID();
            scenario.giver(route, new BlockPos(3, 1, 1));
            ServerPlayer deathFirstPlayer = scenario.player(new BlockPos(1, 1, 1));
            ServerPlayer arrivalFirstPlayer = scenario.player(new BlockPos(1, 1, 2));
            BlockPos destination = helper.absolutePos(new BlockPos(8, 1, 1));
            Assignment deathFirst = scenario.requestAbsolute(deathFirstPlayer, route, destination);
            Assignment arrivalFirst = scenario.requestAbsolute(arrivalFirstPlayer, route, destination);
            check(scenario.observations.isEmpty(), "negative control: this test inherited an observation");
            scenario.install(deathFirst); scenario.install(arrivalFirst);
            scenario.await(() -> scenario.loader.pendingEscortFacts(deathFirstPlayer.getUUID()) == 0
                            && scenario.loader.pendingEscortFacts(arrivalFirstPlayer.getUUID()) == 0,
                    "both spawn facts", () -> {
                        QuestGiverEntity died = scenario.escort(deathFirst.binding());
                        QuestGiverEntity arrived = scenario.escort(arrivalFirst.binding());
                        scenario.move(deathFirstPlayer, destination); scenario.move(died, destination);
                        scenario.manager().died(scenario.server, died);
                        scenario.manager().tick(scenario.server, died);
                        scenario.move(arrivalFirstPlayer, destination); scenario.move(arrived, destination);
                        scenario.manager().tick(scenario.server, arrived);
                        scenario.manager().died(scenario.server, arrived);
                        check(scenario.observationKinds().stream().filter("escort_died"::equals).count() == 1
                                        && scenario.observationKinds().stream()
                                        .filter("escort_arrived"::equals).count() == 1,
                                "one terminal overwrote or duplicated another");
                        check(died.isRemoved() && arrived.isRemoved(),
                                "the first durable terminals were not cleaned");
                        scenario.await(() -> scenario.loader.pendingEscortFacts(deathFirstPlayer.getUUID()) == 0
                                        && scenario.loader.pendingEscortFacts(arrivalFirstPlayer.getUUID()) == 0,
                                "both terminal facts", scenario::succeed);
                    });
        });
    }

    @GameTest(template = TEMPLATE, batch = "quest_v2_escort_offline_death", timeoutTicks = 500)
    public static void offlineDeathReportsButAnUnloadedEscortDoesNotImplyDeath(GameTestHelper helper) {
        run(helper, scenario -> {
            UUID route = UUID.randomUUID();
            scenario.giver(route, new BlockPos(3, 1, 1));
            ServerPlayer unloadedOwner = scenario.player(new BlockPos(1, 1, 1));
            ServerPlayer offlineOwner = scenario.player(new BlockPos(1, 1, 2));
            Assignment unloaded = scenario.request(unloadedOwner, route, new BlockPos(8, 1, 1));
            Assignment offline = scenario.request(offlineOwner, route, new BlockPos(8, 1, 1));
            check(scenario.observations.isEmpty(), "negative control: this test inherited an observation");
            scenario.install(unloaded); scenario.install(offline);
            scenario.await(() -> scenario.loader.pendingEscortFacts(unloadedOwner.getUUID()) == 0
                            && scenario.loader.pendingEscortFacts(offlineOwner.getUUID()) == 0,
                    "both spawn facts", () -> {
                        int before = scenario.observations.size();
                        QuestGiverEntity unloadedEntity = scenario.escort(unloaded.binding());
                        unloadedEntity.remove(Entity.RemovalReason.UNLOADED_TO_CHUNK);
                        scenario.manager().maintain(scenario.server);
                        check(scenario.observations.size() == before
                                        && scenario.store().assignment(unloaded.binding()).phase()
                                        == QuestV2EscortStore.Phase.BOUND,
                                "an unloaded escort was inferred dead");

                        QuestGiverEntity offlineEntity = scenario.escort(offline.binding());
                        scenario.removePlayer(offlineOwner);
                        NeoForge.EVENT_BUS.post(new LivingDeathEvent(offlineEntity,
                                helper.getLevel().damageSources().generic()));
                        check(scenario.observations.size() == before + 1
                                        && "escort_died".equals(scenario.lastKind()),
                                "an offline owner's real death was not reported");
                        scenario.await(() -> scenario.loader.pendingEscortFacts(offlineOwner.getUUID()) == 0,
                                "the offline death fact", scenario::succeed);
                    });
        });
    }

    @GameTest(template = TEMPLATE, batch = "quest_v2_escort_late_callback", timeoutTicks = 500)
    public static void abandonThenLateOldCallbackCannotAffectTheReplacement(GameTestHelper helper) {
        run(helper, scenario -> {
            ServerPlayer player = scenario.player(new BlockPos(1, 1, 1));
            UUID route = UUID.randomUUID();
            scenario.giver(route, new BlockPos(3, 1, 1));
            Assignment old = scenario.request(player, route, new BlockPos(8, 1, 1));
            check(scenario.observations.isEmpty(), "negative control: this test inherited an observation");
            scenario.install(old);
            scenario.await(() -> scenario.loader.pendingEscortFacts(player.getUUID()) == 0,
                    "the old spawn fact", () -> {
                        QuestGiverEntity oldEntity = scenario.escort(old.binding());
                        int before = scenario.observations.size();
                        scenario.manager().requirementsRead(scenario.server, player.getUUID(),
                                new QuestV2Models.Requirements(old.run(), 9L, "terminal", "abandoned",
                                        UUID.randomUUID(), List.of(), null));
                        scenario.manager().died(scenario.server, oldEntity);
                        check(scenario.observations.size() == before,
                                "a late callback from the abandoned escort was reported");

                        Assignment replacement = scenario.request(player, route, new BlockPos(9, 1, 1));
                        scenario.install(replacement);
                        QuestGiverEntity replacementEntity = scenario.escort(replacement.binding());
                        check(replacementEntity != null && replacementEntity != oldEntity,
                                "the replacement escort was not claimed independently");
                        scenario.manager().died(scenario.server, replacementEntity);
                        check("escort_died".equals(scenario.lastKind()),
                                "control: the replacement callback did not report");
                        scenario.await(() -> scenario.loader.pendingEscortFacts(player.getUUID()) == 0,
                                "the replacement death fact", scenario::succeed);
                    });
        });
    }

    @GameTest(template = TEMPLATE, batch = "quest_v2_escort_old_cleanup", timeoutTicks = 400)
    public static void oldCleanupFenceCannotRemoveAnEntityWithANewBinding(GameTestHelper helper) {
        run(helper, scenario -> {
            QuestV2EscortStore store = scenario.store();
            UUID entityUuid = UUID.randomUUID();
            UUID owner = UUID.randomUUID();
            QuestV2EscortBinding old = scenario.binding(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                    UUID.randomUUID(), entityUuid, owner);
            QuestV2EscortStore.Fact spawn = QuestV2EscortStore.Fact.spawned(old,
                    UUID.randomUUID(), UUID.randomUUID(), "2026-12-15T14:01:00Z");
            check(store.pendingFor(owner) == 0 && scenario.observations.isEmpty(),
                    "negative control: this test inherited durable work");
            check(store.claim(new QuestV2EscortStore.Assignment(old, QuestV2EscortStore.Phase.CLAIMED,
                    spawn.body(), "minecraft:overworld", 0, 64, 0, false)), "the old claim was refused");
            check(store.markBound(old.bindingUuid()), "the old spawn was refused");
            QuestV2Models.DestinationBlock pinned = old.destinationBinding().blockPositions().getFirst();
            QuestV2EscortStore.Fact arrived = QuestV2EscortStore.Fact.arrived(old,
                    UUID.randomUUID(), UUID.randomUUID(), "2026-12-15T14:02:00Z",
                    new BlockPos(pinned.x(), pinned.y(), pinned.z()), Vec3.ZERO, Vec3.ZERO);
            check(store.captureTerminal(old.bindingUuid(), QuestV2EscortStore.Phase.ARRIVED, arrived),
                    "the old terminal was refused");
            store.retire(spawn.eventUuid()); store.retire(arrived.eventUuid());

            QuestV2EscortBinding replacement = scenario.binding(UUID.randomUUID(), UUID.randomUUID(),
                    UUID.randomUUID(), UUID.randomUUID(), entityUuid, UUID.randomUUID());
            check(store.importBound(new QuestV2EscortStore.Assignment(replacement,
                            QuestV2EscortStore.Phase.BOUND, null,
                            helper.getLevel().dimension().location().toString(), 4, 1, 1, false)),
                    "the replacement assignment was not durable");
            QuestGiverEntity entity = scenario.unmappedEntity(entityUuid, new BlockPos(4, 1, 1));
            entity.setQuestV2EscortBinding(replacement);
            scenario.add(entity);
            scenario.manager().maintain(scenario.server);
            check(!entity.isRemoved() && replacement.equals(entity.getQuestV2EscortBinding()),
                    "an old cleanup removed or cleared the replacement");
            check(store.assignment(old.bindingUuid()) == null
                            && store.assignment(replacement.bindingUuid()) != null,
                    "the old fence did not retire independently of the replacement");
            scenario.succeed();
        });
    }

    private static void run(GameTestHelper helper, ScenarioStep step) {
        Scenario scenario;
        try { scenario = new Scenario(helper); }
        catch (Throwable failure) { throw failure(failure); }
        scenario.guard(() -> step.run(scenario));
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new GameTestAssertException(message);
    }

    private static GameTestAssertException failure(Throwable failure) {
        return failure instanceof GameTestAssertException assertion ? assertion
                : new GameTestAssertException("QuestV2 escort scenario failed: " + failure);
    }

    @FunctionalInterface private interface ScenarioStep { void run(Scenario scenario) throws Exception; }
    @FunctionalInterface private interface Step { void run() throws Exception; }

    private record Assignment(UUID run, UUID objective, UUID activation, UUID binding,
                              UUID giver, BlockPos destination, ServerPlayer player) {}

    private static final class Scenario {
        final GameTestHelper helper;
        final MinecraftServer server;
        final Path durable;
        final QuestV2Loader prior;
        final QuestV2Client client;
        QuestV2Loader loader;
        final List<String> observations = new ArrayList<>();
        final List<ServerPlayer> players = new ArrayList<>();
        final List<Entity> entities = new ArrayList<>();
        private boolean cleaned;

        Scenario(GameTestHelper helper) throws IOException {
            this.helper = helper; this.server = helper.getLevel().getServer();
            this.durable = Files.createTempDirectory("quest-v2-escort-");
            this.prior = QuestV2Runtime.find(server);
            this.client = new QuestV2Client(this::exchange);
            this.loader = newLoader();
            QuestV2Runtime.installForGameTesting(server, loader);
        }

        void guard(Step step) {
            try { step.run(); }
            catch (Throwable failure) { cleanup(); throw failure(failure); }
        }

        QuestV2Escorts manager() { return loader.escortsForGameTesting(); }
        QuestV2EscortStore store() { return loader.escortStoreForGameTesting(); }

        QuestV2EscortStore reloadStore() throws IOException {
            return new QuestV2EscortStore(durable.resolve("escorts"), true,
                    QuestV2DurablePaths.realOperations());
        }

        void restartLoader() throws IOException {
            loader = newLoader();
            QuestV2Runtime.installForGameTesting(server, loader);
        }

        private QuestV2Loader newLoader() throws IOException {
            return QuestV2Loader.forGameTesting(durable, client, new SilentSink(),
                    (pending, status, reason) -> {}, Set.of(), QuestV2Feature.ServerState.ENABLED, true);
        }

        ServerPlayer player(BlockPos relative) {
            ServerPlayer player = helper.makeMockServerPlayerInLevel(); players.add(player);
            move(player, helper.absolutePos(relative)); return player;
        }

        QuestGiverEntity giver(UUID route, BlockPos relative) {
            QuestGiverEntity giver = unmappedEntity(UUID.randomUUID(), relative);
            giver.setWorldNpcPublicId(route); giver.setPersonalName("Escort Giver"); add(giver); return giver;
        }

        QuestGiverEntity unmappedEntity(UUID entityUuid, BlockPos relative) {
            QuestGiverEntity entity = EntityRegistry.QUEST_GIVER.get().create(helper.getLevel());
            if (entity == null) throw new GameTestAssertException("quest giver factory returned null");
            entity.setUUID(entityUuid); entity.setNoAi(true); entity.setNoGravity(true);
            move(entity, helper.absolutePos(relative)); return entity;
        }

        QuestGiverEntity restore(CompoundTag tag) {
            QuestGiverEntity entity = EntityRegistry.QUEST_GIVER.get().create(helper.getLevel());
            if (entity == null) throw new GameTestAssertException("quest giver factory returned null");
            entity.load(tag);
            entity.setNoAi(true);
            entity.setNoGravity(true);
            return entity;
        }

        void add(QuestGiverEntity entity) {
            check(helper.getLevel().addFreshEntity(entity), "quest giver was not added"); entities.add(entity);
        }

        Assignment request(ServerPlayer player, UUID giver, BlockPos relativeDestination) {
            return requestAbsolute(player, giver, helper.absolutePos(relativeDestination));
        }

        Assignment requestAbsolute(ServerPlayer player, UUID giver, BlockPos destination) {
            return new Assignment(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                    giver, destination, player);
        }

        void install(Assignment request) {
            QuestV2Models.DestinationBinding destination = new QuestV2Models.DestinationBinding(
                    helper.getLevel().dimension().location().toString(),
                    List.of(new QuestV2Models.DestinationBlock(request.destination().getX(),
                            request.destination().getY(), request.destination().getZ())), 2.0D, 2.0D);
            QuestV2Models.EscortAssignment assignment = new QuestV2Models.EscortAssignment(
                    request.binding(), request.activation(), "pending_spawn", null, request.giver(),
                    "test_destination", destination);
            QuestV2Models.Requirement objective = new QuestV2Models.Requirement(request.objective(),
                    "escort", "npc", request.giver().toString(), 1, "at_least", "event_count",
                    request.activation(), false, null, null,
                    new QuestV2Models.EscortRequirement(assignment));
            manager().requirementsRead(server, request.player().getUUID(),
                    new QuestV2Models.Requirements(request.run(), 1L, "active", null,
                            UUID.randomUUID(), List.of(objective), null));
        }

        QuestGiverEntity escort(UUID bindingUuid) {
            QuestV2EscortStore.Assignment assignment = store().assignment(bindingUuid);
            if (assignment == null) return null;
            Entity entity = helper.getLevel().getEntity(assignment.binding().entityUuid());
            return entity instanceof QuestGiverEntity giver ? giver : null;
        }

        QuestV2EscortBinding binding(UUID run, UUID objective, UUID activation, UUID binding,
                                     UUID entity, UUID owner) {
            BlockPos destination = helper.absolutePos(new BlockPos(8, 1, 1));
            return new QuestV2EscortBinding(run, objective, activation, binding, entity, owner,
                    UUID.randomUUID(), "test_destination", new QuestV2Models.DestinationBinding(
                    helper.getLevel().dimension().location().toString(),
                    List.of(new QuestV2Models.DestinationBlock(destination.getX(), destination.getY(),
                            destination.getZ())), 2.0D, 2.0D));
        }

        void move(Entity entity, BlockPos position) {
            entity.teleportTo(position.getX() + 0.5D, position.getY(), position.getZ() + 0.5D);
        }

        void removePlayer(ServerPlayer player) {
            if (server.getPlayerList().getPlayer(player.getUUID()) == player) server.getPlayerList().remove(player);
        }

        List<String> observationKinds() {
            return observations.stream().map(body -> JsonParser.parseString(body).getAsJsonObject()
                    .getAsJsonObject("observation").get("kind").getAsString()).toList();
        }

        String lastKind() { return observationKinds().getLast(); }

        void await(BooleanSupplier ready, String waitingFor, Step next) { await(ready, waitingFor, next, 100); }

        private void await(BooleanSupplier ready, String waitingFor, Step next, int attempts) {
            helper.runAfterDelay(1, () -> guard(() -> {
                if (ready.getAsBoolean()) next.run();
                else if (attempts == 0) throw new GameTestAssertException("timed out waiting for " + waitingFor);
                else await(ready, waitingFor, next, attempts - 1);
            }));
        }

        void succeed() { cleanup(); helper.succeed(); }

        private CompletableFuture<QuestV2Client.Response> exchange(MinecraftServer ignored, Endpoint endpoint,
                                                                   Map<String, String> query, byte[] body) {
            if (endpoint != Endpoint.QUEST_V2_OBSERVATIONS) {
                return CompletableFuture.completedFuture(new QuestV2Client.Response(503, new byte[0], null));
            }
            String sent = new String(body, StandardCharsets.UTF_8); observations.add(sent);
            JsonObject request = JsonParser.parseString(sent).getAsJsonObject();
            JsonObject receipt = new JsonObject(); receipt.addProperty("contract_version", 2);
            receipt.add("run_public_id", request.get("run_public_id"));
            receipt.add("event_uuid", request.get("event_uuid"));
            receipt.add("request_uuid", request.get("request_uuid"));
            receipt.addProperty("result", "applied"); receipt.addProperty("run_revision", 2);
            receipt.addProperty("replayed", false);
            return CompletableFuture.completedFuture(new QuestV2Client.Response(200,
                    receipt.toString().getBytes(StandardCharsets.UTF_8), null));
        }

        private void cleanup() {
            if (cleaned) return; cleaned = true;
            players.forEach(player -> loader.logout(player.getUUID()));
            for (QuestV2EscortStore.Assignment assignment : store().assignments()) {
                Entity escort = helper.getLevel().getEntity(assignment.binding().entityUuid());
                if (escort != null) escort.discard();
            }
            entities.forEach(Entity::discard);
            players.forEach(this::removePlayer);
            QuestV2Runtime.remove(server);
            if (prior != null) QuestV2Runtime.installForGameTesting(server, prior);
            try (var files = Files.walk(durable)) {
                for (Path path : files.sorted(Comparator.reverseOrder()).toList()) Files.delete(path);
            } catch (IOException ignored) {
                // The temporary directory never carries production data.
            }
        }
    }

    private static final class SilentSink implements QuestV2Loader.ClientSink {
        @Override public void journal(UUID playerUuid, byte[] allowlistedProjection) {}
        @Override public boolean terminalNotice(UUID playerUuid, byte[] fiveFieldNotice) { return true; }
        @Override public void message(UUID playerUuid, String message) {}
    }
}
