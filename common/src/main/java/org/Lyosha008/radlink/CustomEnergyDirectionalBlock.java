package org.Lyosha008.radlink;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;

import java.util.List;

public class CustomEnergyDirectionalBlock extends CustomDirectionalBlock implements EntityBlock, EnergyConfiguredBlock {
    private final CustomDefinitions.EnergyDefinition energyDefinition;

    public CustomEnergyDirectionalBlock(Properties properties, CustomDefinitions.EnergyDefinition energyDefinition) {
        super(properties);
        this.energyDefinition = energyDefinition;
    }

    @Override
    public CustomDefinitions.EnergyDefinition energyDefinition() {
        return energyDefinition;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new EnergyStorageBlockEntity(Radlink.ENERGY_STORAGE_BLOCK_ENTITY.get(), pos, state);
    }

    @SuppressWarnings("deprecation")
    @Override
    public List<ItemStack> getDrops(BlockState state, LootParams.Builder builder) {
        return preserveEnergyOnBreak(state, builder, super.getDrops(state, builder));
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        restoreEnergyOnPlace(level, pos, stack);
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return MapCodec.unit(this);
    }
}