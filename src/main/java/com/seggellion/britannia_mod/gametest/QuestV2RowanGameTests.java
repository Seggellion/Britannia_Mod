package com.seggellion.britannia_mod.gametest;

import com.google.gson.JsonArray;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.seggellion.britannia_mod.BritanniaMod;
import com.seggellion.britannia_mod.block.entity.QuestGiverSpawnBlockEntity;
import com.seggellion.britannia_mod.client.gui.QuestScreenText;
import com.seggellion.britannia_mod.entity.QuestGiverEntity;
import com.seggellion.britannia_mod.player.PlayerDataStore;
import com.seggellion.britannia_mod.quest.action.QuestAction;
import com.seggellion.britannia_mod.quest.action.QuestActionDispatcher;
import com.seggellion.britannia_mod.quest.action.QuestActionEventClient;
import com.seggellion.britannia_mod.quest.action.QuestActionSubject;
import com.seggellion.britannia_mod.quest.action.QuestV2ObservationOutbox;
import com.seggellion.britannia_mod.quest.action.QuestV2Observations;
import com.seggellion.britannia_mod.quest.delivery.QuestRewardDelivery;
import com.seggellion.britannia_mod.quest.delivery.QuestRewardDeliveryClient;
import com.seggellion.britannia_mod.quest.delivery.QuestRewardDeliveryItem;
import com.seggellion.britannia_mod.quest.delivery.QuestRewardDeliveryLocalState;
import com.seggellion.britannia_mod.quest.delivery.QuestRewardDeliveryParser;
import com.seggellion.britannia_mod.quest.delivery.QuestRewardDeliveryProtocol;
import com.seggellion.britannia_mod.quest.delivery.QuestRewardDeliveryReconciler;
import com.seggellion.britannia_mod.quest.delivery.QuestRewardDeliveryService;
import com.seggellion.britannia_mod.quest.delivery.QuestV2RewardDeliveryLedger;
import com.seggellion.britannia_mod.quest.equipment.QuestEquipmentReissuePolicy;
import com.seggellion.britannia_mod.quest.equipment.QuestEquipmentReissueService;
import com.seggellion.britannia_mod.quest.handin.QuestHandinLedgerEntry;
import com.seggellion.britannia_mod.quest.handin.QuestItemHandinClient;
import com.seggellion.britannia_mod.quest.handin.QuestItemHandinReconciler;
import com.seggellion.britannia_mod.quest.handin.QuestV2HandinLedger;
import com.seggellion.britannia_mod.quest.handin.QuestV2HandinProtocol;
import com.seggellion.britannia_mod.quest.handin.QuestV2Handins;
import com.seggellion.britannia_mod.quest.v2.QuestV2Client;
import com.seggellion.britannia_mod.quest.v2.QuestV2Feature;
import com.seggellion.britannia_mod.quest.v2.QuestV2Loader;
import com.seggellion.britannia_mod.quest.v2.QuestV2Models;
import com.seggellion.britannia_mod.quest.v2.QuestV2Runtime;
import com.seggellion.britannia_mod.registry.EntityRegistry;
import com.seggellion.britannia_mod.server.auth.ServerAuthRegistry;
import com.seggellion.britannia_mod.server.auth.ServerCredentials;
import com.seggellion.britannia_mod.server.http.RailsApiUrlResolver;
import com.seggellion.britannia_mod.wildresource.WildResourceEntries;
import com.seggellion.britannia_mod.wildresource.WildResourceQuestScheduling;
import com.seggellion.britannia_mod.wildresource.WildResourceSavedData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

/** D-0323: Rowan's recreated line executes only through QuestV2 after QuestV1 retirement. */
@GameTestHolder(BritanniaMod.MODID)
@PrefixGameTestTemplate(false)
public final class QuestV2RowanGameTests {
    private QuestV2RowanGameTests() {}

    @GameTest(template = "service_npc_spawn_test_empty", batch = "quest_v2_rowan_recreated_line",
            timeoutTicks = 4000)
    public static void spawnedRowanPlaysFiveStagesInOrderForIndependentPlayers(GameTestHelper helper) {
        try {
            new RowanScenario(helper).start();
        } catch (GameTestAssertException failure) {
            throw failure;
        } catch (Throwable failure) {
            throw new GameTestAssertException("QuestV2 Rowan setup failed: " + failure.getMessage());
        }
    }

    private static final class RowanScenario {
        private static final UUID ROWAN_PUBLIC_ID =
                UUID.fromString("b0000000-0000-4000-8000-000000000233");
        private static final BlockPos ROWAN_TEST_POSITION = new BlockPos(1, 1, 1);
        private static final String[] TITLES = {
                "",
                "From Soil to Supper (1 of 5): Shovel Dung",
                "From Soil to Supper (2 of 5): Shovel Dirt",
                "From Soil to Supper (3 of 5): Fill the Water Bucket",
                "From Soil to Supper (4 of 5): Mix Fertilized Dirt",
                "From Soil to Supper (5 of 5): Plant and Harvest"
        };
        private static final String[] SUMMARIES = {
                "",
                "Rowan wants one pile of dung. Find a dung pile on bare dirt and strike it while holding your Britannia Shovel.",
                "Gather one handful of Dirt: right-click bare dirt with your Britannia Shovel. The ground stays put.",
                "Fill Rowan's bucket at the public Water Well.",
                "Bowl of dirt, add dung, bowl of water, mix. Keep the Fertilized Dirt.",
                "Hoe a public plot, fertilize it, plant your seed, water it, harvest your crop."
        };
        private static final String[] HANDIN_ITEMS = {
                "", "britannia_mod:dung", "britannia_mod:dirt", "minecraft:water_bucket",
                "britannia_mod:fertilized_dirt", "britannia_mod:carrots"
        };
        private static final QuestAction[][] ACTIONS = {
                {},
                {QuestAction.WILD_RESOURCE_HARVEST},
                {QuestAction.DIRT_GATHER},
                {QuestAction.WATER_CONTAINER_FILL},
                {QuestAction.FERTILE_DIRT_MIX},
                {QuestAction.PLOT_HOE, QuestAction.PLOT_FERTILIZE, QuestAction.CROP_PLANT,
                        QuestAction.CROP_WATER, QuestAction.CROP_HARVEST}
        };

