package com.poweredlights.registry;

import com.poweredlights.PoweredLights;
import com.poweredlights.compat.Compat;
import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModBlockEntities {
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, PoweredLights.MOD_ID);

    /**
     * One type for all 8 lamps. Compat decides the class behind it, so the type's name is the same
     * whichever mods are installed.
     */
    public static final Supplier<BlockEntityType<BlockEntity>> LAMP = BLOCK_ENTITIES.register("lamp",
            () -> BlockEntityType.Builder.<BlockEntity>of(Compat.lampBlockEntity(), ModBlocks.lampBlocks()).build(null));

    private ModBlockEntities() {
    }
}
