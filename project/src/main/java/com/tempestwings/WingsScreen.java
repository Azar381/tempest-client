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
import net.minecraft.util.Util;
import com.tempestwings.update.Engine;
import com.tempestwings.update.Release;
import com.tempestwings.update.Updater;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.StringVisitable;
import net.minecraft.text.Style;
import net.minecraft.text.Text;

/**
 * The TEMPEST CLIENT menu (F10 or Right Ctrl): a floating black and charcoal panel with one crimson accent, a rail
 * down the left, section headers and setting cards on a 4 px grid. Six pages: Home, Combat (with the practice bot),
 * Visuals (effects, wing effects, movement, world), Textures (styles, totems, Elytra texture), Player (zoom, camera,
 * HUD, recording) and Settings (keys, interface). Everything is drawn by hand with
 * {@link DrawContext#fill}, so there are no vanilla widgets and no full-screen background - the game keeps running.
 */
public class WingsScreen extends ScaledScreen {
    // ---------------------------------------------------------------- palette and metrics
    private static final String[] BG_NAMES = {"Game", "Sunset", "Starry Night", "Aurora", "Galaxy Nebula", "Blue Sky", "Custom image"};
    /** max width and height of the panel for Compact, Normal and Large */
    private static final int[][] MENU_DIMS = {{420, 290}, {520, 340}, {620, 400}};
    private static final int HEADER = 62;
    private static final int ROW = 32;
    private static final int CARD_RADIUS = 5;

    // ---------------------------------------------------------------- pages
    enum Page {
        COMBAT("Combat"), TRAINING("Training"), VISUALS("Visuals"), TEXTURES("Textures"), PLAYER("Player"),
        SETTINGS("Settings");

        final String title;

        Page(String title) {
            this.title = title;
        }

        String blurb() {
            return switch (this) {
                case COMBAT -> "Bot training, your kit and practice rounds";
                case TRAINING -> "Exercises and your statistics";
                case VISUALS -> "Hit, kill and trail effects, wing effects, light and world";
                case TEXTURES -> "Totems, style packs and the Elytra texture";
                case PLAYER -> "Zoom, crosshair, camera, HUD and recording";
                case SETTINGS -> "Keybinds, theme and profiles";
            };
        }

        String[] icon() {
            return switch (this) {
                case COMBAT -> new String[]{"#.....#", ".#...#.", "..#.#..", "...#...", "..#.#..", ".#...#.", "#.....#"};
                case TRAINING -> new String[]{"..###..", ".#...#.", "#..#..#", "#.###.#", "#..#..#", ".#...#.", "..###.."};
                case VISUALS -> new String[]{".......", "..###..", ".#...#.", "#..#..#", ".#...#.", "..###..", "......."};
                case TEXTURES -> new String[]{"###.###", "###.###", "###.###", ".......", "###.###", "###.###", "###.###"};
                case PLAYER -> new String[]{"..###..", "..###..", "...#...", ".#####.", "#.###.#", "..#.#..", ".##.##."};
                case SETTINGS -> new String[]{".......", "#.#####", ".......", "#####.#", ".......", "##.####", "......."};
            };
        }
    }

    // ---------------------------------------------------------------- rows
    interface FloatSupplier {
        float get();
    }

    abstract static class Row {
        final String title;

        Row(String title) {
            this.title = title;
        }

        int height() {
            return ROW;
        }

        /** Can be flipped or changed, so it counts as a setting. */
        boolean setting() {
            return true;
        }

        boolean searchable() {
            return setting();
        }

        boolean matches(String q) {
            return title.toLowerCase(Locale.ROOT).contains(q);
        }
    }

