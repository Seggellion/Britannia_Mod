package com.seggellion.britannia_mod.quest.v2;

import com.seggellion.britannia_mod.client.gui.QuestV2JournalPresentation;
import com.seggellion.britannia_mod.client.gui.QuestV2OfferPresentation;
import com.seggellion.britannia_mod.network.payload.ClientboundQuestV2Payload;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class QuestV2PresentationTest {
    private static final UUID RUN = UUID.fromString("40000000-0000-4000-8000-000000000003");
    private static final UUID DEFINITION = UUID.fromString("10000000-0000-4000-8000-000000000003");
    private static final UUID VERSION = UUID.fromString("20000000-0000-4000-8000-000000000003");
    private static final UUID PUBLICATION = UUID.fromString("30000000-0000-4000-8000-000000000003");
    private static final UUID NODE = UUID.fromString("60000000-0000-4000-8000-000000000003");

    @AfterEach
    void resetClientState() {
        QuestV2ClientJournal.unknown();
        QuestV2ClientOffers.clear();
        ClientboundQuestV2Payload.resetIncompleteTransfers();
    }

    @Test
    void authoredJournalTextAndGroupedAndUngroupedObjectivesAreRenderedLiterally() {
        QuestV2Models.Projection projection = projection(true);
        QuestV2ClientJournal.install(QuestV2Protocol.clientJournal(List.of(projection)));

        List<String> lines = QuestV2JournalPresentation.lines();
        assertTrue(lines.contains("The <Ferryman's> Debt"));
        assertTrue(lines.contains("Use %s literally"));
        assertTrue(lines.contains("    Bring <coins> 1/2"));
        assertTrue(lines.contains("  required Speak to %1$s 1/1 complete"));
        assertTrue(lines.contains("Choice Pay %1$s"));
        QuestV2JournalPresentation.Choice choice = QuestV2JournalPresentation.choices().getFirst();
        assertEquals("pay", choice.key());
        assertEquals("Pay %1$s", choice.label());
    }

    @Test
    void maximumLengthObjectiveLabelCannotHideStructuralStatus() {
        String label = "é".repeat(128);
        assertEquals(256, label.getBytes(StandardCharsets.UTF_8).length);
        QuestV2ClientJournal.install(QuestV2Protocol.clientJournal(List.of(projection(true, label))));

        QuestV2JournalPresentation.Line objective = QuestV2JournalPresentation.entries().stream()
                .filter(line -> line.text().equals("    " + label + " "))
                .findFirst().orElseThrow();
        assertEquals("1/2", objective.trailingStatus());
        assertEquals("    " + label + " 1/2", objective.displayText());
    }

    @Test
    void formatOneProjectionKeepsTheCompleteStructuralView() {
        QuestV2ClientJournal.install(QuestV2Protocol.clientJournal(List.of(projection(false))));

        List<String> lines = QuestV2JournalPresentation.lines();
        assertTrue(lines.contains("    1/2"));
        assertTrue(lines.contains("  required 1/1 complete"));
        assertTrue(lines.contains("Choice pay"));
        assertFalse(lines.contains("The <Ferryman's> Debt"));
    }

    @Test
    void mixedProjectionTextIsRejectedInsteadOfBeingPresented() {
        QuestV2Models.CurrentPosition structural = projection(false).currentPosition();
        assertThrows(IllegalArgumentException.class, () -> new QuestV2Models.Projection(
                RUN, 7, "active", null, DEFINITION, VERSION, PUBLICATION,
                "Only a title", null, structural));
    }

    @Test
    void offerPacketCarriesOnlyTheFiveOfferFieldsAndPresentationKeepsLiteralText() {
        UUID token = UUID.fromString("ffffffff-ffff-4fff-8fff-fffffffffff3");
        QuestV2Loader.Offer offer = new QuestV2Loader.Offer(DEFINITION, VERSION, PUBLICATION,
                "Offer %s", "Summary <b>is not markup</b>");
        byte[] json = QuestV2Protocol.clientOffers(token, List.of(offer));
        String wire = new String(json, StandardCharsets.UTF_8);
        assertTrue(wire.contains("\"quest_title\":\"Offer %s\""));
        assertTrue(wire.contains("\"quest_summary\":\"Summary <b>is not markup</b>\""));

        for (ClientboundQuestV2Payload fragment : ClientboundQuestV2Payload.fragments(
                ClientboundQuestV2Payload.Kind.OFFERS, json)) {
            ClientboundQuestV2Payload.handle(fragment);
        }
        QuestV2ClientOffers.State installed = QuestV2ClientOffers.state();
        assertEquals(token, installed.token());
        assertEquals(DEFINITION, installed.offers().getFirst().questDefinitionPublicId());
        assertEquals(new QuestV2OfferPresentation.Offer("Offer %s", "Summary <b>is not markup</b>"),
                QuestV2OfferPresentation.offer(installed, 0));
    }

    @Test
    void formatOneOfferUsesStructuralFallbackAndMixedOfferTextIsRejected() {
        UUID token = UUID.fromString("ffffffff-ffff-4fff-8fff-fffffffffff4");
        QuestV2Loader.Offer structural = new QuestV2Loader.Offer(
                DEFINITION, VERSION, PUBLICATION, null, null);
        byte[] json = QuestV2Protocol.clientOffers(token, List.of(structural));
        for (ClientboundQuestV2Payload fragment : ClientboundQuestV2Payload.fragments(
                ClientboundQuestV2Payload.Kind.OFFERS, json)) {
            ClientboundQuestV2Payload.handle(fragment);
        }
        assertEquals(new QuestV2OfferPresentation.Offer(null, null),
                QuestV2OfferPresentation.offer(QuestV2ClientOffers.state(), 0));
        assertThrows(IllegalArgumentException.class, () -> new QuestV2Loader.Offer(
                DEFINITION, VERSION, PUBLICATION, "mixed", null));
    }

    private static QuestV2Models.Projection projection(boolean authored) {
        return projection(authored, authored ? "Bring <coins>" : null);
    }

    private static QuestV2Models.Projection projection(boolean authored, String groupedLabel) {
        String ungroupedLabel = authored ? "Speak to %1$s" : null;
        String choiceLabel = authored ? "Pay %1$s" : null;
        QuestV2Models.Objective grouped = new QuestV2Models.Objective(
                UUID.fromString("61000000-0000-4000-8000-000000000003"), 1, 2, false, groupedLabel);
        QuestV2Models.Objective ungrouped = new QuestV2Models.Objective(
                UUID.fromString("61000000-0000-4000-8000-000000000004"), 1, 1, true, ungroupedLabel);
        QuestV2Models.ObjectiveGroup group = new QuestV2Models.ObjectiveGroup(
                UUID.fromString("62000000-0000-4000-8000-000000000003"), "all", null, List.of(grouped));
        QuestV2Models.CurrentPosition position = new QuestV2Models.CurrentPosition(NODE, List.of(group),
                List.of(ungrouped), List.of(new QuestV2Models.Choice("pay", false, choiceLabel)));
        return new QuestV2Models.Projection(RUN, 7, "active", null, DEFINITION, VERSION, PUBLICATION,
                authored ? "The <Ferryman's> Debt" : null,
                authored ? "Use %s literally" : null, position);
    }
}
