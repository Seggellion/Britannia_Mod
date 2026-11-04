package com.seggellion.britannia_mod.quest.authority;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.ShapelessRecipe;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/** Immutable canonical entity and recipe snapshots captured from the server registries. */
public final class QuestAuthoritySnapshot {
    public static final String ENTITY_DOMAIN = "uc-attest/entity-snapshot/v1";
    public static final String RECIPE_DOMAIN = "uc-attest/recipe-snapshot/v1";
    public static final String RECIPE_BEHAVIOR_DOMAIN = "uc-attest/recipe-behavior/v1";
    public static final int MAX_ENTITY_ENTRIES = 4_096;
    public static final int MAX_RECIPE_ENTRIES = 20_000;

    private QuestAuthoritySnapshot() {}

    public record Document(JsonObject json, byte[] canonicalBytes, String digest) {
        public Document {
            json = Objects.requireNonNull(json).deepCopy();
            canonicalBytes = canonicalBytes.clone();
            if (digest == null || !digest.matches("[0-9a-f]{64}")) {
                throw new IllegalArgumentException("invalid snapshot digest");
            }
        }
        @Override public JsonObject json() { return json.deepCopy(); }
        @Override public byte[] canonicalBytes() { return canonicalBytes.clone(); }
    }

    public static Document entities(Iterable<String> entityIds) {
        List<String> ids = new ArrayList<>();
        entityIds.forEach(id -> ids.add(requireNamespacedId(id, "entity")));
        ids.sort(Comparator.naturalOrder());
        requireUniqueAndBounded(ids, MAX_ENTITY_ENTRIES, "entity");
        JsonArray entries = new JsonArray();
        ids.forEach(entries::add);
        JsonObject document = document(ENTITY_DOMAIN, entries);
        return freeze(document);
    }

    public static Document entitiesFromRegistry() {
        return entities(BuiltInRegistries.ENTITY_TYPE.keySet().stream().map(Object::toString).toList());
    }

    public static Document recipes(MinecraftServer server) {
        Objects.requireNonNull(server, "server");
        HolderLookup.Provider registries = server.registryAccess();
        List<JsonObject> entries = new ArrayList<>();
        for (RecipeHolder<?> holder : server.getRecipeManager().getRecipes()) {
            entries.add(recipeEntry(holder, registries));
        }
        return recipesFromEntries(entries);
    }

    static Document recipesFromEntries(List<JsonObject> sourceEntries) {
        List<JsonObject> entries = sourceEntries.stream().map(JsonObject::deepCopy).collect(java.util.stream.Collectors.toCollection(ArrayList::new));
        entries.sort(Comparator.comparing(entry -> entry.get("id").getAsString()));
        if (entries.size() > MAX_RECIPE_ENTRIES) {
            throw new IllegalStateException("recipe snapshot exceeds " + MAX_RECIPE_ENTRIES + " entries");
        }
        for (int index = 1; index < entries.size(); index++) {
            if (entries.get(index - 1).get("id").equals(entries.get(index).get("id"))) {
                throw new IllegalStateException("duplicate recipe id in RecipeManager");
            }
        }
        JsonArray array = new JsonArray();
        entries.forEach(array::add);
        return freeze(document(RECIPE_DOMAIN, array));
    }

    static JsonObject recipeEntry(RecipeHolder<?> holder, HolderLookup.Provider registries) {
        String id = requireNamespacedId(holder.id().toString(), "recipe");
        Recipe<?> recipe = holder.value();
        JsonObject entry = new JsonObject();
        entry.addProperty("id", id);
        try {
            JsonObject behavior = recipeBehavior(recipe, registries);
            entry.addProperty("behavior_fingerprint", QuestAuthorityJson.sha256(behavior));
        } catch (UnsupportedRecipe unsupported) {
            entry.addProperty("unsupported", unsupported.safeCode);
        }
        return entry;
    }

