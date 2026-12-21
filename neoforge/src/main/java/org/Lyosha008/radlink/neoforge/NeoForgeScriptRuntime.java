package org.Lyosha008.radlink.neoforge;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.reflect.TypeToken;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.item.ItemTossEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.TickEvent;
import org.Lyosha008.radlink.CustomDefinitions;
import org.Lyosha008.radlink.MobPathController;
import org.Lyosha008.radlink.RadlinkConfigValidator;
import org.Lyosha008.radlink.ScriptEngine;
import org.Lyosha008.radlink.ScriptRuntimeServices;
import org.Lyosha008.radlink.TeleportScheduler;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

final class NeoForgeScriptRuntime {
    private record BlockClick(long tick, InteractionHand hand, ItemStack stack) {
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Type VARIABLE_MAP_TYPE = new TypeToken<Map<String, Object>>() { }.getType();
    private static final Map<ServerPlayer, BlockClick> BLOCK_CLICKS = new WeakHashMap<>();
    private static MinecraftServer server;
    private static Path worldDataDirectory;
    private static int normalTickCounter;
    private static int ultraTickCounter;
    private static int ultimateTickCounter;

    private NeoForgeScriptRuntime() {
    }

    static void install() {
        ScriptRuntimeServices.install(new ScriptRuntimeServices.Adapter() {
            @Override
            public Path worldDataDirectory() {
                return worldDataDirectory;
            }

            @Override
            public Map<String, Object> loadWorldVariables() {
                JsonObject variables = readVariablesFile();
                Map<String, Object> result = GSON.fromJson(variables, VARIABLE_MAP_TYPE);
                if (result == null) return new HashMap<>();
                result.remove("functions");
                return result;
            }

            @Override
            public void saveWorldVariables(Map<String, Object> variables) {
                JsonObject root = new JsonObject();
                variables.forEach((key, value) -> root.add(key, GSON.toJsonTree(value)));
                JsonObject functions = readVariablesFile().getAsJsonObject("functions");
                if (functions != null) root.add("functions", functions);
                Path file = variablesFile();
                if (file == null) return;
                try {
                    Files.createDirectories(file.getParent());
                    try (Writer writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
                        GSON.toJson(root, writer);
                    }
                } catch (IOException exception) {
                    throw new IllegalStateException("Failed to save RadLink variables to " + file, exception);
                }
            }

            @Override
            public JsonObject loadWorldFunctions() {
                JsonElement functions = readVariablesFile().get("functions");
                return functions != null && functions.isJsonObject() ? functions.getAsJsonObject() : new JsonObject();
            }

            @Override
            public MinecraftServer currentServer() {
                return server;
            }

            @Override
            public ScriptRuntimeServices.EnergySnapshot itemEnergy(ItemStack stack) {
                org.Lyosha008.radlink.RadlinkEnergyStorage energy = NeoForgeItemEnergyCapabilities.getEnergy(stack);
                return energy == null ? null : new ScriptRuntimeServices.EnergySnapshot(
                    energy.energyStored(), energy.maxEnergyStored(), energy.energyType().name());
            }

            @Override
            public void grantPrivilege(java.util.UUID playerId, String privilege) {
                NeoForgePrivilegeHandler.grantPrivilege(playerId, privilege);
            }

            @Override
            public void revokePrivilege(java.util.UUID playerId, String privilege) {
                NeoForgePrivilegeHandler.revokePrivilege(playerId, privilege);
            }

            @Override
            public void startMobPath(net.minecraft.world.entity.Mob mob, JsonObject settings) {
                MobPathController.start(mob, settings, true,
                    (target, goal) -> target.goalSelector.addGoal(-1, goal));
            }

            @Override
            public void scheduleReturn(java.util.UUID entityId, net.minecraft.resources.ResourceKey<Level> dimension,
                                       double x, double y, double z, float yaw, float pitch, int ticks) {
                TeleportScheduler.scheduleReturn(entityId, dimension, x, y, z, yaw, pitch, ticks);
            }
        });
    }

    static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        server = event.getServer();
        worldDataDirectory = server.getWorldPath(LevelResource.ROOT).resolve("radlink");
        TeleportScheduler.onServerTick(server);
        MobPathController.tick();
        for (ServerLevel level : server.getAllLevels()) {
            ScriptEngine.processPendingActionQueues(level);
        }
        ScriptEngine.processWhileLoops(server);

        normalTickCounter++;
        ultraTickCounter++;
        ultimateTickCounter++;
        boolean runNormal = normalTickCounter >= 20;
        boolean runUltra = ultraTickCounter >= 2;
        boolean runUltimate = ultimateTickCounter >= 3;
        if (runNormal) normalTickCounter = 0;
        if (runUltra) ultraTickCounter = 0;
        if (runUltimate) ultimateTickCounter = 0;

