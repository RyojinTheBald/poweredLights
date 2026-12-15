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
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/**
 * "Aim at block": a player chooses a lamp, then the next block they right-click becomes its target.
 * Sneaking while clicking cancels, and so does waiting too long.
 */
public final class AimPicker {
    /** How long a player has to click a target: 30 seconds. */
    public static final int TIMEOUT_TICKS = 600;

    private record Pending(ResourceKey<Level> dimension, BlockPos lamp, long expiresAtTick) {
    }

    /** Server thread only. */
    private static final Map<UUID, Pending> PENDING = new HashMap<>();
    /** The server tick at which each player's target click was swallowed. */
    private static final Map<UUID, Integer> SWALLOWED_AT = new HashMap<>();

    private AimPicker() {
    }

    /** Puts {@code player} in pick mode for the lamp at {@code lamp}. */
    public static void begin(ServerPlayer player, BlockPos lamp) {
        PENDING.put(player.getUUID(), new Pending(player.level().dimension(), lamp.immutable(),
                player.server.getTickCount() + TIMEOUT_TICKS));
        tell(player, "pick");
    }

    /** Ends pick mode for a player who is leaving. */
    public static void forget(ServerPlayer player) {
        PENDING.remove(player.getUUID());
        SWALLOWED_AT.remove(player.getUUID());
    }

    /** Ends everybody's pick mode; the server is stopping. */
    public static void forgetAll() {
        PENDING.clear();
        SWALLOWED_AT.clear();
    }

    public static boolean isPicking(ServerPlayer player) {
        Pending pending = PENDING.get(player.getUUID());
        if (pending == null) {
            return false;
        }
        if (player.server.getTickCount() > pending.expiresAtTick()) {
            PENDING.remove(player.getUUID());
            return false;
        }
        return true;
    }

    /**
     * A right-click on a block by {@code player}.
     *
     * @return true if the click belonged to pick mode and must not do anything else
     */
    public static boolean handleClick(ServerPlayer player, BlockPos clicked, boolean sneaking) {
        int now = player.server.getTickCount();
        if (!isPicking(player)) {
            // One physical click arrives once per hand. The copy for the other hand must go the same
            // way as the one that picked the target, or whatever that hand holds is used on it.
            Integer swallowedAt = SWALLOWED_AT.get(player.getUUID());
            if (swallowedAt != null && swallowedAt == now) {
                return true;
            }
            SWALLOWED_AT.remove(player.getUUID());
            return false;
        }
        SWALLOWED_AT.put(player.getUUID(), now);
        Pending pending = PENDING.remove(player.getUUID());
        if (sneaking) {
            tell(player, "cancelled");
        } else if (!player.level().dimension().equals(pending.dimension())
                || !aimAt(player.serverLevel(), pending.lamp(), clicked)) {
            tell(player, "refused");
        } else {
            tell(player, "aimed");
        }
        return true;
    }

    /**
     * Points the lamp at {@code lamp} towards the centre of the block at {@code target}.
     *
     * @return false, changing nothing, if there is no aimable lamp there or it cannot turn that way
     */
    public static boolean aimAt(ServerLevel level, BlockPos lamp, BlockPos target) {
        if (!level.isLoaded(lamp)) {
            return false;
        }
        BlockState state = level.getBlockState(lamp);
        if (!(state.getBlock() instanceof LampBlock block) || !block.family().aimable()
                || !(level.getBlockEntity(lamp) instanceof LampHost host)) {
            return false;
        }
        Vec3 fromLamp = Vec3.atCenterOf(target).subtract(Vec3.atCenterOf(lamp));
        Optional<LampAim> aim = LampAim.towards(block.facing(state), fromLamp);
        if (aim.isEmpty()) {
            return false;
        }
        host.logic().setAim(aim.get());
        return true;
    }

    /** NeoForge event: swallows the click that picks the target. */
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (event.getEntity() instanceof ServerPlayer player
                && handleClick(player, event.getPos(), player.isShiftKeyDown())) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
            // The client may already have predicted using the held item; put its inventory right.
            player.inventoryMenu.sendAllDataToRemote();
        }
    }

    private static void tell(ServerPlayer player, String message) {
        player.displayClientMessage(Component.translatable(PoweredLights.MOD_ID + ".aim." + message), true);
    }
}
