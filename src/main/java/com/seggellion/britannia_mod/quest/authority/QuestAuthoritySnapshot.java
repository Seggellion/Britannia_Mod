package com.seggellion.britannia_mod.quest.authority;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.item.crafting.SingleItemRecipe;
import net.minecraft.world.item.crafting.SmithingTransformRecipe;
import net.neoforged.neoforge.common.crafting.CompoundIngredient;
import net.neoforged.neoforge.common.crafting.DifferenceIngredient;
import net.neoforged.neoforge.common.crafting.ICustomIngredient;
import net.neoforged.neoforge.common.crafting.IntersectionIngredient;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/** Immutable contract-v1 entity and recipe snapshots captured from loaded server state. */
public final class QuestAuthoritySnapshot {
    public static final String ENTITY_DOMAIN = "uc-attest/entity-snapshot/v1";
    public static final String RECIPE_DOMAIN = "uc-attest/recipe-snapshot/v1";
    public static final String RECIPE_ENTRY_DOMAIN = "uc-attest/recipe-entry/v1";
    public static final int MAX_ENTITY_ENTRIES = 4_096;
    public static final int MAX_RECIPE_ENTRIES = 20_000;
    private static final Set<String> SUPPORTED_SERIALIZERS = Set.of(
            "minecraft:crafting_shaped", "minecraft:crafting_shapeless", "minecraft:smelting",
            "minecraft:blasting", "minecraft:smoking", "minecraft:campfire_cooking",
            "minecraft:stonecutting", "minecraft:smithing_transform");

    private QuestAuthoritySnapshot() {}

    public record Document(JsonObject json, byte[] canonicalBytes, String digest) {
        public Document {
            json = Objects.requireNonNull(json).deepCopy();
            canonicalBytes = canonicalBytes.clone();
            if (digest == null || !digest.matches("[0-9a-f]{64}")) throw new IllegalArgumentException("invalid digest");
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
        JsonObject document = new JsonObject();
        document.addProperty("schema", ENTITY_DOMAIN);
        document.add("entries", entries);
        return freeze(document, ENTITY_DOMAIN);
    }

    public static Document entitiesFromRegistry() {
        return entities(BuiltInRegistries.ENTITY_TYPE.keySet().stream().map(Object::toString).toList());
    }

    public static Document recipes(net.minecraft.server.MinecraftServer server) {
        Objects.requireNonNull(server, "server");
        HolderLookup.Provider registries = server.registryAccess();
        List<JsonObject> entries = new ArrayList<>();
        for (RecipeHolder<?> holder : server.getRecipeManager().getRecipes()) entries.add(recipeEntry(holder, registries));
        return recipesFromEntries(entries);
    }

    static Document recipesFromEntries(List<JsonObject> sourceEntries) {
        List<JsonObject> entries = sourceEntries.stream().map(JsonObject::deepCopy)
                .collect(java.util.stream.Collectors.toCollection(ArrayList::new));
        entries.sort(Comparator.comparing(entry -> entry.get("id").getAsString()));
        if (entries.size() > MAX_RECIPE_ENTRIES) throw new IllegalStateException("recipe snapshot exceeds limit");
        entries.forEach(QuestAuthoritySnapshot::requireRecipeEntryWithinLimit);
        for (int index = 1; index < entries.size(); index++) {
            if (entries.get(index - 1).get("id").equals(entries.get(index).get("id"))) {
                throw new IllegalStateException("duplicate recipe id in RecipeManager");
            }
        }
        JsonArray array = new JsonArray();
        entries.forEach(array::add);
        JsonObject document = new JsonObject();
        document.addProperty("schema", RECIPE_DOMAIN);
        document.add("entries", array);
        return freeze(document, RECIPE_DOMAIN);
    }

