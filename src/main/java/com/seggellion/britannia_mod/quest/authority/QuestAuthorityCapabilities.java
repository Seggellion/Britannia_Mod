package com.seggellion.britannia_mod.quest.authority;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.util.List;

/** Server-declared authority capabilities. None of these tokens admits an observation or publication. */
public final class QuestAuthorityCapabilities {
    public static final String DOMAIN = "uc-attest/capabilities/v1";
    public static final String ENTITY = "authority:entity_snapshot:1";
    public static final String RECIPE = "authority:recipe_snapshot:1";
    public static final String LOCATION = "authority:location_manifest:1";
    public static final String DIALOGUE = "authority:dialogue_commands:1";
    public static final String DIALOGUE_SCHEMA = "quest-dialogue/v1";
    public static final String DIALOGUE_COMMAND = "quest-dialogue-choice/v1";

    private QuestAuthorityCapabilities() {}

    public record Row(String kind, String token, String unitTest, String gameTest) {}

    public static List<Row> supportedMatrix() {
        String gameTest = "QuestAuthorityAttestationGameTests#serverBuildsAllAuthorityEvidenceAfterDatapacksLoad";
        return List.of(
                new Row("entity", ENTITY, "QuestAuthoritySnapshotTest#entitySnapshotIsCanonicalAndComplete", gameTest),
                new Row("recipe", RECIPE, "QuestAuthoritySnapshotTest#recipeBehaviorFingerprintIsStable", gameTest),
                new Row("location", LOCATION, "QuestLocationManifestTest#schemaOneUsesInclusiveHorizontalSameDimensionMembership", gameTest),
                new Row("dialogue", DIALOGUE, "QuestAuthorityCapabilitiesTest#dialogueDeclaresSchemaAndCommandWithoutAManifest", gameTest)
        );
    }

    public static JsonObject evidence() {
        JsonObject root = new JsonObject();
        root.addProperty("canonicalization", QuestAuthorityJson.CANONICALIZATION);
        root.addProperty("domain", DOMAIN);
        JsonArray enabled = new JsonArray();
        supportedMatrix().stream().map(Row::token).sorted().forEach(enabled::add);
        root.add("enabled", enabled);
        JsonObject dialogue = new JsonObject();
        dialogue.addProperty("command", DIALOGUE_COMMAND);
        dialogue.addProperty("schema", DIALOGUE_SCHEMA);
        root.add("dialogue", dialogue);
        return root;
    }
}
