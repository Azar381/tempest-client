package com.tempestwings;

import java.util.List;

/** Practice bot data: modes, difficulty tuning, gear, damage and your /give kit. No Minecraft classes. */
public final class BotCommand {
    private BotCommand() {}

    public static final List<String> LEVELS = List.of("Easy", "Normal", "Hard", "Expert");
    public static final List<String> MODES = List.of("Sword", "Axe", "Mace", "Spear + Mace", "Crystal");
    public static final List<String> GEARS = List.of("Match difficulty", "Iron", "Diamond", "Netherite");
    public static final List<String> MY_KITS =
            List.of("Match bot mode", "Sword", "Axe", "Mace", "Spear + Mace", "Crystal");
    public static final int SWORD = 0;
    public static final int AXE = 1;
    public static final int MACE = 2;
    public static final int SPEAR = 3;
    public static final int CRYSTAL = 4;

    /** Scoreboard tag on everything the practice bot creates. */
    public static final String TAG = "tw_bot";

    /**
     * One difficulty. Times are in ticks, speed in blocks per tick. {@code stagger} is how long knockback plays out
     * before the bot steers again (its reaction time).
     */
    public record Level(int attackTicks, int stagger, double speed, float hitChance, boolean strafes, boolean tactics,
                        int apples, int totems, int totemDelay, double leap, int leapTicks, float crystalPower,
                        int crystalFuse) {}

    private static final Level[] TUNING = {
            new Level(22, 10, 0.15, 0.60f, false, false, 0, 1, 40, 0.70, 100, 3f, 30),
            new Level(15, 8, 0.21, 0.75f, true, false, 1, 2, 25, 0.80, 80, 4f, 20),
            new Level(12, 6, 0.25, 0.85f, true, true, 2, 4, 15, 0.90, 60, 5f, 14),
            new Level(11, 4, 0.28, 0.90f, true, true, 3, 6, 8, 1.00, 45, 6f, 9),
    };

    public static Level level(int level) {
        return TUNING[clamp(level, LEVELS)];
    }

    public static int clamp(int i, List<String> list) {
        return Math.max(0, Math.min(list.size() - 1, i));
    }

    /** Armour and weapon material: the chosen one, or iron / diamond / netherite / netherite by difficulty. */
    public static String material(int gear, int level) {
        String[] byLevel = {"iron", "diamond", "netherite", "netherite"};
        int g = clamp(gear, GEARS);
        return g == 0 ? byLevel[clamp(level, LEVELS)] : GEARS.get(g).toLowerCase(java.util.Locale.ROOT);
    }

    /** Item id of the weapon the bot holds between attacks. */
    public static String weapon(int mode, String material) {
        return switch (clamp(mode, MODES)) {
            case AXE -> material + "_axe";
            case MACE -> "mace";
            case SPEAR -> material + "_spear";
            default -> material + "_sword";
        };
    }

    /** Damage of one ordinary hit, before your armour. */
    public static float meleeDamage(int mode, String material) {
        int tier = material.equals("iron") ? 0 : material.equals("diamond") ? 1 : 2;
        return switch (clamp(mode, MODES)) {
            case AXE -> tier == 2 ? 10f : 9f;
            case MACE -> 6f;
            case SPEAR -> 3f + tier;
            default -> 6f + tier;
        };
    }

    /** Mace hit after falling {@code fall} blocks: the vanilla smash bonus above 1.5 blocks. */
    public static float smashDamage(double fall) {
        if (fall <= 1.5) {
            return 6f;
        }
        double bonus = fall <= 3 ? 4 * fall : fall <= 8 ? 12 + 2 * (fall - 3) : 22 + (fall - 8);
        return (float) (6 + bonus);
    }

    /** The /give commands that put the matching practice kit in your own inventory. */
    public static List<String> kit(int mode) {
        List<String> items = switch (clamp(mode, MODES)) {
            case AXE -> List.of("diamond_axe 1", "diamond_sword 1", "shield 1", "golden_apple 8",
                    "diamond_helmet 1", "diamond_chestplate 1", "diamond_leggings 1", "diamond_boots 1");
            case MACE -> List.of("mace 1", "wind_charge 64", "elytra 1", "golden_apple 8", "totem_of_undying 1",
                    "diamond_helmet 1", "diamond_leggings 1", "diamond_boots 1");
            case SPEAR -> List.of("diamond_spear 1", "mace 1", "wind_charge 64", "golden_apple 8", "totem_of_undying 1",
                    "diamond_helmet 1", "diamond_chestplate 1", "diamond_leggings 1", "diamond_boots 1");
            case CRYSTAL -> List.of("end_crystal 64", "obsidian 64", "totem_of_undying 1", "totem_of_undying 1",
                    "golden_apple 16", "netherite_sword 1", "netherite_helmet 1", "netherite_chestplate 1",
                    "netherite_leggings 1", "netherite_boots 1");
            default -> List.of("diamond_sword 1", "shield 1", "golden_apple 8",
                    "diamond_helmet 1", "diamond_chestplate 1", "diamond_leggings 1", "diamond_boots 1");
        };
        return items.stream().map(s -> "give @s minecraft:" + s).toList();
    }
}