        private final GameTestHelper helper;
        private final MinecraftServer server;
        private QuestGiverEntity rowan;
        private final ServerPlayer first;
        private final ServerPlayer second;
        private final Optional<ServerCredentials> previousCredentials;
        private final Map<UUID, PlayerState> states = new HashMap<>();
        private final RowanSink sink;
        private final QuestV2Client client;
        private final MutableClock loaderClock = new MutableClock(System.currentTimeMillis());
        private QuestV2Loader loader;
        private final Path durableDirectory;
        private final Map<UUID, Integer> acknowledgements = new HashMap<>();
        private final Map<UUID, QuestV2Client.Response> acceptanceReplays = new HashMap<>();
        private final Map<ChunkPos, Long> originalDungSchedule = new HashMap<>();
        private final AtomicInteger legacyActionRequests = new AtomicInteger();
        private final AtomicInteger legacyReissueRequests = new AtomicInteger();
        private final CompletableFuture<QuestV2Client.Response> initialFirstJournal = new CompletableFuture<>();
        private final CompletableFuture<QuestV2Client.Response> delayedFirstAcceptance = new CompletableFuture<>();
        private QuestV2Client.Response delayedFirstAcceptanceResponse;
        private boolean firstJournalHeld;
        private boolean firstAcceptanceHeld;
        private boolean futureBackoffGateObserved;
        private int firstBackoffJournalReads;
        private int acceptanceReplayCalls;
        private boolean cleaned;
        private String waitingFor = "both v2 logins";
        private int firstStage = 1;
        private int firstAction;
        private long dungExpediteSentinel;
        private BlockPos acceptedGiverPosition;
        private UUID unavailableGiverUuid;

        RowanScenario(GameTestHelper helper) throws Exception {
            this.helper = helper;
            this.server = helper.getLevel().getServer();
            this.rowan = spawnRowan();
            rememberDungSchedule();
            this.first = QuestV2ConsumerGameTests.playerBy(rowan, helper);
            this.second = helper.makeMockServerPlayerInLevel();
            second.teleportTo(rowan.getX() + 1.0D, rowan.getY(), rowan.getZ() + 1.0D);
            states.put(first.getUUID(), new PlayerState(first.getUUID(), 1));
            states.put(second.getUUID(), new PlayerState(second.getUUID(), 2));
            this.previousCredentials = ServerAuthRegistry.credentials(server);
            this.sink = new RowanSink();
            this.client = new QuestV2Client(this::exchange);
            this.durableDirectory = Files.createTempDirectory("quest-v2-rowan-");
            this.loader = QuestV2Loader.forGameTesting(durableDirectory,
                    client, sink, (pending, status, reason) -> {}, Set.of(),
                    QuestV2Feature.ServerState.ENABLED, true, loaderClock);

            QuestV2Runtime.installForGameTesting(server, loader);
            QuestV2Runtime.setChannelSupportForGameTesting(server, first.getUUID(), true);
            QuestV2Runtime.setChannelSupportForGameTesting(server, second.getUUID(), true);
            QuestV2Observations.installClientForTesting(client);
            QuestItemHandinClient.installV2ClientForTesting(client);
            ServerAuthRegistry.installForGameTesting(server, ServerCredentials.forGameTesting(
                    URI.create("http://127.0.0.1:1"), UUID.randomUUID(), "rowan-v2-gametest",
                    false, Set.of(), true));
            QuestRewardDeliveryReconciler.installPendingFetcher((ignored, owner) ->
                    CompletableFuture.completedFuture(new QuestRewardDeliveryClient.PendingFetched(
                            new QuestRewardDeliveryParser.PendingListing(owner, pendingDeliveries(owner)))));
            QuestRewardDeliveryService.installAcknowledger((ignored, request) -> {
                acknowledgements.merge(request.deliveryUuid(), 1, Integer::sum);
                return CompletableFuture.completedFuture(new QuestRewardDeliveryClient.Acknowledged(
                        new QuestRewardDeliveryProtocol.AcknowledgementResponse(1, request.deliveryUuid(),
                                "acknowledged", request.outcome().wireName(), false)));
            });
            QuestActionDispatcher.installSender((ignored, body) -> {
                legacyActionRequests.incrementAndGet();
                return CompletableFuture.completedFuture(new QuestActionEventClient.Failure("legacy_forbidden"));
            });
            QuestEquipmentReissueService.installTransport((player, quest, item, carried, request) -> {
                legacyReissueRequests.incrementAndGet();
                return QuestEquipmentReissueService.Answer.unavailable("legacy_forbidden");
            });
        }

        void start() {
            check("Rowan".equals(rowan.resolveQuestGiverApiId()), "spawned giver did not retain Rowan identity");
            check("Farmer".equals(rowan.getRoleTitle()), "spawned Rowan did not retain the Farmer title");
            first.getInventory().clearContent();
            second.getInventory().clearContent();
            QuestV2ConsumerGameTests.productionLogin(first);
            QuestV2ConsumerGameTests.productionLogin(second);
            await(() -> loader.gameplayEnabled(first.getUUID()) && ready(second),
                    this::startSecondPlayer, 240);
        }

        private boolean ready(ServerPlayer player) {
            return loader.hasLoginSession(player.getUUID()) && loader.journal(player.getUUID()) != null;
        }

        private void startSecondPlayer() throws Exception {
            check(firstJournalHeld && loader.journal(first.getUUID()) == null,
                    "the fresh-session Rowan acceptance did not begin with its initial journal in flight");
            check(loader.cohort(first.getUUID()) == QuestV2Feature.Cohort.RETIRED
                            && loader.cohort(second.getUUID()) == QuestV2Feature.Cohort.RETIRED,
                    "legacy-retired mode did not place both players in the retired cohort");
            openOffers(second);
            waitingFor = "second player's Rowan offers";
            await(() -> sink.offers(second.getUUID()).size() == 5,
                    () -> accept(second, 1), 180);
        }

