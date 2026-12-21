package com.poweredlights.light;

/**
 * How brightly a beam lights a position, from where the position is in the beam and which of the
 * six blocks around it are surfaces.
 *
 * <p>Two things take light off the full level. With {@code byAngle}, a surface the ray from the
 * lamp meets on the slant is dimmer than one it meets head on, and one it meets at more than the
 * grazing angle, only runs along, or reaches from behind gets nothing. And a beam is brightest
 * along its centre line and falls away towards its edge. Without {@code byAngle} every position
 * beside a surface is lit, whichever way the surface faces.
 *
 * @param brightest the level of a surface lit head on in the centre of the beam, 1 to 15
 * @param dimmest positions that would be lit below this level are left dark
 * @param slantDimming how much a slant takes off, 0 to 1: at 1 the level follows the cosine of the
 *     angle between the ray and the straight-on direction, at 0 a slant takes nothing off
 * @param grazingCosine surfaces met at an angle whose cosine is below this are left dark
 * @param edge how bright the edge of the beam is, as a fraction of its centre; 1 for an even beam
 */
public record SurfaceLight(int brightest, int dimmest, boolean byAngle, double slantDimming, double grazingCosine,
        double edge) {
    public static final int DOWN = 1;
    public static final int UP = 2;
    public static final int NORTH = 4;
    public static final int SOUTH = 8;
    public static final int WEST = 16;
    public static final int EAST = 32;

    /** Every surface in the beam at full brightness. */
    public static final SurfaceLight EVERYWHERE = new SurfaceLight(15, 1, false);

    /** An even beam whose light, with {@code byAngle}, follows the cosine of the slant all the way down. */
    public SurfaceLight(int brightest, int dimmest, boolean byAngle) {
        this(brightest, dimmest, byAngle, 1.0, 0.0, 1.0);
    }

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
        return new SurfaceLight(top, cutoff, this.byAngle, this.slantDimming, this.grazingCosine, this.edge);
    }

    /** Whether the beam is as bright at its edge as in its centre. */
    public boolean even() {
        return this.edge >= 1.0;
    }

    /** The level for a position on the centre line of the beam. */
    public int level(int dx, int dy, int dz, int surfaces) {
        return level(dx, dy, dz, surfaces, 0.0);
    }

    /**
     * @param dx the position, as an offset from the lamp
     * @param surfaces which neighbours of the position are surfaces, as a sum of the side constants
     * @param offAxis how far the position is from the centre line of the beam: 0 on it, 1 at the edge
     * @return the light level to place there, or 0 for none
     */
    public int level(int dx, int dy, int dz, int surfaces, double offAxis) {
        if (surfaces == 0) {
            return 0;
        }
        double light = this.brightest * acrossBeam(offAxis);
        if (this.byAngle) {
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
            double cosine = towards / Math.sqrt((double) dx * dx + (double) dy * dy + (double) dz * dz);
            if (cosine < this.grazingCosine) {
                return 0;
            }
            light *= Math.pow(cosine, this.slantDimming);
        }
        int level = (int) Math.round(light);
        return level >= this.dimmest ? level : 0;
    }

    /** The share of the centre's brightness left at a distance from the centre line: full on it, {@code edge} at the edge. */
    private double acrossBeam(double offAxis) {
        if (even()) {
            return 1.0;
        }
        double across = Math.clamp(offAxis, 0.0, 1.0);
        return this.edge + (1.0 - this.edge) * (1.0 - across * across);
    }
}
