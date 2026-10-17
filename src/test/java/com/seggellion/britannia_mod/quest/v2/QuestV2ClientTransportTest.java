package com.seggellion.britannia_mod.quest.v2;

import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.seggellion.britannia_mod.client.gui.QuestV2JournalPresentation;
import com.seggellion.britannia_mod.client.gui.QuestJournalScreen;
import com.seggellion.britannia_mod.network.payload.ClientboundQuestV2Payload;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class QuestV2ClientTransportTest {
    @AfterEach
    void reset() {
        ClientboundQuestV2Payload.resetIncompleteTransfers();
        QuestV2ClientOffers.clear();
        QuestV2ClientSession.reset();
        QuestV2ClientJournal.unknown();
    }

    @Test
    void multiPageSizedProjectionIsFramedAndInstalledOnlyWhenComplete() {
        List<QuestV2Models.Projection> source = new ArrayList<>();
        for (int index = 0; index < 120; index++) source.add(projection(index, 2, 2));
        byte[] firstPage = journalPage(source.subList(0, 50), "second");
        byte[] secondPage = journalPage(source.subList(50, 100), "third");
        byte[] thirdPage = journalPage(source.subList(100, 120), null);
        assertEquals(50, QuestV2Protocol.parseJournal(firstPage).runs().size());
        assertEquals(50, QuestV2Protocol.parseJournal(secondPage).runs().size());
        assertEquals(20, QuestV2Protocol.parseJournal(thirdPage).runs().size());
        assertTrue(firstPage.length <= QuestV2Protocol.MAX_BODY_BYTES);
        assertTrue(secondPage.length <= QuestV2Protocol.MAX_BODY_BYTES);
        assertTrue(thirdPage.length <= QuestV2Protocol.MAX_BODY_BYTES);
        List<QuestV2Models.Projection> assembled = new ArrayList<>();
        assembled.addAll(QuestV2Protocol.parseJournal(firstPage).runs());
        assembled.addAll(QuestV2Protocol.parseJournal(secondPage).runs());
        assembled.addAll(QuestV2Protocol.parseJournal(thirdPage).runs());
        byte[] json = QuestV2Protocol.clientJournal(assembled);
        assertEquals(123_411, json.length);

        List<ClientboundQuestV2Payload> frames = ClientboundQuestV2Payload.fragments(
                ClientboundQuestV2Payload.Kind.JOURNAL, json);
        assertTrue(frames.size() > 1);
        assertTrue(frames.stream().allMatch(frame -> frame.data().length <= ClientboundQuestV2Payload.MAX_CHUNK_BYTES));
        QuestV2ClientJournal.install(new String(QuestV2Protocol.clientJournal(List.of(source.getFirst())),
                java.nio.charset.StandardCharsets.UTF_8));
        List<com.google.gson.JsonObject> prior = QuestV2ClientJournal.runs();
        for (int index = 0; index < frames.size() - 1; index++) ClientboundQuestV2Payload.handle(frames.get(index));
        assertEquals(prior, QuestV2ClientJournal.runs(), "partial transport must leave the prior projection untouched");
        ClientboundQuestV2Payload.handle(frames.getLast());
        assertEquals(120, QuestV2ClientJournal.runs().size());
    }

    @Test
    void modeAndOffersHaveExactWireShapesAndInvalidFramesChangeNothing() {
        ClientboundQuestV2Payload mode = ClientboundQuestV2Payload.mode(ClientboundQuestV2Payload.ModeState.SUSPENDED);
        assertEquals(1, mode.data().length);
        ClientboundQuestV2Payload.handle(mode);
        assertEquals(QuestV2ClientJournal.Mode.SUSPENDED, QuestV2ClientJournal.mode());

        UUID token = UUID.randomUUID();
        ClientboundQuestV2Payload offers = ClientboundQuestV2Payload.offers(token, 25);
        assertEquals(17, offers.data().length);
        ClientboundQuestV2Payload.handle(offers);
        assertEquals(new QuestV2ClientOffers.State(token, 25), QuestV2ClientOffers.state());

        ClientboundQuestV2Payload invalid = new ClientboundQuestV2Payload(
                ClientboundQuestV2Payload.Kind.OFFERS, UUID.randomUUID(), 0, 65, new byte[17]);
        ClientboundQuestV2Payload.handle(invalid);
        assertEquals(new QuestV2ClientOffers.State(token, 25), QuestV2ClientOffers.state());

        assertThrows(IllegalArgumentException.class, () -> ClientboundQuestV2Payload.offers(token, 26));
        assertThrows(IllegalArgumentException.class, () -> ClientboundQuestV2Payload.fragments(
                ClientboundQuestV2Payload.Kind.JOURNAL,
                new byte[ClientboundQuestV2Payload.MAX_CHUNK_BYTES * ClientboundQuestV2Payload.MAX_CHUNKS + 1]));
    }

    @Test
    void aNewTransferOfTheSameKindSupersedesTheIncompleteOne() {
        List<ClientboundQuestV2Payload> oldFrames = ClientboundQuestV2Payload.fragments(
                ClientboundQuestV2Payload.Kind.JOURNAL,
                QuestV2Protocol.clientJournal(java.util.Collections.nCopies(120, projection(7, 2, 2))));
        List<ClientboundQuestV2Payload> newFrames = ClientboundQuestV2Payload.fragments(
                ClientboundQuestV2Payload.Kind.JOURNAL, QuestV2Protocol.clientJournal(List.of(projection(9, 1, 1))));
        ClientboundQuestV2Payload.handle(oldFrames.getFirst());
        newFrames.forEach(ClientboundQuestV2Payload::handle);
        for (int index = 1; index < oldFrames.size(); index++) ClientboundQuestV2Payload.handle(oldFrames.get(index));
        assertEquals(1, QuestV2ClientJournal.runs().size());
        assertEquals(9, QuestV2ClientJournal.runs().getFirst().getAsJsonObject("run").get("revision").getAsInt());
    }

    @Test
    void clientCompatibilityRequiresAMatchingServerHelloAndResetsOnDisconnect() {
        assertFalse(QuestV2ClientSession.compatible());
        assertEquals(com.seggellion.britannia_mod.network.payload.QuestV2HelloPayload.PROTOCOL,
                QuestV2ClientSession.hello(999).protocol());
        assertFalse(QuestV2ClientSession.compatible());
        QuestV2ClientSession.hello(com.seggellion.britannia_mod.network.payload.QuestV2HelloPayload.PROTOCOL);
        assertTrue(QuestV2ClientSession.compatible());
        QuestV2ClientSession.reset();
        assertFalse(QuestV2ClientSession.compatible());
    }

    @Test
    void malformedTerminalNoticeIsFullyValidatedBeforeClientStateChanges() {
        QuestV2ClientJournal.install(new String(
                QuestV2Protocol.clientJournal(List.of(QuestV2TestJson.projection(false))),
                java.nio.charset.StandardCharsets.UTF_8));
        List<JsonObject> before = QuestV2ClientJournal.runs();
        String outcomeBefore = QuestV2ClientJournal.lastOutcome();
        QuestV2ClientJournal.Mode modeBefore = QuestV2ClientJournal.mode();
        JsonObject malformed = JsonParser.parseString(QuestV2TestJson.requirements(true)).getAsJsonObject()
                .getAsJsonObject("terminal_notice").deepCopy();
        malformed.getAsJsonObject("run").remove("outcome");

        assertThrows(IllegalArgumentException.class, () -> QuestV2ClientJournal.terminal(malformed.toString()));
        assertEquals(before, QuestV2ClientJournal.runs());
        assertEquals(outcomeBefore, QuestV2ClientJournal.lastOutcome());
        assertEquals(modeBefore, QuestV2ClientJournal.mode());
    }

    @Test
    void unknownUsesTheLegacyJournalUntilTheServerSelectsV2() {
        QuestV2ClientJournal.unknown();
        assertEquals(QuestV2ClientJournal.Mode.UNKNOWN, QuestV2ClientJournal.mode());
        assertFalse(QuestJournalScreen.usesV2Presentation(QuestV2ClientJournal.mode()));
        ClientboundQuestV2Payload.handle(ClientboundQuestV2Payload.mode());
        assertEquals(QuestV2ClientJournal.Mode.V2, QuestV2ClientJournal.mode());
        assertTrue(QuestJournalScreen.usesV2Presentation(QuestV2ClientJournal.mode()));
        assertEquals(List.of("Refreshing quests..."), QuestV2JournalPresentation.lines());
        assertNull(QuestV2ClientJournal.runs());
        QuestV2ClientJournal.legacyMode();
        assertEquals(QuestV2ClientJournal.Mode.V2, QuestV2ClientJournal.mode(),
                "a late legacy sync cannot downgrade a marked v2 cohort");
    }

    @Test
    void everyLineInTheLargestExercisedShapeIsReachableByScrolling() {
        List<QuestV2Models.Projection> assembled = new ArrayList<>();
        for (int index = 0; index < 8; index++) assembled.add(projection(index, 16, 16));
        QuestV2ClientJournal.install(new String(QuestV2Protocol.clientJournal(assembled), java.nio.charset.StandardCharsets.UTF_8));
        List<QuestV2JournalPresentation.Line> all = QuestV2JournalPresentation.entries();
        assertTrue(all.size() > 2_000);

        int capacity = 17;
        boolean[] reachable = new boolean[all.size()];
        for (int first = 0; first <= all.size() - capacity; first++) {
            QuestV2JournalPresentation.Page page = QuestV2JournalPresentation.page(first, capacity);
            for (int line = page.firstLine(); line < page.lastLineExclusive(); line++) reachable[line] = true;
        }
        for (int line = 0; line < reachable.length; line++) assertTrue(reachable[line], "unreachable line " + line);
        QuestV2JournalPresentation.Page last = QuestV2JournalPresentation.page(Integer.MAX_VALUE, capacity);
        assertEquals(all.size(), last.lastLineExclusive());
    }

    private static QuestV2Models.Projection projection(int index, int groups, int objectivesPerGroup) {
        List<QuestV2Models.ObjectiveGroup> objectiveGroups = new ArrayList<>();
        for (int group = 0; group < groups; group++) {
            List<QuestV2Models.Objective> objectives = new ArrayList<>();
            for (int objective = 0; objective < objectivesPerGroup; objective++) {
                objectives.add(new QuestV2Models.Objective(UUID.nameUUIDFromBytes(
                        ("objective-" + index + "-" + group + "-" + objective).getBytes()),
                        objective, objectivesPerGroup, objective == objectivesPerGroup));
            }
            objectiveGroups.add(new QuestV2Models.ObjectiveGroup(UUID.nameUUIDFromBytes(
                    ("group-" + index + "-" + group).getBytes()), "all", null, objectives));
        }
        return new QuestV2Models.Projection(UUID.nameUUIDFromBytes(("run-" + index).getBytes()), index,
                "active", null, UUID.nameUUIDFromBytes(("definition-" + index).getBytes()),
                UUID.nameUUIDFromBytes(("version-" + index).getBytes()),
                UUID.nameUUIDFromBytes(("publication-" + index).getBytes()),
                new QuestV2Models.CurrentPosition(UUID.nameUUIDFromBytes(("node-" + index).getBytes()),
                        objectiveGroups, List.of(new QuestV2Models.Choice("choice-" + index, false))));
    }

    private static byte[] journalPage(List<QuestV2Models.Projection> runs, String nextCursor) {
        JsonObject root = JsonParser.parseString(new String(QuestV2Protocol.clientJournal(runs),
                java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
        if (nextCursor == null) root.add("next_cursor", JsonNull.INSTANCE);
        else root.addProperty("next_cursor", nextCursor);
        return root.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
    }
}
