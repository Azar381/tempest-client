package com.tempestwings;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;

/** The second interface (F10 + 1): every module as a one-click switch, plus the actions used mid-game. */
public class QuickPanelScreen extends Screen {
    private static final int BG = 0xF20B0B0F;
    private static final int PANEL = 0xFF15151C;
    private static final int ACCENT = 0xFFE3263A;
    private static final int TEXT = 0xFFF2F2F6;
    private static final int SUB = 0xFF8B8B98;
    private static final int PANEL_W = 300;
    private static final int ROW = 16;
    private static final String[] ACTIONS = {"Full menu", "HUD editor", "Summon bot", "Remove bots", "Stop camera"};
    private static final int ACTIONS_PER_ROW = 3;

    private final long openedAt = System.currentTimeMillis();
    private int px;
    private int py;
    private int ph;
    private int rows;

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
        ph = 22 + rows * ROW + 14 + 2 * 18 + 4;
        px = (width - PANEL_W) / 2;
        py = Math.max(0, (height - ph) / 2);
    }

    private int moduleX(int i) {
        return px + 6 + (i / rows) * (PANEL_W / 2 - 3);
    }

    private int moduleY(int i) {
        return py + 22 + (i % rows) * ROW;
    }

    private int actionX(int i) {
        return px + 6 + (i % ACTIONS_PER_ROW) * ((PANEL_W - 8) / ACTIONS_PER_ROW);
    }

    private int actionY(int i) {
        return py + 22 + rows * ROW + 14 + (i / ACTIONS_PER_ROW) * 18;
    }

    private static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float deltaTicks) {
        layout();
        // short ease-out rise when opening
        float t = Math.min(1f, (System.currentTimeMillis() - openedAt) / 160f);
        int slide = Math.round((1f - t) * (1f - t) * 10f);
        var matrices = ctx.getMatrices();
        matrices.pushMatrix();
        matrices.translate(0, slide);

        ctx.fill(px, py, px + PANEL_W, py + ph, BG);
        ctx.fill(px, py, px + PANEL_W, py + 2, ACCENT);
        ctx.drawText(textRenderer, "TEMPEST  quick panel", px + 8, py + 8, TEXT, true);
        String about = "";
        int moduleW = PANEL_W / 2 - 9;
        for (int i = 0; i < Modules.ALL.size(); i++) {
            Modules.Mod m = Modules.ALL.get(i);
            int x = moduleX(i);
            int y = moduleY(i);
            boolean hover = inside(mouseX, mouseY, x, y, moduleW, ROW - 2);
            boolean on = m.on().getAsBoolean();
            ctx.fill(x, y, x + moduleW, y + ROW - 2, hover ? 0xFF22222C : PANEL);
            ctx.fill(x, y, x + 2, y + ROW - 2, on ? ACCENT : 0xFF3A3A46);
            ctx.drawText(textRenderer, m.name(), x + 7, y + 3, on ? TEXT : SUB, true);
            if (hover) {
                about = m.about();
            }
        }
        ctx.drawText(textRenderer, about, px + 8, py + 24 + rows * ROW, SUB, true);
        int actionW = (PANEL_W - 8) / ACTIONS_PER_ROW - 4;
        for (int i = 0; i < ACTIONS.length; i++) {
            int x = actionX(i);
            int y = actionY(i);
            boolean hover = inside(mouseX, mouseY, x, y, actionW, 15);
            ctx.fill(x, y, x + actionW, y + 15, hover ? ACCENT : PANEL);
            ctx.drawText(textRenderer, ACTIONS[i], x + (actionW - textRenderer.getWidth(ACTIONS[i])) / 2, y + 4,
                    TEXT, true);
        }
        matrices.popMatrix();
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        layout();
        double mx = click.x();
        double my = click.y();
        for (int i = 0; i < Modules.ALL.size(); i++) {
            if (inside(mx, my, moduleX(i), moduleY(i), PANEL_W / 2 - 9, ROW - 2)) {
                Modules.Mod m = Modules.ALL.get(i);
                m.set().accept(!m.on().getAsBoolean());
                WingConfig.save();
                return true;
            }
        }
        for (int i = 0; i < ACTIONS.length; i++) {
            if (inside(mx, my, actionX(i), actionY(i), (PANEL_W - 8) / ACTIONS_PER_ROW - 4, 15)) {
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
