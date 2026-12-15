package com.poweredlights.light;

import com.poweredlights.Config;
import com.poweredlights.block.entity.LightField;
import java.util.Objects;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

/**
 * Decides when a light source rebuilds its light, and runs the rebuild a slice per tick.
 *
 * <p>Each tick the source says what it wants as a <em>key</em>: any value describing its light
 * (direction, range, brightness…), or null for darkness. A rebuild starts when the key changes, or
 * when a block changed next to one of its light blocks — but:
 * <ul>
 *   <li>a change from one lit key to another (re-aiming) waits until the key has stopped changing
 *       for the settle time, so dragging a slider costs one rebuild, not one per step;</li>
 *   <li>a rebuild prompted by nearby block changes waits for the cooldown after the previous
 *       rebuild finished, so a piston or farm working inside a beam cannot make the source rebuild
 *       continuously.</li>
 * </ul>
 */
public final class LightDriver {
    private final LightField field;
    @Nullable
    private Object key;
    @Nullable
    private LightJob job;
    private boolean dirty;
    private long notBefore;
    private long lastFinish = Long.MIN_VALUE / 2;
    /** The pending rebuild was prompted by a nearby block change, not by the source itself. */
    private boolean afterCooldown;
    private int rebuilds;

    public LightDriver(LightField field) {
        this.field = field;
    }

    /** Forces a rebuild at the next opportunity, for example after loading. */
    public void invalidate() {
        this.dirty = true;
        this.afterCooldown = false;
    }

    /** Abandons any rebuild in progress. Light already placed stays recorded in the field. */
    public void cancel() {
        this.job = null;
        this.dirty = false;
    }

    public boolean isBusy() {
        return this.job != null || this.dirty;
    }

    /** How many rebuilds have been started; for tests. */
    public int rebuildCount() {
        return this.rebuilds;
    }

    /**
     * @param wanted the light the source wants now, or null for none
     * @param settleTicks how long a lit-to-lit change must stay unchanged before rebuilding
     * @param scan creates the scan for the current key; not called when {@code wanted} is null
     * @return true if any light block was placed or removed, or the job finished, this tick
     */
    public boolean tick(Level level, BlockPos owner, @Nullable Object wanted, int settleTicks,
            Supplier<BeamScan> scan, Block lightBlock) {
        long now = level.getGameTime();
        if (!Objects.equals(wanted, this.key)) {
            boolean reAim = wanted != null && this.key != null;
            this.key = wanted;
            this.job = null;
            this.dirty = true;
            this.afterCooldown = false;
            this.notBefore = reAim ? now + settleTicks : now;
        }
        if (this.field.takeRebuildRequest() && this.key != null) {
            if (!this.dirty) {
                this.afterCooldown = true;
            }
            this.dirty = true;
        }
        // The cooldown runs from the end of the last rebuild: a source whose rebuild takes longer than
        // the cooldown would otherwise start the next one the moment it finished, for ever.
        boolean cooledDown = !this.afterCooldown || now >= this.lastFinish + Config.rebuildCooldownTicks();
        if (this.dirty && this.job == null && now >= this.notBefore && cooledDown) {
            this.job = this.key == null ? LightJob.dark(lightBlock) : LightJob.light(scan.get(), lightBlock);
            this.dirty = false;
            this.afterCooldown = false;
            this.rebuilds++;
        } else if (this.job == null && !this.dirty && this.key != null && !this.field.isEmpty()
                && this.field.lightBlock() != lightBlock) {
            // Same positions, a different light block: no need to look again. (No lamp does this today.)
            this.job = LightJob.relight(lightBlock);
        }
        if (this.job == null) {
            return false;
        }
        MinecraftServer server = level.getServer();
        ScanBudget budget = server == null ? ScanBudget.unlimited()
                : ScanBudget.forTick(server, Config.maxLightReadsPerTick(), Config.maxLightChangesPerTick());
        int before = this.field.changeCount();
        if (this.job.advance(level, owner, this.field, budget)) {
            this.job = null;
            this.lastFinish = now;
            return true;
        }
        return this.field.changeCount() != before;
    }
}
