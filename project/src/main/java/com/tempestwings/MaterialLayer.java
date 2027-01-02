package com.tempestwings;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;
import net.minecraft.util.Util;

/**
 * Puts {@link Materials} on screen: one small texture for the backdrop, one for the panel and one sheet of
 * thumbnails. The pixels are computed on a worker thread; the game thread only copies and uploads them.
 */
final class MaterialLayer {
    private MaterialLayer() {}

    private static final int FRAME_MS = 66; // about 15 redraws a second
    private static final int THUMB_W = 48;
    private static final int THUMB_H = 27;
    private static final long START = System.currentTimeMillis();

    private static final Layer BACKDROP = new Layer("material_backdrop", 160, 90);
    private static final Layer SURFACE = new Layer("material_surface", 128, 80);
    private static final Identifier THUMBS = Identifier.of(TempestWingsClient.MOD_ID, "material_thumbs");
    private static NativeImageBackedTexture thumbs;
    private static Object thumbsFor;
    /** A material that failed to draw switches itself off until the game restarts, instead of crashing. */
    private static volatile boolean broken;
    /** Frames uploaded; the smoke test reads this. */
    static int uploads;

    /** A texture drawn with smooth filtering, since it is stretched far past its size. */
    private static final class Smooth extends NativeImageBackedTexture {
        Smooth(Identifier id, int w, int h) {
            super(id::toString, w, h, false);
            sampler = RenderSystem.getSamplerCache().get(FilterMode.LINEAR);
        }
    }

    private static final class Layer {
        final Identifier id;
        final int w;
        final int h;
        private final int[] pixels;
        private final int[] scratch;
        private NativeImageBackedTexture texture;
        private volatile boolean computing;
        private volatile boolean ready;
        private Object drawn;
        private long at;
        private boolean uploaded;

        Layer(String name, int w, int h) {
            this.id = Identifier.of(TempestWingsClient.MOD_ID, name);
            this.w = w;
            this.h = h;
            this.pixels = new int[w * h];
            this.scratch = new int[w * h];
        }

        /** Uploads a finished picture, asks for the next one when due, and says whether there is one to show. */
        boolean refresh() {
            if (texture == null) {
                texture = new Smooth(id, w, h);
                MinecraftClient.getInstance().getTextureManager().registerTexture(id, texture);
                uploaded = false;
                drawn = null;
            }
            if (ready) {
                NativeImage image = texture.getImage();
                for (int y = 0; y < h; y++) {
                    for (int x = 0; x < w; x++) {
                        image.setColorArgb(x, y, pixels[y * w + x]);
                    }
                }
                texture.upload();
                ready = false;
                computing = false;
                uploaded = true;
                uploads++;
            }
            int material = WingConfig.matId;
            Materials.Params params = params();
            long now = System.currentTimeMillis();
            boolean still = WingConfig.lowLag || WingConfig.matSpeed == 0 || !Materials.moves(material, params);
            Object key = java.util.List.of(material, params);
            if (!computing && (!key.equals(drawn) || !still && now - at >= FRAME_MS)) {
                computing = true;
                drawn = key;
                at = now;
                float seconds = WingConfig.lowLag ? 0f : (now - START) / 1000f;
                float time = seconds * WingConfig.matSpeed / 100f;
                float effectTime = seconds * WingConfig.fxSpeed / 100f;
                Util.getMainWorkerExecutor().execute(() -> {
                    try {
                        Materials.render(pixels, scratch, w, h, material, time, effectTime, params);
                        ready = true;
                    } catch (RuntimeException e) {
                        broken = true;
                        org.slf4j.LoggerFactory.getLogger("tempestwings").warn("Menu material switched off", e);
                    }
                });
            }
            return uploaded;
        }

        void release() {
            // a picture still being computed is left to finish: it is never uploaded to a texture that is gone
            if (texture != null) {
                MinecraftClient.getInstance().getTextureManager().destroyTexture(id);
                texture = null;
                uploaded = false;
            }
        }
    }

    static boolean on() {
        return WingConfig.matId > 0 && !broken;
    }

    static Materials.Params params() {
        int colour = WingConfig.matColourOn ? WingConfig.matRgb : Ui.accent() & 0xFFFFFF;
        return new Materials.Params(colour, WingConfig.matIntensity / 100f, WingConfig.matScale / 100f,
                WingConfig.matDistortion / 100f, WingConfig.matGrain / 100f, WingConfig.matDepth / 100f,
                WingConfig.matSpecular / 100f, WingConfig.fxChroma / 100f, WingConfig.fxGlitch / 100f,
                WingConfig.fxPixel / 100f, WingConfig.fxRainbow / 100f, WingConfig.fxWave / 100f);
    }

