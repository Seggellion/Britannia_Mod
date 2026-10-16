package com.seggellion.britannia_mod.gametest;

import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.seggellion.britannia_mod.BritanniaMod;
import com.seggellion.britannia_mod.client.gui.QuestV2JournalPresentation;
import com.seggellion.britannia_mod.network.payload.ClientboundQuestV2Payload;
import com.seggellion.britannia_mod.network.payload.ServerboundQuestV2NoticeAckPayload;
import com.seggellion.britannia_mod.quest.v2.QuestV2Client;
import com.seggellion.britannia_mod.quest.v2.QuestV2ClientJournal;
import com.seggellion.britannia_mod.quest.v2.QuestV2Loader;
import com.seggellion.britannia_mod.quest.v2.QuestV2Models;
import com.seggellion.britannia_mod.quest.v2.QuestV2QueueStore;
import com.seggellion.britannia_mod.server.http.RailsApiUrlResolver;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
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
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;
import java.util.function.Supplier;

/** Fixture-driven consumer coverage over a real loopback HTTP boundary. */
@GameTestHolder(BritanniaMod.MODID)
@PrefixGameTestTemplate(false)
public final class QuestV2ConsumerGameTests {
    private static final UUID RUN = UUID.fromString("40000000-0000-4000-8000-000000000001");
    private static final String CHOICE = "80000000-0000-4000-8000-000000000010";

    private QuestV2ConsumerGameTests() {}

    @GameTest(template = "service_npc_spawn_test_empty", batch = "quest_v2_loopback_matrix", timeoutTicks = 400)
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

    @GameTest(template = "service_npc_spawn_test_empty", batch = "quest_v2_loopback_restart", timeoutTicks = 240)
    public static void restartReusesTheDurableCommandIdentityAndBody(GameTestHelper helper) {
        try {
            new RestartScenario(helper).start();
        } catch (GameTestAssertException failure) {
            throw failure;
        } catch (Throwable failure) {
            throw new GameTestAssertException("quest v2 restart setup failed: " + failure.getMessage());
        }
    }

    private static final class MatrixScenario {
        private final GameTestHelper helper;
        private final MinecraftServer server;
        private final LoopbackRails rails;
        private final RecordingSink sink;
        private final QuestV2Loader loader;
        private final UUID first = UUID.randomUUID();
        private final UUID second = UUID.randomUUID();
        private final List<String> removals = new ArrayList<>();
        private int commandCalls;
        private int expectedJournalCalls;
        private List<QuestV2Models.Projection> beforeChoiceUnavailable;

        MatrixScenario(GameTestHelper helper) throws Exception {
            this.helper = helper;
            this.server = helper.getLevel().getServer();
            this.rails = new LoopbackRails();
            this.sink = new RecordingSink(server);
            this.loader = new QuestV2Loader(Files.createTempDirectory("quest-v2-matrix-"),
                    new QuestV2Client(rails), sink,
                    (pending, status, reason) -> removals.add(status + ":" + reason));
            this.sink.loader = loader;
            QuestV2ClientJournal.unknown();
        }

        void start() {
            journalCycle(rails, false); journalCycle(rails, false);
            loader.refresh(server, first).thenCompose(firstLoaded -> {
                check(firstLoaded, "first player's fixture journal did not load");
                return loader.refresh(server, second);
            }).whenComplete((secondLoaded, failure) -> guarded(() -> {
                check(failure == null && Boolean.TRUE.equals(secondLoaded), "second player's fixture journal did not load");
                check(loader.journal(first).size() == 1 && loader.journal(second).size() == 1,
                        "two players did not retain independent journals");
                check(sink.journalPlayers.containsAll(List.of(first, second)), "both players were not sent a journal");
                check(rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS) == 2,
                        "requirements were not read for both open runs");
                lockedChoice();
            }));
        }

