package com.poweredlights.light;

import com.poweredlights.compat.Compat;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/**
 * What a beam does when it meets a block. Used by the server's scan and by the client's drawn beam,
 * so both agree.
 */
public final class BeamRules {
    private BeamRules() {
    }

    /**
     * Whether a block ends a sight line. A beam goes through what vanilla light goes through
     * freely: a block that takes nothing off the light passing it and does not shade by its shape.
     * So glass, panes, bars, fences and trapdoors pass it; full blocks, slabs, stairs, leaves and
     * tinted glass stop it.
     *
     * <p>A block that shows another block in place of itself is judged by the block it shows. Create's
     * copycats are looked up through {@link Compat}; FramedBlocks' blocks already carry their camo's
     * answer in their own state, so the plain rule is right for them.
     *
     * <p>Not for air or this mod's light blocks, which the callers deal with first, and to be given
     * {@link #withoutFluid} of whatever is in the world.
     */
    public static boolean stopsBeam(BlockState state, BlockGetter level, BlockPos pos) {
        BlockState shown = Compat.shownBlock(state, level, pos);
        if (shown != null) {
            // The shown block is not in the world, so it is asked without a position.
            return stopsLight(shown, EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
        }
        return stopsLight(state, level, pos);
    }

    /**
     * The block a beam has to deal with once water is left out of it: a waterlogged block is the
     * same block dry. Null where there is nothing but fluid (water, kelp, a bubble column), which
     * neither stops a beam nor is a surface for light to land beside.
     */
    @Nullable
    public static BlockState withoutFluid(BlockState state) {
        if (state.getFluidState().isEmpty()) {
            return state;
        }
        if (state.hasProperty(BlockStateProperties.WATERLOGGED) && state.getValue(BlockStateProperties.WATERLOGGED)) {
            return state.setValue(BlockStateProperties.WATERLOGGED, false);
        }
        return null;
    }

    /**
     * Whether a position holds nothing at all, so a light block may be put there. Only the game's
     * own kinds of air count. Other mods have blocks that say they are air and still do something,
     * such as the block Create keeps between two crushing wheels; a beam passes those and leaves
     * them alone.
     */
    public static boolean isEmpty(BlockState state) {
        return state.is(Blocks.AIR) || state.is(Blocks.CAVE_AIR) || state.is(Blocks.VOID_AIR);
    }

    private static boolean stopsLight(BlockState state, BlockGetter level, BlockPos pos) {
        return state.useShapeForLightOcclusion() || state.getLightBlock(level, pos) > 0;
    }
}
