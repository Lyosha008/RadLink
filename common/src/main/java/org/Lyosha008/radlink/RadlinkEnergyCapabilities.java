package org.Lyosha008.radlink;

import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.CapabilityManager;
import net.minecraftforge.common.capabilities.CapabilityToken;

public final class RadlinkEnergyCapabilities {
    public static final Capability<RadlinkEnergyStorage> ENERGY =
        CapabilityManager.get(new CapabilityToken<>() { });

    private RadlinkEnergyCapabilities() {
    }
}