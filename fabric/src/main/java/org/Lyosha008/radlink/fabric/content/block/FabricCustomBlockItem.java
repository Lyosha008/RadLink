package org.Lyosha008.radlink.fabric.content.block;

import com.google.gson.JsonElement;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import org.Lyosha008.radlink.CustomDefinitions;
import org.Lyosha008.radlink.fabric.FabricDynamicText;

import java.util.List;

public class FabricCustomBlockItem extends BlockItem {
    private final String displayName;
    private final JsonElement description;
    private final CustomDefinitions.EnergyDefinition energyDefinition;

    public FabricCustomBlockItem(Block block, Properties properties, String displayName, JsonElement description,
                                 CustomDefinitions.EnergyDefinition energyDefinition) {
        super(block, properties);
        this.displayName = displayName;
        this.description = description;
        this.energyDefinition = energyDefinition;
    }

    @Override
    public Component getName(ItemStack stack) {
        return Component.literal(FabricDynamicText.resolve(displayName));
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
        if (description == null || description.isJsonNull()) return;

        long storedEnergy = 0;
        if (energyDefinition != null) {
            var blockEntityTag = stack.getTagElement("BlockEntityTag");
            if (blockEntityTag != null) storedEnergy = blockEntityTag.getLong("Energy");
        }
        String text = FabricBlockDescription.resolve(description, energyDefinition, storedEnergy);
        text = FabricDynamicText.resolve(text);
        if (!text.isEmpty()) tooltip.add(Component.literal(text));
    }
}