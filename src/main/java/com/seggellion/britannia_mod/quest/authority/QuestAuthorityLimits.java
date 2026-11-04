package com.seggellion.britannia_mod.quest.authority;

import java.nio.charset.StandardCharsets;

/** Approved contract-v1 cardinality and byte limits. Exceeding one fails the whole attestation. */
final class QuestAuthorityLimits {
    static final int MAX_RECIPE_ENTRY_BYTES = 16 * 1024;
    static final int MAX_ALTERNATIVES = 256;
    static final int MAX_MEMBERS = 4_096;
    static final int MAX_STRING_BYTES = 256;
    static final int MAX_DATA_PATH_BYTES = 512;
    static final int MAX_MODS = 1_024;
    static final int MAX_SELECTED_PACKS = 256;
    static final int MAX_FILES_PER_PACK = 200_000;
    static final int MAX_CAPABILITY_TOKENS = 512;
    static final int MAX_CAPABILITY_TOKEN_BYTES = 128;
    static final int MAX_COMPRESSED_ENVELOPE_BYTES = 4 * 1024 * 1024;
    static final int MAX_DECOMPRESSED_ENVELOPE_BYTES = 32 * 1024 * 1024;

    private QuestAuthorityLimits() {}

    static String requireString(String value, int maximumBytes, String kind) {
        if (value == null || value.getBytes(StandardCharsets.US_ASCII).length > maximumBytes) {
            throw new IllegalStateException(kind + " limit exceeded");
        }
        return value;
    }

    static void requireEnvelopeSize(byte[] canonical, byte[] compressed) {
        if (canonical.length > MAX_DECOMPRESSED_ENVELOPE_BYTES
                || compressed.length > MAX_COMPRESSED_ENVELOPE_BYTES) {
            throw new IllegalStateException("attestation envelope limit exceeded");
        }
    }
}
