package com.tempestwings;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.ToIntFunction;

import org.lwjgl.glfw.GLFW;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.KeyInput;

/**
 * The HUD editor: the real widgets on the real screen. Drag to move, pull the corner to resize, drag over empty
 * space to choose several. The toolbar opens a side panel with the widget library, the chosen widget's settings or
 * saved layouts; the panel reuses the menu's own rows, so it looks and behaves like the menu. Everything works with
 * a finger; a keyboard and a right button add shortcuts.
 */
public class HudEditScreen extends WingsScreen {
    private enum Tab {NONE, ADD, EDIT, LAYOUTS}

    private enum Drag {NONE, MOVE, SIZE, BOX}

    private static final int BUTTON_W = 56;
    private static final int BUTTON_H = 20;
    private static final int BUTTONS = 8;
    private static final int MENU_W = 92;
    private static final int MENU_LINE = 15;
    private static final String[] MENU = {"Hide", "Lock / unlock", "Bring to front", "Send to back", "Copy style",
            "Paste style", "Reset style", "Settings"};
    private static final String[] BUILT_IN = {"Default", "Four corners", "Minimal"};
    /** The last copied look, kept while the game runs. */
    private static HudModel.Look clipboard;

    private final Screen parent;
    private final Set<Integer> selected = new LinkedHashSet<>();
    private final HudModel.History history = new HudModel.History();
    private Tab tab = Tab.NONE;
    private boolean dockLeft;
    private boolean multi;
    private Drag drag = Drag.NONE;
    /** The layout as it was when the pointer went down; one gesture is one undo step. */
    private String before;
    private double startX;
    private double startY;
    private double nowX;
    private double nowY;
    private int lead = -1;
    private final Map<Integer, int[]> starts = new HashMap<>();
    private int startScale;
    private int startWidth;
    private int guideX = -1;
    private int guideY = -1;
    private int barX;
    private int barY;
    private int barColumns = 4;
    private int menuX = -1;
    private int menuY;
    private String toast = "";
    private long toastAt;
    private String armed = "";
    private long armedAt;
    private String rowsFor = "";
    private List<Row> rows = List.of();
    private int revision;

    public HudEditScreen(Screen parent) {
        this.parent = parent;
    }

    private static MinecraftClient mc() {
        return MinecraftClient.getInstance();
    }

    @Override
    boolean scaled() {
        return false; // widget positions are in the game's own coordinates
    }

    @Override
    protected void init() {
        super.init();
        dropDrags();
        for (int i = 0; i < HudOverlay.NAMES.length; i++) {
            if (WingConfig.hudOn[i]) {
                HudOverlay.place(mc(), i);
            }
        }
        HudOverlay.bake(mc());
        revision++;
    }

    @Override
    public void close() {
        mc().setScreen(parent);
    }

    @Override
    void dropDrags() {
        drag = Drag.NONE;
        guideX = guideY = -1;
        super.dropDrags();
    }

    // ---------------------------------------------------------------- panel geometry and chrome

    private int panelWidth() {
        return Math.max(156, Math.min(230, width * 45 / 100));
    }

    @Override
    void layout() {
        pw = panelWidth();
        ph = height - 8;
        px = dockLeft ? 4 : width - pw - 4;
        py = 4;
        railW = 0;
        contentLeft = px + 8;
        contentWidth = pw - 18;
        contentTop = py + headerHeight();
        contentBottom = py + ph - footerHeight();
    }

    @Override
    int headerHeight() {
        return 48;
    }

    @Override
    int footerHeight() {
        return 6;
    }

    @Override
    boolean movable() {
        return false;
    }

    @Override
    int[] column() {
        return new int[] {py + 4, ph - 8};
    }

    @Override
    boolean backdrops() {
        return false;
    }

    @Override
    protected void backdrop(DrawContext ctx, int mouseX, int mouseY, float deltaTicks) {
        ctx.fill(0, 0, width, height, 0x50000000);
    }

    @Override
    void drawChrome(DrawContext ctx, int mx, int my, int[] th, int acc) {
        String title = tab == Tab.ADD ? "WIDGETS" : tab == Tab.EDIT ? "SETTINGS" : "LAYOUTS";
        text(ctx, title, px + 10, py + 9, Ui.accentText());
        boolean over = inside(mx, my, px + pw - 22, py + 4, 18, 18);
        Ui.card(ctx, px + pw - 22, py + 4, 18, 18, 9, over ? 1f : 0f, anim);
        textCenter(ctx, "x", px + pw - 13, py + 9, over ? 0xFFFFFFFF : th[5]);
        if (tab != Tab.EDIT) {
            Ui.card(ctx, px + 8, py + 24, pw - 16, 18, 9, searchFocused ? 1f : 0f, anim);
            String hint = tab == Tab.ADD ? "Search widgets" : "Name for a layout";
            String shown = search.isEmpty() && !searchFocused ? hint : search + (searchFocused
                    && System.currentTimeMillis() / 500L % 2L == 0L ? "_" : "");
            text(ctx, Ui.fit(textRenderer, shown, pw - 30), px + 15, py + 29, search.isEmpty() ? th[5] : th[4]);
        } else {
            String note = selected.size() > 1 ? selected.size() + " chosen: changes apply to all" : "Undo covers place, size and style";
            text(ctx, Ui.fit(textRenderer, note, pw - 20), px + 10, py + 28, th[5]);
        }
    }

