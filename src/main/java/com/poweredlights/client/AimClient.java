package com.poweredlights.client;

import com.poweredlights.compat.create.AimScreen;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.neoforged.neoforge.client.event.ScreenEvent;

/** The client side of aiming, for code that also runs on a server: nothing here is loaded until it is called. */
public final class AimClient {
    /** How long after Create asks for a lamp's value board its screen can still be on the way. */
    private static final int BOARD_OPENS_WITHIN_TICKS = 3;

    @Nullable
    private static BlockPos boardFor;
    private static int boardTicksLeft;

    private AimClient() {
    }

    /** The player tapped a lamp's value box, and the server has been told: start choosing a target. */
    public static void startPicking(BlockPos lamp) {
        AimPick.begin(lamp);
    }

    /**
     * Create is about to open its value board for the lamp at {@code lamp}. The aiming screen is
     * shown in its place.
     */
    public static void boardRequested(BlockPos lamp) {
        boardFor = lamp.immutable();
        boardTicksLeft = BOARD_OPENS_WITHIN_TICKS;
    }

    static void tick() {
        if (boardTicksLeft > 0 && --boardTicksLeft == 0) {
            boardFor = null;
        }
        AimPick.tick();
    }

    static void onScreenOpening(ScreenEvent.Opening event) {
        Screen opening = event.getNewScreen();
        if (boardFor == null || opening == null || !opening.getClass().getSimpleName().equals("ValueSettingsScreen")) {
            return;
        }
        BlockPos lamp = boardFor;
        boardFor = null;
        if (Minecraft.getInstance().level != null) {
            event.setNewScreen(new AimScreen(lamp));
        }
    }

    static void clear() {
        boardFor = null;
        AimPick.clear();
    }
}
