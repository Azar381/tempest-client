package com.tempestwings;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.option.Perspective;

/** Custom crosshair, drawn instead of the vanilla one in first person with its own small attack-cooldown bar. */
public final class CrosshairHud {
    private CrosshairHud() {}

    public static final String[] STYLES = {"Cross", "Dot", "Circle", "Cross + dot"};

    public static boolean active() {
        // outside first person (and in spectator) the vanilla element keeps its own behaviour
        MinecraftClient mc = MinecraftClient.getInstance();
        return WingConfig.xhOn && mc.player != null && !mc.player.isSpectator()
                && mc.options.getPerspective() == Perspective.FIRST_PERSON;
    }

    public static void render(DrawContext ctx) {
        int cx = ctx.getScaledWindowWidth() / 2;
        int cy = ctx.getScaledWindowHeight() / 2;
        for (int pass = 0; pass < 2; pass++) {
            if (pass == 0 && !WingConfig.xhOutline) {
                continue;
            }
            int color = pass == 0 ? 0xFF000000 : 0xFF000000 | VisualFx.rgb(WingConfig.xhColor);
            int grow = pass == 0 ? 1 : 0;
            switch (WingConfig.xhStyle) {
                case 1 -> dot(ctx, cx, cy, color, grow);
                case 2 -> circle(ctx, cx, cy, color, grow);
                case 3 -> {
                    cross(ctx, cx, cy, color, grow);
                    dot(ctx, cx, cy, color, grow);
                }
                default -> cross(ctx, cx, cy, color, grow);
            }
        }
        cooldown(ctx, cx, cy + WingConfig.xhGap + WingConfig.xhSize + 5);
    }

    /** The vanilla attack indicator goes away with the vanilla crosshair, so draw a small charge bar instead. */
    private static void cooldown(DrawContext ctx, int cx, int y) {
        MinecraftClient mc = MinecraftClient.getInstance();
        float charge = mc.player == null ? 1f : mc.player.getAttackCooldownProgress(0f);
        if (charge >= 1f) {
            return;
        }
        ctx.fill(cx - 8, y, cx + 8, y + 2, 0x80000000);
        ctx.fill(cx - 8, y, cx - 8 + Math.round(16f * charge), y + 2, 0xFF000000 | VisualFx.rgb(WingConfig.xhColor));
    }

    private static void box(DrawContext ctx, int x1, int y1, int x2, int y2, int color, int grow) {
        ctx.fill(x1 - grow, y1 - grow, x2 + grow, y2 + grow, color);
    }

    private static void cross(DrawContext ctx, int cx, int cy, int color, int grow) {
        int t = WingConfig.xhThick;
        int g = WingConfig.xhGap;
        int s = WingConfig.xhSize;
        int lo = -(t / 2);
        int hi = lo + t;
        box(ctx, cx + lo - g - s, cy + lo, cx + lo - g, cy + hi, color, grow);
        box(ctx, cx + hi + g, cy + lo, cx + hi + g + s, cy + hi, color, grow);
        box(ctx, cx + lo, cy + lo - g - s, cx + hi, cy + lo - g, color, grow);
        box(ctx, cx + lo, cy + hi + g, cx + hi, cy + hi + g + s, color, grow);
    }

    private static void dot(DrawContext ctx, int cx, int cy, int color, int grow) {
        int t = Math.max(2, WingConfig.xhThick);
        int lo = -(t / 2);
        box(ctx, cx + lo, cy + lo, cx + lo + t, cy + lo + t, color, grow);
    }

    private static void circle(DrawContext ctx, int cx, int cy, int color, int grow) {
        int t = WingConfig.xhThick;
        int r = WingConfig.xhSize + WingConfig.xhGap;
        int lo = -(t / 2);
        int steps = Math.max(16, r * 8);
        for (int i = 0; i < steps; i++) {
            double a = Math.PI * 2.0 * i / steps;
            int x = cx + (int) Math.round(Math.cos(a) * r) + lo;
            int y = cy + (int) Math.round(Math.sin(a) * r) + lo;
            box(ctx, x, y, x + t, y + t, color, grow);
        }
    }
}
