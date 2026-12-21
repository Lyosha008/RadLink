package org.Lyosha008.radlink;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Stream;

public final class CraftingRecipeDefinitions {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final String DEFINITION_FILE = "recipes.json";

    private CraftingRecipeDefinitions() {}

    public static void generate(Path worldRoot) throws IOException {
        Set<ResourceLocation> recipeIds = new HashSet<>();
        Path definitionsFile = worldRoot.resolve(DEFINITION_FILE);
        if (Files.exists(definitionsFile)) {
            JsonElement definitions;
            try (Reader reader = Files.newBufferedReader(definitionsFile, StandardCharsets.UTF_8)) {
                definitions = JsonParser.parseReader(reader);
            } catch (JsonParseException e) {
                throw new IOException("Invalid JSON in " + definitionsFile, e);
            }

            if (!definitions.isJsonArray()) {
                throw new IOException("'" + DEFINITION_FILE + "' must contain an array of recipe definitions.");
            }

            for (int index = 0; index < definitions.getAsJsonArray().size(); index++) {
                JsonElement element = definitions.getAsJsonArray().get(index);
                if (!element.isJsonObject()) {
                    throw new IOException("Recipe definition at index " + index + " must be an object.");
                }
                generateRecipe(worldRoot, element.getAsJsonObject(), recipeIds,
                    DEFINITION_FILE + " at index " + index, null);
            }
        }

        Path individualDefinitionsDir = worldRoot.resolve("recipes");
        if (Files.isSymbolicLink(individualDefinitionsDir)) {
            throw new IOException("Recipe definitions directory must not be a symbolic link: "
                + individualDefinitionsDir);
        }
        if (Files.isDirectory(individualDefinitionsDir)) {
            try (Stream<Path> files = Files.walk(individualDefinitionsDir)) {
                for (Path definitionFile : files
                    .filter(Files::isRegularFile)
                    .filter(path -> !Files.isSymbolicLink(path))
                    .filter(path -> path.getFileName().toString().endsWith(".json"))
                    .sorted()
                    .toList()) {
                    JsonElement definition;
                    try (Reader reader = Files.newBufferedReader(definitionFile, StandardCharsets.UTF_8)) {
                        definition = JsonParser.parseReader(reader);
                    } catch (JsonParseException e) {
                        throw new IOException("Invalid JSON in " + definitionFile, e);
                    }
                    if (!definition.isJsonObject()) {
                        throw new IOException("Recipe definition in " + definitionFile + " must be an object.");
                    }

                    String defaultId = individualDefinitionsDir.relativize(definitionFile).toString()
                        .replace('\\', '/');
                    defaultId = defaultId.substring(0, defaultId.length() - ".json".length());
                    generateRecipe(worldRoot, definition.getAsJsonObject(), recipeIds,
                        definitionFile.toString(), defaultId);
                }
            }
        }
    }

    private static void generateRecipe(Path worldRoot, JsonObject definition, Set<ResourceLocation> recipeIds,
                                       String source, String defaultId) throws IOException {
        ResourceLocation recipeId;
        JsonObject vanillaRecipe;
        try {
            recipeId = parseRecipeId(definition, defaultId);
            if (!recipeIds.add(recipeId)) {
                throw new IllegalArgumentException("Duplicate recipe id '" + recipeId + "'.");
            }
            vanillaRecipe = toVanillaRecipe(definition);
        } catch (IllegalArgumentException e) {
            throw new IOException("Invalid recipe definition in " + source + ": " + e.getMessage(), e);
        }

        Path namespaceRecipes = worldRoot.resolve("data").resolve(recipeId.getNamespace())
            .resolve("recipes").normalize();
        Path recipePath = namespaceRecipes.resolve(recipeId.getPath() + ".json").normalize();
        if (!recipePath.startsWith(namespaceRecipes)) {
            throw new IOException("Recipe id escapes its recipe directory: " + recipeId);
        }

        Files.createDirectories(recipePath.getParent());
        Files.writeString(recipePath, GSON.toJson(vanillaRecipe) + System.lineSeparator(), StandardCharsets.UTF_8);
    }

