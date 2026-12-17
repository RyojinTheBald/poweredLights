package com.poweredlights.client;

import com.poweredlights.ClientConfig;
import com.poweredlights.PoweredLights;
import com.poweredlights.light.BeamShape;
import com.poweredlights.light.LampSightings;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;

/**
 * Gives lit floodlights and spotlights a light from an optional rendering mod (Veil), which
 * brightens the surfaces a beam falls on. Driven from the client tick, not from the lamp's
 * renderer, so a beam whose lamp is out of view keeps its light.
 */
public final class BeamLights {
    /** What a rendering mod has to do. Implemented in {@code compat.veil}. */
    public interface Backend {
        /**
         * Creates or moves the light of a lit lamp.
         *
         * @param beam the lamp's beam, as long as its centre line gets before something stops it
         * @param power how much of its full brightness the lamp has, above 0 and up to 1
         * @param shadows whether blocks should shade the light, where the mod can do that
         */
        void show(BlockEntity lamp, BeamShape beam, float power, boolean shadows);

        /** Removes a lamp's light, if it has one. */
        void hide(BlockEntity lamp);

        /** Removes every light. */
        void clear();
    }

    /** The most lamps given a light at once. */
    private static final int MAX_LIGHTS = 16;
    private static final String VEIL_BACKEND = "com.poweredlights.compat.veil.VeilBeamBackend";

    @Nullable
    private static Backend backend;
    private static boolean looked;
    private static boolean failed;

    private BeamLights() {
    }

    /**
     * Once per client tick: notes which lamps are still there, hands them to the beam drawing, and
     * keeps the rendering mod's lights in step.
     */
    public static void tick() {
        ClientLevel level = Minecraft.getInstance().level;
        List<BlockEntity> gone = new ArrayList<>();
        List<BlockEntity> present = level == null ? List.of() : LampSightings.current(level.getGameTime(), gone);
        LampBeams.setLamps(present);

        Backend active = backend();
        if (active == null) {
            return;
        }
        try {
            if (level == null || !ClientConfig.veil()) {
                active.clear();
                return;
            }
            // A light each for the lamps nearest the camera; a big build could have hundreds lit.
            Vec3 camera = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            List<BlockEntity> nearest = new ArrayList<>(present);
            nearest.sort(Comparator.comparingDouble(lamp -> lamp.getBlockPos().distToCenterSqr(camera)));
            int shown = 0;
            for (BlockEntity lamp : nearest) {
                BeamShape beam = shown < MAX_LIGHTS && lamp.getLevel() == level ? LampBeams.reachFor(lamp) : null;
                if (beam == null) {
                    active.hide(lamp);
                } else {
                    active.show(lamp, beam, LampBeams.power(lamp), ClientConfig.veilShadows());
                    shown++;
                }
            }
            gone.forEach(active::hide);
        } catch (RuntimeException | LinkageError problem) {
            disable(active, problem);
        }
    }

    /** Leaving a world: nothing of it may stay lit. */
    public static void clear() {
        LampSightings.clear();
        LampBeams.setLamps(List.of());
        if (backend != null) {
            try {
                backend.clear();
            } catch (RuntimeException | LinkageError problem) {
                disable(backend, problem);
            }
        }
    }

    @Nullable
    private static Backend backend() {
        if (!looked) {
            looked = true;
            // Veil's lights do not work while Iris is installed, shader pack or not.
            if (ModList.get().isLoaded("veil") && !ModList.get().isLoaded("iris")) {
                try {
                    backend = (Backend) Class.forName(VEIL_BACKEND).getDeclaredConstructor().newInstance();
                    PoweredLights.LOGGER.info("Veil found: lit floodlights and spotlights get a Veil light "
                            + "(client setting beam.veil).");
                } catch (ReflectiveOperationException | RuntimeException | LinkageError problem) {
                    PoweredLights.LOGGER.error("Powered Lights could not hook into Veil; beams are drawn without "
                            + "its lights. Cause: {}", problem.getCause() != null ? problem.getCause().toString()
                            : problem.toString());
                }
            }
        }
        return failed ? null : backend;
    }

    private static void disable(Backend broken, Throwable problem) {
        failed = true;
        PoweredLights.LOGGER.error("Veil lights for lamps have been switched off for this session. Cause: {}",
                problem.toString());
        try {
            broken.clear();
        } catch (RuntimeException | LinkageError ignored) {
            // Already failing; nothing more to do.
        }
    }
}
