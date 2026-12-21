package com.tempestwings;

import java.util.IdentityHashMap;
import java.util.Map;

import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;

/**
 * The look of every TEMPEST screen: black and charcoal surfaces with one crimson accent, on a 4 px grid.
 * The menu, the quick panel and the HUD editor all draw through these helpers, so the three match.
 */
final class Ui {
    private Ui() {}

    // ---- palette ----
    static final int BLACK = 0xFF070709;
    static final int PANEL = 0xFF0C0C0F;
    static final int RAIL = 0xFF111115;
    static final int CARD = 0xFF15151A;
    static final int CARD_HOVER = 0xFF1D1D24;
    static final int LINE = 0xFF232329;
    static final int TEXT = 0xFFEDEDF1;
    static final int SUB = 0xFF83838E;
    static final int DIM = 0xFF4E4E58;
    static final int OFF = 0xFF2E2E36;
    static final int SHADOW = 0xFF000000;

    /** The three charcoal bases. One accent colour is used on top of whichever is picked. */
    static final int[][] THEMES = {
            {0xFF070709, 0xFF111115, 0xFF15151A, 0xFF1D1D24, 0xFFEDEDF1, 0xFF83838E},
            {0xFF0B0B0D, 0xFF15151A, 0xFF1B1B21, 0xFF24242B, 0xFFF2F2F5, 0xFF8C8C96},
            {0xFF121214, 0xFF1C1C20, 0xFF232329, 0xFF2C2C34, 0xFFFFFFFF, 0xFF9A9AA4},
    };
    static final String[] THEME_NAMES = {"Obsidian", "Graphite", "Ash"};

    /** Crimson first: the default accent, and the one the design is built around. */
    static final int[] ACCENTS = {0xE3263A, 0xFF6B7A, 0xFF8A3D, 0x3DDC97, 0x5CC8FF, 0xFFD166, 0xE8E8EE, 0x8B7CFF};
    static final String[] ACCENT_NAMES = {"Crimson", "Rose", "Ember", "Mint", "Ice", "Gold", "White", "Aurora"};

    /** 4 px base spacing. */
    static final int GAP = 4;
    static final int PAD = 8;

    static int[] theme() {
        return THEMES[Math.max(0, Math.min(THEMES.length - 1, WingConfig.theme))];
    }

    static int accent() {
        return 0xFF000000 | ACCENTS[Math.max(0, Math.min(ACCENTS.length - 1, WingConfig.accent))];
    }

    /** The accent at a given opacity, for fills behind text. */
    static int accent(float alpha) {
        return alpha(accent(), alpha);
    }

    static int alpha(int rgb, float a) {
        int v = Math.round(255f * Math.max(0f, Math.min(1f, a)));
        return (v << 24) | (rgb & 0xFFFFFF);
    }

