package com.seggellion.britannia_mod.quest;

import com.google.gson.JsonObject;
import com.mojang.logging.LogUtils;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Client-side accepted quest mirror, refreshed from server sync payloads. */
public final class ClientQuestTable {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Map<String, ClientQuestEntry> QUESTS = new LinkedHashMap<>();

    private ClientQuestTable() {}

    public static synchronized void replaceFromBootstrap(Collection<ClientQuestEntry> quests) {
        QUESTS.clear();
        if (quests == null) return;

        for (ClientQuestEntry quest : quests) {
            addInternal(quest, "bootstrap/full sync");
        }
    }

    public static synchronized void addFromRailsAcceptSuccess(ClientQuestEntry quest) {
        addInternal(quest, "Rails accept success");
    }

    /**
     * Refreshes the entries a trigger result carried, after an objective advanced a quest.
     *
     * <p>Rowan farming questline M8. This table was written only by the login/quit sync and by
     * talking to a quest giver, so between two conversations nothing in it moved: the quiet
     * objective notice printed the same sentence after hoeing, after fertilizing, after planting
     * and after watering, and the journal's next action, ordered progress and claim badge were
     * frozen at whatever the last sync had said. A trigger result carries the advanced journal
     * entry, which is authoritative for exactly the fields a sync would have brought, so it is
     * applied the same way -- keyed by quest state id, so a refreshed entry replaces its old self
     * rather than joining it.
     */
    public static synchronized void updateFromTriggerResult(Collection<ClientQuestEntry> quests) {
        if (quests == null) return;
        for (ClientQuestEntry quest : quests) {
            addInternal(quest, "quest trigger result");
        }
    }

    /** Applies the full authoritative trigger answer, including its frozen v1 completion signal. */
    public static synchronized void updateFromTriggerResult(JsonObject response, long answeredQuestId) {
        updateFromTriggerResult(response, answeredQuestId, QuestEntryParser.parseAcceptedQuests(response));
    }

    public static synchronized void updateFromTriggerResult(JsonObject response, long answeredQuestId,
                                                             Collection<ClientQuestEntry> acceptedQuests) {
        ClientQuestEntry active = findByQuestId(Long.toString(answeredQuestId));
        String answeredQuestStateId = active == null
                ? QuestEntryParser.answeredQuestStateId(response) : active.questStateId();
        if (QuestEntryParser.isCompletedQuestAnswer(response, answeredQuestStateId)) {
            removeAfterRailsCompletionSuccessByQuestId(Long.toString(answeredQuestId));
            return;
        }
        updateFromTriggerResult(acceptedQuests);
    }

    public static synchronized void removeAfterRailsQuitSuccess(String questStateId) {
        if (questStateId == null || questStateId.isBlank()) return;
        QUESTS.remove(questStateId.trim());
    }

    public static synchronized void removeAfterRailsCompletionSuccessByQuestId(String questId) {
        if (questId == null || questId.isBlank()) return;
        String normalizedId = questId.trim();
        QUESTS.entrySet().removeIf(entry -> normalizedId.equals(entry.getValue().questId()));
    }

    public static synchronized ClientQuestEntry findByQuestId(String questId) {
        if (questId == null || questId.isBlank()) return null;
        String normalizedId = questId.trim();
        for (ClientQuestEntry quest : QUESTS.values()) {
            if (normalizedId.equals(quest.questId())) {
                return quest;
            }
        }
        return null;
    }

    public static synchronized List<ClientQuestEntry> snapshot() {
        return List.copyOf(new ArrayList<>(QUESTS.values()));
    }

    public static synchronized void clear() {
        QUESTS.clear();
    }

    private static void addInternal(ClientQuestEntry quest, String source) {
        if (quest == null) return;
        if (!quest.hasKey()) {
            LOGGER.warn("Rejected non-authoritative quest journal entry without questStateId source={} questId={} questKey={}",
                    source, quest.questId(), quest.questKey());
            return;
        }
        QUESTS.put(quest.storageKey(), quest);
    }
}
