package com.seggellion.britannia_mod.quest.action;

import com.google.gson.JsonObject;
import com.mojang.logging.LogUtils;
import com.seggellion.britannia_mod.quest.v2.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.nio.charset.StandardCharsets;
import java.util.*;

/** Protocol adapter over the existing durable action outbox. No client-supplied evidence. */
public final class QuestV2Observations {
    private static final Map<MinecraftServer, Set<UUID>> IN_FLIGHT = new WeakHashMap<>();
    private static QuestV2Client client = new QuestV2Client();
    private QuestV2Observations() {}

    public static boolean subscribes(QuestV2Models.Requirement requirement, QuestAction action) {
        return requirement.objectiveType().equals("action") && !requirement.complete()
                && requirement.activationPublicId() != null && requirement.progressPolicy().equals("event_count")
                && requirement.referenceKey().equals(action.wireName());
    }

    static List<UUID> publish(ServerPlayer player, QuestAction action, ServerLevel level, BlockPos position,
                              QuestActionSubject subject, QuestV2Loader loader) {
        if (!player.server.isSameThread()) throw new IllegalStateException("server thread required");
        List<UUID> result = new ArrayList<>();
        BlockPos where = position == null ? player.blockPosition() : position;
        long now = QuestActionDispatcher.now();
        for (var run : loader.activeRequirements(player.getUUID())) {
            for (var objective : run.objectives()) {
                if (!Set.of("action", "deliver", "skill_attainment", "slay").contains(objective.objectiveType())) {
                    LogUtils.getLogger().warn("event=quest_v2_unsupported_family family={} run={}",
                            objective.objectiveType(), run.runPublicId());
                }
                if (!subscribes(objective, action)) continue;
                var event = new QuestActionEvent(UUID.randomUUID(), player.getUUID(), action,
                        QuestActionEventProtocol.formatOccurredAt(now), level.dimension().location().toString(),
                        where.getX(), where.getY(), where.getZ(), subject, null);
                var row = new QuestActionOutboxEntry(event, 0, now, 0, "",
                        new QuestActionOutboxEntry.V2Target(run.runPublicId(), objective.publicId(),
                                objective.activationPublicId(), UUID.randomUUID()));
                if (QuestV2ObservationOutbox.enqueue(player.server, row)
                        == QuestActionOutboxStore.RecordOutcome.CREATED) {
                    result.add(event.eventUuid());
                    attempt(player.server, row);
                } else {
                    player.sendSystemMessage(net.minecraft.network.chat.Component.literal("Quest progress could not be recorded. Please try again shortly."));
                    LogUtils.getLogger().error("event=quest_v2_observation_not_recorded player={} event_uuid={}", player.getUUID(), row.eventUuid());
                }
            }
        }
        return List.copyOf(result);
    }

    /** All fields, including correlation and time, come from the saved row on every attempt. */
    public static byte[] encode(QuestActionOutboxEntry row) {
        var target = Objects.requireNonNull(row.v2());
        JsonObject root = new JsonObject();
        root.addProperty("contract_version", 2);
        root.addProperty("event_uuid", row.eventUuid().toString());
        root.addProperty("request_uuid", target.request().toString());
        root.addProperty("run_public_id", target.run().toString());
        root.addProperty("objective_public_id", target.objective().toString());
        root.addProperty("occurred_at", row.event().occurredAt());
        JsonObject observation = new JsonObject();
        observation.addProperty("kind", "action");
        observation.addProperty("action", row.event().action().wireName());
        root.add("observation", observation);
        return root.toString().getBytes(StandardCharsets.UTF_8);
    }

    static void attempt(MinecraftServer server, QuestActionOutboxEntry row) {
        attempt(server, row, false);
    }

    /** Compatibility replay for V2 rows written to the shared store before it was separated. */
    static void attemptLegacyOutbox(MinecraftServer server, QuestActionOutboxEntry row) {
        attempt(server, row, true);
    }

