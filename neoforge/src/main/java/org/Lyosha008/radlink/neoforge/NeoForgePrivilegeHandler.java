package org.Lyosha008.radlink.neoforge;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.Lyosha008.radlink.ScriptRuntimeServices;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

final class NeoForgePrivilegeHandler {
    private static final Map<String, Set<String>> PLAYER_PRIVILEGES = new HashMap<>();
    private static Path loadedWorld;

    private NeoForgePrivilegeHandler() {
    }

    static Set<String> getPrivileges(UUID playerId) {
        if (playerId == null) return Set.of();
        loadIfNeeded();
        return Set.copyOf(PLAYER_PRIVILEGES.getOrDefault(playerId.toString(), Set.of()));
    }

    static void grantPrivilege(UUID playerId, String privilege) {
        String normalized = normalize(privilege);
        if (playerId == null || normalized.isEmpty()) return;
        loadIfNeeded();
        PLAYER_PRIVILEGES.computeIfAbsent(playerId.toString(), ignored -> new HashSet<>()).add(normalized);
        save();
        applyToOnlinePlayer(playerId, normalized, true);
    }

    static void revokePrivilege(UUID playerId, String privilege) {
        String normalized = normalize(privilege);
        if (playerId == null || normalized.isEmpty()) return;
        loadIfNeeded();
        Set<String> privileges = PLAYER_PRIVILEGES.get(playerId.toString());
        if (privileges != null) {
            privileges.remove(normalized);
            if (privileges.isEmpty()) PLAYER_PRIVILEGES.remove(playerId.toString());
        }
        save();
        applyToOnlinePlayer(playerId, normalized, false);
    }

    static void clearPrivileges(UUID playerId) {
        if (playerId == null) return;
        for (String privilege : getPrivileges(playerId)) {
            applyToOnlinePlayer(playerId, privilege, false);
        }
        PLAYER_PRIVILEGES.remove(playerId.toString());
        save();
    }

    static void onPlayerLogin(ServerPlayer player) {
        loadIfNeeded();
        for (String privilege : getPrivileges(player.getUUID())) {
            apply(player.server, player, privilege, true);
        }
    }

    private static void loadIfNeeded() {
        Path world = ScriptRuntimeServices.worldDataDirectory();
        if (world == null || world.equals(loadedWorld)) return;
        PLAYER_PRIVILEGES.clear();
        Object rawPrivileges = ScriptRuntimeServices.loadWorldVariables().get("player_privileges");
        if (rawPrivileges instanceof Map<?, ?> privilegesByPlayer) {
            for (Map.Entry<?, ?> entry : privilegesByPlayer.entrySet()) {
                if (!(entry.getValue() instanceof List<?> values)) continue;
                Set<String> privileges = new HashSet<>();
                for (Object value : values) {
                    String normalized = normalize(String.valueOf(value));
                    if (!normalized.isEmpty()) privileges.add(normalized);
                }
                if (!privileges.isEmpty()) PLAYER_PRIVILEGES.put(String.valueOf(entry.getKey()), privileges);
            }
        }
        loadedWorld = world;
    }

    private static void save() {
        if (ScriptRuntimeServices.worldDataDirectory() == null) return;
        Map<String, Object> variables = ScriptRuntimeServices.loadWorldVariables();
        Map<String, List<String>> serializedPrivileges = new HashMap<>();
        PLAYER_PRIVILEGES.forEach((playerId, privileges) ->
            serializedPrivileges.put(playerId, new ArrayList<>(privileges)));
        variables.put("player_privileges", serializedPrivileges);
        ScriptRuntimeServices.saveWorldVariables(variables);
        loadedWorld = ScriptRuntimeServices.worldDataDirectory();
    }

    private static void applyToOnlinePlayer(UUID playerId, String privilege, boolean enabled) {
        MinecraftServer server = ScriptRuntimeServices.currentServer();
        if (server == null) return;
        ServerPlayer player = server.getPlayerList().getPlayer(playerId);
        if (player != null) apply(server, player, privilege, enabled);
    }

    private static void apply(MinecraftServer server, ServerPlayer player, String privilege, boolean enabled) {
        if ("stealth".equals(privilege)) {
            String teamName = "radlink_stealth_" + player.getUUID().toString().replace("-", "");
            if (enabled) {
                run(server, "/team add " + teamName + " -n " + player.getName().getString());
                run(server, "/team option " + teamName + " nameTagVisibility never");
                run(server, "/team option " + teamName + " deathMessageVisibility never");
                run(server, "/team option " + teamName + " seeFriendlyInvisibles false");
                run(server, "/team join " + teamName + " " + player.getName().getString());
            } else {
                run(server, "/team leave " + teamName + " " + player.getName().getString());
                run(server, "/team remove " + teamName);
            }
        } else if ("hidden".equals(privilege)) {
            String objective = "radlink_hidden";
            if (enabled) {
                run(server, "/scoreboard objectives add " + objective + " dummy");
                run(server, "/scoreboard objectives modify " + objective + " display list hidden");
                run(server, "/scoreboard players set " + player.getName().getString() + " " + objective + " 1");
            } else {
                run(server, "/scoreboard players reset " + player.getName().getString() + " " + objective);
                run(server, "/scoreboard objectives modify " + objective + " display list");
            }
        }
    }

    private static void run(MinecraftServer server, String command) {
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withPermission(4), command);
    }

    private static String normalize(String privilege) {
        return privilege == null ? "" : privilege.trim().toLowerCase(Locale.ROOT);
    }
}
