package com.seggellion.britannia_mod.gametest;

import com.google.gson.JsonArray;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.seggellion.britannia_mod.BritanniaMod;
import com.seggellion.britannia_mod.client.gui.QuestV2JournalPresentation;
import com.seggellion.britannia_mod.entity.QuestGiverEntity;
import com.seggellion.britannia_mod.network.NetworkHandler;
import com.seggellion.britannia_mod.network.payload.ServerboundQuestV2AcceptPayload;
import com.seggellion.britannia_mod.network.payload.ServerboundQuestV2ChoosePayload;
import com.seggellion.britannia_mod.player.PlayerDataStore;
import com.seggellion.britannia_mod.quest.QuestObjectiveWatcher;
import com.seggellion.britannia_mod.quest.action.*;
import com.seggellion.britannia_mod.quest.delivery.*;
import com.seggellion.britannia_mod.quest.handin.*;
import com.seggellion.britannia_mod.quest.v2.*;
import com.seggellion.britannia_mod.registry.EntityRegistry;
import com.seggellion.britannia_mod.server.auth.ServerAuthRegistry;
import com.seggellion.britannia_mod.server.auth.ServerCredentials;
import com.seggellion.britannia_mod.server.http.RailsApiUrlResolver.Endpoint;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Supplier;

import static com.seggellion.britannia_mod.gametest.QuestV2ConsumerGameTests.fixture;
import static com.seggellion.britannia_mod.server.http.RailsApiUrlResolver.Endpoint.*;

/**
 * D-0115/16 consumer scenarios. Rails is a fixture-backed loopback peer, not an alternate loader.
 * Every scenario starts with production login, INTERACT, and accept handlers; all observations,
 * hand-ins, choices, rewards and client projections then pass through their production paths.
 * These methods are evidence candidates until their named batches pass the recorded task gate.
 */
@GameTestHolder(BritanniaMod.MODID)
@PrefixGameTestTemplate(false)
public final class QuestV2MatrixCoverageGameTests {
    private QuestV2MatrixCoverageGameTests() {}

    @GameTest(template = "service_npc_spawn_test_empty", batch = "quest_v2_matrix_c02_exactly", timeoutTicks = QuestGameTestTimeout.BACKSTOP_TICKS)
    public static void exactlyActionClosesAtQuantityAndCannotOvershoot(GameTestHelper helper) {
        start(helper, Kind.EXACTLY);
    }

    @GameTest(template = "service_npc_spawn_test_empty", batch = "quest_v2_matrix_c03_at_least", timeoutTicks = QuestGameTestTimeout.BACKSTOP_TICKS)
    public static void atLeastDeliverConsumesOnlyQuantityAndRetriesSavedResult(GameTestHelper helper) {
        start(helper, Kind.DELIVER);
    }

    @GameTest(template = "service_npc_spawn_test_empty", batch = "quest_v2_matrix_chain", timeoutTicks = QuestGameTestTimeout.BACKSTOP_TICKS)
    public static void chainEntersTwoNonterminalNodesAndRewardsSuccessOnce(GameTestHelper helper) {
        start(helper, Kind.CHAIN);
    }

    @GameTest(template = "service_npc_spawn_test_empty", batch = "quest_v2_matrix_failure", timeoutTicks = QuestGameTestTimeout.BACKSTOP_TICKS)
    public static void failureChooseRelaysVerbatimNoticeOnceWithoutQuestReward(GameTestHelper helper) {
        start(helper, Kind.FAILURE);
    }

    @GameTest(template = "service_npc_spawn_test_empty", batch = "quest_v2_matrix_sequence", timeoutTicks = QuestGameTestTimeout.BACKSTOP_TICKS)
    public static void sequenceOpensChildrenInOrderAndUnlocksOnlyAfterLast(GameTestHelper helper) {
        start(helper, Kind.SEQUENCE);
    }

    private enum Kind { EXACTLY, DELIVER, CHAIN, FAILURE, SEQUENCE }
    private static final UUID RUN = UUID.fromString("40000000-0000-4000-8000-000000000001");
    private static final UUID NODE_A = UUID.fromString("50000000-0000-4000-8000-000000000001");
    private static final UUID NODE_B = UUID.fromString("50000000-0000-4000-8000-000000000003");
    private static final UUID TERMINAL = UUID.fromString("50000000-0000-4000-8000-000000000002");
    private static final UUID OBJECTIVE_A = UUID.fromString("70000000-0000-4000-8000-000000000001");
    private static final UUID OBJECTIVE_B = UUID.fromString("70000000-0000-4000-8000-000000000004");
    private static final UUID DELIVER = UUID.fromString("70000000-0000-4000-8000-000000000002");
    private static final UUID ACTIVATION_A = UUID.fromString("a0000000-0000-4000-8000-000000000010");
    private static final UUID ACTIVATION_B = UUID.fromString("a0000000-0000-4000-8000-000000000012");
    private static final UUID RECIPIENT = UUID.fromString("b0000000-0000-4000-8000-000000000001");
    private static final String CHOICE = "80000000-0000-4000-8000-000000000010";

    private static void start(GameTestHelper helper, Kind kind) {
        Scenario scenario = new Scenario(helper, kind);
        scenario.guarded(scenario::start);
    }

    @FunctionalInterface private interface Step { void run() throws Exception; }

    private static final class Scenario {
        final GameTestHelper helper;
        final Kind kind;
        final MinecraftServer server;
        final UUID nodeReward = UUID.randomUUID(), questReward = UUID.randomUUID();
        final List<UUID> events = new ArrayList<>(), commands = new ArrayList<>();
        final Optional<ServerCredentials> priorCredentials;
        QuestV2ConsumerGameTests.LoopbackRails rails;
        QuestV2ConsumerGameTests.RecordingSink sink;
        QuestV2Loader loader;
        ServerPlayer player;
        QuestGiverEntity giver;
        Path durable;
        volatile String httpFailure;
        volatile String lastRequirementsBody, lastTerminalNotice;
        volatile JsonObject terminalProjection;
        volatile boolean accepted, terminal, delivered;
        volatile int node, countA, countB;
        volatile long revision = 1;
        UUID handin;
        JsonArray removalProof;
        boolean cleaned;
        String stage = "setup";
        long deliveryTime = System.currentTimeMillis();

