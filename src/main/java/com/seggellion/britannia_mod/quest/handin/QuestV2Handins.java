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

/** Server-observed deliver offers and D-0116 recovery, using the V2 ledger and HANDIN_REMOVALS. */
public final class QuestV2Handins {
    private enum Ledger { V2, LEGACY_COMPATIBILITY }

    private record Offer(UUID entity, UUID epoch, List<QuestHandinLedgerEntry.V2Binding> choices, int index, long expires) {
        QuestHandinLedgerEntry.V2Binding binding() { return choices.get(index); }
    }
    private static final Map<MinecraftServer, Map<UUID, Offer>> OFFERS = new WeakHashMap<>();
    private static final Map<MinecraftServer, Map<UUID, Long>> DUE = new WeakHashMap<>();
    private static final Map<MinecraftServer, Map<UUID, Integer>> FAILURES = new WeakHashMap<>();
    private static final QuestItemHandinClient CLIENT = new QuestItemHandinClient();
    private QuestV2Handins() {}

    /** Called only by the server's entity interaction event. A second observed interaction confirms. */
    public static boolean interact(ServerPlayer player, Entity entity) {
        if (!player.server.isSameThread()) throw new IllegalStateException("server thread required");
        if (QuestV2Runtime.executor(player, QuestV2Runtime.GameplayEvent.HAND_IN)
                != QuestV2Runtime.Executor.V2) return false;
        QuestV2Loader loader = QuestV2Runtime.get(player.server);
        if (loader == null || !loader.gameplayEnabled(player.getUUID()) || !valid(player, entity)) return false;
        UUID recipient = ((CitizenEntity) entity).getWorldNpcPublicId();
        if (recipient == null) return false;
        var choices = eligible(loader, player.getUUID(), recipient);
        Map<UUID, Offer> offers = OFFERS.computeIfAbsent(player.server, ignored -> new HashMap<>());
        if (choices.isEmpty()) { offers.remove(player.getUUID()); return false; }
        long now = System.currentTimeMillis();
        Offer previous = offers.remove(player.getUUID());
        UUID epoch = loader.loginEpoch(player.getUUID());
        boolean current = previous != null && previous.entity().equals(entity.getUUID())
                && Objects.equals(previous.epoch(), epoch) && previous.choices().equals(choices) && previous.expires() >= now;
        if (current && (choices.size() == 1 || player.isShiftKeyDown())) {
            begin(player, entity, previous.binding());
        } else {
            int index = current ? (previous.index() + 1) % choices.size() : 0;
            offers.put(player.getUUID(), new Offer(entity.getUUID(), epoch, choices, index, now + 30_000));
            player.sendSystemMessage(Component.literal(choices.size() == 1
                    ? "Interact again to hand over the quest items."
                    : "Hand-in " + (index + 1) + " of " + choices.size() + ". Interact to select the next; sneak and interact to confirm."));
        }
        return true;
    }

    private static List<QuestHandinLedgerEntry.V2Binding> eligible(QuestV2Loader loader, UUID player, UUID recipient) {
        List<QuestHandinLedgerEntry.V2Binding> choices = new ArrayList<>();
        for (var run : loader.activeRequirements(player).stream().sorted(Comparator.comparing(r -> r.runPublicId().toString())).toList()) {
            for (var objective : run.objectives()) {
                if (!objective.objectiveType().equals("deliver") || objective.complete()
                        || objective.activationPublicId() == null || !objective.referenceType().equals("item")
                        || !objective.progressPolicy().equals("consumption")
                        || !recipient.toString().equals(objective.recipientKey())) continue;
                choices.add(new QuestHandinLedgerEntry.V2Binding(run.runPublicId(), objective.publicId(),
                        objective.activationPublicId(), recipient,
                        List.of(QuestHandinRemoval.literal(0, objective.referenceKey(), objective.quantity()))));
            }
        }
        return List.copyOf(choices);
    }

    /** A changed snapshot invalidates a viewed choice even if a later refresh restores the old set. */
    public static void requirementsChanged(MinecraftServer server, UUID player) {
        var offers = OFFERS.get(server);
        if (offers == null) return;
        var offer = offers.get(player);
        if (offer == null) return;
        var loader = QuestV2Runtime.find(server);
        if (loader == null || !Objects.equals(offer.epoch(), loader.loginEpoch(player))
                || !offer.choices().equals(eligible(loader, player, offer.binding().recipient()))) offers.remove(player);
    }

