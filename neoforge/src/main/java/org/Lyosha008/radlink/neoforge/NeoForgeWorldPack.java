package org.Lyosha008.radlink.neoforge;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackCompatibility;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.world.flag.FeatureFlagSet;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.AddPackFindersEvent;
import org.Lyosha008.radlink.CraftingRecipeDefinitions;
import org.Lyosha008.radlink.CustomDefinitions;
import org.Lyosha008.radlink.RadlinkCommon;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

final class NeoForgeWorldPack {
    private static final Logger LOGGER = LogManager.getLogger();
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final String MOD_ID = RadlinkCommon.MOD_ID;

    private NeoForgeWorldPack() {
    }

    static void prepareAndRegister(IEventBus modEventBus, Path contentDirectory) {
        try {
            prepare(contentDirectory);
        } catch (IOException exception) {
            throw new IllegalStateException("Failed to prepare RadLink NeoForge resources in " + contentDirectory, exception);
        }
        modEventBus.addListener((AddPackFindersEvent event) -> addPack(event, contentDirectory));
    }

    private static void prepare(Path root) throws IOException {
        List<CustomDefinitions.CustomItemDefinition> items = CustomDefinitions.loadItems(root);
        List<CustomDefinitions.CustomBlockDefinition> blocks = CustomDefinitions.loadBlocks(root);
        List<CustomDefinitions.CustomArmorDefinition> armors = CustomDefinitions.loadArmors(root);
        List<CustomDefinitions.CustomEffectDefinition> effects = CustomDefinitions.loadEffects(root);
        List<CustomDefinitions.CustomMobDefinition> mobs = CustomDefinitions.loadMobs(root);
        boolean hasDefinitions = !items.isEmpty() || !blocks.isEmpty() || !armors.isEmpty() || !effects.isEmpty()
            || !mobs.isEmpty()
            || Files.isRegularFile(root.resolve("recipes.json"));
        if (!hasDefinitions && !Files.isDirectory(root.resolve("assets")) && !Files.isDirectory(root.resolve("data"))) {
            return;
        }

        Files.createDirectories(root);
        writeIfMissing(root.resolve("pack.mcmeta"), "{\n  \"pack\": {\n    \"pack_format\": 18,\n    \"description\": \"RadLink custom content\"\n  }\n}\n");
        Path translationsPath = root.resolve("assets").resolve(MOD_ID).resolve("lang").resolve("en_us.json");
        JsonObject translations = loadTranslations(translationsPath);

        for (CustomDefinitions.CustomItemDefinition item : items) {
            ResourceLocation id = itemId(item.id());
            Path namespace = root.resolve("assets").resolve(id.getNamespace());
            Path textures = namespace.resolve("textures").resolve("item");
            String texture = item.texture();
            if (texture == null || texture.isBlank()) {
                texture = Files.isRegularFile(textures.resolve(id.getPath() + ".png"))
                    ? id.getNamespace() + ":item/" + id.getPath() : "minecraft:item/diamond";
            }
            JsonObject model = object("parent", "minecraft:item/generated");
            model.add("textures", object("layer0", texture));
            writeJsonIfMissing(namespace.resolve("models").resolve("item").resolve(id.getPath() + ".json"), model);
            addTranslation(translations, "item." + id.getNamespace() + "." + id.getPath(), item.name());
        }

        for (CustomDefinitions.CustomArmorDefinition armor : armors) {
            String id = sanitizeId(armor.id());
            Path namespace = root.resolve("assets").resolve(MOD_ID);
            String texture = armor.texture();
            if (texture == null || texture.isBlank()) {
                texture = Files.isRegularFile(namespace.resolve("textures").resolve("item").resolve(id + ".png"))
                    ? MOD_ID + ":item/" + id : "minecraft:item/diamond_helmet";
            } else if (!texture.contains(":")) {
                texture = MOD_ID + ":item/" + texture;
            }
            JsonObject model = object("parent", "minecraft:item/generated");
            model.add("textures", object("layer0", texture));
            writeJsonIfMissing(namespace.resolve("models").resolve("item").resolve(id + ".json"), model);
            addTranslation(translations, "item." + MOD_ID + "." + id, armor.name());
        }

        for (CustomDefinitions.CustomBlockDefinition block : blocks) {
            String id = sanitizeId(block.id());
            Path namespace = root.resolve("assets").resolve(MOD_ID);
            Path blockTextures = namespace.resolve("textures").resolve("block");
            writeBlockModels(namespace, blockTextures, id, block);
            addTranslation(translations, "block." + MOD_ID + "." + id, block.name());
            addTranslation(translations, "item." + MOD_ID + "." + id, block.name());
            writeBlockLoot(root, id, block);
        }

        for (CustomDefinitions.CustomEffectDefinition effect : effects) {
            addTranslation(translations, "effect." + MOD_ID + "." + sanitizeId(effect.id()), effect.name());
        }
        for (CustomDefinitions.CustomMobDefinition mob : mobs) {
            String id = sanitizeId(mob.id);
            String name = mob.name == null || mob.name.isBlank() ? id : mob.name;
            addTranslation(translations, "entity." + MOD_ID + "." + id, name);
            if (mob.spawnEgg) {
                JsonObject eggModel = object("parent", "minecraft:item/template_spawn_egg");
                writeJsonIfMissing(root.resolve("assets").resolve(MOD_ID).resolve("models").resolve("item")
                    .resolve(id + "_spawn_egg.json"), eggModel);
                addTranslation(translations, "item." + MOD_ID + "." + id + "_spawn_egg", name + " Spawn Egg");
            }
        }
        if (translations != null) writeJson(translationsPath, translations);

        if (Files.isRegularFile(root.resolve("recipes.json"))) {
            CraftingRecipeDefinitions.generate(root);
        }
    }

