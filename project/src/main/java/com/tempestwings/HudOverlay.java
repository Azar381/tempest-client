package com.tempestwings;

import java.time.LocalTime;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.network.PlayerListEntry;

/**
 * Compact HUD widgets. Text boxes retain their original layout, while WASD and mouse buttons
 * use individual keycaps so pressed states are easier to read at a glance.
 */
public final class HudOverlay {
    private HudOverlay() {}

    public static final String[] NAMES = {"FPS", "Coordinates", "Speed", "Ping", "CPS", "Game time", "WASD keys",
            "Mouse buttons"};
    private static final int BASE_HEIGHT = 14;
    private static final int WASD_WIDTH = 54;
    private static final int WASD_HEIGHT = 34;
    private static final int MOUSE_WIDTH = 76;
    private static final int MOUSE_HEIGHT = 18;

    // click timestamps (ms) in fixed ring buffers, no allocation per frame
    private static final long[] LEFT = new long[32];
    private static final long[] RIGHT = new long[32];
    private static int leftHead;
    private static int rightHead;
    private static boolean leftDown;
    private static boolean rightDown;

    /**
     * Counts key presses (rising edges) for the CPS box. Runs every frame: sampling once per tick would cap the
     * reading at 10 clicks per second.
     */
    private static void sampleClicks(MinecraftClient mc) {
        boolean l = mc.options.attackKey.isPressed();
        boolean r = mc.options.useKey.isPressed();
        long now = System.currentTimeMillis();
        if (l && !leftDown) {
            LEFT[leftHead++ & 31] = now;
        }
        if (r && !rightDown) {
            RIGHT[rightHead++ & 31] = now;
        }
        leftDown = l;
        rightDown = r;
    }

    private static int cps(long[] ring) {
        long cutoff = System.currentTimeMillis() - 1000L;
        int n = 0;
        for (long t : ring) {
            if (t > cutoff) {
                n++;
            }
        }
        return n;
    }

    private static char key(boolean down, char c) {
        return down ? c : '-';
    }

    public static String text(MinecraftClient mc, int i) {
        ClientPlayerEntity p = mc.player;
        switch (i) {
            case 0:
                return mc.getCurrentFps() + " FPS";
            case 1:
                return p == null ? "X Y Z" : String.format("%d %d %d", (int) Math.floor(p.getX()),
                        (int) Math.floor(p.getY()), (int) Math.floor(p.getZ()));
            case 2:
                return p == null ? "0.0 b/s" : String.format("%.1f b/s", p.getVelocity().horizontalLength() * 20.0);
            case 3: {
                PlayerListEntry e = p == null || mc.getNetworkHandler() == null ? null
                        : mc.getNetworkHandler().getPlayerListEntry(p.getUuid());
                return (e == null ? 0 : e.getLatency()) + " ms";
            }
            case 4:
                return cps(LEFT) + " | " + cps(RIGHT) + " CPS";
            case 5:
                return String.format("%02d:%02d", LocalTime.now().getHour(), LocalTime.now().getMinute());
            case 6: {
                var o = mc.options;
                return "" + key(o.forwardKey.isPressed(), 'W') + ' ' + key(o.leftKey.isPressed(), 'A') + ' '
                        + key(o.backKey.isPressed(), 'S') + ' ' + key(o.rightKey.isPressed(), 'D');
            }
            default: {
                var o = mc.options;
                return (o.attackKey.isPressed() ? "[LMB]" : " LMB ") + ' ' + (o.useKey.isPressed() ? "[RMB]" : " RMB ");
            }
        }
    }

    private static float scale() {
        return WingConfig.hudScalePct / 100f;
    }

    public static int width(MinecraftClient mc, int i) {
        int base = switch (i) {
            case 6 -> WASD_WIDTH;
            case 7 -> MOUSE_WIDTH;
            default -> mc.textRenderer.getWidth(text(mc, i)) + 10;
        };
        return Math.round(base * scale());
    }

    public static int height(MinecraftClient mc, int i) {
        int base = switch (i) {
            case 6 -> WASD_HEIGHT;
            case 7 -> MOUSE_HEIGHT;
            default -> BASE_HEIGHT;
        };
        return Math.round(base * scale());
    }

