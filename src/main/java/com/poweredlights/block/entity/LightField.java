package com.poweredlights.block.entity;

import com.poweredlights.block.BeamLightBlock;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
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
 * The invisible light blocks one light source has placed, and who else shares them.
 *
 * <p>Beams overlap, so a light block can have several owners and is only removed with its last
 * one: switching one lamp off never darkens what another still lights. Ownership is kept in memory
 * per level; a lamp saves its own positions and claims them again when it loads.
 */
public final class LightField {
    private static final String LIGHTS_KEY = "Lights";
    /** Light position -> the positions of the sources lighting it, per level. Server thread only. */
    private static final Map<Level, Map<BlockPos, Set<BlockPos>>> OWNERS = new WeakHashMap<>();

    private final Set<BlockPos> active = new HashSet<>();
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
        Map<BlockPos, Set<BlockPos>> owners = OWNERS.get(level);
        if (owners == null) {
            return Set.of();
        }
        Set<BlockPos> result = owners.get(light);
        return result == null ? Set.of() : Set.copyOf(result);
    }

    private static Map<BlockPos, Set<BlockPos>> owners(Level level) {
        return OWNERS.computeIfAbsent(level, key -> new HashMap<>());
    }

    /** Registers the positions restored from save data as owned by {@code owner}. */
    public void reclaim(Level level, BlockPos owner) {
        Map<BlockPos, Set<BlockPos>> owners = owners(level);
        for (BlockPos light : this.active) {
            owners.computeIfAbsent(light, key -> new HashSet<>()).add(owner);
        }
    }

    /** The positions this source currently lights. */
    public Set<BlockPos> positions() {
        return Collections.unmodifiableSet(this.active);
    }

    /** The kind of light block this source last finished placing; null before its first rebuild. */
    @Nullable
    public Block lightBlock() {
        return this.lightBlock;
    }

    public void setLightBlock(Block lightBlock) {
        this.lightBlock = lightBlock;
    }

    /** How many light blocks this source has placed or removed in the world; for tests. */
    public int changeCount() {
        return this.changes;
    }

    /**
     * Lights one position if it is free, or already lit by another source.
     *
     * @return true if a block was placed or replaced in the world
     */
    public boolean add(Level level, BlockPos owner, BlockPos light, Block lightBlock) {
        Map<BlockPos, Set<BlockPos>> owners = owners(level);
        BlockPos key = light.immutable();
        boolean changed = false;
        this.updating = true;
        try {
            BlockState state = level.getBlockState(key);
            if (state.isAir()) {
                level.setBlock(key, lightBlock.defaultBlockState(), Block.UPDATE_CLIENTS);
                changed = true;
            } else if (!(state.getBlock() instanceof BeamLightBlock)) {
                return false;
            } else if (!state.is(lightBlock) && soleOwner(owners.get(key), owner)) {
                // A light of the other brightness that is nobody else's: take it over.
                level.setBlock(key, lightBlock.defaultBlockState(), Block.UPDATE_CLIENTS);
                changed = true;
            }
            owners.computeIfAbsent(key, k -> new HashSet<>()).add(owner);
            this.active.add(key);
        } finally {
            this.updating = false;
        }
        if (changed) {
            this.changes++;
        }
        return changed;
    }

    private static boolean soleOwner(@Nullable Set<BlockPos> sharedWith, BlockPos owner) {
        return sharedWith == null || sharedWith.isEmpty() || (sharedWith.size() == 1 && sharedWith.contains(owner));
    }

    /**
     * Gives up one position; the light block goes if nobody else owns it.
     *
     * @return true if a block was removed from the world
     */
    public boolean remove(Level level, BlockPos owner, BlockPos light) {
        Map<BlockPos, Set<BlockPos>> owners = owners(level);
        boolean changed = false;
        this.updating = true;
        try {
            Set<BlockPos> sharedWith = owners.get(light);
            if (sharedWith != null) {
                sharedWith.remove(owner);
                if (sharedWith.isEmpty()) {
                    owners.remove(light);
                }
            }
            if (!owners.containsKey(light) && level.getBlockState(light).getBlock() instanceof BeamLightBlock) {
                level.setBlock(light, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                changed = true;
            }
            this.active.remove(light);
        } finally {
            this.updating = false;
        }
        if (changed) {
            this.changes++;
        }
        return changed;
    }

    /** Lights every given position at once. Rebuilds go through LightJob instead, a slice per tick. */
    public void place(Level level, BlockPos owner, Iterable<BlockPos> positions, Block lightBlock) {
        for (BlockPos light : positions) {
            add(level, owner, light, lightBlock);
        }
        this.lightBlock = lightBlock;
    }

    /** Gives up every position at once; light blocks nobody else owns are removed. */
    public void removeAll(Level level, BlockPos owner) {
        for (BlockPos light : List.copyOf(this.active)) {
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
        this.active.removeIf(light -> light.distSqr(owner) > rangeSq);
    }

    /** Takes over the positions of the light field this one replaces at the same block position. */
    public void adopt(LightField previous) {
        this.active.addAll(previous.active);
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

    /** Returns whether a recalculation was requested, and clears the request. */
    public boolean takeRebuildRequest() {
        boolean requested = this.rebuildAsked;
        this.rebuildAsked = false;
        return requested;
    }

    /** The lamp's light positions, packed one to a long, under a single key. */
    public void save(CompoundTag tag) {
        tag.putLongArray(LIGHTS_KEY, this.active.stream().mapToLong(BlockPos::asLong).toArray());
    }

    public void load(CompoundTag tag) {
        this.active.clear();
        for (long packed : tag.getLongArray(LIGHTS_KEY)) {
            this.active.add(BlockPos.of(packed));
        }
    }
}