        private void accept(ServerPlayer player, int stage) throws Exception {
            UUID token = sink.token(player.getUUID());
            check(token != null, "Rowan offer session had no token");
            if (player == first && stage == 1) armDungExpediteProof();
            if (player == first && stage >= 4) readChatKeys(player);
            check(loader.accept(server, player.getUUID(), token, stage - 1),
                    "Rowan stage acceptance was not enqueued");
            if (player == first && stage == 1) {
                check(firstAcceptanceHeld && delayedFirstAcceptanceResponse != null,
                        "the first Rowan acceptance was not delayed");
                check(loader.journal(first.getUUID()) == null,
                        "the initial journal completed before the fresh-session acceptance");
                first.teleportTo(rowan.getX() + 160.0D, rowan.getY(), rowan.getZ());
                check(first.distanceToSqr(rowan) > 64.0D,
                        "the player did not move away from Rowan during delayed acceptance");
                acceptedGiverPosition = rowan.blockPosition();
                unavailableGiverUuid = rowan.getUUID();
                QuestV2Runtime.logout(first);
                rowan.discard();
                helper.runAfterDelay(2, this::restartFirstAcceptance);
            }
            waitingFor = "stage " + stage + " acceptance for " + player.getUUID();
            await(() -> state(player).activeStage == stage && activeRequirements(player, stage)
                    && (player != first || stage != 1 || futureBackoffGateObserved)
                    && loader.journal(player.getUUID()) != null, () -> {
                assertAuthoredJournal(player, stage);
                if (player == first && stage == 1) {
                    long scheduled = WildResourceSavedData.get(helper.getLevel()).nextAttempt(
                            new ChunkPos(acceptedGiverPosition), WildResourceEntries.DUNG);
                    check(scheduled < dungExpediteSentinel,
                            "restarted acceptance did not expedite dung at its unavailable original Rowan giver");
                    check(acceptanceReplayCalls == 1 && loader.queue().all().isEmpty(),
                            "the backed-off Rowan acceptance did not replay and retire exactly once");
                    rowan = spawnRowan();
                    first.teleportTo(rowan.getX() + 1.0D, rowan.getY(), rowan.getZ() + 1.0D);
                }
                if (player == first && stage >= 4) assertMaterialGuidance(player, stage);
                if (player == second) {
                    publish(second, ACTIONS[1][0]);
                    waitingFor = "second player's independent stage-one progress";
                    await(() -> state(second).completedActions == 1
                                    && QuestV2ObservationOutbox.entriesFor(server, second.getUUID()).isEmpty(),
                            this::beginFirstStage, 180);
                } else {
                    beginFirstActions();
                }
            }, player == first && stage == 1 ? 1200 : 240);
        }

        private void restartFirstAcceptance() {
            try {
                check(helper.getLevel().getEntity(unavailableGiverUuid) == null,
                        "the accepted Rowan giver was still available after removal");
                QuestV2Loader restarted = QuestV2Loader.forGameTesting(durableDirectory,
                        client, sink, (pending, status, reason) -> {}, Set.of(),
                        QuestV2Feature.ServerState.ENABLED, true, loaderClock);
                check(restarted.queue().all().size() == 1,
                        "the Rowan acceptance did not survive the loader restart");
                var durable = restarted.queue().all().getFirst();
                check(durable.rowanGiver() != null
                                && durable.rowanGiver().dimension().equals(
                                        helper.getLevel().dimension().location().toString())
                                && durable.rowanGiver().x() == acceptedGiverPosition.getX()
                                && durable.rowanGiver().y() == acceptedGiverPosition.getY()
                                && durable.rowanGiver().z() == acceptedGiverPosition.getZ(),
                        "the durable Rowan acceptance lost its giver dimension or position");
                long backoffStarted = loaderClock.millis();
                restarted.queue().retryLater(durable.localId(), backoffStarted);
                restarted.queue().retryLater(durable.localId(), backoffStarted);
                durable = restarted.queue().all().getFirst();
                check(durable.attempts() == 2 && durable.nextAttemptEpochMillis() > backoffStarted,
                        "the restarted Rowan acceptance was not durably backed off into the future");
                loader = restarted;
                QuestV2Runtime.installForGameTesting(server, restarted);
                QuestV2Runtime.setChannelSupportForGameTesting(server, first.getUUID(), true);
                QuestV2ConsumerGameTests.productionLogin(first);
                waitingFor = "future-backoff Rowan journal gate";
                await(() -> firstBackoffJournalReads > 0, () -> {
                    var queued = loader.queue().all().getFirst();
                    check(queued.nextAttemptEpochMillis() > loaderClock.millis(),
                            "the Rowan retry became due before its backoff gate was observed");
                    check(acceptanceReplayCalls == 0,
                            "the backed-off Rowan acceptance replayed before its due time");
                    check(loader.journal(first.getUUID()) == null,
                            "the backed-off Rowan acceptance was installed as an ordinary refresh");
                    long scheduled = WildResourceSavedData.get(helper.getLevel()).nextAttempt(
                            new ChunkPos(acceptedGiverPosition), WildResourceEntries.DUNG);
                    check(scheduled == dungExpediteSentinel,
                            "Rowan dung expedite ran before the backed-off acceptance replay succeeded");
                    futureBackoffGateObserved = true;
                    loaderClock.advanceMillis(10_000L);
                    loader.maintain(server, first.getUUID());
                }, 600);
            } catch (Throwable failure) {
                fail(failure);
            }
        }

        private QuestGiverEntity spawnRowan() {
            QuestGiverEntity spawned = helper.spawn(EntityRegistry.QUEST_GIVER.get(), ROWAN_TEST_POSITION);
            spawned.setNoAi(true);
            spawned.setQuestGiverApiId(QuestGiverSpawnBlockEntity.ROWAN_ARCHETYPE);
            spawned.setPersonalName("Rowan");
            spawned.setWorldNpcPublicId(ROWAN_PUBLIC_ID);
            return spawned;
        }

        private void beginFirstStage() throws Exception {
            check(state(first).completedStage == 0 && state(second).completedStage == 0,
                    "one player's Rowan acceptance changed the other player's progress");
            refuseNextBeforeCurrent();
        }

        private void refuseNextBeforeCurrent() throws Exception {
            if (firstStage == 5) {
                openOffers(first);
                waitingFor = "stage five Rowan offers";
                await(() -> sink.offers(first.getUUID()).size() == 5,
                        () -> accept(first, firstStage), 180);
                return;
            }
            int before = state(first).refusals;
            openOffers(first);
            waitingFor = "Rowan offers before prerequisite refusal for stage " + (firstStage + 1);
            await(() -> sink.offers(first.getUUID()).size() == 5, () -> {
                UUID token = sink.token(first.getUUID());
                check(loader.accept(server, first.getUUID(), token, firstStage),
                        "next-stage prerequisite probe was not enqueued");
                waitingFor = "prerequisite refusal for stage " + (firstStage + 1);
                await(() -> state(first).refusals == before + 1, () -> {
                    check(state(first).completedStage == firstStage - 1
                                    && (firstStage == 1 ? state(first).activeStage == 0
                                    : state(first).terminal && state(first).activeStage == firstStage - 1),
                            "refused next stage changed Rowan progress");
                    openOffers(first);
                    waitingFor = "current stage " + firstStage + " offers after refusal";
                    await(() -> sink.offers(first.getUUID()).size() == 5,
                            () -> accept(first, firstStage), 180);
                }, 180);
            }, 180);
        }

