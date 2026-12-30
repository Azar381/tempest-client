package com.tempestwings;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;

/**
 * The alternate menu (F10 + 1), "Studio": category tabs across the top, the modules of a category as cards on the
 * left, and everything about the chosen one in an inspector on the right. Where the main menu is a book of pages,
 * this is a workbench for one module at a time. It shares the main menu's rows, drawing and input, so themes,
 * search, colour pickers and touch behave the same in both.
 */
public class QuickPanelScreen extends WingsScreen {
    private static final String[] CHIPS = {"All", "Textures", "Combat", "Visuals", "Player", "Training", "More", "Theme"};
    private static final int TRAINING = 5;
    private static final int MORE = 6;
    private static final int THEME = 7;
    private static final String[] ACTIONS = {"Menu", "Edit HUD", "Add bot", "Drop bot", "Stop cam"};
    private static final int CARD = 24;
    private static final int STEP = 27;

    /** Which headed groups of the main menu belong to which module. */
    static final Map<String, List<String>> GROUPS = Map.ofEntries(
            Map.entry("Elytra texture", List.of("Elytra texture", "Style", "Custom wings")),
            Map.entry("Wings out", List.of("Wing glow and particles", "Wing sounds", "Wing behaviour")),
            Map.entry("Hit effect", List.of("Hit effect")),
            Map.entry("Kill effect", List.of("Kill effect")),
            Map.entry("Blade trail", List.of("Blade trail")),
            Map.entry("Jump circle", List.of("Jump circle")),
            Map.entry("Drift", List.of("Drift")),
            Map.entry("Zoom", List.of("Zoom")),
            Map.entry("Custom crosshair", List.of("Crosshair")),
            Map.entry("Motion blur", List.of("Motion blur")),
            Map.entry("Bloom", List.of("Light")),
            Map.entry("Sun rays", List.of("Light")),
            Map.entry("Fullbright", List.of("Light")),
            Map.entry("Enhanced rain", List.of("Weather")),
            Map.entry("Ground mist", List.of("Weather")),
            Map.entry("Hide weather", List.of("Weather")),
            Map.entry("Menu materials", List.of("Menu materials", "Material effects")),
            Map.entry("Block outline", List.of("Block outline")),
            Map.entry("Particle aura", List.of("Particle aura")));
    private static final List<String> HUD_GROUPS = List.of("Boxes", "Layout");

    /** One card in the left column: a module (with a switch) or a group of settings (without). */
    private record Item(String name, Modules.Mod mod, List<Row> rows) {}

    /** Where the player was, kept while the game runs. */
    private static int chip;
    private static String chosen = "";

    private final Map<String, List<Row>> sections = new LinkedHashMap<>();
    private final List<List<Item>> shelves = new ArrayList<>();
    private final Set<Row> collapsed = new HashSet<>(); // by row, not by name: two groups may share one
    private float listScroll;
    private boolean listHeld;
    private boolean listMoved;
    private double listPressY;
    private double listLastY;

