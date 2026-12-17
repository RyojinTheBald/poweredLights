package com.poweredlights.light;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class SurfaceLightTest {
    private static final SurfaceLight BY_ANGLE = new SurfaceLight(15, 4, true);

    @Test
    void aSurfaceHitSquarelyGetsFullBrightness() {
        // Ten blocks straight east of the lamp, with a wall on the far (east) side.
        assertEquals(15, BY_ANGLE.level(10, 0, 0, SurfaceLight.EAST));
        assertEquals(15, BY_ANGLE.level(0, -7, 0, SurfaceLight.DOWN));
        assertEquals(15, BY_ANGLE.level(0, 0, -3, SurfaceLight.NORTH));
    }

    @Test
    void aSurfaceTheBeamRunsAlongGetsNone() {
        // The same ray, but the only block beside the position is the floor under it.
        assertEquals(0, BY_ANGLE.level(10, 0, 0, SurfaceLight.DOWN));
        assertEquals(0, BY_ANGLE.level(10, 0, 0, SurfaceLight.NORTH | SurfaceLight.SOUTH | SurfaceLight.UP));
    }

    @Test
    void aSurfaceFacingAwayFromTheLampGetsNone() {
        // The block is between the lamp and the position: its far side is not lit.
        assertEquals(0, BY_ANGLE.level(10, 0, 0, SurfaceLight.WEST));
        assertEquals(0, BY_ANGLE.level(0, 1, 0, SurfaceLight.DOWN));
    }

    @Test
    void brightnessFollowsHowSquarelyTheRayMeetsTheSurface() {
        // 45 degrees onto a floor: cos 45 = 0.707, times 15 = 10.6.
        assertEquals(11, BY_ANGLE.level(5, -5, 0, SurfaceLight.DOWN));
        // 3-4-5 triangle: the floor gets 3/5 and a wall ahead 4/5 of full brightness.
        assertEquals(9, BY_ANGLE.level(4, -3, 0, SurfaceLight.DOWN));
        assertEquals(12, BY_ANGLE.level(4, -3, 0, SurfaceLight.EAST));
    }

    @Test
    void withSeveralSurfacesTheOneFacedMostSquarelyCounts() {
        assertEquals(12, BY_ANGLE.level(4, -3, 0, SurfaceLight.DOWN | SurfaceLight.EAST));
        assertEquals(12, BY_ANGLE.level(4, -3, 0, SurfaceLight.DOWN | SurfaceLight.EAST | SurfaceLight.WEST));
    }

    @Test
    void lightDimmerThanTheCutoffIsNotPlaced() {
        // Skimming a floor: 2 down over 10 along is 15 * 0.196 = 2.9, under the cutoff of 4.
        assertEquals(0, BY_ANGLE.level(10, -2, 0, SurfaceLight.DOWN));
        assertEquals(3, new SurfaceLight(15, 1, true).level(10, -2, 0, SurfaceLight.DOWN));
        // 15 * 0.268 = 4.02: just bright enough.
        assertEquals(4, BY_ANGLE.level(18, -5, 0, SurfaceLight.DOWN));
    }

    @Test
    void theTopLevelScalesEverything() {
        SurfaceLight dimmer = new SurfaceLight(10, 4, true);
        assertEquals(10, dimmer.level(10, 0, 0, SurfaceLight.EAST));
        assertEquals(7, dimmer.level(5, -5, 0, SurfaceLight.DOWN));
    }

    @Test
    void withoutTheAngleRuleAnySurfaceBesideThePositionIsLitInFull() {
        SurfaceLight everywhere = new SurfaceLight(15, 4, false);
        assertEquals(15, everywhere.level(10, 0, 0, SurfaceLight.DOWN));
        assertEquals(15, everywhere.level(10, 0, 0, SurfaceLight.WEST));
        assertEquals(12, new SurfaceLight(12, 4, false).level(10, -2, 0, SurfaceLight.DOWN));
    }

    @Test
    void aDimmedLampLightsTheSameSurfacesLessBrightly() {
        SurfaceLight half = BY_ANGLE.dimmed(8);
        assertEquals(new SurfaceLight(8, 2, true), half);
        assertEquals(8, half.level(0, -5, 0, SurfaceLight.DOWN));
        // A slanting surface that full power lights at 5 of 15 is still lit, at about a third of 8.
        assertEquals(5, BY_ANGLE.level(14, -5, 0, SurfaceLight.DOWN));
        assertEquals(3, half.level(14, -5, 0, SurfaceLight.DOWN));
    }

    @Test
    void theDimmestLampStillLightsWhatItPointsAt() {
        SurfaceLight faint = BY_ANGLE.dimmed(1);
        assertEquals(new SurfaceLight(1, 1, true), faint);
        assertEquals(1, faint.level(0, -5, 0, SurfaceLight.DOWN));
    }

    @Test
    void fullPowerChangesNothing() {
        assertEquals(BY_ANGLE, BY_ANGLE.dimmed(15));
        assertEquals(new SurfaceLight(12, 1, false), new SurfaceLight(12, 1, false).dimmed(15));
        assertEquals(new SurfaceLight(6, 1, false), new SurfaceLight(12, 1, false).dimmed(8));
    }

    @Test
    void aPositionWithNothingBesideItIsNeverLit() {
        assertEquals(0, BY_ANGLE.level(10, 0, 0, 0));
        assertEquals(0, new SurfaceLight(15, 4, false).level(10, 0, 0, 0));
    }
}
