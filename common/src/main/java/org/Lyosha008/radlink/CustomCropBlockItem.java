package org.Lyosha008.radlink;

import com.google.gson.JsonElement;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.state.BlockState;

public class CustomCropBlockItem extends CustomBlockItem {
    private final CustomCropBlock crop;

    public CustomCropBlockItem(
        CustomCropBlock crop,
        String id,
        String customName,
        int maxStackSize,
        JsonElement description
    ) {
        super(crop, id, customName, maxStackSize, description, null);
        this.crop = crop;
    }

    @Override
    protected boolean placeBlock(BlockPlaceContext context, BlockState state) {
        return crop.placeCrop(context, state);
    }
}
