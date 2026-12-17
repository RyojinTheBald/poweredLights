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

    /** A test player standing under the lamp, within reach of it. */
    private static ServerPlayer playerAtTheLamp(GameTestHelper helper) {
        ServerPlayer player = testPlayer(helper);
        player.setPos(Vec3.atBottomCenterOf(helper.absolutePos(LAMP).below(3)));
        return player;
    }

    @GameTest(template = ROOM, batch = BATCH)
    public static void aPlayerChoosingATargetAimsTheLampAtTheBlockTheyPick(GameTestHelper helper) {
        helper.setBlock(LAMP, ceilingLamp("floodlight_normally_on"));
        helper.runAfterDelay(8, () -> {
            ServerPlayer player = playerAtTheLamp(helper);
            BlockPos lamp = helper.absolutePos(LAMP);
            BlockPos target = helper.absolutePos(WEST_WALL);
            helper.assertTrue(AimPicker.pick(player, target) == AimPicker.Outcome.NOT_PICKING,
                    "a target from a player who is not choosing one is ignored");
            helper.assertTrue(host(helper).logic().aim().equals(LampAim.NONE), "and moves nothing");
            helper.assertTrue(AimPicker.begin(player, lamp), "a player at the lamp can start choosing");
            helper.assertTrue(AimPicker.isPicking(player), "and is then choosing");
            helper.assertTrue(AimPicker.pick(player, target) == AimPicker.Outcome.AIMED, "the wall is a valid target");
            helper.assertTrue(!AimPicker.isPicking(player), "choosing ends once a target is set");
            LampAim aim = host(helper).logic().aim();
            helper.assertTrue(aim.tilt() > 30, "the lamp should have turned towards the wall, got " + aim);
            helper.assertTrue(AimPicker.pick(player, lamp.below(4)) == AimPicker.Outcome.NOT_PICKING
                    && aim.equals(host(helper).logic().aim()), "a later target is ignored again");
            helper.succeed();
        });
    }

    /** The reported fault: the choosing used to end by itself, and far targets could not be reached in time. */
    @GameTest(template = ROOM, batch = BATCH, timeoutTicks = 900)
    public static void choosingATargetLastsUntilItIsDoneHoweverLongAndFarThePlayerGoes(GameTestHelper helper) {
        helper.setBlock(LAMP, ceilingLamp("floodlight_normally_on"));
        ServerPlayer[] player = {null};
        helper.startSequence()
                .thenIdle(8)
                .thenExecute(() -> {
                    player[0] = playerAtTheLamp(helper);
                    helper.assertTrue(AimPicker.begin(player[0], helper.absolutePos(LAMP)), "precondition: choosing started");
                })
                .thenIdle(700)
                .thenExecute(() -> {
                    helper.assertTrue(AimPicker.isPicking(player[0]), "choosing must not end by itself");
                    player[0].setPos(Vec3.atBottomCenterOf(helper.absolutePos(LAMP).offset(60, 0, 60)));
                    helper.assertTrue(AimPicker.pick(player[0], helper.absolutePos(WEST_WALL)) == AimPicker.Outcome.AIMED,
                            "the target counts wherever the player has walked to");
                    helper.assertTrue(host(helper).logic().aim().tilt() > 30, "and the lamp turns to it");
                })
                .thenSucceed();
    }

    @GameTest(template = ROOM, batch = BATCH)
    public static void aTargetTheLampCannotPointAtLeavesThePlayerChoosing(GameTestHelper helper) {
        helper.setBlock(LAMP, ceilingLamp("floodlight_normally_on"));
        helper.runAfterDelay(8, () -> {
            ServerPlayer player = playerAtTheLamp(helper);
            BlockPos lamp = helper.absolutePos(LAMP);
            AimPicker.begin(player, lamp);
            helper.assertTrue(AimPicker.pick(player, lamp.above(3)) == AimPicker.Outcome.REFUSED,
                    "a ceiling lamp cannot aim up through its mount");
            helper.assertTrue(host(helper).logic().aim().equals(LampAim.NONE), "a refused target moves nothing");
            helper.assertTrue(AimPicker.isPicking(player), "and the player can try another");
            helper.assertTrue(AimPicker.pick(player, helper.absolutePos(WEST_WALL)) == AimPicker.Outcome.AIMED,
                    "which then works");
            helper.succeed();
        });
    }

    @GameTest(template = ROOM, batch = BATCH)
    public static void choosingEndsWhenThePlayerCancelsOrLeaves(GameTestHelper helper) {
        helper.setBlock(LAMP, ceilingLamp("floodlight_normally_on"));
        helper.runAfterDelay(8, () -> {
            ServerPlayer player = playerAtTheLamp(helper);
            BlockPos lamp = helper.absolutePos(LAMP);
            BlockPos target = helper.absolutePos(WEST_WALL);
            AimPicker.begin(player, lamp);
            AimPicker.cancel(player);
            helper.assertTrue(!AimPicker.isPicking(player), "cancelling ends the choosing");
            helper.assertTrue(AimPicker.pick(player, target) == AimPicker.Outcome.NOT_PICKING, "and a target after it is ignored");
            AimPicker.begin(player, lamp);
            AimPicker.forget(player);
            helper.assertTrue(!AimPicker.isPicking(player), "a player who has left is no longer choosing");
            helper.assertTrue(host(helper).logic().aim().equals(LampAim.NONE), "none of which moves the lamp");
            helper.succeed();
        });
    }

    /** Aim messages come from a player's client and say which lamp; only a lamp they are standing at counts. */
    @GameTest(template = ROOM, batch = BATCH)
    public static void aLampCanOnlyBeTakenInHandFromWithinReach(GameTestHelper helper) {
        helper.setBlock(LAMP, ceilingLamp("floodlight_normally_on"));
        helper.setBlock(LAMP.below(6), ceilingLamp("tube_light_normally_on"));
        helper.runAfterDelay(8, () -> {
            ServerPlayer player = playerAtTheLamp(helper);
            BlockPos lamp = helper.absolutePos(LAMP);
            helper.assertTrue(AimPicker.set(player, lamp, new LampAim(40, 25)), "a player at the lamp can set its aim");
            helper.assertTrue(new LampAim(40, 25).equals(host(helper).logic().aim()), "which it takes: " + host(helper).logic().aim());
            helper.assertTrue(AimPicker.set(player, lamp, new LampAim(500, 200))
                    && new LampAim(140, 90).equals(host(helper).logic().aim()),
                    "angles out of range are brought into it: " + host(helper).logic().aim());

            helper.assertTrue(!AimPicker.begin(player, lamp.below(6)) && !AimPicker.set(player, lamp.below(6), new LampAim(10, 10)),
                    "a tube light cannot be aimed");
            helper.assertTrue(!AimPicker.begin(player, lamp.below(2)) && !AimPicker.isPicking(player),
                    "nor can a position with no lamp at it");

            player.setPos(Vec3.atBottomCenterOf(lamp.offset(40, 0, 0)));
            LampAim before = host(helper).logic().aim();
            helper.assertTrue(!AimPicker.set(player, lamp, new LampAim(0, 0)) && before.equals(host(helper).logic().aim()),
                    "a player far from the lamp cannot set its aim");
            helper.assertTrue(!AimPicker.begin(player, lamp) && !AimPicker.isPicking(player),
                    "nor start choosing a target for it");
            helper.succeed();
        });
    }

    /**
     * A machine can act under a player's identity (a Create deployer acts under its owner's). What
     * it right-clicks is not that player's target.
     */
    @GameTest(template = ROOM, batch = BATCH)
    public static void aClickByAMachineActingForThePlayerIsNotTheirTarget(GameTestHelper helper) {
        helper.setBlock(LAMP, ceilingLamp("floodlight_normally_on"));
        helper.runAfterDelay(8, () -> {
            UUID owner = UUID.randomUUID();
            ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(owner, "aim-test"));
            ServerPlayer machine = FakePlayerFactory.get(helper.getLevel(), new GameProfile(owner, "aim-machine"));
            BlockPos lamp = helper.absolutePos(LAMP);
            BlockPos clicked = helper.absolutePos(WEST_WALL);
            player.setPos(Vec3.atBottomCenterOf(lamp.below(3)));
            LampAim before = host(helper).logic().aim();
            helper.assertTrue(AimPicker.begin(player, lamp) && AimPicker.isPicking(player),
                    "precondition: the player is choosing a target");
            net.neoforged.neoforge.common.CommonHooks.onRightClickBlock(machine, net.minecraft.world.InteractionHand.MAIN_HAND,
                    clicked, new BlockHitResult(Vec3.atCenterOf(clicked), Direction.EAST, clicked, false));
            helper.assertTrue(before.equals(host(helper).logic().aim()),
                    "the machine's click must not aim the lamp: " + host(helper).logic().aim());
            helper.assertTrue(AimPicker.isPicking(player), "and the player must still be choosing");
            AimPicker.forget(player);
            helper.succeed();
        });
    }

    /** Create's value board on the lamp. Passes trivially without Create; CreateTestSupport is only reached with it. */
    @GameTest(template = ROOM, batch = BATCH)
    public static void createValueBoardSetsPanAndTilt(GameTestHelper helper) {
        if (!com.poweredlights.compat.Compat.create()) {
            helper.succeed();
            return;
        }
        helper.setBlock(LAMP, ceilingLamp("floodlight_normally_on"));
        helper.runAfterDelay(8, () -> {
            ServerLevel level = helper.getLevel();
            BlockPos lamp = helper.absolutePos(LAMP);
            ServerPlayer player = testPlayer(helper);
            helper.assertTrue(com.poweredlights.compat.create.CreateTestSupport.boardRows(level, lamp, player) == 4,
                    "Create's own board, kept for its clipboard, has pan left/right and tilt up/down rows");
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

            // A tap on the value box by a fake player must not start target picking: Create routes a
            // deployer's every use to the tap handler, under its owner's identity.
            player.setPos(Vec3.atBottomCenterOf(lamp.below(3)));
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