    static JsonObject toVanillaRecipe(JsonObject definition) {
        if (!definition.has("type") || !definition.get("type").isJsonPrimitive()
            || !definition.getAsJsonPrimitive("type").isString()) {
            throw new IllegalArgumentException("'type' must be a string.");
        }

        String type = normalizeType(definition.get("type").getAsString());
        JsonObject recipe = definition.deepCopy();
        recipe.remove("id");
        recipe.addProperty("type", type);

        if (isShaped(type)) {
            if (!recipe.has("pattern") || !recipe.get("pattern").isJsonArray()
                || !recipe.has("key") || !recipe.get("key").isJsonObject()) {
                throw new IllegalArgumentException("Shaped recipes require a 'pattern' array and a 'key' object.");
            }
            JsonObject normalizedKey = new JsonObject();
            for (var entry : recipe.getAsJsonObject("key").entrySet()) {
                normalizedKey.add(entry.getKey(), normalizeIngredient(entry.getValue()));
            }
            recipe.add("key", normalizedKey);
        }

        if (isShapeless(type)) {
            if (!recipe.has("ingredients") || !recipe.get("ingredients").isJsonArray()) {
                throw new IllegalArgumentException("Shapeless recipes require an 'ingredients' array.");
            }
            recipe.add("ingredients", normalizeIngredients(recipe.getAsJsonArray("ingredients")));
        }

        if (isCooking(type)) {
            if (!recipe.has("ingredient")) {
                throw new IllegalArgumentException("Cooking recipes require an 'ingredient'.");
            }
            recipe.add("ingredient", normalizeIngredient(recipe.get("ingredient")));
        }

        if (!recipe.has("result")) {
            throw new IllegalArgumentException("Recipes require a 'result'.");
        }
        recipe.add("result", isCooking(type)
            ? normalizeCookingResult(recipe.get("result"))
            : normalizeCraftingResult(recipe.get("result")));

        return recipe;
    }

    private static ResourceLocation parseRecipeId(JsonObject definition, String defaultId) {
        if (!definition.has("id") && defaultId == null) {
            throw new IllegalArgumentException("'id' must be a recipe id string.");
        }
        if (definition.has("id") && (!definition.get("id").isJsonPrimitive()
            || !definition.getAsJsonPrimitive("id").isString())) {
            throw new IllegalArgumentException("'id' must be a recipe id string.");
        }

        String rawId = definition.has("id") ? definition.get("id").getAsString().trim() : defaultId;
        ResourceLocation id = ResourceLocation.tryParse(rawId.contains(":") ? rawId : "radlink:" + rawId);
        if (id == null || id.getPath().isBlank() || id.getPath().contains("..")) {
            throw new IllegalArgumentException("Invalid recipe id '" + rawId + "'.");
        }
        return id;
    }

    private static String normalizeType(String rawType) {
        String type = rawType.trim().toLowerCase(Locale.ROOT);
        return switch (type) {
            case "shaped", "crafting_shaped" -> "minecraft:crafting_shaped";
            case "shapeless", "crafting_shapeless" -> "minecraft:crafting_shapeless";
            case "smelting", "furnace" -> "minecraft:smelting";
            case "blasting", "blast_furnace" -> "minecraft:blasting";
            case "smoking", "smoker" -> "minecraft:smoking";
            case "campfire", "campfire_cooking" -> "minecraft:campfire_cooking";
            default -> {
                if (type.equals("minecraft:crafting_shaped") || type.equals("minecraft:crafting_shapeless")
                    || type.equals("minecraft:smelting") || type.equals("minecraft:blasting")
                    || type.equals("minecraft:smoking") || type.equals("minecraft:campfire_cooking")) {
                    yield type;
                }
                throw new IllegalArgumentException("Unsupported recipe type '" + rawType + "'.");
            }
        };
    }

    private static boolean isShaped(String type) {
        return "minecraft:crafting_shaped".equals(type);
    }

    private static boolean isShapeless(String type) {
        return "minecraft:crafting_shapeless".equals(type);
    }

    private static boolean isCooking(String type) {
        return type.equals("minecraft:smelting") || type.equals("minecraft:blasting")
            || type.equals("minecraft:smoking") || type.equals("minecraft:campfire_cooking");
    }

    private static JsonArray normalizeIngredients(JsonArray ingredients) {
        JsonArray normalized = new JsonArray();
        for (JsonElement ingredient : ingredients) {
            normalized.add(normalizeIngredient(ingredient));
        }
        return normalized;
    }

