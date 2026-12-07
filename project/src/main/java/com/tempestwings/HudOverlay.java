package com.tempestwings;

import java.time.LocalTime;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.network.PlayerListEntry;

/**
 * The small info boxes. Slots 0-2 keep their original meaning so saved positions survive updates.
 * Positions, visibility and the shared scale live in {@link WingConfig}; {@link HudEditScreen} moves them.
 */
public final class HudOverlay {
    private HudOverlay() {}

    public static final String[] NAMES = {"FPS", "Coordinates", "Speed", "Ping", "CPS", "Game time", "WASD keys",
            "Mouse buttons"};
    private static final int BASE_HEIGHT = 14;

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
                // the integrated server reports 0, which is the honest answer in singleplayer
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
        return Math.round((mc.textRenderer.getWidth(text(mc, i)) + 10) * scale());
    }

    public static int height() {
        return Math.round(BASE_HEIGHT * scale());
    }

    public static void render(DrawContext ctx) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || mc.currentScreen instanceof HudEditScreen) {
            return; // the editor draws the boxes itself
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
        return Math.max(0, Math.min(mc.getWindow().getScaledHeight() - height(), WingConfig.hudY[i]));
    }

    /** Stacked starting layout that does not overlap at any box size. */
    public static void resetPositions() {
        for (int i = 0; i < NAMES.length; i++) {
            WingConfig.hudX[i] = 6;
            WingConfig.hudY[i] = 6 + (height() + 1) * i;
        }
    }

    public static void draw(DrawContext ctx, MinecraftClient mc, int i, boolean highlight) {
        int x = x(mc, i);
        int y = y(mc, i);
        int w = width(mc, i);
        int h = height();
        if (highlight) {
            ctx.fill(x - 1, y - 1, x + w + 1, y + h + 1, 0xFFFFFFFF);
        }
        String text = text(mc, i);
        int unscaledW = mc.textRenderer.getWidth(text) + 10;
        var m = ctx.getMatrices();
        m.pushMatrix();
        m.translate(x, y);
        m.scale(scale(), scale());
        ctx.fill(0, 0, unscaledW, BASE_HEIGHT, 0x99101014);
        ctx.fill(0, 0, 2, BASE_HEIGHT, 0xFFE3263A);
        ctx.drawText(mc.textRenderer, text, 6, 3, 0xFFF2F2F6, true);
        m.popMatrix();
    }
}
