package com.poweredlights.gametest;

import com.poweredlights.Config;
import com.poweredlights.PoweredLights;
import com.poweredlights.block.LampBlock;
import com.poweredlights.block.LampFamily;
import com.poweredlights.block.entity.LampHost;
import com.poweredlights.block.entity.LightField;
import com.poweredlights.power.PowerRequirement;
import com.poweredlights.power.PowerSource;
import com.poweredlights.registry.ModBlocks;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Lamp behaviour, exercised inside the sealed {@code poweredlights:room} template (a 9x9x9
 * smooth-stone box) so that neighbouring tests cannot light each other.
 *
 * <p>Test coordinates are relative to the structure block, which sits one below the template: the
 * room's floor is at y = 1, its interior is x/z 1..7 and y 2..8, and its ceiling is at y = 9.
 */
@GameTestHolder(PoweredLights.MOD_ID)
@PrefixGameTestTemplate(false)
public final class LampGameTests {
    private static final String ROOM = "room";
    /** Lamps that need no electricity: the power requirement is forced off, whichever optional mods are installed. */
    private static final String UNPOWERED = "poweredlights_unpowered";
    private static final String POWER_REQUIRED = "poweredlights_power_required";
    private static final String POWER_TOGGLED = "poweredlights_power_toggled";
    /** Runs alone: the test wipes the level's in-memory light ownership, which other tests rely on. */
    private static final String RELOAD = "poweredlights_reload";

    /** Ceiling position for a lamp; the block at y = 9 above it is the room's ceiling. */
    private static final BlockPos LAMP = new BlockPos(4, 8, 4);
    private static final BlockPos SECOND_LAMP = new BlockPos(2, 8, 2);
    /** The air block resting on the floor directly below {@link #LAMP}. */
    private static final BlockPos FLOOR_BELOW_LAMP = new BlockPos(4, 2, 4);
    /** Long enough for a lamp to notice a state change and rebuild its light cone. */
    private static final int SETTLE = 12;
    /** Long enough for the power debounce plus a rebuild. */
    private static final int POWER_SETTLE = 30;

    private LampGameTests() {
    }

    @BeforeBatch(batch = UNPOWERED)
    public static void noPowerNeeded(ServerLevel level) {
        PowerRequirement.forceForTests(false);
    }

    @AfterBatch(batch = UNPOWERED)
    public static void restoreAfterUnpowered(ServerLevel level) {
        PowerRequirement.forceForTests(null);
    }

    @BeforeBatch(batch = RELOAD)
    public static void noPowerNeededForReload(ServerLevel level) {
        PowerRequirement.forceForTests(false);
    }

    @AfterBatch(batch = RELOAD)
    public static void restoreAfterReload(ServerLevel level) {
        PowerRequirement.forceForTests(null);
    }

    @BeforeBatch(batch = POWER_REQUIRED)
    public static void requirePower(ServerLevel level) {
        PowerRequirement.forceForTests(true);
    }

    @AfterBatch(batch = POWER_REQUIRED)
    public static void stopRequiringPower(ServerLevel level) {
        PowerRequirement.forceForTests(null);
    }

    @BeforeBatch(batch = POWER_TOGGLED)
    public static void requirePowerForToggle(ServerLevel level) {
        PowerRequirement.forceForTests(true);
    }

    @AfterBatch(batch = POWER_TOGGLED)
    public static void stopRequiringPowerForToggle(ServerLevel level) {
        PowerRequirement.forceForTests(null);
    }

    // ------------------------------------------------------------------ redstone and light cone

    @GameTest(template = ROOM, batch = UNPOWERED)
    public static void floodlightLightsWithRedstone(GameTestHelper helper) {
        helper.setBlock(LAMP, ceilingLamp("floodlight"));
        helper.startSequence()
                .thenIdle(SETTLE)
                .thenExecute(() -> {
                    helper.assertTrue(!isLit(helper, LAMP), "an unpowered floodlight must be off");
                    helper.assertTrue(lights(helper).isEmpty(), "an unlit floodlight must not place light blocks");
                    helper.setBlock(LAMP.north(), Blocks.REDSTONE_BLOCK);
                })
                .thenIdle(SETTLE)
                .thenExecute(() -> {
                    helper.assertTrue(isLit(helper, LAMP), "a redstone-powered floodlight must be lit");
                    helper.assertTrue(!lights(helper).isEmpty(), "a lit floodlight must place light blocks");
                })
                .thenSucceed();
    }

