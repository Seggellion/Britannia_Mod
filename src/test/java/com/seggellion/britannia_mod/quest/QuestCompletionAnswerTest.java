package com.seggellion.britannia_mod.quest;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class QuestCompletionAnswerTest {

    @Test
    void onlyTheTwoFrozenContractSignalsCompleteTheAnsweredQuest() {
        assertTrue(completed("{\"completed\":true}", "answered"));
        assertTrue(completed(answer("answered", "completed", "ending"), "answered"));

        assertFalse(completed(answer("different", "completed", "ending"), "answered"),
                "another accepted state must not complete the answered quest");
        assertFalse(completed(answer("answered", "Completed", "ending"), "answered"),
                "the frozen status comparison is exact");
        assertFalse(completed(answer("answered", "accepted", "ending"), "answered"),
                "an ending node is not itself a completion signal");
        assertFalse(completed("{\"completed\":false}", "answered"));
    }

    private static boolean completed(String json, String answeredQuestStateId) {
        JsonObject root = JsonParser.parseString(json).getAsJsonObject();
        return QuestEntryParser.isCompletedQuestAnswer(root, answeredQuestStateId);
    }

    private static String answer(String acceptedStateId, String status, String nodeType) {
        return """
                {
                  "success": true,
                  "quest_state_id": "answered",
                  "node": {"type": "%s"},
                  "accepted_quest": {
                    "quest_state_id": "%s",
                    "status": "%s"
                  }
                }
                """.formatted(nodeType, acceptedStateId, status);
    }
}
