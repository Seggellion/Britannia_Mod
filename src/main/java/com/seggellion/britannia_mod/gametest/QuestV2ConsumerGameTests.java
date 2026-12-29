package com.seggellion.britannia_mod.gametest;

import com.google.gson.JsonNull;
import com.seggellion.britannia_mod.quest.delivery.*;
import com.seggellion.britannia_mod.skill.SkillManager;
import com.seggellion.britannia_mod.quest.action.*;
import com.seggellion.britannia_mod.quest.handin.*;
import com.seggellion.britannia_mod.player.PlayerDataStore;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.seggellion.britannia_mod.BritanniaMod;
import com.seggellion.britannia_mod.client.gui.QuestV2JournalPresentation;
import com.seggellion.britannia_mod.network.payload.ClientboundQuestV2Payload;
import com.seggellion.britannia_mod.network.payload.ServerboundQuestV2NoticeAckPayload;
import com.seggellion.britannia_mod.network.payload.ServerboundQuestV2ChoosePayload;
import com.seggellion.britannia_mod.network.payload.QuestV2HelloPayload;
import com.seggellion.britannia_mod.network.payload.ServerboundQuestV2AcceptPayload;
import com.seggellion.britannia_mod.network.payload.QuestActionC2SPayload;
import com.seggellion.britannia_mod.network.NetworkHandler;
import com.seggellion.britannia_mod.quest.QuestProxyService;
import com.seggellion.britannia_mod.quest.ServerQuestService;
import com.seggellion.britannia_mod.quest.ServerQuestTable;
import com.seggellion.britannia_mod.quest.events.QuestEventHandlers;
import com.seggellion.britannia_mod.quest.authority.QuestAuthorityCapabilities;
import com.seggellion.britannia_mod.quest.v2.QuestV2Client;
import com.seggellion.britannia_mod.quest.v2.QuestV2ClientJournal;
import com.seggellion.britannia_mod.quest.v2.QuestV2ClientOffers;
import com.seggellion.britannia_mod.quest.v2.QuestV2Loader;
import com.seggellion.britannia_mod.quest.v2.QuestV2Models;
import com.seggellion.britannia_mod.quest.v2.QuestV2QueueStore;
import com.seggellion.britannia_mod.quest.v2.QuestV2Feature;
import com.seggellion.britannia_mod.quest.v2.QuestV2Runtime;
import com.seggellion.britannia_mod.server.auth.ServerAuthRegistry;
import com.seggellion.britannia_mod.server.auth.ServerCredentials;
import com.seggellion.britannia_mod.server.http.RailsApiUrlResolver;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.core.BlockPos;
import com.seggellion.britannia_mod.entity.QuestGiverEntity;
import com.seggellion.britannia_mod.registry.EntityRegistry;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Base64;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Function;
import java.util.function.Supplier;

/** Fixture-driven consumer coverage over a real loopback HTTP boundary. */
@GameTestHolder(BritanniaMod.MODID)
@PrefixGameTestTemplate(false)
public final class QuestV2ConsumerGameTests {
    private static final UUID RUN = UUID.fromString("40000000-0000-4000-8000-000000000001");
    private static final String CHOICE = "80000000-0000-4000-8000-000000000010";

    private QuestV2ConsumerGameTests() {}

    @GameTest(template = "service_npc_spawn_test_empty", batch = "quest_v2_gameplay_loopback", timeoutTicks = QuestGameTestTimeout.BACKSTOP_TICKS)
    public static void actionRetryAndObservedDeliverShortfallThenLostResultUseExistingLedgers(GameTestHelper helper) {
        try { new GameplayScenario(helper).start(); }
        catch (Throwable failure) { throw new GameTestAssertException("gameplay setup: " + failure.getMessage()); }
    }

    @GameTest(template = "service_npc_spawn_test_empty", batch = "quest_v2_rewarded_removal_recovery", timeoutTicks = QuestGameTestTimeout.BACKSTOP_TICKS)
    public static void rewardedRunRecoversRemovedBeforeResultThenGainsSkillChoosesAndNotifiesClient(GameTestHelper helper) {
        try { var scenario = new GameplayScenario(helper); scenario.pauseRemoved = true; scenario.start(); }
        catch (Throwable failure) { throw new GameTestAssertException("rewarded recovery setup: " + failure.getMessage()); }
    }

    @GameTest(template = "service_npc_spawn_test_empty", batch = "quest_v2_recovery_columns", timeoutTicks = QuestGameTestTimeout.BACKSTOP_TICKS)
    public static void v2RecoveryUsesRemovalMarkersForBothColumnsAndKeepsStrandedProof(GameTestHelper helper) {
        try { var scenario = new GameplayScenario(helper); scenario.recoveryMatrix = true; scenario.start(); }
        catch (Throwable failure) { throw new GameTestAssertException("recovery setup: " + failure.getMessage()); }
    }

    @GameTest(template = "service_npc_spawn_test_empty", batch = "quest_v2_refund_isolation", timeoutTicks = QuestGameTestTimeout.BACKSTOP_TICKS)
    public static void concurrentHandinsRefundIntoFullPacksAndReplayOncePerPlayer(GameTestHelper helper) {
        try { var scenario = new GameplayScenario(helper); scenario.refundAndIsolation = true; scenario.start(); }
        catch (Throwable failure) { throw new GameTestAssertException("refund setup: " + failure.getMessage()); }
    }

    @GameTest(template = "service_npc_spawn_test_empty", batch = "quest_v2_selection_carrots", timeoutTicks = QuestGameTestTimeout.BACKSTOP_TICKS)
    public static void anySiblingCarrotsSelectableWithoutPreparingWheat(GameTestHelper helper) {
        try { var scenario = new GameplayScenario(helper); scenario.selection = true; scenario.start(); }
        catch (Throwable failure) { throw new GameTestAssertException("selection setup: " + failure.getMessage()); }
    }

    @GameTest(template = "service_npc_spawn_test_empty", batch = "quest_v2_selection_identical", timeoutTicks = QuestGameTestTimeout.BACKSTOP_TICKS)
    public static void identicalItemsSecondObjectiveSelectableWithoutPreparingFirst(GameTestHelper helper) {
        try { var scenario = new GameplayScenario(helper); scenario.selection = true; scenario.identicalItems = true; scenario.start(); }
        catch (Throwable failure) { throw new GameTestAssertException("selection setup: " + failure.getMessage()); }
    }

    @GameTest(template = "service_npc_spawn_test_empty", batch = "quest_v2_delayed_abandonment", timeoutTicks = QuestGameTestTimeout.BACKSTOP_TICKS)
    public static void delayedUnknownDiscoveryCannotAbandonNewObservedRemoval(GameTestHelper helper) {
        try { var scenario = new GameplayScenario(helper); scenario.abandonmentRace = true; scenario.start(); }
        catch (Throwable failure) { throw new GameTestAssertException("abandonment setup: " + failure.getMessage()); }
    }

    @GameTest(template = "service_npc_spawn_test_empty", batch = "quest_v2_selection_shortfall", timeoutTicks = QuestGameTestTimeout.BACKSTOP_TICKS)
    public static void shortfallOnFirstObjectiveDoesNotBlockSecond(GameTestHelper helper) {
        try { var scenario = new GameplayScenario(helper); scenario.selection = true; scenario.blockedFirst = "shortfall"; scenario.start(); }
        catch (Throwable failure) { throw new GameTestAssertException("selection setup: " + failure.getMessage()); }
    }

    @GameTest(template = "service_npc_spawn_test_empty", batch = "quest_v2_selection_stranded", timeoutTicks = QuestGameTestTimeout.BACKSTOP_TICKS)
    public static void strandedFirstObjectiveDoesNotBlockSecond(GameTestHelper helper) {
        try { var scenario = new GameplayScenario(helper); scenario.selection = true; scenario.blockedFirst = "stranded"; scenario.start(); }
        catch (Throwable failure) { throw new GameTestAssertException("selection setup: " + failure.getMessage()); }
    }

    @GameTest(template = "service_npc_spawn_test_empty", batch = "quest_v2_selection_authority", timeoutTicks = QuestGameTestTimeout.BACKSTOP_TICKS)
    public static void selectionIsObservedScopedExpiresAndRecomputesAfterRefresh(GameTestHelper helper) {
        try { var scenario = new GameplayScenario(helper); scenario.selection = true; scenario.selectionAuthority = true; scenario.start(); }
        catch (Throwable failure) { throw new GameTestAssertException("selection setup: " + failure.getMessage()); }
    }

    @GameTest(template = "service_npc_spawn_test_empty", batch = "quest_v2_discovery_respawn", timeoutTicks = QuestGameTestTimeout.BACKSTOP_TICKS)
    public static void actionRewardDiscoverySurvivesRealRespawnAndReplacementFetchFailure(GameTestHelper helper) {
        try { var scenario = new GameplayScenario(helper); scenario.respawnDiscovery = true; scenario.start(); }
        catch (Throwable failure) { throw new GameTestAssertException("respawn setup: " + failure.getMessage()); }
    }

    @GameTest(template = "service_npc_spawn_test_empty", batch = "quest_v2_settlement_respawn", timeoutTicks = QuestGameTestTimeout.BACKSTOP_TICKS)
    public static void observedHandinSettlementDiscoverySurvivesRealRespawn(GameTestHelper helper) {
        try { var scenario = new GameplayScenario(helper); scenario.respawnDiscovery = true; scenario.respawnSettlement = true; scenario.start(); }
        catch (Throwable failure) { throw new GameTestAssertException("respawn setup: " + failure.getMessage()); }
    }

    @GameTest(template = "service_npc_spawn_test_empty", batch = "quest_v2_stale_prepare", timeoutTicks = QuestGameTestTimeout.BACKSTOP_TICKS)
    public static void heldPrepareCannotChangeANewerRemoval(GameTestHelper helper) {
        try { var scenario = new GameplayScenario(helper); scenario.stalePrepare = true; scenario.start(); }
        catch (Throwable failure) { throw new GameTestAssertException("stale prepare setup: " + failure.getMessage()); }
    }

    @GameTest(template = "service_npc_spawn_test_empty", batch = "quest_v2_legacy_handin_compatibility", timeoutTicks = QuestGameTestTimeout.BACKSTOP_TICKS)
    public static void legacyCompatibilityRowPreventsASecondTransactionForTheSameActivation(GameTestHelper helper) {
        try { var scenario = new GameplayScenario(helper); scenario.legacyCompatibility = true; scenario.start(); }
        catch (Throwable failure) { throw new GameTestAssertException("legacy compatibility setup: " + failure.getMessage()); }
    }

