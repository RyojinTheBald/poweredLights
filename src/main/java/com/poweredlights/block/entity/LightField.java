package com.poweredlights.block.entity;

import com.poweredlights.block.BeamLightBlock;
import com.poweredlights.light.BeamRules;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import it.unimi.dsi.fastutil.objects.Object2IntMaps;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The invisible light blocks one light source has placed, how bright it wants each, and who else
 * shares them.
 *
 * <p>Beams overlap, so a light block can have several owners. It shows the brightest level any of
 * them wants and is only removed with its last one: switching one lamp off never darkens what
 * another still lights. Ownership is kept in memory per level; a lamp saves its own positions and
 * levels and claims them again when it loads.
 */
public final class LightField {
    private static final String LIGHTS_KEY = "Lights";
    private static final String LEVELS_KEY = "Levels";
    private static final int FULL = 15;

    /** Light position -> the sources lighting it and the level each wants, per level. Server thread only. */
    private static final Map<Level, Map<BlockPos, Object2IntMap<BlockPos>>> OWNERS = new WeakHashMap<>();

    private final Object2IntOpenHashMap<BlockPos> active = new Object2IntOpenHashMap<>();
    private boolean updating;
    private boolean rebuildAsked;
    @Nullable
    private Block lightBlock;
    private int changes;

    /** Drops all in-memory ownership for a level, as happens when it is unloaded. */
    public static void forget(Level level) {
        OWNERS.remove(level);
    }

    public static Set<BlockPos> ownersOf(Level level, BlockPos light) {
        Map<BlockPos, Object2IntMap<BlockPos>> owners = OWNERS.get(level);
        if (owners == null) {
            return Set.of();
        }
        Object2IntMap<BlockPos> result = owners.get(light);
        return result == null ? Set.of() : Set.copyOf(result.keySet());
    }

    private static Map<BlockPos, Object2IntMap<BlockPos>> owners(Level level) {
        return OWNERS.computeIfAbsent(level, key -> new HashMap<>());
    }

    private static int brightest(Object2IntMap<BlockPos> wanted) {
        int brightest = 0;
        for (int level : wanted.values()) {
            brightest = Math.max(brightest, level);
        }
        return brightest;
    }

    /** Registers the positions restored from save data as owned by {@code owner}. */
    public void reclaim(Level level, BlockPos owner) {
        Map<BlockPos, Object2IntMap<BlockPos>> owners = owners(level);
        for (Object2IntMap.Entry<BlockPos> light : this.active.object2IntEntrySet()) {
            owners.computeIfAbsent(light.getKey(), key -> new Object2IntOpenHashMap<>()).put(owner, light.getIntValue());
        }
    }

    /** The positions this source currently lights. */
    public Set<BlockPos> positions() {
        return Collections.unmodifiableSet(this.active.keySet());
    }

    /** The positions this source currently lights, each with the level it wants there. */
    public Object2IntMap<BlockPos> levels() {
        return Object2IntMaps.unmodifiable(this.active);
    }

    /** The kind of light block this source last finished placing; null before its first rebuild. */
    @Nullable
    public Block lightBlock() {
        return this.lightBlock;
    }

    public void setLightBlock(Block lightBlock) {
        this.lightBlock = lightBlock;
    }

    /** How many light blocks this source has placed, changed or removed in the world; for tests. */
    public int changeCount() {
        return this.changes;
    }

    /**
     * Lights one position at {@code brightness} if it is free, or already lit by another source; the
     * block there ends up as bright as its brightest owner wants.
     *
     * @return true if a block was placed or changed in the world
     */
    public boolean add(Level level, BlockPos owner, BlockPos light, Block lightBlock, int brightness) {
        Map<BlockPos, Object2IntMap<BlockPos>> owners = owners(level);
        BlockPos key = light.immutable();
        boolean changed = false;
        this.updating = true;
        try {
            BlockState state = level.getBlockState(key);
            boolean empty = BeamRules.isEmpty(state);
            if (!empty && !(state.getBlock() instanceof BeamLightBlock)) {
                return false;
            }
            Object2IntMap<BlockPos> sharedWith = owners.computeIfAbsent(key, k -> new Object2IntOpenHashMap<>());
            sharedWith.put(owner, brightness);
            this.active.put(key, brightness);
            // A light of another kind that somebody else also owns is left as that kind.
            Block kind = empty || sharedWith.size() == 1 ? lightBlock : state.getBlock();
            BlockState wanted = BeamLightBlock.at(kind, brightest(sharedWith));
            if (state != wanted) {
                level.setBlock(key, wanted, Block.UPDATE_CLIENTS);
                changed = true;
            }
        } finally {
            this.updating = false;
        }
        if (changed) {
            this.changes++;
        }
        return changed;
    }

