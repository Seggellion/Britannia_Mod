package com.seggellion.britannia_mod.gametest;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import com.seggellion.britannia_mod.BritanniaMod;
import com.seggellion.britannia_mod.network.payload.ClientboundSyncQuestsPayload;
import com.seggellion.britannia_mod.network.payload.QuestActionC2SPayload;
import com.seggellion.britannia_mod.network.payload.QuestActionResultS2CPayload;
import com.seggellion.britannia_mod.network.payload.QuestTriggerResultS2CPayload;
import com.seggellion.britannia_mod.quest.ClientQuestTable;
import com.seggellion.britannia_mod.quest.ClientQuestEntry;
import com.seggellion.britannia_mod.quest.QuestActionTelemetry;
import com.seggellion.britannia_mod.quest.QuestEntryParser;
import com.seggellion.britannia_mod.quest.QuestItemStamp;
import com.seggellion.britannia_mod.quest.QuestObjectiveTriggers;
import com.seggellion.britannia_mod.quest.QuestObjectiveWatcher;
import com.seggellion.britannia_mod.quest.QuestProxyService;
import com.seggellion.britannia_mod.quest.ServerQuestTable;
import com.seggellion.britannia_mod.quest.events.QuestEventHandlers;
import com.seggellion.britannia_mod.server.auth.ServerAuthRegistry;
import com.seggellion.britannia_mod.server.auth.ServerCredentials;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.registration.ChannelAttributes;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Milestone 6 (findings Q-02, Q-05, Q-06): objectives are the server's to decide.
 *
 * <p>Location, pickup and destroy objectives used to be detected on the client, which then
 * asserted the trigger. The client drove them from a single static holding ONE quest that nothing
 * restores at login, so environmental progress was dead after every relog and only ever applied
 * to the most recently touched quest; a modified client could claim any objective; and the
 * location check re-fired every twenty ticks with no debounce.
 *
 * <p>These tests pin the parts that can be asserted without a Rails server: that objectives reach
 * the server's journal, that they cover EVERY active quest rather than one, that they are read
 * from the journal rather than from a client, and that a client-sent trigger is now refused.
 */
@GameTestHolder(BritanniaMod.MODID)
@PrefixGameTestTemplate(false)
public final class QuestObjectiveWatcherGameTests {
    private static final String TEMPLATE = "service_npc_spawn_test_empty";

    private QuestObjectiveWatcherGameTests() {
    }

    /** Q-05: the client no longer gets a say in whether an objective was met. */
    @GameTest(template = TEMPLATE)
    public static void aClientAssertedTriggerIsRefused(GameTestHelper helper) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        QuestActionTelemetry.clear(player.getUUID());
        ServerQuestTable.replaceFromBootstrap(player, List.of(entryWithLocation(1L, "77", "arrived")));

        try {
            QuestProxyService.handle(player, new QuestActionC2SPayload(
                1L, QuestActionC2SPayload.Action.TRIGGER, 1L, "arrived", -1,
                new UUID(0L, 0L), UUID.randomUUID().toString()));
        } catch (RuntimeException mockConnectionLimit) {
            if (!String.valueOf(mockConnectionLimit.getMessage()).contains("may not be sent to the client")) {
                throw mockConnectionLimit;
            }
        }

