package com.tempestwings;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

import org.lwjgl.glfw.GLFW;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;

/**
 * The TEMPEST CLIENT menu (F10 or Right Ctrl): a floating, draggable dark panel with a sidebar, a greeting header,
 * a clock, a search box and rounded setting cards. Pages: Wings, Effects, Visuals, Resources (texture
 * packs), Keybinds and Interface. Everything is drawn by hand with {@link DrawContext#fill}, so there are
 * no vanilla widgets and no full-screen background - the game keeps running behind it.
 */
public class WingsScreen extends Screen {
    // ---------------------------------------------------------------- palette
    /** panel, sidebar, card, card hover, text, sub text */
    private static final int[][] THEMES = {
            {0xFF0B0B0F, 0xFF101016, 0xFF15151C, 0xFF22222C, 0xFFF2F2F6, 0xFF8B8B98},
            {0xFF0A0F1F, 0xFF0E1528, 0xFF141C33, 0xFF1D2846, 0xFFEAF0FF, 0xFF7F8CAD},
            {0xFF111111, 0xFF171717, 0xFF222222, 0xFF2E2E2E, 0xFFFFFFFF, 0xFF9A9A9A}};
    private static final String[] THEME_NAMES = {"Tempest", "Midnight", "Mono"};
    private static final int[] ACCENTS = {0xE3263A, 0xFF6B9A, 0xFF8A3D, 0x3DDC97, 0x5CC8FF, 0xFFD166, 0xE8E8EE,
            0x8B7CFF};
    private static final String[] ACCENT_NAMES = {"Crimson", "Rose", "Ember", "Mint", "Ice", "Gold", "White", "Aurora"};
    private static final int OFF_COLOR = 0xFF3A3A46;
    private static final String[] BG_NAMES = {"Game", "Sunset", "Starry Night", "Aurora", "Galaxy Nebula", "Blue Sky"};
    /** max width and height of the panel for Compact, Normal and Large */
    private static final int[][] MENU_DIMS = {{400, 270}, {500, 320}, {600, 380}};

    // ---------------------------------------------------------------- pages
    private enum Page {
        HOME("Home"), WINGS("Wings"), EFFECTS("Effects"), CAMERA("Camera"), COMBAT("Combat"), MOVEMENT("Movement"),
        VISUALS("Visuals"), PLAYER("Player"), WORLD("World"), HUD("HUD"), RESOURCES("Style Library"),
        KEYBINDS("Keybinds"), INTERFACE("Interface");

        final String title;

        Page(String title) {
            this.title = title;
        }

        String blurb() {
            return switch (this) {
                case HOME -> "Your stats and every module";
                case WINGS -> "Style, size and flap speed";
                case EFFECTS -> "Glow, particles and behaviour";
                case CAMERA -> "Orbit, low-angle shot and cinematic sequence";
                case COMBAT -> "Hit and kill effects, practice bot";
                case MOVEMENT -> "Jump circles and drift";
                case VISUALS -> "Blur, fire and held items";
                case PLAYER -> "Zoom and custom crosshair";
                case WORLD -> "Weather and time of day";
                case HUD -> "FPS, coordinates and speed boxes";
                case RESOURCES -> "One texture style per category";
                case KEYBINDS -> "Rebind every key";
                case INTERFACE -> "Colors, shape, background and window";
            };
        }

        String[] icon() {
            return switch (this) {
                case HOME -> new String[]{"...#...", "..###..", ".#####.", "#######", ".#...#.", ".#.#.#.", ".#####."};
                case HUD -> new String[]{"##...##", "#.....#", ".......", "...#...", ".......", "#.....#", "##...##"};
                case COMBAT -> new String[]{"#.....#", ".#...#.", "..#.#..", "...#...", "..#.#..", ".#...#.", "#.....#"};
                case CAMERA -> new String[]{"..###..", ".#####.", "#######", "#.###.#", "#.###.#", "#######", "......."};
                case WINGS -> new String[]{"#.....#", "##...##", "###.###", ".#####.", "..###..", "...#...", "......."};
                case EFFECTS -> new String[]{"...#...", ".#.#.#.", "..###..", "#######", "..###..", ".#.#.#.", "...#..."};
                case MOVEMENT -> new String[]{"...#...", "....#..", "#######", "....#..", "...#...", ".......", "......."};
                case VISUALS -> new String[]{".......", "..###..", ".#...#.", "#..#..#", ".#...#.", "..###..", "......."};
                case PLAYER -> new String[]{"..###..", "..###..", "...#...", ".#####.", "#.###.#", "..#.#..", ".##.##."};
                case WORLD -> new String[]{"..###..", ".#.#.#.", "#..#..#", "#######", "#..#..#", ".#.#.#.", "..###.."};
                case RESOURCES -> new String[]{"###.###", "###.###", "###.###", ".......", "###.###", "###.###", "###.###"};
                case KEYBINDS -> new String[]{"#######", "#.....#", "#.###.#", "#.###.#", "#.....#", "#######", "..#.#.."};
                case INTERFACE -> new String[]{".......", "#.#####", ".......", "#####.#", ".......", "##.####", "......."};
            };
        }
    }

    // ---------------------------------------------------------------- rows
    private interface FloatSupplier {
        float get();
    }

    private abstract static class Row {
        final String title;

        Row(String title) {
            this.title = title;
        }

        int height() {
            return 30;
        }

        boolean setting() {
            return true;
        }
    }

    private static final class Header extends Row {
        Header(String title) {
            super(title);
        }

        @Override
        int height() {
            return 18;
        }

        @Override
        boolean setting() {
            return false;
        }
    }

    private static final class Note extends Row {
        Note(String title) {
            super(title);
        }

        @Override
        int height() {
            return 14;
        }

        @Override
        boolean setting() {
            return false;
        }
    }

    /** A read-only label and value, for the Home stats. */
    private static final class Info extends Row {
        final Supplier<String> value;

        Info(String title, Supplier<String> value) {
            super(title);
            this.value = value;
        }

        @Override
        int height() {
            return 22;
        }

        @Override
        boolean setting() {
            return false;
        }
    }

    private static final class Toggle extends Row {
        final BooleanSupplier get;
        final Consumer<Boolean> set;

        Toggle(String title, BooleanSupplier get, Consumer<Boolean> set) {
            super(title);
            this.get = get;
            this.set = set;
        }
    }

    private static final class Slider extends Row {
        final float min;
        final float max;
        final float step;
        final FloatSupplier get;
        final Consumer<Float> set;
        final java.util.function.Function<Float, String> fmt;

        Slider(String title, float min, float max, float step, FloatSupplier get, Consumer<Float> set,
               java.util.function.Function<Float, String> fmt) {
            super(title);
            this.min = min;
            this.max = max;
            this.step = step;
            this.get = get;
            this.set = set;
            this.fmt = fmt;
        }
    }

    private static final class Choice extends Row {
        final Supplier<List<String>> names;
        final IntSupplier get;
        final IntConsumer set;

        Choice(String title, Supplier<List<String>> names, IntSupplier get, IntConsumer set) {
            super(title);
            this.names = names;
            this.get = get;
            this.set = set;
        }
    }

    private static final class Bind extends Row {
        final KeyBinding key;

        Bind(String title, KeyBinding key) {
            super(title);
            this.key = key;
        }
    }

    private static final class Action extends Row {
        final String label;
        final Runnable run;

        Action(String title, String label, Runnable run) {
            super(title);
            this.label = label;
            this.run = run;
        }
    }

    /** Three wing-style cards side by side. */
    private static final class StyleRow extends Row {
        final int first;

        StyleRow(int first) {
            super("Style");
            this.first = first;
        }

        @Override
        int height() {
            return 66;
        }

        @Override
        boolean setting() {
            return false;
        }
    }

    private record Placed(Row row, int x, int y, int w, int h) {}

