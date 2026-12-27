package com.seggellion.britannia_mod.quest.v2;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.mojang.logging.LogUtils;
import com.seggellion.britannia_mod.quest.action.QuestActionBackoff;
import org.slf4j.Logger;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Durable kill observations (contract v2-r7 section 10.4) awaiting a terminal Rails answer.
 *
 * <p>The exact request body is the stored fact: it is written before the first send and every
 * retry, including one after a restart, sends those same bytes. The identity fields are only ever
 * read back out of that body, so they cannot disagree with what is sent. A full or unwritable store
 * refuses the new row; it never evicts or alters an older one.
 *
 * <p>A row this build cannot read is quarantined: logged, never sent, and written back unchanged. A
 * file that is not a bounded row list is left untouched and the outbox is read-only, so kills stop
 * being recorded while the rest of QuestV2 keeps working.
 */
final class QuestV2KillOutbox {
    private static final Logger LOGGER = LogUtils.getLogger();
    static final int MAX_PENDING_PER_PLAYER = 64;
    static final int MAX_ROWS = 4_096;
    static final int MAX_FILE_BYTES = 8 * 1024 * 1024;
    /** This many answers outside the contract, with none inside it between them, hold a row. */
    static final int MAX_MALFORMED_ANSWERS = 8;
    private static final Set<String> ENTRY_FIELDS = Set.of("body", "attempts", "malformed_answers",
            "next_attempt_at", "state");
    private static final Set<String> BODY_FIELDS = Set.of("contract_version", "event_uuid", "request_uuid",
            "run_public_id", "objective_public_id", "occurred_at", "observation");
    private static final Set<String> OBSERVATION_FIELDS = Set.of("kind", "activation_public_id", "victim_uuid",
            "entity_type_id", "credited_player_uuid", "death_uuid");

    /** One credited death, addressed to the single activation captured when it happened. */
    record Kill(UUID eventUuid, UUID requestUuid, UUID runPublicId, UUID objectivePublicId, String occurredAt,
                UUID activationPublicId, UUID victimUuid, String entityTypeId, UUID creditedPlayerUuid,
                UUID deathUuid) {
        Kill {
            Objects.requireNonNull(eventUuid, "eventUuid"); Objects.requireNonNull(requestUuid, "requestUuid");
            Objects.requireNonNull(runPublicId, "runPublicId");
            Objects.requireNonNull(objectivePublicId, "objectivePublicId");
            Objects.requireNonNull(activationPublicId, "activationPublicId");
            Objects.requireNonNull(victimUuid, "victimUuid");
            Objects.requireNonNull(creditedPlayerUuid, "creditedPlayerUuid");
            Objects.requireNonNull(deathUuid, "deathUuid");
            QuestV2Models.requireRegistryKey(entityTypeId);
            try {
                OffsetDateTime.parse(occurredAt);
            } catch (DateTimeParseException | NullPointerException malformed) {
                throw new IllegalArgumentException("kill occurred_at", malformed);
            }
        }

        String encode() {
            JsonObject observation = new JsonObject();
            observation.addProperty("kind", "kill");
            observation.addProperty("activation_public_id", activationPublicId.toString());
            observation.addProperty("victim_uuid", victimUuid.toString());
            observation.addProperty("entity_type_id", entityTypeId);
            observation.addProperty("credited_player_uuid", creditedPlayerUuid.toString());
            observation.addProperty("death_uuid", deathUuid.toString());
            JsonObject root = new JsonObject();
            root.addProperty("contract_version", QuestV2Protocol.CONTRACT_VERSION);
            root.addProperty("event_uuid", eventUuid.toString());
            root.addProperty("request_uuid", requestUuid.toString());
            root.addProperty("run_public_id", runPublicId.toString());
            root.addProperty("objective_public_id", objectivePublicId.toString());
            root.addProperty("occurred_at", occurredAt);
            root.add("observation", observation);
            return root.toString();
        }

        static Kill decode(String body) {
            JsonElement parsed = QuestV2StrictJson.read(body.getBytes(StandardCharsets.UTF_8));
            if (!parsed.isJsonObject() || !parsed.getAsJsonObject().keySet().equals(BODY_FIELDS)
                    || !parsed.getAsJsonObject().get("observation").isJsonObject()) {
                throw new IllegalArgumentException("kill body field set");
            }
            JsonObject root = parsed.getAsJsonObject();
            JsonObject observation = root.getAsJsonObject("observation");
            if (!observation.keySet().equals(OBSERVATION_FIELDS)
                    || QuestV2Protocol.integer(root, "contract_version") != QuestV2Protocol.CONTRACT_VERSION
                    || !text(observation, "kind").equals("kill")) {
                throw new IllegalArgumentException("kill body shape");
            }
            return new Kill(id(root, "event_uuid"), id(root, "request_uuid"), id(root, "run_public_id"),
                    id(root, "objective_public_id"), text(root, "occurred_at"),
                    id(observation, "activation_public_id"), id(observation, "victim_uuid"),
                    text(observation, "entity_type_id"), id(observation, "credited_player_uuid"),
                    id(observation, "death_uuid"));
        }
    }

