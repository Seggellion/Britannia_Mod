package com.seggellion.britannia_mod.gametest;

import com.mojang.authlib.GameProfile;
import com.seggellion.britannia_mod.BritanniaMod;
import com.seggellion.britannia_mod.entity.QuestGiverEntity;
import com.seggellion.britannia_mod.entity.ai.EscortPlayerGoal;
import com.seggellion.britannia_mod.network.payload.ClientboundSyncQuestsPayload;
import com.seggellion.britannia_mod.network.payload.QuestActionC2SPayload;
import com.seggellion.britannia_mod.network.payload.QuestActionResultS2CPayload;
import com.seggellion.britannia_mod.quest.ClientQuestEntry;
import com.seggellion.britannia_mod.quest.QuestActionTelemetry;
import com.seggellion.britannia_mod.quest.QuestJournalRefresh;
import com.seggellion.britannia_mod.quest.QuestProxyService;
import com.seggellion.britannia_mod.quest.ServerQuestTable;
import com.seggellion.britannia_mod.registry.EntityRegistry;
import com.seggellion.britannia_mod.server.auth.ServerAuthRegistry;
import com.seggellion.britannia_mod.server.auth.ServerCredentials;
import com.seggellion.britannia_mod.server.http.ServerHttpExecutor;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.registration.ChannelAttributes;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Optional;
import java.util.Queue;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * Milestone 5 (findings Q-03, Q-09): a quest action must survive a failed login bootstrap.
 *
 * <p>{@code ServerQuestTable} is a RAM-only mirror with two distinct states: login bootstrap or a
 * successful journal refresh supplies an authoritative snapshot, while incremental Rails action
 * answers may retain known entries without making that partial view authoritative. A bootstrap
 * may still be abandoned on a timeout, a queue rejection, a stale generation, or unavailable
 * authentication; absence from a partial journal must therefore remain unknown rather than deny
 * later quest actions.
 *
 * <p>These tests drive the real {@code QuestProxyService.handle} against loopback HTTP for quest
 * actions. Only {@code QuestJournalRefresh.Fetcher} is stubbed, so they pin both the production
 * proxy boundary and the refresh/resume decision without contacting a non-loopback Rails service.
 */
@GameTestHolder(BritanniaMod.MODID)
@PrefixGameTestTemplate(false)
public final class QuestJournalRefreshGameTests {
    private static final String TEMPLATE = "service_npc_spawn_test_empty";
    private static final long QUEST_ID = 4242L;
    private static final String QUEST_STATE_ID = "9001";
    private static final long OTHER_QUEST_ID = 4243L;
    private static final String OTHER_QUEST_STATE_ID = "9002";

    private QuestJournalRefreshGameTests() {
    }

    /** Case (a): an accept answer may seed X, but X cannot make that partial view authoritative. */
    @GameTest(template = TEMPLATE, batch = "quest_journal_seeded_choose", timeoutTicks = 400)
    public static void anInteractSeededJournalIsFetchedBeforeTheNextChoose(GameTestHelper helper) {
        runScenario(helper, scenario -> {
            scenario.fetchAnswers(Optional.empty(), Optional.of(scenario.fullJournal()));
            scenario.interact();
            scenario.await(() -> scenario.rails.interactCalls() == 1
                    && ServerQuestTable.hasActiveQuestId(scenario.player, QUEST_ID), () -> {
                check(!ServerQuestTable.journalLoaded(scenario.player.getUUID()),
                    "an interact answer must not make a partial journal authoritative");
                check(ServerQuestTable.journalSize(scenario.player.getUUID()) == 1,
                    "a seeded but unloaded journal must report its one retained entry");
                QuestJournalRefresh.clearCooldown(scenario.player.getUUID());
                scenario.choose(QUEST_ID);
                scenario.await(() -> scenario.rails.chooseCalls() == 1
                        && scenario.latestSyncCount() == 2, () -> {
                    check(scenario.fetches.get() == 2,
                        "the failed interact refresh and resumed choose should fetch twice, saw "
                            + scenario.fetches.get());
                    check(ServerQuestTable.journalLoaded(scenario.player.getUUID()),
                        "the successful on-demand refresh must load the journal");
                    check(ServerQuestTable.journalSize(scenario.player.getUUID()) == 2,
                        "the refreshed server journal must retain X and Y");
                    check(scenario.latestSyncCount() == 2,
                        "the client sync must carry X and Y");
                    scenario.succeed();
                });
            });
        });
    }

