package org.Lyosha008.radlink;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.stream.Stream;

final class DefaultItemRecipeCleanup {
    private DefaultItemRecipeCleanup() {}

    static void removeOrphanedFallbackRecipes(Path recipesDirectory, Set<String> registeredItemIds)
        throws IOException {
        if (Files.notExists(recipesDirectory)) {
            return;
        }

        Path normalizedDirectory = recipesDirectory.toAbsolutePath().normalize();
        try (Stream<Path> paths = Files.walk(normalizedDirectory)) {
            for (Path recipeFile : paths
                .filter(Files::isRegularFile)
                .filter(path -> !Files.isSymbolicLink(path))
                .filter(path -> path.getFileName().toString().endsWith(".json"))
                .sorted()
                .toList()) {
                String resultId = getFallbackRecipeResultId(recipeFile);
                if (resultId == null || !resultId.startsWith("radlink:")
                    || registeredItemIds.contains(resultId)) {
                    continue;
                }

                Path expectedFile = normalizedDirectory.resolve(resultId.substring("radlink:".length()) + ".json")
                    .normalize();
                if (expectedFile.startsWith(normalizedDirectory) && expectedFile.equals(recipeFile)) {
                    Files.deleteIfExists(recipeFile);
                }
            }
        }
    }

    private static String getFallbackRecipeResultId(Path recipeFile) throws IOException {
        JsonElement element;
        try {
            element = JsonParser.parseString(Files.readString(recipeFile, StandardCharsets.UTF_8));
        } catch (JsonParseException e) {
            return null;
        }
        if (!element.isJsonObject()) {
            return null;
        }

        JsonObject recipe = element.getAsJsonObject();
        if (recipe.size() != 3 || !recipe.has("type") || !recipe.has("ingredients") || !recipe.has("result")
            || !recipe.get("type").isJsonPrimitive()
            || !"minecraft:crafting_shapeless".equals(recipe.get("type").getAsString())
            || !recipe.get("ingredients").isJsonArray() || !recipe.get("result").isJsonObject()) {
            return null;
        }

        JsonArray ingredients = recipe.getAsJsonArray("ingredients");
        JsonObject result = recipe.getAsJsonObject("result");
        if (ingredients.size() != 1 || !ingredients.get(0).isJsonObject()
            || !result.has("item") || !result.has("count") || result.size() != 2) {
            return null;
        }

        JsonObject ingredient = ingredients.get(0).getAsJsonObject();
        JsonElement count = result.get("count");
        if (ingredient.size() != 1 || !ingredient.has("item") || !ingredient.get("item").isJsonPrimitive()
            || !"minecraft:diamond".equals(ingredient.get("item").getAsString())
            || !result.get("item").isJsonPrimitive() || !count.isJsonPrimitive()
            || !count.getAsJsonPrimitive().isNumber()) {
            return null;
        }

        try {
            return count.getAsInt() == 1 ? result.get("item").getAsString() : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }
}