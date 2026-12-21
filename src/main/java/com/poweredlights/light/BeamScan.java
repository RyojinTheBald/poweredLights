package com.poweredlights.light;

import com.poweredlights.registry.ModBlocks;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.Vec3;

/**
 * Works out which positions a beam lights and how brightly, a bit at a time.
 *
 * <p>A position is lit if it is free (air, or light already placed), lies inside the beam's cone,
 * has a block beside it for the light to fall on, and can be seen from the lamp: no block that
 * stops light ({@link BeamRules}) lies on the straight line between them ({@link SightLine}). How
 * bright it is comes from {@link SurfaceLight}.
 *
 * <p>The work is kept down in four ways:
 * <ul>
 *   <li>only the box around the cone is walked;</li>
 *   <li>stretches of the walk through the inside of an empty chunk section are skipped without
 *       looking at anything, since nothing there has a block beside it;</li>
 *   <li>each world position is read at most once per scan and remembered;</li>
 *   <li>the scan stops when its {@link ScanBudget} runs out and carries on next tick.</li>
 * </ul>
 * It never loads or generates a chunk; what is not loaded is simply not lit.
 */
public final class BeamScan {
    private static final int UNKNOWN = 0;
    /** A light may go here; does not block sight. */
    private static final int FREE = 1;
    /** Blocks sight and counts as a surface to light. */
    private static final int OPAQUE = 2;
    /** Neither: fluid, an unloaded chunk, outside the world. */
    private static final int OTHER = 3;
    /** A surface to light that the beam also passes through: glass, bars and the like. */
    private static final int CLEAR = 4;

    private final Level level;
    private final BlockPos origin;
    private final int range;
    private final double rangeSq;
    private final Vec3 direction;
    private final double halfAngle;
    private final double cosHalfAngle;
    private final SurfaceLight brightness;

    private final int minX;
    private final int minY;
    private final int minZ;
    private final int maxX;
    private final int maxY;
    private final int maxZ;
    private int x;
    private int y;
    private int z;
    private boolean done;

    // What has been read so far, four bits per position, over the walked box grown by one block.
    private final int memoSizeX;
    private final int memoSizeY;
    private final int memoSizeZ;
    private final long[] memo;
    private int cachedChunkX = Integer.MIN_VALUE;
    private int cachedChunkZ;
    @Nullable
    private ChunkAccess cachedChunk;
    private final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
    private final SightLine sight = new SightLine();
    // One object for the whole scan, so asking about a block on a sight line allocates nothing.
    private final SightLine.Stops stopsLight = (sx, sy, sz) -> classify(sx, sy, sz, this.budget) == OPAQUE;
    private ScanBudget budget = ScanBudget.unlimited();

    private final Object2IntOpenHashMap<BlockPos> result = new Object2IntOpenHashMap<>();
    private long worldReads;
    private long positionsExamined;

    private BeamScan(Level level, BlockPos origin, int range, Vec3 direction, double halfAngle, SurfaceLight brightness) {
        this.level = level;
        this.origin = origin.immutable();
        this.range = range;
        this.rangeSq = (double) range * range;
        this.direction = direction;
        this.halfAngle = halfAngle;
        this.cosHalfAngle = Math.cos(halfAngle);
        this.brightness = brightness;

        this.minX = -reach(range, -direction.x, halfAngle);
        this.maxX = reach(range, direction.x, halfAngle);
        this.minY = -reach(range, -direction.y, halfAngle);
        this.maxY = reach(range, direction.y, halfAngle);
        this.minZ = -reach(range, -direction.z, halfAngle);
        this.maxZ = reach(range, direction.z, halfAngle);
        this.x = this.minX;
        this.y = this.minY;
        this.z = this.minZ;
        this.memoSizeX = this.maxX - this.minX + 3;
        this.memoSizeY = this.maxY - this.minY + 3;
        this.memoSizeZ = this.maxZ - this.minZ + 3;
        long positions = (long) this.memoSizeX * this.memoSizeY * this.memoSizeZ;
        this.memo = new long[(int) ((positions + 15) / 16)];
    }

