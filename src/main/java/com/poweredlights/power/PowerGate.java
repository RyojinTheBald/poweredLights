package com.poweredlights.power;

import java.util.function.IntSupplier;
import java.util.function.ToDoubleFunction;

/**
 * Decides whether a lamp is energized from the voltages its power sources report.
 *
 * <p>Sources call {@link #report} whenever they have a reading; the lamp calls {@link #tick} once
 * per game tick. A change is only applied after the raw reading has disagreed with the current
 * state for a full debounce period, so a supply hovering around the minimum does not make the
 * lamp flicker or recompute its light cone.
 */
public final class PowerGate {
    /**
     * How long a report stays valid. Sources do not necessarily report every game tick (CEE
     * simulates on its own thread), so a reading is kept until it is this many ticks old.
     */
    public static final int STALE_TICKS = 20;

    private static final PowerSource[] SOURCES = PowerSource.values();

    private final IntSupplier debounceTicks;
    private final double[] volts = new double[SOURCES.length];
    private final int[] age = new int[SOURCES.length];
    private boolean energized;
    private int disagreeTicks;

    public PowerGate(int debounceTicks) {
        this(() -> debounceTicks);
    }

    public PowerGate(IntSupplier debounceTicks) {
        this.debounceTicks = debounceTicks;
        java.util.Arrays.fill(this.age, STALE_TICKS + 1);
    }

    /** The rule every lamp uses: redstone decides on/off (normally-on lamps flip it), power gates it. */
    public static boolean lit(boolean normallyOn, boolean redstonePowered, boolean energized) {
        return normallyOn != redstonePowered && energized;
    }

    /** Records the voltage a source currently sees across the lamp's terminals. */
    public void report(PowerSource source, double volts) {
        this.volts[source.ordinal()] = Math.abs(volts);
        this.age[source.ordinal()] = 0;
    }

    /** Sets the state directly, for example from saved block state. */
    public void sync(boolean energized) {
        this.energized = energized;
        this.disagreeTicks = 0;
    }

    public boolean energized() {
        return this.energized;
    }

    /**
     * Advances one game tick.
     *
     * @param requirementActive whether lamps need power at all; when false the lamp is always energized
     * @param minVolts the minimum voltage for each source
     * @return whether the lamp is energized after this tick
     */
    public boolean tick(boolean requirementActive, ToDoubleFunction<PowerSource> minVolts) {
        if (!requirementActive) {
            sync(true);
            return true;
        }

        boolean supplied = false;
        for (PowerSource source : SOURCES) {
            int i = source.ordinal();
            if (this.age[i] <= STALE_TICKS) {
                if (this.volts[i] >= minVolts.applyAsDouble(source)) {
                    supplied = true;
                }
                this.age[i]++;
            }
        }

        if (supplied == this.energized) {
            this.disagreeTicks = 0;
        } else if (++this.disagreeTicks >= Math.max(1, this.debounceTicks.getAsInt())) {
            sync(supplied);
        }
        return this.energized;
    }
}
