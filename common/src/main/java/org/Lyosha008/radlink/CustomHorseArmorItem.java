package org.Lyosha008.radlink;

import com.google.gson.JsonArray;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.HorseArmorItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import java.util.List;

public class CustomHorseArmorItem extends HorseArmorItem {
    private final String id;
    private final String displayName;
    private final JsonArray lore;

    public CustomHorseArmorItem(String id, String displayName, int protection, int maxStackSize,
                                String texture, JsonArray lore) {
        super(Math.max(0, protection), resolveTexture(id, texture), new Item.Properties().stacksTo(maxStackSize));
        this.id = id;
        this.displayName = displayName;
        this.lore = lore;
    }

    @Override
    public Component getName(ItemStack stack) {
        return DynamicText.itemName(displayName, Radlink.itemTranslationKey(id));
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
        LoreParser.parseLore(this.lore, tooltip, DynamicText::resolveForClient);
    }

    private static ResourceLocation resolveTexture(String id, String texture) {
        if (texture == null || texture.isBlank()) {
            ResourceLocation itemId = id != null && id.contains(":")
                ? ResourceLocation.tryParse(id)
                : new ResourceLocation(Radlink.MOD_ID, id);
            return new ResourceLocation(itemId.getNamespace(), "textures/entity/horse/armor/" + itemId.getPath() + ".png");
        }

        ResourceLocation location = new ResourceLocation(
            texture.contains(":") ? texture : Radlink.MOD_ID + ":" + texture
        );
        String path = location.getPath();
        if (!path.startsWith("textures/")) {
            path = path.startsWith("entity/") ? "textures/" + path : "textures/entity/horse/armor/" + path;
        }
        if (!path.endsWith(".png")) {path += ".png";}
        return new ResourceLocation(location.getNamespace(), path);
    }
}
