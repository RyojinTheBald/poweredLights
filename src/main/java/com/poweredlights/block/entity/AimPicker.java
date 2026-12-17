package com.poweredlights.block.entity;

import com.poweredlights.PoweredLights;
import com.poweredlights.block.LampBlock;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * A player's hold on a lamp's aim, server side.
 *
 * <p>"Aim at block": a player standing at a lamp takes it in hand, and from then on, wherever they
 * walk, the block their client says they chose becomes its target. It lasts until they choose,
 * cancel, leave or change dimension. Only the player's own client can choose: nothing else acting
 * under their name (a Create deployer acts under its owner's) has a say.
 *
 * <p>Setting pan and tilt directly needs the player at the lamp each time.
 */
public final class AimPicker {
    /** How far beyond their reach for blocks a player may be from a lamp and still take hold of its aim. */
    private static final double BEYOND_REACH = 4.0;

    /** What became of a chosen target. */
    public enum Outcome {
        /** The player had not taken a lamp in hand. */
        NOT_PICKING,
        /** The lamp cannot point there; the player goes on choosing. */
        REFUSED,
        AIMED
    }

    private record Pending(ResourceKey<Level> dimension, BlockPos lamp) {
    }

    /** Server thread only. */
    private static final Map<UUID, Pending> PENDING = new HashMap<>();

    private AimPicker() {
    }

    /**
     * Lets {@code player} choose a target for the lamp at {@code lamp}.
     *
     * @return false, changing nothing, if there is no aimable lamp there within the player's reach
     */
    public static boolean begin(ServerPlayer player, BlockPos lamp) {
        if (!mayAim(player, lamp)) {
            return false;
        }
        PENDING.put(player.getUUID(), new Pending(player.level().dimension(), lamp.immutable()));
        return true;
    }

    public static boolean isPicking(ServerPlayer player) {
        return PENDING.containsKey(player.getUUID());
    }

    /** The player chose the block at {@code target}. */
    public static Outcome pick(ServerPlayer player, BlockPos target) {
        Pending pending = PENDING.get(player.getUUID());
        if (pending == null) {
            return Outcome.NOT_PICKING;
        }
        if (!player.level().dimension().equals(pending.dimension())
                || !aimAt(player.serverLevel(), pending.lamp(), target)) {
            tell(player, "refused");
            return Outcome.REFUSED;
        }
        PENDING.remove(player.getUUID());
        tell(player, "aimed");
        return Outcome.AIMED;
    }

    /** The player gave up choosing. */
    public static void cancel(ServerPlayer player) {
        PENDING.remove(player.getUUID());
    }

    /** Ends the choosing of a player who is leaving, or leaving the dimension. */
    public static void forget(ServerPlayer player) {
        PENDING.remove(player.getUUID());
    }

    /** Ends everybody's choosing; the server is stopping. */
    public static void forgetAll() {
        PENDING.clear();
    }

    /**
     * Sets the pan and tilt of the lamp at {@code lamp} for a player standing at it.
     *
     * @return false, changing nothing, if there is no aimable lamp there within the player's reach
     */
    public static boolean set(ServerPlayer player, BlockPos lamp, LampAim aim) {
        if (!mayAim(player, lamp) || !(player.level().getBlockEntity(lamp) instanceof LampHost host)) {
            return false;
        }
        host.logic().setAim(aim);
        return true;
    }

    /**
     * Points the lamp at {@code lamp} towards the centre of the block at {@code target}.
     *
     * @return false, changing nothing, if there is no aimable lamp there or it cannot turn that way
     */
    public static boolean aimAt(ServerLevel level, BlockPos lamp, BlockPos target) {
        if (!isAimableLamp(level, lamp) || !(level.getBlockEntity(lamp) instanceof LampHost host)) {
            return false;
        }
        BlockState state = level.getBlockState(lamp);
        Vec3 fromLamp = Vec3.atCenterOf(target).subtract(Vec3.atCenterOf(lamp));
        Optional<LampAim> aim = LampAim.towards(((LampBlock) state.getBlock()).facing(state), fromLamp);
        if (aim.isEmpty()) {
            return false;
        }
        host.logic().setAim(aim.get());
        return true;
    }

    private static boolean mayAim(ServerPlayer player, BlockPos lamp) {
        return !player.isSpectator() && isAimableLamp(player.level(), lamp)
                && player.canInteractWithBlock(lamp, BEYOND_REACH);
    }

    private static boolean isAimableLamp(Level level, BlockPos pos) {
        return level.isLoaded(pos) && level.getBlockState(pos).getBlock() instanceof LampBlock block
                && block.family().aimable();
    }

    private static void tell(ServerPlayer player, String message) {
        player.displayClientMessage(Component.translatable(PoweredLights.MOD_ID + ".aim." + message), true);
    }
}
