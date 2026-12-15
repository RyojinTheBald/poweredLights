package com.poweredlights.compat;

import com.poweredlights.PoweredLights;
import com.poweredlights.block.LampBlock;
import com.poweredlights.block.LampFamily;
import com.poweredlights.block.entity.LampBlockEntity;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.fml.ModList;

/**
 * The one place the rest of the mod asks about optional mods. This class must not reference any
 * type from Create, Power Grid or Electro Energetics; everything that does lives in the
 * {@code compat.powergrid} and {@code compat.cee} packages and is only loaded, by name, when that
 * mod is installed.
 */
public final class Compat {
    /** What the Create integration provides. Implemented in {@code compat.create}. */
    public interface CreateHooks {
        BlockEntityType.BlockEntitySupplier<? extends BlockEntity> lampBlockEntity();

        /** Whether the block is one of Create's casings, including those other mods add. */
        boolean isCasing(Block block);

        /** Whether the block is a copycat, which looks like whatever block has been applied to it. */
        boolean isCopycat(Block block);

        /** The block a copycat at a position is showing; its plain base block if nothing is applied. */
        BlockState copycatMaterial(BlockGetter level, BlockPos pos);
    }

    /** What the Power Grid integration provides. Implemented in {@code compat.powergrid}. */
    public interface PowerGridHooks {
        BlockEntityType.BlockEntitySupplier<? extends BlockEntity> lampBlockEntity();
    }

    /** What the Electro Energetics integration provides. Implemented in {@code compat.cee}. */
    public interface CeeHooks {
        Block lampBlock(LampFamily family, BlockBehaviour.Properties properties, boolean normallyOn);

        /** Registers CEE-side content on the mod event bus. */
        void register(net.neoforged.bus.api.IEventBus modBus);
    }

    @Nullable
    private static final CreateHooks CREATE = load(CreateHooks.class, "create",
            "com.poweredlights.compat.create.CreateCompat", "Create", "6.0.10");
    // Power Grid's lamp block entity is built on the Create one, so it needs that integration too.
    @Nullable
    private static final PowerGridHooks POWER_GRID = CREATE == null ? null : load(PowerGridHooks.class, "powergrid",
            "com.poweredlights.compat.powergrid.PowerGridCompat", "Create: Power Grid", "0.6.2");
    @Nullable
    private static final CeeHooks CEE = load(CeeHooks.class, "electroenergetics",
            "com.poweredlights.compat.cee.CeeCompat", "Create: Electro Energetics", "1.21.1-1.1.3");

    private Compat() {
    }

    /**
     * Loads an integration if its mod is installed. Neither power mod has an addon API, so a newer
     * version may have changed something the integration relies on; in that case the integration's
     * constructor fails, one error is logged, and the mod is treated as absent.
     */
    @Nullable
    private static <T> T load(Class<T> hooks, String modId, String className, String modName, String testedVersion) {
        if (!ModList.get().isLoaded(modId)) {
            return null;
        }
        String installed = ModList.get().getModContainerById(modId)
                .map(container -> container.getModInfo().getVersion().toString()).orElse("unknown");
        try {
            T integration = hooks.cast(Class.forName(className).getDeclaredConstructor().newInstance());
            PoweredLights.LOGGER.info("{} {} found: integration enabled.", modName, installed);
            return integration;
        } catch (Throwable problem) {
            PoweredLights.LOGGER.error("Powered Lights could not hook into {} {} (it was written against {}). "
                    + "Lamps will work without it. Cause: {}", modName, installed, testedVersion,
                    problem.getCause() != null ? problem.getCause().toString() : problem.toString());
            return null;
        }
    }

    /** Whether Create integration (the aiming value board) is in use. */
    public static boolean create() {
        return CREATE != null;
    }

    /** Whether Create, or a mod built on it, calls this block a casing. False without Create. */
    public static boolean isCreateCasing(Block block) {
        return CREATE != null && CREATE.isCasing(block);
    }

    /** Whether a block takes its looks from another block applied to it (a Create copycat). False without Create. */
    public static boolean showsAnotherBlock(BlockState state) {
        return CREATE != null && CREATE.isCopycat(state.getBlock());
    }

    /**
     * The block a block is showing in place of itself, or null if it is simply itself. Only Create's
     * copycats need this: FramedBlocks already reports its camo through its own light properties.
     */
    @Nullable
    public static BlockState shownBlock(BlockState state, BlockGetter level, BlockPos pos) {
        if (CREATE == null || !CREATE.isCopycat(state.getBlock())) {
            return null;
        }
        BlockState shown = CREATE.copycatMaterial(level, pos);
        // Air means the copycat's block entity could not be read; judge the copycat as it is.
        return shown.isAir() ? null : shown;
    }

    /** Whether Power Grid integration is in use. */
    public static boolean powerGrid() {
        return POWER_GRID != null;
    }

    /** Whether Electro Energetics integration is in use. */
    public static boolean cee() {
        return CEE != null;
    }

    /** Registers optional-mod content. Called once from the mod constructor. */
    public static void register(net.neoforged.bus.api.IEventBus modBus) {
        if (CEE != null) {
            CEE.register(modBus);
        }
    }

    /** The block entity class every lamp uses in this installation. */
    public static BlockEntityType.BlockEntitySupplier<? extends BlockEntity> lampBlockEntity() {
        if (POWER_GRID != null) {
            return POWER_GRID.lampBlockEntity();
        }
        return CREATE != null ? CREATE.lampBlockEntity() : LampBlockEntity::new;
    }

    /** Builds a lamp block of the class this installation needs. */
    public static Block lampBlock(LampFamily family, BlockBehaviour.Properties properties, boolean normallyOn) {
        if (CEE != null) {
            return CEE.lampBlock(family, properties, normallyOn);
        }
        return plainLampBlock(family, properties, normallyOn);
    }

    public static Block plainLampBlock(LampFamily family, BlockBehaviour.Properties properties, boolean normallyOn) {
        return new LampBlock(properties, family, normallyOn);
    }
}
