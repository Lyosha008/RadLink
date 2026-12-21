package org.Lyosha008.radlink.fabric.content.block;

import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import org.Lyosha008.radlink.CustomDefinitions;
import org.Lyosha008.radlink.ScriptEngine;
import team.reborn.energy.api.EnergyStorage;
import team.reborn.energy.api.base.SimpleSidedEnergyContainer;
import java.util.List;

public final class FabricEnergyBlockEntity extends BlockEntity {
    public static BlockEntityType<FabricEnergyBlockEntity> TYPE;

    private final CustomDefinitions.EnergyDefinition definition;
    public final SimpleSidedEnergyContainer energyStorage;
    private long lastNotifiedEnergy;

    public FabricEnergyBlockEntity(BlockPos pos, BlockState state) {
        super(TYPE, pos, state);
        definition = ((FabricEnergyBlock) state.getBlock()).energyDefinition();
        energyStorage = new SimpleSidedEnergyContainer() {
            @Override
            public long getCapacity() {
                return definition.capacityInRf();
            }

            @Override
            public long getMaxInsert(Direction side) {
                return definition.allowsReceptionFrom(side, blockFacing())
                    ? definition.maxReceiveInRf() : 0;
            }

            @Override
            public long getMaxExtract(Direction side) {
                return definition.allowsExtractionFrom(side, blockFacing())
                    ? definition.maxExtractInRf() : 0;
            }

            @Override
            protected void onFinalCommit() {
                setChanged();
                long currentEnergy = energyStorage.amount;
                long previousEnergy = lastNotifiedEnergy;
                lastNotifiedEnergy = currentEnergy;
                if (level instanceof net.minecraft.server.level.ServerLevel serverLevel) {
                    ScriptEngine.processBlockEnergyChange(serverLevel, worldPosition, getBlockState(),
                        clamp(previousEnergy), clamp(currentEnergy), clamp(energyStorage.getCapacity()));
                }
            }
        };
        energyStorage.amount = definition.initialEnergyInRf();
        lastNotifiedEnergy = energyStorage.amount;
    }

    public static void register(List<Block> energyBlocks) {
        if (energyBlocks.isEmpty()) {
            return;
        }
        TYPE = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE,
            new ResourceLocation("radlink", "energy_storage"),
            FabricBlockEntityTypeBuilder.create(FabricEnergyBlockEntity::new,
                energyBlocks.toArray(Block[]::new)).build(null));
        EnergyStorage.SIDED.registerForBlockEntity(
            (blockEntity, side) -> blockEntity.energyStorage.getSideStorage(side), TYPE);
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.putLong("Energy", energyStorage.amount);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        energyStorage.amount = Math.max(0, Math.min(energyStorage.getCapacity(), tag.getLong("Energy")));
        lastNotifiedEnergy = energyStorage.amount;
    }

    public void restoreEnergyFromItem(net.minecraft.world.item.ItemStack stack) {
        CompoundTag blockEntityTag = stack.getTagElement("BlockEntityTag");
        if (blockEntityTag == null || !blockEntityTag.contains("Energy")) {
            return;
        }

        energyStorage.amount = Math.max(0, Math.min(energyStorage.getCapacity(), blockEntityTag.getLong("Energy")));
        lastNotifiedEnergy = energyStorage.amount;
        setChanged();
    }

    public String energyType() {
        return definition.energyType().name();
    }

    public boolean addEnergyInternal(int amount) {
        if (amount <= 0) return false;
        int amountInRf;
        try {
            amountInRf = definition.energyType().toRfUnits(amount);
        } catch (ArithmeticException exception) {
            return false;
        }
        long previous = energyStorage.amount;
        long updated = Math.min(energyStorage.getCapacity(), previous + amountInRf);
        if (updated == previous) return false;
        energyStorage.amount = updated;
        lastNotifiedEnergy = updated;
        setChanged();
        if (level instanceof net.minecraft.server.level.ServerLevel serverLevel) {
            ScriptEngine.processBlockEnergyChange(serverLevel, worldPosition, getBlockState(), clamp(previous),
                clamp(updated), clamp(energyStorage.getCapacity()));
        }
        return true;
    }

    private static int clamp(long value) {
        return (int) Math.max(0, Math.min(Integer.MAX_VALUE, value));
    }

    private Direction blockFacing() {
        Property<?> facing = HorizontalDirectionalBlock.FACING;
        return getBlockState().hasProperty(facing)
            ? getBlockState().getValue(HorizontalDirectionalBlock.FACING) : null;
    }
}