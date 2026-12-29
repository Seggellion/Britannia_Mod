package com.seggellion.britannia_mod.quest.v2;

import com.mojang.logging.LogUtils;
import com.seggellion.britannia_mod.entity.QuestGiverEntity;
import com.seggellion.britannia_mod.quest.action.QuestActionEventProtocol;
import com.seggellion.britannia_mod.registry.EntityRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;

import java.io.IOException;
import java.time.Clock;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

/** Release-1 escort claim, spawn, follow, destination, death and cleanup reconciler. */
final class QuestV2Escorts {
    interface Host {
        void answered(MinecraftServer server, UUID playerUuid, UUID runPublicId) throws IOException;
        void message(UUID playerUuid, String message);
        Executor executor(MinecraftServer server);
    }

    static final String NOT_RECORDED =
            "That escort event could not be recorded. Your escort has paused for safety.";
    static final String HELD = "An escort event could not be confirmed and is waiting for review.";
    private static final Logger LOGGER = LogUtils.getLogger();

    private final QuestV2EscortStore store;
    private final QuestV2Client client;
    private final Clock clock;
    private final Host host;
    private final Set<UUID> sending = new HashSet<>();
    private final Map<UUID, Set<String>> reported = new HashMap<>();

    QuestV2Escorts(QuestV2EscortStore store, QuestV2Client client, Clock clock, Host host) {
        this.store = store; this.client = client; this.clock = clock; this.host = host;
    }

    synchronized void login(UUID playerUuid) {
        reported.remove(playerUuid);
        store.makeDue(playerUuid);
    }

    /** Reconciles only loaded entities. No lookup here loads or forces a chunk. */
    synchronized void requirementsRead(MinecraftServer server, UUID playerUuid,
                                       QuestV2Models.Requirements run) {
        Set<UUID> visibleBindings = new HashSet<>();
        Map<UUID, QuestV2Models.Requirement> visibleObjectives = new HashMap<>();
        for (QuestV2Models.Requirement objective : run.objectives()) {
            if (objective.escortRequirement() != null) {
                UUID bindingUuid = objective.escortRequirement().assignment().bindingUuid();
                visibleBindings.add(bindingUuid);
                visibleObjectives.put(bindingUuid, objective);
            }
        }
        for (QuestV2EscortStore.Pending recovery : store.recoveriesForRun(run.runPublicId())) {
            QuestV2Models.Requirement objective = visibleObjectives.get(recovery.fact().bindingUuid());
            try {
                if (objective == null) {
                    store.resolveRecoveryAbsent(recovery.fact().eventUuid());
                    cleanupLoaded(server, recovery.fact().bindingUuid());
                } else {
                    reconcileRecovery(server, playerUuid, run.runPublicId(), objective,
                            objective.escortRequirement().assignment(), recovery);
                }
            } catch (IOException durableFailure) {
                report(playerUuid, recovery.fact().bindingUuid(), "recovery_not_saved");
                LOGGER.error("event=quest_v2_escort_recovery_not_saved binding={}",
                        recovery.fact().bindingUuid(), durableFailure);
            }
        }
        // Release the shard/player slot before claiming a replacement from the same response.
        for (QuestV2EscortStore.Assignment local : store.forRun(run.runPublicId())) {
            if (visibleBindings.contains(local.binding().bindingUuid())) continue;
            try {
                store.cancel(local.binding().bindingUuid());
                cleanupLoaded(server, local.binding().bindingUuid());
            } catch (IOException durableFailure) {
                LOGGER.error("event=quest_v2_escort_cleanup_not_saved binding={}",
                        local.binding().bindingUuid(), durableFailure);
            }
        }
        for (QuestV2Models.Requirement objective : run.objectives()) {
            if (objective.escortRequirement() == null) continue;
            QuestV2Models.EscortAssignment remote = objective.escortRequirement().assignment();
            try {
                if (remote.state().equals("pending_spawn")) {
                    reconcilePending(server, playerUuid, run.runPublicId(), objective, remote);
                } else {
                    reconcileRemote(server, playerUuid, run.runPublicId(), objective, remote);
                }
            } catch (IOException durableFailure) {
                report(playerUuid, remote.bindingUuid(), "local_save_failed");
                LOGGER.error("event=quest_v2_escort_reconcile_not_saved binding={}",
                        remote.bindingUuid(), durableFailure);
            }
        }
    }

