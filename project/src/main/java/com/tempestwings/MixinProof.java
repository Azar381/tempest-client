package com.tempestwings;

/**
 * Counts how often each mixin handler really ran. The mixin config uses defaultRequire 0, so a handler whose target
 * moved in a Minecraft update is skipped with only a log line; the smoke test and the Settings page read these
 * counters to show which hooks are applied. Mixin classes cannot expose statics themselves, hence this class.
 */
public final class MixinProof {
    private MixinProof() {}

    public static final int SKY = 0;
    public static final int CLOUD = 1;
    public static final int FOG = 2;
    public static final int MOUSE = 3;
    public static final int HELD = 4;
    public static final int GROUND = 5;
    public static final int CAMERA = 6;
    public static final int ZOOM = 7;
    public static final int POST = 8;
    public static final int RECORD = 9;
    public static final int LIGHT = 10;
    public static final int WEATHER = 11;
    public static final int ELYTRA = 12;
    public static final int TOTEM_MODEL = 13;
    public static final int GLINT = 14;
    public static final int FIRE = 15;
    public static final int TOTEM_POP = 16;
    public static final int MENU_BLUR = 17;
    public static final int BLOCK_OUTLINE = 18;
    public static final String[] NAMES = {"sky", "clouds", "fog", "mouse", "held item", "ground item",
            "cinematic camera", "zoom", "post effects", "recording", "fullbright", "weather", "elytra", "custom totem",
            "glint", "fire overlay", "totem pop", "menu blur", "block outline"};
    private static final int[] HITS = new int[NAMES.length];

    public static void hit(int which) {
        HITS[which]++;
    }

    public static int hits(int which) {
        return HITS[which];
    }

    /**
     * Names of the hooks that have not run yet. {@code core} picks the ones that run on their own within seconds of
     * joining a world (silent means not applied); otherwise the ones that only run when their feature is used.
     */
    public static String silent(boolean core) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < NAMES.length; i++) {
            boolean isCore = i == FOG || (i >= CAMERA && i <= WEATHER);
            if (HITS[i] == 0 && isCore == core) {
                out.append(out.length() == 0 ? "" : ", ").append(NAMES[i]);
            }
        }
        return out.toString();
    }
}