    private static JsonElement normalizeIngredient(JsonElement ingredient) {
        if (ingredient.isJsonPrimitive() && ingredient.getAsJsonPrimitive().isString()) {
            return ingredientFromId(ingredient.getAsString());
        }
        if (ingredient.isJsonArray()) {
            return normalizeIngredients(ingredient.getAsJsonArray());
        }
        if (!ingredient.isJsonObject()) {
            throw new IllegalArgumentException("Ingredients must be item IDs, tags, alternatives, or objects.");
        }

        JsonObject normalized = ingredient.getAsJsonObject().deepCopy();
        if (normalized.has("item") && normalized.get("item").isJsonPrimitive()) {
            normalized.addProperty("item", normalizeItemId(normalized.get("item").getAsString(), "minecraft"));
        }
        if (normalized.has("tag") && normalized.get("tag").isJsonPrimitive()) {
            normalized.addProperty("tag", normalizeItemId(normalized.get("tag").getAsString(), "minecraft"));
        }
        return normalized;
    }

    private static JsonObject ingredientFromId(String rawId) {
        String value = rawId.trim();
        if (value.startsWith("#")) {
            JsonObject tag = new JsonObject();
            tag.addProperty("tag", normalizeItemId(value.substring(1), "minecraft"));
            return tag;
        }
        JsonObject item = new JsonObject();
        item.addProperty("item", normalizeItemId(value, "minecraft"));
        return item;
    }

    private static JsonElement normalizeCraftingResult(JsonElement result) {
        if (result.isJsonPrimitive() && result.getAsJsonPrimitive().isString()) {
            JsonObject normalized = new JsonObject();
            normalized.addProperty("item", normalizeItemId(result.getAsString(), RadlinkCommon.MOD_ID));
            normalized.addProperty("count", 1);
            return normalized;
        }
        if (!result.isJsonObject()) {
            throw new IllegalArgumentException("Crafting result must be an item ID or an object.");
        }

        JsonObject normalized = result.getAsJsonObject().deepCopy();
        String itemField = normalized.has("item") ? "item" : "id";
        if (!normalized.has(itemField) || !normalized.get(itemField).isJsonPrimitive()) {
            throw new IllegalArgumentException("Crafting result object must contain an 'item' ID.");
        }
        if (normalized.has("count") && (!normalized.get("count").isJsonPrimitive()
            || !normalized.getAsJsonPrimitive("count").isNumber() || normalized.get("count").getAsInt() < 1)) {
            throw new IllegalArgumentException("Crafting result 'count' must be a positive integer.");
        }
        normalized.addProperty("item", normalizeItemId(normalized.get(itemField).getAsString(), RadlinkCommon.MOD_ID));
        normalized.remove("id");
        return normalized;
    }

    private static JsonElement normalizeCookingResult(JsonElement result) {
        String itemId;
        if (result.isJsonPrimitive() && result.getAsJsonPrimitive().isString()) {
            itemId = result.getAsString();
        } else if (result.isJsonObject()) {
            JsonObject resultObject = result.getAsJsonObject();
            String itemField = resultObject.has("item") ? "item" : "id";
            if (!resultObject.has(itemField) || !resultObject.get(itemField).isJsonPrimitive()) {
                throw new IllegalArgumentException("Cooking result object must contain an 'item' ID.");
            }
            if (resultObject.has("count") && resultObject.get("count").getAsInt() != 1) {
                throw new IllegalArgumentException("Cooking recipes only support an output count of 1.");
            }
            itemId = resultObject.get(itemField).getAsString();
        } else {
            throw new IllegalArgumentException("Cooking result must be an item ID or an object.");
        }

        return new com.google.gson.JsonPrimitive(normalizeItemId(itemId, RadlinkCommon.MOD_ID));
    }

    private static String normalizeItemId(String rawId, String defaultNamespace) {
        String value = rawId.trim();
        ResourceLocation id = ResourceLocation.tryParse(value.contains(":") ? value : defaultNamespace + ":" + value);
        if (id == null) {
            throw new IllegalArgumentException("Invalid item or tag id '" + rawId + "'.");
        }
        return id.toString();
    }
}