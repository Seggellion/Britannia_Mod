package com.seggellion.britannia_mod.quest.handin;

import com.google.gson.JsonObject;
import com.mojang.logging.LogUtils;
import com.seggellion.britannia_mod.entity.CitizenEntity;
import com.seggellion.britannia_mod.player.PlayerDataStore;
import com.seggellion.britannia_mod.quest.action.QuestActionBackoff;
import com.seggellion.britannia_mod.quest.delivery.QuestRewardDeliveryReconciler;
import com.seggellion.britannia_mod.quest.v2.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import java.util.*;

/** Server-observed deliver offers and D-0116 recovery, using QuestHandinLedger and HANDIN_REMOVALS. */
public final class QuestV2Handins {
    private record Offer(UUID entity, QuestHandinLedgerEntry.V2Binding binding, long expires) {}
    private static final Map<MinecraftServer, Map<UUID, Offer>> OFFERS = new WeakHashMap<>();
    private static final Map<MinecraftServer, Map<UUID, Long>> DUE = new WeakHashMap<>();
    private static final Map<MinecraftServer, Map<UUID, Integer>> FAILURES = new WeakHashMap<>();
    private static final QuestItemHandinClient CLIENT = new QuestItemHandinClient();
    private QuestV2Handins() {}

    /** Called only by the server's entity interaction event. A second observed interaction confirms. */
    public static boolean interact(ServerPlayer player, Entity entity) {
        if (!player.server.isSameThread()) throw new IllegalStateException("server thread required");
        QuestV2Loader loader = QuestV2Runtime.get(player.server);
        if (loader == null || !loader.gameplayEnabled(player.getUUID()) || !valid(player, entity)) return false;
        UUID recipient = ((CitizenEntity) entity).getWorldNpcPublicId();
        if (recipient == null) return false;
        for (var run : loader.activeRequirements(player.getUUID())) {
            for (var objective : run.objectives()) {
                if (!objective.objectiveType().equals("deliver") || objective.complete()
                        || objective.activationPublicId() == null || !objective.referenceType().equals("item")
                        || !objective.progressPolicy().equals("consumption")
                        || !recipient.toString().equals(objective.recipientKey())) continue;
                var binding = new QuestHandinLedgerEntry.V2Binding(run.runPublicId(), objective.publicId(),
                        objective.activationPublicId(), recipient,
                        List.of(QuestHandinRemoval.literal(0, objective.referenceKey(), objective.quantity())));
                Map<UUID, Offer> offers = OFFERS.computeIfAbsent(player.server, ignored -> new HashMap<>());
                Offer previous = offers.remove(player.getUUID());
                if (previous != null && previous.entity().equals(entity.getUUID())
                        && previous.binding().equals(binding) && previous.expires() >= System.currentTimeMillis()) {
                    begin(player, entity, binding);
                } else {
                    offers.put(player.getUUID(), new Offer(entity.getUUID(), binding, System.currentTimeMillis() + 30_000));
                    player.sendSystemMessage(Component.literal("Interact again to hand over the quest items."));
                }
                return true;
            }
        }
        return false;
    }

    private static boolean valid(ServerPlayer player, Entity entity) {
        return entity instanceof CitizenEntity && entity.isAlive() && entity.level() == player.level()
                && player.serverLevel().getEntity(entity.getUUID()) == entity && player.distanceToSqr(entity) <= 64.0;
    }

