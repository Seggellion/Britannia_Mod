package com.seggellion.britannia_mod.quest.v2;

import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/** AUDIT REPRODUCTIONS. Each asserts refusal; a failure reproduces a lenient decode. */
class AuditProtocolReproTest {
    private static byte[] utf8(String value) { return value.getBytes(StandardCharsets.UTF_8); }

    @Test void auditB1MalformedUtf8IsRefused() {
        String text = QuestV2TestJson.journal(null, false);
        byte[] bytes = utf8(text);
        bytes[text.indexOf(QuestV2TestJson.CHOICE)] = (byte) 0xFF;
        assertThrows(RuntimeException.class, () -> QuestV2Protocol.parseJournal(bytes));
    }

    @Test void auditB2CommentIsRefused() {
        String text = QuestV2TestJson.journal(null, false).replaceFirst("\\{", "{/* not JSON */");
        assertThrows(RuntimeException.class, () -> QuestV2Protocol.parseJournal(utf8(text)));
    }

    @Test void auditB3UnquotedStringIsRefused() {
        String text = QuestV2TestJson.journal(null, false);
        assertTrue(text.contains("\"status\":\"active\""), text);
        String unquoted = text.replace("\"status\":\"active\"", "\"status\":active");
        assertThrows(RuntimeException.class, () -> QuestV2Protocol.parseJournal(utf8(unquoted)));
    }

    @Test void auditB4SingleQuotedStringIsRefused() {
        String text = QuestV2TestJson.journal(null, false).replace("\"status\":\"active\"", "'status':'active'");
        assertThrows(RuntimeException.class, () -> QuestV2Protocol.parseJournal(utf8(text)));
    }

    @Test void auditB5DuplicateKeyIsRefused() {
        JsonObject request = new JsonObject(); request.addProperty("contract_version", 2);
        request.addProperty("run_public_id", QuestV2TestJson.RUN.toString());
        request.addProperty("command_replay_identity", UUID.randomUUID().toString());
        request.addProperty("request_uuid", UUID.randomUUID().toString());
        request.addProperty("expected_revision", 0);
        JsonObject command = new JsonObject(); command.addProperty("kind", "choose");
        command.addProperty("choice_key", QuestV2TestJson.CHOICE); request.add("command", command);
        byte[] body = utf8(request.toString());
        String applied = QuestV2TestJson.applied(body);
        assertTrue(applied.contains("\"result\":\"applied\""), applied);
        String duplicate = applied.replace("\"result\":\"applied\"", "\"result\":\"refused\",\"result\":\"applied\"");
        assertThrows(RuntimeException.class,
                () -> QuestV2Protocol.terminalAnswer(QuestV2QueueStore.Kind.COMMAND, body, 200, utf8(duplicate)));
    }

    @Test void auditB6TrailingContentIsRefused() {
        String text = QuestV2TestJson.journal(null, false) + " {}";
        assertThrows(RuntimeException.class, () -> QuestV2Protocol.parseJournal(utf8(text)));
    }

    private static final String LONE_SURROGATE_ESCAPE = (char) 92 + "ud800";

    @Test void auditB7EscapedLoneSurrogateIsRefused() {
        String text = QuestV2TestJson.journal(null, false).replace(QuestV2TestJson.CHOICE, LONE_SURROGATE_ESCAPE);
        assertTrue(text.contains(LONE_SURROGATE_ESCAPE), text);
        assertThrows(RuntimeException.class, () -> QuestV2Protocol.parseJournal(utf8(text)));
    }

    @Test void auditB7bLoneSurrogateIsNotRelayedAsQuestionMark() {
        String text = QuestV2TestJson.journal(null, false).replace(QuestV2TestJson.CHOICE, LONE_SURROGATE_ESCAPE);
        QuestV2Models.JournalPage page;
        try { page = QuestV2Protocol.parseJournal(utf8(text)); } catch (RuntimeException refused) { return; }
        String relayed = new String(QuestV2Protocol.clientJournal(page.runs()), StandardCharsets.UTF_8);
        assertFalse(relayed.contains("\"key\":\"?\""), "a lone surrogate was relayed as ?: " + relayed);
    }

    @Test void auditD1EveryMalformedUtf8FormIsRefusedInEveryRelayedField() {
        List<byte[]> malformed = List.of(
                new byte[]{(byte) 0xff},
                new byte[]{(byte) 0xc0, (byte) 0xaf},
                new byte[]{(byte) 0xe2, (byte) 0x82},
                new byte[]{(byte) 0xed, (byte) 0xa0, (byte) 0x80});
        for (byte[] sequence : malformed) {
            String journal = QuestV2TestJson.journal("cursor-marker", false);
            assertThrows(IllegalArgumentException.class, () -> QuestV2Protocol.parseJournal(
                    replaceBytes(journal, QuestV2TestJson.CHOICE, sequence)));
            assertThrows(IllegalArgumentException.class, () -> QuestV2Protocol.parseJournal(
                    replaceBytes(journal, "cursor-marker", sequence)));

            String requirements = QuestV2TestJson.requirements(false);
            assertThrows(IllegalArgumentException.class, () -> QuestV2Protocol.parseRequirements(
                    replaceBytes(requirements, "minecraft:apple", sequence)));
            assertThrows(IllegalArgumentException.class, () -> QuestV2Protocol.parseRequirements(
                    replaceBytes(requirements, "64000000-0000-4000-8000-000000000001", sequence)));
        }
    }

