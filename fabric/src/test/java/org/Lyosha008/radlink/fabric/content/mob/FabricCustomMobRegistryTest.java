package org.Lyosha008.radlink.fabric.content.mob;

import org.Lyosha008.radlink.CustomDefinitions;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class FabricCustomMobRegistryTest {
    @Test
    void normalizesMobIdsAndAcceptsSupportedBehavior() {
        CustomDefinitions.CustomMobDefinition definition = new CustomDefinitions.CustomMobDefinition();
        definition.id = "Wooden_Chicken";
        definition.behavior = "neutral";

        assertEquals("wooden_chicken", FabricCustomMobRegistry.validateDefinition(definition));
    }

    @Test
    void rejectsNamespacedIdsAndUnsupportedBehavior() {
        CustomDefinitions.CustomMobDefinition definition = new CustomDefinitions.CustomMobDefinition();
        definition.id = "example:mob";
        assertThrows(IllegalArgumentException.class, () -> FabricCustomMobRegistry.validateDefinition(definition));

        definition.id = "mob";
        definition.behavior = "aggressive";
        assertThrows(IllegalArgumentException.class, () -> FabricCustomMobRegistry.validateDefinition(definition));
    }
}