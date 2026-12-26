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
    static final String[] THEME_NAMES = {"Obsidian", "Graphite", "Ash", "Liquid Glass"};
    static final int LIQUID_GLASS = 3;

    /**
     * One Liquid Glass colour scheme: the pane's dark tint, the second tint it fades into, the reflected light, the
     * rim and the accent. All 0xRRGGBB.
     */
    record Glass(String name, int tint, int depth, int light, int rim, int accent) {}

    static final Glass[] GLASSES = {
            new Glass("Crimson Glass", 0x1E070B, 0x6A1020, 0xFFC0C8, 0xFF5568, 0xE3263A),
            new Glass("Arctic Glass", 0x07192A, 0x0F4C6E, 0xD6F6FF, 0x74DCFF, 0x45C4EE),
            new Glass("Aurora Glass", 0x072220, 0x34195E, 0xBFFFF2, 0x55C8EA, 0x2FD3B5),
            new Glass("Amethyst Glass", 0x160A28, 0x45206E, 0xEAD9FF, 0xB894FF, 0x9B6CFF),
            new Glass("Emerald Glass", 0x051E17, 0x0F5138, 0xD4FFEA, 0x62E8AC, 0x2FCF8A),
            new Glass("Rose Glass", 0x260A19, 0x6B1D43, 0xFFDAEA, 0xFF92C0, 0xF2609B),
            new Glass("Sunset Glass", 0x241004, 0x6E300A, 0xFFE4BF, 0xFFAD55, 0xFF8F2B),
            new Glass("Pearl Glass", 0x23252D, 0x585D6D, 0xFFFFFF, 0xE2E8F4, 0xE8ECF4),
    };

    /** A variant being tried on from the picker; -1 when the saved choice applies. */
    static int preview = -1;

    static boolean glass() {
        return preview >= 0 || WingConfig.theme == LIQUID_GLASS;
    }

    static Glass variant() {
        int i = preview >= 0 ? preview : WingConfig.glassVariant;
        return GLASSES[Math.max(0, Math.min(GLASSES.length - 1, i))];
    }

    /** Crimson first: the default accent, and the one the design is built around. */
    static final int[] ACCENTS = {0xE3263A, 0xFF6B7A, 0xFF8A3D, 0x3DDC97, 0x5CC8FF, 0xFFD166, 0xE8E8EE, 0x8B7CFF};
    static final String[] ACCENT_NAMES = {"Crimson", "Rose", "Ember", "Mint", "Ice", "Gold", "White", "Aurora"};

    /** 4 px base spacing. */
    static final int GAP = 4;
    static final int PAD = 8;

    static int[] theme() {
        if (!glass()) {
            return THEMES[Math.max(0, Math.min(THEMES.length - 1, WingConfig.theme))];
        }
        Glass g = variant();
        int frost = lerp(0xFF000000 | g.light, 0xFF000000 | g.depth, 0.72f);
        // base, floating surface, card, card under the mouse, text, secondary text
        return new int[] {0xFF000000 | g.tint, alpha(g.tint, 0.96f), alpha(frost, 0.34f), alpha(frost, 0.55f),
                0xFFF7F8FC, 0xFFC6CAD8};
    }

    /** The accent setting, or the glass variant's own while Liquid Glass is on (the setting is kept). */
    static int accent() {
        if (glass()) {
            return 0xFF000000 | variant().accent;
        }
        return 0xFF000000 | ACCENTS[Math.max(0, Math.min(ACCENTS.length - 1, WingConfig.accent))];
    }

    /** An opaque-enough surface for labels floating over the world. */
    static int surface() {
        return glass() ? alpha(variant().tint, 0.92f) : PANEL;
    }

    private static int inset(int r, int row) {
        double dy = r - row - 0.5;
        return r - (int) Math.round(Math.sqrt(r * r - dy * dy));
    }

    /** A one pixel rounded border that leaves the inside untouched, so it works around translucent fills. */
    static void outline(DrawContext ctx, int x, int y, int w, int h, int r, int argb) {
        if (w <= 1 || h <= 1 || (argb >>> 24) < 4) {
            return;
        }
        r = Math.max(0, Math.min(r, Math.min(w, h) / 2));
        int previous = r == 0 ? 0 : inset(r, 0);
        ctx.fill(x + previous, y, x + w - previous, y + 1, argb);
        ctx.fill(x + previous, y + h - 1, x + w - previous, y + h, argb);
        for (int i = 1; i < r; i++) {
            int in = inset(r, i);
            int run = Math.max(1, previous - in);
            ctx.fill(x + in, y + i, x + in + run, y + i + 1, argb);
            ctx.fill(x + w - in - run, y + i, x + w - in, y + i + 1, argb);
            ctx.fill(x + in, y + h - i - 1, x + in + run, y + h - i, argb);
            ctx.fill(x + w - in - run, y + h - i - 1, x + w - in, y + h - i, argb);
            previous = in;
        }
        int top = Math.max(1, r);
        ctx.fill(x, y + top, x + 1, y + h - top, argb);
        ctx.fill(x + w - 1, y + top, x + w, y + h - top, argb);
    }

    /**
     * A large pane of glass: tinted body, depth gathering at the bottom, light falling from the top, a bright rim and
     * a slow moving glint. {@code solid} is the body's opacity, {@code fade} the screen's own fade-in.
     */
    static void pane(DrawContext ctx, int x, int y, int w, int h, int r, float solid, float fade) {
        Glass g = variant();
        rrect(ctx, x, y, w, h, r, alpha(g.tint, solid * fade));
        ctx.fillGradient(x + 1, y + h / 3, x + w - 1, y + h - r, alpha(g.depth, 0f), alpha(g.depth, 0.55f * fade));
        ctx.fillGradient(x + r, y + 1, x + w - r, y + Math.max(2, h / 4), alpha(g.light, 0.16f * fade),
                alpha(g.light, 0f));
        if (!WingConfig.reducedMotion && w > 120) {
            int at = x + (int) (System.currentTimeMillis() % 9000L / 9000f * (w + 160)) - 80;
            for (int i = 0; i < 40; i += 2) {
                int sx = at + i;
                if (sx >= x + r && sx < x + w - r - 1) {
                    float strength = 0.035f * (1f - Math.abs(i - 20) / 20f);
                    ctx.fill(sx, y + 1, sx + 2, y + h - 1, alpha(g.light, strength * fade));
                }
            }
        }
        outline(ctx, x, y, w, h, r, alpha(g.rim, 0.55f * fade));
        ctx.fill(x + r, y + 1, x + w - r, y + 2, alpha(g.light, 0.40f * fade));
    }

    /** What makes a small card read as glass: a lit top edge and a rim that brightens under the mouse. */
    static void shine(DrawContext ctx, int x, int y, int w, int h, int r, float light, float fade) {
        Glass g = variant();
        outline(ctx, x, y, w, h, r, alpha(g.rim, (0.22f + 0.45f * light) * fade));
        ctx.fill(x + r, y + 1, x + w - r, y + 2, alpha(g.light, (0.18f + 0.22f * light) * fade));
    }

    /** Border of a selected card: filled behind opaque cards, a line on glass, where a fill would show through. */
    static void ring(DrawContext ctx, int x, int y, int w, int h, int r, int argb) {
        if (glass()) {
            outline(ctx, x, y, w, h, r, argb);
        } else {
            rrect(ctx, x, y, w, h, r, argb);
        }
    }

    /** The accent at a given opacity, for fills behind text. */
    static int accent(float alpha) {
        return alpha(accent(), alpha);
    }

    /** Text or knob colour on an accent fill: white vanishes on the near-white ones (White, Gold, Pearl Glass). */
    static int onAccent() {
        return luma(accent()) > 200 ? 0xFF101014 : 0xFFFFFFFF;
    }

    private static int luma(int rgb) {
        return (3 * (rgb >> 16 & 255) + 6 * (rgb >> 8 & 255) + (rgb & 255)) / 10;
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
        if (WingConfig.reducedMotion) {
            return target;
        }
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
        rrect(ctx, x, y, 30, 16, 8, lerp(glass() ? 0x40FFFFFF : OFF, acc, anim));
        if (glass()) {
            shine(ctx, x, y, 30, 16, 8, anim, 1f);
        }
        int knob = x + 2 + Math.round(16f * anim);
        rrect(ctx, knob, y + 2, 12, 12, 6, on ? onAccent() : 0xFFC9C9D2);
    }

    /** Slider track with the filled part in the accent and a round knob. */
    static void slider(DrawContext ctx, int x, int y, int w, float frac, boolean active) {
        int acc = accent();
        frac = Math.max(0f, Math.min(1f, frac));
        rrect(ctx, x, y, w, 4, 2, glass() ? 0x40FFFFFF : OFF);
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
        int r = glass() ? Math.min(7, h / 2) : 3;
        rrect(ctx, x, y, w, h, r, hot ? acc : alpha(acc, faint ? 0.16f : 0.85f));
        boolean onAccent = hot || (!faint && glass());
        int text = onAccent ? (luma(acc) > 140 ? 0xFF101014 : 0xFFFFFFFF)
                : faint ? (glass() ? 0xFF000000 | variant().light : 0xFFFFC9CE) : 0xFFFFFFFF;
        if (glass()) {
            ctx.fillGradient(x + 2, y + 1, x + w - 2, y + h / 2, 0x40FFFFFF, 0x08FFFFFF);
            shine(ctx, x, y, w, h, r, hot ? 1f : 0f, 1f);
        }
        textCenter(ctx, tr, fit(tr, label, w - 10), x + w / 2, y + (h - 8) / 2, text);
    }
}
