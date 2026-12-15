package com.poweredlights.light;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * The lamps a client currently knows about, noted as each one ticks. Client-side features that
 * must carry on while a lamp is out of view (its Veil light) work from this list, since a renderer
 * only runs for lamps on screen. Uses no client classes; on a server nothing is ever noted.
 */
public final class LampSightings {
    /** A lamp that has not ticked for this long has been unloaded. */
    private static final long STALE_AFTER_TICKS = 40;

    private static final Map<BlockEntity, Long> LAST_TICK = new WeakHashMap<>();

    private LampSightings() {
    }

    /** Called from a lamp's client-side tick. */
    public static void seen(BlockEntity lamp, long gameTime) {
        LAST_TICK.put(lamp, gameTime);
    }

    /** The lamps that are still there, dropping those that have gone. Returns the gone ones through {@code gone}. */
    public static List<BlockEntity> current(long gameTime, List<BlockEntity> gone) {
        List<BlockEntity> present = new ArrayList<>();
        LAST_TICK.entrySet().removeIf(entry -> {
            BlockEntity lamp = entry.getKey();
            boolean stale = lamp.isRemoved() || Math.abs(gameTime - entry.getValue()) > STALE_AFTER_TICKS;
            (stale ? gone : present).add(lamp);
            return stale;
        });
        return present;
    }

    public static void clear() {
        LAST_TICK.clear();
    }
}
