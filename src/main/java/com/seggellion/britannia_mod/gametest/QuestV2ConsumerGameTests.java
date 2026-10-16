package com.seggellion.britannia_mod.gametest;

import com.google.gson.JsonArray;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.seggellion.britannia_mod.BritanniaMod;
import com.seggellion.britannia_mod.quest.v2.QuestV2Client;
import com.seggellion.britannia_mod.quest.v2.QuestV2Loader;
import com.seggellion.britannia_mod.quest.v2.QuestV2Models;
import com.seggellion.britannia_mod.quest.v2.QuestV2Protocol;
import com.seggellion.britannia_mod.server.http.RailsApiUrlResolver;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/** D-0113's real loader path with Rails replaced by a deterministic in-process contract stub. */
@GameTestHolder(BritanniaMod.MODID)
@PrefixGameTestTemplate(false)
public final class QuestV2ConsumerGameTests {
    private static final UUID RUN = UUID.fromString("40000000-0000-4000-8000-000000000001");
    private static final String CHOICE = "70000000-0000-4000-8000-000000000001";
    private QuestV2ConsumerGameTests() {}

    @GameTest(template = "service_npc_spawn_test_empty", batch = "quest_v2_choice_unavailable", timeoutTicks = 120)
    public static void choiceUnavailableRetiresTheDurableCommandTellsThePlayerAndRefreshes(GameTestHelper helper) {
        try {
            StubRails rails = new StubRails(); RecordingSink sink = new RecordingSink(); UUID player = UUID.randomUUID();
            rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL, 200, journal());
            rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS, 200, requirements());
            rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS, 422, refusal("choice_unavailable"));
            rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL, 503, "{}");
            QuestV2Loader loader = new QuestV2Loader(Files.createTempDirectory("quest-v2-gametest-"),
                    new QuestV2Client(rails), sink);
            check(loader.refresh(null, player).join(), "the initial journal did not install");
            List<QuestV2Models.Projection> before = loader.journal(player);
            check(loader.choose(null, player, RUN, CHOICE), "the unlocked choice was not accepted as an intent");
            check(loader.queue().all().isEmpty(), "choice_unavailable did not retire the durable command");
            check(rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS) == 1,
                    "choice_unavailable was retried automatically");
            check(rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL) == 2,
                    "choice_unavailable did not start a journal refresh");
            check(sink.messages.stream().anyMatch(value -> value.contains("no longer available")),
                    "the player was not told the choice is no longer available");
            check(before.equals(loader.journal(player)), "the refusal itself changed local quest state");
            helper.succeed();
        } catch (GameTestAssertException failure) {
            throw failure;
        } catch (Throwable failure) {
            throw new GameTestAssertException("quest v2 GameTest setup failed: " + failure.getMessage());
        }
    }

    private static String journal() {
        QuestV2Models.Objective objective = new QuestV2Models.Objective(
                UUID.fromString("61000000-0000-4000-8000-000000000001"), 0, 1, false);
        QuestV2Models.ObjectiveGroup group = new QuestV2Models.ObjectiveGroup(
                UUID.fromString("62000000-0000-4000-8000-000000000001"), "all", null, List.of(objective));
        QuestV2Models.Projection projection = new QuestV2Models.Projection(RUN, 4, "active", null,
                UUID.fromString("20000000-0000-4000-8000-000000000001"),
                UUID.fromString("30000000-0000-4000-8000-000000000001"),
                UUID.fromString("50000000-0000-4000-8000-000000000001"),
                new QuestV2Models.CurrentPosition(UUID.fromString("60000000-0000-4000-8000-000000000001"),
                        List.of(group), List.of(new QuestV2Models.Choice(CHOICE, false))));
        JsonObject root = JsonParser.parseString(new String(QuestV2Protocol.clientJournal(List.of(projection)),
                StandardCharsets.UTF_8)).getAsJsonObject();
        root.add("next_cursor", JsonNull.INSTANCE); return root.toString();
    }

    private static String requirements() {
        JsonObject root = new JsonObject(); root.addProperty("contract_version", 2);
        root.addProperty("run_public_id", RUN.toString()); root.addProperty("run_revision", 4);
        root.addProperty("run_status", "active"); root.add("run_outcome", JsonNull.INSTANCE);
        root.addProperty("node_public_id", "60000000-0000-4000-8000-000000000001");
        root.add("objectives", new JsonArray()); root.add("terminal_notice", JsonNull.INSTANCE); return root.toString();
    }

    private static String refusal(String reason) {
        JsonObject root = new JsonObject(); root.addProperty("contract_version", 2);
        root.addProperty("run_public_id", RUN.toString()); root.addProperty("request_uuid", UUID.randomUUID().toString());
        root.addProperty("result", "refused"); root.addProperty("reason", reason); root.addProperty("run_revision", 4);
        return root.toString();
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new GameTestAssertException(message);
    }

    private static final class StubRails implements QuestV2Client.Exchange {
        private final Map<RailsApiUrlResolver.Endpoint, ArrayDeque<QuestV2Client.Response>> answers =
                new EnumMap<>(RailsApiUrlResolver.Endpoint.class);
        private final Map<RailsApiUrlResolver.Endpoint, Integer> calls = new EnumMap<>(RailsApiUrlResolver.Endpoint.class);
        void answer(RailsApiUrlResolver.Endpoint endpoint, int status, String body) {
            answers.computeIfAbsent(endpoint, ignored -> new ArrayDeque<>()).add(
                    new QuestV2Client.Response(status, body.getBytes(StandardCharsets.UTF_8), null));
        }
        int calls(RailsApiUrlResolver.Endpoint endpoint) { return calls.getOrDefault(endpoint, 0); }
        @Override public CompletableFuture<QuestV2Client.Response> exchange(net.minecraft.server.MinecraftServer server,
                RailsApiUrlResolver.Endpoint endpoint, Map<String, String> query, byte[] body) {
            calls.merge(endpoint, 1, Integer::sum); return CompletableFuture.completedFuture(answers.get(endpoint).removeFirst());
        }
    }

    private static final class RecordingSink implements QuestV2Loader.ClientSink {
        final List<String> messages = new ArrayList<>();
        @Override public void journal(UUID playerUuid, byte[] allowlistedProjection) {}
        @Override public void terminalNotice(UUID playerUuid, byte[] fiveFieldNotice) {}
        @Override public void message(UUID playerUuid, String message) { messages.add(message); }
    }
}
