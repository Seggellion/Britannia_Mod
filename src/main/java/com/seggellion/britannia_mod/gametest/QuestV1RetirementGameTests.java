package com.seggellion.britannia_mod.gametest;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.seggellion.britannia_mod.BritanniaMod;
import com.seggellion.britannia_mod.event.LegacyQuestRetirementHandler;
import com.seggellion.britannia_mod.event.QuestEventHandler;
import com.seggellion.britannia_mod.player.PlayerDataStore;
import com.seggellion.britannia_mod.quest.ClientQuestEntry;
import com.seggellion.britannia_mod.quest.QuestCleanupService;
import com.seggellion.britannia_mod.quest.QuestItemStamp;
import com.seggellion.britannia_mod.quest.QuestJournalRefresh;
import com.seggellion.britannia_mod.quest.QuestObjectiveTriggers;
import com.seggellion.britannia_mod.quest.QuestObjectiveWatcher;
import com.seggellion.britannia_mod.quest.ServerQuestTable;
import com.seggellion.britannia_mod.quest.action.*;
import com.seggellion.britannia_mod.quest.delivery.*;
import com.seggellion.britannia_mod.quest.equipment.QuestEquipmentReissuePolicy;
import com.seggellion.britannia_mod.quest.equipment.QuestEquipmentReissueService;
import com.seggellion.britannia_mod.quest.events.QuestEventHandlers;
import com.seggellion.britannia_mod.quest.handin.QuestItemHandinClient;
import com.seggellion.britannia_mod.quest.handin.QuestItemHandinReconciler;
import com.seggellion.britannia_mod.quest.handin.QuestV2Handins;
import com.seggellion.britannia_mod.quest.network.QuestServerAPI;
import com.seggellion.britannia_mod.quest.v2.*;
import com.seggellion.britannia_mod.registry.EntityRegistry;
import com.seggellion.britannia_mod.server.auth.ServerAuthRegistry;
import com.seggellion.britannia_mod.server.auth.ServerCredentials;
import com.seggellion.britannia_mod.server.http.RailsApiUrlResolver;
import com.seggellion.britannia_mod.structure.persistence.HousePersistenceOutbox;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.event.entity.item.ItemExpireEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

/** D-0323: the loader has one quest executor and retirement never replays QuestV1 state. */
@GameTestHolder(BritanniaMod.MODID)
@PrefixGameTestTemplate(false)
public final class QuestV1RetirementGameTests {
    private QuestV1RetirementGameTests() {}

