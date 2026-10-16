package com.seggellion.britannia_mod.quest.contract;

import org.junit.jupiter.api.Test;

import java.io.IOException;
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

/** Pins the released revision-2 sibling without changing the frozen revision-1 mirror. */
class QuestPlatformContractV2Revision2FixturesTest {
    private static final String ROOT = "quest_platform_contract/v2-r2";
    private static final String MANIFEST_DIGEST =
            "ce1cba603deab4ed2773dd38c4498dfa25d163929372bd8766135838adb84223";
    private static final List<String> FILES = List.of(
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
        assertEquals(MANIFEST_DIGEST, sha256(normalise(Files.readAllBytes(directory.resolve("MANIFEST.sha256")))));
    }

    @Test
    void everyManifestEntryMatchesTheMirroredBytes() throws Exception {
        Path directory = directory();
        for (String line : new String(normalise(Files.readAllBytes(directory.resolve("MANIFEST.sha256"))),
                StandardCharsets.UTF_8).split("\n")) {
            if (line.isBlank()) continue;
            String digest = line.substring(0, 64);
            String name = line.substring(64).trim();
            assertEquals(digest, sha256(normalise(Files.readAllBytes(directory.resolve(name)))), name);
        }
    }

    private static Path directory() throws URISyntaxException {
        URL resource = QuestPlatformContractV2Revision2FixturesTest.class.getClassLoader().getResource(ROOT);
        assertNotNull(resource, "missing " + ROOT);
        return Path.of(resource.toURI());
    }

    private static byte[] normalise(byte[] bytes) {
        return new String(bytes, StandardCharsets.UTF_8).replace("\r\n", "\n")
                .getBytes(StandardCharsets.UTF_8);
    }

    private static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
}
