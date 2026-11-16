package com.seggellion.britannia_mod.client.gui;

import com.seggellion.britannia_mod.network.payload.ServerboundQuitQuestPayload;
import com.seggellion.britannia_mod.quest.ClientQuestEntry;

import java.util.List;
import java.util.function.Consumer;

/** The legacy journal's two-step Quit state and its confirmed payload route. */
public final class QuestV1QuitConfirmation {
    private int entryIndex = -1;

    public int entryIndex() { return entryIndex; }
    public boolean active() { return entryIndex >= 0; }

    public void arm(int index) { entryIndex = Math.max(-1, index); }
    public void cancel() { entryIndex = -1; }

    public void retainForSize(int size) {
        if (entryIndex >= Math.max(0, size)) cancel();
    }

    /** Sends exactly one v1 Quit payload after confirmation, then disarms. */
    public boolean confirm(List<ClientQuestEntry> quests, Consumer<ServerboundQuitQuestPayload> sender) {
        int confirmedIndex = entryIndex;
        cancel();
        if (confirmedIndex < 0 || confirmedIndex >= quests.size()) return false;
        sender.accept(new ServerboundQuitQuestPayload(quests.get(confirmedIndex).questStateId()));
        return true;
    }
}
