package com.poweredlights;

import com.poweredlights.block.entity.AimPicker;
import com.poweredlights.block.entity.LightField;
import com.poweredlights.compat.Compat;
import com.poweredlights.gametest.ProductionSelfTest;
import com.poweredlights.light.BeamWatch;
import com.poweredlights.network.AimPayloads;
import com.poweredlights.registry.ModBlockEntities;
import com.poweredlights.registry.ModBlocks;
import com.poweredlights.registry.ModItems;
import com.poweredlights.registry.ModTabs;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Mod(PoweredLights.MOD_ID)
public final class PoweredLights {
    public static final String MOD_ID = "poweredlights";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    public PoweredLights(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.COMMON, Config.SPEC);
        container.registerConfig(ModConfig.Type.CLIENT, ClientConfig.SPEC);

        ModBlocks.BLOCKS.register(modBus);
        ModItems.ITEMS.register(modBus);
        ModBlockEntities.BLOCK_ENTITIES.register(modBus);
        ModTabs.TABS.register(modBus);
        modBus.addListener(AimPayloads::register);
        NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerLoggedOutEvent.class, event -> {
            if (event.getEntity() instanceof ServerPlayer player) {
                AimPicker.forget(player);
            }
        });
        NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerChangedDimensionEvent.class, event -> {
            if (event.getEntity() instanceof ServerPlayer player) {
                AimPicker.forget(player);
            }
        });
        NeoForge.EVENT_BUS.addListener(ServerStoppedEvent.class, event -> AimPicker.forgetAll());
        Compat.register(modBus);
        ProductionSelfTest.init();

        NeoForge.EVENT_BUS.addListener(LevelEvent.Unload.class, event -> {
            if (event.getLevel() instanceof Level level && !level.isClientSide()) {
                LightField.forget(level);
                BeamWatch.forget(level);
            }
        });
        NeoForge.EVENT_BUS.addListener(BlockEvent.NeighborNotifyEvent.class, event -> {
            if (event.getLevel() instanceof ServerLevel level) {
                BeamWatch.blockChanged(level, event.getPos());
            }
        });
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }
}
