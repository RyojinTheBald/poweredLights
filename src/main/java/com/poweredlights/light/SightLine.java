package com.poweredlights.light;

/**
 * The blocks a straight line passes through on its way from the middle of one block to the middle
 * of another, in order, leaving out the two ends.
 *
 * <p>Exact: the line is followed boundary by boundary with whole-number arithmetic, so a line
 * through the edge or corner where blocks meet steps diagonally and the walk is the same in both
 * directions. {@link #isClear} adds the rule for what happens at such an edge. One instance can be
 * reused for any number of lines.
 */
public final class SightLine {
    private int x;
    private int y;
    private int z;
    private int targetX;
    private int targetY;
    private int targetZ;
    private int stepX;
    private int stepY;
    private int stepZ;
    // The line covers |d| blocks along an axis. Measured in half blocks from the start, it meets that
    // axis's block boundaries at 1, 3, 5, ... half blocks, which is at the fraction next/(2|d|) of
    // the way along. The common factor of 2 is left out.
    private long spanX;
    private long spanY;
    private long spanZ;
    private long nextX;
    private long nextY;
    private long nextZ;
    // Which axes the last step moved along; more than one when the line went through an edge or corner.
    private boolean movedX;
    private boolean movedY;
    private boolean movedZ;

    /** Whether a block stops light. */
    @FunctionalInterface
    public interface Stops {
        boolean at(int x, int y, int z);
    }

    /**
     * Whether light gets from the middle of one block to the middle of another: nothing that stops
     * it lies between them, and where the line passes exactly through an edge or corner shared by
     * blocks, it is not boxed in there. Light does not squeeze between two blocks that touch at an
     * edge. The two end blocks themselves are not asked about.
     */
    public boolean isClear(int startX, int startY, int startZ, int endX, int endY, int endZ, Stops stops) {
        from(startX, startY, startZ, endX, endY, endZ);
        while (true) {
            int fromX = this.x;
            int fromY = this.y;
            int fromZ = this.z;
            boolean more = advance();
            if (boxedIn(fromX, fromY, fromZ, stops)) {
                return false;
            }
            if (!more) {
                return true;
            }
            if (stops.at(this.x, this.y, this.z)) {
                return false;
            }
        }
    }

    /**
     * After a step along two or three axes at once: whether the edge or corner the line went through
     * is closed. Of the blocks beside the one just left that share that edge or corner, and likewise
     * of those beside the one just entered, two stopping light are enough to close it.
     */
    private boolean boxedIn(int fromX, int fromY, int fromZ, Stops stops) {
        int moved = (this.movedX ? 1 : 0) + (this.movedY ? 1 : 0) + (this.movedZ ? 1 : 0);
        if (moved < 2) {
            return false;
        }
        int leaving = 0;
        int entering = 0;
        if (this.movedX) {
            leaving += stops.at(this.x, fromY, fromZ) ? 1 : 0;
            entering += stops.at(fromX, this.y, this.z) ? 1 : 0;
        }
        if (this.movedY) {
            leaving += stops.at(fromX, this.y, fromZ) ? 1 : 0;
            entering += stops.at(this.x, fromY, this.z) ? 1 : 0;
        }
        if (this.movedZ) {
            leaving += stops.at(fromX, fromY, this.z) ? 1 : 0;
            entering += stops.at(this.x, this.y, fromZ) ? 1 : 0;
        }
        return leaving >= 2 || entering >= 2;
    }

    /** Starts a new line. Call {@link #advance()} to reach the first block between the two. */
    public void from(int startX, int startY, int startZ, int endX, int endY, int endZ) {
        this.x = startX;
        this.y = startY;
        this.z = startZ;
        this.targetX = endX;
        this.targetY = endY;
        this.targetZ = endZ;
        this.stepX = Integer.signum(endX - startX);
        this.stepY = Integer.signum(endY - startY);
        this.stepZ = Integer.signum(endZ - startZ);
        this.spanX = Math.abs((long) endX - startX);
        this.spanY = Math.abs((long) endY - startY);
        this.spanZ = Math.abs((long) endZ - startZ);
        this.nextX = 1;
        this.nextY = 1;
        this.nextZ = 1;
    }

    /**
     * Moves to the next block on the line.
     *
     * @return false once the next block is the far end, or there is nothing between the two ends
     */
    public boolean advance() {
        this.movedX = false;
        this.movedY = false;
        this.movedZ = false;
        if (this.x == this.targetX && this.y == this.targetY && this.z == this.targetZ) {
            return false;
        }
        // Which boundary comes first? Fractions next/span are compared by cross-multiplying.
        boolean takeX = this.spanX != 0;
        boolean takeY = this.spanY != 0;
        boolean takeZ = this.spanZ != 0;
        if (takeX && takeY) {
            long order = Long.compare(this.nextX * this.spanY, this.nextY * this.spanX);
            takeY = order >= 0;
            takeX = order <= 0;
        }
        if (takeZ && (takeX || takeY)) {
            long order = takeX
                    ? Long.compare(this.nextX * this.spanZ, this.nextZ * this.spanX)
                    : Long.compare(this.nextY * this.spanZ, this.nextZ * this.spanY);
            if (order < 0) {
                takeZ = false;
            } else if (order > 0) {
                takeX = false;
                takeY = false;
            }
        }
        if (takeX) {
            this.x += this.stepX;
            this.nextX += 2;
        }
        if (takeY) {
            this.y += this.stepY;
            this.nextY += 2;
        }
        if (takeZ) {
            this.z += this.stepZ;
            this.nextZ += 2;
        }
        this.movedX = takeX;
        this.movedY = takeY;
        this.movedZ = takeZ;
        return !(this.x == this.targetX && this.y == this.targetY && this.z == this.targetZ);
    }

    public int x() {
        return this.x;
    }

    public int y() {
        return this.y;
    }

    public int z() {
        return this.z;
    }
}
