package com.tempestwings;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;

/** The second interface (F10 + 1): a compact module dock plus quick actions. */
public class QuickPanelScreen extends Screen {
    private static final int BG = 0xF20B0B0F;
    private static final int PANEL = 0xFF15151C;
    private static final int ACCENT = 0xFFE3263A;
    private static final int TEXT = 0xFFF2F2F6;
    private static final int SUB = 0xFF8B8B98;
    private static final int PANEL_W = 350;
    private static final int TILE_H = 20;
    private static final int GRID_STEP = 23;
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
        rows = (Modules.ALL.size() + 1) / 2;
        compact = height < 340;
        int usableWidth = Math.min(PANEL_W, Math.max(280, width - 16));
        tileWidth = (usableWidth - 24) / 2;
        int header = compact ? 25 : 34;
        int step = compact ? 17 : GRID_STEP;
        int footer = compact ? 59 : 76;
        ph = header + rows * step + footer;
        px = (width - usableWidth) / 2;
        py = Math.max(2, (height - ph) / 2);
    }

    private int panelWidth() {
        return Math.min(PANEL_W, Math.max(280, width - 16));
    }

    private int moduleX(int i) {
        return px + 8 + (i / rows) * (tileWidth + 8);
    }

    private int moduleY(int i) {
        return py + (compact ? 25 : 34) + (i % rows) * (compact ? 17 : GRID_STEP);
    }

    private int gridBottom() {
        return py + (compact ? 25 : 34) + rows * (compact ? 17 : GRID_STEP);
    }

    private int actionWidth() {
        return (panelWidth() - 24) / ACTIONS_PER_ROW;
    }

    private int actionX(int i) {
        return px + 8 + (i % ACTIONS_PER_ROW) * (actionWidth() + 4);
    }

    private int actionY(int i) {
        return gridBottom() + (compact ? 23 : 34) + (i / ACTIONS_PER_ROW) * (compact ? 15 : 18);
    }

    private static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private String fit(String value, int maxWidth) {
        if (textRenderer.getWidth(value) <= maxWidth) {
            return value;
        }
        String ellipsis = "...";
        while (!value.isEmpty() && textRenderer.getWidth(value + ellipsis) > maxWidth) {
            value = value.substring(0, value.length() - 1);
        }
        return value.isEmpty() ? ellipsis : value + ellipsis;
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float deltaTicks) {
        layout();
        float t = Math.min(1f, (System.currentTimeMillis() - openedAt) / 180f);
        int slide = Math.round((1f - t) * (1f - t) * 10f);

        var matrices = ctx.getMatrices();
        matrices.pushMatrix();
        matrices.translate(0, slide);

        int right = px + panelWidth();
        ctx.fill(px, py, right, py + ph, BG);
        ctx.fill(px, py, right, py + 2, ACCENT);
        ctx.fill(px, py + 2, px + 1, py + ph - 2, 0xFF34343F);
        ctx.fill(right - 1, py + 2, right, py + ph - 2, 0xFF34343F);

        ctx.drawText(textRenderer, "TEMPEST", px + 10, py + (compact ? 5 : 8), TEXT, true);
        ctx.drawText(textRenderer, "MODULE DOCK", px + 76, py + (compact ? 6 : 9), ACCENT, false);
        String count = Modules.enabled() + " / " + Modules.ALL.size() + " ACTIVE";
        ctx.drawText(textRenderer, count, right - 10 - textRenderer.getWidth(count), py + (compact ? 6 : 9), SUB, false);

        String about = "Hover a module to inspect it";
        for (int i = 0; i < Modules.ALL.size(); i++) {
            Modules.Mod m = Modules.ALL.get(i);
            int x = moduleX(i);
            int y = moduleY(i);
            int tileHeight = compact ? 15 : TILE_H;
            boolean hover = inside(mouseX, mouseY, x, y, tileWidth, tileHeight);
            boolean on = m.on().getAsBoolean();

            int fill = hover ? 0xFF292934 : PANEL;
            int edge = on ? ACCENT : 0xFF3A3A46;
            ctx.fill(x, y, x + tileWidth, y + tileHeight, fill);
            ctx.fill(x, y, x + 2, y + tileHeight, edge);
            ctx.fill(x + 5, y + (compact ? 4 : 5), x + 8, y + (compact ? 7 : 8), on ? ACCENT : SUB);

            String name = fit(m.name(), tileWidth - 48);
            ctx.drawText(textRenderer, name, x + 12, y + (compact ? 4 : 6), on ? TEXT : SUB, false);

            int pillW = 29;
            int pillX = x + tileWidth - pillW - 4;
            int pillColor = on ? 0x663E1720 : 0x553A3A45;
            ctx.fill(pillX, y + (compact ? 2 : 3), pillX + pillW, y + tileHeight - (compact ? 2 : 3), pillColor);
            String state = on ? "ON" : "OFF";
            int stateColor = on ? 0xFFFF7D8A : 0xFF9696A3;
            ctx.drawText(textRenderer, state, pillX + (pillW - textRenderer.getWidth(state)) / 2,
                    y + (compact ? 4 : 6), stateColor, false);
            if (hover) {
                about = m.about();
            }
        }

        int bottom = gridBottom();
        int rule = bottom + (compact ? -1 : 3); // compact text starts at +2
        ctx.fill(px + 8, rule, right - 8, rule + 1, 0xFF33333D);
        String fittedAbout = fit(about, panelWidth() - 20);
        ctx.drawText(textRenderer, fittedAbout, px + 10, bottom + (compact ? 2 : 9), SUB, false);

        ctx.drawText(textRenderer, "QUICK ACTIONS", px + 10, bottom + (compact ? 13 : 23), SUB, false);
        for (int i = 0; i < ACTIONS.length; i++) {
            int x = actionX(i);
            int y = actionY(i);
            int w = actionWidth();
            int actionHeight = compact ? 13 : 16;
            boolean hover = inside(mouseX, mouseY, x, y, w, actionHeight);
            int fill = hover ? 0xFF8F1C2B : 0xFF22222C;
            ctx.fill(x, y, x + w, y + actionHeight, fill);
            ctx.fill(x, y + actionHeight - 1, x + w, y + actionHeight,
                    hover ? 0xFFFF8290 : 0xFF383843);
            String label = fit(ACTIONS[i], w - 10);
            ctx.drawText(textRenderer, label, x + (w - textRenderer.getWidth(label)) / 2,
                    y + (compact ? 3 : 5), TEXT, false);
        }
        matrices.popMatrix();
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        layout();
        double mx = click.x();
        double my = click.y();
        for (int i = 0; i < Modules.ALL.size(); i++) {
            if (inside(mx, my, moduleX(i), moduleY(i), tileWidth, compact ? 15 : TILE_H)) {
                Modules.Mod m = Modules.ALL.get(i);
                m.set().accept(!m.on().getAsBoolean());
                WingConfig.save();
                return true;
            }
        }
        for (int i = 0; i < ACTIONS.length; i++) {
            if (inside(mx, my, actionX(i), actionY(i), actionWidth(), compact ? 13 : 16)) {
                run(i);
                return true;
            }
        }
        return super.mouseClicked(click, doubled);
    }

    private void run(int action) {
        MinecraftClient mc = MinecraftClient.getInstance();
        switch (action) {
            case 0 -> mc.setScreen(new WingsScreen());
            case 1 -> mc.setScreen(new HudEditScreen(this));
            case 2 -> PvpBot.summon(mc);
            case 3 -> PvpBot.remove(mc);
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