    @GameTest(template = "service_npc_spawn_test_empty", batch = "quest_v1_retirement_single_executor",
            timeoutTicks = 400)
    public static void retiredAndMixedModesSelectOneExecutorWithoutLegacyReplayOrItemMutation(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        ServerPlayer first = helper.makeMockServerPlayerInLevel();
        ServerPlayer second = helper.makeMockServerPlayerInLevel();
        Optional<ServerCredentials> previous = ServerAuthRegistry.credentials(server);
        AtomicInteger journalFetches = new AtomicInteger();
        AtomicInteger deliveryFetches = new AtomicInteger();
        AtomicInteger handinInquiries = new AtomicInteger();
        AtomicInteger reissues = new AtomicInteger();
        AtomicInteger legacyActionSends = new AtomicInteger();
        AtomicInteger directLegacyApiRefusals = new AtomicInteger();
        try {
            var client = new QuestV2Client((ignoredServer, endpoint, query, body) ->
                    CompletableFuture.completedFuture(new QuestV2Client.Response(503, new byte[0], null)));
            Path retiredDirectory = Files.createTempDirectory("quest-v1-retired-");
            QuestV2Loader retired = QuestV2Loader.forGameTesting(
                    retiredDirectory, client, sink(),
                    (pending, status, reason) -> {}, Set.of(), QuestV2Feature.ServerState.ENABLED, true);
            QuestV2Runtime.installForGameTesting(server, retired);
            ServerAuthRegistry.installForGameTesting(server, ServerCredentials.forGameTesting(
                    URI.create("http://127.0.0.1:1"), UUID.randomUUID(), "retired-gametest",
                    false, Set.of(), true));

            for (QuestV2Runtime.GameplayEvent event : QuestV2Runtime.GameplayEvent.values()) {
                check(QuestV2Runtime.executor(first, event) == QuestV2Runtime.Executor.V2,
                        "retired first player was not v2 for " + event);
                check(QuestV2Runtime.executor(second, event) == QuestV2Runtime.Executor.V2,
                        "retired second player was not v2 for " + event);
            }
            check(retired.cohort(first.getUUID()) == QuestV2Feature.Cohort.RETIRED
                            && retired.cohort(second.getUUID()) == QuestV2Feature.Cohort.RETIRED,
                    "retirement left a player in the legacy cohort");

            QuestJournalRefresh.installFetcher((s, p) -> {
                journalFetches.incrementAndGet(); return Optional.of(List.of());
            }, Runnable::run);
            QuestRewardDeliveryReconciler.installPendingFetcher((s, p) -> {
                deliveryFetches.incrementAndGet();
                return CompletableFuture.completedFuture(new QuestRewardDeliveryClient.Failure("unexpected"));
            });
            QuestItemHandinReconciler.installInquiry((s, p, ids) -> {
                handinInquiries.incrementAndGet();
                return CompletableFuture.completedFuture(new QuestItemHandinClient.Failure("unexpected"));
            });
            QuestEquipmentReissueService.installTransport((p, quest, item, carried, request) -> {
                reissues.incrementAndGet(); return QuestEquipmentReissueService.Answer.unavailable("unexpected");
            });
            QuestActionDispatcher.installSender((s, body) -> {
                legacyActionSends.incrementAndGet();
                return CompletableFuture.completedFuture(new QuestActionEventClient.Failure("unexpected"));
            });

            assertSharedGameplayEventsUseOnlyV2(helper, first, legacyActionSends, "retired");

            check(QuestJournalRefresh.refresh(first, () -> {}) == QuestJournalRefresh.Request.REFUSED_COOLDOWN,
                    "retirement started a legacy journal read");
            check(!QuestRewardDeliveryReconciler.discoverPending(first).join(),
                    "retirement reported a legacy delivery listing");
            QuestItemHandinReconciler.onLogin(first);
            check(QuestEquipmentReissueService.request(first, "rowan_farming_1",
                    "britannia_mod:britannia_shovel") == QuestEquipmentReissuePolicy.Outcome.UNAVAILABLE,
                    "retirement entered the equipment reissue path");
            QuestActionDispatcher.attempt(server, legacyAction(first.getUUID()));
            QuestServerAPI.recordKill(server, first.getStringUUID(), "zombie",
                    ignored -> directLegacyApiRefusals.incrementAndGet());
            QuestServerAPI.sendTrigger(server, first.getStringUUID(), 1L, "retirement-test",
                    ignored -> directLegacyApiRefusals.incrementAndGet());
            QuestServerAPI.quitQuest(server, first.getStringUUID(), "retirement-test",
                    ignored -> directLegacyApiRefusals.incrementAndGet());
            QuestV2ConsumerGameTests.assertLegacyActionsRefused(first, "RETIRED");
            check(journalFetches.get() == 0 && deliveryFetches.get() == 0 && handinInquiries.get() == 0
                            && reissues.get() == 0 && legacyActionSends.get() == 0
                            && directLegacyApiRefusals.get() == 3,
                    "a retired legacy transport executed");

            first.getInventory().clearContent();
            ItemStack temporary = new ItemStack(Items.STICK, 3);
            CompoundTag stamp = new CompoundTag();
            stamp.putBoolean(QuestItemStamp.ITEM, true);
            stamp.putString(QuestItemStamp.OWNER_UUID, first.getStringUUID());
            stamp.putString(QuestItemStamp.QUEST_STATE_ID, "retired-state");
            stamp.putString(QuestItemStamp.TRIGGER_KEY, "destroy_ring");
            temporary.set(DataComponents.CUSTOM_DATA, CustomData.of(stamp));
            first.getInventory().setItem(0, temporary);
            var playerData = PlayerDataStore.get(first);
            playerData.syncFromShardUser("male", 17, -4, 2,
                    new com.google.gson.JsonObject(), new com.google.gson.JsonObject());
            PlayerDataStore.save(first, playerData);
            CompoundTag markers = PlayerDataStore.modDataOf(first);
            markers.putString("bank_currency_marker", "opaque-bank-evidence");
            markers.putString("legacy_quest_nbt", "opaque-legacy-evidence");
            CompoundTag wholePlayerBefore = new CompoundTag();
            first.saveWithoutId(wholePlayerBefore);
            byte[] playerBefore = bytes(first.getPersistentData().copy());
            var itemBefore = first.getInventory().getItem(0).save(first.registryAccess());
            byte[] housingBefore = bytes(HousePersistenceOutbox.get(first.serverLevel())
                    .save(new CompoundTag(), first.registryAccess()));

            assertRetiredItemEntitiesStayUnchanged(helper, first, temporary);

            QuestCleanupService.cleanupStaleLocalQuestState(first, List.of());
            QuestRewardDeliveryReconciler.reconcileNow(first);
            QuestItemHandinReconciler.onJournalRefreshed(first);
            QuestV2Loader restarted = QuestV2Loader.forGameTesting(
                    retiredDirectory, client, sink(), (pending, status, reason) -> {}, Set.of(),
                    QuestV2Feature.ServerState.ENABLED, true);
            QuestV2Runtime.installForGameTesting(server, restarted);

            CompoundTag wholePlayerAfter = new CompoundTag();
            first.saveWithoutId(wholePlayerAfter);
            check(Arrays.equals(bytes(wholePlayerBefore), bytes(wholePlayerAfter)),
                    "retirement changed player inventory or unrelated player data");
            check(Arrays.equals(playerBefore, bytes(first.getPersistentData().copy())),
                    "retirement changed PlayerData or bank/currency/legacy NBT");
            check(itemBefore.equals(first.getInventory().getItem(0).save(first.registryAccess())),
                    "retirement changed the temporary-stamped inventory stack");
            check(Arrays.equals(housingBefore, bytes(HousePersistenceOutbox.get(first.serverLevel())
                    .save(new CompoundTag(), first.registryAccess()))),
                    "retirement changed the housing outbox");

            var escort = helper.spawn(EntityRegistry.QUEST_GIVER.get(), first.blockPosition().offset(1, 0, 0));
            QuestV2ConsumerGameTests.interact(first, escort, 232L);
            escort.addTag("quest_escort_" + first.getStringUUID());
            check(LegacyQuestRetirementHandler.retire(escort) && escort.isRemoved(),
                    "legacy escort was not discarded once");
            check(!LegacyQuestRetirementHandler.retire(escort), "legacy escort was discarded twice");
            check(Arrays.equals(playerBefore, bytes(first.getPersistentData().copy()))
                            && itemBefore.equals(first.getInventory().getItem(0).save(first.registryAccess())),
                    "escort retirement rewarded, penalized, or changed an item");

            QuestV2Loader mixed = QuestV2Loader.forGameTesting(Files.createTempDirectory("quest-v2-mixed-"),
                    client, sink(), (pending, status, reason) -> {}, Set.of(first.getUUID()),
                    QuestV2Feature.ServerState.ENABLED);
            QuestV2Runtime.installForGameTesting(server, mixed);
            ServerAuthRegistry.installForGameTesting(server, ServerCredentials.forGameTesting(
                    URI.create("http://127.0.0.1:1"), UUID.randomUUID(), "mixed-gametest",
                    true, Set.of(first.getUUID()), false));
            assertSharedGameplayEventsUseOnlyV2(helper, first, legacyActionSends, "mixed v2 cohort");
            for (QuestV2Runtime.GameplayEvent event : QuestV2Runtime.GameplayEvent.values()) {
                check(QuestV2Runtime.executor(first, event) == QuestV2Runtime.Executor.V2,
                        "mixed v2 player reached legacy for " + event);
                check(QuestV2Runtime.executor(second, event) == QuestV2Runtime.Executor.LEGACY,
                        "mixed legacy player lost its existing executor for " + event);
            }
        } catch (GameTestAssertException failure) {
            throw failure;
        } catch (Throwable failure) {
            throw new GameTestAssertException("quest retirement: " + failure.getMessage());
        } finally {
            QuestJournalRefresh.resetFetcher();
            QuestRewardDeliveryReconciler.resetPendingFetcher();
            QuestItemHandinReconciler.resetInquiry();
            QuestEquipmentReissueService.resetTransport();
            QuestActionDispatcher.resetSender();
            QuestServerAPI.resetInvocationObserverForTesting();
            QuestV2Runtime.resetGameplayObserverForTesting();
            QuestRewardDeliveryReconciler.clear(server);
            QuestActionDispatcher.clear(server);
            QuestV2Runtime.remove(server);
            if (previous.isPresent()) ServerAuthRegistry.installForGameTesting(server, previous.get());
            else ServerAuthRegistry.clear(server);
            QuestV2ConsumerGameTests.removePlayers(server, first, second);
        }
        helper.succeed();
    }

