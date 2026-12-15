package com.poweredlights.block;

import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * How a lamp model sits in the world. Every lamp is modelled the same way round: fixed to a surface
 * above it (model +Y), looking down (model -Y), with its two terminals side by side along model X.
 * A frame says which world directions those three model axes point in for a mounted lamp.
 *
 * <p>Everything that depends on how a lamp is mounted is worked out from this one description: its
 * outline, where its terminals are, which way its beam points, and how its model is turned.
 *
 * @param x the world direction of model +X
 * @param y the world direction of model +Y, towards the surface the lamp is fixed to
 * @param z the world direction of model +Z
 */
public record MountFrame(Vec3 x, Vec3 y, Vec3 z) {
    private static final Vec3 BLOCK_CENTRE = new Vec3(0.5, 0.5, 0.5);
    private static final double PX = 1.0 / 16.0;

    /**
     * A lamp fixed to the surface behind the way it faces. Its head leans (model -Z) upwards on a
     * wall and northwards on a floor or ceiling.
     */
    public static MountFrame facing(Direction facing) {
        Vec3 towardsSurface = normal(facing).scale(-1.0);
        Vec3 lean = facing.getAxis().isHorizontal() ? new Vec3(0, 1, 0) : new Vec3(0, 0, -1);
        Vec3 modelZ = lean.scale(-1.0);
        return new MountFrame(towardsSurface.cross(modelZ), towardsSurface, modelZ);
    }

    /** A lamp hanging from a ceiling whose length (model +Z) runs in a horizontal direction. */
    public static MountFrame hangingAlong(Direction runs) {
        Vec3 up = new Vec3(0, 1, 0);
        Vec3 along = normal(runs);
        return new MountFrame(up.cross(along), up, along);
    }

    public static Vec3 normal(Direction direction) {
        return new Vec3(direction.getStepX(), direction.getStepY(), direction.getStepZ());
    }

    /** The way the lamp looks when it is not aimed anywhere. */
    public Vec3 out() {
        return this.y.scale(-1.0);
    }

    /** The way the head swings for a positive tilt with no pan. */
    public Vec3 lean() {
        return this.z.scale(-1.0);
    }

    /** A model direction as a world direction. */
    public Vec3 toWorld(double modelX, double modelY, double modelZ) {
        return this.x.scale(modelX).add(this.y.scale(modelY)).add(this.z.scale(modelZ));
    }

    /**
     * A point of the model as a position inside the lamp's block (0..1 on each axis).
     *
     * @param fromAxisX pixels from the mount axis along model X
     * @param height pixels up the model, 16 being the mounting surface
     * @param fromAxisZ pixels from the mount axis along model Z
     */
    public Vec3 place(double fromAxisX, double height, double fromAxisZ) {
        return BLOCK_CENTRE.add(toWorld(fromAxisX * PX, (height - 8.0) * PX, fromAxisZ * PX));
    }

    /** A box of the model, given by two opposite corners as for {@link #place}, as a box inside the block. */
    public AABB placeBox(double x0, double y0, double z0, double x1, double y1, double z1) {
        return new AABB(place(x0, y0, z0), place(x1, y1, z1));
    }
}
