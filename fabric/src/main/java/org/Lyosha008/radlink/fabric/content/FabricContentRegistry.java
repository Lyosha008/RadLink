package org.Lyosha008.radlink.fabric.content;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.Registry;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ArmorMaterials;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import org.Lyosha008.radlink.CustomDefinitions;
import org.Lyosha008.radlink.CustomMobEffect;
import org.Lyosha008.radlink.RadlinkCommon;
import org.Lyosha008.radlink.ScriptEngine;
import org.Lyosha008.radlink.fabric.config.FabricContentConfig;
import org.Lyosha008.radlink.fabric.content.block.FabricCustomBlock;
import org.Lyosha008.radlink.fabric.content.block.FabricCustomBlockItem;
import org.Lyosha008.radlink.fabric.content.block.FabricCustomCropBlock;
import org.Lyosha008.radlink.fabric.content.block.FabricCustomCropBlockItem;
import org.Lyosha008.radlink.fabric.content.block.FabricCustomDirectionalBlock;
import org.Lyosha008.radlink.fabric.content.block.FabricEnergyBlockEntity;
import org.Lyosha008.radlink.fabric.content.item.FabricCustomItem;
import org.Lyosha008.radlink.fabric.content.item.FabricArmorMaterial;
import org.Lyosha008.radlink.fabric.content.item.FabricCustomArmorItem;
import org.Lyosha008.radlink.fabric.content.item.FabricCustomHorseArmorItem;
import org.Lyosha008.radlink.fabric.content.item.FabricCustomToolItem;
import org.Lyosha008.radlink.fabric.content.item.FabricProjectileItem;
import org.Lyosha008.radlink.fabric.content.mob.FabricCustomMobRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class FabricContentRegistry {
    private static final Logger LOGGER = LoggerFactory.getLogger("RadLink/Fabric");
    private static final List<Item> CREATIVE_ITEMS = new ArrayList<>();
    private static boolean registered;

    private FabricContentRegistry() {}

    public static void register() {
        if (registered) {
            return;
        }
        registered = true;

        Path contentDirectory = FabricContentConfig.getContentDirectory();
        if (contentDirectory != null) {
            registerItems(contentDirectory);
            registerArmors(contentDirectory);
            registerEffects(contentDirectory);
            FabricCustomMobRegistry.register(contentDirectory, CREATIVE_ITEMS);
            registerBlocks(contentDirectory);
        }
        registerCreativeTab();
        LOGGER.info("Fabric registration complete: {} custom items/blocks.", CREATIVE_ITEMS.size());
    }

    private static void registerItems(Path contentDirectory) {
        for (CustomDefinitions.CustomItemDefinition definition : CustomDefinitions.loadItems(contentDirectory)) {
            ResourceLocation id = parseId(definition.id());
            if (id == null || BuiltInRegistries.ITEM.containsKey(id)) {
                LOGGER.error("Skipping invalid or already registered custom item ID '{}'", definition.id());
                continue;
            }

            CustomDefinitions.EnergyDefinition energy = definition.energy();
            if (energy != null) {
                try {
                    energy.validate(id.toString());
                    energy.capacityInRf();
                    energy.maxReceiveInRf();
                    energy.maxExtractInRf();
                } catch (IllegalArgumentException | ArithmeticException exception) {
                    LOGGER.error("Ignoring invalid energy configuration for {}: {}", id, exception.getMessage());
                    energy = null;
                }
            }
            int maxStackSize = energy != null ? 1
                : Math.max(1, Math.min(99, definition.maxStackSizeOrDefault()));
            Item.Properties properties = new Item.Properties().stacksTo(maxStackSize);
            String itemType = definition.itemType() == null ? "" : definition.itemType().trim();
            Integer eatDurationTicks = null;
            if ("food".equalsIgnoreCase(definition.itemType())) {
                if ((definition.slot() == null || definition.slot().isBlank())
                    && definition.eatDuration() != null) {
                    try {
                        eatDurationTicks = parseEatDuration(definition.eatDuration());
                    } catch (IllegalArgumentException exception) {
                        LOGGER.error("Skipping food item {}: {}", id, exception.getMessage());
                        continue;
                    }
                }
                properties.food(new FoodProperties.Builder()
                    .nutrition(definition.nutrition() > 0 ? definition.nutrition() : 4)
                    .saturationMod(definition.saturation() == null ? 0.3F : definition.saturation())
                    .build());
            } else if (!itemType.isBlank() && !isTool(itemType)
                && !"projectile".equalsIgnoreCase(itemType)) {
                LOGGER.warn("Unknown item_type '{}' on {}; registering it as a regular item.", itemType, id);
            }

            String displayName = displayName(definition.name(), id);
            Item item = Registry.register(BuiltInRegistries.ITEM, id,
                createItem(definition, id, properties, displayName, energy, eatDurationTicks));
            CREATIVE_ITEMS.add(item);
        }
    }

    static Integer parseEatDuration(com.google.gson.JsonElement duration) {
        if (duration == null || duration.isJsonNull()) return null;
        int ticks = ScriptEngine.parseTimeWithUnit(duration);
        if (ticks <= 0) {
            throw new IllegalArgumentException("eat_duration must be a positive time value.");
        }
        return ticks;
    }

    private static void registerArmors(Path contentDirectory) {
        for (CustomDefinitions.CustomArmorDefinition definition : CustomDefinitions.loadArmors(contentDirectory)) {
            ResourceLocation id = parseId(definition.id());
            if (id == null || BuiltInRegistries.ITEM.containsKey(id)) {
                LOGGER.error("Skipping invalid or already registered custom armor ID '{}'", definition.id());
                continue;
            }
            Item item = createArmorItem(id, definition.name(), definition.maxStackSize(), definition.slot(),
                definition.material(), definition.texture(), definition.durability(), definition.defense(),
                definition.protection(), definition.horseTexture(), definition.lore(), null);
            if (item == null) {
                LOGGER.error("Skipping custom armor '{}': unsupported slot '{}'.", id, definition.slot());
                continue;
            }
            Registry.register(BuiltInRegistries.ITEM, id, item);
            CREATIVE_ITEMS.add(item);
        }
    }

    private static void registerEffects(Path contentDirectory) {
        for (CustomDefinitions.CustomEffectDefinition definition : CustomDefinitions.loadEffects(contentDirectory)) {
            ResourceLocation id = parseId(definition.id());
            if (id == null || BuiltInRegistries.MOB_EFFECT.containsKey(id)) {
                LOGGER.error("Skipping invalid or already registered custom effect ID '{}'", definition.id());
                continue;
            }
            int color = parseColor(definition.color());
            MobEffectCategory category = definition.isBad()
                ? MobEffectCategory.HARMFUL : MobEffectCategory.BENEFICIAL;
            Registry.register(BuiltInRegistries.MOB_EFFECT, id, new CustomMobEffect(category, color));
        }
    }

    private static int parseColor(String rawColor) {
        if (rawColor == null || rawColor.isBlank()) return 0x808080;
        try {
            String value = rawColor.trim().replace("#", "").replace("0x", "");
            return Integer.parseInt(value, 16);
        } catch (NumberFormatException exception) {
            LOGGER.warn("Invalid custom effect color '{}'; using gray.", rawColor);
            return 0x808080;
        }
    }

    private static void registerBlocks(Path contentDirectory) {
        List<Block> energyBlocks = new ArrayList<>();
        for (CustomDefinitions.CustomBlockDefinition definition : CustomDefinitions.loadBlocks(contentDirectory)) {
            ResourceLocation id = parseId(definition.id());
            if (id == null || BuiltInRegistries.BLOCK.containsKey(id) || BuiltInRegistries.ITEM.containsKey(id)) {
                LOGGER.error("Skipping invalid or already registered custom block ID '{}'", definition.id());
                continue;
            }

            BlockBehaviour.Properties properties = BlockBehaviour.Properties.of()
                .strength(definition.hardness(), definition.resistance())
                .lightLevel(state -> definition.lightEmissionEnabled() ? definition.emittedLightLevel() : 0);
            if (!definition.hasCollision()) {
                properties.noCollission();
            }
            CustomDefinitions.EnergyDefinition energy = definition.energy();
            if (energy != null) {
                try {
                    energy.validate(id.toString());
                    energy.capacityInRf();
                    energy.maxReceiveInRf();
                    energy.maxExtractInRf();
                } catch (IllegalArgumentException | ArithmeticException exception) {
                    LOGGER.error("Ignoring invalid energy configuration for {}: {}", id, exception.getMessage());
                    energy = null;
                }
            }
            FabricCustomCropBlock crop = definition.isCrop() ? createCrop(definition, id, properties) : null;
            if (definition.isCrop() && crop == null) {
                continue;
            }
            Block block = Registry.register(BuiltInRegistries.BLOCK, id, crop != null ? crop
                : definition.directional() ? new FabricCustomDirectionalBlock(properties, energy)
                : new FabricCustomBlock(properties, energy));
            if (energy != null) {
                energyBlocks.add(block);
            }
            int maxStackSize = energy != null && energy.preserveEnergyOnBreak()
                ? 1 : Math.max(1, Math.min(99, definition.maxStackSize() > 0 ? definition.maxStackSize() : 64));
            Item.Properties itemProperties = new Item.Properties().stacksTo(maxStackSize);
            Item blockItem = Registry.register(BuiltInRegistries.ITEM, id, crop != null
                ? new FabricCustomCropBlockItem(crop, itemProperties, displayName(definition.name(), id),
                    definition.description(), energy)
                : new FabricCustomBlockItem(block, itemProperties, displayName(definition.name(), id),
                    definition.description(), energy));
            CREATIVE_ITEMS.add(blockItem);
        }
        FabricEnergyBlockEntity.register(energyBlocks);
    }

    private static FabricCustomCropBlock createCrop(CustomDefinitions.CustomBlockDefinition definition,
                                                     ResourceLocation id, BlockBehaviour.Properties properties) {
        int width = definition.cropWidth();
        int height = definition.cropHeight();
        int depth = definition.cropDepth();
        if (definition.cropStages() < 1 || definition.cropStages() > 8
            || width < 1 || width > 4 || height < 1 || height > 4 || depth < 1 || depth > 4
            || width * height * depth > 64 || definition.directional() || definition.energy() != null) {
            LOGGER.error("Skipping crop {}: invalid stages/size or unsupported directional/energy configuration.", id);
            return null;
        }

        ResourceLocation harvestId = parseId(definition.harvestItem(), RadlinkCommon.MOD_ID);
        ResourceLocation plantOnId = parseId(definition.cropPlantOn(), "minecraft");
        if (harvestId == null || !BuiltInRegistries.ITEM.containsKey(harvestId)
            || plantOnId == null || !BuiltInRegistries.BLOCK.containsKey(plantOnId)) {
            LOGGER.error("Skipping crop {}: harvestItem or plantOn does not resolve to a registered item/block.", id);
            return null;
        }

        return new FabricCustomCropBlock(id, harvestId, plantOnId, definition.cropStages(),
            definition.cropBonemealEnabled(), definition.cropAllowsMobTrampling(), width, height, depth, properties);
    }

    private static Item createItem(CustomDefinitions.CustomItemDefinition definition, ResourceLocation id,
                                   Item.Properties properties, String displayName,
                                   CustomDefinitions.EnergyDefinition energy, Integer eatDurationTicks) {
        if (definition.slot() != null && !definition.slot().isBlank()) {
            Item armor = createArmorItem(id, displayName, definition.maxStackSize(), definition.slot(),
                definition.material(), definition.texture(), definition.durability(), definition.defense(),
                definition.protection(), definition.horseTexture(), definition.lore(), energy);
            if (armor != null) return armor;
            LOGGER.error("Unsupported armor slot '{}' on {}; registering it as a regular item.", definition.slot(), id);
        }
        String itemType = definition.itemType() == null ? "" : definition.itemType().trim();
        if (isTool(itemType)) {
            return FabricCustomToolItem.create(id.toString(), displayName, itemType, definition.toolTier(),
                definition.hoeBlock(), definition.hoeReplacement(), properties, energy, definition.lore());
        }
        if ("projectile".equalsIgnoreCase(itemType)) {
            return new FabricProjectileItem(properties, displayName, energy, definition.lore());
        }
        return new FabricCustomItem(properties, displayName, energy, definition.lore(), eatDurationTicks);
    }

    private static Item createArmorItem(ResourceLocation id, String name, int maxStackSize, String slot,
                                        String materialName, String texture, int durability, Integer defense,
                                        int protection, String horseTexture, com.google.gson.JsonArray lore,
                                        CustomDefinitions.EnergyDefinition energy) {
        String normalizedSlot = slot == null ? "" : slot.trim().toLowerCase(Locale.ROOT);
        int stackSize = energy != null ? 1
            : Math.max(1, Math.min(99, maxStackSize > 0 ? maxStackSize : 1));
        Item.Properties properties = new Item.Properties().stacksTo(stackSize);
        if (isHorseArmorSlot(normalizedSlot)) {
            return new FabricCustomHorseArmorItem(protection,
                FabricCustomHorseArmorItem.resolveTexture(id, horseTexture),
                properties, displayName(name, id), lore, energy);
        }

        ArmorItem.Type type = parseArmorType(normalizedSlot);
        if (type == null) return null;
        ArmorMaterial base = parseArmorMaterial(materialName);
        ArmorMaterial material = new FabricArmorMaterial(base, durability, defense, texture);
        return new FabricCustomArmorItem(material, type, properties, displayName(name, id), lore, energy);
    }

    private static boolean isHorseArmorSlot(String slot) {
        return "horse".equals(slot) || "horse_armor".equals(slot) || "horsearmor".equals(slot);
    }

    private static ArmorItem.Type parseArmorType(String slot) {
        return switch (slot) {
            case "head", "helmet" -> ArmorItem.Type.HELMET;
            case "chest", "chestplate" -> ArmorItem.Type.CHESTPLATE;
            case "legs", "leg", "leggings" -> ArmorItem.Type.LEGGINGS;
            case "feet", "foot", "boots" -> ArmorItem.Type.BOOTS;
            default -> null;
        };
    }

    private static ArmorMaterial parseArmorMaterial(String material) {
        if (material == null) return ArmorMaterials.LEATHER;
        return switch (material.trim().toLowerCase(Locale.ROOT)) {
            case "leather" -> ArmorMaterials.LEATHER;
            case "iron" -> ArmorMaterials.IRON;
            case "chain", "chainmail" -> ArmorMaterials.CHAIN;
            case "gold", "golden" -> ArmorMaterials.GOLD;
            case "diamond" -> ArmorMaterials.DIAMOND;
            case "netherite" -> ArmorMaterials.NETHERITE;
            default -> {
                try {
                    yield ArmorMaterials.valueOf(material.trim().toUpperCase(Locale.ROOT));
                } catch (IllegalArgumentException exception) {
                    LOGGER.warn("Unknown armor material '{}'; using leather.", material);
                    yield ArmorMaterials.LEATHER;
                }
            }
        };
    }

    private static void registerCreativeTab() {
        if (!FabricContentConfig.isCreativeTabEnabled()) {
            LOGGER.info("RadLink creative tab is disabled in the Fabric configuration.");
            return;
        }

        ResourceLocation id = new ResourceLocation(RadlinkCommon.MOD_ID, "radlink_tab");
        if (BuiltInRegistries.CREATIVE_MODE_TAB.containsKey(id)) {
            return;
        }
        CreativeModeTab tab = CreativeModeTab.builder(CreativeModeTab.Row.TOP, 0)
            .title(Component.literal("RadLink"))
            .icon(() -> new ItemStack(CREATIVE_ITEMS.isEmpty() ? Items.DIAMOND : CREATIVE_ITEMS.get(0)))
            .displayItems((parameters, output) -> CREATIVE_ITEMS.forEach(output::accept))
            .build();
        Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, id, tab);
    }

    private static ResourceLocation parseId(String rawId) {
        return parseId(rawId, RadlinkCommon.MOD_ID);
    }

    private static ResourceLocation parseId(String rawId, String defaultNamespace) {
        if (rawId == null || rawId.isBlank()) {
            return null;
        }
        String normalized = rawId.trim().toLowerCase(Locale.ROOT).replace(' ', '_');
        if (!normalized.contains(":")) {
            normalized = defaultNamespace + ":" + normalized;
        }
        return ResourceLocation.tryParse(normalized);
    }

    private static String displayName(String name, ResourceLocation id) {
        return name == null || name.isBlank() ? id.getPath() : name;
    }

    private static boolean isTool(String itemType) {
        if (itemType == null || itemType.isBlank()) {
            return false;
        }
        return switch (itemType.trim().toLowerCase(Locale.ROOT)) {
            case "hoe", "hoeitem", "pickaxe", "pickaxeitem", "shovel", "shovelitem", "axe", "axeitem",
                "sword", "sworditem" -> true;
            default -> false;
        };
    }

}