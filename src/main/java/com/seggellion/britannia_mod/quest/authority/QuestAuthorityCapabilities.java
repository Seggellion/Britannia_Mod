package com.seggellion.britannia_mod.quest.authority;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.util.List;
import java.util.stream.Stream;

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
    /** Tokens already established by the authoritative NeoForge QuestV2 capability matrix. */
    public static final List<String> QUEST_V2_TOKENS = List.of(
            "schema:1", "contract:2", "graph:single_token:1", "graph:acyclic:1",
            "terminal:success:1", "terminal:failure:1", "group:all:1", "group:any:1",
            "group:sequence:1", "quantity:target_set:1", "comparator:at_least:1",
            "comparator:exactly:1", "progress:event_count:1", "progress:current_possession:1",
            "progress:consumption:1", "objective:action:1", "objective:skill_attainment:1",
            "reference:action:1", "reference:skill:1", "reward:item:1", "objective:deliver:1",
            "reference:item:1", "reference:npc:1");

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
        Stream.concat(QUEST_V2_TOKENS.stream(), supportedMatrix().stream().map(Row::token))
                .distinct().sorted().forEach(token -> {
                    QuestAuthorityLimits.requireString(token, QuestAuthorityLimits.MAX_CAPABILITY_TOKEN_BYTES,
                            "capability token");
                    tokens.add(token);
                });
        if (tokens.size() > QuestAuthorityLimits.MAX_CAPABILITY_TOKENS) {
            throw new IllegalStateException("capability token limit exceeded");
        }
        root.add("tokens", tokens);
        return root;
    }

    /** Kept as a source-compatible alias for callers that need the capability section. */
    public static JsonObject evidence() {
        return capabilities();
    }
}
