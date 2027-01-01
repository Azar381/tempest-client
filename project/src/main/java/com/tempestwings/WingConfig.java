package com.tempestwings;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

import net.fabricmc.loader.api.FabricLoader;

/** Settings file: .minecraft/config/tempestclient.properties (everything is editable from the F10 / Right Ctrl menu). */
public final class WingConfig {
    private WingConfig() {}

    public static final float MIN_SCALE = 0.5f;
    public static final float MAX_SCALE = 3.0f;
    public static final float MIN_FLAP = 0.25f;
    public static final float MAX_FLAP = 3.0f;

    // ---- runtime only (never saved): wings are hidden until the wings key is pressed ----
    public static boolean wingsActive = false;
    /** The style card under the mouse in the menu: shown on your character before you pick it. */
    public static WingStyle previewStyle;

    // ---- wings ----
    public static boolean enabled = true;
    public static boolean particles = true;
    public static boolean ring = true;
    /** Draw the smaller lower pair for styles that have one. */
    public static boolean secondPair = true;
    /** Play the takeoff (spread and hard flaps) when you start gliding. */
    public static boolean autoTakeoff = true;
    /** Play the burst-out reveal when the wings are summoned. */
    public static boolean reveal = true;
    public static boolean sounds = true;
    /** Menu language: the name of a file in config/tempestclient-lang, "" for English. */
    public static String language = "";
    /** Wing sounds: volume 0..1 on top of the game's own sliders, and one switch per animation. */
    public static float soundVolume = 1f;
    public static boolean soundCharge = true;
    public static boolean soundBurst = true;
    public static boolean soundFlap = true;
    /** Show the wings on your character while the menu is open (so you can look at them in third person). */
    public static boolean previewInMenu = true;
    public static float scale = 1.0f;
    /** 0.25..3: multiplies how fast the wings beat. */
    public static float flapSpeed = 1.0f;
    /** 0..1 strength of the pulsing glow around the wings. */
    public static float glow = 1.0f;
    public static WingStyle style = WingStyle.VOID;

    // ---- visuals (all cosmetic) ----
    public static boolean motionBlur = true;
    /** 0..1 */
    public static float blurStrength = 0.4f;
    /** How many texture pixels (1/16 block) the on-screen fire is moved down. 0 = vanilla. */
    public static int fireLowerPx = 0;
    /** Size of the on-screen fire in percent. */
    public static int fireSizePct = 100;
    public static int shieldPct = 100;
    public static int totemPct = 100;
    public static int totemPopPct = 100;
    /** Switches off the costly effects (blur, bloom, sun rays, rain and mist) for a weak GPU or phone. */
    public static boolean lowLag = false;
    public static boolean bloom = false;
    public static float bloomStrength = 0.4f;
    public static boolean sunRays = false;
    public static float sunRaysStrength = 0.5f;
    public static boolean fullbright = false;
    /** First-person size of every held item except shield and totem. */
    public static int heldPct = 100;
    /** First-person item position (hundredths of a block: right, up, away) and tilt in degrees. */
    public static int heldX;
    public static int heldY;
    public static int heldZ;
    public static int heldTilt;
    /** Swing feel in percent: 100 is vanilla, above starts the swing slower, below faster. */
    public static int swingPct = 100;
    /** Dropped items: size in percent and height in hundredths of a block. */
    public static int groundPct = 100;
    public static int groundLift;
    /** False hides the enchantment glint on every item you see. */
    public static boolean glint = true;
    public static boolean bladeFx = false;
    public static int bladeColor = 0;
    public static boolean rainFx = false;
    public static boolean mistFx = false;
    /** Ids of favourite wing styles, comma separated. */
    public static String favourites = "";
    /** Index into BotCommand.PERSONALITIES; 0 uses botTier. */
    public static int botPersonality = 0;
    /** Where the adaptive personality currently is. */
    public static int adaptiveTier = 3;
    /** Training rounds won and lost, all time. Kept by "Reset all settings" and not part of profiles. */
    public static int trainWins;
    public static int trainLosses;
    /** Training page: the chosen exercise, its difficulty per exercise and the aim target's speed. */
    public static int drill;
    public static final int[] drillLevel = new int[Drills.NAMES.length];
    public static int drillSpeed = 100;
    public static int recFps = 30;
    /** Recording height: 0 native, 1 720p, 2 480p. */
    public static int recHeight = 1;
    public static int recAudio; // 0 off, 1 default capture device, 2 named device
    public static String recAudioDevice = "";
    public static int recAudioOffset; // ms, negative moves the sound earlier
    public static boolean recBadge = true;

    // ---- cinematic camera ----
    public static float camDistance = 5f;
    public static float camHeight = 1.5f;
    /** Degrees per second; negative orbits the other way. */
    public static float camSpeed = 25f;
    /** 0 linear, 1 smooth, 2 cubic. */
    public static int camEase = 1;
    /** Seconds to fade into the shot and back out of it. */
    public static float camBlendSec = 1.0f;
    /** Keyframes, see {@link CameraPath}. */
    public static String camSequence = CameraPath.DEFAULT_TEXT;

    // ---- HUD (FPS, coordinates, speed): on/off and position in GUI-scaled pixels ----
    private static final int HUDS = HudOverlay.NAMES.length;
    public static final boolean[] hudOn = new boolean[HUDS];
    /** -1: never positioned; the widget takes the first free spot when it is first shown. */
    public static final int[] hudX = new int[HUDS];
    public static final int[] hudY = new int[HUDS];
    public static final int[] hudScale = new int[HUDS];
    public static final boolean[] hudLock = new boolean[HUDS];
    public static final int[] hudOrder = new int[HUDS];
    public static final HudModel.Look[] hudLook = new HudModel.Look[HUDS];
    /** The screen size the positions were made on, so they can follow the edges when it changes. */
    public static int hudRefW;
    public static int hudRefH;
    /** Editor snapping: 0 off, 1 guides, 2 guides and grid. */
    public static int hudSnap = 1;
    public static int hudListMax = 12;
    /** Saved HUD layouts, {name, data}. Resetting settings leaves them alone. */
    public static final java.util.List<String[]> hudLayouts = new java.util.ArrayList<>();

    // ---- Keystrokes widget: its own look, untouched by client themes ----
    public static int ksTheme = 1;
    public static int ksKey = 18;
    public static int ksGap = 2;
    public static int ksRadius = 3;
    public static int ksPanelAlpha = 60;
    public static int ksFont = 100;
    public static boolean ksMove = true;
    public static boolean ksMouse = true;
    public static boolean ksSpace = true;
    public static boolean ksSprint = true;
    public static boolean ksAnimate = true;
    public static boolean ksBorder = false;
    public static boolean ksGlow = false;
    public static int ksPanel = 0x0B0B0F;
    public static int ksIdle = 0x20202A;
    public static int ksDown = 0xE3263A;
    public static int ksIdleText = 0xD8D8E0;
    public static int ksDownText = 0xFFFFFF;
    public static int ksBorderRgb = 0xE3263A;

    /** Size of every HUD box in percent. */
    public static int hudScalePct = 100;

    static {
        resetHud();
    }

    /** All widgets back to their starting state (only FPS shown). */
    public static void resetHud() {
        for (int i = 0; i < HUDS; i++) {
            hudOn[i] = i == 0;
            hudX[i] = i < 9 ? 6 : -1;
            hudY[i] = i < 9 ? defaultHudY(i) : -1;
            hudScale[i] = 100;
            hudLock[i] = false;
            hudOrder[i] = 0;
            hudLook[i] = new HudModel.Look();
        }
        hudRefW = 0;
        hudRefH = 0;
    }

