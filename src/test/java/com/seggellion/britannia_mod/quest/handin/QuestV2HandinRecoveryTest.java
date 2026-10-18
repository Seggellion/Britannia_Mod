package com.seggellion.britannia_mod.quest.handin;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static com.seggellion.britannia_mod.quest.handin.QuestV2HandinRecovery.Action.ABANDONED;
import static com.seggellion.britannia_mod.quest.handin.QuestV2HandinRecovery.Action.PREPARED;
import static com.seggellion.britannia_mod.quest.handin.QuestV2HandinRecovery.Action.REFUNDED;
import static com.seggellion.britannia_mod.quest.handin.QuestV2HandinRecovery.Action.RESEND_SAVED_RESULT;
import static com.seggellion.britannia_mod.quest.handin.QuestV2HandinRecovery.Action.STRANDED;
import static com.seggellion.britannia_mod.quest.handin.QuestV2HandinRecovery.Outcome.*;
import static org.junit.jupiter.api.Assertions.*;

class QuestV2HandinRecoveryTest {
    private static final List<QuestHandinRemoval> PROOF = List.of(
            QuestHandinRemoval.literal(0, "minecraft:wheat", 3));

    @Test
    void everyReconcileOutcomeUsesTheMarkerColumnRatherThanTheLedgerState() {
        Map<QuestV2HandinRecovery.Outcome, QuestV2HandinRecovery.Action> withMarker = Map.of(
                CONSUMED, QuestV2HandinRecovery.Action.CONSUMED,
                CANCELLED_REFUNDED, REFUNDED, CANCELLED, RESEND_SAVED_RESULT,
                PENDING, RESEND_SAVED_RESULT, UNKNOWN, STRANDED);
        Map<QuestV2HandinRecovery.Outcome, QuestV2HandinRecovery.Action> withoutMarker = Map.of(
                CONSUMED, QuestV2HandinRecovery.Action.CONSUMED,
                CANCELLED_REFUNDED, REFUNDED, CANCELLED, ABANDONED,
                PENDING, PREPARED, UNKNOWN, ABANDONED);
        for (var outcome : QuestV2HandinRecovery.Outcome.values()) {
            List<QuestHandinRemoval> remote = outcome == CONSUMED || outcome == CANCELLED_REFUNDED
                    ? PROOF : List.of();
            assertEquals(withMarker.get(outcome), QuestV2HandinRecovery.reconcile(outcome, PROOF, remote));
            assertEquals(withoutMarker.get(outcome), QuestV2HandinRecovery.reconcile(outcome, List.of(), remote));
        }
    }

    @Test
    void recordedConsumptionAndRefundMustMatchWhatActuallyLeftThePack() {
        for (var outcome : List.of(CONSUMED, CANCELLED_REFUNDED)) {
            for (var conflicting : List.of(
                    List.of(QuestHandinRemoval.literal(0, "minecraft:wheat", 2)),
                    List.of(QuestHandinRemoval.literal(0, "minecraft:carrot", 3)),
                    List.of(QuestHandinRemoval.literal(0, "minecraft:wheat", 3),
                            QuestHandinRemoval.literal(1, "minecraft:carrot", 1)))) {
                assertEquals(STRANDED, QuestV2HandinRecovery.reconcile(outcome, PROOF, conflicting));
            }
            assertEquals(STRANDED, QuestV2HandinRecovery.reconcile(outcome, PROOF, List.of()));
            assertThrows(IllegalArgumentException.class,
                    () -> QuestV2HandinRecovery.reconcile(outcome, List.of(), List.of()));
        }
    }

    @Test
    void refusedRemovalNeverInventsARefundOrAnAbandonment() {
        for (String reason : List.of("conflict", "evidence_rejected", "not_found")) {
            assertEquals(STRANDED, QuestV2HandinRecovery.refused(reason, PROOF));
        }
        assertEquals(ABANDONED, QuestV2HandinRecovery.refused("not_found", List.of()));
        assertThrows(IllegalArgumentException.class, () -> QuestV2HandinRecovery.refused("timeout", PROOF));
    }

    @Test
    void corruptOrRowanEvidenceCannotMasqueradeAsAnAbsentMarker() {
        for (var invalid : List.of(
                List.of(QuestHandinRemoval.literal(1, "minecraft:wheat", 3)),
                List.of(PROOF.getFirst(), PROOF.getFirst()),
                List.of(QuestHandinRemoval.resolved(0, "minecraft:wheat", 3, "crop", "wheat")))) {
            assertThrows(IllegalArgumentException.class,
                    () -> QuestV2HandinRecovery.reconcile(UNKNOWN, invalid, List.of()));
        }
    }

    @Test
    void evidenceComparisonUsesRequirementOrderWithoutChangingSavedEvidence() {
        var first = PROOF.getFirst();
        var second = QuestHandinRemoval.literal(1, "minecraft:carrot", 1);
        var saved = new ArrayList<>(List.of(second, first));
        assertEquals(QuestV2HandinRecovery.Action.CONSUMED,
                QuestV2HandinRecovery.reconcile(CONSUMED, saved, List.of(first, second)));
        assertEquals(List.of(second, first), saved);
    }

    @Test
    void releasedReconcileFixturesCoverAllFiveOutcomes() throws Exception {
        try (InputStream stream = getClass().getResourceAsStream(
                "/quest_platform_contract/v2-r2/handin_envelopes.json")) {
            assertNotNull(stream);
            JsonObject cases = JsonParser.parseString(new String(stream.readAllBytes(), StandardCharsets.UTF_8))
                    .getAsJsonObject().getAsJsonObject("cases");
            var observed = new java.util.HashSet<QuestV2HandinRecovery.Outcome>();
            for (var fixture : cases.entrySet()) {
                JsonObject response = fixture.getValue().getAsJsonObject().getAsJsonObject("response");
                if (!response.has("handins")) continue;
                for (var value : response.getAsJsonArray("handins")) {
                    JsonObject row = value.getAsJsonObject();
                    var outcome = QuestV2HandinRecovery.Outcome.valueOf(
                            row.get("outcome").getAsString().toUpperCase(Locale.ROOT));
                    observed.add(outcome);
                    List<QuestHandinRemoval> remote = new ArrayList<>();
                    if (row.has("removed_items")) {
                        for (var item : row.getAsJsonArray("removed_items")) {
                            JsonObject entry = item.getAsJsonObject();
                            remote.add(QuestHandinRemoval.literal(entry.get("requirement_index").getAsInt(),
                                    entry.get("id").getAsString(), entry.get("count").getAsInt()));
                        }
                    }
                    var decision = QuestV2HandinRecovery.reconcile(outcome, remote, remote);
                    assertEquals(switch (outcome) {
                        case CONSUMED -> QuestV2HandinRecovery.Action.CONSUMED;
                        case CANCELLED_REFUNDED -> REFUNDED;
                        case CANCELLED, UNKNOWN -> ABANDONED;
                        case PENDING -> PREPARED;
                    }, decision);
                }
            }
            assertEquals(java.util.Set.of(QuestV2HandinRecovery.Outcome.values()), observed);
        }
    }
}