    /** Case (b): Y is fetched and resumed rather than refused because only X was seeded. */
    @GameTest(template = TEMPLATE, batch = "quest_journal_unseeded_choose", timeoutTicks = 400)
    public static void anUnseededQuestIsFetchedAndResumed(GameTestHelper helper) {
        runScenario(helper, scenario -> {
            scenario.fetchAnswers(Optional.empty(), Optional.of(scenario.fullJournal()));
            scenario.interact();
            scenario.await(() -> scenario.rails.interactCalls() == 1
                    && ServerQuestTable.hasActiveQuestId(scenario.player, QUEST_ID), () -> {
                QuestJournalRefresh.clearCooldown(scenario.player.getUUID());
                scenario.choose(OTHER_QUEST_ID);
                scenario.await(() -> scenario.rails.chooseCalls() == 1
                        && scenario.latestSyncCount() == 2, () -> {
                    check(QuestActionTelemetry.lastRejection(scenario.player.getUUID()).isEmpty(),
                        "Y must be resumed after refresh, not refused: "
                            + QuestActionTelemetry.lastRejection(scenario.player.getUUID()));
                    check(ServerQuestTable.hasActiveQuestId(scenario.player, OTHER_QUEST_ID),
                        "the fetched journal must authorize Y");
                    scenario.succeed();
                });
            });
        });
    }

    /** Case (c): a seeded partial journal still answers UNKNOWN for every unseeded quest. */
    @GameTest(template = TEMPLATE, batch = "quest_journal_seeded_unknown", timeoutTicks = 400)
    public static void anInteractSeededJournalKeepsUnseededQuestStateUnknown(GameTestHelper helper) {
        runScenario(helper, scenario -> {
            scenario.fetchAnswers(Optional.empty());
            scenario.interact();
            scenario.await(() -> scenario.rails.interactCalls() == 1
                    && ServerQuestTable.hasActiveQuestId(scenario.player, QUEST_ID), () -> {
                check(ServerQuestTable.questStateStatus(scenario.player.getUUID(), OTHER_QUEST_STATE_ID)
                        == ServerQuestTable.JournalState.UNKNOWN,
                    "an unseeded state in a partial journal must remain UNKNOWN");
                scenario.assertEscortAssignmentForYSurvives();
                scenario.interact();
                scenario.await(() -> scenario.rails.interactCalls() == 2
                        && scenario.syncPackets() == 2, () -> {
                    check(scenario.fetches.get() == 1,
                        "a cooling-down INTERACT must dispatch without another fetch");
                    scenario.succeed();
                });
            });
        });
    }

    /** Case (d): INTERACT itself waits for a successful cold-journal refresh. */
    @GameTest(template = TEMPLATE, batch = "quest_journal_first_interact", timeoutTicks = 400)
    public static void aFirstInteractRequestsTheColdJournal(GameTestHelper helper) {
        runScenario(helper, scenario -> {
            scenario.fetchAnswers(Optional.of(scenario.fullJournal()));
            scenario.interact();
            scenario.await(() -> scenario.rails.interactCalls() == 1
                    && scenario.latestSyncCount() == 2, () -> {
                check(scenario.fetches.get() == 1,
                    "the first INTERACT must request one journal refresh, saw "
                        + scenario.fetches.get());
                check(scenario.rails.interactObservedCompletedRefresh(),
                    "INTERACT reached Rails before its journal refresh completed");
                check(ServerQuestTable.journalLoaded(scenario.player.getUUID()),
                    "the first INTERACT must leave an authoritative journal");
                check(ServerQuestTable.journalSize(scenario.player.getUUID()) == 2,
                    "the first INTERACT must preserve the full fetched journal");
                scenario.succeed();
            });
        });
    }

