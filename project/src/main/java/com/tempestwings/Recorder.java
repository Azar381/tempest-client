package com.tempestwings;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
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
 * Records what is on screen to MP4 through the player's own FFmpeg, with sound from a capture device if one is set up.
 * While idle it costs one null check per frame. Playback opens in the system's video player.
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
    private static final List<Float> marks = new ArrayList<>();
    private static CompletableFuture<Void> work = CompletableFuture.completedFuture(null);
    private static volatile String status = "Idle";
    private static boolean found;
    private static boolean checked;

    private static List<String> names = List.of();
    private static long listedAt;
    private static String selected = "";
    private static float[] selectedMeta = {0f};
    private static float clipStart;
    private static float clipEnd;

    public static Path folder() {
        return FabricLoader.getInstance().getGameDir().resolve("tempest-recordings");
    }

    /** A binary dropped into the game folder wins over the one on PATH. */
    private static String ffmpeg() {
        Path game = FabricLoader.getInstance().getGameDir();
        for (String name : new String[] {"ffmpeg.exe", "ffmpeg"}) {
            if (Files.isRegularFile(game.resolve(name))) {
                return game.resolve(name).toString();
            }
        }
        return "ffmpeg";
    }

    /** Success is remembered; a miss is looked up again on the next try. */
    private static boolean findFfmpeg() {
        found = found || VideoEncoder.run(List.of(ffmpeg(), "-version")) == null;
        checked = true;
        return found;
    }

    public static boolean ffmpegFound() {
        return checked ? found : findFfmpeg();
    }

    public static boolean recording() {
        return encoder != null;
    }

    /** True once nothing is being recorded, saved or exported. */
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
        if (!findFfmpeg()) {
            say(mc, status = "FFmpeg not found: install it, or put it in the game folder");
            return;
        }
        width = mc.getFramebuffer().textureWidth;
        height = mc.getFramebuffer().textureHeight;
        fps = WingConfig.recFps;
        List<String> audio = VideoEncoder.audioInput(System.getProperty("os.name", ""), WingConfig.recAudio,
                WingConfig.recAudioDevice, WingConfig.recAudioOffset);
        if (WingConfig.recAudio != 0 && audio.isEmpty()) {
            say(mc, status = "Sound needs a device name here: copy it, then use 'Use clipboard' under Recording on the Player page");
            return;
        }
        try {
            Files.createDirectories(folder());
            file = folder().resolve(LocalDateTime.now().format(NAME) + ".mp4").toFile();
            encoder = new VideoEncoder(VideoEncoder.encodeCommand(ffmpeg(), width, height, fps,
                    VideoEncoder.HEIGHTS[WingConfig.recHeight], file.getPath(), audio), file);
        } catch (IOException e) {
            say(mc, status = "Recording failed: " + e.getMessage());
            return;
        }
        started = System.nanoTime();
        written = 0;
        inFlight = 0;
        marks.clear();
        say(mc, "Recording started");
    }

    /** Called after every drawn frame, HUD included. */
    public static void frame(MinecraftClient mc) {
        VideoEncoder target = encoder;
        if (target == null) {
            return;
        }
        // a raw stream has one frame size: end the file instead of corrupting it
        if (target.broken() || mc.getFramebuffer().textureWidth != width
                || mc.getFramebuffer().textureHeight != height) {
            stop(mc);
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

    public static void mark(MinecraftClient mc) {
        if (encoder != null) {
            marks.add(elapsed());
            say(mc, "Marker at " + VideoEncoder.time(elapsed()));
        }
    }

    public static void stop(MinecraftClient mc) {
        VideoEncoder done = encoder;
        if (done == null) {
            return;
        }
        encoder = null;
        float seconds = elapsed();
        File saved = file;
        String meta = VideoEncoder.meta(seconds, marks);
        status = "Saving";
        work = CompletableFuture.runAsync(() -> finished(mc, saved, done.finish(), meta, "Saved "));
    }

    private static void finished(MinecraftClient mc, File saved, String error, String meta, String verb) {
        if (error == null) {
            try {
                Files.writeString(Path.of(saved.getPath() + ".txt"), meta);
            } catch (IOException ignored) {
                // the video is fine; it only shows no length in the menu
            }
        }
        status = error == null ? verb + saved.getName() : "Failed: " + error;
        listedAt = 0;
        mc.execute(() -> say(mc, status));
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

    // ---------------------------------------------------------------- library, timeline and clips

    /** Newest first, read from disk at most once a second while the menu asks. */
    public static List<String> recordings() {
        if (System.currentTimeMillis() - listedAt > 1000) {
            listedAt = System.currentTimeMillis();
            try (Stream<Path> files = Files.isDirectory(folder()) ? Files.list(folder()) : Stream.<Path>empty()) {
                names = files.map(p -> p.getFileName().toString()).filter(n -> n.endsWith(".mp4"))
                        .sorted(Comparator.reverseOrder()).toList();
            } catch (IOException e) {
                names = List.of();
            }
        }
        return names.isEmpty() ? List.of("none yet") : names;
    }

    public static int selectedIndex() {
        return Math.max(0, recordings().indexOf(selected));
    }

    public static void select(int index) {
        List<String> all = recordings();
        selected = all.get(Math.max(0, Math.min(all.size() - 1, index)));
        load();
    }

    private static void load() {
        try {
            selectedMeta = VideoEncoder.parseMeta(Files.readString(folder().resolve(selected + ".txt")));
        } catch (IOException e) {
            selectedMeta = new float[] {0f};
        }
        clipStart = 0f;
        clipEnd = selectedMeta[0];
    }

    /** {length, marker...} of the selected recording. */
    public static float[] timeline() {
        List<String> all = recordings();
        if (!all.contains(selected)) {
            select(0);
        }
        return selectedMeta;
    }

    public static float clipStart() {
        return clipStart;
    }

    public static float clipEnd() {
        return clipEnd;
    }

    /** Click on the timeline: sets one end of the clip, snapping to a marker within a second. */
    public static void setClip(boolean end, float seconds) {
        float length = timeline()[0];
        float at = Math.max(0f, Math.min(length, seconds));
        for (int i = 1; i < selectedMeta.length; i++) {
            if (Math.abs(selectedMeta[i] - at) < 1f) {
                at = selectedMeta[i];
            }
        }
        if (end) {
            clipEnd = Math.max(at, clipStart);
        } else {
            clipStart = Math.min(at, clipEnd);
        }
    }

    private static File selectedFile() {
        timeline();
        return folder().resolve(selected).toFile();
    }

    public static void play(MinecraftClient mc) {
        File video = selectedFile();
        if (video.isFile()) {
            Util.getOperatingSystem().open(video);
        } else {
            say(mc, "Nothing recorded yet");
        }
    }

    /** Takes the capture device name from the clipboard (the menu has no text boxes). */
    public static void deviceFromClipboard(MinecraftClient mc) {
        String text = mc.keyboard.getClipboard().trim();
        if (text.isEmpty() || text.length() > 120 || text.indexOf('\n') >= 0) {
            say(mc, "Copy one device name first (one line, up to 120 characters)");
            return;
        }
        WingConfig.recAudioDevice = text;
        WingConfig.recAudio = 2;
        say(mc, "Sound device set");
    }

    /** Writes FFmpeg's list of capture devices to a text file and opens it. */
    public static void listDevices(MinecraftClient mc) {
        if (!findFfmpeg()) {
            say(mc, status = "FFmpeg not found: install it, or put it in the game folder");
            return;
        }
        List<String> command = VideoEncoder.deviceListCommand(ffmpeg(), System.getProperty("os.name", ""));
        CompletableFuture.runAsync(() -> {
            File out = folder().resolve("audio-devices.txt").toFile();
            try {
                Files.createDirectories(folder());
                Process p = new ProcessBuilder(command).redirectErrorStream(true).redirectOutput(out).start();
                p.getOutputStream().close();
                if (!p.waitFor(20, TimeUnit.SECONDS)) {
                    p.destroyForcibly();
                }
                mc.execute(() -> Util.getOperatingSystem().open(out));
            } catch (IOException e) {
                mc.execute(() -> say(mc, "Could not list devices: " + e.getMessage()));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
    }

    /** Plays the selected recording in a screen of its own (no sound). */
    public static void playInGame(MinecraftClient mc) {
        File video = selectedFile();
        if (!video.isFile()) {
            say(mc, "Nothing recorded yet");
        } else if (!findFfmpeg()) {
            say(mc, status = "FFmpeg not found: install it, or put it in the game folder");
        } else {
            mc.setScreen(new RecordingPlayerScreen(mc.currentScreen, ffmpeg(), video, timeline()));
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

    public static void exportClip(MinecraftClient mc) {
        File video = selectedFile();
        float from = clipStart;
        float to = clipEnd;
        if (!video.isFile() || to - from < 0.5f || !idle() || !findFfmpeg()) {
            say(mc, "Pick a recording and at least half a second (FFmpeg required)");
            return;
        }
        File clip = new File(VideoEncoder.clipName(video.getPath(), (int) from, (int) to));
        String bin = ffmpeg();
        status = "Exporting";
        work = CompletableFuture.runAsync(() -> finished(mc, clip,
                VideoEncoder.run(VideoEncoder.clipCommand(bin, video.getPath(), clip.getPath(), from, to)),
                VideoEncoder.meta(to - from, List.of()), "Exported "));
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
