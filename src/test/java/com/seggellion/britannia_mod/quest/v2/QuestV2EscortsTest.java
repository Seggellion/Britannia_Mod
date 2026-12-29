package com.seggellion.britannia_mod.quest.v2;

import com.google.gson.JsonArray;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Contract and durability coverage for the release-1 escort consumer. */
class QuestV2EscortsTest {
    private static final UUID RUN = UUID.fromString("40000000-0000-4000-8000-000000000102");
    private static final UUID OBJECTIVE = UUID.fromString("70000000-0000-4000-8000-000000000102");
    private static final UUID ACTIVATION = UUID.fromString("a0000000-0000-4000-8000-000000000102");
    private static final UUID BINDING = UUID.fromString("b0000000-0000-4000-8000-000000000101");
    private static final UUID ENTITY = UUID.fromString("e0000000-0000-4000-8000-000000000101");
    private static final UUID OWNER = UUID.fromString("14000000-0000-4000-8000-000000000101");
    private static final UUID GIVER = UUID.fromString("13000000-0000-4000-8000-000000000101");
    private static final String OCCURRED = "2026-12-15T14:02:00Z";

    @TempDir Path temp;

    @Test
    void releasedEscortRequirementIsAcceptedAsAClosedShardOnlyShape() throws Exception {
        QuestV2Models.Requirement objective = parse(escortObjective()).objectives().getFirst();
        QuestV2Models.EscortAssignment assignment = objective.escortRequirement().assignment();

        assertEquals("escort", objective.objectiveType());
        assertEquals(GIVER.toString(), objective.referenceKey());
        assertEquals(BINDING, assignment.bindingUuid());
        assertEquals(ENTITY, assignment.entityUuid());
        assertEquals("bound", assignment.state());
        assertEquals("trinsic", assignment.destinationKey());
        assertEquals(List.of(new QuestV2Models.DestinationBlock(100, 64, 200)),
                assignment.destinationBinding().blockPositions());
        assertEquals(5.0D, assignment.destinationBinding().playerRadius());
        assertEquals(5.0D, assignment.destinationBinding().escortRadius());
    }

    @Test
    void entityBindingRoundTripsEveryRestartFence() {
        QuestV2EscortBinding binding = binding();
        assertEquals(binding, QuestV2EscortBinding.fromNbt(binding.toNbt()));
    }

    @Test
    void escortRequirementRejectsOpenShapesAndMismatchedBindings() throws Exception {
        List<java.util.function.Consumer<JsonObject>> mutations = List.of(
                row -> row.addProperty("client_hint", "no"),
                row -> requirement(row).addProperty("pickup", true),
                row -> assignment(row).addProperty("display_name", "no"),
                row -> assignment(row).addProperty("activation_public_id", UUID.randomUUID().toString()),
                row -> assignment(row).addProperty("giver_public_id", UUID.randomUUID().toString()),
                row -> assignment(row).addProperty("state", "following"),
                row -> assignment(row).add("entity_uuid", JsonNull.INSTANCE),
                row -> destination(row).addProperty("radius", 5),
                row -> destination(row).addProperty("dimension_key", "overworld"),
                row -> destination(row).addProperty("player_radius", 0),
                row -> destination(row).addProperty("escort_radius", -1),
                row -> destination(row).getAsJsonArray("block_positions").get(0).getAsJsonObject()
                        .addProperty("x", 100.5D));
        for (int index = 0; index < mutations.size(); index++) {
            JsonObject row = escortObjective();
            mutations.get(index).accept(row);
            assertThrows(IllegalArgumentException.class, () -> parse(row), "mutation " + index);
        }

        JsonObject pending = escortObjective();
        assignment(pending).addProperty("state", "pending_spawn");
        assertThrows(IllegalArgumentException.class, () -> parse(pending));
        assignment(pending).add("entity_uuid", JsonNull.INSTANCE);
        assertNull(parse(pending).objectives().getFirst().escortRequirement().assignment().entityUuid());
    }

