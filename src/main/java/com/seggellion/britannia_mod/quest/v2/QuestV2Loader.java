package com.seggellion.britannia_mod.quest.v2;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import net.minecraft.server.MinecraftServer;
import org.slf4j.Logger;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Clock;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;

/** Coordinates durable writes, atomic journal paging, requirements reads, and client redaction. */
public final class QuestV2Loader {
    private static final Logger LOGGER = LogUtils.getLogger();
    public interface ClientSink {
        default void v2Mode(UUID playerUuid) {}
        void journal(UUID playerUuid, byte[] allowlistedProjection);
        /** Returns true only when the client has acknowledged applying this notice. */
        boolean terminalNotice(UUID playerUuid, byte[] fiveFieldNotice);
        void message(UUID playerUuid, String message);
    }

    @FunctionalInterface
    public interface QueueRemovalLogger {
        void removed(QuestV2QueueStore.Pending pending, int status, String reason);
    }

    public record Offer(UUID questDefinitionPublicId, UUID questVersionPublicId,
                        UUID questPublicationPublicId) {}

    private final QuestV2Client client;
    private final QuestV2QueueStore queue;
    private final QuestV2FollowupStore followups;
    private final QuestV2NoticeStore notices;
    private final QuestV2ModeStore modes;
    private final ClientSink sink;
    private final QueueRemovalLogger removalLogger;
    private final Clock clock;
    private final Map<UUID, List<QuestV2Models.Projection>> journals = new HashMap<>();
    private final Map<UUID, Map<UUID, QuestV2Models.Requirements>> requirements = new HashMap<>();
    private final Map<UUID, List<Offer>> offers = new HashMap<>();
    private final Set<UUID> inFlight = ConcurrentHashMap.newKeySet();
    private final Set<UUID> journalRefreshInFlight = ConcurrentHashMap.newKeySet();
    private final Set<UUID> journalRefreshRequested = new HashSet<>();
    private final Map<UUID, Long> journalRefreshDue = new HashMap<>();
    private final Map<UUID, Map<UUID, Long>> requirementRefreshDue = new HashMap<>();
    private final Set<RequirementKey> requirementReadsInFlight = ConcurrentHashMap.newKeySet();
    private final Set<RequirementKey> requirementReadRequested = new HashSet<>();

    private record RequirementKey(UUID playerUuid, UUID runPublicId) {}

    public QuestV2Loader(Path durableDirectory, QuestV2Client client, ClientSink sink) throws IOException {
        this(durableDirectory, client, sink, Clock.systemUTC(), QuestV2Loader::logRemoval);
    }

    public QuestV2Loader(Path durableDirectory, QuestV2Client client, ClientSink sink,
                         QueueRemovalLogger removalLogger) throws IOException {
        this(durableDirectory, client, sink, Clock.systemUTC(), removalLogger);
    }

    QuestV2Loader(Path durableDirectory, QuestV2Client client, ClientSink sink, Clock clock) throws IOException {
        this(durableDirectory, client, sink, clock, QuestV2Loader::logRemoval);
    }

    private QuestV2Loader(Path durableDirectory, QuestV2Client client, ClientSink sink, Clock clock,
                          QueueRemovalLogger removalLogger) throws IOException {
        this.client = Objects.requireNonNull(client); this.sink = Objects.requireNonNull(sink);
        this.clock = Objects.requireNonNull(clock); this.removalLogger = Objects.requireNonNull(removalLogger);
        this.queue = new QuestV2QueueStore(durableDirectory.resolve("queue"));
        this.followups = new QuestV2FollowupStore(durableDirectory.resolve("followups"));
        this.notices = new QuestV2NoticeStore(durableDirectory.resolve("notices"));
        this.modes = new QuestV2ModeStore(durableDirectory.resolve("modes"));
    }

    public synchronized List<QuestV2Models.Projection> journal(UUID playerUuid) {
        return journals.containsKey(playerUuid) ? List.copyOf(journals.get(playerUuid)) : null;
    }

    public QuestV2QueueStore queue() { return queue; }

    public boolean isV2Player(UUID playerUuid) { return modes.contains(playerUuid); }

    public boolean hasPendingRequests(UUID playerUuid) {
        return queue.hasPending(playerUuid) || followups.hasPending(playerUuid);
    }

