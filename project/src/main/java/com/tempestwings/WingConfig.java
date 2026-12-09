package com.tempestwings;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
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
    public static final boolean[] hudOn = new boolean[8];
    public static final int[] hudX = {6, 6, 6, 6, 6, 6, 6, 6};
    public static final int[] hudY = {6, 20, 34, 48, 62, 76, 90, 126};
    /** Size of every HUD box in percent. */
    public static int hudScalePct = 100;

    static {
        hudOn[0] = true;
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
    public static boolean botAttack = true;
    public static boolean botShield = true;
    public static boolean botStrafe = true;
    public static boolean botCrits = true;
    public static boolean botWtap = true;
    public static boolean botJumpReset = true;
    public static boolean botApples = true;
    /** Hits that would end the round leave you on one heart and heal the bot instead. */
    public static boolean botNobodyDies = false;
    /** Start the next round by itself when either side dies. */
    public static boolean botResetOnDeath = true;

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

    // ---- menu look ----
    public static int bgPreset = 0;
    public static float bgDark = 0f;
    public static int winStyle = 0;
    public static int menuSize = 1;

    // ---- interface ----
    public static int theme = 0;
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
        } catch (IOException e) {
            return;
        }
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
        previewInMenu = bool(p, "previewInMenu", true);
        style = WingStyle.byId(p.getProperty("style", "void"));
        scale = flt(p, "scale", 1.0f, MIN_SCALE, MAX_SCALE);
        flapSpeed = flt(p, "flapSpeed", 1.0f, MIN_FLAP, MAX_FLAP);
        glow = flt(p, "glow", 1.0f, 0f, 1f);

        motionBlur = bool(p, "motionBlur", true);
        blurStrength = flt(p, "blurStrength", 0.4f, 0f, 1f);
        fireLowerPx = num(p, "fireLowerPx", 0, 0, 16);
        fireSizePct = num(p, "fireSizePct", 100, 40, 100);
        shieldPct = num(p, "shieldPct", 100, 50, 150);
        totemPct = num(p, "totemPct", 100, 50, 150);
        totemPopPct = num(p, "totemPopPct", 100, 30, 150);

        theme = num(p, "theme", 0, 0, 2);
        accent = num(p, "accent", 0, 0, 7);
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
        bgPreset = num(p, "bgPreset", 0, 0, 5);
        bgDark = flt(p, "bgDark", 0f, 0f, 0.8f);
        winStyle = num(p, "winStyle", 0, 0, 2);
        menuSize = num(p, "menuSize", 1, 0, 2);
        hudScalePct = num(p, "hudScalePct", 100, 50, 200);
        for (int i = 0; i < hudOn.length; i++) {
            hudOn[i] = bool(p, "hudOn" + i, i == 0);
            hudX[i] = num(p, "hudX" + i, 6, 0, 10000);
            hudY[i] = num(p, "hudY" + i, defaultHudY(i), 0, 10000);
        }
    }

    /** Back to factory settings (the wings stay summoned or not, as they were). */
    public static void reset() {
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
        previewInMenu = true;
        scale = 1f;
        flapSpeed = 1f;
        glow = 1f;
        style = WingStyle.VOID;
        motionBlur = true;
        blurStrength = 0.4f;
        fireLowerPx = 0;
        fireSizePct = 100;
        shieldPct = 100;
        totemPct = 100;
        totemPopPct = 100;
        theme = 0;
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
        bgPreset = 0;
        bgDark = 0f;
        winStyle = 0;
        menuSize = 1;
        hudScalePct = 100;
        for (int i = 0; i < hudOn.length; i++) {
            hudOn[i] = i == 0;
            hudX[i] = 6;
            hudY[i] = defaultHudY(i);
        }
        save();
    }

    /** The old 0..3 difficulty setting, spread over the ten-tier ladder (0, 3, 6, 9). */
    private static int legacyTier(Properties p) {
        int old = num(p, "botLevel", -1, -1, 3);
        return old < 0 ? 1 : Math.min(BotCommand.TIERS.size() - 1, old * 3);
    }

    // slot 6 (WASD keycaps) is 34 high, so slot 7 starts below it
    private static int defaultHudY(int i) {
        return i == 7 ? 126 : 6 + 14 * i;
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
        p.setProperty("previewInMenu", Boolean.toString(previewInMenu));
        p.setProperty("style", style.id);
        p.setProperty("scale", Float.toString(scale));
        p.setProperty("flapSpeed", Float.toString(flapSpeed));
        p.setProperty("glow", Float.toString(glow));
        p.setProperty("motionBlur", Boolean.toString(motionBlur));
        p.setProperty("blurStrength", Float.toString(blurStrength));
        p.setProperty("fireLowerPx", Integer.toString(fireLowerPx));
        p.setProperty("fireSizePct", Integer.toString(fireSizePct));
        p.setProperty("shieldPct", Integer.toString(shieldPct));
        p.setProperty("totemPct", Integer.toString(totemPct));
        p.setProperty("totemPopPct", Integer.toString(totemPopPct));
        p.setProperty("theme", Integer.toString(theme));
        p.setProperty("accent", Integer.toString(accent));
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
        p.setProperty("bgPreset", Integer.toString(bgPreset));
        p.setProperty("bgDark", Float.toString(bgDark));
        p.setProperty("winStyle", Integer.toString(winStyle));
        p.setProperty("menuSize", Integer.toString(menuSize));
        p.setProperty("hudScalePct", Integer.toString(hudScalePct));
        for (int i = 0; i < hudOn.length; i++) {
            p.setProperty("hudOn" + i, Boolean.toString(hudOn[i]));
            p.setProperty("hudX" + i, Integer.toString(hudX[i]));
            p.setProperty("hudY" + i, Integer.toString(hudY[i]));
        }
        // write next to the file, then swap it in: a crash mid-write must not leave half a config behind
        Path tmp = target.resolveSibling(target.getFileName() + ".tmp");
        try {
            try (Writer out = Files.newBufferedWriter(tmp)) {
                p.store(out, "TEMPEST CLIENT - open the menu with F10 or Right Ctrl (rebind in the Keybinds page)");
            }
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException ignored) {
            // settings just won't persist
        }
    }
}
