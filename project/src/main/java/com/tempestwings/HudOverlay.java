package com.tempestwings;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;

/**
 * The HUD widgets: text boxes, the WASD and mouse keycaps and the Keystrokes block. Every widget only shows facts
 * about your own game; each has its own place, size, layer and (optionally) look.
 */
public final class HudOverlay {
    private HudOverlay() {}

    public static final String[] NAMES = {"FPS", "Coordinates", "Speed", "Ping", "CPS", "Game time", "WASD keys",
            "Mouse buttons", "Attack/use keys", "Keystrokes", "Module list", "Keybinds", "World time", "Dimension",
            "Session", "Server", "Compass", "Held item", "Hunger", "Status"};
    public static final String[] ABOUT = {"Frames per second", "Your block position", "Horizontal speed",
            "Latency to the server", "Physical mouse clicks per second", "Real clock time", "Movement keys held",
            "Left and right mouse buttons, with their click rate", "Attack and use key presses per second",
            "Your movement keys, buttons, jump and sprint", "The Tempest modules that are on",
            "Tempest's bound keys", "The time of day in this world", "The dimension you are in",
            "How long this session has run", "Server address and players online", "The way you are facing",
            "Item in hand, count and durability", "Your food level", "Recording and Low lag notices"};
    /** The groups of the widget library: each entry is a widget index. */
    static final String[] GROUPS = {"Performance", "World", "Input", "Client", "Player"};
    static final int[][] MEMBERS = {{0, 3}, {1, 2, 5, 12, 13, 15, 16}, {4, 6, 7, 8, 9}, {10, 11, 14, 19}, {17, 18}};

    static final int WASD = 6;
    static final int MOUSE = 7;
    static final int KEYSTROKES = 9;
    static final int MODULE_LIST = 10;

    private static final int BASE_HEIGHT = 14;
    private static final int LINE = 10;
    private static final int WASD_WIDTH = 54;
    private static final int WASD_HEIGHT = 44;
    private static final int MOUSE_WIDTH = 76;
    private static final int MOUSE_HEIGHT = 18;

    // Physical mouse clicks and attack / use key presses are counted apart: a key bound to the keyboard is not a
    // click, and a click while attack is rebound is not an attack. Timestamps (ms) in fixed rings, nothing per frame.
    private static final int LEFT = 0;
    private static final int RIGHT = 1;
    private static final int ATTACK = 2;
    private static final int USE = 3;
    private static final long[][] PRESSES = new long[4][32];
    private static final int[] HEADS = new int[4];
    /** True once the mouse mixin delivered a button; until then (mixin failed to apply) key state is the fallback. */
    private static boolean rawMouse;
    private static final boolean[] MOUSE_HELD = new boolean[2];
    private static boolean attackDown;
    private static boolean useDown;

    /** A physical mouse button going down or up (from the mouse mixin): 0 is left, 1 is right. */
    public static void mouse(int button, boolean down) {
        rawMouse = true;
        if (button != LEFT && button != RIGHT) {
            return;
        }
        MOUSE_HELD[button] = down;
        if (down && MinecraftClient.getInstance().currentScreen == null) {
            record(button);
        }
    }

    /** Every attack key press since start; training counts swings with it. */
    static int attackPresses;

    private static void record(int ring) {
        if (ring == ATTACK && MinecraftClient.getInstance().currentScreen == null) {
            attackPresses++;
        }
        PRESSES[ring][HEADS[ring]++ & 31] = System.currentTimeMillis();
    }

    /**
     * Counts attack / use key presses, however they are bound. Runs every frame: sampling once per tick would cap the
     * reading at 10 per second.
     */
    private static void sampleClicks(MinecraftClient mc) {
        boolean a = mc.options.attackKey.isPressed();
        boolean u = mc.options.useKey.isPressed();
        if (a && !attackDown) {
            record(ATTACK);
            if (!rawMouse && mouseBound(mc.options.attackKey)) {
                record(LEFT);
            }
        }
        if (u && !useDown) {
            record(USE);
            if (!rawMouse && mouseBound(mc.options.useKey)) {
                record(RIGHT);
            }
        }
        attackDown = a;
        useDown = u;
    }

    /** Nothing may look held after a release this game never saw: another window, a screen, leaving a world. */
    private static void dropHeld(MinecraftClient mc) {
        if (mc.player == null || mc.currentScreen != null || !mc.isWindowFocused()) {
            MOUSE_HELD[LEFT] = false;
            MOUSE_HELD[RIGHT] = false;
        }
    }