    @Test
    void generatedFactsAreExactlyTheReleasedClosedUnions() throws Exception {
        JsonArray cases = fixture("observations.json").getAsJsonArray("cases");
        QuestV2EscortBinding binding = binding();

        JsonObject spawnedRequest = cases.get(1).getAsJsonObject().getAsJsonObject("original_request");
        QuestV2EscortStore.Fact spawned = QuestV2EscortStore.Fact.spawned(binding,
                UUID.fromString(spawnedRequest.get("event_uuid").getAsString()),
                UUID.fromString(spawnedRequest.get("request_uuid").getAsString()),
                spawnedRequest.get("occurred_at").getAsString());
        assertEquals(spawnedRequest, JsonParser.parseString(spawned.body()));

        JsonObject arrivedRequest = cases.get(2).getAsJsonObject().getAsJsonObject("original_request");
        QuestV2EscortStore.Fact arrived = QuestV2EscortStore.Fact.arrived(binding,
                UUID.fromString(arrivedRequest.get("event_uuid").getAsString()),
                UUID.fromString(arrivedRequest.get("request_uuid").getAsString()), OCCURRED,
                new BlockPos(100, 64, 200), new Vec3(100.5D, 64.0D, 200.5D),
                new Vec3(101.0D, 64.0D, 201.0D));
        assertEquals(arrivedRequest, JsonParser.parseString(arrived.body()));

        JsonObject diedRequest = cases.get(3).getAsJsonObject().getAsJsonObject("original_request");
        QuestV2EscortBinding diedBinding = bindingFrom(diedRequest,
                UUID.fromString("13000000-0000-4000-8000-000000000102"));
        QuestV2EscortStore.Fact died = QuestV2EscortStore.Fact.died(diedBinding,
                UUID.fromString(diedRequest.get("event_uuid").getAsString()),
                UUID.fromString(diedRequest.get("request_uuid").getAsString()),
                diedRequest.get("occurred_at").getAsString());
        assertEquals(diedRequest, JsonParser.parseString(died.body()));
    }

    @Test
    void escortSpecificRefusalsAreClosedAndKindScoped() {
        QuestV2EscortBinding binding = binding();
        QuestV2EscortStore.Fact spawned = QuestV2EscortStore.Fact.spawned(binding,
                UUID.randomUUID(), UUID.randomUUID(), "2026-12-15T14:01:00Z");
        QuestV2EscortStore.Fact died = QuestV2EscortStore.Fact.died(binding,
                UUID.randomUUID(), UUID.randomUUID(), OCCURRED);

        assertEquals("already_escorting", QuestV2Protocol.escortAnswer(spawned, 409,
                refusal(spawned, "already_escorting")));
        assertEquals("escort_not_bound", QuestV2Protocol.escortAnswer(died, 409,
                refusal(died, "escort_not_bound")));
        assertThrows(IllegalArgumentException.class, () -> QuestV2Protocol.escortAnswer(died, 409,
                refusal(died, "already_escorting")));
        assertThrows(IllegalArgumentException.class, () -> QuestV2Protocol.escortAnswer(spawned, 409,
                refusal(spawned, "pickup_not_bound")));
    }

    @Test
    void refusalMatrixChoosesRefreshReconciliationOrProducerRepairWithoutSettling() throws Exception {
        assertRecovery("already_escorting", 409, true, QuestV2EscortStore.PendingState.REFRESH);
        assertRecovery("not_found", 404, false, QuestV2EscortStore.PendingState.REFRESH);
        assertRecovery("conflict", 409, true, QuestV2EscortStore.PendingState.RECONCILE);
        assertRecovery("evidence_rejected", 422, false, QuestV2EscortStore.PendingState.RECONCILE);
        assertRecovery("invalid_request", 400, false, QuestV2EscortStore.PendingState.REPAIR);
    }

