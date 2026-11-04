package com.seggellion.britannia_mod.quest.authority;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class QuestAuthoritySnapshotTest {
    @Test
    void entitySnapshotIsCanonicalAndComplete() {
        var snapshot = QuestAuthoritySnapshot.entities(List.of("minecraft:zombie", "britannia_mod:quest_giver"));
        assertEquals("uc-attest/entity-snapshot/v1", snapshot.json().get("schema").getAsString());
        assertEquals(List.of("britannia_mod:quest_giver", "minecraft:zombie"), snapshot.json()
                .getAsJsonArray("entries").asList().stream().map(element -> element.getAsString()).toList());
        assertEquals(snapshot.digest(), QuestAuthorityJson.digest(QuestAuthoritySnapshot.ENTITY_DOMAIN,
                snapshot.canonicalBytes()));
        assertEquals(new String(snapshot.canonicalBytes(), StandardCharsets.US_ASCII),
                QuestAuthorityJson.canonicalString(snapshot.json()));
        assertThrows(IllegalArgumentException.class,
                () -> QuestAuthoritySnapshot.entities(List.of("minecraft:pig", "minecraft:pig")));
    }

    @Test
    void recipeSnapshotUsesTheClosedContractShape() {
        JsonObject supported = JsonParser.parseString("{\"id\":\"minecraft:oak_planks\","
                + "\"inputs\":[{\"alternatives\":[{\"item\":\"minecraft:oak_log\"}]}],"
                + "\"output\":{\"count\":4,\"item\":\"minecraft:oak_planks\"},"
                + "\"serializer\":\"minecraft:crafting_shapeless\",\"support\":\"supported\"}").getAsJsonObject();
        JsonObject unsupported = JsonParser.parseString("{\"id\":\"minecraft:firework_rocket\","
                + "\"serializer\":\"minecraft:crafting_special_firework_rocket\","
                + "\"support\":\"unsupported\",\"unsupported_reason\":\"special_serializer\"}").getAsJsonObject();
        var left = QuestAuthoritySnapshot.recipesFromEntries(List.of(supported, unsupported));
        var right = QuestAuthoritySnapshot.recipesFromEntries(List.of(unsupported, supported));
        assertEquals(left.digest(), right.digest());
        assertEquals("uc-attest/recipe-snapshot/v1", left.json().get("schema").getAsString());
        assertEquals("minecraft:firework_rocket", left.json().getAsJsonArray("entries").get(0)
                .getAsJsonObject().get("id").getAsString());
        assertEquals(left.digest(), QuestAuthorityJson.digest(QuestAuthoritySnapshot.RECIPE_DOMAIN,
                left.canonicalBytes()));
    }

    @Test
    void oversizedRecipeEntryFailsTheWholeSnapshot() {
        JsonObject oversized = JsonParser.parseString("{\"id\":\"minecraft:oversized\"," +
                "\"serializer\":\"minecraft:crafting_shapeless\",\"support\":\"supported\"," +
                "\"output\":{\"count\":1,\"item\":\"minecraft:stone\"},\"inputs\":[]}")
                .getAsJsonObject();
        oversized.addProperty("padding", "x".repeat(QuestAuthorityLimits.MAX_RECIPE_ENTRY_BYTES));
        assertThrows(IllegalStateException.class,
                () -> QuestAuthoritySnapshot.recipesFromEntries(List.of(oversized)));
    }
}
