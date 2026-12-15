package com.poweredlights.power;

import com.poweredlights.block.LampFamily;
import com.poweredlights.block.MountFrame;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Where the two wire terminals of a lamp are, inside its block (0..1 on each axis).
 *
 * <p>The studs are drawn in the models, outlined on the block, and offered to Power Grid and
 * Electro Energetics as attachment points; all four take their positions from here, and here they
 * come from {@link LampFamily} and the lamp's {@link MountFrame}. No type from either power mod is
 * used.
 */
public final class TerminalLayout {
    /** Edge length of the stud cubes in the models, in pixels. */
    public static final double STUD_SIZE_PX = 1.0;
    /** Edge length of the box a player clicks, in pixels. Larger than the stud so it can be hit. */
    public static final double HITBOX_SIZE_PX = 2.0;

    private static final double PX = 1.0 / 16.0;

    private TerminalLayout() {
    }

    /** The direction from the middle of the block to the surface the lamp is fixed to. */
    public static Direction mountNormal(LampFamily family, Direction facing) {
        return family.ceilingOnly() ? Direction.UP : facing.getOpposite();
    }

    /**
     * The centres of terminal 0 and terminal 1.
     *
     * @param facing the lamp's {@code facing} property
     * @param turned its {@code turned} property: the base sits a quarter turn round
     */
    public static Vec3[] terminals(LampFamily family, Direction facing, boolean turned) {
        MountFrame frame = family.frame(facing);
        double offset = family.studOffsetPx();
        double height = family.studHeightPx();
        if (turned && family.baseTurns(facing)) {
            return new Vec3[] {frame.place(0, height, offset), frame.place(0, height, -offset)};
        }
        return new Vec3[] {frame.place(offset, height, 0), frame.place(-offset, height, 0)};
    }

    /** The clickable box around a terminal, kept inside the block. */
    public static AABB box(Vec3 centre) {
        double half = HITBOX_SIZE_PX * PX / 2.0;
        return new AABB(
                clamp(centre.x - half), clamp(centre.y - half), clamp(centre.z - half),
                clamp(centre.x + half), clamp(centre.y + half), clamp(centre.z + half));
    }

    /** Both terminal boxes as an outline shape. */
    public static VoxelShape shape(LampFamily family, Direction facing, boolean turned) {
        Vec3[] terminals = terminals(family, facing, turned);
        return Shapes.or(Shapes.create(box(terminals[0])), Shapes.create(box(terminals[1])));
    }

    private static double clamp(double value) {
        return Math.max(0.0, Math.min(1.0, value));
    }
}