        Scenario(GameTestHelper helper, Kind kind) {
            this.helper = helper; this.kind = kind; server = helper.getLevel().getServer();
            priorCredentials = ServerAuthRegistry.credentials(server);
        }

        void start() throws Exception {
            giver = helper.spawn(EntityRegistry.QUEST_GIVER.get(), new BlockPos(1, 1, 1));
            giver.setNoAi(true); giver.setWorldNpcPublicId(RECIPIENT);
            giver.setQuestGiverApiId(""); giver.setPersonalName("");
            player = QuestV2ConsumerGameTests.playerBy(giver, helper);
            rails = new QuestV2ConsumerGameTests.LoopbackRails();
            sink = new QuestV2ConsumerGameTests.RecordingSink(server, Map.of(player.getUUID(), player));
            durable = Files.createTempDirectory("quest-v2-matrix-");
            var client = new QuestV2Client(rails);
            loader = QuestV2Loader.forGameTesting(durable, client, sink, (pending, status, reason) -> {},
                    Set.of(player.getUUID()), QuestV2Feature.ServerState.ENABLED);
            sink.loader = loader;
            QuestV2ClientJournal.unknown();
            QuestV2ClientOffers.clear();
            QuestV2Runtime.installForGameTesting(server, loader);
            QuestV2Runtime.setChannelSupportForGameTesting(server, player.getUUID(), true);
            QuestV2Observations.installClientForTesting(client);
            QuestItemHandinClient.installV2ClientForTesting(client);
            QuestRewardDeliveryReconciler.resetPendingFetcher();
            QuestRewardDeliveryService.installClock(() -> deliveryTime);
            ServerAuthRegistry.installForGameTesting(server, ServerCredentials.forGameTesting(
                    rails.origin(), UUID.randomUUID(), "quest_v2_matrix", true, Set.of(player.getUUID())));
            repeated(QUEST_V2_JOURNAL, ignored -> journal());
            repeated(QUEST_V2_REQUIREMENTS, ignored -> lastRequirementsBody = requirements());
            repeated(QUEST_V2_OFFERS, ignored -> offers());
            repeated(QUEST_REWARD_DELIVERIES_PENDING, ignored -> rewards());
            repeated(QUEST_REWARD_DELIVERY_RESULT, this::rewardAcknowledgement);
            stage = "login";
            QuestV2ConsumerGameTests.productionLogin(player);
            await(() -> loader.journal(player.getUUID()) != null, this::offer);
        }

        void offer() {
            check(loader.journal(player.getUUID()).isEmpty(), "login unexpectedly supplied a run");
            stage = "offer";
            QuestV2ConsumerGameTests.interact(player, giver, 1L);
            await(() -> !sink.offerTokens.isEmpty(), this::accept);
        }

        void accept() {
            stage = "accept";
            rails.hold(QUEST_V2_ACCEPTANCES);
            NetworkHandler.handleQuestV2Accept(player, new ServerboundQuestV2AcceptPayload(sink.offerTokens.getLast(), 0));
            await(() -> rails.calls(QUEST_V2_ACCEPTANCES) == 1, () -> {
                assertDurableQueue(QuestV2QueueStore.Kind.ACCEPTANCE);
                rails.release(QUEST_V2_ACCEPTANCES, 200, response(bytes -> {
                    JsonObject request = parse(bytes);
                    JsonObject answer = fixture("new_run_pins.json").deepCopy();
                    retain(answer, Set.of("contract_version", "run_public_id", "quest_definition_public_id",
                            "quest_version_public_id", "quest_publication_public_id", "acceptance_replay_identity"));
                    answer.add("acceptance_replay_identity", request.get("acceptance_replay_identity"));
                    answer.addProperty("result", "accepted"); answer.addProperty("replayed", false);
                    accepted = true;
                    return answer.toString();
                }));
                await(() -> currentRequirements() != null && currentRequirements().revision() == revision
                        && loader.queue().all().isEmpty() && clientAt(NODE_A), this::exercise);
            });
        }

        void exercise() throws Exception {
            check(rails.calls(QUEST_V2_OFFERS) == 1 && rails.calls(QUEST_V2_ACCEPTANCES) == 1,
                    "production offer/accept entry points did not cross loopback once");
            check(currentRequirements().runPublicId().equals(RUN), "accepted run identity changed");
            assertLocked();
            switch (kind) {
                case EXACTLY -> exactAction(0);
                case DELIVER -> handin();
                case CHAIN -> action(false, () -> choose(() -> {
                    check(clientAt(NODE_B), "chain did not enter its second non-terminal node");
                    check(currentRequirements().objectives().stream().noneMatch(r -> r.publicId().equals(OBJECTIVE_A)),
                            "node A activation remained in node B requirements");
                    assertNoObservation(false);
                    assertLocked();
                    await(() -> PlayerDataStore.hasDeliveryProof(player, nodeReward), () -> {
                        check(player.getInventory().countItem(Items.EMERALD) == 2, "node B entry reward missing");
                        action(true, () -> choose(this::terminalChecks));
                    });
                }));
                case FAILURE -> action(false, () -> choose(this::terminalChecks));
                case SEQUENCE -> sequenceFirst();
            }
        }