    /** A saturated fallback accept that beats the fetch completion must survive that completion. */
    @GameTest(template = TEMPLATE, batch = "quest_journal_saturated_interleaving", timeoutTicks = 400)
    public static void aSaturatedInteractAcceptIsNotOverwrittenByTheInFlightRefresh(GameTestHelper helper) {
        runScenario(helper, scenario -> {
            scenario.blockFetch(Optional.of(List.of(otherJournalEntry())));
            scenario.rails.blockInteractResponsesAfterFirst();

            // First prove the held fetch owns the core worker. Then fill the shared executor
            // queue so its bounded second worker runs the later saturated dispatch instead of
            // leaving that dispatch queued behind the held fetch. Three more requests fill the
            // waiter list; the fifth is saturated and therefore dispatches immediately.
            scenario.interact();
            scenario.await(() -> scenario.fetches.get() == 1, () -> {
                scenario.blockHttpExecutorQueue();
                for (int i = 0; i < 4; i++) scenario.interact();

                scenario.await(() -> scenario.rails.interactCalls() == 1
                        && ServerQuestTable.hasActiveQuestId(scenario.player, QUEST_ID), () -> {
                    check(!ServerQuestTable.journalLoaded(scenario.player.getUUID()),
                        "the saturated accept must land before the held refresh completes");
                    scenario.releaseHttpExecutorQueue();
                    scenario.releaseFetch();
                    scenario.await(() -> ServerQuestTable.journalLoaded(scenario.player.getUUID()), () -> {
                        check(ServerQuestTable.hasActiveQuestId(scenario.player, QUEST_ID),
                            "refresh completion discarded the concurrently accepted quest X");
                        check(ServerQuestTable.hasActiveQuestId(scenario.player, OTHER_QUEST_ID),
                            "refresh completion did not install fetched quest Y");
                        check(ServerQuestTable.journalSize(scenario.player.getUUID()) == 2,
                            "the merged authoritative journal must contain X and Y");
                        scenario.succeed();
                    });
                });
            });
        });
    }

    /** The Q-03 case itself: an unloaded journal fetches, finds the quest, and proceeds. */
    @GameTest(template = TEMPLATE)
    public static void anUnloadedJournalIsFetchedRatherThanRefused(GameTestHelper helper) {
        ServerPlayer player = prepare(helper);
        AtomicInteger fetches = new AtomicInteger();
        QuestJournalRefresh.installFetcher((server, target) -> {
            fetches.incrementAndGet();
            return Optional.of(List.of(journalEntry()));
        });

        try {
            check(!ServerQuestTable.journalLoaded(player.getUUID()),
                "precondition failed: the journal should be unloaded");

            handleQuietly(player, choose());

            helper.succeedWhen(() -> {
                check(fetches.get() == 1, "expected exactly one journal fetch, saw " + fetches.get());
                check(ServerQuestTable.journalLoaded(player.getUUID()),
                    "the journal must be loaded after the refresh");
                check(QuestActionTelemetry.lastRejection(player.getUUID()).isEmpty(),
                    "the action must not be refused once the journal proves it is the player's: "
                        + QuestActionTelemetry.lastRejection(player.getUUID()));
                QuestJournalRefresh.resetFetcher();
            });
        } catch (RuntimeException error) {
            QuestJournalRefresh.resetFetcher();
            throw error;
        }
    }

    /** After the refresh, a quest that genuinely is not the player's is still refused -- clearly. */
    @GameTest(template = TEMPLATE)
    public static void aQuestMissingAfterTheRefreshIsRefusedWithItsOwnReason(GameTestHelper helper) {
        ServerPlayer player = prepare(helper);
        QuestJournalRefresh.installFetcher((server, target) -> Optional.of(List.of()));

        try {
            handleQuietly(player, choose());

            helper.succeedWhen(() -> {
                QuestActionTelemetry.Rejection rejection = requireRejection(player);
                check("quest_not_in_server_journal_after_refresh".equals(rejection.reason()),
                    "expected reason=quest_not_in_server_journal_after_refresh, got " + rejection.reason());
                check(ServerQuestTable.journalLoaded(player.getUUID()),
                    "an empty journal is still a loaded journal");
                QuestJournalRefresh.resetFetcher();
            });
        } catch (RuntimeException error) {
            QuestJournalRefresh.resetFetcher();
            throw error;
        }
    }