    private static boolean mouseHeld(MinecraftClient mc, int button) {
        return rawMouse ? MOUSE_HELD[button]
                : (button == LEFT ? mc.options.attackKey : mc.options.useKey).isPressed();
    }

    private static boolean mouseBound(KeyBinding key) {
        return key.getBoundKeyTranslationKey().startsWith("key.mouse");
    }

    private static int rate(int ring) {
        long cutoff = System.currentTimeMillis() - 1000L;
        int n = 0;
        for (long t : PRESSES[ring]) {
            if (t > cutoff) {
                n++;
            }
        }
        return n;
    }

    private static char key(boolean down, char c) {
        return down ? c : '-';
    }

    /** The first line of a widget. */
    public static String text(MinecraftClient mc, int i) {
        return lines(mc, i).get(0);
    }

    /** What a text widget says; never empty. */
    static List<String> lines(MinecraftClient mc, int i) {
        ClientPlayerEntity p = mc.player;
        switch (i) {
            case 0:
                return List.of(mc.getCurrentFps() + " FPS");
            case 1:
                return List.of(p == null ? "X Y Z" : String.format("%d %d %d", (int) Math.floor(p.getX()),
                        (int) Math.floor(p.getY()), (int) Math.floor(p.getZ())));
            case 2:
                return List.of(p == null ? "0.0 b/s"
                        : String.format("%.1f b/s", p.getVelocity().horizontalLength() * 20.0));
            case 3: {
                PlayerListEntry e = p == null || mc.getNetworkHandler() == null ? null
                        : mc.getNetworkHandler().getPlayerListEntry(p.getUuid());
                return List.of((e == null ? 0 : e.getLatency()) + " ms");
            }
            case 4:
                return List.of(rate(LEFT) + " | " + rate(RIGHT) + " CPS");
            case 5:
                return List.of(String.format("%02d:%02d", LocalTime.now().getHour(), LocalTime.now().getMinute()));
            case WASD: {
                var o = mc.options;
                return List.of("" + key(o.forwardKey.isPressed(), 'W') + ' ' + key(o.leftKey.isPressed(), 'A') + ' '
                        + key(o.backKey.isPressed(), 'S') + ' ' + key(o.rightKey.isPressed(), 'D'));
            }
            case MOUSE:
                return List.of((mouseHeld(mc, LEFT) ? "[LMB]" : " LMB ") + ' '
                        + (mouseHeld(mc, RIGHT) ? "[RMB]" : " RMB "));
            case 8:
                return List.of("Attack " + rate(ATTACK) + " | Use " + rate(USE) + " /s");
            case MODULE_LIST: {
                List<String> on = new ArrayList<>();
                for (Modules.Mod m : Modules.ALL) {
                    if (!m.name().startsWith("HUD: ") && m.on().getAsBoolean() && on.size() < WingConfig.hudListMax) {
                        on.add(Lang.tr(m.name()));
                    }
                }
                return on.isEmpty() ? List.of("No modules on") : on;
            }
            case 11: {
                List<String> keys = new ArrayList<>();
                for (KeyBinding k : TempestWingsClient.keys()) {
                    if (!k.isUnbound() && keys.size() < 8) {
                        keys.add(k.getBoundKeyLocalizedText().getString() + "  "
                                + Text.translatable(k.getId()).getString());
                    }
                }
                return keys.isEmpty() ? List.of("No keys bound") : keys;
            }
            case 12: {
                long day = mc.world == null ? 0L : mc.world.getTimeOfDay() % 24000L;
                return List.of(String.format("World %02d:%02d", (day / 1000L + 6L) % 24L, day % 1000L * 60L / 1000L));
            }
            case 13: {
                String path = mc.world == null ? "overworld" : mc.world.getRegistryKey().getValue().getPath();
                String name = path.replace('_', ' ').replace("the ", "");
                return List.of(Character.toUpperCase(name.charAt(0)) + name.substring(1));
            }
            case 14:
                return List.of("Session " + PlayStats.fmt(PlayStats.session()));
            case 15: {
                if (mc.isInSingleplayer() || mc.getCurrentServerEntry() == null) {
                    return List.of("Singleplayer");
                }
                int online = mc.getNetworkHandler() == null ? 0 : mc.getNetworkHandler().getPlayerList().size();
                return List.of(mc.getCurrentServerEntry().address, online + " online");
            }
            case 16: {
                float yaw = p == null ? 0f : ((p.getYaw() % 360f) + 360f) % 360f;
                String[] facing = {"S", "SW", "W", "NW", "N", "NE", "E", "SE"};
                return List.of(facing[Math.round(yaw / 45f) % 8] + "  " + Math.round(yaw) + "\u00B0");
            }
            case 17: {
                ItemStack held = p == null ? ItemStack.EMPTY : p.getMainHandStack();
                if (held.isEmpty()) {
                    return List.of("Empty hand");
                }
                String extra = held.isDamageable()
                        ? (held.getMaxDamage() - held.getDamage()) + " / " + held.getMaxDamage() : "x" + held.getCount();
                return List.of(held.getName().getString(), extra);
            }
            case 18:
                return List.of("Food " + (p == null ? 20 : p.getHungerManager().getFoodLevel()) + " / 20");
            case 19: {
                List<String> notices = new ArrayList<>();
                if (Recorder.recording()) {
                    notices.add("Recording");
                }
                if (WingConfig.lowLag) {
                    notices.add("Low lag mode");
                }
                return notices.isEmpty() ? List.of("No notices") : notices;
            }
            default:
                return List.of(NAMES[i]);
        }
    }

