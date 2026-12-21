package org.Lyosha008.radlink.fabric.content.block;

import com.google.gson.JsonElement;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.state.BlockState;
import org.Lyosha008.radlink.CustomDefinitions;

public final class FabricCustomCropBlockItem extends FabricCustomBlockItem {
    private final FabricCustomCropBlock crop;

    public FabricCustomCropBlockItem(FabricCustomCropBlock crop, Properties properties, String displayName,
                                     JsonElement description,
                                     CustomDefinitions.EnergyDefinition energyDefinition) {
        super(crop, properties, displayName, description, energyDefinition);
        this.crop = crop;
    }

    @Override
    protected boolean placeBlock(BlockPlaceContext context, BlockState state) {
        return crop.placeCrop(context);
    }
}