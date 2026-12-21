package org.Lyosha008.radlink.fabric.content.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.storage.loot.LootParams;
import org.Lyosha008.radlink.CustomDefinitions;

import java.util.List;

public final class FabricCustomDirectionalBlock extends HorizontalDirectionalBlock implements EntityBlock, FabricEnergyBlock {
    private final CustomDefinitions.EnergyDefinition energyDefinition;

    public FabricCustomDirectionalBlock(Properties properties, CustomDefinitions.EnergyDefinition energyDefinition) {
        super(properties);
        this.energyDefinition = energyDefinition;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return energyDefinition == null ? null : new FabricEnergyBlockEntity(pos, state);
    }

    @Override
    public CustomDefinitions.EnergyDefinition energyDefinition() {
        return energyDefinition;
    }

    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return MapCodec.unit(this);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        FabricEnergyBlock.restoreEnergyOnPlace(level, pos, stack);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @SuppressWarnings("deprecation")
    @Override
    public List<ItemStack> getDrops(BlockState state, LootParams.Builder builder) {
        return FabricEnergyBlock.preserveEnergyOnBreak(state, builder, List.of(new ItemStack(this)), energyDefinition);
    }
}