package com.poweredlights.compat.create;

import com.simibubi.create.content.decoration.copycat.CopycatBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.ValueSettingsBehaviour;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Game-test helpers that need Create classes. Only called when Create is installed. */
public final class CreateTestSupport {
    private CreateTestSupport() {
    }

    private static AimValueBehaviour behaviour(ServerLevel level, BlockPos lamp) {
        if (!(level.getBlockEntity(lamp) instanceof CreateLampBlockEntity blockEntity)) {
            throw new IllegalStateException("the lamp is not using the Create block entity");
        }
        return (AimValueBehaviour) blockEntity.getBehaviour(AimValueBehaviour.TYPE);
    }

    public static int boardRows(ServerLevel level, BlockPos lamp, ServerPlayer player) {
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(lamp), Direction.DOWN, lamp, false);
        return behaviour(level, lamp).createBoard(player, hit).rows().size();
    }

    /** As if the player dragged to {@code value} on {@code row} of the board and let go. */
    public static void choose(ServerLevel level, BlockPos lamp, ServerPlayer player, int row, int value) {
        behaviour(level, lamp).setValueSettings(player, new ValueSettingsBehaviour.ValueSettings(row, value), false);
    }

    /** As if the player tapped the value box. */
    public static void tap(ServerLevel level, BlockPos lamp, ServerPlayer player) {
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(lamp), Direction.DOWN, lamp, false);
        behaviour(level, lamp).onShortInteract(player, InteractionHand.MAIN_HAND, Direction.DOWN, hit);
    }

    /** Gives the copycat at a position a material, as applying the block to it would. */
    public static void setCopycatMaterial(ServerLevel level, BlockPos pos, BlockState material) {
        if (!(level.getBlockEntity(pos) instanceof CopycatBlockEntity copycat)) {
            throw new IllegalStateException("no copycat at " + pos);
        }
        copycat.setMaterial(material);
        copycat.setConsumedItem(new ItemStack(material.getBlock()));
    }

    /** Whether a click at the middle of the lamp's front face lands on the value box. */
    public static boolean boxIsOnTheFront(ServerLevel level, BlockPos lamp, Vec3 frontFaceCentre) {
        return behaviour(level, lamp).testHit(frontFaceCentre);
    }
}
