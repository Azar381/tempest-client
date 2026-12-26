package com.tempestwings;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

/**
 * HUD studio: move, show or hide, and scale HUD elements. The editor uses an optional alignment grid,
 * optional 8 px snapping, selection handles, and centre guides. All drawing uses the shared lightweight Ui helpers.
 */
public class HudEditScreen extends Screen {
    private static final String HINT = "Drag: move   Right-click: show / hide   Scroll: size";
    private static final int GRID_STEP = 16;
    private static final int SNAP_STEP = 8;
    private static final int TOOL_Y = 10;
    private static final int TOOL_H = 20;
    private static final int TOOL_GAP = 4;
    private static final int GRID_W = 52;
    private static final int SNAP_W = 52;
    private static final int CENTER_W = 58;

    private final Screen parent;
    private int dragging = -1;
    private int selected = -1;
    private int dx;
    private int dy;
    private boolean gridVisible = true;
    private boolean snapToGrid;
    private boolean centerXGuide;
    private boolean centerYGuide;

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

        if (gridVisible) {
            drawGrid(ctx, acc);
        }

        for (int i = 0; i < HudOverlay.NAMES.length; i++) {
            HudOverlay.draw(ctx, mc, i, false);
            if (!WingConfig.hudOn[i]) {
                int x = HudOverlay.x(mc, i);
                int y = HudOverlay.y(mc, i);
                ctx.fill(x, y, x + HudOverlay.width(mc, i), y + HudOverlay.height(mc, i), 0xC0070709);
            }
        }

        int hovered = at(mouseX, mouseY);
        int focus = dragging >= 0 ? dragging : hovered >= 0 ? hovered : selected;
        if (focus >= 0) {
            drawSelection(ctx, mc, focus, acc);
            String label = HudOverlay.NAMES[focus] + (WingConfig.hudOn[focus] ? "" : " (hidden)");
            int w = textRenderer.getWidth(label) + 16;
            int x = Math.max(0, Math.min(width - w, mouseX + 10));
            int y = Math.max(0, Math.min(height - 20, mouseY + 12));
            Ui.rrect(ctx, x, y, w, 20, 3, Ui.surface());
            Ui.outline(ctx, x, y, w, 20, 3, Ui.alpha(acc, 0.72f));
            ctx.fill(x, y, x + 2, y + 20, acc);
            Ui.text(ctx, textRenderer, label, x + 8, y + 6, th[4]);
        }

        drawCenterGuides(ctx, acc);
        drawToolbar(ctx, mouseX, mouseY, th, acc);

        String hint = HINT + "   Grid " + (gridVisible ? "on" : "off") + "   Snap "
                + (snapToGrid ? "on" : "off") + "   (" + WingConfig.hudScalePct + "%)";
        String shown = Ui.fit(textRenderer, hint, Math.max(80, width - 32));
        int hw = Math.min(width - 16, textRenderer.getWidth(shown) + 20);
        int hx = (width - hw) / 2;
        int hy = height / 2 - 34;
        Ui.rrect(ctx, hx, hy, hw, 22, 4, Ui.surface());
        Ui.outline(ctx, hx, hy, hw, 22, 4, Ui.alpha(acc, 0.40f));
        if (Ui.glass()) {
            Ui.shine(ctx, hx, hy, hw, 22, 4, 0f, 1f);
        }
        ctx.fill(hx, hy + 21, hx + hw, hy + 22, acc);
        Ui.text(ctx, textRenderer, shown, hx + 10, hy + 7, th[5]);