    // ---------------------------------------------------------------- state
    private final long openedAt = System.currentTimeMillis();
    private final Map<Page, List<Row>> pages = new EnumMap<>(Page.class);
    private Page page = Page.HOME;
    private int slot;
    private float anim = 0f;
    private float scroll = 0f;
    private int px;
    private int py;
    private int pw;
    private int ph;
    private int sbW;
    private boolean draggingPanel;
    private int dragDx;
    private int dragDy;
    private Slider dragSlider;
    private Placed dragPlaced;
    private Bind listening;
    private String search = "";
    private boolean searchFocused;
    private boolean packsDirty;
    private String hint;
    private final Map<Row, Float> toggleAnim = new IdentityHashMap<>();
    private int contentTop;
    private int contentBottom;
    private int contentLeft;
    private int contentWidth;

    public WingsScreen() {
        super(Text.literal("TEMPEST CLIENT"));
        buildRows();
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    /** Saves however the menu goes away (Esc, a camera shot, death screen, another screen on top). */
    @Override
    public void removed() {
        WingConfig.save();
    }

    @Override
    public void close() {
        if (packsDirty) {
            packsDirty = false;
            TexturePacks.apply();
        }
        super.close();
    }

    // ---------------------------------------------------------------- rows
    private static String pct(float v) {
        return Math.round(v * 100f) + "%";
    }

    private static String times(float v) {
        return String.format(Locale.ROOT, "%.2fx", v);
    }

    private void buildRows() {
        List<Row> home = new ArrayList<>();
        home.add(new Header("You"));
        home.add(new Info("Player", () -> MinecraftClient.getInstance().getSession().getUsername()));
        home.add(new Info("World", WingsScreen::worldName));
        home.add(new Info("Players online", WingsScreen::onlineCount));
        home.add(new Info("This session", () -> PlayStats.fmt(PlayStats.session())));
        home.add(new Info("Today", () -> PlayStats.fmt(PlayStats.today())));
        home.add(new Info("Total", () -> PlayStats.fmt(PlayStats.total())));
        home.add(new Info("Launches", () -> Integer.toString(PlayStats.launches())));
        home.add(new Info("Modules on", () -> Modules.enabled() + " of " + Modules.ALL.size()));
        home.add(new Info("Saved profiles", WingsScreen::profileCount));
        home.add(new Note("Times count how long this client has been open. The game has no friends API, so none is shown."));
        home.add(new Header("Quick actions"));
        home.add(new Toggle("Wings out", () -> WingConfig.wingsActive,
                v -> TempestWingsClient.setWings(MinecraftClient.getInstance(), v)));
        home.add(new Action("Practice bot", "Summon bot", () -> PvpBot.summon(MinecraftClient.getInstance())));
        home.add(new Action("Wings", "Play reveal", () -> {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (!WingConfig.wingsActive) {
                TempestWingsClient.setWings(mc, true);
            } else if (mc.player != null) {
                WingAnimator.INSTANCE.trigger(mc.player.getId());
            }
        }));
        for (String cat : Modules.CATEGORIES) {
            home.add(new Header(cat));
            for (Modules.Mod m : Modules.ALL) {
                if (m.category().equals(cat)) {
                    home.add(new Toggle(m.name(), m.on(), m.set()));
                }
            }
        }
        pages.put(Page.HOME, home);

        List<Row> cam = new ArrayList<>();
        cam.add(new Header("Orbit"));
        cam.add(new Slider("Distance", 2f, 12f, 0.5f, () -> WingConfig.camDistance,
                v -> WingConfig.camDistance = v, v -> String.format(Locale.ROOT, "%.1f b", v)));
        cam.add(new Slider("Height", -4f, 8f, 0.25f, () -> WingConfig.camHeight,
                v -> WingConfig.camHeight = v, v -> String.format(Locale.ROOT, "%.2f b", v)));
        cam.add(new Slider("Speed (negative = reverse)", -120f, 120f, 5f, () -> WingConfig.camSpeed,
                v -> WingConfig.camSpeed = v, v -> Math.round(v) + " deg/s"));
        cam.add(new Choice("Easing", () -> List.of("Linear", "Smooth", "Cubic"), () -> WingConfig.camEase,
                i -> WingConfig.camEase = i));
        cam.add(new Slider("Fade in / out", 0.2f, 4f, 0.1f, () -> WingConfig.camBlendSec,
                v -> WingConfig.camBlendSec = v, v -> String.format(Locale.ROOT, "%.1f s", v)));
        cam.add(new Header("Shots"));
        cam.add(new Choice("Sequence preset", () -> {
            List<String> names = new ArrayList<>(List.of(CameraPath.PRESET_NAMES));
            if (presetIndex() == names.size()) {
                names.add("Custom");
            }
            return names;
        }, WingsScreen::presetIndex, i -> {
            if (i < CameraPath.PRESETS.length) {
                WingConfig.camSequence = CameraPath.PRESETS[i];
            }
        }));
        cam.add(new Action("Orbit", "Start / stop", () -> shot(CinematicCamera.Mode.ORBIT)));
        cam.add(new Action("Cinematic sequence", "Play / stop", () -> shot(CinematicCamera.Mode.SEQUENCE)));
        cam.add(new Action("Low angle", "Toggle low shot", () -> {
            MinecraftClient.getInstance().setScreen(null);
            CinematicCamera.toggleLowAngle(MinecraftClient.getInstance());
        }));
        cam.add(new Action("Stop", "Stop camera", CinematicCamera::interrupt));
        cam.add(new Note("Keys: F6 orbit, F7 sequence, F8 low angle (rebind in Keybinds). Pressing again fades out."));
        cam.add(new Note("Edit the sequence keyframes in tempestclient.properties: camSequence (time,angle,distance,height;...)."));
        pages.put(Page.CAMERA, cam);

        List<Row> hud = new ArrayList<>();
        hud.add(new Header("Boxes"));
        for (int i = 0; i < HudOverlay.NAMES.length; i++) {
            int n = i;
            hud.add(new Toggle(HudOverlay.NAMES[i], () -> WingConfig.hudOn[n], v -> WingConfig.hudOn[n] = v));
        }
        hud.add(new Header("Layout"));
        hud.add(new Slider("Box size", 50f, 200f, 10f, () -> WingConfig.hudScalePct,
                v -> WingConfig.hudScalePct = Math.round(v), v -> Math.round(v) + "%"));
        hud.add(new Action("Position", "Edit layout", () -> MinecraftClient.getInstance().setScreen(new HudEditScreen(this))));
        hud.add(new Action("Reset", "Reset positions", HudOverlay::resetPositions));
        pages.put(Page.HUD, hud);

        List<Row> combat = new ArrayList<>();
        combat.add(new Header("Hit effect"));
        combat.add(new Toggle("Hit effect", () -> WingConfig.hitFx, v -> WingConfig.hitFx = v));
        combat.add(new Choice("Hit style", () -> List.of(VisualFx.STYLES), () -> WingConfig.hitStyle, i -> WingConfig.hitStyle = i));
        combat.add(new Choice("Hit color", () -> List.of(VisualFx.COLORS), () -> WingConfig.hitColor, i -> WingConfig.hitColor = i));
        combat.add(new Slider("Hit particles", 4f, 40f, 2f, () -> WingConfig.hitAmount,
                v -> WingConfig.hitAmount = Math.round(v), v -> Integer.toString(Math.round(v))));
        combat.add(new Header("Kill effect"));
        combat.add(new Toggle("Kill effect", () -> WingConfig.killFx, v -> WingConfig.killFx = v));
        combat.add(new Choice("Kill style", () -> List.of(VisualFx.STYLES), () -> WingConfig.killStyle, i -> WingConfig.killStyle = i));
        combat.add(new Choice("Kill color", () -> List.of(VisualFx.COLORS), () -> WingConfig.killColor, i -> WingConfig.killColor = i));
        combat.add(new Slider("Kill particles", 10f, 80f, 5f, () -> WingConfig.killAmount,
                v -> WingConfig.killAmount = Math.round(v), v -> Integer.toString(Math.round(v))));
        combat.add(new Note("Hit effect plays when you swing at a target."));
        combat.add(new Note("Kill effect plays if it dies within 2 s."));
        combat.add(new Note("Color applies to the Dust style only."));
        combat.add(new Note("Particles are drawn on your client only."));
        combat.add(new Header("Practice bot"));
        combat.add(new Choice("Difficulty", () -> BotCommand.LEVELS, () -> WingConfig.botLevel,
                i -> WingConfig.botLevel = i));
        combat.add(new Choice("Practice mode", () -> BotCommand.MODES, () -> WingConfig.botMode,
                i -> WingConfig.botMode = i));
        combat.add(new Toggle("Bot moves and attacks", () -> WingConfig.botMoves, v -> WingConfig.botMoves = v));
        combat.add(new Choice("Bot gear", () -> BotCommand.GEARS, () -> WingConfig.botGear,
                i -> WingConfig.botGear = i));
        combat.add(new Slider("Bot health", 10f, 100f, 2f, () -> WingConfig.botHealth,
                v -> WingConfig.botHealth = Math.round(v), v -> Math.round(v) + " HP"));
        combat.add(new Action("Bot", "Summon bot", () -> PvpBot.summon(MinecraftClient.getInstance())));
        combat.add(new Action("Clean up", "Remove bots", () -> PvpBot.remove(MinecraftClient.getInstance())));
        combat.add(new Note("The mode picks the bot's kit. Summon again after"));
        combat.add(new Note("changing difficulty, mode, gear or health."));
        combat.add(new Header("Your kit"));
        combat.add(new Choice("Player kit", () -> BotCommand.MY_KITS, () -> WingConfig.myKit,
                i -> WingConfig.myKit = i));
        combat.add(new Action("My kit", "Give kit", () -> PvpBot.giveKit(MinecraftClient.getInstance())));
        combat.add(new Note("Singleplayer only. Give kit needs cheats on."));
        combat.add(new Note("The bot does real damage: you can die."));
        combat.add(new Note("A crystal you hit yourself breaks blocks."));
        pages.put(Page.COMBAT, combat);

        List<Row> move = new ArrayList<>();
        move.add(new Header("Jump circle"));
        move.add(new Toggle("Jump circle", () -> WingConfig.jumpFx, v -> WingConfig.jumpFx = v));
        move.add(new Choice("Circle color", () -> List.of(VisualFx.COLORS), () -> WingConfig.jumpColor, i -> WingConfig.jumpColor = i));
        move.add(new Slider("Circle size", 0.5f, 3f, 0.1f, () -> WingConfig.jumpSize,
                v -> WingConfig.jumpSize = v, v -> String.format(Locale.ROOT, "%.1f b", v)));
        move.add(new Header("Drift"));
        move.add(new Toggle("Drift", () -> WingConfig.driftFx, v -> WingConfig.driftFx = v));
        move.add(new Choice("Drift color", () -> List.of(VisualFx.COLORS), () -> WingConfig.driftColor, i -> WingConfig.driftColor = i));
        move.add(new Slider("Drift density", 1f, 8f, 1f, () -> WingConfig.driftAmount,
                v -> WingConfig.driftAmount = Math.round(v), v -> Integer.toString(Math.round(v))));
        move.add(new Note("Jump circle is a ring of dust that spreads out when you jump. Drift floats dust around you."));
        move.add(new Note("Both are plain particles: there are no 3D shapes."));
        pages.put(Page.MOVEMENT, move);

        List<Row> player = new ArrayList<>();
        player.add(new Header("Zoom"));
        player.add(new Toggle("Zoom", () -> WingConfig.zoomOn, v -> WingConfig.zoomOn = v));
        player.add(new Choice("Zoom mode", () -> List.of("Hold key", "Press to toggle"), () -> WingConfig.zoomMode,
                i -> WingConfig.zoomMode = i));
        player.add(new Slider("Zoom strength", 1.5f, 10f, 0.5f, () -> WingConfig.zoomFactor,
                v -> WingConfig.zoomFactor = v, WingsScreen::times));
        player.add(new Toggle("Smooth zoom", () -> WingConfig.zoomSmooth, v -> WingConfig.zoomSmooth = v));
        player.add(new Note("Default key Z, rebind it in Keybinds. Mouse sensitivity is not lowered while zoomed."));
        player.add(new Header("Crosshair"));
        player.add(new Toggle("Custom crosshair", () -> WingConfig.xhOn, v -> WingConfig.xhOn = v));
        player.add(new Choice("Crosshair style", () -> List.of(CrosshairHud.STYLES), () -> WingConfig.xhStyle,
                i -> WingConfig.xhStyle = i));
        player.add(new Choice("Crosshair color", () -> List.of(VisualFx.COLORS), () -> WingConfig.xhColor,
                i -> WingConfig.xhColor = i));
        player.add(new Slider("Crosshair size", 1f, 12f, 1f, () -> WingConfig.xhSize,
                v -> WingConfig.xhSize = Math.round(v), v -> Math.round(v) + " px"));
        player.add(new Slider("Crosshair gap", 0f, 8f, 1f, () -> WingConfig.xhGap,
                v -> WingConfig.xhGap = Math.round(v), v -> Math.round(v) + " px"));
        player.add(new Slider("Crosshair thickness", 1f, 4f, 1f, () -> WingConfig.xhThick,
                v -> WingConfig.xhThick = Math.round(v), v -> Math.round(v) + " px"));
        player.add(new Toggle("Crosshair outline", () -> WingConfig.xhOutline, v -> WingConfig.xhOutline = v));
        player.add(new Note("Replaces the vanilla crosshair in first person, including its attack-cooldown bar."));
        pages.put(Page.PLAYER, player);

        List<Row> world = new ArrayList<>();
        world.add(new Header("Weather"));
        world.add(new Toggle("Hide rain and snow", () -> WingConfig.hideWeather, v -> WingConfig.hideWeather = v));
        world.add(new Header("Time"));
        world.add(new Choice("Time of day", () -> List.of(WorldFx.TIMES), () -> WingConfig.timeMode,
                i -> WingConfig.timeMode = i));
        world.add(new Note("Only changes what you see. The server keeps its own weather and time."));
        world.add(new Note("Set time back to Normal and the server's next time update puts the real time back."));
        pages.put(Page.WORLD, world);

        List<Row> wings = new ArrayList<>();
        wings.add(new Header("Wings"));
        wings.add(new Note("Wings only show while you wear an elytra."));
        wings.add(new Toggle("Wings out", () -> WingConfig.wingsActive,
                v -> TempestWingsClient.setWings(MinecraftClient.getInstance(), v)));
        wings.add(new Action("Reveal", "Play reveal", () -> {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (!WingConfig.wingsActive) {
                TempestWingsClient.setWings(mc, true);
            } else if (mc.player != null) {
                WingAnimator.INSTANCE.trigger(mc.player.getId());
            }
        }));
        wings.add(new Slider("Wing size", WingConfig.MIN_SCALE, WingConfig.MAX_SCALE, 0.05f,
                () -> WingConfig.scale, v -> WingConfig.scale = v, WingsScreen::times));
        wings.add(new Slider("Flap speed", WingConfig.MIN_FLAP, WingConfig.MAX_FLAP, 0.05f,
                () -> WingConfig.flapSpeed, v -> WingConfig.flapSpeed = v, WingsScreen::times));
        wings.add(new Header("Style"));
        for (int i = 0; i < WingStyle.values().length; i += 3) {
            wings.add(new StyleRow(i));
        }
        pages.put(Page.WINGS, wings);

        List<Row> fx = new ArrayList<>();
        fx.add(new Header("Glow and particles"));
        fx.add(new Slider("Glow", 0f, 1f, 0.05f, () -> WingConfig.glow, v -> WingConfig.glow = v, WingsScreen::pct));
        fx.add(new Toggle("Particles", () -> WingConfig.particles, v -> WingConfig.particles = v));
        fx.add(new Toggle("Rune circle", () -> WingConfig.ring, v -> WingConfig.ring = v));
        fx.add(new Toggle("Second wing pair", () -> WingConfig.secondPair, v -> WingConfig.secondPair = v));
        fx.add(new Toggle("Sounds", () -> WingConfig.sounds, v -> WingConfig.sounds = v));
        fx.add(new Header("Behaviour"));
        fx.add(new Toggle("Reveal animation", () -> WingConfig.reveal, v -> WingConfig.reveal = v));
        fx.add(new Toggle("Takeoff when gliding", () -> WingConfig.autoTakeoff, v -> WingConfig.autoTakeoff = v));
        fx.add(new Toggle("Preview while menu is open", () -> WingConfig.previewInMenu, v -> WingConfig.previewInMenu = v));
        fx.add(new Toggle("Wings feature enabled", () -> WingConfig.enabled, v -> WingConfig.enabled = v));
        pages.put(Page.EFFECTS, fx);

        List<Row> vis = new ArrayList<>();
        vis.add(new Header("Motion blur"));
        vis.add(new Toggle("Motion blur", () -> WingConfig.motionBlur, v -> WingConfig.motionBlur = v));
        vis.add(new Slider("Blur strength", 0f, 1f, 0.05f, () -> WingConfig.blurStrength,
                v -> WingConfig.blurStrength = v, WingsScreen::pct));
        vis.add(new Header("Fire"));
        vis.add(new Slider("Fire lowered", 0f, 16f, 1f, () -> WingConfig.fireLowerPx,
                v -> WingConfig.fireLowerPx = Math.round(v), v -> Math.round(v) + " px"));
        vis.add(new Slider("Fire size", 40f, 100f, 5f, () -> WingConfig.fireSizePct,
                v -> WingConfig.fireSizePct = Math.round(v), v -> Math.round(v) + "%"));
        vis.add(new Header("Held items (first person)"));
        vis.add(new Slider("Shield size", 50f, 150f, 5f, () -> WingConfig.shieldPct,
                v -> WingConfig.shieldPct = Math.round(v), v -> Math.round(v) + "%"));
        vis.add(new Slider("Totem size in hand", 50f, 150f, 5f, () -> WingConfig.totemPct,
                v -> WingConfig.totemPct = Math.round(v), v -> Math.round(v) + "%"));
        vis.add(new Header("Totem pop"));
        vis.add(new Slider("Totem pop size", 30f, 150f, 5f, () -> WingConfig.totemPopPct,
                v -> WingConfig.totemPopPct = Math.round(v), v -> Math.round(v) + "%"));
        pages.put(Page.VISUALS, vis);

        List<Row> res = new ArrayList<>();
        res.add(new Header("Style Library"));
        for (TexturePacks.Category cat : TexturePacks.Category.values()) {
            List<TexturePacks.Option> opts = TexturePacks.of(cat);
            List<String> names = new ArrayList<>();
            names.add("Default");
            for (TexturePacks.Option o : opts) {
                names.add(o.name());
            }
            res.add(new Choice(cat.label, () -> names, () -> {
                TexturePacks.Option cur = TexturePacks.current(cat);
                return cur == null ? 0 : opts.indexOf(cur) + 1;
            }, i -> {
                TexturePacks.select(cat, i <= 0 ? null : opts.get(i - 1));
                packsDirty = true;
            }));
        }
        res.add(new Action("Apply", "Apply and reload", () -> {
            packsDirty = false;
            TexturePacks.apply();
        }));
        res.add(new Note("Changes also apply when you close the menu. The packs are listed in Options > Resource Packs too."));
        pages.put(Page.RESOURCES, res);

        List<Row> keys = new ArrayList<>();
        keys.add(new Header("Keys"));
        String[] labels = {"Summon / dismiss wings", "Open menu (+1: quick panel)", "Open menu (second key)", "Next wing style", "Replay reveal",
                "Wing takeoff animation", "Camera: orbit", "Camera: cinematic sequence", "Camera: low angle", "Zoom"};
        List<KeyBinding> kb = TempestWingsClient.keys();
        for (int i = 0; i < kb.size() && i < labels.length; i++) {
            keys.add(new Bind(labels[i], kb.get(i)));
        }
        keys.add(new Action("Defaults", "Reset keys", () -> {
            for (KeyBinding k : TempestWingsClient.keys()) {
                k.setBoundKey(k.getDefaultKey());
            }
            saveKeys();
        }));
        keys.add(new Note("Click a key, then press the new key or mouse button. Esc cancels, Delete unbinds, right-click resets."));
        pages.put(Page.KEYBINDS, keys);

        List<Row> ui = new ArrayList<>();
        ui.add(new Header("Colors"));
        ui.add(new Choice("Theme", () -> List.of(THEME_NAMES), () -> WingConfig.theme, i -> WingConfig.theme = i));
        ui.add(new Choice("Accent color", () -> List.of(ACCENT_NAMES), () -> WingConfig.accent, i -> WingConfig.accent = i));
        ui.add(new Header("Shape"));
        ui.add(new Slider("Window opacity", 0.5f, 1f, 0.01f, () -> WingConfig.guiOpacity,
                v -> WingConfig.guiOpacity = v, WingsScreen::pct));
        ui.add(new Slider("Corner radius", 2f, 12f, 1f, () -> WingConfig.guiRadius,
                v -> WingConfig.guiRadius = Math.round(v), v -> Math.round(v) + " px"));
        ui.add(new Header("Menu"));
        ui.add(new Choice("Window style", () -> List.of("Modern", "Glass", "Flat"), () -> WingConfig.winStyle,
                i -> WingConfig.winStyle = i));
        ui.add(new Choice("Menu size", () -> List.of("Compact", "Normal", "Large"), () -> WingConfig.menuSize,
                i -> WingConfig.menuSize = i));
        ui.add(new Choice("Background", () -> List.of(BG_NAMES), () -> WingConfig.bgPreset, i -> WingConfig.bgPreset = i));
        ui.add(new Slider("Background darkening", 0f, 0.8f, 0.05f, () -> WingConfig.bgDark,
                v -> WingConfig.bgDark = v, WingsScreen::pct));
        ui.add(new Header("Typography"));
        ui.add(new Toggle("Text shadow", () -> WingConfig.textShadow, v -> WingConfig.textShadow = v));
        ui.add(new Header("Profiles"));
        ui.add(new Choice("Slot", () -> List.of("Profile 1", "Profile 2", "Profile 3"), () -> slot, i -> slot = i));
        ui.add(new Action("Save", "Save to slot", () -> {
            WingConfig.saveProfile(slot);
            say("Saved profile " + (slot + 1));
        }));
        ui.add(new Action("Load", "Load from slot", () -> {
            boolean exists = WingConfig.profileExists(slot);
            WingConfig.loadProfile(slot);
            say(exists ? "Loaded profile " + (slot + 1) : "Profile " + (slot + 1) + " is empty");
        }));
        ui.add(new Header("Window"));
        ui.add(new Action("Position", "Reset position", () -> {
            WingConfig.guiX = -1;
            WingConfig.guiY = -1;
            px = -1;
        }));
        ui.add(new Action("Everything", "Reset all settings", WingConfig::reset));
        pages.put(Page.INTERFACE, ui);
    }

    private static void say(String message) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player != null) {
            mc.player.sendMessage(Text.literal(message), true);
        }
    }

    /** Which built-in camera preset is active; PRESETS.length means a hand-edited one. */
    private static int presetIndex() {
        for (int i = 0; i < CameraPath.PRESETS.length; i++) {
            if (CameraPath.PRESETS[i].equals(WingConfig.camSequence)) {
                return i;
            }
        }
        return CameraPath.PRESETS.length;
    }

    private static String worldName() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world == null) {
            return "Not in a world";
        }
        if (mc.isInSingleplayer()) {
            return "Singleplayer";
        }
        return mc.getCurrentServerEntry() != null ? mc.getCurrentServerEntry().address : "Multiplayer";
    }

    private static String onlineCount() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world == null || mc.getNetworkHandler() == null) {
            return "-";
        }
        return Integer.toString(mc.getNetworkHandler().getPlayerList().size());
    }

    private static String profileCount() {
        int n = 0;
        for (int i = 0; i < 3; i++) {
            if (WingConfig.profileExists(i)) {
                n++;
            }
        }
        return n + " of 3 slots";
    }

    private static void shot(CinematicCamera.Mode mode) {
        MinecraftClient mc = MinecraftClient.getInstance();
        mc.setScreen(null); // close the menu so the shot is visible
        CinematicCamera.toggle(mc, mode);
    }

    private void saveKeys() {
        KeyBinding.updateKeysByCode();
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.options != null) {
            mc.options.write();
        }
    }

    private int countOf(Page p) {
        int n = 0;
        for (Row r : pages.get(p)) {
            if (r.setting()) {
                n++;
            } else if (r instanceof StyleRow s) {
                n += Math.min(3, WingStyle.values().length - s.first);
            }
        }
        return n;
    }

    private List<Row> visibleRows() {
        String q = search.trim().toLowerCase(Locale.ROOT);
        if (q.isEmpty()) {
            return pages.get(page);
        }
        List<Row> out = new ArrayList<>();
        out.add(new Header("Search results"));
        for (Page p : Page.values()) {
            for (Row r : pages.get(p)) {
                if (r.setting() && r.title.toLowerCase(Locale.ROOT).contains(q)) {
                    out.add(r);
                }
            }
        }
        return out;
    }

    // ---------------------------------------------------------------- colors and shapes
    private int[] theme() {
        return THEMES[Math.max(0, Math.min(THEMES.length - 1, WingConfig.theme))];
    }

    private int accent() {
        return 0xFF000000 | ACCENTS[Math.max(0, Math.min(ACCENTS.length - 1, WingConfig.accent))];
    }

    /** Applies the opening fade to a colour. */
    private int c(int argb) {
        int a = Math.round((argb >>> 24) * anim);
        return (a << 24) | (argb & 0xFFFFFF);
    }

    private static int alpha(int rgb, float a) {
        return (Math.round(255f * a) << 24) | (rgb & 0xFFFFFF);
    }

    private void rrect(DrawContext ctx, int x, int y, int w, int h, int r, int argb) {
        int color = c(argb);
        r = Math.min(r, Math.min(w, h) / 2);
        if (r <= 0) {
            ctx.fill(x, y, x + w, y + h, color);
            return;
        }
        for (int i = 0; i < r; i++) {
            double dy = r - i - 0.5;
            int inset = r - (int) Math.round(Math.sqrt(r * r - dy * dy));
            ctx.fill(x + inset, y + i, x + w - inset, y + i + 1, color);
            ctx.fill(x + inset, y + h - i - 1, x + w - inset, y + h - i, color);
        }
        ctx.fill(x, y + r, x + w, y + h - r, color);
    }

    private static int lerpColor(int a, int b, float t) {
        int r = Math.round(((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t);
        int g = Math.round(((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t);
        int bl = Math.round((a & 255) * (1 - t) + (b & 255) * t);
        return 0xFF000000 | (r << 16) | (g << 8) | bl;
    }

    /** Draws a small bitmap icon ('#' = pixel), merging horizontal runs into single fills. */
    private void icon(DrawContext ctx, String[] bits, int x, int y, int argb) {
        int color = c(argb);
        for (int row = 0; row < bits.length; row++) {
            String line = bits[row];
            int col = 0;
            while (col < line.length()) {
                if (line.charAt(col) != '#') {
                    col++;
                    continue;
                }
                int start = col;
                while (col < line.length() && line.charAt(col) == '#') {
                    col++;
                }
                ctx.fill(x + start, y + row, x + col, y + row + 1, color);
            }
        }
    }

    private void text(DrawContext ctx, String s, int x, int y, int argb) {
        int col = c(argb);
        if ((col >>> 24) < 8) {
            return; // the game draws text with a near-zero alpha as fully opaque, so skip the first fade frames
        }
        ctx.drawText(textRenderer, s, x, y, col, WingConfig.textShadow);
    }

    private void textRight(DrawContext ctx, String s, int right, int y, int argb) {
        text(ctx, s, right - textRenderer.getWidth(s), y, argb);
    }

    private void textCenter(DrawContext ctx, String s, int cx, int y, int argb) {
        text(ctx, s, cx - textRenderer.getWidth(s) / 2, y, argb);
    }

    private static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    // ---------------------------------------------------------------- layout
    private void layout() {
        int[] dim = MENU_DIMS[Math.max(0, Math.min(MENU_DIMS.length - 1, WingConfig.menuSize))];
        pw = Math.max(300, Math.min(dim[0], width - 16));
        ph = Math.max(250, Math.min(dim[1], height - 16));
        sbW = pw < 380 ? 88 : 104;
        if (px < 0 || WingConfig.guiX < 0 || draggingPanel) {
            if (!draggingPanel) {
                px = WingConfig.guiX >= 0 ? WingConfig.guiX : (width - pw) / 2;
                py = WingConfig.guiY >= 0 ? WingConfig.guiY : (height - ph) / 2;
            }
        }
        px = Math.max(0, Math.min(Math.max(0, width - pw), px));
        py = Math.max(0, Math.min(Math.max(0, height - ph), py));
        contentLeft = px + sbW + 14;
        contentWidth = pw - sbW - 26;
        contentTop = py + 52;
        contentBottom = py + ph - 10;
    }

    /** Pages before the "Client" group in the sidebar (Home .. Style Library). */
    private static final int NAV_FEATURES = 11;

    /** Row spacing in the sidebar: shrinks on short panels so all pages fit. */
    private int navStep() {
        return Math.max(13, Math.min(18, (ph - 86) / Page.values().length));
    }

    private int navH() {
        return navStep() - 1;
    }

    private int navY(Page p) {
        int step = navStep();
        int y1 = py + 48;
        int o = p.ordinal();
        if (o < NAV_FEATURES) {
            return y1 + 12 + o * step;
        }
        int y2 = y1 + 12 + NAV_FEATURES * step + 6;
        return y2 + 12 + (o - NAV_FEATURES) * step;
    }

    private int searchX() {
        return px + pw - 30 - 116;
    }

    private List<Placed> place(List<Row> rows) {
        List<Placed> out = new ArrayList<>();
        int y = contentTop - Math.round(scroll);
        for (Row r : rows) {
            int h = r.height();
            out.add(new Placed(r, contentLeft, y, contentWidth, h));
            y += h + gap(r);
        }
        return out;
    }

    private static int gap(Row r) {
        return r instanceof Header || r instanceof Note ? 2 : r instanceof Info ? 3 : 6;
    }

    private int contentHeight(List<Row> rows) {
        int h = 0;
        for (Row r : rows) {
            h += r.height() + gap(r);
        }
        return h;
    }

    private float maxScroll(List<Row> rows) {
        return Math.max(0f, contentHeight(rows) - (contentBottom - contentTop));
    }

    private static int[] sliderTrack(Placed p) {
        int tw = Math.max(60, Math.min(130, p.w() / 2 - 36));
        return new int[]{p.x() + p.w() - 14 - tw, tw};
    }

    private static int pillWidth(Placed p) {
        return Math.max(76, Math.min(124, p.w() / 2 - 10));
    }

    // ---------------------------------------------------------------- render
    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float deltaTicks) {
        float t = Math.min(1f, (System.currentTimeMillis() - openedAt) / 220f);
        anim = 1f - (1f - t) * (1f - t) * (1f - t);
        layout();
        int[] th = theme();
        int acc = accent();
        int style = WingConfig.winStyle;
        int rad = style == 2 ? 2 : WingConfig.guiRadius;
        int slide = Math.round((1f - anim) * 12f);
        int oy = py + slide;
        int savedPy = py;
        py = oy;
        layoutOffsets();

        drawBackground(ctx);
        // soft shadow (Flat has none)
        for (int i = style == 2 ? 0 : 5; i >= 1; i--) {
            rrect(ctx, px - i, py - i + 3, pw + 2 * i, ph + 2 * i, rad + i, 0x0C000000);
        }
        // panel with a hairline border (Glass is see-through, Flat has no border)
        float opacity = style == 1 ? Math.min(WingConfig.guiOpacity, 0.7f) : WingConfig.guiOpacity;
        int panelA = Math.round(255f * opacity);
        if (style != 2) {
            rrect(ctx, px - 1, py - 1, pw + 2, ph + 2, rad + 1, style == 1 ? 0x44FFFFFF : 0x22FFFFFF);
        }
        rrect(ctx, px, py, pw, ph, rad, (panelA << 24) | (th[0] & 0xFFFFFF));
        for (int i = 0; style == 0 && i < 30; i++) {
            float f = 1f - i / 30f;
            ctx.fill(px + rad, py + 1 + i, px + pw - rad, py + 2 + i, c(alpha(acc, 0.12f * f * f)));
        }
        rrect(ctx, px + 6, py + 6, sbW, ph - 12, Math.max(2, rad - 2), (panelA << 24) | (th[1] & 0xFFFFFF));

        drawSidebar(ctx, mouseX, mouseY, th, acc);
        drawHeader(ctx, mouseX, mouseY, th, acc);

        // content (clipped, scrollable)
        List<Row> rows = visibleRows();
        scroll = Math.max(0f, Math.min(maxScroll(rows), scroll));
        List<Placed> placed = place(rows);
        hint = null;
        ctx.enableScissor(contentLeft - 2, contentTop - 2, contentLeft + contentWidth + 2, contentBottom);
        for (Placed p : placed) {
            if (p.y() + p.h() < contentTop - 2 || p.y() > contentBottom) {
                continue;
            }
            drawRow(ctx, p, mouseX, mouseY, th, acc);
        }
        ctx.disableScissor();
        if (hint != null) {
            rrect(ctx, contentLeft, contentBottom - 14, contentWidth, 14, 4, 0xFF0B0B0F);
            text(ctx, hint, contentLeft + 6, contentBottom - 11, th[5]);
        }

        float max = maxScroll(rows);
        if (max > 0f) {
            int trackH = contentBottom - contentTop;
            int barH = Math.max(18, Math.round(trackH * trackH / (trackH + max)));
            int barY = contentTop + Math.round((trackH - barH) * (scroll / max));
            rrect(ctx, px + pw - 9, barY, 3, barH, 1, alpha(0xFFFFFF, 0.25f));
        }
        py = savedPy;
    }

    // ---------------------------------------------------------------- backgrounds
    private void grad(DrawContext ctx, int x1, int y1, int x2, int y2, int top, int bottom) {
        ctx.fillGradient(x1, y1, x2, y2, c(top), c(bottom));
    }

    /** Full-screen procedural backdrop behind the panel; Game keeps the world visible. */
    private void drawBackground(DrawContext ctx) {
        float t = (System.currentTimeMillis() - openedAt) / 1000f;
        switch (WingConfig.bgPreset) {
            case 1 -> {
                grad(ctx, 0, 0, width, height * 55 / 100, 0xFF241A4D, 0xFFD6527A);
                grad(ctx, 0, height * 55 / 100, width, height, 0xFFD6527A, 0xFFFFA14D);
                int r = Math.max(24, height / 9);
                rrect(ctx, width / 2 - r, height * 72 / 100 - r, 2 * r, 2 * r, r, 0xFFFFD98A);
                grad(ctx, 0, height * 78 / 100, width, height, 0xFF2A1840, 0xFF0F0818);
            }
            case 2 -> {
                grad(ctx, 0, 0, width, height, 0xFF04061A, 0xFF1A2B5C);
                stars(ctx, t, 110);
                rrect(ctx, width * 80 / 100 - 6, height * 14 / 100 - 6, 38, 38, 19, alpha(0xAFC4FF, 0.15f));
                rrect(ctx, width * 80 / 100, height * 14 / 100, 26, 26, 13, 0xFFE9EEFF);
            }
            case 3 -> {
                grad(ctx, 0, 0, width, height, 0xFF030912, 0xFF0A1A2A);
                int[] cols = {0x3DDC97, 0x8B7CFF, 0x5CC8FF};
                int half = height / 8;
                for (int b = 0; b < cols.length; b++) {
                    for (int x = 0; x < width; x += 6) {
                        float mid = height * (0.30f + 0.09f * b)
                                + (float) Math.sin(x * 0.011 + t * 0.45 + b * 2.1) * height * 0.07f
                                + (float) Math.sin(x * 0.027 - t * 0.3 + b) * height * 0.025f;
                        int m = Math.round(mid);
                        grad(ctx, x, m - half, x + 6, m, alpha(cols[b], 0f), alpha(cols[b], 0.40f));
                        grad(ctx, x, m, x + 6, m + half / 2, alpha(cols[b], 0.40f), alpha(cols[b], 0f));
                    }
                }
            }
            case 4 -> {
                grad(ctx, 0, 0, width, height, 0xFF05020F, 0xFF140A30);
                blob(ctx, (int) (width * 0.28f + Math.sin(t * 0.15) * 20), height * 35 / 100, height / 3, 0x7B3FE4, 0.35f);
                blob(ctx, (int) (width * 0.72f + Math.cos(t * 0.12) * 24), height * 62 / 100, height * 2 / 5, 0xE0457B, 0.28f);
                blob(ctx, width / 2, (int) (height * 0.5f + Math.sin(t * 0.1) * 12), height / 4, 0x3DB8FF, 0.22f);
                stars(ctx, t, 70);
            }
            case 5 -> {
                grad(ctx, 0, 0, width, height, 0xFF2F7FD8, 0xFFBFE6FF);
                rrect(ctx, width / 8, height / 9, 44, 44, 22, 0xFFFFF4B8);
                for (int i = 0; i < 6; i++) {
                    int x = (int) ((i * width / 5f + t * (5f + i * 2.5f)) % (width + 200)) - 100;
                    int y = height * (12 + (i * 37) % 55) / 100;
                    rrect(ctx, x, y, 80, 20, 10, alpha(0xFFFFFF, 0.78f));
                    rrect(ctx, x + 14, y - 9, 44, 20, 10, alpha(0xFFFFFF, 0.78f));
                }
            }
            default -> {
                // Game: the world stays visible
            }
        }
        if (WingConfig.bgDark > 0f) {
            ctx.fill(0, 0, width, height, c(alpha(0x000000, WingConfig.bgDark)));
        }
    }

    /** Twinkling stars at fixed pseudo-random spots. */
    private void stars(DrawContext ctx, float t, int count) {
        long seed = 12345L;
        for (int i = 0; i < count; i++) {
            seed = seed * 6364136223846793005L + 1442695040888963407L;
            int x = (int) ((seed >>> 33) % Math.max(1, width));
            seed = seed * 6364136223846793005L + 1442695040888963407L;
            int y = (int) ((seed >>> 33) % Math.max(1, height));
            float a = 0.35f + 0.65f * (0.5f + 0.5f * (float) Math.sin(t * 1.4f + i));
            int size = i % 9 == 0 ? 2 : 1;
            ctx.fill(x, y, x + size, y + size, c(alpha(0xFFFFFF, a)));
        }
    }

    /** A soft round glow made of four stacked discs, drawn as horizontal strips. */
    private void blob(DrawContext ctx, int cx, int cy, int r, int rgb, float a) {
        int col = c(alpha(rgb, a / 3f));
        for (int layer = 4; layer >= 1; layer--) {
            int rr = r * layer / 4;
            for (int dy = -rr; dy < rr; dy += 4) {
                int half = (int) Math.sqrt((double) rr * rr - (double) dy * dy);
                ctx.fill(cx - half, cy + dy, cx + half, cy + dy + 4, col);
            }
        }
    }

    /** All the geometry helpers use py; during the slide-in animation py is shifted, so recompute what depends on it. */
    private void layoutOffsets() {
        contentTop = py + 52;
        contentBottom = py + ph - 10;
    }

    private void drawSidebar(DrawContext ctx, int mx, int my, int[] th, int acc) {
        int sx = px + 6;
        // wordmark
        rrect(ctx, sx + 8, py + 13, 3, 24, 1, acc);
        text(ctx, "TEMPEST", sx + 17, py + 14, th[4]);
        text(ctx, "Client", sx + 17, py + 26, acc);

        text(ctx, "Features", sx + 10, py + 48, th[5]);
        text(ctx, "Client", sx + 10, navY(Page.KEYBINDS) - 12 + 2, th[5]);
        boolean searching = !search.trim().isEmpty();
        for (Page p : Page.values()) {
            int y = navY(p);
            boolean sel = p == page && !searching;
            int nh = navH();
            boolean hover = inside(mx, my, sx + 4, y, sbW - 8, nh);
            if (sel) {
                rrect(ctx, sx + 4, y, sbW - 8, nh, 6, alpha(acc, 0.16f));
                rrect(ctx, sx + 4, y + 3, 2, nh - 6, 1, acc);
            } else if (hover) {
                rrect(ctx, sx + 4, y, sbW - 8, nh, 6, alpha(0xFFFFFF, 0.06f));
            }
            icon(ctx, p.icon(), sx + 12, y + (nh - 7) / 2, sel ? acc : th[5]);
            text(ctx, p.title, sx + 24, y + (nh - 8) / 2, sel ? th[4] : alpha(th[4], 0.78f));
            textRight(ctx, Integer.toString(countOf(p)), sx + sbW - 9, y + (nh - 8) / 2, alpha(th[5], sel ? 1f : 0.7f));
        }

        // profile card (skipped on short panels, the nav needs the room)
        if (ph < 340) {
            return;
        }
        int cy = py + ph - 12 - 32;
        rrect(ctx, sx + 4, cy, sbW - 8, 30, 8, th[2]);
        rrect(ctx, sx + 9, cy + 6, 18, 18, 9, alpha(acc, 0.85f));
        MinecraftClient mc = MinecraftClient.getInstance();
        String name = mc.player != null ? mc.player.getName().getString() : "Player";
        if (name.length() > 10) {
            name = name.substring(0, 10);
        }
        text(ctx, name, sx + 31, cy + 6, th[4]);
        text(ctx, mc.getCurrentServerEntry() == null ? "Singleplayer" : "Multiplayer", sx + 31, cy + 17, th[5]);
    }

    private void drawHeader(DrawContext ctx, int mx, int my, int[] th, int acc) {
        boolean searching = !search.trim().isEmpty();
        text(ctx, searching ? "Search" : page.title, contentLeft, py + 12, th[4]);
        text(ctx, searching ? "Matching settings from every page" : page.blurb(), contentLeft, py + 24, th[5]);
        ctx.fill(contentLeft, py + 40, contentLeft + contentWidth, py + 41, c(alpha(0xFFFFFF, 0.07f)));

        // search box
        int sx = searchX();
        rrect(ctx, sx - 1, py + 10, 118, 20, 10, searchFocused ? acc : alpha(0xFFFFFF, 0.10f));
        rrect(ctx, sx, py + 11, 116, 18, 9, th[2]);
        String shown = search.isEmpty() && !searchFocused ? "Search settings" : search + (searchFocused
                && (System.currentTimeMillis() / 500L) % 2L == 0L ? "_" : "");
        while (textRenderer.getWidth(shown) > 100 && shown.length() > 1) {
            shown = shown.substring(1);
        }
        text(ctx, shown, sx + 8, py + 16, search.isEmpty() ? th[5] : th[4]);

        // close
        boolean hoverX = inside(mx, my, px + pw - 22, py + 11, 16, 16);
        rrect(ctx, px + pw - 22, py + 11, 16, 16, 8, hoverX ? alpha(0xFF6B6B, 0.30f) : alpha(0xFFFFFF, 0.06f));
        textCenter(ctx, "x", px + pw - 14, py + 15, hoverX ? 0xFFFF8A8A : th[5]);
    }

    private void drawRow(DrawContext ctx, Placed p, int mx, int my, int[] th, int acc) {
        Row r = p.row();
        int x = p.x();
        int y = p.y();
        int w = p.w();
        int h = p.h();
        if (r instanceof Header) {
            text(ctx, r.title, x + 2, y + 5, th[5]);
            int lx = x + 2 + textRenderer.getWidth(r.title) + 8;
            ctx.fill(lx, y + 9, x + w, y + 10, c(alpha(0xFFFFFF, 0.07f)));
            return;
        }
        if (r instanceof Note) {
            text(ctx, r.title, x + 2, y + 3, th[5]);
            return;
        }
        if (r instanceof StyleRow s) {
            drawStyleRow(ctx, p, s, mx, my, th, acc);
            return;
        }
        if (r instanceof Info info) {
            rrect(ctx, x, y, w, h, 7, th[2]);
            int iy = y + (h - 8) / 2;
            text(ctx, r.title, x + 10, iy, th[5]);
            String v = info.value.get();
            int room = w - 30 - textRenderer.getWidth(r.title);
            while (textRenderer.getWidth(v) > room && v.length() > 1) {
                v = v.substring(0, v.length() - 1);
            }
            textRight(ctx, v, x + w - 10, iy, th[4]);
            return;
        }
        boolean hover = inside(mx, my, x, y, w, h) && inside(mx, my, contentLeft, contentTop, contentWidth,
                contentBottom - contentTop);
        rrect(ctx, x - 1, y - 1, w + 2, h + 2, 8, alpha(0xFFFFFF, hover ? 0.10f : 0.05f));
        rrect(ctx, x, y, w, h, 7, hover ? th[3] : th[2]);
        if (hover && r instanceof Toggle) {
            hint = Modules.about(r.title);
        }
        int ty = y + (h - 8) / 2;
        text(ctx, r.title, x + 10, ty, th[4]);

        if (r instanceof Toggle t) {
            boolean on = t.get.getAsBoolean();
            float target = on ? 1f : 0f;
            float cur = toggleAnim.getOrDefault(t, target);
            cur += (target - cur) * 0.35f;
            if (Math.abs(target - cur) < 0.01f) {
                cur = target;
            }
            toggleAnim.put(t, cur);
            int bx = x + w - 10 - 30;
            int by = y + (h - 16) / 2;
            if (on) {
                rrect(ctx, x, y + 7, 2, h - 14, 1, acc);
            }
            rrect(ctx, bx, by, 30, 16, 8, lerpColor(OFF_COLOR, acc, cur));
            int kx = bx + 2 + Math.round(16f * cur);
            rrect(ctx, kx, by + 2, 12, 12, 6, 0xFFFFFFFF);
        } else if (r instanceof Slider s) {
            int[] tr = sliderTrack(p);
            float v = s.get.get();
            float frac = (v - s.min) / (s.max - s.min);
            frac = Math.max(0f, Math.min(1f, frac));
            int ty2 = y + h / 2 - 2;
            rrect(ctx, tr[0], ty2, tr[1], 4, 2, OFF_COLOR);
            rrect(ctx, tr[0], ty2, Math.max(4, Math.round(tr[1] * frac)), 4, 2, acc);
            int kx = tr[0] + Math.round(tr[1] * frac) - 5;
            rrect(ctx, kx, y + h / 2 - 6, 11, 11, 5, acc);
            rrect(ctx, kx + 2, y + h / 2 - 4, 7, 7, 3, 0xFFFFFFFF);
            textRight(ctx, s.fmt.apply(v), tr[0] - 8, ty, dragSlider == s ? acc : th[5]);
        } else if (r instanceof Choice ch) {
            int pwid = pillWidth(p);
            int bx = x + w - 10 - pwid;
            int by = y + (h - 18) / 2;
            rrect(ctx, bx, by, pwid, 18, 9, th[0]);
            List<String> names = ch.names.get();
            int idx = Math.max(0, Math.min(names.size() - 1, ch.get.getAsInt()));
            textCenter(ctx, names.get(idx), bx + pwid / 2, by + 5, th[4]);
            text(ctx, "<", bx + 6, by + 5, acc);
            textRight(ctx, ">", bx + pwid - 6, by + 5, acc);
        } else if (r instanceof Bind b) {
            int pwid = pillWidth(p);
            int bx = x + w - 10 - pwid;
            int by = y + (h - 18) / 2;
            boolean listen = listening == b;
            rrect(ctx, bx - 1, by - 1, pwid + 2, 20, 10, listen ? acc : 0x00000000);
            rrect(ctx, bx, by, pwid, 18, 9, th[0]);
            String label = listen ? "Press a key..." : b.key.isUnbound() ? "Unbound"
                    : b.key.getBoundKeyLocalizedText().getString();
            while (textRenderer.getWidth(label) > pwid - 10 && label.length() > 2) {
                label = label.substring(0, label.length() - 1);
            }
            textCenter(ctx, label, bx + pwid / 2, by + 5, listen ? acc : th[4]);
        } else if (r instanceof Action a) {
            int pwid = Math.max(90, textRenderer.getWidth(a.label) + 24);
            int bx = x + w - 10 - pwid;
            int by = y + (h - 18) / 2;
            boolean ph2 = inside(mx, my, bx, by, pwid, 18);
            rrect(ctx, bx, by, pwid, 18, 9, ph2 ? alpha(acc, 0.9f) : alpha(acc, 0.65f));
            // dark text only on light accents: it is unreadable on crimson
            int luma = (3 * (acc >> 16 & 255) + 6 * (acc >> 8 & 255) + (acc & 255)) / 10;
            textCenter(ctx, a.label, bx + pwid / 2, by + 5, luma > 140 ? 0xFF101014 : 0xFFFFFFFF);
        }
    }

    private void drawStyleRow(DrawContext ctx, Placed p, StyleRow row, int mx, int my, int[] th, int acc) {
        WingStyle[] all = WingStyle.values();
        int gap = 6;
        int cw = (p.w() - 2 * gap) / 3;
        for (int i = 0; i < 3; i++) {
            int idx = row.first + i;
            if (idx >= all.length) {
                break;
            }
            WingStyle st = all[idx];
            int x = p.x() + i * (cw + gap);
            int y = p.y();
            boolean sel = WingConfig.style == st;
            boolean hover = inside(mx, my, x, y, cw, p.h())
                    && inside(mx, my, contentLeft, contentTop, contentWidth, contentBottom - contentTop);
            if (sel) {
                rrect(ctx, x - 1, y - 1, cw + 2, p.h() + 2, 8, acc);
            }
            rrect(ctx, x, y, cw, p.h(), 7, hover ? th[3] : th[2]);
            int iw = Math.min(cw - 10, 64);
            int ih = iw * 80 / 128;
            int ix = x + (cw - iw) / 2;
            ctx.drawTexture(RenderPipelines.GUI_TEXTURED, st.iconTexture, ix, y + 5, 0f, 0f, iw, ih, 128, 80, 128, 80,
                    c(0xFFFFFFFF));
            textCenter(ctx, st.displayName, x + cw / 2, y + p.h() - 13, sel ? acc : th[4]);
        }
    }

    // ---------------------------------------------------------------- input
    private void setSliderFromMouse(Placed p, Slider s, double mx) {
        int[] tr = sliderTrack(p);
        float frac = (float) ((mx - tr[0]) / tr[1]);
        frac = Math.max(0f, Math.min(1f, frac));
        float v = s.min + frac * (s.max - s.min);
        if (s.step > 0f) {
            v = s.min + Math.round((v - s.min) / s.step) * s.step;
        }
        v = Math.max(s.min, Math.min(s.max, v));
        s.set.accept(v);
    }

    private void bindKey(Bind b, InputUtil.Key key) {
        b.key.setBoundKey(key);
        saveKeys();
        listening = null;
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        double mx = click.x();
        double my = click.y();
        int button = click.button();
        layout();
        int savedPy = py;
        layoutOffsets();

        if (listening != null) {
            bindKey(listening, InputUtil.Type.MOUSE.createFromCode(button));
            return true;
        }
        if (!inside(mx, my, px, py, pw, ph)) {
            searchFocused = false;
            return false;
        }
        if (inside(mx, my, px + pw - 22, py + 11, 16, 16)) {
            close();
            return true;
        }
        // search box
        if (inside(mx, my, searchX(), py + 10, 118, 20)) {
            searchFocused = true;
            return true;
        }
        searchFocused = false;

        // sidebar
        for (Page p : Page.values()) {
            if (inside(mx, my, px + 10, navY(p), sbW - 8, navH())) {
                page = p;
                search = "";
                scroll = 0f;
                return true;
            }
        }

        // content
        if (inside(mx, my, contentLeft, contentTop, contentWidth, contentBottom - contentTop)) {
            for (Placed p : place(visibleRows())) {
                if (inside(mx, my, p.x(), p.y(), p.w(), p.h())) {
                    clickRow(p, mx, my, button);
                    return true;
                }
            }
            return true;
        }

        // header: start dragging the panel
        if (my < py + 34) {
            draggingPanel = true;
            dragDx = (int) mx - px;
            dragDy = (int) my - py;
        }
        py = savedPy;
        return true;
    }

    private void clickRow(Placed p, double mx, double my, int button) {
        Row r = p.row();
        if (r instanceof Toggle t) {
            t.set.accept(!t.get.getAsBoolean());
            WingConfig.save();
        } else if (r instanceof Slider s) {
            dragSlider = s;
            dragPlaced = p;
            setSliderFromMouse(p, s, mx);
        } else if (r instanceof Choice ch) {
            int n = ch.names.get().size();
            int cur = ch.get.getAsInt();
            int next = button == 1 ? (cur - 1 + n) % n : (cur + 1) % n;
            ch.set.accept(next);
            WingConfig.save();
        } else if (r instanceof Bind b) {
            if (button == 1) {
                b.key.setBoundKey(b.key.getDefaultKey());
                saveKeys();
            } else {
                listening = b;
            }
        } else if (r instanceof Action a) {
            int pwid = Math.max(90, textRenderer.getWidth(a.label) + 24);
            if (inside(mx, my, p.x() + p.w() - 10 - pwid, p.y(), pwid + 10, p.h())) {
                a.run.run();
                WingConfig.save();
            }
        } else if (r instanceof StyleRow s) {
            int gap = 6;
            int cw = (p.w() - 2 * gap) / 3;
            int i = (int) ((mx - p.x()) / (cw + gap));
            int idx = s.first + Math.max(0, Math.min(2, i));
            if (idx < WingStyle.values().length) {
                WingConfig.style = WingStyle.values()[idx];
                WingConfig.save();
            }
        }
    }

    @Override
    public boolean mouseDragged(Click click, double offsetX, double offsetY) {
        if (draggingPanel) {
            px = (int) click.x() - dragDx;
            py = (int) click.y() - dragDy;
            WingConfig.guiX = px;
            WingConfig.guiY = py;
            return true;
        }
        if (dragSlider != null && dragPlaced != null) {
            setSliderFromMouse(dragPlaced, dragSlider, click.x());
            return true;
        }
        return super.mouseDragged(click, offsetX, offsetY);
    }

    @Override
    public boolean mouseReleased(Click click) {
        boolean used = draggingPanel || dragSlider != null;
        draggingPanel = false;
        dragSlider = null;
        dragPlaced = null;
        if (used) {
            WingConfig.save();
            return true;
        }
        return super.mouseReleased(click);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (inside(mouseX, mouseY, px, py, pw, ph)) {
            scroll -= (float) verticalAmount * 24f;
            scroll = Math.max(0f, Math.min(maxScroll(visibleRows()), scroll));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        int key = input.key();
        if (listening != null) {
            if (key == GLFW.GLFW_KEY_ESCAPE) {
                listening = null;
            } else if (key == GLFW.GLFW_KEY_DELETE || key == GLFW.GLFW_KEY_BACKSPACE) {
                bindKey(listening, InputUtil.UNKNOWN_KEY);
            } else {
                bindKey(listening, InputUtil.fromKeyCode(input));
            }
            return true;
        }
        if (searchFocused) {
            if (key == GLFW.GLFW_KEY_ESCAPE) {
                if (search.isEmpty()) {
                    searchFocused = false;
                } else {
                    search = "";
                }
                return true;
            }
            if (key == GLFW.GLFW_KEY_BACKSPACE) {
                if (!search.isEmpty()) {
                    search = search.substring(0, search.length() - 1);
                    scroll = 0f;
                }
                return true;
            }
            if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
                searchFocused = false;
                return true;
            }
            return true;
        }
        if (TempestWingsClient.isMenuKey(input)) {
            close();
            return true;
        }
        return super.keyPressed(input);
    }

    @Override
    public boolean charTyped(CharInput input) {
        if (searchFocused) {
            int cp = input.codepoint();
            if (cp >= 32 && search.length() < 24) {
                search += new String(Character.toChars(cp));
                scroll = 0f;
            }
            return true;
        }
        return super.charTyped(input);
    }
}
