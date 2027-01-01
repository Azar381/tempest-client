package com.tempestwings;

/**
 * A complete look of the interface in one value. The five presets are offered as cards with a thumbnail, and the look
 * worn before the last card was tapped can be put back. No Minecraft classes.
 *
 * @param theme   0..2 the solid themes, 3 Liquid Glass
 * @param variant Liquid Glass colour
 * @param finish  Liquid Glass finish
 * @param tint    whether {@code bg} and {@code panel} replace the theme's own surfaces
 * @param accent  accent setting (the glass colour's own accent wins unless it is the custom one)
 * @param ambient moving backdrop: 0 off, 1 aurora, 2 mist, 3 particles
 * @param blur    menu blur radius 0..10, or -1 to follow the game's setting
 */
public record Looks(String name, int theme, int variant, int finish, boolean tint, int bg, int panel, int accent,
                    int ambient, float opacity, int blur, int accentRgb) {
    public static final Looks[] PRESETS = {
            new Looks("Tempest Classic", 1, 0, 0, true, 0x0B0B0F, 0x15151C, 0, 0, 0.95f, -1, -1),
            new Looks("Frosted Glass", 3, 1, 0, false, 0x0B0B0F, 0x15151C, 0, 0, 0.74f, 8, -1),
            new Looks("Dark Aurora", 3, 2, 2, false, 0x0B0B0F, 0x15151C, 0, 1, 0.80f, 5, -1),
            new Looks("Liquid Surface", 3, 10, 3, false, 0x0B0B0F, 0x15151C, 0, 3, 0.76f, 6, -1),
            new Looks("Deep Mist", 3, 8, 1, false, 0x0B0B0F, 0x15151C, 0, 2, 0.80f, 10, -1),
            // accent 8 is the custom colour (Ui.ACCENTS.length): a pale grey
            new Looks("Minimal Monochrome", 1, 0, 0, true, 0x0A0A0A, 0x161616, 8, 0, 0.95f, -1, 0xD0D0D0),
    };

    /** A saved theme as one line of numbers. */
    public String encode() {
        return theme + " " + variant + " " + finish + " " + (tint ? 1 : 0) + " " + bg + " " + panel + " " + accent + " "
                + ambient + " " + Math.round(opacity * 100f) + " " + blur + " " + accentRgb;
    }

    /** Null when the line is damaged; numbers out of range are pulled back into range. */
    public static Looks decode(String name, String data) {
        String[] p = data.trim().split(" ");
        if (p.length != 11) {
            return null;
        }
        int[] v = new int[11];
        try {
            for (int i = 0; i < 11; i++) {
                v[i] = Integer.parseInt(p[i]);
            }
        } catch (NumberFormatException e) {
            return null;
        }
        return new Looks(name, in(v[0], 0, 3), in(v[1], 0, 11), in(v[2], 0, 3), v[3] != 0, v[4] & 0xFFFFFF,
                v[5] & 0xFFFFFF, in(v[6], 0, 8), in(v[7], 0, AMBIENTS.length - 1), in(v[8], 30, 100) / 100f,
                in(v[9], -1, 10), v[10] < 0 ? -1 : v[10] & 0xFFFFFF);
    }

    private static int in(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }

    public static final String[] AMBIENTS = {"Off", "Aurora", "Mist", "Particles"};
}
