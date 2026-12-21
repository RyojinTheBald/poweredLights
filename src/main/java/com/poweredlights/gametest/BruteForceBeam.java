package com.poweredlights.gametest;

import com.poweredlights.light.BeamRules;
import com.poweredlights.light.SightLine;
import com.poweredlights.light.SurfaceLight;
import com.poweredlights.registry.ModBlocks;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * The beam rule done the slow, obvious way, as something to check {@link com.poweredlights.light.BeamScan}
 * against: every position of the cube around the lamp is tried, and the world is read afresh for
 * every question. It shares only the rule about single blocks ({@link BeamRules}) and the walk
 * along a line ({@link SightLine}) with the scan; none of its bookkeeping.
 */
public final class BruteForceBeam {
    private BruteForceBeam() {
    }

    /** Every lit position and its light level. */
    public static Map<BlockPos, Integer> lit(Level level, BlockPos lamp, Vec3 direction, int range, double halfAngle,
            SurfaceLight rule) {
        Map<BlockPos, Integer> lit = new HashMap<>();
        double cosHalfAngle = Math.cos(halfAngle);
        for (BlockPos pos : BlockPos.betweenClosed(lamp.offset(-range, -range, -range), lamp.offset(range, range, range))) {
            Vec3 offset = Vec3.atLowerCornerOf(pos.subtract(lamp));
            double distance = offset.length();
            if (distance < 1.0 || distance > range || offset.dot(direction) < cosHalfAngle * distance) {
                continue;
            }
            if (!isFree(level, pos)) {
                continue;
            }
            int brightness = brightness(level, pos, offset, distance, rule);
            if (brightness > 0 && inSight(level, lamp, pos)) {
                lit.put(pos.immutable(), brightness);
            }
        }
        return lit;
    }

    private static boolean isFree(Level level, BlockPos pos) {
        if (!level.isLoaded(pos)) {
            return false;
        }
        BlockState state = level.getBlockState(pos);
        return BeamRules.isEmpty(state) || state.is(ModBlocks.LIGHT.get());
    }

    /** Anything that is neither free nor just fluid: light can land beside it. */
    private static boolean isSurface(Level level, BlockPos pos) {
        return level.isLoaded(pos) && !level.getBlockState(pos).isAir() && !isFree(level, pos)
                && BeamRules.withoutFluid(level.getBlockState(pos)) != null;
    }

    /**
     * Full brightness on a surface the ray from the lamp meets head on, less in proportion as it
     * slants, taking the best of the surfaces beside the position.
     */
    private static int brightness(Level level, BlockPos pos, Vec3 offset, double distance, SurfaceLight rule) {
        boolean besideASurface = false;
        double towards = 0.0;
        for (Direction side : Direction.values()) {
            if (isSurface(level, pos.relative(side))) {
                besideASurface = true;
                towards = Math.max(towards, offset.x * side.getStepX() + offset.y * side.getStepY() + offset.z * side.getStepZ());
            }
        }
        if (!besideASurface) {
            return 0;
        }
        if (!rule.byAngle()) {
            return rule.brightest();
        }
        int brightness = (int) Math.round(rule.brightest() * towards / distance);
        return brightness >= rule.dimmest() ? brightness : 0;
    }

    private static boolean inSight(Level level, BlockPos lamp, BlockPos pos) {
        return new SightLine().isClear(lamp.getX(), lamp.getY(), lamp.getZ(), pos.getX(), pos.getY(), pos.getZ(),
                (x, y, z) -> {
                    BlockPos between = new BlockPos(x, y, z);
                    return isSurface(level, between) && BeamRules.stopsBeam(
                            BeamRules.withoutFluid(level.getBlockState(between)), level, between);
                });
    }
}