    @Override
    boolean chromeClicked(double mx, double my, int button) {
        if (inside(mx, my, px + pw - 22, py + 4, 18, 18)) {
            show(Tab.NONE);
            return true;
        }
        searchFocused = tab != Tab.EDIT && inside(mx, my, px + 8, py + 24, pw - 16, 18);
        return searchFocused;
    }

    /** Opens a panel (or closes it), on the side away from what is chosen. */
    private void show(Tab next) {
        tab = next;
        open = null;
        search = "";
        searchFocused = false;
        scroll = scrollTarget = fling = 0f;
        if (next != Tab.NONE && !selected.isEmpty()) {
            int i = selected.iterator().next();
            dockLeft = HudOverlay.x(mc(), i) + HudOverlay.width(mc(), i) / 2 > width / 2;
        }
    }

    // ---------------------------------------------------------------- toolbar

    private int barWidth() {
        return barColumns * (BUTTON_W + 2) - 2;
    }

    private int barHeight() {
        return (BUTTONS + barColumns - 1) / barColumns * (BUTTON_H + 2) - 2;
    }

    private int[] buttonBox(int i) {
        return new int[] {barX + i % barColumns * (BUTTON_W + 2), barY + i / barColumns * (BUTTON_H + 2), BUTTON_W,
                BUTTON_H};
    }

    /** The toolbar button under the point, or -1. */
    private int button(double mx, double my) {
        for (int i = 0; i < BUTTONS; i++) {
            int[] b = buttonBox(i);
            if (Ui.inside(mx, my, b[0], b[1], b[2], b[3])) {
                return i;
            }
        }
        return -1;
    }

    /** A box must never end up out of reach under the toolbar, so the toolbar moves out of the way. */
    private void placeBar() {
        if (drag != Drag.NONE) {
            return; // it must not jump while something is in the hand
        }
        int left = tab != Tab.NONE && dockLeft ? panelWidth() + 8 : 0;
        int right = tab != Tab.NONE && !dockLeft ? width - panelWidth() - 8 : width;
        barColumns = right - left >= 4 * (BUTTON_W + 2) ? 4 : 2;
        barX = Math.max(0, (left + right - barWidth()) / 2);
        int tall = barHeight();
        int[] spots = {height / 2 - tall / 2, height / 4 - tall / 2, height * 3 / 4 - tall / 2, 2, height - tall - 2};
        for (int y : spots) {
            barY = y;
            if (!covered()) {
                return;
            }
        }
        barY = spots[0];
    }

    private boolean covered() {
        for (int i = 0; i < HudOverlay.NAMES.length; i++) {
            if (WingConfig.hudOn[i] && overlaps(i, barX, barY, barWidth(), barHeight())) {
                return true;
            }
        }
        return false;
    }

    private static boolean overlaps(int i, int x, int y, int w, int h) {
        int ix = HudOverlay.x(mc(), i);
        int iy = HudOverlay.y(mc(), i);
        return ix < x + w && ix + HudOverlay.width(mc(), i) > x && iy < y + h && iy + HudOverlay.height(mc(), i) > y;
    }

    private String label(int i) {
        return switch (i) {
            case 0 -> "Add";
            case 1 -> "Edit";
            case 2 -> "Layouts";
            case 3 -> "Done";
            case 4 -> "Undo";
            case 5 -> "Redo";
            case 6 -> WingConfig.hudSnap == 0 ? "Snap off" : WingConfig.hudSnap == 1 ? "Guides" : "Grid";
            default -> multi ? "Multi: on" : "Multi";
        };
    }

    private void pressButton(int i) {
        switch (i) {
            case 0 -> show(tab == Tab.ADD ? Tab.NONE : Tab.ADD);
            case 1 -> show(tab == Tab.EDIT ? Tab.NONE : Tab.EDIT);
            case 2 -> show(tab == Tab.LAYOUTS ? Tab.NONE : Tab.LAYOUTS);
            case 3 -> close();
            case 4 -> step(true);
            case 5 -> step(false);
            case 6 -> {
                WingConfig.hudSnap = (WingConfig.hudSnap + 1) % 3;
                WingConfig.save();
            }
            default -> multi = !multi;
        }
    }

    // ---------------------------------------------------------------- drawing

