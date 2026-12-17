package com.poweredlights.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.poweredlights.ClientConfig;
import com.poweredlights.block.LampBlock;
import com.poweredlights.block.LampFamily;
import com.poweredlights.block.entity.LampHost;
import com.poweredlights.block.MountFrame;
import com.poweredlights.light.BeamRules;
import com.poweredlights.light.BeamShape;
import com.poweredlights.registry.ModBlocks;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

/**
 * The beam drawn from a lit floodlight or spotlight: two faint cones, one inside the
 * other, fading out along their length. It shows where the lamp points; the light itself comes
 * from the light blocks the server places.
 */
public final class LampBeams {
    private static final int SEGMENTS = 16;
    /** How often, in game ticks, a beam looks for something in its way. */
    private static final int LOOK_EVERY_TICKS = 5;
    private static final double LOOK_STEP = 0.25;
    /** How wide the bright inner cone is, as a share of the whole beam. */
    private static final double CORE_WIDTH = 0.45;
    /** Beams of lamps further from the camera than this are not drawn, in blocks. */
    private static final double DRAW_WITHIN = 112.0;
    /** Warm white. */
    private static final float RED = 1.0F;
    private static final float GREEN = 0.94F;
    private static final float BLUE = 0.74F;

    /** The last clear length worked out for each lamp, and when. */
    private static final Map<BlockEntity, Reach> REACH = new WeakHashMap<>();

    private LampBeams() {
    }

    private record Reach(double length, long gameTime, Vec3 direction) {
    }

    /** The lamps to draw beams for, refreshed every client tick. */
    private static List<BlockEntity> lamps = List.of();

    static void setLamps(List<BlockEntity> present) {
        lamps = present;
    }

    /**
     * Draws every beam in view. Called once a frame after the world's blocks are all drawn, not from
     * the lamps' own renderers: those stop running when a lamp is hidden or off screen, and a beam
     * is usually visible long after its lamp is not.
     */
    public static void renderAll(RenderLevelStageEvent event) {
        Minecraft minecraft = Minecraft.getInstance();
        float opacity = (float) ClientConfig.beamOpacity();
        if (lamps.isEmpty() || minecraft.level == null || !ClientConfig.beamEnabled() || opacity <= 0.0F) {
            return;
        }
        Vec3 camera = event.getCamera().getPosition();
        Frustum frustum = event.getFrustum();
        MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
        BeamBlend blend = ClientConfig.beamBlend();
        RenderType renderType = BeamRenderTypes.of(blend);
        // Lightening compares colours, so the strength goes into the colour itself.
        boolean strengthInColour = blend == BeamBlend.LIGHTEN;
        VertexConsumer buffer = null;
        Matrix4f pose = new PoseStack().last().pose();
        for (BlockEntity lamp : lamps) {
            if (lamp.isRemoved() || lamp.getLevel() != minecraft.level
                    || lamp.getBlockPos().distToCenterSqr(camera) > DRAW_WITHIN * DRAW_WITHIN) {
                continue;
            }
            BeamShape beam = shapeFor(lamp);
            if (beam == null) {
                continue;
            }
            Vec3 end = beam.lens().add(beam.direction().scale(beam.length()));
            if (!frustum.isVisible(new AABB(beam.lens(), end).inflate(beam.radiusAt(beam.length())))) {
                continue;
            }
            if (buffer == null) {
                buffer = buffers.getBuffer(renderType);
            }
            Vec3[][] rings = ringsFor(lamp, beam);
            float strength = opacity * power(lamp);
            cone(rings[0], rings[1], strength * 0.45F, camera, pose, buffer, strengthInColour);
            cone(rings[2], rings[3], strength, camera, pose, buffer, strengthInColour);
        }
        if (buffer != null) {
            buffers.endBatch(renderType);
        }
    }

    /** How much of its full brightness a lamp has, 0 to 1. */
    public static float power(BlockEntity blockEntity) {
        BlockState state = blockEntity.getBlockState();
        return state.getBlock() instanceof LampBlock lamp ? lamp.brightness(state) / 15.0F : 0.0F;
    }

    /** The beam of this lamp as it should be drawn now, or null if it has none. */
    @Nullable
    public static BeamShape shapeFor(BlockEntity blockEntity) {
        BeamShape reach = reachFor(blockEntity);
        if (reach == null) {
            return null;
        }
        boolean spotlight = blockEntity.getBlockState().getBlock() instanceof LampBlock lamp
                && lamp.family() == LampFamily.SPOTLIGHT;
        double length = Math.min(reach.length(), ClientConfig.beamLength(spotlight));
        if (length < 0.5) {
            return null;
        }
        return new BeamShape(reach.lens(), reach.direction(), reach.lensRadius(), reach.halfAngle(), length);
    }

