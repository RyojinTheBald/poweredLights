package com.poweredlights.compat.create;

import com.poweredlights.PoweredLights;
import com.poweredlights.block.LampBlock;
import com.poweredlights.block.entity.LampAim;
import com.poweredlights.block.entity.LampHost;
import com.poweredlights.client.AimPick;
import com.poweredlights.client.AimSliders;
import com.poweredlights.client.AimSliders.Row;
import com.poweredlights.client.AimSliders.Spot;
import com.poweredlights.network.AimPayloads;
import com.simibubi.create.foundation.gui.AllGuiTextures;
import javax.annotation.Nullable;
import net.createmod.catnip.gui.UIRenderHelper;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/**
 * The aiming screen, drawn like Create's value board: a pan slider and a tilt slider, and under
 * them a way into "aim at block".
 *
 * <p>While the mouse is over a slider the lamp turns to the angle under it, so the player sees
 * where the beam would go. Nothing is kept until they left-click, which sets that slider and leaves
 * the screen open for the other. Closing the screen puts the lamp back to what was last set.
 */
public final class AimScreen extends Screen {
    private static final int LABEL_COLOUR = 0x442000;
    private static final int TEXT_COLOUR = 0xdddddd;
    /** Marks on the dark bars: the steps of 45 degrees, and the pin at what is set. */
    private static final int TICK_COLOUR = 0x90BF8E55;
    private static final int PIN_COLOUR = 0xFFFBDC7D;
    /** Behind the title and the tip, so they read against whatever the world shows. */
    private static final int PANEL_COLOUR = 0xB0100C0A;
    /** Room for the hotbar and what is drawn above it, below the screen's own frame. */
    private static final int ABOVE_THE_HOTBAR = 62;
    private static final int TARGET_BUTTON_HEIGHT = 11;

    private final BlockPos lamp;
    private final Component[] labels = {text("pan"), text("tilt")};
    private final Component targetLabel = text("target");
    private final Component tip = text("screen_tip");
    /** What the player has set. */
    private LampAim set = LampAim.NONE;
    /** What the server was last told, which is what the lamp shows. */
    private LampAim sent = LampAim.NONE;
    private boolean opened;
    private AimSliders sliders = new AimSliders(0, 0, 1.0);
    private int left;
    private int top;
    private int labelWidth;
    private int targetLeft;
    private int targetWidth;
    /**
     * Where this screen last put the mouse, until the player next moves it. Not every system reports
     * a mouse it moved itself, and until it does the game still believes the mouse is where it was.
     */
    private double placedX = Double.NaN;
    private double placedY = Double.NaN;

    public AimScreen(BlockPos lamp) {
        super(text("title"));
        this.lamp = lamp.immutable();
    }

    private static Component text(String key) {
        return Component.translatable(PoweredLights.MOD_ID + ".aim." + key);
    }

    @Override
    protected void init() {
        this.labelWidth = Math.max(this.font.width(this.labels[0]), this.font.width(this.labels[1])) + 6
                + this.font.width("-180°");
        // A pixel per degree of pan if there is room for it, half of one if not.
        double step = this.width >= this.labelWidth + 14 + 361 + 10 + 40 ? 1.0 : 0.5;
        int barWidth = (int) Math.round(360 * step) + 1;
        int windowWidth = this.labelWidth + 14 + barWidth + 10;
        this.left = (this.width - windowWidth) / 2 + 6;
        this.top = Math.max(20, this.height - ABOVE_THE_HOTBAR - 2 * AimSliders.ROW_HEIGHT - 44);
        this.sliders = new AimSliders(this.left + this.labelWidth + 18, this.top, step);
        this.targetWidth = this.font.width(this.targetLabel) + 16;
        this.targetLeft = this.left - 11 + (windowWidth + 13 - this.targetWidth) / 2;
        if (!this.opened) {
            this.opened = true;
            LampAim now = aimOfLamp();
            if (now != null) {
                this.set = now;
                this.sent = now;
            }
            // Start on the pan slider at its present angle, so that nothing moves until the mouse does.
            placeMouse(this.sliders.x(Row.PAN, this.set.pan()), this.sliders.y(Row.PAN) + AimSliders.ROW_HEIGHT / 2.0);
        }
    }

    private void placeMouse(double x, double y) {
        this.placedX = x;
        this.placedY = y;
        double scale = this.minecraft.getWindow().getGuiScale();
        GLFW.glfwSetCursorPos(this.minecraft.getWindow().getWindow(), x * scale, y * scale);
    }

    @Override
    public void mouseMoved(double mouseX, double mouseY) {
        this.placedX = Double.NaN;
        this.placedY = Double.NaN;
        super.mouseMoved(mouseX, mouseY);
    }

    /** The lamp's aim as this client knows it, or null if the lamp is no longer there. */
    @Nullable
    private LampAim aimOfLamp() {
        if (this.minecraft == null || this.minecraft.level == null) {
            return null;
        }
        BlockState state = this.minecraft.level.getBlockState(this.lamp);
        if (!(state.getBlock() instanceof LampBlock block) || !block.family().aimable()
                || !(this.minecraft.level.getBlockEntity(this.lamp) instanceof LampHost host)) {
            return null;
        }
        return host.logic().aim();
    }

