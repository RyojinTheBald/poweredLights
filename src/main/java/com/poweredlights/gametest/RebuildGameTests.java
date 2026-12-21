package com.poweredlights.gametest;

import com.poweredlights.Config;
import com.poweredlights.PoweredLights;
import com.poweredlights.block.LampBlock;
import com.poweredlights.block.entity.LampAim;
import com.poweredlights.block.entity.LampHost;
import com.poweredlights.block.entity.LightField;
import com.poweredlights.light.BeamScan;
import com.poweredlights.light.BeamWatch;
import com.poweredlights.power.PowerRequirement;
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
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** When light sources rebuild their light, and how much they do per tick. Room coordinates as in LampGameTests. */
@GameTestHolder(PoweredLights.MOD_ID)
@PrefixGameTestTemplate(false)
public final class RebuildGameTests {
    private static final String ROOM = "room";
    /** No budget; the power requirement is off. */
    private static final String UNLIMITED = "poweredlights_rebuilds";
    /** A budget small enough that a rebuild takes many ticks. */
    private static final String SMALL_BUDGET = "poweredlights_small_budget";
    /** As SMALL_BUDGET, alone, because the test wipes the level's in-memory light ownership. */
    private static final String RELOAD_MID_REBUILD = "poweredlights_reload_mid_rebuild";
    /** As SMALL_BUDGET, alone, so that only the two lamps under test compete for the budget. */
    private static final String CONTENTION = "poweredlights_contention";
    private static final long SMALL_READS = 3000L;
    private static final long SMALL_CHANGES = 40L;

    private static final BlockPos LAMP = new BlockPos(4, 8, 4);
    private static final int SETTLE = 14;

    private RebuildGameTests() {
    }

    @BeforeBatch(batch = UNLIMITED)
    public static void beforeUnlimited(ServerLevel level) {
        PowerRequirement.forceForTests(false);
    }

    @AfterBatch(batch = UNLIMITED)
    public static void afterUnlimited(ServerLevel level) {
        PowerRequirement.forceForTests(null);
    }

    @BeforeBatch(batch = SMALL_BUDGET)
    public static void beforeSmallBudget(ServerLevel level) {
        PowerRequirement.forceForTests(false);
        Config.budgetForTests(SMALL_READS, SMALL_CHANGES);
    }

    @AfterBatch(batch = SMALL_BUDGET)
    public static void afterSmallBudget(ServerLevel level) {
        PowerRequirement.forceForTests(null);
        Config.budgetForTests(null, null);
    }

    @BeforeBatch(batch = RELOAD_MID_REBUILD)
    public static void beforeReload(ServerLevel level) {
        PowerRequirement.forceForTests(false);
        Config.budgetForTests(SMALL_READS, SMALL_CHANGES);
    }

    @AfterBatch(batch = RELOAD_MID_REBUILD)
    public static void afterReload(ServerLevel level) {
        PowerRequirement.forceForTests(null);
        Config.budgetForTests(null, null);
    }

    @BeforeBatch(batch = CONTENTION)
    public static void beforeContention(ServerLevel level) {
        PowerRequirement.forceForTests(false);
        Config.budgetForTests(SMALL_READS, SMALL_CHANGES);
    }

    @AfterBatch(batch = CONTENTION)
    public static void afterContention(ServerLevel level) {
        PowerRequirement.forceForTests(null);
        Config.budgetForTests(null, null);
    }

    /**
     * One source that never stops rebuilding (something keeps changing in its light) must not keep
     * another from getting its light: the budget is shared out, not taken by whoever ticks first.
     */
    @GameTest(template = ROOM, batch = CONTENTION, timeoutTicks = 1500)
    public static void aBusySourceDoesNotStarveItsNeighbour(GameTestHelper helper) {
        BlockPos second = new BlockPos(2, 8, 2);
        helper.setBlock(LAMP, litCeilingFloodlight());
        long[] secondPlacedAt = {-1};
        helper.onEachTick(() -> {
            if (helper.getBlockEntity(LAMP) instanceof LampHost busy) {
                busy.logic().lights().askForRebuild();
            }
        });
        helper.startSequence()
                .thenIdle(30)
                .thenExecute(() -> {
                    helper.setBlock(second, litCeilingFloodlight());
                    secondPlacedAt[0] = helper.getTick();
                })
                .thenIdle(8)
                .thenWaitUntil(() -> {
                    LampHost neighbour = helper.getBlockEntity(second);
                    helper.assertTrue(!neighbour.logic().driver().isBusy() && !neighbour.logic().lights().positions().isEmpty(),
                            "the second lamp has not finished its light yet");
                })
                .thenExecute(() -> {
                    long took = helper.getTick() - secondPlacedAt[0];
                    helper.assertTrue(took <= 200, "the second lamp needed " + took
                            + " ticks to light up next to a busy one; alone it needs about 35");
                })
                .thenSucceed();
    }

