package com.poweredlights.power;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class PowerGateTest {
    private static final int DEBOUNCE = 10;
    /** Power Grid lamps light from 100 V and are full at 250 V; CEE lamps from 200 V to 350 V. */
    private static final PowerGate.Rule RULE = (source, volts) -> source == PowerSource.POWERGRID
            ? SupplyLevel.of(volts, 100.0, 250.0) : SupplyLevel.of(volts, 200.0, 350.0);

    @Test
    void brightnessIsTheSupplyLevelWhileTheRedstoneConditionHolds() {
        // normallyOn, redstonePowered, supply -> brightness
        assertEquals(0, PowerGate.brightness(false, false, 15));
        assertEquals(9, PowerGate.brightness(false, true, 9));
        assertEquals(0, PowerGate.brightness(false, true, 0));
        assertEquals(9, PowerGate.brightness(true, false, 9));
        assertEquals(0, PowerGate.brightness(true, false, 0));
        assertEquals(0, PowerGate.brightness(true, true, 15));
    }

    @Test
    void requirementInactiveIsFullImmediately() {
        PowerGate gate = new PowerGate(DEBOUNCE);
        assertEquals(15, gate.tick(false, RULE));
        assertEquals(15, gate.level());
    }

    @Test
    void activeWithNoReportsStaysDark() {
        PowerGate gate = new PowerGate(DEBOUNCE);
        for (int i = 0; i < 100; i++) {
            assertEquals(0, gate.tick(true, RULE));
        }
        assertEquals(0, gate.level());
    }

    @Test
    void lightsOnlyAfterDebounce() {
        PowerGate gate = new PowerGate(DEBOUNCE);
        for (int i = 1; i < DEBOUNCE; i++) {
            gate.report(PowerSource.POWERGRID, 120.0);
            assertEquals(0, gate.tick(true, RULE), "tick " + i);
        }
        gate.report(PowerSource.POWERGRID, 120.0);
        assertEquals(3, gate.tick(true, RULE));
    }

    @Test
    void dropsOnlyAfterDebounceWhenVoltageFalls() {
        PowerGate gate = fullGate();
        for (int i = 1; i < DEBOUNCE; i++) {
            gate.report(PowerSource.POWERGRID, 0.0);
            assertEquals(15, gate.tick(true, RULE), "tick " + i);
        }
        gate.report(PowerSource.POWERGRID, 0.0);
        assertEquals(0, gate.tick(true, RULE));
    }

    @Test
    void partVoltageGivesPartBrightness() {
        PowerGate gate = new PowerGate(DEBOUNCE);
        assertEquals(8, settle(gate, PowerSource.POWERGRID, 175.0));
        assertEquals(15, settle(gate, PowerSource.POWERGRID, 250.0));
        assertEquals(1, settle(gate, PowerSource.POWERGRID, 100.0));
        assertEquals(0, settle(gate, PowerSource.POWERGRID, 99.0));
    }

    @Test
    void aSuddenSupplyGoesStraightToItsLevel() {
        PowerGate gate = new PowerGate(DEBOUNCE);
        for (int i = 1; i <= DEBOUNCE; i++) {
            gate.report(PowerSource.POWERGRID, 250.0);
            int level = gate.tick(true, RULE);
            assertTrue(level == 0 || level == 15, "passed through level " + level);
        }
        assertEquals(15, gate.level());
    }

    @Test
    void voltageHoveringAtAStepDoesNotFlicker() {
        PowerGate dark = new PowerGate(DEBOUNCE);
        PowerGate four = new PowerGate(DEBOUNCE);
        PowerGate five = new PowerGate(DEBOUNCE);
        settle(four, PowerSource.POWERGRID, 135.0);
        settle(five, PowerSource.POWERGRID, 145.0);
        for (int i = 0; i < 200; i++) {
            dark.report(PowerSource.POWERGRID, i % 2 == 0 ? 101.0 : 99.0);
            four.report(PowerSource.POWERGRID, i % 2 == 0 ? 141.0 : 139.0);
            five.report(PowerSource.POWERGRID, i % 2 == 0 ? 141.0 : 139.0);
            assertEquals(0, dark.tick(true, RULE), "tick " + i);
            assertEquals(4, four.tick(true, RULE), "tick " + i);
            assertEquals(5, five.tick(true, RULE), "tick " + i);
        }
    }

    /** A slowly alternating supply leaves a ripple in the voltage a lamp measures. */
    @Test
    void aRipplingSupplySettlesOnOneLevel() {
        PowerGate gate = new PowerGate(DEBOUNCE);
        int changes = 0;
        int last = -1;
        for (int i = 0; i < 600; i++) {
            gate.report(PowerSource.POWERGRID, 150.0 + 12.0 * Math.sin(i * 2.0 * Math.PI / 10.0));
            int level = gate.tick(true, RULE);
            if (i >= 60 && level != last) {
                changes++;
            }
            last = level;
        }
        assertEquals(0, changes, "the level kept changing");
        assertTrue(last >= 4 && last <= 7, "settled on " + last);
    }

    @Test
    void eachSourceIsJudgedByItsOwnRange() {
        assertEquals(1, settle(new PowerGate(DEBOUNCE), PowerSource.POWERGRID, 100.0));
        assertEquals(1, settle(new PowerGate(DEBOUNCE), PowerSource.CEE, 200.0));
        assertEquals(0, settle(new PowerGate(DEBOUNCE), PowerSource.CEE, 150.0));
    }

    @Test
    void theBrighterOfTwoSourcesCounts() {
        PowerGate gate = new PowerGate(DEBOUNCE);
        int level = 0;
        for (int i = 0; i < DEBOUNCE; i++) {
            gate.report(PowerSource.POWERGRID, 120.0);
            gate.report(PowerSource.CEE, 300.0);
            level = gate.tick(true, RULE);
        }
        assertEquals(11, level);
    }

    @Test
    void negativeVoltageCountsByMagnitude() {
        assertEquals(3, settle(new PowerGate(DEBOUNCE), PowerSource.POWERGRID, -120.0));
    }

    @Test
    void reportStaysValidAcrossSkippedTicksThenExpires() {
        PowerGate gate = fullGate();
        // A source that reports only every 5th tick keeps the lamp on.
        for (int i = 0; i < 100; i++) {
            if (i % 5 == 0) {
                gate.report(PowerSource.CEE, 350.0);
            }
            assertEquals(15, gate.tick(true, RULE), "tick " + i);
        }
        // Once it stops reporting altogether the lamp goes dark after the stale window plus debounce.
        int level = 15;
        int ticks = 0;
        while (level > 0 && ticks < 1000) {
            level = gate.tick(true, RULE);
            ticks++;
        }
        assertEquals(0, level);
        assertEquals(PowerGate.STALE_TICKS + DEBOUNCE, ticks + 4, 5,
                "should go dark roughly STALE_TICKS + debounce after the last report");
    }

    @Test
    void syncSetsTheLevelWithoutDebounce() {
        PowerGate gate = new PowerGate(DEBOUNCE);
        gate.sync(6);
        assertEquals(6, gate.level());
        gate.report(PowerSource.POWERGRID, 155.0);
        assertEquals(6, gate.tick(true, RULE));
    }

    private static PowerGate fullGate() {
        PowerGate gate = new PowerGate(DEBOUNCE);
        gate.sync(15);
        return gate;
    }

    /** Holds a supply for long enough that the gate has followed it, and gives the level it reached. */
    private static int settle(PowerGate gate, PowerSource source, double volts) {
        int level = 0;
        for (int i = 0; i < DEBOUNCE; i++) {
            gate.report(source, volts);
            level = gate.tick(true, RULE);
        }
        return level;
    }
}