    private static void attempt(MinecraftServer server, QuestActionOutboxEntry row,
                                boolean legacyOutbox) {
        QuestV2Loader loader = QuestV2Runtime.get(server);
        if (loader == null || !loader.gameplayEnabled(row.playerUuid()) || row.lastError().equals("held_malformed_answer")) return;
        Set<UUID> sending = IN_FLIGHT.computeIfAbsent(server, ignored -> new HashSet<>());
        if (!sending.add(row.eventUuid())) return;
        client.observation(server, encode(row)).whenComplete((answer, failure) -> server.execute(() -> {
            sending.remove(row.eventUuid());
            if (failure != null || answer.retryable()) {
                retry(server, row, "transport_failure", legacyOutbox);
                return;
            }
            try {
                validateAnswer(row, answer.status(), answer.body());
                // A durable follow-up also covers answer loss after Rails committed, and terminal runs.
                loader.gameplayAnswered(server, row.playerUuid(), row.v2().run());
                remove(server, row.eventUuid(), legacyOutbox);
                LogUtils.getLogger().info("event=quest_v2_observation_retired event_uuid={} status={}",
                        row.eventUuid(), answer.status());
            } catch (java.io.IOException durableFailure) {
                retry(server, row, "followup_unavailable", legacyOutbox);
            } catch (RuntimeException invalid) {
                note(server, row.eventUuid(), QuestActionOutboxEntry::holdMalformedAnswer, legacyOutbox);
                forceSynchronousFlush(server, legacyOutbox);
                LogUtils.getLogger().error("event=quest_v2_observation_held event_uuid={} reason=malformed_terminal_answer", row.eventUuid());
            }
        }));
    }

    static void validateAnswer(QuestActionOutboxEntry row, int status, byte[] body) {
        if (status != 200) {
            QuestV2Protocol.observationRefusal(row.v2().run(), row.v2().request(), status, body);
            return;
        }
        JsonObject root = QuestV2Protocol.parseEnvelope(body);
        Set<String> fields = new HashSet<>(Set.of("contract_version", "run_public_id", "event_uuid", "request_uuid",
                "result", "run_revision", "replayed"));
        if (!root.getAsJsonPrimitive("replayed").isBoolean()) throw new IllegalArgumentException("replayed");
        if (root.get("replayed").getAsBoolean()) {
            fields.add("original_request_uuid");
            UUID.fromString(root.get("original_request_uuid").getAsString());
        }
        if (!root.keySet().equals(fields) || !root.getAsJsonPrimitive("run_revision").isNumber()
                || !root.get("run_revision").getAsString().matches("[0-9]{1,18}"))
            throw new IllegalArgumentException("observation fields");
        if (!root.get("event_uuid").getAsString().equals(row.eventUuid().toString())
                || !root.get("request_uuid").getAsString().equals(row.v2().request().toString())
                || !root.get("run_public_id").getAsString().equals(row.v2().run().toString())
                || !Set.of("applied", "stale", "irrelevant")
                .contains(root.get("result").getAsString())) throw new IllegalArgumentException("correlation");
    }

    private static void retry(MinecraftServer server, QuestActionOutboxEntry row, String reason,
                              boolean legacyOutbox) {
        note(server, row.eventUuid(), saved -> saved.withFailure(reason, QuestActionDispatcher.now()),
                legacyOutbox);
    }

    private static void remove(MinecraftServer server, UUID eventUuid, boolean legacyOutbox) {
        if (legacyOutbox) QuestActionOutbox.remove(server, eventUuid);
        else QuestV2ObservationOutbox.remove(server, eventUuid);
    }

    private static void note(MinecraftServer server, UUID eventUuid,
                             java.util.function.UnaryOperator<QuestActionOutboxEntry> change,
                             boolean legacyOutbox) {
        if (legacyOutbox) QuestActionOutbox.note(server, eventUuid, change);
        else QuestV2ObservationOutbox.note(server, eventUuid, change);
    }

    private static void forceSynchronousFlush(MinecraftServer server, boolean legacyOutbox) {
        if (legacyOutbox) QuestActionOutbox.forceSynchronousFlush(server);
        else QuestV2ObservationOutbox.forceSynchronousFlush(server);
    }

    public static void installClientForTesting(QuestV2Client replacement) {
        client = replacement == null ? new QuestV2Client() : replacement;
    }
}
