package com.tempestwings;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.TimeUnit;

/**
 * Writes a video as an AVI of JPEG pictures (Motion JPEG), all in Java: no FFmpeg. Frames come in as ARGB-ish int
 * arrays and are compressed on a background thread by the {@link Jpeg} given. No Minecraft types, so the self-check
 * runs a real file. Plays in VLC, Windows Media Player, most phone players and anything built on FFmpeg.
 */
public final class VideoEncoder {
    /** Output heights for the menu's choices; 0 keeps the window size. */
    public static final int[] HEIGHTS = {0, 720, 480};

    /** Packs a picture of ABGR ints (red in the low byte) into JPEG bytes. */
    public interface Jpeg {
        byte[] encode(int[] pixels, int width, int height) throws IOException;
    }

    private record Frame(int[] pixels, int copies) {}

    private static final Frame END = new Frame(null, 0);
    /** AVI's RIFF sizes are 32-bit signed: stop a little short of 2 GB rather than write a broken file. */
    private static final long LIMIT = 1_900_000_000L;
    // positions in the header written by header(): the values patched when the file is closed
    private static final int AT_FRAMES = 48;
    private static final int AT_LENGTH = 140;
    private static final int AT_MOVI = 216;
    private static final int MOVI_TAG = 220;

    private final ArrayBlockingQueue<Frame> queue = new ArrayBlockingQueue<>(4);
    private final Thread writer;
    private final File out;
    private final Jpeg jpeg;
    private final int inW;
    private final int inH;
    private final int width;
    private final int height;
    private final int fps;
    private RandomAccessFile file;
    private int frames;
    private int biggest;
    private int[] offsets = new int[256];
    private int[] sizes = new int[256];
    private volatile boolean broken;
    private volatile String error;

    /** @param maxHeight 0 for the window's own size; the picture is never scaled up */
    public VideoEncoder(File out, int inW, int inH, int fps, int maxHeight, Jpeg jpeg) throws IOException {
        this.out = out;
        this.jpeg = jpeg;
        this.inW = inW;
        this.inH = inH;
        this.fps = Math.max(1, fps);
        boolean scale = maxHeight > 0 && inH > maxHeight;
        height = scale ? maxHeight : inH;
        width = scale ? Math.max(1, (int) ((long) inW * maxHeight / inH)) : inW;
        file = new RandomAccessFile(out, "rw");
        file.setLength(0);
        file.write(header());
        writer = new Thread(this::write, "tempest-recorder");
        writer.setDaemon(true);
        writer.start();
    }

    public int width() {
        return width;
    }

    public int height() {
        return height;
    }

    private byte[] header() {
        ByteBuffer b = ByteBuffer.allocate(224).order(ByteOrder.LITTLE_ENDIAN);
        tag(b, "RIFF").putInt(0); // patched on close
        tag(b, "AVI ");
        tag(b, "LIST").putInt(192);
        tag(b, "hdrl");
        tag(b, "avih").putInt(56);
        b.putInt(1_000_000 / fps).putInt(0).putInt(0).putInt(0x10).putInt(0).putInt(0).putInt(1).putInt(0)
                .putInt(width).putInt(height).putInt(0).putInt(0).putInt(0).putInt(0);
        tag(b, "LIST").putInt(116);
        tag(b, "strl");
        tag(b, "strh").putInt(56);
        tag(b, "vids");
        tag(b, "MJPG");
        b.putInt(0).putInt(0).putInt(0).putInt(1).putInt(fps).putInt(0).putInt(0).putInt(0).putInt(-1).putInt(0)
                .putShort((short) 0).putShort((short) 0).putShort((short) width).putShort((short) height);
        tag(b, "strf").putInt(40);
        b.putInt(40).putInt(width).putInt(height).putShort((short) 1).putShort((short) 24);
        tag(b, "MJPG");
        b.putInt(width * height * 3).putInt(0).putInt(0).putInt(0).putInt(0);
        tag(b, "LIST").putInt(0); // patched on close
        tag(b, "movi");
        return b.array();
    }