    /**
     * The beam of a lit floodlight or spotlight as far as its centre line gets before something
     * stops it, up to the lamp's range; null for any other lamp.
     */
    @Nullable
    public static BeamShape reachFor(BlockEntity blockEntity) {
        BlockState state = blockEntity.getBlockState();
        Level level = blockEntity.getLevel();
        if (level == null || !(state.getBlock() instanceof LampBlock lamp) || !lamp.family().aimable()
                || !lamp.isLit(state) || !(blockEntity instanceof LampHost host)) {
            return null;
        }
        boolean spotlight = lamp.family() == LampFamily.SPOTLIGHT;
        Vec3 direction = host.logic().beamDirection(state, lamp);
        Vec3 lens = BeamShape.lens(Vec3.atCenterOf(blockEntity.getBlockPos()), MountFrame.normal(lamp.facing(state)),
                direction, (spotlight ? 6.0 : 4.5) / 16.0);
        return new BeamShape(lens, direction, (spotlight ? 2.0 : 3.0) / 16.0, lamp.family().halfAngle(),
                clearLength(blockEntity, level, lens, direction));
    }

    private static double clearLength(BlockEntity blockEntity, Level level, Vec3 lens, Vec3 direction) {
        Reach known = REACH.get(blockEntity);
        long now = level.getGameTime();
        if (known != null && Math.abs(now - known.gameTime()) < LOOK_EVERY_TICKS && known.direction().equals(direction)) {
            return known.length();
        }
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        BlockPos own = blockEntity.getBlockPos();
        double length = BeamShape.clearLength(LampFamily.FLOODLIGHT.range(), LOOK_STEP, distance -> {
            Vec3 point = lens.add(direction.scale(distance));
            cursor.set(point.x, point.y, point.z);
            if (cursor.equals(own)) {
                return false;
            }
            BlockState there = level.getBlockState(cursor);
            if (there.isAir() || there.is(ModBlocks.LIGHT.get())) {
                return false;
            }
            BlockState block = BeamRules.withoutFluid(there);
            return block != null && BeamRules.stopsBeam(block, level, cursor);
        });
        REACH.put(blockEntity, new Reach(length, now, direction));
        return length;
    }

    /** The corner points of a lamp's two cones, kept until its beam changes shape. */
    private record Cones(BeamShape beam, Vec3[][] rings) {
    }

    private static final Map<BlockEntity, Cones> CONES = new WeakHashMap<>();

    private static Vec3[][] ringsFor(BlockEntity lamp, BeamShape beam) {
        Cones known = CONES.get(lamp);
        if (known != null && known.beam().equals(beam)) {
            return known.rings();
        }
        BeamShape core = new BeamShape(beam.lens(), beam.direction(), beam.lensRadius() * CORE_WIDTH,
                Math.atan(Math.tan(beam.halfAngle()) * CORE_WIDTH), beam.length());
        Vec3[][] rings = {beam.ring(0.0, SEGMENTS), beam.ring(beam.length(), SEGMENTS),
                core.ring(0.0, SEGMENTS), core.ring(core.length(), SEGMENTS)};
        CONES.put(lamp, new Cones(beam, rings));
        return rings;
    }

    /** One cone surface, drawn from both sides so it shows from inside the beam as well as outside. */
    private static void cone(Vec3[] near, Vec3[] far, float alpha, Vec3 corner, Matrix4f pose, VertexConsumer buffer,
            boolean strengthInColour) {
        for (int i = 0; i < SEGMENTS; i++) {
            int next = (i + 1) % SEGMENTS;
            triangle(buffer, pose, corner, strengthInColour, near[i], alpha, far[i], 0.0F, far[next], 0.0F);
            triangle(buffer, pose, corner, strengthInColour, near[i], alpha, far[next], 0.0F, near[next], alpha);
            triangle(buffer, pose, corner, strengthInColour, near[i], alpha, far[next], 0.0F, far[i], 0.0F);
            triangle(buffer, pose, corner, strengthInColour, near[i], alpha, near[next], alpha, far[next], 0.0F);
        }
    }

    private static void triangle(VertexConsumer buffer, Matrix4f pose, Vec3 corner, boolean strengthInColour, Vec3 a,
            float alphaA, Vec3 b, float alphaB, Vec3 c, float alphaC) {
        vertex(buffer, pose, corner, a, alphaA, strengthInColour);
        vertex(buffer, pose, corner, b, alphaB, strengthInColour);
        vertex(buffer, pose, corner, c, alphaC, strengthInColour);
    }

    private static void vertex(VertexConsumer buffer, Matrix4f pose, Vec3 corner, Vec3 point, float alpha,
            boolean strengthInColour) {
        VertexConsumer vertex = buffer.addVertex(pose, (float) (point.x - corner.x), (float) (point.y - corner.y),
                (float) (point.z - corner.z));
        if (strengthInColour) {
            vertex.setColor(RED * alpha, GREEN * alpha, BLUE * alpha, 1.0F);
        } else {
            vertex.setColor(RED, GREEN, BLUE, alpha);
        }
    }
}