    /**
     * Changing what a copycat shows changes what the beam does there, without anything else being
     * touched. Does nothing without Create.
     */
    @GameTest(template = ROOM, batch = UNPOWERED, timeoutTicks = 300)
    public static void givingACopycatInTheBeamAGlassFaceLetsTheLightThrough(GameTestHelper helper) {
        var panel = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getOptional(
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("create", "copycat_panel"));
        if (panel.isEmpty()) {
            helper.succeed();
            return;
        }
        BlockPos inTheBeam = new BlockPos(4, 5, 4);
        BlockPos floorBelow = new BlockPos(4, 2, 4);
        helper.setBlock(inTheBeam, panel.get());
        com.poweredlights.compat.create.CreateTestSupport.setCopycatMaterial(helper.getLevel(),
                helper.absolutePos(inTheBeam), Blocks.STONE.defaultBlockState());
        helper.setBlock(LAMP, ceilingLamp("spotlight_normally_on"));
        helper.startSequence()
                .thenIdle(SETTLE + 20)
                .thenExecute(() -> {
                    helper.assertTrue(!lights(helper).isEmpty(), "the spotlight is lit");
                    helper.assertTrue(!helper.getBlockState(floorBelow).is(ModBlocks.LIGHT.get()),
                            "a stone-faced copycat shades the floor under it");
                    com.poweredlights.compat.create.CreateTestSupport.setCopycatMaterial(helper.getLevel(),
                            helper.absolutePos(inTheBeam), Blocks.GLASS.defaultBlockState());
                })
                .thenWaitUntil(() -> helper.assertBlockPresent(ModBlocks.LIGHT.get(), floorBelow))
                .thenSucceed();
    }

    /**
     * A tube light or LED panel glows itself, but only while its beam is on: electricity alone is not
     * enough. A floodlight or spotlight never does.
     */
    @GameTest(template = ROOM, batch = UNPOWERED)
    public static void aLampOnlyGlowsWhileItsBeamIsOn(GameTestHelper helper) {
        ModBlocks.lamps().forEach((name, block) -> {
            boolean normallyOn = name.endsWith(ModBlocks.NORMALLY_ON);
            for (boolean redstone : new boolean[] {false, true}) {
                for (boolean energized : new boolean[] {false, true}) {
                    BlockState state = block.get().defaultBlockState()
                            .setValue(LampBlock.POWERED, redstone).setValue(LampBlock.ENERGIZED, energized);
                    boolean beamOn = energized && (redstone != normallyOn);
                    // Floodlights and spotlights throw all their light forwards; the others glow.
                    boolean glows = beamOn && !((LampBlock) block.get()).family().aimable();
                    helper.assertTrue(state.getLightEmission() == (glows ? 15 : 0),
                            name + " redstone=" + redstone + " energized=" + energized + " emits "
                                    + state.getLightEmission());
                }
            }
        });
        helper.succeed();
    }

    @GameTest(template = ROOM, batch = UNPOWERED)
    public static void aNormallyOnFloodlightLightsWithoutRedstone(GameTestHelper helper) {
        helper.setBlock(LAMP, ceilingLamp("floodlight_normally_on"));
        helper.startSequence()
                .thenIdle(SETTLE)
                .thenExecute(() -> {
                    helper.assertTrue(isLit(helper, LAMP), "a normally-on floodlight is lit without redstone");
                    helper.assertTrue(!lights(helper).isEmpty(), "a lit floodlight must place light blocks");
                    helper.setBlock(LAMP.north(), Blocks.REDSTONE_BLOCK);
                })
                .thenIdle(SETTLE)
                .thenExecute(() -> {
                    helper.assertTrue(!isLit(helper, LAMP), "redstone switches a normally-on floodlight off");
                    helper.assertTrue(lights(helper).isEmpty(), "switching off must remove every light block");
                })
                .thenSucceed();
    }