    @Override
    protected void draw(DrawContext ctx, int mouseX, int mouseY, float deltaTicks) {
        int acc = Ui.accent();
        for (int i = 0; i < HudOverlay.NAMES.length; i++) {
            if (WingConfig.hudOn[i]) {
                HudOverlay.place(mc(), i);
            }
        }
        if (drag == Drag.MOVE && WingConfig.hudSnap == 2) {
            for (int x = 8; x < width; x += 8) {
                ctx.fill(x, 0, x + 1, height, 0x18FFFFFF);
            }
            for (int y = 8; y < height; y += 8) {
                ctx.fill(0, y, width, y + 1, 0x18FFFFFF);
            }
        }
        for (int i : HudOverlay.drawOrder()) {
            if (!WingConfig.hudOn[i] && !selected.contains(i)) {
                continue;
            }
            HudOverlay.draw(ctx, mc(), i, false);
            int x = HudOverlay.x(mc(), i);
            int y = HudOverlay.y(mc(), i);
            int w = HudOverlay.width(mc(), i);
            int h = HudOverlay.height(mc(), i);
            if (!WingConfig.hudOn[i]) {
                ctx.fill(x, y, x + w, y + h, 0xC0070709);
            }
            boolean chosen = selected.contains(i);
            Ui.outline(ctx, x - 1, y - 1, w + 2, h + 2, 2, chosen ? acc : 0x40FFFFFF);
            if (chosen && selected.size() == 1 && !WingConfig.hudLock[i]) {
                ctx.fill(x + w - 3, y + h - 3, x + w + 4, y + h + 4, 0xFFFFFFFF);
                ctx.fill(x + w - 2, y + h - 2, x + w + 3, y + h + 3, acc);
            }
        }
        if (guideX >= 0) {
            ctx.fill(guideX, 0, guideX + 1, height, Ui.alpha(acc, 0.8f));
        }
        if (guideY >= 0) {
            ctx.fill(0, guideY, width, guideY + 1, Ui.alpha(acc, 0.8f));
        }
        if (drag == Drag.BOX) {
            int[] r = marquee();
            ctx.fill(r[0], r[1], r[0] + r[2], r[1] + r[3], Ui.alpha(acc, 0.18f));
            Ui.outline(ctx, r[0], r[1], r[2], r[3], 0, acc);
        }

        ctx.createNewRootLayer(); // the toolbar and panel lie over every widget, text included
        placeBar();
        for (int i = 0; i < BUTTONS; i++) {
            int[] b = buttonBox(i);
            boolean off = i == 4 && !history.canUndo() || i == 5 && !history.canRedo();
            if (off) {
                Ui.buttonOff(ctx, textRenderer, label(i), b[0], b[1], b[2]);
            } else {
                Ui.button(ctx, textRenderer, label(i), b[0], b[1], b[2], button(mouseX, mouseY) == i, false);
            }
        }

        if (tab != Tab.NONE) {
            super.draw(ctx, mouseX, mouseY, deltaTicks);
        } else if (drag == Drag.NONE && menuX < 0) {
            int hover = at(mouseX, mouseY);
            if (hover >= 0) {
                tag(ctx, HudOverlay.NAMES[hover] + (WingConfig.hudLock[hover] ? " (locked)" : ""), mouseX + 10,
                        mouseY + 12);
            }
        }
        if (menuX >= 0) {
            ctx.createNewRootLayer();
            Ui.rrect(ctx, menuX, menuY, MENU_W, MENU.length * MENU_LINE + 4, 4, 0xF2101014);
            for (int i = 0; i < MENU.length; i++) {
                if (Ui.inside(mouseX, mouseY, menuX, menuY + 2 + i * MENU_LINE, MENU_W, MENU_LINE)) {
                    ctx.fill(menuX + 2, menuY + 2 + i * MENU_LINE, menuX + MENU_W - 2, menuY + 2 + (i + 1) * MENU_LINE,
                            Ui.alpha(acc, 0.5f));
                }
                Ui.text(ctx, textRenderer, MENU[i], menuX + 8, menuY + 5 + i * MENU_LINE, 0xFFF2F2F6);
            }
        }
        if (System.currentTimeMillis() - toastAt < 1800L) {
            tag(ctx, toast, width / 2 - (textRenderer.getWidth(toast) + 16) / 2, height - 24);
        }
    }

    private void tag(DrawContext ctx, String label, int x, int y) {
        int w = textRenderer.getWidth(label) + 16;
        x = Math.max(0, Math.min(width - w, x));
        y = Math.max(0, Math.min(height - 18, y));
        Ui.rrect(ctx, x, y, w, 18, 3, 0xF2101014);
        ctx.fill(x, y, x + 2, y + 18, Ui.accent());
        Ui.text(ctx, textRenderer, label, x + 8, y + 5, 0xFFF2F2F6);
    }

    private void say(String message) {
        toast = message;
        toastAt = System.currentTimeMillis();
    }

    // ---------------------------------------------------------------- pointer

    /** The topmost shown (or chosen) widget under the point, or -1. */
    private int at(double mx, double my) {
        int[] order = HudOverlay.drawOrder();
        for (int k = order.length - 1; k >= 0; k--) {
            int i = order[k];
            if ((WingConfig.hudOn[i] || selected.contains(i))
                    && Ui.inside(mx, my, HudOverlay.x(mc(), i), HudOverlay.y(mc(), i), HudOverlay.width(mc(), i),
                            HudOverlay.height(mc(), i))) {
                return i;
            }
        }
        return -1;
    }

    private boolean onPanel(double mx, double my) {
        return tab != Tab.NONE && (open != null || Ui.inside(mx, my, px, py, pw, ph));
    }

    private static String snapshot() {
        return WingConfig.hudLayout().encode();
    }

    /** Ends an edit that started at {@code was}: it becomes one undo step if anything changed. */
    private void commit(String was) {
        if (was != null && !was.equals(snapshot())) {
            history.push(was);
            before = null; // the same change must not be recorded a second time on release
            WingConfig.save();
        }
    }

    private void edit(Runnable change) {
        String was = snapshot();
        change.run();
        commit(was);
    }

    private void step(boolean back) {
        String now = snapshot();
        String then = back ? history.undo(now) : history.redo(now);
        if (!then.equals(now)) {
            WingConfig.hudLayout().decode(then);
            revision++;
            WingConfig.save();
        }
    }

