package com.tempestwings;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.stream.Stream;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.util.ScreenshotRecorder;
import net.minecraft.text.Text;
import net.minecraft.util.Util;

/**
 * Records what is on screen to a Motion JPEG AVI in tempestclient/recordings, all in Java. There is no sound.
 * While idle it costs one null check per frame.
 */
public final class Recorder {
    private Recorder() {}

    private static final DateTimeFormatter NAME = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH.mm.ss");

    private static VideoEncoder encoder;
    private static File file;
    private static long started;
    private static long written;
    private static int inFlight;
    private static int width;
    private static int height;
    private static int fps;
    private static CompletableFuture<Void> work = CompletableFuture.completedFuture(null);
    private static volatile String status = "Idle";

    public static Path folder() {
        return FabricLoader.getInstance().getGameDir().resolve("tempestclient").resolve("recordings");
    }

    public static boolean recording() {
        return encoder != null;
    }

    /** True once nothing is being recorded or saved. */
    public static boolean idle() {
        return encoder == null && work.isDone();
    }

    public static String status() {
        return encoder != null ? "Recording " + VideoEncoder.time(elapsed()) : status;
    }

    private static float elapsed() {
        return (System.nanoTime() - started) / 1.0e9f;
    }

    public static void toggle(MinecraftClient mc) {
        if (encoder != null) {
            stop(mc);
        } else {
            start(mc);
        }
    }

    public static void start(MinecraftClient mc) {
        if (!idle()) {
            say(mc, "Still saving the last recording");
            return;
        }
        width = mc.getFramebuffer().textureWidth;
        height = mc.getFramebuffer().textureHeight;
        fps = WingConfig.recFps;
        try {
            Files.createDirectories(folder());
            file = VideoEncoder.fresh(folder().toFile(), LocalDateTime.now().format(NAME));
            encoder = new VideoEncoder(file, width, height, fps, VideoEncoder.HEIGHTS[WingConfig.recHeight], new StbJpeg());
        } catch (IOException e) {
            say(mc, status = "Recording failed: " + e.getMessage());
            return;
        }
        started = System.nanoTime();
        written = 0;
        inFlight = 0;
        say(mc, "Recording started");
    }

    /** Called after every drawn frame, HUD included. */
    public static void frame(MinecraftClient mc) {
        VideoEncoder target = encoder;
        if (target == null) {
            return;
        }
        // a raw stream has one frame size: end the file instead of corrupting it
        if (target.broken()) {
            stop(mc);
            return;
        }
        if (mc.getFramebuffer().textureWidth != width || mc.getFramebuffer().textureHeight != height) {
            stop(mc);
            say(mc, "Recording ended: the window size changed");
            return;
        }
        int due = VideoEncoder.due(System.nanoTime() - started, fps, written);
        if (due == 0 || inFlight >= 2 || !target.hasRoom()) {
            return;
        }
        written += due;
        inFlight++;
        ScreenshotRecorder.takeScreenshot(mc.getFramebuffer(), image -> {
            try (image) {
                if (encoder == target) {
                    inFlight--;
                    if (!target.offer(image.copyPixelsAbgr(), due)) {
                        written -= due;
                    }
                }
            }
        });
    }

    public static void stop(MinecraftClient mc) {
        VideoEncoder done = encoder;
        if (done == null) {
            return;
        }
        encoder = null;
        File saved = file;
        status = "Saving";
        work = CompletableFuture.runAsync(() -> {
            String error = done.finish();
            status = error == null ? "Saved " + saved.getName()
                    : saved.exists() ? "Stopped early (" + error + "); " + saved.getName() + " may be incomplete"
                    : "Recording failed: " + error;
            mc.execute(() -> say(mc, status));
        });
    }

    /** On game exit: finish the file instead of leaving it unplayable. */
    public static void shutdown(MinecraftClient mc) {
        stop(mc);
        try {
            work.get(90, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (ExecutionException | TimeoutException ignored) {
            // nothing left to do while quitting
        }
    }

    /** The newest recording, or null if there is none. */
    public static File latest() {
        try (Stream<Path> files = Files.isDirectory(folder()) ? Files.list(folder()) : Stream.<Path>empty()) {
            return files.filter(p -> p.toString().endsWith(".avi")).max(Comparator.naturalOrder()).map(Path::toFile).orElse(null);
        } catch (IOException e) {
            return null;
        }
    }

    /** Opens the newest recording in the system's video player. */
    public static void play(MinecraftClient mc) {
        File video = latest();
        if (video != null) {
            Util.getOperatingSystem().open(video);
        } else {
            say(mc, "Nothing recorded yet");
        }
    }

    public static void openFolder() {
        try {
            Files.createDirectories(folder());
            Util.getOperatingSystem().open(folder().toFile());
        } catch (IOException ignored) {
            // nothing to open
        }
    }

    /** The on-screen "REC" badge. It is part of the picture, so it shows in the video too. */
    public static void badge(DrawContext ctx) {
        if (encoder != null && WingConfig.recBadge) {
            int x = ctx.getScaledWindowWidth() / 2 - 22;
            ctx.fill(x, 4, x + 6, 10, 0xFFE3263A);
            ctx.drawTextWithShadow(MinecraftClient.getInstance().textRenderer, "REC " + VideoEncoder.time(elapsed()),
                    x + 10, 3, 0xFFFFFFFF);
        }
    }

    private static void say(MinecraftClient mc, String message) {
        if (mc.player != null) {
            mc.player.sendMessage(Text.literal(message), true);
        }
    }
}