    static float scale(int i) {
        return WingConfig.hudScalePct / 100f * WingConfig.hudScale[i] / 100f;
    }

    private static int baseWidth(MinecraftClient mc, int i) {
        if (i == WASD) {
            return WASD_WIDTH;
        }
        if (i == MOUSE) {
            return MOUSE_WIDTH;
        }
        if (i == KEYSTROKES) {
            return Keystrokes.width();
        }
        int widest = 0;
        for (String line : lines(mc, i)) {
            widest = Math.max(widest, mc.textRenderer.getWidth(line));
        }
        return widest + 10;
    }

    private static int baseHeight(MinecraftClient mc, int i) {
        if (i == WASD) {
            return WASD_HEIGHT;
        }
        if (i == MOUSE) {
            return MOUSE_HEIGHT;
        }
        if (i == KEYSTROKES) {
            return Keystrokes.height();
        }
        return BASE_HEIGHT + (lines(mc, i).size() - 1) * LINE;
    }

    public static int width(MinecraftClient mc, int i) {
        return Math.round(baseWidth(mc, i) * scale(i));
    }

    public static int height(MinecraftClient mc, int i) {
        return Math.round(baseHeight(mc, i) * scale(i));
    }

    public static void render(DrawContext ctx) {
        MinecraftClient mc = MinecraftClient.getInstance();
        dropHeld(mc);
        if (mc.player == null || mc.currentScreen instanceof HudEditScreen) {
            return;
        }
        sampleClicks(mc); // every frame, shown or not: training counts swings from it
        for (int i : drawOrder()) {
            // the notice box has nothing to say most of the time, and then stays away
            if (WingConfig.hudOn[i] && !(i == 19 && !Recorder.recording() && !WingConfig.lowLag)) {
                place(mc, i);
                draw(ctx, mc, i, false);
            }
        }
    }

    /** Widget indices from the bottom layer to the top. */
    static int[] drawOrder() {
        return java.util.stream.IntStream.range(0, NAMES.length).boxed()
                .sorted(java.util.Comparator.comparingInt(i -> WingConfig.hudOrder[i]))
                .mapToInt(Integer::intValue).toArray();
    }

    /** Saved position pulled back on screen (the window or GUI scale may have changed since it was placed). */
    public static int x(MinecraftClient mc, int i) {
        int screen = mc.getWindow().getScaledWidth();
        int w = width(mc, i);
        int at = HudModel.anchored(WingConfig.hudX[i], w, WingConfig.hudRefW, screen);
        return Math.max(0, Math.min(screen - w, at));
    }

    public static int y(MinecraftClient mc, int i) {
        int screen = mc.getWindow().getScaledHeight();
        int h = height(mc, i);
        int at = HudModel.anchored(WingConfig.hudY[i], h, WingConfig.hudRefH, screen);
        return Math.max(0, Math.min(screen - h, at));
    }

