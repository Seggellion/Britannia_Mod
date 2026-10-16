package com.seggellion.britannia_mod.quest.v2;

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

    private static String text(byte[] bytes) { return new String(bytes, StandardCharsets.UTF_8); }
}
