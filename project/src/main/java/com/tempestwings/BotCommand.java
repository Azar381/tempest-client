package com.tempestwings;

import java.util.List;
import java.util.stream.Stream;

/** Practice bot data: tiers, modes, gear and damage (the kits are in {@link Kits}). No Minecraft classes. */
public final class BotCommand {
    private BotCommand() {}

    /** Community tier ladder, weakest first (index = tier). */
    public static final List<String> TIERS =
            List.of("LT5", "HT5", "LT4", "HT4", "LT3", "HT3", "LT2", "HT2", "LT1", "HT1");
    /** The first five fight with their own behaviour; the last three are kits that reuse one (see {@link #behaviour}). */
    public static final List<String> MODES =
            List.of("Sword", "Axe + Shield", "Mace", "Spear + Mace", "Crystal", "Elytra + Mace", "Minecart", "NethPot");
    public static final List<String> GEARS =
            List.of("Mode kit", "Iron", "Diamond", "Netherite", "No armor", "Copy my gear",
                    "Saved kit 1", "Saved kit 2", "Saved kit 3");
    public static final List<String> MY_KITS = Stream.of(Stream.of("Match bot mode"), MODES.stream(),
            Stream.of("Saved kit 1", "Saved kit 2", "Saved kit 3")).flatMap(x -> x).toList();
    public static final int SWORD = 0;
    public static final int AXE = 1;
    public static final int MACE = 2;
    public static final int SPEAR = 3;
    public static final int CRYSTAL = 4;
    public static final int ELYTRA_MACE = 5;
    public static final int CART = 6;
    public static final int NETHPOT = 7;
    public static final int NO_ARMOR = 4;
    public static final int COPY_GEAR = 5;
    /** Gear values from here on are your saved inventories. */
    public static final int SAVED_GEAR = 6;
    public static final int SAVED_KITS = 3;

    /** Which saved kit this gear value means, or -1. */
    public static int savedSlot(int gear) {
        return gear >= SAVED_GEAR && gear < SAVED_GEAR + SAVED_KITS ? gear - SAVED_GEAR : -1;
    }

    /** The practice mode a set of item ids is for; {@code firstWeapon} is the leftmost weapon in the hotbar. */
    public static int detect(java.util.Set<String> items, String firstWeapon, boolean healingSplash) {
        if (items.contains("end_crystal") && items.contains("obsidian")) {
            return CRYSTAL;
        }
        if (items.contains("tnt_minecart") && items.contains("rail")) {
            return CART;
        }
        boolean spear = items.stream().anyMatch(i -> i.endsWith("_spear"));
        if (items.contains("mace")) {
            return spear ? SPEAR : items.contains("elytra") ? ELYTRA_MACE : MACE;
        }
        if (spear) {
            return SPEAR;
        }
        if (healingSplash) {
            return NETHPOT;
        }
        return firstWeapon.endsWith("_axe") ? AXE : SWORD;
    }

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

    /**
     * The fighting style a mode plays with. Elytra + Mace leaps like Mace; Minecart and NethPot fight with a sword.
     * On top of that the Minecart bot lays TNT carts and the NethPot bot heals with potions ({@link BotBrain}).
     * A kit with an Elytra and rockets really flies to its mace smash.
     */
    public static int behaviour(int mode) {
        return switch (clamp(mode, MODES)) {
            case ELYTRA_MACE -> MACE;
            case CART, NETHPOT -> SWORD;
            default -> clamp(mode, MODES);
        };
    }

    /** Armour and weapon material. "Mode kit" is the same for every tier, as in tier testing. */
    public static String material(int gear, int mode) {
        int g = clamp(gear, GEARS);
        if (g >= 1 && g <= 3) {
            return GEARS.get(g).toLowerCase(java.util.Locale.ROOT);
        }
        return mode == CRYSTAL || mode == NETHPOT ? "netherite" : "diamond";
    }

    /** Item id of the weapon the bot holds between attacks (mace mode fights on the ground with a sword). */
    public static String weapon(int mode, String material) {
        return switch (behaviour(mode)) {
            case AXE -> material + "_axe";
            case MACE -> "mace"; // the mace has no material variants
            case SPEAR -> material + "_spear";
            default -> material + "_sword";
        };
    }

    /** Ticks between two hits with that weapon. */
    public static int weaponTicks(int mode) {
        return switch (behaviour(mode)) {
            case AXE -> 20;
            case SPEAR -> 17;
            default -> 12;
        };
    }

    /** Damage of one ordinary hit, before your armour. */
    public static float meleeDamage(int mode, String material) {
        int m = material.equals("iron") ? 0 : material.equals("diamond") ? 1 : 2;
        return switch (behaviour(mode)) {
            case AXE -> m == 2 ? 10f : 9f;
            case SPEAR -> 3f + m;
            default -> 6f + m;
        };
    }

    /**
     * One axis of ground speed for the next tick: the bot closes 35% of the gap to {@code want}, so it speeds up and turns
     * over a few ticks like a player and does not flip direction in one. {@code velocity} is what the game kept after
     * friction (x0.546 on ground), so it is scaled back to what the bot moved by last tick.
     */
    public static double ease(double velocity, double want) {
        double last = velocity / 0.546;
        return last + (want - last) * 0.35;
    }

    /**
     * What the held weapon's enchantments add to one hit, before armour: Sharpness gives 0.5 per level plus 0.5, Density
     * (mace smash only) 0.5 per block fallen per level. Fire Aspect and Knockback are applied by the bot itself.
     */
    public static float enchantDamage(java.util.Map<String, Integer> enchants, boolean smash, double fall) {
        int sharp = enchants.getOrDefault("sharpness", 0);
        float bonus = sharp > 0 ? 0.5f * sharp + 0.5f : 0f;
        if (smash) {
            bonus += 0.5f * enchants.getOrDefault("density", 0) * (float) Math.max(0, fall);
        }
        return bonus;
    }

    /** Mace hit after falling {@code fall} blocks: the vanilla smash bonus above 1.5 blocks. */
    public static float smashDamage(double fall) {
        if (fall <= 1.5) {
            return 6f;
        }
        double bonus = fall <= 3 ? 4 * fall : fall <= 8 ? 12 + 2 * (fall - 3) : 22 + (fall - 8);
        return (float) (6 + bonus);
    }
}
