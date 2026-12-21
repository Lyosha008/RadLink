package org.Lyosha008.radlink;

import net.minecraftforge.energy.EnergyStorage;

import java.util.function.BiConsumer;

final class ConfigurableEnergyStorage extends EnergyStorage implements RadlinkEnergyStorage {
    private final BiConsumer<Integer, Integer> changed;
    private final CustomDefinitions.EnergyDefinition definition;

    ConfigurableEnergyStorage(CustomDefinitions.EnergyDefinition definition, BiConsumer<Integer, Integer> changed) {
        super(definition.capacityInRf(), definition.maxReceiveInRf(), definition.maxExtractInRf(),
            definition.initialEnergyInRf());
        this.definition = definition;
        this.changed = changed;
    }

    @Override
    public EnergyType energyType() {
        return definition.energyType();
    }

    @Override
    public int energyStored() {
        return energyType().fromRfUnits(getEnergyStored());
    }

    @Override
    public int maxEnergyStored() {
        return definition.capacity();
    }

    @Override
    public int maxReceive() {
        return definition.maxReceiveValue();
    }

    @Override
    public int maxExtract() {
        return definition.maxExtractValue();
    }

    @Override
    public int receive(int maxReceive, boolean simulate) {
        int boundedRequest = Math.min(Math.max(0, maxReceive), maxReceive());
        return energyType().fromRfUnits(receiveEnergy(energyType().toRfUnits(boundedRequest), simulate));
    }

    @Override
    public int extract(int maxExtract, boolean simulate) {
        int boundedRequest = Math.min(Math.max(0, maxExtract), maxExtract());
        return energyType().fromRfUnits(extractEnergy(energyType().toRfUnits(boundedRequest), simulate));
    }

    @Override
    public int receiveEnergy(int maxReceive, boolean simulate) {
        int previousEnergy = energyStored();
        int received = super.receiveEnergy(maxReceive, simulate);
        if (!simulate && received > 0 && changed != null) {
            changed.accept(previousEnergy, energyStored());
        }
        return received;
    }

    @Override
    public int extractEnergy(int maxExtract, boolean simulate) {
        int previousEnergy = energyStored();
        int extracted = super.extractEnergy(maxExtract, simulate);
        if (!simulate && extracted > 0 && changed != null) {
            changed.accept(previousEnergy, energyStored());
        }
        return extracted;
    }

    void setStoredEnergy(int value) {
        energy = Math.max(0, Math.min(capacity, value));
    }

    boolean addInternalEnergy(int amount) {
        if (amount <= 0) {
            return false;
        }

        int amountInRf;
        try {
            amountInRf = energyType().toRfUnits(amount);
        } catch (ArithmeticException exception) {
            return false;
        }
        if (capacity - energy < amountInRf) {
            return false;
        }

        int previousEnergy = energyStored();
        energy += amountInRf;
        if (changed != null) {
            changed.accept(previousEnergy, energyStored());
        }
        return true;
    }
}