    enum State {
        QUEUED,
        /** Refused as unsupported. The row is its activation's probe; the activation's other rows wait. */
        SUSPENDED,
        /** Repeatedly answered outside the contract. Kept for an operator and never resent. */
        HELD,
        /** A suspended probe that is also held; its activation must remain suspended. */
        SUSPENDED_HELD;
        boolean suspended() { return this == SUSPENDED || this == SUSPENDED_HELD; }
        boolean held() { return this == HELD || this == SUSPENDED_HELD; }
        State heldState() { return suspended() ? SUSPENDED_HELD : HELD; }
        String wire() { return name().toLowerCase(Locale.ROOT); }
        static State fromWire(String value) {
            for (State state : values()) if (state.wire().equals(value)) return state;
            throw new IllegalArgumentException("kill state");
        }
    }

    record Pending(Kill kill, String body, int attempts, int malformedAnswers, long nextAttemptEpochMillis,
                   State state) {
        Pending {
            Objects.requireNonNull(kill, "kill"); Objects.requireNonNull(body, "body");
            Objects.requireNonNull(state, "state");
            if (attempts < 0 || malformedAnswers < 0 || nextAttemptEpochMillis < 0L) {
                throw new IllegalArgumentException("kill schedule");
            }
        }
        byte[] bytes() { return body.getBytes(StandardCharsets.UTF_8); }
        Pending afterFailure(long now) {
            int failures = attempts == Integer.MAX_VALUE ? attempts : attempts + 1;
            return new Pending(kill, body, failures, malformedAnswers,
                    now + QuestActionBackoff.delayMillis(failures), state);
        }
        Pending afterMalformedAnswer(long now) {
            Pending later = afterFailure(now);
            int malformed = malformedAnswers == Integer.MAX_VALUE ? malformedAnswers : malformedAnswers + 1;
            return new Pending(kill, body, later.attempts(), malformed, later.nextAttemptEpochMillis(),
                    malformed >= MAX_MALFORMED_ANSWERS ? state.heldState() : state);
        }
        /** Rails itself answered, so earlier malformed answers no longer count toward HELD. */
        Pending afterContractAnswer() {
            return new Pending(kill, body, attempts, 0, nextAttemptEpochMillis, state);
        }
        Pending asProbe(long now) {
            return new Pending(kill, body, afterFailure(now).attempts(), malformedAnswers,
                    now + QuestActionBackoff.MAX_DELAY_MILLIS, State.SUSPENDED);
        }
        Pending dueNow() { return new Pending(kill, body, attempts, malformedAnswers, 0L, state); }
    }

    private final Path file;
    private final QuestV2DurablePaths.Operations pathOperations;
    private final List<JsonElement> quarantined = new ArrayList<>();
    private boolean readOnly;
    private Map<UUID, Pending> pending = new LinkedHashMap<>();

    QuestV2KillOutbox(Path directory, boolean createDirectories,
                      QuestV2DurablePaths.Operations pathOperations) throws IOException {
        file = directory.resolve("pending.json");
        this.pathOperations = pathOperations;
        if (QuestV2DurablePaths.prepare(directory, file, createDirectories, pathOperations)) load();
    }

    /** False when the player's bound or the file's is reached. An exception means the row is not recorded. */
    synchronized boolean enqueue(Kill kill) throws IOException {
        if (pending.containsKey(kill.eventUuid()) || hasDeath(kill.deathUuid())) {
            throw new IllegalArgumentException("kill identity is already pending");
        }
        if (forPlayer(kill.creditedPlayerUuid()).size() >= MAX_PENDING_PER_PLAYER
                || pending.size() + quarantined.size() >= MAX_ROWS) return false;
        Map<UUID, Pending> replacement = new LinkedHashMap<>(pending);
        replacement.put(kill.eventUuid(), new Pending(kill, kill.encode(), 0, 0, 0L, State.QUEUED));
        persist(replacement);
        pending = replacement;
        return true;
    }

    synchronized void retire(UUID eventUuid) throws IOException {
        if (!pending.containsKey(eventUuid)) return;
        Map<UUID, Pending> replacement = new LinkedHashMap<>(pending);
        replacement.remove(eventUuid);
        persist(replacement);
        pending = replacement;
    }

    /** The non-held rows of a suspended activation that is known to have closed; returns what it removed. */
    synchronized List<Pending> retireSuspended(UUID activationPublicId) throws IOException {
        if (!isSuspended(activationPublicId)) return List.of();
        List<Pending> closed = pending.values().stream().filter(row -> !row.state().held()
                && row.kill().activationPublicId().equals(activationPublicId)).toList();
        Map<UUID, Pending> replacement = new LinkedHashMap<>(pending);
        closed.forEach(row -> replacement.remove(row.kill().eventUuid()));
        persist(replacement);
        pending = replacement;
        return closed;
    }