    /** A refresh that fails still answers, and says the journal was unavailable. */
    @GameTest(template = TEMPLATE)
    public static void aFailedRefreshStillAnswersTheAction(GameTestHelper helper) {
        ServerPlayer player = prepare(helper);
        QuestJournalRefresh.installFetcher((server, target) -> Optional.empty());

        try {
            handleQuietly(player, choose());

            helper.succeedWhen(() -> {
                QuestActionTelemetry.Rejection rejection = requireRejection(player);
                check("server_journal_unavailable".equals(rejection.reason()),
                    "expected reason=server_journal_unavailable, got " + rejection.reason());
                check(!ServerQuestTable.journalLoaded(player.getUUID()),
                    "a failed fetch must not pretend the journal loaded");
                QuestJournalRefresh.resetFetcher();
                QuestJournalRefresh.clearCooldown(player.getUUID());
            });
        } catch (RuntimeException error) {
            QuestJournalRefresh.resetFetcher();
            QuestJournalRefresh.clearCooldown(player.getUUID());
            throw error;
        }
    }

    /**
     * A failed refresh must not become a hot loop against a service that is already struggling:
     * the next action within the cooldown is refused without a second fetch.
     */
    @GameTest(template = TEMPLATE)
    public static void aFailedRefreshCoolsDownRatherThanHammering(GameTestHelper helper) {
        ServerPlayer player = prepare(helper);
        AtomicInteger fetches = new AtomicInteger();
        QuestJournalRefresh.installFetcher((server, target) -> {
            fetches.incrementAndGet();
            return Optional.empty();
        });

        try {
            // The first action starts a fetch; the second must land AFTER it failed, which is
            // why it is issued from the polled block rather than inline.
            handleQuietly(player, choose());

            helper.succeedWhen(() -> {
                check(QuestActionTelemetry.lastRejection(player.getUUID()).isPresent(),
                    "waiting for the first refresh to fail");
                QuestActionTelemetry.clear(player.getUUID());
                handleQuietly(player, choose());

                check(fetches.get() == 1,
                    "a failed refresh must cool down, saw " + fetches.get() + " fetches");
                QuestActionTelemetry.Rejection rejection = requireRejection(player);
                check("journal_refresh_cooling_down".equals(rejection.reason()),
                    "expected reason=journal_refresh_cooling_down, got " + rejection.reason());
                QuestJournalRefresh.resetFetcher();
                QuestJournalRefresh.clearCooldown(player.getUUID());
            });
        } catch (RuntimeException error) {
            QuestJournalRefresh.resetFetcher();
            QuestJournalRefresh.clearCooldown(player.getUUID());
            throw error;
        }
    }

    /** A loaded journal is trusted: no fetch, and the pre-existing refusal is unchanged. */
    @GameTest(template = TEMPLATE)
    public static void aLoadedJournalIsNotRefetched(GameTestHelper helper) {
        ServerPlayer player = prepare(helper);
        ServerQuestTable.replaceFromBootstrap(player, List.of());
        AtomicInteger fetches = new AtomicInteger();
        QuestJournalRefresh.installFetcher((server, target) -> {
            fetches.incrementAndGet();
            return Optional.of(List.of(journalEntry()));
        });

        try {
            handleQuietly(player, choose());

            check(fetches.get() == 0, "a loaded journal must not be refetched");
            QuestActionTelemetry.Rejection rejection = requireRejection(player);
            check("quest_not_in_server_journal".equals(rejection.reason()),
                "expected reason=quest_not_in_server_journal, got " + rejection.reason());
        } finally {
            QuestJournalRefresh.resetFetcher();
        }
        helper.succeed();
    }

