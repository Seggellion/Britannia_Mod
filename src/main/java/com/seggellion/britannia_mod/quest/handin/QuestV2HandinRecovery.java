package com.seggellion.britannia_mod.quest.handin;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * D-0116's recovery table. This policy is specific to run-owned hand-ins; Rowan's policy is
 * deliberately separate. The caller supplies HANDIN_REMOVALS evidence, not a ledger state's
 * assertion that removal happened. No decision authorizes an inventory mutation or a refund.
 */
public final class QuestV2HandinRecovery {
    private QuestV2HandinRecovery() {}

    public enum Outcome { CONSUMED, CANCELLED_REFUNDED, CANCELLED, PENDING, UNKNOWN }

    public enum Action {
        CONSUMED, REFUNDED, ABANDONED, PREPARED,
        /** Send the already saved result; never plan or remove items again. */
        RESEND_SAVED_RESULT,
        /** Keep the row and proof, alert an operator, and continue reconciliation. */
        STRANDED
    }

    /**
     * An empty local proof means that no removal marker exists. A malformed/unreadable marker
     * must not be passed as an empty proof: the caller must retain it for operator repair.
     * A terminal Rails answer must include its removed_items, even when no local marker exists.
     */
    public static Action reconcile(Outcome outcome, List<QuestHandinRemoval> localProof,
                                   List<QuestHandinRemoval> railsProof) {
        Objects.requireNonNull(outcome, "outcome");
        List<QuestHandinRemoval> local = evidence(localProof);
        List<QuestHandinRemoval> remote = evidence(railsProof);
        boolean removed = !local.isEmpty();
        return switch (outcome) {
            case CONSUMED, CANCELLED_REFUNDED -> {
                if (remote.isEmpty()) throw new IllegalArgumentException("terminal answer lacks removed_items");
                if (removed && !local.equals(remote)) yield Action.STRANDED;
                yield outcome == Outcome.CONSUMED ? Action.CONSUMED : Action.REFUNDED;
            }
            case CANCELLED -> removed ? Action.RESEND_SAVED_RESULT : Action.ABANDONED;
            case PENDING -> removed ? Action.RESEND_SAVED_RESULT : Action.PREPARED;
            case UNKNOWN -> removed ? Action.STRANDED : Action.ABANDONED;
        };
    }

    /** D-0116 result refusals; transport failures belong to reconciliation, not this method. */
    public static Action refused(String reason, List<QuestHandinRemoval> localProof) {
        boolean removed = !evidence(localProof).isEmpty();
        return switch (Objects.requireNonNull(reason, "reason")) {
            case "not_found" -> removed ? Action.STRANDED : Action.ABANDONED;
            case "conflict", "evidence_rejected" -> {
                if (!removed) throw new IllegalArgumentException("result was sent without a local removal");
                yield Action.STRANDED;
            }
            default -> throw new IllegalArgumentException("not a hand-in result refusal");
        };
    }

    private static List<QuestHandinRemoval> evidence(List<QuestHandinRemoval> proof) {
        Objects.requireNonNull(proof, "proof");
        if (proof.size() > QuestHandinRequirement.MAX_REQUIREMENTS) {
            throw new IllegalArgumentException("too many removal entries");
        }
        List<QuestHandinRemoval> ordered = proof.stream()
                .sorted(Comparator.comparingInt(QuestHandinRemoval::requirementIndex)).toList();
        for (int index = 0; index < ordered.size(); index++) {
            QuestHandinRemoval entry = ordered.get(index);
            if (entry.answersResolver() || entry.requirementIndex() != index) {
                throw new IllegalArgumentException("v2 removal must name each literal requirement exactly once");
            }
        }
        return ordered;
    }
}
