package com.poweredlights.compat.create;

import com.poweredlights.compat.Compat;
import com.simibubi.create.content.decoration.copycat.CopycatBlock;
import com.simibubi.create.content.decoration.encasing.CasingBlock;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.ValueBoxTransform;
import com.simibubi.create.foundation.blockEntity.behaviour.ValueSettingsBehaviour;
import com.simibubi.create.foundation.blockEntity.behaviour.ValueSettingsBoard;
import com.simibubi.create.foundation.blockEntity.behaviour.ValueSettingsFormatter;
import com.simibubi.create.foundation.blockEntity.behaviour.scrollValue.ScrollValueBehaviour;
import net.minecraft.network.chat.Component;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;

/** Entry point for the Create integration. Loaded by name from {@link Compat}, and only when Create is installed. */
public final class CreateCompat implements Compat.CreateHooks {
    /** Touches the Create internals the aiming board relies on (written against Create 6.0.10); see PowerGridCompat. */
    public CreateCompat() throws ReflectiveOperationException {
        SmartBlockEntity.class.getMethod("addBehaviours", java.util.List.class);
        SmartBlockEntity.class.getMethod("sendData");
        SmartBlockEntity.class.getMethod("remove");
        SmartBlockEntity.class.getMethod("destroy");
        ScrollValueBehaviour.class.getConstructor(Component.class, SmartBlockEntity.class, ValueBoxTransform.class);
        ScrollValueBehaviour.class.getMethod("between", int.class, int.class);
        ValueSettingsBoard.class.getConstructor(Component.class, int.class, int.class, java.util.List.class,
                ValueSettingsFormatter.class);
        ValueSettingsBehaviour.ValueSettings.class.getMethod("row");
        ValueSettingsBehaviour.ValueSettings.class.getMethod("value");
        // Not getDeclaredMethods() on AimValueBehaviour's slot: its signatures name a client-only class.
        CopycatBlock.class.getMethod("getMaterial", BlockGetter.class, BlockPos.class);
        Class.forName(CreateLampBlockEntity.class.getName());
        Class.forName(AimValueBehaviour.class.getName());
    }

    @Override
    public BlockEntityType.BlockEntitySupplier<? extends BlockEntity> lampBlockEntity() {
        return CreateLampBlockEntity::new;
    }

    @Override
    public boolean isCasing(Block block) {
        return block instanceof CasingBlock;
    }

    @Override
    public boolean isCopycat(Block block) {
        return block instanceof CopycatBlock;
    }

    @Override
    public BlockState copycatMaterial(BlockGetter level, BlockPos pos) {
        return CopycatBlock.getMaterial(level, pos);
    }
}
