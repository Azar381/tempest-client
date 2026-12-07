package com.tempestwings;

/** How much of the previous frame to keep. Pure math, covered by tools/SelfCheck.java. */
public final class BlurMath {
    private BlurMath() {}

    /** Number of post_effect/motion_blur_N.json files; level N keeps N/10 of the previous frame. */
    public static final int LEVELS = 8;

    /** 0 = no blur. The trail lasts about the same time at any frame rate, so low FPS keeps less per frame. */
    public static int level(float strength, float frameSeconds) {
        if (strength <= 0.01f) {
            return 0;
        }
        double keepAt60 = 0.3 + 0.5 * Math.min(1f, strength);
        double keep = Math.pow(keepAt60, 60.0 * frameSeconds);
        return (int) Math.max(0, Math.min(LEVELS, Math.round(keep * 10.0)));
    }
}
