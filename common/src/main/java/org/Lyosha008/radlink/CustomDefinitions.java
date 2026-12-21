package org.Lyosha008.radlink;

import com.google.gson.Gson;
import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonDeserializer;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.annotations.JsonAdapter;
import com.google.gson.annotations.SerializedName;
import com.google.gson.reflect.TypeToken;
import net.minecraft.core.Direction;

import java.io.IOException;
import java.io.Reader;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class CustomDefinitions {
    private static final Gson GSON = new Gson();
    private static final Type ITEM_TYPE = new TypeToken<List<CustomItemDefinition>>() {
    }.getType();
    private static final Type BLOCK_TYPE = new TypeToken<List<CustomBlockDefinition>>() {
    }.getType();
    private static final Type ARMOR_TYPE = new TypeToken<List<CustomArmorDefinition>>() {
    }.getType();
    private static final Type MOB_TYPE = new TypeToken<List<CustomMobDefinition>>() {
    }.getType();
    private static final Type SCRIPT_TYPE = new TypeToken<List<CustomScriptDefinition>>() {
    }.getType();

    private CustomDefinitions() {
    }

    public record CustomScriptDefinition(
        String id,
        String trigger,
        @SerializedName("if") JsonObject ifCondition,
        @SerializedName("then") JsonElement thenActions
    ) {
        public int getSuperLevel() {
            if (ifCondition == null) return 0;
            if (!ifCondition.has("super")) return 0;
            JsonElement superElem = ifCondition.get("super");
            if (superElem.isJsonPrimitive()) {
                com.google.gson.JsonPrimitive prim = superElem.getAsJsonPrimitive();
                if (prim.isBoolean() && prim.getAsBoolean()) {
                    return 1;
                }
                if (prim.isNumber()) {
                    try {
                        int level = prim.getAsInt();
                        if (level >= 1 && level <= 3) {
                            return level;
                        }
                    } catch (NumberFormatException e) {}
                }
                if (prim.isString()) {
                    String val = prim.getAsString().trim();
                    if ("True".equalsIgnoreCase(val)) {
                        return 2;
                    }
                    if ("Ultimate".equalsIgnoreCase(val)) {
                        return 3;
                    }
                    try {
                        int level = Integer.parseInt(val);
                        if (level >= 1 && level <= 3) {
                            return level;
                        }
                    } catch (NumberFormatException e) {}
                }
            }
            return 0;
        }

        public boolean isSuper() {return getSuperLevel() > 0;}
    }

    public static List<CustomScriptDefinition> loadScripts(Path worldRoot) {
        return readList(resolveWorldFile(worldRoot, "global.json"), SCRIPT_TYPE);
    }

    public static List<CustomScriptDefinition> loadCustomScripts(Path worldRoot) {
        if (worldRoot == null) {
            return new ArrayList<>();
        }
        Path customDir = worldRoot.resolve("custom");
        if (Files.notExists(customDir) || !Files.isDirectory(customDir)) {
            return new ArrayList<>();
        }
        List<CustomScriptDefinition> allScripts = new ArrayList<>();
        try (java.util.stream.Stream<Path> paths = Files.list(customDir)) {
            List<Path> jsonFiles = paths
                .filter(p -> p.toString().endsWith(".json"))
                .filter(Files::isRegularFile)
                .sorted()
                .collect(java.util.stream.Collectors.toList());
            for (Path jsonFile : jsonFiles) {
                try {
                    List<CustomScriptDefinition> scripts = readList(jsonFile, SCRIPT_TYPE);
                    allScripts.addAll(scripts);
                } catch (Exception e) {
                    org.apache.logging.log4j.LogManager.getLogger()
                        .warn("RadLink: Failed to load custom script file: " + jsonFile.getFileName());
                }
            }
        } catch (IOException e) {
            org.apache.logging.log4j.LogManager.getLogger()
                .warn("RadLink: Failed to list custom scripts directory: " + customDir, e);
        }
        return allScripts;
    }

    public static List<CustomItemDefinition> loadItems(Path worldRoot) {
        return readList(resolveWorldFile(worldRoot, "items.json"), ITEM_TYPE);
    }

    public static List<CustomBlockDefinition> loadBlocks(Path worldRoot) {
        return readList(resolveWorldFile(worldRoot, "blocks.json"), BLOCK_TYPE);
    }

    public static List<CustomArmorDefinition> loadArmors(Path worldRoot) {
        return readList(resolveWorldFile(worldRoot, "armor_item.json"), ARMOR_TYPE);
    }

    public static List<CustomMobDefinition> loadMobs(Path worldRoot) {
        return readList(resolveWorldFile(worldRoot, "mobs.json"), MOB_TYPE);
    }

    public static MobModelDefinition loadMobModel(Path worldRoot, CustomMobDefinition definition) {
        String id = definition.id;
        if ("jem".equalsIgnoreCase(definition.modelFormat)) {
            return BlockbenchModelImporter.loadJem(resolveEntityModel(worldRoot, id, "jem"));
        }
        if ("bbmodel".equalsIgnoreCase(definition.modelFormat)) {
            return BlockbenchModelImporter.loadBbmodel(resolveEntityModel(worldRoot, id, "bbmodel")).model();
        }
        Path modelFile = worldRoot.resolve("assets").resolve(RadlinkCommon.MOD_ID)
            .resolve("models").resolve("entity").resolve(id + ".json");
        if (Files.notExists(modelFile)) {
            throw new IllegalStateException("Missing model file for custom mob '" + id + "': " + modelFile);
        }
        try (Reader reader = Files.newBufferedReader(modelFile, StandardCharsets.UTF_8)) {
            MobModelDefinition model = GSON.fromJson(reader, MobModelDefinition.class);
            if (model == null || model.bones == null || model.bones.isEmpty()) {
                throw new IllegalStateException("Custom mob model has no bones: " + modelFile);
            }
            return model;
        } catch (IOException e) {
            throw new IllegalStateException("Failed to load custom mob model from " + modelFile, e);
        }
    }

    public static LoadedMobAssets loadMobAssets(Path worldRoot, CustomMobDefinition definition) {
        if ("bbmodel".equalsIgnoreCase(definition.modelFormat)) {
            BlockbenchModelImporter.ImportedModel imported = BlockbenchModelImporter
                .loadBbmodel(resolveEntityModel(worldRoot, definition.id, "bbmodel"),
                    definition.headRotationPivotOffset);
            return new LoadedMobAssets(imported.model(), mapBbAnimations(imported.animations(), definition));
        }
        return new LoadedMobAssets(loadMobModel(worldRoot, definition),
            loadMobAnimations(worldRoot, definition));
    }

    public static MobAnimationsDefinition loadMobAnimations(Path worldRoot, CustomMobDefinition definition) {
        String id = definition.id;
        if ("bbmodel".equalsIgnoreCase(definition.modelFormat)) {
            MobAnimationsDefinition imported = BlockbenchModelImporter
                .loadBbmodel(resolveEntityModel(worldRoot, id, "bbmodel")).animations();
            return mapBbAnimations(imported, definition);
        }
        Path animationsFile = worldRoot.resolve("assets").resolve(RadlinkCommon.MOD_ID)
            .resolve("animations").resolve("entity").resolve(id + ".json");
        if (Files.notExists(animationsFile)) {
            return new MobAnimationsDefinition();
        }

        try (Reader reader = Files.newBufferedReader(animationsFile, StandardCharsets.UTF_8)) {
            MobAnimationsDefinition animations = GSON.fromJson(reader, MobAnimationsDefinition.class);
            return animations == null ? new MobAnimationsDefinition() : animations;
        } catch (IOException e) {
            throw new IllegalStateException("Failed to load custom mob animations from " + animationsFile, e);
        }
    }

    private static MobAnimationsDefinition mapBbAnimations(MobAnimationsDefinition imported,
                                                           CustomMobDefinition definition) {
        MobAnimationsDefinition mapped = new MobAnimationsDefinition();
        MobAnimationDefinition idle = findAnimation(imported, definition.idleAnimation);
        MobAnimationDefinition walk = findAnimation(imported, definition.walkAnimation);
        MobAnimationDefinition attack = findAnimation(imported, definition.attackAnimation);
        if (idle != null) {
            mapped.animations.put("idle", idle);
        }
        if (walk != null) {
            mapped.animations.put("walk", walk);
        }
        if (attack != null) {
            mapped.animations.put("attack", attack);
        }
        return mapped;
    }

    private static MobAnimationDefinition findAnimation(MobAnimationsDefinition animations, String name) {
        if (name == null || name.isBlank()) {
            return null;
        }
        String normalized = name.toLowerCase(java.util.Locale.ROOT);
        MobAnimationDefinition animation = animations.animations.get(normalized);
        if (animation == null && normalized.startsWith("animation.")) {
            animation = animations.animations.get(normalized.substring("animation.".length()));
        }
        return animation;
    }

    public record LoadedMobAssets(MobModelDefinition model, MobAnimationsDefinition animations) {
    }

    private static Path resolveEntityModel(Path worldRoot, String id, String extension) {
        Path modelFile = worldRoot.resolve("assets").resolve(RadlinkCommon.MOD_ID)
            .resolve("models").resolve("entity").resolve(id + "." + extension);
        if (Files.notExists(modelFile)) {
            throw new IllegalStateException("Missing " + extension + " model file for custom mob '" + id + "': " + modelFile);
        }
        return modelFile;
    }

    public static List<CustomEffectDefinition> loadEffects(Path worldRoot) {
        Type type = new TypeToken<List<CustomEffectDefinition>>() {
        }.getType();
        return readList(resolveWorldFile(worldRoot, "effects.json"), type);
    }

    private static Path resolveWorldFile(Path worldRoot, String fileName) {
        if (worldRoot == null) {
            return null;
        }
        Path rootFile = worldRoot.resolve(fileName);
        if (Files.exists(rootFile)) {
            return rootFile;
        }

        Path resourcePackFile = worldRoot.resolve("assets").resolve(RadlinkCommon.MOD_ID).resolve(fileName);
        return Files.exists(resourcePackFile) ? resourcePackFile : rootFile;
    }

    private static <T> List<T> readList(Path file, Type type) {
        if (file == null || Files.notExists(file)) {
            return new ArrayList<>();
        }

        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            List<T> values = GSON.fromJson(reader, type);
            return values == null ? new ArrayList<>() : values;
        } catch (IOException e) {
            throw new IllegalStateException("Failed to load custom definitions from " + file, e);
        }
    }

    public record CustomItemDefinition(
        String id,
        String name,
        int maxStackSize,
        String trigger,
        @SerializedName("if") JsonObject ifCondition,
        @SerializedName("then") JsonElement thenActions,
        String texture,
        String slot,
        String material,
        int durability,
        Integer defense,
        int protection,
        String horseTexture,
        JsonArray lore,
        @SerializedName("item_type") String itemType,
        int nutrition,
        Float saturation,
        @SerializedName("eat_duration") JsonElement eatDuration,
        @SerializedName("tool_tier") String toolTier,
        @SerializedName("tool_speed") Float toolSpeed,
        @SerializedName("tool_attack_damage") Float toolAttackDamage,
        @SerializedName("hoe_block") String hoeBlock,
        @SerializedName("hoe_replacement") String hoeReplacement,
        EnergyDefinition energy) {
        public int maxStackSizeOrDefault() {
            return maxStackSize > 0 ? maxStackSize : 64;
        }
    }

    public record CustomBlockDefinition(
        String id,
        String name,
        JsonElement description,
        int maxStackSize,
        float hardness,
        float resistance,
        boolean directional,
        String type,
        String harvestItem,
        Integer stages,
        Boolean bonemeal,
        CropSize size,
        Boolean mobsCanTrample,
        String plantOn,
        Boolean collision,
        Boolean emitsLight,
        Integer lightLevel,
        EnergyDefinition energy) {

        public boolean isCrop() {
            return "crop".equalsIgnoreCase(type);
        }

        public int cropStages() {
            return stages == null ? 8 : stages;
        }

        public boolean cropBonemealEnabled() {
            return bonemeal == null || bonemeal;
        }

        public int cropWidth() {
            return size == null || size.x() == null ? 1 : size.x();
        }

        public int cropHeight() {
            return size == null || size.y() == null ? 1 : size.y();
        }

        public int cropDepth() {
            return size == null || size.z() == null ? 1 : size.z();
        }

        public boolean cropAllowsMobTrampling() {
            return mobsCanTrample == null || mobsCanTrample;
        }

        public String cropPlantOn() {
            return plantOn == null || plantOn.isBlank() ? "minecraft:farmland" : plantOn;
        }

        public boolean hasCollision() {
            return collision == null ? !isCrop() : collision;
        }

        public boolean lightEmissionEnabled() {
            return emitsLight != null && emitsLight;
        }

        public int emittedLightLevel() {
            return lightLevel == null ? 15 : lightLevel;
        }
    }

    public record CropSize(Integer x, Integer y, Integer z) {
    }

    public record EnergyDefinition(
        String type,
        int capacity,
        Integer maxReceive,
        Integer maxExtract,
        Integer initialEnergy,
        Boolean keepOnBreak,
        @JsonAdapter(EnergySidesAdapter.class) List<String> inputSide,
        @JsonAdapter(EnergySidesAdapter.class) List<String> outputSide) {
        public EnergyDefinition(String type, int capacity, Integer maxReceive, Integer maxExtract, Integer initialEnergy,
                                Boolean keepOnBreak, String inputSide, String outputSide) {
            this(type, capacity, maxReceive, maxExtract, initialEnergy, keepOnBreak,
                sideList(inputSide), sideList(outputSide));
        }

        public EnergyDefinition(String type, int capacity, Integer maxReceive, Integer maxExtract, Integer initialEnergy,
                                Boolean keepOnBreak, String outputSide) {
            this(type, capacity, maxReceive, maxExtract, initialEnergy, keepOnBreak, (List<String>) null,
                sideList(outputSide));
        }

        public EnergyDefinition(String type, int capacity, Integer maxReceive, Integer maxExtract, Integer initialEnergy,
                                Boolean keepOnBreak) {
            this(type, capacity, maxReceive, maxExtract, initialEnergy, keepOnBreak, (List<String>) null, null);
        }

        public EnergyDefinition(String type, int capacity, Integer maxReceive, Integer maxExtract, Integer initialEnergy) {
            this(type, capacity, maxReceive, maxExtract, initialEnergy, null, (List<String>) null, null);
        }

        public EnergyDefinition(int capacity, Integer maxReceive, Integer maxExtract, Integer initialEnergy) {
            this(null, capacity, maxReceive, maxExtract, initialEnergy, null, (List<String>) null, null);
        }

        private static List<String> sideList(String side) {
            return side == null ? null : List.of(side);
        }

        public EnergyType energyType() {
            return EnergyType.parse(type);
        }

        public int maxReceiveValue() {
            return maxReceive == null ? capacity : maxReceive;
        }

        public int maxExtractValue() {
            return maxExtract == null ? capacity : maxExtract;
        }

        public int initialEnergyValue() {
            return initialEnergy == null ? 0 : initialEnergy;
        }

        public boolean preserveEnergyOnBreak() {
            return Boolean.TRUE.equals(keepOnBreak);
        }

        public boolean hasInputSideRestriction() {
            return hasSideRestriction(inputSide);
        }

        public boolean hasOutputSideRestriction() {
            return hasSideRestriction(outputSide);
        }

        public boolean hasSideRestrictions() {
            return hasInputSideRestriction() || hasOutputSideRestriction();
        }

        public boolean inputSideRequiresFacing() {
            return sideRequiresFacing(inputSide);
        }

        public boolean outputSideRequiresFacing() {
            return sideRequiresFacing(outputSide);
        }

        public boolean sideRestrictionRequiresFacing() {
            return inputSideRequiresFacing() || outputSideRequiresFacing();
        }

        private boolean sideRequiresFacing(List<String> sides) {
            return sides != null && sides.stream().anyMatch(side -> switch (normalizeSide(side)) {
                case "front", "back", "left", "right" -> true;
                default -> false;
            });
        }

        public boolean allowsReceptionFrom(Direction queriedSide, Direction facing) {
            return allowsTransferFrom(inputSide, queriedSide, facing);
        }

        public boolean allowsExtractionFrom(Direction queriedSide, Direction facing) {
            return allowsTransferFrom(outputSide, queriedSide, facing);
        }

        private boolean allowsTransferFrom(List<String> configuredSides, Direction queriedSide, Direction facing) {
            if (!hasSideRestriction(configuredSides)) {
                return true;
            }
            if (queriedSide == null) {
                return false;
            }

            return configuredSides.stream().anyMatch(side -> queriedSide == resolveSide(side, facing));
        }

        private boolean hasSideRestriction(List<String> sides) {
            return sides != null && (sides.isEmpty() || sides.stream().anyMatch(side -> side != null && !side.isBlank()));
        }

        private Direction resolveSide(String side, Direction facing) {
            return switch (normalizeSide(side)) {
                case "front" -> facing;
                case "back" -> facing == null ? null : facing.getOpposite();
                case "left" -> facing == null ? null : facing.getCounterClockWise();
                case "right" -> facing == null ? null : facing.getClockWise();
                case "up" -> Direction.UP;
                case "down" -> Direction.DOWN;
                default -> null;
            };
        }

        private String normalizeSide(String side) {
            return side == null ? "" : side.trim().toLowerCase(java.util.Locale.ROOT);
        }

        public int capacityInRf() {
            return energyType().toRfUnits(capacity);
        }

        public int maxReceiveInRf() {
            return energyType().toRfUnits(maxReceiveValue());
        }

        public int maxExtractInRf() {
            return energyType().toRfUnits(maxExtractValue());
        }

        public int initialEnergyInRf() {
            return energyType().toRfUnits(initialEnergyValue());
        }

        public void validate(String owner) {
            EnergyType energyType = energyType();
            if (capacity <= 0) {
                throw new IllegalArgumentException("Energy capacity for '" + owner + "' must be positive.");
            }
            if (maxReceiveValue() < 0 || maxExtractValue() < 0) {
                throw new IllegalArgumentException("Energy transfer limits for '" + owner + "' cannot be negative.");
            }
            if (initialEnergyValue() < 0 || initialEnergyValue() > capacity) {
                throw new IllegalArgumentException("Initial energy for '" + owner + "' must be between 0 and capacity.");
            }
            validateSides(inputSide, "inputSide", owner);
            validateSides(outputSide, "outputSide", owner);
            int maxTypeAmount = Integer.MAX_VALUE / energyType.rfPerUnit();
            if (capacity > maxTypeAmount || maxReceiveValue() > maxTypeAmount || maxExtractValue() > maxTypeAmount) {
                throw new IllegalArgumentException("Energy values for '" + owner + "' exceed the supported limit.");
            }
        }

        private void validateSides(List<String> sides, String field, String owner) {
            if (sides == null) {
                return;
            }
            for (String side : sides) {
                if (side != null && !side.isBlank()
                    && !List.of("front", "back", "left", "right", "up", "down")
                        .contains(side.trim().toLowerCase(java.util.Locale.ROOT))) {
                    throw new IllegalArgumentException("Energy " + field + " for '" + owner
                        + "' values must be front, back, left, right, up, or down.");
                }
            }
        }
    }

    public static final class EnergySidesAdapter implements JsonDeserializer<List<String>> {
        @Override
        public List<String> deserialize(JsonElement json, Type typeOfT, JsonDeserializationContext context)
            throws JsonParseException {
            if (json == null || json.isJsonNull()) {
                return null;
            }
            if (json.isJsonPrimitive() && json.getAsJsonPrimitive().isString()) {
                return List.of(json.getAsString());
            }
            if (json.isJsonArray()) {
                List<String> sides = new ArrayList<>();
                JsonArray array = json.getAsJsonArray();
                for (JsonElement element : array) {
                    if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) {
                        throw new JsonParseException("Energy sides must be strings.");
                    }
                    sides.add(element.getAsString());
                }
                return sides;
            }
            throw new JsonParseException("Energy side must be a string or an array of strings.");
        }
    }

    public record CustomArmorDefinition(
        String id,
        String name,
        int maxStackSize,
        String slot,
        String material,
        String texture,
        int durability,
        Integer defense,
        int protection,
        String horseTexture,
        JsonArray lore) {
    }

    public record CustomEffectDefinition(
        String id,
        String name,
        String color,
        boolean isBad
    ) {
    }

    public static final class CustomMobDefinition {
        public String id;
        public String name;
        @SerializedName("max_health")
        public double maxHealth = 20.0;
        @SerializedName("movement_speed")
        public double movementSpeed = 0.25;
        @SerializedName("attack_damage")
        public double attackDamage = 2.0;
        public double armor;
        @SerializedName("follow_range")
        public double followRange = 16.0;
        @SerializedName("hitbox_width")
        public float hitboxWidth = 0.6F;
        @SerializedName("hitbox_height")
        public float hitboxHeight = 1.8F;
        @SerializedName("can_be_hurt")
        public boolean canBeHurt = true;
        @SerializedName("can_be_hurt_by_players")
        public boolean canBeHurtByPlayers = true;
        @SerializedName("can_be_knocked_back")
        public boolean canBeKnockedBack = true;
        @SerializedName("can_be_pushed")
        public boolean canBePushed = true;
        @SerializedName("can_move")
        public boolean canMove = true;
        @SerializedName("can_jump")
        public boolean canJump = true;
        @SerializedName("has_gravity")
        public boolean hasGravity = true;
        @SerializedName("despawn")
        public boolean despawn = true;
        @SerializedName("can_be_fished")
        public boolean canBeFished = true;
        @SerializedName("can_be_pushed_by_explosions")
        public boolean canBePushedByExplosions = true;
        @SerializedName("afraid_of_water")
        public boolean afraidOfWater;
        public boolean arthropod;
        public boolean undead;
        @SerializedName("zombified_piglin_anger")
        public boolean zombifiedPiglinAnger;
        public String behavior = "passive";
        @SerializedName("look_at_player")
        public boolean lookAtPlayer = true;
        @SerializedName("random_look_around")
        public boolean randomLookAround = true;
        @SerializedName("model_scale")
        public float modelScale = 1.0F;
        @SerializedName("shadow_size")
        public float shadowSize = 0.5F;
        @SerializedName("head_rotation_pivot_offset")
        public float[] headRotationPivotOffset = {0.0F, 0.0F, 0.0F};
        @SerializedName("spawn_egg")
        public boolean spawnEgg;
        @SerializedName("spawn_egg_background_color")
        public String spawnEggBackgroundColor = "#D29B54";
        @SerializedName("spawn_egg_highlight_color")
        public String spawnEggHighlightColor = "#F5E9CE";
        public String texture;
        @SerializedName("model_format")
        public String modelFormat = "json";
        @SerializedName("idle_animation")
        public String idleAnimation = "idle";
        @SerializedName("walk_animation")
        public String walkAnimation = "walk";
        @SerializedName("attack_animation")
        public String attackAnimation = "attack";
        @SerializedName("ambient_sound")
        public String ambientSound;
        @SerializedName("hurt_sound")
        public String hurtSound;
        @SerializedName("death_sound")
        public String deathSound;
        @SerializedName("step_sound")
        public String stepSound;
        @SerializedName("attack_sound")
        public String attackSound;
        @SerializedName("detection_range")
        public float detectionRange = 16.0F;
        @SerializedName("trigger_cooldown_ticks")
        public int triggerCooldownTicks = 20;
        @SerializedName("intelligence")
        public float intelligence = 0.0F;
        @SerializedName("animation_speed")
        public float animationSpeed = 1.0F;
        @SerializedName("drop_table")
        public JsonArray dropTable;
        public JsonObject trigger;
        @SerializedName("if")
        public JsonObject ifCondition;
        @SerializedName("then")
        public JsonElement thenActions;

        public String texturePath() {
            return texture == null || texture.isBlank() ? "entity/" + id : texture;
        }
    }

    public static final class MobModelDefinition {
        @SerializedName("texture_width")
        public int textureWidth = 64;
        @SerializedName("texture_height")
        public int textureHeight = 64;
        public List<MobBoneDefinition> bones = new ArrayList<>();
    }

    public static final class MobBoneDefinition {
        public String name;
        public float[] pivot = {0.0F, 0.0F, 0.0F};
        public float[] rotation = {0.0F, 0.0F, 0.0F};
        public List<MobCubeDefinition> cubes = new ArrayList<>();
        public List<MobBoneDefinition> children = new ArrayList<>();
    }

    public static final class MobCubeDefinition {
        public float[] origin;
        public float[] size;
        public int[] uv;
        @SerializedName("face_uvs")
        public Map<String, float[]> faceUvs;
        public boolean mirror;
    }

    public static final class MobAnimationsDefinition {
        public Map<String, MobAnimationDefinition> animations = new java.util.LinkedHashMap<>();
    }

    public static final class MobAnimationDefinition {
        public boolean loop = true;
        @SerializedName("length_ticks")
        public float lengthTicks = 20.0F;
        public Map<String, MobBoneAnimationDefinition> bones = new java.util.LinkedHashMap<>();
    }

    public static final class MobBoneAnimationDefinition {
        public List<MobKeyframeDefinition> position = new ArrayList<>();
        public List<MobKeyframeDefinition> rotation = new ArrayList<>();
        public List<MobKeyframeDefinition> scale = new ArrayList<>();
    }

    public static final class MobKeyframeDefinition {
        public float time;
        public float[] value;
        public String interpolation = "linear";
        @SerializedName("bezier_left_time")
        public float[] bezierLeftTime;
        @SerializedName("bezier_left_value")
        public float[] bezierLeftValue;
        @SerializedName("bezier_right_time")
        public float[] bezierRightTime;
        @SerializedName("bezier_right_value")
        public float[] bezierRightValue;
    }
}