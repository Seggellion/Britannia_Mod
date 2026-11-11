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
    void authorityTokensAreTheFourClosedAttestedKinds() {
        assertEquals(Set.of(QuestAuthorityCapabilities.ENTITY, QuestAuthorityCapabilities.RECIPE,
                        QuestAuthorityCapabilities.LOCATION, QuestAuthorityCapabilities.DIALOGUE),
                Set.copyOf(QuestAuthorityCapabilities.AUTHORITY_TOKENS));
    }

    @Test
    void unpublishedManifestRemovesOnlyTheSessionLocationCapability() {
        Set<String> emitted = QuestAuthorityCapabilities.capabilities(false).getAsJsonArray("tokens").asList().stream()
                .map(value -> value.getAsString()).collect(java.util.stream.Collectors.toSet());
        assertFalse(emitted.contains(QuestAuthorityCapabilities.LOCATION));
        assertTrue(emitted.contains(QuestAuthorityCapabilities.ENTITY));
        assertTrue(emitted.contains(QuestAuthorityCapabilities.RECIPE));
        assertTrue(emitted.contains(QuestAuthorityCapabilities.DIALOGUE));
        assertTrue(emitted.containsAll(QuestAuthorityCapabilities.QUEST_V2_TOKENS));
        assertEquals(27, emitted.size());
    }

    @Test
    void capabilityEvidencePreservesEveryEstablishedQuestV2Token() {
        Set<String> emitted = QuestAuthorityCapabilities.capabilities().getAsJsonArray("tokens").asList().stream()
                .map(value -> value.getAsString()).collect(java.util.stream.Collectors.toSet());
        assertTrue(emitted.containsAll(QuestAuthorityCapabilities.QUEST_V2_TOKENS));
        assertEquals(24, QuestAuthorityCapabilities.QUEST_V2_TOKENS.size());
        assertTrue(emitted.containsAll(QuestAuthorityCapabilities.AUTHORITY_TOKENS));
        assertEquals(28, emitted.size());
    }

    @Test
    void prerequisiteSuccessIsDeclaredByTheSupportingServerBuild() {
        Set<String> emitted = QuestAuthorityCapabilities.capabilities().getAsJsonArray("tokens").asList().stream()
                .map(value -> value.getAsString()).collect(java.util.stream.Collectors.toSet());
        assertTrue(emitted.contains(QuestAuthorityCapabilities.PREREQUISITE_SUCCESS));
        assertTrue(QuestAuthorityCapabilities.QUEST_V2_TOKENS
                .contains(QuestAuthorityCapabilities.PREREQUISITE_SUCCESS));
        assertFalse(QuestAuthorityCapabilities.dialogue().toString()
                .contains(QuestAuthorityCapabilities.PREREQUISITE_SUCCESS));
    }
}