    private static void writeBlockModels(Path namespace, Path textures, String id,
                                         CustomDefinitions.CustomBlockDefinition block) throws IOException {
        Path blockModels = namespace.resolve("models").resolve("block");
        Path itemModels = namespace.resolve("models").resolve("item");
        Path states = namespace.resolve("blockstates");
        String modelId = MOD_ID + ":block/" + id;
        JsonObject state = new JsonObject();
        JsonObject variants = new JsonObject();

        if (block.isCrop()) {
            int stages = block.cropStages();
            int width = block.cropWidth();
            int height = block.cropHeight();
            int depth = block.cropDepth();
            if (stages < 1 || stages > 8 || width < 1 || width > 4 || height < 1 || height > 4
                || depth < 1 || depth > 4 || width * height * depth > 64) {
                throw new IllegalArgumentException("Invalid stage count or size for NeoForge custom crop '" + id + "'.");
            }
            int partCount = width * height * depth;
            for (int age = 0; age < 8; age++) {
                int stage = Math.min(age, stages - 1);
                String stageTexture = textureOrFallback(textures.resolve(id + "_stage" + stage + ".png"),
                    MOD_ID + ":block/" + id + "_stage" + stage, "minecraft:block/wheat_stage_" + stage);
                JsonObject baseModel = object("parent", "minecraft:block/cross");
                baseModel.add("textures", object("cross", stageTexture, "particle", stageTexture));
                writeJsonIfMissing(blockModels.resolve(id + "_stage" + stage + ".json"), baseModel);
                for (int part = 0; part < partCount; part++) {
                    String partModel = modelId + "_stage" + stage + "_part" + part;
                    String partTexture = textureOrFallback(textures.resolve(id + "_stage" + stage + "_part" + part + ".png"),
                        MOD_ID + ":block/" + id + "_stage" + stage + "_part" + part, stageTexture);
                    JsonObject cross = object("parent", "minecraft:block/cross");
                    cross.add("textures", object("cross", partTexture, "particle", partTexture));
                    writeJsonIfMissing(blockModels.resolve(id + "_stage" + stage + "_part" + part + ".json"), cross);
                    variants.add("age=" + age + ",part=" + part, object("model", partModel));
                }
            }
            JsonObject itemModel = object("parent", modelId + "_stage0_part0");
            writeJsonIfMissing(itemModels.resolve(id + ".json"), itemModel);
        } else if (block.directional()) {
            String textureBase = MOD_ID + ":block/" + id;
            JsonObject cube = object("parent", "minecraft:block/cube");
            JsonObject faces = new JsonObject();
            faces.addProperty("particle", textureOrFallback(textures.resolve(id + "_side.png"),
                textureBase + "_side", "minecraft:block/stone"));
            faces.addProperty("down", textureOrFallback(textures.resolve(id + "_top.png"),
                textureBase + "_top", "minecraft:block/stone"));
            faces.addProperty("up", textureOrFallback(textures.resolve(id + "_top.png"),
                textureBase + "_top", "minecraft:block/stone"));
            faces.addProperty("north", textureOrFallback(textures.resolve(id + "_front.png"),
                textureBase + "_front", "minecraft:block/stone"));
            faces.addProperty("south", textureOrFallback(textures.resolve(id + "_back.png"),
                textureBase + "_back", "minecraft:block/stone"));
            faces.addProperty("east", textureOrFallback(textures.resolve(id + "_side.png"),
                textureBase + "_side", "minecraft:block/stone"));
            faces.addProperty("west", textureOrFallback(textures.resolve(id + "_side.png"),
                textureBase + "_side", "minecraft:block/stone"));
            cube.add("textures", faces);
            writeJsonIfMissing(blockModels.resolve(id + ".json"), cube);
            variants.add("facing=north", object("model", modelId));
            variants.add("facing=east", object("model", modelId, "y", 90));
            variants.add("facing=south", object("model", modelId, "y", 180));
            variants.add("facing=west", object("model", modelId, "y", 270));
            writeJsonIfMissing(itemModels.resolve(id + ".json"), object("parent", modelId));
        } else {
            String texture = textureOrFallback(textures.resolve(id + ".png"), modelId, "minecraft:block/diamond_block");
            JsonObject cube = object("parent", "minecraft:block/cube_all");
            cube.add("textures", object("all", texture));
            writeJsonIfMissing(blockModels.resolve(id + ".json"), cube);
            variants.add("", object("model", modelId));
            writeJsonIfMissing(itemModels.resolve(id + ".json"), object("parent", modelId));
        }

        state.add("variants", variants);
        Path statePath = states.resolve(id + ".json");
        if (block.isCrop()) {
            writeCropBlockState(statePath, state, modelId, block.cropStages());
        } else {
            writeJsonIfMissing(statePath, state);
        }
    }