    private void reconcileRecovery(MinecraftServer server, UUID playerUuid, UUID runPublicId,
                                   QuestV2Models.Requirement objective,
                                   QuestV2Models.EscortAssignment remote,
                                   QuestV2EscortStore.Pending recovery) throws IOException {
        QuestV2EscortStore.Assignment local = store.assignment(remote.bindingUuid());
        if (local == null) {
            store.resolveRecoveryAbsent(recovery.fact().eventUuid());
            return;
        }
        if (remote.state().equals("pending_spawn")) {
            QuestV2EscortBinding expected = binding(playerUuid, runPublicId, objective, remote,
                    local.binding().entityUuid());
            if (recovery.fact().kind().equals("escort_spawned") && local.binding().equals(expected)) {
                store.retrySpawnRecovery(recovery.fact().eventUuid(), clock.millis());
            } else {
                store.startRecovery(recovery, QuestV2EscortStore.PendingState.REPAIR, false);
                report(playerUuid, remote.bindingUuid(), "terminal_fact_for_pending_assignment");
            }
            return;
        }
        QuestV2EscortBinding authoritative = binding(playerUuid, runPublicId, objective, remote,
                remote.entityUuid());
        QuestV2EscortStore.Phase phase = phase(remote.state());
        QuestV2EscortBinding replaced = local.binding();
        store.resolveRecovery(recovery.fact().eventUuid(), authoritative, phase);
        if (!replaced.entityUuid().equals(authoritative.entityUuid())) {
            discardLoaded(server, replaced);
        }
        LOGGER.warn("event=quest_v2_escort_fact_reconciled event_uuid={} kind={} remote_phase={}",
                recovery.fact().eventUuid(), recovery.fact().kind(), phase.wire());
    }

    private void reconcilePending(MinecraftServer server, UUID playerUuid, UUID runPublicId,
                                  QuestV2Models.Requirement objective,
                                  QuestV2Models.EscortAssignment remote) throws IOException {
        QuestV2EscortStore.Assignment local = store.assignment(remote.bindingUuid());
        if (local == null) {
            List<QuestGiverEntity> givers = mappedGivers(server, remote.giverPublicId());
            if (givers.isEmpty()) return; // The giver's chunk is not loaded; wait without forcing it.
            if (givers.size() != 1) {
                report(playerUuid, remote.bindingUuid(), "ambiguous_world_npc_mapping");
                return;
            }
            ServerPlayer player = server == null ? null : server.getPlayerList().getPlayer(playerUuid);
            if (player == null) return;
            QuestGiverEntity source = givers.getFirst();
            UUID entityUuid = UUID.randomUUID();
            QuestV2EscortBinding binding = binding(playerUuid, runPublicId, objective, remote, entityUuid);
            QuestV2EscortStore.Fact spawn = QuestV2EscortStore.Fact.spawned(binding,
                    UUID.randomUUID(), UUID.randomUUID(), occurredAt());
            BlockPos origin = source.blockPosition();
            local = new QuestV2EscortStore.Assignment(binding, QuestV2EscortStore.Phase.CLAIMED,
                    spawn.body(), source.level().dimension().location().toString(),
                    origin.getX(), origin.getY(), origin.getZ(), false);
            if (!store.claim(local)) {
                report(playerUuid, remote.bindingUuid(), "player_slot_or_store_full");
                return;
            }
        }
        QuestV2EscortBinding expected = binding(playerUuid, runPublicId, objective, remote,
                local.binding().entityUuid());
        if (!local.binding().equals(expected)) {
            report(playerUuid, remote.bindingUuid(), "assignment_changed");
            return;
        }
        spawnClaimed(server, local);
    }