        void exactAction(int completed) throws Exception {
            var requirement = currentRequirements().objectives().getFirst();
            check(currentRequirements().objectives().size() == 1 && requirement.comparator().equals("exactly")
                    && requirement.quantity() == 3 && requirement.progressPolicy().equals("event_count"), "C02 requirement");
            check(clientProjection().getAsJsonObject("current_position").getAsJsonArray("objective_groups").isEmpty(),
                    "C02 must be ungrouped");
            check(countA == completed && requirement.complete() == (completed == 3), "C02 completion boundary");
            if (completed < 3) {
                check(requirement.activationPublicId().equals(ACTIVATION_A), "C02 activation closed early");
                action(false, () -> exactAction(completed + 1));
            } else {
                check(requirement.activationPublicId() == null, "C02 activation remains open at N");
                long closedRevision = revision;
                assertNoObservation(false);
                later(() -> {
                    check(countA == 3 && revision == closedRevision && currentRequirements().revision() == closedRevision
                            && currentRequirements().objectives().getFirst().complete(), "post-completion action changed progress/revision");
                    check(events.size() == 3 && new HashSet<>(events).size() == 3
                            && rails.calls(QUEST_V2_OBSERVATIONS) == 3, "C02 needs three distinct one-observation actions");
                    check(player.getInventory().countItem(Items.EMERALD) == 0 && player.getInventory().countItem(Items.DIAMOND) == 0,
                            "post-completion action granted rewards");
                    finish();
                });
            }
        }

        void sequenceFirst() throws Exception {
            JsonObject group = clientProjection().getAsJsonObject("current_position").getAsJsonArray("objective_groups")
                    .get(0).getAsJsonObject();
            check(group.get("composition").getAsString().equals("sequence"), "client lost sequence composition");
            check(QuestV2JournalPresentation.lines().contains("  sequence"), "journal renderer did not render sequence");
            check(group.getAsJsonArray("objectives").asList().stream().map(o -> o.getAsJsonObject().get("public_id").getAsString())
                    .toList().equals(List.of(OBJECTIVE_A.toString(), OBJECTIVE_B.toString())), "client reordered sequence positions 1/2");
            check(currentRequirements().objectives().get(0).activationPublicId().equals(ACTIVATION_A)
                    && currentRequirements().objectives().get(1).activationPublicId() == null, "sequence opened both children");
            assertNoObservation(true);
            action(false, () -> {
                check(countA == 1 && countB == 0 && currentRequirements().objectives().get(0).complete(), "first sequence child");
                check(currentRequirements().objectives().get(0).activationPublicId() == null
                        && currentRequirements().objectives().get(1).activationPublicId().equals(ACTIVATION_B), "sequence activation handoff");
                List<String> lines = QuestV2JournalPresentation.lines();
                String completedLine = lines.stream().filter(line -> line.endsWith("1/1 complete")).findFirst().orElse("");
                String incompleteLine = lines.stream().filter(line -> line.endsWith("0/1")).findFirst().orElse("");
                check(!completedLine.isEmpty() && !incompleteLine.isEmpty()
                        && lines.indexOf(completedLine) < lines.indexOf(incompleteLine),
                        "renderer reordered sequence children after first completion");
                assertLocked();
                assertNoObservation(false);
                action(true, () -> {
                    check(currentRequirements().objectives().stream().allMatch(QuestV2Models.Requirement::complete), "sequence did not complete last");
                    check(clientProjection().getAsJsonObject("current_position").getAsJsonArray("objective_groups")
                            .get(0).getAsJsonObject().getAsJsonArray("objectives").asList().stream()
                            .allMatch(o -> o.getAsJsonObject().get("complete").getAsBoolean()), "client group incomplete after last child");
                    choose(this::terminalChecks);
                });
            });
        }

        void action(boolean second, Step next) throws Exception {
            stage = "action " + (second ? "B" : "A") + " " + countA + "/" + countB;
            rails.hold(QUEST_V2_OBSERVATIONS);
            int calls = rails.calls(QUEST_V2_OBSERVATIONS);
            long before = revision;
            List<UUID> ids = watch(second);
            check(ids.size() == 1, "matching watcher action must enqueue exactly one observation");
            UUID event = ids.getFirst();
            check(!events.contains(event), "watcher reused an event UUID"); events.add(event);
            var row = QuestV2ObservationOutbox.find(server, event).orElseThrow();
            check(row.v2().run().equals(RUN) && row.v2().objective().equals(second ? OBJECTIVE_B : OBJECTIVE_A)
                    && row.v2().activation().equals(second ? ACTIVATION_B : ACTIVATION_A), "outbox target binding");
            Path file = server.getWorldPath(LevelResource.ROOT)
                    .resolve("data/" + QuestActionOutboxStore.V2_DATA_NAME + ".dat");
            var saved = QuestActionOutboxStore.load(NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap()).getCompound("data"),
                    server.registryAccess());
            check(saved.find(event).isPresent() && Arrays.equals(QuestV2Observations.encode(row),
                    QuestV2Observations.encode(saved.find(event).orElseThrow())), "action evidence not durably saved before HTTP");
            await(() -> rails.calls(QUEST_V2_OBSERVATIONS) == calls + 1, () -> {
                check(Arrays.equals(rails.bodies(QUEST_V2_OBSERVATIONS).getLast(), QuestV2Observations.encode(row)),
                        "HTTP observation differs from durable outbox");
                rails.release(QUEST_V2_OBSERVATIONS, 200, response(bytes -> appliedObservation(bytes, second)));
                await(() -> QuestV2ObservationOutbox.find(server, event).isEmpty()
                        && currentRequirements() != null
                        && currentRequirements().revision() == before + 1 && clientRevision() == before + 1, next);
            });
        }

        List<UUID> watch(boolean second) {
            QuestAction action = second ? QuestAction.DIRT_GATHER : QuestAction.CROP_HARVEST;
            QuestActionSubject subject = second ? QuestActionSubject.builder().text("item_id", "minecraft:dirt").build()
                    : QuestActionSubject.builder().text("plot_key", "matrix").text("crop_id", "wheat")
                    .text("crop_cycle_uuid", UUID.randomUUID().toString()).text("planter_uuid", player.getStringUUID()).build();
            return QuestObjectiveWatcher.onQuestAction(player, action, player.serverLevel(), player.blockPosition(), subject);
        }