        List<CustomDefinitions.CustomScriptDefinition> scripts = CustomDefinitions.loadScripts(worldDataDirectory);
        List<CustomDefinitions.CustomScriptDefinition> customScripts = CustomDefinitions.loadCustomScripts(worldDataDirectory);
        for (ServerLevel level : server.getAllLevels()) {
            runTickScripts(level, scripts, customScripts, runNormal, runUltra, runUltimate);
        }
    }

    static void onEntityJoinLevel(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || !(event.getEntity() instanceof LightningBolt)
            || !(event.getLevel() instanceof ServerLevel level)) return;
        Path worldRoot = level.getServer().getWorldPath(LevelResource.ROOT).resolve("radlink");
        for (CustomDefinitions.CustomScriptDefinition script : CustomDefinitions.loadScripts(worldRoot)) {
            if (script.getSuperLevel() > 0 && !isTimeScript(script)) {
                ScriptEngine.processWorldTick(level, script, false);
            }
        }
    }

    private static boolean isTimeScript(CustomDefinitions.CustomScriptDefinition script) {
        return script.ifCondition() != null
            && script.ifCondition().has("who")
            && "time".equalsIgnoreCase(script.ifCondition().get("who").getAsString());
    }

    private static void runTickScripts(ServerLevel level,
                                       List<CustomDefinitions.CustomScriptDefinition> scripts,
                                       List<CustomDefinitions.CustomScriptDefinition> customScripts,
                                       boolean runNormal, boolean runUltra, boolean runUltimate) {
        for (CustomDefinitions.CustomScriptDefinition script : scripts) {
            if (shouldRun(script.getSuperLevel(), runNormal, runUltra, runUltimate)) {
                ScriptEngine.processWorldTick(level, script, false);
            }
        }
        for (CustomDefinitions.CustomScriptDefinition script : customScripts) {
            if (shouldRun(script.getSuperLevel(), runNormal, runUltra, runUltimate)) {
                ScriptEngine.processWorldTick(level, script, true);
            }
        }
    }

    private static boolean shouldRun(int level, boolean runNormal, boolean runUltra, boolean runUltimate) {
        return switch (level) {
            case 0 -> runNormal;
            case 1 -> true;
            case 2 -> runUltra;
            case 3 -> runUltimate;
            default -> false;
        };
    }

    static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (event.isCanceled() || !(event.getEntity() instanceof ServerPlayer player)) return;
        if (NeoForgeArmInteractionHandler.shouldBlockAction(player)) return;
        ItemStack stack = event.getItemStack();
        BLOCK_CLICKS.put(player, new BlockClick(player.serverLevel().getGameTime(), event.getHand(), stack.copy()));
        dispatchItemTrigger(player, stack, event.getPos(), "right_click_block");
    }

    static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (event.isCanceled() || !(event.getEntity() instanceof ServerPlayer player)) return;
        if (NeoForgeArmInteractionHandler.shouldBlockAction(player)) return;
        BlockClick blockClick = BLOCK_CLICKS.get(player);
        if (blockClick != null && blockClick.tick() == player.serverLevel().getGameTime()
            && blockClick.hand() == event.getHand() && ItemStack.isSameItemSameTags(blockClick.stack(), event.getItemStack())) {
            BLOCK_CLICKS.remove(player);
            return;
        }
        dispatchItemTrigger(player, event.getItemStack(), player.blockPosition(), "right_click");
    }

    static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            updateWorldDirectory(player.server);
            notifyConfigErrors(player);
            NeoForgePrivilegeHandler.onPlayerLogin(player);
            NeoForgeContentSync.beginSync(player.connection.connection,
                player.server.getWorldPath(LevelResource.ROOT).resolve("radlink"));
            ScriptEngine.processJoinScripts(player);
        }
    }

    private static void notifyConfigErrors(ServerPlayer player) {
        Path contentDirectory = player.server.getWorldPath(LevelResource.ROOT).resolve("radlink");
        List<RadlinkConfigValidator.ValidationError> errors = RadlinkConfigValidator.validate(contentDirectory);
        if (errors.isEmpty()) return;
        player.sendSystemMessage(Component.literal("[RadLink] Configuration errors found: " + errors.size() + ". First:"));
        int shown = Math.min(errors.size(), 5);
        for (int index = 0; index < shown; index++) {
            player.sendSystemMessage(Component.literal("[RadLink] " + errors.get(index).format()));
        }
        if (errors.size() > shown) {
            player.sendSystemMessage(Component.literal("[RadLink] Other errors: /radlink validate"));
        }
    }

    static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            updateWorldDirectory(player.server);
            NeoForgeContentSync.removeTransfer(player.connection.connection);
            ScriptEngine.processLeaveScripts(player);
            org.Lyosha008.radlink.KeyPressTracker.onPlayerDisconnect(player);
            BLOCK_CLICKS.remove(player);
        }
    }

    static void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            updateWorldDirectory(player.server);
            ScriptEngine.processDimensionChangeScripts(player, event.getFrom().location().toString(),
                event.getTo().location().toString());
        }
    }

    static void onPlayerItemPickup(PlayerEvent.ItemPickupEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            updateWorldDirectory(player.server);
            ScriptEngine.processItemPickupScripts(player, event.getStack());
        }
    }

    static void onPlayerCraftItem(PlayerEvent.ItemCraftedEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            updateWorldDirectory(player.server);
            ScriptEngine.processCraftScripts(player, event.getCrafting());
        }
    }

    static void onBlockBreak(BlockEvent.BreakEvent event) {
        if (event.getPlayer() instanceof ServerPlayer player) {
            updateWorldDirectory(player.server);
            ScriptEngine.processBlockBreakScripts(player, event.getState().getBlock(), event.getPos());
        }
    }

    static void onBlockPlace(BlockEvent.EntityPlaceEvent event) {
        if (event.isCanceled() || !(event.getEntity() instanceof ServerPlayer player)) return;
        updateWorldDirectory(player.server);
        if (event instanceof BlockEvent.EntityMultiPlaceEvent multiPlaceEvent) {
            for (BlockSnapshot snapshot : multiPlaceEvent.getReplacedBlockSnapshots()) {
                ScriptEngine.processBlockPlaceScripts(player, snapshot.getCurrentBlock(), snapshot.getPos());
            }
            return;
        }
        ScriptEngine.processBlockPlaceScripts(player, event.getPlacedBlock(), event.getPos());
    }

    static void onPlayerAttackBlock(PlayerInteractEvent.LeftClickBlock event) {
        if (event.isCanceled() || event.getAction() != PlayerInteractEvent.LeftClickBlock.Action.START
            || !(event.getEntity() instanceof ServerPlayer player)) return;
        if (NeoForgeArmInteractionHandler.shouldBlockAction(player)) return;
        dispatchItemTrigger(player, event.getItemStack(), event.getPos(), "left_click_block");
    }

    static void onPlayerAttackEntity(AttackEntityEvent event) {
        if (event.isCanceled() || !(event.getEntity() instanceof ServerPlayer player)) return;
        if (NeoForgeArmInteractionHandler.shouldBlockAction(player)) return;
        ItemStack stack = player.getMainHandItem();
        BlockPos targetPos = event.getTarget().blockPosition();
        dispatchItemTrigger(player, stack, targetPos, "attack_entity");
        dispatchItemTrigger(player, stack, targetPos, "onAttack");
    }

    static void onPlayerInteractEntity(PlayerInteractEvent.EntityInteract event) {
        if (event.isCanceled() || !(event.getEntity() instanceof ServerPlayer player)) return;
        if (NeoForgeArmInteractionHandler.shouldBlockAction(player)) return;
        dispatchItemTrigger(player, event.getItemStack(), event.getTarget().blockPosition(), "interact_entity");
    }

    static void onLivingDamage(LivingDamageEvent event) {
        if (event.getAmount() > 0 && event.getEntity() instanceof ServerPlayer player) {
            dispatchItemTrigger(player, player.getMainHandItem(), player.blockPosition(), "onTakeDamage");
        }
    }

    static void onLivingDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            updateWorldDirectory(player.server);
            ScriptEngine.processDeathEvents(player, event.getSource());
        }
    }

    static void onItemToss(ItemTossEvent event) {
        if (event.getPlayer() instanceof ServerPlayer player) {
            ItemEntity droppedItem = event.getEntity();
            dispatchItemTrigger(player, droppedItem.getItem(), player.blockPosition(), "throw");
        }
    }

    static void onItemUseFinished(LivingEntityUseItemEvent.Finish event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            dispatchItemTrigger(player, event.getItem(), player.blockPosition(), "eated");
        }
    }

    private static void dispatchItemTrigger(ServerPlayer player, ItemStack stack, BlockPos pos, String trigger) {
        if (stack.isEmpty()) return;
        updateWorldDirectory(player.server);
        BlockState state = "right_click_block".equals(trigger) ? player.serverLevel().getBlockState(pos) : null;
        ScriptEngine.processItemTrigger(player, stack, pos, trigger, state);
    }

    private static void updateWorldDirectory(MinecraftServer currentServer) {
        server = currentServer;
        worldDataDirectory = currentServer.getWorldPath(LevelResource.ROOT).resolve("radlink");
    }

    private static Path variablesFile() {
        return worldDataDirectory == null ? null : worldDataDirectory.resolve("variables.json");
    }

    private static JsonObject readVariablesFile() {
        Path file = variablesFile();
        if (file == null || Files.notExists(file)) return new JsonObject();
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            JsonElement parsed = JsonParser.parseReader(reader);
            return parsed != null && parsed.isJsonObject() ? parsed.getAsJsonObject() : new JsonObject();
        } catch (IOException exception) {
            throw new IllegalStateException("Failed to read RadLink variables from " + file, exception);
        }
    }
}