    /** A labelled group of settings. Sections are what gives each page its structure. */
    static final class Section extends Row {
        Section(String title) {
            super(title);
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

    static final class Note extends Row {
        List<String> lines = List.of();
        private int wrappedFor = -1;
        private int wrappedGen = -1;

        Note(String title) {
            super(title);
        }

        void wrap(net.minecraft.client.font.TextRenderer tr, int width) {
            if (width != wrappedFor || wrappedGen != Lang.gen) {
                wrappedFor = width;
                wrappedGen = Lang.gen;
                lines = tr.getTextHandler().wrapLines(Lang.tr(title), width, Style.EMPTY).stream()
                        .map(StringVisitable::getString).toList();
            }
        }

        @Override
        int height() {
            return 4 + 10 * Math.max(1, lines.size());
        }

        @Override
        boolean setting() {
            return false;
        }
    }

    /** A read-only label and value, for the Home stats. */
    static final class Info extends Row {
        final Supplier<String> value;

        Info(String title, Supplier<String> value) {
            super(title);
            this.value = value;
        }

        @Override
        int height() {
            return 24;
        }

        @Override
        boolean setting() {
            return false;
        }
    }

    /** Text that changes while the menu is open, wrapped over up to three lines. */
    static final class Live extends Row {
        final Supplier<String> value;

        Live(Supplier<String> value) {
            super("");
            this.value = value;
        }

        @Override
        int height() {
            return 34;
        }

        @Override
        boolean setting() {
            return false;
        }
    }

    /** The eight glass colour schemes as miniature panes: point at one to try it on, click to keep it. */
    static final class GlassRow extends Row {
        static final int CARD_H = 34;

        GlassRow() {
            super("Liquid Glass colours");
        }

        @Override
        int height() {
            int lines = (Ui.GLASSES.length + 3) / 4;
            return lines * CARD_H + (lines - 1) * 4;
        }
    }

    /** Pages within a page: a segmented control with a gliding indicator. */
    static final class Tabs extends Row {
        final String[] names;

        Tabs(String... names) {
            super("Tabs");
            this.names = names;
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

    /** The five complete looks as cards with a thumbnail of the menu in them. */
    static final class LookRow extends Row {
        static final int CARD_H = 52;

        LookRow() {
            super("Looks");
        }

        @Override
        int height() {
            int lines = (Looks.PRESETS.length + 2) / 3;
            return lines * CARD_H + (lines - 1) * 4;
        }
    }

    /** A colour picker: a saturation / brightness field over a hue strip. */
    static final class ColorRow extends Row {
        final IntSupplier get;
        final IntConsumer set;
        /** Hue, saturation, value; kept here so that grey does not forget which hue was chosen. */
        final float[] hsv = new float[3];
        int shown = -1;

        ColorRow(String title, IntSupplier get, IntConsumer set) {
            super(title);
            this.get = get;
            this.set = set;
        }

        @Override
        int height() {
            return 88;
        }

        float[] value() {
            int rgb = get.getAsInt();
            if (rgb != shown) {
                shown = rgb;
                UiMath.hsv(rgb, hsv);
            }
            return hsv;
        }
    }

    /** A row that paints itself: previews and the material cards. {@code press} is null for a preview. */
    static final class Canvas extends Row {
        interface Paint {
            void paint(DrawContext ctx, Placed p, int mx, int my);
        }

        interface Press {
            void press(double mx, double my, Placed p);
        }

        private final int tall;
        final Paint paint;
        final Press press;

        Canvas(String title, int tall, Paint paint, Press press) {
            super(title);
            this.tall = tall;
            this.paint = paint;
            this.press = press;
        }

        @Override
        int height() {
            return tall;
        }

        @Override
        boolean setting() {
            return press != null;
        }
    }

    /** Bars for the newest sittings, oldest on the left. */
    static final class Chart extends Row {
        Chart() {
            super("Progress chart");
        }

        @Override
        int height() {
            return 84;
        }

        @Override
        boolean setting() {
            return false;
        }
    }

    /** A few lines of figures whose number changes with the history. */
    static final class Table extends Row {
        final Supplier<List<String>> lines;

        Table(Supplier<List<String>> lines) {
            super("Breakdown");
            this.lines = lines;
        }

        @Override
        int height() {
            return 6 + 10 * Math.max(1, lines.get().size());
        }

        @Override
        boolean setting() {
            return false;
        }
    }

    static final class Toggle extends Row {
        final BooleanSupplier get;
        final Consumer<Boolean> set;

        Toggle(String title, BooleanSupplier get, Consumer<Boolean> set) {
            super(title);
            this.get = get;
            this.set = set;
        }
    }

    static final class Slider extends Row {
        final float min;
        final float max;
        final float step;
        final FloatSupplier get;
        final Consumer<Float> set;
        final java.util.function.Function<Float, String> fmt;
        private float shown;
        private String label;

        /** The value text, formatted again only when the value changes instead of every frame. */
        String label(float v) {
            if (label == null || v != shown) {
                shown = v;
                label = fmt.apply(v);
            }
            return label;
        }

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

    static final class Choice extends Row {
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

    static final class Bind extends Row {
        final KeyBinding key;

        Bind(String title, KeyBinding key) {
            super(title);
            this.key = key;
        }
    }

    static final class Action extends Row {
        final String label;
        final Runnable run;
        /** Secondary buttons are outlined instead of filled. */
        final boolean quiet;

        Action(String title, String label, Runnable run) {
            this(title, label, run, false);
        }

        Action(String title, String label, Runnable run, boolean quiet) {
            super(title);
            this.label = label;
            this.run = run;
            this.quiet = quiet;
        }
    }

    /** Two module cards side by side: name, what it does, and its switch. */
    static final class ModuleGrid extends Row {
        final List<Modules.Mod> mods;

        ModuleGrid(String title, List<Modules.Mod> mods) {
            super(title);
            this.mods = mods;
        }

        @Override
        int height() {
            return ((mods.size() + 1) / 2) * 44 + 4;
        }

        @Override
        boolean setting() {
            return false;
        }

        @Override
        boolean searchable() {
            return true;
        }

        @Override
        boolean matches(String q) {
            for (Modules.Mod m : mods) {
                if (m.name().toLowerCase(Locale.ROOT).contains(q)) {
                    return true;
                }
            }
            return false;
        }
    }

    /** Three wing-style cards side by side. */
    static final class StyleRow extends Row {
        final int first;

        StyleRow(int first) {
            super("Style");
            this.first = first;
        }

        @Override
        int height() {
            return 78;
        }

        @Override
        boolean setting() {
            return false;
        }
    }

    /** The seven custom totems and the vanilla one as cards, with a large preview of the one chosen or hovered. */
    static final class TotemGrid extends Row {
        TotemGrid() {
            super("Custom totems");
        }

        @Override
        int height() {
            return 132;
        }

        @Override
        boolean setting() {
            return false;
        }

        @Override
        boolean searchable() {
            return true;
        }

        @Override
        boolean matches(String q) {
            return "custom totems totem of undying anime".contains(q)
                    || Totems.ALL.stream().anyMatch(t -> t.name().toLowerCase(Locale.ROOT).contains(q));
        }
    }

    private static final List<net.minecraft.util.Identifier> TOTEM_ICONS = Totems.ALL.stream()
            .map(t -> net.minecraft.util.Identifier.of(TempestWingsClient.MOD_ID, t.texturePath())).toList();
    private static final net.minecraft.util.Identifier VANILLA_TOTEM =
            net.minecraft.util.Identifier.ofVanilla("textures/item/totem_of_undying.png");

    record Placed(Row row, int x, int y, int w, int h) {}

    // ---------------------------------------------------------------- state
    private final long openedAt = System.currentTimeMillis();
    final Map<Page, List<Row>> pages = new EnumMap<>(Page.class);
    private Page page = Page.COMBAT;
    private int slot;
    float anim = 0f;
    float scroll = 0f;
    float scrollTarget = 0f;
    private long lastFrame = System.currentTimeMillis();
    private boolean draggingBar;
    /** Open dropdown: its row, list box and first visible entry. */
    Choice open;
    private int[] openBox;
    private int openFirst;
    private final List<WingStyle> styles = new ArrayList<>(List.of(WingStyle.values()));
    int px;
    int py;
    int pw;
    int ph;
    int railW;
    private int[] navY = new int[Page.values().length];
    private int navStep = 24;
    private boolean draggingPanel;
    private int dragDx;
    private int dragDy;
    private Slider dragSlider;
    private Placed dragPlaced;
    private Bind listening;
    String search = "";
    boolean searchFocused;
    /** What the keyboard is writing into: a colour row, {@link #NAME}, or null. */
    Object typing;
    String typed = "";
    static final Object NAME = new Object();
    String themeName = "";
    private String armed = "";
    private long armedAt;
    private boolean packsDirty;
    private String hint;
    /** What a finger (or the held button) is doing: undecided until it moves, so a swipe never flips a setting. */
    private enum Gesture { NONE, TAP, SCROLL, SLIDE, LIST, PICK }

    /** How far the finger may wander and still count as a tap. */
    private static final int SLOP = 4;
    private Gesture gesture = Gesture.NONE;
    Placed pressed;
    private double pressX;
    private double pressY;
    private double lastY;
    private long lastDragAt;
    /** Speed the list keeps after a swipe, in pixels per millisecond. */
    float fling;
    /** Which settings tab is open, and where the indicator under the tabs is on its way to it. */
    private final Tabs tabs = new Tabs("Themes", "Appearance", "General", "Updates");
    private int settingsTab;
    private float tabPos = -1f;
    final List<List<Row>> settingsTabs = new ArrayList<>();
    /** The look worn before the last preset card, for Undo. */
    private Looks previousLook;
    /** Dragging in a colour picker: the hue strip, else the field. */
    private boolean pickingHue;
    /** A swipe leaves the pointer resting on some card; that must not preview it. */
    private boolean swiped;
    private float frameEase = 1f;
    private float navPos = -1f;
    private long listOpenedAt;
    private final Map<Object, Float> toggleAnim = new IdentityHashMap<>();
    long pageChangedAt = System.currentTimeMillis();
    int contentTop;
    int contentBottom;
    int contentLeft;
    int contentWidth;

    private static int kitFileSlot;

    public WingsScreen() {
        super(Text.literal("TEMPEST CLIENT"));
        buildRows();
        PvpBot.refreshKits();
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    /** Saves however the menu goes away (Esc, a camera shot, death screen, another screen on top). */
    @Override
    public void removed() {
        WingConfig.previewStyle = null;
        Ui.preview = -1;
        Ui.forget(); // hover states are keyed by this screen's rows
        dropDrags(); // this screen comes back after the HUD editor: nothing may still be held
        fling = 0f;
        BgImages.release();
        MaterialLayer.release();
        WingConfig.save();
    }

    /** With Liquid Glass blur switched off the world stays sharp, only dimmed. */
    @Override
    protected void backdrop(DrawContext ctx, int mouseX, int mouseY, float deltaTicks) {
        if (Ui.glass() && !WingConfig.glassBlur && client.world != null) {
            ctx.fill(0, 0, width, height, 0x66000000);
            return;
        }
        super.backdrop(ctx, mouseX, mouseY, deltaTicks);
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
    /** Which of the mod's game hooks are working, for bug reports on a new Minecraft build. */
    private static String hookReport() {
        if (MinecraftClient.getInstance().world == null) {
            return "Join a world to check the game hooks.";
        }
        String broken = MixinProof.silent(true);
        if (!broken.isEmpty()) {
            return "Not working on this game build: " + broken + ".";
        }
        String idle = MixinProof.silent(false);
        return idle.isEmpty() ? "All game hooks have run." : "Core hooks work. Not used yet: " + idle + ".";
    }

    private static String pct(float v) {
        return Math.round(v * 100f) + "%";
    }

    private static String times(float v) {
        return String.format(Locale.ROOT, "%.2fx", v);
    }

    @SafeVarargs
    private static List<Row> join(List<Row>... parts) {
        List<Row> out = new ArrayList<>();
        for (List<Row> part : parts) {
            out.addAll(part);
        }
        return out;
    }

    private void buildRows() {
        List<Row> cam = new ArrayList<>();
        cam.add(new Section("Orbit"));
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
        cam.add(new Section("Shots"));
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
        cam.add(new Action("Stop", "Stop camera", CinematicCamera::interrupt, true));
        cam.add(new Note("Keys: F6 orbit, F7 sequence, F8 low angle (rebind in Settings). Pressing again fades out."));
        cam.add(new Note("Edit the sequence keyframes in tempestclient.properties: camSequence (time,angle,distance,height;...)."));

        List<Row> hud = new ArrayList<>();
        hud.add(new Section("Boxes"));
        for (int i = 0; i < HudOverlay.NAMES.length; i++) {
            int n = i;
            hud.add(new Toggle(HudOverlay.NAMES[i], () -> WingConfig.hudOn[n], v -> WingConfig.hudOn[n] = v));
        }
        hud.add(new Section("Layout"));
        hud.add(new Slider("Box size", 50f, 200f, 10f, () -> WingConfig.hudScalePct,
                v -> WingConfig.hudScalePct = Math.round(v), v -> Math.round(v) + "%"));
        hud.add(new Action("Position", "Edit layout", () -> MinecraftClient.getInstance().setScreen(new HudEditScreen(this))));
        hud.add(new Action("Reset", "Reset positions", HudOverlay::resetPositions, true));

        List<Row> combat = new ArrayList<>();
        combat.add(new Section("Hit effect"));
        combat.add(new Toggle("Hit effect", () -> WingConfig.hitFx, v -> WingConfig.hitFx = v));
        combat.add(new Choice("Hit style", () -> List.of(VisualFx.STYLES), () -> WingConfig.hitStyle, i -> WingConfig.hitStyle = i));
        combat.add(new Choice("Hit color", () -> List.of(VisualFx.COLORS), () -> WingConfig.hitColor, i -> WingConfig.hitColor = i));
        combat.add(new Slider("Hit particles", 4f, 40f, 2f, () -> WingConfig.hitAmount,
                v -> WingConfig.hitAmount = Math.round(v), v -> Integer.toString(Math.round(v))));
        combat.add(new Section("Kill effect"));
        combat.add(new Toggle("Kill effect", () -> WingConfig.killFx, v -> WingConfig.killFx = v));
        combat.add(new Choice("Kill style", () -> List.of(VisualFx.STYLES), () -> WingConfig.killStyle, i -> WingConfig.killStyle = i));
        combat.add(new Choice("Kill color", () -> List.of(VisualFx.COLORS), () -> WingConfig.killColor, i -> WingConfig.killColor = i));
        combat.add(new Slider("Kill particles", 10f, 80f, 5f, () -> WingConfig.killAmount,
                v -> WingConfig.killAmount = Math.round(v), v -> Integer.toString(Math.round(v))));
        combat.add(new Note("Hit effect plays when you swing at a target. Kill effect plays if it dies within 2 s."));
        combat.add(new Note("Color applies to the Dust style only. Particles are drawn on your client only."));

        combat.add(new Section("Blade trail"));
        combat.add(new Toggle("Blade trail", () -> WingConfig.bladeFx, v -> WingConfig.bladeFx = v));
        combat.add(new Choice("Trail color", () -> List.of(VisualFx.COLORS), () -> WingConfig.bladeColor,
                i -> WingConfig.bladeColor = i));


        List<Row> train = new ArrayList<>();
        train.add(new Section("Bot training - session"));
        train.add(new Info("Server module", () -> PvpBot.available() ? "Ready" : "Not on this server"));
        train.add(new Info("Opponent", () -> PvpBot.status().active()
                ? BotCommand.TIERS.get(BotCommand.clamp(PvpBot.status().tier(), BotCommand.TIERS))
                        + ", round " + PvpBot.status().round()
                : "None"));
        train.add(new Info("Rounds won / lost", () -> PvpBot.status().wins() + " / " + PvpBot.status().losses()));
        train.add(new Info("All time won / lost", () -> WingConfig.trainWins + " / " + WingConfig.trainLosses));
        train.add(new Live(PvpBot::kitNotice));
        train.add(new Action("Bot", "Summon bot", () -> {
            Coach.stop(MinecraftClient.getInstance());
            PvpBot.summon(MinecraftClient.getInstance());
        }));
        train.add(new Action("Round", "Reset round", () -> PvpBot.resetRound(MinecraftClient.getInstance()), true));
        train.add(new Action("Stats", "Show stats", () -> PvpBot.stats(MinecraftClient.getInstance()), true));
        train.add(new Action("Clean up", "Remove bots", () -> {
            Coach.stop(MinecraftClient.getInstance());
            PvpBot.remove(MinecraftClient.getInstance());
        }, true));

        train.add(new Section("Opponent"));
        train.add(new Choice("Personality", () -> BotCommand.PERSONALITIES, () -> WingConfig.botPersonality,
                i -> WingConfig.botPersonality = i));
        train.add(new Choice("Tier", () -> BotCommand.TIERS, () -> WingConfig.botTier, i -> WingConfig.botTier = i));
        train.add(new Choice("Practice mode", () -> BotCommand.MODES, () -> WingConfig.botMode, i -> WingConfig.botMode = i));
        train.add(new Choice("Bot gear", () -> BotCommand.GEARS, () -> WingConfig.botGear, i -> WingConfig.botGear = i));
        train.add(new Slider("Bot health", 10f, 100f, 2f, () -> WingConfig.botHealth,
                v -> WingConfig.botHealth = Math.round(v), v -> Math.round(v) + " HP"));
        train.add(new Toggle("Bot fights back", () -> WingConfig.botMoves, v -> WingConfig.botMoves = v));
        train.add(new Note("LT5 to HT1 is our own ladder. Tier counts for Custom; Adaptive moves it after every round."));

        train.add(new Section("Bot training - techniques"));
        train.add(new Toggle("Attack", () -> WingConfig.botAttack, v -> WingConfig.botAttack = v));
        train.add(new Toggle("Shield", () -> WingConfig.botShield, v -> WingConfig.botShield = v));
        train.add(new Toggle("Strafe", () -> WingConfig.botStrafe, v -> WingConfig.botStrafe = v));
        train.add(new Toggle("Critical hits", () -> WingConfig.botCrits, v -> WingConfig.botCrits = v));
        train.add(new Toggle("W-tap knockback", () -> WingConfig.botWtap, v -> WingConfig.botWtap = v));
        train.add(new Toggle("Jump reset", () -> WingConfig.botJumpReset, v -> WingConfig.botJumpReset = v));
        train.add(new Toggle("Golden apples", () -> WingConfig.botApples, v -> WingConfig.botApples = v));

        train.add(new Section("Bot training - tuning"));
        train.add(new Slider("Reach", 2f, 6f, 0.1f, () -> WingConfig.botReachTenths() / 10f,
                v -> WingConfig.botReach = Math.round(v * 10f), v -> String.format(Locale.ROOT, "%.1f b", v)));
        train.add(new Slider("Reaction", 1f, 20f, 1f, () -> WingConfig.botReactionTicks(),
                v -> WingConfig.botReaction = Math.round(v), v -> Math.round(v) + " ticks"));
        train.add(new Slider("Speed", 70f, 130f, 5f, () -> WingConfig.botSpeedPct(),
                v -> WingConfig.botSpeed = Math.round(v), v -> Math.round(v) + "%"));
        train.add(new Action("Tier values", "Use tier values", () -> {
            WingConfig.botReach = -1;
            WingConfig.botReaction = -1;
            WingConfig.botSpeed = -1;
        }, true));

        train.add(new Section("Bot training - round"));
        train.add(new Toggle("Nobody dies", () -> WingConfig.botNobodyDies, v -> WingConfig.botNobodyDies = v));
        train.add(new Toggle("Auto reset on death", () -> WingConfig.botResetOnDeath, v -> WingConfig.botResetOnDeath = v));
        train.add(new Note("Summon again after changing tier, mode, gear or health. The bot starts after 3 seconds."));
        train.add(new Note("The bot does real damage. On a server it needs this mod installed there and operator rights."));

        train.add(new Section("Your kit"));
        train.add(new Choice("Player kit", () -> BotCommand.MY_KITS, () -> WingConfig.myKit,
                i -> WingConfig.myKit = i));
        train.add(new Action("My kit", "Give kit", () -> PvpBot.giveKit(MinecraftClient.getInstance())));
        train.add(new Note("Give kit needs cheats on and replaces your whole inventory. A crystal you hit yourself "
                + "breaks blocks."));
        train.add(new Live(PvpBot::kitNotice));
        for (int i = 0; i < BotCommand.SAVED_KITS; i++) {
            int slot = i;
            train.add(new Info("Saved kit " + (i + 1), () -> PvpBot.kitState(slot)));
            train.add(new Action("Store in kit " + (i + 1), "Save my inventory",
                    () -> PvpBot.saveKit(MinecraftClient.getInstance(), slot), true));
        }
        train.add(new Note("Saved kits live on the world's computer: every singleplayer world shares them, each server "
                + "keeps its own. Get one back under Player kit, or give it to the bot under Bot gear."));
        train.add(new Choice("Kit file", () -> List.of("Kit 1", "Kit 2", "Kit 3"), () -> kitFileSlot,
                i -> kitFileSlot = i));
        train.add(new Action("To a file", "Export", () -> PvpBot.exportKit(MinecraftClient.getInstance(), kitFileSlot),
                true));
        train.add(new Action("From a file", "Import",
                () -> PvpBot.importKit(MinecraftClient.getInstance(), kitFileSlot), true));
        train.add(new Note("Files are tempestclient/kits/kit-1.nbt to kit-3.nbt. Copy one to move a kit to another "
                + "server or computer. Import needs cheats on."));

        List<Row> rec = new ArrayList<>();
        rec.add(new Section("Recording"));
        rec.add(new Info("Format", () -> "AVI, no program needed"));
        rec.add(new Info("Status", Recorder::status));
        rec.add(new Action("Record", "Start / stop", () -> {
            Recorder.toggle(MinecraftClient.getInstance());
            if (Recorder.recording()) {
                close();
            }
        }));
        rec.add(new Choice("Frame rate", () -> List.of("20 fps", "30 fps", "60 fps"),
                () -> WingConfig.recFps >= 60 ? 2 : WingConfig.recFps >= 30 ? 1 : 0,
                i -> WingConfig.recFps = new int[] {20, 30, 60}[i]));
        rec.add(new Choice("Video size", () -> List.of("Window size", "720p", "480p"), () -> WingConfig.recHeight,
                i -> WingConfig.recHeight = i));
        rec.add(new Toggle("REC badge (shows in video)", () -> WingConfig.recBadge, v -> WingConfig.recBadge = v));
        rec.add(new Note("F9 starts and stops. Videos are saved as AVI in tempestclient/recordings in the game folder. "
                + "There is no sound. A lower frame rate or size is lighter on a phone."));
        rec.add(new Action("Last", "Play last recording", () -> Recorder.play(MinecraftClient.getInstance())));
        rec.add(new Action("Folder", "Open folder", Recorder::openFolder, true));

        List<Row> move = new ArrayList<>();
        move.add(new Section("Jump circle"));
        move.add(new Toggle("Jump circle", () -> WingConfig.jumpFx, v -> WingConfig.jumpFx = v));
        move.add(new Choice("Circle color", () -> List.of(VisualFx.COLORS), () -> WingConfig.jumpColor, i -> WingConfig.jumpColor = i));
        move.add(new Slider("Circle size", 0.5f, 3f, 0.1f, () -> WingConfig.jumpSize,
                v -> WingConfig.jumpSize = v, v -> String.format(Locale.ROOT, "%.1f b", v)));
        move.add(new Section("Drift"));
        move.add(new Toggle("Drift", () -> WingConfig.driftFx, v -> WingConfig.driftFx = v));
        move.add(new Choice("Drift color", () -> List.of(VisualFx.COLORS), () -> WingConfig.driftColor, i -> WingConfig.driftColor = i));
        move.add(new Slider("Drift density", 1f, 8f, 1f, () -> WingConfig.driftAmount,
                v -> WingConfig.driftAmount = Math.round(v), v -> Integer.toString(Math.round(v))));
        move.add(new Note("Jump circle is a ring of dust that spreads out when you jump. Drift floats dust around you."));

        List<Row> player = new ArrayList<>();
        player.add(new Section("Zoom"));
        player.add(new Toggle("Zoom", () -> WingConfig.zoomOn, v -> WingConfig.zoomOn = v));
        player.add(new Choice("Zoom mode", () -> List.of("Hold key", "Press to toggle"), () -> WingConfig.zoomMode,
                i -> WingConfig.zoomMode = i));
        player.add(new Slider("Zoom strength", 1.5f, 10f, 0.5f, () -> WingConfig.zoomFactor,
                v -> WingConfig.zoomFactor = v, WingsScreen::times));
        player.add(new Toggle("Smooth zoom", () -> WingConfig.zoomSmooth, v -> WingConfig.zoomSmooth = v));
        player.add(new Note("Default key Z, rebind it in Settings. Mouse sensitivity is not lowered while zoomed."));
        player.add(new Section("Crosshair"));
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

        List<Row> world = new ArrayList<>();
        world.add(new Section("Weather"));
        world.add(new Toggle("Hide rain and snow", () -> WingConfig.hideWeather, v -> WingConfig.hideWeather = v));
        world.add(new Toggle("Enhanced rain", () -> WingConfig.rainFx, v -> WingConfig.rainFx = v));
        world.add(new Toggle("Ground mist", () -> WingConfig.mistFx, v -> WingConfig.mistFx = v));
        world.add(new Section("Time"));
        world.add(new Choice("Time of day", () -> List.of(WorldFx.TIMES), () -> WingConfig.timeMode,
                i -> WingConfig.timeMode = i));
        world.add(new Section("Sky and clouds"));
        world.add(new Toggle("Custom sky colour", () -> WingConfig.skyOn, v -> WingConfig.skyOn = v));
        world.add(new Slider("Sky hue", 0f, 360f, 5f, () -> WingConfig.skyHue, v -> WingConfig.skyHue = Math.round(v),
                v -> Math.round(v) + "\u00b0"));
        world.add(new Slider("Sky saturation", 0f, 100f, 5f, () -> WingConfig.skySat,
                v -> WingConfig.skySat = Math.round(v), v -> Math.round(v) + "%"));
        world.add(new Slider("Sky strength", 0f, 100f, 5f, () -> WingConfig.skyStrength,
                v -> WingConfig.skyStrength = Math.round(v), v -> Math.round(v) + "%"));
        world.add(new Toggle("Custom cloud colour", () -> WingConfig.cloudOn, v -> WingConfig.cloudOn = v));
        world.add(new Slider("Cloud hue", 0f, 360f, 5f, () -> WingConfig.cloudHue,
                v -> WingConfig.cloudHue = Math.round(v), v -> Math.round(v) + "\u00b0"));
        world.add(new Slider("Cloud saturation", 0f, 100f, 5f, () -> WingConfig.cloudSat,
                v -> WingConfig.cloudSat = Math.round(v), v -> Math.round(v) + "%"));
        world.add(new Note("Overworld only. Day, sunset, night and rain keep their own brightness; the colour fades in "
                + "and out. The server keeps its own weather and time."));

        List<Row> wings = new ArrayList<>();
        wings.add(new Section("Elytra texture"));
        wings.add(new Note("Wings only show while you wear an elytra."));
        wings.add(new Toggle("Wings enabled", () -> WingConfig.enabled, v -> WingConfig.enabled = v));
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
        wings.add(new Section("Style"));
        wings.add(new Note("Hover a style to preview it on your character (F5, elytra on). Right-click to favourite."));
        sortStyles();
        for (int i = 0; i < styles.size(); i += 3) {
            wings.add(new StyleRow(i));
        }
        wings.add(new Section("Custom wings"));
        wings.add(new Choice("Wing file", CustomWings::labels, CustomWings::selectedIndex, CustomWings::select));
        wings.add(new Toggle("Favourite file", () -> CustomWings.favourite(WingConfig.customWing), v -> {
            if (!WingConfig.customWing.isEmpty() && CustomWings.favourite(WingConfig.customWing) != v) {
                CustomWings.toggleFavourite(WingConfig.customWing);
            }
        }));
        wings.add(new Info("Picture", () -> CustomWings.status.isEmpty() ? "none chosen" : CustomWings.status));
        wings.add(new Action("Folder", "Open folder", CustomWings::openFolder));
        wings.add(new Action("Files", "Rescan folder", CustomWings::rescan, true));
        wings.add(new Note("Put PNG files (32 to 2048 px a side, up to 4 MB) in the folder and press Rescan. Draw one "
                + "wing: left edge at the body, right edge the tip, top the leading edge. The other side is mirrored. "
                + "Picking a file wears it as the Custom style."));

        List<Row> fx = new ArrayList<>();
        fx.add(new Section("Wing glow and particles"));
        fx.add(new Slider("Glow", 0f, 1f, 0.05f, () -> WingConfig.glow, v -> WingConfig.glow = v, WingsScreen::pct));
        fx.add(new Toggle("Particles", () -> WingConfig.particles, v -> WingConfig.particles = v));
        fx.add(new Toggle("Rune circle", () -> WingConfig.ring, v -> WingConfig.ring = v));
        fx.add(new Toggle("Second wing pair", () -> WingConfig.secondPair, v -> WingConfig.secondPair = v));
        fx.add(new Section("Wing sounds"));
        fx.add(new Toggle("Sounds", () -> WingConfig.sounds, v -> WingConfig.sounds = v));
        fx.add(new Slider("Wing volume", 0f, 1f, 0.05f, () -> WingConfig.soundVolume, v -> WingConfig.soundVolume = v,
                WingsScreen::pct));
        fx.add(new Toggle("Charge sound", () -> WingConfig.soundCharge, v -> WingConfig.soundCharge = v));
        fx.add(new Toggle("Burst sound", () -> WingConfig.soundBurst, v -> WingConfig.soundBurst = v));
        fx.add(new Toggle("Flap sound", () -> WingConfig.soundFlap, v -> WingConfig.soundFlap = v));
        fx.add(new Note("Wing sounds play in the game's Players sound category, so the Master and Players sliders in "
                + "Options > Music & Sounds apply on top of this volume."));
        fx.add(new Section("Wing behaviour"));
        fx.add(new Toggle("Reveal animation", () -> WingConfig.reveal, v -> WingConfig.reveal = v));
        fx.add(new Toggle("Takeoff when gliding", () -> WingConfig.autoTakeoff, v -> WingConfig.autoTakeoff = v));
        fx.add(new Toggle("Preview while menu is open", () -> WingConfig.previewInMenu, v -> WingConfig.previewInMenu = v));

        List<Row> vis = new ArrayList<>();
        vis.add(new Section("Performance"));
        vis.add(new Choice("Performance profile", () -> List.of(WingConfig.PROFILES), WingConfig::profile,
                WingConfig::applyProfile));
        vis.add(new Note("A profile sets every option in this section; changing one of them shows Custom. Ultra Lite, "
                + "for phones and weak GPUs, also turns the glass blur off. Your effect settings below stay saved."));
        vis.add(new Toggle("Low-lag mode", () -> WingConfig.lowLag, v -> WingConfig.lowLag = v));
        vis.add(new Note("Turns off motion blur, bloom, sun rays, enhanced rain and ground mist."));
        vis.add(new Slider("Wing particle density", 25f, 200f, 25f, () -> (float) WingConfig.particlePct,
                v -> WingConfig.particlePct = Math.round(v), v -> Math.round(v) + "%"));
        vis.add(new Slider("Particle limit per tick", 20f, 600f, 20f, () -> (float) WingConfig.particleLimit,
                v -> WingConfig.particleLimit = Math.round(v), v -> Integer.toString(Math.round(v))));
        List<String> quality = List.of("Low", "Medium", "High");
        vis.add(new Choice("Motion blur quality", () -> quality, () -> WingConfig.blurQuality,
                i -> WingConfig.blurQuality = i));
        vis.add(new Choice("Bloom quality", () -> quality, () -> WingConfig.bloomQuality,
                i -> WingConfig.bloomQuality = i));
        vis.add(new Choice("Sun ray quality", () -> quality, () -> WingConfig.sunQuality,
                i -> WingConfig.sunQuality = i));
        vis.add(new Toggle("Reduced animation", () -> WingConfig.reducedMotion, v -> WingConfig.reducedMotion = v));
        vis.add(new Section("Motion blur"));
        vis.add(new Toggle("Motion blur", () -> WingConfig.motionBlur, v -> WingConfig.motionBlur = v));
        vis.add(new Slider("Blur strength", 0f, 1f, 0.05f, () -> WingConfig.blurStrength,
                v -> WingConfig.blurStrength = v, WingsScreen::pct));
        vis.add(new Note("Smears only while the camera turns. Your hand and the HUD stay sharp."));
        vis.add(new Section("Light"));
        vis.add(new Toggle("Bloom", () -> WingConfig.bloom, v -> WingConfig.bloom = v));
        vis.add(new Slider("Bloom strength", 0f, 1f, 0.05f, () -> WingConfig.bloomStrength,
                v -> WingConfig.bloomStrength = v, WingsScreen::pct));
        vis.add(new Toggle("Sun rays", () -> WingConfig.sunRays, v -> WingConfig.sunRays = v));
        vis.add(new Slider("Sun ray strength", 0f, 1f, 0.05f, () -> WingConfig.sunRaysStrength,
                v -> WingConfig.sunRaysStrength = v, WingsScreen::pct));
        vis.add(new Toggle("Fullbright", () -> WingConfig.fullbright, v -> WingConfig.fullbright = v));
        vis.add(new Section("Fire"));
        vis.add(new Slider("Fire lowered", 0f, 16f, 1f, () -> WingConfig.fireLowerPx,
                v -> WingConfig.fireLowerPx = Math.round(v), v -> Math.round(v) + " px"));
        vis.add(new Slider("Fire size", 40f, 100f, 5f, () -> WingConfig.fireSizePct,
                v -> WingConfig.fireSizePct = Math.round(v), v -> Math.round(v) + "%"));
        vis.add(new Section("Held items (first person)"));
        vis.add(new Slider("Shield size", 50f, 150f, 5f, () -> WingConfig.shieldPct,
                v -> WingConfig.shieldPct = Math.round(v), v -> Math.round(v) + "%"));
        vis.add(new Slider("Totem size in hand", 50f, 150f, 5f, () -> WingConfig.totemPct,
                v -> WingConfig.totemPct = Math.round(v), v -> Math.round(v) + "%"));
        vis.add(new Slider("Other item size", 50f, 150f, 5f, () -> WingConfig.heldPct,
                v -> WingConfig.heldPct = Math.round(v), v -> Math.round(v) + "%"));
        vis.add(new Slider("Item left / right", -30f, 30f, 1f, () -> (float) WingConfig.heldX,
                v -> WingConfig.heldX = Math.round(v), v -> Math.round(v) + " cm"));
        vis.add(new Slider("Item up / down", -30f, 30f, 1f, () -> (float) WingConfig.heldY,
                v -> WingConfig.heldY = Math.round(v), v -> Math.round(v) + " cm"));
        vis.add(new Slider("Item distance", -30f, 30f, 1f, () -> (float) WingConfig.heldZ,
                v -> WingConfig.heldZ = Math.round(v), v -> Math.round(v) + " cm"));
        vis.add(new Slider("Item tilt", -45f, 45f, 1f, () -> (float) WingConfig.heldTilt,
                v -> WingConfig.heldTilt = Math.round(v), v -> Math.round(v) + " deg"));
        vis.add(new Slider("Swing feel", 50f, 200f, 5f, () -> (float) WingConfig.swingPct,
                v -> WingConfig.swingPct = Math.round(v), v -> Math.round(v) + "%"));
        vis.add(new Note("Position and tilt move the item in your hand (not shield or empty hand). Swing feel above 100% "
                + "starts the swing slower and finishes it faster; the swing keeps its length and your hits are unchanged."));
        vis.add(new Section("Dropped items"));
        vis.add(new Slider("Dropped item size", 50f, 200f, 5f, () -> (float) WingConfig.groundPct,
                v -> WingConfig.groundPct = Math.round(v), v -> Math.round(v) + "%"));
        vis.add(new Slider("Dropped item height", 0f, 50f, 1f, () -> (float) WingConfig.groundLift,
                v -> WingConfig.groundLift = Math.round(v), v -> Math.round(v) + " cm"));
        vis.add(new Section("Enchantment glint"));
        vis.add(new Toggle("Enchantment glint", () -> WingConfig.glint, v -> WingConfig.glint = v));
        vis.add(new Note("Turn it off to hide the purple shine on enchanted items. Only the drawing changes. "
                + "Other glint looks come from the Textures packs."));
        vis.add(new Section("Totem pop"));
        vis.add(new Slider("Totem pop size", 30f, 150f, 5f, () -> WingConfig.totemPopPct,
                v -> WingConfig.totemPopPct = Math.round(v), v -> Math.round(v) + "%"));

        List<Row> res = new ArrayList<>();
        res.add(new Section("Custom totems"));
        res.add(new TotemGrid());
        res.add(new Note("Click a design to use it as your Totem of Undying: in your hand, in the inventory and when a "
                + "totem pops. What the totem does is unchanged. Vanilla switches it off; it wins over the Totem of "
                + "Undying style below."));
        res.add(new Section("Bundled styles"));
        for (TexturePacks.Category cat : TexturePacks.Category.values()) {
            List<TexturePacks.Option> opts = TexturePacks.of(cat);
            res.add(new Section(cat.label));
            if (opts.isEmpty()) {
                res.add(new Note("No bundled styles. Use your own pack: this category has no texture that may ship here."));
                continue;
            }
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
        res.add(new Section("Apply"));
        res.add(new Action("Apply", "Apply and reload", () -> {
            packsDirty = false;
            TexturePacks.apply();
        }));
        res.add(new Note("Changes also apply when you close the menu. The packs are in Options > Resource Packs too."));

        List<Row> keys = new ArrayList<>();
        keys.add(new Section("Keys"));
        String[] labels = {"Summon / dismiss wings", "Open menu (+1: studio menu)", "Open menu (second key)", "Next wing style", "Replay reveal",
                "Wing takeoff animation", "Camera: orbit", "Camera: cinematic sequence", "Camera: low angle", "Zoom", "Recording: start / stop"};
        List<KeyBinding> kb = TempestWingsClient.keys();
        for (int i = 0; i < kb.size() && i < labels.length; i++) {
            keys.add(new Bind(labels[i], kb.get(i)));
        }
        keys.add(new Action("Defaults", "Reset keys", () -> {
            for (KeyBinding k : TempestWingsClient.keys()) {
                k.setBoundKey(k.getDefaultKey());
            }
            saveKeys();
        }, true));
        keys.add(new Note("Tap a key, then press the new key or mouse button. Esc or a left click cancels, "
                + "Delete unbinds, the round arrow resets."));

        List<Row> themes = new ArrayList<>();
        themes.add(new Section("Looks"));
        themes.add(new LookRow());
        themes.add(new Action("Undo", "Back to your look", () -> {
            if (previousLook != null) {
                WingConfig.wear(previousLook);
                previousLook = null;
            } else {
                say("Nothing to undo yet");
            }
        }, true));
        themes.add(new Section("Theme"));
        themes.add(new Choice("Theme", () -> List.of(Ui.THEME_NAMES), () -> WingConfig.theme, i -> WingConfig.theme = i));
        themes.add(new Choice("Accent color", () -> List.of(Ui.ACCENT_NAMES), () -> WingConfig.accent, i -> WingConfig.accent = i));
        themes.add(new ColorRow("Custom accent", () -> WingConfig.accentRgb, v -> {
            WingConfig.accentRgb = v;
            WingConfig.accent = Ui.ACCENTS.length;
        }));
        themes.add(new ColorRow("Background colour", () -> WingConfig.bgRgb, v -> {
            WingConfig.bgRgb = UiMath.darkEnough(v);
            WingConfig.tintOn = true;
        }));
        themes.add(new ColorRow("Panel colour", () -> WingConfig.panelRgb, v -> {
            WingConfig.panelRgb = UiMath.darkEnough(v);
            WingConfig.tintOn = true;
        }));
        themes.add(new Toggle("Use my colours", () -> WingConfig.tintOn, v -> WingConfig.tintOn = v));
        themes.add(new Section("Liquid Glass"));
        themes.add(new GlassRow());
        themes.add(new Choice("Glass finish", () -> List.of(Ui.FINISHES), () -> WingConfig.glassFinish,
                i -> WingConfig.glassFinish = i));
        themes.add(new Toggle("Glass background blur", () -> WingConfig.glassBlur, v -> WingConfig.glassBlur = v));
        themes.add(new Note("Tap a colour to wear it; a mouse resting on one tries it on. Every colour works with every "
                + "finish. Obsidian, Graphite and Ash are the solid themes, and Accent color applies to them. "
                + "Blur amount, animation and size are under Appearance."));
        List<Row> look = new ArrayList<>();
        look.add(new Section("Motion and size"));
        List<String> sizes = List.of("75%", "90%", "100%", "110%", "125%", "150%");
        int[] percents = {75, 90, 100, 110, 125, 150};
        look.add(new Choice("Menu scale", () -> sizes, () -> {
            for (int i = 0; i < percents.length; i++) {
                if (WingConfig.uiScalePct <= percents[i]) {
                    return i;
                }
            }
            return percents.length - 1;
        }, i -> WingConfig.uiScalePct = percents[i]));
        look.add(new Slider("Animation strength", 0f, 150f, 25f, () -> (float) WingConfig.motionPct,
                v -> WingConfig.motionPct = Math.round(v), v -> v == 0f ? "Off" : Math.round(v) + "%"));
        look.add(new Section("Backdrop"));
        look.add(new Slider("Menu blur amount", -1f, 10f, 1f, () -> (float) WingConfig.blurAmount,
                v -> WingConfig.blurAmount = Math.round(v), v -> v < 0f ? "Game setting" : Integer.toString(Math.round(v))));
        look.add(new Choice("Moving backdrop", () -> List.of(Looks.AMBIENTS), () -> WingConfig.ambient,
                i -> WingConfig.ambient = i));
        look.add(new Note("Low-lag mode (Visuals, Performance) switches the moving backdrop off."));
        look.add(new Section("Shape"));
        look.add(new Slider("Window opacity", 0.5f, 1f, 0.01f, () -> WingConfig.guiOpacity,
                v -> WingConfig.guiOpacity = v, WingsScreen::pct));
        look.add(new Slider("Corner radius", 2f, 12f, 1f, () -> WingConfig.guiRadius,
                v -> WingConfig.guiRadius = Math.round(v), v -> Math.round(v) + " px"));
        look.add(new Section("Menu"));
        look.add(new Choice("Window style", () -> List.of("Modern", "Glass", "Flat", "Sheen", "Neon", "Material"), () -> WingConfig.winStyle,
                i -> WingConfig.winStyle = i));
        look.add(new Choice("Menu size", () -> List.of("Compact", "Normal", "Large"), () -> WingConfig.menuSize,
                i -> WingConfig.menuSize = i));
        look.add(new Choice("Background", () -> List.of(BG_NAMES), () -> WingConfig.bgPreset, i -> WingConfig.bgPreset = i));
        look.add(new Choice("Picture", () -> {
            List<String> names = new ArrayList<>();
            names.add("None");
            names.addAll(BgImages.files());
            return names;
        }, () -> BgImages.files().indexOf(WingConfig.bgImage) + 1, i -> {
            WingConfig.bgImage = i <= 0 ? "" : BgImages.files().get(i - 1);
            if (i > 0) {
                WingConfig.bgPreset = 6;
            }
        }));
        look.add(new Choice("Picture fit", () -> List.of(BgImages.FITS), () -> WingConfig.bgFit, i -> WingConfig.bgFit = i));
        look.add(new Info("Picture status", () -> BgImages.status.isEmpty() ? "-" : BgImages.status));
        look.add(new Action("Folder", "Open folder", BgImages::openFolder));
        look.add(new Action("Rescan", "Rescan folder", BgImages::rescan, true));
        look.add(new Note("Put png or jpg pictures (up to 4096 px, 24 MB) in the folder, rescan, then pick one. "
                + "The Background above switches to Custom image by itself."));
        look.add(new Slider("Background darkening", 0f, 0.8f, 0.05f, () -> WingConfig.bgDark,
                v -> WingConfig.bgDark = v, WingsScreen::pct));
        look.add(new Section("Typography"));
        look.add(new Toggle("Text shadow", () -> WingConfig.textShadow, v -> WingConfig.textShadow = v));
        List<Row> general = new ArrayList<>(keys);
        general.add(new Section("Language"));
        general.add(new Choice("Language", () -> {
            List<String> names = new ArrayList<>();
            names.add("English");
            names.addAll(languages());
            return names;
        }, () -> languages().indexOf(WingConfig.language) + 1, i -> {
            WingConfig.language = i <= 0 ? "" : languages().get(i - 1);
            Lang.select(WingConfig.language);
        }));
        general.add(new Info("Language status", () -> Lang.status.isEmpty() ? "English" : Lang.status));
        general.add(new Action("Template", "Write template.json", () -> Lang.exportTemplate(allTexts())));
        general.add(new Action("Folder", "Open language folder", Lang::openFolder, true));
        general.add(new Action("Rescan", "Rescan languages", () -> languages = null, true));
        general.add(new Note("A language is a JSON file in the folder: {\"English text\": \"translation\"}. Write the "
                + "template, copy it to a name such as Deutsch.json, translate what you like and pick it here. "
                + "Texts you leave out stay English."));
        general.add(new Section("Profiles"));
        general.add(new Choice("Slot", () -> List.of("Profile 1", "Profile 2", "Profile 3"), () -> slot, i -> slot = i));
        general.add(new Action("Save", "Save to slot", () -> {
            WingConfig.saveProfile(slot);
            say("Saved profile " + (slot + 1));
        }));
        general.add(new Action("Load", "Load from slot", () -> {
            boolean exists = WingConfig.profileExists(slot);
            WingConfig.loadProfile(slot);
            say(exists ? "Loaded profile " + (slot + 1) : "Profile " + (slot + 1) + " is empty");
        }, true));
        general.add(new Section("Diagnostics"));
        general.add(new Live(WingsScreen::hookReport));
        general.add(new Section("Window"));
        general.add(new Action("Position", "Reset position", () -> {
            WingConfig.guiX = -1;
            WingConfig.guiY = -1;
            px = -1;
        }, true));
        general.add(new Action("Everything", "Reset all settings", WingConfig::reset, true));

        settingsTabs.add(themes);
        settingsTabs.add(look);
        settingsTabs.add(general);
        settingsTabs.add(List.of()); // Updates is rebuilt from the updater's state
        List<Row> ui = join(themes, look, general);

        // the lists above become the five pages of the rail
        pages.put(Page.COMBAT, train);
        pages.put(Page.TRAINING, trainingRows());
        pages.put(Page.VISUALS, join(vis, combat, fx, move, world, cosmeticRows()));
        pages.put(Page.TEXTURES, join(res, wings));
        pages.put(Page.PLAYER, join(player, hud, cam, rec));
        pages.put(Page.SETTINGS, ui);
    }

    // ---------------------------------------------------------------- training page
    private static final List<String> CHARTS = List.of("Hit accuracy %", "Win rate %", "Damage dealt",
            "Damage received", "Round length s", "Exercise score");
    private static final List<String> GROUPS = List.of("By mode or exercise", "By difficulty");
    private static int chartChoice;
    private static int groupChoice;
    private boolean confirmClear;

    private List<Row> trainingRows() {
        List<Row> rows = new ArrayList<>();
        rows.add(new Section("Exercises"));
        rows.add(new Choice("Exercise", () -> List.of(Drills.NAMES), () -> WingConfig.drill, i -> WingConfig.drill = i));
        rows.add(new Choice("Difficulty", () -> List.of(Drills.LEVELS), () -> WingConfig.drillLevel[WingConfig.drill],
                i -> WingConfig.drillLevel[WingConfig.drill] = i));
        rows.add(new Slider("Aim target speed", 60f, 140f, 10f, () -> (float) WingConfig.drillSpeed,
                v -> WingConfig.drillSpeed = Math.round(v), v -> Math.round(v) + "%"));
        rows.add(new Live(() -> Drills.HELP[WingConfig.drill]));
        rows.add(new Info("Running", () -> Coach.running() ? Drills.NAMES[Coach.run().drill] : "No"));
        rows.add(new Live(() -> Coach.run() == null ? "No session yet" : Coach.run().stats()));
        rows.add(new Action("Exercise", "Start", () -> {
            Coach.start(MinecraftClient.getInstance());
            close();
        }));
        rows.add(new Action("Finish", "Stop and save", () -> Coach.stop(MinecraftClient.getInstance()), true));
        rows.add(new Action("Start over", "Reset session", () -> Coach.restart(MinecraftClient.getInstance()), true));
        rows.add(new Note("A change of exercise or difficulty takes effect at the next Start. Exercises with a bot need "
                + "what the practice bot needs, and their rounds do not count as wins or losses."));

        rows.add(new Section("Statistics"));
        rows.add(new Table(() -> {
            TrainStats.Total t = Coach.stats().total(r -> true);
            return List.of("Sessions " + t.sessions() + "   time " + t.seconds() / 60 + " min",
                    "Wins " + t.wins() + "   losses " + t.losses() + "   win rate " + t.winRate() + "%",
                    "Swings " + t.swings() + "   hits " + t.hits() + "   misses " + t.misses() + "   accuracy "
                            + t.accuracy() + "%",
                    "Damage dealt " + Math.round(t.dealt()) + "   received " + Math.round(t.received()),
                    "Average round " + t.roundSeconds() + " s");
        }));
        rows.add(new Choice("Chart", () -> CHARTS, () -> chartChoice, i -> chartChoice = i));
        rows.add(new Chart());
        rows.add(new Choice("Breakdown", () -> GROUPS, () -> groupChoice, i -> groupChoice = i));
        rows.add(new Table(WingsScreen::breakdown));
        rows.add(new Action("History", "Clear statistics", () -> {
            if (confirmClear) {
                Coach.clearStats();
            }
            confirmClear = !confirmClear;
        }, true));
        rows.add(new Live(() -> confirmClear ? "Press Clear statistics again to delete the whole history"
                : "Kept: the newest " + TrainStats.KEEP + " sessions. Hits are confirmed by the server; swings are "
                        + "your attack presses."));
        return rows;
    }

    private static List<String> breakdown() {
        java.util.Map<String, java.util.function.Predicate<TrainStats.Rec>> groups = new java.util.TreeMap<>();
        for (TrainStats.Rec r : Coach.stats().records) {
            if (groupChoice == 0) {
                groups.put(r.kind(), x -> x.kind().equals(r.kind()));
            } else {
                groups.put((r.drill() ? "Exercise " : "Bot ") + r.levelName(),
                        x -> x.drill() == r.drill() && x.level() == r.level());
            }
        }
        List<String> out = new ArrayList<>();
        groups.forEach((name, which) -> {
            TrainStats.Total t = Coach.stats().total(which);
            out.add(name + ": " + t.sessions() + " sessions, " + t.wins() + "-" + t.losses() + ", accuracy "
                    + t.accuracy() + "%");
        });
        return out.isEmpty() ? List.of("Nothing recorded yet") : out;
    }

    private void drawChart(DrawContext ctx, int x, int y, int w, int h, int[] th, int acc) {
        List<TrainStats.Rec> records = Coach.stats().records;
        List<Float> values = new ArrayList<>();
        for (int i = records.size() - 1; i >= 0 && values.size() < 30; i--) {
            TrainStats.Rec r = records.get(i);
            float v = switch (chartChoice) {
                case 0 -> r.swings() == 0 ? -1 : 100f * Math.min(r.hits(), r.swings()) / r.swings();
                case 1 -> r.wins() + r.losses() == 0 ? -1 : 100f * r.wins() / (r.wins() + r.losses());
                case 2 -> r.drill() ? -1 : r.dealt();
                case 3 -> r.drill() ? -1 : r.received();
                case 4 -> r.wins() + r.losses() == 0 ? -1 : (float) r.fightSeconds() / (r.wins() + r.losses());
                // each exercise scores in its own unit, so only the chosen one is drawn
                default -> r.drill() && r.kind().equals(Drills.NAMES[WingConfig.drill]) ? r.score() : -1;
            };
            if (v >= 0) {
                values.add(0, v);
            }
        }
        rrect(ctx, x, y + 2, w, h - 6, CARD_RADIUS, c(Ui.alpha(0xFFFFFF, 0.05f)));
        if (values.isEmpty()) {
            textCenter(ctx, "No data for this chart yet", x + w / 2, y + h / 2 - 5, th[5]);
            return;
        }
        float top = chartChoice < 2 ? 100f : 1f;
        for (float v : values) {
            top = Math.max(top, v);
        }
        int plot = h - 26;
        int step = Math.max(2, (w - 12) / 30);
        for (int i = 0; i < values.size(); i++) {
            int bar = Math.max(1, Math.round(plot * values.get(i) / top));
            int bx = x + 6 + i * step;
            ctx.fill(bx, y + h - 8 - bar, bx + step - 1, y + h - 8, c(acc));
        }
        text(ctx, "max " + Math.round(top) + "   last " + Math.round(values.get(values.size() - 1)), x + 6, y + 6,
                th[5]);
    }

    private void sortStyles() {
        styles.sort(java.util.Comparator.<WingStyle, Boolean>comparing(st -> !WingConfig.isFavourite(st))
                .thenComparingInt(Enum::ordinal));
    }

    static void say(String message) {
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
            } else if (r instanceof ModuleGrid g) {
                n += g.mods.size();
            } else if (r instanceof TotemGrid) {
                n += Totems.ALL.size();
            }
        }
        return n;
    }

    List<Row> visibleRows() {
        String q = search.trim().toLowerCase(Locale.ROOT);
        if (q.isEmpty()) {
            if (page != Page.SETTINGS) {
                return pages.get(page);
            }
            List<Row> tab = new ArrayList<>();
            tab.add(tabs);
            tabs.names[3] = Updater.hasNotice() ? "Updates •" : "Updates";
            tab.addAll(settingsTab == 3 ? updateRows() : settingsTabs.get(settingsTab));
            if (settingsTab == 0) {
                tab.addAll(4, themeRows()); // under the built-in looks
            }
            return tab;
        }
        List<Row> out = new ArrayList<>();
        out.add(new Section("Search results"));
        for (Page p : Page.values()) {
            for (Row r : pages.get(p)) {
                if (r.searchable() && r.matches(q)) {
                    out.add(r);
                }
            }
        }
        return out;
    }

    // ---------------------------------------------------------------- theme maker
    private int updateKey = -1;
    private List<Row> updateCache;

    /** Rebuilt only when the updater reports a change, so hover and press states keep their rows. */
    private List<Row> updateRows() {
        int key = Updater.revision;
        if (updateCache != null && key == updateKey) {
            return updateCache;
        }
        updateKey = key;
        List<Row> out = new ArrayList<>();
        Engine.Offer offer = Updater.offer();
        out.add(new Section("Updates"));
        out.add(new Note("Installed " + Updater.installedVersion() + ". Last checked: " + Updater.lastChecked() + "."));
        out.add(new Note(Updater.status()));
        if (Updater.downloading()) {
            out.add(new Action("Download", "Cancel download", Updater::cancel, true));
        } else if (!Updater.busy()) {
            out.add(new Action("Check for updates", "Check now", Updater::check));
        }
        if (offer != null) {
            Release.Manifest m = offer.manifest();
            out.add(new Section((m.channel().equals("beta") ? "Beta " : "") + "Update " + m.version()));
            out.add(new Note("For Minecraft " + String.join(", ", m.minecraft()) + ", Fabric Loader " + m.minLoader()
                    + "+, Java " + m.minJava() + "+. " + Updater.bytes(m.size()) + "."));
            offer.notes().lines().map(String::strip).filter(l -> !l.isEmpty()).limit(12)
                    .forEach(l -> out.add(new Note(l)));
            out.add(new Action("Release notes", "Open page", () -> Util.getOperatingSystem().open(
                    java.net.URI.create(Updater.RELEASES_PAGE)), true));
            if (!m.version().equals(Updater.stagedVersion()) && !Updater.busy()) {
                out.add(new Action("Get " + m.version(), "Download", Updater::download));
                if (Updater.hasNotice()) {
                    out.add(new Action("Not now", "Remind me later", Updater::remindLater, true));
                }
            }
        }
        if (Updater.stagedVersion() != null) {
            out.add(new Section("Ready: " + Updater.stagedVersion()));
            out.add(new Note(Updater.installHint()));
            if (Updater.automaticInstall() || System.getProperty("tempest.launcher") != null) {
                out.add(new Toggle("Install when I close Minecraft", Updater::armed, Updater::setArmed));
            }
            out.add(new Action("Downloaded file", "Copy path",
                    () -> MinecraftClient.getInstance().keyboard.setClipboard(Updater.stagedPath()), true));
            out.add(new Action("Update folder", "Open", () -> Util.getOperatingSystem().open(
                    Updater.folder().toFile()), true));
        }
        out.add(new Section("Update preferences"));
        out.add(new Toggle("Check automatically", Updater::auto, Updater::setAuto));
        out.add(new Choice("Channel", () -> List.of("Stable", "Beta"), () -> Updater.beta() ? 1 : 0,
                i -> Updater.setBeta(i == 1)));
        out.add(new Choice("Check every", () -> List.of("Day", "3 days", "Week"), Updater::frequency,
                Updater::setFrequency));
        out.add(new Toggle("Download automatically", Updater::autoDownload, Updater::setAutoDownload));
        out.add(new Toggle("Notify me", Updater::notifications, Updater::setNotifications));
        out.add(new Action("Update cache", "Clear", Updater::clearCache, true));
        if (Updater.hasBackup()) {
            out.add(new Action("Previous version", "Roll back", Updater::rollback, true));
        }
        updateCache = out;
        return out;
    }

    private String themeKey;
    private List<Row> themeCache;

    /** Rebuilt only when the saved themes change, so hover and press states keep their rows. */
    private List<Row> themeRows() {
        StringBuilder key = new StringBuilder(armedFor());
        for (Looks t : WingConfig.userThemes) {
            key.append('\n').append(t.name());
        }
        if (themeCache != null && key.toString().equals(themeKey)) {
            return themeCache;
        }
        themeKey = key.toString();
        List<Row> out = new ArrayList<>();
        out.add(new Section("Theme maker"));
        out.add(new Canvas("Theme name", 24, (ctx, p, mx, my) -> {
            Ui.card(ctx, p.x() + 8, p.y() + 3, p.w() - 16, 18, 9, typing == NAME ? 1f : 0f, anim);
            String shown = typing == NAME ? themeName + "_" : themeName.isEmpty() ? "Name for a theme" : themeName;
            text(ctx, Ui.fit(textRenderer, shown, p.w() - 30), p.x() + 15, p.y() + 8,
                    themeName.isEmpty() ? theme()[5] : theme()[4]);
        }, (mx, my, p) -> typing = NAME));
        out.add(new Action("Save current look", "Save", () -> saveTheme(themeName.trim(), WingConfig.look()), false));
        for (int i = 0; i < WingConfig.userThemes.size(); i++) {
            int n = i;
            String name = WingConfig.userThemes.get(i).name();
            out.add(new Action(name, "Apply", () -> {
                previousLook = WingConfig.look();
                WingConfig.wear(WingConfig.userThemes.get(n));
            }, true));
            out.add(buttons("Manage " + name, new String[] {"Duplicate", "Rename", armedFor().equals(name) ? "Sure?"
                    : "Delete"}, b -> manageTheme(n, b)));
        }
        themeCache = out;
        return out;
    }

    private static int themeAt(String name) {
        for (int i = 0; i < WingConfig.userThemes.size(); i++) {
            if (WingConfig.userThemes.get(i).name().equals(name)) {
                return i;
            }
        }
        return -1;
    }

    /** Saves under the typed name, replacing a theme of that name; without one, the next free "My theme N". */
    void saveTheme(String name, Looks l) {
        if (name.isEmpty()) {
            int n = 1;
            while (themeAt("My theme " + n) >= 0) {
                n++;
            }
            name = "My theme " + n;
        }
        Looks named = Looks.decode(name, l.encode());
        int at = themeAt(name);
        if (at >= 0) {
            WingConfig.userThemes.set(at, named);
        } else if (WingConfig.userThemes.size() < 12) {
            WingConfig.userThemes.add(named);
        } else {
            say("Twelve themes at most: delete one first");
            return;
        }
        themeName = "";
        WingConfig.save();
        say("Saved " + name);
    }

    void manageTheme(int n, int button) {
        Looks t = WingConfig.userThemes.get(n);
        if (button == 0) {
            saveTheme("", t);
        } else if (button == 1) {
            String to = themeName.trim();
            if (to.isEmpty() || themeAt(to) >= 0) {
                say(to.isEmpty() ? "Type the new name above first" : "That name is taken");
                return;
            }
            WingConfig.userThemes.set(n, Looks.decode(to, t.encode()));
            themeName = "";
        } else if (confirmed(t.name())) {
            WingConfig.userThemes.remove(n);
            say("Deleted " + t.name());
        }
        WingConfig.save();
    }

    /** Destructive buttons act on the second tap within three seconds. */
    boolean confirmed(String what) {
        if (armedFor().equals(what)) {
            armed = "";
            return true;
        }
        armed = what;
        armedAt = System.currentTimeMillis();
        return false;
    }

    /** What is waiting for its second tap, or "". */
    String armedFor() {
        if (!armed.isEmpty() && System.currentTimeMillis() - armedAt > 3000L) {
            armed = "";
        }
        return armed;
    }

    /** A block of equal buttons, up to three to a line. */
    Canvas buttons(String title, String[] labels, IntConsumer press) {
        int across = labels.length == 3 ? 3 : 2;
        int lines = (labels.length + across - 1) / across;
        return new Canvas(title, lines * 24, (ctx, p, mx, my) -> {
            int w = (p.w() - 4) / across - 2;
            for (int i = 0; i < labels.length; i++) {
                int x = p.x() + 2 + i % across * (w + 2);
                int y = p.y() + 2 + i / across * 24;
                Ui.button(ctx, textRenderer, labels[i], x, y, w, inside(mx, my, x, y, w, 20), true);
            }
        }, (mx, my, p) -> {
            int w = (p.w() - 4) / across - 2;
            int column = Math.min(across - 1, Math.max(0, (int) ((mx - p.x() - 2) / (w + 2))));
            int i = (int) ((my - p.y()) / 24) * across + column;
            if (i >= 0 && i < labels.length) {
                press.accept(i);
            }
        });
    }

    // ---------------------------------------------------------------- colors and shapes
    private int[] theme() {
        return Ui.theme();
    }

    private int accent() {
        return Ui.accent();
    }

    /** Applies the opening fade (and the page fade) to a colour. */
    int c(int argb) {
        float mul = anim * alphaScale;
        int a = Math.round((argb >>> 24) * mul);
        return (a << 24) | (argb & 0xFFFFFF);
    }

    private float alphaScale = 1f;

    void rrect(DrawContext ctx, int x, int y, int w, int h, int r, int argb) {
        int color = c(argb);
        if ((color >>> 24) < 6) {
            return;
        }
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

    private static List<String> languages;

    private static List<String> languages() {
        if (languages == null) {
            languages = Lang.available();
        }
        return languages;
    }

    /** Every fixed text of the menu pages, for the language template. */
    private java.util.Set<String> allTexts() {
        java.util.Set<String> out = new java.util.LinkedHashSet<>();
        for (Page pg : Page.values()) {
            out.add(pg.title);
            out.add(pg.blurb());
        }
        for (List<Row> rows : pages.values()) {
            for (Row r : rows) {
                out.add(r.title);
                if (r instanceof Action a) {
                    out.add(a.label);
                } else if (r instanceof Choice ch) {
                    out.addAll(ch.names.get());
                }
            }
        }
        out.addAll(List.of(Modules.CATEGORIES));
        for (Modules.Mod m : Modules.ALL) {
            out.add(m.name());
            out.add(m.about());
        }
        return out;
    }

    void text(DrawContext ctx, String s, int x, int y, int argb) {
        int col = c(argb);
        if ((col >>> 24) < 8) {
            return; // the game draws text with a near-zero alpha as fully opaque, so skip the first fade frames
        }
        ctx.drawText(textRenderer, Lang.tr(s), x, y, col, WingConfig.textShadow);
    }

    void textRight(DrawContext ctx, String s, int right, int y, int argb) {
        text(ctx, s, right - textRenderer.getWidth(Lang.tr(s)), y, argb);
    }

    void textCenter(DrawContext ctx, String s, int cx, int y, int argb) {
        text(ctx, s, cx - textRenderer.getWidth(Lang.tr(s)) / 2, y, argb);
    }

    static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    // ---------------------------------------------------------------- layout
    void layout() {
        int[] dim = MENU_DIMS[Math.max(0, Math.min(MENU_DIMS.length - 1, WingConfig.menuSize))];
        pw = Math.max(320, Math.min(dim[0], width - 16));
        ph = Math.min(height, Math.max(260, Math.min(dim[1], height - 16))); // 240 high is possible
        railW = pw < 400 ? 92 : 108;
        if (px < 0 || WingConfig.guiX < 0 || draggingPanel) {
            if (!draggingPanel) {
                px = WingConfig.guiX >= 0 ? WingConfig.guiX : (width - pw) / 2;
                py = WingConfig.guiY >= 0 ? WingConfig.guiY : (height - ph) / 2;
            }
        }
        px = Math.max(0, Math.min(Math.max(0, width - pw), px));
        py = Math.max(0, Math.min(Math.max(0, height - ph), py));
        contentLeft = px + railW + 16;
        contentWidth = pw - railW - 28;
        contentTop = py + headerHeight();
        contentBottom = py + ph - footerHeight();

        // rail rows: steps shrink so every page and the card below fit
        int card = ph < 360 ? 0 : 38;
        int available = ph - 44 - card;
        navStep = Math.max(10, Math.min(24, available / Page.values().length));
        int y = py + 40;
        Page[] all = Page.values();
        for (int i = 0; i < all.length; i++) {
            navY[i] = y;
            y += navStep;
        }
    }

    private int searchX() {
        return px + pw - 30 - 128;
    }

    private List<Placed> place(List<Row> rows) {
        List<Placed> out = new ArrayList<>();
        int y = contentTop - Math.round(scroll);
        boolean first = true;
        for (Row r : rows) {
            if (r instanceof Section && !first) {
                y += 8;
            }
            first = false;
            int h = r.height();
            out.add(new Placed(r, contentLeft, y, contentWidth, h));
            y += h + Ui.GAP;
        }
        return out;
    }

    private int contentHeight(List<Row> rows) {
        int h = 0;
        boolean first = true;
        for (Row r : rows) {
            if (r instanceof Section && !first) {
                h += 8;
            }
            first = false;
            h += r.height() + Ui.GAP;
        }
        return h;
    }

    private float maxScroll(List<Row> rows) {
        return Math.max(0f, contentHeight(rows) - (contentBottom - contentTop));
    }

    private static int[] sliderTrack(Placed p) {
        int tw = Math.max(64, Math.min(136, p.w() / 2 - 32));
        return new int[]{p.x() + p.w() - 12 - tw, tw};
    }

    private static int pillWidth(Placed p) {
        return Math.max(80, Math.min(126, p.w() / 2));
    }

    // ---------------------------------------------------------------- render
    @Override
    protected void draw(DrawContext ctx, int mouseX, int mouseY, float deltaTicks) {
        boolean calm = Ui.motion() == 0f;
        float t = calm ? 1f : Math.min(1f, (System.currentTimeMillis() - openedAt) / (200f * Ui.motion()));
        anim = 1f - (1f - t) * (1f - t) * (1f - t);
        long now = System.currentTimeMillis();
        float ms = Math.min(100L, now - lastFrame);
        lastFrame = now;
        frameEase = calm ? 1f : Ui.follow(ms, 55f);
        layout();
        int[] th = theme();
        int acc = accent();
        int style = WingConfig.winStyle;
        int rad = style == 2 ? 2 : WingConfig.guiRadius;
        int slide = Math.round((1f - anim) * 10f);
        int savedPy = py;
        py += slide;
        contentTop = py + headerHeight();
        contentBottom = py + ph - footerHeight();
        // the rail rows were placed for the resting position: shift them with the panel
        for (int i = 0; i < navY.length; i++) {
            navY[i] += slide;
        }

        if (backdrops()) {
            drawBackground(ctx);
            MaterialLayer.backdrop(ctx, width, height, anim);
            Ui.ambient(ctx, width, height, anim);
        }
        // the panel pops up from slightly smaller as it opens
        float pop = 0.94f + 0.06f * anim;
        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().translate(px + pw / 2f, py + ph / 2f);
        ctx.getMatrices().scale(pop, pop);
        ctx.getMatrices().translate(-(px + pw / 2f), -(py + ph / 2f));
        boolean glass = Ui.glass();
        for (int i = style == 2 && !glass ? 0 : 6; i >= 1; i--) {
            rrect(ctx, px - i, py - i + 3, pw + 2 * i, ph + 2 * i, rad + i, 0x0C000000);
        }
        boolean liquid = style == 3;
        float opacity = liquid ? Math.min(WingConfig.guiOpacity, 0.5f)
                : style == 1 ? Math.min(WingConfig.guiOpacity, 0.72f) : WingConfig.guiOpacity;
        int panelA = Math.round(255f * opacity);
        if (glass) {
            // translucent, but never so thin that text is lost over a bright sky
            float solid = Math.max(0.68f, Math.min(WingConfig.guiOpacity, 0.82f));
            rad = Math.max(rad, 10);
            Ui.pane(ctx, px, py, pw, ph, rad, solid, anim);
            if (railW > 0) {
                Ui.pane(ctx, px + 4, column()[0], railW, column()[1], rad - 2, 0.30f, anim);
            }
        } else if (style == 4) {
            // neon: the accent glows around the edge
            for (int i = 4; i >= 1; i--) {
                rrect(ctx, px - i, py - i, pw + 2 * i, ph + 2 * i, rad + i, Ui.alpha(acc, 0.07f));
            }
            rrect(ctx, px - 1, py - 1, pw + 2, ph + 2, rad + 1, Ui.alpha(acc, 0.9f));
        } else if (style == 5) {
            rrect(ctx, px, py + 6, pw, ph, rad, 0x30000000); // material: one deep shadow, no rim
        } else if (style != 2) {
            rrect(ctx, px - 1, py - 1, pw + 2, ph + 2, rad + 1, liquid ? 0x55FFFFFF : style == 1 ? 0x3AFFFFFF : 0x1EFFFFFF);
        }
        if (!glass) {
            rrect(ctx, px, py, pw, ph, rad, (panelA << 24) | (th[0] & 0xFFFFFF));
        }
        if (liquid && !glass) {
            // light from the top left: a sheen that fades over the first 40 px, and a bright edge
            for (int i = 0; i < 40; i++) {
                ctx.fill(px + rad, py + 1 + i, px + pw - rad, py + 2 + i, Ui.alpha(0xFFFFFF, 0.10f * (1f - i / 40f)));
            }
            ctx.fill(px + rad, py, px + pw - rad, py + 1, Ui.alpha(0xFFFFFF, 0.45f));
        }
        // charcoal rail, separated by a hairline
        if (!glass && railW > 0) {
            rrect(ctx, px + 4, column()[0], railW, column()[1], Math.max(2, rad - 2),
                    liquid ? Ui.alpha(0xFFFFFF, 0.06f) : (panelA << 24) | (th[1] & 0xFFFFFF));
        }
        MaterialLayer.surface(ctx, px, py, pw, ph, rad, anim);
        if (railW > 0) {
            ctx.fill(contentLeft - 9, column()[0] + 4, contentLeft - 8, column()[0] + column()[1] - 4,
                    c(Ui.alpha(0xFFFFFF, 0.05f)));
        }

        alphaScale = 1f;
        drawChrome(ctx, mouseX, mouseY, th, acc);

        List<Row> rows = visibleRows();
        for (Row r : rows) {
            if (r instanceof Note n) {
                n.wrap(textRenderer, contentWidth - 12); // heights depend on this, so before any layout
            }
        }
        float max = maxScroll(rows);
        if (fling != 0f && gesture != Gesture.SCROLL) {
            scrollTarget = scroll = Math.max(0f, Math.min(max, scroll + fling * ms));
            fling *= 1f - Ui.follow(ms, 260f);
            if (Math.abs(fling) < 0.02f || scroll <= 0f || scroll >= max) {
                fling = 0f;
            }
        }
        scrollTarget = Math.max(0f, Math.min(max, scrollTarget));
        scroll = Math.abs(scrollTarget - scroll) < 0.5f ? scrollTarget : scroll + (scrollTarget - scroll) * frameEase;
        scroll = Math.max(0f, Math.min(max, scroll));
        WingConfig.previewStyle = null;
        Ui.preview = -1; // set again by the picker while the mouse is on a colour
        List<Placed> placed = place(rows);
        hint = null;
        ctx.enableScissor(contentLeft - 5, contentTop - 2, contentLeft + contentWidth + 5, contentBottom);
        drawGroups(ctx, placed);
        int shown = 0;
        for (Placed p : placed) {
            if (p.y() + p.h() < contentTop - 2 || p.y() > contentBottom) {
                continue;
            }
            // each row slides in a moment after the one above it
            float in = Ui.entrance(pageChangedAt, shown++);
            alphaScale = in;
            ctx.getMatrices().pushMatrix();
            ctx.getMatrices().translate((1f - in) * 16f, 0f);
            drawRow(ctx, p, mouseX, mouseY, th, acc);
            ctx.getMatrices().popMatrix();
        }
        alphaScale = 1f;
        ctx.disableScissor();
        if (max > 0f) {
            int trackH = contentBottom - contentTop;
            int barH = Math.max(18, Math.round(trackH * trackH / (trackH + max)));
            int barY = contentTop + Math.round((trackH - barH) * (scroll / max));
            rrect(ctx, px + pw - 6, barY, 3, barH, 1, c(draggingBar ? acc : Ui.alpha(0xFFFFFF, 0.22f)));
        }
        if (open != null) {
            drawDropdown(ctx, mouseX, mouseY, th, acc);
        } else if (hint != null) {
            drawTooltip(ctx, mouseX, mouseY, th);
        }
        ctx.getMatrices().popMatrix();
        py = savedPy;
        for (int i = 0; i < navY.length; i++) {
            navY[i] -= slide;
        }
    }

    /** One sheet of glass behind everything under a section heading, with hairlines between the settings. */
    private void drawGroups(DrawContext ctx, List<Placed> placed) {
        for (int i = 0; i < placed.size(); i++) {
            if (!(placed.get(i).row() instanceof Section)) {
                continue;
            }
            int end = i + 1;
            while (end < placed.size() && !(placed.get(end).row() instanceof Section)) {
                end++;
            }
            if (end == i + 1) {
                continue;
            }
            Placed first = placed.get(i + 1);
            Placed last = placed.get(end - 1);
            int top = first.y() - 4;
            int bottom = last.y() + last.h() + 4;
            if (bottom < contentTop || top > contentBottom) {
                continue;
            }
            float in = Ui.entrance(pageChangedAt, 0);
            Ui.group(ctx, contentLeft - 4, top, contentWidth + 8, bottom - top, WingConfig.guiRadius + 1, anim * in);
            for (int k = i + 1; k < end - 1; k++) {
                Placed p = placed.get(k);
                if (p.row() instanceof Toggle || p.row() instanceof Slider || p.row() instanceof Choice
                        || p.row() instanceof Bind || p.row() instanceof Action) {
                    ctx.fill(p.x() + 8, p.y() + p.h() + 1, p.x() + p.w() - 8, p.y() + p.h() + 2,
                            c(Ui.alpha(0xFFFFFF, 0.07f * in)));
                }
            }
        }
    }

    private void drawTooltip(DrawContext ctx, int mx, int my, int[] th) {
        List<String> lines = textRenderer.getTextHandler().wrapLines(Lang.tr(hint), 150, Style.EMPTY).stream()
                .map(StringVisitable::getString).toList();
        int w = lines.stream().mapToInt(textRenderer::getWidth).max().orElse(0) + 10;
        int h = lines.size() * 10 + 6;
        int x = Math.min(mx + 10, width - w - 2);
        int y = my + 14 + h > height ? my - h - 4 : my + 14;
        ctx.createNewRootLayer();
        if (Ui.glass()) {
            Ui.pane(ctx, x, y, w, h, 6, 0.95f, anim);
        } else {
            rrect(ctx, x, y, w, h, 3, 0xF608080A);
        }
        for (int i = 0; i < lines.size(); i++) {
            text(ctx, lines.get(i), x + 5, y + 4 + i * 10, th[4]);
        }
    }

    private static final int OPTION_H = 14;

    void openDropdown(Choice ch, int x, int pillY, int w) {
        int n = ch.names.get().size();
        int shown = Math.min(n, 8);
        int h = shown * OPTION_H + 4;
        int y = pillY + 22 + h > height ? Math.max(0, pillY - h - 2) : pillY + 22;
        open = ch;
        listOpenedAt = System.currentTimeMillis();
        openBox = new int[] {x, y, w, h};
        openFirst = Math.max(0, Math.min(n - shown, ch.get.getAsInt() - shown / 2));
    }

    private void drawDropdown(DrawContext ctx, int mx, int my, int[] th, int acc) {
        List<String> names = open.names.get();
        int x = openBox[0];
        int y = openBox[1];
        int w = openBox[2];
        // the list can shrink while it is open (a recording deleted from the folder)
        openFirst = Math.max(0, Math.min(openFirst, names.size() - 8));
        ctx.createNewRootLayer();
        float t = Ui.motion() == 0f ? 1f : Ui.easeOut((System.currentTimeMillis() - listOpenedAt) / (160f * Ui.motion()));
        int tall = Math.max(8, Math.round(openBox[3] * t));
        if (Ui.glass()) {
            Ui.pane(ctx, x, y, w, tall, 6, 0.96f, anim);
        } else {
            rrect(ctx, x - 1, y - 1, w + 2, tall + 2, 5, Ui.alpha(acc, 0.7f));
            rrect(ctx, x, y, w, tall, 4, th[1]);
        }
        ctx.enableScissor(x, y, x + w, y + tall);
        for (int i = 0; i < Math.min(names.size(), 8); i++) {
            int n = openFirst + i;
            int iy = y + 2 + i * OPTION_H;
            if (inside(mx, my, x, iy, w, OPTION_H)) {
                ctx.fill(x + 2, iy, x + w - 2, iy + OPTION_H, c(th[3]));
            }
            text(ctx, Ui.fit(textRenderer, names.get(n), w - 12), x + 6, iy + 3,
                    n == open.get.getAsInt() ? acc : th[4]);
        }
        ctx.disableScissor();
    }

    private void drawTabs(DrawContext ctx, Placed p, Tabs t, int mx, int my, int[] th, boolean inContent) {
        int cw = p.w() / t.names.length;
        tabPos = tabPos < 0f ? settingsTab : tabPos + (settingsTab - tabPos) * frameEase;
        Ui.group(ctx, p.x(), p.y(), p.w(), p.h(), 8, anim * alphaScale);
        rrect(ctx, p.x() + 2 + Math.round(tabPos * cw), p.y() + 2, cw - 4, p.h() - 4, 6, Ui.alpha(accent(), 0.85f));
        for (int i = 0; i < t.names.length; i++) {
            boolean on = i == settingsTab;
            boolean hover = inContent && inside(mx, my, p.x() + i * cw, p.y(), cw, p.h());
            textCenter(ctx, t.names[i], p.x() + i * cw + cw / 2, p.y() + 7,
                    on ? Ui.onAccent() : hover ? th[4] : th[5]);
        }
    }

    private int[] lookCard(Placed p, int i) {
        int cw = (p.w() - 2 * 4) / 3;
        return new int[] {p.x() + (i % 3) * (cw + 4), p.y() + (i / 3) * (LookRow.CARD_H + 4), cw, LookRow.CARD_H};
    }

    /** Each card paints a little menu in the colours it would apply, so the choice is seen before it is made. */
    private void drawLooks(DrawContext ctx, Placed p, int mx, int my, boolean inContent) {
        float a = anim * alphaScale;
        for (int i = 0; i < Looks.PRESETS.length; i++) {
            Looks l = Looks.PRESETS[i];
            boolean liquid = l.theme() == Ui.LIQUID_GLASS;
            Ui.Glass g = Ui.GLASSES[l.variant()];
            int base = liquid ? g.tint() : l.bg();
            int panel = liquid ? g.depth() : l.panel();
            int mark = liquid ? g.accent() : l.accent() < Ui.ACCENTS.length ? Ui.ACCENTS[l.accent()] : l.accentRgb();
            int rim = liquid ? g.rim() : 0x5A5A68;
            int[] b = lookCard(p, i);
            boolean hover = inContent && inside(mx, my, b[0], b[1], b[2], b[3]);
            boolean kept = WingConfig.wearing(l);
            int x = b[0];
            int y = b[1];
            int w = b[2];
            rrect(ctx, x, y, w, b[3], 6, c(0xFF000000 | base));
            if (l.ambient() != 0) {
                ctx.fillGradient(x + 3, y + 1, x + w - 3, y + 22, Ui.alpha(mark, 0.35f * a), mark);
            }
            rrect(ctx, x + 6, y + 6, w / 4, 28, 3, c(0xFF000000 | panel));
            rrect(ctx, x + 10 + w / 4, y + 6, w - w / 4 - 16, 28, 3, c(0xFF000000 | panel));
            rrect(ctx, x + 14 + w / 4, y + 11, (w - w / 4) / 2, 5, 2, c(0xFF000000 | mark));
            rrect(ctx, x + 14 + w / 4, y + 22, (w - w / 4) / 3, 4, 2, c(0x80FFFFFF));
            rrect(ctx, x + w - 26, y + 21, 14, 7, 3, c(0xFF000000 | mark));
            Ui.outline(ctx, x, y, w, b[3], 6, Ui.alpha(kept ? 0xFFFFFF : rim, (kept || hover ? 1f : 0.45f) * a));
            Ui.ripple(ctx, x, y, w, b[3], 0xFFFFFF, a);
            String name = textRenderer.getWidth(l.name()) > w - 8 ? l.name().replace("Monochrome", "Mono") : l.name();
            text(ctx, Ui.fit(textRenderer, name, w - 8), x + 5, y + b[3] - 13, 0xFFF7F8FC);
        }
    }

    private static final int[] SWATCHES = {0xFFFFFF, 0x9A9AA6, 0x14141A, 0xE3263A, 0xFF8A3D, 0xFFD166, 0x3DDC97,
            0x5CC8FF, 0x8B7CFF, 0xFF6B9A};

    private static int[] swatchBox(Placed p, int i) {
        int w = (p.w() - 16) / SWATCHES.length;
        return new int[] {p.x() + 8 + i * w, p.y() + 72, w - 2, 12};
    }

    private static int[] fieldBox(Placed p) {
        return new int[] {p.x() + 8, p.y() + 16, p.w() - 16, 38};
    }

    private static int[] hueBox(Placed p) {
        return new int[] {p.x() + 8, p.y() + 59, p.w() - 16, 9};
    }

    private void drawColor(DrawContext ctx, Placed p, ColorRow r, int[] th) {
        float[] hsv = r.value();
        int rgb = r.get.getAsInt();
        text(ctx, r.title, p.x() + 8, p.y() + 4, th[4]);
        String hex = typing == r ? "#" + typed + "_" : String.format("#%06X", rgb);
        textRight(ctx, hex, p.x() + p.w() - 24, p.y() + 4, th[5]);
        rrect(ctx, p.x() + p.w() - 20, p.y() + 2, 12, 11, 3, 0xFF000000 | rgb);
        for (int i = 0; i < SWATCHES.length; i++) {
            int[] s = swatchBox(p, i);
            rrect(ctx, s[0], s[1], s[2], s[3], 3, c(0xFF000000 | SWATCHES[i]));
        }
        int[] f = fieldBox(p);
        // one gradient per 3 px column: saturation across, brightness down
        for (int dx = 0; dx < f[2]; dx += 3) {
            int top = UiMath.rgb(hsv[0], (dx + 1.5f) / f[2], 1f);
            ctx.fillGradient(f[0] + dx, f[1], f[0] + Math.min(f[2], dx + 3), f[1] + f[3], c(0xFF000000 | top),
                    c(0xFF000000));
        }
        int[] h = hueBox(p);
        for (int dx = 0; dx < h[2]; dx += 4) {
            ctx.fill(h[0] + dx, h[1], h[0] + Math.min(h[2], dx + 4), h[1] + h[3],
                    c(0xFF000000 | UiMath.rgb((dx + 2f) / h[2], 0.9f, 1f)));
        }
        int sx = f[0] + Math.round(hsv[1] * (f[2] - 1));
        int sy = f[1] + Math.round((1f - hsv[2]) * (f[3] - 1));
        Ui.outline(ctx, sx - 3, sy - 3, 7, 7, 3, c(0xFFFFFFFF));
        Ui.outline(ctx, sx - 4, sy - 4, 9, 9, 4, c(0xFF000000));
        int hx = h[0] + Math.round(hsv[0] * (h[2] - 1));
        ctx.fill(hx - 1, h[1] - 2, hx + 2, h[1] + h[3] + 2, c(0xFFFFFFFF));
    }

    /** Sets the colour from a point in the hue strip or the field; points outside are pulled to the edge. */
    private void pick(Placed p, ColorRow r, double mx, double my, boolean hue) {
        float[] hsv = r.value();
        int[] b = hue ? hueBox(p) : fieldBox(p);
        float fx = (float) Math.max(0.0, Math.min(1.0, (mx - b[0]) / (b[2] - 1)));
        float fy = (float) Math.max(0.0, Math.min(1.0, (my - b[1]) / (b[3] - 1)));
        if (hue) {
            hsv[0] = Math.min(fx, 0.999f);
        } else {
            hsv[1] = fx;
            hsv[2] = 1f - fy;
        }
        r.set.accept(UiMath.rgb(hsv[0], hsv[1], hsv[2]));
        r.shown = r.get.getAsInt(); // keep this hue even when the colour is grey or was darkened
    }

    private static boolean onPicker(Placed p, double mx, double my) {
        return my >= fieldBox(p)[1] - 2 && my < p.y() + 70 && mx >= p.x() + 4 && mx < p.x() + p.w() - 4;
    }

    private int[] glassCard(Placed p, int i) {
        int cw = (p.w() - 3 * 4) / 4;
        return new int[] {p.x() + (i % 4) * (cw + 4), p.y() + (i / 4) * (GlassRow.CARD_H + 4), cw, GlassRow.CARD_H};
    }

    private void drawGlassRow(DrawContext ctx, Placed p, int mx, int my, boolean inContent) {
        for (int i = 0; i < Ui.GLASSES.length; i++) {
            Ui.Glass g = Ui.GLASSES[i];
            int[] b = glassCard(p, i);
            boolean hover = inContent && inside(mx, my, b[0], b[1], b[2], b[3]);
            boolean kept = WingConfig.theme == Ui.LIQUID_GLASS && WingConfig.glassVariant == i;
            float a = anim * alphaScale;
            rrect(ctx, b[0], b[1], b[2], b[3], 7, c(0xFF000000 | g.tint()));
            ctx.fillGradient(b[0] + 2, b[1] + b[3] / 3, b[0] + b[2] - 2, b[1] + b[3] - 2, Ui.alpha(g.depth(), 0f),
                    Ui.alpha(g.depth(), a));
            ctx.fillGradient(b[0] + 7, b[1] + 1, b[0] + b[2] - 7, b[1] + 14, Ui.alpha(g.light(), 0.30f * a),
                    Ui.alpha(g.light(), 0f));
            Ui.outline(ctx, b[0], b[1], b[2], b[3], 7, Ui.alpha(kept ? g.light() : g.rim(), (kept || hover ? 1f : 0.5f) * a));
            Ui.ripple(ctx, b[0], b[1], b[2], b[3], g.light(), a);
            rrect(ctx, b[0] + 7, b[1] + 6, 18, 6, 3, c(0xFF000000 | g.accent()));
            if (kept) {
                Ui.disc(ctx, b[0] + b[2] - 10, b[1] + 9, 3, c(0xFF000000 | g.light()));
            }
            String name = g.name().replace(" Glass", "");
            text(ctx, Ui.fit(textRenderer, name, b[2] - 10), b[0] + 6, b[1] + b[3] - 13, 0xFFF7F8FC);
            if (hover && !swiped) {
                Ui.preview = i;
            }
        }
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
                rrect(ctx, width * 80 / 100 - 6, height * 14 / 100 - 6, 38, 38, 19, Ui.alpha(0xAFC4FF, 0.15f));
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
                        grad(ctx, x, m - half, x + 6, m, Ui.alpha(cols[b], 0f), Ui.alpha(cols[b], 0.40f));
                        grad(ctx, x, m, x + 6, m + half / 2, Ui.alpha(cols[b], 0.40f), Ui.alpha(cols[b], 0f));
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
                    rrect(ctx, x, y, 80, 20, 10, Ui.alpha(0xFFFFFF, 0.78f));
                    rrect(ctx, x + 14, y - 9, 44, 20, 10, Ui.alpha(0xFFFFFF, 0.78f));
                }
            }
            case 6 -> {
                if (BgImages.ready()) {
                    int[] r = FxMath.layout(WingConfig.bgFit, width, height, BgImages.width(), BgImages.height());
                    ctx.fill(0, 0, width, height, c(0xFF000000));
                    ctx.drawTexture(RenderPipelines.GUI_TEXTURED, BgImages.id(), r[0], r[1], (float) r[4], (float) r[5],
                            r[2], r[3], r[6], r[7], BgImages.width(), BgImages.height(), c(0xFFFFFFFF));
                } else {
                    grad(ctx, 0, 0, width, height, 0xFF0B0B0D, 0xFF1B1B21);
                }
            }
            default -> {
                // Game: the world stays visible
            }
        }
        if (WingConfig.bgDark > 0f) {
            ctx.fill(0, 0, width, height, c(Ui.alpha(0x000000, WingConfig.bgDark)));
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
            ctx.fill(x, y, x + size, y + size, c(Ui.alpha(0xFFFFFF, a)));
        }
    }

    /** A soft round glow made of four stacked discs, drawn as horizontal strips. */
    private void blob(DrawContext ctx, int cx, int cy, int r, int rgb, float a) {
        int col = c(Ui.alpha(rgb, a / 3f));
        for (int layer = 4; layer >= 1; layer--) {
            int rr = r * layer / 4;
            for (int dy = -rr; dy < rr; dy += 4) {
                int half = (int) Math.sqrt((double) rr * rr - (double) dy * dy);
                ctx.fill(cx - half, cy + dy, cx + half, cy + dy + 4, col);
            }
        }
    }

    /** Whether the menu paints its own world behind the panel; the HUD editor needs the real one. */
    boolean backdrops() {
        return true;
    }

    // ---------------------------------------------------------------- materials, block outline, particle aura
    private static final String[] OUTLINE_PRESETS = {"Crimson", "Ice", "Gold", "Mint", "Violet", "White"};
    private static final int[][] OUTLINE_COLOURS = {{0xE3263A, 0xFFD166}, {0x5CC8FF, 0xFFFFFF},
            {0xFFD166, 0xFF8A3D}, {0x3DDC97, 0x5CC8FF}, {0x8B7CFF, 0xFF6B9A}, {0xFFFFFF, 0xC8CCD8}};

    private static Slider percent(String title, int min, int max, IntSupplier get, IntConsumer set) {
        return new Slider(title, min, max, 5f, () -> get.getAsInt(), v -> set.accept(Math.round(v)),
                v -> Math.round(v) + "%");
    }

    private static int outlinePreset() {
        for (int i = 0; i < OUTLINE_COLOURS.length; i++) {
            if (WingConfig.outlineRgb == OUTLINE_COLOURS[i][0] && WingConfig.outlineRgb2 == OUTLINE_COLOURS[i][1]) {
                return i;
            }
        }
        return OUTLINE_PRESETS.length;
    }

    private List<Row> cosmeticRows() {
        List<Row> out = new ArrayList<>();
        out.add(new Section("Menu materials"));
        out.add(new Canvas("Material cards", 3 * 40 - 4, this::drawMaterials, this::pressMaterial));
        out.add(new Choice("Material on", () -> List.of("Backdrop", "Panel", "Both"), () -> WingConfig.matWhere,
                i -> WingConfig.matWhere = i));
        out.add(new Toggle("Own material colour", () -> WingConfig.matColourOn, v -> WingConfig.matColourOn = v));
        out.add(new ColorRow("Material colour", () -> WingConfig.matRgb, v -> {
            WingConfig.matRgb = v;
            WingConfig.matColourOn = true;
        }));
        out.add(percent("Material intensity", 10, 100, () -> WingConfig.matIntensity, v -> WingConfig.matIntensity = v));
        out.add(percent("Material speed", 0, 200, () -> WingConfig.matSpeed, v -> WingConfig.matSpeed = v));
        out.add(percent("Material opacity", 20, 100, () -> WingConfig.matOpacity, v -> WingConfig.matOpacity = v));
        out.add(percent("Pattern scale", 50, 300, () -> WingConfig.matScale, v -> WingConfig.matScale = v));
        out.add(percent("Distortion", 0, 100, () -> WingConfig.matDistortion, v -> WingConfig.matDistortion = v));
        out.add(percent("Grain", 0, 100, () -> WingConfig.matGrain, v -> WingConfig.matGrain = v));
        out.add(percent("Depth shading", 0, 100, () -> WingConfig.matDepth, v -> WingConfig.matDepth = v));
        out.add(percent("Highlights", 0, 100, () -> WingConfig.matSpecular, v -> WingConfig.matSpecular = v));
        out.add(new Note("Animated materials are redrawn about 15 times a second off the game thread. "
                + "Low lag mode freezes them."));
        out.add(new Action("Material settings", "Reset", () -> {
            WingConfig.matId = 0;
            WingConfig.matWhere = 0;
            WingConfig.matColourOn = false;
            WingConfig.matIntensity = 70;
            WingConfig.matSpeed = 100;
            WingConfig.matOpacity = 90;
            WingConfig.matScale = 100;
            WingConfig.matDistortion = 40;
            WingConfig.matGrain = 10;
            WingConfig.matDepth = 40;
            WingConfig.matSpecular = 40;
            WingConfig.fxChroma = WingConfig.fxGlitch = WingConfig.fxPixel = 0;
            WingConfig.fxRainbow = WingConfig.fxWave = 0;
            WingConfig.fxSpeed = 100;
        }, true));

        out.add(new Section("Material effects"));
        out.add(new Canvas("Material preview", 74, (ctx, p, mx, my) -> {
            if (!MaterialLayer.preview(ctx, p.x() + 8, p.y() + 4, p.w() - 16, p.h() - 8)) {
                textCenter(ctx, "Pick a material to see it here", p.x() + p.w() / 2, p.y() + p.h() / 2 - 4,
                        theme()[5]);
            }
        }, null));
        out.add(percent("Colour fringes", 0, 100, () -> WingConfig.fxChroma, v -> WingConfig.fxChroma = v));
        out.add(percent("Glitch", 0, 100, () -> WingConfig.fxGlitch, v -> WingConfig.fxGlitch = v));
        out.add(percent("Pixelate", 0, 100, () -> WingConfig.fxPixel, v -> WingConfig.fxPixel = v));
        out.add(percent("Rainbow", 0, 100, () -> WingConfig.fxRainbow, v -> WingConfig.fxRainbow = v));
        out.add(percent("Wave", 0, 100, () -> WingConfig.fxWave, v -> WingConfig.fxWave = v));
        out.add(percent("Effect speed", 0, 200, () -> WingConfig.fxSpeed, v -> WingConfig.fxSpeed = v));
        out.add(new Note("These change the menu material only, never the game view. For glass, use the Liquid Glass "
                + "theme."));

        out.add(new Section("Block outline"));
        out.add(new Canvas("Outline preview", 72, this::drawOutlinePreview, null));
        out.add(new Toggle("Custom block outline", () -> WingConfig.outlineOn, v -> WingConfig.outlineOn = v));
        out.add(new Choice("Outline preset", () -> {
            List<String> names = new ArrayList<>(List.of(OUTLINE_PRESETS));
            if (outlinePreset() == OUTLINE_PRESETS.length) {
                names.add("Custom"); // listed only while the colours match no preset
            }
            return names;
        }, WingsScreen::outlinePreset, i -> {
            if (i < OUTLINE_PRESETS.length) {
                WingConfig.outlineRgb = OUTLINE_COLOURS[i][0];
                WingConfig.outlineRgb2 = OUTLINE_COLOURS[i][1];
                WingConfig.outlineOn = true;
            }
        }));
        out.add(new ColorRow("Outline colour", () -> WingConfig.outlineRgb, v -> WingConfig.outlineRgb = v));
        out.add(new Toggle("Second colour", () -> WingConfig.outlineTwo, v -> WingConfig.outlineTwo = v));
        out.add(new ColorRow("Outline top colour", () -> WingConfig.outlineRgb2, v -> WingConfig.outlineRgb2 = v));
        out.add(percent("Outline opacity", 10, 100, () -> WingConfig.outlineAlpha, v -> WingConfig.outlineAlpha = v));
        out.add(percent("Outline thickness", 50, 400, () -> WingConfig.outlineWidth,
                v -> WingConfig.outlineWidth = v));
        out.add(percent("Face fill", 0, 60, () -> WingConfig.outlineFill, v -> WingConfig.outlineFill = v));
        out.add(new Toggle("Animate outline", () -> WingConfig.outlineAnimate, v -> WingConfig.outlineAnimate = v));
        out.add(new Note("Only the block you are looking at, never through walls. The game's high contrast outline "
                + "setting takes priority."));
        out.add(new Action("Outline settings", "Reset", () -> {
            WingConfig.outlineOn = false;
            WingConfig.outlineRgb = 0xE3263A;
            WingConfig.outlineRgb2 = 0xFFD166;
            WingConfig.outlineTwo = true;
            WingConfig.outlineAlpha = 90;
            WingConfig.outlineWidth = 100;
            WingConfig.outlineFill = 0;
            WingConfig.outlineAnimate = false;
        }, true));

        out.add(new Section("Particle aura"));
        out.add(new Canvas("Aura preview", 60, this::drawAuraPreview, null));
        out.add(new Toggle("Particle aura", () -> WingConfig.auraOn, v -> WingConfig.auraOn = v));
        out.add(new Choice("Aura style", () -> List.of(VisualFx.AURA_STYLES), () -> WingConfig.auraStyle,
                i -> WingConfig.auraStyle = i));
        out.add(new ColorRow("Aura colour", () -> WingConfig.auraRgb, v -> WingConfig.auraRgb = v));
        out.add(percent("Particle size", 30, 300, () -> WingConfig.auraSize, v -> WingConfig.auraSize = v));
        out.add(new Slider("Particles per second", 1f, 40f, 1f, () -> WingConfig.auraCount,
                v -> WingConfig.auraCount = Math.round(v), v -> Integer.toString(Math.round(v))));
        out.add(percent("Particle speed", 0, 200, () -> WingConfig.auraSpeed, v -> WingConfig.auraSpeed = v));
        out.add(new Slider("Particle lifetime", 5f, 80f, 5f, () -> WingConfig.auraLife,
                v -> WingConfig.auraLife = Math.round(v),
                v -> String.format(Locale.ROOT, "%.1f s", v / 20f)));
        out.add(percent("Spread", 30, 300, () -> WingConfig.auraSpread, v -> WingConfig.auraSpread = v));
        out.add(percent("Glow strength", 30, 100, () -> WingConfig.auraGlow, v -> WingConfig.auraGlow = v));
        out.add(new Note("Costs frames with high counts. Off in Low lag mode; the particle limit applies."));
        return out;
    }

    private int[] materialCard(Placed p, int i) {
        int cw = (p.w() - 3 * 4) / 4;
        return new int[] {p.x() + (i % 4) * (cw + 4), p.y() + (i / 4) * 40, cw, 36};
    }

    private void drawMaterials(DrawContext ctx, Placed p, int mx, int my) {
        for (int i = 0; i < Materials.NAMES.length; i++) {
            int[] b = materialCard(p, i);
            MaterialLayer.thumb(ctx, i, b[0] + 1, b[1] + 1, b[2] - 2, b[3] - 2);
            ctx.fill(b[0] + 1, b[1] + b[3] - 12, b[0] + b[2] - 1, b[1] + b[3] - 1, c(0xB0000000));
            boolean hover = inside(mx, my, b[0], b[1], b[2], b[3]);
            boolean kept = WingConfig.matId == i;
            Ui.outline(ctx, b[0], b[1], b[2], b[3], 3, Ui.alpha(kept ? accent() : 0xFFFFFF,
                    (kept ? 1f : hover ? 0.6f : 0.18f) * anim * alphaScale));
            text(ctx, Ui.fit(textRenderer, Materials.NAMES[i], b[2] - 6), b[0] + 3, b[1] + b[3] - 10, 0xFFF7F8FC);
        }
    }

    private void pressMaterial(double mx, double my, Placed p) {
        for (int i = 0; i < Materials.NAMES.length; i++) {
            int[] b = materialCard(p, i);
            if (inside(mx, my, b[0], b[1], b[2], b[3])) {
                WingConfig.matId = i;
            }
        }
    }

    /** A little block in the chosen colours, drawn the way the outline will look. */
    private void drawOutlinePreview(DrawContext ctx, Placed p, int mx, int my) {
        int size = 40;
        int depth = 16;
        int left = p.x() + p.w() / 2 - (size + depth) / 2;
        int top = p.y() + 8;
        rrect(ctx, p.x() + 8, p.y() + 2, p.w() - 16, p.h() - 4, 6, 0xFF2A3038);
        float seconds = (System.currentTimeMillis() - openedAt) / 1000f;
        boolean animate = WingConfig.outlineAnimate && !WingConfig.lowLag;
        java.util.function.IntFunction<Integer> at = y -> UiMath.outline(WingConfig.outlineRgb,
                WingConfig.outlineRgb2, WingConfig.outlineTwo, WingConfig.outlineAlpha,
                1f - (y - top) / (float) (size + depth), animate, seconds);
        if (WingConfig.outlineFill > 0) {
            for (int y = top + depth; y < top + depth + size; y++) {
                ctx.fill(left, y, left + size, y + 1,
                        c(at.apply(y) & 0xFFFFFF | WingConfig.outlineFill * 255 / 100 << 24));
            }
        }
        int thick = Math.max(1, Math.round(WingConfig.outlineWidth / 100f));
        // cabinet view: the front square, the back square up and to the right, and the edges joining them
        for (int back = 0; back < 2; back++) {
            int x = left + back * depth;
            int y = top + depth - back * depth;
            for (int i = 0; i <= size; i++) {
                ctx.fill(x + i, y, x + i + 1, y + thick, c(at.apply(y)));
                ctx.fill(x + i, y + size, x + i + 1, y + size + thick, c(at.apply(y + size)));
                ctx.fill(x, y + i, x + thick, y + i + 1, c(at.apply(y + i)));
                ctx.fill(x + size, y + i, x + size + thick, y + i + 1, c(at.apply(y + i)));
            }
        }
        for (int i = 0; i <= depth; i++) {
            for (int corner = 0; corner < 4; corner++) {
                int x = left + i + (corner % 2) * size;
                int y = top + depth - i + (corner / 2) * size;
                ctx.fill(x, y, x + thick, y + thick, c(at.apply(y)));
            }
        }
    }

    /** Dots moving the way the aura's settings say, on a dark card. */
    private void drawAuraPreview(DrawContext ctx, Placed p, int mx, int my) {
        rrect(ctx, p.x() + 8, p.y() + 2, p.w() - 16, p.h() - 4, 6, 0xFF101218);
        float seconds = (System.currentTimeMillis() - openedAt) / 1000f;
        float life = WingConfig.auraLife / 20f;
        int alive = Math.max(1, Math.min(60, Math.round(WingConfig.auraCount * life)));
        int cx = p.x() + p.w() / 2;
        int cy = p.y() + p.h() / 2;
        int size = Math.max(1, Math.round(WingConfig.auraSize / 50f));
        int reach = Math.round((p.w() - 40) / 2f * Math.min(1f, WingConfig.auraSpread / 300f + 0.2f));
        for (int i = 0; i < alive; i++) {
            float age = (seconds / life + i / (float) alive) % 1f;
            double a = i * 2.39996;
            float run = age * life * WingConfig.auraSpeed / 100f * 14f;
            int x = cx + (int) (Math.cos(a) * (reach * ((i * 37 % 100) / 100f) + run));
            int y = cy + (int) (Math.sin(a * 1.7) * (p.h() / 3f) - run * 0.5f);
            if (x < p.x() + 10 || x > p.x() + p.w() - 12 || y < p.y() + 4 || y > p.y() + p.h() - 6) {
                continue;
            }
            int col = Materials.mix(0x101218, WingConfig.auraRgb, WingConfig.auraGlow / 100f * (1f - age * 0.6f));
            ctx.fill(x, y, x + size, y + size, c(0xFF000000 | col));
        }
    }

    // ---------------------------------------------------------------- chrome, which the alternate menu replaces
    int headerHeight() {
        return HEADER;
    }

    int footerHeight() {
        return 12;
    }

    /** Whether the window can be dragged by its title bar. */
    boolean movable() {
        return true;
    }

    /** The darker column behind the navigation: top and height. */
    int[] column() {
        return new int[] {py + 4, ph - 8};
    }

    void drawChrome(DrawContext ctx, int mx, int my, int[] th, int acc) {
        drawRail(ctx, mx, my, th, acc);
        drawHeader(ctx, mx, my, th, acc);
    }

    /** A press on the header or the navigation; false lets the list have it. */
    boolean chromeClicked(double mx, double my, int button) {
        if (inside(mx, my, px + pw - 26, py + 10, 20, 22)) {
            close();
            return true;
        }
        if (inside(mx, my, searchX(), py + 10, 128, 22)) {
            searchFocused = true;
            return true;
        }
        searchFocused = false;
        for (Page p : Page.values()) {
            if (inside(mx, my, px + 10, navY[p.ordinal()], railW - 12, navStep - 2)) {
                goTo(p);
                search = "";
                scroll = scrollTarget = 0f;
                return true;
            }
        }
        return false;
    }

    private void drawRail(DrawContext ctx, int mx, int my, int[] th, int acc) {
        int sx = px + 4;
        // wordmark: a crimson bar beside two stacked words
        rrect(ctx, sx + 10, py + 12, 3, 24, 1, acc);
        text(ctx, "TEMPEST", sx + 19, py + 13, th[4]);
        text(ctx, "CLIENT", sx + 19, py + 25, Ui.accentText());

        Page[] all = Page.values();
        if (search.trim().isEmpty()) {
            navPos = navPos < 0f ? page.ordinal() : navPos + (page.ordinal() - navPos) * frameEase;
            int gy = navY[0] + Math.round(navPos * navStep);
            Ui.card(ctx, sx + 6, gy, railW - 12, navStep - 2, 7, 1f, anim);
            rrect(ctx, sx + 6, gy + 3, 2, navStep - 8, 1, acc);
        }
        for (int i = 0; i < all.length; i++) {
            int y = navY[i];
            boolean sel = all[i] == page && search.trim().isEmpty();
            int nh = navStep - 2;
            boolean hover = inside(mx, my, sx + 6, y, railW - 12, nh);
            float light = Ui.hover(all[i], hover || sel);
            if (light > 0.02f && !sel) {
                rrect(ctx, sx + 6, y, railW - 12, nh, 7, Ui.alpha(0xFFFFFF, 0.13f * light));
            }
            icon(ctx, all[i].icon(), sx + 13, y + (nh - 7) / 2, sel ? acc : th[5]);
            String label = all[i].title;
            text(ctx, label, sx + 25, y + (nh - 8) / 2, sel ? th[4] : Ui.alpha(th[4], 0.74f + 0.26f * light));
            String count = Integer.toString(countOf(all[i]));
            // a long label would run into the count on this rail: leave the count out
            if (textRenderer.getWidth(Lang.tr(label)) + textRenderer.getWidth(count) <= railW - 36) {
                textRight(ctx, count, sx + railW - 8, y + (nh - 8) / 2, Ui.alpha(th[5], sel ? 1f : 0.6f));
            }
        }

        if (ph < 360) {
            return;
        }
        int cy = py + ph - 12 - 34;
        Ui.card(ctx, sx + 6, cy, railW - 12, 32, 7, 0f, anim);
        rrect(ctx, sx + 11, cy + 7, 18, 18, 9, Ui.alpha(acc, 0.9f));
        MinecraftClient mc = MinecraftClient.getInstance();
        String name = mc.player != null ? mc.player.getName().getString() : "Player";
        if (name.length() > 10) {
            name = name.substring(0, 10);
        }
        text(ctx, name, sx + 33, cy + 6, th[4]);
        text(ctx, mc.getCurrentServerEntry() == null ? "Singleplayer" : "Multiplayer", sx + 33, cy + 18, th[5]);
    }

    private void drawHeader(DrawContext ctx, int mx, int my, int[] th, int acc) {
        boolean searching = !search.trim().isEmpty();
        text(ctx, searching ? "Search" : page.title, contentLeft + 10, py + 14, th[4]);
        text(ctx, searching ? "Matching settings from every page" : page.blurb(), contentLeft + 10, py + 28, th[5]);
        rrect(ctx, contentLeft, py + 13, 3, 12, 1, acc);
        ctx.fill(contentLeft, py + 44, contentLeft + contentWidth, py + 45, c(Ui.alpha(0xFFFFFF, 0.06f)));

        int sx = searchX();
        Ui.card(ctx, sx, py + 10, 128, 22, 11, searchFocused ? 1f : 0f, anim);
        if (searchFocused) {
            ctx.fill(sx + 11, py + 30, sx + 117, py + 31, c(acc));
        }
        String shown = search.isEmpty() && !searchFocused ? "Search settings" : search + (searchFocused
                && (System.currentTimeMillis() / 500L) % 2L == 0L ? "_" : "");
        text(ctx, Ui.fit(textRenderer, shown, 116), sx + 8, py + 17, search.isEmpty() ? th[5] : th[4]);

        int cx = px + pw - 26;
        boolean hoverX = inside(mx, my, cx, py + 10, 20, 22);
        float light = Ui.hover("close", hoverX);
        Ui.card(ctx, cx, py + 10, 20, 22, 10, light, anim);
        rrect(ctx, cx, py + 10, 20, 22, 10, Ui.alpha(acc, 0.55f * light));
        textCenter(ctx, "x", cx + 10, py + 17, hoverX ? 0xFFFFFFFF : th[5]);
    }

    void drawRow(DrawContext ctx, Placed p, int mx, int my, int[] th, int acc) {
        Row r = p.row();
        int x = p.x();
        int y = p.y();
        int w = p.w();
        int h = p.h();
        boolean inContent = inside(mx, my, contentLeft, contentTop, contentWidth, contentBottom - contentTop);

        if (r instanceof Section) {
            text(ctx, Lang.tr(r.title).toUpperCase(Locale.ROOT), x, y + 6, Ui.accentText());
            int lx = x + textRenderer.getWidth(Lang.tr(r.title).toUpperCase(Locale.ROOT)) + 8;
            ctx.fill(lx, y + 10, x + w, y + 11, c(Ui.alpha(0xFFFFFF, 0.06f)));
            return;
        }
        if (r instanceof Note n) {
            ctx.fill(x + 1, y + 5, x + 3, y + 7, c(Ui.alpha(acc, 0.5f)));
            for (int i = 0; i < n.lines.size(); i++) {
                text(ctx, n.lines.get(i), x + 9, y + 3 + 10 * i, th[5]);
            }
            return;
        }
        if (r instanceof Canvas cv) {
            cv.paint.paint(ctx, p, mx, my);
            return;
        }
        if (r instanceof GlassRow) {
            drawGlassRow(ctx, p, mx, my, inContent);
            return;
        }
        if (r instanceof Tabs t) {
            drawTabs(ctx, p, t, mx, my, th, inContent);
            return;
        }
        if (r instanceof LookRow) {
            drawLooks(ctx, p, mx, my, inContent);
            return;
        }
        if (r instanceof ColorRow cr) {
            drawColor(ctx, p, cr, th);
            return;
        }
        if (r instanceof Live live) {
            var lines = textRenderer.wrapLines(Text.literal(Lang.tr(live.value.get())), w - 12);
            for (int i = 0; i < Math.min(3, lines.size()); i++) {
                ctx.drawText(textRenderer, lines.get(i), x + 9, y + 3 + 10 * i, c(th[5]), false);
            }
            return;
        }
        if (r instanceof Chart) {
            drawChart(ctx, x, y, w, h, th, acc);
            return;
        }
        if (r instanceof Table table) {
            List<String> lines = table.lines.get();
            for (int i = 0; i < lines.size(); i++) {
                ctx.drawText(textRenderer, Ui.fit(textRenderer, lines.get(i), w - 12), x + 9, y + 3 + 10 * i,
                        c(th[5]), false);
            }
            return;
        }
        if (r instanceof StyleRow s) {
            drawStyleRow(ctx, p, s, mx, my, th, acc);
            return;
        }
        if (r instanceof ModuleGrid g) {
            drawModuleGrid(ctx, p, g, mx, my, th, acc, inContent);
            return;
        }
        if (r instanceof TotemGrid) {
            drawTotemGrid(ctx, p, mx, my, th, acc, inContent);
            return;
        }
        if (r instanceof Info info) {
            int iy = y + (h - 8) / 2;
            text(ctx, r.title, x + 2, iy, th[5]);
            String v = info.value.get();
            int room = w - 24 - textRenderer.getWidth(Lang.tr(r.title));
            textRight(ctx, Ui.fit(textRenderer, v, Math.max(20, room)), x + w - 2, iy, th[4]);
            ctx.fill(x, y + h - 1, x + w, y + h, c(Ui.alpha(0xFFFFFF, 0.05f)));
            return;
        }

        boolean hover = inContent && inside(mx, my, x, y, w, h);
        float light = Ui.hover(r, hover);
        // the Liquid Glass theme draws its own cards, whatever the window style
        int look = Ui.glass() ? -1 : WingConfig.winStyle;
        if (light > 0.02f) {
            if (look == 5) {
                rrect(ctx, x, y + 2, w, h, CARD_RADIUS + 2, Ui.alpha(0, 0.25f * light));
            }
            Ui.card(ctx, x, y, w, h, CARD_RADIUS + 2, light, anim * alphaScale * light);
            if (look == 4) {
                rrect(ctx, x, y, w, h, CARD_RADIUS + 2, Ui.alpha(acc, 0.16f * light));
            } else if (look == 3) {
                ctx.fill(x + 7, y, x + w - 7, y + 1, c(Ui.alpha(0xFFFFFF, 0.36f * light)));
            }
            if (hover && (look == -1 || look == 3)) {
                Ui.glow(ctx, x, y, w, h, mx, my, look == 3 ? 0xFFFFFF : Ui.variant().light(), light * 0.8f);
            }
        }
        if (r instanceof Toggle t && t.get.getAsBoolean()) {
            rrect(ctx, x, y + 6, 2, h - 12, 1, c(acc));
        }
        if (hover && r instanceof Toggle) {
            hint = Modules.about(r.title);
        }
        int ty = y + (h - 8) / 2;
        int taken = r instanceof Bind ? pillWidth(p) + 48 : 120;
        text(ctx, Ui.fit(textRenderer, r.title, w - taken), x + 10, ty, th[4]);

        if (r instanceof Toggle t) {
            boolean on = t.get.getAsBoolean();
            float target = on ? 1f : 0f;
            float cur = toggleAnim.getOrDefault(t, target);
            cur += (target - cur) * frameEase;
            if (Math.abs(target - cur) < 0.01f) {
                cur = target;
            }
            toggleAnim.put(t, cur);
            Ui.toggle(ctx, x + w - 10 - 30, y + (h - 16) / 2, on, cur);
        } else if (r instanceof Slider s) {
            int[] tr = sliderTrack(p);
            float v = s.get.get();
            float frac = (v - s.min) / (s.max - s.min);
            Ui.slider(ctx, tr[0], y + h / 2 - 2, tr[1], frac, dragSlider == s);
            textRight(ctx, s.label(v), tr[0] - 8, ty, dragSlider == s ? acc : th[5]);
        } else if (r instanceof Choice ch) {
            int pwid = pillWidth(p);
            int bx = x + w - 10 - pwid;
            int by = y + (h - 20) / 2;
            boolean hov = inContent && inside(mx, my, bx, by, pwid, 20);
            rrect(ctx, bx, by, pwid, 20, 10, c(Ui.alpha(0x000000, hov ? 0.34f : 0.22f)));
            if (Ui.glass()) {
                Ui.shine(ctx, bx, by, pwid, 20, 10, hov ? 1f : 0f, anim * alphaScale);
            }
            List<String> names = ch.names.get();
            int idx = Math.max(0, Math.min(names.size() - 1, ch.get.getAsInt()));
            textCenter(ctx, Ui.fit(textRenderer, names.get(idx), pwid - 24), bx + pwid / 2, by + 6, th[4]);
            textCenter(ctx, "<", bx + 9, by + 6, acc);
            textCenter(ctx, ">", bx + pwid - 9, by + 6, acc);
        } else if (r instanceof Bind b) {
            int pwid = pillWidth(p);
            int bx = x + w - 10 - pwid;
            int by = y + (h - 20) / 2;
            boolean listen = listening == b;
            rrect(ctx, bx, by, pwid, 20, 10, c(listen ? Ui.alpha(acc, 0.28f) : Ui.alpha(0x000000, 0.22f)));
            if (Ui.glass()) {
                Ui.shine(ctx, bx, by, pwid, 20, 10, listen ? 1f : 0f, anim * alphaScale);
            }
            int[] back = resetBox(p);
            Ui.card(ctx, back[0], back[1], back[2], back[3], 9, 0f, anim * alphaScale);
            textCenter(ctx, "\u21BA", back[0] + back[2] / 2, by + 6, th[5]);
            if (listen) {
                ctx.fill(bx, by + 1, bx + pwid, by + 2, c(acc));
            }
            String label = listen ? "Press a key..." : b.key.isUnbound() ? "Unbound"
                    : b.key.getBoundKeyLocalizedText().getString();
            textCenter(ctx, Ui.fit(textRenderer, label, pwid - 10), bx + pwid / 2, by + 6, listen ? acc : th[4]);
        } else if (r instanceof Action act) {
            int pwid = Math.max(88, Math.min(w / 2, textRenderer.getWidth(Lang.tr(act.label)) + 24));
            int bx = x + w - 10 - pwid;
            int by = y + (h - 20) / 2;
            boolean hot = inContent && inside(mx, my, bx, by, pwid, 20);
            Ui.button(ctx, textRenderer, act.label, bx, by, pwid, hot, act.quiet);
        }
    }

    private void drawModuleGrid(DrawContext ctx, Placed p, ModuleGrid g, int mx, int my, int[] th, int acc,
                                boolean inContent) {
        int cardW = (p.w() - Ui.GAP) / 2;
        for (int i = 0; i < g.mods.size(); i++) {
            Modules.Mod m = g.mods.get(i);
            int x = p.x() + (i % 2) * (cardW + Ui.GAP);
            int y = p.y() + (i / 2) * 44;
            int h = 40;
            boolean hover = inContent && inside(mx, my, x, y, cardW, h);
            float light = Ui.hover(m, hover);
            boolean on = m.on().getAsBoolean();
            Ui.card(ctx, x, y, cardW, h, CARD_RADIUS + 2, light, anim * alphaScale);
            if (on) {
                rrect(ctx, x, y + 6, 2, h - 12, 1, c(acc));
            }
            text(ctx, Ui.fit(textRenderer, m.name(), cardW - 54), x + 10, y + 8, on ? th[4] : Ui.alpha(th[4], 0.8f));
            text(ctx, Ui.fit(textRenderer, m.about(), cardW - 20), x + 10, y + 22, th[5]);
            float cur = toggleAnim.getOrDefault(m, on ? 1f : 0f);
            cur += ((on ? 1f : 0f) - cur) * frameEase;
            if (Math.abs((on ? 1f : 0f) - cur) < 0.01f) {
                cur = on ? 1f : 0f;
            }
            toggleAnim.put(m, cur);
            Ui.toggle(ctx, x + cardW - 40, y + 12, on, cur);
            if (hover) {
                hint = m.about();
            }
        }
    }

    /** Card i (0-6 the designs, 7 vanilla) as x, y, w, h; the preview panel takes the left side of the row. */
    private int[] totemCard(Placed p, int i) {
        int gap = Ui.GAP;
        int panel = Math.min(112, p.w() * 36 / 100);
        int gx = p.x() + panel + gap;
        int cw = (p.x() + p.w() - gx - 3 * gap) / 4;
        int ch = (p.h() - gap) / 2;
        return new int[] {gx + (i % 4) * (cw + gap), p.y() + (i / 4) * (ch + gap), cw, ch};
    }

    private void drawTotemGrid(DrawContext ctx, Placed p, int mx, int my, int[] th, int acc, boolean inContent) {
        int gap = Ui.GAP;
        int panel = Math.min(112, p.w() * 36 / 100);
        int chosen = WingConfig.customTotem >= 0 && WingConfig.customTotem < Totems.ALL.size()
                ? WingConfig.customTotem : Totems.ALL.size();
        int hovered = -1;
        for (int i = 0; i <= Totems.ALL.size(); i++) {
            int[] cd = totemCard(p, i);
            if (inContent && inside(mx, my, cd[0], cd[1], cd[2], cd[3])) {
                hovered = i;
            }
        }
        // preview: the hovered card, else the one in use
        int shown = hovered >= 0 ? hovered : chosen;
        boolean vanilla = shown == Totems.ALL.size();
        Ui.card(ctx, p.x(), p.y(), panel, p.h(), CARD_RADIUS + 2, 0f, anim * alphaScale);
        int art = Math.min(panel - 16, p.h() - 40);
        net.minecraft.util.Identifier icon = vanilla ? VANILLA_TOTEM : TOTEM_ICONS.get(shown);
        int src = vanilla ? 16 : 256;
        ctx.drawTexture(RenderPipelines.GUI_TEXTURED, icon, p.x() + (panel - art) / 2, p.y() + 8, 0f, 0f, art, art,
                src, src, src, src, c(0xFFFFFFFF));
        textCenter(ctx, vanilla ? "Vanilla" : Totems.ALL.get(shown).name(), p.x() + panel / 2, p.y() + p.h() - 28,
                shown == chosen ? acc : th[4]);
        textCenter(ctx, shown == chosen ? "In use" : "Click to use", p.x() + panel / 2, p.y() + p.h() - 16, th[5]);

        for (int i = 0; i <= Totems.ALL.size(); i++) {
            int[] cd = totemCard(p, i);
            boolean sel = i == chosen;
            boolean hover = i == hovered;
            float light = Ui.hover(i < Totems.ALL.size() ? TOTEM_ICONS.get(i) : VANILLA_TOTEM, hover);
            if (sel) {
                Ui.ring(ctx, cd[0] - 1, cd[1] - 1, cd[2] + 2, cd[3] + 2, CARD_RADIUS + 1, acc);
            }
            Ui.card(ctx, cd[0], cd[1], cd[2], cd[3], CARD_RADIUS, light, anim * alphaScale);
            boolean none = i == Totems.ALL.size();
            int size = Math.max(12, Math.min(cd[2] - 8, cd[3] - 24));
            int s = none ? 16 : 256;
            ctx.drawTexture(RenderPipelines.GUI_TEXTURED, none ? VANILLA_TOTEM : TOTEM_ICONS.get(i),
                    cd[0] + (cd[2] - size) / 2, cd[1] + 4, 0f, 0f, size, size, s, s, s, s, c(0xFFFFFFFF));
            String name = none ? "Vanilla" : Totems.ALL.get(i).name();
            int cut = name.indexOf(' ');
            String first = cut < 0 ? name : name.substring(0, cut);
            String second = cut < 0 ? "" : name.substring(cut + 1);
            textCenter(ctx, textRenderer.trimToWidth(first, cd[2] - 4), cd[0] + cd[2] / 2, cd[1] + cd[3] - 19,
                    sel ? acc : th[4]);
            if (!second.isEmpty()) {
                textCenter(ctx, textRenderer.trimToWidth(second, cd[2] - 4), cd[0] + cd[2] / 2, cd[1] + cd[3] - 10,
                        sel ? acc : th[4]);
            }
            if (sel) {
                ctx.fill(cd[0] + 4, cd[1] + 4, cd[0] + 8, cd[1] + 8, c(acc));
            }
        }
    }

    private void drawStyleRow(DrawContext ctx, Placed p, StyleRow row, int mx, int my, int[] th, int acc) {
        int gap = Ui.GAP;
        int cw = (p.w() - 2 * gap) / 3;
        for (int i = 0; i < 3; i++) {
            int idx = row.first + i;
            if (idx >= styles.size()) {
                break;
            }
            WingStyle st = styles.get(idx);
            if (st == WingStyle.CUSTOM) {
                CustomWings.ensure();
            }
            int x = p.x() + i * (cw + gap);
            int y = p.y();
            boolean sel = WingConfig.style == st;
            boolean hover = inside(mx, my, x, y, cw, p.h())
                    && inside(mx, my, contentLeft, contentTop, contentWidth, contentBottom - contentTop);
            float light = Ui.hover(st, hover);
            if (sel) {
                Ui.ring(ctx, x - 1, y - 1, cw + 2, p.h() + 2, CARD_RADIUS + 1, c(acc));
            }
            Ui.card(ctx, x, y, cw, p.h(), CARD_RADIUS + 2, light, anim * alphaScale);
            int iw = Math.min(cw - 12, 66);
            int ih = iw * 80 / 128;
            int ix = x + (cw - iw) / 2;
            ctx.drawTexture(RenderPipelines.GUI_TEXTURED, st.iconTexture, ix, y + 5, 0f, 0f, iw, ih, 128, 80, 128, 80,
                    c(0xFFFFFFFF));
            textCenter(ctx, st.displayName, x + cw / 2, y + p.h() - 13, sel ? acc : th[4]);
            // always shown, so a favourite can be set by touch as well as by right-click
            text(ctx, "*", x + cw - 10, y + 5, WingConfig.isFavourite(st) ? acc : Ui.alpha(th[5], 0.45f));
            if (hover && !swiped) {
                WingConfig.previewStyle = st;
            }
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

    private void goTo(Page p) {
        if (p == page) {
            return;
        }
        page = p;
        open = null;
        fling = 0f;
        pageChangedAt = System.currentTimeMillis();
    }

    @Override
    protected boolean clicked(Click click, boolean doubled) {
        double mx = click.x();
        double my = click.y();
        int button = click.button();
        layout();
        int savedPy = py;
        contentTop = py + headerHeight();
        contentBottom = py + ph - footerHeight();

        dropDrags(); // a release can be lost (cancelled touch): no drag outlives the next press
        typing = null;
        swiped = false;
        pressX = mx;
        pressY = my;
        lastY = my;
        lastDragAt = System.currentTimeMillis();
        gesture = Gesture.NONE;
        if (listening != null) {
            // the round arrow beside the key puts the default back instead of binding this click
            for (Placed p : place(visibleRows())) {
                int[] back = p.row() == listening ? resetBox(p) : null;
                if (back != null && inside(mx, my, back[0], back[1], back[2], back[3])) {
                    bindKey(listening, listening.key.getDefaultKey());
                    return true;
                }
            }
            if (button == 0) {
                listening = null; // a finger is the left button: tapping away must not bind attack to this key
            } else {
                bindKey(listening, InputUtil.Type.MOUSE.createFromCode(button));
            }
            return true;
        }
        if (open != null) {
            if (inside(mx, my, openBox[0], openBox[1] + 2, openBox[2], openBox[3] - 4)) {
                gesture = Gesture.LIST; // chosen on release, or dragged to see more
            } else {
                open = null; // the click that closes the list does nothing else
            }
            return true;
        }
        if (!inside(mx, my, px, py, pw, ph)) {
            searchFocused = false;
            return false;
        }
        if (chromeClicked(mx, my, button)) {
            return true;
        }

        if (maxScroll(visibleRows()) > 0f && inside(mx, my, px + pw - 11, contentTop, 9, contentBottom - contentTop)) {
            draggingBar = true;
            dragBar(my);
            return true;
        }

        if (inside(mx, my, contentLeft, contentTop, contentWidth, contentBottom - contentTop)) {
            boolean stopping = Math.abs(fling) > 0.08f; // a touch that catches a moving list does nothing else
            fling = 0f;
            pressed = null;
            for (Placed p : place(visibleRows())) {
                if (!stopping && inside(mx, my, p.x(), p.y(), p.w(), p.h())) {
                    pressed = p;
                }
            }
            if (button != 0) {
                if (pressed != null) {
                    clickRow(pressed, mx, my, button);
                }
            } else {
                gesture = Gesture.TAP; // acts on release, unless it turns into a swipe
            }
            return true;
        }

        if (movable() && my < py + 40) {
            draggingPanel = true;
            dragDx = (int) mx - px;
            dragDy = (int) my - py;
        }
        py = savedPy;
        return true;
    }

    private static int[] resetBox(Placed p) {
        return new int[] {p.x() + p.w() - 10 - pillWidth(p) - 22, p.y() + (p.h() - 20) / 2, 18, 20};
    }

    void clickRow(Placed p, double mx, double my, int button) {
        Row r = p.row();
        if (r instanceof Canvas cv) {
            if (cv.press != null) {
                cv.press.press(mx, my, p);
                WingConfig.save();
            }
        } else if (r instanceof GlassRow) {
            for (int i = 0; i < Ui.GLASSES.length; i++) {
                int[] b = glassCard(p, i);
                if (inside(mx, my, b[0], b[1], b[2], b[3])) {
                    WingConfig.theme = Ui.LIQUID_GLASS;
                    WingConfig.glassVariant = i;
                    WingConfig.tintOn = false; // the card shows the colour as it comes
                    WingConfig.save();
                }
            }
        } else if (r instanceof Tabs t) {
            int i = (int) ((mx - p.x()) / Math.max(1, p.w() / t.names.length));
            if (i >= 0 && i < t.names.length && i != settingsTab) {
                settingsTab = i;
                open = null;
                fling = 0f;
                scroll = scrollTarget = 0f;
                pageChangedAt = System.currentTimeMillis();
            }
        } else if (r instanceof LookRow) {
            for (int i = 0; i < Looks.PRESETS.length; i++) {
                int[] b = lookCard(p, i);
                if (inside(mx, my, b[0], b[1], b[2], b[3]) && !WingConfig.wearing(Looks.PRESETS[i])) {
                    previousLook = WingConfig.look();
                    WingConfig.wear(Looks.PRESETS[i]);
                    WingConfig.save();
                }
            }
        } else if (r instanceof ColorRow cr) {
            if (my < p.y() + 14 && mx >= p.x() + p.w() - 76) {
                typing = cr; // the code beside the swatch can be typed
                typed = "";
            } else if (my >= p.y() + 70) {
                for (int i = 0; i < SWATCHES.length; i++) {
                    int[] s = swatchBox(p, i);
                    if (mx >= s[0] && mx < s[0] + s[2]) {
                        cr.set.accept(SWATCHES[i]);
                        WingConfig.save();
                    }
                }
            } else if (onPicker(p, mx, my)) {
                pick(p, cr, mx, my, my >= hueBox(p)[1] - 2);
                WingConfig.save();
            }
        } else if (r instanceof Toggle t) {
            t.set.accept(!t.get.getAsBoolean());
            WingConfig.save();
        } else if (r instanceof Slider s) {
            setSliderFromMouse(p, s, mx);
            WingConfig.save();
        } else if (r instanceof Choice ch) {
            int n = ch.names.get().size();
            int cur = ch.get.getAsInt();
            int pwid = pillWidth(p);
            int bx = p.x() + p.w() - 10 - pwid;
            boolean previous = button == 1 || (mx >= bx && mx < bx + 18);
            if (!previous && mx >= bx + 18 && mx < bx + pwid - 18) {
                openDropdown(ch, bx, p.y() + (p.h() - 20) / 2, pwid);
                return;
            }
            ch.set.accept(previous ? (cur - 1 + n) % n : (cur + 1) % n);
            WingConfig.save();
        } else if (r instanceof Bind b) {
            int[] back = resetBox(p);
            if (button == 1 || inside(mx, my, back[0], back[1], back[2], back[3])) {
                b.key.setBoundKey(b.key.getDefaultKey());
                saveKeys();
            } else {
                listening = b;
            }
        } else if (r instanceof Action a) {
            int pwid = Math.max(88, Math.min(p.w() / 2, textRenderer.getWidth(Lang.tr(a.label)) + 24));
            if (inside(mx, my, p.x() + p.w() - 10 - pwid, p.y(), pwid + 10, p.h())) {
                a.run.run();
                WingConfig.save();
            }
        } else if (r instanceof TotemGrid) {
            for (int i = 0; i <= Totems.ALL.size(); i++) {
                int[] cd = totemCard(p, i);
                if (button == 0 && inside(mx, my, cd[0], cd[1], cd[2], cd[3])) {
                    WingConfig.customTotem = i < Totems.ALL.size() ? i : -1;
                    WingConfig.save();
                }
            }
        } else if (r instanceof ModuleGrid g) {
            int cardW = (p.w() - Ui.GAP) / 2;
            int col = mx - p.x() < cardW ? 0 : 1;
            int row = (int) ((my - p.y()) / 44);
            int i = row * 2 + col;
            if (i >= 0 && i < g.mods.size()) {
                Modules.Mod m = g.mods.get(i);
                m.set().accept(!m.on().getAsBoolean());
                WingConfig.save();
            }
        } else if (r instanceof StyleRow s) {
            int gap = Ui.GAP;
            int cw = (p.w() - 2 * gap) / 3;
            int i = (int) ((mx - p.x()) / (cw + gap));
            int idx = s.first + Math.max(0, Math.min(2, i));
            boolean onStar = mx - p.x() - i * (cw + gap) >= cw - 18 && my - p.y() < 18;
            if (idx < styles.size() && (button == 1 || onStar)) {
                WingConfig.toggleFavourite(styles.get(idx));
                sortStyles();
            } else if (idx < styles.size()) {
                TempestWingsClient.switchStyle(client, styles.get(idx));
            }
        }
    }

    void dragBar(double my) {
        float max = maxScroll(visibleRows());
        int trackH = contentBottom - contentTop;
        int barH = Math.max(18, Math.round(trackH * trackH / (trackH + max)));
        float f = (float) ((my - contentTop - barH / 2.0) / Math.max(1, trackH - barH));
        scroll = scrollTarget = Math.max(0f, Math.min(max, f * max));
    }

    void dropDrags() {
        gesture = Gesture.NONE;
        draggingPanel = false;
        draggingBar = false;
        dragSlider = null;
        dragPlaced = null;
        pressed = null;
    }

    @Override
    protected boolean dragged(Click click, double offsetX, double offsetY) {
        if (draggingBar) {
            dragBar(click.y());
            return true;
        }
        if (draggingPanel) {
            px = (int) click.x() - dragDx;
            py = (int) click.y() - dragDy;
            WingConfig.guiX = px;
            WingConfig.guiY = py;
            return true;
        }
        double dx = click.x() - pressX;
        double dy = click.y() - pressY;
        boolean moved = Math.abs(dx) >= SLOP || Math.abs(dy) >= SLOP;
        if (gesture == Gesture.TAP && moved) {
            if (pressed != null && pressed.row() instanceof ColorRow && Math.abs(dx) >= Math.abs(dy)
                    && onPicker(pressed, pressX, pressY)) {
                gesture = Gesture.PICK;
                dragPlaced = pressed;
                pickingHue = pressY >= hueBox(pressed)[1] - 2;
            } else if (pressed != null && pressed.row() instanceof Slider s && Math.abs(dx) > Math.abs(dy)) {
                gesture = Gesture.SLIDE;
                dragSlider = s;
                dragPlaced = pressed;
            } else {
                gesture = Gesture.SCROLL;
            }
        }
        if (gesture == Gesture.PICK) {
            pick(dragPlaced, (ColorRow) dragPlaced.row(), click.x(), click.y(), pickingHue);
            return true;
        }
        if (gesture == Gesture.SLIDE) {
            setSliderFromMouse(dragPlaced, dragSlider, click.x());
            return true;
        }
        if (gesture == Gesture.SCROLL) {
            float d = (float) (lastY - click.y());
            long now = System.currentTimeMillis();
            fling = 0.4f * fling + 0.6f * d / Math.max(8L, now - lastDragAt);
            lastDragAt = now;
            lastY = click.y();
            scroll = scrollTarget = Math.max(0f, Math.min(maxScroll(visibleRows()), scroll + d));
            return true;
        }
        if (gesture == Gesture.LIST && open != null) {
            int steps = (int) ((lastY - click.y()) / OPTION_H);
            if (steps != 0) {
                int last = Math.max(0, open.names.get().size() - 8);
                openFirst = Math.max(0, Math.min(last, openFirst + steps));
                lastY -= steps * OPTION_H;
                pressY = -1000; // scrolled: the release chooses nothing
            }
            return true;
        }
        if (gesture != Gesture.NONE) {
            return true;
        }
        return super.dragged(click, offsetX, offsetY);
    }

    @Override
    protected boolean released(Click click) {
        Gesture done = gesture;
        gesture = Gesture.NONE;
        if (done == Gesture.TAP && pressed != null) {
            clickRow(pressed, pressX, pressY, 0);
            return true;
        }
        if (done == Gesture.SCROLL) {
            swiped = true;
            if (Ui.motion() == 0f || System.currentTimeMillis() - lastDragAt > 90L) {
                fling = 0f; // the finger rested before lifting, or motion is turned down
            }
            return true;
        }
        if (done == Gesture.LIST && open != null && pressY > -1000) {
            int n = openFirst + (int) ((pressY - openBox[1] - 2) / OPTION_H);
            if (n < open.names.get().size()) {
                open.set.accept(n);
                WingConfig.save();
            }
            open = null;
            return true;
        }
        boolean used = draggingPanel || dragSlider != null || draggingBar || done == Gesture.PICK;
        draggingBar = false;
        draggingPanel = false;
        dragSlider = null;
        dragPlaced = null;
        if (used) {
            WingConfig.save();
            return true;
        }
        return super.released(click);
    }

    @Override
    public void mouseMoved(double mouseX, double mouseY) {
        swiped = false;
    }

    @Override
    protected boolean wheel(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        fling = 0f;
        if (open != null) {
            int last = Math.max(0, open.names.get().size() - 8);
            openFirst = Math.max(0, Math.min(last, openFirst - (int) Math.signum(verticalAmount)));
            return true;
        }
        layout();
        // only the settings area (and its scrollbar) scrolls, not the rail or the header
        if (inside(mouseX, mouseY, contentLeft, contentTop, px + pw - contentLeft, contentBottom - contentTop)) {
            scrollTarget = Math.max(0f, Math.min(maxScroll(visibleRows()), scrollTarget - (float) verticalAmount * 32f));
            return true;
        }
        return inside(mouseX, mouseY, px, py, pw, ph)
                || super.wheel(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        int key = input.key();
        if (open != null) {
            open = null;
            return true;
        }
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
        if (typing != null) {
            if (key == GLFW.GLFW_KEY_ESCAPE || key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
                typing = null;
            } else if (key == GLFW.GLFW_KEY_BACKSPACE) {
                if (typing == NAME && !themeName.isEmpty()) {
                    themeName = themeName.substring(0, themeName.length() - 1);
                } else if (typing != NAME && !typed.isEmpty()) {
                    typed = typed.substring(0, typed.length() - 1);
                }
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
                    scroll = scrollTarget = 0f;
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
        if (typing == NAME) {
            if (input.codepoint() >= 32 && themeName.length() < 24) {
                themeName += new String(Character.toChars(input.codepoint()));
            }
            return true;
        }
        if (typing instanceof ColorRow cr) {
            if (Character.digit(input.codepoint(), 16) >= 0 && typed.length() < 6) {
                typed += Character.toString(input.codepoint()).toUpperCase(Locale.ROOT);
                if (typed.length() == 6) {
                    cr.set.accept(Integer.parseInt(typed, 16));
                    typing = null;
                    WingConfig.save();
                }
            }
            return true;
        }
        if (searchFocused) {
            int cp = input.codepoint();
            if (cp >= 32 && search.length() < 24) {
                search += new String(Character.toChars(cp));
                scroll = scrollTarget = 0f;
            }
            return true;
        }
        return super.charTyped(input);
    }
}
