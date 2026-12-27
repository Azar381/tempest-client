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
            "Mouse buttons", "Attack/use keys"};
    private static final int BASE_HEIGHT = 14;
    private static final int WASD_WIDTH = 54;
    private static final int WASD_HEIGHT = 44;
    private static final int MOUSE_WIDTH = 76;
    private static final int MOUSE_HEIGHT = 18;

    // Physical mouse clicks and attack / use key presses are counted apart: a key bound to the keyboard is not a
    // click, and a click while attack is rebound is not an attack. Timestamps (ms) in fixed rings, nothing per frame.
    private static final int LEFT = 0;
    private static final int RIGHT = 1;
    private static final int ATTACK = 2;
    private static final int USE = 3;
    private static final long[][] PRESSES = new long[4][32];
    private static final int[] HEADS = new int[4];
    /** True once the mouse mixin delivered a button; until then (mixin failed to apply) key state is the fallback. */
    private static boolean rawMouse;
    private static final boolean[] MOUSE_HELD = new boolean[2];
    private static boolean attackDown;
    private static boolean useDown;

    /** A physical mouse button going down or up (from the mouse mixin): 0 is left, 1 is right. */
    public static void mouse(int button, boolean down) {
        rawMouse = true;
        if (button != LEFT && button != RIGHT) {
            return;
        }
        MOUSE_HELD[button] = down;
        if (down && MinecraftClient.getInstance().currentScreen == null) {
            record(button);
        }
    }

    /** Every attack key press since start; training counts swings with it. */
    static int attackPresses;

    private static void record(int ring) {
        if (ring == ATTACK && MinecraftClient.getInstance().currentScreen == null) {
            attackPresses++;
        }
        PRESSES[ring][HEADS[ring]++ & 31] = System.currentTimeMillis();
    }

    /**
     * Counts attack / use key presses, however they are bound. Runs every frame: sampling once per tick would cap the
     * reading at 10 per second.
     */
    private static void sampleClicks(MinecraftClient mc) {
        boolean a = mc.options.attackKey.isPressed();
        boolean u = mc.options.useKey.isPressed();
        if (a && !attackDown) {
            record(ATTACK);
            if (!rawMouse && mouseBound(mc.options.attackKey)) {
                record(LEFT);
            }
        }
        if (u && !useDown) {
            record(USE);
            if (!rawMouse && mouseBound(mc.options.useKey)) {
                record(RIGHT);
            }
        }
        attackDown = a;
        useDown = u;
    }

    private static boolean mouseHeld(MinecraftClient mc, int button) {
        return rawMouse ? MOUSE_HELD[button]
                : (button == LEFT ? mc.options.attackKey : mc.options.useKey).isPressed();
    }

    private static boolean mouseBound(net.minecraft.client.option.KeyBinding key) {
        return key.getBoundKeyTranslationKey().startsWith("key.mouse");
    }

    private static int rate(int ring) {
        long cutoff = System.currentTimeMillis() - 1000L;
        int n = 0;
        for (long t : PRESSES[ring]) {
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
                return rate(LEFT) + " | " + rate(RIGHT) + " CPS";
            case 5:
                return String.format("%02d:%02d", LocalTime.now().getHour(), LocalTime.now().getMinute());
            case 6: {
                var o = mc.options;
                return "" + key(o.forwardKey.isPressed(), 'W') + ' ' + key(o.leftKey.isPressed(), 'A') + ' '
                        + key(o.backKey.isPressed(), 'S') + ' ' + key(o.rightKey.isPressed(), 'D');
            }
            case 7:
                return (mouseHeld(mc, LEFT) ? "[LMB]" : " LMB ") + ' ' + (mouseHeld(mc, RIGHT) ? "[RMB]" : " RMB ");
            default:
                return "Attack " + rate(ATTACK) + " | Use " + rate(USE) + " /s";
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
        sampleClicks(mc); // every frame, shown or not: training counts swings from it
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
        drawMouseButton(ctx, mc, 3, 2, "LMB", mouseHeld(mc, LEFT));
        drawMouseButton(ctx, mc, 39, 2, "RMB", mouseHeld(mc, RIGHT));
        matrices.popMatrix();
    }

    private static void drawMouseButton(DrawContext ctx, MinecraftClient mc, int x, int y, String label,
                                        boolean pressed) {
        boolean left = label.equals("LMB");
        ctx.fill(x, y, x + 34, y + 14, 0xFF484853);
        ctx.fill(x + 1, y + 1, x + 33, y + 13, press(left ? 5 : 6, pressed));
        int rate = rate(left ? LEFT : RIGHT);
        String shown = rate > 0 ? label.charAt(0) + " " + rate : label;
        int text = pressed ? Ui.onAccent() : 0xFFB9B9C4;
        ctx.drawText(mc.textRenderer, shown, x + 17 - mc.textRenderer.getWidth(shown) / 2, y + 3, text, false);
    }
}
