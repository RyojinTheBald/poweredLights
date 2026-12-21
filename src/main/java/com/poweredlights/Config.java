package com.poweredlights;

import com.poweredlights.block.LampFamily;
import com.poweredlights.light.SurfaceLight;
import com.poweredlights.power.PowerSource;
import com.poweredlights.power.SupplyLevel;
import java.util.EnumMap;
import java.util.Map;
import net.neoforged.neoforge.common.ModConfigSpec;

/** {@code config/poweredlights-common.toml}. */
public final class Config {
    public static final ModConfigSpec SPEC;

    private static final ModConfigSpec.BooleanValue REQUIRE_POWER;
    private static final ModConfigSpec.IntValue DEBOUNCE_TICKS;
    private static final ModConfigSpec.IntValue MAX_READS;
    private static final ModConfigSpec.IntValue MAX_CHANGES;
    private static final ModConfigSpec.IntValue REBUILD_COOLDOWN;
    private static final ModConfigSpec.IntValue AIM_SETTLE;
    private static final ModConfigSpec.BooleanValue ANGLE_FALLOFF;
    private static final ModConfigSpec.IntValue MAX_LEVEL;
    private static final ModConfigSpec.IntValue MIN_LEVEL;
    private static final ModConfigSpec.DoubleValue SLANT_DIMMING;
    private static final ModConfigSpec.DoubleValue GRAZING_ANGLE;
    private static final ModConfigSpec.DoubleValue EDGE_BRIGHTNESS;
    /** Game tests run without a budget unless a test sets one, so their timing does not depend on each other. */
    private static final boolean UNDER_TEST = net.neoforged.neoforge.gametest.GameTestHooks.isGametestEnabled()
            || Boolean.getBoolean("poweredlights.selftest");
    @javax.annotation.Nullable
    private static volatile long[] testBudget;
    private static final Map<PowerSource, Map<LampFamily, ModConfigSpec.DoubleValue>> RESISTANCE = new EnumMap<>(PowerSource.class);
    private static final Map<PowerSource, Map<LampFamily, ModConfigSpec.DoubleValue>> MIN_VOLTS = new EnumMap<>(PowerSource.class);
    private static final Map<PowerSource, Map<LampFamily, ModConfigSpec.DoubleValue>> FULL_VOLTS = new EnumMap<>(PowerSource.class);

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();

        builder.comment("How lamps use electricity. Only applies while Create: Power Grid or",
                "Create: Electro Energetics is installed; without them lamps never need power.").push("power");
        REQUIRE_POWER = builder
                .comment("If true, a lamp only lights while its two wire terminals are supplied with at least",
                        "the minimum voltage below, and gets brighter with the voltage up to the full voltage.",
                        "If false, lamps behave as if no power mod were installed.")
                .define("requirePower", true);
        DEBOUNCE_TICKS = builder
                .comment("How many ticks a supply has to stay above (or below) a brightness step before the",
                        "lamp follows it. Prevents flicker when the voltage hovers around a step.")
                .defineInRange("debounceTicks", 10, 1, 200);

        builder.pop();

        builder.comment("How much work light sources may do per tick. Working out where a beam lands is spread",
                "over ticks so that many lamps rebuilding at once take longer instead of stalling the server.")
                .push("performance");
        MAX_READS = builder
                .comment("Blocks all light sources together may examine per tick while working out their light.")
                .defineInRange("maxLightReadsPerTick", 20000, 1000, 10_000_000);
        MAX_CHANGES = builder
                .comment("Invisible light blocks all light sources together may place or remove per tick.")
                .defineInRange("maxLightChangesPerTick", 1500, 50, 1_000_000);
        REBUILD_COOLDOWN = builder
                .comment("Minimum ticks between rebuilds of one light source caused by blocks changing in its light.")
                .defineInRange("rebuildCooldownTicks", 20, 0, 1200);
        AIM_SETTLE = builder
                .comment("Ticks a lamp's aim must stay unchanged before its beam is rebuilt.")
                .defineInRange("aimSettleTicks", 10, 0, 200);
        builder.pop();

        builder.comment("How brightly a lamp lights what its beam falls on.").push("light");
        ANGLE_FALLOFF = builder
                .comment("Floodlights and spotlights light a surface by how squarely the beam meets it: in full where",
                        "it hits head on, less the more it slants, and not at all where it only runs along the",
                        "surface. When false, a surface is lit the same whichever way it faces.",
                        "Tube lights and LED panels always light every surface in full.")
                .define("angleFalloff", true);
        SLANT_DIMMING = builder
                .comment("With angleFalloff, how much a slanting surface is dimmed. At 1 a surface the beam meets at",
                        "60 degrees from head on gets half the light; at 0.5 it gets about 70%; at 0 a slant takes",
                        "nothing off.")
                .defineInRange("slantDimming", 0.5, 0.0, 1.0);
        GRAZING_ANGLE = builder
                .comment("With angleFalloff, surfaces the beam meets at more than this many degrees from head on are",
                        "left dark.")
                .defineInRange("grazingAngle", 80.0, 0.0, 90.0);
        EDGE_BRIGHTNESS = builder
                .comment("How bright the edge of a floodlight's or spotlight's beam is, as a share of its centre.",
                        "The light falls away smoothly from the centre line to the edge. 1 lights the whole beam",
                        "evenly.")
                .defineInRange("edgeBrightness", 0.35, 0.0, 1.0);
        MAX_LEVEL = builder
                .comment("Light level of a surface lit in full. Lit surfaces glow into the space around them, one",
                        "level less per block; a lower value shrinks that glow and dims the surface with it.")
                .defineInRange("maxLevel", 15, 1, 15);
        MIN_LEVEL = builder
                .comment("Places a floodlight or spotlight would light below this level are left dark.")
                .defineInRange("minLevel", 4, 1, 15);
        builder.pop();

