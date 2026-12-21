package org.Lyosha008.radlink.fabric.content;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class FabricContentRegistryTest {
    @Test
    void parsesEatDurationAsTicksOrUnitBasedTime() {
        assertEquals(40, FabricContentRegistry.parseEatDuration(JsonParser.parseString("40")));
        assertEquals(30, FabricContentRegistry.parseEatDuration(JsonParser.parseString("1.5s")));
        assertEquals(5, FabricContentRegistry.parseEatDuration(JsonParser.parseString("250ms")));
    }

    @Test
    void absentOrInvalidEatDurationIsHandledExplicitly() {
        assertNull(FabricContentRegistry.parseEatDuration(null));
        assertThrows(IllegalArgumentException.class,
            () -> FabricContentRegistry.parseEatDuration(JsonParser.parseString("0")));
        assertThrows(IllegalArgumentException.class,
            () -> FabricContentRegistry.parseEatDuration(JsonParser.parseString("not-a-duration")));
    }
}