    @GameTest(template = ROOM, batch = UNLIMITED, timeoutTicks = 300)
    public static void lightDestroyedFromOutsideIsPutBack(GameTestHelper helper) {
        helper.setBlock(LAMP, litCeilingFloodlight());
        BlockPos onTheFloor = new BlockPos(4, 2, 4);
        helper.startSequence()
                .thenIdle(SETTLE)
                .thenExecute(() -> {
                    helper.assertBlockPresent(ModBlocks.LIGHT.get(), onTheFloor);
                    // An explosion, a piston, a bucket of water come and gone: the light block is
                    // destroyed while everything the beam lands on is as it was.
                    helper.setBlock(onTheFloor, Blocks.AIR);
                })
                .thenIdle(45)
                .thenExecute(() -> helper.assertTrue(lights(helper).equals(expectedLights(helper)),
                        "a destroyed light block must be put back by the next rebuild"))
                .thenSucceed();
    }

    /**
     * A block put in the middle of a beam, touching none of its light, shades what is behind it and
     * is lit itself; taking it away again undoes both.
     */
    @GameTest(template = ROOM, batch = UNLIMITED, timeoutTicks = 300)
    public static void aBlockPlacedInMidBeamIsNoticed(GameTestHelper helper) {
        helper.setBlock(LAMP, ModBlocks.lamp("spotlight_normally_on").get().defaultBlockState()
                .setValue(LampBlock.FACING, Direction.DOWN));
        BlockPos onTheFloor = new BlockPos(4, 2, 4);
        BlockPos inMidBeam = new BlockPos(4, 5, 4);
        BlockPos onTopOfIt = new BlockPos(4, 6, 4);
        int[] rebuilds = {0};
        helper.startSequence()
                .thenIdle(SETTLE)
                .thenExecute(() -> {
                    helper.assertBlockPresent(ModBlocks.LIGHT.get(), onTheFloor);
                    for (Direction side : Direction.values()) {
                        helper.assertTrue(!helper.getBlockState(inMidBeam.relative(side)).is(ModBlocks.LIGHT.get()),
                                "precondition: no light beside the place the block goes");
                    }
                    helper.setBlock(inMidBeam, Blocks.STONE);
                })
                .thenIdle(45)
                .thenExecute(() -> {
                    helper.assertBlockPresent(ModBlocks.LIGHT.get(), onTopOfIt);
                    helper.assertTrue(!helper.getBlockState(onTheFloor).is(ModBlocks.LIGHT.get()),
                            "the floor in the block's shadow must go dark");
                    helper.setBlock(inMidBeam, Blocks.AIR);
                })
                .thenIdle(45)
                .thenExecute(() -> {
                    helper.assertBlockPresent(ModBlocks.LIGHT.get(), onTheFloor);
                    helper.assertTrue(helper.getBlockState(onTopOfIt).isAir(), "the light on the block must go with it");
                    rebuilds[0] = host(helper).logic().driver().rebuildCount();
                })
                .thenIdle(60)
                .thenExecute(() -> helper.assertTrue(host(helper).logic().driver().rebuildCount() == rebuilds[0],
                        "with nothing changing, the lamp must not keep rebuilding"))
                .thenSucceed();
    }

    /** A lamp's beam is watched for block changes exactly while the lamp is lit and in the world. */
    @GameTest(template = ROOM, batch = UNLIMITED, timeoutTicks = 200)
    public static void aBeamIsWatchedOnlyWhileItsLampIsLit(GameTestHelper helper) {
        BlockPos lamp = helper.absolutePos(LAMP);
        helper.setBlock(LAMP, litCeilingFloodlight());
        helper.startSequence()
                .thenIdle(SETTLE)
                .thenExecute(() -> {
                    helper.assertTrue(BeamWatch.isWatching(helper.getLevel(), lamp), "a lit lamp's beam must be watched");
                    helper.setBlock(LAMP.above(), Blocks.REDSTONE_BLOCK);
                })
                .thenIdle(SETTLE)
                .thenExecute(() -> {
                    BlockState state = helper.getBlockState(LAMP);
                    helper.assertTrue(!((LampBlock) state.getBlock()).isLit(state),
                            "precondition: a redstone signal turns a normally-on lamp off");
                    helper.assertTrue(!BeamWatch.isWatching(helper.getLevel(), lamp), "a dark lamp has no beam to watch");
                    helper.setBlock(LAMP.above(), Blocks.STONE);
                })
                .thenIdle(SETTLE)
                .thenExecute(() -> {
                    helper.assertTrue(BeamWatch.isWatching(helper.getLevel(), lamp), "lit again, watched again");
                    helper.setBlock(LAMP, Blocks.AIR);
                })
                .thenIdle(2)
                .thenExecute(() -> helper.assertTrue(!BeamWatch.isWatching(helper.getLevel(), lamp),
                        "a lamp that is gone must not be watched"))
                .thenSucceed();
    }