    private void spawnClaimed(MinecraftServer server, QuestV2EscortStore.Assignment assignment) throws IOException {
        QuestGiverEntity existing = escort(server, assignment.binding().entityUuid());
        if (existing != null) {
            QuestV2EscortBinding entityBinding = existing.getQuestV2EscortBinding();
            if (entityBinding == null) existing.setQuestV2EscortBinding(assignment.binding());
            else if (!entityBinding.equals(assignment.binding())) {
                report(assignment.binding().ownerPlayerUuid(), assignment.binding().bindingUuid(),
                        "entity_binding_conflict");
                return;
            }
            if (assignment.phase() == QuestV2EscortStore.Phase.CLAIMED) {
                store.markBound(assignment.binding().bindingUuid());
            }
            drain(server, assignment.binding().ownerPlayerUuid());
            return;
        }
        if (assignment.phase() != QuestV2EscortStore.Phase.CLAIMED
                && assignment.phase() != QuestV2EscortStore.Phase.BOUND || server == null) return;
        List<QuestGiverEntity> givers = mappedGivers(server, assignment.binding().giverPublicId());
        if (givers.size() != 1) return;
        QuestGiverEntity source = givers.getFirst();
        ServerLevel spawnLevel = null;
        for (ServerLevel level : server.getAllLevels()) {
            if (level.dimension().location().toString().equals(assignment.originDimension())) {
                spawnLevel = level; break;
            }
        }
        BlockPos origin = new BlockPos(assignment.originX(), assignment.originY(), assignment.originZ());
        if (spawnLevel == null || !spawnLevel.hasChunkAt(origin)) return;
        QuestGiverEntity spawned = EntityRegistry.QUEST_GIVER.get().create(spawnLevel);
        if (spawned == null) {
            report(assignment.binding().ownerPlayerUuid(), assignment.binding().bindingUuid(),
                    "entity_factory_failed");
            return;
        }
        spawned.setUUID(assignment.binding().entityUuid());
        spawned.setPersonalName(source.getPersonalName());
        spawned.setGender(source.getGender());
        spawned.setCityName(source.getCityName());
        spawned.setOutfitKey(source.getOutfitKey());
        spawned.setWorldNpcPublicId(null); // Copies are assignments, never additional route givers.
        spawned.setQuestGiverApiId(source.resolveQuestGiverApiId());
        spawned.setLocalDirections(source.getLocalDirections());
        spawned.clearRestriction();
        spawned.moveTo(origin.getX() + 0.5D, origin.getY(), origin.getZ() + 0.5D,
                source.getYRot(), 0.0F);
        spawned.setQuestV2EscortBinding(assignment.binding());
        if (!spawnLevel.addFreshEntity(spawned)) {
            report(assignment.binding().ownerPlayerUuid(), assignment.binding().bindingUuid(),
                    "entity_add_failed");
            return;
        }
        // Admission has committed. EntityJoinLevelEvent is intentionally not an authority boundary.
        if (assignment.phase() == QuestV2EscortStore.Phase.CLAIMED) {
            store.markBound(assignment.binding().bindingUuid());
        }
        LOGGER.info("event=quest_v2_escort_entity_admitted binding={} entity={} owner={} giver={} recovery={}",
                assignment.binding().bindingUuid(), spawned.getUUID(),
                assignment.binding().ownerPlayerUuid(),
                assignment.binding().giverPublicId(), assignment.phase() == QuestV2EscortStore.Phase.BOUND);
        drain(server, assignment.binding().ownerPlayerUuid());
    }

