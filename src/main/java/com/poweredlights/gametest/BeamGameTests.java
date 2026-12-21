package com.poweredlights.gametest;

import com.poweredlights.PoweredLights;
import com.poweredlights.light.BeamScan;
import com.poweredlights.light.ScanBudget;
import com.poweredlights.light.SurfaceLight;
import com.poweredlights.registry.ModBlocks;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.InteractionHand;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.Direction;
import java.util.UUID;
import com.mojang.authlib.GameProfile;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * {@link BeamScan} against the slow, obvious way of doing it ({@link BruteForceBeam}): the same lit
 * positions, for far less work.
 */
@GameTestHolder(PoweredLights.MOD_ID)
@PrefixGameTestTemplate(false)
public final class BeamGameTests {
    private static final String ROOM = "room";
    private static final String BATCH = "poweredlights_beam";
    private static final BlockPos SOURCE = new BlockPos(4, 6, 4);
    private static final Vec3[] DIRECTIONS = {
            new Vec3(0, -1, 0), new Vec3(0, 1, 0), new Vec3(1, 0, 0), new Vec3(-1, 0, 0), new Vec3(0, 0, 1),
            new Vec3(0, 0, -1), new Vec3(1, -1, 0).normalize(), new Vec3(-1, -1, 1).normalize(),
            new Vec3(0.3, -0.9, 0.2).normalize(), new Vec3(-0.7, 0.1, 0.7).normalize(),
            new Vec3(0.2, 0.5, -0.8).normalize(), new Vec3(-0.05, -0.99, 0.02).normalize(),
    };
    private static final double[] HALF_ANGLES = {Math.toRadians(15.0), Math.toRadians(45.0), Math.toRadians(75.0)};
    private static final SurfaceLight[] RULES = {SurfaceLight.EVERYWHERE, new SurfaceLight(15, 4, true),
            new SurfaceLight(11, 1, true),
            // Softer on a slant, dark past 80 degrees, dimmer towards the edge of the beam.
            new SurfaceLight(15, 4, true, 0.5, Math.cos(Math.toRadians(80.0)), 0.35),
            new SurfaceLight(14, 2, false, 1.0, 0.0, 0.2)};

    private BeamGameTests() {
    }

    /** Things for a beam to hit, slip past, and be confused by. */
    private static void furnish(GameTestHelper helper) {
        helper.setBlock(new BlockPos(3, 2, 3), Blocks.STONE);
        helper.setBlock(new BlockPos(3, 3, 3), Blocks.STONE);
        helper.setBlock(new BlockPos(5, 4, 5), Blocks.GLASS);
        helper.setBlock(new BlockPos(6, 2, 2), Blocks.WATER);
        helper.setBlock(new BlockPos(2, 5, 6), Blocks.OAK_FENCE);
        helper.setBlock(new BlockPos(6, 2, 6), ModBlocks.LIGHT.get());
        helper.setBlock(new BlockPos(4, 8, 6), Blocks.STONE_SLAB);
        helper.setBlock(new BlockPos(6, 6, 4), Blocks.IRON_BARS);
    }

    @GameTest(template = ROOM, batch = BATCH)
    public static void scanLightsExactlyWhatBruteForceDoes(GameTestHelper helper) {
        furnish(helper);
        ServerLevel level = helper.getLevel();
        BlockPos origin = helper.absolutePos(SOURCE);
        int compared = 0;
        for (int range : new int[] {48, 20}) {
            for (double halfAngle : HALF_ANGLES) {
                for (Vec3 direction : DIRECTIONS) {
                    for (SurfaceLight rule : RULES) {
                        Map<BlockPos, Integer> expected = BruteForceBeam.lit(level, origin, direction, range, halfAngle, rule);
                        BeamScan scan = BeamScan.cone(level, origin, direction, range, halfAngle, rule);
                        scan.runToCompletion();
                        Map<BlockPos, Integer> actual = new HashMap<>(scan.result());
                        helper.assertTrue(expected.equals(actual), "range " + range + ", half-angle "
                                + Math.round(Math.toDegrees(halfAngle)) + ", direction " + direction + ", " + rule
                                + ": missing " + difference(expected, actual) + ", extra " + difference(actual, expected));
                        compared += expected.size();
                    }
                }
            }
        }
        helper.assertTrue(compared > 500, "the comparison must cover a meaningful number of lit positions, got " + compared);
        helper.succeed();
    }

