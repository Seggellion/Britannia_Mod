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
    private static final Path MATRIX_MARKDOWN = ROOT.resolve(
            "docs/projects/quest-platform-v2/QUEST_PLATFORM_V2_NEOFORGE_CAPABILITY_MATRIX.md");
    private static final Path RUNBOOK = ROOT.resolve(
            "docs/projects/quest-platform-v2/QUEST_PLATFORM_V2_NEOFORGE_LIVE_ACCEPTANCE.md");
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
    private static final Map<String, String> RUNBOOK_PROCEDURES = Map.ofEntries(
            Map.entry("C01", "supported-v2"), Map.entry("C02", "no-procedure"),
            Map.entry("C03", "no-procedure"), Map.entry("C04", "supported-v2"),
            Map.entry("C05", "supported-v2"), Map.entry("H1 retry", "supported-v2"),
            Map.entry("H2 restart", "supported-v2"), Map.entry("H3 several eligible", "supported-v2"),
            Map.entry("X1", "supported-v2"), Map.entry("X2", "supported-v2"),
            Map.entry("X3", "rejection-only"), Map.entry("X4", "rejection-only"),
            Map.entry("X5", "supported-v2"), Map.entry("X6", "historical-v1"),
            Map.entry("Deliver", "reference"), Map.entry("Skill", "reference"),
            Map.entry("Dialogue", "supported-v2"), Map.entry("Chain", "no-procedure"),
            Map.entry("Slay", "no-procedure"), Map.entry("Possession", "no-procedure"),
            Map.entry("Craft", "no-procedure"), Map.entry("Escort", "no-procedure"));

    @Test
    void matrixRowsHaveCompleteCoverageAllowedMarksAndExistingEvidence() throws Exception {
        JsonObject matrix = JsonParser.parseString(Files.readString(MATRIX)).getAsJsonObject();

        Set<String> capabilities = validateRows(matrix.getAsJsonArray("capabilities"), "token");
        Set<String> families = validateRows(matrix.getAsJsonArray("playbook_families"), "family");
        Set<String> combinations = validateCombinations(matrix.getAsJsonArray("objective_combinations"));

        assertEquals(CAPABILITIES, capabilities, "D-0077 capability coverage differs");
        assertEquals(FAMILIES, families, "playbook-family coverage differs");
        assertEquals(COMBINATIONS.keySet(), combinations, "objective-combination coverage differs");
        validateDocumentation(matrix);
    }

    @Test
    void v2StagingProceduresDoNotUseBlockedOrUnsupportedCapabilityTokens() throws Exception {
        JsonObject matrix = JsonParser.parseString(Files.readString(MATRIX)).getAsJsonObject();
        validateRunbookProcedures(matrix);
    }

    private static void validateRunbookProcedures(JsonObject matrix) throws IOException {
        Map<String, String> capabilityStatuses = new LinkedHashMap<>();
        for (JsonElement element : matrix.getAsJsonArray("capabilities")) {
            JsonObject row = element.getAsJsonObject();
            capabilityStatuses.put(requiredString(row, "token"), requiredString(row, "status"));
        }
        assertEquals("supported-v2", capabilityStatuses.get("graph:single_token:1"),
                "entry-to-terminal procedures require the single-token graph capability");
        assertEquals("supported-v2", capabilityStatuses.get("graph:acyclic:1"),
                "entry-to-terminal procedures require the acyclic graph capability");
        assertEquals("blocked", capabilityStatuses.get("terminal:failure:1"),
                "failure-terminal evidence remains blocked");

        Map<String, String> combinationStatuses = new LinkedHashMap<>();
        for (JsonElement element : matrix.getAsJsonArray("objective_combinations")) {
            JsonObject row = element.getAsJsonObject();
            String liveRow = optionalString(row, "live_row");
            if (!liveRow.isBlank()) combinationStatuses.put(liveRow, requiredString(row, "status"));
        }
        Map<String, String> familyStatuses = new LinkedHashMap<>();
        for (JsonElement element : matrix.getAsJsonArray("playbook_families")) {
            JsonObject row = element.getAsJsonObject();
            familyStatuses.put(requiredString(row, "family"), requiredString(row, "status"));
        }

        JsonArray procedureRows = matrix.getAsJsonArray("runbook_procedures");
        assertNotNull(procedureRows, "runbook_procedures are missing");
        Map<String, JsonObject> procedures = new LinkedHashMap<>();
        for (JsonElement element : procedureRows) {
            JsonObject row = element.getAsJsonObject();
            String id = requiredString(row, "row");
            assertTrue(procedures.put(id, row) == null, "duplicate runbook procedure row: " + id);
        }
        assertEquals(RUNBOOK_PROCEDURES.keySet(), procedures.keySet(),
                "C01-C05, H1-H3, X1-X6 and family procedure coverage differs");

        String runbook = Files.readString(RUNBOOK);
        for (Map.Entry<String, JsonObject> entry : procedures.entrySet()) {
            String id = entry.getKey();
            JsonObject procedure = entry.getValue();
            String kind = requiredString(procedure, "kind");
            assertEquals(RUNBOOK_PROCEDURES.get(id), kind, "unexpected procedure kind for " + id);
            Set<String> required = requiredStringSet(procedure, "required_capabilities");
            boolean executableV2 = kind.equals("supported-v2") || kind.equals("rejection-only");
            if (executableV2) assertFalse(required.isEmpty(), "v2 procedure declares no capabilities: " + id);
            else assertTrue(required.isEmpty(), "non-procedure row declares capabilities: " + id);
            for (String token : required) {
                assertTrue(capabilityStatuses.containsKey(token),
                        "runbook procedure requires an unknown capability: " + id + " -> " + token);
                assertEquals("supported-v2", capabilityStatuses.get(token),
                        "runbook procedure requires a capability that is not supported-v2: " + id + " -> " + token);
            }

            String runbookRow = runbook.lines().filter(line -> line.startsWith("| " + id + " |")).findFirst()
                    .orElseThrow(() -> new AssertionError("runbook procedure row is missing: " + id));
            if (kind.equals("no-procedure")) {
                assertTrue(runbookRow.toLowerCase().contains("no staging procedure is claimed"),
                        "blocked or unsupported row claims a procedure: " + id);
            } else if (kind.equals("historical-v1")) {
                assertTrue(runbookRow.contains("v1") && runbookRow.contains("no v2 support"),
                        "historical row must explicitly claim no v2 support: " + id);
            } else if (kind.equals("rejection-only")) {
                assertTrue(runbookRow.contains("Rejection-only") && runbookRow.contains("no support procedure"),
                        "rejection row is not clearly separated from support: " + id);
            } else if (kind.equals("reference")) {
                String reference = requiredString(procedure, "procedure_ref");
                JsonObject target = procedures.get(reference);
                assertNotNull(target, "referenced runbook procedure is missing: " + id + " -> " + reference);
                assertEquals("supported-v2", requiredString(target, "kind"),
                        "family references a non-supported procedure: " + id);
            }

            String combinationStatus = combinationStatuses.get(id);
            if (combinationStatus != null) {
                assertEquals(combinationStatus.equals("supported-v2") ? "supported-v2" : "no-procedure", kind,
                        "combination procedure disagrees with its matrix status: " + id);
            }
            String family = optionalString(procedure, "family");
            if (!family.isBlank()) {
                String familyStatus = familyStatuses.get(family);
                assertNotNull(familyStatus, "procedure names an unknown family: " + family);
                if (familyStatus.equals("supported-v2")) {
                    assertTrue(kind.equals("supported-v2") || kind.equals("reference"),
                            "supported family lacks a supported procedure: " + family);
                } else {
                    assertEquals("no-procedure", kind,
                            "blocked or unsupported family has a staging procedure: " + family);
                }
            }
        }

        assertTrue(procedures.values().stream().map(row -> requiredStringSet(row, "required_capabilities"))
                        .noneMatch(tokens -> tokens.contains("terminal:failure:1")),
                "a runbook procedure requires the blocked failure terminal");
        String x5 = runbook.lines().filter(line -> line.startsWith("| X5 |")).findFirst().orElseThrow();
        assertFalse(x5.contains("all/any/sequence") || x5.contains("required counts"),
                "X5 still claims the blocked sequence/count procedure");
        assertTrue(x5.contains("`sequence` is blocked and has no staging procedure")
                        && x5.contains("Count groups are outside the D-0077 enabled set"),
                "X5 must list sequence and count groups without procedures");
    }

    private static Set<String> requiredStringSet(JsonObject row, String field) {
        JsonArray values = row.getAsJsonArray(field);
        assertNotNull(values, "row has no " + field + ": " + requiredString(row, "row"));
        Set<String> result = new HashSet<>();
        for (JsonElement value : values) {
            String token = value.getAsString();
            assertFalse(token.isBlank(), "blank " + field + " in " + requiredString(row, "row"));
            assertTrue(result.add(token), "duplicate " + field + " in " + requiredString(row, "row") + ": " + token);
        }
        return result;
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
            assertSourceReference(row, "unit_test", ROOT.resolve("src/test/java"), key);
            assertEquals("unrun, blocking", requiredString(row, "gametest"),
                    "blocked row must not claim GameTest coverage: " + key);
        }
        if (status.equals("supported-v1") || status.equals("supported-v2")) {
            assertSourceReference(row, "unit_test", ROOT.resolve("src/test/java"), key);
            assertSourceReference(row, "gametest", ROOT.resolve("src/main/java"), key);
            assertFalse(requiredString(row, "unit_exercises").isBlank(),
                    "supported row does not say what its unit test exercises: " + key);
            assertFalse(requiredString(row, "gametest_exercises").isBlank(),
                    "supported row does not say what its GameTest exercises: " + key);
        }
        if (key.equals("comparator:at_most:1")) {
            assertEquals("unsupported", status, "NeoForge refuses at_most in every objective domain");
            assertEquals("supported-v2", requiredString(row, "rails_status"),
                    "at_most must retain the differing Rails mark");
            assertSourceReference(row, "unit_test", ROOT.resolve("src/test/java"), key);
            assertEquals("unrun, blocking", requiredString(row, "gametest"));
            assertTrue(requiredString(row, "note").contains("refuses at_most"),
                    "at_most must record NeoForge's refusal reason");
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

    private static void validateDocumentation(JsonObject matrix) throws IOException {
        String markdown = Files.readString(MATRIX_MARKDOWN);
        String runbook = Files.readString(RUNBOOK);

        for (JsonElement element : matrix.getAsJsonArray("capabilities")) {
            JsonObject row = element.getAsJsonObject();
            assertTrue(markdown.lines().anyMatch(line -> line.startsWith("| `" + requiredString(row, "token")
                            + "` | " + requiredString(row, "status") + " |")),
                    "Markdown capability mark differs for " + requiredString(row, "token"));
        }
        for (JsonElement element : matrix.getAsJsonArray("playbook_families")) {
            JsonObject row = element.getAsJsonObject();
            String family = requiredString(row, "family");
            String status = requiredString(row, "status");
            assertTrue(markdown.lines().anyMatch(line -> line.startsWith("| " + family + " | " + status + " |")),
                    "Markdown family mark differs for " + family);
            String runbookRow = runbook.lines().filter(line -> line.startsWith("| " + family + " |")).findFirst()
                    .orElseThrow(() -> new AssertionError("runbook family row is missing: " + family));
            assertTrue(runbookRow.startsWith("| " + family + " | " + status + " |"),
                    "runbook family mark differs for " + family);
            if (status.equals("blocked")) {
                assertTrue(runbookRow.contains("No staging procedure is claimed"),
                        "blocked family claims a staging procedure: " + family);
            }
        }

        Map<String, String> liveRows = new LinkedHashMap<>();
        for (JsonElement element : matrix.getAsJsonArray("objective_combinations")) {
            JsonObject row = element.getAsJsonObject();
            String key = requiredString(row, "objective_type") + "/" + requiredString(row, "progress_policy")
                    + "/" + requiredString(row, "comparator");
            String prefix = "| " + requiredString(row, "objective_type") + " | "
                    + requiredString(row, "progress_policy") + " | " + requiredString(row, "comparator")
                    + " | " + requiredString(row, "rails_status") + " | " + requiredString(row, "status") + " |";
            assertTrue(markdown.lines().anyMatch(line -> line.startsWith(prefix)),
                    "Markdown combination mark differs for " + key);
            String liveRow = optionalString(row, "live_row");
            if (liveRow.isBlank()) continue;
            liveRows.put(liveRow, requiredString(row, "status"));
            String runbookRow = runbook.lines().filter(line -> line.startsWith("| " + liveRow + " |")).findFirst()
                    .orElseThrow(() -> new AssertionError("runbook combination row is missing: " + liveRow));
            if (requiredString(row, "status").equals("blocked")) {
                assertTrue(runbookRow.contains("**Blocked — no staging procedure is claimed.**"),
                        "blocked combination claims a staging procedure: " + liveRow);
            } else {
                assertFalse(runbookRow.contains("Blocked"),
                        "supported combination is marked blocked in the runbook: " + liveRow);
            }
        }
        assertEquals(Map.of("C01", "supported-v2", "C02", "blocked", "C03", "blocked",
                "C04", "supported-v2", "C05", "supported-v2"), liveRows,
                "runbook combination marks differ from the audited evidence result");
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