    private static boolean eligible(ServerPlayer player, Entity entity, QuestHandinLedgerEntry.V2Binding binding) {
        var loader = QuestV2Runtime.get(player.server);
        return valid(player, entity) && binding.recipient().equals(((CitizenEntity) entity).getWorldNpcPublicId())
                && loader != null && loader.gameplayEnabled(player.getUUID())
                && eligible(loader, player.getUUID(), binding.recipient()).contains(binding);
    }

    private static boolean valid(ServerPlayer player, Entity entity) {
        return entity instanceof CitizenEntity && entity.isAlive() && entity.level() == player.level()
                && player.serverLevel().getEntity(entity.getUUID()) == entity && player.distanceToSqr(entity) <= 64.0;
    }

    private static void begin(ServerPlayer player, Entity entity, QuestHandinLedgerEntry.V2Binding binding) {
        if (!eligible(player, entity, binding)) return;
        var store = QuestV2HandinLedger.store(player.server);
        QuestHandinLedgerEntry row = store.entriesFor(player.getUUID()).stream()
                .filter(r -> r.v2() != null && r.v2().activation().equals(binding.activation())
                        && r.localState() != QuestHandinLocalState.ABANDONED).findFirst().orElse(null);
        Ledger ledger = Ledger.V2;
        if (row == null && !QuestV2Feature.legacyRetired(player.server)) {
            row = QuestHandinLedger.store(player.server).entriesFor(player.getUUID()).stream()
                    .filter(r -> r.v2() != null && r.v2().activation().equals(binding.activation())
                            && r.localState() != QuestHandinLocalState.ABANDONED).findFirst().orElse(null);
            if (row != null) ledger = Ledger.LEGACY_COMPATIBILITY;
        }
        if (row == null) {
            row = QuestHandinLedgerEntry.preparedV2(player.getUUID(), binding, System.currentTimeMillis());
            if (QuestV2HandinLedger.record(player.server, row) != QuestHandinLedgerStore.RecordOutcome.CREATED) return;
        }
        final Ledger selectedLedger = ledger;
        if (row.localState() != QuestHandinLocalState.PREPARED || PlayerDataStore.handinRemovalRecorded(player, row.handinUuid())) {
            inquire(player, row, true, selectedLedger); return;
        }
        if (!QuestItemHandinReconciler.reserve(player.server, row.handinUuid())) return;
        var attempt = transition(player, row, "prepare_attempt", QuestHandinLedgerEntry::withPrepared, selectedLedger);
        if (attempt.isEmpty()) { QuestItemHandinReconciler.release(player.server, row.handinUuid()); return; }
        final QuestHandinLedgerEntry prepared = attempt.get();
        UUID epoch = epoch(player);
        CLIENT.prepareV2(player.server, prepared).whenComplete((answer, failure) -> player.server.execute(() -> {
            QuestItemHandinReconciler.release(player.server, prepared.handinUuid());
            if (!connected(player) || !Objects.equals(epoch, epoch(player))
                    || !matches(player, prepared, "prepare_answer", selectedLedger)) return;
            if (failure != null || answer.retryable()) { defer(player, prepared, "prepare_uncertain", selectedLedger); return; }
            try {
                JsonObject root = QuestV2HandinProtocol.answer(answer.status(), answer.body(), prepared, false);
                if (answer.status() != 200) {
                    settle(player, prepared, QuestV2HandinRecovery.Action.ABANDONED, selectedLedger); return;
                }
                if (!"prepared".equals(root.get("result").getAsString())) throw new IllegalArgumentException("prepare result");
                QuestV2HandinProtocol.equal(root, "activation_public_id", binding.activation());
                if (!QuestV2HandinProtocol.items(root, "required_items", false).equals(binding.required()))
                    throw new IllegalArgumentException("requirements changed");
                // Recheck the server-observed recipient after the asynchronous prepare.
                if (!eligible(player, entity, binding)) return;
                remove(player, prepared, selectedLedger);
            } catch (RuntimeException malformed) { defer(player, prepared, "prepare_unreadable", selectedLedger); }
        }));
    }