    synchronized boolean isSuspended(UUID activationPublicId) {
        return pending.values().stream().anyMatch(row -> row.state().suspended()
                && row.kill().activationPublicId().equals(activationPublicId));
    }

    /**
     * Records schedule or held state for a row that stays queued. The memory change stands even if
     * the write fails: the fact itself is already on disk, and at worst a restart resends it early.
     */
    synchronized void update(Pending changed) throws IOException {
        if (pending.replace(changed.kill().eventUuid(), changed) != null) persist(pending);
    }

    /** Login retries at once whatever backoff an outage left, a suspended probe included. */
    synchronized void makeDue(UUID playerUuid) {
        pending.replaceAll((event, row) -> row.kill().creditedPlayerUuid().equals(playerUuid) ? row.dueNow() : row);
    }

    /** Oldest sendable row. A suspended activation offers only its probe. */
    synchronized Pending nextDue(UUID playerUuid, long now) {
        return forPlayer(playerUuid).stream()
                .filter(row -> !row.state().held() && row.nextAttemptEpochMillis() <= now)
                .filter(row -> row.state().suspended() || !isSuspended(row.kill().activationPublicId()))
                .findFirst().orElse(null);
    }

    synchronized boolean hasDeath(UUID deathUuid) {
        return pending.values().stream().anyMatch(row -> row.kill().deathUuid().equals(deathUuid));
    }

    synchronized List<Pending> forPlayer(UUID playerUuid) {
        return pending.values().stream().filter(row -> row.kill().creditedPlayerUuid().equals(playerUuid)).toList();
    }

    synchronized boolean hasPending(UUID playerUuid) { return !forPlayer(playerUuid).isEmpty(); }

    synchronized Set<UUID> players() {
        return pending.values().stream().map(row -> row.kill().creditedPlayerUuid())
                .collect(java.util.stream.Collectors.toUnmodifiableSet());
    }

    private void load() throws IOException {
        if (pathOperations.readAttributes(file).size() > MAX_FILE_BYTES) {
            refuseFile("over_size_limit", null);
            return;
        }
        byte[] bytes = QuestV2DurablePaths.readAllBytes(file, pathOperations);
        JsonArray rows;
        try {
            rows = QuestV2StrictJson.read(bytes).getAsJsonArray();
        } catch (RuntimeException malformed) {
            refuseFile("not_a_row_list", malformed);
            return;
        }
        if (rows.size() > MAX_ROWS) {
            refuseFile("over_row_limit", null);
            return;
        }
        for (int index = 0; index < rows.size(); index++) {
            try {
                Pending row = readRow(rows.get(index));
                if (hasDeath(row.kill().deathUuid()) || pending.containsKey(row.kill().eventUuid())) {
                    throw new IllegalArgumentException("duplicate kill identity");
                }
                pending.put(row.kill().eventUuid(), row);
            } catch (RuntimeException malformed) {
                quarantined.add(rows.get(index));
                LOGGER.error("event=quest_v2_kill_row_quarantined file={} index={}", file, index, malformed);
            }
        }
    }

    private static Pending readRow(JsonElement value) {
        if (!value.isJsonObject() || !value.getAsJsonObject().keySet().equals(ENTRY_FIELDS)) {
            throw new IllegalArgumentException("kill row field set");
        }
        JsonObject item = value.getAsJsonObject();
        String body = text(item, "body");
        return new Pending(Kill.decode(body), body, QuestV2Protocol.integer(item, "attempts"),
                QuestV2Protocol.integer(item, "malformed_answers"),
                QuestV2Protocol.longValue(item, "next_attempt_at"), State.fromWire(text(item, "state")));
    }

    private void refuseFile(String reason, RuntimeException cause) {
        readOnly = true;
        LOGGER.error("event=quest_v2_kill_outbox_read_only file={} reason={}", file, reason, cause);
    }

    private void persist(Map<UUID, Pending> snapshot) throws IOException {
        if (readOnly) throw new IOException("v2 kill outbox is unreadable and was left untouched");
        JsonArray root = new JsonArray();
        for (Pending row : snapshot.values()) {
            JsonObject item = new JsonObject();
            item.addProperty("body", row.body());
            item.addProperty("attempts", row.attempts());
            item.addProperty("malformed_answers", row.malformedAnswers());
            item.addProperty("next_attempt_at", row.nextAttemptEpochMillis());
            item.addProperty("state", row.state().wire());
            root.add(item);
        }
        quarantined.forEach(root::add);
        byte[] bytes = root.toString().getBytes(StandardCharsets.UTF_8);
        if (bytes.length > MAX_FILE_BYTES) throw new IOException("v2 kill outbox is over its size limit");
        QuestV2AtomicFile.replace(file, bytes);
    }

    private static UUID id(JsonObject object, String field) {
        return QuestV2StrictJson.canonicalUuid(text(object, field));
    }

    private static String text(JsonObject object, String field) {
        if (object.get(field) instanceof JsonPrimitive value && value.isString()) return value.getAsString();
        throw new IllegalArgumentException(field + " is not a string");
    }
}
