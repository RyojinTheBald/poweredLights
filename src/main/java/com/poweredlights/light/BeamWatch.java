package com.poweredlights.light;

import com.poweredlights.block.entity.LightField;
import com.poweredlights.registry.ModBlocks;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Which lit lamps have a beam passing through which chunks, so that a block changing anywhere in a
 * beam, not only beside the light it has already placed, makes the lamp work its light out again.
 * Only a change the lamp can see counts: one inside the cone but behind a wall changes nothing the
 * beam lights. How often the lamp then rebuilds is up to {@link LightDriver}. Server thread only.
 */
public final class BeamWatch {
    private static final Map<Level, BeamWatch> BY_LEVEL = new WeakHashMap<>();

    private final Map<BlockPos, Watch> byLamp = new HashMap<>();
    private final Long2ObjectMap<List<Watch>> byChunk = new Long2ObjectOpenHashMap<>();
    private final SightLine sight = new SightLine();
    private final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();

    private record Watch(BlockPos lamp, BlockEntity blockEntity, LightField field, BeamVolume volume, LongSet chunks) {
    }

    private BeamWatch() {
    }

    /**
     * Says what a lamp's beam now is, replacing whatever was watched for it before.
     *
     * @param volume the beam, or null if the lamp is dark
     */
    public static void set(Level level, BlockPos lamp, BlockEntity blockEntity, LightField field, @Nullable BeamVolume volume) {
        BeamWatch watch = volume == null ? BY_LEVEL.get(level) : BY_LEVEL.computeIfAbsent(level, key -> new BeamWatch());
        if (watch == null) {
            return;
        }
        watch.drop(watch.byLamp.get(lamp));
        if (volume != null) {
            watch.add(new Watch(lamp.immutable(), blockEntity, field, volume, volume.chunks()));
        }
    }

    /** Stops watching for a lamp that has gone. */
    public static void stop(Level level, BlockPos lamp) {
        set(level, lamp, null, null, null);
    }

    /** Drops everything watched in a level, as happens when it is unloaded. */
    public static void forget(Level level) {
        BY_LEVEL.remove(level);
    }

    /** Whether a lamp at this position has a beam being watched; for tests. */
    public static boolean isWatching(Level level, BlockPos lamp) {
        BeamWatch watch = BY_LEVEL.get(level);
        return watch != null && watch.byLamp.containsKey(lamp);
    }

    /** A block changed: every lamp whose beam it lies in is asked to look again. */
    public static void blockChanged(Level level, BlockPos pos) {
        if (BY_LEVEL.isEmpty()) {
            return;
        }
        BeamWatch watch = BY_LEVEL.get(level);
        List<Watch> here = watch == null ? null : watch.byChunk.get(ChunkPos.asLong(pos));
        if (here == null) {
            return;
        }
        List<Watch> gone = null;
        for (Watch lamp : here) {
            if (lamp.blockEntity().isRemoved()) {
                // Unloaded with its chunk, or removed by a route that told nobody.
                if (gone == null) {
                    gone = new ArrayList<>();
                }
                gone.add(lamp);
            } else if (!lamp.field().isRebuildAsked() && !lamp.field().isUpdating() && !pos.equals(lamp.lamp())
                    && lamp.volume().mayAffect(pos) && watch.inSight(level, lamp.lamp(), pos)) {
                lamp.field().askForRebuild();
            }
        }
        if (gone != null) {
            gone.forEach(watch::drop);
        }
    }

    /** Whether light from the lamp gets as far as a position, whatever is at the position itself. */
    private boolean inSight(Level level, BlockPos lamp, BlockPos pos) {
        return this.sight.isClear(lamp.getX(), lamp.getY(), lamp.getZ(), pos.getX(), pos.getY(), pos.getZ(), (x, y, z) -> {
            this.cursor.set(x, y, z);
            if (!level.isLoaded(this.cursor)) {
                return true;
            }
            BlockState state = level.getBlockState(this.cursor);
            if (state.isAir() || state.is(ModBlocks.LIGHT.get())) {
                return false;
            }
            BlockState block = BeamRules.withoutFluid(state);
            return block != null && BeamRules.stopsBeam(block, level, this.cursor);
        });
    }

    private void add(Watch lamp) {
        this.byLamp.put(lamp.lamp(), lamp);
        lamp.chunks().forEach(chunk -> this.byChunk.computeIfAbsent(chunk, key -> new ArrayList<>()).add(lamp));
    }

    private void drop(@Nullable Watch lamp) {
        if (lamp == null || !this.byLamp.remove(lamp.lamp(), lamp)) {
            return;
        }
        lamp.chunks().forEach(chunk -> {
            List<Watch> there = this.byChunk.get(chunk);
            if (there != null) {
                there.remove(lamp);
                if (there.isEmpty()) {
                    this.byChunk.remove(chunk);
                }
            }
        });
    }
}
