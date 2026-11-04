package com.seggellion.britannia_mod.quest.authority;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class QuestAuthorityCapabilityMatrixTest {
    private static final String GAME_TEST =
            "QuestAuthorityAttestationGameTests#serverBuildsAllAuthorityEvidenceAfterDatapacksLoad";
    private static final Map<String, String> UNIT_TESTS = Map.of(
            QuestAuthorityCapabilities.ENTITY,
            "QuestAuthoritySnapshotTest#entitySnapshotIsCanonicalAndComplete",
            QuestAuthorityCapabilities.RECIPE,
            "QuestAuthoritySnapshotTest#recipeSnapshotUsesTheClosedContractShape",
            QuestAuthorityCapabilities.LOCATION,
            "QuestLocationManifestTest#schemaOneUsesInclusiveHorizontalSameDimensionMembership",
            QuestAuthorityCapabilities.DIALOGUE,
            "QuestAuthorityCapabilitiesTest#dialogueDeclaresSchemaAndCommandWithoutAManifest");

    @Test
    void authoritativeJsonHasEveryAuthorityRowAndEveryCitationExists() throws Exception {
        Path root = Path.of(System.getProperty("britannia.projectDir", "."));
        Path matrix = root.resolve(
                "docs/projects/quest-platform-v2/QUEST_PLATFORM_V2_NEOFORGE_CAPABILITY_MATRIX.json");
        JsonObject document = JsonParser.parseString(Files.readString(matrix)).getAsJsonObject();
        Map<String, JsonObject> rows = document.getAsJsonArray("capabilities").asList().stream()
                .map(value -> value.getAsJsonObject())
                .filter(row -> UNIT_TESTS.containsKey(row.get("token").getAsString()))
                .collect(Collectors.toMap(row -> row.get("token").getAsString(), row -> row));

        assertEquals(Set.copyOf(QuestAuthorityCapabilities.AUTHORITY_TOKENS), rows.keySet());
        assertEquals(UNIT_TESTS.keySet(), rows.keySet(),
                "the emitted authority token list and authoritative matrix must stay identical");
        for (Map.Entry<String, JsonObject> entry : rows.entrySet()) {
            JsonObject row = entry.getValue();
            assertEquals("supported-v2", row.get("rails_status").getAsString(), entry.getKey());
            assertEquals("supported-v2", row.get("status").getAsString(), entry.getKey());
            assertEquals(UNIT_TESTS.get(entry.getKey()), row.get("unit_test").getAsString(), entry.getKey());
            assertEquals(GAME_TEST, row.get("gametest").getAsString(), entry.getKey());
            assertEquals("unrun, blocking", row.get("live").getAsString(), entry.getKey());
            assertFalse(row.get("unit_exercises").getAsString().isBlank(), entry.getKey());
            assertFalse(row.get("gametest_exercises").getAsString().isBlank(), entry.getKey());
            assertCitation(root.resolve("src/test/java/com/seggellion/britannia_mod/quest/authority"),
                    row.get("unit_test").getAsString());
            assertCitation(root.resolve("src/main/java/com/seggellion/britannia_mod/gametest"),
                    row.get("gametest").getAsString());
        }
    }

    private static void assertCitation(Path directory, String citation) throws Exception {
        String[] parts = citation.split("#", -1);
        assertEquals(2, parts.length, citation);
        Path source = directory.resolve(parts[0] + ".java");
        assertTrue(Files.isRegularFile(source), citation);
        assertTrue(Files.readString(source).matches("(?s).*\\b" + java.util.regex.Pattern.quote(parts[1])
                + "\\s*\\(.*"), citation);
    }
}
