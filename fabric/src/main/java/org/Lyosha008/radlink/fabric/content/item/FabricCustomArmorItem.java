package org.Lyosha008.radlink.fabric.content.item;

import com.google.gson.JsonArray;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.Lyosha008.radlink.CustomDefinitions;
import org.Lyosha008.radlink.LoreParser;
import org.Lyosha008.radlink.fabric.FabricDynamicText;

import java.util.List;

public final class FabricCustomArmorItem extends ArmorItem implements FabricEnergyItem {
    private final String displayName;
    private final JsonArray lore;
    private final CustomDefinitions.EnergyDefinition energy;

    public FabricCustomArmorItem(ArmorMaterial material, ArmorItem.Type type, Properties properties, String displayName,
                                 JsonArray lore, CustomDefinitions.EnergyDefinition energy) {
        super(material, type, properties);
        this.displayName = displayName;
        this.lore = lore;
        this.energy = energy;
    }

    @Override
    public Component getName(ItemStack stack) {
        return Component.literal(FabricDynamicText.resolve(displayName));
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
        appendLore(lore, tooltip);
    }

    @Override
    public CustomDefinitions.EnergyDefinition energyDefinition() {
        return energy;
    }

    static void appendLore(JsonArray lore, List<Component> tooltip) {
        LoreParser.parseLore(lore, tooltip, FabricDynamicText::resolve);
    }
}