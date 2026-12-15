package com.poweredlights.client;

import com.poweredlights.PoweredLights;
import com.poweredlights.block.LampCasings;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Which texture file a lamp's casing parts are drawn with. The lamp stores a block id; the texture
 * is whatever that block shows on its north face, read from the mod or resource pack that owns it.
 */
public final class CasingTextures {
    /** Our own casing texture, used when there is no casing block to borrow from. */
    public static final ResourceLocation BUILT_IN = PoweredLights.id("textures/block/lamp_casing.png");

    private static final Map<ResourceLocation, ResourceLocation> BY_BLOCK = new ConcurrentHashMap<>();

    private CasingTextures() {
    }

    /** The texture for a lamp that has had the given casing applied; null means none was applied. */
    public static ResourceLocation forLamp(@Nullable ResourceLocation applied) {
        ResourceLocation block = LampCasings.worn(applied);
        return block == null ? BUILT_IN : BY_BLOCK.computeIfAbsent(block, CasingTextures::lookUpSafely);
    }

    /** Forgets every lookup; called once block models have been rebuilt after a resource reload. */
    public static void clear() {
        BY_BLOCK.clear();
    }

    /** Another mod's block model is asked for its quads here; one that throws must not take the frame down with it. */
    private static ResourceLocation lookUpSafely(ResourceLocation blockId) {
        try {
            return lookUp(blockId);
        } catch (RuntimeException problem) {
            PoweredLights.LOGGER.warn("Could not read a casing texture from {}; using the built-in one. Cause: {}",
                    blockId, problem.toString());
            return BUILT_IN;
        }
    }

    private static ResourceLocation lookUp(ResourceLocation blockId) {
        Block block = BuiltInRegistries.BLOCK.get(blockId);
        if (block == Blocks.AIR) {
            // The mod that owned this casing has been removed.
            return BUILT_IN;
        }
        BlockState state = block.defaultBlockState();
        BakedModel model = Minecraft.getInstance().getBlockRenderer().getBlockModel(state);
        TextureAtlasSprite sprite = null;
        List<BakedQuad> quads = model.getQuads(state, Direction.NORTH, RandomSource.create(42L));
        if (!quads.isEmpty()) {
            sprite = quads.get(0).getSprite();
        }
        if (sprite == null) {
            sprite = model.getParticleIcon();
        }
        ResourceLocation name = sprite.contents().name();
        return ResourceLocation.fromNamespaceAndPath(name.getNamespace(), "textures/" + name.getPath() + ".png");
    }
}