    private static ByteBuffer tag(ByteBuffer b, String name) {
        return b.put(name.getBytes(StandardCharsets.US_ASCII));
    }

    /** Output frames owed by now; the next captured picture is written that many times, so playback is real time. */
    public static int due(long elapsedNanos, int fps, long written) {
        return (int) Math.max(0, elapsedNanos * fps / 1_000_000_000L + 1 - written);
    }

    public static String time(float seconds) {
        int s = Math.max(0, (int) seconds);
        return s / 60 + (s % 60 < 10 ? ":0" : ":") + s % 60;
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
        try {
            for (Frame f = queue.take(); f != END; f = queue.take()) {
                byte[] data = jpeg.encode(scaled(f.pixels()), width, height);
                for (int i = 0; i < f.copies(); i++) {
                    chunk(data);
                }
            }
        } catch (IOException | RuntimeException e) {
            error = e.getMessage() == null ? e.toString() : e.getMessage();
            broken = true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** Nearest-neighbour: the picture is only ever made smaller. */
    private int[] scaled(int[] in) {
        if (width == inW && height == inH) {
            return in;
        }
        int[] px = new int[width * height];
        for (int y = 0; y < height; y++) {
            int row = (int) ((long) y * inH / height) * inW;
            for (int x = 0; x < width; x++) {
                px[y * width + x] = in[row + (int) ((long) x * inW / width)];
            }
        }
        return px;
    }

    private void chunk(byte[] data) throws IOException {
        long at = file.getFilePointer();
        if (at + data.length + 8 + 16L * (frames + 1) > LIMIT) {
            throw new IOException("file size limit reached");
        }
        if (frames == offsets.length) {
            offsets = java.util.Arrays.copyOf(offsets, frames * 2);
            sizes = java.util.Arrays.copyOf(sizes, frames * 2);
        }
        offsets[frames] = (int) (at - MOVI_TAG);
        sizes[frames++] = data.length;
        biggest = Math.max(biggest, data.length);
        ByteBuffer head = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN);
        tag(head, "00dc").putInt(data.length);
        file.write(head.array());
        file.write(data);
        if ((data.length & 1) == 1) {
            file.write(0);
        }
    }

    /** {@code folder/stem.avi}, or with _2, _3... when that exists: a recording is never written over. */
    public static File fresh(File folder, String stem) {
        File f = new File(folder, stem + ".avi");
        for (int n = 2; f.exists(); n++) {
            f = new File(folder, stem + "_" + n + ".avi");
        }
        return f;
    }

    /** Ends the file: waits for the queue, writes the index and the sizes. Null if the file is good, else why not. */
    public String finish() {
        try {
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(60);
            while (writer.isAlive() && !queue.offer(END, 100, TimeUnit.MILLISECONDS)) {
                if (System.nanoTime() > deadline) {
                    return "the encoder stopped";
                }
            }
            writer.join(60_000);
            long idx = file.getFilePointer();
            ByteBuffer index = ByteBuffer.allocate(8 + 16 * frames).order(ByteOrder.LITTLE_ENDIAN);
            tag(index, "idx1").putInt(16 * frames);
            for (int i = 0; i < frames; i++) {
                tag(index, "00dc").putInt(0x10).putInt(offsets[i]).putInt(sizes[i]);
            }
            file.write(index.array());
            patch(4, (int) (file.length() - 8));
            patch(AT_FRAMES, frames);
            patch(AT_LENGTH, frames);
            patch(AT_MOVI, (int) (idx - MOVI_TAG));
            patch(60, biggest); // suggested buffer size: the largest picture
            file.close();
            if (frames == 0) {
                out.delete(); // an empty file would only look like a recording
                return error == null ? "no frames were recorded" : error;
            }
            return error;
        } catch (IOException e) {
            return e.getMessage();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return "interrupted";
        } finally {
            try {
                file.close(); // also after a failure, so the file is not left open
            } catch (IOException ignored) {
                // the error above is the one worth reporting
            }
        }
    }

    private void patch(int at, int value) throws IOException {
        file.seek(at);
        file.write(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(value).array());
    }

    public File file() {
        return out;
    }
}