    private void reconcileRemote(MinecraftServer server, UUID playerUuid, UUID runPublicId,
                                 QuestV2Models.Requirement objective,
                                 QuestV2Models.EscortAssignment remote) throws IOException {
        QuestV2EscortBinding binding = binding(playerUuid, runPublicId, objective, remote, remote.entityUuid());
        QuestV2EscortStore.Assignment local = store.assignment(remote.bindingUuid());
        if (local == null) {
            var destination = binding.destinationBinding();
            var first = destination.blockPositions().getFirst();
            local = new QuestV2EscortStore.Assignment(binding, QuestV2EscortStore.Phase.BOUND, null,
                    destination.dimensionKey(), first.x(), first.y(), first.z(), false);
            if (!store.importBound(local)) {
                report(playerUuid, binding.bindingUuid(), "store_full");
                return;
            }
        }
        if (!local.binding().equals(binding)) {
            report(playerUuid, binding.bindingUuid(), "remote_binding_conflict");
            return;
        }
        QuestV2EscortStore.Phase phase = phase(remote.state());
        store.reconcilePhase(binding, phase);
        QuestGiverEntity entity = escort(server, binding.entityUuid());
        if (entity != null) {
            QuestV2EscortBinding existing = entity.getQuestV2EscortBinding();
            if (existing == null) entity.setQuestV2EscortBinding(binding);
            else if (!existing.equals(binding)) {
                report(playerUuid, binding.bindingUuid(), "loaded_entity_binding_conflict");
                return;
            }
        }
        if (phase == QuestV2EscortStore.Phase.BOUND && entity == null) {
            QuestV2EscortStore.Assignment recovered = store.assignment(binding.bindingUuid());
            if (recovered != null) spawnClaimed(server, recovered);
        }
        if (phase.terminal()) cleanupLoaded(server, binding.bindingUuid());
    }

    private static QuestV2EscortStore.Phase phase(String state) {
        return switch (state) {
            case "bound" -> QuestV2EscortStore.Phase.BOUND;
            case "arrived" -> QuestV2EscortStore.Phase.ARRIVED;
            case "died" -> QuestV2EscortStore.Phase.DIED;
            case "cancelled" -> QuestV2EscortStore.Phase.CANCELLED;
            default -> throw new IllegalArgumentException("escort state");
        };
    }

    private static QuestV2EscortBinding binding(UUID playerUuid, UUID runPublicId,
                                                QuestV2Models.Requirement objective,
                                                QuestV2Models.EscortAssignment remote,
                                                UUID entityUuid) {
        if (entityUuid == null) throw new IllegalArgumentException("escort entity UUID");
        return new QuestV2EscortBinding(runPublicId, objective.publicId(), remote.activationPublicId(),
                remote.bindingUuid(), entityUuid, playerUuid, remote.giverPublicId(),
                remote.destinationKey(), remote.destinationBinding());
    }

    synchronized boolean follows(QuestGiverEntity entity) {
        QuestV2EscortBinding binding = entity.getQuestV2EscortBinding();
        if (binding == null || !binding.entityUuid().equals(entity.getUUID())) return false;
        QuestV2EscortStore.Assignment assignment = store.assignment(binding.bindingUuid());
        return assignment != null && assignment.phase() == QuestV2EscortStore.Phase.BOUND
                && assignment.binding().equals(binding);
    }