    /** Announces the durable cohort before any fallible refresh, then resumes all durable work. */
    public void login(MinecraftServer server, UUID playerUuid) {
        retryDue(server, playerUuid);
        if (!modes.contains(playerUuid)) return;
        sink.v2Mode(playerUuid);
        retryRequirements(server, playerUuid);
        refresh(server, playerUuid);
    }

    public CompletableFuture<List<Offer>> offers(MinecraftServer server, UUID playerUuid) {
        return client.offers(server, playerUuid).thenApplyAsync(response -> {
            synchronized (this) { offers.remove(playerUuid); }
            if (response.status() != 200) return List.of();
            JsonObject root = QuestV2Protocol.parseEnvelope(response.body());
            JsonArray array = root.getAsJsonArray("offers");
            List<Offer> result = new ArrayList<>();
            for (JsonElement value : array) {
                JsonObject item = value.getAsJsonObject();
                if (!item.keySet().equals(Set.of("quest_definition_public_id", "quest_version_public_id",
                        "quest_publication_public_id"))) throw new IllegalArgumentException("offer field set");
                result.add(new Offer(UUID.fromString(item.get("quest_definition_public_id").getAsString()),
                        UUID.fromString(item.get("quest_version_public_id").getAsString()),
                        UUID.fromString(item.get("quest_publication_public_id").getAsString())));
            }
            List<Offer> installed = List.copyOf(result);
            synchronized (this) { offers.put(playerUuid, installed); }
            return installed;
        }, completionExecutor(server));
    }

    public boolean accept(MinecraftServer server, UUID playerUuid, UUID questDefinitionPublicId) throws IOException {
        synchronized (this) {
            if (offers.getOrDefault(playerUuid, List.of()).stream()
                    .noneMatch(offer -> offer.questDefinitionPublicId().equals(questDefinitionPublicId))) {
                sink.message(playerUuid, "That quest is not available from this shard.");
                return false;
            }
        }
        UUID identity = UUID.randomUUID();
        JsonObject body = new JsonObject(); body.addProperty("contract_version", 2);
        body.addProperty("player_uuid", playerUuid.toString());
        body.addProperty("quest_definition_public_id", questDefinitionPublicId.toString());
        body.addProperty("acceptance_replay_identity", identity.toString());
        QuestV2QueueStore.Pending pending = pending(playerUuid, QuestV2QueueStore.Kind.ACCEPTANCE, identity, body);
        if (!queue.enqueue(pending)) { sink.message(playerUuid, "The quest request queue is full; try again later."); return false; }
        send(server, pending);
        return true;
    }

    /** Returns false without enqueueing when the key is absent or locked in the installed journal. */
    public boolean choose(MinecraftServer server, UUID playerUuid, UUID runPublicId, String choiceKey) throws IOException {
        QuestV2Models.Projection run;
        synchronized (this) {
            run = journals.getOrDefault(playerUuid, List.of()).stream()
                    .filter(value -> value.runPublicId().equals(runPublicId)).findFirst().orElse(null);
        }
        if (run == null || run.unlockedChoice(choiceKey) == null) {
            sink.message(playerUuid, "That choice is locked or no longer available.");
            return false;
        }
        UUID identity = UUID.randomUUID();
        JsonObject body = new JsonObject(); body.addProperty("contract_version", 2);
        body.addProperty("run_public_id", runPublicId.toString());
        body.addProperty("command_replay_identity", identity.toString());
        body.addProperty("request_uuid", UUID.randomUUID().toString());
        body.addProperty("expected_revision", run.revision());
        JsonObject command = new JsonObject(); command.addProperty("kind", "choose"); command.addProperty("choice_key", choiceKey);
        body.add("command", command);
        QuestV2QueueStore.Pending pending = pending(playerUuid, QuestV2QueueStore.Kind.COMMAND, identity, body);
        if (!queue.enqueue(pending)) { sink.message(playerUuid, "The quest request queue is full; try again later."); return false; }
        send(server, pending);
        return true;
    }

    public void retryDue(MinecraftServer server, UUID playerUuid) {
        for (QuestV2QueueStore.Pending pending : queue.due(playerUuid, clock.millis())) send(server, pending);
    }

    /** Runs from the server tick: durable writes and failed/UNKNOWN journal reads both make progress. */
    public void maintain(MinecraftServer server, UUID playerUuid) {
        retryDue(server, playerUuid);
        retryRequirements(server, playerUuid);
        Long due;
        synchronized (this) { due = journalRefreshDue.get(playerUuid); }
        if (due != null && due <= clock.millis()) refresh(server, playerUuid);
    }

