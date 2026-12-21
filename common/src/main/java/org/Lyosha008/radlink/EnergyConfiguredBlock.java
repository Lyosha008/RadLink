package org.Lyosha008.radlink;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;

import java.util.ArrayList;
import java.util.List;

interface EnergyConfiguredBlock {
    CustomDefinitions.EnergyDefinition energyDefinition();

    default List<ItemStack> preserveEnergyOnBreak(BlockState state, LootParams.Builder builder, List<ItemStack> drops) {
        if (!energyDefinition().preserveEnergyOnBreak()) {
            return drops;
        }

        BlockEntity blockEntity = builder.getParameter(LootContextParams.BLOCK_ENTITY);
        if (!(blockEntity instanceof EnergyStorageBlockEntity energyBlockEntity)) {
            return drops;
        }

        List<ItemStack> result = new ArrayList<>(drops);
        for (ItemStack drop : result) {
            if (!drop.is(state.getBlock().asItem())) {
                continue;
            }

            ItemStack chargedDrop = drop;
            if (drop.getCount() > 1) {
                drop.shrink(1);
                chargedDrop = drop.copy();
                chargedDrop.setCount(1);
                result.add(chargedDrop);
            }
            chargedDrop.getOrCreateTagElement("BlockEntityTag")
                .putInt("Energy", energyBlockEntity.energyForDrop());
            break;
        }
        return result;
    }

    default void restoreEnergyOnPlace(Level level, BlockPos pos, ItemStack stack) {
        BlockEntity blockEntity = level.getBlockEntity(pos);
        if (blockEntity instanceof EnergyStorageBlockEntity energyBlockEntity) {
            energyBlockEntity.restoreEnergyFromItem(stack);
        }
    }
}