        void assertNoObservation(boolean second) {
            int before = rails.calls(QUEST_V2_OBSERVATIONS);
            check(watch(second).isEmpty(), "closed/unopened activation enqueued an observation");
            check(QuestActionOutbox.entriesFor(server, player.getUUID()).isEmpty(), "closed/unopened activation entered outbox");
            check(rails.calls(QUEST_V2_OBSERVATIONS) == before, "closed/unopened activation crossed HTTP");
        }

        void assertLocked() {
            check(clientProjection().getAsJsonObject("current_position").getAsJsonArray("choices").get(0)
                    .getAsJsonObject().get("locked").getAsBoolean(), "incomplete node choice rendered unlocked");
            int before = rails.calls(QUEST_V2_COMMANDS);
            NetworkHandler.handleQuestV2Choose(player, new ServerboundQuestV2ChoosePayload(RUN, CHOICE));
            check(loader.queue().all().isEmpty() && rails.calls(QUEST_V2_COMMANDS) == before,
                    "locked choose queued or submitted a command");
        }

        void choose(Step next) {
            stage = "choose from " + node;
            check(!clientProjection().getAsJsonObject("current_position").getAsJsonArray("choices").get(0)
                    .getAsJsonObject().get("locked").getAsBoolean(), "completed node choice stayed locked");
            long before = revision;
            int calls = rails.calls(QUEST_V2_COMMANDS);
            rails.hold(QUEST_V2_COMMANDS);
            NetworkHandler.handleQuestV2Choose(player, new ServerboundQuestV2ChoosePayload(RUN, CHOICE));
            await(() -> rails.calls(QUEST_V2_COMMANDS) == calls + 1, () -> {
                QuestV2QueueStore.Pending pending = assertDurableQueue(QuestV2QueueStore.Kind.COMMAND);
                check(!commands.contains(pending.replayIdentity()), "choose reused durable command identity");
                commands.add(pending.replayIdentity());
                JsonObject request = parse(rails.bodies(QUEST_V2_COMMANDS).getLast());
                check(request.get("expected_revision").getAsLong() == before
                        && Arrays.equals(pending.body(), rails.bodies(QUEST_V2_COMMANDS).getLast()), "choose body/revision differs from saved command");
                rails.release(QUEST_V2_COMMANDS, 200, response(this::appliedChoose));
                await(() -> revision == before + 1 && loader.queue().all().isEmpty()
                        && (terminal ? sink.notices.size() == 1 : clientAt(NODE_B) && clientRevision() == before + 1), () -> {
                    check(rails.calls(QUEST_V2_COMMANDS) == calls + 1, "applied choose retried unexpectedly");
                    next.run();
                });
            });
        }

        QuestV2QueueStore.Pending assertDurableQueue(QuestV2QueueStore.Kind expected) throws Exception {
            check(loader.queue().all().size() == 1, "expected one durable " + expected);
            var pending = loader.queue().all().getFirst();
            check(pending.kind() == expected, "wrong queue kind");
            var disk = JsonParser.parseString(Files.readString(durable.resolve("queue/pending.json"))).getAsJsonArray();
            check(disk.size() == 1, "command/acceptance not saved before HTTP");
            JsonObject saved = disk.get(0).getAsJsonObject();
            check(saved.get("replay_identity").getAsString().equals(pending.replayIdentity().toString())
                    && Arrays.equals(Base64.getDecoder().decode(saved.get("body").getAsString()), pending.body()), "durable queue identity/body differs");
            return pending;
        }

        void terminalChecks() {
            stage = "terminal notice and rewards";
            await(() -> terminalProjection != null && loader.journal(player.getUUID()).isEmpty() && QuestV2ClientJournal.runs() != null
                    && QuestV2ClientJournal.runs().isEmpty()
                    && (kind != Kind.CHAIN || PlayerDataStore.hasDeliveryProof(player, questReward)), () -> {
                String outcome = outcome();
                JsonObject terminalRequirements = parse(lastRequirementsBody.getBytes(StandardCharsets.UTF_8));
                check(terminalRequirements.get("run_status").getAsString().equals("terminal")
                        && terminalRequirements.get("run_outcome").getAsString().equals(outcome)
                        && terminalRequirements.get("node_public_id").getAsString().equals(TERMINAL.toString()), "terminal requirements identity/status/outcome");
                check(terminalProjection.getAsJsonObject("run").get("public_id").getAsString().equals(RUN.toString())
                        && terminalProjection.getAsJsonObject("current_position").get("node_public_id").getAsString().equals(TERMINAL.toString()),
                        "terminal journal read did not retain run identity and enter the terminal position");
                JsonObject noticeEnvelope = terminalRequirements.getAsJsonObject("terminal_notice");
                check(noticeEnvelope.keySet().equals(Set.of("contract_version", "run"))
                        && noticeEnvelope.getAsJsonObject("run").keySet().equals(Set.of("public_id", "status", "revision", "outcome")),
                        "terminal notice must use the five-path envelope");
                String notice = lastTerminalNotice;
                check(notice.contains("\n"), "verbatim notice control needs distinctive wire whitespace");
                check(sink.notices.equals(List.of(notice)), "terminal five-path notice was changed or duplicated");
                check(QuestV2JournalPresentation.lines().contains("Outcome: " + outcome), "client did not show " + outcome);
                check(loader.activeRequirements(player.getUUID()).isEmpty(), "terminal retained active requirements");
                assertNoObservation(false); assertNoObservation(true);
                if (kind == Kind.CHAIN) {
                    check(commands.size() == 2 && new HashSet<>(commands).size() == 2, "chain did not use two command identities");
                    check(PlayerDataStore.deliveryProofIsOnDisk(player, nodeReward)
                            && PlayerDataStore.deliveryProofIsOnDisk(player, questReward), "chain rewards missing permanent disk proof");
                    check(player.getInventory().countItem(Items.EMERALD) == 2 && player.getInventory().countItem(Items.DIAMOND) == 1,
                            "chain reward amounts/duplicate application");
                    QuestRewardDeliveryLedger.store(server).removeForTesting(nodeReward);
                    QuestRewardDeliveryLedger.store(server).removeForTesting(questReward);
                    PlayerDataStore.removeAppliedDeliveryMarker(player, nodeReward);
                    PlayerDataStore.removeAppliedDeliveryMarker(player, questReward);
                } else {
                    check(!PlayerDataStore.hasDeliveryProof(player, questReward) && player.getInventory().countItem(Items.DIAMOND) == 0,
                            "failure/non-rewarded run received quest reward");
                }
                // Read the same terminal requirements again, including after the client's acknowledgement.
                int reads = rails.calls(QUEST_V2_REQUIREMENTS);
                var refreshed = loader.refresh(server, player.getUUID());
                QuestRewardDeliveryReconciler.clearPendingFetchIntervalForTesting(server, player.getUUID());
                var replay = QuestRewardDeliveryReconciler.discoverPending(player);
                await(() -> refreshed.isDone() && replay.isDone() && rails.calls(QUEST_V2_REQUIREMENTS) > reads, () -> {
                    check(refreshed.join() && replay.join(), "repeat terminal read/reward discovery failed");
                    later(() -> {
                        check(sink.notices.equals(List.of(notice)) && QuestV2ClientJournal.runs().isEmpty(), "repeat read re-notified or restored terminal run");
                        check(player.getInventory().countItem(Items.DIAMOND) == (kind == Kind.CHAIN ? 1 : 0)
                                && player.getInventory().countItem(Items.EMERALD) == (kind == Kind.CHAIN ? 2 : 0), "reward replay changed inventory");
                        finish();
                    });
                });
            });
        }