    static JsonObject recipeEntry(RecipeHolder<?> holder, HolderLookup.Provider registries) {
        String id = requireNamespacedId(holder.id().toString(), "recipe");
        Recipe<?> recipe = holder.value();
        var serializerKey = BuiltInRegistries.RECIPE_SERIALIZER.getKey(recipe.getSerializer());
        if (serializerKey == null) throw new IllegalStateException("unregistered recipe serializer");
        String serializer = requireNamespacedId(serializerKey.toString(), "recipe serializer");
        try {
            if (recipe.isSpecial() || serializer.equals("minecraft:smithing_trim")
                    || serializer.equals("minecraft:crafting_decorated_pot")) {
                throw new UnsupportedRecipe("special_serializer");
            }
            if (!SUPPORTED_SERIALIZERS.contains(serializer)) throw new UnsupportedRecipe("unknown_serializer");
            // Built whole or not at all: a behavior field written before a later field fails must never reach an
            // unsupported entry (contract v1 r3 section 4.3; Rails' parser rejects the envelope for any extra key).
            JsonObject supported = recipeHeader(id, serializer, "supported");
            addShape(supported, serializer, recipe, registries);
            supported.add("output", output(recipe, registries));
            return supported;
        } catch (UnsupportedRecipe unsupported) {
            JsonObject entry = recipeHeader(id, serializer, "unsupported");
            entry.addProperty("unsupported_reason", unsupported.safeCode);
            return entry;
        }
    }

    private static JsonObject recipeHeader(String id, String serializer, String support) {
        JsonObject entry = new JsonObject();
        entry.addProperty("id", id);
        entry.addProperty("serializer", serializer);
        entry.addProperty("support", support);
        return entry;
    }

    private static void addShape(JsonObject entry, String serializer, Recipe<?> recipe,
                                 HolderLookup.Provider registries) {
        switch (serializer) {
            case "minecraft:crafting_shaped" -> {
                if (!(recipe instanceof ShapedRecipe shaped)) throw new UnsupportedRecipe("unknown_serializer");
                JsonObject shape = new JsonObject();
                int width = shaped.getWidth();
                int height = shaped.getHeight();
                if (width < 1 || width > 3 || height < 1 || height > 3 || width * height > 9) {
                    throw new IllegalStateException("shaped recipe dimensions exceed limit");
                }
                shape.addProperty("width", width);
                shape.addProperty("height", height);
                JsonArray slots = new JsonArray();
                List<Ingredient> ingredients = shaped.getIngredients();
                if (ingredients.size() != width * height) {
                    throw new UnsupportedRecipe("custom_ingredient");
                }
                for (Ingredient ingredient : ingredients) {
                    slots.add(ingredient.isEmpty() ? JsonNull.INSTANCE : ingredient(ingredient, 0));
                }
                shape.add("slots", slots);
                entry.add("shape", shape);
            }
            case "minecraft:crafting_shapeless" -> {
                if (!(recipe instanceof ShapelessRecipe)) throw new UnsupportedRecipe("unknown_serializer");
                addInputs(entry, recipe.getIngredients(), true);
            }
            case "minecraft:smelting", "minecraft:blasting", "minecraft:smoking",
                    "minecraft:campfire_cooking" -> {
                if (!(recipe instanceof AbstractCookingRecipe)) throw new UnsupportedRecipe("unknown_serializer");
                addInputs(entry, exactlyOne(recipe.getIngredients()), false);
            }
            case "minecraft:stonecutting" -> {
                if (!(recipe instanceof SingleItemRecipe)) throw new UnsupportedRecipe("unknown_serializer");
                addInputs(entry, exactlyOne(recipe.getIngredients()), false);
            }
            case "minecraft:smithing_transform" -> {
                if (!(recipe instanceof SmithingTransformRecipe)) throw new UnsupportedRecipe("unknown_serializer");
                // The recipe codec cannot encode an empty result, which would misreport empty_output as
                // custom_ingredient. Settle the output's own reason first.
                output(recipe, registries);
                RegistryOps<JsonElement> ops = RegistryOps.create(JsonOps.INSTANCE, registries);
                JsonObject encoded = Recipe.CODEC.encodeStart(ops, recipe).result()
                        .orElseThrow(() -> new UnsupportedRecipe("custom_ingredient")).getAsJsonObject();
                JsonObject roles = new JsonObject();
                for (String role : List.of("template", "base", "addition")) {
                    Ingredient value = Ingredient.CODEC.parse(ops, encoded.get(role)).result()
                            .orElseThrow(() -> new UnsupportedRecipe("custom_ingredient"));
                    roles.add(role, ingredient(value, 0));
                }
                entry.add("roles", roles);
            }
            default -> throw new UnsupportedRecipe("unknown_serializer");
        }
    }

