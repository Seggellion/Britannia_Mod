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
    void projectionSerializerCarriesOnlyTheReleasedAllowlistedPaths() {
        QuestV2Models.Projection projection = QuestV2TestJson.projection(false);
        JsonObject root = JsonParser.parseString(text(QuestV2Protocol.clientJournal(List.of(projection)))).getAsJsonObject();
        assertEquals(Set.of("contract_version", "runs"), root.keySet());
        JsonObject value = root.getAsJsonArray("runs").get(0).getAsJsonObject();
        assertEquals(Set.of("contract_version", "run", "current_position"), value.keySet());
        assertEquals(Set.of("public_id", "revision", "status", "outcome", "quest_definition_public_id",
                "quest_version_public_id", "quest_publication_public_id"), value.getAsJsonObject("run").keySet());
        assertEquals(Set.of("node_public_id", "objective_groups", "choices"), value.getAsJsonObject("current_position").keySet());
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
    void unknownProjectionFieldIsRejectedInsteadOfLeaked() {
        JsonObject root = JsonParser.parseString(QuestV2TestJson.journal(null, false)).getAsJsonObject();
        root.getAsJsonArray("runs").get(0).getAsJsonObject().addProperty("recipient_key", "secret");
        assertThrows(IllegalArgumentException.class,
                () -> QuestV2Protocol.parseJournal(root.toString().getBytes(StandardCharsets.UTF_8)));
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

    private static JsonObject journal() {
        return JsonParser.parseString(QuestV2TestJson.journal(null, false)).getAsJsonObject();
    }

    private static JsonObject position(JsonObject journal) {
        return journal.getAsJsonArray("runs").get(0).getAsJsonObject().getAsJsonObject("current_position");
    }

    private static void fillTo(JsonArray values, int size) {
        JsonObject prototype = values.get(0).getAsJsonObject().deepCopy();
        while (values.size() < size) values.add(prototype.deepCopy());
    }

    private static void assertJournalAccepted(JsonObject journal) {
        assertDoesNotThrow(() -> QuestV2Protocol.parseJournal(journal.toString().getBytes(StandardCharsets.UTF_8)));
    }

    private static void assertJournalRefused(JsonObject journal) {
        assertThrows(IllegalArgumentException.class,
                () -> QuestV2Protocol.parseJournal(journal.toString().getBytes(StandardCharsets.UTF_8)));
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

    private static String text(byte[] bytes) { return new String(bytes, StandardCharsets.UTF_8); }
}
