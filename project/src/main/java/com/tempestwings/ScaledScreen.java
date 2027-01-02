package com.tempestwings;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

/**
 * A menu drawn at the player's UI scale. {@code width} and {@code height} are in the menu's own units, drawing goes
 * through one matrix and pointer positions are divided back, so subclasses never see the difference. Subclasses
 * override the {@code draw}, {@code backdrop}, {@code clicked}, {@code dragged}, {@code released} and {@code wheel}
 * hooks instead of the vanilla methods.
 */
abstract class ScaledScreen extends Screen {
    private float scale = 1f;

    protected ScaledScreen(Text title) {
        super(title);
    }

    /** Re-read every time, so a changed setting or a resized window applies at once. */
    private void fit() {
        var window = MinecraftClient.getInstance().getWindow();
        scale = scaled() ? UiMath.scale(WingConfig.uiScalePct, window.getScaledWidth(), window.getScaledHeight()) : 1f;
        width = (int) Math.ceil(window.getScaledWidth() / scale);
        height = (int) Math.ceil(window.getScaledHeight() / scale);
    }

    /** False for a screen whose coordinates must be the game's own, like the HUD editor. */
    boolean scaled() {
        return true;
    }

    @Override
    protected void init() {
        fit();
    }

    private Click local(Click click) {
        return scale == 1f ? click : new Click(click.x() / scale, click.y() / scale, click.buttonInfo());
    }

    private void push(DrawContext ctx) {
        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().scale(scale, scale);
    }

    @Override
    public final void render(DrawContext ctx, int mouseX, int mouseY, float deltaTicks) {
        fit();
        push(ctx);
        draw(ctx, (int) (mouseX / scale), (int) (mouseY / scale), deltaTicks);
        ctx.getMatrices().popMatrix();
    }

    @Override
    public final void renderBackground(DrawContext ctx, int mouseX, int mouseY, float deltaTicks) {
        fit();
        push(ctx);
        backdrop(ctx, (int) (mouseX / scale), (int) (mouseY / scale), deltaTicks);
        ctx.getMatrices().popMatrix();
    }

    @Override
    public final boolean mouseClicked(Click click, boolean doubled) {
        fit();
        Ui.tap(click.x() / scale, click.y() / scale);
        return clicked(local(click), doubled);
    }

    @Override
    public final boolean mouseDragged(Click click, double offsetX, double offsetY) {
        return dragged(local(click), offsetX / scale, offsetY / scale);
    }

    @Override
    public final boolean mouseReleased(Click click) {
        Ui.release();
        return released(local(click));
    }

    @Override
    public final boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        return wheel(mouseX / scale, mouseY / scale, horizontal, vertical);
    }

    protected abstract void draw(DrawContext ctx, int mouseX, int mouseY, float deltaTicks);

    protected void backdrop(DrawContext ctx, int mouseX, int mouseY, float deltaTicks) {
        super.renderBackground(ctx, mouseX, mouseY, deltaTicks);
    }

    protected boolean clicked(Click click, boolean doubled) {
        return super.mouseClicked(click, doubled);
    }

    protected boolean dragged(Click click, double offsetX, double offsetY) {
        return super.mouseDragged(click, offsetX, offsetY);
    }

    protected boolean released(Click click) {
        return super.mouseReleased(click);
    }

    protected boolean wheel(double mouseX, double mouseY, double horizontal, double vertical) {
        return super.mouseScrolled(mouseX, mouseY, horizontal, vertical);
    }
}
