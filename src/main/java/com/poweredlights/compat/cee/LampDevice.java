package com.poweredlights.compat.cee;

import com.george_vi.electroenergetics.devices.device.DevicesSavedData;
import com.george_vi.electroenergetics.devices.device.SimulatedDeviceType;
import com.george_vi.electroenergetics.foundation.device.SimpleElectricalDevice;
import com.george_vi.electroenergetics.simulation.BridgeCollector;
import com.george_vi.electroenergetics.simulation.SimulationResults;
import com.poweredlights.Config;
import com.poweredlights.block.LampFamily;
import com.poweredlights.block.entity.LampHost;
import com.poweredlights.power.PowerSource;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A lamp as Electro Energetics simulates it: one resistor between node 0 and node 1.
 *
 * <p>CEE keeps devices in level save data and simulates them whether or not their chunk is loaded,
 * partly off the server thread. The device therefore carries its own copy of the lamp family and
 * only touches the world in {@link #postTick}, which CEE runs on the server thread, and only when
 * the lamp's position is loaded.
 */
public class LampDevice extends SimpleElectricalDevice {
    static final String FAMILY_KEY = "Family";

    private LampFamily family = LampFamily.FLOODLIGHT;

    public LampDevice(Level level, BlockPos pos, DevicesSavedData devices, SimulatedDeviceType<?> type) {
        super(level, pos, devices, type);
    }

    @Override
    public void preTick(BridgeCollector bridges) {
        bridges.builder(this.pos).resistor(0, 1, Config.resistance(PowerSource.CEE, this.family));
    }

    @Override
    public void postTick(SimulationResults results) {
        double volts = Math.abs(results.getVoltageAt(this.pos, 0, 1));
        if (this.level.isLoaded(this.pos) && this.level.getBlockEntity(this.pos) instanceof LampHost host) {
            host.logic().power().report(PowerSource.CEE, volts);
        }
    }

    /**
     * CEE's default answer is "always"; this keeps the device (and its wires) for as long as the
     * block is the same lamp, whatever its state.
     */
    @Override
    public boolean shouldRemove(BlockState oldState, BlockState newState) {
        return oldState.getBlock() != newState.getBlock();
    }

    @Override
    public void read(CompoundTag tag) {
        try {
            this.family = LampFamily.valueOf(tag.getString(FAMILY_KEY));
        } catch (IllegalArgumentException unknown) {
            this.family = LampFamily.FLOODLIGHT;
        }
    }

    @Override
    public void write(CompoundTag tag) {
        tag.putString(FAMILY_KEY, this.family.name());
    }
}