    /** A block changing beside a beam, or inside its cone but out of its sight, is none of the lamp's business. */
    @GameTest(template = ROOM, batch = UNLIMITED, timeoutTicks = 200)
    public static void aBlockChangingWhereTheBeamDoesNotReachCostsNoRebuild(GameTestHelper helper) {
        helper.setBlock(LAMP, litCeilingFloodlight());
        // Under the ceiling in a corner: level with the lamp, well outside a beam pointing down.
        BlockPos besideTheBeam = new BlockPos(1, 8, 1);
        // Straight below the lamp, but under the floor.
        BlockPos underTheFloor = new BlockPos(4, 0, 4);
        int[] rebuilds = {0};
        helper.startSequence()
                .thenIdle(SETTLE)
                .thenExecute(() -> {
                    rebuilds[0] = host(helper).logic().driver().rebuildCount();
                    helper.setBlock(besideTheBeam, Blocks.STONE);
                    helper.setBlock(besideTheBeam, Blocks.AIR);
                    BlockState wasUnderTheFloor = helper.getBlockState(underTheFloor);
                    helper.setBlock(underTheFloor, Blocks.GLOWSTONE);
                    helper.setBlock(underTheFloor, wasUnderTheFloor);

                })
                .thenIdle(40)
                .thenExecute(() -> helper.assertTrue(host(helper).logic().driver().rebuildCount() == rebuilds[0],
                        "changes the beam cannot reach must not make the lamp rebuild"))
                .thenSucceed();
    }

    // ------------------------------------------------------------------------ rate limiting

    @GameTest(template = ROOM, batch = UNLIMITED, timeoutTicks = 300)
    public static void blockChangesInsideTheBeamCostAtMostOneRebuildPerSecond(GameTestHelper helper) {
        helper.setBlock(LAMP, litCeilingFloodlight());
        BlockPos busy = new BlockPos(3, 2, 3);
        int[] rebuildsBefore = {0};
        boolean[] churning = {false};
        helper.onEachTick(() -> {
            if (churning[0]) {
                // A piston, a farm, a door: something changing a block in the light every single tick.
                helper.setBlock(busy, helper.getBlockState(busy).isAir() ? Blocks.STONE : Blocks.AIR);
            }
        });
        helper.startSequence()
                .thenIdle(SETTLE)
                .thenExecute(() -> {
                    rebuildsBefore[0] = host(helper).logic().driver().rebuildCount();
                    churning[0] = true;
                })
                .thenIdle(60)
                .thenExecute(() -> {
                    churning[0] = false;
                    helper.setBlock(busy, Blocks.STONE);
                    int rebuilds = host(helper).logic().driver().rebuildCount() - rebuildsBefore[0];
                    helper.assertTrue(rebuilds >= 1, "block changes in the beam must cause a rebuild");
                    helper.assertTrue(rebuilds <= 4, "60 ticks of block changes caused " + rebuilds
                            + " rebuilds; at most one a second is allowed");
                })
                .thenIdle(45)
                .thenExecute(() -> helper.assertTrue(lights(helper).equals(expectedLights(helper)),
                        "after the changes stop the light must match the final surroundings"))
                .thenSucceed();
    }