    @GameTest(template = "service_npc_spawn_test_empty", batch = "quest_v1_retirement_single_executor",
            timeoutTicks = 400)
    public static void retiredProgressSurvivesReconnectAndRestartWithoutCrossPlayerLeakage(GameTestHelper helper) {
        try {
            new ProgressRestartScenario(helper).start();
        } catch (Throwable failure) {
            helper.fail("retired progress setup: " + failure.getMessage());
        }
    }

    @GameTest(template = "service_npc_spawn_test_empty", batch = "quest_v1_retirement_v2_gameplay_results",
            timeoutTicks = 800)
    public static void v2OwnedLegacyObserverFamiliesProduceV2ProgressResults(GameTestHelper helper) {
        try {
            new GameplayRefreshScenario(helper).start();
        } catch (Throwable failure) {
            helper.fail("v2 gameplay refresh setup: " + failure.getMessage());
        }
    }

    /**
     * The five legacy observer families are not correlated writes in the released V2 observation
     * contract. Their V2 executor result is therefore a fresh authoritative projection. Exercise
     * the real callers and wait for that projection, rather than treating a dispatch callback as
     * proof that production code ran.
     */
    private static final class GameplayRefreshScenario {
        private static final QuestV2Runtime.GameplayEvent[] EVENTS = {
                QuestV2Runtime.GameplayEvent.KILL,
                QuestV2Runtime.GameplayEvent.PICKUP,
                QuestV2Runtime.GameplayEvent.DESTROY,
                QuestV2Runtime.GameplayEvent.LOCATION,
                QuestV2Runtime.GameplayEvent.ESCORT_ARRIVAL
        };
        private final GameTestHelper helper;
        private final MinecraftServer server;
        private final ServerPlayer player;
        private final Optional<ServerCredentials> previousCredentials;
        private final AtomicInteger journalRequests = new AtomicInteger();
        private final AtomicInteger journalResults = new AtomicInteger();
        private final AtomicInteger legacyRequests = new AtomicInteger();
        private final QuestV2Client client;
        private QuestV2Loader loader;
        private net.minecraft.world.entity.LivingEntity killed;
        private int eventIndex;
        private int modeBaseline;
        private int priorTickCount;
        private String mode = "retired";

