package com.poweredlights.compat.cee;

import com.george_vi.electroenergetics.CEERegistries;
import com.george_vi.electroenergetics.foundation.device.ElectricalDeviceBlock;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.george_vi.electroenergetics.simulation.infrastructure.InfrastructureSavedData;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Game-test helpers that need Electro Energetics classes. Only called when CEE is installed. */
public final class CeeTestSupport {
    private CeeTestSupport() {
    }

    /** CEE's creative battery; supplies 300 V DC by default. */
    public static BlockState creativeBattery() {
        return BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("electroenergetics", "creative_battery"))
                .defaultBlockState();
    }

    /** Joins node 0 to node 0 and node 1 to node 1 with CEE copper wire. */
    public static void wire(ServerLevel level, BlockPos from, BlockPos to) {
        InfrastructureSavedData infrastructure = InfrastructureSavedData.load(level);
        var copper = CEERegistries.WIRE_TYPE.get(ResourceLocation.fromNamespaceAndPath("electroenergetics", "copper"));
        if (copper == null) {
            throw new IllegalStateException("CEE has no copper wire type");
        }
        for (int node = 0; node < 2; node++) {
            infrastructure.connect(new InWorldNode(node, from), new InWorldNode(node, to), copper);
        }
    }

    /** Joins one node of one device to one node of another with CEE copper wire. */
    public static void wire(ServerLevel level, BlockPos from, int fromNode, BlockPos to, int toNode) {
        var copper = CEERegistries.WIRE_TYPE.get(ResourceLocation.fromNamespaceAndPath("electroenergetics", "copper"));
        if (copper == null) {
            throw new IllegalStateException("CEE has no copper wire type");
        }
        InfrastructureSavedData.load(level).connect(new InWorldNode(fromNode, from), new InWorldNode(toNode, to), copper);
    }

    /** Null if CEE sees a device with nodes 0 and 1 at the expected positions at {@code pos}. */
    public static String describeProblem(ServerLevel level, BlockPos pos, Vec3[] expectedNodes) {
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof ElectricalDeviceBlock<?> device)) {
            return "the lamp block is not a CEE electrical device block";
        }
        Map<Integer, Vec3> nodes = device.getNodePositions(level, pos, state);
        if (nodes.size() != 2) {
            return "expected 2 nodes, CEE sees " + nodes.size();
        }
        for (int i = 0; i < expectedNodes.length; i++) {
            Vec3 node = nodes.get(i);
            if (node == null || node.distanceTo(expectedNodes[i]) > 1e-6) {
                return "node " + i + " is at " + node + ", not at the stud " + expectedNodes[i];
            }
        }
        if (InfrastructureSavedData.load(level).getNodesAt(pos).size() != 2) {
            return "CEE has not registered the lamp's two nodes";
        }
        return null;
    }
}