    private double mouseX() {
        return !Double.isNaN(this.placedX) ? this.placedX
                : this.minecraft.mouseHandler.xpos() * this.width / this.minecraft.getWindow().getScreenWidth();
    }

    private double mouseY() {
        return !Double.isNaN(this.placedY) ? this.placedY
                : this.minecraft.mouseHandler.ypos() * this.height / this.minecraft.getWindow().getScreenHeight();
    }

    @Nullable
    private Spot spotAt(double mouseX, double mouseY) {
        return this.sliders.at(mouseX, mouseY, hasShiftDown());
    }

    private boolean onTargetButton(double mouseX, double mouseY) {
        int y = targetTop();
        return mouseX >= this.targetLeft - 3 && mouseX < this.targetLeft + this.targetWidth + 3
                && mouseY >= y - 3 && mouseY < y + TARGET_BUTTON_HEIGHT + 3;
    }

    private int targetTop() {
        return this.top + 2 * AimSliders.ROW_HEIGHT + 9;
    }

    @Override
    public void tick() {
        if (aimOfLamp() == null) {
            onClose();
            return;
        }
        Spot spot = spotAt(mouseX(), mouseY());
        show(spot == null ? this.set : spot.row().in(this.set, spot.value()));
    }

    /** Turns the lamp to an aim without keeping it. */
    private void show(LampAim aim) {
        if (!aim.equals(this.sent)) {
            this.sent = aim;
            PacketDistributor.sendToServer(new AimPayloads.Set(this.lamp, aim.pan(), aim.tilt()));
        }
    }

