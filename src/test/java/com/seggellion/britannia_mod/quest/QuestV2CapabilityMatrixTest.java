package com.seggellion.britannia_mod.quest;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import com.seggellion.britannia_mod.quest.authority.QuestAuthorityCapabilities;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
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
            "reward:item:1", "objective:deliver:1", "reference:item:1", "reference:npc:1",
            "prerequisite:success:1",
            "authority:entity_snapshot:1", "authority:recipe_snapshot:1",
            "authority:location_manifest:1", "authority:dialogue_commands:1");
    private static final Set<String> FAMILIES = Set.of(
            "Slay", "Possession", "Deliver", "Craft", "Skill", "Escort", "Dialogue", "Chain");
    private static final Map<String, String> CAPABILITY_RAILS_MARKS = Map.ofEntries(
            Map.entry("schema:1", "supported-v2"), Map.entry("contract:2", "supported-v2"),
            Map.entry("graph:single_token:1", "supported-v2"), Map.entry("graph:acyclic:1", "supported-v2"),
            Map.entry("terminal:success:1", "supported-v2"), Map.entry("terminal:failure:1", "supported-v2"),
            Map.entry("group:all:1", "supported-v2"), Map.entry("group:any:1", "supported-v2"),
            Map.entry("group:sequence:1", "supported-v2"), Map.entry("quantity:target_set:1", "supported-v2"),
            Map.entry("comparator:at_least:1", "supported-v2"), Map.entry("comparator:exactly:1", "supported-v2"),
            Map.entry("comparator:at_most:1", "supported-v2"), Map.entry("progress:event_count:1", "supported-v2"),
            Map.entry("progress:current_possession:1", "supported-v2"),
            Map.entry("progress:consumption:1", "supported-v2"), Map.entry("objective:action:1", "supported-v2"),
            Map.entry("objective:skill_attainment:1", "supported-v2"),
            Map.entry("reference:action:1", "supported-v2"), Map.entry("reference:skill:1", "supported-v2"),
            Map.entry("reward:item:1", "supported-v2"), Map.entry("objective:deliver:1", "supported-v2"),
            Map.entry("reference:item:1", "supported-v2"), Map.entry("reference:npc:1", "supported-v2"),
            Map.entry("prerequisite:success:1", "supported-v2"),
            Map.entry("authority:entity_snapshot:1", "supported-v2"),
            Map.entry("authority:recipe_snapshot:1", "supported-v2"),
            Map.entry("authority:location_manifest:1", "supported-v2"),
            Map.entry("authority:dialogue_commands:1", "supported-v2"));
    private static final Map<String, String> COMBINATIONS = expectedCombinations();
    private static final Map<String, String> RUNBOOK_PROCEDURES = Map.ofEntries(
            Map.entry("C01", "supported-v2"), Map.entry("C02", "supported-v2"),
            Map.entry("C03", "supported-v2"), Map.entry("C04", "supported-v2"),
            Map.entry("C05", "supported-v2"), Map.entry("H1 retry", "supported-v2"),
            Map.entry("H2 restart", "supported-v2"), Map.entry("H3 several eligible", "supported-v2"),
            Map.entry("X1", "supported-v2"), Map.entry("X2", "supported-v2"),
            Map.entry("X3", "publication-refusal"), Map.entry("X4a", "rejection-only"),
            Map.entry("X4b", "rejection-only"),
            Map.entry("X5", "supported-v2"), Map.entry("X6", "historical-v1"),
            Map.entry("X7", "supported-v2"),
             Map.entry("L1", "historical-v1"), Map.entry("L2", "historical-v1"),
             Map.entry("L3", "historical-v1"), Map.entry("L4", "historical-v1"),
             Map.entry("L5", "historical-v1"), Map.entry("L6", "historical-v1"),
             Map.entry("L7", "historical-v1"), Map.entry("L8", "historical-v1"),
             Map.entry("L9", "historical-v1"), Map.entry("L10", "historical-v1"),
             Map.entry("R1", "historical-v1"), Map.entry("R2", "historical-v1"),
             Map.entry("R3", "historical-v1"), Map.entry("R4", "historical-v1"),
             Map.entry("R5", "historical-v1"),
            Map.entry("Deliver", "reference"), Map.entry("Skill", "reference"),
            Map.entry("Dialogue", "supported-v2"), Map.entry("Chain", "supported-v2"),
            Map.entry("Slay", "publication-refusal"), Map.entry("Possession", "publication-refusal"),
            Map.entry("Craft", "authoring-refusal"), Map.entry("Escort", "publication-refusal"));
    private static final Map<String, Map<String, String>> PUBLICATION_REFUSAL_CASES = Map.of(
            "X3", Map.of("outside_policy_enabled", "unsupported_capability",
                    "enabled_token_absent_from_pinned_evidence", "unsupported_shard_capability"),
            "Slay", Map.of("unresolved_entity_reference", "unresolved_authority"),
            "Possession", Map.of("outside_policy_enabled", "unsupported_capability"),
            "Escort", Map.of("outside_policy_enabled", "unsupported_capability"));
    private static final Map<String, Map<String, String>> PUBLICATION_REFUSAL_TOKENS = Map.of(
            "X3", Map.of("outside_policy_enabled", "group:optional:1",
                    "enabled_token_absent_from_pinned_evidence", "objective:action:1"),
            "Slay", Map.of("unresolved_entity_reference", "objective:slay:1"),
            "Possession", Map.of("outside_policy_enabled", "objective:obtain:1"),
            "Escort", Map.of("outside_policy_enabled", "objective:escort:1"));
    private static final Map<String, Map<String, String>> AUTHORING_REFUSAL_CASES = Map.of(
            "Craft", Map.of("unsupported_objective_type", "inclusion"));
    private static final Map<String, Map<String, String>> AUTHORING_REFUSAL_FIELDS = Map.of(
            "Craft", Map.of("unsupported_objective_type", "objective_type"));
    private static final Map<String, String> DEFERRED_FAMILY_OBJECTIVE_TYPES = Map.of(
            "Slay", "slay", "Possession", "obtain", "Craft", "craft", "Escort", "escort");
    private static final Set<String> NOTHING_CREATED = Set.of(
            "version", "publication", "availability_event", "offer", "run");
    private static final Set<String> AUTHORING_NOTHING_CREATED = Set.of(
            "draft_objective", "version", "publication", "availability_event", "offer", "run");
    private static final Set<String> UNREACHABLE_SCENARIOS = Set.of("U1", "U2", "U3", "U4", "U5");
    private static final Set<String> PROCEDURE_EXERCISES = Set.of(
            "acceptance", "observation", "hand-in", "skill-gain", "choice",
            "terminal-success", "terminal-failure", "delivery", "reissue");
    private static final Map<String, List<String>> NEGATED_OBJECTIVE_EXERCISE_PHRASES = Map.of(
            "C05", List.of("send no v2 observation", "observations=0"));

    @Test
    void matrixRowsHaveCompleteCoverageAllowedMarksAndExistingEvidence() throws Exception {
        JsonObject matrix = JsonParser.parseString(Files.readString(MATRIX)).getAsJsonObject();

        Set<String> capabilities = validateRows(matrix.getAsJsonArray("capabilities"), "token");
        Set<String> families = validateRows(matrix.getAsJsonArray("playbook_families"), "family");
        Set<String> combinations = validateCombinations(matrix.getAsJsonArray("objective_combinations"));

        assertEquals(CAPABILITIES, capabilities, "D-0077 capability coverage differs");
        assertEquals(FAMILIES, families, "playbook-family coverage differs");
        assertEquals(COMBINATIONS.keySet(), combinations, "objective-combination coverage differs");
        assertStatusCounts(matrix.getAsJsonArray("capabilities"), Map.of(
                "supported-v2", 28, "blocked", 0, "unsupported", 1));
        assertStatusCounts(matrix.getAsJsonArray("playbook_families"), Map.of(
                "supported-v2", 4, "blocked", 0, "unsupported", 4));
        assertStatusCounts(matrix.getAsJsonArray("objective_combinations"), Map.of(
                "supported-v2", 5, "blocked", 0, "unsupported", 22));
        Set<String> blockedRows = new HashSet<>();
        collectBlockedRows(matrix.getAsJsonArray("capabilities"), "token", blockedRows);
        collectBlockedRows(matrix.getAsJsonArray("playbook_families"), "family", blockedRows);
        collectBlockedRows(matrix.getAsJsonArray("objective_combinations"), "live_row", blockedRows);
        assertEquals(Set.of(), blockedRows, "all five evidenced rows must be promoted");
        validateDocumentation(matrix);
        validateArtifactBinding(matrix, Files.readString(RUNBOOK));
        validateUnreachableScenarios(matrix, Files.readString(RUNBOOK));
        validateRevocationOrder(matrix, Files.readString(RUNBOOK));
    }

    @Test
    void prerequisiteSuccessRowBindsServerAttestationRuntimeCoverageAndUnrunLiveEvidence() throws Exception {
        JsonObject matrix = JsonParser.parseString(Files.readString(MATRIX)).getAsJsonObject();
        JsonObject row = matrix.getAsJsonArray("capabilities").asList().stream()
                .map(JsonElement::getAsJsonObject)
                .filter(candidate -> QuestAuthorityCapabilities.PREREQUISITE_SUCCESS
                        .equals(requiredString(candidate, "token")))
                .findFirst().orElseThrow();

        assertEquals("supported-v2", requiredString(row, "rails_status"));
        assertEquals("supported-v2", requiredString(row, "status"));
        assertEquals("QuestAuthorityCapabilitiesTest#prerequisiteSuccessIsDeclaredByTheSupportingServerBuild",
                requiredString(row, "unit_test"));
        assertEquals("QuestV2ConsumerGameTests#prerequisiteCapabilityOmitsRefusesAndAcceptsWithoutClientClaims",
                requiredString(row, "gametest"));
        assertEquals("unrun, blocking", requiredString(row, "live"));
        JsonObject producer = row.getAsJsonObject("producer_source");
        assertNotNull(producer, "prerequisite row has no M17 producer provenance");
        assertEquals("dfae8825bf06418bd64589a5e711fb1cfbabfa5b", requiredString(producer, "commit"));
        assertEquals("questv2-m17-215", requiredString(producer, "task"));
        assertEquals("D-0140", requiredString(producer, "decision"));
        assertEquals("test/fixtures/quest_platform_contract/v2-r4/capability_matrix.json",
                requiredString(producer, "path"));
        assertTrue(requiredString(matrix.getAsJsonObject("exact_artifact"), "scope")
                        .contains("Contains prerequisite:success:1"),
                "selected staging baseline must contain the M17 prerequisite capability");
        assertTrue(QuestAuthorityCapabilities.QUEST_V2_TOKENS
                .contains(QuestAuthorityCapabilities.PREREQUISITE_SUCCESS));
    }

    @Test
    void promotedMatrixRowsNameTheirRequiredGameTestsInDistinctBatches() throws Exception {
        JsonObject matrix = JsonParser.parseString(Files.readString(MATRIX)).getAsJsonObject();
        Map<String, String> methods = Map.of(
                "C02", "exactlyActionClosesAtQuantityAndCannotOvershoot",
                "C03", "atLeastDeliverConsumesOnlyQuantityAndRetriesSavedResult",
                "Chain", "chainEntersTwoNonterminalNodesAndRewardsSuccessOnce",
                "terminal:failure:1", "failureChooseRelaysVerbatimNoticeOnceWithoutQuestReward",
                "group:sequence:1", "sequenceOpensChildrenInOrderAndUnlocksOnlyAfterLast");
        Map<String, String> batches = Map.of(
                "C02", "quest_v2_matrix_c02_exactly", "C03", "quest_v2_matrix_c03_at_least",
                "Chain", "quest_v2_matrix_chain", "terminal:failure:1", "quest_v2_matrix_failure",
                "group:sequence:1", "quest_v2_matrix_sequence");
        String source = Files.readString(ROOT.resolve(
                "src/main/java/com/seggellion/britannia_mod/gametest/QuestV2MatrixCoverageGameTests.java"));
        Set<String> found = new HashSet<>();
        for (String section : List.of("capabilities", "playbook_families", "objective_combinations")) {
            for (JsonElement element : matrix.getAsJsonArray(section)) {
                JsonObject row = element.getAsJsonObject();
                String key = section.equals("capabilities") ? optionalString(row, "token")
                        : section.equals("playbook_families") ? optionalString(row, "family") : optionalString(row, "live_row");
                if (!methods.containsKey(key)) continue;
                assertTrue(found.add(key), "duplicate promoted row: " + key);
                assertEquals("supported-v2", requiredString(row, "status"), "recorded passing evidence: " + key);
                String reference = "QuestV2MatrixCoverageGameTests#" + methods.get(key);
                assertEquals(reference, requiredString(row, "gametest"));
                assertFalse(row.has("blocking_decision"), "promoted row retains a blocker: " + key);
                Pattern declaration = Pattern.compile("@GameTest\\(template = \\\"service_npc_spawn_test_empty\\\", batch = \\\""
                        + Pattern.quote(batches.get(key)) + "\\\", timeoutTicks = QuestGameTestTimeout\\.BACKSTOP_TICKS\\)\\s+public static void "
                        + Pattern.quote(methods.get(key)) + "\\(GameTestHelper helper\\)");
                assertTrue(declaration.matcher(source).find(), "evidence must be a required test in its own batch: " + reference);
            }
        }
        assertEquals(methods.keySet(), found);
        assertEquals(5L, Pattern.compile("@GameTest\\(").matcher(source).results().count());
    }

    @Test
    void v2StagingProceduresDoNotUseBlockedOrUnsupportedCapabilityTokens() throws Exception {
        JsonObject matrix = JsonParser.parseString(Files.readString(MATRIX)).getAsJsonObject();
        validateRunbookProcedures(matrix);
    }

    @Test
    void v2ProcedureBindingsRejectBlockedUnknownIncompleteAndMissingDependencies() throws Exception {
        JsonObject matrix = JsonParser.parseString(Files.readString(MATRIX)).getAsJsonObject();
        String runbook = Files.readString(RUNBOOK);

        JsonObject blockedCombination = deepCopy(matrix);
        for (JsonElement element : blockedCombination.getAsJsonArray("objective_combinations")) {
            JsonObject row = element.getAsJsonObject();
            if ("C03".equals(optionalString(row, "live_row"))) row.addProperty("status", "blocked");
        }
        JsonArray reorderedProcedures = new JsonArray();
        reorderedProcedures.add(deepCopy(findProcedure(blockedCombination, "H1 retry")));
        removeProcedure(blockedCombination, "H1 retry");
        reorderedProcedures.addAll(blockedCombination.getAsJsonArray("runbook_procedures"));
        blockedCombination.add("runbook_procedures", reorderedProcedures);
        assertInvalidProcedure(blockedCombination, runbook, "H1 retry", procedure -> {
            procedure.remove("combinations");
            JsonArray combinations = new JsonArray();
            combinations.add("deliver/consumption/at_least");
            procedure.add("combinations", combinations);
        }, "v2 procedure depends on a combination that is not supported-v2: H1 retry");
        assertInvalidProcedure(matrix, runbook, "H1 retry", procedure -> {
            procedure.remove("combinations");
            JsonArray combinations = new JsonArray();
            combinations.add("deliver/consumption/unknown");
            procedure.add("combinations", combinations);
        });
        assertInvalidProcedure(matrix, runbook, "H1 retry", procedure ->
                procedure.getAsJsonArray("required_capabilities")
                        .remove(new JsonPrimitive("comparator:exactly:1")));
        assertInvalidProcedure(matrix, runbook, "H1 retry", procedure -> {
            procedure.remove("combination");
            procedure.remove("combinations");
            procedure.remove("objective_free");
            procedure.remove("objective_free_reason");
        });
        assertInvalidProcedure(matrix, runbook, "X6", procedure -> {
            JsonArray combinations = new JsonArray();
            combinations.add("deliver/consumption/exactly");
            procedure.add("combinations", combinations);
        });
    }

    @Test
    void promotedProceduresRejectMissingCapabilitiesAndBlockedRowsStillRequireEvidence() throws Exception {
        JsonObject matrix = JsonParser.parseString(Files.readString(MATRIX)).getAsJsonObject();
        String runbook = Files.readString(RUNBOOK);
        for (Map.Entry<String, String> dependency : Map.of(
                "C02", "comparator:exactly:1", "C03", "reference:npc:1",
                "Chain", "reference:action:1", "X7", "terminal:failure:1",
                "X5", "group:sequence:1").entrySet()) {
            assertInvalidProcedure(matrix, runbook, dependency.getKey(), procedure ->
                    procedure.getAsJsonArray("required_capabilities")
                            .remove(new JsonPrimitive(dependency.getValue())));
        }
        JsonObject blocked = deepCopy(matrix.getAsJsonArray("capabilities").get(0).getAsJsonObject());
        blocked.addProperty("status", "blocked");
        blocked.addProperty("gametest", "unrun, blocking");
        assertThrows(AssertionError.class, () -> validateCommon(blocked, "schema:1"));
        blocked.addProperty("blocking_decision", "in-memory negative control");
        validateCommon(blocked, "schema:1");
        blocked.addProperty("gametest", requiredString(
                matrix.getAsJsonArray("capabilities").get(0).getAsJsonObject(), "gametest"));
        assertThrows(AssertionError.class, () -> validateCommon(blocked, "schema:1"));
    }

    @Test
    void cycle5DocumentsSplitLegacyX4IntoObservationAndHandInRevocations() throws Exception {
        JsonObject matrix = JsonParser.parseString(Files.readString(MATRIX)).getAsJsonObject();

        assertThrows(AssertionError.class, () -> findProcedure(matrix, "X4"),
                "legacy single X4 still exists instead of X4a and X4b");
        assertNotNull(findProcedure(matrix, "X4a"));
        assertNotNull(findProcedure(matrix, "X4b"));
    }

    @Test
    void revokedTargetsAreKnownSupportedAndRequiredByTheirPinnedQuest() throws Exception {
        JsonObject matrix = JsonParser.parseString(Files.readString(MATRIX)).getAsJsonObject();
        String runbook = Files.readString(RUNBOOK);

        JsonObject legacyOrObservation = findOptionalProcedure(matrix, "X4a");
        if (legacyOrObservation == null) legacyOrObservation = findProcedure(matrix, "X4");
        assertTrue(CAPABILITIES.contains(optionalString(legacyOrObservation, "rejection_target")),
                "X4 uses a free-text revocation target instead of one known D-0077 token");
        validateRunbookProcedures(matrix, runbook);
    }

    @Test
    void revocationRowsRejectMissingCombinationBindings() throws Exception {
        JsonObject matrix = JsonParser.parseString(Files.readString(MATRIX)).getAsJsonObject();
        String runbook = Files.readString(RUNBOOK);

        assertInvalidProcedure(matrix, runbook, "X4a", procedure -> procedure.remove("combinations"),
                "v2 procedure must declare combinations or objective_free");
        assertInvalidProcedure(matrix, runbook, "X4b", procedure -> procedure.remove("combinations"),
                "v2 procedure must declare combinations or objective_free");
    }

    @Test
    void revocationRowsRejectMissingCapabilitiesImpliedByTheirBindings() throws Exception {
        JsonObject matrix = JsonParser.parseString(Files.readString(MATRIX)).getAsJsonObject();
        String runbook = Files.readString(RUNBOOK);

        assertInvalidProcedure(matrix, runbook, "X4a", procedure ->
                procedure.getAsJsonArray("required_capabilities")
                        .remove(new JsonPrimitive("reference:action:1")),
                "v2 procedure is missing capabilities implied by action/event_count/at_least");
        assertInvalidProcedure(matrix, runbook, "X4b", procedure ->
                procedure.getAsJsonArray("required_capabilities")
                        .remove(new JsonPrimitive("reward:item:1")),
                "reward/refund procedure omits reward:item:1");
    }

    @Test
    void revocationRowsRejectUnrelatedUnknownAndUntypedTargets() throws Exception {
        JsonObject matrix = JsonParser.parseString(Files.readString(MATRIX)).getAsJsonObject();
        String runbook = Files.readString(RUNBOOK);

        assertInvalidProcedure(matrix, runbook, "X4a", procedure ->
                procedure.addProperty("rejection_target", "objective:deliver:1"),
                "revoked target is outside the pinned quest's required capabilities");
        assertInvalidProcedure(matrix, runbook, "X4a", procedure ->
                procedure.addProperty("rejection_target", "operator-selected revoked token"),
                "revoked target is not a known D-0077 token");
        assertInvalidProcedure(matrix, runbook, "X4a", procedure -> procedure.remove("rejection_kind"),
                "row has no rejection_kind");
    }

    @Test
    void observationInstructionsRejectDeliverOnlyAndLegacySingleX4Bindings() throws Exception {
        JsonObject matrix = JsonParser.parseString(Files.readString(MATRIX)).getAsJsonObject();
        String runbook = Files.readString(RUNBOOK);

        assertInvalidProcedure(matrix, runbook, "X4a", procedure -> {
            procedure.remove("combinations");
            JsonArray combinations = new JsonArray();
            combinations.add("deliver/consumption/exactly");
            procedure.add("combinations", combinations);
            procedure.remove("required_capabilities");
            procedure.add("required_capabilities",
                    deepCopy(findProcedure(matrix, "X4b")).getAsJsonArray("required_capabilities"));
        }, "objective binding and procedure exercise disagree for X4a: action");

        JsonObject legacy = deepCopy(findProcedure(matrix, "X4b"));
        legacy.addProperty("row", "X4");
        JsonArray legacyExercises = new JsonArray();
        legacyExercises.add("acceptance");
        legacyExercises.add("observation");
        legacyExercises.add("hand-in");
        legacyExercises.add("delivery");
        legacy.add("procedure_exercises", legacyExercises);
        JsonObject oldShape = deepCopy(matrix);
        removeProcedure(oldShape, "X4a");
        removeProcedure(oldShape, "X4b");
        oldShape.getAsJsonArray("runbook_procedures").add(legacy);
        String oldRunbook = runbook.lines()
                .filter(line -> !line.startsWith("| X4a |") && !line.startsWith("| X4b |"))
                .reduce("", (left, line) -> left + line + System.lineSeparator())
                + "| X4 | Revoked token | **Exercises: acceptance, observation, hand-in, delivery.** "
                + "**Rejection-only; no support procedure is claimed for the revoked token.** Target "
                + "`objective:deliver:1`; exercise observations and hand-in. | unrun, blocking |";
        Map<String, String> legacyProcedures = new LinkedHashMap<>(RUNBOOK_PROCEDURES);
        legacyProcedures.remove("X4a");
        legacyProcedures.remove("X4b");
        legacyProcedures.put("X4", "rejection-only");
        assertValidationFailure(() -> validateRunbookProcedures(oldShape, oldRunbook, legacyProcedures),
                "objective binding and procedure exercise disagree for X4: action");
    }

    @Test
    void undeclaredObjectiveExerciseTextIsRejected() throws Exception {
        JsonObject matrix = JsonParser.parseString(Files.readString(MATRIX)).getAsJsonObject();
        String runbook = Files.readString(RUNBOOK);
        String changedRunbook = runbook.replace("| X1 | Reissue |", "| X1 | Reissue observation | ");

        assertValidationFailure(() -> validateRunbookProcedures(matrix, changedRunbook),
                "runbook text names undeclared observation exercise: X1");
    }

    @Test
    void c05NegationExemptionDoesNotHidePositiveObservationInstructions() throws Exception {
        JsonObject matrix = JsonParser.parseString(Files.readString(MATRIX)).getAsJsonObject();
        String runbook = Files.readString(RUNBOOK);
        String changedRunbook = runbook.replace("read requirements showing Rails skill-state satisfaction",
                "emit an action observation; read requirements showing Rails skill-state satisfaction");

        assertValidationFailure(() -> validateRunbookProcedures(matrix, changedRunbook),
                "runbook text names undeclared observation exercise: C05");
    }

    @Test
    void publicationRefusalRowsRejectRuntimeClaimsWrongCodesAndIncompleteProof() throws Exception {
        JsonObject matrix = JsonParser.parseString(Files.readString(MATRIX)).getAsJsonObject();
        String runbook = Files.readString(RUNBOOK);

        assertInvalidProcedure(matrix, runbook, "X3", procedure ->
                        procedure.add("procedure_exercises", new JsonArray()),
                "publication-refusal row declares a runtime field: X3 -> procedure_exercises");
        assertInvalidProcedure(matrix, runbook, "X3", procedure -> {
            JsonArray combinations = new JsonArray();
            combinations.add("action/event_count/at_least");
            procedure.add("combinations", combinations);
        }, "publication-refusal row declares a runtime field: X3 -> combinations");
        assertInvalidProcedure(matrix, runbook, "X3", procedure ->
                        procedure.addProperty("rejection_kind", "absent"),
                "publication-refusal row declares a runtime field: X3 -> rejection_kind");
        assertInvalidProcedure(matrix, runbook, "X3", procedure ->
                        procedure.getAsJsonArray("publication_refusal_cases").get(0).getAsJsonObject()
                                .addProperty("expected_code", "unsupported_shard_capability"),
                "publication-refusal cases differ for X3");
        assertInvalidProcedure(matrix, runbook, "X3", procedure ->
                        procedure.getAsJsonArray("proves_absent").remove(new JsonPrimitive("run")),
                "publication-refusal row must prove nothing was created: X3");
        assertInvalidProcedure(matrix, runbook, "Slay", procedure ->
                        procedure.addProperty("representative_objective_type", "action"),
                "deferred family objective type differs: Slay");
        assertInvalidProcedure(matrix, runbook, "Craft", procedure ->
                        procedure.getAsJsonArray("authoring_refusal_cases").get(0).getAsJsonObject()
                                .addProperty("expected_code", "unsupported_capability"),
                "authoring-refusal cases differ for Craft");
        assertInvalidProcedure(matrix, runbook, "Craft", procedure ->
                        procedure.add("procedure_exercises", new JsonArray()),
                "authoring-refusal row declares a runtime field: Craft -> procedure_exercises");
        assertInvalidProcedure(matrix, runbook, "Craft", procedure ->
                        procedure.getAsJsonArray("proves_absent").remove(new JsonPrimitive("draft_objective")),
                "authoring-refusal row must prove nothing was created: Craft");
    }

    @Test
    void slayRefusalPinsObservedEntityResolutionInBothPassagesAndMatrix() throws Exception {
        JsonObject matrix = JsonParser.parseString(Files.readString(MATRIX)).getAsJsonObject();
        JsonObject slay = findProcedure(matrix, "Slay");
        JsonObject refusal = slay.getAsJsonArray("publication_refusal_cases").get(0).getAsJsonObject();
        assertEquals("entity", requiredString(refusal, "reference_type"));
        assertEquals("minecraft:zombie", requiredString(refusal, "reference_key"));
        assertEquals("reference_key", requiredString(refusal, "semantic_field"));

        String runbook = Files.readString(RUNBOOK);
        String slayRow = runbook.lines().filter(line -> line.startsWith("| Slay |")).findFirst().orElseThrow();
        String conclusion = runbook.lines().filter(line -> line.startsWith("The operator conclusion"))
                .findFirst().orElseThrow();
        String markdown = Files.readString(MATRIX_MARKDOWN).lines()
                .filter(line -> line.startsWith("D-0305 corrects the Slay boundary"))
                .findFirst().orElseThrow();
        for (String passage : List.of(slayRow, conclusion, markdown, requiredString(slay, "note"))) {
            String plainText = passage.replace("`", "");
            for (String expected : List.of("D-0305", "c1be0c1e", "2026-12-08",
                    "QuestPublishing::PublishCommand", "unresolved_authority",
                    "while resolving its entity reference", "before any capability check",
                    "no version or publication was created",
                    "ultimacraft-artifacts/staging-evidence/questv2-m16-208/2026-12-08/X3-REFUSALS/run-output.log")) {
                assertTrue(plainText.contains(expected), "Slay refusal observation omits " + expected);
            }
        }
        for (String passage : List.of(slayRow, conclusion, markdown)) {
            for (String expected : List.of("minecraft:zombie", "reference_type: entity", "semantic_field: reference_key")) {
                assertTrue(passage.contains(expected), "Slay entity reference omits " + expected);
            }
        }
        assertFalse(slayRow.contains("unsupported_capability"), "Slay must pin the observed earlier refusal");
        assertInvalidProcedure(matrix, runbook, "Slay", procedure ->
                        procedure.getAsJsonArray("publication_refusal_cases").get(0).getAsJsonObject()
                                .addProperty("expected_code", "unsupported_capability"),
                "publication-refusal cases differ for Slay");
    }

    @Test
    void h1AcceptsObservedReconcileRecoveryAsWellAsByteIdenticalRetry() throws Exception {
        JsonObject matrix = JsonParser.parseString(Files.readString(MATRIX)).getAsJsonObject();
        String h1Row = Files.readString(RUNBOOK).lines().filter(line -> line.startsWith("| H1 retry |"))
                .findFirst().orElseThrow();
        String markdown = Files.readString(MATRIX_MARKDOWN).lines().filter(line -> line.startsWith("For H1,"))
                .findFirst().orElseThrow();
        for (String passage : List.of(h1Row, markdown, requiredString(findProcedure(matrix, "H1 retry"), "note"))) {
            for (String expected : List.of("byte-identical retry", "Recovery by reconcile also meets H1",
                    "two identical reconcile answers", "no resend", "one inventory removal",
                    "one terminal consumption", "observed in H1 on 2026-10-28 and accepted by D-0305")) {
                assertTrue(passage.contains(expected), "H1 recovery criteria omit " + expected);
            }
        }
    }

    @Test
    void artifactBindingRejectsCandidateAndEarlierProvenanceDrift() throws Exception {
        JsonObject matrix = JsonParser.parseString(Files.readString(MATRIX)).getAsJsonObject();
        String runbook = Files.readString(RUNBOOK);

        JsonObject wrongCandidate = deepCopy(matrix);
        wrongCandidate.getAsJsonObject("exact_artifact").addProperty("size_bytes", 38750684L);
        assertValidationFailure(() -> validateArtifactBinding(wrongCandidate, runbook),
                "exact artifact size differs");

        JsonObject wrongCandidateSha = deepCopy(matrix);
        wrongCandidateSha.getAsJsonObject("exact_artifact").addProperty("sha256", "wrong");
        assertValidationFailure(() -> validateArtifactBinding(wrongCandidateSha, runbook),
                "exact artifact SHA-256 differs");

        JsonObject missingReproducible = deepCopy(matrix);
        missingReproducible.getAsJsonObject("exact_artifact").remove("reproducible");
        assertValidationFailure(() -> validateArtifactBinding(missingReproducible, runbook),
                "row has no reproducible");

        JsonObject missing985f2b92 = deepCopy(matrix);
        missing985f2b92.getAsJsonArray("earlier_artifacts").remove(0);
        assertValidationFailure(() -> validateArtifactBinding(missing985f2b92, runbook),
                "earlier artifact count differs");

        JsonObject missingF7e86f1f = deepCopy(matrix);
        missingF7e86f1f.getAsJsonArray("earlier_artifacts").remove(1);
        assertValidationFailure(() -> validateArtifactBinding(missingF7e86f1f, runbook),
                "earlier artifact count differs");

        JsonObject missing3c703a57 = deepCopy(matrix);
        missing3c703a57.getAsJsonArray("earlier_artifacts").remove(2);
        assertValidationFailure(() -> validateArtifactBinding(missing3c703a57, runbook),
                "earlier artifact count differs");

        JsonObject relabelledEarlier = deepCopy(matrix);
        relabelledEarlier.getAsJsonArray("earlier_artifacts").get(0).getAsJsonObject()
                .addProperty("deploy_target", true);
        assertValidationFailure(() -> validateArtifactBinding(relabelledEarlier, runbook),
                "earlier artifact must not be the deploy target");

        assertValidationFailure(() -> validateArtifactBinding(matrix,
                        runbook.replace("Stop if either observed digest differs.", "Continue on mismatch.")),
                "digest-mismatch stop rule is missing");
    }

    @Test
    void unreachableScenariosRejectMissingRulesOrNonBlockingResults() throws Exception {
        JsonObject matrix = JsonParser.parseString(Files.readString(MATRIX)).getAsJsonObject();
        String runbook = Files.readString(RUNBOOK);

        JsonObject missing = deepCopy(matrix);
        missing.getAsJsonArray("unreachable_scenarios").remove(0);
        assertValidationFailure(() -> validateUnreachableScenarios(missing, runbook),
                "unreachable scenario coverage differs");

        JsonObject passed = deepCopy(matrix);
        passed.getAsJsonArray("unreachable_scenarios").get(0).getAsJsonObject()
                .addProperty("status", "passed");
        assertValidationFailure(() -> validateUnreachableScenarios(passed, runbook),
                "unreachable scenario must remain unrun, blocking: U1");

        JsonObject noRule = deepCopy(matrix);
        noRule.getAsJsonArray("unreachable_scenarios").get(0).getAsJsonObject().remove("rule");
        assertValidationFailure(() -> validateUnreachableScenarios(noRule, runbook),
                "unreachable scenario has no Rails rule: U1");

        JsonObject wrongRuntimeTime = deepCopy(matrix);
        JsonObject u3 = wrongRuntimeTime.getAsJsonArray("unreachable_scenarios").get(2).getAsJsonObject();
        u3.addProperty("scenario", requiredString(u3, "scenario")
                .replace("at request time", "at publication time"));
        assertValidationFailure(() -> validateUnreachableScenarios(wrongRuntimeTime, runbook),
                "unreachable runtime timing differs: U3");
    }

    @Test
    void x4ShapeAndRevocationOrderingRejectDrift() throws Exception {
        JsonObject matrix = JsonParser.parseString(Files.readString(MATRIX)).getAsJsonObject();
        String runbook = Files.readString(RUNBOOK);

        assertEquals("rejection-only", requiredString(findProcedure(matrix, "X4a"), "kind"));
        assertEquals("objective:action:1", requiredString(findProcedure(matrix, "X4a"), "rejection_target"));
        assertEquals(Set.of("action/event_count/at_least"),
                procedureCombinationBindings(findProcedure(matrix, "X4a")));
        assertEquals("rejection-only", requiredString(findProcedure(matrix, "X4b"), "kind"));
        assertEquals("objective:deliver:1", requiredString(findProcedure(matrix, "X4b"), "rejection_target"));
        assertEquals(Set.of("deliver/consumption/exactly"),
                procedureCombinationBindings(findProcedure(matrix, "X4b")));

        JsonObject notLast = deepCopy(matrix);
        notLast.getAsJsonObject("revocation_order").addProperty("revocations_run_last", false);
        assertValidationFailure(() -> validateRevocationOrder(notLast, runbook),
                "revocations must run last");

        JsonObject noWholeResponse = deepCopy(matrix);
        noWholeResponse.getAsJsonObject("revocation_order")
                .addProperty("offers_after_revocation", "individual refusal");
        assertValidationFailure(() -> validateRevocationOrder(noWholeResponse, runbook),
                "post-revocation offers behavior differs");
    }

    @Test
    void requiredProducerConsumerAndEvidenceFieldsCannotBeOmitted() throws Exception {
        JsonObject matrix = JsonParser.parseString(Files.readString(MATRIX)).getAsJsonObject();
        JsonObject withoutRailsMark = deepCopy(matrix);
        withoutRailsMark.getAsJsonArray("capabilities").get(0).getAsJsonObject().remove("rails_status");
        assertThrows(AssertionError.class,
                () -> validateRows(withoutRailsMark.getAsJsonArray("capabilities"), "token"));

        JsonObject withoutFamilyProducer = deepCopy(matrix);
        withoutFamilyProducer.getAsJsonArray("playbook_families").get(0).getAsJsonObject()
                .remove("producer_source");
        assertThrows(AssertionError.class,
                () -> validateRows(withoutFamilyProducer.getAsJsonArray("playbook_families"), "family"));

        JsonObject withoutSupportedEvidence = deepCopy(matrix);
        withoutSupportedEvidence.getAsJsonArray("capabilities").get(0).getAsJsonObject()
                .remove("gametest_exercises");
        assertThrows(AssertionError.class,
                () -> validateRows(withoutSupportedEvidence.getAsJsonArray("capabilities"), "token"));
    }

    private static void validateRunbookProcedures(JsonObject matrix) throws IOException {
        validateRunbookProcedures(matrix, Files.readString(RUNBOOK));
    }

    private static void validateRunbookProcedures(JsonObject matrix, String runbook) throws IOException {
        validateRunbookProcedures(matrix, runbook, RUNBOOK_PROCEDURES);
    }

    private static void validateRunbookProcedures(JsonObject matrix, String runbook,
                                                  Map<String, String> expectedProcedures) throws IOException {
        Map<String, String> capabilityStatuses = new LinkedHashMap<>();
        for (JsonElement element : matrix.getAsJsonArray("capabilities")) {
            JsonObject row = element.getAsJsonObject();
            capabilityStatuses.put(requiredString(row, "token"), requiredString(row, "status"));
        }
        assertEquals("supported-v2", capabilityStatuses.get("graph:single_token:1"),
                "entry-to-terminal procedures require the single-token graph capability");
        assertEquals("supported-v2", capabilityStatuses.get("graph:acyclic:1"),
                "entry-to-terminal procedures require the acyclic graph capability");
        assertEquals("supported-v2", capabilityStatuses.get("terminal:failure:1"),
                "failure-terminal procedure requires recorded passing evidence");

        Map<String, String> combinationStatuses = new LinkedHashMap<>();
        for (JsonElement element : matrix.getAsJsonArray("objective_combinations")) {
            JsonObject row = element.getAsJsonObject();
            String combination = requiredString(row, "objective_type") + "/"
                    + requiredString(row, "progress_policy") + "/"
                    + requiredString(row, "comparator");
            combinationStatuses.put(combination, requiredString(row, "status"));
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
        assertEquals(expectedProcedures.keySet(), procedures.keySet(),
                "C01-C05, H1-H3, X1-X7 and family procedure coverage differs");

        for (Map.Entry<String, JsonObject> entry : procedures.entrySet()) {
            String id = entry.getKey();
            JsonObject procedure = entry.getValue();
            String kind = requiredString(procedure, "kind");
            assertEquals(expectedProcedures.get(id), kind, "unexpected procedure kind for " + id);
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

            if (executableV2) {
                Set<String> bindings = procedureCombinationBindings(procedure);
                boolean objectiveFree = optionalBoolean(procedure, "objective_free");
                assertTrue(objectiveFree ^ !bindings.isEmpty(),
                        "v2 procedure must declare combinations or objective_free, but not both: " + id);
                if (objectiveFree) {
                    assertFalse(optionalString(procedure, "objective_free_reason").isBlank(),
                            "objective-free v2 procedure has no reason: " + id);
                }
                for (String binding : bindings) {
                    assertTrue(combinationStatuses.containsKey(binding),
                            "v2 procedure names an unknown combination: " + id + " -> " + binding);
                    assertEquals("supported-v2", combinationStatuses.get(binding),
                            "v2 procedure depends on a combination that is not supported-v2: "
                                    + id + " -> " + binding);
                    assertTrue(required.containsAll(impliedCapabilities(binding)),
                            "v2 procedure is missing capabilities implied by " + binding + ": " + id);
                }
                Set<String> exercises = requiredStringSet(procedure, "procedure_exercises");
                assertTrue(PROCEDURE_EXERCISES.containsAll(exercises),
                        "v2 procedure declares an unknown exercise: " + id + " -> " + exercises);
                assertExerciseBindings(id, bindings, exercises);
                if (kind.equals("rejection-only")) {
                    String rejectionKind = requiredString(procedure, "rejection_kind");
                    assertTrue(Set.of("absent", "revoked").contains(rejectionKind),
                            "rejection-only procedure has an unknown rejection_kind: " + id);
                    String rejectionTarget = requiredString(procedure, "rejection_target");
                    if (rejectionKind.equals("revoked")) {
                        assertTrue(capabilityStatuses.containsKey(rejectionTarget),
                                "revoked target is not a known D-0077 token: " + id + " -> " + rejectionTarget);
                        assertEquals("supported-v2", capabilityStatuses.get(rejectionTarget),
                                "revoked target was not enabled before revocation: " + id + " -> " + rejectionTarget);
                        assertTrue(required.contains(rejectionTarget),
                                "revoked target is outside the pinned quest's required capabilities: "
                                        + id + " -> " + rejectionTarget);
                    }
                }
                if (exercises.contains("terminal-success")) {
                    assertTrue(required.contains("terminal:success:1"),
                            "terminal-success procedure omits terminal:success:1: " + id);
                }
                if (exercises.contains("terminal-failure")) {
                    assertTrue(required.contains("terminal:failure:1"),
                            "terminal-failure procedure omits terminal:failure:1: " + id);
                }
                if (exercises.contains("delivery")) {
                    assertTrue(required.contains("reward:item:1"),
                            "reward/refund procedure omits reward:item:1: " + id);
                }
            } else if (kind.equals("publication-refusal")) {
                validatePublicationRefusalProcedure(procedure);
            } else if (kind.equals("authoring-refusal")) {
                validateAuthoringRefusalProcedure(procedure);
            } else if (kind.equals("historical-v1")) {
                assertTrue(procedureCombinationBindings(procedure).isEmpty()
                                && !optionalBoolean(procedure, "objective_free"),
                        "historical-v1 procedure must not declare a v2 binding: " + id);
            }

            String runbookRow = runbook.lines().filter(line -> line.startsWith("| " + id + " |")).findFirst()
                    .orElseThrow(() -> new AssertionError("runbook procedure row is missing: " + id));
            assertTrue(runbookRow.endsWith("| unrun, blocking |"),
                    "procedure must retain its unrun live result: " + id);
            if (executableV2) {
                Set<String> exercises = requiredStringSet(procedure, "procedure_exercises");
                assertEquals(exercises, runbookExerciseLabel(runbookRow, id),
                        "runbook exercise label differs from JSON: " + id);
                assertObjectiveExerciseTextMatches(id, runbookRow, exercises);
                if (kind.equals("rejection-only")) {
                    String rejectionTarget = requiredString(procedure, "rejection_target");
                    assertTrue(runbookRow.contains("`" + rejectionTarget + "`"),
                            "runbook rejection row does not name its JSON target: " + id);
                }
            }
            if (kind.equals("no-procedure")) {
                assertTrue(runbookRow.toLowerCase().contains("no staging procedure is claimed"),
                        "blocked or unsupported row claims a procedure: " + id);
            } else if (kind.equals("publication-refusal")) {
                assertTrue(runbookRow.contains("Publication-refusal")
                                && runbookRow.contains("no runtime exercise"),
                        "publication-refusal row claims runtime evidence: " + id);
                for (JsonElement refusalElement : procedure.getAsJsonArray("publication_refusal_cases")) {
                    JsonObject refusal = refusalElement.getAsJsonObject();
                    assertTrue(runbookRow.contains("`" + requiredString(refusal, "required_token") + "`")
                                    && runbookRow.contains("`" + requiredString(refusal, "expected_code") + "`"),
                            "runbook publication refusal differs from JSON: " + id);
                }
            } else if (kind.equals("authoring-refusal")) {
                assertTrue(runbookRow.contains("Authoring-refusal")
                                && runbookRow.contains("no runtime exercise"),
                        "authoring-refusal row claims runtime evidence: " + id);
                for (JsonElement refusalElement : procedure.getAsJsonArray("authoring_refusal_cases")) {
                    JsonObject refusal = refusalElement.getAsJsonObject();
                    assertTrue(runbookRow.contains("`" + requiredString(refusal, "attempted_objective_type") + "`")
                                    && runbookRow.contains("`" + requiredString(refusal, "error_field") + "`")
                                    && runbookRow.contains("`" + requiredString(refusal, "expected_code") + "`"),
                            "runbook authoring refusal differs from JSON: " + id);
                }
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

            String declaredCombination = optionalString(procedure, "combination");
            if (!declaredCombination.isBlank() && id.matches("C\\d+")) {
                String combinationStatus = combinationStatuses.get(declaredCombination);
                assertNotNull(combinationStatus, "combination row names an unknown combination: " + id);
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
                    assertTrue(kind.equals("publication-refusal") || kind.equals("authoring-refusal"),
                            "unsupported family lacks its boundary-refusal check: " + family);
                }
            }
        }

        assertTrue(requiredStringSet(procedures.get("X7"), "required_capabilities").contains("terminal:failure:1"),
                "X7 must declare the supported failure terminal");
        assertTrue(requiredStringSet(procedures.get("X7"), "procedure_exercises").contains("terminal-failure"),
                "X7 must exercise the failure terminal");
        assertTrue(requiredStringSet(procedures.get("X5"), "required_capabilities")
                        .containsAll(Set.of("group:all:1", "group:any:1", "group:sequence:1")),
                "X5 must declare all three supported group compositions");
        String x5 = runbook.lines().filter(line -> line.startsWith("| X5 |")).findFirst().orElseThrow();
        assertFalse(x5.contains("`sequence` is blocked") || x5.contains("required counts"),
                "X5 must support sequence without claiming count groups");
        assertTrue(x5.contains("`sequence` groups")
                        && x5.contains("Count groups are outside the D-0077 enabled set"),
                "X5 must include sequence and keep count groups outside scope");
    }

    private static void validatePublicationRefusalProcedure(JsonObject procedure) {
        String id = requiredString(procedure, "row");
        for (String forbidden : List.of("procedure_exercises", "combination", "combinations",
                "objective_free", "objective_free_reason", "rejection_kind", "rejection_target",
                "authoring_refusal_cases")) {
            assertFalse(procedure.has(forbidden),
                    "publication-refusal row declares a runtime field: " + id + " -> " + forbidden);
        }
        assertEquals(NOTHING_CREATED, requiredStringSet(procedure, "proves_absent"),
                "publication-refusal row must prove nothing was created: " + id);

        JsonArray cases = procedure.getAsJsonArray("publication_refusal_cases");
        assertNotNull(cases, "publication-refusal row has no cases: " + id);
        assertFalse(cases.isEmpty(), "publication-refusal row has no cases: " + id);
        Map<String, String> codes = new LinkedHashMap<>();
        Map<String, String> tokens = new LinkedHashMap<>();
        for (JsonElement element : cases) {
            JsonObject refusal = element.getAsJsonObject();
            String caseName = requiredString(refusal, "case");
            assertTrue(codes.put(caseName, requiredString(refusal, "expected_code")) == null,
                    "duplicate publication-refusal case: " + id + " -> " + caseName);
            tokens.put(caseName, requiredString(refusal, "required_token"));
        }
        assertEquals(PUBLICATION_REFUSAL_CASES.get(id), codes,
                "publication-refusal cases differ for " + id);
        assertEquals(PUBLICATION_REFUSAL_TOKENS.get(id), tokens,
                "publication-refusal tokens differ for " + id);
        String familyObjective = DEFERRED_FAMILY_OBJECTIVE_TYPES.get(id);
        if (familyObjective != null) {
            assertEquals(familyObjective, requiredString(procedure, "representative_objective_type"),
                    "deferred family objective type differs: " + id);
        } else {
            assertFalse(procedure.has("representative_objective_type"),
                    "X3 must not claim a deferred family objective type");
        }
    }

    private static void validateAuthoringRefusalProcedure(JsonObject procedure) {
        String id = requiredString(procedure, "row");
        for (String forbidden : List.of("procedure_exercises", "combination", "combinations",
                "objective_free", "objective_free_reason", "rejection_kind", "rejection_target",
                "publication_refusal_cases")) {
            assertFalse(procedure.has(forbidden),
                    "authoring-refusal row declares a runtime field: " + id + " -> " + forbidden);
        }
        assertEquals(AUTHORING_NOTHING_CREATED, requiredStringSet(procedure, "proves_absent"),
                "authoring-refusal row must prove nothing was created: " + id);

        JsonArray cases = procedure.getAsJsonArray("authoring_refusal_cases");
        assertNotNull(cases, "authoring-refusal row has no cases: " + id);
        assertFalse(cases.isEmpty(), "authoring-refusal row has no cases: " + id);
        Map<String, String> codes = new LinkedHashMap<>();
        Map<String, String> fields = new LinkedHashMap<>();
        Map<String, String> objectiveTypes = new LinkedHashMap<>();
        for (JsonElement element : cases) {
            JsonObject refusal = element.getAsJsonObject();
            String caseName = requiredString(refusal, "case");
            assertTrue(codes.put(caseName, requiredString(refusal, "expected_code")) == null,
                    "duplicate authoring-refusal case: " + id + " -> " + caseName);
            fields.put(caseName, requiredString(refusal, "error_field"));
            objectiveTypes.put(caseName, requiredString(refusal, "attempted_objective_type"));
        }
        assertEquals(AUTHORING_REFUSAL_CASES.get(id), codes,
                "authoring-refusal cases differ for " + id);
        assertEquals(AUTHORING_REFUSAL_FIELDS.get(id), fields,
                "authoring-refusal fields differ for " + id);
        String familyObjective = DEFERRED_FAMILY_OBJECTIVE_TYPES.get(id);
        assertNotNull(familyObjective, "authoring-refusal row is not a deferred family: " + id);
        assertEquals(Map.of("unsupported_objective_type", familyObjective), objectiveTypes,
                "authoring-refusal objective types differ for " + id);
        assertEquals(familyObjective, requiredString(procedure, "representative_objective_type"),
                "deferred family objective type differs: " + id);
    }

    private static void assertInvalidProcedure(JsonObject matrix, String runbook, String row,
                                               Consumer<JsonObject> mutation) {
        JsonObject changed = deepCopy(matrix);
        JsonObject procedure = findProcedure(changed, row);
        mutation.accept(procedure);
        assertThrows(AssertionError.class, () -> validateRunbookProcedures(changed, runbook),
                "invalid in-memory procedure mutation was accepted: " + row);
    }

    private static void assertInvalidProcedure(JsonObject matrix, String runbook, String row,
                                               Consumer<JsonObject> mutation, String expectedMessage) {
        JsonObject changed = deepCopy(matrix);
        JsonObject procedure = findProcedure(changed, row);
        mutation.accept(procedure);
        assertValidationFailure(() -> validateRunbookProcedures(changed, runbook), expectedMessage);
    }

    private static void assertValidationFailure(ThrowingRunnable validation, String expectedMessage) {
        AssertionError failure = assertThrows(AssertionError.class, validation::run,
                "invalid in-memory procedure mutation was accepted");
        assertTrue(failure.getMessage() != null && failure.getMessage().contains(expectedMessage),
                "wrong validation failure; expected '" + expectedMessage + "' but was '" + failure.getMessage() + "'");
    }

    @FunctionalInterface
    private interface ThrowingRunnable {
        void run() throws Exception;
    }

    private static JsonObject findProcedure(JsonObject matrix, String id) {
        JsonObject procedure = findOptionalProcedure(matrix, id);
        if (procedure != null) return procedure;
        throw new AssertionError("runbook procedure is missing: " + id);
    }

    private static JsonObject findOptionalProcedure(JsonObject matrix, String id) {
        for (JsonElement element : matrix.getAsJsonArray("runbook_procedures")) {
            JsonObject procedure = element.getAsJsonObject();
            if (id.equals(optionalString(procedure, "row"))) return procedure;
        }
        return null;
    }

    private static void removeProcedure(JsonObject matrix, String id) {
        JsonArray procedures = matrix.getAsJsonArray("runbook_procedures");
        for (int index = procedures.size() - 1; index >= 0; index--) {
            if (id.equals(optionalString(procedures.get(index).getAsJsonObject(), "row"))) {
                procedures.remove(index);
            }
        }
    }

    private static JsonObject deepCopy(JsonObject matrix) {
        return JsonParser.parseString(matrix.toString()).getAsJsonObject();
    }

    private static void assertExerciseBindings(String id, Set<String> bindings, Set<String> exercises) {
        for (String[] pair : List.of(
                new String[] {"action", "observation"},
                new String[] {"deliver", "hand-in"},
                new String[] {"skill_attainment", "skill-gain"})) {
            boolean hasBinding = bindings.stream().anyMatch(binding -> binding.startsWith(pair[0] + "/"));
            boolean hasExercise = exercises.contains(pair[1]);
            assertEquals(hasBinding, hasExercise,
                    "objective binding and procedure exercise disagree for " + id + ": " + pair[0]);
        }
    }

    private static Set<String> runbookExerciseLabel(String runbookRow, String id) {
        var matcher = Pattern.compile("Exercises: ([a-z-]+(?:, [a-z-]+)*)\\.").matcher(runbookRow);
        assertTrue(matcher.find(), "v2 runbook row has no parseable Exercises label: " + id);
        String[] declared = matcher.group(1).split(", ");
        Set<String> exercises = new HashSet<>(List.of(declared));
        assertEquals(exercises.size(), declared.length, "runbook Exercises label contains duplicates: " + id);
        assertFalse(matcher.find(), "v2 runbook row has more than one Exercises label: " + id);
        return exercises;
    }

    private static void assertObjectiveExerciseTextMatches(String id, String runbookRow, Set<String> exercises) {
        String instructionText = runbookRow.replaceFirst(
                "\\*\\*Exercises: [a-z-]+(?:, [a-z-]+)*\\.\\*\\*", "").toLowerCase();
        Map<String, Pattern> mentions = Map.of(
                "observation", Pattern.compile("\\bobservations?\\b"),
                "hand-in", Pattern.compile("\\bhand-ins?\\b"),
                "skill-gain", Pattern.compile("\\bskill gains?\\b"));
        for (String phrase : NEGATED_OBJECTIVE_EXERCISE_PHRASES.getOrDefault(id, List.of())) {
            instructionText = instructionText.replace(phrase, "");
        }
        for (Map.Entry<String, Pattern> mention : mentions.entrySet()) {
            if (mention.getValue().matcher(instructionText).find()
                    && !exercises.contains(mention.getKey())) {
                throw new AssertionError("runbook text names undeclared " + mention.getKey() + " exercise: " + id);
            }
        }
    }

    private static Set<String> procedureCombinationBindings(JsonObject procedure) {
        Set<String> bindings = new HashSet<>();
        String singleBinding = optionalString(procedure, "combination");
        if (!singleBinding.isBlank()) bindings.add(singleBinding);
        JsonArray multipleBindings = procedure.getAsJsonArray("combinations");
        if (multipleBindings != null) {
            for (JsonElement element : multipleBindings) {
                String binding = element.getAsString();
                assertFalse(binding.isBlank(),
                        "blank combination binding in " + requiredString(procedure, "row"));
                assertTrue(bindings.add(binding),
                        "duplicate combination binding in " + requiredString(procedure, "row") + ": " + binding);
            }
        }
        return bindings;
    }

    private static Set<String> impliedCapabilities(String combination) {
        String[] parts = combination.split("/", -1);
        assertEquals(3, parts.length, "invalid combination binding: " + combination);
        Set<String> implied = new HashSet<>(Set.of(
                "schema:1", "contract:2", "graph:single_token:1", "graph:acyclic:1",
                "quantity:target_set:1", "objective:" + parts[0] + ":1",
                "progress:" + parts[1] + ":1", "comparator:" + parts[2] + ":1"));
        switch (parts[0]) {
            case "action" -> implied.add("reference:action:1");
            case "deliver" -> implied.addAll(Set.of("reference:item:1", "reference:npc:1"));
            case "skill_attainment" -> implied.add("reference:skill:1");
            default -> throw new AssertionError("unknown objective type in combination binding: " + combination);
        }
        return implied;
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
            if (keyField.equals("token")) {
                assertEquals(CAPABILITY_RAILS_MARKS.get(key), requiredString(row, "rails_status"),
                        "questv2-m16-126b capability mark differs for " + key);
            } else if (keyField.equals("family")) {
                String producerSource = requiredString(row, "producer_source");
                assertTrue(producerSource.contains("No Rails 126b row")
                                && producerSource.contains("ULTIMACRAFT_QUEST_PLATFORM_PLAYBOOK.md line 426"),
                        "family producer source is not the playbook family list at line 426: " + key);
            }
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
            assertFalse(row.has("blocking_decision"), "supported row retains a blocking_decision: " + key);
            assertSourceReference(row, "unit_test", ROOT.resolve("src/test/java"), key);
            assertSourceReference(row, "gametest", ROOT.resolve("src/main/java"), key);
            assertFalse(requiredString(row, "unit_exercises").isBlank(),
                    "supported row does not say what its unit test exercises: " + key);
            assertFalse(requiredString(row, "gametest_exercises").isBlank(),
                    "supported row does not say what its GameTest exercises: " + key);
        }
        if (status.equals("unsupported")) {
            assertFalse(requiredString(row, "note").isBlank(),
                    "unsupported row has no reason: " + key);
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

    private static void validateArtifactBinding(JsonObject matrix, String runbook) {
        assertEquals(3, matrix.get("schema_version").getAsInt(), "matrix schema version differs");
        JsonObject exact = matrix.getAsJsonObject("exact_artifact");
        assertNotNull(exact, "exact artifact binding is missing");
        assertEquals("9f708a30f60a01e07343b5a3d562c0fd7a122e15", requiredString(exact, "commit"),
                "exact artifact commit differs");
        assertEquals("patch-19", requiredString(exact, "branch"), "exact artifact branch differs");
        assertEquals("questv2-m17-213b", requiredString(exact, "after_task"),
                "exact artifact predecessor differs");
        assertEquals("britannia_mod-0.1.9-all.jar", requiredString(exact, "file"),
                "exact artifact file differs");
        assertEquals(38750683L, exact.get("size_bytes").getAsLong(), "exact artifact size differs");
        assertEquals("87e5a475be26b4d3274543a101a4e16ac97187e2bfbf46610a9a66b1cfb33fad",
                requiredString(exact, "sha256"), "exact artifact SHA-256 differs");
        assertEquals("operator on the host", requiredString(exact, "built_by"),
                "exact artifact builder differs");
        assertFalse(requiredBoolean(exact, "reproducible"), "exact artifact must remain non-reproducible");
        assertTrue(requiredString(exact, "release_status")
                        .contains("owner-selected staging acceptance baseline for questv2-m16-208"),
                "exact artifact is not identified as the owner-selected staging acceptance baseline");
        assertTrue(requiredString(exact, "release_status").contains("not an approved production release"),
                "exact artifact is mislabelled as a production release");
        assertEquals("Contains prerequisite:success:1; which capability rows are run against this baseline is the owner's decision.",
                requiredString(exact, "scope"), "exact artifact scope differs");

        JsonArray earlierArtifacts = matrix.getAsJsonArray("earlier_artifacts");
        assertNotNull(earlierArtifacts, "earlier artifact provenance is missing");
        assertEquals(3, earlierArtifacts.size(), "earlier artifact count differs");

        JsonObject artifact985f2b92 = earlierArtifacts.get(0).getAsJsonObject();
        assertEquals("985f2b92e4a506053edb99bdcd52b2f2f063dfc8", requiredString(artifact985f2b92, "commit"),
                "985f2b92 artifact commit differs");
        assertEquals("patch-19", requiredString(artifact985f2b92, "branch"),
                "985f2b92 artifact branch differs");
        assertEquals("questv2-m16-140", requiredString(artifact985f2b92, "after_task"),
                "985f2b92 artifact provenance differs");
        assertEquals("britannia_mod-0.1.9-all.jar", requiredString(artifact985f2b92, "file"),
                "985f2b92 artifact file differs");
        assertEquals(37973387L, artifact985f2b92.get("size_bytes").getAsLong(),
                "985f2b92 artifact size differs");
        assertEquals("e298efaafd4898b728c4b57bb316fe74ca6721a37360cc35e3113a6e3e97362a",
                requiredString(artifact985f2b92, "sha256"), "985f2b92 artifact SHA-256 differs");
        assertEquals("operator on the host", requiredString(artifact985f2b92, "built_by"),
                "985f2b92 artifact builder differs");
        assertFalse(requiredBoolean(artifact985f2b92, "reproducible"),
                "985f2b92 artifact must remain non-reproducible");
        assertEquals("owner-selected staging acceptance baseline for questv2-m16-208; not an approved production release",
                requiredString(artifact985f2b92, "release_status"), "985f2b92 artifact release status differs");
        assertEquals("Historical M16 live-acceptance binding only; this artifact predates and does not contain prerequisite:success:1.",
                requiredString(artifact985f2b92, "scope"), "985f2b92 artifact scope differs");

        JsonObject f7e86f1f = earlierArtifacts.get(1).getAsJsonObject();
        assertEquals("f7e86f1f3e9ab3405fd36b0847b0013d84ac6485", requiredString(f7e86f1f, "commit"),
                "f7e86f1f artifact commit differs");
        assertEquals("patch-19", requiredString(f7e86f1f, "branch"),
                "f7e86f1f artifact branch differs");
        assertEquals("questv2-m16-134", requiredString(f7e86f1f, "after_task"),
                "f7e86f1f artifact provenance differs");
        assertEquals("britannia_mod-0.1.8c-all.jar", requiredString(f7e86f1f, "file"),
                "f7e86f1f artifact file differs");
        assertEquals(36348474L, f7e86f1f.get("size_bytes").getAsLong(),
                "f7e86f1f artifact size differs");
        assertEquals("82ddbd27cf5c541df41f9a3c48af7c07f0a28e0cb5540bd8cc32bfc8cb3591cb",
                requiredString(f7e86f1f, "sha256"), "f7e86f1f artifact SHA-256 differs");
        assertEquals("operator on the host", requiredString(f7e86f1f, "built_by"),
                "f7e86f1f artifact builder differs");
        assertFalse(requiredBoolean(f7e86f1f, "reproducible"),
                "f7e86f1f artifact must remain non-reproducible");
        assertEquals("staging candidate; not an approved production release",
                requiredString(f7e86f1f, "release_status"), "f7e86f1f artifact release status differs");

        JsonObject artifact3c703a57 = earlierArtifacts.get(2).getAsJsonObject();
        assertEquals("3c703a578dd6a4dada9feeef49e6076e3c6a7b46", requiredString(artifact3c703a57, "commit"),
                "3c703a57 artifact commit differs");
        assertEquals("questv2-m16-132a", requiredString(artifact3c703a57, "after_task"),
                "3c703a57 artifact provenance differs");
        assertEquals("britannia_mod-0.1.8c-all.jar", requiredString(artifact3c703a57, "file"),
                "3c703a57 artifact file differs");
        assertEquals(36348472L, artifact3c703a57.get("size_bytes").getAsLong(),
                "3c703a57 artifact size differs");
        assertEquals("57f344bcdae06c91595638dec055fc76a423b1f2df96941822d719fce2c5a964",
                requiredString(artifact3c703a57, "sha256"), "3c703a57 artifact SHA-256 differs");
        for (JsonElement element : earlierArtifacts) {
            JsonObject earlier = element.getAsJsonObject();
            assertTrue(requiredBoolean(earlier, "preserved"), "earlier artifact must remain preserved");
            assertFalse(requiredBoolean(earlier, "deploy_target"),
                    "earlier artifact must not be the deploy target");
        }

        assertTrue(runbook.contains("Stop if either observed digest differs."),
                "digest-mismatch stop rule is missing");
        for (String value : List.of(requiredString(exact, "commit"), requiredString(exact, "file"),
                "38,750,683", requiredString(exact, "sha256"), requiredString(artifact985f2b92, "commit"),
                requiredString(artifact985f2b92, "file"), "37,973,387", requiredString(artifact985f2b92, "sha256"),
                requiredString(f7e86f1f, "commit"),
                requiredString(f7e86f1f, "file"), "36,348,474", requiredString(f7e86f1f, "sha256"),
                requiredString(artifact3c703a57, "commit"), requiredString(artifact3c703a57, "file"),
                "36,348,472", requiredString(artifact3c703a57, "sha256"))) {
            assertTrue(runbook.contains(value), "runbook artifact binding is missing: " + value);
        }
    }

    private static void validateUnreachableScenarios(JsonObject matrix, String runbook) {
        JsonArray rows = matrix.getAsJsonArray("unreachable_scenarios");
        assertNotNull(rows, "unreachable scenarios are missing");
        Set<String> ids = new HashSet<>();
        for (JsonElement element : rows) {
            JsonObject row = element.getAsJsonObject();
            String id = requiredString(row, "id");
            assertTrue(ids.add(id), "duplicate unreachable scenario: " + id);
            assertFalse(optionalString(row, "scenario").isBlank(),
                    "unreachable scenario has no description: " + id);
            assertFalse(optionalString(row, "rule").isBlank(),
                    "unreachable scenario has no Rails rule: " + id);
            assertEquals("unrun, blocking", optionalString(row, "status"),
                    "unreachable scenario must remain unrun, blocking: " + id);
            String runbookRow = runbook.lines().filter(line -> line.startsWith("| " + id + " |"))
                    .findFirst().orElseThrow(() -> new AssertionError(
                            "runbook unreachable scenario is missing: " + id));
            assertTrue(runbookRow.endsWith("| unrun, blocking |"),
                    "runbook unreachable scenario must remain unrun, blocking: " + id);
            if (Set.of("U3", "U4", "U5").contains(id)) {
                String scenario = requiredString(row, "scenario");
                assertTrue(scenario.contains("effective capabilities at request time")
                                && scenario.contains("present at publication")
                                && scenario.contains("later revoked through D-0104 into X4")
                                && !scenario.contains("absent from its pinned shard capability evidence row at publication time")
                                && runbookRow.contains("effective capabilities at request time")
                                && runbookRow.contains("present at publication")
                                && runbookRow.contains("later revoked through D-0104 into X4"),
                        "unreachable runtime timing differs: " + id);
            }
        }
        assertEquals(UNREACHABLE_SCENARIOS, ids, "unreachable scenario coverage differs");
        assertTrue(runbook.contains("none is passed, waived, or covered by a publication refusal"),
                "unreachable scenarios are not explicitly blocking");
        assertTrue(runbook.contains("Publication refusal proves only the publication boundary."),
                "publication refusal is counted as runtime evidence");
    }

    private static void validateRevocationOrder(JsonObject matrix, String runbook) {
        JsonObject order = matrix.getAsJsonObject("revocation_order");
        assertNotNull(order, "revocation order is missing");
        JsonArray accepted = order.getAsJsonArray("runs_accepted_before_first_revocation");
        assertNotNull(accepted, "pre-revocation run list is missing");
        assertEquals(List.of("X4a", "X4b"), accepted.asList().stream().map(JsonElement::getAsString).toList(),
                "X4 runs must be accepted before the first revocation");
        assertTrue(optionalBoolean(order, "separate_evidence_rows"),
                "X4 scenarios must use separate evidence rows");
        assertTrue(optionalBoolean(order, "revocations_run_last"), "revocations must run last");
        assertEquals("whole-response 422 unsupported_capability",
                requiredString(order, "offers_after_revocation"),
                "post-revocation offers behavior differs");
        assertTrue(runbook.contains("Complete every non-revocation procedure on the shard before the first revocation")
                        && runbook.contains("accept the X4a and X4b runs")
                        && runbook.contains("whole-response 422 `unsupported_capability`"),
                "runbook revocation ordering is not executable");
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
        for (String counts : List.of("| Tokens | 28 | 0 | 1 |", "| Families | 4 | 0 | 4 |",
                "| Combinations | 5 | 0 | 22 |")) {
            assertTrue(markdown.lines().anyMatch(counts::equals), "Markdown counts differ: " + counts);
        }

        for (JsonElement element : matrix.getAsJsonArray("capabilities")) {
            JsonObject row = element.getAsJsonObject();
            assertTrue(markdown.lines().anyMatch(line -> line.startsWith("| `" + requiredString(row, "token")
                            + "` | " + requiredString(row, "rails_status") + " | "
                            + requiredString(row, "status") + " |")),
                    "Markdown capability mark differs for " + requiredString(row, "token"));
        }
        for (JsonElement element : matrix.getAsJsonArray("playbook_families")) {
            JsonObject row = element.getAsJsonObject();
            String family = requiredString(row, "family");
            String status = requiredString(row, "status");
            String producerSource = requiredString(row, "producer_source");
            assertTrue(markdown.lines().anyMatch(line -> line.startsWith(
                            "| " + family + " | " + producerSource + " | " + status + " |")),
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
        assertEquals(Map.of("C01", "supported-v2", "C02", "supported-v2", "C03", "supported-v2",
                "C04", "supported-v2", "C05", "supported-v2"), liveRows,
                "runbook combination marks differ from the audited evidence result");
    }

    private static void assertStatusCounts(JsonArray rows, Map<String, Integer> expected) {
        Map<String, Integer> actual = new LinkedHashMap<>();
        for (JsonElement element : rows) {
            String status = requiredString(element.getAsJsonObject(), "status");
            actual.merge(status, 1, Integer::sum);
        }
        expected.keySet().forEach(status -> actual.putIfAbsent(status, 0));
        assertEquals(expected, actual, "matrix support-label counts changed");
    }

    private static void collectBlockedRows(JsonArray rows, String keyField, Set<String> blockedRows) {
        for (JsonElement element : rows) {
            JsonObject row = element.getAsJsonObject();
            if (requiredString(row, "status").equals("blocked")) {
                blockedRows.add(requiredString(row, keyField));
            }
        }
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

    private static boolean optionalBoolean(JsonObject row, String field) {
        JsonElement value = row.get(field);
        return value != null && !value.isJsonNull() && value.getAsBoolean();
    }

    private static boolean requiredBoolean(JsonObject row, String field) {
        JsonElement value = row.get(field);
        assertNotNull(value, "row has no " + field);
        assertTrue(value.isJsonPrimitive() && value.getAsJsonPrimitive().isBoolean(),
                "row has non-boolean " + field);
        return value.getAsBoolean();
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