    @GameTest(template = ROOM, batch = UNLIMITED, timeoutTicks = 300)
    public static void changingTheBeamRepeatedlyCostsOneRebuildOnceItSettles(GameTestHelper helper) {
        helper.setBlock(LAMP, litCeilingFloodlight());
        int[] rebuildsBefore = {0};
        int[] turns = {0};
        helper.onEachTick(() -> {
            if (turns[0] > 0) {
                turns[0]--;
                host(helper).logic().setAim(new LampAim(0, 10 + 10 * (turns[0] % 3)));
            }
        });
        helper.startSequence()
                .thenIdle(SETTLE)
                .thenExecute(() -> {
                    rebuildsBefore[0] = host(helper).logic().driver().rebuildCount();
                    turns[0] = 8; // eight changes of direction on eight consecutive ticks
                })
                .thenIdle(45)
                .thenExecute(() -> {
                    int rebuilds = host(helper).logic().driver().rebuildCount() - rebuildsBefore[0];
                    helper.assertTrue(rebuilds == 1, "eight quick changes of direction caused " + rebuilds + " rebuilds");
                    Set<BlockPos> missing = new HashSet<>(expectedLights(helper));
                    missing.removeAll(lights(helper));
                    Set<BlockPos> extra = new HashSet<>(lights(helper));
                    extra.removeAll(expectedLights(helper));
                    helper.assertTrue(lights(helper).equals(expectedLights(helper)), "and the light must match the final direction: missing "
                            + missing + " extra " + extra);
                })
                .thenSucceed();
    }

    @GameTest(template = ROOM, batch = UNLIMITED, timeoutTicks = 300)
    public static void aSmallChangeOfDirectionOnlyTouchesTheBlocksThatDiffer(GameTestHelper helper) {
        helper.setBlock(LAMP, litCeilingFloodlight());
        java.util.Map<BlockPos, Integer> before = new java.util.HashMap<>();
        int[] changesBefore = {0};
        helper.startSequence()
                .thenIdle(SETTLE)
                .thenExecute(() -> {
                    before.putAll(lightLevels(helper));
                    changesBefore[0] = host(helper).logic().lights().changeCount();
                    host(helper).logic().setAim(new LampAim(0, 30));
                })
                .thenIdle(45)
                .thenExecute(() -> {
                    java.util.Map<BlockPos, Integer> after = lightLevels(helper);
                    // A position differs if it is lit in one beam only, or lit at another level.
                    Set<BlockPos> everywhere = new HashSet<>(before.keySet());
                    everywhere.addAll(after.keySet());
                    long differing = everywhere.stream().filter(pos -> !java.util.Objects.equals(before.get(pos), after.get(pos))).count();
                    long same = everywhere.size() - differing;
                    int changes = host(helper).logic().lights().changeCount() - changesBefore[0];
                    helper.assertTrue(differing > 0 && same > 0, "precondition: the two beams overlap but differ");
                    helper.assertTrue(changes == differing, "the beams differ in " + differing
                            + " positions but " + changes + " light blocks were placed or removed");
                })
                .thenSucceed();
    }

    /** Every light block in the room and its level. */
    private static java.util.Map<BlockPos, Integer> lightLevels(GameTestHelper helper) {
        java.util.Map<BlockPos, Integer> levels = new java.util.HashMap<>();
        for (BlockPos pos : lights(helper)) {
            levels.put(pos, helper.getBlockState(pos).getValue(com.poweredlights.block.BeamLightBlock.LEVEL));
        }
        return levels;
    }

    // ------------------------------------------------------------------------------ budget

    @GameTest(template = ROOM, batch = SMALL_BUDGET, timeoutTicks = 1200)
    public static void rebuildIsSpreadOverTicksUnderASmallBudget(GameTestHelper helper) {
        helper.setBlock(LAMP, litCeilingFloodlight());
        int[] previous = {0};
        int[] biggestStep = {0};
        boolean[] sawPartial = {false};
        int[] expectedSize = {-1};
        helper.onEachTick(() -> {
            int now = lights(helper).size();
            biggestStep[0] = Math.max(biggestStep[0], Math.abs(now - previous[0]));
            previous[0] = now;
            if (expectedSize[0] > 0 && now > 0 && now < expectedSize[0]) {
                sawPartial[0] = true;
            }
        });
        helper.startSequence()
                .thenIdle(2)
                .thenExecute(() -> expectedSize[0] = expectedLights(helper).size())
                .thenIdle(12)
                .thenExecute(() -> helper.assertTrue(lights(helper).size() < expectedSize[0],
                        "with " + SMALL_READS + " reads a tick the beam cannot be complete after 14 ticks"))
                .thenWaitUntil(() -> helper.assertTrue(lights(helper).equals(expectedLights(helper)),
                        "the rebuild has not finished yet"))
                .thenExecute(() -> {
                    helper.assertTrue(sawPartial[0], "the light should have appeared over several ticks");
                    helper.assertTrue(biggestStep[0] <= SMALL_CHANGES, "a tick changed " + biggestStep[0]
                            + " light blocks; the budget is " + SMALL_CHANGES + " for the whole server");
                })
                .thenSucceed();
    }