    /** Q-09: logout drops the journal, so the next session cannot inherit a stale view. */
    @GameTest(template = TEMPLATE)
    public static void loggingOutForgetsTheJournal(GameTestHelper helper) {
        ServerPlayer player = prepare(helper);
        ServerQuestTable.replaceFromBootstrap(player, List.of(journalEntry()));
        check(ServerQuestTable.journalLoaded(player.getUUID()), "precondition failed");

        ServerQuestTable.forget(player.getUUID());

        check(!ServerQuestTable.journalLoaded(player.getUUID()),
            "the journal must not survive logout");
        check(ServerQuestTable.journalSize(player.getUUID()) == -1,
            "a forgotten journal reports unloaded, not empty");
        helper.succeed();
    }

    private static void runScenario(GameTestHelper helper, Consumer<ColdJournalScenario> test) {
        ColdJournalScenario scenario = null;
        try {
            scenario = new ColdJournalScenario(helper);
            ColdJournalScenario readyScenario = scenario;
            scenario.await(() -> readyScenario.rails.bootstrapCalls() == 1
                    && "http_status_failure".equals(ServerAuthRegistry.lastBootstrapResult(readyScenario.server))
                    && !ServerQuestTable.journalLoaded(readyScenario.player.getUUID()),
                () -> test.accept(readyScenario));
        } catch (Throwable failure) {
            if (scenario != null) scenario.close();
            throw new GameTestAssertException("cold-journal setup failed: " + failure.getMessage());
        }
    }

    /**
     * One connected player, a real loopback Rails action endpoint, and only the journal fetch
     * transport stubbed. This keeps the characterization on the production proxy entry point and
     * lets it inspect the actual client-bound journal sync.
     */
    private static final class ColdJournalScenario implements AutoCloseable {
        private final GameTestHelper helper;
        private final MinecraftServer server;
        private final AtomicInteger fetches = new AtomicInteger();
        private final AtomicBoolean fetchCompleted = new AtomicBoolean();
        private final Queue<Optional<List<ClientQuestEntry>>> fetchAnswers = new ArrayDeque<>();
        private final LoopbackRails rails;
        private final Optional<ServerCredentials> priorCredentials;
        private final EmbeddedChannel channel;
        private final ServerPlayer player;
        private final QuestGiverEntity giver;
        private int latestSyncCount = -1;
        private int syncPackets;
        private CountDownLatch blockedFetchRelease;
        private CountDownLatch blockedHttpQueueRelease;
        private boolean closed;

        ColdJournalScenario(GameTestHelper helper) throws IOException {
            this.helper = helper;
            this.server = helper.getLevel().getServer();
            this.rails = new LoopbackRails(fetchCompleted::get);
            this.priorCredentials = ServerAuthRegistry.credentials(server);
            ServerAuthRegistry.installForGameTesting(server,
                ServerCredentials.forGameTesting(rails.origin(), UUID.randomUUID(), "cold_journal_test"));

            CommonListenerCookie cookie = CommonListenerCookie.createInitial(
                new GameProfile(UUID.randomUUID(), "cold-" + UUID.randomUUID().toString().substring(0, 8)), false);
            this.player = new ServerPlayer(
                server, helper.getLevel(), cookie.gameProfile(), cookie.clientInformation());
            Connection connection = new Connection(PacketFlow.SERVERBOUND);
            this.channel = new EmbeddedChannel(connection);
            ChannelAttributes.getOrCreateAdHocChannels(connection).add(ClientboundSyncQuestsPayload.TYPE.id());
            ChannelAttributes.getOrCreateAdHocChannels(connection).add(QuestActionResultS2CPayload.TYPE.id());
            server.getPlayerList().placeNewPlayer(connection, player, cookie);
            player.setGameMode(GameType.SURVIVAL);

            this.giver = EntityRegistry.QUEST_GIVER.get().create(helper.getLevel());
            if (giver == null) throw new IOException("quest giver entity could not be created");
            BlockPos at = helper.absolutePos(new BlockPos(2, 2, 2));
            giver.moveTo(at.getX() + 0.5D, at.getY(), at.getZ() + 0.5D, 0.0F, 0.0F);
            giver.setQuestGiverApiId("cold_journal_giver");
            giver.setPersonalName("Cold Journal Giver");
            helper.getLevel().addFreshEntity(giver);
            player.setPos(giver.getX(), giver.getY(), giver.getZ());

            ServerQuestTable.forget(player.getUUID());
            QuestJournalRefresh.forget(player.getUUID());
            QuestActionTelemetry.clear(player.getUUID());
            drainChannel();
        }

