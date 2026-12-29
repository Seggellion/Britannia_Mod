package com.seggellion.britannia_mod.gametest;

import com.google.gson.JsonArray;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.seggellion.britannia_mod.BritanniaMod;
import com.seggellion.britannia_mod.client.gui.QuestV2JournalPresentation;
import com.seggellion.britannia_mod.quest.v2.QuestV2Client;
import com.seggellion.britannia_mod.quest.v2.QuestV2ClientJournal;
import com.seggellion.britannia_mod.quest.v2.QuestV2Feature;
import com.seggellion.britannia_mod.quest.v2.QuestV2Loader;
import com.seggellion.britannia_mod.quest.v2.QuestV2Runtime;
import com.seggellion.britannia_mod.server.auth.ServerAuthRegistry;
import com.seggellion.britannia_mod.server.auth.ServerCredentials;
import com.seggellion.britannia_mod.server.http.RailsApiUrlResolver;
import com.seggellion.britannia_mod.skill.SkillManager;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/** End-to-end proof that a persisted skill gain refreshes the live client without reconnecting. */
@GameTestHolder(BritanniaMod.MODID)
@PrefixGameTestTemplate(false)
public final class QuestV2SkillGainRefreshGameTests {
    private static final UUID RUN = UUID.fromString("44000000-0000-4000-8000-000000000228");
    private static final UUID NODE = UUID.fromString("55000000-0000-4000-8000-000000000228");
    private static final UUID OBJECTIVE = UUID.fromString("77000000-0000-4000-8000-000000000228");
    private static final String CHOICE = "skill-gate-choice";
    private static final int UNTHROTTLED_WALL_CLOCK_TIMEOUT_TICKS = 10_000_000;
    private static final long CLIENT_REFRESH_TIMEOUT_NANOS = TimeUnit.SECONDS.toNanos(10L);

    private QuestV2SkillGainRefreshGameTests() {}

    @GameTest(template = "service_npc_spawn_test_empty", batch = "quest_v2_skill_gain_refresh",
            timeoutTicks = UNTHROTTLED_WALL_CLOCK_TIMEOUT_TICKS)
    public static void persistedSkillGainRetriesUntilTheClientSeesCompletionWithoutReconnect(GameTestHelper helper) {
        try {
            new Scenario(helper).start();
        } catch (GameTestAssertException failure) {
            throw failure;
        } catch (Throwable failure) {
            throw new GameTestAssertException("skill-gain refresh setup failed: " + failure.getMessage());
        }
    }

    private static final class Scenario {
        private final GameTestHelper helper;
        private final MinecraftServer server;
        private final ServerPlayer player;
        private final QuestV2ConsumerGameTests.LoopbackRails rails;
        private final QuestV2ConsumerGameTests.RecordingSink sink;
        private final QuestV2Loader loader;
        private final Optional<ServerCredentials> priorCredentials;
        private int journalCallsBeforeGain;
        private int requirementCallsBeforeGain;
        private int normalGainAttempts;
        private volatile long firstRefreshNanos;
        private volatile long secondRefreshNanos;

        private Scenario(GameTestHelper helper) throws Exception {
            this.helper = helper;
            this.server = helper.getLevel().getServer();
            this.player = helper.makeMockServerPlayerInLevel();
            this.rails = new QuestV2ConsumerGameTests.LoopbackRails();
            this.sink = new QuestV2ConsumerGameTests.RecordingSink(server, Map.of(player.getUUID(), player));
            this.loader = QuestV2Loader.forGameTesting(Files.createTempDirectory("v2-skill-refresh-"),
                    new QuestV2Client(rails), sink, (pending, status, reason) -> {}, Set.of(player.getUUID()),
                    QuestV2Feature.ServerState.ENABLED);
            sink.loader = loader;
            QuestV2ClientJournal.unknown();
            QuestV2Runtime.installForGameTesting(server, loader);
            QuestV2Runtime.setChannelSupportForGameTesting(server, player.getUUID(), true);
            this.priorCredentials = ServerAuthRegistry.credentials(server);
            ServerAuthRegistry.installForGameTesting(server, ServerCredentials.forGameTesting(
                    rails.origin(), UUID.randomUUID(), "quest_v2_skill_refresh", true, Set.of(player.getUUID())));
        }