        void handin() {
            stage = "observed recipient hand-in";
            check(currentRequirements().objectives().size() == 1
                    && currentRequirements().objectives().getFirst().comparator().equals("at_least"), "C03 sole at_least objective");
            player.getInventory().add(new ItemStack(Items.WHEAT, 5)); // N=3, k=2.
            QuestV2Handins.pauseAfterRemovalForTesting(true);
            rails.hold(QUEST_V2_HANDINS);
            clickRecipient();
            check(rails.calls(QUEST_V2_HANDINS) == 0, "first observed interaction skipped confirmation");
            clickRecipient();
            await(() -> rails.calls(QUEST_V2_HANDINS) == 1, () -> {
                JsonObject request = parse(rails.bodies(QUEST_V2_HANDINS).getFirst());
                handin = UUID.fromString(request.get("handin_uuid").getAsString());
                var row = QuestV2HandinLedger.find(server, handin).orElseThrow();
                check(row.v2().required().equals(List.of(QuestHandinRemoval.literal(0, "minecraft:wheat", 3))), "prepare count must be exactly N, not N+k");
                check(request.get("recipient_key").getAsString().equals(RECIPIENT.toString())
                        && request.get("objective_public_id").getAsString().equals(DELIVER.toString()), "observed recipient/objective binding");
                rails.release(QUEST_V2_HANDINS, 200, response(bytes -> {
                    JsonObject answer = handinFixture("prepare_applied");
                    correlateHandin(answer, parse(bytes));
                    answer.addProperty("activation_public_id", "a0000000-0000-4000-8000-000000000011");
                    answer.addProperty("run_revision", revision);
                    return answer.toString();
                }));
                await(() -> QuestV2HandinLedger.find(server, handin).orElseThrow().localState() == QuestHandinLocalState.REMOVED_LOCAL,
                        this::removalBeforeResult);
            });
        }

        void removalBeforeResult() throws Exception {
            stage = "durable removal before result";
            check(rails.calls(QUEST_V2_HANDIN_RESULT) == 0 && player.getInventory().countItem(Items.WHEAT) == 2,
                    "hand-in result preceded removal boundary or removed more than N");
            var row = QuestV2HandinLedger.find(server, handin).orElseThrow();
            check(PlayerDataStore.handinRemoval(player, handin).orElseThrow().proof().equals(row.proof()), "removal proof differs");
            Path playerFile = server.getWorldPath(LevelResource.PLAYER_DATA_DIR).resolve(player.getStringUUID() + ".dat");
            var saved = NbtIo.readCompressed(playerFile, NbtAccounter.unlimitedHeap());
            var markers = saved.getCompound("NeoForgeData").getCompound(PlayerDataStore.PERSISTENT_KEY)
                    .getList(PlayerDataStore.HANDIN_REMOVALS, Tag.TAG_COMPOUND);
            check(markers.size() == 1 && markers.getCompound(0).getString("HandinUuid").equals(handin.toString())
                    && markers.getCompound(0).getString("RequestUuid").equals(row.requestUuid().toString())
                    && QuestHandinRemovalNbt.fromList(markers.getCompound(0).getList("Proof", Tag.TAG_COMPOUND)).equals(row.proof()),
                    "HANDIN_REMOVALS identity and exact N-item proof were not persisted before telling Rails");
            removalProof = QuestV2HandinProtocol.items(row.proof(), true);
            repeated(QUEST_V2_HANDIN_RECONCILE, this::reconcile);
            rails.hold(QUEST_V2_HANDIN_RESULT);
            repeated(QUEST_V2_HANDIN_RESULT, bytes -> {
                JsonObject request = parse(bytes);
                check(request.get("removed").getAsBoolean() && request.getAsJsonArray("removed_items").equals(removalProof), "result evidence differs from N-item proof");
                if (!delivered) { delivered = true; revision++; }
                JsonObject answer = handinFixture("result_consumed");
                correlateHandin(answer, request); answer.addProperty("run_revision", revision);
                return answer.toString();
            });
            QuestV2Handins.pauseAfterRemovalForTesting(false);
            QuestV2Handins.logout(player); QuestV2Handins.recover(player);
            await(() -> rails.calls(QUEST_V2_HANDIN_RESULT) == 1, () -> {
                check(player.getInventory().countItem(Items.WHEAT) == 2, "recovery removed items a second time");
                // A retryable transport answer leaves the saved evidence owed; the next result is retried byte-for-byte.
                rails.release(QUEST_V2_HANDIN_RESULT, 500, response(ignored -> handinFixture("result_consumed").toString()));
                await(() -> QuestV2HandinLedger.find(server, handin).orElseThrow().lastError().equals("result_uncertain"), () -> {
                    QuestV2Handins.logout(player); QuestV2Handins.recover(player);
                    await(() -> QuestV2HandinLedger.find(server, handin).orElseThrow().localState() == QuestHandinLocalState.CONSUMED
                            && currentRequirements() != null && currentRequirements().objectives().getFirst().complete(), this::handinFinished);
                });
            });
        }