    private static List<Ingredient> exactlyOne(List<Ingredient> ingredients) {
        if (ingredients.size() != 1) throw new UnsupportedRecipe("custom_ingredient");
        return ingredients;
    }

    private static void addInputs(JsonObject entry, List<Ingredient> ingredients, boolean sort) {
        if (ingredients.isEmpty() || ingredients.size() > 9) throw new UnsupportedRecipe("custom_ingredient");
        List<JsonObject> normalized = ingredients.stream().map(value -> ingredient(value, 0))
                .collect(java.util.stream.Collectors.toCollection(ArrayList::new));
        if (sort) normalized.sort(Comparator.comparing(QuestAuthorityJson::canonicalString));
        JsonArray inputs = new JsonArray();
        normalized.forEach(inputs::add);
        entry.add("inputs", inputs);
    }

    private static JsonObject output(Recipe<?> recipe, HolderLookup.Provider registries) {
        ItemStack result;
        try {
            result = recipe.getResultItem(registries);
        } catch (RuntimeException failure) {
            throw new UnsupportedRecipe("empty_output");
        }
        if (result.isEmpty()) throw new UnsupportedRecipe("empty_output");
        if (!result.isComponentsPatchEmpty()) throw new UnsupportedRecipe("output_components");
        var item = BuiltInRegistries.ITEM.getKey(result.getItem());
        if (item == null || result.getCount() < 1) throw new UnsupportedRecipe("empty_output");
        JsonObject output = new JsonObject();
        output.addProperty("item", item.toString());
        output.addProperty("count", result.getCount());
        return output;
    }

    private static JsonObject ingredient(Ingredient ingredient, int resolverDepth) {
        if (ingredient == null || ingredient.isEmpty()) throw new UnsupportedRecipe("empty_ingredient");
        TreeMap<String, JsonObject> alternatives = new TreeMap<>();
        TreeSet<String> allMembers = new TreeSet<>();
        if (ingredient.isCustom()) {
            ICustomIngredient custom = ingredient.getCustomIngredient();
            if (custom == null || !custom.isSimple() || resolverDepth >= 4) {
                throw new UnsupportedRecipe("custom_ingredient");
            }
            String resolver = String.valueOf(NeoForgeRegistries.INGREDIENT_TYPES.getKey(custom.getType()));
            List<Ingredient> children;
            if (custom instanceof CompoundIngredient compound && resolver.equals("neoforge:compound")) {
                children = compound.children();
            } else if (custom instanceof IntersectionIngredient intersection && resolver.equals("neoforge:intersection")) {
                children = intersection.children();
            } else if (custom instanceof DifferenceIngredient difference && resolver.equals("neoforge:difference")) {
                children = List.of(difference.base(), difference.subtracted());
            } else {
                throw new UnsupportedRecipe("custom_ingredient");
            }
            JsonObject alternative = new JsonObject();
            alternative.addProperty("resolver", requireNamespacedId(resolver, "ingredient resolver"));
            alternative.addProperty("resolver_version", 1);
            JsonArray inputs = new JsonArray();
            children.forEach(child -> inputs.add(ingredient(child, resolverDepth + 1)));
            alternative.add("inputs", inputs);
            JsonArray members = memberArray(ingredient.getItems(), allMembers);
            alternative.add("members", members);
            alternatives.put(QuestAuthorityJson.canonicalString(alternative), alternative);
        } else {
            for (Ingredient.Value value : ingredient.getValues()) {
                JsonObject alternative = new JsonObject();
                if (value instanceof Ingredient.ItemValue itemValue) {
                    if (!itemValue.item().isComponentsPatchEmpty()) throw new UnsupportedRecipe("custom_ingredient");
                    String item = itemId(itemValue.item());
                    alternative.addProperty("item", item);
                    allMembers.add(item);
                } else if (value instanceof Ingredient.TagValue tagValue) {
                    alternative.addProperty("tag", requireNamespacedId(tagValue.tag().location().toString(),
                            "ingredient tag"));
                    alternative.add("members", memberArray(value.getItems(), allMembers));
                } else {
                    throw new UnsupportedRecipe("custom_ingredient");
                }
                alternatives.put(QuestAuthorityJson.canonicalString(alternative), alternative);
            }
        }
        if (alternatives.isEmpty() || allMembers.isEmpty()) throw new UnsupportedRecipe("empty_ingredient");
        if (alternatives.size() > QuestAuthorityLimits.MAX_ALTERNATIVES) {
            throw new IllegalStateException("ingredient alternatives limit exceeded");
        }
        JsonArray values = new JsonArray();
        alternatives.values().forEach(values::add);
        JsonObject result = new JsonObject();
        result.add("alternatives", values);
        return result;
    }

