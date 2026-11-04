package com.seggellion.britannia_mod.quest.authority;

import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class QuestAuthorityCapabilitiesTest {
    @Test
    void dialogueDeclaresSchemaAndCommandWithoutAManifest() {
        var dialogue = QuestAuthorityCapabilities.dialogue();
        var evidence = QuestAuthorityCapabilities.capabilities();
        assertEquals(QuestAuthorityCapabilities.DIALOGUE_SCHEMA,
                dialogue.get("schema").getAsString());
        assertEquals(java.util.List.of(1), dialogue.getAsJsonArray("protocol_versions").asList().stream()
                .map(value -> value.getAsInt()).toList());
        assertEquals(true, evidence.getAsJsonArray("tokens").asList().stream()
                .anyMatch(value -> value.getAsString().equals(QuestAuthorityCapabilities.DIALOGUE_COMMAND)));
        assertFalse(evidence.has("dialogue_manifest"));
        assertFalse(QuestAuthorityJson.canonicalString(evidence).contains("observation"));
    }

    @Test
    void supportedCapabilityMatrixHasOneEvidencedRowPerAuthorityKind() {
        var rows = QuestAuthorityCapabilities.supportedMatrix();
        assertEquals(Set.of("entity", "recipe", "location", "dialogue"),
                rows.stream().map(QuestAuthorityCapabilities.Row::kind).collect(java.util.stream.Collectors.toSet()));
        assertEquals(4, rows.stream().map(QuestAuthorityCapabilities.Row::token).distinct().count());
        rows.forEach(row -> {
            assertFalse(row.unitTest().isBlank());
            assertFalse(row.gameTest().isBlank());
        });
    }

    @Test
    void capabilityEvidencePreservesEveryEstablishedQuestV2Token() {
        Set<String> emitted = QuestAuthorityCapabilities.capabilities().getAsJsonArray("tokens").asList().stream()
                .map(value -> value.getAsString()).collect(java.util.stream.Collectors.toSet());
        assertTrue(emitted.containsAll(QuestAuthorityCapabilities.QUEST_V2_TOKENS));
        assertEquals(23, QuestAuthorityCapabilities.QUEST_V2_TOKENS.size());
        assertTrue(emitted.containsAll(QuestAuthorityCapabilities.supportedMatrix().stream()
                .map(QuestAuthorityCapabilities.Row::token).toList()));
        assertEquals(27, emitted.size());
    }
}
