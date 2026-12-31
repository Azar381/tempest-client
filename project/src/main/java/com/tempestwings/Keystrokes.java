package com.tempestwings;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.option.KeyBinding;

/**
 * The Keystrokes widget: your movement keys (as you bound them), both mouse buttons, jump and sprint. It only reads
 * input, never produces or consumes it. Its theme is its own: changing the client theme leaves it alone unless it is
 * set to follow the HUD theme.
 */
final class Keystrokes {
    private Keystrokes() {}

    static final String[] THEMES = {"Follow HUD Theme", "Tempest Red", "Minimal Monochrome", "Frosted Glass",
            "Neon Edge", "Soft Gradient", "Custom"};
    static final int CUSTOM = 6;

    /** Colours as ARGB; a border of 0 is no border. */
    private record Style(int panel, int idle, int down, int idleText, int downText, int border, boolean glow,
                         boolean gradient) {}

    private static Style style() {
        int panelAlpha = WingConfig.ksPanelAlpha * 255 / 100 << 24;
        return switch (WingConfig.ksTheme) {
            case 1 -> new Style(panelAlpha | 0x0B0B0F, 0xE015151C, 0xFFE3263A, 0xFFF2F2F6, 0xFFFFFFFF, 0, false,
                    false);
            case 2 -> new Style(panelAlpha | 0x000000, 0xC0101010, 0xFFF0F0F0, 0xFFD0D0D0, 0xFF101010, 0xFF606060, false,
                    false);
            case 3 -> new Style(panelAlpha | 0xAFC8E0, 0x48FFFFFF, 0xC8FFFFFF, 0xFFFFFFFF, 0xFF14202C, 0x70FFFFFF, false,
                    true);
            case 4 -> new Style(panelAlpha | 0x04040A, 0xE0080812, 0xFF00E5FF, 0xFF8CF4FF, 0xFF04040A, 0xFF00E5FF, true,
                    false);
            case 5 -> new Style(panelAlpha | 0x201830, 0xD03A2F5C, 0xFFFF8FB1, 0xFFF4EEFF, 0xFF2A1630, 0, false, true);
            case CUSTOM -> new Style(panelAlpha | WingConfig.ksPanel, 0xE0000000 | WingConfig.ksIdle,
                    0xFF000000 | WingConfig.ksDown, 0xFF000000 | WingConfig.ksIdleText,
                    0xFF000000 | WingConfig.ksDownText, WingConfig.ksBorder ? 0xFF000000 | WingConfig.ksBorderRgb : 0,
                    WingConfig.ksGlow, false);
            default -> new Style(panelAlpha | (Ui.theme()[0] & 0xFFFFFF), 0xD025252F, 0xFF000000 | Ui.accent(),
                    0xFFB9B9C4, Ui.onAccent(), 0, false, Ui.glass());
        };
    }

    private static int pad() {
        return WingConfig.ksPanelAlpha > 0 ? 3 : 0;
    }

    private static int inner() {
        return 3 * WingConfig.ksKey + 2 * WingConfig.ksGap;
    }

    private static int bar() {
        return Math.max(10, WingConfig.ksKey * 2 / 3);
    }

    static int width() {
        return inner() + 2 * pad();
    }

    static int height() {
        int k = WingConfig.ksKey;
        int g = WingConfig.ksGap;
        int h = 0;
        if (WingConfig.ksMove) {
            h += 2 * k + 2 * g;
        }
        if (WingConfig.ksMouse) {
            h += k + g;
        }
        if (WingConfig.ksSpace) {
            h += bar() + g;
        }
        if (WingConfig.ksSprint) {
            h += bar() + g;
        }
        return Math.max(bar(), h - g) + 2 * pad();
    }

    /** How lit each key is, 0..1: up, left, down, right, left button, right button, jump, sprint. */
    private static final float[] LIT = new float[8];
    private static final long[] SEEN = new long[8];

