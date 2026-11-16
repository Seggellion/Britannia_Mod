package com.seggellion.britannia_mod.client.gui;

import java.util.List;
import java.util.UUID;

/** Two-step state for the irreversible v2 journal action. */
public final class QuestV2AbandonConfirmation {
    private QuestV2JournalPresentation.Abandon armed;

    public void arm(QuestV2JournalPresentation.Abandon action) { armed = action; }
    public boolean active() { return armed != null; }
    public QuestV2JournalPresentation.Abandon armed() { return armed; }
    public void cancel() { armed = null; }

    /** Refuses a confirmation when a refreshed journal no longer has the same run revision. */
    public UUID confirm(List<QuestV2JournalPresentation.Abandon> current) {
        QuestV2JournalPresentation.Abandon action = retainIfCurrent(current) ? armed : null;
        armed = null;
        return action == null ? null : action.runPublicId();
    }

    public boolean retainIfCurrent(List<QuestV2JournalPresentation.Abandon> current) {
        if (armed == null) return false;
        boolean present = current.stream().anyMatch(action -> action.runPublicId().equals(armed.runPublicId())
                && action.revision() == armed.revision());
        if (!present) armed = null;
        return present;
    }
}
