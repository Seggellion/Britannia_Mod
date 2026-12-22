package com.seggellion.britannia_mod.quest.contract;

import org.junit.jupiter.api.Test;

import java.net.URISyntaxException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Pins the released revision-7 delta package byte-for-byte (D-0332, D-0335). */
class QuestPlatformContractV2R7FixturesTest {
    private static final String ROOT = "quest_platform_contract/v2-r7";
    private static final String MANIFEST_DIGEST =
            "a863d0073d5cba2528d59cb9cb613c23402d83c234d3277b8f912d4422f7bb2b";
    private static final List<String> FILES = List.of(
            ".gitattributes", "MANIFEST.sha256", "automatic_transitions.json", "bound_item_grant.json",
            "capability_delta.json", "effect_notifications.json", "error_matrix.json",
            "observation_requirements.json", "observations.json", "quest_prose.json");

    @Test
    void exactFileSetAndManifestDigestMatchTheReleasedRevision() throws Exception {
        Path directory = directory();
        Set<String> actual;
        try (Stream<Path> files = Files.list(directory)) {
            actual = files.map(path -> path.getFileName().toString())
                    .collect(Collectors.toCollection(TreeSet::new));
        }
        assertEquals(new TreeSet<>(FILES), actual);
        assertEquals(MANIFEST_DIGEST, sha256(Files.readAllBytes(directory.resolve("MANIFEST.sha256"))));
    }

    @Test
    void everyManifestEntryMatchesTheMirroredBytes() throws Exception {
        Path directory = directory();
        for (String line : Files.readString(directory.resolve("MANIFEST.sha256"), StandardCharsets.UTF_8).split("\n")) {
            if (line.isBlank()) continue;
            String digest = line.substring(0, 64);
            String name = line.substring(64).trim();
            assertEquals(digest, sha256(Files.readAllBytes(directory.resolve(name))), name);
        }
    }

    @Test
    void localAttributesKeepEveryMirroredTextFileOnLfBytes() throws Exception {
        Path directory = directory();
        assertEquals("* text eol=lf\n", Files.readString(directory.resolve(".gitattributes"), StandardCharsets.UTF_8));
        for (String name : FILES) {
            byte[] bytes = Files.readAllBytes(directory.resolve(name));
            for (int index = 0; index < bytes.length; index++) {
                if (bytes[index] == '\n') assertTrue(index == 0 || bytes[index - 1] != '\r', name);
            }
        }
    }

    private static Path directory() throws URISyntaxException {
        Path current = Path.of("").toAbsolutePath();
        for (int depth = 0; depth < 6 && current != null; depth++, current = current.getParent()) {
            Path source = current.resolve("src/test/resources").resolve(ROOT);
            if (Files.isDirectory(source)) return source;
        }
        URL resource = QuestPlatformContractV2R7FixturesTest.class.getClassLoader().getResource(ROOT);
        assertNotNull(resource, "missing " + ROOT);
        return Path.of(resource.toURI());
    }

    private static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
}
