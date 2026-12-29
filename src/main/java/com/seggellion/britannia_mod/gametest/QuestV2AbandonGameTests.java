package com.seggellion.britannia_mod.gametest;

import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.seggellion.britannia_mod.BritanniaMod;
import com.seggellion.britannia_mod.entity.QuestGiverEntity;
import com.seggellion.britannia_mod.network.NetworkHandler;
import com.seggellion.britannia_mod.network.payload.ServerboundQuestV2AbandonPayload;
import com.seggellion.britannia_mod.quest.v2.QuestV2Client;
import com.seggellion.britannia_mod.quest.v2.QuestV2ClientJournal;
import com.seggellion.britannia_mod.quest.v2.QuestV2Feature;
import com.seggellion.britannia_mod.quest.v2.QuestV2Loader;
import com.seggellion.britannia_mod.quest.v2.QuestV2Runtime;
import com.seggellion.britannia_mod.registry.EntityRegistry;
import com.seggellion.britannia_mod.server.auth.ServerAuthRegistry;
import com.seggellion.britannia_mod.server.auth.ServerCredentials;
import com.seggellion.britannia_mod.server.http.RailsApiUrlResolver;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

/** D-0115: production abandon packet against a loopback Rails peer built from released revision 4. */
@GameTestHolder(BritanniaMod.MODID)
@PrefixGameTestTemplate(false)
public final class QuestV2AbandonGameTests {
    private QuestV2AbandonGameTests() {}

    @GameTest(template = "service_npc_spawn_test_empty", batch = "quest_v2_abandon_r4", timeoutTicks = QuestGameTestTimeout.BACKSTOP_TICKS)
    public static void confirmedAbandonPersistsBeforeSendAndRelaysAbandonedNotice(GameTestHelper helper) {
        Scenario scenario = new Scenario(helper);
        scenario.guarded(scenario::start);
    }

    @FunctionalInterface
    private interface Step { void run() throws Exception; }

    private static final class Scenario {
        private final GameTestHelper helper;
        private final MinecraftServer server;
        private final Optional<ServerCredentials> priorCredentials;
        private QuestV2ConsumerGameTests.LoopbackRails rails;
        private QuestV2ConsumerGameTests.RecordingSink sink;
        private QuestV2Loader loader;
        private QuestGiverEntity giver;
        private ServerPlayer player;
        private boolean cleaned;

        private Scenario(GameTestHelper helper) {
            this.helper = helper;
            this.server = helper.getLevel().getServer();
            this.priorCredentials = ServerAuthRegistry.credentials(server);
        }

        private void start() throws Exception {
            giver = helper.spawn(EntityRegistry.QUEST_GIVER.get(), new BlockPos(1, 1, 1));
            giver.setNoAi(true);
            player = QuestV2ConsumerGameTests.playerBy(giver, helper);
            rails = new QuestV2ConsumerGameTests.LoopbackRails();
            sink = new QuestV2ConsumerGameTests.RecordingSink(server, Map.of(player.getUUID(), player));
            Path durable = Files.createTempDirectory("quest-v2-abandon-r4-");
            loader = QuestV2Loader.forGameTesting(durable, new QuestV2Client(rails), sink,
                    (pending, status, reason) -> {}, Set.of(player.getUUID()), QuestV2Feature.ServerState.ENABLED);
            sink.loader = loader;
            QuestV2Runtime.installForGameTesting(server, loader);
            QuestV2Runtime.setChannelSupportForGameTesting(server, player.getUUID(), true);
            ServerAuthRegistry.installForGameTesting(server, ServerCredentials.forGameTesting(
                    rails.origin(), UUID.randomUUID(), "quest_v2_abandon_r4", true, Set.of(player.getUUID())));

            rails.answerRepeatedly(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL, 200, ignored -> activeJournal());
            rails.answerRepeatedly(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS, 200, ignored -> openRequirements());
            QuestV2ConsumerGameTests.productionLogin(player);
            await(() -> loader.journal(player.getUUID()) != null, this::abandon, 300);
        }

        private void abandon() {
            check(loader.journal(player.getUUID()).size() == 1, "revision-4 journal was not installed");
            rails.hold(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS);
            NetworkHandler.handleQuestV2Abandon(player, new ServerboundQuestV2AbandonPayload(runId(), 3));

            check(loader.queue().all().size() == 1, "command was not durable before transport completion");
            JsonObject request = parse(loader.queue().all().getFirst().body());
            check(request.get("expected_revision").getAsLong() == 3, "journal revision was not transported");
            check("abandon".equals(request.getAsJsonObject("command").get("kind").getAsString()),
                    "transport did not carry abandon");
            check(request.get("command_replay_identity").getAsString().equals(
                    loader.queue().all().getFirst().replayIdentity().toString()), "durable identity differs from body");

            await(() -> rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS) == 1, () -> {
                rails.answerRepeatedly(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL, 200,
                        ignored -> emptyJournal());
                rails.answerRepeatedly(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS, 200,
                        ignored -> abandonedRequirements());
                rails.release(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS, 200, this::applied);
                await(() -> sink.notices.size() == 1 && loader.queue().all().isEmpty(), this::finish, 300);
            }, 300);
        }

