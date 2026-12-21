package com.poweredlights.gametest;

import com.poweredlights.PoweredLights;
import com.poweredlights.block.BeamLightBlock;
import com.poweredlights.block.LampBlock;
import com.poweredlights.block.LampFamily;
import com.poweredlights.compat.Compat;
import com.poweredlights.compat.cee.CeeTestSupport;
import com.poweredlights.compat.powergrid.PgTestSupport;
import com.poweredlights.power.TerminalLayout;
import com.poweredlights.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Lamps wired to real sources from the two power mods. Each test passes trivially when its mod is
 * not installed; with the mod installed nothing is forced, so the power requirement is the real one.
 *
 * <p>The mod-specific work is in {@code PgTestSupport} / {@code CeeTestSupport}, which are only
 * ever reached behind the {@link Compat} checks, so this class loads without either mod.
 */
@GameTestHolder(PoweredLights.MOD_ID)
@PrefixGameTestTemplate(false)
public final class PowerModGameTests {
    private static final String ROOM = "room";
    private static final String BATCH = "poweredlights_power_mods";

    private static final BlockPos LAMP = new BlockPos(4, 8, 4);
    private static final BlockPos SOURCE = new BlockPos(2, 2, 2);
    private static final BlockPos FLOOR_BELOW_LAMP = new BlockPos(4, 2, 4);
    private static final int SETTLE = 60;

    private PowerModGameTests() {
    }

    private static BlockState ceilingFloodlight() {
        // Normally on: lit whenever it has power, no redstone needed.
        return ModBlocks.lamp("floodlight_normally_on").get().defaultBlockState()
                .setValue(LampBlock.FACING, Direction.DOWN);
    }

    private static Vec3[] studs() {
        return TerminalLayout.terminals(LampFamily.FLOODLIGHT, Direction.DOWN, false);
    }

    /** The lamp's supply level, and the light it throws straight down onto the floor, are both this. */
    private static void assertBrightness(GameTestHelper helper, BlockPos lamp, int expected, String what) {
        int supply = helper.getBlockState(lamp).getValue(LampBlock.SUPPLY);
        helper.assertTrue(supply == expected, what + " must be at " + expected + ", not " + supply);
        BlockState floor = helper.getBlockState(new BlockPos(lamp.getX(), FLOOR_BELOW_LAMP.getY(), lamp.getZ()));
        int light = floor.is(ModBlocks.LIGHT.get()) ? floor.getValue(BeamLightBlock.LEVEL) : 0;
        helper.assertTrue(light == expected, what + " must light the floor under it at " + expected + ", not " + light);
    }

    private static void assertEnergized(GameTestHelper helper, boolean expected, String message) {
        helper.assertTrue(helper.getBlockState(LAMP).getValue(LampBlock.SUPPLY) > 0 == expected, message);
        boolean lightOnFloor = helper.getBlockState(FLOOR_BELOW_LAMP).is(ModBlocks.LIGHT.get());
        helper.assertTrue(lightOnFloor == expected, message + " (light on the floor: " + lightOnFloor + ")");
    }

    @GameTest(template = ROOM, batch = BATCH, timeoutTicks = 400)
    public static void powerGridWiredLampLightsAndGoesDark(GameTestHelper helper) {
        if (!Compat.powerGrid()) {
            helper.succeed();
            return;
        }
        helper.setBlock(LAMP, ceilingFloodlight());
        helper.setBlock(SOURCE, PgTestSupport.creativeVoltageSource());
        BlockPos lamp = helper.absolutePos(LAMP);
        BlockPos source = helper.absolutePos(SOURCE);
        helper.startSequence()
                .thenIdle(SETTLE)
                .thenExecute(() -> {
                    String problem = PgTestSupport.describeProblem(helper.getLevel(), lamp, studs());
                    helper.assertTrue(problem == null, String.valueOf(problem));
                    assertEnergized(helper, false, "an unwired lamp must be dark with Power Grid installed");
                    PgTestSupport.wire(helper.getLevel(), source, lamp);
                    PgTestSupport.setSourceVolts(helper.getLevel(), source, 120.0F);
                })
                .thenIdle(SETTLE)
                .thenExecute(() -> {
                    assertEnergized(helper, true, "a lamp wired to 120 V must light");
                    PgTestSupport.setSourceVolts(helper.getLevel(), source, 20.0F);
                })
                .thenIdle(SETTLE)
                .thenExecute(() -> {
                    assertEnergized(helper, false, "a lamp on 20 V is below its minimum and must go dark");
                    PgTestSupport.setSourceVolts(helper.getLevel(), source, 120.0F);
                })
                .thenIdle(SETTLE)
                .thenExecute(() -> {
                    assertEnergized(helper, true, "restoring 120 V must light the lamp again");
                    // Removing the lamp must not leave light or crash Power Grid's wiring.
                    helper.setBlock(LAMP, Blocks.AIR);
                })
                .thenIdle(5)
                .thenExecute(() -> helper.assertTrue(
                        !helper.getBlockState(FLOOR_BELOW_LAMP).is(ModBlocks.LIGHT.get()),
                        "removing a wired lamp must remove its light"))
                .thenSucceed();
    }

