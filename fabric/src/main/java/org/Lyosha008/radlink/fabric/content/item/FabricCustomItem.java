package org.Lyosha008.radlink.fabric.content.item;

import com.google.gson.JsonArray;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import org.Lyosha008.radlink.CustomDefinitions;
import org.Lyosha008.radlink.LoreParser;
import org.Lyosha008.radlink.fabric.FabricDynamicText;

import java.util.List;

public final class FabricCustomItem extends Item implements FabricEnergyItem {
    private final String displayName;
    private final CustomDefinitions.EnergyDefinition energy;
    private final JsonArray lore;
    private final Integer eatDuration;

    public FabricCustomItem(Properties properties, String displayName) {
        this(properties, displayName, null, null);
    }

    public FabricCustomItem(Properties properties, String displayName, CustomDefinitions.EnergyDefinition energy) {
        this(properties, displayName, energy, null);
    }

    public FabricCustomItem(Properties properties, String displayName, CustomDefinitions.EnergyDefinition energy,
                            JsonArray lore) {
        this(properties, displayName, energy, lore, null);
    }

    public FabricCustomItem(Properties properties, String displayName, CustomDefinitions.EnergyDefinition energy,
                            JsonArray lore, Integer eatDuration) {
        super(properties);
        this.displayName = displayName;
        this.energy = energy;
        this.lore = lore;
        this.eatDuration = eatDuration;
    }

    public CustomDefinitions.EnergyDefinition energyDefinition() {
        return energy;
    }


    @Override
    public Component getName(ItemStack stack) {
        return Component.literal(FabricDynamicText.resolve(displayName));
    }

    @Override
    public int getUseDuration(ItemStack stack) {
        return eatDuration == null ? super.getUseDuration(stack) : eatDuration;
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
        LoreParser.parseLore(lore, tooltip, FabricDynamicText::resolve);
    }
}