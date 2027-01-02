package com.tempestwings;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;

import org.lwjgl.stb.STBIWriteCallback;
import org.lwjgl.stb.STBImageWrite;
import org.lwjgl.system.MemoryUtil;

/** JPEG compression through the STB library that ships with the game: no AWT and no outside program. */
final class StbJpeg implements VideoEncoder.Jpeg {
    private static final int QUALITY = 80;

    @Override
    public byte[] encode(int[] pixels, int width, int height) throws IOException {
        ByteBuffer rgb = MemoryUtil.memAlloc(width * height * 3);
        ByteArrayOutputStream out = new ByteArrayOutputStream(width * height / 4);
        STBIWriteCallback sink = STBIWriteCallback.create((context, data, size) -> {
            byte[] part = new byte[size];
            MemoryUtil.memByteBuffer(data, size).get(part);
            out.write(part, 0, size);
        });
        try {
            for (int p : pixels) {
                rgb.put((byte) p).put((byte) (p >> 8)).put((byte) (p >> 16)); // ABGR ints: red is the low byte
            }
            rgb.flip();
            if (STBImageWrite.stbi_write_jpg_to_func(sink, 0L, width, height, 3, rgb, QUALITY) == 0) {
                throw new IOException("could not compress a frame");
            }
            return out.toByteArray();
        } finally {
            sink.free();
            MemoryUtil.memFree(rgb);
        }
    }
}