    @GameTest(template = ROOM, batch = BATCH, timeoutTicks = 400)
    public static void powerGridLampBrightensWithItsVoltage(GameTestHelper helper) {
        if (!Compat.powerGrid()) {
            helper.succeed();
            return;
        }
        helper.setBlock(LAMP, ceilingFloodlight());
        helper.setBlock(SOURCE, PgTestSupport.creativeVoltageSource());
        BlockPos lamp = helper.absolutePos(LAMP);
        BlockPos source = helper.absolutePos(SOURCE);
        helper.startSequence()
                .thenIdle(20)
                .thenExecute(() -> {
                    PgTestSupport.wire(helper.getLevel(), source, lamp);
                    PgTestSupport.setSourceVolts(helper.getLevel(), source, 175.0F);
                })
                .thenIdle(SETTLE)
                .thenExecute(() -> {
                    assertBrightness(helper, LAMP, 8, "a lamp on 175 V");
                    PgTestSupport.setSourceVolts(helper.getLevel(), source, 250.0F);
                })
                .thenIdle(SETTLE)
                .thenExecute(() -> {
                    assertBrightness(helper, LAMP, 15, "a lamp on 250 V");
                    PgTestSupport.setSourceVolts(helper.getLevel(), source, 105.0F);
                })
                .thenIdle(SETTLE)
                .thenExecute(() -> assertBrightness(helper, LAMP, 1, "a lamp on 105 V"))
                .thenSucceed();
    }

    /** One of each kind of lamp, as a player would hang them from a ceiling, in the order they are wired. */
    private static java.util.Map<BlockPos, BlockState> oneOfEachKind() {
        java.util.Map<BlockPos, BlockState> lamps = new java.util.LinkedHashMap<>();
        lamps.put(LAMP, ceilingFloodlight());
        lamps.put(LAMP.east(2), ModBlocks.lamp("spotlight_normally_on").get().defaultBlockState()
                .setValue(LampBlock.FACING, Direction.DOWN));
        lamps.put(LAMP.south(2), ModBlocks.lamp("tube_light_normally_on").get().defaultBlockState());
        lamps.put(LAMP.east(2).south(2), ModBlocks.lamp("led_panel_normally_on").get().defaultBlockState()
                .setValue(LampBlock.FACING, Direction.DOWN));
        return lamps;
    }

    private static void assertEveryKindIsFullyLit(GameTestHelper helper, java.util.Map<BlockPos, BlockState> lamps,
            String supply) {
        lamps.forEach((pos, placed) -> {
            BlockState state = helper.getBlockState(pos);
            String name = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(placed.getBlock()).getPath();
            int level = state.getValue(LampBlock.SUPPLY);
            helper.assertTrue(level == 15, name + " on " + supply + " must be at full, not " + level);
            LampBlock lamp = (LampBlock) state.getBlock();
            helper.assertTrue(lamp.isLit(state), name + " on " + supply + " must be lit");
            if (!lamp.family().aimable()) {
                int glow = state.getLightEmission(helper.getLevel(), helper.absolutePos(pos));
                helper.assertTrue(glow == 15, name + " on " + supply + " must glow at 15, not " + glow);
            }
        });
    }