    static void backdrop(DrawContext ctx, int width, int height, float fade) {
        if (!on() || WingConfig.matWhere == 1 || !BACKDROP.refresh()) {
            return;
        }
        int argb = Math.round(255f * fade * WingConfig.matOpacity / 100f) << 24 | 0xFFFFFF;
        ctx.drawTexture(RenderPipelines.GUI_TEXTURED, BACKDROP.id, 0, 0, 0f, 0f, width, height, BACKDROP.w,
                BACKDROP.h, BACKDROP.w, BACKDROP.h, argb);
    }

    /** Lays the material over the panel, dimmed so that text stays readable, inside its rounded corners. */
    static void surface(DrawContext ctx, int x, int y, int w, int h, int radius, float fade) {
        if (!on() || WingConfig.matWhere == 0 || !SURFACE.refresh()) {
            return;
        }
        int argb = Math.round(255f * fade * WingConfig.matOpacity / 100f * 0.6f) << 24 | 0xFFFFFF;
        for (int row = 0; row < radius; row++) {
            double up = radius - row - 0.5;
            int inset = radius - (int) Math.round(Math.sqrt(radius * radius - up * up));
            strip(ctx, x, y, w, h, inset, row, 1, argb);
            strip(ctx, x, y, w, h, inset, h - 1 - row, 1, argb);
        }
        strip(ctx, x, y, w, h, 0, radius, h - 2 * radius, argb);
    }

    private static void strip(DrawContext ctx, int x, int y, int w, int h, int inset, int from, int rows, int argb) {
        ctx.drawTexture(RenderPipelines.GUI_TEXTURED, SURFACE.id, x + inset, y + from,
                inset * SURFACE.w / (float) w, from * SURFACE.h / (float) h, w - 2 * inset, rows,
                Math.max(1, (w - 2 * inset) * SURFACE.w / w), Math.max(1, rows * SURFACE.h / h), SURFACE.w,
                SURFACE.h, argb);
    }

    /** The material as it is being drawn, with its effects; false when none is chosen. */
    static boolean preview(DrawContext ctx, int x, int y, int w, int h) {
        if (!on() || !BACKDROP.refresh()) {
            return false;
        }
        ctx.drawTexture(RenderPipelines.GUI_TEXTURED, BACKDROP.id, x, y, 0f, 0f, w, h, BACKDROP.w, BACKDROP.h,
                BACKDROP.w, BACKDROP.h, 0xFFFFFFFF);
        return true;
    }

    /** A still picture of one material in the current colours, for its card. */
    static void thumb(DrawContext ctx, int material, int x, int y, int w, int h) {
        // cards show the material and its colour only, so that dragging a slider does not redraw all of them
        Materials.Params params = Materials.Params.plain(params().rgb());
        if (thumbs == null || !params.equals(thumbsFor)) {
            if (thumbs == null) {
                thumbs = new Smooth(THUMBS, THUMB_W, THUMB_H * Materials.NAMES.length);
                MinecraftClient.getInstance().getTextureManager().registerTexture(THUMBS, thumbs);
            }
            int[] pixels = new int[THUMB_W * THUMB_H];
            int[] scratch = new int[THUMB_W * THUMB_H];
            for (int m = 0; m < Materials.NAMES.length; m++) {
                Materials.render(pixels, scratch, THUMB_W, THUMB_H, m, 3f, 3f, params);
                for (int i = 0; i < pixels.length; i++) {
                    thumbs.getImage().setColorArgb(i % THUMB_W, m * THUMB_H + i / THUMB_W, pixels[i]);
                }
            }
            thumbs.upload();
            thumbsFor = params;
        }
        ctx.drawTexture(RenderPipelines.GUI_TEXTURED, THUMBS, x, y, 0f, material * THUMB_H, w, h, THUMB_W, THUMB_H,
                THUMB_W, THUMB_H * Materials.NAMES.length);
    }

    /** Frees the textures (the menu calls this when it closes). */
    static void release() {
        BACKDROP.release();
        SURFACE.release();
        if (thumbs != null) {
            MinecraftClient.getInstance().getTextureManager().destroyTexture(THUMBS);
            thumbs = null;
        }
    }
}
