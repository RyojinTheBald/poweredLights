package com.poweredlights.light;

import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.server.MinecraftServer;

/**
 * How much beam work may still be done: world reads while scanning, and light blocks placed or
 * removed while applying the result. One budget is shared by every light source on a server each
 * tick, so many lamps rebuilding at once take longer rather than taking the tick with them.
 */
public final class ScanBudget {
    private static final Map<MinecraftServer, TickBudget> PER_SERVER = new WeakHashMap<>();

    /** The least a source gets per tick however many are queuing, so every one of them makes progress. */
    private static final long MIN_READS = 250;
    private static final long MIN_CHANGES = 10;

    private long reads;
    private long changes;
    /** For a slice: the tick's shared budget it draws from. */
    @javax.annotation.Nullable
    private final ScanBudget shared;

    private ScanBudget(long reads, long changes, @javax.annotation.Nullable ScanBudget shared) {
        this.reads = reads;
        this.changes = changes;
        this.shared = shared;
    }

    public static ScanBudget of(long reads, long changes) {
        return new ScanBudget(reads, changes, null);
    }

    public static ScanBudget unlimited() {
        return new ScanBudget(Long.MAX_VALUE, Long.MAX_VALUE, null);
    }

    /**
     * One light source's share of this tick's budget on {@code server}.
     *
     * <p>The tick's budget is divided by the number of sources that asked for a share last tick, so
     * a source with a very long rebuild (or one that never stops rebuilding) slows the others down
     * in proportion instead of shutting them out. Whatever the division gives, the total handed
     * out in a tick never exceeds the budget.
     */
    public static ScanBudget forTick(MinecraftServer server, long readsPerTick, long changesPerTick) {
        TickBudget holder = PER_SERVER.computeIfAbsent(server, key -> new TickBudget());
        if (holder.budget == null || holder.tick != server.getTickCount()) {
            holder.tick = server.getTickCount();
            holder.budget = new ScanBudget(readsPerTick, changesPerTick, null);
            holder.claimantsLastTick = holder.claimantsThisTick;
            holder.claimantsThisTick = 0;
        }
        holder.claimantsThisTick++;
        int sharers = Math.max(1, holder.claimantsLastTick);
        return new ScanBudget(Math.max(Math.min(MIN_READS, readsPerTick), readsPerTick / sharers),
                Math.max(Math.min(MIN_CHANGES, changesPerTick), changesPerTick / sharers), holder.budget);
    }

    public boolean hasReads() {
        return this.reads > 0 && (this.shared == null || this.shared.reads > 0);
    }

    public void useRead() {
        this.reads--;
        if (this.shared != null) {
            this.shared.reads--;
        }
    }

    public boolean hasChanges() {
        return this.changes > 0 && (this.shared == null || this.shared.changes > 0);
    }

    public void useChange() {
        this.changes--;
        if (this.shared != null) {
            this.shared.changes--;
        }
    }

    private static final class TickBudget {
        private int tick;
        private ScanBudget budget;
        private int claimantsThisTick;
        private int claimantsLastTick;
    }
}