        private GameplayRefreshScenario(GameTestHelper helper) throws Exception {
            this.helper = helper;
            this.server = helper.getLevel().getServer();
            this.player = helper.makeMockServerPlayerInLevel();
            this.previousCredentials = ServerAuthRegistry.credentials(server);
            this.client = new QuestV2Client((ignoredServer, endpoint, query, body) -> {
                if (endpoint != RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL) {
                    return CompletableFuture.completedFuture(
                            new QuestV2Client.Response(503, new byte[0], null));
                }
                journalRequests.incrementAndGet();
                byte[] emptyJournal = ("{\"contract_version\":2,\"runs\":[],\"next_cursor\":null}")
                        .getBytes(StandardCharsets.UTF_8);
                return CompletableFuture.completedFuture(new QuestV2Client.Response(200, emptyJournal, null));
            });
            this.loader = retiredLoader();
            QuestV2Runtime.installForGameTesting(server, loader);
            QuestV2Runtime.setChannelSupportForGameTesting(server, player.getUUID(), true);
            ServerAuthRegistry.installForGameTesting(server, ServerCredentials.forGameTesting(
                    URI.create("http://127.0.0.1:1"), UUID.randomUUID(), "retired-refresh-gametest",
                    false, Set.of(), true));
            QuestServerAPI.installInvocationObserverForTesting((endpoint, playerUuid) ->
                    legacyRequests.incrementAndGet());
            ServerQuestTable.replaceFromBootstrap(player, List.of(legacyTrap(player)));
            priorTickCount = player.tickCount;
        }

        private QuestV2Loader retiredLoader() throws Exception {
            return QuestV2Loader.forGameTesting(Files.createTempDirectory("quest-v1-retired-refresh-"),
                    client, recordingSink(), (pending, status, reason) -> {}, Set.of(),
                    QuestV2Feature.ServerState.ENABLED, true);
        }

        private QuestV2Loader mixedLoader() throws Exception {
            return QuestV2Loader.forGameTesting(Files.createTempDirectory("quest-v2-mixed-refresh-"),
                    client, recordingSink(), (pending, status, reason) -> {}, Set.of(player.getUUID()),
                    QuestV2Feature.ServerState.ENABLED);
        }

        private QuestV2Loader.ClientSink recordingSink() {
            return new QuestV2Loader.ClientSink() {
                @Override public void journal(UUID playerUuid, byte[] projection) {
                    check(playerUuid.equals(player.getUUID()), "V2 progress result crossed players");
                    journalResults.incrementAndGet();
                }
                @Override public boolean terminalNotice(UUID playerUuid, byte[] notice) { return false; }
                @Override public void message(UUID playerUuid, String message) {}
            };
        }

        private void start() {
            QuestV2ConsumerGameTests.productionLogin(player);
            await(() -> journalResults.get() == 1, this::beginMode, 180);
        }

        private void beginMode() {
            eventIndex = 0;
            modeBaseline = journalResults.get();
            invokeNext();
        }

        private void invokeNext() {
            if (eventIndex == EVENTS.length) {
                check(journalResults.get() - modeBaseline == EVENTS.length,
                        mode + " did not produce one V2 progress result per legacy observer family");
                check(journalRequests.get() == journalResults.get(),
                        mode + " returned a V2 result without a V2 journal request");
                check(legacyRequests.get() == 0, mode + " invoked a legacy quest transport");
                if (mode.equals("retired")) {
                    switchToMixed();
                } else {
                    finish();
                }
                return;
            }

            QuestV2Runtime.GameplayEvent event = EVENTS[eventIndex];
            check(QuestV2Runtime.executor(player, event) == QuestV2Runtime.Executor.V2,
                    mode + " did not assign " + event + " to V2");
            int before = journalResults.get();
            invoke(event);
            await(() -> journalResults.get() == before + 1, () -> {
                check(legacyRequests.get() == 0, mode + " sent " + event + " through legacy");
                eventIndex++;
                invokeNext();
            }, 180);
        }

        private void invoke(QuestV2Runtime.GameplayEvent event) {
            switch (event) {
                case KILL -> {
                    killed = helper.spawn(EntityType.ZOMBIE, new BlockPos(1, 1, 1));
                    QuestEventHandler.onEntityDeath(new LivingDeathEvent(
                            killed, player.damageSources().playerAttack(player)));
                }
                case PICKUP -> QuestObjectiveWatcher.onItemPickedUp(player, new ItemStack(Items.DIAMOND));
                case DESTROY -> QuestObjectiveWatcher.onQuestItemDestroyed(
                        player, new ItemStack(Items.DIAMOND), player.blockPosition());
                case LOCATION -> {
                    player.tickCount = 20;
                    QuestObjectiveWatcher.onPlayerTick(player);
                }
                case ESCORT_ARRIVAL -> QuestObjectiveWatcher.fireDirect(
                        player, 232L, "retirement-trap", "escort-arrived", "escort_arrival");
                default -> throw new IllegalArgumentException("not a refresh-backed event: " + event);
            }
        }

