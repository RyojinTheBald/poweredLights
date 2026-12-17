package com.poweredlights;

import com.poweredlights.client.BeamBlend;
import net.neoforged.neoforge.common.ModConfigSpec;

/** Settings that only change what a player sees. Uses no client classes, so a server can load it too. */
public final class ClientConfig {
    public static final ModConfigSpec SPEC;

    private static final ModConfigSpec.BooleanValue BEAM_ENABLED;
    private static final ModConfigSpec.DoubleValue BEAM_OPACITY;
    private static final ModConfigSpec.DoubleValue SPOTLIGHT_LENGTH;
    private static final ModConfigSpec.EnumValue<BeamBlend> BEAM_BLEND;
    private static final ModConfigSpec.DoubleValue FLOODLIGHT_LENGTH;
    private static final ModConfigSpec.BooleanValue VEIL;
    private static final ModConfigSpec.BooleanValue VEIL_SHADOWS;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
        builder.comment("The visible beam drawn from lit floodlights and spotlights. It is only a drawing:",
                "what is lit is decided by the server and is the same with the beam switched off.").push("beam");
        BEAM_ENABLED = builder.comment("Draw the beam.").define("enabled", true);
        BEAM_OPACITY = builder.comment("How strong the beam is at the lens; it fades to nothing at its far end.")
                .defineInRange("opacity", 0.08, 0.0, 1.0);
        BEAM_BLEND = builder.comment("How the beam is laid over what is behind it.",
                "HAZE: what is behind is moved towards the beam's colour, so the beam shows against the dark and",
                "leaves what is already bright almost as it was.",
                "LIGHTEN: the beam's colour, at the strength of 'opacity', wherever what is behind is darker; what is",
                "brighter is left exactly as it was. Wants a higher opacity, 0.3 or so.",
                "GLOW: the beam's light added on top, which brightens everything behind it.")
                .defineEnum("blend", BeamBlend.HAZE);
        SPOTLIGHT_LENGTH = builder.comment("How far a spotlight's beam is drawn, in blocks.")
                .defineInRange("spotlightLength", 16.0, 1.0, 48.0);
        FLOODLIGHT_LENGTH = builder.comment("How far a floodlight's beam is drawn, in blocks.")
                .defineInRange("floodlightLength", 6.0, 1.0, 48.0);
        VEIL = builder.comment("When the Veil mod is installed (and Iris is not), also give each lit floodlight and",
                "spotlight a Veil light, which brightens the surfaces the beam falls on.").define("veil", true);
        VEIL_SHADOWS = builder.comment("Let blocks shade the Veil light. Veil only does this near the player and only for",
                "full blocks; without it the Veil light shows through walls.").define("veilShadows", true);
        builder.pop();
        SPEC = builder.build();
    }

    private ClientConfig() {
    }

    public static boolean beamEnabled() {
        return SPEC.isLoaded() ? BEAM_ENABLED.get() : BEAM_ENABLED.getDefault();
    }

    public static double beamOpacity() {
        return SPEC.isLoaded() ? BEAM_OPACITY.get() : BEAM_OPACITY.getDefault();
    }

    public static BeamBlend beamBlend() {
        return SPEC.isLoaded() ? BEAM_BLEND.get() : BEAM_BLEND.getDefault();
    }

    public static double beamLength(boolean spotlight) {
        ModConfigSpec.DoubleValue value = spotlight ? SPOTLIGHT_LENGTH : FLOODLIGHT_LENGTH;
        return SPEC.isLoaded() ? value.get() : value.getDefault();
    }

    public static boolean veilShadows() {
        return SPEC.isLoaded() ? VEIL_SHADOWS.get() : VEIL_SHADOWS.getDefault();
    }

    public static boolean veil() {
        return SPEC.isLoaded() ? VEIL.get() : VEIL.getDefault();
    }
}
