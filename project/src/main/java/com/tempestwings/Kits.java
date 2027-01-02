package com.tempestwings;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The eight PvP loadouts, as data. No Minecraft classes, so SelfCheck can verify slots, stack sizes and enchantments
 * offline. The same table dresses the practice bot and builds the commands for your own inventory.
 *
 * <p>Enchantments and counts follow the Tutorial:PvP page of the Minecraft wiki (armour, weapons) and the unofficial
 * pvp-trainer kit lists (counts of crystals, anchors, potions). No source gives hotbar slot order: the order here is
 * ours (weapon in slot 1, totem or shield in the off hand). Sources are listed in project/README.md.
 */
public final class Kits {
    private Kits() {}

    /** One stack. slot is a vanilla item-slot name ("hotbar.0", "inventory.3", "armor.head", "weapon.offhand"). */
    public record Piece(String slot, String item, int count, String components, Map<String, Integer> enchants) {
        /** The same piece in another armour or weapon material (iron, diamond, netherite); other items are unchanged. */
        public String itemIn(String material) {
            return item.replaceFirst("^(iron|diamond|netherite)_(?=helmet|chestplate|leggings|boots|sword|axe|spear)",
                    material + "_");
        }
    }

    public static final String[] ARMOUR_SLOTS = {"armor.head", "armor.chest", "armor.legs", "armor.feet"};
    public static final String OFFHAND = "weapon.offhand";