    static int lerp(int a, int b, float t) {
        t = Math.max(0f, Math.min(1f, t));
        int aa = Math.round(((a >>> 24) & 255) * (1 - t) + ((b >>> 24) & 255) * t);
        int r = Math.round(((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t);
        int g = Math.round(((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t);
        int bl = Math.round((a & 255) * (1 - t) + (b & 255) * t);
        return (aa << 24) | (r << 16) | (g << 8) | bl;
    }

    /** Rounded rectangle built from horizontal strips: no textures, no widgets, cheap on low-end hardware. */
    static void rrect(DrawContext ctx, int x, int y, int w, int h, int r, int argb) {
        if (w <= 0 || h <= 0) {
            return;
        }
        r = Math.max(0, Math.min(r, Math.min(w, h) / 2));
        if (r == 0) {
            ctx.fill(x, y, x + w, y + h, argb);
            return;
        }
        for (int i = 0; i < r; i++) {
            double dy = r - i - 0.5;
            int inset = r - (int) Math.round(Math.sqrt(r * r - dy * dy));
            ctx.fill(x + inset, y + i, x + w - inset, y + i + 1, argb);
            ctx.fill(x + inset, y + h - i - 1, x + w - inset, y + h - i, argb);
        }
        ctx.fill(x, y + r, x + w, y + h - r, argb);
    }

    static void text(DrawContext ctx, TextRenderer tr, String s, int x, int y, int argb) {
        if ((argb >>> 24) < 8) {
            return;
        }
        ctx.drawText(tr, Lang.tr(s), x, y, argb, WingConfig.textShadow);
    }

    static void textRight(DrawContext ctx, TextRenderer tr, String s, int right, int y, int argb) {
        text(ctx, tr, s, right - tr.getWidth(Lang.tr(s)), y, argb);
    }

    static void textCenter(DrawContext ctx, TextRenderer tr, String s, int cx, int y, int argb) {
        text(ctx, tr, s, cx - tr.getWidth(Lang.tr(s)) / 2, y, argb);
    }

    static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    static String fit(TextRenderer tr, String value, int maxWidth) {
        value = Lang.tr(value);
        if (tr.getWidth(value) <= maxWidth) {
            return value;
        }
        String ellipsis = "...";
        while (!value.isEmpty() && tr.getWidth(value + ellipsis) > maxWidth) {
            value = value.substring(0, value.length() - 1);
        }
        return value.isEmpty() ? ellipsis : value + ellipsis;
    }

    /** Smooth hover light: each row eases towards 1 while the mouse is on it. */
    private static final Map<Object, Float> HOVER = new IdentityHashMap<>();

    static float hover(Object key, boolean over) {
        float target = over ? 1f : 0f;
        float cur = HOVER.getOrDefault(key, 0f);
        cur += (target - cur) * 0.28f;
        if (Math.abs(target - cur) < 0.02f) {
            cur = target;
        }
        HOVER.put(key, cur);
        return cur;
    }

    static void forget() {
        HOVER.clear();
    }

    /** Filled circle from strips, like {@link #rrect}. */
    static void disc(DrawContext ctx, int cx, int cy, int r, int argb) {
        for (int dy = -r; dy < r; dy++) {
            int half = (int) Math.sqrt((double) r * r - (double) dy * dy);
            ctx.fill(cx - half, cy + dy, cx + half, cy + dy + 1, argb);
        }
    }

    /** Soft light under the cursor, clipped to the box: the liquid-glass hover. Stacked discs fake the falloff. */
    static void glow(DrawContext ctx, int x, int y, int w, int h, int mx, int my, int rgb, float strength) {
        ctx.enableScissor(x, y, x + w, y + h);
        for (int i = 0; i < 5; i++) {
            disc(ctx, mx, my, 44 - i * 8, alpha(rgb, strength * 0.07f));
        }
        ctx.disableScissor();
    }

    /** Switch: 30x16 track with a knob that eases across. */
    static void toggle(DrawContext ctx, int x, int y, boolean on, float anim) {
        int acc = accent();
        rrect(ctx, x, y, 30, 16, 8, lerp(OFF, acc, anim));
        int knob = x + 2 + Math.round(16f * anim);
        rrect(ctx, knob, y + 2, 12, 12, 6, on ? 0xFFFFFFFF : 0xFFC9C9D2);
    }

    /** Slider track with the filled part in the accent and a round knob. */
    static void slider(DrawContext ctx, int x, int y, int w, float frac, boolean active) {
        int acc = accent();
        frac = Math.max(0f, Math.min(1f, frac));
        rrect(ctx, x, y, w, 4, 2, OFF);
        int filled = Math.max(4, Math.round(w * frac));
        rrect(ctx, x, y, filled, 4, 2, acc);
        int knob = x + Math.round(w * frac) - 5;
        rrect(ctx, knob - 1, y - 3, 12, 12, 6, active ? alpha(acc, 0.35f) : 0);
        rrect(ctx, knob, y - 2, 10, 10, 5, 0xFFF4F4F8);
    }

    /** Button pill, accent filled, with dark text on light accents. */
    static void button(DrawContext ctx, TextRenderer tr, String label, int x, int y, int w, boolean hot, boolean faint) {
        button(ctx, tr, label, x, y, w, 20, hot, faint);
    }

    static void button(DrawContext ctx, TextRenderer tr, String label, int x, int y, int w, int h, boolean hot,
                       boolean faint) {
        int acc = accent();
        rrect(ctx, x, y, w, h, 3, hot ? acc : alpha(acc, faint ? 0.16f : 0.85f));
        int luma = (3 * (acc >> 16 & 255) + 6 * (acc >> 8 & 255) + (acc & 255)) / 10;
        int text = hot ? (luma > 140 ? 0xFF101014 : 0xFFFFFFFF) : (faint ? 0xFFFFC9CE : 0xFFFFFFFF);
        textCenter(ctx, tr, fit(tr, label, w - 10), x + w / 2, y + (h - 8) / 2, text);
    }
}