    synchronized void tick(MinecraftServer server, QuestGiverEntity entity) {
        QuestV2EscortBinding binding = entity.getQuestV2EscortBinding();
        if (binding == null || !binding.entityUuid().equals(entity.getUUID())) return;
        QuestV2EscortStore.Assignment assignment = ensureEntityAssignment(entity, binding);
        if (assignment == null) return;
        if (assignment.phase().terminal()) {
            cleanupLoaded(server, binding.bindingUuid());
            return;
        }
        if (assignment.phase() == QuestV2EscortStore.Phase.CLAIMED) {
            try { store.markBound(binding.bindingUuid()); }
            catch (IOException failure) {
                report(binding.ownerPlayerUuid(), binding.bindingUuid(), "local_save_failed"); return;
            }
        }
        try {
            store.recordLoadedPosition(binding, entity.level().dimension().location().toString(),
                    entity.blockPosition());
        } catch (IOException failure) {
            report(binding.ownerPlayerUuid(), binding.bindingUuid(), "position_not_saved");
            return;
        }
        if (!entity.isAlive() || store.assignment(binding.bindingUuid()).phase() != QuestV2EscortStore.Phase.BOUND) {
            return;
        }
        if (!entity.level().dimension().location().toString().equals(binding.destinationBinding().dimensionKey())) {
            return;
        }
        ServerPlayer player = server.getPlayerList().getPlayer(binding.ownerPlayerUuid());
        if (player == null || player.level() != entity.level() || !player.isAlive()) return;
        for (QuestV2Models.DestinationBlock block : binding.destinationBinding().blockPositions()) {
            BlockPos destination = new BlockPos(block.x(), block.y(), block.z());
            Vec3 center = Vec3.atCenterOf(destination);
            if (player.position().distanceToSqr(center) <= square(binding.destinationBinding().playerRadius())
                    && entity.position().distanceToSqr(center) <= square(binding.destinationBinding().escortRadius())) {
                captureArrival(server, entity, player, destination);
                return;
            }
        }
    }

    synchronized void died(MinecraftServer server, QuestGiverEntity entity) {
        QuestV2EscortBinding binding = entity.getQuestV2EscortBinding();
        if (binding == null || !binding.entityUuid().equals(entity.getUUID())) return;
        QuestV2EscortStore.Assignment assignment = ensureEntityAssignment(entity, binding);
        if (assignment == null || assignment.phase() != QuestV2EscortStore.Phase.BOUND) return;
        QuestV2EscortStore.Fact fact = QuestV2EscortStore.Fact.died(binding, UUID.randomUUID(),
                UUID.randomUUID(), occurredAt());
        captureTerminal(server, binding, QuestV2EscortStore.Phase.DIED, fact);
    }

    private void captureArrival(MinecraftServer server, QuestGiverEntity entity, ServerPlayer player,
                                BlockPos destination) {
        QuestV2EscortBinding binding = entity.getQuestV2EscortBinding();
        QuestV2EscortStore.Fact fact = QuestV2EscortStore.Fact.arrived(binding, UUID.randomUUID(),
                UUID.randomUUID(), occurredAt(), destination, player.position(), entity.position());
        if (captureTerminal(server, binding, QuestV2EscortStore.Phase.ARRIVED, fact)) {
            entity.getNavigation().stop();
        }
    }

    private boolean captureTerminal(MinecraftServer server, QuestV2EscortBinding binding,
                                    QuestV2EscortStore.Phase phase, QuestV2EscortStore.Fact fact) {
        try {
            if (!store.captureTerminal(binding.bindingUuid(), phase, fact)) return false;
        } catch (IOException unsaved) {
            LOGGER.error("event=quest_v2_escort_fact_not_recorded binding={} kind={} reason=save_failed",
                    binding.bindingUuid(), fact.kind(), unsaved);
            host.message(binding.ownerPlayerUuid(), NOT_RECORDED);
            return false;
        }
        drain(server, binding.ownerPlayerUuid());
        cleanupLoaded(server, binding.bindingUuid());
        return true;
    }

    synchronized void joined(MinecraftServer server, QuestGiverEntity entity) {
        QuestV2EscortBinding binding = entity.getQuestV2EscortBinding();
        if (binding == null || !binding.entityUuid().equals(entity.getUUID())) return;
        QuestV2EscortStore.Assignment assignment = ensureEntityAssignment(entity, binding);
        if (assignment == null) return;
        if (assignment.phase().terminal()) cleanupLoaded(server, binding.bindingUuid());
        else if (assignment.phase() == QuestV2EscortStore.Phase.CLAIMED) {
            try { store.markBound(binding.bindingUuid()); }
            catch (IOException failure) {
                LOGGER.error("event=quest_v2_escort_join_not_saved binding={}", binding.bindingUuid(), failure);
            }
        }
        drain(server, binding.ownerPlayerUuid());
    }

