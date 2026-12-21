package org.Lyosha008.radlink;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

@Mod.EventBusSubscriber(modid = Radlink.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class CustomMobRegistry {
    public static final DeferredRegister<EntityType<?>> ENTITY_TYPES =
        DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, Radlink.MOD_ID);

    private static final Map<String, CustomDefinitions.CustomMobDefinition> DEFINITIONS = new LinkedHashMap<>();
    private static final Map<String, RegistryObject<EntityType<CustomMob>>> ENTITY_ENTRIES = new LinkedHashMap<>();
    private static final Map<String, CustomDefinitions.MobModelDefinition> MODELS = new LinkedHashMap<>();
    private static final Map<String, CustomDefinitions.MobAnimationsDefinition> ANIMATIONS = new LinkedHashMap<>();
    private static Path contentDirectory;

    private CustomMobRegistry() {
    }

    public static void registerDefinitions(Path worldRoot,
                                           Iterable<CustomDefinitions.CustomMobDefinition> definitions) {
        contentDirectory = worldRoot;
        CustomMobPlatform.install(CustomMobRegistry::getDefinition, DynamicText::resolveForClient);
        for (CustomDefinitions.CustomMobDefinition definition : definitions) {
            String id = validateDefinition(definition);
            if (DEFINITIONS.putIfAbsent(id, definition) != null) {
                throw new IllegalArgumentException("Duplicate custom mob id: " + id);
            }
            definition.id = id;
            if (worldRoot != null) {
                CustomDefinitions.LoadedMobAssets assets = CustomDefinitions.loadMobAssets(worldRoot, definition);
                MODELS.put(id, assets.model());
                ANIMATIONS.put(id, assets.animations());
            }

            MobCategory category = isHostile(definition) ? MobCategory.MONSTER : MobCategory.CREATURE;
            RegistryObject<EntityType<CustomMob>> entityEntry = ENTITY_TYPES.register(id, () ->
                EntityType.Builder.of(CustomMob::new, category)
                    .sized(definition.hitboxWidth, definition.hitboxHeight)
                    .clientTrackingRange(10)
                    .build(Radlink.MOD_ID + ":" + id));
            ENTITY_ENTRIES.put(id, entityEntry);
            if (definition.spawnEgg) {
                Radlink.ITEMS.register(id + "_spawn_egg", () ->
                    new CustomSpawnEggItem(entityEntry::get, definition.name,
                        definition.spawnEggBackgroundColor, definition.spawnEggHighlightColor));
            }
        }
    }

    public static CustomDefinitions.CustomMobDefinition getDefinition(EntityType<?> entityType) {
        ResourceLocation id = ForgeRegistries.ENTITY_TYPES.getKey(entityType);
        return id == null || !Radlink.MOD_ID.equals(id.getNamespace()) ? null : DEFINITIONS.get(id.getPath());
    }

    public static Map<String, CustomDefinitions.CustomMobDefinition> getDefinitions() {
        return Map.copyOf(DEFINITIONS);
    }

    public static Map<String, RegistryObject<EntityType<CustomMob>>> getEntityEntries() {
        return Map.copyOf(ENTITY_ENTRIES);
    }

    public static CustomDefinitions.MobModelDefinition getModel(String id) {
        return MODELS.get(id);
    }

    public static CustomDefinitions.MobAnimationsDefinition getAnimations(String id) {
        return ANIMATIONS.getOrDefault(id, new CustomDefinitions.MobAnimationsDefinition());
    }

    public static Path getContentDirectory() {
        return contentDirectory;
    }

    @SubscribeEvent
    public static void registerAttributes(EntityAttributeCreationEvent event) {
        ENTITY_ENTRIES.forEach((id, entityEntry) ->
            event.put(entityEntry.get(), CustomMob.createAttributes(DEFINITIONS.get(id)).build()));
    }

    private static String validateDefinition(CustomDefinitions.CustomMobDefinition definition) {
        if (definition == null || definition.id == null) {
            throw new IllegalArgumentException("Custom mob is missing its id.");
        }

        String id = definition.id.trim().toLowerCase(java.util.Locale.ROOT);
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
        definition.modelFormat = definition.modelFormat.toLowerCase(java.util.Locale.ROOT);
        return id;
    }

    private static boolean isHostile(CustomDefinitions.CustomMobDefinition definition) {
        return "hostile".equalsIgnoreCase(definition.behavior);
    }
}
