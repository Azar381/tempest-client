package com.tempestwings;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;


import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

/**
 * Plays a recording inside the game, without sound: FFmpeg decodes it in real time to raw frames on a background
 * thread, and the newest frame is uploaded to one texture per drawn frame. Click the bar to jump. Esc goes back.
 * Everything it starts (process, thread, texture) is ended when the screen closes.
 */
public final class RecordingPlayerScreen extends Screen {
    private static final int W = 640;
    private static final int H = 360;
    private static final Identifier ID = Identifier.of(TempestWingsClient.MOD_ID, "recording_preview");

    private final Screen parent;
    private final String ffmpeg;
    private final File video;
    private final float length;
    private final float[] marks;
    private NativeImageBackedTexture texture;
    private Process process;
    private Thread reader;
    private final Object lock = new Object();
    private byte[] front = new byte[W * H * 4];
    private boolean fresh;
    private boolean sawFrame;
    private long startedAt;
    private float offset;
    private boolean ended;
    private int barX;
    private int barY;
    private int barW;

    RecordingPlayerScreen(Screen parent, String ffmpeg, File video, float[] meta) {
        super(Text.literal("Recording"));
        this.parent = parent;
        this.ffmpeg = ffmpeg;
        this.video = video;
        this.length = meta[0];
        this.marks = java.util.Arrays.copyOfRange(meta, 1, meta.length);
    }

    @Override
    protected void init() {
        if (texture == null) {
            NativeImage image = new NativeImage(W, H, true);
            texture = new NativeImageBackedTexture(() -> "tempest recording preview", image);
            client.getTextureManager().registerTexture(ID, texture);
            play(0f);
        }
    }

    private void play(float at) {
        stop();
        offset = Math.max(0f, at);
        startedAt = System.nanoTime();
        ended = false;
        sawFrame = false;
        try {
            List<String> command = VideoEncoder.previewCommand(ffmpeg, video.getPath(), offset, W, H);
            Process p = new ProcessBuilder(command).redirectError(ProcessBuilder.Redirect.DISCARD).start();
            p.getOutputStream().close();
            process = p;
            reader = new Thread(() -> read(p), "tempest-preview");
            reader.setDaemon(true);
            reader.start();
        } catch (IOException e) {
            ended = true;
        }
    }

    private void read(Process p) {
        byte[] back = new byte[W * H * 4];
        try (InputStream in = p.getInputStream()) {
            while (in.readNBytes(back, 0, back.length) == back.length) {
                synchronized (lock) {
                    byte[] t = front;
                    front = back;
                    back = t;
                    fresh = true;
                }
            }
        } catch (IOException e) {
            // the process was stopped
        }
        if (process == p) {
            ended = true;
        }
    }

    private void stop() {
        Process p = process;
        process = null;
        if (p != null) {
            p.destroyForcibly();
        }
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float deltaTicks) {
        ctx.fill(0, 0, width, height, 0xF0050507);
        // the newest decoded frame goes to the texture; RGBA bytes become ARGB ints
        synchronized (lock) {
            if (fresh && texture != null && texture.getImage() != null) {
                NativeImage img = texture.getImage();
                for (int y = 0; y < H; y++) {
                    for (int x = 0; x < W; x++) {
                        int i = (y * W + x) * 4;
                        img.setColorArgb(x, y, (front[i + 3] & 255) << 24 | (front[i] & 255) << 16
                                | (front[i + 1] & 255) << 8 | (front[i + 2] & 255));
                    }
                }
                texture.upload();
                fresh = false;
                sawFrame = true;
            }
        }
        int[] box = FxMath.layout(1, width - 40, height - 90, W, H);
        int bx = 20 + box[0];
        int by = 20 + box[1];
        ctx.drawTexture(RenderPipelines.GUI_TEXTURED, ID, bx, by, 0f, 0f, box[2], box[3], W, H, W, H, 0xFFFFFFFF);
        float at = position();
        barX = 20;
        barW = width - 40;
        barY = height - 40;
        ctx.fill(barX, barY, barX + barW, barY + 6, 0xFF2A2A30);
        if (length > 0f) {
            ctx.fill(barX, barY, barX + Math.round(barW * Math.min(1f, at / length)), barY + 6, 0xFFE3263A);
            for (float m : marks) {
                int mx = barX + Math.round(barW * Math.min(1f, m / length));
                ctx.fill(mx - 1, barY - 3, mx + 1, barY + 9, 0xFFFFD34D);
            }
        }
        ctx.drawTextWithShadow(textRenderer, VideoEncoder.time(at) + " / " + VideoEncoder.time(length), barX, barY + 14,
                0xFFFFFFFF);
        String note = ended && !sawFrame ? "Could not play this file (FFmpeg)." : "No sound here. Click the bar to jump, Esc to go back.";
        ctx.drawTextWithShadow(textRenderer, note, barX + barW - textRenderer.getWidth(note), barY + 14, 0xFFB0B0B8);
    }

    /** Seconds into the recording: where the last jump landed plus real time since, never past the end. */
    private float position() {
        float t = offset + (System.nanoTime() - startedAt) / 1.0e9f;
        return length > 0f ? Math.min(length, t) : t;
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        if (click.button() == 0 && length > 0f && click.y() >= barY - 6 && click.y() <= barY + 12
                && click.x() >= barX && click.x() <= barX + barW) {
            play((float) ((click.x() - barX) / barW * length));
            return true;
        }
        return super.mouseClicked(click, doubled);
    }

    @Override
    public void close() {
        client.setScreen(parent);
    }

    @Override
    public void removed() {
        stop();
        if (texture != null) {
            client.getTextureManager().destroyTexture(ID);
            texture = null;
        }
    }
}
