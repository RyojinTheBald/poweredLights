package com.poweredlights.gametest;

import com.poweredlights.PoweredLights;
import com.poweredlights.block.BeamLightBlock;
import com.poweredlights.block.LampBlock;
import com.poweredlights.block.entity.AimPicker;
import com.poweredlights.block.entity.LightField;
import com.poweredlights.power.PowerRequirement;
import com.poweredlights.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * How brightly lamps light what their beams fall on. Room coordinates as in LampGameTests: the
 * inside runs from 1 to 7 across and from the floor at y 2 to the ceiling at y 8.
 */
@GameTestHolder(PoweredLights.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SurfaceLightGameTests {
    private static final String ROOM = "room";
    private static final String BATCH = "poweredlights_surface_light";
    private static final BlockPos CEILING = new BlockPos(4, 8, 4);
    private static final BlockPos FLOOR_BELOW = new BlockPos(4, 2, 4);
    private static final int SETTLE = 12;
    private static final int REBUILD = 30;

    private SurfaceLightGameTests() {
    }

    @BeforeBatch(batch = BATCH)
    public static void before(ServerLevel level) {
        PowerRequirement.forceForTests(false);
    }

    @AfterBatch(batch = BATCH)
    public static void after(ServerLevel level) {
        PowerRequirement.forceForTests(null);
    }

    /** The level of the light block at a position, or 0 if there is none. */
    private static int light(GameTestHelper helper, BlockPos pos) {
        BlockState state = helper.getBlockState(pos);
        return state.is(ModBlocks.LIGHT.get()) ? state.getValue(BeamLightBlock.LEVEL) : 0;
    }

    private static void assertLight(GameTestHelper helper, BlockPos pos, int expected, String what) {
        int actual = light(helper, pos);
        helper.assertTrue(actual == expected, what + ": expected light " + expected + " at " + pos + ", found " + actual);
    }

    @GameTest(template = ROOM, batch = BATCH, timeoutTicks = 200)
    public static void aSpotlightAimedAlongTheFloorLightsTheWallAndNotTheFloor(GameTestHelper helper) {
        BlockPos lamp = new BlockPos(6, 2, 4);
        BlockPos westWall = new BlockPos(0, 2, 4);
        helper.setBlock(lamp, ModBlocks.lamp("spotlight_normally_on").get().defaultBlockState()
                .setValue(LampBlock.FACING, Direction.UP));
        helper.startSequence()
                .thenIdle(SETTLE)
                .thenExecute(() -> helper.assertTrue(
                        AimPicker.aimAt(helper.getLevel(), helper.absolutePos(lamp), helper.absolutePos(westWall)),
                        "the foot of the far wall is a valid target"))
                .thenIdle(REBUILD)
                .thenExecute(() -> {
                    assertLight(helper, new BlockPos(1, 2, 4), 15, "the wall the beam hits head on");
                    // One block off the centre line, three quarters of the way to the edge of the beam.
                    assertLight(helper, new BlockPos(1, 3, 4), 9, "the wall just above the centre of the beam");
                    for (int x = 2; x <= 5; x++) {
                        assertLight(helper, new BlockPos(x, 2, 4), 0, "the floor the beam runs along");
                    }
                })
                .thenSucceed();
    }

    @GameTest(template = ROOM, batch = BATCH, timeoutTicks = 200)
    public static void aFloodlightLightsTheFloorLessWhereItsBeamSlants(GameTestHelper helper) {
        helper.setBlock(CEILING, ModBlocks.lamp("floodlight_normally_on").get().defaultBlockState()
                .setValue(LampBlock.FACING, Direction.DOWN));
        helper.startSequence()
                .thenIdle(SETTLE)
                .thenExecute(() -> {
                    assertLight(helper, FLOOR_BELOW, 15, "the floor straight below");
                    // Three across, three along and six down: the beam meets the floor 35 degrees from
                    // head on, which takes a tenth off, and that far out it has 60% of its centre's light.
                    assertLight(helper, new BlockPos(1, 2, 1), 8, "the floor in the corner");
                    // Under the ceiling beside the lamp the beam does not reach at all.
                    assertLight(helper, new BlockPos(1, 8, 4), 0, "the ceiling behind the lamp");
                })
                .thenSucceed();
    }

    @GameTest(template = ROOM, batch = BATCH, timeoutTicks = 200)
    public static void anLedPanelLightsEverySurfaceItSeesInFull(GameTestHelper helper) {
        helper.setBlock(CEILING, ModBlocks.lamp("led_panel_normally_on").get().defaultBlockState()
                .setValue(LampBlock.FACING, Direction.DOWN));
        helper.startSequence()
                .thenIdle(SETTLE)
                .thenExecute(() -> {
                    assertLight(helper, FLOOR_BELOW, 15, "the floor straight below");
                    assertLight(helper, new BlockPos(1, 2, 1), 15, "the floor in the corner");
                })
                .thenSucceed();
    }

    @GameTest(template = ROOM, batch = BATCH)
    public static void whereTwoBeamsOverlapTheBrighterOneShows(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Block lightBlock = ModBlocks.LIGHT.get();
        BlockPos shared = new BlockPos(4, 4, 4);
        BlockPos light = helper.absolutePos(shared);
        BlockPos ownerA = helper.absolutePos(new BlockPos(2, 4, 4));
        BlockPos ownerB = helper.absolutePos(new BlockPos(6, 4, 4));
        LightField a = new LightField();
        LightField b = new LightField();

        helper.assertTrue(a.add(level, ownerA, light, lightBlock, 6), "the first beam places the light");
        assertLight(helper, shared, 6, "one dim beam");
        helper.assertTrue(b.add(level, ownerB, light, lightBlock, 12), "a brighter beam raises it");
        assertLight(helper, shared, 12, "a dim and a bright beam");
        helper.assertTrue(!a.add(level, ownerA, light, lightBlock, 9), "the dimmer beam changing changes nothing");
        assertLight(helper, shared, 12, "a brighter dim beam, still under the bright one");
        helper.assertTrue(b.remove(level, ownerB, light), "the bright beam leaving dims the light");
        assertLight(helper, shared, 9, "the remaining beam alone");
        helper.assertTrue(a.remove(level, ownerA, light), "the last beam leaving removes the light");
        helper.assertTrue(helper.getBlockState(shared).isAir(), "nothing may be left behind");
        helper.succeed();
    }

    @GameTest(template = ROOM, batch = BATCH)
    public static void aLampRemembersHowBrightEachOfItsLightsWas(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos owner = helper.absolutePos(new BlockPos(4, 6, 4));
        BlockPos bright = helper.absolutePos(new BlockPos(4, 4, 4));
        BlockPos dim = helper.absolutePos(new BlockPos(5, 4, 4));
        LightField field = new LightField();
        field.add(level, owner, bright, ModBlocks.LIGHT.get(), 15);
        field.add(level, owner, dim, ModBlocks.LIGHT.get(), 5);

        CompoundTag saved = new CompoundTag();
        field.save(saved);
        LightField loaded = new LightField();
        loaded.load(saved);
        helper.assertTrue(loaded.levels().equals(field.levels()), "expected " + field.levels() + ", loaded " + loaded.levels());

        // Saved before lights had levels: every one of them was lit in full.
        saved.remove("Levels");
        LightField old = new LightField();
        old.load(saved);
        helper.assertTrue(old.levels().getInt(bright) == 15 && old.levels().getInt(dim) == 15,
                "positions saved without levels must load as full brightness, got " + old.levels());

        field.removeAll(level, owner);
        helper.succeed();
    }
}
