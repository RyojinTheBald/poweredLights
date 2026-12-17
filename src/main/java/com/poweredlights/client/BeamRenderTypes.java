package com.poweredlights.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import org.lwjgl.opengl.GL14;

/**
 * How the beam's triangles are drawn, one way per {@link BeamBlend}. All of them are plain coloured
 * triangles that leave the depth buffer alone, as the ender dragon's death rays are; they differ in
 * how they are blended with the picture.
 */
final class BeamRenderTypes extends RenderStateShard {
    private static final TransparencyStateShard HAZE_BLEND = new TransparencyStateShard("poweredlights_beam_haze", () -> {
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ZERO, GlStateManager.DestFactor.ONE);
    }, () -> {
        RenderSystem.disableBlend();
        RenderSystem.defaultBlendFunc();
    });
    /** The larger of the beam's colour and the picture's, channel by channel. Its vertices carry the strength in the colour. */
    private static final TransparencyStateShard LIGHTEN_BLEND = new TransparencyStateShard("poweredlights_beam_lighten", () -> {
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE,
                GlStateManager.SourceFactor.ZERO, GlStateManager.DestFactor.ONE);
        RenderSystem.blendEquation(GL14.GL_MAX);
    }, () -> {
        RenderSystem.blendEquation(GL14.GL_FUNC_ADD);
        RenderSystem.disableBlend();
        RenderSystem.defaultBlendFunc();
    });

    private static final RenderType HAZE = beam("poweredlights_beam_haze", HAZE_BLEND);
    private static final RenderType LIGHTEN = beam("poweredlights_beam_lighten", LIGHTEN_BLEND);

    private BeamRenderTypes() {
        super("poweredlights_beam", () -> {
        }, () -> {
        });
    }

    private static RenderType beam(String name, TransparencyStateShard blend) {
        return RenderType.create(name, DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.TRIANGLES, 1536, false, false,
                RenderType.CompositeState.builder()
                        .setShaderState(RENDERTYPE_LIGHTNING_SHADER)
                        .setWriteMaskState(COLOR_WRITE)
                        .setTransparencyState(blend)
                        .createCompositeState(false));
    }

    static RenderType of(BeamBlend blend) {
        return switch (blend) {
            case HAZE -> HAZE;
            case LIGHTEN -> LIGHTEN;
            case GLOW -> RenderType.dragonRays();
        };
    }
}
