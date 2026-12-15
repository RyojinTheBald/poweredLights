package com.poweredlights.client;

import com.poweredlights.PoweredLights;
import com.poweredlights.block.LampFamily;
import java.util.function.Function;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.animatable.GeoAnimatable;
import software.bernie.geckolib.model.GeoModel;

/**
 * The GeckoLib model of a lamp, for a placed lamp or an item: one geometry file per
 * {@link LampFamily}, all drawn with the shared fittings sheet (and the casing texture, which the
 * renderers add). Lamps have no animations; the renderers pose them.
 */
class LampModel<T extends GeoAnimatable> extends GeoModel<T> {
    private static final ResourceLocation FITTINGS = PoweredLights.id("textures/block/lamp_fittings.png");
    private static final ResourceLocation NO_ANIMATIONS = PoweredLights.id("animations/lamp.animation.json");

    private final Function<T, LampFamily> family;

    LampModel(Function<T, LampFamily> family) {
        this.family = family;
    }

    @Override
    public ResourceLocation getModelResource(T animatable) {
        return PoweredLights.id("geo/" + this.family.apply(animatable).id() + ".geo.json");
    }

    @Override
    public ResourceLocation getTextureResource(T animatable) {
        return FITTINGS;
    }

    @Override
    public ResourceLocation getAnimationResource(T animatable) {
        return NO_ANIMATIONS;
    }
}
