package com.tempestwings;

/** Colour and size arithmetic for the interface. No Minecraft classes, so SelfCheck can run it. */
public final class UiMath {
    private UiMath() {}

    /** Hue, saturation and value in 0..1 to 0xRRGGBB. */
    public static int rgb(float h, float s, float v) {
        float sector = (h - (float) Math.floor(h)) * 6f;
        int i = (int) sector;
        float f = sector - i;
        float p = v * (1f - s);
        float q = v * (1f - s * f);
        float t = v * (1f - s * (1f - f));
        float r = i == 1 ? q : i == 2 || i == 3 ? p : i == 4 ? t : v;
        float g = i == 0 ? t : i == 3 ? q : i == 4 || i == 5 ? p : v;
        float b = i == 0 || i == 1 ? p : i == 2 ? t : i == 5 ? q : v;
        return (Math.round(r * 255f) << 16) | (Math.round(g * 255f) << 8) | Math.round(b * 255f);
    }

    /** Writes hue, saturation and value (each 0..1) of 0xRRGGBB into {@code out}. */
    public static void hsv(int rgb, float[] out) {
        int r = rgb >> 16 & 255;
        int g = rgb >> 8 & 255;
        int b = rgb & 255;
        int max = Math.max(r, Math.max(g, b));
        int min = Math.min(r, Math.min(g, b));
        float span = max - min;
        float h = 0f;
        if (span > 0f) {
            h = max == r ? (g - b) / span : max == g ? 2f + (b - r) / span : 4f + (r - g) / span;
            h /= 6f;
            if (h < 0f) {
                h += 1f;
            }
        }
        out[0] = h;
        out[1] = max == 0 ? 0f : span / max;
        out[2] = max / 255f;
    }

    public static int luma(int rgb) {
        return (3 * (rgb >> 16 & 255) + 6 * (rgb >> 8 & 255) + (rgb & 255)) / 10;
    }

    /** A background light enough to swallow the white lettering is scaled down until the text reads again. */
    public static int darkEnough(int rgb) {
        int luma = luma(rgb);
        if (luma <= 70) {
            return rgb;
        }
        float k = 70f / luma;
        return (Math.round((rgb >> 16 & 255) * k) << 16) | (Math.round((rgb >> 8 & 255) * k) << 8)
                | Math.round((rgb & 255) * k);
    }

    /**
     * The scale a menu is drawn at: the player's percentage, except that enlarging stops where the 320x240 layouts
     * would no longer fit the window (both in the game's GUI pixels).
     */
    public static float scale(int percent, int width, int height) {
        float wanted = percent / 100f;
        if (wanted <= 1f) {
            return wanted;
        }
        return Math.max(1f, Math.min(wanted, Math.min(width / 320f, height / 240f)));
    }

    /**
     * ARGB of the block outline at a height 0..1 up the block: the first colour, blending to the second toward the
     * top. Animated, two colours flow up and down and one colour breathes.
     */
    public static int outline(int rgb, int rgb2, boolean two, int alphaPercent, float height, boolean animate,
            float seconds) {
        float k = Math.max(0f, Math.min(1f, height));
        float a = alphaPercent / 100f;
        if (animate) {
            float wave = 0.5f + 0.5f * (float) Math.sin(seconds * 2.5f - k * Math.PI);
            if (two) {
                k = wave;
            } else {
                a *= 0.45f + 0.55f * wave;
            }
        }
        int out = two ? Materials.mix(rgb, rgb2, k) : rgb;
        return Math.round(a * 255f) << 24 | (out & 0xFFFFFF);
    }
}