        private void beginFirstActions() {
            firstAction = 0;
            publishNextFirstAction();
        }

        private void publishNextFirstAction() {
            QuestAction[] actions = ACTIONS[firstStage];
            if (firstAction == actions.length) {
                handInFirstStage();
                return;
            }
            QuestAction action = actions[firstAction];
            int expected = firstAction + 1;
            publish(first, action);
            waitingFor = action.wireName() + " observation for Rowan stage " + firstStage;
            await(() -> state(first).completedActions == expected
                            && QuestV2ObservationOutbox.entriesFor(server, first.getUUID()).isEmpty(),
                    () -> {
                        firstAction++;
                        publishNextFirstAction();
                    }, 240);
        }

        private void handInFirstStage() {
            Item item = BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(HANDIN_ITEMS[firstStage]))
                    .orElseThrow(() -> new GameTestAssertException(
                            "missing hand-in item " + HANDIN_ITEMS[firstStage]));
            first.getInventory().add(new ItemStack(item));
            QuestRewardDeliveryReconciler.clearPendingFetchIntervalForTesting(server, first.getUUID());
            check(QuestV2Handins.interact(first, rowan),
                    "Rowan did not offer the v2 hand-in for stage " + firstStage);
            check(QuestV2Handins.interact(first, rowan),
                    "Rowan did not confirm the v2 hand-in for stage " + firstStage);
            int completed = firstStage;
            waitingFor = "hand-in, terminal journal, and reward for Rowan stage " + completed;
            await(() -> stageSettled(completed), () -> {
                check(first.getInventory().countItem(item) == 0,
                        "stage " + completed + " hand-in item was not consumed exactly once");
                if (completed == 5) finish();
                else {
                    firstStage++;
                    refuseNextBeforeCurrent();
                }
            }, 360);
        }

        private boolean stageSettled(int stage) {
            PlayerState state = state(first);
            UUID reward = state.rewardIds.get(stage);
            return state.completedStage == stage && state.handinResults.getOrDefault(stage, 0) == 1
                    && state.handinReconciles.getOrDefault(stage, 0) == 1
                    && reward != null && acknowledgements.getOrDefault(reward, 0) == 1
                    && QuestV2RewardDeliveryLedger.find(server, reward)
                    .map(row -> row.localState() == QuestRewardDeliveryLocalState.ACKNOWLEDGED)
                    .orElse(false);
        }

        private void finish() {
            try {
                PlayerState a = state(first);
                PlayerState b = state(second);
                check(a.completedStage == 5 && a.observations == 9,
                        "first player did not complete all nine Rowan farming observations");
                check(a.refusals == 4, "each next Rowan stage was not refused before its prerequisite");
                check(a.handinPrepares.values().stream().mapToInt(Integer::intValue).sum() == 5
                                && a.handinResults.values().stream().mapToInt(Integer::intValue).sum() == 5
                                && a.handinReconciles.values().stream().mapToInt(Integer::intValue).sum() == 5,
                        "a Rowan hand-in did not execute prepare/result/reconcile exactly once");
                check(b.completedStage == 0 && b.activeStage == 1 && b.completedActions == 1
                                && b.observations == 1,
                        "second player's Rowan progress was not independent");
                for (int stage = 1; stage <= 5; stage++) {
                    UUID reward = a.rewardIds.get(stage);
                    check(reward != null && acknowledgements.getOrDefault(reward, 0) == 1,
                            "stage " + stage + " reward was not acknowledged exactly once");
                    check(PlayerDataStore.hasDeliveryProof(first, reward),
                            "stage " + stage + " reward lacks permanent delivery proof");
                }
                check(first.getInventory().countItem(Items.EMERALD) == 5,
                        "the five Rowan completion rewards were not each inserted exactly once");
                QuestRewardDeliveryReconciler.clearPendingFetchIntervalForTesting(server, first.getUUID());
                QuestRewardDeliveryReconciler.discoverPending(first).thenRun(() -> server.execute(() -> {
                    try {
                        for (UUID reward : a.rewardIds.values()) {
                            check(acknowledgements.getOrDefault(reward, 0) == 1,
                                    "a listed Rowan reward was delivered twice");
                        }
                        check(QuestEquipmentReissueService.request(first, "rowan_farming_5",
                                        "britannia_mod:farming_hoe")
                                        == QuestEquipmentReissuePolicy.Outcome.UNAVAILABLE,
                                "retired Rowan equipment recovery entered a legacy path");
                        check(legacyActionRequests.get() == 0 && legacyReissueRequests.get() == 0,
                                "Rowan-specific behavior sent a legacy request");
                        cleanup();
                        helper.succeed();
                    } catch (Throwable failure) {
                        fail(failure);
                    }
                }));
            } catch (Throwable failure) {
                fail(failure);
            }
        }

        private void openOffers(ServerPlayer player) {
            sink.clearOffers(player.getUUID());
            check(QuestV2Runtime.routeInteract(player, rowan.getUUID()),
                    "spawned Rowan interaction did not route through v2");
        }

        private void assertAuthoredJournal(ServerPlayer player, int stage) {
            List<QuestV2Models.Projection> journal = loader.journal(player.getUUID());
            check(journal != null && journal.size() == 1, "Rowan journal did not contain one active run");
            check(TITLES[stage].equals(journal.getFirst().questTitle())
                            && SUMMARIES[stage].equals(journal.getFirst().questSummary()),
                    "Rowan journal did not retain the authored stage text");
        }

        private void assertMaterialGuidance(ServerPlayer player, int stage) {
            List<String> messages = readChatKeys(player);
            long headings = messages.stream().filter(QuestScreenText.ROWAN_GATHER_AGAIN::equals).count();
            long materials = messages.stream().filter(QuestScreenText.ROWAN_GATHER_LINE::equals).count();
            check(headings == 1 && materials == 3,
                    "Rowan stage " + stage + " did not send its one heading and three material guidance lines");
        }

        private List<String> readChatKeys(ServerPlayer player) {
            var channel = (io.netty.channel.embedded.EmbeddedChannel)
                    player.connection.getConnection().channel();
            channel.flushOutbound();
            List<String> messages = new ArrayList<>();
            Object packet;
            while ((packet = channel.outboundMessages().poll()) != null) collectChatKey(packet, messages);
            return messages;
        }

