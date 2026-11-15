package org.Lyosha008.radlink;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.ForgeSpawnEggItem;

import java.util.function.Supplier;

public final class CustomSpawnEggItem extends ForgeSpawnEggItem {
    private final String mobName;

    public CustomSpawnEggItem(Supplier<? extends EntityType<? extends Mob>> entityType,
                              String mobName, String backgroundColor, String highlightColor) {
        super(entityType, parseColor(backgroundColor, "spawn_egg_background_color"),
            parseColor(highlightColor, "spawn_egg_highlight_color"), new Properties());
        this.mobName = mobName;
    }

    private static int parseColor(String color, String fieldName) {
        if (color == null || color.isBlank()) {
            throw new IllegalArgumentException("Missing " + fieldName
                + ". Use a six-digit RGB color such as #D29B54.");
        }
        String value = color.trim();
        if (value.startsWith("#")) {
            value = value.substring(1);
        } else if (value.startsWith("0x") || value.startsWith("0X")) {
            value = value.substring(2);
        }
        if (!value.matches("[0-9a-fA-F]{6}")) {
            throw new IllegalArgumentException("Invalid " + fieldName + " value '" + color
                + "'. Use a six-digit RGB color such as #D29B54.");
        }
        return Integer.parseInt(value, 16);
    }

    @Override
    public Component getName(ItemStack stack) {
        String displayName = mobName == null || mobName.isBlank() ? "Custom Mob" : mobName;
        return Component.literal(displayName + " Spawn Egg");
    }
}