    @GameTest(template = ROOM, batch = UNPOWERED)
    public static void litLampPlacesLightBlocks(GameTestHelper helper) {
        helper.setBlock(LAMP, ceilingLamp("spotlight_normally_on"));
        helper.startSequence()
                .thenIdle(SETTLE)
                .thenExecute(() -> {
                    helper.assertBlockPresent(ModBlocks.LIGHT.get(), FLOOR_BELOW_LAMP);
                    for (BlockPos light : lights(helper)) {
                        helper.assertTrue(light.getY() < LAMP.getY(),
                                "a ceiling lamp pointing down must not light anything level with or above itself");
                    }
                })
                .thenSucceed();
    }

    @GameTest(template = ROOM, batch = UNPOWERED)
    public static void everyLampFamilyLightsTheFloor(GameTestHelper helper) {
        // Four lamps in one room, each over its own floor tile.
        helper.setBlock(new BlockPos(2, 8, 2), ceilingLamp("floodlight_normally_on"));
        helper.setBlock(new BlockPos(6, 8, 2), ceilingLamp("spotlight_normally_on"));
        helper.setBlock(new BlockPos(2, 8, 6),
                ModBlocks.lamp("tube_light_normally_on").get().defaultBlockState());
        helper.setBlock(new BlockPos(6, 8, 6), ModBlocks.lamp("led_panel_normally_on").get().defaultBlockState()
                .setValue(LampBlock.FACING, Direction.DOWN));
        helper.startSequence()
                .thenIdle(SETTLE)
                .thenExecute(() -> {
                    helper.assertBlockPresent(ModBlocks.LIGHT.get(), new BlockPos(2, 2, 2));
                    helper.assertBlockPresent(ModBlocks.LIGHT.get(), new BlockPos(6, 2, 2));
                    helper.assertBlockPresent(ModBlocks.LIGHT.get(), new BlockPos(2, 2, 6));
                    helper.assertBlockPresent(ModBlocks.LIGHT.get(), new BlockPos(6, 2, 6));
                })
                .thenSucceed();
    }

    @GameTest(template = ROOM, batch = UNPOWERED)
    public static void lampOffRemovesAllLights(GameTestHelper helper) {
        helper.setBlock(LAMP, ceilingLamp("floodlight_normally_on"));
        helper.startSequence()
                .thenIdle(SETTLE)
                .thenExecute(() -> {
                    helper.assertTrue(!lights(helper).isEmpty(), "precondition: the lamp is lit");
                    helper.setBlock(LAMP, helper.getBlockState(LAMP).setValue(LampBlock.POWERED, true));
                })
                .thenIdle(SETTLE)
                .thenExecute(() -> helper.assertTrue(lights(helper).isEmpty(),
                        "light blocks left behind after switching off: " + lights(helper)))
                .thenSucceed();
    }

    @GameTest(template = ROOM, batch = UNPOWERED)
    public static void lampReplacedBySetblockRemovesLights(GameTestHelper helper) {
        helper.setBlock(LAMP, ceilingLamp("floodlight_normally_on"));
        helper.startSequence()
                .thenIdle(SETTLE)
                .thenExecute(() -> {
                    helper.assertTrue(!lights(helper).isEmpty(), "precondition: the lamp is lit");
                    // No player involved: the same path as /setblock, /fill, explosions and pistons.
                    helper.setBlock(LAMP, Blocks.AIR);
                })
                .thenIdle(2)
                .thenExecute(() -> helper.assertTrue(lights(helper).isEmpty(),
                        "light blocks left behind after the lamp was replaced: " + lights(helper)))
                .thenSucceed();
    }

