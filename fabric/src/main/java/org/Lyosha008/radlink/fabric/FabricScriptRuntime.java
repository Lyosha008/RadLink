package org.Lyosha008.radlink.fabric;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.Lyosha008.radlink.CustomDefinitions;
import org.Lyosha008.radlink.EnergyType;
import org.Lyosha008.radlink.MobPathController;
import org.Lyosha008.radlink.ScriptRuntimeServices;
import org.Lyosha008.radlink.TeleportScheduler;
import org.Lyosha008.radlink.fabric.config.FabricContentConfig;
import org.Lyosha008.radlink.fabric.content.block.FabricEnergyBlockEntity;
import org.Lyosha008.radlink.fabric.content.item.FabricEnergyItem;
import org.Lyosha008.radlink.fabric.content.mob.FabricCustomMob;
import org.Lyosha008.radlink.fabric.mixin.MobGoalSelectorAccessor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

public final class FabricScriptRuntime {
    private static final Logger LOGGER = LoggerFactory.getLogger("RadLink/FabricScripts");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static volatile MinecraftServer server;

    private FabricScriptRuntime() {}

    public static void install() {
        ScriptRuntimeServices.install(new ScriptRuntimeServices.Adapter() {
            @Override
            public Path worldDataDirectory() {
                return FabricContentConfig.getContentDirectory();
            }

            @Override
            public Map<String, Object> loadWorldVariables() {
                Path root = worldDataDirectory();
                if (root == null) return new LinkedHashMap<>();
                Path file = root.resolve("variables.json");
                if (!Files.isRegularFile(file)) return new LinkedHashMap<>();
                try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                    Object parsed = GSON.fromJson(reader, Object.class);
                    if (!(parsed instanceof Map<?, ?> values)) return new LinkedHashMap<>();
                    Map<String, Object> result = new LinkedHashMap<>();
                    values.forEach((key, value) -> {
                        if (!"functions".equals(String.valueOf(key))) result.put(String.valueOf(key), value);
                    });
                    return result;
                } catch (IOException | RuntimeException exception) {
                    LOGGER.error("Unable to read Fabric variables.json at {}.", file, exception);
                    return new LinkedHashMap<>();
                }
            }

            @Override
            public void saveWorldVariables(Map<String, Object> variables) {
                Path root = worldDataDirectory();
                if (root == null) return;
                Path file = root.resolve("variables.json");
                JsonObject document = new JsonObject();
                if (Files.isRegularFile(file)) {
                    try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                        JsonElement existing = JsonParser.parseReader(reader);
                        if (existing.isJsonObject()) document = existing.getAsJsonObject();
                    } catch (IOException | RuntimeException exception) {
                        LOGGER.warn("Could not preserve existing functions in {}.", file, exception);
                    }
                }
                JsonObject updated = new JsonObject();
                variables.forEach((key, value) -> updated.add(key, GSON.toJsonTree(value)));
                if (document.has("functions")) updated.add("functions", document.get("functions"));
                try {
                    Files.createDirectories(root);
                    Files.writeString(file, GSON.toJson(updated), StandardCharsets.UTF_8);
                } catch (IOException exception) {
                    LOGGER.error("Unable to save Fabric variables.json at {}.", file, exception);
                }
            }

            @Override
            public JsonObject loadWorldFunctions() {
                Path root = worldDataDirectory();
                if (root == null) return new JsonObject();
                Path file = root.resolve("variables.json");
                if (!Files.isRegularFile(file)) return new JsonObject();
                try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                    JsonElement document = JsonParser.parseReader(reader);
                    if (document.isJsonObject() && document.getAsJsonObject().get("functions") instanceof JsonObject functions) {
                        return functions.deepCopy();
                    }
                } catch (IOException | RuntimeException exception) {
                    LOGGER.warn("Unable to read functions from {}.", file, exception);
                }
                return new JsonObject();
            }

            @Override
            public MinecraftServer currentServer() {
                return server;
            }

            @Override
            public boolean isKeyPressed(Entity entity, String key) {
                return org.Lyosha008.radlink.KeyPressTracker.isKeyPressed(entity, key);
            }

            @Override
            public ScriptRuntimeServices.EnergySnapshot blockEnergy(ServerLevel level, BlockPos pos) {
                BlockEntity blockEntity = level.getBlockEntity(pos);
                if (!(blockEntity instanceof FabricEnergyBlockEntity energyBlock)) return null;
                EnergyType type = EnergyType.parse(energyBlock.energyType());
                return new ScriptRuntimeServices.EnergySnapshot(type.fromRfUnits(clamp(energyBlock.energyStorage.amount)),
                    type.fromRfUnits(clamp(energyBlock.energyStorage.getCapacity())), type.name());
            }

            @Override
            public ScriptRuntimeServices.EnergySnapshot itemEnergy(ItemStack stack) {
                if (stack == null || stack.isEmpty() || !(stack.getItem() instanceof FabricEnergyItem item)) return null;
                CustomDefinitions.EnergyDefinition definition = item.energyDefinition();
                if (definition == null) return null;
                EnergyType type = definition.energyType();
                return new ScriptRuntimeServices.EnergySnapshot(type.fromRfUnits(clamp(item.getStoredEnergy(stack))),
                    definition.capacity(), type.name());
            }

