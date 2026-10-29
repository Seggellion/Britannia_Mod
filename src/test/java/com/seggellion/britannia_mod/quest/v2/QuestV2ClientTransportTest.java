package com.seggellion.britannia_mod.quest.v2;

import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.seggellion.britannia_mod.client.gui.QuestV2JournalPresentation;
import com.seggellion.britannia_mod.client.gui.QuestJournalScreen;
import com.seggellion.britannia_mod.network.NetworkHandler;
import com.seggellion.britannia_mod.network.payload.ClientboundQuestV2Payload;
import com.seggellion.britannia_mod.network.payload.ServerboundQuestV2NoticeAckPayload;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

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
        assertTrue(json.length > QuestV2Protocol.MAX_BODY_BYTES);

        List<ClientboundQuestV2Payload> frames = ClientboundQuestV2Payload.fragments(
                ClientboundQuestV2Payload.Kind.JOURNAL, json);
        assertTrue(frames.size() > 1);
        assertTrue(frames.stream().allMatch(frame -> frame.data().length <= ClientboundQuestV2Payload.MAX_CHUNK_BYTES));
        QuestV2ClientJournal.install(QuestV2Protocol.clientJournal(List.of(source.getFirst())));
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
    void rejectedOffersNeverInvokeTheRegisteredHandlerFollowups() {
        UUID token = UUID.randomUUID();
        QuestV2ClientOffers.install(token, 3);
        QuestV2ClientOffers.State before = QuestV2ClientOffers.state();
        AtomicInteger acknowledgements = new AtomicInteger();
        AtomicInteger openers = new AtomicInteger();

        List<ClientboundQuestV2Payload> invalid = List.of(
                new ClientboundQuestV2Payload(ClientboundQuestV2Payload.Kind.OFFERS,
                        UUID.randomUUID(), 0, 65, new byte[17]),
                new ClientboundQuestV2Payload(ClientboundQuestV2Payload.Kind.OFFERS,
                        UUID.randomUUID(), 0, 1, new byte[16]),
                new ClientboundQuestV2Payload(ClientboundQuestV2Payload.Kind.OFFERS,
                        UUID.randomUUID(), 0, 1, offerBytes(UUID.randomUUID(), 26)));
        invalid.forEach(frame -> dispatch(frame, ignored -> acknowledgements.incrementAndGet(), openers::incrementAndGet));

        assertEquals(before, QuestV2ClientOffers.state());
        assertEquals(0, acknowledgements.get());
        assertEquals(0, openers.get());
    }

    @Test
    void acceptedOffersAndSameTokenCloseInvokeTheOpenerThroughRegisteredHandlerLogic() {
        UUID token = UUID.randomUUID();
        AtomicInteger acknowledgements = new AtomicInteger();
        AtomicInteger openers = new AtomicInteger();

        dispatch(ClientboundQuestV2Payload.offers(token, 2),
                ignored -> acknowledgements.incrementAndGet(), openers::incrementAndGet);
        assertEquals(new QuestV2ClientOffers.State(token, 2), QuestV2ClientOffers.state());
        assertEquals(1, openers.get());

        dispatch(ClientboundQuestV2Payload.offers(token, 0),
                ignored -> acknowledgements.incrementAndGet(), openers::incrementAndGet);
        assertNull(QuestV2ClientOffers.state());
        assertEquals(2, openers.get());
        assertEquals(0, acknowledgements.get());
    }

    @Test
    void fragmentedOffersMayHaveASeventeenByteFinalChunk() {
        UUID token = UUID.randomUUID();
        List<QuestV2Loader.Offer> offers = new ArrayList<>();
        for (int index = 0; index < 11; index++) {
            int summaryBytes = index == 10 ? 1_315 : QuestV2Models.MAX_SUMMARY_BYTES;
            offers.add(new QuestV2Loader.Offer(
                    UUID.nameUUIDFromBytes(("definition-" + index).getBytes()),
                    UUID.nameUUIDFromBytes(("version-" + index).getBytes()),
                    UUID.nameUUIDFromBytes(("publication-" + index).getBytes()),
                    "Offer " + index, "s".repeat(summaryBytes)));
        }
        byte[] json = QuestV2Protocol.clientOffers(token, offers);

        List<ClientboundQuestV2Payload> frames = ClientboundQuestV2Payload.fragments(
                ClientboundQuestV2Payload.Kind.OFFERS, json);
        assertTrue(frames.size() > 1);
        assertEquals(17, frames.getLast().data().length);
        frames.forEach(ClientboundQuestV2Payload::handle);

        assertNotNull(QuestV2ClientOffers.state());
        assertEquals(token, QuestV2ClientOffers.state().token());
        assertEquals(11, QuestV2ClientOffers.state().offers().size());
    }
    @Test
    void onlyAnAcceptedTerminalNoticeAcknowledgesAndNonOffersNeverOpen() {
        AtomicInteger acknowledgements = new AtomicInteger();
        AtomicInteger openers = new AtomicInteger();
        Consumer<ServerboundQuestV2NoticeAckPayload> acknowledgementSender = ignored -> acknowledgements.incrementAndGet();
        dispatch(new ClientboundQuestV2Payload(ClientboundQuestV2Payload.Kind.JOURNAL,
                        UUID.randomUUID(), 1, 2, utf8("{}")), acknowledgementSender, openers::incrementAndGet);
        dispatch(new ClientboundQuestV2Payload(ClientboundQuestV2Payload.Kind.TERMINAL_NOTICE,
                        UUID.randomUUID(), 0, 1, utf8("{}")), acknowledgementSender, openers::incrementAndGet);
        dispatch(new ClientboundQuestV2Payload(ClientboundQuestV2Payload.Kind.MODE,
                        UUID.randomUUID(), 0, 1, new byte[]{99}), acknowledgementSender, openers::incrementAndGet);
        assertEquals(0, acknowledgements.get());
        assertEquals(0, openers.get());

        JsonObject notice = JsonParser.parseString(QuestV2TestJson.requirements(true)).getAsJsonObject()
                .getAsJsonObject("terminal_notice");
        dispatch(ClientboundQuestV2Payload.fragments(ClientboundQuestV2Payload.Kind.TERMINAL_NOTICE,
                        utf8(notice.toString())).getFirst(), acknowledgementSender, openers::incrementAndGet);
        assertEquals(1, acknowledgements.get());
        assertEquals(0, openers.get());
    }

    @Test
    void inconsistentTransferIsLoggedWithoutDiscardingTheActiveAssembly() {
        byte[] journal = largeJournal(21);
        List<ClientboundQuestV2Payload> frames = ClientboundQuestV2Payload.fragments(
                ClientboundQuestV2Payload.Kind.JOURNAL, journal);
        List<String> reasons = new ArrayList<>();
        handleWithWarnings(frames.getFirst(), reasons);
        ClientboundQuestV2Payload second = frames.get(1);
        handleWithWarnings(new ClientboundQuestV2Payload(second.kind(), second.transferId(), second.chunkIndex(),
                second.chunkCount() + 1, second.data()), reasons);
        for (int index = 1; index < frames.size(); index++) handleWithWarnings(frames.get(index), reasons);

        assertEquals(List.of("inconsistent_transfer"), reasons);
        assertEquals(21, QuestV2ClientJournal.runs().getFirst().getAsJsonObject("run").get("revision").getAsInt());
    }

    @Test
    void unknownAndSupersededTransferChunksAreLoggedWithoutChangingTheActiveAssembly() {
        List<String> reasons = new ArrayList<>();
        handleWithWarnings(new ClientboundQuestV2Payload(ClientboundQuestV2Payload.Kind.JOURNAL,
                UUID.randomUUID(), 1, 2, utf8("ignored")), reasons);

        List<ClientboundQuestV2Payload> oldFrames = ClientboundQuestV2Payload.fragments(
                ClientboundQuestV2Payload.Kind.JOURNAL, largeJournal(22));
        List<ClientboundQuestV2Payload> replacement = ClientboundQuestV2Payload.fragments(
                ClientboundQuestV2Payload.Kind.JOURNAL, largeJournal(23));
        handleWithWarnings(oldFrames.getFirst(), reasons);
        handleWithWarnings(replacement.getFirst(), reasons);
        handleWithWarnings(oldFrames.get(1), reasons);
        for (int index = 1; index < replacement.size(); index++) handleWithWarnings(replacement.get(index), reasons);

        assertEquals(List.of("unknown_transfer", "unknown_transfer"), reasons);
        assertEquals(23, QuestV2ClientJournal.runs().getFirst().getAsJsonObject("run").get("revision").getAsInt());
    }

    @Test
    void duplicateChunkIsLoggedAndTheFirstBytesCompleteTheTransfer() {
        List<ClientboundQuestV2Payload> frames = ClientboundQuestV2Payload.fragments(
                ClientboundQuestV2Payload.Kind.JOURNAL, largeJournal(24));
        List<String> reasons = new ArrayList<>();
        ClientboundQuestV2Payload first = frames.getFirst();
        handleWithWarnings(first, reasons);
        byte[] different = first.data();
        different[0] ^= 1;
        handleWithWarnings(new ClientboundQuestV2Payload(first.kind(), first.transferId(), first.chunkIndex(),
                first.chunkCount(), different), reasons);
        for (int index = 1; index < frames.size(); index++) handleWithWarnings(frames.get(index), reasons);

        assertEquals(List.of("duplicate_chunk"), reasons);
        assertEquals(24, QuestV2ClientJournal.runs().getFirst().getAsJsonObject("run").get("revision").getAsInt());
    }

    @Test
    void everyDroppedFrameReportsItsDistinctReason() {
        List<String> reasons = new ArrayList<>();
        handleWithWarnings(new ClientboundQuestV2Payload(ClientboundQuestV2Payload.Kind.MODE,
                UUID.randomUUID(), 0, 1, new byte[]{99}), reasons);
        handleWithWarnings(new ClientboundQuestV2Payload(ClientboundQuestV2Payload.Kind.JOURNAL,
                UUID.randomUUID(), 1, 2, utf8("unknown")), reasons);

        List<ClientboundQuestV2Payload> frames = ClientboundQuestV2Payload.fragments(
                ClientboundQuestV2Payload.Kind.JOURNAL, largeJournal(25));
        ClientboundQuestV2Payload first = frames.getFirst();
        handleWithWarnings(first, reasons);
        handleWithWarnings(new ClientboundQuestV2Payload(first.kind(), first.transferId(), 1,
                first.chunkCount() + 1, utf8("inconsistent")), reasons);
        handleWithWarnings(first, reasons);
        ClientboundQuestV2Payload.resetIncompleteTransfers();
        handleWithWarnings(ClientboundQuestV2Payload.fragments(ClientboundQuestV2Payload.Kind.JOURNAL,
                utf8("{}" )).getFirst(), reasons);

        assertEquals(List.of("invalid_frame", "unknown_transfer", "inconsistent_transfer",
                "duplicate_chunk", "invalid_payload"), reasons);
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
    void malformedUtf8JournalTransfersAreDroppedWithoutChangingClientState() {
        installJournal(QuestV2Protocol.clientJournal(List.of(QuestV2TestJson.projection(false))));
        List<JsonObject> before = QuestV2ClientJournal.runs();
        String outcomeBefore = QuestV2ClientJournal.lastOutcome();
        QuestV2ClientJournal.Mode modeBefore = QuestV2ClientJournal.mode();

        for (byte[] malformed : malformedUtf8Sequences()) {
            byte[] frame = rawJson("{\"contract_version\":2,\"runs\":[{\"label\":\"", malformed, "\"}]}");
            for (ClientboundQuestV2Payload fragment : ClientboundQuestV2Payload.fragments(
                    ClientboundQuestV2Payload.Kind.JOURNAL, frame)) {
                assertNull(assertDoesNotThrow(() -> ClientboundQuestV2Payload.handle(fragment)));
            }
            assertEquals(before, QuestV2ClientJournal.runs());
            assertEquals(outcomeBefore, QuestV2ClientJournal.lastOutcome());
            assertEquals(modeBefore, QuestV2ClientJournal.mode());
        }
    }

    @Test
    void malformedUtf8TerminalTransfersAreDroppedWithoutAcknowledgementOrMutation() {
        installJournal(QuestV2Protocol.clientJournal(List.of(QuestV2TestJson.projection(false))));
        List<JsonObject> before = QuestV2ClientJournal.runs();
        String outcomeBefore = QuestV2ClientJournal.lastOutcome();
        QuestV2ClientJournal.Mode modeBefore = QuestV2ClientJournal.mode();

        for (byte[] malformed : malformedUtf8Sequences()) {
            byte[] frame = rawJson(
                    "{\"contract_version\":2,\"run\":{\"public_id\":\"" + QuestV2TestJson.RUN
                            + "\",\"status\":\"terminal\",\"revision\":4,\"outcome\":\"s",
                    malformed, "uccess\"}}");
            for (ClientboundQuestV2Payload fragment : ClientboundQuestV2Payload.fragments(
                    ClientboundQuestV2Payload.Kind.TERMINAL_NOTICE, frame)) {
                assertNull(assertDoesNotThrow(() -> ClientboundQuestV2Payload.handle(fragment)));
            }
            assertEquals(before, QuestV2ClientJournal.runs());
            assertEquals(outcomeBefore, QuestV2ClientJournal.lastOutcome());
            assertEquals(modeBefore, QuestV2ClientJournal.mode());
        }
    }

    @Test
    void splitFourByteUtf8CharacterSurvivesJournalReassemblyByteExactly() {
        String prefix = "{\"contract_version\":2,\"runs\":[{\"label\":\"";
        int padding = ClientboundQuestV2Payload.MAX_CHUNK_BYTES - 2
                - prefix.getBytes(java.nio.charset.StandardCharsets.UTF_8).length;
        String label = "a".repeat(padding) + "\ud83d\ude00";
        byte[] json = (prefix + label + "\"}]}").getBytes(java.nio.charset.StandardCharsets.UTF_8);
        List<ClientboundQuestV2Payload> fragments = ClientboundQuestV2Payload.fragments(
                ClientboundQuestV2Payload.Kind.JOURNAL, json);

        assertEquals(2, fragments.size());
        assertEquals(ClientboundQuestV2Payload.MAX_CHUNK_BYTES, fragments.getFirst().data().length);
        fragments.forEach(ClientboundQuestV2Payload::handle);

        String installed = QuestV2ClientJournal.runs().getFirst().get("label").getAsString();
        assertEquals(label, installed);
        assertArrayEquals(label.getBytes(java.nio.charset.StandardCharsets.UTF_8),
                installed.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    @Test
    void literalReplacementCharacterAndValidTerminalNoticeAreAccepted() {
        byte[] replacement = "\ufffd".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        assertArrayEquals(new byte[]{(byte) 0xef, (byte) 0xbf, (byte) 0xbd}, replacement);
        installJournal(rawJson("{\"contract_version\":2,\"runs\":[{\"label\":\"", replacement, "\"}]}"));
        assertEquals("\ufffd", QuestV2ClientJournal.runs().getFirst().get("label").getAsString());

        QuestV2ClientJournal.unknown();
        JsonObject notice = JsonParser.parseString(QuestV2TestJson.requirements(true)).getAsJsonObject()
                .getAsJsonObject("terminal_notice");
        List<ClientboundQuestV2Payload> fragments = ClientboundQuestV2Payload.fragments(
                ClientboundQuestV2Payload.Kind.TERMINAL_NOTICE,
                notice.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
        assertEquals(1, fragments.size());
        var acknowledgement = ClientboundQuestV2Payload.handle(fragments.getFirst());
        assertNotNull(acknowledgement);
        assertEquals(QuestV2TestJson.RUN, acknowledgement.runPublicId());
        assertEquals(4, acknowledgement.revision());
        assertEquals("success", acknowledgement.outcome());
    }

    @Test
    void verbatimNonCanonicalTerminalNoticeIsAcceptedRemovedShownAndAcknowledged() {
        installJournal(QuestV2Protocol.clientJournal(List.of(QuestV2TestJson.projection(false))));
        byte[] notice = utf8(QuestV2TestJson.nonCanonicalTerminalNotice());
        List<ClientboundQuestV2Payload> fragments = ClientboundQuestV2Payload.fragments(
                ClientboundQuestV2Payload.Kind.TERMINAL_NOTICE, notice);

        assertEquals(1, fragments.size());
        ServerboundQuestV2NoticeAckPayload acknowledgement = ClientboundQuestV2Payload.handle(fragments.getFirst());

        assertNotNull(acknowledgement);
        assertEquals(QuestV2TestJson.RUN, acknowledgement.runPublicId());
        assertEquals(4, acknowledgement.revision());
        assertEquals("success", acknowledgement.outcome());
        assertTrue(QuestV2ClientJournal.runs().isEmpty());
        assertEquals("success", QuestV2ClientJournal.lastOutcome());
    }

    @Test
    void deeplyNestedJournalAndTerminalTransfersAreDroppedWithoutEscapingOrMutation() {
        installJournal(QuestV2Protocol.clientJournal(List.of(QuestV2TestJson.projection(false))));
        List<JsonObject> before = QuestV2ClientJournal.runs();
        QuestV2ClientJournal.Mode modeBefore = QuestV2ClientJournal.mode();
        byte[] nested = nestedJson(10_000);

        for (ClientboundQuestV2Payload.Kind kind : List.of(
                ClientboundQuestV2Payload.Kind.JOURNAL,
                ClientboundQuestV2Payload.Kind.TERMINAL_NOTICE)) {
            for (ClientboundQuestV2Payload fragment : ClientboundQuestV2Payload.fragments(kind, nested)) {
                assertNull(assertDoesNotThrow(() -> ClientboundQuestV2Payload.handle(fragment)));
            }
            assertEquals(before, QuestV2ClientJournal.runs());
            assertNull(QuestV2ClientJournal.lastOutcome());
            assertEquals(modeBefore, QuestV2ClientJournal.mode());
        }
    }

    @Test
    void terminalNoticeAfterStructurallyIncompleteJournalIsDroppedTotally() {
        installJournal(utf8("{\"contract_version\":2,\"runs\":[{}]}"));
        List<JsonObject> before = QuestV2ClientJournal.runs();
        QuestV2ClientJournal.Mode modeBefore = QuestV2ClientJournal.mode();
        byte[] notice = JsonParser.parseString(QuestV2TestJson.requirements(true)).getAsJsonObject()
                .getAsJsonObject("terminal_notice").toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);

        for (ClientboundQuestV2Payload fragment : ClientboundQuestV2Payload.fragments(
                ClientboundQuestV2Payload.Kind.TERMINAL_NOTICE, notice)) {
            assertNull(assertDoesNotThrow(() -> ClientboundQuestV2Payload.handle(fragment)));
        }
        assertEquals(before, QuestV2ClientJournal.runs());
        assertNull(QuestV2ClientJournal.lastOutcome());
        assertEquals(modeBefore, QuestV2ClientJournal.mode());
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
        QuestV2ClientJournal.install(QuestV2Protocol.clientJournal(List.of(QuestV2TestJson.projection(false))));
        List<JsonObject> before = QuestV2ClientJournal.runs();
        String outcomeBefore = QuestV2ClientJournal.lastOutcome();
        QuestV2ClientJournal.Mode modeBefore = QuestV2ClientJournal.mode();
        JsonObject malformed = JsonParser.parseString(QuestV2TestJson.requirements(true)).getAsJsonObject()
                .getAsJsonObject("terminal_notice").deepCopy();
        malformed.getAsJsonObject("run").remove("outcome");

        assertThrows(IllegalArgumentException.class, () -> QuestV2ClientJournal.terminal(utf8(malformed.toString())));
        assertEquals(before, QuestV2ClientJournal.runs());
        assertEquals(outcomeBefore, QuestV2ClientJournal.lastOutcome());
        assertEquals(modeBefore, QuestV2ClientJournal.mode());
    }

    @Test
    void round16TerminalAndJournalNumbersAreExactAndMutationIsAtomic() {
        QuestV2ClientJournal.install(QuestV2Protocol.clientJournal(List.of(QuestV2TestJson.projection(false))));
        List<JsonObject> terminalBefore = QuestV2ClientJournal.runs();
        String validNotice = JsonParser.parseString(QuestV2TestJson.requirements(true)).getAsJsonObject()
                .getAsJsonObject("terminal_notice").toString();

        for (String bad : List.of("2.5", "4294967298", "-2", "\"2\"")) {
            String frame = validNotice.replaceFirst("\"contract_version\":2", "\"contract_version\":" + bad);
            assertThrows(IllegalArgumentException.class, () -> QuestV2ClientJournal.terminal(utf8(frame)), bad);
            assertEquals(terminalBefore, QuestV2ClientJournal.runs(), bad);
            assertNull(QuestV2ClientJournal.lastOutcome(), bad);
        }
        for (String bad : List.of("4.5", "9223372036854775808")) {
            String frame = validNotice.replaceFirst("\"revision\":4", "\"revision\":" + bad);
            assertThrows(IllegalArgumentException.class, () -> QuestV2ClientJournal.terminal(utf8(frame)), bad);
            assertEquals(terminalBefore, QuestV2ClientJournal.runs(), bad);
        }
        for (String good : List.of("2", "2.0", "2e0")) {
            QuestV2ClientJournal.install(QuestV2Protocol.clientJournal(List.of(QuestV2TestJson.projection(false))));
            String frame = validNotice.replaceFirst("\"contract_version\":2", "\"contract_version\":" + good)
                    .replaceFirst("\"revision\":4", "\"revision\":4.0");
            assertNotNull(QuestV2ClientJournal.terminal(utf8(frame)), good);
        }

        QuestV2ClientJournal.install(QuestV2Protocol.clientJournal(List.of(QuestV2TestJson.projection(false))));
        List<JsonObject> journalBefore = QuestV2ClientJournal.runs();
        String journal = new String(QuestV2Protocol.clientJournal(List.of()), java.nio.charset.StandardCharsets.UTF_8);
        for (String bad : List.of("2.5", "4294967298")) {
            String frame = journal.replaceFirst("\"contract_version\":2", "\"contract_version\":" + bad);
            assertThrows(IllegalArgumentException.class, () -> QuestV2ClientJournal.install(utf8(frame)), bad);
            assertEquals(journalBefore, QuestV2ClientJournal.runs(), bad);
        }
        assertThrows(IllegalArgumentException.class,
                () -> QuestV2ClientJournal.install(utf8("{\"contract_version\":2,\"runs\":[}]}")));
        assertEquals(journalBefore, QuestV2ClientJournal.runs());
    }

    @Test
    void round16OffersStateDisablesSubmissionUntilSameTokenReplyAndClosesOnZeroCount() {
        UUID first = UUID.randomUUID(), replacement = UUID.randomUUID();
        QuestV2ClientOffers.clear();
        QuestV2ClientOffers.install(first, 2);
        assertTrue(beginOfferSubmission(first));
        assertFalse(beginOfferSubmission(first));
        assertFalse(canAcceptOffer());
        QuestV2ClientOffers.install(first, 2);
        assertTrue(canAcceptOffer());
        QuestV2ClientOffers.install(first, 0);
        assertNull(QuestV2ClientOffers.state());
        QuestV2ClientOffers.install(replacement, 0);
        assertEquals(replacement, QuestV2ClientOffers.state().token());
        assertEquals(0, QuestV2ClientOffers.state().count());
        assertFalse(canAcceptOffer());
        QuestV2ClientOffers.install(UUID.randomUUID(), 1);
        assertEquals(1, QuestV2ClientOffers.state().count());
        assertTrue(canAcceptOffer());
        QuestV2ClientOffers.clear();
    }

    private static boolean beginOfferSubmission(UUID token) {
        try {
            return (boolean) QuestV2ClientOffers.class.getMethod("beginSubmission", UUID.class).invoke(null, token);
        } catch (ReflectiveOperationException missing) {
            throw new AssertionError("client offer state has no submission latch", missing);
        }
    }

    private static boolean canAcceptOffer() {
        try {
            return (boolean) QuestV2ClientOffers.class.getMethod("canAccept").invoke(null);
        } catch (ReflectiveOperationException missing) {
            throw new AssertionError("client offer state cannot expose whether accepting is enabled", missing);
        }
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
        QuestV2ClientJournal.install(QuestV2Protocol.clientJournal(assembled));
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

    private static void installJournal(byte[] json) {
        ClientboundQuestV2Payload.fragments(ClientboundQuestV2Payload.Kind.JOURNAL, json)
                .forEach(ClientboundQuestV2Payload::handle);
    }

    private static List<byte[]> malformedUtf8Sequences() {
        return List.of(
                new byte[]{(byte) 0xff},
                new byte[]{(byte) 0xc0, (byte) 0xaf},
                new byte[]{(byte) 0xe2, (byte) 0x82},
                new byte[]{(byte) 0xed, (byte) 0xa0, (byte) 0x80});
    }

    private static byte[] rawJson(String prefix, byte[] raw, String suffix) {
        byte[] before = prefix.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        byte[] after = suffix.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        byte[] combined = java.util.Arrays.copyOf(before, before.length + raw.length + after.length);
        System.arraycopy(raw, 0, combined, before.length, raw.length);
        System.arraycopy(after, 0, combined, before.length + raw.length, after.length);
        return combined;
    }

    private static byte[] utf8(String value) {
        return value.getBytes(java.nio.charset.StandardCharsets.UTF_8);
    }

    private static byte[] offerBytes(UUID token, int count) {
        return java.nio.ByteBuffer.allocate(17).putLong(token.getMostSignificantBits())
                .putLong(token.getLeastSignificantBits()).put((byte) count).array();
    }

    private static byte[] largeJournal(int revision) {
        return QuestV2Protocol.clientJournal(java.util.Collections.nCopies(120, projection(revision, 2, 2)));
    }

    private static void dispatch(ClientboundQuestV2Payload payload,
                                 Consumer<ServerboundQuestV2NoticeAckPayload> acknowledgementSender,
                                 Runnable offerOpener) {
        NetworkHandler.dispatchQuestV2Payload(payload, acknowledgementSender, offerOpener);
    }

    private static void handleWithWarnings(ClientboundQuestV2Payload payload, List<String> reasons) {
        ClientboundQuestV2Payload.handle(payload, reasons::add);
    }

    private static byte[] nestedJson(int depth) {
        return utf8("[".repeat(depth) + "0" + "]".repeat(depth));
    }
}
