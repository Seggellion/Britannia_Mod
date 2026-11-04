package com.seggellion.britannia_mod.quest.authority;

import com.google.gson.JsonObject;

import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.UUID;

/** Closed attestation envelope built only from server-captured evidence. */
public final class QuestAuthorityEvidence {
    public static final String DOMAIN = "uc-attest/envelope/v1";
    public static final int CONTRACT_VERSION = 1;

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
        if (sequence < 1) throw new IllegalArgumentException("sequence must be positive");
        Objects.requireNonNull(locationManifest, "locationManifest");
        JsonObject root = base(sessionId, sequence, "attested");
        addFingerprint(root, capture.fingerprint());
        root.add("entity_snapshot", snapshot(capture.entitySnapshot()));
        root.add("recipe_snapshot", snapshot(capture.recipeSnapshot()));
        JsonObject location = new JsonObject();
        location.addProperty("detector_schema_version", QuestLocationManifest.DETECTOR_SCHEMA_VERSION);
        location.addProperty("manifest_digest", locationManifest.digest());
        root.add("location_manifest", location);
        JsonObject capabilities = QuestAuthorityCapabilities.evidence();
        JsonObject capabilityEvidence = new JsonObject();
        capabilityEvidence.addProperty("digest", QuestAuthorityJson.sha256(capabilities));
        capabilityEvidence.add("document", capabilities);
        root.add("capabilities", capabilityEvidence);
        return QuestAuthorityJson.canonicalBytes(root);
    }

    public static byte[] failed(UUID sessionId, long sequence, QuestAuthorityFingerprint fingerprint,
                                String code) {
        if (!"unfenced_reload".equals(code) && !"fence_unacknowledged".equals(code)) {
            throw new IllegalArgumentException("unsupported attestation failure code");
        }
        JsonObject root = base(sessionId, sequence, "failed");
        addFingerprint(root, fingerprint);
        root.addProperty("code", code);
        return QuestAuthorityJson.canonicalBytes(root);
    }

    private static JsonObject base(UUID sessionId, long sequence, String status) {
        Objects.requireNonNull(sessionId, "sessionId");
        if (sequence < 1) throw new IllegalArgumentException("sequence must be positive");
        JsonObject root = new JsonObject();
        root.addProperty("canonicalization", QuestAuthorityJson.CANONICALIZATION);
        root.addProperty("contract_version", CONTRACT_VERSION);
        root.addProperty("domain", DOMAIN);
        root.addProperty("sequence", sequence);
        root.addProperty("session_id", sessionId.toString());
        root.addProperty("status", status);
        return root;
    }

    private static void addFingerprint(JsonObject root, QuestAuthorityFingerprint fingerprint) {
        JsonObject value = new JsonObject();
        value.addProperty("digest", fingerprint.digest());
        value.add("document", fingerprint.document());
        root.add("fingerprint", value);
    }

    private static JsonObject snapshot(QuestAuthoritySnapshot.Document document) {
        JsonObject value = new JsonObject();
        value.addProperty("digest", document.digest());
        value.add("document", document.json());
        return value;
    }

    public static JsonObject parseForTest(byte[] payload) {
        return com.google.gson.JsonParser.parseString(new String(payload, StandardCharsets.UTF_8)).getAsJsonObject();
    }
}
