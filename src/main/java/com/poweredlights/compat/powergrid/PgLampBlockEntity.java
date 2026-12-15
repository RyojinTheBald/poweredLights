package com.poweredlights.compat.powergrid;

import com.poweredlights.Config;
import com.poweredlights.compat.create.CreateLampBlockEntity;
import com.poweredlights.power.PowerSource;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.patryk3211.powergrid.electricity.base.ElectricBehaviour;
import org.patryk3211.powergrid.electricity.base.IElectric;
import org.patryk3211.powergrid.electricity.base.IElectricEntity;
import org.patryk3211.powergrid.electricity.base.ITerminalPlacement;
import org.patryk3211.powergrid.electricity.sim.ElectricWire;

/**
 * The lamp block entity used while Create: Power Grid is installed.
 *
 * <p>Power Grid finds a device's terminals and circuit through its block entity: it must be a
 * Create smart block entity carrying an {@link ElectricBehaviour}. To the grid a lamp is one
 * resistor between its two terminals. Everything else comes from {@link CreateLampBlockEntity}.
 */
public class PgLampBlockEntity extends CreateLampBlockEntity implements IElectric, IElectricEntity {
    private static final double RMS_SMOOTHING = 0.1;

    private ElectricBehaviour electric;
    @Nullable
    private ElectricWire load;
    private double loadOhms;
    /** Running mean of the squared voltage across the lamp; its root is the RMS voltage. */
    private double meanSquareVolts;

    public PgLampBlockEntity(BlockPos pos, BlockState state) {
        super(pos, state);
    }

    @Override
    public void tick() {
        if (this.level != null && !this.level.isClientSide() && this.load != null) {
            // Power Grid supplies are often alternating, and can alternate slowly. An instantaneous
            // voltage would dip below the minimum twice a cycle, so the lamp judges its supply by RMS
            // voltage: the power Power Grid averaged over this tick gives V^2 (P = V^2 / R), smoothed
            // over about half a second. For direct current this is simply the voltage.
            double squareVolts = Math.max(0.0, this.load.power()) * this.loadOhms;
            this.meanSquareVolts += (squareVolts - this.meanSquareVolts) * RMS_SMOOTHING;
            logic().power().report(PowerSource.POWERGRID, Math.sqrt(this.meanSquareVolts));
        }
        super.tick();
    }

    // ------------------------------------------------------------------------ Power Grid

    @Override
    public void addBehaviours(List<BlockEntityBehaviour> behaviours) {
        super.addBehaviours(behaviours);
        this.electric = new ElectricBehaviour(this);
        behaviours.add(this.electric);
    }

    @Override
    public void buildCircuit(CircuitBuilder builder) {
        builder.setTerminalCount(2);
        // A literal resistance: Power Grid's own resistance table only knows its own blocks.
        float ohms = (float) Config.resistance(PowerSource.POWERGRID, family());
        this.loadOhms = ohms;
        this.load = builder.connect(ohms, builder.terminalNode(0), builder.terminalNode(1));
    }

    @Override
    public int terminalCount() {
        return 2;
    }

    @Nullable
    @Override
    public ITerminalPlacement terminal(BlockState state, int index) {
        return PgTerminals.terminal(state, index);
    }

    /** Called when the block entity leaves the world for good (not on chunk unload). */
    @Override
    public void remove() {
        super.remove();
        if (this.electric != null) {
            this.electric.remove();
        }
    }
}
