package com.poweredlights.light;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;

class SightLineTest {
    private static List<String> between(int sx, int sy, int sz, int tx, int ty, int tz) {
        SightLine line = new SightLine();
        line.from(sx, sy, sz, tx, ty, tz);
        List<String> cells = new ArrayList<>();
        while (line.advance()) {
            cells.add(line.x() + "," + line.y() + "," + line.z());
            assertTrue(cells.size() < 1000, "the walk must end");
        }
        return cells;
    }

    @Test
    void alongAnAxisItVisitsEveryBlockBetween() {
        assertEquals(List.of("1,0,0", "2,0,0", "3,0,0", "4,0,0"), between(0, 0, 0, 5, 0, 0));
        assertEquals(List.of("0,6,0", "0,5,0"), between(0, 7, 0, 0, 4, 0));
    }

    @Test
    void neighboursAndTheSameBlockHaveNothingBetween() {
        assertEquals(List.of(), between(3, 3, 3, 3, 3, 3));
        assertEquals(List.of(), between(3, 3, 3, 4, 3, 3));
        assertEquals(List.of(), between(3, 3, 3, 4, 4, 4));
    }

    @Test
    void anExactDiagonalPassesThroughCornersNotThroughTheBlocksBesideThem() {
        assertEquals(List.of("1,1,0", "2,2,0"), between(0, 0, 0, 3, 3, 0));
        assertEquals(List.of("1,1,1"), between(0, 0, 0, 2, 2, 2));
    }

    @Test
    void aSlopedLineVisitsTheBlocksItsCentreLineCrosses() {
        // From the middle of (0,0) to the middle of (4,1) the line rises a quarter of a block per block:
        // it leaves (2,0) through its top halfway along, into (2,1).
        assertEquals(List.of("1,0,0", "2,0,0", "2,1,0", "3,1,0"), between(0, 0, 0, 4, 1, 0));
        // From (0,0) to (1,3): up through (0,1), then exactly through a corner into (1,2).
        assertEquals(List.of("0,1,0", "1,2,0"), between(0, 0, 0, 1, 3, 0));
    }

    private static boolean clear(int tx, int ty, int tz, String... blockers) {
        Set<String> walls = Set.of(blockers);
        return new SightLine().isClear(0, 0, 0, tx, ty, tz, (x, y, z) -> walls.contains(x + "," + y + "," + z));
    }

    @Test
    void aBlockOnTheLineStopsItAndTheEndsDoNot() {
        assertTrue(clear(5, 0, 0));
        assertFalse(clear(5, 0, 0, "3,0,0"));
        assertTrue(clear(5, 0, 0, "0,0,0", "5,0,0", "3,1,0"));
    }

    @Test
    void lightDoesNotSqueezeBetweenTwoBlocksThatTouchAtAnEdge() {
        // The line to (2,0,2) passes exactly through the edge shared by (1,0,0) and (0,0,1).
        assertTrue(clear(2, 0, 2));
        assertTrue(clear(2, 0, 2, "1,0,0"), "one side open: the light gets by");
        assertTrue(clear(2, 0, 2, "0,0,1"));
        assertFalse(clear(2, 0, 2, "1,0,0", "0,0,1"), "both sides closed: no gap");
        // A diagonal wall of blocks touching only at their edges stops what is behind it.
        for (int y = -2; y <= 2; y++) {
            assertFalse(new SightLine().isClear(0, y, 0, 2, y, 2, (x, yy, z) -> x + z == 3), "height " + y);
        }
        // Through a corner where eight blocks meet: closed if the corner is boxed in on either side.
        assertTrue(clear(2, 2, 2));
        assertTrue(clear(2, 2, 2, "1,0,0"));
        assertFalse(clear(2, 2, 2, "1,0,0", "0,1,0"));
        assertFalse(clear(2, 2, 2, "1,1,0", "0,1,1"));
    }

    @Test
    void whatIsClearOneWayIsClearTheOther() {
        Random random = new Random(11);
        for (int i = 0; i < 2000; i++) {
            int tx = random.nextInt(9) - 4;
            int ty = random.nextInt(9) - 4;
            int tz = random.nextInt(9) - 4;
            long seed = random.nextLong();
            SightLine.Stops walls = (x, y, z) -> ((x * 31 + y * 17 + z * 7 + seed) & 3) == 0;
            assertEquals(new SightLine().isClear(0, 0, 0, tx, ty, tz, walls),
                    new SightLine().isClear(tx, ty, tz, 0, 0, 0, walls), "to and from " + tx + "," + ty + "," + tz);
        }
    }

    @Test
    void theWalkIsTheSameInBothDirectionsAndStaysConnected() {
        Random random = new Random(7);
        for (int i = 0; i < 500; i++) {
            int tx = random.nextInt(41) - 20;
            int ty = random.nextInt(41) - 20;
            int tz = random.nextInt(41) - 20;
            List<String> there = between(0, 0, 0, tx, ty, tz);
            List<String> back = between(tx, ty, tz, 0, 0, 0);
            assertEquals(new HashSet<>(there), new HashSet<>(back), "to and from " + tx + "," + ty + "," + tz);
            assertFalse(there.contains("0,0,0"));
            assertFalse(there.contains(tx + "," + ty + "," + tz));
            assertTrue(there.size() <= Math.abs(tx) + Math.abs(ty) + Math.abs(tz));
            // Each step moves at most one block along each axis, starting next to the source.
            int px = 0;
            int py = 0;
            int pz = 0;
            Set<String> seen = new HashSet<>();
            for (String cell : there) {
                String[] parts = cell.split(",");
                int x = Integer.parseInt(parts[0]);
                int y = Integer.parseInt(parts[1]);
                int z = Integer.parseInt(parts[2]);
                assertTrue(Math.abs(x - px) <= 1 && Math.abs(y - py) <= 1 && Math.abs(z - pz) <= 1, cell);
                assertTrue(seen.add(cell), "visited twice: " + cell);
                px = x;
                py = y;
                pz = z;
            }
            assertTrue(Math.abs(tx - px) <= 1 && Math.abs(ty - py) <= 1 && Math.abs(tz - pz) <= 1);
        }
    }
}