        @SafeVarargs
        final void fetchAnswers(Optional<List<ClientQuestEntry>>... answers) {
            fetchAnswers.clear();
            fetchAnswers.addAll(List.of(answers));
            QuestJournalRefresh.installFetcher((ignoredServer, ignoredPlayer) -> {
                fetches.incrementAndGet();
                Optional<List<ClientQuestEntry>> answer = fetchAnswers.poll();
                fetchCompleted.set(true);
                return answer == null ? Optional.empty() : answer;
            });
        }

        void blockFetch(Optional<List<ClientQuestEntry>> answer) {
            blockedFetchRelease = new CountDownLatch(1);
            QuestJournalRefresh.installFetcher((ignoredServer, ignoredPlayer) -> {
                fetches.incrementAndGet();
                try {
                    if (!blockedFetchRelease.await(10, TimeUnit.SECONDS)) return Optional.empty();
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    return Optional.empty();
                }
                fetchCompleted.set(true);
                return answer;
            });
        }

        void releaseFetch() {
            if (blockedFetchRelease != null) blockedFetchRelease.countDown();
        }

        void blockHttpExecutorQueue() {
            blockedHttpQueueRelease = new CountDownLatch(1);
            // ServerHttpExecutor has one core worker and a queue of 32. The held fetch occupies
            // that worker, so these tasks fill the queue and make the saturated action use the
            // executor's existing second-worker bound.
            for (int i = 0; i < 32; i++) {
                ServerHttpExecutor.run(server, () -> {
                    try {
                        blockedHttpQueueRelease.await(10, TimeUnit.SECONDS);
                    } catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                    }
                });
            }
        }

        void releaseHttpExecutorQueue() {
            if (blockedHttpQueueRelease != null) blockedHttpQueueRelease.countDown();
        }

        List<ClientQuestEntry> fullJournal() {
            return List.of(journalEntry(), otherJournalEntry());
        }

        void interact() {
            player.setPos(giver.getX(), giver.getY(), giver.getZ());
            QuestProxyService.handle(player, new QuestActionC2SPayload(
                10L, QuestActionC2SPayload.Action.INTERACT, 0L, "", giver.getId(),
                giver.getUUID(), UUID.randomUUID().toString()));
        }

        void choose(long questId) {
            QuestProxyService.handle(player, new QuestActionC2SPayload(
                20L + questId, QuestActionC2SPayload.Action.CHOOSE, questId, "finish", -1,
                new UUID(0L, 0L), UUID.randomUUID().toString()));
        }

        void await(BooleanSupplier ready, Runnable assertion) {
            await(ready, assertion, 300);
        }

        private void await(BooleanSupplier ready, Runnable assertion, int remaining) {
            helper.runAfterDelay(1, () -> {
                try {
                    capturePackets();
                    if (ready.getAsBoolean()) {
                        assertion.run();
                    } else if (remaining == 0) {
                        close();
                        helper.fail("cold-journal scenario timed out: fetches=" + fetches.get()
                            + " interact_calls=" + rails.interactCalls()
                            + " choose_calls=" + rails.chooseCalls()
                            + " journal_size=" + ServerQuestTable.journalSize(player.getUUID())
                            + " latest_sync=" + latestSyncCount);
                    } else {
                        await(ready, assertion, remaining - 1);
                    }
                } catch (Throwable failure) {
                    close();
                    helper.fail("cold-journal scenario failed: " + failure.getMessage());
                }
            });
        }

        int latestSyncCount() {
            return latestSyncCount;
        }

        int syncPackets() {
            return syncPackets;
        }