    /** The live layout: changing what it holds changes the HUD. */
    static HudModel.Layout hudLayout() {
        return new HudModel.Layout(hudOn, hudX, hudY, hudScale, hudLock, hudOrder, hudLook);
    }

    // ---- combat / movement effects (client-side particles, cosmetic) ----
    public static boolean hitFx = false;
    public static int hitStyle = 1;
    public static int hitColor = 0;
    public static int hitAmount = 12;
    public static boolean killFx = false;
    public static int killStyle = 5;
    public static int killColor = 3;
    public static int killAmount = 40;
    public static boolean jumpFx = false;
    public static int jumpColor = 1;
    public static float jumpSize = 1.2f;
    public static boolean driftFx = false;
    public static int driftColor = 2;
    public static int driftAmount = 3;

    // ---- practice bot (see BotCommand and BotBrain) ----
    /** Index into {@link BotCommand#TIERS} (LT5 .. HT1). Saved as botTier; an old botLevel is migrated on load. */
    public static int botTier = 1;
    /** -1 = follow the tier; any other value is a slider override (tenths of a block / ticks / percent). */
    public static int botReach = -1;
    public static int botReaction = -1;
    public static int botSpeed = -1;
    public static int botMode = 0;
    public static boolean botMoves = true;
    public static int botGear = 0;
    public static int botHealth = 20;
    public static int myKit = 0;
    /** Index into {@link Totems#ALL}, or -1 for the vanilla Totem of Undying. */
    public static int customTotem = -1;
    public static boolean botAttack = true;
    public static boolean botShield = true;
    public static boolean botStrafe = true;
    public static boolean botCrits = true;
    public static boolean botWtap = true;
    public static boolean botJumpReset = true;
    public static boolean botApples = true;
    /** A fatal hit leaves you on 1 HP, or heals the bot to full. Totems still pop. */
    public static boolean botNobodyDies = false;
    /** Start the next round by itself when either side dies. */
    public static boolean botResetOnDeath = true;

    public static int botToggles() {
        boolean[] on = {botMoves, botAttack, botShield, botStrafe, botCrits, botWtap, botJumpReset, botApples,
                botNobodyDies, botResetOnDeath};
        int bits = 0;
        for (int i = 0; i < on.length; i++) {
            bits |= on[i] ? 1 << i : 0;
        }
        return bits;
    }

    /** Slider values with the tier's own numbers filled in when the user has not moved them. */
    public static int botReachTenths() {
        return botReach >= 0 ? botReach : BotCommand.tier(botTier).reach();
    }

    public static int botReactionTicks() {
        return botReaction >= 0 ? botReaction : BotCommand.tier(botTier).reaction();
    }

    public static int botSpeedPct() {
        return botSpeed >= 0 ? botSpeed : BotCommand.tier(botTier).speed();
    }

    public static float botReachBlocks() {
        return botReachTenths() / 10f;
    }

    // ---- player: zoom and crosshair ----
    public static boolean zoomOn = true;
    /** 0 hold the key, 1 press to toggle. */
    public static int zoomMode = 0;
    public static float zoomFactor = 4f;
    public static boolean zoomSmooth = true;
    public static boolean xhOn = false;
    public static int xhStyle = 0;
    public static int xhColor = 5;
    public static int xhSize = 5;
    public static int xhGap = 2;
    public static int xhThick = 1;
    public static boolean xhOutline = true;

    // ---- world (client-side view only) ----
    public static boolean hideWeather = false;
    /** 0 normal, 1 always day, 2 always night, 3 sunset. */
    public static int timeMode = 0;
    /** Overworld sky and cloud colour (client view only): on/off, hue 0..360, saturation %, how strongly the sky is tinted %. */
    public static boolean skyOn = false;
    public static int skyHue = 210;
    public static int skySat = 70;
    public static int skyStrength = 100;
    public static boolean cloudOn = false;
    public static int cloudHue = 330;
    public static int cloudSat = 40;

    // ---- menu look ----
    public static int bgPreset = 0;
    /** Picture file in the backgrounds folder (used by background preset 6) and how it is fitted. */
    public static String bgImage = "";
    /** The picture file worn by the custom wing slot, and the favourite files (comma separated). */
    public static String customWing = "";
    public static String customFavs = "";
    public static int bgFit = 0;
    public static float bgDark = 0f;
    public static int winStyle = 0;
    public static int menuSize = 1;

    // ---- interface ----
    public static int theme = Ui.LIQUID_GLASS;
    /** Liquid Glass colour scheme (index into Ui.GLASSES), whether the world is blurred behind it, and calm motion. */
    public static int glassVariant = 0;
    public static int glassFinish = 0;
    public static boolean glassBlur = true;
    public static boolean reducedMotion = false;
    /** Surfaces of the player's own choosing in place of the theme's, and the custom accent (all 0xRRGGBB). */
    public static boolean tintOn = false;
    public static int bgRgb = 0x0B0B0F;
    public static int panelRgb = 0x15151C;
    public static int accentRgb = 0xE3263A;
    // ---- menu materials, block outline and particle aura (all cosmetic)
    public static int matId = 0;
    public static int matWhere = 0;
    public static int matIntensity = 70;
    public static int matSpeed = 100;
    public static int matOpacity = 90;
    public static int matScale = 100;
    public static int matDistortion = 40;
    public static int matGrain = 10;
    public static int matDepth = 40;
    public static int matSpecular = 40;
    public static int fxChroma = 0;
    public static int fxGlitch = 0;
    public static int fxPixel = 0;
    public static int fxRainbow = 0;
    public static int fxWave = 0;
    public static int fxSpeed = 100;
    public static int outlineAlpha = 90;
    public static int outlineWidth = 100;
    public static int outlineFill = 0;
    public static int auraStyle = 0;
    public static int auraSize = 100;
    public static int auraCount = 12;
    public static int auraSpeed = 40;
    public static int auraLife = 30;
    public static int auraSpread = 100;
    public static int auraGlow = 100;
    public static boolean matColourOn = false;
    public static boolean outlineOn = false;
    public static boolean outlineTwo = true;
    public static boolean outlineAnimate = false;
    public static boolean auraOn = false;
    public static int matRgb = 0x8B7CFF;
    public static int outlineRgb = 0xE3263A;
    public static int outlineRgb2 = 0xFFD166;
    public static int auraRgb = 0x8B7CFF;
    /** Size of the TEMPEST menus in percent of the game's GUI scale. */
    public static int uiScalePct = 100;
    /** Strength of interface animation in percent; 0 is still. */
    public static int motionPct = 100;
    /** Blur radius behind the TEMPEST menus, 0..10; -1 follows the game's Menu Background Blur. */
    public static int blurAmount = -1;
    /** Moving backdrop behind the menus, an index into {@link Looks#AMBIENTS}. */
    public static int ambient = 0;

    /** The radius the blur mixin should use now, or -1 to leave the game's own. */
    public static int menuBlur() {
        return blurAmount >= 0
                && net.minecraft.client.MinecraftClient.getInstance().currentScreen instanceof ScaledScreen
                ? blurAmount : -1;
    }

    /** The look worn now, so that it can be put back after trying another. */
    public static Looks look() {
        return new Looks("Your look", theme, glassVariant, glassFinish, tintOn, bgRgb, panelRgb, accent, ambient,
                guiOpacity, blurAmount, accentRgb);
    }