    @GameTest(template = ROOM, batch = UNPOWERED)
    public static void lampWhoseBlockEntityIsRemovedFirstLeavesNoLights(GameTestHelper helper) {
        helper.setBlock(LAMP, ceilingLamp("floodlight_normally_on"));
        helper.startSequence()
                .thenIdle(SETTLE)
                .thenExecute(() -> {
                    helper.assertTrue(!lights(helper).isEmpty(), "precondition: the lamp is lit");
                    // What a Create contraption does when it picks a block up: the block entity goes
                    // first, so by the time the block is replaced there is nothing left to ask.
                    helper.getLevel().removeBlockEntity(helper.absolutePos(LAMP));
                    helper.setBlock(LAMP, Blocks.AIR);
                })
                .thenIdle(2)
                .thenExecute(() -> helper.assertTrue(lights(helper).isEmpty(),
                        "light blocks left behind after the lamp was carried off: " + lights(helper)))
                .thenSucceed();
    }

    @GameTest(template = ROOM, batch = UNPOWERED)
    public static void overlappingConesSurviveOneLampOff(GameTestHelper helper) {
        Set<BlockPos> onlyFirst = new HashSet<>();
        Set<BlockPos> both = new HashSet<>();
        helper.setBlock(LAMP, ceilingLamp("floodlight_normally_on"));
        // A second, switched-off lamp whose cone overlaps the first one's.
        helper.setBlock(SECOND_LAMP, ceilingLamp("floodlight"));
        helper.startSequence()
                .thenIdle(SETTLE)
                .thenExecute(() -> {
                    onlyFirst.addAll(lights(helper));
                    helper.assertTrue(!onlyFirst.isEmpty(), "precondition: the first lamp is lit");
                    helper.setBlock(SECOND_LAMP, helper.getBlockState(SECOND_LAMP).setValue(LampBlock.POWERED, true));
                })
                .thenIdle(SETTLE)
                .thenExecute(() -> {
                    both.addAll(lights(helper));
                    helper.assertTrue(both.containsAll(onlyFirst), "lighting a second lamp must not remove light");
                    helper.setBlock(SECOND_LAMP, helper.getBlockState(SECOND_LAMP).setValue(LampBlock.POWERED, false));
                })
                .thenIdle(SETTLE)
                .thenExecute(() -> helper.assertTrue(lights(helper).equals(onlyFirst),
                        "after the second lamp went off the first lamp's light changed: missing "
                                + difference(onlyFirst, lights(helper)) + ", extra " + difference(lights(helper), onlyFirst)))
                .thenSucceed();
    }

    @GameTest(template = ROOM, batch = RELOAD)
    public static void reloadedLampReclaimsItsLights(GameTestHelper helper) {
        helper.setBlock(LAMP, ceilingLamp("floodlight_normally_on"));
        helper.startSequence()
                .thenIdle(SETTLE)
                .thenExecute(() -> {
                    Set<BlockPos> before = lights(helper);
                    helper.assertTrue(!before.isEmpty(), "precondition: the lamp is lit");
                    // What a server restart does: light ownership held in memory is gone, and the block
                    // entity comes back from its saved data.
                    ServerLevel level = helper.getLevel();
                    BlockPos pos = helper.absolutePos(LAMP);
                    BlockEntity old = level.getBlockEntity(pos);
                    CompoundTag saved = old.saveWithFullMetadata(level.registryAccess());
                    LightField.forget(level);
                    level.removeBlockEntity(pos);
                    BlockEntity loaded = BlockEntity.loadStatic(pos, level.getBlockState(pos), saved, level.registryAccess());
                    level.setBlockEntity(loaded);
                })
                .thenIdle(SETTLE)
                .thenExecute(() -> {
                    helper.assertTrue(!lights(helper).isEmpty(), "a reloaded lit lamp must still light the room");
                    helper.setBlock(LAMP, helper.getBlockState(LAMP).setValue(LampBlock.POWERED, true));
                })
                .thenIdle(SETTLE)
                .thenExecute(() -> helper.assertTrue(lights(helper).isEmpty(),
                        "orphaned light blocks after reload and switch-off: " + lights(helper)))
                .thenSucceed();
    }