    @Test
    void onlyAReceiptSettlesAndRetiresAnEscortFact() throws Exception {
        QuestV2EscortStore store = store(temp.resolve("settled-receipt"));
        QuestV2EscortStore.Fact spawn = queuedSpawn(store);
        AtomicInteger refreshes = new AtomicInteger();
        QuestV2Escorts manager = manager(store, 200, receipt(spawn), refreshes);

        manager.drain(null, OWNER);

        assertEquals(0, store.pendingFor(OWNER));
        assertEquals(1, refreshes.get());
        assertEquals(QuestV2EscortStore.Phase.BOUND, store.assignment(BINDING).phase());
    }

    @Test
    void authoritativeRefreshReopensRejectedTerminalAndRetriesRejectedSpawnIdentity() throws Exception {
        QuestV2EscortStore terminalStore = store(temp.resolve("terminal-reconcile"));
        QuestV2EscortStore.Fact died = queuedDeath(terminalStore);
        QuestV2EscortStore.Pending terminal = terminalStore.pending(died.eventUuid());
        terminalStore.startRecovery(terminal, QuestV2EscortStore.PendingState.RECONCILE, false);
        terminalStore.resolveRecovery(died.eventUuid(), binding(), QuestV2EscortStore.Phase.BOUND);
        assertEquals(QuestV2EscortStore.Phase.BOUND, terminalStore.assignment(BINDING).phase());
        assertNull(terminalStore.pending(died.eventUuid()));

        QuestV2EscortStore spawnStore = store(temp.resolve("spawn-refresh"));
        QuestV2EscortStore.Fact spawn = queuedSpawn(spawnStore);
        QuestV2EscortStore.Pending pending = spawnStore.pending(spawn.eventUuid());
        spawnStore.startRecovery(pending, QuestV2EscortStore.PendingState.REFRESH, true);
        spawnStore.retrySpawnRecovery(spawn.eventUuid(), 1_000L);
        assertEquals(QuestV2EscortStore.Phase.CLAIMED, spawnStore.assignment(BINDING).phase());
        assertEquals(QuestV2EscortStore.PendingState.QUEUED, spawnStore.pending(spawn.eventUuid()).state());
        assertEquals(spawn.body(), spawnStore.pending(spawn.eventUuid()).fact().body());
    }

    @Test
    void cancelledClaimBeforeAdmissionProvesCleanupAndLeavesNoDurableCohort() throws Exception {
        QuestV2EscortStore store = store(temp.resolve("pre-spawn-cancel"));
        assertTrue(store.claim(claim(binding())));

        QuestV2Escorts manager = manager(store, 503, new byte[0], new AtomicInteger());
        manager.requirementsRead(null, OWNER, new QuestV2Models.Requirements(RUN, 2L,
                "terminal", "abandoned", UUID.randomUUID(), List.of(), null));

        assertNull(store.assignment(BINDING));
        assertEquals(0, store.tombstoneCount());
        assertFalse(store.players().contains(OWNER));
    }

    @Test
    void admittedCleanupBecomesATombstoneUntilAWorldSaveFence() throws Exception {
        Path directory = temp.resolve("cleanup-tombstone");
        QuestV2EscortStore store = store(directory);
        QuestV2EscortStore.Fact spawn = queuedSpawn(store);
        store.retire(spawn.eventUuid());
        store.cancel(BINDING);
        store.markEntityCleanupDone(BINDING);
        store.completeCleanup(BINDING);

        store = store(directory);
        assertNull(store.assignment(BINDING));
        assertTrue(store.tombstones(binding()));
        assertEquals(1, store.tombstoneCount());
        assertFalse(store.players().contains(OWNER));

        store.clearTombstonesAfterWorldSave();
        assertEquals(0, store(directory).tombstoneCount());
    }

