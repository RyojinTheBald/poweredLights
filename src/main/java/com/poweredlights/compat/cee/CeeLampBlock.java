package com.poweredlights.compat.cee;

import com.george_vi.electroenergetics.devices.device.SimulatedDeviceType;
import com.george_vi.electroenergetics.foundation.device.ElectricalDeviceBlock;
import com.george_vi.electroenergetics.simulation.infrastructure.InfrastructureSavedData;
import com.poweredlights.block.LampBlock;
import com.poweredlights.block.LampFamily;
import com.poweredlights.power.TerminalLayout;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * The lamp block as an Electro Energetics device. CEE recognises devices by their block class
 * implementing {@link ElectricalDeviceBlock}, so with CEE installed every lamp is registered as
 * this subclass instead of the plain one.
 */
public class CeeLampBlock extends LampBlock implements ElectricalDeviceBlock<LampDevice> {
    public CeeLampBlock(Properties properties, LampFamily family, boolean normallyOn) {
        super(properties, family, normallyOn);
    }

    @Override
    public SimulatedDeviceType<LampDevice> getDevice() {
        return CeeCompat.LAMP_DEVICE.get();
    }

    @Override
    public CompoundTag getDefaultDeviceData(Level level, BlockPos pos, BlockState state) {
        CompoundTag tag = new CompoundTag();
        tag.putString(LampDevice.FAMILY_KEY, family().name());
        return tag;
    }

    /** Node ids 0 and 1 at the two terminal studs, relative to the block's lower corner. */
    @Override
    public Map<Integer, Vec3> getNodePositions(Level level, BlockPos pos, BlockState state) {
        Vec3[] terminals = TerminalLayout.terminals(family(), facing(state), turned(state));
        return Map.of(0, terminals[0], 1, terminals[1]);
    }

    @Nullable
    @Override
    public Vec3 getNodePosition(Level level, BlockPos pos, BlockState state, int id) {
        if (id < 0 || id > 1) {
            return null;
        }
        return TerminalLayout.terminals(family(), facing(state), turned(state))[id];
    }

    @Override
    public float getNodeSize(Level level, BlockPos pos, BlockState state, int id) {
        return (float) (TerminalLayout.HITBOX_SIZE_PX / 16.0);
    }

    /** As CEE's own simple devices do: register the nodes one tick after the block appears. */
    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        super.onPlace(state, level, pos, oldState, movedByPiston);
        if (!level.isClientSide() && !level.getBlockTicks().hasScheduledTick(pos, this)) {
            level.scheduleTick(pos, this, 1);
        }
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        ensureNodesExist(level, pos, state);
        super.tick(state, level, pos, random);
    }

    /** As CEE's own simple devices do: a creative player breaking the block takes its wires with it, undropped. */
    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (level instanceof ServerLevel serverLevel && player.isCreative()) {
            InfrastructureSavedData infrastructure = InfrastructureSavedData.load(serverLevel);
            for (var node : infrastructure.getNodesAt(pos)) {
                for (var connection : infrastructure.getConnections(node)) {
                    infrastructure.removeConnection(connection);
                }
            }
        }
        return super.playerWillDestroy(level, pos, state, player);
    }
}