    @Override
    protected boolean clicked(Click click, boolean doubled) {
        double mx = click.x();
        double my = click.y();
        dropDrags(); // a release can be lost (cancelled touch): no drag outlives the next press
        before = null;
        if (menuX >= 0) {
            int item = (int) Math.floor((my - menuY - 2) / MENU_LINE);
            boolean on = mx >= menuX && mx < menuX + MENU_W && item >= 0 && item < MENU.length;
            menuX = -1;
            if (on) {
                choose(item);
            }
            return true;
        }
        layout();
        if (open == null) {
            int b = button(mx, my);
            if (b >= 0) {
                pressButton(b);
                return true;
            }
        }
        before = snapshot(); // toolbar and menu actions above record their own step
        if (onPanel(mx, my)) {
            return super.clicked(click, doubled);
        }
        searchFocused = false;
        startX = nowX = mx;
        startY = nowY = my;
        if (selected.size() == 1 && click.button() == 0) {
            int i = selected.iterator().next();
            int cornerX = HudOverlay.x(mc(), i) + HudOverlay.width(mc(), i);
            int cornerY = HudOverlay.y(mc(), i) + HudOverlay.height(mc(), i);
            if (!WingConfig.hudLock[i] && Ui.inside(mx, my, cornerX - 5, cornerY - 5, 12, 12)) {
                drag = Drag.SIZE;
                lead = i;
                startScale = WingConfig.hudScale[i];
                startWidth = Math.max(1, HudOverlay.width(mc(), i));
                return true;
            }
        }
        int i = at(mx, my);
        boolean adding = multi || click.hasShift();
        if (click.button() == 1) {
            if (i >= 0) {
                if (!selected.contains(i)) {
                    selected.clear();
                    selected.add(i);
                    revision++;
                }
                menuX = (int) Math.min(mx, width - MENU_W);
                menuY = (int) Math.min(my, height - MENU.length * MENU_LINE - 4);
            }
            return true;
        }
        if (i < 0) {
            if (!adding) {
                selected.clear();
            }
            drag = Drag.BOX;
            return true;
        }
        if (adding && selected.contains(i)) {
            selected.remove(i);
            return true;
        }
        if (!adding && !selected.contains(i)) {
            selected.clear();
        }
        selected.add(i);
        lead = i;
        starts.clear();
        for (int k : selected) {
            if (!WingConfig.hudLock[k]) {
                starts.put(k, new int[] {HudOverlay.x(mc(), k), HudOverlay.y(mc(), k)});
            }
        }
        drag = starts.containsKey(i) ? Drag.MOVE : Drag.NONE;
        return true;
    }

    private int[] marquee() {
        return new int[] {(int) Math.min(startX, nowX), (int) Math.min(startY, nowY), (int) Math.abs(nowX - startX),
                (int) Math.abs(nowY - startY)};
    }

    @Override
    protected boolean dragged(Click click, double offsetX, double offsetY) {
        nowX = click.x();
        nowY = click.y();
        switch (drag) {
            case MOVE -> moveTo((int) Math.round(nowX - startX), (int) Math.round(nowY - startY));
            case SIZE -> {
                float wanted = startScale * (float) (startWidth + nowX - startX) / startWidth;
                WingConfig.hudScale[lead] = HudModel.clamp(Math.round(wanted / 5f) * 5, 50, 300);
            }
            case BOX -> {
            }
            default -> {
                return tab != Tab.NONE && super.dragged(click, offsetX, offsetY);
            }
        }
        return true;
    }

    /** Moves the chosen widgets by the pointer's travel; the one under the finger does the snapping. */
    private void moveTo(int dx, int dy) {
        int[] home = starts.get(lead);
        int w = HudOverlay.width(mc(), lead);
        int h = HudOverlay.height(mc(), lead);
        int x = home[0] + dx;
        int y = home[1] + dy;
        guideX = guideY = -1;
        if (WingConfig.hudSnap > 0) {
            List<int[]> others = new ArrayList<>();
            for (int i = 0; i < HudOverlay.NAMES.length; i++) {
                if (WingConfig.hudOn[i] && !starts.containsKey(i)) {
                    others.add(new int[] {HudOverlay.x(mc(), i), HudOverlay.y(mc(), i), HudOverlay.width(mc(), i),
                            HudOverlay.height(mc(), i)});
                }
            }
            int[][] rest = others.toArray(new int[0][]);
            int grid = WingConfig.hudSnap == 2 ? 8 : 0;
            int[] across = HudModel.snap(x, w, rest, 0, width, grid, 4);
            int[] down = HudModel.snap(y, h, rest, 1, height, grid, 4);
            x = across[0];
            y = down[0];
            guideX = across[1] >= width ? width - 1 : across[1];
            guideY = down[1] >= height ? height - 1 : down[1];
        }
        int realX = x - home[0];
        int realY = y - home[1];
        for (Map.Entry<Integer, int[]> e : starts.entrySet()) {
            put(e.getKey(), e.getValue()[0] + realX, e.getValue()[1] + realY);
        }
    }

    /** Places a widget, kept on screen. */
    private void put(int i, int x, int y) {
        WingConfig.hudX[i] = HudModel.clamp(x, 0, Math.max(0, width - HudOverlay.width(mc(), i)));
        WingConfig.hudY[i] = HudModel.clamp(y, 0, Math.max(0, height - HudOverlay.height(mc(), i)));
    }

    @Override
    protected boolean released(Click click) {
        boolean took = false;
        if (drag == Drag.BOX) {
            int[] r = marquee();
            for (int i = 0; i < HudOverlay.NAMES.length; i++) {
                if (WingConfig.hudOn[i] && r[2] + r[3] > 4 && overlaps(i, r[0], r[1], r[2], r[3])) {
                    selected.add(i);
                }
            }
            revision++;
            took = true;
        } else if (drag != Drag.NONE) {
            revision++;
            took = true;
        }
        drag = Drag.NONE;
        guideX = guideY = -1;
        if (tab != Tab.NONE && !took) {
            took = super.released(click);
        }
        commit(before);
        before = null;
        return took;
    }

