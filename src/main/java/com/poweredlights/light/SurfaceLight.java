package com.poweredlights.light;

/**
 * How brightly a beam lights a position, from where the position is and which of the six blocks
 * around it are surfaces.
 *
 * <p>With {@code byAngle} the level follows how squarely the ray from the lamp meets the surface:
 * full on a wall it hits head on, less the more it slants, nothing on a surface it only runs along
 * or on the far side of a block. Without it, every position beside a surface gets the full level.
 *
 * @param brightest the level of a surface lit head on, 1 to 15
 * @param dimmest positions that would be lit below this level are left dark
 */
public record SurfaceLight(int brightest, int dimmest, boolean byAngle) {
    public static final int DOWN = 1;
    public static final int UP = 2;
    public static final int NORTH = 4;
    public static final int SOUTH = 8;
    public static final int WEST = 16;
    public static final int EAST = 32;

    /** Every surface in the beam at full brightness. */
    public static final SurfaceLight EVERYWHERE = new SurfaceLight(15, 1, false);

    /**
     * The same light from a lamp running below full power: every surface that was lit still is, less
     * brightly.
     *
     * @param power how bright the lamp is, 1 to 15
     */
    public SurfaceLight dimmed(int power) {
        if (power >= 15) {
            return this;
        }
        int top = Math.max(1, Math.round(this.brightest * power / 15.0F));
        int cutoff = Math.clamp(Math.round(this.dimmest * power / 15.0F), 1, top);
        return new SurfaceLight(top, cutoff, this.byAngle);
    }

    /**
     * @param dx the position, as an offset from the lamp
     * @param surfaces which neighbours of the position are surfaces, as a sum of the side constants
     * @return the light level to place there, or 0 for none
     */
    public int level(int dx, int dy, int dz, int surfaces) {
        if (surfaces == 0) {
            return 0;
        }
        if (!this.byAngle) {
            return this.brightest;
        }
        // How far the ray leans towards each surface beside the position; the largest wins.
        int towards = 0;
        if ((surfaces & DOWN) != 0) {
            towards = Math.max(towards, -dy);
        }
        if ((surfaces & UP) != 0) {
            towards = Math.max(towards, dy);
        }
        if ((surfaces & NORTH) != 0) {
            towards = Math.max(towards, -dz);
        }
        if ((surfaces & SOUTH) != 0) {
            towards = Math.max(towards, dz);
        }
        if ((surfaces & WEST) != 0) {
            towards = Math.max(towards, -dx);
        }
        if ((surfaces & EAST) != 0) {
            towards = Math.max(towards, dx);
        }
        if (towards <= 0) {
            return 0;
        }
        double distance = Math.sqrt((double) dx * dx + (double) dy * dy + (double) dz * dz);
        int level = (int) Math.round(this.brightest * towards / distance);
        return level >= this.dimmest ? level : 0;
    }
}