    private static void writeCropBlockState(Path path, JsonObject generatedState, String modelId, int stages)
        throws IOException {
        if (!Files.isRegularFile(path)) {
            writeJson(path, generatedState);
            return;
        }
        try {
            JsonObject existing = JsonParser.parseString(Files.readString(path, StandardCharsets.UTF_8)).getAsJsonObject();
            JsonObject variants = existing.getAsJsonObject("variants");
            if (variants == null || variants.size() != 8) return;
            for (int age = 0; age < 8; age++) {
                JsonElement model = variants.get("age=" + age);
                String expectedModel = modelId + "_stage" + Math.min(age, stages - 1);
                if (model == null || !model.isJsonObject() || !model.getAsJsonObject().has("model")
                    || !expectedModel.equals(model.getAsJsonObject().get("model").getAsString())) {
                    return;
                }
            }
            writeJson(path, generatedState);
        } catch (RuntimeException exception) {
            LOGGER.warn("[RadLink] Could not update generated NeoForge crop blockstate {}; leaving it untouched.", path,
                exception);
        }
    }

    private static void writeBlockLoot(Path root, String id,
                                       CustomDefinitions.CustomBlockDefinition block) throws IOException {
        Path loot = root.resolve("data").resolve(MOD_ID).resolve("loot_tables").resolve("blocks").resolve(id + ".json");
        JsonObject table = new JsonObject();
        table.addProperty("type", "minecraft:block");
        JsonArray pools = new JsonArray();
        if (block.isCrop()) {
            String harvest = parseItemId(block.harvestItem(), MOD_ID).toString();
            JsonObject matureDrop = lootPool(harvest);
            JsonObject condition = new JsonObject();
            condition.addProperty("condition", "minecraft:block_state_property");
            condition.addProperty("block", MOD_ID + ":" + id);
            condition.add("properties", object("age", Integer.toString(Math.max(0, Math.min(7, block.cropStages() - 1)))));
            JsonArray matureConditions = array(condition);
            matureConditions.add(cropRootCondition(id));
            matureDrop.add("conditions", matureConditions);
            pools.add(matureDrop);
            JsonObject seedDrop = lootPool(MOD_ID + ":" + id);
            seedDrop.add("conditions", array(cropRootCondition(id)));
            pools.add(seedDrop);
        } else {
            pools.add(lootPool(MOD_ID + ":" + id));
        }
        table.add("pools", pools);
        writeJsonIfMissing(loot, table);
    }

    private static JsonObject cropRootCondition(String id) {
        JsonObject condition = new JsonObject();
        condition.addProperty("condition", "minecraft:block_state_property");
        condition.addProperty("block", MOD_ID + ":" + id);
        condition.add("properties", object("part", "0"));
        return condition;
    }

