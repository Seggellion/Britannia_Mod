package com.seggellion.britannia_mod.quest.v2;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.mojang.logging.LogUtils;
import com.seggellion.britannia_mod.quest.action.QuestActionBackoff;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/** One atomic durable file for escort claims, cleanup fences, and causally ordered facts. */
final class QuestV2EscortStore {
    private static final Logger LOGGER = LogUtils.getLogger();
    static final int MAX_ASSIGNMENTS = 4_096;
    static final int MAX_FACTS = 8_192;
    static final int MAX_FILE_BYTES = 16 * 1024 * 1024;
    static final int MAX_MALFORMED_ANSWERS = 8;
    private static final Set<String> ROOT_FIELDS = Set.of("assignments", "facts");
    private static final Set<String> ASSIGNMENT_FIELDS = Set.of("binding", "phase", "spawn_body",
            "origin_dimension", "origin_x", "origin_y", "origin_z", "entity_cleanup_done");
    private static final Set<String> BINDING_FIELDS = Set.of("run_public_id", "objective_public_id",
            "activation_public_id", "binding_uuid", "entity_uuid", "owner_player_uuid", "giver_public_id",
            "destination_key", "destination_binding");
    private static final Set<String> DESTINATION_FIELDS = Set.of("dimension_key", "block_positions",
            "player_radius", "escort_radius");
    private static final Set<String> FACT_FIELDS = Set.of("body", "attempts", "malformed_answers",
            "next_attempt_at", "state");
    private static final Set<String> BODY_FIELDS = Set.of("contract_version", "event_uuid", "request_uuid",
            "run_public_id", "objective_public_id", "occurred_at", "observation");
    private static final Set<String> SIMPLE_OBSERVATION_FIELDS = Set.of("kind", "activation_public_id",
            "binding_uuid", "entity_uuid", "owner_player_uuid");
    private static final Set<String> ARRIVAL_OBSERVATION_FIELDS = Set.of("kind", "activation_public_id",
            "binding_uuid", "entity_uuid", "owner_player_uuid", "destination_key", "dimension_key",
            "destination_block", "player_position", "escort_position");

    enum Phase {
        CLAIMED, BOUND, ARRIVED, DIED, CANCELLED;
        boolean terminal() { return this == ARRIVED || this == DIED || this == CANCELLED; }
        String wire() { return name().toLowerCase(Locale.ROOT); }
        static Phase fromWire(String value) {
            for (Phase phase : values()) if (phase.wire().equals(value)) return phase;
            throw new IllegalArgumentException("escort phase");
        }
    }

    enum PendingState {
        QUEUED, SUSPENDED, HELD, SUSPENDED_HELD;
        boolean suspended() { return this == SUSPENDED || this == SUSPENDED_HELD; }
        boolean held() { return this == HELD || this == SUSPENDED_HELD; }
        PendingState heldState() { return suspended() ? SUSPENDED_HELD : HELD; }
        String wire() { return name().toLowerCase(Locale.ROOT); }
        static PendingState fromWire(String value) {
            for (PendingState state : values()) if (state.wire().equals(value)) return state;
            throw new IllegalArgumentException("escort pending state");
        }
    }

    record Assignment(QuestV2EscortBinding binding, Phase phase, String spawnBody,
                      String originDimension, int originX, int originY, int originZ,
                      boolean entityCleanupDone) {
        Assignment {
            Objects.requireNonNull(binding, "binding");
            Objects.requireNonNull(phase, "phase");
            QuestV2Models.requireRegistryKey(originDimension);
            if (phase == Phase.CLAIMED && spawnBody == null) {
                throw new IllegalArgumentException("claimed escort spawn fact");
            }
            if (spawnBody != null) {
                Fact spawn = Fact.decode(spawnBody);
                if (!spawn.kind().equals("escort_spawned") || !spawn.matches(binding)) {
                    throw new IllegalArgumentException("escort spawn fact binding");
                }
            }
        }
        Assignment withPhase(Phase next) {
            return new Assignment(binding, next, spawnBody, originDimension, originX, originY, originZ,
                    entityCleanupDone);
        }
        Assignment withEntityCleanupDone() {
            return new Assignment(binding, phase, spawnBody, originDimension, originX, originY, originZ, true);
        }
    }