    private QuestV2EscortStore.Assignment ensureEntityAssignment(QuestGiverEntity entity,
                                                                  QuestV2EscortBinding binding) {
        QuestV2EscortStore.Assignment assignment = store.assignment(binding.bindingUuid());
        if (assignment != null) return assignment.binding().equals(binding) ? assignment : null;
        String reason = store.tombstones(binding) ? "cleanup_tombstone" : "unknown_binding";
        LOGGER.warn("event=quest_v2_escort_stale_entity_fenced binding={} entity={} reason={}",
                binding.bindingUuid(), binding.entityUuid(), reason);
        entity.getNavigation().stop();
        entity.clearQuestV2EscortBinding(binding.bindingUuid());
        entity.discard();
        return null;
    }

    /** Bounded periodic pass: it touches only durable rows and entities already loaded by Minecraft. */
    synchronized void maintain(MinecraftServer server) {
        for (QuestV2EscortStore.Assignment assignment : store.assignments()) {
            try {
                if (assignment.phase() == QuestV2EscortStore.Phase.CLAIMED) spawnClaimed(server, assignment);
                else if (assignment.phase() == QuestV2EscortStore.Phase.BOUND
                        && escort(server, assignment.binding().entityUuid()) == null) {
                    spawnClaimed(server, assignment);
                }
                else if (assignment.phase().terminal()) cleanupLoaded(server, assignment.binding().bindingUuid());
            } catch (IOException durableFailure) {
                LOGGER.error("event=quest_v2_escort_maintenance_not_saved binding={}",
                        assignment.binding().bindingUuid(), durableFailure);
            }
        }
        store.players().forEach(player -> drain(server, player));
    }

    private void cleanupLoaded(MinecraftServer server, UUID bindingUuid) {
        QuestV2EscortStore.Assignment assignment = store.assignment(bindingUuid);
        if (assignment == null || !assignment.phase().terminal()) return;
        QuestGiverEntity entity = escort(server, assignment.binding().entityUuid());
        if (entity == null) {
            if (!assignment.entityAdmitted()) {
                try {
                    store.markEntityCleanupDone(bindingUuid);
                    store.completeCleanup(bindingUuid);
                } catch (IOException failure) {
                    LOGGER.error("event=quest_v2_escort_pre_spawn_cleanup_not_saved binding={}",
                            bindingUuid, failure);
                }
                return;
            }
            // Only our persisted cleanup proof distinguishes a prior discard from an unloaded NPC.
            if (assignment.entityCleanupDone()) {
                try { store.completeCleanup(bindingUuid); }
                catch (IOException failure) {
                    LOGGER.error("event=quest_v2_escort_cleanup_completion_not_saved binding={}",
                            bindingUuid, failure);
                }
            }
            return;
        }
        QuestV2EscortBinding current = entity.getQuestV2EscortBinding();
        if (!assignment.binding().equals(current)) {
            LOGGER.warn("event=quest_v2_escort_old_cleanup_skipped binding={} entity={} reason=new_binding",
                    bindingUuid, entity.getUUID());
            try {
                store.markEntityCleanupDone(bindingUuid);
                store.completeCleanup(bindingUuid);
            }
            catch (IOException failure) {
                LOGGER.error("event=quest_v2_escort_cleanup_fence_not_saved binding={}", bindingUuid, failure);
            }
            return;
        }
        entity.getNavigation().stop();
        entity.clearQuestV2EscortBinding(bindingUuid);
        entity.discard();
        try {
            store.markEntityCleanupDone(bindingUuid);
            store.completeCleanup(bindingUuid);
        }
        catch (IOException failure) {
            LOGGER.error("event=quest_v2_escort_cleanup_completion_not_saved binding={}", bindingUuid, failure);
        }
    }

