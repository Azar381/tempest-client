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
    /** Reshapes the swing animation's progress (0 to 1) without moving its ends: k above 1 starts slow, below 1 fast. */
    public static float swingCurve(float progress, float k) {
        return progress <= 0f ? 0f : progress >= 1f ? 1f : (float) Math.pow(progress, k);
    }

    // ---------------------------------------------------------------- custom wing pictures

    public static final long WING_MAX_BYTES = 4L << 20;
    public static final int WING_MIN_SIDE = 32;
    public static final int WING_MAX_SIDE = 2048;

    /** Width and height from a PNG's header, read before any decoding; null if these bytes are not a PNG. */
    public static int[] pngSize(byte[] b) {
        byte[] sig = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'};
        if (b == null || b.length < 24 || b[12] != 'I' || b[13] != 'H' || b[14] != 'D' || b[15] != 'R') {
            return null;
        }
        for (int i = 0; i < sig.length; i++) {
            if (b[i] != sig[i]) {
                return null;
            }
        }
        long w = (b[16] & 0xFFL) << 24 | (b[17] & 0xFFL) << 16 | (b[18] & 0xFFL) << 8 | (b[19] & 0xFFL);
        long h = (b[20] & 0xFFL) << 24 | (b[21] & 0xFFL) << 16 | (b[22] & 0xFFL) << 8 | (b[23] & 0xFFL);
        return w > Integer.MAX_VALUE || h > Integer.MAX_VALUE ? new int[] {Integer.MAX_VALUE, Integer.MAX_VALUE}
                : new int[] {(int) w, (int) h};
    }

    /** Why a file cannot be a custom wing, or null if it can. Size is the file length, head its first bytes. */
    public static String wingProblem(long size, byte[] head) {
        if (size > WING_MAX_BYTES) {
            return "is larger than 4 MB";
        }
        int[] dim = pngSize(head);
        if (dim == null) {
            return "is not a PNG";
        }
        if (dim[0] < WING_MIN_SIDE || dim[1] < WING_MIN_SIDE || dim[0] > WING_MAX_SIDE || dim[1] > WING_MAX_SIDE) {
            return "must be " + WING_MIN_SIDE + " to " + WING_MAX_SIDE + " px on each side (is " + dim[0] + "x" + dim[1] + ")";
        }
        return null;
    }

    /** File names a custom wing may have: plain letters, digits, space, dot, dash, underscore, ending in .png. */
    public static boolean wingName(String name) {
        return name.length() <= 64 && name.matches("[\\p{L}\\p{N} ._-]+\\.[pP][nN][gG]") && !name.startsWith(".");
    }

    /**
     * The picture shrunk to fit tw x th (keeping its shape, centred), as ARGB. Each output pixel is the average of the
     * source pixels it covers, weighted by alpha so soft edges do not grow dark fringes.
     */
    public static int[] thumb(int[] argb, int w, int h, int tw, int th) {
        int[] out = new int[tw * th];
        double k = Math.min(tw / (double) w, th / (double) h);
        int dw = Math.max(1, Math.min(tw, (int) Math.round(w * k)));
        int dh = Math.max(1, Math.min(th, (int) Math.round(h * k)));
        int ox = (tw - dw) / 2;
        int oy = (th - dh) / 2;
        for (int y = 0; y < dh; y++) {
            int y0 = (int) ((long) y * h / dh);
            int y1 = Math.max(y0 + 1, (int) ((long) (y + 1) * h / dh));
            for (int x = 0; x < dw; x++) {
                int x0 = (int) ((long) x * w / dw);
                int x1 = Math.max(x0 + 1, (int) ((long) (x + 1) * w / dw));
                long a = 0;
                long r = 0;
                long g = 0;
                long bl = 0;
                for (int sy = y0; sy < y1; sy++) {
                    for (int sx = x0; sx < x1; sx++) {
                        int c = argb[sy * w + sx];
                        int ca = c >>> 24;
                        a += ca;
                        r += (long) (c >> 16 & 255) * ca;
                        g += (long) (c >> 8 & 255) * ca;
                        bl += (long) (c & 255) * ca;
                    }
                }
                int n = (y1 - y0) * (x1 - x0);
                if (a > 0) {
                    out[(oy + y) * tw + ox + x] = (int) (a / n) << 24 | (int) (r / a) << 16 | (int) (g / a) << 8 | (int) (bl / a);
                }
            }
        }
        return out;
    }
}
