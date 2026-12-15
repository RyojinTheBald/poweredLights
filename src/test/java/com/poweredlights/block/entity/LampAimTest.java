package com.poweredlights.block.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

class LampAimTest {
    private static final double EPS = 1e-9;
    private static final Direction[] HORIZONTAL = {Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST};

    private static Vec3 normal(Direction direction) {
        return new Vec3(direction.getStepX(), direction.getStepY(), direction.getStepZ());
    }

    private static void assertClose(Vec3 expected, Vec3 actual, double tolerance, String what) {
        assertTrue(expected.distanceTo(actual) <= tolerance, what + ": expected " + expected + " but was " + actual);
    }

    @Test
    void noAimPointsStraightOutOfTheMount() {
        for (Direction facing : Direction.values()) {
            assertClose(normal(facing), LampAim.NONE.direction(facing), EPS, facing.toString());
            // With no tilt, pan turns the yoke but not the beam.
            assertClose(normal(facing), new LampAim(77, 0).direction(facing), EPS, facing.toString());
        }
    }

    @Test
    void onAWallTiltRaisesTheBeam() {
        for (Direction facing : HORIZONTAL) {
            Vec3 direction = new LampAim(0, 30).direction(facing);
            assertEquals(Math.sin(Math.toRadians(30)), direction.y, EPS, facing.toString());
            assertEquals(Math.cos(Math.toRadians(30)), direction.dot(normal(facing)), EPS, facing.toString());
            assertClose(new Vec3(0, 1, 0), new LampAim(0, 90).direction(facing), EPS, facing.toString());
            assertClose(new Vec3(0, -1, 0), new LampAim(0, -90).direction(facing), EPS, facing.toString());
        }
    }

    @Test
    void onAFloorOrCeilingTiltLeansNorthAndPanTurnsAboutTheMount() {
        for (Direction facing : new Direction[] {Direction.UP, Direction.DOWN}) {
            assertClose(normal(Direction.NORTH), new LampAim(0, 90).direction(facing), EPS, facing.toString());
            assertClose(normal(Direction.SOUTH), new LampAim(180, 90).direction(facing), EPS, facing.toString());
            // A quarter turn of pan is a quarter turn about the way the lamp faces.
            Vec3 quarter = new LampAim(90, 90).direction(facing);
            assertClose(normal(facing).cross(normal(Direction.NORTH)), quarter, EPS, facing.toString());
        }
    }

    @Test
    void aimingAtADirectionAndBackAgreesWithinADegree() {
        for (Direction facing : Direction.values()) {
            for (int tilt = 5; tilt <= 90; tilt += 17) {
                for (int pan = -170; pan <= 180; pan += 35) {
                    LampAim aim = new LampAim(pan, tilt);
                    Vec3 direction = aim.direction(facing);
                    Optional<LampAim> back = LampAim.towards(facing, direction.scale(7.5));
                    assertTrue(back.isPresent(), facing + " " + aim);
                    double degreesOff = Math.toDegrees(Math.acos(Math.min(1.0, back.get().direction(facing).dot(direction))));
                    assertTrue(degreesOff <= 1.0, facing + " " + aim + " came back as " + back.get());
                }
            }
        }
    }

    @Test
    void targetsBehindTheMountAreRefused() {
        for (Direction facing : Direction.values()) {
            assertTrue(LampAim.towards(facing, normal(facing).scale(-3)).isEmpty(), facing.toString());
            assertTrue(LampAim.towards(facing, Vec3.ZERO).isEmpty(), facing.toString());
            assertTrue(LampAim.towards(facing, normal(facing)).isPresent(), facing.toString());
        }
    }

    @Test
    void aNewlyPlacedLampLeansTheWayItsPlacerLooked() {
        for (Direction facing : new Direction[] {Direction.UP, Direction.DOWN}) {
            for (Direction looking : HORIZONTAL) {
                LampAim placed = LampAim.leaningTowards(facing, looking);
                assertEquals(0, placed.tilt(), facing + " " + looking);
                assertClose(normal(looking), placed.withTilt(90).direction(facing), EPS, facing + " " + looking);
            }
        }
        // On a wall there is one way up.
        assertEquals(LampAim.NONE, LampAim.leaningTowards(Direction.EAST, Direction.NORTH));
    }

    @Test
    void turningTowardsASideSwingsTheBeamThatWay() {
        LampAim start = LampAim.NONE;
        LampAim up = start.turnedTowards(Direction.NORTH, normal(Direction.UP), 15);
        assertEquals(Math.sin(Math.toRadians(15)), up.direction(Direction.NORTH).y, 0.02);
        LampAim east = start.turnedTowards(Direction.NORTH, normal(Direction.EAST), 15);
        assertEquals(Math.sin(Math.toRadians(15)), east.direction(Direction.NORTH).x, 0.02);
        // Turning towards where it already points, or directly away, changes nothing.
        assertEquals(start, start.turnedTowards(Direction.NORTH, normal(Direction.NORTH), 15));
        assertEquals(start, start.turnedTowards(Direction.NORTH, normal(Direction.SOUTH), 15));
        // Near the plane of the mount a swing stops at the plane instead of being refused.
        LampAim nearlyFlat = new LampAim(0, 80);
        assertEquals(90, nearlyFlat.turnedTowards(Direction.NORTH, normal(Direction.UP), 15).tilt());
        LampAim offToOneSide = new LampAim(15, 80).turnedTowards(Direction.NORTH, normal(Direction.UP), 15)
                .turnedTowards(Direction.NORTH, normal(Direction.UP), 15);
        assertTrue(Math.abs(offToOneSide.direction(Direction.NORTH).dot(normal(Direction.NORTH))) < 0.02,
                "two steps up from tilt 80 end flat against the wall: " + offToOneSide);
        // It never turns past the plane of the mount.
        LampAim flat = new LampAim(0, 90);
        assertEquals(flat.direction(Direction.NORTH), flat.turnedTowards(Direction.NORTH, normal(Direction.SOUTH), 15)
                .direction(Direction.NORTH));
    }

    @Test
    void anglesAreClampedAndWrapped() {
        assertEquals(90, new LampAim(0, 120).tilt());
        assertEquals(-90, new LampAim(0, -120).tilt());
        assertEquals(-170, new LampAim(190, 0).pan());
        assertEquals(180, new LampAim(180, 0).pan());
        assertEquals(180, new LampAim(-180, 0).pan());
    }

    @Test
    void savesAndLoads() {
        CompoundTag tag = new CompoundTag();
        new LampAim(-42, 17).save(tag);
        assertEquals(Optional.of(new LampAim(-42, 17)), LampAim.load(tag));
        assertEquals(Optional.empty(), LampAim.load(new CompoundTag()));
    }
}
