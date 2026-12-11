package com.tempestwings;

import java.util.List;

/** Practice bot data: tiers, modes, gear, damage and your /give kit. No Minecraft classes. */
public final class BotCommand {
    private BotCommand() {}

    /** Community tier ladder, weakest first (index = tier). */
    public static final List<String> TIERS =
            List.of("LT5", "HT5", "LT4", "HT4", "LT3", "HT3", "LT2", "HT2", "LT1", "HT1");
    public static final List<String> MODES = List.of("Sword", "Axe", "Mace", "Spear + Mace", "Crystal");
    public static final List<String> GEARS =
            List.of("Mode kit", "Iron", "Diamond", "Netherite", "No armor", "Copy my gear");
    public static final List<String> MY_KITS =
            List.of("Match bot mode", "Sword", "Axe", "Mace", "Spear + Mace", "Crystal");
    public static final int SWORD = 0;
    public static final int AXE = 1;
    public static final int MACE = 2;
    public static final int SPEAR = 3;
    public static final int CRYSTAL = 4;
    public static final int NO_ARMOR = 4;
    public static final int COPY_GEAR = 5;

    /** 0 fights at the tier you picked; the others pick it for you. */
    public static final List<String> PERSONALITIES =
            List.of("Custom tier", "Beginner", "Intermediate", "Advanced", "Adaptive");
    public static final int ADAPTIVE = 4;

    public static int personalityTier(int personality, int customTier, int adaptiveTier) {
        return switch (personality) {
            case 1 -> 1; // HT5
            case 2 -> 4; // LT3
            case 3 -> 7; // HT2
            case ADAPTIVE -> clamp(adaptiveTier, TIERS);
            default -> clamp(customTier, TIERS);
        };
    }

    /** The adaptive tier after a round: one step towards a fair fight, two when it was one-sided. */
    public static int adapt(int tier, boolean youWon, float winnerHealth) {
        int step = winnerHealth > 0.6f ? 2 : 1;
        return clamp(tier + (youWon ? step : -step), TIERS);
    }

    public static final int MOVES = 1;
    public static final int ATTACK = 2;
    public static final int SHIELD = 4;
    public static final int STRAFE = 8;
    public static final int CRITS = 16;
    public static final int WTAP = 32;
    public static final int JUMP_RESET = 64;
    public static final int APPLES = 128;
    public static final int NOBODY_DIES = 256;
    public static final int AUTO_RESET = 512;

    /** One session's choices. reach (tenths of a block), reaction and speed are -1 to follow the tier. */
    public record Settings(int tier, int mode, int gear, int health, boolean adaptive, int reach, int reaction,
                           int speed, int toggles) {
        public static final int SIZE = 9;

        public boolean has(int bit) {
            return (toggles & bit) != 0;
        }

        public int[] toArray() {
            return new int[] {tier, mode, gear, health, adaptive ? 1 : 0, reach, reaction, speed, toggles};
        }

        public static Settings of(int[] v) {
            return new Settings(v[0], v[1], v[2], v[3], v[4] != 0, v[5], v[6], v[7], v[8]);
        }

        /** Values from the network, forced into the ranges the menu offers. */
        public Settings clamped() {
            return new Settings(BotCommand.clamp(tier, TIERS), BotCommand.clamp(mode, MODES),
                    BotCommand.clamp(gear, GEARS), Math.max(10, Math.min(100, health)), adaptive,
                    reach < 0 ? -1 : Math.max(20, Math.min(60, reach)),
                    reaction < 0 ? -1 : Math.max(1, Math.min(20, reaction)),
                    speed < 0 ? -1 : Math.max(70, Math.min(130, speed)), toggles & 1023);
        }
    }

    /** Scoreboard tag on everything the practice bot creates. */
    public static final String TAG = "tw_bot";