    /**
     * In every position a lamp can be placed in, clicking each of its two studs must select a
     * different terminal, and the wire must attach at that stud.
     */
    @GameTest(template = ROOM, batch = BATCH, timeoutTicks = 600)
    public static void everyLampOffersItsTwoStudsAsSeparateTerminals(GameTestHelper helper) {
        if (!Compat.powerGrid() && !Compat.cee()) {
            helper.succeed();
            return;
        }
        var sequence = helper.startSequence();
        ModBlocks.lamps().forEach((name, block) -> {
            LampFamily family = ((LampBlock) block.get()).family();
            for (Direction facing : Direction.values()) {
                for (boolean turned : new boolean[] {false, true}) {
                    BlockState state = block.get().defaultBlockState()
                            .setValue(LampBlock.FACING, facing).setValue(LampBlock.TURNED, turned);
                    String what = name + " facing " + facing + (turned ? " turned" : "");
                    sequence.thenExecute(() -> helper.setBlock(LAMP, state))
                            .thenIdle(2)
                            .thenExecute(() -> {
                                Vec3[] studs = TerminalLayout.terminals(family, facing, turned);
                                BlockPos lamp = helper.absolutePos(LAMP);
                                if (Compat.powerGrid()) {
                                    String problem = PgTestSupport.describeProblem(helper.getLevel(), lamp, studs);
                                    helper.assertTrue(problem == null, what + " with Power Grid: " + problem);
                                }
                                if (Compat.cee()) {
                                    String problem = CeeTestSupport.describeProblem(helper.getLevel(), lamp, studs);
                                    helper.assertTrue(problem == null, what + " with Electro Energetics: " + problem);
                                }
                            });
                }
            }
        });
        sequence.thenSucceed();
    }

    /** Every kind of lamp on one supply, side by side: each gets the same voltage and each must light. */
    @GameTest(template = ROOM, batch = BATCH, timeoutTicks = 400)
    public static void powerGridLightsEveryKindOfLampInParallel(GameTestHelper helper) {
        if (!Compat.powerGrid()) {
            helper.succeed();
            return;
        }
        java.util.Map<BlockPos, BlockState> lamps = oneOfEachKind();
        lamps.forEach(helper::setBlock);
        helper.setBlock(SOURCE, PgTestSupport.creativeVoltageSource());
        BlockPos source = helper.absolutePos(SOURCE);
        helper.startSequence()
                .thenIdle(20)
                .thenExecute(() -> {
                    BlockPos from = source;
                    for (BlockPos lamp : lamps.keySet()) {
                        PgTestSupport.wire(helper.getLevel(), from, helper.absolutePos(lamp));
                        from = helper.absolutePos(lamp);
                    }
                    PgTestSupport.setSourceVolts(helper.getLevel(), source, 250.0F);
                })
                .thenIdle(SETTLE)
                .thenExecute(() -> assertEveryKindIsFullyLit(helper, lamps, "250 V from Power Grid"))
                .thenSucceed();
    }

    @GameTest(template = ROOM, batch = BATCH, timeoutTicks = 400)
    public static void electroEnergeticsLightsEveryKindOfLampInParallel(GameTestHelper helper) {
        if (!Compat.cee()) {
            helper.succeed();
            return;
        }
        java.util.Map<BlockPos, BlockState> lamps = oneOfEachKind();
        lamps.forEach(helper::setBlock);
        helper.setBlock(SOURCE, CeeTestSupport.creativeBattery());
        BlockPos source = helper.absolutePos(SOURCE);
        helper.startSequence()
                .thenIdle(20)
                .thenExecute(() -> {
                    BlockPos from = source;
                    for (BlockPos lamp : lamps.keySet()) {
                        CeeTestSupport.wire(helper.getLevel(), from, helper.absolutePos(lamp));
                        from = helper.absolutePos(lamp);
                    }
                })
                .thenIdle(SETTLE)
                .thenExecute(() -> assertEveryKindIsFullyLit(helper, lamps, "a 300 V Electro Energetics battery"))
                .thenSucceed();
    }

    @GameTest(template = ROOM, batch = BATCH, timeoutTicks = 400)
    public static void powerGridLampRunsOnSlowAlternatingCurrent(GameTestHelper helper) {
        if (!Compat.powerGrid()) {
            helper.succeed();
            return;
        }
        helper.setBlock(LAMP, ceilingFloodlight());
        helper.setBlock(SOURCE, PgTestSupport.creativeVoltageSource());
        BlockPos lamp = helper.absolutePos(LAMP);
        BlockPos source = helper.absolutePos(SOURCE);
        boolean[] watching = {false};
        int[] darkTicks = {0};
        helper.onEachTick(() -> {
            if (watching[0] && helper.getBlockState(LAMP).getValue(LampBlock.SUPPLY) == 0) {
                darkTicks[0]++;
            }
        });
        helper.startSequence()
                .thenIdle(20)
                .thenExecute(() -> {
                    PgTestSupport.wire(helper.getLevel(), source, lamp);
                    // 120 V RMS at 1 Hz: the voltage passes through zero twice a second, and is below
                    // the lamp's 100 V minimum for about four ticks out of every ten.
                    PgTestSupport.setSourceAc(helper.getLevel(), source, 170.0F, 1.0F);
                })
                .thenIdle(80)
                .thenExecute(() -> {
                    assertEnergized(helper, true, "a lamp on 120 V RMS alternating current must light");
                    watching[0] = true;
                })
                .thenIdle(80)
                .thenExecute(() -> helper.assertTrue(darkTicks[0] == 0,
                        "the lamp went dark for " + darkTicks[0] + " ticks while on a steady AC supply"))
                .thenSucceed();
    }

