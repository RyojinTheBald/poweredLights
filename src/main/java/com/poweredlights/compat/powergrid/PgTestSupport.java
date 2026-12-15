package com.poweredlights.compat.powergrid;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.patryk3211.powergrid.electricity.base.IElectric;
import org.patryk3211.powergrid.electricity.creative.CreativeSourceBlockEntity;
import org.patryk3211.powergrid.electricity.wire.BlockWireEndpoint;
import org.patryk3211.powergrid.electricity.wire.HangingWireEntity;

/** Game-test helpers that need Power Grid classes. Only called when Power Grid is installed. */
public final class PgTestSupport {
    private PgTestSupport() {
    }

    public static BlockState creativeVoltageSource() {
        return BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("powergrid", "creative_voltage_source"))
                .defaultBlockState();
    }

    public static void setSourceVolts(ServerLevel level, BlockPos source, float volts) {
        ((CreativeSourceBlockEntity) level.getBlockEntity(source)).setValue(volts);
    }

    /** Makes the creative source alternate: peak volts, cycles per second, no DC offset. */
    public static void setSourceAc(ServerLevel level, BlockPos source, float peakVolts, float hertz) {
        ((CreativeSourceBlockEntity) level.getBlockEntity(source)).setValue(peakVolts, hertz, 0.0F);
    }

    /** Joins terminal 0 to terminal 0 and terminal 1 to terminal 1 with Power Grid copper wire. */
    public static void wire(ServerLevel level, BlockPos from, BlockPos to) {
        ItemStack wire = new ItemStack(
                BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("powergrid", "wire")), 1);
        for (int terminal = 0; terminal < 2; terminal++) {
            HangingWireEntity entity = HangingWireEntity.create(level,
                    new BlockWireEndpoint(from, terminal), new BlockWireEndpoint(to, terminal), wire.copy(), null);
            if (!level.tryAddFreshEntityWithPassengers(entity)) {
                throw new IllegalStateException("could not spawn a Power Grid wire");
            }
        }
    }

    /** Null if Power Grid sees a two-terminal device at {@code pos} whose terminals are where expected. */
    public static String describeProblem(ServerLevel level, BlockPos pos, Vec3[] expectedTerminals) {
        IElectric electric = IElectric.getAt(level, pos);
        if (electric == null) {
            return "Power Grid does not see an electric device at the lamp";
        }
        if (electric.terminalCount() != 2) {
            return "expected 2 terminals, Power Grid sees " + electric.terminalCount();
        }
        BlockState state = level.getBlockState(pos);
        for (int i = 0; i < expectedTerminals.length; i++) {
            int found = electric.terminalIndexAt(state, expectedTerminals[i]);
            if (found != i) {
                return "clicking stud " + i + " at " + expectedTerminals[i] + " selects terminal " + found;
            }
            Vec3 attach = IElectric.getTerminalPos(level, pos, i).subtract(Vec3.atLowerCornerOf(pos));
            if (attach.distanceTo(expectedTerminals[i]) > 1e-6) {
                return "wire for terminal " + i + " attaches at " + attach + ", not at the stud " + expectedTerminals[i];
            }
        }
        if (electric.getBehaviour(level, pos, state) == null) {
            return "the lamp has no Power Grid electric behaviour";
        }
        return null;
    }
}
