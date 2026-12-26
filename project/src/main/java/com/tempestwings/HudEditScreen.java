package com.tempestwings;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

/**
 * HUD editor: drag a box to move it, right-click to show or hide it, scroll to resize all of them. Hidden boxes are
 * drawn faded so they can be placed and switched on here. Esc or Done goes back to the menu. Same black, charcoal
 * and crimson style as the rest of the interface.
 */
public class HudEditScreen extends Screen {
    private static final String HINT = "Drag: move   Right-click: show / hide   Scroll: size";
    private final Screen parent;
    private int dragging = -1;
    private int dx;
    private int dy;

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
        WingConfig.save();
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
        int hy = height / 2 - 34;
        Ui.rrect(ctx, hx, hy, hw, 22, 3, Ui.surface());
        if (Ui.glass()) {
            Ui.shine(ctx, hx, hy, hw, 22, 3, 0f, 1f);
        }
        ctx.fill(hx, hy + 21, hx + hw, hy + 22, acc);
        Ui.text(ctx, textRenderer, hint, hx + 10, hy + 7, th[5]);

        int bx = doneX();
        int by = height / 2 + 4;
        boolean hover = onDone(mouseX, mouseY);
        Ui.button(ctx, textRenderer, "Done", bx, by, doneWidth(), hover, false);
    }

    private int doneWidth() {
        return textRenderer.getWidth("Done") + 32;
    }

    private int doneX() {
        return (width - doneWidth()) / 2;
    }

    private boolean onDone(double mx, double my) {
        int by = height / 2 + 4;
        return mx >= doneX() && mx < doneX() + doneWidth() && my >= by && my < by + 20;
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
        if (onDone(click.x(), click.y())) {
            close();
            return true;
        }
        int i = at(click.x(), click.y());
        if (i < 0) {
            return super.mouseClicked(click, doubled);
        }
        if (click.button() == 1) {
            WingConfig.hudOn[i] = !WingConfig.hudOn[i];
            WingConfig.save();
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
            int step = verticalAmount > 0 ? 10 : -10;
            WingConfig.hudScalePct = Math.max(50, Math.min(200, WingConfig.hudScalePct + step));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }
}