            @Override
            public boolean addEnergy(ServerLevel level, BlockPos pos, int amount) {
                BlockEntity blockEntity = level.getBlockEntity(pos);
                return blockEntity instanceof FabricEnergyBlockEntity energyBlock
                    && energyBlock.addEnergyInternal(amount);
            }

            @Override
            public void startMobPath(Mob mob, JsonObject settings) {
                boolean canMove = !(mob instanceof FabricCustomMob customMob)
                    || customMob.getDefinition().canMove;
                MobPathController.start(mob, settings, canMove, (target, goal) ->
                    ((MobGoalSelectorAccessor) target).radlink$getGoalSelector().addGoal(-1, goal));
            }

            @Override
            public void grantPrivilege(UUID playerId, String privilege) {
                updatePrivilege(playerId, privilege, true);
            }

            @Override
            public void revokePrivilege(UUID playerId, String privilege) {
                updatePrivilege(playerId, privilege, false);
            }

            @Override
            public void scheduleReturn(UUID entityId, net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension,
                                       double x, double y, double z, float yaw, float pitch, int ticks) {
                TeleportScheduler.scheduleReturn(entityId, dimension, x, y, z, yaw, pitch, ticks);
            }
        });
    }

    public static void setServer(MinecraftServer currentServer) {
        server = currentServer;
    }

    public static void applyStoredPrivileges(ServerPlayer player) {
        if (player == null) return;
        Object rawPrivileges = ScriptRuntimeServices.loadWorldVariables().get("player_privileges");
        if (!(rawPrivileges instanceof Map<?, ?> privileges)) return;
        Object rawPlayerPrivileges = privileges.get(player.getUUID().toString());
        if (!(rawPlayerPrivileges instanceof List<?> playerPrivileges)) return;
        for (Object rawPrivilege : playerPrivileges) {
            applyPrivilege(player, String.valueOf(rawPrivilege), true);
        }
    }

    private static void updatePrivilege(UUID playerId, String rawPrivilege, boolean grant) {
        if (playerId == null || rawPrivilege == null || rawPrivilege.isBlank()) return;
        String privilege = rawPrivilege.trim().toLowerCase(Locale.ROOT);
        Map<String, Object> variables = ScriptRuntimeServices.loadWorldVariables();
        Map<String, Object> privileges = new LinkedHashMap<>();
        Object rawPrivileges = variables.get("player_privileges");
        if (rawPrivileges instanceof Map<?, ?> existing) {
            existing.forEach((key, value) -> privileges.put(String.valueOf(key), value));
        }

        List<String> playerPrivileges = new ArrayList<>();
        Object rawPlayerPrivileges = privileges.get(playerId.toString());
        if (rawPlayerPrivileges instanceof List<?> existing) {
            for (Object entry : existing) playerPrivileges.add(String.valueOf(entry).toLowerCase(Locale.ROOT));
        }
        if (grant) {
            if (!playerPrivileges.contains(privilege)) playerPrivileges.add(privilege);
        } else {
            playerPrivileges.removeIf(privilege::equals);
        }
        if (playerPrivileges.isEmpty()) privileges.remove(playerId.toString());
        else privileges.put(playerId.toString(), playerPrivileges);
        variables.put("player_privileges", privileges);
        ScriptRuntimeServices.saveWorldVariables(variables);

        MinecraftServer currentServer = server;
        ServerPlayer player = currentServer == null ? null : currentServer.getPlayerList().getPlayer(playerId);
        if (player != null) applyPrivilege(player, privilege, grant);
    }

    private static void applyPrivilege(ServerPlayer player, String rawPrivilege, boolean grant) {
        MinecraftServer currentServer = player.getServer();
        if (currentServer == null || rawPrivilege == null) return;
        String privilege = rawPrivilege.toLowerCase(Locale.ROOT);
        if ("stealth".equals(privilege)) {
            String teamName = "radlink_stealth_" + player.getUUID().toString().replace("-", "");
            if (grant) {
                runServerCommand(currentServer, "/team add " + teamName + " -n " + player.getName().getString());
                runServerCommand(currentServer, "/team option " + teamName + " nameTagVisibility never");
                runServerCommand(currentServer, "/team option " + teamName + " deathMessageVisibility never");
                runServerCommand(currentServer, "/team option " + teamName + " seeFriendlyInvisibles false");
                runServerCommand(currentServer, "/team join " + teamName + " " + player.getName().getString());
            } else {
                runServerCommand(currentServer, "/team leave " + teamName + " " + player.getName().getString());
                runServerCommand(currentServer, "/team remove " + teamName);
            }
        } else if ("hidden".equals(privilege)) {
            if (grant) {
                runServerCommand(currentServer, "/scoreboard objectives add radlink_hidden dummy");
                runServerCommand(currentServer, "/scoreboard objectives modify radlink_hidden display list hidden");
                runServerCommand(currentServer, "/scoreboard players set " + player.getName().getString()
                    + " radlink_hidden 1");
            } else {
                runServerCommand(currentServer, "/scoreboard players reset " + player.getName().getString()
                    + " radlink_hidden");
            }
        }
    }

    private static void runServerCommand(MinecraftServer server, String command) {
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withPermission(4), command);
    }

    private static int clamp(long value) {
        return (int) Math.max(0, Math.min(Integer.MAX_VALUE, value));
    }
}