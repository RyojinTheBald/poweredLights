package com.poweredlights.network;

import com.poweredlights.PoweredLights;
import com.poweredlights.block.entity.AimPicker;
import com.poweredlights.block.entity.LampAim;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** What a player's client tells the server while they aim a lamp. All of it is checked in {@link AimPicker}. */
public final class AimPayloads {
    private AimPayloads() {
    }

    /** Set the pan and tilt of the lamp the player is standing at. Sent as the sliders move. */
    public record Set(BlockPos lamp, int pan, int tilt) implements CustomPacketPayload {
        public static final Type<Set> TYPE = new Type<>(PoweredLights.id("aim_set"));
        public static final StreamCodec<ByteBuf, Set> CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, Set::lamp, ByteBufCodecs.INT, Set::pan, ByteBufCodecs.INT, Set::tilt, Set::new);

        @Override
        public Type<Set> type() {
            return TYPE;
        }
    }

    /** The player wants to choose a target for the lamp they are standing at. */
    public record BeginPick(BlockPos lamp) implements CustomPacketPayload {
        public static final Type<BeginPick> TYPE = new Type<>(PoweredLights.id("aim_begin_pick"));
        public static final StreamCodec<ByteBuf, BeginPick> CODEC =
                BlockPos.STREAM_CODEC.map(BeginPick::new, BeginPick::lamp);

        @Override
        public Type<BeginPick> type() {
            return TYPE;
        }
    }

    /** The player chose this block as the target. */
    public record PickTarget(BlockPos target) implements CustomPacketPayload {
        public static final Type<PickTarget> TYPE = new Type<>(PoweredLights.id("aim_pick_target"));
        public static final StreamCodec<ByteBuf, PickTarget> CODEC =
                BlockPos.STREAM_CODEC.map(PickTarget::new, PickTarget::target);

        @Override
        public Type<PickTarget> type() {
            return TYPE;
        }
    }

    /** The player gave up choosing. */
    public record CancelPick() implements CustomPacketPayload {
        public static final CancelPick INSTANCE = new CancelPick();
        public static final Type<CancelPick> TYPE = new Type<>(PoweredLights.id("aim_cancel_pick"));
        public static final StreamCodec<ByteBuf, CancelPick> CODEC = StreamCodec.unit(INSTANCE);

        @Override
        public Type<CancelPick> type() {
            return TYPE;
        }
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playToServer(Set.TYPE, Set.CODEC, (payload, context) -> {
            if (context.player() instanceof ServerPlayer player) {
                AimPicker.set(player, payload.lamp(), new LampAim(payload.pan(), payload.tilt()));
            }
        });
        registrar.playToServer(BeginPick.TYPE, BeginPick.CODEC, (payload, context) -> {
            if (context.player() instanceof ServerPlayer player) {
                AimPicker.begin(player, payload.lamp());
            }
        });
        registrar.playToServer(PickTarget.TYPE, PickTarget.CODEC, (payload, context) -> {
            if (context.player() instanceof ServerPlayer player) {
                AimPicker.pick(player, payload.target());
            }
        });
        registrar.playToServer(CancelPick.TYPE, CancelPick.CODEC, (payload, context) -> {
            if (context.player() instanceof ServerPlayer player) {
                AimPicker.cancel(player);
            }
        });
    }
}
