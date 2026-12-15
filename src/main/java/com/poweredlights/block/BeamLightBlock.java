package com.poweredlights.block;

import com.poweredlights.block.entity.LightField;
import com.poweredlights.block.entity.LightFieldHolder;
import com.poweredlights.compat.Compat;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** The invisible, intangible light source lamps scatter over the surfaces they illuminate. */
public class BeamLightBlock extends Block {
    public BeamLightBlock(Properties properties) {
        super(properties);
    }

    public static Properties lightProperties(int lightLevel) {
        return BlockBehaviour.Properties.of()
                .noCollission()
                .noOcclusion()
                .replaceable()
                .noLootTable()
                .lightLevel(state -> lightLevel)
                .instabreak()
                // Without this a piston treats the invisible block as solid cargo.
                .pushReaction(PushReaction.DESTROY);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.INVISIBLE;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return Shapes.empty();
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return Shapes.empty();
    }

    /** A block changed next to this light: the lamps that own it have to work out their light again. */
    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos fromPos,
            boolean movedByPiston) {
        askOwnersToLookAgain(level, pos);
    }

    /**
     * A neighbouring block entity changed without its block changing. That happens constantly beside
     * chests and machines, so only a block that shows another block is listened to: giving a copycat
     * a different material changes what a beam does there.
     */
    @Override
    public void onNeighborChange(BlockState state, LevelReader level, BlockPos pos, BlockPos neighbor) {
        if (level instanceof Level world && Compat.showsAnotherBlock(level.getBlockState(neighbor))) {
            askOwnersToLookAgain(world, pos);
        }
    }

    private static void askOwnersToLookAgain(Level level, BlockPos pos) {
        if (level.isClientSide()) {
            return;
        }
        for (BlockPos owner : LightField.ownersOf(level, pos)) {
            if (level.isLoaded(owner) && level.getBlockEntity(owner) instanceof LightFieldHolder holder
                    && !holder.lightField().isUpdating()) {
                holder.lightField().askForRebuild();
            }
        }
    }
}
