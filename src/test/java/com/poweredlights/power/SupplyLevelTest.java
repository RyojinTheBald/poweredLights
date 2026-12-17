package com.poweredlights.power;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class SupplyLevelTest {
    private static final double START = 100.0;
    private static final double FULL = 250.0;

    @Test
    void belowTheStartingVoltageThereIsNoLight() {
        assertEquals(0, SupplyLevel.of(0.0, START, FULL));
        assertEquals(0, SupplyLevel.of(99.9, START, FULL));
    }

    @Test
    void theLampStartsToLightAtTheStartingVoltage() {
        assertEquals(1, SupplyLevel.of(100.0, START, FULL));
        assertEquals(1, SupplyLevel.of(109.9, START, FULL));
    }

    @Test
    void everyTenVoltsIsOneMoreStep() {
        for (int step = 1; step <= 15; step++) {
            double middle = START + 10.0 * (step - 1) + 5.0;
            assertEquals(step, SupplyLevel.of(middle, START, FULL), middle + " V");
        }
        assertEquals(2, SupplyLevel.of(110.0, START, FULL));
        assertEquals(8, SupplyLevel.of(175.0, START, FULL));
        assertEquals(14, SupplyLevel.of(239.9, START, FULL));
    }

    @Test
    void theFullVoltageAndAnythingAboveItIsFullBrightness() {
        assertEquals(15, SupplyLevel.of(240.0, START, FULL));
        assertEquals(15, SupplyLevel.of(250.0, START, FULL));
        assertEquals(15, SupplyLevel.of(10_000.0, START, FULL));
    }

    @Test
    void aFullVoltageAtOrBelowTheStartMeansNoDimming() {
        assertEquals(0, SupplyLevel.of(99.0, 100.0, 100.0));
        assertEquals(15, SupplyLevel.of(100.0, 100.0, 100.0));
        assertEquals(15, SupplyLevel.of(100.0, 100.0, 50.0));
    }
}
