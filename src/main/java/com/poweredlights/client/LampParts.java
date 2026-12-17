package com.poweredlights.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.poweredlights.block.MountFrame;
import com.poweredlights.block.entity.LampAim;
import org.joml.Matrix4f;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.model.GeoModel;

/**
 * How a lamp model is put together and posed, shared by the block and item renderers.
 *
 * <p>Bones named {@code c_*} are the casing: their UVs address a 16x16 casing texture and they are
 * drawn in a pass of their own with whichever casing the lamp wears. Bones named {@code g_*} are
 * the glowing parts, drawn only while the lamp is lit, in a pass of their own that neither the
 * light around the lamp nor the direction a face points changes, and more strongly the brighter the
 * lamp is. Everything else is on the fittings sheet.
 *
 * <p>A model is drawn hanging from a ceiling. The whole of it is turned to its mounting with the
 * pose stack ({@link #mount}); the bones {@code base}, {@code pan} and {@code tilt} are then set
 * from the lamp's state. GeckoLib shares one set of bones between every lamp and item using a
 * model, so each of those three is set on every draw and nothing else is ever touched.
 */
final class LampParts {
    private LampParts() {
    }

    static boolean isCasing(GeoBone bone) {
        return bone.getName().startsWith("c_");
    }

    static boolean isGlow(GeoBone bone) {
        return bone.getName().startsWith("g_");
    }

    /** The passes a lamp is drawn in; each bone belongs to one. */
    enum Pass {
        FITTINGS,
        CASING,
        GLOW;

        static Pass of(GeoBone bone) {
            return isCasing(bone) ? CASING : isGlow(bone) ? GLOW : FITTINGS;
        }
    }

    /**
     * How strongly the glowing parts show over the unlit lamp, 0 to 1, for a brightness of 0 to 15.
     * It rises quickly at first, as a lamp's face is plainly alight long before it lights a room.
     */
    static float glow(int brightness) {
        return brightness <= 0 ? 0.0F : (float) Math.sqrt(Math.min(brightness, 15) / 15.0);
    }

    /**
     * Turns everything drawn afterwards from the model's own hanging pose to a mounting. Expects the
     * pose stack where GeckoLib leaves it for a block: at the middle of the block's floor.
     */
    static void mount(PoseStack poseStack, MountFrame frame) {
        poseStack.translate(0.0F, 0.5F, 0.0F);
        poseStack.mulPose(new Matrix4f(
                (float) frame.x().x, (float) frame.x().y, (float) frame.x().z, 0.0F,
                (float) frame.y().x, (float) frame.y().y, (float) frame.y().z, 0.0F,
                (float) frame.z().x, (float) frame.z().y, (float) frame.z().z, 0.0F,
                0.0F, 0.0F, 0.0F, 1.0F));
        poseStack.translate(0.0F, -0.5F, 0.0F);
    }

    /**
     * Sets the three bones a lamp's state moves. In the model the head looks down -Y and leans
     * towards -Z; the yoke turns about Y and the head swings about X. {@link LampAim} measures pan
     * from the lean direction towards {@code out x lean}, which in the model is +X, so the yoke
     * turns by minus the pan.
     *
     * @param turned whether the base sits a quarter turn round
     */
    static void pose(GeoModel<?> model, LampAim aim, boolean turned) {
        set(model, "base", 0.0F, turned ? (float) (Math.PI / 2.0) : 0.0F);
        set(model, "pan", 0.0F, (float) Math.toRadians(-aim.pan()));
        set(model, "tilt", (float) Math.toRadians(aim.tilt()), 0.0F);
    }

    private static void set(GeoModel<?> model, String boneName, float rotX, float rotY) {
        GeoBone bone = model.getAnimationProcessor().getBone(boneName);
        if (bone != null) {
            bone.setRotX(rotX);
            bone.setRotY(rotY);
        }
    }
}