    private static void begin(ServerPlayer player, Entity entity, QuestHandinLedgerEntry.V2Binding binding) {
        var store = QuestHandinLedger.store(player.server);
        QuestHandinLedgerEntry row = store.entriesFor(player.getUUID()).stream()
                .filter(r -> r.v2() != null && r.v2().activation().equals(binding.activation())
                        && r.localState() != QuestHandinLocalState.ABANDONED).findFirst().orElse(null);
        if (row == null) {
            row = QuestHandinLedgerEntry.preparedV2(player.getUUID(), binding, System.currentTimeMillis());
            if (QuestHandinLedger.record(player.server, row) != QuestHandinLedgerStore.RecordOutcome.CREATED) return;
        }
        if (row.localState() != QuestHandinLocalState.PREPARED || PlayerDataStore.handinRemovalRecorded(player, row.handinUuid())) {
            inquire(player, row, true); return;
        }
        final QuestHandinLedgerEntry prepared = row;
        if (!QuestItemHandinReconciler.reserve(player.server, row.handinUuid())) return;
        CLIENT.prepareV2(player.server, row).whenComplete((answer, failure) -> player.server.execute(() -> {
            QuestItemHandinReconciler.release(player.server, prepared.handinUuid());
            if (!connected(player)) return;
            if (failure != null || answer.retryable()) { defer(player, prepared, "prepare_uncertain"); return; }
            try {
                JsonObject root = QuestV2HandinProtocol.answer(answer.status(), answer.body(), prepared, false);
                if (answer.status() != 200) {
                    settle(player, prepared, QuestV2HandinRecovery.Action.ABANDONED); return;
                }
                if (!"prepared".equals(root.get("result").getAsString())) throw new IllegalArgumentException("prepare result");
                QuestV2HandinProtocol.equal(root, "activation_public_id", binding.activation());
                if (!QuestV2HandinProtocol.items(root, "required_items", false).equals(binding.required()))
                    throw new IllegalArgumentException("requirements changed");
                // Recheck the server-observed recipient after the asynchronous prepare.
                if (!valid(player, entity) || !binding.recipient().equals(((CitizenEntity) entity).getWorldNpcPublicId())) return;
                remove(player, prepared);
            } catch (RuntimeException malformed) { defer(player, prepared, "prepare_unreadable"); }
        }));
    }

    static Runnable afterRemovalForTesting = () -> {};
    private static boolean pauseAfterRemovalForTesting;
    public static void pauseAfterRemovalForTesting(boolean pause) { pauseAfterRemovalForTesting = pause; }

    static void remove(ServerPlayer player, QuestHandinLedgerEntry prepared) {
        QuestHandinLedgerEntry current = QuestHandinLedger.find(player.server, prepared.handinUuid()).orElseThrow();
        if (current.localState() != QuestHandinLocalState.PREPARED
                || PlayerDataStore.handinRemovalRecorded(player, current.handinUuid())) return;
        var inventory = player.getInventory();
        var carried = QuestHandinInventory.carried(inventory);
        var plan = current.v2().required();
        var counted = QuestHandinInventory.plan(carried, plan);
        if (counted instanceof QuestHandinInventory.Insufficient) {
            player.sendSystemMessage(Component.literal("You do not have all the required quest items."));
            defer(player, current, "items_missing"); return;
        }
        var takes = ((QuestHandinInventory.Planned) counted).takes();
        if (QuestHandinLedger.transition(player.server, current.handinUuid(),
                r -> r.withRemovalIntent(plan, System.currentTimeMillis())).isEmpty()) return;
        if (!QuestItemHandinService.removeDurably(player, current.handinUuid(), current.requestUuid(), inventory,
                carried, takes, plan)) {
            QuestHandinLedger.transition(player.server, current.handinUuid(), QuestHandinLedgerEntry::withPrepared);
            return;
        }
        QuestHandinLedger.transition(player.server, current.handinUuid(), r -> r.withRemovedLocally(System.currentTimeMillis()))
                .ifPresent(r -> {
                    afterRemovalForTesting.run();
                    if (!pauseAfterRemovalForTesting) sendResult(player, r);
                });
    }

    public static void recover(ServerPlayer player) {
        var loader = QuestV2Runtime.get(player.server);
        if (loader == null || !loader.gameplayEnabled(player.getUUID())) return;
        for (var row : QuestHandinLedger.store(player.server).entriesFor(player.getUUID())) {
            if (row.v2() != null && !row.localState().settled()) inquire(player, row, false);
        }
    }