    public static void wear(Looks l) {
        theme = l.theme();
        glassVariant = l.variant();
        glassFinish = l.finish();
        tintOn = l.tint();
        bgRgb = l.bg();
        panelRgb = l.panel();
        accent = l.accent();
        ambient = l.ambient();
        guiOpacity = l.opacity();
        blurAmount = l.blur();
        if (l.accentRgb() >= 0) {
            accentRgb = l.accentRgb();
        }
    }

    /** Themes saved in the Theme Maker. Like saved HUD layouts they survive a reset. */
    public static final List<Looks> userThemes = new ArrayList<>();

    /** Whether the settings still are what this preset sets. */
    public static boolean wearing(Looks l) {
        Looks now = look();
        return new Looks(l.name(), now.theme(), now.variant(), now.finish(), now.tint(), now.bg(), now.panel(),
                now.accent(), now.ambient(), now.opacity(), now.blur(), l.accentRgb() < 0 ? -1 : now.accentRgb()).equals(l);
    }

    // ---- performance: what a profile sets (see applyProfile) ----
    /** Wing trail particles, percent of the style's normal amount. */
    public static int particlePct = 100;
    /** Most particles the mod creates in one tick, all effects together. */
    public static int particleLimit = 200;
    /** Texture samples of each screen effect: 0 low, 1 medium, 2 high. */
    public static int blurQuality = 1;
    public static int bloomQuality = 1;
    public static int sunQuality = 1;
    public static final String[] PROFILES = {"Ultra Lite", "Balanced", "Visual Quality", "Custom"};
    // lowLag, particlePct, particleLimit, effect quality, reducedMotion, glassBlur
    private static final int[][] PRESETS = {{1, 50, 40, 0, 1, 0}, {0, 100, 200, 1, 0, 1}, {0, 150, 400, 2, 0, 1}};

    /** The preset the current values match, or 3 (Custom). Derived, so it can never disagree with them. */
    public static int profile() {
        for (int i = 0; i < PRESETS.length; i++) {
            int[] p = PRESETS[i];
            if (lowLag == (p[0] == 1) && particlePct == p[1] && particleLimit == p[2] && blurQuality == p[3]
                    && bloomQuality == p[3] && sunQuality == p[3] && reducedMotion == (p[4] == 1)
                    && glassBlur == (p[5] == 1)) {
                return i;
            }
        }
        return 3;
    }

