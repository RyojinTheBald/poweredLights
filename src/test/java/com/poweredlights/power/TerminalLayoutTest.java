package com.poweredlights.power;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.poweredlights.block.LampFamily;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

class TerminalLayoutTest {
    private static final double PX = 1.0 / 16.0;
    private static final double EPS = 1e-9;
    private static final Direction[] HORIZONTAL = {Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST};
    private static final Vec3 CENTRE = new Vec3(0.5, 0.5, 0.5);

    private static Direction[] facings(LampFamily family) {
        return family == LampFamily.TUBE_LIGHT ? HORIZONTAL : Direction.values();
    }

    private static double along(Vec3 v, Direction.Axis axis) {
        return axis.choose(v.x, v.y, v.z);
    }

    @Test
    void terminalsSitNearTheMountingSurfaceAndMirrorEachOther() {
        for (LampFamily family : LampFamily.values()) {
            for (Direction facing : facings(family)) {
                for (boolean turned : new boolean[] {false, true}) {
                    String where = family + " facing=" + facing + " turned=" + turned;
                    Vec3[] t = TerminalLayout.terminals(family, facing, turned);
                    assertEquals(2, t.length, where);
                    Direction behind = TerminalLayout.mountNormal(family, facing);
                    for (Vec3 terminal : t) {
                        double fromSurface = 0.5 - along(terminal.subtract(CENTRE), behind.getAxis())
                                * behind.getAxisDirection().getStep();
                        assertTrue(fromSurface > 0 && fromSurface <= 3.0 * PX + EPS,
                                where + ": " + fromSurface / PX + " px from the mounting surface");
                        for (Direction.Axis axis : Direction.Axis.values()) {
                            double c = along(terminal, axis);
                            assertTrue(c >= 0 && c <= 1, where + ": outside the block");
                        }
                    }
                    // Mirror images about the mount axis through the middle of the block.
                    Vec3 mid = t[0].add(t[1]).scale(0.5);
                    for (Direction.Axis axis : Direction.Axis.values()) {
                        if (axis != behind.getAxis()) {
                            assertEquals(0.5, along(mid, axis), EPS, where + ": pair not centred on " + axis);
                        }
                    }
                    assertTrue(t[0].distanceTo(t[1]) >= 2 * PX + TerminalLayout.STUD_SIZE_PX * PX - EPS, where);
                }
            }
        }
    }

    /** Ceiling-mounted lamps: how far each stud is from the mount axis and from the floor of the block, in pixels. */
    @Test
    void studsSitWhereTheModelsPutThem() {
        assertStud(LampFamily.FLOODLIGHT, Direction.DOWN, 7.0, 13.5);
        assertStud(LampFamily.SPOTLIGHT, Direction.DOWN, 7.0, 13.5);
        assertStud(LampFamily.LED_PANEL, Direction.DOWN, 7.5, 14.5);
        // A tube light running north-south has its studs to the east and west.
        assertStud(LampFamily.TUBE_LIGHT, Direction.SOUTH, 4.5, 14.5);
    }

    private static void assertStud(LampFamily family, Direction facing, double offsetPx, double heightPx) {
        Vec3[] t = TerminalLayout.terminals(family, facing, false);
        assertEquals(offsetPx * PX, Math.abs(t[0].x - 0.5), EPS, family + " x");
        assertEquals(-(t[0].x - 0.5), t[1].x - 0.5, EPS, family + " mirrored");
        assertEquals(heightPx * PX, t[0].y, EPS, family + " height");
        assertEquals(0.5, t[0].z, EPS, family + " z");
    }

    @Test
    void onAWallTheStudsAreSideBySide() {
        for (LampFamily family : new LampFamily[] {LampFamily.FLOODLIGHT, LampFamily.SPOTLIGHT, LampFamily.LED_PANEL}) {
            for (Direction facing : HORIZONTAL) {
                Vec3 delta = TerminalLayout.terminals(family, facing, false)[0]
                        .subtract(TerminalLayout.terminals(family, facing, false)[1]);
                Direction.Axis expected = facing.getAxis() == Direction.Axis.Z ? Direction.Axis.X : Direction.Axis.Z;
                assertEquals(0, delta.y, EPS, family + " " + facing);
                assertEquals(0, along(delta, facing.getAxis()), EPS, family + " " + facing);
                assertTrue(Math.abs(along(delta, expected)) > 2 * PX, family + " " + facing);
            }
        }
    }

    @Test
    void onAFloorOrCeilingTheBaseCanBeTurnedAQuarter() {
        for (LampFamily family : new LampFamily[] {LampFamily.FLOODLIGHT, LampFamily.SPOTLIGHT}) {
            for (Direction facing : new Direction[] {Direction.UP, Direction.DOWN}) {
                Vec3 plain = TerminalLayout.terminals(family, facing, false)[0]
                        .subtract(TerminalLayout.terminals(family, facing, false)[1]);
                Vec3 turned = TerminalLayout.terminals(family, facing, true)[0]
                        .subtract(TerminalLayout.terminals(family, facing, true)[1]);
                assertTrue(Math.abs(plain.x) > 2 * PX && Math.abs(plain.z) < EPS, family + " " + facing + " " + plain);
                assertTrue(Math.abs(turned.z) > 2 * PX && Math.abs(turned.x) < EPS, family + " " + facing + " " + turned);
            }
        }
    }

    @Test
    void aTubeLightsStudsStraddleItsLongAxis() {
        for (Direction facing : HORIZONTAL) {
            Vec3[] t = TerminalLayout.terminals(LampFamily.TUBE_LIGHT, facing, false);
            Vec3 delta = t[0].subtract(t[1]);
            assertEquals(0, along(delta, facing.getAxis()), EPS, facing.toString());
            assertTrue(t[0].y > 0.85 && t[1].y > 0.85, "tube lights hang from the ceiling");
        }
    }

    @Test
    void layoutMatchesTheStudsInTheModels() throws Exception {
        JsonObject studs;
        try (Reader reader = Files.newBufferedReader(
                Path.of(System.getProperty("poweredlights.projectDir", "."), "tools", "studs.json"))) {
            studs = JsonParser.parseReader(reader).getAsJsonObject();
        }
        for (LampFamily family : LampFamily.values()) {
            JsonObject entry = studs.getAsJsonObject(family.name());
            assertEquals(entry.get("offset_px").getAsDouble(), family.studOffsetPx(), EPS, family.toString());
            assertEquals(entry.get("height_px").getAsDouble(), family.studHeightPx(), EPS, family.toString());
        }
    }
}