    /** The closed common carrier plus the identity needed for queue ordering. */
    record Fact(UUID eventUuid, UUID requestUuid, UUID runPublicId, UUID objectivePublicId,
                String occurredAt, String kind, UUID activationPublicId, UUID bindingUuid,
                UUID entityUuid, UUID ownerPlayerUuid, String body) {
        Fact {
            Objects.requireNonNull(eventUuid, "eventUuid"); Objects.requireNonNull(requestUuid, "requestUuid");
            Objects.requireNonNull(runPublicId, "runPublicId");
            Objects.requireNonNull(objectivePublicId, "objectivePublicId");
            Objects.requireNonNull(activationPublicId, "activationPublicId");
            Objects.requireNonNull(bindingUuid, "bindingUuid"); Objects.requireNonNull(entityUuid, "entityUuid");
            Objects.requireNonNull(ownerPlayerUuid, "ownerPlayerUuid"); Objects.requireNonNull(body, "body");
            if (!Set.of("escort_spawned", "escort_arrived", "escort_died").contains(kind)) {
                throw new IllegalArgumentException("escort fact kind");
            }
            try { OffsetDateTime.parse(occurredAt); }
            catch (DateTimeParseException | NullPointerException malformed) {
                throw new IllegalArgumentException("escort occurred_at", malformed);
            }
        }

        boolean matches(QuestV2EscortBinding binding) {
            boolean common = runPublicId.equals(binding.runPublicId())
                    && objectivePublicId.equals(binding.objectivePublicId())
                    && activationPublicId.equals(binding.activationPublicId())
                    && bindingUuid.equals(binding.bindingUuid()) && entityUuid.equals(binding.entityUuid())
                    && ownerPlayerUuid.equals(binding.ownerPlayerUuid());
            if (!common || !kind.equals("escort_arrived")) return common;
            JsonObject observation = QuestV2StrictJson.read(body.getBytes(StandardCharsets.UTF_8))
                    .getAsJsonObject().getAsJsonObject("observation");
            if (!text(observation, "destination_key").equals(binding.destinationKey())
                    || !text(observation, "dimension_key")
                    .equals(binding.destinationBinding().dimensionKey())) return false;
            JsonObject block = observation.getAsJsonObject("destination_block");
            QuestV2Models.DestinationBlock observed = new QuestV2Models.DestinationBlock(
                    QuestV2Protocol.integer(block, "x"), QuestV2Protocol.integer(block, "y"),
                    QuestV2Protocol.integer(block, "z"));
            return binding.destinationBinding().blockPositions().contains(observed);
        }

        static Fact spawned(QuestV2EscortBinding binding, UUID event, UUID request, String occurredAt) {
            JsonObject observation = common("escort_spawned", binding);
            return create(binding, event, request, occurredAt, observation);
        }

        static Fact died(QuestV2EscortBinding binding, UUID event, UUID request, String occurredAt) {
            return create(binding, event, request, occurredAt, common("escort_died", binding));
        }

        static Fact arrived(QuestV2EscortBinding binding, UUID event, UUID request, String occurredAt,
                            BlockPos destinationBlock, Vec3 playerPosition, Vec3 escortPosition) {
            JsonObject observation = common("escort_arrived", binding);
            observation.addProperty("destination_key", binding.destinationKey());
            observation.addProperty("dimension_key", binding.destinationBinding().dimensionKey());
            observation.add("destination_block", block(destinationBlock));
            observation.add("player_position", position(playerPosition));
            observation.add("escort_position", position(escortPosition));
            return create(binding, event, request, occurredAt, observation);
        }

        private static Fact create(QuestV2EscortBinding binding, UUID event, UUID request, String occurredAt,
                                   JsonObject observation) {
            JsonObject root = new JsonObject();
            root.addProperty("contract_version", QuestV2Protocol.CONTRACT_VERSION);
            root.addProperty("event_uuid", event.toString());
            root.addProperty("request_uuid", request.toString());
            root.addProperty("run_public_id", binding.runPublicId().toString());
            root.addProperty("objective_public_id", binding.objectivePublicId().toString());
            root.addProperty("occurred_at", occurredAt);
            root.add("observation", observation);
            String body = root.toString();
            return new Fact(event, request, binding.runPublicId(), binding.objectivePublicId(), occurredAt,
                    text(observation, "kind"), binding.activationPublicId(), binding.bindingUuid(),
                    binding.entityUuid(), binding.ownerPlayerUuid(), body);
        }

        static Fact decode(String body) {
            JsonElement parsed = QuestV2StrictJson.read(body.getBytes(StandardCharsets.UTF_8));
            if (!parsed.isJsonObject() || !parsed.getAsJsonObject().keySet().equals(BODY_FIELDS)) {
                throw new IllegalArgumentException("escort fact body fields");
            }
            JsonObject root = parsed.getAsJsonObject();
            if (QuestV2Protocol.integer(root, "contract_version") != QuestV2Protocol.CONTRACT_VERSION
                    || !root.get("observation").isJsonObject()) {
                throw new IllegalArgumentException("escort fact body");
            }
            JsonObject observation = root.getAsJsonObject("observation");
            String kind = text(observation, "kind");
            Set<String> expected = kind.equals("escort_arrived")
                    ? ARRIVAL_OBSERVATION_FIELDS : SIMPLE_OBSERVATION_FIELDS;
            if (!observation.keySet().equals(expected)
                    || !Set.of("escort_spawned", "escort_arrived", "escort_died").contains(kind)) {
                throw new IllegalArgumentException("escort fact observation fields");
            }
            if (kind.equals("escort_arrived")) {
                objectWithNumbers(observation, "destination_block", true);
                objectWithNumbers(observation, "player_position", false);
                objectWithNumbers(observation, "escort_position", false);
                QuestV2Models.requireRegistryKey(text(observation, "dimension_key"));
                String destinationKey = text(observation, "destination_key");
                if (destinationKey.isBlank()
                        || destinationKey.getBytes(StandardCharsets.UTF_8).length
                        > QuestV2Models.MAX_FREE_TEXT_BYTES) {
                    throw new IllegalArgumentException("escort destination key");
                }
            }
            return new Fact(id(root, "event_uuid"), id(root, "request_uuid"), id(root, "run_public_id"),
                    id(root, "objective_public_id"), text(root, "occurred_at"), kind,
                    id(observation, "activation_public_id"), id(observation, "binding_uuid"),
                    id(observation, "entity_uuid"), id(observation, "owner_player_uuid"), body);
        }

        byte[] bytes() { return body.getBytes(StandardCharsets.UTF_8); }

        private static JsonObject common(String kind, QuestV2EscortBinding binding) {
            JsonObject result = new JsonObject();
            result.addProperty("kind", kind);
            result.addProperty("activation_public_id", binding.activationPublicId().toString());
            result.addProperty("binding_uuid", binding.bindingUuid().toString());
            result.addProperty("entity_uuid", binding.entityUuid().toString());
            result.addProperty("owner_player_uuid", binding.ownerPlayerUuid().toString());
            return result;
        }

        private static JsonObject block(BlockPos position) {
            JsonObject result = new JsonObject();
            result.addProperty("x", position.getX()); result.addProperty("y", position.getY());
            result.addProperty("z", position.getZ()); return result;
        }

        private static JsonObject position(Vec3 position) {
            if (!Double.isFinite(position.x) || !Double.isFinite(position.y) || !Double.isFinite(position.z)) {
                throw new IllegalArgumentException("escort position");
            }
            JsonObject result = new JsonObject();
            result.addProperty("x", position.x); result.addProperty("y", position.y);
            result.addProperty("z", position.z); return result;
        }
    }

