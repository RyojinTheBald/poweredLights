package com.poweredlights.gametest;

import com.poweredlights.PoweredLights;
import java.lang.reflect.Method;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestBatchFactory;
import net.minecraft.gametest.framework.GameTestInfo;
import net.minecraft.gametest.framework.GameTestRegistry;
import net.minecraft.gametest.framework.GameTestRunner;
import net.minecraft.gametest.framework.GameTestTicker;
import net.minecraft.gametest.framework.MultipleTestTracker;
import net.minecraft.gametest.framework.StructureGridSpawner;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.gametest.GameTestHooks;

/**
 * Runs this mod's game tests on an ordinary (production) dedicated server and then stops it.
 *
 * <p>NeoForge only enables game tests in a development environment. Some things can only be
 * checked outside one — the built jar, real optional-dependency class loading, and Create: Power
 * Grid, which cannot start in a development environment at all. Starting a server with
 * {@code -Dpoweredlights.selftest=true} does what the game-test server does: it places every test,
 * ticks them, logs a summary line beginning {@code POWEREDLIGHTS SELF-TEST} and halts.
 *
 * <p>Without that system property this class does nothing. See {@code tools/boot_test.sh}.
 */
public final class ProductionSelfTest {
    public static final String PROPERTY = "poweredlights.selftest";
    private static final int START_DELAY_TICKS = 40;

    @Nullable
    private static MultipleTestTracker tracker;
    private static int ticksUntilStart = START_DELAY_TICKS;
    private static boolean finished;

    private ProductionSelfTest() {
    }

    public static void init() {
        if (!Boolean.getBoolean(PROPERTY) || GameTestHooks.isGametestEnabled()) {
            return;
        }
        for (Class<?> tests : new Class<?>[] {LampGameTests.class, PowerModGameTests.class,
                BeamGameTests.class, RebuildGameTests.class, AimGameTests.class, CasingGameTests.class,
                SurfaceLightGameTests.class}) {
            for (Method method : tests.getDeclaredMethods()) {
                GameTestRegistry.register(method, Set.of(PoweredLights.MOD_ID));
            }
        }
        NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, event -> tick(event.getServer()));
        PoweredLights.LOGGER.info("POWEREDLIGHTS SELF-TEST: enabled; the server will run its tests and stop.");
    }

    private static void tick(MinecraftServer server) {
        if (finished) {
            return;
        }
        // A production server does not tick game tests itself.
        GameTestTicker.SINGLETON.tick();
        ServerLevel level = server.overworld();
        if (tracker == null) {
            if (--ticksUntilStart > 0) {
                return;
            }
            BlockPos origin = new BlockPos(0, level.getHeight(Heightmap.Types.WORLD_SURFACE, 0, 0) + 1, 0);
            GameTestRunner runner = GameTestRunner.Builder
                    .fromBatches(GameTestBatchFactory.fromTestFunction(GameTestRegistry.getAllTestFunctions(), level), level)
                    .newStructureSpawner(new StructureGridSpawner(origin, 8, false))
                    .build();
            tracker = new MultipleTestTracker(runner.getTestInfos());
            PoweredLights.LOGGER.info("POWEREDLIGHTS SELF-TEST: running {} tests at {}", tracker.getTotalCount(),
                    origin.toShortString());
            runner.start();
            return;
        }
        if (tracker.isDone()) {
            finished = true;
            if (tracker.hasFailedRequired()) {
                PoweredLights.LOGGER.error("POWEREDLIGHTS SELF-TEST: {} of {} tests FAILED: {}",
                        tracker.getFailedRequiredCount(), tracker.getTotalCount(),
                        tracker.getFailedRequired().stream().map(GameTestInfo::getTestName).toList());
            } else {
                PoweredLights.LOGGER.info("POWEREDLIGHTS SELF-TEST: all {} tests passed", tracker.getTotalCount());
            }
            server.halt(false);
        }
    }
}