    /** A beam: every position within {@code halfAngle} radians of {@code direction}, out to {@code range}. */
    public static BeamScan cone(Level level, BlockPos origin, Vec3 direction, int range, double halfAngle,
            SurfaceLight brightness) {
        return new BeamScan(level, origin, range, direction, halfAngle, brightness);
    }

    /**
     * How far the beam can extend along an axis, given the component of its direction on that axis.
     * The beam is a cone capped by a sphere; along an axis at angle {@code a} to the beam it reaches
     * the full range if the axis is inside the cone, {@code range * cos(a - halfAngle)} if within a
     * right angle of its edge, and nowhere otherwise. Rounded up with a block to spare.
     */
    static int reach(int range, double component, double halfAngle) {
        double angle = Math.acos(Math.max(-1.0, Math.min(1.0, component)));
        double beyondEdge = Math.max(0.0, angle - halfAngle);
        if (beyondEdge >= Math.PI / 2) {
            return 1;
        }
        return Math.min(range, (int) Math.ceil(range * Math.cos(beyondEdge)) + 1);
    }

    /** Runs until finished or out of read budget. Returns true once {@link #result()} is complete. */
    public boolean advance(ScanBudget budget) {
        // A scan can span many ticks; the chunk remembered from the last call may have been unloaded.
        this.cachedChunkX = Integer.MIN_VALUE;
        this.cachedChunk = null;
        while (!this.done && budget.hasReads()) {
            int skip = emptyRunAhead();
            if (skip == 0) {
                examine(this.x, this.y, this.z, budget);
                skip = 1;
            }
            this.z += skip;
            if (this.z > this.maxZ) {
                this.z = this.minZ;
                if (++this.y > this.maxY) {
                    this.y = this.minY;
                    if (++this.x > this.maxX) {
                        this.done = true;
                    }
                }
            }
        }
        return this.done;
    }

    /**
     * How many positions from here along the walk (increasing z) can be passed over unseen. A
     * position well inside a chunk section that holds only air has air on all six sides, so no
     * light can land there; the run lasts to the last such position in the section.
     */
    private int emptyRunAhead() {
        int px = this.origin.getX() + this.x;
        int py = this.origin.getY() + this.y;
        int pz = this.origin.getZ() + this.z;
        int inX = px & 15;
        int inY = py & 15;
        int inZ = pz & 15;
        if (inX == 0 || inX == 15 || inY == 0 || inY == 15 || inZ == 0 || inZ == 15
                || this.level.isOutsideBuildHeight(py)) {
            return 0;
        }
        ChunkAccess chunk = chunkAt(px >> 4, pz >> 4);
        if (chunk == null || !chunk.getSection(chunk.getSectionIndex(py)).hasOnlyAir()) {
            return 0;
        }
        return 15 - inZ;
    }

    /** Finishes the scan in one go. Returns the lit positions; {@link #result()} has their levels. */
    public Set<BlockPos> runToCompletion() {
        advance(ScanBudget.unlimited());
        return this.result.keySet();
    }

    public boolean isDone() {
        return this.done;
    }

    /** Each lit position and its light level. Only meaningful once {@link #isDone()}. */
    public Object2IntMap<BlockPos> result() {
        return this.result;
    }

    public long worldReads() {
        return this.worldReads;
    }

    public long positionsExamined() {
        return this.positionsExamined;
    }

    private void examine(int dx, int dy, int dz, ScanBudget budget) {
        double distSq = dx * dx + dy * dy + dz * dz;
        if (distSq > this.rangeSq || distSq < 1.0) {
            return;
        }
        // Inside the cone: the angle between the offset and the beam is at most the half-angle.
        double along = dx * this.direction.x + dy * this.direction.y + dz * this.direction.z;
        if (along < this.cosHalfAngle * Math.sqrt(distSq)) {
            return;
        }
        this.positionsExamined++;
        int px = this.origin.getX() + dx;
        int py = this.origin.getY() + dy;
        int pz = this.origin.getZ() + dz;
        if (classify(px, py, pz, budget) != FREE) {
            return;
        }
        int surfaces = surfacesBeside(px, py, pz, budget);
        if (surfaces == 0) {
            return;
        }
        double offAxis = this.brightness.even() ? 0.0
                : Math.acos(Math.min(1.0, along / Math.sqrt(distSq))) / this.halfAngle;
        int level = this.brightness.level(dx, dy, dz, surfaces, offAxis);
        // The sight line is the costly question, so it is asked last.
        if (level > 0 && inSight(px, py, pz, budget)) {
            this.result.put(new BlockPos(px, py, pz), level);
        }
    }

