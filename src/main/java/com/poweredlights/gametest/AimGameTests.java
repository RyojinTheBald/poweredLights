package com.poweredlights.gametest;

import com.mojang.authlib.GameProfile;
import com.poweredlights.PoweredLights;
import com.poweredlights.block.LampBlock;
import com.poweredlights.block.entity.AimPicker;
import com.poweredlights.block.entity.LampAim;
import com.poweredlights.block.entity.LampHost;
import com.poweredlights.power.PowerRequirement;
import com.poweredlights.registry.ModBlocks;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Pointing floodlights and spotlights. Room coordinates as in LampGameTests. */
@GameTestHolder(PoweredLights.MOD_ID)
@PrefixGameTestTemplate(false)
public final class AimGameTests {
    private static final String ROOM = "room";
    private static final String BATCH = "poweredlights_aim";
    private static final BlockPos LAMP = new BlockPos(4, 8, 4);
    /** A block in the west wall, and the air next to it where its light lands. */
    private static final BlockPos WEST_WALL = new BlockPos(0, 4, 4);
    private static final BlockPos BY_WEST_WALL = new BlockPos(1, 4, 4);
    private static final BlockPos BY_EAST_WALL = new BlockPos(7, 4, 4);
    private static final BlockPos FLOOR_BELOW = new BlockPos(4, 2, 4);
    private static final int REBUILD = 30;

    private AimGameTests() {
    }

    @BeforeBatch(batch = BATCH)
    public static void before(ServerLevel level) {
        PowerRequirement.forceForTests(false);
    }

    @AfterBatch(batch = BATCH)
    public static void after(ServerLevel level) {
        PowerRequirement.forceForTests(null);
    }

    private static BlockState ceilingLamp(String name) {
        return ModBlocks.lamp(name).get().defaultBlockState().setValue(LampBlock.FACING, Direction.DOWN);
    }