    static JsonObject recipeBehavior(Recipe<?> recipe, HolderLookup.Provider registries) {
        JsonObject behavior = new JsonObject();
        behavior.addProperty("domain", RECIPE_BEHAVIOR_DOMAIN);
        var serializerKey = BuiltInRegistries.RECIPE_SERIALIZER.getKey(recipe.getSerializer());
        var typeKey = BuiltInRegistries.RECIPE_TYPE.getKey(recipe.getType());
        if (serializerKey == null || typeKey == null) throw new UnsupportedRecipe("unregistered_recipe_kind");
        behavior.addProperty("serializer", serializerKey.toString());
        behavior.addProperty("type", typeKey.toString());

        List<Ingredient> ingredients = recipe.getIngredients();
        if (ingredients.isEmpty()) throw new UnsupportedRecipe("no_declared_ingredients");
        RegistryOps<JsonElement> ops = RegistryOps.create(JsonOps.INSTANCE, registries);
        List<JsonElement> encoded = new ArrayList<>();
        for (Ingredient ingredient : ingredients) {
            JsonElement value = Ingredient.CODEC.encodeStart(ops, ingredient)
                    .result().orElseThrow(() -> new UnsupportedRecipe("unsupported_ingredient"));
            if (QuestAuthorityJson.canonicalString(value)
                    .contains("\"type\":\"britannia_mod:graded_stone\"")) {
                throw new UnsupportedRecipe("undeclared_resolver_version");
            }
            encoded.add(normalizeAlternatives(value));
        }
        if (recipe instanceof ShapelessRecipe) {
            encoded.sort(Comparator.comparing(QuestAuthorityJson::canonicalString));
        }
        JsonArray ingredientArray = new JsonArray();
        encoded.forEach(ingredientArray::add);
        behavior.add("ingredients", ingredientArray);

        ItemStack result;
        try {
            result = recipe.getResultItem(registries);
        } catch (RuntimeException dynamic) {
            throw new UnsupportedRecipe("dynamic_output");
        }
        if (result.isEmpty()) throw new UnsupportedRecipe("no_declared_output");
        var outputKey = BuiltInRegistries.ITEM.getKey(result.getItem());
        if (outputKey == null || result.getCount() < 1) throw new UnsupportedRecipe("invalid_output");
        JsonObject output = new JsonObject();
        output.addProperty("count", result.getCount());
        output.addProperty("id", outputKey.toString());
        behavior.add("output", output);
        return behavior;
    }

    private static JsonElement normalizeAlternatives(JsonElement value) {
        if (value.isJsonArray()) {
            List<JsonElement> values = new ArrayList<>();
            value.getAsJsonArray().forEach(element -> values.add(normalizeAlternatives(element)));
            values.sort(Comparator.comparing(QuestAuthorityJson::canonicalString));
            JsonArray normalized = new JsonArray();
            values.forEach(normalized::add);
            return normalized;
        }
        if (value.isJsonObject()) {
            JsonObject normalized = new JsonObject();
            value.getAsJsonObject().entrySet().stream().sorted(java.util.Map.Entry.comparingByKey())
                    .forEach(entry -> normalized.add(entry.getKey(), normalizeAlternatives(entry.getValue())));
            return normalized;
        }
        return value.deepCopy();
    }

    private static JsonObject document(String domain, JsonArray entries) {
        JsonObject document = new JsonObject();
        document.addProperty("canonicalization", QuestAuthorityJson.CANONICALIZATION);
        document.addProperty("domain", domain);
        document.add("entries", entries);
        return document;
    }

    private static Document freeze(JsonObject document) {
        byte[] bytes = QuestAuthorityJson.canonicalBytes(document);
        return new Document(document, bytes, QuestAuthorityJson.sha256(bytes));
    }

    private static String requireNamespacedId(String value, String kind) {
        if (value == null || !value.matches("[a-z0-9_.-]+:[a-z0-9_./-]+")) {
            throw new IllegalArgumentException("invalid " + kind + " namespaced id: " + value);
        }
        return value;
    }

    private static void requireUniqueAndBounded(List<String> ids, int maximum, String kind) {
        if (ids.size() > maximum) throw new IllegalStateException(kind + " snapshot exceeds " + maximum + " entries");
        for (int index = 1; index < ids.size(); index++) {
            if (ids.get(index - 1).equals(ids.get(index))) {
                throw new IllegalArgumentException("duplicate " + kind + " id: " + ids.get(index));
            }
        }
    }

    private static final class UnsupportedRecipe extends RuntimeException {
        private final String safeCode;
        private UnsupportedRecipe(String safeCode) { this.safeCode = safeCode; }
    }
}
