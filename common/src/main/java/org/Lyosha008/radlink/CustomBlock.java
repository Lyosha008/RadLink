package org.Lyosha008.radlink;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.storage.loot.LootParams;

import java.util.List;

public class CustomBlock extends Block {
    public CustomBlock(String name, float hardness, float resistance) {
        this(BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(hardness, resistance));
    }

    public CustomBlock(Properties properties) {
        super(properties);
    }

    @SuppressWarnings("deprecation")
    @Override
    public List<ItemStack> getDrops(BlockState state, LootParams.Builder builder) {
        return CustomBlockDropSupport.ensureBlockItemDrop(state, super.getDrops(state, builder));
    }
}