    @Test
    void everyClaimSpawnAndTerminalCrashWindowRestartsInCausalOrder() throws Exception {
        Path directory = temp.resolve("escorts");
        QuestV2EscortBinding binding = binding();
        QuestV2EscortStore.Fact spawn = QuestV2EscortStore.Fact.spawned(binding,
                UUID.randomUUID(), UUID.randomUUID(), "2026-12-15T14:01:00Z");
        QuestV2EscortStore.Assignment claim = new QuestV2EscortStore.Assignment(binding,
                QuestV2EscortStore.Phase.CLAIMED, spawn.body(), "minecraft:overworld", 1, 64, 1, false);
        QuestV2EscortStore store = store(directory);

        assertTrue(store.claim(claim));
        assertEquals(0, store.pendingFor(OWNER));
        store = store(directory); // crash after claim, before entity spawn
        assertEquals(QuestV2EscortStore.Phase.CLAIMED, store.assignment(BINDING).phase());

        assertTrue(store.markBound(BINDING));
        store = store(directory); // crash after spawn, before the spawned fact answer
        assertEquals("escort_spawned", Objects.requireNonNull(store.nextDue(OWNER, 0L)).fact().kind());

        QuestV2EscortStore.Fact arrived = QuestV2EscortStore.Fact.arrived(binding,
                UUID.randomUUID(), UUID.randomUUID(), OCCURRED, new BlockPos(100, 64, 200),
                new Vec3(100.5D, 64.0D, 200.5D), new Vec3(101.0D, 64.0D, 201.0D));
        assertTrue(store.captureTerminal(BINDING, QuestV2EscortStore.Phase.ARRIVED, arrived));
        store.markEntityCleanupDone(BINDING);
        store = store(directory); // crash with both facts awaiting answers
        assertEquals("escort_spawned", Objects.requireNonNull(store.nextDue(OWNER, 0L)).fact().kind());
        store.retire(spawn.eventUuid());
        assertEquals("escort_arrived", Objects.requireNonNull(store.nextDue(OWNER, 0L)).fact().kind());
        store.completeCleanup(BINDING);
        assertNotNull(store.assignment(BINDING));
        store.retire(arrived.eventUuid());
        store.completeCleanup(BINDING);
        assertNull(store.assignment(BINDING));
    }

    @Test
    void firstTerminalWinsArrivalDeathAndAbandonContention() throws Exception {
        QuestV2EscortStore store = store(temp.resolve("first-terminal"));
        QuestV2EscortBinding binding = binding();
        QuestV2EscortStore.Fact spawn = QuestV2EscortStore.Fact.spawned(binding,
                UUID.randomUUID(), UUID.randomUUID(), "2026-12-15T14:01:00Z");
        assertTrue(store.claim(new QuestV2EscortStore.Assignment(binding, QuestV2EscortStore.Phase.CLAIMED,
                spawn.body(), "minecraft:overworld", 0, 64, 0, false)));
        assertTrue(store.markBound(BINDING));
        QuestV2EscortStore.Fact arrived = QuestV2EscortStore.Fact.arrived(binding,
                UUID.randomUUID(), UUID.randomUUID(), OCCURRED, new BlockPos(100, 64, 200),
                Vec3.ZERO, Vec3.ZERO);
        QuestV2EscortStore.Fact died = QuestV2EscortStore.Fact.died(binding,
                UUID.randomUUID(), UUID.randomUUID(), OCCURRED);

        assertTrue(store.captureTerminal(BINDING, QuestV2EscortStore.Phase.ARRIVED, arrived));
        assertFalse(store.captureTerminal(BINDING, QuestV2EscortStore.Phase.DIED, died));
        store.cancel(BINDING);
        assertTrue(store.reconcilePhase(binding, QuestV2EscortStore.Phase.DIED));
        assertEquals(QuestV2EscortStore.Phase.ARRIVED, store.assignment(BINDING).phase());
    }

