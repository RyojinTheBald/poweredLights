package com.poweredlights.item;

import com.poweredlights.block.LampBlock;
import com.poweredlights.block.LampFamily;
import java.util.function.Consumer;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.world.item.BlockItem;
import software.bernie.geckolib.animatable.GeoItem;
import software.bernie.geckolib.animatable.client.GeoRenderProvider;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;

/** A lamp in the hand or in a slot: drawn with the same model as the placed lamp. */
public class LampItem extends BlockItem implements GeoItem {
    private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);
    private final LampFamily family;

    public LampItem(LampBlock lamp, Properties properties) {
        super(lamp, properties);
        this.family = lamp.family();
    }

    public LampFamily family() {
        return this.family;
    }

    /** Lamp items do not move; there is nothing to animate. */
    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.geoCache;
    }

    /** GeckoLib only asks for this on a client, so the renderer class is never loaded on a server. */
    @Override
    public void createGeoRenderer(Consumer<GeoRenderProvider> consumer) {
        consumer.accept(new GeoRenderProvider() {
            private BlockEntityWithoutLevelRenderer lampRenderer;

            @Override
            public BlockEntityWithoutLevelRenderer getGeoItemRenderer() {
                if (this.lampRenderer == null) {
                    this.lampRenderer = new com.poweredlights.client.LampItemRenderer();
                }
                return this.lampRenderer;
            }
        });
    }
}
