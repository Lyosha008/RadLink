package org.Lyosha008.radlink.fabric.content.mob;

import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.Item;
import org.Lyosha008.radlink.CustomDefinitions;
import org.Lyosha008.radlink.RadlinkCommon;
import org.Lyosha008.radlink.fabric.content.item.FabricCustomSpawnEggItem;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class FabricCustomMobRegistry {
    private static final Logger LOGGER = LoggerFactory.getLogger("RadLink/Fabric");
    private static final Map<String, CustomDefinitions.CustomMobDefinition> DEFINITIONS = new LinkedHashMap<>();
    private static final Map<String, EntityType<FabricCustomMob>> ENTITY_TYPES = new LinkedHashMap<>();
    private static final Map<String, MobAssets> ASSETS = new LinkedHashMap<>();

    private FabricCustomMobRegistry() {}

    public static void register(Path contentDirectory, List<Item> creativeItems) {
        for (CustomDefinitions.CustomMobDefinition definition : CustomDefinitions.loadMobs(contentDirectory)) {
            String id;
            CustomDefinitions.LoadedMobAssets loadedAssets;
            try {
                id = validateDefinition(definition);
                if (DEFINITIONS.containsKey(id)) {
                    throw new IllegalArgumentException("Duplicate custom mob id: " + id);
                }
                definition.id = id;
                loadedAssets = CustomDefinitions.loadMobAssets(contentDirectory, definition);
            } catch (RuntimeException exception) {
                LOGGER.error("Skipping invalid Fabric custom mob '{}': {}", definition == null ? "null" : definition.id,
                    exception.getMessage(), exception);
                continue;
            }

            ResourceLocation entityId = new ResourceLocation(RadlinkCommon.MOD_ID, id);
            if (BuiltInRegistries.ENTITY_TYPE.containsKey(entityId)) {
                LOGGER.error("Skipping custom mob '{}': entity ID is already registered.", entityId);
                continue;
            }

            MobCategory category = "hostile".equalsIgnoreCase(definition.behavior)
                ? MobCategory.MONSTER : MobCategory.CREATURE;
            EntityType<FabricCustomMob> entityType = EntityType.Builder.<FabricCustomMob>of(
                    FabricCustomMob::new, category)
                .sized(definition.hitboxWidth, definition.hitboxHeight)
                .clientTrackingRange(10)
                .build(entityId.toString());
            Registry.register(BuiltInRegistries.ENTITY_TYPE, entityId, entityType);
            FabricDefaultAttributeRegistry.register(entityType, FabricCustomMob.createAttributes(definition));
            DEFINITIONS.put(id, definition);
            ENTITY_TYPES.put(id, entityType);
            ASSETS.put(id, new MobAssets(loadedAssets.model(), loadedAssets.animations()));

            if (definition.spawnEgg) {
                ResourceLocation eggId = new ResourceLocation(RadlinkCommon.MOD_ID, id + "_spawn_egg");
                if (BuiltInRegistries.ITEM.containsKey(eggId)) {
                    LOGGER.error("Skipping spawn egg '{}': item ID is already registered.", eggId);
                    continue;
                }
                try {
                    Item spawnEgg = Registry.register(BuiltInRegistries.ITEM, eggId,
                        new FabricCustomSpawnEggItem(entityType, displayName(definition),
                            definition.spawnEggBackgroundColor, definition.spawnEggHighlightColor));
                    creativeItems.add(spawnEgg);
                } catch (IllegalArgumentException exception) {
                    LOGGER.error("Could not register spawn egg for '{}': {}", entityId, exception.getMessage());
                }
            }
        }
        LOGGER.info("Registered {} Fabric custom mobs.", ENTITY_TYPES.size());
    }

    public static Map<String, CustomDefinitions.CustomMobDefinition> definitions() {
        return Map.copyOf(DEFINITIONS);
    }

    public static Map<String, EntityType<FabricCustomMob>> entityTypes() {
        return Map.copyOf(ENTITY_TYPES);
    }

    public static CustomDefinitions.CustomMobDefinition definition(EntityType<?> entityType) {
        ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(entityType);
        return id == null || !RadlinkCommon.MOD_ID.equals(id.getNamespace()) ? null : DEFINITIONS.get(id.getPath());
    }

    public static MobAssets assets(String id) {
        return ASSETS.get(id);
    }

    static String validateDefinition(CustomDefinitions.CustomMobDefinition definition) {
        if (definition == null || definition.id == null || definition.id.isBlank()) {
            throw new IllegalArgumentException("Custom mob is missing its id.");
        }
        String id = definition.id.trim().toLowerCase(Locale.ROOT);
        if (!id.matches("[a-z0-9_]+")) {
            throw new IllegalArgumentException("Mob id must contain only a-z, 0-9, and underscores.");
        }
        if (!Double.isFinite(definition.maxHealth) || definition.maxHealth <= 0.0D
            || !Double.isFinite(definition.movementSpeed) || definition.movementSpeed < 0.0D
            || !Double.isFinite(definition.attackDamage) || definition.attackDamage < 0.0D
            || !Double.isFinite(definition.armor) || definition.armor < 0.0D
            || !Double.isFinite(definition.followRange) || definition.followRange < 0.0D
            || !Float.isFinite(definition.hitboxWidth) || definition.hitboxWidth <= 0.0F
            || !Float.isFinite(definition.hitboxHeight) || definition.hitboxHeight <= 0.0F
            || !Float.isFinite(definition.modelScale) || definition.modelScale <= 0.0F
            || !Float.isFinite(definition.shadowSize) || definition.shadowSize < 0.0F
            || !Float.isFinite(definition.detectionRange) || definition.detectionRange < 0.0F
            || definition.triggerCooldownTicks < 1) {
            throw new IllegalArgumentException("Mob has invalid attributes, dimensions, or trigger settings.");
        }
        if (!"passive".equalsIgnoreCase(definition.behavior)
            && !"neutral".equalsIgnoreCase(definition.behavior)
            && !"hostile".equalsIgnoreCase(definition.behavior)) {
            throw new IllegalArgumentException("behavior must be passive, neutral, or hostile.");
        }
        if (definition.modelFormat == null
            || (!"json".equalsIgnoreCase(definition.modelFormat)
            && !"jem".equalsIgnoreCase(definition.modelFormat)
            && !"bbmodel".equalsIgnoreCase(definition.modelFormat))) {
            throw new IllegalArgumentException("model_format must be json, jem, or bbmodel.");
        }
        definition.modelFormat = definition.modelFormat.toLowerCase(Locale.ROOT);
        return id;
    }

    private static String displayName(CustomDefinitions.CustomMobDefinition definition) {
        return definition.name == null || definition.name.isBlank() ? definition.id : definition.name;
    }

    public record MobAssets(CustomDefinitions.MobModelDefinition model,
                            CustomDefinitions.MobAnimationsDefinition animations) {}
}