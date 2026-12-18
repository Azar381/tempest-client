package com.tempestwings;

import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.TimeUnit;

/**
 * FFmpeg as a child process, fed raw RGBA frames from a background thread. No Minecraft types, so the self-check runs
 * a real encode.
 */
public final class VideoEncoder {
    /** Output heights for the menu's choices; 0 keeps the window size. */
    public static final int[] HEIGHTS = {0, 720, 480};

    private record Frame(int[] pixels, int copies) {}

    private static final Frame END = new Frame(null, 0);

    private final ArrayBlockingQueue<Frame> queue = new ArrayBlockingQueue<>(4);
    private final Process process;
    private final Thread writer;
    private final File out;
    private final File log;
    private volatile boolean broken;

    public VideoEncoder(List<String> command, File out) throws IOException {
        this.out = out;
        this.log = new File(out.getPath() + ".log");
        process = new ProcessBuilder(command).redirectError(log).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
        writer = new Thread(this::write, "tempest-recorder");
        writer.setDaemon(true);
        writer.start();
    }

    public static List<String> encodeCommand(String ffmpeg, int width, int height, int fps, int maxHeight, String out) {
        return encodeCommand(ffmpeg, width, height, fps, maxHeight, out, List.of());
    }

    /** {@code audio} is an input from {@link #audioInput}; empty records video only. */
    public static List<String> encodeCommand(String ffmpeg, int width, int height, int fps, int maxHeight, String out,
            List<String> audio) {
        // H.264 needs even sides; never scale up
        String scale = maxHeight > 0
                ? "scale=-2:'trunc(min(" + maxHeight + ",ih)/2)*2'"
                : "scale='trunc(iw/2)*2':'trunc(ih/2)*2'";
        List<String> c = new ArrayList<>(List.of(ffmpeg, "-y", "-loglevel", "error", "-f", "rawvideo", "-pix_fmt",
                "rgba", "-s", width + "x" + height, "-r", Integer.toString(fps), "-i", "-"));
        c.addAll(audio);
        if (audio.isEmpty()) {
            c.add("-an");
        } else {
            // a live device never ends: stop with the video; async resampling keeps sound and picture together
            c.addAll(List.of("-map", "0:v", "-map", "1:a", "-c:a", "aac", "-b:a", "160k", "-af", "aresample=async=1",
                    "-shortest"));
        }
        c.addAll(List.of("-vf", scale, "-c:v", "libx264", "-preset", "ultrafast", "-crf", "23", "-pix_fmt", "yuv420p",
                out));
        return c;
    }

    /**
     * FFmpeg input arguments for a capture device; empty if audio is off or the platform needs a name (Windows).
     * mode 0 off, 1 default device, 2 the named one. A negative offset moves the sound earlier.
     */
    public static List<String> audioInput(String os, int mode, String device, int offsetMs) {
        String name = device.trim();
        boolean named = mode == 2 && !name.isEmpty();
        String os2 = os.toLowerCase(Locale.ROOT);
        String format;
        String spec;
        if (mode == 0) {
            return List.of();
        } else if (os2.contains("win")) {
            if (!named) {
                return List.of(); // dshow has no default capture device
            }
            format = "dshow";
            spec = "audio=" + name;
        } else if (os2.contains("mac")) {
            format = "avfoundation";
            spec = ":" + (named ? name : "0");
        } else {
            format = "pulse";
            spec = named ? name : "default";
        }
        return List.of("-thread_queue_size", "1024", "-itsoffset", String.format(Locale.ROOT, "%.3f", offsetMs / 1000.0),
                "-f", format, "-i", spec);
    }

    /** The FFmpeg call that prints this platform's capture devices; its output is the answer. */
    public static List<String> deviceListCommand(String ffmpeg, String os) {
        String os2 = os.toLowerCase(Locale.ROOT);
        return os2.contains("win") ? List.of(ffmpeg, "-hide_banner", "-list_devices", "true", "-f", "dshow", "-i", "dummy")
                : os2.contains("mac") ? List.of(ffmpeg, "-hide_banner", "-f", "avfoundation", "-list_devices", "true", "-i", "")
                : List.of(ffmpeg, "-hide_banner", "-sources", "pulse");
    }

    public static List<String> clipCommand(String ffmpeg, String in, String out, float start, float end) {
        // -c:a only matters if the recording has sound
        return List.of(ffmpeg, "-y", "-loglevel", "error", "-ss", String.format(Locale.ROOT, "%.2f", start), "-i", in,
                "-t", String.format(Locale.ROOT, "%.2f", end - start), "-c:a", "aac", "-b:a", "160k", "-c:v", "libx264",
                "-preset", "veryfast", "-crf", "20", "-pix_fmt", "yuv420p", out);
    }