    private static final class GameplayScenario {
        final GameTestHelper helper;
        final MinecraftServer server;
        ServerPlayer player;
        final ServerPlayer other;
        final QuestGiverEntity recipient;
        final LoopbackRails rails;
        final QuestV2Loader loader;
        final RecordingSink sink;
        UUID handin;
        boolean recoveryMatrix, refundAndIsolation, pauseRemoved, selection, identicalItems, abandonmentRace, selectionAuthority, respawnDiscovery, respawnSettlement, stalePrepare, legacyCompatibility;
        String blockedFirst; boolean blockedSeeded;
        final UUID secondObjective = UUID.randomUUID(), secondActivation = UUID.randomUUID();
        UUID legacyCompatibilityHandin;
        final Map<UUID, UUID> refundIds = new java.util.concurrent.ConcurrentHashMap<>();
        final Map<UUID, UUID> concurrentHandins = new java.util.concurrent.ConcurrentHashMap<>();
        boolean actionClosed;
        volatile boolean delivered, skilled, terminal;
        final UUID nodeReward = UUID.randomUUID(), questReward = UUID.randomUUID();
        final Optional<ServerCredentials> priorCredentials;
        long deliveryTime = System.currentTimeMillis();
        int recoveryCase;
        GameplayScenario(GameTestHelper helper) throws Exception {
            this.helper = helper; server = helper.getLevel().getServer();
            recipient = helper.spawn(EntityRegistry.QUEST_GIVER.get(), new BlockPos(1, 1, 1));
            recipient.setWorldNpcPublicId(UUID.fromString("b0000000-0000-4000-8000-000000000001"));
            recipient.setNoAi(true);
            player = playerBy(recipient, helper); other = playerBy(recipient, helper);
            rails = new LoopbackRails();
            sink = new RecordingSink(server, Map.of(player.getUUID(), player, other.getUUID(), other));
            var client = new QuestV2Client(rails);
            loader = QuestV2Loader.forGameTesting(Files.createTempDirectory("v2-gameplay-"), client, sink,
                    (pending, status, reason) -> {}, Set.of(player.getUUID(), other.getUUID()), QuestV2Feature.ServerState.ENABLED);
            sink.loader = loader;
            QuestV2Runtime.installForGameTesting(server, loader);
            QuestV2Runtime.setChannelSupportForGameTesting(server, player.getUUID(), true);
            QuestV2Observations.installClientForTesting(client);
            QuestItemHandinClient.installV2ClientForTesting(client);
            priorCredentials = ServerAuthRegistry.credentials(server);
            ServerAuthRegistry.installForGameTesting(server, ServerCredentials.forGameTesting(
                    rails.origin(), UUID.randomUUID(), "quest_v2_gameplay", true, Set.of(player.getUUID(), other.getUUID())));
            rails.pendingListing = this::listing;
            QuestRewardDeliveryReconciler.resetPendingFetcher();
            QuestRewardDeliveryService.installClock(() -> deliveryTime);
        }
        void start() {
            cycle(); productionLogin(player);
            await(() -> loader.journal(player.getUUID()) != null, () -> { if (legacyCompatibility) legacyCompatibility(); else if (stalePrepare) stalePrepare(); else if (respawnDiscovery) respawnDiscovery(); else if (abandonmentRace) race(); else if (selectionAuthority) selectionAuthority(); else if (selection) selectSecond(); else if (recoveryMatrix) matrix(); else if (refundAndIsolation) concurrent(); else observe(); }, 300);
        }
        void cycle() {
            rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL, 200, ignored -> gameplayJournal());
            rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS, 200, ignored -> requirementsBody());
        }
        String gameplayJournal() {
            var journal = JsonParser.parseString(onePageJournal()).getAsJsonObject();
            if (selection) {
                var groups = journal.getAsJsonArray("runs").get(0).getAsJsonObject().getAsJsonObject("current_position").getAsJsonArray("objective_groups");
                var group = fixture("client_projection.json").getAsJsonObject("cases").getAsJsonObject("format_2").getAsJsonObject("current_position").getAsJsonArray("objective_groups").get(0).getAsJsonObject().deepCopy();
                group.addProperty("composition", identicalItems ? "all" : "any");
                var objectives = new com.google.gson.JsonArray();
                for (UUID id : List.of(UUID.fromString("70000000-0000-4000-8000-000000000002"), secondObjective)) {
                    var objective = new JsonObject(); objective.addProperty("public_id", id.toString());
                    objective.addProperty("progress", 0); objective.addProperty("target", 2); objective.addProperty("complete", false);
                    objective.addProperty("label", "Test objective"); objectives.add(objective);
                }
                group.add("objectives", objectives); groups.add(group);
                if (identicalItems) {
                    var secondGroup = group.deepCopy(); secondGroup.addProperty("public_id", UUID.randomUUID().toString());
                    var secondObjectives = new com.google.gson.JsonArray(); secondObjectives.add(objectives.remove(1));
                    secondGroup.add("objectives", secondObjectives); groups.add(secondGroup);
                }
            }
            return journal.toString();
        }
        void followup() {
            rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS, 200, ignored -> requirementsBody());
            cycle();
        }
        QuestActionSubject subject(ServerPlayer actor) {
            return QuestActionSubject.builder().text("plot_key", "gametest").text("crop_id", "wheat")
                    .text("crop_cycle_uuid", UUID.randomUUID().toString()).text("planter_uuid", actor.getStringUUID()).build();
        }
        void observe() {
            check(QuestActionDispatcher.publish(other, QuestAction.CROP_HARVEST, other.serverLevel(), other.blockPosition(), subject(other)).isEmpty(),
                    "another player's absent requirements must not subscribe");
            rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_OBSERVATIONS, 500, ignored -> "{}");
            var ids = QuestActionDispatcher.publish(player, QuestAction.CROP_HARVEST, player.serverLevel(), player.blockPosition(), subject(player));
            check(ids.size() == 1, "only action subscribes; deliver and skill never observe");
            await(() -> QuestV2ObservationOutbox.find(server, ids.getFirst()).orElseThrow().attempts() == 1, () -> {
                var row = QuestV2ObservationOutbox.find(server, ids.getFirst()).orElseThrow();
                var loaded = QuestActionOutboxEntry.fromNbt(row.toNbt());
                check(java.util.Arrays.equals(QuestV2Observations.encode(row), QuestV2Observations.encode(loaded)), "outbox reload changed evidence");
                followup();
                rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_OBSERVATIONS, 200, body -> {
                    var answer = fixture("observation_receipts.json").getAsJsonObject("applied").deepCopy();
                    var request = JsonParser.parseString(new String(body, StandardCharsets.UTF_8)).getAsJsonObject();
                    answer.add("event_uuid", request.get("event_uuid")); answer.add("request_uuid", request.get("request_uuid"));
                    return answer.toString();
                });
                QuestActionDispatcher.attempt(server, loaded);
                await(() -> QuestV2ObservationOutbox.find(server, ids.getFirst()).isEmpty()
                        && rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS) >= 3
                        && !loader.activeRequirements(player.getUUID()).isEmpty(), () -> extraActions(2), 300);
            }, 300);
        }
        void extraActions(int remaining) {
            if (remaining == 0) { staleObservation(); return; }
            rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_OBSERVATIONS, 200, bytes -> {
                var request = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
                var answer = fixture("observation_receipts.json").getAsJsonObject("applied").deepCopy();
                answer.add("event_uuid", request.get("event_uuid")); answer.add("request_uuid", request.get("request_uuid"));
                answer.addProperty("run_revision", 4 - remaining); return answer.toString();
            });
            int reads = rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS);
            if (remaining == 2) rails.hold(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS);
            else followup();
            var ids = QuestActionDispatcher.publish(player, QuestAction.CROP_HARVEST, player.serverLevel(), player.blockPosition(), subject(player));
            check(ids.size() == 1, "matching action during held requirements refresh must enter the outbox");
            check(QuestV2ObservationOutbox.find(server, ids.getFirst()).isPresent(),
                    "refresh-gap observation was not durable");
            if (remaining == 1) {
                cycle();
                rails.release(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS, 200, ignored -> requirementsBody());
            }
            await(() -> QuestV2ObservationOutbox.find(server, ids.getFirst()).isEmpty()
                            && rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS) > reads,
                    () -> extraActions(remaining - 1), 300);
        }
        String requirementsBody() {
            var requirements = fixture("requirements.json").getAsJsonObject("open").deepCopy();
            if (actionClosed) {
                var action = requirements.getAsJsonArray("objectives").get(0).getAsJsonObject();
                action.add("activation_public_id", JsonNull.INSTANCE); action.addProperty("complete", true);
            }
            var deliver = requirements.getAsJsonArray("objectives").get(1).getAsJsonObject();
            if (selection) {
                var second = deliver.deepCopy();
                second.addProperty("public_id", secondObjective.toString());
                second.addProperty("activation_public_id", secondActivation.toString());
                second.addProperty("reference_key", identicalItems ? "minecraft:wheat" : "minecraft:carrot");
                requirements.getAsJsonArray("objectives").add(second);
            }
            deliver.addProperty("complete", delivered);
            if (delivered) deliver.add("activation_public_id", JsonNull.INSTANCE);
            requirements.getAsJsonArray("objectives").get(2).getAsJsonObject().addProperty("complete", skilled);
            return terminal ? fixture("requirements.json").getAsJsonObject("terminal").toString() : requirements.toString();
        }
        void staleObservation() {
            rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_OBSERVATIONS, 200, bytes -> {
                var request = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
                var answer = fixture("observation_receipts.json").getAsJsonObject("stale").deepCopy();
                answer.add("request_uuid", request.get("request_uuid")); answer.add("event_uuid", request.get("event_uuid"));
                return answer.toString();
            });
            var ids = QuestActionDispatcher.publish(player, QuestAction.CROP_HARVEST, player.serverLevel(), player.blockPosition(), subject(player));
            check(ids.size() == 1, "current open action did not subscribe");
            actionClosed = true; followup();
            await(() -> QuestV2ObservationOutbox.find(server, ids.getFirst()).isEmpty()
                    && !loader.activeRequirements(player.getUUID()).isEmpty()
                    && loader.activeRequirements(player.getUUID()).getFirst().objectives().getFirst().complete(), () -> {
                check(QuestActionDispatcher.publish(player, QuestAction.CROP_HARVEST, player.serverLevel(), player.blockPosition(), subject(player)).isEmpty(),
                        "closed activation kept observing");
                shortfall();
            }, 300);
        }
        String prepare(byte[] bytes) {
            var request = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
            var answer = fixture("handin_envelopes.json").getAsJsonObject("cases").getAsJsonObject("prepare_applied")
                    .getAsJsonObject("response").deepCopy();
            for (String field : List.of("request_uuid", "handin_uuid", "run_public_id", "objective_public_id")) answer.add(field, request.get(field));
            answer.addProperty("activation_public_id", "a0000000-0000-4000-8000-000000000011");
            answer.getAsJsonArray("required_items").get(0).getAsJsonObject().addProperty("count", 2);
            return answer.toString();
        }
        void clickRecipient(ServerPlayer actor) {
            var hand = net.minecraft.world.InteractionHand.MAIN_HAND;
            var hit = net.minecraft.world.phys.Vec3.ZERO;
            // The same NeoForge hook used by the interact-at packet, including registered subscribers.
            var result = net.neoforged.neoforge.common.CommonHooks.onInteractEntityAt(actor, recipient, hit, hand);
            check(result == net.minecraft.world.InteractionResult.SUCCESS, "specific interaction did not consume the click");
            if (result == null) result = recipient.interactAt(actor, hit, hand);
            if (!result.consumesAction()) actor.interactOn(recipient, hand);
        }
        @SuppressWarnings("unchecked")
        Map<UUID, Object> selections() throws Exception {
            var field = QuestV2Handins.class.getDeclaredField("OFFERS"); field.setAccessible(true);
            return (Map<UUID, Object>) ((Map<?, ?>) field.get(null)).getOrDefault(server, null);
        }
        void expireSelection() throws Exception {
            Object offer = selections().get(player.getUUID());
            var components = offer.getClass().getRecordComponents();
            Class<?>[] types = new Class<?>[components.length]; Object[] values = new Object[components.length];
            for (int i = 0; i < components.length; i++) {
                types[i] = components[i].getType(); var getter = components[i].getAccessor(); getter.setAccessible(true);
                values[i] = components[i].getName().equals("expires") ? 0L : getter.invoke(offer);
            }
            var constructor = offer.getClass().getDeclaredConstructor(types); constructor.setAccessible(true);
            selections().put(player.getUUID(), constructor.newInstance(values));
        }
        void selectionAuthority() throws Exception {
            legacyAction(player, QuestActionC2SPayload.Action.CHOOSE, recipient.getUUID().toString());
            check(selections() == null || !selections().containsKey(player.getUUID()), "packet created selection");
            clickRecipient(player); var offered = selections().get(player.getUUID());
            legacyAction(player, QuestActionC2SPayload.Action.CHOOSE, recipient.getUUID().toString());
            check(selections().get(player.getUUID()) == offered, "packet advanced selection");
            check(!selections().containsKey(other.getUUID()), "selection crossed player");
            var different = helper.spawn(EntityRegistry.QUEST_GIVER.get(), new BlockPos(2, 1, 1));
            different.setWorldNpcPublicId(recipient.getWorldNpcPublicId()); different.setNoAi(true);
            try {
                player.setShiftKeyDown(true);
                net.neoforged.neoforge.common.CommonHooks.onInteractEntityAt(player, different, net.minecraft.world.phys.Vec3.ZERO, net.minecraft.world.InteractionHand.MAIN_HAND);
                check(QuestV2HandinLedger.store(server).entriesFor(player.getUUID()).isEmpty(), "different entity confirmed selection");
                clickRecipient(player); expireSelection(); clickRecipient(player); player.setShiftKeyDown(false);
                check(QuestV2HandinLedger.store(server).entriesFor(player.getUUID()).isEmpty(), "expired selection confirmed");
            } finally { different.discard(); player.setShiftKeyDown(false); }
            QuestEventHandlers.onQuestV2Logout(new PlayerEvent.PlayerLoggedOutEvent(player));
            check(!selections().containsKey(player.getUUID()), "logout retained selection");
            cycle(); productionLogin(player);
            await(() -> !loader.activeRequirements(player.getUUID()).isEmpty(), () -> {
                clickRecipient(player);
                cycle(); productionLogin(player);
                check(!selections().containsKey(player.getUUID()), "login retained selection");
                await(() -> !loader.activeRequirements(player.getUUID()).isEmpty(), () -> {
                    clickRecipient(player); clickRecipient(player);
                    delivered = true; cycle(); loader.refresh(server, player.getUUID());
                    await(() -> loader.activeRequirements(player.getUUID()).getFirst().objectives().get(1).complete(), () -> {
                        check(!selections().containsKey(player.getUUID()), "requirements refresh retained stale selection");
                        player.setShiftKeyDown(true); clickRecipient(player); player.setShiftKeyDown(false);
                        check(QuestV2HandinLedger.store(server).entriesFor(player.getUUID()).isEmpty(), "changed eligible set used old selection");
                        check(rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_HANDINS) == 0, "selection authority test prepared items");
                        cleanup(); helper.succeed();
                    }, 300);
                }, 300);
            }, 300);
        }
        List<String> readChat(ServerPlayer actor) {
            var channel = (io.netty.channel.embedded.EmbeddedChannel) actor.connection.getConnection().channel();
            channel.flushOutbound(); List<String> lines = new ArrayList<>(); Object packet;
            while ((packet = channel.outboundMessages().poll()) != null) collectChat(packet, lines);
            return lines;
        }
        void collectChat(Object packet, List<String> lines) {
            if (packet instanceof net.minecraft.network.protocol.game.ClientboundBundlePacket bundle)
                for (var nested : bundle.subPackets()) collectChat(nested, lines);
            else if (packet instanceof net.minecraft.network.protocol.game.ClientboundSystemChatPacket chat) lines.add(chat.content().getString());
        }

        void stalePrepare() {
            player.getInventory().add(new ItemStack(Items.WHEAT, 4));
            rails.hold(RailsApiUrlResolver.Endpoint.QUEST_V2_HANDINS);
            clickRecipient(player); clickRecipient(player);
            await(() -> rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_HANDINS) == 1, () -> {
                var row = QuestV2HandinLedger.store(server).entriesFor(player.getUUID()).getFirst(); handin = row.handinUuid();
                var newer = QuestV2HandinLedger.transition(server, handin, r -> r.withRemovalIntent(r.v2().required(), 2).withRemovedLocally(3)).orElseThrow();
                player.getInventory().removeItem(0, 2);
                PlayerDataStore.markHandinRemoved(player, new PlayerDataStore.HandinRemovalMarker(handin, row.requestUuid(), 3, newer.proof()));
                rails.release(RailsApiUrlResolver.Endpoint.QUEST_V2_HANDINS, 200, this::prepare);
                await(() -> {
                    if (!QuestItemHandinReconciler.reserve(server, handin)) return false;
                    QuestItemHandinReconciler.release(server, handin); return true;
                }, () -> {
                    check(QuestV2HandinLedger.find(server, handin).orElseThrow().equals(newer), "stale prepare changed row");
                    check(PlayerDataStore.handinRemovalRecorded(player, handin), "stale prepare lost marker");
                    check(player.getInventory().countItem(Items.WHEAT) == 2 && rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_HANDIN_RESULT) == 0, "stale prepare removed/sent again");
                    cleanup(); helper.succeed();
                }, 300);
            }, 300);
        }

        void legacyCompatibility() {
            var run = loader.activeRequirements(player.getUUID()).getFirst();
            var objective = run.objectives().stream().filter(row -> row.objectiveType().equals("deliver"))
                    .findFirst().orElseThrow();
            var binding = new QuestHandinLedgerEntry.V2Binding(run.runPublicId(), objective.publicId(),
                    objective.activationPublicId(), recipient.getWorldNpcPublicId(),
                    List.of(QuestHandinRemoval.literal(0, objective.referenceKey(), objective.quantity())));
            var compatibilityRow = QuestHandinLedgerEntry.preparedV2(
                    player.getUUID(), binding, System.currentTimeMillis());
            legacyCompatibilityHandin = compatibilityRow.handinUuid();
            check(QuestHandinLedger.record(server, compatibilityRow)
                            == QuestHandinLedgerStore.RecordOutcome.CREATED,
                    "legacy compatibility row was not created");
            rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_HANDINS, 200, bytes -> {
                var request = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
                check(request.get("handin_uuid").getAsString().equals(legacyCompatibilityHandin.toString()),
                        "interaction prepared a second hand-in UUID");
                return prepare(bytes);
            });
            clickRecipient(player); clickRecipient(player);
            await(() -> QuestHandinLedger.find(server, legacyCompatibilityHandin).orElseThrow()
                    .lastError().equals("items_missing"), () -> {
                check(QuestV2HandinLedger.store(server).entriesFor(player.getUUID()).isEmpty(),
                        "compatibility interaction created a V2 ledger row");
                check(QuestHandinLedger.store(server).entriesFor(player.getUUID()).stream()
                                .filter(row -> row.v2() != null
                                        && row.v2().activation().equals(binding.activation())).count() == 1,
                        "compatibility interaction duplicated the activation");
                check(rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_HANDINS) == 1,
                        "compatibility interaction prepared more than once");
                cleanup(); helper.succeed();
            }, 300);
        }

        void respawnDiscovery() {
            QuestRewardDeliveryReconciler.clear(server);
            var held = new CompletableFuture<QuestRewardDeliveryClient.PendingResult>();
            var calls = new java.util.concurrent.atomic.AtomicInteger();
            var reward = new QuestRewardDelivery(nodeReward, 0, "", "v2:" + RUN + ":50000000-0000-4000-8000-000000000002:node_reward",
                    List.of(new QuestRewardDeliveryItem("minecraft:emerald", 1, false)), "pending", "2026-10-18T00:00:00Z");
            QuestRewardDeliveryReconciler.installPendingFetcher((minecraft, owner) -> {
                int n = calls.incrementAndGet();
                return n == 1 ? held : CompletableFuture.completedFuture(n == 2 ? new QuestRewardDeliveryClient.Failure("replacement_failed")
                        : new QuestRewardDeliveryClient.PendingFetched(new QuestRewardDeliveryParser.PendingListing(owner, List.of(reward))));
            });
            // Keep the requirements follow-up outstanding: no later journal discovery may mask
            // loss of the reward's original discovery across respawn.
            rails.hold(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS);
            if (respawnSettlement) {
                player.getInventory().add(new ItemStack(Items.WHEAT, 2));
                rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_HANDINS, 200, this::prepare);
                answerConsumed(); clickRecipient(player); clickRecipient(player);
            } else {
                rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_OBSERVATIONS, 200, bytes -> {
                    var request = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
                    var answer = fixture("observation_receipts.json").getAsJsonObject("applied").deepCopy();
                    answer.add("event_uuid", request.get("event_uuid")); answer.add("request_uuid", request.get("request_uuid")); return answer.toString();
                });
                followup();
                check(QuestActionDispatcher.publish(player, QuestAction.CROP_HARVEST, player.serverLevel(), player.blockPosition(), subject(player)).size() == 1, "action did not dispatch");
            }
            await(() -> calls.get() == 1, () -> {
                var original = player; UUID epoch = loader.loginEpoch(player.getUUID());
                player = server.getPlayerList().respawn(player, true, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
                player.connection.player = player;
                player.teleportTo(recipient.getX() + 1, recipient.getY(), recipient.getZ());
                check(player != original && epoch.equals(loader.loginEpoch(player.getUUID())), "respawn changed login epoch");
                held.complete(new QuestRewardDeliveryClient.PendingFetched(new QuestRewardDeliveryParser.PendingListing(player.getUUID(), List.of(reward))));
                await(() -> calls.get() == 2, () -> {
                    check(!PlayerDataStore.hasDeliveryProof(player, nodeReward) && !PlayerDataStore.hasDeliveryProof(original, nodeReward), "old response applied reward");
                    long savedTime = deliveryTime;
                    for (int i = 0; i < 5; i++) QuestRewardDeliveryReconciler.tick(server);
                    check(calls.get() == 2 && deliveryTime == savedTime, "replacement failure busy-looped");
                    await(() -> PlayerDataStore.hasDeliveryProof(player, nodeReward) && (!respawnSettlement
                            || QuestV2HandinLedger.store(server).entriesFor(player.getUUID()).stream().anyMatch(r -> r.localState() == QuestHandinLocalState.CONSUMED)), () -> {
                        check(player.getInventory().countItem(Items.EMERALD) == 1, "replacement reward count");
                        check(original.getInventory().countItem(Items.EMERALD) == 0, "stale player mutated");
                        if (respawnSettlement) check(rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_HANDIN_RESULT) == 1, "respawn repeated removal/result");
                        deliveryTime += 30_000;
                        var replay = QuestRewardDeliveryReconciler.discoverPending(player);
                        await(replay::isDone, () -> {
                            check(player.getInventory().countItem(Items.EMERALD) == 1, "respawn reward replay duplicated");
                            cleanup(); helper.succeed();
                        }, 300);
                    }, 400);
                }, 300);
            }, 300);
        }

        void race() {
            rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_HANDINS, 200, this::prepare);
            clickRecipient(player); clickRecipient(player);
            await(() -> QuestV2HandinLedger.store(server).entriesFor(player.getUUID()).stream().anyMatch(r -> r.lastError().equals("items_missing")), () -> {
                handin = QuestV2HandinLedger.store(server).entriesFor(player.getUUID()).getFirst().handinUuid();
                var held = new CompletableFuture<QuestRewardDeliveryClient.PendingResult>();
                var listingCalls = new java.util.concurrent.atomic.AtomicInteger();
                QuestRewardDeliveryReconciler.clear(server);
                QuestRewardDeliveryReconciler.installPendingFetcher((minecraft, owner) -> listingCalls.incrementAndGet() == 1 ? held
                        : CompletableFuture.completedFuture(new QuestRewardDeliveryClient.PendingFetched(new QuestRewardDeliveryParser.PendingListing(owner, List.of()))));
                followup();
                rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_HANDIN_RECONCILE, 200, bytes -> inquiry(bytes, "unknown"));
                QuestV2Handins.logout(player); QuestV2Handins.recover(player);
                await(() -> listingCalls.get() > 0, () -> {
                    player.getInventory().add(new ItemStack(Items.WHEAT, 4));
                    rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_HANDINS, 200, this::prepare);
                    QuestV2Handins.pauseAfterRemovalForTesting(true);
                    clickRecipient(player); clickRecipient(player);
                    await(() -> QuestV2HandinLedger.find(server, handin).orElseThrow().localState() == QuestHandinLocalState.REMOVED_LOCAL, () -> {
                        held.complete(new QuestRewardDeliveryClient.PendingFetched(new QuestRewardDeliveryParser.PendingListing(player.getUUID(), List.of())));
                        await(() -> listingCalls.get() > 1, () -> {
                            check(QuestV2HandinLedger.find(server, handin).orElseThrow().localState() == QuestHandinLocalState.REMOVED_LOCAL, "stale abandonment overwrote newer removal");
                            QuestItemHandinReconciler.onJournalRefreshed(player);
                            check(PlayerDataStore.handinRemovalRecorded(player, handin), "sweep erased newer proof");
                            var savedResult = QuestV2HandinProtocol.result(QuestV2HandinLedger.find(server, handin).orElseThrow());
                            QuestV2HandinLedger.forceSynchronousFlush(server);
                            var ledgerFile = server.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT).resolve("data").resolve(QuestHandinLedgerStore.V2_DATA_NAME + ".dat");
                            var ledgerTag = net.minecraft.nbt.NbtIo.readCompressed(ledgerFile, net.minecraft.nbt.NbtAccounter.unlimitedHeap()).getCompound("data");
                            var restoredLedger = QuestHandinLedgerStore.load(ledgerTag, server.registryAccess());
                            var playerFile = server.getWorldPath(net.minecraft.world.level.storage.LevelResource.PLAYER_DATA_DIR).resolve(player.getUUID() + ".dat");
                            var playerTag = net.minecraft.nbt.NbtIo.readCompressed(playerFile, net.minecraft.nbt.NbtAccounter.unlimitedHeap());
                            QuestV2Handins.logout(player);
                            player = server.getPlayerList().respawn(player, true, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
                            player.connection.player = player; player.load(playerTag);
                            player.teleportTo(recipient.getX() + 1, recipient.getY(), recipient.getZ());
                            server.overworld().getDataStorage().set(QuestHandinLedgerStore.V2_DATA_NAME, restoredLedger);
                            check(PlayerDataStore.handinRemovalRecorded(player, handin), "disk reload lost removal proof");
                            check(java.util.Arrays.equals(savedResult, QuestV2HandinProtocol.result(QuestV2HandinLedger.find(server, handin).orElseThrow())), "disk reload changed result bytes");
                            QuestV2Handins.pauseAfterRemovalForTesting(false);
                            rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_HANDIN_RECONCILE, 200, bytes -> inquiry(bytes, "pending"));
                            answerConsumed();
                            QuestV2Handins.logout(player); QuestV2Handins.recover(player);
                            await(() -> QuestV2HandinLedger.find(server, handin).orElseThrow().localState() == QuestHandinLocalState.CONSUMED, () -> {
                                check(player.getInventory().countItem(Items.WHEAT) == 2, "second removal occurred");
                                check(rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_HANDIN_RESULT) == 1, "result not consumed once");
                                check(java.util.Arrays.equals(savedResult, rails.bodies(RailsApiUrlResolver.Endpoint.QUEST_V2_HANDIN_RESULT).getFirst()), "restart resend changed bytes");
                                cleanup(); helper.succeed();
                            }, 300);
                        }, 300);
                    }, 300);
                }, 300);
            }, 300);
        }
        void answerConsumed() {
            rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_HANDIN_RESULT, 200, bytes -> {
                var request = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
                var row = QuestV2HandinLedger.find(server, UUID.fromString(request.get("handin_uuid").getAsString())).orElseThrow();
                var answer = fixture("handin_envelopes.json").getAsJsonObject("cases").getAsJsonObject("result_consumed").getAsJsonObject("response").deepCopy();
                answer.addProperty("handin_uuid", row.handinUuid().toString()); answer.addProperty("request_uuid", row.requestUuid().toString());
                answer.addProperty("run_public_id", row.v2().run().toString()); answer.addProperty("objective_public_id", row.v2().objective().toString());
                return answer.toString();
            });
            rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_HANDIN_RECONCILE, 200, bytes -> inquiry(bytes, "consumed"));
            followup();
        }

        void selectSecond() {
            if (blockedFirst != null && !blockedSeeded) {
                blockedSeeded = true;
                if (blockedFirst.equals("shortfall")) {
                    rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_HANDINS, 200, this::prepare);
                    clickRecipient(player); player.setShiftKeyDown(true); clickRecipient(player); player.setShiftKeyDown(false);
                    await(() -> QuestV2HandinLedger.store(server).entriesFor(player.getUUID()).stream().anyMatch(r -> r.lastError().equals("items_missing")), this::selectSecond, 300);
                    return;
                }
                var first = loader.activeRequirements(player.getUUID()).getFirst().objectives().get(1);
                var binding = new QuestHandinLedgerEntry.V2Binding(RUN, first.publicId(), first.activationPublicId(), recipient.getWorldNpcPublicId(),
                        List.of(QuestHandinRemoval.literal(0, first.referenceKey(), first.quantity())));
                var stranded = QuestHandinLedgerEntry.preparedV2(player.getUUID(), binding, 1).withRemovalIntent(binding.required(), 2).withStranded("conflict", 3);
                QuestV2HandinLedger.record(server, stranded);
                PlayerDataStore.markHandinRemoved(player, new PlayerDataStore.HandinRemovalMarker(stranded.handinUuid(), stranded.requestUuid(), 2, stranded.proof()));
            }
            int priorRows = QuestV2HandinLedger.store(server).entriesFor(player.getUUID()).size();
            readChat(player);
            var item = identicalItems ? Items.WHEAT : Items.CARROT;
            player.getInventory().add(new ItemStack(item, 2));
            int prepares = rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_HANDINS);
            clickRecipient(player); clickRecipient(player);
            check(QuestV2HandinLedger.store(server).entriesFor(player.getUUID()).size() == priorRows, "cycling created a ledger row");
            var labels = readChat(player).stream().filter(line -> line.startsWith("Hand-in ")).toList();
            check(labels.equals(List.of("Hand-in 1 of 2. Interact to select the next; sneak and interact to confirm.",
                    "Hand-in 2 of 2. Interact to select the next; sneak and interact to confirm.")), "selection text leaked fields or did not describe confirmation: " + labels);
            check(player.getInventory().countItem(item) == 2, "viewing removed items");
            check(rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_HANDINS) == prepares, "viewing called Rails");
            legacyAction(player, QuestActionC2SPayload.Action.CHOOSE, recipient.getUUID().toString());
            check(QuestV2HandinLedger.store(server).entriesFor(player.getUUID()).size() == priorRows, "packet confirmed selection");
            rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_HANDINS, 200, bytes -> {
                var request = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
                check(request.get("objective_public_id").getAsString().equals(secondObjective.toString()), "prepared first objective instead of selected second");
                var answer = JsonParser.parseString(prepare(bytes)).getAsJsonObject();
                answer.addProperty("activation_public_id", secondActivation.toString());
                answer.getAsJsonArray("required_items").get(0).getAsJsonObject().addProperty("id", identicalItems ? "minecraft:wheat" : "minecraft:carrot");
                return answer.toString();
            });
            rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_HANDIN_RESULT, 200, bytes -> {
                var request = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
                var row = QuestV2HandinLedger.find(server, UUID.fromString(request.get("handin_uuid").getAsString())).orElseThrow();
                var answer = fixture("handin_envelopes.json").getAsJsonObject("cases").getAsJsonObject("result_consumed").getAsJsonObject("response").deepCopy();
                answer.addProperty("handin_uuid", row.handinUuid().toString()); answer.addProperty("request_uuid", row.requestUuid().toString());
                answer.addProperty("run_public_id", row.v2().run().toString()); answer.addProperty("objective_public_id", row.v2().objective().toString());
                return answer.toString();
            });
            // A periodic sweep can inquire about the first hand-in before the selected one.
            // Only the selected activation has a consumed receipt.
            rails.answerRepeatedly(RailsApiUrlResolver.Endpoint.QUEST_V2_HANDIN_RECONCILE, 200, body -> {
                var request = JsonParser.parseString(new String(body, StandardCharsets.UTF_8)).getAsJsonObject();
                UUID target = UUID.fromString(request.getAsJsonArray("handin_uuids").get(0).getAsString());
                var row = QuestV2HandinLedger.find(server, target).orElseThrow();
                if (row.v2().activation().equals(secondActivation)) return inquiry(body, "consumed");
                check(blockedFirst != null, "unexpected inquiry for an unselected objective");
                return inquiry(body, blockedFirst.equals("stranded") ? "unknown" : "pending");
            });
            followup();
            player.setShiftKeyDown(true); clickRecipient(player); player.setShiftKeyDown(false);
            await(() -> QuestV2HandinLedger.store(server).entriesFor(player.getUUID()).stream().anyMatch(r -> r.localState() == QuestHandinLocalState.CONSUMED), () -> {
                var rows = QuestV2HandinLedger.store(server).entriesFor(player.getUUID());
                check(rows.size() == priorRows + 1 && rows.stream().filter(r -> r.localState() == QuestHandinLocalState.CONSUMED).allMatch(r -> r.v2().activation().equals(secondActivation)), "unselected objective touched");
                if (blockedFirst != null) check(rows.stream().anyMatch(r -> r.localState() == (blockedFirst.equals("shortfall") ? QuestHandinLocalState.PREPARED : QuestHandinLocalState.STRANDED)), "first objective changed");
                check(player.getInventory().countItem(item) == 0, "selected items not removed exactly once");
                check(rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_HANDINS) == prepares + 1, "unexpected prepare");
                cleanup(); helper.succeed();
            }, 300);
        }

        void shortfall() {
            var bodies = rails.bodies(RailsApiUrlResolver.Endpoint.QUEST_V2_OBSERVATIONS);
            check(bodies.size() == 5 && java.util.Arrays.equals(bodies.get(0), bodies.get(1)), "observation retry changed bytes");
            legacyAction(player, QuestActionC2SPayload.Action.CHOOSE, recipient.getUUID().toString());
            check(QuestV2HandinLedger.store(server).entriesFor(player.getUUID()).isEmpty(), "forged packet created hand-in");
            rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_HANDINS, 200, this::prepare);
            clickRecipient(player);
            net.neoforged.neoforge.common.CommonHooks.onInteractEntity(player, recipient, net.minecraft.world.InteractionHand.MAIN_HAND);
            check(QuestV2HandinLedger.store(server).entriesFor(player.getUUID()).isEmpty(), "offer removed before confirmation");
            clickRecipient(player);
            await(() -> rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_HANDINS) == 1
                    && QuestV2HandinLedger.store(server).entriesFor(player.getUUID()).stream().anyMatch(r -> r.lastError().equals("items_missing")), () -> {
                var row = QuestV2HandinLedger.store(server).entriesFor(player.getUUID()).getFirst(); handin = row.handinUuid();
                check(row.localState() == QuestHandinLocalState.PREPARED, "shortfall did not remain prepared");
                check(rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_HANDIN_RESULT) == 0, "shortfall sent result");
                check(!PlayerDataStore.handinRemovalRecorded(player, handin), "shortfall wrote removal proof");
                removeAndLoseAnswer();
            }, 300);
        }
        void removeAndLoseAnswer() {
            player.getInventory().add(new ItemStack(Items.WHEAT, 2));
            rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_HANDINS, 200, this::prepare);
            if (pauseRemoved) QuestV2Handins.pauseAfterRemovalForTesting(true);
            else rails.hold(RailsApiUrlResolver.Endpoint.QUEST_V2_HANDIN_RESULT);
            clickRecipient(player); clickRecipient(player);
            await(() -> pauseRemoved ? QuestV2HandinLedger.find(server, handin).orElseThrow().localState() == QuestHandinLocalState.REMOVED_LOCAL
                    : rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_HANDIN_RESULT) == 1, () -> {
                check(QuestV2HandinLedger.store(server).entriesFor(player.getUUID()).size() == 1, "shortfall minted a second UUID");
                check(player.getInventory().countItem(Items.WHEAT) == 0, "removal not applied");
                check(PlayerDataStore.handinRemoval(player, handin).isPresent(), "result preceded removal proof");
                check(QuestV2HandinLedger.find(server, handin).orElseThrow().localState() ==
                        (pauseRemoved ? QuestHandinLocalState.REMOVED_LOCAL : QuestHandinLocalState.CONFIRMING),
                        "result preceded durable removal/confirming state");
                if (pauseRemoved) {
                    check(rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_HANDIN_RESULT) == 0, "result escaped removal boundary");
                    QuestV2Handins.pauseAfterRemovalForTesting(false); recover(); return;
                }
                check(QuestV2HandinLedger.store(server).entriesFor(other.getUUID()).isEmpty(), "hand-in leaked to another player");
                rails.release(RailsApiUrlResolver.Endpoint.QUEST_V2_HANDIN_RESULT, 500, ignored -> "{}");
                await(() -> QuestV2HandinLedger.find(server, handin).orElseThrow().lastError().equals("result_uncertain"), this::recover, 300);
            }, 300);
        }
        String inquiry(byte[] bytes, String outcome) {
            var request = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
            UUID target = UUID.fromString(request.getAsJsonArray("handin_uuids").get(0).getAsString());
            var answer = fixture("handin_envelopes.json").getAsJsonObject("cases").getAsJsonObject("reconcile")
                    .getAsJsonObject("response").deepCopy();
            var rows = new com.google.gson.JsonArray();
            for (var value : answer.getAsJsonArray("handins")) {
                var row = value.getAsJsonObject();
                if (row.get("outcome").getAsString().equals(outcome)) {
                    row.addProperty("handin_uuid", target.toString());
                    if (row.has("required_items")) row.add("required_items", QuestV2HandinProtocol.items(
                            QuestV2HandinLedger.find(server, target).orElseThrow().v2().required(), false));
                    if (row.has("removed_items")) row.add("removed_items", QuestV2HandinProtocol.items(
                            QuestV2HandinLedger.find(server, target).orElseThrow().proof(), true));
                    rows.add(row);
                }
            }
            answer.add("handins", rows); answer.add("request_uuid", request.get("request_uuid")); return answer.toString();
        }
        void recover() {
            rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_HANDIN_RECONCILE, 200, body -> inquiry(body, "pending"));
            rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_HANDIN_RESULT, 200, bytes -> {
                var row = QuestV2HandinLedger.find(server, handin).orElseThrow();
                var answer = fixture("handin_envelopes.json").getAsJsonObject("cases").getAsJsonObject(pauseRemoved ? "result_consumed" : "result_consumed_replayed")
                        .getAsJsonObject("response").deepCopy();
                answer.addProperty("request_uuid", row.requestUuid().toString()); answer.addProperty("handin_uuid", handin.toString());
                if (answer.has("original_request_uuid")) answer.addProperty("original_request_uuid", row.requestUuid().toString());
                answer.addProperty("run_public_id", row.v2().run().toString()); answer.addProperty("objective_public_id", row.v2().objective().toString());
                return answer.toString();
            });
            rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_HANDIN_RECONCILE, 200, body -> inquiry(body, "consumed"));
            followup();
            QuestV2Handins.logout(player); QuestV2Handins.recover(player);
            await(() -> QuestV2HandinLedger.find(server, handin).orElseThrow().localState() == QuestHandinLocalState.CONSUMED, () -> {
                var bodies = rails.bodies(RailsApiUrlResolver.Endpoint.QUEST_V2_HANDIN_RESULT);
                check(bodies.size() == (pauseRemoved ? 1 : 2), "unexpected result writes");
                check(java.util.Arrays.equals(bodies.getLast(), QuestV2HandinProtocol.result(QuestV2HandinLedger.find(server, handin).orElseThrow())),
                        "saved hand-in resend changed bytes");
                if (!pauseRemoved) check(java.util.Arrays.equals(bodies.get(0), bodies.get(1)), "answer-loss resend changed bytes");
                check(player.getInventory().countItem(Items.WHEAT) == 0, "recovery duplicated items");
                delivered = true;
                skillAndChoice();
            }, 300);
        }
        // D-0110 listing rows: there is deliberately no invented inner effect envelope.
        String listing(UUID owner) {
            JsonObject listing = new JsonObject(); listing.addProperty("protocol_version", 1);
            listing.addProperty("player_uuid", owner.toString());
            var rows = new com.google.gson.JsonArray();
            if (owner.equals(player.getUUID()) && !recoveryMatrix) {
                if (actionClosed) rows.add(deliveryRow(nodeReward, "node_reward", "minecraft:emerald", 2));
                if (terminal) rows.add(deliveryRow(questReward, "quest_reward", "minecraft:diamond", 1));
            }
            UUID refund = refundIds.get(owner);
            if (refund != null) rows.add(deliveryRow(refund, "handin_refund:" + concurrentHandins.get(owner), "minecraft:wheat", 2));
            listing.add("deliveries", rows); return listing.toString();
        }
        JsonObject deliveryRow(UUID id, String effect, String item, int count) {
            JsonObject row = new JsonObject(); row.addProperty("delivery_uuid", id.toString());
            row.add("quest_id", JsonNull.INSTANCE); row.add("quest_state_id", JsonNull.INSTANCE);
            row.addProperty("transition_key", "v2:" + RUN + ":50000000-0000-4000-8000-000000000002:" + effect);
            row.addProperty("created_at", "2026-10-18T00:00:00Z");
            var items = new com.google.gson.JsonArray(); var stack = new JsonObject();
            stack.addProperty("id", item); stack.addProperty("count", count); stack.addProperty("temporary", false);
            items.add(stack); row.add("items", items); return row;
        }
        void skillAndChoice() {
            rails.answer(RailsApiUrlResolver.Endpoint.SKILL_GAIN, 200, bytes -> {
                var request = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
                check(request.get("uuid").getAsString().equals(player.getStringUUID()), "skill player binding");
                check(request.get("skill_name").getAsString().equals("farming") && request.get("value").getAsFloat() >= 5,
                        "skill endpoint did not receive the gain");
                skilled = true; return "{}";
            });
            check(SkillManager.awardSkillGain(player, "farming", 5) > 0, "skill gain missing");
            await(() -> skilled, () -> {
                cycle(); loader.refresh(server, player.getUUID());
                await(() -> loader.activeRequirements(player.getUUID()).getFirst().objectives().stream().allMatch(r -> r.complete()), () -> {
                    check(rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_OBSERVATIONS) == 5, "skill gain created observation");
                    rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS, 200, bytes -> {
                        terminal = true;
                        return correlatedSuccess(commandReplay().getAsJsonObject("replay_response"), bytes);
                    });
                    rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS, 200, ignored -> requirementsBody());
                    rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL, 200, ignored -> emptyJournal());
                    NetworkHandler.handleQuestV2Choose(player, new ServerboundQuestV2ChoosePayload(RUN, CHOICE));
                    await(() -> terminal && sink.notices.size() == 1 && PlayerDataStore.hasDeliveryProof(player, questReward), this::rewardReplay, 400);
                }, 300);
            }, 300);
        }
        void rewardReplay() {
            check(PlayerDataStore.hasDeliveryProof(player, nodeReward), "node reward lacks permanent proof");
            check(QuestV2JournalPresentation.lines().contains("Outcome: success"), "terminal notice did not reach client");
            check(player.getInventory().countItem(Items.EMERALD) == 2 && player.getInventory().countItem(Items.DIAMOND) == 1,
                    "node/quest reward amounts");
            // Simulate local ledger loss: permanent player proof must still suppress a listing replay.
            QuestRewardDeliveryLedger.store(server).removeForTesting(nodeReward);
            QuestRewardDeliveryLedger.store(server).removeForTesting(questReward);
            check(PlayerDataStore.deliveryProofIsOnDisk(player, nodeReward) && PlayerDataStore.deliveryProofIsOnDisk(player, questReward),
                    "reward proof was not persisted with inventory");
            PlayerDataStore.removeAppliedDeliveryMarker(player, nodeReward);
            PlayerDataStore.removeAppliedDeliveryMarker(player, questReward);
            QuestRewardDeliveryReconciler.clearPendingFetchIntervalForTesting(server, player.getUUID());
            var replay = QuestRewardDeliveryReconciler.discoverPending(player);
            await(replay::isDone, () -> {
                check(player.getInventory().countItem(Items.EMERALD) == 2 && player.getInventory().countItem(Items.DIAMOND) == 1,
                        "replayed v2 listing duplicated rewards after ledger loss");
                check(other.getInventory().countItem(Items.EMERALD) == 0 && other.getInventory().countItem(Items.DIAMOND) == 0,
                        "rewards leaked across players");
                cleanup(); helper.succeed();
            }, 300);
        }
        void concurrent() {
            QuestV2Runtime.setChannelSupportForGameTesting(server, other.getUUID(), true);
            cycle(); productionLogin(other);
            await(() -> loader.journal(other.getUUID()) != null, () -> {
                for (ServerPlayer actor : List.of(player, other)) {
                    actor.getInventory().add(new ItemStack(Items.WHEAT, 2));
                    rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_HANDINS, 200, this::prepare);
                    rails.hold(RailsApiUrlResolver.Endpoint.QUEST_V2_HANDIN_RESULT);
                    clickRecipient(actor); clickRecipient(actor);
                }
                await(() -> rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_HANDIN_RESULT) == 2, () -> {
                    for (ServerPlayer actor : List.of(player, other)) {
                        var row = QuestV2HandinLedger.store(server).entriesFor(actor.getUUID()).getFirst();
                        concurrentHandins.put(actor.getUUID(), row.handinUuid());
                        check(PlayerDataStore.handinRemoval(actor, row.handinUuid()).isPresent(), "concurrent removal missing proof");
                        check(actor.getInventory().countItem(Items.WHEAT) == 0, "concurrent hand-in not removed");
                        for (int slot = 0; slot < actor.getInventory().items.size(); slot++)
                            actor.getInventory().items.set(slot, new ItemStack(Items.COBBLESTONE, 64));
                    }
                    check(!concurrentHandins.get(player.getUUID()).equals(concurrentHandins.get(other.getUUID())), "players shared handin identity");
                    rails.release(RailsApiUrlResolver.Endpoint.QUEST_V2_HANDIN_RESULT, 500, ignored -> "{}");
                    rails.release(RailsApiUrlResolver.Endpoint.QUEST_V2_HANDIN_RESULT, 500, ignored -> "{}");
                    await(() -> List.of(player, other).stream().allMatch(actor -> QuestV2HandinLedger.find(server,
                            concurrentHandins.get(actor.getUUID())).orElseThrow().lastError().equals("result_uncertain")), this::cancelBoth, 300);
                }, 300);
            }, 300);
        }
        void cancelBoth() {
            for (int i = 0; i < 2; i++) {
                rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_HANDIN_RECONCILE, 200, body -> inquiry(body, "cancelled"));
                rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_HANDIN_RESULT, 200, bytes -> {
                    var request = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
                    UUID id = UUID.fromString(request.get("handin_uuid").getAsString());
                    var row = QuestV2HandinLedger.find(server, id).orElseThrow();
                    check(request.get("player_uuid").getAsString().equals(row.playerUuid().toString()), "hand-in owner crossed");
                    var answer = fixture("handin_envelopes.json").getAsJsonObject("cases")
                            .getAsJsonObject("result_cancelled_refunded").getAsJsonObject("response").deepCopy();
                    UUID refund = refundIds.computeIfAbsent(row.playerUuid(), ignored -> UUID.randomUUID());
                    answer.addProperty("refund_delivery_uuid", refund.toString());
                    answer.addProperty("handin_uuid", id.toString()); answer.addProperty("request_uuid", row.requestUuid().toString());
                    answer.addProperty("run_public_id", row.v2().run().toString()); answer.addProperty("objective_public_id", row.v2().objective().toString());
                    return answer.toString();
                });
                followup();
            }
            for (int i = 0; i < 2; i++) rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_HANDIN_RECONCILE, 200, body -> inquiry(body, "cancelled_refunded"));
            for (ServerPlayer actor : List.of(player, other)) { QuestV2Handins.logout(actor); QuestV2Handins.recover(actor); }
            await(() -> List.of(player, other).stream().allMatch(actor -> QuestV2HandinLedger.find(server,
                    concurrentHandins.get(actor.getUUID())).orElseThrow().localState() == QuestHandinLocalState.REFUNDED), () -> {
                var requests = rails.bodies(RailsApiUrlResolver.Endpoint.QUEST_V2_HANDIN_RESULT);
                for (ServerPlayer actor : List.of(player, other)) {
                    UUID id = concurrentHandins.get(actor.getUUID());
                    var own = requests.stream().filter(bytes -> new String(bytes, StandardCharsets.UTF_8).contains(id.toString())).toList();
                    check(own.size() == 2 && java.util.Arrays.equals(own.get(0), own.get(1)), "concurrent refund retry changed saved evidence");
                    check(actor.getInventory().countItem(Items.WHEAT) == 0, "full pack dropped or inserted refund");
                    check(QuestRewardDeliveryLedger.find(server, refundIds.get(actor.getUUID())).orElseThrow().localState()
                            == QuestRewardDeliveryLocalState.QUEUED, "full pack refund not queued");
                }
                player.getInventory().items.set(0, ItemStack.EMPTY);
                QuestRewardDeliveryReconciler.reconcileNow(player);
                await(() -> player.getInventory().countItem(Items.WHEAT) == 2, () -> {
                    check(other.getInventory().countItem(Items.WHEAT) == 0, "first player's retry affected second inventory");
                    other.getInventory().items.set(0, ItemStack.EMPTY); QuestRewardDeliveryReconciler.reconcileNow(other);
                    await(() -> other.getInventory().countItem(Items.WHEAT) == 2, this::replayRefunds, 300);
                }, 300);
            }, 500);
        }
        void replayRefunds() {
            List<CompletableFuture<Boolean>> fetched = new ArrayList<>();
            for (ServerPlayer actor : List.of(player, other)) {
                UUID refund = refundIds.get(actor.getUUID());
                check(PlayerDataStore.hasDeliveryProof(actor, refund), "refund lacks proof");
                QuestRewardDeliveryLedger.store(server).removeForTesting(refund);
                PlayerDataStore.removeAppliedDeliveryMarker(actor, refund);
                check(PlayerDataStore.deliveryProofIsOnDisk(actor, refund), "refund proof not durable");
                QuestRewardDeliveryReconciler.clearPendingFetchIntervalForTesting(server, actor.getUUID());
                fetched.add(QuestRewardDeliveryReconciler.discoverPending(actor));
            }
            await(() -> fetched.stream().allMatch(CompletableFuture::isDone), () -> {
                for (ServerPlayer actor : List.of(player, other)) check(actor.getInventory().countItem(Items.WHEAT) == 2, "refund replay duplicated inventory");
                cleanup(); helper.succeed();
            }, 300);
        }
        void matrix() {
            if (recoveryCase == 17) { cleanup(); helper.succeed(); return; }
            final int caseIndex = recoveryCase;
            String outcome = recoveryCase < 10 ? List.of("consumed", "cancelled_refunded", "cancelled", "pending", "unknown").get(recoveryCase / 2)
                    : recoveryCase == 10 ? "unknown" : recoveryCase >= 15 ? "consumed" : "pending";
            boolean removed = recoveryCase < 10 ? recoveryCase % 2 == 1 : recoveryCase >= 12;
            var binding = new QuestHandinLedgerEntry.V2Binding(RUN, UUID.randomUUID(), UUID.randomUUID(),
                    recipient.getWorldNpcPublicId(), List.of(QuestHandinRemoval.literal(0, "minecraft:wheat", 3)));
            var prepared = QuestHandinLedgerEntry.preparedV2(player.getUUID(), binding, System.currentTimeMillis());
            var row = caseIndex == 10 || caseIndex == 11 ? prepared
                    : prepared.withRemovalIntent(binding.required(), 1).withRemovedLocally(2).withConfirming(3);
            handin = row.handinUuid();
            QuestV2HandinLedger.record(server, row);
            if (removed) PlayerDataStore.markHandinRemoved(player,
                    new PlayerDataStore.HandinRemovalMarker(handin, row.requestUuid(), 2, row.proof()));
            QuestHandinLocalState expected = caseIndex >= 12 ? QuestHandinLocalState.STRANDED : switch (outcome) {
                case "consumed" -> QuestHandinLocalState.CONSUMED;
                case "cancelled_refunded" -> QuestHandinLocalState.REFUNDED;
                case "cancelled" -> removed ? QuestHandinLocalState.REFUNDED : QuestHandinLocalState.ABANDONED;
                case "pending" -> removed ? QuestHandinLocalState.CONSUMED : QuestHandinLocalState.PREPARED;
                default -> removed ? QuestHandinLocalState.STRANDED : QuestHandinLocalState.ABANDONED;
            };
            if (!removed && !row.proof().isEmpty() && expected == QuestHandinLocalState.ABANDONED) expected = row.localState();
            final QuestHandinLocalState expectedState = expected;
            int inquiriesBefore = rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_HANDIN_RECONCILE);
            rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_HANDIN_RECONCILE, 200, body -> {
                JsonObject answer = JsonParser.parseString(inquiry(body, outcome)).getAsJsonObject();
                if (caseIndex == 15) answer.getAsJsonArray("handins").get(0).getAsJsonObject()
                        .getAsJsonArray("removed_items").get(0).getAsJsonObject().addProperty("count", 4);
                if (caseIndex == 16) answer.getAsJsonArray("handins").get(0).getAsJsonObject()
                        .add("removed_items", new com.google.gson.JsonArray());
                return answer.toString();
            });
            if (caseIndex >= 12 && caseIndex <= 14) {
                String reason = List.of("conflict", "evidence_rejected", "not_found").get(caseIndex - 12);
                rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_HANDIN_RESULT, reason.equals("conflict") ? 409 : reason.equals("not_found") ? 404 : 422, bytes -> {
                    var answer = fixture("handin_envelopes.json").getAsJsonObject("cases").getAsJsonObject("result_" + reason)
                            .getAsJsonObject("response").deepCopy();
                    answer.addProperty("request_uuid", row.requestUuid().toString());
                    if (answer.has("run_public_id")) answer.addProperty("run_public_id", row.v2().run().toString());
                    return answer.toString();
                });
            } else if (removed && (outcome.equals("pending") || outcome.equals("cancelled"))) {
                String settled = outcome.equals("pending") ? "consumed" : "cancelled_refunded";
                rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_HANDIN_RESULT, 200, bytes -> {
                    var answer = fixture("handin_envelopes.json").getAsJsonObject("cases").getAsJsonObject("result_" + settled)
                            .getAsJsonObject("response").deepCopy();
                    answer.addProperty("request_uuid", row.requestUuid().toString()); answer.addProperty("handin_uuid", row.handinUuid().toString());
                    answer.addProperty("run_public_id", row.v2().run().toString()); answer.addProperty("objective_public_id", row.v2().objective().toString());
                    return answer.toString();
                });
                rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_HANDIN_RECONCILE, 200, body -> inquiry(body, settled));
            }
            if (expected.settled()) followup();
            int resultBefore = rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_HANDIN_RESULT);
            QuestV2Handins.recover(player);
            await(() -> {
                if (rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_HANDIN_RECONCILE) <= inquiriesBefore
                        || QuestV2HandinLedger.find(server, row.handinUuid()).orElseThrow().localState() != expectedState) return false;
                if (!QuestItemHandinReconciler.reserve(server, row.handinUuid())) return false;
                QuestItemHandinReconciler.release(server, row.handinUuid()); return true;
            }, () -> {
                check(player.getInventory().countItem(Items.WHEAT) == 0, "reconcile invented a refund");
                if (!removed) check(rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_HANDIN_RESULT) == resultBefore,
                        "no-marker column sent removal evidence");
                if (expectedState == QuestHandinLocalState.STRANDED) {
                    check(PlayerDataStore.handinRemoval(player, row.handinUuid()).isPresent(), "stranded proof was erased");
                    check(QuestV2HandinLedger.find(server, row.handinUuid()).orElseThrow().open(), "stranded row was closed");
                }
                QuestV2HandinLedger.store(server).removeForTesting(row.handinUuid());
                PlayerDataStore.forgetHandinRemoval(player, row.handinUuid());
                recoveryCase++; matrix();
            }, 180);
        }
        void await(Supplier<Boolean> ready, ThrowingRunnable next, int normalTicks) {
            awaitUntil(ready, next, QuestGameTestTimeout.deadline(normalTicks));
        }

        private void awaitUntil(Supplier<Boolean> ready, ThrowingRunnable next, long deadline) {
            try {
                deliveryTime += 1_000;
                QuestRewardDeliveryReconciler.tick(server);
                if (ready.get()) next.run();
                else if (QuestGameTestTimeout.expired(deadline)) { cleanup(); helper.fail("gameplay loopback timed out"); }
                else helper.runAfterDelay(1, () -> awaitUntil(ready, next, deadline));
            } catch (Throwable failure) { cleanup(); helper.fail("gameplay: " + failure.getMessage()); }
        }
        void cleanup() {
            QuestV2Handins.pauseAfterRemovalForTesting(false);
            rails.close(); QuestV2Observations.installClientForTesting(null); QuestItemHandinClient.installV2ClientForTesting(null);
            com.seggellion.britannia_mod.quest.delivery.QuestRewardDeliveryReconciler.resetPendingFetcher();
            QuestRewardDeliveryService.resetClock(); QuestRewardDeliveryReconciler.clear(server);
            QuestRewardDeliveryLedger.store(server).removeForTesting(nodeReward);
            QuestRewardDeliveryLedger.store(server).removeForTesting(questReward);
            if (priorCredentials.isPresent()) ServerAuthRegistry.installForGameTesting(server, priorCredentials.get());
            else ServerAuthRegistry.clear(server);
            QuestV2ClientJournal.unknown();
            QuestV2Handins.logout(player);
            for (var row : QuestV2HandinLedger.store(server).entriesFor(player.getUUID())) {
                QuestV2HandinLedger.store(server).removeForTesting(row.handinUuid());
                PlayerDataStore.forgetHandinRemoval(player, row.handinUuid());
                QuestItemHandinReconciler.release(server, row.handinUuid());
            }
            for (var row : QuestActionOutbox.entriesFor(server, player.getUUID())) QuestActionOutbox.remove(server, row.eventUuid());
            QuestV2Handins.logout(other);
            for (var row : QuestV2HandinLedger.store(server).entriesFor(other.getUUID())) {
                QuestV2HandinLedger.store(server).removeForTesting(row.handinUuid());
                PlayerDataStore.forgetHandinRemoval(other, row.handinUuid()); QuestItemHandinReconciler.release(server, row.handinUuid());
            }
            if (legacyCompatibilityHandin != null) {
                QuestHandinLedger.store(server).removeForTesting(legacyCompatibilityHandin);
                PlayerDataStore.forgetHandinRemoval(player, legacyCompatibilityHandin);
                QuestItemHandinReconciler.release(server, legacyCompatibilityHandin);
            }
            refundIds.values().forEach(id -> QuestRewardDeliveryLedger.store(server).removeForTesting(id));
            QuestV2Runtime.remove(server); removePlayers(server, player, other); recipient.discard();
        }
    }

    static void productionLogin(ServerPlayer player) {
        QuestEventHandlers.onQuestV2Login(new PlayerEvent.PlayerLoggedInEvent(player));
        NetworkHandler.handleQuestV2Hello(player, new QuestV2HelloPayload(QuestV2HelloPayload.PROTOCOL));
    }

    @GameTest(template = "service_npc_spawn_test_empty", batch = "quest_v2_loopback_matrix", timeoutTicks = QuestGameTestTimeout.BACKSTOP_TICKS)
    public static void releasedFixturesCoverStaleReplayRevocationTwoPlayersChoicesRequirementsAndTerminalRemoval(
            GameTestHelper helper) {
        try {
            new MatrixScenario(helper).start();
        } catch (GameTestAssertException failure) {
            throw failure;
        } catch (Throwable failure) {
            throw new GameTestAssertException("quest v2 loopback setup failed: " + failure.getMessage());
        }
    }

    @GameTest(template = "service_npc_spawn_test_empty", batch = "quest_v2_structural_fallback", timeoutTicks = QuestGameTestTimeout.BACKSTOP_TICKS)
    public static void revisionThreeFormatOneStructuralFallbackReachesTheClient(GameTestHelper helper) {
        try {
            new StructuralFallbackScenario(helper).start();
        } catch (GameTestAssertException failure) {
            throw failure;
        } catch (Throwable failure) {
            throw new GameTestAssertException("quest v2 structural-fallback setup failed: " + failure.getMessage());
        }
    }

    @GameTest(template = "service_npc_spawn_test_empty", batch = "quest_v2_loopback_restart", timeoutTicks = QuestGameTestTimeout.BACKSTOP_TICKS)
    public static void restartReusesTheDurableCommandIdentityAndBody(GameTestHelper helper) {
        try {
            new RestartScenario(helper).start();
        } catch (GameTestAssertException failure) {
            throw failure;
        } catch (Throwable failure) {
            throw new GameTestAssertException("quest v2 restart setup failed: " + failure.getMessage());
        }
    }

    @GameTest(template = "service_npc_spawn_test_empty", batch = "quest_v2_held_restart", timeoutTicks = QuestGameTestTimeout.BACKSTOP_TICKS)
    public static void malformedWriteAnswerStaysHeldAcrossRestart(GameTestHelper helper) {
        try {
            new HeldRestartScenario(helper).start();
        } catch (GameTestAssertException failure) {
            throw failure;
        } catch (Throwable failure) {
            throw new GameTestAssertException("quest v2 held-restart setup failed: " + failure.getMessage());
        }
    }

    @GameTest(template = "service_npc_spawn_test_empty", batch = "quest_v2_production_entry", timeoutTicks = QuestGameTestTimeout.BACKSTOP_TICKS)
    public static void listedPlayerOffersAndAcceptsThroughProductionEntryPoints(GameTestHelper helper) {
        try { new OfferAcceptanceScenario(helper).start(); }
        catch (Throwable failure) { throw new GameTestAssertException("quest v2 entry setup failed: " + failure.getMessage()); }
    }

    @GameTest(template = "service_npc_spawn_test_empty", batch = "quest_v2_giver_specific_offers", timeoutTicks = QuestGameTestTimeout.BACKSTOP_TICKS)
    public static void eachGiverOffersOnlyItsBoundQuestAndAnUnboundGiverOffersNothing(GameTestHelper helper) {
        try { new GiverSpecificOfferScenario(helper).start(); }
        catch (Throwable failure) {
            throw new GameTestAssertException("quest v2 giver-specific offer setup failed: " + failure.getMessage());
        }
    }

    @GameTest(template = "service_npc_spawn_test_empty", batch = "quest_v2_prerequisite", timeoutTicks = QuestGameTestTimeout.BACKSTOP_TICKS)
    public static void prerequisiteCapabilityOmitsRefusesAndAcceptsWithoutClientClaims(GameTestHelper helper) {
        try { new PrerequisiteAcceptanceScenario(helper).start(); }
        catch (Throwable failure) {
            throw new GameTestAssertException("quest v2 prerequisite setup failed: " + failure.getMessage());
        }
    }

    @GameTest(template = "service_npc_spawn_test_empty", batch = "quest_v2_d0119_routing", timeoutTicks = QuestGameTestTimeout.BACKSTOP_TICKS)
    public static void legacyAndCompatibilityStatesRouteThroughProductionEntryPoints(GameTestHelper helper) {
        try { new CompatibilityRoutingScenario(helper).start(); }
        catch (Throwable failure) { throw new GameTestAssertException("quest v2 routing setup failed: " + failure.getMessage()); }
    }

    @GameTest(template = "service_npc_spawn_test_empty", batch = "quest_v2_d0119_reconnect", timeoutTicks = QuestGameTestTimeout.BACKSTOP_TICKS)
    public static void heldCompletionsAndSupersededOffersCannotCrossLoginEpochs(GameTestHelper helper) {
        try { new ReconnectCompletionScenario(helper).start(); }
        catch (Throwable failure) { throw new GameTestAssertException("quest v2 reconnect setup failed: " + failure.getMessage()); }
    }

    @GameTest(template = "service_npc_spawn_test_empty", batch = "quest_v2_journal_epoch", timeoutTicks = QuestGameTestTimeout.BACKSTOP_TICKS)
    public static void reconnectCannotChooseUntilItsOwnJournalInstallsThroughProductionHandlers(GameTestHelper helper) {
        try { new JournalEpochScenario(helper).start(); }
        catch (Throwable failure) { throw new GameTestAssertException("quest v2 journal-epoch setup failed: " + failure.getMessage()); }
    }

    @GameTest(template = "service_npc_spawn_test_empty", batch = "quest_v2_malformed_stores", timeoutTicks = 300)
    public static void malformedDurableStoresFailClosedWithoutChangingBytes(GameTestHelper helper) {
        try { new MalformedStoreScenario(helper).run(); }
        catch (Throwable failure) { throw new GameTestAssertException("quest v2 malformed-store setup failed: " + failure.getMessage()); }
    }

    @GameTest(template = "service_npc_spawn_test_empty", batch = "quest_v2_semantic_queue_recovery", timeoutTicks = 300)
    public static void semanticQueueFailureRepairsInPlaceWithoutLosingCohorts(GameTestHelper helper) {
        try { new SemanticQueueRecoveryScenario(helper).run(); }
        catch (Throwable failure) { throw new GameTestAssertException("quest v2 semantic recovery setup failed: " + failure.getMessage()); }
    }

    @GameTest(template = "service_npc_spawn_test_empty", batch = "quest_v2_durable_state_classification", timeoutTicks = 300)
    public static void queueOnlyStateSuspendsAndAnEmptyModeRepairClearsFailClosed(GameTestHelper helper) {
        try { new DurableStateClassificationScenario(helper).run(); }
        catch (Throwable failure) { throw new GameTestAssertException("quest v2 durable-state setup failed: " + failure.getMessage()); }
    }

    @GameTest(template = "service_npc_spawn_test_empty", batch = "quest_v2_stale_payloads", timeoutTicks = 300)
    public static void disconnectedServerboundPayloadsChangeNothing(GameTestHelper helper) {
        QuestGiverEntity giver = helper.spawn(EntityRegistry.QUEST_GIVER.get(), new BlockPos(1, 1, 1));
        ServerPlayer player = playerBy(giver, helper);
        MinecraftServer server = helper.getLevel().getServer();
        try {
            Path durable = Files.createTempDirectory("quest-v2-stale-payloads-");
            ImmediateExchange exchange = new ImmediateExchange();
            List<String> notices = new ArrayList<>();
            QuestV2Loader.ClientSink sink = new QuestV2Loader.ClientSink() {
                @Override public void journal(UUID playerUuid, byte[] projection) {}
                @Override public boolean terminalNotice(UUID playerUuid, byte[] notice) {
                    notices.add(new String(notice, StandardCharsets.UTF_8));
                    return false;
                }
                @Override public void message(UUID playerUuid, String message) {}
            };
            QuestV2Loader loader = QuestV2Loader.forGameTesting(durable, new QuestV2Client(exchange), sink,
                    (pending, status, reason) -> {}, Set.of(player.getUUID()), QuestV2Feature.ServerState.ENABLED);
            QuestV2Runtime.installForGameTesting(server, loader);

            answerJournalCycle(exchange, false);
            loader.login(null, player.getUUID(), true);
            loader.confirmHello(null, player.getUUID(), QuestV2HelloPayload.PROTOCOL);
            exchange.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS,
                    request -> correlatedSuccess(commandReplay().getAsJsonObject("replay_response"), request));
            exchange.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS,
                    fixture("requirements.json").getAsJsonObject("terminal").toString());
            exchange.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL, emptyJournal());
            check(loader.choose(null, player.getUUID(), RUN, CHOICE), "valid choice was not queued");
            check(loader.queue().all().isEmpty(), "applied command did not retire");
            check(notices.size() == 1, "terminal notice was not retained for acknowledgement");

            JsonObject terminal = fixture("requirements.json").getAsJsonObject("terminal")
                    .getAsJsonObject("terminal_notice").getAsJsonObject("run");
            int callsBefore = exchange.calls;
            removePlayers(server, player);
            NetworkHandler.handleQuestV2Hello(player, new QuestV2HelloPayload(QuestV2HelloPayload.PROTOCOL));
            NetworkHandler.handleQuestV2Choose(player, new ServerboundQuestV2ChoosePayload(RUN, CHOICE));
            NetworkHandler.handleQuestV2Accept(player, new ServerboundQuestV2AcceptPayload(UUID.randomUUID(), 0));
            NetworkHandler.handleQuestV2NoticeAck(player, new ServerboundQuestV2NoticeAckPayload(
                    UUID.fromString(terminal.get("public_id").getAsString()),
                    terminal.get("revision").getAsLong(), terminal.get("outcome").getAsString()));

            check(exchange.calls == callsBefore, "a disconnected payload reached Rails");
            check(loader.queue().all().isEmpty(), "a disconnected choose or accept changed the durable queue");
            check(!Files.exists(durable.resolve("notices/delivered.log")),
                    "a disconnected acknowledgement changed durable notice state");
        } catch (GameTestAssertException failure) {
            throw failure;
        } catch (Throwable failure) {
            throw new GameTestAssertException("quest v2 stale-payload setup failed: " + failure.getMessage());
        } finally {
            removePlayers(server, player);
            QuestV2Runtime.remove(server);
        }
        helper.succeed();
    }

    private static void answerJournalCycle(ImmediateExchange exchange, boolean terminal) {
        JsonObject first = revision3FirstRunPage();
        first.addProperty("next_cursor", "opaque-page-2");
        exchange.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL, first.toString());
        exchange.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL,
                emptyJournal());
        exchange.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS,
                fixture("requirements.json").getAsJsonObject(terminal ? "terminal" : "open").toString());
    }

    private static final class DurableStateClassificationScenario {
        private final GameTestHelper helper;
        private final MinecraftServer server;
        private final QuestGiverEntity giver;
        private final ServerPlayer player;
        private final LoopbackRails rails;
        private final Optional<ServerCredentials> priorCredentials;

        private DurableStateClassificationScenario(GameTestHelper helper) throws Exception {
            this.helper = helper; this.server = helper.getLevel().getServer(); this.rails = new LoopbackRails();
            this.giver = helper.spawn(EntityRegistry.QUEST_GIVER.get(), new BlockPos(1, 1, 1));
            giver.setQuestGiverApiId("durable-state-giver");
            this.player = playerBy(giver, helper); this.priorCredentials = ServerAuthRegistry.credentials(server);
        }

        private void run() throws Exception {
            try {
                Path durable = Files.createTempDirectory("quest-v2-durable-state-");
                Path modes = durable.resolve("modes/players.log");
                Files.createDirectories(modes.getParent());
                Files.writeString(modes, "not-a-uuid\n", StandardCharsets.UTF_8);
                ServerAuthRegistry.installForGameTesting(server, ServerCredentials.forGameTesting(
                        rails.origin(), UUID.randomUUID(), "durable_state_classification", false, Set.of()));
                QuestV2Runtime.setDurableDirectoryForGameTesting(server, durable);

                check(QuestV2Runtime.get(server) == null, "malformed empty-cohort mode store constructed a runtime");
                check(QuestV2Runtime.routeInteract(player, giver.getUUID()),
                        "malformed mode store allowed giver interaction to fall through to v1");

                Files.writeString(modes, "", StandardCharsets.UTF_8);
                check(QuestV2Runtime.get(server) == null,
                        "valid empty state should recover to NEVER_ENABLED without constructing a runtime");
                check(!QuestV2Runtime.refuseLegacyAction(player),
                        "valid empty mode repair left the same server failed closed");

                UUID replay = UUID.randomUUID();
                JsonObject acceptance = new JsonObject(); acceptance.addProperty("contract_version", 2);
                acceptance.addProperty("player_uuid", player.getUUID().toString());
                acceptance.addProperty("quest_definition_public_id", UUID.randomUUID().toString());
                acceptance.addProperty("acceptance_replay_identity", replay.toString());
                JsonObject entry = SemanticQueueRecoveryScenario.queueEntry(player.getUUID(), "ACCEPTANCE",
                        replay, acceptance, 0, 0);
                byte[] original = (" \r\n[" + entry + "]\n").getBytes(StandardCharsets.UTF_8);
                Path queue = durable.resolve("queue/pending.json");
                Files.createDirectories(queue.getParent()); Files.write(queue, original);

                QuestV2Loader suspended = QuestV2Runtime.get(server);
                check(suspended != null, "queue-only durable state was classified as NEVER_ENABLED");
                check(suspended.cohort(player.getUUID()) == QuestV2Feature.Cohort.RETAINED,
                        "queued identity was not retained in the v2 cohort");
                QuestV2QueueStore.Pending loaded = suspended.queue().all().getFirst();
                check(loaded.replayIdentity().equals(replay), "queue-only load replaced the replay identity");
                check(java.util.Arrays.equals(loaded.body(), acceptance.toString().getBytes(StandardCharsets.UTF_8)),
                        "queue-only load changed the request body");
                check(QuestV2Runtime.routeInteract(player, giver.getUUID()),
                        "queue-only player fell through to v1");
                suspended.maintain(server, player.getUUID());
                int requests = 0;
                for (RailsApiUrlResolver.Endpoint endpoint : RailsApiUrlResolver.Endpoint.values()) {
                    requests += rails.calls(endpoint);
                }
                check(requests == 0, "suspended queue-only state sent a request");
                check(java.util.Arrays.equals(original, Files.readAllBytes(queue)),
                        "suspended queue-only state changed pending.json bytes");
                check(suspended.queue().all().getFirst().localId().toString()
                                .equals(entry.get("local_id").getAsString()),
                        "queue-only load replaced the local identity");
            } finally {
                rails.close(); removePlayers(server, player); QuestV2Runtime.remove(server);
                if (priorCredentials.isPresent()) ServerAuthRegistry.installForGameTesting(server, priorCredentials.get());
                else ServerAuthRegistry.clear(server);
            }
            helper.succeed();
        }
    }

    private static final class SemanticQueueRecoveryScenario {
        private final GameTestHelper helper;
        private final MinecraftServer server;
        private final QuestGiverEntity giver;
        private final ServerPlayer listed;
        private final ServerPlayer retained;
        private final ServerPlayer legacy;
        private final LoopbackRails rails;
        private final Optional<ServerCredentials> priorCredentials;

        private SemanticQueueRecoveryScenario(GameTestHelper helper) throws Exception {
            this.helper = helper; this.server = helper.getLevel().getServer(); this.rails = new LoopbackRails();
            this.giver = helper.spawn(EntityRegistry.QUEST_GIVER.get(), new BlockPos(1, 1, 1));
            giver.setQuestGiverApiId("semantic-recovery-giver");
            this.listed = playerBy(giver, helper); this.retained = playerBy(giver, helper);
            this.legacy = playerBy(giver, helper); this.priorCredentials = ServerAuthRegistry.credentials(server);
        }

        private void run() throws Exception {
            try {
                Path durable = Files.createTempDirectory("quest-v2-semantic-recovery-");
                Path queue = durable.resolve("queue/pending.json");
                Path modes = durable.resolve("modes/players.log");
                Files.createDirectories(queue.getParent()); Files.createDirectories(modes.getParent());
                Files.writeString(modes, retained.getUUID() + "\n", StandardCharsets.UTF_8);

                UUID commandReplay = UUID.randomUUID();
                JsonObject valid = queueEntry(listed.getUUID(), "COMMAND", commandReplay,
                        validCommand(commandReplay), 0, 0);
                JsonObject malformed = queueEntry(listed.getUUID(), "ACCEPTANCE", UUID.randomUUID(),
                        new JsonObject(), 0, 0);
                com.google.gson.JsonArray stored = new com.google.gson.JsonArray();
                stored.add(valid); stored.add(malformed);
                byte[] original = (" \r\n" + stored + "\n").getBytes(StandardCharsets.UTF_8);
                Files.write(queue, original);

                ServerAuthRegistry.installForGameTesting(server, ServerCredentials.forGameTesting(
                        rails.origin(), UUID.randomUUID(), "semantic_queue_recovery", true,
                        Set.of(listed.getUUID())));
                QuestV2Runtime.setDurableDirectoryForGameTesting(server, durable);

                check(QuestV2Runtime.get(server) == null,
                        "semantically malformed queue constructed a runtime");
                check(QuestV2Runtime.routeInteract(listed, giver.getUUID()),
                        "failed queue load allowed LISTED interaction to fall through to v1");
                check(java.util.Arrays.equals(original, Files.readAllBytes(queue)),
                        "failed queue load changed pending.json bytes");
                check(totalCalls() == 0, "failed queue load sent a request");

                Files.writeString(queue, "[]", StandardCharsets.UTF_8);
                QuestV2Loader recovered = QuestV2Runtime.get(server);
                check(recovered != null, "repaired queue did not recover in the same server");
                check(recovered.cohort(listed.getUUID()) == QuestV2Feature.Cohort.LISTED,
                        "recovery lost LISTED membership");
                check(recovered.cohort(retained.getUUID()) == QuestV2Feature.Cohort.RETAINED,
                        "recovery lost RETAINED membership");
                check(recovered.cohort(legacy.getUUID()) == QuestV2Feature.Cohort.LEGACY,
                        "recovery changed LEGACY membership");
                check(!QuestV2Runtime.refuseLegacyAction(legacy),
                        "recovery left LEGACY actions failed closed");
                check(QuestV2Runtime.refuseLegacyAction(listed),
                        "recovery routed LISTED player to v1");
                check(QuestV2Runtime.refuseLegacyAction(retained),
                        "recovery routed RETAINED player to v1");
                check(totalCalls() == 0, "recovery classification sent an unexpected request");
            } finally {
                cleanup();
            }
            helper.succeed();
        }

        private int totalCalls() {
            int total = 0;
            for (RailsApiUrlResolver.Endpoint endpoint : RailsApiUrlResolver.Endpoint.values()) {
                total += rails.calls(endpoint);
            }
            return total;
        }

        private void cleanup() {
            rails.close(); removePlayers(server, listed, retained, legacy); QuestV2Runtime.remove(server);
            if (priorCredentials.isPresent()) ServerAuthRegistry.installForGameTesting(server, priorCredentials.get());
            else ServerAuthRegistry.clear(server);
        }

        private static JsonObject queueEntry(UUID player, String kind, UUID replay, JsonObject body,
                                             int attempts, long nextAttempt) {
            JsonObject item = new JsonObject(); item.addProperty("local_id", UUID.randomUUID().toString());
            item.addProperty("player_uuid", player.toString()); item.addProperty("kind", kind);
            item.addProperty("replay_identity", replay.toString());
            item.addProperty("body", Base64.getEncoder().encodeToString(
                    body.toString().getBytes(StandardCharsets.UTF_8)));
            item.addProperty("attempts", attempts); item.addProperty("next_attempt_at", nextAttempt);
            return item;
        }

        private static JsonObject validCommand(UUID replay) {
            JsonObject body = new JsonObject(); body.addProperty("contract_version", 2);
            body.addProperty("run_public_id", UUID.randomUUID().toString());
            body.addProperty("command_replay_identity", replay.toString());
            body.addProperty("request_uuid", UUID.randomUUID().toString());
            body.addProperty("expected_revision", 0);
            JsonObject command = new JsonObject(); command.addProperty("kind", "choose");
            command.addProperty("choice_key", "choice"); body.add("command", command); return body;
        }
    }

    private static final class MalformedStoreScenario {
        private final GameTestHelper helper;
        private final MinecraftServer server;
        private final ServerPlayer player;
        private final QuestGiverEntity giver;
        private final Optional<ServerCredentials> priorCredentials;

        private MalformedStoreScenario(GameTestHelper helper) {
            this.helper = helper; this.server = helper.getLevel().getServer();
            this.giver = helper.spawn(EntityRegistry.QUEST_GIVER.get(), new BlockPos(1, 1, 1));
            giver.setQuestGiverApiId("legacy-must-not-run");
            this.player = playerBy(giver, helper);
            this.priorCredentials = ServerAuthRegistry.credentials(server);
        }

        private void run() throws Exception {
            try {
                ServerAuthRegistry.installForGameTesting(server, ServerCredentials.forGameTesting(
                        URI.create("http://127.0.0.1:9"), UUID.randomUUID(), "malformed_store", true,
                        Set.of(player.getUUID())));
                assertStore("queue/pending.json", "{not-json");
                assertStore("followups/pending.json", "[{\"player_uuid\":false}]");
                assertStore("notices/delivered.log", "not-a-pair\n");
                assertStore("modes/players.log", "not-a-uuid\n");
            } finally {
                cleanup();
            }
            helper.succeed();
        }

        private void assertStore(String relative, String malformed) throws Exception {
            Path durable = Files.createTempDirectory("quest-v2-malformed-");
            Path file = durable.resolve(relative); Files.createDirectories(file.getParent());
            byte[] original = malformed.getBytes(StandardCharsets.UTF_8); Files.write(file, original);
            QuestV2Runtime.setDurableDirectoryForGameTesting(server, durable);
            check(QuestV2Runtime.get(server) == null, relative + " did not fail runtime construction closed");
            check(QuestV2Runtime.refuseLegacyAction(player), relative + " allowed v1 routing after failure");
            check(QuestV2Runtime.routeInteract(player, giver.getUUID()),
                    relative + " allowed giver interaction to fall through to v1 after failure");
            check(java.util.Arrays.equals(original, Files.readAllBytes(file)), relative + " bytes changed during failure");
        }

        private void cleanup() {
            removePlayers(server, player); QuestV2Runtime.remove(server);
            if (priorCredentials.isPresent()) ServerAuthRegistry.installForGameTesting(server, priorCredentials.get());
            else ServerAuthRegistry.clear(server);
        }
    }

    private static final class CompatibilityRoutingScenario {
        private final GameTestHelper helper;
        private final MinecraftServer server;
        private final LoopbackRails rails;
        private final QuestGiverEntity giver;
        private final ServerPlayer missing, mismatched, unconfirmed, legacy, neverEnabled;
        private final RecordingSink sink;
        private final Optional<ServerCredentials> priorCredentials;

        private CompatibilityRoutingScenario(GameTestHelper helper) throws Exception {
            this.helper = helper; this.server = helper.getLevel().getServer(); this.rails = new LoopbackRails();
            this.giver = helper.spawn(EntityRegistry.QUEST_GIVER.get(), new BlockPos(1, 1, 1));
            giver.setQuestGiverApiId("routing-giver");
            this.missing = playerBy(giver, helper); this.mismatched = playerBy(giver, helper);
            this.unconfirmed = playerBy(giver, helper); this.legacy = playerBy(giver, helper);
            this.neverEnabled = playerBy(giver, helper);
            this.sink = new RecordingSink(server, Map.of(missing.getUUID(), missing, mismatched.getUUID(), mismatched,
                    unconfirmed.getUUID(), unconfirmed, legacy.getUUID(), legacy, neverEnabled.getUUID(), neverEnabled));
            QuestV2Loader loader = QuestV2Loader.forGameTesting(Files.createTempDirectory("quest-v2-routing-"),
                    new QuestV2Client(rails), sink, (pending, status, reason) -> {},
                    Set.of(missing.getUUID(), mismatched.getUUID(), unconfirmed.getUUID()),
                    QuestV2Feature.ServerState.ENABLED);
            sink.loader = loader; QuestV2Runtime.installForGameTesting(server, loader);
            QuestV2Runtime.setChannelSupportForGameTesting(server, missing.getUUID(), false);
            QuestV2Runtime.setChannelSupportForGameTesting(server, mismatched.getUUID(), true);
            QuestV2Runtime.setChannelSupportForGameTesting(server, unconfirmed.getUUID(), true);
            QuestV2Runtime.setChannelSupportForGameTesting(server, legacy.getUUID(), true);
            this.priorCredentials = ServerAuthRegistry.credentials(server);
            ServerAuthRegistry.installForGameTesting(server, ServerCredentials.forGameTesting(
                    rails.origin(), UUID.randomUUID(), "quest_v2_routing", true,
                    Set.of(missing.getUUID(), mismatched.getUUID(), unconfirmed.getUUID())));
        }

        private void start() {
            QuestEventHandlers.onQuestV2Login(new PlayerEvent.PlayerLoggedInEvent(missing));
            QuestEventHandlers.onQuestV2Login(new PlayerEvent.PlayerLoggedInEvent(mismatched));
            NetworkHandler.handleQuestV2Hello(mismatched, new QuestV2HelloPayload(QuestV2HelloPayload.PROTOCOL + 1));
            QuestEventHandlers.onQuestV2Login(new PlayerEvent.PlayerLoggedInEvent(unconfirmed));
            QuestEventHandlers.onQuestV2Login(new PlayerEvent.PlayerLoggedInEvent(legacy));
            assertLegacyActionsRefused(missing, "missing-channel LISTED");
            assertLegacyActionsRefused(mismatched, "mismatched LISTED");
            assertLegacyActionsRefused(unconfirmed, "unconfirmed LISTED");
            rails.answer(RailsApiUrlResolver.Endpoint.QUEST_INTERACT, 200, ignored -> "{\"success\":true}");
            interact(missing, giver, 11L); interact(mismatched, giver, 12L);
            interact(unconfirmed, giver, 13L); interact(legacy, giver, 14L);
            await(() -> rails.calls(RailsApiUrlResolver.Endpoint.QUEST_INTERACT) == 1, this::neverEnabled, 100);
        }

        private void neverEnabled() throws Exception {
            check(sink.helloPlayers.containsAll(List.of(mismatched.getUUID(), unconfirmed.getUUID())),
                    "compatible channels were not offered the v2 hello");
            check(!sink.helloPlayers.contains(missing.getUUID()) && !sink.helloPlayers.contains(legacy.getUUID()),
                    "missing-channel or LEGACY player received a v2 hello");
            check(rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_OFFERS) == 0,
                    "an incompatible or unconfirmed epoch read offers");
            QuestV2Runtime.remove(server);
            ServerAuthRegistry.installForGameTesting(server, ServerCredentials.forGameTesting(
                    rails.origin(), UUID.randomUUID(), "quest_v2_never", false, Set.of()));
            Path durable = server.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT)
                    .resolve("data").resolve("britannia-quest-v2");
            boolean existedBefore = Files.exists(durable);
            long filesBefore = regularFileCount(durable);
            check(QuestV2Runtime.get(server) == null, "NEVER ENABLED created a v2 runtime");
            check(Files.exists(durable) == existedBefore && regularFileCount(durable) == filesBefore,
                    "NEVER ENABLED created durable v2 state");
            QuestEventHandlers.onQuestV2Login(new PlayerEvent.PlayerLoggedInEvent(neverEnabled));
            rails.answer(RailsApiUrlResolver.Endpoint.QUEST_INTERACT, 200, ignored -> "{\"success\":true}");
            interact(neverEnabled, giver, 15L);
            await(() -> rails.calls(RailsApiUrlResolver.Endpoint.QUEST_INTERACT) == 2, this::finish, 100);
        }

        private void finish() {
            check(!sink.helloPlayers.contains(neverEnabled.getUUID()), "NEVER ENABLED sent a v2 hello");
            check(rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_OFFERS) == 0,
                    "NEVER ENABLED or compatibility refusal touched a v2 endpoint");
            cleanup(); helper.succeed();
        }

        private void await(Supplier<Boolean> ready, ThrowingRunnable next, int normalTicks) {
            awaitUntil(ready, next, QuestGameTestTimeout.deadline(normalTicks));
        }

        private void awaitUntil(Supplier<Boolean> ready, ThrowingRunnable next, long deadline) {
            helper.runAfterDelay(1, () -> guarded(() -> {
                if (ready.get()) next.run();
                else if (QuestGameTestTimeout.expired(deadline)) helper.fail("timed out waiting for D-0119 routing");
                else awaitUntil(ready, next, deadline);
            }));
        }

        private void guarded(ThrowingRunnable action) {
            try { action.run(); } catch (Throwable failure) { cleanup(); helper.fail(failure.getMessage()); }
        }

        private void cleanup() {
            rails.close(); removePlayers(server, missing, mismatched, unconfirmed, legacy, neverEnabled);
            QuestV2Runtime.remove(server);
            if (priorCredentials.isPresent()) ServerAuthRegistry.installForGameTesting(server, priorCredentials.get());
            else ServerAuthRegistry.clear(server);
        }
    }

    private static final class ReconnectCompletionScenario {
        private final GameTestHelper helper;
        private final MinecraftServer server;
        private final LoopbackRails rails;
        private final ServerPlayer player;
        private final QuestGiverEntity giver;
        private final RecordingSink sink;
        private final QuestV2Loader loader;

        private ReconnectCompletionScenario(GameTestHelper helper) throws Exception {
            this.helper = helper; this.server = helper.getLevel().getServer(); this.rails = new LoopbackRails();
            this.player = helper.makeMockServerPlayerInLevel();
            this.giver = helper.spawn(EntityRegistry.QUEST_GIVER.get(), new BlockPos(1, 1, 1));
            giver.setWorldNpcPublicId(UUID.fromString("91000000-0000-4000-8000-000000000005"));
            giver.setQuestGiverApiId("reconnect-giver"); player.teleportTo(giver.getX() + 1.0D, giver.getY(), giver.getZ());
            this.sink = new RecordingSink(server, Map.of(player.getUUID(), player));
            this.loader = QuestV2Loader.forGameTesting(Files.createTempDirectory("quest-v2-reconnect-"),
                    new QuestV2Client(rails), sink, (pending, status, reason) -> {}, Set.of(player.getUUID()),
                    QuestV2Feature.ServerState.ENABLED);
            sink.loader = loader; QuestV2Runtime.installForGameTesting(server, loader);
            QuestV2Runtime.setChannelSupportForGameTesting(server, player.getUUID(), true);
        }

        private void start() {
            rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL, 200, ignored -> emptyJournal());
            productionLogin(player);
            await(() -> loader.journal(player.getUUID()) != null, this::holdOffer, 80);
        }

        private void holdOffer() {
            rails.hold(RailsApiUrlResolver.Endpoint.QUEST_V2_OFFERS);
            interact(player, giver, 21L);
            await(() -> rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_OFFERS) == 1, this::reconnectOffer, 80);
        }

        private void reconnectOffer() {
            QuestEventHandlers.onQuestV2Logout(new PlayerEvent.PlayerLoggedOutEvent(player));
            rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL, 200, ignored -> emptyJournal());
            productionLogin(player);
            rails.release(RailsApiUrlResolver.Endpoint.QUEST_V2_OFFERS, 200, ignored -> OfferAcceptanceScenario.offersJson());
            helper.runAfterDelay(5, () -> guarded(this::supersedeOffer));
        }

        private void supersedeOffer() {
            check(sink.offerTokens.isEmpty(), "held offer completion crossed the reconnect boundary");
            rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_OFFERS, 200, ignored -> OfferAcceptanceScenario.offersJson());
            interact(player, giver, 22L);
            await(() -> sink.offerTokens.size() == 1, this::revokeOffer, 80);
        }

        private void revokeOffer() {
            UUID revoked = sink.offerTokens.getLast();
            rails.hold(RailsApiUrlResolver.Endpoint.QUEST_V2_OFFERS);
            interact(player, giver, 23L);
            NetworkHandler.handleQuestV2Accept(player, new ServerboundQuestV2AcceptPayload(revoked, 0));
            check(rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_ACCEPTANCES) == 0,
                    "superseded offer token enqueued an acceptance");
            rails.release(RailsApiUrlResolver.Endpoint.QUEST_V2_OFFERS, 422,
                    ignored -> "{\"contract_version\":2,\"result\":\"refused\",\"reason\":\"unsupported_capability\"}");
            await(() -> sink.messages.stream().anyMatch(message -> message.contains("offers are unavailable")),
                    this::holdAcceptance, 80);
        }

        private void holdAcceptance() {
            check(sink.offerTokens.size() == 1, "superseded offer response installed a new session");
            rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_OFFERS, 200, ignored -> OfferAcceptanceScenario.offersJson());
            interact(player, giver, 24L);
            await(() -> sink.offerTokens.size() == 2, () -> {
                rails.hold(RailsApiUrlResolver.Endpoint.QUEST_V2_ACCEPTANCES);
                NetworkHandler.handleQuestV2Accept(player,
                        new ServerboundQuestV2AcceptPayload(sink.offerTokens.getLast(), 0));
                await(() -> rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_ACCEPTANCES) == 1,
                        this::reconnectAcceptance, 80);
            }, 80);
        }

        private void reconnectAcceptance() {
            QuestEventHandlers.onQuestV2Logout(new PlayerEvent.PlayerLoggedOutEvent(player));
            rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL, 200, ignored -> emptyJournal());
            productionLogin(player);
            rails.release(RailsApiUrlResolver.Endpoint.QUEST_V2_ACCEPTANCES, 404,
                    ignored -> "{\"contract_version\":2,\"result\":\"refused\",\"reason\":\"not_found\"}");
            await(() -> loader.queue().all().isEmpty(), this::holdJournal, 80);
        }

        private void holdJournal() {
            check(sink.messages.stream().noneMatch(message -> message.startsWith("The quest could not be accepted")),
                    "held acceptance completion messaged a replacement epoch");
            QuestEventHandlers.onQuestV2Logout(new PlayerEvent.PlayerLoggedOutEvent(player));
            int before = rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL);
            rails.hold(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL);
            QuestEventHandlers.onQuestV2Login(new PlayerEvent.PlayerLoggedInEvent(player));
            NetworkHandler.handleQuestV2Hello(player, new QuestV2HelloPayload(QuestV2HelloPayload.PROTOCOL));
            await(() -> rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL) == before + 1,
                    () -> reconnectJournal(before), 80);
        }

        private void reconnectJournal(int before) {
            QuestEventHandlers.onQuestV2Logout(new PlayerEvent.PlayerLoggedOutEvent(player));
            int journalsBefore = sink.journals.size();
            rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL, 200, ignored -> emptyJournal());
            productionLogin(player);
            rails.release(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL, 200, ignored -> onePageJournal());
            await(() -> rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL) == before + 2
                            && sink.journals.size() > journalsBefore, this::finish, 100);
        }

        private void finish() {
            check(loader.journal(player.getUUID()) != null && loader.journal(player.getUUID()).isEmpty(),
                    "held journal completion replaced the current epoch's empty journal");
            check(JsonParser.parseString(sink.journals.getLast()).getAsJsonObject().getAsJsonArray("runs").isEmpty(),
                    "stale journal bytes reached the replacement epoch");
            check(sink.offThreadCalls == 0, "reconnect completion escaped the server thread");
            cleanup(); helper.succeed();
        }

        private void await(Supplier<Boolean> ready, ThrowingRunnable next, int normalTicks) {
            awaitUntil(ready, next, QuestGameTestTimeout.deadline(normalTicks));
        }

        private void awaitUntil(Supplier<Boolean> ready, ThrowingRunnable next, long deadline) {
            helper.runAfterDelay(1, () -> guarded(() -> {
                if (ready.get()) next.run();
                else if (QuestGameTestTimeout.expired(deadline)) helper.fail("timed out waiting for reconnect completion");
                else awaitUntil(ready, next, deadline);
            }));
        }

        private void guarded(ThrowingRunnable action) {
            try { action.run(); } catch (Throwable failure) { cleanup(); helper.fail(failure.getMessage()); }
        }

        private void cleanup() {
            rails.close(); removePlayers(server, player); QuestV2Runtime.remove(server);
        }
    }

    private static final class JournalEpochScenario {
        private final GameTestHelper helper;
        private final MinecraftServer server;
        private final LoopbackRails rails;
        private final ServerPlayer player;
        private final RecordingSink sink;
        private final QuestV2Loader loader;
        private int journalCalls;
        private int commandCalls;
        private int legacyJournalSize;

        private JournalEpochScenario(GameTestHelper helper) throws Exception {
            this.helper = helper; this.server = helper.getLevel().getServer(); this.rails = new LoopbackRails();
            this.player = helper.makeMockServerPlayerInLevel();
            this.sink = new RecordingSink(server, Map.of(player.getUUID(), player));
            this.loader = QuestV2Loader.forGameTesting(Files.createTempDirectory("quest-v2-journal-epoch-"),
                    new QuestV2Client(rails), sink, (pending, status, reason) -> {}, Set.of(player.getUUID()),
                    QuestV2Feature.ServerState.ENABLED);
            sink.loader = loader; QuestV2Runtime.installForGameTesting(server, loader);
            QuestV2Runtime.setChannelSupportForGameTesting(server, player.getUUID(), true);
        }

        private void start() {
            rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL, 200, ignored -> onePageJournal());
            rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS, 200,
                    ignored -> fixture("requirements.json").getAsJsonObject("open").toString());
            productionLogin(player);
            await(() -> loader.journal(player.getUUID()) != null, this::reconnectWithHeldJournal, 100);
        }

        private void reconnectWithHeldJournal() {
            check(loader.journal(player.getUUID()).size() == 1, "epoch 1 journal did not install");
            check(loader.isV2Player(player.getUUID()), "epoch 1 did not retain v2 membership");
            check(loader.cohort(player.getUUID()) == QuestV2Feature.Cohort.LISTED,
                    "epoch 1 changed the listed cohort");
            QuestEventHandlers.onQuestV2Logout(new PlayerEvent.PlayerLoggedOutEvent(player));
            rails.hold(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL);
            journalCalls = rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL);
            productionLogin(player);
            await(() -> rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL) == journalCalls + 1,
                    this::refuseOldJournalChoice, 100);
        }

        private void refuseOldJournalChoice() {
            commandCalls = rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS);
            rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS, 422,
                    request -> correlatedRefusal(capabilityMatrix().getAsJsonObject("refusal"), request,
                            "unsupported_capability"));
            legacyJournalSize = ServerQuestTable.journalSize(player.getUUID());
            NetworkHandler.handleQuestV2Choose(player, new ServerboundQuestV2ChoosePayload(RUN, CHOICE));
            check(loader.journal(player.getUUID()) == null, "the getter exposed epoch 1's journal after reconnect");
            check(rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS) == commandCalls,
                    "epoch 1's journal authorized a command in epoch 2");
            check(loader.queue().all().isEmpty(), "the refused reconnect choice minted a durable identity");
            check(sink.messages.stream().anyMatch("That choice is locked or no longer available."::equals),
                    "the refused reconnect choice did not use the existing player message");
            check(loader.isV2Player(player.getUUID()), "refusal lost retained v2 membership");
            check(loader.cohort(player.getUUID()) == QuestV2Feature.Cohort.LISTED,
                    "refusal changed the listed cohort");
            check(ServerQuestTable.journalSize(player.getUUID()) == legacyJournalSize,
                    "the v2 refusal invoked a v1 action");
            rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS, 200,
                    ignored -> fixture("requirements.json").getAsJsonObject("open").toString());
            rails.release(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL, 200, ignored -> onePageJournal());
            await(() -> loader.journal(player.getUUID()) != null, this::chooseFromCurrentJournal, 100);
        }

        private void chooseFromCurrentJournal() {
            NetworkHandler.handleQuestV2Choose(player, new ServerboundQuestV2ChoosePayload(RUN, CHOICE));
            await(() -> rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS) == commandCalls + 1
                    && loader.queue().all().isEmpty(), this::finish, 100);
        }

        private void finish() {
            check(loader.journal(player.getUUID()).size() == 1, "epoch 2 journal was not retained");
            check(sink.offThreadCalls == 0, "journal epoch handling escaped the server thread");
            cleanup(); helper.succeed();
        }

        private void await(Supplier<Boolean> ready, ThrowingRunnable next, int normalTicks) {
            awaitUntil(ready, next, QuestGameTestTimeout.deadline(normalTicks));
        }

        private void awaitUntil(Supplier<Boolean> ready, ThrowingRunnable next, long deadline) {
            helper.runAfterDelay(1, () -> guarded(() -> {
                if (ready.get()) next.run();
                else if (QuestGameTestTimeout.expired(deadline)) helper.fail("timed out waiting for journal epoch stage");
                else awaitUntil(ready, next, deadline);
            }));
        }

        private void guarded(ThrowingRunnable action) {
            try { action.run(); } catch (Throwable failure) { cleanup(); helper.fail(failure.getMessage()); }
        }

        private void cleanup() {
            rails.close(); removePlayers(server, player); QuestV2Runtime.remove(server);
        }
    }

    private static final class GiverSpecificOfferScenario {
        private final GameTestHelper helper;
        private final MinecraftServer server;
        private final ServerPlayer player;
        private final QuestGiverEntity firstGiver;
        private final QuestGiverEntity secondGiver;
        private final QuestGiverEntity unboundGiver;
        private final UUID firstGiverPublicId = UUID.fromString("91000000-0000-4000-8000-000000000001");
        private final UUID secondGiverPublicId = UUID.fromString("91000000-0000-4000-8000-000000000002");
        private final UUID unboundGiverPublicId = UUID.fromString("91000000-0000-4000-8000-000000000003");
        private final UUID firstDefinition = UUID.fromString("10000000-0000-4000-8000-000000000001");
        private final UUID secondDefinition = UUID.fromString("10000000-0000-4000-8000-000000000002");
        private final LoopbackRails rails;
        private final RecordingSink sink;
        private final QuestV2Loader loader;
        private final Optional<ServerCredentials> priorCredentials;
        private UUID firstToken;

        private GiverSpecificOfferScenario(GameTestHelper helper) throws Exception {
            this.helper = helper; this.server = helper.getLevel().getServer();
            this.firstGiver = giver(new BlockPos(1, 1, 1), firstGiverPublicId);
            this.secondGiver = giver(new BlockPos(3, 1, 1), secondGiverPublicId);
            this.unboundGiver = giver(new BlockPos(5, 1, 1), unboundGiverPublicId);
            this.player = playerBy(firstGiver, helper);
            this.rails = new LoopbackRails();
            this.sink = new RecordingSink(server, Map.of(player.getUUID(), player));
            this.loader = QuestV2Loader.forGameTesting(Files.createTempDirectory("quest-v2-giver-specific-"),
                    new QuestV2Client(rails), sink, (pending, status, reason) -> {}, Set.of(player.getUUID()),
                    QuestV2Feature.ServerState.ENABLED);
            sink.loader = loader; QuestV2Runtime.installForGameTesting(server, loader);
            QuestV2Runtime.setChannelSupportForGameTesting(server, player.getUUID(), true);
            this.priorCredentials = ServerAuthRegistry.credentials(server);
            ServerAuthRegistry.installForGameTesting(server, ServerCredentials.forGameTesting(
                    rails.origin(), UUID.randomUUID(), "quest_v2_giver_specific", true, Set.of(player.getUUID())));
        }

        private QuestGiverEntity giver(BlockPos position, UUID publicId) {
            QuestGiverEntity giver = helper.spawn(EntityRegistry.QUEST_GIVER.get(), position);
            giver.setNoAi(true); giver.setWorldNpcPublicId(publicId);
            giver.setQuestGiverApiId(""); giver.setPersonalName("");
            return giver;
        }

        private void start() {
            rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL, 200, ignored -> emptyJournal());
            productionLogin(player);
            await(() -> loader.journal(player.getUUID()) != null, this::firstOffer, 80);
        }

        private void firstOffer() {
            rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_OFFERS, 200, ignored -> oneOffer(0));
            interact(player, firstGiver, 201L);
            await(() -> sink.offerCounts.size() == 1, () -> {
                assertOffer(firstDefinition, firstGiverPublicId, 0);
                firstToken = sink.offerTokens.getLast();
                secondOffer();
            }, 80);
        }

        private void secondOffer() {
            rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_OFFERS, 200, ignored -> oneOffer(1));
            interact(player, secondGiver, 202L);
            await(() -> sink.offerCounts.size() == 2, () -> {
                assertOffer(secondDefinition, secondGiverPublicId, 1);
                NetworkHandler.handleQuestV2Accept(player, new ServerboundQuestV2AcceptPayload(firstToken, 0));
                helper.runAfterDelay(1, this::unboundOffer);
            }, 80);
        }

        private void unboundOffer() {
            check(rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_ACCEPTANCES) == 0,
                    "the replaced giver's offer was sent for acceptance");
            rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_OFFERS, 200,
                    ignored -> "{\"contract_version\":2,\"offers\":[]}");
            interact(player, unboundGiver, 203L);
            await(() -> sink.offerCounts.size() == 3, this::finish, 80);
        }

        private void finish() {
            check(sink.offerCounts.equals(List.of(1, 1, 0)),
                    "givers did not install their own, own, empty offer sets: " + sink.offerCounts);
            check(QuestV2ClientOffers.state() != null && QuestV2ClientOffers.state().offers().isEmpty(),
                    "the unbound giver did not replace the client session with an empty offer set");
            check(rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_OFFERS) == 3,
                    "production giver interactions did not make exactly three offer reads");
            check(rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_ACCEPTANCES) == 0,
                    "a definition outside the current giver session reached acceptance");
            cleanup(); helper.succeed();
        }

        private void assertOffer(UUID definition, UUID giverPublicId, int queryIndex) {
            QuestV2ClientOffers.State state = QuestV2ClientOffers.state();
            check(state != null && state.offers().size() == 1
                            && state.offers().getFirst().questDefinitionPublicId().equals(definition),
                    "giver installed another giver's offer");
            String query = rails.queries(RailsApiUrlResolver.Endpoint.QUEST_V2_OFFERS).get(queryIndex);
            check(query != null && query.contains("contract_version=2")
                            && query.contains("giver_public_id=" + giverPublicId),
                    "offer read did not name the observing giver: " + query);
        }

        private static String oneOffer(int index) {
            JsonObject root = fixture("offers.json").deepCopy();
            com.google.gson.JsonArray offers = new com.google.gson.JsonArray();
            offers.add(root.getAsJsonArray("offers").get(index).deepCopy());
            root.add("offers", offers); return root.toString();
        }

        private void await(Supplier<Boolean> ready, Runnable next, int normalTicks) {
            awaitUntil(ready, next, QuestGameTestTimeout.deadline(normalTicks));
        }

        private void awaitUntil(Supplier<Boolean> ready, Runnable next, long deadline) {
            helper.runAfterDelay(1, () -> {
                try {
                    if (ready.get()) next.run();
                    else if (QuestGameTestTimeout.expired(deadline)) { cleanup(); helper.fail("timed out waiting for giver-specific offers"); }
                    else awaitUntil(ready, next, deadline);
                } catch (Throwable failure) { cleanup(); helper.fail(failure.getMessage()); }
            });
        }

        private void cleanup() {
            rails.close(); removePlayers(server, player); firstGiver.discard(); secondGiver.discard(); unboundGiver.discard();
            QuestV2Runtime.remove(server); QuestV2ClientOffers.clear();
            if (priorCredentials.isPresent()) ServerAuthRegistry.installForGameTesting(server, priorCredentials.get());
            else ServerAuthRegistry.clear(server);
        }
    }

    private static final class OfferAcceptanceScenario {
        private final GameTestHelper helper;
        private final MinecraftServer server;
        private final ServerPlayer player;
        private final QuestGiverEntity giver;
        private final LoopbackRails rails;
        private final RecordingSink sink;
        private final QuestV2Loader loader;
        private final Path durableDirectory;
        private final Optional<ServerCredentials> priorCredentials;

        private OfferAcceptanceScenario(GameTestHelper helper) throws Exception {
            this.helper = helper; this.server = helper.getLevel().getServer();
            this.player = helper.makeMockServerPlayerInLevel();
            this.giver = helper.spawn(EntityRegistry.QUEST_GIVER.get(), new BlockPos(1, 1, 1));
            giver.setWorldNpcPublicId(UUID.fromString("91000000-0000-4000-8000-000000000004"));
            giver.setQuestGiverApiId(""); giver.setPersonalName("");
            player.teleportTo(giver.getX() + 1.0D, giver.getY(), giver.getZ());
            this.rails = new LoopbackRails(); this.sink = new RecordingSink(server, Map.of(player.getUUID(), player));
            this.durableDirectory = Files.createTempDirectory("quest-v2-entry-");
            this.loader = QuestV2Loader.forGameTesting(durableDirectory,
                    new QuestV2Client(rails), sink, (pending, status, reason) -> {}, Set.of(player.getUUID()),
                    QuestV2Feature.ServerState.ENABLED);
            sink.loader = loader; QuestV2Runtime.installForGameTesting(server, loader);
            QuestV2Runtime.setChannelSupportForGameTesting(server, player.getUUID(), true);
            this.priorCredentials = ServerAuthRegistry.credentials(server);
            ServerAuthRegistry.installForGameTesting(server, ServerCredentials.forGameTesting(
                    rails.origin(), UUID.randomUUID(), "quest_v2_entry", true, Set.of(player.getUUID())));
        }

        private void start() {
            rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL, 200, ignored -> emptyJournal());
            productionLogin(player);
            await(() -> loader.journal(player.getUUID()) != null, this::interact, 80);
        }

        private void interact() {
            assertLegacyActionsRefused(player, "compatible LISTED");
            rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_OFFERS, 200, ignored -> offersJson());
            QuestProxyService.handle(player, new QuestActionC2SPayload(1L, QuestActionC2SPayload.Action.INTERACT,
                    0L, "", giver.getId(), giver.getUUID(), UUID.randomUUID().toString()));
            await(() -> !sink.offerTokens.isEmpty(), this::accept, 80);
        }

        private void accept() {
            UUID token = sink.offerTokens.getLast();
            check(QuestV2ClientOffers.state() != null
                            && "The Bell at Dawn".equals(QuestV2ClientOffers.state().offers().getFirst().questTitle())
                            && "Ring the old bell before sunrise.".equals(QuestV2ClientOffers.state().offers().getFirst().questSummary()),
                    "offer confirmation did not receive the authored title and summary");
            check(QuestV2ClientOffers.beginSubmission(token), "client did not enter submitting state");
            try {
                Files.createDirectory(durableDirectory.resolve("queue/pending.json.tmp"));
            } catch (IOException failure) {
                cleanup(); helper.fail("could not install acceptance-save blocker: " + failure.getMessage()); return;
            }
            NetworkHandler.handleQuestV2Accept(player, new ServerboundQuestV2AcceptPayload(token, 0));
            await(() -> sink.offerCounts.size() == 2, this::retryAcceptance, 80);
        }

        private void retryAcceptance() {
            UUID token = sink.offerTokens.getLast();
            check(sink.offerTokens.getFirst().equals(token), "failed save did not re-offer the same token");
            check(QuestV2ClientOffers.canAccept(), "same-token re-offer did not re-enable accepting");
            check(rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_ACCEPTANCES) == 0,
                    "failed persistence sent an acceptance to Rails");
            try {
                Files.delete(durableDirectory.resolve("queue/pending.json.tmp"));
            } catch (IOException failure) {
                cleanup(); helper.fail("could not remove acceptance-save blocker: " + failure.getMessage()); return;
            }
            rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_ACCEPTANCES, 200, OfferAcceptanceScenario::acceptedJson);
            rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS, 200,
                    ignored -> fixture("requirements.json").getAsJsonObject("open").toString());
            journalCycle(rails, false);
            check(QuestV2ClientOffers.beginSubmission(token), "client could not submit the preserved offer retry");
            NetworkHandler.handleQuestV2Accept(player, new ServerboundQuestV2AcceptPayload(token, 0));
            await(() -> loader.isV2Player(player.getUUID()) && loader.queue().all().isEmpty()
                    && rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL) == 3, this::retained, 100);
        }

        private void retained() {
            try {
                QuestV2Loader retained = QuestV2Loader.forGameTesting(durableDirectory, new QuestV2Client(rails), sink,
                        (pending, status, reason) -> {}, Set.of(), QuestV2Feature.ServerState.ENABLED);
                sink.loader = retained; QuestV2Runtime.installForGameTesting(server, retained);
                check(retained.cohort(player.getUUID()) == QuestV2Feature.Cohort.RETAINED,
                        "accepted player did not reload as RETAINED after delisting");
                assertLegacyActionsRefused(player, "RETAINED");
                QuestV2ConsumerGameTests.interact(player, giver, 2L);
                helper.runAfterDelay(2, () -> {
                    try { finish(); } catch (Throwable failure) { cleanup(); helper.fail(failure.getMessage()); }
                });
            } catch (Throwable failure) {
                cleanup(); helper.fail(failure.getMessage());
            }
        }

        private void finish() {
            check(rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_OFFERS) == 1, "production INTERACT did not read offers");
            check(rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_ACCEPTANCES) == 1, "accept payload did not enqueue acceptance");
            check(rails.calls(RailsApiUrlResolver.Endpoint.QUEST_INTERACT) == 0,
                    "RETAINED interaction fell through to v1 INTERACT");
            check(sink.offerCounts.equals(List.of(2, 2, 0)),
                    "OFFERS frames did not open, re-enable, then close the preserved session: " + sink.offerCounts);
            check(QuestV2ClientOffers.state() == null, "successful retry did not close the client offer session");
            cleanup(); helper.succeed();
        }

        private void await(Supplier<Boolean> ready, Runnable next, int normalTicks) {
            awaitUntil(ready, next, QuestGameTestTimeout.deadline(normalTicks));
        }

        private void awaitUntil(Supplier<Boolean> ready, Runnable next, long deadline) {
            helper.runAfterDelay(1, () -> {
                if (ready.get()) next.run();
                else if (QuestGameTestTimeout.expired(deadline)) { cleanup(); helper.fail("timed out waiting for v2 production entry"); }
                else awaitUntil(ready, next, deadline);
            });
        }

        private void cleanup() {
            rails.close(); removePlayers(server, player); QuestV2Runtime.remove(server);
            if (priorCredentials.isPresent()) ServerAuthRegistry.installForGameTesting(server, priorCredentials.get());
            else ServerAuthRegistry.clear(server);
        }

        private static String offersJson() {
            return fixture("offers.json").toString();
        }

        private static String acceptedJson(byte[] body) {
            JsonObject request = JsonParser.parseString(new String(body, StandardCharsets.UTF_8)).getAsJsonObject();
            JsonObject response = new JsonObject(); response.addProperty("contract_version", 2);
            response.addProperty("result", "accepted"); response.addProperty("replayed", false);
            response.addProperty("run_public_id", RUN.toString());
            response.addProperty("quest_definition_public_id", request.get("quest_definition_public_id").getAsString());
            response.addProperty("quest_version_public_id", "30000000-0000-4000-8000-000000000001");
            response.addProperty("quest_publication_public_id", "50000000-0000-4000-8000-000000000001");
            response.addProperty("acceptance_replay_identity", request.get("acceptance_replay_identity").getAsString());
            return response.toString();
        }
    }

    private static final class PrerequisiteAcceptanceScenario {
        private final GameTestHelper helper;
        private final MinecraftServer server;
        private final ServerPlayer player;
        private final QuestGiverEntity giver;
        private final LoopbackRails rails;
        private final RecordingSink sink;
        private final QuestV2Loader loader;
        private final Optional<ServerCredentials> priorCredentials;

        private PrerequisiteAcceptanceScenario(GameTestHelper helper) throws Exception {
            this.helper = helper;
            this.server = helper.getLevel().getServer();
            this.player = helper.makeMockServerPlayerInLevel();
            this.giver = helper.spawn(EntityRegistry.QUEST_GIVER.get(), new BlockPos(1, 1, 1));
            giver.setWorldNpcPublicId(UUID.fromString("91000000-0000-4000-8000-000000000006"));
            giver.setQuestGiverApiId("");
            giver.setPersonalName("");
            player.teleportTo(giver.getX() + 1.0D, giver.getY(), giver.getZ());
            this.rails = new LoopbackRails();
            this.sink = new RecordingSink(server, Map.of(player.getUUID(), player));
            this.loader = QuestV2Loader.forGameTesting(Files.createTempDirectory("quest-v2-prerequisite-"),
                    new QuestV2Client(rails), sink, (pending, status, reason) -> {}, Set.of(player.getUUID()),
                    QuestV2Feature.ServerState.ENABLED);
            sink.loader = loader;
            QuestV2Runtime.installForGameTesting(server, loader);
            QuestV2Runtime.setChannelSupportForGameTesting(server, player.getUUID(), true);
            this.priorCredentials = ServerAuthRegistry.credentials(server);
            ServerAuthRegistry.installForGameTesting(server, ServerCredentials.forGameTesting(
                    rails.origin(), UUID.randomUUID(), "quest_v2_prerequisite", true, Set.of(player.getUUID())));
        }

        private void start() {
            check(QuestAuthorityCapabilities.capabilities().getAsJsonArray("tokens").asList().stream()
                            .anyMatch(value -> QuestAuthorityCapabilities.PREREQUISITE_SUCCESS
                                    .equals(value.getAsString())),
                    "the supporting build did not declare prerequisite:success:1");
            List<String> clientFields = java.util.Arrays.stream(
                            ServerboundQuestV2AcceptPayload.class.getRecordComponents())
                    .map(java.lang.reflect.RecordComponent::getName).toList();
            check(clientFields.equals(List.of("token", "index")),
                    "the client acceptance intent gained a capability claim: " + clientFields);
            rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL, 200, ignored -> emptyJournal());
            productionLogin(player);
            await(() -> loader.journal(player.getUUID()) != null, this::readOmittedOffers, 100);
        }

        private void readOmittedOffers() {
            rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_OFFERS, 200,
                    ignored -> "{\"contract_version\":2,\"offers\":[]}");
            interact(player, giver, 31L);
            await(() -> sink.offerTokens.size() == 1, this::rejectClaimAgainstOmission, 100);
        }

        private void rejectClaimAgainstOmission() {
            NetworkHandler.handleQuestV2Accept(player,
                    new ServerboundQuestV2AcceptPayload(sink.offerTokens.getLast(), 0));
            check(rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_ACCEPTANCES) == 0,
                    "a client intent manufactured an acceptance for an omitted prerequisite offer");
            rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_OFFERS, 200,
                    ignored -> OfferAcceptanceScenario.offersJson());
            interact(player, giver, 32L);
            await(() -> sink.offerTokens.size() == 2, this::refuseUnmetRace, 100);
        }

        private void refuseUnmetRace() {
            JsonObject unmet = revisionSixFixture("prerequisite_acceptance.json").getAsJsonObject("unmet");
            rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_ACCEPTANCES,
                    unmet.get("http_status").getAsInt(),
                    ignored -> unmet.getAsJsonObject("response").toString());
            NetworkHandler.handleQuestV2Accept(player,
                    new ServerboundQuestV2AcceptPayload(sink.offerTokens.getLast(), 0));
            await(() -> rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_ACCEPTANCES) == 1
                    && loader.queue().all().isEmpty(), this::readSatisfiedOffer, 100);
        }

        private void readSatisfiedOffer() {
            check(sink.messages.contains(
                            "You need to complete other quests before you can accept that quest."),
                    "the fixture refusal did not give prerequisite guidance: " + sink.messages);
            check(loader.queue().all().isEmpty(), "the prerequisite refusal was not retired");
            check(loader.queue().all().stream().noneMatch(QuestV2QueueStore.Pending::held),
                    "the prerequisite refusal was held");
            check(!loader.isV2Player(player.getUUID()),
                    "the prerequisite refusal created local accepted-run state");
            rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_OFFERS, 200,
                    ignored -> OfferAcceptanceScenario.offersJson());
            interact(player, giver, 33L);
            // The refused acceptance closed its consumed session with an empty OFFERS frame;
            // wait for the following interaction's newly minted session, not that closure.
            await(() -> sink.offerTokens.size() == 4 && sink.offerCounts.getLast() == 2,
                    this::acceptSatisfiedOffer, 100);
        }

        private void acceptSatisfiedOffer() {
            rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_ACCEPTANCES, 200,
                    OfferAcceptanceScenario::acceptedJson);
            rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS, 200,
                    ignored -> fixture("requirements.json").getAsJsonObject("open").toString());
            journalCycle(rails, false);
            NetworkHandler.handleQuestV2Accept(player,
                    new ServerboundQuestV2AcceptPayload(sink.offerTokens.getLast(), 0));
            await(() -> loader.isV2Player(player.getUUID()) && loader.queue().all().isEmpty()
                            && sink.messages.contains("Quest accepted.")
                            && !loader.activeRequirements(player.getUUID()).isEmpty()
                            && rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL) == 3,
                    this::finish, 200);
        }

        private void finish() {
            check(rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_OFFERS) == 3,
                    "prerequisite scenario did not perform omitted, refused and satisfied offer reads");
            check(rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_ACCEPTANCES) == 2,
                    "only the raced refusal and satisfied offer may reach acceptance");
            check(sink.offThreadCalls == 0, "prerequisite completion escaped the server thread");
            cleanup();
            helper.succeed();
        }

        private void await(Supplier<Boolean> ready, Runnable next, int normalTicks) {
            awaitUntil(ready, next, QuestGameTestTimeout.deadline(normalTicks));
        }

        private void awaitUntil(Supplier<Boolean> ready, Runnable next, long deadline) {
            helper.runAfterDelay(1, () -> {
                if (ready.get()) next.run();
                else if (QuestGameTestTimeout.expired(deadline)) {
                    cleanup();
                    helper.fail("timed out waiting for prerequisite scenario; offers="
                            + rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_OFFERS) + " acceptances="
                            + rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_ACCEPTANCES)
                            + " messages=" + sink.messages);
                } else awaitUntil(ready, next, deadline);
            });
        }

        private void cleanup() {
            rails.close();
            removePlayers(server, player);
            QuestV2Runtime.remove(server);
            QuestV2ClientOffers.clear();
            if (priorCredentials.isPresent()) ServerAuthRegistry.installForGameTesting(server, priorCredentials.get());
            else ServerAuthRegistry.clear(server);
        }
    }

    private static final class StructuralFallbackScenario {
        private final GameTestHelper helper;
        private final MinecraftServer server;
        private final LoopbackRails rails;
        private final ServerPlayer player;
        private final RecordingSink sink;
        private final QuestV2Loader loader;
        private final Optional<ServerCredentials> priorCredentials;

        StructuralFallbackScenario(GameTestHelper helper) throws Exception {
            this.helper = helper;
            this.server = helper.getLevel().getServer();
            this.rails = new LoopbackRails();
            this.player = helper.makeMockServerPlayerInLevel();
            this.sink = new RecordingSink(server, Map.of(player.getUUID(), player));
            this.loader = QuestV2Loader.forGameTesting(Files.createTempDirectory("quest-v2-structural-fallback-"),
                    new QuestV2Client(rails), sink, (pending, status, reason) -> {}, Set.of(player.getUUID()),
                    QuestV2Feature.ServerState.ENABLED);
            sink.loader = loader;
            QuestV2Runtime.installForGameTesting(server, loader);
            QuestV2Runtime.setChannelSupportForGameTesting(server, player.getUUID(), true);
            QuestV2ClientJournal.unknown();
            this.priorCredentials = ServerAuthRegistry.credentials(server);
            ServerAuthRegistry.installForGameTesting(server, ServerCredentials.forGameTesting(
                    rails.origin(), UUID.randomUUID(), "quest_v2_structural_fallback", true,
                    Set.of(player.getUUID())));
        }

        void start() {
            JsonObject page = revision3Page();
            JsonObject formatOne = fixture("client_projection.json").getAsJsonObject("cases")
                    .getAsJsonObject("format_1");
            check(page.getAsJsonArray("runs").get(1).equals(formatOne),
                    "revision-3 journal second run no longer matches format_1");
            page.getAsJsonArray("runs").remove(0);
            rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL, 200, ignored -> page.toString());
            rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS, 200,
                    ignored -> structuralRequirements().toString());
            productionLogin(player);
            await(() -> loader.journal(player.getUUID()) != null
                            && QuestV2ClientJournal.runs() != null
                            && QuestV2ClientJournal.runs().size() == 1,
                    this::assertStructuralFallback, 400);
        }

        private JsonObject structuralRequirements() {
            JsonObject result = fixture("requirements.json").getAsJsonObject("open").deepCopy();
            result.addProperty("run_public_id", "40000000-0000-4000-8000-000000000002");
            result.addProperty("node_public_id", "50000000-0000-4000-8000-000000000002");
            var source = result.getAsJsonArray("objectives");
            JsonObject grouped = source.get(2).getAsJsonObject().deepCopy();
            grouped.addProperty("public_id", "70000000-0000-4000-8000-000000000003");
            grouped.addProperty("quantity", 3);
            grouped.addProperty("complete", false);
            JsonObject ungrouped = source.get(0).getAsJsonObject().deepCopy();
            ungrouped.addProperty("public_id", "70000000-0000-4000-8000-000000000004");
            ungrouped.addProperty("quantity", 1);
            var objectives = new com.google.gson.JsonArray();
            objectives.add(grouped);
            objectives.add(ungrouped);
            result.add("objectives", objectives);
            return result;
        }

        private void assertStructuralFallback() {
            List<QuestV2Models.Projection> journal = loader.journal(player.getUUID());
            check(journal.size() == 1, "revision-3 structural run was removed from the loopback journal");
            QuestV2Models.Projection structural = journal.getFirst();
            check(structural.questTitle() == null && structural.questSummary() == null,
                    "format_1 supplied authored quest text");
            check(structural.currentPosition().objectiveGroups().size() == 1
                            && structural.currentPosition().objectiveGroups().getFirst().objectives().size() == 1
                            && structural.currentPosition().objectiveGroups().getFirst().objectives().getFirst().label() == null,
                    "format_1 grouped objective was not retained structurally");
            check(structural.currentPosition().objectives().size() == 1
                            && structural.currentPosition().objectives().getFirst().label() == null,
                    "format_1 ungrouped objective was not retained structurally");
            check(structural.currentPosition().choices().size() == 1
                            && structural.currentPosition().choices().getFirst().label() == null,
                    "format_1 choice was not retained structurally");
            List<String> lines = QuestV2JournalPresentation.lines();
            check(lines.contains("    1/3") && lines.contains("  required 0/1")
                            && lines.contains("Choice 80000000-0000-4000-8000-000000000020"),
                    "format_1 grouped, ungrouped or choice structure did not reach the client presentation");
            cleanup();
            helper.succeed();
        }

        private void await(Supplier<Boolean> ready, Runnable next, int normalTicks) {
            awaitUntil(ready, next, QuestGameTestTimeout.deadline(normalTicks));
        }

        private void awaitUntil(Supplier<Boolean> ready, Runnable next, long deadline) {
            helper.runAfterDelay(1, () -> guarded(() -> {
                if (ready.get()) next.run();
                else if (QuestGameTestTimeout.expired(deadline)) helper.fail("timed out waiting for revision-3 format_1 journal");
                else awaitUntil(ready, next, deadline);
            }));
        }

        private void guarded(Runnable action) {
            try {
                action.run();
            } catch (Throwable failure) {
                cleanup();
                helper.fail(failure.getMessage());
            }
        }

        private void cleanup() {
            rails.close();
            removePlayers(server, player);
            QuestV2Runtime.remove(server);
            QuestV2ClientJournal.unknown();
            if (priorCredentials.isPresent()) ServerAuthRegistry.installForGameTesting(server, priorCredentials.get());
            else ServerAuthRegistry.clear(server);
        }
    }

    private static final class MatrixScenario {
        private final GameTestHelper helper;
        private final MinecraftServer server;
        private final LoopbackRails rails;
        private final RecordingSink sink;
        private final QuestV2Loader loader;
        private final ServerPlayer firstPlayer;
        private final ServerPlayer secondPlayer;
        private final ServerPlayer lockedPlayer;
        private final QuestGiverEntity giver;
        private final UUID first;
        private final UUID second;
        private final List<String> removals = new ArrayList<>();
        private int commandCalls;
        private int expectedJournalCalls;
        private List<QuestV2Models.Projection> beforeChoiceUnavailable;
        private String stage = "initial journals";

        MatrixScenario(GameTestHelper helper) throws Exception {
            this.helper = helper;
            this.server = helper.getLevel().getServer();
            this.rails = new LoopbackRails();
            this.firstPlayer = helper.makeMockServerPlayerInLevel();
            this.secondPlayer = helper.makeMockServerPlayerInLevel();
            this.lockedPlayer = helper.makeMockServerPlayerInLevel();
            this.giver = helper.spawn(EntityRegistry.QUEST_GIVER.get(), new BlockPos(1, 1, 1));
            giver.setWorldNpcPublicId(UUID.fromString("91000000-0000-4000-8000-000000000007"));
            giver.setQuestGiverApiId("matrix-giver");
            firstPlayer.teleportTo(giver.getX() + 1.0D, giver.getY(), giver.getZ());
            this.first = firstPlayer.getUUID(); this.second = secondPlayer.getUUID();
            this.sink = new RecordingSink(server, Map.of(first, firstPlayer, second, secondPlayer,
                    lockedPlayer.getUUID(), lockedPlayer));
            this.loader = QuestV2Loader.forGameTesting(Files.createTempDirectory("quest-v2-matrix-"),
                    new QuestV2Client(rails), sink,
                    (pending, status, reason) -> removals.add(status + ":" + reason),
                    Set.of(first, second, lockedPlayer.getUUID()), QuestV2Feature.ServerState.ENABLED);
            this.sink.loader = loader;
            QuestV2Runtime.installForGameTesting(server, loader);
            QuestV2Runtime.setChannelSupportForGameTesting(server, first, true);
            QuestV2Runtime.setChannelSupportForGameTesting(server, second, true);
            QuestV2Runtime.setChannelSupportForGameTesting(server, lockedPlayer.getUUID(), true);
            QuestV2ClientJournal.unknown();
        }

        void start() {
            journalCycle(rails, false);
            productionLogin(firstPlayer);
            await(() -> loader.journal(first) != null, this::loginSecondPlayer, 800);
        }

        private void loginSecondPlayer() {
            stage = "second journal";
            journalCycle(rails, false);
            productionLogin(secondPlayer);
            await(() -> loader.journal(second) != null, () -> {
                check(loader.journal(first).size() == 1 && loader.journal(second).size() == 1,
                        "two players did not retain independent journals");
                QuestV2Models.Projection authored = loader.journal(first).getFirst();
                check("The Bell at Dawn".equals(authored.questTitle())
                                && "Ring the old bell before sunrise.".equals(authored.questSummary()),
                        "authored quest title and summary were not retained");
                check(authored.currentPosition().objectiveGroups().getFirst().objectives().getFirst().label()
                                .equals("Find the bell rope")
                                && authored.currentPosition().objectives().getFirst().label().equals("Wait for dawn")
                                && authored.currentPosition().choices().getFirst().label().equals("Ring the bell"),
                        "grouped, ungrouped or choice text was not retained");
                check(sink.journalPlayers.containsAll(List.of(first, second)), "both players were not sent a journal");
                check(rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS) == 2,
                        "requirements were not read for both open runs");
                lockedChoice();
            }, 800);
        }

        private void lockedChoice() throws Exception {
            stage = "locked journal";
            journalCycle(rails, true);
            productionLogin(lockedPlayer);
            await(() -> loader.journal(lockedPlayer.getUUID()) != null, () -> {
                int before = rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS);
                NetworkHandler.handleQuestV2Choose(lockedPlayer, new ServerboundQuestV2ChoosePayload(RUN, CHOICE));
                check(rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS) == before,
                        "locked choice reached loopback Rails");
                staleRevision();
            }, 800);
        }

        private void staleRevision() throws Exception {
            stage = "stale revision";
            rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS, 409,
                    request -> correlatedRefusal(commandReplay().getAsJsonObject("conflict_response"),
                            request, "stale_revision"));
            journalCycle(rails, false);
            expectedJournalCalls = rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL) + 2;
            commandCalls = rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS);
            NetworkHandler.handleQuestV2Choose(firstPlayer, new ServerboundQuestV2ChoosePayload(RUN, CHOICE));
            await(() -> rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS) == commandCalls + 1
                    && rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL) == expectedJournalCalls
                    && loader.queue().all().isEmpty(), this::afterStale, 800);
        }

        private void afterStale() throws Exception {
            stage = "choice unavailable";
            check(sink.messages.stream().anyMatch(value -> value.contains("refreshed")), "stale_revision did not tell the player");
            beforeChoiceUnavailable = loader.journal(first);
            JsonObject fixtureResponse = commandRefusals().getAsJsonArray("cases").get(0)
                    .getAsJsonObject().getAsJsonObject("response");
            rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS, 422,
                    request -> correlatedRefusal(fixtureResponse, request, "choice_unavailable"));
            journalCycle(rails, false);
            expectedJournalCalls = rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL) + 2;
            commandCalls = rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS);
            NetworkHandler.handleQuestV2Choose(firstPlayer, new ServerboundQuestV2ChoosePayload(RUN, CHOICE));
            await(() -> rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS) == commandCalls + 1
                    && rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL) == expectedJournalCalls
                    && loader.queue().all().isEmpty(), this::afterChoiceUnavailable, 800);
        }

        private void afterChoiceUnavailable() throws Exception {
            stage = "offers";
            check(sink.messages.stream().anyMatch(value -> value.contains("no longer available")),
                    "choice_unavailable did not tell the player");
            check(beforeChoiceUnavailable.equals(loader.journal(first)), "choice_unavailable changed local quest state");
            check(removals.contains("422:choice_unavailable"), "choice_unavailable queue removal was not logged");
            rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_OFFERS, 200,
                    ignored -> OfferAcceptanceScenario.offersJson());
            interact(firstPlayer, giver, 41L);
            await(() -> !sink.offerTokens.isEmpty(), this::unsupportedWithOpenOffer, 800);
        }

        private void unsupportedWithOpenOffer() {
            stage = "unsupported capability";
            JsonObject revoked = capabilityMatrix().getAsJsonObject("refusal");
            rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS, 422,
                    request -> correlatedRefusal(revoked, request, "unsupported_capability"));
            commandCalls = rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS);
            NetworkHandler.handleQuestV2Choose(firstPlayer, new ServerboundQuestV2ChoosePayload(RUN, CHOICE));
            await(() -> rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS) == commandCalls + 1
                    && loader.queue().all().isEmpty(), this::afterUnsupported, 800);
        }

        private void afterUnsupported() throws Exception {
            NetworkHandler.handleQuestV2Accept(firstPlayer,
                    new ServerboundQuestV2AcceptPayload(sink.offerTokens.getLast(), 0));
            check(rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_ACCEPTANCES) == 0,
                    "unsupported_capability left its open offer token usable");
            replayAndTerminal();
        }

        private void replayAndTerminal() throws Exception {
            stage = "replay and terminal";
            check(sink.messages.stream().filter("That choice is no longer available."::equals).count() == 1,
                    "unsupported_capability was handled as choice_unavailable");
            rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS, 200,
                    request -> correlatedSuccess(commandReplay().getAsJsonObject("replay_response"), request));
            rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS, 200,
                    ignored -> fixture("requirements.json").getAsJsonObject("terminal").toString());
            rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL, 200, ignored -> emptyJournal());
            expectedJournalCalls = rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL) + 1;
            commandCalls = rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS);
            NetworkHandler.handleQuestV2Choose(firstPlayer, new ServerboundQuestV2ChoosePayload(RUN, CHOICE));
            await(() -> rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS) == commandCalls + 1
                    && rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL) == expectedJournalCalls
                    && loader.queue().all().isEmpty() && sink.notices.size() == 1
                    && loader.journal(first) != null && loader.journal(first).isEmpty(),
                    this::finish, 800);
        }

        private void finish() {
            check(loader.journal(first).isEmpty(), "terminal run remained in the client journal");
            check(JsonParser.parseString(sink.journals.getLast()).getAsJsonObject()
                            .getAsJsonArray("runs").isEmpty(),
                    "terminal run remained in the journal sent to the client");
            check(sink.notices.size() == 1, "terminal notice was not relayed exactly once");
            check(QuestV2ClientJournal.runs() != null && QuestV2ClientJournal.runs().isEmpty(),
                    "actual client journal state retained the terminal run");
            check(QuestV2JournalPresentation.lines().contains("Outcome: success"),
                    "actual client presentation did not expose the terminal outcome");
            check(sink.offThreadCalls == 0, "HTTP completion touched player/network state off the server thread");
            cleanup(); helper.succeed();
        }

        private void await(Supplier<Boolean> ready, ThrowingRunnable next, int normalTicks) {
            awaitUntil(ready, next, QuestGameTestTimeout.deadline(normalTicks));
        }

        private void awaitUntil(Supplier<Boolean> ready, ThrowingRunnable next, long deadline) {
            helper.runAfterDelay(1, () -> guarded(() -> {
                if (ready.get()) helper.runAfterDelay(1, () -> guarded(next));
                else if (QuestGameTestTimeout.expired(deadline)) helper.fail("timed out waiting for loopback Rails completion stage=" + stage
                        + " journal=" + rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL)
                        + " requirements=" + rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS)
                        + " commands=" + rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS)
                        + " offers=" + rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_OFFERS)
                        + " messages=" + sink.messages);
                else awaitUntil(ready, next, deadline);
            }));
        }

        private void guarded(ThrowingRunnable action) {
            try { action.run(); }
            catch (Throwable failure) { cleanup(); helper.fail(failure.getMessage()); }
        }

        private void cleanup() {
            QuestV2ClientJournal.unknown(); rails.close(); removePlayers(server, firstPlayer, secondPlayer, lockedPlayer);
            QuestV2Runtime.remove(server);
        }
    }

    private static final class RestartScenario {
        private final GameTestHelper helper;
        private final MinecraftServer server;
        private final LoopbackRails rails;
        private final RecordingSink sink;
        private final Path durableDirectory;
        private final ServerPlayer serverPlayer;
        private final UUID player;
        private final QuestV2Loader first;
        private final QuestGiverEntity giver;
        private final Optional<ServerCredentials> priorCredentials;
        private String stage = "initial journal";

        RestartScenario(GameTestHelper helper) throws Exception {
            this.helper = helper; this.server = helper.getLevel().getServer(); this.rails = new LoopbackRails();
            this.serverPlayer = helper.makeMockServerPlayerInLevel(); this.player = serverPlayer.getUUID();
            this.giver = helper.spawn(EntityRegistry.QUEST_GIVER.get(), new BlockPos(1, 1, 1));
            giver.setQuestGiverApiId("restart-giver");
            serverPlayer.teleportTo(giver.getX() + 1.0D, giver.getY(), giver.getZ());
            this.sink = new RecordingSink(server, Map.of(player, serverPlayer));
            this.durableDirectory = Files.createTempDirectory("quest-v2-restart-");
            this.first = QuestV2Loader.forGameTesting(durableDirectory, new QuestV2Client(rails), sink,
                    (pending, status, reason) -> {}, Set.of(player), QuestV2Feature.ServerState.ENABLED);
            this.sink.loader = first;
            QuestV2Runtime.installForGameTesting(server, first);
            QuestV2Runtime.setChannelSupportForGameTesting(server, player, true);
            this.priorCredentials = ServerAuthRegistry.credentials(server);
            ServerAuthRegistry.installForGameTesting(server, ServerCredentials.forGameTesting(
                    rails.origin(), UUID.randomUUID(), "quest_v2_restart", true, Set.of(player)));
        }

        void start() {
            journalCycle(rails, false);
            rails.hold(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS);
            productionLogin(serverPlayer);
            await(() -> first.journal(player) != null, () -> {
                NetworkHandler.handleQuestV2Choose(serverPlayer, new ServerboundQuestV2ChoosePayload(RUN, CHOICE));
                await(() -> rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS) == 1,
                        this::restart, 800);
            }, 800);
        }

        private void restart() {
            stage = "held command failure";
            QuestV2QueueStore.Pending durable = first.queue().all().getFirst();
            rails.release(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS, 503, ignored -> "");
            await(() -> first.queue().all().getFirst().attempts() == 1,
                    () -> suspendAndRestart(durable), 800);
        }

        private void suspendAndRestart(QuestV2QueueStore.Pending durable) throws Exception {
            stage = "enabled restart";
            rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS, 200,
                    request -> correlatedSuccess(commandReplay().getAsJsonObject("replay_response"), request));
            rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS, 200,
                    ignored -> fixture("requirements.json").getAsJsonObject("open").toString());
            journalCycle(rails, false);
            // The login refresh and the successful durable-command refresh may coalesce or
            // execute separately. Supply both complete fixture cycles so either legal ordering
            // exercises the same production behavior without stranding an HTTP exchange.
            journalCycle(rails, false);
            QuestEventHandlers.onQuestV2Logout(new PlayerEvent.PlayerLoggedOutEvent(serverPlayer));
            QuestV2Loader suspended = QuestV2Loader.forGameTesting(durableDirectory, new QuestV2Client(rails), sink,
                    (pending, status, reason) -> {}, Set.of(player), QuestV2Feature.ServerState.SUSPENDED);
            sink.loader = suspended;
            QuestV2Runtime.installForGameTesting(server, suspended);
            QuestV2Runtime.setChannelSupportForGameTesting(server, player, true);
            productionLogin(serverPlayer);
            check(suspended.queue().all().size() == 1
                            && suspended.queue().all().getFirst().replayIdentity().equals(durable.replayIdentity()),
                    "SUSPENDED did not preserve the queued identity");
            check(rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS) == 1,
                    "SUSPENDED retried a queued write");
            check(sink.suspendedModes.contains(true), "SUSPENDED did not publish its client mode");
            assertLegacyActionsRefused(serverPlayer, "SUSPENDED RETAINED");
            interact(serverPlayer, giver, 31L);
            check(rails.calls(RailsApiUrlResolver.Endpoint.QUEST_INTERACT) == 0,
                    "SUSPENDED interaction fell through to v1");
            QuestV2Loader restarted = QuestV2Loader.forGameTesting(durableDirectory, new QuestV2Client(rails), sink,
                    (pending, status, reason) -> {}, Set.of(), QuestV2Feature.ServerState.ENABLED);
            sink.loader = restarted;
            QuestV2Runtime.installForGameTesting(server, restarted);
            QuestV2Runtime.setChannelSupportForGameTesting(server, player, true);
            productionLogin(serverPlayer);
            await(() -> rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS) == 2
                    && rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL) >= 4
                    && rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS) >= 3
                    && restarted.queue().all().isEmpty(), () -> finish(durable), 800);
        }

        private void finish(QuestV2QueueStore.Pending durable) {
            List<byte[]> commandBodies = rails.bodies(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS);
            check(commandBodies.size() == 2, "restart did not make exactly two command attempts");
            check(java.util.Arrays.equals(commandBodies.get(0), commandBodies.get(1)),
                    "restart changed the durable command body");
            JsonObject body = JsonParser.parseString(new String(commandBodies.get(1), StandardCharsets.UTF_8)).getAsJsonObject();
            check(body.get("command_replay_identity").getAsString().equals(durable.replayIdentity().toString()),
                    "restart changed command_replay_identity");
            check(sink.offThreadCalls == 0, "restart completion escaped the server thread");
            cleanup(); helper.succeed();
        }

        private void await(Supplier<Boolean> ready, ThrowingRunnable next, int normalTicks) {
            awaitUntil(ready, next, QuestGameTestTimeout.deadline(normalTicks));
        }

        private void awaitUntil(Supplier<Boolean> ready, ThrowingRunnable next, long deadline) {
            helper.runAfterDelay(1, () -> guarded(() -> {
                if (ready.get()) helper.runAfterDelay(1, () -> guarded(next));
                else if (QuestGameTestTimeout.expired(deadline)) helper.fail("timed out waiting for restart loopback completion stage=" + stage
                        + " journal=" + rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL)
                        + " requirements=" + rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS)
                        + " commands=" + rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS)
                        + " queue=" + first.queue().all().size() + " messages=" + sink.messages);
                else awaitUntil(ready, next, deadline);
            }));
        }

        private void guarded(ThrowingRunnable action) {
            try { action.run(); }
            catch (Throwable failure) { cleanup(); helper.fail(failure.getMessage()); }
        }

        private void cleanup() {
            rails.close(); removePlayers(server, serverPlayer); QuestV2Runtime.remove(server);
            if (priorCredentials.isPresent()) ServerAuthRegistry.installForGameTesting(server, priorCredentials.get());
            else ServerAuthRegistry.clear(server);
        }
    }

    private static final class HeldRestartScenario {
        private final GameTestHelper helper;
        private final MinecraftServer server;
        private final LoopbackRails rails;
        private final RecordingSink sink;
        private final Path durableDirectory;
        private final ServerPlayer serverPlayer;
        private final UUID player;
        private final QuestV2Loader first;
        private final Optional<ServerCredentials> priorCredentials;
        private String stage = "initial journal";

        HeldRestartScenario(GameTestHelper helper) throws Exception {
            this.helper = helper; this.server = helper.getLevel().getServer(); this.rails = new LoopbackRails();
            this.serverPlayer = helper.makeMockServerPlayerInLevel(); this.player = serverPlayer.getUUID();
            this.sink = new RecordingSink(server, Map.of(player, serverPlayer));
            this.durableDirectory = Files.createTempDirectory("quest-v2-held-restart-");
            this.first = QuestV2Loader.forGameTesting(durableDirectory, new QuestV2Client(rails), sink,
                    (pending, status, reason) -> {}, Set.of(player), QuestV2Feature.ServerState.ENABLED);
            sink.loader = first;
            QuestV2Runtime.installForGameTesting(server, first);
            QuestV2Runtime.setChannelSupportForGameTesting(server, player, true);
            this.priorCredentials = ServerAuthRegistry.credentials(server);
            ServerAuthRegistry.installForGameTesting(server, ServerCredentials.forGameTesting(
                    rails.origin(), UUID.randomUUID(), "quest_v2_held_restart", true, Set.of(player)));
        }

        void start() {
            journalCycle(rails, false);
            rails.hold(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS);
            productionLogin(serverPlayer);
            await(() -> first.journal(player) != null, () -> {
                NetworkHandler.handleQuestV2Choose(serverPlayer,
                        new ServerboundQuestV2ChoosePayload(RUN, CHOICE));
                await(() -> rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS) == 1,
                        this::malform, 400);
            }, 400);
        }

        private void malform() {
            stage = "durable hold";
            rails.release(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS, 200, ignored -> "{}");
            await(() -> first.queue().all().size() == 1 && first.queue().all().getFirst().held(),
                    this::restart, 400);
        }

        private void restart() throws Exception {
            stage = "restart suppression";
            QuestV2QueueStore.Pending held = first.queue().all().getFirst();
            byte[] exactBody = held.body(); UUID exactIdentity = held.replayIdentity();
            check(sink.messages.contains("A quest request could not be confirmed and is waiting for review."),
                    "the held operation did not tell the player");
            QuestEventHandlers.onQuestV2Logout(new PlayerEvent.PlayerLoggedOutEvent(serverPlayer));
            journalCycle(rails, false);
            QuestV2Loader restarted = QuestV2Loader.forGameTesting(durableDirectory,
                    new QuestV2Client(rails), sink, (pending, status, reason) -> {}, Set.of(),
                    QuestV2Feature.ServerState.ENABLED);
            sink.loader = restarted;
            QuestV2Runtime.installForGameTesting(server, restarted);
            QuestV2Runtime.setChannelSupportForGameTesting(server, player, true);
            productionLogin(serverPlayer);
            for (int tick = 0; tick < 10; tick++) restarted.maintain(server, player);
            helper.runAfterDelay(20, () -> guarded(() -> {
                check(rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS) == 1,
                        "restart or maintenance resent a held operation");
                check(restarted.queue().all().size() == 1 && restarted.queue().all().getFirst().held(),
                        "restart did not retain the durable hold");
                check(java.util.Arrays.equals(exactBody, restarted.queue().all().getFirst().body()),
                        "holding changed the request bytes");
                check(exactIdentity.equals(restarted.queue().all().getFirst().replayIdentity()),
                        "holding changed the replay identity");
                cleanup(); helper.succeed();
            }));
        }

        private void await(Supplier<Boolean> ready, ThrowingRunnable next, int normalTicks) {
            awaitUntil(ready, next, QuestGameTestTimeout.deadline(normalTicks));
        }

        private void awaitUntil(Supplier<Boolean> ready, ThrowingRunnable next, long deadline) {
            helper.runAfterDelay(1, () -> guarded(() -> {
                if (ready.get()) helper.runAfterDelay(1, () -> guarded(next));
                else if (QuestGameTestTimeout.expired(deadline)) helper.fail("timed out waiting for held restart stage=" + stage
                        + " commands=" + rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS)
                        + " queue=" + first.queue().all().size());
                else awaitUntil(ready, next, deadline);
            }));
        }

        private void guarded(ThrowingRunnable action) {
            try { action.run(); }
            catch (Throwable failure) { cleanup(); helper.fail(failure.getMessage()); }
        }

        private void cleanup() {
            rails.close(); removePlayers(server, serverPlayer); QuestV2Runtime.remove(server);
            if (priorCredentials.isPresent()) ServerAuthRegistry.installForGameTesting(server, priorCredentials.get());
            else ServerAuthRegistry.clear(server);
        }
    }

    private static void journalCycle(LoopbackRails rails, boolean locked) {
        JsonObject first = revision3FirstRunPage();
        first.addProperty("next_cursor", "opaque-page-2");
        if (locked) first.getAsJsonArray("runs").get(0).getAsJsonObject()
                .getAsJsonObject("current_position").getAsJsonArray("choices")
                .get(0).getAsJsonObject().addProperty("locked", true);
        rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL, 200, ignored -> first.toString());
        rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL, 200, ignored -> emptyJournal());
        rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS, 200,
                ignored -> fixture("requirements.json").getAsJsonObject("open").toString());
    }

    static ServerPlayer playerBy(QuestGiverEntity giver, GameTestHelper helper) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.teleportTo(giver.getX() + 1.0D, giver.getY(), giver.getZ());
        return player;
    }

    static void removePlayers(MinecraftServer server, ServerPlayer... players) {
        for (ServerPlayer player : players) {
            if (server.getPlayerList().getPlayer(player.getUUID()) == player) server.getPlayerList().remove(player);
        }
    }

    private static long regularFileCount(Path directory) throws IOException {
        if (!Files.exists(directory)) return 0L;
        try (var paths = Files.walk(directory)) { return paths.filter(Files::isRegularFile).count(); }
    }

    static void interact(ServerPlayer player, QuestGiverEntity giver, long requestId) {
        QuestProxyService.handle(player, new QuestActionC2SPayload(requestId,
                QuestActionC2SPayload.Action.INTERACT, 0L, "", giver.getId(), giver.getUUID(),
                UUID.randomUUID().toString()));
    }

    private static void legacyAction(ServerPlayer player, QuestActionC2SPayload.Action action, String argument) {
        QuestProxyService.handle(player, new QuestActionC2SPayload(100L + action.ordinal(), action,
                77L, argument, -1, new UUID(0L, 0L), UUID.randomUUID().toString()));
    }

    static void assertLegacyActionsRefused(ServerPlayer player, String state) {
        ServerQuestTable.replaceFromBootstrap(player, List.of());
        legacyAction(player, QuestActionC2SPayload.Action.START, "");
        legacyAction(player, QuestActionC2SPayload.Action.TRIGGER, "objective");
        legacyAction(player, QuestActionC2SPayload.Action.CHOOSE, "choice");
        legacyAction(player, QuestActionC2SPayload.Action.ABANDON, "");
        ServerQuestService.quitQuest(player, "legacy-state-must-not-change");
        check(ServerQuestTable.journalSize(player.getUUID()) == 0,
                state + " v1 action changed the legacy journal");
    }

    private static String correlatedRefusal(JsonObject fixture, byte[] requestBody, String reason) {
        JsonObject request = JsonParser.parseString(new String(requestBody, StandardCharsets.UTF_8)).getAsJsonObject();
        JsonObject response = fixture.deepCopy();
        response.addProperty("run_public_id", request.get("run_public_id").getAsString());
        response.addProperty("request_uuid", request.get("request_uuid").getAsString());
        response.addProperty("reason", reason);
        return response.toString();
    }

    private static String correlatedSuccess(JsonObject fixture, byte[] requestBody) {
        JsonObject request = JsonParser.parseString(new String(requestBody, StandardCharsets.UTF_8)).getAsJsonObject();
        JsonObject response = fixture.deepCopy();
        response.addProperty("run_public_id", request.get("run_public_id").getAsString());
        response.addProperty("command_replay_identity", request.get("command_replay_identity").getAsString());
        response.addProperty("request_uuid", request.get("request_uuid").getAsString());
        response.addProperty("original_request_uuid", request.get("request_uuid").getAsString());
        return response.toString();
    }

    private static String emptyJournal() {
        JsonObject root = new JsonObject(); root.addProperty("contract_version", 2);
        root.add("runs", new com.google.gson.JsonArray()); root.add("next_cursor", JsonNull.INSTANCE);
        return root.toString();
    }

    private static String onePageJournal() {
        JsonObject root = revision3FirstRunPage();
        root.add("next_cursor", JsonNull.INSTANCE);
        return root.toString();
    }

    private static JsonObject revision3Page() {
        return fixture("journal.json").getAsJsonArray("pages").get(0).getAsJsonObject().deepCopy();
    }

    private static JsonObject revision3FirstRunPage() {
        JsonObject page = revision3Page();
        while (page.getAsJsonArray("runs").size() > 1) page.getAsJsonArray("runs").remove(1);
        return page;
    }
    private static JsonObject commandReplay() { return fixture("command_replay.json"); }
    private static JsonObject commandRefusals() { return fixture("command_refusals.json"); }
    private static JsonObject capabilityMatrix() { return fixture("capability_matrix.json"); }

    static JsonObject fixture(String name) {
        return fixture("v2-r3", name);
    }

    private static JsonObject revisionSixFixture(String name) {
        return fixture("v2-r6", name);
    }

    static JsonObject fixture(String revision, String name) {
        String path = "/quest_platform_contract/" + revision + "/" + name;
        try (InputStream stream = QuestV2ConsumerGameTests.class.getResourceAsStream(path)) {
            if (stream != null) {
                return JsonParser.parseString(new String(stream.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
            }
        } catch (IOException failure) {
            throw new IllegalStateException("unable to read released fixture " + path, failure);
        }
        Path current = Path.of("").toAbsolutePath();
        for (int depth = 0; depth < 6 && current != null; depth++, current = current.getParent()) {
            Path candidate = current.resolve("src/test/resources/quest_platform_contract")
                    .resolve(revision).resolve(name);
            if (Files.isRegularFile(candidate)) {
                try {
                    return JsonParser.parseString(Files.readString(candidate, StandardCharsets.UTF_8)).getAsJsonObject();
                } catch (IOException failure) {
                    throw new IllegalStateException("unable to read released fixture " + candidate, failure);
                }
            }
        }
        throw new IllegalStateException("missing released fixture " + path);
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new GameTestAssertException(message);
    }

    @FunctionalInterface private interface ThrowingRunnable { void run() throws Exception; }

    static final class RecordingSink implements QuestV2Loader.ClientSink {
        private final MinecraftServer server;
        private final Map<UUID, ServerPlayer> players;
        QuestV2Loader loader;
        final List<String> messages = new ArrayList<>(), notices = new ArrayList<>(), journals = new ArrayList<>();
        final List<UUID> journalPlayers = new ArrayList<>(), helloPlayers = new ArrayList<>();
        final List<UUID> offerTokens = new ArrayList<>();
        final List<Integer> offerCounts = new ArrayList<>();
        final List<Boolean> suspendedModes = new ArrayList<>();
        int offThreadCalls;
        RecordingSink(MinecraftServer server, Map<UUID, ServerPlayer> players) {
            this.server = server; this.players = Map.copyOf(players);
        }
        private void threadCheck() { if (!server.isSameThread()) offThreadCalls++; }
        @Override public void hello(UUID playerUuid, int protocol) { threadCheck(); helloPlayers.add(playerUuid); }
        @Override public void mode(UUID playerUuid, boolean suspended) {
            threadCheck(); suspendedModes.add(suspended); if (!suspended) v2Mode(playerUuid);
        }
        @Override public void v2Mode(UUID playerUuid) {
            threadCheck(); ClientboundQuestV2Payload.handle(ClientboundQuestV2Payload.mode());
        }
        @Override public void journal(UUID playerUuid, byte[] allowlistedProjection) {
            threadCheck(); journalPlayers.add(playerUuid);
            journals.add(new String(allowlistedProjection, StandardCharsets.UTF_8));
            for (ClientboundQuestV2Payload frame : ClientboundQuestV2Payload.fragments(
                    ClientboundQuestV2Payload.Kind.JOURNAL, allowlistedProjection)) {
                ClientboundQuestV2Payload.handle(frame);
            }
        }
        @Override public void offers(UUID playerUuid, UUID token, List<QuestV2Loader.Offer> offers) {
            threadCheck(); offerTokens.add(token); offerCounts.add(offers.size());
            byte[] json = com.seggellion.britannia_mod.quest.v2.QuestV2Protocol.clientOffers(token, offers);
            for (ClientboundQuestV2Payload frame : ClientboundQuestV2Payload.fragments(
                    ClientboundQuestV2Payload.Kind.OFFERS, json)) {
                ClientboundQuestV2Payload.handle(frame);
            }
        }
        @Override public boolean terminalNotice(UUID playerUuid, byte[] fiveFieldNotice) {
            threadCheck(); notices.add(new String(fiveFieldNotice, StandardCharsets.UTF_8));
            ServerboundQuestV2NoticeAckPayload acknowledgement = null;
            for (ClientboundQuestV2Payload frame : ClientboundQuestV2Payload.fragments(
                    ClientboundQuestV2Payload.Kind.TERMINAL_NOTICE, fiveFieldNotice)) {
                ServerboundQuestV2NoticeAckPayload completed = ClientboundQuestV2Payload.handle(frame);
                if (completed != null) acknowledgement = completed;
            }
            if (acknowledgement != null && loader != null && players.containsKey(playerUuid)) {
                ServerboundQuestV2NoticeAckPayload receipt = acknowledgement;
                server.execute(() -> NetworkHandler.handleQuestV2NoticeAck(players.get(playerUuid), receipt));
            }
            return false;
        }
        @Override public void message(UUID playerUuid, String message) { threadCheck(); messages.add(message); }
    }

    private record Reply(int status, Function<byte[], String> body, CompletableFuture<Reply> held) {}

    private static final class ImmediateExchange implements QuestV2Client.Exchange {
        private final Map<RailsApiUrlResolver.Endpoint, ArrayDeque<Function<byte[], String>>> answers =
                new EnumMap<>(RailsApiUrlResolver.Endpoint.class);
        private int calls;

        void answer(RailsApiUrlResolver.Endpoint endpoint, String body) {
            answer(endpoint, ignored -> body);
        }

        void answer(RailsApiUrlResolver.Endpoint endpoint, Function<byte[], String> body) {
            answers.computeIfAbsent(endpoint, ignored -> new ArrayDeque<>()).add(body);
        }

        @Override
        public CompletableFuture<QuestV2Client.Response> exchange(MinecraftServer server,
                RailsApiUrlResolver.Endpoint endpoint, Map<String, String> query, byte[] body) {
            calls++;
            ArrayDeque<Function<byte[], String>> queued = answers.get(endpoint);
            if (queued == null || queued.isEmpty()) {
                return CompletableFuture.failedFuture(new IOException("unexpected immediate call " + endpoint));
            }
            return CompletableFuture.completedFuture(new QuestV2Client.Response(
                    200, queued.removeFirst().apply(body).getBytes(StandardCharsets.UTF_8), null));
        }
    }

    static final class LoopbackRails implements QuestV2Client.Exchange, AutoCloseable {
        private final HttpServer server;
        volatile Function<UUID, String> pendingListing;
        private final ExecutorService httpExecutor = Executors.newCachedThreadPool(task -> {
            Thread thread = new Thread(task, "quest-v2-loopback"); thread.setDaemon(true); return thread;
        });
        private final HttpClient client = HttpClient.newHttpClient();
        private final RailsApiUrlResolver urls;
        private final Map<RailsApiUrlResolver.Endpoint, ArrayDeque<Reply>> replies = new EnumMap<>(RailsApiUrlResolver.Endpoint.class);
        private final Map<RailsApiUrlResolver.Endpoint, Reply> repeatedReplies = new EnumMap<>(RailsApiUrlResolver.Endpoint.class);
        private final Map<RailsApiUrlResolver.Endpoint, ArrayDeque<CompletableFuture<Reply>>> heldReplies =
                new EnumMap<>(RailsApiUrlResolver.Endpoint.class);
        private final Map<RailsApiUrlResolver.Endpoint, Integer> calls = new EnumMap<>(RailsApiUrlResolver.Endpoint.class);
        private final Map<RailsApiUrlResolver.Endpoint, List<byte[]>> bodies = new EnumMap<>(RailsApiUrlResolver.Endpoint.class);
        private final Map<RailsApiUrlResolver.Endpoint, List<String>> queries = new EnumMap<>(RailsApiUrlResolver.Endpoint.class);

        LoopbackRails() throws IOException {
            server = HttpServer.create(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0);
            server.createContext("/", this::serve); server.setExecutor(httpExecutor); server.start();
            urls = RailsApiUrlResolver.fromServiceOrigin(URI.create("http://127.0.0.1:" + server.getAddress().getPort()));
        }

        synchronized void answer(RailsApiUrlResolver.Endpoint endpoint, int status, Function<byte[], String> body) {
            replies.computeIfAbsent(endpoint, ignored -> new ArrayDeque<>()).add(new Reply(status, body, null));
        }
        /** Stateful fixture reads for matrix scenarios; explicitly queued/held answers still take precedence. */
        synchronized void answerRepeatedly(RailsApiUrlResolver.Endpoint endpoint, int status, Function<byte[], String> body) {
            repeatedReplies.put(endpoint, new Reply(status, body, null));
        }
        synchronized void hold(RailsApiUrlResolver.Endpoint endpoint) {
            CompletableFuture<Reply> held = new CompletableFuture<>();
            heldReplies.computeIfAbsent(endpoint, ignored -> new ArrayDeque<>()).add(held);
            replies.computeIfAbsent(endpoint, ignored -> new ArrayDeque<>()).add(new Reply(0, ignored -> "", held));
        }
        synchronized void release(RailsApiUrlResolver.Endpoint endpoint, int status, Function<byte[], String> body) {
            ArrayDeque<CompletableFuture<Reply>> queue = heldReplies.get(endpoint);
            if (queue == null || queue.isEmpty()) throw new IllegalStateException("no held loopback response " + endpoint);
            queue.removeFirst().complete(new Reply(status, body, null));
        }
        synchronized int calls(RailsApiUrlResolver.Endpoint endpoint) { return calls.getOrDefault(endpoint, 0); }
        synchronized List<byte[]> bodies(RailsApiUrlResolver.Endpoint endpoint) {
            return bodies.getOrDefault(endpoint, List.of()).stream().map(byte[]::clone).toList();
        }
        synchronized List<String> queries(RailsApiUrlResolver.Endpoint endpoint) {
            return List.copyOf(queries.getOrDefault(endpoint, List.of()));
        }

        @Override public CompletableFuture<QuestV2Client.Response> exchange(MinecraftServer minecraftServer,
                RailsApiUrlResolver.Endpoint endpoint, Map<String, String> query, byte[] body) {
            URI uri = query.isEmpty() ? urls.resolve(endpoint) : urls.resolveQuery(endpoint, query);
            HttpRequest.Builder request = HttpRequest.newBuilder(uri);
            if (body == null) request.GET();
            else request.header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofByteArray(body));
            return client.sendAsync(request.build(), HttpResponse.BodyHandlers.ofByteArray())
                    .thenApply(response -> new QuestV2Client.Response(response.statusCode(), response.body(), null));
        }

        private void serve(HttpExchange exchange) throws IOException {
            RailsApiUrlResolver.Endpoint endpoint = endpoint(exchange.getRequestURI().getPath());
            byte[] requestBody = exchange.getRequestBody().readAllBytes();
            Reply reply;
            synchronized (this) {
                calls.merge(endpoint, 1, Integer::sum);
                bodies.computeIfAbsent(endpoint, ignored -> new ArrayList<>()).add(requestBody.clone());
                queries.computeIfAbsent(endpoint, ignored -> new ArrayList<>())
                        .add(exchange.getRequestURI().getRawQuery());
                ArrayDeque<Reply> queue = replies.get(endpoint);
                if (endpoint == RailsApiUrlResolver.Endpoint.QUEST_REWARD_DELIVERIES_PENDING && pendingListing != null) {
                    String query = exchange.getRequestURI().getRawQuery();
                    UUID owner = UUID.fromString(query.substring(query.indexOf("player_uuid=") + 12).split("&")[0]);
                    reply = new Reply(200, ignored -> pendingListing.apply(owner), null);
                } else if (endpoint == RailsApiUrlResolver.Endpoint.QUEST_REWARD_DELIVERY_RESULT && pendingListing != null) {
                    reply = new Reply(200, bytes -> {
                        var request = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
                        var answer = new JsonObject(); answer.addProperty("protocol_version", 1);
                        answer.add("delivery_uuid", request.get("delivery_uuid")); answer.addProperty("state", "acknowledged");
                        answer.add("outcome", request.get("outcome")); answer.addProperty("duplicate", false); return answer.toString();
                    }, null);
                } else {
                    if (queue != null && !queue.isEmpty()) reply = queue.removeFirst();
                    else {
                        reply = repeatedReplies.get(endpoint);
                        if (reply == null) throw new IOException("unexpected loopback request " + endpoint);
                    }
                }
            }
            if (reply.held() != null) {
                try { reply = reply.held().join(); }
                catch (RuntimeException stopped) { exchange.close(); return; }
            }
            byte[] response = reply.body().apply(requestBody).getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(reply.status(), response.length);
            exchange.getResponseBody().write(response); exchange.close();
        }

        private static RailsApiUrlResolver.Endpoint endpoint(String path) throws IOException {
            if (path.startsWith("/api/v2/quest_reward_deliveries/") && path.endsWith("/result"))
                return RailsApiUrlResolver.Endpoint.QUEST_REWARD_DELIVERY_RESULT;
            return switch (path) {
                case "/api/v2/quest_reward_deliveries/pending" -> RailsApiUrlResolver.Endpoint.QUEST_REWARD_DELIVERIES_PENDING;
                case "/api/skills/gain" -> RailsApiUrlResolver.Endpoint.SKILL_GAIN;
                case "/api/v2/quests/observations" -> RailsApiUrlResolver.Endpoint.QUEST_V2_OBSERVATIONS;
                case "/api/v2/quests/handins" -> RailsApiUrlResolver.Endpoint.QUEST_V2_HANDINS;
                case "/api/v2/quests/handins/result" -> RailsApiUrlResolver.Endpoint.QUEST_V2_HANDIN_RESULT;
                case "/api/v2/quests/handins/reconcile" -> RailsApiUrlResolver.Endpoint.QUEST_V2_HANDIN_RECONCILE;
                case "/api/v2/quests/offers" -> RailsApiUrlResolver.Endpoint.QUEST_V2_OFFERS;
                case "/api/v2/quests/acceptances" -> RailsApiUrlResolver.Endpoint.QUEST_V2_ACCEPTANCES;
                case "/api/v2/quests/commands" -> RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS;
                case "/api/v2/quests/journal" -> RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL;
                case "/api/v2/quests/requirements" -> RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS;
                case "/api/quests/interact" -> RailsApiUrlResolver.Endpoint.QUEST_INTERACT;
                default -> throw new IOException("unexpected loopback path " + path);
            };
        }
        URI origin() { return urls.serviceOrigin(); }
        @Override public synchronized void close() {
            heldReplies.values().forEach(queue -> queue.forEach(future ->
                    future.completeExceptionally(new IOException("loopback closed"))));
            server.stop(0); httpExecutor.shutdownNow();
        }
    }
}