        void assertEscortAssignmentForYSurvives() {
            QuestGiverEntity escort = EntityRegistry.QUEST_GIVER.get().create(helper.getLevel());
            if (escort == null) throw new GameTestAssertException("escort entity could not be created");
            BlockPos at = helper.absolutePos(new BlockPos(5, 2, 5));
            escort.moveTo(at.getX() + 0.5D, at.getY(), at.getZ() + 0.5D, 0.0F, 0.0F);
            escort.addTag("escort_active");
            escort.addTag("quest_escort_" + player.getUUID());
            escort.addTag("quest_state_id_" + OTHER_QUEST_STATE_ID);
            escort.addTag("quest_id_" + OTHER_QUEST_ID);
            escort.addTag("quest_key_other_relic_quest");
            helper.getLevel().addFreshEntity(escort);
            player.setPos(escort.getX() + 8.0D, escort.getY(), escort.getZ() + 8.0D);

            boolean follows = new EscortPlayerGoal(escort, 1.2D, 3.0F, 20.0F).canUse();

            check(!follows, "an escort must idle while Y is unknown");
            check(escort.getTags().contains("escort_active"),
                "UNKNOWN destroyed the escort_active assignment");
            check(escort.getTags().contains("quest_state_id_" + OTHER_QUEST_STATE_ID),
                "UNKNOWN destroyed the escort quest_state_id assignment");
        }

        private void capturePackets() {
            channel.runPendingTasks();
            channel.flushOutbound();
            channel.runPendingTasks();
            Object message;
            while ((message = channel.outboundMessages().poll()) != null) {
                capturePacket(message);
            }
        }

        private void capturePacket(Object message) {
            if (message instanceof ClientboundBundlePacket bundle) {
                for (Packet<?> packet : bundle.subPackets()) capturePacket(packet);
            } else if (message instanceof ClientboundCustomPayloadPacket custom
                    && custom.payload() instanceof ClientboundSyncQuestsPayload sync) {
                latestSyncCount = sync.quests().size();
                syncPackets++;
            }
        }

        private void drainChannel() {
            channel.flushOutbound();
            while (channel.outboundMessages().poll() != null) {
                // discard join traffic
            }
        }

        void succeed() {
            close();
            helper.succeed();
        }