    /** Decodes a recording to raw RGBA frames of w x h (black bars keep its shape) on stdout, in real time. */
    public static List<String> previewCommand(String ffmpeg, String in, float start, int w, int h) {
        return List.of(ffmpeg, "-loglevel", "error", "-re", "-ss", String.format(Locale.ROOT, "%.2f", start), "-i", in,
                "-an", "-vf", "scale=" + w + ":" + h + ":force_original_aspect_ratio=decrease,pad=" + w + ":" + h
                        + ":(ow-iw)/2:(oh-ih)/2,fps=30",
                "-f", "rawvideo", "-pix_fmt", "rgba", "-");
    }

    /** Next to the recording: name.mp4 gives name_clip_a-b.mp4. Only the extension is touched. */
    public static String clipName(String video, int from, int to) {
        int dot = video.toLowerCase(Locale.ROOT).endsWith(".mp4") ? video.length() - 4 : video.length();
        return video.substring(0, dot) + "_clip_" + from + "-" + to + ".mp4";
    }

    /** Output frames owed by now; the next captured picture is written that many times, so playback is real time. */
    public static int due(long elapsedNanos, int fps, long written) {
        return (int) Math.max(0, elapsedNanos * fps / 1_000_000_000L + 1 - written);
    }

    public static String time(float seconds) {
        int s = Math.max(0, (int) seconds);
        return s / 60 + (s % 60 < 10 ? ":0" : ":") + s % 60;
    }

    /** The side file of a recording: its length in seconds, then one line per marker. */
    public static String meta(float seconds, List<Float> marks) {
        StringBuilder b = new StringBuilder().append(seconds);
        for (float m : marks) {
            b.append('\n').append(m);
        }
        return b.toString();
    }

    /** {length, marker...}; {0} if the text is not a side file. */
    public static float[] parseMeta(String text) {
        try {
            return toFloats(text.trim().split("\\s+"));
        } catch (NumberFormatException e) {
            return new float[] {0f};
        }
    }

    private static float[] toFloats(String[] parts) {
        float[] out = new float[parts.length];
        for (int i = 0; i < parts.length; i++) {
            out[i] = Float.parseFloat(parts[i]);
        }
        return out;
    }

    public boolean hasRoom() {
        return queue.remainingCapacity() > 1;
    }

    public boolean broken() {
        return broken;
    }

    /** False if the encoder cannot keep up: the caller owes these frames again. */
    public boolean offer(int[] pixels, int copies) {
        return !broken && queue.offer(new Frame(pixels, copies));
    }

    private void write() {
        byte[] bytes = new byte[0];
        try (OutputStream pipe = process.getOutputStream()) {
            for (Frame f = queue.take(); f != END; f = queue.take()) {
                if (bytes.length != f.pixels().length * 4) {
                    bytes = new byte[f.pixels().length * 4];
                }
                ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asIntBuffer().put(f.pixels());
                for (int i = 0; i < f.copies(); i++) {
                    pipe.write(bytes);
                }
            }
        } catch (IOException e) {
            broken = true; // FFmpeg quit: finish() reports what it said
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** Ends the stream and waits for FFmpeg. Null if the file is good, else why it is not. Blocks. */
    public String finish() {
        try {
            // the writer may still be emptying the queue, but an FFmpeg that stopped reading must not hang us
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(60);
            while (writer.isAlive() && !queue.offer(END, 100, TimeUnit.MILLISECONDS)) {
                if (System.nanoTime() > deadline) {
                    process.destroyForcibly();
                    return "FFmpeg stopped reading";
                }
            }
            writer.join(60_000);
            if (!process.waitFor(60, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                return "FFmpeg did not finish";
            }
            if (process.exitValue() != 0 || out.length() == 0) {
                return lastLine(log);
            }
            log.delete();
            return null;
        } catch (InterruptedException e) {
            process.destroyForcibly();
            Thread.currentThread().interrupt();
            return "interrupted";
        }
    }

    /** Runs one FFmpeg job. Null on success, else the last thing it said. Blocks. */
    public static String run(List<String> command) {
        File log = null;
        try {
            log = File.createTempFile("tempest-ffmpeg", ".log");
            Process p = new ProcessBuilder(command).redirectErrorStream(true).redirectOutput(log).start();
            p.getOutputStream().close();
            if (!p.waitFor(120, TimeUnit.SECONDS)) {
                p.destroyForcibly();
                return "FFmpeg timed out";
            }
            return p.exitValue() == 0 ? null : lastLine(log);
        } catch (IOException e) {
            return e.getMessage();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return "interrupted";
        } finally {
            if (log != null) {
                log.delete();
            }
        }
    }

    private static String lastLine(File log) {
        try {
            String text = new String(Files.readAllBytes(log.toPath()), StandardCharsets.UTF_8).trim();
            return text.isEmpty() ? "FFmpeg failed" : text.substring(text.lastIndexOf('\n') + 1);
        } catch (IOException e) {
            return "FFmpeg failed";
        }
    }
}
