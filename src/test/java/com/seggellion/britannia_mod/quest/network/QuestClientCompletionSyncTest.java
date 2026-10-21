package com.seggellion.britannia_mod.quest.network;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.seggellion.britannia_mod.quest.ClientQuestEntry;
import com.seggellion.britannia_mod.quest.ClientQuestTable;
import com.seggellion.britannia_mod.quest.QuestEntryParser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class QuestClientCompletionSyncTest {
    private static final long QUEST_ID = 138L;
    private static final String STATE_ID = "legacy-state-138";

    @BeforeEach
    @AfterEach
    void emptyTheJournal() {
        ClientQuestTable.clear();
    }

    @Test
    void frozenBranchingRefusalRemovesTheCompletedRowWithoutReinsertingIt() {
        ClientQuestTable.replaceFromBootstrap(List.of(new ClientQuestEntry(
                STATE_ID, Long.toString(QUEST_ID), "legacy_quest_138", "Staging Validator",
                "Frozen v1 completion", "", "", "accepted")));

        JsonObject answer = branchingRefusalAnswer();
        QuestModels.QuestResponse response =
                new Gson().fromJson(answer, QuestModels.QuestResponse.class);
        List<ClientQuestEntry> acceptedQuests =
                QuestEntryParser.parseRailsAcceptSuccess(answer, "Staging Validator");

        assertTrue(response.success, "the frozen answer no longer reports success");
        assertEquals(1, acceptedQuests.size(),
                "the completed accepted_quest must be valid so this test catches a re-add");
        assertEquals("completed", acceptedQuests.get(0).status());

        syncQuestJournalFromResponse(response, answer, acceptedQuests);

        assertNull(ClientQuestTable.findByQuestId(Long.toString(QUEST_ID)),
                "QuestClient left the completed quest visible to QuestJournalScreen");
        assertTrue(ClientQuestTable.snapshot().isEmpty(),
                "QuestClient reinserted the completed accepted_quest after removing it");
    }

    /** Frozen v1 branching_refusal shape: completion is only on accepted_quest.status. */
    private static JsonObject branchingRefusalAnswer() {
        return JsonParser.parseString("""
                {
                  "success": true,
                  "quest_id": 138,
                  "quest_state_id": "legacy-state-138",
                  "node": {
                    "id": 9138,
                    "type": "ending",
                    "title": "A Refusal Remembered",
                    "text": "Ended."
                  },
                  "accepted_quest": {
                    "quest_state_id": "legacy-state-138",
                    "quest_id": "138",
                    "quest_key": "legacy_quest_138",
                    "quest_giver_name": "Staging Validator",
                    "name": "A Refusal Remembered",
                    "status": "completed",
                    "objective": "Next:"
                  }
                }
                """).getAsJsonObject();
    }

    /** Drives the production journal synchronization without constructing a Minecraft client. */
    private static void syncQuestJournalFromResponse(QuestModels.QuestResponse response,
                                                     JsonObject answer,
                                                     List<ClientQuestEntry> acceptedQuests) {
        try {
            var method = QuestClient.class.getDeclaredMethod("syncQuestJournalFromResponse",
                    QuestModels.QuestResponse.class, JsonObject.class, List.class);
            method.setAccessible(true);
            method.invoke(null, response, answer, acceptedQuests);
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("cannot drive QuestClient journal synchronization", failure);
        }
    }
}
