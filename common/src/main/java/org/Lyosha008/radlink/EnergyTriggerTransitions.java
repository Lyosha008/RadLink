package org.Lyosha008.radlink;

import java.util.ArrayList;
import java.util.List;

final class EnergyTriggerTransitions {
    private EnergyTriggerTransitions() {
    }

    static List<String> forTransition(int previousEnergy, int currentEnergy, int capacity) {
        List<String> triggers = new ArrayList<>(1);
        if (capacity > 0 && previousEnergy < capacity && currentEnergy >= capacity) {
            triggers.add("energy_full");
        }
        if (previousEnergy > 0 && currentEnergy <= 0) {
            triggers.add("energy_empty");
        }
        return triggers;
    }
}