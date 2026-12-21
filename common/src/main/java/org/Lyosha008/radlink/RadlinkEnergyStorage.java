package org.Lyosha008.radlink;

public interface RadlinkEnergyStorage {
    EnergyType energyType();

    int energyStored();

    int maxEnergyStored();

    int maxReceive();

    int maxExtract();

    int receive(int maxReceive, boolean simulate);

    int extract(int maxExtract, boolean simulate);

    boolean canReceive();

    boolean canExtract();
}