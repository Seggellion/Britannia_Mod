package com.seggellion.britannia_mod.quest.v2;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.seggellion.britannia_mod.quest.action.QuestActionBackoff;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.List;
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
 */
final class QuestV2KillOutbox {
    static final int MAX_PENDING_PER_PLAYER = 64;
    private static final Set<String> ENTRY_FIELDS = Set.of("body", "attempts", "next_attempt_at", "held");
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

    record Pending(Kill kill, String body, int attempts, long nextAttemptEpochMillis, boolean held) {
        Pending {
            Objects.requireNonNull(kill, "kill"); Objects.requireNonNull(body, "body");
            if (attempts < 0 || nextAttemptEpochMillis < 0L) throw new IllegalArgumentException("kill schedule");
        }
        byte[] bytes() { return body.getBytes(StandardCharsets.UTF_8); }
        Pending afterFailure(long now) {
            int failures = attempts == Integer.MAX_VALUE ? attempts : attempts + 1;
            return new Pending(kill, body, failures, now + QuestActionBackoff.delayMillis(failures), held);
        }
        Pending dueNow() { return new Pending(kill, body, attempts, 0L, held); }
        Pending asHeld() { return new Pending(kill, body, attempts, nextAttemptEpochMillis, true); }
    }

    private final Path file;
    private final QuestV2DurablePaths.Operations pathOperations;
    private Map<UUID, Pending> pending = new LinkedHashMap<>();

    QuestV2KillOutbox(Path directory, boolean createDirectories,
                      QuestV2DurablePaths.Operations pathOperations) throws IOException {
        file = directory.resolve("pending.json");
        this.pathOperations = pathOperations;
        if (QuestV2DurablePaths.prepare(directory, file, createDirectories, pathOperations)) load();
    }

    /** False when the player's bound is reached. An exception means the row is not recorded. */
    synchronized boolean enqueue(Kill kill) throws IOException {
        if (pending.containsKey(kill.eventUuid()) || hasDeath(kill.deathUuid())) {
            throw new IllegalArgumentException("kill identity is already pending");
        }
        if (forPlayer(kill.creditedPlayerUuid()).size() >= MAX_PENDING_PER_PLAYER) return false;
        Map<UUID, Pending> replacement = new LinkedHashMap<>(pending);
        replacement.put(kill.eventUuid(), new Pending(kill, kill.encode(), 0, 0L, false));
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

    /**
     * Records schedule or held state for a row that stays queued. The memory change stands even if
     * the write fails: the fact itself is already on disk, and at worst a restart resends it early.
     */
    synchronized void update(Pending changed) throws IOException {
        if (pending.replace(changed.kill().eventUuid(), changed) != null) persist(pending);
    }

    /** Login retries at once whatever backoff an outage left; held rows stay held. */
    synchronized void makeDue(UUID playerUuid) {
        pending.replaceAll((event, row) -> row.kill().creditedPlayerUuid().equals(playerUuid) ? row.dueNow() : row);
    }

    synchronized Pending nextDue(UUID playerUuid, long now) {
        return forPlayer(playerUuid).stream()
                .filter(row -> !row.held() && row.nextAttemptEpochMillis() <= now).findFirst().orElse(null);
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
        try {
            JsonElement root = QuestV2StrictJson.read(QuestV2DurablePaths.readAllBytes(file, pathOperations));
            if (!root.isJsonArray()) throw new IOException("v2 kill outbox is not an array");
            for (JsonElement value : root.getAsJsonArray()) {
                if (!value.isJsonObject() || !value.getAsJsonObject().keySet().equals(ENTRY_FIELDS)) {
                    throw new IOException("v2 kill outbox entry has unexpected fields");
                }
                JsonObject item = value.getAsJsonObject();
                String body = text(item, "body");
                JsonElement held = item.get("held");
                if (!held.isJsonPrimitive() || !held.getAsJsonPrimitive().isBoolean()) {
                    throw new IOException("v2 kill outbox held flag");
                }
                Pending row = new Pending(Kill.decode(body), body, QuestV2Protocol.integer(item, "attempts"),
                        QuestV2Protocol.longValue(item, "next_attempt_at"), held.getAsBoolean());
                if (hasDeath(row.kill().deathUuid()) || pending.putIfAbsent(row.kill().eventUuid(), row) != null) {
                    throw new IOException("duplicate v2 kill outbox entry");
                }
            }
        } catch (IOException failure) {
            throw failure;
        } catch (RuntimeException malformed) {
            throw new IOException("malformed v2 kill outbox", malformed);
        }
    }

    private void persist(Map<UUID, Pending> snapshot) throws IOException {
        JsonArray root = new JsonArray();
        for (Pending row : snapshot.values()) {
            JsonObject item = new JsonObject();
            item.addProperty("body", row.body());
            item.addProperty("attempts", row.attempts());
            item.addProperty("next_attempt_at", row.nextAttemptEpochMillis());
            item.addProperty("held", row.held());
            root.add(item);
        }
        QuestV2AtomicFile.replace(file, root.toString().getBytes(StandardCharsets.UTF_8));
    }

    private static UUID id(JsonObject object, String field) {
        return QuestV2StrictJson.canonicalUuid(text(object, field));
    }

    private static String text(JsonObject object, String field) {
        if (object.get(field) instanceof JsonPrimitive value && value.isString()) return value.getAsString();
        throw new IllegalArgumentException(field + " is not a string");
    }
}
