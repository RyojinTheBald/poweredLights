package com.poweredlights.compat.create;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.poweredlights.PoweredLights;
import com.poweredlights.block.LampBlock;
import com.poweredlights.block.LampCasings;
import com.poweredlights.block.entity.AimPicker;
import com.poweredlights.block.entity.LampAim;
import com.poweredlights.client.AimClient;
import com.simibubi.create.foundation.blockEntity.behaviour.ValueBoxTransform;
import com.simibubi.create.foundation.blockEntity.behaviour.ValueSettingsBoard;
import com.simibubi.create.foundation.blockEntity.behaviour.ValueSettingsFormatter;
import com.simibubi.create.foundation.blockEntity.behaviour.scrollValue.ScrollValueBehaviour;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;

/**
 * The aiming interface, in Create's own idiom: a value box on the front of the lamp.
 *
 * <ul>
 *   <li>Hold right-click on it, as for any of Create's value boxes, for the aiming screen
 *       ({@link AimScreen}), which is shown in place of Create's value board.</li>
 *   <li>Tap it to start choosing a block to aim at.</li>
 * </ul>
 *
 * <p>Create's own board is still described here (<em>Pan left / Pan right / Tilt up / Tilt
 * down</em>, each setting that angle and leaving the other alone): Create's clipboard copies a
 * lamp's setting through it.
 */
public class AimValueBehaviour extends ScrollValueBehaviour {
    public static final int ROW_PAN_LEFT = 0;
    public static final int ROW_PAN_RIGHT = 1;
    public static final int ROW_TILT_UP = 2;
    public static final int ROW_TILT_DOWN = 3;

    private final CreateLampBlockEntity lamp;

    public AimValueBehaviour(CreateLampBlockEntity lamp) {
        super(text("title"), lamp, new Slot());
        this.lamp = lamp;
        between(0, 180);
    }

    private static MutableComponent text(String key) {
        return Component.translatable(PoweredLights.MOD_ID + ".aim." + key);
    }

    @Override
    public ValueSettingsBoard createBoard(Player player, BlockHitResult hitResult) {
        if (player.level().isClientSide()) {
            // Create asks for the board when it is about to show it.
            AimClient.boardRequested(this.lamp.getBlockPos());
        }
        return new ValueSettingsBoard(this.label, 180, 45,
                List.of(text("pan_left"), text("pan_right"), text("tilt_up"), text("tilt_down")),
                new ValueSettingsFormatter(AimValueBehaviour::describe));
    }

    private static MutableComponent describe(ValueSettings settings) {
        int degrees = settings.row() >= ROW_TILT_UP ? Math.min(90, settings.value()) : settings.value();
        return Component.literal(degrees + "°");
    }

    /** Server side: a row and value of Create's board, pasted from a clipboard. */
    @Override
    public void setValueSettings(Player player, ValueSettings settings, boolean ctrlDown) {
        LampAim aim = this.lamp.logic().aim();
        switch (settings.row()) {
            case ROW_PAN_LEFT -> this.lamp.logic().setAim(aim.withPan(-settings.value()));
            case ROW_PAN_RIGHT -> this.lamp.logic().setAim(aim.withPan(settings.value()));
            case ROW_TILT_UP -> this.lamp.logic().setAim(aim.withTilt(settings.value()));
            case ROW_TILT_DOWN -> this.lamp.logic().setAim(aim.withTilt(-settings.value()));
            default -> {
                return;
            }
        }
        playFeedbackSound(this);
    }

    /** The lamp's setting in the terms of Create's board: pan if the lamp is panned, otherwise tilt. */
    @Override
    public ValueSettings getValueSettings() {
        LampAim aim = this.lamp.logic().aim();
        if (aim.pan() != 0) {
            return new ValueSettings(aim.pan() < 0 ? ROW_PAN_LEFT : ROW_PAN_RIGHT, Math.abs(aim.pan()));
        }
        return new ValueSettings(aim.tilt() < 0 ? ROW_TILT_DOWN : ROW_TILT_UP, Math.abs(aim.tilt()));
    }

    /** A tap on the value box rather than a hold. Create calls this on both sides. */
    @Override
    public void onShortInteract(Player player, InteractionHand hand, Direction side, BlockHitResult hitResult) {
        // Create sends every use by a fake player (a deployer, say) here, and a deployer acts under
        // its owner's identity: without this check it would put its owner into pick mode.
        if (player instanceof FakePlayer) {
            return;
        }
        if (player instanceof ServerPlayer serverPlayer) {
            AimPicker.begin(serverPlayer, this.lamp.getBlockPos());
        } else if (player.level().isClientSide()) {
            AimClient.startPicking(this.lamp.getBlockPos());
        }
    }

    /** The text Create draws on the value box. */
    @Override
    public String formatValue() {
        LampAim aim = this.lamp.logic().aim();
        return aim.pan() + "° / " + aim.tilt() + "°";
    }

    /** A casing in hand is for dressing the lamp, wherever on it the player clicks. */
    @Override
    public boolean bypassesInput(ItemStack mainhandItem) {
        return LampCasings.accepts(mainhandItem);
    }

    /** The value box sits on the front of the lamp's body, facing the way the lamp is mounted to face. */
    private static final class Slot extends ValueBoxTransform {
        @Override
        public Vec3 getLocalOffset(LevelAccessor level, BlockPos pos, BlockState state) {
            if (!(state.getBlock() instanceof LampBlock lamp)) {
                return null;
            }
            Direction facing = lamp.facing(state);
            // On the face of the block the head looks out of, where the lamp's outline ends.
            double beyondCentre = 0.5;
            return new Vec3(0.5 + facing.getStepX() * beyondCentre, 0.5 + facing.getStepY() * beyondCentre,
                    0.5 + facing.getStepZ() * beyondCentre);
        }

        @Override
        public void rotate(LevelAccessor level, BlockPos pos, BlockState state, PoseStack poseStack) {
            if (!(state.getBlock() instanceof LampBlock lamp)) {
                return;
            }
            Direction facing = lamp.facing(state);
            float yaw = facing.getAxis().isVertical() ? 180.0F
                    : (facing.getAxis() == Direction.Axis.X ? facing.toYRot() + 180.0F : facing.toYRot()) + 180.0F;
            float pitch = facing == Direction.UP ? 90.0F : facing == Direction.DOWN ? 270.0F : 0.0F;
            poseStack.mulPose(Axis.YP.rotationDegrees(yaw));
            poseStack.mulPose(Axis.XP.rotationDegrees(pitch));
        }
    }
}
