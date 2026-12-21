package org.Lyosha008.radlink;

import com.google.gson.JsonElement;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

import java.util.List;

public class CustomBlockItem extends BlockItem {
    private final String customName;
    private final JsonElement description;
    private final CustomDefinitions.EnergyDefinition energyDefinition;

    public CustomBlockItem(
        Block block,
        String id,
        String customName,
        int maxStackSize,
        JsonElement description,
        CustomDefinitions.EnergyDefinition energyDefinition
    ) {
        super(block, new Properties().stacksTo(maxStackSize));
        this.customName = customName;
        this.description = description;
        this.energyDefinition = energyDefinition;
    }

    @Override
    public Component getName(ItemStack stack) {
        if (DynamicText.hasPlaceholders(customName)) {
            return Component.literal(DynamicText.resolveForClient(customName));
        }
        return Component.translatable("block.radlink." + this.customName);
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
        if (description == null || description.isJsonNull()) {
            return;
        }

        int currentEnergy = 0;
        if (energyDefinition != null) {
            int[] storedEnergy = {0};
            stack.getCapability(RadlinkEnergyCapabilities.ENERGY)
                .ifPresent(storage -> storedEnergy[0] = storage.energyStored());
            currentEnergy = storedEnergy[0];
        }
        int resolvedCurrentEnergy = currentEnergy;
        String text = TextJoiner.join(description, part -> {
            String resolvedPart = part;
            if (energyDefinition != null) {
                resolvedPart = resolvedPart
                    .replace("${block.current_energy}", Integer.toString(resolvedCurrentEnergy))
                    .replace("${block.energy_capacity}", Integer.toString(energyDefinition.capacity()));
            }
            return DynamicText.resolveForClient(resolvedPart);
        });
        if (!text.isEmpty()) {
            tooltip.add(Component.literal(text));
        }
    }
}