    private static void discardLoaded(MinecraftServer server, QuestV2EscortBinding binding) {
        QuestGiverEntity entity = escort(server, binding.entityUuid());
        if (entity == null || !binding.equals(entity.getQuestV2EscortBinding())) return;
        entity.getNavigation().stop();
        entity.clearQuestV2EscortBinding(binding.bindingUuid());
        entity.discard();
    }

    synchronized void drain(MinecraftServer server, UUID playerUuid) {
        if (sending.contains(playerUuid)) return;
        QuestV2EscortStore.Pending row = store.nextDue(playerUuid, clock.millis());
        if (row == null) return;
        sending.add(playerUuid);
        CompletableFuture<QuestV2Client.Response> answer;
        try { answer = client.observation(server, row.fact().bytes()); }
        catch (RuntimeException unavailable) { answer = CompletableFuture.failedFuture(unavailable); }
        answer.whenCompleteAsync((response, failure) -> settle(server, row, response, failure),
                host.executor(server));
    }

    private synchronized void settle(MinecraftServer server, QuestV2EscortStore.Pending row,
                                     QuestV2Client.Response response, Throwable failure) {
        QuestV2EscortStore.Fact fact = row.fact();
        sending.remove(fact.ownerPlayerUuid());
        if (failure != null || response.retryable()) {
            retry(row, failure != null || response.failure() != null ? "transport_failure" : "http_" + response.status());
            return;
        }
        String outcome;
        try { outcome = QuestV2Protocol.escortAnswer(fact, response.status(), response.body()); }
        catch (RuntimeException malformed) {
            QuestV2EscortStore.Pending later = row.afterMalformed(clock.millis());
            save(later);
            if (later.state().held()) {
                host.message(fact.ownerPlayerUuid(), HELD);
                drain(server, fact.ownerPlayerUuid());
            }
            return;
        }
        row = row.afterContractAnswer();
        if (response.status() == 401 || response.status() == 403) {
            retry(row, outcome); return;
        }
        if (outcome.equals("unsupported_capability")) {
            save(row.suspended(clock.millis()));
            report(fact.ownerPlayerUuid(), fact.bindingUuid(), outcome);
            try { host.answered(server, fact.ownerPlayerUuid(), fact.runPublicId()); }
            catch (IOException followupFailure) {
                LOGGER.error("event=quest_v2_escort_followup_not_saved event_uuid={}",
                        fact.eventUuid(), followupFailure);
            }
            return;
        }
        if (outcome.equals("escort_not_bound") && !fact.kind().equals("escort_spawned")) {
            try {
                if (!store.requeueSpawn(fact.bindingUuid())) {
                    save(row.suspended(clock.millis()));
                    report(fact.ownerPlayerUuid(), fact.bindingUuid(), "spawn_requeue_unavailable");
                    return;
                }
                save(row.afterFailure(clock.millis()));
            } catch (IOException failureToSave) {
                retry(row, "spawn_requeue_failed");
            }
            drain(server, fact.ownerPlayerUuid());
            return;
        }
        QuestV2EscortStore.PendingState recovery = switch (outcome) {
            case "already_escorting", "not_found" -> QuestV2EscortStore.PendingState.REFRESH;
            case "conflict", "evidence_rejected" -> QuestV2EscortStore.PendingState.RECONCILE;
            case "invalid_request", "invalid_identity", "unsupported_version" ->
                    QuestV2EscortStore.PendingState.REPAIR;
            default -> null;
        };
        if (recovery != null) {
            boolean cancelEntity = fact.kind().equals("escort_spawned");
            try {
                store.startRecovery(row, recovery, cancelEntity);
                if (cancelEntity) cleanupLoaded(server, fact.bindingUuid());
            } catch (IOException failureToSave) {
                retry(row, "recovery_not_saved");
                return;
            }
            report(fact.ownerPlayerUuid(), fact.bindingUuid(), outcome);
            if (recovery.recovering()) {
                try {
                    host.answered(server, fact.ownerPlayerUuid(), fact.runPublicId());
                } catch (IOException followupFailure) {
                    LOGGER.error("event=quest_v2_escort_recovery_refresh_not_saved event_uuid={}",
                            fact.eventUuid(), followupFailure);
                }
            } else {
                host.message(fact.ownerPlayerUuid(), HELD);
            }
            LOGGER.warn("event=quest_v2_escort_fact_recovery event_uuid={} kind={} status={} reason={} action={}",
                    fact.eventUuid(), fact.kind(), response.status(), outcome, recovery.wire());
            drain(server, fact.ownerPlayerUuid());
            return;
        }
        try {
            if (response.status() != 200) {
                throw new IllegalArgumentException("settled escort answer status");
            }
            host.answered(server, fact.ownerPlayerUuid(), fact.runPublicId());
            store.retire(fact.eventUuid());
            cleanupLoaded(server, fact.bindingUuid());
        } catch (IOException unsaved) {
            retry(row, "local_save_failed"); return;
        }
        LOGGER.info("event=quest_v2_escort_fact_settled event_uuid={} kind={} status={} result={}",
                fact.eventUuid(), fact.kind(), response.status(), outcome);
        drain(server, fact.ownerPlayerUuid());
    }

