package com.tempestwings;

/** Pure helpers for the sky tint and the menu picture layout (no Minecraft classes, so the self-check can run them). */
public final class FxMath {
    private FxMath() {}

    /**
     * Tints a vanilla ARGB colour toward a hue and saturation. The result is the custom colour scaled by the brightest
     * channel of the vanilla one, so dark vanilla colours (night, rain) stay dark. amount 0 returns the input; the
     * alpha byte is always kept.
     */
    public static int tint(int vanilla, int hue, int sat, float amount) {
        if (amount <= 0f) {
            return vanilla;
        }
        int vr = vanilla >> 16 & 255;
        int vg = vanilla >> 8 & 255;
        int vb = vanilla & 255;
        float k = Math.max(vr, Math.max(vg, vb)) / 255f;
        int c = java.awt.Color.HSBtoRGB(hue / 360f, sat / 100f, 1f);
        int r = Math.round(mix(vr, (c >> 16 & 255) * k, amount));
        int g = Math.round(mix(vg, (c >> 8 & 255) * k, amount));
        int b = Math.round(mix(vb, (c & 255) * k, amount));
        return (vanilla & 0xFF000000) | (r << 16) | (g << 8) | b;
    }

    private static float mix(float a, float b, float t) {
        return a + (b - a) * Math.min(1f, t);
    }

    /**
     * Where a picture of iw x ih goes on a screen of sw x sh. fit 0 fills the screen and crops, 1 shows it whole with
     * bars, 2 stretches. Returns {x, y, w, h, u, v, regionW, regionH}: the target rectangle and the part of the picture.
     */
    public static int[] layout(int fit, int sw, int sh, int iw, int ih) {
        if (fit == 2) {
            return new int[] {0, 0, sw, sh, 0, 0, iw, ih};
        }
        if (fit == 1) {
            double contain = Math.min(sw / (double) iw, sh / (double) ih);
            int w = (int) Math.round(iw * contain);
            int h = (int) Math.round(ih * contain);
            return new int[] {(sw - w) / 2, (sh - h) / 2, w, h, 0, 0, iw, ih};
        }
        double cover = Math.max(sw / (double) iw, sh / (double) ih);
        int rw = Math.min(iw, (int) Math.round(sw / cover));
        int rh = Math.min(ih, (int) Math.round(sh / cover));
        return new int[] {0, 0, sw, sh, (iw - rw) / 2, (ih - rh) / 2, rw, rh};
    }
}