    static Runnable afterRemovalForTesting = () -> {};
    private static boolean pauseAfterRemovalForTesting;
    public static void pauseAfterRemovalForTesting(boolean pause) { pauseAfterRemovalForTesting = pause; }

    static void remove(ServerPlayer player, QuestHandinLedgerEntry prepared) {
        remove(player, prepared, Ledger.V2);
    }

    private static void remove(ServerPlayer player, QuestHandinLedgerEntry prepared, Ledger ledger) {
        if (!matches(player, prepared, "remove", ledger)) return;
        QuestHandinLedgerEntry current = find(player, prepared.handinUuid(), ledger).orElseThrow();
        if (current.localState() != QuestHandinLocalState.PREPARED
                || PlayerDataStore.handinRemovalRecorded(player, current.handinUuid())) return;
        var inventory = player.getInventory();
        var carried = QuestHandinInventory.carried(inventory);
        var plan = current.v2().required();
        var counted = QuestHandinInventory.plan(carried, plan);
        if (counted instanceof QuestHandinInventory.Insufficient) {
            player.sendSystemMessage(Component.literal("You do not have all the required quest items."));
            defer(player, current, "items_missing", ledger); return;
        }
        var takes = ((QuestHandinInventory.Planned) counted).takes();
        var intent = transition(player, current, "removal_intent",
                r -> r.withRemovalIntent(plan, System.currentTimeMillis()), ledger);
        if (intent.isEmpty()) return;
        if (!QuestItemHandinService.removeDurably(player, current.handinUuid(), current.requestUuid(), inventory,
                carried, takes, plan)) {
            transition(player, intent.get(), "removal_rollback", QuestHandinLedgerEntry::withPrepared, ledger);
            return;
        }
        transition(player, intent.get(), "removed_local", r -> r.withRemovedLocally(System.currentTimeMillis()), ledger)
                .ifPresent(r -> {
                    afterRemovalForTesting.run();
                    if (!pauseAfterRemovalForTesting) sendResult(player, r, ledger);
                });
    }

    public static void recover(ServerPlayer player) {
        var loader = QuestV2Runtime.get(player.server);
        if (loader == null || !loader.gameplayEnabled(player.getUUID())) return;
        var store = QuestV2HandinLedger.store(player.server);
        reapSettledMarkers(player, store);
        for (var row : store.entriesFor(player.getUUID())) {
            if (row.v2() != null && !row.localState().settled()) inquire(player, row, false, Ledger.V2);
        }
    }

    /** Frees bounded removal evidence only after the V2 ledger durably records a matched ending. */
    private static void reapSettledMarkers(ServerPlayer player, QuestHandinLedgerStore store) {
        boolean dropped = false;
        for (PlayerDataStore.HandinRemovalMarker marker : PlayerDataStore.handinRemovals(player)) {
            var row = store.find(marker.handinUuid()).orElse(null);
            if (row == null || row.v2() == null || row.settledGeneration() == 0
                    || row.settledGeneration() != row.generation()
                    || (row.localState() != QuestHandinLocalState.CONSUMED
                    && row.localState() != QuestHandinLocalState.REFUNDED)
                    || !row.requestUuid().equals(marker.requestUuid()) || !row.proof().equals(marker.proof())) continue;
            dropped |= PlayerDataStore.forgetHandinRemoval(player, marker.handinUuid());
        }
        if (dropped) {
            com.seggellion.britannia_mod.bank.transfer.BankTransferPlayerDurability.forceSave(player);
            LogUtils.getLogger().info("event=quest_v2_handin_markers_reaped player_uuid={}", player.getStringUUID());
        }
    }

    /** Replays rows created before V2 received its own store; mixed mode already opened that store. */
    static void recoverLegacyRow(ServerPlayer player, QuestHandinLedgerEntry row) {
        if (QuestV2Feature.legacyRetired(player.server) || row.v2() == null || row.localState().settled()) return;
        var loader = QuestV2Runtime.get(player.server);
        if (loader == null || !loader.gameplayEnabled(player.getUUID())) return;
        inquire(player, row, false, Ledger.LEGACY_COMPATIBILITY);
    }