    record Pending(Fact fact, int attempts, int malformedAnswers, long nextAttemptEpochMillis,
                   PendingState state) {
        Pending {
            Objects.requireNonNull(fact, "fact"); Objects.requireNonNull(state, "state");
            if (attempts < 0 || malformedAnswers < 0 || nextAttemptEpochMillis < 0L) {
                throw new IllegalArgumentException("escort fact schedule");
            }
        }
        Pending afterFailure(long now) {
            int failures = attempts == Integer.MAX_VALUE ? attempts : attempts + 1;
            return new Pending(fact, failures, malformedAnswers,
                    now + QuestActionBackoff.delayMillis(failures), state);
        }
        Pending afterMalformed(long now) {
            Pending later = afterFailure(now);
            int malformed = malformedAnswers == Integer.MAX_VALUE ? malformedAnswers : malformedAnswers + 1;
            return new Pending(fact, later.attempts(), malformed, later.nextAttemptEpochMillis(),
                    malformed >= MAX_MALFORMED_ANSWERS ? state.heldState() : state);
        }
        Pending afterContractAnswer() { return new Pending(fact, attempts, 0, nextAttemptEpochMillis, state); }
        Pending suspended(long now) {
            return new Pending(fact, afterFailure(now).attempts(), malformedAnswers,
                    now + QuestActionBackoff.MAX_DELAY_MILLIS, PendingState.SUSPENDED);
        }
        Pending dueNow() { return new Pending(fact, attempts, malformedAnswers, 0L, state); }
    }