        void handinFinished() {
            var bodies = rails.bodies(QUEST_V2_HANDIN_RESULT);
            check(bodies.size() == 2 && Arrays.equals(bodies.get(0), bodies.get(1)), "hand-in retry changed saved result identity/evidence");
            check(parse(bodies.get(1)).getAsJsonArray("removed_items").get(0).getAsJsonObject().get("count").getAsInt() == 3,
                    "hand-in result did not contain exactly N");
            check(player.getInventory().countItem(Items.WHEAT) == 2, "C03 must leave k items after retry");
            var inquiries = rails.bodies(QUEST_V2_HANDIN_RECONCILE);
            check(inquiries.size() >= 3, "C03 did not reconcile before both sends and verify consumed settlement");
            for (byte[] bytes : inquiries) {
                JsonObject inquiry = parse(bytes);
                check(inquiry.get("player_uuid").getAsString().equals(player.getStringUUID())
                        && inquiry.getAsJsonArray("handin_uuids").size() == 1
                        && inquiry.getAsJsonArray("handin_uuids").get(0).getAsString().equals(handin.toString()),
                        "reconcile changed hand-in/player identity");
            }
            QuestV2Handins.logout(player); QuestV2Handins.recover(player);
            later(() -> {
                check(rails.calls(QUEST_V2_HANDIN_RESULT) == 2 && player.getInventory().countItem(Items.WHEAT) == 2,
                        "settled hand-in recovery removed/reported again");
                finish();
            });
        }

        void clickRecipient() {
            check(CommonHooks.onInteractEntityAt(player, giver, Vec3.ZERO, InteractionHand.MAIN_HAND) == InteractionResult.SUCCESS,
                    "observed NPC interaction was not consumed by hand-in handler");
        }

        synchronized String appliedObservation(byte[] bytes, boolean second) {
            JsonObject request = parse(bytes);
            check(request.get("run_public_id").getAsString().equals(RUN.toString())
                    && request.get("objective_public_id").getAsString().equals((second ? OBJECTIVE_B : OBJECTIVE_A).toString()), "observation correlation");
            check(request.getAsJsonObject("observation").get("action").getAsString().equals(second ? "dirt_gather" : "crop_harvest"), "watcher action discriminator");
            check(!terminal && (second ? countB == 0 && (node == 1 || kind == Kind.SEQUENCE && countA == 1)
                    : node == 0 && countA < target()), "Rails received a closed/unopened activation observation");
            if (second) countB++; else countA++;
            revision++;
            JsonObject answer = fixture("observation_receipts.json").getAsJsonObject("applied").deepCopy();
            answer.add("event_uuid", request.get("event_uuid")); answer.add("request_uuid", request.get("request_uuid"));
            answer.addProperty("run_revision", revision);
            return answer.toString();
        }

        synchronized String appliedChoose(byte[] bytes) {
            JsonObject request = parse(bytes);
            check(nodeComplete() && !terminal && request.get("expected_revision").getAsLong() == revision, "Rails received locked/stale choose");
            if (kind == Kind.CHAIN && node == 0) node = 1;
            else { node = 2; terminal = true; }
            revision++;
            JsonObject answer = fixture("command_replay.json").getAsJsonObject("original_response").deepCopy();
            answer.add("request_uuid", request.get("request_uuid"));
            answer.add("command_replay_identity", request.get("command_replay_identity"));
            answer.addProperty("run_revision", revision);
            return answer.toString();
        }

        synchronized String requirements() {
            JsonObject root = fixture("requirements.json").getAsJsonObject(terminal ? "terminal" : "open").deepCopy();
            root.addProperty("run_revision", revision); root.addProperty("node_public_id", nodeId().toString());
            if (terminal) {
                root.addProperty("run_outcome", outcome());
                JsonObject notice = root.getAsJsonObject("terminal_notice").getAsJsonObject("run");
                notice.addProperty("revision", revision); notice.addProperty("outcome", outcome());
            } else {
                JsonArray objectives = new JsonArray();
                if (kind == Kind.DELIVER) {
                    JsonObject deliver = root.getAsJsonArray("objectives").get(1).getAsJsonObject().deepCopy();
                    deliver.addProperty("quantity", 3); deliver.addProperty("comparator", "at_least");
                    deliver.addProperty("complete", delivered);
                    if (delivered) deliver.add("activation_public_id", JsonNull.INSTANCE);
                    objectives.add(deliver);
                } else {
                    if (node == 0) objectives.add(actionRequirement(false));
                    if (node == 1 || kind == Kind.SEQUENCE) objectives.add(actionRequirement(true));
                }
                root.add("objectives", objectives);
            }
            if (terminal) {
                JsonObject notice = root.getAsJsonObject("terminal_notice");
                lastTerminalNotice = new GsonBuilder().setPrettyPrinting().create().toJson(notice);
                return root.toString().replace("\"terminal_notice\":" + notice, "\"terminal_notice\":" + lastTerminalNotice);
            }
            return root.toString();
        }

        JsonObject actionRequirement(boolean second) {
            JsonObject value = fixture("requirements.json").getAsJsonObject("open").getAsJsonArray("objectives").get(0).getAsJsonObject().deepCopy();
            value.addProperty("public_id", (second ? OBJECTIVE_B : OBJECTIVE_A).toString());
            value.addProperty("reference_key", second ? "dirt_gather" : "crop_harvest");
            value.addProperty("quantity", second ? 1 : target());
            value.addProperty("comparator", kind == Kind.EXACTLY ? "exactly" : "at_least");
            boolean complete = second ? countB == 1 : countA == target();
            value.addProperty("complete", complete);
            if (complete || second && kind == Kind.SEQUENCE && countA == 0) value.add("activation_public_id", JsonNull.INSTANCE);
            else value.addProperty("activation_public_id", (second ? ACTIVATION_B : ACTIVATION_A).toString());
            return value;
        }

