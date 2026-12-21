package org.Lyosha008.radlink.fabric;

import org.Lyosha008.radlink.ClientTextResolver;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class FabricDynamicTextTest {
    @Test
    void resolvesSharedVariablesAndKeepsPlayerPlaceholdersWithoutPlayerContext() {
        String text = ClientTextResolver.resolve("${var:quest} / ${global_score} / ${player}", null,
            Map.of("quest", "started", "global_score", 7));

        assertEquals("started / 7 / ${player}", text);
    }
}