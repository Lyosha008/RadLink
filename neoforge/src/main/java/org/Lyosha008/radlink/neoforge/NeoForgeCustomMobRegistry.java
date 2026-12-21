package org.Lyosha008.radlink.neoforge;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SpawnEggItem;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.Lyosha008.radlink.CustomDefinitions;
import org.Lyosha008.radlink.CustomMob;
import org.Lyosha008.radlink.CustomMobPlatform;
import org.Lyosha008.radlink.RadlinkCommon;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

final class NeoForgeCustomMobRegistry {
    private static final Logger LOGGER = LogManager.getLogger();
    private static final String MOD_ID = RadlinkCommon.MOD_ID;
    private static final DeferredRegister<EntityType<?>> ENTITY_TYPES =
        DeferredRegister.create(Registries.ENTITY_TYPE, MOD_ID);
    private static final Map<String, CustomDefinitions.CustomMobDefinition> DEFINITIONS = new LinkedHashMap<>();
    private static final Map<String, Supplier<EntityType<CustomMob>>> ENTITY_ENTRIES = new LinkedHashMap<>();
    private static final Map<String, CustomDefinitions.MobModelDefinition> MODELS = new LinkedHashMap<>();
    private static final Map<String, CustomDefinitions.MobAnimationsDefinition> ANIMATIONS = new LinkedHashMap<>();
    private static Path contentDirectory;

    private NeoForgeCustomMobRegistry() {
    }

    static void register(Path root, IEventBus modEventBus) {
        contentDirectory = root;
        List<CustomDefinitions.CustomMobDefinition> definitions = CustomDefinitions.loadMobs(root);
        for (CustomDefinitions.CustomMobDefinition definition : definitions) {
            String id = validateDefinition(definition);
            if (DEFINITIONS.putIfAbsent(id, definition) != null) {
                throw new IllegalArgumentException("Duplicate custom mob id: " + id);
            }
            definition.id = id;
            CustomDefinitions.LoadedMobAssets assets = CustomDefinitions.loadMobAssets(root, definition);
            MODELS.put(id, assets.model());
            ANIMATIONS.put(id, assets.animations());

            MobCategory category = "hostile".equalsIgnoreCase(definition.behavior)
                ? MobCategory.MONSTER : MobCategory.CREATURE;
            Supplier<EntityType<CustomMob>> entityEntry = ENTITY_TYPES.register(id, () ->
                EntityType.Builder.of(CustomMob::new, category)
                    .sized(definition.hitboxWidth, definition.hitboxHeight)
                    .clientTrackingRange(10)
                    .build(MOD_ID + ":" + id));
            ENTITY_ENTRIES.put(id, entityEntry);
            if (definition.spawnEgg) {
                Supplier<Item> egg = NeoForgeCustomContentRegistry.itemRegister(MOD_ID).register(id + "_spawn_egg", () ->
                    new SpawnEggItem(entityEntry.get(), parseColor(definition.spawnEggBackgroundColor, id,
                        "spawn_egg_background_color"), parseColor(definition.spawnEggHighlightColor, id,
                        "spawn_egg_highlight_color"), new Item.Properties()));
                NeoForgeCustomContentRegistry.addCreativeItem(egg);
            }
        }
        CustomMobPlatform.install(NeoForgeCustomMobRegistry::getDefinition, UnaryOperator.identity());
        ENTITY_TYPES.register(modEventBus);
        modEventBus.addListener(NeoForgeCustomMobRegistry::registerAttributes);
        NeoForge.EVENT_BUS.addListener(NeoForgeMobDropHandler::onMobDeath);
        LOGGER.info("[RadLink] NeoForge queued {} custom mobs from {}.", definitions.size(), root.toAbsolutePath());
    }

    static Map<String, CustomDefinitions.CustomMobDefinition> getDefinitions() {
        return Map.copyOf(DEFINITIONS);
    }

