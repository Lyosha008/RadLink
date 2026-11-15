package org.Lyosha008.radlink;

import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.state.BlockState;

public class CustomCropBlockItem extends CustomBlockItem {
    private final CustomCropBlock crop;

    public CustomCropBlockItem(CustomCropBlock crop, String id, String customName, int maxStackSize) {
        super(crop, id, customName, maxStackSize);
        this.crop = crop;
    }

    @Override
    protected boolean placeBlock(BlockPlaceContext context, BlockState state) {
        return crop.placeCrop(context, state);
    }
}