        @Override
        public void close() {
            if (closed) return;
            closed = true;
            releaseHttpExecutorQueue();
            releaseFetch();
            rails.releaseInteractResponses();
            QuestJournalRefresh.resetFetcher();
            QuestJournalRefresh.forget(player.getUUID());
            ServerQuestTable.forget(player.getUUID());
            QuestActionTelemetry.clear(player.getUUID());
            rails.close();
            server.getPlayerList().remove(player);
            if (priorCredentials.isPresent()) {
                ServerAuthRegistry.installForGameTesting(server, priorCredentials.get());
            } else {
                ServerAuthRegistry.clear(server);
            }
        }
    }

    private static final class LoopbackRails implements AutoCloseable {
        private final HttpServer server;
        private final ExecutorService executor = Executors.newSingleThreadExecutor();
        private final BooleanSupplier refreshCompleted;
        private final AtomicInteger interactCalls = new AtomicInteger();
        private final AtomicInteger chooseCalls = new AtomicInteger();
        private final AtomicInteger bootstrapCalls = new AtomicInteger();
        private final AtomicBoolean interactObservedCompletedRefresh = new AtomicBoolean();
        private volatile CountDownLatch additionalInteractResponses = new CountDownLatch(0);

        LoopbackRails(BooleanSupplier refreshCompleted) throws IOException {
            this.refreshCompleted = refreshCompleted;
            server = HttpServer.create(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0);
            server.createContext("/", this::serve);
            server.setExecutor(executor);
            server.start();
        }

        URI origin() {
            return URI.create("http://127.0.0.1:" + server.getAddress().getPort());
        }

        int interactCalls() {
            return interactCalls.get();
        }

        int chooseCalls() {
            return chooseCalls.get();
        }

        int bootstrapCalls() {
            return bootstrapCalls.get();
        }

        void blockInteractResponsesAfterFirst() {
            additionalInteractResponses = new CountDownLatch(1);
        }

        void releaseInteractResponses() {
            additionalInteractResponses.countDown();
        }

        boolean interactObservedCompletedRefresh() {
            return interactObservedCompletedRefresh.get();
        }

        private void serve(HttpExchange exchange) throws IOException {
            exchange.getRequestBody().readAllBytes();
            String path = exchange.getRequestURI().getPath();
            String body;
            int status = 200;
            if (path.endsWith("/quests/interact")) {
                int call = interactCalls.incrementAndGet();
                if (call > 1) {
                    try {
                        additionalInteractResponses.await(10, TimeUnit.SECONDS);
                    } catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                    }
                }
                interactObservedCompletedRefresh.set(refreshCompleted.getAsBoolean());
                body = acceptedAnswer(QUEST_ID, QUEST_STATE_ID, "relic_quest");
            } else if (path.endsWith("/choose")) {
                chooseCalls.incrementAndGet();
                boolean other = path.contains("/" + OTHER_QUEST_ID + "/");
                body = other
                    ? acceptedAnswer(OTHER_QUEST_ID, OTHER_QUEST_STATE_ID, "other_relic_quest")
                    : acceptedAnswer(QUEST_ID, QUEST_STATE_ID, "relic_quest");
            } else if (path.contains("/world_bootstrap/")) {
                bootstrapCalls.incrementAndGet();
                status = 503;
                body = "{\"success\":false,\"error\":\"intentional_test_bootstrap_failure\"}";
            } else {
                body = "{\"success\":false,\"error\":\"unexpected_test_endpoint\"}";
            }
            byte[] response = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, response.length);
            exchange.getResponseBody().write(response);
            exchange.close();
        }

        private static String acceptedAnswer(long questId, String questStateId, String questKey) {
            return "{\"success\":true,\"quest_id\":" + questId
                + ",\"quest_state_id\":\"" + questStateId + "\",\"completed\":false,"
                + "\"granted_items\":[],\"reward_delivery\":null,"
                + "\"accepted_quest\":{\"id\":\"" + questStateId + "\","
                + "\"quest_state_id\":\"" + questStateId + "\",\"quest_id\":\"" + questId + "\","
                + "\"quest_key\":\"" + questKey + "\",\"name\":\"Relic quest\","
                + "\"quest_giver_name\":\"Cold Journal Giver\",\"status\":\"accepted\","
                + "\"triggers\":{}}}";
        }

        @Override
        public void close() {
            server.stop(0);
            executor.shutdownNow();
        }
    }

    // --- helpers ---------------------------------------------------------------------------

    private static ServerPlayer prepare(GameTestHelper helper) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        ServerQuestTable.forget(player.getUUID());
        QuestJournalRefresh.forget(player.getUUID());
        QuestActionTelemetry.clear(player.getUUID());
        return player;
    }

    private static ClientQuestEntry journalEntry() {
        return new ClientQuestEntry(QUEST_STATE_ID, Long.toString(QUEST_ID), "relic_quest",
            "Giver", "Deliver the Relic", "Deliver it.", "", "accepted");
    }

    private static ClientQuestEntry otherJournalEntry() {
        return new ClientQuestEntry(OTHER_QUEST_STATE_ID, Long.toString(OTHER_QUEST_ID),
            "other_relic_quest", "Other Giver", "Deliver the Other Relic",
            "Deliver it too.", "", "accepted");
    }

    private static QuestActionC2SPayload choose() {
        return new QuestActionC2SPayload(1L, QuestActionC2SPayload.Action.CHOOSE, QUEST_ID,
            "finish", -1, new UUID(0L, 0L), UUID.randomUUID().toString());
    }

    /**
     * Runs the real handler, tolerating only the known scaffolding limit: a mock player's
     * connection refuses play-phase custom payloads, so the reply itself cannot be delivered in a
     * gametest. Every decision under test happens before that.
     */
    private static void handleQuietly(ServerPlayer player, QuestActionC2SPayload request) {
        try {
            QuestProxyService.handle(player, request);
        } catch (RuntimeException mockConnectionLimit) {
            if (!String.valueOf(mockConnectionLimit.getMessage()).contains("may not be sent to the client")) {
                throw mockConnectionLimit;
            }
        }
    }

    private static QuestActionTelemetry.Rejection requireRejection(ServerPlayer player) {
        return QuestActionTelemetry.lastRejection(player.getUUID())
            .orElseThrow(() -> new GameTestAssertException(
                "the quest action was refused without recording a reason"));
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new GameTestAssertException(message);
        }
    }
}
