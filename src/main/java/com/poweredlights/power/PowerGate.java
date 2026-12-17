package com.poweredlights.power;

import java.util.function.IntSupplier;

/**
 * Decides how brightly a lamp may shine from the voltages its power sources report.
 *
 * <p>Sources call {@link #report} whenever they have a reading; the lamp calls {@link #tick} once
 * per game tick. A change is only applied after the readings have disagreed with the current level
 * for a full debounce period, and then only as far as the nearest level they asked for in that
 * time. A supply hovering around a step, or one with a ripple in it, therefore settles on one level
 * and stays there, so the lamp does not flicker or keep recomputing its light.
 */
public final class PowerGate {
    /** How bright a source's voltage makes the lamp: 0 for dark, up to {@link SupplyLevel#FULL}. */
    @FunctionalInterface
    public interface Rule {
        int level(PowerSource source, double volts);
    }

    /**
     * How long a report stays valid. Sources do not necessarily report every game tick (CEE
     * simulates on its own thread), so a reading is kept until it is this many ticks old.
     */
    public static final int STALE_TICKS = 20;

    private static final PowerSource[] SOURCES = PowerSource.values();

    private final IntSupplier debounceTicks;
    private final double[] volts = new double[SOURCES.length];
    private final int[] age = new int[SOURCES.length];
    private int level;
    private int disagreeTicks;
    /** The lowest and highest level asked for since the readings last agreed with the current one. */
    private int lowestAsked;
    private int highestAsked;

    public PowerGate(int debounceTicks) {
        this(() -> debounceTicks);
    }

    public PowerGate(IntSupplier debounceTicks) {
        this.debounceTicks = debounceTicks;
        java.util.Arrays.fill(this.age, STALE_TICKS + 1);
    }

    /**
     * The rule every lamp uses: redstone decides on/off (normally-on lamps flip it), and while it is
     * on the lamp is as bright as its supply allows.
     */
    public static int brightness(boolean normallyOn, boolean redstonePowered, int supply) {
        return normallyOn != redstonePowered ? supply : 0;
    }

    /** Records the voltage a source currently sees across the lamp's terminals. */
    public void report(PowerSource source, double volts) {
        this.volts[source.ordinal()] = Math.abs(volts);
        this.age[source.ordinal()] = 0;
    }

    /** Sets the level directly, for example from saved block state. */
    public void sync(int level) {
        this.level = level;
        this.disagreeTicks = 0;
    }

    /** How bright the supply lets the lamp be, 0 to {@link SupplyLevel#FULL}. */
    public int level() {
        return this.level;
    }

    /**
     * Advances one game tick.
     *
     * @param requirementActive whether lamps need power at all; when false the lamp is always at full
     * @param rule how bright each source's voltage makes the lamp
     * @return the level after this tick
     */
    public int tick(boolean requirementActive, Rule rule) {
        if (!requirementActive) {
            sync(SupplyLevel.FULL);
            return this.level;
        }

        int asked = 0;
        for (PowerSource source : SOURCES) {
            int i = source.ordinal();
            if (this.age[i] <= STALE_TICKS) {
                asked = Math.max(asked, rule.level(source, this.volts[i]));
                this.age[i]++;
            }
        }

        if (asked == this.level) {
            this.disagreeTicks = 0;
            return this.level;
        }
        if (this.disagreeTicks == 0) {
            this.lowestAsked = asked;
            this.highestAsked = asked;
        } else {
            this.lowestAsked = Math.min(this.lowestAsked, asked);
            this.highestAsked = Math.max(this.highestAsked, asked);
        }
        if (++this.disagreeTicks >= Math.max(1, this.debounceTicks.getAsInt())) {
            // Between the two the readings straddle the current level: stay.
            sync(Math.clamp(this.level, this.lowestAsked, this.highestAsked));
        }
        return this.level;
    }
}
