package org.Lyosha008.radlink;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonParseException;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackCompatibility;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ArmorMaterials;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.AddPackFindersEvent;
import net.minecraftforge.event.entity.ProjectileImpactEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLPaths;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import net.minecraftforge.resource.PathPackResources;
import net.minecraftforge.server.ServerLifecycleHooks;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.stream.Stream;

@Mod(Radlink.MOD_ID)
public class Radlink {
    public static final String MOD_ID = "radlink";
    private static final Logger LOGGER = LogManager.getLogger();

    public static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, MOD_ID);
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, MOD_ID);
    public static final DeferredRegister<CreativeModeTab> CREATIVE_MODE_TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MOD_ID);
    public static final DeferredRegister<MobEffect> MOB_EFFECTS = DeferredRegister.create(ForgeRegistries.MOB_EFFECTS, MOD_ID);

    private static final List<RegistryObject<Item>> CUSTOM_ITEMS = new ArrayList<>();
    private static final List<RegistryObject<Item>> CUSTOM_NAMESPACED_ITEMS = new ArrayList<>();
    private static final List<RegistryObject<Block>> CUSTOM_BLOCKS = new ArrayList<>();
    private static final Map<String, DeferredRegister<Item>> NAMESPACED_ITEM_REGISTERS = new LinkedHashMap<>();

    public static final RegistryObject<CreativeModeTab> RADLINK_TAB = CREATIVE_MODE_TABS.register("radlink_tab",
        () -> CreativeModeTab.builder()
            .icon(() -> {
                if (!CUSTOM_ITEMS.isEmpty()) {
                    return new ItemStack(CUSTOM_ITEMS.get(0).get());
                }
                return new ItemStack(Items.DIAMOND);
            })
            .title(Component.literal("Radlink"))
            .displayItems((parameters, output) -> {
                if (!RadlinkConfig.IS_CREATIVE_TAB.get()) {
                    return;
                }

                for (RegistryObject<Item> itemReg : ITEMS.getEntries()) {
                    output.accept(itemReg.get());
                }
                for (RegistryObject<Item> itemReg : CUSTOM_NAMESPACED_ITEMS) {
                    output.accept(itemReg.get());
                }
            })
            .build());

    public Radlink() {
        LOGGER.info("[RadLink] Starting custom content initialization.");
        IEventBus modEventBus = FMLJavaModLoadingContext.get().getModEventBus();

        RadlinkConfig.register();
        DistExecutor.safeRunWhenOn(Dist.CLIENT, () -> RadlinkClient::registerConfigScreen);
        StartupContentPack.loadBeforeRegistries();
        RadlinkNetwork.register();
        registerCustomContent();
        LOGGER.info("[RadLink] Custom content registration queued: {} blocks and {} items in the RadLink creative tab.",
            CUSTOM_BLOCKS.size(), CUSTOM_ITEMS.size());

        BLOCKS.register(modEventBus);
        ITEMS.register(modEventBus);
        for (DeferredRegister<Item> itemRegister : NAMESPACED_ITEM_REGISTERS.values()) {
            itemRegister.register(modEventBus);
        }
        CREATIVE_MODE_TABS.register(modEventBus);
        MOB_EFFECTS.register(modEventBus);
        CustomMobRegistry.ENTITY_TYPES.register(modEventBus);

        MinecraftForge.EVENT_BUS.register(new WorldTickHandler());
        PlayerPrivilegeHandler.loadPrivileges();
        LOGGER.info("[RadLink] Loaded {} player privilege entries.", PlayerPrivilegeHandler.getPlayerCount());
        MinecraftForge.EVENT_BUS.addListener((ProjectileImpactEvent event) -> {
            if (event.getProjectile() instanceof FishingHook
                && event.getRayTraceResult() instanceof EntityHitResult hit
                && hit.getEntity() instanceof CustomMob mob
                && !mob.getDefinition().canBeFished) {
                event.setImpactResult(ProjectileImpactEvent.ImpactResult.SKIP_ENTITY);
            }
        });

        MinecraftForge.EVENT_BUS.addListener((BlockEvent.BreakEvent event) -> {
            if (!event.getLevel().isClientSide() && event.getLevel() instanceof ServerLevel level) {
                ScriptEngine.clearBlockVariables(level, event.getPos());
            }
        });
    }

    private void registerCustomContent() {
        Path startupContentDir = StartupContentPack.getDownloadedDirectory();
        Path worldDataDir = StartupContentPack.isRemoteTargetSelected() && startupContentDir == null
            ? null : resolveWorldDataDir();
        Path cacheDir = startupContentDir;
        LOGGER.info("[RadLink] Custom content source selected: world={}, cache={}",
            worldDataDir == null ? "<none>" : worldDataDir.toAbsolutePath(),
            cacheDir == null ? "<none>" : cacheDir.toAbsolutePath());
        if (worldDataDir != null) {
            ensureWorldAssets(worldDataDir);
        }

        List<CustomDefinitions.CustomItemDefinition> itemDefinitions = loadMergedItems(worldDataDir, cacheDir);
        LOGGER.info("[RadLink] Loaded {} item definitions.", itemDefinitions.size());
        for (CustomDefinitions.CustomItemDefinition itemDefinition : itemDefinitions) {
            ResourceLocation itemId = normalizeItemId(itemDefinition.id());
            LOGGER.info("[RadLink] Registering item {}.", itemId);
            if (MOD_ID.equals(itemId.getNamespace())) {
                CUSTOM_ITEMS.add(ITEMS.register(itemId.getPath(), () -> createCustomItem(itemId.toString(), itemDefinition)));
            } else {
                DeferredRegister<Item> itemRegister = NAMESPACED_ITEM_REGISTERS.computeIfAbsent(
                    itemId.getNamespace(), namespace -> DeferredRegister.create(ForgeRegistries.ITEMS, namespace)
                );
                RegistryObject<Item> registeredItem = itemRegister.register(
                    itemId.getPath(), () -> createCustomItem(itemId.toString(), itemDefinition)
                );
                CUSTOM_ITEMS.add(registeredItem);
                CUSTOM_NAMESPACED_ITEMS.add(registeredItem);
            }
        }

        List<CustomDefinitions.CustomArmorDefinition> armorDefinitions = loadMergedArmors(worldDataDir, cacheDir);
        LOGGER.info("[RadLink] Loaded {} armor definitions.", armorDefinitions.size());
        for (CustomDefinitions.CustomArmorDefinition armorDef : armorDefinitions) {
            String armorId = sanitizeId(armorDef.id());
            LOGGER.info("[RadLink] Registering armor item radlink:{}.", armorId);
            if (isHorseArmorSlot(armorDef.slot())) {
                ITEMS.register(armorId, () -> new CustomHorseArmorItem(armorId, armorDef.protection(),
                    armorDef.maxStackSize(), armorDef.horseTexture(), armorDef.lore()));
            } else {
                ArmorItem.Type type = parseArmorType(armorDef.slot());
                ArmorMaterial material = createArmorMaterial(armorDef.material(), armorDef.durability(), armorDef.defense());
                String armorTexture = armorDef.texture();
                ITEMS.register(armorId, () -> new CustomArmorItem(armorId, material, type,
                    armorDef.maxStackSize(), armorTexture, armorDef.lore()));
            }
        }

        List<CustomDefinitions.CustomBlockDefinition> blockDefinitions = loadMergedBlocks(worldDataDir, cacheDir);
        LOGGER.info("[RadLink] Loaded {} block definitions.", blockDefinitions.size());
        for (CustomDefinitions.CustomBlockDefinition blockDefinition : blockDefinitions) {
            String blockId = sanitizeId(blockDefinition.id());
            LOGGER.info("[RadLink] Registering block and block item radlink:{} (directional={}).",
                blockId, blockDefinition.directional());

            BlockBehaviour.Properties props = BlockBehaviour.Properties.of()
                .strength(blockDefinition.hardness(), blockDefinition.resistance())
                .lightLevel(state -> blockDefinition.lightEmissionEnabled() ? blockDefinition.emittedLightLevel() : 0);
            if (!blockDefinition.hasCollision()) {
                props.noCollission();
            }
            if (blockDefinition.lightLevel() != null
                && (blockDefinition.lightLevel() < 0 || blockDefinition.lightLevel() > 15)) {
                throw new IllegalArgumentException("Block '" + blockId + "' lightLevel must be between 0 and 15.");
            }

            if (blockDefinition.isCrop() && getCropHarvestItem(blockDefinition.harvestItem()) == null) {
                throw new IllegalArgumentException("Crop '" + blockId
                    + "' must define a valid harvestItem resource location.");
            }
            if (blockDefinition.isCrop() && getCropPlantingBlock(blockDefinition.cropPlantOn()) == null) {
                throw new IllegalArgumentException("Crop '" + blockId
                    + "' must define a valid plantOn block resource location.");
            }
            if (blockDefinition.isCrop() && blockDefinition.directional()) {
                throw new IllegalArgumentException("Crop '" + blockId + "' cannot be directional.");
            }
            if (blockDefinition.isCrop()) {
                int volume = blockDefinition.cropWidth() * blockDefinition.cropHeight() * blockDefinition.cropDepth();
                if (blockDefinition.cropStages() < 1 || blockDefinition.cropStages() > 8) {
                    throw new IllegalArgumentException("Crop '" + blockId + "' stages must be between 1 and 8.");
                }
                if (blockDefinition.cropWidth() < 1 || blockDefinition.cropWidth() > 4
                    || blockDefinition.cropHeight() < 1 || blockDefinition.cropHeight() > 4
                    || blockDefinition.cropDepth() < 1 || blockDefinition.cropDepth() > 4
                    || volume > 64) {
                    throw new IllegalArgumentException("Crop '" + blockId
                        + "' size dimensions must each be between 1 and 4 blocks.");
                }
            }

            RegistryObject<Block> block = BLOCKS.register(blockId, () -> {
                if (blockDefinition.isCrop()) {
                    return new CustomCropBlock(props, blockId, blockDefinition.cropStages(),
                        blockDefinition.cropBonemealEnabled(), blockDefinition.cropAllowsMobTrampling(),
                        getCropPlantingBlock(blockDefinition.cropPlantOn()), blockDefinition.cropWidth(),
                        blockDefinition.cropHeight(), blockDefinition.cropDepth());
                }
                return blockDefinition.directional()
                    ? new CustomDirectionalBlock(props)
                    : new CustomBlock(blockDefinition.name(), blockDefinition.hardness(), blockDefinition.resistance());
            });

            CUSTOM_BLOCKS.add(block);
            ITEMS.register(blockId,
                () -> blockDefinition.isCrop()
                    ? new CustomCropBlockItem((CustomCropBlock) block.get(), blockId, blockDefinition.name(),
                    blockDefinition.maxStackSize())
                    : new CustomBlockItem(block.get(), blockId, blockDefinition.name(), blockDefinition.maxStackSize()));
        }

        List<CustomDefinitions.CustomMobDefinition> mobDefinitions = loadMergedMobs(worldDataDir, cacheDir);
        LOGGER.info("[RadLink] Loaded {} custom mob definitions.", mobDefinitions.size());
        CustomMobRegistry.registerDefinitions(worldDataDir, mobDefinitions);

        List<CustomDefinitions.CustomEffectDefinition> effectDefinitions = loadMergedEffects(worldDataDir, cacheDir);
        LOGGER.info("[RadLink] Loaded {} effect definitions.", effectDefinitions.size());
        for (CustomDefinitions.CustomEffectDefinition effectDef : effectDefinitions) {
            String effectId = sanitizeId(effectDef.id());
            LOGGER.info("[RadLink] Registering effect radlink:{}.", effectId);

            int parsedColor = 0x808080;
            if (effectDef.color() != null && !effectDef.color().isBlank()) {
                try {
                    String hex = effectDef.color().replace("#", "").replace("0x", "");
                    parsedColor = Integer.parseInt(hex, 16);
                } catch (NumberFormatException ignored) {
                }
            }

            final int finalColor = parsedColor;
            MobEffectCategory category = effectDef.isBad() ? MobEffectCategory.HARMFUL : MobEffectCategory.BENEFICIAL;

            MOB_EFFECTS.register(effectId, () -> new CustomMobEffect(category, finalColor));
        }
    }

    private static List<CustomDefinitions.CustomItemDefinition> loadMergedItems(Path worldDir, Path cacheDir) {
        List<CustomDefinitions.CustomItemDefinition> items = new ArrayList<>();
        if (cacheDir != null) {
            items.addAll(CustomDefinitions.loadItems(cacheDir));
        }
        if (worldDir != null) {
            Map<String, CustomDefinitions.CustomItemDefinition> worldMap = new LinkedHashMap<>();
            for (CustomDefinitions.CustomItemDefinition item : CustomDefinitions.loadItems(worldDir)) {
                worldMap.put(normalizeItemId(item.id()).toString(), item);
            }
            List<CustomDefinitions.CustomItemDefinition> filtered = new ArrayList<>();
            for (CustomDefinitions.CustomItemDefinition item : items) {
                if (!worldMap.containsKey(normalizeItemId(item.id()).toString())) {
                    filtered.add(item);
                }
            }
            filtered.addAll(worldMap.values());
            return filtered;
        }
        return items;
    }

    private static List<CustomDefinitions.CustomArmorDefinition> loadMergedArmors(Path worldDir, Path cacheDir) {
        List<CustomDefinitions.CustomArmorDefinition> armors = new ArrayList<>();
        if (cacheDir != null) {
            armors.addAll(CustomDefinitions.loadArmors(cacheDir));
        }
        if (worldDir != null) {
            Map<String, CustomDefinitions.CustomArmorDefinition> worldMap = new LinkedHashMap<>();
            for (CustomDefinitions.CustomArmorDefinition a : CustomDefinitions.loadArmors(worldDir)) {
                worldMap.put(sanitizeId(a.id()), a);
            }
            List<CustomDefinitions.CustomArmorDefinition> filtered = new ArrayList<>();
            for (CustomDefinitions.CustomArmorDefinition a : armors) {
                if (!worldMap.containsKey(sanitizeId(a.id()))) {
                    filtered.add(a);
                }
            }
            filtered.addAll(worldMap.values());
            return filtered;
        }
        return armors;
    }

    private static List<CustomDefinitions.CustomBlockDefinition> loadMergedBlocks(Path worldDir, Path cacheDir) {
        List<CustomDefinitions.CustomBlockDefinition> blocks = new ArrayList<>();
        if (cacheDir != null) {
            blocks.addAll(CustomDefinitions.loadBlocks(cacheDir));
        }
        if (worldDir != null) {
            Map<String, CustomDefinitions.CustomBlockDefinition> worldMap = new LinkedHashMap<>();
            for (CustomDefinitions.CustomBlockDefinition b : CustomDefinitions.loadBlocks(worldDir)) {
                worldMap.put(sanitizeId(b.id()), b);
            }
            List<CustomDefinitions.CustomBlockDefinition> filtered = new ArrayList<>();
            for (CustomDefinitions.CustomBlockDefinition b : blocks) {
                if (!worldMap.containsKey(sanitizeId(b.id()))) {
                    filtered.add(b);
                }
            }
            filtered.addAll(worldMap.values());
            return filtered;
        }
        return blocks;
    }

    private static List<CustomDefinitions.CustomMobDefinition> loadMergedMobs(Path worldDir, Path cacheDir) {
        List<CustomDefinitions.CustomMobDefinition> mobs = new ArrayList<>();
        if (cacheDir != null) {
            mobs.addAll(CustomDefinitions.loadMobs(cacheDir));
        }
        if (worldDir != null) {
            Map<String, CustomDefinitions.CustomMobDefinition> worldMap = new LinkedHashMap<>();
            for (CustomDefinitions.CustomMobDefinition m : CustomDefinitions.loadMobs(worldDir)) {
                worldMap.put(sanitizeId(m.id), m);
            }
            List<CustomDefinitions.CustomMobDefinition> filtered = new ArrayList<>();
            for (CustomDefinitions.CustomMobDefinition m : mobs) {
                if (!worldMap.containsKey(sanitizeId(m.id))) {
                    filtered.add(m);
                }
            }
            filtered.addAll(worldMap.values());
            return filtered;
        }
        return mobs;
    }

    private static List<CustomDefinitions.CustomEffectDefinition> loadMergedEffects(Path worldDir, Path cacheDir) {
        List<CustomDefinitions.CustomEffectDefinition> effects = new ArrayList<>();
        if (cacheDir != null) {
            effects.addAll(CustomDefinitions.loadEffects(cacheDir));
        }
        if (worldDir != null) {
            Map<String, CustomDefinitions.CustomEffectDefinition> worldMap = new LinkedHashMap<>();
            for (CustomDefinitions.CustomEffectDefinition e : CustomDefinitions.loadEffects(worldDir)) {
                worldMap.put(sanitizeId(e.id()), e);
            }
            List<CustomDefinitions.CustomEffectDefinition> filtered = new ArrayList<>();
            for (CustomDefinitions.CustomEffectDefinition e : effects) {
                if (!worldMap.containsKey(sanitizeId(e.id()))) {
                    filtered.add(e);
                }
            }
            filtered.addAll(worldMap.values());
            return filtered;
        }
        return effects;
    }

    public static void saveWorldVariables(Map<String, Object> vars) {
        Path worldRoot = resolveWorldDataDir();
        if (worldRoot == null) return;

        Path variablesFile = worldRoot.resolve("variables.json");
        try (Writer writer = Files.newBufferedWriter(variablesFile, StandardCharsets.UTF_8)) {
            new GsonBuilder().setPrettyPrinting().create().toJson(vars, writer);
        } catch (IOException e) {
        }
    }

    public static Map<String, Object> loadWorldVariables() {
        Path worldRoot = resolveWorldDataDir();
        if (worldRoot == null) {
            return new LinkedHashMap<>();
        }

        Path variablesFile = worldRoot.resolve("variables.json");
        if (!Files.exists(variablesFile)) {
            return new LinkedHashMap<>();
        }

        try (Reader reader = Files.newBufferedReader(variablesFile, StandardCharsets.UTF_8)) {
            Object value = new Gson().fromJson(reader, Object.class);
            if (value instanceof Map<?, ?> map) {
                Map<String, Object> result = new LinkedHashMap<>();
                for (Map.Entry<?, ?> entry : map.entrySet()) {
                    result.put(String.valueOf(entry.getKey()), entry.getValue());
                }
                return result;
            }
        } catch (Exception e) {
            System.err.println("[Radlink] Ошибка чтения variables.json: " + e.getMessage());
        }

        return new LinkedHashMap<>();
    }

    public static CustomDefinitions.CustomScriptDefinition getScriptForElement(String elementId) {
        if (elementId == null) return null;

        CustomDefinitions.CustomScriptDefinition globalScript = getGlobalScriptForElement(elementId);
        if (globalScript != null) {
            return globalScript;
        }

        return getItemScriptForElement(elementId);
    }

    public static CustomDefinitions.CustomScriptDefinition getGlobalScriptForElement(String elementId) {
        if (elementId == null) return null;

        Path worldDataDir = resolveWorldDataDir();
        if (worldDataDir == null) return null;

        String cleanId = elementId.contains(":") ? elementId.substring(elementId.indexOf(":") + 1) : elementId;
        for (CustomDefinitions.CustomScriptDefinition script : CustomDefinitions.loadScripts(worldDataDir)) {
            if (script.id() != null && (cleanId.equalsIgnoreCase(script.id()) || elementId.equalsIgnoreCase(script.id()))) {
                return script;
            }
        }

        return null;
    }

    public static CustomDefinitions.CustomScriptDefinition getItemScriptForElement(String elementId) {
        if (elementId == null) return null;

        Path worldDataDir = resolveWorldDataDir();
        if (worldDataDir == null) return null;

        ResourceLocation normalizedElementId = normalizeItemId(elementId);
        for (CustomDefinitions.CustomItemDefinition item : CustomDefinitions.loadItems(worldDataDir)) {
            if (item.id() != null && normalizedElementId.equals(normalizeItemId(item.id()))) {
                if (item.trigger() == null) {
                    return null;
                }
                return new CustomDefinitions.CustomScriptDefinition(
                    item.id(),
                    item.trigger(),
                    item.ifCondition(),
                    item.thenActions()
                );
            }
        }

        return null;
    }

    static Path resolveWorldDataDir() {
        if (net.minecraftforge.fml.loading.FMLEnvironment.dist == net.minecraftforge.api.distmarker.Dist.CLIENT) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level != null && mc.level.getServer() != null) {
                return mc.level.getServer().getWorldPath(LevelResource.ROOT).resolve("radlink");
            }
        }

        MinecraftServer currentServer = ServerLifecycleHooks.getCurrentServer();
        if (currentServer != null) {
            return currentServer.getWorldPath(LevelResource.ROOT).resolve("radlink");
        }

        Path gameDir = FMLPaths.GAMEDIR.get();

        if (net.minecraftforge.fml.loading.FMLEnvironment.dist == net.minecraftforge.api.distmarker.Dist.CLIENT) {
            if (StartupContentPack.isRemoteTargetSelected()) {
                Path savesDir = gameDir.resolve("saves");
                if (Files.isDirectory(savesDir)) {
                    try (Stream<Path> worlds = Files.list(savesDir)) {
                        Path best = worlds.filter(Files::isDirectory)
                            .map(world -> world.resolve("radlink"))
                            .max(Comparator.comparingLong(path -> {
                                try {
                                    return Files.exists(path) ? Files.getLastModifiedTime(path).toMillis() : 0L;
                                } catch (IOException e) {
                                    return 0L;
                                }
                            }))
                            .orElse(null);
                        if (best != null && Files.exists(best)) {
                            return best;
                        }
                    } catch (IOException ignored) {
                    }
                }
                return gameDir.resolve("saves").resolve("world").resolve("radlink");
            }
        } else {
            return resolveDedicatedServerWorldDataDir();
        }
        Path savesDir = gameDir.resolve("saves");
        if (Files.isDirectory(savesDir)) {
            try (Stream<Path> worlds = Files.list(savesDir)) {
                return worlds.filter(Files::isDirectory)
                    .map(world -> world.resolve("radlink"))
                    .max(Comparator.comparingLong(path -> {
                        try {
                            return Files.exists(path) ? Files.getLastModifiedTime(path).toMillis() : 0L;
                        } catch (IOException e) {
                            return 0L;
                        }
                    }))
                    .orElseGet(() -> {
                        Path runDataPack = gameDir.resolve("run-data").resolve("radlink");
                        if (Files.isDirectory(runDataPack)) return runDataPack;
                        return gameDir.resolve("saves").resolve("world").resolve("radlink");
                    });
            } catch (IOException e) {
                Path runDataPack = gameDir.resolve("run-data").resolve("radlink");
                if (Files.isDirectory(runDataPack)) return runDataPack;
                return gameDir.resolve("saves").resolve("world").resolve("radlink");
            }
        }

        Path runDataPack = gameDir.resolve("run-data").resolve("radlink");
        if (Files.isDirectory(runDataPack)) return runDataPack;

        return gameDir.resolve("saves").resolve("world").resolve("radlink");
    }

    private static Path resolveDedicatedServerWorldDataDir() {
        Path gameDir = FMLPaths.GAMEDIR.get().toAbsolutePath().normalize();
        Path propertiesFile = gameDir.resolve("server.properties");
        String levelName = "world";

        if (Files.isRegularFile(propertiesFile)) {
            Properties properties = new Properties();
            try (InputStream input = Files.newInputStream(propertiesFile)) {
                properties.load(input);
                levelName = properties.getProperty("level-name", levelName).trim();
            } catch (IOException e) {
                System.err.println("[Radlink] Не удалось прочитать server.properties: " + e.getMessage());
            }
        }

        try {
            Path configuredWorld = Path.of(levelName);
            Path worldPath = configuredWorld.isAbsolute() ? configuredWorld : gameDir.resolve(configuredWorld);
            worldPath = worldPath.toAbsolutePath().normalize();
            if (!configuredWorld.isAbsolute() && !worldPath.startsWith(gameDir)) {
                throw new IllegalArgumentException("level-name выходит за пределы папки сервера");
            }
            return worldPath.resolve("radlink");
        } catch (IllegalArgumentException e) {
            System.err.println("[Radlink] Некорректный level-name в server.properties: " + e.getMessage());
            return gameDir.resolve("world").resolve("radlink");
        }
    }

    private static void ensureWorldAssets(Path worldRoot) {
        if (worldRoot == null) {
            LOGGER.warn("[RadLink] Skipping generated assets: no local source is available yet. On a remote server, the client must download and restart first.");
            return;
        }

        LOGGER.info("[RadLink] Preparing resource-pack directories and default models under {}.",
            worldRoot.toAbsolutePath());
        try {
            Path assetsDir = worldRoot.resolve("assets").resolve(MOD_ID);
            Path itemModelsDir = assetsDir.resolve("models").resolve("item");
            Path blockModelsDir = assetsDir.resolve("models").resolve("block");
            Path texturesItemDir = assetsDir.resolve("textures").resolve("item");
            Path texturesBlockDir = assetsDir.resolve("textures").resolve("block");
            Path texturesHorseArmorDir = assetsDir.resolve("textures").resolve("entity").resolve("horse").resolve("armor");
            Path blockStatesDir = assetsDir.resolve("blockstates");
            Path langDir = assetsDir.resolve("lang");
            Path entityModelsDir = assetsDir.resolve("models").resolve("entity");
            Path entityAnimationsDir = assetsDir.resolve("animations").resolve("entity");
            Path entityTexturesDir = assetsDir.resolve("textures").resolve("entity");

            Files.createDirectories(itemModelsDir);
            Files.createDirectories(blockModelsDir);
            Files.createDirectories(texturesItemDir);
            Files.createDirectories(texturesBlockDir);
            Files.createDirectories(texturesHorseArmorDir);
            Files.createDirectories(blockStatesDir);
            Files.createDirectories(langDir);
            Files.createDirectories(entityModelsDir);
            Files.createDirectories(entityAnimationsDir);
            Files.createDirectories(entityTexturesDir);

            if (Files.notExists(worldRoot.resolve("pack.mcmeta"))) {
                Files.writeString(worldRoot.resolve("pack.mcmeta"),
                    "{\n  \"pack\": {\n    \"pack_format\": 15,\n    \"description\": \"RadLink custom world assets\"\n  }\n}\n",
                    StandardCharsets.UTF_8);
            }

            for (CustomDefinitions.CustomItemDefinition item : CustomDefinitions.loadItems(worldRoot)) {
                ResourceLocation itemLocation = normalizeItemId(item.id());
                String itemId = itemLocation.getPath();
                Path itemNamespaceDir = worldRoot.resolve("assets").resolve(itemLocation.getNamespace());
                Path itemModelsPath = itemNamespaceDir.resolve("models").resolve("item");
                Path itemTexturesPath = itemNamespaceDir.resolve("textures").resolve("item");
                Files.createDirectories(itemModelsPath);
                Files.createDirectories(itemTexturesPath);
                Path modelPath = itemModelsPath.resolve(itemId + ".json");
                if (Files.notExists(modelPath)) {
                    if ((item.texture() == null || item.texture().isBlank())
                        && Files.notExists(itemTexturesPath.resolve(itemId + ".png"))) {
                        LOGGER.warn("[RadLink] No texture file for item '{}'; generated model will use minecraft:item/diamond. Expected {}.",
                            itemLocation, itemTexturesPath.resolve(itemId + ".png").toAbsolutePath());
                    }
                    String textureRef = item.texture() != null && !item.texture().isBlank()
                        ? item.texture()
                        : (Files.exists(itemTexturesPath.resolve(itemId + ".png"))
                            ? itemLocation.getNamespace() + ":item/" + itemId
                            : "minecraft:item/diamond");
                    Files.writeString(modelPath,
                        "{\n  \"parent\": \"minecraft:item/generated\",\n  \"textures\": {\n    \"layer0\": \"" + textureRef + "\"\n  }\n}\n",
                        StandardCharsets.UTF_8);
                }
            }

            for (CustomDefinitions.CustomArmorDefinition armor : CustomDefinitions.loadArmors(worldRoot)) {
                String armorId = sanitizeId(armor.id());
                Path modelPath = itemModelsDir.resolve(armorId + ".json");
                if (Files.notExists(modelPath)) {
                    String providedRef = armor.texture();
                    String textureRef = (providedRef != null && !providedRef.isBlank())
                        ? (providedRef.contains(":") ? providedRef : MOD_ID + ":item/" + providedRef)
                        : (Files.exists(texturesItemDir.resolve(armorId + ".png")) ? "radlink:item/" + armorId : "minecraft:item/diamond_helmet");

                    Files.writeString(modelPath,
                        "{\n  \"parent\": \"minecraft:item/generated\",\n  \"textures\": {\n    \"layer0\": \"" + textureRef + "\"\n  }\n}\n",
                        StandardCharsets.UTF_8);
                }
            }

            for (CustomDefinitions.CustomMobDefinition mob : CustomDefinitions.loadMobs(worldRoot)) {
                if (mob.id == null || !mob.spawnEgg) {
                    continue;
                }
                String mobId = sanitizeId(mob.id);
                Path modelPath = itemModelsDir.resolve(mobId + "_spawn_egg.json");
                if (Files.notExists(modelPath)) {
                    Files.writeString(modelPath,
                        "{\n  \"parent\": \"minecraft:item/template_spawn_egg\"\n}\n",
                        StandardCharsets.UTF_8);
                }
            }

            for (CustomDefinitions.CustomBlockDefinition block : CustomDefinitions.loadBlocks(worldRoot)) {
                String blockId = sanitizeId(block.id());
                boolean isDirectional = block.directional();
                if (block.isCrop()) {
                    int stages = block.cropStages();
                    for (int age = 0; age < stages; age++) {
                        Path stageTexture = texturesBlockDir.resolve(blockId + "_stage" + age + ".png");
                        if (Files.notExists(stageTexture)) {
                            LOGGER.warn("[RadLink] Missing crop stage texture for '{}': {}",
                                blockId, stageTexture.toAbsolutePath());
                        }
                    }
                } else if (isDirectional) {
                    for (String suffix : List.of("_front", "_back", "_side", "_top")) {
                        Path texturePath = texturesBlockDir.resolve(blockId + suffix + ".png");
                        if (Files.notExists(texturePath)) {
                            LOGGER.warn("[RadLink] Missing directional block texture for '{}': {}",
                                blockId, texturePath.toAbsolutePath());
                        }
                    }
                } else if (Files.notExists(texturesBlockDir.resolve(blockId + ".png"))) {
                    LOGGER.warn("[RadLink] No texture file for block '{}'; generated model will use minecraft:block/diamond_block. Expected {}.",
                        blockId, texturesBlockDir.resolve(blockId + ".png").toAbsolutePath());
                }
            }

            Path dataBlockLootTablesDir = worldRoot.resolve("data").resolve(MOD_ID)
                .resolve("loot_tables").resolve("blocks");
            Files.createDirectories(dataBlockLootTablesDir);
            for (CustomDefinitions.CustomBlockDefinition block : CustomDefinitions.loadBlocks(worldRoot)) {
                if (!block.isCrop()) {
                    continue;
                }
                String blockId = sanitizeId(block.id());
                Path lootTable = dataBlockLootTablesDir.resolve(blockId + ".json");
                if (Files.notExists(lootTable) || isGeneratedCropLootTable(lootTable, blockId)) {
                    String harvestItem = getCropHarvestItem(block.harvestItem()).toString();
                    String lootJson = "{\n" +
                        "  \"type\": \"minecraft:block\",\n" +
                        "  \"pools\": [\n" +
                        "    {\n" +
                        "      \"rolls\": 1,\n" +
                        "      \"entries\": [{ \"type\": \"minecraft:item\", \"name\": \"" + harvestItem + "\" }],\n" +
                        "      \"conditions\": [{\n" +
                        "        \"condition\": \"minecraft:block_state_property\",\n" +
                        "        \"block\": \"" + MOD_ID + ":" + blockId + "\",\n" +
                        "        \"properties\": { \"age\": \"" + (block.cropStages() - 1) + "\", \"part\": \"0\" }\n" +
                        "      }]\n" +
                        "    },\n" +
                        "    {\n" +
                        "      \"rolls\": 1,\n" +
                        "      \"entries\": [{ \"type\": \"minecraft:item\", \"name\": \"" + MOD_ID + ":" + blockId + "\" }],\n" +
                        "      \"conditions\": [{\n" +
                        "        \"condition\": \"minecraft:block_state_property\",\n" +
                        "        \"block\": \"" + MOD_ID + ":" + blockId + "\",\n" +
                        "        \"properties\": { \"part\": \"0\" }\n" +
                        "      }]\n" +
                        "    }\n" +
                        "  ]\n" +
                        "}\n";
                    Files.writeString(lootTable, lootJson, StandardCharsets.UTF_8);
                }
            }

            Path dataRecipesDir = worldRoot.resolve("data").resolve(MOD_ID).resolve("recipes");
            Files.createDirectories(dataRecipesDir);

            for (CustomDefinitions.CustomItemDefinition item : CustomDefinitions.loadItems(worldRoot)) {
                ResourceLocation itemLocation = normalizeItemId(item.id());
                String recipeId = itemLocation.getNamespace().equals(MOD_ID)
                    ? itemLocation.getPath()
                    : itemLocation.getNamespace() + "_" + itemLocation.getPath();
                Path recipePath = dataRecipesDir.resolve(recipeId + ".json");
                if (Files.notExists(recipePath)) {
                    String recipeJson = "{\n" +
                        "  \"type\": \"minecraft:crafting_shapeless\",\n" +
                        "  \"ingredients\": [ { \"item\": \"minecraft:diamond\" } ],\n" +
                        "  \"result\": { \"item\": \"" + itemLocation + "\", \"count\": 1 }\n" +
                        "}\n";
                    Files.writeString(recipePath, recipeJson, StandardCharsets.UTF_8);
                }
            }

            for (CustomDefinitions.CustomArmorDefinition armor : CustomDefinitions.loadArmors(worldRoot)) {
                String armorId = sanitizeId(armor.id());
                Path recipePath = dataRecipesDir.resolve(armorId + ".json");
                if (Files.notExists(recipePath)) {
                    String recipeJson = "{\n" +
                        "  \"type\": \"minecraft:crafting_shapeless\",\n" +
                        "  \"ingredients\": [ { \"item\": \"minecraft:diamond\" } ],\n" +
                        "  \"result\": { \"item\": \"" + MOD_ID + ":" + armorId + "\", \"count\": 1 }\n" +
                        "}\n";
                    Files.writeString(recipePath, recipeJson, StandardCharsets.UTF_8);
                }
            }

            long assetFileCount;
            try (var files = Files.walk(assetsDir)) {
                assetFileCount = files.filter(Files::isRegularFile).count();
            }
            LOGGER.info("[RadLink] Resource preparation complete: {} files under assets/radlink; item models={}, block models={}, blockstates={}, textures(item/block)={}/{}.",
                assetFileCount, countFiles(itemModelsDir), countFiles(blockModelsDir), countFiles(blockStatesDir),
                countFiles(texturesItemDir), countFiles(texturesBlockDir));
        } catch (IOException e) {
            LOGGER.error("[RadLink] Failed to initialize world assets for {}", worldRoot.toAbsolutePath(), e);
            throw new IllegalStateException("Failed to initialize world assets for " + worldRoot, e);
        }
    }

    private static long countFiles(Path directory) throws IOException {
        try (var files = Files.walk(directory)) {
            return files.filter(Files::isRegularFile).count();
        }
    }

    @Mod.EventBusSubscriber(modid = MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static class WorldPackRegistration {
        @SubscribeEvent
        public static void addWorldResourcePack(AddPackFindersEvent event) {
            Path worldRoot = resolveWorldDataDir();
            Path cacheRoot = event.getPackType() == PackType.CLIENT_RESOURCES
                ? StartupContentPack.getDownloadedDirectory()
                : null;
            LOGGER.info("[RadLink] Resource-pack discovery started: type={}, world={}, cache={}.",
                event.getPackType(),
                worldRoot == null ? "<none>" : worldRoot.toAbsolutePath(),
                cacheRoot == null ? "<none>" : cacheRoot.toAbsolutePath());

            Path primaryRoot = worldRoot != null ? worldRoot : cacheRoot;
            if (primaryRoot == null) {
                LOGGER.warn("[RadLink] No resource-pack directory found for type={}.", event.getPackType());
                return;
            }

            boolean hasAssets = Files.isDirectory(primaryRoot.resolve("assets").resolve(MOD_ID));
            boolean hasData = Files.isDirectory(primaryRoot.resolve("data").resolve(MOD_ID));
            LOGGER.info("[RadLink] Resource-pack source check: assets/radlink={}, data/radlink={}.", hasAssets, hasData);
            if (!hasAssets && !hasData) {
                LOGGER.warn("[RadLink] Selected directory does not contain assets/radlink or data/radlink: {}",
                    primaryRoot.toAbsolutePath());
                return;
            }

            PackType requested = event.getPackType();

            if (requested == PackType.CLIENT_RESOURCES && !hasAssets) {
                LOGGER.warn("[RadLink] Client resource pack not registered: assets/radlink is missing from {}.",
                    primaryRoot.toAbsolutePath());
                return;
            }
            if (requested == PackType.SERVER_DATA && !hasData) {
                LOGGER.info("[RadLink] No RadLink server-data pack for {}.", primaryRoot.toAbsolutePath());
                return;
            }

            event.addRepositorySource(packConsumer -> {
                if (cacheRoot != null && worldRoot != null) {
                    LOGGER.info("[RadLink] Registering both world and cache packs; world takes precedence.");
                    PathPackResources cachePack = new PathPackResources("radlink_cache_pack", false, cacheRoot);
                    Pack.ResourcesSupplier cacheSupplier = new Pack.ResourcesSupplier() {
                        @Override
                        public PackResources openPrimary(String path) {
                            return cachePack;
                        }
                        @Override
                        public PackResources openFull(String path, Pack.Info info) {
                            return cachePack;
                        }
                    };
                    Pack.Info cacheInfo = new Pack.Info(
                        Component.literal("RadLink Server Cache"),
                        PackCompatibility.COMPATIBLE,
                        FeatureFlagSet.of(),
                        List.of(),
                        false
                    );
                    Pack cacheP = Pack.create("radlink_cache_pack", Component.literal("RadLink Server Cache"),
                        requested == PackType.CLIENT_RESOURCES, cacheSupplier, cacheInfo,
                        Pack.Position.BOTTOM, false, PackSource.DEFAULT);
                    if (cacheP != null) {
                        packConsumer.accept(cacheP);
                        LOGGER.info("[RadLink] Resource pack 'radlink_cache_pack' added at BOTTOM for type={}.", requested);
                    }
                }

                PathPackResources worldPack = new PathPackResources("radlink_world_pack", false, primaryRoot);
                Pack.ResourcesSupplier supplier = new Pack.ResourcesSupplier() {
                    @Override
                    public PackResources openPrimary(String path) {
                        return worldPack;
                    }

                    @Override
                    public PackResources openFull(String path, Pack.Info info) {
                        return worldPack;
                    }
                };

                Pack.Info info = new Pack.Info(
                    Component.literal("RadLink World Resources"),
                    PackCompatibility.COMPATIBLE,
                    FeatureFlagSet.of(),
                    List.of(),
                    false
                );

                Pack pack = Pack.create("radlink_world_pack", Component.literal("RadLink World Resources"),
                    requested == PackType.CLIENT_RESOURCES, supplier, info, Pack.Position.TOP, false, PackSource.DEFAULT);
                if (pack != null) {
                    packConsumer.accept(pack);
                    LOGGER.info("[RadLink] Resource pack 'radlink_world_pack' added at TOP for type={}.", requested);
                } else {
                    LOGGER.error("[RadLink] Minecraft rejected creation of 'radlink_world_pack' for type={}.", requested);
                }
            });
        }
    }

    @Mod.EventBusSubscriber(modid = MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static class ClientModelDiagnostics {
        @SubscribeEvent
        public static void onModelBakeCompleted(ModelEvent.BakingCompleted event) {
            Path worldRoot = StartupContentPack.getDownloadedDirectory();
            if (worldRoot == null && !StartupContentPack.isRemoteTargetSelected()) {
                worldRoot = resolveWorldDataDir();
            }

            long radlinkModelCount = event.getModels().keySet().stream()
                .filter(location -> MOD_ID.equals(location.getNamespace()))
                .count();
            LOGGER.info("[RadLink] Client model bake completed: total baked models={}, RadLink model entries={}, resource source={}.",
                event.getModels().size(), radlinkModelCount,
                worldRoot == null ? "<none>" : worldRoot.toAbsolutePath());

            if (worldRoot == null) {
                LOGGER.error("[RadLink] Cannot validate custom model and texture resources: no client content directory was selected.");
                return;
            }

            ResourceManager resources = Minecraft.getInstance().getResourceManager();
            List<String> activePacks = resources.listPacks()
                .map(PackResources::packId)
                .toList();
            boolean radlinkPackActive = activePacks.contains("radlink_world_pack");
            LOGGER.info("[RadLink] Client active resource packs: {}; RadLink resource pack active={}.",
                activePacks, radlinkPackActive);
            if (!radlinkPackActive) {
                LOGGER.error("[RadLink] The RadLink resource pack is not active in the client resource manager.");
            }
            for (CustomDefinitions.CustomItemDefinition item : CustomDefinitions.loadItems(worldRoot)) {
                ResourceLocation itemLocation = normalizeItemId(item.id());
                String itemId = itemLocation.getPath();
                logResourcePresence(resources,
                    new ResourceLocation(itemLocation.getNamespace(), "models/item/" + itemId + ".json"),
                    "item model for '" + itemLocation + "'");
                if (item.texture() != null && !item.texture().isBlank()) {
                    logTextureReference(resources, item.texture(), "item '" + itemLocation + "'");
                } else {
                    logOptionalResourcePresence(resources,
                        new ResourceLocation(itemLocation.getNamespace(), "textures/item/" + itemId + ".png"),
                        "default item texture for '" + itemLocation + "'");
                }
            }
            for (CustomDefinitions.CustomBlockDefinition block : CustomDefinitions.loadBlocks(worldRoot)) {
                String blockId = sanitizeId(block.id());
                logResourcePresence(resources, new ResourceLocation(MOD_ID, "blockstates/" + blockId + ".json"),
                    "blockstate for '" + blockId + "'");
                logResourcePresence(resources, new ResourceLocation(MOD_ID, "models/block/" + blockId + ".json"),
                    "block model for '" + blockId + "'");
                if (block.directional()) {
                    for (String suffix : List.of("_front", "_back", "_side", "_top")) {
                        logResourcePresence(resources,
                            new ResourceLocation(MOD_ID, "textures/block/" + blockId + suffix + ".png"),
                            "directional block texture for '" + blockId + "'");
                    }
                } else {
                    logOptionalResourcePresence(resources, new ResourceLocation(MOD_ID, "textures/block/" + blockId + ".png"),
                        "default block texture for '" + blockId + "'");
                }
            }
            for (CustomDefinitions.CustomMobDefinition mob : CustomMobRegistry.getDefinitions().values()) {
                String mobId = sanitizeId(mob.id);
                Path modelFile = worldRoot.resolve("assets").resolve(MOD_ID).resolve("models")
                    .resolve("entity").resolve(mobId + ".json");
                Path animationFile = worldRoot.resolve("assets").resolve(MOD_ID).resolve("animations")
                    .resolve("entity").resolve(mobId + ".json");
                LOGGER.info("[RadLink] Client custom mob model {}: {}; animation file {}: {}.",
                    Files.isRegularFile(modelFile) ? "found" : "MISSING", modelFile.toAbsolutePath(),
                    Files.isRegularFile(animationFile) ? "found" : "not present (optional)", animationFile.toAbsolutePath());
                logResourcePresence(resources, CustomMobRendering.textureLocation(mob),
                    "texture for custom mob '" + mobId + "'");
            }
        }

        private static void logTextureReference(ResourceManager resources, String texture, String description) {
            try {
                String[] parts = texture.split(":", 2);
                String namespace = parts.length == 2 ? parts[0] : MOD_ID;
                String path = parts.length == 2 ? parts[1] : parts[0];
                ResourceLocation textureLocation = new ResourceLocation(namespace, "textures/" + path + ".png");
                logResourcePresence(resources, textureLocation, "texture for " + description);
            } catch (RuntimeException exception) {
                LOGGER.error("[RadLink] Invalid texture resource location '{}' for {}.", texture, description, exception);
            }
        }

        private static void logResourcePresence(ResourceManager resources, ResourceLocation location, String description) {
            if (resources.getResource(location).isPresent()) {
                LOGGER.info("[RadLink] Client resource found: {} ({})", location, description);
            } else {
                LOGGER.error("[RadLink] Client resource MISSING: {} ({})", location, description);
            }
        }

        private static void logOptionalResourcePresence(ResourceManager resources, ResourceLocation location, String description) {
            if (resources.getResource(location).isPresent()) {
                LOGGER.info("[RadLink] Optional client resource is available: {} ({})", location, description);
            } else {
                LOGGER.warn("[RadLink] Optional client resource not found: {} ({}); generated defaults may use a vanilla texture.",
                    location, description);
            }
        }
    }

    private static String sanitizeId(String id) {
        return id.trim().toLowerCase(Locale.ROOT).replace(' ', '_').replaceAll("[^a-z0-9_]", "");
    }

    private static ResourceLocation normalizeItemId(String id) {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("Custom item id cannot be blank.");
        }

        String normalized = id.trim().toLowerCase(Locale.ROOT).replace(' ', '_');
        int separator = normalized.indexOf(':');
        if (separator < 0) {
            return new ResourceLocation(MOD_ID, sanitizeId(normalized));
        }
        if (separator != normalized.lastIndexOf(':')) {
            throw new IllegalArgumentException("Custom item id must contain at most one ':' separator: " + id);
        }

        String namespace = normalized.substring(0, separator).replaceAll("[^a-z0-9_.-]", "");
        String path = sanitizeId(normalized.substring(separator + 1));
        if (namespace.isEmpty() || path.isEmpty()) {
            throw new IllegalArgumentException("Custom item id must have a namespace and item name: " + id);
        }
        return new ResourceLocation(namespace, path);
    }

    static String itemTranslationKey(String id) {
        ResourceLocation location = id != null && id.contains(":")
            ? ResourceLocation.tryParse(id)
            : null;
        if (location == null) {
            location = new ResourceLocation(MOD_ID, sanitizeId(id));
        }
        return "item." + location.getNamespace() + "." + location.getPath().replace('/', '.');
    }

    private static ResourceLocation getCropHarvestItem(String itemId) {
        if (itemId == null || itemId.isBlank()) {
            return null;
        }
        String normalized = itemId.contains(":")
            ? itemId
            : MOD_ID + ":" + sanitizeId(itemId);
        return ResourceLocation.tryParse(normalized);
    }

    private static ResourceLocation getCropPlantingBlock(String blockId) {
        if (blockId == null || blockId.isBlank()) {
            return new ResourceLocation("minecraft", "farmland");
        }
        String normalized = blockId.contains(":") ? blockId : "minecraft:" + blockId;
        return ResourceLocation.tryParse(normalized);
    }

    private static boolean isGeneratedCropLootTable(Path file, String blockId) throws IOException {
        JsonElement rootElement;
        try {
            rootElement = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8));
        } catch (JsonParseException e) {
            return false;
        }
        if (!rootElement.isJsonObject()) {
            return false;
        }
        JsonObject root = rootElement.getAsJsonObject();
        if (root.size() != 2 || !root.has("type")
            || !root.get("type").isJsonPrimitive()
            || !"minecraft:block".equals(root.get("type").getAsString())
            || !root.has("pools") || !root.get("pools").isJsonArray()) {
            return false;
        }
        JsonArray pools = root.getAsJsonArray("pools");
        String blockName = MOD_ID + ":" + blockId;
        if (pools.size() != 2 || !isCropLootPool(pools.get(0), blockName, true)
            || !isCropLootPool(pools.get(1), blockName, false)) {
            return false;
        }
        return true;
    }

    private static boolean isCropLootPool(JsonElement element, String blockName, boolean harvestPool) {
        if (!element.isJsonObject()) {
            return false;
        }
        JsonObject pool = element.getAsJsonObject();
        if (!pool.has("rolls") || !pool.get("rolls").isJsonPrimitive()
            || !pool.getAsJsonPrimitive("rolls").isNumber() || pool.get("rolls").getAsInt() != 1
            || !pool.has("entries") || !pool.get("entries").isJsonArray()
            || pool.getAsJsonArray("entries").size() != 1) {
            return false;
        }
        JsonElement entryElement = pool.getAsJsonArray("entries").get(0);
        if (!entryElement.isJsonObject()) {
            return false;
        }
        JsonObject entry = entryElement.getAsJsonObject();
        if (entry.size() != 2 || !entry.has("type") || !entry.get("type").isJsonPrimitive()
            || !entry.has("name") || !entry.get("name").isJsonPrimitive()
            || !"minecraft:item".equals(entry.get("type").getAsString())) {
            return false;
        }
        if (!harvestPool && !blockName.equals(entry.get("name").getAsString())) {
            return false;
        }
        if (harvestPool) {
            if (pool.size() != 3 || !pool.has("conditions")
                || !pool.get("conditions").isJsonArray()
                || pool.getAsJsonArray("conditions").size() != 1) {
                return false;
            }
            JsonElement conditionElement = pool.getAsJsonArray("conditions").get(0);
            if (!conditionElement.isJsonObject()) {
                return false;
            }
            JsonObject condition = conditionElement.getAsJsonObject();
            if (!condition.has("condition") || !condition.get("condition").isJsonPrimitive()
                || !condition.has("block") || !condition.get("block").isJsonPrimitive()
                || !blockName.equals(condition.get("block").getAsString())
                || !"minecraft:block_state_property".equals(condition.get("condition").getAsString())
                || !condition.has("properties") || !condition.get("properties").isJsonObject()) {
                return false;
            }
            JsonObject properties = condition.getAsJsonObject("properties");
            return properties.has("age")
                && (properties.size() == 1
                    || (properties.size() == 2 && properties.has("part") && properties.get("part").isJsonPrimitive()
                        && "0".equals(properties.get("part").getAsString())));
        }
        if (pool.size() == 2 && !pool.has("conditions")) {
            return true;
        }
        if (pool.size() != 3 || !pool.has("conditions")
            || !pool.get("conditions").isJsonArray()
            || pool.getAsJsonArray("conditions").size() != 1) {
            return false;
        }
        JsonElement conditionElement = pool.getAsJsonArray("conditions").get(0);
        if (!conditionElement.isJsonObject()) {
            return false;
        }
        JsonObject condition = conditionElement.getAsJsonObject();
        return condition.has("condition") && condition.get("condition").isJsonPrimitive()
            && condition.has("block") && condition.get("block").isJsonPrimitive()
            && blockName.equals(condition.get("block").getAsString())
            && "minecraft:block_state_property".equals(condition.get("condition").getAsString())
            && condition.has("properties") && condition.get("properties").isJsonObject()
            && condition.getAsJsonObject("properties").size() == 1
            && condition.getAsJsonObject("properties").has("part")
            && condition.getAsJsonObject("properties").get("part").isJsonPrimitive()
            && "0".equals(condition.getAsJsonObject("properties").get("part").getAsString());
    }

    private static Item createCustomItem(String itemId, CustomDefinitions.CustomItemDefinition definition) {
        String slot = definition.slot();
        if (slot == null || slot.isBlank()) {
            Item.Properties properties = new Item.Properties().stacksTo(definition.maxStackSizeOrDefault());
            String itemType = definition.itemType();
            boolean food = itemType != null && "food".equalsIgnoreCase(itemType.trim());
            boolean projectile = itemType != null && "projectile".equalsIgnoreCase(itemType.trim());
            boolean isTool = false;
            String[] toolTypes = {"hoe", "hoeitem", "pickaxe", "pickaxeitem", "shovel", "shovelitem", "axe", "axeitem", "sword", "sworditem"};
            if (itemType != null && !itemType.isBlank()) {
                String normalized = itemType.trim().toLowerCase();
                for (String toolType : toolTypes) {
                    if (toolType.equals(normalized)) {
                        isTool = true;
                        break;
                    }
                }
            }
            com.google.gson.JsonElement eatDurationElem = definition.eatDuration();
            int eatDurationTicks = ScriptEngine.parseTimeWithUnit(eatDurationElem);
            if (itemType != null && !itemType.isBlank()) {
                if (!food && !projectile && !isTool) {
                    throw new IllegalArgumentException("Unsupported item_type '" + itemType
                        + "' for item '" + itemId + "'. Supported values: food, projectile, hoe, pickaxe, shovel, axe, sword.");
                }

                if (food && eatDurationElem != null && eatDurationTicks <= 0) {
                    throw new IllegalArgumentException("eat_duration must be positive for food item '" + itemId + "'.");
                }

                if (food) {
                    int nutrition = definition.nutrition() > 0 ? definition.nutrition() : 4;
                    float saturation = definition.saturation() == null ? 0.3F : definition.saturation();
                    properties.food(new FoodProperties.Builder()
                        .nutrition(nutrition)
                        .saturationMod(saturation)
                        .build());
                }

                if (isTool) {
                    return CustomToolItem.createTool(
                        itemId, itemType, definition.toolTier(), definition.toolSpeed(),
                        definition.toolAttackDamage(), definition.hoeBlock(), definition.hoeReplacement(),
                        properties, definition.trigger(), definition.ifCondition(), definition.lore()
                    );
                }
            }

            return new CustomItem(itemId, properties, food, projectile, eatDurationTicks, definition.trigger(),
                definition.ifCondition(), definition.lore());
        }
        if (isHorseArmorSlot(slot)) {
            return new CustomHorseArmorItem(itemId, definition.protection(), definition.maxStackSizeOrDefault(),
                definition.horseTexture(), definition.lore());
        }
        return new CustomArmorItem(itemId, createArmorMaterial(definition.material(), definition.durability(), definition.defense()),
            parseArmorType(slot), definition.maxStackSizeOrDefault(), definition.texture(), definition.lore());
    }

    private static boolean isHorseArmorSlot(String slot) {
        if (slot == null) return false;
        String normalized = slot.trim().toLowerCase();
        return normalized.equals("horse") || normalized.equals("horse_armor") || normalized.equals("horsearmor");
    }

    private static ArmorItem.Type parseArmorType(String slot) {
        if (slot == null || slot.isBlank()) {
            return ArmorItem.Type.HELMET;
        }
        switch (slot.trim().toLowerCase()) {
            case "head":
            case "helmet":
                return ArmorItem.Type.HELMET;
            case "chest":
            case "chestplate":
                return ArmorItem.Type.CHESTPLATE;
            case "legs":
            case "leg":
            case "leggings":
                return ArmorItem.Type.LEGGINGS;
            case "feet":
            case "foot":
            case "boots":
                return ArmorItem.Type.BOOTS;
            default:
                throw new IllegalArgumentException("Unsupported custom armor slot: " + slot
                    + ". Use head, chest, legs, feet, or horse.");
        }
    }

    private static net.minecraft.world.item.ArmorMaterial createArmorMaterial(String material, int durability, Integer defense) {
        ArmorMaterials base = parseArmorMaterial(material);
        if (durability <= 0 && defense == null) return base;
        return new CustomArmorMaterial(base, durability, defense);
    }

    private static ArmorMaterials parseArmorMaterial(String material) {
        if (material == null) return ArmorMaterials.LEATHER;
        switch (material.toLowerCase()) {
            case "leather":
                return ArmorMaterials.LEATHER;
            case "iron":
                return ArmorMaterials.IRON;
            case "chain":
            case "chainmail":
                return ArmorMaterials.CHAIN;
            case "gold":
            case "golden":
                return ArmorMaterials.GOLD;
            case "diamond":
                return ArmorMaterials.DIAMOND;
            case "netherite":
                return ArmorMaterials.NETHERITE;
            default:
                try {
                    return ArmorMaterials.valueOf(material.toUpperCase());
                } catch (Exception e) {
                    return ArmorMaterials.LEATHER;
                }
        }
    }
}