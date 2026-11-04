package com.seggellion.britannia_mod.quest.authority;

import com.google.gson.JsonObject;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/** Closed revision-3 attestation envelopes built only from server-captured evidence. */
public final class QuestAuthorityEvidence {
    public static final String ENVELOPE_DOMAIN = "uc-attest/envelope/v1";
    public static final String CONTENT_DOMAIN = "uc-attest/content/v1";

    private static final Map<String, String> SECTION_DOMAINS = Map.of(
            "entity_snapshot", QuestAuthoritySnapshot.ENTITY_DOMAIN,
            "recipe_snapshot", QuestAuthoritySnapshot.RECIPE_DOMAIN,
            "location_manifest", QuestLocationManifest.DOMAIN,
            "dialogue", QuestAuthorityCapabilities.DIALOGUE_DOMAIN,
            "capabilities", QuestAuthorityCapabilities.CAPABILITIES_DOMAIN);

    private QuestAuthorityEvidence() {}

    public record Capture(QuestAuthorityFingerprint fingerprint,
                          QuestAuthoritySnapshot.Document entitySnapshot,
                          QuestAuthoritySnapshot.Document recipeSnapshot) {
        public Capture {
            Objects.requireNonNull(fingerprint);
            Objects.requireNonNull(entitySnapshot);
            Objects.requireNonNull(recipeSnapshot);
        }
    }

    public static Capture capture(net.minecraft.server.MinecraftServer server) {
        return new Capture(QuestAuthorityFingerprint.capture(server),
                QuestAuthoritySnapshot.entitiesFromRegistry(), QuestAuthoritySnapshot.recipes(server));
    }

    public static byte[] attested(UUID sessionId, long sequence, Capture capture,
                                  QuestLocationManifest locationManifest) {
        Objects.requireNonNull(capture, "capture");
        JsonObject sections = new JsonObject();
        sections.add("entity_snapshot", capture.entitySnapshot().json());
        sections.add("recipe_snapshot", capture.recipeSnapshot().json());
        if (locationManifest != null) {
            JsonObject location = new JsonObject();
            location.addProperty("schema", QuestLocationManifest.DOMAIN);
            location.addProperty("manifest_digest", locationManifest.digest());
            location.addProperty("detector_schema_version", QuestLocationManifest.DETECTOR_SCHEMA_VERSION);
            sections.add("location_manifest", location);
        }
        sections.add("dialogue", QuestAuthorityCapabilities.dialogue());
        sections.add("capabilities", QuestAuthorityCapabilities.capabilities());

        JsonObject sectionDigests = new JsonObject();
        sections.entrySet().forEach(entry -> sectionDigests.addProperty(entry.getKey(),
                QuestAuthorityJson.digest(SECTION_DOMAINS.get(entry.getKey()), entry.getValue())));

        JsonObject content = new JsonObject();
        content.addProperty("fingerprint_digest", capture.fingerprint().digest());
        content.add("section_digests", sectionDigests.deepCopy());

        JsonObject root = base(sessionId, sequence, "attested");
        root.addProperty("content_digest", QuestAuthorityJson.digest(CONTENT_DOMAIN, content));
        root.add("fingerprint", capture.fingerprint().document());
        root.add("sections", sections);
        root.add("section_digests", sectionDigests);
        return QuestAuthorityJson.canonicalBytes(root);
    }

    public static byte[] status(UUID sessionId, long sequence, String status) {
        if (!"reloading".equals(status) && !"stopping".equals(status)) {
            throw new IllegalArgumentException("unsupported attestation status");
        }
        return QuestAuthorityJson.canonicalBytes(base(sessionId, sequence, status));
    }

    public static byte[] failed(UUID sessionId, long sequence, String code) {
        if (!java.util.Set.of("computation_error", "datapack_unenumerable", "mod_file_unhashable",
                "limit_exceeded", "manifest_unverified", "unfenced_reload", "fence_unacknowledged").contains(code)) {
            throw new IllegalArgumentException("unsupported attestation failure code");
        }
        JsonObject root = base(sessionId, sequence, "failed");
        root.addProperty("failure_reason", code);
        return QuestAuthorityJson.canonicalBytes(root);
    }

    private static JsonObject base(UUID sessionId, long sequence, String status) {
        Objects.requireNonNull(sessionId, "sessionId");
        if (sequence < 1 || sequence > QuestAuthorityJson.MAX_INTEGER) {
            throw new IllegalArgumentException("sequence out of range");
        }
        JsonObject root = new JsonObject();
        root.addProperty("schema", ENVELOPE_DOMAIN);
        root.addProperty("session_id", sessionId.toString());
        root.addProperty("sequence", sequence);
        root.addProperty("status", status);
        return root;
    }

    public static JsonObject parseForTest(byte[] payload) {
        return com.google.gson.JsonParser.parseString(new String(payload, StandardCharsets.US_ASCII)).getAsJsonObject();
    }
}