        private void collectChatKey(Object packet, List<String> messages) {
            if (packet instanceof ClientboundBundlePacket bundle) {
                bundle.subPackets().forEach(nested -> collectChatKey(nested, messages));
            } else if (packet instanceof ClientboundSystemChatPacket chat) {
                messages.add(chat.content().getContents() instanceof TranslatableContents translatable
                        ? translatable.getKey() : chat.content().getString());
            }
        }

        private void rememberDungSchedule() {
            ChunkPos origin = new ChunkPos(rowan.blockPosition());
            WildResourceSavedData data = WildResourceSavedData.get(helper.getLevel());
            int radius = WildResourceQuestScheduling.DEFAULT_CHUNK_RADIUS;
            for (int x = -radius; x <= radius; x++) {
                for (int z = -radius; z <= radius; z++) {
                    ChunkPos chunk = new ChunkPos(origin.x + x, origin.z + z);
                    originalDungSchedule.put(chunk, data.nextAttempt(chunk, WildResourceEntries.DUNG));
                }
            }
        }

        private void armDungExpediteProof() {
            dungExpediteSentinel = helper.getLevel().getGameTime() + 1_000_000L;
            WildResourceSavedData.get(helper.getLevel()).scheduleAttempt(
                    new ChunkPos(rowan.blockPosition()), WildResourceEntries.DUNG, dungExpediteSentinel);
        }

        private boolean activeRequirements(ServerPlayer player, int stage) {
            PlayerState state = state(player);
            List<QuestV2Models.Requirements> requirements = loader.activeRequirements(player.getUUID());
            return state.activeStage == stage && requirements.size() == 1
                    && requirements.getFirst().runPublicId().equals(state.runId)
                    && requirements.getFirst().objectives().size() == ACTIONS[stage].length + 1;
        }

        private void publish(ServerPlayer player, QuestAction action) {
            List<UUID> events = QuestActionDispatcher.publish(player, action, player.serverLevel(),
                    player.blockPosition(), subject(player, action));
            check(events.size() == 1, action.wireName() + " did not enqueue exactly one v2 observation");
        }

        private QuestActionSubject subject(ServerPlayer player, QuestAction action) {
            QuestActionSubject.Builder builder = QuestActionSubject.builder();
            return switch (action) {
                case WILD_RESOURCE_HARVEST -> builder.text("resource_id", "britannia_mod:dung").build();
                case DIRT_GATHER -> builder.text("item_id", "britannia_mod:dirt").build();
                case WATER_CONTAINER_FILL -> builder.text("container_item_id", "minecraft:water_bucket")
                        .text("source", QuestAction.SOURCE_WELL).build();
                case FERTILE_DIRT_MIX -> builder.text("output_item_id", "britannia_mod:fertilized_dirt").build();
                case PLOT_HOE, PLOT_FERTILIZE -> builder.text("plot_key", "rowan-gametest")
                        .flag("community_plot", true).build();
                case CROP_PLANT, CROP_HARVEST -> builder.text("plot_key", "rowan-gametest")
                        .text("crop_id", "carrots").text("crop_cycle_uuid", cycle(player).toString())
                        .text("planter_uuid", player.getStringUUID()).build();
                case CROP_WATER -> builder.text("plot_key", "rowan-gametest")
                        .text("crop_id", "carrots").text("crop_cycle_uuid", cycle(player).toString())
                        .number("hydration", 1).build();
                default -> throw new IllegalArgumentException("unexpected Rowan action " + action);
            };
        }

        private UUID cycle(ServerPlayer player) {
            return named("cycle-" + player.getUUID());
        }

        private CompletableFuture<QuestV2Client.Response> exchange(MinecraftServer ignored,
                RailsApiUrlResolver.Endpoint endpoint, Map<String, String> query, byte[] body) {
            try {
                int status = 200;
                String response;
                switch (endpoint) {
                    case QUEST_V2_OFFERS -> {
                        check(ROWAN_PUBLIC_ID.toString().equals(query.get("giver_public_id")),
                                "giver-specific offers did not carry Rowan's WorldNpc public id");
                        response = offersBody();
                    }
                    case QUEST_V2_ACCEPTANCES -> {
                        JsonObject request = json(body);
                        UUID replayIdentity = UUID.fromString(
                                request.get("acceptance_replay_identity").getAsString());
                        QuestV2Client.Response replayed = acceptanceReplays.get(replayIdentity);
                        if (replayed != null) {
                            acceptanceReplayCalls++;
                            return CompletableFuture.completedFuture(replayed);
                        }
                        PlayerState state = states.get(UUID.fromString(request.get("player_uuid").getAsString()));
                        int stage = stageForDefinition(UUID.fromString(
                                request.get("quest_definition_public_id").getAsString()));
                        if (stage != state.completedStage + 1
                                || state.activeStage != 0 && !state.terminal) {
                            state.refusals++;
                            status = 409;
                            response = "{\"contract_version\":2,\"result\":\"refused\","
                                    + "\"reason\":\"prerequisite_unmet\"}";
                        } else {
                            state.start(stage);
                            JsonObject answer = new JsonObject();
                            answer.addProperty("contract_version", 2);
                            answer.addProperty("result", "accepted");
                            answer.addProperty("replayed", false);
                            answer.addProperty("run_public_id", state.runId.toString());
                            answer.add("quest_definition_public_id", request.get("quest_definition_public_id"));
                            answer.addProperty("quest_version_public_id", version(stage).toString());
                            answer.addProperty("quest_publication_public_id", publication(stage).toString());
                            answer.add("acceptance_replay_identity", request.get("acceptance_replay_identity"));
                            response = answer.toString();
                            QuestV2Client.Response accepted = response(200, response);
                            acceptanceReplays.put(replayIdentity, accepted);
                            if (state.playerUuid.equals(first.getUUID()) && stage == 1
                                    && !firstAcceptanceHeld) {
                                firstAcceptanceHeld = true;
                                delayedFirstAcceptanceResponse = accepted;
                                return delayedFirstAcceptance;
                            }
                        }
                    }
                    case QUEST_V2_JOURNAL -> {
                        UUID playerUuid = UUID.fromString(query.get("player_uuid"));
                        if (playerUuid.equals(first.getUUID()) && !firstJournalHeld) {
                            firstJournalHeld = true;
                            return initialFirstJournal;
                        }
                        if (playerUuid.equals(first.getUUID()) && state(first).activeStage == 1) {
                            firstBackoffJournalReads++;
                        }
                        response = journalBody(states.get(playerUuid));
                    }
                    case QUEST_V2_REQUIREMENTS -> response = requirementsBody(
                            states.get(UUID.fromString(query.get("player_uuid"))));
                    case QUEST_V2_OBSERVATIONS -> response = observation(body);
                    case QUEST_V2_HANDINS -> response = prepare(body);
                    case QUEST_V2_HANDIN_RESULT -> response = result(body);
                    case QUEST_V2_HANDIN_RECONCILE -> response = reconcile(body);
                    default -> {
                        status = 503;
                        response = "";
                    }
                }
                return CompletableFuture.completedFuture(new QuestV2Client.Response(status,
                        response.getBytes(StandardCharsets.UTF_8), null));
            } catch (Throwable failure) {
                return CompletableFuture.failedFuture(failure);
            }
        }

