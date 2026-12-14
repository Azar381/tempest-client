package com.tempestwings;

import java.util.ArrayList;
import java.util.List;

import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.fabricmc.fabric.api.resource.v1.pack.PackActivationType;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.resource.ResourcePackManager;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

/**
 * The texture packs that ship inside the mod jar (src/main/resources/resourcepacks/&lt;pack&gt;). Each one is
 * registered with Fabric API as a normal resource pack, so it also shows up in the vanilla Resource Packs
 * screen. The menu (Style Library page) picks at most one pack per category, so e.g. two totem styles never fight.
 * ARMOR has no bundled styles: armor comes from creator packs the player installs (see the README).
 */
public final class TexturePacks {
    private TexturePacks() {}

    public enum Category {
        MELEE("Melee weapons"),
        FOOD("Foods"),
        ARMOR("Armor"),
        CRYSTAL("End crystal"),
        ANCHOR("Respawn anchor"),
        TOTEM("Totem of Undying"),
        FIRE("Fire"),
        GLINT("Enchantment glint");

        public final String label;

        Category(String label) {
            this.label = label;
        }
    }

    /** One selectable style: the pack folder name (resourcepacks/&lt;pack&gt;) and the name shown in the menu. */
    public record Option(Category category, String pack, String name) {}

    public static final List<Option> OPTIONS = List.of(
            new Option(Category.MELEE, "tw_melee_anime", "Anime Edge"),
            new Option(Category.MELEE, "tw_melee_crystal", "Crystal Forge"),
            new Option(Category.MELEE, "tw_melee_classic", "Pixel Classic"),

            new Option(Category.FOOD, "tw_food_juicy", "Juicy Shine"),
            new Option(Category.FOOD, "tw_food_pastel", "Pastel Cute"),
            new Option(Category.FOOD, "tw_food_retro", "Retro Bite"),

            new Option(Category.CRYSTAL, "tw_crystal_amethyst", "Amethyst"),
            new Option(Category.CRYSTAL, "tw_crystal_ruby", "Ruby"),
            new Option(Category.CRYSTAL, "tw_crystal_aqua", "Aqua Prism"),

            new Option(Category.ANCHOR, "tw_anchor_void", "Void Rune"),
            new Option(Category.ANCHOR, "tw_anchor_ember", "Ember Rune"),
            new Option(Category.ANCHOR, "tw_anchor_frost", "Frost Rune"),

            new Option(Category.TOTEM, "tw_totem_sakura", "Sakura Spirit"),
            new Option(Category.TOTEM, "tw_totem_oni", "Oni Mask"),
            new Option(Category.TOTEM, "tw_totem_kitsune", "Kitsune"),
            new Option(Category.TOTEM, "tw_totem_celestial", "Celestial Star"),
            new Option(Category.TOTEM, "tw_totem_shadow", "Shadow Ninja"),
            new Option(Category.TOTEM, "tw_totem_blaze", "Blaze Spirit"),

            new Option(Category.FIRE, "tw_fire_low4", "Low fire (4 px)"),
            new Option(Category.FIRE, "tw_fire_low8", "Low fire (8 px)"),
            new Option(Category.FIRE, "tw_fire_low12", "Low fire (12 px)"),
            new Option(Category.FIRE, "tw_fire_soul", "Soul blue"),
            new Option(Category.FIRE, "tw_fire_violet", "Violet flame"),

            new Option(Category.GLINT, "tw_glint_crimson", "Crimson"),
            new Option(Category.GLINT, "tw_glint_cyan", "Cyan"),
            new Option(Category.GLINT, "tw_glint_gold", "Gold"));

    public static List<Option> of(Category category) {
        List<Option> list = new ArrayList<>();
        for (Option o : OPTIONS) {
            if (o.category() == category) {
                list.add(o);
            }
        }
        return list;
    }

    /** Registers every pack with Fabric API (called once at start-up). Packs start switched off. */
    public static void registerAll() {
        FabricLoader.getInstance().getModContainer(TempestWingsClient.MOD_ID).ifPresent(container -> {
            for (Option o : OPTIONS) {
                ResourceLoader.registerBuiltinPack(Identifier.of(TempestWingsClient.MOD_ID, o.pack()), container,
                        Text.literal("TEMPEST CLIENT: " + o.category().label + " - " + o.name()),
                        PackActivationType.NORMAL);
            }
        });
    }

    /** The profile id the game uses for one of our packs, or null if it is not known (yet). */
    private static String findId(ResourcePackManager manager, String pack) {
        for (String id : manager.getIds()) {
            if (id.equals(pack) || id.endsWith(":" + pack) || id.endsWith("/" + pack)) {
                return id;
            }
        }
        return null;
    }

    /** The option of this category that is switched on right now, or null for "Default" (vanilla). */
    public static Option current(Category category) {
        ResourcePackManager manager = MinecraftClient.getInstance().getResourcePackManager();
        for (Option o : of(category)) {
            String id = findId(manager, o.pack());
            if (id != null && manager.getEnabledIds().contains(id)) {
                return o;
            }
        }
        return null;
    }

    /** Switches on exactly this option for its category (null = back to vanilla). Call {@link #apply()} afterwards. */
    public static void select(Category category, Option option) {
        ResourcePackManager manager = MinecraftClient.getInstance().getResourcePackManager();
        for (Option o : of(category)) {
            String id = findId(manager, o.pack());
            if (id != null && o != option) {
                manager.disable(id);
            }
        }
        if (option != null) {
            String id = findId(manager, option.pack());
            if (id != null) {
                manager.enable(id);
            }
        }
    }

    /** Saves the enabled pack list to options.txt and reloads the resources (what the Resource Packs screen does). */
    public static void apply() {
        MinecraftClient mc = MinecraftClient.getInstance();
        ResourcePackManager manager = mc.getResourcePackManager();
        mc.options.resourcePacks.clear();
        mc.options.resourcePacks.addAll(manager.getEnabledIds());
        mc.options.write();
        mc.reloadResources();
    }
}