    private final Path file;
    private final List<JsonElement> quarantinedAssignments = new ArrayList<>();
    private final List<JsonElement> quarantinedFacts = new ArrayList<>();
    private final QuestV2DurablePaths.Operations pathOperations;
    private Map<UUID, Assignment> assignments = new LinkedHashMap<>();
    private Map<UUID, Pending> facts = new LinkedHashMap<>();
    private boolean readOnly;

    QuestV2EscortStore(Path directory, boolean createDirectories,
                       QuestV2DurablePaths.Operations pathOperations) throws IOException {
        file = directory.resolve("state.json");
        this.pathOperations = pathOperations;
        if (QuestV2DurablePaths.prepare(directory, file, createDirectories, pathOperations)) load();
    }

    synchronized boolean claim(Assignment assignment) throws IOException {
        Assignment present = assignments.get(assignment.binding().bindingUuid());
        if (present != null) return present.equals(assignment);
        if (assignment.phase() != Phase.CLAIMED) return false;
        if (assignments.size() + quarantinedAssignments.size() >= MAX_ASSIGNMENTS) return false;
        boolean occupied = assignments.values().stream().anyMatch(value -> !value.phase().terminal()
                && value.binding().ownerPlayerUuid().equals(assignment.binding().ownerPlayerUuid()));
        if (occupied) return false;
        Map<UUID, Assignment> replacement = new LinkedHashMap<>(assignments);
        replacement.put(assignment.binding().bindingUuid(), assignment);
        persist(replacement, facts); assignments = replacement; return true;
    }

    synchronized boolean importBound(Assignment assignment) throws IOException {
        Assignment present = assignments.get(assignment.binding().bindingUuid());
        if (present != null) return present.binding().equals(assignment.binding());
        if (assignments.size() + quarantinedAssignments.size() >= MAX_ASSIGNMENTS) return false;
        boolean occupied = assignments.values().stream().anyMatch(value -> !value.phase().terminal()
                && value.binding().ownerPlayerUuid().equals(assignment.binding().ownerPlayerUuid()));
        if (occupied) return false;
        Map<UUID, Assignment> replacement = new LinkedHashMap<>(assignments);
        replacement.put(assignment.binding().bindingUuid(), assignment.withPhase(Phase.BOUND));
        persist(replacement, facts); assignments = replacement; return true;
    }

    synchronized boolean markBound(UUID bindingUuid) throws IOException {
        Assignment current = assignments.get(bindingUuid);
        if (current == null || current.phase().terminal()) return false;
        // EntityJoinLevelEvent may bind and settle the spawn fact before the outer addFreshEntity
        // call returns. A repeated bind is confirmation, never authority to recreate a retired fact.
        if (current.phase() == Phase.BOUND) return true;
        Fact spawn = current.spawnBody() == null ? null : Fact.decode(current.spawnBody());
        Map<UUID, Assignment> nextAssignments = new LinkedHashMap<>(assignments);
        nextAssignments.put(bindingUuid, current.withPhase(Phase.BOUND));
        Map<UUID, Pending> nextFacts = new LinkedHashMap<>(facts);
        if (spawn != null && !nextFacts.containsKey(spawn.eventUuid())) {
            if (nextFacts.size() + quarantinedFacts.size() >= MAX_FACTS) return false;
            nextFacts.put(spawn.eventUuid(), new Pending(spawn, 0, 0, 0L, PendingState.QUEUED));
        }
        persist(nextAssignments, nextFacts); assignments = nextAssignments; facts = nextFacts; return true;
    }