    /**
     * A beam goes through what light goes through. A wall of each block is put across a narrow beam
     * and the far side of the room is checked.
     */
    @GameTest(template = ROOM, batch = BATCH)
    public static void seeThroughBlocksPassTheBeamAndOpaqueOnesStopIt(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos source = helper.absolutePos(new BlockPos(1, 5, 4));
        BlockPos beyond = helper.absolutePos(new BlockPos(7, 5, 4));
        Vec3 towardsBeyond = Vec3.atLowerCornerOf(beyond.subtract(source)).normalize();
        Block[] passes = {Blocks.GLASS, Blocks.WHITE_STAINED_GLASS, Blocks.GLASS_PANE, Blocks.IRON_BARS,
                Blocks.OAK_TRAPDOOR, Blocks.OAK_FENCE};
        Block[] stops = {Blocks.STONE, Blocks.STONE_SLAB, Blocks.OAK_STAIRS, Blocks.OAK_LEAVES, Blocks.TINTED_GLASS};
        for (boolean expectLight : new boolean[] {true, false}) {
            for (Block wall : expectLight ? passes : stops) {
                for (int y = 2; y <= 8; y++) {
                    for (int z = 1; z <= 7; z++) {
                        helper.setBlock(new BlockPos(4, y, z), wall);
                    }
                }
                boolean lit = BeamScan.cone(level, source, towardsBeyond, 9, Math.toRadians(10.0), SurfaceLight.EVERYWHERE)
                        .runToCompletion().contains(beyond);
                helper.assertTrue(lit == expectLight, "a wall of " + wall.getName().getString() + " must "
                        + (expectLight ? "let the beam through" : "stop the beam"));
            }
        }
        helper.succeed();
    }