        private void switchToMixed() {
            guarded(() -> {
                QuestEventHandlers.onQuestV2Logout(new PlayerEvent.PlayerLoggedOutEvent(player));
                loader = mixedLoader();
                QuestV2Runtime.installForGameTesting(server, loader);
                QuestV2Runtime.setChannelSupportForGameTesting(server, player.getUUID(), true);
                ServerAuthRegistry.installForGameTesting(server, ServerCredentials.forGameTesting(
                        URI.create("http://127.0.0.1:1"), UUID.randomUUID(), "mixed-refresh-gametest",
                        false, Set.of(player.getUUID()), false));
                mode = "mixed v2 cohort";
                int before = journalResults.get();
                QuestV2ConsumerGameTests.productionLogin(player);
                await(() -> journalResults.get() == before + 1, this::beginMode, 180);
            });
        }

        private void await(Supplier<Boolean> ready, ThrowingRunnable next, int attempts) {
            helper.runAfterDelay(1, () -> guarded(() -> {
                if (ready.get()) helper.runAfterDelay(1, () -> guarded(next));
                else if (attempts == 0) {
                    helper.fail("timed out waiting for " + mode + " V2 gameplay result event_index="
                            + eventIndex + " journal_requests=" + journalRequests.get()
                            + " journal_results=" + journalResults.get());
                } else {
                    await(ready, next, attempts - 1);
                }
            }));
        }

        private void guarded(ThrowingRunnable action) {
            try {
                action.run();
            } catch (Throwable failure) {
                cleanup();
                helper.fail("V2 gameplay refresh " + mode + ": " + failure.getMessage());
            }
        }

        private void finish() {
            cleanup();
            helper.succeed();
        }

        private void cleanup() {
            player.tickCount = priorTickCount;
            QuestServerAPI.resetInvocationObserverForTesting();
            ServerQuestTable.forget(player.getUUID());
            if (killed != null) killed.discard();
            QuestV2Runtime.remove(server);
            if (previousCredentials.isPresent()) {
                ServerAuthRegistry.installForGameTesting(server, previousCredentials.get());
            } else {
                ServerAuthRegistry.clear(server);
            }
            QuestV2ConsumerGameTests.removePlayers(server, player);
        }
    }

    private static final class ProgressRestartScenario {
        private static final UUID FIRST_RUN = UUID.fromString("40000000-0000-4000-8000-000000000001");
        private static final UUID SECOND_RUN = UUID.fromString("40000000-0000-4000-8000-000000000009");
        private final GameTestHelper helper;
        private final MinecraftServer server;
        private final ServerPlayer first;
        private final ServerPlayer second;
        private final Optional<ServerCredentials> previousCredentials;
        private final Path durableDirectory;
        private final QuestV2Client client;
        private QuestV2Loader loader;
        private String stage = "initial login";

        private ProgressRestartScenario(GameTestHelper helper) throws Exception {
            this.helper = helper;
            this.server = helper.getLevel().getServer();
            this.first = helper.makeMockServerPlayerInLevel();
            this.second = helper.makeMockServerPlayerInLevel();
            this.previousCredentials = ServerAuthRegistry.credentials(server);
            this.durableDirectory = Files.createTempDirectory("quest-v1-retired-progress-");
            this.client = new QuestV2Client(new ProgressExchange(first.getUUID(), second.getUUID()));
            this.loader = newLoader();
            QuestV2Runtime.installForGameTesting(server, loader);
            QuestV2Runtime.setChannelSupportForGameTesting(server, first.getUUID(), true);
            QuestV2Runtime.setChannelSupportForGameTesting(server, second.getUUID(), true);
            ServerAuthRegistry.installForGameTesting(server, ServerCredentials.forGameTesting(
                    URI.create("http://127.0.0.1:1"), UUID.randomUUID(), "retired-progress-gametest",
                    false, Set.of(), true));
        }

        private QuestV2Loader newLoader() throws Exception {
            return QuestV2Loader.forGameTesting(durableDirectory, client, sink(),
                    (pending, status, reason) -> {}, Set.of(), QuestV2Feature.ServerState.ENABLED, true);
        }

        private void start() {
            QuestV2ConsumerGameTests.productionLogin(first);
            QuestV2ConsumerGameTests.productionLogin(second);
            await(this::journalsReady, this::reconnect, 180);
        }

        private boolean journalsReady() {
            return loader.journal(first.getUUID()) != null && loader.journal(second.getUUID()) != null;
        }

        private void reconnect() {
            assertIndependentProgress(loader);
            stage = "first player reconnect";
            QuestEventHandlers.onQuestV2Logout(new PlayerEvent.PlayerLoggedOutEvent(first));
            check(loader.journal(first.getUUID()) == null && loader.journal(second.getUUID()) != null,
                    "first logout erased the second player's journal");
            QuestV2ConsumerGameTests.productionLogin(first);
            await(() -> loader.journal(first.getUUID()) != null, this::restart, 180);
        }