    private static List<QuestHandinRemoval> proof(ServerPlayer player, QuestHandinLedgerEntry row) {
        var marker = PlayerDataStore.handinRemoval(player, row.handinUuid());
        if (marker.isEmpty() && PlayerDataStore.handinRemovalRecorded(player, row.handinUuid()))
            throw new IllegalStateException("marker_unreadable");
        if (marker.isPresent() && !marker.get().requestUuid().equals(row.requestUuid()))
            throw new IllegalStateException("marker_identity_mismatch");
        return marker.map(PlayerDataStore.HandinRemovalMarker::proof).orElse(List.of());
    }

    private static void inquire(ServerPlayer player, QuestHandinLedgerEntry row, boolean immediate) {
        if (!row.playerUuid().equals(player.getUUID())) throw new IllegalArgumentException("player binding");
        if (!immediate && due(player, row) > System.currentTimeMillis()) return;
        if (!QuestItemHandinReconciler.reserve(player.server, row.handinUuid())) return;
        defer(player, row, "reconciling");
        CLIENT.reconcileV2(player.server, row).whenComplete((answer, failure) -> player.server.execute(() -> {
            QuestItemHandinReconciler.release(player.server, row.handinUuid());
            if (!connected(player)) return;
            if (failure != null || answer.retryable()) return;
            try {
                JsonObject root = QuestV2HandinProtocol.answer(answer.status(), answer.body(), row, true);
                if (answer.status() != 200 || !root.get("result").getAsString().equals("reconciled")) return;
                var handins = root.getAsJsonArray("handins");
                if (handins.size() != 1) throw new IllegalArgumentException("reconcile count");
                var remote = handins.get(0).getAsJsonObject();
                QuestV2HandinProtocol.equal(remote, "handin_uuid", row.handinUuid());
                var outcome = QuestV2HandinRecovery.Outcome.valueOf(remote.get("outcome").getAsString().toUpperCase(Locale.ROOT));
                var local = proof(player, row);
                var remoteProof = remote.has("removed_items")
                        ? QuestV2HandinProtocol.items(remote, "removed_items", true) : List.<QuestHandinRemoval>of();
                var action = QuestV2HandinRecovery.reconcile(outcome, local, remoteProof);
                if (row.localState() == QuestHandinLocalState.STRANDED
                        && action == QuestV2HandinRecovery.Action.PREPARED) return;
                if (action == QuestV2HandinRecovery.Action.RESEND_SAVED_RESULT) {
                    // Inquiry continues, but a semantic refusal must never restart the refused write.
                    if (row.localState() == QuestHandinLocalState.STRANDED) return;
                    // Repair from the proof persisted with inventory, never from a new inventory plan.
                    QuestHandinLedger.transition(player.server, row.handinUuid(), r -> r.withRemovalIntent(local,
                            System.currentTimeMillis()).withRemovedLocally(System.currentTimeMillis()))
                            .ifPresent(r -> sendResult(player, r));
                } else settle(player, row, action);
            } catch (IllegalStateException unreadable) {
                stranded(player, row, "marker_unreadable");
            } catch (RuntimeException malformed) { defer(player, row, "reconcile_unreadable"); }
        }));
    }

    private static void sendResult(ServerPlayer player, QuestHandinLedgerEntry row) {
        try {
            if (proof(player, row).isEmpty() || !proof(player, row).equals(row.proof())) {
                stranded(player, row, "proof_mismatch"); return;
            }
        } catch (RuntimeException unreadable) { stranded(player, row, "marker_unreadable"); return; }
        if (!QuestItemHandinReconciler.reserve(player.server, row.handinUuid())) return;
        var sending = QuestHandinLedger.transition(player.server, row.handinUuid(), r -> r.withConfirming(System.currentTimeMillis()));
        if (sending.isEmpty()) { QuestItemHandinReconciler.release(player.server, row.handinUuid()); return; }
        CLIENT.resultV2(player.server, sending.get()).whenComplete((answer, failure) -> player.server.execute(() -> {
            QuestItemHandinReconciler.release(player.server, row.handinUuid());
            if (!connected(player)) return;
            if (failure != null || answer.retryable()) { defer(player, row, "result_uncertain"); return; }
            try {
                JsonObject root = QuestV2HandinProtocol.answer(answer.status(), answer.body(), row, false);
                String result = root.get("result").getAsString();
                if (result.equals("refused")) {
                    settle(player, row, QuestV2HandinRecovery.refused(root.get("reason").getAsString(), proof(player, row)));
                } else if (Set.of("consumed", "cancelled_refunded", "cancelled").contains(result)) {
                    // Result omits removed_items. Reconcile verifies the recorded evidence before settlement.
                    inquire(player, row, true);
                } else { stranded(player, row, "unexpected_result"); }
            } catch (RuntimeException malformed) { defer(player, row, "result_unreadable"); }
        }));
    }

