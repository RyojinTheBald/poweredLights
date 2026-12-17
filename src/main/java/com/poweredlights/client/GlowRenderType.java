package com.poweredlights.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.function.Function;
import net.minecraft.Util;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

/**
 * How the glowing parts of a lit lamp are drawn: with the shader the game uses for glowing eyes,
 * which shows a texture as it is, whatever the light around it and whichever way a face points,
 * but laid over what is behind by its strength instead of added to it. A faint glow then shows the
 * unlit lamp through it, and a full one is exactly the texture.
 */
final class GlowRenderType extends RenderStateShard {
    private static final Function<ResourceLocation, RenderType> GLOW = Util.memoize(texture -> RenderType.create(
            "poweredlights_glow", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 1536, false, true,
            RenderType.CompositeState.builder()
                    .setShaderState(RENDERTYPE_EYES_SHADER)
                    .setTextureState(new TextureStateShard(texture, false, false))
                    .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setCullState(NO_CULL)
                    .setWriteMaskState(COLOR_WRITE)
                    .createCompositeState(false)));

    private GlowRenderType() {
        super("poweredlights_glow", () -> {
        }, () -> {
        });
    }

    static RenderType of(ResourceLocation texture) {
        return GLOW.apply(texture);
    }
}
