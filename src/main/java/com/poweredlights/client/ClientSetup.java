package com.poweredlights.client;

import com.poweredlights.PoweredLights;
import com.poweredlights.registry.ModBlockEntities;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;

/** Client-only registration. Nothing outside the {@code client} package may refer to this class. */
// The explicit `bus` argument is deprecated in late 21.1 builds, which pick the bus from the event
// type, but earlier 21.1 builds still need it.
@SuppressWarnings("removal")
public final class ClientSetup {
    private ClientSetup() {
    }

    @EventBusSubscriber(modid = PoweredLights.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class ModEvents {
        private ModEvents() {
        }

        @SubscribeEvent
        @SuppressWarnings({"unchecked", "rawtypes"})
        public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
            // The lamp block entity class depends on which optional mods are installed, so the
            // renderer is registered against the type without naming a class.
            event.registerBlockEntityRenderer((BlockEntityType) ModBlockEntities.LAMP.get(),
                    (BlockEntityRendererProvider) context -> new LampRenderer());
        }

        /** Casing textures are looked up from block models, which a resource reload replaces. */
        @SubscribeEvent
        public static void onModelsBaked(ModelEvent.BakingCompleted event) {
            CasingTextures.clear();
        }

    }

    @EventBusSubscriber(modid = PoweredLights.MOD_ID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
    public static final class GameEvents {
        private GameEvents() {
        }

        @SubscribeEvent
        public static void onClientTick(ClientTickEvent.Post event) {
            BeamLights.tick();
            AimClient.tick();
        }

        @SubscribeEvent
        public static void onClick(InputEvent.InteractionKeyMappingTriggered event) {
            AimPick.onClick(event);
        }

        @SubscribeEvent
        public static void onScreenOpening(ScreenEvent.Opening event) {
            AimClient.onScreenOpening(event);
        }

        @SubscribeEvent
        public static void onLeaveWorld(ClientPlayerNetworkEvent.LoggingOut event) {
            BeamLights.clear();
            AimClient.clear();
        }

        @SubscribeEvent
        public static void onRenderLevel(RenderLevelStageEvent event) {
            // After the tripwire layer, not the translucent one: Distant Horizons blends its far terrain
            // over the picture at the start of the tripwire layer, and a beam already drawn by then is
            // wiped out wherever the ground behind it lies in that blend.
            if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_TRIPWIRE_BLOCKS) {
                LampBeams.renderAll(event);
                AimPick.render(event);
            }
        }
    }
}
