package org.Lyosha008.radlink.fabric.content.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import org.Lyosha008.radlink.CustomDefinitions;

import java.util.List;

public final class FabricCustomBlock extends Block implements EntityBlock, FabricEnergyBlock {
    private final CustomDefinitions.EnergyDefinition energyDefinition;

    public FabricCustomBlock(BlockBehaviour.Properties properties, CustomDefinitions.EnergyDefinition energyDefinition) {
        super(properties);
        this.energyDefinition = energyDefinition;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return energyDefinition == null ? null : new FabricEnergyBlockEntity(pos, state);
    }

    @Override
    public CustomDefinitions.EnergyDefinition energyDefinition() {
        return energyDefinition;
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        FabricEnergyBlock.restoreEnergyOnPlace(level, pos, stack);
    }

    @SuppressWarnings("deprecation")
    @Override
    public List<ItemStack> getDrops(BlockState state, LootParams.Builder builder) {
        return FabricEnergyBlock.preserveEnergyOnBreak(state, builder, List.of(new ItemStack(this)), energyDefinition);
    }
}