    synchronized boolean captureTerminal(UUID bindingUuid, Phase terminal, Fact fact) throws IOException {
        Assignment current = assignments.get(bindingUuid);
        if (current == null || current.phase() != Phase.BOUND || !terminal.terminal()
                || terminal == Phase.CANCELLED || !fact.matches(current.binding())
                || terminal == Phase.ARRIVED && !fact.kind().equals("escort_arrived")
                || terminal == Phase.DIED && !fact.kind().equals("escort_died")) return false;
        if (facts.containsKey(fact.eventUuid())
                || facts.size() + quarantinedFacts.size() >= MAX_FACTS) return false;
        Map<UUID, Assignment> nextAssignments = new LinkedHashMap<>(assignments);
        nextAssignments.put(bindingUuid, current.withPhase(terminal));
        Map<UUID, Pending> nextFacts = new LinkedHashMap<>(facts);
        nextFacts.put(fact.eventUuid(), new Pending(fact, 0, 0, 0L, PendingState.QUEUED));
        persist(nextAssignments, nextFacts); assignments = nextAssignments; facts = nextFacts; return true;
    }

    synchronized void cancel(UUID bindingUuid) throws IOException {
        Assignment current = assignments.get(bindingUuid);
        if (current == null || current.phase().terminal()) return;
        Map<UUID, Assignment> replacement = new LinkedHashMap<>(assignments);
        replacement.put(bindingUuid, current.withPhase(Phase.CANCELLED));
        persist(replacement, facts); assignments = replacement;
    }

    synchronized boolean reconcilePhase(QuestV2EscortBinding binding, Phase phase) throws IOException {
        Assignment current = assignments.get(binding.bindingUuid());
        if (current == null || !current.binding().equals(binding)) return false;
        if (current.phase() == phase) return true;
        // A callback carrying an older remote view must never reopen a locally captured terminal.
        // This is also the arrival/death same-tick fence: the first durable terminal wins.
        if (current.phase().terminal()) return phase.terminal();
        Map<UUID, Assignment> replacement = new LinkedHashMap<>(assignments);
        replacement.put(binding.bindingUuid(), current.withPhase(phase));
        persist(replacement, facts); assignments = replacement; return true;
    }

    synchronized boolean requeueSpawn(UUID bindingUuid) throws IOException {
        Assignment assignment = assignments.get(bindingUuid);
        if (assignment == null || assignment.spawnBody() == null) return false;
        Fact spawn = Fact.decode(assignment.spawnBody());
        if (facts.containsKey(spawn.eventUuid())) return true;
        if (facts.size() + quarantinedFacts.size() >= MAX_FACTS) return false;
        Map<UUID, Pending> replacement = new LinkedHashMap<>(facts);
        replacement.put(spawn.eventUuid(), new Pending(spawn, 0, 0, 0L, PendingState.QUEUED));
        persist(assignments, replacement); facts = replacement; return true;
    }

    synchronized void retire(UUID eventUuid) throws IOException {
        if (!facts.containsKey(eventUuid)) return;
        Map<UUID, Pending> replacement = new LinkedHashMap<>(facts);
        replacement.remove(eventUuid); persist(assignments, replacement); facts = replacement;
    }

    synchronized void update(Pending pending) throws IOException {
        if (!facts.containsKey(pending.fact().eventUuid())) return;
        Map<UUID, Pending> replacement = new LinkedHashMap<>(facts);
        replacement.put(pending.fact().eventUuid(), pending);
        persist(assignments, replacement); facts = replacement;
    }

    synchronized void completeCleanup(UUID bindingUuid) throws IOException {
        Assignment assignment = assignments.get(bindingUuid);
        if (assignment == null || !assignment.phase().terminal() || !assignment.entityCleanupDone()
                || facts.values().stream().anyMatch(row -> row.fact().bindingUuid().equals(bindingUuid))) return;
        Map<UUID, Assignment> replacement = new LinkedHashMap<>(assignments);
        replacement.remove(bindingUuid); persist(replacement, facts); assignments = replacement;
    }

