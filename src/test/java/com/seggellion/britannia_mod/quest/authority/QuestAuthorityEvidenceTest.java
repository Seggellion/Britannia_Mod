package com.seggellion.britannia_mod.quest.authority;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

class QuestAuthorityEvidenceTest {
    private static final byte[] CANONICAL_LOCATION_MANIFEST = ("{\"canonicalization\":\"uc-attest-json/v1\"," +
            "\"detector_schema_version\":1,\"domain\":\"uc-attest/location-manifest/v1\",\"entries\":[" +
            "{\"dimension\":\"minecraft:overworld\",\"public_id\":\"gametest_location\"," +
            "\"radius\":5,\"x\":0,\"y\":64,\"z\":0}]}").getBytes(StandardCharsets.US_ASCII);

    @Test
    void fullEnvelopeMatchesReceiverRecomputedDigests() {
        JsonObject fingerprintDocument = JsonParser.parseString("{\"datapacks\":[]," +
                "\"loader\":{\"family\":\"neoforge\",\"version\":\"21.1.72\"},\"minecraft_version\":\"1.21.1\"," +
                "\"mods\":[],\"schema\":\"uc-attest/fingerprint/v1\",\"uc_mod\":{\"build\":\"fixture\"," +
                "\"file_sha256\":\"0\",\"mod_id\":\"britannia_mod\",\"version\":\"0.1.9\"}}")
                .getAsJsonObject();
        QuestAuthorityFingerprint fingerprint = new QuestAuthorityFingerprint(fingerprintDocument,
                QuestAuthorityJson.digest(QuestAuthorityFingerprint.DOMAIN, fingerprintDocument));
        QuestAuthoritySnapshot.Document entities = QuestAuthoritySnapshot.entities(List.of("minecraft:pig"));
        JsonObject recipe = JsonParser.parseString("{\"id\":\"minecraft:oak_planks\"," +
                "\"inputs\":[{\"alternatives\":[{\"item\":\"minecraft:oak_log\"}]}]," +
                "\"output\":{\"count\":4,\"item\":\"minecraft:oak_planks\"}," +
                "\"serializer\":\"minecraft:crafting_shapeless\",\"support\":\"supported\"}").getAsJsonObject();
        QuestAuthoritySnapshot.Document recipes = QuestAuthoritySnapshot.recipesFromEntries(List.of(recipe));
        QuestLocationManifest manifest = QuestLocationManifest.parse(CANONICAL_LOCATION_MANIFEST);

        JsonObject envelope = QuestAuthorityEvidence.parseForTest(QuestAuthorityEvidence.attested(
                UUID.fromString("11111111-2222-4333-8444-555555555555"), 7,
                new QuestAuthorityEvidence.Capture(fingerprint, entities, recipes), manifest));
        JsonObject sections = envelope.getAsJsonObject("sections");
        JsonObject digests = envelope.getAsJsonObject("section_digests");
        assertEquals(QuestAuthorityJson.digest(QuestAuthoritySnapshot.ENTITY_DOMAIN,
                sections.getAsJsonObject("entity_snapshot")), digests.get("entity_snapshot").getAsString());
        assertEquals(QuestAuthorityJson.digest(QuestAuthoritySnapshot.RECIPE_DOMAIN,
                sections.getAsJsonObject("recipe_snapshot")), digests.get("recipe_snapshot").getAsString());
        assertEquals(QuestAuthorityJson.digest(QuestLocationManifest.DOMAIN,
                sections.getAsJsonObject("location_manifest")), digests.get("location_manifest").getAsString());
        assertEquals(manifest.digest(), sections.getAsJsonObject("location_manifest")
                .get("manifest_digest").getAsString());
        assertEquals(fingerprint.digest(), QuestAuthorityJson.digest(QuestAuthorityFingerprint.DOMAIN,
                envelope.getAsJsonObject("fingerprint")));

        JsonObject content = new JsonObject();
        content.addProperty("fingerprint_digest", fingerprint.digest());
        content.add("section_digests", digests.deepCopy());
        assertEquals(QuestAuthorityJson.digest(QuestAuthorityEvidence.CONTENT_DOMAIN, content),
                envelope.get("content_digest").getAsString());
    }
}