        synchronized String journal() {
            JsonObject root = fixture("journal.json").getAsJsonArray("pages").get(0).getAsJsonObject().deepCopy();
            JsonArray runs = new JsonArray();
            if (accepted) {
                JsonObject view = projection();
                if (terminal) terminalProjection = view.deepCopy();
                runs.add(view);
            }
            root.add("runs", runs); root.add("next_cursor", JsonNull.INSTANCE);
            return root.toString();
        }

        JsonObject projection() {
            JsonObject projection = fixture("client_projection.json").getAsJsonObject("cases").getAsJsonObject("format_2").deepCopy();
            JsonObject run = projection.getAsJsonObject("run");
            run.addProperty("revision", revision); run.addProperty("status", terminal ? "terminal" : "active");
            if (terminal) run.addProperty("outcome", outcome()); else run.add("outcome", JsonNull.INSTANCE);
            JsonObject position = projection.getAsJsonObject("current_position");
            position.addProperty("node_public_id", nodeId().toString());
            JsonArray groups = new JsonArray();
            if (!terminal && kind != Kind.EXACTLY && kind != Kind.DELIVER) {
                JsonObject group = position.getAsJsonArray("objective_groups").get(0).getAsJsonObject().deepCopy();
                group.addProperty("composition", kind == Kind.SEQUENCE ? "sequence" : "all");
                JsonArray objectives = new JsonArray();
                if (node == 0) objectives.add(projectedObjective(false));
                if (node == 1 || kind == Kind.SEQUENCE) objectives.add(projectedObjective(true));
                group.add("objectives", objectives); groups.add(group);
            }
            position.add("objective_groups", groups);
            if (terminal) position.add("choices", new JsonArray());
            else position.getAsJsonArray("choices").get(0).getAsJsonObject().addProperty("locked", !nodeComplete());
            return projection;
        }

        JsonObject projectedObjective(boolean second) {
            JsonObject value = fixture("client_projection.json").getAsJsonObject("cases").getAsJsonObject("format_2").getAsJsonObject("current_position").getAsJsonArray("objective_groups")
                    .get(0).getAsJsonObject().getAsJsonArray("objectives").get(0).getAsJsonObject().deepCopy();
            value.addProperty("public_id", (second ? OBJECTIVE_B : OBJECTIVE_A).toString());
            value.addProperty("progress", second ? countB : countA); value.addProperty("target", second ? 1 : target());
            value.addProperty("complete", second ? countB == 1 : countA == target());
            return value;
        }

        String offers() {
            return fixture("offers.json").toString();
        }

        // D-0110's existing pending-delivery wire shape, derived in memory from released pins and item rows.
        synchronized String rewards() {
            JsonObject root = fixture("new_run_pins.json").deepCopy();
            retain(root, Set.of("player_uuid")); root.addProperty("player_uuid", player.getStringUUID()); root.addProperty("protocol_version", 1);
            JsonArray deliveries = new JsonArray();
            if (kind == Kind.CHAIN && node >= 1) deliveries.add(reward(nodeReward, "node_reward", "minecraft:emerald", 2));
            if (kind == Kind.CHAIN && terminal) deliveries.add(reward(questReward, "quest_reward", "minecraft:diamond", 1));
            root.add("deliveries", deliveries);
            return root.toString();
        }

        JsonObject reward(UUID id, String effect, String item, int count) {
            JsonObject row = fixture("new_run_pins.json").deepCopy(); retain(row, Set.of());
            row.addProperty("delivery_uuid", id.toString()); row.add("quest_id", JsonNull.INSTANCE); row.add("quest_state_id", JsonNull.INSTANCE);
            row.addProperty("transition_key", "v2:" + RUN + ":" + (effect.equals("node_reward") ? NODE_B : TERMINAL) + ":" + effect);
            row.addProperty("created_at", "2026-10-19T00:00:00Z");
            JsonArray items = handinFixture("prepare_applied").getAsJsonArray("required_items").deepCopy();
            JsonObject stack = items.get(0).getAsJsonObject(); stack.addProperty("id", item); stack.addProperty("count", count); stack.addProperty("temporary", false);
            row.add("items", items); return row;
        }

        String rewardAcknowledgement(byte[] bytes) {
            JsonObject request = parse(bytes);
            JsonObject answer = fixture("new_run_pins.json").deepCopy(); retain(answer, Set.of());
            answer.addProperty("protocol_version", 1); answer.add("delivery_uuid", request.get("delivery_uuid"));
            answer.addProperty("state", "acknowledged"); answer.add("outcome", request.get("outcome")); answer.addProperty("duplicate", false);
            return answer.toString();
        }

        synchronized String reconcile(byte[] bytes) {
            JsonObject request = parse(bytes);
            JsonObject answer = handinFixture("reconcile");
            JsonArray rows = new JsonArray();
            for (var value : answer.getAsJsonArray("handins")) {
                JsonObject row = value.getAsJsonObject();
                if (!row.get("outcome").getAsString().equals(delivered ? "consumed" : "pending")) continue;
                row.addProperty("handin_uuid", handin.toString());
                if (row.has("required_items")) row.add("required_items", handinFixture("prepare_applied").get("required_items"));
                if (row.has("removed_items")) row.add("removed_items", removalProof.deepCopy());
                rows.add(row);
            }
            answer.add("handins", rows); answer.add("request_uuid", request.get("request_uuid")); return answer.toString();
        }

        void correlateHandin(JsonObject answer, JsonObject request) {
            answer.add("handin_uuid", request.get("handin_uuid")); answer.add("request_uuid", request.get("request_uuid"));
            answer.addProperty("run_public_id", RUN.toString()); answer.addProperty("objective_public_id", DELIVER.toString());
        }

