package com.poweredlights.power;

/**
 * How bright a voltage makes a lamp, in the fifteen steps light comes in.
 *
 * <p>The range from the voltage a lamp starts to light at up to the voltage it is full at is cut
 * into fifteen equal divisions, and each is one step: with 100 V and 250 V a lamp is at step 1 from
 * 100 V, step 2 from 110 V, and full from 240 V up.
 */
public final class SupplyLevel {
    /** Full brightness, and what a lamp that needs no electricity always has. */
    public static final int FULL = 15;

    private SupplyLevel() {
    }

    /**
     * @param startVolts the lowest voltage that gives any light
     * @param fullVolts the voltage full brightness is reached by; at or below the start, the lamp is
     *     simply on or off
     * @return 0 for no light, otherwise 1 to {@link #FULL}
     */
    public static int of(double volts, double startVolts, double fullVolts) {
        if (!(volts >= startVolts)) {
            return 0;
        }
        if (fullVolts <= startVolts) {
            return FULL;
        }
        double steps = (volts - startVolts) * FULL / (fullVolts - startVolts);
        return steps >= FULL - 1 ? FULL : 1 + (int) Math.floor(steps);
    }
}
