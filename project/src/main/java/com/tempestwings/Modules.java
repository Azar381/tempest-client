package com.tempestwings;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import net.minecraft.client.MinecraftClient;

/** Every on/off module, grouped by category. The Home page and the quick panel list these. */
public final class Modules {
    private Modules() {}

    public record Mod(String name, String category, String about, BooleanSupplier on, Consumer<Boolean> set) {}

    public static final String[] CATEGORIES = {"Textures", "Combat", "Visuals", "Player"};
    public static final List<Mod> ALL = new ArrayList<>();

    private static final String[] HUD_ABOUT = {"Frames per second", "Your block position", "Horizontal speed",
            "Latency to the server", "Physical mouse clicks per second", "Real clock time", "Movement keys held",
            "Left and right mouse buttons, with their click rate", "Attack and use key presses per second"};

    static {
        add("Elytra texture", "Textures", "Draw the animated wings on your elytra",
                () -> WingConfig.enabled, v -> WingConfig.enabled = v);
        add("Wings out", "Textures", "Summon or dismiss your equipped elytra wings",
                () -> WingConfig.wingsActive, v -> TempestWingsClient.setWings(MinecraftClient.getInstance(), v));
        add("Hit effect", "Combat", "Particles on what you swing at",
                () -> WingConfig.hitFx, v -> WingConfig.hitFx = v);
        add("Kill effect", "Combat", "Particles when your target dies",
                () -> WingConfig.killFx, v -> WingConfig.killFx = v);
        add("Blade trail", "Combat", "An arc of dust when you swing a sword or axe",
                () -> WingConfig.bladeFx, v -> WingConfig.bladeFx = v);
        add("Jump circle", "Visuals", "A ring of dust when you jump",
                () -> WingConfig.jumpFx, v -> WingConfig.jumpFx = v);
        add("Drift", "Visuals", "Dust floating around you",
                () -> WingConfig.driftFx, v -> WingConfig.driftFx = v);
        add("Zoom", "Player", "Hold or toggle the zoom key",
                () -> WingConfig.zoomOn, v -> WingConfig.zoomOn = v);
        add("Custom crosshair", "Player", "Your own first-person crosshair",
                () -> WingConfig.xhOn, v -> WingConfig.xhOn = v);
        add("Motion blur", "Visuals", "Smears the view while the camera turns",
                () -> WingConfig.motionBlur, v -> WingConfig.motionBlur = v);
        add("Bloom", "Visuals", "Soft glow around bright things",
                () -> WingConfig.bloom, v -> WingConfig.bloom = v);
        add("Sun rays", "Visuals", "Light shafts when you look near the sun",
                () -> WingConfig.sunRays, v -> WingConfig.sunRays = v);
        add("Fullbright", "Visuals", "See in the dark",
                () -> WingConfig.fullbright, v -> WingConfig.fullbright = v);
        add("Enhanced rain", "Visuals", "Extra splashes on the ground while it rains",
                () -> WingConfig.rainFx, v -> WingConfig.rainFx = v);
        add("Ground mist", "Visuals", "Thin particle mist around you",
                () -> WingConfig.mistFx, v -> WingConfig.mistFx = v);
        add("Menu materials", "Visuals", "Animated surfaces behind the Tempest menus", () -> WingConfig.matId > 0,
                v -> WingConfig.matId = v ? 1 : 0);
        add("Block outline", "Visuals", "Your colours on the box around the targeted block",
                () -> WingConfig.outlineOn, v -> WingConfig.outlineOn = v);
        add("Particle aura", "Visuals", "Cosmetic particles around you", () -> WingConfig.auraOn,
                v -> WingConfig.auraOn = v);
        add("Hide weather", "Visuals", "No rain, snow or thunder on your screen",
                () -> WingConfig.hideWeather, v -> WingConfig.hideWeather = v);
        for (int i = 0; i < HudOverlay.NAMES.length; i++) {
            int n = i;
            add("HUD: " + HudOverlay.NAMES[i], "Player", HUD_ABOUT[i],
                    () -> WingConfig.hudOn[n], v -> WingConfig.hudOn[n] = v);
        }
    }

    private static void add(String name, String category, String about, BooleanSupplier on, Consumer<Boolean> set) {
        ALL.add(new Mod(name, category, about, on, set));
    }

    /** The description for a setting title, or null if that setting is not a module. */
    public static String about(String name) {
        for (Mod m : ALL) {
            if (m.name().equals(name)) {
                return m.about();
            }
        }
        return null;
    }

    public static int enabled() {
        int n = 0;
        for (Mod m : ALL) {
            if (m.on().getAsBoolean()) {
                n++;
            }
        }
        return n;
    }
}
