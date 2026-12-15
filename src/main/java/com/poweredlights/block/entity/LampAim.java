package com.poweredlights.block.entity;

import com.poweredlights.block.MountFrame;
import java.util.Optional;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.Vec3;

/**
 * Where a floodlight's or spotlight's head points, as the two angles of its yoke.
 *
 * <p>{@code tilt} swings the head on the yoke's axle, away from straight out of the mount; at 90
 * degrees it lies along the mounting surface. {@code pan} turns the whole yoke about the way the
 * lamp faces. With no pan, tilt leans the head up on a wall and north on a floor or ceiling
 * ({@link MountFrame#lean()}); pan then carries that lean round, a quarter turn taking it to
 * {@code out x lean}.
 *
 * @param pan degrees, -179..180
 * @param tilt degrees, -90..90
 */
public record LampAim(int pan, int tilt) {
    public static final LampAim NONE = new LampAim(0, 0);

    private static final String PAN_KEY = "AimPan";
    private static final String TILT_KEY = "AimTilt";

    public LampAim {
        tilt = Math.max(-90, Math.min(90, tilt));
        pan = Math.floorMod(pan + 179, 360) - 179;
    }

    /** The way the beam points for a lamp mounted to face {@code facing}. */
    public Vec3 direction(Direction facing) {
        MountFrame frame = MountFrame.facing(facing);
        Vec3 out = frame.out();
        if (this.tilt == 0) {
            return out;
        }
        double tiltRadians = Math.toRadians(this.tilt);
        return out.scale(Math.cos(tiltRadians)).add(swing(frame).scale(Math.sin(tiltRadians))).normalize();
    }

    /** The way the head leans for a positive tilt at this pan. */
    private Vec3 swing(MountFrame frame) {
        double panRadians = Math.toRadians(this.pan);
        Vec3 lean = frame.lean();
        return lean.scale(Math.cos(panRadians)).add(frame.out().cross(lean).scale(Math.sin(panRadians)));
    }

    /**
     * The aim that points a lamp along a direction, to the nearest degree. Empty if the direction
     * goes back into the surface the lamp is mounted on, or is no direction at all.
     */
    public static Optional<LampAim> towards(Direction facing, Vec3 fromLamp) {
        if (fromLamp.lengthSqr() < 1.0e-12) {
            return Optional.empty();
        }
        MountFrame frame = MountFrame.facing(facing);
        Vec3 direction = fromLamp.normalize();
        double alongOut = direction.dot(frame.out());
        if (alongOut < -1.0e-9) {
            return Optional.empty();
        }
        double tilt = Math.toDegrees(Math.acos(Math.max(0.0, Math.min(1.0, alongOut))));
        Vec3 lean = frame.lean();
        double pan = tilt < 1.0e-6 ? 0.0
                : Math.toDegrees(Math.atan2(direction.dot(frame.out().cross(lean)), direction.dot(lean)));
        return Optional.of(new LampAim((int) Math.round(pan), (int) Math.round(tilt)));
    }

    /**
     * The aim of a lamp just placed on a floor or ceiling by someone looking in a horizontal
     * direction: straight out, with the yoke turned so that tilting leans the head the way they
     * looked. On a wall there is only one way up, so this is {@link #NONE}.
     */
    public static LampAim leaningTowards(Direction facing, Direction looking) {
        if (facing.getAxis().isHorizontal() || looking.getAxis().isVertical()) {
            return NONE;
        }
        MountFrame frame = MountFrame.facing(facing);
        Vec3 wanted = MountFrame.normal(looking);
        Vec3 lean = frame.lean();
        double pan = Math.toDegrees(Math.atan2(wanted.dot(frame.out().cross(lean)), wanted.dot(lean)));
        return new LampAim((int) Math.round(pan), 0);
    }

    /**
     * This aim swung a number of degrees towards a direction, such as the side of the lamp a player
     * clicked. Unchanged if the beam already points that way or exactly the other way; a swing that
     * would take it behind the mount stops flat against the mounting surface.
     */
    public LampAim turnedTowards(Direction facing, Vec3 towards, double degrees) {
        Vec3 beam = direction(facing);
        Vec3 across = towards.subtract(beam.scale(towards.dot(beam)));
        if (across.lengthSqr() < 1.0e-9) {
            return this;
        }
        double radians = Math.toRadians(degrees);
        Vec3 turned = beam.scale(Math.cos(radians)).add(across.normalize().scale(Math.sin(radians)));
        // A swing that would go behind the mount stops flat against it.
        Vec3 out = MountFrame.facing(facing).out();
        double forwards = turned.dot(out);
        if (forwards < 0.0) {
            Vec3 flat = turned.subtract(out.scale(forwards));
            if (flat.lengthSqr() < 1.0e-9) {
                return this;
            }
            turned = flat.normalize();
        }
        return towards(facing, turned).orElse(this);
    }

    public LampAim withPan(int newPan) {
        return new LampAim(newPan, this.tilt);
    }

    public LampAim withTilt(int newTilt) {
        return new LampAim(this.pan, newTilt);
    }

    public void save(CompoundTag tag) {
        tag.putInt(PAN_KEY, this.pan);
        tag.putInt(TILT_KEY, this.tilt);
    }

    public static Optional<LampAim> load(CompoundTag tag) {
        if (!tag.contains(PAN_KEY) || !tag.contains(TILT_KEY)) {
            return Optional.empty();
        }
        return Optional.of(new LampAim(tag.getInt(PAN_KEY), tag.getInt(TILT_KEY)));
    }
}
