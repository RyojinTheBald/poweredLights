package com.poweredlights.compat.powergrid;

import com.poweredlights.block.LampBlock;
import com.poweredlights.power.TerminalLayout;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import javax.annotation.Nullable;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.patryk3211.powergrid.electricity.base.IDecoratedTerminal;
import org.patryk3211.powergrid.electricity.base.ITerminalPlacement;
import org.patryk3211.powergrid.electricity.base.TerminalBoundingBox;

/** Power Grid terminal boxes for each lamp block state, built from the shared {@link TerminalLayout}. */
final class PgTerminals {
    private static final Map<BlockState, TerminalBoundingBox[]> CACHE = new ConcurrentHashMap<>();

    private PgTerminals() {
    }

    @Nullable
    static ITerminalPlacement terminal(BlockState state, int index) {
        if (index < 0 || index > 1 || !(state.getBlock() instanceof LampBlock)) {
            return null;
        }
        return CACHE.computeIfAbsent(state, PgTerminals::build)[index];
    }

    private static TerminalBoundingBox[] build(BlockState state) {
        LampBlock lamp = (LampBlock) state.getBlock();
        Vec3[] centres = TerminalLayout.terminals(lamp.family(), lamp.facing(state), lamp.turned(state));
        TerminalBoundingBox[] boxes = new TerminalBoundingBox[centres.length];
        for (int i = 0; i < centres.length; i++) {
            // The clickable box is the same one the block outline contains. Wires attach at the stud
            // itself (withOrigin takes pixels), not at the centre of the larger, clamped box.
            boxes[i] = new TerminalBoundingBox(IDecoratedTerminal.CONNECTOR, TerminalLayout.box(centres[i]))
                    .withOrigin(centres[i].scale(16.0));
        }
        return boxes;
    }
}
