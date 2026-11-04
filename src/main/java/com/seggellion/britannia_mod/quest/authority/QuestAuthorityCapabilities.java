package com.seggellion.britannia_mod.quest.authority;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.util.List;

/** Server-declared authority capabilities. These are evidence and admit nothing by themselves. */
public final class QuestAuthorityCapabilities {
    public static final String CAPABILITIES_DOMAIN = "uc-attest/capabilities/v1";
    public static final String DIALOGUE_DOMAIN = "uc-attest/dialogue/v1";
    public static final String ENTITY = "authority:entity_snapshot:1";
    public static final String RECIPE = "authority:recipe_snapshot:1";
    public static final String LOCATION = "authority:location_manifest:1";
    public static final String DIALOGUE = "authority:dialogue_commands:1";
    public static final String DIALOGUE_SCHEMA = DIALOGUE_DOMAIN;
    public static final String DIALOGUE_COMMAND = DIALOGUE;

    private QuestAuthorityCapabilities() {}

    public record Row(String kind, String token, String unitTest, String gameTest) {}

    public static List<Row> supportedMatrix() {
        String gameTest = "QuestAuthorityAttestationGameTests#serverBuildsAllAuthorityEvidenceAfterDatapacksLoad";
        return List.of(
                new Row("entity", ENTITY, "QuestAuthoritySnapshotTest#entitySnapshotIsCanonicalAndComplete", gameTest),
                new Row("recipe", RECIPE, "QuestAuthoritySnapshotTest#recipeSnapshotUsesTheClosedContractShape", gameTest),
                new Row("location", LOCATION, "QuestLocationManifestTest#schemaOneUsesInclusiveHorizontalSameDimensionMembership", gameTest),
                new Row("dialogue", DIALOGUE, "QuestAuthorityCapabilitiesTest#dialogueDeclaresSchemaAndCommandWithoutAManifest", gameTest)
        );
    }

    public static JsonObject dialogue() {
        JsonObject root = new JsonObject();
        root.addProperty("schema", DIALOGUE_DOMAIN);
        JsonArray versions = new JsonArray();
        versions.add(1);
        root.add("protocol_versions", versions);
        return root;
    }

    public static JsonObject capabilities() {
        JsonObject root = new JsonObject();
        root.addProperty("schema", CAPABILITIES_DOMAIN);
        JsonArray tokens = new JsonArray();
        supportedMatrix().stream().map(Row::token).sorted().forEach(tokens::add);
        root.add("tokens", tokens);
        return root;
    }

    /** Kept as a source-compatible alias for callers that need the capability section. */
    public static JsonObject evidence() {
        return capabilities();
    }
}