    /**
     * How one tier plays. Times are in ticks, chances 0..1. These numbers are our own tuning: no public source gives
     * per-tier figures. A tier differs by what it does and how reliably, not by extra damage or health.
     *
     * @param reach     attack reach in tenths of a block (vanilla players have 30)
     * @param reaction  delay before it notices movement, attacks and shields
     * @param speed     percent of vanilla player speed
     * @param turn      degrees per tick its aim can turn
     * @param lead      how much of its delay it makes up by predicting your movement
     * @param slop      extra random ticks between attacks (bad timing)
     * @param spacing   how far off its preferred distance it drifts, in blocks
     * @param healAt    health fraction at which it backs off for a golden apple
     * @param adapts    breaks out of combos, steps out between axe hits, waits out shields, chains mace hits
     */
    public record Tier(int reach, int reaction, int speed, float accuracy, float turn, float lead, int slop,
                       float crit, float block, float jumpReset, float wtap, float strafe, float spacing, int apples,
                       float healAt, int totems, int totemDelay, int leapTicks, float crystalPower, int crystalDelay,
                       int crystalCycle, boolean adapts) {}

    private static final Tier[] TUNING = {
        new Tier(27, 10, 90, .55f, 9, 0f, 8, .05f, .10f, .03f, .05f, .20f, .90f, 1, .25f, 1, 40, 90, 3f, 30, 40, false),
        new Tier(28, 9, 92, .62f, 11, 0f, 7, .10f, .16f, .06f, .10f, .35f, .75f, 1, .28f, 1, 34, 78, 3f, 26, 34, false),
        new Tier(28, 8, 94, .68f, 14, 0f, 5, .16f, .23f, .10f, .18f, .50f, .60f, 1, .32f, 2, 30, 66, 3.5f, 21, 28, false),
        new Tier(29, 7, 96, .74f, 17, .1f, 4, .24f, .31f, .17f, .28f, .60f, .48f, 2, .36f, 2, 25, 56, 4f, 17, 23, false),
        new Tier(29, 6, 98, .80f, 21, .25f, 3, .34f, .40f, .27f, .40f, .70f, .38f, 2, .40f, 3, 20, 46, 4f, 14, 18, false),
        new Tier(30, 5, 100, .84f, 26, .4f, 2, .44f, .50f, .40f, .54f, .80f, .30f, 3, .42f, 3, 16, 38, 4.5f, 11, 15, true),
        new Tier(30, 4, 100, .88f, 32, .55f, 2, .54f, .60f, .53f, .66f, .85f, .22f, 3, .45f, 4, 12, 32, 5f, 9, 12, true),
        new Tier(30, 3, 100, .92f, 40, .7f, 1, .64f, .68f, .66f, .78f, .90f, .16f, 3, .47f, 4, 9, 26, 5f, 7, 10, true),
        new Tier(30, 2, 100, .95f, 50, .85f, 0, .73f, .76f, .80f, .88f, .95f, .10f, 4, .50f, 5, 6, 21, 5.5f, 5, 8, true),
        new Tier(30, 1, 100, .97f, 60, 1f, 0, .82f, .85f, .90f, .95f, 1f, .05f, 4, .52f, 6, 4, 16, 6f, 3, 7, true),
    };

    public static Tier tier(int tier) {
        return TUNING[clamp(tier, TIERS)];
    }

    public static int clamp(int i, List<String> list) {
        return Math.max(0, Math.min(list.size() - 1, i));
    }

    /** Armour and weapon material. "Mode kit" is the same for every tier, as in tier testing. */
    public static String material(int gear, int mode) {
        int g = clamp(gear, GEARS);
        if (g >= 1 && g <= 3) {
            return GEARS.get(g).toLowerCase(java.util.Locale.ROOT);
        }
        return mode == CRYSTAL ? "netherite" : "diamond";
    }

    /** Item id of the weapon the bot holds between attacks (mace mode fights on the ground with a sword). */
    public static String weapon(int mode, String material) {
        return switch (clamp(mode, MODES)) {
            case AXE -> material + "_axe";
            case MACE -> "mace"; // the mace has no material variants
            case SPEAR -> material + "_spear";
            default -> material + "_sword";
        };
    }

    /** Ticks between two hits with that weapon. */
    public static int weaponTicks(int mode) {
        return switch (clamp(mode, MODES)) {
            case AXE -> 20;
            case SPEAR -> 17;
            default -> 12;
        };
    }

    /** Damage of one ordinary hit, before your armour. */
    public static float meleeDamage(int mode, String material) {
        int m = material.equals("iron") ? 0 : material.equals("diamond") ? 1 : 2;
        return switch (clamp(mode, MODES)) {
            case AXE -> m == 2 ? 10f : 9f;
            case SPEAR -> 3f + m;
            default -> 6f + m;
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
