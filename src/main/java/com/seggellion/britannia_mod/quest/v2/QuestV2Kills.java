package com.seggellion.britannia_mod.quest.v2;

import com.mojang.logging.LogUtils;
import com.seggellion.britannia_mod.quest.action.QuestActionEventProtocol;
import com.seggellion.britannia_mod.quest.authority.QuestAuthorityFingerprint;
import com.seggellion.britannia_mod.quest.authority.QuestAuthoritySnapshot;
import net.minecraft.server.MinecraftServer;
import org.slf4j.Logger;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

/**
 * Release-1 kill producer (contract v2-r7, design sections 2.2 and 3.2).
 *
 * <p>A death is matched only against requirements that were already installed, is addressed to one
 * activation, and is on disk before it is sent. Nothing here reports progress: Rails decides, and
 * the ordinary requirements/journal refresh shows the result.
 */
final class QuestV2Kills {
    enum Capture { RECORDED, NOT_TRACKED, DUPLICATE, AMBIGUOUS, SUSPENDED, REFUSED }

    /** The loader services a settled answer needs. */
    interface Host {
        void answered(MinecraftServer server, UUID playerUuid, UUID runPublicId) throws IOException;
        void message(UUID playerUuid, String message);
        Executor executor(MinecraftServer server);
    }

    private record Target(UUID runPublicId, QuestV2Models.Requirement objective) {}

    static final String NOT_RECORDED = "That kill could not be recorded for your quest. Please try again shortly.";
    static final String NOT_COUNTED = "Kills cannot be counted for this quest right now.";
    static final String HELD = "A quest kill could not be confirmed and is waiting for review.";
    private static final int RECENT_DEATHS = 1024;
    private static final Logger LOGGER = LogUtils.getLogger();
    private static volatile String liveEntityDigest;

    private final QuestV2KillOutbox outbox;
    private final QuestV2Client client;
    private final Clock clock;
    private final Host host;
    /** One request at a time per player, so an outage backlog cannot flood the executor. */
    private final Set<UUID> sending = new HashSet<>();
    /** Activations Rails refused as unsupported, until that player's next login. */
    private final Map<UUID, UUID> suspended = new HashMap<>();
    private final Set<String> reported = new HashSet<>();
    private final Set<UUID> recentDeaths = Collections.newSetFromMap(new LinkedHashMap<>() {
        @Override protected boolean removeEldestEntry(Map.Entry<UUID, Boolean> eldest) {
            return size() > RECENT_DEATHS;
        }
    });

    QuestV2Kills(QuestV2KillOutbox outbox, QuestV2Client client, Clock clock, Host host) {
        this.outbox = outbox; this.client = client; this.clock = clock; this.host = host;
    }

    /**
     * Records a final death. {@code active} is the requirements snapshot already held in memory; a
     * run whose requirements arrive later is never matched to this death.
     */
    synchronized Capture capture(MinecraftServer server, UUID playerUuid, List<QuestV2Models.Requirements> active,
                                 UUID victimUuid, String entityTypeId) {
        List<Target> targets = new ArrayList<>();
        for (QuestV2Models.Requirements run : active) {
            for (QuestV2Models.Requirement objective : run.objectives()) {
                if (objective.killRequirement() != null && !objective.complete()
                        && objective.killRequirement().entityTypeId().equals(entityTypeId)) {
                    targets.add(new Target(run.runPublicId(), objective));
                }
            }
        }
        if (targets.isEmpty()) return Capture.NOT_TRACKED;
        if (targets.size() > 1) {
            // Fan-out is deferred to M20 and choosing one activation would be a guess.
            report(playerUuid, playerUuid + ":" + entityTypeId, "several_open_activations", entityTypeId);
            return Capture.AMBIGUOUS;
        }
        Target target = targets.getFirst();
        UUID activation = target.objective().activationPublicId();
        String unusable = suspended.containsKey(activation) ? "unsupported_capability"
                : authorityMismatch(target.objective().killRequirement().authoritySelector());
        if (unusable != null) {
            report(playerUuid, activation.toString(), unusable, entityTypeId);
            return Capture.SUSPENDED;
        }
        UUID deathUuid = deathIdentity(victimUuid);
        if (recentDeaths.contains(deathUuid) || outbox.hasDeath(deathUuid)) return Capture.DUPLICATE;
        QuestV2KillOutbox.Kill kill = new QuestV2KillOutbox.Kill(UUID.randomUUID(), UUID.randomUUID(),
                target.runPublicId(), target.objective().publicId(),
                QuestActionEventProtocol.formatOccurredAt(clock.millis()), activation, victimUuid, entityTypeId,
                playerUuid, deathUuid);
        try {
            if (!outbox.enqueue(kill)) {
                LOGGER.error("event=quest_v2_kill_not_recorded player={} reason=outbox_full", playerUuid);
                host.message(playerUuid, NOT_RECORDED);
                return Capture.REFUSED;
            }
        } catch (IOException unsaved) {
            // Not durable, so it was never observed: nothing is sent and nothing is credited.
            LOGGER.error("event=quest_v2_kill_not_recorded player={} reason=save_failed", playerUuid, unsaved);
            host.message(playerUuid, NOT_RECORDED);
            return Capture.REFUSED;
        }
        recentDeaths.add(deathUuid);
        drain(server, playerUuid);
        return Capture.RECORDED;
    }