    public QuickPanelScreen() {
        Map<Page, Set<String>> titles = new LinkedHashMap<>();
        for (Page p : Page.values()) {
            if (p == Page.SETTINGS) {
                continue;
            }
            List<Row> into = null;
            for (Row r : pages.get(p)) {
                if (r instanceof Section || into == null) {
                    String name = r instanceof Section ? r.title : p.title; // rows above a page's first heading
                    into = sections.computeIfAbsent(name, k -> new ArrayList<>());
                    titles.computeIfAbsent(p, k -> new LinkedHashSet<>()).add(name);
                }
                into.add(r);
            }
        }
        Set<String> claimed = new HashSet<>(HUD_GROUPS);
        GROUPS.values().forEach(claimed::addAll);

        for (int c = 0; c < TRAINING; c++) {
            List<Item> shelf = new ArrayList<>();
            for (Modules.Mod m : Modules.ALL) {
                if (c == 0 || m.category().equals(CHIPS[c])) {
                    shelf.add(new Item(m.name(), m, moduleRows(m)));
                }
            }
            shelves.add(shelf);
        }
        List<Item> training = new ArrayList<>();
        for (Page p : new Page[] {Page.COMBAT, Page.TRAINING}) {
            for (String title : titles.getOrDefault(p, Set.of())) {
                if (!claimed.contains(title)) {
                    training.add(new Item(title, null, sections.get(title)));
                }
            }
        }
        shelves.add(training);
        List<Item> more = new ArrayList<>();
        for (Page p : new Page[] {Page.VISUALS, Page.TEXTURES, Page.PLAYER}) {
            for (String title : titles.getOrDefault(p, Set.of())) {
                if (!claimed.contains(title)) {
                    more.add(new Item(title, null, sections.get(title)));
                }
            }
        }
        shelves.add(more);
        List<Item> theme = new ArrayList<>();
        String[] tabs = {"Themes", "Appearance", "General"};
        for (int i = 0; i < tabs.length; i++) {
            theme.add(new Item(tabs[i], null, settingsTabs.get(i)));
        }
        shelves.add(theme);
    }

    /** A module's own switch and description, then its groups of settings. */
    private List<Row> moduleRows(Modules.Mod m) {
        List<Row> rows = new ArrayList<>();
        rows.add(new Toggle("Enabled", m.on(), m.set()));
        rows.add(new Note(m.about()));
        for (String title : m.name().startsWith("HUD: ") ? HUD_GROUPS : GROUPS.getOrDefault(m.name(), List.of())) {
            rows.addAll(sections.getOrDefault(title, List.of()));
        }
        return rows;
    }

    private List<Item> shelf() {
        return shelves.get(chip);
    }

    private Item current() {
        for (Item item : shelf()) {
            if (item.name().equals(chosen)) {
                return item;
            }
        }
        return shelf().get(0);
    }

    @Override
    List<Row> visibleRows() {
        if (!search.trim().isEmpty()) {
            return super.visibleRows();
        }
        List<Row> out = new ArrayList<>();
        boolean hidden = false;
        for (Row r : current().rows()) {
            if (r instanceof Section) {
                hidden = collapsed.contains(r);
            } else if (hidden) {
                continue;
            }
            out.add(r);
        }
        return out;
    }

    @Override
    void layout() {
        pw = Math.max(308, Math.min(600, width - 12));
        ph = Math.min(height, Math.max(232, Math.min(380, height - 12)));
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        railW = Math.max(104, Math.min(168, pw * 32 / 100));
        contentLeft = px + railW + 16;
        contentWidth = pw - railW - 28;
        contentTop = py + headerHeight();
        contentBottom = py + ph - footerHeight();
    }

    @Override
    int headerHeight() {
        return 58;
    }

    @Override
    int footerHeight() {
        return 32;
    }

    @Override
    boolean movable() {
        return false;
    }

    @Override
    int[] column() {
        return new int[] {contentTop - 4, contentBottom - contentTop + 8};
    }

    private int searchWidth() {
        return Math.min(128, pw / 3);
    }

    private int[] chipBox(int i) {
        int text = 0;
        for (String s : CHIPS) {
            text += textRenderer.getWidth(Lang.tr(s));
        }
        int pad = Math.max(2, Math.min(14, (pw - 16 - text) / CHIPS.length));
        int x = px + 8;
        for (int k = 0; k < i; k++) {
            x += textRenderer.getWidth(Lang.tr(CHIPS[k])) + pad;
        }
        return new int[] {x, py + 33, textRenderer.getWidth(Lang.tr(CHIPS[i])) + pad, 17};
    }

    private int[] actionBox(int i) {
        int w = (pw - 16) / ACTIONS.length;
        return new int[] {px + 8 + i * w, py + ph - 26, w - 2, 20};
    }

    private float listMax() {
        return Math.max(0f, shelf().size() * STEP - (contentBottom - contentTop));
    }