        private void restart() throws Exception {
            assertIndependentProgress(loader);
            stage = "durable loader restart";
            UUID replayIdentity = UUID.randomUUID();
            JsonObject durableBody = new JsonObject();
            durableBody.addProperty("contract_version", 2);
            durableBody.addProperty("player_uuid", first.getStringUUID());
            durableBody.addProperty("quest_definition_public_id", UUID.randomUUID().toString());
            durableBody.addProperty("acceptance_replay_identity", replayIdentity.toString());
            QuestV2QueueStore.Pending durable = new QuestV2QueueStore.Pending(
                    UUID.randomUUID(), first.getUUID(), QuestV2QueueStore.Kind.ACCEPTANCE, replayIdentity,
                    durableBody.toString().getBytes(StandardCharsets.UTF_8),
                    0, Long.MAX_VALUE, true);
            check(loader.queue().enqueue(durable), "durable v2 store refused the first player's row");
            QuestEventHandlers.onQuestV2Logout(new PlayerEvent.PlayerLoggedOutEvent(first));
            QuestEventHandlers.onQuestV2Logout(new PlayerEvent.PlayerLoggedOutEvent(second));
            loader = newLoader();
            QuestV2Runtime.installForGameTesting(server, loader);
            QuestV2Runtime.setChannelSupportForGameTesting(server, first.getUUID(), true);
            QuestV2Runtime.setChannelSupportForGameTesting(server, second.getUUID(), true);
            check(loader.queue().all().size() == 1
                            && loader.queue().all().getFirst().localId().equals(durable.localId())
                            && loader.queue().all().getFirst().playerUuid().equals(first.getUUID())
                            && !loader.queue().hasPending(second.getUUID()),
                    "restart lost or cross-assigned the durable v2 row");
            QuestV2ConsumerGameTests.productionLogin(first);
            QuestV2ConsumerGameTests.productionLogin(second);
            await(this::journalsReady, this::finish, 180);
        }

        private void finish() {
            assertIndependentProgress(loader);
            cleanup();
            helper.succeed();
        }

        private void assertIndependentProgress(QuestV2Loader checked) {
            var firstJournal = checked.journal(first.getUUID());
            var secondJournal = checked.journal(second.getUUID());
            check(firstJournal != null && firstJournal.size() == 1
                            && firstJournal.getFirst().runPublicId().equals(FIRST_RUN)
                            && objectiveProgress(firstJournal.getFirst()) == 2,
                    "first player's progress was lost or replaced");
            check(secondJournal != null && secondJournal.size() == 1
                            && secondJournal.getFirst().runPublicId().equals(SECOND_RUN)
                            && objectiveProgress(secondJournal.getFirst()) == 1,
                    "second player's progress was lost or replaced");
            check(firstJournal.stream().noneMatch(run -> run.runPublicId().equals(SECOND_RUN))
                            && secondJournal.stream().noneMatch(run -> run.runPublicId().equals(FIRST_RUN)),
                    "one player's progress appeared in the other player's journal");
        }

        private void await(Supplier<Boolean> ready, ThrowingRunnable next, int attempts) {
            helper.runAfterDelay(1, () -> guarded(() -> {
                if (ready.get()) helper.runAfterDelay(1, () -> guarded(next));
                else if (attempts == 0) helper.fail("timed out waiting for " + stage);
                else await(ready, next, attempts - 1);
            }));
        }

        private void guarded(ThrowingRunnable action) {
            try {
                action.run();
            } catch (Throwable failure) {
                cleanup();
                helper.fail("retired progress " + stage + ": " + failure.getMessage());
            }
        }

        private void cleanup() {
            QuestV2Runtime.remove(server);
            if (previousCredentials.isPresent()) {
                ServerAuthRegistry.installForGameTesting(server, previousCredentials.get());
            } else {
                ServerAuthRegistry.clear(server);
            }
            QuestV2ConsumerGameTests.removePlayers(server, first, second);
        }
    }

    private static final class ProgressExchange implements QuestV2Client.Exchange {
        private final UUID first;
        private final UUID second;

        private ProgressExchange(UUID first, UUID second) {
            this.first = first;
            this.second = second;
        }

        @Override
        public CompletableFuture<QuestV2Client.Response> exchange(MinecraftServer server,
                RailsApiUrlResolver.Endpoint endpoint, Map<String, String> query, byte[] body) {
            String response;
            if (endpoint == RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL) {
                UUID player = UUID.fromString(query.get("player_uuid"));
                response = journal(player);
            } else if (endpoint == RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS) {
                JsonObject requirements = QuestV2ConsumerGameTests.fixture("requirements.json")
                        .getAsJsonObject("open").deepCopy();
                requirements.addProperty("run_public_id", query.get("run_public_id"));
                response = requirements.toString();
            } else {
                return CompletableFuture.completedFuture(new QuestV2Client.Response(503, new byte[0], null));
            }
            return CompletableFuture.completedFuture(new QuestV2Client.Response(
                    200, response.getBytes(StandardCharsets.UTF_8), null));
        }

        private String journal(UUID player) {
            check(player.equals(first) || player.equals(second), "journal requested for an unknown player");
            JsonObject page = QuestV2ConsumerGameTests.fixture("journal.json")
                    .getAsJsonArray("pages").get(0).getAsJsonObject().deepCopy();
            JsonArray runs = page.getAsJsonArray("runs");
            while (runs.size() > 1) runs.remove(runs.size() - 1);
            JsonObject projection = runs.get(0).getAsJsonObject();
            JsonObject run = projection.getAsJsonObject("run");
            run.addProperty("public_id", player.equals(first)
                    ? ProgressRestartScenario.FIRST_RUN.toString()
                    : ProgressRestartScenario.SECOND_RUN.toString());
            run.addProperty("quest_title", player.equals(first) ? "First player's run" : "Second player's run");
            projection.getAsJsonObject("current_position").getAsJsonArray("objective_groups")
                    .get(0).getAsJsonObject().getAsJsonArray("objectives")
                    .get(0).getAsJsonObject().addProperty("progress", player.equals(first) ? 2 : 1);
            return page.toString();
        }
    }