    private static JsonArray memberArray(java.util.Collection<ItemStack> stacks, Set<String> aggregate) {
        return memberArray(stacks.stream().toArray(ItemStack[]::new), aggregate);
    }

    private static JsonArray memberArray(ItemStack[] stacks, Set<String> aggregate) {
        TreeSet<String> members = new TreeSet<>();
        for (ItemStack stack : stacks) members.add(itemId(stack));
        if (members.size() > QuestAuthorityLimits.MAX_MEMBERS) {
            throw new IllegalStateException("ingredient members limit exceeded");
        }
        aggregate.addAll(members);
        JsonArray result = new JsonArray();
        members.forEach(result::add);
        return result;
    }

    private static String itemId(ItemStack stack) {
        var key = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (key == null) throw new UnsupportedRecipe("custom_ingredient");
        return requireNamespacedId(key.toString(), "item");
    }

    private static Document freeze(JsonObject document, String domain) {
        byte[] bytes = QuestAuthorityJson.canonicalBytes(document);
        return new Document(document, bytes, QuestAuthorityJson.digest(domain, bytes));
    }

    private static String requireNamespacedId(String value, String kind) {
        if (value == null || !value.matches("[a-z0-9_.-]+:[a-z0-9_./-]+")) {
            throw new IllegalArgumentException("invalid " + kind + " namespaced id: " + value);
        }
        return QuestAuthorityLimits.requireString(value, QuestAuthorityLimits.MAX_STRING_BYTES, kind);
    }

    private static void requireRecipeEntryWithinLimit(JsonObject entry) {
        if (QuestAuthorityJson.canonicalBytes(entry).length > QuestAuthorityLimits.MAX_RECIPE_ENTRY_BYTES) {
            throw new IllegalStateException("recipe entry limit exceeded");
        }
        requireRecipeCardinality(entry);
    }

    private static void requireRecipeCardinality(JsonElement value) {
        if (value.isJsonPrimitive() && value.getAsJsonPrimitive().isString()) {
            QuestAuthorityLimits.requireString(value.getAsString(), QuestAuthorityLimits.MAX_STRING_BYTES,
                    "recipe string");
        } else if (value.isJsonArray()) {
            value.getAsJsonArray().forEach(QuestAuthoritySnapshot::requireRecipeCardinality);
        } else if (value.isJsonObject()) {
            JsonObject object = value.getAsJsonObject();
            if (object.has("alternatives") && object.getAsJsonArray("alternatives").size()
                    > QuestAuthorityLimits.MAX_ALTERNATIVES) {
                throw new IllegalStateException("ingredient alternatives limit exceeded");
            }
            if (object.has("members") && object.getAsJsonArray("members").size()
                    > QuestAuthorityLimits.MAX_MEMBERS) {
                throw new IllegalStateException("ingredient members limit exceeded");
            }
            if (object.has("width") || object.has("height") || object.has("slots")) {
                int width = object.get("width").getAsInt();
                int height = object.get("height").getAsInt();
                int slots = object.getAsJsonArray("slots").size();
                if (width < 1 || width > 3 || height < 1 || height > 3 || slots != width * height || slots > 9) {
                    throw new IllegalStateException("shaped recipe dimensions exceed limit");
                }
            }
            object.entrySet().forEach(entry -> requireRecipeCardinality(entry.getValue()));
        }
    }

    private static void requireUniqueAndBounded(List<String> ids, int maximum, String kind) {
        if (ids.size() > maximum) throw new IllegalStateException(kind + " snapshot exceeds limit");
        if (new LinkedHashSet<>(ids).size() != ids.size()) throw new IllegalArgumentException("duplicate " + kind + " id");
    }

    private static final class UnsupportedRecipe extends RuntimeException {
        private final String safeCode;
        private UnsupportedRecipe(String safeCode) { this.safeCode = safeCode; }
    }
}