    /**
     * Wires are attached by clicking a terminal, and the power mods go by where the click lands on
     * the block's outline. So from the side the lamp is looked at, the first thing a click on a
     * terminal meets must be the terminal, not the lamp's body in front of it.
     */
    @GameTest(template = ROOM, batch = UNPOWERED)
    public static void everyTerminalCanBeClickedFromTheFront(GameTestHelper helper) {
        BlockPos origin = BlockPos.ZERO;
        ModBlocks.lamps().forEach((name, block) -> {
            LampBlock lamp = (LampBlock) block.get();
            for (BlockState state : block.get().getStateDefinition().getPossibleStates()) {
                Direction facing = lamp.facing(state);
                boolean turned = lamp.turned(state);
                // The surface the lamp hangs from is behind it; the front is the other way.
                Direction front = com.poweredlights.power.TerminalLayout.mountNormal(lamp.family(), facing).getOpposite();
                var shape = state.getShape(helper.getLevel(), origin);
                for (var terminal : com.poweredlights.power.TerminalLayout.terminals(lamp.family(), facing, turned)) {
                    var from = terminal.add(front.getStepX() * 2.0, front.getStepY() * 2.0, front.getStepZ() * 2.0);
                    var hit = shape.clip(from, terminal, origin);
                    boolean onTerminal = hit != null && com.poweredlights.power.TerminalLayout.box(terminal)
                            .inflate(1.0e-4).contains(hit.getLocation());
                    helper.assertTrue(onTerminal, name + " facing " + facing + (turned ? " turned" : "")
                            + ": a click from the front at " + terminal + " lands at "
                            + (hit == null ? "nothing" : hit.getLocation().toString()));
                }
            }
        });
        helper.succeed();
    }

    @GameTest(template = ROOM, batch = UNPOWERED)
    public static void floodlightOutlineIncludesItsTerminals(GameTestHelper helper) {
        helper.setBlock(LAMP, ceilingLamp("spotlight"));
        helper.runAfterDelay(1, () -> {
            BlockPos pos = helper.absolutePos(LAMP);
            BlockState state = helper.getLevel().getBlockState(pos);
            var shape = state.getShape(helper.getLevel(), pos);
            var terminals = com.poweredlights.power.TerminalLayout.terminals(
                    LampFamily.SPOTLIGHT, Direction.DOWN, state.getValue(LampBlock.TURNED));
            for (var terminal : terminals) {
                boolean inside = shape.toAabbs().stream().anyMatch(box -> box.inflate(1e-6).contains(terminal));
                helper.assertTrue(inside, "terminal " + terminal + " is outside the block outline");
            }
            helper.succeed();
        });
    }

    // ---------------------------------------------------------------------------- power gating

    @GameTest(template = ROOM, batch = POWER_REQUIRED, timeoutTicks = 200)
    public static void unpoweredLampIsDarkAndEmitsNothing(GameTestHelper helper) {
        helper.setBlock(LAMP, ceilingLamp("floodlight_normally_on"));
        helper.startSequence()
                .thenIdle(POWER_SETTLE)
                .thenExecute(() -> {
                    BlockState state = helper.getBlockState(LAMP);
                    helper.assertTrue(!state.getValue(LampBlock.ENERGIZED), "a lamp with no supply must not be energized");
                    helper.assertTrue(!isLit(helper, LAMP), "a lamp with no supply must not be lit");
                    helper.assertTrue(lights(helper).isEmpty(), "a lamp with no supply must not place light blocks");
                    helper.assertTrue(state.getLightEmission(helper.getLevel(), helper.absolutePos(LAMP)) == 0,
                            "a lamp with no supply must not glow");
                })
                .thenSucceed();
    }

    @GameTest(template = ROOM, batch = POWER_REQUIRED, timeoutTicks = 200)
    public static void newlyPlacedLampStartsUnenergized(GameTestHelper helper) {
        BlockState placed = ModBlocks.lamp("floodlight_normally_on").get().defaultBlockState();
        helper.assertTrue(!((LampBlock) placed.getBlock()).initialEnergized(),
                "with the power requirement active a new lamp must start un-energized");
        helper.succeed();
    }