    private static JsonObject lootPool(String itemId) {
        JsonObject pool = new JsonObject();
        pool.addProperty("rolls", 1);
        JsonObject entry = new JsonObject();
        entry.addProperty("type", "minecraft:item");
        entry.addProperty("name", itemId);
        pool.add("entries", array(entry));
        return pool;
    }

    private static void addPack(AddPackFindersEvent event, Path root) {
        String directory = event.getPackType() == PackType.CLIENT_RESOURCES ? "assets" : "data";
        if (!Files.isDirectory(root.resolve(directory).resolve(MOD_ID))) return;
        event.addRepositorySource(packConsumer -> {
            Pack.ResourcesSupplier supplier = new Pack.ResourcesSupplier() {
                @Override public PackResources openPrimary(String packId) {
                    return new PathPackResources(packId, root, false);
                }
                @Override public PackResources openFull(String packId, Pack.Info info) {
                    return new PathPackResources(packId, root, false);
                }
            };
            Component title = Component.literal("RadLink World Content");
            Pack.Info info = new Pack.Info(title, 18, 18, PackCompatibility.COMPATIBLE,
                FeatureFlagSet.of(), List.of(), false);
            Pack pack = Pack.create("radlink_neoforge_world_pack", title,
                event.getPackType() == PackType.CLIENT_RESOURCES, supplier, info,
                Pack.Position.TOP, false, PackSource.DEFAULT);
            if (pack == null) {
                LOGGER.error("[RadLink] NeoForge rejected the world content pack for {}.", event.getPackType());
            } else {
                packConsumer.accept(pack);
            }
        });
    }

    private static ResourceLocation itemId(String value) {
        return parseItemId(value, MOD_ID);
    }

    private static ResourceLocation parseItemId(String value, String defaultNamespace) {
        String normalized = value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
        ResourceLocation id = ResourceLocation.tryParse(normalized.contains(":")
            ? normalized : defaultNamespace + ":" + normalized);
        if (id == null) throw new IllegalArgumentException("Invalid custom item id: " + value);
        return id;
    }

    private static String sanitizeId(String value) {
        String normalized = value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
        if (!normalized.matches("[a-z0-9_]+")) {
            throw new IllegalArgumentException("Invalid custom content id: " + value);
        }
        return normalized;
    }

    private static JsonObject object(String key, String value) {
        JsonObject object = new JsonObject();
        object.addProperty(key, value);
        return object;
    }

    private static JsonObject object(String key, String value, String secondKey, String secondValue) {
        JsonObject object = object(key, value);
        object.addProperty(secondKey, secondValue);
        return object;
    }

    private static JsonObject object(String modelKey, String model, String propertyKey, int propertyValue) {
        JsonObject object = object(modelKey, model);
        object.addProperty(propertyKey, propertyValue);
        return object;
    }

    private static JsonArray array(JsonObject object) {
        JsonArray array = new JsonArray();
        array.add(object);
        return array;
    }

    private static String textureOrFallback(Path texturePath, String textureId, String fallback) {
        return Files.isRegularFile(texturePath) ? textureId : fallback;
    }

    private static JsonObject loadTranslations(Path path) throws IOException {
        if (!Files.isRegularFile(path)) return new JsonObject();
        try {
            return JsonParser.parseString(Files.readString(path, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (RuntimeException exception) {
            LOGGER.warn("[RadLink] Could not merge NeoForge generated translations into {}; leaving it untouched.", path,
                exception);
            return null;
        }
    }

    private static void addTranslation(JsonObject translations, String key, String value) {
        if (translations != null && value != null && !value.isBlank() && !translations.has(key)) {
            translations.addProperty(key, value);
        }
    }

    private static void writeJsonIfMissing(Path path, JsonObject content) throws IOException {
        if (Files.exists(path)) return;
        writeJson(path, content);
    }

    private static void writeJson(Path path, JsonObject content) throws IOException {
        Files.createDirectories(path.getParent());
        Files.writeString(path, GSON.toJson(content) + System.lineSeparator(), StandardCharsets.UTF_8);
    }

    private static void writeIfMissing(Path path, String content) throws IOException {
        if (Files.exists(path)) return;
        Files.createDirectories(path.getParent());
        Files.writeString(path, content, StandardCharsets.UTF_8);
    }
}