    private static Map<String, Integer> enc(Object... pairs) {
        Map<String, Integer> map = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            map.put((String) pairs[i], (Integer) pairs[i + 1]);
        }
        return map;
    }

    private static final Map<String, Integer> PROT = enc("protection", 4, "unbreaking", 3, "mending", 1);
    private static final Map<String, Integer> BLAST = enc("blast_protection", 4, "unbreaking", 3, "mending", 1);
    private static final Map<String, Integer> BOOTS =
            enc("protection", 4, "feather_falling", 4, "unbreaking", 3, "mending", 1);
    private static final Map<String, Integer> CRYSTAL_HELMET = enc("protection", 4, "respiration", 3,
            "aqua_affinity", 1, "unbreaking", 3, "mending", 1);
    private static final Map<String, Integer> CRYSTAL_BOOTS = enc("protection", 4, "feather_falling", 4,
            "depth_strider", 3, "unbreaking", 3, "mending", 1);

    private static final Map<String, Integer> SWORD = enc("sharpness", 5, "sweeping_edge", 3, "unbreaking", 3, "mending", 1);
    private static final Map<String, Integer> CRYSTAL_SWORD =
            enc("sharpness", 5, "sweeping_edge", 3, "knockback", 1, "unbreaking", 3, "mending", 1);
    private static final Map<String, Integer> POT_SWORD =
            enc("sharpness", 5, "fire_aspect", 2, "unbreaking", 3, "mending", 1);
    private static final Map<String, Integer> AXE = enc("sharpness", 5, "unbreaking", 3, "mending", 1);
    private static final Map<String, Integer> SHIELD = enc("unbreaking", 3, "mending", 1);
    private static final Map<String, Integer> SMASH_MACE =
            enc("density", 5, "wind_burst", 1, "unbreaking", 3, "mending", 1);
    private static final Map<String, Integer> BREACH_MACE = enc("breach", 4, "unbreaking", 3, "mending", 1);
    private static final Map<String, Integer> SPEAR = enc("lunge", 3, "unbreaking", 3, "mending", 1);
    private static final Map<String, Integer> BOW = enc("power", 5, "flame", 1, "unbreaking", 3, "mending", 1);
    private static final Map<String, Integer> CROSSBOW =
            enc("quick_charge", 3, "multishot", 1, "unbreaking", 3, "mending", 1);
    private static final Map<String, Integer> PICKAXE = enc("efficiency", 5, "unbreaking", 3, "mending", 1);
    private static final Map<String, Integer> ELYTRA = enc("unbreaking", 3, "mending", 1);
    private static final Map<String, Integer> NONE = Map.of();

    private static final String HEAL = "minecraft:potion_contents={potion:\"minecraft:strong_healing\"}";
    private static final String STRENGTH = "minecraft:potion_contents={potion:\"minecraft:strong_strength\"}";
    private static final String SPEED = "minecraft:potion_contents={potion:\"minecraft:strong_swiftness\"}";
    private static final String FIRE_RES = "minecraft:potion_contents={potion:\"minecraft:long_fire_resistance\"}";
    private static final String ROCKETS = "minecraft:fireworks={flight_duration:3}";

    /** Builds one kit's pieces: hotbar entries first, then main-inventory entries in the order added. */
    private static final class Builder {
        final List<Piece> out = new ArrayList<>();
        int hotbar;
        int inventory;

        Builder armour(String mat, Map<String, Integer> head, Map<String, Integer> chest, Map<String, Integer> legs,
                       Map<String, Integer> boots) {
            out.add(new Piece("armor.head", mat + "_helmet", 1, "", head));
            out.add(new Piece("armor.chest", mat + "_chestplate", 1, "", chest));
            out.add(new Piece("armor.legs", mat + "_leggings", 1, "", legs));
            out.add(new Piece("armor.feet", mat + "_boots", 1, "", boots));
            return this;
        }

        /** The chest slot holds an elytra instead of the chestplate. */
        Builder elytra() {
            out.set(1, new Piece("armor.chest", "elytra", 1, "", ELYTRA));
            return this;
        }

        Builder standard(String mat) {
            return armour(mat, PROT, PROT, PROT, BOOTS);
        }

        Builder offhand(String item, Map<String, Integer> enchants) {
            out.add(new Piece(OFFHAND, item, 1, "", enchants));
            return this;
        }

        Builder hot(String item, int count, Map<String, Integer> enchants) {
            return hot(item, count, "", enchants);
        }

        Builder hot(String item, int count, String components, Map<String, Integer> enchants) {
            out.add(new Piece("hotbar." + hotbar++, item, count, components, enchants));
            return this;
        }

        Builder inv(String item, int count, Map<String, Integer> enchants) {
            return inv(item, count, "", enchants);
        }

        Builder inv(String item, int count, String components, Map<String, Integer> enchants) {
            out.add(new Piece("inventory." + inventory++, item, count, components, enchants));
            return this;
        }

        /** The same stack n times: single-item stacks such as potions and minecarts fill one slot each. */
        Builder invTimes(int n, String item, String components) {
            for (int i = 0; i < n; i++) {
                inv(item, 1, components, NONE);
            }
            return this;
        }

        Builder hotTimes(int n, String item, String components) {
            for (int i = 0; i < n; i++) {
                hot(item, 1, components, NONE);
            }
            return this;
        }
    }

    /** One kit per practice mode, in the order of {@link BotCommand#MODES}. */
    private static final List<List<Piece>> KITS = List.of(
            // Sword: diamond, sword and axe, shield in the off hand
            new Builder().standard("diamond").offhand("shield", SHIELD)
                    .hot("diamond_sword", 1, SWORD).hot("diamond_axe", 1, AXE).hot("golden_apple", 64, NONE)
                    .hot("ender_pearl", 16, NONE).hot("cooked_beef", 64, NONE)
                    .inv("ender_pearl", 16, NONE).inv("golden_apple", 64, NONE).out,
            // Axe + Shield: axe first, sword to follow up, both ranged weapons
            new Builder().standard("diamond").offhand("shield", SHIELD)
                    .hot("diamond_axe", 1, AXE).hot("diamond_sword", 1, SWORD).hot("bow", 1, BOW)
                    .hot("crossbow", 1, CROSSBOW).hot("arrow", 64, NONE).hot("golden_apple", 32, NONE)
                    .hot("ender_pearl", 16, NONE).hot("cooked_beef", 64, NONE)
                    .inv("arrow", 64, NONE).inv("golden_apple", 64, NONE).out,
            // Mace: netherite, smash mace (Density) and breach mace (Breach): the two cannot share one mace
            new Builder().standard("netherite").offhand("totem_of_undying", NONE)
                    .hot("mace", 1, SMASH_MACE).hot("mace", 1, BREACH_MACE).hot("netherite_sword", 1, SWORD)
                    .hot("netherite_axe", 1, AXE).hot("wind_charge", 64, NONE).hot("golden_apple", 64, NONE)
                    .hot("ender_pearl", 16, NONE).hot("totem_of_undying", 1, NONE).hot("shield", 1, SHIELD)
                    .inv("wind_charge", 64, NONE).inv("wind_charge", 64, NONE).inv("enchanted_golden_apple", 8, NONE)
                    .inv("ender_pearl", 16, NONE).inv("totem_of_undying", 1, NONE).inv("totem_of_undying", 1, NONE)
                    .inv("experience_bottle", 64, NONE)
                    .invTimes(2, "splash_potion", STRENGTH).invTimes(2, "splash_potion", SPEED).out,
            // Spear + Mace: lunge spear to close in, then the mace
            new Builder().standard("netherite").offhand("totem_of_undying", NONE)
                    .hot("netherite_spear", 1, SPEAR).hot("mace", 1, SMASH_MACE).hot("mace", 1, BREACH_MACE)
                    .hot("netherite_axe", 1, AXE).hot("wind_charge", 64, NONE).hot("golden_apple", 64, NONE)
                    .hot("ender_pearl", 16, NONE).hot("totem_of_undying", 1, NONE).hot("shield", 1, SHIELD)
                    .inv("wind_charge", 64, NONE).inv("wind_charge", 64, NONE).inv("cooked_beef", 64, NONE)
                    .inv("ender_pearl", 16, NONE).inv("totem_of_undying", 1, NONE).inv("totem_of_undying", 1, NONE)
                    .invTimes(2, "splash_potion", STRENGTH).invTimes(2, "splash_potion", SPEED).out,
            // Crystal: obsidian, crystals, anchors and glowstone, eight totems in all
            new Builder().armour("netherite", CRYSTAL_HELMET, PROT, BLAST, CRYSTAL_BOOTS)
                    .offhand("totem_of_undying", NONE)
                    .hot("netherite_sword", 1, CRYSTAL_SWORD).hot("obsidian", 64, NONE).hot("end_crystal", 64, NONE)
                    .hot("respawn_anchor", 64, NONE).hot("glowstone", 64, NONE).hot("netherite_pickaxe", 1, PICKAXE)
                    .hot("golden_apple", 64, NONE).hot("ender_pearl", 16, NONE).hot("totem_of_undying", 1, NONE)
                    .inv("obsidian", 64, NONE).inv("end_crystal", 64, NONE).inv("respawn_anchor", 64, NONE)
                    .inv("glowstone", 64, NONE)
                    .inv("totem_of_undying", 1, NONE).inv("totem_of_undying", 1, NONE).inv("totem_of_undying", 1, NONE)
                    .inv("totem_of_undying", 1, NONE).inv("totem_of_undying", 1, NONE).inv("totem_of_undying", 1, NONE)
                    .inv("golden_apple", 64, NONE).inv("ender_pearl", 16, NONE).inv("ender_pearl", 16, NONE)
                    .inv("netherite_axe", 1, AXE).inv("crossbow", 1, CROSSBOW).inv("arrow", 64, NONE)
                    .inv("shield", 1, SHIELD).inv("potion", 1, STRENGTH, NONE).inv("potion", 1, SPEED, NONE)
                    .inv("experience_bottle", 64, NONE).out,
            // Elytra + Mace: elytra in the chest slot, a chestplate in the bag for the landing
            new Builder().standard("netherite").elytra().offhand("totem_of_undying", NONE)
                    .hot("mace", 1, SMASH_MACE).hot("wind_charge", 64, NONE).hot("firework_rocket", 64, ROCKETS, NONE)
                    .hot("golden_apple", 64, NONE).hot("ender_pearl", 16, NONE)
                    .hot("netherite_chestplate", 1, PROT).hot("mace", 1, BREACH_MACE)
                    .hot("totem_of_undying", 1, NONE).hot("shield", 1, SHIELD)
                    .inv("wind_charge", 64, NONE).inv("wind_charge", 64, NONE)
                    .inv("firework_rocket", 64, ROCKETS, NONE).inv("firework_rocket", 64, ROCKETS, NONE)
                    .inv("enchanted_golden_apple", 8, NONE).inv("ender_pearl", 16, NONE)
                    .inv("totem_of_undying", 1, NONE).inv("totem_of_undying", 1, NONE)
                    .inv("experience_bottle", 64, NONE).out,
            // Minecart: diamond, TNT carts and rails, a Flame bow to light them
            new Builder().armour("diamond", PROT, PROT, BLAST, BOOTS).offhand("totem_of_undying", NONE)
                    .hot("diamond_sword", 1, SWORD).hot("bow", 1, BOW).hot("rail", 64, NONE)
                    .hot("tnt_minecart", 1, NONE).hot("tnt_minecart", 1, NONE).hot("flint_and_steel", 1, NONE)
                    .hot("golden_apple", 64, NONE).hot("ender_pearl", 16, NONE).hot("arrow", 64, NONE)
                    .invTimes(7, "tnt_minecart", "").inv("diamond_axe", 1, AXE).inv("rail", 64, NONE)
                    .inv("activator_rail", 64, NONE).inv("redstone_block", 16, NONE).inv("cobweb", 64, NONE)
                    .inv("oak_log", 64, NONE).inv("cooked_beef", 64, NONE)
                    .inv("totem_of_undying", 1, NONE).inv("totem_of_undying", 1, NONE).inv("shield", 1, SHIELD)
                    .inv("arrow", 64, NONE).out,
            // NethPot: netherite, healing splash potions fill the bag, buff potions and fire resistance
            new Builder().standard("netherite").offhand("totem_of_undying", NONE)
                    .hot("netherite_sword", 1, POT_SWORD).hot("ender_pearl", 16, NONE).hot("golden_apple", 64, NONE)
                    .hotTimes(6, "splash_potion", HEAL)
                    .invTimes(15, "splash_potion", HEAL).invTimes(3, "potion", STRENGTH).invTimes(3, "potion", SPEED)
                    .invTimes(3, "potion", FIRE_RES)
                    .inv("totem_of_undying", 1, NONE).inv("totem_of_undying", 1, NONE)
                    .inv("experience_bottle", 64, NONE).out);

    /** All pieces of the kit for this practice mode (index into {@link BotCommand#MODES}). */
    public static List<Piece> kit(int mode) {
        return KITS.get(BotCommand.clamp(mode, BotCommand.MODES));
    }

    /** The piece in this slot, or null. */
    public static Piece piece(int mode, String slot) {
        for (Piece p : kit(mode)) {
            if (p.slot().equals(slot)) {
                return p;
            }
        }
        return null;
    }

    /** The first hotbar slot: what the kit fights with. */
    public static Piece weapon(int mode) {
        return piece(mode, "hotbar.0");
    }

    /** The Density mace of the kit (the smash mace), or null when the kit has none. */
    public static Piece smashMace(int mode) {
        for (Piece p : kit(mode)) {
            if (p.item().equals("mace") && p.enchants().containsKey("density")) {
                return p;
            }
        }
        return null;
    }

    /** The kit's axe, or null when it has none. */
    public static Piece axe(int mode) {
        for (Piece p : kit(mode)) {
            if (p.item().endsWith("_axe")) {
                return p;
            }
        }
        return null;
    }

    /** "minecraft:item[components] count" as the /item command wants it. */
    public static String stackText(Piece p) {
        List<String> parts = new ArrayList<>();
        if (!p.components().isEmpty()) {
            parts.add(p.components());
        }
        if (!p.enchants().isEmpty()) {
            StringBuilder e = new StringBuilder("minecraft:enchantments={");
            boolean first = true;
            for (Map.Entry<String, Integer> en : p.enchants().entrySet()) {
                e.append(first ? "" : ",").append("\"minecraft:").append(en.getKey()).append("\":").append(en.getValue());
                first = false;
            }
            parts.add(e.append('}').toString());
        }
        return "minecraft:" + p.item() + (parts.isEmpty() ? "" : "[" + String.join(",", parts) + "]");
    }

    /**
     * The commands that make the target's inventory exactly this kit: clear first, so nothing of the previous kit
     * is left, then one /item replace per slot. Needs cheats on, like the old /give list.
     */
    public static List<String> commands(int mode, String target) {
        List<String> lines = new ArrayList<>();
        lines.add("clear " + target);
        for (Piece p : kit(mode)) {
            lines.add("item replace entity " + target + " " + p.slot() + " with " + stackText(p) + " " + p.count());
        }
        return lines;
    }

    /** Mode name for the log and messages, as shown in the menu. */
    public static String name(int mode) {
        return BotCommand.MODES.get(BotCommand.clamp(mode, BotCommand.MODES)).toLowerCase(Locale.ROOT);
    }
}
