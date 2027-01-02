package com.tempestwings;

/**
 * An editable camera path: keyframes of (time s, orbit angle deg, distance blocks, height blocks), saved as text
 * "t,angle,dist,height;t,angle,dist,height;...". No Minecraft imports, so it can be tested on its own.
 */
public final class CameraPath {
    /** Orbit for 10 s, climb while orbiting, drop under the player and look up, then hold the low shot. */
    public static final String DEFAULT_TEXT =
            "0,0,5,1.6;5,100,5,1.6;10,200,5.5,3.6;15,280,4.5,-2.4;19,340,3.6,-3.2;22,360,3.6,-3.2";
    public static final CameraPath DEFAULT = parse(DEFAULT_TEXT);

    /** Ready-made sequences for the menu. A hand-edited camSequence shows as "Custom". */
    public static final String[] PRESET_NAMES = {"Cinematic", "Slow circle", "Low sweep", "Top-down reveal"};
    public static final String[] PRESETS = {
            DEFAULT_TEXT,
            "0,0,5,1.5;8,180,5,1.5;16,360,5,1.5",
            "0,-60,4,-2.8;6,60,3.5,-3.2;12,180,5,-1;16,200,6,1.5",
            "0,0,3,9;5,90,5,6;10,180,5,1.5;13,200,4,1"};

    private static final int MAX_KEYS = 64;
    private final float[] t;
    private final float[] angle;
    private final float[] dist;
    private final float[] height;

    private CameraPath(float[] t, float[] angle, float[] dist, float[] height) {
        this.t = t;
        this.angle = angle;
        this.dist = dist;
        this.height = height;
    }

    public int size() {
        return t.length;
    }

    public float duration() {
        return t[t.length - 1];
    }

    /** Parses and validates; returns {@link #DEFAULT} (never null, never throws) when the text is unusable. */
    public static CameraPath parse(String text) {
        CameraPath p = tryParse(text);
        return p != null ? p : DEFAULT;
    }

    public static boolean valid(String text) {
        return tryParse(text) != null;
    }

    private static CameraPath tryParse(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        String[] keys = text.trim().split(";");
        if (keys.length < 2 || keys.length > MAX_KEYS) {
            return null;
        }
        float[] t = new float[keys.length];
        float[] a = new float[keys.length];
        float[] d = new float[keys.length];
        float[] h = new float[keys.length];
        try {
            for (int i = 0; i < keys.length; i++) {
                String[] f = keys[i].trim().split(",");
                if (f.length != 4) {
                    return null;
                }
                t[i] = Float.parseFloat(f[0].trim());
                a[i] = Float.parseFloat(f[1].trim());
                d[i] = Float.parseFloat(f[2].trim());
                h[i] = Float.parseFloat(f[3].trim());
                boolean finite = Float.isFinite(t[i]) && Float.isFinite(a[i]) && Float.isFinite(d[i]) && Float.isFinite(h[i]);
                if (!finite || t[i] < 0f || t[i] > 600f || Math.abs(a[i]) > 7200f || d[i] < 1f || d[i] > 16f
                        || h[i] < -6f || h[i] > 12f || (i > 0 && t[i] <= t[i - 1])) {
                    return null;
                }
            }
        } catch (NumberFormatException e) {
            return null;
        }
        return new CameraPath(t, a, d, h);
    }

    /** 0 = linear, 1 = smoothstep, 2 = cubic in-out. */
    public static float ease(float x, int mode) {
        x = x < 0f ? 0f : Math.min(x, 1f);
        switch (mode) {
            case 0:
                return x;
            case 2:
                return x < 0.5f ? 4f * x * x * x : 1f - (float) Math.pow(-2f * x + 2f, 3) / 2f;
            default:
                return x * x * (3f - 2f * x);
        }
    }

    /** Writes angle, distance, height at time {@code time} into out[0..2]. Holds the first/last key outside the range. */
    public void eval(float time, int easing, float[] out) {
        int n = t.length;
        if (time <= t[0]) {
            set(out, 0);
            return;
        }
        if (time >= t[n - 1]) {
            set(out, n - 1);
            return;
        }
        int i = 1;
        while (t[i] < time) {
            i++;
        }
        float f = ease((time - t[i - 1]) / (t[i] - t[i - 1]), easing);
        out[0] = angle[i - 1] + (angle[i] - angle[i - 1]) * f;
        out[1] = dist[i - 1] + (dist[i] - dist[i - 1]) * f;
        out[2] = height[i - 1] + (height[i] - height[i - 1]) * f;
    }

    private void set(float[] out, int i) {
        out[0] = angle[i];
        out[1] = dist[i];
        out[2] = height[i];
    }
}
