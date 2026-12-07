package com.tempestwings;

/** Pure blur-level selection math, covered by tools/SelfCheck.java. */
public final class BlurMath {
    private BlurMath() {}

    /** Number of post_effect/motion_blur_N.json files; level N keeps N/10 of the previous frame. */
    public static final int LEVELS = 8;

    /** 0 = no blur. Low FPS keeps less per frame so the trail lasts about the same time. */
    public static int level(float strength, float frameSeconds) {
        return level(strength, frameSeconds, 0);
    }

    /**
     * Selects a shader level with a small hysteresis band. Without it, small frame-time changes near a
     * level boundary can swap post-effect processors repeatedly, forcing the persistent history target
     * to move between framebuffers and producing visible discontinuities.
     */
    public static int level(float strength, float frameSeconds, int previousLevel) {
        if (!Float.isFinite(strength) || strength <= 0.01f) {
            return 0;
        }

        float safeSeconds = Float.isFinite(frameSeconds)
                ? Math.max(1f / 1000f, Math.min(0.1f, frameSeconds))
                : 1f / 60f;
        double keepAt60 = 0.3 + 0.5 * Math.min(1f, Math.max(0f, strength));
        double target = Math.pow(keepAt60, 60.0 * safeSeconds) * 10.0;

        if (previousLevel >= 1 && previousLevel <= LEVELS
                && target >= previousLevel - 0.65
                && target <= previousLevel + 0.65) {
            return previousLevel;
        }
        return (int) Math.max(0, Math.min(LEVELS, Math.round(target)));
    }
}