    /** Water alone lets a beam through, and a block under water is still the block it is. */
    @GameTest(template = ROOM, batch = BATCH)
    public static void waterDoesNotChangeWhatABlockDoesToTheBeam(GameTestHelper helper) {
        helper.setBlock(IN_THE_BEAM, Blocks.WATER);
        helper.assertTrue(beamGetsPast(helper), "water lets the beam through");
        helper.setBlock(IN_THE_BEAM, Blocks.IRON_BARS.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, true));
        helper.assertTrue(beamGetsPast(helper), "waterlogged bars let the beam through like dry ones");
        helper.setBlock(IN_THE_BEAM, Blocks.STONE_SLAB.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, true));
        helper.assertTrue(!beamGetsPast(helper), "a waterlogged slab stops the beam like a dry one");
        helper.succeed();
    }

    private static final BlockPos BEAM_SOURCE = new BlockPos(1, 5, 4);
    private static final BlockPos IN_THE_BEAM = new BlockPos(4, 5, 4);
    private static final BlockPos BEYOND = new BlockPos(7, 5, 4);

    /** Whether a narrow beam from one side of the room reaches the far side past whatever is at {@link #IN_THE_BEAM}. */
    private static boolean beamGetsPast(GameTestHelper helper) {
        BlockPos source = helper.absolutePos(BEAM_SOURCE);
        BlockPos beyond = helper.absolutePos(BEYOND);
        Vec3 towardsBeyond = Vec3.atLowerCornerOf(beyond.subtract(source)).normalize();
        return BeamScan.cone(helper.getLevel(), source, towardsBeyond, 9, Math.toRadians(3.0), SurfaceLight.EVERYWHERE)
                .runToCompletion().contains(beyond);
    }

    private static Block blockNamed(String namespace, String path) {
        return BuiltInRegistries.BLOCK.getOptional(ResourceLocation.fromNamespaceAndPath(namespace, path)).orElse(null);
    }

    /** A Create copycat is judged by the block applied to it. Does nothing without Create. */
    @GameTest(template = ROOM, batch = BATCH)
    public static void aCopycatStopsOrPassesTheBeamLikeTheBlockAppliedToIt(GameTestHelper helper) {
        Block panel = blockNamed("create", "copycat_panel");
        if (panel == null) {
            helper.succeed();
            return;
        }
        BlockPos pos = helper.absolutePos(IN_THE_BEAM);
        // The panel lies across the beam, against the face the beam arrives at.
        helper.setBlock(IN_THE_BEAM, panel.defaultBlockState().setValue(BlockStateProperties.FACING, Direction.EAST));
        helper.assertTrue(!beamGetsPast(helper), "a copycat with nothing applied stops the beam");
        com.poweredlights.compat.create.CreateTestSupport.setCopycatMaterial(helper.getLevel(), pos,
                Blocks.GLASS.defaultBlockState());
        helper.assertTrue(beamGetsPast(helper), "a copycat panel showing glass lets the beam through");
        com.poweredlights.compat.create.CreateTestSupport.setCopycatMaterial(helper.getLevel(), pos,
                Blocks.STONE.defaultBlockState());
        helper.assertTrue(!beamGetsPast(helper), "a copycat panel showing stone stops the beam");
        helper.succeed();
    }

    /** A FramedBlocks block is judged by its camo. Does nothing without FramedBlocks. */
    @GameTest(template = ROOM, batch = BATCH)
    public static void aFramedBlockStopsOrPassesTheBeamLikeItsCamo(GameTestHelper helper) {
        for (String kind : new String[] {"framed_cube", "framed_slab", "framed_panel"}) {
            Block framed = blockNamed("framedblocks", kind);
            if (framed == null) {
                helper.succeed();
                return;
            }
            for (Block camo : new Block[] {Blocks.GLASS, Blocks.STONE}) {
                helper.setBlock(IN_THE_BEAM, framed);
                if (camo == Blocks.GLASS) {
                    helper.assertTrue(!beamGetsPast(helper), "a bare " + kind + " stops the beam");
                }
                // Applied the way a player does it: right-click the framed block with the block.
                ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "camo-test"));
                ItemStack stack = new ItemStack(camo, 2);
                player.setItemInHand(InteractionHand.MAIN_HAND, stack);
                BlockPos pos = helper.absolutePos(IN_THE_BEAM);
                helper.getBlockState(IN_THE_BEAM).useItemOn(stack, helper.getLevel(), player, InteractionHand.MAIN_HAND,
                        new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false));
                boolean expected = camo == Blocks.GLASS;
                helper.assertTrue(beamGetsPast(helper) == expected, "a " + kind + " with " + camo.getName().getString()
                        + " applied must " + (expected ? "let the beam through" : "stop the beam") + "; it is now "
                        + helper.getBlockState(IN_THE_BEAM));
            }
        }
        helper.succeed();
    }

    @GameTest(template = ROOM, batch = BATCH)
    public static void scanCanBeSpreadOverManySmallSteps(GameTestHelper helper) {
        furnish(helper);
        ServerLevel level = helper.getLevel();
        BlockPos origin = helper.absolutePos(SOURCE);
        Vec3 direction = new Vec3(0.3, -0.9, 0.2).normalize();
        double halfAngle = Math.toRadians(45.0);
        SurfaceLight rule = new SurfaceLight(15, 4, true);
        Map<BlockPos, Integer> expected = BruteForceBeam.lit(level, origin, direction, 48, halfAngle, rule);

        BeamScan scan = BeamScan.cone(level, origin, direction, 48, halfAngle, rule);
        int steps = 0;
        while (!scan.advance(ScanBudget.of(500, 0))) {
            steps++;
            helper.assertTrue(steps < 100_000, "the scan never finished");
        }
        helper.assertTrue(steps > 10, "a 500-read budget should need many steps, needed " + steps);
        helper.assertTrue(expected.equals(new HashMap<>(scan.result())), "a scan done in steps must give the same answer");
        helper.succeed();
    }

    /** Over open ground, where brute force does the most work for the least result. */
    @GameTest(template = ROOM, batch = BATCH)
    public static void scanReadsEachPositionAboutOnceAndIsFaster(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos origin = helper.absolutePos(new BlockPos(4, 14, 4));
        Vec3 direction = new Vec3(0.6, -0.5, 0.6).normalize();
        for (double halfAngle : HALF_ANGLES) {
            long startReference = System.nanoTime();
            Map<BlockPos, Integer> expected = BruteForceBeam.lit(level, origin, direction, 48, halfAngle, SurfaceLight.EVERYWHERE);
            long referenceNanos = System.nanoTime() - startReference;

            BeamScan scan = BeamScan.cone(level, origin, direction, 48, halfAngle, SurfaceLight.EVERYWHERE);
            long startScan = System.nanoTime();
            scan.runToCompletion();
            long scanNanos = System.nanoTime() - startScan;
            Map<BlockPos, Integer> actual = new HashMap<>(scan.result());

            helper.assertTrue(expected.equals(actual), "open-ground beam differs at half-angle " + Math.toDegrees(halfAngle));
            helper.assertTrue(scan.worldReads() <= 2 * scan.positionsExamined() + 1000,
                    "expected about one world read per position in the beam, got " + scan.worldReads()
                            + " reads for " + scan.positionsExamined() + " positions");
            PoweredLights.LOGGER.info(
                    "BEAM-BENCH half-angle {} deg, range 48: brute force {} ms, scan {} ms, {} positions in beam, {} world reads, {} lit",
                    Math.round(Math.toDegrees(halfAngle)), String.format("%.1f", referenceNanos / 1.0e6),
                    String.format("%.1f", scanNanos / 1.0e6), scan.positionsExamined(), scan.worldReads(), actual.size());
        }
        helper.succeed();
    }

    /** What is in {@code a} and not, or not at the same level, in {@code b}. */
    private static Map<BlockPos, Integer> difference(Map<BlockPos, Integer> a, Map<BlockPos, Integer> b) {
        Map<BlockPos, Integer> result = new HashMap<>(a);
        result.entrySet().removeAll(b.entrySet());
        return result;
    }
}