    private static List<QuestHandinRemoval> proof(ServerPlayer player, QuestHandinLedgerEntry row) {
        var marker = PlayerDataStore.handinRemoval(player, row.handinUuid());
        if (marker.isEmpty() && PlayerDataStore.handinRemovalRecorded(player, row.handinUuid()))
            throw new IllegalStateException("marker_unreadable");
        if (marker.isPresent() && !marker.get().requestUuid().equals(row.requestUuid()))
            throw new IllegalStateException("marker_identity_mismatch");
        return marker.map(PlayerDataStore.HandinRemovalMarker::proof).orElse(List.of());
    }

    private static void inquire(ServerPlayer player, QuestHandinLedgerEntry row, boolean immediate, Ledger ledger) {
        if (!row.playerUuid().equals(player.getUUID())) throw new IllegalArgumentException("player binding");
        if (!immediate && due(player, row) > System.currentTimeMillis()) return;
        if (!QuestItemHandinReconciler.reserve(player.server, row.handinUuid())) return;
        defer(player, row, "reconciling", ledger);
        UUID epoch = epoch(player);
        CLIENT.reconcileV2(player.server, row).whenComplete((answer, failure) -> player.server.execute(() -> {
            QuestItemHandinReconciler.release(player.server, row.handinUuid());
            if (!connected(player) || !Objects.equals(epoch, epoch(player))
                    || !matches(player, row, "reconcile_answer", ledger)) return;
            if (failure != null || answer.retryable()) return;
            try {
                JsonObject root = QuestV2HandinProtocol.answer(answer.status(), answer.body(), row, true);
                if (answer.status() != 200 || !root.get("result").getAsString().equals("reconciled")) return;
                var handins = root.getAsJsonArray("handins");
                if (handins.size() != 1) throw new IllegalArgumentException("reconcile count");
                var remote = handins.get(0).getAsJsonObject();
                QuestV2HandinProtocol.equal(remote, "handin_uuid", row.handinUuid());
                var outcome = QuestV2HandinRecovery.Outcome.valueOf(remote.get("outcome").getAsString().toUpperCase(Locale.ROOT));
                List<QuestHandinRemoval> local;
                try { local = proof(player, row); }
                catch (IllegalStateException unreadable) { stranded(player, row, "marker_unreadable", ledger); return; }
                var remoteProof = remote.has("removed_items")
                        ? QuestV2HandinProtocol.items(remote, "removed_items", true) : List.<QuestHandinRemoval>of();
                var action = QuestV2HandinRecovery.reconcile(outcome, local, remoteProof);
                if (row.localState() == QuestHandinLocalState.STRANDED
                        && action == QuestV2HandinRecovery.Action.PREPARED) return;
                if (action == QuestV2HandinRecovery.Action.RESEND_SAVED_RESULT) {
                    // Inquiry continues, but a semantic refusal must never restart the refused write.
                    if (row.localState() == QuestHandinLocalState.STRANDED) return;
                    // Repair from the proof persisted with inventory, never from a new inventory plan.
                    transition(player, row, "resend_repair", r -> r.withRemovalIntent(local,
                            System.currentTimeMillis()).withRemovedLocally(System.currentTimeMillis()), ledger)
                            .ifPresent(r -> sendResult(player, r, ledger));
                } else settle(player, row, action, ledger);
            } catch (RuntimeException malformed) {
                LogUtils.getLogger().warn("event=quest_v2_handin_reconcile_rejected handin_uuid={} reason=malformed_or_mismatched", row.handinUuid());
                defer(player, row, "reconcile_unreadable", ledger);
            }
        }));
    }

