package org.Lyosha008.radlink;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.energy.IEnergyStorage;

import java.util.EnumMap;
import java.util.Map;

public class EnergyStorageBlockEntity extends BlockEntity {
    private final CustomDefinitions.EnergyDefinition energyDefinition;
    private final ConfigurableEnergyStorage energyStorage;
    private final LazyOptional<IEnergyStorage> forgeEnergyCapability;
    private final LazyOptional<RadlinkEnergyStorage> radlinkEnergyCapability;
    private final Map<Direction, SideCapabilities> sidedCapabilities = new EnumMap<>(Direction.class);
    private SideCapabilities unsidedCapabilities;

    public EnergyStorageBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
        energyDefinition = ((EnergyConfiguredBlock) state.getBlock()).energyDefinition();
        energyStorage = new ConfigurableEnergyStorage(energyDefinition, this::onEnergyChanged);
        forgeEnergyCapability = LazyOptional.of(() -> energyStorage);
        radlinkEnergyCapability = LazyOptional.of(() -> energyStorage);
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.putInt("Energy", energyStorage.getEnergyStored());
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        energyStorage.setStoredEnergy(tag.getInt("Energy"));
    }

    int energyForDrop() {
        return energyStorage.getEnergyStored();
    }

    boolean addEnergyInternally(int amount) {
        return energyStorage.addInternalEnergy(amount);
    }

    private void onEnergyChanged(int previousEnergy, int currentEnergy) {
        setChanged();
        if (level instanceof ServerLevel serverLevel) {
            ScriptEngine.processBlockEnergyChange(serverLevel, worldPosition, getBlockState(), previousEnergy,
                currentEnergy, energyStorage.maxEnergyStored());
        }
    }

    void restoreEnergyFromItem(ItemStack stack) {
        stack.getCapability(RadlinkEnergyCapabilities.ENERGY).ifPresent(itemEnergy -> {
            int storedEnergy = energyStorage.energyType().toRfUnits(itemEnergy.energyStored());
            energyStorage.setStoredEnergy(storedEnergy);
            setChanged();
        });
    }

    @Override
    public <T> LazyOptional<T> getCapability(Capability<T> capability, Direction side) {
        if (energyDefinition.hasSideRestrictions()) {
            SideCapabilities capabilities = capabilitiesForSide(side);
            if (capability == RadlinkEnergyCapabilities.ENERGY) {
                return capabilities.radlink.cast();
            }
            if (capability == ForgeCapabilities.ENERGY && energyStorage.energyType().supportsForgeEnergy()) {
                return capabilities.forge.cast();
            }
        }
        if (capability == RadlinkEnergyCapabilities.ENERGY) {
            return radlinkEnergyCapability.cast();
        }
        if (capability == ForgeCapabilities.ENERGY && energyStorage.energyType().supportsForgeEnergy()) {
            return forgeEnergyCapability.cast();
        }
        return super.getCapability(capability, side);
    }

    private SideCapabilities capabilitiesForSide(Direction side) {
        if (side == null) {
            if (unsidedCapabilities == null) {
                unsidedCapabilities = createSideCapabilities(null);
            }
            return unsidedCapabilities;
        }
        return sidedCapabilities.computeIfAbsent(side, this::createSideCapabilities);
    }

    private SideCapabilities createSideCapabilities(Direction side) {
        SideRestrictedEnergyStorage storage = new SideRestrictedEnergyStorage(energyStorage,
            () -> energyDefinition.allowsReceptionFrom(side, getBlockFacing()),
            () -> energyDefinition.allowsExtractionFrom(side, getBlockFacing()));
        return new SideCapabilities(LazyOptional.of(() -> storage), LazyOptional.of(() -> storage));
    }

    private Direction getBlockFacing() {
        return getBlockState().hasProperty(HorizontalDirectionalBlock.FACING)
            ? getBlockState().getValue(HorizontalDirectionalBlock.FACING) : null;
    }

    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        forgeEnergyCapability.invalidate();
        radlinkEnergyCapability.invalidate();
        sidedCapabilities.values().forEach(SideCapabilities::invalidate);
        sidedCapabilities.clear();
        if (unsidedCapabilities != null) {
            unsidedCapabilities.invalidate();
            unsidedCapabilities = null;
        }
    }

    private record SideCapabilities(LazyOptional<IEnergyStorage> forge, LazyOptional<RadlinkEnergyStorage> radlink) {
        private void invalidate() {
            forge.invalidate();
            radlink.invalidate();
        }
    }
}