        int target() { return kind == Kind.EXACTLY ? 3 : 1; }
        String outcome() { return kind == Kind.FAILURE ? "failure" : "success"; }
        UUID nodeId() { return terminal ? TERMINAL : node == 1 ? NODE_B : NODE_A; }
        boolean nodeComplete() {
            if (kind == Kind.DELIVER) return delivered;
            if (kind == Kind.SEQUENCE) return countA == 1 && countB == 1;
            return node == 0 ? countA == target() : countB == 1;
        }

        QuestV2Models.Requirements currentRequirements() {
            return loader.activeRequirements(player.getUUID()).stream().filter(r -> r.runPublicId().equals(RUN)).findFirst().orElse(null);
        }
        JsonObject clientProjection() {
            var runs = QuestV2ClientJournal.runs();
            check(runs != null && runs.size() == 1, "client must show exactly the accepted run");
            JsonObject run = runs.getFirst();
            check(run.getAsJsonObject("run").get("public_id").getAsString().equals(RUN.toString()), "client run identity changed");
            return run;
        }
        boolean clientAt(UUID id) {
            var runs = QuestV2ClientJournal.runs();
            return runs != null && runs.size() == 1 && runs.getFirst().getAsJsonObject("run").get("public_id").getAsString().equals(RUN.toString())
                    && runs.getFirst().getAsJsonObject("current_position").get("node_public_id").getAsString().equals(id.toString());
        }
        long clientRevision() {
            var runs = QuestV2ClientJournal.runs();
            return runs == null || runs.isEmpty() ? -1 : runs.getFirst().getAsJsonObject("run").get("revision").getAsLong();
        }

        void repeated(Endpoint endpoint, Function<byte[], String> answer) { rails.answerRepeatedly(endpoint, 200, response(answer)); }
        Function<byte[], String> response(Function<byte[], String> answer) {
            return bytes -> {
                try { return answer.apply(bytes); }
                catch (Throwable failure) {
                    httpFailure = failure.toString();
                    // Preserve a fixture-derived response while the server-thread guard reports the assertion.
                    return fixture("command_replay.json").getAsJsonObject("conflict_response").deepCopy().toString();
                }
            };
        }
        void await(Supplier<Boolean> condition, Step next) {
            awaitUntil(condition, next, QuestGameTestTimeout.deadline(400));
        }

        private void awaitUntil(Supplier<Boolean> condition, Step next, long deadline) {
            helper.runAfterDelay(1, () -> guarded(() -> {
                deliveryTime += 1_000;
                QuestRewardDeliveryReconciler.tick(server);
                if (condition.get()) next.run();
                else if (QuestGameTestTimeout.expired(deadline)) throw new GameTestAssertException("matrix timeout at " + stage
                        + " observations=" + rails.calls(QUEST_V2_OBSERVATIONS) + " commands=" + rails.calls(QUEST_V2_COMMANDS)
                        + " requirements=" + rails.calls(QUEST_V2_REQUIREMENTS) + " messages=" + sink.messages);
                else awaitUntil(condition, next, deadline);
            }));
        }
        void later(Step step) { helper.runAfterDelay(10, () -> guarded(step)); }
        void guarded(Step step) {
            if (cleaned) return;
            try {
                if (httpFailure != null) throw new GameTestAssertException("loopback: " + httpFailure);
                step.run();
            } catch (Throwable failure) {
                try { cleanup(); } catch (Throwable cleanupFailure) { failure.addSuppressed(cleanupFailure); }
                throw new GameTestAssertException(kind + " at " + stage + ": " + failure);
            }
        }
        void finish() {
            check(httpFailure == null && sink.offThreadCalls == 0, "HTTP assertion/client work escaped server thread");
            cleanup(); helper.succeed();
        }
        void cleanup() {
            if (cleaned) return; cleaned = true;
            QuestV2Handins.pauseAfterRemovalForTesting(false);
            if (rails != null) rails.close();
            QuestV2Observations.installClientForTesting(null); QuestItemHandinClient.installV2ClientForTesting(null);
            QuestRewardDeliveryReconciler.resetPendingFetcher(); QuestRewardDeliveryReconciler.clear(server);
            QuestRewardDeliveryService.resetClock();
            QuestRewardDeliveryLedger.store(server).removeForTesting(nodeReward); QuestRewardDeliveryLedger.store(server).removeForTesting(questReward);
            if (player != null) {
                QuestV2Handins.logout(player);
                for (var row : QuestV2HandinLedger.store(server).entriesFor(player.getUUID())) {
                    QuestV2HandinLedger.store(server).removeForTesting(row.handinUuid());
                    PlayerDataStore.forgetHandinRemoval(player, row.handinUuid());
                    QuestItemHandinReconciler.release(server, row.handinUuid());
                }
                for (var row : QuestActionOutbox.entriesFor(server, player.getUUID())) QuestActionOutbox.remove(server, row.eventUuid());
                QuestV2ConsumerGameTests.removePlayers(server, player);
            }
            if (giver != null) giver.discard();
            QuestV2Runtime.remove(server); QuestV2ClientJournal.unknown(); QuestV2ClientOffers.clear();
            if (priorCredentials.isPresent()) ServerAuthRegistry.installForGameTesting(server, priorCredentials.get());
            else ServerAuthRegistry.clear(server);
        }
    }

    private static JsonObject handinFixture(String name) {
        return fixture("handin_envelopes.json").getAsJsonObject("cases").getAsJsonObject(name).getAsJsonObject("response").deepCopy();
    }
    private static JsonObject parse(byte[] bytes) { return JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject(); }
    private static void retain(JsonObject object, Set<String> keys) { new HashSet<>(object.keySet()).stream().filter(key -> !keys.contains(key)).forEach(object::remove); }
    private static void check(boolean condition, String message) { if (!condition) throw new GameTestAssertException(message); }
}
