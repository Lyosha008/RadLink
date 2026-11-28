package org.Lyosha008.radlink;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.network.CustomPayloadEvent;
import java.util.Collections;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class KeyPressTracker {
    private KeyPressTracker() {}

    private static final Map<UUID, Map<String, Boolean>> playerKeys = new ConcurrentHashMap<>();
    private static final Map<UUID, Map<String, Long>> scrollKeyExpiry = new ConcurrentHashMap<>();
    private static final Set<String> SCROLL_KEYS = Set.of("scroll_up", "scroll_down", "scroll_left", "scroll_right");

    public static void handleKeyPress(RadlinkNetwork.KeyPressMessage message, CustomPayloadEvent.Context context) {
        ServerPlayer player = context.getSender();
        if (player == null) return;

        String key = normalizeKey(message.key());
        if (SCROLL_KEYS.contains(key)) {
            Map<String, Long> expiryMap = scrollKeyExpiry.computeIfAbsent(player.getUUID(), k -> new ConcurrentHashMap<>());
            if (message.pressed()) {
                expiryMap.put(key, player.serverLevel().getGameTime() + 3);
            } else {
                expiryMap.remove(key);
            }
            return;
        }

        playerKeys.computeIfAbsent(player.getUUID(), k -> new ConcurrentHashMap<>())
            .put(key, message.pressed());
    }

    public static void onPlayerDisconnect(ServerPlayer player) {
        playerKeys.remove(player.getUUID());
        scrollKeyExpiry.remove(player.getUUID());
    }

    public static boolean isKeyPressed(Entity entity, String key) {
        if (!(entity instanceof Player)) return false;
        String normalized = normalizeKey(key);
        if (SCROLL_KEYS.contains(normalized)) {
            Map<String, Long> expiryMap = scrollKeyExpiry.get(entity.getUUID());
            if (expiryMap == null) return false;
            Long expiresAt = expiryMap.get(normalized);
            if (expiresAt == null) return false;
            if (entity.level().getGameTime() <= expiresAt) return true;
            expiryMap.remove(normalized, expiresAt);
            return false;
        }

        Map<String, Boolean> keys = playerKeys.get(entity.getUUID());
        if (keys == null) return false;
        Boolean state = keys.get(normalized);
        return Boolean.TRUE.equals(state);
    }

    public static boolean isAnyKeyPressed(Entity entity, Set<String> keys) {
        if (!(entity instanceof Player)) return false;
        for (String key : keys) {
            if (isKeyPressed(entity, key)) return true;
        }
        return false;
    }

    static String normalizeKey(String key) {
        String normalized = key.trim().toLowerCase().replace(" ", "_");
        if ("altgr".equals(normalized) || "alt_gr".equals(normalized)) return "right_alt";
        if ("capslock".equals(normalized)) return "caps_lock";
        if ("numlock".equals(normalized)) return "num_lock";
        if ("divide".equals(normalized) || "keypad_divide".equals(normalized) || "numpad_divide".equals(normalized)) return "kp_divide";
        if ("keypad_decimal".equals(normalized) || "numpad_decimal".equals(normalized)) return "kp_decimal";
        if ("keypad_multiply".equals(normalized) || "numpad_multiply".equals(normalized)) return "kp_multiply";
        if ("keypad_subtract".equals(normalized) || "numpad_subtract".equals(normalized)) return "kp_subtract";
        if ("keypad_add".equals(normalized) || "numpad_add".equals(normalized)) return "kp_add";
        if ("keypad_enter".equals(normalized) || "numpad_enter".equals(normalized)) return "kp_enter";
        if (normalized.matches("(?:mouse|mouse_)\\d+")) normalized = normalized.replace("mouse_", "mouse");
        if (normalized.matches("mouse[1-8]")) return "m" + normalized.substring(5);
        if (normalized.matches("m[1-8]")) return normalized;
        if ("left_mouse".equals(normalized) || "mouse_left".equals(normalized)) return "m1";
        if ("right_mouse".equals(normalized) || "mouse_right".equals(normalized)) return "m2";
        if ("middle_mouse".equals(normalized) || "mouse_middle".equals(normalized)) return "m3";
        if ("wheel_up".equals(normalized) || "mouse_wheel_up".equals(normalized) || "mouse_scroll_up".equals(normalized)) return "scroll_up";
        if ("wheel_down".equals(normalized) || "mouse_wheel_down".equals(normalized) || "mouse_scroll_down".equals(normalized)) return "scroll_down";
        if ("wheel_left".equals(normalized) || "mouse_wheel_left".equals(normalized) || "mouse_scroll_left".equals(normalized)) return "scroll_left";
        if ("wheel_right".equals(normalized) || "mouse_wheel_right".equals(normalized) || "mouse_scroll_right".equals(normalized)) return "scroll_right";
        return normalized;
    }

    public static Set<String> getPressedKeys(Entity entity) {
        Map<String, Boolean> keys = playerKeys.get(entity.getUUID());
        Set<String> pressed = keys == null ? new HashSet<>() : keys.entrySet().stream()
            .filter(e -> Boolean.TRUE.equals(e.getValue()))
            .map(Map.Entry::getKey)
            .collect(java.util.stream.Collectors.toSet());
        for (String key : SCROLL_KEYS) {
            if (isKeyPressed(entity, key)) pressed.add(key);
        }
        return pressed.isEmpty() ? Collections.emptySet() : pressed;
    }
}
