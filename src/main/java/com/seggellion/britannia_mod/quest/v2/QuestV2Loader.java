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
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

/** Coordinates durable writes, atomic journal paging, requirements reads, and client redaction. */
public final class QuestV2Loader {
    private static final Logger LOGGER = LogUtils.getLogger();
    public interface ClientSink {
        void journal(UUID playerUuid, byte[] allowlistedProjection);
        void terminalNotice(UUID playerUuid, byte[] fiveFieldNotice);
        void message(UUID playerUuid, String message);
    }

    public record Offer(UUID questDefinitionPublicId, UUID questVersionPublicId,
                        UUID questPublicationPublicId) {}

    private final QuestV2Client client;
    private final QuestV2QueueStore queue;
    private final QuestV2NoticeStore notices;
    private final ClientSink sink;
    private final Clock clock;
    private final Map<UUID, List<QuestV2Models.Projection>> journals = new HashMap<>();
    private final Map<UUID, Map<UUID, QuestV2Models.Requirements>> requirements = new HashMap<>();
    private final Map<UUID, List<Offer>> offers = new HashMap<>();
    private final Set<UUID> inFlight = ConcurrentHashMap.newKeySet();
    private final Set<UUID> journalRefreshInFlight = ConcurrentHashMap.newKeySet();
    private final Map<UUID, Long> journalRefreshDue = new HashMap<>();

    public QuestV2Loader(Path durableDirectory, QuestV2Client client, ClientSink sink) throws IOException {
        this(durableDirectory, client, sink, Clock.systemUTC());
    }

    QuestV2Loader(Path durableDirectory, QuestV2Client client, ClientSink sink, Clock clock) throws IOException {
        this.client = Objects.requireNonNull(client); this.sink = Objects.requireNonNull(sink); this.clock = Objects.requireNonNull(clock);
        this.queue = new QuestV2QueueStore(durableDirectory.resolve("queue"));
        this.notices = new QuestV2NoticeStore(durableDirectory.resolve("notices"));
    }

    public synchronized List<QuestV2Models.Projection> journal(UUID playerUuid) {
        return journals.containsKey(playerUuid) ? List.copyOf(journals.get(playerUuid)) : null;
    }

    public QuestV2QueueStore queue() { return queue; }

    public CompletableFuture<List<Offer>> offers(MinecraftServer server, UUID playerUuid) {
        return client.offers(server, playerUuid).thenApply(response -> {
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
        });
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
        Long due;
        synchronized (this) { due = journalRefreshDue.get(playerUuid); }
        if (due != null && due <= clock.millis()) refresh(server, playerUuid);
    }

    public CompletableFuture<Boolean> refresh(MinecraftServer server, UUID playerUuid) {
        if (!journalRefreshInFlight.add(playerUuid)) return CompletableFuture.completedFuture(false);
        List<QuestV2Models.Projection> assembled = new ArrayList<>();
        CompletableFuture<Boolean> attempt = readPage(server, playerUuid, null, assembled).thenCompose(complete -> {
            if (!complete) return CompletableFuture.completedFuture(false);
            synchronized (this) { journals.put(playerUuid, List.copyOf(assembled)); }
            sink.journal(playerUuid, QuestV2Protocol.clientJournal(assembled));
            return readAllRequirements(server, playerUuid, assembled).thenApply(ignored -> true);
        });
        return attempt.whenComplete((complete, failure) -> {
            journalRefreshInFlight.remove(playerUuid);
            synchronized (this) {
                if (failure == null && Boolean.TRUE.equals(complete)) journalRefreshDue.remove(playerUuid);
                else journalRefreshDue.put(playerUuid, clock.millis() + 10_000);
            }
        });
    }

    private CompletableFuture<Boolean> readPage(MinecraftServer server, UUID playerUuid, String cursor,
                                                List<QuestV2Models.Projection> assembled) {
        return client.journal(server, playerUuid, cursor).thenCompose(response -> {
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
        });
    }

    private CompletableFuture<Void> readAllRequirements(MinecraftServer server, UUID playerUuid,
                                                        List<QuestV2Models.Projection> runs) {
        List<CompletableFuture<Void>> reads = new ArrayList<>();
        for (QuestV2Models.Projection run : runs) reads.add(readRequirements(server, playerUuid, run.runPublicId()));
        return CompletableFuture.allOf(reads.toArray(CompletableFuture[]::new));
    }

    private CompletableFuture<Void> readRequirements(MinecraftServer server, UUID playerUuid, UUID runPublicId) {
        return client.requirements(server, playerUuid, runPublicId).thenAccept(response -> {
            if (response.status() != 200) return;
            try {
                QuestV2Models.Requirements parsed = QuestV2Protocol.parseRequirements(response.body());
                synchronized (this) { requirements.computeIfAbsent(playerUuid, ignored -> new HashMap<>()).put(runPublicId, parsed); }
                if (parsed.terminalNotice() != null && notices.markIfNew(playerUuid, runPublicId)) {
                    sink.terminalNotice(playerUuid, QuestV2Protocol.clientTerminalNotice(parsed.terminalNotice()));
                    synchronized (this) {
                        journals.computeIfPresent(playerUuid, (ignored, current) -> current.stream()
                                .filter(run -> !run.runPublicId().equals(runPublicId)).toList());
                    }
                }
            } catch (IOException durableFailure) {
                LOGGER.error("Quest v2 terminal notice proof failed player={} run={}", playerUuid, runPublicId, durableFailure);
            } catch (RuntimeException malformed) {
                LOGGER.warn("Quest v2 requirements rejected player={} run={} reason=malformed_response", playerUuid, runPublicId);
            }
        });
    }

    private QuestV2QueueStore.Pending pending(UUID player, QuestV2QueueStore.Kind kind, UUID identity, JsonObject body) {
        return new QuestV2QueueStore.Pending(UUID.randomUUID(), player, kind, identity,
                body.toString().getBytes(StandardCharsets.UTF_8), 0, clock.millis());
    }

    private void send(MinecraftServer server, QuestV2QueueStore.Pending pending) {
        if (!inFlight.add(pending.localId())) return;
        CompletableFuture<QuestV2Client.Response> future = pending.kind() == QuestV2QueueStore.Kind.COMMAND
                ? client.command(server, pending.body()) : client.accept(server, pending.body());
        future.whenComplete((response, failure) -> {
            inFlight.remove(pending.localId());
            handle(server, pending, failure == null ? response
                    : new QuestV2Client.Response(0, new byte[0], "transport_error"));
        });
    }

    private void handle(MinecraftServer server, QuestV2QueueStore.Pending pending, QuestV2Client.Response response) {
        try {
            if (response.retryable()) { queue.retryLater(pending.localId(), clock.millis()); return; }
            String reason = QuestV2Protocol.refusalReason(response.body());
            boolean removed = queue.retire(pending.localId());
            if (removed) LOGGER.info("Quest v2 retry queue removal player={} local_id={} kind={} status={} reason={}",
                    pending.playerUuid(), pending.localId(), pending.kind(), response.status(), reason);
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
            if (response.status() == 200) {
                List<QuestV2Models.Projection> before;
                synchronized (this) { before = List.copyOf(journals.getOrDefault(pending.playerUuid(), List.of())); }
                readAllRequirements(server, pending.playerUuid(), before)
                        .thenCompose(ignored -> refresh(server, pending.playerUuid()));
            }
        } catch (IOException durableFailure) {
            LOGGER.error("Quest v2 durable queue update failed player={} local_id={}", pending.playerUuid(), pending.localId(), durableFailure);
        }
    }
}