    private static void settle(ServerPlayer player, QuestHandinLedgerEntry row, QuestV2HandinRecovery.Action action) {
        if (action == QuestV2HandinRecovery.Action.STRANDED) { stranded(player, row, "remote_evidence_unproved"); return; }
        if (action == QuestV2HandinRecovery.Action.PREPARED) {
            QuestHandinLedger.transition(player.server, row.handinUuid(), QuestHandinLedgerEntry::withPrepared); return;
        }
        try {
            var loader = QuestV2Runtime.get(player.server);
            if (loader == null) return;
            loader.gameplayAnswered(player.server, player.getUUID(), row.v2().run());
            QuestHandinLocalState state = switch (action) {
                case CONSUMED -> QuestHandinLocalState.CONSUMED;
                case REFUNDED -> QuestHandinLocalState.REFUNDED;
                case ABANDONED -> QuestHandinLocalState.ABANDONED;
                default -> throw new IllegalArgumentException("unsettled action");
            };
            // Retain the durable recovery row until a listing newer than this outcome succeeds.
            QuestRewardDeliveryReconciler.discoverPending(player).thenAccept(fetched -> {
                if (fetched && connected(player)) QuestHandinLedger.transition(player.server, row.handinUuid(),
                        r -> r.withSettled(state, System.currentTimeMillis()));
            });
        } catch (java.io.IOException failed) { defer(player, row, "followup_unavailable"); }
    }

    private static void stranded(ServerPlayer player, QuestHandinLedgerEntry row, String reason) {
        QuestHandinLedger.transition(player.server, row.handinUuid(), r -> r.withStranded(reason, System.currentTimeMillis()));
        LogUtils.getLogger().error("event=quest_v2_handin_operator_alert handin_uuid={} player_uuid={} reason={}",
                row.handinUuid(), player.getUUID(), reason);
        defer(player, row, reason);
    }
    private static long due(ServerPlayer player, QuestHandinLedgerEntry row) {
        return DUE.getOrDefault(player.server, Map.of()).getOrDefault(row.handinUuid(), 0L);
    }
    private static void defer(ServerPlayer player, QuestHandinLedgerEntry row, String reason) {
        int attempts = FAILURES.computeIfAbsent(player.server, ignored -> new HashMap<>()).merge(row.handinUuid(), 1, Integer::sum);
        DUE.computeIfAbsent(player.server, ignored -> new HashMap<>()).put(row.handinUuid(),
                System.currentTimeMillis() + QuestActionBackoff.delayMillis(attempts));
        QuestHandinLedger.note(player.server, row.handinUuid(), r -> r.withAttemptFailure(reason));
    }
    private static boolean connected(ServerPlayer player) {
        return player.server.getPlayerList().getPlayer(player.getUUID()) == player;
    }
    public static void logout(ServerPlayer player) {
        OFFERS.getOrDefault(player.server, new HashMap<>()).remove(player.getUUID());
        // Logout during shutdown must not create a ledger merely to clear absent retry state.
        Map<UUID, Long> due = DUE.get(player.server);
        if (due == null || due.isEmpty()) return;
        for (var row : QuestHandinLedger.store(player.server).entriesFor(player.getUUID())) {
            due.remove(row.handinUuid());
            FAILURES.getOrDefault(player.server, new HashMap<>()).remove(row.handinUuid());
        }
    }
}