        private String offersBody() {
            JsonObject root = new JsonObject();
            root.addProperty("contract_version", 2);
            JsonArray offers = new JsonArray();
            for (int stage = 1; stage <= 5; stage++) {
                JsonObject offer = new JsonObject();
                offer.addProperty("quest_definition_public_id", definition(stage).toString());
                offer.addProperty("quest_version_public_id", version(stage).toString());
                offer.addProperty("quest_publication_public_id", publication(stage).toString());
                offer.addProperty("quest_title", TITLES[stage]);
                offer.addProperty("quest_summary", SUMMARIES[stage]);
                offers.add(offer);
            }
            root.add("offers", offers);
            return root.toString();
        }

        private String journalBody(PlayerState state) {
            JsonObject root = new JsonObject();
            root.addProperty("contract_version", 2);
            JsonArray runs = new JsonArray();
            if (state.activeStage != 0) runs.add(projection(state));
            root.add("runs", runs);
            root.add("next_cursor", JsonNull.INSTANCE);
            return root.toString();
        }

        private JsonObject projection(PlayerState state) {
            int stage = state.activeStage;
            JsonObject projection = new JsonObject();
            projection.addProperty("contract_version", 2);
            JsonObject run = new JsonObject();
            run.addProperty("public_id", state.runId.toString());
            run.addProperty("status", state.terminal ? "terminal" : "active");
            if (state.terminal) run.addProperty("outcome", "success");
            else run.add("outcome", JsonNull.INSTANCE);
            run.addProperty("revision", state.revision);
            run.addProperty("quest_definition_public_id", definition(stage).toString());
            run.addProperty("quest_version_public_id", version(stage).toString());
            run.addProperty("quest_publication_public_id", publication(stage).toString());
            run.addProperty("quest_title", TITLES[stage]);
            run.addProperty("quest_summary", SUMMARIES[stage]);
            projection.add("run", run);
            JsonObject position = new JsonObject();
            position.addProperty("node_public_id", node(state).toString());
            JsonArray groups = new JsonArray();
            JsonObject group = new JsonObject();
            group.addProperty("public_id", named("group-" + state.runId).toString());
            group.addProperty("composition", "sequence");
            JsonArray objectives = new JsonArray();
            for (int index = 0; index < ACTIONS[stage].length; index++) {
                objectives.add(projectedObjective(actionObjective(state, index),
                        index < state.completedActions || state.terminal,
                        ACTIONS[stage][index].wireName()));
            }
            objectives.add(projectedObjective(deliverObjective(state), state.terminal, "Return to Rowan"));
            group.add("objectives", objectives);
            groups.add(group);
            position.add("objective_groups", groups);
            position.add("objectives", new JsonArray());
            position.add("choices", new JsonArray());
            projection.add("current_position", position);
            return projection;
        }

        private JsonObject projectedObjective(UUID id, boolean complete, String label) {
            JsonObject objective = new JsonObject();
            objective.addProperty("public_id", id.toString());
            objective.addProperty("progress", complete ? 1 : 0);
            objective.addProperty("target", 1);
            objective.addProperty("complete", complete);
            objective.addProperty("label", label);
            return objective;
        }

        private String requirementsBody(PlayerState state) {
            if (state.terminal) {
                JsonObject terminal = QuestV2ConsumerGameTests.fixture("requirements.json")
                        .getAsJsonObject("terminal").deepCopy();
                terminal.addProperty("run_public_id", state.runId.toString());
                terminal.addProperty("run_revision", state.revision);
                terminal.addProperty("node_public_id", node(state).toString());
                JsonObject notice = terminal.getAsJsonObject("terminal_notice").getAsJsonObject("run");
                notice.addProperty("public_id", state.runId.toString());
                notice.addProperty("revision", state.revision);
                return terminal.toString();
            }
            JsonObject root = new JsonObject();
            root.addProperty("contract_version", 2);
            root.addProperty("run_public_id", state.runId.toString());
            root.addProperty("run_revision", state.revision);
            root.addProperty("run_status", "active");
            root.add("run_outcome", JsonNull.INSTANCE);
            root.addProperty("node_public_id", node(state).toString());
            JsonArray objectives = new JsonArray();
            for (int index = 0; index < ACTIONS[state.activeStage].length; index++) {
                boolean complete = index < state.completedActions;
                JsonObject objective = requirement(actionObjective(state, index), "action", "action",
                        ACTIONS[state.activeStage][index].wireName(), "event_count", complete);
                objectives.add(objective);
            }
            JsonObject deliver = requirement(deliverObjective(state), "deliver", "item",
                    HANDIN_ITEMS[state.activeStage], "consumption", false);
            deliver.addProperty("recipient_key", ROWAN_PUBLIC_ID.toString());
            if (state.completedActions < ACTIONS[state.activeStage].length) {
                deliver.add("activation_public_id", JsonNull.INSTANCE);
            }
            objectives.add(deliver);
            root.add("objectives", objectives);
            root.add("terminal_notice", JsonNull.INSTANCE);
            return root.toString();
        }

        private JsonObject requirement(UUID id, String type, String referenceType, String key,
                                       String policy, boolean complete) {
            JsonObject objective = new JsonObject();
            objective.addProperty("public_id", id.toString());
            objective.addProperty("objective_type", type);
            objective.addProperty("reference_type", referenceType);
            objective.addProperty("reference_key", key);
            objective.addProperty("quantity", 1);
            objective.addProperty("comparator", "at_least");
            objective.addProperty("progress_policy", policy);
            if (complete) objective.add("activation_public_id", JsonNull.INSTANCE);
            else objective.addProperty("activation_public_id", named("activation-" + id).toString());
            objective.addProperty("complete", complete);
            return objective;
        }