    public static void render(DrawContext ctx) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || mc.currentScreen instanceof HudEditScreen) {
            return;
        }
        if (WingConfig.hudOn[4]) {
            sampleClicks(mc);
        }
        for (int i = 0; i < NAMES.length; i++) {
            if (WingConfig.hudOn[i]) {
                draw(ctx, mc, i, false);
            }
        }
    }

    /** Saved position pulled back on screen (the window or GUI scale may have shrunk since it was placed). */
    public static int x(MinecraftClient mc, int i) {
        return Math.max(0, Math.min(mc.getWindow().getScaledWidth() - width(mc, i), WingConfig.hudX[i]));
    }

    public static int y(MinecraftClient mc, int i) {
        return Math.max(0, Math.min(mc.getWindow().getScaledHeight() - height(mc, i), WingConfig.hudY[i]));
    }

    /** Stacked starting layout; wraps to a new column when the screen is too short. */
    public static void resetPositions() {
        MinecraftClient mc = MinecraftClient.getInstance();
        int x = 6;
        int y = 6;
        int column = 0;
        for (int i = 0; i < NAMES.length; i++) {
            if (y + height(mc, i) > mc.getWindow().getScaledHeight()) {
                x += column + 2;
                y = 6;
                column = 0;
            }
            WingConfig.hudX[i] = x;
            WingConfig.hudY[i] = y;
            column = Math.max(column, width(mc, i));
            y += height(mc, i) + 2;
        }
    }

    public static void draw(DrawContext ctx, MinecraftClient mc, int i, boolean highlight) {
        int x = x(mc, i);
        int y = y(mc, i);
        int w = width(mc, i);
        int h = height(mc, i);
        if (highlight) {
            ctx.fill(x - 1, y - 1, x + w + 1, y + h + 1, 0xFFFFFFFF);
        }
        if (i == 6) {
            drawWasd(ctx, mc, x, y);
            return;
        }
        if (i == 7) {
            drawMouse(ctx, mc, x, y);
            return;
        }

        String value = text(mc, i);
        int unscaledW = mc.textRenderer.getWidth(value) + 10;
        var matrices = ctx.getMatrices();
        matrices.pushMatrix();
        matrices.translate(x, y);
        matrices.scale(scale(), scale());
        ctx.fill(0, 0, unscaledW, BASE_HEIGHT, 0x99101014);
        ctx.fill(0, 0, 2, BASE_HEIGHT, 0xFFE3263A);
        ctx.drawText(mc.textRenderer, value, 6, 3, 0xFFF2F2F6, true);
        matrices.popMatrix();
    }

    private static void drawWasd(DrawContext ctx, MinecraftClient mc, int x, int y) {
        var matrices = ctx.getMatrices();
        matrices.pushMatrix();
        matrices.translate(x, y);
        matrices.scale(scale(), scale());

        ctx.fill(0, 0, WASD_WIDTH, WASD_HEIGHT, 0xD20B0B10);
        ctx.fill(0, 0, WASD_WIDTH, 1, 0x664A4A56);
        ctx.fill(0, WASD_HEIGHT - 1, WASD_WIDTH, WASD_HEIGHT, 0xFFE3263A);

        var options = mc.options;
        drawKey(ctx, mc, 20, 3, "W", options.forwardKey.isPressed());
        drawKey(ctx, mc, 3, 18, "A", options.leftKey.isPressed());
        drawKey(ctx, mc, 20, 18, "S", options.backKey.isPressed());
        drawKey(ctx, mc, 37, 18, "D", options.rightKey.isPressed());
        matrices.popMatrix();
    }

    private static void drawKey(DrawContext ctx, MinecraftClient mc, int x, int y, String label, boolean pressed) {
        int fill = pressed ? 0xFFE3263A : 0xFF25252F;
        int edge = pressed ? 0xFFFF8290 : 0xFF484853;
        ctx.fill(x, y, x + 14, y + 14, edge);
        ctx.fill(x + 1, y + 1, x + 13, y + 13, fill);
        int text = pressed ? 0xFFFFFFFF : 0xFFB9B9C4;
        ctx.drawText(mc.textRenderer, label, x + 7 - mc.textRenderer.getWidth(label) / 2, y + 3, text, false);
    }

    private static void drawMouse(DrawContext ctx, MinecraftClient mc, int x, int y) {
        var matrices = ctx.getMatrices();
        matrices.pushMatrix();
        matrices.translate(x, y);
        matrices.scale(scale(), scale());

        ctx.fill(0, 0, MOUSE_WIDTH, MOUSE_HEIGHT, 0xD20B0B10);
        ctx.fill(0, 0, MOUSE_WIDTH, 1, 0x664A4A56);
        ctx.fill(0, MOUSE_HEIGHT - 1, MOUSE_WIDTH, MOUSE_HEIGHT, 0xFFE3263A);
        drawMouseButton(ctx, mc, 3, 2, "LMB", mc.options.attackKey.isPressed());
        drawMouseButton(ctx, mc, 39, 2, "RMB", mc.options.useKey.isPressed());
        matrices.popMatrix();
    }

    private static void drawMouseButton(DrawContext ctx, MinecraftClient mc, int x, int y, String label,
                                        boolean pressed) {
        int fill = pressed ? 0xFFE3263A : 0xFF25252F;
        int edge = pressed ? 0xFFFF8290 : 0xFF484853;
        ctx.fill(x, y, x + 34, y + 14, edge);
        ctx.fill(x + 1, y + 1, x + 33, y + 13, fill);
        int text = pressed ? 0xFFFFFFFF : 0xFFB9B9C4;
        ctx.drawText(mc.textRenderer, label, x + 17 - mc.textRenderer.getWidth(label) / 2, y + 3, text, false);
    }
}
