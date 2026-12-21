package org.Lyosha008.radlink;

import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.capabilities.ICapabilitySerializable;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.energy.IEnergyStorage;

final class EnergyItemCapability implements ICapabilitySerializable<CompoundTag> {
    private final ConfigurableEnergyStorage storage;
    private final LazyOptional<IEnergyStorage> forgeEnergy;
    private final LazyOptional<RadlinkEnergyStorage> radlinkEnergy;

    EnergyItemCapability(CustomDefinitions.EnergyDefinition definition, ItemStack stack) {
        storage = new ConfigurableEnergyStorage(definition, (previousEnergy, currentEnergy) ->
            ScriptEngine.processItemEnergyChange(stack, previousEnergy, currentEnergy, definition.capacity()));
        CompoundTag blockEntityTag = stack.getTagElement("BlockEntityTag");
        if (blockEntityTag != null && blockEntityTag.contains("Energy")) {
            storage.setStoredEnergy(blockEntityTag.getInt("Energy"));
        }
        forgeEnergy = LazyOptional.of(() -> storage);
        radlinkEnergy = LazyOptional.of(() -> storage);
    }

    @Override
    public <T> LazyOptional<T> getCapability(Capability<T> capability, Direction side) {
        if (capability == RadlinkEnergyCapabilities.ENERGY) {
            return radlinkEnergy.cast();
        }
        if (capability == ForgeCapabilities.ENERGY && storage.energyType().supportsForgeEnergy()) {
            return forgeEnergy.cast();
        }
        return LazyOptional.empty();
    }

    @Override
    public CompoundTag serializeNBT() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("Energy", storage.getEnergyStored());
        return tag;
    }

    @Override
    public void deserializeNBT(CompoundTag tag) {
        storage.setStoredEnergy(tag.getInt("Energy"));
    }

    void invalidate() {
        forgeEnergy.invalidate();
        radlinkEnergy.invalidate();
    }
}