package com.poweredlights.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.poweredlights.block.LampFamily;
import com.poweredlights.block.MountFrame;
import com.poweredlights.block.entity.LampAim;
import com.poweredlights.item.LampItem;
import javax.annotation.Nullable;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.renderer.GeoItemRenderer;
import software.bernie.geckolib.renderer.GeoRenderer;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;

/**
 * Draws a lamp item with the lamp's own model, placed like an ordinary block so the item model's
 * display transforms apply: unlit, in the default casing, standing on its base with the head
 * turned to show the lens.
 */
public class LampItemRenderer extends GeoItemRenderer<LampItem> {
    /** The pose of an aimable lamp's head in a slot or a hand. */
    private static final LampAim SHOWN_OFF = new LampAim(40, 55);
    /** Standing on a floor. */
    private static final MountFrame ON_ITS_BASE = MountFrame.facing(Direction.UP);
    /** A tube light the other way up, so its tubes show. */
    private static final MountFrame TUBES_UP = new MountFrame(new Vec3(-1, 0, 0), new Vec3(0, -1, 0), new Vec3(0, 0, 1));

    private boolean casingPass;

    public LampItemRenderer() {
        super(new ItemModel());
        addRenderLayer(new CasingLayer(this));
    }

    @Override
    public void preRender(PoseStack poseStack, LampItem animatable, BakedGeoModel model,
            @Nullable MultiBufferSource bufferSource, @Nullable VertexConsumer buffer, boolean isReRender,
            float partialTick, int packedLight, int packedOverlay, int colour) {
        super.preRender(poseStack, animatable, model, bufferSource, buffer, isReRender, partialTick, packedLight,
                packedOverlay, colour);
        if (!isReRender) {
            // GeckoLib lifts item models by about half a block; ours are drawn in block coordinates.
            poseStack.translate(0.0F, -0.51F, 0.0F);
            boolean tube = animatable.family() == LampFamily.TUBE_LIGHT;
            LampParts.mount(poseStack, tube ? TUBES_UP : ON_ITS_BASE);
            if (tube) {
                // The model is two blocks long; bring its middle to the middle of the item.
                poseStack.translate(0.0F, 0.0F, -0.5F);
            }
        }
    }

    @Override
    public void renderCubesOfBone(PoseStack poseStack, GeoBone bone, VertexConsumer buffer, int packedLight,
            int packedOverlay, int colour) {
        // An item is never lit, so its glowing parts are never drawn.
        if (LampParts.Pass.of(bone) == (this.casingPass ? LampParts.Pass.CASING : LampParts.Pass.FITTINGS)) {
            super.renderCubesOfBone(poseStack, bone, buffer, packedLight, packedOverlay, colour);
        }
    }

    private static final class ItemModel extends LampModel<LampItem> {
        ItemModel() {
            super(LampItem::family);
        }

        @Override
        public void setCustomAnimations(LampItem animatable, long instanceId, AnimationState<LampItem> animationState) {
            LampParts.pose(this, animatable.family().aimable() ? SHOWN_OFF : LampAim.NONE, false);
        }
    }

    private static final class CasingLayer extends GeoRenderLayer<LampItem> {
        private final LampItemRenderer itemRenderer;

        CasingLayer(LampItemRenderer renderer) {
            super(renderer);
            this.itemRenderer = renderer;
        }

        @Override
        public void render(PoseStack poseStack, LampItem animatable, BakedGeoModel bakedModel,
                @Nullable RenderType renderType, MultiBufferSource bufferSource, @Nullable VertexConsumer buffer,
                float partialTick, int packedLight, int packedOverlay) {
            RenderType casingType = RenderType.entityCutoutNoCull(CasingTextures.forLamp(null));
            GeoRenderer<LampItem> renderer = getRenderer();
            this.itemRenderer.casingPass = true;
            try {
                renderer.reRender(bakedModel, poseStack, bufferSource, animatable, casingType,
                        bufferSource.getBuffer(casingType), partialTick, packedLight, packedOverlay,
                        renderer.getRenderColor(animatable, partialTick, packedLight).argbInt());
            } finally {
                this.itemRenderer.casingPass = false;
            }
        }
    }
}
