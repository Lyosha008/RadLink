package org.Lyosha008.radlink;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import java.util.Locale;
import java.util.Set;

final class PlayerTextPlaceholders {
    private static final Set<String> PROPERTIES = Set.of(
        "player", "player_name", "username", "name",
        "x", "player_x", "y", "player_y", "z", "player_z",
        "coordinates", "coords", "position", "dimension", "dimension_id", "world",
        "uuid", "player_uuid", "main_hand_item", "off_hand_item", "held_item"
    );
    private static final Set<String> ITEM_CONTEXT_PROPERTIES = Set.of("trigger_item", "dropped_item");

    record Selector(String playerName, String property) {
    }

    private PlayerTextPlaceholders() {}

    static Selector parseSelector(String rawName) {
        if (!isExplicitSelector(rawName)) return null;

        String selection = rawName.substring("player:".length()).trim();
        if (selection.isEmpty()) return null;

        String playerName = selection;
        String property = "name";
        int propertySeparator = selection.lastIndexOf('.');
        if (propertySeparator >= 0) {
            playerName = selection.substring(0, propertySeparator).trim();
            property = selection.substring(propertySeparator + 1).trim().toLowerCase(Locale.ROOT);
        }

        if (playerName.isEmpty() || !PROPERTIES.contains(property)) return null;
        return new Selector(playerName, property);
    }

    static boolean isExplicitSelector(String rawName) {
        return rawName != null && rawName.regionMatches(true, 0, "player:", 0, "player:".length());
    }

    static boolean isPlayerPlaceholder(String rawName) {
        if (isExplicitSelector(rawName)) return true;
        return rawName != null && (PROPERTIES.contains(rawName.toLowerCase(Locale.ROOT))
            || ITEM_CONTEXT_PROPERTIES.contains(rawName.toLowerCase(Locale.ROOT)));
    }

    static String resolve(Selector selector, Entity player) {
        if (selector == null) return null;
        if (player == null && "name".equals(selector.property())) return selector.playerName();
        return resolveProperty(player, selector.property());
    }

    static String resolveProperty(Entity entity, String rawProperty) {
        if (entity == null || rawProperty == null) return null;

        BlockPos position = entity.blockPosition();
        return switch (rawProperty.toLowerCase(Locale.ROOT)) {
            case "player", "player_name", "username", "name" -> entity.getName().getString();
            case "x", "player_x" -> Integer.toString(position.getX());
            case "y", "player_y" -> Integer.toString(position.getY());
            case "z", "player_z" -> Integer.toString(position.getZ());
            case "coordinates", "coords", "position" -> formatCoordinates(position);
            case "dimension", "dimension_id", "world" -> entity.level().dimension().location().toString();
            case "uuid", "player_uuid" -> entity.getUUID().toString();
            case "main_hand_item", "held_item" -> entity instanceof LivingEntity living
                ? getItemId(living.getMainHandItem()) : null;
            case "off_hand_item" -> entity instanceof LivingEntity living
                ? getItemId(living.getOffhandItem()) : null;
            default -> null;
        };
    }

    static String resolveItemContextProperty(String rawProperty, String triggerItemId, String droppedItemId) {
        if (rawProperty == null) return null;
        return switch (rawProperty.toLowerCase(Locale.ROOT)) {
            case "trigger_item" -> triggerItemId;
            case "dropped_item" -> droppedItemId;
            default -> null;
        };
    }

    private static String getItemId(ItemStack stack) {
        if (stack == null) return null;
        var itemId = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return itemId == null ? null : itemId.toString();
    }

    private static String formatCoordinates(BlockPos position) {
        return position.getX() + ", " + position.getY() + ", " + position.getZ();
    }
}