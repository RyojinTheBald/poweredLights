package com.poweredlights.block;

import net.minecraft.core.Direction;

/**
 * The four kinds of lamp and everything that tells them apart: how far and how wide they shine,
 * whether their head can be aimed, how they are mounted, their outline and where their terminals
 * are. Models are drawn to the same numbers by {@code tools/make_assets.py}.
 */
public enum LampFamily {
    FLOODLIGHT("floodlight", 48, 45.0, true, 7.0, 13.5, new double[][] {
            {-8, 14, -8, 8, 16, 8}, {-6, 0, -6, 6, 14, 6}}),
    SPOTLIGHT("spotlight", 48, 15.0, true, 7.0, 13.5, new double[][] {
            {-8, 14, -8, 8, 16, 8}, {-6, 0, -6, 6, 14, 6}}),
    /** Two blocks long, hung from a ceiling; lights straight down. */
    TUBE_LIGHT("tube_light", 48, 75.0, false, 4.5, 14.5, new double[][] {
            {-4, 14, -8, 4, 16, 8}, {-3.5, 11.5, -8, 3.5, 14, 8}}),
    LED_PANEL("led_panel", 20, 75.0, false, 7.5, 14.5, new double[][] {
            {-8, 14.5, -8, 8, 16, 8}});

    private final String id;
    private final int range;
    private final double halfAngle;
    private final boolean aimable;
    private final double studOffsetPx;
    private final double studHeightPx;
    private final double[][] outline;

    LampFamily(String id, int range, double halfAngleDegrees, boolean aimable, double studOffsetPx,
            double studHeightPx, double[][] outline) {
        this.id = id;
        this.range = range;
        this.halfAngle = Math.toRadians(halfAngleDegrees);
        this.aimable = aimable;
        this.studOffsetPx = studOffsetPx;
        this.studHeightPx = studHeightPx;
        this.outline = outline;
    }

    /** The registry path of the lamp, and the name of its model. */
    public String id() {
        return this.id;
    }

    /** How far its light reaches, in blocks. */
    public int range() {
        return this.range;
    }

    /** Half the opening angle of its beam, in radians. */
    public double halfAngle() {
        return this.halfAngle;
    }

    /** Whether its head pans and tilts. */
    public boolean aimable() {
        return this.aimable;
    }

    /** How far each terminal stud is from the mount axis, in pixels. */
    public double studOffsetPx() {
        return this.studOffsetPx;
    }

    /** How high the studs' centres are in the model, in pixels (16 is the mounting surface). */
    public double studHeightPx() {
        return this.studHeightPx;
    }

    /** The boxes of the lamp's outline in model pixels: x0, y0, z0, x1, y1, z1, with x and z measured from the mount axis. */
    public double[][] outline() {
        return this.outline;
    }

    /** Whether this lamp can only hang from a ceiling. */
    public boolean ceilingOnly() {
        return this == TUBE_LIGHT;
    }

    /**
     * How a lamp of this kind sits in the world for a value of its {@code facing} property. A tube
     * light's facing is the way its placer looked; the tube runs back from there towards them.
     */
    public MountFrame frame(Direction facing) {
        if (ceilingOnly()) {
            Direction horizontal = facing.getAxis().isHorizontal() ? facing : Direction.NORTH;
            return MountFrame.hangingAlong(horizontal.getOpposite());
        }
        return MountFrame.facing(facing);
    }

    /** Whether the base, with its terminals, can sit a quarter turn round: on floors and ceilings only. */
    public boolean baseTurns(Direction facing) {
        return this.aimable && facing.getAxis().isVertical();
    }
}