    @Override
    void drawChrome(DrawContext ctx, int mx, int my, int[] th, int acc) {
        text(ctx, "TEMPEST", px + 12, py + 13, th[4]);
        text(ctx, "STUDIO", px + 18 + textRenderer.getWidth("TEMPEST"), py + 13, Ui.accentText());

        int sw = searchWidth();
        int sx = px + pw - 30 - sw;
        Ui.card(ctx, sx, py + 7, sw, 20, 10, searchFocused ? 1f : 0f, anim);
        String shown = search.isEmpty() && !searchFocused ? "Search settings" : search + (searchFocused
                && System.currentTimeMillis() / 500L % 2L == 0L ? "_" : "");
        text(ctx, Ui.fit(textRenderer, shown, sw - 14), sx + 8, py + 13, search.isEmpty() ? th[5] : th[4]);
        boolean overClose = inside(mx, my, px + pw - 26, py + 7, 20, 20);
        Ui.card(ctx, px + pw - 26, py + 7, 20, 20, 10, overClose ? 1f : 0f, anim);
        textCenter(ctx, "x", px + pw - 16, py + 13, overClose ? 0xFFFFFFFF : th[5]);

        boolean searching = !search.trim().isEmpty();
        for (int i = 0; i < CHIPS.length; i++) {
            int[] b = chipBox(i);
            boolean on = i == chip && !searching;
            boolean hover = inside(mx, my, b[0], b[1], b[2], b[3]);
            if (on || hover) {
                rrect(ctx, b[0], b[1], b[2] - 1, b[3], 7, Ui.alpha(on ? acc : 0xFFFFFF, on ? 0.9f : 0.12f));
            }
            textCenter(ctx, CHIPS[i], b[0] + b[2] / 2, b[1] + 5, on ? Ui.onAccent() : th[5]);
        }

        int left = px + 8;
        int cardW = railW - 8;
        float max = listMax();
        listScroll = Math.max(0f, Math.min(max, listScroll));
        ctx.enableScissor(left, contentTop, left + cardW, contentBottom);
        String at = current().name();
        List<Item> items = shelf();
        for (int i = 0; i < items.size(); i++) {
            int y = contentTop + i * STEP - Math.round(listScroll);
            if (y + CARD < contentTop || y > contentBottom) {
                continue;
            }
            Item item = items.get(i);
            boolean selected = item.name().equals(at) && !searching;
            boolean hover = inside(mx, my, left, Math.max(contentTop, y), cardW, CARD) && my < contentBottom;
            Ui.card(ctx, left, y, cardW, CARD, 7, selected ? 1f : Ui.hover(item.name(), hover), anim);
            if (selected) {
                rrect(ctx, left, y + 5, 2, CARD - 10, 1, acc);
            }
            boolean on = item.mod() != null && item.mod().on().getAsBoolean();
            int room = cardW - (item.mod() == null ? 14 : 38);
            text(ctx, Ui.fit(textRenderer, Lang.tr(item.name()), room), left + 8, y + 8,
                    selected || on ? th[4] : th[5]);
            if (item.mod() != null) {
                rrect(ctx, left + cardW - 25, y + 7, 20, 10, 5, on ? acc : Ui.alpha(0xFFFFFF, 0.16f));
                rrect(ctx, left + cardW - (on ? 14 : 24), y + 8, 8, 8, 4, 0xFFFFFFFF);
            }
        }
        ctx.disableScissor();

        for (int i = 0; i < ACTIONS.length; i++) {
            int[] b = actionBox(i);
            Ui.button(ctx, textRenderer, ACTIONS[i], b[0], b[1], b[2], inside(mx, my, b[0], b[1], b[2], b[3]), false);
        }
        String count = Modules.enabled() + " / " + Modules.ALL.size() + " ON";
        if (sx - (px + 84 + textRenderer.getWidth("TEMPEST")) > textRenderer.getWidth(count)) {
            textRight(ctx, count, sx - 8, py + 13, th[5]);
        }
    }

