package com.poweredlights.light;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

class BeamShapeTest {
    private static final double EPS = 1e-9;
    private static final Vec3[] DIRECTIONS = {
            new Vec3(0, -1, 0), new Vec3(0, 1, 0), new Vec3(1, 0, 0), new Vec3(0, 0, -1),
            new Vec3(1, -1, 0.5).normalize(), new Vec3(-0.2, 0.3, 0.9).normalize(),
    };

    @Test
    void ringsAreCirclesAroundTheAxisThatWidenWithTheBeamAngle() {
        double halfAngle = Math.toRadians(15.0);
        for (Vec3 direction : DIRECTIONS) {
            Vec3 lens = new Vec3(3.5, 70.25, -8.5);
            BeamShape shape = new BeamShape(lens, direction, 0.125, halfAngle, 16.0);
            for (double distance : new double[] {0.0, 4.0, 16.0}) {
                Vec3[] ring = shape.ring(distance, 12);
                assertEquals(12, ring.length);
                double expectedRadius = 0.125 + distance * Math.tan(halfAngle);
                assertEquals(expectedRadius, shape.radiusAt(distance), EPS);
                for (Vec3 point : ring) {
                    Vec3 fromLens = point.subtract(lens);
                    double along = fromLens.dot(direction);
                    double across = fromLens.subtract(direction.scale(along)).length();
                    assertEquals(distance, along, 1e-6, "distance along the axis for " + direction);
                    assertEquals(expectedRadius, across, 1e-6, "distance from the axis for " + direction);
                }
                // Evenly spread: neighbouring points are all the same distance apart.
                double gap = ring[0].distanceTo(ring[1]);
                for (int i = 0; i < ring.length; i++) {
                    assertEquals(gap, ring[i].distanceTo(ring[(i + 1) % ring.length]), 1e-6);
                }
            }
        }
    }

    @Test
    void theBeamStopsAtTheFirstBlockThatStopsLight() {
        // Clear until 5.3 blocks out.
        assertEquals(5.25, BeamShape.clearLength(16.0, 0.25, distance -> distance >= 5.3), EPS);
        // Nothing in the way: the full length.
        assertEquals(16.0, BeamShape.clearLength(16.0, 0.25, distance -> false), EPS);
        // Blocked at the lens: no beam at all.
        assertEquals(0.0, BeamShape.clearLength(16.0, 0.25, distance -> true), EPS);
        // Never longer than asked for, even if the step does not divide it.
        assertTrue(BeamShape.clearLength(1.1, 0.25, distance -> false) <= 1.1 + EPS);
    }

    @Test
    void theLensSitsInFrontOfTheHeadsPivot() {
        // A ceiling lamp looking straight down: the pivot is 2 px below the block's middle.
        Vec3 lens = BeamShape.lens(new Vec3(10.5, 64.5, 10.5), new Vec3(0, -1, 0), new Vec3(0, -1, 0), 6.0 / 16.0);
        assertEquals(10.5, lens.x, EPS);
        assertEquals(64.5 - 2.0 / 16.0 - 6.0 / 16.0, lens.y, EPS);
        // The same lamp aimed sideways: the pivot stays put and the lens swings out to the side.
        Vec3 aimed = BeamShape.lens(new Vec3(10.5, 64.5, 10.5), new Vec3(0, -1, 0), new Vec3(1, 0, 0), 6.0 / 16.0);
        assertEquals(10.5 + 6.0 / 16.0, aimed.x, EPS);
        assertEquals(64.5 - 2.0 / 16.0, aimed.y, EPS);
    }
}