        QuestActionTelemetry.Rejection rejection = QuestActionTelemetry.lastRejection(player.getUUID())
            .orElseThrow(() -> new GameTestAssertException("a client trigger was accepted silently"));
        check("client_trigger_not_authoritative".equals(rejection.reason()),
            "expected reason=client_trigger_not_authoritative, got " + rejection.reason());
        helper.succeed();
    }

    /** Q-02: objectives live on the journal, so EVERY active quest has its own. */
    @GameTest(template = TEMPLATE)
    public static void everyActiveQuestCarriesItsOwnObjectives(GameTestHelper helper) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        ServerQuestTable.replaceFromBootstrap(player, List.of(
            entryWithLocation(1L, "77", "arrived_britain"),
            entryWithLocation(2L, "78", "arrived_jhelom")));

        check("arrived_britain".equals(ServerQuestTable.triggersFor(player.getUUID(), "77").location().triggerKey()),
            "the first quest lost its objective");
        check("arrived_jhelom".equals(ServerQuestTable.triggersFor(player.getUUID(), "78").location().triggerKey()),
            "the second quest lost its objective -- only one quest could progress before M6");
        helper.succeed();
    }

    /** Q-06: advancing a node replaces the objective, so it cannot fire again next tick. */
    @GameTest(template = TEMPLATE)
    public static void advancingTheNodeReplacesTheObjective(GameTestHelper helper) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        ServerQuestTable.replaceFromBootstrap(player, List.of(entryWithLocation(1L, "77", "arrived")));

        ServerQuestTable.updateTriggers(player, "77", QuestObjectiveTriggers.NONE);

        check(ServerQuestTable.triggersFor(player.getUUID(), "77").isEmpty(),
            "a completed objective must not remain on the journal");
        helper.succeed();
    }

    /** The journal payload Rails publishes is parsed into objectives the server can act on. */
    @GameTest(template = TEMPLATE)
    public static void objectivesAreParsedFromTheJournalPayload(GameTestHelper helper) {
        JsonObject root = JsonParser.parseString("""
            {"accepted_quests":[{"quest_state_id":"501","quest_id":"9","name":"Deliver",
             "triggers":{
               "location":{"trigger_key":"arrived","min_x":-5,"min_y":60,"min_z":-5,
                           "max_x":5,"max_y":70,"max_z":5},
               "pickup":{"trigger_key":"took_relic","item_tag":"magic_ring"},
               "destroy":{"trigger_key":"burned","item_tag":"cursed_doll","min_x":0,"min_y":0,
                          "max_x":10,"max_y":10,"max_z":10,"min_z":0}}}]}
            """).getAsJsonObject();

        List<ClientQuestEntry> entries = QuestEntryParser.parseAcceptedQuests(root);
        check(entries.size() == 1, "expected one journal entry, got " + entries.size());

        QuestObjectiveTriggers triggers = entries.get(0).triggers();
        check(triggers.location() != null && "arrived".equals(triggers.location().triggerKey()),
            "the location objective was lost in parsing");
        check(triggers.location().contains(new BlockPos(0, 65, 0)),
            "a position inside the volume was not recognised");
        check(!triggers.location().contains(new BlockPos(100, 65, 0)),
            "a position outside the volume was recognised");
        check(triggers.pickup() != null && "magic_ring".equals(triggers.pickup().itemTag()),
            "the pickup objective was lost in parsing");
        check(triggers.destroy() != null && "burned".equals(triggers.destroy().triggerKey()),
            "the destroy objective was lost in parsing");
        helper.succeed();
    }

    /** An objective without a trigger key is dropped: the server never claims a nameless one. */
    @GameTest(template = TEMPLATE)
    public static void anIncompleteObjectiveIsDropped(GameTestHelper helper) {
        JsonObject metadata = JsonParser.parseString("""
            {"location_trigger":{"min_x":0,"max_x":5},
             "pickup_trigger":{"trigger_key":"took"},
             "destroy_trigger":{"item_tag":"doll"}}
            """).getAsJsonObject();

        QuestObjectiveTriggers triggers = QuestObjectiveTriggers.fromNodeMetadata(metadata);

        check(triggers.location() == null, "a location objective with no trigger key must be dropped");
        check(triggers.pickup() == null, "a pickup objective with no item tag must be dropped");
        check(triggers.destroy() == null, "a destroy objective with no trigger key must be dropped");
        check(triggers.isEmpty(), "nothing should have survived");
        helper.succeed();
    }

    /** Objectives are server-side state and must never be written onto the client's journal. */
    @GameTest(template = TEMPLATE)
    public static void objectivesAreNotSentToTheClient(GameTestHelper helper) {
        ClientQuestEntry entry = entryWithLocation(1L, "77", "arrived");
        net.minecraft.network.FriendlyByteBuf buffer =
            new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());

        com.seggellion.britannia_mod.network.payload.ClientboundSyncQuestsPayload payload =
            new com.seggellion.britannia_mod.network.payload.ClientboundSyncQuestsPayload(List.of(entry));
        com.seggellion.britannia_mod.network.payload.ClientboundSyncQuestsPayload.STREAM_CODEC
            .encode(buffer, payload);
        ClientQuestEntry decoded = com.seggellion.britannia_mod.network.payload.ClientboundSyncQuestsPayload
            .STREAM_CODEC.decode(buffer).quests().get(0);

        check(decoded.questStateId().equals(entry.questStateId()), "the journal entry did not survive the wire");
        check(decoded.triggers().isEmpty(),
            "quest objectives must not travel to the client: they are its solutions");
        helper.succeed();
    }

    // --- M16 legacy trigger journal refresh ------------------------------------------------

    @GameTest(template = TEMPLATE, batch = "quest_legacy_journal_location", timeoutTicks = 300)
    public static void aLocationTriggerAppliesRailsAdvancedJournal(GameTestHelper helper) {
        characterizeLegacyAdvance(helper, TriggerPath.LOCATION);
    }

    @GameTest(template = TEMPLATE, batch = "quest_legacy_journal_pickup", timeoutTicks = 300)
    public static void aPickupTriggerAppliesRailsAdvancedJournal(GameTestHelper helper) {
        characterizeLegacyAdvance(helper, TriggerPath.PICKUP);
    }

    @GameTest(template = TEMPLATE, batch = "quest_legacy_journal_destroy", timeoutTicks = 300)
    public static void aWatcherDestroyTriggerAppliesRailsAdvancedJournal(GameTestHelper helper) {
        characterizeLegacyAdvance(helper, TriggerPath.WATCHER_DESTROY);
    }

    @GameTest(template = TEMPLATE, batch = "quest_legacy_journal_escort", timeoutTicks = 300)
    public static void anEscortArrivalTriggerAppliesRailsAdvancedJournal(GameTestHelper helper) {
        characterizeLegacyAdvance(helper, TriggerPath.ESCORT_ARRIVAL);
    }

    @GameTest(template = TEMPLATE, batch = "quest_legacy_journal_stamped_destroy", timeoutTicks = 300)
    public static void aStampedItemDestroyTriggerAppliesRailsAdvancedJournal(GameTestHelper helper) {
        characterizeLegacyAdvance(helper, TriggerPath.STAMPED_DESTROY);
    }

    @GameTest(template = TEMPLATE, batch = "quest_v1_completion_choose", timeoutTicks = 300)
    public static void aChooseIntoAnEndingRemovesTheQuestAndSendsAnEmptySnapshot(GameTestHelper helper) {
        characterizeFrozenCompletion(helper, CompletionPath.CHOOSE);
    }

    @GameTest(template = TEMPLATE, batch = "quest_v1_completion_location", timeoutTicks = 300)
    public static void aCompletingLocationTriggerRemovesTheQuest(GameTestHelper helper) {
        characterizeFrozenCompletion(helper, CompletionPath.LOCATION);
    }

    @GameTest(template = TEMPLATE, batch = "quest_v1_completion_escort", timeoutTicks = 300)
    public static void aCompletingEscortArrivalThroughFireDirectRemovesTheQuest(GameTestHelper helper) {
        characterizeFrozenCompletion(helper, CompletionPath.ESCORT_ARRIVAL);
    }

    private static void characterizeLegacyAdvance(GameTestHelper helper, TriggerPath path) {
        try {
            new LegacyAdvanceScenario(helper, path).start();
        } catch (Throwable failure) {
            throw new GameTestAssertException(path + " setup failed: " + failure.getMessage());
        }
    }

    private static void characterizeFrozenCompletion(GameTestHelper helper, CompletionPath path) {
        try {
            new FrozenCompletionScenario(helper, path).start();
        } catch (Throwable failure) {
            throw new GameTestAssertException(path + " setup failed: " + failure.getMessage());
        }
    }

    private enum TriggerPath {
        LOCATION, PICKUP, WATCHER_DESTROY, ESCORT_ARRIVAL, STAMPED_DESTROY
    }

    private enum CompletionPath {
        CHOOSE, LOCATION, ESCORT_ARRIVAL
    }

    /**
     * Drives one legacy production entry through the real HTTP client. The response deliberately
     * disagrees with {@code node.metadata}: the accepted journal entry says pickup, while the node
     * fallback says destroy. That proves both the detail and the retained triggers came from the
     * one authoritative journal entry Rails returned.
     */
    private static final class LegacyAdvanceScenario {
        private static final long QUEST_ID = 136L;
        private static final String STATE_ID = "legacy-state-136";
        private static final String TRIGGER_KEY = "legacy_trigger_136";
        private static final String ADVANCED_OBJECTIVE = "Return to the Staging Validator.";

        private final GameTestHelper helper;
        private final TriggerPath path;
        private final MinecraftServer server;
        private final ServerPlayer player;
        private final EmbeddedChannel channel;
        private final LegacyLoopbackRails rails;
        private final Optional<ServerCredentials> priorCredentials;
        private QuestTriggerResultS2CPayload triggerResult;

        LegacyAdvanceScenario(GameTestHelper helper, TriggerPath path) throws IOException {
            this.helper = helper;
            this.path = path;
            this.server = helper.getLevel().getServer();
            this.rails = new LegacyLoopbackRails();
            this.priorCredentials = ServerAuthRegistry.credentials(server);

            CommonListenerCookie cookie = CommonListenerCookie.createInitial(
                    new GameProfile(UUID.randomUUID(), "legacy-" + path.name().toLowerCase()), false);
            this.player = new ServerPlayer(
                    server, helper.getLevel(), cookie.gameProfile(), cookie.clientInformation());
            Connection connection = new Connection(PacketFlow.SERVERBOUND);
            this.channel = new EmbeddedChannel(connection);
            ChannelAttributes.getOrCreateAdHocChannels(connection)
                    .add(QuestTriggerResultS2CPayload.TYPE.id());
            server.getPlayerList().placeNewPlayer(connection, player, cookie);
            player.setGameMode(GameType.SURVIVAL);
            player.setPos(2.5D, 2.0D, 2.5D);
            drainChannel();

            ServerAuthRegistry.installForGameTesting(server,
                    ServerCredentials.forGameTesting(rails.origin(), UUID.randomUUID(),
                            "legacy_journal_test"));
            ClientQuestTable.clear();
            ServerQuestTable.replaceFromBootstrap(player, List.of(initialEntry(path)));
        }

        void start() {
            switch (path) {
                case LOCATION -> {
                    player.tickCount = 20;
                    QuestObjectiveWatcher.onPlayerTick(player);
                }
                case PICKUP -> QuestObjectiveWatcher.onItemPickedUp(player, new ItemStack(Items.DIAMOND));
                case WATCHER_DESTROY -> QuestObjectiveWatcher.onQuestItemDestroyed(
                        player, new ItemStack(Items.DIAMOND), player.blockPosition());
                case ESCORT_ARRIVAL -> QuestObjectiveWatcher.fireDirect(
                        player, QUEST_ID, STATE_ID, TRIGGER_KEY, "escort_arrival");
                case STAMPED_DESTROY -> fireStampedDestroy();
            }
            awaitAnswer(200);
        }

        private void fireStampedDestroy() {
            BlockPos at = helper.absolutePos(new BlockPos(2, 2, 2));
            helper.getLevel().setBlock(at, net.minecraft.world.level.block.Blocks.LAVA.defaultBlockState(), 3);
            ItemStack stack = new ItemStack(Items.DIAMOND);
            CompoundTag tag = new CompoundTag();
            tag.putString(QuestItemStamp.ITEM, "minecraft:diamond");
            tag.putString(QuestItemStamp.OWNER_UUID, player.getStringUUID());
            tag.putLong(QuestItemStamp.QUEST_ID, QUEST_ID);
            tag.putString(QuestItemStamp.QUEST_STATE_ID, STATE_ID);
            tag.putString(QuestItemStamp.TRIGGER_KEY, TRIGGER_KEY);
            tag.putInt(QuestItemStamp.MIN_X, at.getX() - 1);
            tag.putInt(QuestItemStamp.MIN_Y, at.getY() - 1);
            tag.putInt(QuestItemStamp.MIN_Z, at.getZ() - 1);
            tag.putInt(QuestItemStamp.MAX_X, at.getX() + 1);
            tag.putInt(QuestItemStamp.MAX_Y, at.getY() + 1);
            tag.putInt(QuestItemStamp.MAX_Z, at.getZ() + 1);
            stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));

            ItemEntity item = new ItemEntity(helper.getLevel(), at.getX() + 0.5D,
                    at.getY() + 0.1D, at.getZ() + 0.5D, stack);
            helper.getLevel().addFreshEntity(item);
            item.updateFluidHeightAndDoFluidPushing(FluidTags.LAVA, 0.014D);
            QuestEventHandlers.onItemEntityTick(
                    new net.neoforged.neoforge.event.tick.EntityTickEvent.Post(item));
        }

        private void awaitAnswer(int remaining) {
            helper.runAfterDelay(1, () -> {
                try {
                    captureTriggerResult();
                    if (rails.calls() == 1 && advancedDetailInstalled() && triggerResult != null) {
                        assertAdvancedStateAndClientPayload();
                        cleanup();
                        helper.succeed();
                    } else if (remaining == 0) {
                        String objective = ServerQuestTable.snapshot(player).stream()
                                .findFirst().map(entry -> entry.detail().objective()).orElse("<missing>");
                        cleanup();
                        helper.fail(path + " did not apply the advanced journal entry; calls="
                                + rails.calls() + " objective=" + objective);
                    } else {
                        awaitAnswer(remaining - 1);
                    }
                } catch (Throwable failure) {
                    cleanup();
                    helper.fail(path + ": " + failure.getMessage());
                }
            });
        }

        private boolean advancedDetailInstalled() {
            return ServerQuestTable.snapshot(player).stream()
                    .anyMatch(entry -> ADVANCED_OBJECTIVE.equals(entry.detail().objective()));
        }

        private void assertAdvancedStateAndClientPayload() {
            check(rails.calls() == 1, path + " sent " + rails.calls() + " trigger requests");
            ClientQuestEntry retained = ServerQuestTable.snapshot(player).stream()
                    .filter(entry -> STATE_ID.equals(entry.questStateId()))
                    .findFirst().orElseThrow(() -> new GameTestAssertException("retained journal row is missing"));
            check(ADVANCED_OBJECTIVE.equals(retained.detail().objective()),
                    "server retained stale objective " + retained.detail().objective());
            check(retained.detail().progress().size() == 1
                            && "return".equals(retained.detail().progress().get(0).key()),
                    "server retained stale progress " + retained.detail().progress());
            check(retained.detail().claimPending(), "server retained stale claim_pending=false");
            check(retained.triggers().pickup() != null
                            && "advanced_pickup".equals(retained.triggers().pickup().triggerKey()),
                    "server did not take triggers from accepted_quest: " + retained.triggers());

            QuestTriggerResultS2CPayload decoded = throughOwnCodec(triggerResult);
            String body = decoded.responseJson();
            check(body.contains("\"accepted_quest\""), "client payload discarded accepted_quest: " + body);
            for (String forbidden : new String[]{"\"triggers\"", "\"action_trigger\"",
                    "\"action_steps\"", "\"location_trigger\"", "\"pickup_trigger\"",
                    "\"destroy_trigger\"", "\"match\"", "\"require_bound\""}) {
                check(!body.contains(forbidden), forbidden + " reached the client: " + body);
            }

            ClientQuestTable.clear();
            ClientQuestTable.updateFromTriggerResult(QuestEntryParser.parseAcceptedQuests(
                    JsonParser.parseString(body).getAsJsonObject()));
            ClientQuestEntry clientEntry = ClientQuestTable.snapshot().stream()
                    .filter(entry -> STATE_ID.equals(entry.questStateId()))
                    .findFirst().orElseThrow(() -> new GameTestAssertException(
                            "client journal screen snapshot has no advanced row"));
            check(ADVANCED_OBJECTIVE.equals(clientEntry.detail().objective()),
                    "client journal screen snapshot retained stale objective "
                            + clientEntry.detail().objective());
            check(clientEntry.detail().progress().size() == 1
                            && "return".equals(clientEntry.detail().progress().get(0).key()),
                    "client journal screen snapshot retained stale progress "
                            + clientEntry.detail().progress());
            check(clientEntry.detail().claimPending(),
                    "client journal screen snapshot retained stale claim_pending=false");
        }

        private void captureTriggerResult() {
            channel.runPendingTasks();
            channel.flushOutbound();
            channel.runPendingTasks();
            Object message;
            while ((message = channel.outboundMessages().poll()) != null) {
                QuestTriggerResultS2CPayload found = findTriggerResult(message);
                if (found != null) triggerResult = found;
            }
        }

        private static QuestTriggerResultS2CPayload findTriggerResult(Object message) {
            if (message instanceof ClientboundBundlePacket bundle) {
                for (Packet<?> packet : bundle.subPackets()) {
                    QuestTriggerResultS2CPayload found = findTriggerResult(packet);
                    if (found != null) return found;
                }
            }
            if (message instanceof ClientboundCustomPayloadPacket custom
                    && custom.payload() instanceof QuestTriggerResultS2CPayload result) {
                return result;
            }
            return null;
        }

        private static QuestTriggerResultS2CPayload throughOwnCodec(QuestTriggerResultS2CPayload payload) {
            io.netty.buffer.ByteBuf storage = io.netty.buffer.Unpooled.buffer();
            try {
                RegistryFriendlyByteBuf buffer = new RegistryFriendlyByteBuf(storage, RegistryAccess.EMPTY);
                QuestTriggerResultS2CPayload.STREAM_CODEC.encode(buffer, payload);
                return QuestTriggerResultS2CPayload.STREAM_CODEC.decode(buffer);
            } finally {
                storage.release();
            }
        }

        private void drainChannel() {
            channel.flushOutbound();
            while (channel.outboundMessages().poll() != null) {
                // discard join traffic
            }
        }

        private void cleanup() {
            ClientQuestTable.clear();
            QuestObjectiveWatcher.forget(player.getUUID());
            rails.close();
            QuestActionTestSupport.disconnect(player);
            if (priorCredentials.isPresent()) {
                ServerAuthRegistry.installForGameTesting(server, priorCredentials.get());
            } else {
                ServerAuthRegistry.clear(server);
            }
        }

        private static ClientQuestEntry initialEntry(TriggerPath path) {
            BlockPos min = new BlockPos(-100, -100, -100);
            BlockPos max = new BlockPos(100, 100, 100);
            QuestObjectiveTriggers triggers = switch (path) {
                case LOCATION -> new QuestObjectiveTriggers(
                        new QuestObjectiveTriggers.Location(TRIGGER_KEY, min, max), null, null);
                case PICKUP -> new QuestObjectiveTriggers(null,
                        new QuestObjectiveTriggers.Pickup(TRIGGER_KEY, "minecraft:diamond"), null);
                case WATCHER_DESTROY -> new QuestObjectiveTriggers(null, null,
                        new QuestObjectiveTriggers.Destroy(TRIGGER_KEY, "minecraft:diamond", min, max));
                case ESCORT_ARRIVAL, STAMPED_DESTROY -> QuestObjectiveTriggers.NONE;
            };
            ClientQuestEntry.JournalDetail stale = new ClientQuestEntry.JournalDetail(
                    ClientQuestEntry.Stage.NONE, "", "Find the old objective.", List.of(),
                    List.of(), List.of(), List.of(), List.of(), false);
            return new ClientQuestEntry(STATE_ID, Long.toString(QUEST_ID), "legacy_quest_136",
                    "Staging Validator", "Legacy journal", "", "", "accepted", triggers)
                    .withDetail(stale);
        }
    }

    /**
     * Drives the three production completion entries against answers shaped like the frozen v1
     * branching-refusal, escort-death and escort-arrival goldens. None has a root completed key;
     * the only completion signal is the matching accepted quest's status.
     */
    private static final class FrozenCompletionScenario {
        private static final long QUEST_ID = 138L;
        private static final String STATE_ID = "legacy-state-138";
        private static final String TRIGGER_KEY = "legacy_complete_138";

        private final GameTestHelper helper;
        private final CompletionPath path;
        private final MinecraftServer server;
        private final ServerPlayer player;
        private final EmbeddedChannel channel;
        private final LegacyLoopbackRails rails;
        private final Optional<ServerCredentials> priorCredentials;
        private QuestTriggerResultS2CPayload triggerResult;
        private QuestActionResultS2CPayload actionResult;
        private ClientboundSyncQuestsPayload journalSnapshot;

        FrozenCompletionScenario(GameTestHelper helper, CompletionPath path) throws IOException {
            this.helper = helper;
            this.path = path;
            this.server = helper.getLevel().getServer();
            this.rails = new LegacyLoopbackRails(completingAnswer(path),
                    path == CompletionPath.CHOOSE ? "/choose" : "/trigger_node");
            this.priorCredentials = ServerAuthRegistry.credentials(server);

            CommonListenerCookie cookie = CommonListenerCookie.createInitial(
                    new GameProfile(UUID.randomUUID(), "complete-" + path.name().toLowerCase()), false);
            this.player = new ServerPlayer(
                    server, helper.getLevel(), cookie.gameProfile(), cookie.clientInformation());
            Connection connection = new Connection(PacketFlow.SERVERBOUND);
            this.channel = new EmbeddedChannel(connection);
            ChannelAttributes.getOrCreateAdHocChannels(connection).add(QuestTriggerResultS2CPayload.TYPE.id());
            ChannelAttributes.getOrCreateAdHocChannels(connection).add(QuestActionResultS2CPayload.TYPE.id());
            ChannelAttributes.getOrCreateAdHocChannels(connection).add(ClientboundSyncQuestsPayload.TYPE.id());
            server.getPlayerList().placeNewPlayer(connection, player, cookie);
            player.setGameMode(GameType.SURVIVAL);
            player.setPos(2.5D, 2.0D, 2.5D);
            drainChannel();

            ServerAuthRegistry.installForGameTesting(server,
                    ServerCredentials.forGameTesting(rails.origin(), UUID.randomUUID(),
                            "legacy_completion_test"));
            ServerQuestTable.replaceFromBootstrap(player, List.of(initialEntry()));
        }

        void start() {
            switch (path) {
                case CHOOSE -> QuestProxyService.handle(player, new QuestActionC2SPayload(
                        138L, QuestActionC2SPayload.Action.CHOOSE, QUEST_ID, "refuse", -1,
                        new UUID(0L, 0L), UUID.randomUUID().toString()));
                case LOCATION -> {
                    player.tickCount = 20;
                    QuestObjectiveWatcher.onPlayerTick(player);
                }
                case ESCORT_ARRIVAL -> QuestObjectiveWatcher.fireDirect(
                        player, QUEST_ID, STATE_ID, TRIGGER_KEY, "escort_arrival");
            }
            awaitAnswer(200);
        }

        private void awaitAnswer(int remaining) {
            helper.runAfterDelay(1, () -> {
                try {
                    captureResults();
                    boolean responseArrived = path == CompletionPath.CHOOSE
                            ? actionResult != null && journalSnapshot != null
                            : triggerResult != null;
                    if (rails.calls() == 1 && responseArrived) {
                        assertCompletedState();
                        cleanup();
                        helper.succeed();
                    } else if (remaining == 0) {
                        int retained = ServerQuestTable.snapshot(player).size();
                        cleanup();
                        helper.fail(path + " completing frozen v1 answer left journal rows=" + retained
                                + " calls=" + rails.calls());
                    } else {
                        awaitAnswer(remaining - 1);
                    }
                } catch (Throwable failure) {
                    cleanup();
                    helper.fail(path + ": " + failure.getMessage());
                }
            });
        }

        private void assertCompletedState() {
            check(ServerQuestTable.snapshot(player).isEmpty(),
                    path + " completing frozen v1 answer left the quest in the server journal");
            if (path == CompletionPath.CHOOSE) {
                check(journalSnapshot.quests().isEmpty(),
                        "CHOOSE sent a journal snapshot that still listed the completed quest");
                check(actionResult.statusCode() == 200, "CHOOSE did not return the successful Rails answer");
            } else {
                JsonObject frozenAnswer = JsonParser.parseString(completingAnswer(path)).getAsJsonObject();
                check(!frozenAnswer.has("completed"),
                        "test precondition failed: frozen answer grew a root completed key");
                JsonObject body = JsonParser.parseString(triggerResult.responseJson()).getAsJsonObject();
                check("completed".equals(body.getAsJsonObject("accepted_quest").get("status").getAsString()),
                        "test precondition failed: accepted quest is not completed");
            }
        }

        private void captureResults() {
            channel.runPendingTasks();
            channel.flushOutbound();
            channel.runPendingTasks();
            Object message;
            while ((message = channel.outboundMessages().poll()) != null) inspect(message);
        }

        private void inspect(Object message) {
            if (message instanceof ClientboundBundlePacket bundle) {
                for (Packet<?> packet : bundle.subPackets()) inspect(packet);
            } else if (message instanceof ClientboundCustomPayloadPacket custom) {
                if (custom.payload() instanceof QuestTriggerResultS2CPayload result) triggerResult = result;
                if (custom.payload() instanceof QuestActionResultS2CPayload result) actionResult = result;
                if (custom.payload() instanceof ClientboundSyncQuestsPayload snapshot) journalSnapshot = snapshot;
            }
        }

        private void drainChannel() {
            channel.flushOutbound();
            while (channel.outboundMessages().poll() != null) {
                // discard join traffic
            }
        }

        private void cleanup() {
            QuestObjectiveWatcher.forget(player.getUUID());
            rails.close();
            QuestActionTestSupport.disconnect(player);
            if (priorCredentials.isPresent()) {
                ServerAuthRegistry.installForGameTesting(server, priorCredentials.get());
            } else {
                ServerAuthRegistry.clear(server);
            }
        }

        private static ClientQuestEntry initialEntry() {
            return new ClientQuestEntry(STATE_ID, Long.toString(QUEST_ID), "legacy_quest_138",
                    "Staging Validator", "Frozen v1 completion", "", "", "accepted",
                    new QuestObjectiveTriggers(
                            new QuestObjectiveTriggers.Location(TRIGGER_KEY,
                                    new BlockPos(-100, -100, -100), new BlockPos(100, 100, 100)),
                            null, null));
        }

        private static String completingAnswer(CompletionPath path) {
            String title = switch (path) {
                case CHOOSE -> "A Refusal Remembered";
                case LOCATION -> "The Escort Fell";
                case ESCORT_ARRIVAL -> "The Escort Arrived";
            };
            return """
                    {
                      "success": true,
                      "quest_id": 138,
                      "quest_state_id": "legacy-state-138",
                      "node": {"id": 9138, "type": "ending", "title": "%s", "text": "Ended."},
                      "accepted_quest": {
                        "quest_state_id": "legacy-state-138",
                        "quest_id": "138",
                        "quest_key": "legacy_quest_138",
                        "quest_giver_name": "Staging Validator",
                        "name": "%s",
                        "status": "completed",
                        "objective": "Next:"
                      }
                    }
                    """.formatted(title, title);
        }
    }

    private static final class LegacyLoopbackRails implements AutoCloseable {
        private final HttpServer server;
        private final ExecutorService executor = Executors.newSingleThreadExecutor();
        private final AtomicInteger calls = new AtomicInteger();
        private final String answer;
        private final String expectedPathSuffix;

        LegacyLoopbackRails() throws IOException {
            this(advancedAnswer(), "/trigger_node");
        }

        LegacyLoopbackRails(String answer, String expectedPathSuffix) throws IOException {
            this.answer = answer;
            this.expectedPathSuffix = expectedPathSuffix;
            server = HttpServer.create(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0);
            server.createContext("/", this::serve);
            server.setExecutor(executor);
            server.start();
        }

        URI origin() {
            return URI.create("http://127.0.0.1:" + server.getAddress().getPort());
        }

        int calls() {
            return calls.get();
        }

        private void serve(HttpExchange exchange) throws IOException {
            exchange.getRequestBody().readAllBytes();
            boolean expected = exchange.getRequestURI().getPath().endsWith(expectedPathSuffix);
            if (expected) calls.incrementAndGet();
            byte[] response = (expected ? answer : "{}").getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, response.length);
            exchange.getResponseBody().write(response);
            exchange.close();
        }

        private static String advancedAnswer() {
            return """
                    {
                      "success": true,
                      "quest_id": 136,
                      "quest_state_id": "legacy-state-136",
                      "completed": false,
                      "node": {"id": 901, "title": "Fallback", "text": "fallback", "metadata": {
                        "destroy_trigger": {"trigger_key": "metadata_fallback", "item_tag": "minecraft:coal",
                          "min_x": -5, "min_y": -5, "min_z": -5,
                          "max_x": 5, "max_y": 5, "max_z": 5}
                      }},
                      "accepted_quest": {
                        "quest_state_id": "legacy-state-136",
                        "quest_id": "136",
                        "quest_key": "legacy_quest_136",
                        "quest_giver_name": "Staging Validator",
                        "name": "Legacy journal",
                        "status": "accepted",
                        "objective": "Return to the Staging Validator.",
                        "claim_pending": true,
                        "progress": [{"key": "return", "label": "Return", "done": false}],
                        "triggers": {"pickup": {"trigger_key": "advanced_pickup",
                          "item_tag": "minecraft:emerald"}}
                      }
                    }
                    """;
        }

        @Override
        public void close() {
            server.stop(0);
            executor.shutdownNow();
        }
    }

    // --- helpers ---------------------------------------------------------------------------

    private static ClientQuestEntry entryWithLocation(long questId, String questStateId, String triggerKey) {
        return new ClientQuestEntry(questStateId, Long.toString(questId), "quest_" + questId,
            "Giver", "Quest " + questId, "", "", "accepted",
            new QuestObjectiveTriggers(
                new QuestObjectiveTriggers.Location(triggerKey,
                    new BlockPos(-5, 60, -5), new BlockPos(5, 70, 5)),
                null, null));
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new GameTestAssertException(message);
        }
    }
}