    synchronized void login(UUID playerUuid) {
        suspended.values().removeIf(playerUuid::equals);
        outbox.makeDue(playerUuid);
    }

    /** Sends the player's oldest due row; its answer continues with the next one. */
    synchronized void drain(MinecraftServer server, UUID playerUuid) {
        if (sending.contains(playerUuid)) return;
        QuestV2KillOutbox.Pending row = outbox.nextDue(playerUuid, clock.millis());
        if (row == null) return;
        sending.add(playerUuid);
        CompletableFuture<QuestV2Client.Response> answer;
        try {
            answer = client.observation(server, row.bytes());
        } catch (RuntimeException unavailable) {
            answer = CompletableFuture.failedFuture(unavailable);
        }
        answer.whenCompleteAsync((response, failure) -> settle(server, row, response, failure), host.executor(server));
    }

    private synchronized void settle(MinecraftServer server, QuestV2KillOutbox.Pending row,
                                     QuestV2Client.Response response, Throwable failure) {
        QuestV2KillOutbox.Kill kill = row.kill();
        UUID playerUuid = kill.creditedPlayerUuid();
        sending.remove(playerUuid);
        if (failure != null || response.retryable()) {
            retryLater(row, failure != null || response.failure() != null ? "transport_failure"
                    : "http_" + response.status());
            return;
        }
        String outcome;
        try {
            outcome = QuestV2Protocol.killAnswer(kill, response.status(), response.body());
        } catch (RuntimeException malformed) {
            LOGGER.error("event=quest_v2_kill_held event_uuid={} status={} reason=malformed_terminal_answer",
                    kill.eventUuid(), response.status());
            save(row.asHeld());
            host.message(playerUuid, HELD);
            drain(server, playerUuid);
            return;
        }
        if (response.status() == 401 || response.status() == 403) {
            // Refused before the body was read, so the fact is still owed.
            retryLater(row, outcome);
            return;
        }
        try {
            // The refresh is durable first; if either write fails the same body replays to the same receipt.
            host.answered(server, playerUuid, kill.runPublicId());
            outbox.retire(kill.eventUuid());
        } catch (IOException unsaved) {
            retryLater(row, "local_save_failed");
            return;
        }
        if (response.status() == 200) {
            LOGGER.info("event=quest_v2_kill_settled event_uuid={} result={}", kill.eventUuid(), outcome);
        } else {
            LOGGER.warn("event=quest_v2_kill_refused event_uuid={} status={} reason={}", kill.eventUuid(),
                    response.status(), outcome);
            if (outcome.equals("unsupported_capability")) suspended.put(kill.activationPublicId(), playerUuid);
        }
        drain(server, playerUuid);
    }

    private void retryLater(QuestV2KillOutbox.Pending row, String reason) {
        QuestV2KillOutbox.Pending later = row.afterFailure(clock.millis());
        LOGGER.warn("event=quest_v2_kill_retry event_uuid={} attempts={} reason={}", row.kill().eventUuid(),
                later.attempts(), reason);
        save(later);
    }

    private void save(QuestV2KillOutbox.Pending row) {
        try {
            outbox.update(row);
        } catch (IOException unsaved) {
            LOGGER.error("event=quest_v2_kill_schedule_not_saved event_uuid={}", row.kill().eventUuid(), unsaved);
        }
    }

    private void report(UUID playerUuid, String subject, String reason, String entityTypeId) {
        if (!reported.add(subject + ":" + reason)) return;
        LOGGER.error("event=quest_v2_kill_detector_suspended player={} entity_type={} reason={}", playerUuid,
                entityTypeId, reason);
        host.message(playerUuid, NOT_COUNTED);
    }

    /**
     * One identity per physical death. An entity UUID dies once, so deriving the identity from it
     * keeps it stable across handler re-entry, a restart, and a crash that rolls the mob back.
     */
    static UUID deathIdentity(UUID victimUuid) {
        return UUID.nameUUIDFromBytes(("britannia_mod:quest_v2_death:" + victimUuid).getBytes(StandardCharsets.UTF_8));
    }

    /** Null when this build is the one the run was pinned to; otherwise the reason it cannot evaluate it. */
    static String authorityMismatch(QuestV2Models.AuthoritySelector selector) {
        if (!selector.loader().equals(QuestAuthorityFingerprint.LOADER_FAMILY)) return "authority_loader_mismatch";
        try {
            return selector.sha256().equals(liveEntityDigest()) ? null : "authority_snapshot_mismatch";
        } catch (RuntimeException unavailable) {
            LOGGER.error("event=quest_v2_entity_snapshot_unavailable", unavailable);
            return "authority_snapshot_unavailable";
        }
    }

    /** The entity registry is frozen before a server starts, so one computation serves the process. */
    static String liveEntityDigest() {
        String digest = liveEntityDigest;
        if (digest == null) liveEntityDigest = digest = QuestAuthoritySnapshot.entitiesFromRegistry().digest();
        return digest;
    }
}