    synchronized void markEntityCleanupDone(UUID bindingUuid) throws IOException {
        Assignment assignment = assignments.get(bindingUuid);
        if (assignment == null || !assignment.phase().terminal() || assignment.entityCleanupDone()) return;
        Map<UUID, Assignment> replacement = new LinkedHashMap<>(assignments);
        replacement.put(bindingUuid, assignment.withEntityCleanupDone());
        persist(replacement, facts); assignments = replacement;
    }

    synchronized Assignment assignment(UUID bindingUuid) { return assignments.get(bindingUuid); }
    synchronized List<Assignment> assignments() { return List.copyOf(assignments.values()); }
    synchronized List<Assignment> forRun(UUID runPublicId) {
        return assignments.values().stream().filter(value -> value.binding().runPublicId().equals(runPublicId)).toList();
    }
    synchronized List<Assignment> forPlayer(UUID playerUuid) {
        return assignments.values().stream().filter(value -> value.binding().ownerPlayerUuid().equals(playerUuid)).toList();
    }
    synchronized int pendingFor(UUID playerUuid) {
        return (int) facts.values().stream().filter(value -> value.fact().ownerPlayerUuid().equals(playerUuid)).count();
    }
    synchronized Set<UUID> players() {
        Set<UUID> result = new HashSet<>();
        assignments.values().forEach(value -> result.add(value.binding().ownerPlayerUuid()));
        facts.values().forEach(value -> result.add(value.fact().ownerPlayerUuid()));
        return Set.copyOf(result);
    }
    synchronized boolean hasPending(UUID playerUuid) { return pendingFor(playerUuid) > 0; }
    synchronized void makeDue(UUID playerUuid) {
        facts.replaceAll((ignored, row) -> row.fact().ownerPlayerUuid().equals(playerUuid) ? row.dueNow() : row);
    }

    synchronized Pending nextDue(UUID playerUuid, long now) {
        List<Pending> owned = facts.values().stream()
                .filter(row -> row.fact().ownerPlayerUuid().equals(playerUuid)).toList();
        for (Pending row : owned) {
            if (row.state().held() || row.nextAttemptEpochMillis() > now) continue;
            if (!row.fact().kind().equals("escort_spawned") && owned.stream().anyMatch(predecessor ->
                    predecessor.fact().bindingUuid().equals(row.fact().bindingUuid())
                            && predecessor.fact().kind().equals("escort_spawned"))) {
                continue;
            }
            return row;
        }
        return null;
    }

    private void load() throws IOException {
        if (pathOperations.readAttributes(file).size() > MAX_FILE_BYTES) { refuseFile("over_size_limit", null); return; }
        JsonObject root;
        try {
            JsonElement parsed = QuestV2StrictJson.read(QuestV2DurablePaths.readAllBytes(file, pathOperations));
            if (!parsed.isJsonObject() || !parsed.getAsJsonObject().keySet().equals(ROOT_FIELDS)) {
                throw new IllegalArgumentException("escort store root");
            }
            root = parsed.getAsJsonObject();
        } catch (RuntimeException malformed) { refuseFile("malformed_root", malformed); return; }
        JsonArray savedAssignments = root.getAsJsonArray("assignments");
        JsonArray savedFacts = root.getAsJsonArray("facts");
        if (savedAssignments == null || savedFacts == null || savedAssignments.size() > MAX_ASSIGNMENTS
                || savedFacts.size() > MAX_FACTS) { refuseFile("over_row_limit", null); return; }
        for (int index = 0; index < savedAssignments.size(); index++) {
            JsonElement row = savedAssignments.get(index);
            try {
                Assignment assignment = readAssignment(row);
                if (assignments.putIfAbsent(assignment.binding().bindingUuid(), assignment) != null) {
                    throw new IllegalArgumentException("duplicate binding");
                }
            } catch (RuntimeException malformed) {
                quarantinedAssignments.add(row);
                LOGGER.error("event=quest_v2_escort_assignment_quarantined file={} index={}", file, index, malformed);
            }
        }
        for (int index = 0; index < savedFacts.size(); index++) {
            JsonElement row = savedFacts.get(index);
            try {
                Pending pending = readPending(row);
                Assignment assignment = assignments.get(pending.fact().bindingUuid());
                boolean duplicatePhase = facts.values().stream().anyMatch(existing ->
                        existing.fact().bindingUuid().equals(pending.fact().bindingUuid())
                                && (existing.fact().kind().equals(pending.fact().kind())
                                || !existing.fact().kind().equals("escort_spawned")
                                && !pending.fact().kind().equals("escort_spawned")));
                if (assignment == null || !pending.fact().matches(assignment.binding()) || duplicatePhase
                        || facts.putIfAbsent(pending.fact().eventUuid(), pending) != null) {
                    throw new IllegalArgumentException("orphan or duplicate fact");
                }
            } catch (RuntimeException malformed) {
                quarantinedFacts.add(row);
                LOGGER.error("event=quest_v2_escort_fact_quarantined file={} index={}", file, index, malformed);
            }
        }
    }

