package org.Lyosha008.radlink;

import net.minecraftforge.energy.IEnergyStorage;

import java.util.function.BooleanSupplier;

final class SideRestrictedEnergyStorage implements IEnergyStorage, RadlinkEnergyStorage {
    private final ConfigurableEnergyStorage storage;
    private final BooleanSupplier canReceiveFromSide;
    private final BooleanSupplier canExtractFromSide;

    SideRestrictedEnergyStorage(ConfigurableEnergyStorage storage, BooleanSupplier canExtractFromSide) {
        this(storage, storage::canReceive, canExtractFromSide);
    }

    SideRestrictedEnergyStorage(ConfigurableEnergyStorage storage, BooleanSupplier canReceiveFromSide,
                                BooleanSupplier canExtractFromSide) {
        this.storage = storage;
        this.canReceiveFromSide = canReceiveFromSide;
        this.canExtractFromSide = canExtractFromSide;
    }

    @Override
    public int receiveEnergy(int maxReceive, boolean simulate) {
        return canReceive() ? storage.receiveEnergy(maxReceive, simulate) : 0;
    }

    @Override
    public int extractEnergy(int maxExtract, boolean simulate) {
        return canExtract() ? storage.extractEnergy(maxExtract, simulate) : 0;
    }

    @Override
    public int getEnergyStored() {
        return storage.getEnergyStored();
    }

    @Override
    public int getMaxEnergyStored() {
        return storage.getMaxEnergyStored();
    }

    @Override
    public boolean canExtract() {
        return storage.canExtract() && canExtractFromSide.getAsBoolean();
    }

    @Override
    public boolean canReceive() {
        return storage.canReceive() && canReceiveFromSide.getAsBoolean();
    }

    @Override
    public EnergyType energyType() {
        return storage.energyType();
    }

    @Override
    public int energyStored() {
        return storage.energyStored();
    }

    @Override
    public int maxEnergyStored() {
        return storage.maxEnergyStored();
    }

    @Override
    public int maxReceive() {
        return canReceive() ? storage.maxReceive() : 0;
    }

    @Override
    public int maxExtract() {
        return canExtract() ? storage.maxExtract() : 0;
    }

    @Override
    public int receive(int maxReceive, boolean simulate) {
        return canReceive() ? storage.receive(maxReceive, simulate) : 0;
    }

    @Override
    public int extract(int maxExtract, boolean simulate) {
        return canExtract() ? storage.extract(maxExtract, simulate) : 0;
    }
}