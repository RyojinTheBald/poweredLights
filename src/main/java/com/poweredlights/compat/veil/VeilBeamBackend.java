package com.poweredlights.compat.veil;

import com.poweredlights.client.BeamLights;
import com.poweredlights.light.BeamShape;
import foundry.veil.api.client.render.VeilRenderSystem;
import foundry.veil.api.client.render.VeilRenderer;
import foundry.veil.api.client.render.light.data.AreaLightData;
import foundry.veil.api.client.render.light.renderer.LightRenderHandle;
import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * Veil lights for lamp beams. Loaded by name from {@link BeamLights}, and only on a client with
 * Veil installed. Written against Veil 4.5.2 using only calls that Veil 4.2 already had, because
 * other mods ship older copies of Veil.
 */
public final class VeilBeamBackend implements BeamLights.Backend {
    /** Warm white, as the drawn beam. */
    private static final int COLOUR = 0xFFF0BD;
    private static final float BRIGHTNESS = 2.0F;
    /** Half the side of the square the light leaves from, in blocks. Small, so the light is a cone. */
    private static final double EMITTER = 0.25;
    /**
     * Veil fades a light to nothing at its distance, with most of the fall early on, so the distance
     * is about twice as far as the beam gets, and never more than this.
     */
    private static final float MAX_DISTANCE = 96.0F;
    private static final float DISTANCE_MARGIN = 16.0F;
    /** Veil's edge is soft; opening it a little wider keeps the lamp's real cone fully lit. */
    private static final float ANGLE_MARGIN = 1.15F;

    private final Map<BlockEntity, Shown> lights = new IdentityHashMap<>();

    private record Shown(LightRenderHandle<AreaLightData> handle, BeamShape beam, float power, boolean shadows) {
    }

    /** Touches what this class relies on, so a Veil that has changed fails here and not mid-frame. */
    public VeilBeamBackend() throws ReflectiveOperationException {
        VeilRenderSystem.class.getMethod("renderer");
        AreaLightData.class.getMethod("getPosition");
        AreaLightData.class.getMethod("getOrientation");
        AreaLightData.class.getMethod("setSize", double.class, double.class);
        AreaLightData.class.getMethod("setAngle", float.class);
        AreaLightData.class.getMethod("setDistance", float.class);
        AreaLightData.class.getMethod("setOcclusionEnabled", boolean.class);
        LightRenderHandle.class.getMethod("markDirty");
        LightRenderHandle.class.getMethod("isValid");
    }

    @Override
    public void show(BlockEntity lamp, BeamShape beam, float power, boolean shadows) {
        Shown shown = this.lights.get(lamp);
        if (shown != null && !shown.handle().isValid()) {
            // Veil frees every light itself when the player leaves a world.
            this.lights.remove(lamp);
            shown = null;
        }
        if (shown != null && shown.beam().equals(beam) && shown.power() == power && shown.shadows() == shadows) {
            return;
        }
        LightRenderHandle<AreaLightData> handle;
        if (shown == null) {
            VeilRenderer renderer = VeilRenderSystem.renderer();
            if (renderer == null) {
                return;
            }
            AreaLightData data = new AreaLightData();
            data.setSize(EMITTER, EMITTER);
            data.setColor(COLOUR);
            handle = renderer.getLightRenderer().addLight(data);
        } else {
            handle = shown.handle();
        }
        AreaLightData data = handle.getLightData();
        Vec3 lens = beam.lens();
        Vec3 direction = beam.direction();
        data.getPosition().set(lens.x, lens.y, lens.z);
        // A Veil light shines along its own +Z; this is how Veil points one along a camera's view.
        Vector3f against = new Vector3f((float) -direction.x, (float) -direction.y, (float) -direction.z);
        Vector3f up = Math.abs(direction.y) > 0.99 ? new Vector3f(1.0F, 0.0F, 0.0F) : new Vector3f(0.0F, 1.0F, 0.0F);
        data.getOrientation().identity().lookAlong(against, up);
        data.setAngle((float) beam.halfAngle() * ANGLE_MARGIN);
        // Veil's lights go through walls unless it is asked to shade them, and its shading only
        // reaches about 32 blocks from the camera, so the light is also kept short where the beam is.
        data.setDistance(Math.min(MAX_DISTANCE, 2.0F * (float) beam.length() + DISTANCE_MARGIN));
        data.setOcclusionEnabled(shadows);
        data.setBrightness(BRIGHTNESS * power);
        handle.markDirty();
        this.lights.put(lamp, new Shown(handle, beam, power, shadows));
    }

    @Override
    public void hide(BlockEntity lamp) {
        Shown shown = this.lights.remove(lamp);
        if (shown != null && shown.handle().isValid()) {
            shown.handle().free();
        }
    }

    @Override
    public void clear() {
        for (Shown shown : this.lights.values()) {
            if (shown.handle().isValid()) {
                shown.handle().free();
            }
        }
        this.lights.clear();
    }
}
