package com.seggellion.britannia_mod.quest.v2;

import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.seggellion.britannia_mod.client.gui.QuestV2JournalPresentation;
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
        QuestV2ClientJournal.unknown();
    }

    @Test
    void multiPageSizedProjectionIsFramedAndInstalledOnlyWhenComplete() {
        List<QuestV2Models.Projection> source = new ArrayList<>();
        for (int index = 0; index < 120; index++) source.add(projection(index, 2, 2));
        byte[] firstPage = journalPage(source.subList(0, 60), "second");
        byte[] secondPage = journalPage(source.subList(60, 120), null);
        assertTrue(firstPage.length <= QuestV2Protocol.MAX_BODY_BYTES);
        assertTrue(secondPage.length <= QuestV2Protocol.MAX_BODY_BYTES);
        List<QuestV2Models.Projection> assembled = new ArrayList<>();
        assembled.addAll(QuestV2Protocol.parseJournal(firstPage).runs());
        assembled.addAll(QuestV2Protocol.parseJournal(secondPage).runs());
        byte[] json = QuestV2Protocol.clientJournal(assembled);
        assertTrue(json.length > 65_536, "test projection must exceed the former writeUtf limit");

        List<ClientboundQuestV2Payload> frames = ClientboundQuestV2Payload.fragments(
                ClientboundQuestV2Payload.Kind.JOURNAL, json);
        assertTrue(frames.size() > 1);
        assertTrue(frames.stream().allMatch(frame -> frame.data().length <= ClientboundQuestV2Payload.MAX_CHUNK_BYTES));
        for (int index = 0; index < frames.size() - 1; index++) ClientboundQuestV2Payload.handle(frames.get(index));
        assertNull(QuestV2ClientJournal.runs(), "partial transport must leave the prior projection untouched");
        ClientboundQuestV2Payload.handle(frames.getLast());
        assertEquals(120, QuestV2ClientJournal.runs().size());
    }

    @Test
    void unknownAndV2WithoutAProjectionNeverSelectLegacyMode() {
        QuestV2ClientJournal.unknown();
        assertEquals(QuestV2ClientJournal.Mode.UNKNOWN, QuestV2ClientJournal.mode());
        assertEquals(List.of("Refreshing quests..."), QuestV2JournalPresentation.lines());
        ClientboundQuestV2Payload.handle(ClientboundQuestV2Payload.mode());
        assertEquals(QuestV2ClientJournal.Mode.V2, QuestV2ClientJournal.mode());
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
