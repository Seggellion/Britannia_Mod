package com.seggellion.britannia_mod.quest.authority;

import com.google.gson.JsonObject;

import java.util.Map;
import java.util.Objects;
import java.util.Set;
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
    private static final Set<String> REQUIRED_SECTIONS = Set.of(
            "entity_snapshot", "recipe_snapshot", "dialogue", "capabilities");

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
        sections.add("capabilities", QuestAuthorityCapabilities.capabilities(locationManifest != null));

        return attested(sessionId, sequence, capture.fingerprint(), sections);
    }

    /** Builds the closed attested envelope from already captured sections. */
    static byte[] attested(UUID sessionId, long sequence, QuestAuthorityFingerprint fingerprint,
                           JsonObject sections) {
        Objects.requireNonNull(fingerprint, "fingerprint");
        Objects.requireNonNull(sections, "sections");
        if (!sections.keySet().equals(REQUIRED_SECTIONS)
                && !sections.keySet().equals(SECTION_DOMAINS.keySet())) {
            throw new IllegalArgumentException("invalid attestation sections");
        }
        JsonObject sectionDigests = new JsonObject();
        sections.entrySet().forEach(entry -> sectionDigests.addProperty(entry.getKey(),
                QuestAuthorityJson.digest(SECTION_DOMAINS.get(entry.getKey()), entry.getValue())));

        JsonObject root = base(sessionId, sequence, "attested");
        root.add("fingerprint", fingerprint.document());
        root.add("sections", sections.deepCopy());
        root.add("section_digests", sectionDigests);
        return QuestAuthorityJson.canonicalBytes(root);
    }

    /** Rails recomputes this value from the closed wire envelope; it is not itself a wire field. */
    public static String contentDigest(JsonObject fingerprint, JsonObject sectionDigests) {
        JsonObject content = new JsonObject();
        content.addProperty("fingerprint_digest", QuestAuthorityJson.digest(
                QuestAuthorityFingerprint.DOMAIN, Objects.requireNonNull(fingerprint)));
        content.add("section_digests", Objects.requireNonNull(sectionDigests).deepCopy());
        return QuestAuthorityJson.digest(CONTENT_DOMAIN, content);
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
        return QuestAuthorityJson.parseObject(payload);
    }
}
