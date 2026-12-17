package com.poweredlights.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.poweredlights.PoweredLights;
import com.poweredlights.block.LampBlock;
import com.poweredlights.block.entity.LampAim;
import com.poweredlights.network.AimPayloads;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * "Aim at block" as the player sees it: once they have taken a lamp in hand, the block they are
 * looking at, however far off, is outlined; the attack button makes it the lamp's target and the
 * use button gives up. It stays on until one or the other.
 */
public final class AimPick {
    /** How far away a block can be picked. */
    private static final double FAR = 160.0;
    /** How long a "can't point there" stays up before the instructions return. */
    private static final int NOTICE_TICKS = 40;

    @Nullable
    private static BlockPos lamp;
    @Nullable
    private static ResourceKey<Level> dimension;
    @Nullable
    private static BlockPos target;
    private static int noticeTicks;
    /** The button that chose or cancelled is still down, and must not go on to hit or use anything. */
    private static boolean swallowAttack;
    private static boolean swallowUse;

    private AimPick() {
    }

    public static boolean active() {
        return lamp != null;
    }

    /** Starts choosing for a lamp the server already knows this player has in hand. */
    public static void begin(BlockPos lampPos) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) {
            return;
        }
        lamp = lampPos.immutable();
        dimension = minecraft.level.dimension();
        target = null;
        noticeTicks = 0;
        // Whatever button started this is not also a choice or a cancellation.
        swallowAttack = minecraft.options.keyAttack.isDown();
        swallowUse = minecraft.options.keyUse.isDown();
    }

    /** Asks the server for the lamp, and starts choosing. */
    public static void request(BlockPos lampPos) {
        PacketDistributor.sendToServer(new AimPayloads.BeginPick(lampPos));
        begin(lampPos);
    }

    public static void clear() {
        lamp = null;
        dimension = null;
        target = null;
    }

    static void tick() {
        Minecraft minecraft = Minecraft.getInstance();
        swallowAttack &= minecraft.options.keyAttack.isDown();
        swallowUse &= minecraft.options.keyUse.isDown();
        if (lamp == null) {
            return;
        }
        if (minecraft.level == null || minecraft.player == null) {
            clear();
            return;
        }
        if (!minecraft.level.dimension().equals(dimension)
                || (minecraft.level.isLoaded(lamp) && !isAimableLamp(minecraft.level.getBlockState(lamp)))) {
            // The lamp is gone, or a world away.
            cancel();
            return;
        }
        Entity camera = minecraft.getCameraEntity();
        HitResult hit = camera == null ? null : camera.pick(FAR, 1.0F, false);
        target = hit instanceof BlockHitResult blockHit && hit.getType() == HitResult.Type.BLOCK
                && !blockHit.getBlockPos().equals(lamp) ? blockHit.getBlockPos().immutable() : null;
        if (noticeTicks > 0) {
            noticeTicks--;
        } else {
            minecraft.gui.setOverlayMessage(Component.translatable(PoweredLights.MOD_ID + ".aim.pick",
                    Component.keybind("key.attack"), Component.keybind("key.use")), false);
        }
    }

    static void onClick(InputEvent.InteractionKeyMappingTriggered event) {
        if (event.isAttack()) {
            if (swallowAttack || lamp != null) {
                event.setCanceled(true);
                event.setSwingHand(false);
            }
            if (lamp != null && !swallowAttack) {
                swallowAttack = true;
                choose();
            }
        } else if (event.isUseItem()) {
            if (swallowUse || lamp != null) {
                event.setCanceled(true);
                event.setSwingHand(false);
            }
            if (lamp != null && !swallowUse) {
                swallowUse = true;
                cancel();
                say("cancelled");
            }
        }
    }

    private static void choose() {
        Minecraft minecraft = Minecraft.getInstance();
        if (target == null || minecraft.level == null) {
            return;
        }
        BlockState state = minecraft.level.isLoaded(lamp) ? minecraft.level.getBlockState(lamp) : null;
        if (state != null && isAimableLamp(state) && LampAim.towards(((LampBlock) state.getBlock()).facing(state),
                Vec3.atCenterOf(target).subtract(Vec3.atCenterOf(lamp))).isEmpty()) {
            say("refused");
            noticeTicks = NOTICE_TICKS;
            return;
        }
        PacketDistributor.sendToServer(new AimPayloads.PickTarget(target));
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
        clear();
    }

    private static void cancel() {
        PacketDistributor.sendToServer(AimPayloads.CancelPick.INSTANCE);
        clear();
    }

    private static void say(String message) {
        Minecraft.getInstance().gui.setOverlayMessage(
                Component.translatable(PoweredLights.MOD_ID + ".aim." + message), false);
    }

    private static boolean isAimableLamp(BlockState state) {
        return state.getBlock() instanceof LampBlock block && block.family().aimable();
    }

    /** Outlines the block that a click would choose. */
    static void render(RenderLevelStageEvent event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (lamp == null || target == null || minecraft.screen != null) {
            return;
        }
        Vec3 camera = event.getCamera().getPosition();
        MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
        VertexConsumer lines = buffers.getBuffer(RenderType.lines());
        AABB box = new AABB(target).inflate(0.01).move(-camera.x, -camera.y, -camera.z);
        LevelRenderer.renderLineBox(new PoseStack(), lines, box, 0.98F, 0.86F, 0.49F, 1.0F);
        buffers.endBatch(RenderType.lines());
    }
}