    @FunctionalInterface
    private interface ThrowingRunnable {
        void run() throws Exception;
    }

    private static int objectiveProgress(QuestV2Models.Projection projection) {
        return projection.currentPosition().objectiveGroups().getFirst().objectives().getFirst().progress();
    }

    private static void assertSharedGameplayEventsUseOnlyV2(GameTestHelper helper, ServerPlayer player,
                                                             AtomicInteger legacyActionSends, String mode) {
        EnumMap<QuestV2Runtime.GameplayEvent, AtomicInteger> observations =
                new EnumMap<>(QuestV2Runtime.GameplayEvent.class);
        for (QuestV2Runtime.GameplayEvent event : QuestV2Runtime.GameplayEvent.values()) {
            observations.put(event, new AtomicInteger());
        }
        AtomicInteger legacyApiInvocations = new AtomicInteger();
        int legacyActionsBefore = legacyActionSends.get();
        ItemEntity pickedUp = null;
        net.minecraft.world.entity.LivingEntity killed = null;
        net.minecraft.world.entity.Entity giver = null;
        int priorTickCount = player.tickCount;
        ServerQuestTable.replaceFromBootstrap(player, List.of(legacyTrap(player)));
        QuestV2Runtime.installGameplayObserverForTesting((observedPlayer, event) -> {
            check(observedPlayer == player, mode + " dispatched an event for the wrong player");
            observations.get(event).incrementAndGet();
        });
        QuestServerAPI.installInvocationObserverForTesting((endpoint, playerUuid) ->
                legacyApiInvocations.incrementAndGet());
        try {
            killed = helper.spawn(EntityType.ZOMBIE, new BlockPos(1, 1, 1));
            QuestEventHandler.onEntityDeath(new LivingDeathEvent(
                    killed, player.damageSources().playerAttack(player)));

            ItemStack pickedStack = new ItemStack(Items.DIAMOND);
            pickedUp = new ItemEntity(helper.getLevel(), player.getX(), player.getY(), player.getZ(),
                    pickedStack.copy());
            helper.getLevel().addFreshEntity(pickedUp);
            QuestEventHandlers.onItemPickup(new ItemEntityPickupEvent.Post(player, pickedUp, pickedStack.copy()));

            QuestObjectiveWatcher.onQuestItemDestroyed(
                    player, new ItemStack(Items.DIAMOND), player.blockPosition());
            player.tickCount = 20;
            QuestObjectiveWatcher.onPlayerTick(player);

            QuestObjectiveWatcher.onQuestAction(player, QuestAction.CROP_HARVEST,
                    player.serverLevel(), player.blockPosition(), farmingSubject(player));
            QuestObjectiveWatcher.fireDirect(player, 232L, "retirement-trap", "escort-arrived",
                    "escort_arrival");

            giver = helper.spawn(EntityRegistry.QUEST_GIVER.get(), new BlockPos(2, 1, 2));
            QuestV2Handins.interact(player, giver);
            QuestV2Runtime.routeInteract(player, giver.getUUID());

            for (QuestV2Runtime.GameplayEvent event : QuestV2Runtime.GameplayEvent.values()) {
                check(observations.get(event).get() == 1,
                        mode + " dispatched " + event + " " + observations.get(event).get() + " times");
            }
            check(legacyApiInvocations.get() == 0,
                    mode + " invoked a legacy kill/trigger transport " + legacyApiInvocations.get() + " times");
            check(legacyActionSends.get() == legacyActionsBefore,
                    mode + " sent a farming event through the legacy action transport");
        } finally {
            player.tickCount = priorTickCount;
            QuestServerAPI.resetInvocationObserverForTesting();
            QuestV2Runtime.resetGameplayObserverForTesting();
            ServerQuestTable.forget(player.getUUID());
            if (pickedUp != null) pickedUp.discard();
            if (killed != null) killed.discard();
            if (giver != null) giver.discard();
        }
    }

    private static ClientQuestEntry legacyTrap(ServerPlayer player) {
        BlockPos center = player.blockPosition();
        QuestObjectiveTriggers triggers = new QuestObjectiveTriggers(
                new QuestObjectiveTriggers.Location("retirement-location",
                        center.offset(-1, -1, -1), center.offset(1, 1, 1)),
                new QuestObjectiveTriggers.Pickup("retirement-pickup", "minecraft:diamond"),
                new QuestObjectiveTriggers.Destroy("retirement-destroy", "minecraft:diamond",
                        center.offset(-1, -1, -1), center.offset(1, 1, 1)),
                new QuestObjectiveTriggers.ActionTrigger("retirement-farming", "crop_harvest",
                        Map.of("crop_id", "wheat"), false, Map.of()),
                List.of());
        return new ClientQuestEntry("retirement-trap", "232", "retirement-trap", "Trap giver",
                "Legacy transport trap", "Must never execute for V2", "", "active", triggers,
                ClientQuestEntry.JournalDetail.NONE);
    }

