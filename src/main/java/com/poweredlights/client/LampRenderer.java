package com.poweredlights.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.poweredlights.block.LampBlock;
import com.poweredlights.block.LampFamily;
import com.poweredlights.block.entity.LampAim;
import com.poweredlights.block.entity.LampHost;
import javax.annotation.Nullable;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import software.bernie.geckolib.animatable.GeoAnimatable;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.renderer.GeoBlockRenderer;
import software.bernie.geckolib.renderer.GeoRenderer;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;

/**
 * Draws every placed lamp, whichever block entity class carries it. See {@link LampParts} for how
 * a model is split between textures and how it is posed.
 */
public class LampRenderer<T extends BlockEntity & GeoAnimatable> extends GeoBlockRenderer<T> {
    private boolean casingPass;
    private boolean lit;

    public LampRenderer() {
        super(new PlacedModel<>());
        addRenderLayer(new CasingLayer<>(this));
    }

    private static LampFamily family(BlockEntity blockEntity) {
        return blockEntity.getBlockState().getBlock() instanceof LampBlock lamp ? lamp.family() : LampFamily.FLOODLIGHT;
    }

    /** GeckoLib would turn the model by this; lamps are turned by their mount frame, so it is left alone. */
    @Override
    protected Direction getFacing(T blockEntity) {
        return Direction.NORTH;
    }

    /** Tube lights are two blocks long and tilted heads swing outside the block; don't cull them early. */
    @Override
    public AABB getRenderBoundingBox(T blockEntity) {
        return new AABB(blockEntity.getBlockPos()).inflate(1.0);
    }

    @Override
    public void preRender(PoseStack poseStack, T animatable, BakedGeoModel model, @Nullable MultiBufferSource bufferSource,
            @Nullable VertexConsumer buffer, boolean isReRender, float partialTick, int packedLight, int packedOverlay,
            int colour) {
        super.preRender(poseStack, animatable, model, bufferSource, buffer, isReRender, partialTick, packedLight,
                packedOverlay, colour);
        BlockState state = animatable.getBlockState();
        if (state.getBlock() instanceof LampBlock lamp) {
            this.lit = lamp.isLit(state);
            if (!isReRender) {
                LampParts.mount(poseStack, lamp.family().frame(lamp.facing(state)));
            }
        }
    }

    @Override
    public void renderCubesOfBone(PoseStack poseStack, GeoBone bone, VertexConsumer buffer, int packedLight,
            int packedOverlay, int colour) {
        int light = LampParts.lightFor(bone, this.casingPass, this.lit, packedLight);
        if (light >= 0) {
            super.renderCubesOfBone(poseStack, bone, buffer, light, packedOverlay, colour);
        }
    }

    private static final class PlacedModel<T extends BlockEntity & GeoAnimatable> extends LampModel<T> {
        PlacedModel() {
            super(LampRenderer::family);
        }

        @Override
        public void setCustomAnimations(T animatable, long instanceId, AnimationState<T> animationState) {
            BlockState state = animatable.getBlockState();
            if (state.getBlock() instanceof LampBlock lamp) {
                LampAim aim = animatable instanceof LampHost host ? host.logic().aim() : LampAim.NONE;
                LampParts.pose(this, aim, lamp.turned(state) && lamp.family().baseTurns(lamp.facing(state)));
            }
        }
    }

    /** Draws the casing bones again, this time with the texture of the casing the lamp wears. */
    private static final class CasingLayer<T extends BlockEntity & GeoAnimatable> extends GeoRenderLayer<T> {
        private final LampRenderer<T> lampRenderer;

        CasingLayer(LampRenderer<T> renderer) {
            super(renderer);
            this.lampRenderer = renderer;
        }

        @Override
        public void render(PoseStack poseStack, T animatable, BakedGeoModel bakedModel, @Nullable RenderType renderType,
                MultiBufferSource bufferSource, @Nullable VertexConsumer buffer, float partialTick, int packedLight,
                int packedOverlay) {
            ResourceLocation applied = animatable instanceof LampHost host ? host.logic().casing() : null;
            RenderType casingType = RenderType.entityCutoutNoCull(CasingTextures.forLamp(applied));
            GeoRenderer<T> renderer = getRenderer();
            this.lampRenderer.casingPass = true;
            try {
                renderer.reRender(bakedModel, poseStack, bufferSource, animatable, casingType,
                        bufferSource.getBuffer(casingType), partialTick, packedLight, packedOverlay,
                        renderer.getRenderColor(animatable, partialTick, packedLight).argbInt());
            } finally {
                this.lampRenderer.casingPass = false;
            }
        }
    }
}