    static void draw(DrawContext ctx, MinecraftClient mc, boolean leftHeld, boolean rightHeld) {
        Style s = style();
        int k = WingConfig.ksKey;
        int g = WingConfig.ksGap;
        int r = Math.min(WingConfig.ksRadius, k / 2);
        if (WingConfig.ksPanelAlpha > 0) {
            Ui.rrect(ctx, 0, 0, width(), height(), Math.min(12, r + 2), s.panel);
        }
        var o = mc.options;
        int x = pad();
        int y = pad();
        if (WingConfig.ksMove) {
            cap(ctx, mc, s, 0, x + k + g, y, k, k, r, name(o.forwardKey), o.forwardKey.isPressed());
            y += k + g;
            cap(ctx, mc, s, 1, x, y, k, k, r, name(o.leftKey), o.leftKey.isPressed());
            cap(ctx, mc, s, 2, x + k + g, y, k, k, r, name(o.backKey), o.backKey.isPressed());
            cap(ctx, mc, s, 3, x + 2 * (k + g), y, k, k, r, name(o.rightKey), o.rightKey.isPressed());
            y += k + g;
        }
        if (WingConfig.ksMouse) {
            int half = (inner() - g) / 2;
            cap(ctx, mc, s, 4, x, y, half, k, r, "LMB", leftHeld);
            cap(ctx, mc, s, 5, x + inner() - half, y, half, k, r, "RMB", rightHeld);
            y += k + g;
        }
        if (WingConfig.ksSpace) {
            cap(ctx, mc, s, 6, x, y, inner(), bar(), r, name(o.jumpKey), o.jumpKey.isPressed());
            y += bar() + g;
        }
        if (WingConfig.ksSprint) {
            cap(ctx, mc, s, 7, x, y, inner(), bar(), r, name(o.sprintKey), o.sprintKey.isPressed());
        }
    }

    private static String name(KeyBinding key) {
        String full = key.getBoundKeyLocalizedText().getString();
        return full.replace("Left Shift", "LShift").replace("Right Shift", "RShift").replace("Left Control", "LCtrl")
                .replace("Right Control", "RCtrl").replace("Left Button", "LMB").replace("Right Button", "RMB");
    }

    private static void cap(DrawContext ctx, MinecraftClient mc, Style s, int n, int x, int y, int w, int h, int r,
            String label, boolean down) {
        long now = System.currentTimeMillis();
        float fade = WingConfig.ksAnimate ? (now - SEEN[n]) / 120f : 1f;
        LIT[n] = down ? 1f : Math.max(0f, LIT[n] - fade);
        SEEN[n] = now;
        if (down && WingConfig.ksAnimate) { // a pressed key sinks a little
            x += 1;
            y += 1;
            w -= 2;
            h -= 2;
        }
        if (s.glow && LIT[n] > 0f) {
            for (int g = 3; g >= 1; g--) {
                Ui.rrect(ctx, x - g, y - g, w + 2 * g, h + 2 * g, r + g, Ui.alpha(s.down, 0.12f * LIT[n]));
            }
        }
        Ui.rrect(ctx, x, y, w, h, r, Ui.lerp(s.idle, s.down, LIT[n]));
        if (s.gradient) {
            ctx.fillGradient(x + 2, y + 1, x + w - 2, y + h / 2, 0x30FFFFFF, 0x00FFFFFF);
        }
        if (s.border != 0) {
            Ui.outline(ctx, x, y, w, h, r, s.border);
        }
        float size = WingConfig.ksFont / 100f;
        String shown = Ui.fit(mc.textRenderer, label, (int) ((w - 2) / size));
        var matrices = ctx.getMatrices();
        matrices.pushMatrix();
        matrices.translate(x + w / 2f, y + h / 2f);
        matrices.scale(size, size);
        ctx.drawText(mc.textRenderer, shown, -mc.textRenderer.getWidth(shown) / 2, -4,
                LIT[n] > 0.5f ? s.downText : s.idleText, false);
        matrices.popMatrix();
    }
}