    @Override
    public boolean mouseClicked(double reportedX, double reportedY, int button) {
        double mouseX = mouseX();
        double mouseY = mouseY();
        if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
            onClose();
            return true;
        }
        if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            return super.mouseClicked(reportedX, reportedY, button);
        }
        if (onTargetButton(mouseX, mouseY)) {
            click(1.0F);
            onClose();
            AimPick.request(this.lamp);
            return true;
        }
        Spot spot = spotAt(mouseX, mouseY);
        if (spot != null) {
            this.set = spot.row().in(this.set, spot.value());
            show(this.set);
            click(1.2F);
        }
        return true;
    }

    private void click(float pitch) {
        this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, pitch));
    }

    /** The wheel moves the mouse along the slider it is on, one step at a time: a finer hand than the mouse's. */
    @Override
    public boolean mouseScrolled(double reportedX, double reportedY, double scrollX, double scrollY) {
        double mouseY = mouseY();
        Spot spot = spotAt(mouseX(), mouseY);
        if (spot == null || scrollY == 0.0) {
            return false;
        }
        int by = hasShiftDown() ? AimSliders.SNAP : this.sliders.finest(spot.row());
        int value = Math.max(spot.row().min(), Math.min(spot.row().max(), spot.value() + (int) Math.signum(scrollY) * by));
        placeMouse(this.sliders.x(spot.row(), value), mouseY);
        return true;
    }

    /** Leaving puts the lamp back to what was last set. */
    @Override
    public void removed() {
        show(this.set);
        super.removed();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** Nothing behind the screen is dimmed or blurred: the lamp is what the player is watching. */
    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
    }

    @Override
    public void render(GuiGraphics graphics, int reportedX, int reportedY, float partialTick) {
        super.render(graphics, reportedX, reportedY, partialTick);
        double mouseX = mouseX();
        double mouseY = mouseY();
        int x = this.left;
        int y = this.top;
        int rows = 2 * AimSliders.ROW_HEIGHT;
        int barWidth = this.sliders.barWidth();
        int windowWidth = this.labelWidth + 14 + barWidth + 10;
        int outerWidth = windowWidth + 13;
        int outerHeight = rows + 33 + TARGET_BUTTON_HEIGHT + 9;

        graphics.fill(x - 11, y - 17, x - 11 + outerWidth, y - 17 + outerHeight, PANEL_COLOUR);
        graphics.fill(x - 10, y - 18, x - 12 + outerWidth, y - 17, PANEL_COLOUR);
        graphics.fill(x - 10, y - 17 + outerHeight, x - 12 + outerWidth, y - 16 + outerHeight, PANEL_COLOUR);
        int middle = x - 11 + outerWidth / 2;
        graphics.drawString(this.font, this.title, middle - this.font.width(this.title) / 2, y - 14, TEXT_COLOUR, false);
        graphics.drawString(this.font, this.tip, middle - this.font.width(this.tip) / 2, y - 17 + outerHeight - 11, TEXT_COLOUR, false);

        // The bars.
        brassFrame(graphics, x + this.labelWidth + 14, y - 3, barWidth + 8, rows + 5);
        UIRenderHelper.drawStretched(graphics, x + this.labelWidth + 17, y, barWidth + 2, rows - 1, 0, AllGuiTextures.VALUE_SETTINGS_BAR_BG);
        for (Row row : Row.values()) {
            int rowY = this.sliders.y(row);
            int barX = this.sliders.barLeft();
            int tile = AllGuiTextures.VALUE_SETTINGS_BAR.getWidth() - 1;
            for (int done = 0; done < barWidth; done += tile) {
                UIRenderHelper.drawCropped(graphics, barX + done, rowY + 1, Math.min(tile, barWidth - done), 8, 0,
                        AllGuiTextures.VALUE_SETTINGS_BAR);
            }
            for (int value = row.min(); value <= row.max(); value += 45) {
                graphics.fill(this.sliders.x(row, value), rowY + (value == 0 ? 1 : 6), this.sliders.x(row, value) + 1, rowY + 9,
                        TICK_COLOUR);
            }
            // What is set: a pin on the bar, and the figure beside the label.
            int setX = this.sliders.x(row, row.of(this.set));
            graphics.fill(setX - 1, rowY + 1, setX + 2, rowY + 3, PIN_COLOUR);
            graphics.fill(setX, rowY + 3, setX + 1, rowY + 9, PIN_COLOUR);
        }

        // The labels.
        for (Row row : Row.values()) {
            int rowY = this.sliders.y(row);
            UIRenderHelper.drawCropped(graphics, x - 4, rowY, this.labelWidth + 8, AimSliders.ROW_HEIGHT, 0,
                    AllGuiTextures.VALUE_SETTINGS_LABEL_BG);
            graphics.drawString(this.font, this.labels[row.ordinal()], x, rowY + 1, LABEL_COLOUR, false);
            String figure = row.of(this.set) + "°";
            graphics.drawString(this.font, figure, x + this.labelWidth - this.font.width(figure), rowY + 1, LABEL_COLOUR, false);
        }
        brassFrame(graphics, x - 7, y - 3, this.labelWidth + 14, rows + 5);

        // The way into "aim at block".
        int buttonY = targetTop();
        boolean overButton = onTargetButton(mouseX, mouseY);
        UIRenderHelper.drawCropped(graphics, this.targetLeft, buttonY, this.targetWidth, TARGET_BUTTON_HEIGHT, 0,
                AllGuiTextures.VALUE_SETTINGS_LABEL_BG);
        if (overButton) {
            graphics.fill(this.targetLeft, buttonY, this.targetLeft + this.targetWidth, buttonY + TARGET_BUTTON_HEIGHT, 0x50FFFFFF);
        }
        brassFrame(graphics, this.targetLeft - 3, buttonY - 3, this.targetWidth + 6, TARGET_BUTTON_HEIGHT + 5);
        graphics.drawString(this.font, this.targetLabel,
                this.targetLeft + (this.targetWidth - this.font.width(this.targetLabel)) / 2, buttonY + 1, LABEL_COLOUR, false);

        // The angle under the mouse.
        Spot spot = spotAt(mouseX, mouseY);
        if (spot != null) {
            String figure = spot.value() + "°";
            int cursorWidth = (this.font.width(figure) / 2) * 2 + 3;
            int cursorX = this.sliders.x(spot.row(), spot.value()) - cursorWidth / 2;
            int cursorY = this.sliders.y(spot.row()) + AimSliders.ROW_HEIGHT / 2 - 7;
            AllGuiTextures.VALUE_SETTINGS_CURSOR_LEFT.render(graphics, cursorX - 3, cursorY);
            UIRenderHelper.drawCropped(graphics, cursorX, cursorY, cursorWidth, 14, 0, AllGuiTextures.VALUE_SETTINGS_CURSOR);
            AllGuiTextures.VALUE_SETTINGS_CURSOR_RIGHT.render(graphics, cursorX + cursorWidth, cursorY);
            graphics.drawString(this.font, figure, cursorX + 2, cursorY + 3, LABEL_COLOUR, false);
        }
    }

    private static void brassFrame(GuiGraphics graphics, int x, int y, int width, int height) {
        AllGuiTextures.BRASS_FRAME_TL.render(graphics, x, y);
        AllGuiTextures.BRASS_FRAME_TR.render(graphics, x + width - 4, y);
        AllGuiTextures.BRASS_FRAME_BL.render(graphics, x, y + height - 4);
        AllGuiTextures.BRASS_FRAME_BR.render(graphics, x + width - 4, y + height - 4);
        if (height > 8) {
            UIRenderHelper.drawStretched(graphics, x, y + 4, 3, height - 8, 0, AllGuiTextures.BRASS_FRAME_LEFT);
            UIRenderHelper.drawStretched(graphics, x + width - 3, y + 4, 3, height - 8, 0, AllGuiTextures.BRASS_FRAME_RIGHT);
        }
        if (width > 8) {
            UIRenderHelper.drawCropped(graphics, x + 4, y, width - 8, 3, 0, AllGuiTextures.BRASS_FRAME_TOP);
            UIRenderHelper.drawCropped(graphics, x + 4, y + height - 3, width - 8, 3, 0, AllGuiTextures.BRASS_FRAME_BOTTOM);
        }
    }
}
