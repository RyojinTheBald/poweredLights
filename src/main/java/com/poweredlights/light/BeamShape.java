package com.poweredlights.light;

import java.util.function.DoublePredicate;
import net.minecraft.world.phys.Vec3;

/**
 * The outline of the beam a lamp is drawn with: a cone that starts as wide as the lens and opens
 * at the lamp's real beam angle. Pure geometry; the client turns it into triangles.
 *
 * @param lens the middle of the lens, in world coordinates
 * @param direction the way the beam points, unit length
 * @param lensRadius the beam's radius where it leaves the lamp, in blocks
 * @param halfAngle half the beam's opening angle, in radians
 * @param length how far the drawn beam reaches, in blocks
 */
public record BeamShape(Vec3 lens, Vec3 direction, double lensRadius, double halfAngle, double length) {
    /** How far the head's pivot sits from the middle of the block, towards the way the lamp faces, in blocks. */
    private static final double PIVOT_OFFSET = 2.0 / 16.0;

    /**
     * Where a floodlight's or spotlight's lens is.
     *
     * @param blockCentre the middle of the lamp's block
     * @param facing the way the lamp is mounted to face, unit length
     * @param beam the way the head points, unit length
     * @param pivotToLens how far the lens is from the pivot along the head, in blocks
     */
    public static Vec3 lens(Vec3 blockCentre, Vec3 facing, Vec3 beam, double pivotToLens) {
        return blockCentre.add(facing.scale(PIVOT_OFFSET)).add(beam.scale(pivotToLens));
    }

    public double radiusAt(double distance) {
        return this.lensRadius + distance * Math.tan(this.halfAngle);
    }

    /** {@code segments} points evenly round the beam at a distance from the lens. */
    public Vec3[] ring(double distance, int segments) {
        // Any vector not along the beam gives a first side-to-side direction.
        Vec3 helper = Math.abs(this.direction.y) < 0.9 ? new Vec3(0, 1, 0) : new Vec3(1, 0, 0);
        Vec3 side = this.direction.cross(helper).normalize();
        Vec3 up = side.cross(this.direction).normalize();
        Vec3 centre = this.lens.add(this.direction.scale(distance));
        double radius = radiusAt(distance);
        Vec3[] points = new Vec3[segments];
        for (int i = 0; i < segments; i++) {
            double angle = 2.0 * Math.PI * i / segments;
            points[i] = centre.add(side.scale(Math.cos(angle) * radius)).add(up.scale(Math.sin(angle) * radius));
        }
        return points;
    }

    /**
     * How far along its centre line a beam gets before something stops it.
     *
     * @param maxLength the longest the beam may be
     * @param step how finely to look
     * @param blockedAt whether the beam is stopped at a distance from the lens
     * @return the last clear distance, at most {@code maxLength}
     */
    public static double clearLength(double maxLength, double step, DoublePredicate blockedAt) {
        double clear = 0.0;
        for (double distance = 0.0; distance <= maxLength + 1e-9; distance += step) {
            if (blockedAt.test(distance)) {
                return clear;
            }
            clear = distance;
        }
        return maxLength;
    }
}
