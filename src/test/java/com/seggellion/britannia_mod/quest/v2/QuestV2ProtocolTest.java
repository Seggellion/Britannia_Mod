package com.seggellion.britannia_mod.quest.v2;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class QuestV2ProtocolTest {
    @Test
    void revisionSixPrerequisiteUnmetFixtureIsAnExactTerminalAcceptanceRefusal() throws Exception {
        JsonObject unmet;
        try (var input = QuestV2ProtocolTest.class.getClassLoader()
                .getResourceAsStream("quest_platform_contract/v2-r6/prerequisite_acceptance.json")) {
            assertNotNull(input);
            unmet = JsonParser.parseString(new String(input.readAllBytes(), StandardCharsets.UTF_8))
                    .getAsJsonObject().getAsJsonObject("unmet");
        }

        JsonObject request = unmet.getAsJsonObject("request");
        JsonObject response = unmet.getAsJsonObject("response");
        int status = unmet.get("http_status").getAsInt();
        QuestV2Protocol.TerminalAnswer answer = QuestV2Protocol.terminalAnswer(
                QuestV2QueueStore.Kind.ACCEPTANCE, bytes(request), status, bytes(response));

        assertFalse(answer.success());
        assertEquals("prerequisite_unmet", answer.reason());
        assertNull(answer.runPublicId());

        for (int wrongStatus : List.of(200, 400, 404, 410, 422)) {
            assertThrows(IllegalArgumentException.class, () -> QuestV2Protocol.terminalAnswer(
                    QuestV2QueueStore.Kind.ACCEPTANCE, bytes(request), wrongStatus, bytes(response)),
                    "prerequisite_unmet must be closed to its fixture's 409 status");
        }
        JsonObject undefined = response.deepCopy();
        undefined.addProperty("reason", "undefined_acceptance_reason");
        assertThrows(IllegalArgumentException.class, () -> QuestV2Protocol.terminalAnswer(
                QuestV2QueueStore.Kind.ACCEPTANCE, bytes(request), 409, bytes(undefined)),
                "an undefined 409 reason must remain malformed");
    }

    /** Commands share the contract 3.4 envelope: no run_revision when Rails could not identify the run. */
    @Test
    void commandRefusalMayOmitTheRevisionButNeverTheRun() {
        byte[] request = ("{\"contract_version\":2,\"run_public_id\":\"40000000-0000-4000-8000-000000000001\","
                + "\"command_replay_identity\":\"80000000-0000-4000-8000-000000000001\","
                + "\"request_uuid\":\"90000000-0000-4000-8000-000000000001\",\"expected_revision\":3,"
                + "\"command\":{\"kind\":\"abandon\"}}").getBytes(StandardCharsets.UTF_8);
        JsonObject refusal = JsonParser.parseString("{\"contract_version\":2,"
                + "\"run_public_id\":\"40000000-0000-4000-8000-000000000001\","
                + "\"request_uuid\":\"90000000-0000-4000-8000-000000000001\",\"result\":\"refused\","
                + "\"reason\":\"not_found\"}").getAsJsonObject();
        QuestV2Protocol.TerminalAnswer answer = QuestV2Protocol.terminalAnswer(
                QuestV2QueueStore.Kind.COMMAND, request, 404, bytes(refusal));
        assertFalse(answer.success());
        assertEquals("not_found", answer.reason());

        JsonObject negative = refusal.deepCopy();
        negative.addProperty("run_revision", -1);
        JsonObject orphanRevision = refusal.deepCopy();
        orphanRevision.remove("run_public_id");
        orphanRevision.addProperty("run_revision", 3);
        JsonObject missingRun = refusal.deepCopy();
        missingRun.remove("run_public_id");
        JsonObject anotherRun = refusal.deepCopy();
        anotherRun.addProperty("run_public_id", "40000000-0000-4000-8000-000000000002");
        for (JsonObject malformed : List.of(negative, orphanRevision, missingRun, anotherRun)) {
            assertThrows(IllegalArgumentException.class, () -> QuestV2Protocol.terminalAnswer(
                    QuestV2QueueStore.Kind.COMMAND, request, 404, bytes(malformed)), malformed.toString());
        }
    }

    @Test
    void genericNotFoundAcceptanceRefusalCoversUnmetPrerequisiteWithoutClientClaims() {
        JsonObject request = new JsonObject();
        request.addProperty("contract_version", 2);
        request.addProperty("player_uuid", "11111111-1111-4111-8111-111111111111");
        request.addProperty("quest_definition_public_id", "20000000-0000-4000-8000-000000000001");
        request.addProperty("acceptance_replay_identity", "80000000-0000-4000-8000-000000000001");
        JsonObject refusal = new JsonObject();
        refusal.addProperty("contract_version", 2);
        refusal.addProperty("result", "refused");
        refusal.addProperty("reason", "not_found");

        QuestV2Protocol.TerminalAnswer answer = QuestV2Protocol.terminalAnswer(
                QuestV2QueueStore.Kind.ACCEPTANCE, bytes(request), 404, bytes(refusal));
        assertFalse(answer.success());
        assertEquals("not_found", answer.reason());

        JsonObject claimed = request.deepCopy();
        claimed.addProperty("prerequisite:success:1", true);
        assertThrows(IllegalArgumentException.class, () -> QuestV2Protocol.terminalAnswer(
                QuestV2QueueStore.Kind.ACCEPTANCE, bytes(claimed), 404, bytes(refusal)),
                "a client-supplied prerequisite claim must not enter the server acceptance contract");

        QuestV2Protocol.TerminalAnswer accepted = QuestV2Protocol.terminalAnswer(
                QuestV2QueueStore.Kind.ACCEPTANCE, bytes(request), 200,
                QuestV2TestJson.accepted(bytes(request)).getBytes(StandardCharsets.UTF_8));
        assertTrue(accepted.success(), "the same fixture offer remains acceptable after its prerequisite is met");
    }

    @Test
    void projectionSerializerCarriesOnlyTheReleasedAllowlistedPaths() {
        QuestV2Models.Projection projection = QuestV2TestJson.projection(false);
        JsonObject root = JsonParser.parseString(text(QuestV2Protocol.clientJournal(List.of(projection)))).getAsJsonObject();
        assertEquals(Set.of("contract_version", "runs"), root.keySet());
        JsonObject value = root.getAsJsonArray("runs").get(0).getAsJsonObject();
        assertEquals(Set.of("contract_version", "run", "current_position"), value.keySet());
        assertEquals(Set.of("public_id", "revision", "status", "outcome", "quest_definition_public_id",
                "quest_version_public_id", "quest_publication_public_id", "quest_title", "quest_summary"),
                value.getAsJsonObject("run").keySet());
        assertEquals(Set.of("node_public_id", "objective_groups", "objectives", "choices"), value.getAsJsonObject("current_position").keySet());
        assertFalse(text(QuestV2Protocol.clientJournal(List.of(projection))).contains("reference_key"));
    }

    @Test
    void requirementsNeverCrossExceptForVerbatimFiveFieldNotice() {
        QuestV2Models.Requirements requirements = QuestV2Protocol.parseRequirements(
                QuestV2TestJson.requirements(true).getBytes(StandardCharsets.UTF_8));
        String notice = text(QuestV2Protocol.clientTerminalNotice(requirements.terminalNotice()));
        JsonObject requirementsEnvelope = JsonParser.parseString(QuestV2TestJson.requirements(true)).getAsJsonObject();
        assertEquals(requirementsEnvelope.getAsJsonObject("terminal_notice").toString(), notice,
                "the validated Rails notice is relayed instead of being composed by the loader");
        JsonObject root = JsonParser.parseString(notice).getAsJsonObject();
        assertEquals(Set.of("contract_version", "run"), root.keySet());
        assertEquals(Set.of("public_id", "status", "revision", "outcome"), root.getAsJsonObject("run").keySet());
        for (String forbidden : List.of("reference_key", "recipient_key", "activation_public_id", "handin_uuid",
                "required_items", "removed_items", "missing_items")) assertFalse(notice.contains(forbidden));
    }

    @Test
    void terminalNoticePreservesTheExactValidatedSourceSpan() {
        String source = QuestV2TestJson.nonCanonicalTerminalRequirements(false);
        String expected = QuestV2TestJson.nonCanonicalTerminalNotice();
        QuestV2Models.Requirements requirements = QuestV2Protocol.parseRequirements(
                source.getBytes(StandardCharsets.UTF_8));

        assertEquals(expected, text(QuestV2Protocol.clientTerminalNotice(requirements.terminalNotice())));
        assertNotEquals(JsonParser.parseString(expected).toString(), expected,
                "the regression fixture must differ from Gson's serialization");
    }

    @Test
    void escapedTerminalNoticeMemberNameStillLocatesTheCorrectSourceSpan() {
        String source = QuestV2TestJson.nonCanonicalTerminalRequirements(true);
        QuestV2Models.Requirements requirements = QuestV2Protocol.parseRequirements(
                source.getBytes(StandardCharsets.UTF_8));

        assertEquals(QuestV2TestJson.nonCanonicalTerminalNotice(),
                text(QuestV2Protocol.clientTerminalNotice(requirements.terminalNotice())));
    }

    @Test
    void nonCanonicalTerminalNoticeControlsAreStillRefused() {
        String valid = QuestV2TestJson.nonCanonicalTerminalRequirements(false);
        assertDoesNotThrow(() -> QuestV2Protocol.parseRequirements(valid.getBytes(StandardCharsets.UTF_8)));

        List<String> invalid = List.of(
                valid.replace("\"outcome\" : \"\\u0073uccess\"",
                        "\"outcome\" : \"\\u0073uccess\",\n    \"unexpected\" : true"),
                valid.replace(",\n    \"outcome\" : \"\\u0073uccess\"", ""),
                valid.replace("\"contract_version\" : 2", "\"contract_version\" : 3"),
                valid.replace("\"public_id\" : \"40000000-0000-4000-8000-000000000001\"",
                        "\"public_id\" : \"{40000000-0000-4000-8000-000000000001}\""),
                valid.replace("\"revision\" : 4", "\"revision\" : 5"),
                valid.replace("\"status\": \"terminal\"", "\"status\": \"active\""));

        for (int index = 0; index < invalid.size(); index++) {
            int control = index;
            assertThrows(IllegalArgumentException.class,
                    () -> QuestV2Protocol.parseRequirements(invalid.get(control).getBytes(StandardCharsets.UTF_8)),
                    "non-canonical terminal notice control " + control);
        }
    }

    @Test
    void terminalNoticeMustMatchItsRequirementsEnvelope() {
        JsonObject root = JsonParser.parseString(QuestV2TestJson.requirements(true)).getAsJsonObject();
        JsonObject run = root.getAsJsonObject("terminal_notice").getAsJsonObject("run");
        for (String field : List.of("public_id", "revision", "status", "outcome")) {
            JsonObject mismatched = root.deepCopy();
            JsonObject changed = mismatched.getAsJsonObject("terminal_notice").getAsJsonObject("run");
            switch (field) {
                case "public_id" -> changed.addProperty(field, UUID.randomUUID().toString());
                case "revision" -> changed.addProperty(field, 5);
                case "status" -> changed.addProperty(field, "active");
                case "outcome" -> changed.addProperty(field, "failure");
                default -> throw new AssertionError(field);
            }
            assertThrows(IllegalArgumentException.class,
                    () -> QuestV2Protocol.parseRequirements(mismatched.toString().getBytes(StandardCharsets.UTF_8)), field);
        }
        assertEquals("success", run.get("outcome").getAsString());
    }

    @Test
    void terminalAndOpenRequirementsCannotUseTheOtherEnvelopeShape() {
        JsonObject terminalWithoutNotice = JsonParser.parseString(QuestV2TestJson.requirements(true)).getAsJsonObject();
        terminalWithoutNotice.add("terminal_notice", com.google.gson.JsonNull.INSTANCE);
        assertThrows(IllegalArgumentException.class, () -> QuestV2Protocol.parseRequirements(
                terminalWithoutNotice.toString().getBytes(StandardCharsets.UTF_8)));

        JsonObject openWithNotice = JsonParser.parseString(QuestV2TestJson.requirements(true)).getAsJsonObject();
        openWithNotice.addProperty("run_status", "active");
        openWithNotice.add("run_outcome", com.google.gson.JsonNull.INSTANCE);
        assertThrows(IllegalArgumentException.class, () -> QuestV2Protocol.parseRequirements(
                openWithNotice.toString().getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void requirementsAcceptOnlyActiveWithObjectivesOrTerminalWithoutObjectives() {
        JsonObject active = requirements(false);
        assertFalse(active.getAsJsonArray("objectives").isEmpty());
        assertDoesNotThrow(() -> QuestV2Protocol.parseRequirements(bytes(active)));

        JsonObject terminal = requirements(true);
        assertTrue(terminal.getAsJsonArray("objectives").isEmpty());
        assertDoesNotThrow(() -> QuestV2Protocol.parseRequirements(bytes(terminal)));

        JsonObject accepted = active.deepCopy();
        accepted.addProperty("run_status", "accepted");
        assertRequirementsRefused(accepted);

        JsonObject terminalWithObjectives = terminal.deepCopy();
        terminalWithObjectives.getAsJsonArray("objectives")
                .add(active.getAsJsonArray("objectives").get(0).deepCopy());
        assertRequirementsRefused(terminalWithObjectives);
    }

    @Test
    void unknownProjectionFieldIsRejectedInsteadOfLeaked() {
        JsonObject root = JsonParser.parseString(QuestV2TestJson.journal(null, false)).getAsJsonObject();
        root.getAsJsonArray("runs").get(0).getAsJsonObject().addProperty("recipient_key", "secret");
        assertThrows(IllegalArgumentException.class,
                () -> QuestV2Protocol.parseJournal(root.toString().getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void journalRequirementsAndWriteAnswersRejectEveryNonCanonicalUuidSpelling() {
        List<String> malformed = List.of("1-1-1-1-1", "aaaaaaaa00004ccc8dddeeeeeeeeeeee",
                "{aaaaaaaa-bbbb-4ccc-8ddd-eeeeeeeeeeee}", "aaaaaaaaa-bbbb-4ccc-8ddd-eeeeeeeeeeee");
        JsonObject request = commandRequest("aaaaaaaa-bbbb-4ccc-8ddd-eeeeeeeeeeee");
        for (String value : malformed) {
            JsonObject journal = journal();
            journal.getAsJsonArray("runs").get(0).getAsJsonObject().getAsJsonObject("run")
                    .addProperty("public_id", value);
            assertJournalRefused(journal);

            JsonObject requirements = requirements(false);
            requirements.addProperty("run_public_id", value);
            assertRequirementsRefused(requirements);

            JsonObject answer = JsonParser.parseString(QuestV2TestJson.applied(bytes(request))).getAsJsonObject();
            answer.addProperty("run_public_id", value);
            assertThrows(IllegalArgumentException.class, () -> QuestV2Protocol.terminalAnswer(
                    QuestV2QueueStore.Kind.COMMAND, bytes(request), 200, bytes(answer)), value);
        }
    }

    @Test
    void journalRequirementsAndWriteAnswersAcceptUppercaseCanonicalUuidsAsLowercase() {
        String lower = "aaaaaaaa-bbbb-4ccc-8ddd-eeeeeeeeeeee";
        String upper = lower.toUpperCase(java.util.Locale.ROOT);
        UUID expected = UUID.fromString(lower);

        JsonObject journal = journal();
        journal.getAsJsonArray("runs").get(0).getAsJsonObject().getAsJsonObject("run")
                .addProperty("public_id", upper);
        assertEquals(expected, QuestV2Protocol.parseJournal(bytes(journal)).runs().getFirst().runPublicId());

        JsonObject requirements = requirements(false);
        requirements.addProperty("run_public_id", upper);
        assertEquals(expected, QuestV2Protocol.parseRequirements(bytes(requirements)).runPublicId());

        JsonObject request = commandRequest(lower);
        JsonObject answer = JsonParser.parseString(QuestV2TestJson.applied(bytes(request))).getAsJsonObject();
        answer.addProperty("run_public_id", upper);
        assertEquals(expected, QuestV2Protocol.terminalAnswer(QuestV2QueueStore.Kind.COMMAND,
                bytes(request), 200, bytes(answer)).runPublicId());
    }

    @Test
    void deliverRecipientKeyRejectsEveryMalformedCanonicalIdentity() {
        String canonical = "b0000000-0000-4000-8000-000000000001";
        for (String malformed : List.of(
                "b0000000-0000-4000-8000-00000000001",
                "{" + canonical + "}",
                "b0000000000040008000000000000001",
                "z0000000-0000-4000-8000-000000000001",
                "",
                " " + canonical,
                canonical + " ")) {
            JsonObject requirements = requirements(false);
            requirement(requirements).addProperty("recipient_key", malformed);
            assertRequirementsRefused(requirements);
        }

        JsonObject number = requirements(false);
        requirement(number).addProperty("recipient_key", 64);
        assertRequirementsRefused(number);

        JsonObject jsonNull = requirements(false);
        requirement(jsonNull).add("recipient_key", com.google.gson.JsonNull.INSTANCE);
        assertRequirementsRefused(jsonNull);
    }

    @Test
    void deliverRecipientKeyAcceptsCanonicalCaseVariantsAndRetainsLowercase() {
        for (String value : List.of(
                "B0000000-0000-4000-8000-000000000001",
                "aBcDeF01-2345-4AbC-8dEf-0123456789aB")) {
            JsonObject requirements = requirements(false);
            requirement(requirements).addProperty("recipient_key", value);
            assertEquals(value.toLowerCase(java.util.Locale.ROOT),
                    QuestV2Protocol.parseRequirements(bytes(requirements))
                            .objectives().getFirst().recipientKey());
        }
    }

    @Test
    void revisionTwoFixtureDeliverRecipientKeyStillParsesUnchanged() throws Exception {
        try (var input = QuestV2ProtocolTest.class.getClassLoader()
                .getResourceAsStream("quest_platform_contract/v2-r2/requirements.json")) {
            assertNotNull(input);
            JsonObject fixture = JsonParser.parseString(new String(input.readAllBytes(), StandardCharsets.UTF_8))
                    .getAsJsonObject();
            QuestV2Models.Requirements parsed = QuestV2Protocol.parseRequirements(
                    fixture.getAsJsonObject("open").toString().getBytes(StandardCharsets.UTF_8));
            assertEquals("b0000000-0000-4000-8000-000000000001",
                    parsed.objectives().get(1).recipientKey());
        }
    }

    @Test
    void recipientKeyRemainsRequiredOnlyForDeliverObjectives() {
        JsonObject deliverWithoutRecipient = requirements(false);
        requirement(deliverWithoutRecipient).remove("recipient_key");
        assertRequirementsRefused(deliverWithoutRecipient);

        JsonObject actionWithRecipient = requirements(false);
        requirement(actionWithRecipient).addProperty("objective_type", "action");
        requirement(actionWithRecipient).addProperty("progress_policy", "event_count");
        assertRequirementsRefused(actionWithRecipient);

        JsonObject actionWithoutRecipient = requirements(false);
        requirement(actionWithoutRecipient).addProperty("objective_type", "action");
        requirement(actionWithoutRecipient).addProperty("progress_policy", "event_count");
        requirement(actionWithoutRecipient).remove("recipient_key");
        QuestV2Models.Requirements parsed = QuestV2Protocol.parseRequirements(bytes(actionWithoutRecipient));
        assertNull(parsed.objectives().getFirst().recipientKey());
    }

    @Test
    void requirementsEnforceOnlyTheSettledObjectiveDomainsAndReferenceNullability() throws Exception {
        JsonObject valid = requirements(false);
        JsonObject prototype = requirement(valid);
        JsonArray objectives = new JsonArray();
        objectives.add(objectiveForDomain(prototype, "action", "event_count", "exactly", false));
        objectives.add(objectiveForDomain(prototype, "deliver", "consumption", "at_least", true));
        objectives.add(objectiveForDomain(prototype, "skill_attainment", "current_possession", "at_least", false));
        valid.add("objectives", objectives);
        assertEquals(3, QuestV2Protocol.parseRequirements(bytes(valid)).objectives().size(),
                "all three released objective pairings still parse");

        for (JsonObject malformed : List.of(
                objectiveForDomain(prototype, "unknown", "event_count", "at_least", false),
                objectiveForDomain(prototype, "Deliver", "consumption", "at_least", false),
                objectiveForDomain(prototype, "action", "consumption", "at_least", false),
                objectiveForDomain(prototype, "skill_attainment", "current_possession", "exactly", false))) {
            JsonObject envelope = requirements(false);
            JsonArray one = new JsonArray(); one.add(malformed); envelope.add("objectives", one);
            assertRequirementsRefused(envelope);
        }

        JsonObject nullReference = requirements(false);
        requirement(nullReference).add("reference_key", com.google.gson.JsonNull.INSTANCE);
        assertRequirementsRefused(nullReference);
    }

    @Test
    void releasedObjectiveCombinationsParseAndAtMostIsRefusedForEveryObjectiveType() {
        JsonObject prototype = requirement(requirements(false));
        for (List<String> combination : List.of(
                List.of("action", "event_count", "at_least"),
                List.of("action", "event_count", "exactly"),
                List.of("deliver", "consumption", "at_least"),
                List.of("deliver", "consumption", "exactly"),
                List.of("skill_attainment", "current_possession", "at_least"))) {
            JsonObject envelope = requirements(false);
            JsonObject objective = objectiveForDomain(prototype, combination.get(0), combination.get(1),
                    combination.get(2), combination.get(0).equals("deliver"));
            JsonArray one = new JsonArray();
            one.add(objective);
            envelope.add("objectives", one);

            QuestV2Models.Requirement parsed = QuestV2Protocol.parseRequirements(bytes(envelope))
                    .objectives().getFirst();
            assertEquals(combination.get(0), parsed.objectiveType());
            assertEquals(combination.get(1), parsed.progressPolicy());
            assertEquals(combination.get(2), parsed.comparator());
            String expectedReferenceType = switch (combination.get(0)) {
                case "action" -> "action";
                case "deliver" -> "item";
                case "skill_attainment" -> "skill";
                default -> throw new AssertionError(combination.get(0));
            };
            String expectedReferenceKey = switch (combination.get(0)) {
                case "action" -> "crop_harvest";
                case "deliver" -> "minecraft:apple";
                case "skill_attainment" -> "farming";
                default -> throw new AssertionError(combination.get(0));
            };
            assertEquals(expectedReferenceType, parsed.referenceType());
            assertEquals(expectedReferenceKey, parsed.referenceKey());
            assertEquals(combination.get(0).equals("deliver"), parsed.recipientKey() != null);
        }

        for (List<String> domain : List.of(
                List.of("action", "event_count"),
                List.of("deliver", "consumption"),
                List.of("skill_attainment", "current_possession"))) {
            JsonObject envelope = requirements(false);
            JsonObject objective = objectiveForDomain(prototype, domain.get(0), domain.get(1), "at_most",
                    domain.get(0).equals("deliver"));
            JsonArray one = new JsonArray();
            one.add(objective);
            envelope.add("objectives", one);
            assertRequirementsRefused(envelope);
        }
    }

    @Test
    void allAnyAndSequenceGroupsRemainRenderableWithTheirExactComposition() {
        for (String composition : List.of("all", "any", "sequence")) {
            QuestV2Models.Projection projection = QuestV2TestJson.projection(false);
            QuestV2Models.ObjectiveGroup source = projection.currentPosition().objectiveGroups().getFirst();
            QuestV2Models.ObjectiveGroup group = new QuestV2Models.ObjectiveGroup(
                    source.publicId(), composition, null, source.objectives());
            QuestV2Models.Projection changed = new QuestV2Models.Projection(projection.runPublicId(),
                    projection.revision(), projection.status(), projection.outcome(),
                    projection.questDefinitionPublicId(), projection.questVersionPublicId(),
                    projection.questPublicationPublicId(), new QuestV2Models.CurrentPosition(
                    projection.currentPosition().nodePublicId(), List.of(group),
                    projection.currentPosition().choices()));

            JsonObject encoded = JsonParser.parseString(text(QuestV2Protocol.clientJournal(List.of(changed))))
                    .getAsJsonObject();
            assertEquals(composition, encoded.getAsJsonArray("runs").get(0).getAsJsonObject()
                    .getAsJsonObject("current_position").getAsJsonArray("objective_groups")
                    .get(0).getAsJsonObject().get("composition").getAsString());
        }
    }

    @Test
    void singleTokenAcyclicRunProgressionKeepsOneRunIdentityAcrossDistinctNodes() {
        QuestV2Models.Projection first = QuestV2TestJson.projection(false);
        QuestV2Models.Projection second = new QuestV2Models.Projection(first.runPublicId(),
                first.revision() + 1, first.status(), first.outcome(), first.questDefinitionPublicId(),
                first.questVersionPublicId(), first.questPublicationPublicId(),
                new QuestV2Models.CurrentPosition(UUID.randomUUID(),
                        first.currentPosition().objectiveGroups(), first.currentPosition().choices()));

        JsonObject firstRun = JsonParser.parseString(text(QuestV2Protocol.clientJournal(List.of(first))))
                .getAsJsonObject().getAsJsonArray("runs").get(0).getAsJsonObject();
        JsonObject secondRun = JsonParser.parseString(text(QuestV2Protocol.clientJournal(List.of(second))))
                .getAsJsonObject().getAsJsonArray("runs").get(0).getAsJsonObject();
        assertEquals(firstRun.getAsJsonObject("run").get("public_id"),
                secondRun.getAsJsonObject("run").get("public_id"));
        assertFalse(firstRun.getAsJsonObject("current_position").get("node_public_id").equals(
                secondRun.getAsJsonObject("current_position").get("node_public_id")));
    }

    @Test
    void failureTerminalOutcomeParsesWithItsMatchingNotice() {
        JsonObject failure = requirements(true);
        failure.addProperty("run_outcome", "failure");
        failure.getAsJsonObject("terminal_notice").getAsJsonObject("run")
                .addProperty("outcome", "failure");

        QuestV2Models.Requirements parsed = QuestV2Protocol.parseRequirements(bytes(failure));
        assertEquals("failure", parsed.outcome());
        assertEquals("failure", parsed.terminalNotice().outcome());
    }

    private static JsonObject objectiveForDomain(JsonObject prototype, String type, String policy,
                                                  String comparator, boolean recipient) {
        JsonObject objective = prototype.deepCopy();
        objective.addProperty("objective_type", type);
        objective.addProperty("progress_policy", policy);
        objective.addProperty("comparator", comparator);
        switch (type) {
            case "action" -> {
                objective.addProperty("reference_type", "action");
                objective.addProperty("reference_key", "crop_harvest");
            }
            case "deliver" -> {
                objective.addProperty("reference_type", "item");
                objective.addProperty("reference_key", "minecraft:apple");
            }
            case "skill_attainment" -> {
                objective.addProperty("reference_type", "skill");
                objective.addProperty("reference_key", "farming");
            }
        }
        if (recipient) objective.addProperty("recipient_key", "64000000-0000-4000-8000-000000000001");
        else objective.remove("recipient_key");
        return objective;
    }

    @Test
    void revisionTwoAcceptedRunAndOptionalGroupRemainRenderable() {
        QuestV2Models.ObjectiveGroup optional = new QuestV2Models.ObjectiveGroup(UUID.randomUUID(),
                "optional", null, List.of());
        QuestV2Models.Projection projection = QuestV2TestJson.projection(false);
        QuestV2Models.Projection accepted = new QuestV2Models.Projection(projection.runPublicId(),
                projection.revision(), "accepted", null, projection.questDefinitionPublicId(),
                projection.questVersionPublicId(), projection.questPublicationPublicId(),
                new QuestV2Models.CurrentPosition(projection.currentPosition().nodePublicId(),
                        List.of(optional), projection.currentPosition().choices()));
        byte[] packet = QuestV2Protocol.clientJournal(List.of(accepted));
        assertEquals("accepted", JsonParser.parseString(text(packet)).getAsJsonObject().getAsJsonArray("runs")
                .get(0).getAsJsonObject().getAsJsonObject("run").get("status").getAsString());
    }

    @Test
    void journalAcceptsSixteenGroupsAndRefusesSeventeen() {
        JsonObject journal = journal();
        JsonArray groups = position(journal).getAsJsonArray("objective_groups");
        fillTo(groups, QuestV2Models.MAX_OBJECTIVE_GROUPS);
        assertJournalAccepted(journal);
        groups.add(groups.get(0).deepCopy());
        assertJournalRefused(journal);
    }

    @Test
    void journalAcceptsThirtyTwoObjectivesPerGroupAndRefusesThirtyThree() {
        JsonObject journal = journal();
        JsonArray objectives = position(journal).getAsJsonArray("objective_groups")
                .get(0).getAsJsonObject().getAsJsonArray("objectives");
        fillTo(objectives, QuestV2Models.MAX_OBJECTIVES_PER_GROUP);
        assertJournalAccepted(journal);
        objectives.add(objectives.get(0).deepCopy());
        assertJournalRefused(journal);
    }

    @Test
    void journalAcceptsSixteenChoicesAndRefusesSeventeen() {
        JsonObject journal = journal();
        JsonArray choices = position(journal).getAsJsonArray("choices");
        fillTo(choices, QuestV2Models.MAX_CHOICES);
        assertJournalAccepted(journal);
        choices.add(choices.get(0).deepCopy());
        assertJournalRefused(journal);
    }

    @Test
    void journalAcceptsFiftyRunsAndRefusesFiftyOneWithoutTruncating() {
        JsonObject journal = journal();
        JsonArray runs = journal.getAsJsonArray("runs");
        fillTo(runs, QuestV2Models.MAX_RUNS_PER_PAGE);
        assertEquals(QuestV2Models.MAX_RUNS_PER_PAGE,
                QuestV2Protocol.parseJournal(bytes(journal)).runs().size());
        runs.add(runs.get(0).deepCopy());
        assertJournalRefused(journal);
    }

    @Test
    void journalChoiceKeyLimitCountsUtf8Bytes() {
        JsonObject journal = journal();
        JsonObject choice = position(journal).getAsJsonArray("choices").get(0).getAsJsonObject();
        choice.addProperty("key", "é".repeat(QuestV2Models.MAX_FREE_TEXT_BYTES / 2));
        assertJournalAccepted(journal);
        choice.addProperty("key", "é".repeat(QuestV2Models.MAX_FREE_TEXT_BYTES / 2 + 1));
        assertJournalRefused(journal);
    }

    @Test
    void countGroupRequiresAPositiveRequiredCount() {
        JsonObject group = position(journal()).getAsJsonArray("objective_groups").get(0).getAsJsonObject();
        group.addProperty("composition", "count");
        assertGroupRefused(group);
        group.addProperty("required_count", 0);
        assertGroupRefused(group);
        group.addProperty("required_count", -1);
        assertGroupRefused(group);
        group.addProperty("required_count", 1);
        assertGroupAccepted(group);
    }

    @Test
    void contractIntegerFieldsRejectFractionalNumbers() {
        JsonObject version = journal();
        version.addProperty("contract_version", 2.1);
        assertJournalRefused(version);

        JsonObject revision = journal();
        revision.getAsJsonArray("runs").get(0).getAsJsonObject().getAsJsonObject("run")
                .addProperty("revision", 4.1);
        assertJournalRefused(revision);

        JsonObject progress = journal();
        objective(progress).addProperty("progress", 1.9);
        assertJournalRefused(progress);

        JsonObject target = journal();
        objective(target).addProperty("target", 2.9);
        assertJournalRefused(target);

        JsonObject requiredCount = journal();
        JsonObject group = position(requiredCount).getAsJsonArray("objective_groups").get(0).getAsJsonObject();
        group.addProperty("composition", "count");
        group.addProperty("required_count", 1.9);
        assertJournalRefused(requiredCount);

        JsonObject quantity = requirements(false);
        quantity.getAsJsonArray("objectives").get(0).getAsJsonObject().addProperty("quantity", 2.1);
        assertRequirementsRefused(quantity);

        JsonObject runRevision = requirements(false);
        runRevision.addProperty("run_revision", 4.1);
        assertRequirementsRefused(runRevision);
    }

    @Test
    void contractIntegerFieldsAcceptTheirBoundariesAndRejectOverflow() {
        JsonObject boundaries = journal();
        boundaries.getAsJsonArray("runs").get(0).getAsJsonObject().getAsJsonObject("run")
                .addProperty("revision", Long.MAX_VALUE);
        objective(boundaries).addProperty("progress", 0);
        objective(boundaries).addProperty("target", Integer.MAX_VALUE);
        JsonObject group = position(boundaries).getAsJsonArray("objective_groups").get(0).getAsJsonObject();
        group.addProperty("composition", "count");
        group.addProperty("required_count", Integer.MAX_VALUE);
        assertJournalAccepted(boundaries);

        JsonObject requirementMinimum = requirements(false);
        requirementMinimum.addProperty("run_revision", Long.MAX_VALUE);
        requirementMinimum.getAsJsonArray("objectives").get(0).getAsJsonObject()
                .addProperty("quantity", 1);
        assertDoesNotThrow(() -> QuestV2Protocol.parseRequirements(bytes(requirementMinimum)));

        JsonObject requirementMaximum = requirements(false);
        requirementMaximum.getAsJsonArray("objectives").get(0).getAsJsonObject()
                .addProperty("quantity", 1024);
        assertDoesNotThrow(() -> QuestV2Protocol.parseRequirements(bytes(requirementMaximum)));

        for (int refused : new int[]{-1, 0, 1025}) {
            JsonObject outOfBounds = requirements(false);
            outOfBounds.getAsJsonArray("objectives").get(0).getAsJsonObject()
                    .addProperty("quantity", refused);
            assertRequirementsRefused(outOfBounds);
        }

        JsonObject intOverflow = journal();
        objective(intOverflow).addProperty("progress", 2_147_483_648L);
        assertJournalRefused(intOverflow);

        JsonObject longOverflow = journal();
        longOverflow.getAsJsonArray("runs").get(0).getAsJsonObject().getAsJsonObject("run")
                .add("revision", JsonParser.parseString("9223372036854775808"));
        assertJournalRefused(longOverflow);

        JsonObject quantityOverflow = requirements(false);
        quantityOverflow.getAsJsonArray("objectives").get(0).getAsJsonObject()
                .addProperty("quantity", 2_147_483_648L);
        assertRequirementsRefused(quantityOverflow);

        JsonObject runRevisionOverflow = requirements(false);
        runRevisionOverflow.add("run_revision", JsonParser.parseString("9223372036854775808"));
        assertRequirementsRefused(runRevisionOverflow);
    }

    private static JsonObject journal() {
        return JsonParser.parseString(QuestV2TestJson.journal(null, false)).getAsJsonObject();
    }

    private static JsonObject position(JsonObject journal) {
        return journal.getAsJsonArray("runs").get(0).getAsJsonObject().getAsJsonObject("current_position");
    }

    private static JsonObject objective(JsonObject journal) {
        return position(journal).getAsJsonArray("objective_groups").get(0).getAsJsonObject()
                .getAsJsonArray("objectives").get(0).getAsJsonObject();
    }

    private static JsonObject requirements(boolean terminal) {
        return JsonParser.parseString(QuestV2TestJson.requirements(terminal)).getAsJsonObject();
    }

    private static JsonObject requirement(JsonObject requirements) {
        return requirements.getAsJsonArray("objectives").get(0).getAsJsonObject();
    }

    private static JsonObject commandRequest(String runPublicId) {
        JsonObject request = new JsonObject(); request.addProperty("contract_version", 2);
        request.addProperty("run_public_id", runPublicId);
        request.addProperty("command_replay_identity", "bbbbbbbb-cccc-4ddd-8eee-ffffffffffff");
        request.addProperty("request_uuid", "cccccccc-dddd-4eee-8fff-aaaaaaaaaaaa");
        request.addProperty("expected_revision", 4);
        JsonObject command = new JsonObject(); command.addProperty("kind", "choose");
        command.addProperty("choice_key", "choice"); request.add("command", command);
        return request;
    }

    private static void fillTo(JsonArray values, int size) {
        JsonObject prototype = values.get(0).getAsJsonObject().deepCopy();
        while (values.size() < size) values.add(prototype.deepCopy());
    }

    private static void assertJournalAccepted(JsonObject journal) {
        assertDoesNotThrow(() -> QuestV2Protocol.parseJournal(bytes(journal)));
    }

    private static void assertJournalRefused(JsonObject journal) {
        assertThrows(IllegalArgumentException.class, () -> QuestV2Protocol.parseJournal(bytes(journal)));
    }

    private static void assertRequirementsRefused(JsonObject requirements) {
        assertThrows(IllegalArgumentException.class, () -> QuestV2Protocol.parseRequirements(bytes(requirements)));
    }

    private static void assertGroupAccepted(JsonObject group) {
        JsonObject journal = journal();
        position(journal).getAsJsonArray("objective_groups").set(0, group);
        assertJournalAccepted(journal);
    }

    private static void assertGroupRefused(JsonObject group) {
        JsonObject journal = journal();
        position(journal).getAsJsonArray("objective_groups").set(0, group);
        assertJournalRefused(journal);
    }

    private static byte[] bytes(JsonObject json) {
        return json.toString().getBytes(StandardCharsets.UTF_8);
    }

    private static String text(byte[] bytes) { return new String(bytes, StandardCharsets.UTF_8); }
}