    private static void sendResult(ServerPlayer player, QuestHandinLedgerEntry row, Ledger ledger) {
        if (!matches(player, row, "send_result", ledger)) return;
        try {
            if (proof(player, row).isEmpty() || !proof(player, row).equals(row.proof())) {
                stranded(player, row, "proof_mismatch", ledger); return;
            }
        } catch (RuntimeException unreadable) { stranded(player, row, "marker_unreadable", ledger); return; }
        if (!QuestItemHandinReconciler.reserve(player.server, row.handinUuid())) return;
        var sending = transition(player, row, "confirming", r -> r.withConfirming(System.currentTimeMillis()), ledger);
        if (sending.isEmpty()) { QuestItemHandinReconciler.release(player.server, row.handinUuid()); return; }
        UUID epoch = epoch(player);
        var expected = sending.get();
        CLIENT.resultV2(player.server, expected).whenComplete((answer, failure) -> player.server.execute(() -> {
            QuestItemHandinReconciler.release(player.server, row.handinUuid());
            if (!connected(player) || !Objects.equals(epoch, epoch(player))
                    || !matches(player, expected, "result_answer", ledger)) return;
            if (failure != null || answer.retryable()) { defer(player, expected, "result_uncertain", ledger); return; }
            try {
                JsonObject root = QuestV2HandinProtocol.answer(answer.status(), answer.body(), expected, false);
                String result = root.get("result").getAsString();
                if (result.equals("refused")) {
                    settle(player, expected, QuestV2HandinRecovery.refused(
                            root.get("reason").getAsString(), proof(player, expected)), ledger);
                } else if (Set.of("consumed", "cancelled_refunded", "cancelled").contains(result)) {
                    // Result omits removed_items. Reconcile verifies the recorded evidence before settlement.
                    inquire(player, expected, true, ledger);
                } else { stranded(player, expected, "unexpected_result", ledger); }
            } catch (RuntimeException malformed) { defer(player, expected, "result_unreadable", ledger); }
        }));
    }

    private static void settle(ServerPlayer player, QuestHandinLedgerEntry row,
                               QuestV2HandinRecovery.Action action) {
        settle(player, row, action, Ledger.V2);
    }

    private static void settle(ServerPlayer player, QuestHandinLedgerEntry row,
                               QuestV2HandinRecovery.Action action, Ledger ledger) {
        if (!matches(player, row, "settle_" + action, ledger)) return;
        if (action == QuestV2HandinRecovery.Action.STRANDED) {
            stranded(player, row, "remote_evidence_unproved", ledger); return;
        }
        if (action == QuestV2HandinRecovery.Action.PREPARED) {
            transition(player, row, "prepared_reset", QuestHandinLedgerEntry::withPrepared, ledger); return;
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
            if (QuestV2Feature.legacyRetired(player.server)) {
                // Retirement cannot ask the QuestV1 delivery listing to corroborate a native V2
                // hand-in. The V2 reconcile/result answer above is the authoritative settlement.
                transition(player, row, "settle_" + action,
                        current -> current.withMatchedSettlement(state, System.currentTimeMillis()), ledger);
                return;
            }
            // Retain the durable recovery row until a listing newer than this outcome succeeds.
            UUID epoch = epoch(player);
            QuestRewardDeliveryReconciler.discoverPending(player).thenAccept(fetched -> {
                var currentPlayer = player.server.getPlayerList().getPlayer(player.getUUID());
                if (fetched && currentPlayer != null && Objects.equals(epoch, epoch(currentPlayer)))
                    transition(currentPlayer, row, "settle_" + action,
                            r -> r.withMatchedSettlement(state, System.currentTimeMillis()), ledger);
            });
        } catch (java.io.IOException failed) { defer(player, row, "followup_unavailable", ledger); }
    }

    private static void stranded(ServerPlayer player, QuestHandinLedgerEntry row, String reason, Ledger ledger) {
        if (transition(player, row, "stranded_" + reason,
                r -> r.withStranded(reason, System.currentTimeMillis()), ledger).isEmpty()) return;
        LogUtils.getLogger().error("event=quest_v2_handin_operator_alert handin_uuid={} player_uuid={} reason={}",
                row.handinUuid(), player.getUUID(), reason);
        find(player, row.handinUuid(), ledger).ifPresent(current -> defer(player, current, reason, ledger));
    }
    private static UUID epoch(ServerPlayer player) {
        var loader = QuestV2Runtime.find(player.server);
        return loader == null ? null : loader.loginEpoch(player.getUUID());
    }

