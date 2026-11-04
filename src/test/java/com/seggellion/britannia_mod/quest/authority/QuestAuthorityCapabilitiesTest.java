package com.seggellion.britannia_mod.quest.authority;

import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class QuestAuthorityCapabilitiesTest {
    @Test
    void dialogueDeclaresSchemaAndCommandWithoutAManifest() {
        var evidence = QuestAuthorityCapabilities.evidence();
        assertEquals(QuestAuthorityCapabilities.DIALOGUE_SCHEMA,
                evidence.getAsJsonObject("dialogue").get("schema").getAsString());
        assertEquals(QuestAuthorityCapabilities.DIALOGUE_COMMAND,
                evidence.getAsJsonObject("dialogue").get("command").getAsString());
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
}
