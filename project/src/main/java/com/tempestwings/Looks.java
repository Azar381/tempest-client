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
                    int ambient, float opacity, int blur) {
    public static final Looks[] PRESETS = {
            new Looks("Tempest Classic", 1, 0, 0, true, 0x0B0B0F, 0x15151C, 0, 0, 0.95f, -1),
            new Looks("Frosted Glass", 3, 1, 0, false, 0x0B0B0F, 0x15151C, 0, 0, 0.74f, 8),
            new Looks("Dark Aurora", 3, 2, 2, false, 0x0B0B0F, 0x15151C, 0, 1, 0.80f, 5),
            new Looks("Liquid Surface", 3, 10, 3, false, 0x0B0B0F, 0x15151C, 0, 3, 0.76f, 6),
            new Looks("Deep Mist", 3, 8, 1, false, 0x0B0B0F, 0x15151C, 0, 2, 0.80f, 10),
    };

    public static final String[] AMBIENTS = {"Off", "Aurora", "Mist", "Particles"};
}