    private static boolean matches(ServerPlayer player, QuestHandinLedgerEntry expected,
                                   String reason, Ledger ledger) {
        var actual = find(player, expected.handinUuid(), ledger).orElse(null);
        boolean matches = actual != null && actual.localState() == expected.localState() && actual.generation() == expected.generation();
        if (!matches) LogUtils.getLogger().warn("event=quest_v2_handin_stale_transition handin_uuid={} expected_state={} expected_generation={} actual_state={} actual_generation={} reason={}",
                expected.handinUuid(), expected.localState(), expected.generation(), actual == null ? null : actual.localState(), actual == null ? null : actual.generation(), reason);
        return matches;
    }

    private static Optional<QuestHandinLedgerEntry> transition(ServerPlayer player, QuestHandinLedgerEntry expected,
            String reason, java.util.function.UnaryOperator<QuestHandinLedgerEntry> change, Ledger ledger) {
        if (!matches(player, expected, reason, ledger)) return Optional.empty();
        return transition(player.server, expected.handinUuid(), actual -> {
            var next = change.apply(actual);
            if (next.localState() == QuestHandinLocalState.ABANDONED
                    && (!actual.proof().isEmpty() || PlayerDataStore.handinRemovalRecorded(player, actual.handinUuid()))) {
                LogUtils.getLogger().warn("event=quest_v2_handin_abandonment_refused handin_uuid={} expected_state={} actual_state={} reason=removal_proof", actual.handinUuid(), expected.localState(), actual.localState());
                return actual;
            }
            return next;
        }, ledger);
    }

    private static long due(ServerPlayer player, QuestHandinLedgerEntry row) {
        return DUE.getOrDefault(player.server, Map.of()).getOrDefault(row.handinUuid(), 0L);
    }
    private static void defer(ServerPlayer player, QuestHandinLedgerEntry row, String reason, Ledger ledger) {
        if (!matches(player, row, reason, ledger)) return;
        int attempts = FAILURES.computeIfAbsent(player.server, ignored -> new HashMap<>()).merge(row.handinUuid(), 1, Integer::sum);
        DUE.computeIfAbsent(player.server, ignored -> new HashMap<>()).put(row.handinUuid(),
                System.currentTimeMillis() + QuestActionBackoff.delayMillis(attempts));
        note(player.server, row.handinUuid(), r -> r.withAttemptFailure(reason), ledger);
    }
    private static boolean connected(ServerPlayer player) {
        return player.server.getPlayerList().getPlayer(player.getUUID()) == player;
    }
    public static void logout(ServerPlayer player) {
        OFFERS.getOrDefault(player.server, new HashMap<>()).remove(player.getUUID());
        // Logout during shutdown must not create a ledger merely to clear absent retry state.
        Map<UUID, Long> due = DUE.get(player.server);
        if (due == null || due.isEmpty()) return;
        List<QuestHandinLedgerEntry> rows = new ArrayList<>(
                QuestV2HandinLedger.store(player.server).entriesFor(player.getUUID()));
        if (!QuestV2Feature.legacyRetired(player.server)) {
            QuestHandinLedger.store(player.server).entriesFor(player.getUUID()).stream()
                    .filter(row -> row.v2() != null).forEach(rows::add);
        }
        for (var row : rows) {
            due.remove(row.handinUuid());
            FAILURES.getOrDefault(player.server, new HashMap<>()).remove(row.handinUuid());
        }
    }

    private static Optional<QuestHandinLedgerEntry> find(ServerPlayer player, UUID handinUuid, Ledger ledger) {
        return ledger == Ledger.V2
                ? QuestV2HandinLedger.find(player.server, handinUuid)
                : QuestHandinLedger.find(player.server, handinUuid);
    }

    private static Optional<QuestHandinLedgerEntry> transition(MinecraftServer server, UUID handinUuid,
            java.util.function.UnaryOperator<QuestHandinLedgerEntry> change, Ledger ledger) {
        return ledger == Ledger.V2
                ? QuestV2HandinLedger.transition(server, handinUuid, change)
                : QuestHandinLedger.transition(server, handinUuid, change);
    }

    private static Optional<QuestHandinLedgerEntry> note(MinecraftServer server, UUID handinUuid,
            java.util.function.UnaryOperator<QuestHandinLedgerEntry> change, Ledger ledger) {
        return ledger == Ledger.V2
                ? QuestV2HandinLedger.note(server, handinUuid, change)
                : QuestHandinLedger.note(server, handinUuid, change);
    }
}
