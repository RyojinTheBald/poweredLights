package com.poweredlights.light;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;

/**
 * The space a beam passes through: a cone from the lamp out to its range. Used to tell whether a
 * block that changed somewhere could change what the beam lights.
 */
public final class BeamVolume {
    private final BlockPos origin;
    private final Vec3 direction;
    private final int range;
    private final double halfAngle;
    private final double cos;
    private final double sin;

    public BeamVolume(BlockPos origin, Vec3 direction, int range, double halfAngle) {
        this.origin = origin.immutable();
        this.direction = direction;
        this.range = range;
        this.halfAngle = halfAngle;
        this.cos = Math.cos(halfAngle);
        this.sin = Math.sin(halfAngle);
    }

    public BlockPos origin() {
        return this.origin;
    }

    /**
     * How far outside the cone a block still matters: one beside the beam can be what its light
     * lands on, or half of a corner that closes a sight line.
     */
    private static final double MARGIN = 2.0;

    /** Whether a change to the block at {@code pos} could change what this beam lights. */
    public boolean mayAffect(BlockPos pos) {
        double dx = pos.getX() - this.origin.getX();
        double dy = pos.getY() - this.origin.getY();
        double dz = pos.getZ() - this.origin.getZ();
        double distSq = dx * dx + dy * dy + dz * dz;
        double reach = this.range + MARGIN;
        if (distSq > reach * reach) {
            return false;
        }
        if (distSq <= MARGIN * MARGIN) {
            return true;
        }
        double along = dx * this.direction.x + dy * this.direction.y + dz * this.direction.z;
        double across = Math.sqrt(Math.max(0.0, distSq - along * along));
        if (along * this.cos + across * this.sin <= 0.0) {
            // Behind the lamp: the nearest part of the cone is its tip, and that is too far.
            return false;
        }
        // How far the position is outside the cone's surface; negative inside it.
        return across * this.cos - along * this.sin <= MARGIN;
    }

    /** Every chunk the beam, with its margin, can reach into, as packed chunk positions. */
    public LongSet chunks() {
        int spare = (int) Math.ceil(MARGIN);
        int minX = this.origin.getX() - BeamScan.reach(this.range, -this.direction.x, this.halfAngle) - spare;
        int maxX = this.origin.getX() + BeamScan.reach(this.range, this.direction.x, this.halfAngle) + spare;
        int minZ = this.origin.getZ() - BeamScan.reach(this.range, -this.direction.z, this.halfAngle) - spare;
        int maxZ = this.origin.getZ() + BeamScan.reach(this.range, this.direction.z, this.halfAngle) + spare;
        LongSet chunks = new LongOpenHashSet();
        for (int chunkX = minX >> 4; chunkX <= maxX >> 4; chunkX++) {
            for (int chunkZ = minZ >> 4; chunkZ <= maxZ >> 4; chunkZ++) {
                chunks.add(ChunkPos.asLong(chunkX, chunkZ));
            }
        }
        return chunks;
    }
}
