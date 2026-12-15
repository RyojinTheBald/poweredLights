package com.poweredlights.compat.cee;

import com.george_vi.electroenergetics.devices.device.SimulatedDevice;
import com.george_vi.electroenergetics.devices.device.SimulatedDeviceType;
import com.george_vi.electroenergetics.foundation.device.ElectricalDeviceBlock;
import com.george_vi.electroenergetics.simulation.BridgeCollector;
import com.george_vi.electroenergetics.simulation.SimulationResults;
import com.poweredlights.PoweredLights;
import com.poweredlights.block.LampFamily;
import com.poweredlights.compat.Compat;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Entry point for the Electro Energetics integration. Loaded by name from {@link Compat}, and only
 * when CEE is installed.
 */
public final class CeeCompat implements Compat.CeeHooks {
    /** CEE's own registry of device types, addressed by key so its classes need not be initialised early. */
    private static final ResourceKey<Registry<SimulatedDeviceType<?>>> DEVICE_TYPES = ResourceKey.createRegistryKey(
            ResourceLocation.fromNamespaceAndPath("electroenergetics", "simulated_device_type"));

    private static final DeferredRegister<SimulatedDeviceType<?>> DEVICES =
            DeferredRegister.create(DEVICE_TYPES, PoweredLights.MOD_ID);

    static final DeferredHolder<SimulatedDeviceType<?>, SimulatedDeviceType<LampDevice>> LAMP_DEVICE =
            DEVICES.register("lamp", () -> new SimulatedDeviceType<>(PoweredLights.id("lamp"),
                    (type, level, pos, devices) -> new LampDevice(level, pos, devices, type)));

    /**
     * CEE has no addon API, so this code is written against its internals as of 1.21.1-1.1.3. The
     * constructor touches every member the integration relies on; if a later version has changed
     * one, this throws here, at startup, and {@link Compat} carries on without CEE.
     */
    public CeeCompat() throws ReflectiveOperationException {
        ElectricalDeviceBlock.class.getMethod("getNodePositions",
                net.minecraft.world.level.Level.class, BlockPos.class, BlockState.class);
        ElectricalDeviceBlock.class.getMethod("ensureNodesExist", ServerLevel.class, BlockPos.class, BlockState.class);
        SimulatedDevice.class.getMethod("shouldRemove", BlockState.class, BlockState.class);
        BridgeCollector.class.getMethod("builder", BlockPos.class);
        BridgeCollector.Builder.class.getMethod("resistor", int.class, int.class, double.class);
        SimulationResults.class.getMethod("getVoltageAt", BlockPos.class, int.class, int.class);
        // Resolves every type in the signatures of the classes below.
        LampDevice.class.getDeclaredMethods();
        CeeLampBlock.class.getDeclaredMethods();
    }

    @Override
    public void register(IEventBus modBus) {
        DEVICES.register(modBus);
    }

    @Override
    public Block lampBlock(LampFamily family, BlockBehaviour.Properties properties, boolean normallyOn) {
        return new CeeLampBlock(properties, family, normallyOn);
    }
}