    public CompletableFuture<Boolean> refresh(MinecraftServer server, UUID playerUuid) {
        synchronized (this) {
            if (!journalRefreshInFlight.add(playerUuid)) {
                journalRefreshRequested.add(playerUuid);
                return CompletableFuture.completedFuture(false);
            }
        }
        List<QuestV2Models.Projection> assembled = new ArrayList<>();
        CompletableFuture<Boolean> attempt = readPage(server, playerUuid, null, assembled).thenComposeAsync(complete -> {
            if (!complete) return CompletableFuture.completedFuture(false);
            try {
                if (!assembled.isEmpty()) {
                    modes.activate(playerUuid);
                    sink.v2Mode(playerUuid);
                }
            } catch (IOException durableFailure) {
                return CompletableFuture.failedFuture(durableFailure);
            }
            return readAllRequirements(server, playerUuid, assembled).thenApplyAsync(requirementsRead -> {
                if (!requirementsRead) return false;
                if (modes.contains(playerUuid)) {
                    List<QuestV2Models.Projection> visible = withoutTerminalRuns(playerUuid, assembled);
                    synchronized (this) { journals.put(playerUuid, visible); }
                    sink.journal(playerUuid, QuestV2Protocol.clientJournal(visible));
                }
                return true;
            }, completionExecutor(server));
        }, completionExecutor(server));
        return attempt.whenCompleteAsync((complete, failure) -> {
            boolean refreshAgain;
            synchronized (this) {
                journalRefreshInFlight.remove(playerUuid);
                refreshAgain = journalRefreshRequested.remove(playerUuid);
                if (failure == null && Boolean.TRUE.equals(complete)) journalRefreshDue.remove(playerUuid);
                else journalRefreshDue.put(playerUuid, clock.millis() + 10_000);
            }
            if (refreshAgain) refresh(server, playerUuid);
        }, completionExecutor(server));
    }

    private synchronized List<QuestV2Models.Projection> withoutTerminalRuns(
            UUID playerUuid, List<QuestV2Models.Projection> assembled) {
        Map<UUID, QuestV2Models.Requirements> playerRequirements =
                requirements.getOrDefault(playerUuid, Map.of());
        return assembled.stream().filter(run -> {
            QuestV2Models.Requirements known = playerRequirements.get(run.runPublicId());
            return known == null || known.terminalNotice() == null;
        }).toList();
    }

    private CompletableFuture<Boolean> readPage(MinecraftServer server, UUID playerUuid, String cursor,
                                                List<QuestV2Models.Projection> assembled) {
        return client.journal(server, playerUuid, cursor).thenComposeAsync(response -> {
            if (response.status() != 200) return CompletableFuture.completedFuture(false);
            try {
                QuestV2Models.JournalPage page = QuestV2Protocol.parseJournal(response.body());
                assembled.addAll(page.runs());
                return page.nextCursor() == null ? CompletableFuture.completedFuture(true)
                        : readPage(server, playerUuid, page.nextCursor(), assembled);
            } catch (RuntimeException malformed) {
                LOGGER.warn("Quest v2 journal page rejected player={} reason=malformed_response", playerUuid);
                return CompletableFuture.completedFuture(false);
            }
        }, completionExecutor(server));
    }

    private CompletableFuture<Boolean> readAllRequirements(MinecraftServer server, UUID playerUuid,
                                                           List<QuestV2Models.Projection> runs) {
        return readRequirementsForRuns(server, playerUuid,
                runs.stream().map(QuestV2Models.Projection::runPublicId).toList());
    }

    private CompletableFuture<Boolean> readRequirementsForRuns(MinecraftServer server, UUID playerUuid,
                                                               List<UUID> runPublicIds) {
        List<CompletableFuture<Boolean>> reads = new ArrayList<>();
        for (UUID runPublicId : runPublicIds) reads.add(readRequirements(server, playerUuid, runPublicId));
        return CompletableFuture.allOf(reads.toArray(CompletableFuture[]::new))
                .thenApplyAsync(ignored -> reads.stream().allMatch(CompletableFuture::join), completionExecutor(server));
    }

