package com.seggellion.britannia_mod.quest.authority;

import com.google.gson.JsonObject;
import net.minecraft.SharedConstants;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.BlastingRecipe;
import net.minecraft.world.item.crafting.CampfireCookingRecipe;
import net.minecraft.world.item.crafting.CookingBookCategory;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapedRecipePattern;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.item.crafting.SmeltingRecipe;
import net.minecraft.world.item.crafting.SmithingTransformRecipe;
import net.minecraft.world.item.crafting.SmokingRecipe;
import net.minecraft.world.item.crafting.StonecutterRecipe;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The production generator ({@link QuestAuthoritySnapshot#recipeEntry}) on real recipes of every supported serializer.
 * Contract v1 r3 section 4.3: a supported entry carries output and exactly one behavior field; an unsupported entry
 * carries id, serializer, support and unsupported_reason and nothing else. Rails' closed parser
 * (QuestAuthority::Envelope#validate_recipe_entry!) rejects the whole envelope for any other key set.
 */
class QuestAuthorityRecipeEntryTest {
    private static final Set<String> UNSUPPORTED_KEYS = Set.of("id", "serializer", "support", "unsupported_reason");
    private static HolderLookup.Provider registries;

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        registries = new RegistryAccess.ImmutableRegistryAccess(BuiltInRegistries.REGISTRY.stream().toList());
    }

    /** One recipe per supported serializer, built around the result stack under test, with its expected behavior field. */
    private static Map<String, Map.Entry<String, Function<ItemStack, Recipe<?>>>> serializers() {
        Ingredient log = Ingredient.of(Items.OAK_LOG);
        Map<String, Map.Entry<String, Function<ItemStack, Recipe<?>>>> recipes = new LinkedHashMap<>();
        recipes.put("minecraft:crafting_shaped", Map.entry("shape", result -> new ShapedRecipe("",
                CraftingBookCategory.MISC, ShapedRecipePattern.of(Map.of('#', log), "#"), result)));
        recipes.put("minecraft:crafting_shapeless", Map.entry("inputs", result -> new ShapelessRecipe("",
                CraftingBookCategory.MISC, result, NonNullList.of(Ingredient.EMPTY, log))));
        recipes.put("minecraft:smelting", Map.entry("inputs",
                result -> new SmeltingRecipe("", CookingBookCategory.MISC, log, result, 0.1f, 200)));
        recipes.put("minecraft:blasting", Map.entry("inputs",
                result -> new BlastingRecipe("", CookingBookCategory.MISC, log, result, 0.1f, 100)));
        recipes.put("minecraft:smoking", Map.entry("inputs",
                result -> new SmokingRecipe("", CookingBookCategory.FOOD, log, result, 0.1f, 100)));
        recipes.put("minecraft:campfire_cooking", Map.entry("inputs",
                result -> new CampfireCookingRecipe("", CookingBookCategory.FOOD, log, result, 0.1f, 600)));
        recipes.put("minecraft:stonecutting", Map.entry("inputs", result -> new StonecutterRecipe("", log, result)));
        recipes.put("minecraft:smithing_transform", Map.entry("roles", result -> new SmithingTransformRecipe(
                Ingredient.of(Items.NETHERITE_UPGRADE_SMITHING_TEMPLATE), Ingredient.of(Items.DIAMOND_SWORD),
                Ingredient.of(Items.NETHERITE_INGOT), result)));
        return recipes;
    }

    private static JsonObject generate(String serializer, ItemStack result) {
        Recipe<?> recipe = serializers().get(serializer).getValue().apply(result);
        String path = serializer.substring(serializer.indexOf(':') + 1);
        return QuestAuthoritySnapshot.recipeEntry(
                new RecipeHolder<>(ResourceLocation.fromNamespaceAndPath("britannia_mod", "probe/" + path), recipe),
                registries);
    }

    private static ItemStack withComponents() {
        ItemStack stack = new ItemStack(Items.OAK_PLANKS, 4);
        stack.set(DataComponents.CUSTOM_NAME, Component.literal("Named planks"));
        return stack;
    }

    @Test
    void supportedEntriesCarryOutputAndExactlyTheirBehaviorField() {
        serializers().forEach((serializer, spec) -> {
            JsonObject entry = generate(serializer, new ItemStack(Items.OAK_PLANKS, 4));
            assertEquals("supported", entry.get("support").getAsString(), serializer);
            assertEquals(new TreeSet<>(Set.of("id", "serializer", "support", "output", spec.getKey())),
                    new TreeSet<>(entry.keySet()), serializer);
            assertEquals("minecraft:oak_planks", entry.getAsJsonObject("output").get("item").getAsString(), serializer);
            assertEquals(4, entry.getAsJsonObject("output").get("count").getAsInt(), serializer);
        });
    }

    @Test
    void aComponentResultIsUnsupportedWithExactlyTheContractFields() {
        for (String serializer : serializers().keySet()) {
            assertUnsupportedExactly(generate(serializer, withComponents()), serializer, "output_components");
        }
    }

    @Test
    void anEmptyResultIsUnsupportedWithExactlyTheContractFields() {
        for (String serializer : serializers().keySet()) {
            assertUnsupportedExactly(generate(serializer, ItemStack.EMPTY), serializer, "empty_output");
        }
    }

    @Test
    void generatedEntriesFormOneCanonicalSnapshot() {
        List<JsonObject> entries = new java.util.ArrayList<>();
        serializers().keySet().forEach(serializer -> entries.add(generate(serializer, withComponents())));
        var snapshot = QuestAuthoritySnapshot.recipesFromEntries(entries);
        assertEquals(serializers().size(), snapshot.json().getAsJsonArray("entries").size());
        snapshot.json().getAsJsonArray("entries").forEach(element ->
                assertEquals(new TreeSet<>(UNSUPPORTED_KEYS), new TreeSet<>(element.getAsJsonObject().keySet())));
    }

    private static void assertUnsupportedExactly(JsonObject entry, String serializer, String reason) {
        assertEquals(new TreeSet<>(UNSUPPORTED_KEYS), new TreeSet<>(entry.keySet()), serializer);
        assertEquals("unsupported", entry.get("support").getAsString(), serializer);
        assertEquals(reason, entry.get("unsupported_reason").getAsString(), serializer);
        assertEquals(serializer, entry.get("serializer").getAsString());
    }
}