    private void retry(QuestV2EscortStore.Pending row, String reason) {
        QuestV2EscortStore.Pending later = row.afterFailure(clock.millis());
        LOGGER.warn("event=quest_v2_escort_fact_retry event_uuid={} kind={} attempts={} reason={}",
                row.fact().eventUuid(), row.fact().kind(), later.attempts(), reason);
        save(later);
    }

    private void save(QuestV2EscortStore.Pending row) {
        try { store.update(row); }
        catch (IOException unsaved) {
            LOGGER.error("event=quest_v2_escort_schedule_not_saved event_uuid={}",
                    row.fact().eventUuid(), unsaved);
        }
    }

    private void report(UUID playerUuid, UUID bindingUuid, String reason) {
        if (!reported.computeIfAbsent(playerUuid, ignored -> new HashSet<>()).add(bindingUuid + ":" + reason)) return;
        LOGGER.error("event=quest_v2_escort_suspended player={} binding={} reason={}",
                playerUuid, bindingUuid, reason);
        host.message(playerUuid, "Escort progress is waiting for a safe retry.");
    }

    private String occurredAt() { return QuestActionEventProtocol.formatOccurredAt(clock.millis()); }
    private static double square(double value) { return value * value; }

    private static List<QuestGiverEntity> mappedGivers(MinecraftServer server, UUID giverPublicId) {
        List<QuestGiverEntity> result = new ArrayList<>();
        if (server == null) return result;
        for (ServerLevel level : server.getAllLevels()) {
            for (Entity entity : level.getAllEntities()) {
                if (entity instanceof QuestGiverEntity giver && giver.isAlive()
                        && giver.getQuestV2EscortBinding() == null
                        && giverPublicId.equals(giver.getWorldNpcPublicId())) result.add(giver);
            }
        }
        return result;
    }

    private static QuestGiverEntity escort(MinecraftServer server, UUID entityUuid) {
        if (server == null) return null;
        for (ServerLevel level : server.getAllLevels()) {
            Entity entity = level.getEntity(entityUuid);
            if (entity instanceof QuestGiverEntity giver) return giver;
        }
        return null;
    }

    int pending(UUID playerUuid) { return store.pendingFor(playerUuid); }
    Set<UUID> players() { return store.players(); }
    boolean hasPending(UUID playerUuid) { return store.hasPending(playerUuid); }

    synchronized void worldSaved() {
        try {
            store.clearTombstonesAfterWorldSave();
        } catch (IOException failure) {
            LOGGER.error("event=quest_v2_escort_tombstones_not_cleared reason=world_save_fence_failed", failure);
        }
    }
}
