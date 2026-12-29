package com.tempestwings;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

/**
 * HUD editor: drag a box to move it, tap it and use Show / Hide (or right-click), resize all of them with - and +
 * (or the wheel), so nothing here needs more than a finger. Hidden boxes are drawn faded so they can be placed and
 * switched on here. Esc or Done goes back to the menu.
 */
public class HudEditScreen extends Screen {
    private static final String HINT = "Drag: move   Tap a box, then show / hide   - / +: size";
    /** The buttons under the hint: smaller, show or hide the chosen box, larger, done. */
    private static final int[] WIDTHS = {28, 64, 28, 56};
    private final Screen parent;
    private int dragging = -1;
    private int selected = -1;
    private int dx;
    private int dy;
    /** Top of the hint; the buttons sit 38 below it. */
    private int barY;

    public HudEditScreen(Screen parent) {
        super(Text.literal("HUD editor"));
        this.parent = parent;
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public void close() {
        MinecraftClient.getInstance().setScreen(parent);
    }

    @Override
    public void removed() {
        dragging = -1;
        WingConfig.save();
    }

    /** A box must never end up out of reach under the buttons, so the toolbar moves out of the way. */
    private void placeBar(MinecraftClient mc) {
        if (dragging >= 0) {
            return; // it must not jump while a box is in the hand
        }
        int[] spots = {height / 2 - 34, height / 4 - 34, height * 3 / 4 - 34, 2};
        for (int y : spots) {
            if (!covers(mc, y + 38)) {
                barY = y;
                return;
            }
        }
        barY = spots[0];
    }

    private boolean covers(MinecraftClient mc, int buttonY) {
        int left = buttonX(0);
        int right = buttonX(WIDTHS.length - 1) + WIDTHS[WIDTHS.length - 1];
        for (int i = 0; i < HudOverlay.NAMES.length; i++) {
            int x = HudOverlay.x(mc, i);
            int y = HudOverlay.y(mc, i);
            if (x < right && x + HudOverlay.width(mc, i) > left && y < buttonY + 20
                    && y + HudOverlay.height(mc, i) > buttonY) {
                return true;
            }
        }
        return false;
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float deltaTicks) {
        MinecraftClient mc = MinecraftClient.getInstance();
        int[] th = Ui.theme();
        int acc = Ui.accent();
        ctx.fill(0, 0, width, height, 0x70000000);
        for (int i = 0; i < HudOverlay.NAMES.length; i++) {
            HudOverlay.draw(ctx, mc, i, i == dragging);
            if (!WingConfig.hudOn[i]) {
                int x = HudOverlay.x(mc, i);
                int y = HudOverlay.y(mc, i);
                ctx.fill(x, y, x + HudOverlay.width(mc, i), y + HudOverlay.height(mc, i), 0xC0070709);
            }
        }

        if (selected >= 0) {
            Ui.outline(ctx, HudOverlay.x(mc, selected) - 2, HudOverlay.y(mc, selected) - 2,
                    HudOverlay.width(mc, selected) + 4, HudOverlay.height(mc, selected) + 4, 4, acc);
        }

        // name the element under the mouse (or being dragged)
        int focus = dragging >= 0 ? dragging : at(mouseX, mouseY);
        if (focus >= 0) {
            String label = HudOverlay.NAMES[focus] + (WingConfig.hudOn[focus] ? "" : " (hidden)");
            int w = textRenderer.getWidth(label) + 16;
            int x = Math.max(0, Math.min(width - w, mouseX + 10));
            int y = Math.max(0, Math.min(height - 20, mouseY + 12));
            Ui.rrect(ctx, x, y, w, 20, 3, Ui.surface());
            ctx.fill(x, y, x + 2, y + 20, acc);
            Ui.text(ctx, textRenderer, label, x + 8, y + 6, th[4]);
        }

        // hint bar across the middle, above the Done button
        String hint = HINT + "   (" + WingConfig.hudScalePct + "%)";
        int hw = textRenderer.getWidth(hint) + 20;
        int hx = (width - hw) / 2;
        placeBar(mc);
        int hy = barY;
        Ui.hud(ctx, hx, hy, hw, 22, Ui.surface());
        ctx.fill(hx + 4, hy + 21, hx + hw - 4, hy + 22, acc);
        Ui.text(ctx, textRenderer, hint, hx + 10, hy + 7, Ui.glass() ? 0xFFF7F8FC : th[5]);

        String[] labels = {"-", selected >= 0 && !WingConfig.hudOn[selected] ? "Show" : "Hide", "+", "Done"};
        for (int i = 0; i < labels.length; i++) {
            boolean hover = button(mouseX, mouseY) == i;
            if (i == 1 && selected < 0) {
                Ui.buttonOff(ctx, textRenderer, labels[i], buttonX(i), barY + 38, WIDTHS[i]); // nothing chosen yet
            } else {
                Ui.button(ctx, textRenderer, labels[i], buttonX(i), barY + 38, WIDTHS[i], hover, false);
            }
        }
    }

    private int buttonX(int i) {
        int total = (WIDTHS.length - 1) * 4;
        for (int w : WIDTHS) {
            total += w;
        }
        int x = (width - total) / 2;
        for (int k = 0; k < i; k++) {
            x += WIDTHS[k] + 4;
        }
        return x;
    }

    /** The button under the point, or -1. */
    private int button(double mx, double my) {
        for (int i = 0; i < WIDTHS.length; i++) {
            if (Ui.inside(mx, my, buttonX(i), barY + 38, WIDTHS[i], 20)) {
                return i;
            }
        }
        return -1;
    }

    private void resize(int step) {
        WingConfig.hudScalePct = Math.max(50, Math.min(200, WingConfig.hudScalePct + step));
    }

    private void toggle(int box) {
        WingConfig.hudOn[box] = !WingConfig.hudOn[box];
        WingConfig.save();
    }

    /** The topmost box under the point, or -1. */
    private int at(double mx, double my) {
        MinecraftClient mc = MinecraftClient.getInstance();
        for (int i = HudOverlay.NAMES.length - 1; i >= 0; i--) {
            int x = HudOverlay.x(mc, i);
            int y = HudOverlay.y(mc, i);
            if (mx >= x && mx < x + HudOverlay.width(mc, i) && my >= y && my < y + HudOverlay.height(mc, i)) {
                return i;
            }
        }
        return -1;
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        MinecraftClient mc = MinecraftClient.getInstance();
        Ui.tap(click.x(), click.y());
        dragging = -1; // a release can be lost (cancelled touch): no drag outlives the next press
        placeBar(mc);
        switch (button(click.x(), click.y())) {
            case 0 -> resize(-10);
            case 1 -> {
                if (selected >= 0) {
                    toggle(selected);
                }
            }
            case 2 -> resize(10);
            case 3 -> close();
            default -> {
                return press(mc, click, doubled);
            }
        }
        return true;
    }

    private boolean press(MinecraftClient mc, Click click, boolean doubled) {
        int i = at(click.x(), click.y());
        selected = i;
        if (i < 0) {
            return super.mouseClicked(click, doubled);
        }
        if (click.button() == 1) {
            toggle(i);
        } else {
            dragging = i;
            dx = (int) click.x() - HudOverlay.x(mc, i);
            dy = (int) click.y() - HudOverlay.y(mc, i);
        }
        return true;
    }

    @Override
    public boolean mouseDragged(Click click, double offsetX, double offsetY) {
        if (dragging >= 0) {
            MinecraftClient mc = MinecraftClient.getInstance();
            int maxX = Math.max(0, width - HudOverlay.width(mc, dragging));
            int maxY = Math.max(0, height - HudOverlay.height(mc, dragging));
            WingConfig.hudX[dragging] = Math.max(0, Math.min(maxX, (int) click.x() - dx));
            WingConfig.hudY[dragging] = Math.max(0, Math.min(maxY, (int) click.y() - dy));
            return true;
        }
        return super.mouseDragged(click, offsetX, offsetY);
    }

    @Override
    public boolean mouseReleased(Click click) {
        Ui.release();
        if (dragging >= 0) {
            dragging = -1;
            WingConfig.save();
            return true;
        }
        return super.mouseReleased(click);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (verticalAmount != 0) {
            resize(verticalAmount > 0 ? 10 : -10);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }
}