    @GameTest(template = ROOM, batch = SMALL_BUDGET, timeoutTicks = 1200)
    public static void lampRemovedMidRebuildLeavesNothing(GameTestHelper helper) {
        helper.setBlock(LAMP, litCeilingFloodlight());
        boolean[] removed = {false};
        int[] ticksSinceRemoval = {0};
        helper.onEachTick(() -> {
            if (!removed[0]) {
                if (!lights(helper).isEmpty() && host(helper).logic().driver().isBusy()) {
                    removed[0] = true;
                    helper.setBlock(LAMP, Blocks.AIR);
                }
                return;
            }
            if (++ticksSinceRemoval[0] == 5) {
                helper.assertTrue(lights(helper).isEmpty(), "light left behind by a lamp removed mid-rebuild: " + lights(helper));
                helper.succeed();
            }
        });
    }

    @GameTest(template = ROOM, batch = RELOAD_MID_REBUILD, timeoutTicks = 1200)
    public static void reloadMidRebuildLeavesNoOrphans(GameTestHelper helper) {
        helper.setBlock(LAMP, litCeilingFloodlight());
        boolean[] reloaded = {false};
        helper.onEachTick(() -> {
            if (!reloaded[0] && !lights(helper).isEmpty() && host(helper).logic().driver().isBusy()) {
                reloaded[0] = true;
                // A server stopping and starting again half way through a rebuild: the chunk unloads
                // (no clean-up), in-memory ownership is lost, the block entity returns from its save.
                ServerLevel level = helper.getLevel();
                BlockPos pos = helper.absolutePos(LAMP);
                BlockEntity old = level.getBlockEntity(pos);
                CompoundTag saved = old.saveWithFullMetadata(level.registryAccess());
                old.onChunkUnloaded();
                level.removeBlockEntity(pos);
                LightField.forget(level);
                level.setBlockEntity(BlockEntity.loadStatic(pos, level.getBlockState(pos), saved, level.registryAccess()));
            }
        });
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(reloaded[0], "the rebuild has not started placing light yet"))
                .thenWaitUntil(() -> helper.assertTrue(lights(helper).equals(expectedLights(helper)),
                        "the reloaded lamp has not finished its light yet"))
                .thenExecute(() -> helper.setBlock(LAMP, helper.getBlockState(LAMP).setValue(LampBlock.POWERED, true)))
                .thenWaitUntil(() -> helper.assertTrue(lights(helper).isEmpty(),
                        "light blocks still present after switching the reloaded lamp off: " + lights(helper)))
                .thenSucceed();
    }

    // ----------------------------------------------------------------------------- helpers

    private static BlockState litCeilingFloodlight() {
        return ModBlocks.lamp("floodlight_normally_on").get().defaultBlockState()
                .setValue(LampBlock.FACING, Direction.DOWN);
    }

    private static LampHost host(GameTestHelper helper) {
        return (LampHost) helper.getBlockEntity(LAMP);
    }

    /** What the lamp at LAMP should light right now, in room coordinates. */
    private static Set<BlockPos> expectedLights(GameTestHelper helper) {
        BlockState state = helper.getBlockState(LAMP);
        LampBlock lamp = (LampBlock) state.getBlock();
        Vec3 direction = host(helper).logic().beamDirection(state, lamp);
        BlockPos origin = helper.absolutePos(LAMP);
        BlockPos corner = helper.absolutePos(BlockPos.ZERO);
        Set<BlockPos> expected = new HashSet<>();
        for (BlockPos light : BeamScan.cone(helper.getLevel(), origin, direction, 48, Math.toRadians(45.0),
                com.poweredlights.Config.surfaceLight(lamp.family())).runToCompletion()) {
            expected.add(light.subtract(corner));
        }
        return expected;
    }

    /**
     * Every light block in and just around the room; the margin catches any light that gets out of it.
     */
    private static Set<BlockPos> lights(GameTestHelper helper) {
        Set<BlockPos> found = new HashSet<>();
        for (BlockPos pos : BlockPos.betweenClosed(-2, -1, -2, 10, 11, 10)) {
            if (helper.getBlockState(pos).is(ModBlocks.LIGHT.get())) {
                found.add(pos.immutable());
            }
        }
        return found;
    }
}