    /**
     * Gives up one position. The light block goes if nobody else owns it, and otherwise drops to
     * what the brightest remaining owner wants.
     *
     * @return true if a block was removed or changed in the world
     */
    public boolean remove(Level level, BlockPos owner, BlockPos light) {
        Map<BlockPos, Object2IntMap<BlockPos>> owners = owners(level);
        boolean changed = false;
        this.updating = true;
        try {
            Object2IntMap<BlockPos> sharedWith = owners.get(light);
            if (sharedWith != null) {
                sharedWith.removeInt(owner);
                if (sharedWith.isEmpty()) {
                    owners.remove(light);
                    sharedWith = null;
                }
            }
            BlockState state = level.getBlockState(light);
            if (state.getBlock() instanceof BeamLightBlock) {
                BlockState wanted = sharedWith == null ? Blocks.AIR.defaultBlockState()
                        : BeamLightBlock.at(state.getBlock(), brightest(sharedWith));
                if (state != wanted) {
                    level.setBlock(light, wanted, Block.UPDATE_CLIENTS);
                    changed = true;
                }
            }
            this.active.removeInt(light);
        } finally {
            this.updating = false;
        }
        if (changed) {
            this.changes++;
        }
        return changed;
    }

    /** Gives up every position at once; light blocks nobody else owns are removed. */
    public void removeAll(Level level, BlockPos owner) {
        for (BlockPos light : List.copyOf(this.active.keySet())) {
            remove(level, owner, light);
        }
        this.active.clear();
    }

    /**
     * Forgets saved positions that cannot belong to a source at {@code owner}. Save data can arrive
     * from somewhere else entirely (a Create contraption, a structure, /clone); following it would
     * load far-away chunks only to find nothing there.
     */
    public void discardFartherThan(BlockPos owner, int range) {
        long rangeSq = (long) range * range;
        this.active.keySet().removeIf(light -> light.distSqr(owner) > rangeSq);
    }

    /** Takes over the positions of the light field this one replaces at the same block position. */
    public void adopt(LightField previous) {
        this.active.putAll(previous.active);
    }

    public boolean isEmpty() {
        return this.active.isEmpty();
    }

    public boolean isUpdating() {
        return this.updating;
    }

    public void askForRebuild() {
        this.rebuildAsked = true;
    }

    public boolean isRebuildAsked() {
        return this.rebuildAsked;
    }

    /** Returns whether a recalculation was requested, and clears the request. */
    public boolean takeRebuildRequest() {
        boolean requested = this.rebuildAsked;
        this.rebuildAsked = false;
        return requested;
    }

    /** The lamp's light positions, packed one to a long, and beside them the level wanted at each. */
    public void save(CompoundTag tag) {
        long[] positions = new long[this.active.size()];
        byte[] levels = new byte[positions.length];
        int next = 0;
        for (Object2IntMap.Entry<BlockPos> light : this.active.object2IntEntrySet()) {
            positions[next] = light.getKey().asLong();
            levels[next++] = (byte) light.getIntValue();
        }
        tag.putLongArray(LIGHTS_KEY, positions);
        tag.putByteArray(LEVELS_KEY, levels);
    }

    public void load(CompoundTag tag) {
        this.active.clear();
        long[] positions = tag.getLongArray(LIGHTS_KEY);
        byte[] levels = tag.getByteArray(LEVELS_KEY);
        for (int i = 0; i < positions.length; i++) {
            // Positions saved without levels were all lit in full.
            int level = levels.length == positions.length ? levels[i] : FULL;
            this.active.put(BlockPos.of(positions[i]), Math.max(1, Math.min(FULL, level)));
        }
    }
}