    /** Which of the six neighbours are surfaces, as a sum of {@link SurfaceLight}'s side constants. */
    private int surfacesBeside(int px, int py, int pz, ScanBudget budget) {
        return (isSurface(classify(px, py - 1, pz, budget)) ? SurfaceLight.DOWN : 0)
                | (isSurface(classify(px, py + 1, pz, budget)) ? SurfaceLight.UP : 0)
                | (isSurface(classify(px, py, pz - 1, budget)) ? SurfaceLight.NORTH : 0)
                | (isSurface(classify(px, py, pz + 1, budget)) ? SurfaceLight.SOUTH : 0)
                | (isSurface(classify(px - 1, py, pz, budget)) ? SurfaceLight.WEST : 0)
                | (isSurface(classify(px + 1, py, pz, budget)) ? SurfaceLight.EAST : 0);
    }

    private static boolean isSurface(int kind) {
        return kind == OPAQUE || kind == CLEAR;
    }

    /** Whether light gets along the straight line from the lamp to a position. */
    private boolean inSight(int px, int py, int pz, ScanBudget budget) {
        this.budget = budget;
        return this.sight.isClear(this.origin.getX(), this.origin.getY(), this.origin.getZ(), px, py, pz, this.stopsLight);
    }

    /** What is at a position, read from the world the first time and remembered. */
    private int classify(int px, int py, int pz, ScanBudget budget) {
        int ix = px - this.origin.getX() - this.minX + 1;
        int iy = py - this.origin.getY() - this.minY + 1;
        int iz = pz - this.origin.getZ() - this.minZ + 1;
        if (ix < 0 || iy < 0 || iz < 0 || ix >= this.memoSizeX || iy >= this.memoSizeY || iz >= this.memoSizeZ) {
            this.worldReads++;
            budget.useRead();
            return read(px, py, pz);
        }
        long index = ((long) ix * this.memoSizeY + iy) * this.memoSizeZ + iz;
        int word = (int) (index >>> 4);
        int shift = (int) (index & 15) << 2;
        int known = (int) (this.memo[word] >>> shift) & 15;
        if (known != UNKNOWN) {
            return known;
        }
        this.worldReads++;
        budget.useRead();
        int value = read(px, py, pz);
        this.memo[word] |= (long) value << shift;
        return value;
    }

    @Nullable
    private ChunkAccess chunkAt(int chunkX, int chunkZ) {
        if (chunkX != this.cachedChunkX || chunkZ != this.cachedChunkZ) {
            this.cachedChunkX = chunkX;
            this.cachedChunkZ = chunkZ;
            // Never loads or generates a chunk.
            this.cachedChunk = this.level.getChunk(chunkX, chunkZ, ChunkStatus.FULL, false);
        }
        return this.cachedChunk;
    }

    private int read(int px, int py, int pz) {
        if (this.level.isOutsideBuildHeight(py)) {
            return OTHER;
        }
        ChunkAccess chunk = chunkAt(px >> 4, pz >> 4);
        if (chunk == null) {
            return OTHER;
        }
        // Straight from the chunk section: no position object, and empty sections answer at once.
        LevelChunkSection section = chunk.getSection(chunk.getSectionIndex(py));
        if (section.hasOnlyAir()) {
            return FREE;
        }
        BlockState state = section.getBlockState(px & 15, py & 15, pz & 15);
        if (BeamRules.isEmpty(state) || state.is(ModBlocks.LIGHT.get())) {
            return FREE;
        }
        if (state.isAir()) {
            // Something another mod calls air: the beam passes it, and no light goes there.
            return OTHER;
        }
        BlockState block = BeamRules.withoutFluid(state);
        if (block == null) {
            return OTHER;
        }
        return BeamRules.stopsBeam(block, this.level, this.cursor.set(px, py, pz)) ? OPAQUE : CLEAR;
    }
}