    static Map<String, Supplier<EntityType<CustomMob>>> getEntityEntries() {
        return Map.copyOf(ENTITY_ENTRIES);
    }

    static CustomDefinitions.MobModelDefinition getModel(String id) {
        return MODELS.get(id);
    }

    static CustomDefinitions.MobAnimationsDefinition getAnimations(String id) {
        return ANIMATIONS.getOrDefault(id, new CustomDefinitions.MobAnimationsDefinition());
    }

    static Path getContentDirectory() {
        return contentDirectory;
    }

    static CustomDefinitions.CustomMobDefinition getDefinition(EntityType<?> entityType) {
        ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(entityType);
        return id == null || !MOD_ID.equals(id.getNamespace()) ? null : DEFINITIONS.get(id.getPath());
    }

    private static void registerAttributes(EntityAttributeCreationEvent event) {
        ENTITY_ENTRIES.forEach((id, entityType) -> {
            event.put(entityType.get(), CustomMob.createAttributes(DEFINITIONS.get(id)).build());
        });
    }

    private static String validateDefinition(CustomDefinitions.CustomMobDefinition definition) {
        if (definition == null || definition.id == null || definition.id.isBlank()) {
            throw new IllegalArgumentException("Custom mob is missing its id.");
        }
        String id = definition.id.trim().toLowerCase(Locale.ROOT);
        if (!id.matches("[a-z0-9_]+")) {
            throw new IllegalArgumentException("Invalid custom mob id '" + definition.id + "'. Use a-z, 0-9, and _.");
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
            || definition.headRotationPivotOffset == null || definition.headRotationPivotOffset.length != 3
            || !Float.isFinite(definition.headRotationPivotOffset[0])
            || !Float.isFinite(definition.headRotationPivotOffset[1])
            || !Float.isFinite(definition.headRotationPivotOffset[2])
            || (definition.arthropod && definition.undead)
            || !Float.isFinite(definition.detectionRange) || definition.detectionRange < 0.0F
            || definition.triggerCooldownTicks < 1) {
            throw new IllegalArgumentException("Custom mob '" + id + "' has an invalid attribute or size.");
        }
        if (!"passive".equalsIgnoreCase(definition.behavior)
            && !"neutral".equalsIgnoreCase(definition.behavior)
            && !"hostile".equalsIgnoreCase(definition.behavior)) {
            throw new IllegalArgumentException("Invalid behavior for custom mob '" + id
                + "'. Use passive, neutral, or hostile.");
        }
        if (definition.modelFormat == null
            || (!"json".equalsIgnoreCase(definition.modelFormat)
            && !"jem".equalsIgnoreCase(definition.modelFormat)
            && !"bbmodel".equalsIgnoreCase(definition.modelFormat))) {
            throw new IllegalArgumentException("Invalid model_format for custom mob '" + id
                + "'. Use json, jem, or bbmodel.");
        }
        definition.modelFormat = definition.modelFormat.toLowerCase(Locale.ROOT);
        if (definition.spawnEgg) {
            parseColor(definition.spawnEggBackgroundColor, id, "spawn_egg_background_color");
            parseColor(definition.spawnEggHighlightColor, id, "spawn_egg_highlight_color");
        }
        return id;
    }

    private static int parseColor(String color, String mobId, String fieldName) {
        if (color == null || color.isBlank()) {
            throw new IllegalArgumentException("Missing " + fieldName + " for custom mob '" + mobId
                + "'. Use a six-digit RGB color such as #D29B54.");
        }
        String value = color.trim();
        if (value.startsWith("#")) {
            value = value.substring(1);
        } else if (value.startsWith("0x") || value.startsWith("0X")) {
            value = value.substring(2);
        }
        if (!value.matches("[0-9a-fA-F]{6}")) {
            throw new IllegalArgumentException("Invalid " + fieldName + " value '" + color
                + "' for custom mob '" + mobId + "'. Use a six-digit RGB color such as #D29B54.");
        }
        return Integer.parseInt(value, 16);
    }
}
