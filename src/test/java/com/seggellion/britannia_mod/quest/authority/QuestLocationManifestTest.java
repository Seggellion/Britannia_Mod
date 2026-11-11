package com.seggellion.britannia_mod.quest.authority;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class QuestLocationManifestTest {
    private static final String FIXTURE_PATH = "/quest_authority/m11_107_location_manifest_v1.json";
    private static final JsonObject FIXTURE = loadFixture();

    @Test
    void railsFixtureBytesAndDigestMatchExactly() {
        JsonObject document = FIXTURE.getAsJsonObject("document");
        byte[] servedBytes = FIXTURE.get("canonical_bytes").getAsString().getBytes(StandardCharsets.US_ASCII);
        assertArrayEquals(servedBytes, QuestAuthorityJson.canonicalBytes(document),
                "the fixture must remain the exact canonical document Rails serves");
        assertEquals(FIXTURE.get("bytes_sha256").getAsString(), QuestAuthorityJson.rawSha256(servedBytes));

        QuestLocationManifest manifest = QuestLocationManifest.parse(servedBytes);
        assertArrayEquals(servedBytes, manifest.canonicalBytes());
        assertEquals(FIXTURE.get("digest").getAsString(), manifest.digest());
        assertEquals(QuestAuthorityJson.digest(QuestLocationManifest.DOMAIN, servedBytes), manifest.digest(),
                "the attested digest must be SHA-256 of the domain, NUL and the served bytes");
        assertEquals(document, manifest.exactDocument());
    }

    @Test
    void schemaOneUsesInclusiveHorizontalSameDimensionMembership() {
        QuestLocationManifest manifest = QuestLocationManifest.parse(canonicalFixtureBytes());
        String publicId = "006ff315-59bf-4ae7-9976-a12cf2e5a3c4";
        ResourceKey<Level> overworld = ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION,
                ResourceLocation.parse("minecraft:overworld"));
        ResourceKey<Level> nether = ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION,
                ResourceLocation.parse("minecraft:the_nether"));
        assertTrue(manifest.contains(publicId, overworld, new Vec3(100, -500, 212)),
                "the radius boundary is inclusive and Y is ignored");
        assertFalse(manifest.contains(publicId, overworld, new Vec3(100, 64, 212.01)));
        assertFalse(manifest.contains(publicId, nether, new Vec3(100, 64, 200)));
        assertFalse(manifest.contains("00000000-0000-4000-8000-000000000000", overworld,
                new Vec3(100, 64, 200)));
    }

    @Test
    void exactManifestRejectsUnknownAndMissingFieldsAtEveryLevel() {
        JsonObject root = fixtureDocument();
        root.addProperty("unknown", true);
        assertRejects(root);

        JsonObject missingRoot = fixtureDocument();
        missingRoot.remove("schema");
        assertRejects(missingRoot);

        JsonObject definitionUnknown = fixtureDocument();
        definition(definitionUnknown).addProperty("unknown", true);
        assertRejects(definitionUnknown);

        JsonObject definitionMissing = fixtureDocument();
        definition(definitionMissing).remove("digest");
        assertRejects(definitionMissing);

        JsonObject entryUnknown = fixtureDocument();
        entry(entryUnknown).addProperty("unknown", true);
        assertRejects(entryUnknown);

        JsonObject entryMissing = fixtureDocument();
        entry(entryMissing).remove("center");
        assertRejects(entryMissing);

        JsonObject centerUnknown = fixtureDocument();
        center(centerUnknown).addProperty("unknown", true);
        assertRejects(centerUnknown);

        JsonObject centerMissing = fixtureDocument();
        center(centerMissing).remove("x");
        assertRejects(centerMissing);
    }

    @Test
    void exactManifestRejectsWrongSchemaIdentityAndGeometry() {
        JsonObject wrongSchema = fixtureDocument();
        wrongSchema.addProperty("schema", "uc-attest/location-manifest/v2");
        assertRejects(wrongSchema);

        JsonObject wrongDetector = fixtureDocument();
        wrongDetector.addProperty("detector_schema_version", 2);
        assertRejects(wrongDetector);

        JsonObject invalidDigest = fixtureDocument();
        definition(invalidDigest).addProperty("digest", "A".repeat(64));
        assertRejects(invalidDigest);

        JsonObject invalidPublicId = fixtureDocument();
        definition(invalidPublicId).addProperty("public_id", "not-a-uuid");
        assertRejects(invalidPublicId);

        JsonObject invalidRevision = fixtureDocument();
        definition(invalidRevision).addProperty("revision", 0);
        assertRejects(invalidRevision);

        JsonObject invalidDimension = fixtureDocument();
        entry(invalidDimension).addProperty("dimension_key", "overworld");
        assertRejects(invalidDimension);

        JsonObject invalidKey = fixtureDocument();
        entry(invalidKey).addProperty("key", " ");
        assertRejects(invalidKey);

        JsonObject invalidRadius = fixtureDocument();
        entry(invalidRadius).addProperty("radius", 30_000_001);
        assertRejects(invalidRadius);

        JsonObject empty = fixtureDocument();
        empty.add("definitions", new com.google.gson.JsonArray());
        assertRejects(empty);
    }

    @Test
    void dimensionKeyUsesTheDataPathByteLimit() {
        String maximumDimension = "test:" + "x".repeat(QuestAuthorityLimits.MAX_DATA_PATH_BYTES - 5);
        assertEquals(QuestAuthorityLimits.MAX_DATA_PATH_BYTES,
                maximumDimension.getBytes(StandardCharsets.US_ASCII).length);
        JsonObject atLimit = fixtureDocument();
        entry(atLimit).addProperty("dimension_key", maximumDimension);

        QuestLocationManifest parsed = QuestLocationManifest.parse(QuestAuthorityJson.canonicalBytes(atLimit));
        assertEquals(maximumDimension, parsed.locations().getFirst().dimension());

        JsonObject overLimit = fixtureDocument();
        entry(overLimit).addProperty("dimension_key", maximumDimension + "x");
        assertThrows(IllegalStateException.class,
                () -> QuestLocationManifest.parse(QuestAuthorityJson.canonicalBytes(overLimit)));
    }

    @Test
    void acceptsMoreThanTheFormerUncontractedDefinitionCap() {
        JsonObject document = fixtureDocument();
        JsonObject template = definition(document);
        JsonArray definitions = new JsonArray();
        for (int index = 0; index < 4_097; index++) {
            JsonObject current = template.deepCopy();
            current.addProperty("public_id", String.format("00000000-0000-4000-8000-%012x", index));
            definitions.add(current);
        }
        document.add("definitions", definitions);

        QuestLocationManifest parsed = QuestLocationManifest.parse(QuestAuthorityJson.canonicalBytes(document));
        assertEquals(4_097, parsed.locations().size());
    }

    @Test
    void exactManifestRejectsNonCanonicalBytesAndNonIntegerNumbers() {
        byte[] canonical = canonicalFixtureBytes();
        byte[] trailingNewline = (new String(canonical, StandardCharsets.US_ASCII) + "\n")
                .getBytes(StandardCharsets.US_ASCII);
        assertThrows(IllegalArgumentException.class, () -> QuestLocationManifest.parse(trailingNewline));
        JsonObject reordered = new JsonObject();
        reordered.add("schema", FIXTURE.getAsJsonObject("document").get("schema"));
        reordered.add("detector_schema_version",
                FIXTURE.getAsJsonObject("document").get("detector_schema_version"));
        reordered.add("definitions", FIXTURE.getAsJsonObject("document").get("definitions"));
        assertThrows(IllegalArgumentException.class, () -> QuestLocationManifest.parse(
                reordered.toString().getBytes(StandardCharsets.US_ASCII)));
        assertThrows(IllegalArgumentException.class, () -> QuestLocationManifest.parse(
                new String(canonical, StandardCharsets.US_ASCII).replace("\"revision\":1", "\"revision\":1.0")
                        .getBytes(StandardCharsets.US_ASCII)));
        assertThrows(IllegalArgumentException.class, () -> QuestLocationManifest.parse(
                new String(canonical, StandardCharsets.US_ASCII).replace("\"x\":100", "\"x\":100.5")
                        .getBytes(StandardCharsets.US_ASCII)));
    }

    private static void assertRejects(JsonObject document) {
        byte[] canonical = QuestAuthorityJson.canonicalBytes(document);
        assertThrows(IllegalArgumentException.class, () -> QuestLocationManifest.parse(canonical));
    }

    private static JsonObject definition(JsonObject document) {
        return document.getAsJsonArray("definitions").get(0).getAsJsonObject();
    }

    private static JsonObject entry(JsonObject document) {
        return definition(document).getAsJsonObject("entry");
    }

    private static JsonObject center(JsonObject document) {
        return entry(document).getAsJsonObject("center");
    }

    private static JsonObject fixtureDocument() {
        return FIXTURE.getAsJsonObject("document").deepCopy();
    }

    private static byte[] canonicalFixtureBytes() {
        return FIXTURE.get("canonical_bytes").getAsString().getBytes(StandardCharsets.US_ASCII);
    }

    private static JsonObject loadFixture() {
        try (InputStream input = QuestLocationManifestTest.class.getResourceAsStream(FIXTURE_PATH)) {
            assertNotNull(input, FIXTURE_PATH);
            return JsonParser.parseString(new String(input.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (java.io.IOException failure) {
            throw new ExceptionInInitializerError(failure);
        }
    }
}
