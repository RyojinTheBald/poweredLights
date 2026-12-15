package com.poweredlights.power;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.function.ToDoubleFunction;
import org.junit.jupiter.api.Test;

class PowerGateTest {
    private static final int DEBOUNCE = 10;
    private static final ToDoubleFunction<PowerSource> MIN = source -> source == PowerSource.POWERGRID ? 100.0 : 200.0;

    @Test
    void litTruthTable() {
        // normallyOn, redstonePowered, energized -> lit
        assertFalse(PowerGate.lit(false, false, false));
        assertFalse(PowerGate.lit(false, false, true));
        assertFalse(PowerGate.lit(false, true, false));
        assertTrue(PowerGate.lit(false, true, true));
        assertFalse(PowerGate.lit(true, false, false));
        assertTrue(PowerGate.lit(true, false, true));
        assertFalse(PowerGate.lit(true, true, false));
        assertFalse(PowerGate.lit(true, true, true));
    }

    @Test
    void requirementInactiveIsEnergizedImmediately() {
        PowerGate gate = new PowerGate(DEBOUNCE);
        assertTrue(gate.tick(false, MIN));
        assertTrue(gate.energized());
    }

    @Test
    void activeWithNoReportsStaysDark() {
        PowerGate gate = new PowerGate(DEBOUNCE);
        for (int i = 0; i < 100; i++) {
            assertFalse(gate.tick(true, MIN));
        }
    }

    @Test
    void energizesOnlyAfterDebounce() {
        PowerGate gate = new PowerGate(DEBOUNCE);
        for (int i = 1; i < DEBOUNCE; i++) {
            gate.report(PowerSource.POWERGRID, 120.0);
            assertFalse(gate.tick(true, MIN), "tick " + i);
        }
        gate.report(PowerSource.POWERGRID, 120.0);
        assertTrue(gate.tick(true, MIN));
    }

    @Test
    void dropsOnlyAfterDebounceWhenVoltageFalls() {
        PowerGate gate = energizedGate();
        for (int i = 1; i < DEBOUNCE; i++) {
            gate.report(PowerSource.POWERGRID, 0.0);
            assertTrue(gate.tick(true, MIN), "tick " + i);
        }
        gate.report(PowerSource.POWERGRID, 0.0);
        assertFalse(gate.tick(true, MIN));
    }

    @Test
    void hoveringVoltageDoesNotToggle() {
        PowerGate dark = new PowerGate(DEBOUNCE);
        PowerGate bright = energizedGate();
        for (int i = 0; i < 200; i++) {
            double volts = i % 2 == 0 ? 101.0 : 99.0;
            dark.report(PowerSource.POWERGRID, volts);
            bright.report(PowerSource.POWERGRID, volts);
            assertFalse(dark.tick(true, MIN), "dark gate toggled at tick " + i);
            assertTrue(bright.tick(true, MIN), "bright gate toggled at tick " + i);
        }
    }

    @Test
    void eachSourceIsJudgedAgainstItsOwnMinimum() {
        PowerGate grid = new PowerGate(DEBOUNCE);
        PowerGate cee = new PowerGate(DEBOUNCE);
        PowerGate ceeTooLow = new PowerGate(DEBOUNCE);
        boolean gridOn = false;
        boolean ceeOn = false;
        boolean lowOn = false;
        for (int i = 0; i < DEBOUNCE; i++) {
            grid.report(PowerSource.POWERGRID, 100.0);
            cee.report(PowerSource.CEE, 200.0);
            ceeTooLow.report(PowerSource.CEE, 150.0);
            gridOn = grid.tick(true, MIN);
            ceeOn = cee.tick(true, MIN);
            lowOn = ceeTooLow.tick(true, MIN);
        }
        assertTrue(gridOn, "Power Grid alone at its minimum should energize");
        assertTrue(ceeOn, "CEE alone at its minimum should energize");
        assertFalse(lowOn, "CEE below its own minimum must not energize");
    }

    @Test
    void negativeVoltageCountsByMagnitude() {
        PowerGate gate = new PowerGate(DEBOUNCE);
        boolean on = false;
        for (int i = 0; i < DEBOUNCE; i++) {
            gate.report(PowerSource.POWERGRID, -120.0);
            on = gate.tick(true, MIN);
        }
        assertTrue(on);
    }

    @Test
    void reportStaysValidAcrossSkippedTicksThenExpires() {
        PowerGate gate = energizedGate();
        // A source that reports only every 5th tick keeps the lamp on.
        for (int i = 0; i < 100; i++) {
            if (i % 5 == 0) {
                gate.report(PowerSource.CEE, 250.0);
            }
            assertTrue(gate.tick(true, MIN), "tick " + i);
        }
        // Once it stops reporting altogether the lamp goes dark after the stale window plus debounce.
        boolean on = true;
        int ticks = 0;
        while (on && ticks < 1000) {
            on = gate.tick(true, MIN);
            ticks++;
        }
        assertFalse(on);
        assertEquals(PowerGate.STALE_TICKS + DEBOUNCE, ticks + 4, 5,
                "should go dark roughly STALE_TICKS + debounce after the last report");
    }

    @Test
    void syncSetsStateWithoutDebounce() {
        PowerGate gate = new PowerGate(DEBOUNCE);
        gate.sync(true);
        assertTrue(gate.energized());
        gate.report(PowerSource.POWERGRID, 150.0);
        assertTrue(gate.tick(true, MIN));
    }

    private static PowerGate energizedGate() {
        PowerGate gate = new PowerGate(DEBOUNCE);
        for (int i = 0; i < DEBOUNCE; i++) {
            gate.report(PowerSource.POWERGRID, 150.0);
            gate.tick(true, MIN);
        }
        assertTrue(gate.energized());
        return gate;
    }
}
