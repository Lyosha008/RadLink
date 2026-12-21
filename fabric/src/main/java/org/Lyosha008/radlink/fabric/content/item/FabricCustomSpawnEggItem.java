package org.Lyosha008.radlink.fabric.content.item;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SpawnEggItem;
import org.Lyosha008.radlink.fabric.FabricDynamicText;

public final class FabricCustomSpawnEggItem extends SpawnEggItem {
    private final String displayName;

    public FabricCustomSpawnEggItem(EntityType<? extends Mob> entityType, String displayName,
                                    String backgroundColor, String highlightColor) {
        super(entityType, parseColor(backgroundColor, "spawn_egg_background_color"),
            parseColor(highlightColor, "spawn_egg_highlight_color"), new Properties());
        this.displayName = displayName;
    }

    @Override
    public Component getName(ItemStack stack) {
        return Component.literal(FabricDynamicText.resolve(displayName + " Spawn Egg"));
    }

    private static int parseColor(String rawColor, String fieldName) {
        if (rawColor == null || rawColor.isBlank()) {
            throw new IllegalArgumentException("Missing " + fieldName + ".");
        }
        String color = rawColor.trim().replace("#", "");
        if (color.startsWith("0x") || color.startsWith("0X")) {
            color = color.substring(2);
        }
        if (!color.matches("[0-9a-fA-F]{6}")) {
            throw new IllegalArgumentException("Invalid " + fieldName + " value '" + rawColor + "'.");
        }
        return Integer.parseInt(color, 16);
    }
}