        private void start() {
            rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL, 200, ignored -> journal(false));
            rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS, 200, ignored -> requirements(false));
            QuestV2ConsumerGameTests.productionLogin(player);
            await(this::initialJournalInstalled, this::gain, 200);
        }

        private boolean initialJournalInstalled() {
            return loader.journal(player.getUUID()) != null
                    && !loader.activeRequirements(player.getUUID()).isEmpty()
                    && QuestV2ClientJournal.runs() != null;
        }

        private void gain() {
            check(QuestV2JournalPresentation.lines().stream().noneMatch(line -> line.contains("complete")),
                    "the pre-gain client journal already showed completion");
            check(QuestV2JournalPresentation.choices().size() == 1
                            && QuestV2JournalPresentation.choices().getFirst().locked(),
                    "the pre-gain choice was not locked");
            journalCallsBeforeGain = rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL);
            requirementCallsBeforeGain = rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS);

            rails.answerRepeatedly(RailsApiUrlResolver.Endpoint.SKILL_GAIN, 204, bytes -> {
                JsonObject request = com.google.gson.JsonParser.parseString(
                        new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
                check(request.get("uuid").getAsString().equals(player.getStringUUID()),
                        "skill POST used the wrong player");
                float value = request.get("value").getAsFloat();
                check(request.get("skill_name").getAsString().equals("farming")
                                && value >= 4.9f && value <= 5.0001f,
                        "skill POST did not carry the setup or threshold gain");
                return "";
            });
            // Rails' first asynchronous projection is deliberately stale; the second is complete.
            rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL, 200, ignored -> journal(false));
            rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS, 200, ignored -> {
                firstRefreshNanos = System.nanoTime();
                return requirements(false);
            });
            rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL, 200, ignored -> journal(true));
            rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS, 200, ignored -> {
                secondRefreshNanos = System.nanoTime();
                return requirements(true);
            });

            // The award path persists a sub-threshold setup value but must not refresh. The
            // ordinary gain path then crosses the objective threshold and drives the refresh.
            check(SkillManager.awardSkillGain(player, "farming", 4.9f) > 0.0f,
                    "the setup skill gain was not awarded");
            await(() -> rails.calls(RailsApiUrlResolver.Endpoint.SKILL_GAIN) == 1,
                    this::normalGain, 100);
        }

        private void normalGain() {
            if (SkillManager.trySkillGainCapped(player, "farming", true, 100.0f) <= 0.0f) {
                if (++normalGainAttempts >= 100) {
                    throw new GameTestAssertException("the ordinary skill gain never passed its gain roll");
                }
                helper.runAfterDelay(1, () -> guarded(this::normalGain));
                return;
            }
            awaitUntil(this::clientCompleted, this::finish,
                    System.nanoTime() + CLIENT_REFRESH_TIMEOUT_NANOS);
        }

        private boolean clientCompleted() {
            loader.maintain(server, player.getUUID());
            var runs = QuestV2ClientJournal.runs();
            if (runs == null || runs.size() != 1) return false;
            JsonObject position = runs.getFirst().getAsJsonObject("current_position");
            boolean complete = position.getAsJsonArray("objective_groups").get(0).getAsJsonObject()
                    .getAsJsonArray("objectives").get(0).getAsJsonObject().get("complete").getAsBoolean();
            return complete && !position.getAsJsonArray("choices").get(0).getAsJsonObject()
                    .get("locked").getAsBoolean();
        }

        private void finish() {
            check(rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL) == journalCallsBeforeGain + 2,
                    "the skill refresh did not make exactly the stale and completed journal reads");
            check(rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS) == requirementCallsBeforeGain + 2,
                    "the skill refresh did not exercise the bounded retry");
            long retryDelayNanos = secondRefreshNanos - firstRefreshNanos;
            check(firstRefreshNanos != 0L && secondRefreshNanos != 0L
                            && retryDelayNanos >= TimeUnit.MILLISECONDS.toNanos(
                            QuestV2Loader.SKILL_GAIN_REFRESH_DELAY_MILLIS - 100L),
                    "the stale skill refresh retried before the named delay elapsed");
            check(rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_OBSERVATIONS) == 0,
                    "the skill gain incorrectly created a quest observation");
            check(rails.calls(RailsApiUrlResolver.Endpoint.SKILL_GAIN) == 2,
                    "the award and ordinary gain paths were not both persisted");
            check(sink.helloPlayers.size() == 1,
                    "the journal only completed after another login/hello");
            check(QuestV2JournalPresentation.lines().stream().anyMatch(line -> line.contains("5/5 complete")),
                    "the client presentation did not show the completed skill objective");
            check(QuestV2JournalPresentation.choices().size() == 1
                            && !QuestV2JournalPresentation.choices().getFirst().locked(),
                    "the client presentation did not unlock the choice");
            check(sink.offThreadCalls == 0, "skill refresh touched client state off the server thread");
            cleanup();
            helper.succeed();
        }

        private void await(Supplier<Boolean> ready, Runnable next, int remaining) {
            helper.runAfterDelay(1, () -> guarded(() -> {
                if (ready.get()) next.run();
                else if (remaining == 0) throw new GameTestAssertException("timed out waiting for skill refresh");
                else await(ready, next, remaining - 1);
            }));
        }

        private void awaitUntil(Supplier<Boolean> ready, Runnable next, long deadlineNanos) {
            helper.runAfterDelay(1, () -> guarded(() -> {
                if (ready.get()) next.run();
                else if (System.nanoTime() >= deadlineNanos) {
                    throw new GameTestAssertException("timed out waiting for skill refresh");
                } else awaitUntil(ready, next, deadlineNanos);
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
            QuestV2Runtime.remove(server);
            QuestV2ClientJournal.unknown();
            rails.close();
            QuestV2ConsumerGameTests.removePlayers(server, player);
            if (priorCredentials.isPresent()) ServerAuthRegistry.installForGameTesting(server, priorCredentials.get());
            else ServerAuthRegistry.clear(server);
        }
    }

    private static String journal(boolean complete) {
        JsonObject root = new JsonObject();
        root.addProperty("contract_version", 2);
        JsonObject projection = new JsonObject();
        projection.addProperty("contract_version", 2);
        JsonObject run = new JsonObject();
        run.addProperty("public_id", RUN.toString());
        run.addProperty("status", "active");
        run.add("outcome", JsonNull.INSTANCE);
        run.addProperty("revision", complete ? 2 : 1);
        run.addProperty("quest_definition_public_id", "11000000-0000-4000-8000-000000000228");
        run.addProperty("quest_version_public_id", "22000000-0000-4000-8000-000000000228");
        run.addProperty("quest_publication_public_id", "33000000-0000-4000-8000-000000000228");
        run.addProperty("quest_title", "A Practiced Hand");
        run.addProperty("quest_summary", "Raise Farming to five.");
        projection.add("run", run);

        JsonObject position = new JsonObject();
        position.addProperty("node_public_id", NODE.toString());
        JsonObject objective = new JsonObject();
        objective.addProperty("public_id", OBJECTIVE.toString());
        objective.addProperty("progress", complete ? 5 : 0);
        objective.addProperty("target", 5);
        objective.addProperty("complete", complete);
        objective.addProperty("label", "Farming skill");
        JsonObject group = new JsonObject();
        group.addProperty("public_id", "66000000-0000-4000-8000-000000000228");
        group.addProperty("composition", "all");
        JsonArray groupedObjectives = new JsonArray(); groupedObjectives.add(objective);
        group.add("objectives", groupedObjectives);
        JsonArray groups = new JsonArray(); groups.add(group); position.add("objective_groups", groups);
        position.add("objectives", new JsonArray());
        JsonObject choice = new JsonObject();
        choice.addProperty("key", CHOICE); choice.addProperty("locked", !complete);
        choice.addProperty("label", "Choose the harvest");
        JsonArray choices = new JsonArray(); choices.add(choice); position.add("choices", choices);
        projection.add("current_position", position);
        JsonArray runs = new JsonArray(); runs.add(projection); root.add("runs", runs);
        root.add("next_cursor", JsonNull.INSTANCE);
        return root.toString();
    }

    private static String requirements(boolean complete) {
        JsonObject root = new JsonObject();
        root.addProperty("contract_version", 2);
        root.addProperty("run_public_id", RUN.toString());
        root.addProperty("run_revision", complete ? 2 : 1);
        root.addProperty("run_status", "active");
        root.add("run_outcome", JsonNull.INSTANCE);
        root.addProperty("node_public_id", NODE.toString());
        JsonObject objective = new JsonObject();
        objective.addProperty("public_id", OBJECTIVE.toString());
        objective.addProperty("objective_type", "skill_attainment");
        objective.addProperty("reference_type", "skill");
        objective.addProperty("reference_key", "farming");
        objective.addProperty("quantity", 5);
        objective.addProperty("comparator", "at_least");
        objective.addProperty("progress_policy", "current_possession");
        objective.add("activation_public_id", JsonNull.INSTANCE);
        objective.addProperty("complete", complete);
        JsonArray objectives = new JsonArray(); objectives.add(objective); root.add("objectives", objectives);
        root.add("terminal_notice", JsonNull.INSTANCE);
        return root.toString();
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new GameTestAssertException(message);
    }
}
