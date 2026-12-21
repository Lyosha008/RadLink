package org.Lyosha008.radlink.fabric.content.item;

import com.google.gson.JsonArray;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.HorseArmorItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.Lyosha008.radlink.CustomDefinitions;
import org.Lyosha008.radlink.RadlinkCommon;
import org.Lyosha008.radlink.fabric.FabricDynamicText;

import java.util.List;

public final class FabricCustomHorseArmorItem extends HorseArmorItem implements FabricEnergyItem {
    private final String displayName;
    private final JsonArray lore;
    private final CustomDefinitions.EnergyDefinition energy;
    private final ResourceLocation armorTexture;

    public FabricCustomHorseArmorItem(int protection, ResourceLocation texture, Properties properties,
                                      String displayName, JsonArray lore,
                                      CustomDefinitions.EnergyDefinition energy) {
        super(Math.max(0, protection), texture.toString(), properties);
        this.displayName = displayName;
        this.lore = lore;
        this.energy = energy;
        this.armorTexture = texture;
    }

    @Override
    public ResourceLocation getTexture() {
        return armorTexture;
    }

    public static ResourceLocation resolveTexture(ResourceLocation id, String texture) {
        if (texture == null || texture.isBlank()) {
            return new ResourceLocation(id.getNamespace(), "textures/entity/horse/armor/" + id.getPath() + ".png");
        }
        String raw = texture.trim();
        ResourceLocation location = ResourceLocation.tryParse(raw.contains(":") ? raw : RadlinkCommon.MOD_ID + ":" + raw);
        if (location == null) {
            return new ResourceLocation(id.getNamespace(), "textures/entity/horse/armor/" + id.getPath() + ".png");
        }
        String path = location.getPath();
        if (!path.startsWith("textures/")) {
            path = path.startsWith("entity/") ? "textures/" + path : "textures/entity/horse/armor/" + path;
        }
        if (!path.endsWith(".png")) path += ".png";
        return new ResourceLocation(location.getNamespace(), path);
    }

    @Override
    public Component getName(ItemStack stack) {
        return Component.literal(FabricDynamicText.resolve(displayName));
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
        FabricCustomArmorItem.appendLore(lore, tooltip);
    }

    @Override
    public CustomDefinitions.EnergyDefinition energyDefinition() {
        return energy;
    }
}