    @GameTest(template = ROOM, batch = BATCH, timeoutTicks = 400)
    public static void electroEnergeticsWiredLampLightsAndGoesDark(GameTestHelper helper) {
        if (!Compat.cee()) {
            helper.succeed();
            return;
        }
        helper.setBlock(LAMP, ceilingFloodlight());
        helper.setBlock(SOURCE, CeeTestSupport.creativeBattery());
        BlockPos lamp = helper.absolutePos(LAMP);
        BlockPos source = helper.absolutePos(SOURCE);
        helper.startSequence()
                .thenIdle(SETTLE)
                .thenExecute(() -> {
                    String problem = CeeTestSupport.describeProblem(helper.getLevel(), lamp, studs());
                    helper.assertTrue(problem == null, String.valueOf(problem));
                    assertEnergized(helper, false, "an unwired lamp must be dark with Electro Energetics installed");
                    // The creative battery supplies 300 V.
                    CeeTestSupport.wire(helper.getLevel(), source, lamp);
                })
                .thenIdle(SETTLE)
                .thenExecute(() -> {
                    assertEnergized(helper, true, "a lamp wired to a 300 V battery must light");
                    // Any change of block state must leave the device and its wires in place; a redstone
                    // signal arriving is one, and this lamp is on without one.
                    helper.setBlock(LAMP, helper.getBlockState(LAMP).setValue(LampBlock.POWERED, true));
                    helper.setBlock(LAMP, helper.getBlockState(LAMP).setValue(LampBlock.POWERED, false));
                })
                .thenIdle(SETTLE)
                .thenExecute(() -> {
                    assertEnergized(helper, true, "changing the lamp's block state must not disconnect it");
                    helper.setBlock(SOURCE, Blocks.AIR);
                })
                .thenIdle(SETTLE)
                .thenExecute(() -> assertEnergized(helper, false, "removing the battery must darken the lamp"))
                .thenSucceed();
    }

    /**
     * Two lamps in series share the battery's 300 V by their resistance: the floodlight (250 ohms)
     * gets about 115 V and the spotlight (400 ohms) about 185 V, so neither is at full brightness.
     */
    @GameTest(template = ROOM, batch = BATCH, timeoutTicks = 400)
    public static void electroEnergeticsLampsInSeriesAreDimmerThanOneAlone(GameTestHelper helper) {
        if (!Compat.cee()) {
            helper.succeed();
            return;
        }
        BlockPos second = LAMP.east(3);
        helper.setBlock(LAMP, ceilingFloodlight());
        helper.setBlock(second, ModBlocks.lamp("spotlight_normally_on").get().defaultBlockState()
                .setValue(LampBlock.FACING, Direction.DOWN));
        helper.setBlock(SOURCE, CeeTestSupport.creativeBattery());
        BlockPos floodlight = helper.absolutePos(LAMP);
        BlockPos spotlight = helper.absolutePos(second);
        BlockPos source = helper.absolutePos(SOURCE);
        helper.startSequence()
                .thenIdle(20)
                .thenExecute(() -> {
                    CeeTestSupport.wire(helper.getLevel(), source, 0, floodlight, 0);
                    CeeTestSupport.wire(helper.getLevel(), floodlight, 1, spotlight, 0);
                    CeeTestSupport.wire(helper.getLevel(), spotlight, 1, source, 1);
                })
                .thenIdle(SETTLE)
                .thenExecute(() -> {
                    assertBrightness(helper, LAMP, 2, "a floodlight on about 115 V");
                    assertBrightness(helper, second, 9, "a spotlight on about 185 V");
                })
                .thenSucceed();
    }
}