    @Test
    void onePlayerSlotIsContendedButTwoPlayersMayUseOneRoute() throws Exception {
        QuestV2EscortStore store = store(temp.resolve("contention"));
        assertTrue(store.claim(claim(binding())));
        QuestV2EscortBinding samePlayer = new QuestV2EscortBinding(UUID.randomUUID(), UUID.randomUUID(),
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), OWNER, GIVER, "trinsic",
                destinationBinding());
        assertFalse(store.claim(claim(samePlayer)));

        QuestV2EscortBinding otherPlayer = new QuestV2EscortBinding(UUID.randomUUID(), UUID.randomUUID(),
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), GIVER, "trinsic",
                destinationBinding());
        assertTrue(store.claim(claim(otherPlayer)));
        assertEquals(2, store.assignments().size());
    }

    private QuestV2EscortStore store(Path directory) throws IOException {
        return new QuestV2EscortStore(directory, true, QuestV2DurablePaths.realOperations());
    }

    private void assertRecovery(String reason, int status, boolean spawnFact,
                                QuestV2EscortStore.PendingState expected) throws Exception {
        QuestV2EscortStore store = store(temp.resolve("recovery-" + reason));
        QuestV2EscortStore.Fact fact = spawnFact ? queuedSpawn(store) : queuedDeath(store);
        AtomicInteger refreshes = new AtomicInteger();
        QuestV2Escorts manager = manager(store, status, refusal(fact, reason), refreshes);

        manager.drain(null, OWNER);

        assertNotNull(store.pending(fact.eventUuid()));
        assertEquals(expected, store.pending(fact.eventUuid()).state());
        assertEquals(expected == QuestV2EscortStore.PendingState.REPAIR ? 0 : 1, refreshes.get());
        if (spawnFact) assertEquals(QuestV2EscortStore.Phase.CANCELLED, store.assignment(BINDING).phase());
    }

    private QuestV2EscortStore.Fact queuedSpawn(QuestV2EscortStore store) throws IOException {
        QuestV2EscortStore.Assignment claim = claim(binding());
        QuestV2EscortStore.Fact spawn = QuestV2EscortStore.Fact.decode(claim.spawnBody());
        assertTrue(store.claim(claim));
        assertTrue(store.markBound(BINDING));
        return spawn;
    }

    private QuestV2EscortStore.Fact queuedDeath(QuestV2EscortStore store) throws IOException {
        QuestV2EscortStore.Fact spawn = queuedSpawn(store);
        store.retire(spawn.eventUuid());
        QuestV2EscortStore.Fact died = QuestV2EscortStore.Fact.died(binding(), UUID.randomUUID(),
                UUID.randomUUID(), OCCURRED);
        assertTrue(store.captureTerminal(BINDING, QuestV2EscortStore.Phase.DIED, died));
        return died;
    }

    private static QuestV2Escorts manager(QuestV2EscortStore store, int status, byte[] body,
                                          AtomicInteger refreshes) {
        QuestV2Client client = new QuestV2Client((server, endpoint, query, request) ->
                CompletableFuture.completedFuture(new QuestV2Client.Response(status, body, null)));
        return new QuestV2Escorts(store, client,
                Clock.fixed(Instant.parse("2026-12-15T14:03:00Z"), ZoneOffset.UTC),
                new QuestV2Escorts.Host() {
                    @Override public void answered(net.minecraft.server.MinecraftServer server, UUID playerUuid,
                                                   UUID runPublicId) {
                        refreshes.incrementAndGet();
                    }
                    @Override public void message(UUID playerUuid, String message) {}
                    @Override public java.util.concurrent.Executor executor(
                            net.minecraft.server.MinecraftServer server) { return Runnable::run; }
                });
    }

    private static QuestV2EscortStore.Assignment claim(QuestV2EscortBinding binding) {
        QuestV2EscortStore.Fact spawn = QuestV2EscortStore.Fact.spawned(binding,
                UUID.randomUUID(), UUID.randomUUID(), "2026-12-15T14:01:00Z");
        return new QuestV2EscortStore.Assignment(binding, QuestV2EscortStore.Phase.CLAIMED,
                spawn.body(), "minecraft:overworld", 0, 64, 0, false);
    }

    private static QuestV2EscortBinding binding() {
        return new QuestV2EscortBinding(RUN, OBJECTIVE, ACTIVATION, BINDING, ENTITY, OWNER, GIVER,
                "trinsic", destinationBinding());
    }

    private static QuestV2Models.DestinationBinding destinationBinding() {
        return new QuestV2Models.DestinationBinding("minecraft:overworld",
                List.of(new QuestV2Models.DestinationBlock(100, 64, 200)), 5.0D, 5.0D);
    }

    private static QuestV2EscortBinding bindingFrom(JsonObject request, UUID giver) {
        JsonObject observation = request.getAsJsonObject("observation");
        return new QuestV2EscortBinding(UUID.fromString(request.get("run_public_id").getAsString()),
                UUID.fromString(request.get("objective_public_id").getAsString()),
                UUID.fromString(observation.get("activation_public_id").getAsString()),
                UUID.fromString(observation.get("binding_uuid").getAsString()),
                UUID.fromString(observation.get("entity_uuid").getAsString()),
                UUID.fromString(observation.get("owner_player_uuid").getAsString()), giver,
                "trinsic", destinationBinding());
    }

    private static QuestV2Models.Requirements parse(JsonObject objective) {
        JsonObject root = new JsonObject();
        root.addProperty("contract_version", 2); root.addProperty("run_public_id", RUN.toString());
        root.addProperty("run_revision", 4); root.addProperty("run_status", "active");
        root.add("run_outcome", JsonNull.INSTANCE);
        root.addProperty("node_public_id", QuestV2TestJson.NODE.toString());
        JsonArray objectives = new JsonArray(); objectives.add(objective); root.add("objectives", objectives);
        root.add("terminal_notice", JsonNull.INSTANCE);
        return QuestV2Protocol.parseRequirements(root.toString().getBytes(StandardCharsets.UTF_8));
    }

    private static JsonObject escortObjective() throws IOException {
        return fixture("observation_requirements.json").getAsJsonArray("cases").get(1).getAsJsonObject()
                .getAsJsonObject("objective").deepCopy();
    }

    private static JsonObject requirement(JsonObject row) {
        return row.getAsJsonObject("observation_requirement");
    }

    private static JsonObject assignment(JsonObject row) {
        return requirement(row).getAsJsonObject("escort_assignment");
    }

    private static JsonObject destination(JsonObject row) {
        return assignment(row).getAsJsonObject("destination_binding");
    }

    private static JsonObject fixture(String name) throws IOException {
        try (var stream = QuestV2EscortsTest.class.getResourceAsStream(
                "/quest_platform_contract/v2-r7/" + name)) {
            return JsonParser.parseString(new String(Objects.requireNonNull(stream).readAllBytes(),
                    StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    private static byte[] refusal(QuestV2EscortStore.Fact fact, String reason) {
        JsonObject response = new JsonObject(); response.addProperty("contract_version", 2);
        response.addProperty("run_public_id", fact.runPublicId().toString());
        response.addProperty("request_uuid", fact.requestUuid().toString());
        response.addProperty("result", "refused"); response.addProperty("reason", reason);
        response.addProperty("run_revision", 2);
        return response.toString().getBytes(StandardCharsets.UTF_8);
    }

    private static byte[] receipt(QuestV2EscortStore.Fact fact) {
        JsonObject response = new JsonObject(); response.addProperty("contract_version", 2);
        response.addProperty("run_public_id", fact.runPublicId().toString());
        response.addProperty("event_uuid", fact.eventUuid().toString());
        response.addProperty("request_uuid", fact.requestUuid().toString());
        response.addProperty("result", "applied"); response.addProperty("run_revision", 2);
        response.addProperty("replayed", false);
        return response.toString().getBytes(StandardCharsets.UTF_8);
    }
}
