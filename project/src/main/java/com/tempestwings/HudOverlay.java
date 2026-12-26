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
    private static final int WASD_HEIGHT = 44;
    private static final int MOUSE_WIDTH = 76;
    private static final int MOUSE_HEIGHT = 18;

    // click timestamps (ms) in fixed ring buffers, no allocation per frame
    private static final long[] LEFT = new long[32];
    private static final long[] RIGHT = new long[32];
    private static int leftHead;
    private static int rightHead;
    /** True once the mouse mixin delivered a press; until then (mixin failed to apply) key state is the fallback. */
    private static boolean rawMouse;
    private static boolean leftDown;
    private static boolean rightDown;

    /** A physical mouse press (from the mouse mixin): button 0 is left, 1 is right. Counts real clicks, not key state. */
    public static void click(int button) {
        rawMouse = true;
        if (MinecraftClient.getInstance().currentScreen == null) {
            record(button);
        }
    }

    private static void record(int button) {
        long now = System.currentTimeMillis();
        if (button == 0) {
            LEFT[leftHead++ & 31] = now;
        } else if (button == 1) {
            RIGHT[rightHead++ & 31] = now;
        }
    }

    /**
     * Counts presses of attack / use when they are bound to a keyboard key (mouse buttons arrive through
     * {@link #click}). Runs every frame: sampling once per tick would cap the reading at 10 clicks per second.
     */
    private static void sampleClicks(MinecraftClient mc) {
        boolean l = mc.options.attackKey.isPressed() && !(rawMouse && mouseBound(mc.options.attackKey));
        boolean r = mc.options.useKey.isPressed() && !(rawMouse && mouseBound(mc.options.useKey));
        if (l && !leftDown) {
            record(0);
        }
        if (r && !rightDown) {
            record(1);
        }
        leftDown = l;
        rightDown = r;
    }

    private static boolean mouseBound(net.minecraft.client.option.KeyBinding key) {
        return key.getBoundKeyTranslationKey().startsWith("key.mouse");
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
        if (WingConfig.hudOn[4] || WingConfig.hudOn[7]) {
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
        ctx.fill(0, 0, 2, BASE_HEIGHT, Ui.accent());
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
        ctx.fill(0, WASD_HEIGHT - 1, WASD_WIDTH, WASD_HEIGHT, Ui.accent());

        var options = mc.options;
        drawKey(ctx, mc, 20, 3, "W", options.forwardKey.isPressed());
        drawKey(ctx, mc, 3, 18, "A", options.leftKey.isPressed());
        drawKey(ctx, mc, 20, 18, "S", options.backKey.isPressed());
        drawKey(ctx, mc, 37, 18, "D", options.rightKey.isPressed());
        int space = press(4, options.jumpKey.isPressed());
        ctx.fill(3, 35, 51, 41, space);
        ctx.fill(17, 37, 37, 39, 0xFFB9B9C4);
        matrices.popMatrix();
    }

    /** Fill of key {@code n}: lights at once when pressed and fades out quickly. */
    private static final float[] LIT = new float[7];

    private static int press(int n, boolean down) {
        LIT[n] = down ? 1f : LIT[n] * 0.82f;
        return Ui.lerp(0xFF25252F, Ui.accent(), LIT[n]);
    }

    private static void drawKey(DrawContext ctx, MinecraftClient mc, int x, int y, String label, boolean pressed) {
        int n = "WASD".indexOf(label);
        ctx.fill(x, y, x + 14, y + 14, 0xFF484853);
        ctx.fill(x + 1, y + 1, x + 13, y + 13, press(n, pressed));
        int text = pressed ? Ui.onAccent() : 0xFFB9B9C4;
        ctx.drawText(mc.textRenderer, label, x + 7 - mc.textRenderer.getWidth(label) / 2, y + 3, text, false);
    }

    private static void drawMouse(DrawContext ctx, MinecraftClient mc, int x, int y) {
        var matrices = ctx.getMatrices();
        matrices.pushMatrix();
        matrices.translate(x, y);
        matrices.scale(scale(), scale());

        ctx.fill(0, 0, MOUSE_WIDTH, MOUSE_HEIGHT, 0xD20B0B10);
        ctx.fill(0, 0, MOUSE_WIDTH, 1, 0x664A4A56);
        ctx.fill(0, MOUSE_HEIGHT - 1, MOUSE_WIDTH, MOUSE_HEIGHT, Ui.accent());
        drawMouseButton(ctx, mc, 3, 2, "LMB", mc.options.attackKey.isPressed());
        drawMouseButton(ctx, mc, 39, 2, "RMB", mc.options.useKey.isPressed());
        matrices.popMatrix();
    }

    private static void drawMouseButton(DrawContext ctx, MinecraftClient mc, int x, int y, String label,
                                        boolean pressed) {
        boolean left = label.equals("LMB");
        ctx.fill(x, y, x + 34, y + 14, 0xFF484853);
        ctx.fill(x + 1, y + 1, x + 33, y + 13, press(left ? 5 : 6, pressed));
        int rate = cps(left ? LEFT : RIGHT);
        String shown = rate > 0 ? label.charAt(0) + " " + rate : label;
        int text = pressed ? Ui.onAccent() : 0xFFB9B9C4;
        ctx.drawText(mc.textRenderer, shown, x + 17 - mc.textRenderer.getWidth(shown) / 2, y + 3, text, false);
    }
}
