package org.Lyosha008.radlink;

import java.util.Locale;

public enum EnergyType {
    AE(4, false),
    FE(1, true),
    RF(1, true);

    private final int rfPerUnit;
    private final boolean forgeEnergyCompatible;

    EnergyType(int rfPerUnit, boolean forgeEnergyCompatible) {
        this.rfPerUnit = rfPerUnit;
        this.forgeEnergyCompatible = forgeEnergyCompatible;
    }

    public static EnergyType parse(String value) {
        if (value == null || value.isBlank()) {
            return FE;
        }
        try {
            return valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("Unsupported energy type '" + value + "'. Supported types: AE, FE, RF.");
        }
    }

    public int toRfUnits(int amount) {
        return Math.multiplyExact(amount, rfPerUnit);
    }

    public int fromRfUnits(int amount) {
        return amount / rfPerUnit;
    }

    int rfPerUnit() {
        return rfPerUnit;
    }

    public boolean supportsForgeEnergy() {
        return forgeEnergyCompatible;
    }
}