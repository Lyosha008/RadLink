package org.Lyosha008.radlink;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;

final class CustomBlockDropSupport {
    private CustomBlockDropSupport() {
    }

    static List<ItemStack> ensureBlockItemDrop(BlockState state, List<ItemStack> drops) {
        Item blockItem = state.getBlock().asItem();
        if (blockItem == Items.AIR || drops.stream().anyMatch(drop -> drop.is(blockItem))) {
            return drops;
        }

        List<ItemStack> result = new ArrayList<>(drops);
        result.add(new ItemStack(blockItem));
        return result;
    }
}