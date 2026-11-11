package com.seggellion.britannia_mod.quest.authority;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class QuestAuthorityEvidenceTest {
    private static final String FIXTURE = "/quest_authority/m8_104_full_envelope_v1.json";
    private static final String FIXTURE_SHA256 =
            "32e1ab3021761926c3d413b408aacdc3c705ba0d800b574a35316a355aedbbc4";
    private static final Map<String, String> SECTION_DOMAINS = Map.of(
            "entity_snapshot", QuestAuthoritySnapshot.ENTITY_DOMAIN,
            "recipe_snapshot", QuestAuthoritySnapshot.RECIPE_DOMAIN,
            "location_manifest", QuestLocationManifest.DOMAIN,
            "dialogue", QuestAuthorityCapabilities.DIALOGUE_DOMAIN,
            "capabilities", QuestAuthorityCapabilities.CAPABILITIES_DOMAIN);

    @Test
    void fullEnvelopeMatchesRailsFixtureBytesAndEveryReceiverDigest() throws Exception {
        byte[] fixtureBytes;
        try (InputStream input = getClass().getResourceAsStream(FIXTURE)) {
            assertNotNull(input, FIXTURE);
            fixtureBytes = input.readAllBytes();
        }
        assertEquals(FIXTURE_SHA256, QuestAuthorityJson.rawSha256(fixtureBytes));

        JsonObject fixture = JsonParser.parseString(new String(fixtureBytes, StandardCharsets.UTF_8))
                .getAsJsonObject();
        JsonObject fixtureEnvelope = fixture.getAsJsonObject("envelope");
        byte[] canonicalBytes = fixtureEnvelope.get("canonical_bytes").getAsString()
                .getBytes(StandardCharsets.US_ASCII);
        JsonObject envelope = QuestAuthorityJson.parseObject(canonicalBytes);
        assertArrayEquals(canonicalBytes, QuestAuthorityJson.canonicalBytes(envelope));
        assertEquals(fixtureEnvelope.get("bytes_sha256").getAsString(),
                QuestAuthorityJson.rawSha256(canonicalBytes));
        assertEquals(fixtureEnvelope.get("byte_length").getAsLong(), canonicalBytes.length);

        JsonObject expected = fixture.getAsJsonObject("expected");
        JsonObject sections = envelope.getAsJsonObject("sections");
        JsonObject sectionDigests = envelope.getAsJsonObject("section_digests");
        SECTION_DOMAINS.forEach((name, domain) -> {
            String digest = QuestAuthorityJson.digest(domain, sections.getAsJsonObject(name));
            assertEquals(expected.getAsJsonObject("section_digests").get(name).getAsString(), digest, name);
            assertEquals(digest, sectionDigests.get(name).getAsString(), name + " wire digest");
        });
        assertEquals(expected.get("fingerprint_digest").getAsString(),
                QuestAuthorityJson.digest(QuestAuthorityFingerprint.DOMAIN,
                        envelope.getAsJsonObject("fingerprint")));
        assertEquals(expected.get("content_digest").getAsString(),
                QuestAuthorityEvidence.contentDigest(envelope.getAsJsonObject("fingerprint"), sectionDigests));
        assertEquals(expected.get("envelope_digest").getAsString(),
                QuestAuthorityJson.digest(QuestAuthorityEvidence.ENVELOPE_DOMAIN, canonicalBytes));

        JsonObject location = fixture.getAsJsonObject("location_manifest");
        assertEquals(location.get("canonical_bytes").getAsString(),
                QuestAuthorityJson.canonicalString(location.getAsJsonObject("document")));
        assertEquals(location.get("digest").getAsString(), QuestAuthorityJson.digest(
                QuestLocationManifest.DOMAIN, location.getAsJsonObject("document")));

        JsonObject datapack = fixture.getAsJsonObject("datapack");
        JsonObject resources = datapack.getAsJsonObject("resources");
        TreeMap<String, String> effectiveFiles = new TreeMap<>();
        resources.entrySet().stream().filter(entry -> !entry.getKey().equals("pack.mcmeta"))
                .forEach(entry -> effectiveFiles.put(entry.getKey(), QuestAuthorityJson.rawSha256(
                        entry.getValue().getAsString().getBytes(StandardCharsets.UTF_8))));
        JsonObject filesDocument = QuestAuthorityFingerprint.datapackFilesDocument(effectiveFiles);
        assertEquals(datapack.get("files_canonical_bytes").getAsString(),
                QuestAuthorityJson.canonicalString(filesDocument));
        assertEquals(datapack.get("files_sha256").getAsString(), QuestAuthorityJson.digest(
                QuestAuthorityFingerprint.DATAPACK_FILES_DOMAIN, filesDocument));
        assertEquals(datapack.get("metadata_sha256").getAsString(), QuestAuthorityJson.rawSha256(
                resources.get("pack.mcmeta").getAsString().getBytes(StandardCharsets.UTF_8)));

        QuestAuthorityFingerprint fingerprint = new QuestAuthorityFingerprint(
                envelope.getAsJsonObject("fingerprint"), expected.get("fingerprint_digest").getAsString());
        byte[] rebuilt = QuestAuthorityEvidence.attested(
                UUID.fromString(envelope.get("session_id").getAsString()), envelope.get("sequence").getAsLong(),
                fingerprint, sections);
        assertArrayEquals(canonicalBytes, rebuilt);
    }

    @Test
    void attestedEnvelopeOmitsLocationSectionAndCapabilityWhenRailsHasNoManifest() throws Exception {
        byte[] fixtureBytes;
        try (InputStream input = getClass().getResourceAsStream(FIXTURE)) {
            assertNotNull(input, FIXTURE);
            fixtureBytes = input.readAllBytes();
        }
        JsonObject fixture = JsonParser.parseString(new String(fixtureBytes, StandardCharsets.UTF_8))
                .getAsJsonObject();
        JsonObject sourceEnvelope = QuestAuthorityJson.parseObject(fixture.getAsJsonObject("envelope")
                .get("canonical_bytes").getAsString().getBytes(StandardCharsets.US_ASCII));
        JsonObject sourceSections = sourceEnvelope.getAsJsonObject("sections");
        QuestAuthorityFingerprint fingerprint = new QuestAuthorityFingerprint(
                sourceEnvelope.getAsJsonObject("fingerprint"), QuestAuthorityJson.digest(
                        QuestAuthorityFingerprint.DOMAIN, sourceEnvelope.getAsJsonObject("fingerprint")));
        QuestAuthorityEvidence.Capture capture = new QuestAuthorityEvidence.Capture(fingerprint,
                snapshot(sourceSections.getAsJsonObject("entity_snapshot"), QuestAuthoritySnapshot.ENTITY_DOMAIN),
                snapshot(sourceSections.getAsJsonObject("recipe_snapshot"), QuestAuthoritySnapshot.RECIPE_DOMAIN));

        JsonObject envelope = QuestAuthorityEvidence.parseForTest(QuestAuthorityEvidence.attested(
                UUID.fromString("11111111-2222-4333-8444-555555555555"), 1L, capture, null));
        JsonObject sections = envelope.getAsJsonObject("sections");
        JsonObject sectionDigests = envelope.getAsJsonObject("section_digests");
        assertEquals(java.util.Set.of("entity_snapshot", "recipe_snapshot", "dialogue", "capabilities"),
                sections.keySet());
        assertEquals(sections.keySet(), sectionDigests.keySet());
        assertFalse(sections.has("location_manifest"));
        assertFalse(sectionDigests.has("location_manifest"));
        assertFalse(sections.getAsJsonObject("capabilities").getAsJsonArray("tokens").asList().stream()
                .anyMatch(value -> value.getAsString().equals(QuestAuthorityCapabilities.LOCATION)));
        assertTrue(sections.has("entity_snapshot") && sections.has("recipe_snapshot")
                && sections.has("dialogue") && sections.has("capabilities"));
    }

    private static QuestAuthoritySnapshot.Document snapshot(JsonObject json, String domain) {
        byte[] canonical = QuestAuthorityJson.canonicalBytes(json);
        return new QuestAuthoritySnapshot.Document(json, canonical, QuestAuthorityJson.digest(domain, canonical));
    }
}