        builder.push("power");
        section(builder, PowerSource.POWERGRID, "powergrid", "Create: Power Grid",
                // ohms, minimum volts, full volts
                new double[] {120.0, 100.0, 250.0},   // floodlight: 120 W at 120 V
                new double[] {180.0, 100.0, 250.0},   // spotlight:   80 W
                new double[] {240.0, 100.0, 250.0},   // factory:     60 W
                new double[] {720.0, 100.0, 250.0});  // office LED:  20 W
        section(builder, PowerSource.CEE, "electroenergetics", "Create: Electro Energetics",
                new double[] {250.0, 100.0, 250.0},   // floodlight: 250 W at 250 V
                new double[] {400.0, 100.0, 250.0},   // spotlight:  ~155 W
                new double[] {500.0, 100.0, 250.0},   // factory:    125 W
                new double[] {1000.0, 100.0, 250.0}); // office LED: ~60 W, the same load as CEE's own bulb
        builder.pop();

        SPEC = builder.build();
    }

    private Config() {
    }

    private static void section(ModConfigSpec.Builder builder, PowerSource source, String key, String modName,
            double[]... defaults) {
        builder.comment("Each lamp is a fixed resistor between its two terminals when wired with " + modName + ".").push(key);
        Map<LampFamily, ModConfigSpec.DoubleValue> resistance = new EnumMap<>(LampFamily.class);
        Map<LampFamily, ModConfigSpec.DoubleValue> minVolts = new EnumMap<>(LampFamily.class);
        Map<LampFamily, ModConfigSpec.DoubleValue> fullVolts = new EnumMap<>(LampFamily.class);
        for (LampFamily family : LampFamily.values()) {
            String name = switch (family) {
                case FLOODLIGHT -> "floodlight";
                case SPOTLIGHT -> "spotlight";
                case TUBE_LIGHT -> "tubeLight";
                case LED_PANEL -> "ledPanel";
            };
            double[] values = defaults[family.ordinal()];
            resistance.put(family, builder
                    .comment("Resistance in ohms. Lower draws more current.")
                    .defineInRange(name + "Resistance", values[0], 0.1, 1.0e9));
            minVolts.put(family, builder
                    .comment("Minimum voltage across the terminals for the lamp to light, at its faintest.")
                    .defineInRange(name + "MinVolts", values[1], 0.0, 1.0e9));
            fullVolts.put(family, builder
                    .comment("Voltage the lamp reaches full brightness by. From the minimum up to this, the",
                            "brightness rises in 15 equal steps. At or below the minimum, the lamp does not dim.")
                    .defineInRange(name + "FullVolts", values[2], 0.0, 1.0e9));
        }
        RESISTANCE.put(source, resistance);
        MIN_VOLTS.put(source, minVolts);
        FULL_VOLTS.put(source, fullVolts);
        builder.pop();
    }

    public static boolean requirePower() {
        return value(REQUIRE_POWER);
    }

    public static int debounceTicks() {
        return value(DEBOUNCE_TICKS);
    }

    public static long maxLightReadsPerTick() {
        long[] override = testBudget;
        if (override != null) {
            return override[0];
        }
        return UNDER_TEST ? Long.MAX_VALUE : value(MAX_READS);
    }

    public static long maxLightChangesPerTick() {
        long[] override = testBudget;
        if (override != null) {
            return override[1];
        }
        return UNDER_TEST ? Long.MAX_VALUE : value(MAX_CHANGES);
    }

    public static int rebuildCooldownTicks() {
        return value(REBUILD_COOLDOWN);
    }

    public static int aimSettleTicks() {
        return value(AIM_SETTLE);
    }

    /** How brightly a lamp of this family lights the surfaces in its beam. */
    public static SurfaceLight surfaceLight(LampFamily family) {
        int brightest = value(MAX_LEVEL);
        if (!family.aimable()) {
            return new SurfaceLight(brightest, 1, false);
        }
        return new SurfaceLight(brightest, Math.min(brightest, value(MIN_LEVEL)), value(ANGLE_FALLOFF),
                value(SLANT_DIMMING), Math.cos(Math.toRadians(value(GRAZING_ANGLE))), value(EDGE_BRIGHTNESS));
    }

    /** Game tests only: sets the per-tick budget, or restores the test default (unlimited) with null. */
    public static void budgetForTests(@javax.annotation.Nullable Long reads, @javax.annotation.Nullable Long changes) {
        testBudget = reads == null || changes == null ? null : new long[] {reads, changes};
    }

    public static double resistance(PowerSource source, LampFamily family) {
        return value(RESISTANCE.get(source).get(family));
    }

    public static double minVolts(PowerSource source, LampFamily family) {
        return value(MIN_VOLTS.get(source).get(family));
    }

    public static double fullVolts(PowerSource source, LampFamily family) {
        return value(FULL_VOLTS.get(source).get(family));
    }

    /** How bright this voltage from this source makes a lamp of this family, 0 to 15. */
    public static int supplyLevel(PowerSource source, LampFamily family, double volts) {
        return SupplyLevel.of(volts, minVolts(source, family), fullVolts(source, family));
    }

    /** Config values cannot be read before the file is loaded; fall back to the default until then. */
    private static <T> T value(ModConfigSpec.ConfigValue<T> value) {
        return SPEC.isLoaded() ? value.get() : value.getDefault();
    }
}
