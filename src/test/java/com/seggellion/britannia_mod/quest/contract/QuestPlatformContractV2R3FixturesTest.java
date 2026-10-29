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

/** Pins the byte-exact D-0118 producer fixture revision released by questv2-m17-110a. */
class QuestPlatformContractV2R3FixturesTest {
    private static final String ROOT = "quest_platform_contract/v2-r3";
    private static final String MANIFEST_DIGEST =
            "06ac10b440d97461da176faa3a599c86a52fa210ae5cb634abc728cb332841b4";
    private static final List<String> FILES = List.of(
            ".gitattributes",
            "MANIFEST.sha256",
            "capability_matrix.json",
            "client_projection.json",
            "command_refusals.json",
            "command_replay.json",
            "handin_envelopes.json",
            "journal.json",
            "new_run_pins.json",
            "observation_receipts.json",
            "observation_replay.json",
            "offers.json",
            "requirements.json");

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
                if (bytes[index] == '\n') {
                    org.junit.jupiter.api.Assertions.assertTrue(index == 0 || bytes[index - 1] != '\r', name);
                }
            }
        }
    }

    private static Path directory() throws URISyntaxException {
        Path current = Path.of("").toAbsolutePath();
        for (int depth = 0; depth < 6 && current != null; depth++, current = current.getParent()) {
            Path source = current.resolve("src/test/resources").resolve(ROOT);
            if (Files.isDirectory(source)) return source;
        }
        URL resource = QuestPlatformContractV2R3FixturesTest.class.getClassLoader().getResource(ROOT);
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