    @Override
    protected boolean wheel(double mouseX, double mouseY, double horizontal, double vertical) {
        if (onPanel(mouseX, mouseY)) {
            String was = snapshot();
            boolean used = super.wheel(mouseX, mouseY, horizontal, vertical);
            commit(was);
            return used;
        }
        if (vertical == 0) {
            return false;
        }
        int by = vertical > 0 ? 10 : -10;
        edit(() -> {
            if (selected.isEmpty()) {
                WingConfig.hudScalePct = HudModel.clamp(WingConfig.hudScalePct + by, 50, 200);
                WingConfig.save();
            } else {
                for (int i : selected) {
                    WingConfig.hudScale[i] = HudModel.clamp(WingConfig.hudScale[i] + by, 50, 300);
                }
            }
        });
        return true;
    }

    // ---------------------------------------------------------------- keys

    @Override
    public boolean keyPressed(KeyInput input) {
        if (searchFocused || open != null) {
            return super.keyPressed(input);
        }
        int key = input.key();
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            if (menuX >= 0) {
                menuX = -1;
            } else if (tab != Tab.NONE) {
                show(Tab.NONE);
            } else {
                close();
            }
            return true;
        }
        if (input.hasCtrlOrCmd()) {
            if (key == GLFW.GLFW_KEY_Z) {
                step(!input.hasShift());
                return true;
            }
            if (key == GLFW.GLFW_KEY_Y) {
                step(false);
                return true;
            }
            if (key == GLFW.GLFW_KEY_C) {
                choose(4);
                return true;
            }
            if (key == GLFW.GLFW_KEY_V) {
                choose(5);
                return true;
            }
        }
        int dx = key == GLFW.GLFW_KEY_LEFT ? -1 : key == GLFW.GLFW_KEY_RIGHT ? 1 : 0;
        int dy = key == GLFW.GLFW_KEY_UP ? -1 : key == GLFW.GLFW_KEY_DOWN ? 1 : 0;
        if ((dx != 0 || dy != 0) && !selected.isEmpty()) {
            int far = input.hasShift() ? 10 : 1;
            edit(() -> {
                for (int i : selected) {
                    if (!WingConfig.hudLock[i]) {
                        put(i, HudOverlay.x(mc(), i) + dx * far, HudOverlay.y(mc(), i) + dy * far);
                    }
                }
            });
            return true;
        }
        if ((key == GLFW.GLFW_KEY_DELETE || key == GLFW.GLFW_KEY_BACKSPACE) && !selected.isEmpty()) {
            choose(0);
            return true;
        }
        return super.keyPressed(input);
    }

    // ---------------------------------------------------------------- actions on the chosen widgets

    /** One line of the right-click menu; the keys and the panel use the same actions. */
    private void choose(int item) {
        if (item == 7) {
            show(Tab.EDIT);
            return;
        }
        if (selected.isEmpty()) {
            return;
        }
        int first = selected.iterator().next();
        if (item == 4) {
            clipboard = new HudModel.Look();
            clipboard.copy(WingConfig.hudLook[first]);
            say("Style copied");
            return;
        }
        if (item == 5 && clipboard == null) {
            say("Copy a style first");
            return;
        }
        edit(() -> {
            boolean lock = !WingConfig.hudLock[first];
            int top = 0;
            int bottom = 0;
            for (int order : WingConfig.hudOrder) {
                top = Math.max(top, order);
                bottom = Math.min(bottom, order);
            }
            for (int i : selected) {
                switch (item) {
                    case 0 -> WingConfig.hudOn[i] = false;
                    case 1 -> WingConfig.hudLock[i] = lock;
                    case 2 -> WingConfig.hudOrder[i] = Math.min(1000, top + 1);
                    case 3 -> WingConfig.hudOrder[i] = Math.max(-1000, bottom - 1);
                    case 5 -> WingConfig.hudLook[i].copy(clipboard);
                    default -> {
                        WingConfig.hudLook[i].copy(new HudModel.Look());
                        WingConfig.hudScale[i] = 100;
                    }
                }
            }
        });
        if (item == 0) {
            selected.clear();
        }
        revision++;
    }

    private int[][] boxes() {
        List<int[]> out = new ArrayList<>();
        for (int i : selected) {
            out.add(new int[] {HudOverlay.x(mc(), i), HudOverlay.y(mc(), i), HudOverlay.width(mc(), i),
                    HudOverlay.height(mc(), i)});
        }
        return out.toArray(new int[0][]);
    }

    private void write(int[][] boxes) {
        int k = 0;
        for (int i : selected) {
            if (!WingConfig.hudLock[i]) {
                put(i, boxes[k][0], boxes[k][1]);
            }
            k++;
        }
    }

    /** One widget lines up against the screen, several against each other. */
    private void align(int mode) {
        int[][] boxes = boxes();
        HudModel.align(boxes, mode, boxes.length > 1 ? HudModel.bounds(boxes) : new int[] {0, 0, width, height});
        write(boxes);
    }

    private void spread(boolean across) {
        if (selected.size() < 3) {
            say("Choose three or more to space out");
            return;
        }
        int[][] boxes = boxes();
        HudModel.distribute(boxes, across);
        write(boxes);
    }

    // ---------------------------------------------------------------- panel rows

    @Override
    List<Row> visibleRows() {
        StringBuilder key = new StringBuilder().append(tab).append(selected).append(revision).append(search);
        for (int i : selected) {
            key.append(WingConfig.hudLook[i].follow);
        }
        key.append(WingConfig.ksTheme);
        if (!armed.isEmpty() && System.currentTimeMillis() - armedAt > 3000L) {
            armed = "";
        }
        key.append(armed);
        if (!rowsFor.contentEquals(key)) {
            rowsFor = key.toString();
            rows = tab == Tab.ADD ? library() : tab == Tab.EDIT ? inspector() : layouts();
        }
        return rows;
    }

    private List<Row> library() {
        List<Row> out = new ArrayList<>();
        String wanted = search.trim().toLowerCase(Locale.ROOT);
        for (int g = 0; g < HudOverlay.GROUPS.length; g++) {
            boolean headed = false;
            for (int i : HudOverlay.MEMBERS[g]) {
                if (!(HudOverlay.NAMES[i] + " " + HudOverlay.ABOUT[i]).toLowerCase(Locale.ROOT).contains(wanted)) {
                    continue;
                }
                if (!headed) {
                    out.add(new Section(HudOverlay.GROUPS[g]));
                    headed = true;
                }
                int n = i;
                out.add(new Canvas(HudOverlay.NAMES[i], 50, (ctx, p, mx, my) -> card(ctx, p, n),
                        (mx, my, p) -> pressCard(mx, p, n)));
            }
        }
        if (out.isEmpty()) {
            out.add(new Note("No widget matches."));
        }
        return out;
    }

    private void card(DrawContext ctx, Placed p, int i) {
        boolean on = WingConfig.hudOn[i];
        Ui.card(ctx, p.x() + 2, p.y() + 2, p.w() - 4, p.h() - 4, 6, selected.contains(i) ? 1f : 0f, anim);
        text(ctx, Ui.fit(textRenderer, HudOverlay.NAMES[i], p.w() - 60), p.x() + 8, p.y() + 7, Ui.theme()[4]);
        float own = HudOverlay.scale(i);
        float w = Math.max(1f, HudOverlay.width(mc(), i) / own);
        float h = Math.max(1f, HudOverlay.height(mc(), i) / own);
        float fit = Math.min(1f, Math.min((p.w() - 62) / w, 26f / h));
        HudOverlay.drawAt(ctx, mc(), i, p.x() + 8, p.y() + 18, fit);
        Ui.button(ctx, textRenderer, on ? "Remove" : "Add", p.x() + p.w() - 50, p.y() + 15, 44, false, on);
    }

    private void pressCard(double mx, Placed p, int i) {
        boolean button = mx >= p.x() + p.w() - 50;
        if (button && WingConfig.hudOn[i]) {
            WingConfig.hudOn[i] = false;
            selected.remove(i);
        } else {
            WingConfig.hudOn[i] = true;
            HudOverlay.place(mc(), i);
            selected.clear();
            selected.add(i);
            if (!button) {
                show(Tab.EDIT);
            }
        }
        revision++;
    }

    /** A block of buttons, two to a line. */
    private Canvas buttons(String title, String[] labels, IntConsumer press) {
        int lines = (labels.length + 1) / 2;
        return new Canvas(title, lines * 24, (ctx, p, mx, my) -> {
            for (int i = 0; i < labels.length; i++) {
                int w = (p.w() - 6) / 2;
                int x = p.x() + 2 + i % 2 * (w + 2);
                int y = p.y() + 2 + i / 2 * 24;
                Ui.button(ctx, textRenderer, labels[i], x, y, w, Ui.inside(mx, my, x, y, w, 20), true);
            }
        }, (mx, my, p) -> {
            int w = (p.w() - 6) / 2;
            int i = (int) ((my - p.y()) / 24) * 2 + (mx >= p.x() + 2 + w + 1 ? 1 : 0);
            if (i >= 0 && i < labels.length) {
                press.accept(i);
                revision++;
            }
        });
    }

    private Toggle toggle(String title, ToIntFunction<Integer> get, java.util.function.ObjIntConsumer<Boolean> set) {
        int first = selected.iterator().next();
        return new Toggle(title, () -> get.applyAsInt(first) != 0, v -> {
            for (int i : selected) {
                set.accept(v, i);
            }
        });
    }

    private Slider number(String title, int min, int max, int step, java.util.function.IntSupplier get,
            IntConsumer set, String unit) {
        return new Slider(title, min, max, step, () -> get.getAsInt(), v -> set.accept(Math.round(v)),
                v -> Math.round(v) + unit);
    }

    private ColorRow colour(String title, ToIntFunction<HudModel.Look> get,
            java.util.function.ObjIntConsumer<HudModel.Look> set) {
        int first = selected.iterator().next();
        return new ColorRow(title, () -> get.applyAsInt(WingConfig.hudLook[first]), v -> {
            for (int i : selected) {
                set.accept(WingConfig.hudLook[i], v);
            }
        });
    }

    private void each(Consumer<HudModel.Look> change) {
        for (int i : selected) {
            change.accept(WingConfig.hudLook[i]);
        }
    }

    private static Toggle flag(String title, BooleanSupplier get, Consumer<Boolean> set) {
        return new Toggle(title, get, set);
    }

    private List<Row> inspector() {
        List<Row> out = new ArrayList<>();
        if (selected.isEmpty()) {
            out.add(new Note("Tap a widget on the screen, or drag a box over several."));
            return out;
        }
        int first = selected.iterator().next();
        boolean one = selected.size() == 1;
        out.add(new Section(one ? HudOverlay.NAMES[first] : selected.size() + " widgets"));
        out.add(toggle("Visible", i -> WingConfig.hudOn[i] ? 1 : 0, (v, i) -> WingConfig.hudOn[i] = v));
        out.add(toggle("Locked in place", i -> WingConfig.hudLock[i] ? 1 : 0, (v, i) -> WingConfig.hudLock[i] = v));
        out.add(number("Size", 50, 300, 5, () -> WingConfig.hudScale[first], v -> {
            for (int i : selected) {
                WingConfig.hudScale[i] = v;
            }
        }, "%"));
        if (one) {
            out.add(number("Across", 0, Math.max(1, width - HudOverlay.width(mc(), first)), 1,
                    () -> HudOverlay.x(mc(), first), v -> put(first, v, HudOverlay.y(mc(), first)), ""));
            out.add(number("Down", 0, Math.max(1, height - HudOverlay.height(mc(), first)), 1,
                    () -> HudOverlay.y(mc(), first), v -> put(first, HudOverlay.x(mc(), first), v), ""));
        }
        out.add(new Section(one ? "Align to screen" : "Align to each other"));
        out.add(buttons("Align", HudModel.ALIGN, this::align));
        out.add(buttons("Arrange", new String[] {"Space across", "Space down", "To front", "To back"}, i -> {
            if (i < 2) {
                spread(i == 0);
            } else {
                choose(i);
            }
        }));
        if (first == HudOverlay.KEYSTROKES && one) {
            keystrokes(out);
        } else {
            out.add(new Section("Style"));
            out.add(toggle("Follow HUD theme", i -> WingConfig.hudLook[i].follow ? 1 : 0,
                    (v, i) -> WingConfig.hudLook[i].follow = v));
            if (!WingConfig.hudLook[first].follow) {
                out.add(colour("Background", l -> l.bg, (l, v) -> l.bg = v));
                out.add(number("Background opacity", 0, 100, 5, () -> WingConfig.hudLook[first].bgAlpha,
                        v -> each(l -> l.bgAlpha = v), "%"));
                out.add(number("Corner radius", 0, 12, 1, () -> WingConfig.hudLook[first].radius,
                        v -> each(l -> l.radius = v), ""));
                out.add(colour("Text", l -> l.text, (l, v) -> l.text = v));
                out.add(colour("Second lines", l -> l.second, (l, v) -> l.second = v));
                out.add(colour("Accent", l -> l.accent, (l, v) -> l.accent = v));
                out.add(flag("Border", () -> WingConfig.hudLook[first].border, v -> each(l -> l.border = v)));
                out.add(flag("Glow", () -> WingConfig.hudLook[first].glow, v -> each(l -> l.glow = v)));
            }
        }
        if (one && first == HudOverlay.MODULE_LIST) {
            out.add(number("Most lines", 3, 30, 1, () -> WingConfig.hudListMax, v -> WingConfig.hudListMax = v, ""));
        }
        out.add(buttons("Style actions", new String[] {"Copy style", "Paste style", "Reset widget", "Hide"}, i ->
                choose(i == 0 ? 4 : i == 1 ? 5 : i == 2 ? 6 : 0)));
        return out;
    }

    private void keystrokes(List<Row> out) {
        out.add(new Section("Keystrokes theme"));
        out.add(new Choice("Theme", () -> List.of(Keystrokes.THEMES), () -> WingConfig.ksTheme,
                i -> WingConfig.ksTheme = i));
        if (WingConfig.ksTheme == Keystrokes.CUSTOM) {
            out.add(new ColorRow("Panel", () -> WingConfig.ksPanel, v -> WingConfig.ksPanel = v));
            out.add(new ColorRow("Idle key", () -> WingConfig.ksIdle, v -> WingConfig.ksIdle = v));
            out.add(new ColorRow("Pressed key", () -> WingConfig.ksDown, v -> WingConfig.ksDown = v));
            out.add(new ColorRow("Idle letters", () -> WingConfig.ksIdleText, v -> WingConfig.ksIdleText = v));
            out.add(new ColorRow("Pressed letters", () -> WingConfig.ksDownText, v -> WingConfig.ksDownText = v));
            out.add(flag("Border", () -> WingConfig.ksBorder, v -> WingConfig.ksBorder = v));
            out.add(new ColorRow("Border colour", () -> WingConfig.ksBorderRgb, v -> WingConfig.ksBorderRgb = v));
            out.add(flag("Glow", () -> WingConfig.ksGlow, v -> WingConfig.ksGlow = v));
        }
        out.add(new Section("Keys shown"));
        out.add(flag("Movement keys", () -> WingConfig.ksMove, v -> WingConfig.ksMove = v));
        out.add(flag("Mouse buttons", () -> WingConfig.ksMouse, v -> WingConfig.ksMouse = v));
        out.add(flag("Jump", () -> WingConfig.ksSpace, v -> WingConfig.ksSpace = v));
        out.add(flag("Sprint", () -> WingConfig.ksSprint, v -> WingConfig.ksSprint = v));
        out.add(number("Key size", 12, 30, 1, () -> WingConfig.ksKey, v -> WingConfig.ksKey = v, ""));
        out.add(number("Spacing", 0, 6, 1, () -> WingConfig.ksGap, v -> WingConfig.ksGap = v, ""));
        out.add(number("Key corners", 0, 10, 1, () -> WingConfig.ksRadius, v -> WingConfig.ksRadius = v, ""));
        out.add(number("Panel opacity", 0, 100, 5, () -> WingConfig.ksPanelAlpha, v -> WingConfig.ksPanelAlpha = v, "%"));
        out.add(number("Letter size", 50, 150, 5, () -> WingConfig.ksFont, v -> WingConfig.ksFont = v, "%"));
        out.add(flag("Press animation", () -> WingConfig.ksAnimate, v -> WingConfig.ksAnimate = v));
    }

    // ---------------------------------------------------------------- layouts

    private List<Row> layouts() {
        List<Row> out = new ArrayList<>();
        out.add(new Section("Save"));
        out.add(new Action("Current layout", "Save", this::saveLayout, false));
        out.add(new Section("Built in"));
        for (int i = 0; i < BUILT_IN.length; i++) {
            int n = i;
            out.add(new Action(BUILT_IN[i], "Load", () -> builtIn(n), true));
        }
        out.add(new Section("Saved"));
        if (WingConfig.hudLayouts.isEmpty()) {
            out.add(new Note("Type a name above and press Save."));
        }
        for (int i = 0; i < WingConfig.hudLayouts.size(); i++) {
            int n = i;
            String name = WingConfig.hudLayouts.get(i)[0];
            out.add(new Action(name, "Load", () -> loadLayout(n), true));
            out.add(buttons("Manage " + name,
                    new String[] {"Rename", armed.equals(name) ? "Sure?" : "Delete"},
                    b -> manage(n, b)));
        }
        out.add(new Section("All widgets"));
        out.add(number("Size of all", 50, 200, 10, () -> WingConfig.hudScalePct, v -> WingConfig.hudScalePct = v, "%"));
        out.add(buttons("Reset", new String[] {armed.equals("\n") ? "Sure?" : "Reset layout"}, b -> {
            if (confirmed("\n")) {
                builtIn(0);
            }
        }));
        return out;
    }

    /** Destructive buttons act on the second tap within three seconds. */
    private boolean confirmed(String what) {
        if (armed.equals(what) && System.currentTimeMillis() - armedAt <= 3000L) {
            armed = "";
            return true;
        }
        armed = what;
        armedAt = System.currentTimeMillis();
        return false;
    }

    private void saveLayout() {
        String name = search.trim();
        if (name.isEmpty()) {
            int n = 1;
            while (find("Layout " + n) >= 0) {
                n++;
            }
            name = "Layout " + n;
        }
        String data = WingConfig.hudRefW + " " + WingConfig.hudRefH + "|" + snapshot();
        int at = find(name);
        if (at >= 0) {
            WingConfig.hudLayouts.get(at)[1] = data;
        } else if (WingConfig.hudLayouts.size() < 16) {
            WingConfig.hudLayouts.add(new String[] {name, data});
        } else {
            say("Sixteen layouts at most: delete one first");
            return;
        }
        search = "";
        searchFocused = false;
        revision++;
        WingConfig.save();
        say("Saved " + name);
    }

    private static int find(String name) {
        for (int i = 0; i < WingConfig.hudLayouts.size(); i++) {
            if (WingConfig.hudLayouts.get(i)[0].equals(name)) {
                return i;
            }
        }
        return -1;
    }

    private void manage(int n, int button) {
        String name = WingConfig.hudLayouts.get(n)[0];
        if (button == 0) {
            String to = search.trim();
            if (to.isEmpty() || find(to) >= 0) {
                say(to.isEmpty() ? "Type the new name above first" : "That name is taken");
                return;
            }
            WingConfig.hudLayouts.get(n)[0] = to;
            search = "";
        } else if (confirmed(name)) {
            WingConfig.hudLayouts.remove(n);
            say("Deleted " + name);
        }
        WingConfig.save();
    }

    private void loadLayout(int n) {
        String[] parts = WingConfig.hudLayouts.get(n)[1].split("\\|", 2);
        String[] size = parts[0].split(" ");
        int w;
        int h;
        try {
            w = Integer.parseInt(size[0]);
            h = Integer.parseInt(size[1]);
        } catch (RuntimeException e) {
            say("That layout is damaged");
            return;
        }
        String was = snapshot();
        if (parts.length < 2 || WingConfig.hudLayout().decode(parts[1]) == 0) {
            say("That layout is damaged");
            return;
        }
        WingConfig.hudRefW = w; // the saved positions belong to that screen: carry them over to this one
        WingConfig.hudRefH = h;
        HudOverlay.bake(mc());
        selected.clear();
        revision++;
        commit(was);
        say("Loaded");
    }

    private void builtIn(int n) {
        String was = snapshot();
        WingConfig.resetHud();
        WingConfig.hudScalePct = 100;
        HudOverlay.resetPositions();
        for (int i = HudOverlay.KEYSTROKES; i < HudOverlay.NAMES.length; i++) {
            if (WingConfig.hudOn[i]) {
                HudOverlay.place(mc(), i);
            }
        }
        if (n > 0) {
            // {widget, across (0 left, 1 right), down (0 top, 1 bottom)}
            int[][] spots = n == 1
                    ? new int[][] {{0, 0, 0}, {3, 1, 0}, {1, 0, 1}, {HudOverlay.KEYSTROKES, 1, 1}}
                    : new int[][] {{0, 0, 0}, {1, 0, 1}};
            java.util.Arrays.fill(WingConfig.hudOn, false);
            for (int[] spot : spots) {
                int i = spot[0];
                WingConfig.hudOn[i] = true;
                put(i, spot[1] == 0 ? 6 : width - HudOverlay.width(mc(), i) - 6,
                        spot[2] == 0 ? 6 : height - HudOverlay.height(mc(), i) - 6);
            }
        }
        selected.clear();
        revision++;
        commit(was);
        say("Loaded " + BUILT_IN[n]);
    }
}
