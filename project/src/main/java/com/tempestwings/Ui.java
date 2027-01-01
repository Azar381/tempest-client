package com.tempestwings;

import java.util.IdentityHashMap;
import java.util.Map;

import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;

/**
 * The look of every TEMPEST screen: black and charcoal surfaces with one crimson accent, on a 4 px grid.
 * The menu, the studio menu and the HUD editor all draw through these helpers, so the three match.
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
            new Glass("Smoke Glass", 0x0B0B0E, 0x2C2C36, 0xE6E6F0, 0x9A9AAC, 0xB9BCCB),
            new Glass("Sakura Glass", 0x2A0F1D, 0x8A3F66, 0xFFF0F6, 0xFFB7D5, 0xFF8FC0),
            new Glass("Ocean Glass", 0x040E2B, 0x12307E, 0xD3E2FF, 0x6F9BFF, 0x4C7DFF),
            new Glass("Lava Glass", 0x1C0602, 0x7A2204, 0xFFD6B8, 0xFF7038, 0xFF5418),
            new Glass("Forest Glass", 0x0C1706, 0x2F4E16, 0xEAFFD2, 0xA6DA62, 0x8FCB3C),
            new Glass("Midnight Glass", 0x05061A, 0x1B1F52, 0xD9DCFF, 0x7C84E8, 0x6A74F0),
            new Glass("Candy Glass", 0x1F0A2C, 0x0F4F63, 0xFFE3FB, 0xFF9DEB, 0xFF6FD8),
            new Glass("Gold Glass", 0x1D1503, 0x66490B, 0xFFF0C2, 0xFFD666, 0xFFC229),
    };

    /** How the glass is made; every colour works with every finish. */
    static final String[] FINISHES = {"Frosted", "Clear", "Neon", "Flow"};
    static final int CLEAR = 1;
    static final int NEON = 2;
    /** Drifts between the chosen colour and the next one. */
    static final int FLOW = 3;
    private static Glass flow;
    private static long flowStep = -1;
    private static int flowFrom = -1;

    /** A variant being tried on from the picker; -1 when the saved choice applies. */
    static int preview = -1;

    static boolean glass() {
        return preview >= 0 || WingConfig.theme == LIQUID_GLASS;
    }

    static Glass variant() {
        int i = preview >= 0 ? preview : WingConfig.glassVariant;
        i = Math.max(0, Math.min(GLASSES.length - 1, i));
        if (preview < 0 && WingConfig.tintOn) {
            return tinted(GLASSES[i]);
        }
        if (WingConfig.glassFinish != FLOW || motion() == 0f) {
            return GLASSES[i];
        }
        long step = System.currentTimeMillis() / 50L; // asked many times a frame: mix at most 20 times a second
        if (step != flowStep || i != flowFrom) {
            flowStep = step;
            flowFrom = i;
            Glass a = GLASSES[i];
            Glass b = GLASSES[(i + 1) % GLASSES.length];
            float t = (float) (0.5 - 0.5 * Math.cos(step % 240L / 240.0 * 2 * Math.PI)); // there and back in 12 s
            flow = new Glass(a.name(), lerp(a.tint, b.tint, t), lerp(a.depth, b.depth, t), lerp(a.light, b.light, t),
                    lerp(a.rim, b.rim, t), lerp(a.accent, b.accent, t));
        }
        return flow;
    }

    private static Glass tinted;
    private static Glass tintedFrom;

    /** The glass colour with the player's own background and panel colours poured into it. */
    private static Glass tinted(Glass g) {
        if (g != tintedFrom || tinted.tint != WingConfig.bgRgb || tinted.depth != WingConfig.panelRgb) {
            tintedFrom = g;
            tinted = new Glass(g.name(), WingConfig.bgRgb, WingConfig.panelRgb, g.light(), g.rim(), g.accent());
        }
        return tinted;
    }

    /** Crimson first: the default accent, and the one the design is built around. */
    static final int[] ACCENTS = {0xE3263A, 0xFF6B7A, 0xFF8A3D, 0x3DDC97, 0x5CC8FF, 0xFFD166, 0xE8E8EE, 0x8B7CFF};
    static final String[] ACCENT_NAMES = {"Crimson", "Rose", "Ember", "Mint", "Ice", "Gold", "White", "Aurora", "Custom"};

    /** 4 px base spacing. */
    static final int GAP = 4;
    static final int PAD = 8;

    static int[] theme() {
        if (!glass()) {
            int[] base = THEMES[Math.max(0, Math.min(THEMES.length - 1, WingConfig.theme))];
            if (!WingConfig.tintOn) {
                return base;
            }
            int panel = 0xFF000000 | WingConfig.panelRgb;
            return new int[] {0xFF000000 | WingConfig.bgRgb, panel, lerp(panel, 0xFFFFFFFF, 0.035f),
                    lerp(panel, 0xFFFFFFFF, 0.085f), base[4], base[5]};
        }
        Glass g = variant();
        int frost = lerp(0xFF000000 | g.light, 0xFF000000 | g.depth, 0.72f);
        // base, floating surface, card, card under the mouse, text, secondary text
        return new int[] {0xFF000000 | g.tint, alpha(g.tint, 0.96f), alpha(frost, 0.34f), alpha(frost, 0.55f),
                0xFFF7F8FC, 0xFFC6CAD8};
    }

    /** The accent setting, or the glass variant's own while Liquid Glass is on (the setting is kept). */
    static int accent() {
        if (WingConfig.accent == ACCENTS.length && preview < 0) {
            return 0xFF000000 | WingConfig.accentRgb; // the custom colour wins over the glass colour's own
        }
        if (glass()) {
            return 0xFF000000 | variant().accent;
        }
        return 0xFF000000 | ACCENTS[Math.max(0, Math.min(ACCENTS.length - 1, WingConfig.accent))];
    }

    /** An opaque-enough surface for labels floating over the world. */
    static int surface() {
        return glass() ? alpha(variant().tint, 0.92f) : WingConfig.tintOn ? theme()[1] : PANEL;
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
     * A large pane of glass: tinted body, depth gathering at the bottom, light falling from the top, a double rim that
     * reads as thickness and a slow slanting glint. {@code solid} is the body's opacity, {@code fade} the fade-in.
     */
    static void pane(DrawContext ctx, int x, int y, int w, int h, int r, float solid, float fade) {
        Glass g = variant();
        if (WingConfig.glassFinish == CLEAR) {
            solid *= 0.7f;
        } else if (WingConfig.glassFinish == NEON) {
            for (int i = 4; i >= 1; i--) {
                outline(ctx, x - i, y - i, w + 2 * i, h + 2 * i, r + i, alpha(accent(), (0.34f - 0.07f * i) * fade));
            }
        }
        rrect(ctx, x, y, w, h, r, alpha(g.tint, solid * fade));
        ctx.fillGradient(x + 1, y + h / 3, x + w - 1, y + h - r, alpha(g.depth, 0f), alpha(g.depth, 0.60f * fade));
        ctx.fillGradient(x + r, y + 1, x + w - r, y + Math.max(2, h / 4), alpha(g.light, 0.20f * fade),
                alpha(g.light, 0f));
        if (motion() > 0f && w > 120) {
            int at = x + (int) (System.currentTimeMillis() % 9000L / 9000f * (w + h + 160)) - 80;
            for (int row = 1; row < h - 1; row += 12) { // coarse steps: cheap on phones
                for (int i = 0; i < 40; i += 8) {
                    int sx = at + i - row / 2;
                    if (sx >= x + r && sx < x + w - r - 8) {
                        float strength = 0.040f * (1f - Math.abs(i - 16) / 24f);
                        ctx.fill(sx, y + row, sx + 8, y + Math.min(row + 12, h - 1), alpha(g.light, strength * fade));
                    }
                }
            }
        }
        outline(ctx, x, y, w, h, r, alpha(g.rim, 0.60f * fade));
        outline(ctx, x + 1, y + 1, w - 2, h - 2, r - 1, alpha(g.light, 0.10f * fade));
        ctx.fill(x + r, y + 1, x + w - r, y + 2, alpha(g.light, 0.45f * fade));
    }

    /** What makes a small card read as glass: a lit top edge and a rim that brightens under the finger. */
    static void shine(DrawContext ctx, int x, int y, int w, int h, int r, float light, float fade) {
        Glass g = variant();
        outline(ctx, x, y, w, h, r, alpha(g.rim, (0.22f + 0.45f * light) * fade));
        ctx.fill(x + r, y + 1, x + w - r, y + 2, alpha(g.light, (0.18f + 0.22f * light) * fade));
    }

    /**
     * The one card everything sits on: a glass pebble with a reflection, a shaded lower edge and the tap ripple under
     * Liquid Glass, a plain rounded fill otherwise. {@code light} is 0 at rest and 1 when pointed at.
     */
    static void card(DrawContext ctx, int x, int y, int w, int h, int r, float light, float fade) {
        if (!glass()) {
            int[] th = theme();
            rrect(ctx, x, y, w, h, r, faded(lerp(th[2], th[3], light), fade));
            ripple(ctx, x, y, w, h, 0xFFFFFF, fade);
            return;
        }
        Glass g = variant();
        int body = switch (WingConfig.glassFinish) {
            case CLEAR -> alpha(g.light, (0.06f + 0.09f * light) * fade);
            case NEON -> alpha(g.tint, (0.62f + 0.14f * light) * fade);
            default -> alpha(lerp(g.light, g.depth, 0.72f), (0.30f + 0.24f * light) * fade);
        };
        rrect(ctx, x, y, w, h, r, body);
        if (w > 2 * r) {
            ctx.fillGradient(x + r, y + 1, x + w - r, y + Math.max(2, h * 45 / 100),
                    alpha(g.light, (0.10f + 0.08f * light) * fade), alpha(g.light, 0f));
            ctx.fill(x + r, y + h - 2, x + w - r, y + h - 1, alpha(0, 0.22f * fade));
        }
        shine(ctx, x, y, w, h, r, light, fade);
        if (WingConfig.glassFinish == NEON) {
            outline(ctx, x + 1, y + 1, w - 2, h - 2, r - 1, alpha(accent(), (0.22f + 0.50f * light) * fade));
        }
        ripple(ctx, x, y, w, h, g.light, fade);
    }

    /** The sheet a section's settings rest on: quieter than a card, so the cards and controls stay in front. */
    static void group(DrawContext ctx, int x, int y, int w, int h, int r, float fade) {
        if (!glass()) {
            rrect(ctx, x, y, w, h, r, alpha(theme()[1], 0.55f * fade));
            return;
        }
        Glass g = variant();
        rrect(ctx, x, y, w, h, r, alpha(g.light, (WingConfig.glassFinish == CLEAR ? 0.045f : 0.075f) * fade));
        ctx.fillGradient(x + r, y + 1, x + w - r, y + Math.min(h, 22), alpha(g.light, 0.09f * fade), alpha(g.light, 0f));
        outline(ctx, x, y, w, h, r, alpha(g.rim, (WingConfig.glassFinish == NEON ? 0.55f : 0.26f) * fade));
        ctx.fill(x + r, y + 1, x + w - r, y + 2, alpha(g.light, 0.22f * fade));
    }

    /** A box floating over the world (HUD, exercise overlay): glass, or the classic flat fill. */
    static void hud(DrawContext ctx, int x, int y, int w, int h, int classic) {
        if (!glass()) {
            ctx.fill(x, y, x + w, y + h, classic);
            return;
        }
        Glass g = variant();
        rrect(ctx, x, y, w, h, 4, alpha(g.tint, WingConfig.glassFinish == CLEAR ? 0.45f : 0.62f));
        ctx.fillGradient(x + 4, y + 1, x + w - 4, y + h / 2, alpha(g.light, 0.18f), alpha(g.light, 0f));
        shine(ctx, x, y, w, h, 4, WingConfig.glassFinish == NEON ? 1f : 0.2f, 1f);
    }

    // ---- motion ----
    /** Animation strength: 0 is still, 1 the designed durations. */
    static float motion() {
        return WingConfig.reducedMotion ? 0f : WingConfig.motionPct / 100f;
    }

    /** How far to move towards a target after {@code ms}, so animations run alike at any frame rate. */
    static float follow(float ms, float tau) {
        float m = motion();
        return m <= 0f ? 1f : 1f - (float) Math.exp(-Math.max(0f, Math.min(100f, ms)) / (tau * m));
    }

    static float easeOut(float t) {
        float left = 1f - Math.max(0f, Math.min(1f, t));
        return 1f - left * left * left;
    }

    /** 0 to 1 for item {@code index} of what appeared at {@code since}: each starts just after the one above. */
    static float entrance(long since, int index) {
        float m = motion();
        return m <= 0f ? 1f : easeOut((System.currentTimeMillis() - since - Math.min(index, 8) * 22f * m) / (220f * m));
    }

    private static double tapX;
    private static double tapY;
    private static long tapAt;

    /** A finger or the mouse went down here: the card under it ripples. */
    static void tap(double x, double y) {
        tapX = x;
        tapY = y;
        tapAt = System.currentTimeMillis();
        held = true;
    }

    /** The finger or button came up again. */
    static void release() {
        held = false;
    }

    private static boolean held;

    /** Whether the finger is still down on this box, where it first landed. */
    static boolean pressing(int x, int y, int w, int h) {
        return held && inside(tapX, tapY, x, y, w, h);
    }

    static void ripple(DrawContext ctx, int x, int y, int w, int h, int rgb, float fade) {
        long age = System.currentTimeMillis() - tapAt;
        float last = 380f * motion();
        if (age >= last || !inside(tapX, tapY, x, y, w, h)) {
            return;
        }
        float t = age / last;
        ctx.enableScissor(x + 1, y + 1, x + w - 1, y + h - 1);
        disc(ctx, (int) tapX, (int) tapY, 6 + Math.round(easeOut(t) * Math.max(24, w / 2)),
                alpha(rgb, 0.28f * (1f - t) * fade));
        ctx.disableScissor();
    }

    static int faded(int argb, float fade) {
        return alpha(argb, (argb >>> 24) / 255f * fade);
    }

    /** Border of a selected card: filled behind opaque cards, a line on glass, where a fill would show through. */
    static void ring(DrawContext ctx, int x, int y, int w, int h, int r, int argb) {
        if (glass()) {
            outline(ctx, x, y, w, h, r, argb);
        } else {
            rrect(ctx, x, y, w, h, r, argb);
        }
    }

    /** Accent-coloured lettering: paled on glass, where the plain accent sits on a tint of itself and fades into it. */
    static int accentText() {
        return glass() ? lerp(accent(), 0xFF000000 | variant().light, 0.6f) : accent();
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
    private static final Map<Object, Eased> HOVER = new IdentityHashMap<>();

    private static final class Eased {
        float value;
        long at = System.nanoTime() - 16_000_000L;
    }

    static float hover(Object key, boolean over) {
        float target = over ? 1f : 0f;
        if (motion() == 0f) {
            return target;
        }
        Eased e = HOVER.computeIfAbsent(key, k -> new Eased());
        long now = System.nanoTime();
        e.value += (target - e.value) * follow((now - e.at) / 1_000_000f, 55f);
        e.at = now;
        if (Math.abs(target - e.value) < 0.02f) {
            e.value = target;
        }
        return e.value;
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

    /** Switch: 30x16 track with a knob that stretches like a drop of water while it crosses. */
    static void toggle(DrawContext ctx, int x, int y, boolean on, float anim) {
        anim = Math.max(0f, Math.min(1f, anim));
        rrect(ctx, x, y, 30, 16, 8, lerp(glass() ? 0x40FFFFFF : OFF, accent(), anim));
        if (glass()) {
            shine(ctx, x, y, 30, 16, 8, anim, 1f);
        }
        int knobW = 12 + Math.round(6f * (float) Math.sin(Math.PI * anim));
        int knob = x + 2 + Math.round((26 - knobW) * anim);
        rrect(ctx, knob, y + 2, knobW, 12, 6, on ? onAccent() : 0xFFC9C9D2);
        if (glass()) {
            ctx.fill(knob + 4, y + 3, knob + knobW - 4, y + 4, 0x90FFFFFF);
        }
    }

    /** Slider track with the filled part in the accent and a round knob that swells while held. */
    static void slider(DrawContext ctx, int x, int y, int w, float frac, boolean active) {
        int acc = accent();
        frac = Math.max(0f, Math.min(1f, frac));
        rrect(ctx, x, y, w, 4, 2, glass() ? 0x40FFFFFF : OFF);
        int filled = Math.max(4, Math.round(w * frac));
        rrect(ctx, x, y, filled, 4, 2, acc);
        int size = active ? 14 : 10;
        int knob = x + Math.round(w * frac) - size / 2;
        int top = y + 2 - size / 2;
        if (active) {
            rrect(ctx, knob - 3, top - 3, size + 6, size + 6, size / 2 + 3, alpha(acc, 0.35f));
        }
        rrect(ctx, knob, top, size, size, size / 2, 0xFFF4F4F8);
        if (glass()) {
            outline(ctx, knob, top, size, size, size / 2, alpha(acc, 0.8f));
        }
    }

    /** A button that cannot be used now: outlined and grey, with no hover, press or ripple. */
    static void buttonOff(DrawContext ctx, TextRenderer tr, String label, int x, int y, int w) {
        rrect(ctx, x, y, w, 20, glass() ? 7 : 3, alpha(0x000000, 0.35f));
        outline(ctx, x, y, w, 20, glass() ? 7 : 3, alpha(0xFFFFFF, 0.14f));
        textCenter(ctx, tr, fit(tr, label, w - 10), x + w / 2, y + 6, 0xFF6E6E78);
    }

    /**
     * The moving backdrop behind a menu: a few dozen plain quads computed from the clock, nothing kept or allocated.
     * Low-lag mode leaves it out; with animation at zero it stands still.
     */
    static void ambient(DrawContext ctx, int w, int h, float fade) {
        int kind = WingConfig.lowLag ? 0 : WingConfig.ambient;
        if (kind == 0 || fade <= 0f) {
            return;
        }
        double t = System.currentTimeMillis() % 3_600_000L / 1000.0 * motion();
        int acc = accent() & 0xFFFFFF;
        int second = glass() ? variant().rim : WingConfig.panelRgb;
        int third = glass() ? variant().depth : 0x8A94B8;
        if (kind == 1) { // aurora: three curtains of light swaying from the top
            for (int band = 0; band < 3; band++) {
                int rgb = band == 0 ? acc : band == 1 ? second : third;
                double centre = w * (0.2 + 0.3 * band) + Math.sin(t * 0.25 + band * 2.1) * w * 0.12;
                for (int k = -7; k <= 7; k++) {
                    int x = (int) centre + k * 9;
                    int tall = (int) (h * (0.45 + 0.2 * Math.sin(t * 0.6 + k * 0.45 + band)));
                    ctx.fillGradient(x, 0, x + 9, tall, alpha(rgb, 0.20f * (1f - Math.abs(k) / 8f) * fade), rgb);
                }
            }
        } else if (kind == 2) { // mist: soft layers drifting along the bottom
            for (int i = 0; i < 6; i++) {
                int bandW = w / 2 + i * 23;
                int x = (int) ((t * (6 + i * 2) + i * 197) % (w + bandW)) - bandW;
                int y = h - 30 - i * h / 11;
                ctx.fillGradient(x, y - 18, x + bandW, y, third, alpha(third, 0.16f * fade));
                ctx.fillGradient(x, y, x + bandW, y + 18, alpha(third, 0.16f * fade), third);
            }
        } else { // particles: motes rising at their own pace
            for (int i = 0; i < 48; i++) {
                int x = (int) ((i * 2654435761L >>> 8) % Math.max(1, w)) + (int) (Math.sin(t * 0.7 + i) * 6);
                int y = h - (int) ((t * (7 + i % 9) + i * 131) % (h + 4));
                int size = 1 + i % 3 / 2;
                ctx.fill(x, y, x + size, y + size, alpha(i % 3 == 0 ? second : acc, (0.25f + 0.04f * (i % 7)) * fade));
            }
        }
    }

    /** Button pill, accent filled, with dark text on light accents. */
    static void button(DrawContext ctx, TextRenderer tr, String label, int x, int y, int w, boolean hot, boolean faint) {
        button(ctx, tr, label, x, y, w, 20, hot, faint);
    }

    static void button(DrawContext ctx, TextRenderer tr, String label, int x, int y, int w, int h, boolean hot,
                       boolean faint) {
        int acc = accent();
        int r = glass() ? Math.min(7, h / 2) : 3;
        if (pressing(x, y, w, h)) {
            y += 1;
            h -= 1;
            acc = lerp(acc, 0xFF000000, 0.25f);
        }
        rrect(ctx, x, y, w, h, r, hot ? acc : alpha(acc, faint ? 0.16f : 0.85f));
        boolean onAccent = hot || (!faint && glass());
        int text = onAccent ? (luma(acc) > 140 ? 0xFF101014 : 0xFFFFFFFF)
                : faint ? (glass() ? 0xFF000000 | variant().light : 0xFFFFC9CE) : 0xFFFFFFFF;
        if (glass()) {
            ctx.fillGradient(x + 2, y + 1, x + w - 2, y + h / 2, 0x40FFFFFF, 0x08FFFFFF);
            shine(ctx, x, y, w, h, r, hot ? 1f : 0f, 1f);
        }
        ripple(ctx, x, y, w, h, 0xFFFFFF, 1f);
        textCenter(ctx, tr, fit(tr, label, w - 10), x + w / 2, y + (h - 8) / 2, text);
    }
}
