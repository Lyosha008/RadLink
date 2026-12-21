package org.Lyosha008.radlink.fabric.content.mob;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;

class FabricCustomMobDropHandlerTest {
    @Test
    void normalizesScalarAndReversedCountRanges() {
        assertArrayEquals(new int[]{4, 4}, FabricCustomMobDropHandler.countRange(JsonParser.parseString("4"), 1));
        assertArrayEquals(new int[]{2, 8}, FabricCustomMobDropHandler.countRange(JsonParser.parseString("[8, 2]"), 1));
    }

    @Test
    void usesDefaultForMissingOrEmptyCountRange() {
        assertArrayEquals(new int[]{3, 3}, FabricCustomMobDropHandler.countRange(null, 3));
        assertArrayEquals(new int[]{3, 3}, FabricCustomMobDropHandler.countRange(JsonParser.parseString("[]"), 3));
    }
}