        int bx = doneX();
        int by = height / 2 + 4;
        boolean hover = onDone(mouseX, mouseY);
        Ui.button(ctx, textRenderer, "Done", bx, by, doneWidth(), hover, false);
    }

    private void drawGrid(DrawContext ctx, int acc) {
        int color = Ui.alpha(acc, 0.09f);
        for (int x = GRID_STEP; x < width; x += GRID_STEP) {
            ctx.fill(x, 0, x + 1, height, color);
        }
        for (int y = GRID_STEP; y < height; y += GRID_STEP) {
            ctx.fill(0, y, width, y + 1, color);
        }
    }

    private void drawSelection(DrawContext ctx, MinecraftClient mc, int index, int acc) {
        int x = HudOverlay.x(mc, index);
        int y = HudOverlay.y(mc, index);
        int w = HudOverlay.width(mc, index);
        int h = HudOverlay.height(mc, index);
        Ui.outline(ctx, x - 2, y - 2, w + 4, h + 4, 3, Ui.alpha(acc, 0.95f));
        drawHandle(ctx, x - 3, y - 3, acc);
        drawHandle(ctx, x + w - 1, y - 3, acc);
        drawHandle(ctx, x - 3, y + h - 1, acc);
        drawHandle(ctx, x + w - 1, y + h - 1, acc);
    }

    private void drawHandle(DrawContext ctx, int x, int y, int acc) {
        Ui.rrect(ctx, x, y, 5, 5, 1, 0xFFF4F4F7);
        Ui.rrect(ctx, x + 1, y + 1, 3, 3, 1, acc);
    }

    private void drawCenterGuides(DrawContext ctx, int acc) {
        int color = Ui.alpha(acc, 0.62f);
        if (centerXGuide) {
            ctx.fill(width / 2, 0, width / 2 + 1, height, color);
        }
        if (centerYGuide) {
            ctx.fill(0, height / 2, width, height / 2 + 1, color);
        }
    }

    private void drawToolbar(DrawContext ctx, int mouseX, int mouseY, int[] th, int acc) {
        Ui.text(ctx, textRenderer, "HUD STUDIO", 12, 16, th[4]);
        int x = toolbarX();
        drawTool(ctx, "Grid", x, GRID_W, gridVisible, Ui.inside(mouseX, mouseY, x, TOOL_Y, GRID_W, TOOL_H), th, acc);
        x += GRID_W + TOOL_GAP;
        drawTool(ctx, "Snap", x, SNAP_W, snapToGrid, Ui.inside(mouseX, mouseY, x, TOOL_Y, SNAP_W, TOOL_H), th, acc);
        x += SNAP_W + TOOL_GAP;
        boolean canCenter = selected >= 0;
        drawTool(ctx, "Center", x, CENTER_W, false,
                canCenter && Ui.inside(mouseX, mouseY, x, TOOL_Y, CENTER_W, TOOL_H), th, acc);
    }

    private void drawTool(DrawContext ctx, String label, int x, int w, boolean active, boolean hover,
                          int[] th, int acc) {
        float light = Ui.hover("hud-tool-" + label, hover || active);
        int fill = active ? Ui.alpha(acc, 0.22f) : Ui.lerp(th[2], th[3], light);
        Ui.rrect(ctx, x, TOOL_Y, w, TOOL_H, 4, fill);
        Ui.outline(ctx, x, TOOL_Y, w, TOOL_H, 4,
                Ui.alpha(active ? acc : 0xFFFFFF, active ? 0.78f : 0.12f + light * 0.16f));
        Ui.textCenter(ctx, textRenderer, label, x + w / 2, TOOL_Y + 6, active ? th[4] : th[5]);
    }

    private int toolbarX() {
        int total = GRID_W + SNAP_W + CENTER_W + TOOL_GAP * 2;
        return Math.max(8, width - 8 - total);
    }

    private int gridX() {
        return toolbarX();
    }

    private int snapX() {
        return gridX() + GRID_W + TOOL_GAP;
    }

    private int centerX() {
        return snapX() + SNAP_W + TOOL_GAP;
    }

    private boolean onGrid(double mx, double my) {
        return Ui.inside(mx, my, gridX(), TOOL_Y, GRID_W, TOOL_H);
    }

    private boolean onSnap(double mx, double my) {
        return Ui.inside(mx, my, snapX(), TOOL_Y, SNAP_W, TOOL_H);
    }

    private boolean onCenter(double mx, double my) {
        return Ui.inside(mx, my, centerX(), TOOL_Y, CENTER_W, TOOL_H);
    }

    private void centerSelected() {
        if (selected < 0 || selected >= HudOverlay.NAMES.length) {
            return;
        }
        MinecraftClient mc = MinecraftClient.getInstance();
        WingConfig.hudX[selected] = Math.max(0, (width - HudOverlay.width(mc, selected)) / 2);
        WingConfig.hudY[selected] = Math.max(0, (height - HudOverlay.height(mc, selected)) / 2);
        centerXGuide = false;
        centerYGuide = false;
        WingConfig.save();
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
        double mx = click.x();
        double my = click.y();
        if (onDone(mx, my)) {
            close();
            return true;
        }
        if (onGrid(mx, my)) {
            gridVisible = !gridVisible;
            return true;
        }
        if (onSnap(mx, my)) {
            snapToGrid = !snapToGrid;
            return true;
        }
        if (onCenter(mx, my)) {
            centerSelected();
            return true;
        }

        MinecraftClient mc = MinecraftClient.getInstance();
        int i = at(mx, my);
        if (i < 0) {
            return super.mouseClicked(click, doubled);
        }
        selected = i;
        if (click.button() == 1) {
            WingConfig.hudOn[i] = !WingConfig.hudOn[i];
            WingConfig.save();
        } else {
            dragging = i;
            dx = (int) mx - HudOverlay.x(mc, i);
            dy = (int) my - HudOverlay.y(mc, i);
            centerXGuide = false;
            centerYGuide = false;
        }
        return true;
    }

    @Override
    public boolean mouseDragged(Click click, double offsetX, double offsetY) {
        if (dragging >= 0) {
            MinecraftClient mc = MinecraftClient.getInstance();
            int widgetW = HudOverlay.width(mc, dragging);
            int widgetH = HudOverlay.height(mc, dragging);
            int maxX = Math.max(0, width - widgetW);
            int maxY = Math.max(0, height - widgetH);
            int nextX = (int) Math.round(click.x()) - dx;
            int nextY = (int) Math.round(click.y()) - dy;

            if (snapToGrid) {
                nextX = Math.round(nextX / (float) SNAP_STEP) * SNAP_STEP;
                nextY = Math.round(nextY / (float) SNAP_STEP) * SNAP_STEP;
            }
            nextX = Math.max(0, Math.min(maxX, nextX));
            nextY = Math.max(0, Math.min(maxY, nextY));

            centerXGuide = Math.abs(nextX + widgetW / 2 - width / 2) <= 5;
            centerYGuide = Math.abs(nextY + widgetH / 2 - height / 2) <= 5;
            if (centerXGuide) {
                nextX = (width - widgetW) / 2;
            }
            if (centerYGuide) {
                nextY = (height - widgetH) / 2;
            }

            WingConfig.hudX[dragging] = nextX;
            WingConfig.hudY[dragging] = nextY;
            return true;
        }
        return super.mouseDragged(click, offsetX, offsetY);
    }

    @Override
    public boolean mouseReleased(Click click) {
        if (dragging >= 0) {
            dragging = -1;
            centerXGuide = false;
            centerYGuide = false;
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
