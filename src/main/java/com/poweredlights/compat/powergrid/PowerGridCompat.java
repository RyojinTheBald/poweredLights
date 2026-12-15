package com.poweredlights.compat.powergrid;

import com.poweredlights.compat.Compat;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.phys.AABB;
import org.patryk3211.powergrid.electricity.base.ElectricBehaviour;
import org.patryk3211.powergrid.electricity.base.IElectricEntity;
import org.patryk3211.powergrid.electricity.base.TerminalBoundingBox;
import org.patryk3211.powergrid.electricity.sim.AbstractElectricWire;
import org.patryk3211.powergrid.electricity.sim.node.IElectricNode;

/**
 * Entry point for the Power Grid integration. Loaded by name from {@link Compat}, and only when
 * Power Grid is installed.
 */
public final class PowerGridCompat implements Compat.PowerGridHooks {
    /**
     * Power Grid has no addon API, so this code is written against its internals as of 0.6.2. The
     * constructor touches every member the integration relies on; if a later version has changed
     * one, this throws here, at startup, and {@link Compat} carries on without Power Grid — rather
     * than crashing later in the middle of a game.
     */
    public PowerGridCompat() throws ReflectiveOperationException {
        SmartBlockEntity.class.getMethod("addBehaviours", java.util.List.class);
        SmartBlockEntity.class.getMethod("remove");
        SmartBlockEntity.class.getMethod("destroy");
        ElectricBehaviour.class.getMethod("remove");
        IElectricEntity.CircuitBuilder.class.getMethod("setTerminalCount", int.class);
        IElectricEntity.CircuitBuilder.class.getMethod("terminalNode", int.class);
        IElectricEntity.CircuitBuilder.class.getMethod("connect", float.class, IElectricNode.class, IElectricNode.class);
        AbstractElectricWire.class.getMethod("potentialDifference");
        TerminalBoundingBox.class.getConstructor(Component.class, AABB.class);
        TerminalBoundingBox.class.getMethod("withOrigin", net.minecraft.world.phys.Vec3.class);
        // Resolves every type in the block entity's signatures.
        PgLampBlockEntity.class.getDeclaredMethods();
        PgTerminals.class.getDeclaredMethods();
    }

    @Override
    public BlockEntityType.BlockEntitySupplier<? extends BlockEntity> lampBlockEntity() {
        return PgLampBlockEntity::new;
    }
}