        private void lockedChoice() throws Exception {
            UUID lockedPlayer = UUID.randomUUID();
            journalCycle(rails, true);
            QuestV2Loader locked = new QuestV2Loader(Files.createTempDirectory("quest-v2-locked-"),
                    new QuestV2Client(rails), sink);
            locked.refresh(server, lockedPlayer).whenComplete((loaded, failure) -> guarded(() -> {
                check(failure == null && Boolean.TRUE.equals(loaded), "locked fixture journal did not load");
                int before = rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS);
                check(!locked.choose(server, lockedPlayer, RUN, CHOICE), "locked choice was sent");
                check(rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS) == before,
                        "locked choice reached loopback Rails");
                staleRevision();
            }));
        }

        private void staleRevision() throws Exception {
            rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS, 409,
                    request -> correlatedRefusal(commandReplay().getAsJsonObject("conflict_response"),
                            request, "stale_revision"));
            journalCycle(rails, false);
            expectedJournalCalls = rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL) + 2;
            commandCalls = rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS);
            check(loader.choose(server, first, RUN, CHOICE), "unlocked fixture choice was not sent");
            await(() -> rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS) == commandCalls + 1
                    && rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL) == expectedJournalCalls
                    && loader.queue().all().isEmpty(), this::afterStale, 80);
        }

        private void afterStale() throws Exception {
            check(sink.messages.stream().anyMatch(value -> value.contains("refreshed")), "stale_revision did not tell the player");
            beforeChoiceUnavailable = loader.journal(first);
            JsonObject fixtureResponse = commandRefusals().getAsJsonArray("cases").get(0)
                    .getAsJsonObject().getAsJsonObject("response");
            rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS, 422,
                    request -> correlatedRefusal(fixtureResponse, request, "choice_unavailable"));
            journalCycle(rails, false);
            expectedJournalCalls = rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL) + 2;
            commandCalls = rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS);
            check(loader.choose(server, first, RUN, CHOICE), "choice_unavailable intent was not queued");
            await(() -> rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS) == commandCalls + 1
                    && rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL) == expectedJournalCalls
                    && loader.queue().all().isEmpty(), this::afterChoiceUnavailable, 80);
        }

        private void afterChoiceUnavailable() throws Exception {
            check(sink.messages.stream().anyMatch(value -> value.contains("no longer available")),
                    "choice_unavailable did not tell the player");
            check(beforeChoiceUnavailable.equals(loader.journal(first)), "choice_unavailable changed local quest state");
            check(removals.contains("422:choice_unavailable"), "choice_unavailable queue removal was not logged");
            JsonObject revoked = capabilityMatrix().getAsJsonObject("refusal");
            rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS, 422,
                    request -> correlatedRefusal(revoked, request, "unsupported_capability"));
            commandCalls = rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS);
            check(loader.choose(server, first, RUN, CHOICE), "revoked-capability command was not queued");
            await(() -> rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS) == commandCalls + 1
                    && loader.queue().all().isEmpty(), this::replayAndTerminal, 80);
        }

        private void replayAndTerminal() throws Exception {
            check(sink.messages.stream().filter("That choice is no longer available."::equals).count() == 1,
                    "unsupported_capability was handled as choice_unavailable");
            rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS, 200,
                    request -> correlatedSuccess(commandReplay().getAsJsonObject("replay_response"), request));
            rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS, 200,
                    ignored -> fixture("requirements.json").getAsJsonObject("terminal").toString());
            rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL, 200, ignored -> emptyJournal());
            expectedJournalCalls = rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL) + 1;
            commandCalls = rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS);
            check(loader.choose(server, first, RUN, CHOICE), "replay command was not queued");
            await(() -> rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS) == commandCalls + 1
                    && rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL) == expectedJournalCalls
                    && loader.queue().all().isEmpty() && sink.notices.size() == 1,
                    this::finish, 100);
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
            QuestV2ClientJournal.unknown(); rails.close(); helper.succeed();
        }

        private void await(Supplier<Boolean> ready, ThrowingRunnable next, int attempts) {
            helper.runAfterDelay(1, () -> guarded(() -> {
                if (ready.get()) helper.runAfterDelay(1, () -> guarded(next));
                else if (attempts == 0) helper.fail("timed out waiting for loopback Rails completion");
                else await(ready, next, attempts - 1);
            }));
        }

        private void guarded(ThrowingRunnable action) {
            try { action.run(); }
            catch (Throwable failure) { rails.close(); helper.fail(failure.getMessage()); }
        }
    }

    private static final class RestartScenario {
        private final GameTestHelper helper;
        private final MinecraftServer server;
        private final LoopbackRails rails;
        private final RecordingSink sink;
        private final Path durableDirectory;
        private final UUID player = UUID.randomUUID();
        private final QuestV2Loader first;

        RestartScenario(GameTestHelper helper) throws Exception {
            this.helper = helper; this.server = helper.getLevel().getServer(); this.rails = new LoopbackRails();
            this.sink = new RecordingSink(server); this.durableDirectory = Files.createTempDirectory("quest-v2-restart-");
            this.first = new QuestV2Loader(durableDirectory, new QuestV2Client(rails), sink);
            this.sink.loader = first;
        }

        void start() {
            journalCycle(rails, false);
            rails.hold(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS);
            first.refresh(server, player).whenComplete((loaded, failure) -> guarded(() -> {
                check(failure == null && Boolean.TRUE.equals(loaded), "restart fixture journal did not load");
                check(first.choose(server, player, RUN, CHOICE), "restart command was not queued");
                await(() -> rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS) == 1,
                        this::restart, 80);
            }));
        }

        private void restart() throws Exception {
            QuestV2QueueStore.Pending durable = first.queue().all().getFirst();
            rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS, 200,
                    request -> correlatedSuccess(commandReplay().getAsJsonObject("replay_response"), request));
            rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS, 200,
                    ignored -> fixture("requirements.json").getAsJsonObject("open").toString());
            journalCycle(rails, false);
            QuestV2Loader restarted = new QuestV2Loader(durableDirectory, new QuestV2Client(rails), sink);
            sink.loader = restarted;
            restarted.retryDue(server, player);
            await(() -> rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS) == 2
                    && rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL) == 4
                    && rails.calls(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS) == 3
                    && restarted.queue().all().isEmpty(), () -> finish(durable), 100);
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
            rails.close(); helper.succeed();
        }

        private void await(Supplier<Boolean> ready, ThrowingRunnable next, int attempts) {
            helper.runAfterDelay(1, () -> guarded(() -> {
                if (ready.get()) helper.runAfterDelay(1, () -> guarded(next));
                else if (attempts == 0) helper.fail("timed out waiting for restart loopback completion");
                else await(ready, next, attempts - 1);
            }));
        }

        private void guarded(ThrowingRunnable action) {
            try { action.run(); }
            catch (Throwable failure) { rails.close(); helper.fail(failure.getMessage()); }
        }
    }

    private static void journalCycle(LoopbackRails rails, boolean locked) {
        JsonObject fixture = fixture("journal.json");
        JsonObject first = fixture.getAsJsonArray("pages").get(0).getAsJsonObject().deepCopy();
        if (locked) first.getAsJsonArray("runs").get(0).getAsJsonObject()
                .getAsJsonObject("current_position").getAsJsonArray("choices")
                .get(0).getAsJsonObject().addProperty("locked", true);
        rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL, 200, ignored -> first.toString());
        rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL, 200,
                ignored -> fixture.getAsJsonArray("pages").get(1).toString());
        rails.answer(RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS, 200,
                ignored -> fixture("requirements.json").getAsJsonObject("open").toString());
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

    private static JsonObject commandReplay() { return fixture("command_replay.json"); }
    private static JsonObject commandRefusals() { return fixture("command_refusals.json"); }
    private static JsonObject capabilityMatrix() { return fixture("capability_matrix.json"); }

    private static JsonObject fixture(String name) {
        String path = "/quest_platform_contract/v2-r2/" + name;
        try (InputStream stream = QuestV2ConsumerGameTests.class.getResourceAsStream(path)) {
            if (stream != null) {
                return JsonParser.parseString(new String(stream.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
            }
        } catch (IOException failure) {
            throw new IllegalStateException("unable to read released fixture " + path, failure);
        }
        Path current = Path.of("").toAbsolutePath();
        for (int depth = 0; depth < 6 && current != null; depth++, current = current.getParent()) {
            Path candidate = current.resolve("src/test/resources/quest_platform_contract/v2-r2").resolve(name);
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

    private static final class RecordingSink implements QuestV2Loader.ClientSink {
        private final MinecraftServer server;
        private QuestV2Loader loader;
        final List<String> messages = new ArrayList<>(), notices = new ArrayList<>(), journals = new ArrayList<>();
        final List<UUID> journalPlayers = new ArrayList<>();
        int offThreadCalls;
        RecordingSink(MinecraftServer server) { this.server = server; }
        private void threadCheck() { if (!server.isSameThread()) offThreadCalls++; }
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
        @Override public boolean terminalNotice(UUID playerUuid, byte[] fiveFieldNotice) {
            threadCheck(); notices.add(new String(fiveFieldNotice, StandardCharsets.UTF_8));
            ServerboundQuestV2NoticeAckPayload acknowledgement = null;
            for (ClientboundQuestV2Payload frame : ClientboundQuestV2Payload.fragments(
                    ClientboundQuestV2Payload.Kind.TERMINAL_NOTICE, fiveFieldNotice)) {
                ServerboundQuestV2NoticeAckPayload completed = ClientboundQuestV2Payload.handle(frame);
                if (completed != null) acknowledgement = completed;
            }
            if (acknowledgement != null && loader != null) {
                ServerboundQuestV2NoticeAckPayload receipt = acknowledgement;
                server.execute(() -> loader.acknowledgeTerminalNotice(server, playerUuid,
                        receipt.runPublicId(), receipt.revision(), receipt.outcome()));
            }
            return false;
        }
        @Override public void message(UUID playerUuid, String message) { threadCheck(); messages.add(message); }
    }

    private record Reply(int status, Function<byte[], String> body, boolean hold) {}

    private static final class LoopbackRails implements QuestV2Client.Exchange, AutoCloseable {
        private final HttpServer server;
        private final HttpClient client = HttpClient.newHttpClient();
        private final RailsApiUrlResolver urls;
        private final Map<RailsApiUrlResolver.Endpoint, ArrayDeque<Reply>> replies = new EnumMap<>(RailsApiUrlResolver.Endpoint.class);
        private final Map<RailsApiUrlResolver.Endpoint, Integer> calls = new EnumMap<>(RailsApiUrlResolver.Endpoint.class);
        private final Map<RailsApiUrlResolver.Endpoint, List<byte[]>> bodies = new EnumMap<>(RailsApiUrlResolver.Endpoint.class);

        LoopbackRails() throws IOException {
            server = HttpServer.create(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0);
            server.createContext("/", this::serve); server.start();
            urls = RailsApiUrlResolver.fromServiceOrigin(URI.create("http://127.0.0.1:" + server.getAddress().getPort()));
        }

        synchronized void answer(RailsApiUrlResolver.Endpoint endpoint, int status, Function<byte[], String> body) {
            replies.computeIfAbsent(endpoint, ignored -> new ArrayDeque<>()).add(new Reply(status, body, false));
        }
        synchronized void hold(RailsApiUrlResolver.Endpoint endpoint) {
            replies.computeIfAbsent(endpoint, ignored -> new ArrayDeque<>()).add(new Reply(0, ignored -> "", true));
        }
        synchronized int calls(RailsApiUrlResolver.Endpoint endpoint) { return calls.getOrDefault(endpoint, 0); }
        synchronized List<byte[]> bodies(RailsApiUrlResolver.Endpoint endpoint) {
            return bodies.getOrDefault(endpoint, List.of()).stream().map(byte[]::clone).toList();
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
                ArrayDeque<Reply> queue = replies.get(endpoint);
                if (queue == null || queue.isEmpty()) throw new IOException("unexpected loopback request " + endpoint);
                reply = queue.removeFirst();
            }
            if (reply.hold()) return;
            byte[] response = reply.body().apply(requestBody).getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(reply.status(), response.length);
            exchange.getResponseBody().write(response); exchange.close();
        }

        private static RailsApiUrlResolver.Endpoint endpoint(String path) throws IOException {
            return switch (path) {
                case "/api/v2/quests/offers" -> RailsApiUrlResolver.Endpoint.QUEST_V2_OFFERS;
                case "/api/v2/quests/acceptances" -> RailsApiUrlResolver.Endpoint.QUEST_V2_ACCEPTANCES;
                case "/api/v2/quests/commands" -> RailsApiUrlResolver.Endpoint.QUEST_V2_COMMANDS;
                case "/api/v2/quests/journal" -> RailsApiUrlResolver.Endpoint.QUEST_V2_JOURNAL;
                case "/api/v2/quests/requirements" -> RailsApiUrlResolver.Endpoint.QUEST_V2_REQUIREMENTS;
                default -> throw new IOException("unexpected loopback path " + path);
            };
        }
        @Override public void close() { server.stop(0); }
    }
}