        private String observation(byte[] body) {
            JsonObject request = json(body);
            UUID run = UUID.fromString(request.get("run_public_id").getAsString());
            PlayerState state = stateForRun(run);
            String action = request.getAsJsonObject("observation").get("action").getAsString();
            QuestAction expected = ACTIONS[state.activeStage][state.completedActions];
            check(expected.wireName().equals(action), "Rails stub received Rowan actions out of order");
            state.completedActions++;
            state.observations++;
            state.revision++;
            JsonObject answer = QuestV2ConsumerGameTests.fixture("observation_receipts.json")
                    .getAsJsonObject("applied").deepCopy();
            answer.add("run_public_id", request.get("run_public_id"));
            answer.add("event_uuid", request.get("event_uuid"));
            answer.add("request_uuid", request.get("request_uuid"));
            answer.addProperty("run_revision", state.revision);
            return answer.toString();
        }

        private String prepare(byte[] body) {
            JsonObject request = json(body);
            PlayerState state = stateForRun(UUID.fromString(request.get("run_public_id").getAsString()));
            int stage = state.activeStage;
            state.handinPrepares.merge(stage, 1, Integer::sum);
            JsonObject answer = QuestV2ConsumerGameTests.fixture("handin_envelopes.json")
                    .getAsJsonObject("cases").getAsJsonObject("prepare_applied")
                    .getAsJsonObject("response").deepCopy();
            for (String field : List.of("request_uuid", "handin_uuid", "run_public_id", "objective_public_id")) {
                answer.add(field, request.get(field));
            }
            answer.addProperty("activation_public_id",
                    named("activation-" + deliverObjective(state)).toString());
            JsonObject item = answer.getAsJsonArray("required_items").get(0).getAsJsonObject();
            item.addProperty("id", HANDIN_ITEMS[stage]);
            item.addProperty("count", 1);
            answer.addProperty("run_revision", state.revision);
            return answer.toString();
        }

        private String result(byte[] body) {
            JsonObject request = json(body);
            QuestHandinLedgerEntry row = QuestV2HandinLedger.find(server,
                    UUID.fromString(request.get("handin_uuid").getAsString())).orElseThrow();
            PlayerState state = stateForRun(row.v2().run());
            int stage = state.activeStage;
            state.handinResults.merge(stage, 1, Integer::sum);
            check(state.handinResults.get(stage) == 1, "Rowan hand-in result was posted twice");
            state.completedStage = stage;
            state.terminal = true;
            state.revision++;
            state.rewardIds.put(stage, named("reward-" + state.slot + "-" + stage));
            JsonObject answer = QuestV2ConsumerGameTests.fixture("handin_envelopes.json")
                    .getAsJsonObject("cases").getAsJsonObject("result_consumed")
                    .getAsJsonObject("response").deepCopy();
            answer.add("handin_uuid", request.get("handin_uuid"));
            answer.add("request_uuid", request.get("request_uuid"));
            answer.addProperty("run_public_id", row.v2().run().toString());
            answer.addProperty("objective_public_id", row.v2().objective().toString());
            answer.addProperty("run_revision", state.revision);
            return answer.toString();
        }

        private String reconcile(byte[] body) {
            JsonObject request = json(body);
            UUID handin = UUID.fromString(request.getAsJsonArray("handin_uuids").get(0).getAsString());
            QuestHandinLedgerEntry saved = QuestV2HandinLedger.find(server, handin).orElseThrow();
            PlayerState state = stateForRun(saved.v2().run());
            int stage = state.activeStage;
            state.handinReconciles.merge(stage, 1, Integer::sum);
            QuestRewardDeliveryReconciler.clearPendingFetchIntervalForTesting(server, state.playerUuid);
            JsonObject answer = QuestV2ConsumerGameTests.fixture("handin_envelopes.json")
                    .getAsJsonObject("cases").getAsJsonObject("reconcile")
                    .getAsJsonObject("response").deepCopy();
            JsonObject consumed = answer.getAsJsonArray("handins").get(0).getAsJsonObject().deepCopy();
            consumed.addProperty("handin_uuid", handin.toString());
            consumed.add("required_items", QuestV2HandinProtocol.items(saved.v2().required(), false));
            consumed.add("removed_items", QuestV2HandinProtocol.items(saved.proof(), true));
            JsonArray rows = new JsonArray();
            rows.add(consumed);
            answer.add("handins", rows);
            answer.add("request_uuid", request.get("request_uuid"));
            return answer.toString();
        }

        private List<QuestRewardDelivery> pendingDeliveries(UUID owner) {
            PlayerState state = states.get(owner);
            if (state == null) return List.of();
            List<QuestRewardDelivery> deliveries = new ArrayList<>();
            for (Map.Entry<Integer, UUID> reward : state.rewardIds.entrySet()) {
                int stage = reward.getKey();
                deliveries.add(new QuestRewardDelivery(reward.getValue(), 0L, "",
                        "v2:" + runForStage(state, stage) + ":" + publication(stage) + ":reward:item:" + stage,
                        List.of(new QuestRewardDeliveryItem("minecraft:emerald", 1, false)),
                        "pending", "2026-12-17T00:00:00Z"));
            }
            return List.copyOf(deliveries);
        }

        private UUID runForStage(PlayerState state, int stage) {
            return state.runIds.get(stage);
        }

        private PlayerState state(ServerPlayer player) {
            return states.get(player.getUUID());
        }

        private PlayerState stateForRun(UUID run) {
            return states.values().stream().filter(state -> run.equals(state.runId)).findFirst().orElseThrow();
        }

        private int stageForDefinition(UUID id) {
            for (int stage = 1; stage <= 5; stage++) if (definition(stage).equals(id)) return stage;
            throw new IllegalArgumentException("unknown Rowan definition " + id);
        }

        private UUID definition(int stage) { return named("rowan-definition-" + stage); }
        private UUID version(int stage) { return named("rowan-version-" + stage); }
        private UUID publication(int stage) { return named("rowan-publication-" + stage); }
        private UUID node(PlayerState state) { return named("rowan-node-" + state.runId); }
        private UUID actionObjective(PlayerState state, int index) {
            return named("rowan-action-" + state.runId + "-" + index);
        }
        private UUID deliverObjective(PlayerState state) { return named("rowan-deliver-" + state.runId); }
        private static UUID named(String value) {
            return UUID.nameUUIDFromBytes(value.getBytes(StandardCharsets.UTF_8));
        }