    @Test void auditD2EveryUnpairedSurrogateShapeIsRefusedInChoiceAndRequirement() {
        for (String escape : List.of((char) 92 + "ud800", (char) 92 + "udc00",
                (char) 92 + "udc00" + (char) 92 + "ud800")) {
            assertThrows(IllegalArgumentException.class, () -> QuestV2Protocol.parseJournal(utf8(
                    QuestV2TestJson.journal(null, false).replace(QuestV2TestJson.CHOICE, escape))));
            assertThrows(IllegalArgumentException.class, () -> QuestV2Protocol.parseRequirements(utf8(
                    QuestV2TestJson.requirements(false).replace("minecraft:apple", escape))));
        }
    }

    @Test void auditD2cValidPairAndLiteralReplacementCharacterArePreserved() {
        for (String value : List.of("\ud83d\ude00", "\ufffd")) {
            QuestV2Models.JournalPage parsed = QuestV2Protocol.parseJournal(utf8(
                    QuestV2TestJson.journal(null, false).replace(QuestV2TestJson.CHOICE, value)));
            assertEquals(value, parsed.runs().getFirst().currentPosition().choices().getFirst().key());
            String relayed = new String(QuestV2Protocol.clientJournal(parsed.runs()), StandardCharsets.UTF_8);
            assertEquals(value, com.google.gson.JsonParser.parseString(relayed).getAsJsonObject()
                    .getAsJsonArray("runs").get(0).getAsJsonObject().getAsJsonObject("current_position")
                    .getAsJsonArray("choices").get(0).getAsJsonObject().get("key").getAsString());
        }
    }

    @Test void auditD3EveryLenientSyntaxExtensionIsRefused() {
        String journal = QuestV2TestJson.journal(null, false);
        for (String malformed : List.of(
                ")]}'\n" + journal,
                journal.replaceFirst("\"status\":\"active\"", "\"status\"=\"active\""),
                journal.replaceFirst("\"status\":\"active\"", "\"status\"=>\"active\""))) {
            assertThrows(IllegalArgumentException.class, () -> QuestV2Protocol.parseJournal(utf8(malformed)));
        }
        String duplicateVersion = journal.replaceFirst("\\{", "{\"contract_version\":2,");
        assertThrows(IllegalArgumentException.class, () -> QuestV2Protocol.parseJournal(utf8(duplicateVersion)));
    }

    @Test void strictJsonAcceptsFixturesAndDepth64ButRefusesDeeperDocumentsWithoutOverflow() throws Exception {
        for (String fixture : List.of("capability_matrix.json", "client_projection.json", "command_refusals.json",
                "command_replay.json", "handin_envelopes.json", "journal.json", "new_run_pins.json",
                "observation_receipts.json", "observation_replay.json", "requirements.json")) {
            var resource = AuditProtocolReproTest.class.getClassLoader()
                    .getResource("quest_platform_contract/v2-r2/" + fixture);
            assertNotNull(resource, fixture);
            byte[] bytes = Files.readAllBytes(Path.of(resource.toURI()));
            assertDoesNotThrow(() -> QuestV2StrictJson.read(bytes), fixture);
        }
        assertDoesNotThrow(() -> QuestV2StrictJson.read(nestedJson(QuestV2StrictJson.MAX_NESTING_DEPTH)));
        assertThrows(IllegalArgumentException.class,
                () -> QuestV2StrictJson.read(nestedJson(QuestV2StrictJson.MAX_NESTING_DEPTH + 1)));
        assertThrows(IllegalArgumentException.class, () -> QuestV2StrictJson.read(nestedJson(10_000)));
    }

    private static byte[] replaceBytes(String text, String marker, byte[] replacement) {
        byte[] source = utf8(text);
        byte[] target = utf8(marker);
        int offset = text.indexOf(marker);
        assertTrue(offset >= 0, marker);
        byte[] result = new byte[source.length - target.length + replacement.length];
        System.arraycopy(source, 0, result, 0, offset);
        System.arraycopy(replacement, 0, result, offset, replacement.length);
        System.arraycopy(source, offset + target.length, result, offset + replacement.length,
                source.length - offset - target.length);
        return result;
    }

    private static byte[] nestedJson(int depth) {
        return utf8("[".repeat(depth) + "0" + "]".repeat(depth));
    }
}
