package com.poweredlights.light;

import com.poweredlights.block.entity.LightField;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import it.unimi.dsi.fastutil.objects.Object2IntMaps;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import java.util.ArrayDeque;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

/**
 * One rebuild of a light source's light: work out the new positions and their levels, then turn
 * the old ones into them by removing, adding and changing only what differs. Both halves stop when the tick's
 * {@link ScanBudget} runs out and resume on the next call.
 */
public final class LightJob {
    @Nullable
    private final BeamScan scan;
    private final Block lightBlock;
    private final boolean keepPositions;
    @Nullable
    private ArrayDeque<BlockPos> removals;
    @Nullable
    private ArrayDeque<BlockPos> additions;
    private Object2IntMap<BlockPos> target = Object2IntMaps.emptyMap();

    private LightJob(@Nullable BeamScan scan, Block lightBlock, boolean keepPositions) {
        this.scan = scan;
        this.lightBlock = lightBlock;
        this.keepPositions = keepPositions;
    }

    /** Light the positions {@code scan} finds, with {@code lightBlock}. */
    public static LightJob light(BeamScan scan, Block lightBlock) {
        return new LightJob(scan, lightBlock, false);
    }

    /** Remove all of the source's light. */
    public static LightJob dark(Block lightBlock) {
        return new LightJob(null, lightBlock, false);
    }

    /** Keep the same positions but change what lights them, without working the positions out again. */
    public static LightJob relight(Block lightBlock) {
        return new LightJob(null, lightBlock, true);
    }

    /** Does as much as the budget allows. Returns true when the rebuild is complete. */
    public boolean advance(Level level, BlockPos owner, LightField field, ScanBudget budget) {
        if (this.removals == null) {
            if (this.scan != null && !this.scan.advance(budget)) {
                return false;
            }
            this.target = this.scan != null ? this.scan.result()
                    : this.keepPositions ? new Object2IntOpenHashMap<>(field.levels()) : Object2IntMaps.emptyMap();
            this.removals = new ArrayDeque<>();
            for (BlockPos current : field.positions()) {
                if (!this.target.containsKey(current)) {
                    this.removals.add(current);
                }
            }
            // Every wanted position, not only the new ones: a light block destroyed from outside (an
            // explosion, a piston) is still on the source's books and has to be put back. Adding to
            // a position that is already lit as wanted costs a look and changes nothing.
            this.additions = new ArrayDeque<>(this.target.keySet());
            if (field.lightBlock() != this.lightBlock) {
                // Changing brightness: until this job completes the field is a mixture, so a job
                // dropped half-way must be seen as unfinished by whatever comes next.
                field.setLightBlock(null);
            }
        }
        while (!this.removals.isEmpty()) {
            if (!budget.hasChanges()) {
                return false;
            }
            if (field.remove(level, owner, this.removals.poll())) {
                budget.useChange();
            }
        }
        while (!this.additions.isEmpty()) {
            if (!budget.hasChanges()) {
                return false;
            }
            BlockPos light = this.additions.poll();
            if (field.add(level, owner, light, this.lightBlock, this.target.getInt(light))) {
                budget.useChange();
            }
        }
        field.setLightBlock(this.lightBlock);
        return true;
    }
}
