package com.tempestwings;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;

/** The second interface (F10 + 1): a compact module dock plus quick actions, in the same black and crimson style. */
public class QuickPanelScreen extends ScaledScreen {
    private static final int PANEL_W = 420;
    private static final int TILE_H = 20;
    private static final int GRID_STEP = 24;
    private static final int ACTIONS_PER_ROW = 3;
    private static final String[] ACTIONS = {"Full menu", "HUD editor", "Summon bot", "Remove bots", "Stop camera"};

    private final long openedAt = System.currentTimeMillis();
    private int px;
    private int py;
    private int ph;
    private int rows;
    private int tileWidth;
    private boolean compact;

    public QuickPanelScreen() {
        super(Text.literal("TEMPEST quick panel"));
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public void removed() {
        WingConfig.save();
    }

    private void layout() {
        rows = (Modules.ALL.size() + 2) / 3;
        compact = height < 350;
        int usableWidth = Math.min(PANEL_W, Math.max(286, width - 16));
        tileWidth = (usableWidth - 28) / 3;
        int header = compact ? 26 : 36;
        int step = compact ? 18 : GRID_STEP;
        int footer = compact ? 48 : 78; // compact has to fit a 240 high screen
        ph = header + rows * step + footer;
        px = (width - usableWidth) / 2;
        py = Math.max(2, (height - ph) / 2);
    }

    private int panelWidth() {
        return Math.min(PANEL_W, Math.max(286, width - 16));
    }

    private int moduleX(int i) {
        return px + 10 + (i / rows) * (tileWidth + 4);
    }

    private int moduleY(int i) {
        return py + (compact ? 26 : 36) + (i % rows) * (compact ? 18 : GRID_STEP);
    }

    private int gridBottom() {
        return py + (compact ? 26 : 36) + rows * (compact ? 18 : GRID_STEP);
    }

    private int actionWidth() {
        return (panelWidth() - 24) / ACTIONS_PER_ROW;
    }

    private int actionX(int i) {
        return px + 10 + (i % ACTIONS_PER_ROW) * (actionWidth() + 2);
    }

    private int actionY(int i) {
        return gridBottom() + (compact ? 14 : 34) + (i / ACTIONS_PER_ROW) * (compact ? 16 : 20);
    }

    private static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    @Override
    protected void draw(DrawContext ctx, int mouseX, int mouseY, float deltaTicks) {
        layout();
        float motion = Ui.motion();
        float t = motion == 0f ? 1f : Math.min(1f, (System.currentTimeMillis() - openedAt) / (180f * motion));
        int slide = Math.round((1f - t) * (1f - t) * 10f);
        int[] th = Ui.theme();
        int acc = Ui.accent();
        int right = px + panelWidth();
        py += slide;
        Ui.ambient(ctx, width, height, t);

        // backdrop: the same soft shadow and rounded panel as the menu
        for (int i = 5; i >= 1; i--) {
            Ui.rrect(ctx, px - i, py - i + 3, panelWidth() + 2 * i, ph + 2 * i, 6 + i, 0x0C000000);
        }
        if (Ui.glass()) {
            Ui.pane(ctx, px, py, panelWidth(), ph, 10, 0.78f, 1f);
            Ui.pane(ctx, px + 4, py + 4, panelWidth() - 8, compact ? 22 : 30, 7, 0.30f, 1f);
        } else {
            Ui.rrect(ctx, px - 1, py - 1, panelWidth() + 2, ph + 2, 7, 0x1EFFFFFF);
            Ui.rrect(ctx, px, py, panelWidth(), ph, 6, WingConfig.tintOn ? Ui.theme()[0] : Ui.PANEL);
            Ui.rrect(ctx, px + 4, py + 4, panelWidth() - 8, compact ? 22 : 30, 4, WingConfig.tintOn ? Ui.theme()[1] : Ui.RAIL);
            ctx.fill(px + 10, py + 4, right - 10, py + 6, acc);
        }
        Ui.text(ctx, textRenderer, "TEMPEST", px + 12, py + (compact ? 8 : 11), th[4]);
        Ui.text(ctx, textRenderer, "QUICK PANEL", px + 78, py + (compact ? 9 : 12), Ui.accentText());
        String count = Modules.enabled() + " / " + Modules.ALL.size() + " ON";
        Ui.textRight(ctx, textRenderer, count, right - 12, py + (compact ? 9 : 12), th[5]);

        String about = "Tap a module to switch it";
        for (int i = 0; i < Modules.ALL.size(); i++) {
            Modules.Mod m = Modules.ALL.get(i);
            int x = moduleX(i);
            int y = moduleY(i);
            int tileHeight = compact ? 16 : TILE_H;
            boolean hover = inside(mouseX, mouseY, x, y, tileWidth, tileHeight);
            boolean on = m.on().getAsBoolean();
            float light = Ui.hover(m, hover);
            // the tiles rise in column by column, row after row
            float in = Ui.entrance(openedAt, i % rows + i / rows);
            ctx.getMatrices().pushMatrix();
            ctx.getMatrices().translate(0f, (1f - in) * 8f);
            Ui.card(ctx, x, y, tileWidth, tileHeight, 6, light, in);
            if (on) {
                Ui.rrect(ctx, x, y + 4, 2, tileHeight - 8, 1, acc);
            }
            ctx.fill(x + 8, y + (compact ? 6 : 7), x + 11, y + (compact ? 9 : 10),
                    on ? acc : th[5]);
            String name = Ui.fit(textRenderer, m.name(), tileWidth - 19);
            Ui.text(ctx, textRenderer, name, x + 15, y + (compact ? 4 : 6), on ? th[4] : th[5]);
            ctx.getMatrices().popMatrix();
            if (hover) {
                about = m.about();
            }
        }

        int bottom = gridBottom();
        int rule = bottom + (compact ? -1 : 3);
        ctx.fill(px + 10, rule, right - 10, rule + 1, Ui.glass() ? Ui.alpha(Ui.variant().rim(), 0.3f) : Ui.LINE);
        Ui.text(ctx, textRenderer, Ui.fit(textRenderer, about, panelWidth() - 24), px + 12,
                bottom + (compact ? 2 : 9), th[5]);

        if (!compact) {
            Ui.text(ctx, textRenderer, "QUICK ACTIONS", px + 12, bottom + 24, Ui.accentText());
        }
        for (int i = 0; i < ACTIONS.length; i++) {
            int x = actionX(i);
            int y = actionY(i);
            int w = actionWidth();
            int actionHeight = compact ? 14 : 18;
            boolean hover = inside(mouseX, mouseY, x, y, w, actionHeight);
            Ui.button(ctx, textRenderer, ACTIONS[i], x, y, w, actionHeight, hover, false);
        }
        py -= slide;
    }

    @Override
    protected boolean clicked(Click click, boolean doubled) {
        layout();
        double mx = click.x();
        double my = click.y();
        // render shifted the panel while it animates in; hit boxes use the resting position
        for (int i = 0; i < Modules.ALL.size(); i++) {
            if (inside(mx, my, moduleX(i), moduleY(i), tileWidth, compact ? 16 : TILE_H)) {
                Modules.Mod m = Modules.ALL.get(i);
                m.set().accept(!m.on().getAsBoolean());
                WingConfig.save();
                return true;
            }
        }
        for (int i = 0; i < ACTIONS.length; i++) {
            if (inside(mx, my, actionX(i), actionY(i), actionWidth(), compact ? 14 : 18)) {
                run(i);
                return true;
            }
        }
        return super.clicked(click, doubled);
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

    @Override
    public boolean keyPressed(KeyInput input) {
        if (TempestWingsClient.isMenuKey(input)) {
            close();
            return true;
        }
        return super.keyPressed(input);
    }
}
