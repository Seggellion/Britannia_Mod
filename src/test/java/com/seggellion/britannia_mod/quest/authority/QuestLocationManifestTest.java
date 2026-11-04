package com.seggellion.britannia_mod.quest.authority;

import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class QuestLocationManifestTest {
    private static final String MANIFEST = """
            {"canonicalization":"uc-attest-json/v1","detector_schema_version":1,
             "domain":"uc-attest/location-manifest/v1","entries":[
               {"dimension":"minecraft:overworld","public_id":"britain_bank","radius":5,
                "x":10,"y":64,"z":20}]}
            """;

    @Test
    void schemaOneUsesInclusiveHorizontalSameDimensionMembership() {
        QuestLocationManifest manifest = QuestLocationManifest.parse(MANIFEST.getBytes(StandardCharsets.UTF_8));
        assertEquals(QuestAuthorityJson.digest(QuestLocationManifest.DOMAIN, manifest.canonicalBytes()),
                manifest.digest(), "manifest digest must use the approved domain separator");
        ResourceKey<Level> overworld = ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION,
                ResourceLocation.parse("minecraft:overworld"));
        ResourceKey<Level> nether = ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION,
                ResourceLocation.parse("minecraft:the_nether"));
        assertTrue(manifest.contains("britain_bank", overworld, new Vec3(13, -500, 24)),
                "the radius boundary is inclusive and Y is ignored");
        assertFalse(manifest.contains("britain_bank", overworld, new Vec3(13.01, 64, 24)));
        assertFalse(manifest.contains("britain_bank", nether, new Vec3(10, 64, 20)));
        assertFalse(manifest.contains("unknown", overworld, new Vec3(10, 64, 20)));
    }

    @Test
    void exactManifestRejectsUnknownFieldsAndWrongSchema() {
        assertThrows(IllegalArgumentException.class, () -> QuestLocationManifest.parse(
                MANIFEST.replace("\"entries\"", "\"extra\":true,\"entries\"").getBytes(StandardCharsets.UTF_8)));
        assertThrows(IllegalArgumentException.class, () -> QuestLocationManifest.parse(
                MANIFEST.replace("schema_version\":1", "schema_version\":2").getBytes(StandardCharsets.UTF_8)));
        assertThrows(IllegalArgumentException.class, () -> QuestLocationManifest.parse(
                MANIFEST.replace("schema_version\":1", "schema_version\":1.0").getBytes(StandardCharsets.UTF_8)));
        assertThrows(IllegalArgumentException.class, () -> QuestLocationManifest.parse(
                MANIFEST.replace("\"x\":10", "\"x\":10.5").getBytes(StandardCharsets.UTF_8)));
        assertThrows(IllegalArgumentException.class, () -> QuestLocationManifest.parse(
                MANIFEST.replace("\"radius\":5", "\"radius\":30000001").getBytes(StandardCharsets.UTF_8)));
    }
}