    private Assignment readAssignment(JsonElement value) {
        if (!value.isJsonObject() || !value.getAsJsonObject().keySet().equals(ASSIGNMENT_FIELDS)) {
            throw new IllegalArgumentException("escort assignment row");
        }
        JsonObject row = value.getAsJsonObject();
        JsonObject binding = row.getAsJsonObject("binding");
        if (binding == null || !binding.keySet().equals(BINDING_FIELDS)) throw new IllegalArgumentException("binding");
        JsonObject destination = binding.getAsJsonObject("destination_binding");
        if (destination == null || !destination.keySet().equals(DESTINATION_FIELDS)) {
            throw new IllegalArgumentException("destination binding");
        }
        JsonArray blocks = destination.getAsJsonArray("block_positions");
        List<QuestV2Models.DestinationBlock> positions = new ArrayList<>();
        if (blocks == null) throw new IllegalArgumentException("destination blocks");
        for (JsonElement element : blocks) {
            if (!element.isJsonObject() || !element.getAsJsonObject().keySet().equals(Set.of("x", "y", "z"))) {
                throw new IllegalArgumentException("destination block");
            }
            JsonObject block = element.getAsJsonObject();
            positions.add(new QuestV2Models.DestinationBlock(QuestV2Protocol.integer(block, "x"),
                    QuestV2Protocol.integer(block, "y"), QuestV2Protocol.integer(block, "z")));
        }
        QuestV2EscortBinding decoded = new QuestV2EscortBinding(id(binding, "run_public_id"),
                id(binding, "objective_public_id"), id(binding, "activation_public_id"),
                id(binding, "binding_uuid"), id(binding, "entity_uuid"), id(binding, "owner_player_uuid"),
                id(binding, "giver_public_id"), text(binding, "destination_key"),
                new QuestV2Models.DestinationBinding(text(destination, "dimension_key"), positions,
                        number(destination, "player_radius"), number(destination, "escort_radius")));
        String spawnBody = row.get("spawn_body").isJsonNull() ? null : text(row, "spawn_body");
        return new Assignment(decoded, Phase.fromWire(text(row, "phase")), spawnBody,
                text(row, "origin_dimension"), QuestV2Protocol.integer(row, "origin_x"),
                QuestV2Protocol.integer(row, "origin_y"), QuestV2Protocol.integer(row, "origin_z"),
                bool(row, "entity_cleanup_done"));
    }

    private Pending readPending(JsonElement value) {
        if (!value.isJsonObject() || !value.getAsJsonObject().keySet().equals(FACT_FIELDS)) {
            throw new IllegalArgumentException("escort fact row");
        }
        JsonObject row = value.getAsJsonObject();
        Fact fact = Fact.decode(text(row, "body"));
        return new Pending(fact, QuestV2Protocol.integer(row, "attempts"),
                QuestV2Protocol.integer(row, "malformed_answers"),
                QuestV2Protocol.longValue(row, "next_attempt_at"), PendingState.fromWire(text(row, "state")));
    }

    private void persist(Map<UUID, Assignment> assignmentSnapshot, Map<UUID, Pending> factSnapshot)
            throws IOException {
        if (readOnly) throw new IOException("v2 escort store is unreadable and was left untouched");
        JsonObject root = new JsonObject();
        JsonArray assignmentRows = new JsonArray();
        assignmentSnapshot.values().forEach(value -> assignmentRows.add(writeAssignment(value)));
        quarantinedAssignments.forEach(assignmentRows::add);
        JsonArray factRows = new JsonArray();
        factSnapshot.values().forEach(value -> factRows.add(writePending(value)));
        quarantinedFacts.forEach(factRows::add);
        root.add("assignments", assignmentRows); root.add("facts", factRows);
        byte[] bytes = root.toString().getBytes(StandardCharsets.UTF_8);
        if (bytes.length > MAX_FILE_BYTES) throw new IOException("v2 escort store is over its size limit");
        QuestV2AtomicFile.replace(file, bytes);
    }

