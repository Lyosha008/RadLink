package org.Lyosha008.radlink;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.*;

@Mod.EventBusSubscriber(modid = Radlink.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class PlayerPrivilegeHandler {

    private static final Map<String, Set<String>> playerPrivileges = new HashMap<>();

    public static Set<String> getPrivileges(UUID playerUUID) {
        if (playerUUID == null) return new HashSet<>();
        return playerPrivileges.computeIfAbsent(playerUUID.toString(), k -> new HashSet<>());
    }

    public static int getPlayerCount() {return playerPrivileges.size();}

    public static void grantPrivilege(UUID playerUUID, String privilege) {
        getPrivileges(playerUUID).add(privilege.toLowerCase());
        savePrivileges();
    }

    public static void revokePrivilege(UUID playerUUID, String privilege) {
        getPrivileges(playerUUID).remove(privilege.toLowerCase());
        savePrivileges();
    }

    public static void clearPrivileges(UUID playerUUID) {
        playerPrivileges.remove(playerUUID.toString());
        savePrivileges();
    }

    public static boolean hasPrivilege(UUID playerUUID, String privilege) {
        return getPrivileges(playerUUID).contains(privilege.toLowerCase());
    }

    public static boolean isStealthPlayer(UUID playerUUID) {return hasPrivilege(playerUUID, "stealth");}
    public static boolean isHiddenPlayer(UUID playerUUID) {return hasPrivilege(playerUUID, "hidden");}

    public static void loadPrivileges() {
        Map<String, Object> vars = Radlink.loadWorldVariables();
        Object privObj = vars.get("player_privileges");
        if (privObj instanceof Map<?, ?> map) {
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                String uuid = String.valueOf(entry.getKey());
                Object privs = entry.getValue();
                if (privs instanceof List<?> list) {
                    Set<String> set = new HashSet<>();
                    for (Object p : list) {
                        set.add(String.valueOf(p).toLowerCase());
                    }
                    playerPrivileges.put(uuid, set);
                }
            }
        }
    }

    private static void savePrivileges() {
        Map<String, Object> vars = Radlink.loadWorldVariables();
        Map<String, List<String>> privMap = new HashMap<>();
        for (Map.Entry<String, Set<String>> entry : playerPrivileges.entrySet()) {
            privMap.put(entry.getKey(), new ArrayList<>(entry.getValue()));
        }
        vars.put("player_privileges", privMap);
        Radlink.saveWorldVariables(vars);
    }

    @SubscribeEvent public static void onPlayerLogin(PlayerEvent.PlayerLoggedInEvent event) {
        ServerPlayer player = (ServerPlayer) event.getEntity();
        MinecraftServer server = player.getServer();
        if (server == null) return;

        UUID uuid = player.getUUID();
        Set<String> privs = getPrivileges(uuid);

        if (privs.contains("stealth")) {CustomCommandRegistry.applyStealthTeam(server, player, true);}
        if (privs.contains("hidden")) {CustomCommandRegistry.applyHiddenScoreboard(server, player, true);}
    }

    @SubscribeEvent public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {}
}