    private static QuestActionSubject farmingSubject(ServerPlayer player) {
        return QuestActionSubject.builder()
                .text("plot_key", "retirement-test")
                .text("crop_id", "wheat")
                .text("crop_cycle_uuid", UUID.randomUUID().toString())
                .text("planter_uuid", player.getStringUUID())
                .build();
    }

    private static void assertRetiredItemEntitiesStayUnchanged(GameTestHelper helper, ServerPlayer player,
                                                                ItemStack temporary) {
        BlockPos expireAt = helper.absolutePos(new BlockPos(2, 2, 2));
        ItemEntity expiring = new ItemEntity(helper.getLevel(), expireAt.getX() + 0.5D,
                expireAt.getY() + 0.5D, expireAt.getZ() + 0.5D, temporary.copy());
        helper.getLevel().addFreshEntity(expiring);
        var expiringStackBefore = expiring.getItem().save(helper.getLevel().registryAccess());
        var expiringPositionBefore = expiring.position();
        ItemExpireEvent expire = new ItemExpireEvent(expiring);
        QuestEventHandlers.onItemExpire(expire);
        check(!expiring.isRemoved(), "retirement discarded an expiring temporary-stamped item entity");
        check(expire.getExtraLife() == 0, "retirement changed an expiring item's lifetime");
        check(expiringPositionBefore.equals(expiring.position()),
                "retirement relocated an expiring temporary-stamped item entity");
        check(expiringStackBefore.equals(expiring.getItem().save(helper.getLevel().registryAccess())),
                "retirement changed an expiring temporary-stamped item stack");
        expiring.discard();

        // Keep every connected player outside resolveResponsiblePlayer's six-block fallback so
        // this exercises the stamped-but-offline-owner branch from the review finding.
        BlockPos lavaAt = player.blockPosition().above(8);
        helper.getLevel().setBlock(lavaAt, Blocks.LAVA.defaultBlockState(), 3);
        ItemStack offlineOwnerStack = temporary.copy();
        CompoundTag offlineStamp = offlineOwnerStack.getOrDefault(
                DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        offlineStamp.putString(QuestItemStamp.OWNER_UUID, UUID.randomUUID().toString());
        offlineOwnerStack.set(DataComponents.CUSTOM_DATA, CustomData.of(offlineStamp));
        ItemEntity lavaItem = new ItemEntity(helper.getLevel(), lavaAt.getX() + 0.5D,
                lavaAt.getY() + 0.1D, lavaAt.getZ() + 0.5D, offlineOwnerStack);
        helper.getLevel().addFreshEntity(lavaItem);
        // Entity#isInLava intentionally stays false during firstTick. Advance that lifecycle
        // state, then restore the fixture position before observing the retirement handler.
        lavaItem.tick();
        lavaItem.setPos(lavaAt.getX() + 0.5D, lavaAt.getY() + 0.1D, lavaAt.getZ() + 0.5D);
        lavaItem.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
        lavaItem.updateFluidHeightAndDoFluidPushing(net.minecraft.tags.FluidTags.LAVA, 0.014D);
        check(lavaItem.isInLava(), "offline-owner preservation fixture was not in lava");
        var lavaStackBefore = lavaItem.getItem().save(helper.getLevel().registryAccess());
        var lavaPositionBefore = lavaItem.position();
        QuestEventHandlers.onItemEntityTick(new EntityTickEvent.Post(lavaItem));
        check(!lavaItem.isRemoved(), "retirement discarded an offline owner's lava item entity");
        check(lavaPositionBefore.equals(lavaItem.position()),
                "retirement relocated an offline owner's lava item entity");
        check(lavaStackBefore.equals(lavaItem.getItem().save(helper.getLevel().registryAccess())),
                "retirement changed an offline owner's lava item stack");
        lavaItem.discard();
        helper.getLevel().setBlock(lavaAt, Blocks.AIR.defaultBlockState(), 3);
    }

    private static QuestV2Loader.ClientSink sink() {
        return new QuestV2Loader.ClientSink() {
            @Override public void journal(UUID playerUuid, byte[] projection) {}
            @Override public boolean terminalNotice(UUID playerUuid, byte[] notice) { return false; }
            @Override public void message(UUID playerUuid, String message) {}
        };
    }

    private static QuestActionOutboxEntry legacyAction(UUID player) {
        QuestActionSubject subject = QuestActionSubject.builder()
                .text("plot_key", "retirement-test").text("crop_id", "wheat")
                .text("crop_cycle_uuid", UUID.randomUUID().toString())
                .text("planter_uuid", player.toString()).build();
        QuestActionEvent event = new QuestActionEvent(UUID.randomUUID(), player, QuestAction.CROP_HARVEST,
                QuestActionEventProtocol.formatOccurredAt(System.currentTimeMillis()), "minecraft:overworld",
                0, 0, 0, subject, QuestActionEvent.Target.of("legacy-state", "legacy-trigger"));
        return QuestActionOutboxEntry.queued(event, System.currentTimeMillis());
    }

    private static byte[] bytes(CompoundTag tag) throws java.io.IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        NbtIo.write(tag, new DataOutputStream(bytes));
        return bytes.toByteArray();
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new GameTestAssertException(message);
    }
}