    private static JsonObject writeAssignment(Assignment value) {
        QuestV2EscortBinding binding = value.binding();
        JsonObject encoded = new JsonObject();
        encoded.addProperty("run_public_id", binding.runPublicId().toString());
        encoded.addProperty("objective_public_id", binding.objectivePublicId().toString());
        encoded.addProperty("activation_public_id", binding.activationPublicId().toString());
        encoded.addProperty("binding_uuid", binding.bindingUuid().toString());
        encoded.addProperty("entity_uuid", binding.entityUuid().toString());
        encoded.addProperty("owner_player_uuid", binding.ownerPlayerUuid().toString());
        encoded.addProperty("giver_public_id", binding.giverPublicId().toString());
        encoded.addProperty("destination_key", binding.destinationKey());
        JsonObject destination = new JsonObject();
        destination.addProperty("dimension_key", binding.destinationBinding().dimensionKey());
        JsonArray positions = new JsonArray();
        binding.destinationBinding().blockPositions().forEach(block -> {
            JsonObject position = new JsonObject(); position.addProperty("x", block.x());
            position.addProperty("y", block.y()); position.addProperty("z", block.z()); positions.add(position);
        });
        destination.add("block_positions", positions);
        destination.addProperty("player_radius", binding.destinationBinding().playerRadius());
        destination.addProperty("escort_radius", binding.destinationBinding().escortRadius());
        encoded.add("destination_binding", destination);
        JsonObject row = new JsonObject(); row.add("binding", encoded); row.addProperty("phase", value.phase().wire());
        row.add("spawn_body", value.spawnBody() == null ? JsonNull.INSTANCE : new JsonPrimitive(value.spawnBody()));
        row.addProperty("origin_dimension", value.originDimension()); row.addProperty("origin_x", value.originX());
        row.addProperty("origin_y", value.originY()); row.addProperty("origin_z", value.originZ());
        row.addProperty("entity_cleanup_done", value.entityCleanupDone()); return row;
    }

    private static JsonObject writePending(Pending value) {
        JsonObject row = new JsonObject(); row.addProperty("body", value.fact().body());
        row.addProperty("attempts", value.attempts()); row.addProperty("malformed_answers", value.malformedAnswers());
        row.addProperty("next_attempt_at", value.nextAttemptEpochMillis());
        row.addProperty("state", value.state().wire()); return row;
    }

    private void refuseFile(String reason, RuntimeException cause) {
        readOnly = true; LOGGER.error("event=quest_v2_escort_store_read_only file={} reason={}", file, reason, cause);
    }

    private static void objectWithNumbers(JsonObject parent, String key, boolean integers) {
        if (!parent.get(key).isJsonObject()) throw new IllegalArgumentException(key);
        JsonObject object = parent.getAsJsonObject(key);
        if (!object.keySet().equals(Set.of("x", "y", "z"))) throw new IllegalArgumentException(key);
        for (String coordinate : List.of("x", "y", "z")) {
            if (integers) QuestV2Protocol.integer(object, coordinate); else number(object, coordinate);
        }
    }
    private static double number(JsonObject object, String field) {
        if (!(object.get(field) instanceof JsonPrimitive value) || !value.isNumber()) {
            throw new IllegalArgumentException(field);
        }
        double result = value.getAsDouble();
        if (!Double.isFinite(result)) throw new IllegalArgumentException(field);
        return result;
    }
    private static UUID id(JsonObject object, String field) {
        return QuestV2StrictJson.canonicalUuid(text(object, field));
    }
    private static String text(JsonObject object, String field) {
        if (object.get(field) instanceof JsonPrimitive value && value.isString()) return value.getAsString();
        throw new IllegalArgumentException(field);
    }
    private static boolean bool(JsonObject object, String field) {
        if (object.get(field) instanceof JsonPrimitive value && value.isBoolean()) return value.getAsBoolean();
        throw new IllegalArgumentException(field);
    }
}