        private JsonObject json(byte[] body) {
            return JsonParser.parseString(new String(body, StandardCharsets.UTF_8)).getAsJsonObject();
        }

        private QuestV2Client.Response response(int status, String body) {
            return new QuestV2Client.Response(status, body.getBytes(StandardCharsets.UTF_8), null);
        }

        private void await(Supplier<Boolean> ready, ThrowingRunnable next, int attempts) {
            helper.runAfterDelay(1, () -> {
                try {
                    if (ready.get()) next.run();
                    else if (attempts == 0) {
                        cleanup();
                        helper.fail("timed out waiting for " + waitingFor);
                    } else await(ready, next, attempts - 1);
                } catch (Throwable failure) {
                    fail(failure);
                }
            });
        }

        private void fail(Throwable failure) {
            cleanup();
            if (failure instanceof GameTestAssertException assertion) throw assertion;
            throw new GameTestAssertException(waitingFor + " failed: " + failure.getMessage());
        }

        private void cleanup() {
            if (cleaned) return;
            cleaned = true;
            QuestRewardDeliveryReconciler.resetPendingFetcher();
            QuestRewardDeliveryReconciler.clear(server);
            QuestRewardDeliveryService.resetAcknowledger();
            QuestActionDispatcher.resetSender();
            QuestActionDispatcher.clear(server);
            QuestEquipmentReissueService.resetTransport();
            QuestV2Observations.installClientForTesting(null);
            QuestItemHandinClient.installV2ClientForTesting(null);
            WildResourceSavedData wildResources = WildResourceSavedData.get(helper.getLevel());
            originalDungSchedule.forEach((chunk, scheduled) ->
                    wildResources.scheduleAttempt(chunk, WildResourceEntries.DUNG, scheduled));
            for (ServerPlayer player : List.of(first, second)) {
                QuestV2Handins.logout(player);
                loader.logout(player.getUUID());
                com.seggellion.britannia_mod.quest.RowanQuestlineHooks.forgetPlayer(player.getUUID());
                for (var row : QuestV2ObservationOutbox.entriesFor(server, player.getUUID())) {
                    QuestV2ObservationOutbox.remove(server, row.eventUuid());
                }
                for (var row : QuestV2HandinLedger.store(server).entriesFor(player.getUUID())) {
                    QuestV2HandinLedger.store(server).removeForTesting(row.handinUuid());
                    PlayerDataStore.forgetHandinRemoval(player, row.handinUuid());
                    QuestItemHandinReconciler.release(server, row.handinUuid());
                }
                for (var row : QuestV2RewardDeliveryLedger.store(server).entriesFor(player.getUUID())) {
                    QuestV2RewardDeliveryLedger.store(server).removeForTesting(row.deliveryUuid());
                    QuestRewardDeliveryService.forgetScheduleForTesting(row.deliveryUuid());
                }
            }
            QuestItemHandinReconciler.clear(server);
            QuestV2Runtime.remove(server);
            if (previousCredentials.isPresent()) {
                ServerAuthRegistry.installForGameTesting(server, previousCredentials.get());
            } else {
                ServerAuthRegistry.clear(server);
            }
            QuestV2ConsumerGameTests.removePlayers(server, first, second);
            rowan.discard();
        }
    }

    private static final class PlayerState {
        final UUID playerUuid;
        final int slot;
        final Map<Integer, UUID> runIds = new LinkedHashMap<>();
        final Map<Integer, UUID> rewardIds = new LinkedHashMap<>();
        final Map<Integer, Integer> handinPrepares = new HashMap<>();
        final Map<Integer, Integer> handinResults = new HashMap<>();
        final Map<Integer, Integer> handinReconciles = new HashMap<>();
        int completedStage;
        int activeStage;
        int completedActions;
        int observations;
        int refusals;
        int revision;
        boolean terminal;
        UUID runId;

        PlayerState(UUID playerUuid, int slot) {
            this.playerUuid = playerUuid;
            this.slot = slot;
        }

        void start(int stage) {
            activeStage = stage;
            completedActions = 0;
            revision = 0;
            terminal = false;
            runId = named("rowan-run-" + slot + "-" + stage);
            runIds.put(stage, runId);
        }

        private static UUID named(String value) {
            return UUID.nameUUIDFromBytes(value.getBytes(StandardCharsets.UTF_8));
        }
    }

    private static final class RowanSink implements QuestV2Loader.ClientSink {
        private final Map<UUID, UUID> tokens = new HashMap<>();
        private final Map<UUID, List<QuestV2Loader.Offer>> offers = new HashMap<>();

        @Override public void journal(UUID playerUuid, byte[] projection) {}
        @Override public boolean terminalNotice(UUID playerUuid, byte[] notice) { return false; }
        @Override public void message(UUID playerUuid, String message) {}

        @Override
        public void offers(UUID playerUuid, UUID token, List<QuestV2Loader.Offer> offered) {
            if (offered.isEmpty()) {
                tokens.remove(playerUuid);
                offers.remove(playerUuid);
                return;
            }
            check(offered.size() == 5, "Rowan did not offer all five recreated stages");
            for (int stage = 1; stage <= 5; stage++) {
                QuestV2Loader.Offer offer = offered.get(stage - 1);
                check(RowanScenario.TITLES[stage].equals(offer.questTitle())
                                && RowanScenario.SUMMARIES[stage].equals(offer.questSummary()),
                        "Rowan offers lost authored text or stage order at stage " + stage);
            }
            tokens.put(playerUuid, token);
            offers.put(playerUuid, List.copyOf(offered));
        }

        UUID token(UUID player) { return tokens.get(player); }
        List<QuestV2Loader.Offer> offers(UUID player) { return offers.getOrDefault(player, List.of()); }
        void clearOffers(UUID player) { tokens.remove(player); offers.remove(player); }
    }

    @FunctionalInterface
    private interface ThrowingRunnable { void run() throws Exception; }

    private static final class MutableClock extends Clock {
        private volatile long millis;

        private MutableClock(long millis) { this.millis = millis; }
        private void advanceMillis(long delta) { millis += delta; }
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return Instant.ofEpochMilli(millis); }
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new GameTestAssertException(message);
    }
}
