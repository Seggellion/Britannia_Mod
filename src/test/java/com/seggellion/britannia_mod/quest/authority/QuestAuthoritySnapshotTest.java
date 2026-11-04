package com.seggellion.britannia_mod.quest.authority;

import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class QuestAuthoritySnapshotTest {
    @Test
    void entitySnapshotIsCanonicalAndComplete() {
        var snapshot = QuestAuthoritySnapshot.entities(List.of("minecraft:zombie", "britannia_mod:quest_giver"));
        assertEquals(List.of("britannia_mod:quest_giver", "minecraft:zombie"), snapshot.json()
                .getAsJsonArray("entries").asList().stream().map(element -> element.getAsString()).toList());
        assertEquals(snapshot.digest(), QuestAuthorityJson.sha256(snapshot.canonicalBytes()));
        assertEquals("49425a4c366d63f89b70b1afb7aa81d1fd093313abe33e299703404cf9955648",
                snapshot.digest(), "canonical entity fixture digest differs");
        assertEquals(new String(snapshot.canonicalBytes(), StandardCharsets.UTF_8),
                QuestAuthorityJson.canonicalString(snapshot.json()));
        assertThrows(IllegalArgumentException.class,
                () -> QuestAuthoritySnapshot.entities(List.of("minecraft:pig", "minecraft:pig")));
    }

    @Test
    void recipeBehaviorFingerprintIsStable() {
        JsonObject behavior = new JsonObject();
        behavior.addProperty("domain", QuestAuthoritySnapshot.RECIPE_BEHAVIOR_DOMAIN);
        behavior.addProperty("serializer", "minecraft:crafting_shapeless");
        behavior.addProperty("type", "minecraft:crafting");
        JsonObject first = entry("example:z", QuestAuthorityJson.sha256(behavior));
        JsonObject second = entry("example:a", QuestAuthorityJson.sha256(behavior));
        var left = QuestAuthoritySnapshot.recipesFromEntries(List.of(first, second));
        var right = QuestAuthoritySnapshot.recipesFromEntries(List.of(second, first));
        assertEquals(left.digest(), right.digest());
        assertEquals("1341acb7c1e8d5e0ed7eb510cf0ffa25098680f4db7cebf42d4c31e93b923432",
                left.digest(), "canonical recipe fixture digest differs");
        assertEquals("example:a", left.json().getAsJsonArray("entries").get(0)
                .getAsJsonObject().get("id").getAsString());
        assertTrue(left.json().getAsJsonArray("entries").get(0).getAsJsonObject()
                .get("behavior_fingerprint").getAsString().matches("[0-9a-f]{64}"));
    }

    private static JsonObject entry(String id, String fingerprint) {
        JsonObject entry = new JsonObject();
        entry.addProperty("id", id);
        entry.addProperty("behavior_fingerprint", fingerprint);
        return entry;
    }
}