    /** Writes every widget's on-screen position back, so that edits start from what is seen. */
    static void bake(MinecraftClient mc) {
        int w = mc.getWindow().getScaledWidth();
        int h = mc.getWindow().getScaledHeight();
        if (WingConfig.hudRefW == w && WingConfig.hudRefH == h) {
            return;
        }
        int[] x = new int[NAMES.length];
        int[] y = new int[NAMES.length];
        for (int i = 0; i < NAMES.length; i++) {
            x[i] = WingConfig.hudX[i] < 0 ? -1 : x(mc, i);
            y[i] = WingConfig.hudX[i] < 0 ? -1 : y(mc, i);
        }
        System.arraycopy(x, 0, WingConfig.hudX, 0, NAMES.length);
        System.arraycopy(y, 0, WingConfig.hudY, 0, NAMES.length);
        WingConfig.hudRefW = w;
        WingConfig.hudRefH = h;
    }

    /** Gives a widget that was never positioned the first spot clear of the ones already on screen. */
    public static void place(MinecraftClient mc, int i) {
        if (WingConfig.hudX[i] >= 0) {
            return;
        }
        bake(mc);
        int screenW = mc.getWindow().getScaledWidth();
        int screenH = mc.getWindow().getScaledHeight();
        int w = width(mc, i);
        int h = height(mc, i);
        for (int x = 6; x + w <= screenW; x += 4) {
            for (int y = 6; y + h <= screenH; y += 4) {
                if (free(mc, i, x, y, w, h)) {
                    WingConfig.hudX[i] = x;
                    WingConfig.hudY[i] = y;
                    return;
                }
            }
        }
        WingConfig.hudX[i] = 6;
        WingConfig.hudY[i] = 6;
    }

    private static boolean free(MinecraftClient mc, int self, int x, int y, int w, int h) {
        for (int k = 0; k < NAMES.length; k++) {
            if (k != self && WingConfig.hudOn[k] && WingConfig.hudX[k] >= 0 && x < x(mc, k) + width(mc, k) + 2
                    && x(mc, k) < x + w + 2 && y < y(mc, k) + height(mc, k) + 2 && y(mc, k) < y + h + 2) {
                return false;
            }
        }
        return true;
    }

    /** Stacked starting layout; wraps to a new column when the screen is too short. */
    public static void resetPositions() {
        MinecraftClient mc = MinecraftClient.getInstance();
        WingConfig.hudRefW = mc.getWindow().getScaledWidth();
        WingConfig.hudRefH = mc.getWindow().getScaledHeight();
        int x = 6;
        int y = 6;
        int column = 0;
        for (int i = 0; i < NAMES.length; i++) {
            if (i >= KEYSTROKES) {
                WingConfig.hudX[i] = WingConfig.hudY[i] = -1; // placed in free space when first shown
                continue;
            }
            if (y + height(mc, i) > mc.getWindow().getScaledHeight()) {
                x += column + 2;
                y = 6;
                column = 0;
            }
            WingConfig.hudX[i] = x;
            WingConfig.hudY[i] = y;
            column = Math.max(column, width(mc, i));
            y += height(mc, i) + 2;
        }
    }

    public static void draw(DrawContext ctx, MinecraftClient mc, int i, boolean highlight) {
        int x = x(mc, i);
        int y = y(mc, i);
        if (highlight) {
            ctx.fill(x - 1, y - 1, x + width(mc, i) + 1, y + height(mc, i) + 1, 0xFFFFFFFF);
        }
        drawAt(ctx, mc, i, x, y, scale(i));
    }

    /** The widget itself at any place and size; the widget library draws its previews with this. */
    static void drawAt(DrawContext ctx, MinecraftClient mc, int i, float x, float y, float scale) {
        var matrices = ctx.getMatrices();
        matrices.pushMatrix();
        matrices.translate(x, y);
        matrices.scale(scale, scale);
        if (i == WASD) {
            drawWasd(ctx, mc);
        } else if (i == MOUSE) {
            drawMouse(ctx, mc);
        } else if (i == KEYSTROKES) {
            Keystrokes.draw(ctx, mc, mouseHeld(mc, LEFT), mouseHeld(mc, RIGHT));
        } else {
            drawBox(ctx, mc, i);
        }
        matrices.popMatrix();
    }

    private static void drawBox(DrawContext ctx, MinecraftClient mc, int i) {
        List<String> lines = lines(mc, i);
        int w = baseWidth(mc, i);
        int h = baseHeight(mc, i);
        HudModel.Look look = WingConfig.hudLook[i];
        int text = look.follow ? 0xFFF2F2F6 : 0xFF000000 | look.text;
        int other = look.follow ? 0xFFF2F2F6 : 0xFF000000 | look.second;
        if (look.follow) {
            Ui.hud(ctx, 0, 0, w, h, 0x99101014);
            ctx.fill(0, 0, 2, h, Ui.accent());
        } else {
            custom(ctx, look, w, h);
            ctx.fill(0, 0, 2, h, 0xFF000000 | look.accent);
        }
        for (int k = 0; k < lines.size(); k++) {
            ctx.drawText(mc.textRenderer, lines.get(k), 6, 3 + k * LINE, k == 0 ? text : other, true);
        }
    }