        private String applied(byte[] requestBytes) {
            JsonObject request = parse(requestBytes);
            JsonObject answer = new JsonObject();
            answer.addProperty("contract_version", 2);
            answer.add("run_public_id", request.get("run_public_id"));
            answer.add("command_replay_identity", request.get("command_replay_identity"));
            answer.add("request_uuid", request.get("request_uuid"));
            answer.addProperty("result", "applied");
            answer.addProperty("run_revision", 4);
            answer.addProperty("replayed", false);
            return answer.toString();
        }

        private void finish() {
            check(sink.notices.getFirst().contains("\"outcome\":\"abandoned\""),
                    "terminal abandoned notice was not relayed");
            check(rails.bodies(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS).size() == 1,
                    "successful abandon was sent more than once");
            check(sink.offThreadCalls == 0, "abandon completion escaped the server thread");
            cleanup();
            helper.succeed();
        }

        private void await(Supplier<Boolean> ready, Step next, int normalTicks) {
            awaitUntil(ready, next, QuestGameTestTimeout.deadline(normalTicks));
        }

        private void awaitUntil(Supplier<Boolean> ready, Step next, long deadline) {
            helper.runAfterDelay(1, () -> guarded(() -> {
                if (ready.get()) next.run();
                else if (QuestGameTestTimeout.expired(deadline)) throw new GameTestAssertException("timed out waiting for abandon stage");
                else awaitUntil(ready, next, deadline);
            }));
        }

        private void guarded(Step step) {
            try {
                step.run();
            } catch (Throwable failure) {
                try { cleanup(); } catch (Throwable cleanupFailure) { failure.addSuppressed(cleanupFailure); }
                if (failure instanceof GameTestAssertException assertion) throw assertion;
                throw new GameTestAssertException("quest v2 abandon: " + failure);
            }
        }

        private void cleanup() {
            if (cleaned) return;
            cleaned = true;
            if (rails != null) rails.close();
            QuestV2Runtime.remove(server);
            QuestV2ClientJournal.unknown();
            if (player != null) QuestV2ConsumerGameTests.removePlayers(server, player);
            if (giver != null) giver.discard();
            if (priorCredentials.isPresent()) ServerAuthRegistry.installForGameTesting(server, priorCredentials.get());
            else ServerAuthRegistry.clear(server);
        }
    }

    private static UUID runId() {
        return UUID.fromString("40000000-0000-4000-8000-000000000001");
    }

    private static String activeJournal() {
        JsonObject page = fixture("journal.json").getAsJsonArray("pages").get(0).getAsJsonObject().deepCopy();
        while (page.getAsJsonArray("runs").size() > 1) page.getAsJsonArray("runs").remove(1);
        page.add("next_cursor", JsonNull.INSTANCE);
        return page.toString();
    }

    private static String openRequirements() {
        return fixture("requirements.json").getAsJsonObject("open").toString();
    }

    private static String abandonedRequirements() {
        JsonObject root = fixture("requirements.json").getAsJsonObject("terminal").deepCopy();
        root.addProperty("run_outcome", "abandoned");
        root.getAsJsonObject("terminal_notice").getAsJsonObject("run").addProperty("outcome", "abandoned");
        return root.toString();
    }

    private static String emptyJournal() {
        JsonObject root = new JsonObject();
        root.addProperty("contract_version", 2);
        root.add("runs", new com.google.gson.JsonArray());
        root.add("next_cursor", JsonNull.INSTANCE);
        return root.toString();
    }

    private static JsonObject parse(byte[] bytes) {
        return JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
    }

    private static JsonObject fixture(String name) {
        String resource = "/quest_platform_contract/v2-r4/" + name;
        try (InputStream stream = QuestV2AbandonGameTests.class.getResourceAsStream(resource)) {
            if (stream != null) return JsonParser.parseString(
                    new String(stream.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (IOException failure) {
            throw new IllegalStateException("unable to read released fixture " + resource, failure);
        }
        Path current = Path.of("").toAbsolutePath();
        for (int depth = 0; depth < 6 && current != null; depth++, current = current.getParent()) {
            Path candidate = current.resolve("src/test/resources/quest_platform_contract/v2-r4").resolve(name);
            if (Files.isRegularFile(candidate)) {
                try {
                    return JsonParser.parseString(Files.readString(candidate, StandardCharsets.UTF_8)).getAsJsonObject();
                } catch (IOException failure) {
                    throw new IllegalStateException("unable to read released fixture " + candidate, failure);
                }
            }
        }
        throw new IllegalStateException("missing released fixture " + resource);
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new GameTestAssertException(message);
    }
}