    /**
     * A player that exists only for the test. Not a mock player added to the level: other mods greet
     * a joining player with network messages a mock connection cannot carry.
     */
    private static ServerPlayer testPlayer(GameTestHelper helper) {
        return FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "aim-test"));
    }

    private static LampHost host(GameTestHelper helper) {
        return (LampHost) helper.getBlockEntity(LAMP);
    }

    private static boolean lit(GameTestHelper helper, BlockPos pos) {
        return helper.getBlockState(pos).is(ModBlocks.LIGHT.get());
    }

    @GameTest(template = ROOM, batch = BATCH, timeoutTicks = 200)
    public static void aimedSpotlightLightsItsTargetAndNothingElse(GameTestHelper helper) {
        helper.setBlock(LAMP, ceilingLamp("spotlight_normally_on"));
        helper.startSequence()
                .thenIdle(12)
                .thenExecute(() -> {
                    helper.assertTrue(lit(helper, FLOOR_BELOW), "precondition: a ceiling spotlight starts by lighting the floor");
                    boolean aimed = AimPicker.aimAt(helper.getLevel(), helper.absolutePos(LAMP), helper.absolutePos(WEST_WALL));
                    helper.assertTrue(aimed, "a wall below the ceiling is a valid target");
                })
                .thenIdle(REBUILD)
                .thenExecute(() -> {
                    helper.assertTrue(lit(helper, BY_WEST_WALL), "the beam must land on the wall it was aimed at");
                    helper.assertTrue(!lit(helper, BY_EAST_WALL), "and not on the opposite wall");
                    helper.assertTrue(!lit(helper, FLOOR_BELOW), "nor straight down any more");
                    Vec3 beam = host(helper).logic().beamDirection(helper.getBlockState(LAMP),
                            (com.poweredlights.block.LampBlock) helper.getBlockState(LAMP).getBlock());
                    Vec3 wanted = Vec3.atCenterOf(WEST_WALL).subtract(Vec3.atCenterOf(LAMP)).normalize();
                    helper.assertTrue(beam.dot(wanted) > Math.cos(Math.toRadians(1.5)),
                            "the beam should point at the target to within a degree, got " + beam + " for " + wanted);
                })
                .thenSucceed();
    }

    @GameTest(template = ROOM, batch = BATCH)
    public static void aLampPlacedOnAFloorLeansTheWayItsPlacerLooked(GameTestHelper helper) {
        BlockPos onTheFloor = new BlockPos(4, 2, 4);
        BlockState state = ModBlocks.lamp("floodlight_normally_on").get().defaultBlockState()
                .setValue(LampBlock.FACING, Direction.UP);
        helper.setBlock(onTheFloor, state);
        ServerPlayer placer = testPlayer(helper);
        placer.setYRot(90.0F);
        helper.assertTrue(placer.getDirection() == Direction.WEST, "precondition: the placer looks west");
        state.getBlock().setPlacedBy(helper.getLevel(), helper.absolutePos(onTheFloor), state, placer,
                new net.minecraft.world.item.ItemStack(state.getBlock()));
        LampAim aim = ((LampHost) helper.getBlockEntity(onTheFloor)).logic().aim();
        helper.assertTrue(aim.tilt() == 0, "a new lamp looks straight out: " + aim);
        Vec3 leaning = aim.withTilt(90).direction(Direction.UP);
        helper.assertTrue(leaning.distanceTo(new Vec3(-1, 0, 0)) < 1.0e-6,
                "tilting it leans the head west, the way the placer looked: " + leaning);

        // A lamp that arrives already aimed (a copied one) keeps its aim.
        LampAim copied = new LampAim(33, 44);
        ((LampHost) helper.getBlockEntity(onTheFloor)).logic().setAim(copied);
        state.getBlock().setPlacedBy(helper.getLevel(), helper.absolutePos(onTheFloor), state, placer,
                new net.minecraft.world.item.ItemStack(state.getBlock()));
        helper.assertTrue(copied.equals(((LampHost) helper.getBlockEntity(onTheFloor)).logic().aim()),
                "placing must not overwrite an aim the lamp came with");
        helper.succeed();
    }

    @GameTest(template = ROOM, batch = BATCH)
    public static void impossibleTargetsAreRefusedAndChangeNothing(GameTestHelper helper) {
        helper.setBlock(LAMP, ceilingLamp("floodlight_normally_on"));
        helper.runAfterDelay(8, () -> {
            ServerLevel level = helper.getLevel();
            BlockPos lamp = helper.absolutePos(LAMP);
            LampAim before = host(helper).logic().aim();
            helper.assertTrue(!AimPicker.aimAt(level, lamp, lamp.above(3)),
                    "a ceiling lamp cannot aim up through its mount");
            helper.assertTrue(!AimPicker.aimAt(level, lamp, lamp), "a lamp cannot aim at itself");
            helper.assertTrue(!AimPicker.aimAt(level, lamp.below(3), lamp), "there is no lamp at that position");
            helper.assertTrue(before.equals(host(helper).logic().aim()), "a refused target must not change the aim");
            helper.succeed();
        });
    }

    @GameTest(template = ROOM, batch = BATCH)
    public static void pickModeAimsAtTheNextBlockClickedOnly(GameTestHelper helper) {
        helper.setBlock(LAMP, ceilingLamp("floodlight_normally_on"));
        helper.runAfterDelay(8, () -> {
            ServerPlayer player = testPlayer(helper);
            BlockPos lamp = helper.absolutePos(LAMP);
            BlockPos target = helper.absolutePos(WEST_WALL);
            helper.assertTrue(!AimPicker.handleClick(player, target, false), "no pick in progress: clicks pass through");
            AimPicker.begin(player, lamp);
            helper.assertTrue(AimPicker.isPicking(player), "pick mode should be on");
            helper.assertTrue(AimPicker.handleClick(player, target, false), "the click is consumed by pick mode");
            helper.assertTrue(!AimPicker.isPicking(player), "one click ends pick mode");
            LampAim aim = host(helper).logic().aim();
            helper.assertTrue(aim.tilt() > 30, "the lamp should have turned towards the wall, got " + aim);
            // One physical click reaches the server once per hand. The other hand's copy must be
            // swallowed too, or an off-hand torch lands on the block that was only meant as a target.
            helper.assertTrue(AimPicker.handleClick(player, target, false),
                    "the other hand's copy of the same click is swallowed as well");
            helper.runAfterDelay(2, () -> {
                helper.assertTrue(!AimPicker.handleClick(player, target, false), "later clicks pass through again");
                helper.succeed();
            });
        });
    }

    @GameTest(template = ROOM, batch = BATCH)
    public static void pickModeEndsWhenThePlayerLeaves(GameTestHelper helper) {
        helper.setBlock(LAMP, ceilingLamp("floodlight_normally_on"));
        helper.runAfterDelay(8, () -> {
            ServerPlayer player = testPlayer(helper);
            AimPicker.begin(player, helper.absolutePos(LAMP));
            AimPicker.forget(player);
            helper.assertTrue(!AimPicker.isPicking(player), "a player who has left is no longer picking");
            helper.assertTrue(!AimPicker.handleClick(player, helper.absolutePos(WEST_WALL), false),
                    "and their next click, in this world or another, is an ordinary click");
            helper.succeed();
        });
    }

    @GameTest(template = ROOM, batch = BATCH, timeoutTicks = 800)
    public static void pickModeCancelsOnSneakAndTimesOut(GameTestHelper helper) {
        helper.setBlock(LAMP, ceilingLamp("floodlight_normally_on"));
        ServerPlayer[] player = {null};
        helper.startSequence()
                .thenIdle(8)
                .thenExecute(() -> {
                    player[0] = testPlayer(helper);
                    LampAim before = host(helper).logic().aim();
                    AimPicker.begin(player[0], helper.absolutePos(LAMP));
                    helper.assertTrue(AimPicker.handleClick(player[0], helper.absolutePos(WEST_WALL), true),
                            "a sneak-click is consumed");
                    helper.assertTrue(!AimPicker.isPicking(player[0]), "sneaking cancels pick mode");
                    helper.assertTrue(before.equals(host(helper).logic().aim()), "cancelling must not change the aim");
                    AimPicker.begin(player[0], helper.absolutePos(LAMP));
                })
                .thenIdle(AimPicker.TIMEOUT_TICKS + 5)
                .thenExecute(() -> {
                    helper.assertTrue(!AimPicker.isPicking(player[0]), "pick mode must time out");
                })
                .thenSucceed();
    }

    /** Create's value board on the lamp. Passes trivially without Create; CreateTestSupport is only reached with it. */
    @GameTest(template = ROOM, batch = BATCH)
    public static void createValueBoardSetsPanAndTiltAndStartsPicking(GameTestHelper helper) {
        if (!com.poweredlights.compat.Compat.create()) {
            helper.succeed();
            return;
        }
        helper.setBlock(LAMP, ceilingLamp("floodlight_normally_on"));
        helper.runAfterDelay(8, () -> {
            ServerLevel level = helper.getLevel();
            BlockPos lamp = helper.absolutePos(LAMP);
            ServerPlayer player = testPlayer(helper);
            helper.assertTrue(com.poweredlights.compat.create.CreateTestSupport.boardRows(level, lamp, player) == 5,
                    "the board has pan left/right, tilt up/down and aim-at-block rows");
            helper.assertTrue(com.poweredlights.compat.create.CreateTestSupport.boxIsOnTheFront(level, lamp, Vec3.atBottomCenterOf(lamp)),
                    "the value box must be where a click on the front of the lamp lands");

            choose(level, lamp, player, 1, 40);
            helper.assertTrue(new LampAim(40, 0).equals(host(helper).logic().aim()), "pan right 40: " + host(helper).logic().aim());
            choose(level, lamp, player, 2, 120);
            helper.assertTrue(new LampAim(40, 90).equals(host(helper).logic().aim()), "tilt up is capped at 90 and keeps pan: " + host(helper).logic().aim());
            choose(level, lamp, player, 0, 25);
            helper.assertTrue(new LampAim(-25, 90).equals(host(helper).logic().aim()), "pan left 25 keeps tilt: " + host(helper).logic().aim());
            choose(level, lamp, player, 3, 30);
            helper.assertTrue(new LampAim(-25, -30).equals(host(helper).logic().aim()), "tilt down 30 keeps pan: " + host(helper).logic().aim());

            choose(level, lamp, player, 4, 0);
            helper.assertTrue(AimPicker.isPicking(player), "the aim-at-block row starts target picking");
            helper.assertTrue(new LampAim(-25, -30).equals(host(helper).logic().aim()), "and does not itself move the lamp");
            AimPicker.handleClick(player, lamp.below(4), true);
            helper.assertTrue(!AimPicker.isPicking(player), "precondition: picking cancelled");
            // A tap on the value box by a real player starts picking through the same call as the row
            // above. A fake player's tap must not: Create routes a deployer's every use to the tap
            // handler, under its owner's identity.
            com.poweredlights.compat.create.CreateTestSupport.tap(level, lamp, player);
            helper.assertTrue(!AimPicker.isPicking(player), "a fake player's tap must not start target picking");
            helper.succeed();
        });
    }

    private static void choose(ServerLevel level, BlockPos lamp, ServerPlayer player, int row, int value) {
        com.poweredlights.compat.create.CreateTestSupport.choose(level, lamp, player, row, value);
    }

    @GameTest(template = ROOM, batch = BATCH)
    public static void sneakClickSwingsTheHeadTowardsTheClickedSide(GameTestHelper helper) {
        helper.setBlock(LAMP, ceilingLamp("floodlight_normally_on"));
        helper.runAfterDelay(8, () -> {
            ServerPlayer player = testPlayer(helper);
            BlockPos lamp = helper.absolutePos(LAMP);
            BlockState state = helper.getBlockState(LAMP);
            double step = Math.sin(Math.toRadians(15.0));

            InteractionResult standing = state.useWithoutItem(helper.getLevel(), player,
                    new BlockHitResult(Vec3.atCenterOf(lamp), Direction.EAST, lamp, false));
            helper.assertTrue(!standing.consumesAction() && host(helper).logic().aim().equals(LampAim.NONE),
                    "a plain click does not move the head");

            player.setShiftKeyDown(true);
            InteractionResult east = state.useWithoutItem(helper.getLevel(), player,
                    new BlockHitResult(Vec3.atCenterOf(lamp), Direction.EAST, lamp, false));
            Vec3 afterEast = host(helper).logic().aim().direction(Direction.DOWN);
            helper.assertTrue(east.consumesAction(), "a sneak-click on the lamp is handled");
            helper.assertTrue(Math.abs(afterEast.x - step) < 0.02 && Math.abs(afterEast.z) < 0.02,
                    "clicking the east side swings the beam 15 degrees east: " + afterEast);

            state.useWithoutItem(helper.getLevel(), player,
                    new BlockHitResult(Vec3.atCenterOf(lamp), Direction.NORTH, lamp, false));
            Vec3 afterNorth = host(helper).logic().aim().direction(Direction.DOWN);
            helper.assertTrue(afterNorth.z < -0.2 && afterNorth.x > 0.2,
                    "then clicking the north side swings it north as well: " + afterNorth);
            helper.succeed();
        });
    }
}