    @Override
    void drawRow(DrawContext ctx, Placed p, int mx, int my, int[] th, int acc) {
        super.drawRow(ctx, p, mx, my, th, acc);
        if (p.row() instanceof Section && search.trim().isEmpty()) {
            rrect(ctx, p.x() + p.w() - 14, p.y() + 4, 13, 13, 4, Ui.alpha(0x808080, 0.45f));
            textCenter(ctx, collapsed.contains(p.row()) ? "+" : "-", p.x() + p.w() - 7, p.y() + 7, th[4]);
        }
    }

    @Override
    void clickRow(Placed p, double mx, double my, int button) {
        if (p.row() instanceof Section) {
            if (search.trim().isEmpty() && !collapsed.remove(p.row())) {
                collapsed.add(p.row());
            }
            return;
        }
        super.clickRow(p, mx, my, button);
    }

    /** Shows another card's settings from the top. */
    private void show(String name) {
        chosen = name;
        search = "";
        open = null;
        fling = 0f;
        scroll = scrollTarget = 0f;
        pageChangedAt = System.currentTimeMillis();
    }

    @Override
    boolean chromeClicked(double mx, double my, int button) {
        if (inside(mx, my, px + pw - 26, py + 7, 20, 20)) {
            close();
            return true;
        }
        int sw = searchWidth();
        searchFocused = inside(mx, my, px + pw - 30 - sw, py + 7, sw, 20);
        if (searchFocused) {
            return true;
        }
        for (int i = 0; i < CHIPS.length; i++) {
            int[] b = chipBox(i);
            if (inside(mx, my, b[0], b[1], b[2], b[3])) {
                chip = i;
                listScroll = 0f;
                show(shelf().get(0).name());
                return true;
            }
        }
        for (int i = 0; i < ACTIONS.length; i++) {
            int[] b = actionBox(i);
            if (inside(mx, my, b[0], b[1], b[2], b[3])) {
                run(i);
                return true;
            }
        }
        if (inside(mx, my, px + 8, contentTop, railW - 8, contentBottom - contentTop)) {
            listHeld = true; // decided on release: a swipe scrolls the cards and switches nothing
            listMoved = false;
            listPressY = listLastY = my;
            return true;
        }
        return false;
    }

    @Override
    protected boolean dragged(Click click, double offsetX, double offsetY) {
        if (!listHeld) {
            return super.dragged(click, offsetX, offsetY);
        }
        listMoved |= Math.abs(click.y() - listPressY) > 4;
        if (listMoved) {
            listScroll = Math.max(0f, Math.min(listMax(), listScroll - (float) (click.y() - listLastY)));
        }
        listLastY = click.y();
        return true;
    }

    @Override
    protected boolean released(Click click) {
        if (!listHeld) {
            return super.released(click);
        }
        listHeld = false;
        int i = (int) ((listPressY - contentTop + listScroll) / STEP);
        if (!listMoved && i >= 0 && i < shelf().size()) {
            Item item = shelf().get(i);
            if (item.mod() != null && click.x() >= px + railW - 28) { // the switch at the end of the card
                item.mod().set().accept(!item.mod().on().getAsBoolean());
                WingConfig.save();
            } else {
                show(item.name());
            }
        }
        return true;
    }

    @Override
    protected boolean wheel(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (open == null && inside(mouseX, mouseY, px + 8, contentTop, railW - 8, contentBottom - contentTop)) {
            listScroll = Math.max(0f, Math.min(listMax(), listScroll - (float) verticalAmount * STEP));
            return true;
        }
        return super.wheel(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    void dropDrags() {
        listHeld = false;
        super.dropDrags();
    }

    private void run(int action) {
        MinecraftClient mc = MinecraftClient.getInstance();
        switch (action) {
            case 0 -> mc.setScreen(new WingsScreen());
            case 1 -> mc.setScreen(new HudEditScreen(this));
            case 2 -> {
                Coach.stop(mc);
                PvpBot.summon(mc);
            }
            case 3 -> {
                Coach.stop(mc);
                PvpBot.remove(mc);
            }
            default -> CinematicCamera.interrupt();
        }
    }
}
