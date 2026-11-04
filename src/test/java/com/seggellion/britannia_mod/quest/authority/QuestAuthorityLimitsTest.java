package com.seggellion.britannia_mod.quest.authority;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertThrows;

class QuestAuthorityLimitsTest {
    @Test
    void envelopeLimitsApplyToBothCanonicalAndCompressedBytes() {
        assertThrows(IllegalStateException.class, () -> QuestAuthorityLimits.requireEnvelopeSize(
                new byte[QuestAuthorityLimits.MAX_DECOMPRESSED_ENVELOPE_BYTES + 1], new byte[1]));
        assertThrows(IllegalStateException.class, () -> QuestAuthorityLimits.requireEnvelopeSize(
                new byte[1], new byte[QuestAuthorityLimits.MAX_COMPRESSED_ENVELOPE_BYTES + 1]));
    }

    @Test
    void datapackPathsUseTheApprovedByteLimit() {
        String oversized = "data/example/" + "x".repeat(QuestAuthorityLimits.MAX_DATA_PATH_BYTES) + ".json";
        assertThrows(IllegalStateException.class,
                () -> QuestAuthorityFingerprint.datapackFilesDocument(Map.of(oversized, "0".repeat(64))));
    }
}