    /** The background, border and glow of a widget with its own look. */
    private static void custom(DrawContext ctx, HudModel.Look look, int w, int h) {
        if (look.glow) {
            for (int g = 3; g >= 1; g--) {
                Ui.rrect(ctx, -g, -g, w + 2 * g, h + 2 * g, look.radius + g, Ui.alpha(look.accent, 0.08f));
            }
        }
        if (look.bgAlpha > 0) {
            Ui.rrect(ctx, 0, 0, w, h, look.radius, Ui.alpha(look.bg, look.bgAlpha / 100f));
        }
        if (look.border) {
            Ui.outline(ctx, 0, 0, w, h, look.radius, 0xFF000000 | look.accent);
        }
    }

    private static void frame(DrawContext ctx, int i, int w, int h) {
        HudModel.Look look = WingConfig.hudLook[i];
        if (!look.follow) {
            custom(ctx, look, w, h);
            return;
        }
        Ui.hud(ctx, 0, 0, w, h, 0xD20B0B10);
        if (!Ui.glass()) {
            ctx.fill(0, 0, w, 1, 0x664A4A56);
            ctx.fill(0, h - 1, w, h, Ui.accent());
        }
    }

    private static void drawWasd(DrawContext ctx, MinecraftClient mc) {
        frame(ctx, WASD, WASD_WIDTH, WASD_HEIGHT);
        var options = mc.options;
        drawKey(ctx, mc, 20, 3, "W", options.forwardKey.isPressed());
        drawKey(ctx, mc, 3, 18, "A", options.leftKey.isPressed());
        drawKey(ctx, mc, 20, 18, "S", options.backKey.isPressed());
        drawKey(ctx, mc, 37, 18, "D", options.rightKey.isPressed());
        int space = press(4, options.jumpKey.isPressed());
        ctx.fill(3, 35, 51, 41, space);
        ctx.fill(17, 37, 37, 39, 0xFFB9B9C4);
    }

    /** Fill of key {@code n}: lights at once when pressed and fades out quickly. */
    private static final float[] LIT = new float[7];

    private static int press(int n, boolean down) {
        LIT[n] = down ? 1f : LIT[n] * 0.82f;
        return Ui.lerp(0xFF25252F, Ui.accent(), LIT[n]);
    }

    private static void drawKey(DrawContext ctx, MinecraftClient mc, int x, int y, String label, boolean pressed) {
        int n = "WASD".indexOf(label);
        ctx.fill(x, y, x + 14, y + 14, 0xFF484853);
        ctx.fill(x + 1, y + 1, x + 13, y + 13, press(n, pressed));
        int text = pressed ? Ui.onAccent() : 0xFFB9B9C4;
        ctx.drawText(mc.textRenderer, label, x + 7 - mc.textRenderer.getWidth(label) / 2, y + 3, text, false);
    }

    private static void drawMouse(DrawContext ctx, MinecraftClient mc) {
        frame(ctx, MOUSE, MOUSE_WIDTH, MOUSE_HEIGHT);
        drawMouseButton(ctx, mc, 3, 2, "LMB", mouseHeld(mc, LEFT));
        drawMouseButton(ctx, mc, 39, 2, "RMB", mouseHeld(mc, RIGHT));
    }

    private static void drawMouseButton(DrawContext ctx, MinecraftClient mc, int x, int y, String label,
                                        boolean pressed) {
        boolean left = label.equals("LMB");
        ctx.fill(x, y, x + 34, y + 14, 0xFF484853);
        ctx.fill(x + 1, y + 1, x + 33, y + 13, press(left ? 5 : 6, pressed));
        int rate = rate(left ? LEFT : RIGHT);
        String shown = rate > 0 ? label.charAt(0) + " " + rate : label;
        int text = pressed ? Ui.onAccent() : 0xFFB9B9C4;
        ctx.drawText(mc.textRenderer, shown, x + 17 - mc.textRenderer.getWidth(shown) / 2, y + 3, text, false);
    }
}
