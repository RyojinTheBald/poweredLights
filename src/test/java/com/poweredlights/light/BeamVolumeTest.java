package com.poweredlights.light;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

class BeamVolumeTest {
    private static final BlockPos LAMP = new BlockPos(100, 70, -40);
    /** A spotlight pointing east. */
    private static final BeamVolume EAST = new BeamVolume(LAMP, new Vec3(1, 0, 0), 48, Math.toRadians(15.0));

    @Test
    void aBlockOnTheBeamsCentreLineMayAffectIt() {
        assertTrue(EAST.mayAffect(LAMP.offset(1, 0, 0)));
        assertTrue(EAST.mayAffect(LAMP.offset(20, 0, 0)));
        assertTrue(EAST.mayAffect(LAMP.offset(48, 0, 0)));
    }

    @Test
    void aBlockInsideTheConeMayAffectIt() {
        // 15 degrees at 20 blocks is 5.4 blocks off the centre line.
        assertTrue(EAST.mayAffect(LAMP.offset(20, 5, 0)));
        assertTrue(EAST.mayAffect(LAMP.offset(20, -3, 4)));
    }

    @Test
    void aBlockJustOutsideTheConeStillMay() {
        // A block beside the beam can be what its light lands on, or close a gap at a corner.
        assertTrue(EAST.mayAffect(LAMP.offset(20, 7, 0)));
        assertTrue(EAST.mayAffect(LAMP.offset(49, 0, 0)));
        assertTrue(EAST.mayAffect(LAMP.offset(0, 1, 0)));
        assertTrue(EAST.mayAffect(LAMP.offset(-1, 0, 0)));
    }

    @Test
    void aBlockWellOutsideTheConeDoesNot() {
        assertFalse(EAST.mayAffect(LAMP.offset(20, 10, 0)));
        assertFalse(EAST.mayAffect(LAMP.offset(20, 0, -10)));
        assertFalse(EAST.mayAffect(LAMP.offset(0, 6, 0)));
    }

    @Test
    void aBlockBehindTheLampOrBeyondItsRangeDoesNot() {
        assertFalse(EAST.mayAffect(LAMP.offset(-6, 0, 0)));
        assertFalse(EAST.mayAffect(LAMP.offset(52, 0, 0)));
    }

    @Test
    void aWideBeamPointingDownCoversTheFloorAroundIt() {
        BeamVolume down = new BeamVolume(LAMP, new Vec3(0, -1, 0), 20, Math.toRadians(75.0));
        assertTrue(down.mayAffect(LAMP.offset(10, -4, 6)));
        assertFalse(down.mayAffect(LAMP.offset(10, 4, 6)));
    }

    @Test
    void itsChunksCoverTheBeamAndNotWhatLiesBehind() {
        var chunks = EAST.chunks();
        assertTrue(chunks.contains(ChunkPos.asLong(LAMP)), "the lamp's own chunk");
        assertTrue(chunks.contains(ChunkPos.asLong(LAMP.offset(48, 0, 0))), "the chunk at the end of the beam");
        assertTrue(chunks.contains(ChunkPos.asLong(LAMP.offset(40, 0, 12))), "the chunk at the beam's edge");
        assertFalse(chunks.contains(ChunkPos.asLong(LAMP.offset(-30, 0, 0))), "a chunk behind the lamp");
        assertFalse(chunks.contains(ChunkPos.asLong(LAMP.offset(20, 0, 40))), "a chunk far to the side");
        for (BlockPos inside : new BlockPos[] {LAMP.offset(20, 5, 0), LAMP.offset(30, -7, 7), LAMP.offset(49, 0, 0)}) {
            assertTrue(EAST.mayAffect(inside));
            assertTrue(chunks.contains(ChunkPos.asLong(inside)), "every position that may affect the beam is in a listed chunk");
        }
    }
}