    /** Sets every performance value of a preset; Custom (3) keeps what is there. */
    public static void applyProfile(int i) {
        if (i < 0 || i >= PRESETS.length) {
            return;
        }
        int[] p = PRESETS[i];
        lowLag = p[0] == 1;
        particlePct = p[1];
        particleLimit = p[2];
        blurQuality = bloomQuality = sunQuality = p[3];
        reducedMotion = p[4] == 1;
        glassBlur = p[5] == 1;
    }
    public static int accent = 0;
    public static float guiOpacity = 0.94f;
    public static int guiRadius = 8;
    public static boolean textShadow = true;
    public static int guiX = -1;
    public static int guiY = -1;

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("tempestclient.properties");
    }

    /** Copies a pre-rename tempestwings.properties (and profiles) once, so nobody loses their settings. */
    private static void migrateOldFiles() {
        Path dir = FabricLoader.getInstance().getConfigDir();
        try {
            if (!Files.exists(file()) && Files.exists(dir.resolve("tempestwings.properties"))) {
                Files.copy(dir.resolve("tempestwings.properties"), file());
            }
            for (int slot = 0; slot < 3; slot++) {
                Path old = dir.resolve("tempestwings-profile-" + (slot + 1) + ".properties");
                if (!Files.exists(profileFile(slot)) && Files.exists(old)) {
                    Files.copy(old, profileFile(slot));
                }
            }
        } catch (IOException ignored) {
            // the old file stays where it is; defaults are used
        }
    }

    private static Path profileFile(int slot) {
        return FabricLoader.getInstance().getConfigDir().resolve("tempestclient-profile-" + (slot + 1) + ".properties");
    }

    public static boolean profileExists(int slot) {
        return Files.exists(profileFile(slot));
    }

    public static void saveProfile(int slot) {
        write(profileFile(slot));
    }

    /** Loads a saved profile over the current settings and makes it the active config. */
    public static void loadProfile(int slot) {
        if (profileExists(slot)) {
            read(profileFile(slot));
            save();
        }
    }

    public static boolean isFavourite(WingStyle s) {
        return ("," + favourites + ",").contains("," + s.id + ",");
    }

    public static void toggleFavourite(WingStyle s) {
        List<String> ids = new ArrayList<>(List.of(favourites.split(",")));
        ids.remove("");
        if (!ids.remove(s.id)) {
            ids.add(s.id);
        }
        favourites = String.join(",", ids);
        save();
    }

    public static void load() {
        migrateOldFiles();
        if (!Files.exists(file())) {
            save();
            return;
        }
        read(file());
    }

    private static void read(Path file) {
        Properties p = new Properties();
        try (Reader in = Files.newBufferedReader(file)) {
            p.load(in);
        } catch (IOException | IllegalArgumentException e) {
            // unreadable or hand-damaged file: keep it aside for the user, run on the current values
            try {
                Files.copy(file, file.resolveSibling(file.getFileName() + ".corrupt"), StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException ignored) {
                // nothing more to do
            }
            return;
        }
        language = p.getProperty("language", "").trim();
        Lang.select(language);
        enabled = bool(p, "enabled", true);
        particles = bool(p, "particles", true);
        ring = bool(p, "ring", true);
        secondPair = bool(p, "secondPair", true);
        autoTakeoff = bool(p, "autoTakeoff", true);
        botTier = num(p, "botTier", legacyTier(p), 0, BotCommand.TIERS.size() - 1);
        botReach = num(p, "botReach", -1, -1, 60);
        botReaction = num(p, "botReaction", -1, -1, 20);
        botSpeed = num(p, "botSpeed", -1, -1, 130);
        botMode = num(p, "botMode", 0, 0, BotCommand.MODES.size() - 1);
        botMoves = bool(p, "botMoves", true);
        botGear = num(p, "botGear", 0, 0, BotCommand.GEARS.size() - 1);
        botHealth = num(p, "botHealth", 20, 10, 100);
        myKit = num(p, "myKit", 0, 0, BotCommand.MY_KITS.size() - 1);
        customTotem = num(p, "customTotem", -1, -1, Totems.ALL.size() - 1);
        botAttack = bool(p, "botAttack", true);
        botShield = bool(p, "botShield", true);
        botStrafe = bool(p, "botStrafe", true);
        botCrits = bool(p, "botCrits", true);
        botWtap = bool(p, "botWtap", true);
        botJumpReset = bool(p, "botJumpReset", true);
        botApples = bool(p, "botApples", true);
        botNobodyDies = bool(p, "botNobodyDies", false);
        botResetOnDeath = bool(p, "botResetOnDeath", true);
        reveal = bool(p, "reveal", true);
        sounds = bool(p, "sounds", true);
        soundVolume = flt(p, "soundVolume", 1f, 0f, 1f);
        soundCharge = bool(p, "soundCharge", true);
        soundBurst = bool(p, "soundBurst", true);
        soundFlap = bool(p, "soundFlap", true);
        previewInMenu = bool(p, "previewInMenu", true);
        style = WingStyle.byId(p.getProperty("style", "void"));
        scale = flt(p, "scale", 1.0f, MIN_SCALE, MAX_SCALE);
        flapSpeed = flt(p, "flapSpeed", 1.0f, MIN_FLAP, MAX_FLAP);
        glow = flt(p, "glow", 1.0f, 0f, 1f);

        motionBlur = bool(p, "motionBlur", true);
        lowLag = bool(p, "lowLag", false);
        // older configs: low-lag mode also halved the wing particles
        particlePct = num(p, "particlePct", lowLag ? 50 : 100, 25, 200);
        particleLimit = num(p, "particleLimit", 200, 20, 600);
        blurQuality = num(p, "blurQuality", 1, 0, 2);
        bloomQuality = num(p, "bloomQuality", 1, 0, 2);
        sunQuality = num(p, "sunQuality", 1, 0, 2);
        bloom = bool(p, "bloom", false);
        bloomStrength = flt(p, "bloomStrength", 0.4f, 0f, 1f);
        sunRays = bool(p, "sunRays", false);
        sunRaysStrength = flt(p, "sunRaysStrength", 0.5f, 0f, 1f);
        fullbright = bool(p, "fullbright", false);
        heldPct = num(p, "heldPct", 100, 50, 150);
        heldX = num(p, "heldX", 0, -30, 30);
        heldY = num(p, "heldY", 0, -30, 30);
        heldZ = num(p, "heldZ", 0, -30, 30);
        heldTilt = num(p, "heldTilt", 0, -45, 45);
        swingPct = num(p, "swingPct", 100, 50, 200);
        groundPct = num(p, "groundPct", 100, 50, 200);
        groundLift = num(p, "groundLift", 0, 0, 50);
        glint = bool(p, "glint", true);
        bladeFx = bool(p, "bladeFx", false);
        bladeColor = num(p, "bladeColor", 0, 0, 6);
        rainFx = bool(p, "rainFx", false);
        mistFx = bool(p, "mistFx", false);
        favourites = p.getProperty("favourites", "");
        trainWins = num(p, "trainWins", trainWins, 0, Integer.MAX_VALUE);
        trainLosses = num(p, "trainLosses", trainLosses, 0, Integer.MAX_VALUE);
        drill = num(p, "drill", 0, 0, Drills.NAMES.length - 1);
        for (int i = 0; i < drillLevel.length; i++) {
            drillLevel[i] = num(p, "drillLevel" + i, 0, 0, 2);
        }
        drillSpeed = num(p, "drillSpeed", 100, 60, 140);
        botPersonality = num(p, "botPersonality", 0, 0, 4);
        adaptiveTier = num(p, "adaptiveTier", 3, 0, 9);
        recFps = num(p, "recFps", 30, 10, 60);
        recHeight = num(p, "recHeight", 1, 0, 2);
        recAudio = num(p, "recAudio", 0, 0, 2);
        recAudioDevice = p.getProperty("recAudioDevice", "").trim();
        if (recAudioDevice.length() > 120) {
            recAudioDevice = "";
        }
        recAudioOffset = num(p, "recAudioOffset", 0, -500, 500);
        recBadge = Boolean.parseBoolean(p.getProperty("recBadge", "true"));
        blurStrength = flt(p, "blurStrength", 0.4f, 0f, 1f);
        fireLowerPx = num(p, "fireLowerPx", 0, 0, 16);
        fireSizePct = num(p, "fireSizePct", 100, 40, 100);
        shieldPct = num(p, "shieldPct", 100, 50, 150);
        totemPct = num(p, "totemPct", 100, 50, 150);
        totemPopPct = num(p, "totemPopPct", 100, 30, 150);

        theme = num(p, "theme", Ui.LIQUID_GLASS, 0, 3); // a saved choice is kept
        glassVariant = num(p, "glassVariant", 0, 0, Ui.GLASSES.length - 1);
        glassFinish = num(p, "glassFinish", 0, 0, Ui.FINISHES.length - 1);
        glassBlur = bool(p, "glassBlur", true);
        reducedMotion = bool(p, "reducedMotion", false);
        accent = num(p, "accent", 0, 0, Ui.ACCENTS.length);
        tintOn = bool(p, "tintOn", false);
        bgRgb = UiMath.darkEnough(colour(p, "bgRgb", 0x0B0B0F));
        panelRgb = UiMath.darkEnough(colour(p, "panelRgb", 0x15151C));
        accentRgb = colour(p, "accentRgb", 0xE3263A);
        matId = num(p, "matId", 0, 0, 11);
        matWhere = num(p, "matWhere", 0, 0, 2);
        matIntensity = num(p, "matIntensity", 70, 10, 100);
        matSpeed = num(p, "matSpeed", 100, 0, 200);
        matOpacity = num(p, "matOpacity", 90, 20, 100);
        matScale = num(p, "matScale", 100, 50, 300);
        matDistortion = num(p, "matDistortion", 40, 0, 100);
        matGrain = num(p, "matGrain", 10, 0, 100);
        matDepth = num(p, "matDepth", 40, 0, 100);
        matSpecular = num(p, "matSpecular", 40, 0, 100);
        fxChroma = num(p, "fxChroma", 0, 0, 100);
        fxGlitch = num(p, "fxGlitch", 0, 0, 100);
        fxPixel = num(p, "fxPixel", 0, 0, 100);
        fxRainbow = num(p, "fxRainbow", 0, 0, 100);
        fxWave = num(p, "fxWave", 0, 0, 100);
        fxSpeed = num(p, "fxSpeed", 100, 0, 200);
        outlineAlpha = num(p, "outlineAlpha", 90, 10, 100);
        outlineWidth = num(p, "outlineWidth", 100, 50, 400);
        outlineFill = num(p, "outlineFill", 0, 0, 60);
        auraStyle = num(p, "auraStyle", 0, 0, 4);
        auraSize = num(p, "auraSize", 100, 30, 300);
        auraCount = num(p, "auraCount", 12, 1, 40);
        auraSpeed = num(p, "auraSpeed", 40, 0, 200);
        auraLife = num(p, "auraLife", 30, 5, 80);
        auraSpread = num(p, "auraSpread", 100, 30, 300);
        auraGlow = num(p, "auraGlow", 100, 30, 100);
        matColourOn = bool(p, "matColourOn", false);
        outlineOn = bool(p, "outlineOn", false);
        outlineTwo = bool(p, "outlineTwo", true);
        outlineAnimate = bool(p, "outlineAnimate", false);
        auraOn = bool(p, "auraOn", false);
        matRgb = colour(p, "matRgb", 0x8B7CFF);
        outlineRgb = colour(p, "outlineRgb", 0xE3263A);
        outlineRgb2 = colour(p, "outlineRgb2", 0xFFD166);
        auraRgb = colour(p, "auraRgb", 0x8B7CFF);
        uiScalePct = num(p, "uiScalePct", 100, 75, 150);
        motionPct = num(p, "motionPct", 100, 0, 150);
        blurAmount = num(p, "blurAmount", -1, -1, 10);
        ambient = num(p, "ambient", 0, 0, Looks.AMBIENTS.length - 1);
        guiOpacity = flt(p, "guiOpacity", 0.94f, 0.5f, 1f);
        guiRadius = num(p, "guiRadius", 8, 2, 12);
        textShadow = bool(p, "textShadow", true);
        guiX = num(p, "guiX", -1, -1, 100000);
        guiY = num(p, "guiY", -1, -1, 100000);

        camDistance = flt(p, "camDistance", 5f, 2f, 12f);
        camHeight = flt(p, "camHeight", 1.5f, -4f, 8f);
        camSpeed = flt(p, "camSpeed", 25f, -120f, 120f);
        camEase = num(p, "camEase", 1, 0, 2);
        camBlendSec = flt(p, "camBlendSec", 1f, 0.2f, 4f);
        String seq = p.getProperty("camSequence", CameraPath.DEFAULT_TEXT);
        camSequence = CameraPath.valid(seq) ? seq : CameraPath.DEFAULT_TEXT;
        hitFx = bool(p, "hitFx", false);
        hitStyle = num(p, "hitStyle", 1, 0, 5);
        hitColor = num(p, "hitColor", 0, 0, 6);
        hitAmount = num(p, "hitAmount", 12, 4, 40);
        killFx = bool(p, "killFx", false);
        killStyle = num(p, "killStyle", 5, 0, 5);
        killColor = num(p, "killColor", 3, 0, 6);
        killAmount = num(p, "killAmount", 40, 10, 80);
        jumpFx = bool(p, "jumpFx", false);
        jumpColor = num(p, "jumpColor", 1, 0, 6);
        jumpSize = flt(p, "jumpSize", 1.2f, 0.5f, 3f);
        driftFx = bool(p, "driftFx", false);
        driftColor = num(p, "driftColor", 2, 0, 6);
        driftAmount = num(p, "driftAmount", 3, 1, 8);
        zoomOn = bool(p, "zoomOn", true);
        zoomMode = num(p, "zoomMode", 0, 0, 1);
        zoomFactor = flt(p, "zoomFactor", 4f, 1.5f, 10f);
        zoomSmooth = bool(p, "zoomSmooth", true);
        xhOn = bool(p, "xhOn", false);
        xhStyle = num(p, "xhStyle", 0, 0, 3);
        xhColor = num(p, "xhColor", 5, 0, 6);
        xhSize = num(p, "xhSize", 5, 1, 12);
        xhGap = num(p, "xhGap", 2, 0, 8);
        xhThick = num(p, "xhThick", 1, 1, 4);
        xhOutline = bool(p, "xhOutline", true);
        hideWeather = bool(p, "hideWeather", false);
        timeMode = num(p, "timeMode", 0, 0, 3);
        skyOn = bool(p, "skyOn", false);
        skyHue = num(p, "skyHue", 210, 0, 360);
        skySat = num(p, "skySat", 70, 0, 100);
        skyStrength = num(p, "skyStrength", 100, 0, 100);
        cloudOn = bool(p, "cloudOn", false);
        cloudHue = num(p, "cloudHue", 330, 0, 360);
        cloudSat = num(p, "cloudSat", 40, 0, 100);
        bgPreset = num(p, "bgPreset", 0, 0, 6);
        bgImage = p.getProperty("bgImage", "").trim();
        customWing = FxMath.wingName(p.getProperty("customWing", "").trim()) ? p.getProperty("customWing").trim() : "";
        customFavs = p.getProperty("customFavs", "").trim();
        bgFit = num(p, "bgFit", 0, 0, 2);
        bgDark = flt(p, "bgDark", 0f, 0f, 0.8f);
        winStyle = num(p, "winStyle", 0, 0, 5);
        menuSize = num(p, "menuSize", 1, 0, 2);
        hudScalePct = num(p, "hudScalePct", 100, 50, 200);
        for (int i = 0; i < hudOn.length; i++) {
            hudOn[i] = bool(p, "hudOn" + i, i == 0);
            hudX[i] = num(p, "hudX" + i, i < 9 ? 6 : -1, -1, 10000);
            hudY[i] = num(p, "hudY" + i, i < 9 ? defaultHudY(i) : -1, -1, 10000);
            hudScale[i] = num(p, "hudScale" + i, 100, 50, 300);
            hudLock[i] = bool(p, "hudLock" + i, false);
            hudOrder[i] = num(p, "hudOrder" + i, 0, -1000, 1000);
            hudLook[i] = new HudModel.Look();
            hudLook[i].decode(p.getProperty("hudLook" + i, ""));
        }
        hudRefW = num(p, "hudRefW", 0, 0, 10000);
        hudRefH = num(p, "hudRefH", 0, 0, 10000);
        hudSnap = num(p, "hudSnap", 1, 0, 2);
        hudListMax = num(p, "hudListMax", 12, 3, 30);
        int themes = num(p, "themes", -1, -1, 12);
        if (themes >= 0) {
            userThemes.clear();
            for (int i = 0; i < themes; i++) {
                String name = p.getProperty("theme" + i + ".name", "");
                Looks look = Looks.decode(name, p.getProperty("theme" + i + ".data", ""));
                if (!name.isEmpty() && look != null) {
                    userThemes.add(look);
                }
            }
        }
        int layouts = num(p, "hudLayouts", -1, -1, 16);
        if (layouts >= 0) { // a file without the key (an old profile) keeps the layouts that are there
            hudLayouts.clear();
            for (int i = 0; i < layouts; i++) {
                String name = p.getProperty("hudLayout" + i + ".name", "");
                String data = p.getProperty("hudLayout" + i + ".data", "");
                if (!name.isEmpty() && !data.isEmpty()) {
                    hudLayouts.add(new String[] {name, data});
                }
            }
        }
        ksTheme = num(p, "ksTheme", 1, 0, 6);
        ksKey = num(p, "ksKey", 18, 12, 30);
        ksGap = num(p, "ksGap", 2, 0, 6);
        ksRadius = num(p, "ksRadius", 3, 0, 10);
        ksPanelAlpha = num(p, "ksPanelAlpha", 60, 0, 100);
        ksFont = num(p, "ksFont", 100, 50, 150);
        ksMove = bool(p, "ksMove", true);
        ksMouse = bool(p, "ksMouse", true);
        ksSpace = bool(p, "ksSpace", true);
        ksSprint = bool(p, "ksSprint", true);
        ksAnimate = bool(p, "ksAnimate", true);
        ksBorder = bool(p, "ksBorder", false);
        ksGlow = bool(p, "ksGlow", false);
        ksPanel = colour(p, "ksPanel", 0x0B0B0F);
        ksIdle = colour(p, "ksIdle", 0x20202A);
        ksDown = colour(p, "ksDown", 0xE3263A);
        ksIdleText = colour(p, "ksIdleText", 0xD8D8E0);
        ksDownText = colour(p, "ksDownText", 0xFFFFFF);
        ksBorderRgb = colour(p, "ksBorderRgb", 0xE3263A);
    }

    /** Back to factory settings (the wings stay summoned or not, as they were). */
    public static void reset() {
        language = "";
        Lang.select("");
        enabled = true;
        particles = true;
        ring = true;
        secondPair = true;
        autoTakeoff = true;
        botTier = 1;
        botReach = -1;
        botReaction = -1;
        botSpeed = -1;
        botMode = 0;
        botMoves = true;
        botGear = 0;
        botHealth = 20;
        myKit = 0;
        customTotem = -1;
        botAttack = true;
        botShield = true;
        botStrafe = true;
        botCrits = true;
        botWtap = true;
        botJumpReset = true;
        botApples = true;
        botNobodyDies = false;
        botResetOnDeath = true;
        reveal = true;
        sounds = true;
        soundVolume = 1f;
        soundCharge = true;
        soundBurst = true;
        soundFlap = true;
        previewInMenu = true;
        scale = 1f;
        flapSpeed = 1f;
        glow = 1f;
        style = WingStyle.VOID;
        motionBlur = true;
        lowLag = false;
        bloom = false;
        bloomStrength = 0.4f;
        sunRays = false;
        sunRaysStrength = 0.5f;
        fullbright = false;
        heldPct = 100;
        heldX = 0;
        heldY = 0;
        heldZ = 0;
        heldTilt = 0;
        swingPct = 100;
        groundPct = 100;
        groundLift = 0;
        glint = true;
        bladeFx = false;
        bladeColor = 0;
        rainFx = false;
        mistFx = false;
        favourites = "";
        botPersonality = 0;
        adaptiveTier = 3;
        recFps = 30;
        recHeight = 1;
        recAudio = 0;
        recAudioDevice = "";
        recAudioOffset = 0;
        recBadge = true;
        blurStrength = 0.4f;
        fireLowerPx = 0;
        fireSizePct = 100;
        shieldPct = 100;
        totemPct = 100;
        totemPopPct = 100;
        theme = Ui.LIQUID_GLASS;
        glassVariant = 0;
        glassFinish = 0;
        glassBlur = true;
        reducedMotion = false;
        tintOn = false;
        bgRgb = 0x0B0B0F;
        panelRgb = 0x15151C;
        accentRgb = 0xE3263A;
        matId = 0;
        matWhere = 0;
        matIntensity = 70;
        matSpeed = 100;
        matOpacity = 90;
        matScale = 100;
        matDistortion = 40;
        matGrain = 10;
        matDepth = 40;
        matSpecular = 40;
        fxChroma = 0;
        fxGlitch = 0;
        fxPixel = 0;
        fxRainbow = 0;
        fxWave = 0;
        fxSpeed = 100;
        outlineAlpha = 90;
        outlineWidth = 100;
        outlineFill = 0;
        auraStyle = 0;
        auraSize = 100;
        auraCount = 12;
        auraSpeed = 40;
        auraLife = 30;
        auraSpread = 100;
        auraGlow = 100;
        matColourOn = false;
        outlineOn = false;
        outlineTwo = true;
        outlineAnimate = false;
        auraOn = false;
        matRgb = 0x8B7CFF;
        outlineRgb = 0xE3263A;
        outlineRgb2 = 0xFFD166;
        auraRgb = 0x8B7CFF;
        uiScalePct = 100;
        motionPct = 100;
        blurAmount = -1;
        ambient = 0;
        particlePct = 100;
        drill = 0;
        java.util.Arrays.fill(drillLevel, 0);
        drillSpeed = 100;
        particleLimit = 200;
        blurQuality = bloomQuality = sunQuality = 1;
        accent = 0;
        guiOpacity = 0.94f;
        guiRadius = 8;
        textShadow = true;
        guiX = -1;
        guiY = -1;
        camDistance = 5f;
        camHeight = 1.5f;
        camSpeed = 25f;
        camEase = 1;
        camBlendSec = 1f;
        camSequence = CameraPath.DEFAULT_TEXT;
        hitFx = false;
        hitStyle = 1;
        hitColor = 0;
        hitAmount = 12;
        killFx = false;
        killStyle = 5;
        killColor = 3;
        killAmount = 40;
        jumpFx = false;
        jumpColor = 1;
        jumpSize = 1.2f;
        driftFx = false;
        driftColor = 2;
        driftAmount = 3;
        zoomOn = true;
        zoomMode = 0;
        zoomFactor = 4f;
        zoomSmooth = true;
        xhOn = false;
        xhStyle = 0;
        xhColor = 5;
        xhSize = 5;
        xhGap = 2;
        xhThick = 1;
        xhOutline = true;
        hideWeather = false;
        timeMode = 0;
        skyOn = false;
        skyHue = 210;
        skySat = 70;
        skyStrength = 100;
        cloudOn = false;
        cloudHue = 330;
        cloudSat = 40;
        bgPreset = 0;
        bgImage = "";
        customWing = "";
        customFavs = "";
        bgFit = 0;
        bgDark = 0f;
        winStyle = 0;
        menuSize = 1;
        hudScalePct = 100;
        resetHud();
        hudSnap = 1;
        hudListMax = 12;
        ksTheme = 1;
        ksKey = 18;
        ksGap = 2;
        ksRadius = 3;
        ksPanelAlpha = 60;
        ksFont = 100;
        ksMove = true;
        ksMouse = true;
        ksSpace = true;
        ksSprint = true;
        ksAnimate = true;
        ksBorder = false;
        ksGlow = false;
        ksPanel = 0x0B0B0F;
        ksIdle = 0x20202A;
        ksDown = 0xE3263A;
        ksIdleText = 0xD8D8E0;
        ksDownText = 0xFFFFFF;
        ksBorderRgb = 0xE3263A;
        save();
    }

    /** The old 0..3 difficulty setting, spread over the ten-tier ladder (0, 3, 6, 9). */
    private static int legacyTier(Properties p) {
        int old = num(p, "botLevel", -1, -1, 3);
        return old < 0 ? 1 : Math.min(BotCommand.TIERS.size() - 1, old * 3);
    }

    // slot 6 (WASD keycaps) is 44 high, so slot 7 starts below it
    private static int defaultHudY(int i) {
        return i == 7 ? 138 : i == 8 ? 158 : 6 + 14 * i; // the first nine widgets
    }

    private static boolean bool(Properties p, String key, boolean def) {
        return Boolean.parseBoolean(p.getProperty(key, Boolean.toString(def)));
    }

    private static int num(Properties p, String key, int def, int min, int max) {
        try {
            return Math.max(min, Math.min(max, Integer.parseInt(p.getProperty(key, Integer.toString(def)).trim())));
        } catch (NumberFormatException e) {
            return def;
        }
    }

    /** A colour stored as six hex digits; anything else gives the default. */
    private static int colour(Properties p, String key, int def) {
        String v = p.getProperty(key, "").trim();
        return v.matches("[0-9a-fA-F]{6}") ? Integer.parseInt(v, 16) : def;
    }

    private static float flt(Properties p, String key, float def, float min, float max) {
        try {
            return Math.max(min, Math.min(max, Float.parseFloat(p.getProperty(key, Float.toString(def)).trim())));
        } catch (NumberFormatException e) {
            return def;
        }
    }

    public static void save() {
        write(file());
    }

    private static void write(Path target) {
        Properties p = new Properties();
        p.setProperty("enabled", Boolean.toString(enabled));
        p.setProperty("particles", Boolean.toString(particles));
        p.setProperty("ring", Boolean.toString(ring));
        p.setProperty("secondPair", Boolean.toString(secondPair));
        p.setProperty("autoTakeoff", Boolean.toString(autoTakeoff));
        p.setProperty("botTier", Integer.toString(botTier));
        p.setProperty("botReach", Integer.toString(botReach));
        p.setProperty("botReaction", Integer.toString(botReaction));
        p.setProperty("botSpeed", Integer.toString(botSpeed));
        p.setProperty("botMode", Integer.toString(botMode));
        p.setProperty("botMoves", Boolean.toString(botMoves));
        p.setProperty("botGear", Integer.toString(botGear));
        p.setProperty("botHealth", Integer.toString(botHealth));
        p.setProperty("myKit", Integer.toString(myKit));
        p.setProperty("customTotem", Integer.toString(customTotem));
        p.setProperty("botAttack", Boolean.toString(botAttack));
        p.setProperty("botShield", Boolean.toString(botShield));
        p.setProperty("botStrafe", Boolean.toString(botStrafe));
        p.setProperty("botCrits", Boolean.toString(botCrits));
        p.setProperty("botWtap", Boolean.toString(botWtap));
        p.setProperty("botJumpReset", Boolean.toString(botJumpReset));
        p.setProperty("botApples", Boolean.toString(botApples));
        p.setProperty("botNobodyDies", Boolean.toString(botNobodyDies));
        p.setProperty("botResetOnDeath", Boolean.toString(botResetOnDeath));
        p.setProperty("reveal", Boolean.toString(reveal));
        p.setProperty("sounds", Boolean.toString(sounds));
        p.setProperty("language", language);
        p.setProperty("soundVolume", Float.toString(soundVolume));
        p.setProperty("soundCharge", Boolean.toString(soundCharge));
        p.setProperty("soundBurst", Boolean.toString(soundBurst));
        p.setProperty("soundFlap", Boolean.toString(soundFlap));
        p.setProperty("previewInMenu", Boolean.toString(previewInMenu));
        p.setProperty("style", style.id);
        p.setProperty("scale", Float.toString(scale));
        p.setProperty("flapSpeed", Float.toString(flapSpeed));
        p.setProperty("glow", Float.toString(glow));
        p.setProperty("motionBlur", Boolean.toString(motionBlur));
        p.setProperty("lowLag", Boolean.toString(lowLag));
        p.setProperty("particlePct", Integer.toString(particlePct));
        p.setProperty("particleLimit", Integer.toString(particleLimit));
        p.setProperty("blurQuality", Integer.toString(blurQuality));
        p.setProperty("bloomQuality", Integer.toString(bloomQuality));
        p.setProperty("sunQuality", Integer.toString(sunQuality));
        p.setProperty("bloom", Boolean.toString(bloom));
        p.setProperty("bloomStrength", Float.toString(bloomStrength));
        p.setProperty("sunRays", Boolean.toString(sunRays));
        p.setProperty("sunRaysStrength", Float.toString(sunRaysStrength));
        p.setProperty("fullbright", Boolean.toString(fullbright));
        p.setProperty("heldPct", Integer.toString(heldPct));
        p.setProperty("heldX", Integer.toString(heldX));
        p.setProperty("heldY", Integer.toString(heldY));
        p.setProperty("heldZ", Integer.toString(heldZ));
        p.setProperty("heldTilt", Integer.toString(heldTilt));
        p.setProperty("swingPct", Integer.toString(swingPct));
        p.setProperty("groundPct", Integer.toString(groundPct));
        p.setProperty("groundLift", Integer.toString(groundLift));
        p.setProperty("glint", Boolean.toString(glint));
        p.setProperty("bladeFx", Boolean.toString(bladeFx));
        p.setProperty("bladeColor", Integer.toString(bladeColor));
        p.setProperty("rainFx", Boolean.toString(rainFx));
        p.setProperty("mistFx", Boolean.toString(mistFx));
        p.setProperty("favourites", favourites);
        p.setProperty("trainWins", Integer.toString(trainWins));
        p.setProperty("trainLosses", Integer.toString(trainLosses));
        p.setProperty("drill", Integer.toString(drill));
        for (int i = 0; i < drillLevel.length; i++) {
            p.setProperty("drillLevel" + i, Integer.toString(drillLevel[i]));
        }
        p.setProperty("drillSpeed", Integer.toString(drillSpeed));
        p.setProperty("botPersonality", Integer.toString(botPersonality));
        p.setProperty("adaptiveTier", Integer.toString(adaptiveTier));
        p.setProperty("recFps", Integer.toString(recFps));
        p.setProperty("recHeight", Integer.toString(recHeight));
        p.setProperty("recAudio", Integer.toString(recAudio));
        p.setProperty("recAudioDevice", recAudioDevice);
        p.setProperty("recAudioOffset", Integer.toString(recAudioOffset));
        p.setProperty("recBadge", Boolean.toString(recBadge));
        p.setProperty("blurStrength", Float.toString(blurStrength));
        p.setProperty("fireLowerPx", Integer.toString(fireLowerPx));
        p.setProperty("fireSizePct", Integer.toString(fireSizePct));
        p.setProperty("shieldPct", Integer.toString(shieldPct));
        p.setProperty("totemPct", Integer.toString(totemPct));
        p.setProperty("totemPopPct", Integer.toString(totemPopPct));
        p.setProperty("theme", Integer.toString(theme));
        p.setProperty("glassVariant", Integer.toString(glassVariant));
        p.setProperty("glassFinish", Integer.toString(glassFinish));
        p.setProperty("glassBlur", Boolean.toString(glassBlur));
        p.setProperty("reducedMotion", Boolean.toString(reducedMotion));
        p.setProperty("accent", Integer.toString(accent));
        p.setProperty("tintOn", Boolean.toString(tintOn));
        p.setProperty("bgRgb", String.format("%06X", bgRgb));
        p.setProperty("panelRgb", String.format("%06X", panelRgb));
        p.setProperty("accentRgb", String.format("%06X", accentRgb));
        p.setProperty("matId", Integer.toString(matId));
        p.setProperty("matWhere", Integer.toString(matWhere));
        p.setProperty("matIntensity", Integer.toString(matIntensity));
        p.setProperty("matSpeed", Integer.toString(matSpeed));
        p.setProperty("matOpacity", Integer.toString(matOpacity));
        p.setProperty("matScale", Integer.toString(matScale));
        p.setProperty("matDistortion", Integer.toString(matDistortion));
        p.setProperty("matGrain", Integer.toString(matGrain));
        p.setProperty("matDepth", Integer.toString(matDepth));
        p.setProperty("matSpecular", Integer.toString(matSpecular));
        p.setProperty("fxChroma", Integer.toString(fxChroma));
        p.setProperty("fxGlitch", Integer.toString(fxGlitch));
        p.setProperty("fxPixel", Integer.toString(fxPixel));
        p.setProperty("fxRainbow", Integer.toString(fxRainbow));
        p.setProperty("fxWave", Integer.toString(fxWave));
        p.setProperty("fxSpeed", Integer.toString(fxSpeed));
        p.setProperty("outlineAlpha", Integer.toString(outlineAlpha));
        p.setProperty("outlineWidth", Integer.toString(outlineWidth));
        p.setProperty("outlineFill", Integer.toString(outlineFill));
        p.setProperty("auraStyle", Integer.toString(auraStyle));
        p.setProperty("auraSize", Integer.toString(auraSize));
        p.setProperty("auraCount", Integer.toString(auraCount));
        p.setProperty("auraSpeed", Integer.toString(auraSpeed));
        p.setProperty("auraLife", Integer.toString(auraLife));
        p.setProperty("auraSpread", Integer.toString(auraSpread));
        p.setProperty("auraGlow", Integer.toString(auraGlow));
        p.setProperty("matColourOn", Boolean.toString(matColourOn));
        p.setProperty("outlineOn", Boolean.toString(outlineOn));
        p.setProperty("outlineTwo", Boolean.toString(outlineTwo));
        p.setProperty("outlineAnimate", Boolean.toString(outlineAnimate));
        p.setProperty("auraOn", Boolean.toString(auraOn));
        p.setProperty("matRgb", String.format("%06X", matRgb));
        p.setProperty("outlineRgb", String.format("%06X", outlineRgb));
        p.setProperty("outlineRgb2", String.format("%06X", outlineRgb2));
        p.setProperty("auraRgb", String.format("%06X", auraRgb));
        p.setProperty("uiScalePct", Integer.toString(uiScalePct));
        p.setProperty("motionPct", Integer.toString(motionPct));
        p.setProperty("blurAmount", Integer.toString(blurAmount));
        p.setProperty("ambient", Integer.toString(ambient));
        p.setProperty("guiOpacity", Float.toString(guiOpacity));
        p.setProperty("guiRadius", Integer.toString(guiRadius));
        p.setProperty("textShadow", Boolean.toString(textShadow));
        p.setProperty("guiX", Integer.toString(guiX));
        p.setProperty("guiY", Integer.toString(guiY));
        p.setProperty("camDistance", Float.toString(camDistance));
        p.setProperty("camHeight", Float.toString(camHeight));
        p.setProperty("camSpeed", Float.toString(camSpeed));
        p.setProperty("camEase", Integer.toString(camEase));
        p.setProperty("camBlendSec", Float.toString(camBlendSec));
        p.setProperty("camSequence", camSequence);
        p.setProperty("hitFx", Boolean.toString(hitFx));
        p.setProperty("hitStyle", Integer.toString(hitStyle));
        p.setProperty("hitColor", Integer.toString(hitColor));
        p.setProperty("hitAmount", Integer.toString(hitAmount));
        p.setProperty("killFx", Boolean.toString(killFx));
        p.setProperty("killStyle", Integer.toString(killStyle));
        p.setProperty("killColor", Integer.toString(killColor));
        p.setProperty("killAmount", Integer.toString(killAmount));
        p.setProperty("jumpFx", Boolean.toString(jumpFx));
        p.setProperty("jumpColor", Integer.toString(jumpColor));
        p.setProperty("jumpSize", Float.toString(jumpSize));
        p.setProperty("driftFx", Boolean.toString(driftFx));
        p.setProperty("driftColor", Integer.toString(driftColor));
        p.setProperty("driftAmount", Integer.toString(driftAmount));
        p.setProperty("zoomOn", Boolean.toString(zoomOn));
        p.setProperty("zoomMode", Integer.toString(zoomMode));
        p.setProperty("zoomFactor", Float.toString(zoomFactor));
        p.setProperty("zoomSmooth", Boolean.toString(zoomSmooth));
        p.setProperty("xhOn", Boolean.toString(xhOn));
        p.setProperty("xhStyle", Integer.toString(xhStyle));
        p.setProperty("xhColor", Integer.toString(xhColor));
        p.setProperty("xhSize", Integer.toString(xhSize));
        p.setProperty("xhGap", Integer.toString(xhGap));
        p.setProperty("xhThick", Integer.toString(xhThick));
        p.setProperty("xhOutline", Boolean.toString(xhOutline));
        p.setProperty("hideWeather", Boolean.toString(hideWeather));
        p.setProperty("timeMode", Integer.toString(timeMode));
        p.setProperty("skyOn", Boolean.toString(skyOn));
        p.setProperty("skyHue", Integer.toString(skyHue));
        p.setProperty("skySat", Integer.toString(skySat));
        p.setProperty("skyStrength", Integer.toString(skyStrength));
        p.setProperty("cloudOn", Boolean.toString(cloudOn));
        p.setProperty("cloudHue", Integer.toString(cloudHue));
        p.setProperty("cloudSat", Integer.toString(cloudSat));
        p.setProperty("bgPreset", Integer.toString(bgPreset));
        p.setProperty("bgImage", bgImage);
        p.setProperty("customWing", customWing);
        p.setProperty("customFavs", customFavs);
        p.setProperty("bgFit", Integer.toString(bgFit));
        p.setProperty("bgDark", Float.toString(bgDark));
        p.setProperty("winStyle", Integer.toString(winStyle));
        p.setProperty("menuSize", Integer.toString(menuSize));
        p.setProperty("hudScalePct", Integer.toString(hudScalePct));
        for (int i = 0; i < hudOn.length; i++) {
            p.setProperty("hudOn" + i, Boolean.toString(hudOn[i]));
            p.setProperty("hudX" + i, Integer.toString(hudX[i]));
            p.setProperty("hudY" + i, Integer.toString(hudY[i]));
            p.setProperty("hudScale" + i, Integer.toString(hudScale[i]));
            p.setProperty("hudLock" + i, Boolean.toString(hudLock[i]));
            p.setProperty("hudOrder" + i, Integer.toString(hudOrder[i]));
            p.setProperty("hudLook" + i, hudLook[i].encode());
        }
        p.setProperty("hudRefW", Integer.toString(hudRefW));
        p.setProperty("hudRefH", Integer.toString(hudRefH));
        p.setProperty("hudSnap", Integer.toString(hudSnap));
        p.setProperty("hudListMax", Integer.toString(hudListMax));
        p.setProperty("themes", Integer.toString(userThemes.size()));
        for (int i = 0; i < userThemes.size(); i++) {
            p.setProperty("theme" + i + ".name", userThemes.get(i).name());
            p.setProperty("theme" + i + ".data", userThemes.get(i).encode());
        }
        p.setProperty("hudLayouts", Integer.toString(hudLayouts.size()));
        for (int i = 0; i < hudLayouts.size(); i++) {
            p.setProperty("hudLayout" + i + ".name", hudLayouts.get(i)[0]);
            p.setProperty("hudLayout" + i + ".data", hudLayouts.get(i)[1]);
        }
        p.setProperty("ksTheme", Integer.toString(ksTheme));
        p.setProperty("ksKey", Integer.toString(ksKey));
        p.setProperty("ksGap", Integer.toString(ksGap));
        p.setProperty("ksRadius", Integer.toString(ksRadius));
        p.setProperty("ksPanelAlpha", Integer.toString(ksPanelAlpha));
        p.setProperty("ksFont", Integer.toString(ksFont));
        p.setProperty("ksMove", Boolean.toString(ksMove));
        p.setProperty("ksMouse", Boolean.toString(ksMouse));
        p.setProperty("ksSpace", Boolean.toString(ksSpace));
        p.setProperty("ksSprint", Boolean.toString(ksSprint));
        p.setProperty("ksAnimate", Boolean.toString(ksAnimate));
        p.setProperty("ksBorder", Boolean.toString(ksBorder));
        p.setProperty("ksGlow", Boolean.toString(ksGlow));
        p.setProperty("ksPanel", String.format("%06X", ksPanel));
        p.setProperty("ksIdle", String.format("%06X", ksIdle));
        p.setProperty("ksDown", String.format("%06X", ksDown));
        p.setProperty("ksIdleText", String.format("%06X", ksIdleText));
        p.setProperty("ksDownText", String.format("%06X", ksDownText));
        p.setProperty("ksBorderRgb", String.format("%06X", ksBorderRgb));
        // write next to the file, then swap it in: a crash mid-write must not leave half a config behind
        Path tmp = target.resolveSibling(target.getFileName() + ".tmp");
        try {
            try (Writer out = Files.newBufferedWriter(tmp)) {
                p.store(out, "TEMPEST CLIENT - open the menu with F10 or Right Ctrl (rebind in the Settings page)");
            }
            swap(tmp, target);
        } catch (IOException ignored) {
            // settings just won't persist
        }
    }

    /** Moves tmp over target in one step; falls back to a plain replace where the file system cannot do that. */
    static void swap(Path tmp, Path target) throws IOException {
        try {
            Files.move(tmp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (java.nio.file.AtomicMoveNotSupportedException e) {
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