    @GameTest(template = ROOM, batch = POWER_REQUIRED, timeoutTicks = 200)
    public static void reportedVoltageEnergizesLamp(GameTestHelper helper) {
        if (com.poweredlights.compat.Compat.powerGrid() || com.poweredlights.compat.Compat.cee()) {
            // A real power mod reports the lamp's true (zero) voltage every tick and would overwrite
            // the readings injected here. PowerModGameTests covers those installations with real wiring.
            helper.succeed();
            return;
        }
        helper.setBlock(LAMP, ceilingLamp("floodlight_normally_on"));
        double enough = Config.minVolts(PowerSource.POWERGRID, LampFamily.FLOODLIGHT) + 1.0;
        boolean[] supplying = {true};
        helper.onEachTick(() -> {
            if (supplying[0] && helper.getBlockEntity(LAMP) instanceof LampHost host) {
                host.logic().power().report(PowerSource.POWERGRID, enough);
            }
        });
        helper.startSequence()
                .thenIdle(POWER_SETTLE)
                .thenExecute(() -> {
                    BlockState state = helper.getBlockState(LAMP);
                    helper.assertTrue(state.getValue(LampBlock.ENERGIZED), "a supplied lamp must become energized");
                    helper.assertTrue(isLit(helper, LAMP), "a supplied normally-on lamp must be lit");
                    helper.assertTrue(!lights(helper).isEmpty(), "a supplied lamp must place light blocks");
                    supplying[0] = false;
                })
                .thenIdle(POWER_SETTLE + com.poweredlights.power.PowerGate.STALE_TICKS)
                .thenExecute(() -> {
                    helper.assertTrue(!helper.getBlockState(LAMP).getValue(LampBlock.ENERGIZED),
                            "a lamp must go dark when its supply disappears");
                    helper.assertTrue(lights(helper).isEmpty(), "a lamp that lost its supply must remove its light");
                })
                .thenSucceed();
    }

    @GameTest(template = ROOM, batch = POWER_TOGGLED, timeoutTicks = 200)
    public static void energizedRestoredWhenRequirementInactive(GameTestHelper helper) {
        helper.setBlock(LAMP, ceilingLamp("floodlight_normally_on"));
        helper.startSequence()
                .thenIdle(POWER_SETTLE)
                .thenExecute(() -> {
                    helper.assertTrue(!helper.getBlockState(LAMP).getValue(LampBlock.ENERGIZED),
                            "precondition: the lamp is un-energized while power is required");
                    // The same situation as loading the world after the power mod was removed.
                    PowerRequirement.forceForTests(false);
                })
                .thenIdle(SETTLE)
                .thenExecute(() -> {
                    helper.assertTrue(helper.getBlockState(LAMP).getValue(LampBlock.ENERGIZED),
                            "with no power requirement every lamp must be energized again");
                    helper.assertTrue(!lights(helper).isEmpty(), "and a normally-on lamp must light up");
                })
                .thenSucceed();
    }

    // --------------------------------------------------------------------------------- helpers

    private static BlockState ceilingLamp(String name) {
        return ModBlocks.lamp(name).get().defaultBlockState().setValue(LampBlock.FACING, Direction.DOWN);
    }

    private static boolean isLit(GameTestHelper helper, BlockPos pos) {
        BlockState state = helper.getBlockState(pos);
        return ((LampBlock) state.getBlock()).isLit(state);
    }

    /** Every light block inside the room, in room coordinates. */
    private static Set<BlockPos> lights(GameTestHelper helper) {
        Set<BlockPos> found = new HashSet<>();
        for (BlockPos pos : BlockPos.betweenClosed(0, 1, 0, 8, 9, 8)) {
            if (helper.getBlockState(pos).is(ModBlocks.LIGHT.get())) {
                found.add(pos.immutable());
            }
        }
        return found;
    }

    private static Set<BlockPos> difference(Set<BlockPos> a, Set<BlockPos> b) {
        Set<BlockPos> result = new HashSet<>(a);
        result.removeAll(b);
        return result;
    }
}
