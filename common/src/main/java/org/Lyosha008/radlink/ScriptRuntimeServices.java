package org.Lyosha008.radlink;

import com.google.gson.JsonObject;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

public final class ScriptRuntimeServices {
    public record EnergySnapshot(int stored, int capacity, String type) {}

    public interface Adapter {
        default Path worldDataDirectory() { return null; }
        default Map<String, Object> loadWorldVariables() { return new LinkedHashMap<>(); }
        default void saveWorldVariables(Map<String, Object> variables) {}
        default JsonObject loadWorldFunctions() { return new JsonObject(); }
        default MinecraftServer currentServer() { return null; }
        default boolean isKeyPressed(Entity entity, String key) { return false; }
        default EnergySnapshot itemEnergy(ItemStack stack) { return null; }
        default EnergySnapshot blockEnergy(ServerLevel level, BlockPos pos) { return null; }
        default boolean addEnergy(ServerLevel level, BlockPos pos, int amount) { return false; }
        default void startMobPath(Mob mob, JsonObject settings) {}
        default void grantPrivilege(UUID playerId, String privilege) {}
        default void revokePrivilege(UUID playerId, String privilege) {}
        default void scheduleReturn(UUID entityId, ResourceKey<Level> dimension, double x, double y, double z,
                                    float yaw, float pitch, int ticks) {}
    }

    private static volatile Adapter adapter = new Adapter() {};

    private ScriptRuntimeServices() {}

    public static void install(Adapter runtimeAdapter) {
        adapter = runtimeAdapter == null ? new Adapter() {} : runtimeAdapter;
    }

    public static Path worldDataDirectory() {
        return adapter.worldDataDirectory();
    }

    public static Map<String, Object> loadWorldVariables() {
        return adapter.loadWorldVariables();
    }

    public static void saveWorldVariables(Map<String, Object> variables) {
        adapter.saveWorldVariables(variables);
    }

    public static JsonObject loadWorldFunctions() {
        return adapter.loadWorldFunctions();
    }

    public static MinecraftServer currentServer() {
        return adapter.currentServer();
    }

    public static boolean isKeyPressed(Entity entity, String key) {
        return adapter.isKeyPressed(entity, key);
    }

    public static EnergySnapshot itemEnergy(ItemStack stack) {
        return adapter.itemEnergy(stack);
    }

    public static EnergySnapshot blockEnergy(ServerLevel level, BlockPos pos) {
        return adapter.blockEnergy(level, pos);
    }

    public static boolean addEnergy(ServerLevel level, BlockPos pos, int amount) {
        return adapter.addEnergy(level, pos, amount);
    }

    public static void startMobPath(Mob mob, JsonObject settings) {
        adapter.startMobPath(mob, settings);
    }

    public static void grantPrivilege(UUID playerId, String privilege) {
        adapter.grantPrivilege(playerId, privilege);
    }

    public static void revokePrivilege(UUID playerId, String privilege) {
        adapter.revokePrivilege(playerId, privilege);
    }

    public static void scheduleReturn(UUID entityId, ResourceKey<Level> dimension, double x, double y, double z,
                                      float yaw, float pitch, int ticks) {
        adapter.scheduleReturn(entityId, dimension, x, y, z, yaw, pitch, ticks);
    }
}