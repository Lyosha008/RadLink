package org.Lyosha008.radlink.fabric.content.block;

import com.google.gson.JsonParser;
import org.Lyosha008.radlink.CustomDefinitions;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class FabricBlockDescriptionTest {
    @Test
    void joinsDescriptionAndResolvesStoredEnergyInConfiguredUnits() {
        CustomDefinitions.EnergyDefinition energy = new CustomDefinitions.EnergyDefinition(
            "AE", 10, null, null, null, true);

        String text = FabricBlockDescription.resolve(JsonParser.parseString("""
            ["Charge: ", "${block.current_energy}", "/", "${block.energy_capacity}"]
            """), energy, 31);

        assertEquals("Charge: 7/10", text);
    }

    @Test
    void supportsRemSymAndClampsStoredEnergyToCapacity() {
        CustomDefinitions.EnergyDefinition energy = new CustomDefinitions.EnergyDefinition(
            "FE", 10, null, null, null, true);

        String text = FabricBlockDescription.resolve(JsonParser.parseString("""
            ["Energy 123", {"RemSym": 2}, " (${block.current_energy})"]
            """), energy, 100);

        assertEquals("Energy 1 (10)", text);
    }
}