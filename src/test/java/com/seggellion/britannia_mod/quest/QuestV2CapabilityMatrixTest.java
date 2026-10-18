package com.seggellion.britannia_mod.quest;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class QuestV2CapabilityMatrixTest {
    private static final Path ROOT = Path.of(System.getProperty("britannia.projectDir", "."));
    private static final Path MATRIX = ROOT.resolve(
            "docs/projects/quest-platform-v2/QUEST_PLATFORM_V2_NEOFORGE_CAPABILITY_MATRIX.json");
    private static final Set<String> ALLOWED_MARKS = Set.of(
            "supported-v1", "supported-v2", "unsupported", "blocked");
    private static final Set<String> CAPABILITIES = Set.of(
            "schema:1", "contract:2", "graph:single_token:1", "graph:acyclic:1",
            "terminal:success:1", "terminal:failure:1", "group:all:1", "group:any:1",
            "group:sequence:1", "quantity:target_set:1", "comparator:at_least:1",
            "comparator:exactly:1", "comparator:at_most:1", "progress:event_count:1",
            "progress:current_possession:1", "progress:consumption:1", "objective:action:1",
            "objective:skill_attainment:1", "reference:action:1", "reference:skill:1",
            "reward:item:1", "objective:deliver:1", "reference:item:1", "reference:npc:1");
    private static final Set<String> FAMILIES = Set.of(
            "Slay", "Possession", "Deliver", "Craft", "Skill", "Escort", "Dialogue", "Chain");
    private static final Map<String, String> COMBINATIONS = expectedCombinations();

    @Test
    void matrixRowsHaveCompleteCoverageAllowedMarksAndExistingEvidence() throws Exception {
        JsonObject matrix = JsonParser.parseString(Files.readString(MATRIX)).getAsJsonObject();

        Set<String> capabilities = validateRows(matrix.getAsJsonArray("capabilities"), "token");
        Set<String> families = validateRows(matrix.getAsJsonArray("playbook_families"), "family");
        Set<String> combinations = validateCombinations(matrix.getAsJsonArray("objective_combinations"));

        assertEquals(CAPABILITIES, capabilities, "D-0077 capability coverage differs");
        assertEquals(FAMILIES, families, "playbook-family coverage differs");
        assertEquals(COMBINATIONS.keySet(), combinations, "objective-combination coverage differs");
    }

    private static Set<String> validateRows(JsonArray rows, String keyField) throws IOException {
        assertNotNull(rows, keyField + " rows are missing");
        Set<String> keys = new HashSet<>();
        for (JsonElement element : rows) {
            JsonObject row = element.getAsJsonObject();
            String key = requiredString(row, keyField);
            assertTrue(keys.add(key), "duplicate " + keyField + " row: " + key);
            validateCommon(row, key);
        }
        return keys;
    }

    private static Set<String> validateCombinations(JsonArray rows) throws IOException {
        assertNotNull(rows, "objective_combinations rows are missing");
        Set<String> keys = new HashSet<>();
        for (JsonElement element : rows) {
            JsonObject row = element.getAsJsonObject();
            String key = requiredString(row, "objective_type") + "/"
                    + requiredString(row, "progress_policy") + "/"
                    + requiredString(row, "comparator");
            assertTrue(keys.add(key), "duplicate objective combination: " + key);
            validateCommon(row, key);
            assertEquals(COMBINATIONS.get(key), requiredString(row, "rails_status"),
                    "questv2-m16-126b mark differs for " + key);
        }
        return keys;
    }

    private static void validateCommon(JsonObject row, String key) throws IOException {
        String status = requiredString(row, "status");
        assertTrue(ALLOWED_MARKS.contains(status), "invalid NeoForge mark for " + key + ": " + status);
        assertEquals("unrun, blocking", requiredString(row, "live"), "live evidence must remain unrun for " + key);
        if (status.equals("blocked")) {
            assertFalse(optionalString(row, "blocking_decision").isBlank(),
                    "blocked row has no blocking_decision: " + key);
        }
        if (status.equals("supported-v1") || status.equals("supported-v2")) {
            assertSourceReference(row, "unit_test", ROOT.resolve("src/test/java"), key);
            assertSourceReference(row, "gametest", ROOT.resolve("src/main/java"), key);
        }
    }

    private static void assertSourceReference(JsonObject row, String field, Path sourceRoot, String key)
            throws IOException {
        String reference = optionalString(row, field);
        assertFalse(reference.isBlank(), "supported row has no " + field + " reference: " + key);
        String[] parts = reference.split("#", -1);
        assertEquals(2, parts.length, field + " must be Class#method for " + key);
        assertFalse(parts[0].isBlank(), field + " class is blank for " + key);
        assertFalse(parts[1].isBlank(), field + " method is blank for " + key);

        List<Path> classes;
        try (var sources = Files.walk(sourceRoot)) {
            classes = sources.filter(path -> path.getFileName().toString().equals(parts[0] + ".java")).toList();
        }
        assertEquals(1, classes.size(), field + " class does not exist uniquely for " + key + ": " + parts[0]);
        String source = Files.readString(classes.getFirst());
        Pattern method = Pattern.compile("\\b" + Pattern.quote(parts[1]) + "\\s*\\(");
        assertTrue(method.matcher(source).find(), field + " method does not exist for " + key + ": " + reference);
    }

    private static String requiredString(JsonObject row, String field) {
        String value = optionalString(row, field);
        assertFalse(value.isBlank(), "row has no " + field);
        return value;
    }

    private static String optionalString(JsonObject row, String field) {
        JsonElement value = row.get(field);
        return value == null || value.isJsonNull() ? "" : value.getAsString();
    }

    private static Map<String, String> expectedCombinations() {
        Map<String, String> expected = new LinkedHashMap<>();
        for (String objective : List.of("action", "deliver", "skill_attainment")) {
            for (String policy : List.of("event_count", "current_possession", "consumption")) {
                for (String comparator : List.of("at_least", "exactly", "at_most")) {
                    String key = objective + "/" + policy + "/" + comparator;
                    boolean supported = (objective.equals("action") && policy.equals("event_count")
                            && !comparator.equals("at_most"))
                            || (objective.equals("deliver") && policy.equals("consumption")
                            && !comparator.equals("at_most"))
                            || (objective.equals("skill_attainment") && policy.equals("current_possession")
                            && comparator.equals("at_least"));
                    expected.put(key, supported ? "supported-v2" : "refused-at-publication");
                }
            }
        }
        return expected;
    }
}
