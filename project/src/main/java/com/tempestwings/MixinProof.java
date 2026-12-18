package com.tempestwings;

/**
 * Counts how often each mixin handler really ran. The mixin config uses defaultRequire 0, so a handler whose target
 * moved in a Minecraft update is skipped with only a log line; the smoke test reads these counters to prove each one
 * is applied. Mixin classes cannot expose statics themselves, hence this class.
 */
public final class MixinProof {
    private MixinProof() {}

    public static final int SKY = 0;
    public static final int CLOUD = 1;
    public static final int FOG = 2;
    public static final int MOUSE = 3;
    public static final int HELD = 4;
    public static final int GROUND = 5;
    public static final String[] NAMES = {"sky", "clouds", "fog", "mouse", "held item", "ground item"};
    private static final int[] HITS = new int[NAMES.length];

    public static void hit(int which) {
        HITS[which]++;
    }

    public static int hits(int which) {
        return HITS[which];
    }
}