    private CompletableFuture<Boolean> readRequirements(MinecraftServer server, UUID playerUuid, UUID runPublicId) {
        RequirementKey key = new RequirementKey(playerUuid, runPublicId);
        synchronized (this) {
            if (!requirementReadsInFlight.add(key)) {
                requirementReadRequested.add(key);
                return CompletableFuture.completedFuture(false);
            }
        }
        return client.requirements(server, playerUuid, runPublicId).thenApplyAsync(response -> {
            if (response.status() != 200) {
                scheduleRequirementRetry(playerUuid, runPublicId);
                return false;
            }
            try {
                QuestV2Models.Requirements parsed = QuestV2Protocol.parseRequirements(response.body());
                if (!parsed.runPublicId().equals(runPublicId)) throw new IllegalArgumentException("requirements run correlation");
                synchronized (this) { requirements.computeIfAbsent(playerUuid, ignored -> new HashMap<>()).put(runPublicId, parsed); }
                if (parsed.terminalNotice() != null && !notices.delivered(playerUuid, runPublicId)) {
                    if (!sink.terminalNotice(playerUuid, QuestV2Protocol.clientTerminalNotice(parsed.terminalNotice()))) {
                        scheduleRequirementRetry(playerUuid, runPublicId);
                        return false;
                    }
                    notices.markDelivered(playerUuid, runPublicId);
                }
                if (parsed.terminalNotice() != null) {
                    synchronized (this) {
                        journals.computeIfPresent(playerUuid, (ignored, current) -> current.stream()
                                .filter(run -> !run.runPublicId().equals(runPublicId)).toList());
                    }
                }
                followups.complete(playerUuid, runPublicId);
                clearRequirementRetry(playerUuid, runPublicId);
                return true;
            } catch (IOException durableFailure) {
                LOGGER.error("Quest v2 terminal notice proof failed player={} run={}", playerUuid, runPublicId, durableFailure);
                scheduleRequirementRetry(playerUuid, runPublicId);
                return false;
            } catch (RuntimeException malformed) {
                LOGGER.warn("Quest v2 requirements rejected player={} run={} reason=malformed_response", playerUuid, runPublicId);
                scheduleRequirementRetry(playerUuid, runPublicId);
                return false;
            }
        }, completionExecutor(server)).whenCompleteAsync((ignored, failure) -> {
            boolean readAgain;
            synchronized (this) {
                requirementReadsInFlight.remove(key);
                readAgain = requirementReadRequested.remove(key);
                if (failure != null) scheduleRequirementRetry(playerUuid, runPublicId);
            }
            if (readAgain) {
                readRequirements(server, playerUuid, runPublicId).thenAcceptAsync(success -> {
                    if (success) refresh(server, playerUuid);
                }, completionExecutor(server));
            }
        }, completionExecutor(server));
    }

    private QuestV2QueueStore.Pending pending(UUID player, QuestV2QueueStore.Kind kind, UUID identity, JsonObject body) {
        return new QuestV2QueueStore.Pending(UUID.randomUUID(), player, kind, identity,
                body.toString().getBytes(StandardCharsets.UTF_8), 0, clock.millis());
    }

    private void send(MinecraftServer server, QuestV2QueueStore.Pending pending) {
        if (!inFlight.add(pending.localId())) return;
        CompletableFuture<QuestV2Client.Response> future = pending.kind() == QuestV2QueueStore.Kind.COMMAND
                ? client.command(server, pending.body()) : client.accept(server, pending.body());
        future.whenCompleteAsync((response, failure) -> {
            inFlight.remove(pending.localId());
            handle(server, pending, failure == null ? response
                    : new QuestV2Client.Response(0, new byte[0], "transport_error"));
        }, completionExecutor(server));
    }

