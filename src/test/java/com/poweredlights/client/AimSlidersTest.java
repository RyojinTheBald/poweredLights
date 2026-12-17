package com.poweredlights.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.poweredlights.block.entity.LampAim;
import com.poweredlights.client.AimSliders.Row;
import com.poweredlights.client.AimSliders.Spot;
import org.junit.jupiter.api.Test;

class AimSlidersTest {
    /** Bars starting at x = 100, rows starting at y = 50, a pixel per degree of pan. */
    private static final AimSliders FULL = new AimSliders(100, 50, 1.0);

    @Test
    void everyAngleIsWhereTheMouseFindsItAgain() {
        for (AimSliders sliders : new AimSliders[] {FULL, new AimSliders(37, 201, 1.0)}) {
            for (Row row : Row.values()) {
                for (int value = row.min(); value <= row.max(); value++) {
                    assertEquals(new Spot(row, value), sliders.at(sliders.x(row, value), sliders.y(row) + 5, false),
                            row + " " + value);
                }
            }
        }
    }

    @Test
    void bothBarsAreTheSameWidthWithTiltGivenTwiceTheRoom() {
        assertEquals(361, FULL.barWidth());
        assertEquals(100, FULL.x(Row.PAN, -180));
        assertEquals(280, FULL.x(Row.PAN, 0));
        assertEquals(460, FULL.x(Row.PAN, 180));
        assertEquals(100, FULL.x(Row.TILT, -90));
        assertEquals(280, FULL.x(Row.TILT, 0));
        assertEquals(460, FULL.x(Row.TILT, 90));
    }

    @Test
    void theUpperRowIsPanAndTheLowerTilt() {
        assertEquals(Row.PAN, FULL.at(280, 50, false).row());
        assertEquals(Row.PAN, FULL.at(280, 60, false).row());
        assertEquals(Row.TILT, FULL.at(280, 61, false).row());
        assertEquals(Row.TILT, FULL.at(280, 71, false).row());
    }

    @Test
    void aMouseALittleOffTheSlidersStillCountsAndFurtherOffDoesNot() {
        assertEquals(new Spot(Row.PAN, 0), FULL.at(280, 46, false), "just above the pan row");
        assertEquals(new Spot(Row.TILT, 0), FULL.at(280, 75, false), "just below the tilt row");
        assertEquals(new Spot(Row.PAN, -180), FULL.at(92, 55, false), "just left of the bar is its lowest value");
        assertEquals(new Spot(Row.TILT, 90), FULL.at(470, 65, false), "just right of the bar is its highest");
        assertNull(FULL.at(280, 40, false), "well above");
        assertNull(FULL.at(280, 80, false), "well below");
        assertNull(FULL.at(80, 55, false), "well to the left");
        assertNull(FULL.at(480, 55, false), "well to the right");
    }

    @Test
    void snappingGoesToTheNearestFifteenDegrees() {
        assertEquals(new Spot(Row.PAN, 45), FULL.at(FULL.x(Row.PAN, 50), 55, true));
        assertEquals(new Spot(Row.PAN, -180), FULL.at(FULL.x(Row.PAN, -176), 55, true));
        assertEquals(new Spot(Row.TILT, 90), FULL.at(FULL.x(Row.TILT, 86), 65, true));
        assertEquals(new Spot(Row.TILT, 0), FULL.at(FULL.x(Row.TILT, -7), 65, true));
    }

    @Test
    void aNarrowScreenHalvesTheBarsAndStillReachesEveryEvenPanAndEveryTilt() {
        AimSliders half = new AimSliders(10, 0, 0.5);
        assertEquals(181, half.barWidth());
        assertEquals(2, half.finest(Row.PAN));
        assertEquals(1, half.finest(Row.TILT));
        assertEquals(1, FULL.finest(Row.PAN));
        for (int pan = -180; pan <= 180; pan += 2) {
            assertEquals(new Spot(Row.PAN, pan), half.at(half.x(Row.PAN, pan), 3, false));
        }
        for (int tilt = -90; tilt <= 90; tilt++) {
            assertEquals(new Spot(Row.TILT, tilt), half.at(half.x(Row.TILT, tilt), 14, false));
        }
    }

    @Test
    void aRowReadsAndReplacesItsOwnAngleOfAnAim() {
        LampAim aim = new LampAim(40, -25);
        assertEquals(40, Row.PAN.of(aim));
        assertEquals(-25, Row.TILT.of(aim));
        assertEquals(new LampAim(-90, -25), Row.PAN.in(aim, -90));
        assertEquals(new LampAim(40, 60), Row.TILT.in(aim, 60));
    }
}
