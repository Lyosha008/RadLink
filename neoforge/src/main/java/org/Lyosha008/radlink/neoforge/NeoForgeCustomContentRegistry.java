package org.Lyosha008.radlink.neoforge;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Multimap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ArmorMaterials;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.HorseArmorItem;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.PickaxeItem;
import net.minecraft.world.item.ShovelItem;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.HoeItem;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.Snowball;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.Lyosha008.radlink.CustomDefinitions;
import org.Lyosha008.radlink.RadlinkCommon;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class NeoForgeCustomContentRegistry {
    interface EnergyBlock extends EntityBlock {
        CustomDefinitions.EnergyDefinition energyDefinition();
    }

    private static final Logger LOGGER = LogManager.getLogger();
    private static final String MOD_ID = RadlinkCommon.MOD_ID;
    private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(Registries.BLOCK, MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITY_TYPES =
        DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, MOD_ID);
    private static final DeferredRegister<MobEffect> MOB_EFFECTS = DeferredRegister.create(Registries.MOB_EFFECT, MOD_ID);
    private static final DeferredRegister<CreativeModeTab> CREATIVE_TABS =
        DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MOD_ID);
    private static final Map<String, DeferredRegister<Item>> ITEM_REGISTERS = new LinkedHashMap<>();
    private static final List<Supplier<? extends Item>> CREATIVE_ITEMS = new ArrayList<>();
    private static final List<Supplier<Block>> ENERGY_BLOCKS = new ArrayList<>();
    private static volatile Boolean creativeTabEnabled;
    private static volatile Boolean menuCustomizationEnabled;
    private static final Supplier<BlockEntityType<NeoForgeBlockEnergyCapabilities.EnergyBlockEntity>> ENERGY_BLOCK_ENTITY =
        BLOCK_ENTITY_TYPES.register("energy_storage", () -> {
            Block[] validBlocks = ENERGY_BLOCKS.stream().map(Supplier::get).toArray(Block[]::new);
            if (validBlocks.length == 0) validBlocks = new Block[]{Blocks.AIR};
            return BlockEntityType.Builder.of(NeoForgeBlockEnergyCapabilities.EnergyBlockEntity::new, validBlocks)
                .build(null);
        });

    private NeoForgeCustomContentRegistry() {
    }

    static BlockEntityType<NeoForgeBlockEnergyCapabilities.EnergyBlockEntity> energyBlockEntityType() {
        return ENERGY_BLOCK_ENTITY.get();
    }

    static void register(IEventBus modEventBus) {
        NeoForgeContentCache.loadBeforeRegistries();
        Path contentDirectory = resolveContentDirectory();
        NeoForgeWorldPack.prepareAndRegister(modEventBus, contentDirectory);
        NeoForgeItemEnergyCapabilities.register(modEventBus);
        NeoForgeBlockEnergyCapabilities.register();
        registerItems(contentDirectory);
        registerBlocks(contentDirectory);
        registerArmor(contentDirectory);
        registerEffects(contentDirectory);
        NeoForgeCustomMobRegistry.register(contentDirectory, modEventBus);
        NeoForge.EVENT_BUS.addListener(NeoForgeCustomContentRegistry::onFarmlandTrample);

        BLOCKS.register(modEventBus);
        BLOCK_ENTITY_TYPES.register(modEventBus);
        ITEM_REGISTERS.values().forEach(register -> register.register(modEventBus));
        MOB_EFFECTS.register(modEventBus);
        CREATIVE_TABS.register(modEventBus);
        LOGGER.info("[RadLink] NeoForge queued {} custom items, blocks, and effects from {}.",
            CREATIVE_ITEMS.size(), contentDirectory.toAbsolutePath());
    }

    private static void registerItems(Path contentDirectory) {
        for (CustomDefinitions.CustomItemDefinition definition : CustomDefinitions.loadItems(contentDirectory)) {
            ResourceLocation itemId = parseItemId(definition.id());
            if (definition.energy() != null) {
                NeoForgeItemEnergyCapabilities.registerDefinition(itemId, definition.energy());
            }
            Item.Properties properties = new Item.Properties().stacksTo(
                definition.energy() == null ? validStackSize(definition.maxStackSizeOrDefault()) : 1);
            if (definition.slot() != null && !definition.slot().isBlank()) {
                Supplier<Item> armorItem = itemRegister(itemId.getNamespace()).register(itemId.getPath(), () -> {
                    int stackSize = definition.energy() == null
                        ? validStackSize(definition.maxStackSizeOrDefault()) : 1;
                    if (isHorseArmor(definition.slot())) {
                        return new RegisteredHorseArmorItem(itemId.toString(), definition.name(), definition.protection(),
                            stackSize, definition.horseTexture(), definition.lore());
                    }
                    return new RegisteredArmorItem(armorMaterial(definition.material(), definition.durability(),
                        definition.defense()), armorSlot(definition.slot()),
                        new Item.Properties().stacksTo(stackSize), definition.name(), definition.texture(), definition.lore());
                });
                CREATIVE_ITEMS.add(armorItem);
                continue;
            }
            String itemType = definition.itemType() == null ? "" : definition.itemType().trim();
            boolean food = "food".equalsIgnoreCase(itemType);
            boolean projectile = "projectile".equalsIgnoreCase(itemType);
            Integer parsedEatDuration = null;
            if (food) {
                int nutrition = definition.nutrition() > 0 ? definition.nutrition() : 4;
                float saturation = definition.saturation() == null ? 0.3F : Math.max(0.0F, definition.saturation());
                properties.food(new net.minecraft.world.food.FoodProperties.Builder()
                    .nutrition(nutrition).saturationMod(saturation).build());
                if (definition.eatDuration() != null) {
                    int parsedDuration = org.Lyosha008.radlink.ScriptEngine.parseTimeWithUnit(definition.eatDuration());
                    if (parsedDuration > 0) {
                        parsedEatDuration = parsedDuration;
                    }
                }
            }
            Integer eatDuration = parsedEatDuration;
            Supplier<Item> item = itemRegister(itemId.getNamespace()).register(itemId.getPath(),
                () -> createRegisteredItem(itemId, definition, properties, food, projectile, eatDuration));
            CREATIVE_ITEMS.add(item);
        }
    }

    private static void registerBlocks(Path contentDirectory) {
        for (CustomDefinitions.CustomBlockDefinition definition : CustomDefinitions.loadBlocks(contentDirectory)) {
            String blockId = normalizeId(definition.id());
            ResourceLocation id = new ResourceLocation(MOD_ID, blockId);
            if (definition.isCrop()) {
                int width = definition.cropWidth();
                int height = definition.cropHeight();
                int depth = definition.cropDepth();
                if (definition.cropStages() < 1 || definition.cropStages() > 8) {
                    throw new IllegalArgumentException("Crop '" + blockId + "' stages must be between 1 and 8.");
                }
                if (width < 1 || width > 4 || height < 1 || height > 4 || depth < 1 || depth > 4
                    || width * height * depth > 64) {
                    throw new IllegalArgumentException("Crop '" + blockId
                        + "' size dimensions must each be between 1 and 4 blocks.");
                }
            }
            if (definition.energy() != null && definition.isCrop()) {
                throw new IllegalArgumentException("Crop block '" + blockId + "' cannot also be an energy storage block.");
            }
            BlockBehaviour.Properties properties = BlockBehaviour.Properties.of()
                .strength(definition.hardness(), definition.resistance());
            if (!definition.hasCollision()) {
                properties.noCollission();
            }
            if (definition.lightEmissionEnabled()) {
                int lightLevel = Math.max(0, Math.min(15, definition.emittedLightLevel()));
                properties.lightLevel(state -> lightLevel);
            }
            Supplier<Block> block = BLOCKS.register(blockId, () -> {
                if (definition.isCrop()) {
                    if (definition.directional()) {
                        throw new IllegalArgumentException("Crop block '" + blockId + "' cannot be directional.");
                    }
                    return new RegisteredCropBlock(properties, id, definition);
                }
                if (definition.energy() != null) {
                    return definition.directional()
                        ? new RegisteredDirectionalEnergyBlock(properties, definition.energy())
                        : new RegisteredEnergyBlock(properties, definition.energy());
                }
                return definition.directional() ? new RegisteredDirectionalBlock(properties) : new Block(properties);
            });
            if (definition.energy() != null) {
                ENERGY_BLOCKS.add(block);
                NeoForgeItemEnergyCapabilities.registerDefinition(id, definition.energy());
            }
            Item.Properties itemProperties = new Item.Properties()
                .stacksTo(validStackSize(definition.maxStackSize() > 0 ? definition.maxStackSize() : 64));
            Supplier<Item> blockItem = itemRegister(MOD_ID).register(blockId, () -> {
                Block registeredBlock = block.get();
                if (registeredBlock instanceof RegisteredCropBlock crop) {
                    return new RegisteredCropBlockItem(crop, itemProperties, definition.name(), definition.description());
                }
                return new RegisteredBlockItem(registeredBlock, itemProperties, definition.name(), definition.description());
            });
            CREATIVE_ITEMS.add(blockItem);
        }
    }

    private static Item createRegisteredItem(ResourceLocation id, CustomDefinitions.CustomItemDefinition definition,
                                             Item.Properties properties, boolean food, boolean projectile,
                                             Integer eatDuration) {
        String itemType = definition.itemType() == null ? "" : definition.itemType().trim().toLowerCase(java.util.Locale.ROOT);
        if (food || projectile || itemType.isBlank()) {
            return new RegisteredItem(properties, definition.name(), definition.lore(), food, projectile, eatDuration);
        }
        Tier tier = toolTier(definition.toolTier());
        return switch (itemType) {
            case "pickaxe", "pickaxeitem" -> new RegisteredPickaxeItem(tier,
                toolStat(definition.toolAttackDamage(), -2.0F, id, "tool_attack_damage"),
                toolStat(definition.toolSpeed(), -3.0F, id, "tool_speed"), id.toString(), properties,
                definition.name(), definition.lore());
            case "shovel", "shovelitem" -> new RegisteredShovelItem(tier,
                toolStat(definition.toolAttackDamage(), -1.0F, id, "tool_attack_damage"),
                toolStat(definition.toolSpeed(), -3.0F, id, "tool_speed"), id.toString(), properties,
                definition.name(), definition.lore());
            case "axe", "axeitem" -> new RegisteredAxeItem(tier,
                toolStat(definition.toolAttackDamage(), 0.0F, id, "tool_attack_damage"),
                toolStat(definition.toolSpeed(), -3.0F, id, "tool_speed"), id.toString(), properties,
                definition.name(), definition.lore());
            case "sword", "sworditem" -> new RegisteredSwordItem(tier,
                toolStat(definition.toolAttackDamage(), 0.0F, id, "tool_attack_damage"),
                toolStat(definition.toolSpeed(), -2.4F, id, "tool_speed"), id.toString(), properties,
                definition.name(), definition.lore());
            case "hoe", "hoeitem" -> new RegisteredHoeItem(tier,
                toolStat(definition.toolAttackDamage(), -1.0F, id, "tool_attack_damage"),
                toolStat(definition.toolSpeed(), -3.0F, id, "tool_speed"), id.toString(), properties,
                definition.name(), definition.lore(),
                findHoeBlock(definition.hoeBlock(), Blocks.DIRT),
                findHoeBlock(definition.hoeReplacement(), Blocks.FARMLAND));
            default -> throw new IllegalArgumentException("Unsupported item_type '" + definition.itemType()
                + "' for item '" + id + "'. Supported values: food, projectile, hoe, pickaxe, shovel, axe, sword.");
        };
    }

    private static float toolStat(Float configuredValue, float defaultValue, ResourceLocation itemId, String field) {
        if (configuredValue == null) return defaultValue;
        if (!Float.isFinite(configuredValue)) {
            throw new IllegalArgumentException("Custom item '" + itemId + "' has a non-finite " + field + " value.");
        }
        return configuredValue;
    }

    private static Multimap<Attribute, AttributeModifier> withToolAttackDamage(
        Multimap<Attribute, AttributeModifier> defaultModifiers, Tier tier, float attackDamage, String itemId) {
        ImmutableMultimap.Builder<Attribute, AttributeModifier> modifiers = ImmutableMultimap.builder();
        defaultModifiers.forEach((attribute, modifier) -> {
            if (!attribute.equals(Attributes.ATTACK_DAMAGE)) modifiers.put(attribute, modifier);
        });
        UUID modifierId = UUID.nameUUIDFromBytes(("radlink:" + itemId).getBytes(StandardCharsets.UTF_8));
        modifiers.put(Attributes.ATTACK_DAMAGE, new AttributeModifier(modifierId, "Weapon modifier",
            attackDamage + tier.getAttackDamageBonus(), AttributeModifier.Operation.ADDITION));
        return modifiers.build();
    }

    private static Tier toolTier(String value) {
        if (value == null || value.isBlank()) return Tiers.STONE;
        return switch (value.trim().toLowerCase(java.util.Locale.ROOT)) {
            case "wood", "wooden" -> Tiers.WOOD;
            case "stone" -> Tiers.STONE;
            case "iron" -> Tiers.IRON;
            case "gold", "golden" -> Tiers.GOLD;
            case "diamond" -> Tiers.DIAMOND;
            case "netherite" -> Tiers.NETHERITE;
            default -> {
                LOGGER.warn("[RadLink] Unknown tool tier '{}'; using stone.", value);
                yield Tiers.STONE;
            }
        };
    }

    private static Block findHoeBlock(String value, Block fallback) {
        if (value == null || value.isBlank()) return fallback;
        String normalized = value.trim().toLowerCase(java.util.Locale.ROOT);
        ResourceLocation id = ResourceLocation.tryParse(normalized.contains(":") ? normalized : "minecraft:" + normalized);
        if (id == null) {
            LOGGER.warn("[RadLink] Invalid hoe block id '{}'; using {}.", value, BuiltInRegistries.BLOCK.getKey(fallback));
            return fallback;
        }
        Block block = BuiltInRegistries.BLOCK.get(id);
        return block == Blocks.AIR ? fallback : block;
    }

    private static void registerArmor(Path contentDirectory) {
        for (CustomDefinitions.CustomArmorDefinition definition : CustomDefinitions.loadArmors(contentDirectory)) {
            String armorId = normalizeId(definition.id());
            if (isHorseArmor(definition.slot())) {
                Supplier<Item> item = itemRegister(MOD_ID).register(armorId,
                    () -> new RegisteredHorseArmorItem(MOD_ID + ":" + armorId, definition.name(),
                        definition.protection(),
                        validStackSize(definition.maxStackSize() > 0 ? definition.maxStackSize() : 64),
                        definition.horseTexture(), definition.lore()));
                CREATIVE_ITEMS.add(item);
                continue;
            }
            ArmorItem.Type slot = armorSlot(definition.slot());
            ArmorMaterial material = armorMaterial(definition.material(), definition.durability(), definition.defense());
            Supplier<Item> item = itemRegister(MOD_ID).register(armorId,
                () -> new RegisteredArmorItem(material, slot,
                    new Item.Properties().stacksTo(validStackSize(definition.maxStackSize())), definition.name(),
                    definition.texture(), definition.lore()));
            CREATIVE_ITEMS.add(item);
        }
    }

    private static void registerEffects(Path contentDirectory) {
        for (CustomDefinitions.CustomEffectDefinition definition : CustomDefinitions.loadEffects(contentDirectory)) {
            String effectId = normalizeId(definition.id());
            int color = parseColor(definition.color());
            MOB_EFFECTS.register(effectId, () -> new MobEffect(
                definition.isBad() ? MobEffectCategory.HARMFUL : MobEffectCategory.BENEFICIAL, color) {});
        }
        CREATIVE_TABS.register("radlink_tab", () -> CreativeModeTab.builder()
            .title(Component.literal("RadLink"))
            .icon(() -> new ItemStack(CREATIVE_ITEMS.isEmpty() ? Items.DIAMOND : CREATIVE_ITEMS.get(0).get()))
            .displayItems((parameters, output) -> {
                if (isCreativeTabEnabled()) CREATIVE_ITEMS.forEach(item -> output.accept(item.get()));
            })
            .build());
    }

    static DeferredRegister<Item> itemRegister(String namespace) {
        return ITEM_REGISTERS.computeIfAbsent(namespace,
            key -> DeferredRegister.create(Registries.ITEM, key));
    }

    static void addCreativeItem(Supplier<? extends Item> item) {
        CREATIVE_ITEMS.add(item);
    }

    private static void onFarmlandTrample(BlockEvent.FarmlandTrampleEvent event) {
        if (!(event.getEntity() instanceof Mob)) return;
        BlockPos cropPosition = event.getPos().above();
        if (event.getLevel().getBlockState(cropPosition).getBlock() instanceof RegisteredCropBlock crop
            && !crop.mobsCanTrample()) {
            event.setCanceled(true);
        }
    }

    private static ResourceLocation parseItemId(String value) {
        String normalized = value == null ? "" : value.trim().toLowerCase(java.util.Locale.ROOT);
        if (normalized.isEmpty()) {
            throw new IllegalArgumentException("Custom item is missing its id.");
        }
        ResourceLocation id = ResourceLocation.tryParse(normalized.contains(":") ? normalized : MOD_ID + ":" + normalized);
        if (id == null) {
            throw new IllegalArgumentException("Invalid custom item id: " + value);
        }
        return id;
    }

    private static String normalizeId(String value) {
        String normalized = value == null ? "" : value.trim().toLowerCase(java.util.Locale.ROOT);
        if (!normalized.matches("[a-z0-9_]+")) {
            throw new IllegalArgumentException("Invalid custom content id '" + value + "'. Use a-z, 0-9, and _.");
        }
        return normalized;
    }

    private static int validStackSize(int size) {
        if (size < 1 || size > 99) {
            throw new IllegalArgumentException("Custom item stack size must be between 1 and 99, got " + size + ".");
        }
        return size;
    }

    private static int parseColor(String value) {
        if (value == null || value.isBlank()) return 0x808080;
        try {
            return (int) Long.parseLong(value.trim().replace("#", "").replace("0x", ""), 16);
        } catch (NumberFormatException exception) {
            LOGGER.warn("[RadLink] Invalid custom effect color '{}'; using gray.", value);
            return 0x808080;
        }
    }

    private static ArmorItem.Type armorSlot(String value) {
        if (value == null) return ArmorItem.Type.HELMET;
        return switch (value.trim().toLowerCase(java.util.Locale.ROOT)) {
            case "head", "helmet" -> ArmorItem.Type.HELMET;
            case "chest", "chestplate" -> ArmorItem.Type.CHESTPLATE;
            case "legs", "leg", "leggings" -> ArmorItem.Type.LEGGINGS;
            case "feet", "foot", "boots" -> ArmorItem.Type.BOOTS;
            default -> throw new IllegalArgumentException("Unsupported custom armor slot: " + value);
        };
    }

    private static boolean isHorseArmor(String value) {
        if (value == null) return false;
        String normalized = value.trim().toLowerCase(java.util.Locale.ROOT);
        return normalized.equals("horse") || normalized.equals("horse_armor") || normalized.equals("horsearmor");
    }

    private static ArmorMaterial armorMaterial(String name, int durability, Integer defense) {
        ArmorMaterial base = switch (name == null ? "leather" : name.trim().toLowerCase(java.util.Locale.ROOT)) {
            case "iron" -> ArmorMaterials.IRON;
            case "chain", "chainmail" -> ArmorMaterials.CHAIN;
            case "gold", "golden" -> ArmorMaterials.GOLD;
            case "diamond" -> ArmorMaterials.DIAMOND;
            case "netherite" -> ArmorMaterials.NETHERITE;
            default -> ArmorMaterials.LEATHER;
        };
        if (durability <= 0 && defense == null) return base;
        return new DelegatingArmorMaterial(base, durability, defense);
    }

    static Path resolveContentDirectory() {
        String configured = System.getProperty("radlink.contentDirectory");
        if (configured != null && !configured.isBlank()) {
            return Path.of(configured).toAbsolutePath().normalize();
        }
        Path gameDirectory = FMLPaths.GAMEDIR.get().toAbsolutePath().normalize();
        if (NeoForgeContentCache.isRemoteTargetSelected()) {
            Path downloadedDirectory = NeoForgeContentCache.getDownloadedDirectory();
            if (downloadedDirectory != null) {
                LOGGER.info("[RadLink] Using synchronized NeoForge content cache: {}.",
                    downloadedDirectory.toAbsolutePath());
                return downloadedDirectory;
            }
            LOGGER.warn("[RadLink] No NeoForge content cache is available for the selected server.");
            return gameDirectory.resolve("radlink-unavailable-server-content");
        }
        String configuredDirectory = getConfiguredContentDirectory();
        if (!configuredDirectory.isBlank()) {
            try {
                Path contentDirectory = Path.of(configuredDirectory).toAbsolutePath().normalize();
                if (Files.isDirectory(contentDirectory)) return contentDirectory;
                LOGGER.warn("[RadLink] Configured NeoForge content directory does not exist: {}", contentDirectory);
            } catch (RuntimeException exception) {
                LOGGER.warn("[RadLink] Configured NeoForge content directory is invalid: {}", configuredDirectory,
                    exception);
            }
        }
        String configuredWorld = getConfiguredWorldName();
        if (!configuredWorld.isBlank()) {
            Path localWorld = getConfiguredLocalWorld(gameDirectory, configuredWorld);
            if (localWorld != null) return localWorld;
            LOGGER.warn("[RadLink] NeoForge has no local or cached content directory for '{}'.",
                configuredWorld);
            return gameDirectory.resolve("radlink-unavailable-server-content");
        }
        Path serverProperties = gameDirectory.resolve("server.properties");
        if (Files.isRegularFile(serverProperties)) {
            Properties properties = new Properties();
            try (InputStream input = Files.newInputStream(serverProperties)) {
                properties.load(input);
                String levelName = properties.getProperty("level-name", "world").trim();
                Path level = Path.of(levelName);
                if (!level.isAbsolute()) {
                    level = gameDirectory.resolve(level).normalize();
                    if (!level.startsWith(gameDirectory)) {
                        throw new IllegalArgumentException("level-name resolves outside the game directory");
                    }
                }
                return level.resolve("radlink");
            } catch (IOException | IllegalArgumentException exception) {
                LOGGER.warn("[RadLink] Could not resolve content directory from server.properties; using the default world folder.",
                    exception);
            }
        }
        Path saves = gameDirectory.resolve("saves");
        if (Files.isDirectory(saves)) {
            try (var worlds = Files.list(saves)) {
                Path latest = worlds.filter(Files::isDirectory)
                    .map(world -> world.resolve("radlink"))
                    .max((left, right) -> Long.compare(lastModified(left), lastModified(right)))
                    .orElse(null);
                if (latest != null && Files.isDirectory(latest)) return latest;
            } catch (IOException exception) {
                LOGGER.warn("[RadLink] Could not locate local world content.", exception);
            }
        }
        Path runData = gameDirectory.resolve("run-data").resolve("radlink");
        if (Files.isDirectory(runData)) return runData;
        Path siblingRunData = gameDirectory.resolve("..").resolve("run-data").resolve("radlink").normalize();
        if (Files.isDirectory(siblingRunData)) return siblingRunData;
        return gameDirectory.resolve("world").resolve("radlink");
    }

    private static String getConfiguredWorldName() {
        Path configFile = clientConfigFile();
        if (!Files.isRegularFile(configFile)) return "";
        Pattern setting = Pattern.compile("^serverOrWorldName\\s*=\\s*\"([^\"]*)\"");
        String menuSettingsValue = "";
        String neoForgeValue = "";
        boolean neoForgeSettingFound = false;
        try {
            boolean inMenuSettings = false;
            boolean inNeoForgeSettings = false;
            for (String line : Files.readAllLines(configFile)) {
                String trimmed = line.trim();
                if (trimmed.startsWith("[")) {
                    inMenuSettings = "[Menu Settings]".equalsIgnoreCase(trimmed);
                    inNeoForgeSettings = "[NeoForge]".equalsIgnoreCase(trimmed);
                } else if (inMenuSettings) {
                    Matcher matcher = setting.matcher(trimmed);
                    if (matcher.find()) menuSettingsValue = matcher.group(1).trim();
                } else if (inNeoForgeSettings) {
                    Matcher matcher = setting.matcher(trimmed);
                    if (matcher.find()) {
                        neoForgeValue = matcher.group(1).trim();
                        neoForgeSettingFound = true;
                    }
                }
            }
        } catch (IOException exception) {
            LOGGER.warn("[RadLink] Could not read selected world from radlink-client.toml.", exception);
        }
        return neoForgeSettingFound ? neoForgeValue : menuSettingsValue;
    }

    static String getConfiguredServerAddress() {
        return getConfiguredWorldName();
    }

    static String getConfiguredContentDirectory() {
        Path configFile = clientConfigFile();
        if (!Files.isRegularFile(configFile)) return "";
        Pattern setting = Pattern.compile("^contentDirectory\\s*=\\s*(\"(?:\\\\.|[^\"])*\")\\s*(?:#.*)?$");
        try {
            boolean inNeoForgeSettings = false;
            for (String line : Files.readAllLines(configFile, StandardCharsets.UTF_8)) {
                String trimmed = line.trim();
                if (trimmed.startsWith("[")) {
                    inNeoForgeSettings = "[NeoForge]".equalsIgnoreCase(trimmed);
                } else if (inNeoForgeSettings) {
                    Matcher matcher = setting.matcher(trimmed);
                    if (matcher.find()) return JsonParser.parseString(matcher.group(1)).getAsString().trim();
                }
            }
        } catch (IOException | RuntimeException exception) {
            LOGGER.warn("[RadLink] Could not read the NeoForge content directory from {}.", configFile, exception);
        }
        return "";
    }

    static boolean isMenuCustomizationEnabled() {
        Boolean cached = menuCustomizationEnabled;
        if (cached != null) return cached;
        Path configFile = clientConfigFile();
        boolean enabled = false;
        if (Files.isRegularFile(configFile)) {
            Pattern setting = Pattern.compile("^menuCustomizationEnabled\\s*=\\s*(true|false)\\s*(?:#.*)?$");
            try {
                boolean inNeoForgeSettings = false;
                for (String line : Files.readAllLines(configFile, StandardCharsets.UTF_8)) {
                    String trimmed = line.trim();
                    if (trimmed.startsWith("[")) {
                        inNeoForgeSettings = "[NeoForge]".equalsIgnoreCase(trimmed);
                    } else if (inNeoForgeSettings) {
                        Matcher matcher = setting.matcher(trimmed);
                        if (matcher.find()) {
                            enabled = Boolean.parseBoolean(matcher.group(1));
                            break;
                        }
                    }
                }
            } catch (IOException | RuntimeException exception) {
                LOGGER.warn("[RadLink] Could not read the NeoForge menu customization setting from {}.", configFile,
                    exception);
            }
        }
        menuCustomizationEnabled = enabled;
        return enabled;
    }

    static boolean isCreativeTabEnabled() {
        Boolean cached = creativeTabEnabled;
        if (cached != null) return cached;
        Path configFile = clientConfigFile();
        boolean enabled = false;
        if (Files.isRegularFile(configFile)) {
            Pattern setting = Pattern.compile("^creativeTabEnabled\\s*=\\s*(true|false)\\s*(?:#.*)?$");
            try {
                boolean inNeoForgeSettings = false;
                for (String line : Files.readAllLines(configFile, StandardCharsets.UTF_8)) {
                    String trimmed = line.trim();
                    if (trimmed.startsWith("[")) {
                        inNeoForgeSettings = "[NeoForge]".equalsIgnoreCase(trimmed);
                    } else if (inNeoForgeSettings) {
                        Matcher matcher = setting.matcher(trimmed);
                        if (matcher.find()) {
                            enabled = Boolean.parseBoolean(matcher.group(1));
                            break;
                        }
                    }
                }
            } catch (IOException | RuntimeException exception) {
                LOGGER.warn("[RadLink] Could not read the NeoForge creative tab setting from {}.", configFile, exception);
            }
        }
        creativeTabEnabled = enabled;
        return enabled;
    }

    static void saveConfiguredContentDirectory(String value) throws IOException {
        saveNeoForgeSetting("contentDirectory", new com.google.gson.Gson().toJson(value));
    }

    static void saveConfiguredServerAddress(String value) throws IOException {
        saveNeoForgeSetting("serverOrWorldName", new com.google.gson.Gson().toJson(value));
    }

    static void saveMenuCustomizationEnabled(boolean enabled) throws IOException {
        saveNeoForgeSetting("menuCustomizationEnabled", Boolean.toString(enabled));
        menuCustomizationEnabled = enabled;
    }

    static void saveCreativeTabEnabled(boolean enabled) throws IOException {
        saveNeoForgeSetting("creativeTabEnabled", Boolean.toString(enabled));
        creativeTabEnabled = enabled;
    }

    private static void saveNeoForgeSetting(String key, String tomlValue) throws IOException {
        Path configFile = clientConfigFile();
        List<String> lines = Files.isRegularFile(configFile)
            ? new ArrayList<>(Files.readAllLines(configFile, StandardCharsets.UTF_8)) : new ArrayList<>();
        int sectionStart = -1;
        int sectionEnd = lines.size();
        for (int index = 0; index < lines.size(); index++) {
            String trimmed = lines.get(index).trim();
            if (!trimmed.startsWith("[")) continue;
            if (sectionStart >= 0) {
                sectionEnd = index;
                break;
            }
            if ("[NeoForge]".equalsIgnoreCase(trimmed)) sectionStart = index + 1;
        }

        String setting = key + " = " + tomlValue;
        if (sectionStart < 0) {
            if (!lines.isEmpty() && !lines.get(lines.size() - 1).isBlank()) lines.add("");
            lines.add("[NeoForge]");
            lines.add(setting);
        } else {
            Pattern contentDirectorySetting = Pattern.compile("^\\s*" + Pattern.quote(key) + "\\s*=.*$");
            int settingIndex = -1;
            for (int index = sectionStart; index < sectionEnd; index++) {
                if (contentDirectorySetting.matcher(lines.get(index)).matches()) {
                    settingIndex = index;
                    break;
                }
            }
            if (settingIndex >= 0) lines.set(settingIndex, setting);
            else lines.add(sectionEnd, setting);
        }
        Files.createDirectories(configFile.getParent());
        Files.write(configFile, lines, StandardCharsets.UTF_8);
    }

    private static Path clientConfigFile() {
        return FMLPaths.CONFIGDIR.get().resolve("radlink-client.toml");
    }

    static Path getConfiguredLocalWorld(Path gameDirectory, String worldName) {
        Path name;
        try {
            name = Path.of(worldName);
        } catch (java.nio.file.InvalidPathException exception) {
            return null;
        }
        if (name.isAbsolute() || name.getNameCount() != 1) return null;
        Path savesDirectory = gameDirectory.resolve("saves").normalize();
        Path worldDirectory = savesDirectory.resolve(name).normalize();
        if (!worldDirectory.startsWith(savesDirectory) || worldDirectory.equals(savesDirectory)) return null;
        Path contentDirectory = worldDirectory.resolve("radlink");
        if (Files.isDirectory(worldDirectory)) return contentDirectory;

        String safeName = worldName.replaceAll("[^a-zA-Z0-9_\\-]", "_");
        Path sanitizedDirectory = savesDirectory.resolve(safeName).normalize();
        return sanitizedDirectory.startsWith(savesDirectory) && Files.isDirectory(sanitizedDirectory)
            ? sanitizedDirectory.resolve("radlink") : null;
    }

    private static long lastModified(Path path) {
        try {
            return Files.exists(path) ? Files.getLastModifiedTime(path).toMillis() : 0L;
        } catch (IOException exception) {
            return 0L;
        }
    }

    private static String descriptionText(JsonElement element) {
        if (element == null || element.isJsonNull()) return "";
        if (element.isJsonPrimitive()) return element.getAsString();
        if (element.isJsonArray()) {
            StringBuilder result = new StringBuilder();
            for (JsonElement part : element.getAsJsonArray()) {
                if (result.length() > 0) result.append(' ');
                result.append(descriptionText(part));
            }
            return result.toString();
        }
        return element.getAsJsonObject().has("text")
            ? element.getAsJsonObject().get("text").getAsString() : "";
    }

    private static void appendLore(JsonArray lore, List<Component> tooltip) {
        if (lore == null) return;
        for (JsonElement line : lore) {
            String text = descriptionText(line);
            if (!text.isBlank()) tooltip.add(Component.literal(text));
        }
    }

    private static Component namedItemName(String name, Item item, ItemStack stack) {
        return name == null || name.isBlank() ? Component.translatable(item.getDescriptionId()) : Component.literal(name);
    }

    private static void appendNamedItemLore(JsonArray lore, List<Component> tooltip) {
        appendLore(lore, tooltip);
    }

    private static class RegisteredItem extends Item {
        private final String name;
        private final JsonArray lore;
        private final boolean food;
        private final boolean projectile;
        private final Integer eatDuration;

        private RegisteredItem(Properties properties, String name, JsonArray lore,
                               boolean food, boolean projectile, Integer eatDuration) {
            super(properties);
            this.name = name;
            this.lore = lore;
            this.food = food;
            this.projectile = projectile;
            this.eatDuration = eatDuration;
        }

        @Override
        public Component getName(ItemStack stack) {
            return name == null || name.isBlank() ? super.getName(stack) : Component.literal(name);
        }

        @Override
        public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
            appendLore(lore, tooltip);
        }

        @Override
        public int getUseDuration(ItemStack stack) {
            return food && eatDuration != null ? eatDuration : super.getUseDuration(stack);
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            ItemStack stack = player.getItemInHand(hand);
            if (!projectile) return super.use(level, player, hand);
            if (level instanceof ServerLevel serverLevel) {
                Snowball snowball = new Snowball(EntityType.SNOWBALL, serverLevel);
                snowball.setOwner(player);
                snowball.setItem(stack.copyWithCount(1));
                snowball.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0F, 1.5F, 1.0F);
                serverLevel.addFreshEntity(snowball);
                serverLevel.playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.SNOWBALL_THROW, SoundSource.NEUTRAL, 0.5F,
                    0.4F / player.getRandom().nextFloat() + 0.8F);
                if (!player.getAbilities().instabuild) stack.shrink(1);
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
        }
    }

    private static final class RegisteredPickaxeItem extends PickaxeItem {
        private final String name;
        private final JsonArray lore;
        private final Tier tier;
        private final float attackDamage;
        private final String itemId;

        private RegisteredPickaxeItem(Tier tier, float attackDamage, float attackSpeed, String itemId, Properties properties,
                                       String name, JsonArray lore) {
            super(tier, Math.round(attackDamage), attackSpeed, properties);
            this.name = name;
            this.lore = lore;
            this.tier = tier;
            this.attackDamage = attackDamage;
            this.itemId = itemId;
        }

        @Override public Multimap<Attribute, AttributeModifier> getDefaultAttributeModifiers(EquipmentSlot slot) {
            Multimap<Attribute, AttributeModifier> modifiers = super.getDefaultAttributeModifiers(slot);
            return slot == EquipmentSlot.MAINHAND ? withToolAttackDamage(modifiers, tier, attackDamage, itemId) : modifiers;
        }
        @Override public Component getName(ItemStack stack) { return namedItemName(name, this, stack); }
        @Override public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
            appendNamedItemLore(lore, tooltip);
        }
    }

    private static final class RegisteredShovelItem extends ShovelItem {
        private final String name;
        private final JsonArray lore;
        private final Tier tier;
        private final float attackDamage;
        private final String itemId;

        private RegisteredShovelItem(Tier tier, float attackDamage, float attackSpeed, String itemId, Properties properties,
                                     String name, JsonArray lore) {
            super(tier, Math.round(attackDamage), attackSpeed, properties);
            this.name = name;
            this.lore = lore;
            this.tier = tier;
            this.attackDamage = attackDamage;
            this.itemId = itemId;
        }

        @Override public Multimap<Attribute, AttributeModifier> getDefaultAttributeModifiers(EquipmentSlot slot) {
            Multimap<Attribute, AttributeModifier> modifiers = super.getDefaultAttributeModifiers(slot);
            return slot == EquipmentSlot.MAINHAND ? withToolAttackDamage(modifiers, tier, attackDamage, itemId) : modifiers;
        }
        @Override public Component getName(ItemStack stack) { return namedItemName(name, this, stack); }
        @Override public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
            appendNamedItemLore(lore, tooltip);
        }
    }

    private static final class RegisteredAxeItem extends AxeItem {
        private final String name;
        private final JsonArray lore;
        private final Tier tier;
        private final float attackDamage;
        private final String itemId;

        private RegisteredAxeItem(Tier tier, float attackDamage, float attackSpeed, String itemId, Properties properties,
                                  String name, JsonArray lore) {
            super(tier, Math.round(attackDamage), attackSpeed, properties);
            this.name = name;
            this.lore = lore;
            this.tier = tier;
            this.attackDamage = attackDamage;
            this.itemId = itemId;
        }

        @Override public Multimap<Attribute, AttributeModifier> getDefaultAttributeModifiers(EquipmentSlot slot) {
            Multimap<Attribute, AttributeModifier> modifiers = super.getDefaultAttributeModifiers(slot);
            return slot == EquipmentSlot.MAINHAND ? withToolAttackDamage(modifiers, tier, attackDamage, itemId) : modifiers;
        }
        @Override public Component getName(ItemStack stack) { return namedItemName(name, this, stack); }
        @Override public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
            appendNamedItemLore(lore, tooltip);
        }
    }

    private static final class RegisteredSwordItem extends SwordItem {
        private final String name;
        private final JsonArray lore;
        private final Tier tier;
        private final float attackDamage;
        private final String itemId;

        private RegisteredSwordItem(Tier tier, float attackDamage, float attackSpeed, String itemId, Properties properties,
                                    String name, JsonArray lore) {
            super(tier, Math.round(attackDamage), attackSpeed, properties);
            this.name = name;
            this.lore = lore;
            this.tier = tier;
            this.attackDamage = attackDamage;
            this.itemId = itemId;
        }

        @Override public Multimap<Attribute, AttributeModifier> getDefaultAttributeModifiers(EquipmentSlot slot) {
            Multimap<Attribute, AttributeModifier> modifiers = super.getDefaultAttributeModifiers(slot);
            return slot == EquipmentSlot.MAINHAND ? withToolAttackDamage(modifiers, tier, attackDamage, itemId) : modifiers;
        }
        @Override public Component getName(ItemStack stack) { return namedItemName(name, this, stack); }
        @Override public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
            appendNamedItemLore(lore, tooltip);
        }
    }

    private static final class RegisteredHoeItem extends HoeItem {
        private final String name;
        private final JsonArray lore;
        private final Block targetBlock;
        private final Block replacementBlock;
        private final Tier tier;
        private final float attackDamage;
        private final String itemId;

        private RegisteredHoeItem(Tier tier, float attackDamage, float attackSpeed, String itemId, Properties properties,
                                  String name, JsonArray lore,
                                  Block targetBlock, Block replacementBlock) {
            super(tier, Math.round(attackDamage), attackSpeed, properties);
            this.name = name;
            this.lore = lore;
            this.targetBlock = targetBlock;
            this.replacementBlock = replacementBlock;
            this.tier = tier;
            this.attackDamage = attackDamage;
            this.itemId = itemId;
        }

        @Override public Multimap<Attribute, AttributeModifier> getDefaultAttributeModifiers(EquipmentSlot slot) {
            Multimap<Attribute, AttributeModifier> modifiers = super.getDefaultAttributeModifiers(slot);
            return slot == EquipmentSlot.MAINHAND ? withToolAttackDamage(modifiers, tier, attackDamage, itemId) : modifiers;
        }
        @Override public Component getName(ItemStack stack) { return namedItemName(name, this, stack); }
        @Override public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
            appendNamedItemLore(lore, tooltip);
        }

        @Override
        public InteractionResult useOn(UseOnContext context) {
            Level level = context.getLevel();
            Player player = context.getPlayer();
            BlockPos pos = context.getClickedPos();
            ItemStack stack = context.getItemInHand();
            if (level.getBlockState(pos).is(targetBlock) && player != null) {
                if (!level.isClientSide) {
                    level.setBlock(pos, replacementBlock.defaultBlockState(), 11);
                    level.playSound(null, pos, SoundEvents.SHEEP_SHEAR, SoundSource.BLOCKS, 1.0F, 1.0F);
                }
                if (!player.getAbilities().instabuild) {
                    stack.hurtAndBreak(1, player, entity -> {});
                }
                return InteractionResult.sidedSuccess(level.isClientSide());
            }
            return InteractionResult.PASS;
        }
    }

    private static class RegisteredBlockItem extends net.minecraft.world.item.BlockItem {
        private final String name;
        private final JsonElement description;

        private RegisteredBlockItem(Block block, Item.Properties properties, String name, JsonElement description) {
            super(block, properties);
            this.name = name;
            this.description = description;
        }

        @Override
        public Component getName(ItemStack stack) {
            return name == null || name.isBlank() ? super.getName(stack) : Component.literal(name);
        }

        @Override
        public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
            String descriptionText = NeoForgeCustomContentRegistry.descriptionText(description);
            if (!descriptionText.isBlank()) tooltip.add(Component.literal(descriptionText));
        }
    }

    private static final class RegisteredCropBlockItem extends RegisteredBlockItem {
        private final RegisteredCropBlock crop;

        private RegisteredCropBlockItem(RegisteredCropBlock crop, Item.Properties properties, String name,
                                        JsonElement description) {
            super(crop, properties, name, description);
            this.crop = crop;
        }

        @Override
        protected boolean placeBlock(BlockPlaceContext context, BlockState state) {
            return crop.placeCrop(context);
        }
    }

    private static final class RegisteredArmorItem extends ArmorItem {
        private final String name;
        private final String texture;
        private final JsonArray lore;

        private RegisteredArmorItem(ArmorMaterial material, Type type, Properties properties, String name,
                                    String texture, JsonArray lore) {
            super(material, type, properties);
            this.name = name;
            this.texture = texture;
            this.lore = lore;
        }

        @Override
        public Component getName(ItemStack stack) {
            return name == null || name.isBlank() ? super.getName(stack) : Component.literal(name);
        }

        @Override
        public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
            appendLore(lore, tooltip);
        }

        @Override
        public String getArmorTexture(ItemStack stack, Entity entity, EquipmentSlot slot, String type) {
            if (texture == null || texture.isBlank()) return super.getArmorTexture(stack, entity, slot, type);
            String namespace = MOD_ID;
            String path = texture;
            if (texture.contains(":")) {
                String[] parts = texture.split(":", 2);
                namespace = parts[0];
                path = parts[1];
            }
            if (path.contains("/")) path = path.substring(path.lastIndexOf('/') + 1);
            int layer = slot == EquipmentSlot.LEGS ? 2 : 1;
            return namespace + ":textures/models/armor/" + path + "_layer_" + layer + ".png";
        }
    }

    private static final class RegisteredHorseArmorItem extends HorseArmorItem {
        private final String name;
        private final JsonArray lore;

        private RegisteredHorseArmorItem(String id, String name, int protection, int maxStackSize,
                                          String texture, JsonArray lore) {
            super(Math.max(0, protection), horseArmorTexture(id, texture),
                new Item.Properties().stacksTo(maxStackSize));
            this.name = name;
            this.lore = lore;
        }

        @Override
        public Component getName(ItemStack stack) {
            return name == null || name.isBlank() ? super.getName(stack) : Component.literal(name);
        }

        @Override
        public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
            appendLore(lore, tooltip);
        }
    }

    private static ResourceLocation horseArmorTexture(String id, String texture) {
        ResourceLocation location;
        if (texture == null || texture.isBlank()) {
            location = new ResourceLocation(MOD_ID, "textures/entity/horse/armor/" + id + ".png");
        } else {
            String normalized = texture.contains(":") ? texture : MOD_ID + ":" + texture;
            ResourceLocation parsed = ResourceLocation.tryParse(normalized);
            if (parsed == null) {
                LOGGER.warn("[RadLink] Invalid horse armor texture '{}'; using the default texture for {}.", texture, id);
                return new ResourceLocation(MOD_ID, "textures/entity/horse/armor/" + id + ".png");
            }
            String path = parsed.getPath();
            if (!path.startsWith("textures/")) {
                path = path.startsWith("entity/") ? "textures/" + path : "textures/entity/horse/armor/" + path;
            }
            if (!path.endsWith(".png")) path += ".png";
            location = new ResourceLocation(parsed.getNamespace(), path);
        }
        return location;
    }

    private static final class DelegatingArmorMaterial implements ArmorMaterial {
        private final ArmorMaterial base;
        private final int durability;
        private final Integer defense;

        private DelegatingArmorMaterial(ArmorMaterial base, int durability, Integer defense) {
            this.base = base;
            this.durability = durability;
            this.defense = defense;
        }

        @Override public int getDurabilityForType(ArmorItem.Type type) {
            return durability > 0 ? durability : base.getDurabilityForType(type);
        }
        @Override public int getDefenseForType(ArmorItem.Type type) {
            return defense == null ? base.getDefenseForType(type) : Math.max(0, defense);
        }
        @Override public int getEnchantmentValue() { return base.getEnchantmentValue(); }
        @Override public SoundEvent getEquipSound() { return base.getEquipSound(); }
        @Override public Ingredient getRepairIngredient() { return base.getRepairIngredient(); }
        @Override public String getName() { return base.getName(); }
        @Override public float getToughness() { return base.getToughness(); }
        @Override public float getKnockbackResistance() { return base.getKnockbackResistance(); }
    }

    private static final class RegisteredCropBlock extends CropBlock {
        private static final IntegerProperty PART = IntegerProperty.create("part", 0, 63);
        private final ResourceLocation id;
        private final ResourceLocation plantOn;
        private final int stages;
        private final boolean bonemealEnabled;
        private final boolean mobsCanTrample;
        private final int width;
        private final int height;
        private final int depth;

        private RegisteredCropBlock(Properties properties, ResourceLocation id,
                                    CustomDefinitions.CustomBlockDefinition definition) {
            super(properties);
            this.id = id;
            this.plantOn = ResourceLocation.tryParse(definition.cropPlantOn());
            this.stages = Math.max(1, Math.min(8, definition.cropStages()));
            this.bonemealEnabled = definition.cropBonemealEnabled();
            this.mobsCanTrample = definition.cropAllowsMobTrampling();
            this.width = definition.cropWidth();
            this.height = definition.cropHeight();
            this.depth = definition.cropDepth();
            registerDefaultState(defaultBlockState().setValue(PART, 0));
        }

        private boolean mobsCanTrample() { return mobsCanTrample; }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            super.createBlockStateDefinition(builder);
            builder.add(PART);
        }

        @Override public int getMaxAge() { return stages - 1; }
        @Override protected Item getBaseSeedId() { return BuiltInRegistries.ITEM.get(id); }
        @Override protected boolean mayPlaceOn(BlockState state, BlockGetter level, BlockPos pos) {
            if (plantOn == null) return super.mayPlaceOn(state, level, pos);
            return plantOn.equals(BuiltInRegistries.BLOCK.getKey(state.getBlock()));
        }

        @Override
        public boolean isRandomlyTicking(BlockState state) {
            return state.getValue(PART) == 0 && super.isRandomlyTicking(state);
        }

        @Override
        public void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
            if (state.getValue(PART) != 0) return;
            int previousAge = getAge(state);
            super.randomTick(state, level, pos, random);
            BlockState updatedRoot = level.getBlockState(pos);
            if (updatedRoot.getBlock() == this && getAge(updatedRoot) != previousAge) {
                updateParts(level, pos, getAge(updatedRoot));
            }
        }

        @Override public boolean isValidBonemealTarget(LevelReader level, BlockPos pos, BlockState state) {
            if (!bonemealEnabled) return false;
            BlockPos rootPos = getRootPos(pos, state);
            BlockState root = level.getBlockState(rootPos);
            return root.getBlock() == this && root.getValue(PART) == 0 && !isMaxAge(root);
        }

        @Override public boolean isBonemealSuccess(Level level, RandomSource random, BlockPos pos, BlockState state) {
            return bonemealEnabled;
        }

        @Override
        public void performBonemeal(ServerLevel level, RandomSource random, BlockPos pos, BlockState state) {
            BlockPos rootPos = getRootPos(pos, state);
            BlockState root = level.getBlockState(rootPos);
            if (root.getBlock() != this || root.getValue(PART) != 0) return;
            super.performBonemeal(level, random, rootPos, root);
            BlockState grownRoot = level.getBlockState(rootPos);
            if (grownRoot.getBlock() == this) updateParts(level, rootPos, getAge(grownRoot));
        }

        @Override
        public boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
            int part = state.getValue(PART);
            BlockPos rootPos = part == 0 ? pos : getRootPos(pos, state);
            BlockState root = level.getBlockState(rootPos);
            return root.getBlock() == this && root.getValue(PART) == 0
                && level.getRawBrightness(rootPos, 0) >= 8 && mayPlaceOn(level.getBlockState(rootPos.below()), level,
                rootPos.below());
        }

        @Override
        public void playerDestroy(Level level, Player player, BlockPos pos, BlockState state, BlockEntity blockEntity,
                                  ItemStack tool) {
            super.playerDestroy(level, player, pos, state, blockEntity, tool);
            if (level.isClientSide || state.getValue(PART) == 0) return;
            BlockPos rootPos = getRootPos(pos, state);
            Block.dropResources(getPartState(getAge(state), 0), level, rootPos, null, player, tool, false);
        }

        @Override
        public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moving) {
            super.onRemove(state, level, pos, newState, moving);
            if (newState.getBlock() == this) return;
            BlockPos rootPos = getRootPos(pos, state);
            for (int part = 0; part < width * height * depth; part++) {
                BlockPos partPos = getPartPos(rootPos, part);
                if (!partPos.equals(pos) && level.getBlockState(partPos).getBlock() == this) {
                    level.setBlock(partPos, Blocks.AIR.defaultBlockState(), 35);
                }
            }
        }

        private boolean placeCrop(BlockPlaceContext context) {
            Level level = context.getLevel();
            BlockPos rootPos = context.getClickedPos();
            int partCount = width * height * depth;
            for (int part = 0; part < partCount; part++) {
                BlockPos partPos = getPartPos(rootPos, part);
                BlockState partState = getPartState(0, part);
                if (!level.isInWorldBounds(partPos) || !level.getBlockState(partPos).canBeReplaced()
                    || !level.isUnobstructed(partState, partPos, context.getPlayer() == null
                    ? net.minecraft.world.phys.shapes.CollisionContext.empty()
                    : net.minecraft.world.phys.shapes.CollisionContext.of(context.getPlayer()))) {
                    return false;
                }
            }
            for (int part = 0; part < partCount; part++) {
                if (!level.setBlock(getPartPos(rootPos, part), getPartState(0, part), 11)) {
                    for (int rollback = 0; rollback < part; rollback++) {
                        level.setBlock(getPartPos(rootPos, rollback), Blocks.AIR.defaultBlockState(), 35);
                    }
                    return false;
                }
            }
            return true;
        }

        private BlockState getPartState(int age, int part) {
            return getStateForAge(age).setValue(PART, part);
        }

        private BlockPos getRootPos(BlockPos pos, BlockState state) {
            int part = state.getValue(PART);
            int x = part % width;
            int z = (part / width) % depth;
            int y = part / (width * depth);
            return pos.offset(-x, -y, -z);
        }

        private BlockPos getPartPos(BlockPos rootPos, int part) {
            int x = part % width;
            int z = (part / width) % depth;
            int y = part / (width * depth);
            return rootPos.offset(x, y, z);
        }

        private void updateParts(Level level, BlockPos rootPos, int age) {
            for (int part = 1; part < width * height * depth; part++) {
                BlockPos partPos = getPartPos(rootPos, part);
                if (level.getBlockState(partPos).getBlock() == this) {
                    level.setBlock(partPos, getPartState(age, part), 2);
                }
            }
        }
    }

    private static class RegisteredEnergyBlock extends Block implements EnergyBlock {
        private final CustomDefinitions.EnergyDefinition energyDefinition;

        private RegisteredEnergyBlock(Properties properties, CustomDefinitions.EnergyDefinition energyDefinition) {
            super(properties);
            this.energyDefinition = energyDefinition;
        }

        @Override
        public CustomDefinitions.EnergyDefinition energyDefinition() {
            return energyDefinition;
        }

        @Override
        public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
            return new NeoForgeBlockEnergyCapabilities.EnergyBlockEntity(pos, state);
        }

        @SuppressWarnings("deprecation")
        @Override
        public List<ItemStack> getDrops(BlockState state, LootParams.Builder builder) {
            List<ItemStack> drops = super.getDrops(state, builder);
            if (!energyDefinition.preserveEnergyOnBreak()) return drops;
            BlockEntity blockEntity = builder.getParameter(LootContextParams.BLOCK_ENTITY);
            if (!(blockEntity instanceof NeoForgeBlockEnergyCapabilities.EnergyBlockEntity energyBlockEntity)) {
                return drops;
            }

            List<ItemStack> result = new ArrayList<>(drops);
            for (ItemStack drop : result) {
                if (!drop.is(asItem())) continue;
                ItemStack chargedDrop = drop;
                if (drop.getCount() > 1) {
                    drop.shrink(1);
                    chargedDrop = drop.copy();
                    chargedDrop.setCount(1);
                    result.add(chargedDrop);
                }
                chargedDrop.getOrCreateTagElement("BlockEntityTag")
                    .putInt("Energy", energyBlockEntity.energyForDrop());
                break;
            }
            return result;
        }

        @Override
        public void setPlacedBy(Level level, BlockPos pos, BlockState state, net.minecraft.world.entity.LivingEntity placer,
                                ItemStack stack) {
            super.setPlacedBy(level, pos, state, placer, stack);
            if (level.getBlockEntity(pos) instanceof NeoForgeBlockEnergyCapabilities.EnergyBlockEntity blockEntity) {
                blockEntity.restoreEnergyFromItem(stack);
            }
        }
    }

    private static final class RegisteredDirectionalEnergyBlock extends RegisteredEnergyBlock {
        private static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;

        private RegisteredDirectionalEnergyBlock(Properties properties,
                                                  CustomDefinitions.EnergyDefinition energyDefinition) {
            super(properties, energyDefinition);
            registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(FACING);
        }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext context) {
            return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
        }

        @Override
        public BlockState rotate(BlockState state, Rotation rotation) {
            return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
        }

        @Override
        public BlockState mirror(BlockState state, Mirror mirror) {
            return state.rotate(mirror.getRotation(state.getValue(FACING)));
        }
    }

    private static final class RegisteredDirectionalBlock extends Block {
        private static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;

        private RegisteredDirectionalBlock(Properties properties) {
            super(properties);
            registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(FACING);
        }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext context) {
            return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
        }

        @Override public BlockState rotate(BlockState state, Rotation rotation) {
            return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
        }
        @Override public BlockState mirror(BlockState state, Mirror mirror) {
            return state.rotate(mirror.getRotation(state.getValue(FACING)));
        }
    }
}