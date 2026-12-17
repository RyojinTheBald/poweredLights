package com.poweredlights.client;

import com.poweredlights.block.entity.LampAim;
import javax.annotation.Nullable;

/**
 * Where the aiming screen's two sliders lie and which angle a mouse position on them means. The pan
 * row is on top and the tilt row directly under it, each {@link #ROW_HEIGHT} tall; both bars are
 * the same width, so tilt, with half the span, has twice the room per degree.
 *
 * @param barLeft the x of the lowest value of both bars
 * @param top the y of the top of the pan row
 * @param step pixels per degree of pan
 */
public record AimSliders(int barLeft, int top, double step) {
    public static final int ROW_HEIGHT = 11;
    /** How far above the pan row and below the tilt row the mouse still counts as on that row. */
    private static final int SLACK_ABOVE_AND_BELOW = 5;
    /** How far past either end of a bar the mouse still counts as at that end. */
    private static final int SLACK_AT_THE_ENDS = 12;
    /** Holding shift snaps to multiples of this many degrees. */
    public static final int SNAP = 15;

    public enum Row {
        PAN(-180, 180, 1.0),
        TILT(-90, 90, 2.0);

        private final int min;
        private final int max;
        private final double stretch;

        Row(int min, int max, double stretch) {
            this.min = min;
            this.max = max;
            this.stretch = stretch;
        }

        public int min() {
            return this.min;
        }

        public int max() {
            return this.max;
        }

        public int of(LampAim aim) {
            return this == PAN ? aim.pan() : aim.tilt();
        }

        public LampAim in(LampAim aim, int value) {
            return this == PAN ? aim.withPan(value) : aim.withTilt(value);
        }
    }

    /** A position on one of the sliders. */
    public record Spot(Row row, int value) {
    }

    /** The width of a bar from its lowest value to its highest. */
    public int barWidth() {
        return (int) Math.round(360 * this.step) + 1;
    }

    public int x(Row row, int value) {
        int clamped = Math.max(row.min, Math.min(row.max, value));
        return this.barLeft + (int) Math.round((clamped - row.min) * this.step * row.stretch);
    }

    public int y(Row row) {
        return this.top + row.ordinal() * ROW_HEIGHT;
    }

    /** The slider position under the mouse, or null if the mouse is on neither slider. */
    @Nullable
    public Spot at(double mouseX, double mouseY, boolean snap) {
        if (mouseX < this.barLeft - SLACK_AT_THE_ENDS || mouseX > this.barLeft + barWidth() - 1 + SLACK_AT_THE_ENDS
                || mouseY < this.top - SLACK_ABOVE_AND_BELOW || mouseY >= this.top + 2 * ROW_HEIGHT + SLACK_ABOVE_AND_BELOW) {
            return null;
        }
        Row row = mouseY < this.top + ROW_HEIGHT ? Row.PAN : Row.TILT;
        int value = row.min + (int) Math.round((mouseX - this.barLeft) / (this.step * row.stretch));
        if (snap) {
            value = Math.round(value / (float) SNAP) * SNAP;
        }
        return new Spot(row, Math.max(row.min, Math.min(row.max, value)));
    }

    /** The smallest change of a row's angle that moves the mouse by at least a pixel. */
    public int finest(Row row) {
        return Math.max(1, (int) Math.ceil(1.0 / (this.step * row.stretch)));
    }
}
