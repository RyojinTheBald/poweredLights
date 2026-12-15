package com.poweredlights.power;

import com.poweredlights.Config;
import com.poweredlights.compat.Compat;
import javax.annotation.Nullable;

/** Whether lamps currently need electricity at all. */
public final class PowerRequirement {
    @Nullable
    private static volatile Boolean forced;

    private PowerRequirement() {
    }

    /** True when the config asks for power and a mod that can supply it is installed. */
    public static boolean active() {
        Boolean override = forced;
        if (override != null) {
            return override;
        }
        return Config.requirePower() && (Compat.powerGrid() || Compat.cee());
    }

    /** Game tests only: forces the answer, or restores normal behaviour with {@code null}. */
    public static void forceForTests(@Nullable Boolean value) {
        forced = value;
    }
}
