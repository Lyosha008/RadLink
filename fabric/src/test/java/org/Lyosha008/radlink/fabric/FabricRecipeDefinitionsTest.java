package org.Lyosha008.radlink.fabric;

import org.Lyosha008.radlink.CraftingRecipeDefinitions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertTrue;

class FabricRecipeDefinitionsTest {
    @TempDir
    Path contentDirectory;

    @Test
    void generatesVanillaRecipesForCombinedAndIndividualDefinitions() throws IOException {
        Files.writeString(contentDirectory.resolve("recipes.json"), """
            [{
              "id": "combined_recipe",
              "type": "shapeless",
              "ingredients": ["minecraft:stone"],
              "result": "radlink:combined_item"
            }]
            """);
        Path individualRecipes = Files.createDirectories(contentDirectory.resolve("recipes"));
        Files.writeString(individualRecipes.resolve("single_recipe.json"), """
            {
              "type": "shapeless",
              "ingredients": ["minecraft:dirt"],
              "result": "radlink:single_item"
            }
            """);

        CraftingRecipeDefinitions.generate(contentDirectory);

        assertTrue(Files.isRegularFile(contentDirectory.resolve("data/radlink/recipes/combined_recipe.json")));
        assertTrue(Files.isRegularFile(contentDirectory.resolve("data/radlink/recipes/single_recipe.json")));
        assertTrue(Files.readString(contentDirectory.resolve("data/radlink/recipes/combined_recipe.json"))
            .contains("minecraft:crafting_shapeless"));
    }
}