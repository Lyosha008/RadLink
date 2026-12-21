package org.Lyosha008.radlink.fabric.content.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.storage.loot.LootParams;

import java.util.ArrayList;
import java.util.List;

public final class FabricCustomCropBlock extends CropBlock {
    public static final IntegerProperty PART = IntegerProperty.create("part", 0, 63);

    private final ResourceLocation id;
    private final ResourceLocation harvestItem;
    private final ResourceLocation plantOn;
    private final int stages;
    private final boolean bonemealEnabled;
    private final boolean mobsCanTrample;
    private final int width;
    private final int height;
    private final int depth;

    public FabricCustomCropBlock(ResourceLocation id, ResourceLocation harvestItem, ResourceLocation plantOn,
                                 int stages, boolean bonemealEnabled, boolean mobsCanTrample,
                                 int width, int height, int depth,
                                 Properties properties) {
        super(properties.randomTicks());
        this.id = id;
        this.harvestItem = harvestItem;
        this.plantOn = plantOn;
        this.stages = stages;
        this.bonemealEnabled = bonemealEnabled;
        this.mobsCanTrample = mobsCanTrample;
        this.width = width;
        this.height = height;
        this.depth = depth;
        registerDefaultState(defaultBlockState().setValue(PART, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<net.minecraft.world.level.block.Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(PART);
    }

    @Override
    public int getMaxAge() {
        return stages - 1;
    }

    public boolean mobsCanTrample() {
        return mobsCanTrample;
    }

    @SuppressWarnings("deprecation")
    @Override
    protected Item getBaseSeedId() {
        return BuiltInRegistries.ITEM.get(id);
    }

    @Override
    protected boolean mayPlaceOn(BlockState state, BlockGetter level, BlockPos pos) {
        return plantOn.equals(BuiltInRegistries.BLOCK.getKey(state.getBlock()));
    }

    @Override
    public boolean isRandomlyTicking(BlockState state) {
        return state.getValue(PART) == 0 && super.isRandomlyTicking(state);
    }

    @Override
    public void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (state.getValue(PART) != 0) {
            return;
        }
        int previousAge = getAge(state);
        super.randomTick(state, level, pos, random);
        BlockState updatedRoot = level.getBlockState(pos);
        if (updatedRoot.getBlock() == this && getAge(updatedRoot) != previousAge) {
            updateParts(level, pos, getAge(updatedRoot));
        }
    }

    public boolean isValidBonemealTarget(LevelReader level, BlockPos pos, BlockState state) {
        return isValidBonemealTarget((BlockGetter) level, pos, state);
    }

    public boolean isValidBonemealTarget(BlockGetter level, BlockPos pos, BlockState state) {
        if (!bonemealEnabled) {
            return false;
        }
        BlockPos rootPos = getRootPos(pos, state);
        BlockState root = level.getBlockState(rootPos);
        return root.getBlock() == this && root.getValue(PART) == 0 && !isMaxAge(root);
    }

    @Override
    public boolean isBonemealSuccess(Level level, RandomSource random, BlockPos pos, BlockState state) {
        return bonemealEnabled;
    }

    @Override
    public void performBonemeal(ServerLevel level, RandomSource random, BlockPos pos, BlockState state) {
        BlockPos rootPos = getRootPos(pos, state);
        BlockState root = level.getBlockState(rootPos);
        if (root.getBlock() != this || root.getValue(PART) != 0) {
            return;
        }
        super.performBonemeal(level, random, rootPos, root);
        BlockState grownRoot = level.getBlockState(rootPos);
        if (grownRoot.getBlock() == this) {
            updateParts(level, rootPos, getAge(grownRoot));
        }
    }

    @Override
    public boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        BlockPos rootPos = getRootPos(pos, state);
        BlockState root = level.getBlockState(rootPos);
        return root.getBlock() == this && root.getValue(PART) == 0
            && super.canSurvive(root, level, rootPos);
    }

    @SuppressWarnings("deprecation")
    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moving) {
        super.onRemove(state, level, pos, newState, moving);
        if (newState.getBlock() == this) {
            return;
        }
        BlockPos rootPos = getRootPos(pos, state);
        for (int part = 0; part < getPartCount(); part++) {
            BlockPos partPos = getPartPos(rootPos, part);
            if (!partPos.equals(pos) && level.getBlockState(partPos).getBlock() == this) {
                level.setBlock(partPos, Blocks.AIR.defaultBlockState(), 35);
            }
        }
    }

    public boolean placeCrop(net.minecraft.world.item.context.BlockPlaceContext context) {
        Level level = context.getLevel();
        BlockPos rootPos = context.getClickedPos();
        BlockState rootState = getPartState(0, 0);
        if (!plantOn.equals(BuiltInRegistries.BLOCK.getKey(level.getBlockState(rootPos.below()).getBlock()))
            || !super.canSurvive(rootState, level, rootPos)) {
            return false;
        }
        for (int part = 0; part < getPartCount(); part++) {
            BlockPos partPos = getPartPos(rootPos, part);
            if (!level.isInWorldBounds(partPos) || !level.getBlockState(partPos).canBeReplaced()) {
                return false;
            }
            BlockState partState = getPartState(0, part);
            if (!level.isUnobstructed(partState, partPos, context.getPlayer() == null
                ? net.minecraft.world.phys.shapes.CollisionContext.empty()
                : net.minecraft.world.phys.shapes.CollisionContext.of(context.getPlayer()))) {
                return false;
            }
        }
        int placed = 0;
        for (; placed < getPartCount(); placed++) {
            if (!level.setBlock(getPartPos(rootPos, placed), getPartState(0, placed), 11)) {
                break;
            }
        }
        if (placed == getPartCount()) {
            return true;
        }
        for (int rollback = 0; rollback < placed; rollback++) {
            level.setBlock(getPartPos(rootPos, rollback), Blocks.AIR.defaultBlockState(), 35);
        }
        return false;
    }

    @SuppressWarnings("deprecation")
    @Override
    public List<ItemStack> getDrops(BlockState state, LootParams.Builder builder) {
        List<ItemStack> drops = new ArrayList<>(2);
        Item seed = BuiltInRegistries.ITEM.get(id);
        if (seed != net.minecraft.world.item.Items.AIR) {
            drops.add(new ItemStack(seed));
        }
        if (state.getValue(AGE) >= getMaxAge()) {
            Item harvest = BuiltInRegistries.ITEM.get(harvestItem);
            if (harvest != net.minecraft.world.item.Items.AIR) {
                drops.add(new ItemStack(harvest));
            }
        }
        return drops;
    }

    public BlockState getPartState(int age, int part) {
        return getStateForAge(age).setValue(PART, part);
    }

    private int getPartCount() {
        return width * height * depth;
    }

    private BlockPos getPartPos(BlockPos rootPos, int part) {
        int x = part % width;
        int z = (part / width) % depth;
        int y = part / (width * depth);
        return rootPos.offset(x, y, z);
    }

    private BlockPos getRootPos(BlockPos pos, BlockState state) {
        int part = state.getValue(PART);
        int x = part % width;
        int z = (part / width) % depth;
        int y = part / (width * depth);
        return pos.offset(-x, -y, -z);
    }

    private void updateParts(Level level, BlockPos rootPos, int age) {
        for (int part = 1; part < getPartCount(); part++) {
            BlockPos partPos = getPartPos(rootPos, part);
            if (level.getBlockState(partPos).getBlock() == this) {
                level.setBlock(partPos, getPartState(age, part), 2);
            }
        }
    }
}