    private void handle(MinecraftServer server, QuestV2QueueStore.Pending pending, QuestV2Client.Response response) {
        try {
            if (response.retryable()) { queue.retryLater(pending.localId(), clock.millis()); return; }
            QuestV2Protocol.TerminalAnswer answer;
            try {
                answer = QuestV2Protocol.terminalAnswer(pending.kind(), pending.body(), response.status(), response.body());
            } catch (RuntimeException malformed) {
                LOGGER.warn("Quest v2 write answer rejected player={} local_id={} kind={} status={} reason=malformed_or_uncorrelated",
                        pending.playerUuid(), pending.localId(), pending.kind(), response.status());
                queue.retryLater(pending.localId(), clock.millis());
                return;
            }
            String reason = answer.reason();
            if (answer.success() && pending.kind() == QuestV2QueueStore.Kind.ACCEPTANCE) {
                modes.activate(pending.playerUuid());
                sink.v2Mode(pending.playerUuid());
            }
            if (answer.success()) followups.add(pending.playerUuid(), answer.runPublicId());
            boolean removed = queue.retire(pending.localId());
            if (removed) removalLogger.removed(pending, response.status(), reason);
            if (pending.kind() == QuestV2QueueStore.Kind.COMMAND && "choice_unavailable".equals(reason)) {
                sink.message(pending.playerUuid(), "That choice is no longer available.");
                refresh(server, pending.playerUuid());
                return;
            }
            if (pending.kind() == QuestV2QueueStore.Kind.COMMAND && "stale_revision".equals(reason)) {
                sink.message(pending.playerUuid(), "The quest changed; its choices have been refreshed.");
                refresh(server, pending.playerUuid());
                return;
            }
            if (answer.success()) {
                readRequirementsForRuns(server, pending.playerUuid(), List.of(answer.runPublicId())).thenAcceptAsync(requirementsRead -> {
                    if (requirementsRead) refresh(server, pending.playerUuid());
                }, completionExecutor(server));
            }
        } catch (IOException durableFailure) {
            LOGGER.error("Quest v2 durable queue update failed player={} local_id={}", pending.playerUuid(), pending.localId(), durableFailure);
        }
    }

    private void retryRequirements(MinecraftServer server, UUID playerUuid) {
        Set<UUID> due = new HashSet<>();
        synchronized (this) {
            Map<UUID, Long> scheduled = requirementRefreshDue.getOrDefault(playerUuid, Map.of());
            scheduled.entrySet().stream().filter(entry -> entry.getValue() <= clock.millis())
                    .map(Map.Entry::getKey).forEach(due::add);
            followups.runs(playerUuid).stream().filter(run -> !scheduled.containsKey(run)).forEach(due::add);
        }
        for (UUID runPublicId : due) {
            readRequirements(server, playerUuid, runPublicId).thenAcceptAsync(success -> {
                if (success) refresh(server, playerUuid);
            }, completionExecutor(server));
        }
    }

    /** Correlates a client receipt before making terminal delivery proof durable. */
    public void acknowledgeTerminalNotice(MinecraftServer server, UUID playerUuid, UUID runPublicId,
                                          long revision, String outcome) {
        QuestV2Models.Requirements known;
        synchronized (this) {
            known = requirements.getOrDefault(playerUuid, Map.of()).get(runPublicId);
        }
        if (known == null || known.terminalNotice() == null
                || known.revision() != revision || !Objects.equals(known.outcome(), outcome)) {
            LOGGER.warn("Quest v2 terminal notice acknowledgement rejected player={} run={} reason=uncorrelated",
                    playerUuid, runPublicId);
            return;
        }
        try {
            notices.markDelivered(playerUuid, runPublicId);
            followups.complete(playerUuid, runPublicId);
            clearRequirementRetry(playerUuid, runPublicId);
            refresh(server, playerUuid);
        } catch (IOException durableFailure) {
            LOGGER.error("Quest v2 terminal notice acknowledgement was not persisted player={} run={}",
                    playerUuid, runPublicId, durableFailure);
            scheduleRequirementRetry(playerUuid, runPublicId);
        }
    }

    private synchronized void scheduleRequirementRetry(UUID playerUuid, UUID runPublicId) {
        requirementRefreshDue.computeIfAbsent(playerUuid, ignored -> new HashMap<>())
                .put(runPublicId, clock.millis() + 10_000);
    }

    private synchronized void clearRequirementRetry(UUID playerUuid, UUID runPublicId) {
        Map<UUID, Long> playerRuns = requirementRefreshDue.get(playerUuid);
        if (playerRuns == null) return;
        playerRuns.remove(runPublicId);
        if (playerRuns.isEmpty()) requirementRefreshDue.remove(playerUuid);
    }

    private static Executor completionExecutor(MinecraftServer server) {
        return server == null ? Runnable::run : server::execute;
    }

    private static void logRemoval(QuestV2QueueStore.Pending pending, int status, String reason) {
        LOGGER.info("Quest v2 retry queue removal player={} local_id={} kind={} status={} reason={}",
                pending.playerUuid(), pending.localId(), pending.kind(), status, reason);
    }
}
