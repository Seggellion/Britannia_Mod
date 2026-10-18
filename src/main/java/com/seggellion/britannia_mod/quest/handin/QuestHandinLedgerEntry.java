package com.seggellion.britannia_mod.quest.handin;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * One hand-in transaction as this server holds it (protocol section 1.5).
 *
 * <p>Everything needed to finish the transaction is here, because a restart has nothing else: the
 * transaction id Rails knows it by, the concrete proof of what was taken, and the correlation id
 * the first attempt used. The confirmation body is a pure function of those three, so the retry
 * after a restart posts the bytes the first attempt posted -- which is what keeps Rails' own
 * {@code evidence_conflict} check from firing on this server's own recovery.
 *
 * <p>Transitions are copy-on-write {@code withX} methods, so an entry that has been handed out can
 * never be mutated underneath the ledger that stored it.
 */
public record QuestHandinLedgerEntry(UUID handinUuid, UUID playerUuid, String questId,
                                     String questStateId, String choice,
                                     List<QuestHandinRemoval> proof, QuestHandinLocalState localState,
                                     UUID requestUuid, int attempts, long recordedAtMillis,
                                     long removedAtMillis, long settledAtMillis, String lastError, V2Binding v2, long generation, long settledGeneration) {

    /** Protocol discriminator and server-observed binding, persisted in the existing ledger. */
    public record V2Binding(UUID run, UUID objective, UUID activation, UUID recipient,
                            List<QuestHandinRemoval> required) {
        public V2Binding {
            Objects.requireNonNull(run); Objects.requireNonNull(objective);
            Objects.requireNonNull(activation); Objects.requireNonNull(recipient);
            required = List.copyOf(required);
            if (required.isEmpty()) throw new IllegalArgumentException("empty requirement");
            QuestV2HandinRecovery.reconcile(QuestV2HandinRecovery.Outcome.PENDING, required, List.of());
        }
    }

    public QuestHandinLedgerEntry(UUID handinUuid, UUID playerUuid, String questId,
            String questStateId, String choice, List<QuestHandinRemoval> proof, QuestHandinLocalState state,
            UUID requestUuid, int attempts, long recorded, long removed, long settled, String error) {
        this(handinUuid, playerUuid, questId, questStateId, choice, proof, state, requestUuid,
                attempts, recorded, removed, settled, error, null);
    }

    public QuestHandinLedgerEntry(UUID handinUuid, UUID playerUuid, String questId,
            String questStateId, String choice, List<QuestHandinRemoval> proof, QuestHandinLocalState state,
            UUID requestUuid, int attempts, long recorded, long removed, long settled, String error, V2Binding v2) {
        this(handinUuid, playerUuid, questId, questStateId, choice, proof, state, requestUuid,
                attempts, recorded, removed, settled, error, v2, 0, 0);
    }

    private long nextGeneration() { return v2 == null ? 0 : Math.incrementExact(generation); }

    /** Only the matched v2 transition may authorize removal-proof cleanup. */
    QuestHandinLedgerEntry withMatchedSettlement(QuestHandinLocalState state, long now) {
        long next = nextGeneration();
        return new QuestHandinLedgerEntry(handinUuid, playerUuid, questId, questStateId, choice,
                proof, state, requestUuid, attempts, recordedAtMillis, removedAtMillis, now, "", v2, next, next);
    }

    public static QuestHandinLedgerEntry preparedV2(UUID player, V2Binding binding, long now) {
        return new QuestHandinLedgerEntry(UUID.randomUUID(), player, "", "", "", List.of(),
                QuestHandinLocalState.PREPARED, UUID.randomUUID(), 0, now, 0, 0, "", binding);
    }

    private static final String KEY_HANDIN_UUID = "HandinUuid";
    private static final String KEY_PLAYER_UUID = "PlayerUuid";
    private static final String KEY_QUEST_ID = "QuestId";
    private static final String KEY_QUEST_STATE_ID = "QuestStateId";
    private static final String KEY_CHOICE = "Choice";
    private static final String KEY_PROOF = "Proof";
    private static final String KEY_STATE = "LocalState";
    private static final String KEY_REQUEST_UUID = "RequestUuid";
    private static final String KEY_ATTEMPTS = "Attempts";
    private static final String KEY_RECORDED_AT = "RecordedAt";
    private static final String KEY_REMOVED_AT = "RemovedAt";
    private static final String KEY_SETTLED_AT = "SettledAt";
    private static final String KEY_LAST_ERROR = "LastError";

    /** A safe code is short and machine-readable; anything longer is a message that leaked in. */
    private static final int MAX_ERROR_LENGTH = 64;

    public QuestHandinLedgerEntry {
        Objects.requireNonNull(handinUuid, "handinUuid");
        Objects.requireNonNull(playerUuid, "playerUuid");
        Objects.requireNonNull(localState, "localState");
        Objects.requireNonNull(requestUuid, "requestUuid");
        questId = questId == null ? "" : questId;
        questStateId = questStateId == null ? "" : questStateId;
        choice = choice == null ? "" : choice;
        proof = List.copyOf(proof);
        lastError = lastError == null ? "" : lastError;
        if (lastError.length() > MAX_ERROR_LENGTH) lastError = lastError.substring(0, MAX_ERROR_LENGTH);
        attempts = Math.max(0, attempts);
        if (generation < 0 || settledGeneration < 0 || settledGeneration > generation)
            throw new IllegalArgumentException("invalid hand-in generation");
        // A state that says the items are gone with nothing to show for it is the one shape that
        // could ask Rails to pay for a removal it can never verify.
        if (v2 == null && localState.itemsRemoved() && proof.isEmpty()) {
            throw new IllegalArgumentException("a removed hand-in must carry its removal proof");
        }
    }

    /** A freshly prepared transaction: Rails has minted it, nothing has been taken. */
    public static QuestHandinLedgerEntry prepared(UUID handinUuid, UUID playerUuid, String questId,
                                                  String questStateId, String choice, UUID requestUuid,
                                                  long nowMillis) {
        return new QuestHandinLedgerEntry(handinUuid, playerUuid, questId, questStateId, choice,
                List.of(), QuestHandinLocalState.PREPARED, requestUuid, 0, nowMillis, 0L, 0L, "");
    }

    /**
     * The requirements resolved and the pack covers them; this is what will be taken.
     *
     * <p>The proof is attached <b>here</b>, before the mutation, and is never recomputed
     * afterwards. That is what makes a resolver hand-in refundable: the crop this server decided on
     * is durable before the crop could be taken.
     */
    public QuestHandinLedgerEntry withRemovalIntent(List<QuestHandinRemoval> plan, long nowMillis) {
        return new QuestHandinLedgerEntry(handinUuid, playerUuid, questId, questStateId, choice,
                plan, QuestHandinLocalState.REMOVAL_INTENT, requestUuid, attempts, recordedAtMillis,
                0L, 0L, "", v2, nextGeneration(), 0);
    }

    /** The player's own file now records the removal. */
    public QuestHandinLedgerEntry withRemovedLocally(long nowMillis) {
        return new QuestHandinLedgerEntry(handinUuid, playerUuid, questId, questStateId, choice,
                proof, QuestHandinLocalState.REMOVED_LOCAL, requestUuid, attempts, recordedAtMillis,
                nowMillis, 0L, "", v2, nextGeneration(), 0);
    }

    public QuestHandinLedgerEntry withConfirming(long nowMillis) {
        return new QuestHandinLedgerEntry(handinUuid, playerUuid, questId, questStateId, choice,
                proof, QuestHandinLocalState.CONFIRMING, requestUuid, attempts + 1, recordedAtMillis,
                removedAtMillis, 0L, lastError, v2, nextGeneration(), 0);
    }

    /** A settled ending. {@code state} must be one the caller has an authoritative answer for. */
    public QuestHandinLedgerEntry withSettled(QuestHandinLocalState state, long nowMillis) {
        return new QuestHandinLedgerEntry(handinUuid, playerUuid, questId, questStateId, choice,
                proof, state, requestUuid, attempts, recordedAtMillis, removedAtMillis, nowMillis, "", v2, nextGeneration(), 0);
    }

    /**
     * Items gone, and Rails proves neither ending. Kept forever with the reason attached.
     */
    public QuestHandinLedgerEntry withStranded(String reason, long nowMillis) {
        return new QuestHandinLedgerEntry(handinUuid, playerUuid, questId, questStateId, choice,
                proof, QuestHandinLocalState.STRANDED, requestUuid, attempts, recordedAtMillis,
                removedAtMillis, nowMillis, reason, v2, nextGeneration(), 0);
    }

    /** Bookkeeping after a failed attempt. Never changes the state, so it never changes what is owed. */
    public QuestHandinLedgerEntry withAttemptFailure(String safeCode) {
        return new QuestHandinLedgerEntry(handinUuid, playerUuid, questId, questStateId, choice,
                proof, localState, requestUuid, attempts, recordedAtMillis, removedAtMillis,
                settledAtMillis, safeCode, v2, generation, settledGeneration);
    }

    /** Back to a state that owes nothing, for a transaction abandoned before any mutation. */
    public QuestHandinLedgerEntry withPrepared() {
        return new QuestHandinLedgerEntry(handinUuid, playerUuid, questId, questStateId, choice,
                List.of(), QuestHandinLocalState.PREPARED, requestUuid, attempts, recordedAtMillis,
                0L, 0L, lastError, v2, nextGeneration(), 0);
    }

    public boolean open() {
        return !localState.settled();
    }

    public CompoundTag toNbt() {
        CompoundTag tag = new CompoundTag();
        tag.putString(KEY_HANDIN_UUID, handinUuid.toString());
        tag.putString(KEY_PLAYER_UUID, playerUuid.toString());
        tag.putString(KEY_QUEST_ID, questId);
        tag.putString(KEY_QUEST_STATE_ID, questStateId);
        tag.putString(KEY_CHOICE, choice);
        tag.put(KEY_PROOF, QuestHandinRemovalNbt.toList(proof));
        // By name, never by ordinal: a state inserted later must not re-read an existing ledger.
        tag.putString(KEY_STATE, localState.name());
        tag.putString(KEY_REQUEST_UUID, requestUuid.toString());
        tag.putInt(KEY_ATTEMPTS, attempts);
        tag.putLong(KEY_RECORDED_AT, recordedAtMillis);
        tag.putLong(KEY_REMOVED_AT, removedAtMillis);
        tag.putLong(KEY_SETTLED_AT, settledAtMillis);
        if (!lastError.isEmpty()) tag.putString(KEY_LAST_ERROR, lastError);
        if (v2 != null) {
            tag.putInt("ContractVersion", 2);
            tag.putLong("Generation", generation);
            tag.putLong("SettledGeneration", settledGeneration);
            tag.putUUID("Run", v2.run()); tag.putUUID("Objective", v2.objective());
            tag.putUUID("Activation", v2.activation()); tag.putUUID("Recipient", v2.recipient());
            tag.put("Required", QuestHandinRemovalNbt.toList(v2.required()));
        }
        return tag;
    }

    /**
     * @throws IllegalArgumentException when the tag is not one this build wrote; the store
     *         quarantines it verbatim rather than dropping it, so a row it cannot read is still a
     *         row an operator can see
     */
    public static QuestHandinLedgerEntry fromNbt(CompoundTag tag) {
        UUID handinUuid = uuid(tag, KEY_HANDIN_UUID);
        UUID playerUuid = uuid(tag, KEY_PLAYER_UUID);
        UUID requestUuid = uuid(tag, KEY_REQUEST_UUID);
        if (!tag.contains(KEY_STATE, Tag.TAG_STRING)) {
            throw new IllegalArgumentException("missing LocalState");
        }
        QuestHandinLocalState state;
        try {
            state = QuestHandinLocalState.valueOf(tag.getString(KEY_STATE));
        } catch (IllegalArgumentException unknown) {
            throw new IllegalArgumentException("unknown LocalState " + tag.getString(KEY_STATE));
        }
        List<QuestHandinRemoval> proof = tag.contains(KEY_PROOF, Tag.TAG_LIST)
                ? QuestHandinRemovalNbt.fromList(tag.getList(KEY_PROOF, Tag.TAG_COMPOUND))
                : List.of();
        V2Binding v2 = null;
        if (tag.contains("ContractVersion")) {
            if (tag.getInt("ContractVersion") != 2) throw new IllegalArgumentException("hand-in protocol");
            v2 = new V2Binding(tag.getUUID("Run"), tag.getUUID("Objective"), tag.getUUID("Activation"),
                    tag.getUUID("Recipient"), QuestHandinRemovalNbt.fromList(tag.getList("Required", Tag.TAG_COMPOUND)));
        }
        return new QuestHandinLedgerEntry(handinUuid, playerUuid, tag.getString(KEY_QUEST_ID),
                tag.getString(KEY_QUEST_STATE_ID), tag.getString(KEY_CHOICE), proof, state,
                requestUuid, tag.getInt(KEY_ATTEMPTS), tag.getLong(KEY_RECORDED_AT),
                tag.getLong(KEY_REMOVED_AT), tag.getLong(KEY_SETTLED_AT),
                tag.getString(KEY_LAST_ERROR), v2, v2 == null ? 0 : tag.getLong("Generation"),
                v2 == null ? 0 : tag.getLong("SettledGeneration"));
    }

    private static UUID uuid(CompoundTag tag, String key) {
        if (!tag.contains(key, Tag.TAG_STRING)) throw new IllegalArgumentException("missing " + key);
        UUID parsed = QuestItemHandinProtocol.parseCanonicalUuid(tag.getString(key));
        if (parsed == null) throw new IllegalArgumentException(key + " is not a canonical UUID");
        return parsed;
    }

    /** The confirmation this entry owes, built from the stored evidence and nothing else. */
    public QuestItemHandinProtocol.ConfirmationRequest confirmation() {
        return new QuestItemHandinProtocol.ConfirmationRequest(handinUuid, playerUuid, true, proof,
                List.of(), requestUuid);
    }
}
