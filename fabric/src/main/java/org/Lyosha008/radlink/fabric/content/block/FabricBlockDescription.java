package org.Lyosha008.radlink.fabric.content.block;

import com.google.gson.JsonElement;
import org.Lyosha008.radlink.CustomDefinitions;
import org.Lyosha008.radlink.TextJoiner;

public final class FabricBlockDescription {
    private FabricBlockDescription() {}

    public static String resolve(JsonElement description, CustomDefinitions.EnergyDefinition energyDefinition,
                                 long storedEnergyInRf) {
        return TextJoiner.join(description, part -> {
            if (energyDefinition == null) return part;
            long boundedEnergy = Math.max(0, Math.min(storedEnergyInRf, energyDefinition.capacityInRf()));
            int currentEnergy = energyDefinition.energyType().fromRfUnits((int) boundedEnergy);
            return part
                .replace("${block.current_energy}", Integer.toString(currentEnergy))
                .replace("${block.energy_capacity}", Integer.toString(energyDefinition.capacity()));
        });
    }
}