package com.tempestwings;

import java.util.List;

/**
 * The seven custom anime Totem of Undying designs. The ids and model-data values are the ones of the original
 * resource pack (assets/minecraft/items/totem_of_undying.json maps model data 1001-1007 to the seven models), so a
 * server that hands out totems with that model data shows the same art. No Minecraft classes.
 */
public final class Totems {
    private Totems() {}

    public record Totem(String name, int assetId, int modelData) {
        /** The PNG inside the jar; the menu previews and the in-game item model use this same file. */
        public String texturePath() {
            return "textures/item/totem/" + assetId + ".png";
        }

        public String modelId() {
            return "tempestwings:item/totem/" + assetId;
        }
    }

    public static final List<Totem> ALL = List.of(
            new Totem("Ciel 1", 483044, 1001),
            new Totem("Alya", 483045, 1002),
            new Totem("Haimiya", 483046, 1003),
            new Totem("Kurumi 1", 483047, 1004),
            new Totem("Female Rimuru", 483048, 1005),
            new Totem("Kurumi 2", 483049, 1006),
            new Totem("Ciel 2", 483050, 1007));

    /** The design at this index of {@link #ALL}, or null (vanilla totem) when it is -1 or out of range. */
    public static Totem at(int index) {
        return index >= 0 && index < ALL.size() ? ALL.get(index) : null;
    }
}
